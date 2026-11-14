package com.agorevski.haymaker.pixelart

import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO

/** Writes contact sheets for visual review (run via PreviewTest with -Dhaymaker.preview=dir). */
object Preview {
    fun save(img: PixelImage, file: File, scale: Int = 1, bg: Int = 0) {
        val s = ImageOps.scale(img, scale)
        val bi = BufferedImage(s.width, s.height, BufferedImage.TYPE_INT_ARGB)
        val px = if (bg != 0) IntArray(s.pixels.size) { Colors.over(bg, s.pixels[it]) } else s.pixels
        bi.setRGB(0, 0, s.width, s.height, px, 0, s.width)
        file.parentFile.mkdirs()
        ImageIO.write(bi, "png", file)
    }

    /** Grid of images, each cell sized to max w/h, with background. */
    fun sheet(images: List<PixelImage>, cols: Int, bg: Int = 0xFF4A5068.toInt(), pad: Int = 2): PixelImage {
        val cw = images.maxOf { it.width } + pad; val ch = images.maxOf { it.height } + pad
        val rows = (images.size + cols - 1) / cols
        val out = PixelImage(cw * cols + pad, ch * rows + pad)
        out.pixels.fill(bg)
        images.forEachIndexed { i, im ->
            val x = pad + (i % cols) * cw + (cw - pad - im.width) / 2
            val y = pad + (i / cols) * ch + (ch - pad - im.height)
            ImageOps.blit(out, im, x, y)
        }
        return out
    }
}
