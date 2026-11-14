package com.agorevski.haymaker.pixelart

/**
 * Original 5x7 bitmap font ("Haymaker Mono-ish", variable width) with drop shadow.
 * Lowercase letters render as small caps (5 rows, baseline aligned). Unknown characters render as '?'.
 */
class BitmapFont(val scale: Int = 1, val shadowOffset: Int = 1) : PixelFont {
    override val glyphHeight: Int get() = (CAP + shadowOffset) * scale
    val spacing = 1

    override fun measure(text: String): Int {
        if (text.isEmpty()) return 0
        val lines = text.split('\n')
        return lines.maxOf { line ->
            if (line.isEmpty()) 0 else (line.sumOf { glyph(it).w + spacing } - spacing + shadowOffset) * scale
        }
    }

    /** Height for (possibly multi-line) text. */
    fun measureHeight(text: String): Int {
        val n = text.count { it == '\n' } + 1
        return n * glyphHeight + (n - 1) * LINE_GAP * scale
    }

    override fun render(text: String, color: Int, shadow: Int): PixelImage {
        val w = maxOf(1, measure(text))
        val h = measureHeight(text)
        val img = PixelImage(w, h)
        drawInto(img, text, 0, 0, color, shadow)
        return img
    }

    /** Text with a 1px (scaled) outline all around instead of a drop shadow. */
    fun renderOutlined(text: String, color: Int, outline: Int): PixelImage {
        val inner = BitmapFont(scale, 0)
        val w = inner.measure(text) + 2 * scale
        val h = inner.measureHeight(text) + 2 * scale
        val img = PixelImage(maxOf(1, w), h)
        for (dy in -1..1) for (dx in -1..1) if (dx != 0 || dy != 0) inner.drawInto(img, text, scale + dx * scale, scale + dy * scale, outline, 0)
        inner.drawInto(img, text, scale, scale, color, 0)
        return img
    }

    /** Draws onto an existing image at (x, y) (top-left). */
    fun drawInto(img: PixelImage, text: String, x: Int, y: Int, color: Int, shadow: Int) {
        var cy = y
        for (line in text.split('\n')) {
            if (shadow != 0 && shadowOffset > 0) drawLine(img, line, x + shadowOffset * scale, cy + shadowOffset * scale, shadow)
            drawLine(img, line, x, cy, color)
            cy += glyphHeight + LINE_GAP * scale
        }
    }

    private fun drawLine(img: PixelImage, line: String, x0: Int, y0: Int, color: Int) {
        var x = x0
        for (ch in line) {
            val g = glyph(ch)
            for (r in g.rows.indices) {
                val row = g.rows[r]
                for (c in row.indices) if (row[c] != '.' && row[c] != ' ') {
                    for (sy in 0 until scale) for (sx in 0 until scale) {
                        val px = x + c * scale + sx; val py = y0 + (g.top + r) * scale + sy
                        if (px in 0 until img.width && py in 0 until img.height) img.pixels[py * img.width + px] = if (Colors.alpha(color) == 255) color else Colors.over(img.pixels[py * img.width + px], color)
                    }
                }
            }
            x += (g.w + spacing) * scale
        }
    }

    class Glyph(val rows: List<String>, val top: Int = 0) { val w = rows.maxOfOrNull { it.length } ?: 3 }

