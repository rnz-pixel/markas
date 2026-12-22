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
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import id.mamin.markas.data.BroadcastDraft
import id.mamin.markas.data.DraftStatus
import id.mamin.markas.data.Slot

/**
 * Broadcast = draft queue. Markas prepares the message per slot; the user
 * opens each slot, pastes, and sends manually. No automatic sending.
 */
@Composable
fun BroadcastScreen(
    slots: List<Slot>,
    drafts: List<BroadcastDraft>,
    strings: Strings,
    onCreateDrafts: (message: String, slotIds: List<String>) -> Unit,
    onOpenDraft: (BroadcastDraft) -> Unit,
    onMarkDone: (BroadcastDraft) -> Unit,
    onDeleteDraft: (BroadcastDraft) -> Unit
) {
    var message by rememberSaveable { mutableStateOf("") }
    val selectedIds = remember { mutableStateListOf<String>() }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ScreenHeader(title = strings.tabBroadcast, subtitle = strings.broadcastSubtitle)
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
                Column(Modifier.padding(16.dp)) {
                    OutlinedTextField(
                        value = message,
                        onValueChange = { message = it },
                        label = { Text(strings.messageLabel) },
                        placeholder = { Text(strings.messageHint) },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = strings.selectSlots,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    if (slots.isEmpty()) {
                        Text(
                            text = strings.emptySlotsBody,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }
                    for (slot in slots) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp)
                        ) {
                            Checkbox(
                                checked = slot.id in selectedIds,
                                onCheckedChange = { checked ->
                                    if (checked) selectedIds.add(slot.id)
                                    else selectedIds.remove(slot.id)
                                }
                            )
                            SlotAvatar(slot, size = 34.dp)
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = slot.name,
                                style = MaterialTheme.typography.bodyLarge,
                                maxLines = 1
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = {
                            onCreateDrafts(message.trim(), selectedIds.toList())
                            message = ""
                            selectedIds.clear()
                        },
                        enabled = message.isNotBlank() && selectedIds.isNotEmpty(),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(strings.createDrafts, fontWeight = FontWeight.Bold)
                    }
                    Text(
                        text = strings.broadcastNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 10.dp)
                    )
                }
            }
        }

        item {
            Text(
                text = strings.draftsTitle,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 8.dp)
            )
        }

        item {
            AnimatedVisibility(
                visible = drafts.isEmpty(),
                enter = fadeIn(MarkasMotion.fade) + expandVertically(MarkasMotion.morphSize),
                exit = fadeOut(MarkasMotion.fadeFast) + shrinkVertically(MarkasMotion.morphSize)
            ) {
                Text(
                    text = strings.noDrafts,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        items(drafts, key = { it.id }) { draft ->
            val slot = slots.firstOrNull { it.id == draft.slotId }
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
                        if (slot != null) {
                            SlotAvatar(slot, size = 38.dp)
                            Spacer(Modifier.width(10.dp))
                        }
                        Text(
                            text = slot?.name ?: draft.slotId,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                            maxLines = 1
                        )
                        Text(
                            text = when (draft.status) {
                                DraftStatus.QUEUED -> strings.draftQueued
                                DraftStatus.OPENED -> strings.draftOpened
                                DraftStatus.DONE -> strings.draftDone
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = when (draft.status) {
                                DraftStatus.DONE -> MaterialTheme.colorScheme.primary
                                DraftStatus.OPENED -> MaterialTheme.colorScheme.secondary
                                DraftStatus.QUEUED -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                    Text(
                        text = draft.message,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(top = 10.dp)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (draft.status != DraftStatus.DONE && slot != null) {
                            Button(onClick = { onOpenDraft(draft) }) {
                                Text(strings.openSlotToSend)
                            }
                            Spacer(Modifier.width(8.dp))
                            TextButton(onClick = { onMarkDone(draft) }) {
                                Text(strings.markDone)
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        TextButton(onClick = { onDeleteDraft(draft) }) {
                            Text(
                                text = strings.delete,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }
    }
}
