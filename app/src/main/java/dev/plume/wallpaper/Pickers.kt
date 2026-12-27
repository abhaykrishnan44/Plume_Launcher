package dev.plume.wallpaper

import dev.plume.screensaver.aerialScreensaverOn
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.tv.TvContract
import android.net.ConnectivityManager
import android.os.SystemClock
import android.provider.Settings
import android.text.InputType
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.ViewOutlineProvider
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.VideoView
import dev.plume.MainActivity
import dev.plume.R
import dev.plume.home.Prog
import dev.plume.home.Watch
import dev.plume.home.appName
import dev.plume.home.channelKey
import dev.plume.home.ink
import dev.plume.ui.label
import dev.plume.ui.openStream
import dev.plume.home.tile
import dev.plume.screensaver.aerialScenes
import dev.plume.ui.Qr
import dev.plume.ui.dp
import dev.plume.wallpaper.PackPhoto
import dev.plume.wallpaper.VideoScene
import dev.plume.wallpaper.downloadVideoScene
import dev.plume.wallpaper.packFileName
import dev.plume.wallpaper.validVideo
import dev.plume.wallpaper.availableVideoScenes
import dev.plume.wallpaper.videoScenes
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import dev.plume.MainActivity.RowStyle
import dev.plume.MainActivity.Companion.AREA_ALL
import dev.plume.MainActivity.Companion.WALLPAPER_CARD
import dev.plume.MainActivity.Companion.PACK_URL
import dev.plume.MainActivity.Companion.REPO
import dev.plume.MainActivity.Companion.DECELERATE
import dev.plume.ui.DARK_BG
import dev.plume.MainActivity.Companion.CHOSEN
import dev.plume.settings.wallpaperThumb
import dev.plume.settings.icon
import dev.plume.settings.panelFocus
import dev.plume.settings.renderSettings
import dev.plume.settings.page
import dev.plume.settings.showPage
import dev.plume.settings.groupTitle
import dev.plume.settings.toggle
import dev.plume.settings.textField

internal fun MainActivity.wallpaperPickerOpen() = settingsScrim.visibility == View.VISIBLE && lastSettings == R.string.wallpaper

internal fun MainActivity.pickWallpaper(forDark: Boolean, focusOn: String? = null) {
    lastSettings = R.string.wallpaper
    val current = currentWallpaper(forDark)
    val active = getString(R.string.wall_in_use)
    val summary = LinearLayout(this).apply {
        id = View.generateViewId()
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(10), dp(8), dp(10), dp(8))
        addView(wallpaperThumb(current, forDark, true), LinearLayout.LayoutParams(dp(104), dp(59)))
        addView(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), 0, 0, 0)
            addView(label(active, 12f, look).apply { setTextColor(look.valueInk()) })
            addView(label(wallpaperName(current), 17f, look).apply {
                setTextColor(look.focusInk())
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            })
        }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        addView(icon(R.drawable.ms_chevron_right, 20, look.iconInk(false)))
        setOnClickListener { pickActiveWallpaper(forDark) }
        val idle = GradientDrawable().apply { cornerRadius = dp(12).toFloat(); setColor(look.ink(.06f)) }
        panelFocus(this, 12, null, AREA_ALL) { if (!it) background = idle }
        background = idle
    }
    val categories = listOf(
        Tile(getString(R.string.wall_my_photos), cover = R.drawable.wall_cover_photos, captionIcon = R.drawable.ms_photo_library) { pickMyPhotos(forDark) },
        Tile(getString(R.string.wall_collection), help = R.string.help_built_in, cover = R.drawable.wall_cover_collection, captionIcon = R.drawable.ms_landscape) { pickBuiltIn(forDark) },
        Tile(getString(R.string.aerial_views), cover = R.drawable.wall_cover_aerial, captionIcon = R.drawable.ms_movie) { pickVideoWallpaper(forDark) },
        Tile(getString(R.string.wall_automatic), cover = R.drawable.wall_cover_automatic, captionIcon = R.drawable.ms_shuffle) { pickAutomaticWallpaper(forDark) },
    )
    val entry = when (focusOn) {
        getString(R.string.built_in) -> getString(R.string.wall_collection)
        getString(R.string.manage_videos) -> getString(R.string.aerial_views)
        getString(R.string.my_uploads), getString(R.string.choose_from_tv) -> getString(R.string.wall_my_photos)
        else -> focusOn ?: getString(R.string.wall_my_photos)
    }
    wallGrid(getString(R.string.wallpaper), listOf(R.string.wall_browse to categories), forDark, "", entry,
        listOf(active to summary), columns = 2, tileHeight = 86) { renderSettings(WALLPAPER_CARD) }
}

