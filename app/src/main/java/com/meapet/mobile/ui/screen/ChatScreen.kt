package com.meapet.mobile.ui.screen

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.viewmodel.compose.viewModel
import com.meapet.mobile.R
import com.meapet.mobile.app.MeaPetApplication
import com.meapet.mobile.chat.CharacterBubbleUi
import com.meapet.mobile.chat.ChatRole
import com.meapet.mobile.chat.ChatUiState
import com.meapet.mobile.chat.MemoryDialogUi
import com.meapet.mobile.live2d.DeskBuddyAccent
import com.meapet.mobile.live2d.DeskBuddyAccessory
import com.meapet.mobile.live2d.DeskBuddyBeepType
import com.meapet.mobile.live2d.DeskBuddyCalendarHelper
import com.meapet.mobile.live2d.DeskBuddyCompanionEngine
import com.meapet.mobile.live2d.DeskBuddyIdleActivity
import com.meapet.mobile.live2d.DeskBuddyMicMonitor
import com.meapet.mobile.live2d.DeskBuddyReminder
import com.meapet.mobile.live2d.DeskBuddySoundEngine
import com.meapet.mobile.live2d.DeskBuddyStyle
import com.meapet.mobile.live2d.DeskBuddyWeatherService
import com.meapet.mobile.live2d.Live2dDelegate
import com.meapet.mobile.live2d.Live2dEmotion
import com.meapet.mobile.live2d.Live2dManager
import com.meapet.mobile.live2d.Live2dModelStore
import com.meapet.mobile.memory.MemoryType
import com.meapet.mobile.settings.SettingsKeys
import com.meapet.mobile.ui.component.AppSnackbarHost
import com.meapet.mobile.ui.component.ChatBubble
import com.meapet.mobile.ui.component.ChatInputBar
import com.meapet.mobile.ui.component.ErrorBubble
import com.meapet.mobile.ui.component.OverlayMenu
import com.meapet.mobile.ui.component.UndoSnackbarEffect
import com.meapet.mobile.ui.screen.settings.SettingsScreen
import com.meapet.mobile.viewmodel.ChatEvent
import com.meapet.mobile.viewmodel.ChatViewModel
import java.util.Locale
import kotlinx.coroutines.delay

/** 内部页面导航。 */
private enum class Page { CHAT, SETTINGS }

/**
 * 聊天界面入口。
 *
 * 内部管理 CHAT / SETTINGS 页面切换，带滑动过渡动画。设置页内部的二级子页
 * （含隐私政策全文）由 SettingsScreen 自己持有。
 */
@Composable
fun ChatScreenContent(
    displayMode: String = SettingsKeys.Defaults.DISPLAY_MODE,
    isDeskBuddyEyes: Boolean = false,
    onToggleImmersiveMode: () -> Unit = {},
    onToggleOverlay: () -> Unit = {},
    chatViewModel: ChatViewModel = viewModel()
) {
    var currentPage by remember { mutableStateOf(Page.CHAT) }
    val isImmersive = displayMode == SettingsKeys.DISPLAY_MODE_IMMERSIVE

    // 后台切前台时固定刷新一次聊天历史：悬浮窗期间对话发生在共享的会话里，
    // 主界面内存状态不会自动同步。ON_RESUME 每次前台都会触发（首次启动时
    // observer 已在 RESUMED 之后注册，由 ViewModel 初始化加载兜底）。
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                chatViewModel.reloadHistory()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // 在设置页时拦截系统返回键 → 回到聊天页。
    // 设置页内部的子页返回由 SettingsScreen 自己的 BackHandler 处理（内层优先）。
    BackHandler(enabled = currentPage == Page.SETTINGS) {
        currentPage = Page.CHAT
    }

    // 切换页面时同步触摸分区开关（设置页内禁止穿透）——经 ViewModel 访问领域单例
    LaunchedEffect(currentPage) {
        chatViewModel.updateZoneTouchEnabled(currentPage == Page.CHAT)
        if (currentPage != Page.CHAT) {
            Live2dDelegate.getInstance().touchExclusionTopY = Float.MAX_VALUE
        }
    }

    AnimatedContent(
        targetState = currentPage,
        transitionSpec = {
            val forward = targetState.ordinal > initialState.ordinal
            if (forward) {
                // 进入深层页面：新页从右滑入，当前页向左滑出
                (slideInHorizontally { width -> width } + fadeIn())
                    .togetherWith(slideOutHorizontally { width -> -width / 3 } + fadeOut())
            } else {
                // 返回浅层页面：新页从左滑入，当前页向右滑出
                (slideInHorizontally { width -> -width } + fadeIn())
                    .togetherWith(slideOutHorizontally { width -> width / 3 } + fadeOut())
            }
        },
        label = "pageTransition"
    ) { page ->
        when (page) {
            Page.SETTINGS -> SettingsScreen(
                onBack = { currentPage = Page.CHAT },
                onExitApp = {
                    // 取消数据采集授权后需立即终止进程：友盟 SDK 有独立上报线程，
                    // 仅 finish 页面无法保证其立即停止，kill 是隐私合规的兜底
                    exitAppSilently()
                },
                onToggleOverlay = onToggleOverlay
            )

            Page.CHAT -> ChatPage(
                chatViewModel = chatViewModel,
                isImmersive = isImmersive,
                isDeskBuddyEyes = isDeskBuddyEyes,
                onToggleImmersiveMode = onToggleImmersiveMode,
                onToggleOverlay = onToggleOverlay,
                onOpenSettings = { currentPage = Page.SETTINGS }
            )
        }
    }
}

/**
 * 聊天主页面。
 */
