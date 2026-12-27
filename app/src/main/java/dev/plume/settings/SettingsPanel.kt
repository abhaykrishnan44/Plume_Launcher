package dev.plume.settings

import dev.plume.update.myVersion
import dev.plume.update.availableUpdate
import dev.plume.update.showUpdates
import dev.plume.update.notesUnseen
import dev.plume.screensaver.galleryOn
import dev.plume.screensaver.screensaverName
import dev.plume.screensaver.aerialScreensaverOn
import dev.plume.screensaver.pickScreensaver
import dev.plume.screensaver.screensaverDelayName
import dev.plume.screensaver.pickScreensaverDelay
import dev.plume.screensaver.sleepDelayName
import dev.plume.screensaver.pickSleepDelay
import dev.plume.screensaver.testScreensaver
import dev.plume.remote.keysSummary
import dev.plume.remote.pickKeys
import dev.plume.setup.homeServiceOn
import dev.plume.setup.toggleHomeButton
import dev.plume.setup.isDefaultHome
import dev.plume.setup.makeDefaultHome
import dev.plume.setup.googleTv
import dev.plume.setup.fireTv
import dev.plume.setup.homeSetUp
import dev.plume.setup.startHomeSetup
import dev.plume.setup.homePopup
import dev.plume.setup.previewHomeSetup
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.LayerDrawable
import android.os.Build
import android.provider.Settings
import android.text.format.DateFormat
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import android.widget.TextView
import dev.plume.MainActivity
import dev.plume.R
import dev.plume.home.ClockFormat
import dev.plume.home.channelKey
import dev.plume.home.homeFallback
import dev.plume.home.channelOn
import dev.plume.home.clockFace
import dev.plume.home.clockStyle
import dev.plume.home.clockSize
import dev.plume.home.fitInk
import dev.plume.home.homeFocusable
import dev.plume.home.inRow
import dev.plume.home.autoAddApps
import dev.plume.home.style
import dev.plume.home.tile
import dev.plume.ui.dp
import dev.plume.wallpaper.currentWallpaper
import dev.plume.wallpaper.finishPhotoPreview
import dev.plume.wallpaper.pickWallpaper
import dev.plume.wallpaper.wallpaperName
import dev.plume.ui.DARK_BG
import dev.plume.MainActivity.Companion.PANEL_EDGE
import dev.plume.MainActivity.Companion.WATCH_NEXT
import dev.plume.MainActivity.Companion.CLOCK_SIZES
import dev.plume.MainActivity.Companion.CLOCK_STYLES
import dev.plume.MainActivity.Companion.ICON_STYLES
import dev.plume.MainActivity.Companion.ROW_TILE_MAX
import dev.plume.MainActivity.Companion.ROW_TILE_MIN
import dev.plume.MainActivity.Companion.ROW_ALIGN
import dev.plume.MainActivity.Companion.EDIT_KEYS
import dev.plume.MainActivity.Companion.ROW_SHOW
import dev.plume.home.AppRowOverlay
import dev.plume.home.pickOverlayApps
import dev.plume.home.pickWatchSources
import dev.plume.home.pickChannels
import dev.plume.home.pickRowName
import dev.plume.MainActivity.Companion.CARDS_ROWS
import dev.plume.home.pickCardsRows
import dev.plume.home.clockFormatRow
import dev.plume.HomeOverride
import dev.plume.MainActivity.Companion.WALLPAPER_KEYS
import dev.plume.MainActivity.Companion.ROW_HELP
import dev.plume.MainActivity.RowStyle
import dev.plume.MainActivity.Companion.ROW_ICONS
import dev.plume.MainActivity.Companion.SECTION_AREAS
import dev.plume.MainActivity.Companion.ROW_ART
import dev.plume.MainActivity.Companion.WRITE_SECURE
import dev.plume.MainActivity.Companion.SECTION_ICONS
import dev.plume.MainActivity.Companion.WALLPAPER_CARD
import dev.plume.MainActivity.Companion.AREA_ALL
import dev.plume.MainActivity.Companion.DECELERATE

