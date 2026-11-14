package com.agorevski.haymaker.fight

import android.content.Context
import android.os.HandlerThread
import android.os.Process
import android.util.Log
import android.view.Choreographer
import com.agorevski.haymaker.TAG
import com.agorevski.haymaker.app
import com.agorevski.haymaker.audio.MusicTrack
import com.agorevski.haymaker.game.Cosmetics
import com.agorevski.haymaker.game.Difficulty
import com.agorevski.haymaker.game.Fight
import com.agorevski.haymaker.game.FightConfig
import com.agorevski.haymaker.game.FightEvent
import com.agorevski.haymaker.game.FightOutcome
import com.agorevski.haymaker.game.FightPhase
import com.agorevski.haymaker.game.FightRecord
import com.agorevski.haymaker.game.FightSnapshot
import com.agorevski.haymaker.game.Game
import com.agorevski.haymaker.game.GameMode
import com.agorevski.haymaker.game.OpponentRoster
import com.agorevski.haymaker.game.ProfileUpdate
import com.agorevski.haymaker.game.Progression
import com.agorevski.haymaker.game.playerWon
import com.agorevski.haymaker.motion.TrackingState
import com.agorevski.haymaker.pixelart.BodyType
import com.agorevski.haymaker.platform.Announcer
import com.agorevski.haymaker.render.FightAssets
import com.agorevski.haymaker.render.FightLayout
import com.agorevski.haymaker.render.FightRenderer
import com.agorevski.haymaker.render.FrameInput
import com.agorevski.haymaker.render.FxSystem
import com.agorevski.haymaker.render.LayoutMode
import com.agorevski.haymaker.render.RenderMetrics
import com.agorevski.haymaker.render.RenderTarget
import com.agorevski.haymaker.tracking.TrackingHub
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

enum class FightExit { NONE, RESULT, QUIT }

/** Snapshot of session state for the Compose layer (menus/overlays only). */
data class FightUi(
    val loaded: Boolean = false,
    val progress: Float = 0f,
    val phase: FightPhase = FightPhase.INTRO,
    val menuOpen: Boolean = false,
    val canRestart: Boolean = false,
    val exit: FightExit = FightExit.NONE,
    val externalActive: Boolean = false,
)

/** Process-wide holder: the fight survives rotation, screen hops (recalibration) and activity recreation. */
object FightSessions {
    @Volatile var current: FightSession? = null

    /**
     * Returns the session to show: a new one for a pending [FightHandoff] request, else the
     * unfinished current one, else a default exhibition (debug/QA launch).
     */
    fun obtain(context: Context, demoRequested: Boolean): FightSession {
        val pending = FightHandoff.pending
        if (pending != null) {
            FightHandoff.pending = null
            current?.dispose()
            // Debug QA: `--ez demo true` on any route (e.g. arcade/career) drives mode fights with the synthetic boxer.
            val req = if (demoRequested) pending.copy(meta = pending.meta + (META_DEMO to "1")) else pending
            return FightSession(context.applicationContext, req).also { current = it }
        }
        current?.takeIf { !it.isFinished && (!demoRequested || it.demo) }?.let { return it }
        current?.dispose()
        return FightSession(context.applicationContext, defaultRequest(context, demoRequested)).also { current = it }
    }

    fun defaultRequest(context: Context, demo: Boolean): FightRequest {
        val app = context.app
        val settings = app.settings.settings.value
        val profile = runCatching { app.gameProfiles.loadActive() }.getOrNull()
        val look = profile?.let { runCatching { Cosmetics.lookFor(it) }.getOrNull() } ?: Game.archetypes.first().look
        val difficulty = if (demo) Difficulty.EASY else Difficulty.entries.firstOrNull { it.name == settings.difficulty } ?: Difficulty.NORMAL
        val config = FightConfig(
            opponent = Game.roster[0], playerLook = look, difficulty = difficulty, mode = GameMode.EXHIBITION,
            rounds = 3, roundLengthMs = if (demo) 60_000L else settings.roundLengthSec * 1000L, seed = System.nanoTime(),
        )
        return FightRequest(config, "exhibition", if (demo) mapOf(META_DEMO to "1") else emptyMap())
    }

