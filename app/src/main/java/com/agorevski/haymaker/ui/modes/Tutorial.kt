package com.agorevski.haymaker.ui.modes

import com.agorevski.haymaker.game.DrillDefinition
import com.agorevski.haymaker.game.DrillPrompt
import com.agorevski.haymaker.game.DrillType
import com.agorevski.haymaker.motion.DefenseType
import com.agorevski.haymaker.motion.Hand
import com.agorevski.haymaker.motion.PunchType

data class TutorialStep(val id: String, val title: String, val coaching: String, val prompt: DrillPrompt, val reps: Int)

/** Interactive first-run tutorial: guard -> jab -> cross -> hook -> uppercut -> duck -> slip. */
object Tutorial {
    val steps: List<TutorialStep> = listOf(
        TutorialStep("guard", "GUARD UP", "Gloves up by your cheeks, elbows in. Hold it!", DrillPrompt.Defend(setOf(DefenseType.HIGH_GUARD), "GUARD UP"), 2),
        TutorialStep("jab", "JAB", "Snap your LEAD hand straight at the camera and bring it back.", DrillPrompt.ThrowPunch(PunchType.JAB), 3),
        TutorialStep("cross", "CROSS", "Rear hand straight out. Turn your hips into it.", DrillPrompt.ThrowPunch(PunchType.CROSS), 3),
        TutorialStep("hook", "HOOK", "Elbow up, swing the glove around from the side.", DrillPrompt.ThrowPunch(PunchType.HOOK), 3),
        TutorialStep("uppercut", "UPPERCUT", "Dip a little, then drive the glove UP under the chin.", DrillPrompt.ThrowPunch(PunchType.UPPERCUT), 3),
        TutorialStep("duck", "DUCK", "Bend your knees and drop your head, then come back up.", DrillPrompt.Defend(setOf(DefenseType.DUCK, DefenseType.WEAVE_LEFT, DefenseType.WEAVE_RIGHT), "DUCK"), 2),
        TutorialStep("slip", "SLIP", "Lean your head to the side (left or right) and back to center.", DrillPrompt.Defend(setOf(DefenseType.SLIP_LEFT, DefenseType.SLIP_RIGHT), "SLIP"), 2),
    )

    /** Single-prompt drill used to run one tutorial step through DrillSession (pause-on-loss included). */
    fun drillFor(step: TutorialStep): DrillDefinition = DrillDefinition(
        id = "tutorial_${step.id}", name = step.title, description = step.coaching, type = DrillType.PUNCH,
        durationMs = 30 * 60_000L, prompts = listOf(step.prompt), windowMs = 4000, restMinMs = 900, restMaxMs = 900,
    )
}

/** Step/rep bookkeeping for the tutorial (UI-free so it can be unit-tested). */
class TutorialFlow(val steps: List<TutorialStep> = Tutorial.steps) {
    var stepIndex: Int = 0; private set
    var reps: Int = 0; private set
    val step: TutorialStep? get() = steps.getOrNull(stepIndex)
    val isDone: Boolean get() = stepIndex >= steps.size

    /** Records a successful rep; returns true when this completed the current step. */
    fun onSuccess(): Boolean {
        val s = step ?: return false
        reps++
        if (reps >= s.reps) { advance(); return true }
        return false
    }

    fun skipStep() { if (!isDone) advance() }

    private fun advance() { stepIndex++; reps = 0 }
}

enum class PromptArrow { NONE, LEFT, RIGHT, DOWN, UP, FORWARD }

/** How to present a drill prompt: big call-out text, which player pose to show, and an arrow. */
data class PromptVisual(val callout: String, val pose: com.agorevski.haymaker.pixelart.PlayerPose, val arrow: PromptArrow)

object PromptVisuals {
    private fun handWord(h: Hand?) = when (h) { Hand.LEFT -> "LEFT "; Hand.RIGHT -> "RIGHT "; null -> "" }

    fun punchPose(type: PunchType, hand: Hand?): com.agorevski.haymaker.pixelart.PlayerPose {
        val left = when (hand) { Hand.LEFT -> true; Hand.RIGHT -> false; null -> type == PunchType.JAB || type == PunchType.HOOK || type == PunchType.BODY }
        return com.agorevski.haymaker.pixelart.PlayerPose.valueOf("${type.name}_${if (left) "LEFT" else "RIGHT"}")
    }

    fun of(p: DrillPrompt): PromptVisual = when (p) {
        is DrillPrompt.ThrowPunch -> PromptVisual(
            "${handWord(p.hand)}${p.type.name}!", punchPose(p.type, p.hand),
            when (p.type) { PunchType.UPPERCUT -> PromptArrow.UP; PunchType.BODY -> PromptArrow.DOWN; else -> PromptArrow.FORWARD },
        )
        is DrillPrompt.Defend -> defend(p.accepted, p.label)
        is DrillPrompt.ThrowCombo -> PromptVisual(p.sequence.joinToString("-") { it.name }, punchPose(p.sequence.first(), null), PromptArrow.FORWARD)
        is DrillPrompt.OnBeat -> PromptVisual("ON THE BEAT!", com.agorevski.haymaker.pixelart.PlayerPose.JAB_LEFT, PromptArrow.FORWARD)
    }

    private fun defend(accepted: Set<DefenseType>, label: String): PromptVisual {
        val t = accepted.firstOrNull() ?: DefenseType.HIGH_GUARD
        val pose = when (t) {
            DefenseType.SLIP_LEFT -> com.agorevski.haymaker.pixelart.PlayerPose.SLIP_LEFT
            DefenseType.SLIP_RIGHT -> com.agorevski.haymaker.pixelart.PlayerPose.SLIP_RIGHT
            DefenseType.DUCK, DefenseType.WEAVE_LEFT, DefenseType.WEAVE_RIGHT -> com.agorevski.haymaker.pixelart.PlayerPose.DUCK
            DefenseType.BODY_GUARD -> com.agorevski.haymaker.pixelart.PlayerPose.GUARD_BODY
            else -> com.agorevski.haymaker.pixelart.PlayerPose.GUARD_HIGH
        }
        val arrow = when {
            accepted.size > 1 && accepted.all { it == DefenseType.SLIP_LEFT || it == DefenseType.SLIP_RIGHT } -> PromptArrow.NONE
            t == DefenseType.SLIP_LEFT || t == DefenseType.WEAVE_LEFT -> PromptArrow.LEFT
            t == DefenseType.SLIP_RIGHT || t == DefenseType.WEAVE_RIGHT -> PromptArrow.RIGHT
            t == DefenseType.DUCK -> PromptArrow.DOWN
            else -> PromptArrow.NONE
        }
        return PromptVisual("$label!", pose, arrow)
    }

    /** Recognition-test prompt for a movement kind. */
    fun of(kind: com.agorevski.haymaker.motion.MovementKind): PromptVisual {
        val k = kind.name
        return runCatching { of(DrillPrompt.ThrowPunch(PunchType.valueOf(k))) }.getOrElse {
            val d = DefenseType.valueOf(k)
            defend(setOf(d), if (d == DefenseType.HIGH_GUARD) "GUARD UP" else k.replace('_', ' '))
        }
    }
}
