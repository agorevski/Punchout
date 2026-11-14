package com.agorevski.haymaker.pixelart

/** ENTRY POINT for procedural pixel art. All instances are shared and thread-safe. */
object PixelArt {
    val sprites: SpriteFactory by lazy { ProceduralSpriteFactory() }
    /** 5x7 bitmap font with 1px drop shadow (glyphHeight = 8). */
    val font: PixelFont by lazy { BitmapFont(1) }
    /** 2x scaled variant (glyphHeight = 16) for titles/HUD. */
    val fontLarge: PixelFont by lazy { BitmapFont(2) }
    /** Shared frame cache backed by [sprites]. */
    val cache: SpriteCache by lazy { SpriteCache(sprites) }
}
