package dev.plume.ui

internal const val DARK_TEXT = 0xFFF5F5F5.toInt()
internal const val DARK_TEXT_2 = 0xFF7A7A7A.toInt() // values, unfocused rows, supporting text
internal const val DARK_BG = 0xFF000000.toInt() // home ground, settings panel, inset boxes

/** Type sizes in sp: the lines under the clock, and the row titles. The clock's own size and face stay with its prefs. */
internal data class Face(
    val dateSize: Int = 15, val weatherSize: Int = 15, val featuredSize: Int = 15,
    val appsTitleSize: Int = 15, val rowTitleSize: Int = 14, val tileLabelSize: Int = 13,
)

/** Gaps in dp: between tiles, and from the Continue watching title to its cards (the visible space, not the box). */
internal data class Space(val gridGap: Int = 16, val titleGap: Int = 16)

/** Corners in dp. */
internal data class Shape(val tileRadius: Int = 8, val cardRadius: Int = 8)

/** Focus motion: the lift factor, the rise in dp and the duration in ms. */
internal data class Focus(val lift: Float = 1.08f, val rise: Int = 4, val duration: Long = 160)

/** The dark palette, typography, gaps, corners, and focus motion for Home. */
internal data class Look(
    val fg: Int,
    val ground: Int,
    val cardRestTop: Int,
    val cardRestBottom: Int,
    val cardLitTop: Int,
    val cardLitBottom: Int,
    val rimTop: Int,
    val rimSide: Int,
    val rimTopLit: Int,
    val rimSideLit: Int,
    val sheenTop: Int,
    val sheenBottom: Int,
    val bannerDim: Float,
    val type: Face = Face(),
    val space: Space = Space(),
    val shape: Shape = Shape(),
    val focus: Focus = Focus(),
) {
    val dark: Boolean get() = true

    /** The settings' ink ladder: [fg] at alpha [a]. */
    fun ink(a: Float) = (fg and 0xFFFFFF) or ((a * 255).toInt() shl 24)
    fun restInk() = ink(.82f)
    fun valueInk(focused: Boolean = false) = ink(if (focused) .85f else .56f)
    fun focusInk() = 0xFFFFFFFF.toInt()
    fun iconInk(focused: Boolean) = if (focused) focusInk() else ink(.7f)

    /** Supporting text. */
    val text2 get() = DARK_TEXT_2
}

/** The single dark look used throughout Plume. */
internal fun lookOf(): Look = Look(
    fg = DARK_TEXT,
    ground = DARK_BG,
    cardRestTop = 0xE60B0B0B.toInt(), cardRestBottom = 0xE6040404.toInt(),
    cardLitTop = 0xF2141414.toInt(), cardLitBottom = 0xF2070707.toInt(),
    // Dark mode reads as cards because their edge catches light, brightest along the top: white at 9%, 4%, 22% and 9%.
    rimTop = 0x17FFFFFF, rimSide = 0x0AFFFFFF, rimTopLit = 0x38FFFFFF, rimSideLit = 0x17FFFFFF,
    sheenTop = 0x40FFFFFF, sheenBottom = 0x00FFFFFF,
    bannerDim = 0.3f, // black laid over a colour banner at rest, so the selected one stands out
)
