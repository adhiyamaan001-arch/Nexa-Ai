package com.example.apps

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import com.example.core.ActivityLogRepository
import com.example.core.LogCategory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class InstalledAppInfo(
    val packageName: String,
    val label: String,
    val versionName: String,
    val isSystemApp: Boolean,
    val isSelf: Boolean,
)

sealed interface AppLaunchResult {
    data class Launched(val packageName: String, val label: String) : AppLaunchResult
    data class Failed(val packageName: String, val reason: String) : AppLaunchResult
}

class AppDiscoveryRepository(
    private val context: Context,
    private val logRepository: ActivityLogRepository,
) {
    private val packageManager: PackageManager = context.packageManager

    @Volatile
    private var cachedApps: List<InstalledAppInfo> = emptyList()

    private val iconCache = LinkedHashMap<String, Bitmap>(64, 0.75f, true)

    suspend fun discoverLaunchableApps(): List<InstalledAppInfo> = withContext(Dispatchers.IO) {
        val launcherIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolvedList = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.queryIntentActivities(
                    launcherIntent,
                    PackageManager.ResolveInfoFlags.of(0),
                )
            } else {
                @Suppress("DEPRECATION")
                packageManager.queryIntentActivities(launcherIntent, 0)
            }
        } catch (e: Exception) {
            logRepository.error(LogCategory.APPS, "App discovery failed", e.message)
            return@withContext emptyList()
        }

        val seenPackages = HashSet<String>()
        val discovered = ArrayList<InstalledAppInfo>(resolvedList.size)

        for (resolveInfo in resolvedList) {
            val activityInfo = resolveInfo.activityInfo ?: continue
            val pkg = activityInfo.packageName ?: continue
            if (!seenPackages.add(pkg)) continue

            val appInfo = activityInfo.applicationInfo
            val label = try {
                resolveInfo.loadLabel(packageManager).toString().ifBlank { pkg }
            } catch (_: Exception) {
                pkg
            }
            val versionName = try {
                val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    packageManager.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0))
                } else {
                    @Suppress("DEPRECATION")
                    packageManager.getPackageInfo(pkg, 0)
                }
                info.versionName ?: "—"
            } catch (_: Exception) {
                "—"
            }
            val isSystem = appInfo != null &&
                ((appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0 ||
                    (appInfo.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0)

            discovered.add(
                InstalledAppInfo(
                    packageName = pkg,
                    label = label,
                    versionName = versionName,
                    isSystemApp = isSystem,
                    isSelf = pkg == context.packageName,
                ),
            )
        }

        val sorted = discovered.sortedWith(
            compareBy<InstalledAppInfo> { it.isSelf }
                .thenBy { it.label.lowercase() },
        )
        cachedApps = sorted
        logRepository.info(
            LogCategory.APPS,
            "Discovered ${sorted.size} launchable apps",
            "user=${sorted.count { !it.isSystemApp }}, system=${sorted.count { it.isSystemApp }}",
        )
        sorted
    }

    suspend fun loadAppIcon(packageName: String): Bitmap? = withContext(Dispatchers.IO) {
        synchronized(iconCache) {
            iconCache[packageName]?.let { return@withContext it }
        }
        try {
            val drawable = packageManager.getApplicationIcon(packageName)
            val bitmap = drawableToBitmap(drawable, targetPx = 96)
            synchronized(iconCache) {
                if (iconCache.size >= 120) {
                    val eldest = iconCache.keys.firstOrNull()
                    if (eldest != null) iconCache.remove(eldest)
                }
                iconCache[packageName] = bitmap
            }
            bitmap
        } catch (_: Exception) {
            null
        }
    }

    fun getCachedApps(): List<InstalledAppInfo> = cachedApps

    fun safeLaunchApp(packageName: String): AppLaunchResult {
        if (!PACKAGE_NAME_REGEX.matches(packageName)) {
            val reason = "Invalid package name format"
            logRepository.warn(LogCategory.APPS, "Blocked unsafe launch: $packageName", reason)
            return AppLaunchResult.Failed(packageName, reason)
        }

        if (packageName == context.packageName) {
            val reason = "NEXA AI is already active"
            logRepository.info(LogCategory.APPS, "Skipped self-launch for $packageName")
            return AppLaunchResult.Failed(packageName, reason)
        }

        val allowedEntry = cachedApps.firstOrNull { it.packageName == packageName }
        if (allowedEntry == null) {
            val reason = "Package is not in the discovered launchable apps allowlist"
            logRepository.warn(LogCategory.APPS, "Blocked unlisted launch: $packageName", reason)
            return AppLaunchResult.Failed(packageName, reason)
        }

        return try {
            val launchIntent = packageManager.getLaunchIntentForPackage(packageName)
            if (launchIntent == null) {
                val reason = "No launchable MAIN activity resolved by Android"
                logRepository.warn(LogCategory.APPS, "Launch failed: ${allowedEntry.label}", reason)
                return AppLaunchResult.Failed(packageName, reason)
            }
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launchIntent)
            logRepository.info(
                LogCategory.APPS,
                "Launched ${allowedEntry.label}",
                "package=$packageName",
            )
            AppLaunchResult.Launched(packageName, allowedEntry.label)
        } catch (e: SecurityException) {
            val reason = "Permission denied launching package: ${e.message ?: "SecurityException"}"
            logRepository.error(LogCategory.APPS, "Launch blocked: $packageName", reason)
            AppLaunchResult.Failed(packageName, reason)
        } catch (e: Exception) {
            val reason = e.message ?: e::class.simpleName ?: "Unknown launch error"
            logRepository.error(LogCategory.APPS, "Launch error: $packageName", reason)
            AppLaunchResult.Failed(packageName, reason)
        }
    }

    private fun drawableToBitmap(drawable: Drawable, targetPx: Int): Bitmap {
        if (drawable is BitmapDrawable && drawable.bitmap != null) {
            return Bitmap.createScaledBitmap(drawable.bitmap, targetPx, targetPx, true)
        }
        val bitmap = Bitmap.createBitmap(targetPx, targetPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        return bitmap
    }

    companion object {
        val PACKAGE_NAME_REGEX =
            Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)+$")
    }
}
