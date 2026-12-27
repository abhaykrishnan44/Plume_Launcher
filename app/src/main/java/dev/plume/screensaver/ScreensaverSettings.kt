package dev.plume.screensaver

import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import android.view.View
import dev.plume.GalleryDream
import dev.plume.GalleryPreview
import dev.plume.MainActivity
import dev.plume.MainActivity.Companion.CHOSEN
import dev.plume.MainActivity.Companion.WRITE_SECURE
import dev.plume.R
import dev.plume.settings.page
import dev.plume.settings.renderSettings
import dev.plume.settings.showPage
import dev.plume.setup.fireTv
import dev.plume.ui.label
import dev.plume.wallpaper.Tile
import dev.plume.wallpaper.VideoScene
import dev.plume.wallpaper.downloadVideoScene
import dev.plume.wallpaper.returnTo
import dev.plume.wallpaper.wallGrid
import dev.plume.wallpaper.wallpaperDir
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

// ---------- screensaver ----------
// Aerial Views on: remember whatever screensaver was set and switch to ours.
// Off: put that one back. Needs the adb-granted WRITE_SECURE_SETTINGS, like the Home service.

internal fun MainActivity.gallery() = ComponentName(this, GalleryDream::class.java).flattenToString()

internal fun MainActivity.currentScreensaver() = Settings.Secure.getString(contentResolver, "screensaver_components").orEmpty()

internal fun MainActivity.galleryOn() = currentScreensaver() == gallery()

internal fun MainActivity.screensaverName(component: String = currentScreensaver()): String {
    val pkg = ComponentName.unflattenFromString(component)?.packageName ?: return getString(R.string.off)
    return try {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
    } catch (e: PackageManager.NameNotFoundException) {
        getString(R.string.system_default)
    }
}

internal fun MainActivity.aerialScreensaverOn() = galleryOn()

internal fun MainActivity.pickScreensaver(focus: Int = 0) {
    val other = if (galleryOn()) prefs.getString("prev_screensaver", "").orEmpty() else currentScreensaver()
    showPage(getString(R.string.screensaver), listOf(
        page(getString(R.string.aerial_views), if (aerialScreensaverOn()) CHOSEN else aerialFiles(this).size.let { resources.getQuantityString(R.plurals.n_scenes, it, it) }) {
            pickAerialScenes()
        },
        page(screensaverName(other), if (galleryOn()) "" else CHOSEN) {
            if (galleryOn()) stopGallery()
            pickScreensaver(1)
        },
    ), focus) { renderSettings(R.string.screensaver) }
}

/**
 * Aerial Views: turn it on, then the Apple scenes. A scene on disk (from here or from the video wallpaper)
 * plays at once; selecting it offers Remove. A scene not on disk downloads into the shared wallpaper folder.
 */
internal fun MainActivity.pickAerialScenes(focus: Int = 0) {
    val dir = wallpaperDir() ?: return
    val onDisk = aerialFiles(this)
    val mb = onDisk.sumOf { it.length() } / (1024 * 1024)
    val rows = listOf(
        page(getString(R.string.use_aerial_views), if (aerialScreensaverOn()) CHOSEN else resources.getQuantityString(R.plurals.aerial_on_disk, onDisk.size, onDisk.size, mb)) {
            if (onDisk.isEmpty()) toast(getString(R.string.aerial_download_first), long = true)
            else useGallery()
            pickAerialScenes(0)
        },
    ) + aerialScenes(this).groupBy { it.category }.entries.sortedByDescending { it.value.size }.mapIndexed { i, (kind, list) ->
        val have = list.count { File(dir, it.file).isFile }
        page(kind, "${resources.getQuantityString(R.plurals.n_scenes, list.size, list.size)}${if (have > 0) " · $have ✓" else ""}  ›") {
            pickAerialKind(kind, list.sortedBy { it.name }) { pickAerialScenes(i + 1) }
        }
    }
    showPage(getString(R.string.aerial_views), rows, focus) { pickScreensaver(0) }
}

