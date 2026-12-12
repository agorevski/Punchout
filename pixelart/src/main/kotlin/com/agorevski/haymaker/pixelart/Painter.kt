package com.agorevski.haymaker.pixelart

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** 2D point used by rigs and shapes. */
data class P(val x: Float, val y: Float) {
    operator fun plus(o: P) = P(x + o.x, y + o.y)
    operator fun minus(o: P) = P(x - o.x, y - o.y)
    operator fun times(s: Float) = P(x * s, y * s)
    fun len() = sqrt(x * x + y * y)
    fun norm(): P { val l = len(); return if (l < 1e-5f) P(0f, 1f) else P(x / l, y / l) }
    fun perp() = P(-y, x)
    fun lerp(o: P, t: Float) = P(x + (o.x - x) * t, y + (o.y - y) * t)
    fun mirrorX(cx: Float) = P(2 * cx - x, y)
}

fun p(x: Number, y: Number) = P(x.toFloat(), y.toFloat())

/** A rasterisable shape: returns a lighting value (dot of pseudo-normal with light), or NaN when outside. */
abstract class Shape {
    var bias = 0f
    var flat = Float.NaN
    abstract val minX: Float
    abstract val minY: Float
    abstract val maxX: Float
    abstract val maxY: Float
    abstract fun normal(x: Float, y: Float, out: FloatArray): Boolean

    /** Builder-style tweak: brighten (+) / darken (-) the shading of this shape. */
    fun bias(b: Float): Shape { bias = b; return this }
    fun flat(l: Float): Shape { flat = l; return this }
}

class EllipseShape(val cx: Float, val cy: Float, val rx: Float, val ry: Float, val rot: Float = 0f) : Shape() {
    private val c = cos(rot); private val s = sin(rot)
    private val ext = max(rx, ry)
    override val minX get() = cx - ext
    override val minY get() = cy - ext
    override val maxX get() = cx + ext
    override val maxY get() = cy + ext
    override fun normal(x: Float, y: Float, out: FloatArray): Boolean {
        val dx = x - cx; val dy = y - cy
        val u = (dx * c + dy * s) / rx
        val v = (-dx * s + dy * c) / ry
        val d = u * u + v * v
        if (d > 1f) return false
        // rotate normal back to image space
        out[0] = u * c - v * s; out[1] = u * s + v * c; out[2] = sqrt(max(0f, 1f - d))
        return true
    }
}

/** Tapered capsule from a (radius ra) to b (radius rb), shaded as a cylinder. */
class CapsuleShape(val a: P, val b: P, val ra: Float, val rb: Float) : Shape() {
    override val minX get() = min(a.x - ra, b.x - rb)
    override val minY get() = min(a.y - ra, b.y - rb)
    override val maxX get() = max(a.x + ra, b.x + rb)
    override val maxY get() = max(a.y + ra, b.y + rb)
    private val dx = b.x - a.x; private val dy = b.y - a.y
    private val l2 = max(1e-4f, dx * dx + dy * dy)
    override fun normal(x: Float, y: Float, out: FloatArray): Boolean {
        val t = (((x - a.x) * dx + (y - a.y) * dy) / l2).coerceIn(0f, 1f)
        val px = a.x + dx * t; val py = a.y + dy * t
        val r = ra + (rb - ra) * t
        val ex = (x - px) / r; val ey = (y - py) / r
        val d = ex * ex + ey * ey
        if (d > 1f) return false
        out[0] = ex; out[1] = ey; out[2] = sqrt(max(0f, 1f - d))
        return true
    }
}

/** Filled polygon with a dome-like pseudo normal based on its bounding box (or a fixed centre). */
class PolyShape(val pts: List<P>, val dome: Float = 0.8f) : Shape() {
    private val xs = pts.map { it.x }.toFloatArray()
    private val ys = pts.map { it.y }.toFloatArray()
    override val minX = xs.min()
    override val minY = ys.min()
    override val maxX = xs.max()
    override val maxY = ys.max()
    private val cx = (minX + maxX) / 2; private val cy = (minY + maxY) / 2
    private val hw = max(1f, (maxX - minX) / 2); private val hh = max(1f, (maxY - minY) / 2)
    override fun normal(x: Float, y: Float, out: FloatArray): Boolean {
        var inside = false
        var j = xs.size - 1
        for (i in xs.indices) {
            if ((ys[i] > y) != (ys[j] > y) && x < (xs[j] - xs[i]) * (y - ys[i]) / (ys[j] - ys[i]) + xs[i]) inside = !inside
            j = i
        }
        if (!inside) return false
        val u = ((x - cx) / hw * dome).coerceIn(-0.98f, 0.98f)
        val v = ((y - cy) / hh * dome).coerceIn(-0.98f, 0.98f)
        out[0] = u; out[1] = v; out[2] = sqrt(max(0.05f, 1f - u * u - v * v))
        return true
    }
}

