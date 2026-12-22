package id.mamin.markas.ui

import androidx.compose.animation.animateContentSize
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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import id.mamin.markas.data.AppInfo
import android.content.Intent
import android.net.Uri
import id.mamin.markas.data.AppSettings
import id.mamin.markas.data.LatestRelease
import id.mamin.markas.data.UpdateChecker
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    settings: AppSettings,
    strings: Strings,
    onSettingsChange: (AppSettings) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ScreenHeader(title = strings.tabSettings, subtitle = strings.tagline)
        }

        item {
            SettingsCard(title = strings.language) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SelectChip(
                        label = "Indonesia",
                        selected = settings.language == "id",
                        onClick = { onSettingsChange(settings.copy(language = "id")) }
                    )
                    SelectChip(
                        label = "English",
                        selected = settings.language == "en",
                        onClick = { onSettingsChange(settings.copy(language = "en")) }
                    )
                }
            }
        }

        item {
            SettingsCard(title = strings.theme) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SelectChip(
                        label = strings.themeDark,
                        selected = settings.theme == "dark",
                        onClick = { onSettingsChange(settings.copy(theme = "dark")) }
                    )
                    SelectChip(
                        label = strings.themeLight,
                        selected = settings.theme == "light",
                        onClick = { onSettingsChange(settings.copy(theme = "light")) }
                    )
                    SelectChip(
                        label = strings.themeSystem,
                        selected = settings.theme == "system",
                        onClick = { onSettingsChange(settings.copy(theme = "system")) }
                    )
                }
            }
        }

        item {
            SettingsCard(title = strings.wallpaper) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SelectChip(
                        label = strings.wallpaperAurora,
                        selected = settings.wallpaper == "aurora",
                        onClick = { onSettingsChange(settings.copy(wallpaper = "aurora")) }
                    )
                    SelectChip(
                        label = strings.wallpaperSunset,
                        selected = settings.wallpaper == "sunset",
                        onClick = { onSettingsChange(settings.copy(wallpaper = "sunset")) }
                    )
                    SelectChip(
                        label = strings.wallpaperOcean,
                        selected = settings.wallpaper == "ocean",
                        onClick = { onSettingsChange(settings.copy(wallpaper = "ocean")) }
                    )
                    SelectChip(
                        label = strings.wallpaperMono,
                        selected = settings.wallpaper == "mono",
                        onClick = { onSettingsChange(settings.copy(wallpaper = "mono")) }
                    )
                }
            }
        }

        item {
            GlassCard(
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
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = strings.keepAliveDesc,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Switch(
                        checked = settings.keepAlive,
                        onCheckedChange = {
                            onSettingsChange(settings.copy(keepAlive = it))
                        }
                    )
                }
            }
        }

        item {
            SettingsCard(title = strings.about) {
                Text(
                    text = "Markas",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = String.format(strings.version, AppInfo.VERSION_NAME),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.secondary
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = strings.aboutBody,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = strings.noAutoApproveNote,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.secondary
                )
                Spacer(Modifier.height(14.dp))
                UpdateCheck(strings = strings)
            }
        }
    }
}

@Composable
private fun SettingsCard(title: String, content: @Composable () -> Unit) {
    GlassCard(
                modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(animationSpec = MarkasMotion.morphSize)
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}


@Composable
private fun UpdateCheck(strings: Strings) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var checking by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<LatestRelease?>(null) }
    var failed by remember { mutableStateOf(false) }

    Column {
        Button(
            onClick = {
                scope.launch {
                    checking = true
                    failed = false
                    val latest = UpdateChecker.check()
                    if (latest == null) failed = true else result = latest
                    checking = false
                }
            },
            enabled = !checking
        ) {
            if (checking) {
                CircularProgressIndicator(
                    modifier = Modifier.width(16.dp).height(16.dp),
                    color = MaterialTheme.colorScheme.onPrimary
                )
                Spacer(Modifier.width(8.dp))
            }
            Text(
                text = if (checking) strings.updateChecking else strings.checkUpdate,
                fontWeight = FontWeight.Bold
            )
        }
        val latest = result
        when {
            failed -> Text(
                text = strings.updateFailed,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = 8.dp)
            )
            latest != null && latest.isNewer -> {
                Text(
                    text = String.format(strings.updateAvailable, latest.tagName),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 8.dp)
                )
                TextButton(
                    onClick = {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse(latest.htmlUrl))
                        )
                    }
                ) {
                    Text(strings.openRelease, fontWeight = FontWeight.Bold)
                }
            }
            latest != null -> Text(
                text = String.format(strings.updateLatest, latest.tagName),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
    }
}
