package com.markas.app.ui

import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.markas.app.data.ContentStockItem
import com.markas.app.data.Team
import com.markas.app.data.TeamErrorKind
import com.markas.app.data.TeamMember
import com.markas.app.data.TeamRepository
import com.markas.app.data.TeamResult
import com.markas.app.data.TeamRoom
import com.markas.app.data.TeamSession
import com.markas.app.data.TeamSkill
import kotlinx.coroutines.launch

private enum class TeamStage { LOADING, NOT_CONFIGURED, AUTH, TEAMS, DETAIL }

/**
 * Team screen: Supabase auth, my teams, create and join by team ID, the
 * member list (Batch 1), division rooms opening into chat (Batch 2), and
 * shared content stock plus the skill list in the team detail (Batch 3).
 */
@Composable
fun TeamScreen(
    strings: Strings,
    repository: TeamRepository,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var session by remember { mutableStateOf<TeamSession?>(null) }
    var sessionLoaded by remember { mutableStateOf(false) }
    var teams by remember { mutableStateOf<List<Team>>(emptyList()) }
    var teamsLoaded by remember { mutableStateOf(false) }
    var selectedTeam by remember { mutableStateOf<Team?>(null) }
    var members by remember { mutableStateOf<List<TeamMember>>(emptyList()) }
    var membersLoaded by remember { mutableStateOf(false) }
    var rooms by remember { mutableStateOf<List<TeamRoom>>(emptyList()) }
    var roomsLoaded by remember { mutableStateOf(false) }
    var roomsBusy by remember { mutableStateOf(false) }
    var selectedRoom by remember { mutableStateOf<TeamRoom?>(null) }
    var stock by remember { mutableStateOf<List<ContentStockItem>>(emptyList()) }
    var stockLoaded by remember { mutableStateOf(false) }
    var stockBusy by remember { mutableStateOf(false) }
    var skills by remember { mutableStateOf<List<TeamSkill>>(emptyList()) }
    var skillsLoaded by remember { mutableStateOf(false) }
    var skillsBusy by remember { mutableStateOf(false) }
    var messageCount by remember { mutableStateOf<Int?>(null) }
    var busy by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var infoMessage by remember { mutableStateOf<String?>(null) }

    fun showFailure(failure: TeamResult.Failure) {
        errorMessage = strings.teamErrorMessage(failure)
    }

    fun loadTeams() {
        scope.launch {
            busy = true
            when (val result = repository.listMyTeams()) {
                is TeamResult.Success -> {
                    teams = result.value
                    teamsLoaded = true
                    errorMessage = null
                    val selected = selectedTeam
                    if (selected != null) {
                        selectedTeam = result.value.firstOrNull { it.id == selected.id }
                    }
                }
                is TeamResult.Failure -> showFailure(result)
            }
            busy = false
        }
    }

    fun loadMembers(team: Team) {
        scope.launch {
            busy = true
            membersLoaded = false
            when (val result = repository.listMembers(team.id)) {
                is TeamResult.Success -> {
                    members = result.value
                    membersLoaded = true
                    errorMessage = null
                }
                is TeamResult.Failure -> showFailure(result)
            }
            busy = false
        }
    }

    fun loadRooms(team: Team) {
        scope.launch {
            roomsBusy = true
            when (val result = repository.listRooms(team.id)) {
                is TeamResult.Success -> {
                    rooms = result.value
                    roomsLoaded = true
                    errorMessage = null
                }
                is TeamResult.Failure -> showFailure(result)
            }
            roomsBusy = false
        }
    }

    fun loadStock(team: Team) {
        scope.launch {
            stockBusy = true
            when (val result = repository.listContentStock(team.id)) {
                is TeamResult.Success -> {
                    stock = result.value
                    stockLoaded = true
                    errorMessage = null
                }
                is TeamResult.Failure -> showFailure(result)
            }
            stockBusy = false
        }
    }

    fun loadSkills(team: Team) {
        scope.launch {
            skillsBusy = true
            when (val result = repository.listSkills(team.id)) {
                is TeamResult.Success -> {
                    skills = result.value
                    skillsLoaded = true
                    errorMessage = null
                }
                is TeamResult.Failure -> showFailure(result)
            }
            skillsBusy = false
        }
    }

    fun loadMessageCount(team: Team) {
        scope.launch {
            when (val result = repository.countTeamMessages(team.id)) {
                is TeamResult.Success -> messageCount = result.value
                is TeamResult.Failure -> messageCount = null
            }
        }
    }

    fun loadTeamDetail(team: Team) {
        loadMembers(team)
        rooms = emptyList()
        roomsLoaded = false
        loadRooms(team)
        stock = emptyList()
        stockLoaded = false
        loadStock(team)
        skills = emptyList()
        skillsLoaded = false
        loadSkills(team)
        messageCount = null
        loadMessageCount(team)
    }

    LaunchedEffect(repository) {
        repository.session.collect { current ->
            session = current
            sessionLoaded = true
            if (current == null) {
                teams = emptyList()
                teamsLoaded = false
                selectedTeam = null
                selectedRoom = null
                members = emptyList()
                membersLoaded = false
                rooms = emptyList()
                roomsLoaded = false
                stock = emptyList()
                stockLoaded = false
                skills = emptyList()
                skillsLoaded = false
                messageCount = null
            }
        }
    }

    LaunchedEffect(session?.userId) {
        if (session != null && repository.isConfigured) loadTeams()
    }

    val chatRoom = selectedRoom
    val chatTeam = selectedTeam
    val chatSession = session
    if (chatRoom != null && chatTeam != null && chatSession != null) {
        androidx.activity.compose.BackHandler {
            selectedRoom = null
            loadRooms(chatTeam)
        }
        RoomChatScreen(
            strings = strings,
            repository = repository,
            team = chatTeam,
            room = chatRoom,
            session = chatSession,
            onBack = {
                selectedRoom = null
                loadRooms(chatTeam)
            }
        )
        return
    }

    androidx.activity.compose.BackHandler(
        enabled = selectedTeam != null
    ) {
        selectedTeam = null
    }

    val stage = when {
        !repository.isConfigured -> TeamStage.NOT_CONFIGURED
        !sessionLoaded -> TeamStage.LOADING
        session == null -> TeamStage.AUTH
        selectedTeam != null -> TeamStage.DETAIL
        else -> TeamStage.TEAMS
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            OverlayHeader(
                title = strings.team.uppercase(),
                subtitle = strings.teamSubtitle,
                backLabel = strings.back,
                onBack = onBack
            )
        }

        if (errorMessage != null) {
            item {
                MessageCard(text = errorMessage.orEmpty(), isError = true)
            }
        }
        if (infoMessage != null) {
            item {
                MessageCard(text = infoMessage.orEmpty(), isError = false)
            }
        }

        item {
            AnimatedContent(
                targetState = stage,
                transitionSpec = {
                    (slideInVertically(MarkasMotion.snappyOffset) { it / 12 } +
                        fadeIn(MarkasMotion.fade))
                        .togetherWith(
                            slideOutVertically(MarkasMotion.snappyOffset) { -it / 12 } +
                                fadeOut(MarkasMotion.fadeFast)
                        )
                },
                label = "teamStageTransition"
            ) { currentStage ->
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    when (currentStage) {
                        TeamStage.LOADING -> LoadingCard(strings)
                        TeamStage.NOT_CONFIGURED -> NotConfiguredCard(strings)
                        TeamStage.AUTH -> AuthCard(
                            strings = strings,
                            busy = busy,
                            onSignIn = { email, password ->
                                scope.launch {
                                    busy = true
                                    infoMessage = null
                                    when (val result = repository.signIn(email, password)) {
                                        is TeamResult.Success -> errorMessage = null
                                        is TeamResult.Failure -> showFailure(result)
                                    }
                                    busy = false
                                }
                            },
                            onSignUp = { email, password, displayName ->
                                scope.launch {
                                    busy = true
                                    infoMessage = null
                                    when (
                                        val result = repository.signUp(
                                            email,
                                            password,
                                            displayName
                                        )
                                    ) {
                                        is TeamResult.Success -> errorMessage = null
                                        is TeamResult.Failure -> {
                                            if (result.kind == TeamErrorKind.EMAIL_CONFIRMATION) {
                                                infoMessage = strings.teamErrorConfirmEmail
                                                errorMessage = null
                                            } else {
                                                showFailure(result)
                                            }
                                        }
                                    }
                                    busy = false
                                }
                            }
                        )
                        TeamStage.TEAMS -> {
                            val current = session
                            if (current != null) {
                                SignedInHeader(
                                    strings = strings,
                                    session = current,
                                    busy = busy,
                                    onRefresh = { loadTeams() },
                                    onSignOut = {
                                        scope.launch {
                                            busy = true
                                            repository.signOut()
                                            errorMessage = null
                                            infoMessage = null
                                            busy = false
                                        }
                                    }
                                )
                            }
                            TeamSectionTitle(strings.teamMyTeams)
                            if (busy && !teamsLoaded) {
                                LoadingCard(strings)
                            } else if (teams.isEmpty()) {
                                EmptyCard(strings.teamNoTeams)
                            } else {
                                for (team in teams) {
                                    TeamRow(
                                        strings = strings,
                                        team = team,
                                        onClick = {
                                            selectedTeam = team
                                            members = emptyList()
                                            loadTeamDetail(team)
                                        }
                                    )
                                }
                            }
                            CreateTeamCard(
                                strings = strings,
                                busy = busy,
                                onCreate = { name, onSuccess ->
                                    scope.launch {
                                        busy = true
                                        infoMessage = null
                                        when (val result = repository.createTeam(name)) {
                                            is TeamResult.Success -> {
                                                errorMessage = null
                                                teams = teams + result.value
                                                teamsLoaded = true
                                                selectedTeam = result.value
                                                onSuccess()
                                                loadTeamDetail(result.value)
                                            }
                                            is TeamResult.Failure -> showFailure(result)
                                        }
                                        busy = false
                                    }
                                }
                            )
                            JoinTeamCard(
                                strings = strings,
                                busy = busy,
                                onJoin = { teamId, onSuccess ->
                                    scope.launch {
                                        busy = true
                                        infoMessage = null
                                        when (val result = repository.joinTeam(teamId)) {
                                            is TeamResult.Success -> {
                                                errorMessage = null
                                                if (teams.none { it.id == result.value.id }) {
                                                    teams = teams + result.value
                                                }
                                                teamsLoaded = true
                                                selectedTeam = result.value
                                                onSuccess()
                                                loadTeamDetail(result.value)
                                            }
                                            is TeamResult.Failure -> showFailure(result)
                                        }
                                        busy = false
                                    }
                                }
                            )
                        }
                        TeamStage.DETAIL -> {
                            val team = selectedTeam
                            if (team != null) {
                                TeamDetail(
                                    strings = strings,
                                    team = team,
                                    members = members,
                                    membersLoaded = membersLoaded,
                                    rooms = rooms,
                                    roomsLoaded = roomsLoaded,
                                    roomsBusy = roomsBusy,
                                    stock = stock,
                                    stockLoaded = stockLoaded,
                                    stockBusy = stockBusy,
                                    skills = skills,
                                    skillsLoaded = skillsLoaded,
                                    skillsBusy = skillsBusy,
                                    messageCount = messageCount,
                                    busy = busy,
                                    onBackToList = { selectedTeam = null },
                                    onRefreshMembers = { loadMembers(team) },
                                    onRefreshRooms = { loadRooms(team) },
                                    onOpenRoom = { room -> selectedRoom = room },
                                    onCreateRoom = { name, onSuccess ->
                                        scope.launch {
                                            roomsBusy = true
                                            infoMessage = null
                                            when (
                                                val result =
                                                    repository.createRoom(team.id, name)
                                            ) {
                                                is TeamResult.Success -> {
                                                    errorMessage = null
                                                    rooms = rooms + result.value
                                                    roomsLoaded = true
                                                    onSuccess()
                                                    selectedRoom = result.value
                                                }
                                                is TeamResult.Failure -> showFailure(result)
                                            }
                                            roomsBusy = false
                                        }
                                    },
                                    onRefreshStock = { loadStock(team) },
                                    onAddStock = { title, body, onSuccess ->
                                        scope.launch {
                                            stockBusy = true
                                            infoMessage = null
                                            when (
                                                val result =
                                                    repository.addContentStock(team.id, title, body)
                                            ) {
                                                is TeamResult.Success -> {
                                                    errorMessage = null
                                                    stock = listOf(result.value) + stock
                                                    stockLoaded = true
                                                    onSuccess()
                                                }
                                                is TeamResult.Failure -> showFailure(result)
                                            }
                                            stockBusy = false
                                        }
                                    },
                                    onDeleteStock = { item ->
                                        scope.launch {
                                            stockBusy = true
                                            infoMessage = null
                                            when (
                                                val result =
                                                    repository.deleteContentStock(item.id)
                                            ) {
                                                is TeamResult.Success -> {
                                                    errorMessage = null
                                                    stock = stock.filterNot { it.id == item.id }
                                                }
                                                is TeamResult.Failure -> showFailure(result)
                                            }
                                            stockBusy = false
                                        }
                                    },
                                    onRefreshSkills = { loadSkills(team) },
                                    onAddSkill = { name, description, onSuccess ->
                                        scope.launch {
                                            skillsBusy = true
                                            infoMessage = null
                                            when (
                                                val result =
                                                    repository.addSkill(team.id, name, description)
                                            ) {
                                                is TeamResult.Success -> {
                                                    errorMessage = null
                                                    skills = listOf(result.value) + skills
                                                    skillsLoaded = true
                                                    onSuccess()
                                                }
                                                is TeamResult.Failure -> showFailure(result)
                                            }
                                            skillsBusy = false
                                        }
                                    },
                                    onDeleteSkill = { skill ->
                                        scope.launch {
                                            skillsBusy = true
                                            infoMessage = null
                                            when (
                                                val result =
                                                    repository.deleteSkill(skill.id)
                                            ) {
                                                is TeamResult.Success -> {
                                                    errorMessage = null
                                                    skills = skills.filterNot { it.id == skill.id }
                                                }
                                                is TeamResult.Failure -> showFailure(result)
                                            }
                                            skillsBusy = false
                                        }
                                    },
                                    onTransferSkill = { skill, assigneeId ->
                                        scope.launch {
                                            skillsBusy = true
                                            infoMessage = null
                                            when (
                                                val result = repository.transferSkill(
                                                    skill.id, assigneeId
                                                )
                                            ) {
                                                is TeamResult.Success -> {
                                                    skills = skills.map {
                                                        if (it.id == skill.id) {
                                                            result.value
                                                        } else {
                                                            it
                                                        }
                                                    }
                                                }
                                                is TeamResult.Failure -> showFailure(result)
                                            }
                                            skillsBusy = false
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

internal fun Strings.teamErrorMessage(failure: TeamResult.Failure): String = when (failure.kind) {
    TeamErrorKind.NOT_CONFIGURED -> teamErrorNotConfigured
    TeamErrorKind.NETWORK -> teamErrorNetwork
    TeamErrorKind.SESSION_EXPIRED -> teamErrorSession
    TeamErrorKind.EMAIL_CONFIRMATION -> teamErrorConfirmEmail
    else -> failure.message
}

private fun Strings.roleLabel(role: String): String = when (role) {
    "owner" -> teamRoleOwner
    "admin" -> teamRoleAdmin
    else -> teamRoleMember
}

@Composable
private fun MessageCard(text: String, isError: Boolean) {
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = if (isError) {
                MaterialTheme.colorScheme.error
            } else {
                MaterialTheme.colorScheme.onSurface
            },
            modifier = Modifier.padding(16.dp)
        )
    }
}

@Composable
private fun LoadingCard(strings: Strings) {
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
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
}

@Composable
private fun EmptyCard(text: String) {
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(16.dp)
        )
    }
}

@Composable
private fun NotConfiguredCard(strings: Strings) {
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(
                text = strings.teamNotConfiguredTitle,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = strings.teamNotConfiguredBody,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp)
            )
        }
    }
}

@Composable
private fun teamTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = MaterialTheme.colorScheme.onSurface,
    unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
    focusedLabelColor = MaterialTheme.colorScheme.primary,
    unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
    focusedBorderColor = MaterialTheme.colorScheme.primary,
    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
    cursorColor = MaterialTheme.colorScheme.primary,
    focusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
    unfocusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant
)

@Composable
private fun AuthCard(
    strings: Strings,
    busy: Boolean,
    onSignIn: (String, String) -> Unit,
    onSignUp: (String, String, String) -> Unit
) {
    var signUpMode by remember { mutableStateOf(false) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var displayName by remember { mutableStateOf("") }

    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SelectChip(
                    label = strings.teamSignIn,
                    selected = !signUpMode,
                    onClick = { signUpMode = false }
                )
                SelectChip(
                    label = strings.teamSignUp,
                    selected = signUpMode,
                    onClick = { signUpMode = true }
                )
            }
            Spacer(Modifier.height(14.dp))
            if (signUpMode) {
                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    label = { Text(strings.teamDisplayName) },
                    placeholder = { Text(strings.teamDisplayNameHint) },
                    singleLine = true,
                    colors = teamTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
            }
            OutlinedTextField(
                value = email,
                onValueChange = { email = it },
                label = { Text(strings.teamEmail) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                colors = teamTextFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text(strings.teamPassword) },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                colors = teamTextFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(14.dp))
            Button(
                onClick = {
                    if (signUpMode) {
                        onSignUp(email, password, displayName)
                    } else {
                        onSignIn(email, password)
                    }
                },
                enabled = !busy &&
                    email.isNotBlank() &&
                    password.isNotBlank() &&
                    (!signUpMode || displayName.isNotBlank()),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (busy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    text = if (signUpMode) strings.teamSignUp else strings.teamSignIn,
                    fontWeight = FontWeight.Bold
                )
            }
            TextButton(
                onClick = { signUpMode = !signUpMode },
                modifier = Modifier.align(Alignment.CenterHorizontally)
            ) {
                Text(
                    text = if (signUpMode) strings.teamHasAccount else strings.teamNoAccount,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Text(
                text = strings.teamAuthNote,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp)
            )
        }
    }
}

