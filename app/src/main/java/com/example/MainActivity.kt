package com.example

import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.local.ThemeMode
import com.example.firebase.configureAppCheck
import com.example.ui.NovaScreen
import com.example.ui.NovaViewModel
import com.example.ui.components.CosmicBackdrop
import com.example.ui.components.NovaDrawerContent
import com.example.ui.screens.AboutScreen
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.MemoriesScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.NovaTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Configure Firebase App Check with launch intent before any UI, ViewModel, or Firebase call.
        configureAppCheck(this, intent)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
        )

        setContent {
            val viewModel: NovaViewModel = viewModel()
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val systemDark = isSystemInDarkTheme()
            val useDarkTheme = when (settings.themeMode) {
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
                ThemeMode.SYSTEM -> systemDark
            }

            LaunchedEffect(useDarkTheme) {
                val style = if (useDarkTheme) {
                    SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                } else {
                    SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }

            NovaTheme(darkTheme = useDarkTheme) {
                NovaAppRoot(viewModel = viewModel)
            }
        }
    }
}

@Composable
private fun NovaAppRoot(viewModel: NovaViewModel) {
    val currentScreen by viewModel.currentScreen.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val conversations by viewModel.conversations.collectAsStateWithLifecycle()
    val activeConversationId by viewModel.activeConversationId.collectAsStateWithLifecycle()
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val memories by viewModel.memories.collectAsStateWithLifecycle()
    val streamingState by viewModel.streamingState.collectAsStateWithLifecycle()
    val composerText by viewModel.composerText.collectAsStateWithLifecycle()
    val voiceState by viewModel.voiceState.collectAsStateWithLifecycle()

    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val activeConversation = remember(conversations, activeConversationId) {
        conversations.firstOrNull { it.id == activeConversationId }
    }

    LaunchedEffect(Unit) {
        viewModel.snackbarEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    LaunchedEffect(voiceState.lastError) {
        voiceState.lastError?.let { err ->
            snackbarHostState.showSnackbar(err)
            viewModel.voiceController.clearError()
        }
    }

    BackHandler(enabled = drawerState.isOpen) {
        scope.launch { drawerState.close() }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = currentScreen == NovaScreen.CHAT,
        drawerContent = {
            NovaDrawerContent(
                conversations = conversations,
                activeConversationId = activeConversationId,
                memoryCount = memories.size,
                currentScreen = currentScreen,
                onNewChat = {
                    scope.launch { drawerState.close() }
                    viewModel.startNewChat()
                },
                onSelectConversation = { id ->
                    scope.launch { drawerState.close() }
                    viewModel.openConversation(id)
                },
                onRenameConversation = viewModel::renameConversation,
                onDeleteConversation = viewModel::deleteConversation,
                onNavigate = { screen ->
                    scope.launch { drawerState.close() }
                    viewModel.navigateTo(screen)
                },
            )
        },
    ) {
        CosmicBackdrop {
            Scaffold(
                containerColor = Color.Transparent,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                snackbarHost = {
                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier.navigationBarsPadding(),
                    )
                },
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    AnimatedContent(
                        targetState = currentScreen,
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "nova_screen_transition",
                    ) { screen ->
                        when (screen) {
                            NovaScreen.CHAT -> ChatScreen(
                                conversationTitle = activeConversation?.title,
                                messages = messages,
                                streamingState = streamingState,
                                composerText = composerText,
                                settings = settings,
                                voiceState = voiceState,
                                isLiveAiConnected = viewModel.aiRepository.isLiveAiConnected,
                                onOpenDrawer = { scope.launch { drawerState.open() } },
                                onNewChat = viewModel::startNewChat,
                                onClearConversation = viewModel::clearCurrentConversation,
                                onComposerChange = viewModel::updateComposerText,
                                onSend = viewModel::sendMessage,
                                onStopGeneration = { viewModel.stopGeneration(persistPartial = true) },
                                onRegenerate = viewModel::regenerateLastResponse,
                                onStartVoiceInput = viewModel::startVoiceInput,
                                onStopVoiceInput = viewModel.voiceController::stopListening,
                                onToggleSpeak = viewModel::toggleSpeakMessage,
                                onNotify = viewModel::notifyMessage,
                            )

                            NovaScreen.MEMORIES -> MemoriesScreen(
                                memories = memories,
                                memoryEnabled = settings.memoryEnabled,
                                onToggleMemory = viewModel::setMemoryEnabled,
                                onAddMemory = viewModel::addMemory,
                                onDeleteMemory = viewModel::deleteMemory,
                                onBack = { viewModel.navigateBack() },
                            )

                            NovaScreen.SETTINGS -> SettingsScreen(
                                settings = settings,
                                conversationCount = conversations.size,
                                memoryCount = memories.size,
                                isLiveAiConnected = viewModel.aiRepository.isLiveAiConnected,
                                onThemeChange = viewModel::setThemeMode,
                                onLanguageChange = viewModel::setLanguageMode,
                                onPersonalityChange = viewModel::setPersonality,
                                onAutoSpeakChange = viewModel::setAutoSpeak,
                                onSpeechRateChange = viewModel::setSpeechRate,
                                onVoiceLocaleChange = viewModel::setVoiceLocale,
                                onMemoryEnabledChange = viewModel::setMemoryEnabled,
                                onTestVoice = {
                                    viewModel.toggleSpeakMessage(
                                        messageId = "settings_voice_test",
                                        content = "Hey! I'm NOVA. Your AI, Your Universe. Created by Ankit Chauhan.",
                                    )
                                },
                                onOpenMemories = { viewModel.navigateTo(NovaScreen.MEMORIES) },
                                onOpenAbout = { viewModel.navigateTo(NovaScreen.ABOUT) },
                                onClearAllData = viewModel::clearAllUserData,
                                onBack = { viewModel.navigateBack() },
                            )

                            NovaScreen.ABOUT -> AboutScreen(
                                isLiveAiConnected = viewModel.aiRepository.isLiveAiConnected,
                                onBack = { viewModel.navigateBack() },
                            )
                        }
                    }
                }
            }
        }
    }
}