// ---------- launcher settings panel (top-bar button; the Settings tile is Android's) ----------

internal fun MainActivity.openLauncherSettings(at: Int = lastSettings) {
    showPanel()
    renderSettings(at)
}

internal fun MainActivity.showPanel() {
    panelFrom = currentFocus
    // Dark: true black, set apart from the home screen by a hairline on its left edge.
    showPanelSurface()
    findViewById<TextView>(R.id.settingsTitle).setTextColor(look.focusInk())
    for (id in listOf(R.id.settingsCrumb, R.id.settingsHelp)) findViewById<TextView>(id).setTextColor(look.valueInk())
    settingsScrim.background = spotlight.apply { reset() }
    pages.clear()
    settingsScrim.visibility = View.VISIBLE
    homeFocusable(false)
}

/** True-black settings panel with a 1px hairline along its left edge. */
internal fun MainActivity.showPanelSurface() {
    val panel = findViewById<LinearLayout>(R.id.settingsPanel)
    panel.background = LayerDrawable(arrayOf(ColorDrawable(DARK_BG), ColorDrawable(PANEL_EDGE))).apply {
        setLayerGravity(1, Gravity.START or Gravity.FILL_VERTICAL)
        setLayerWidth(1, 1)
    }
    panel.invalidate()
    if (settingsScrim.background === spotlight) spotlight.invalidateSelf()
    settingsScrim.invalidate()
}

internal fun MainActivity.closeLauncherSettings() {
    finishPhotoPreview(false, returnToPicker = false)
    wallPreview = null
    settingsScrim.animate().cancel()
    settingsScrim.alpha = 1f
    pageExit?.invoke()
    pageExit = null
    pageBack = null
    // The hidden panel does not keep its last page alive: its rows hold views, drawables and thumbnails.
    settingsList.removeAllViews()
    settingsScrim.visibility = View.GONE
    homeFocusable(allApps.visibility != View.VISIBLE) // the PIN can open over All apps
    val back = panelFrom?.takeIf { it.isAttachedToWindow } ?: findViewById(R.id.launcherSettings)
    (if (allApps.visibility == View.VISIBLE) back else homeFallback(back, homeApps, homeCards, homeTop))?.requestFocus() // over All apps: never pull focus into Home
    panelFrom = null
    pendingSettingsFocus = null
}

/**
 * Plume settings, as a short list of sections that each open a page. [at] is the string id of the row to
 * focus: a row inside a section opens that section on it; a section or a top-level row focuses it in the
 * main list. Rows are found by name, so adding one never moves the others.
 */
