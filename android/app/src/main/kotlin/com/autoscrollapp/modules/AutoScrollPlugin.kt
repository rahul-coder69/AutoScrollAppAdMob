package com.autoscrollapp.modules

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.TextUtils
import com.autoscrollapp.accessibility.AutoScrollAccessibilityService
import com.autoscrollapp.apps.AppScanner
import com.autoscrollapp.common.ScrollConstants
import com.autoscrollapp.overlay.FloatingButtonService
import io.flutter.embedding.engine.plugins.FlutterPlugin
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel
import io.flutter.plugin.common.MethodChannel.MethodCallHandler
import io.flutter.plugin.common.MethodChannel.Result
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Flutter <-> Kotlin bridge. Registers the "com.autoscrollapp/autoscroll"
 * MethodChannel and handles every method the Dart [NativeBridge] can call.
 */
class AutoScrollPlugin : FlutterPlugin, MethodCallHandler {

    private lateinit var channel: MethodChannel
    private lateinit var context: Context

    /** Scope for background scans; cancelled when the engine detaches. */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onAttachedToEngine(binding: FlutterPlugin.FlutterPluginBinding) {
        context = binding.applicationContext
        channel = MethodChannel(binding.binaryMessenger, ScrollConstants.CHANNEL)
        channel.setMethodCallHandler(this)
        instance = this
    }

    override fun onDetachedFromEngine(binding: FlutterPlugin.FlutterPluginBinding) {
        channel.setMethodCallHandler(null)
        if (instance === this) instance = null
        scope.cancel()
    }

    override fun onMethodCall(call: MethodCall, result: Result) {
        when (call.method) {
            "isAccessibilityEnabled" -> result.success(isAccessibilityEnabled())
            "openAccessibilitySettings" -> {
                openAccessibilitySettings()
                result.success(null)
            }
            "isOverlayPermissionGranted" -> result.success(isOverlayGranted())
            "openOverlaySettings" -> {
                openOverlaySettings()
                result.success(null)
            }
            "startFloatingButton" -> {
                startFloatingButton()
                result.success(null)
            }
            "stopFloatingButton" -> {
                stopFloatingButton()
                result.success(null)
            }
            "startAutoTimestamp" -> {
                setAutoActive(true)
                setAutoPaused(false)
                result.success(null)
            }
            "stopAutoTimestamp" -> {
                setAutoActive(false)
                setAutoPaused(false)
                result.success(null)
            }
            "pauseAutoScroll" -> {
                setAutoPaused(true)
                result.success(null)
            }
            "resumeAutoScroll" -> {
                setAutoPaused(false)
                result.success(null)
            }
            "isAutoScrollRunning" -> {
                result.success(
                    AutoScrollAccessibilityService.autoActive &&
                        !AutoScrollAccessibilityService.autoPaused
                )
            }
            "saveSettings" -> {
                saveSettings(call)
                result.success(null)
            }
            "getCompatibleApps" -> {
                // Heavy work (PackageManager scan + icon raster) on a coroutine
                // so the platform thread is never blocked.
                val includeIcons = (call.argument<Boolean>("includeIcons")) ?: true
                scope.launch {
                    try {
                        val apps = AppScanner(context).scan(includeIcons)
                        result.success(apps.map { it.toMap() })
                    } catch (t: Throwable) {
                        result.error("SCAN_FAILED", t.message, null)
                    }
                }
            }
            "setSelectedApps" -> {
                @Suppress("UNCHECKED_CAST")
                val pkgs = (call.arguments as? List<String>) ?: emptyList()
                setSelectedApps(pkgs)
                result.success(null)
            }
            "getSelectedApps" -> {
                result.success(getSelectedApps().toList())
            }
            else -> result.notImplemented()
        }
    }

    companion object {
        /** Live plugin instance, used to push native events back to Flutter. */
        @Volatile
        private var instance: AutoScrollPlugin? = null

        /**
         * Called by the accessibility service when the foreground app changes
         * while auto-scroll is active (Task 3 auto-detection). Forwards the
         * event to Flutter so it can show the "App not verified" snackbar.
         */
        fun notifyForegroundApp(packageName: String, verified: Boolean) {
            val plugin = instance ?: return
            plugin.mainHandler.post {
                plugin.channel.invokeMethod(
                    "onForegroundAppChanged",
                    mapOf("packageName" to packageName, "verified" to verified)
                )
            }
        }
    }

