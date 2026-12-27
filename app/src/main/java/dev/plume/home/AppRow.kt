package dev.plume.home

import dev.plume.MainActivity.Companion.ROW_TILE_MAX
import dev.plume.MainActivity.Companion.ROW_TILE_MIN
import dev.plume.MainActivity.Companion.ROW_TILES
import dev.plume.MainActivity.Companion.DECELERATE
import dev.plume.MainActivity.Companion.ROW_ALIGN
import dev.plume.MainActivity.Companion.EDIT_KEYS
import dev.plume.MainActivity.Companion.HDMI
import dev.plume.MainActivity.Companion.INK_MARK
import android.app.ActivityOptions
import android.content.Intent
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.provider.Settings
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import dev.plume.MainActivity
import dev.plume.R
import dev.plume.home.App
import dev.plume.home.AppPictures
import dev.plume.home.Prog
import dev.plume.home.appTile
import dev.plume.home.fitInk
import dev.plume.home.iconStyleOf
import dev.plume.home.inRow
import dev.plume.home.ink
import dev.plume.home.isBannerStyle
import dev.plume.home.pinsAfterSourcesUpdate
import dev.plume.home.sortApps
import dev.plume.home.style
import dev.plume.home.tile
import dev.plume.remote.Remap
import dev.plume.ui.fittingLabel
import dev.plume.ui.FittingLabel
import dev.plume.ui.ancestor
import dev.plume.ui.dp
import java.io.IOException
import java.lang.ref.WeakReference
import dev.plume.settings.renderSettings

/**
 * Item [index]'s width when [across] items with [gap] between fill [box]: the share, plus one of the leftover pixels for
 * the first items of each run of [across]. Any [across] items in a row and their gaps then fill the box exactly, so the
 * next item starts past its edge, and the last of a run never takes a leftover pixel.
 */
internal fun shareWidth(box: Int, across: Int, gap: Int, index: Int): Int {
    val n = across.coerceAtLeast(1)
    val inner = box - gap * (n - 1)
    return inner / n + if (index % n < inner % n) 1 else 0
}

/**
 * Whether row tiles built at base width [built] need a rebuild at base width [base]: the base sets the row scale baked
 * into the tiles and their height. When only the leftover pixels move (see [shareWidth]), the tiles are resized in place.
 */
internal fun rowNeedsRebuild(built: Int, base: Int) = built != base

/**
 * Swaps the children at [i] and [j] together with their LayoutParams. A remove-and-insert would rotate the
 * tiles between them: their child indices (the saved order) would move while their params (the visual place)
 * stayed, so the two orders would disagree after a non-adjacent move. Swapping both keeps the
 * first tile's margin-less params on whichever tile lands first.
 */
internal fun swapChildren(row: ViewGroup, i: Int, j: Int) {
    if (i == j) return
    val a = row.getChildAt(i)
    val b = row.getChildAt(j)
    val lp = a.layoutParams
    a.layoutParams = b.layoutParams
    b.layoutParams = lp
    val lo = minOf(i, j)
    val hi = maxOf(i, j)
    row.removeViewAt(hi)
    row.removeViewAt(lo)
    row.addView(if (j == lo) a else b, lo)
    row.addView(if (j == hi) a else b, hi)
}

class AppRow(private val a: MainActivity, internal val host: ViewGroup?, private val scroll: View?) {
    internal var lastApp: View? = null
    internal var editing = false
    internal var grabbed: View? = null
        private set
    internal var moveOnce = false // moving one app from the hold menu: OK places it and editing ends
    private var rowBase = -1 // the base tile width the row was built at

    init {
        if (host != null) scroll?.addOnLayoutChangeListener { view, left, _, right, _, oldLeft, _, oldRight, _ ->
            // Not mid-move: a rebuild would drop the grabbed tile.
            if (!editing && right - left != oldRight - oldLeft && view.width > view.paddingLeft + view.paddingRight) {
                // Row tiles bake the row scale (from the base width) into their insides: a new base needs a rebuild.
                // Not when the scroller wraps its tiles: its width would follow theirs and the two would chase each other.
                val wraps = view.layoutParams.width == ViewGroup.LayoutParams.WRAP_CONTENT
                if (wraps || host.childCount == 0) return@addOnLayoutChangeListener
                if (rowNeedsRebuild(rowBase, rowTileWidth())) renderApps()
                else for (i in 0 until host.childCount) {
                    val tile = host.getChildAt(i)
                    val w = rowWidth(i)
                    if (tile.layoutParams.width != w) tile.layoutParams = tile.layoutParams.apply { width = w }
                }
            }
        }
    }