    const val META_DEMO = "demo"
}

/**
 * Owns one fight: the :game Fight (single-threaded, driven only by the game loop), pre-rendered
 * assets, effects, audio/haptics/announcer dispatch and the render loop (a dedicated thread paced
 * by its own Choreographer, never blocked by camera inference: motion is read lock-free from
 * TrackingHub). UI threads talk to it through [post]ed commands.
 */
class FightSession(private val context: Context, val request: FightRequest) {
    val demo: Boolean = request.meta[FightSessions.META_DEMO] == "1" && com.agorevski.haymaker.BuildConfig.DEBUG
    val config: FightConfig = request.config
    private val opponent = config.opponent
    private val fight: Fight = Game.createFight(config)
    val assets = FightAssets(opponent.look, config.playerLook, opponent.arena)
    private val fx = FxSystem(Random(config.seed))
    private val feed = MotionFeed()
    private val demoDriver: DemoDriver? = if (demo) DemoDriver(config.seed) else null
    private val input = FrameInput().apply {
        opponent = this@FightSession.opponent
        leagueName = OpponentRoster.leagues.getOrNull(opponent.league)?.name?.uppercase() ?: ""
        this.demo = this@FightSession.demo
    }
    private val app = context.app
    private val announcer = Announcer.get(context)
    private val cueRng = Random(config.seed xor 0x5EED)

    val phoneTarget = RenderTarget("phone", external = false)
    val externalTarget = RenderTarget("external", external = true)

    private val _ui = MutableStateFlow(FightUi())
    val ui: StateFlow<FightUi> = _ui.asStateFlow()

    @Volatile var isFinished = false; private set
    private val commands = ConcurrentLinkedQueue<Cmd>()

    private sealed interface Cmd {
        data object Tap : Cmd
        data object OpenMenu : Cmd
        data object Resume : Cmd
        data object Restart : Cmd
        data object Quit : Cmd
    }

    fun tap() { commands += Cmd.Tap }
    fun openMenu() { commands += Cmd.OpenMenu }
    fun resume() { commands += Cmd.Resume }
    fun restartRound() { commands += Cmd.Restart }
    fun quit() { commands += Cmd.Quit }

    // ---- loop-thread state
    private var snap: FightSnapshot = fight.snapshot()
    private var introActive = true
    private var introMs = 0L
    private var introAnnounced = false
    private var endedMs = -1L
    private var menuOpen = false
    private var finishing = false
    private var lastNs = 0L
    private var fightCarry = 0.0
    private var ghostP = 1f; private var ghostO = 1f
    private var ghostPHoldMs = 0L; private var ghostOHoldMs = 0L
    private var musicStarted = false
    private var endMusicPlayed = false
    private var prevPhase = FightPhase.INTRO
    private var renderedFrames = 0L

    init {
        Thread({
            try {
                val sizes = initialSceneSizes()
                assets.load(sizes) { p -> _ui.value = _ui.value.copy(progress = p) }
            } catch (t: Throwable) {
                Log.e(TAG, "Fight asset load failed", t)
            }
            _ui.value = _ui.value.copy(loaded = assets.loaded, progress = 1f)
        }, "haymaker-fight-load").apply { priority = Thread.NORM_PRIORITY - 1 }.start()
        Log.i(TAG, "FightSession created: ${opponent.name} ${config.difficulty} mode=${config.mode} origin=${request.origin} demo=$demo")
    }

    private fun initialSceneSizes(): List<Pair<Int, Int>> {
        val dm = context.resources.displayMetrics
        val a = max(dm.widthPixels, dm.heightPixels); val b = min(dm.widthPixels, dm.heightPixels)
        val wm = context.getSystemService(android.view.WindowManager::class.java)
        val (W, H) = if (android.os.Build.VERSION.SDK_INT >= 30) {
            val r = wm.maximumWindowMetrics.bounds; max(r.width(), r.height()) to min(r.width(), r.height())
        } else a to b
        val land = FightLayout.compute(W, H, LayoutMode.LANDSCAPE).scene
        val port = FightLayout.compute(H, W, LayoutMode.PORTRAIT).scene
        return listOf(land.w to land.h, port.w to port.h)
    }

