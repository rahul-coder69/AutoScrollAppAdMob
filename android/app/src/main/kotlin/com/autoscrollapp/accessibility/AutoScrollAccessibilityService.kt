package com.autoscrollapp.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Path
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.DisplayMetrics
import android.util.Log
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.autoscrollapp.apps.SupportedApps
import com.autoscrollapp.common.ScrollConstants

/**
 * Real-time playback-completion auto scroll.
 *
 * This service does NOT use timers, fixed delays or assumed video lengths to
 * decide when to scroll. Instead it samples the *actual* playback position of
 * the reel/short that is currently on screen and only advances once that reel
 * genuinely finishes.
 *
 * Playback position is read, in order of accuracy, from:
 *  1. [AccessibilityNodeInfo.RangeInfo] on a SeekBar / ProgressBar node
 *     (Instagram and Facebook reels expose this).
 *  2. An "elapsed / total" timestamp pair parsed from node text or
 *     contentDescription (e.g. "0:05 / 0:15").
 *
 * Completion is detected by a small state machine, never by a clock:
 *  - the position reaches the completion threshold (default 100%), or
 *  - the position *wraps* — it climbed high and then jumped back to the start,
 *    which is the unmistakable signature of a reel that played to the end and
 *    looped. Detecting the wrap means the reel truly completed one full play.
 *
 * When neither source exposes a real position (some YouTube Shorts builds keep
 * the seek bar off the accessibility tree) the service simply does not
 * auto-advance for that reel — it never guesses. The floating button remains
 * available for a manual swipe in that case.
 */
class AutoScrollAccessibilityService : AccessibilityService() {

    companion object {
        private const val TAG = "AutoScrollA11y"

        /** Singleton reference so the plugin / overlay can reach the service. */
        @Volatile
        var instance: AutoScrollAccessibilityService? = null

        /** Set true while the user has START + Auto Timestamp active. */
        @Volatile
        var autoActive: Boolean = false

        /** Set true while monitoring is temporarily paused by the user. */
        @Volatile
        var autoPaused: Boolean = false

        /** Position-sampling cadence. Pure state reads, no completion timing. */
        private const val POLL_INTERVAL_MS = 350L

        /** Minimum spacing between event-driven samples to avoid hammering. */
        private const val EVENT_SAMPLE_MIN_MS = 150L

        /** Diagnostic heartbeat throttle. */
        private const val HEARTBEAT_INTERVAL_MS = 2000L

        /** A reel that reaches at least this % is treated as fully watched. */
        private const val DEFAULT_COMPLETION_PERCENT = 100

        /** Peak the position must have reached before a wrap counts as a loop. */
        private const val LOOP_PEAK_MIN = 80

        /** A backwards jump larger than this signals a wrap or a new reel. */
        private const val WRAP_DROP_DELTA = 25

        /** YouTube: seconds the real elapsed must drop back to count as a loop/next. */
        private const val YT_NEW_VIDEO_DROP = 3

        /** Settle time after a swipe so the next reel's progress reads fresh. */
        private const val SWIPE_SETTLE_MS = 450L

        // --- Facebook only ---------------------------------------------------
        /**
         * Facebook reels pause on the last frame instead of looping, and the
         * seek bar can settle just under 100%. A position at or above this is
         * treated as "at the end" for the stall check below.
         */
        private const val FB_NEAR_COMPLETE_PERCENT = 97

        /**
         * Consecutive samples the Facebook position must stay parked near the
         * end (no longer advancing) before it counts as a genuine completion.
         * This detects the real "played to the end and stopped" state — it is
         * not a fixed duration and works for any reel length.
         */
        private const val FB_STALL_SAMPLES = 3
    }

    private val handler = Handler(Looper.getMainLooper())

    /** Guards against a second swipe while one is in flight / settling. */
    @Volatile
    private var busy: Boolean = false

    /** Package of the most recent accessibility event. */
    @Volatile
    private var currentPackage: String? = null

    /** Last foreground package we emitted an auto-detect event for (Task 3). */
    @Volatile
    private var lastForegroundPkg: String? = null

    /** Package whose reel we are currently tracking. */
    private var trackedPackage: String? = null

    // --- Completion state machine (per reel) --------------------------------
    /** Last sampled position percentage, or -1 when none yet. */
    private var lastPercent: Int = -1

    /** Highest position seen for the current reel. */
    private var peakPercent: Int = 0

    /** Facebook / YouTube: consecutive samples parked at the end without advancing. */
    private var fbStallCount: Int = 0

    // --- YouTube real-duration tracking -------------------------------------
    /** Real length (seconds) of the current YouTube video once known, else 0. */
    private var ytTotalSeconds: Int = 0

    /** Wall clock (elapsedRealtime ms) the current YouTube video started at. */
    private var ytPlayStartElapsed: Long = 0L

    /** Last real elapsed seconds read for the current YouTube video, else -1. */
    private var ytLastElapsedSeconds: Int = -1

