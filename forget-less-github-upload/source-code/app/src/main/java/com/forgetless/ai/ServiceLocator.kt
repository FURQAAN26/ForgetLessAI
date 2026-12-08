package com.forgetless.ai

import android.content.Context
import android.content.pm.PackageManager
import com.forgetless.ai.data.local.ForgetLessDatabase
import com.forgetless.ai.data.remote.calendar.GoogleCalendarSyncService
import com.forgetless.ai.data.remote.firebase.FirestoreSyncService
import com.forgetless.ai.data.remote.route.RouteRepository
import com.forgetless.ai.data.remote.weather.WeatherRepository
import com.forgetless.ai.data.repository.CalendarRepository
import com.forgetless.ai.data.repository.DataManagementRepository
import com.forgetless.ai.data.repository.HabitRepository
import com.forgetless.ai.data.repository.SettingsRepository
import com.forgetless.ai.domain.export.CsvExporter
import com.forgetless.ai.domain.risk.ForgettingPredictor
import com.forgetless.ai.domain.risk.HistoricalRiskPredictor
import com.forgetless.ai.domain.risk.RiskEngine

/**
 * A small hand-written dependency container. We deliberately avoid Hilt/Dagger here
 * since this is a learning project — this makes it obvious where every object comes from.
 */
class ServiceLocator(context: Context) {
    private val appContext = context.applicationContext
    private val database by lazy { ForgetLessDatabase.getInstance(appContext) }

    val syncService by lazy { FirestoreSyncService(database.habitDao()) }

    val habitRepository by lazy {
        HabitRepository(
            database.habitDao(),
            database.habitEventDao(),
            syncService,
            database.subtaskDao(),
            database.forgettingLogDao()
        )
    }

    val destinationDao by lazy { database.savedDestinationDao() }
    val habitEventDao by lazy { database.habitEventDao() }
    val subtaskDao by lazy { database.subtaskDao() }
    val focusSessionDao by lazy { database.focusSessionDao() }
    val savedRouteDao by lazy { database.savedRouteDao() }
    val timetableDao by lazy { database.timetableDao() }
    val forgettingLogDao by lazy { database.forgettingLogDao() }

    val weatherRepository by lazy { WeatherRepository() }

    val riskEngine by lazy { RiskEngine() }

    val forgettingPredictor: ForgettingPredictor by lazy { HistoricalRiskPredictor() }

    val settingsRepository by lazy { SettingsRepository(appContext) }

    val calendarRepository by lazy { CalendarRepository(appContext) }

    val googleCalendarSyncService by lazy {
        GoogleCalendarSyncService(appContext, database.habitDao(), settingsRepository)
    }

    val csvExporter by lazy { CsvExporter(appContext) }

    val dataManagementRepository by lazy {
        DataManagementRepository(
            appContext, database.habitDao(), database.habitEventDao(),
            database.savedDestinationDao(), settingsRepository, syncService, database.subtaskDao(),
            database.focusSessionDao(), database.savedRouteDao(), database.timetableDao(),
            database.forgettingLogDao()
        )
    }

    /** Reads the same key you added to local.properties (see README Step 5), which the
     *  Gradle build already injects into the manifest's <meta-data> tag for the Maps SDK. */
    val mapsApiKey: String by lazy {
        try {
            val appInfo = appContext.packageManager.getApplicationInfo(appContext.packageName, PackageManager.GET_META_DATA)
            appInfo.metaData?.getString("com.google.android.geo.API_KEY") ?: ""
        } catch (e: Exception) {
            ""
        }
    }

    val routeRepository by lazy { RouteRepository(mapsApiKey) }

    companion object {
        @Volatile private var INSTANCE: ServiceLocator? = null
        fun getInstance(context: Context): ServiceLocator =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: ServiceLocator(context).also { INSTANCE = it }
            }
    }
}