/** One kind of Apple scene for the screensaver: OK downloads a scene, or offers to remove one that is on the TV. */
internal fun MainActivity.pickAerialKind(kind: String, scenes: List<VideoScene>, focusOn: String? = null, back: () -> Unit) {
    val dir = wallpaperDir() ?: return
    val tiles = scenes.map { scene ->
        val file = File(dir, scene.file)
        val detail = when {
            aerialDownload == scene.file -> getString(R.string.downloading)
            file.isFile -> "${file.length() / (1024 * 1024)} MB"
            else -> null
        }
        if (file.isFile) {
            Tile(scene.name, "video:${file.name}", downloaded = true, detail = detail) {
                removeAerialScene(scene, file) { pickAerialKind(kind, scenes, scene.name, back) }
            }
        } else {
            Tile(scene.name, "vscene:${scene.file}", detail = detail) {
                downloadAerialScene(scene, file) { pickAerialKind(kind, scenes, scene.name, back) }
            }
        }
    }
    wallGrid(kind, listOf(null to tiles), dark, "", focusOn,
        columns = 3, tileHeight = 62, crumb = getString(R.string.aerial_views)) { back() }
}

internal fun MainActivity.removeAerialScene(scene: VideoScene, file: File, back: () -> Unit) {
    showPage(scene.name, listOf(page(getString(R.string.delete)) {
        val choice = "video:${file.name}"
        // The wallpaper still uses it: keep it, or Home would lose its picture.
        if (choice == prefs.getString("wp_dark", null)) {
            toast(getString(R.string.aerial_in_use), long = true)
        } else {
            file.delete()
            if (aerialScreensaverOn() && aerialFiles(this).isEmpty()) stopGallery()
        }
        back()
    })) { back() }
}

internal fun MainActivity.downloadAerialScene(scene: VideoScene, file: File, back: () -> Unit) {
    if (aerialDownload != null) return toast(getString(R.string.downloading))
    aerialDownload = scene.file
    back()
    io.execute {
        val ok = downloadVideoScene(scene, file, AtomicBoolean(false)) {}
        ui.post {
            aerialDownload = null
            if (isDestroyed) return@post
            if (!ok) toast(getString(R.string.video_download_failed), long = true)
            if (settingsScrim.visibility == View.VISIBLE) back()
        }
    }
}

internal fun MainActivity.useGallery() {
    prefs.edit().putString("ss_folder", AERIAL_SCREENSAVER).apply()
    if (galleryOn()) return
    if (checkSelfPermission(WRITE_SECURE) != PackageManager.PERMISSION_GRANTED) {
        toast(getString(R.string.choose_gallery_hint), long = true, system = true)
        return openScreensaverSettings()
    }
    prefs.edit().putString("prev_screensaver", currentScreensaver()).apply()
    Settings.Secure.putString(contentResolver, "screensaver_components", gallery())
    Settings.Secure.putInt(contentResolver, "screensaver_enabled", 1)
}

/** Back to whatever screensaver was set before Plume's Aerial Views. */
internal fun MainActivity.stopGallery() {
    if (checkSelfPermission(WRITE_SECURE) != PackageManager.PERMISSION_GRANTED) return openScreensaverSettings()
    Settings.Secure.putString(contentResolver, "screensaver_components", prefs.getString("prev_screensaver", "") ?: "")
}

internal fun MainActivity.readDreamSetting(key: String): String? = if (key == Settings.System.SCREEN_OFF_TIMEOUT)
    Settings.System.getString(contentResolver, key) else Settings.Secure.getString(contentResolver, key)

internal fun MainActivity.screensaverDelayName(): String {
    if (readDreamSetting("screensaver_enabled") == "0") return getString(R.string.never)
    val key = if (fireTv() && readDreamSetting("contextual_screen_off_timeout") != null)
        "contextual_screen_off_timeout" else Settings.System.SCREEN_OFF_TIMEOUT
    val ms = readDreamSetting(key)?.toLongOrNull() ?: return ""
    if (ms <= 0 || ms % 60_000 != 0L) return ""
    val minutes = (ms / 60_000).toInt()
    return resources.getQuantityString(R.plurals.screensaver_minutes, minutes, minutes)
}

