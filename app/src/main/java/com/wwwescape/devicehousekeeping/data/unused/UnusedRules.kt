package com.wwwescape.devicehousekeeping.data.unused

/** What Android and the app itself reveal about one installed app. Times are epoch millis. */
data class AppFacts(
    val packageName: String,
    val label: String,
    val installedAt: Long,
    /** Last time it was on screen, or null when Android has no record of it. */
    val lastOpened: Long? = null,
    /** Time on screen in each of Android's roughly monthly periods, oldest first. Periods that
     * ended before the app was installed are left out. */
    val months: List<Long> = emptyList(),
    /** Last time it ran a foreground service (music, VPN, a watch companion…), if known. */
    val lastWorked: Long? = null,
    /** Currently acts as a keyboard, launcher, accessibility service, notification reader… */
    val hasSystemRole: Boolean = false,
    val purpose: AppPurpose? = null,
    val isGame: Boolean = false,
    /** Installed by an app store, so it can easily be installed again. */
    val fromStore: Boolean = true,
) {
    val screenMillis: Long get() = months.sum()
}

/** How an app goes unused. */
enum class Idleness {
    /** No record of it ever being opened. */
    NEVER_OPENED,

    /** Opened around the day it was installed and not since. */
    TRIED_ONCE,

    /** Used once, but not for months. */
    FORGOTTEN,

    /** Opened fairly recently, but hardly used at all. */
    BARELY_USED,
}

enum class Advice {
    /** Nothing speaks for keeping it. */
    REMOVE,

    /** Probably not needed, but there's something to consider first. */
    REVIEW,

    /** Unused, but for a reason — not counted as a suggestion. */
    KEEP,
}

/** Why an unused app is still worth having. */
enum class KeepReason { SYSTEM_ROLE, WORKING, COMES_BACK, SIGN_IN, MONEY, TRAVEL, OFFICIAL, DEVICE, TOOL }

/** What to consider before letting an app go. */
enum class Caution { NOT_FROM_STORE, HOLDS_DATA }

data class Idle(
    val kind: Idleness,
    /** How long it has gone unused, as far as Android's records can prove. */
    val idleMillis: Long,
    /** False when the app is older than Android's records, so "never" can't be claimed. */
    val recordsCoverInstall: Boolean,
)

data class Verdict(val advice: Advice, val keepReason: KeepReason? = null, val cautions: List<Caution> = emptyList())

/**
 * Decides which apps could go. Pure logic with no Android types, so every rule is unit tested.
 * The guiding principle: a missed suggestion costs some storage, a wrong one costs trust.
 */
object UnusedRules {

    private const val DAY = 24L * 60 * 60 * 1000
    private const val MB = 1_000_000L

    const val NEVER_OPENED_AFTER = 30 * DAY
    const val TRIED_ONCE_AFTER = 45 * DAY
    const val FORGOTTEN_AFTER = 90 * DAY
    const val BARELY_USED_AFTER = 30 * DAY

    /** Less than this, all in one month, is "hardly used". */
    private const val BARELY_USED_SCREEN_TIME = 10L * 60 * 1000
    private const val SETTLING_IN = 2 * DAY
    private const val STILL_WORKING = 14 * DAY
    private const val NOTABLE_DATA = 250 * MB

    /** Null while the app is in use, or too new to tell. [recordsFrom] is how far back Android's
     * usage records go. */
    fun idle(app: AppFacts, now: Long, recordsFrom: Long): Idle? {
        val recordsCoverInstall = recordsFrom <= app.installedAt + DAY
        // Usage from before a reinstall says nothing about this installation.
        val opened = app.lastOpened?.takeIf { it >= app.installedAt - DAY }
            ?: return (now - maxOf(app.installedAt, recordsFrom))
                .takeIf { it >= NEVER_OPENED_AFTER }
                ?.let { Idle(Idleness.NEVER_OPENED, it, recordsCoverInstall) }

        val since = now - opened
        val kind = when {
            since >= TRIED_ONCE_AFTER && recordsCoverInstall && opened - app.installedAt <= SETTLING_IN -> Idleness.TRIED_ONCE
            since >= FORGOTTEN_AFTER -> Idleness.FORGOTTEN
            since >= BARELY_USED_AFTER && app.screenMillis < BARELY_USED_SCREEN_TIME && app.months.count { it > 0 } <= 1 ->
                Idleness.BARELY_USED
            else -> return null
        }
        return Idle(kind, since, recordsCoverInstall)
    }

    /** What to do about an app that [idle] found unused. */
    fun judge(app: AppFacts, idle: Idle, dataBytes: Long, now: Long): Verdict {
        keepReason(app, now)?.let { return Verdict(Advice.KEEP, keepReason = it) }
        val cautions = buildList {
            if (!app.fromStore) add(Caution.NOT_FROM_STORE)
            // A game's data is nearly all downloaded levels, and an unopened app has nothing to lose.
            if (dataBytes >= NOTABLE_DATA && !app.isGame && idle.kind != Idleness.NEVER_OPENED) add(Caution.HOLDS_DATA)
        }
        val clear = cautions.isEmpty() && idle.kind != Idleness.BARELY_USED
        return Verdict(if (clear) Advice.REMOVE else Advice.REVIEW, cautions = cautions)
    }

    private fun keepReason(app: AppFacts, now: Long): KeepReason? = when {
        app.hasSystemRole -> KeepReason.SYSTEM_ROLE
        app.lastWorked != null && now - app.lastWorked <= STILL_WORKING -> KeepReason.WORKING
        app.purpose != null -> when (app.purpose) {
            AppPurpose.SIGN_IN -> KeepReason.SIGN_IN
            AppPurpose.MONEY -> KeepReason.MONEY
            AppPurpose.TRAVEL -> KeepReason.TRAVEL
            AppPurpose.OFFICIAL -> KeepReason.OFFICIAL
            AppPurpose.DEVICE -> KeepReason.DEVICE
            AppPurpose.TOOL -> KeepReason.TOOL
        }
        comesBack(app.months) -> KeepReason.COMES_BACK
        else -> null
    }

    /** True when the user has already returned to the app after a break at least as long as the
     * current one — so the current one isn't a goodbye. */
    internal fun comesBack(months: List<Long>): Boolean {
        val used = months.indices.filter { months[it] > 0 }
        if (used.size < 2) return false
        val current = months.lastIndex - used.last()
        val longestBefore = used.zipWithNext { a, b -> b - a - 1 }.max()
        return longestBefore > 0 && longestBefore >= current
    }

    /**
     * Order of the list: how long it's been unused, then how much space comes back, with a nudge
     * for apps that keep using data although nobody opens them.
     */
    fun priority(idle: Idle, sizeBytes: Long, backgroundBytes: Long): Double {
        val staleness = (idle.idleMillis.toDouble() / (365 * DAY)).coerceIn(0.0, 1.0)
        val size = sizeBytes.toDouble() / (sizeBytes + 300 * MB)
        val busy = if (backgroundBytes >= NOTABLE_BACKGROUND_DATA) 0.15 else 0.0
        return staleness * 0.5 + size * 0.5 + busy
    }

    /** Data use in 30 days worth pointing out for an app nobody opened. */
    const val NOTABLE_BACKGROUND_DATA = 20 * MB
}