internal fun MainActivity.pickActiveWallpaper(forDark: Boolean) {
    val current = currentWallpaper(forDark)
    val back = { pickWallpaper(forDark, getString(R.string.wall_in_use)) }
    val again = { pickActiveWallpaper(forDark) }
    val rows = mutableListOf<Triple<String, String, () -> Unit>>()
    if (current == AERIAL_AUTO_CHOICE) {
        val all = downloadedAerialFiles()
        val sel = aerialAutoSelection()
        val countLabel = if (sel.isEmpty()) getString(R.string.aerial_auto_all, all.size) else getString(R.string.aerial_auto_selected, sel.size)
        val cycleLabel = getString(AERIAL_CYCLE_MINUTES.getValue(aerialCycleMinutes()))
        rows += page(getString(R.string.aerial_auto_choose_videos), countLabel) { pickAerialAutoSelection(forDark, back = again) }
        rows += page(getString(R.string.aerial_auto_cycle_time), cycleLabel) { pickAerialCycleEvery(again) }
        rows += page(getString(R.string.aerial_auto_next_video)) { nextAerialVideo(); again() }
    } else if (current == PHOTOS_AUTO_CHOICE || current == COLLECTION_AUTO_CHOICE) {
        val all = allAutoChoices(current)
        val sel = autoSelection(current)
        val countLabel = if (sel.isEmpty()) getString(R.string.auto_all_photos, all.size) else getString(R.string.aerial_auto_selected, sel.size)
        val cycleLabel = getString(PHOTO_CYCLE_MINUTES.getValue(autoCycleMinutes(current)))
        rows += page(getString(R.string.auto_choose_photos), countLabel) { pickAutoPhotoSelection(current, forDark, back = again) }
        rows += page(getString(R.string.auto_cycle_time), cycleLabel) { pickAutoCycleEvery(current, again) }
        rows += page(getString(R.string.auto_next_photo)) { nextAutoWallpaper(current); again() }
    }
    val preview = wallpaperThumb(current, forDark, true)
    val controls = rows.ifEmpty {
        listOf(page(getString(R.string.wall_preview)) { previewWallpaper(current, again) })
    }
    val styles = controls.map { (title) ->
        RowStyle(icon = when (title) {
            getString(R.string.wall_edit_photos), getString(R.string.aerial_auto_choose_videos), getString(R.string.auto_choose_photos) -> R.drawable.ms_photo_library
            getString(R.string.folder_photo_changes), getString(R.string.aerial_auto_cycle_time), getString(R.string.auto_cycle_time) -> R.drawable.ms_schedule
            getString(R.string.wall_shuffle_now), getString(R.string.aerial_auto_next_video), getString(R.string.auto_next_photo) -> R.drawable.ms_shuffle
            getString(R.string.wp_sources) -> R.drawable.ms_filter_list
            getString(R.string.tmdb_artwork) -> R.drawable.ms_landscape
            else -> R.drawable.ms_play_circle
        })
    }
    showPage(wallpaperName(current), controls, top = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        addView(preview, LinearLayout.LayoutParams(MATCH_PARENT, dp(145)))
    }, styles = styles, crumb = getString(R.string.wallpaper), back = back)
}

internal fun MainActivity.pickAutomaticWallpaper(forDark: Boolean, focusOn: String? = null) {
    val tiles = listOf(
        Tile(getString(R.string.wall_my_photos), PHOTOS_AUTO_CHOICE, cover = R.drawable.wall_cover_photos, captionIcon = R.drawable.ms_photo_library) {
            if (allAutoChoices(PHOTOS_AUTO_CHOICE).isEmpty()) {
                toast(getString(R.string.auto_no_photos), long = true)
                pickMyPhotos(forDark)
            } else {
                setWallpaper(forDark, PHOTOS_AUTO_CHOICE)
                pickActiveWallpaper(forDark)
            }
        },
        Tile(getString(R.string.wall_collection), COLLECTION_AUTO_CHOICE, cover = R.drawable.wall_cover_collection, captionIcon = R.drawable.ms_landscape) {
            if (allAutoChoices(COLLECTION_AUTO_CHOICE).isEmpty()) {
                toast(getString(R.string.auto_no_collection), long = true)
                pickBuiltIn(forDark)
            } else {
                setWallpaper(forDark, COLLECTION_AUTO_CHOICE)
                pickActiveWallpaper(forDark)
            }
        },
        Tile(getString(R.string.aerial_views), AERIAL_AUTO_CHOICE, cover = R.drawable.wall_cover_aerial, captionIcon = R.drawable.ms_movie) {
            if (downloadedAerialFiles().isEmpty()) {
                toast(getString(R.string.aerial_download_first), long = true)
                pickVideoWallpaper(forDark)
            } else {
                setWallpaper(forDark, AERIAL_AUTO_CHOICE)
                pickActiveWallpaper(forDark)
            }
        },
    )
    wallGrid(getString(R.string.wall_automatic), listOf(null to tiles), forDark, currentWallpaper(forDark), focusOn,
        columns = 2, tileHeight = 94) { pickWallpaper(forDark, getString(R.string.wall_automatic)) }
}

internal fun MainActivity.pickAutoPhotoSelection(autoChoice: String, forDark: Boolean, focusOn: String? = null, back: () -> Unit) {
    val all = allAutoChoices(autoChoice)
    if (all.isEmpty()) {
        toast(getString(if (autoChoice == PHOTOS_AUTO_CHOICE) R.string.auto_no_photos else R.string.auto_no_collection), long = true)
        return back()
    }
    val selKey = if (autoChoice == PHOTOS_AUTO_CHOICE) "wp_photos_selected" else "wp_collection_selected"
    val curKey = if (autoChoice == PHOTOS_AUTO_CHOICE) "wp_photos_current" else "wp_collection_current"
    val selected = autoSelection(autoChoice)
    val tiles = all.map { choice ->
        val on = selected.isEmpty() || choice in selected
        Tile(wallpaperName(choice), choice, checked = on) {
            val base = if (selected.isEmpty()) all.toMutableSet() else selected.toMutableSet()
            if (choice in base) {
                if (base.size <= 1) toast(getString(if (autoChoice == PHOTOS_AUTO_CHOICE) R.string.auto_no_photos else R.string.auto_no_collection))
                else base.remove(choice)
            } else {
                base.add(choice)
            }
            if (base.size == all.size) prefs.edit().remove(selKey).apply()
            else prefs.edit().putStringSet(selKey, base).apply()
            if (currentWallpaper() == autoChoice && prefs.getString(curKey, null)?.let { it !in base } == true) {
                nextAutoWallpaper(autoChoice)
            }
            pickAutoPhotoSelection(autoChoice, forDark, choice, back)
        }
    }
    wallGrid(getString(R.string.auto_choose_photos), listOf(null to tiles), forDark, "", focusOn,
        columns = 3, tileHeight = 62, crumb = getString(R.string.wall_automatic)) { back() }
}

