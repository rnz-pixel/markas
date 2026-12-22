package id.mamin.markas.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import id.mamin.markas.data.Slot
import id.mamin.markas.data.status

@Composable
fun AccountsScreen(
    slots: List<Slot>,
    workingIds: Set<String>,
    strings: Strings,
    language: String,
    onOpenSlot: (Slot) -> Unit,
    onAddSlot: (String) -> Unit,
    onRenameSlot: (Slot, String) -> Unit,
    onDeleteSlot: (Slot) -> Unit
) {
    var showAddDialog by remember { mutableStateOf(false) }
    var editingSlot by remember { mutableStateOf<Slot?>(null) }
    var deletingSlot by remember { mutableStateOf<Slot?>(null) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showAddDialog = true },
                containerColor = MaterialTheme.colorScheme.secondary,
                contentColor = MaterialTheme.colorScheme.onSecondary
            ) {
                Text(text = "+  ${strings.addSlot}", fontWeight = FontWeight.Bold)
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text(
                    text = "Markas",
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = strings.tagline,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.secondary
                )
                Spacer(Modifier.height(16.dp))
                ScreenHeader(title = strings.tabAccounts, subtitle = strings.accountsSubtitle)
            }

            item {
                AnimatedVisibility(
                    visible = slots.isEmpty(),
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
                                text = strings.emptySlotsTitle,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = strings.emptySlotsBody,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }
                    }
                }
            }

            items(slots, key = { it.id }) { slot ->
                val interactionSource = remember { MutableInteractionSource() }
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .pressScale(interactionSource)
                        .animateContentSize(animationSpec = MarkasMotion.morphSize)
                        .clickable(
                            interactionSource = interactionSource,
                            indication = null
                        ) { onOpenSlot(slot) }
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            SlotAvatar(slot)
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = slot.name,
                                    style = MaterialTheme.typography.titleMedium,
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
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = strings.tapToOpen,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { editingSlot = slot }) {
                                Text(strings.edit)
                            }
                            TextButton(onClick = { deletingSlot = slot }) {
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

    if (showAddDialog) {
        SlotNameDialog(
            title = strings.addSlot,
            initialName = "",
            strings = strings,
            onDismiss = { showAddDialog = false },
            onConfirm = { name ->
                showAddDialog = false
                onAddSlot(name)
            }
        )
    }

    editingSlot?.let { slot ->
        SlotNameDialog(
            title = strings.editSlot,
            initialName = slot.name,
            strings = strings,
            onDismiss = { editingSlot = null },
            onConfirm = { name ->
                editingSlot = null
                onRenameSlot(slot, name)
            }
        )
    }

    deletingSlot?.let { slot ->
        AnimatedDialog(onDismiss = { deletingSlot = null }) {
            Text(
                text = strings.deleteSlotTitle,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = String.format(strings.deleteSlotBody, slot.name),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 10.dp)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 18.dp),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = { deletingSlot = null }) { Text(strings.cancel) }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = {
                        deletingSlot = null
                        onDeleteSlot(slot)
                    }
                ) { Text(strings.delete) }
            }
        }
    }
}

@Composable
private fun SlotNameDialog(
    title: String,
    initialName: String,
    strings: Strings,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    AnimatedDialog(onDismiss = onDismiss) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text(strings.slotName) },
            placeholder = { Text(strings.slotNameHint) },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 14.dp)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 18.dp),
            horizontalArrangement = Arrangement.End
        ) {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = { onConfirm(name.trim()) },
                enabled = name.isNotBlank()
            ) { Text(strings.save) }
        }
    }
}