@Composable
private fun ChatPage(
    chatViewModel: ChatViewModel,
    isImmersive: Boolean,
    isDeskBuddyEyes: Boolean,
    onToggleImmersiveMode: () -> Unit,
    onToggleOverlay: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val state by chatViewModel.state.collectAsState()
    val listState = rememberLazyListState()
    val snackbarHostState = remember { SnackbarHostState() }

    DisposableEffect(isImmersive, isDeskBuddyEyes) {
        if (!isImmersive && !isDeskBuddyEyes) {
            Live2dDelegate.getInstance().touchExclusionTopY = Float.MAX_VALUE
        }
        onDispose {
            Live2dDelegate.getInstance().touchExclusionTopY = Float.MAX_VALUE
        }
    }

    // 破坏性操作是「立即执行 + 可撤销」：执行结果与撤销快照都在
    // state.pendingUndo 里，本页只负责把撤销条显示出来。
    UndoSnackbarEffect(
        pending = state.pendingUndo,
        hostState = snackbarHostState,
        onUndo = { chatViewModel.undoPending() }
    )

    // 主页聊天气泡透明度：订阅设置流（默认 1.0 不透明），实时反映设置页的滑杆
    val context = LocalContext.current
    val bubbleAlphaFlow = remember(context) {
        (context.applicationContext as MeaPetApplication).container.settingsManager
            .chatBubbleAlphaFlow
    }
    val bubbleAlphaState = bubbleAlphaFlow.collectAsState(initial = SettingsKeys.Defaults.CHAT_BUBBLE_ALPHA)
    val bubbleAlpha = bubbleAlphaState.value.toFloat()

    // Visual-novel dialogue bubble in Immersive or Desk Buddy OLED mode: displays webhook notifications, tap reactions, or replies
    val showVnBubble = isImmersive || isDeskBuddyEyes
    var deskVnBubble by remember { mutableStateOf<CharacterBubbleUi?>(null) }
    var lastHandledSystemId by remember { mutableStateOf<String?>(null) }
    var lastHandledAssistantId by remember {
        mutableStateOf(state.messages.lastOrNull { it.role == ChatRole.assistant }?.id)
    }

    val characterDisplayName = remember(state.messages.size, isImmersive, isDeskBuddyEyes) {
        Live2dManager.getInstance().activeSpec.displayName
            .removeSuffix(" (2D)")
            .ifBlank { "Mea" }
    }

    val latestSystemMsg = state.messages.lastOrNull { it.role == ChatRole.system }
    val latestAssistantMsg = state.messages.lastOrNull { it.role == ChatRole.assistant }

    LaunchedEffect(showVnBubble, latestSystemMsg?.id, latestSystemMsg?.content) {
        if (!showVnBubble) {
            deskVnBubble = null
            lastHandledSystemId = latestSystemMsg?.id
            return@LaunchedEffect
        }
        if (latestSystemMsg != null && latestSystemMsg.id != lastHandledSystemId) {
            lastHandledSystemId = latestSystemMsg.id
            deskVnBubble = CharacterBubbleUi(
                id = latestSystemMsg.id,
                sender = characterDisplayName,
                text = latestSystemMsg.content,
                isTelegram = false
            )
        } else if (latestSystemMsg == null && deskVnBubble?.id == lastHandledSystemId) {
            deskVnBubble = null
        }
    }

    LaunchedEffect(
        showVnBubble,
        latestAssistantMsg?.id,
        latestAssistantMsg?.content,
        latestAssistantMsg?.isStreaming
    ) {
        if (!showVnBubble) {
            lastHandledAssistantId = latestAssistantMsg?.id
            return@LaunchedEffect
        }
        if (latestAssistantMsg != null && latestAssistantMsg.content.isNotBlank()) {
            val isNewReply = latestAssistantMsg.id != lastHandledAssistantId
            val isUpdatingCurrentVn = deskVnBubble?.id == latestAssistantMsg.id
            if (isNewReply || isUpdatingCurrentVn) {
                lastHandledAssistantId = latestAssistantMsg.id
                deskVnBubble = CharacterBubbleUi(
                    id = latestAssistantMsg.id,
                    sender = characterDisplayName,
                    text = latestAssistantMsg.content,
                    isTelegram = latestAssistantMsg.isFromTelegram
                )
            }
        }
    }

    LaunchedEffect(deskVnBubble?.id, deskVnBubble?.text, latestAssistantMsg?.isStreaming) {
        val active = deskVnBubble ?: return@LaunchedEffect
        val isActiveStreaming = latestAssistantMsg?.id == active.id && latestAssistantMsg.isStreaming
        if (!isActiveStreaming) {
            delay(if (active.isTelegram) 45_000L else 10_000L)
            if (deskVnBubble?.id == active.id) {
                deskVnBubble = null
            }
        }
    }

    val activeCharacterBubble = if (showVnBubble) {
        state.characterBubble ?: deskVnBubble
    } else {
        state.characterBubble
    }

    // Periodic Desk Buddy proactive Alita check-in while screen stays open
    LaunchedEffect(isDeskBuddyEyes) {
        if (!isDeskBuddyEyes) return@LaunchedEffect
        delay(35_000L)
        while (true) {
            chatViewModel.onEvent(ChatEvent.TriggerAlitaCheckIn(manual = false))
            delay(240_000L)
        }
    }

    // Pomodoro 25-min Focus countdown ticker
    LaunchedEffect(state.deskBuddyFocusRunning) {
        while (state.deskBuddyFocusRunning) {
            delay(1_000L)
            chatViewModel.onEvent(ChatEvent.TickDeskBuddyFocus)
        }
    }

    // Weather & day reminders sync (on Desk Buddy entry/city change and every 30 min)
    LaunchedEffect(isDeskBuddyEyes, state.deskBuddyWeatherCity) {
        if (!isDeskBuddyEyes) return@LaunchedEffect
        while (true) {
            chatViewModel.onEvent(ChatEvent.RefreshWeatherAndReminders)
            delay(30 * 60_000L)
        }
    }

    // Periodic wellness reminders: 20-20-20 eye rest every 20 min, alternating with hydration
    LaunchedEffect(isDeskBuddyEyes, state.deskBuddyWellnessEnabled) {
        if (!isDeskBuddyEyes || !state.deskBuddyWellnessEnabled) return@LaunchedEffect
        var step = 0
        while (true) {
            delay(20 * 60_000L)
            val isHydration = (step % 2) == 1
            step++
            chatViewModel.onEvent(ChatEvent.TriggerWellnessCheck(isHydration = isHydration))
        }
    }

    // Runtime permission launchers for Mic (RECORD_AUDIO) and Android Calendar (READ_CALENDAR)
    var pendingBeatEnableAfterPerm by remember { mutableStateOf(false) }
    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val enableBeat = pendingBeatEnableAfterPerm
        pendingBeatEnableAfterPerm = false
        chatViewModel.onEvent(ChatEvent.SetDeskBuddyMicActive(granted))
        if (granted && enableBeat && !state.deskBuddyBeatVisualizer) {
            chatViewModel.onEvent(ChatEvent.ToggleDeskBuddyBeatVisualizer)
        }
    }
    val calendarPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            chatViewModel.onEvent(ChatEvent.RefreshWeatherAndReminders)
        }
    }

    // Ambient Mic RMS monitor + sound-wake listener (active only when Desk Buddy + Mic toggled on)
    DisposableEffect(isDeskBuddyEyes, state.deskBuddyMicActive) {
        val hasPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!isDeskBuddyEyes || !state.deskBuddyMicActive || !hasPerm) {
            Live2dManager.getInstance().let { mgr ->
                mgr.deskBuddyMicLevel = 0f
                mgr.deskBuddyBeatLevel = 0f
            }
            onDispose { }
        } else {
            val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
            val monitor = DeskBuddyMicMonitor()
            var speechRecognizer: SpeechRecognizer? = null
            var listeningVoice = false
            var disposed = false

            fun startAmbientLoop() {
                if (disposed) return
                monitor.start(
                    onLevel = { lvl ->
                        Live2dManager.getInstance().deskBuddyMicLevel = lvl
                    },
                    onBeat = { beat ->
                        Live2dManager.getInstance().deskBuddyBeatLevel = beat
                    },
                    onLoudNoise = {
                        mainHandler.post {
                            if (disposed) return@post
                            val mgr = Live2dManager.getInstance()
                            if (mgr.deskBuddyGuardArmed) {
                                mgr.triggerGuardAlert(isAudioTrigger = true)
                            }
                        }
                    },
                    onSoundWake = {
                        mainHandler.post {
                            if (disposed || listeningVoice) return@post
                            val mgr = Live2dManager.getInstance()
                            mgr.triggerTapEmotion(Live2dEmotion.EMOTION_CURIOSITE)
                            DeskBuddySoundEngine.play(DeskBuddyBeepType.MIC_WAKE, bypassCooldown = true)

                            if (state.hasApiKey && SpeechRecognizer.isRecognitionAvailable(context)) {
                                listeningVoice = true
                                monitor.stop()
                                try {
                                    val sr = SpeechRecognizer.createSpeechRecognizer(context)
                                    speechRecognizer = sr
                                    sr.setRecognitionListener(object : RecognitionListener {
                                        override fun onReadyForSpeech(params: Bundle?) = Unit
                                        override fun onBeginningOfSpeech() = Unit
                                        override fun onRmsChanged(rmsdB: Float) {
                                            val norm = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                                            Live2dManager.getInstance().deskBuddyMicLevel = norm
                                        }
                                        override fun onBufferReceived(buffer: ByteArray?) = Unit
                                        override fun onEndOfSpeech() = Unit
                                        override fun onError(error: Int) {
                                            listeningVoice = false
                                            try { sr.destroy() } catch (_: Exception) {}
                                            if (speechRecognizer === sr) speechRecognizer = null
                                            chatViewModel.onEvent(ChatEvent.TriggerMicWakeReaction)
                                            startAmbientLoop()
                                        }
                                        override fun onResults(results: Bundle?) {
                                            listeningVoice = false
                                            val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                                                ?.firstOrNull()
                                                ?.trim()
                                                .orEmpty()
                                            try { sr.destroy() } catch (_: Exception) {}
                                            if (speechRecognizer === sr) speechRecognizer = null
                                            if (text.isNotEmpty()) {
                                                chatViewModel.onEvent(ChatEvent.SendMessage(text))
                                            } else {
                                                chatViewModel.onEvent(ChatEvent.TriggerMicWakeReaction)
                                            }
                                            startAmbientLoop()
                                        }
                                        override fun onPartialResults(partialResults: Bundle?) = Unit
                                        override fun onEvent(eventType: Int, params: Bundle?) = Unit
                                    })
                                    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                        putExtra(
                                            RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                                            RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                                        )
                                        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
                                        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                                    }
                                    sr.startListening(intent)
                                } catch (_: Exception) {
                                    listeningVoice = false
                                    chatViewModel.onEvent(ChatEvent.TriggerMicWakeReaction)
                                    startAmbientLoop()
                                }
                            } else {
                                chatViewModel.onEvent(ChatEvent.TriggerMicWakeReaction)
                            }
                        }
                    }
                )
            }

            startAmbientLoop()
            onDispose {
                disposed = true
                monitor.stop()
                Live2dManager.getInstance().let { mgr ->
                    mgr.deskBuddyMicLevel = 0f
                    mgr.deskBuddyBeatLevel = 0f
                }
                mainHandler.post {
                    try {
                        speechRecognizer?.destroy()
                    } catch (_: Exception) {}
                    speechRecognizer = null
                }
            }
        }
    }

    // 新消息或错误卡片出现时自动滚动到底部。
    // 错误卡片是列表末尾的额外 item，所以它出现时也要滚一次，否则用户看不到重试按钮。
    LaunchedEffect(state.messages.size, state.error, isImmersive, isDeskBuddyEyes) {
        val lastIndex = state.messages.size - 1 + if (state.error != null) 1 else 0
        if (lastIndex >= 0) {
            listState.animateScrollToItem(lastIndex)
        }
    }

    // 启动静默更新提示：有新版本时底部轻提示，可点「查看」打开 GitHub Release
    val uriHandler = LocalUriHandler.current
    val viewLabel = stringResource(R.string.action_view)
    LaunchedEffect(state.updateNotice) {
        val notice = state.updateNotice ?: return@LaunchedEffect
        val result = snackbarHostState.showSnackbar(
            message = notice.message,
            actionLabel = viewLabel,
            duration = SnackbarDuration.Long,
            withDismissAction = true
        )
        if (result == SnackbarResult.ActionPerformed) {
            // 防御：无浏览器/URL 异常时静默忽略，不影响主流程
            try {
                uriHandler.openUri(notice.url)
            } catch (_: Exception) {
                // ignore
            }
        }
        chatViewModel.onEvent(ChatEvent.DismissUpdateNotice)
    }

    // 整页躲开软键盘：输入栏、撤销条、消息列表都随键盘收窄（窗口不再替我们
    // resize/pan，见 MainActivity 的 edge-to-edge 说明）
    Box(modifier = Modifier.fillMaxSize().imePadding()) {
        if (isImmersive) {
            // ── Immersive Mode: Bottom floating glassmorphism chat panel over full-height character ──
            ImmersiveBottomChatPanel(
                state = state,
                listState = listState,
                bubbleAlpha = bubbleAlpha,
                onInputChange = { chatViewModel.onEvent(ChatEvent.UpdateInput(it)) },
                onSend = { chatViewModel.onEvent(ChatEvent.SendMessage(state.inputText)) },
                onDismissError = { chatViewModel.onEvent(ChatEvent.DismissError) },
                onRetry = { chatViewModel.onEvent(ChatEvent.RetryLastMessage) },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .onGloballyPositioned { coords ->
                        Live2dDelegate.getInstance().touchExclusionTopY = coords.boundsInWindow().top
                    }
            )
        } else if (isDeskBuddyEyes) {
            // ── Desk Buddy OLED Normal Mode: Pure-black top zone for eyes, notification bubble & reply chat below ──
            Column(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(0.35f)
                )
                Column(
                    modifier = Modifier
                        .weight(0.65f)
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = 0.0f),
                                    Color.Black.copy(alpha = 0.88f),
                                    Color.Black
                                )
                            )
                        )
                        .onGloballyPositioned { coords ->
                            Live2dDelegate.getInstance().touchExclusionTopY = coords.boundsInWindow().top
                        }
                ) {
                    AnimatedVisibility(
                        visible = activeCharacterBubble != null,
                        enter = fadeIn() + scaleIn(initialScale = 0.94f),
                        exit = fadeOut() + scaleOut(targetScale = 0.94f),
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                    ) {
                        activeCharacterBubble?.let { bubble ->
                            CharacterDialogueBubble(
                                bubble = bubble,
                                darkOled = true,
                                pointerUp = true,
                                onDismiss = {
                                    if (state.characterBubble?.id == bubble.id) {
                                        chatViewModel.onEvent(ChatEvent.DismissCharacterBubble)
                                    }
                                    if (deskVnBubble?.id == bubble.id) {
                                        deskVnBubble = null
                                    }
                                }
                            )
                        }
                    }

                    DeskBuddyQuickHudBar(
                        state = state,
                        onToggleClock = { chatViewModel.onEvent(ChatEvent.ToggleDeskBuddyClock) },
                        onCycleStyle = { chatViewModel.onEvent(ChatEvent.CycleDeskBuddyStyle) },
                        onCycleColor = { chatViewModel.onEvent(ChatEvent.CycleDeskBuddyOledColor) },
                        onCycleAccessory = { chatViewModel.onEvent(ChatEvent.CycleDeskBuddyAccessory) },
                        onToggleAutoSwitch = { chatViewModel.onEvent(ChatEvent.ToggleDeskBuddyAutoSwitch) },
                        onToggleGuard = { chatViewModel.onEvent(ChatEvent.ToggleDeskBuddyGuard) },
                        onToggleBeat = {
                            if (state.deskBuddyBeatVisualizer) {
                                chatViewModel.onEvent(ChatEvent.ToggleDeskBuddyBeatVisualizer)
                            } else {
                                val granted = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                if (granted) {
                                    chatViewModel.onEvent(ChatEvent.ToggleDeskBuddyBeatVisualizer)
                                } else {
                                    pendingBeatEnableAfterPerm = true
                                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            }
                        },
                        onTriggerWellness = { chatViewModel.onEvent(ChatEvent.TriggerWellnessCheck()) },
                        onToggleMic = {
                            if (state.deskBuddyMicActive) {
                                chatViewModel.onEvent(ChatEvent.SetDeskBuddyMicActive(false))
                            } else {
                                val granted = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                if (granted) {
                                    chatViewModel.onEvent(ChatEvent.SetDeskBuddyMicActive(true))
                                } else {
                                    pendingBeatEnableAfterPerm = false
                                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            }
                        },
                        onTriggerBriefing = { chatViewModel.onEvent(ChatEvent.TriggerDeskBuddyBriefing) },
                        onOpenReminders = { chatViewModel.onEvent(ChatEvent.OpenRemindersDialog) },
                        onCycleActivity = { chatViewModel.onEvent(ChatEvent.CycleDeskBuddyActivity()) },
                        onSwitchToAlita = { chatViewModel.onEvent(ChatEvent.SwitchDeskBuddyAndAlita) },
                        onToggleFocus = { chatViewModel.onEvent(ChatEvent.ToggleDeskBuddyFocus) },
                        onResetFocus = { chatViewModel.onEvent(ChatEvent.ResetDeskBuddyFocus) },
                        onTriggerCheckIn = { chatViewModel.onEvent(ChatEvent.TriggerAlitaCheckIn(manual = true)) }
                    )

                    MessageList(
                        state = state,
                        listState = listState,
                        bubbleAlpha = bubbleAlpha,
                        glassmorphism = true,
                        onDismissError = { chatViewModel.onEvent(ChatEvent.DismissError) },
                        onRetry = { chatViewModel.onEvent(ChatEvent.RetryLastMessage) },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp)
                    )

                    ChatInputBar(
                        inputText = state.inputText,
                        onInputChange = { chatViewModel.onEvent(ChatEvent.UpdateInput(it)) },
                        onSend = { chatViewModel.onEvent(ChatEvent.SendMessage(state.inputText)) },
                        isLoading = state.isLoading,
                        glassmorphism = true
                    )
                }
            }
        } else {
            // ── Normal Mode: Classic full-screen MessageList + Bottom ChatInputBar ──
            MessageList(
                state = state,
                listState = listState,
                bubbleAlpha = bubbleAlpha,
                glassmorphism = false,
                onDismissError = { chatViewModel.onEvent(ChatEvent.DismissError) },
                onRetry = { chatViewModel.onEvent(ChatEvent.RetryLastMessage) },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = 88.dp)
                    .padding(horizontal = 4.dp, vertical = 8.dp)
            )

            ChatInputBar(
                inputText = state.inputText,
                onInputChange = { chatViewModel.onEvent(ChatEvent.UpdateInput(it)) },
                onSend = { chatViewModel.onEvent(ChatEvent.SendMessage(state.inputText)) },
                isLoading = state.isLoading,
                glassmorphism = false,
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }

        // ── Layer 2: 顶部菜单与角色对话气泡 (Visual Novel style above character) ──
        AnimatedVisibility(
            visible = activeCharacterBubble != null && (isImmersive || !isDeskBuddyEyes),
            enter = fadeIn() + scaleIn(initialScale = 0.9f),
            exit = fadeOut() + scaleOut(targetScale = 0.9f),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = if (isImmersive) 48.dp else 56.dp, start = 20.dp, end = 64.dp)
        ) {
            activeCharacterBubble?.let { bubble ->
                CharacterDialogueBubble(
                    bubble = bubble,
                    darkOled = isImmersive || isDeskBuddyEyes,
                    pointerUp = false,
                    onDismiss = {
                        if (state.characterBubble?.id == bubble.id) {
                            chatViewModel.onEvent(ChatEvent.DismissCharacterBubble)
                        }
                        if (deskVnBubble?.id == bubble.id) {
                            deskVnBubble = null
                        }
                    }
                )
            }
        }

        val showReturnDeskBuddyChip = !isDeskBuddyEyes && (
            state.activeLive2dModelId == Live2dModelStore.ALITA_FACE_MODEL_ID ||
                state.activeLive2dModelId == Live2dModelStore.ALITA_SPRITE_MODEL_ID
            )
        if (showReturnDeskBuddyChip) {
            DeskBuddyHudChip(
                label = stringResource(R.string.desk_buddy_hud_return),
                active = true,
                onClick = { chatViewModel.onEvent(ChatEvent.SwitchDeskBuddyAndAlita) },
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(top = 12.dp, start = 12.dp)
            )
        }

        OverlayMenu(
            onToggleOverlay = onToggleOverlay,
            isImmersive = isImmersive,
            onToggleImmersive = onToggleImmersiveMode,
            onClearConversation = {
                // 立即清空，随后由撤销条给一次反悔机会（见 UndoSnackbarEffect）
                chatViewModel.onEvent(ChatEvent.ClearConversation)
            },
            onShowMemories = {
                chatViewModel.onEvent(ChatEvent.ShowMemories)
            },
            onSettings = onOpenSettings,
            modifier = Modifier.align(Alignment.TopEnd)
        )

        // ── Layer 4: Snackbar（提示 + 破坏性操作的二次确认） ──
        // 动作文案跟随主题 primary，见 AppSnackbarHost
        AppSnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = if (isImmersive) 108.dp else 100.dp)
        )

        // ── Layer 5: 记忆查看对话框 ──
        state.memoryDialog?.let { dialog ->
            MemoryDialog(
                dialog = dialog,
                onDismiss = { chatViewModel.onEvent(ChatEvent.DismissMemories) },
                onDeleteMemory = { id -> chatViewModel.onEvent(ChatEvent.DeleteMemory(id)) },
                onClearAll = {
                    // 先关对话框再清空：撤销条在主窗口，Dialog 是独立窗口且带遮罩，
                    // 不关掉它提示条会被压在后面看不见也点不到
                    chatViewModel.onEvent(ChatEvent.DismissMemories)
                    chatViewModel.onEvent(ChatEvent.ClearMemory)
                }
            )
        }

        // ── Layer 6: Desk Buddy Weather & Day Reminders Dialog ──
        if (state.showRemindersDialog) {
            DeskBuddyRemindersDialog(
                state = state,
                hasCalendarPermission = DeskBuddyCalendarHelper.hasCalendarPermission(context),
                onRequestCalendarPermission = {
                    calendarPermissionLauncher.launch(Manifest.permission.READ_CALENDAR)
                },
                onAddReminder = { title, hm ->
                    chatViewModel.onEvent(ChatEvent.AddQuickReminder(title, hm))
                },
                onToggleReminder = { id ->
                    chatViewModel.onEvent(ChatEvent.ToggleQuickReminder(id))
                },
                onDeleteReminder = { id ->
                    chatViewModel.onEvent(ChatEvent.DeleteQuickReminder(id))
                },
                onTriggerBriefing = {
                    chatViewModel.onEvent(ChatEvent.DismissRemindersDialog)
                    chatViewModel.onEvent(ChatEvent.TriggerDeskBuddyBriefing)
                },
                onRefresh = {
                    chatViewModel.onEvent(ChatEvent.RefreshWeatherAndReminders)
                },
                onDismiss = {
                    chatViewModel.onEvent(ChatEvent.DismissRemindersDialog)
                }
            )
        }
    }
}

