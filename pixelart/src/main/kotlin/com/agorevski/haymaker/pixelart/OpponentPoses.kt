package com.agorevski.haymaker.pixelart

/**
 * Opponent pose keyframes. Sides follow the boxer's ANATOMICAL side (consistent with :motion):
 * the opponent faces the camera, so his LEFT hand is on SCREEN-RIGHT (rig index 1).
 * HIT_HEAD_LEFT = struck on the head by the player's LEFT punch (head snaps toward screen-right).
 * DODGE_LEFT = opponent moves to his left (screen-right).
 */
object OpponentPoses {
    private const val L = 1 // opponent's left hand -> screen right
    private const val R = 0

    fun frameCount(pose: OpponentPose): Int = when (pose) {
        OpponentPose.IDLE -> 4
        OpponentPose.GUARD -> 2
        OpponentPose.BLOCK_HIGH, OpponentPose.BLOCK_LOW -> 2
        OpponentPose.DODGE_LEFT, OpponentPose.DODGE_RIGHT, OpponentPose.DUCK -> 2
        OpponentPose.TELEGRAPH_LEFT, OpponentPose.TELEGRAPH_RIGHT, OpponentPose.TELEGRAPH_UPPER, OpponentPose.TELEGRAPH_SPECIAL -> 4
        OpponentPose.PUNCH_LEFT_HIGH, OpponentPose.PUNCH_RIGHT_HIGH, OpponentPose.PUNCH_LEFT_LOW, OpponentPose.PUNCH_RIGHT_LOW -> 3
        OpponentPose.UPPERCUT -> 3
        OpponentPose.SPECIAL -> 4
        OpponentPose.HIT_HEAD_LEFT, OpponentPose.HIT_HEAD_RIGHT, OpponentPose.HIT_BODY -> 2
        OpponentPose.STUNNED -> 4
        OpponentPose.KNOCKDOWN -> 4
        OpponentPose.DOWN -> 2
        OpponentPose.GETUP -> 4
        OpponentPose.TAUNT -> 4
        OpponentPose.VICTORY -> 4
        OpponentPose.DEFEATED -> 2
    }

    private fun guard(p: Pose, lowered: Float = 0f) {
        p.hand[0] = P(-0.39f, 0.2f + lowered); p.hand[1] = P(-0.39f, 0.2f + lowered)
    }