internal fun MainActivity.pickAutoCycleEvery(autoChoice: String, back: () -> Unit) {
    val everyKey = if (autoChoice == PHOTOS_AUTO_CHOICE) "wp_photos_every" else "wp_collection_every"
    val current = autoCycleMinutes(autoChoice)
    val rows = PHOTO_CYCLE_MINUTES.map { (minutes, name) ->
        page(getString(name), if (minutes == current) CHOSEN else "") {
            prefs.edit().putInt(everyKey, minutes).apply()
            if (currentWallpaper() == autoChoice) {
                loadWallpaper()
                scheduleWallpaperTick()
            }
            back()
        }
    }
    showPage(getString(R.string.auto_cycle_time), rows, PHOTO_CYCLE_MINUTES.keys.indexOf(current).coerceAtLeast(0), back = back)
}

internal fun MainActivity.pickAerialAutoSelection(forDark: Boolean, focusOn: String? = null, back: () -> Unit) {
    val files = downloadedAerialFiles()
    if (files.isEmpty()) {
        toast(getString(R.string.aerial_download_first), long = true)
        return back()
    }
    val selected = aerialAutoSelection()
    val tiles = files.map { file ->
        val choice = "video:${file.name}"
        val name = wallpaperName(choice)
        val on = selected.isEmpty() || file.name in selected
        Tile(name, choice, checked = on) {
            val base = if (selected.isEmpty()) files.mapTo(mutableSetOf()) { it.name } else selected.toMutableSet()
            if (file.name in base) {
                if (base.size <= 1) toast(getString(R.string.aerial_download_first))
                else base.remove(file.name)
            } else {
                base.add(file.name)
            }
            if (base.size == files.size) prefs.edit().remove("wp_aerial_selected").apply()
            else prefs.edit().putStringSet("wp_aerial_selected", base).apply()
            if (currentWallpaper() == AERIAL_AUTO_CHOICE && prefs.getString("wp_aerial_current", null)?.let { it !in base } == true) {
                nextAerialVideo()
            }
            pickAerialAutoSelection(forDark, choice, back)
        }
    }
    wallGrid(getString(R.string.aerial_auto_choose_videos), listOf(null to tiles), forDark, "", focusOn,
        columns = 3, tileHeight = 62, crumb = getString(R.string.wall_automatic)) { back() }
}

internal fun MainActivity.pickAerialCycleEvery(back: () -> Unit) {
    val current = aerialCycleMinutes()
    val rows = AERIAL_CYCLE_MINUTES.map { (minutes, name) ->
        page(getString(name), if (minutes == current) CHOSEN else "") {
            prefs.edit().putInt("wp_aerial_every", minutes).apply()
            if (currentWallpaper() == AERIAL_AUTO_CHOICE) {
                loadWallpaper()
                scheduleWallpaperTick()
            }
            back()
        }
    }
    showPage(getString(R.string.aerial_auto_cycle_time), rows, AERIAL_CYCLE_MINUTES.keys.indexOf(current).coerceAtLeast(0), back = back)
}

internal fun MainActivity.pickMyPhotos(forDark: Boolean, focusOn: String? = null) {
    pickUploads(forDark, focusOn)
}

/** A tile in the wallpaper grid: a [choice]'s picture (for a tile that opens more, the one in use there) or an [icon]. */
internal class Tile(val name: String, val choice: String? = null, val icon: Int? = null, val help: Int? = null,
                         val cover: Int? = null, val checked: Boolean = false, val hideLabel: Boolean = false,
                         val captionIcon: Int? = null, val detail: String? = null,
                         val downloaded: Boolean = false,
                         val action: () -> Unit)

/** Focus [focusOn] by choice or label. If it is gone, focus the active wallpaper. */
internal fun MainActivity.wallGrid(title: String, groups: List<Pair<Int?, List<Tile>>>, forDark: Boolean, current: String, focusOn: String?,
                     extras: List<Pair<String, View>> = emptyList(), columns: Int = 3, tileHeight: Int = 62,
                     footer: List<View> = emptyList(), crumb: String = getString(R.string.plume_settings), back: () -> Unit) {
    var focus = extras.firstOrNull { it.first == focusOn }?.second
    var selected: View? = null
    val grid = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        extras.forEach { (_, view) -> addView(view) }
        for ((name, tiles) in groups) {
            name?.let {
                addView(groupTitle(getString(it)).apply { setPadding(dp(16), dp(10), dp(16), dp(2)) })
            }
            for (i in tiles.indices step columns) tiles.subList(i, minOf(i + columns, tiles.size)).let { line ->
                addView(LinearLayout(context).apply {
                    line.forEach { t ->
                        val chosen = t.checked || (t.choice != null && t.choice == current)
                        val help = t.help ?: if (t.icon == null && t.captionIcon == null) R.string.help_wp_tile else null
                        val v = wallpaperTile(t, forDark, chosen, help, tileHeight)
                        if (focusOn != null && focus == null && (t.choice == focusOn || t.name == focusOn)) focus = v
                        if (chosen && selected == null) selected = v
                        addView(v, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                    }
                    repeat(columns - line.size) { addView(View(context), LinearLayout.LayoutParams(0, 0, 1f)) }
                })
            }
        }
        footer.forEach { addView(it) }
    }
    showPage(title, emptyList(), top = grid, crumb = crumb) { back() }
    findViewById<TextView>(R.id.settingsHelp).setLines(2)
    (focus ?: selected ?: grid.getFocusables(View.FOCUS_DOWN).firstOrNull())?.requestFocus()
}

internal fun MainActivity.packDir() = File(filesDir, "wallpaper-pack")

