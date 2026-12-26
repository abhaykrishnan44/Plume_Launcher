package dev.plume.home

import android.graphics.Rect
import android.view.View
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import dev.plume.MainActivity
import dev.plume.R
import dev.plume.settings.restoreSettingsFocus

/**
 * A focus target that survives a rebuild: the component's name and a key inside it (an app's tag, a card's
 * [cardKey], a top-bar icon's key, "title" or "cue"). Strings only, so a saved ref never holds a view.
 */
internal data class HomeRef(val group: String, val key: String)

/** The scroll a layout keeps: a horizontal scroller keeps only X, a vertical one only Y (§2.6 isolation). */
internal fun restoredScroll(x: Int, y: Int, horizontal: Boolean): Pair<Int, Int> =
    if (horizontal) x.coerceAtLeast(0) to 0 else 0 to y.coerceAtLeast(0)

/** The component and key [v] belongs to, or null when it is not a Home view (a settings row, a dialog…). */
internal fun MainActivity.focusRef(v: View?): HomeRef? {
    v ?: return null
    if (v === homeCards.title) return HomeRef("cards", "title")
    if (v.parent === homeApps.host) return focusKey(v)?.let { HomeRef("apps", it) }
    if (v.getTag(R.id.watchRow) is Prog) return focusKey(v)?.let { HomeRef("cards", it) }
    if (v.parent === layout.topBar) return TopRow.TOP_KEYS[v.id]?.let { HomeRef("topBar", it) }
    return null
}

/** The view [ref] names in this layout, building cards up to it; null when it left the rows. */
internal fun MainActivity.homeViewFor(ref: HomeRef?): View? = ref?.let {
    when (it.group) {
        "apps" -> homeApps.viewFor(it.key)
        "cards" -> if (it.key == "title")
            homeCards.title?.takeIf { view -> view.isFocusable && view.isShown } else homeCards.viewFor(it.key)
        "topBar" ->
            layout.topIcons.entries.firstOrNull { entry -> TopRow.TOP_KEYS[entry.key] == it.key }?.value
        else -> null
    }
}

/**
 * Applies the saved apps scroll, independently of focus: a recreate that saved no focus ref (focus was
 * in All apps, say) must not drop it. Waits until the tiles exist; AppRow calls it again from renderApps,
 * which is where a late (appsDirty) fill lands.
 */
internal fun MainActivity.restoreAppScroll() {
    if (!pendingAppScroll || (homeApps.host?.childCount ?: 0) == 0) return
    val scroll = layout.appScroll ?: return
    val horizontal = scroll is HorizontalScrollView
    // Before the first layout the scroller and its child are unmeasured, and both HorizontalScrollView
    // and ScrollView clamp scrollTo against that empty range, dropping the offset. Wait for a measured
    // viewport instead of clearing the pending flag.
    val child = (scroll as? ViewGroup)?.getChildAt(0)
    val measured = if (horizontal) scroll.width > 0 && (child?.width ?: 0) > 0
        else scroll.height > 0 && (child?.height ?: 0) > 0
    if (!measured) {
        scroll.addOnLayoutChangeListener(object : View.OnLayoutChangeListener {
            override fun onLayoutChange(
                v: View, left: Int, top: Int, right: Int, bottom: Int,
                oldLeft: Int, oldTop: Int, oldRight: Int, oldBottom: Int,
            ) {
                v.removeOnLayoutChangeListener(this)
                restoreAppScroll()
            }
        })
        return
    }
    pendingAppScroll = false
    val (appX, appY) = restoredScroll(pendingAppScrollX, pendingAppScrollY, horizontal)
    scroll.scrollTo(appX, appY)
    // A saved offset from another density, or one landing before the focused tile was reattached, can leave
    // the restored app outside the new viewport. Keep the saved offset when valid and only nudge it to reveal
    // the app that recreation is restoring focus to.
    val target = pendingHomeRef?.takeIf { it.group == "apps" }?.let { homeViewFor(it) }
    revealAppView(scroll, target)
}

/** Scrolls [target] inside the padded viewport of [scroll], the same way focus scrolling would. */
private fun revealAppView(scroll: View, target: View?) {
    val content = (scroll as? ViewGroup)?.getChildAt(0) as? ViewGroup ?: return
    target ?: return
    var node: View? = target
    while (node != null && node !== content) node = node.parent as? View
    if (node !== content) return
    val rect = Rect()
    target.getDrawingRect(rect)
    content.offsetDescendantRectToMyCoords(target, rect)
    scroll.requestChildRectangleOnScreen(content, rect, true)
}

/**
 * Applies the saved cards scroll, independently of focus: the cards load asynchronously, so this waits
 * until they have been populated and posts the scroll past their layout instead of clamping it to zero
 * against an empty row. WatchRow calls it again from showWatchNext.
 */
internal fun MainActivity.restoreCardScroll() {
    if (!pendingCardScroll || homeCards.watchKey == null) return
    pendingCardScroll = false
    val (cardX, cardY) = restoredScroll(pendingCardScrollX, pendingCardScrollY, layout.watchScroll is HorizontalScrollView)
    layout.watchScroll?.post { layout.watchScroll?.scrollTo(cardX, cardY) }
}

/**
 * Applies the pending [pendingHomeRef] and the apps scroll, then clears it. A cards ref waits until the
 * cards have loaded (WatchRow calls this again from showWatchNext); every other ref resolves at once.
 * While an overlay owns focus, the resolved view becomes the panel's way back instead of stealing focus.
 */
internal fun MainActivity.restoreHomeRef() {
    restoreAppScroll()
    restoreCardScroll()
    if (settingsScrim.visibility == View.VISIBLE) restoreSettingsFocus()
    val ref = pendingHomeRef ?: return
    if (ref.group == "cards" && homeCards.watchKey == null) return
    pendingHomeRef = null
    val view = homeViewFor(ref)
    if (settingsScrim.visibility == View.VISIBLE || allApps.visibility == View.VISIBLE) {
        if (view != null) panelFrom = view
        return
    }
    val target = homeFallback(view, homeApps, homeCards, homeTop)
    val focused = target?.requestFocus() ?: false
    if (!focused) pendingHomeRef = ref // views not attached/shown yet: retry at the next hook
    else if (ref.group == "apps") layout.appScroll?.let { revealAppView(it, target) }
}
