package com.forgetless.ai.ui.screens.risk

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.forgetless.ai.domain.risk.RiskCategory
import com.forgetless.ai.domain.risk.RiskResult
import com.forgetless.ai.ui.HabitsViewModel
import com.forgetless.ai.ui.components.AnimatedScoreRing
import com.forgetless.ai.ui.components.FuturisticCard
import com.forgetless.ai.ui.components.SectionHeader
import com.forgetless.ai.ui.components.StatusPill
import com.forgetless.ai.ui.theme.RiskHigh
import com.forgetless.ai.ui.theme.RiskLow
import com.forgetless.ai.ui.theme.RiskModerate
import com.forgetless.ai.ui.theme.RiskVeryHigh

@Composable
fun RiskScreen(viewModel: HabitsViewModel) {
    val risks by viewModel.riskResults.collectAsState()
    val predictions by viewModel.behavioralPredictions.collectAsState()

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        SectionHeader(
            title = "AI Forgetting Risk",
            subtitle = "Explainable estimates + behavioral pattern predictor"
        )
        Spacer(Modifier.height(14.dp))

        if (risks.isEmpty()) {
            FuturisticCard {
                Text(
                    "No risk data yet — add habits and log a few days to build predictions.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(risks, key = { it.habitId }) { risk ->
                    RiskCard(risk, predictions[risk.habitId])
                }
            }
        }
    }
}

@Composable
private fun RiskCard(
    risk: RiskResult,
    prediction: com.forgetless.ai.domain.risk.PredictorOutput?
) {
    val color = when (risk.category) {
        RiskCategory.LOW -> RiskLow
        RiskCategory.MODERATE -> RiskModerate
        RiskCategory.HIGH -> RiskHigh
        RiskCategory.VERY_HIGH -> RiskVeryHigh
    }
    FuturisticCard(accentColor = color.copy(alpha = 0.6f)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            AnimatedScoreRing(
                progress = risk.score / 100f,
                centerText = "${risk.score}",
                color = color,
                size = 56.dp
            )
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(risk.habitName, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    StatusPill(risk.category.name.replace("_", " "), color)
                }
                Spacer(Modifier.height(6.dp))
                risk.reasons.forEach { reason ->
                    Text(
                        "• $reason",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (risk.suggestedAction.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Suggestion: ${risk.suggestedAction}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
                if (prediction?.shouldEscalate == true && prediction.escalationWarning != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Escalated (${"%.2f".format(prediction.forgettingRiskScore)}): ${prediction.escalationWarning}",
                        style = MaterialTheme.typography.bodySmall,
                        color = RiskVeryHigh
                    )
                }
                if (risk.isLowConfidence) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Limited data — estimate sharpens over time",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