/**
 * Floating translucent glassmorphism chat container anchored at the bottom of the screen
 * in Fullscreen Immersive mode so messages remain readable without losing sight of the character.
 */
@Composable
private fun ImmersiveBottomChatPanel(
    state: ChatUiState,
    listState: LazyListState,
    bubbleAlpha: Float,
    onInputChange: (String) -> Unit,
    onSend: () -> Unit,
    onDismissError: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    val panelShape = RoundedCornerShape(24.dp)
    val panelBrush = Brush.verticalGradient(
        colors = listOf(
            Color(0xFF0B0E17).copy(alpha = 0.42f),
            Color(0xFF0F1420).copy(alpha = 0.68f)
        )
    )
    val hasHistoryContent = state.messages.isNotEmpty() || state.isLoading || state.error != null

    Column(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 520.dp)
            .clip(panelShape)
            .background(panelBrush)
            .border(1.dp, Color.White.copy(alpha = 0.16f), panelShape)
            .padding(top = 6.dp, bottom = 4.dp)
    ) {
        if (hasHistoryContent) {
            MessageList(
                state = state,
                listState = listState,
                bubbleAlpha = bubbleAlpha,
                glassmorphism = true,
                onDismissError = onDismissError,
                onRetry = onRetry,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp, max = 216.dp)
                    .padding(horizontal = 2.dp)
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.chat_empty_hint).replace('\n', ' '),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.68f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        ChatInputBar(
            inputText = state.inputText,
            onInputChange = onInputChange,
            onSend = onSend,
            isLoading = state.isLoading,
            glassmorphism = true
        )
    }
}

