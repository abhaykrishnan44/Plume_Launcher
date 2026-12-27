package dev.plume

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.UserManager
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import dev.plume.allapps.HomePress
import dev.plume.home.AppRowOverlay
import dev.plume.remote.Remap
import dev.plume.setup.HomeAlarm
import dev.plume.setup.HomeEntry
import dev.plume.setup.HomeWatch
import dev.plume.setup.stockHomes

/**
 * Google TV's launcher has to stay enabled (disabling it boot-loops the TV), so we take the Home key before
 * the system sees it and open our home directly; Google TV never flashes up. Holding Home still opens the
 * Google TV dashboard. Covering Google TV whenever it shows stays as the fallback for anything else that
 * opens it (e.g. Back out of the last app). On Fire TV that cover is the only way: Fire OS keeps Home to itself.
 */
class HomeOverride : AccessibilityService() {
    override fun onServiceConnected() {
        running = this
        if (isUnlocked()) onUnlocked()
        else {
            setKeyFilter(false)
            if (!unlockListening) {
                unlockListening = true
                registerReceiver(unlockReceiver, IntentFilter(Intent.ACTION_USER_UNLOCKED))
            }
        }
    }

    /** The shortcut prefs and the stock home list live in credential storage, so wait until Android unlocks the user. */
    private fun onUnlocked() {
        if (unlocked) return
        unlocked = true
        if (unlockListening) {
            unlockListening = false
            unregisterReceiver(unlockReceiver)
        }
        applyKeyFilter()
        updateSuspended()
        loadHomes()
        if (!listening) {
            listening = true
            registerReceiver(packageReceiver, IntentFilter().apply {
                addAction(Intent.ACTION_PACKAGE_ADDED)
                addAction(Intent.ACTION_PACKAGE_REMOVED)
                addAction(Intent.ACTION_PACKAGE_CHANGED)
                addDataScheme("package")
            })
            val overlayFilter = IntentFilter().apply {
                addAction(AppRowOverlay.ACTION_TOGGLE)
                addAction(AppRowOverlay.ACTION_CLOSE)
                addAction(ACTION_HOME_PRESS)
                addAction(ACTION_FORCE_CLOSED)
            }
            if (Build.VERSION.SDK_INT >= 33) {
                registerReceiver(overlayReceiver, overlayFilter, Context.RECEIVER_EXPORTED)
            } else {
                @Suppress("UnspecifiedRegisterReceiverFlag")
                registerReceiver(overlayReceiver, overlayFilter)
            }
        }
        HomeAlarm.engage(this)
    }

    private fun isUnlocked() = getSystemService(UserManager::class.java)?.isUserUnlocked == true

    private fun setKeyFilter(filter: Boolean) {
        val flag = AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS
        serviceInfo = serviceInfo.apply { flags = if (filter) flags or flag else flags and flag.inv() }
    }

    /**
     * Seeing keys costs volume its hold on TVs: Android acts on Volume before any service sees it and the key never
     * repeats. Smooth volume turns key filtering off unless window previews or remote keys need it.
     * Home is then caught by the window watcher below, which shows the TV's own home for about a second.
     * Fire OS never passes remote keys to us, so there filtering is always off. While Cue's pill shows over an app,
     * filtering is on, so Up can open it.
     */
    fun applyKeyFilter() {
        val filter = unlocked && !fireTv(this) && (!getSharedPreferences("home", MODE_PRIVATE).getBoolean("smooth_volume", false) ||
            Remap.all(this).isNotEmpty() || Remap.learn != null || AppRowOverlay.isShowing)
        setKeyFilter(filter)
    }

    /** Turned off, from Plume's switch or Android's Accessibility settings: the app mustn't turn it back on. */
    override fun onUnbind(intent: Intent?): Boolean {
        running = null
        unlocked = false
        handler.removeCallbacks(jump)
        AppRowOverlay.close()
        if (unlockListening) {
            unlockListening = false
            unregisterReceiver(unlockReceiver)
        }
        if (listening) {
            listening = false
            unregisterReceiver(packageReceiver)
            unregisterReceiver(overlayReceiver)
        }
        if (isUnlocked()) {
            HomeAlarm.release(this)
            getSharedPreferences("home", MODE_PRIVATE).edit().putBoolean("home_off", true).apply()
        }
        return super.onUnbind(intent)
    }

    override fun onKeyEvent(e: KeyEvent): Boolean {
        if (!unlocked || suspended) return false
        // Jio BLE Remote maps Linux KEY_HOMEPAGE (scancode 172) to F12 so jio-remap.sh can handle Home;
        // swallow it so foreground apps (e.g. Netflix) never receive a stray key press.
        if (e.keyCode == KeyEvent.KEYCODE_F12 && e.scanCode == 172) return true
        if (e.keyCode == KeyEvent.KEYCODE_BACK && e.deviceId >= 0 &&
            e.device?.name?.contains("JIO BLE Remote") == true) {
            if (e.action == KeyEvent.ACTION_UP && !e.isCanceled && e.eventTime - e.downTime < LONG_PRESS_MS) {
                if (AppRowOverlay.isShowing) AppRowOverlay.close()
                else performGlobalAction(GLOBAL_ACTION_BACK)
            }
            return true
        }
        if (e.keyCode != KeyEvent.KEYCODE_HOME) { homePress.reset(); return remap(e) }
        // Decided on release, by how long it was held: this TV's remote doesn't reliably send key repeats.
        if (e.action == KeyEvent.ACTION_UP && !e.isCanceled) {
            if (e.eventTime - e.downTime < LONG_PRESS_MS) {
                if (homePress.released(e.eventTime)) goHome(recents = true)
                else goHome(recents = false)
            } else {
                homePress.reset()
                performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
            }
        }
        if (e.isCanceled) homePress.reset()
        return true
    }

