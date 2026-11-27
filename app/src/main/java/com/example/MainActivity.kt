package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.data.firebase.authStateFlow
import com.example.di.AppContainer
import com.example.ui.navigation.TelehostRoute
import com.example.ui.screens.*
import com.example.ui.theme.TelehostTheme
import com.example.ui.viewmodel.AuthAndDashboardViewModel
import com.example.ui.viewmodel.BotsAndTerminalViewModel
import com.example.ui.viewmodel.CommunityAndAdminViewModel
import com.example.ui.viewmodel.OnboardingViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as TelehostApplication).container
        setContent {
            AppContent(container = container)
        }
    }
}

@Composable
fun AppContent(container: AppContainer) {
    val onboardingVm: OnboardingViewModel = viewModel(factory = container.onboardingViewModelFactory)
    val themePref by onboardingVm.themePreference.collectAsStateWithLifecycle()
    val onboardingAccepted by onboardingVm.onboardingAccepted.collectAsStateWithLifecycle()

    val currentUser by Firebase.auth.authStateFlow()
        .collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)

    TelehostTheme(themePreference = themePref) {
        val user = currentUser
        if (user == null) {
            if (!onboardingAccepted) {
                OnboardingScreen(onContinue = { onboardingVm.acceptOnboarding() })
            } else {
                GoogleAuthScreen()
            }
        } else {
            key(user.uid) {
                val authFactory = remember(user.uid) { container.authenticatedViewModelFactory(user.uid) }
                val authVm: AuthAndDashboardViewModel = viewModel(key = "auth_${user.uid}", factory = authFactory)
                val botsVm: BotsAndTerminalViewModel = viewModel(key = "bots_${user.uid}", factory = authFactory)
                val commVm: CommunityAndAdminViewModel = viewModel(key = "comm_${user.uid}", factory = authFactory)

                AuthenticatedNavRoot(
                    authVm = authVm,
                    botsVm = botsVm,
                    commVm = commVm,
                )
            }
        }
    }
}