/** 消息列表：空态提示 + 消息气泡 + 加载中。 */
@Composable
private fun MessageList(
    state: ChatUiState,
    listState: LazyListState,
    bubbleAlpha: Float,
    glassmorphism: Boolean,
    onDismissError: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    // 兜底去重：消息列表出现重复 id 一定是上游 bug，但 LazyColumn 撞到重复 key 是
    // 直接抛 IllegalArgumentException 崩掉整个应用（不是渲染错乱），代价过高，
    // 所以在唯一的消费点加一道保险。真正的修复始终在产生 state 的地方。
    val uniqueMessages = remember(state.messages) { state.messages.distinctBy { it.id } }

    LazyColumn(
        state = listState,
        modifier = modifier,
        contentPadding = PaddingValues(vertical = if (glassmorphism) 4.dp else 8.dp),
        verticalArrangement = Arrangement.Bottom
    ) {
        if (!glassmorphism && state.messages.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.chat_empty_hint),
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                    )
                }
            }
        }

        // 兜底去重见函数开头 uniqueMessages
        items(
            items = uniqueMessages,
            key = { it.id }
        ) { message ->
            ChatBubble(message = message, alpha = bubbleAlpha, glassmorphism = glassmorphism)
        }

        if (state.isLoading) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(if (glassmorphism) 8.dp else 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.chat_thinking),
                        color = if (glassmorphism) {
                            Color.White.copy(alpha = 0.78f)
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                        }
                    )
                }
            }
        }

        // 错误卡片跟在最后一条消息之后，随对话一起滚动。
        // 只从 state.error 渲染，不进 messages，因此不会被写入会话历史。
        state.error?.let { message ->
            item(key = "error-bubble") {
                ErrorBubble(
                    message = message,
                    onDismiss = onDismissError,
                    onRetry = onRetry,
                    alpha = bubbleAlpha
                )
            }
        }
    }
}


