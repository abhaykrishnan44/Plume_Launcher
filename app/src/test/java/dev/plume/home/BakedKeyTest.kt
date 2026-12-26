package dev.plume.home

import dev.plume.ui.lookOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BakedKeyTest {
    private val look = lookOf()
    private val rev = 4
    private val radius = 8

    @Test fun aRimColourChangeBakesAgain() {
        val key = rimBakeKey(look, rev, radius, lit = false, solid = false)
        assertNotEquals("the top rim", key, rimBakeKey(look.copy(rimTop = 0x40FFFFFF), rev, radius, false, false))
        assertNotEquals("the lit top rim", key, rimBakeKey(look.copy(rimTopLit = 0x60FFFFFF), rev, radius, false, false))
        assertNotEquals("the side rim", key, rimBakeKey(look.copy(rimSide = 0x20FFFFFF), rev, radius, false, false))
        assertNotEquals("the lit side rim", key, rimBakeKey(look.copy(rimSideLit = 0x40FFFFFF), rev, radius, false, false))
    }

    @Test fun anOversizeEntryStaysCacheableAlone() {
        val cache = BakedCache<ByteArray>(1024) { it.size }
        cache["big"] = ByteArray(4096)
        assertTrue("kept: evicting it would rebake on every draw", "big" in cache)
        cache["small"] = ByteArray(128)
        assertTrue("a second entry evicts the oversize oldest first", "big" !in cache && "small" in cache)
    }

    @Test fun aRadiusChangeBakesAgain() {
        assertNotEquals(rimBakeKey(look, rev, 8, false, false), rimBakeKey(look, rev, 12, false, false))
    }

    @Test fun anIdenticalLookKeepsItsKey() {
        val other = lookOf()
        assertEquals(rimBakeKey(look, rev, radius, true, false), rimBakeKey(other, rev, radius, true, false))
        assertNotEquals("a new revision rebakes", rimBakeKey(look, rev, radius, false, false), rimBakeKey(look, rev + 1, radius, false, false))
    }

    @Test fun theCacheEvictsOldestFirstAndNeverExceedsAMegabyte() {
        assertEquals(1024 * 1024, BAKED_BUDGET)
        val cache = BakedCache<ByteArray>(BAKED_BUDGET) { it.size }
        val chunk = 200 * 1024
        repeat(10) {
            cache["k$it"] = ByteArray(chunk)
            assertTrue("${cache.size} entries: ${cache.values.sumOf { c -> c.size }} bytes", cache.values.sumOf { c -> c.size } <= BAKED_BUDGET)
        }
        assertEquals("five chunks fit", 5, cache.size)
        assertTrue("the newest stay", "k9" in cache && "k8" in cache)
        assertTrue("the oldest went first", "k0" !in cache && "k4" !in cache)
    }
}
