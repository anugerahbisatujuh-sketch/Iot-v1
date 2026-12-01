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
import androidx.navigation.toRoute
import com.masgumai.iot.data.preferences.VoiceControlMode
import com.masgumai.iot.ui.components.MasGumLogo
import com.masgumai.iot.ui.components.MasGumMascot
import com.masgumai.iot.ui.components.SecurityConfirmationDialog
import com.masgumai.iot.ui.screens.AddDeviceScreen
import com.masgumai.iot.ui.screens.CapabilitiesScreen
import com.masgumai.iot.ui.screens.CctvLiveViewScreen
import com.masgumai.iot.ui.screens.GreeDiagnosticsScreen
import com.masgumai.iot.ui.screens.HistoryScreen
import com.masgumai.iot.ui.screens.HomeScreen
import com.masgumai.iot.ui.screens.OfflineVoiceMissingDialog
import com.masgumai.iot.ui.screens.OnboardingScreen
import com.masgumai.iot.ui.screens.ProfileScreen
import com.masgumai.iot.ui.screens.RemoteScreen
import com.masgumai.iot.ui.screens.RoomsScenesScreen
import com.masgumai.iot.ui.screens.SettingsScreen
import com.masgumai.iot.ui.screens.TaglineWithUnderline
import com.masgumai.iot.ui.screens.VoiceSettingsScreen
import com.masgumai.iot.ui.theme.BluePrimary
import com.masgumai.iot.ui.theme.GrayOff
import com.masgumai.iot.ui.theme.MasGumIotTheme
import com.masgumai.iot.ui.viewmodel.AddDeviceViewModel
import com.masgumai.iot.ui.viewmodel.MainViewModel
import com.masgumai.iot.voice.VoiceLaunchAction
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

    @Serializable
    data object VoiceSettings : AppRoute

    @Serializable
    data object GreeDiagnostics : AppRoute

    @Serializable
    data class Remote(val deviceId: String) : AppRoute

    @Serializable
    data class LiveView(val deviceId: String) : AppRoute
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
    val remoteSessionStatus by mainViewModel.remoteSessionStatus.collectAsStateWithLifecycle()
    val remoteInstalledApps by mainViewModel.remoteInstalledApps.collectAsStateWithLifecycle()
    val isLoadingRemoteApps by mainViewModel.isLoadingRemoteApps.collectAsStateWithLifecycle()
    val offlineVoiceMissingDialog by mainViewModel.offlineVoiceMissingDialog.collectAsStateWithLifecycle()
    val wakeWordTestState by mainViewModel.wakeWordTestState.collectAsStateWithLifecycle()
    val wakeWordTrainState by mainViewModel.wakeWordTrainState.collectAsStateWithLifecycle()
    val pendingVoiceLaunchAction by mainViewModel.pendingVoiceLaunchAction.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val navController = rememberNavController()
    val context = LocalContext.current
    val activity = context as? FragmentActivity

    var onboardingVoiceMode by remember { mutableStateOf(VoiceControlMode.MANUAL) }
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

    LaunchedEffect(Unit) {
        mainViewModel.liveViewNavigationEvents.collect { deviceId ->
            navController.navigate(AppRoute.LiveView(deviceId))
        }
    }

    LaunchedEffect(pendingVoiceLaunchAction, uiState.preferencesLoaded, showSplash) {
        val action = pendingVoiceLaunchAction ?: return@LaunchedEffect
        if (!uiState.preferencesLoaded || showSplash) return@LaunchedEffect
        if (action is VoiceLaunchAction.ListenNow &&
            uiState.preferences.onboardingCompleted &&
            uiState.preferences.capabilitiesChecked
        ) {
            navController.navigate(AppRoute.Home) {
                launchSingleTop = true
            }
        }
        mainViewModel.consumeVoiceLaunchAction(action)
    }

    MasGumIotTheme(
        themeMode = uiState.preferences.themeMode,
        dynamicColor = uiState.preferences.useDynamicColor
    ) {
        offlineVoiceMissingDialog?.let { missingState ->
            OfflineVoiceMissingDialog(
                state = missingState,
                onDismiss = mainViewModel::dismissOfflineVoiceMissingDialog
            )
        }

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
        val isOnLiveView = currentDestination?.hasRoute<AppRoute.LiveView>() == true
        val isOnInitialCapabilities =
            currentDestination?.hasRoute<AppRoute.Capabilities>() == true &&
                !uiState.preferences.capabilitiesChecked
        val showPrimaryNavigation = startDestination != null &&
            !isOnOnboarding &&
            !isOnInitialCapabilities &&
            !isOnLiveView

        val subScreenTitle: String? = when {
            currentDestination?.hasRoute<AppRoute.AddDevice>() == true -> "Tambah Perangkat"
            currentDestination?.hasRoute<AppRoute.Settings>() == true -> "Pengaturan"
            currentDestination?.hasRoute<AppRoute.VoiceSettings>() == true -> "Pengaturan Suara"
            currentDestination?.hasRoute<AppRoute.GreeDiagnostics>() == true -> "Diagnosa AC Gree"
            currentDestination?.hasRoute<AppRoute.Remote>() == true -> "Remote TV"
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
                    if (!useNavRail && showPrimaryNavigation && subScreenTitle == null && !isOnLiveView) {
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
                                selectedVoiceMode = onboardingVoiceMode,
                                onSelectVoiceMode = { onboardingVoiceMode = it },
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
                                    if (onboardingVoiceMode == VoiceControlMode.ALWAYS_ON_24H) {
                                        mainViewModel.activate24hVoiceMode()
                                    }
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
                                onOpenVoiceSettings = {
                                    navController.navigate(AppRoute.VoiceSettings)
                                },
                                onActivate24hVoice = mainViewModel::activate24hVoiceMode,
                                onSwitchToManualVoice = mainViewModel::switchToManualVoiceMode,
                                onPauseVoice24h = mainViewModel::pauseVoice24h,
                                onResumeVoice24h = mainViewModel::resumeVoice24h,
                                onOpenRemote = { device ->
                                    navController.navigate(AppRoute.Remote(device.id))
                                },
                                onOpenLiveView = mainViewModel::openCameraLiveView,
                                onUpdateGreeProtocolMode = mainViewModel::updateGreeProtocolMode,
                                onOpenGreeDiagnostics = {
                                    navController.navigate(AppRoute.GreeDiagnostics)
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
                                onOpenVoiceSettings = { navController.navigate(AppRoute.VoiceSettings) },
                                onOpenGreeDiagnostics = { navController.navigate(AppRoute.GreeDiagnostics) },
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
                                onSelectRtspCandidate = { candidate, baseInput ->
                                    addViewModel.selectRtspCandidate(candidate, baseInput) { successMsg ->
                                        mainViewModel.notifyMessage(successMsg)
                                        navController.popBackStack()
                                    }
                                },
                                onClearRtspCandidates = addViewModel::clearRtspCandidates,
                                onOpenGreeDiagnostics = {
                                    navController.navigate(AppRoute.GreeDiagnostics)
                                },
                                onNotify = mainViewModel::notifyMessage,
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
                                onUseHardwareVolumeForTvRemoteChange = mainViewModel::setUseHardwareVolumeForTvRemote,
                                onRequireBiometricForCctvChange = mainViewModel::setRequireBiometricForCctv,
                                onBlockCctvScreenshotsChange = mainViewModel::setBlockCctvScreenshots,
                                onClearCredentials = mainViewModel::clearStoredCredentials,
                                onOpenCapabilities = {
                                    mainViewModel.refreshCapabilities()
                                    navController.navigate(AppRoute.Capabilities)
                                },
                                onOpenVoiceSettings = {
                                    navController.navigate(AppRoute.VoiceSettings)
                                }
                            )
                        }

                        composable<AppRoute.VoiceSettings> {
                            VoiceSettingsScreen(
                                preferences = uiState.preferences,
                                testState = wakeWordTestState,
                                trainState = wakeWordTrainState,
                                onActivate24hVoice = mainViewModel::activate24hVoiceMode,
                                onSwitchToManualVoice = mainViewModel::switchToManualVoiceMode,
                                onPauseVoice24h = mainViewModel::pauseVoice24h,
                                onResumeVoice24h = mainViewModel::resumeVoice24h,
                                onAddAlias = mainViewModel::addWakeWordAlias,
                                onRemoveAlias = mainViewModel::removeWakeWordAlias,
                                onResetAliases = mainViewModel::resetWakeWordAliases,
                                onToggleTest = mainViewModel::toggleWakeWordTest,
                                onStopTest = mainViewModel::stopWakeWordTest,
                                onOpenTraining = mainViewModel::openWakeWordTraining,
                                onCaptureTrainingSample = mainViewModel::captureNextTrainingSample,
                                onFinishTraining = mainViewModel::finishTrainingAndSave,
                                onCancelTraining = mainViewModel::cancelWakeWordTraining,
                                onBeepChange = mainViewModel::setVoiceBeepEnabled,
                                onVibrateChange = mainViewModel::setVoiceVibrateEnabled,
                                onTtsChange = mainViewModel::setVoiceTtsResponseEnabled,
                                onWifiOnlyChange = mainViewModel::setVoiceOnlyOnWifi,
                                onChargingOnlyChange = mainViewModel::setVoiceOnlyWhileCharging,
                                onScheduleChange = mainViewModel::setVoiceSchedule,
                                onNotify = mainViewModel::notifyMessage
                            )
                        }

                        composable<AppRoute.GreeDiagnostics> {
                            GreeDiagnosticsScreen(
                                onNotify = mainViewModel::notifyMessage
                            )
                        }

                        composable<AppRoute.Remote> { backStackEntry ->
                            val route = backStackEntry.toRoute<AppRoute.Remote>()
                            val targetDevice = uiState.activeDevices.firstOrNull { it.id == route.deviceId }
                            RemoteScreen(
                                device = targetDevice,
                                sessionStatus = remoteSessionStatus,
                                installedApps = remoteInstalledApps,
                                isLoadingApps = isLoadingRemoteApps,
                                useHardwareVolumeKeys = uiState.preferences.useHardwareVolumeForTvRemote,
                                onOpenRemoteSession = mainViewModel::openRemoteSession,
                                onCloseRemoteSession = mainViewModel::closeRemoteSession,
                                onCommand = { dev, cmd -> mainViewModel.sendCommand(dev, cmd, sourceLabel = "Remote") },
                                onLoadInstalledApps = mainViewModel::loadInstalledApps,
                                onRePairRemote = mainViewModel::rePairRemoteTv,
                                onToggleHardwareVolumeKeys = mainViewModel::setUseHardwareVolumeForTvRemote
                            )
                        }

                        composable<AppRoute.LiveView> { backStackEntry ->
                            val route = backStackEntry.toRoute<AppRoute.LiveView>()
                            val targetDevice = uiState.activeDevices.firstOrNull { it.id == route.deviceId }
                            val (subUrl, mainUrl) = remember(targetDevice?.id) {
                                if (targetDevice != null) {
                                    mainViewModel.resolveCameraStreams(targetDevice)
                                } else {
                                    null to null
                                }
                            }
                            CctvLiveViewScreen(
                                device = targetDevice,
                                subStreamUrl = subUrl,
                                mainStreamUrl = mainUrl,
                                blockScreenshots = uiState.preferences.blockCctvScreenshots,
                                onToggleBlockScreenshots = mainViewModel::setBlockCctvScreenshots,
                                onBack = { navController.popBackStack() }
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
