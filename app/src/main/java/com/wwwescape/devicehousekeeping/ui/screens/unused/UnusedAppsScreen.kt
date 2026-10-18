package com.wwwescape.devicehousekeeping.ui.screens.unused

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.HourglassEmpty
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wwwescape.devicehousekeeping.R
import com.wwwescape.devicehousekeeping.data.storage.StorageAccess
import com.wwwescape.devicehousekeeping.data.unused.Advice
import com.wwwescape.devicehousekeeping.data.unused.UnusedApp
import com.wwwescape.devicehousekeeping.data.unused.UnusedReport
import com.wwwescape.devicehousekeeping.data.unused.UnusedRules
import com.wwwescape.devicehousekeeping.ui.HousekeepingViewModel
import com.wwwescape.devicehousekeeping.ui.UninstallOutcome
import com.wwwescape.devicehousekeeping.ui.UninstallRun
import com.wwwescape.devicehousekeeping.ui.UnusedAppsState
import com.wwwescape.devicehousekeeping.ui.components.AnimatedBytes
import com.wwwescape.devicehousekeeping.ui.components.AppIcon
import com.wwwescape.devicehousekeeping.ui.components.EmptyStateNotice
import com.wwwescape.devicehousekeeping.ui.components.MetaPill
import com.wwwescape.devicehousekeeping.ui.components.PermissionCard
import com.wwwescape.devicehousekeeping.ui.components.SectionLabel
import com.wwwescape.devicehousekeeping.ui.components.tvFocusRing
import com.wwwescape.devicehousekeeping.ui.components.tvFocusable
import com.wwwescape.devicehousekeeping.ui.theme.PillShape
import com.wwwescape.devicehousekeeping.util.formatBytes
import kotlinx.coroutines.delay

/** From this width on, the summary and the Uninstall button sit beside the list instead of above
 * and below it. On a TV that puts them one press to the right of any app. */
private val WideLayout = 840.dp

private enum class UnusedSort { SUGGESTED, SIZE, IDLE }

/** The report split the way the screen shows it, with the user's own choices applied. */
private class Sections(report: UnusedReport, keptPackages: Set<String>, sort: UnusedSort) {
    private val sorted = when (sort) {
        UnusedSort.SUGGESTED -> report.apps
        UnusedSort.SIZE -> report.apps.sortedByDescending { it.sizeBytes }
        UnusedSort.IDLE -> report.apps.sortedByDescending { it.idle.idleMillis }
    }
    private val undecided = sorted.filter { it.packageName !in keptPackages }
    val remove = undecided.filter { it.verdict.advice == Advice.REMOVE }
    val review = undecided.filter { it.verdict.advice == Advice.REVIEW }
    val handy = undecided.filter { it.verdict.advice == Advice.KEEP }
    val kept = sorted.filter { it.packageName in keptPackages }
    val suggested = remove + review
}

/** Apps worth suggesting, leaving out the handy ones and those the user chose to keep. */
internal fun UnusedReport.suggested(keptPackages: Set<String>): List<UnusedApp> =
    apps.filter { it.verdict.advice != Advice.KEEP && it.packageName !in keptPackages }