    /** The app tile whose tag is [key], or null. */
    internal fun viewFor(key: String): View? {
        val appRow = host ?: return null
        return (0 until appRow.childCount).map { appRow.getChildAt(it) }.firstOrNull { it.tag == key }
    }

    internal fun first(): View? = host?.getChildAt(0)

    /** The tile focus enters the row on: the last one focus was on while it is still there, else the first. */
    internal fun entry(): View? =
        lastApp?.takeIf { it.isAttachedToWindow && it.parent === host } ?: first()

    /** Rule 1 inside the row: Left and Right step it; both ends wrap around. */
    internal fun step(v: View, key: Int): View? {
        val appRow = host ?: return null
        val at = appRow.indexOfChild(v)
        val count = appRow.childCount
        if (at !in 0 until count) return null
        val to = when (key) {
            KeyEvent.KEYCODE_DPAD_LEFT -> if (at == 0) count - 1 else at - 1
            KeyEvent.KEYCODE_DPAD_RIGHT -> if (at == count - 1) 0 else at + 1
            else -> return null
        }
        return appRow.getChildAt(to)
    }

    /** §4.5's apps row: its scroller's content (less the focus-lift bleed) is the box, and its own edges stay on Down. */
    internal fun stop() = Stop<View>(
        id = APPS_ID,
        box = { contentBox(a.layout.appScroll)?.takeIf { appTileCount() > 0 } },
        entry = { _, _ -> entry() },
        owns = { v -> v.parent === host },
        step = { v, key -> step(v, key) },
        edge = { v, key -> when (key) {
            KeyEvent.KEYCODE_DPAD_DOWN -> v // no row below the apps (no cards): focus stays
            else -> null
        } },
    )

    /** The apps, and the inputs pinned to the row: the entries the row and All apps are made of. */
    internal fun listed(): List<App> = with(a) { apps + sources.filter { it.pkg in pinnedInputs() } }

    /** Once: after an update, the inputs in the row stay pinned, and the inputs drop out of row_hidden, where only apps go now. */
    internal fun moveInputsToSources(inputs: List<App>) {
        with(a) {
            val hidden = rowHiddenSet()
            val info = packageManager.getPackageInfo(packageName, 0)
            val pins = if (info.firstInstallTime == info.lastUpdateTime) pinnedInputs() // a new install: no tile to keep
                else pinsAfterSourcesUpdate(inputs.map { it.pkg to it.offline }, hidden, pinnedInputs())
            prefs.edit()
                .putStringSet("inputs_pinned", pins)
                .putStringSet("row_hidden", hidden.filterNot { it.startsWith(HDMI) }.toSet())
                .putBoolean("inputs_moved", true)
                .apply()
        }
    }

    internal fun sortedApps(): List<App> = with(a) { sortApps(listed(), prefs, { it.pkg }, { it.label }) }

    /**
     * Every app, logo only, on the same 8-column grid as the Continue Watching cards (one card = two
     * tiles), so 8 show at once and the row scrolls for the rest. All apps and Settings are in the top bar.
     */
    internal fun rowAlign() = with(a) { prefs.getString("row_align", null)?.takeIf { it in ROW_ALIGN } ?: "left" }

    /**
     * A row shorter than the screen sits left, centred or right. A longer row always starts at the left:
     * centred, the scroller would push its first tiles out of reach.
     */
    internal fun alignRow() {
        with(a) {
            val content = host?.parent as? View ?: return
            (content.layoutParams as FrameLayout.LayoutParams).gravity =
                if (appTileCount() > rowTiles()) Gravity.START else ROW_ALIGN[rowAlign()]!!.second
            content.requestLayout()
        }
    }

