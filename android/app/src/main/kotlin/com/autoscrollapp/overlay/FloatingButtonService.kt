package com.autoscrollapp.overlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Toast
import com.autoscrollapp.accessibility.AutoScrollAccessibilityService
import com.autoscrollapp.common.ScrollConstants
import kotlin.math.abs

/**
 * Floating control bubble shown on top of every app via [WindowManager].
 *
 * Gestures (all fire instantly, no deferred timers):
 *  - single tap  -> skip now (swipe to the next reel)
 *  - long press  -> toggle auto-scroll Pause / Resume
 *  - drag        -> reposition, snaps to the nearest edge on release
 *
 * The bubble is always visible, never blocks touches outside its own bounds
 * (FLAG_NOT_FOCUSABLE + FLAG_NOT_TOUCH_MODAL), and keeps its visual state in
 * sync with the accessibility monitoring engine. Runs as a foreground service
 * so the system keeps it alive across app switches and screen lock.
 */
class FloatingButtonService : Service() {

    companion object {
        private const val TAG = "FloatingButtonSvc"
        private const val CHANNEL_ID = "autoscroll_floating"
        private const val NOTIFICATION_ID = 4711

        private const val LONG_PRESS_MS = 450L
        private const val DRAG_SLOP_DP = 8

        /** Keeps the bubble's paused/monitoring visuals fresh. */
        private const val STATE_SYNC_MS = 600L
    }

    private lateinit var windowManager: WindowManager
    private var bubble: FloatingButtonView? = null
    private lateinit var params: WindowManager.LayoutParams
    private lateinit var prefs: SharedPreferences

    private val handler = Handler(Looper.getMainLooper())

    // Touch tracking.
    private var initialX = 0
    private var initialY = 0
    private var touchStartX = 0f
    private var touchStartY = 0f
    private var moved = false
    private var dragSlopPx = 0

    private var longPressRunnable: Runnable? = null
    private var longPressFired = false

    private val stateSyncRunnable = object : Runnable {
        override fun run() {
            syncBubbleState()
            handler.postDelayed(this, STATE_SYNC_MS)
        }
    }

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        prefs = applicationContext.getSharedPreferences(
            ScrollConstants.PREFS_NAME, Context.MODE_PRIVATE
        )
        dragSlopPx = (DRAG_SLOP_DP * resources.displayMetrics.density).toInt()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForegroundCompat()
        if (bubble == null) addBubble()
        setFloatingActive(true)
        handler.removeCallbacks(stateSyncRunnable)
        handler.post(stateSyncRunnable)
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // Keep the bubble on screen after rotation: clamp it back into bounds.
        bubble?.let { view ->
            val metrics = resources.displayMetrics
            params.x = params.x.coerceIn(0, (metrics.widthPixels - view.sizePx).coerceAtLeast(0))
            params.y = params.y.coerceIn(0, (metrics.heightPixels - view.sizePx).coerceAtLeast(0))
            safeUpdate(view)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacksAndMessages(null)
        removeBubble()
        setFloatingActive(false)
        Log.d(TAG, "Floating button service destroyed.")
    }

    // -------------------------------------------------------------------------
    // Bubble lifecycle
    // -------------------------------------------------------------------------

    private fun addBubble() {
        val view = FloatingButtonView(this)
        bubble = view

        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            // NOT_FOCUSABLE: never steals key focus.
            // NOT_TOUCH_MODAL: touches outside the bubble pass through to the
            //   reel underneath, so the button never blocks interactions.
            // LAYOUT_NO_LIMITS: allows free-drag to the very screen edges.
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 0
            y = (resources.displayMetrics.heightPixels * 0.4f).toInt()
        }

        view.setOnTouchListener(::onTouch)