/**
 * 记忆查看对话框：统计 + 条目列表 + 单条删除 + 清除全部。
 *
 * 「清除全部」只上报点击（[onClearAll]）：清空与撤销条都由页面负责，
 * 本对话框不自己维护任何确认态——对话框是独立窗口，在这里做确认反而
 * 会被自己的遮罩挡住提示条。
 */
@Composable
private fun MemoryDialog(
    dialog: MemoryDialogUi,
    onDismiss: () -> Unit,
    onDeleteMemory: (String) -> Unit,
    onClearAll: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            modifier = Modifier
                .padding(horizontal = 24.dp, vertical = 48.dp)
                .widthIn(max = 420.dp)
                .fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 12.dp)
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(stringResource(R.string.memory_dialog_title), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))

                val stats = dialog.stats
                Text(
                    text = if (dialog.isMemoryEnabled) {
                        stringResource(
                            R.string.memory_stats_summary,
                            stats.totalCount,
                            stats.shortTermCount,
                            stats.longTermCount,
                            stats.factualsCount
                        )
                    } else {
                        stringResource(R.string.memory_disabled_hint)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(Modifier.height(10.dp))
                HorizontalDivider()
                Spacer(Modifier.height(6.dp))

                if (dialog.memories.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.memory_empty_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 380.dp)
                    ) {
                        items(items = dialog.memories, key = { it.id }) { memory ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = memory.content,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    val typeLabel = memoryTypeLabel(memory.type)
                                    val importanceLabel = stringResource(
                                        R.string.memory_importance,
                                        (memory.importance * 100).toInt()
                                    )
                                    val keywordsLabel = if (memory.keywords.isNotEmpty()) {
                                        " · " + stringResource(
                                            R.string.memory_keywords,
                                            memory.keywords.joinToString(", ")
                                        )
                                    } else {
                                        ""
                                    }
                                    Text(
                                        text = "$typeLabel · $importanceLabel$keywordsLabel",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                                    )
                                }
                                TextButton(onClick = { onDeleteMemory(memory.id) }) {
                                    Text(
                                        stringResource(R.string.action_delete),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            }
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    TextButton(
                        onClick = onClearAll,
                        enabled = dialog.memories.isNotEmpty()
                    ) {
                        Text(stringResource(R.string.action_clear_all))
                    }
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.action_close))
                    }
                }
            }
        }
    }
}

