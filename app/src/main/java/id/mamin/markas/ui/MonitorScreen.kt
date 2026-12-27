package com.markas.app.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.markas.app.data.Slot
import com.markas.app.data.Usage
import com.markas.app.data.status

/** Local, real statistics only: token quota, opens and time spent per slot. */
@Composable
fun MonitorScreen(
    slots: List<Slot>,
    workingIds: Set<String>,
    strings: Strings,
    language: String,
    onOpenSlot: (Slot) -> Unit = {}
) {
    val now = System.currentTimeMillis()
    val byQuota = Usage.ranked(slots, now)
    val heading = LocalMarkasAccent.current.heading
    val totalOpens = slots.sumOf { it.openCount }
    val activeSessions = slots.count { it.sessionActive }
    val totalDuration = slots.sumOf { it.totalDurationMs }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ScreenHeader(title = strings.tabMonitor, subtitle = strings.monitorSubtitle)
        }

        if (slots.isNotEmpty()) {
            item {
                Column {
                    Text(
                        text = strings.token.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = heading
                    )
                    Text(
                        text = strings.token.monitorHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
            }
            items(byQuota, key = { "usage-" + it.id }) { slot ->
                UsageCard(
                    slot = slot,
                    strings = strings,
                    language = language,
                    now = now,
                    onClick = { onOpenSlot(slot) },
                    modifier = Modifier.animateItem()
                )
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SummaryCard(
                    label = strings.totalSlots,
                    value = slots.size,
                    modifier = Modifier.weight(1f)
                )
                SummaryCard(
                    label = strings.activeSessions,
                    value = activeSessions,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SummaryCard(
                    label = strings.totalOpens,
                    value = totalOpens,
                    modifier = Modifier.weight(1f)
                )
                GlassCard(
                modifier = Modifier
                        .weight(1f)
                        .animateContentSize(animationSpec = MarkasMotion.morphSize)
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text(
                            text = formatDuration(totalDuration, strings),
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.secondary
                        )
                        Text(
                            text = strings.totalTime,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        item {
            Text(
                text = strings.perSlot,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = heading,
                modifier = Modifier.padding(top = 8.dp)
            )
        }

        if (slots.isEmpty()) {
            item {
                Text(
                    text = strings.emptySlotsBody,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        items(slots, key = { it.id }) { slot ->
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize(animationSpec = MarkasMotion.morphSize)
            ) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SlotAvatar(slot, size = 42.dp)
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = slot.name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                            maxLines = 1
                        )
                        StatusChip(slot.status(workingIds), strings)
                    }
                    Text(
                        text = String.format(strings.openedTimes, slot.openCount.toString()) +
                            "  •  " + formatDuration(slot.totalDurationMs, strings),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(top = 10.dp)
                    )
                    Text(
                        text = if (slot.lastOpenedAt > 0L) {
                            String.format(
                                strings.lastOpened,
                                formatDateTime(slot.lastOpenedAt, language)
                            )
                        } else {
                            strings.neverOpened
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
            }
        }
    }
}

/** Quota of one account; tap to open its window. */
@Composable
private fun UsageCard(
    slot: Slot,
    strings: Strings,
    language: String,
    now: Long,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val read = Usage.hasReading(slot)
    val fresh = Usage.isFresh(slot, now)
    GlassCard(modifier = modifier.fillMaxWidth(), onClick = onClick) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SlotAvatar(slot, size = 38.dp)
                Spacer(Modifier.width(12.dp))
                Text(
                    text = slot.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (read) String.format(strings.token.left, 100 - slot.usagePercent)
                    else strings.token.unread,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (fresh) LocalMarkasAccent.current.heading
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (read) {
                UsageBar(
                    percent = slot.usagePercent,
                    stale = !fresh,
                    modifier = Modifier.padding(top = 12.dp)
                )
                Text(
                    text = listOfNotNull(
                        String.format(strings.token.used, slot.usagePercent),
                        slot.usageReset.takeIf { it.isNotBlank() }
                            ?.let { String.format(strings.token.reset, it) },
                        String.format(
                            strings.token.checked,
                            shortDate(slot.usageCheckedAt, language)
                        )
                    ).joinToString("  •  "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp)
                )
                if (!fresh) {
                    Text(
                        text = strings.token.stale,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SummaryCard(label: String, value: Int, modifier: Modifier = Modifier) {
    val animatedValue by animateIntAsState(
        targetValue = value,
        animationSpec = MarkasMotion.snappyInt,
        label = "summaryValue"
    )
    GlassCard(
                modifier = modifier.animateContentSize(animationSpec = MarkasMotion.morphSize)
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(
                text = animatedValue.toString(),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
