package com.forgetless.ai.ui.screens.risk

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.forgetless.ai.domain.risk.RiskCategory
import com.forgetless.ai.domain.risk.RiskResult
import com.forgetless.ai.ui.HabitsViewModel
import com.forgetless.ai.ui.theme.RiskHigh
import com.forgetless.ai.ui.theme.RiskLow
import com.forgetless.ai.ui.theme.RiskModerate
import com.forgetless.ai.ui.theme.RiskVeryHigh

@Composable
fun RiskScreen(viewModel: HabitsViewModel) {
    val risks by viewModel.riskResults.collectAsState()

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text(
            "These are estimates based on your own history, not guarantees.",
            style = MaterialTheme.typography.bodyMedium
        )
        Spacer(Modifier.height(12.dp))

        if (risks.isEmpty()) {
            Text("No risk data yet — add a few habits and use the app for a few days.")
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(risks, key = { it.habitId }) { risk -> RiskCard(risk) }
            }
        }
    }
}

@Composable
private fun RiskCard(risk: RiskResult) {
    val color = when (risk.category) {
        RiskCategory.LOW -> RiskLow
        RiskCategory.MODERATE -> RiskModerate
        RiskCategory.HIGH -> RiskHigh
        RiskCategory.VERY_HIGH -> RiskVeryHigh
    }
    ElevatedCard(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(14.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Box(
                Modifier.size(48.dp).clip(CircleShape).background(color),
                contentAlignment = androidx.compose.ui.Alignment.Center
            ) {
                Text("${risk.score}", color = androidx.compose.ui.graphics.Color.White, style = MaterialTheme.typography.labelLarge)
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text(risk.habitName, style = MaterialTheme.typography.titleMedium)
                Text(risk.category.name.replace("_", " "), style = MaterialTheme.typography.bodyMedium)
                risk.reasons.forEach { reason ->
                    Text("• $reason", style = MaterialTheme.typography.bodyMedium)
                }
                if (risk.isLowConfidence) {
                    Text("Estimate based on limited data", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}