    companion object {
        const val CAP = 7
        const val LINE_GAP = 2

        fun glyph(ch: Char): Glyph = direct(ch) ?: fold(ch)?.let { direct(it) } ?: GLYPHS['?']!!

        private fun direct(ch: Char): Glyph? = GLYPHS[ch] ?: if (ch.isLowerCase()) GLYPHS[ch.uppercaseChar()]?.let { small(it) } else null

        /** Typographic punctuation and accented letters used in game text, folded to a drawable ASCII glyph. */
        private fun fold(ch: Char): Char? = when (ch) {
            '\u2014', '\u2013', '\u2012', '\u2212' -> '-'
            '\u2192' -> '>'
            '\u2190' -> '<'
            '\u2022', '\u00B7' -> '*'
            '\u2018', '\u2019' -> '\''
            '\u201C', '\u201D' -> '"'
            '\u2026' -> '.'
            '\u00A1' -> '!'
            '\u00BF' -> '?'
            else -> java.text.Normalizer.normalize(ch.toString(), java.text.Normalizer.Form.NFD).firstOrNull()?.takeIf { it != ch && it.code < 128 }
        }

        private val smallCache = HashMap<Glyph, Glyph>()
        private fun small(g: Glyph): Glyph = synchronized(smallCache) {
            smallCache.getOrPut(g) { if (g.rows.size == 7) Glyph(listOf(g.rows[0], g.rows[2], g.rows[3], g.rows[4], g.rows[6]), top = 2) else g }
        }

        private fun g(vararg rows: String) = Glyph(rows.toList())

        val GLYPHS: Map<Char, Glyph> = mapOf(
            'A' to g(".###.", "#...#", "#...#", "#####", "#...#", "#...#", "#...#"),
            'B' to g("####.", "#...#", "#...#", "####.", "#...#", "#...#", "####."),
            'C' to g(".####", "#....", "#....", "#....", "#....", "#....", ".####"),
            'D' to g("####.", "#...#", "#...#", "#...#", "#...#", "#...#", "####."),
            'E' to g("#####", "#....", "#....", "####.", "#....", "#....", "#####"),
            'F' to g("#####", "#....", "#....", "####.", "#....", "#....", "#...."),
            'G' to g(".####", "#....", "#....", "#.###", "#...#", "#...#", ".###."),
            'H' to g("#...#", "#...#", "#...#", "#####", "#...#", "#...#", "#...#"),
            'I' to g("###", ".#.", ".#.", ".#.", ".#.", ".#.", "###"),
            'J' to g("..###", "...#.", "...#.", "...#.", "...#.", "#..#.", ".##.."),
            'K' to g("#...#", "#..#.", "#.#..", "##...", "#.#..", "#..#.", "#...#"),
            'L' to g("#....", "#....", "#....", "#....", "#....", "#....", "#####"),
            'M' to g("#...#", "##.##", "#.#.#", "#.#.#", "#...#", "#...#", "#...#"),
            'N' to g("#...#", "##..#", "#.#.#", "#.#.#", "#..##", "#...#", "#...#"),
            'O' to g(".###.", "#...#", "#...#", "#...#", "#...#", "#...#", ".###."),
            'P' to g("####.", "#...#", "#...#", "####.", "#....", "#....", "#...."),
            'Q' to g(".###.", "#...#", "#...#", "#...#", "#.#.#", "#..#.", ".##.#"),
            'R' to g("####.", "#...#", "#...#", "####.", "#.#..", "#..#.", "#...#"),
            'S' to g(".####", "#....", "#....", ".###.", "....#", "....#", "####."),
            'T' to g("#####", "..#..", "..#..", "..#..", "..#..", "..#..", "..#.."),
            'U' to g("#...#", "#...#", "#...#", "#...#", "#...#", "#...#", ".###."),
            'V' to g("#...#", "#...#", "#...#", "#...#", ".#.#.", ".#.#.", "..#.."),
            'W' to g("#...#", "#...#", "#...#", "#.#.#", "#.#.#", "#.#.#", ".#.#."),
            'X' to g("#...#", "#...#", ".#.#.", "..#..", ".#.#.", "#...#", "#...#"),
            'Y' to g("#...#", "#...#", ".#.#.", "..#..", "..#..", "..#..", "..#.."),
            'Z' to g("#####", "....#", "...#.", "..#..", ".#...", "#....", "#####"),
            '0' to g(".###.", "#...#", "#..##", "#.#.#", "##..#", "#...#", ".###."),
            '1' to g(".#.", "##.", ".#.", ".#.", ".#.", ".#.", "###"),
            '2' to g(".###.", "#...#", "....#", "...#.", "..#..", ".#...", "#####"),
            '3' to g("####.", "....#", "....#", ".###.", "....#", "....#", "####."),
            '4' to g("...#.", "..##.", ".#.#.", "#..#.", "#####", "...#.", "...#."),
            '5' to g("#####", "#....", "####.", "....#", "....#", "#...#", ".###."),
            '6' to g(".###.", "#....", "#....", "####.", "#...#", "#...#", ".###."),
            '7' to g("#####", "....#", "...#.", "..#..", ".#...", ".#...", ".#..."),
            '8' to g(".###.", "#...#", "#...#", ".###.", "#...#", "#...#", ".###."),
            '9' to g(".###.", "#...#", "#...#", ".####", "....#", "....#", ".###."),
            ' ' to g("...", "...", "...", "...", "...", "...", "..."),
            '!' to g("#", "#", "#", "#", "#", ".", "#"),
            '?' to g(".###.", "#...#", "....#", "...#.", "..#..", ".....", "..#.."),
            '.' to g(".", ".", ".", ".", ".", ".", "#"),
            ',' to Glyph(listOf(".#", ".#", "#."), top = 5),
            ':' to g(".", ".", "#", ".", ".", "#", "."),
            ';' to Glyph(listOf(".#", "..", "..", ".#", "#."), top = 2),
            '\'' to g("#", "#", ".", ".", ".", ".", "."),
            '"' to g("#.#", "#.#", "...", "...", "...", "...", "..."),
            '-' to g("....", "....", "....", "####", "....", "....", "...."),
            '+' to g(".....", "..#..", "..#..", "#####", "..#..", "..#..", "....."),
            '/' to g("....#", "....#", "...#.", "..#..", ".#...", "#....", "#...."),
            '%' to g("##..#", "##..#", "...#.", "..#..", ".#...", "#..##", "#..##"),
            '(' to g(".#", "#.", "#.", "#.", "#.", "#.", ".#"),
            ')' to g("#.", ".#", ".#", ".#", ".#", ".#", "#."),
            '&' to g(".##..", "#..#.", "#.#..", ".#...", "#.#.#", "#..#.", ".##.#"),
            '#' to g(".#.#.", ".#.#.", "#####", ".#.#.", "#####", ".#.#.", ".#.#."),
            '*' to g(".....", "#.#.#", ".###.", "#####", ".###.", "#.#.#", "....."),
            '=' to g("....", "....", "####", "....", "####", "....", "...."),
            '_' to g("#####", ".....", ".....", ".....", ".....", ".....", "#####").let { Glyph(listOf("#####"), top = 6) },
            '<' to g("...#", "..#.", ".#..", "#...", ".#..", "..#.", "...#"),
            '>' to g("#...", ".#..", "..#.", "...#", "..#.", ".#..", "#..."),
            '[' to g("##", "#.", "#.", "#.", "#.", "#.", "##"),
            ']' to g("##", ".#", ".#", ".#", ".#", ".#", "##"),
            '$' to g("..#..", ".####", "#.#..", ".###.", "..#.#", "####.", "..#.."),
            '@' to g(".###.", "#...#", "#.###", "#.#.#", "#.###", "#....", ".###."),
            '~' to g(".....", ".....", ".#..#", "#.##.", ".....", ".....", "....."),
            '^' to g("..#..", ".#.#.", "#...#", ".....", ".....", ".....", "....."),
            '|' to g("#", "#", "#", "#", "#", "#", "#"),
            'a' to Glyph(listOf(".###.", "#...#", "#####", "#...#", "#...#"), top = 2),
            'b' to Glyph(listOf("####.", "#...#", "####.", "#...#", "####."), top = 2),
            'c' to Glyph(listOf(".####", "#....", "#....", "#....", ".####"), top = 2),
            'd' to Glyph(listOf("####.", "#...#", "#...#", "#...#", "####."), top = 2),
            'e' to Glyph(listOf("#####", "#....", "####.", "#....", "#####"), top = 2),
            'f' to Glyph(listOf("#####", "#....", "####.", "#....", "#...."), top = 2),
            'g' to Glyph(listOf(".####", "#....", "#..##", "#...#", ".###."), top = 2),
            'h' to Glyph(listOf("#...#", "#...#", "#####", "#...#", "#...#"), top = 2),
            'i' to Glyph(listOf("###", ".#.", ".#.", ".#.", "###"), top = 2),
            'j' to Glyph(listOf("..###", "...#.", "...#.", "#..#.", ".##.."), top = 2),
            'k' to Glyph(listOf("#..#.", "#.#..", "##...", "#.#..", "#..#."), top = 2),
            'l' to Glyph(listOf("#....", "#....", "#....", "#....", "#####"), top = 2),
            'm' to Glyph(listOf("#...#", "##.##", "#.#.#", "#...#", "#...#"), top = 2),
            'n' to Glyph(listOf("#...#", "##..#", "#.#.#", "#..##", "#...#"), top = 2),
            'o' to Glyph(listOf(".###.", "#...#", "#...#", "#...#", ".###."), top = 2),
            'p' to Glyph(listOf("####.", "#...#", "####.", "#....", "#...."), top = 2),
            'q' to Glyph(listOf(".###.", "#...#", "#.#.#", "#..#.", ".##.#"), top = 2),
            'r' to Glyph(listOf("####.", "#...#", "####.", "#..#.", "#...#"), top = 2),
            's' to Glyph(listOf(".####", "#....", ".###.", "....#", "####."), top = 2),
            't' to Glyph(listOf("#####", "..#..", "..#..", "..#..", "..#.."), top = 2),
            'u' to Glyph(listOf("#...#", "#...#", "#...#", "#...#", ".###."), top = 2),
            'v' to Glyph(listOf("#...#", "#...#", ".#.#.", ".#.#.", "..#.."), top = 2),
            'w' to Glyph(listOf("#...#", "#...#", "#.#.#", "#.#.#", ".#.#."), top = 2),
            'x' to Glyph(listOf("#...#", ".#.#.", "..#..", ".#.#.", "#...#"), top = 2),
            'y' to Glyph(listOf("#...#", ".#.#.", "..#..", "..#..", "..#.."), top = 2),
            'z' to Glyph(listOf("#####", "...#.", "..#..", ".#...", "#####"), top = 2),
            '\u2665' to g(".....", ".#.#.", "#####", "#####", ".###.", "..#..", "....."), // heart
            '\u2605' to g("..#..", "..#..", "#####", ".###.", ".###.", "##.##", "#...#"), // star
        )
    }
}