internal fun MainActivity.renderSettings(at: Int = 0) {
    val sort = prefs.getString("sort", "manual")!!
    val hidden = prefs.getStringSet("hidden_watch", emptySet())!!.size
    val weather = prefs.getString("weather", "off")!!
    val unit = if (weather == "off") prefs.getString("wx_unit", "c")!! else weather
    val cwOff = prefs.getStringSet("cw_off", emptySet())!!.count { pkg -> apps.any { it.pkg == pkg } } // uninstalled ones don't count
    val rowHidden = homeApps.rowHiddenSet().let { set -> apps.count { !inRow(it.pkg, set, it.extra) } }
    val chFlip = prefs.getStringSet("ch_flip", emptySet())!!
    val channelsOn = (if (WATCH_NEXT in chFlip) 0 else 1) + watchData.appChannels().distinctBy { (_, p, n) -> channelKey(p, n) }.count { (_, p, n) -> channelOn(n, channelKey(p, n), chFlip) }
    val names = homeApps.rowNames()
    // Rows with more than two values also step back with Left; two-value rows flip either way.
    val steps = mutableMapOf<Int, (Int) -> Unit>(
        R.string.clock_size to { d ->
            prefs.edit().putString("clock_size", CLOCK_SIZES.keys.toList().step(clockSize(), d).toString()).apply()
            layout.clock.time?.textSize = clockSize().toFloat()
            layout.clock.time?.post { fitInk() } // the clock now covers other pixels
            renderSettings(R.string.clock_size)
        },
        R.string.clock_style to { d ->
            prefs.edit().putString("clock_style", CLOCK_STYLES.keys.toList().step(clockStyle(), d)).apply()
            layout.clock.time?.typeface = clockFace()
            layout.clock.time?.post { fitInk() } // the clock now covers other pixels
            renderSettings(R.string.clock_style)
        },
        R.string.icon_style to { d ->
            prefs.edit().putString("icon_style", ICON_STYLES.keys.toList().step(homeApps.iconStyle(), d)).apply()
            homeApps.renderApps()
            renderSettings(R.string.icon_style)
        },
        R.string.row_position to { d ->
            prefs.edit().putString("row_align", ROW_ALIGN.keys.toList().step(homeApps.rowAlign(), d)).apply()
            homeApps.alignRow()
            renderSettings(R.string.row_position)
        },
        R.string.app_names to { d ->
            prefs.edit().putString("names", listOf("focus", "always", "never").step(names, d)).apply()
            homeApps.renderApps()
            renderSettings(R.string.app_names)
        },
        R.string.overlay_names to { d ->
            prefs.edit().putString(AppRowOverlay.PREF_NAMES, listOf("always", "focus", "never").step(AppRowOverlay.namesMode(prefs), d)).apply()
            renderSettings(R.string.overlay_names)
        },
        R.string.show_row to { d ->
            prefs.edit().putString("row_show", ROW_SHOW.keys.toList().step(homeCards.rowShow(), d)).apply()
            homeCards.placeRow(animate = false)
            renderSettings(R.string.show_row)
        },
        R.string.apps_when_hidden to { _ ->
            prefs.edit().putBoolean("row_drop", !homeCards.rowDrops()).apply()
            homeCards.placeRow(animate = false)
            renderSettings(R.string.apps_when_hidden)
        },
        R.string.show_icons to { _ ->
            prefs.edit().putBoolean("cw_colour", !homeCards.cwColour()).apply()
            homeCards.redraw() // rebuild the cards with the new source icons
            renderSettings(R.string.show_icons)
        },
    )
    val rows = linkedMapOf<Int, Triple<String, String, () -> Unit>>(
        R.string.edit_apps_row to Triple(getString(R.string.edit_apps_row), "") { closeLauncherSettings(); homeApps.startEdit(grab = null) },
        R.string.wallpaper to Triple(getString(R.string.wallpaper), wallpaperName(currentWallpaper())) { pickWallpaper(dark) },
        R.string.app_animations to Triple(getString(R.string.app_animations), toggle(homeApps.animationsOn())) {
            prefs.edit().putBoolean("app_anim", !homeApps.animationsOn()).apply()
            renderSettings(R.string.app_animations)
        },
        R.string.sort_apps to Triple(getString(R.string.sort_apps), if (sort == "manual") getString(R.string.manual) else getString(R.string.most_used)) {
            prefs.edit().putString("sort", if (sort == "manual") "usage" else "manual").apply()
            homeApps.renderApps()
            renderSettings(R.string.sort_apps)
        },
        R.string.apps_in_row to Triple(getString(R.string.apps_in_row), if (rowHidden == 0) getString(R.string.all) else getString(R.string.n_of_m, apps.size - rowHidden, apps.size)) { homeApps.pickRowApps() },
        R.string.auto_add_apps to Triple(getString(R.string.auto_add_apps), toggle(autoAddApps(prefs))) {
            prefs.edit().putBoolean("auto_add_apps", !autoAddApps(prefs)).apply()
            renderSettings(R.string.auto_add_apps)
        },
        R.string.row_position to Triple(getString(R.string.row_position), getString(ROW_ALIGN[homeApps.rowAlign()]!!.first)) {
            steps[R.string.row_position]!!(1)
        },
        R.string.app_names to Triple(getString(R.string.app_names), mapOf("focus" to getString(R.string.on_focus), "always" to getString(R.string.always), "never" to getString(R.string.never))[names]!!) {
            steps[R.string.app_names]!!(1)
        },
        R.string.icon_style to Triple(getString(R.string.icon_style), getString(ICON_STYLES.getValue(homeApps.iconStyle()))) {
            steps[R.string.icon_style]!!(1)
        },
        R.string.row_size to Triple(getString(R.string.row_size), getString(R.string.row_size_across, homeApps.rowTiles())) {},
        R.string.overlay_enable to Triple(getString(R.string.overlay_enable), toggle(AppRowOverlay.enabled(prefs))) {
            prefs.edit().putBoolean(AppRowOverlay.PREF_ON, !AppRowOverlay.enabled(prefs)).apply()
            renderSettings(R.string.overlay_enable)
        },
        R.string.overlay_size to Triple(getString(R.string.overlay_size), getString(R.string.overlay_size_pct, AppRowOverlay.scalePct(prefs))) {},
        R.string.overlay_apps to Triple(
            getString(R.string.overlay_apps),
            if (!AppRowOverlay.customApps(prefs)) getString(R.string.overlay_same_as_home)
            else getString(R.string.overlay_apps_count, prefs.getStringSet(AppRowOverlay.PREF_APPS, emptySet()).orEmpty().size),
        ) { pickOverlayApps() },
        R.string.overlay_recents to Triple(getString(R.string.overlay_recents), toggle(AppRowOverlay.recentsOn(prefs))) {
            prefs.edit().putBoolean(AppRowOverlay.PREF_RECENTS, !AppRowOverlay.recentsOn(prefs)).apply()
            renderSettings(R.string.overlay_recents)
        },
        R.string.overlay_recents_max to Triple(getString(R.string.overlay_recents_max), getString(R.string.overlay_recents_count, AppRowOverlay.recentsMax(prefs))) {},
        R.string.overlay_names to Triple(
            getString(R.string.overlay_names),
            mapOf("always" to getString(R.string.always), "focus" to getString(R.string.on_focus), "never" to getString(R.string.never)).getValue(AppRowOverlay.namesMode(prefs)),
        ) { steps[R.string.overlay_names]!!(1) },
        R.string.overlay_timeout to Triple(
            getString(R.string.overlay_timeout),
            AppRowOverlay.TIMEOUT_SECONDS[AppRowOverlay.timeoutIdx(prefs)].let { if (it == 0) getString(R.string.never) else getString(R.string.overlay_timeout_s, it) },
        ) {},
        R.string.restore_hidden to Triple(getString(R.string.restore_hidden), if (hidden == 0) getString(R.string.none_hidden) else resources.getQuantityString(R.plurals.show_again, hidden, hidden)) {
            prefs.edit().remove("hidden_watch").apply()
            homeCards.watchKey = null
            homeCards.refreshWatchNext()
            renderSettings(R.string.restore_hidden)
        },
        R.string.cw_apps to Triple(getString(R.string.cw_apps), if (cwOff == 0) getString(R.string.all_on) else getString(R.string.n_off, cwOff)) { pickWatchSources() },
        R.string.cw_channels to Triple(getString(R.string.cw_channels), getString(R.string.n_on, channelsOn)) { pickChannels() },
        R.string.row_name to Triple(getString(R.string.row_name), homeCards.rowName()) { pickRowName() },
        R.string.show_icons to Triple(getString(R.string.show_icons), getString(if (homeCards.cwColour()) R.string.colour else R.string.monochrome)) {
            steps[R.string.show_icons]!!(1)
        },
        R.string.show_row to Triple(getString(R.string.show_row), getString(ROW_SHOW.getValue(homeCards.rowShow()))) { steps[R.string.show_row]!!(1) },
        R.string.cards_rows to Triple(getString(R.string.cards_rows), getString(CARDS_ROWS.getValue(homeCards.cardsMode()))) { pickCardsRows() },
        R.string.apps_when_hidden to Triple(getString(R.string.apps_when_hidden), getString(if (homeCards.rowDrops()) R.string.moves_down else R.string.stays_put)) {
            steps[R.string.apps_when_hidden]!!(1)
        },
        R.string.clock_size to Triple(getString(R.string.clock_size), getString(CLOCK_SIZES.getValue(clockSize()))) {
            steps[R.string.clock_size]!!(1)
        },
        R.string.clock_style to Triple(getString(R.string.clock_style), getString(CLOCK_STYLES.getValue(clockStyle()))) {
            steps[R.string.clock_style]!!(1)
        },
        R.string.date_format to clockFormatRow(R.string.date_format, ClockFormat.DATE),
        R.string.time_format to clockFormatRow(R.string.time_format, ClockFormat.TIME),
        R.string.screensaver to Triple(getString(R.string.screensaver), if (galleryOn()) getString(R.string.aerial_views) else screensaverName()) { pickScreensaver() },
        R.string.test_screensaver to Triple(getString(R.string.test_screensaver), "") { testScreensaver() },
        R.string.screensaver_timing to Triple(getString(R.string.screensaver_timing), screensaverDelayName()) { pickScreensaverDelay() },
        R.string.sleep_timing to Triple(getString(R.string.sleep_timing), sleepDelayName()) { pickSleepDelay() },
        R.string.setup_home to Triple(getString(R.string.setup_home), "") { closeLauncherSettings(); startHomeSetup() },
        R.string.home_button to Triple(getString(R.string.home_button), toggle(homeServiceOn())) { toggleHomeButton() },
        R.string.smooth_volume to Triple(getString(R.string.smooth_volume), toggle(prefs.getBoolean("smooth_volume", false))) {
            prefs.edit().putBoolean("smooth_volume", !prefs.getBoolean("smooth_volume", false)).commit()
            HomeOverride.running?.applyKeyFilter()
            renderSettings(R.string.smooth_volume)
        },
        R.string.default_launcher to Triple(getString(R.string.default_launcher), if (isDefaultHome()) "Plume" else getString(R.string.press_to_set)) { makeDefaultHome() },
        R.string.updates to Triple(getString(R.string.updates), when {
            updating -> getString(R.string.updating)
            checking -> getString(R.string.checking)
            availableUpdate() != null -> getString(R.string.update_available_row, availableUpdate())
            notesUnseen() -> getString(R.string.whats_new_title, myVersion())
            else -> getString(R.string.up_to_date_row, myVersion())
        }) { showUpdates() },
    )
    steps[R.string.sort_apps] = { rows[R.string.sort_apps]!!.third() }
    rows[R.string.section_keys] = page(getString(R.string.section_keys), "${keysSummary()}  ›") {
        pickKeys()
    }
    val on = { b: Boolean -> getString(if (b) R.string.on else R.string.off) }
    if (at in WALLPAPER_KEYS) return pickWallpaper(dark)
    // In the order things sit on the home screen, top to bottom, then the TV itself.
    val sections = listOf(
        Triple(R.string.section_style,
            rows[R.string.app_animations]!!.second,
            listOf(R.string.app_animations)),
        Triple(R.string.section_app_row, "${rows[R.string.apps_in_row]!!.second} · ${rows[R.string.row_position]!!.second}",
            listOf(R.string.edit_apps_row, R.string.apps_in_row, R.string.auto_add_apps, R.string.sort_apps, R.string.icon_style, R.string.row_size, R.string.app_names, R.string.row_position)),
        Triple(R.string.section_overlay, if (AppRowOverlay.enabled(prefs)) "${rows[R.string.overlay_size]!!.second} · ${rows[R.string.overlay_apps]!!.second}" else on(false),
            listOfNotNull(
                R.string.overlay_enable, R.string.overlay_size, R.string.overlay_apps,
                R.string.overlay_recents, R.string.overlay_recents_max.takeIf { AppRowOverlay.recentsOn(prefs) },
                R.string.overlay_names, R.string.overlay_timeout,
            )),
        // "When hidden" only means something once the row can hide.
        Triple(R.string.bottom_row, "${homeCards.rowName()} · ${rows[R.string.show_row]!!.second}", listOfNotNull(R.string.show_row, R.string.apps_when_hidden.takeIf { homeCards.rowShow() != "always" },
            R.string.row_name, R.string.show_icons, R.string.cw_apps, R.string.cw_channels, R.string.cards_rows, R.string.restore_hidden)),
        Triple(R.string.section_clock_weather, "${rows[R.string.clock_style]!!.second} · ${rows[R.string.clock_size]!!.second}",
            listOf(R.string.clock_style, R.string.clock_size, R.string.date_format, R.string.time_format)),
        Triple(R.string.section_screensaver, rows[R.string.screensaver]!!.second, listOf(R.string.screensaver, R.string.test_screensaver, R.string.screensaver_timing, R.string.sleep_timing)),
        // Home app is Android TV's own way (Google TV and Fire OS keep their home); Fire OS never passes keys to us, so no smooth volume there.
        Triple(R.string.section_remote_home, if (homeSetUp()) getString(R.string.home_button) else on(false),
            listOfNotNull(R.string.home_button, R.string.default_launcher.takeIf { !googleTv() && !fireTv() }, R.string.smooth_volume.takeIf { !fireTv() },
                R.string.section_keys, R.string.setup_home)),
    )
    val section = sections.firstOrNull { at in it.third && showPropertyRow(at) }
    if (section != null) {
        lastSettings = section.first
        val keys = section.third.filter(::showPropertyRow)
        val help = { k: Int ->
            when {
                // Fire OS never passes the Home key to Plume, so it can't see a double press there.
                k == R.string.home_button && fireTv() -> getString(R.string.help_home_button_fire)
                else -> ROW_HELP[k]?.let { getString(it) }
            }
        }
        // Choices show side by side (or under the title when long); the row's value is the picked one's name.
        val choices = mapOf(
            R.string.sort_apps to listOf(R.string.manual, R.string.most_used).map { getString(it) to null },
            R.string.app_names to listOf(R.string.on_focus, R.string.always, R.string.never).map { getString(it) to null },
            R.string.overlay_names to listOf(R.string.always, R.string.on_focus, R.string.never).map { getString(it) to null },
            R.string.row_position to ROW_ALIGN.values.map { getString(it.first) to null },
            R.string.show_row to ROW_SHOW.values.map { getString(it) to null },
            R.string.apps_when_hidden to listOf(R.string.stays_put, R.string.moves_down).map { getString(it) to null },
            R.string.show_icons to listOf(R.string.monochrome, R.string.colour).map { getString(it) to null },
            R.string.clock_style to CLOCK_STYLES.values.map { getString(it) to null },
            R.string.clock_size to CLOCK_SIZES.values.map { getString(it) to null },
        )
        val styles = keys.map { k ->
            val cost = k == R.string.smooth_volume && prefs.getBoolean("smooth_volume", false)
            val slider = when (k) {
                R.string.row_size -> MainActivity.Slider(
                    min = 0,
                    max = ROW_TILE_MAX - ROW_TILE_MIN,
                    value = ROW_TILE_MAX - homeApps.rowTiles(),
                    format = { pos -> getString(R.string.row_size_across, ROW_TILE_MAX - pos) },
                    onChange = { pos ->
                        prefs.edit().putInt("row_tiles", ROW_TILE_MAX - pos).apply()
                        homeApps.renderApps()
                    },
                )
                R.string.overlay_size -> MainActivity.Slider(
                    min = AppRowOverlay.SCALE_MIN / AppRowOverlay.SCALE_STEP,
                    max = AppRowOverlay.SCALE_MAX / AppRowOverlay.SCALE_STEP,
                    value = AppRowOverlay.scalePct(prefs) / AppRowOverlay.SCALE_STEP,
                    format = { pos -> getString(R.string.overlay_size_pct, pos * AppRowOverlay.SCALE_STEP) },
                    onChange = { pos -> prefs.edit().putInt(AppRowOverlay.PREF_SCALE, pos * AppRowOverlay.SCALE_STEP).apply() },
                )
                R.string.overlay_recents_max -> MainActivity.Slider(
                    min = AppRowOverlay.RECENTS_MIN,
                    max = AppRowOverlay.RECENTS_MAX,
                    value = AppRowOverlay.recentsMax(prefs),
                    format = { pos -> getString(R.string.overlay_recents_count, pos) },
                    onChange = { pos -> prefs.edit().putInt(AppRowOverlay.PREF_RECENTS_MAX, pos).apply() },
                )
                R.string.overlay_timeout -> MainActivity.Slider(
                    min = 0,
                    max = AppRowOverlay.TIMEOUT_SECONDS.lastIndex,
                    value = AppRowOverlay.timeoutIdx(prefs),
                    format = { pos -> AppRowOverlay.TIMEOUT_SECONDS[pos].let { if (it == 0) getString(R.string.never) else getString(R.string.overlay_timeout_s, it) } },
                    onChange = { pos -> prefs.edit().putInt(AppRowOverlay.PREF_TIMEOUT_IDX, pos).apply() },
                )
                else -> null
            }
            RowStyle(ROW_ICONS[k], sub = if (cost) getString(R.string.smooth_volume_cost) else null, choices = choices[k],
                help = help(k), area = SECTION_AREAS[section.first], art = ROW_ART[k], slider = slider,
                // Without the adb permission, Home opens Plume is switched on in Android's Accessibility screen.
                ext = k == R.string.home_button && !homeServiceOn() && checkSelfPermission(WRITE_SECURE) != PackageManager.PERMISSION_GRANTED)
        }
        return showPage(getString(section.first), keys.map { rows[it]!! }, keys.indexOf(at), steps = keys.map { steps[it] }, styles = styles,
            crumb = getString(R.string.plume_settings)) {
            renderSettings(section.first)
        }
    }
    val sectionRow = { key: Int ->
        val (k, value, keys) = sections.first { it.first == key }
        Triple(k, page(getString(k), "›") { renderSettings(keys.first(::showPropertyRow)) }, RowStyle(SECTION_ICONS[k], value, help = ROW_HELP[k]?.let { getString(it) }, area = SECTION_AREAS[k]))
    }
    val group = { text: Int -> Triple(-1, page(getString(text)) {}, RowStyle(header = true)) }
    val wall = currentWallpaper()
    // Until Home opens Plume one way or the other, a card on top leads to the setup; not after Home was turned off on purpose.
    val top = listOfNotNull(if (homeSetUp() || prefs.getBoolean("home_off", false)) null
            else Triple(R.string.finish_setup, page(getString(R.string.finish_setup), "›") { closeLauncherSettings(); startHomeSetup() },
                RowStyle(R.drawable.ms_home, getString(R.string.finish_setup_value), help = getString(R.string.help_finish_setup)))) +
        Triple(WALLPAPER_CARD, page(getString(R.string.wallpaper), wallpaperName(wall)) { pickWallpaper(dark) },
            RowStyle(thumb = wall to dark, help = getString(R.string.help_wallpaper), area = AREA_ALL, hero = true)) +
        group(R.string.group_home_screen) +
        listOf(
            R.string.section_style,
            R.string.section_app_row,
            R.string.section_overlay,
            R.string.bottom_row,
            R.string.section_clock_weather,
            R.string.section_screensaver,
        ).map(sectionRow) +
        group(R.string.group_tv) +
        sectionRow(R.string.section_remote_home) +
        Triple(R.string.updates, rows[R.string.updates]!!.let { (t, _, a) -> page(t, "›", a) },
            RowStyle(R.drawable.ms_system_update, rows[R.string.updates]!!.second, help = getString(R.string.help_updates))) +
        listOfNotNull(if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE == 0) null
            else Triple(R.string.preview_home_setup, page(getString(R.string.preview_home_setup)) { closeLauncherSettings(); previewHomeSetup() },
                RowStyle(R.drawable.ms_code)))
    lastSettings = 0
    showPage(getString(R.string.plume_settings), top.map { it.second }, maxOf(0, top.indexOfFirst { it.first == at }), styles = top.map { it.third }, back = null)
}

