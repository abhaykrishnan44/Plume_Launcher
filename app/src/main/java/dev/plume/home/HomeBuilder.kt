package dev.plume.home

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextClock
import android.widget.TextView
import dev.plume.R
import dev.plume.ui.CrossfadeLabel
import dev.plume.ui.FittingLabel
import dev.plume.ui.SnapScrollView
import dev.plume.ui.Space
import dev.plume.ui.dp

/** A scroller's room past its row on each side, in dp: a focused tile or card grows into it unclipped. */
internal const val BLEED_SIDE = 16

/** A scroller's room above (and below) its row, in dp, for the focus rise. */
internal const val BLEED_TOP = 24

/** Classic home root padding, in dp (top, start, bottom, end). */
private const val PAD_TOP = 27
private const val PAD_SIDE = 48
private const val PAD_BOTTOM = 32

/** Builds the Classic Home layout directly into native views. */
internal object HomeBuilder {

    fun buildHome(ctx: Context, space: Space = Space()): ViewGroup {
        val root = LinearLayout(ctx).apply {
            id = R.id.content
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
            setPaddingRelative(ctx.dp(PAD_SIDE), ctx.dp(PAD_TOP), ctx.dp(PAD_SIDE), ctx.dp(PAD_BOTTOM))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        val header = FrameLayout(ctx).apply {
            clipChildren = false
            clipToPadding = false
            addView(LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                clipChildren = false
                clipToPadding = false
                addView(clockBlock(ctx), LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
                ))
                addView(LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    // Wrap-content bounds would clip the focused icon's 1.15x scale at bottom/start edge.
                    clipChildren = false
                    clipToPadding = false
                    LayoutInflater.from(ctx).inflate(R.layout.home_top_icons, this, true)
                }, LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
                ))
            }, FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ))
        }
        root.addView(header, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ))
        root.addView(View(ctx), LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, 0, 1f
        ))
        root.addView(appsBlock(ctx, space.gridGap), LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ))
        root.addView(cardsBlock(ctx, space), LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ))
        return root
    }

    private fun text(ctx: Context, family: String, sp: Float): TextView = TextView(ctx).apply {
        typeface = Typeface.create(family, Typeface.NORMAL)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        maxLines = 1
    }

    private fun clockBlock(ctx: Context): View = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        addView(TextClock(ctx).apply {
            id = R.id.clock
            typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 48f)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            includeFontPadding = false
            fontFeatureSettings = "tnum"
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        addView(TextClock(ctx).apply {
            id = R.id.date
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            fontFeatureSettings = "tnum"
        }, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = ctx.dp(2) })
    }

    private fun appsBlock(ctx: Context, gap: Int): View = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        clipChildren = false
        clipToPadding = false
        addView(text(ctx, "sans-serif-medium", 15f).apply {
            id = R.id.appsTitle
            visibility = View.GONE
        }, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = ctx.dp(8) })
        val out = ctx.dp(minOf(22, maxOf(0, PAD_SIDE - 12)))
        val side = minOf(ctx.dp(10), maxOf(0, ctx.dp(gap) - ctx.dp(2)))
        val corner = ctx.dp(18).toFloat()
        addView(FrameLayout(ctx).apply {
            clipChildren = true
            clipToPadding = true
            clipToOutline = true
            setPaddingRelative(ctx.dp(12), 0, ctx.dp(12), 0)
            setTag(R.id.appRow, corner)
            background = GradientDrawable().apply {
                cornerRadius = corner
                setColor(0xE614161B.toInt())
                setStroke(ctx.dp(1), 0x26FFFFFF)
            }
            addView(SnapScrollView(ctx, null).apply {
                id = R.id.appScroll
                isHorizontalScrollBarEnabled = false
                isVerticalScrollBarEnabled = false
                isHorizontalFadingEdgeEnabled = false
                clipToPadding = false
                clipToOutline = true
                setPaddingRelative(side, ctx.dp(BLEED_TOP), side, ctx.dp(12))
                addView(LinearLayout(ctx).apply {
                    orientation = LinearLayout.VERTICAL
                    clipChildren = false
                    clipToPadding = false
                    addView(LinearLayout(ctx).apply {
                        id = R.id.appRow
                        orientation = LinearLayout.HORIZONTAL
                        clipChildren = false
                        clipToPadding = false
                    }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
                    addView(FittingLabel(ctx).apply {
                        id = R.id.rowLabel
                        alpha = 0f
                        gravity = Gravity.CENTER
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    }, LinearLayout.LayoutParams(ctx.dp(200), ctx.dp(20)).apply { topMargin = ctx.dp(4) })
                    addView(LinearLayout(ctx).apply {
                        id = R.id.nameRow
                        orientation = LinearLayout.HORIZONTAL
                        visibility = View.GONE
                    }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = ctx.dp(4) })
                }, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            }, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            marginStart = -out
            marginEnd = -out
            topMargin = ctx.dp(-14)
            bottomMargin = ctx.dp(-14)
        })
    }

    private fun cardsBlock(ctx: Context, space: Space): View = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        clipChildren = false
        clipToPadding = false
        // Alpha must be set before WatchRow is constructed: it captures it as the title's resting alpha.
        addView(CrossfadeLabel(ctx).apply {
            id = R.id.watchTitle
            alpha = 0.7f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setText(R.string.continue_watching)
            visibility = View.GONE
        }, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = ctx.dp(10) })
        val side = minOf(BLEED_SIDE, space.gridGap)
        // The scroller pads 24 dp above its cards for the focus lift; the title gap is what shows above the cards.
        addView(SnapScrollView(ctx, null).apply {
            id = R.id.watchScroll
            isHorizontalScrollBarEnabled = false
            isVerticalScrollBarEnabled = false
            clipToPadding = false
            setPaddingRelative(ctx.dp(side), ctx.dp(BLEED_TOP), ctx.dp(side), ctx.dp(BLEED_TOP))
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                marginStart = -ctx.dp(minOf(side, PAD_SIDE))
                topMargin = ctx.dp(space.titleGap - BLEED_TOP)
                bottomMargin = ctx.dp(-BLEED_TOP)
                marginEnd = -ctx.dp(minOf(side, PAD_SIDE))
            }
            addView(LinearLayout(ctx).apply {
                id = R.id.watchRow
                orientation = LinearLayout.HORIZONTAL
                clipChildren = false
            }, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        })
    }
}
