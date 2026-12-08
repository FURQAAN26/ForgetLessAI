package com.forgetless.ai.domain.location

import com.forgetless.ai.data.local.dao.SavedRouteDao
import com.forgetless.ai.data.local.entity.SavedRouteEntity
import com.google.android.gms.maps.model.LatLng

data class RouteLiveEvaluation(
    val route: SavedRouteEntity,
    val liveDurationMins: Int,
    val normalDurationMins: Int,
    val points: List<LatLng> = emptyList()
)

data class CommuteAdvice(
    val hasHeavyTrafficOnPrimary: Boolean,
    val primaryRoute: SavedRouteEntity,
    val recommendedRoute: SavedRouteEntity,
    val savedMinutes: Int,
    val rainExpected: Boolean,
    val maxRainProbability: Int,
    val notificationTitle: String?,
    val notificationBody: String?
)

/**
 * Pure-Kotlin traffic + weather commute evaluator and route ranker.
 */
object CommuteDecisionEngine {

    private const val TRAFFIC_DELAY_THRESHOLD_MINS = 5
    private const val RAIN_THRESHOLD_PERCENT = 40

    fun evaluate(
        evaluations: List<RouteLiveEvaluation>,
        originRainProb: Int,
        destRainProb: Int
    ): CommuteAdvice? {
        if (evaluations.isEmpty()) return null
        val sortedByRank = evaluations.sortedBy { it.route.rankOrder }
        val primary = sortedByRank.first()
        val fastest = evaluations.minByOrNull { it.liveDurationMins } ?: primary
        val savedMins = (primary.liveDurationMins - fastest.liveDurationMins).coerceAtLeast(0)
        val delayedVsNormal = primary.liveDurationMins - primary.normalDurationMins
        val heavyTraffic = fastest.route.id != primary.route.id &&
            (savedMins >= TRAFFIC_DELAY_THRESHOLD_MINS || delayedVsNormal >= TRAFFIC_DELAY_THRESHOLD_MINS)

        val maxRain = maxOf(originRainProb, destRainProb)
        val rainExpected = maxRain > RAIN_THRESHOLD_PERCENT

        val trafficMessage = when {
            heavyTraffic -> "Heavy traffic on ${primary.route.routeLabel}. Take ${fastest.route.routeLabel} instead — saves $savedMins mins."
            delayedVsNormal >= TRAFFIC_DELAY_THRESHOLD_MINS -> "${primary.route.routeLabel} is running $delayedVsNormal mins slower than usual (${primary.liveDurationMins} min ETA)."
            else -> null
        }

        val weatherMessage = if (rainExpected) {
            "Rain expected later ($maxRain%) — carry a raincoat or umbrella."
        } else null

        val combinedBody = listOfNotNull(trafficMessage, weatherMessage).joinToString(" ").ifBlank { null }
        val title = when {
            heavyTraffic -> "Commute Detour Recommended"
            trafficMessage != null -> "Traffic Heads-Up"
            rainExpected -> "Rain Advisory Before Leaving"
            else -> null
        }

        return CommuteAdvice(
            hasHeavyTrafficOnPrimary = heavyTraffic || delayedVsNormal >= TRAFFIC_DELAY_THRESHOLD_MINS,
            primaryRoute = primary.route,
            recommendedRoute = fastest.route,
            savedMinutes = savedMins,
            rainExpected = rainExpected,
            maxRainProbability = maxRain,
            notificationTitle = title,
            notificationBody = combinedBody
        )
    }
}

object CommuteRouteLearner {
    suspend fun recordTripAndRank(
        dao: SavedRouteDao,
        destinationName: String,
        routeLabel: String,
        destLat: Double,
        destLng: Double,
        durationMins: Int,
        waypointLat: Double? = null,
        waypointLng: Double? = null,
        encodedPolyline: String = ""
    ) {
        val existing = dao.getTopRoutesForDestination(destinationName)
            .firstOrNull { it.routeLabel.equals(routeLabel, ignoreCase = true) }
        val now = System.currentTimeMillis()
        if (existing != null) {
            val newCount = existing.usageCount + 1
            val newAvg = ((existing.avgDurationMins * existing.usageCount) + durationMins) / newCount
            dao.upsert(
                existing.copy(
                    usageCount = newCount,
                    avgDurationMins = newAvg.coerceAtLeast(1),
                    encodedPolyline = encodedPolyline.ifBlank { existing.encodedPolyline },
                    lastUsedEpochMillis = now
                )
            )
        } else {
            val nextRank = (dao.getTopRoutesForDestination(destinationName).size + 1).coerceAtMost(3)
            dao.upsert(
                SavedRouteEntity(
                    destinationName = destinationName,
                    routeLabel = routeLabel,
                    encodedPolyline = encodedPolyline,
                    waypointLat = waypointLat,
                    waypointLng = waypointLng,
                    destLat = destLat,
                    destLng = destLng,
                    usageCount = 1,
                    avgDurationMins = durationMins.coerceAtLeast(1),
                    rankOrder = nextRank,
                    lastUsedEpochMillis = now
                )
            )
        }
        rebalanceRanks(dao, destinationName)
    }

    suspend fun rebalanceRanks(dao: SavedRouteDao, destinationName: String) {
        val routes = dao.getAllOnce()
            .filter { it.destinationName.equals(destinationName, ignoreCase = true) }
            .sortedWith(compareByDescending<SavedRouteEntity> { it.usageCount }.thenBy { it.avgDurationMins })
        routes.forEachIndexed { idx, r ->
            if (r.rankOrder != idx + 1) {
                dao.upsert(r.copy(rankOrder = idx + 1))
            }
        }
    }
}
