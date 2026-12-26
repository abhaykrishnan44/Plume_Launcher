package dev.plume.home

import dev.plume.ui.Look

/** One megabyte of baked bitmaps. */
internal const val BAKED_BUDGET = 1 shl 20

/**
 * The key of a baked bitmap: the look's revision, the corner radius, and every colour the pixels are drawn with.
 */
private fun bakedKey(kind: String, rev: Int, radius: Int, vararg values: Int) =
    kind + " L" + rev + " r" + radius + values.joinToString("") { " " + it.toUInt().toString(16) }

/** The dark rimmed card: hairline rim, see-through or [solid]. */
internal fun rimBakeKey(look: Look, rev: Int, radius: Int, lit: Boolean, solid: Boolean) = bakedKey(
    "rim", rev, radius, if (lit) 1 else 0, if (solid) 1 else 0,
    look.rimTop, look.rimTopLit, look.rimSide, look.rimSideLit,
    if (lit) look.cardLitTop else look.cardRestTop, if (lit) look.cardLitBottom else look.cardRestBottom,
)