enum class Blend { NORMAL, CLIP, BEHIND }

/** Collects shapes that are rasterised together as one outlined, shaded part. */
class PartBuilder {
    val shapes = ArrayList<Shape>(8)
    fun ellipse(cx: Number, cy: Number, rx: Number, ry: Number, rot: Float = 0f) =
        EllipseShape(cx.toFloat(), cy.toFloat(), rx.toFloat(), ry.toFloat(), rot).also { shapes += it }
    fun circle(c: P, r: Number) = ellipse(c.x, c.y, r, r)
    fun ellipse(c: P, rx: Number, ry: Number, rot: Float = 0f) = ellipse(c.x, c.y, rx, ry, rot)
    fun capsule(a: P, b: P, ra: Number, rb: Number = ra) = CapsuleShape(a, b, ra.toFloat(), rb.toFloat()).also { shapes += it }
    fun poly(vararg pts: P, dome: Float = 0.8f) = PolyShape(pts.toList(), dome).also { shapes += it }
    fun poly(pts: List<P>, dome: Float = 0.8f) = PolyShape(pts, dome).also { shapes += it }
    fun rect(x0: Number, y0: Number, x1: Number, y1: Number, dome: Float = 0.6f) =
        poly(p(x0, y0), p(x1, y0), p(x1, y1), p(x0, y1), dome = dome)
}

/**
 * Pixel-art painter on a [PixelImage]. Parts are rasterised from analytic shapes, lit with a fixed
 * top-left light, quantised onto a [Ramp] with ordered dithering, then given a 1px selective outline.
 */
class Painter(val img: PixelImage) {
    val w = img.width
    val h = img.height
    private val stampBuf = IntArray(w * h)
    private val lightBuf = FloatArray(w * h)
    private var stamp = 0
    private var lastStamp = -1
    private val tmp = FloatArray(3)
    private val covered = IntArray(w * h)
    private var coveredN = 0

    /** Global translation applied to all shape coordinates. */
    var ox = 0f
    var oy = 0f

    // light from top-left, toward the viewer
    private val lx = -0.52f
    private val ly = -0.62f
    private val lz = 0.59f

    /** Thresholds mapping light value to ramp indices 1..5 */
    var thDeep = 0.02f
    var thShadow = 0.36f
    var thLight = 0.70f
    var thHi = 0.88f

    /** Overhead key light falloff: light drops by [fallAmount] from [fallTop] to [fallBottom] (image y). */
    var fallTop = 0f
    var fallBottom = 1f
    var fallAmount = 0f