/** Include local files even when GitHub is unavailable or no longer lists them. */
internal fun MainActivity.packFiles() = (packCatalog.map { it.file } +
    packDir().listFiles { f -> f.isFile && packFileName(f.name) }.orEmpty().map { it.name }).distinct().sorted()

internal fun MainActivity.packSize(photos: List<PackPhoto>) = String.format(java.util.Locale.ROOT, "%.1f MB", photos.sumOf { it.size } / 1_000_000.0)

/** Refresh only on entry. Existing downloads update by content; new photos wait for OK. */
internal fun MainActivity.pickBuiltIn(forDark: Boolean, focusOn: String? = null, refresh: Boolean = true) {
    var active = true
    val current = currentWallpaper(forDark)
    val missing = packCatalog.filter { !File(packDir(), it.file).isFile }
    val choices = packFiles().map { "pack:$it" } + plainWallpaper(forDark)
    val get = if (missing.isEmpty()) emptyList() else listOf(
        Tile(getString(R.string.get_wallpaper_pack, packSize(missing)), icon = R.drawable.ms_photo_library, help = R.string.help_wallpaper_pack) {
            downloadPack(missing) { if (it) refreshPackPage?.invoke() }
        })
    wallGrid(getString(R.string.built_in), listOf(null to choices.map { c ->
        Tile(wallpaperName(c), c, help = R.string.help_wallpaper_pack.takeIf { c.startsWith("pack:") }) {
            val photo = packCatalog.firstOrNull { "pack:${it.file}" == c }
            if (photo != null && !File(packDir(), photo.file).isFile) {
                downloadPack(listOf(photo)) { ok ->
                    if (ok && active) {
                        previewPhotoChoice(forDark, c, listOf(c)) { pickBuiltIn(forDark, c) }
                    }
                }
            } else {
                active = false // A pending download must not replace this newer selection.
                previewPhotoChoice(forDark, c, listOf(c)) { pickBuiltIn(forDark, c) }
            }
        }
    } + get), forDark, current, focusOn) { pickWallpaper(forDark, getString(R.string.built_in)) }
    refreshPackPage = { if (wallPreview == null && photoPreview == null) pickBuiltIn(forDark, focusOn, false) }
    pageExit = { active = false; refreshPackPage = null }
    if (refresh && !packBusy && (packCheckedAt == 0L || SystemClock.elapsedRealtime() - packCheckedAt > 24 * 3600_000L)) {
        packBusy = true
        io.execute {
            val changed = mutableSetOf<String>()
            var updateFailed = false
            val catalog = try {
                // shortcut: GitHub's directory API supports 1,000 entries; use the tree API for a larger pack.
                val entries = org.json.JSONArray(openStream("https://api.github.com/repos/$REPO/contents/wallpapers?ref=main").use { it.readBytes().decodeToString() })
                require(entries.length() < 1000)
                val photos = (0 until entries.length()).mapNotNull { i ->
                    val entry = entries.getJSONObject(i)
                    if (entry.optString("type") != "file" || !packFileName(entry.getString("name"))) null
                    else PackPhoto(entry.getString("name"), entry.getLong("size"), entry.getString("sha"))
                }
                require(photos.map { it.file }.distinct().size == photos.size)
                val updates = photos.filter { File(packDir(), it.file).isFile && !it.current(packDir()) }
                if (updates.isNotEmpty()) ui.post { if (!isDestroyed) toast(getString(R.string.downloading_wallpapers, packSize(updates))) }
                for (photo in updates) {
                    try {
                        if (photo.download(packDir()) { openStream(PACK_URL + photo.file + "?v=" + photo.sha) }) changed += "pack:${photo.file}"
                    } catch (e: Exception) {
                        updateFailed = true
                        android.util.Log.w("Plume", "wallpaper update: ${photo.file}", e)
                    }
                }
                photos
            } catch (e: Exception) {
                android.util.Log.w("Plume", "wallpaper catalogue", e)
                null
            }
            ui.post {
                packBusy = false
                if (isDestroyed) return@post
                if (catalog != null && !updateFailed) packCheckedAt = SystemClock.elapsedRealtime()
                val newCatalog = catalog != null && catalog != packCatalog
                if (catalog != null) packCatalog = catalog
                for (c in changed) { thumbCache.remove("$c|false"); thumbCache.remove("$c|true") }
                if (currentWallpaper() in changed) loadWallpaper()
                if (updateFailed || (catalog == null && packFiles().isEmpty())) toast(getString(R.string.wallpapers_failed), long = true)
                // Rebuild the grid only when it would look different; a rebuild blanks every picture for a moment.
                if (newCatalog || changed.isNotEmpty()) refreshPackPage?.invoke()
            }
        }
    }
}

internal fun MainActivity.downloadPack(photos: List<PackPhoto>, done: (Boolean) -> Unit) {
    if (packBusy) return toast(getString(R.string.downloading))
    packBusy = true
    toast(getString(R.string.downloading_wallpapers, packSize(photos)))
    io.execute {
        val changed = mutableSetOf<String>()
        val ok = try {
            for (photo in photos) {
                if (photo.download(packDir()) { openStream(PACK_URL + photo.file + "?v=" + photo.sha) }) changed += "pack:${photo.file}"
            }
            true
        } catch (e: Exception) {
            android.util.Log.w("Plume", "wallpaper download", e)
            false
        }
        ui.post {
            packBusy = false
            if (isDestroyed) return@post
            if (currentWallpaper() in changed) loadWallpaper()
            if (!ok) {
                toast(getString(R.string.wallpapers_failed), long = true)
                refreshPackPage?.invoke()
            }
            done(ok)
        }
    }
}

