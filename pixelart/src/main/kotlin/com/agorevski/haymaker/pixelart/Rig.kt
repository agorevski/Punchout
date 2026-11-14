package com.agorevski.haymaker.pixelart

import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.sin

/** Body proportions per [BodyType]; all values in canvas pixels (front-view opponent scale). */
class Build(
    val type: BodyType,
    val w: Int, val h: Int,
    val headRx: Float, val headRy: Float, val jaw: Float,
    val neckHalf: Float, val neckLen: Float,
    val shoulderHalf: Float, val chestHalf: Float, val waistHalf: Float, val hipHalf: Float, val belly: Float,
    val torsoLen: Float,
    val upperArm: Float, val foreArm: Float, val armR: Float, val foreR: Float,
    val gloveR: Float,
    val trunksLen: Float, val thighLen: Float, val shinLen: Float, val legR: Float,
    val muscle: Float,
) {
    val cx get() = w / 2f
    val groundY get() = h - 2f
    val ankleY get() = groundY - 6f
    val hipY get() = ankleY - (thighLen + shinLen) * 0.96f
    val waistY get() = hipY - trunksLen * 0.42f
    val shoulderY get() = waistY - torsoLen
    val armLen get() = upperArm + foreArm

    /** Returns a uniformly scaled copy (used for the player's back view and referee). */
    fun scaled(s: Float, w: Int, h: Int) = Build(
        type, w, h, headRx * s, headRy * s, jaw, neckHalf * s, neckLen * s, shoulderHalf * s, chestHalf * s,
        waistHalf * s, hipHalf * s, belly, torsoLen * s, upperArm * s, foreArm * s, armR * s, foreR * s, gloveR * s,
        trunksLen * s, thighLen * s, shinLen * s, legR * s, muscle,
    )

    companion object {
        fun of(t: BodyType): Build = when (t) {
            BodyType.ATHLETIC -> Build(t, 96, 128, 12f, 13f, 0.55f, 5.5f, 4f, 25f, 19f, 13.5f, 14.5f, 0f, 30f, 15f, 14f, 5.6f, 4.8f, 10.5f, 20f, 16f, 15f, 6f, 1f)
            BodyType.SKINNY -> Build(t, 96, 128, 10.5f, 13.5f, 0.35f, 4f, 5f, 20f, 14f, 10f, 11f, 0f, 32f, 16f, 15f, 3.8f, 3.4f, 9.5f, 20f, 18f, 17f, 4.4f, 0.45f)
            BodyType.HEAVY -> Build(t, 108, 128, 13.5f, 12.5f, 1f, 9f, 1.5f, 29f, 26f, 26f, 22f, 1f, 30f, 14f, 13f, 7.2f, 6.2f, 11.5f, 18f, 13f, 13f, 8.4f, 0.3f)
            BodyType.GIANT -> Build(t, 128, 168, 13.5f, 15f, 0.9f, 9f, 5f, 35f, 28f, 20f, 21f, 0.15f, 42f, 20f, 19f, 8f, 7f, 14.5f, 26f, 21f, 20f, 9f, 1.2f)
            BodyType.SHORT -> Build(t, 96, 128, 13.5f, 13.5f, 0.75f, 7f, 2f, 23f, 19f, 16f, 16f, 0.2f, 24f, 11f, 11f, 5.6f, 5f, 10f, 16f, 11f, 10f, 6.6f, 0.8f)
        }
    }
}

enum class GloveView { GUARD, FIST, PALM_DOWN }

enum class Face { NEUTRAL, FOCUS, ANGRY, GRIN, LAUGH, HURT, HURT_BIG, DIZZY, KO, SAD, SHOUT, WINDUP, SMUG }

/** Per-frame pose description. Hand offsets are relative to the shoulder, in arm-length units, with +x = outward. */
class Pose {
    var dx = 0f
    var dy = 0f
    var crouch = 0f
    var lean = 0f
    var leanY = 0f
    var twist = 0f
    var headDx = 0f
    var headDy = 0f
    var headTurn = 0f
    var headSquash = 0f
    val hand = arrayOf(P(-0.35f, -0.55f), P(-0.35f, -0.55f))
    val gloveScale = floatArrayOf(1f, 1f)
    val gloveView = arrayOf(GloveView.GUARD, GloveView.GUARD)
    val straight = booleanArrayOf(false, false)
    val reach = floatArrayOf(1f, 1f)
    /** draw this arm in front of everything (punching toward viewer) */
    val front = booleanArrayOf(false, false)
    val streak = booleanArrayOf(false, false)
    var face = Face.NEUTRAL
    var glint = false
    var sweat = 0
    var stars = -1
    var aura = false
    var footSpread = 0f
    val footDx = floatArrayOf(0f, 0f)
    var kneel = -1
    var lying = 0f
    var flash = false
    var tongue = false
    var spit = false
    var blush = false

    fun hands(x: Float, y: Float) { hand[0] = P(x, y); hand[1] = P(x, y) }
    fun scaleGloves(s: Float) { gloveScale[0] = s; gloveScale[1] = s }