    /** Keys the user changed in Plume settings (see [Remap]); any other key goes on to the system untouched. */
    private fun remap(e: KeyEvent): Boolean {
        if (Remap.kept(e)) return false
        val id = Remap.id(e)
        if (id == Remap.pending) { // the key just learned: its repeats and release never reach anyone
            if (e.action == KeyEvent.ACTION_UP) Remap.pending = null
            return true
        }
        Remap.learn?.let { learn ->
            if (e.action == KeyEvent.ACTION_DOWN && e.repeatCount == 0) {
                Remap.pending = id
                learn(e)
            }
            return true
        }
        val m = Remap.lookup(Remap.all(this), e.keyCode, e.scanCode) ?: return false
        // Decided on release, like Home: this TV's remote doesn't reliably send key repeats.
        if (e.action == KeyEvent.ACTION_UP && !e.isCanceled) {
            val action = if (e.eventTime - e.downTime >= LONG_PRESS_MS && m.long.isNotEmpty()) m.long else m.short
            if (action.isNotEmpty()) Remap.run(this, action)
        }
        return true
    }

    private val handler = Handler(Looper.getMainLooper())
    private val homePress = HomePress()
    private var lastForeground: String? = null
    private var foregroundApp: String? = null
    private val watch by lazy { HomeWatch(fireTv(this)) { homes } }
    private var homes = emptyMap<String, Set<String>>()
    private var suspended = false
    private var listening = false
    private var unlocked = false
    private var unlockListening = false
    private val unlockReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) = onUnlocked()
    }
    private val packageReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            updateSuspended()
            loadHomes()
        }
    }
    private val overlayReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            when (i.action) {
                AppRowOverlay.ACTION_CLOSE -> AppRowOverlay.close()
                ACTION_HOME_PRESS -> {
                    AppRowOverlay.close()
                    val a = AppRowOverlay.currentActivity()
                    if (a != null && a.resumed) {
                        a.returnKey = null
                        if (!a.handleInPlaceHome()) a.focusHomeTarget(null)
                    } else {
                        goHome(recents = false)
                    }
                }
                ACTION_FORCE_CLOSED -> {
                    val pkg = i.getStringExtra("pkg")
                    if (!pkg.isNullOrEmpty() && pkg != packageName) {
                        getSharedPreferences("home", MODE_PRIVATE).edit().putLong("r_$pkg", System.currentTimeMillis()).apply()
                    }
                }
                else -> AppRowOverlay.toggle(c)
            }
        }
    }
    private val jump = Runnable { watch.jumped(); goHome() }

    /** Plume (the home screen or a remote key) starts an activity: see [HomeWatch.launched]. */
    fun launched() = watch.launched(SystemClock.uptimeMillis())

    override fun startActivity(intent: Intent?) { launched(); super.startActivity(intent) }

    override fun onAccessibilityEvent(e: AccessibilityEvent) {
        if (!unlocked || e.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = e.packageName?.toString() ?: return
        if (pkg != lastForeground) {
            lastForeground = pkg
            foregroundApp = pkg.takeIf {
                it != packageName && it !in homes && it != "android" && it != "com.android.systemui" &&
                    (packageManager.getLeanbackLaunchIntentForPackage(it) ?: packageManager.getLaunchIntentForPackage(it)) != null
            }
            if (foregroundApp != null) {
                getSharedPreferences("home", MODE_PRIVATE).edit().putLong("t_$pkg", System.currentTimeMillis()).apply()
            }
        }
        val after = watch.opened(pkg, e.className?.toString(), SystemClock.uptimeMillis())
        if (after == HomeWatch.KEEP) return // the waiting jump stays
        handler.removeCallbacks(jump) // any other window opening means Home wasn't where we were going
        after?.let { handler.postDelayed(jump, it) }
    }

    fun openRecentApps() = goHome(recents = true)

    private fun updateSuspended() {
        suspended = try {
            packageManager.getApplicationInfo(packageName, 0).flags and ApplicationInfo.FLAG_SUSPENDED != 0
        } catch (_: Exception) {
            false
        }
    }

    /** The stock launchers' home screens, asked of the system when the service starts and when a package changes. */
    private fun loadHomes() {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        homes = stockHomes(packageManager.queryIntentActivities(home, 0).map {
            val a = it.activityInfo
            HomeEntry(a.packageName, a.name, a.targetActivity)
        })
    }

    // Marked as Home so the setup check can tell it from Plume being opened from the apps list.
    private fun goHome(recents: Boolean = false) {
        AppRowOverlay.close()
        if (suspended) return
        val home = Intent(this, MainActivity::class.java).setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            .putExtra(Remap.OPEN_RECENT_APPS, recents).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (!HomeAlarm.start(this, home)) super.startActivity(home)
    }

    override fun onInterrupt() {}

    companion object {
        /** The bound service, so Plume's switch can turn it off without any permission. */
        var running: HomeOverride? = null
            private set
        private const val LONG_PRESS_MS = 500L
        const val ACTION_HOME_PRESS = "dev.plume.HOME_PRESS"
        const val ACTION_FORCE_CLOSED = "dev.plume.FORCE_CLOSED"

        /** Fire OS keeps Amazon's home and ignores the home role; Plume can only cover it (see [HomeWatch]). */
        fun fireTv(c: Context) = c.packageManager.hasSystemFeature("amazon.hardware.fire_tv")
    }
}
