package com.forgetless.ai.ui.screens.leaderboard

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.forgetless.ai.data.local.entity.EventType
import com.forgetless.ai.domain.gamification.LevelRules
import com.forgetless.ai.domain.gamification.LeagueRules
import com.forgetless.ai.ui.HabitsViewModel

@Composable
fun LeaderboardScreen(viewModel: HabitsViewModel) {
    val events by viewModel.allEvents.collectAsState()
    val xp = events.count { it.type == EventType.REMEMBERED } * 10
    val level = LevelRules.levelFor(xp)
    val league = LeagueRules.progressFor(xp)
    LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            Text("Memory League 🏆", style = MaterialTheme.typography.headlineMedium)
            Text("Your progress is based on real remembered actions, not fake global rankings.", style = MaterialTheme.typography.bodyMedium)
        }
        item {
            ElevatedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp)) {
                    Text("${league.league.emoji} ${league.league.displayName} League", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(8.dp))
                    Text("Level ${level.level}", style = MaterialTheme.typography.titleMedium)
                    Text("$xp XP", style = MaterialTheme.typography.headlineMedium)
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(progress = { level.progress }, modifier = Modifier.fillMaxWidth())
                    Text("${level.xpIntoLevel} / ${level.xpForThisLevel} XP this level", style = MaterialTheme.typography.bodySmall)
                    league.next?.let { Text("${league.xpToNext} XP to ${it.emoji} ${it.displayName}") }
                }
            }
        }
        item { Text("XP table ⚡", style = MaterialTheme.typography.titleLarge) }
        item {
            ElevatedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text("Remembered scheduled item", style = MaterialTheme.typography.bodyLarge)
                    Text("+10 XP", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    Text("""3-day streak bonus: +15 XP
7-day streak bonus: +40 XP
14-day streak bonus: +80 XP
30-day streak bonus: +150 XP""", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        item { Text("Leagues", style = MaterialTheme.typography.titleLarge) }
        item { Text("""🥉 Bronze  •  0 XP
🥈 Silver  •  500 XP
🥇 Gold  •  1,500 XP
💠 Platinum  •  3,500 XP
💎 Diamond  •  7,000 XP
👑 Master  •  12,000 XP""", style = MaterialTheme.typography.bodyLarge) }
    }
}
