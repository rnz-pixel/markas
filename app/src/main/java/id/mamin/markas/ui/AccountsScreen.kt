package com.markas.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.markas.app.data.Slot
import com.markas.app.data.SlotStatus
import com.markas.app.data.status

@Composable
fun AccountsScreen(
    slots: List<Slot>,
    workingIds: Set<String>,
    strings: Strings,
    language: String,
    onOpenSlot: (Slot) -> Unit,
    onAddSlot: (String) -> Unit,
    onRenameSlot: (Slot, String) -> Unit,
    onDeleteSlot: (Slot) -> Unit,
    onResetSlot: (Slot) -> Unit,
    onMoveSlot: (Slot, Int) -> Unit,
    onSlotColor: (Slot, Int) -> Unit,
    onSlotProxy: (Slot, String) -> Unit,
    onOpenBroadcast: () -> Unit,
    onOpenTeam: () -> Unit
) {
    val dark = isDarkPalette()
    var showAddDialog by remember { mutableStateOf(false) }
    var editingSlot by remember { mutableStateOf<Slot?>(null) }
    var deletingSlot by remember { mutableStateOf<Slot?>(null) }
    var resettingSlot by remember { mutableStateOf<Slot?>(null) }
    var showNotifications by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 36.dp, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "MARKAS",
                            style = MaterialTheme.typography
                                .headlineLarge.copy(
                                    brush = androidx.compose.ui.graphics
                                        .Brush.horizontalGradient(
                                            listOf(
                                                Color.White,
                                                Color(0xFFA855F7),
                                                Color(0xFFDB2777)
                                            )
                                        ),
                                    letterSpacing = 2.sp
                                ),
                            fontWeight = FontWeight.Black
                        )
                        Text(
                            text = strings.heroTagline,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme
                                .onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(
                                if (dark) Color.White.copy(alpha = 0.06f)
                                else Color.White.copy(alpha = 0.72f)
                            )
                            .border(
                                1.dp,
                                if (dark) Color.White.copy(alpha = 0.16f)
                                else MaterialTheme.colorScheme.outline
                                    .copy(alpha = 0.35f),
                                CircleShape
                            )
                            .clickable { showNotifications = true },
                        contentAlignment = Alignment.Center
                    ) {
                        MarkasIcon(
                            kind = MarkasIconKind.BELL,
                            tint = MaterialTheme.colorScheme.onBackground,
                            size = 21.dp
                        )
                        val pendingCount =
                            com.markas.app.data.ApprovalInbox.pending.size
                        if (pendingCount > 0) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .size(18.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFDB2777)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = pendingCount.toString(),
                                    color = Color.White,
                                    style = MaterialTheme.typography
                                        .labelSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(20.dp))
                // Summary card like the preview: real slot counts,
                // ring shows the share of slots currently active.
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = if (slots.isEmpty()) {
                                    "0 slot digunakan"
                                } else {
                                    "${slots.size} slot digunakan"
                                },
                                style = MaterialTheme.typography
                                    .titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${workingIds.size} sedang " +
                                    "bekerja • " +
                                    "${slots.count { it.sessionActive }} aktif",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme
                                    .onSurfaceVariant,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                        val fraction = if (slots.isEmpty()) 0f else {
                            slots.count { it.sessionActive }
                                .toFloat() / slots.size
                        }
                        Box(
                            modifier = Modifier.size(64.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            androidx.compose.foundation.Canvas(
                                Modifier.size(64.dp)
                            ) {
                                drawCircle(
                                    color = Color.White
                                        .copy(alpha = 0.12f),
                                    style = androidx.compose.ui.graphics
                                        .drawscope.Stroke(width = 8f)
                                )
                                drawArc(
                                    brush = androidx.compose.ui.graphics
                                        .Brush.sweepGradient(
                                            listOf(
                                                Color(0xFF7C3AED),
                                                Color(0xFFDB2777)
                                            )
                                        ),
                                    startAngle = -90f,
                                    sweepAngle = 360f * fraction,
                                    useCenter = false,
                                    style = androidx.compose.ui.graphics
                                        .drawscope.Stroke(
                                            width = 8f,
                                            cap = androidx.compose.ui
                                                .graphics.StrokeCap.Round
                                        )
                                )
                            }
                            Text(
                                text = "${(fraction * 100).toInt()}%",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Broadcast: solid pill, white on dark and near-black on
                    // light so its shape stays visible in both themes.
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .background(if (dark) Color.White else Color(0xFF140A1A))
                            .clickable { onOpenBroadcast() }
                            .padding(vertical = 14.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MarkasIcon(
                            kind = MarkasIconKind.PLAY,
                            tint = if (dark) Color(0xFF140A1A) else Color.White,
                            size = 18.dp
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = strings.tabBroadcast,
                            color = if (dark) Color(0xFF140A1A) else Color.White,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    // Team: glass outline pill.
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .background(
                                if (dark) Color.White.copy(alpha = 0.06f)
                                else Color.White.copy(alpha = 0.72f)
                            )
                            .border(
                                1.dp,
                                if (dark) Color.White.copy(alpha = 0.22f)
                                else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                                CircleShape
                            )
                            .clickable { onOpenTeam() }
                            .padding(vertical = 14.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MarkasIcon(
                            kind = MarkasIconKind.CHAT,
                            tint = MaterialTheme.colorScheme.onBackground,
                            size = 19.dp
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = strings.team,
                            color = MaterialTheme.colorScheme.onBackground,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        }

        item {
            AnimatedVisibility(
                visible = slots.isEmpty(),
                enter = fadeIn(MarkasMotion.fade) + expandVertically(MarkasMotion.morphSize),
                exit = fadeOut(MarkasMotion.fadeFast) + shrinkVertically(MarkasMotion.morphSize)
            ) {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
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

        if (slots.isNotEmpty()) {
            item {
                Text(
                    text = "Daftar Akun",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
        }

        itemsIndexed(slots, key = { _, slot -> slot.id }) { index, slot ->
            val interactionSource = remember { MutableInteractionSource() }
            val status = slot.status(workingIds)
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .pressScale(interactionSource)
                    .animateContentSize(animationSpec = MarkasMotion.morphSize)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(
                            interactionSource = interactionSource,
                            indication = null
                        ) { onOpenSlot(slot) }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SlotAvatar(slot)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = slot.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .padding(top = 5.dp)
                                .clip(CircleShape)
                                .background(
                                    when (status) {
                                        SlotStatus.WORKING ->
                                            Color(0xFF22C55E)
                                                .copy(alpha = 0.16f)
                                        SlotStatus.ACTIVE ->
                                            Color(0xFF22C55E)
                                                .copy(alpha = 0.12f)
                                        SlotStatus.NOT_LOGGED_IN ->
                                            Color(0xFFF59E0B)
                                                .copy(alpha = 0.16f)
                                    }
                                )
                                .padding(
                                    horizontal = 8.dp, vertical = 3.dp
                                )
                        ) {
                            StatusDot(status)
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = when (status) {
                                    SlotStatus.WORKING -> strings.workingNow
                                    SlotStatus.ACTIVE -> if (slot.lastOpenedAt > 0L) {
                                        String.format(
                                            strings.activeLastOpened,
                                            formatTime(slot.lastOpenedAt)
                                        )
                                    } else {
                                        strings.statusActive
                                    }
                                    SlotStatus.NOT_LOGGED_IN -> strings.statusNotLoggedIn
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                    var menuOpen by remember { mutableStateOf(false) }
                    Box {
                        Text(
                            text = "•••",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme
                                .onSurfaceVariant,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable { menuOpen = true }
                                .padding(horizontal = 8.dp, vertical = 8.dp)
                        )
                        androidx.compose.material3.DropdownMenu(
                            expanded = menuOpen,
                            onDismissRequest = { menuOpen = false }
                        ) {
                            androidx.compose.material3.DropdownMenuItem(
                                text = { Text(strings.edit) },
                                onClick = {
                                    menuOpen = false
                                    editingSlot = slot
                                }
                            )
                            androidx.compose.material3.DropdownMenuItem(
                                text = { Text("Naik") },
                                enabled = index > 0,
                                onClick = {
                                    menuOpen = false
                                    onMoveSlot(slot, -1)
                                }
                            )
                            androidx.compose.material3.DropdownMenuItem(
                                text = { Text("Turun") },
                                enabled = index < slots.lastIndex,
                                onClick = {
                                    menuOpen = false
                                    onMoveSlot(slot, 1)
                                }
                            )
                            androidx.compose.material3.DropdownMenuItem(
                                text = {
                                    Text(
                                        strings.reset,
                                        color = Color(0xFFF472B6)
                                    )
                                },
                                onClick = {
                                    menuOpen = false
                                    resettingSlot = slot
                                }
                            )
                        }
                    }
                }
            }
        }

        item {
            val interactionSource = remember { MutableInteractionSource() }
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .pressScale(interactionSource)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(
                            interactionSource = interactionSource,
                            indication = null
                        ) { showAddDialog = true }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.07f))
                            .border(
                                1.dp,
                                Color.White.copy(alpha = 0.18f),
                                CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        MarkasIcon(
                            kind = MarkasIconKind.PERSON_PLUS,
                            tint = MaterialTheme.colorScheme.onBackground,
                            size = 26.dp
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text(
                            text = strings.addAccount,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = strings.addAccountSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 3.dp)
                        )
                    }
                }
            }
        }

        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 18.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "MARKAS",
                    style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 6.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.padding(start = 6.dp)
                )
            }
        }
    }

    if (showAddDialog) {
        SlotNameDialog(
            title = strings.addAccount,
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
            initialColorIndex = slot.colorIndex,
            onDismiss = { editingSlot = null },
            onConfirm = { name ->
                editingSlot = null
                onRenameSlot(slot, name)
            },
            onColorChange = { colorIndex -> onSlotColor(slot, colorIndex) },
            initialProxy = slot.proxy,
            onProxyChange = { proxy -> onSlotProxy(slot, proxy) },
            onDelete = {
                editingSlot = null
                deletingSlot = slot
            }
        )
    }

    if (showNotifications) {
        AnimatedDialog(onDismiss = { showNotifications = false }) {
            Text(
                text = "Notifikasi",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            val pending = com.markas.app.data.ApprovalInbox.pending
            val history = com.markas.app.data.ApprovalInbox.history
            if (pending.isEmpty() && history.isEmpty()) {
                Text(
                    text = "Belum ada notifikasi.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 10.dp)
                )
            }
            pending.forEach { item ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 14.dp)
                        .clip(androidx.compose.foundation.shape
                            .RoundedCornerShape(16.dp))
                        .background(
                            MaterialTheme.colorScheme.surfaceVariant
                        )
                        .clickable {
                            showNotifications = false
                            slots.firstOrNull {
                                it.name == item.slotName
                            }?.let(onOpenSlot)
                        }
                        .padding(14.dp)
                ) {
                    Text(
                        text = "Slot ${item.slotName} butuh approval",
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = item.resources.joinToString(", ") +
                            " — " + item.origin,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme
                            .onSurfaceVariant
                    )
                }
            }
            history.take(10).forEach { decision ->
                Text(
                    text = (if (decision.approved) "Disetujui: "
                    else "Ditolak: ") +
                        decision.slotName + " — " +
                        decision.resources.joinToString(", "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 10.dp)
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 18.dp),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(
                    onClick = { showNotifications = false }
                ) { Text(strings.cancel) }
            }
        }
    }

    resettingSlot?.let { slot ->
        AnimatedDialog(onDismiss = { resettingSlot = null }) {
            Text(
                text = strings.resetTitle,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = String.format(strings.resetBody, slot.name),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 10.dp)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 18.dp),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = { resettingSlot = null }) { Text(strings.cancel) }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = {
                        resettingSlot = null
                        onResetSlot(slot)
                    }
                ) { Text(strings.reset) }
            }
        }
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

