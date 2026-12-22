package id.mamin.markas.ui

import android.widget.Toast
import androidx.compose.animation.AnimatedContent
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.mamin.markas.data.Team
import id.mamin.markas.data.TeamErrorKind
import id.mamin.markas.data.TeamMember
import id.mamin.markas.data.TeamRepository
import id.mamin.markas.data.TeamResult
import id.mamin.markas.data.TeamRoom
import id.mamin.markas.data.TeamSession
import kotlinx.coroutines.launch

private enum class TeamStage { LOADING, NOT_CONFIGURED, AUTH, TEAMS, DETAIL }

/**
 * Team screen: Supabase auth, my teams, create and join by team ID, the
 * member list (Batch 1), and division rooms opening into chat (Batch 2).
 * Content stock and skills stay labelled coming soon until Batch 3.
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

    fun loadTeamDetail(team: Team) {
        loadMembers(team)
        rooms = emptyList()
        roomsLoaded = false
        loadRooms(team)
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
                                onCreate = { name ->
                                    scope.launch {
                                        busy = true
                                        infoMessage = null
                                        when (val result = repository.createTeam(name)) {
                                            is TeamResult.Success -> {
                                                errorMessage = null
                                                teams = teams + result.value
                                                teamsLoaded = true
                                                selectedTeam = result.value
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
                                onJoin = { teamId ->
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
                                                loadTeamDetail(result.value)
                                            }
                                            is TeamResult.Failure -> showFailure(result)
                                        }
                                        busy = false
                                    }
                                }
                            )
                            ToolsComingSoonSection(strings)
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
                                    busy = busy,
                                    onBackToList = { selectedTeam = null },
                                    onRefreshMembers = { loadMembers(team) },
                                    onRefreshRooms = { loadRooms(team) },
                                    onOpenRoom = { room -> selectedRoom = room },
                                    onCreateRoom = { name ->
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
                                                    selectedRoom = result.value
                                                }
                                                is TeamResult.Failure -> showFailure(result)
                                            }
                                            roomsBusy = false
                                        }
                                    }
                                )
                                ToolsComingSoonSection(strings)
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
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.07f))
                    .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                MarkasIcon(
                    kind = MarkasIconKind.USERS,
                    tint = MaterialTheme.colorScheme.onBackground,
                    size = 22.dp
                )
            }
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
            Text(
                text = "›",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun CreateTeamCard(
    strings: Strings,
    busy: Boolean,
    onCreate: (String) -> Unit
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
                    onCreate(name)
                    name = ""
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
    onJoin: (String) -> Unit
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
                    onJoin(teamId)
                    teamId = ""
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
    busy: Boolean,
    onBackToList: () -> Unit,
    onRefreshMembers: () -> Unit,
    onRefreshRooms: () -> Unit,
    onOpenRoom: (TeamRoom) -> Unit,
    onCreateRoom: (String) -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TextButton(onClick = onBackToList) {
            Text(
                text = "‹ ${strings.teamMyTeams}",
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold
            )
        }
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text(
                    text = team.name,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = strings.roleLabel(team.myRole),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp)
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = strings.teamIdLabel.uppercase(),
                    style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 2.sp),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = team.id,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(top = 4.dp)
                )
                Text(
                    text = strings.teamInviteHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp)
                )
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = {
                        clipboard.setText(AnnotatedString(team.id))
                        Toast.makeText(context, strings.teamIdCopied, Toast.LENGTH_LONG).show()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(strings.teamCopyId, fontWeight = FontWeight.Bold)
                }
            }
        }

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
}

@Composable
private fun MemberRow(strings: Strings, member: TeamMember) {
    val (bg, fg) = avatarColors(member.userId.hashCode())
    val initials = member.displayName.trim()
        .split(Regex("\\s+"))
        .filter { it.isNotEmpty() }
        .take(2)
        .joinToString("") { it.first().uppercaseChar().toString() }
        .ifEmpty { "?" }
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(bg),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = initials,
                    color = fg,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = member.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
                Text(
                    text = strings.roleLabel(member.role),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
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
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.07f))
                    .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                MarkasIcon(
                    kind = MarkasIconKind.HASH,
                    tint = MaterialTheme.colorScheme.onBackground,
                    size = 22.dp
                )
            }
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
            Text(
                text = "›",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun CreateRoomCard(
    strings: Strings,
    busy: Boolean,
    onCreate: (String) -> Unit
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
                    onCreate(name)
                    name = ""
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
private fun ToolsComingSoonSection(strings: Strings) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TeamSectionTitle(strings.toolsAndPages)
        TeamMenuRow(
            icon = MarkasIconKind.BOX,
            title = strings.contentStock,
            subtitle = strings.comingSoon
        )
        TeamMenuRow(
            icon = MarkasIconKind.LIST,
            title = strings.skillList,
            subtitle = strings.comingSoon
        )
        TeamMenuRow(
            icon = MarkasIconKind.SWAP,
            title = strings.transferSkill,
            subtitle = strings.comingSoon
        )
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = strings.teamNote,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp)
            )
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
                .background(Color.White.copy(alpha = 0.06f))
                .border(1.dp, Color.White.copy(alpha = 0.20f), CircleShape)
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
            style = MaterialTheme.typography.headlineSmall.copy(letterSpacing = 4.sp),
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
        text = title.uppercase(),
        style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 2.sp),
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 10.dp, bottom = 2.dp)
    )
}

@Composable
private fun TeamMenuRow(
    icon: MarkasIconKind,
    title: String,
    subtitle: String
) {
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.07f))
                    .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                MarkasIcon(
                    kind = icon,
                    tint = MaterialTheme.colorScheme.onBackground,
                    size = 22.dp
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
            Text(
                text = "›",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