    internal fun renderApps() {
        with(a) {
            val appRow = host ?: return
            val focusedTag = currentFocus?.tag
            // Rebuilds can happen in the background (an app or HDMI device added); only take focus if the row had it.
            // First fill after a cold start takes focus even when Android gave the default focus to the top bar:
            // the top bar sits inside content, so a hasFocus guard there would always block the first tile.
            val firstFill = appRow.childCount == 0
            val takeFocus = currentFocus == null || currentFocus?.parent === appRow || firstFill
            val gap = dp(look.space.gridGap)
            rowBase = rowTileWidth()
            // Heights come from the base width (the last of a run, which takes no leftover pixel): one row, one height.
            val width = rowTileWidth()
            val tileH = if (isBannerStyle(iconStyle())) width * 9 / 16 else (dp(76) * rowScale()).toInt()
            // Keep the fixed dock around appScroll in sync with corner radius and row height.
            layout.appScroll?.apply {
                val side = minOf(dp(10), maxOf(0, gap - dp(2)))
                if (paddingLeft != side || paddingRight != side) {
                    setPaddingRelative(side, dp(BLEED_TOP), side, dp(12))
                }
                val dock = parent as? FrameLayout
                if (dock != null) {
                    val corner = dp(maxOf(16, look.shape.tileRadius + 6)).toFloat()
                    if (dock.background == null || dock.getTag(R.id.appRow) != corner) {
                        dock.setTag(R.id.appRow, corner)
                        dock.background = GradientDrawable().apply {
                            cornerRadius = corner
                            setColor(0xE614161B.toInt())
                            setStroke(dp(1), 0x26FFFFFF)
                        }
                    }
                    val targetBottom = dp(-14) + maxOf(0, dp(76) - tileH) / 2
                    val lp = dock.layoutParams as LinearLayout.LayoutParams
                    if (lp.bottomMargin != targetBottom) {
                        lp.bottomMargin = targetBottom
                        dock.requestLayout()
                    }
                }
            }
            val lastTag = lastApp?.tag as? String // the rebuilt row remembers the same app, even when focus is elsewhere
            appRow.removeAllViews()
            val hidden = rowHiddenSet()
            val tiles = sortedApps().filter { inRow(it.pkg, hidden, it.extra) }.map {
                appTile(it, labeled = false, forceName = false)
            }
            if (tiles.isEmpty()) return showNames()
            tiles.forEachIndexed { i, t ->
                t.id = View.generateViewId()
                val params = LinearLayout.LayoutParams(rowWidth(i), tileH).apply { if (i > 0) marginStart = gap }
                appRow.addView(t, params)
                val own = t.onFocusChangeListener
                t.setOnFocusChangeListener { v, _ ->
                    val focused = showsFocus(v)
                    own.onFocusChange(v, focused)
                    if (focused) lastApp = v
                    showRowLabel(v, focused)
                }
            }
            lastApp = lastTag?.let { viewFor(it) }
            showNames()
            alignRow()
            if (takeFocus) (tiles.firstOrNull { it.tag == focusedTag } ?: tiles[0]).requestFocus()
            restoreAppScroll() // a recreate's saved apps scroll lands once the tiles exist, focus ref or not
            if (!prefs.getBoolean("tip_move", false)) {
                prefs.edit().putBoolean("tip_move", true).apply()
                toast(getString(R.string.tip_move), long = true)
            }
        }
    }

    /** Home row names: "focus" (under the focused tile only), "always" (in every tile) or "never". */
    internal fun rowNames() = with(a) { prefs.getString("names", null) ?: "focus" }

    /** "mono", "colour" or "banner". The old on/off "colour_icons" decides until a style has been picked. */
    internal fun iconStyle() = with(a) { iconStyleOf(prefs.getString("icon_style", null), prefs.getBoolean("colour_icons", false)) }

    internal fun colourIcons() = iconStyle().let { it == "colour" || it == "banner" } // a monochrome banner row keeps the marks grey too

    /** A brand or app colour made deep enough to carry a white mark. */
    internal fun deepen(c: Int) = with(a) { Color.rgb((Color.red(c) * 0.6f).toInt(), (Color.green(c) * 0.6f).toInt(), (Color.blue(c) * 0.6f).toInt()) }

    /** How many tiles fit across the home row (4..10; fewer = larger). Falls back to legacy "row_size" names. */
    internal fun rowTiles(): Int = with(a) {
        if (prefs.contains("row_tiles")) return@with prefs.getInt("row_tiles", ROW_TILES).coerceIn(ROW_TILE_MIN, ROW_TILE_MAX)
        when (prefs.getString("row_size", null)) {
            "largest" -> 4
            "large" -> 6
            else -> ROW_TILES
        }
    }

    /**
     * The grid the tiles fill. The row wraps its tiles, so its own width is theirs: the scroller's inner width is the
     * area they fill. Before the first layout neither is known and the screen formula is, as it always was.
     */
    internal fun gridWidth() = with(a) {
        scroll?.let { it.width - it.paddingLeft - it.paddingRight }?.takeIf { it > 0 }
            ?: (resources.displayMetrics.widthPixels - dp(96))
    }

    /** Width of a home row tile: [across] of them fill the row, eight at Standard size. */
    internal fun rowTileWidth(across: Int = rowTiles()) = (gridWidth() - a.dp(a.look.space.gridGap) * (across - 1)) / across

    internal fun bannerWidth(): Int? = rowTileWidth().takeIf { it > 0 }

    /** Row tile [index]'s width: [rowTileWidth] plus its leftover pixel, so a run of tiles fills the row exactly. */
    private fun rowWidth(index: Int) = shareWidth(gridWidth(), rowTiles(), a.dp(a.look.space.gridGap), index)

