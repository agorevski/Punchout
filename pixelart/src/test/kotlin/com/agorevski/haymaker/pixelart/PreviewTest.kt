package com.agorevski.haymaker.pixelart

import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/** Renders contact sheets when HAYMAKER_PREVIEW is set (to an output directory). */
class PreviewTest {
    private val out: File? = System.getenv("HAYMAKER_PREVIEW")?.let { File(it) }

    val looks = listOf(
        BoxerLook(),
        BoxerLook(body = BodyType.HEAVY, skin = 0xFFF0C8A0.toInt(), hair = HairStyle.MOHAWK, hairColor = 0xFFE03020.toInt(), facialHair = FacialHair.BEARD, trunks = 0xFF208040.toInt(), gloves = 0xFF2050D0.toInt(), accessory = Accessory.CHAIN),
        BoxerLook(body = BodyType.SKINNY, skin = 0xFF8A5A3A.toInt(), hair = HairStyle.AFRO, hairColor = 0xFF1A1010.toInt(), trunks = 0xFFE0C020.toInt(), trunkStripe = 0xFF202020.toInt(), gloves = 0xFFF0F0F0.toInt(), accessory = Accessory.HEADBAND, accessoryColor = 0xFFE02020.toInt()),
        BoxerLook(body = BodyType.GIANT, skin = 0xFFC08860.toInt(), hair = HairStyle.BALD, facialHair = FacialHair.HANDLEBAR, trunks = 0xFF702080.toInt(), gloves = 0xFF202020.toInt(), accessory = Accessory.VIKING_HELMET, accessoryColor = 0xFFC09030.toInt()),
        BoxerLook(body = BodyType.SHORT, skin = 0xFFF4D0B0.toInt(), hair = HairStyle.POMPADOUR, hairColor = 0xFF101010.toInt(), trunks = 0xFFD02060.toInt(), gloves = 0xFFFFC020.toInt(), accessory = Accessory.SUNGLASSES),
    )

    @Test
    fun opponents() {
        assumeTrue(out != null)
        for ((li, look) in looks.withIndex()) {
            val fb = FrontBoxer(look)
            val imgs = ArrayList<PixelImage>()
            for (pose in OpponentPose.values()) for (f in 0 until OpponentPoses.frameCount(pose)) imgs += fb.render(OpponentPoses.pose(pose, f))
            Preview.save(Preview.sheet(imgs, 12), File(out, "opp_$li.png"), 2)
        }
    }

    @Test
    fun players() {
        assumeTrue(out != null)
        val imgs = ArrayList<PixelImage>()
        for (look in listOf(looks[0], looks[2])) {
            val pb = PlayerBack(look)
            for (pose in PlayerPose.values()) for (f in 0 until PlayerPoses.frameCount(pose)) imgs += pb.render(PlayerPoses.pose(pose, f))
        }
        Preview.save(Preview.sheet(imgs, 14), File(out, "player.png"), 2)
        val big = looks.map { PlayerBack(it).render(PlayerPoses.pose(PlayerPose.IDLE, 0)) } + looks.map { PlayerBack(it).render(PlayerPoses.pose(PlayerPose.CROSS_RIGHT, 1)) }
        Preview.save(Preview.sheet(big, 5), File(out, "player_big.png"), 4)
    }

    @Test
    fun zoom() {
        assumeTrue(out != null)
        val sel = listOf(OpponentPose.IDLE to 0, OpponentPose.TELEGRAPH_LEFT to 3, OpponentPose.HIT_HEAD_LEFT to 0, OpponentPose.STUNNED to 1, OpponentPose.DOWN to 0, OpponentPose.VICTORY to 0)
        val imgs = listOf(looks[0], looks[2]).flatMap { l -> sel.map { (ps, f) -> FrontBoxer(l).render(OpponentPoses.pose(ps, f)) } }
        Preview.save(Preview.sheet(imgs, 6), File(out, "zoom.png"), 4)
    }

    @Test
    fun opponentsLarge() {
        assumeTrue(out != null)
        val imgs = looks.map { FrontBoxer(it).render(OpponentPoses.pose(OpponentPose.IDLE, 0)) } +
            looks.map { FrontBoxer(it).render(OpponentPoses.pose(OpponentPose.PUNCH_LEFT_HIGH, 1)) }
        Preview.save(Preview.sheet(imgs, 5), File(out, "opp_big.png"), 4)
    }

    @Test
    fun arenas() {
        assumeTrue(out != null)
        val sf = PixelArt.sprites
        val land = ArenaStyle.values().map { sf.arena(it, 320, 180) }
        Preview.save(Preview.sheet(land, 2, pad = 4), File(out, "arenas.png"), 2)
        val port = ArenaStyle.values().map { sf.arena(it, 180, 320) }
        Preview.save(Preview.sheet(port, 4, pad = 4), File(out, "arenas_portrait.png"), 1)
        // composed scene
        val scene = sf.arena(ArenaStyle.CHAMPIONSHIP, 320, 180)
        val ca = sf.crowdArea(320, 180)
        ImageOps.blit(scene, sf.crowd(ArenaStyle.CHAMPIONSHIP, ca[2], ca[3], 1, 1f), ca[0], ca[1])
        ImageOps.blit(scene, sf.arenaForeground(ArenaStyle.CHAMPIONSHIP, 320, 180)!!, 0, 0)
        val opp = sf.opponent(looks[1], OpponentPose.IDLE, 0)
        ImageOps.blit(scene, opp, 160 - opp.width / 2, 160 - opp.height)
        val pl = sf.player(looks[0], PlayerPose.IDLE, 0)
        ImageOps.blit(scene, pl, 160 - pl.width / 2, 180 - pl.height + 10, 0.85f)
        ImageOps.blit(scene, sf.referee(0), 240, 150 - 128)
        Preview.save(scene, File(out, "scene.png"), 4)
    }

