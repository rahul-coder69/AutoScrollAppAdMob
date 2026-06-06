package com.autoscrollapp.apps

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

/**
 * Scans installed apps and decides which are compatible with AutoScroll
 * (Task 3). Runs on [Dispatchers.Default] / [Dispatchers.IO] because querying
 * the PackageManager and rasterising icons for every installed app is slow and
 * must never block the main thread.
 *
 * Compatibility rules:
 *  - "verified": the package is in [SupportedApps] (we know its scroll type).
 *  - "unknown but possibly compatible": the app is launchable (has a
 *    CATEGORY_LAUNCHER activity) AND requests INTERNET. The launcher check
 *    filters out background/system services; INTERNET is a cheap proxy for
 *    "shows remote/streamed content" (the kind worth auto-scrolling). These
 *    get a "?" badge instead of a checkmark.
 *  - everything else is excluded.
 */
class AppScanner(private val context: Context) {

    /** One scanned app, ready to ship to the Flutter UI. */
    data class AppEntry(
        val packageName: String,
        val label: String,
        val verified: Boolean,
        val strategy: String,
        val iconBase64: String?,
    ) {
        fun toMap(): Map<String, Any?> = mapOf(
            "packageName" to packageName,
            "label" to label,
            "verified" to verified,
            "strategy" to strategy,
            "icon" to iconBase64,
        )
    }

    /** Icon raster size in px. Small enough to keep the channel payload light. */
    private val iconSizePx = 96

    suspend fun scan(includeIcons: Boolean = true): List<AppEntry> = withContext(Dispatchers.Default) {
        val pm = context.packageManager
        val installed = pm.getInstalledApplications(PackageManager.GET_META_DATA)

        val result = ArrayList<AppEntry>(installed.size)
        for (info in installed) {
            val pkg = info.packageName
            if (pkg == context.packageName) continue // never list ourselves

            val verified = SupportedApps.isSupported(pkg)
            // Unknown apps must be launchable + internet-capable to qualify.
            val compatible = verified || (isLaunchable(pm, pkg) && hasInternet(pm, pkg))
            if (!compatible) continue

            val label = runCatching { pm.getApplicationLabel(info).toString() }
                .getOrDefault(pkg)
            val strategy = SupportedApps.strategyFor(pkg)?.name
                ?: com.autoscrollapp.common.ScrollConstants.DEFAULT_STRATEGY.name
            val icon = if (includeIcons) encodeIcon(pm, info) else null

            result.add(AppEntry(pkg, label, verified, strategy, icon))
        }

        // Verified first (alphabetical), then unknown (alphabetical). The Flutter
        // layer renders these as the two sticky sections.
        result.sortWith(
            compareByDescending<AppEntry> { it.verified }
                .thenBy { it.label.lowercase() }
        )
        result
    }

    private fun isLaunchable(pm: PackageManager, pkg: String): Boolean {
        if (pm.getLaunchIntentForPackage(pkg) != null) return true
        // Fallback explicit query for a LAUNCHER activity.
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        intent.setPackage(pkg)
        return pm.queryIntentActivities(intent, 0).isNotEmpty()
    }

    private fun hasInternet(pm: PackageManager, pkg: String): Boolean {
        return try {
            val pi = pm.getPackageInfo(pkg, PackageManager.GET_PERMISSIONS)
            pi.requestedPermissions?.contains(android.Manifest.permission.INTERNET) == true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
    }

    private suspend fun encodeIcon(pm: PackageManager, info: ApplicationInfo): String? =
        withContext(Dispatchers.IO) {
            try {
                val drawable = pm.getApplicationIcon(info)
                val bitmap = drawableToBitmap(drawable)
                val stream = ByteArrayOutputStream()
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
                Base64.encodeToString(stream.toByteArray(), Base64.NO_WRAP)
            } catch (_: Throwable) {
                null
            }
        }

    private fun drawableToBitmap(drawable: Drawable): Bitmap {
        if (drawable is BitmapDrawable && drawable.bitmap != null) {
            return Bitmap.createScaledBitmap(drawable.bitmap, iconSizePx, iconSizePx, true)
        }
        val bitmap = Bitmap.createBitmap(iconSizePx, iconSizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        return bitmap
    }
}
