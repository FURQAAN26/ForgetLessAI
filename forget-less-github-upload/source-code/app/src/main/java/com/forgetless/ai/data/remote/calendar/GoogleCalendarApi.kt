package com.forgetless.ai.data.remote.calendar

import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Query

data class GoogleCalendarEventsResponse(
    val items: List<GoogleCalendarEventDto>?
)

data class GoogleCalendarEventDto(
    val id: String?,
    val summary: String?,
    val description: String?,
    val location: String?,
    val status: String?,
    val start: GoogleCalendarDateTimeDto?,
    val end: GoogleCalendarDateTimeDto?
)

data class GoogleCalendarDateTimeDto(
    val dateTime: String?,
    val date: String?
)

interface GoogleCalendarApi {
    @GET("calendar/v3/calendars/primary/events")
    suspend fun listUpcomingEvents(
        @Header("Authorization") bearerAuth: String,
        @Query("timeMin") timeMinIso: String,
        @Query("timeMax") timeMaxIso: String,
        @Query("singleEvents") singleEvents: Boolean = true,
        @Query("orderBy") orderBy: String = "startTime",
        @Query("maxResults") maxResults: Int = 50
    ): Response<GoogleCalendarEventsResponse>
}
