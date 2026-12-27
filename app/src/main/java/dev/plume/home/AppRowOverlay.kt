package dev.plume.home

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.TextUtils
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import dev.plume.HomeOverride
import dev.plume.MainActivity
import dev.plume.MainActivity.Companion.HDMI
import dev.plume.ui.dp
import java.lang.ref.WeakReference

/**
 * Floating Plume Home app row (Dock) drawn over other apps via [WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY].
 * Uses [MainActivity.appTile], [HomeApps], and [MainActivity.look] so the tiles and icon styles match Plume Home.
 * Up opens Plume Home; Down, Home, or Back hides the overlay.
 */
internal object AppRowOverlay {
    const val ACTION_TOGGLE = "dev.plume.RECENT_OVERLAY"
    const val ACTION_CLOSE = "dev.plume.CLOSE_OVERLAY"

    const val PREF_ON = "overlay_on"
    const val PREF_SCALE = "overlay_scale" // 60..120 (percent)
    const val PREF_CUSTOM = "overlay_custom"
    const val PREF_APPS = "overlay_apps"
    const val PREF_RECENTS = "overlay_recents"
    const val PREF_RECENTS_MAX = "overlay_recents_max" // 1..6
    const val PREF_NAMES = "overlay_names" // "always" | "focus" | "never"
    const val PREF_TIMEOUT_IDX = "overlay_timeout_idx" // index into TIMEOUT_SECONDS

    const val SCALE_MIN = 60
    const val SCALE_MAX = 120
    const val SCALE_STEP = 10
    const val SCALE_DEFAULT = 100
    const val RECENTS_MIN = 1
    const val RECENTS_MAX = 6
    const val RECENTS_DEFAULT = 3
    val TIMEOUT_SECONDS = intArrayOf(5, 10, 15, 20, 30, 60, 0) // 0 = never
    const val TIMEOUT_DEFAULT_IDX = 3 // 20s

    private val main by lazy { Handler(Looper.getMainLooper()) }
    private var activityRef: WeakReference<MainActivity>? = null
    private var appCtx: Context? = null
    private var root: FrameLayout? = null
    private var card: LinearLayout? = null
    private var downKey: Int? = null
    private var idleMs: Long = 20_000L
    private val idle = Runnable { close() }

    val isShowing: Boolean get() = root != null

    fun enabled(prefs: SharedPreferences) = prefs.getBoolean(PREF_ON, true)
    fun scalePct(prefs: SharedPreferences) = prefs.getInt(PREF_SCALE, SCALE_DEFAULT).coerceIn(SCALE_MIN, SCALE_MAX)
    fun customApps(prefs: SharedPreferences) = prefs.getBoolean(PREF_CUSTOM, false)
    fun recentsOn(prefs: SharedPreferences) = prefs.getBoolean(PREF_RECENTS, false)
    fun recentsMax(prefs: SharedPreferences) = prefs.getInt(PREF_RECENTS_MAX, RECENTS_DEFAULT).coerceIn(RECENTS_MIN, RECENTS_MAX)
    fun namesMode(prefs: SharedPreferences) = prefs.getString(PREF_NAMES, "always")?.takeIf { it in setOf("always", "focus", "never") } ?: "always"
    fun timeoutIdx(prefs: SharedPreferences) = prefs.getInt(PREF_TIMEOUT_IDX, TIMEOUT_DEFAULT_IDX).coerceIn(0, TIMEOUT_SECONDS.lastIndex)

    fun homeRowApps(a: MainActivity): List<App> = with(a) {
        val all = homeApps.sortedApps()
        val byPkg = all.associateBy { it.pkg }
        val host = homeApps.host
        if (host != null && host.childCount > 0) {
            (0 until host.childCount).mapNotNull { (host.getChildAt(it)?.tag as? String)?.let(byPkg::get) }
        } else {
            val hidden = homeApps.rowHiddenSet()
            all.filter { inRow(it.pkg, hidden, it.extra) }
        }
    }

    fun pinnedApps(a: MainActivity): List<App> {
        val prefs = a.prefs
        if (!customApps(prefs)) return homeRowApps(a)
        val picked = prefs.getStringSet(PREF_APPS, emptySet()).orEmpty()
        return a.homeApps.sortedApps().filter { it.pkg in picked }
    }

    private fun recentApps(a: MainActivity, exclude: Set<String>, limit: Int): List<App> {
        if (limit <= 0) return emptyList()
        return a.homeApps.sortedApps()
            .filter { !it.pkg.startsWith(HDMI) && it.pkg != a.packageName && it.pkg !in exclude }
            .map { it to a.prefs.getLong("t_${it.pkg}", 0) }
            .filter { (app, opened) -> opened > 0 && opened > a.prefs.getLong("r_${app.pkg}", 0) }
            .sortedByDescending { it.second }
            .take(limit)
            .map { it.first }
    }