@Composable
fun UnusedAppsScreen(viewModel: HousekeepingViewModel, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val state by viewModel.unusedApps.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val selection by viewModel.unusedSelection.collectAsStateWithLifecycle()
    val run by viewModel.uninstallRun.collectAsStateWithLifecycle()
    val outcome by viewModel.uninstallOutcome.collectAsStateWithLifecycle()
    var sort by rememberSaveable { mutableStateOf(UnusedSort.SUGGESTED) }
    var showHandy by rememberSaveable { mutableStateOf(false) }
    var showKept by rememberSaveable { mutableStateOf(false) }
    var detailsFor by rememberSaveable { mutableStateOf<String?>(null) }

    // Apps may have been opened or removed meanwhile, or access granted.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.loadUnusedApps(force = true) }

    val uninstaller = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        viewModel.onUninstallAnswered(confirmed = result.resultCode == Activity.RESULT_OK)
    }
    LaunchedEffect(Unit) {
        viewModel.uninstallRequests.collect { packageName ->
            if (runCatching { uninstaller.launch(StorageAccess.uninstallIntent(packageName)) }.isFailure) {
                // No uninstaller to ask: App info has an Uninstall button everywhere.
                viewModel.onUninstallAnswered(confirmed = false)
                StorageAccess.launchFirst(context, listOf(StorageAccess.appDetailsIntent(packageName)))
            }
        }
    }

    val report = (state as? UnusedAppsState.Loaded)?.report
    val sections = remember(report, settings.keptApps, sort) { report?.let { Sections(it, settings.keptApps, sort) } }
    val selected = remember(sections, selection) { sections?.suggested?.filter { it.packageName in selection }.orEmpty() }
    val onUninstall = { viewModel.uninstall(selected) }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val wide = maxWidth >= WideLayout
        val showBar = !wide && selected.isNotEmpty()
        val list: @Composable (Modifier) -> Unit = { listModifier ->
            LazyColumn(
                modifier = listModifier,
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = if (showBar) 128.dp else 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (!wide && state != UnusedAppsState.NoAccess) {
                    item(key = "hero") { Hero(report, sections?.suggested.orEmpty()) }
                }
                when {
                    state == UnusedAppsState.NoAccess -> item(key = "access") {
                        PermissionCard(
                            icon = Icons.Rounded.Insights,
                            title = stringResource(R.string.unused_access_title),
                            body = stringResource(R.string.unused_access_body),
                            action = stringResource(R.string.action_grant),
                            onClick = { StorageAccess.launchFirst(context, StorageAccess.usageAccessIntents(context)) },
                        )
                    }
                    report == null || sections == null -> item(key = "loading") {
                        Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }
                    else -> {
                        if (report.tooEarly) {
                            item(key = "shortHistory") {
                                EmptyStateNotice(
                                    title = stringResource(R.string.unused_short_history_title),
                                    body = stringResource(R.string.unused_short_history_body),
                                    icon = Icons.Rounded.HourglassEmpty,
                                )
                            }
                        } else if (sections.suggested.isEmpty()) {
                            item(key = "empty") {
                                EmptyStateNotice(
                                    title = stringResource(R.string.unused_empty_title),
                                    body = stringResource(R.string.unused_empty_body),
                                    icon = Icons.Rounded.AutoAwesome,
                                )
                            }
                        }
                        if (sections.suggested.size > 1) {
                            item(key = "sort") { SortChips(sort) { sort = it } }
                        }
                        if (sections.remove.isNotEmpty()) {
                            item(key = "removeHeader") {
                                val packages = sections.remove.map { it.packageName }
                                val all = selection.containsAll(packages)
                                SectionHeader(
                                    title = stringResource(R.string.unused_section_remove),
                                    hint = stringResource(R.string.unused_section_remove_hint),
                                    action = stringResource(if (all) R.string.action_select_none else R.string.action_select_all),
                                    onAction = { viewModel.setUnusedSelected(packages, !all) },
                                )
                            }
                            selectableApps(sections.remove, selection, run == null, viewModel::toggleUnused) { detailsFor = it }
                        }
                        if (sections.review.isNotEmpty()) {
                            item(key = "reviewHeader") {
                                SectionHeader(
                                    title = stringResource(R.string.unused_section_review),
                                    hint = stringResource(R.string.unused_section_review_hint),
                                )
                            }
                            selectableApps(sections.review, selection, run == null, viewModel::toggleUnused) { detailsFor = it }
                        }
                        foldedApps(
                            key = "handy",
                            titleRes = R.string.unused_section_handy,
                            hintRes = R.string.unused_section_handy_hint,
                            apps = sections.handy,
                            expanded = showHandy,
                            onToggle = { showHandy = !showHandy },
                            onDetails = { detailsFor = it },
                        )
                        foldedApps(
                            key = "kept",
                            titleRes = R.string.unused_section_kept,
                            hintRes = R.string.unused_section_kept_hint,
                            apps = sections.kept,
                            expanded = showKept,
                            onToggle = { showKept = !showKept },
                            onDetails = { detailsFor = it },
                        )
                        item(key = "how") { HowItWorks(report) }
                    }
                }
            }
        }

        if (wide) {
            Row(modifier = Modifier.align(Alignment.TopCenter).widthIn(max = 1120.dp).fillMaxSize()) {
                list(Modifier.weight(1f).fillMaxHeight())
                if (state != UnusedAppsState.NoAccess) {
                    Column(
                        modifier = Modifier
                            .width(336.dp)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                            .padding(top = 16.dp, end = 16.dp, bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Hero(report, sections?.suggested.orEmpty())
                        outcome?.let { OutcomeCard(it, viewModel::consumeUninstallOutcome) }
                        if (!sections?.suggested.isNullOrEmpty()) UninstallPanel(selected, run, onUninstall)
                    }
                }
            }
        } else {
            list(Modifier.align(Alignment.TopCenter).widthIn(max = 720.dp).fillMaxSize())
            Column(modifier = Modifier.align(Alignment.BottomCenter).widthIn(max = 720.dp).padding(horizontal = 12.dp)) {
                // Floats, so the result is seen wherever the list is scrolled to.
                outcome?.let { OutcomeCard(it, viewModel::consumeUninstallOutcome, Modifier.padding(bottom = 12.dp)) }
                AnimatedVisibility(
                    visible = showBar,
                    enter = slideInVertically(spring(dampingRatio = Spring.DampingRatioLowBouncy)) { it } + fadeIn(),
                    exit = slideOutVertically { it } + fadeOut(),
                ) {
                    UninstallBar(selected, run, onUninstall)
                }
            }
        }
    }

    report?.apps?.find { it.packageName == detailsFor }?.let { app ->
        UnusedAppDetails(
            app = app,
            kept = app.packageName in settings.keptApps,
            onUninstall = {
                detailsFor = null
                viewModel.uninstall(listOf(app))
            },
            onKeptChange = {
                detailsFor = null
                viewModel.setAppKept(app.packageName, it)
            },
            onDismiss = { detailsFor = null },
        )
    }
}

