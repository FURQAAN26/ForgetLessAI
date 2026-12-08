package com.forgetless.ai

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.forgetless.ai.ui.FocusPhase
import com.forgetless.ai.ui.FocusViewModel
import com.forgetless.ai.ui.HabitsViewModel
import com.forgetless.ai.ui.SettingsViewModel
import com.forgetless.ai.ui.navigation.Screen
import com.forgetless.ai.ui.navigation.bottomNavScreens
import com.forgetless.ai.ui.navigation.primaryBottomNavScreens
import com.forgetless.ai.ui.screens.checklist.ChecklistScreen
import com.forgetless.ai.ui.screens.focus.FocusScreen
import com.forgetless.ai.ui.screens.habits.HabitsScreen
import com.forgetless.ai.ui.screens.home.HomeScreen
import com.forgetless.ai.ui.screens.onboarding.OnboardingScreen
import com.forgetless.ai.domain.auth.FacebookAuthBridge
import com.forgetless.ai.ui.screens.leaderboard.LeaderboardScreen
import com.forgetless.ai.ui.screens.locationweather.LocationWeatherScreen
import com.forgetless.ai.ui.screens.more.MoreScreen
import com.forgetless.ai.ui.screens.risk.RiskScreen
import com.forgetless.ai.ui.screens.route.RouteScreen
import com.forgetless.ai.ui.RouteViewModel
import com.forgetless.ai.ui.TimetableViewModel
import com.forgetless.ai.ui.screens.settings.SettingsScreen
import com.forgetless.ai.ui.screens.stats.StatsScreen
import com.forgetless.ai.ui.screens.timetable.TimetableScreen
import com.forgetless.ai.ui.theme.ForgetLessTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private var permissionGrantTick by mutableIntStateOf(0)

    private val requestPermissions = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results.values.any { it }) {
            permissionGrantTick++
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: android.content.Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        FacebookAuthBridge.callbackManager.onActivityResult(requestCode, resultCode, data)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        requestStartupPermissions()

        setContent {
            val settingsViewModel: SettingsViewModel = viewModel()
            val theme by settingsViewModel.themePreference.collectAsState()

            ForgetLessTheme(themePreference = theme, dynamicColor = false) {
                val onboardingComplete by settingsViewModel.onboardingComplete.collectAsState()
                if (onboardingComplete) {
                    AppScaffold(permissionGrantTick = permissionGrantTick)
                } else {
                    OnboardingScreen(settingsViewModel)
                }
            }
        }
    }

    private fun requestStartupPermissions() {
        val desired = buildList {
            if (Build.VERSION.SDK_INT >= 33) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
            add(Manifest.permission.READ_CALENDAR)
            add(Manifest.permission.WRITE_CALENDAR)
            add(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= 29) {
                add(Manifest.permission.ACTIVITY_RECOGNITION)
            }
        }
        val missing = desired.filter { perm ->
            ContextCompat.checkSelfPermission(this, perm) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isNotEmpty()) {
            requestPermissions.launch(missing.toTypedArray())
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppScaffold(permissionGrantTick: Int) {
    val navController = rememberNavController()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    val habitsViewModel: HabitsViewModel = viewModel()
    val settingsViewModel: SettingsViewModel = viewModel()
    val routeViewModel: RouteViewModel = viewModel()
    val focusViewModel: FocusViewModel = viewModel()
    val timetableViewModel: TimetableViewModel = viewModel()

    LaunchedEffect(permissionGrantTick) {
        if (permissionGrantTick > 0) {
            habitsViewModel.refreshLocationAndWeather()
            habitsViewModel.refreshCalendarEvents()
            habitsViewModel.refreshGeofences()
            routeViewModel.loadCurrentLocation()
        }
    }
    val focusState by focusViewModel.uiState.collectAsState()
    val isDistractionFree = currentRoute == Screen.Focus.route &&
        focusState.distractionFree &&
        (focusState.phase == FocusPhase.FOCUS || focusState.phase == FocusPhase.BREAK)

    val navigateTo: (Screen) -> Unit = { screen ->
        navController.navigate(screen.route) {
            popUpTo(navController.graph.startDestinationId) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    val currentTitle = (bottomNavScreens + Screen.More).find { it.route == currentRoute }?.label ?: "ForgetLess AI"

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = !isDistractionFree,
        drawerContent = {
            ModalDrawerSheet {
                Spacer(Modifier.height(16.dp))
                Text("ForgetLess AI", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 24.dp))
                Spacer(Modifier.height(12.dp))
                bottomNavScreens.forEach { screen ->
                    NavigationDrawerItem(
                        label = { Text(screen.label) },
                        icon = { Icon(screen.icon, contentDescription = screen.label) },
                        selected = currentRoute == screen.route,
                        onClick = {
                            scope.launch { drawerState.close() }
                            navigateTo(screen)
                        },
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )
                }
            }
        }
    ) {
        Scaffold(
            topBar = {
                if (!isDistractionFree) {
                    TopAppBar(
                        title = { Text(currentTitle) },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.background
                        ),
                        navigationIcon = {
                            IconButton(onClick = { scope.launch { drawerState.open() } }) {
                                Icon(Icons.Filled.Menu, contentDescription = "Menu")
                            }
                        }
                    )
                }
            },
            bottomBar = {
                if (!isDistractionFree) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 4.dp
                    ) {
                        val moreRoutes = setOf(
                            Screen.More.route,
                            Screen.Timetable.route,
                            Screen.Checklist.route,
                            Screen.Stats.route,
                            Screen.LocationWeather.route,
                            Screen.Route.route,
                            Screen.Leaderboard.route,
                            Screen.Settings.route
                        )
                        primaryBottomNavScreens.forEach { screen ->
                            val isSelected = if (screen == Screen.More) {
                                currentRoute in moreRoutes
                            } else {
                                currentRoute == screen.route
                            }
                            NavigationBarItem(
                                selected = isSelected,
                                onClick = { navigateTo(screen) },
                                icon = { Icon(screen.icon, contentDescription = screen.label) },
                                label = { Text(screen.label) }
                            )
                        }
                    }
                }
            }
        ) { padding ->
            NavHost(
                navController = navController,
                startDestination = Screen.Home.route,
                modifier = Modifier.padding(padding),
                enterTransition = { fadeIn(animationSpec = tween(180)) },
                exitTransition = { fadeOut(animationSpec = tween(140)) }
            ) {
                composable(Screen.Home.route) { HomeScreen(habitsViewModel, settingsViewModel) }
                composable(Screen.Habits.route) { HabitsScreen(habitsViewModel) }
                composable(Screen.Focus.route) { FocusScreen(focusViewModel) }
                composable(Screen.Timetable.route) { TimetableScreen(timetableViewModel) }
                composable(Screen.Checklist.route) { ChecklistScreen(habitsViewModel) }
                composable(Screen.Risk.route) { RiskScreen(habitsViewModel) }
                composable(Screen.Stats.route) { StatsScreen(habitsViewModel) }
                composable(Screen.LocationWeather.route) { LocationWeatherScreen(habitsViewModel) }
                composable(Screen.Route.route) { RouteScreen(routeViewModel) }
                composable(Screen.Leaderboard.route) { LeaderboardScreen(habitsViewModel) }
                composable(Screen.Settings.route) { SettingsScreen(settingsViewModel) }
                composable(Screen.More.route) { MoreScreen(onNavigate = navigateTo) }
            }
        }
    }
}