    fun currentActivity(): MainActivity? = activityRef?.get()?.takeUnless { it.isDestroyed }

    fun attach(a: MainActivity) {
        activityRef = WeakReference(a)
        appCtx = a.applicationContext
    }

    fun detach(a: MainActivity) {
        if (activityRef?.get() === a) {
            close()
            activityRef = null
        }
    }

    fun toggle(c: Context) {
        appCtx = c.applicationContext
        main.post {
            if (root != null) close() else open()
        }
    }

    fun close() {
        main.removeCallbacks(idle)
        downKey = null
        val wrapper = root ?: return
        val bar = card
        val wmCtx = appCtx ?: wrapper.context.applicationContext
        root = null
        card = null
        HomeOverride.running?.applyKeyFilter()
        val animView: View = bar ?: wrapper
        animView.animate().cancel()
        animView.animate()
            .alpha(0f)
            .translationY(wmCtx.dp(24).toFloat())
            .setDuration(160)
            .setInterpolator(DecelerateInterpolator())
            .withEndAction {
                try { wmCtx.getSystemService(WindowManager::class.java).removeView(wrapper) } catch (_: RuntimeException) {}
            }
            .start()
    }

    private fun openHome(c: Context) {
        try {
            c.startActivity(Intent(c, MainActivity::class.java).apply {
                action = Intent.ACTION_MAIN
                addCategory(Intent.CATEGORY_HOME)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
        } catch (_: Exception) {}
    }

    private fun open() {
        val wmCtx = appCtx ?: return
        val a = activityRef?.get()
        if (a == null || a.isDestroyed) {
            openHome(wmCtx)
            return
        }
        val prefs = a.prefs
        if (!enabled(prefs) || !Settings.canDrawOverlays(wmCtx)) {
            openHome(wmCtx)
            return
        }

        val pinned = pinnedApps(a)
        val recents = if (recentsOn(prefs)) recentApps(a, pinned.map { it.pkg }.toSet(), recentsMax(prefs)) else emptyList()
        val hasDivider = pinned.isNotEmpty() && recents.isNotEmpty()
        val allApps = pinned + recents
        if (allApps.isEmpty()) return

        val scale = scalePct(prefs) / 100f
        val namesMode = namesMode(prefs)
        val showNameRow = namesMode != "never"
        idleMs = TIMEOUT_SECONDS[timeoutIdx(prefs)] * 1000L

        val gap = (a.dp(a.look.space.gridGap) * scale).toInt().coerceAtLeast(a.dp(6))
        val baseW = a.homeApps.rowTileWidth().takeIf { it > 0 } ?: a.dp(134)
        val tileW = (baseW * scale).toInt().coerceAtLeast(a.dp(64))
        val baseH = if (isBannerStyle(a.homeApps.iconStyle())) baseW * 9 / 16 else (a.dp(76) * a.homeApps.rowScale()).toInt()
        val tileH = (baseH * scale).toInt().coerceAtLeast(a.dp(42))
        val dividerGap = if (hasDivider) a.dp(12) else 0
        val dividerW = if (hasDivider) maxOf(1, a.dp(1)) else 0

        val ink = Color.WHITE
        val subInk = 0xB8FFFFFF.toInt()
        val bg = 0xEB14161B.toInt()
        val rim = 0x2EFFFFFF
        val corner = a.dp(maxOf(16, a.look.shape.tileRadius + 6)).toFloat()

        val wrapper = FrameLayout(a).apply {
            setPadding(a.dp(24), a.dp(16), a.dp(24), a.dp(28))
            clipChildren = false
            clipToPadding = false
        }

        val bar = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(a.dp(20), a.dp(10), a.dp(20), a.dp(if (showNameRow) 12 else 16))
            background = GradientDrawable().apply {
                cornerRadius = corner
                setColor(bg)
                setStroke(a.dp(1), rim)
            }
            clipChildren = true
            clipToPadding = true
            clipToOutline = true
        }

        val homeHint = TextView(a).apply {
            text = "Double-tap Home for Home"
            textSize = 11f
            setTextColor(subInk)
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, a.dp(2))
        }
        bar.addView(homeHint, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        val scroller = HorizontalScrollView(a).apply {
            isHorizontalScrollBarEnabled = false
            isHorizontalFadingEdgeEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            setPadding(0, a.dp(20), 0, a.dp(6))
            clipChildren = false
            clipToPadding = false
        }

        val contentCol = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(a.dp(10), 0, a.dp(10), 0)
            clipChildren = false
            clipToPadding = false
        }

        val row = LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            clipChildren = false
            clipToPadding = false
        }

