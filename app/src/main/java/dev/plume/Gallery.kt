package dev.plume

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.service.dreams.DreamService
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import dev.plume.screensaver.AerialShow
import dev.plume.screensaver.aerialFiles

/**
 * The Aerial Views screensaver. Picked in launcher settings, which also restore the previous one when turned off.
 * ◀ ▶ step through the downloaded scenes; any other key leaves to the launcher's home screen.
 */
class GalleryDream : DreamService() {
    private var aerial: AerialShow? = null

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        isInteractive = true
        isFullscreen = true
        val scenes = aerialFiles(this)
        if (scenes.isEmpty()) {
            setContentView(View(this).apply { setBackgroundColor(0xFF000000.toInt()) })
            return
        }
        aerial = AerialShow(this, scenes).also { setContentView(it.view) }
    }

    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        if (e.keyCode == KeyEvent.KEYCODE_DPAD_LEFT || e.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) {
            if (e.action == KeyEvent.ACTION_DOWN) aerial?.step(if (e.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) 1 else -1)
            return true
        }
        if (e.action == KeyEvent.ACTION_UP) {
            startActivity(Intent(this, MainActivity::class.java).setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            finish()
        }
        return true
    }

    override fun onDetachedFromWindow() {
        aerial?.release()
        aerial = null
        super.onDetachedFromWindow()
    }
}

/** Previews Plume's Aerial Views screensaver without a system "dream now" activity. */
@Suppress("DEPRECATION")
class GalleryPreview : Activity() {
    private var aerial: AerialShow? = null

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        val scenes = aerialFiles(this)
        if (scenes.isEmpty()) {
            setContentView(View(this).apply { setBackgroundColor(0xFF000000.toInt()) })
            return
        }
        aerial = AerialShow(this, scenes).also { setContentView(it.view) }
    }

    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        if (e.keyCode == KeyEvent.KEYCODE_DPAD_LEFT || e.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) {
            if (e.action == KeyEvent.ACTION_DOWN) aerial?.step(if (e.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) 1 else -1)
        } else if (e.action == KeyEvent.ACTION_UP) finish()
        return true
    }

    override fun onStop() {
        super.onStop()
        finish()
    }

    override fun onDestroy() {
        aerial?.release()
        aerial = null
        super.onDestroy()
    }
}