    fun pose(pose: OpponentPose, frame0: Int): Pose {
        val n = frameCount(pose)
        val f = ((frame0 % n) + n) % n
        val p = Pose()
        when (pose) {
            OpponentPose.IDLE -> {
                p.crouch = floatArrayOf(0f, 1f, 2f, 1f)[f]
                guard(p, 0.05f)
                p.hand[0] = p.hand[0] + P(0f, floatArrayOf(0f, 0.03f, 0.05f, 0.03f)[f])
                p.hand[1] = p.hand[1] + P(0f, floatArrayOf(0.04f, 0.02f, 0f, 0.02f)[f])
                p.face = Face.NEUTRAL
            }
            OpponentPose.GUARD -> { guard(p, -0.1f); p.crouch = 2f + f; p.face = Face.FOCUS }
            OpponentPose.BLOCK_HIGH -> {
                p.hands(-0.74f, -0.42f); p.scaleGloves(1.15f); p.crouch = 3f + f; p.dy = f.toFloat()
                p.face = Face.FOCUS; p.front[0] = true; p.front[1] = true
                p.headDy = 1f
            }
            OpponentPose.BLOCK_LOW -> {
                p.hand[0] = P(-0.62f, 0.28f); p.hand[1] = P(-0.55f, 0.2f); p.scaleGloves(1.05f)
                p.crouch = 4f + f; p.leanY = 2f; p.face = Face.ANGRY
            }
            OpponentPose.DODGE_LEFT, OpponentPose.DODGE_RIGHT -> {
                guard(p); p.lean = if (f == 0) 9f else 14f; p.crouch = 3f + f * 2; p.headDx = 2f + f; p.headTurn = 0.6f
                p.footDx[1] = 4f; p.face = Face.FOCUS
                if (pose == OpponentPose.DODGE_RIGHT) p.mirror()
            }
            OpponentPose.DUCK -> { guard(p, -0.05f); p.crouch = if (f == 0) 10f else 15f; p.leanY = 3f; p.headDy = 2f; p.footSpread = 4f; p.face = Face.FOCUS }
            OpponentPose.TELEGRAPH_LEFT, OpponentPose.TELEGRAPH_RIGHT -> {
                guard(p)
                val t = floatArrayOf(0.35f, 0.7f, 1f, 1f)[f]
                p.hand[L] = P(-0.39f + 0.84f * t, 0.2f - 0.5f * t)
                p.gloveScale[L] = 1f - 0.18f * t
                p.twist = -0.7f * t; p.lean = -5f * t; p.headDx = -2f * t; p.crouch = 2f + 2f * t
                p.face = Face.WINDUP; p.glint = f % 2 == 1
                p.hand[R] = P(-0.45f, -0.12f)
                if (pose == OpponentPose.TELEGRAPH_RIGHT) p.mirror()
            }
            OpponentPose.TELEGRAPH_UPPER -> {
                guard(p)
                val t = floatArrayOf(0.4f, 0.75f, 1f, 1f)[f]
                p.crouch = 3f + 9f * t; p.leanY = 3f * t; p.lean = -4f * t
                p.hand[R] = P(-0.1f + 0.15f * t, -0.1f + 0.7f * t); p.gloveScale[R] = 1f - 0.1f * t; p.gloveView[R] = GloveView.FIST
                p.twist = -0.4f * t; p.face = Face.WINDUP; p.glint = f % 2 == 1
            }
            OpponentPose.TELEGRAPH_SPECIAL -> {
                // windmill wind-up with charging aura
                val ang = floatArrayOf(200f, 270f, 340f, 270f)[f] * Math.PI.toFloat() / 180f
                p.hand[R] = P(-0.55f, -0.3f)
                p.hand[L] = P(0.15f + kotlin.math.cos(ang) * 0.55f, -0.25f + kotlin.math.sin(ang) * 0.6f)
                p.gloveScale[L] = 1.1f; p.twist = -0.5f; p.lean = -4f; p.crouch = 3f
                p.face = if (f % 2 == 0) Face.SHOUT else Face.WINDUP; p.glint = f % 2 == 1; p.aura = true
            }
            OpponentPose.PUNCH_LEFT_HIGH, OpponentPose.PUNCH_RIGHT_HIGH, OpponentPose.PUNCH_LEFT_LOW, OpponentPose.PUNCH_RIGHT_LOW -> {
                val low = pose == OpponentPose.PUNCH_LEFT_LOW || pose == OpponentPose.PUNCH_RIGHT_LOW
                guard(p)
                val t = floatArrayOf(0.5f, 1f, 0.6f)[f]
                val ty = if (low) 0.22f else -0.36f
                p.hand[L] = P(-0.39f - 0.29f * t, 0.2f + (ty - 0.2f) * t)
                p.gloveScale[L] = 1f + 0.8f * t
                p.gloveView[L] = GloveView.FIST
                p.straight[L] = t > 0.7f; p.front[L] = true; p.streak[L] = f == 1
                p.twist = 0.8f * t; p.lean = 3f * t; p.headDx = -2f * t; p.headTurn = -0.3f * t
                p.crouch = if (low) 3f + 4f * t else 2f
                p.leanY = if (low) 3f * t else 0f
                p.face = Face.ANGRY
                p.hand[R] = P(-0.48f, -0.3f)
                if (pose == OpponentPose.PUNCH_RIGHT_HIGH || pose == OpponentPose.PUNCH_RIGHT_LOW) p.mirror()
            }
            OpponentPose.UPPERCUT -> {
                guard(p)
                val hy = floatArrayOf(0.25f, -0.45f, -0.8f)[f]
                p.hand[R] = P(floatArrayOf(-0.35f, -0.62f, -0.5f)[f], hy)
                p.gloveScale[R] = floatArrayOf(1.2f, 1.75f, 1.4f)[f]
                p.gloveView[R] = GloveView.FIST; p.front[R] = true; p.streak[R] = f == 1
                p.crouch = floatArrayOf(8f, 1f, -2f)[f]; p.twist = -0.6f; p.lean = -3f
                p.headDx = 2f; p.face = if (f == 1) Face.SHOUT else Face.ANGRY
            }
            OpponentPose.SPECIAL -> {
                p.hand[R] = P(-0.5f, -0.25f)
                when (f) {
                    0 -> { p.hand[L] = P(0.35f, -0.85f); p.gloveScale[L] = 1.0f; p.twist = -0.7f; p.lean = -6f; p.face = Face.SHOUT; p.aura = true }
                    1 -> { p.hand[L] = P(-0.4f, -0.8f); p.gloveScale[L] = 1.5f; p.twist = 0f; p.front[L] = true; p.face = Face.SHOUT; p.aura = true; p.streak[L] = true }
                    2 -> { p.hand[L] = P(-0.75f, -0.32f); p.gloveScale[L] = 2.15f; p.twist = 0.9f; p.lean = 5f; p.front[L] = true; p.straight[L] = true; p.streak[L] = true; p.face = Face.ANGRY; p.aura = true; p.gloveView[L] = GloveView.FIST }
                    else -> { p.hand[L] = P(-0.6f, -0.1f); p.gloveScale[L] = 1.4f; p.twist = 0.4f; p.lean = 2f; p.front[L] = true; p.face = Face.GRIN }
                }
                p.crouch = 2f
            }
            OpponentPose.HIT_HEAD_LEFT, OpponentPose.HIT_HEAD_RIGHT -> {
                // struck by the player's left: head snaps toward screen-right
                p.hand[0] = P(-0.2f, 0.05f); p.hand[1] = P(0.1f, -0.05f)
                p.headDx = if (f == 0) 6f else 3f; p.headTurn = if (f == 0) 1f else 0.6f; p.headSquash = if (f == 0) 1f else 0.4f
                p.headDy = 1f; p.lean = if (f == 0) 5f else 3f; p.twist = 0.3f
                p.face = if (f == 0) Face.HURT_BIG else Face.HURT; p.spit = f == 0; p.sweat = 2; p.crouch = 3f
                if (pose == OpponentPose.HIT_HEAD_RIGHT) p.mirror()
            }
            OpponentPose.HIT_BODY -> {
                p.hand[0] = P(-0.15f, 0.25f); p.hand[1] = P(-0.15f, 0.25f)
                p.leanY = if (f == 0) 6f else 4f; p.crouch = if (f == 0) 6f else 4f; p.headDy = 3f
                p.face = Face.HURT_BIG; p.spit = f == 0; p.sweat = 2; p.footSpread = 2f
            }
            OpponentPose.STUNNED -> {
                p.hand[0] = P(0f, 0.32f); p.hand[1] = P(0.05f, 0.36f); p.gloveView[0] = GloveView.PALM_DOWN; p.gloveView[1] = GloveView.PALM_DOWN
                p.lean = floatArrayOf(-4f, 0f, 4f, 0f)[f]; p.headDx = floatArrayOf(-2f, 0f, 2f, 0f)[f]; p.headTurn = floatArrayOf(-0.4f, 0f, 0.4f, 0f)[f]
                p.crouch = 3f + (f % 2); p.face = Face.DIZZY; p.tongue = true; p.stars = f * 3
            }
            OpponentPose.KNOCKDOWN -> when (f) {
                0 -> { p.hand[0] = P(0.55f, -0.5f); p.hand[1] = P(0.6f, -0.4f); p.headDy = -2f; p.headSquash = 1f; p.face = Face.HURT_BIG; p.spit = true; p.sweat = 3; p.lean = 4f; p.headDx = 4f }
                1 -> { p.hand[0] = P(0.45f, -0.95f); p.hand[1] = P(0.5f, -0.85f); p.crouch = 14f; p.face = Face.KO; p.sweat = 2; p.lean = 6f; p.headDx = 3f }
                2 -> { p.lying = 1f; p.dy = 5f; p.face = Face.KO }
                else -> { p.lying = 1f; p.face = Face.KO; p.stars = 0 }
            }
            OpponentPose.DOWN -> { p.lying = 1f; p.face = Face.KO; p.stars = f * 4; p.headTurn = if (f == 0) -0.3f else 0.3f }
            OpponentPose.GETUP -> when (f) {
                0 -> { p.lying = 1f; p.face = Face.DIZZY; p.headTurn = 0.5f; p.stars = 2 }
                1 -> { p.kneel = 0; p.crouch = 20f; p.hand[0] = P(0.15f, 0.62f); p.hand[1] = P(-0.35f, 0.45f); p.gloveView[0] = GloveView.PALM_DOWN; p.gloveView[1] = GloveView.PALM_DOWN; p.leanY = 4f; p.headDy = 3f; p.face = Face.SAD; p.sweat = 2 }
                2 -> { p.crouch = 9f; p.hand[0] = P(-0.2f, 0.3f); p.hand[1] = P(-0.2f, 0.3f); p.face = Face.DIZZY; p.sweat = 1; p.lean = -2f }
                else -> { guard(p, 0.1f); p.crouch = 3f; p.face = Face.ANGRY }
            }
            OpponentPose.TAUNT -> {
                p.hand[R] = P(-0.2f, 0.28f)
                p.hand[L] = P(floatArrayOf(-0.35f, -0.25f, -0.35f, -0.25f)[f], floatArrayOf(-0.35f, -0.55f, -0.35f, -0.55f)[f])
                p.gloveView[L] = GloveView.PALM_DOWN
                p.headDx = if (f % 2 == 0) -1f else 1f; p.headTurn = if (f % 2 == 0) -0.2f else 0.2f
                p.crouch = (f % 2).toFloat(); p.face = if (f < 2) Face.SMUG else Face.LAUGH; p.lean = -2f
            }
            OpponentPose.VICTORY -> {
                if (f < 2) {
                    p.hand[0] = P(0.18f, if (f == 0) -1.0f else -0.9f); p.hand[1] = P(0.18f, if (f == 0) -1.0f else -0.9f)
                } else {
                    p.hand[L] = P(0.15f, if (f == 2) -1.02f else -0.95f); p.hand[R] = P(0.5f, -0.45f)
                }
                p.gloveView[0] = GloveView.FIST; p.gloveView[1] = GloveView.FIST
                p.crouch = if (f % 2 == 0) 0f else 2f; p.face = if (f % 2 == 0) Face.SHOUT else Face.LAUGH; p.headDy = -1f
            }
            OpponentPose.DEFEATED -> {
                p.kneel = 1; p.crouch = 20f; p.hand[0] = P(0.0f, 0.62f); p.hand[1] = P(0.05f, 0.6f)
                p.gloveView[0] = GloveView.PALM_DOWN; p.gloveView[1] = GloveView.PALM_DOWN
                p.leanY = 5f; p.headDy = 5f + f; p.face = Face.SAD; p.sweat = 3 - f; p.headTurn = -0.3f
            }
        }
        return p
    }
}