    fun part(
        ramp: Ramp,
        outline: Boolean = true,
        blend: Blend = Blend.NORMAL,
        dither: Float = 0.09f,
        rim: Int = 0,
        outlineColor: Int = 0,
        minShade: Int = 1,
        falloff: Boolean = true,
        build: PartBuilder.() -> Unit,
    ) {
        val pb = PartBuilder().apply(build)
        if (pb.shapes.isEmpty()) return
        stamp++
        coveredN = 0
        val fall = if (falloff) fallAmount else 0f
        val fallSpan = max(1f, fallBottom - fallTop)
        for (s in pb.shapes) {
            val x0 = max(0, floor(s.minX + ox).toInt())
            val y0 = max(0, floor(s.minY + oy).toInt())
            val x1 = min(w - 1, ceil(s.maxX + ox).toInt())
            val y1 = min(h - 1, ceil(s.maxY + oy).toInt())
            for (y in y0..y1) {
                val fy = y + 0.5f - oy
                for (x in x0..x1) {
                    val fx = x + 0.5f - ox
                    if (!s.normal(fx, fy, tmp)) continue
                    val i = y * w + x
                    if (blend == Blend.CLIP && Colors.alpha(img.pixels[i]) == 0) continue
                    if (blend == Blend.BEHIND && Colors.alpha(img.pixels[i]) != 0) continue
                    var l = if (!s.flat.isNaN()) s.flat else (tmp[0] * lx + tmp[1] * ly + tmp[2] * lz) + s.bias
                    if (fall != 0f && s.flat.isNaN()) l -= fall * ((y + 0.5f - fallTop) / fallSpan).coerceIn(0f, 1f)
                    if (stampBuf[i] != stamp) { stampBuf[i] = stamp; covered[coveredN++] = i }
                    lightBuf[i] = l
                }
            }
        }
        val px = img.pixels
        for (k in 0 until coveredN) {
            val i = covered[k]
            val x = i % w; val y = i / w
            var color: Int
            if (outline) {
                val up = y == 0 || stampBuf[i - w] != stamp
                val left = x == 0 || stampBuf[i - 1] != stamp
                val down = y == h - 1 || stampBuf[i + w] != stamp
                val right = x == w - 1 || stampBuf[i + 1] != stamp
                if (up || left || down || right) {
                    color = if (outlineColor != 0) outlineColor else if ((up || left) && !(down || right) && lightBuf[i] > thShadow) ramp.deep else ramp.outline
                    px[i] = color
                    continue
                }
                if (rim != 0) {
                    val r2 = x >= w - 2 || stampBuf[i + 2] != stamp
                    val d2 = y >= h - 2 || stampBuf[i + 2 * w] != stamp
                    if (r2 && lightBuf[i] < thLight && (rim > 0)) { px[i] = ramp.light; continue }
                    if (d2 && rim > 1 && lightBuf[i] < thLight) { px[i] = ramp.shadow; continue }
                }
            }
            val l = lightBuf[i] + (Dither.bayer(x, y) - 0.5f) * dither * 2f
            val idx = when {
                l < thDeep -> 1
                l < thShadow -> 2
                l < thLight -> 3
                l < thHi -> 4
                else -> 5
            }
            px[i] = ramp[max(minShade, idx)]
        }
        lastStamp = stamp
    }

    /** True if (x,y) belongs to the most recently drawn part. */
    fun inLast(x: Int, y: Int): Boolean = x in 0 until w && y in 0 until h && stampBuf[y * w + x] == lastStamp

    /** Pixel (with global offset) */
    fun px(x: Number, y: Number, c: Int) {
        val ix = floor(x.toFloat() + ox).toInt(); val iy = floor(y.toFloat() + oy).toInt()
        if (ix in 0 until w && iy in 0 until h) img.pixels[iy * w + ix] = if (Colors.alpha(c) == 255) c else Colors.over(img.pixels[iy * w + ix], c)
    }

    /** Pixel only if inside last part. */
    fun pxClip(x: Number, y: Number, c: Int) {
        val ix = floor(x.toFloat() + ox).toInt(); val iy = floor(y.toFloat() + oy).toInt()
        if (inLast(ix, iy) && !isEdgeOfLast(ix, iy)) img.pixels[iy * w + ix] = c
    }

    private fun isEdgeOfLast(x: Int, y: Int): Boolean =
        !inLast(x - 1, y) || !inLast(x + 1, y) || !inLast(x, y - 1) || !inLast(x, y + 1)

    fun line(a: P, b: P, c: Int, clip: Boolean = false) = line(a.x, a.y, b.x, b.y, c, clip)

    fun line(x0f: Float, y0f: Float, x1f: Float, y1f: Float, c: Int, clip: Boolean = false) {
        var x0 = floor(x0f).toInt(); var y0 = floor(y0f).toInt()
        val x1 = floor(x1f).toInt(); val y1 = floor(y1f).toInt()
        val dx = abs(x1 - x0); val dy = -abs(y1 - y0)
        val sx = if (x0 < x1) 1 else -1; val sy = if (y0 < y1) 1 else -1
        var err = dx + dy
        while (true) {
            if (clip) pxClip(x0, y0, c) else px(x0, y0, c)
            if (x0 == x1 && y0 == y1) break
            val e2 = 2 * err
            if (e2 >= dy) { err += dy; x0 += sx }
            if (e2 <= dx) { err += dx; y0 += sy }
        }
    }

