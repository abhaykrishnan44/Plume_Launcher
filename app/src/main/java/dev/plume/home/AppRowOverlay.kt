package dev.plume.home

import android.content.Context
import android.content.Intent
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
import dev.plume.ui.dp
import java.lang.ref.WeakReference

/**
 * Floating Plume Home app row drawn over other apps via [WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY].
 * Uses [MainActivity.appTile], [HomeApps], and [MainActivity.look] so the tiles, theme, icon packs, and
 * focus style match Plume Home exactly. Up opens Plume Home; Down, Home, or Back hides the overlay.
 */
internal object AppRowOverlay {
    const val ACTION_TOGGLE = "dev.plume.RECENT_OVERLAY"
    const val ACTION_CLOSE = "dev.plume.CLOSE_OVERLAY"
    private const val IDLE_MS = 20_000L

    private val main by lazy { Handler(Looper.getMainLooper()) }
    private var activityRef: WeakReference<MainActivity>? = null
    private var appCtx: Context? = null
    private var root: FrameLayout? = null
    private var card: LinearLayout? = null
    private var downKey: Int? = null
    private val idle = Runnable { close() }

    val isShowing: Boolean get() = root != null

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
        if (!Settings.canDrawOverlays(wmCtx)) {
            openHome(wmCtx)
            return
        }

        val apps = with(a) {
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
        if (apps.isEmpty()) return

        val gap = a.dp(a.look.space.gridGap)
        val tileW = a.homeApps.rowTileWidth().takeIf { it > 0 } ?: a.dp(134)
        val tileH = if (isBannerStyle(a.homeApps.iconStyle())) {
            tileW * 9 / 16
        } else {
            (a.dp(76) * a.homeApps.rowScale()).toInt()
        }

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
            setPadding(a.dp(20), a.dp(10), a.dp(20), a.dp(12))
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
            text = "▲ Home"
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

        val nameRow = LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, a.dp(8), 0, 0)
        }

        apps.forEachIndexed { i, app ->
            val tile = with(a) { appTile(app, labeled = false) }
            tile.id = View.generateViewId()
            tile.setOnClickListener {
                close()
                with(a) { launch(app) }
            }
            val labelView = TextView(a).apply {
                text = app.label
                textSize = a.look.type.tileLabelSize.toFloat()
                setTextColor(ink)
                alpha = 0.72f
                gravity = Gravity.CENTER
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }
            val focusListener = tile.onFocusChangeListener
            tile.setOnFocusChangeListener { v, hasFocus ->
                resetIdle()
                focusListener?.onFocusChange(v, hasFocus)
                labelView.animate().alpha(if (hasFocus) 1f else 0.72f).setDuration(120).start()
                if (hasFocus) {
                    val targetX = when (i) {
                        0 -> 0
                        apps.lastIndex -> (contentCol.width - scroller.width).coerceAtLeast(0)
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
                    KeyEvent.KEYCODE_DPAD_UP -> {
                        if (e.action == KeyEvent.ACTION_UP && downKey == code) {
                            downKey = null
                            close()
                            openHome(wmCtx)
                        }
                        return@setOnKeyListener true
                    }
                    KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_HOME -> {
                        if (e.action == KeyEvent.ACTION_UP && downKey == code) {
                            downKey = null
                            close()
                        }
                        return@setOnKeyListener true
                    }
                    KeyEvent.KEYCODE_DPAD_LEFT -> if (i == 0) {
                        if (e.action == KeyEvent.ACTION_DOWN) row.getChildAt(apps.lastIndex)?.requestFocus()
                        return@setOnKeyListener true
                    }
                    KeyEvent.KEYCODE_DPAD_RIGHT -> if (i == apps.lastIndex) {
                        if (e.action == KeyEvent.ACTION_DOWN) row.getChildAt(0)?.requestFocus()
                        return@setOnKeyListener true
                    }
                }
                false
            }
            row.addView(tile, LinearLayout.LayoutParams(tileW, tileH).apply {
                if (i > 0) marginStart = gap
            })
            nameRow.addView(labelView, LinearLayout.LayoutParams(tileW, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                if (i > 0) marginStart = gap
            })
        }

        contentCol.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        contentCol.addView(nameRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        scroller.addView(contentCol, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        bar.addView(scroller, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        val contentW = apps.size * tileW + (apps.size - 1) * gap + a.dp(62)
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
        row.getChildAt(0)?.requestFocus()
        resetIdle()
    }

    private fun resetIdle() {
        main.removeCallbacks(idle)
        main.postDelayed(idle, IDLE_MS)
    }
}