    private fun setSelectedApps(packages: List<String>) {
        context.getSharedPreferences(ScrollConstants.NATIVE_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putStringSet(ScrollConstants.KEY_SELECTED_APPS, packages.toSet())
            .apply()
    }

    private fun getSelectedApps(): Set<String> {
        return context.getSharedPreferences(ScrollConstants.NATIVE_PREFS, Context.MODE_PRIVATE)
            .getStringSet(ScrollConstants.KEY_SELECTED_APPS, emptySet()) ?: emptySet()
    }

    // -------------------------------------------------------------------------
    // Accessibility
    // -------------------------------------------------------------------------

    private fun isAccessibilityEnabled(): Boolean {
        val expected = ComponentName(
            context, AutoScrollAccessibilityService::class.java
        ).flattenToString()

        val enabledServices = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false

        val splitter = TextUtils.SimpleStringSplitter(':')
        splitter.setString(enabledServices)
        for (component in splitter) {
            if (component.equals(expected, ignoreCase = true)) return true
        }
        return false
    }

    private fun openAccessibilitySettings() {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    // -------------------------------------------------------------------------
    // Overlay
    // -------------------------------------------------------------------------

    private fun isOverlayGranted(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Settings.canDrawOverlays(context)
        } else {
            true
        }
    }

    private fun openOverlaySettings() {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}")
        ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        context.startActivity(intent)
    }

    // -------------------------------------------------------------------------
    // Floating button service
    // -------------------------------------------------------------------------

    private fun startFloatingButton() {
        if (!isOverlayGranted()) {
            openOverlaySettings()
            return
        }
        val intent = Intent(context, FloatingButtonService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(intent)
        } else {
            context.startService(intent)
        }
    }

    private fun stopFloatingButton() {
        context.stopService(Intent(context, FloatingButtonService::class.java))
    }

    // -------------------------------------------------------------------------
    // Auto timestamp
    // -------------------------------------------------------------------------

    private fun setAutoActive(active: Boolean) {
        AutoScrollAccessibilityService.autoActive = active
        context.getSharedPreferences(
            ScrollConstants.NATIVE_PREFS, Context.MODE_PRIVATE
        ).edit().putBoolean(ScrollConstants.KEY_AUTO_ACTIVE, active).apply()
        AutoScrollAccessibilityService.instance?.syncMonitoringState()
    }

    private fun setAutoPaused(paused: Boolean) {
        AutoScrollAccessibilityService.autoPaused = paused
        context.getSharedPreferences(
            ScrollConstants.NATIVE_PREFS, Context.MODE_PRIVATE
        ).edit().putBoolean(ScrollConstants.KEY_AUTO_PAUSED, paused).apply()
        AutoScrollAccessibilityService.instance?.syncMonitoringState()
    }

    // -------------------------------------------------------------------------
    // Settings mirror
    // -------------------------------------------------------------------------

    @Suppress("UNCHECKED_CAST")
    private fun saveSettings(call: MethodCall) {
        val args = call.arguments as? Map<String, Any?> ?: return
        val editor = context.getSharedPreferences(
            ScrollConstants.PREFS_NAME, Context.MODE_PRIVATE
        ).edit()

        (args["scrollSpeed"] as? String)?.let {
            editor.putString(ScrollConstants.KEY_SCROLL_SPEED, it)
        }
        (args["triggerPoint"] as? Number)?.let {
            editor.putLong(ScrollConstants.KEY_TRIGGER_POINT, it.toLong())
        }
        (args["scrollDelay"] as? Number)?.let {
            editor.putLong(ScrollConstants.KEY_SCROLL_DELAY, it.toLong())
        }
        (args["youtubeWatchSeconds"] as? Number)?.let {
            editor.putLong(ScrollConstants.KEY_YT_WATCH_SECONDS, it.toLong())
        }
        (args["youtubeEnabled"] as? Boolean)?.let {
            editor.putBoolean(ScrollConstants.KEY_YOUTUBE, it)
        }
        (args["instagramEnabled"] as? Boolean)?.let {
            editor.putBoolean(ScrollConstants.KEY_INSTAGRAM, it)
        }
        (args["facebookEnabled"] as? Boolean)?.let {
            editor.putBoolean(ScrollConstants.KEY_FACEBOOK, it)
        }
        (args["floatingButtonEnabled"] as? Boolean)?.let {
            editor.putBoolean(ScrollConstants.KEY_FLOATING, it)
        }
        (args["autoTimestampEnabled"] as? Boolean)?.let {
            editor.putBoolean(ScrollConstants.KEY_AUTO_TIMESTAMP, it)
        }
        (args["isRunning"] as? Boolean)?.let {
            editor.putBoolean(ScrollConstants.KEY_IS_RUNNING, it)
        }
        editor.apply()
    }
}