    /** Swaps screen sides (used to derive mirrored poses). */
    fun mirror(): Pose {
        dx = -dx; lean = -lean; twist = -twist; headDx = -headDx; headTurn = -headTurn
        swap(hand); swap(gloveView); swapF(gloveScale); swapB(straight); swapF(reach); swapB(front); swapB(streak); swapF(footDx)
        if (kneel >= 0) kneel = 1 - kneel
        return this
    }

    private fun <T> swap(a: Array<T>) { val t = a[0]; a[0] = a[1]; a[1] = t }
    private fun swapF(a: FloatArray) { val t = a[0]; a[0] = a[1]; a[1] = t }
    private fun swapB(a: BooleanArray) { val t = a[0]; a[0] = a[1]; a[1] = t }
}

/** Solved joint positions (index 0 = screen-left, 1 = screen-right). */
class Joints(
    val hip: P, val waist: P, val chest: P, val head: P,
    val sh: Array<P>, val el: Array<P>, val hand: Array<P>,
    val hipJ: Array<P>, val knee: Array<P>, val foot: Array<P>,
)

object Rig {
    fun solve(b: Build, pose: Pose): Joints {
        val cx = b.cx
        val hip = P(cx + pose.dx * 0.5f + pose.lean * 0.12f, b.hipY + pose.crouch + pose.dy * 0.5f)
        val maxLean = (b.w / 2f - b.shoulderHalf - b.armR * 1.6f - 1f).coerceAtLeast(2f)
        val lean = (pose.dx + pose.lean).coerceIn(-maxLean, maxLean)
        val chest = P(cx + lean, b.shoulderY + pose.crouch + pose.dy + pose.leanY)
        val waist = P(hip.x + (chest.x - hip.x) * 0.3f, b.waistY + pose.crouch + pose.dy * 0.7f + pose.leanY * 0.4f)
        val shw = b.shoulderHalf * (1f - 0.14f * kotlin.math.abs(pose.twist))
        val sh = arrayOf(
            P(chest.x - shw + pose.twist * 2f, chest.y + 3f + (if (pose.twist < 0) -pose.twist * 2f else 0f)),
            P(chest.x + shw + pose.twist * 2f, chest.y + 3f + (if (pose.twist > 0) pose.twist * 2f else 0f)),
        )
        val head = P(chest.x + pose.headDx, chest.y - b.neckLen - b.headRy * 0.78f + pose.headDy)
        val a = b.armLen
        val hand = Array(2) { i ->
            val sg = if (i == 0) -1f else 1f
            val raw = sh[i] + P(sg * pose.hand[i].x * a, pose.hand[i].y * a)
            // keep gloves inside the canvas
            val gr = b.gloveR * pose.gloveScale[i] + (if (pose.aura) 4.5f else 1.5f)
            P(raw.x.coerceIn(gr, b.w - gr), raw.y.coerceAtLeast(gr))
        }
        val el = Array(2) { i ->
            val sg = if (i == 0) -1f else 1f
            if (pose.straight[i]) sh[i].lerp(hand[i], 0.5f) + P(sg * 1.5f, 1.5f)
            else ik(sh[i], hand[i], b.upperArm * pose.reach[i], b.foreArm * pose.reach[i], sg, 0.8f)
        }.map { val m = b.armR * 1.15f + (if (pose.aura) 4.5f else 1.5f); P(it.x.coerceIn(m, b.w - m), it.y) }.toTypedArray()
        val hipJ = Array(2) { i -> P(hip.x + (if (i == 0) -1 else 1) * b.hipHalf * 0.55f, hip.y) }
        val foot = Array(2) { i -> P(cx + (if (i == 0) -1 else 1) * (b.hipHalf * 0.72f + pose.footSpread) + pose.footDx[i], b.ankleY) }
        // knees bend toward the viewer: keep only part of the lateral IK offset (foreshortening)
        val knee = Array(2) { i ->
            val k = ik(hipJ[i], foot[i], b.thighLen, b.shinLen, if (i == 0) -1f else 1f, 0.1f)
            val mid = hipJ[i].lerp(foot[i], b.thighLen / (b.thighLen + b.shinLen))
            P(mid.x + (k.x - mid.x) * 0.45f, k.y)
        }
        return Joints(hip, waist, chest, head, sh, el, hand, hipJ, knee, foot)
    }

    /** Two-bone IK; picks the bend that points outward ([out] sign) and down ([downW] weight). */
    fun ik(s: P, t: P, l1: Float, l2: Float, out: Float, downW: Float): P {
        val d = t - s
        var dist = d.len()
        if (dist >= l1 + l2 - 0.01f) return s + d.norm() * (l1 * dist / (l1 + l2))
        dist = dist.coerceAtLeast(kotlin.math.abs(l1 - l2) + 0.01f)
        val ca = ((l1 * l1 + dist * dist - l2 * l2) / (2 * l1 * dist)).coerceIn(-1f, 1f)
        val ang = acos(ca)
        val base = kotlin.math.atan2(d.y, d.x)
        val e1 = s + P(cos(base + ang), sin(base + ang)) * l1
        val e2 = s + P(cos(base - ang), sin(base - ang)) * l1
        val sc1 = out * e1.x + downW * e1.y
        val sc2 = out * e2.x + downW * e2.y
        return if (sc1 >= sc2) e1 else e2
    }
}
