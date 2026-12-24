package com.example.ui

import android.app.Application
import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.FirebaseSamiaAiRepository
import com.example.ai.SamiaAiClient
import com.example.controls.ControlResult
import com.example.controls.SafeDeviceController
import com.example.data.SamiaPreferences
import com.example.data.SamiaUserPrefs
import com.example.model.AvatarState
import com.example.model.ChatMessage
import com.example.model.GreetingProvider
import com.example.model.GroundingSource
import com.example.model.SamiaLanguage
import com.example.model.SamiaTab
import com.example.reminders.MemoryRepository
import com.example.reminders.ReminderEntity
import com.example.reminders.ReminderNotifications
import com.example.reminders.ReminderRepository
import com.example.reminders.ReminderScheduler
import com.example.reminders.SamiaDatabase
import com.example.reminders.SamiaMemoryEntity
import com.example.voice.SamiaVoiceEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val TAG = "SamiaViewModel"

private enum class VoiceTarget {
    CHAT,
    MAPS,
}

sealed interface VisionUiState {
    data object Idle : VisionUiState
    data object Analyzing : VisionUiState
    data class Streaming(val text: String) : VisionUiState
    data class Success(val text: String) : VisionUiState
    data class Error(val message: String) : VisionUiState
}

sealed interface LiveSearchUiState {
    data object Idle : LiveSearchUiState
    data object Searching : LiveSearchUiState
    data class Streaming(val text: String) : LiveSearchUiState
    data class Success(val text: String, val sources: List<GroundingSource>) : LiveSearchUiState
    data class Error(val message: String) : LiveSearchUiState
}