        val nameRow = if (showNameRow) LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, a.dp(8), 0, 0)
        } else null

        val tileViews = ArrayList<View>(allApps.size)
        val labelRestAlpha = if (namesMode == "focus") 0f else 0.72f

        allApps.forEachIndexed { i, app ->
            if (hasDivider && i == pinned.size) {
                val sep = View(a).apply { setBackgroundColor(0x45FFFFFF) }
                row.addView(sep, LinearLayout.LayoutParams(dividerW, (tileH * 0.62f).toInt()).apply {
                    marginStart = dividerGap
                    marginEnd = dividerGap
                })
                nameRow?.addView(View(a), LinearLayout.LayoutParams(dividerW, 1).apply {
                    marginStart = dividerGap
                    marginEnd = dividerGap
                })
            }

            val tile = with(a) { appTile(app, labeled = false) }
            tile.id = View.generateViewId()
            tile.setOnClickListener {
                close()
                with(a) { launch(app) }
            }
            val labelView = nameRow?.let {
                TextView(a).apply {
                    text = app.label
                    textSize = a.look.type.tileLabelSize.toFloat()
                    setTextColor(ink)
                    alpha = labelRestAlpha
                    gravity = Gravity.CENTER
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                }
            }
            val focusListener = tile.onFocusChangeListener
            tile.setOnFocusChangeListener { v, hasFocus ->
                resetIdle()
                focusListener?.onFocusChange(v, hasFocus)
                labelView?.animate()?.alpha(if (hasFocus) 1f else labelRestAlpha)?.setDuration(120)?.start()
                if (hasFocus) {
                    val targetX = when (i) {
                        0 -> 0
                        allApps.lastIndex -> (contentCol.width - scroller.width).coerceAtLeast(0)
                        else -> (v.left - (scroller.width - v.width) / 2).coerceIn(0, (contentCol.width - scroller.width).coerceAtLeast(0))
                    }
                    scroller.smoothScrollTo(targetX, 0)
                }
            }
            tile.setOnKeyListener { _, code, e ->
                resetIdle()
                if (e.action == KeyEvent.ACTION_DOWN && e.repeatCount == 0) downKey = code
                if (e.isCanceled) { downKey = null; return@setOnKeyListener true }
                when (code) {
                    KeyEvent.KEYCODE_DPAD_UP -> return@setOnKeyListener true
                    KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_HOME -> {
                        if (e.action == KeyEvent.ACTION_UP && downKey == code) {
                            downKey = null
                            close()
                        }
                        return@setOnKeyListener true
                    }
                    KeyEvent.KEYCODE_DPAD_LEFT -> if (i == 0) {
                        if (e.action == KeyEvent.ACTION_DOWN) tileViews.lastOrNull()?.requestFocus()
                        return@setOnKeyListener true
                    }
                    KeyEvent.KEYCODE_DPAD_RIGHT -> if (i == allApps.lastIndex) {
                        if (e.action == KeyEvent.ACTION_DOWN) tileViews.firstOrNull()?.requestFocus()
                        return@setOnKeyListener true
                    }
                }
                false
            }
            val startGap = if (i > 0 && !(hasDivider && i == pinned.size)) gap else 0
            row.addView(tile, LinearLayout.LayoutParams(tileW, tileH).apply {
                if (startGap > 0) marginStart = startGap
            })
            nameRow?.addView(labelView, LinearLayout.LayoutParams(tileW, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                if (startGap > 0) marginStart = startGap
            })
            tileViews += tile
        }

        contentCol.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        nameRow?.let { contentCol.addView(it, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)) }
        scroller.addView(contentCol, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        bar.addView(scroller, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        val normalGaps = (allApps.size - 1 - if (hasDivider) 1 else 0).coerceAtLeast(0)
        val dividerTotal = if (hasDivider) dividerW + dividerGap * 2 else 0
        val contentW = allApps.size * tileW + normalGaps * gap + dividerTotal + a.dp(62)
        val maxBarW = (a.resources.displayMetrics.widthPixels - a.dp(24)).coerceAtLeast(tileW + a.dp(62))
        val barW = minOf(maxBarW, contentW)
        wrapper.addView(bar, FrameLayout.LayoutParams(barW, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL))

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            this.title = "PlumeAppRowOverlay"
        }

        root = wrapper
        card = bar
        downKey = null
        try {
            wmCtx.getSystemService(WindowManager::class.java).addView(wrapper, lp)
        } catch (_: RuntimeException) {
            root = null
            card = null
            return
        }
        HomeOverride.running?.applyKeyFilter()
        bar.alpha = 0f
        bar.translationY = wmCtx.dp(24).toFloat()
        bar.animate().alpha(1f).translationY(0f).setDuration(180).setInterpolator(DecelerateInterpolator()).start()
        tileViews.firstOrNull()?.requestFocus()
        resetIdle()
    }

    private fun resetIdle() {
        main.removeCallbacks(idle)
        if (idleMs > 0L) main.postDelayed(idle, idleMs)
    }
}
