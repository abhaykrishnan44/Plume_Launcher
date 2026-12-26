package dev.plume.home

import android.graphics.Color
import android.graphics.Typeface
import dev.plume.MainActivity
import dev.plume.MainActivity.Companion.CLOCK_SIZES
import dev.plume.MainActivity.Companion.CLOCK_STYLES
import dev.plume.R
import dev.plume.ui.lookOf

/** The clock's digits only: the date keeps the system font, which has every language's month names. */
internal fun MainActivity.clockFace(): Typeface = when (clockStyle()) {
    "bold" -> Typeface.create("sans-serif", Typeface.BOLD) // strong on busy wallpapers
    "serif" -> resources.getFont(R.font.clock_serif) // Fraunces, OFL
    else -> Typeface.create("sans-serif-light", Typeface.NORMAL)
}

internal fun MainActivity.clockStyle() = prefs.getString("clock_style", null)?.takeIf { it in CLOCK_STYLES } ?: "light"

internal fun MainActivity.clockSize() = prefs.getString("clock_size", null)?.toIntOrNull()?.takeIf { it in CLOCK_SIZES } ?: 48

internal fun MainActivity.clockPattern(format: ClockFormat) = prefs.getString(format.key, null)?.takeIf(format::accepts)

internal fun MainActivity.applyClockFormats() {
    val time = clockPattern(ClockFormat.TIME)
    val date = clockPattern(ClockFormat.DATE) ?: "EEE d MMM"
    layout.clock.applyFormats(time ?: "h:mm", time ?: "HH:mm", date)
}

/** Applies the dark look, type sizes, and clock formats to Home. */
internal fun MainActivity.applyTheme() {
    val next = lookOf()
    if (next != look) { look = next; lookRev++ }
    layout.root?.setBackgroundColor(ground)
    allApps.setBackgroundColor(if (recents.isOpen) Color.TRANSPARENT else ground)
    layout.clock.applyType(clockSize(), clockFace())
    layout.clock.date?.textSize = look.type.dateSize.toFloat()
    layout.appsTitle?.textSize = look.type.appsTitleSize.toFloat()
    layout.watchTitle?.textSize = look.type.rowTitleSize.toFloat()
    layout.rowLabel?.textSize = look.type.tileLabelSize.toFloat()
    applyClockFormats()
    for (v in layout.clock.inkViews + listOfNotNull(layout.appsTitle, layout.watchTitle, layout.allAppsTitle, layout.rowLabel)) v.setTextColor(fg)
    iconInk = fg
    for (v in topIcons()) v.setColorFilter(if (showsFocus(v)) fg else iconInk)
    layout.vpnIndicator?.setColorFilter(iconInk)
    watchInk = fg
    appsInk = fg
}