/** Your uploaded photos and videos, as choices; videos are the MP4s that are not catalogue scenes. */
internal fun MainActivity.ownUploads(forDark: Boolean, scenes: List<VideoScene>): List<Pair<String, File?>> {
    val photos = wallpaperChoices(forDark).filter { it.second.startsWith("file:") }.map { it.second to null as File? }
    val videos = wallpaperDir()?.listFiles { f -> f.extension.equals("mp4", true) }
        ?.filterNot { f -> scenes.any { it.file == f.name } }?.sortedBy { it.name }.orEmpty().map { "video:${it.name}" to it }
    return photos + videos
}

/** Your uploads: OK uses one; the last tiles remove a photo or a video. */
internal fun MainActivity.pickUploads(forDark: Boolean, focusOn: String? = null) {
    val current = currentWallpaper(forDark)
    val uploads = ownUploads(forDark, videoScenes(this))
    val photos = wallpaperChoices(forDark).filter { it.second.startsWith("file:") }
    val videos = uploads.mapNotNull { it.second }
    var photoRequest = 0
    val tiles = uploads.map { (choice, video) ->
        Tile(wallpaperName(choice), choice, help = R.string.wall_apply_photo_hint.takeIf { video == null }) {
            val request = ++photoRequest
            if (video != null) previewVideo(forDark, video) { pickUploads(forDark, choice) }
            else if (choice != currentWallpaper(forDark)) {
                val allowUhd = supportsUhdWallpaper()
                io.execute {
                    val decoded = decodeWallpaperBitmap(allowUhd) { decodeWallpaper(choice, it) }
                    ui.post {
                        if (isDestroyed || request != photoRequest) {
                            decoded?.recycle()
                            return@post
                        }
                        if (decoded == null) {
                            toast(getString(R.string.wall_photo_unavailable), long = true)
                            return@post
                        }
                        setWallpaper(forDark, choice, decodedUpload = decoded)
                        pickUploads(forDark, choice)
                    }
                }
            }
        }
    } + listOfNotNull(
            if (photos.isEmpty()) null else Tile(getString(R.string.remove_photo_row), icon = R.drawable.ms_delete) { removeWallpaper(photos, forDark) },
            if (videos.isEmpty()) null else Tile(getString(R.string.remove_video), icon = R.drawable.ms_delete) {
                removeVideo(forDark, videos) { pickUploads(forDark, getString(R.string.remove_video)) }
            },
        )
    wallGrid(getString(R.string.my_uploads), listOf(null to tiles), forDark, current, focusOn) {
        pickWallpaper(forDark, getString(R.string.wall_my_photos))
    }
    pageExit = { photoRequest++ }
}

