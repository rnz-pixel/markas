package com.markas.app.ui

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
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.markas.app.data.AppInfo
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File
import com.markas.app.data.AppSettings
import com.markas.app.data.LatestRelease
import com.markas.app.data.UpdateChecker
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
                val options = listOf(
                    "aurora" to strings.wallpaperAurora,
                    "sunset" to strings.wallpaperSunset,
                    "ocean" to strings.wallpaperOcean,
                    "emerald" to strings.wallpaperEmerald,
                    "rose" to strings.wallpaperRose,
                    "mono" to strings.wallpaperMono
                )
                // Unknown or missing keys render as aurora, so mark that one.
                val current = settings.wallpaper.takeIf { it in MarkasThemeKeys }
                    ?: MarkasThemeKeys.first()
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (row in options.chunked(3)) {
                        Row(modifier = Modifier.fillMaxWidth()) {
                            for ((key, label) in row) {
                                WallpaperDot(
                                    colors = themeSwatch(key),
                                    label = label,
                                    selected = current == key,
                                    onClick = {
                                        onSettingsChange(settings.copy(wallpaper = key))
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            SettingsCard(title = strings.proxyGlobal) {
                var proxy by androidx.compose.runtime.remember(settings.globalProxy) {
                    androidx.compose.runtime.mutableStateOf(settings.globalProxy)
                }
                val valid = com.markas.app.data.ProxyManager.isValid(proxy)
                OutlinedTextField(
                    value = proxy,
                    onValueChange = { proxy = it },
                    placeholder = { Text(strings.proxyHint) },
                    leadingIcon = {
                        MarkasIcon(
                            kind = MarkasIconKind.GLOBE,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            size = 20.dp
                        )
                    },
                    supportingText = { if (!valid) Text(strings.proxyInvalid) },
                    isError = !valid,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        onSettingsChange(settings.copy(globalProxy = proxy.trim()))
                    },
                    enabled = valid && proxy.trim() != settings.globalProxy,
                    modifier = Modifier.padding(top = 8.dp)
                ) { Text(strings.save, fontWeight = FontWeight.Bold) }
            }
        }

        item {
            // 1 - 3 - 5 - unlimited (stored as 0).
            val stops = listOf(1, 3, 5, 0)
            val current = if (settings.warmWebViews in stops) settings.warmWebViews else 3
            SettingsCard(
                title = strings.warmWebViews,
                trailing = {
                    Text(
                        text = when (current) {
                            0 -> strings.unlimited
                            1 -> strings.slotOne
                            else -> String.format(strings.slotMany, current)
                        },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(MarkasGradient)
                            .padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }
            ) {
                Text(
                    text = strings.warmWebViewsDesc,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 12.dp)
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    for (count in stops) {
                        val selected = count == current
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .then(
                                    if (selected) Modifier.background(MarkasGradient)
                                    else Modifier
                                )
                                .clickable {
                                    if (!selected) {
                                        onSettingsChange(settings.copy(warmWebViews = count))
                                    }
                                }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (count == 0) "∞" else count.toString(),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                color = if (selected) Color.White
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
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
            SettingsCard(title = strings.networkTitle) {
                val context = androidx.compose.ui.platform.LocalContext.current
                val scope = androidx.compose.runtime.rememberCoroutineScope()
                var checking by androidx.compose.runtime.remember {
                    androidx.compose.runtime.mutableStateOf(false)
                }
                var info by androidx.compose.runtime.remember {
                    androidx.compose.runtime.mutableStateOf<com.markas.app.data.IpInfo?>(null)
                }
                var failed by androidx.compose.runtime.remember {
                    androidx.compose.runtime.mutableStateOf(false)
                }
                val vpnActive = com.markas.app.data.IpChecker.isVpnActive(context)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconTile(MarkasIconKind.GLOBE, size = 40.dp, gradient = vpnActive)
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = if (vpnActive) strings.vpnOn else strings.vpnOff,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (vpnActive) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
                info?.let { ip ->
                    Text(
                        text = ip.ip,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                    Text(
                        text = listOf(ip.city, ip.country, ip.isp)
                            .filter { it.isNotBlank() }
                            .joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (failed) {
                    Text(
                        text = strings.ipFailed,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 10.dp)
                ) {
                    Button(
                        onClick = {
                            scope.launch {
                                checking = true
                                failed = false
                                val result = com.markas.app.data.IpChecker
                                    .fetch(context, settings.globalProxy)
                                if (result == null) failed = true else info = result
                                checking = false
                            }
                        },
                        enabled = !checking
                    ) {
                        Text(
                            if (checking) strings.checkingIp else strings.checkIp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    TextButton(onClick = {
                        context.startActivity(
                            Intent(Settings.ACTION_VPN_SETTINGS)
                        )
                    }) { Text(strings.openVpnSettings) }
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
private fun SettingsCard(
    title: String,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit
) {
    GlassCard(
                modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(animationSpec = MarkasMotion.morphSize)
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = LocalMarkasAccent.current.heading,
                    modifier = Modifier.weight(1f)
                )
                trailing?.invoke()
            }
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}


@Composable
private fun WallpaperDot(
    colors: List<Color>,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable { onClick() }
            .padding(horizontal = 6.dp, vertical = 4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .border(
                    2.dp,
                    if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                    CircleShape
                )
                .padding(5.dp)
                .clip(CircleShape)
                .background(Brush.linearGradient(colors)),
            contentAlignment = Alignment.Center
        ) {
            if (selected) {
                Text(text = "✓", color = Color.White, fontWeight = FontWeight.Bold)
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) MaterialTheme.colorScheme.onSurface
            else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp)
        )
    }
}

@Composable
private fun UpdateCheck(strings: Strings) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var checking by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<LatestRelease?>(null) }
    var failed by remember { mutableStateOf(false) }
    var downloading by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0f) }
    var downloaded by remember { mutableStateOf<File?>(null) }
    var downloadFailed by remember { mutableStateOf(false) }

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
                if (latest.apkUrl != null) {
                    val ready = downloaded
                    Button(
                        onClick = {
                            if (ready != null) {
                                installApk(context, ready)
                            } else {
                                scope.launch {
                                    downloading = true
                                    downloadFailed = false
                                    progress = 0f
                                    val file = UpdateChecker.downloadApk(
                                        context, latest
                                    ) { progress = it }
                                    if (file == null) {
                                        downloadFailed = true
                                    } else {
                                        downloaded = file
                                        installApk(context, file)
                                    }
                                    downloading = false
                                }
                            }
                        },
                        enabled = !downloading,
                        modifier = Modifier.padding(top = 8.dp)
                    ) {
                        Text(
                            text = when {
                                downloading -> String.format(
                                    strings.downloadingUpdate,
                                    (progress * 100).toInt()
                                )
                                ready != null -> strings.installUpdate
                                else -> strings.downloadUpdate
                            },
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (downloadFailed) {
                        Text(
                            text = strings.updateDownloadFailed,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                }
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


private fun installApk(context: android.content.Context, file: File) {
    if (!context.packageManager.canRequestPackageInstalls()) {
        context.startActivity(
            Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:" + context.packageName)
            )
        )
        return
    }
    val uri = FileProvider.getUriForFile(
        context,
        context.packageName + ".fileprovider",
        file
    )
    context.startActivity(
        Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    )
}