// Pages inside the settings panel (wallpaper list, app toggles…) instead of system dialogs, so they
// match Plume's look. Back goes up one page; from the main list it closes the panel.

internal fun MainActivity.page(title: String, value: String = "", action: () -> Unit) = Triple(title, value, action)

internal fun MainActivity.showPage(title: String, rows: List<Triple<String, String, () -> Unit>>, focus: Int = 0, top: View? = null,
                     steps: List<((Int) -> Unit)?> = emptyList(), styles: List<RowStyle?> = emptyList(), crumb: String? = null,
                     back: (() -> Unit)?) {
    pageExit?.invoke()
    pageExit = null
    pageBack = back
    // Deeper pages slide in from the right, ones already visited (Back) from the left; a redraw of the same page stays put.
    // With the crumb, so a section and a page inside it with the same name (Screensaver) count as two pages.
    val key = "$crumb › $title"
    val dir = when {
        pages.lastOrNull() == key -> 0
        key in pages -> -1.also { while (pages.last() != key) pages.removeAt(pages.size - 1) }
        else -> (if (pages.isEmpty()) 0 else 1).also { pages.add(key) }
    }
    if (dir != 0) for (v in listOf<View>(settingsList, findViewById(R.id.settingsTitle), findViewById(R.id.settingsCrumb))) {
        v.translationX = dp(32) * dir.toFloat()
        v.alpha = 0f
        v.animate().translationX(0f).alpha(1f).setDuration(200).setInterpolator(DECELERATE).start()
    }
    findViewById<TextView>(R.id.settingsTitle).text = title
    findViewById<TextView>(R.id.settingsCrumb).apply {
        text = crumb?.let { "$it  ›" }
        visibility = if (crumb == null) View.GONE else View.VISIBLE
    }
    findViewById<TextView>(R.id.settingsHelp).setLines(if (back == null) 2 else 3)
    showHelp(null)
    settingsList.removeAllViews()
    pendingSettingsFocus = null
    top?.let { settingsList.addView(it) }
    val first = settingsList.childCount
    rows.forEachIndexed { i, (name, value, action) ->
        val style = styles.getOrNull(i)
        settingsList.addView(settingsRow(name, value, steps.getOrNull(i), style, action),
            LinearLayout.LayoutParams(MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { if (style?.header != true) topMargin = dp(4) })
    }
    // Focus wraps: Up from the first row goes to the last, Down from the last to the first. Group titles are skipped.
    (settingsList.parent as View).scrollTo(0, 0)
    if (rows.isEmpty()) return // a page that's all [top], like the PIN boxes, focuses itself
    val added = (first until settingsList.childCount).map { settingsList.getChildAt(it) }
    val focusables = added.filter { it.isFocusable }
    if (focusables.isEmpty()) return
    focusables.first().nextFocusUpId = focusables.last().id
    focusables.last().nextFocusDownId = focusables.first().id
    val target = added.drop(focus.coerceIn(0, rows.size - 1)).firstOrNull { it.isFocusable } ?: focusables.first()
    pendingSettingsFocus = target
    target.requestFocus()
    target.post { restoreSettingsFocus() } // framework default focus can override the first request
}

/** Re-asserts the pending row focus when the framework moved it (for example after a recreate). */
internal fun MainActivity.restoreSettingsFocus() {
    val target = pendingSettingsFocus ?: return
    if (settingsScrim.visibility != View.VISIBLE || target.parent !== settingsList) {
        pendingSettingsFocus = null
        return
    }
    if (currentFocus !== target) target.requestFocus()
}
