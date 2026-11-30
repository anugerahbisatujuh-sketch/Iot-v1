package com.masgumai.iot.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.masgumai.iot.ui.components.MasGumLogo
import com.masgumai.iot.ui.components.MasGumMascot
import com.masgumai.iot.ui.components.SecurityConfirmationDialog
import com.masgumai.iot.ui.screens.AddDeviceScreen
import com.masgumai.iot.ui.screens.CapabilitiesScreen
import com.masgumai.iot.ui.screens.HistoryScreen
import com.masgumai.iot.ui.screens.HomeScreen
import com.masgumai.iot.ui.screens.OnboardingScreen
import com.masgumai.iot.ui.screens.ProfileScreen
import com.masgumai.iot.ui.screens.RoomsScenesScreen
import com.masgumai.iot.ui.screens.SettingsScreen
import com.masgumai.iot.ui.screens.TaglineWithUnderline
import com.masgumai.iot.ui.theme.BluePrimary
import com.masgumai.iot.ui.theme.GrayOff
import com.masgumai.iot.ui.theme.MasGumIotTheme
import com.masgumai.iot.ui.viewmodel.AddDeviceViewModel
import com.masgumai.iot.ui.viewmodel.MainViewModel
import kotlinx.coroutines.delay
import kotlinx.serialization.Serializable

@Serializable
sealed interface AppRoute {
    @Serializable
    data object Onboarding : AppRoute

    @Serializable
    data object Capabilities : AppRoute

    @Serializable
    data object Home : AppRoute

    @Serializable
    data object Scenes : AppRoute

    @Serializable
    data object History : AppRoute

    @Serializable
    data object Profile : AppRoute

    @Serializable
    data object AddDevice : AppRoute

    @Serializable
    data object Settings : AppRoute
}

