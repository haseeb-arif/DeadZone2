package com.deadzone

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.navigation.compose.*
import com.deadzone.ui.AppViewModel
import com.deadzone.ui.screens.*
import com.deadzone.ui.theme.DeadZoneTheme

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { DeadZoneTheme { App(vm) } }
    }
}

private data class Tab(val route: String, val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector)

private val tabs = listOf(
    Tab("home", "Map", Icons.Filled.Map),
    Tab("places", "Places", Icons.Filled.Place),
    Tab("report", "Report", Icons.Filled.Description),
    Tab("me", "Me", Icons.Filled.Person),
)

@Composable
private fun App(vm: AppViewModel) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("deadzone", android.content.Context.MODE_PRIVATE) }
    val start = remember { if (prefs.getBoolean("onboarded", false)) "home" else "welcome" }
    val nav = rememberNavController()
    val backEntry by nav.currentBackStackEntryAsState()
    val route = backEntry?.destination?.route
    val showBar = route in tabs.map { it.route }
    fun go(r: String) = nav.navigate(r) { launchSingleTop = true }
    fun tab(r: String) = nav.navigate(r) {
        popUpTo("home") { saveState = true }; launchSingleTop = true; restoreState = true
    }

    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(Unit) {
        vm.events.collect { e ->
            val res = snackbar.showSnackbar(e.message, e.actionLabel, duration = SnackbarDuration.Short)
            if (res == SnackbarResult.ActionPerformed) e.action?.invoke()
        }
    }

    Scaffold(snackbarHost = { SnackbarHost(snackbar) }, bottomBar = {
        if (showBar) NavigationBar {
            tabs.forEach { t ->
                NavigationBarItem(selected = route == t.route, onClick = { tab(t.route) },
                    icon = { Icon(t.icon, contentDescription = t.label) }, label = { Text(t.label) })
            }
        }
    }) { pad ->
        NavHost(nav, startDestination = start, modifier = Modifier.padding(pad)) {
            composable("welcome") {
                WelcomeScreen(
                    onStart = { go("permissions") },
                    onSkip = {
                        prefs.edit().putBoolean("onboarded", true).apply()
                        nav.navigate("home") { popUpTo("welcome") { inclusive = true } }
                    })
            }
            composable("permissions") {
                PermissionsScreen { prefs.edit().putBoolean("onboarded", true).apply(); nav.navigate("home") { popUpTo("welcome") { inclusive = true } } }
            }
            composable("home") { HomeScreen(vm, onTest = { go("testing") }, onAddPlace = { go("addPlace") }, onSpot = { go("spot") }) }
            composable("testing") {
                TestingScreen(vm,
                    onDone = { nav.navigate("result") { popUpTo("testing") { inclusive = true } } },
                    onFailed = { nav.navigate("error") { popUpTo("testing") { inclusive = true } } },
                    onCancel = { nav.popBackStack() })
            }
            composable("error") { ErrorScreen(vm, onRetry = { go("testing") }, onBack = { tab("home") }) }
            composable("result") {
                ResultScreen(vm, onWhy = { go("why") }, onRouter = { go("router") }, onHome = { vm.resetTest(); tab("home") })
            }
            composable("why") { WhyScreen(vm, onRouter = { go("router") }, onBack = { nav.popBackStack() }) }
            composable("router") { RouterScreen(vm, onBack = { nav.popBackStack() }) }
            composable("places") { PlacesScreen(vm, onAdd = { go("addPlace") }, onOpen = { tab("home") }) }
            composable("addPlace") { AddPlaceScreen(vm) { nav.popBackStack() } }
            composable("report") { ReportScreen(vm) }
            composable("me") { MeScreen(vm, { go("bestTime") }, { go("network") }, { go("shared") }, { go("walls") }, { go("walk") }, { go("sim") }, { go("settings") }, { go("health") }) }
            composable("health") { HealthScreen(vm) { nav.popBackStack() } }
            composable("settings") { SettingsScreen(vm) { nav.popBackStack() } }
            composable("spot") { SpotScreen(vm, onTest = { go("testing") }, onWhy = { go("why") }, onBack = { nav.popBackStack() }) }
            composable("walls") { WallsScreen(vm) { nav.popBackStack() } }
            composable("walk") { WalkScreen(vm) { nav.popBackStack() } }
            composable("sim") { SimHomeScreen(vm) { nav.popBackStack() } }
            composable("bestTime") { BestTimeScreen(vm) }
            composable("network") { NetworkCheckScreen(vm) { nav.popBackStack() } }
            composable("shared") { SharedScreen(vm) { nav.popBackStack() } }
        }
    }
}