    /** How much bigger the row's tiles are than at Standard size: their height and the space around the mark grow with it. */
    internal fun rowScale() = rowTileWidth().toFloat() / rowTileWidth(ROW_TILES)

    /**
     * Apple TV style: the app's own banner fills the tile, rounded. Only when the banner is at least as wide as a
     * Standard-size tile, or it would be upscaled and soft (4K); null then, and the tile shows the app's mark as usual.
     * Large and Largest stretch a banner of that width a little (most are 320 px, Largest is ~400 px on a 1080p TV).
     */
    internal fun appBanner(app: App): Drawable? = with(a) {
        AppPictures.read(a, app.pkg, banner = true) ?: bannerDrawables.getOrPut(app.pkg) {
            try {
                packageManager.getActivityBanner(app.launch)
            } catch (_: Exception) {
                null
            }
        }
    }

    /** "App names: Always": a name under every tile, same width and gap as the tiles, so they line up. */
    internal fun showNames() {
        with(a) {
            val row = layout.nameRow
            if (row != null) {
                val names = rowNames()
                val always = names == "always"
                row.visibility = if (always) View.VISIBLE else View.GONE
                layout.rowLabel?.visibility = if (names == "focus") View.VISIBLE else View.GONE
                row.removeAllViews()
                if (always) {
                    val appRow = host
                    if (appRow != null) for (i in 0 until appRow.childCount) {
                        val t = appRow.getChildAt(i)
                        row.addView(fittingLabel(t.contentDescription.toString(), look.type.tileLabelSize.toFloat(), look).apply {
                            gravity = Gravity.CENTER
                            alpha = 0.9f
                            ink(this, Color.WHITE)
                        }, LinearLayout.LayoutParams(t.layoutParams as LinearLayout.LayoutParams).apply { height = MATCH_PARENT })
                    }
                }
            }
            // Every name mode and layout (the vertical ones have no name row): renderApps has made the tiles,
            // so fitInk can retint their mono marks and remeasure over the names' own place on the wallpaper.
            (row ?: host)?.post { fitInk() }
        }
    }

    /** Slides the shared name label under the focused row tile; fades it out once focus leaves the row. */
    internal fun showRowLabel(v: View, focused: Boolean) {
        with(a) {
            val label = layout.rowLabel as? FittingLabel ?: return
            if (rowNames() == "always") { // the names under every tile: only the selected tile's name scrolls, if it is too wide
                val names = layout.nameRow ?: return
                val at = host?.indexOfChild(v) ?: return
                for (i in 0 until names.childCount) (names.getChildAt(i) as? FittingLabel)?.setActive(focused && !editing && i == at)
            }
            if (focused && !editing && rowNames() == "focus") {
                // Name and place change together, or moving quickly shows the next name under the previous tile for a frame.
                // Posted only on first render, when focus lands before layout and every width is still 0. A post that runs
                // after focus moved on is skipped, or it would show this old name while a newer tile is selected.
                val place = {
                    label.text = v.contentDescription
                    label.box = v.width // the name stays inside its tile: when it is wider it scrolls
                    label.translationX = v.left + v.width / 2f - label.width / 2f
                    label.setActive(true)
                    ink(label, appsInk) // the row's colour (see fitInk): one colour, not a new one under each tile
                }
                if (v.width > 0 && label.width > 0) place() else v.post { if (showsFocus(v)) place() }
                label.animate().alpha(if (dark) 0.85f else 1f).setDuration(look.focus.duration).start()
            } else {
                ui.post {
                    if (currentFocus?.parent !== host || editing || setupDialog != null) {
                        label.animate().alpha(0f).setDuration(120).start()
                        label.setActive(false)
                    }
                }
            }
        }
    }

    /** Optional per-theme icons: assets/icons/<package>_dark.png, <package>_light.png, or <package>.png. */
    internal fun customIcon(pkg: String): Drawable? = with(a) {
    listOf("icons/${pkg}_${if (dark) "dark" else "light"}.png", "icons/$pkg.png").firstNotNullOfOrNull { path ->
            try {
                assets.open(path).use { Drawable.createFromStream(it, null) }
            } catch (e: IOException) {
                null
            }
        } }

    internal fun appTileCount() = with(a) { host?.childCount ?: 0 }

    internal fun startEdit(grab: View?, once: Boolean = false) {
        with(a) {
            editing = true
            moveOnce = once
            layout.appsTitle?.text = if (once) getString(R.string.moving_hint) else getString(R.string.editing_hint)
            layout.appsTitle?.visibility = View.VISIBLE
            (grab ?: host?.getChildAt(0))?.requestFocus()
            setGrabbed(grab)
        }
    }