    @Test
    fun misc() {
        assumeTrue(out != null)
        val sf = PixelArt.sprites
        val crowd = (0 until 4).map { sf.crowd(ArenaStyle.ARENA, 320, 44, it, it / 3f) }
        Preview.save(Preview.sheet(crowd, 1), File(out, "crowd.png"), 3)
        val fx = listOf("spark", "star", "sweat", "pow", "bam", "ko", "block", "whoosh", "combo", "zzz").flatMap { n -> (0 until sf.effectFrameCount(n)).map { sf.effect(n, it) } }
        Preview.save(Preview.sheet(fx, 8), File(out, "effects.png"), 4)
        Preview.save(sf.logo(320, 100), File(out, "logo.png"), 3, 0xFF202040.toInt())
        Preview.save(sf.logo(160, 48), File(out, "logo_small.png"), 4, 0xFF202040.toInt())
        val f = PixelArt.font
        val lines = listOf("HAYMAKER - ROUND 1", "The quick brown fox jumps!", "0123456789 +-/%()&#", "KNOCKOUT! \"WOW\" 'ok' ,.:;?")
        val imgs = lines.map { f.render(it, 0xFFFFFFFF.toInt()) } + PixelArt.fontLarge.render("FIGHT!", 0xFFFFE040.toInt())
        Preview.save(Preview.sheet(imgs, 1), File(out, "font.png"), 4)
        val refs = (0 until sf.refereeFrameCount()).map { sf.referee(it) }
        Preview.save(Preview.sheet(refs, 6), File(out, "referee.png"), 3)
        val ports = looks.map { sf.portrait(it, 64) } + looks.map { sf.portrait(it, 128) }
        Preview.save(Preview.sheet(ports, 5), File(out, "portraits.png"), 2)
    }

    @Test
    fun gallery() {
        assumeTrue(out != null)
        val sf = PixelArt.sprites
        val base = BoxerLook()
        val imgs = ArrayList<PixelImage>()
        Accessory.values().forEach { imgs += sf.portrait(base.copy(accessory = it, accessoryColor = 0xFFE03040.toInt()), 56) }
        HairStyle.values().forEach { imgs += sf.portrait(base.copy(hair = it, hairColor = 0xFF6A3818.toInt()), 56) }
        FacialHair.values().forEach { imgs += sf.portrait(base.copy(facialHair = it), 56) }
        listOf("robot", "clown", "tattoos", "scar", "zombie", "gold").forEach { imgs += sf.portrait(base.copy(signature = it), 56) }
        Preview.save(Preview.sheet(imgs, 10), File(out, "gallery.png"), 3)
        val sigs = listOf("robot", "clown", "tattoos", "scar", "zombie", "gold").map { sf.opponent(base.copy(signature = it), OpponentPose.IDLE, 0) }
        Preview.save(Preview.sheet(sigs, 6), File(out, "signatures.png"), 3)
    }

    @Test
    fun curated() {
        assumeTrue(out != null)
        val sf = PixelArt.sprites
        val cast = looks + BoxerLook(body = BodyType.ATHLETIC, skin = 0xFFB07850.toInt(), hair = HairStyle.LONG, hairColor = 0xFFE8D070.toInt(), trunks = 0xFF101010.toInt(), trunkStripe = 0xFFE0B020.toInt(), gloves = 0xFFE0B020.toInt(), accessory = Accessory.MASK, accessoryColor = 0xFF2080E0.toInt())
        val poses = listOf(OpponentPose.IDLE to 0, OpponentPose.TELEGRAPH_LEFT to 3, OpponentPose.PUNCH_RIGHT_HIGH to 1, OpponentPose.HIT_HEAD_LEFT to 0, OpponentPose.STUNNED to 1, OpponentPose.KNOCKDOWN to 3, OpponentPose.VICTORY to 0)
        val opp = cast.flatMap { l -> poses.map { (ps, f) -> sf.opponent(l, ps, f) } }
        Preview.save(Preview.sheet(opp, poses.size, pad = 4), File(out, "curated_opponents.png"), 2)
        val extras = ArrayList<PixelImage>()
        val logo = sf.logo(300, 64)
        val pl = listOf(PlayerPose.IDLE to 0, PlayerPose.JAB_LEFT to 1, PlayerPose.HOOK_RIGHT to 1, PlayerPose.UPPERCUT_LEFT to 1, PlayerPose.SLIP_RIGHT to 1, PlayerPose.VICTORY to 0).map { (ps, f) -> sf.player(looks[0], ps, f) }
        val por = cast.map { sf.portrait(it, 48) } + (0 until 6).map { sf.referee(it) }.let { listOf(it[2]) }
        val fx = listOf("spark" to 2, "pow" to 2, "ko" to 2, "block" to 1, "combo" to 2).map { (n, f) -> sf.effect(n, f) }
        val rows = listOf(Preview.sheet(listOf(logo), 1, pad = 4), Preview.sheet(pl, 6, pad = 4), Preview.sheet(por, 7, pad = 4), Preview.sheet(fx, 5, pad = 4))
        val w = rows.maxOf { it.width }; val h = rows.sumOf { it.height }
        val sheet = PixelImage(w, h); sheet.pixels.fill(0xFF4A5068.toInt())
        var y = 0
        for (r in rows) { ImageOps.blit(sheet, r, (w - r.width) / 2, y); y += r.height }
        extras += sheet
        Preview.save(sheet, File(out, "curated_extras.png"), 2)
    }
}