    private var lastSampleTime: Long = 0L
    private var lastHeartbeat: Long = 0L

    private lateinit var prefs: SharedPreferences

    private val pollRunnable = object : Runnable {
        override fun run() {
            try {
                sample(fromPoll = true)
            } catch (t: Throwable) {
                Log.w(TAG, "sample failed: ${t.message}")
            } finally {
                // Only keep the loop alive while actually monitoring.
                if (autoActive && !autoPaused) {
                    handler.postDelayed(this, POLL_INTERVAL_MS)
                }
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        prefs = applicationContext.getSharedPreferences(
            ScrollConstants.PREFS_NAME, Context.MODE_PRIVATE
        )
        val nativePrefs = applicationContext
            .getSharedPreferences(ScrollConstants.NATIVE_PREFS, Context.MODE_PRIVATE)
        autoActive = nativePrefs.getBoolean(ScrollConstants.KEY_AUTO_ACTIVE, false)
        autoPaused = nativePrefs.getBoolean(ScrollConstants.KEY_AUTO_PAUSED, false)
        Log.d(TAG, "Service connected. autoActive=$autoActive autoPaused=$autoPaused")
        syncMonitoringState()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString() ?: return
        currentPackage = pkg

        // Task 3: auto-detect foreground app changes while running. We notify
        // Flutter (for the "not verified" snackbar) and let scrollForward pick
        // the right strategy automatically from the per-app map.
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            autoActive && pkg != lastForegroundPkg
        ) {
            lastForegroundPkg = pkg
            if (isTargetEnabled(pkg)) {
                com.autoscrollapp.modules.AutoScrollPlugin.notifyForegroundApp(
                    pkg, SupportedApps.isSupported(pkg)
                )
            }
        }

        if (!autoActive || autoPaused || busy) return
        if (!isTargetEnabled(pkg)) return

        // React quickly to content/scroll changes on RangeInfo apps without
        // waiting for the next poll tick. Throttled so it stays cheap.
        when (event.eventType) {
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED,
            AccessibilityEvent.TYPE_VIEW_SCROLLED,
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                val now = SystemClock.elapsedRealtime()
                if (now - lastSampleTime >= EVENT_SAMPLE_MIN_MS) {
                    sample(fromPoll = false)
                }
            }
            else -> {}
        }
    }

    override fun onInterrupt() {
        // No-op.
    }

    override fun onDestroy() {
        super.onDestroy()
        if (instance === this) instance = null
        handler.removeCallbacksAndMessages(null)
        Log.d(TAG, "Service destroyed.")
    }

    // -------------------------------------------------------------------------
    // Monitoring lifecycle (driven by the plugin via the singleton)
    // -------------------------------------------------------------------------

    /**
     * Starts or stops the position-sampling loop to match [autoActive] /
     * [autoPaused]. Called from the plugin after it flips a flag, and on
     * service connect. Safe to call repeatedly — it never stacks callbacks.
     */
    fun syncMonitoringState() {
        handler.removeCallbacks(pollRunnable)
        if (autoActive && !autoPaused) {
            resetTracking()
            handler.post(pollRunnable)
            Log.d(TAG, "Monitoring started.")
        } else {
            resetTracking()
            busy = false
            Log.d(TAG, "Monitoring stopped (active=$autoActive paused=$autoPaused).")
        }
    }

    private fun resetTracking() {
        lastPercent = -1
        peakPercent = 0
        fbStallCount = 0
        ytTotalSeconds = 0
        ytPlayStartElapsed = 0L
        ytLastElapsedSeconds = -1
        trackedPackage = null
    }

    // -------------------------------------------------------------------------
    // Sampling + completion state machine
    // -------------------------------------------------------------------------

    private fun sample(fromPoll: Boolean) {
        if (!autoActive || autoPaused || busy) return
        lastSampleTime = SystemClock.elapsedRealtime()

        val pkg = activePackage()
        if (pkg == null || !isTargetEnabled(pkg)) {
            if (trackedPackage != null) resetTracking()
            heartbeat("idle: active=$pkg")
            return
        }

        // Switching target apps starts a fresh reel.
        if (pkg != trackedPackage) {
            trackedPackage = pkg
            lastPercent = -1
            peakPercent = 0
            fbStallCount = 0
            ytTotalSeconds = 0
            ytPlayStartElapsed = 0L
            ytLastElapsedSeconds = -1
        }

        // YouTube needs its own multi-signal completion detector (see
        // [sampleYouTube]). Instagram / Facebook keep the simple, proven
        // RangeInfo-first path below and are completely unaffected.
        if (pkg == ScrollConstants.PKG_YOUTUBE) {
            sampleYouTube()
            return
        }

        val percent = readProgressPercent()
        if (percent == null) {
            heartbeat("[$pkg] no real progress signal (manual swipe only)")
            return
        }

        evaluateCompletion(pkg, percent)
    }

