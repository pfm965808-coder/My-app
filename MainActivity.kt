package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ai.configureAppCheck
import com.example.model.SamiaTab
import com.example.ui.SamiaViewModel
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.MapsScreen
import com.example.ui.screens.RemindersScreen
import com.example.ui.screens.ToolsScreen
import com.example.ui.screens.VisionScreen
import com.example.ui.theme.AuroraCyan
import com.example.ui.theme.MidnightBase
import com.example.ui.theme.MidnightElevated
import com.example.ui.theme.MistSlate
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.PearlWhite
import com.example.ui.theme.SamiaTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent BEFORE UI or ViewModels.
        configureAppCheck(this, intent)

        enableEdgeToEdge()

        setContent {
            SamiaTheme {
                SamiaAppRoot()
            }
        }
    }
}

@Composable
fun SamiaAppRoot(viewModel: SamiaViewModel = viewModel()) {
    val currentTab by viewModel.currentTab.collectAsStateWithLifecycle()
    val userPrefs by viewModel.userPrefs.collectAsStateWithLifecycle()
    val avatarState by viewModel.avatarState.collectAsStateWithLifecycle()
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val streamingReply by viewModel.streamingReply.collectAsStateWithLifecycle()
    val isListening by viewModel.isListening.collectAsStateWithLifecycle()
    val isSpeaking by viewModel.isSpeaking.collectAsStateWithLifecycle()
    val isThinking by viewModel.isThinking.collectAsStateWithLifecycle()
    val partialTranscript by viewModel.partialTranscript.collectAsStateWithLifecycle()
    val micRmsLevel by viewModel.micRmsLevel.collectAsStateWithLifecycle()
    val liveSearchEnabled by viewModel.liveSearchEnabled.collectAsStateWithLifecycle()
    val isCameraActive by viewModel.isCameraActive.collectAsStateWithLifecycle()
    val flashlightEnabled by viewModel.flashlightEnabled.collectAsStateWithLifecycle()
    val visionBitmap by viewModel.visionBitmap.collectAsStateWithLifecycle()
    val visionState by viewModel.visionState.collectAsStateWithLifecycle()
    val liveSearchState by viewModel.liveSearchState.collectAsStateWithLifecycle()
    val mapsQuery by viewModel.mapsQuery.collectAsStateWithLifecycle()
    val recentPlaces by viewModel.recentPlaces.collectAsStateWithLifecycle()
    val reminders by viewModel.reminders.collectAsStateWithLifecycle()
    val memories by viewModel.memories.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.toastMessages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    BackHandler(enabled = currentTab != SamiaTab.HOME) {
        viewModel.selectTab(SamiaTab.HOME)
    }

    val navItems = remember {
        listOf(
            NavItemSpec(SamiaTab.HOME, Icons.Rounded.AutoAwesome, Icons.Outlined.AutoAwesome),
            NavItemSpec(SamiaTab.VISION, Icons.Rounded.CameraAlt, Icons.Outlined.CameraAlt),
            NavItemSpec(SamiaTab.MAPS, Icons.Rounded.Map, Icons.Outlined.Map),
            NavItemSpec(SamiaTab.TOOLS, Icons.Rounded.Build, Icons.Outlined.Build),
            NavItemSpec(SamiaTab.REMINDERS, Icons.Rounded.Notifications, Icons.Outlined.Notifications),
        )
    }

    val backgroundBrush = remember {
        Brush.verticalGradient(
            colors = listOf(ObsidianVoid, MidnightBase, ObsidianVoid),
        )
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(backgroundBrush),
    ) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(containerColor = MidnightBase) {
                        navItems.forEach { spec ->
                            val selected = currentTab == spec.tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(spec.tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) spec.selectedIcon else spec.unselectedIcon,
                                        contentDescription = spec.tab.label,
                                    )
                                },
                                label = {
                                    Text(
                                        text = spec.tab.label,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = AuroraCyan,
                                    selectedTextColor = PearlWhite,
                                    indicatorColor = MidnightElevated,
                                    unselectedIconColor = MistSlate,
                                    unselectedTextColor = MistSlate,
                                ),
                                modifier = Modifier.testTag("nav_${spec.tab.name.lowercase()}"),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useRail) {
                    NavigationRail(containerColor = MidnightBase) {
                        navItems.forEach { spec ->
                            val selected = currentTab == spec.tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(spec.tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) spec.selectedIcon else spec.unselectedIcon,
                                        contentDescription = spec.tab.label,
                                    )
                                },
                                label = { Text(spec.tab.label) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = AuroraCyan,
                                    selectedTextColor = PearlWhite,
                                    indicatorColor = MidnightElevated,
                                    unselectedIconColor = MistSlate,
                                    unselectedTextColor = MistSlate,
                                ),
                                modifier = Modifier.testTag("rail_${spec.tab.name.lowercase()}"),
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    when (currentTab) {
                        SamiaTab.HOME -> HomeScreen(
                            avatarState = avatarState,
                            userPrefs = userPrefs,
                            messages = messages,
                            streamingReply = streamingReply,
                            isListening = isListening,
                            isSpeaking = isSpeaking,
                            isThinking = isThinking,
                            partialTranscript = partialTranscript,
                            micRmsLevel = micRmsLevel,
                            liveSearchEnabled = liveSearchEnabled,
                            isCameraActive = isCameraActive,
                            onSelectLanguage = viewModel::setLanguage,
                            onToggleLiveSearch = viewModel::toggleLiveSearch,
                            onStartListening = viewModel::startVoiceListening,
                            onStopListening = viewModel::stopVoiceListening,
                            onStopSpeaking = viewModel::stopSpeaking,
                            onSpeakGreeting = viewModel::speakGreeting,
                            onSendMessage = { viewModel.sendUserMessage(it, fromVoice = false) },
                            onSpeakText = viewModel::speakText,
                            onClearChat = viewModel::clearConversation,
                            onOpenUrl = { url ->
                                viewModel.runDeviceAction { viewModel.deviceController.openUrl(url) }
                            },
                            onNavigateTab = viewModel::selectTab,
                            onOpenAppSettings = {
                                viewModel.runDeviceAction { viewModel.deviceController.openAppSettings() }
                            },
                        )

                        SamiaTab.VISION -> VisionScreen(
                            isCameraActive = isCameraActive,
                            flashlightEnabled = flashlightEnabled,
                            capturedBitmap = visionBitmap,
                            visionState = visionState,
                            onSetCameraActive = viewModel::setCameraActive,
                            onToggleFlashlight = viewModel::toggleFlashlight,
                            onBitmapSelected = viewModel::setVisionBitmap,
                            onAnalyzeImage = viewModel::analyzeVisionImage,
                            onSpeakText = viewModel::speakText,
                            onOpenAppSettings = {
                                viewModel.runDeviceAction { viewModel.deviceController.openAppSettings() }
                            },
                        )

                        SamiaTab.MAPS -> MapsScreen(
                            mapsQuery = mapsQuery,
                            recentPlaces = recentPlaces,
                            isListening = isListening,
                            partialTranscript = partialTranscript,
                            deviceController = viewModel.deviceController,
                            onQueryChange = viewModel::setMapsQuery,
                            onRecordPlace = viewModel::recordRecentPlace,
                            onStartVoiceSearch = viewModel::startMapsVoiceSearch,
                            onStopVoiceSearch = viewModel::stopVoiceListening,
                            onRunDeviceAction = viewModel::runDeviceAction,
                        )

                        SamiaTab.TOOLS -> ToolsScreen(
                            deviceController = viewModel.deviceController,
                            flashlightEnabled = flashlightEnabled,
                            confirmDeviceActions = userPrefs.confirmDeviceActions,
                            liveSearchState = liveSearchState,
                            onRunLiveSearch = viewModel::runLiveWebSearch,
                            onSpeakText = viewModel::speakText,
                            onToggleFlashlight = viewModel::toggleFlashlight,
                            onRunDeviceAction = viewModel::runDeviceAction,
                        )

                        SamiaTab.REMINDERS -> RemindersScreen(
                            reminders = reminders,
                            memories = memories,
                            userPrefs = userPrefs,
                            onAddReminder = viewModel::addReminder,
                            onUpdateReminder = viewModel::updateReminder,
                            onToggleComplete = viewModel::toggleReminderCompleted,
                            onDeleteReminder = viewModel::deleteReminder,
                            onAddMemory = viewModel::addMemory,
                            onToggleMemory = viewModel::toggleMemoryEnabled,
                            onDeleteMemory = viewModel::deleteMemory,
                            onSendTestNotification = viewModel::sendTestNotification,
                            onSetAutoSpeak = viewModel::setAutoSpeak,
                            onSetVoiceActivation = viewModel::setVoiceActivationEnabled,
                            onSetDailyGreeting = viewModel::setDailyGreetingEnabled,
                            onSetConfirmDeviceActions = viewModel::setConfirmDeviceActions,
                            onSetNotificationWindow = viewModel::setNotificationWindow,
                            onSetSpeechRate = viewModel::setSpeechRate,
                            onOpenAppSettings = {
                                viewModel.runDeviceAction { viewModel.deviceController.openAppSettings() }
                            },
                        )
                    }
                }
            }
        }
    }
}

private data class NavItemSpec(
    val tab: SamiaTab,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
)
