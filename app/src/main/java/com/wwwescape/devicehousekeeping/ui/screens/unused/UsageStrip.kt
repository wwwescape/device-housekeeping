package com.wwwescape.devicehousekeeping.ui.screens.unused

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.wwwescape.devicehousekeeping.R

private val BarArea = 48.dp
private val MinBar = 6.dp
private val EmptyBar = 3.dp

/** One bar per month of recorded use, oldest on the left: shows at a glance whether an app faded
 * out, was tried once, or keeps coming back. */
@Composable
internal fun UsageStrip(months: List<Long>, modifier: Modifier = Modifier) {
    val max = months.max().coerceAtLeast(1)
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val growth by animateFloatAsState(if (shown) 1f else 0f, tween(700, easing = FastOutSlowInEasing), label = "usageBars")
    val description = pluralStringResource(R.plurals.unused_strip_description, months.size, months.count { it > 0 }, months.size)

    Column(modifier = modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = description }) {
        Text(
            stringResource(R.string.unused_strip_title),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp).height(BarArea),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            months.forEach { millis ->
                val used = millis > 0
                val height = if (used) MinBar + (BarArea - MinBar) * (millis.toFloat() / max * growth) else EmptyBar
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(height)
                        .background(
                            if (used) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                            RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp),
                        ),
                )
            }
        }
        Row(modifier = Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            val ago = months.size - 1
            Text(
                pluralStringResource(R.plurals.unused_strip_start, ago, ago),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                stringResource(R.string.unused_strip_end),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
