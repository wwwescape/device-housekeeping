package com.wwwescape.devicehousekeeping.ui.screens.unused

import android.content.Context
import android.os.Build
import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkRemove
import androidx.compose.material.icons.rounded.DataUsage
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.wwwescape.devicehousekeeping.R
import com.wwwescape.devicehousekeeping.data.storage.StorageAccess
import com.wwwescape.devicehousekeeping.data.unused.Caution
import com.wwwescape.devicehousekeeping.data.unused.UnusedApp
import com.wwwescape.devicehousekeeping.data.unused.UnusedRules
import com.wwwescape.devicehousekeeping.ui.components.AppIcon
import com.wwwescape.devicehousekeeping.ui.components.RowDivider
import com.wwwescape.devicehousekeeping.ui.components.isTv
import com.wwwescape.devicehousekeeping.ui.components.tvFocusRing
import com.wwwescape.devicehousekeeping.ui.components.tvFocusable
import com.wwwescape.devicehousekeeping.ui.theme.PillShape
import com.wwwescape.devicehousekeeping.util.formatBytes
import java.util.Date

/** Why an app is listed and what can be done about it: a bottom sheet on touch devices, and on TV
 * a dialog with the facts on the left and the actions ready under the remote on the right. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun UnusedAppDetails(
    app: UnusedApp,
    kept: Boolean,
    onUninstall: () -> Unit,
    onKeptChange: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    if (isTv()) {
        Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.padding(24.dp).width(820.dp),
            ) {
                Row(modifier = Modifier.padding(28.dp), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                    Column(
                        modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) { Explanation(app) }
                    Column(modifier = Modifier.width(272.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Actions(app, kept, onUninstall, onKeptChange)
                    }
                }
            }
        }
    } else {
        ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Explanation(app)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { Actions(app, kept, onUninstall, onKeptChange) }
            }
        }
    }
}

@Composable
private fun Explanation(app: UnusedApp) {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    Row(
        modifier = Modifier.fillMaxWidth().tvFocusable(MaterialTheme.shapes.medium),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(app.packageName, size = 56.dp)
        Column(modifier = Modifier.weight(1f).padding(start = 16.dp)) {
            Text(app.label, style = MaterialTheme.typography.titleLarge)
            Text(
                stringResource(R.string.unused_gives_back, formatBytes(app.sizeBytes, locale)),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Reason(Icons.Rounded.Schedule, app.headline())
        if (app.backgroundBytes >= UnusedRules.NOTABLE_BACKGROUND_DATA) {
            Reason(Icons.Rounded.DataUsage, stringResource(R.string.unused_background_data, formatBytes(app.backgroundBytes, locale)))
        }
        app.verdict.keepReason?.let { Reason(it.icon, it.explanation()) }
        app.verdict.cautions.forEach { caution ->
            Reason(
                icon = Icons.Rounded.WarningAmber,
                text = when (caution) {
                    Caution.NOT_FROM_STORE -> stringResource(R.string.caution_not_from_store_why)
                    Caution.HOLDS_DATA -> stringResource(R.string.caution_holds_data_why, formatBytes(app.dataBytes, locale))
                },
                color = MaterialTheme.colorScheme.tertiary,
            )
        }
    }

    if (app.facts.months.size >= 2) UsageStrip(app.facts.months)

    Column(
        modifier = Modifier.tvFocusable(MaterialTheme.shapes.small),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        RowDivider()
        app.facts.lastOpened?.takeIf { it >= app.facts.installedAt }?.let {
            Fact(stringResource(R.string.fact_last_opened), mediumDate(context, it))
        }
        Fact(stringResource(R.string.fact_installed), mediumDate(context, app.facts.installedAt))
        if (app.facts.months.isNotEmpty()) {
            Fact(stringResource(R.string.fact_screen_time), screenTime(app.facts.screenMillis))
        }
        Fact(stringResource(R.string.fact_own_data), formatBytes(app.dataBytes, locale))
    }
}

@Composable
private fun Reason(icon: ImageVector, text: String, color: Color = MaterialTheme.colorScheme.onSurface) {
    Row {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(20.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = color, modifier = Modifier.padding(start = 12.dp))
    }
}

@Composable
private fun Fact(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun Actions(app: UnusedApp, kept: Boolean, onUninstall: () -> Unit, onKeptChange: (Boolean) -> Unit) {
    val context = LocalContext.current
    val firstAction = remember { FocusRequester() }
    // A remote needs a starting point. Uninstall is safe to land on: Android still asks.
    if (isTv()) {
        LaunchedEffect(Unit) {
            withFrameNanos { }
            runCatching { firstAction.requestFocus() }
        }
    }
    val archivable = remember(app.packageName) { isArchivable(context, app.packageName) }
    val fullWidth = Modifier.fillMaxWidth().tvFocusRing(PillShape)

    Button(
        onClick = onUninstall,
        shape = PillShape,
        modifier = Modifier.focusRequester(firstAction).then(fullWidth),
    ) {
        ActionLabel(Icons.Rounded.Delete, stringResource(R.string.action_uninstall))
    }
    FilledTonalButton(onClick = { onKeptChange(!kept) }, shape = PillShape, modifier = Modifier.fillMaxWidth().tvFocusRing(PillShape)) {
        ActionLabel(
            if (kept) Icons.Rounded.BookmarkRemove else Icons.Rounded.Bookmark,
            stringResource(if (kept) R.string.action_stop_keeping else R.string.action_keep_app),
        )
    }
    OutlinedButton(
        onClick = { StorageAccess.openApp(context, app.packageName) },
        shape = PillShape,
        modifier = Modifier.fillMaxWidth().tvFocusRing(PillShape),
    ) {
        ActionLabel(Icons.AutoMirrored.Rounded.OpenInNew, stringResource(R.string.action_open_app))
    }
    OutlinedButton(
        onClick = { StorageAccess.launchFirst(context, listOf(StorageAccess.appDetailsIntent(app.packageName))) },
        shape = PillShape,
        modifier = Modifier.fillMaxWidth().tvFocusRing(PillShape),
    ) {
        ActionLabel(
            if (archivable) Icons.Rounded.Inventory2 else Icons.Rounded.Info,
            stringResource(if (archivable) R.string.action_archive else R.string.action_app_info),
        )
    }
    Text(
        stringResource(if (archivable) R.string.unused_archive_hint else R.string.unused_uninstall_hint),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun ActionLabel(icon: ImageVector, text: String) {
    Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
    Text(text, modifier = Modifier.padding(start = 8.dp))
}

private fun mediumDate(context: Context, millis: Long): String = DateFormat.getMediumDateFormat(context).format(Date(millis))

/** Android 15 can archive apps from a store: the app goes, its icon and data stay. */
private fun isArchivable(context: Context, packageName: String): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM &&
        runCatching { context.packageManager.isAppArchivable(packageName) }.getOrDefault(false)