    internal fun setGrabbed(v: View?) {
        with(a) {
            grabbed?.alpha = 1f
            grabbed = v
            v?.alpha = 0.6f
        }
    }

    internal fun endEdit() {
        with(a) {
            setGrabbed(null)
            editing = false
            moveOnce = false
            layout.appsTitle?.visibility = View.GONE
            val row = host?.let { h -> (0 until h.childCount).map { h.getChildAt(it).tag as String } } ?: emptyList()
            saveOrder(row + sortedApps().map { it.pkg }.filter { it !in row })
            currentFocus?.takeIf { it.parent === host }?.let { showRowLabel(it, true) } // the name was hidden while editing
        }
    }

    /** While editing, keys only rearrange the row; nothing launches and focus can't leave it. */
    internal fun editKey(e: KeyEvent, confirm: Boolean): Boolean {
        with(a) {
            if (e.keyCode == KeyEvent.KEYCODE_BACK) {
                if (e.action == KeyEvent.ACTION_UP) endEdit()
                return true
            }
            val v = currentFocus ?: return false
            val row = host ?: return false
            val i = row.indexOfChild(v)
            if (confirm) {
                if (e.action == KeyEvent.ACTION_UP && i in 0 until appTileCount()) {
                    if (moveOnce) endEdit() else setGrabbed(if (grabbed === v) null else v)
                }
                return true
            }
            if (e.action != KeyEvent.ACTION_DOWN) return e.keyCode in EDIT_KEYS
            if (e.keyCode in EDIT_KEYS) {
                val j = when (e.keyCode) {
                    KeyEvent.KEYCODE_DPAD_LEFT -> i - 1
                    KeyEvent.KEYCODE_DPAD_RIGHT -> i + 1
                    else -> return true
                }
                if (j !in 0 until appTileCount()) return true
                if (grabbed === v) {
                    swapChildren(row, i, j)
                    showNames()
                    v.requestFocus()
                    return true
                }
                return false // not holding anything: normal focus movement within the row
            }
            return false
        }
    }

    /** Apps left out of the home row; they stay in All apps. New installs join unless Add new apps to Home is off. */
    internal fun rowHiddenSet() = with(a) { prefs.getStringSet("row_hidden", emptySet())!! }

    internal fun putInRow(pkg: String, show: Boolean) {
        with(a) {
            val listed = show != apps.any { it.pkg == pkg && it.extra } // see inRow
            prefs.edit().putStringSet("row_hidden", if (listed) rowHiddenSet() - pkg else rowHiddenSet() + pkg).apply()
        }
    }

    internal fun pickRowApps() {
        with(a) {
            val list = sortedApps().filter { !it.pkg.startsWith(HDMI) } // inputs are pinned from the Sources list
            toggles(getString(R.string.apps_in_row), list.map { it.label to it.pkg }, "row_hidden", getString(R.string.shown), getString(R.string.hidden),
                startsOff = list.filter { it.extra }.map { it.pkg }.toSet()) {
                renderApps()
                renderSettings(R.string.apps_in_row)
            }
        }
    }

    internal fun saveOrder(pkgs: List<String>) {
        with(a) {
            prefs.edit().putString("order", pkgs.joinToString(",")).putString("sort", "manual").apply()
        }
    }

    internal fun animationsOn() = with(a) { prefs.getBoolean("app_anim", true) }

    /**
     * Back from an app: the row of the tile it came from settles in, a little larger and dimmer at first. It settles
     * around that tile when it is on screen, and around the middle of the row's window when Home has moved the row.
     */
    internal fun settleRow(tile: View, row: ViewGroup) {
        with(a) {
            row.animate().cancel()
            val at = Rect(0, 0, tile.width, tile.height)
            row.offsetDescendantRectToMyCoords(tile, at) // the tile's place in the row, whatever sits between them
            var pivot = at.exactCenterX()
            val scroll = row.ancestor<HorizontalScrollView>()
            if (scroll != null && (at.left < scroll.scrollX || at.right > scroll.scrollX + scroll.width)) pivot = scroll.scrollX + scroll.width / 2f
            row.pivotX = pivot
            row.pivotY = at.exactCenterY()
            row.scaleX = 1.12f
            row.scaleY = 1.12f
            row.alpha = 0.4f
            // A moment late: the app's own window is still fading out over us for the first part.
            row.animate().scaleX(1f).scaleY(1f).alpha(1f).setStartDelay(90).setDuration(420).setInterpolator(DECELERATE).start()
        }
    }
}
