package com.autoscrollapp.common

/**
 * Shared constants for the native AutoScroll implementation. Keys mirror the
 * Dart [PrefKeys] so Flutter and Kotlin read/write the same SharedPreferences.
 */
object ScrollConstants {

    const val CHANNEL = "com.autoscrollapp/autoscroll"

    // SharedPreferences -------------------------------------------------------
    // flutter_shared_preferences stores values under this default file.
    const val PREFS_NAME = "FlutterSharedPreferences"
    const val PREFIX = "flutter."

    const val KEY_YOUTUBE = "${PREFIX}youtubeEnabled"
    const val KEY_INSTAGRAM = "${PREFIX}instagramEnabled"
    const val KEY_FACEBOOK = "${PREFIX}facebookEnabled"
    const val KEY_FLOATING = "${PREFIX}floatingButtonEnabled"
    const val KEY_AUTO_TIMESTAMP = "${PREFIX}autoTimestampEnabled"
    const val KEY_SCROLL_SPEED = "${PREFIX}scrollSpeed"
    const val KEY_TRIGGER_POINT = "${PREFIX}triggerPoint"
    const val KEY_SCROLL_DELAY = "${PREFIX}scrollDelay"
    const val KEY_YT_WATCH_SECONDS = "${PREFIX}youtubeWatchSeconds"
    const val KEY_IS_RUNNING = "${PREFIX}isRunning"

    // A separate plain prefs file the native side controls for live commands.
    const val NATIVE_PREFS = "autoscroll_native"
    const val KEY_AUTO_ACTIVE = "autoActive"
    const val KEY_AUTO_PAUSED = "autoPaused"
    const val KEY_FLOATING_ACTIVE = "floatingActive"

    /** Extra target packages chosen via the Smart App Selector (Task 3). */
    const val KEY_SELECTED_APPS = "selectedApps"

    // Target packages ---------------------------------------------------------
    const val PKG_YOUTUBE = "com.google.android.youtube"
    const val PKG_INSTAGRAM = "com.instagram.android"
    const val PKG_FACEBOOK = "com.facebook.katana"

    val TARGET_PACKAGES = setOf(PKG_YOUTUBE, PKG_INSTAGRAM, PKG_FACEBOOK)

    // Scroll strategy ---------------------------------------------------------
    /**
     * How a given app should be advanced to the next reel/short.
     *
     *  - [ACCESSIBILITY_ACTION]: ask a scrollable node to scroll itself via
     *    [AccessibilityNodeInfo.ACTION_SCROLL_FORWARD]. Cheapest and most
     *    reliable for standard RecyclerView/ScrollView feeds (Instagram,
     *    Facebook). Falls back to a gesture swipe when the action is refused.
     *  - [GESTURE_SWIPE]: a real touch-down -> move-up -> up gesture dispatched
     *    via [GestureDescription]. Required for YouTube, whose custom feed
     *    ignores ACTION_SCROLL_FORWARD and only responds to genuine touch input.
     *  - [GESTURE_SWIPE_FAST]: a shorter, quicker fling for YouTube Shorts,
     *    where a long slow swipe can settle mid-video instead of advancing.
     */
    enum class ScrollStrategy {
        ACCESSIBILITY_ACTION,
        GESTURE_SWIPE,
        GESTURE_SWIPE_FAST,
    }

    /**
     * Per-app scroll strategy. WHY each differs:
     *  - YouTube uses a bespoke feed (Shorts + Home are custom vertical pagers)
     *    that does not honour ACTION_SCROLL_FORWARD, so it needs a dispatched
     *    swipe gesture that mimics a real finger.
     *  - Instagram Reels contains horizontally-scrollable elements (audio/effect
     *    trays, carousels) that ACTION_SCROLL_FORWARD can grab by mistake,
     *    causing a sideways scroll instead of advancing to the next reel. So
     *    Instagram uses a real vertical swipe-up gesture, which always moves
     *    bottom-to-top to the next reel.
     *  - Facebook exposes a standard vertical scrollable container that responds
     *    correctly (and more cheaply) to the accessibility action.
     */
    val SCROLL_STRATEGIES: Map<String, ScrollStrategy> = mapOf(
        PKG_YOUTUBE to ScrollStrategy.GESTURE_SWIPE,
        PKG_FACEBOOK to ScrollStrategy.ACCESSIBILITY_ACTION,
        PKG_INSTAGRAM to ScrollStrategy.GESTURE_SWIPE,
    )

    /** Unknown apps: try the cheap action first, fall back to a gesture swipe. */
    val DEFAULT_STRATEGY = ScrollStrategy.ACCESSIBILITY_ACTION

    /**
     * Hints that the current YouTube window is the Shorts player. Accessibility
     * cannot read Fragment names (e.g. ShortsRepeatFeedVideoFragment) directly,
     * so we match the full-screen vertical pager + Shorts view-ids instead.
     */
    val YT_SHORTS_ID_HINTS = listOf("shorts", "reel")

    // Gesture durations (ms) keyed by speed label.
    fun durationForSpeed(speed: String): Long = when (speed) {
        "0.5x" -> 600L
        "1x" -> 300L
        "2x" -> 150L
        "3x" -> 80L
        else -> 300L
    }
}
