package com.agorevski.haymaker.pixelart

import kotlin.math.roundToInt

/** Image utilities: scaling, flipping, tinting, compositing. All return new images unless noted. */
object ImageOps {
    fun copy(src: PixelImage) = PixelImage(src.width, src.height, src.pixels.copyOf())

    /** Nearest-neighbour scale by an integer factor. */
    fun scale(src: PixelImage, factor: Int): PixelImage {
        require(factor >= 1)
        if (factor == 1) return copy(src)
        val out = PixelImage(src.width * factor, src.height * factor)
        for (y in 0 until out.height) {
            val sy = y / factor
            for (x in 0 until out.width) out.pixels[y * out.width + x] = src.pixels[sy * src.width + x / factor]
        }
        return out
    }

    /** Nearest-neighbour resize to an arbitrary size. */
    fun resize(src: PixelImage, width: Int, height: Int): PixelImage {
        val out = PixelImage(width, height)
        for (y in 0 until height) {
            val sy = (y * src.height / height).coerceIn(0, src.height - 1)
            for (x in 0 until width) {
                val sx = (x * src.width / width).coerceIn(0, src.width - 1)
                out.pixels[y * width + x] = src.pixels[sy * src.width + sx]
            }
        }
        return out
    }

    fun flipH(src: PixelImage): PixelImage {
        val out = PixelImage(src.width, src.height)
        for (y in 0 until src.height) for (x in 0 until src.width)
            out.pixels[y * src.width + x] = src.pixels[y * src.width + (src.width - 1 - x)]
        return out
    }

    /** Replaces exact colours (alpha preserved from source mapping). */
    fun paletteSwap(src: PixelImage, mapping: Map<Int, Int>): PixelImage {
        val out = copy(src)
        for (i in out.pixels.indices) mapping[out.pixels[i]]?.let { out.pixels[i] = it }
        return out
    }

    /** Blends every opaque pixel toward [color] by [amount] (0..1), keeping alpha. */
    fun tint(src: PixelImage, color: Int, amount: Float): PixelImage {
        val out = copy(src)
        for (i in out.pixels.indices) {
            val c = out.pixels[i]
            val a = Colors.alpha(c)
            if (a == 0) continue
            out.pixels[i] = Colors.withAlpha(Colors.lerp(c, color, amount), a)
        }
        return out
    }

    /** Silhouette flash used for hit frames. */
    fun flashWhite(src: PixelImage, amount: Float = 0.85f): PixelImage = tint(src, Colors.WHITE, amount)

    /** Solid-colour silhouette (e.g. for shadows). */
    fun silhouette(src: PixelImage, color: Int): PixelImage {
        val out = PixelImage(src.width, src.height)
        for (i in src.pixels.indices) if (Colors.alpha(src.pixels[i]) != 0) out.pixels[i] = Colors.withAlpha(color, Colors.alpha(color) * Colors.alpha(src.pixels[i]) / 255)
        return out
    }

    /** Multiplies alpha by [alpha] (0..1). */
    fun fade(src: PixelImage, alpha: Float): PixelImage {
        val out = copy(src)
        for (i in out.pixels.indices) {
            val c = out.pixels[i]
            out.pixels[i] = Colors.withAlpha(c, (Colors.alpha(c) * alpha).roundToInt())
        }
        return out
    }

    /** Alpha-composites [src] onto [dst] in place at (x,y). */
    fun blit(dst: PixelImage, src: PixelImage, x: Int, y: Int, alpha: Float = 1f) {
        for (sy in 0 until src.height) {
            val dy = y + sy
            if (dy !in 0 until dst.height) continue
            for (sx in 0 until src.width) {
                val dx = x + sx
                if (dx !in 0 until dst.width) continue
                var c = src.pixels[sy * src.width + sx]
                if (Colors.alpha(c) == 0) continue
                if (alpha < 1f) c = Colors.withAlpha(c, (Colors.alpha(c) * alpha).roundToInt())
                val i = dy * dst.width + dx
                dst.pixels[i] = Colors.over(dst.pixels[i], c)
            }
        }
    }

    /** Crops a region (out-of-bounds pixels become transparent). */
    fun crop(src: PixelImage, x: Int, y: Int, width: Int, height: Int): PixelImage {
        val out = PixelImage(width, height)
        for (yy in 0 until height) for (xx in 0 until width) {
            val sx = x + xx; val sy = y + yy
            if (sx in 0 until src.width && sy in 0 until src.height) out.pixels[yy * width + xx] = src.pixels[sy * src.width + sx]
        }
        return out
    }

    /** In place: adds a 1px outline of [color] around opaque pixels (4-connected). */
    fun outline(img: PixelImage, color: Int) {
        val w = img.width; val h = img.height
        val src = img.pixels.copyOf()
        for (y in 0 until h) for (x in 0 until w) {
            val i = y * w + x
            if (Colors.alpha(src[i]) != 0) continue
            val n = (x > 0 && Colors.alpha(src[i - 1]) > 0) || (x < w - 1 && Colors.alpha(src[i + 1]) > 0) ||
                (y > 0 && Colors.alpha(src[i - w]) > 0) || (y < h - 1 && Colors.alpha(src[i + w]) > 0)
            if (n) img.pixels[i] = color
        }
    }

    /** Bounding box of opaque pixels: [minX, minY, maxX, maxY] or null when empty. */
    fun bounds(img: PixelImage): IntArray? {
        var x0 = Int.MAX_VALUE; var y0 = Int.MAX_VALUE; var x1 = -1; var y1 = -1
        for (y in 0 until img.height) for (x in 0 until img.width) if (Colors.alpha(img.pixels[y * img.width + x]) != 0) {
            if (x < x0) x0 = x; if (x > x1) x1 = x; if (y < y0) y0 = y; if (y > y1) y1 = y
        }
        return if (x1 < 0) null else intArrayOf(x0, y0, x1, y1)
    }
}
