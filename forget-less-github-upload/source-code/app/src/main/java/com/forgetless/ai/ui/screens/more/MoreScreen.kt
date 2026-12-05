package com.forgetless.ai.ui.screens.more

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.forgetless.ai.ui.components.FuturisticCard
import com.forgetless.ai.ui.components.HubTileCard
import com.forgetless.ai.ui.components.SectionHeader
import com.forgetless.ai.ui.components.StatusPill
import com.forgetless.ai.ui.navigation.Screen
import com.forgetless.ai.ui.theme.Amber40
import com.forgetless.ai.ui.theme.CyanAccent
import com.forgetless.ai.ui.theme.Indigo40
import com.forgetless.ai.ui.theme.Teal40

@Composable
fun MoreScreen(onNavigate: (Screen) -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionHeader(
                title = "Explore Workspace",
                subtitle = "Checklists, weather, routing, leagues, and app settings"
            )
        }

        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                HubTileCard(
                    title = "Checklist",
                    subtitle = "Destination packing lists",
                    icon = Icons.Filled.CheckCircle,
                    accent = Teal40,
                    onClick = { onNavigate(Screen.Checklist) },
                    modifier = Modifier.weight(1f)
                )
                HubTileCard(
                    title = "Weather & GPS",
                    subtitle = "Forecast & geofences",
                    icon = Icons.Filled.Place,
                    accent = CyanAccent,
                    onClick = { onNavigate(Screen.LocationWeather) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                HubTileCard(
                    title = "Route Map",
                    subtitle = "Directions to saved spots",
                    icon = Icons.Filled.Directions,
                    accent = Indigo40,
                    onClick = { onNavigate(Screen.Route) },
                    modifier = Modifier.weight(1f)
                )
                HubTileCard(
                    title = "Memory League",
                    subtitle = "XP, levels & rank tiers",
                    icon = Icons.Filled.EmojiEvents,
                    accent = Amber40,
                    onClick = { onNavigate(Screen.Leaderboard) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                HubTileCard(
                    title = "Settings",
                    subtitle = "Theme, voice, sync & export",
                    icon = Icons.Filled.Settings,
                    accent = MaterialTheme.colorScheme.primary,
                    onClick = { onNavigate(Screen.Settings) },
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.weight(1f))
            }
        }

        item {
            FuturisticCard(accentColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Focus Mode", style = MaterialTheme.typography.titleMedium)
                    StatusPill("Phase 4", MaterialTheme.colorScheme.primary)
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "Distraction-free focus timer, custom break sessions, task binding, and Focus XP are scheduled for Phase 4.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