/** One wallpaper in the grid: its picture (or an icon for an action), its name, and a check on the one in use. */
internal fun MainActivity.wallpaperTile(tile: Tile, forDark: Boolean, chosen: Boolean, help: Int?, height: Int): View {
    val pic: View = if (tile.cover != null) ImageView(this).apply {
        background = GradientDrawable().apply { cornerRadius = dp(8).toFloat(); setColor(look.ink(.08f)) }
        clipToOutline = true
        scaleType = ImageView.ScaleType.CENTER_CROP
        setImageResource(tile.cover)
    } else if (tile.choice != null) wallpaperThumb(tile.choice, forDark, big = height > 62) else FrameLayout(this).apply {
        background = GradientDrawable().apply { cornerRadius = dp(8).toFloat(); setColor(look.ink(.07f)); setStroke(1, look.ink(.14f)) }
        addView(icon(tile.icon!!, 26, look.valueInk()), FrameLayout.LayoutParams(dp(26), dp(26), Gravity.CENTER))
    }
    val frame = FrameLayout(this).apply {
        addView(pic, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        if (tile.hideLabel) alpha = .87f
        if (tile.downloaded) addView(icon(R.drawable.ms_download_done, 16, Color.WHITE).apply {
            setPadding(dp(4), dp(3), dp(4), dp(3))
            background = GradientDrawable().apply {
                cornerRadius = dp(5).toFloat()
                setColor(0xD9232228.toInt())
            }
        }, FrameLayout.LayoutParams(dp(24), dp(22), Gravity.TOP or Gravity.END).apply {
            setMargins(0, dp(6), dp(6), 0)
        })
        if (chosen) addView(icon(R.drawable.ms_check, 18, Color.WHITE).apply {
            setPadding(dp(4), dp(4), dp(4), dp(4))
            background = GradientDrawable().apply {
                cornerRadius = dp(5).toFloat()
                setColor(0xD9232228.toInt())
            }
        }, FrameLayout.LayoutParams(dp(24), dp(22), Gravity.BOTTOM or Gravity.END).apply {
            setMargins(0, 0, dp(6), dp(6))
        })
    }
    val name = label(tile.name, if (height > 70) 15f else 13f, look).apply {
        maxLines = if (tile.captionIcon != null || tile.detail != null) 1 else 2
        ellipsize = TextUtils.TruncateAt.END
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        setTextColor(look.restInk())
    }
    val smallIcon = tile.captionIcon?.let { icon(it, 16, look.iconInk(false)) }
    return LinearLayout(this).apply {
        id = View.generateViewId()
        orientation = LinearLayout.VERTICAL
        if (tile.hideLabel) clipToPadding = false
        setPadding(dp(6), dp(5), dp(6), dp(if (tile.hideLabel) 5 else 8))
        addView(frame, LinearLayout.LayoutParams(MATCH_PARENT, dp(height)))
        if (tile.hideLabel) {
            contentDescription = if (chosen) getString(R.string.wall_checked, tile.name) else tile.name
        } else {
            addView(LinearLayout(context).apply {
                gravity = Gravity.CENTER_VERTICAL
                smallIcon?.let {
                    addView(it, LinearLayout.LayoutParams(dp(16), dp(16)).apply { marginEnd = dp(6) })
                }
                addView(name, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
                tile.detail?.let {
                    addView(label(it, 12f, look).apply {
                        setTextColor(look.valueInk())
                        setPadding(dp(6), 0, 0, 0)
                    })
                }
            }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(7) })
        }
        setOnClickListener { tile.action() }
        panelFocus(this, 12, help?.let { getString(it) }, AREA_ALL) { focused ->
            name.setTextColor(if (focused) look.focusInk() else look.restInk())
            smallIcon?.setColorFilter(look.iconInk(focused))
            if (tile.hideLabel) {
                background = null
                frame.animate().cancel()
                val scale = if (focused) 1.06f else 1f
                frame.animate().scaleX(scale).scaleY(scale).alpha(if (focused) 1f else .87f)
                    .setDuration(if (homeApps.animationsOn()) 120 else 0).start()
                translationZ = if (focused) dp(5).toFloat() else 0f
            }
        }
        // The panel turns Left and Right into a row's step; in the grid they move between pictures.
        tag = { d: Int -> focusSearch(if (d < 0) View.FOCUS_LEFT else View.FOCUS_RIGHT)?.requestFocus(); Unit }
    }
}

/** A random live scene: played at once when it's on the TV, downloaded first when not. */
internal fun MainActivity.surpriseVideo(forDark: Boolean, back: () -> Unit) {
    val dir = wallpaperDir() ?: return
    val scene = availableVideoScenes(this).randomOrNull() ?: return
    val file = File(dir, scene.file)
    if (file.isFile && validVideo(file)) previewVideo(forDark, file, back)
    else downloadVideo(forDark, scene, file, back)
}

/** Settings is about to open another screen: come back to row [at] after it ([dream]: the screensaver, which ends with Home). */
internal fun MainActivity.returnTo(at: Int, dream: Boolean = false) = prefs.edit().putInt("return_settings", at).putBoolean("return_dream", dream).apply()

internal fun MainActivity.previewWallpaper(choice: String, back: (() -> Unit)? = null) {
    wallPreview = choice
    previewBack = back
    settingsScrim.animate().alpha(0f).setDuration(220).setInterpolator(DECELERATE).start()
    toast(getString(R.string.wp_preview_hint))
}

internal fun MainActivity.endWallPreview() {
    val choice = wallPreview ?: return
    wallPreview = null
    settingsScrim.animate().alpha(1f).setDuration(220).setInterpolator(DECELERATE).start()
    previewBack?.invoke() ?: pickWallpaper(dark, choice)
    previewBack = null
}

internal class PhotoPreview(
    val layer: ImageView, val controls: TextView, val choices: List<String>,
    val apply: (String) -> Unit, val back: () -> Unit,
    var index: Int = 0, var shown: Boolean = false, var generation: Int = 0,
)

internal fun MainActivity.previewPhotoChoice(forDark: Boolean, choice: String, photos: List<String>, selected: Set<Long> = emptySet(), back: () -> Unit) {
    if (photos.isEmpty() || photoPreview != null) return
    val root = findViewById<FrameLayout>(R.id.root)
    val layer = ImageView(this).apply {
        scaleType = ImageView.ScaleType.CENTER_CROP
        visibility = View.INVISIBLE
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }
    root.addView(layer, root.indexOfChild(findViewById<View>(R.id.content)), FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
    val controls = label("", 15f, look).apply {
        gravity = Gravity.CENTER
        setTextColor(Color.WHITE)
        background = GradientDrawable().apply { setColor(0xE6222026.toInt()); cornerRadius = dp(12).toFloat() }
        setPadding(dp(20), dp(10), dp(20), dp(10))
        visibility = View.INVISIBLE
    }
    root.addView(controls, FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
        bottomMargin = dp(24)
    })
    val preview = PhotoPreview(layer, controls, photos, {
        setWallpaper(forDark, choice)
    }, back)
    photoPreview = preview
    showPhotoPreview(preview)
}

internal fun MainActivity.showPhotoPreview(preview: PhotoPreview) {
    val photo = preview.choices[preview.index]
    val generation = ++preview.generation
    preview.shown = false
    if (preview.layer.visibility == View.VISIBLE) preview.controls.text = getString(R.string.wall_loading_photo)
    io.execute {
        val color = if (photo.startsWith("plain:")) if (dark) DARK_BG else 0xFFF3F5F7.toInt() else null
        val bitmap = if (color == null) runCatching { decodeWallpaper(photo) }.getOrNull() else null
        ui.post {
            if (isDestroyed || photoPreview !== preview || generation != preview.generation) return@post
            if (bitmap == null && color == null) {
                finishPhotoPreview(false)
                toast(getString(R.string.wall_photo_unavailable), long = true)
                return@post
            }
            preview.layer.setBackgroundColor(color ?: Color.BLACK)
            preview.layer.setImageBitmap(bitmap)
            preview.layer.visibility = View.VISIBLE
            preview.controls.text = if (preview.choices.size == 1) getString(R.string.wall_preview_apply)
                else getString(R.string.wall_preview_apply_multiple, preview.index + 1, preview.choices.size)
            preview.controls.visibility = View.VISIBLE
            preview.shown = true
            settingsScrim.animate().alpha(0f).setDuration(180).start()
        }
    }
}

internal fun MainActivity.finishPhotoPreview(apply: Boolean, returnToPicker: Boolean = true) {
    val preview = photoPreview ?: return
    photoPreview = null
    val root = findViewById<FrameLayout>(R.id.root)
    root.removeView(preview.layer)
    root.removeView(preview.controls)
    settingsScrim.animate().alpha(1f).setDuration(180).start()
    if (apply) preview.apply(preview.choices[preview.index])
    if (returnToPicker) preview.back()
}

internal fun MainActivity.cleanUnusedVideoWallpapers(dir: File) {
    val current = prefs.getString("wp_dark", null)
    // Scenes the Aerial Views screensaver or Automatic Aerial Views cycle plays stay permanently on disk.
    val screensaver = if (aerialScreensaverOn()) aerialScenes(this).map { it.file }.toSet() else emptySet()
    val autoSelected = if (current == AERIAL_AUTO_CHOICE) aerialAutoCandidates().map { it.name }.toSet() else emptySet()
    val catalogFiles = videoScenes(this).map { it.file }.toSet() - screensaver - autoSelected
    dir.listFiles { f -> f.extension.equals("mp4", true) }?.forEach { file ->
        val choice = "video:${file.name}"
        if (file.name in catalogFiles && choice != current) {
            file.delete()
        }
    }
}

internal fun MainActivity.pickVideoWallpaper(forDark: Boolean, focusOn: String? = null) {
    fun returnToControl(id: Int) = pickVideoWallpaper(forDark, getString(id))
    val dir = wallpaperDir() ?: return
    val current = currentWallpaper(forDark)
    val allScenes = availableVideoScenes(this)
    val catalogFiles = videoScenes(this)
    val currentScene = catalogFiles.firstOrNull { "video:${it.file}" == current }
    val files = dir.listFiles { f -> f.extension.equals("mp4", true) }?.sortedBy { it.name } ?: emptyList()
    val own = files.filterNot { file -> catalogFiles.any { it.file == file.name } }
    val keepOne = prefs.getBoolean("video_keep_one", false)

    val rows = listOf(
        page(getString(R.string.surprise_me)) { surpriseVideo(forDark) { returnToControl(R.string.surprise_me) } },
    ) + allScenes.groupBy { it.category }.entries.sortedByDescending { it.value.size }.map { (kind, list) ->
        page(kind, if (currentScene?.category == kind) CHOSEN else resources.getQuantityString(R.plurals.n_scenes, list.size, list.size)) {
            pickVideoScenesList(forDark, kind, list.sortedBy { it.name }) { pickVideoWallpaper(forDark, kind) }
        }
    } + own.map { file ->
        page(file.nameWithoutExtension, if (current == "video:${file.name}") CHOSEN else "") {
            previewVideo(forDark, file) { pickVideoWallpaper(forDark, file.nameWithoutExtension) }
        }
    } + listOf(
        page(getString(R.string.video_keep_one), toggle(keepOne)) {
            val next = !keepOne
            prefs.edit().putBoolean("video_keep_one", next).apply()
            if (next) cleanUnusedVideoWallpapers(dir)
            returnToControl(R.string.video_keep_one)
        }
    ) + if (files.isEmpty()) emptyList() else listOf(page(getString(R.string.remove_video)) {
        removeVideo(forDark, files) { returnToControl(R.string.remove_video) }
    })

    val styles = rows.map { r ->
        if (r.first == getString(R.string.video_keep_one)) RowStyle(sub = getString(R.string.video_keep_one_desc))
        else null
    }

    val initialIndex = when {
        currentScene?.source == "NASA Earth" -> 1
        currentScene?.source == "Apple Aerial" -> 2
        currentScene?.source == "Amazon Fire TV" -> 3
        current.startsWith("video:") -> rows.indexOfFirst { it.first == wallpaperName(current) }.coerceAtLeast(0)
        else -> 0
    }

    val focus = rows.indexOfFirst { it.first == focusOn }.takeIf { it >= 0 } ?: initialIndex
    showPage(getString(R.string.video_wallpapers), rows, focus, styles = styles,
        top = label(getString(R.string.video_sources_credit), 13f, look).apply { maxLines = 2; setPadding(dp(14), dp(4), dp(14), dp(12)) }) {
        pickWallpaper(forDark, getString(R.string.manage_videos))
    }
}

internal fun MainActivity.pickVideoScenesList(forDark: Boolean, title: String, scenes: List<VideoScene>, focusOn: String? = null, onBack: () -> Unit) {
    val dir = wallpaperDir() ?: return
    val current = currentWallpaper(forDark)
    val tiles = scenes.map { item ->
        val file = File(dir, item.file)
        val downloaded = file.isFile && validVideo(file)
        val back = { pickVideoScenesList(forDark, title, scenes, item.name, onBack) }
        if (downloaded) {
            Tile(item.name, "video:${file.name}", downloaded = true) { previewVideo(forDark, file, back) }
        } else {
            Tile(item.name, "vscene:${item.file}") { downloadVideo(forDark, item, file, back) }
        }
    }
    wallGrid(title, listOf(null to tiles), forDark, current, focusOn,
        columns = 3, tileHeight = 62, crumb = getString(R.string.aerial_views)) { onBack() }
}

internal fun MainActivity.downloadVideo(forDark: Boolean, item: VideoScene, file: File, onBack: () -> Unit) {
    val cancelled = AtomicBoolean(false)
    val status = label(getString(R.string.video_downloading, 0), 16f, look).apply {
        gravity = Gravity.CENTER_HORIZONTAL
        setPadding(0, dp(24), 0, dp(12))
    }
    val progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
        layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, dp(4)).apply {
            setMargins(dp(14), 0, dp(14), dp(24))
        }
        max = 100
        progress = 0
        isIndeterminate = false
        progressDrawable = homeCards.progressBarDrawable()
    }
    val topBox = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        addView(status)
        addView(progressBar)
    }
    showPage(item.name, listOf(page(getString(R.string.cancel)) { onBack() }), top = topBox) {
        onBack()
    }
    pageExit = { cancelled.set(true) }
    io.execute {
        val ok = downloadVideoScene(item, file, cancelled) { pct ->
            ui.post {
                if (!cancelled.get()) {
                    status.text = getString(R.string.video_downloading, pct)
                    progressBar.progress = pct
                }
            }
        }
        ui.post {
            if (cancelled.get() || isDestroyed) return@post
            if (ok) previewVideo(forDark, file, onBack)
            else { toast(getString(R.string.video_download_failed), long = true); onBack() }
        }
    }
}