/** Speech bubble displayed near the Live2D character or Desk Buddy eyes (visual-novel / notification style). */
@Composable
private fun CharacterDialogueBubble(
    bubble: CharacterBubbleUi,
    darkOled: Boolean = false,
    pointerUp: Boolean = false,
    onDismiss: () -> Unit
) {
    val containerColor = if (darkOled) {
        Color(0xFF0E1524).copy(alpha = 0.90f)
    } else {
        MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)
    }
    val textColor = if (darkOled) Color.White else MaterialTheme.colorScheme.onSurface
    val dismissTint = if (darkOled) Color.White.copy(alpha = 0.75f) else MaterialTheme.colorScheme.onSurfaceVariant
    val borderStroke = if (darkOled) BorderStroke(1.dp, Color(0xFF38BDF8).copy(alpha = 0.42f)) else null

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        if (pointerUp) {
            Canvas(modifier = Modifier.size(width = 18.dp, height = 9.dp)) {
                val path = Path().apply {
                    moveTo(0f, size.height)
                    lineTo(size.width / 2f, 0f)
                    lineTo(size.width, size.height)
                    close()
                }
                drawPath(path = path, color = containerColor)
            }
        }
        Surface(
            modifier = Modifier.widthIn(min = 180.dp, max = 330.dp),
            shape = RoundedCornerShape(18.dp),
            color = containerColor,
            border = borderStroke,
            tonalElevation = if (darkOled) 0.dp else 6.dp,
            shadowElevation = if (darkOled) 8.dp else 6.dp
        ) {
            Column(modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = if (bubble.isTelegram) {
                            "${stringResource(R.string.chat_telegram_badge)} · ${bubble.sender}"
                        } else {
                            bubble.sender
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (darkOled) Color(0xFF38BDF8) else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(4.dp))
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(24.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_close),
                            contentDescription = stringResource(R.string.chat_dialogue_dismiss),
                            tint = dismissTint,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
                Text(
                    text = bubble.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = textColor,
                    maxLines = if (darkOled) 4 else Int.MAX_VALUE,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(end = 8.dp)
                )
            }
        }
        if (!pointerUp) {
            // Downward pointer tail toward the Live2D character
            Canvas(modifier = Modifier.size(width = 18.dp, height = 9.dp)) {
                val path = Path().apply {
                    moveTo(0f, 0f)
                    lineTo(size.width / 2f, size.height)
                    lineTo(size.width, 0f)
                    close()
                }
                drawPath(path = path, color = containerColor)
            }
        }
    }
}

@Composable
private fun memoryTypeLabel(type: MemoryType): String = stringResource(
    when (type) {
        MemoryType.SHORT_TERM -> R.string.memory_type_short_term
        MemoryType.LONG_TERM -> R.string.memory_type_long_term
        MemoryType.CORE_TRAIT -> R.string.memory_type_core_trait
        MemoryType.FACTUAL -> R.string.memory_type_factual
    }
)

