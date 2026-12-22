package id.mamin.markas.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import id.mamin.markas.data.ChatMessage
import id.mamin.markas.data.Team
import id.mamin.markas.data.TeamMember
import id.mamin.markas.data.TeamRepository
import id.mamin.markas.data.TeamResult
import id.mamin.markas.data.TeamRoom
import id.mamin.markas.data.TeamSession
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Division room chat (Batch 2).
 *
 * Live updates arrive over a Supabase Realtime websocket subscription,
 * with a slow polling fallback ([POLL_INTERVAL_MS]) so a dropped socket
 * never loses messages. Both stop automatically when the user leaves the
 * room, and new messages merge by ID without duplicates.
 */
@Composable
fun RoomChatScreen(
    strings: Strings,
    repository: TeamRepository,
    team: Team,
    room: TeamRoom,
    session: TeamSession,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var messages by remember(room.id) { mutableStateOf<List<ChatMessage>>(emptyList()) }
    var loaded by remember(room.id) { mutableStateOf(false) }
    var errorMessage by remember(room.id) { mutableStateOf<String?>(null) }
    var draft by remember(room.id) { mutableStateOf("") }
    var sending by remember(room.id) { mutableStateOf(false) }
    var entered by remember(room.id) { mutableStateOf(false) }
    val listState = rememberLazyListState()
    var nearBottom by remember(room.id) { mutableStateOf(true) }
    var members by remember(room.id) { mutableStateOf<List<TeamMember>>(emptyList()) }

    fun merge(incoming: List<ChatMessage>) {
        val byId = LinkedHashMap<String, ChatMessage>()
        for (message in messages) byId[message.id] = message
        for (message in incoming) byId[message.id] = message
        messages = byId.values
            .sortedWith(compareBy({ it.createdAt }, { it.id }))
            .takeLast(TeamRepository.MESSAGE_PAGE_SIZE)
    }

    suspend fun refresh(showError: Boolean) {
        when (val result = repository.listMessages(room.id)) {
            is TeamResult.Success -> {
                merge(result.value)
                loaded = true
                errorMessage = null
            }
            is TeamResult.Failure -> {
                loaded = true
                // Silent polls keep the chat readable; only the first load
                // and explicit sends surface an error card.
                if (showError) errorMessage = strings.teamErrorMessage(result)
            }
        }
    }

    LaunchedEffect(room.id) {
        entered = true
        when (val result = repository.listMembers(team.id)) {
            is TeamResult.Success -> members = result.value
            is TeamResult.Failure -> Unit
        }
        refresh(showError = true)
        while (true) {
            delay(POLL_INTERVAL_MS)
            refresh(showError = false)
        }
    }

    // Realtime stream: reconnect with a short pause if the socket drops.
    LaunchedEffect(room.id, members) {
        while (true) {
            val stream = repository.roomMessageStream(room.id) { authorId ->
                members.firstOrNull { it.userId == authorId }?.displayName
                    ?: if (authorId == session.userId) {
                        session.displayName.ifBlank { session.email }
                    } else {
                        authorId.take(8)
                    }
            } ?: break
            try {
                stream.collect { message -> merge(listOf(message)) }
            } catch (e: Exception) {
                // Fall through to reconnect; polling covers the gap.
            }
            delay(RECONNECT_DELAY_MS)
        }
    }

    // Track whether the reader is parked near the latest message.
    LaunchedEffect(listState, messages.size) {
        snapshotFlow {
            val info = listState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            info.totalItemsCount == 0 || lastVisible >= info.totalItemsCount - 3
        }.collect { nearBottom = it }
    }

    // Follow new messages only when already near the bottom, so reading
    // history is never yanked away by a poll.
    LaunchedEffect(messages.lastOrNull()?.id) {
        if (messages.isNotEmpty() && nearBottom) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    AnimatedVisibility(
        visible = entered,
        enter = fadeIn(MarkasMotion.fade) +
            slideInVertically(MarkasMotion.snappyOffset) { it / 16 }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .padding(horizontal = 20.dp)
        ) {
            Spacer(Modifier.height(24.dp))
            OverlayHeader(
                title = room.name.uppercase(),
                subtitle = team.name,
                backLabel = strings.back,
                onBack = onBack
            )

            if (errorMessage != null) {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = errorMessage.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(16.dp)
                    )
                }
                Spacer(Modifier.height(12.dp))
            }

            Box(Modifier.weight(1f)) {
                when {
                    !loaded -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = strings.teamLoading,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    messages.isEmpty() -> {
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = strings.chatEmpty,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                    else -> {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(messages, key = { it.id }) { message ->
                                MessageBubble(
                                    strings = strings,
                                    message = message,
                                    memberNames = members.map { it.displayName },
                                    isMine = message.authorId == session.userId,
                                    modifier = Modifier.animateItem(
                                        fadeInSpec = MarkasMotion.fade,
                                        placementSpec = MarkasMotion.snappyOffset
                                    )
                                )
                            }
                        }
                    }
                }
            }

            val mentionQuery = MENTION_TAIL.find(draft)?.groupValues?.get(1)
            if (mentionQuery != null) {
                val suggestions = members.filter {
                    it.userId != session.userId &&
                        it.displayName.contains(mentionQuery, ignoreCase = true)
                }
                if (suggestions.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(top = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        for (member in suggestions) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(MaterialTheme.colorScheme.primaryContainer)
                                    .clickable {
                                        draft = draft.replace(
                                            MENTION_TAIL,
                                            "@${member.displayName} "
                                        )
                                    }
                                    .padding(horizontal = 14.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = "@${member.displayName}",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 14.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    placeholder = { Text(strings.chatMessageHint) },
                    maxLines = 4,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = MaterialTheme.colorScheme.onSurface,
                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                        cursorColor = MaterialTheme.colorScheme.primary,
                        focusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unfocusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(10.dp))
                val sendInteraction = remember { MutableInteractionSource() }
                val canSend = draft.isNotBlank() && !sending
                Box(
                    modifier = Modifier
                        .pressScale(sendInteraction)
                        .clip(CircleShape)
                        .background(
                            if (canSend) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            }
                        )
                        .clickable(
                            interactionSource = sendInteraction,
                            indication = null,
                            enabled = canSend
                        ) {
                            val body = draft
                            scope.launch {
                                sending = true
                                when (val result = repository.sendMessage(room.id, body)) {
                                    is TeamResult.Success -> {
                                        merge(listOf(result.value))
                                        if (draft == body) draft = ""
                                        errorMessage = null
                                    }
                                    is TeamResult.Failure -> {
                                        errorMessage = strings.teamErrorMessage(result)
                                    }
                                }
                                sending = false
                            }
                        }
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (sending) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Text(
                            text = strings.chatSend,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = if (canSend) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MessageBubble(
    strings: Strings,
    message: ChatMessage,
    memberNames: List<String>,
    isMine: Boolean,
    modifier: Modifier = Modifier
) {
    val dark = isDarkPalette()
    val bubbleShape = RoundedCornerShape(
        topStart = 18.dp,
        topEnd = 18.dp,
        bottomStart = if (isMine) 18.dp else 6.dp,
        bottomEnd = if (isMine) 6.dp else 18.dp
    )
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 300.dp)
                .clip(bubbleShape)
                .background(
                    if (isMine) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else if (dark) {
                        Color.White.copy(alpha = 0.07f)
                    } else {
                        Color.White.copy(alpha = 0.78f)
                    }
                )
                .border(
                    1.dp,
                    if (isMine) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                    } else if (dark) {
                        Color.White.copy(alpha = 0.14f)
                    } else {
                        MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                    },
                    bubbleShape
                )
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (isMine) strings.chatYou else message.authorName,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (isMine) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.secondary
                    },
                    maxLines = 1,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = formatMessageTime(message.createdAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = highlightedMentions(
                    message.body,
                    memberNames,
                    MaterialTheme.colorScheme.primary
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = if (isMine) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                modifier = Modifier.padding(top = 4.dp)
            )
        }
    }
}

/** Trailing @partial being typed in the composer. */
private val MENTION_TAIL = Regex("@([\\p{L}0-9_]*)$")

/**
 * Bold @mentions of known members (longest names first so full names win),
 * plus any other @word, in the accent color.
 */
private fun highlightedMentions(
    body: String,
    memberNames: List<String>,
    color: Color
) = buildAnnotatedString {
    val names = memberNames.filter { it.isNotBlank() }
        .sortedByDescending { it.length }
    var index = 0
    while (index < body.length) {
        if (body[index] == '@') {
            val rest = body.substring(index + 1)
            val name = names.firstOrNull {
                rest.startsWith(it, ignoreCase = true)
            }
            val generic = if (name == null) {
                Regex("^[\\p{L}0-9_]+").find(rest)?.value
            } else {
                null
            }
            val mention = name ?: generic
            if (mention != null) {
                withStyle(SpanStyle(color = color, fontWeight = FontWeight.Bold)) {
                    append("@" + mention)
                }
                index += 1 + mention.length
                continue
            }
        }
        append(body[index])
        index++
    }
}

/** ISO timestamptz from PostgREST to a local HH:mm label. */
private fun formatMessageTime(createdAt: String): String {
    val patterns = listOf(
        "yyyy-MM-dd'T'HH:mm:ss.SSSSSSXXX",
        "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
        "yyyy-MM-dd'T'HH:mm:ssXXX",
        "yyyy-MM-dd'T'HH:mm:ss.SSSSSS'Z'",
        "yyyy-MM-dd'T'HH:mm:ss'Z'"
    )
    for (pattern in patterns) {
        try {
            val parser = SimpleDateFormat(pattern, Locale.US)
            if (pattern.endsWith("'Z'")) parser.timeZone = TimeZone.getTimeZone("UTC")
            val date = parser.parse(createdAt) ?: continue
            return SimpleDateFormat("HH:mm", Locale.US).format(date)
        } catch (e: Exception) {
            // Try the next shape PostgREST may return.
        }
    }
    return createdAt.substringAfter('T').take(5)
}

private const val POLL_INTERVAL_MS = 15_000L
private const val RECONNECT_DELAY_MS = 3_000L