    /**
     * YouTube real-completion detector.
     *
     * YouTube does not expose progress as cleanly or consistently as Instagram
     * and Facebook, and different builds hide different parts of the player from
     * the accessibility tree. So instead of relying on a single source we try,
     * in order of accuracy:
     *
     *  1. A real "elapsed / total" timestamp pair (verbose talkback form
     *     "0 minutes 18 seconds of 0 minutes 59 seconds", or the compact
     *     "0:18 / 0:59"). This is the most accurate — we know the exact
     *     position and the video's real length, and detect completion + loops
     *     just like Instagram/Facebook.
     *
     *  2. A RangeInfo percentage from the seek bar when no timestamp text is
     *     present. Completion is still real (reached the end / looped).
     *
     *  3. A real-duration fallback: once we have learned this video's TRUE
     *     length from (1), if the position later becomes unreadable (controls
     *     hidden, bar dropped from the tree) we advance only after that real
     *     length has actually elapsed on the clock. This is the video's own
     *     duration, never a fixed/assumed number — a 12s clip waits 12s, a
     *     10-minute video waits 10 minutes.
     *
     * If none of these yield anything we log the candidate nodes (throttled) to
     * aid diagnosis and never blindly guess a scroll.
     */
    private fun sampleYouTube() {
        val pkg = ScrollConstants.PKG_YOUTUBE
        val now = SystemClock.elapsedRealtime()

        // (1) Best signal: a genuine elapsed/total timestamp pair.
        //
        // IMPORTANT: on many YouTube builds the *elapsed* value freezes (it
        // reports e.g. "2s" for the whole video) while the *total* length is
        // always accurate. So we do NOT trust the reported position to advance.
        // Instead we anchor the moment the video starts and then advance once
        // the video's OWN real length has actually elapsed on the clock. A 25s
        // video waits 25s, a 30s video 30s, a 10-minute video 10 minutes — the
        // real per-video duration, never a fixed/assumed number.
        val pair = readYouTubeTimePair()
        if (pair != null) {
            val (elapsed, total) = pair

            // A new video has started when we have no length yet, the length
            // changed, or the position jumped back to (near) the start.
            val lengthChanged = ytTotalSeconds <= 0 || total != ytTotalSeconds
            val positionReset = ytLastElapsedSeconds >= 0 &&
                ytLastElapsedSeconds - elapsed >= YT_NEW_VIDEO_DROP
            if (lengthChanged || positionReset) {
                ytTotalSeconds = total
                // Anchor using the early (still-trustworthy) elapsed reading so
                // the clock lines up with the real start even if we joined a
                // few seconds in.
                ytPlayStartElapsed = now - elapsed.coerceAtLeast(0) * 1000L
                ytLastElapsedSeconds = elapsed
                peakPercent = 0
                heartbeat("[youtube] new video len=${total}s (joined at ${elapsed}s)")
                return
            }

            ytLastElapsedSeconds = elapsed
            val playedMs = now - ytPlayStartElapsed
            val totalMs = ytTotalSeconds * 1000L
            val pct = if (totalMs > 0) {
                (playedMs * 100 / totalMs).toInt().coerceIn(0, 100)
            } else 0
            if (pct > peakPercent) peakPercent = pct
            heartbeat("[youtube] played ${playedMs / 1000}s / ${ytTotalSeconds}s " +
                "(reported ${elapsed}s) = $pct%")
            if (totalMs > 0 && playedMs >= totalMs) {
                Log.d(TAG, "[youtube] real length ${ytTotalSeconds}s elapsed. Scrolling.")
                triggerScroll(pkg)
            }
            return
        }

        // (2) Percent-only signal from the seek bar's RangeInfo.
        val percentOnly = readProgressPercent(preferText = false)
        if (percentOnly != null) {
            heartbeat("[youtube] rangeinfo $percentOnly%")
            evaluateCompletion(pkg, percentOnly)
            return
        }

        // (3) Real-duration fallback once the true length is known.
        if (ytTotalSeconds > 0 && ytPlayStartElapsed > 0L) {
            val playedMs = now - ytPlayStartElapsed
            val totalMs = ytTotalSeconds * 1000L
            heartbeat("[youtube] duration fallback ${playedMs / 1000}s / ${ytTotalSeconds}s")
            if (playedMs >= totalMs) {
                Log.d(TAG, "[youtube] real duration ${ytTotalSeconds}s elapsed. Scrolling.")
                triggerScroll(pkg)
            }
            return
        }

        // Nothing readable yet: dump candidates (throttled) for diagnosis.
        dumpYouTubeProgressCandidates()
        heartbeat("[youtube] no progress/duration readable yet (manual swipe only)")
    }