    /** Quadratic bezier polyline. */
    fun curve(a: P, ctrl: P, b: P, c: Int, clip: Boolean = false) {
        val n = max(2, ((a - ctrl).len() + (ctrl - b).len()).roundToInt())
        var prev = a
        for (i in 1..n) {
            val t = i / n.toFloat()
            val q = a.lerp(ctrl, t).lerp(ctrl.lerp(b, t), t)
            if (i == 1) { if (clip) pxClip(prev.x, prev.y, c) else px(prev.x, prev.y, c) }
            if (floor(q.x) != floor(prev.x) || floor(q.y) != floor(prev.y)) {
                if (clip) pxClip(q.x, q.y, c) else px(q.x, q.y, c)
            }
            prev = q
        }
    }

    fun fillRect(x0: Int, y0: Int, x1: Int, y1: Int, c: Int) {
        val ax = (x0 + ox.toInt()).coerceAtLeast(0); val bx = (x1 + ox.toInt()).coerceAtMost(w - 1)
        val ay = (y0 + oy.toInt()).coerceAtLeast(0); val by = (y1 + oy.toInt()).coerceAtMost(h - 1)
        for (y in ay..by) for (x in ax..bx) {
            val i = y * w + x
            img.pixels[i] = if (Colors.alpha(c) == 255) c else Colors.over(img.pixels[i], c)
        }
    }

    /** Flat-filled ellipse without shading/outline. */
    fun fillEllipse(cx: Float, cy: Float, rx: Float, ry: Float, c: Int) {
        val x0 = floor(cx - rx).toInt(); val x1 = ceil(cx + rx).toInt()
        val y0 = floor(cy - ry).toInt(); val y1 = ceil(cy + ry).toInt()
        for (y in y0..y1) for (x in x0..x1) {
            val u = (x + 0.5f - cx) / rx; val v = (y + 0.5f - cy) / ry
            if (u * u + v * v <= 1f) px(x, y, c)
        }
    }

    /** Multiplies already-opaque pixels inside an ellipse by colour [mul] (cast/contact shadows keep their hue). */
    fun shadeEllipse(cx: Float, cy: Float, rx: Float, ry: Float, mul: Int) {
        val ex = cx + ox; val ey = cy + oy
        val x0 = max(0, floor(ex - rx).toInt()); val x1 = min(w - 1, ceil(ex + rx).toInt())
        val y0 = max(0, floor(ey - ry).toInt()); val y1 = min(h - 1, ceil(ey + ry).toInt())
        val mr = Colors.red(mul); val mg = Colors.green(mul); val mb = Colors.blue(mul)
        for (y in y0..y1) for (x in x0..x1) {
            val u = (x + 0.5f - ex) / rx; val v = (y + 0.5f - ey) / ry
            if (u * u + v * v > 1f) continue
            val i = y * w + x
            val src = img.pixels[i]
            if (Colors.alpha(src) == 255) img.pixels[i] = Colors.rgb(Colors.red(src) * mr / 255, Colors.green(src) * mg / 255, Colors.blue(src) * mb / 255)
        }
    }

    /** Adds a 1px outline of [c] around every opaque pixel (outer silhouette). */
    fun outlineSilhouette(c: Int) = ImageOps.outline(img, c)
}

object Dither {
    private val B4 = intArrayOf(0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5)
    fun bayer(x: Int, y: Int): Float = (B4[(y and 3) * 4 + (x and 3)] + 0.5f) / 16f

    /** True when a pixel should take the "upper" colour of a two-colour gradient at fraction t. */
    fun pick(x: Int, y: Int, t: Float): Boolean = t > bayer(x, y)
}

/** Deterministic hashing helpers for procedural variation. */
object Hash {
    fun int(vararg v: Int): Int {
        var h = 0x2545F491
        for (x in v) { h = h xor x; h *= 0x9E3779B1.toInt(); h = h xor (h ushr 15); h *= 0x85EBCA77.toInt(); h = h xor (h ushr 13) }
        return h
    }
    fun unit(vararg v: Int): Float = (int(*v) ushr 8) / 16777216f
    fun str(s: String): Int { var h = 17; for (ch in s) h = h * 31 + ch.code; return int(h) }
}