@Composable
private fun DeskBuddyQuickHudBar(
    state: ChatUiState,
    onToggleClock: () -> Unit,
    onCycleStyle: () -> Unit,
    onCycleColor: () -> Unit,
    onCycleAccessory: () -> Unit,
    onToggleAutoSwitch: () -> Unit,
    onToggleGuard: () -> Unit,
    onToggleBeat: () -> Unit,
    onTriggerWellness: () -> Unit,
    onToggleMic: () -> Unit,
    onTriggerBriefing: () -> Unit,
    onOpenReminders: () -> Unit,
    onCycleActivity: () -> Unit,
    onSwitchToAlita: () -> Unit,
    onToggleFocus: () -> Unit,
    onResetFocus: () -> Unit,
    onTriggerCheckIn: () -> Unit
) {
    val langCode = Locale.getDefault().language.ifBlank { "fr" }
    val baseStyle = when (state.activeLive2dModelId) {
        Live2dModelStore.DESK_BUDDY_PIXEL_MODEL_ID -> DeskBuddyStyle.PIXEL_OLED
        Live2dModelStore.DESK_BUDDY_ALITA_EYES_MODEL_ID -> DeskBuddyStyle.ALITA_CYBER_EYES
        else -> DeskBuddyStyle.VECTOR_SMOOTH
    }
    val preferredAccent = DeskBuddyAccent.fromPref(state.deskBuddyOledColor)
    val effectivePhase = DeskBuddyCompanionEngine.resolveVisualPhase(
        baseStyle = baseStyle,
        nowMs = 0L,
        autoSwitchEnabled = false,
        manualStyleOffset = state.deskBuddyStyleOffset,
        clockPinned = state.deskBuddyClockPinned,
        preferredAccent = preferredAccent
    )
    val styleLabel = DeskBuddyCompanionEngine.styleDisplayTag(effectivePhase.style, langCode)
    val focusTimeText = DeskBuddyCompanionEngine.formatFocusRemaining(state.deskBuddyFocusRemainingSec)
    val canResetFocus = !state.deskBuddyFocusRunning &&
        state.deskBuddyFocusRemainingSec < DeskBuddyCompanionEngine.FOCUS_DURATION_SECONDS
    val pendingReminders = state.deskBuddyReminders.count { !it.done }
    val activityLabel = when (state.deskBuddyManualActivity) {
        DeskBuddyIdleActivity.COFFEE_BREAK -> stringResource(R.string.desk_buddy_activity_coffee)
        DeskBuddyIdleActivity.MUSIC_HEADPHONES -> stringResource(R.string.desk_buddy_activity_music)
        DeskBuddyIdleActivity.COUNTING_SHEEP -> stringResource(R.string.desk_buddy_activity_sheep)
        DeskBuddyIdleActivity.WATER_GLASS,
        DeskBuddyIdleActivity.EYE_REST_20,
        null, DeskBuddyIdleActivity.NONE -> stringResource(R.string.desk_buddy_activity_auto)
    }
    val colorLabel = when (preferredAccent) {
        DeskBuddyAccent.AUTO -> stringResource(R.string.desk_buddy_color_auto)
        DeskBuddyAccent.ELECTRIC_CYAN -> stringResource(R.string.desk_buddy_color_cyan)
        DeskBuddyAccent.ESP_PERIWINKLE -> stringResource(R.string.desk_buddy_color_periwinkle)
        DeskBuddyAccent.NEON_MINT -> stringResource(R.string.desk_buddy_color_mint)
        DeskBuddyAccent.WARM_AMBER -> stringResource(R.string.desk_buddy_color_amber)
        DeskBuddyAccent.MATRIX_GREEN -> stringResource(R.string.desk_buddy_color_matrix)
        DeskBuddyAccent.CYBER_PINK -> stringResource(R.string.desk_buddy_color_pink)
    }
    val activeAccessory = DeskBuddyAccessory.fromPref(state.deskBuddyAccessory)
    val accessoryLabel = when (activeAccessory) {
        DeskBuddyAccessory.NONE -> stringResource(R.string.desk_buddy_acc_none)
        DeskBuddyAccessory.SUNGLASSES -> stringResource(R.string.desk_buddy_acc_sunglasses)
        DeskBuddyAccessory.SANTA_HAT -> stringResource(R.string.desk_buddy_acc_santa)
        DeskBuddyAccessory.HEADBAND -> stringResource(R.string.desk_buddy_acc_headband)
        DeskBuddyAccessory.CYBER_VISOR -> stringResource(R.string.desk_buddy_acc_visor)
    }
    val guardLabel = if (state.deskBuddyGuardAlertCount > 0) {
        "${stringResource(R.string.desk_buddy_hud_guard)} (!${state.deskBuddyGuardAlertCount})"
    } else {
        stringResource(R.string.desk_buddy_hud_guard)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        DeskBuddyHudChip(
            label = stringResource(R.string.desk_buddy_hud_clock),
            active = state.deskBuddyClockPinned,
            onClick = onToggleClock
        )
        DeskBuddyHudChip(
            label = guardLabel,
            active = state.deskBuddyGuardArmed,
            alertHighlight = state.deskBuddyGuardAlertActive,
            onClick = onToggleGuard
        )
        DeskBuddyHudChip(
            label = stringResource(R.string.desk_buddy_hud_beat),
            active = state.deskBuddyBeatVisualizer,
            onClick = onToggleBeat
        )
        DeskBuddyHudChip(
            label = stringResource(R.string.desk_buddy_hud_mic),
            active = state.deskBuddyMicActive,
            onClick = onToggleMic
        )
        DeskBuddyHudChip(
            label = stringResource(R.string.desk_buddy_hud_color, colorLabel),
            active = preferredAccent != DeskBuddyAccent.AUTO,
            onClick = onCycleColor
        )
        DeskBuddyHudChip(
            label = stringResource(R.string.desk_buddy_hud_accessory, accessoryLabel),
            active = activeAccessory != DeskBuddyAccessory.NONE,
            onClick = onCycleAccessory
        )
        DeskBuddyHudChip(
            label = stringResource(R.string.desk_buddy_hud_wellness),
            active = state.deskBuddyWellnessEnabled,
            onClick = onTriggerWellness
        )
        DeskBuddyHudChip(
            label = stringResource(R.string.desk_buddy_hud_briefing),
            active = false,
            onClick = onTriggerBriefing
        )
        DeskBuddyHudChip(
            label = if (pendingReminders > 0) {
                "${stringResource(R.string.desk_buddy_hud_reminders)} ($pendingReminders)"
            } else {
                stringResource(R.string.desk_buddy_hud_reminders)
            },
            active = pendingReminders > 0,
            onClick = onOpenReminders
        )
        DeskBuddyHudChip(
            label = stringResource(R.string.desk_buddy_hud_activity, activityLabel),
            active = state.deskBuddyManualActivity != null,
            onClick = onCycleActivity
        )
        DeskBuddyHudChip(
            label = stringResource(R.string.desk_buddy_hud_style, styleLabel),
            active = state.deskBuddyStyleOffset != 0,
            onClick = onCycleStyle
        )
        DeskBuddyHudChip(
            label = stringResource(R.string.desk_buddy_hud_auto),
            active = state.deskBuddyAutoSwitch,
            onClick = onToggleAutoSwitch
        )
        DeskBuddyHudChip(
            label = stringResource(R.string.desk_buddy_hud_alita),
            active = false,
            onClick = onSwitchToAlita
        )
        DeskBuddyHudChip(
            label = stringResource(R.string.desk_buddy_hud_focus, focusTimeText),
            active = state.deskBuddyFocusRunning,
            onClick = onToggleFocus
        )
        if (canResetFocus) {
            DeskBuddyHudChip(
                label = "↺",
                active = false,
                onClick = onResetFocus
            )
        }
        DeskBuddyHudChip(
            label = stringResource(R.string.desk_buddy_hud_talk),
            active = false,
            onClick = onTriggerCheckIn
        )
    }
}