internal fun MainActivity.pickScreensaverDelay() {
    if (checkSelfPermission(WRITE_SECURE) != PackageManager.PERMISSION_GRANTED) {
        val hint = label(getString(R.string.screensaver_delay_permission) + "\n\nadb shell pm grant $packageName $WRITE_SECURE", 14f, look)
            .apply { maxLines = 8; ellipsize = null }
        return showPage(getString(R.string.screensaver_timing),
            listOf(page(getString(R.string.act_settings), "") { openScreensaverSettings() }), top = hint) {
            renderSettings(R.string.screensaver_timing)
        }
    }
    val choices = SCREENSAVER_DELAYS
    val current = screensaverDelayName()
    showPage(getString(R.string.screensaver_timing), choices.map { minutes ->
        val name = if (minutes == 0) getString(R.string.never)
            else resources.getQuantityString(R.plurals.screensaver_minutes, minutes, minutes)
        page(name, if (name == current) CHOSEN else "") {
            try {
                saveScreensaverDelay(minutes, fireTv(), { readDreamSetting(it) }) { key, value ->
                    if (key == Settings.System.SCREEN_OFF_TIMEOUT) Settings.System.putString(contentResolver, key, value)
                    else Settings.Secure.putString(contentResolver, key, value)
                }
            } catch (e: Exception) {
                android.util.Log.w("Plume", "Could not save screensaver timing", e)
                toast(getString(R.string.screensaver_delay_failed), long = true)
            }
            pickScreensaverDelay()
        }
    } + page(getString(R.string.act_settings), "") { openScreensaverSettings() },
        maxOf(0, choices.indexOfFirst { minutes ->
            current == if (minutes == 0) getString(R.string.never)
                else resources.getQuantityString(R.plurals.screensaver_minutes, minutes, minutes)
        })) { renderSettings(R.string.screensaver_timing) }
}

/** Android's screensaver settings (timing, sleep): plain Android TV and Google TV name them differently. */
internal fun MainActivity.sleepDelayName(): String {
    val ms = readDreamSetting("sleep_timeout")?.toLongOrNull() ?: return ""
    if (ms <= 0L) return getString(R.string.never)
    if (ms % 60_000L != 0L) return ""
    val minutes = (ms / 60_000L).toInt()
    return resources.getQuantityString(R.plurals.screensaver_minutes, minutes, minutes)
}

internal fun MainActivity.pickSleepDelay() {
    if (checkSelfPermission(WRITE_SECURE) != PackageManager.PERMISSION_GRANTED) {
        val hint = label(getString(R.string.screensaver_delay_permission) + "\n\nadb shell pm grant $packageName $WRITE_SECURE", 14f, look)
            .apply { maxLines = 8; ellipsize = null }
        return showPage(getString(R.string.sleep_timing),
            listOf(page(getString(R.string.act_settings), "") { openScreensaverSettings() }), top = hint) {
            renderSettings(R.string.sleep_timing)
        }
    }
    val current = sleepDelayName()
    showPage(getString(R.string.sleep_timing), SLEEP_DELAYS.map { minutes ->
        val name = if (minutes == 0) getString(R.string.never)
        else resources.getQuantityString(R.plurals.screensaver_minutes, minutes, minutes)
        page(name, if (name == current) CHOSEN else "") {
            val value = if (minutes == 0) "-1" else (minutes * 60_000L).toString()
            try {
                check(Settings.Secure.putString(contentResolver, "sleep_timeout", value))
            } catch (e: Exception) {
                android.util.Log.w("Plume", "Could not save sleep timeout", e)
                toast(getString(R.string.sleep_timing_failed), long = true)
            }
            pickSleepDelay()
        }
    }, maxOf(0, SLEEP_DELAYS.indexOfFirst { minutes ->
        current == if (minutes == 0) getString(R.string.never)
        else resources.getQuantityString(R.plurals.screensaver_minutes, minutes, minutes)
    })) { renderSettings(R.string.sleep_timing) }
}

internal fun MainActivity.openScreensaverSettings() {
    returnTo(R.string.screensaver_timing)
    for (action in listOf(Settings.ACTION_DREAM_SETTINGS, "com.google.android.tv.settings.ambient")) {
        try {
            return startActivity(Intent(action))
        } catch (e: Exception) {
        }
    }
    openSettings(Settings.ACTION_SETTINGS)
}

internal fun MainActivity.testScreensaver() {
    returnTo(R.string.test_screensaver, dream = !galleryOn())
    startScreensaver()
}

/** Plume previews its own content; other screensavers use the system entry point. */
internal fun MainActivity.startScreensaver() {
    if (galleryOn()) return startActivity(Intent(this, GalleryPreview::class.java))
    try {
        startActivity(Intent(Intent.ACTION_MAIN).setClassName("com.android.systemui", "com.android.systemui.Somnambulator"))
    } catch (e: Exception) {
        toast(getString(R.string.cant_dream))
    }
}
