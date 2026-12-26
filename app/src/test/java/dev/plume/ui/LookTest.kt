package dev.plume.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LookTest {
    @Test fun theSameLookIsEqual() {
        val a = lookOf()
        val b = lookOf()
        assertEquals(a, b)
        assertEquals(a.hashCode(), b.hashCode())
    }

    @Test fun aGradientStopChangeIsNotEqual() {
        val a = lookOf()
        assertNotEquals(a, a.copy(cardRestBottom = a.cardRestBottom + 1))
        assertNotEquals(a, a.copy(cardLitTop = a.cardLitTop + 1))
    }

    @Test fun theDarkLookIsComplete() {
        val dark = lookOf()
        assertTrue("always dark", dark.dark)
        assertEquals("dark ground", DARK_BG, dark.ground)
        assertEquals("dark ink", DARK_TEXT, dark.fg)
        assertEquals("dark cards at rest", 0xE60B0B0B.toInt() to 0xE6040404.toInt(), dark.cardRestTop to dark.cardRestBottom)
        assertEquals("dark cards lit", 0xF2141414.toInt() to 0xF2070707.toInt(), dark.cardLitTop to dark.cardLitBottom)
        assertEquals("rim light", listOf(0x17FFFFFF, 0x0AFFFFFF, 0x38FFFFFF, 0x17FFFFFF),
            listOf(dark.rimTop, dark.rimSide, dark.rimTopLit, dark.rimSideLit))
        assertEquals(0.3f, dark.bannerDim, 0f)
        assertTrue("the palette is opaque", dark.fg ushr 24 == 0xFF && dark.ground ushr 24 == 0xFF)
        assertTrue("focus lifts", dark.focus.lift > 1f)
        assertTrue("the gap stays positive", dark.space.gridGap > 0)
    }

    @Test fun tileRadiiFitTheLook() {
        val shape = lookOf().shape
        assertEquals("one corner for every tile", 8, shape.tileRadius)
        assertEquals("cards share the tiles' corner", 8, shape.cardRadius)
    }

    @Test fun theInkLadderFollowsDarkMode() {
        val dark = lookOf()
        assertEquals(0xFFFFFFFF.toInt(), dark.focusInk())
        assertEquals(DARK_TEXT, dark.fg)
        assertEquals(DARK_TEXT_2, dark.text2)
        assertEquals(dark.ink(1f), dark.fg)
    }
}
