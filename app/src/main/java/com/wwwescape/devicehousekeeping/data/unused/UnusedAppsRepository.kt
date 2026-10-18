package com.wwwescape.devicehousekeeping.data.unused

import android.app.usage.NetworkStats
import android.app.usage.NetworkStatsManager
import android.app.usage.StorageStatsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.os.Build
import android.os.Process
import android.os.storage.StorageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** An installed app that isn't being used, and everything needed to explain why it's listed. */
data class UnusedApp(
    val facts: AppFacts,
    val idle: Idle,
    val verdict: Verdict,
    /** The app, its data and its cache: what uninstalling gives back. */
    val sizeBytes: Long,
    val dataBytes: Long,
    /** Mobile and Wi-Fi data used in the last 30 days, all of it without being opened. */
    val backgroundBytes: Long,
    val priority: Double,
) {
    val packageName: String get() = facts.packageName
    val label: String get() = facts.label
}

data class UnusedReport(
    /** Best suggestion first. */
    val apps: List<UnusedApp>,
    /** User-installed apps with an icon to open, used or not. */
    val checkedCount: Int,
    /** How far back Android's usage records go. */
    val recordsFrom: Long,
    val createdAt: Long,
) {
    /** Too little recorded, as on a new device, for silence to mean anything. */
    val tooEarly: Boolean get() = createdAt - recordsFrom < UnusedRules.NEVER_OPENED_AFTER
}

/** Combines Android's usage, storage and network records into an [UnusedReport]. Read-only, and
 * needs Usage access. Nothing is stored: the report is worked out each time. */
object UnusedAppsRepository {

    private const val DAY = 24L * 60 * 60 * 1000

    /** Android itself keeps about two years of yearly and half a year of monthly records. */
    private const val MAX_HISTORY = 3 * 365 * DAY
    private const val BACKGROUND_WINDOW = 30 * DAY

    suspend fun load(context: Context): UnusedReport = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val pm = context.packageManager
        val usage = Usage.read(context, now)
        val roles = AppRoles.activePackages(context)
        val launchable = launchablePackages(pm)

        // Only apps the user added and can open. Pre-installed ones can't be uninstalled, and
        // plug-ins without an icon are never "opened", so their usage says nothing.
        val candidates = installedApplications(pm).filter {
            it.flags and ApplicationInfo.FLAG_SYSTEM == 0 && it.packageName in launchable && it.packageName != context.packageName
        }
        val idleApps = candidates.mapNotNull { info ->
            ensureActive()
            val facts = facts(pm, info, usage, info.packageName in roles) ?: return@mapNotNull null
            UnusedRules.idle(facts, now, usage.recordsFrom)?.let { Triple(info, facts, it) }
        }

        // The slower lookups only run for the few apps that turned out to be unused.
        val background = if (idleApps.isEmpty()) emptyMap() else dataUseByUid(context, now - BACKGROUND_WINDOW, now)
        val storage = context.getSystemService(StorageStatsManager::class.java)
        val apps = idleApps.mapNotNull { (info, facts, idle) ->
            ensureActive()
            val size = runCatching { storage.queryStatsForPackage(StorageManager.UUID_DEFAULT, info.packageName, Process.myUserHandle()) }.getOrNull()
            // StorageStats counts the cache as part of the data.
            val data = ((size?.dataBytes ?: 0) - (size?.cacheBytes ?: 0)).coerceAtLeast(0)
            val total = (size?.appBytes ?: 0) + (size?.dataBytes ?: 0)
            val verdict = UnusedRules.judge(facts, idle, data, now)
            // A handy app opened only last month isn't unused; listing it would just be noise.
            if (idle.kind == Idleness.BARELY_USED && verdict.advice == Advice.KEEP) return@mapNotNull null
            val backgroundBytes = if (idle.idleMillis >= BACKGROUND_WINDOW) background[info.uid] ?: 0 else 0
            UnusedApp(facts, idle, verdict, total, data, backgroundBytes, UnusedRules.priority(idle, total, backgroundBytes))
        }.sortedByDescending { it.priority }