private fun LazyListScope.selectableApps(
    apps: List<UnusedApp>,
    selection: Set<String>,
    enabled: Boolean,
    onToggle: (String) -> Unit,
    onDetails: (String) -> Unit,
) {
    items(apps, key = { it.packageName }, contentType = { "app" }) { app ->
        AppCard(
            app = app,
            selected = app.packageName in selection,
            enabled = enabled,
            onToggle = { onToggle(app.packageName) },
            onClick = { onDetails(app.packageName) },
            modifier = Modifier.animateItem(),
        )
    }
}

/** A section that only lists its apps once opened, so the suggestions stay the focus. */
private fun LazyListScope.foldedApps(
    key: String,
    titleRes: Int,
    hintRes: Int,
    apps: List<UnusedApp>,
    expanded: Boolean,
    onToggle: () -> Unit,
    onDetails: (String) -> Unit,
) {
    if (apps.isEmpty()) return
    item(key = key) { FoldHeader(stringResource(titleRes), stringResource(hintRes), apps.size, expanded, onToggle) }
    if (!expanded) return
    items(apps, key = { it.packageName }, contentType = { "app" }) { app ->
        AppCard(
            app = app,
            selected = false,
            enabled = true,
            onToggle = null,
            onClick = { onDetails(app.packageName) },
            modifier = Modifier.animateItem(),
        )
    }
}

@Composable
private fun Hero(report: UnusedReport?, suggested: List<UnusedApp>) {
    val color = MaterialTheme.colorScheme.onPrimaryContainer
    Card(
        modifier = Modifier.fillMaxWidth().tvFocusable(MaterialTheme.shapes.extraLarge),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Column(modifier = Modifier.padding(24.dp)) {
            Text(
                stringResource(R.string.unused_hero_label).uppercase(),
                style = MaterialTheme.typography.labelMedium,
                color = color.copy(alpha = 0.8f),
            )
            AnimatedBytes(
                bytes = suggested.sumOf { it.sizeBytes },
                numberStyle = MaterialTheme.typography.displaySmall,
                unitStyle = MaterialTheme.typography.titleLarge,
                color = color,
                modifier = Modifier.padding(top = 4.dp),
            )
            Text(
                text = if (report == null) {
                    stringResource(R.string.unused_loading)
                } else {
                    pluralStringResource(R.plurals.unused_hero_detail, report.checkedCount, suggested.size, report.checkedCount)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = color.copy(alpha = 0.8f),
            )
        }
    }
}

@Composable
private fun SortChips(sort: UnusedSort, onSort: (UnusedSort) -> Unit) {
    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        UnusedSort.entries.forEach { option ->
            FilterChip(
                selected = option == sort,
                onClick = { onSort(option) },
                label = {
                    Text(
                        stringResource(
                            when (option) {
                                UnusedSort.SUGGESTED -> R.string.unused_sort_suggested
                                UnusedSort.SIZE -> R.string.sort_size
                                UnusedSort.IDLE -> R.string.unused_sort_idle
                            },
                        ),
                    )
                },
            )
        }
    }
}

@Composable
private fun SectionHeader(title: String, hint: String, action: String? = null, onAction: () -> Unit = {}) {
    Row(modifier = Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            SectionLabel(title)
            Text(
                hint,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp),
            )
        }
        if (action != null) {
            TextButton(onClick = onAction, modifier = Modifier.tvFocusRing(PillShape)) { Text(action) }
        }
    }
}

@Composable
private fun FoldHeader(title: String, hint: String, count: Int, expanded: Boolean, onToggle: () -> Unit) {
    val rotation by animateFloatAsState(if (expanded) 180f else 0f, label = "fold")
    val foldState = stringResource(if (expanded) R.string.state_expanded else R.string.state_collapsed)
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .tvFocusRing()
            .semantics { stateDescription = foldState }
            .clickable(onClick = onToggle),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            MetaPill(count.toString(), modifier = Modifier.padding(horizontal = 12.dp))
            Icon(
                Icons.Rounded.ExpandMore,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.rotate(rotation),
            )
        }
    }
}