/** Glass circle chevron for reordering a slot, dimmed at the list ends. */
@Composable
private fun MoveSlotButton(
    kind: MarkasIconKind,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val dark = isDarkPalette()
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .size(26.dp)
            .pressScale(interactionSource)
            .clip(CircleShape)
            .background(
                if (dark) Color.White.copy(alpha = 0.07f)
                else Color.White.copy(alpha = 0.72f)
            )
            .border(
                1.dp,
                if (dark) Color.White.copy(alpha = 0.16f)
                else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                CircleShape
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled
            ) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        MarkasIcon(
            kind = kind,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
                .copy(alpha = if (enabled) 1f else 0.25f),
            size = 15.dp
        )
    }
}

@Composable
private fun SlotNameDialog(
    title: String,
    initialName: String,
    strings: Strings,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
    onDelete: (() -> Unit)? = null,
    initialColorIndex: Int? = null,
    onColorChange: ((Int) -> Unit)? = null,
    initialProxy: String? = null,
    onProxyChange: ((String) -> Unit)? = null
) {
    var name by remember { mutableStateOf(initialName) }
    var colorIndex by remember { mutableStateOf(initialColorIndex ?: 0) }
    var proxy by remember { mutableStateOf(initialProxy ?: "") }
    val proxyValid = com.markas.app.data.ProxyManager.isValid(proxy)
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
        if (initialColorIndex != null && onColorChange != null) {
            Text(
                text = strings.avatarColor,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 16.dp)
            )
            Row(
                modifier = Modifier.padding(top = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                for (index in 0 until avatarPaletteSize) {
                    val (bg, _) = avatarColors(index)
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(bg)
                            .border(
                                width = if (index == colorIndex) 2.5.dp else 1.dp,
                                color = if (index == colorIndex) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    Color.White.copy(alpha = 0.25f)
                                },
                                shape = CircleShape
                            )
                            .clickable {
                                colorIndex = index
                                onColorChange(index)
                            }
                    )
                }
            }
        }
        if (initialProxy != null && onProxyChange != null) {
            OutlinedTextField(
                value = proxy,
                onValueChange = { proxy = it },
                label = { Text(strings.proxySlot) },
                placeholder = { Text(strings.proxyHint) },
                supportingText = {
                    if (!proxyValid) Text(strings.proxyInvalid)
                },
                isError = !proxyValid,
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 14.dp)
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (onDelete != null) {
                TextButton(onClick = onDelete) {
                    Text(
                        text = strings.delete,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = {
                    if (proxyValid) onProxyChange?.invoke(proxy.trim())
                    onConfirm(name.trim())
                },
                enabled = name.isNotBlank() && proxyValid
            ) { Text(strings.save) }
        }
    }
}