        UnusedReport(apps = apps, checkedCount = candidates.size, recordsFrom = usage.recordsFrom, createdAt = now)
    }

    fun isInstalled(context: Context, packageName: String): Boolean =
        runCatching { context.packageManager.getApplicationInfo(packageName, 0) }.isSuccess

    private fun facts(pm: PackageManager, info: ApplicationInfo, usage: Usage, hasRole: Boolean): AppFacts? {
        val installedAt = runCatching { pm.getPackageInfo(info.packageName, 0).firstInstallTime }.getOrNull() ?: return null
        val label = runCatching { pm.getApplicationLabel(info).toString() }.getOrDefault(info.packageName)
        @Suppress("DEPRECATION")
        val isGame = info.category == ApplicationInfo.CATEGORY_GAME || info.flags and ApplicationInfo.FLAG_IS_GAME != 0
        return AppFacts(
            packageName = info.packageName,
            label = label,
            installedAt = installedAt,
            lastOpened = usage.lastOpened[info.packageName],
            months = usage.months.filter { it.end > installedAt }.map { it.screenMillis[info.packageName] ?: 0 },
            lastWorked = usage.lastWorked[info.packageName],
            hasSystemRole = hasRole,
            purpose = AppPurpose.of(label, info.packageName, isGame),
            isGame = isGame,
            fromStore = isFromStore(pm, info.packageName),
        )
    }

    /** Apps opened from a file are installed by the system's own installer, and those installed
     * from a computer have none; every app store installs under its own name. */
    private fun isFromStore(pm: PackageManager, packageName: String): Boolean {
        val installer = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                pm.getInstallSourceInfo(packageName).installingPackageName
            } else {
                @Suppress("DEPRECATION")
                pm.getInstallerPackageName(packageName)
            }
        }.getOrNull() ?: return false
        return "packageinstaller" !in installer && installer != "com.android.shell"
    }

    private fun launchablePackages(pm: PackageManager): Set<String> = buildSet {
        for (category in listOf(Intent.CATEGORY_LAUNCHER, Intent.CATEGORY_LEANBACK_LAUNCHER)) {
            val intent = Intent(Intent.ACTION_MAIN).addCategory(category)
            val found = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(intent, 0)
            }
            found.mapTo(this) { it.activityInfo.packageName }
        }
    }

    private fun installedApplications(pm: PackageManager): List<ApplicationInfo> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getInstalledApplications(PackageManager.ApplicationInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.getInstalledApplications(0)
        }

    private fun dataUseByUid(context: Context, start: Long, end: Long): Map<Int, Long> {
        val manager = context.getSystemService(NetworkStatsManager::class.java) ?: return emptyMap()
        val bytes = HashMap<Int, Long>()
        @Suppress("DEPRECATION")
        for (type in listOf(ConnectivityManager.TYPE_MOBILE, ConnectivityManager.TYPE_WIFI)) {
            runCatching {
                manager.querySummary(type, null, start, end)?.use { stats ->
                    val bucket = NetworkStats.Bucket()
                    while (stats.hasNextBucket()) {
                        stats.getNextBucket(bucket)
                        bytes[bucket.uid] = (bytes[bucket.uid] ?: 0) + bucket.rxBytes + bucket.txBytes
                    }
                }
            }
        }
        return bytes
    }

    private class Month(val end: Long, val screenMillis: Map<String, Long>)

    private class Usage(
        val recordsFrom: Long,
        val lastOpened: Map<String, Long>,
        val lastWorked: Map<String, Long>,
        val months: List<Month>,
    ) {
        companion object {
            fun read(context: Context, now: Long): Usage {
                val manager = context.getSystemService(UsageStatsManager::class.java)
                fun query(interval: Int) =
                    runCatching { manager.queryUsageStats(interval, now - MAX_HISTORY, now) }.getOrNull().orEmpty()

                val yearly = query(UsageStatsManager.INTERVAL_YEARLY)
                val monthly = query(UsageStatsManager.INTERVAL_MONTHLY)
                val all = yearly + monthly
                val lastOpened = HashMap<String, Long>()
                val lastWorked = HashMap<String, Long>()
                for (stats in all) {
                    // Without time on screen, the "last used" time is only the start of the period.
                    if (stats.totalTimeInForeground > 0) {
                        lastOpened.merge(stats.packageName, stats.lastTimeUsed) { a, b -> maxOf(a, b) }
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && stats.totalTimeForegroundServiceUsed > 0) {
                        lastWorked.merge(stats.packageName, stats.lastTimeForegroundServiceUsed) { a, b -> maxOf(a, b) }
                    }
                }
                val months = monthly.groupBy { it.firstTimeStamp }.toSortedMap().values.map { period ->
                    Month(
                        end = period.maxOf { it.lastTimeStamp },
                        screenMillis = period.groupingBy { it.packageName }.fold(0L) { sum, s -> sum + s.totalTimeInForeground },
                    )
                }
                return Usage(
                    recordsFrom = all.minOfOrNull { it.firstTimeStamp } ?: now,
                    lastOpened = lastOpened,
                    lastWorked = lastWorked,
                    months = months,
                )
            }
        }
    }
}
