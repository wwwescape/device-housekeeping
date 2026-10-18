package com.wwwescape.devicehousekeeping.ui.screens.unused

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.SettingsRemote
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.wwwescape.devicehousekeeping.R
import com.wwwescape.devicehousekeeping.data.unused.Caution
import com.wwwescape.devicehousekeeping.data.unused.Idleness
import com.wwwescape.devicehousekeeping.data.unused.KeepReason
import com.wwwescape.devicehousekeeping.data.unused.UnusedApp

private const val DAY = 24L * 60 * 60 * 1000

/** "45 days", "7 months", "2 years": as precise as is useful, and never rounded up. */
@Composable
internal fun longDuration(millis: Long): String {
    val days = (millis / DAY).toInt()
    return when {
        days < 60 -> pluralStringResource(R.plurals.duration_days, days, days)
        days < 730 -> (days / 30).let { pluralStringResource(R.plurals.duration_months, it, it) }
        else -> (days / 365).let { pluralStringResource(R.plurals.duration_years, it, it) }
    }
}

@Composable
internal fun screenTime(millis: Long): String {
    val minutes = (millis / 60_000).toInt()
    return when {
        millis <= 0 -> stringResource(R.string.screen_time_none)
        minutes < 1 -> stringResource(R.string.screen_time_under_minute)
        minutes < 60 -> stringResource(R.string.screen_time_minutes, minutes)
        else -> stringResource(R.string.screen_time_hours, minutes / 60, minutes % 60)
    }
}

/** The one fact that put the app on the list. */
@Composable
internal fun UnusedApp.headline(): String {
    val idleFor = longDuration(idle.idleMillis)
    return when (idle.kind) {
        Idleness.NEVER_OPENED ->
            stringResource(if (idle.recordsCoverInstall) R.string.unused_never else R.string.unused_not_in_records, idleFor)
        Idleness.TRIED_ONCE -> stringResource(R.string.unused_tried_once, idleFor)
        Idleness.FORGOTTEN -> stringResource(R.string.unused_forgotten, idleFor)
        Idleness.BARELY_USED -> stringResource(R.string.unused_barely, idleFor, screenTime(facts.screenMillis))
    }
}

internal val KeepReason.icon: ImageVector
    get() = when (this) {
        KeepReason.SYSTEM_ROLE -> Icons.Rounded.Verified
        KeepReason.WORKING -> Icons.Rounded.Memory
        KeepReason.COMES_BACK -> Icons.Rounded.Replay
        KeepReason.SIGN_IN -> Icons.Rounded.Key
        KeepReason.MONEY -> Icons.Rounded.AccountBalanceWallet
        KeepReason.TRAVEL -> Icons.Rounded.Flight
        KeepReason.OFFICIAL -> Icons.Rounded.HealthAndSafety
        KeepReason.DEVICE -> Icons.Rounded.SettingsRemote
        KeepReason.TOOL -> Icons.Rounded.Build
    }

/** A few words, for a pill in the list. */
@Composable
internal fun KeepReason.label(): String = stringResource(
    when (this) {
        KeepReason.SYSTEM_ROLE -> R.string.keep_role
        KeepReason.WORKING -> R.string.keep_working
        KeepReason.COMES_BACK -> R.string.keep_comes_back
        KeepReason.SIGN_IN -> R.string.keep_sign_in
        KeepReason.MONEY -> R.string.keep_money
        KeepReason.TRAVEL -> R.string.keep_travel
        KeepReason.OFFICIAL -> R.string.keep_official
        KeepReason.DEVICE -> R.string.keep_device
        KeepReason.TOOL -> R.string.keep_tool
    },
)

/** The full sentence, for the app's details. */
@Composable
internal fun KeepReason.explanation(): String = stringResource(
    when (this) {
        KeepReason.SYSTEM_ROLE -> R.string.keep_role_why
        KeepReason.WORKING -> R.string.keep_working_why
        KeepReason.COMES_BACK -> R.string.keep_comes_back_why
        KeepReason.SIGN_IN -> R.string.keep_sign_in_why
        KeepReason.MONEY -> R.string.keep_money_why
        KeepReason.TRAVEL -> R.string.keep_travel_why
        KeepReason.OFFICIAL -> R.string.keep_official_why
        KeepReason.DEVICE -> R.string.keep_device_why
        KeepReason.TOOL -> R.string.keep_tool_why
    },
)

@Composable
internal fun Caution.label(): String = stringResource(
    when (this) {
        Caution.NOT_FROM_STORE -> R.string.caution_not_from_store
        Caution.HOLDS_DATA -> R.string.caution_holds_data
    },
)
