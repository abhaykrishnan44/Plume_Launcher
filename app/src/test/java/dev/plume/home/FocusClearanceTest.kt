package dev.plume.home

import dev.plume.ui.lookOf
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A focused tile or card at the edge of its scroller must not be clipped. The scrollers bleed 16 dp at the start
 * and end and 24 dp on top, with clipToPadding = false.
 */
class FocusClearanceTest {
    private fun check(part: String, size: String, w: Float, h: Float, lift: Float, gap: Float, rise: Int) {
        val grow = focusGrow(lift, gap, w, BLEED_SIDE.toFloat())
        val side = w * (grow - 1) / 2
        val riseDp = focusRise(h, grow, CLASSIC_RISE.toFloat(), rise, BLEED_TOP.toFloat())
        val top = h * (grow - 1) / 2 + riseDp
        assertTrue(
            "$part $size: side reach %.2f dp exceeds $BLEED_SIDE dp (w=%.2f, grow=%.4f)".format(side, w, grow),
            side <= minOf(BLEED_SIDE.toFloat(), gap),
        )
        assertTrue(
            "$part $size: top reach %.2f dp exceeds $BLEED_TOP dp (h=%.2f, grow=%.4f, rise=%.2f)".format(top, h, grow, riseDp),
            top <= BLEED_TOP,
        )
    }

    @Test fun classicTilesStayInsideTheScrollerBleed() {
        val s = lookOf()
        val gap = s.space.gridGap
        val g = gap.toFloat()
        val lift = s.focus.lift
        val rise = s.focus.rise
        val bannerLift = partLift(lift, BANNER_LIFT)

        val standardW = (864 - g * 7) / 8
        val largestW = (864 - g * 3) / 4
        val largestH = 76 * largestW / standardW
        check("icon", "Standard", standardW, 76f, lift, g, rise)
        check("icon", "Largest", largestW, largestH, lift, g, rise)
        check("banner", "Standard", standardW, standardW * 9 / 16, bannerLift, g, rise)
        check("banner", "Largest", largestW, largestW * 9 / 16, bannerLift, g, rise)

        val across = fitAcross(864, 180, gap, 4)
        val cardW = (864 - g * (across - 1)) / across
        check("card", "across=$across", cardW, cardW / 2, partLift(lift, CARD_LIFT), g, rise)
    }

    @Test fun cardsStayBelowTheTitleGap() {
        val (w, h) = 204f to 102f
        val grow = focusGrow(partLift(1.25f, CARD_LIFT), 32f, w, BLEED_SIDE.toFloat())
        val top = h * (grow - 1) / 2 + focusRise(h, grow, CLASSIC_RISE.toFloat(), 16, 8f)
        assertTrue("card top reach %.2f dp exceeds the 8 dp title gap".format(top), top <= 8f)
    }
}
