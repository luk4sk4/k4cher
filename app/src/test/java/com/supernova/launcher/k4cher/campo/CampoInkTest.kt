package com.supernova.launcher.k4cher.campo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CampoInkTest {

    private val size = 30
    private val white = 0xFFFFFFFF.toInt()
    private val blue = 0xFF3F6FB0.toInt()
    private val shadow = 0x33000000

    private fun picture(paint: (x: Int, y: Int) -> Int) = IntArray(size * size) { paint(it % size, it / size) }

    private fun plus(x: Int, y: Int) = (x in 14..15 && y in 9..20) || (y in 14..15 && x in 9..20)

    @Test
    fun aWhiteGlyphOnATileWithAShadowKeepsOnlyTheGlyph() {
        val icon = picture { x, y ->
            when {
                plus(x, y) -> white
                x in 6..23 && y in 6..23 -> blue
                x > y -> shadow
                else -> 0
            }
        }

        val ink = requireNotNull(CampoInk.of(icon, size, size))
        assertEquals(255, ink[15 * size + 15])
        assertEquals(0, ink[7 * size + 7])
        assertEquals(0, ink[2 * size + 27])
    }

    @Test
    fun aDarkGlyphOnALightTileIsTakenFromTheDarkParts() {
        val icon = picture { x, y ->
            when {
                plus(x, y) -> blue
                x in 3..26 && y in 3..26 -> white
                else -> 0
            }
        }

        val ink = requireNotNull(CampoInk.of(icon, size, size))
        assertEquals(255, ink[15 * size + 15])
        assertEquals(0, ink[5 * size + 5])
    }

    @Test
    fun aFlatPictureHasNoInk() {
        assertNull(CampoInk.of(picture { _, _ -> blue }, size, size))
    }

    @Test
    fun cleaningDropsAFaintGlowAndKeepsTheSolidGlyph() {
        val alpha = IntArray(size * size) { i -> if (plus(i % size, i / size)) 255 else 0x19 }

        val solid = requireNotNull(CampoInk.clean(alpha, size, size))
        assertEquals(255, solid[15 * size + 15])
        assertEquals(0, solid[5 * size + 5])
        assertNull(CampoInk.clean(IntArray(size * size) { 0x19 }, size, size))
    }
}
