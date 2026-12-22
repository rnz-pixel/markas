package id.mamin.markas.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import id.mamin.markas.data.Slot
import id.mamin.markas.data.WebProfiles
import id.mamin.markas.data.status

@Composable
fun SessionsScreen(
    slots: List<Slot>,
    workingIds: Set<String>,
    strings: Strings,
    language: String,
    keepAlive: Boolean,
    onKeepAliveChange: (Boolean) -> Unit,
    onOpenSlot: (Slot) -> Unit,
    onCloseSession: (Slot) -> Unit
) {
    val activeSlots = slots.filter { it.sessionActive }
    var closingSlot by remember { mutableStateOf<Slot?>(null) }
    val isolated = remember { WebProfiles.isolationSupported() }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ScreenHeader(title = strings.tabSessions, subtitle = strings.sessionsSubtitle)
        }

        item {
            AnimatedVisibility(
                visible = !isolated,
                enter = fadeIn(MarkasMotion.fade) + expandVertically(MarkasMotion.morphSize),
                exit = fadeOut(MarkasMotion.fadeFast) + shrinkVertically(MarkasMotion.morphSize)
            ) {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = strings.sharedProfileWarning,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize(animationSpec = MarkasMotion.morphSize)
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = strings.keepAlive,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = strings.keepAliveDesc,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Switch(checked = keepAlive, onCheckedChange = onKeepAliveChange)
                }
            }
        }

        item {
            AnimatedVisibility(
                visible = activeSlots.isEmpty(),
                enter = fadeIn(MarkasMotion.fade) + expandVertically(MarkasMotion.morphSize),
                exit = fadeOut(MarkasMotion.fadeFast) + shrinkVertically(MarkasMotion.morphSize)
            ) {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(20.dp)) {
                        Text(
                            text = strings.noSessionsTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = strings.noSessionsBody,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }
                }
            }
        }

        items(activeSlots, key = { it.id }) { slot ->
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize(animationSpec = MarkasMotion.morphSize)
            ) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SlotAvatar(slot, size = 46.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = slot.name,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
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
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        StatusChip(slot.status(workingIds), strings)
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Button(onClick = { onOpenSlot(slot) }) {
                            Text(strings.open)
                        }
                        Spacer(Modifier.width(8.dp))
                        TextButton(onClick = { closingSlot = slot }) {
                            Text(
                                text = strings.closeSession,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }
    }

    closingSlot?.let { slot ->
        AnimatedDialog(onDismiss = { closingSlot = null }) {
            Text(
                text = strings.closeSessionTitle,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = String.format(
                    if (isolated) strings.closeSessionBody else strings.closeSessionSharedBody,
                    slot.name
                ),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 10.dp)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 18.dp),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = { closingSlot = null }) { Text(strings.cancel) }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = {
                        closingSlot = null
                        onCloseSession(slot)
                    }
                ) { Text(strings.closeSession) }
            }
        }
    }
}