/** Opens the app's details; the checkbox, when there is one, adds it to the batch. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AppCard(
    app: UnusedApp,
    selected: Boolean,
    enabled: Boolean,
    onToggle: (() -> Unit)?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val locale = LocalConfiguration.current.locales[0]
    val container by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.surfaceContainerHighest else MaterialTheme.colorScheme.surfaceContainerLow,
        label = "appContainer",
    )
    Card(
        modifier = modifier
            .fillMaxWidth()
            .tvFocusRing()
            .clickable(enabled = enabled, onClick = onClick),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = container),
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = if (onToggle != null) 8.dp else 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppIcon(app.packageName, size = 44.dp)
            Column(modifier = Modifier.weight(1f).padding(start = 14.dp)) {
                Text(app.label, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(app.headline(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                val notes = listOfNotNull(app.verdict.keepReason?.label()) +
                    app.verdict.cautions.map { it.label() } +
                    listOfNotNull(
                        if (app.backgroundBytes >= UnusedRules.NOTABLE_BACKGROUND_DATA) stringResource(R.string.unused_background_short) else null,
                    )
                if (notes.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(top = 6.dp),
                    ) { notes.forEach { MetaPill(it) } }
                }
            }
            Text(
                formatBytes(app.sizeBytes, locale),
                style = MaterialTheme.typography.titleSmall,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(start = 12.dp),
            )
            if (onToggle != null) {
                val label = app.label
                Checkbox(
                    checked = selected,
                    onCheckedChange = { onToggle() },
                    enabled = enabled,
                    modifier = Modifier.tvFocusRing(MaterialTheme.shapes.small).semantics { contentDescription = label },
                )
            }
        }
    }
}

/** "Uninstall", or which of the apps Android is asking about right now. */
@Composable
private fun UninstallButton(count: Int, run: UninstallRun?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Button(
        onClick = onClick,
        enabled = count > 0 && run == null,
        shape = PillShape,
        modifier = modifier.height(56.dp).tvFocusRing(PillShape),
    ) {
        Icon(Icons.Rounded.Delete, contentDescription = null)
        Text(
            if (run == null) {
                stringResource(R.string.action_uninstall)
            } else {
                stringResource(R.string.unused_progress, (run.removed.size + 1).coerceAtMost(run.queue.size), run.queue.size)
            },
            modifier = Modifier.padding(start = 8.dp),
        )
    }
}

@Composable
private fun SelectedSummary(selected: List<UnusedApp>, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        AnimatedBytes(
            bytes = selected.sumOf { it.sizeBytes },
            numberStyle = MaterialTheme.typography.titleLarge,
            unitStyle = MaterialTheme.typography.labelLarge,
            durationMillis = 400,
            startFromZero = false,
        )
        Text(
            pluralStringResource(R.plurals.apps_selected, selected.size, selected.size),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun UninstallBar(selected: List<UnusedApp>, run: UninstallRun?, onUninstall: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        shadowElevation = 6.dp,
    ) {
        Row(
            modifier = Modifier.padding(start = 20.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SelectedSummary(selected, Modifier.weight(1f))
            UninstallButton(selected.size, run, onUninstall)
        }
    }
}

@Composable
private fun UninstallPanel(selected: List<UnusedApp>, run: UninstallRun?, onUninstall: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SelectedSummary(selected)
            UninstallButton(selected.size, run, onUninstall, Modifier.fillMaxWidth())
            Text(
                stringResource(R.string.unused_uninstall_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun OutcomeCard(outcome: UninstallOutcome, onShown: () -> Unit, modifier: Modifier = Modifier) {
    val locale = LocalConfiguration.current.locales[0]
    LaunchedEffect(outcome) {
        delay(8_000)
        onShown()
    }
    Card(
        modifier = modifier.fillMaxWidth().tvFocusable(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                pluralStringResource(R.plurals.unused_outcome, outcome.removed, outcome.removed, formatBytes(outcome.freedBytes, locale)),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
            )
            if (outcome.remaining > 0) {
                Text(
                    pluralStringResource(R.plurals.unused_outcome_remaining, outcome.remaining, outcome.remaining),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun HowItWorks(report: UnusedReport) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp).tvFocusable(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.unused_how_title), style = MaterialTheme.typography.titleSmall)
            Text(
                stringResource(R.string.unused_how_body, longDuration(report.createdAt - report.recordsFrom)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