internal fun MainActivity.previewVideo(forDark: Boolean, file: File, back: () -> Unit) {
    videoWallpaper.pause()
    findViewById<ImageView>(R.id.wallpaper).alpha = 1f
    val preview = VideoView(this).apply {
        layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, dp(182)).apply {
            setMargins(dp(14), dp(4), dp(14), dp(14))
        }
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(v: View, outline: Outline) {
                outline.setRoundRect(0, 0, v.width, v.height, dp(14).toFloat())
            }
        }
        clipToOutline = true
        setVideoPath(file.path)
        setOnPreparedListener { player -> player.isLooping = true; player.setVolume(0f, 0f); start() }
        setOnErrorListener { _, _, _ -> toast(getString(R.string.video_cannot_play), long = true); true }
    }
    showPage(wallpaperName("video:${file.name}"), listOf(
        page(getString(R.string.use_video)) {
            preview.stopPlayback()
            setWallpaper(forDark, "video:${file.name}")
            back()
        },
        page(getString(R.string.cancel), action = back),
    ), top = preview, back = back)
    pageExit = {
        preview.stopPlayback()
        if (resumed && isVideoWallpaperChoice(currentWallpaper())) videoWallpaper.resume()
    }
    preview.start()
}

internal fun MainActivity.removeVideo(forDark: Boolean, files: List<File>, focus: Int = 0, back: () -> Unit) {
    showPage(getString(R.string.remove_video), files.mapIndexed { index, file ->
        page(wallpaperName("video:${file.name}")) {
            showPage(getString(R.string.delete_photo, wallpaperName("video:${file.name}")), listOf(
                page(getString(R.string.cancel)) { removeVideo(forDark, files, index, back) },
                page(getString(R.string.delete)) {
                    val choice = "video:${file.name}"
                    prefs.edit().apply {
                        if (prefs.getString("wp_dark", null) == choice) remove("wp_dark")
                    }.apply()
                    videoWallpaper.clear()
                    file.delete()
                    loadWallpaper()
                    back()
                },
            )) { removeVideo(forDark, files, index, back) }
        }
    }, focus, back = back)
}

