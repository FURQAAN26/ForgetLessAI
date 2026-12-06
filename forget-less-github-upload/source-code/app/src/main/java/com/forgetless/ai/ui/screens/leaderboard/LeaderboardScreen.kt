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
import com.forgetless.ai.domain.gamification.League
import com.forgetless.ai.ui.HabitsViewModel
import com.forgetless.ai.ui.components.FuturisticCard
import com.forgetless.ai.ui.components.SectionHeader
import com.forgetless.ai.ui.components.StatusPill
import com.forgetless.ai.ui.theme.Amber40
import com.forgetless.ai.ui.theme.CyanAccent
import com.forgetless.ai.ui.theme.RiskLow

@Composable
fun LeaderboardScreen(viewModel: HabitsViewModel) {
    val summary by viewModel.gamificationSummary.collectAsState()
    val xp = summary.totalXp
    val level = summary.levelInfo
    val league = summary.leagueProgress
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
                title = "Memory League & Achievements",
                subtitle = "Streaks, XP bonuses, and milestones earned from real activity"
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

        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FuturisticCard(modifier = Modifier.weight(1f), accentColor = Amber40.copy(alpha = 0.55f)) {
                    Text("${summary.currentStreak} days", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Amber40)
                    Text("Current Streak 🔥", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                FuturisticCard(modifier = Modifier.weight(1f), accentColor = CyanAccent.copy(alpha = 0.55f)) {
                    Text("${summary.bestStreak} days", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = CyanAccent)
                    Text("Best Streak", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        item {
            SectionHeader(
                title = "Achievements (${summary.unlockedCount}/${summary.achievements.size})",
                subtitle = "Unlocked automatically from streaks, focus, and consistency"
            )
        }
        items(summary.achievements, key = { it.id }) { badge ->
            FuturisticCard(
                accentColor = if (badge.unlocked) RiskLow.copy(alpha = 0.65f) else MaterialTheme.colorScheme.outlineVariant
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Text(badge.emoji, style = MaterialTheme.typography.titleLarge)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(badge.title, style = MaterialTheme.typography.titleMedium)
                            Text(
                                badge.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    StatusPill(
                        if (badge.unlocked) "Unlocked" else "Locked",
                        if (badge.unlocked) RiskLow else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item { SectionHeader(title = "XP Breakdown") }
        item {
            FuturisticCard {
                XpRow("Remembered scheduled item", "+10 XP")
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                XpRow("Answered via reminder / prepared early", "+5 XP each")
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                XpRow("Completed Focus session (5+ min)", "+2 XP/min +5 bonus")
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                XpRow("Streak milestones (3 / 7 / 14 / 30d)", "+15 / +40 / +80 / +150 XP")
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