@Composable
private fun DeskBuddyRemindersDialog(
    state: ChatUiState,
    hasCalendarPermission: Boolean,
    onRequestCalendarPermission: () -> Unit,
    onAddReminder: (String, String) -> Unit,
    onToggleReminder: (String) -> Unit,
    onDeleteReminder: (String) -> Unit,
    onTriggerBriefing: () -> Unit,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit
) {
    var titleDraft by remember { mutableStateOf("") }
    var timeDraft by remember { mutableStateOf("") }
    val langCode = Locale.getDefault().language.ifBlank { "fr" }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            modifier = Modifier
                .padding(horizontal = 20.dp, vertical = 32.dp)
                .widthIn(max = 440.dp)
                .fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 12.dp)
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(
                    text = stringResource(R.string.desk_buddy_reminders_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(8.dp))

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        val weather = state.deskBuddyWeather
                        Text(
                            text = if (weather != null) {
                                "${weather.cityName} · ${weather.temperatureC}°C · ${
                                    DeskBuddyWeatherService.conditionLabel(weather.condition, langCode)
                                }"
                            } else {
                                stringResource(R.string.desk_buddy_weather_loading)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onRefresh) {
                            Text(stringResource(R.string.desk_buddy_reminders_refresh_btn))
                        }
                    }
                }

                if (!hasCalendarPermission) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = onRequestCalendarPermission,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(R.string.desk_buddy_reminders_grant_calendar))
                    }
                }

                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = titleDraft,
                        onValueChange = { titleDraft = it },
                        singleLine = true,
                        placeholder = { Text(stringResource(R.string.desk_buddy_reminders_add_hint)) },
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = timeDraft,
                        onValueChange = { input -> if (input.length <= 5) timeDraft = input },
                        singleLine = true,
                        placeholder = { Text(stringResource(R.string.desk_buddy_reminders_time_hint)) },
                        modifier = Modifier.width(84.dp)
                    )
                    Button(
                        onClick = {
                            if (titleDraft.isNotBlank()) {
                                onAddReminder(titleDraft, timeDraft)
                                titleDraft = ""
                                timeDraft = ""
                            }
                        },
                        enabled = titleDraft.isNotBlank()
                    ) {
                        Text(stringResource(R.string.desk_buddy_reminders_add_btn))
                    }
                }

                Spacer(Modifier.height(10.dp))
                HorizontalDivider()
                Spacer(Modifier.height(6.dp))

                if (state.deskBuddyReminders.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.desk_buddy_reminders_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp)
                    ) {
                        items(items = state.deskBuddyReminders, key = { it.id }) { rem ->
                            ReminderListRow(
                                reminder = rem,
                                onToggle = { onToggleReminder(rem.id) },
                                onDelete = { onDeleteReminder(rem.id) }
                            )
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    OutlinedButton(onClick = onTriggerBriefing) {
                        Text(stringResource(R.string.desk_buddy_reminders_briefing_btn))
                    }
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.action_close))
                    }
                }
            }
        }
    }
}

@Composable
private fun ReminderListRow(
    reminder: DeskBuddyReminder,
    onToggle: () -> Unit,
    onDelete: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (!reminder.fromCalendar) {
            Checkbox(
                checked = reminder.done,
                onCheckedChange = { onToggle() }
            )
        } else {
            Spacer(Modifier.width(12.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            val label = if (reminder.timeHm.isNotBlank()) {
                "${reminder.timeHm} · ${reminder.title}"
            } else {
                reminder.title
            }
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                textDecoration = if (reminder.done) TextDecoration.LineThrough else null,
                color = if (reminder.done) {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                } else {
                    MaterialTheme.colorScheme.onSurface
                }
            )
            if (reminder.fromCalendar) {
                Text(
                    text = stringResource(R.string.desk_buddy_reminders_calendar_badge),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
        if (!reminder.fromCalendar) {
            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Delete,
                    contentDescription = stringResource(R.string.action_delete),
                    tint = MaterialTheme.colorScheme.error.copy(alpha = 0.8f),
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun DeskBuddyHudChip(
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    alertHighlight: Boolean = false
) {
    val accentColor = if (alertHighlight) Color(0xFFEF4444) else Color(0xFF38BDF8)
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = when {
            alertHighlight -> Color(0xFF3A1014)
            active -> Color(0xFF10253A)
            else -> Color(0xFF0A101D).copy(alpha = 0.88f)
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (active || alertHighlight) accentColor.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.16f)
        )
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (active || alertHighlight) FontWeight.SemiBold else FontWeight.Medium,
            color = if (active || alertHighlight) accentColor else Color.White.copy(alpha = 0.85f),
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}

/** 立即结束应用进程（隐私撤销授权后的合规退出，确保上报线程停止）。 */
private fun exitAppSilently() {
    android.os.Process.killProcess(android.os.Process.myPid())
}