internal fun MainActivity.setWallpaper(@Suppress("UNUSED_PARAMETER") forDark: Boolean, choice: String,
                                       decodedUpload: Bitmap? = null) {
    prefs.edit().putString("wp_dark", choice).apply()
    scheduleWallpaperTick()
    if (prefs.getBoolean("video_keep_one", false)) {
        wallpaperDir()?.let { cleanUnusedVideoWallpapers(it) }
    }
    loadWallpaper(decodedUpload)
}

internal fun MainActivity.removeWallpaper(own: List<Pair<String, String>>, forDark: Boolean, focus: Int = 0) {
    val back = { pickUploads(forDark, getString(R.string.remove_photo_row)) }
    showPage(getString(R.string.remove_photo_title), own.mapIndexed { index, (name, choice) ->
        page(name) {
            showPage(getString(R.string.delete_photo, name), listOf(
                page(getString(R.string.cancel)) { removeWallpaper(own, forDark, index) },
                page(getString(R.string.delete)) {
                    File(wallpaperDir(), choice.removePrefix("file:")).delete()
                    // A theme showing it falls back to its default.
                    prefs.edit().apply {
                        if (prefs.getString("wp_dark", null) == choice) remove("wp_dark")
                    }.apply()
                    loadWallpaper()
                    back()
                },
            )) { removeWallpaper(own, forDark, index) }
        }
    }, focus, back = back)
}

/** The TV's own address on the home network (IPv4: easy to read and type). */
internal fun MainActivity.lanAddress(): String? {
    val cm = getSystemService(ConnectivityManager::class.java)
    return cm.getLinkProperties(cm.activeNetwork)?.linkAddresses?.map { it.address }
        ?.firstOrNull { it is java.net.Inet4Address && !it.isLoopbackAddress }?.hostAddress
}

/** Whole pixels per module and at least four clear modules around the code. */
internal fun MainActivity.qrBitmap(text: String, maxPx: Int, rounded: Boolean = false): Bitmap {
    val (m, fixed) = Qr.symbol(text)
    val margin = if (rounded) 6 else 4
    val n = m.size + margin * 2
    val px = maxOf(1, maxPx / n)
    val size = n * px
    val bmp = Bitmap.createBitmap(size, size, if (rounded) Bitmap.Config.ARGB_8888 else Bitmap.Config.RGB_565)
    val canvas = Canvas(bmp)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    if (rounded) {
        paint.color = 0xFFF4F8FF.toInt()
        val radius = px * 3f
        canvas.drawRoundRect(0f, 0f, size.toFloat(), size.toFloat(), radius, radius, paint)
        paint.color = 0xFF0D2540.toInt()
    } else {
        canvas.drawColor(Color.WHITE)
        paint.color = Color.BLACK
    }
    for (r in m.indices) for (c in m.indices) if (m[r][c]) {
        val x = ((c + margin) * px).toFloat()
        val y = ((r + margin) * px).toFloat()
        if (rounded && !fixed[r][c]) {
            val radius = px * .28f
            canvas.drawRoundRect(x, y, x + px, y + px, radius, radius, paint)
        } else {
            canvas.drawRect(x, y, x + px, y + px, paint)
        }
    }
    return bmp
}