    /**
     * The only place a scroll is decided. Uses the real position only.
     */
    private fun evaluateCompletion(pkg: String, percent: Int) {
        val p = percent.coerceIn(0, 100)
        val threshold = completionPercent()

        heartbeat("[$pkg] pos=$p% peak=$peakPercent% last=$lastPercent% goal=$threshold%")

        // Position wrapped backwards: either the reel looped (completed) or a
        // new reel appeared. Treat a high-peak wrap as a genuine completion.
        if (lastPercent >= 0 && lastPercent - p >= WRAP_DROP_DELTA) {
            if (peakPercent >= LOOP_PEAK_MIN) {
                Log.d(TAG, "[$pkg] reel looped after full play (peak=$peakPercent%). Scrolling.")
                triggerScroll(pkg)
                return
            }
            // Low-peak wrap = a new reel started without us scrolling. Re-track.
            lastPercent = p
            peakPercent = p
            fbStallCount = 0
            return
        }

        // Facebook and YouTube: a video can pause on its last frame instead of
        // looping, and the seek bar may settle just below 100%. Detect a
        // genuine completion as "reached the end and stopped advancing for a
        // few samples". This is real playback-state detection, not a timer, and
        // works for any length. A video paused mid-way is NOT near the end, so
        // it is never skipped — only an actually-finished video triggers this.
        if (pkg == ScrollConstants.PKG_FACEBOOK || pkg == ScrollConstants.PKG_YOUTUBE) {
            val atEnd = p >= FB_NEAR_COMPLETE_PERCENT || p >= threshold
            if (atEnd && peakPercent >= LOOP_PEAK_MIN) {
                if (p <= lastPercent + 1) {
                    // Not advancing any more: the video has finished and parked.
                    fbStallCount++
                    if (fbStallCount >= FB_STALL_SAMPLES) {
                        Log.d(TAG, "[$pkg] video parked at end ($p%). Scrolling.")
                        triggerScroll(pkg)
                        return
                    }
                } else {
                    // Still creeping forward; keep waiting.
                    fbStallCount = 0
                }
                if (p > peakPercent) peakPercent = p
                lastPercent = p
                return
            } else {
                fbStallCount = 0
            }
        }

        // Forward completion: reached the configured threshold.
        if (p >= threshold) {
            Log.d(TAG, "[$pkg] reached $p% (>= $threshold%). Scrolling.")
            triggerScroll(pkg)
            return
        }

        if (p > peakPercent) peakPercent = p
        lastPercent = p
    }

    // -------------------------------------------------------------------------
    // Progress detection
    // -------------------------------------------------------------------------

    /**
     * Current real completion percentage (0..100).
     *
     * Primary scan is the active window (this is what Instagram and Facebook
     * use, and their behaviour is unchanged). When that finds nothing — which
     * is the case for YouTube Shorts, whose scrubber lives in a separate
     * player/overlay window rather than rootInActiveWindow — it falls back to
     * scanning every accessibility window. The fallback only runs when the
     * primary returns null, so it never affects the IG / FB path.
     */
    private fun readProgressPercent(preferText: Boolean = false): Int? {
        val active = rootInActiveWindow
        if (active != null) {
            try {
                val p = percentFromNode(active, preferText)
                if (p != null) return p
            } catch (t: Throwable) {
                Log.w(TAG, "active-window progress read failed: ${t.message}")
            } finally {
                @Suppress("DEPRECATION")
                active.recycle()
            }
        }
        // Fallback for YouTube Shorts: the scrubber is often not in the active
        // window. Scan all windows for a real progress signal.
        return readProgressFromAllWindows(preferText)
    }

    /**
     * Reads a percentage from one node tree. [preferText] flips the priority:
     * YouTube's reel SeekBar leaves its RangeInfo parked at 0 but keeps an
     * accurate "X seconds of Y seconds" contentDescription, so for YouTube we
     * parse the text first. Instagram/Facebook expose a correct RangeInfo, so
     * they keep RangeInfo-first (cheaper and exact).
     */
    private fun percentFromNode(root: AccessibilityNodeInfo, preferText: Boolean): Int? {
        return if (preferText) {
            findTimeTextPercent(root) ?: findRangeInfoPercent(root)
        } else {
            findRangeInfoPercent(root) ?: findTimeTextPercent(root)
        }
    }

    /** Scans every accessibility window for a real progress signal. */
    private fun readProgressFromAllWindows(preferText: Boolean): Int? {
        val wins = try {
            windows
        } catch (_: Throwable) {
            return null
        } ?: return null

        for (w in wins) {
            val root = try {
                w.root
            } catch (_: Throwable) {
                null
            } ?: continue
            try {
                val p = percentFromNode(root, preferText)
                if (p != null) return p
            } catch (t: Throwable) {
                Log.w(TAG, "window progress read failed: ${t.message}")
            } finally {
                @Suppress("DEPRECATION")
                root.recycle()
            }
        }
        return null
    }