private data class TopNavItem(
    val route: AppRoute,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val bottomNavItems = listOf(
    TopNavItem(AppRoute.Home, "Beranda", Icons.Filled.Home, Icons.Outlined.Home, "nav_home"),
    TopNavItem(AppRoute.Scenes, "Skenario", Icons.Filled.Checklist, Icons.Outlined.Checklist, "nav_scenes"),
    TopNavItem(AppRoute.History, "Riwayat", Icons.Filled.BarChart, Icons.Outlined.BarChart, "nav_history"),
    TopNavItem(AppRoute.Profile, "Profil", Icons.Filled.Person, Icons.Outlined.Person, "nav_profile")
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MasGumIotApp(
    mainViewModel: MainViewModel = hiltViewModel()
) {
    val uiState by mainViewModel.uiState.collectAsStateWithLifecycle()
    val capabilitiesSnapshot by mainViewModel.capabilitiesSnapshot.collectAsStateWithLifecycle()
    val pendingSecurityAction by mainViewModel.pendingSecurityAction.collectAsStateWithLifecycle()
    val commandHistory by mainViewModel.commandHistory.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val navController = rememberNavController()
    val context = LocalContext.current
    val activity = context as? FragmentActivity

    var showSplash by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        delay(1000L)
        showSplash = false
    }

    LaunchedEffect(Unit) {
        mainViewModel.snackbarMessages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    MasGumIotTheme(
        themeMode = uiState.preferences.themeMode,
        dynamicColor = uiState.preferences.useDynamicColor
    ) {
        pendingSecurityAction?.let { pending ->
            SecurityConfirmationDialog(
                pending = pending,
                onConfirmWithBiometric = {
                    if (activity != null) {
                        mainViewModel.confirmAndVerifySecurityAction(activity)
                    } else {
                        mainViewModel.dismissPendingSecurityAction()
                        mainViewModel.notifyMessage("Aktivitas biometrik tidak tersedia.")
                    }
                },
                onDismiss = { mainViewModel.dismissPendingSecurityAction() }
            )
        }

        val startDestination: AppRoute? = if (!uiState.preferencesLoaded) {
            null
        } else {
            when {
                !uiState.preferences.onboardingCompleted -> AppRoute.Onboarding
                !uiState.preferences.capabilitiesChecked -> AppRoute.Capabilities
                else -> AppRoute.Home
            }
        }

        val navBackStackEntry by navController.currentBackStackEntryAsState()
        val currentDestination = navBackStackEntry?.destination
        val isOnOnboarding = currentDestination?.hasRoute<AppRoute.Onboarding>() == true
        val isOnInitialCapabilities =
            currentDestination?.hasRoute<AppRoute.Capabilities>() == true &&
                !uiState.preferences.capabilitiesChecked
        val showPrimaryNavigation = startDestination != null && !isOnOnboarding && !isOnInitialCapabilities

        val subScreenTitle: String? = when {
            currentDestination?.hasRoute<AppRoute.AddDevice>() == true -> "Tambah Perangkat"
            currentDestination?.hasRoute<AppRoute.Settings>() == true -> "Pengaturan"
            currentDestination?.hasRoute<AppRoute.Capabilities>() == true &&
                uiState.preferences.capabilitiesChecked -> "Kemampuan HP"
            else -> null
        }

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavRail = maxWidth >= 600.dp

            Scaffold(
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                topBar = {
                    if (subScreenTitle != null) {
                        CenterAlignedTopAppBar(
                            title = {
                                Text(
                                    text = subScreenTitle,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold
                                )
                            },
                            navigationIcon = {
                                IconButton(
                                    onClick = { navController.popBackStack() },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                        contentDescription = "Kembali"
                                    )
                                }
                            },
                            colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                                containerColor = MaterialTheme.colorScheme.background
                            )
                        )
                    }
                },
                bottomBar = {
                    if (!useNavRail && showPrimaryNavigation && subScreenTitle == null) {
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 4.dp,
                            shadowElevation = 10.dp
                        ) {
                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surface,
                                tonalElevation = 0.dp
                            ) {
                                bottomNavItems.forEach { item ->
                                    val selected = currentDestination?.hasRoute(item.route::class) == true
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = {
                                            navController.navigate(item.route) {
                                                popUpTo(navController.graph.findStartDestination().id) {
                                                    saveState = true
                                                }
                                                launchSingleTop = true
                                                restoreState = true
                                            }
                                        },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = BluePrimary,
                                            selectedTextColor = BluePrimary,
                                            unselectedIconColor = GrayOff,
                                            unselectedTextColor = GrayOff,
                                            indicatorColor = Color.Transparent
                                        ),
                                        icon = {
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .width(24.dp)
                                                        .height(3.dp)
                                                        .clip(RoundedCornerShape(50))
                                                        .background(
                                                            if (selected) BluePrimary else Color.Transparent
                                                        )
                                                )
                                                Icon(
                                                    imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                                    contentDescription = item.label
                                                )
                                            }
                                        },
                                        label = {
                                            Text(
                                                text = item.label,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                            )
                                        },
                                        modifier = Modifier.testTag(item.testTag)
                                    )
                                }
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useNavRail && showPrimaryNavigation) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            bottomNavItems.forEach { item ->
                                val selected = currentDestination?.hasRoute(item.route::class) == true
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = {
                                        navController.navigate(item.route) {
                                            popUpTo(navController.graph.findStartDestination().id) {
                                                saveState = true
                                            }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = BluePrimary,
                                        selectedTextColor = BluePrimary,
                                        unselectedIconColor = GrayOff,
                                        unselectedTextColor = GrayOff,
                                        indicatorColor = BluePrimary.copy(alpha = 0.12f)
                                    ),
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                            contentDescription = item.label
                                        )
                                    },
                                    label = { Text(item.label) },
                                    modifier = Modifier.testTag(item.testTag)
                                )
                            }
                        }
                    }

                    if (startDestination != null) {
                        NavHost(
                            navController = navController,
                            startDestination = startDestination,
                            modifier = Modifier.weight(1f)
                        ) {
                        composable<AppRoute.Onboarding> {
                            OnboardingScreen(
                                onContinue = {
                                    mainViewModel.markOnboardingCompleted()
                                    mainViewModel.refreshCapabilities()
                                    navController.navigate(AppRoute.Capabilities) {
                                        popUpTo<AppRoute.Onboarding> { inclusive = true }
                                    }
                                }
                            )
                        }

                        composable<AppRoute.Capabilities> {
                            CapabilitiesScreen(
                                snapshot = capabilitiesSnapshot,
                                isInitialOnboarding = !uiState.preferences.capabilitiesChecked,
                                onRefresh = { mainViewModel.refreshCapabilities() },
                                onContinueToHome = {
                                    mainViewModel.markCapabilitiesChecked()
                                    navController.navigate(AppRoute.Home) {
                                        popUpTo<AppRoute.Capabilities> { inclusive = true }
                                    }
                                },
                                onPermissionResultMessage = { mainViewModel.notifyMessage(it) }
                            )
                        }

                        composable<AppRoute.Home> {
                            HomeScreen(
                                uiState = uiState,
                                capabilitiesSnapshot = capabilitiesSnapshot,
                                onSelectRoom = mainViewModel::selectRoomFilter,
                                onDeviceCommand = { dev, cmd -> mainViewModel.sendCommand(dev, cmd) },
                                onTriggerScene = mainViewModel::triggerScene,
                                onUpdateDevice = mainViewModel::updateDeviceDetails,
                                onDeleteDevice = mainViewModel::deleteDevice,
                                onOpenVoiceSheet = mainViewModel::openVoiceSheetAndListen,
                                onDismissVoiceSheet = mainViewModel::closeVoiceSheet,
                                onStartVoiceListening = mainViewModel::startVoiceListening,
                                onStopVoiceListening = mainViewModel::stopVoiceListening,
                                onSubmitTextVoiceCommand = mainViewModel::processVoiceTranscript,
                                onRefreshCapabilities = mainViewModel::refreshCapabilities,
                                onOpenAddDevice = {
                                    navController.navigate(AppRoute.AddDevice)
                                },
                                onOpenSettings = {
                                    navController.navigate(AppRoute.Settings)
                                },
                                onNotify = mainViewModel::notifyMessage
                            )
                        }

                        composable<AppRoute.Scenes> {
                            RoomsScenesScreen(
                                rooms = uiState.rooms,
                                devices = uiState.devices,
                                scenes = uiState.scenes,
                                onSaveRoom = mainViewModel::saveRoom,
                                onDeleteRoom = mainViewModel::deleteRoom,
                                onSaveScene = mainViewModel::saveScene,
                                onDeleteScene = mainViewModel::deleteScene,
                                onTriggerScene = mainViewModel::triggerScene
                            )
                        }

                        composable<AppRoute.History> {
                            HistoryScreen(
                                entries = commandHistory,
                                onClearAll = mainViewModel::clearCommandHistory
                            )
                        }

                        composable<AppRoute.Profile> {
                            ProfileScreen(
                                preferences = uiState.preferences,
                                biometricStatusLabel = mainViewModel.biometricAvailabilityLabel(),
                                isBiometricAvailable = mainViewModel.isBiometricAvailable(),
                                deviceCount = uiState.devices.size,
                                onNicknameSave = mainViewModel::setLocalNickname,
                                onToggleDemoMode = mainViewModel::setDemoMode,
                                onOpenSettings = { navController.navigate(AppRoute.Settings) },
                                onOpenCapabilities = {
                                    mainViewModel.refreshCapabilities()
                                    navController.navigate(AppRoute.Capabilities)
                                }
                            )
                        }

                        composable<AppRoute.AddDevice> {
                            val addViewModel: AddDeviceViewModel = hiltViewModel()
                            val addState by addViewModel.uiState.collectAsStateWithLifecycle()

                            AddDeviceScreen(
                                uiState = addState,
                                allDrivers = addViewModel.allDrivers(),
                                implementedDrivers = addViewModel.implementedDrivers(),
                                rooms = uiState.rooms,
                                onStartScan = addViewModel::startParallelScan,
                                onStopScan = addViewModel::stopScan,
                                onDiscoveredClick = addViewModel::openPairingDialog,
                                onOpenManualPairing = addViewModel::openManualPairing,
                                onDriverCardClick = addViewModel::onDriverCatalogClick,
                                onConfirmPair = { input ->
                                    addViewModel.pairTarget(input) { successMsg ->
                                        mainViewModel.notifyMessage(successMsg)
                                        navController.popBackStack()
                                    }
                                },
                                onDismissPairing = addViewModel::dismissPairingDialog,
                                onDismissUnavailable = addViewModel::dismissUnavailableDialog
                            )
                        }

                        composable<AppRoute.Settings> {
                            SettingsScreen(
                                preferences = uiState.preferences,
                                storedCredentialCount = mainViewModel.storedCredentialCount(),
                                onThemeModeChange = mainViewModel::setThemeMode,
                                onDynamicColorChange = mainViewModel::setDynamicColor,
                                onVoiceFeedbackChange = mainViewModel::setVoiceFeedback,
                                onClearCredentials = mainViewModel::clearStoredCredentials,
                                onOpenCapabilities = {
                                    mainViewModel.refreshCapabilities()
                                    navController.navigate(AppRoute.Capabilities)
                                }
                            )
                        }
                        }
                    }
                }
            }

            // Splash overlay bermerek "IoT by MasGum.Ai" dengan maskot vektor dan tagline
            AnimatedVisibility(
                visible = showSplash || !uiState.preferencesLoaded,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    MaterialTheme.colorScheme.surface,
                                    MaterialTheme.colorScheme.background
                                )
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(24.dp)
                    ) {
                        MasGumLogo(onDarkHeader = false, iconSize = 48.dp)
                        Spacer(modifier = Modifier.height(22.dp))
                        MasGumMascot(modifier = Modifier.size(164.dp))
                        Spacer(modifier = Modifier.height(18.dp))
                        TaglineWithUnderline()
                    }
                }
            }
        }
    }
}
