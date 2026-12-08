package com.forgetless.ai.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.*
import androidx.compose.ui.graphics.vector.ImageVector

sealed class Screen(val route: String, val label: String, val icon: ImageVector) {
    object Home : Screen("home", "Home", Icons.Filled.Home)
    object Habits : Screen("habits", "Habits", Icons.AutoMirrored.Filled.List)
    object Focus : Screen("focus", "Focus", Icons.Filled.Timer)
    object Timetable : Screen("timetable", "Timetable", Icons.Filled.School)
    object Checklist : Screen("checklist", "Checklist", Icons.Filled.CheckCircle)
    object Risk : Screen("risk", "Risk", Icons.Filled.Warning)
    object Stats : Screen("stats", "Stats", Icons.Filled.Analytics)
    object LocationWeather : Screen("location_weather", "Location", Icons.Filled.Place)
    object Route : Screen("route", "Route", Icons.Filled.Directions)
    object Leaderboard : Screen("leaderboard", "Board", Icons.Filled.EmojiEvents)
    object Settings : Screen("settings", "Settings", Icons.Filled.Settings)
    object More : Screen("more", "More", Icons.Filled.Apps)
}

val primaryBottomNavScreens = listOf(
    Screen.Home, Screen.Habits, Screen.Focus, Screen.Risk, Screen.More
)

val bottomNavScreens = listOf(
    Screen.Home, Screen.Habits, Screen.Focus, Screen.Timetable, Screen.Checklist, Screen.Risk,
    Screen.Stats, Screen.LocationWeather, Screen.Route, Screen.Leaderboard, Screen.Settings
)
