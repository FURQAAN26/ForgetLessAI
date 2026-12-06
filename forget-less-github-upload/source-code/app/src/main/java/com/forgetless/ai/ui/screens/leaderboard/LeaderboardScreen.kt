package com.forgetless.ai.ui.screens.leaderboard

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.forgetless.ai.data.local.entity.EventType
import com.forgetless.ai.domain.gamification.League
import com.forgetless.ai.domain.gamification.LeagueRules
import com.forgetless.ai.domain.gamification.LevelRules
import com.forgetless.ai.ui.HabitsViewModel
import com.forgetless.ai.ui.components.FuturisticCard
import com.forgetless.ai.ui.components.SectionHeader
import com.forgetless.ai.ui.components.StatusPill

@Composable
fun LeaderboardScreen(viewModel: HabitsViewModel) {
    val events by viewModel.allEvents.collectAsState()
    val focusXp by viewModel.focusXp.collectAsState()
    val xp = events.count { it.type == EventType.REMEMBERED } * 10 + focusXp
    val level = LevelRules.levelFor(xp)
    val league = LeagueRules.progressFor(xp)
    val animatedLevelProgress by animateFloatAsState(
        targetValue = level.progress,
        animationSpec = tween(durationMillis = 600),
        label = "leagueXp"
    )

    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 16.dp),
        contentPadding = PaddingValues(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionHeader(
                title = "Memory League",
                subtitle = "Progress earned from real remembered actions"
            )
        }
        item {
            FuturisticCard(accentColor = MaterialTheme.colorScheme.primary) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "${league.league.emoji} ${league.league.displayName} League",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    StatusPill("Level ${level.level}", MaterialTheme.colorScheme.primary)
                }
                Spacer(Modifier.height(10.dp))
                Text("$xp XP", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { animatedLevelProgress },
                    modifier = Modifier.fillMaxWidth().height(7.dp)
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "${level.xpIntoLevel} / ${level.xpForThisLevel} XP this level",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                league.next?.let {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "${league.xpToNext} XP to ${it.emoji} ${it.displayName}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            }
        }
        item { SectionHeader(title = "XP Breakdown") }
        item {
            FuturisticCard {
                XpRow("Remembered scheduled item", "+10 XP")
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                XpRow("Completed Focus session (5+ min)", "+2 XP/min +5 bonus")
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                XpRow("3-day streak milestone", "+15 XP")
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                XpRow("7-day streak milestone", "+40 XP")
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                XpRow("14-day streak milestone", "+80 XP")
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                XpRow("30-day streak milestone", "+150 XP")
            }
        }
        item { SectionHeader(title = "League Tiers") }
        items(League.values().toList(), key = { it.name }) { tier ->
            val isCurrent = tier == league.league
            FuturisticCard(
                accentColor = if (isCurrent) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outlineVariant
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("${tier.emoji} ${tier.displayName}", style = MaterialTheme.typography.titleMedium)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (isCurrent) StatusPill("Current", MaterialTheme.colorScheme.secondary)
                        Text(
                            "${tier.minXp} XP",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun XpRow(label: String, amount: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Text(amount, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
    }
}
