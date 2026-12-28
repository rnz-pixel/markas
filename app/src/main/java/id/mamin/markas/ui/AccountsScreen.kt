package com.markas.app.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.zIndex
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.markas.app.data.Slot
import com.markas.app.data.SlotStatus
import com.markas.app.data.Usage
import com.markas.app.data.inOrderOf
import com.markas.app.data.status
import kotlin.math.abs
import kotlinx.coroutines.launch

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
    onReorderSlots: (List<String>) -> Unit = {},
    onSlotShape: (Slot, Int) -> Unit = { _, _ -> },
    onSlotIcon: (Slot, String) -> Unit = { _, _ -> },
    onOpenBroadcast: () -> Unit,
    onOpenTeam: () -> Unit
) {
    var showAddDialog by remember { mutableStateOf(false) }
    var editingSlot by remember { mutableStateOf<Slot?>(null) }
    var deletingSlot by remember { mutableStateOf<Slot?>(null) }
    var resettingSlot by remember { mutableStateOf<Slot?>(null) }
    var showNotifications by remember { mutableStateOf(false) }
    val activeCount = slots.count { it.sessionActive }
    // The account used last gets the glowing edge.
    val focusId = slots.filter { it.sessionActive }.maxByOrNull { it.lastOpenedAt }?.id
    // Only the order (ids) is held while dragging; account data always comes
    // from [slots], so a reorder never shows or saves an outdated copy.
    var dragOrder by remember { mutableStateOf<List<String>?>(null) }
    var draggingId by remember { mutableStateOf<String?>(null) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    val itemHeights = remember { mutableStateMapOf<String, Int>() }
    val shownSlots = dragOrder?.let { slots.inOrderOf(it) } ?: slots
    LaunchedEffect(slots) {
        if (draggingId == null) dragOrder = null
    }
    val latestSlots by rememberUpdatedState(slots)
    val latestReorder by rememberUpdatedState(onReorderSlots)
    val spacing = with(LocalDensity.current) { 12.dp.toPx() }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val accent = LocalMarkasAccent.current
    // Cards wobble only while one of them is being dragged.
    val wiggle: State<Float>? = if (draggingId != null) {
        rememberInfiniteTransition(label = "wiggle").animateFloat(
            initialValue = -0.6f,
            targetValue = 0.6f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 140),
                repeatMode = RepeatMode.Reverse
            ),
            label = "wiggleAngle"
        )
    } else {
        null
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 32.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        BrandMark(size = 36.dp)
                        Spacer(Modifier.width(10.dp))
                        BrandWordmark(height = 20.dp)
                    }
                    Text(
                        text = strings.tagline,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
                BellButton(
                    count = com.markas.app.data.ApprovalInbox.pending.size,
                    onClick = { showNotifications = true }
                )
            }
        }

        item {
            val now = System.currentTimeMillis()
            val averageUsed = Usage.average(slots, now)
            val roomiest = Usage.roomiest(slots, now)
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconTile(MarkasIconKind.LAYERS)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = String.format(strings.slotsUsed, slots.size),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = String.format(strings.activeWorking, activeCount, slots.size - activeCount),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                        if (slots.isNotEmpty()) {
                            Text(
                                text = roomiest?.let {
                                    String.format(
                                        strings.token.roomiest, it.name, 100 - it.usagePercent
                                    ) + "  ›"
                                } ?: strings.token.summaryHint,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (roomiest != null) FontWeight.Bold else null,
                                color = if (roomiest != null) accent.heading
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                // With a reading it is a button that opens that account.
                                modifier = Modifier
                                    .padding(top = 6.dp, end = 8.dp)
                                    .then(
                                        if (roomiest == null) Modifier
                                        else Modifier
                                            .clip(CircleShape)
                                            .background(accent.end.copy(alpha = 0.18f))
                                            .clickable { onOpenSlot(roomiest) }
                                            .padding(horizontal = 12.dp, vertical = 8.dp)
                                    )
                            )
                        }
                    }
                    // Average token use once known, otherwise active accounts.
                    if (averageUsed != null) {
                        GradientRing(
                            fraction = averageUsed / 100f,
                            caption = strings.token.ringLabel
                        )
                    } else {
                        GradientRing(
                            fraction = if (slots.isEmpty()) 0f
                            else activeCount.toFloat() / slots.size,
                            caption = strings.statusActive
                        )
                    }
                }
            }
        }

        if (slots.isEmpty()) {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        AccountsIllustration()
                        Text(
                            text = strings.emptySlotsTitle,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                        Text(
                            text = strings.emptySlotsBody,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                        GradientButton(
                            text = strings.newAccount,
                            icon = MarkasIconKind.PLUS,
                            onClick = { showAddDialog = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 18.dp)
                        )
                    }
                }
            }
        } else {
            item {
                Text(
                    text = strings.accountList,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = accent.heading,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
        }

        itemsIndexed(shownSlots, key = { _, slot -> slot.id }) { index, slot ->
            val interactionSource = remember { MutableInteractionSource() }
            val status = slot.status(workingIds)
            val isDragging = draggingId == slot.id
            val hasUsage = Usage.hasReading(slot)
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .zIndex(if (isDragging) 1f else 0f)
                    .then(if (isDragging) Modifier else Modifier.animateItem())
                    .onSizeChanged { itemHeights[slot.id] = it.height }
                    .offset {
                        IntOffset(0, if (draggingId == slot.id) dragOffset.roundToInt() else 0)
                    }
                    .graphicsLayer {
                        scaleX = if (isDragging) 0.96f else 1f
                        scaleY = if (isDragging) 0.96f else 1f
                        alpha = if (isDragging) 0.85f else 1f
                        val angle = if (isDragging) 0f else wiggle?.value ?: 0f
                        rotationZ = if (index % 2 == 0) angle else -angle
                    }
                    .pressScale(interactionSource)
                    .animateContentSize(animationSpec = MarkasMotion.morphSize),
                highlight = slot.id == focusId
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(
                            interactionSource = interactionSource,
                            indication = null
                        ) { onOpenSlot(slot) }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                start = 14.dp,
                                top = 14.dp,
                                end = 6.dp,
                                bottom = if (hasUsage) 10.dp else 14.dp
                            ),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box {
                            SlotAvatar(slot, size = 50.dp)
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .size(14.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surface)
                                    .padding(3.dp)
                            ) {
                                StatusDot(status)
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = slot.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (slot.lastOpenedAt > 0L) {
                                    String.format(strings.openedShort, shortDate(slot.lastOpenedAt, language))
                                } else {
                                    strings.neverOpened
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = 2.dp)
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        StatusPill(
                            status = status,
                            label = when (status) {
                                SlotStatus.WORKING -> strings.workingNow
                                SlotStatus.ACTIVE -> strings.statusActive
                                SlotStatus.NOT_LOGGED_IN -> strings.statusNotLoggedIn
                            }
                        )
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .clickable { editingSlot = slot },
                            contentAlignment = Alignment.Center
                        ) {
                            MarkasIcon(
                                kind = MarkasIconKind.PENCIL,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                size = 18.dp
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .pointerInput(slot.id) {
                                    detectDragGesturesAfterLongPress(
                                        onDragStart = {
                                            draggingId = slot.id
                                            dragOffset = 0f
                                            dragOrder = latestSlots.map { it.id }
                                            haptics.performHapticFeedback(
                                                HapticFeedbackType.LongPress
                                            )
                                        },
                                        onDragEnd = {
                                            draggingId = null
                                            dragOffset = 0f
                                            dragOrder?.let(latestReorder)
                                        },
                                        onDragCancel = {
                                            draggingId = null
                                            dragOffset = 0f
                                            dragOrder = null
                                        },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            dragOffset += dragAmount.y
                                            val order = dragOrder ?: latestSlots.map { it.id }
                                            val from = order.indexOf(slot.id)
                                            val to = if (dragOffset > 0) from + 1 else from - 1
                                            if (from >= 0 && to in order.indices) {
                                                val neighbor = order[to]
                                                val step = (itemHeights[neighbor] ?: 0) + spacing
                                                if (abs(dragOffset) > step / 2) {
                                                    // Keep the scroll position when the
                                                    // top card is one of the two swapping.
                                                    val top = listState.layoutInfo
                                                        .visibleItemsInfo.firstOrNull()?.key
                                                    if (top == slot.id || top == neighbor) {
                                                        val first = listState.firstVisibleItemIndex
                                                        val offset = listState.firstVisibleItemScrollOffset
                                                        scope.launch {
                                                            listState.scrollToItem(first, offset)
                                                        }
                                                    }
                                                    dragOrder = order.toMutableList()
                                                        .apply { add(to, removeAt(from)) }
                                                    dragOffset += if (to > from) -step else step
                                                }
                                            }
                                        }
                                    )
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            MarkasIcon(
                                kind = MarkasIconKind.HANDLE,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                size = 20.dp
                            )
                        }
                    }
                    if (hasUsage) {
                        SlotUsage(
                            slot = slot,
                            strings = strings,
                            language = language,
                            modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp)
                        )
                    }
                }
            }
        }

        if (slots.isNotEmpty()) {
            item {
                DashedCard(
                    onClick = { showAddDialog = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconTile(MarkasIconKind.PLUS, size = 42.dp, gradient = true)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = strings.newAccount,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = strings.newAccountHint,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 2.dp)
                            )
                        }
                        MarkasIcon(
                            kind = MarkasIconKind.CHEVRON_RIGHT,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            size = 18.dp
                        )
                    }
                }
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ShortcutTile(
                    kind = MarkasIconKind.USERS,
                    title = strings.team,
                    subtitle = strings.teamShortcut,
                    onClick = onOpenTeam,
                    modifier = Modifier.weight(1f)
                )
                ShortcutTile(
                    kind = MarkasIconKind.PLAY,
                    title = strings.tabBroadcast,
                    subtitle = strings.broadcastShortcut,
                    onClick = onOpenBroadcast,
                    modifier = Modifier.weight(1f)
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
            initialShape = slot.avatarShape,
            onShapeChange = { shape -> onSlotShape(slot, shape) },
            initialIcon = slot.icon,
            onIconChange = { icon -> onSlotIcon(slot, icon) },
            onReset = {
                editingSlot = null
                resettingSlot = slot
            },
            onDelete = {
                editingSlot = null
                deletingSlot = slot
            }
        )
    }

    if (showNotifications) {
        AnimatedDialog(onDismiss = { showNotifications = false }) {
            Text(
                text = strings.notificationsTitle,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            val pending = com.markas.app.data.ApprovalInbox.pending
            val history = com.markas.app.data.ApprovalInbox.history
            if (pending.isEmpty() && history.isEmpty()) {
                Text(
                    text = strings.notificationsEmpty,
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
                        text = String.format(strings.approvalNeeded, item.slotName),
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
                    text = (if (decision.approved) strings.approvalApproved
                    else strings.approvalDenied) + ": " +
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
    onProxyChange: ((String) -> Unit)? = null,
    initialShape: Int? = null,
    onShapeChange: ((Int) -> Unit)? = null,
    onReset: (() -> Unit)? = null,
    initialIcon: String = "",
    onIconChange: ((String) -> Unit)? = null
) {
    var icon by remember { mutableStateOf(initialIcon) }
    var name by remember { mutableStateOf(initialName) }
    var colorIndex by remember { mutableStateOf(initialColorIndex ?: 0) }
    var proxy by remember { mutableStateOf(initialProxy ?: "") }
    var shape by remember { mutableStateOf(initialShape ?: 0) }
    val proxyValid = com.markas.app.data.ProxyManager.isValid(proxy)
    AnimatedDialog(onDismiss = onDismiss) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
        if (initialColorIndex != null) {
            Box(
                modifier = Modifier
                    .padding(top = 16.dp)
                    .size(72.dp)
                    .clip(
                        if (shape == 0) RoundedCornerShape(percent = 35)
                        else CircleShape
                    )
                    .background(Brush.linearGradient(avatarGradient(colorIndex)))
                    .border(
                        if (shape == 1) 3.dp else 1.dp,
                        Color.White.copy(alpha = 0.5f),
                        if (shape == 0) RoundedCornerShape(percent = 35)
                        else CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (icon.isNotBlank()) {
                    AvatarGlyph(glyph = icon, isIcon = true, size = 72.dp)
                } else {
                    Text(
                        text = slotInitials(name.ifBlank { "?" }),
                        color = Color.White,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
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
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(RoundedCornerShape(percent = 35))
                            .background(Brush.linearGradient(avatarGradient(index)))
                            .border(
                                width = if (index == colorIndex) 2.5.dp else 1.dp,
                                color = if (index == colorIndex) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.15f)
                                },
                                shape = RoundedCornerShape(percent = 35)
                            )
                            .clickable {
                                colorIndex = index
                                onColorChange(index)
                            }
                    )
                }
            }
        }
        if (initialShape != null && onShapeChange != null) {
            Row(
                modifier = Modifier.padding(top = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                listOf("Squircle", "Ring", "Orb").forEachIndexed { index, label ->
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (shape == index) {
                            FontWeight.Bold
                        } else {
                            FontWeight.Normal
                        },
                        color = if (shape == index) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .border(
                                1.dp,
                                if (shape == index) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f)
                                },
                                RoundedCornerShape(999.dp)
                            )
                            .clickable {
                                shape = index
                                onShapeChange(index)
                            }
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
            }
        }
        if (onIconChange != null) {
            Text(
                text = strings.avatarIcon,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 16.dp)
            )
            Row(
                modifier = Modifier
                    .padding(top = 10.dp)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // The first choice ("" = initials) is the default look.
                for (option in listOf("") + AvatarIcons) {
                    val tile = RoundedCornerShape(12.dp)
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(tile)
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .border(
                                2.dp,
                                if (option == icon) MaterialTheme.colorScheme.primary
                                else Color.Transparent,
                                tile
                            )
                            .clickable {
                                icon = option
                                onIconChange(option)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = option.ifEmpty { "Aa" },
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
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
        if (onReset != null || onDelete != null) {
            Row(modifier = Modifier.padding(top = 12.dp)) {
                if (onReset != null) {
                    TextButton(onClick = onReset) { Text(strings.reset) }
                }
                if (onDelete != null) {
                    TextButton(onClick = onDelete) {
                        Text(
                            text = strings.delete,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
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

/** Round glass bell with an accent counter for pending approvals. */
@Composable
private fun BellButton(count: Int, onClick: () -> Unit) {
    Box {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f))
                .border(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f), CircleShape)
                .clickable { onClick() },
            contentAlignment = Alignment.Center
        ) {
            MarkasIcon(
                kind = MarkasIconKind.BELL,
                tint = MaterialTheme.colorScheme.onBackground,
                size = 22.dp
            )
        }
        if (count > 0) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(LocalMarkasAccent.current.end),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = count.toString(),
                    color = Color.White,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun ShortcutTile(
    kind: MarkasIconKind,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    GlassCard(modifier = modifier, onClick = onClick) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            IconTile(kind, size = 38.dp)
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 10.dp)
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2
            )
        }
    }
}

/** Stack of account cards with a plus badge, drawn entirely in code. */
@Composable
private fun AccountsIllustration() {
    val card = RoundedCornerShape(18.dp)
    val accent = LocalMarkasAccent.current
    val start = accent.start
    val end = accent.end
    val deep = lerp(start, Color.Black, 0.45f)
    val sparkleColor = lerp(end, Color.White, 0.55f)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(168.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.matchParentSize()) {
            val middle = Offset(size.width / 2, size.height / 2)
            fun sparkle(dx: Float, dy: Float, radius: Float) {
                val c = middle + Offset(dx.dp.toPx(), dy.dp.toPx())
                val r = radius.dp.toPx()
                val path = Path().apply {
                    moveTo(c.x, c.y - r)
                    cubicTo(c.x, c.y, c.x, c.y, c.x + r, c.y)
                    cubicTo(c.x, c.y, c.x, c.y, c.x, c.y + r)
                    cubicTo(c.x, c.y, c.x, c.y, c.x - r, c.y)
                    cubicTo(c.x, c.y, c.x, c.y, c.x, c.y - r)
                    close()
                }
                drawPath(path, sparkleColor)
            }
            sparkle(100f, -62f, 9f)
            sparkle(116f, -44f, 4f)
            drawCircle(
                color = start,
                radius = 5.dp.toPx(),
                center = middle + Offset((-114).dp.toPx(), 16.dp.toPx()),
                style = Stroke(2.dp.toPx())
            )
            drawCircle(
                color = end,
                radius = 2.5.dp.toPx(),
                center = middle + Offset((-94).dp.toPx(), 56.dp.toPx())
            )
        }
        Box(
            Modifier
                .offset(x = (-34).dp, y = (-8).dp)
                .graphicsLayer { rotationZ = -15f }
                .size(width = 122.dp, height = 112.dp)
                .clip(card)
                .background(Brush.linearGradient(listOf(deep, start)))
                .border(1.dp, Color.White.copy(alpha = 0.16f), card)
        )
        Box(
            Modifier
                .offset(x = (-12).dp, y = (-2).dp)
                .graphicsLayer { rotationZ = -6f }
                .size(width = 134.dp, height = 118.dp)
                .clip(card)
                .background(Brush.linearGradient(listOf(start, lerp(end, Color.Black, 0.2f))))
                .border(1.dp, Color.White.copy(alpha = 0.18f), card)
        )
        Column(
            Modifier
                .offset(x = 10.dp, y = 8.dp)
                .graphicsLayer { rotationZ = 4f }
                .size(width = 146.dp, height = 116.dp)
                .clip(card)
                .background(Brush.linearGradient(listOf(lerp(start, deep, 0.5f), lerp(deep, Color.Black, 0.35f))))
                .border(1.dp, Color.White.copy(alpha = 0.26f), card)
                .padding(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                MarkasIcon(kind = MarkasIconKind.PERSON, tint = Color.White, size = 24.dp)
            }
            Spacer(Modifier.height(12.dp))
            for (lineWidth in listOf(86.dp, 68.dp)) {
                Box(
                    Modifier
                        .padding(bottom = 8.dp)
                        .size(width = lineWidth, height = 7.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.3f))
                )
            }
        }
        Box(
            modifier = Modifier
                .offset(x = 76.dp, y = 22.dp)
                .size(52.dp)
                .clip(CircleShape)
                .background(MarkasGradient)
                .border(2.dp, Color.White.copy(alpha = 0.4f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            MarkasIcon(kind = MarkasIconKind.PLUS, tint = Color.White, size = 24.dp)
        }
    }
}
