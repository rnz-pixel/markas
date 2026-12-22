package id.mamin.markas.ui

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Team menu layout. Backend is not running yet, so every row is honestly
 * labelled "coming soon" instead of pretending to work.
 */
@Composable
fun TeamScreen(
    strings: Strings,
    onBack: () -> Unit
) {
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

        item { TeamSectionTitle(strings.chatRooms) }
        for (division in 1..3) {
            item {
                TeamMenuRow(
                    icon = MarkasIconKind.HASH,
                    title = String.format(strings.division, division.toString()),
                    subtitle = strings.comingSoon
                )
            }
        }

        item { TeamSectionTitle(strings.toolsAndPages) }
        item {
            TeamMenuRow(
                icon = MarkasIconKind.SWAP,
                title = strings.transferSkill,
                subtitle = strings.comingSoon
            )
        }
        item {
            TeamMenuRow(
                icon = MarkasIconKind.BOX,
                title = strings.contentStock,
                subtitle = strings.comingSoon
            )
        }
        item {
            TeamMenuRow(
                icon = MarkasIconKind.LIST,
                title = strings.skillList,
                subtitle = strings.comingSoon
            )
        }
        item {
            TeamMenuRow(
                icon = MarkasIconKind.USERS,
                title = strings.members,
                subtitle = strings.comingSoon
            )
        }
        item {
            TeamMenuRow(
                icon = MarkasIconKind.GLOBE,
                title = strings.ecosystem,
                subtitle = strings.comingSoon
            )
        }

        item {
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