    // ================================================================ loop thread

    private var thread: HandlerThread? = null
    @Volatile private var running = false
    private var choreographer: Choreographer? = null
    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!running) return
            try { frame(frameTimeNanos) } catch (t: Throwable) { Log.e(TAG, "fight frame failed", t) }
            choreographer?.postFrameCallback(this)
        }
    }

    /** Starts the game/render loop (idempotent). Main thread. */
    fun start() {
        if (running) return
        running = true
        lastNs = 0L
        RenderMetrics.reset()
        val t = HandlerThread("haymaker-game", Process.THREAD_PRIORITY_DISPLAY).also { it.start() }
        thread = t
        android.os.Handler(t.looper).post {
            if (!demo) { TrackingHub.drainEvents(); feed.reset(TrackingHub.latestMotion()) }
            choreographer = Choreographer.getInstance()
            choreographer?.postFrameCallback(frameCallback)
        }
        Log.i(TAG, "Fight loop started")
    }

    /** Stops the loop (fight state is kept). Main thread. */
    fun stop() {
        if (!running) return
        running = false
        thread?.let { t -> android.os.Handler(t.looper).post { choreographer?.removeFrameCallback(frameCallback); choreographer = null }; t.quitSafely() }
        thread = null
        RenderMetrics.stopped()
        app.audio.musicDuck = 1f
        Log.i(TAG, "Fight loop stopped")
    }

    /** Lifecycle pause (app backgrounded): freeze the fight behind the pause menu. */
    fun lifecyclePause() { openMenu() }

    fun dispose() {
        stop()
        phoneTarget.renderer?.release(); externalTarget.renderer?.release()
        announcer.stop()
        if (FightSessions.current === this) FightSessions.current = null
    }

    private fun frame(frameNs: Long) {
        if (lastNs == 0L) { lastNs = frameNs; return }
        val dtNs = frameNs - lastNs
        // Pace to ~60 fps on high-refresh panels.
        if (dtNs < 12_500_000L) return
        lastNs = frameNs
        val t0 = System.nanoTime()
        val dtMs = min(50.0, dtNs / 1e6)
        val settings = app.settings.settings.value

        if (!assets.loaded) return
        processCommands()

        // ---- motion: drain events FIRST, then read the latest update (see MotionFeed).
        val motion = if (demoDriver != null) demoDriver.step(System.nanoTime(), snap)
        else feed.next(TrackingHub.drainEvents(), TrackingHub.latestMotion())

        // ---- intro card (our own pacing; the engine's INTRO is skipped when the card ends)
        if (snap.phase == FightPhase.INTRO && introActive) {
            if (!introAnnounced) { introAnnounced = true; announceIntro(); startMusic() }
            introMs += dtMs.toLong()
            if (introMs >= INTRO_CARD_MS) endIntro()
        }

        // ---- simulation
        val scaled = if (snap.phase == FightPhase.KNOCKDOWN_COUNT || snap.phase == FightPhase.ENDED) fx.timeScale() else 1f
        val tickMs: Long
        if (snap.phase == FightPhase.INTRO && introActive) {
            tickMs = 0
        } else {
            fightCarry += dtMs * scaled
            tickMs = fightCarry.toLong(); fightCarry -= tickMs
        }
        val events = fight.tick(tickMs, motion)
        snap = fight.snapshot()
        fx.reduceFlashing = settings.reduceFlashing
        fx.quality = RenderMetrics.quality
        for (e in events) {
            fx.onEvent(e)
            dispatchCue(e, settings.announcerVolume)
        }
        onPhaseChange()
        fx.update(dtMs.toInt())
        fx.setBaseExcitement(baseExcitement())
        updateGhosts(dtMs.toLong())
        app.audio.intensity = musicIntensity()

        if (snap.phase == FightPhase.ENDED) {
            if (endedMs < 0) endedMs = 0 else endedMs += dtMs.toLong()
            if (endedMs > 1600 && !endMusicPlayed) {
                endMusicPlayed = true
                when {
                    snap.outcome.playerWon -> app.audio.playMusic(MusicTrack.VICTORY, loop = false)
                    snap.outcome == FightOutcome.DRAW -> app.audio.stopMusic()
                    else -> app.audio.playMusic(MusicTrack.DEFEAT, loop = false)
                }
            }
            if (endedMs > ENDED_HOLD_MS) finish(abandoned = false)
        }

        // ---- render
        fillInput(settings)
        val external = externalTarget.isValid
        var targets = 0
        if (renderTarget(phoneTarget, if (external) LayoutMode.COMPACT else LayoutMode.LANDSCAPE)) targets++
        if (external && renderTarget(externalTarget, LayoutMode.SCENE_ONLY)) targets++
        renderedFrames++
        RenderMetrics.frame(frameNs, System.nanoTime() - t0, targets, phoneTarget.renderer?.logicalSize ?: "-")

        val canRestart = snap.canRestartRound
        val cur = _ui.value
        val showMenu = menuOpen && (snap.phase == FightPhase.USER_PAUSE || snap.phase == FightPhase.TRACKING_PAUSE)
        if (cur.phase != snap.phase || cur.menuOpen != showMenu || cur.canRestart != canRestart || cur.externalActive != external) {
            _ui.value = cur.copy(phase = snap.phase, menuOpen = showMenu, canRestart = canRestart, externalActive = external)
        }
    }

    private fun renderTarget(t: RenderTarget, mode: LayoutMode): Boolean {
        val layout = t.layoutFor(mode) ?: return false
        val r = t.renderer ?: FightRenderer(assets).also { t.renderer = it }
        return t.draw { canvas -> r.draw(canvas, layout, input) }
    }

    private fun fillInput(settings: com.agorevski.haymaker.data.GameSettings) {
        input.snap = snap
        input.fx = fx
        input.timeMs = fx.timeMs
        input.introMs = if (introActive && snap.phase == FightPhase.INTRO) introMs else -1
        input.endedMs = endedMs
        input.ghostPlayer = ghostP; input.ghostOpponent = ghostO
        input.showSkeleton = settings.showSkeleton
        input.showDebug = settings.showDebugMetrics
        input.reduceFlashing = settings.reduceFlashing
        input.quality = RenderMetrics.quality
        input.externalActive = externalTarget.isValid
        input.playerName = app.profiles.activeProfile()?.name ?: "YOU"
        if (demoDriver != null) {
            val fr = demoDriver.lastFrame
            input.landmarks = fr?.landmarks ?: emptyList()
            input.imageW = fr?.imageWidth ?: 480; input.imageH = fr?.imageHeight ?: 640
            input.tracking = demoDriver.lastUpdate?.tracking
        } else {
            val fr = TrackingHub.latestFrame()
            input.landmarks = fr?.landmarks ?: emptyList()
            input.imageW = fr?.imageWidth ?: 480; input.imageH = fr?.imageHeight ?: 640
            input.tracking = if (fr == null) null else TrackingHub.latestMotion()?.tracking ?: TrackingState.LOST
        }
        if (renderedFrames % 20 == 0L) {
            val st = fight.stats()
            val thrown = st.punchesThrown.values.sum(); val landed = st.punchesLanded.values.sum()
            input.statLines = listOf("LANDED $landed/$thrown", "BEST COMBO ${st.maxCombo}", "DODGES ${st.attacksDodged}", "BLOCKS ${st.attacksBlocked}")
        }
        if (settings.showDebugMetrics && renderedFrames % 15 == 0L) {
            val rm = RenderMetrics.stats.value
            val tm = TrackingHub.metrics.value
            input.debugLines = listOf(
                "FPS %.0f %.1fMS Q%d".format(rm.fps, rm.frameMs, rm.quality),
                if (demo) "DEMO INPUT" else "CAM %.0f INF %.0fMS".format(tm.cameraFps, tm.inferenceMs),
                if (demo) "" else "E2E %.0fMS %s".format(tm.endToEndMs, tm.delegate),
            )
        }
    }

    // ---- commands from UI threads
    private fun processCommands() {
        while (true) {
            when (commands.poll() ?: break) {
                Cmd.Tap -> onTap()
                Cmd.OpenMenu -> openPauseMenu()
                Cmd.Resume -> {
                    menuOpen = false
                    fight.userPause(false)
                    app.audio.musicDuck = 1f
                }
                Cmd.Restart -> {
                    if (fight.snapshot().canRestartRound) {
                        fight.restartRound()
                        menuOpen = false
                        fx.reset()
                        app.audio.musicDuck = 1f
                        snap = fight.snapshot()
                        ghostP = 1f; ghostO = 1f
                    }
                }
                Cmd.Quit -> finish(abandoned = true)
            }
        }
    }

    private fun onTap() {
        when {
            snap.phase == FightPhase.INTRO && introActive -> endIntro()
            snap.phase == FightPhase.ROUND_BREAK -> fight.skip()
            snap.phase == FightPhase.ENDED -> if (endedMs > 800) finish(abandoned = false)
            snap.phase == FightPhase.USER_PAUSE -> menuOpen = true
            else -> openPauseMenu()
        }
    }

    private fun openPauseMenu() {
        if (snap.phase == FightPhase.ENDED || finishing) return
        fight.userPause(true)
        menuOpen = true
        app.audio.musicDuck = 0.3f
        announcer.stop()
    }

    private fun endIntro() {
        introActive = false
        announcer.stop()
        if (fight.snapshot().phase == FightPhase.INTRO) fight.skip()
    }

    private fun onPhaseChange() {
        val p = snap.phase
        if (p == prevPhase) return
        if (p == FightPhase.TRACKING_PAUSE || p == FightPhase.USER_PAUSE) app.audio.musicDuck = 0.3f
        else if (prevPhase == FightPhase.TRACKING_PAUSE || prevPhase == FightPhase.USER_PAUSE) app.audio.musicDuck = 1f
        if (p == FightPhase.ROUND_START && !musicStarted) startMusic()
        prevPhase = p
    }

    private fun startMusic() {
        if (musicStarted) return
        musicStarted = true
        val track = when {
            opponent.isBoss -> MusicTrack.BOSS
            opponent.league <= 1 -> MusicTrack.FIGHT_1
            opponent.league <= 3 -> MusicTrack.FIGHT_2
            else -> MusicTrack.FIGHT_3
        }
        app.audio.musicDuck = 1f
        app.audio.playMusic(track, loop = true)
    }

    private fun dispatchCue(e: FightEvent, announcerVolume: Float) {
        val cue = FightCues.forEvent(e, opponent.name, config.rounds, cueRng)
        for ((sfx, gain) in cue.sfx) app.audio.playSfx(sfx, gain)
        when (cue.haptic) {
            HapticCue.PUNCH -> app.haptics.punchLanded(cue.haptStrength, false)
            HapticCue.PUNCH_CRITICAL -> app.haptics.punchLanded(1f, true)
            HapticCue.BLOCKED -> app.haptics.blocked()
            HapticCue.HIT -> app.haptics.hitTaken(false)
            HapticCue.HIT_HEAVY -> app.haptics.hitTaken(true)
            HapticCue.KNOCKDOWN -> app.haptics.knockdown()
            HapticCue.WARNING -> app.haptics.warning()
            null -> {}
        }
        announcer.volume = announcerVolume
        cue.announce?.let { announcer.say(it, interrupt = cue.priority == AnnouncePriority.HIGH) }
    }

    private fun announceIntro() {
        announcer.volume = app.settings.settings.value.announcerVolume
        val o = opponent
        val weight = when (o.look.body) {
            BodyType.SKINNY -> "a feather-light one hundred and twenty-nine"
            BodyType.SHORT -> "a compact one hundred and eighteen"
            BodyType.ATHLETIC -> "a chiseled one hundred and sixty-eight"
            BodyType.HEAVY -> "a hefty two hundred and forty-one"
            BodyType.GIANT -> "a ground-shaking three hundred and twelve"
        }
        val player = app.profiles.activeProfile()?.name ?: "the challenger"
        announcer.sayQueued(listOf(
            if (o.isBoss) "Ladies and gentlemen! This is the championship bout!" else "Ladies and gentlemen! Are you ready to rumble... responsibly?",
            "In the red corner... hailing from ${o.hometown}... weighing in at $weight pounds...",
            "${o.name}! ${o.nickname}!",
            "And in the blue corner... the challenger... $player!",
        ))
    }

    private fun baseExcitement(): Float {
        val oh = snap.opponent.health / snap.opponent.maxHealth
        val ph = snap.player.health / snap.player.maxHealth
        val late = if (snap.round == snap.maxRounds) 0.15f else 0f
        return (0.2f + (1 - oh) * 0.35f + (1 - ph) * 0.2f + late).coerceIn(0f, 1f)
    }

    private fun musicIntensity(): Float {
        if (snap.phase == FightPhase.INTRO) return 0.15f
        val oh = snap.opponent.health / snap.opponent.maxHealth
        val ph = snap.player.health / snap.player.maxHealth
        val combo = min(1f, snap.comboCount / 6f)
        val clock = if (snap.phase == FightPhase.FIGHTING && snap.roundTimeLeftMs < 30_000) 0.15f else 0f
        val finalRound = if (snap.round == snap.maxRounds) 0.1f else 0f
        return (0.3f + (1 - oh) * 0.25f + (1 - ph) * 0.15f + combo * 0.2f + clock + finalRound).coerceIn(0f, 1f)
    }

    private fun updateGhosts(dt: Long) {
        val ph = snap.player.health / snap.player.maxHealth
        val oh = snap.opponent.health / snap.opponent.maxHealth
        if (ph >= ghostP) { ghostP = ph; ghostPHoldMs = 0 } else if ((ghostPHoldMs + dt).also { ghostPHoldMs = it } > 550) ghostP = max(ph, ghostP - dt * 0.0006f)
        if (oh >= ghostO) { ghostO = oh; ghostOHoldMs = 0 } else if ((ghostOHoldMs + dt).also { ghostOHoldMs = it } > 550) ghostO = max(oh, ghostO - dt * 0.0006f)
    }

    // ---- ending
    private fun finish(abandoned: Boolean) {
        if (finishing) return
        finishing = true
        val outcome = if (abandoned) FightOutcome.ABANDONED else snap.outcome
        val stats = fight.stats()
        if (abandoned) { app.audio.musicDuck = 1f; app.audio.stopMusic(); announcer.stop() }
        Thread({
            var unlocks = emptyList<String>()
            var update: ProfileUpdate? = null
            val record = request.origin in setOf("career", "exhibition") && !abandoned && !demo &&
                outcome != FightOutcome.NONE && config.mode != GameMode.TRAINING && config.mode != GameMode.ARCADE
            if (record) {
                try {
                    app.gameProfiles.update { p ->
                        Progression.recordFight(p, FightRecord(opponent.id, config.mode, config.difficulty, outcome, stats), System.currentTimeMillis())
                            .also { update = it }.profile
                    }
                } catch (t: Throwable) { Log.e(TAG, "recordFight failed", t) }
                update?.let { u ->
                    unlocks = buildList {
                        u.career?.beltAwarded?.let { add("BELT: $it") }
                        u.career?.newlyUnlocked?.forEach { add("NEW OPPONENT: ${it.name}") }
                        u.newAchievements.forEach { add("ACHIEVEMENT: ${it.name}") }
                        u.newCosmetics.forEach { add("UNLOCKED: ${it.name}") }
                    }
                }
            }
            FightHandoff.lastResult = FightResult(
                request = request, outcome = outcome, stats = stats, unlocks = unlocks,
                trackingAffected = stats.trackingPauses > 0, careerResult = update?.career,
            )
            Log.i(TAG, "Fight finished: outcome=$outcome score=${stats.score} pauses=${stats.trackingPauses} recorded=$record unlocks=$unlocks")
            isFinished = true
            _ui.value = _ui.value.copy(exit = if (abandoned) FightExit.QUIT else FightExit.RESULT)
        }, "haymaker-fight-finish").start()
    }

    companion object {
        const val INTRO_CARD_MS = 9000L
        const val ENDED_HOLD_MS = 6500L
    }
}
