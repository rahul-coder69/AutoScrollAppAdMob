package com.autoscrollapp.apps

import com.autoscrollapp.common.ScrollConstants.ScrollStrategy

/**
 * Curated catalogue of apps AutoScroll is known to work with (Task 3).
 *
 * Each entry records the scroll strategy that app's feed responds to. The same
 * reasoning as the per-app scroll map applies: video feeds built on custom
 * pagers (YouTube) need a dispatched swipe gesture, while standard scrollable
 * containers (Instagram, Facebook, Reddit, ...) accept the cheaper
 * ACTION_SCROLL_FORWARD. Apps in this list render with a "verified" badge.
 */
object SupportedApps {

    /** A single known-supported app definition. */
    data class Entry(
        val packageName: String,
        val displayName: String,
        val strategy: ScrollStrategy,
    )

    val ENTRIES: List<Entry> = listOf(
        // Custom vertical-pager video feeds -> need a real swipe gesture.
        Entry("com.google.android.youtube", "YouTube", ScrollStrategy.GESTURE_SWIPE),
        Entry("com.zhiliaoapp.musically", "TikTok", ScrollStrategy.GESTURE_SWIPE),
        Entry("com.ss.android.ugc.trill", "TikTok (Asia)", ScrollStrategy.GESTURE_SWIPE),
        Entry("com.snapchat.android", "Snapchat", ScrollStrategy.GESTURE_SWIPE),

        // Standard scrollable feeds -> accessibility action works and is cheaper.
        Entry("com.instagram.android", "Instagram", ScrollStrategy.ACCESSIBILITY_ACTION),
        Entry("com.facebook.katana", "Facebook", ScrollStrategy.ACCESSIBILITY_ACTION),
        Entry("com.twitter.android", "X (Twitter)", ScrollStrategy.ACCESSIBILITY_ACTION),
        Entry("com.reddit.frontpage", "Reddit", ScrollStrategy.ACCESSIBILITY_ACTION),
        Entry("com.pinterest", "Pinterest", ScrollStrategy.ACCESSIBILITY_ACTION),
    )

    private val BY_PACKAGE: Map<String, Entry> = ENTRIES.associateBy { it.packageName }

    fun isSupported(packageName: String): Boolean = BY_PACKAGE.containsKey(packageName)

    fun entryFor(packageName: String): Entry? = BY_PACKAGE[packageName]

    /** Strategy for a known app, or null if the app is not in the catalogue. */
    fun strategyFor(packageName: String): ScrollStrategy? = BY_PACKAGE[packageName]?.strategy
}
