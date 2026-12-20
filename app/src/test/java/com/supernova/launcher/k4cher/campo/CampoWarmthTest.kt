package com.supernova.launcher.k4cher.campo

import com.supernova.launcher.k4cher.CensorLevel
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class CampoWarmthTest {

    private val hour = 60L * 60 * 1000

    @Test
    fun `only censored apps warm the field`() {
        val byPackage = mapOf("insta" to hour, "notes" to 3 * hour, "web" to hour / 2)
        val levels = mapOf("notes" to CensorLevel.FREE, "web" to CensorLevel.HALF)
        val millis = CampoWarmth.censoredMillis(byPackage) { levels[it] ?: CensorLevel.CENSORED }
        assertEquals(hour, millis)
    }

    @Test
    fun `fraction runs from none to two hours and stops there`() {
        assertEquals(0f, CampoWarmth.fraction(0), 0f)
        assertEquals(0.5f, CampoWarmth.fraction(hour), 1e-6f)
        assertEquals(1f, CampoWarmth.fraction(2 * hour), 0f)
        assertEquals(1f, CampoWarmth.fraction(5 * hour), 0f)
        assertEquals(0f, CampoWarmth.fraction(-hour), 0f)
    }

    @Test
    fun `reading cools the field by as much as it lasts`() {
        assertEquals(0.5f, CampoWarmth.fraction(2 * hour, hour), 1e-6f)
        assertEquals(0f, CampoWarmth.fraction(hour, hour), 0f)
        // More reading than scrolling stays cool, never below.
        assertEquals(0f, CampoWarmth.fraction(hour, 3 * hour), 0f)
        assertEquals(1f, CampoWarmth.fraction(4 * hour, hour), 0f)
        assertEquals(0.25f, CampoWarmth.fraction(hour, hour / 2), 1e-6f)
    }

    @Test
    fun `only reading apps count as reading, whatever their level`() {
        val byPackage = mapOf("kindle" to hour, "insta" to 2 * hour, "moon" to hour / 4)
        val reading = setOf("kindle", "moon", "unused")
        assertEquals(hour + hour / 4, CampoWarmth.readingAppMillis(byPackage, reading::contains))
        assertEquals(0L, CampoWarmth.readingAppMillis(byPackage) { false })
    }

    @Test
    fun `blend reaches both ends and the middle`() {
        assertEquals(0xFF000000.toInt(), CampoWarmth.blend(0xFF000000.toInt(), 0xFFFFFFFF.toInt(), 0f))
        assertEquals(0xFFFFFFFF.toInt(), CampoWarmth.blend(0xFF000000.toInt(), 0xFFFFFFFF.toInt(), 1f))
        assertEquals(0xFF808080.toInt(), CampoWarmth.blend(0xFF000000.toInt(), 0xFFFFFFFF.toInt(), 0.5f))
        assertEquals(0x80FF0000.toInt(), CampoWarmth.blend(0x00FF0000, 0xFFFF0000.toInt(), 0.5f))
        // Out of range t is clamped.
        assertEquals(CampoWarmth.RUST, CampoWarmth.blend(CampoWarmth.COOL, CampoWarmth.RUST, 2f))
    }

    @Test
    fun `the field is cool at rest and rust on top when full`() {
        val cool = CampoWarmth.COOL
        assertArrayEquals(intArrayOf(cool, cool, cool), CampoWarmth.gradient(0f))
        val warm = CampoWarmth.gradient(1f)
        assertEquals(CampoWarmth.RUST, warm[0])
        assertEquals(cool, warm[2])
    }
}