@Composable
private fun AuthenticatedNavRoot(
    authVm: AuthAndDashboardViewModel,
    botsVm: BotsAndTerminalViewModel,
    commVm: CommunityAndAdminViewModel,
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val destination = backStackEntry?.destination

    val topLevelRoutes = remember {
        listOf(
            TelehostRoute.Dashboard,
            TelehostRoute.MyBots,
            TelehostRoute.Monitoring,
            TelehostRoute.FeedbackSupport,
            TelehostRoute.Profile,
        )
    }

    val showBottomBar = destination != null && topLevelRoutes.any { route ->
        destination.hasRoute(route::class)
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWide = maxWidth >= 720.dp

        Scaffold(
            bottomBar = {
                if (showBottomBar && !isWide) {
                    NavigationBar(
                        windowInsets = WindowInsets.navigationBars,
                    ) {
                        BottomNavItems(
                            destination = destination,
                            onSelect = { target ->
                                navController.navigate(target) {
                                    popUpTo(TelehostRoute.Dashboard) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                        )
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = if (showBottomBar && !isWide) innerPadding.calculateBottomPadding() else 0.dp),
            ) {
                if (showBottomBar && isWide) {
                    NavigationRail(
                        modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing),
                    ) {
                        RailNavItems(
                            destination = destination,
                            onSelect = { target ->
                                navController.navigate(target) {
                                    popUpTo(TelehostRoute.Dashboard) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                        )
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = TelehostRoute.Dashboard,
                    modifier = Modifier.weight(1f),
                ) {
                    composable<TelehostRoute.ProfileSetup> {
                        ProfileSetupScreen(
                            viewModel = authVm,
                            onBack = { navController.popBackStack() },
                            onCompleted = { navController.popBackStack() },
                        )
                    }

                    composable<TelehostRoute.Dashboard> {
                        DashboardScreen(
                            viewModel = authVm,
                            onNavigateUpload = { navController.navigate(TelehostRoute.UploadBot) },
                            onNavigateBots = { navController.navigate(TelehostRoute.MyBots) },
                            onNavigateMonitoring = { navController.navigate(TelehostRoute.Monitoring) },
                            onNavigateBackgroundHosting = { navController.navigate(TelehostRoute.BackgroundHosting) },
                            onNavigateSubscriptions = { navController.navigate(TelehostRoute.SubscriptionPlans) },
                            onNavigateNotifications = { navController.navigate(TelehostRoute.Notifications) },
                            onNavigateProfile = { navController.navigate(TelehostRoute.Profile) },
                            onNavigateSupport = { navController.navigate(TelehostRoute.FeedbackSupport) },
                            onNavigateDeveloper = { navController.navigate(TelehostRoute.DeveloperInfo) },
                            onNavigateSettings = { navController.navigate(TelehostRoute.Settings) },
                            onNavigateProfileSetup = { navController.navigate(TelehostRoute.ProfileSetup) },
                        )
                    }

                    composable<TelehostRoute.MyBots> {
                        MyBotsScreen(
                            viewModel = botsVm,
                            onUploadBot = { navController.navigate(TelehostRoute.UploadBot) },
                            onOpenBotDetails = { id -> navController.navigate(TelehostRoute.BotDetails(id)) },
                            onOpenTerminal = { id, name -> navController.navigate(TelehostRoute.LiveTerminal(id, name)) },
                        )
                    }

                    composable<TelehostRoute.UploadBot> {
                        UploadBotScreen(
                            viewModel = botsVm,
                            onBack = { navController.popBackStack() },
                            onConfigureDependencies = { res ->
                                navController.navigate(
                                    TelehostRoute.DependencyConfig(
                                        botId = res.bot.id,
                                        runtime = res.bot.runtime,
                                        detectedDepsCsv = res.inspection.detectedDependencies.joinToString(","),
                                        hasManifest = res.inspection.hasDependencyManifest,
                                    ),
                                ) {
                                    popUpTo(TelehostRoute.UploadBot) { inclusive = true }
                                }
                            },
                        )
                    }

                    composable<TelehostRoute.DependencyConfig> { entry ->
                        val args = entry.toRoute<TelehostRoute.DependencyConfig>()
                        DependencyConfigScreen(
                            botId = args.botId,
                            runtime = args.runtime,
                            detectedDepsCsv = args.detectedDepsCsv,
                            hasManifest = args.hasManifest,
                            viewModel = botsVm,
                            onBack = { navController.popBackStack() },
                            onCompleted = {
                                navController.navigate(TelehostRoute.BotDetails(args.botId)) {
                                    popUpTo(TelehostRoute.DependencyConfig::class) { inclusive = true }
                                }
                            },
                        )
                    }

                    composable<TelehostRoute.BotDetails> { entry ->
                        val args = entry.toRoute<TelehostRoute.BotDetails>()
                        BotDetailsScreen(
                            botId = args.botId,
                            viewModel = botsVm,
                            onBack = { navController.popBackStack() },
                            onOpenTerminal = { id, name -> navController.navigate(TelehostRoute.LiveTerminal(id, name)) },
                            onOpenConfig = { id -> navController.navigate(TelehostRoute.BotConfiguration(id)) },
                            onOpenDependencies = { bot ->
                                navController.navigate(
                                    TelehostRoute.DependencyConfig(
                                        botId = bot.id,
                                        runtime = bot.runtime,
                                        detectedDepsCsv = bot.dependencies.joinToString(","),
                                        hasManifest = false,
                                    ),
                                )
                            },
                        )
                    }

                    composable<TelehostRoute.BotConfiguration> { entry ->
                        val args = entry.toRoute<TelehostRoute.BotConfiguration>()
                        BotConfigurationScreen(
                            botId = args.botId,
                            viewModel = botsVm,
                            onBack = { navController.popBackStack() },
                        )
                    }

                    composable<TelehostRoute.LiveTerminal> { entry ->
                        val args = entry.toRoute<TelehostRoute.LiveTerminal>()
                        LiveTerminalScreen(
                            botId = args.botId,
                            botName = args.botName,
                            viewModel = botsVm,
                            onBack = { navController.popBackStack() },
                        )
                    }

                    composable<TelehostRoute.Monitoring> {
                        MonitoringScreen(
                            viewModel = botsVm,
                            onBack = { navController.popBackStack() },
                        )
                    }

                    composable<TelehostRoute.BackgroundHosting> {
                        BackgroundHostingScreen(
                            viewModel = botsVm,
                            onBack = { navController.popBackStack() },
                        )
                    }

                    composable<TelehostRoute.DeveloperInfo> {
                        DeveloperInfoScreen(
                            viewModel = commVm,
                            onBack = { navController.popBackStack() },
                            onOpenPrivacy = { navController.navigate(TelehostRoute.PrivacyPolicy) },
                            onOpenTerms = { navController.navigate(TelehostRoute.TermsConditions) },
                        )
                    }

                    composable<TelehostRoute.FeedbackSupport> {
                        FeedbackSupportScreen(
                            authVm = authVm,
                            viewModel = commVm,
                            onBack = { navController.popBackStack() },
                            onOpenAdminPanel = { navController.navigate(TelehostRoute.AdminPanel) },
                        )
                    }

                    composable<TelehostRoute.Profile> {
                        ProfileScreen(
                            viewModel = authVm,
                            onBack = { navController.popBackStack() },
                            onEditProfile = { navController.navigate(TelehostRoute.ProfileSetup) },
                            onOpenSubscriptions = { navController.navigate(TelehostRoute.SubscriptionPlans) },
                        )
                    }

                    composable<TelehostRoute.SubscriptionPlans> {
                        SubscriptionPlansScreen(
                            viewModel = commVm,
                            onBack = { navController.popBackStack() },
                        )
                    }

                    composable<TelehostRoute.Notifications> {
                        NotificationsScreen(
                            viewModel = authVm,
                            onBack = { navController.popBackStack() },
                        )
                    }

                    composable<TelehostRoute.Settings> {
                        SettingsScreen(
                            viewModel = authVm,
                            onBack = { navController.popBackStack() },
                            onOpenDeveloper = { navController.navigate(TelehostRoute.DeveloperInfo) },
                            onOpenPrivacy = { navController.navigate(TelehostRoute.PrivacyPolicy) },
                            onOpenTerms = { navController.navigate(TelehostRoute.TermsConditions) },
                        )
                    }

                    composable<TelehostRoute.PrivacyPolicy> {
                        PrivacyPolicyScreen(onBack = { navController.popBackStack() })
                    }

                    composable<TelehostRoute.TermsConditions> {
                        TermsConditionsScreen(onBack = { navController.popBackStack() })
                    }

                    composable<TelehostRoute.AdminPanel> {
                        AdminPanelScreen(
                            viewModel = commVm,
                            onBack = { navController.popBackStack() },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RowScope.BottomNavItems(
    destination: androidx.navigation.NavDestination?,
    onSelect: (TelehostRoute) -> Unit,
) {
    val items = listOf(
        Triple(TelehostRoute.Dashboard, "Home", Icons.Filled.Dashboard to Icons.Outlined.Dashboard),
        Triple(TelehostRoute.MyBots, "Bots", Icons.Filled.SmartToy to Icons.Outlined.SmartToy),
        Triple(TelehostRoute.Monitoring, "Monitor", Icons.Filled.QueryStats to Icons.Outlined.QueryStats),
        Triple(TelehostRoute.FeedbackSupport, "Support", Icons.Filled.SupportAgent to Icons.Outlined.SupportAgent),
        Triple(TelehostRoute.Profile, "Profile", Icons.Filled.Person to Icons.Outlined.Person),
    )
    items.forEach { (route, label, icons) ->
        val selected = destination?.hasRoute(route::class) == true
        NavigationBarItem(
            selected = selected,
            onClick = { onSelect(route) },
            icon = { Icon(if (selected) icons.first else icons.second, contentDescription = label) },
            label = { Text(label) },
        )
    }
}

@Composable
private fun RailNavItems(
    destination: androidx.navigation.NavDestination?,
    onSelect: (TelehostRoute) -> Unit,
) {
    val items = listOf(
        Triple(TelehostRoute.Dashboard, "Home", Icons.Filled.Dashboard to Icons.Outlined.Dashboard),
        Triple(TelehostRoute.MyBots, "Bots", Icons.Filled.SmartToy to Icons.Outlined.SmartToy),
        Triple(TelehostRoute.Monitoring, "Monitor", Icons.Filled.QueryStats to Icons.Outlined.QueryStats),
        Triple(TelehostRoute.FeedbackSupport, "Support", Icons.Filled.SupportAgent to Icons.Outlined.SupportAgent),
        Triple(TelehostRoute.Profile, "Profile", Icons.Filled.Person to Icons.Outlined.Person),
    )
    items.forEach { (route, label, icons) ->
        val selected = destination?.hasRoute(route::class) == true
        NavigationRailItem(
            selected = selected,
            onClick = { onSelect(route) },
            icon = { Icon(if (selected) icons.first else icons.second, contentDescription = label) },
            label = { Text(label) },
        )
    }
}