@Composable
private fun SignedInHeader(
    strings: Strings,
    session: TeamSession,
    busy: Boolean,
    onRefresh: () -> Unit,
    onSignOut: () -> Unit
) {
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = String.format(
                        strings.teamSignedInAs,
                        session.displayName.ifBlank { session.email }
                    ),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
                if (session.email.isNotBlank()) {
                    Text(
                        text = session.email,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
            }
            TextButton(onClick = onRefresh, enabled = !busy) {
                Text(strings.teamRefresh, color = MaterialTheme.colorScheme.primary)
            }
            TextButton(onClick = onSignOut, enabled = !busy) {
                Text(strings.teamSignOut, color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
private fun TeamRow(strings: Strings, team: Team, onClick: () -> Unit) {
    GlassCard(modifier = Modifier.fillMaxWidth(), onClick = onClick) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconTile(MarkasIconKind.USERS, size = 44.dp, gradient = true)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = team.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
                Text(
                    text = strings.roleLabel(team.myRole),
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

@Composable
private fun CreateTeamCard(
    strings: Strings,
    busy: Boolean,
    onCreate: (String, () -> Unit) -> Unit
) {
    var name by remember { mutableStateOf("") }
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(
                text = strings.teamCreate,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(strings.teamName) },
                placeholder = { Text(strings.teamNameHint) },
                singleLine = true,
                colors = teamTextFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = {
                    onCreate(name) { name = "" }
                },
                enabled = !busy && name.isNotBlank(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(strings.teamCreate, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun JoinTeamCard(
    strings: Strings,
    busy: Boolean,
    onJoin: (String, () -> Unit) -> Unit
) {
    var teamId by remember { mutableStateOf("") }
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(
                text = strings.teamJoin,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = teamId,
                onValueChange = { teamId = it },
                label = { Text(strings.teamIdLabel) },
                placeholder = { Text(strings.teamIdHint) },
                singleLine = true,
                colors = teamTextFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = {
                    onJoin(teamId) { teamId = "" }
                },
                enabled = !busy && teamId.isNotBlank(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(strings.teamJoin, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun TeamDetail(
    strings: Strings,
    team: Team,
    members: List<TeamMember>,
    membersLoaded: Boolean,
    rooms: List<TeamRoom>,
    roomsLoaded: Boolean,
    roomsBusy: Boolean,
    stock: List<ContentStockItem>,
    stockLoaded: Boolean,
    stockBusy: Boolean,
    skills: List<TeamSkill>,
    skillsLoaded: Boolean,
    skillsBusy: Boolean,
    messageCount: Int?,
    busy: Boolean,
    onBackToList: () -> Unit,
    onRefreshMembers: () -> Unit,
    onRefreshRooms: () -> Unit,
    onOpenRoom: (TeamRoom) -> Unit,
    onCreateRoom: (String, () -> Unit) -> Unit,
    onRefreshStock: () -> Unit,
    onAddStock: (String, String, () -> Unit) -> Unit,
    onDeleteStock: (ContentStockItem) -> Unit,
    onRefreshSkills: () -> Unit,
    onAddSkill: (String, String, () -> Unit) -> Unit,
    onDeleteSkill: (TeamSkill) -> Unit,
    onTransferSkill: (TeamSkill, String?) -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    var deletingStock by remember { mutableStateOf<ContentStockItem?>(null) }
    var deletingSkill by remember { mutableStateOf<TeamSkill?>(null) }
    var transferringSkill by remember { mutableStateOf<TeamSkill?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TextButton(onClick = onBackToList) {
            Text(
                text = "‹ ${strings.teamMyTeams}",
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold
            )
        }
        val accent = LocalMarkasAccent.current
        val deepAccent = lerp(accent.start, Color.Black, 0.5f)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(
                    Brush.linearGradient(listOf(deepAccent, accent.start, accent.end))
                )
                .drawBehind {
                    // Soft bubbles, like light caught in the glass.
                    val glow = Color.White.copy(alpha = 0.09f)
                    drawCircle(glow, size.width * 0.26f, Offset(size.width * 0.92f, size.height * 0.10f))
                    drawCircle(glow, size.width * 0.15f, Offset(size.width * 0.68f, size.height * 0.26f))
                    drawCircle(glow, size.width * 0.06f, Offset(size.width * 0.55f, size.height * 0.08f))
                }
        ) {
            Column(Modifier.padding(20.dp)) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.White.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    MarkasIcon(kind = MarkasIconKind.USERS, tint = Color.White, size = 22.dp)
                }
                Text(
                    text = team.name,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier.padding(top = 14.dp)
                )
                Text(
                    text = strings.roleLabel(team.myRole) + " • " +
                        String.format(strings.teamSummary, members.size, rooms.size),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.padding(top = 2.dp)
                )
                Text(
                    text = strings.teamIdLabel,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White.copy(alpha = 0.7f),
                    modifier = Modifier.padding(top = 14.dp)
                )
                Text(
                    text = team.id,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White,
                    modifier = Modifier.padding(top = 2.dp)
                )
                Text(
                    text = strings.teamInviteHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.75f),
                    modifier = Modifier.padding(top = 6.dp)
                )
                Button(
                    onClick = {
                        clipboard.setText(AnnotatedString(team.id))
                        Toast.makeText(context, strings.teamIdCopied, Toast.LENGTH_LONG).show()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = deepAccent
                    ),
                    modifier = Modifier.padding(top = 14.dp)
                ) {
                    Text(strings.teamCopyId, fontWeight = FontWeight.Bold)
                }
            }
        }

        TeamStatsCard(
            strings = strings,
            members = members,
            roomCount = rooms.size,
            messageCount = messageCount,
            stock = stock,
            skills = skills
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TeamSectionTitle(strings.chatRooms)
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onRefreshRooms, enabled = !roomsBusy) {
                Text(strings.teamRefresh, color = MaterialTheme.colorScheme.primary)
            }
        }
        if (roomsBusy && !roomsLoaded) {
            LoadingCard(strings)
        } else if (rooms.isEmpty()) {
            EmptyCard(strings.teamNoRooms)
        } else {
            for (room in rooms) {
                RoomRow(strings = strings, room = room, onClick = { onOpenRoom(room) })
            }
        }
        CreateRoomCard(strings = strings, busy = roomsBusy, onCreate = onCreateRoom)

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TeamSectionTitle(strings.contentStock)
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onRefreshStock, enabled = !stockBusy) {
                Text(strings.teamRefresh, color = MaterialTheme.colorScheme.primary)
            }
        }
        if (stockBusy && !stockLoaded) {
            LoadingCard(strings)
        } else if (stock.isEmpty()) {
            EmptyCard(strings.stockEmpty)
        } else {
            for (item in stock) {
                ContentStockRow(
                    strings = strings,
                    item = item,
                    busy = stockBusy,
                    onCopy = {
                        clipboard.setText(AnnotatedString(item.body))
                        Toast.makeText(context, strings.stockCopied, Toast.LENGTH_LONG).show()
                    },
                    onDelete = { deletingStock = item }
                )
            }
        }
        AddContentStockCard(strings = strings, busy = stockBusy, onAdd = onAddStock)

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TeamSectionTitle(strings.skillList)
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onRefreshSkills, enabled = !skillsBusy) {
                Text(strings.teamRefresh, color = MaterialTheme.colorScheme.primary)
            }
        }
        if (skillsBusy && !skillsLoaded) {
            LoadingCard(strings)
        } else if (skills.isEmpty()) {
            EmptyCard(strings.skillEmpty)
        } else {
            for (skill in skills) {
                SkillRow(
                    strings = strings,
                    skill = skill,
                    busy = skillsBusy,
                    onTransfer = { transferringSkill = skill },
                    onDelete = { deletingSkill = skill }
                )
            }
        }
        AddSkillCard(strings = strings, busy = skillsBusy, onAdd = onAddSkill)

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TeamSectionTitle(strings.members)
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onRefreshMembers, enabled = !busy) {
                Text(strings.teamRefresh, color = MaterialTheme.colorScheme.primary)
            }
        }
        if (busy && !membersLoaded) {
            LoadingCard(strings)
        } else if (members.isEmpty()) {
            EmptyCard(strings.teamNoMembers)
        } else {
            for (member in members) {
                MemberRow(strings = strings, member = member)
            }
        }
    }

    val stockToDelete = deletingStock
    if (stockToDelete != null) {
        AnimatedDialog(onDismiss = { deletingStock = null }) {
            Text(
                text = strings.stockDeleteTitle,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = String.format(strings.stockDeleteBody, stockToDelete.title),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp)
            )
            Spacer(Modifier.height(18.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = { deletingStock = null }) {
                    Text(strings.cancel, color = MaterialTheme.colorScheme.primary)
                }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = {
                        deletingStock = null
                        onDeleteStock(stockToDelete)
                    }
                ) {
                    Text(strings.delete, fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    val skillToTransfer = transferringSkill
    if (skillToTransfer != null) {
        AnimatedDialog(onDismiss = { transferringSkill = null }) {
            Text(
                text = strings.skillTransferTitle,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                for (member in members) {
                    TextButton(
                        onClick = {
                            transferringSkill = null
                            onTransferSkill(skillToTransfer, member.userId)
                        },
                        enabled = !skillsBusy &&
                            member.userId != skillToTransfer.assigneeId,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = member.displayName,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                if (skillToTransfer.assigneeId != null) {
                    TextButton(
                        onClick = {
                            transferringSkill = null
                            onTransferSkill(skillToTransfer, null)
                        },
                        enabled = !skillsBusy,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = strings.skillUnassign,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = { transferringSkill = null }) {
                    Text(strings.cancel, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }

    val skillToDelete = deletingSkill
    if (skillToDelete != null) {
        AnimatedDialog(onDismiss = { deletingSkill = null }) {
            Text(
                text = strings.skillDeleteTitle,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = String.format(strings.skillDeleteBody, skillToDelete.name),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp)
            )
            Spacer(Modifier.height(18.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = { deletingSkill = null }) {
                    Text(strings.cancel, color = MaterialTheme.colorScheme.primary)
                }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = {
                        deletingSkill = null
                        onDeleteSkill(skillToDelete)
                    }
                ) {
                    Text(strings.delete, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun TeamStatsCard(
    strings: Strings,
    members: List<TeamMember>,
    roomCount: Int,
    messageCount: Int?,
    stock: List<ContentStockItem>,
    skills: List<TeamSkill>
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        TeamSectionTitle(strings.teamStats)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile(MarkasIconKind.USERS, strings.statMembers, members.size, Modifier.weight(1f))
            StatTile(MarkasIconKind.CHAT, strings.statMessages, messageCount, Modifier.weight(1f))
            StatTile(MarkasIconKind.HASH, strings.statRooms, roomCount, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile(MarkasIconKind.BOX, strings.statStock, stock.size, Modifier.weight(1f))
            StatTile(MarkasIconKind.LIST, strings.statSkills, skills.size, Modifier.weight(1f))
        }
        if (members.isNotEmpty()) {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    for (member in members) {
                        Text(
                            text = String.format(
                                strings.statContribution,
                                member.displayName,
                                stock.count { it.createdById == member.userId },
                                skills.count { it.assigneeId == member.userId }
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatTile(
    kind: MarkasIconKind,
    label: String,
    value: Int?,
    modifier: Modifier = Modifier
) {
    // Count-up: starts at 0 on first composition and eases into the real
    // value; later changes animate from the previous number.
    val animated by animateIntAsState(
        targetValue = value ?: 0,
        animationSpec = tween(durationMillis = 900, easing = FastOutSlowInEasing),
        label = "statCountUp"
    )
    GlassCard(modifier = modifier) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(12.dp)
        ) {
            MarkasIcon(kind = kind, tint = MaterialTheme.colorScheme.secondary, size = 20.dp)
            Text(
                text = if (value == null) "…" else animated.toString(),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(top = 8.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun MemberRow(strings: Strings, member: TeamMember) {
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(avatarGradient(member.userId.hashCode()))
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = slotInitials(member.displayName),
                    color = Color.White,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.width(12.dp))
            Text(
                text = member.displayName,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = strings.roleLabel(member.role),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f))
                    .border(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f), CircleShape)
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            )
        }
    }
}

@Composable
private fun RoomRow(strings: Strings, room: TeamRoom, onClick: () -> Unit) {
    GlassCard(modifier = Modifier.fillMaxWidth(), onClick = onClick) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconTile(MarkasIconKind.HASH, size = 44.dp, gradient = true)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = room.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
                Text(
                    text = strings.roomTapToChat,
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

@Composable
private fun CreateRoomCard(
    strings: Strings,
    busy: Boolean,
    onCreate: (String, () -> Unit) -> Unit
) {
    var name by remember { mutableStateOf("") }
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(
                text = strings.roomCreate,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(strings.roomName) },
                placeholder = { Text(strings.roomNameHint) },
                singleLine = true,
                colors = teamTextFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = {
                    onCreate(name) { name = "" }
                },
                enabled = !busy && name.isNotBlank(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(strings.roomCreate, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun ContentStockRow(
    strings: Strings,
    item: ContentStockItem,
    busy: Boolean,
    onCopy: () -> Unit,
    onDelete: () -> Unit
) {
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f))
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f),
                            CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    MarkasIcon(
                        kind = MarkasIconKind.BOX,
                        tint = MaterialTheme.colorScheme.onBackground,
                        size = 20.dp
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (item.createdByName.isNotBlank()) {
                        Text(
                            text = String.format(strings.addedBy, item.createdByName),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                }
            }
            if (item.body.isNotBlank()) {
                Text(
                    text = item.body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 10.dp)
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                horizontalArrangement = Arrangement.End
            ) {
                if (item.body.isNotBlank()) {
                    TextButton(onClick = onCopy, enabled = !busy) {
                        Text(strings.stockCopy, color = MaterialTheme.colorScheme.primary)
                    }
                }
                TextButton(onClick = onDelete, enabled = !busy) {
                    Text(strings.delete, color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@Composable
private fun AddContentStockCard(
    strings: Strings,
    busy: Boolean,
    onAdd: (String, String, () -> Unit) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(
                text = strings.stockAdd,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text(strings.stockTitle) },
                placeholder = { Text(strings.stockTitleHint) },
                singleLine = true,
                colors = teamTextFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = body,
                onValueChange = { body = it },
                label = { Text(strings.stockBody) },
                placeholder = { Text(strings.stockBodyHint) },
                minLines = 3,
                colors = teamTextFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = {
                    onAdd(title, body) {
                        title = ""
                        body = ""
                    }
                },
                enabled = !busy && title.isNotBlank(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(strings.stockAdd, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun SkillRow(
    strings: Strings,
    skill: TeamSkill,
    busy: Boolean,
    onTransfer: () -> Unit,
    onDelete: () -> Unit
) {
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f))
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f),
                            CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    MarkasIcon(
                        kind = MarkasIconKind.LIST,
                        tint = MaterialTheme.colorScheme.onBackground,
                        size = 20.dp
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = skill.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = skill.assigneeName?.let {
                            String.format(strings.skillHeldBy, it)
                        } ?: strings.skillUnassigned,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                    if (skill.createdByName.isNotBlank()) {
                        Text(
                            text = String.format(strings.addedBy, skill.createdByName),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                }
                TextButton(onClick = onTransfer, enabled = !busy) {
                    Text(strings.skillTransfer, color = MaterialTheme.colorScheme.primary)
                }
                TextButton(onClick = onDelete, enabled = !busy) {
                    Text(strings.delete, color = MaterialTheme.colorScheme.error)
                }
            }
            if (skill.description.isNotBlank()) {
                Text(
                    text = skill.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 10.dp)
                )
            }
        }
    }
}

@Composable
private fun AddSkillCard(
    strings: Strings,
    busy: Boolean,
    onAdd: (String, String, () -> Unit) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(
                text = strings.skillAdd,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(strings.skillName) },
                placeholder = { Text(strings.skillNameHint) },
                singleLine = true,
                colors = teamTextFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text(strings.skillDescription) },
                placeholder = { Text(strings.skillDescriptionHint) },
                minLines = 3,
                colors = teamTextFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = {
                    onAdd(name, description) {
                        name = ""
                        description = ""
                    }
                },
                enabled = !busy && name.isNotBlank(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(strings.skillAdd, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun OverlayHeader(
    title: String,
    subtitle: String,
    backLabel: String,
    onBack: () -> Unit
) {
    Column {
        Row(
            modifier = Modifier
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f))
                .border(
                    1.dp,
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.20f),
                    CircleShape
                )
                .clickable { onBack() }
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MarkasIcon(
                kind = MarkasIconKind.BACK,
                tint = MaterialTheme.colorScheme.onBackground,
                size = 16.dp
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = backLabel,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Black,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(top = 18.dp)
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp, bottom = 8.dp)
        )
    }
}

@Composable
private fun TeamSectionTitle(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = LocalMarkasAccent.current.heading,
        modifier = Modifier.padding(top = 10.dp, bottom = 2.dp)
    )
}