class SamiaViewModel @JvmOverloads constructor(
    application: Application,
    private val aiClient: SamiaAiClient = FirebaseSamiaAiRepository(),
) : AndroidViewModel(application) {

    private val preferences = SamiaPreferences(application)
    private val database = SamiaDatabase.getInstance(application)
    private val reminderRepository = ReminderRepository(database.reminderDao())
    private val memoryRepository = MemoryRepository(database.memoryDao())
    private val reminderScheduler = ReminderScheduler(application)
    val deviceController = SafeDeviceController(application)

    private val _toastMessages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toastMessages: SharedFlow<String> = _toastMessages.asSharedFlow()

    val userPrefs: StateFlow<SamiaUserPrefs> = preferences.prefsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SamiaUserPrefs(),
    )

    val reminders: StateFlow<List<ReminderEntity>> = reminderRepository.reminders.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList(),
    )

    val memories: StateFlow<List<SamiaMemoryEntity>> = memoryRepository.memories.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList(),
    )

    private val _currentTab = MutableStateFlow(SamiaTab.HOME)
    val currentTab: StateFlow<SamiaTab> = _currentTab.asStateFlow()

    private val _messages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val messages: StateFlow<List<ChatMessage>> = _messages.asStateFlow()

    private val _streamingReply = MutableStateFlow<String?>(null)
    val streamingReply: StateFlow<String?> = _streamingReply.asStateFlow()

    private val _isThinking = MutableStateFlow(false)
    val isThinking: StateFlow<Boolean> = _isThinking.asStateFlow()

    private val _liveSearchEnabled = MutableStateFlow(false)
    val liveSearchEnabled: StateFlow<Boolean> = _liveSearchEnabled.asStateFlow()

    private val _isCameraActive = MutableStateFlow(false)
    val isCameraActive: StateFlow<Boolean> = _isCameraActive.asStateFlow()

    private val _flashlightEnabled = MutableStateFlow(false)
    val flashlightEnabled: StateFlow<Boolean> = _flashlightEnabled.asStateFlow()

    private val _visionBitmap = MutableStateFlow<Bitmap?>(null)
    val visionBitmap: StateFlow<Bitmap?> = _visionBitmap.asStateFlow()

    private val _visionState = MutableStateFlow<VisionUiState>(VisionUiState.Idle)
    val visionState: StateFlow<VisionUiState> = _visionState.asStateFlow()

    private val _liveSearchState = MutableStateFlow<LiveSearchUiState>(LiveSearchUiState.Idle)
    val liveSearchState: StateFlow<LiveSearchUiState> = _liveSearchState.asStateFlow()

    private val _mapsQuery = MutableStateFlow("")
    val mapsQuery: StateFlow<String> = _mapsQuery.asStateFlow()

    private val _recentPlaces = MutableStateFlow<List<String>>(emptyList())
    val recentPlaces: StateFlow<List<String>> = _recentPlaces.asStateFlow()

    private var activeVoiceTarget = VoiceTarget.CHAT

    val voiceEngine = SamiaVoiceEngine(
        context = application,
        onFinalSpeech = { spokenText ->
            when (activeVoiceTarget) {
                VoiceTarget.CHAT -> sendUserMessage(spokenText, fromVoice = true)
                VoiceTarget.MAPS -> {
                    _mapsQuery.value = spokenText
                    recordRecentPlace(spokenText)
                    runDeviceAction { deviceController.openMapsSearch(spokenText) }
                }
            }
            activeVoiceTarget = VoiceTarget.CHAT
        },
        onSpeechError = { errorText ->
            activeVoiceTarget = VoiceTarget.CHAT
            _toastMessages.tryEmit(errorText)
        },
    )

    val isListening: StateFlow<Boolean> = voiceEngine.isListening
    val isSpeaking: StateFlow<Boolean> = voiceEngine.isSpeaking
    val partialTranscript: StateFlow<String> = voiceEngine.partialTranscript
    val micRmsLevel: StateFlow<Float> = voiceEngine.micRmsLevel

    val avatarState: StateFlow<AvatarState> = combine(
        isListening,
        _isThinking,
        isSpeaking,
    ) { listening, thinking, speaking ->
        when {
            listening -> AvatarState.LISTENING
            thinking -> AvatarState.THINKING
            speaking -> AvatarState.SPEAKING
            else -> AvatarState.IDLE
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AvatarState.IDLE,
    )

    init {
        viewModelScope.launch {
            preferences.prefsFlow.collect { prefs ->
                voiceEngine.setSpeechRate(prefs.speechRate)
            }
        }
    }

    private fun enabledMemoryTexts(): List<String> =
        memories.value.filter { it.isEnabled }.map { it.content }

    fun selectTab(tab: SamiaTab) {
        if (tab != SamiaTab.VISION) {
            _isCameraActive.value = false
        }
        _currentTab.value = tab
    }

    fun setCameraActive(active: Boolean) {
        _isCameraActive.value = active
    }

    fun setLanguage(language: SamiaLanguage) {
        viewModelScope.launch {
            preferences.setLanguage(language)
        }
    }

    fun setAutoSpeak(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setAutoSpeak(enabled)
        }
    }

    fun setVoiceActivationEnabled(enabled: Boolean) {
        if (!enabled) {
            voiceEngine.stopListening()
        }
        viewModelScope.launch {
            preferences.setVoiceActivationEnabled(enabled)
        }
    }

    fun setDailyGreetingEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setDailyGreetingEnabled(enabled)
        }
    }

    fun setConfirmDeviceActions(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setConfirmDeviceActions(enabled)
        }
    }

    fun setNotificationWindow(startHour: Int, endHour: Int) {
        viewModelScope.launch {
            preferences.setNotificationWindow(startHour, endHour)
            _toastMessages.tryEmit("Notification hours updated (${startHour}:00 – ${endHour}:00).")
        }
    }

    fun setSpeechRate(rate: Float) {
        voiceEngine.setSpeechRate(rate)
        viewModelScope.launch {
            preferences.setSpeechRate(rate)
        }
    }

    fun toggleLiveSearch() {
        _liveSearchEnabled.value = !_liveSearchEnabled.value
    }

    fun speakGreeting() {
        val greeting = GreetingProvider.greetingFor(userPrefs.value.language)
        voiceEngine.speak(greeting.spokenText, userPrefs.value.language)
    }

    fun startVoiceListening() {
        if (!userPrefs.value.voiceActivationEnabled) {
            _toastMessages.tryEmit("Voice activation is off. Enable it in Reminders & Privacy settings.")
            return
        }
        activeVoiceTarget = VoiceTarget.CHAT
        voiceEngine.startListening(userPrefs.value.language)
    }

    fun startMapsVoiceSearch() {
        if (!userPrefs.value.voiceActivationEnabled) {
            _toastMessages.tryEmit("Voice activation is off. Enable it in Reminders & Privacy settings.")
            return
        }
        activeVoiceTarget = VoiceTarget.MAPS
        voiceEngine.startListening(userPrefs.value.language)
    }

    fun stopVoiceListening() {
        activeVoiceTarget = VoiceTarget.CHAT
        voiceEngine.stopListening()
    }

    fun stopSpeaking() {
        voiceEngine.stopSpeaking()
    }

    fun clearConversation() {
        voiceEngine.stopSpeaking()
        _messages.value = emptyList()
        _streamingReply.value = null
    }

    fun setMapsQuery(query: String) {
        _mapsQuery.value = query
    }

    fun recordRecentPlace(place: String) {
        val trimmed = place.trim()
        if (trimmed.isBlank()) return
        _recentPlaces.update { current ->
            (listOf(trimmed) + current.filterNot { it.equals(trimmed, ignoreCase = true) }).take(6)
        }
    }

    fun sendUserMessage(rawText: String, fromVoice: Boolean = false) {
        val trimmed = rawText.trim()
        if (trimmed.isBlank()) return
        voiceEngine.stopSpeaking()

        val priorHistory = _messages.value
        val userMsg = ChatMessage(isUser = true, text = trimmed)
        _messages.update { it + userMsg }
        _isThinking.value = true
        _streamingReply.value = null

        val language = userPrefs.value.language
        val useGoogleSearch = _liveSearchEnabled.value
        val shouldSpeak = fromVoice || userPrefs.value.autoSpeak
        val approvedMemories = enabledMemoryTexts()

        viewModelScope.launch {
            try {
                val result = aiClient.streamChatReply(
                    userMessage = trimmed,
                    history = priorHistory,
                    language = language,
                    enableGoogleSearch = useGoogleSearch,
                    approvedMemories = approvedMemories,
                    onPartialText = { partial ->
                        if (partial.isNotBlank()) {
                            _streamingReply.value = partial
                        }
                    },
                )
                val finalReply = result.text.ifBlank {
                    "I didn't receive a reply. Please try again."
                }
                _messages.update {
                    it + ChatMessage(
                        isUser = false,
                        text = finalReply,
                        isLiveSearch = result.usedLiveSearch || result.sources.isNotEmpty(),
                        sources = result.sources,
                    )
                }
                if (shouldSpeak && result.text.isNotBlank()) {
                    voiceEngine.speak(finalReply, language)
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Chat timed out", e)
                appendError("Response timed out. Please check your connection and try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Chat request failed", e)
                appendError(e.localizedMessage ?: "Unable to reach Samia right now.")
            } finally {
                _isThinking.value = false
                _streamingReply.value = null
            }
        }
    }

    private fun appendError(message: String) {
        _messages.update {
            it + ChatMessage(isUser = false, text = message, isError = true)
        }
    }

    fun setVisionBitmap(bitmap: Bitmap?) {
        _visionBitmap.value = bitmap
        _visionState.value = VisionUiState.Idle
    }

    fun analyzeVisionImage(question: String) {
        val bitmap = _visionBitmap.value ?: run {
            _toastMessages.tryEmit("Capture or choose a photo first.")
            return
        }
        val prompt = question.trim().ifBlank { "What do you see in this image? Explain clearly." }
        val language = userPrefs.value.language
        val approvedMemories = enabledMemoryTexts()
        _visionState.value = VisionUiState.Analyzing
        _isThinking.value = true

        viewModelScope.launch {
            try {
                val result = aiClient.streamVisionReply(
                    bitmap = bitmap,
                    question = prompt,
                    language = language,
                    approvedMemories = approvedMemories,
                    onPartialText = { partial ->
                        if (partial.isNotBlank()) {
                            _visionState.value = VisionUiState.Streaming(partial)
                        }
                    },
                )
                val reply = result.text
                if (reply.isNotBlank()) {
                    _visionState.value = VisionUiState.Success(reply)
                    if (userPrefs.value.autoSpeak) {
                        voiceEngine.speak(reply, language)
                    }
                } else {
                    _visionState.value = VisionUiState.Error("Samia returned an empty analysis. Please try again.")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Vision timed out", e)
                _visionState.value = VisionUiState.Error("Vision analysis timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Vision analysis failed", e)
                _visionState.value = VisionUiState.Error(e.localizedMessage ?: "Failed to analyze photo.")
            } finally {
                _isThinking.value = false
            }
        }
    }

    fun runLiveWebSearch(query: String) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) {
            _toastMessages.tryEmit("Enter a search topic first.")
            return
        }
        val language = userPrefs.value.language
        val approvedMemories = enabledMemoryTexts()
        _liveSearchState.value = LiveSearchUiState.Searching
        _isThinking.value = true

        viewModelScope.launch {
            try {
                val result = aiClient.streamChatReply(
                    userMessage = "Search live information and give a concise, accurate answer for: $trimmed",
                    history = emptyList(),
                    language = language,
                    enableGoogleSearch = true,
                    approvedMemories = approvedMemories,
                    onPartialText = { partial ->
                        if (partial.isNotBlank()) {
                            _liveSearchState.value = LiveSearchUiState.Streaming(partial)
                        }
                    },
                )
                if (result.text.isNotBlank()) {
                    _liveSearchState.value = LiveSearchUiState.Success(result.text, result.sources)
                    if (userPrefs.value.autoSpeak) {
                        voiceEngine.speak(result.text, language)
                    }
                } else {
                    _liveSearchState.value = LiveSearchUiState.Error("No live result received. Try opening Google directly.")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Live search timed out", e)
                _liveSearchState.value = LiveSearchUiState.Error("Live search timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Live search failed", e)
                _liveSearchState.value = LiveSearchUiState.Error(e.localizedMessage ?: "Live search failed.")
            } finally {
                _isThinking.value = false
            }
        }
    }

    fun speakText(text: String) {
        voiceEngine.speak(text, userPrefs.value.language)
    }

    fun toggleFlashlight() {
        val target = !_flashlightEnabled.value
        val result = deviceController.toggleFlashlight(target)
        when (result) {
            is ControlResult.Success -> {
                _flashlightEnabled.value = target
                _toastMessages.tryEmit(result.message)
            }
            is ControlResult.Failure -> _toastMessages.tryEmit(result.message)
        }
    }

    fun runDeviceAction(action: () -> ControlResult) {
        when (val result = action()) {
            is ControlResult.Success -> _toastMessages.tryEmit(result.message)
            is ControlResult.Failure -> _toastMessages.tryEmit(result.message)
        }
    }

    fun addReminder(title: String, note: String, triggerAtMillis: Long) {
        if (title.isBlank()) return
        viewModelScope.launch {
            val saved = reminderRepository.addReminder(title, note, triggerAtMillis)
            if (ReminderNotifications.hasNotificationPermission(getApplication())) {
                reminderScheduler.schedule(saved)
                _toastMessages.tryEmit("Reminder saved and scheduled.")
            } else {
                _toastMessages.tryEmit("Reminder saved. Allow notifications to receive alerts.")
            }
        }
    }

    fun updateReminder(existing: ReminderEntity, title: String, note: String, triggerAtMillis: Long) {
        if (title.isBlank()) return
        viewModelScope.launch {
            val updated = reminderRepository.updateReminder(
                existing.copy(
                    title = title,
                    note = note,
                    triggerAtMillis = triggerAtMillis,
                ),
            )
            reminderScheduler.cancel(updated.id)
            if (!updated.isCompleted && ReminderNotifications.hasNotificationPermission(getApplication())) {
                reminderScheduler.schedule(updated)
                _toastMessages.tryEmit("Reminder updated and rescheduled.")
            } else {
                _toastMessages.tryEmit("Reminder updated.")
            }
        }
    }

    fun toggleReminderCompleted(reminder: ReminderEntity) {
        viewModelScope.launch {
            val next = !reminder.isCompleted
            reminderRepository.setCompleted(reminder, next)
            if (next) {
                reminderScheduler.cancel(reminder.id)
            } else if (reminder.triggerAtMillis > System.currentTimeMillis()) {
                reminderScheduler.schedule(reminder)
            }
        }
    }

    fun deleteReminder(reminder: ReminderEntity) {
        viewModelScope.launch {
            reminderScheduler.cancel(reminder.id)
            reminderRepository.deleteReminder(reminder)
            _toastMessages.tryEmit("Reminder deleted.")
        }
    }

    fun addMemory(content: String) {
        val trimmed = content.trim()
        if (trimmed.isBlank()) return
        viewModelScope.launch {
            memoryRepository.addMemory(trimmed)
            _toastMessages.tryEmit("Preference saved to Samia's memory.")
        }
    }

    fun toggleMemoryEnabled(memory: SamiaMemoryEntity) {
        viewModelScope.launch {
            memoryRepository.setEnabled(memory, !memory.isEnabled)
        }
    }

    fun deleteMemory(memory: SamiaMemoryEntity) {
        viewModelScope.launch {
            memoryRepository.deleteMemory(memory)
            _toastMessages.tryEmit("Memory removed.")
        }
    }

    fun sendTestNotification() {
        val shown = ReminderNotifications.showReminderNotification(
            context = getApplication(),
            notificationId = 8888,
            title = "Samia AI",
            note = "Notifications are working perfectly, Sir!",
        )
        _toastMessages.tryEmit(
            if (shown) "Test notification sent."
            else "Notification permission is required first.",
        )
    }

    override fun onCleared() {
        super.onCleared()
        if (_flashlightEnabled.value) {
            deviceController.toggleFlashlight(false)
        }
        voiceEngine.release()
    }
}