        try {
            windowManager.addView(view, params)
            // Task 1: smooth alpha fade-in when the control bubble appears.
            view.alpha = 0f
            view.animate().alpha(1f).setDuration(220L).start()
        } catch (t: Throwable) {
            Log.e(TAG, "Unable to add overlay view: ${t.message}")
            Toast.makeText(this, "Overlay permission required", Toast.LENGTH_LONG).show()
            stopSelf()
        }
    }

    private fun removeBubble() {
        bubble?.let { view ->
            view.setOnTouchListener(null)
            // Fade out, then detach, for a smooth disappearance.
            view.animate().alpha(0f).setDuration(160L).withEndAction {
                try {
                    windowManager.removeView(view)
                } catch (_: Throwable) {
                }
            }.start()
        }
        bubble = null
    }

    // -------------------------------------------------------------------------
    // Touch handling: drag, snap, instant tap, long-press
    // -------------------------------------------------------------------------

    private fun onTouch(view: View, event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                initialX = params.x
                initialY = params.y
                touchStartX = event.rawX
                touchStartY = event.rawY
                moved = false
                longPressFired = false
                scheduleLongPress()
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                val dx = (event.rawX - touchStartX).toInt()
                val dy = (event.rawY - touchStartY).toInt()
                if (!moved && (abs(dx) > dragSlopPx || abs(dy) > dragSlopPx)) {
                    moved = true
                    cancelLongPress()
                }
                if (moved) {
                    params.x = initialX + dx
                    params.y = initialY + dy
                    safeUpdate(view)
                }
                return true
            }

            MotionEvent.ACTION_UP -> {
                cancelLongPress()
                if (longPressFired) return true
                if (moved) {
                    snapToEdge(view)
                } else {
                    // Instant: perform the action the moment the finger lifts.
                    performSwipeUp()
                }
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                cancelLongPress()
                return true
            }
        }
        return false
    }

    private fun scheduleLongPress() {
        val runnable = Runnable {
            longPressFired = true
            togglePauseResume()
        }
        longPressRunnable = runnable
        handler.postDelayed(runnable, LONG_PRESS_MS)
    }

    private fun cancelLongPress() {
        longPressRunnable?.let { handler.removeCallbacks(it) }
        longPressRunnable = null
    }

    /** Snaps the bubble to whichever vertical edge is closest. */
    private fun snapToEdge(view: View) {
        val screenWidth = resources.displayMetrics.widthPixels
        val bubbleWidth = view.width
        val center = params.x + bubbleWidth / 2
        params.x = if (center < screenWidth / 2) 0 else screenWidth - bubbleWidth
        safeUpdate(view)
    }

    private fun safeUpdate(view: View) {
        try {
            windowManager.updateViewLayout(view, params)
        } catch (_: Throwable) {
        }
    }

    // -------------------------------------------------------------------------
    // Pause / Resume (long press) + state sync with the engine
    // -------------------------------------------------------------------------

    private fun togglePauseResume() {
        val service = AutoScrollAccessibilityService.instance
        if (service == null || !AutoScrollAccessibilityService.autoActive) {
            Toast.makeText(
                this,
                "Start Auto Timestamp first to pause / resume",
                Toast.LENGTH_SHORT
            ).show()
            return
        }
        val nowPaused = !AutoScrollAccessibilityService.autoPaused
        AutoScrollAccessibilityService.autoPaused = nowPaused
        applicationContext.getSharedPreferences(
            ScrollConstants.NATIVE_PREFS, Context.MODE_PRIVATE
        ).edit().putBoolean(ScrollConstants.KEY_AUTO_PAUSED, nowPaused).apply()
        service.syncMonitoringState()

        syncBubbleState()
        Toast.makeText(
            this,
            if (nowPaused) "Auto-scroll paused" else "Auto-scroll resumed",
            Toast.LENGTH_SHORT
        ).show()
    }

    /** Mirrors the engine's active/paused state onto the bubble visuals. */
    private fun syncBubbleState() {
        val active = AutoScrollAccessibilityService.autoActive
        val paused = AutoScrollAccessibilityService.autoPaused
        bubble?.let {
            it.monitoring = active && !paused
            it.paused = active && paused
        }
    }

    private fun setFloatingActive(active: Boolean) {
        applicationContext.getSharedPreferences(
            ScrollConstants.NATIVE_PREFS, Context.MODE_PRIVATE
        ).edit().putBoolean(ScrollConstants.KEY_FLOATING_ACTIVE, active).apply()
    }

    // -------------------------------------------------------------------------
    // Swipe (delegated to the accessibility service which dispatches gestures)
    // -------------------------------------------------------------------------

    private fun performSwipeUp() {
        val service = AutoScrollAccessibilityService.instance
        if (service != null) {
            // Use the engine's manual-skip so timer/completion state resets and
            // no stale auto-scroll fires right after a manual tap.
            service.manualSkip()
        } else {
            Toast.makeText(
                this,
                "Enable the Accessibility service to perform swipes",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    // -------------------------------------------------------------------------
    // Foreground notification
    // -------------------------------------------------------------------------

    private fun startForegroundCompat() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(com.autoscrollapp.R.string.floating_notification_channel),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Keeps the AutoScroll floating button running."
                setShowBadge(false)
            }
            manager.createNotificationChannel(channel)
        }

        val notification: Notification = buildNotification()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun buildNotification(): Notification {
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
        return builder
            .setContentTitle(getString(com.autoscrollapp.R.string.floating_notification_title))
            .setContentText(getString(com.autoscrollapp.R.string.floating_notification_text))
            .setSmallIcon(android.R.drawable.ic_menu_send)
            .setOngoing(true)
            .build()
    }
}