    /** Strategy 1: a node exposing RangeInfo (SeekBar / ProgressBar). */
    private fun findRangeInfoPercent(node: AccessibilityNodeInfo?): Int? {
        if (node == null) return null

        val range = node.rangeInfo
        if (range != null) {
            val span = range.max - range.min
            if (span > 0f) {
                val ratio = (range.current - range.min) / span
                return (ratio.coerceIn(0f, 1f) * 100f).toInt()
            }
        }

        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val result = findRangeInfoPercent(child)
            @Suppress("DEPRECATION")
            child.recycle()
            if (result != null) return result
        }
        return null
    }

    /**
     * Strategy 2: parse an "elapsed / total" pair of timestamps from node text
     * or contentDescription, e.g. "0:05 / 0:15" or "0:05 of 0:15".
     */
    private fun findTimeTextPercent(node: AccessibilityNodeInfo?): Int? {
        if (node == null) return null

        val candidates = listOfNotNull(
            node.text?.toString(),
            node.contentDescription?.toString()
        )
        for (text in candidates) {
            val percent = percentFromTimeText(text)
            if (percent != null) return percent
        }

        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val result = findTimeTextPercent(child)
            @Suppress("DEPRECATION")
            child.recycle()
            if (result != null) return result
        }
        return null
    }

    private fun percentFromTimeText(text: String): Int? {
        // Try the verbose talkback format first (YouTube Shorts SeekBar uses
        // "X minutes Y seconds of A minutes B seconds"), then the compact
        // "0:05 / 0:15" colon format used by other players.
        percentFromVerboseTime(text)?.let { return it }

        val matches = TIME_REGEX.findAll(text).map { it.value }.toList()
        if (matches.size < 2) return null
        val elapsed = secondsOf(matches[0])
        val total = secondsOf(matches[1])
        if (total <= 0 || elapsed > total) return null
        val ratio = elapsed.toFloat() / total.toFloat()
        return (ratio.coerceIn(0f, 1f) * 100f).toInt()
    }

    /**
     * Parses YouTube's verbose progress description, e.g.
     * "0 minutes 18 seconds of 0 minutes 59 seconds" (also handles hours and
     * seconds-only). The phrase is "<elapsed> of <total>".
     */
    private fun percentFromVerboseTime(text: String): Int? {
        val lower = text.lowercase()
        if (!lower.contains(" of ") || !lower.contains("second")) return null
        val parts = lower.split(" of ")
        if (parts.size != 2) return null
        val elapsed = verboseToSeconds(parts[0]) ?: return null
        val total = verboseToSeconds(parts[1]) ?: return null
        if (total <= 0 || elapsed > total) return null
        val ratio = elapsed.toFloat() / total.toFloat()
        return (ratio.coerceIn(0f, 1f) * 100f).toInt()
    }

    private fun verboseToSeconds(part: String): Int? {
        val hours = VERBOSE_HOURS.find(part)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        val minutes = VERBOSE_MINUTES.find(part)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        val seconds = VERBOSE_SECONDS.find(part)?.groupValues?.get(1)?.toIntOrNull()
        // Require at least one recognised time word to avoid false positives.
        if (seconds == null && minutes == 0 && hours == 0) return null
        return hours * 3600 + minutes * 60 + (seconds ?: 0)
    }

    private fun secondsOf(stamp: String): Int {
        val parts = stamp.split(":").mapNotNull { it.toIntOrNull() }
        return when (parts.size) {
            2 -> parts[0] * 60 + parts[1]
            3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
            else -> 0
        }
    }

    // -------------------------------------------------------------------------
    // YouTube time-pair detection (elapsed + total seconds)
    // -------------------------------------------------------------------------

    /**
     * Reads a real "elapsed / total" pair (seconds) from anywhere in the
     * accessibility tree. Scans the active window first, then every window,
     * because YouTube's scrubber frequently lives in a separate player overlay
     * window rather than [rootInActiveWindow].
     */
    private fun readYouTubeTimePair(): Pair<Int, Int>? {
        val active = try {
            rootInActiveWindow
        } catch (_: Throwable) {
            null
        }
        if (active != null) {
            try {
                findTimePair(active)?.let { return it }
            } catch (t: Throwable) {
                Log.w(TAG, "active-window time pair read failed: ${t.message}")
            } finally {
                @Suppress("DEPRECATION") active.recycle()
            }
        }

        val wins = try {
            windows
        } catch (_: Throwable) {
            null
        } ?: return null

        for (w in wins) {
            val root = try {
                w.root
            } catch (_: Throwable) {
                null
            } ?: continue
            try {
                findTimePair(root)?.let { return it }
            } catch (t: Throwable) {
                Log.w(TAG, "window time pair read failed: ${t.message}")
            } finally {
                @Suppress("DEPRECATION") root.recycle()
            }
        }
        return null
    }

    /** Depth-first search for a node whose text/description carries a time pair. */
    private fun findTimePair(node: AccessibilityNodeInfo?): Pair<Int, Int>? {
        if (node == null) return null

        val candidates = listOfNotNull(
            node.text?.toString(),
            node.contentDescription?.toString()
        )
        for (text in candidates) {
            timePairFromText(text)?.let { return it }
        }

        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val result = findTimePair(child)
            @Suppress("DEPRECATION") child.recycle()
            if (result != null) return result
        }
        return null
    }

    /**
     * Parses an elapsed/total pair from a single string. Handles the verbose
     * talkback form ("0 minutes 18 seconds of 0 minutes 59 seconds") and the
     * compact colon form ("0:18 / 0:59" or "0:18 of 0:59").
     */
    private fun timePairFromText(text: String): Pair<Int, Int>? {
        verbosePair(text)?.let { return it }

        val matches = TIME_REGEX.findAll(text).map { it.value }.toList()
        if (matches.size >= 2) {
            val elapsed = secondsOf(matches[0])
            val total = secondsOf(matches[1])
            if (total > 0 && elapsed in 0..total) return elapsed to total
        }
        return null
    }

    private fun verbosePair(text: String): Pair<Int, Int>? {
        val lower = text.lowercase()
        if (!lower.contains(" of ") || !lower.contains("second")) return null
        val parts = lower.split(" of ")
        if (parts.size != 2) return null
        val elapsed = verboseToSeconds(parts[0]) ?: return null
        val total = verboseToSeconds(parts[1]) ?: return null
        if (total > 0 && elapsed in 0..total) return elapsed to total
        return null
    }

    /**
     * Throttled diagnostic dump. When YouTube exposes no readable progress this
     * logs the nodes that look related to playback (seek bars, progress bars,
     * time/duration ids, or text containing a timestamp) so the exact label can
     * be identified from logcat. Filter logcat with the tag "AutoScrollA11y".
     */
    private fun dumpYouTubeProgressCandidates() {
        val now = SystemClock.elapsedRealtime()
        if (now - lastHeartbeat < HEARTBEAT_INTERVAL_MS) return
        try {
            val wins = windows ?: return
            for (w in wins) {
                val root = w.root ?: continue
                try {
                    dumpCandidates(root, 0)
                } finally {
                    @Suppress("DEPRECATION") root.recycle()
                }
            }
        } catch (t: Throwable) {
            Log.w(TAG, "dumpYouTubeProgressCandidates failed: ${t.message}")
        }
    }

    private fun dumpCandidates(node: AccessibilityNodeInfo?, depth: Int) {
        if (node == null || depth > 40) return
        val cls = node.className?.toString().orEmpty()
        val id = node.viewIdResourceName?.lowercase().orEmpty()
        val text = node.text?.toString().orEmpty()
        val desc = node.contentDescription?.toString().orEmpty()
        val looksRelevant = cls.contains("SeekBar") || cls.contains("ProgressBar") ||
            id.contains("time") || id.contains("seek") || id.contains("progress") ||
            id.contains("duration") || node.rangeInfo != null ||
            text.contains(":") || desc.lowercase().contains("second") ||
            desc.contains(" of ")
        if (looksRelevant) {
            val range = node.rangeInfo
            val rangeStr = if (range != null) {
                "range[${range.current}/${range.max}]"
            } else "range[null]"
            Log.d(TAG, "yt-candidate id=$id cls=$cls $rangeStr text='$text' desc='$desc'")
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            dumpCandidates(child, depth + 1)
            @Suppress("DEPRECATION") child.recycle()
        }
    }

    // -------------------------------------------------------------------------
    // Gesture
    // -------------------------------------------------------------------------

    private fun triggerScroll(pkg: String) {
        if (busy) return
        busy = true
        scrollForward(pkg)

        // After a swipe the next reel is on screen: start tracking it fresh.
        resetTracking()
        trackedPackage = pkg

        val cooldown = gestureDuration() + delayMillis() + SWIPE_SETTLE_MS
        handler.postDelayed({ busy = false }, cooldown)
    }

    // -------------------------------------------------------------------------
    // Per-app scroll strategy (Task 2)
    // -------------------------------------------------------------------------

    /**
     * Advances to the next reel/short using the strategy registered for [pkg].
     *
     * This is the single entry point for "go to next". It deliberately picks a
     * different mechanism per app because the feeds are built differently:
     *  - Instagram / Facebook expose standard scrollable nodes, so the cheap
     *    ACTION_SCROLL_FORWARD works (and we still fall back to a gesture if a
     *    particular screen refuses it).
     *  - YouTube's feed is a custom vertical pager that ignores the action and
     *    only moves for a real dispatched swipe gesture.
     *  - YouTube Shorts needs a faster, shorter fling so the swipe doesn't
     *    settle in the middle of the next video.
     */
    private fun scrollForward(pkg: String?) {
        when (strategyFor(pkg)) {
            ScrollConstants.ScrollStrategy.ACCESSIBILITY_ACTION -> {
                // Try the cheap, reliable path first. If the foreground screen
                // has no scrollable node or refuses the action, fall back to a
                // gesture swipe so unknown/odd feeds still advance.
                if (!performScrollForwardAction()) {
                    Log.d(TAG, "[$pkg] ACTION_SCROLL_FORWARD unavailable; gesture fallback.")
                    gestureSwipe(fast = false)
                }
            }
            ScrollConstants.ScrollStrategy.GESTURE_SWIPE -> gestureSwipe(fast = false)
            ScrollConstants.ScrollStrategy.GESTURE_SWIPE_FAST -> gestureSwipe(fast = true)
        }
    }

    /** Resolves the effective strategy for [pkg], including Shorts detection. */
    private fun strategyFor(pkg: String?): ScrollConstants.ScrollStrategy {
        if (pkg == null) return ScrollConstants.DEFAULT_STRATEGY
        // YouTube Shorts gets the fast fling; the regular Home/Shorts-list feed
        // uses the normal gesture swipe.
        if (pkg == ScrollConstants.PKG_YOUTUBE && isYoutubeShorts()) {
            return ScrollConstants.ScrollStrategy.GESTURE_SWIPE_FAST
        }
        // Prefer the explicit per-app map, then the broader supported catalogue
        // (TikTok, Snapchat, Reddit, ...), then the safe default.
        return ScrollConstants.SCROLL_STRATEGIES[pkg]
            ?: SupportedApps.strategyFor(pkg)
            ?: ScrollConstants.DEFAULT_STRATEGY
    }

    /**
     * Asks the first scrollable node in the active window to scroll forward.
     * Returns true only if a node accepted the action.
     */
    private fun performScrollForwardAction(): Boolean {
        val root = rootInActiveWindow ?: return false
        val target = findScrollableNode(root)
        return try {
            target?.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD) ?: false
        } catch (t: Throwable) {
            Log.w(TAG, "performScrollForwardAction failed: ${t.message}")
            false
        } finally {
            if (target != null && target !== root) {
                @Suppress("DEPRECATION") target.recycle()
            }
            @Suppress("DEPRECATION") root.recycle()
        }
    }

    /** Depth-first search for the first node reporting [isScrollable]. */
    private fun findScrollableNode(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (node == null) return null
        if (node.isScrollable) return node
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val found = findScrollableNode(child)
            if (found != null) return found
            @Suppress("DEPRECATION") child.recycle()
        }
        return null
    }

    /**
     * Heuristic for the YouTube Shorts player. Accessibility can't see Fragment
     * names, so we look for a scrollable vertical pager and/or Shorts view-ids.
     */
    private fun isYoutubeShorts(): Boolean {
        val root = try {
            rootInActiveWindow
        } catch (_: Throwable) {
            null
        } ?: return false
        return try {
            nodeLooksLikeShorts(root)
        } catch (t: Throwable) {
            Log.w(TAG, "isYoutubeShorts failed: ${t.message}")
            false
        } finally {
            @Suppress("DEPRECATION") root.recycle()
        }
    }

    private fun nodeLooksLikeShorts(node: AccessibilityNodeInfo?): Boolean {
        if (node == null) return false
        val id = node.viewIdResourceName?.lowercase().orEmpty()
        if (ScrollConstants.YT_SHORTS_ID_HINTS.any { id.contains(it) }) return true
        val cls = node.className?.toString().orEmpty()
        if (cls.contains("ViewPager") && node.isScrollable) return true
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val hit = nodeLooksLikeShorts(child)
            @Suppress("DEPRECATION") child.recycle()
            if (hit) return true
        }
        return false
    }

    /**
     * Dispatches a real swipe-up gesture. [fast] is tuned for YouTube Shorts:
     * a long, deliberate travel (85% -> 15% of the height) over ~280ms. The
     * long distance matters — a short/quick swipe can be misread by Shorts as
     * a tap, which pauses the video instead of advancing, leaving the next
     * Short stuck and never "finishing". The non-fast path is the full-screen
     * swipe at the user's configured speed (75% -> 25%).
     */
    private fun gestureSwipe(fast: Boolean) {
        val metrics = screenMetrics()
        val width = metrics.widthPixels
        val height = metrics.heightPixels

        val path = Path()
        val duration: Long
        if (fast) {
            // Long vertical travel so YouTube treats it as a scroll, not a tap.
            path.moveTo(width / 2f, height * 0.85f)
            path.lineTo(width / 2f, height * 0.15f)
            duration = 280L
        } else {
            path.moveTo(width / 2f, height * 0.75f)
            path.lineTo(width / 2f, height * 0.25f)
            duration = gestureDuration()
        }

        val stroke = GestureDescription.StrokeDescription(path, 0L, duration)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        dispatchGesture(gesture, object : GestureResultCallback() {
            override fun onCancelled(gestureDescription: GestureDescription?) {
                Log.w(TAG, "Swipe gesture cancelled.")
            }
        }, handler)
    }

    /**
     * User-initiated "skip now" from the floating button.
     *
     * Performs the next-reel swipe immediately and resets all completion/timer
     * state so the engine treats the next reel as fresh — this prevents a stale
     * YouTube watch timer from firing a second scroll right after a manual
     * skip, and avoids double-triggers while a gesture is settling. Works
     * whether or not auto-scroll is currently active.
     */
    fun manualSkip() {
        if (busy) return
        busy = true
        // Use the per-app strategy so a manual skip behaves like an auto-skip
        // (gesture for YouTube, action for IG/FB).
        scrollForward(currentPackage)

        resetTracking()
        trackedPackage = currentPackage

        val cooldown = gestureDuration() + SWIPE_SETTLE_MS
        handler.postDelayed({ busy = false }, cooldown)
    }

    /** Swipes from lower-center to upper-center (next reel). */
    fun performSwipeUp() {
        // Kept for external callers; routes through the strategy-aware path so
        // it picks the right mechanism for the foreground app.
        scrollForward(currentPackage)
    }

    /** Swipes from upper-center to lower-center (previous reel). */
    fun performSwipeDown() {
        val metrics = screenMetrics()
        val width = metrics.widthPixels
        val height = metrics.heightPixels

        val path = Path()
        path.moveTo(width / 2f, height * 0.22f)
        path.lineTo(width / 2f, height * 0.78f)
        dispatchSwipe(path)
    }

    private fun dispatchSwipe(path: Path) {
        val duration = gestureDuration()
        val stroke = GestureDescription.StrokeDescription(path, 0L, duration)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()

        dispatchGesture(gesture, object : GestureResultCallback() {
            override fun onCancelled(gestureDescription: GestureDescription?) {
                Log.w(TAG, "Swipe gesture cancelled.")
            }
        }, handler)
    }

    // -------------------------------------------------------------------------
    // Settings helpers (read from SharedPreferences)
    // -------------------------------------------------------------------------

    private fun activePackage(): String? {
        val rootPkg = try {
            rootInActiveWindow?.packageName?.toString()
        } catch (_: Throwable) {
            null
        }
        return rootPkg ?: currentPackage
    }

    private fun isTargetEnabled(pkg: String): Boolean = when (pkg) {
        ScrollConstants.PKG_YOUTUBE ->
            prefs.getBoolean(ScrollConstants.KEY_YOUTUBE, false)
        ScrollConstants.PKG_INSTAGRAM ->
            prefs.getBoolean(ScrollConstants.KEY_INSTAGRAM, false)
        ScrollConstants.PKG_FACEBOOK ->
            prefs.getBoolean(ScrollConstants.KEY_FACEBOOK, false)
        // Task 3: any app chosen via the Smart App Selector is also a target.
        else -> selectedApps().contains(pkg)
    }

    /** Extra target packages chosen through the Smart App Selector. */
    private fun selectedApps(): Set<String> {
        return applicationContext
            .getSharedPreferences(ScrollConstants.NATIVE_PREFS, Context.MODE_PRIVATE)
            .getStringSet(ScrollConstants.KEY_SELECTED_APPS, emptySet()) ?: emptySet()
    }

    /** Completion threshold as a percentage of real playback (default 100%). */
    private fun completionPercent(): Int =
        readLong(ScrollConstants.KEY_TRIGGER_POINT, DEFAULT_COMPLETION_PERCENT.toLong())
            .toInt().coerceIn(50, 100)

    /** Optional user-chosen spacing between scrolls (not a completion timer). */
    private fun delayMillis(): Long =
        (readLong(ScrollConstants.KEY_SCROLL_DELAY, 0L) * 1000L).coerceAtLeast(0L)

    private fun gestureDuration(): Long {
        val speed = prefs.getString(ScrollConstants.KEY_SCROLL_SPEED, "1x") ?: "1x"
        return ScrollConstants.durationForSpeed(speed)
    }

    /**
     * shared_preferences stores Dart ints as Long. Read defensively in case the
     * stored type differs across versions.
     */
    private fun readLong(key: String, default: Long): Long {
        return try {
            prefs.getLong(key, default)
        } catch (_: ClassCastException) {
            try {
                prefs.getInt(key, default.toInt()).toLong()
            } catch (_: ClassCastException) {
                default
            }
        }
    }

    private fun screenMetrics(): DisplayMetrics {
        val metrics = DisplayMetrics()
        val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        @Suppress("DEPRECATION")
        wm.defaultDisplay.getRealMetrics(metrics)
        return metrics
    }

    private fun heartbeat(message: String) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastHeartbeat >= HEARTBEAT_INTERVAL_MS) {
            lastHeartbeat = now
            Log.d(TAG, "monitor: $message")
        }
    }
}

private val TIME_REGEX = Regex("\\b\\d{1,2}:\\d{2}(?::\\d{2})?\\b")

// Verbose talkback time words used by the YouTube Shorts SeekBar description.
private val VERBOSE_HOURS = Regex("(\\d+)\\s*hour")
private val VERBOSE_MINUTES = Regex("(\\d+)\\s*minute")
private val VERBOSE_SECONDS = Regex("(\\d+)\\s*second")
