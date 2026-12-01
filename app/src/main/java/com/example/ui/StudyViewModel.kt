package com.example.ui

import android.content.Context
import android.util.Log
import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.AdaptiveSoundscapeCalculator
import com.example.audio.BinauralBand
import com.example.audio.FocusAudioCatalog
import com.example.audio.FocusAudioEngine
import com.example.audio.FocusAudioTrack
import com.example.data.model.AdaptiveHabitTemplate
import com.example.data.model.AiStudyPlanResult
import com.example.data.model.Course
import com.example.data.model.AgentModelOption
import com.example.data.model.AgentCapabilities
import com.example.data.model.AgentProvider
import com.example.data.model.CountdownCategory
import com.example.data.model.HabitCategory
import com.example.data.model.AgentSkill
import com.example.data.model.AgentUsageRecord
import com.example.data.model.FocusProfile
import com.example.data.model.FocusSession
import com.example.data.model.NotificationFrequency
import com.example.data.model.StudyCountdown
import com.example.data.model.LibraryFolder
import com.example.data.model.LibraryItem
import com.example.data.model.LibraryItemCategory
import com.example.data.model.LibraryItemSource
import com.example.data.model.LibraryFolderKind
import com.example.data.model.StudyHabit
import com.example.data.model.StudyProject
import com.example.data.model.StudyTask
import com.example.data.model.NavigationLayout
import com.example.data.model.MAX_TASK_PREDECESSORS
import com.example.data.model.wouldCreateTaskCycle
import com.example.data.model.TaskCategory
import com.example.data.model.UiState
import com.example.data.model.UserGender
import com.example.data.model.UserProfession
import com.example.data.model.UserProfile
import com.example.data.model.adaptation
import com.example.data.preferences.AgentConversationThread
import com.example.data.preferences.AgentThreadsStore
import com.example.data.preferences.StudyAppSettings
import com.example.data.preferences.ThemePreferencesStore
import com.example.data.preferences.BuildSecrets
import com.example.data.repository.AgentActionApproval
import com.example.data.repository.AgentPlanPreview
import com.example.data.repository.AgentChatMessage
import com.example.data.repository.AiAgentRepository
import com.example.data.repository.AgentTurnProgress
import com.example.data.repository.belongsTo
import com.example.data.repository.AgentModelCatalogRepository
import com.example.data.repository.AiPlannerRepository
import com.example.data.repository.ImageGenerationRepository
import com.example.a2ui.LightA2uiRuntime
import com.example.data.repository.AcademicSearchRepository
import com.example.data.repository.ComposioClient
import com.example.data.repository.SearchRepository
import com.example.data.repository.SearchResult
import com.example.data.repository.WebPageFetcher
import com.example.data.repository.StudyAgentToolExecutor
import com.example.data.repository.StudyWorkspaceRepository
import com.example.notifications.LightNotificationHelper
import com.example.ui.theme.LightGradients
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.UUID

private const val TAG = "StudyViewModel"

enum class FocusKind(val label: String) {
    POMODORO("Pomodoro"),
    STOPWATCH("Chronomètre")
}

enum class FocusMode(val id: String, val label: String, val defaultMinutes: Int) {
    POMODORO("pomodoro", "Pomodoro", 25),
    DEEP_CODE("deep_code", "Deep Code", 50),
    SHORT_BREAK("short_break", "Pause", 5),
    STOPWATCH("stopwatch", "Chrono", 0)
}

data class FocusTimerState(
    val kind: FocusKind = FocusKind.POMODORO,
    val mode: FocusMode = FocusMode.POMODORO,
    val totalSeconds: Int = FocusMode.POMODORO.defaultMinutes * 60,
    val remainingSeconds: Int = FocusMode.POMODORO.defaultMinutes * 60,
    val elapsedSeconds: Int = 0,
    val laps: List<Int> = emptyList(),
    val isRunning: Boolean = false,
    val selectedCourseId: String = "",
    val selectedTaskTitle: String = "Session de concentration",
    val selectedTaskId: String = "",
    val selectedFocusProfileId: String = "",
    val selectedFocusProfileTitle: String = ""
)

data class FocusAudioUiState(
    val selectedTrack: FocusAudioTrack = FocusAudioCatalog.tracks.first(),
    val isPlaying: Boolean = false,
    val volume: Float = 0.65f,
    val autoPlayWithTimer: Boolean = false,
    val adaptiveEnabled: Boolean = true,
    val adaptiveIntensity: Float = 0.45f,
    val effectiveVolume: Float = volume,
    val binauralBand: BinauralBand = BinauralBand.ALPHA,
    val binauralHz: Float = 10f,
    val binauralMixLevel: Float = 0f,
    val isDeepWorkPhase: Boolean = false,
    val phaseLabel: String = "En attente · Volume atténué"
)

sealed interface AiPlanUiState {
    data object Idle : AiPlanUiState
    data object Loading : AiPlanUiState
    data class Success(val result: AiStudyPlanResult) : AiPlanUiState
    data class Error(val message: String) : AiPlanUiState
}

/** Résultat d'une correspondance de titre côté agent : exact puis contient. */
private sealed interface AgentTitleMatch<out T> {
    data object None : AgentTitleMatch<Nothing>
    data class Ambiguous(val titles: List<String>) : AgentTitleMatch<Nothing>
    data class Unique<T>(val item: T) : AgentTitleMatch<T>
}

private fun <T> matchAgentTitle(items: List<T>, query: String, titleOf: (T) -> String, requireExact: Boolean = false): AgentTitleMatch<T> {
    val trimmed = query.trim()
    if (trimmed.isBlank()) return AgentTitleMatch.None
    val exact = items.filter { titleOf(it).equals(trimmed, ignoreCase = true) }
    val matches = if (requireExact || exact.isNotEmpty()) exact else items.filter { titleOf(it).contains(trimmed, ignoreCase = true) }
    return when (matches.size) {
        0 -> AgentTitleMatch.None
        1 -> AgentTitleMatch.Unique(matches.single())
        else -> AgentTitleMatch.Ambiguous(matches.take(5).map(titleOf))
    }
}

/** Correspondance d'une matière par code ou intitulé (exact puis contient). */
private fun matchCourse(courses: List<Course>, query: String, requireExact: Boolean = false): AgentTitleMatch<Course> {
    val trimmed = query.trim()
    if (trimmed.isBlank()) return AgentTitleMatch.None
    val exact = courses.filter {
        it.code.equals(trimmed, ignoreCase = true) || it.title.equals(trimmed, ignoreCase = true)
    }
    val matches = if (requireExact || exact.isNotEmpty()) exact else courses.filter {
        it.code.contains(trimmed, ignoreCase = true) || it.title.contains(trimmed, ignoreCase = true)
    }
    return when (matches.size) {
        0 -> AgentTitleMatch.None
        1 -> AgentTitleMatch.Unique(matches.single())
        else -> AgentTitleMatch.Ambiguous(matches.take(5).map { it.title })
    }
}

class StudyViewModel(
    private val repository: StudyWorkspaceRepository,
    private val aiPlannerRepository: AiPlannerRepository,
    private val themePreferencesStore: ThemePreferencesStore,
    private val currentUserId: String,
    private val initialDisplayName: String,
    private val initialEmail: String,
    private val aiAgentRepository: AiAgentRepository = AiAgentRepository(),
    private val agentModelCatalogRepository: AgentModelCatalogRepository = AgentModelCatalogRepository(),
    private val focusAudioEngine: FocusAudioEngine = FocusAudioEngine(),
    val isOnline: StateFlow<Boolean> = MutableStateFlow(true),
    val isLocalMode: Boolean = false,
    private val agentThreadsStore: AgentThreadsStore? = null,
    private val searchRepository: SearchRepository = SearchRepository(),
    private val imageGenerationRepository: ImageGenerationRepository = ImageGenerationRepository(),
    private val academicSearchRepository: AcademicSearchRepository = AcademicSearchRepository(),
    private val composioClient: ComposioClient = ComposioClient(),
    /** Fournit le jeton Firebase ID de l'utilisateur connecté ; la passerelle dérive elle-même le user_id Composio. */
    private val composioIdTokenProvider: suspend () -> String? = { null },
) : ViewModel() {

    private var timerJob: Job? = null
    private var agentRequestJob: Job? = null
    private var plannerRequestJob: Job? = null
    private var persistThreadsJob: Job? = null

    val hasPendingCloudWrites: StateFlow<Boolean> = repository.observeHasPendingWrites(currentUserId)
        .catch { error ->
            if (error is CancellationException && unwrapFirestoreError(error) == null) throw error
            emit(false)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), false)

    val appSettings: StateFlow<StudyAppSettings> = themePreferencesStore.appSettings
        .stateIn(viewModelScope, SharingStarted.Eagerly, StudyAppSettings())

    val navigationLayout: StateFlow<NavigationLayout> = repository.observeNavigationLayout(currentUserId)
        .catch { error ->
            if (error is CancellationException) throw error
            Log.w(TAG, "Navigation preferences unavailable", error)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), NavigationLayout())

    fun saveNavigationLayout(layout: NavigationLayout) {
        viewModelScope.launch {
            try {
                repository.saveNavigationLayout(currentUserId, layout)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                _bannerMessage.value = "Impossible d’enregistrer la barre de navigation."
            }
        }
    }

    val profileState: StateFlow<UiState<UserProfile?>> = repository.observeUserProfile(currentUserId)
        .map<UserProfile?, UiState<UserProfile?>> { UiState.Success(it) }
        .catch { error ->
            val fsError = unwrapFirestoreError(error)
            if (fsError == null && error is CancellationException) throw error
            val root = fsError ?: error
            Log.w(TAG, "Error observing profile", root)
            emit(UiState.Error(root.message ?: "Impossible de synchroniser le profil"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val coursesState: StateFlow<UiState<List<Course>>> = repository.observeCourses(currentUserId)
        .map<List<Course>, UiState<List<Course>>> { UiState.Success(it) }
        .catch { error ->
            val fsError = unwrapFirestoreError(error)
            if (fsError == null && error is CancellationException) throw error
            val root = fsError ?: error
            Log.w(TAG, "Error observing courses", root)
            emit(UiState.Error(root.message ?: "Impossible de charger les matières"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val tasksState: StateFlow<UiState<List<StudyTask>>> = repository.observeTasks(currentUserId)
        .map<List<StudyTask>, UiState<List<StudyTask>>> { UiState.Success(it) }
        .catch { error ->
            val fsError = unwrapFirestoreError(error)
            if (fsError == null && error is CancellationException) throw error
            val root = fsError ?: error
            Log.w(TAG, "Error observing tasks", root)
            emit(UiState.Error(root.message ?: "Impossible de charger les tâches"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val projectsState: StateFlow<UiState<List<StudyProject>>> = repository.observeProjects(currentUserId)
        .map<List<StudyProject>, UiState<List<StudyProject>>> { UiState.Success(it) }
        .catch { error ->
            val fsError = unwrapFirestoreError(error)
            if (fsError == null && error is CancellationException) throw error
            val root = fsError ?: error
            Log.w(TAG, "Error observing projects", root)
            emit(UiState.Error(root.message ?: "Impossible de charger les projets"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val sessionsState: StateFlow<UiState<List<FocusSession>>> = repository.observeFocusSessions(currentUserId)
        .map<List<FocusSession>, UiState<List<FocusSession>>> { UiState.Success(it) }
        .catch { error ->
            val fsError = unwrapFirestoreError(error)
            if (fsError == null && error is CancellationException) throw error
            val root = fsError ?: error
            Log.w(TAG, "Error observing focus sessions", root)
            emit(UiState.Error(root.message ?: "Impossible de charger les sessions Focus"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val focusProfilesState: StateFlow<UiState<List<FocusProfile>>> = repository.observeFocusProfiles(currentUserId)
        .map<List<FocusProfile>, UiState<List<FocusProfile>>> { UiState.Success(it) }
        .catch { error ->
            val fsError = unwrapFirestoreError(error)
            if (fsError == null && error is CancellationException) throw error
            val root = fsError ?: error
            Log.w(TAG, "Error observing focus profiles", root)
            emit(UiState.Error(root.message ?: "Impossible de charger les profils de Focus"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val habitsState: StateFlow<UiState<List<StudyHabit>>> = repository.observeHabits(currentUserId)
        .map<List<StudyHabit>, UiState<List<StudyHabit>>> { UiState.Success(it) }
        .catch { error ->
            val fsError = unwrapFirestoreError(error)
            if (fsError == null && error is CancellationException) throw error
            val root = fsError ?: error
            Log.w(TAG, "Error observing habits", root)
            emit(UiState.Error(root.message ?: "Impossible de charger les habitudes"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val countdownsState: StateFlow<UiState<List<StudyCountdown>>> = repository.observeCountdowns(currentUserId)
        .map<List<StudyCountdown>, UiState<List<StudyCountdown>>> { UiState.Success(it) }
        .catch { error ->
            val fsError = unwrapFirestoreError(error)
            if (fsError == null && error is CancellationException) throw error
            val root = fsError ?: error
            Log.w(TAG, "Error observing countdowns", root)
            emit(UiState.Error(root.message ?: "Impossible de charger les comptes à rebours"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val libraryFoldersState: StateFlow<UiState<List<LibraryFolder>>> = repository.observeLibraryFolders(currentUserId)
        .map<List<LibraryFolder>, UiState<List<LibraryFolder>>> { UiState.Success(it) }
        .catch { error ->
            val fsError = unwrapFirestoreError(error)
            if (fsError == null && error is CancellationException) throw error
            val root = fsError ?: error
            Log.w(TAG, "Error observing library folders", root)
            emit(UiState.Error(root.message ?: "Impossible de charger les dossiers"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val libraryItemsState: StateFlow<UiState<List<LibraryItem>>> = repository.observeLibraryItems(currentUserId)
        .map<List<LibraryItem>, UiState<List<LibraryItem>>> { UiState.Success(it) }
        .catch { error ->
            val fsError = unwrapFirestoreError(error)
            if (fsError == null && error is CancellationException) throw error
            val root = fsError ?: error
            Log.w(TAG, "Error observing library items", root)
            emit(UiState.Error(root.message ?: "Impossible de charger la bibliothèque"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val selectedGradientId: StateFlow<String> = combine(
        themePreferencesStore.selectedGradientId,
        profileState
    ) { localId, profState ->
        val remoteId = (profState as? UiState.Success)?.data?.selectedGradientId
        remoteId?.takeIf { it.isNotBlank() } ?: localId
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), "aurore_lavande")

    private val _selectedDateIso = MutableStateFlow(LocalDate.now().toString())
    val selectedDateIso: StateFlow<String> = _selectedDateIso.asStateFlow()

    private val _focusState = MutableStateFlow(FocusTimerState())
    val focusState: StateFlow<FocusTimerState> = _focusState.asStateFlow()

    private val _aiPlanState = MutableStateFlow<AiPlanUiState>(AiPlanUiState.Idle)
    val aiPlanState: StateFlow<AiPlanUiState> = _aiPlanState.asStateFlow()

    private val _bannerMessage = MutableStateFlow<String?>(null)
    val bannerMessage: StateFlow<String?> = _bannerMessage.asStateFlow()

    private val _isCreatingProfile = MutableStateFlow(true)
    val isCreatingProfile: StateFlow<Boolean> = _isCreatingProfile.asStateFlow()
    private val _profileInitError = MutableStateFlow<String?>(null)
    val profileInitError: StateFlow<String?> = _profileInitError.asStateFlow()

    private val initialThread = createEmptyAgentThread()
    private val _agentThreads = MutableStateFlow(listOf(initialThread))
    val agentThreads: StateFlow<List<AgentConversationThread>> = _agentThreads.asStateFlow()
    private val _activeAgentThreadId = MutableStateFlow(initialThread.id)
    val activeAgentThreadId: StateFlow<String> = _activeAgentThreadId.asStateFlow()
    private val _agentMessages = MutableStateFlow(initialThread.messages)
    val agentMessages: StateFlow<List<AgentChatMessage>> = _agentMessages.asStateFlow()
    private val _pendingAgentApproval = MutableStateFlow<AgentActionApproval?>(null)
    val pendingAgentApproval: StateFlow<AgentActionApproval?> = _pendingAgentApproval.asStateFlow()
    private var agentApprovalContinuation: CompletableDeferred<Boolean>? = null

    private val _agentBusy = MutableStateFlow(false)
    val agentBusy: StateFlow<Boolean> = _agentBusy.asStateFlow()
    private val _agentProgress = MutableStateFlow<AgentTurnProgress?>(null)
    val agentProgress: StateFlow<AgentTurnProgress?> = _agentProgress.asStateFlow()
    private val _agentApiKeyConfigured = MutableStateFlow(false)
    val agentApiKeyConfigured: StateFlow<Boolean> = _agentApiKeyConfigured.asStateFlow()

    /** Clé fournie au build (GitHub Secrets) si présente, sinon clé saisie par l'utilisateur (Keystore). */
    private suspend fun resolveAgentKey(providerId: String): String? =
        BuildSecrets.agentKey(providerId).ifBlank { themePreferencesStore.readAgentApiKey(providerId) }?.ifBlank { null }

    private suspend fun resolveSearchKey(providerId: String): String? =
        BuildSecrets.searchKey(providerId).ifBlank { themePreferencesStore.readSearchApiKey(providerId) }?.ifBlank { null }

    private suspend fun resolveImageKey(providerId: String): String? =
        BuildSecrets.imageKey(providerId).ifBlank { themePreferencesStore.readImageApiKey(providerId) }?.ifBlank { null }

    private suspend fun resolveDoclingToken(): String? =
        BuildSecrets.doclingToken.ifBlank { themePreferencesStore.readDoclingToken() }?.ifBlank { null }

    private suspend fun composioIdToken(): String? =
        composioIdTokenProvider()?.trim()?.takeIf { it.isNotBlank() }

    private suspend fun isAgentConfigured(providerId: String): Boolean =
        BuildSecrets.agentKey(providerId).isNotBlank() || themePreferencesStore.hasAgentApiKey(providerId)
    private val _agentModels = MutableStateFlow<List<AgentModelOption>>(emptyList())
    val agentModels: StateFlow<List<AgentModelOption>> = _agentModels.asStateFlow()
    private val _agentModelsLoading = MutableStateFlow(false)
    val agentModelsLoading: StateFlow<Boolean> = _agentModelsLoading.asStateFlow()
    private val _agentModelsError = MutableStateFlow<String?>(null)
    val agentModelsError: StateFlow<String?> = _agentModelsError.asStateFlow()
    private val _doclingTokenConfigured = MutableStateFlow(false)
    val doclingTokenConfigured: StateFlow<Boolean> = _doclingTokenConfigured.asStateFlow()
    val agentUsage: StateFlow<List<AgentUsageRecord>> = themePreferencesStore.agentUsage
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _audioPlaying = MutableStateFlow(false)
    val audioState: StateFlow<FocusAudioUiState> = combine(
        appSettings,
        _audioPlaying,
        _focusState
    ) { settings, playing, focus ->
        val adaptive = AdaptiveSoundscapeCalculator.compute(
            modeId = focus.mode.id,
            isRunning = focus.isRunning,
            totalSeconds = focus.totalSeconds,
            remainingSeconds = focus.remainingSeconds,
            elapsedSeconds = focus.elapsedSeconds,
            baseVolume = settings.audioVolume,
            adaptiveEnabled = settings.adaptiveSoundscapesEnabled,
            selectedTrackId = settings.selectedAudioTrackId
        )
        FocusAudioUiState(
            selectedTrack = FocusAudioCatalog.byId(settings.selectedAudioTrackId),
            isPlaying = playing,
            volume = settings.audioVolume,
            autoPlayWithTimer = settings.autoPlayAudioWithFocus,
            adaptiveEnabled = settings.adaptiveSoundscapesEnabled,
            adaptiveIntensity = adaptive.intensity,
            effectiveVolume = adaptive.effectiveVolume,
            binauralBand = adaptive.binauralBand,
            binauralHz = adaptive.binauralHz,
            binauralMixLevel = adaptive.binauralMixLevel,
            isDeepWorkPhase = adaptive.isDeepWorkPhase,
            phaseLabel = adaptive.phaseLabel
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, FocusAudioUiState())

    init {
        viewModelScope.launch {
            audioState.collect { audio ->
                focusAudioEngine.updateAdaptiveParams(
                    volume = audio.effectiveVolume,
                    binauralCarrierHz = audio.binauralBand.carrierHz,
                    binauralBeatHz = audio.binauralHz.toDouble(),
                    binauralOverlayMix = audio.binauralMixLevel
                )
            }
        }
        if (agentThreadsStore != null) {
            viewModelScope.launch {
                val loaded = agentThreadsStore.loadThreads()
                if (loaded.isNotEmpty()) {
                    val userAlreadyInteracted = _agentMessages.value.any { it.isUser }
                    if (userAlreadyInteracted) {
                        val merged = _agentThreads.value + loaded.filterNot { loadedItem ->
                            _agentThreads.value.any { it.id == loadedItem.id }
                        }
                        _agentThreads.value = merged
                    } else {
                        val first = loaded.first()
                        val restoredMsgs = first.messages.ifEmpty { listOf(welcomeAgentMessage()) }
                        _agentThreads.value = loaded.map { thread ->
                            if (thread.id == first.id && thread.messages.isEmpty()) thread.copy(messages = restoredMsgs) else thread
                        }
                        _activeAgentThreadId.value = first.id
                        _agentMessages.value = restoredMsgs
                        restoreAgentConversation(restoredMsgs)
                    }
                }
            }
        }
        viewModelScope.launch {
            val providerId = appSettings.value.agentProvider
            _agentApiKeyConfigured.value = isAgentConfigured(providerId)
            _doclingTokenConfigured.value = (BuildSecrets.doclingToken.isNotBlank() || themePreferencesStore.hasDoclingToken())
        }
        viewModelScope.launch {
            appSettings.collectLatest { settings ->
                _agentApiKeyConfigured.value = isAgentConfigured(settings.agentProvider)
            }
        }
        launchProfileInit()

        // Keep idle Pomodoro duration synced with DataStore preferences
        viewModelScope.launch {
            appSettings.collect { settings ->
                // Le volume moteur est alimenté par le collect audioState (effectif adaptatif) ;
                // on ne réécrase pas ici le volume adaptatif à chaque émission de préférences.
                val state = _focusState.value
                if (!state.isRunning && state.kind == FocusKind.POMODORO && state.remainingSeconds == state.totalSeconds) {
                    val mins = configuredMinutesFor(state.mode, settings)
                    val secs = mins * 60
                    _focusState.value = state.copy(totalSeconds = secs, remainingSeconds = secs)
                }
            }
        }
    }

    private fun launchProfileInit() {
        viewModelScope.launch {
            _isCreatingProfile.value = true
            _profileInitError.value = null
            try {
                repository.ensureUserProfileAndSeedIfNew(
                    userId = currentUserId,
                    displayName = initialDisplayName,
                    email = initialEmail
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to initialize user workspace", e)
                val msg = e.localizedMessage?.takeIf { it.isNotBlank() } ?: "réessayez"
                _profileInitError.value = "Erreur d'initialisation : $msg"
                _bannerMessage.value = "Erreur d'initialisation cloud : $msg"
            } finally {
                _isCreatingProfile.value = false
            }
        }
    }

    fun retryProfileInit() {
        if (_isCreatingProfile.value) return
        launchProfileInit()
    }

    private fun configuredMinutesFor(mode: FocusMode, settings: StudyAppSettings): Int = when (mode) {
        FocusMode.POMODORO -> settings.pomodoroMinutes
        FocusMode.DEEP_CODE -> settings.deepCodeMinutes
        FocusMode.SHORT_BREAK -> settings.shortBreakMinutes
        FocusMode.STOPWATCH -> 0
    }

    fun clearBanner() {
        _bannerMessage.value = null
    }

    fun selectDate(dateIso: String) {
        _selectedDateIso.value = dateIso
    }

    fun selectGradient(gradientId: String) {
        viewModelScope.launch {
            themePreferencesStore.saveSelectedGradient(gradientId)
            themePreferencesStore.updateSelectedTheme("gradient")
            try {
                repository.updateSelectedGradient(currentUserId, gradientId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Failed to sync gradient preference", e)
            }
        }
    }

    fun selectTheme(themeId: String) {
        viewModelScope.launch { themePreferencesStore.updateSelectedTheme(themeId) }
    }

    fun selectAppearanceMode(mode: String) {
        viewModelScope.launch { themePreferencesStore.updateAppearanceMode(mode) }
    }

    fun setGlassEnabled(enabled: Boolean) {
        viewModelScope.launch { themePreferencesStore.updateGlassEnabled(enabled) }
    }

    fun updateProfile(
        displayName: String,
        major: String,
        dailyGoalTasks: Long,
        gender: String? = null,
        birthYear: Long? = null,
        age: Long? = null,
        profession: String? = null,
        customProfession: String? = null
    ) {
        viewModelScope.launch {
            try {
                repository.updateProfile(
                    userId = currentUserId,
                    displayName = displayName,
                    major = major,
                    dailyGoalTasks = dailyGoalTasks,
                    gender = gender,
                    birthYear = birthYear,
                    age = age,
                    profession = profession,
                    customProfession = customProfession
                )
                resetAgentConversation()
                _bannerMessage.value = when {
                    isLocalMode -> "Profil adapté et sauvegardé sur l'appareil."
                    isOnline.value -> "Profil adapté et synchronisé dans le cloud."
                    else -> "Profil enregistré hors ligne (sync auto au retour du réseau)."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _bannerMessage.value = e.localizedMessage ?: "Échec de la mise à jour du profil."
            }
        }
    }

    fun updateNotificationSettings(
        context: Context,
        enabled: Boolean,
        frequency: NotificationFrequency
    ) {
        viewModelScope.launch {
            themePreferencesStore.updateNotificationPreferences(enabled, frequency.key)
            try {
                repository.updateNotificationSettings(currentUserId, enabled, frequency)
                val profile = (profileState.value as? UiState.Success)?.data
                if (enabled && frequency != NotificationFrequency.OFF) {
                    val adapt = profile.adaptation()
                    LightNotificationHelper.sendOnboardingConfiguredNotification(
                        context = context,
                        displayName = profile?.displayName?.ifBlank { adapt.roleLabel } ?: adapt.roleLabel,
                        gender = adapt.gender,
                        profession = adapt.profession,
                        customProfession = adapt.customProfession,
                        frequency = frequency
                    )
                    _bannerMessage.value = "Notifications activées (${frequency.label})."
                } else {
                    _bannerMessage.value = "Notifications mises en pause."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _bannerMessage.value = e.localizedMessage ?: "Erreur lors de la sauvegarde des notifications."
            }
        }
    }

    fun completeOnboarding(
        context: Context,
        displayName: String,
        gender: UserGender,
        birthYear: Long,
        age: Long,
        profession: UserProfession,
        customProfession: String,
        major: String,
        selectedGradientId: String,
        dailyGoalTasks: Long,
        notificationsEnabled: Boolean,
        notificationFrequency: NotificationFrequency,
        hapticsEnabled: Boolean,
        autoPlayAudioWithFocus: Boolean,
        selectedHabits: List<AdaptiveHabitTemplate>,
        adaptModulesToProfession: Boolean,
        onComplete: () -> Unit = {}
    ) {
        viewModelScope.launch {
            try {
                themePreferencesStore.saveSelectedGradient(selectedGradientId)
                themePreferencesStore.updateHapticsEnabled(hapticsEnabled)
                themePreferencesStore.updateAutoPlayAudioWithFocus(autoPlayAudioWithFocus)
                themePreferencesStore.updateNotificationPreferences(notificationsEnabled, notificationFrequency.key)

                val recommendedPomo = when (profession) {
                    UserProfession.ENTREPRENEUR -> 45
                    UserProfession.SELF_TAUGHT -> 35
                    else -> 25
                }
                val currentSettings = appSettings.value
                themePreferencesStore.updateTimerDurations(
                    pomodoro = recommendedPomo,
                    deepCode = currentSettings.deepCodeMinutes,
                    shortBreak = currentSettings.shortBreakMinutes
                )

                repository.saveOnboardingConfiguration(
                    userId = currentUserId,
                    displayName = displayName,
                    gender = gender,
                    birthYear = birthYear,
                    age = age,
                    profession = profession,
                    customProfession = customProfession,
                    major = major,
                    selectedGradientId = selectedGradientId,
                    dailyGoalTasks = dailyGoalTasks,
                    notificationsEnabled = notificationsEnabled,
                    notificationFrequency = notificationFrequency,
                    selectedHabits = selectedHabits,
                    adaptModulesToProfession = adaptModulesToProfession
                )

                if (notificationsEnabled && notificationFrequency != NotificationFrequency.OFF) {
                    LightNotificationHelper.sendOnboardingConfiguredNotification(
                        context = context,
                        displayName = displayName.ifBlank { profession.labelFor(gender, customProfession) },
                        gender = gender,
                        profession = profession,
                        customProfession = customProfession,
                        frequency = notificationFrequency
                    )
                }

                resetAgentConversation()
                val roleLabel = profession.labelFor(gender, customProfession)
                val ready = if (gender == UserGender.FEMININE) "prête" else "prêt"
                _agentMessages.value = listOf(
                    AgentChatMessage(
                        isUser = false,
                        text = "Bienvenue ${displayName.ifBlank { roleLabel }} ! Votre profil $roleLabel ($age ans) est configuré. Je suis $ready à organiser vos tâches, habitudes et sessions Focus."
                    )
                )
                _bannerMessage.value = "Light est adapté à votre profil $roleLabel !"
                onComplete()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _bannerMessage.value = e.localizedMessage ?: "Erreur lors de la sauvegarde de l'onboarding."
            }
        }
    }

    fun updateTimerDurations(pomodoro: Int, deepCode: Int, shortBreak: Int) {
        viewModelScope.launch {
            themePreferencesStore.updateTimerDurations(pomodoro, deepCode, shortBreak)
            _bannerMessage.value = "Durées du minuteur enregistrées."
        }
    }

    fun updateDefaultCalendarView(viewKey: String) {
        viewModelScope.launch {
            themePreferencesStore.updateDefaultCalendarView(viewKey)
        }
    }

    fun updateHapticsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            themePreferencesStore.updateHapticsEnabled(enabled)
        }
    }

    fun updateAutoLogStopwatch(enabled: Boolean) {
        viewModelScope.launch {
            themePreferencesStore.updateAutoLogStopwatch(enabled)
        }
    }

    private fun startAudioWithAdaptive(trackId: String = appSettings.value.selectedAudioTrackId): Boolean {
        val settings = appSettings.value
        val focus = _focusState.value
        val adaptive = AdaptiveSoundscapeCalculator.compute(
            modeId = focus.mode.id,
            isRunning = focus.isRunning,
            totalSeconds = focus.totalSeconds,
            remainingSeconds = focus.remainingSeconds,
            elapsedSeconds = focus.elapsedSeconds,
            baseVolume = settings.audioVolume,
            adaptiveEnabled = settings.adaptiveSoundscapesEnabled,
            selectedTrackId = trackId
        )
        return focusAudioEngine.start(
            trackId = trackId,
            volume = adaptive.effectiveVolume,
            binauralCarrierHz = adaptive.binauralBand.carrierHz,
            binauralBeatHz = adaptive.binauralHz.toDouble(),
            binauralOverlayMix = adaptive.binauralMixLevel
        )
    }

    fun selectAudioTrack(trackId: String) {
        val track = FocusAudioCatalog.byId(trackId)
        viewModelScope.launch {
            themePreferencesStore.updateSelectedAudioTrack(track.id)
        }
        if (_audioPlaying.value) {
            startAudioWithAdaptive(track.id)
        }
    }

    fun toggleAudioPlayback() {
        if (_audioPlaying.value) {
            focusAudioEngine.stop()
            _audioPlaying.value = false
        } else {
            val started = startAudioWithAdaptive()
            _audioPlaying.value = started
        }
    }

    fun stopAudioPlayback() {
        focusAudioEngine.stop()
        _audioPlaying.value = false
    }

    fun setAudioVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        val focus = _focusState.value
        val settings = appSettings.value
        val adaptive = AdaptiveSoundscapeCalculator.compute(
            modeId = focus.mode.id,
            isRunning = focus.isRunning,
            totalSeconds = focus.totalSeconds,
            remainingSeconds = focus.remainingSeconds,
            elapsedSeconds = focus.elapsedSeconds,
            baseVolume = clamped,
            adaptiveEnabled = settings.adaptiveSoundscapesEnabled,
            selectedTrackId = settings.selectedAudioTrackId
        )
        focusAudioEngine.updateAdaptiveParams(
            volume = adaptive.effectiveVolume,
            binauralCarrierHz = adaptive.binauralBand.carrierHz,
            binauralBeatHz = adaptive.binauralHz.toDouble(),
            binauralOverlayMix = adaptive.binauralMixLevel
        )
        viewModelScope.launch {
            themePreferencesStore.updateAudioVolume(clamped)
        }
    }

    fun setAutoPlayAudioWithFocus(enabled: Boolean) {
        viewModelScope.launch {
            themePreferencesStore.updateAutoPlayAudioWithFocus(enabled)
        }
    }

    fun setAdaptiveSoundscapesEnabled(enabled: Boolean) {
        viewModelScope.launch {
            themePreferencesStore.updateAdaptiveSoundscapesEnabled(enabled)
        }
    }

    fun selectFocusIllustration(id: String) {
        viewModelScope.launch {
            themePreferencesStore.updateFocusIllustration(id)
        }
    }

    fun selectFocusTheme(id: String) {
        viewModelScope.launch {
            themePreferencesStore.updateFocusTheme(id)
        }
    }

    fun createCourse(
        code: String,
        title: String,
        professor: String,
        colorIndex: Long,
        targetHours: Int,
        grade: Double,
        iconKey: String = "book"
    ) {
        viewModelScope.launch {
            try {
                repository.createCourse(
                    userId = currentUserId,
                    code = code,
                    title = title,
                    professor = professor,
                    colorIndex = colorIndex,
                    targetMinutes = (targetHours.coerceAtLeast(1) * 60L),
                    grade = grade,
                    iconKey = iconKey
                )
                _bannerMessage.value = "Matière \"$code\" ajoutée."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _bannerMessage.value = e.localizedMessage ?: "Impossible d'ajouter la matière."
            }
        }
    }

    fun updateCourseGrade(courseId: String, newGrade: Double) {
        viewModelScope.launch {
            try {
                repository.updateCourseGrade(currentUserId, courseId, newGrade)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _bannerMessage.value = e.localizedMessage ?: "Erreur lors de la mise à jour de la note."
            }
        }
    }

    fun deleteCourse(courseId: String) {
        viewModelScope.launch {
            try {
                repository.deleteCourse(currentUserId, courseId)
                _bannerMessage.value = "Matière supprimée."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _bannerMessage.value = e.localizedMessage ?: "Suppression impossible."
            }
        }
    }

    fun createTask(
        course: Course?,
        title: String,
        notes: String,
        dueDateIso: String,
        scheduledTime: String,
        priority: String,
        category: String = TaskCategory.REVISION.key,
        estimatedMinutes: Long,
        quadrant: Long? = null,
        startDateIso: String = "",
        projectId: String = "",
        focusProfileId: String = "",
        focusProfileTitle: String = "",
        subtasks: List<String> = emptyList()
    ) {
        viewModelScope.launch {
            try {
                repository.createTask(
                    userId = currentUserId,
                    courseId = course?.id ?: "",
                    courseTitle = course?.title ?: "Génie Logiciel",
                    title = title,
                    notes = notes,
                    dueDateIso = dueDateIso,
                    scheduledTime = scheduledTime,
                    priority = priority,
                    category = category,
                    estimatedMinutes = estimatedMinutes,
                    aiGenerated = false,
                    quadrant = quadrant,
                    startDateIso = startDateIso,
                    projectId = projectId,
                    focusProfileId = focusProfileId,
                    focusProfileTitle = focusProfileTitle,
                    subtasks = subtasks
                )
                _bannerMessage.value = when {
                    isLocalMode -> "Tâche enregistrée sur l'appareil."
                    isOnline.value -> "Tâche ajoutée et synchronisée."
                    else -> "Tâche enregistrée hors ligne (sync auto en attente)."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _bannerMessage.value = e.localizedMessage ?: "Impossible d'enregistrer la tâche."
            }
        }
    }

    fun createFocusProfile(
        title: String,
        learningTopic: String,
        iconKey: String = "brain",
        colorIndex: Long = 0L,
        defaultMinutes: Long = 25L,
        onCreated: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            try {
                val createdId = repository.createFocusProfile(
                    userId = currentUserId,
                    title = title,
                    learningTopic = learningTopic,
                    iconKey = iconKey,
                    colorIndex = colorIndex,
                    defaultMinutes = defaultMinutes
                )
                _bannerMessage.value = "Profil de focus « ${title.trim()} » créé !"
                onCreated(createdId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _bannerMessage.value = e.localizedMessage ?: "Impossible de créer le profil de focus."
            }
        }
    }

    fun deleteFocusProfile(profileId: String) {
        viewModelScope.launch {
            try {
                repository.deleteFocusProfile(currentUserId, profileId)
                if (_focusState.value.selectedFocusProfileId == profileId) {
                    _focusState.value = _focusState.value.copy(
                        selectedFocusProfileId = "",
                        selectedFocusProfileTitle = ""
                    )
                }
                _bannerMessage.value = "Profil de focus supprimé."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _bannerMessage.value = e.localizedMessage ?: "Suppression impossible."
            }
        }
    }

    fun assignTaskToFocusProfile(taskId: String, profile: FocusProfile?) {
        viewModelScope.launch {
            try {
                repository.assignTaskToFocusProfile(
                    userId = currentUserId,
                    taskId = taskId,
                    focusProfileId = profile?.id ?: "",
                    focusProfileTitle = profile?.title ?: ""
                )
                if (_focusState.value.selectedTaskId == taskId) {
                    _focusState.value = _focusState.value.copy(
                        selectedFocusProfileId = profile?.id ?: "",
                        selectedFocusProfileTitle = profile?.title ?: ""
                    )
                }
                _bannerMessage.value = if (profile != null) {
                    "Tâche assignée au profil « ${profile.title} »."
                } else {
                    "Tâche retirée du profil de focus."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _bannerMessage.value = e.localizedMessage ?: "Impossible d'assigner la tâche."
            }
        }
    }

    fun createProject(title: String, description: String, startDateIso: String, dueDateIso: String) {
        viewModelScope.launch {
            try {
                repository.createProject(currentUserId, title, description, startDateIso, dueDateIso)
                _bannerMessage.value = "Projet ajouté au planning."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _bannerMessage.value = e.localizedMessage ?: "Impossible de créer le projet."
            }
        }
    }

    fun updateProject(project: StudyProject) {
        viewModelScope.launch {
            try {
                repository.updateProject(project.copy(userId = currentUserId))
                _bannerMessage.value = "Projet mis à jour."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _bannerMessage.value = e.localizedMessage ?: "Impossible de mettre à jour le projet."
            }
        }
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch {
            try {
                repository.deleteProject(currentUserId, projectId)
                _bannerMessage.value = "Projet supprimé ; ses tâches restent dans le planning."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _bannerMessage.value = e.localizedMessage ?: "Impossible de supprimer le projet."
            }
        }
    }

    fun createLibraryFolder(name: String, kind: String = "manual") {
        viewModelScope.launch {
            try {
                repository.createLibraryFolder(currentUserId, name, kind)
                _bannerMessage.value = "Dossier \"$name\" créé."
            } catch (e: CancellationException) { throw e } catch (e: Exception) { _bannerMessage.value = e.localizedMessage ?: "Impossible de créer le dossier." }
        }
    }

    fun renameLibraryFolder(folderId: String, newName: String) {
        viewModelScope.launch {
            try { repository.renameLibraryFolder(currentUserId, folderId, newName); _bannerMessage.value = "Dossier renommé." } catch (e: CancellationException) { throw e } catch (e: Exception) { _bannerMessage.value = e.localizedMessage ?: "Impossible de renommer." }
        }
    }

    fun deleteLibraryFolder(folderId: String) {
        viewModelScope.launch {
            try { repository.deleteLibraryFolder(currentUserId, folderId); _bannerMessage.value = "Dossier supprimé." } catch (e: CancellationException) { throw e } catch (e: Exception) { _bannerMessage.value = e.localizedMessage ?: "Suppression impossible." }
        }
    }

    fun createLibraryItem(folderId: String, title: String, category: String, source: String, mimeType: String, textContent: String, fileName: String = "") {
        viewModelScope.launch {
            try {
                repository.createLibraryItem(currentUserId, folderId, title, category, source, mimeType, textContent, fileName)
                _bannerMessage.value = "Document \"$title\" ajouté à la bibliothèque."
            } catch (e: CancellationException) { throw e } catch (e: Exception) { _bannerMessage.value = e.localizedMessage ?: "Impossible d'ajouter le document." }
        }
    }

    fun updateLibraryItem(itemId: String, title: String? = null, folderId: String? = null, category: String? = null, textContent: String? = null) {
        viewModelScope.launch {
            try { repository.updateLibraryItem(currentUserId, itemId, title, folderId, category, textContent); _bannerMessage.value = "Document mis à jour." } catch (e: CancellationException) { throw e } catch (e: Exception) { _bannerMessage.value = e.localizedMessage ?: "Mise à jour impossible." }
        }
    }

    fun deleteLibraryItem(itemId: String) {
        viewModelScope.launch {
            try { repository.deleteLibraryItem(currentUserId, itemId); _bannerMessage.value = "Document supprimé." } catch (e: CancellationException) { throw e } catch (e: Exception) { _bannerMessage.value = e.localizedMessage ?: "Suppression impossible." }
        }
    }

    fun moveLibraryItem(itemId: String, targetFolderId: String) {
        viewModelScope.launch {
            try { repository.moveLibraryItem(currentUserId, itemId, targetFolderId); _bannerMessage.value = "Document déplacé." } catch (e: CancellationException) { throw e } catch (e: Exception) { _bannerMessage.value = e.localizedMessage ?: "Déplacement impossible." }
        }
    }

    fun toggleTaskCompleted(task: StudyTask) {
        viewModelScope.launch {
            try {
                repository.toggleTaskCompleted(currentUserId, task)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _bannerMessage.value = e.localizedMessage ?: "Impossible de modifier la tâche."
            }
        }
    }

    fun updateTaskQuadrant(taskId: String, quadrant: Int) {
        viewModelScope.launch {
            try {
                repository.updateTaskQuadrant(currentUserId, taskId, quadrant.toLong())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _bannerMessage.value = e.localizedMessage ?: "Impossible de déplacer la tâche."
            }
        }
    }

    fun deleteTask(taskId: String) {
        viewModelScope.launch {
            try {
                repository.deleteTask(currentUserId, taskId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _bannerMessage.value = e.localizedMessage ?: "Suppression impossible."
            }
        }
    }

    fun createHabit(
        title: String,
        subtitle: String,
        category: String,
        iconKey: String,
        colorIndex: Long
    ) {
        viewModelScope.launch {
            try {
                repository.createHabit(
                    userId = currentUserId,
                    title = title,
                    subtitle = subtitle,
                    category = category,
                    iconKey = iconKey,
                    colorIndex = colorIndex
                )
                _bannerMessage.value = "Habitude \"$title\" ajoutée !"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _bannerMessage.value = e.localizedMessage ?: "Impossible d'ajouter l'habitude."
            }
        }
    }

    fun toggleHabitToday(habit: StudyHabit, dateIso: String = LocalDate.now().toString()) {
        viewModelScope.launch {
            try {
                repository.toggleHabitForDate(currentUserId, habit, dateIso)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _bannerMessage.value = e.localizedMessage ?: "Impossible de valider l'habitude."
            }
        }
    }

    fun deleteHabit(habitId: String) {
        viewModelScope.launch {
            try {
                repository.deleteHabit(currentUserId, habitId)
                _bannerMessage.value = "Habitude supprimée."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _bannerMessage.value = e.localizedMessage ?: "Suppression impossible."
            }
        }
    }

    fun createCountdown(
        title: String,
        notes: String,
        targetDateIso: String,
        category: String,
        colorIndex: Long
    ) {
        viewModelScope.launch {
            try {
                repository.createCountdown(
                    userId = currentUserId,
                    title = title,
                    notes = notes,
                    targetDateIso = targetDateIso,
                    category = category,
                    colorIndex = colorIndex
                )
                _bannerMessage.value = "Compte à rebours ajouté."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _bannerMessage.value = e.localizedMessage ?: "Impossible d'ajouter le compte à rebours."
            }
        }
    }

    fun deleteCountdown(countdownId: String) {
        viewModelScope.launch {
            try {
                repository.deleteCountdown(currentUserId, countdownId)
                _bannerMessage.value = "Compte à rebours supprimé."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _bannerMessage.value = e.localizedMessage ?: "Suppression impossible."
            }
        }
    }

    fun moveTask(task: StudyTask, newStart: LocalDate, scheduledTime: String?) {
        val previousDue = runCatching { LocalDate.parse(task.dueDateIso) }.getOrNull() ?: return
        val previousStart = runCatching { LocalDate.parse(task.startDateIso) }.getOrNull()?.coerceAtMost(previousDue) ?: previousDue
        val duration = java.time.temporal.ChronoUnit.DAYS.between(previousStart, previousDue)
        viewModelScope.launch {
            try {
                repository.moveTask(currentUserId, task.id, newStart.toString(), newStart.plusDays(duration).toString(), scheduledTime)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _bannerMessage.value = "Impossible de déplacer cette tâche."
            }
        }
    }

    fun setTaskPredecessors(task: StudyTask, ids: List<String>) {
        val tasks = (tasksState.value as? UiState.Success)?.data.orEmpty().associateBy { it.id }
        if (task.id !in tasks || ids.distinct().size != ids.size || ids.size > MAX_TASK_PREDECESSORS ||
            ids.any { it !in tasks || wouldCreateTaskCycle(task.id, it, tasks) }) {
            _bannerMessage.value = "Dépendances invalides : une tâche est introuvable ou la sélection crée une boucle."
            return
        }
        viewModelScope.launch {
            try {
                repository.setTaskPredecessors(currentUserId, task.id, ids)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _bannerMessage.value = "Impossible d’enregistrer les dépendances."
            }
        }
    }

    fun generateAiStudyPlan(
        goalPrompt: String,
        targetDateIso: String,
        dailyMinutesAvailable: Int,
        courses: List<Course>
    ) {
        plannerRequestJob?.cancel()
        if (goalPrompt.isBlank()) {
            _aiPlanState.value = AiPlanUiState.Error("Décrivez d'abord votre objectif d'étude.")
            return
        }
        val active = appSettings.value
        plannerRequestJob = viewModelScope.launch {
            _aiPlanState.value = AiPlanUiState.Loading
            val persona = (profileState.value as? UiState.Success)?.data.adaptation().aiPersonaInstruction
            try {
                val remoteCompletion: (suspend (String) -> String)? = if (active.agentProvider == AgentProvider.FIREBASE.id) null else {
                    val key = resolveAgentKey(active.agentProvider)
                    require(!key.isNullOrBlank()) { "Ajoutez la clé API du fournisseur actif dans les réglages de Light Agent." }
                    val completion: suspend (String) -> String = { prompt -> aiAgentRepository.completePlannerPrompt(prompt, active, key) }
                    completion
                }
                val result = aiPlannerRepository.generateSmartStudyPlan(
                    goalPrompt = goalPrompt,
                    targetDateIso = targetDateIso,
                    dailyMinutesAvailable = dailyMinutesAvailable,
                    courses = courses,
                    personaInstruction = persona,
                    modelName = active.agentModel,
                    externalCompletion = remoteCompletion
                )
                coroutineContext.ensureActive()
                _aiPlanState.value = AiPlanUiState.Success(result)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                coroutineContext.ensureActive()
                _aiPlanState.value = AiPlanUiState.Error(
                    e.localizedMessage ?: "La génération du plan intelligent a échoué."
                )
            }
        }
    }

    fun applyAiPlan(plan: AiStudyPlanResult, courses: List<Course>) {
        viewModelScope.launch {
            try {
                val tasks = plan.tasks.map { aiTask ->
                    val matchedCourse = aiTask.courseCode.takeIf(String::isNotBlank)?.let { code ->
                        courses.firstOrNull { it.code.equals(code, ignoreCase = true) }
                    }
                    StudyTask(
                        userId = currentUserId,
                        courseId = matchedCourse?.id ?: "",
                        courseTitle = matchedCourse?.title ?: aiTask.courseCode,
                        title = aiTask.title,
                        notes = aiTask.notes,
                        dueDateIso = aiTask.dueDateIso,
                        scheduledTime = aiTask.scheduledTime,
                        priority = aiTask.priority,
                        category = aiTask.category,
                        estimatedMinutes = aiTask.estimatedMinutes.toLong(),
                        completed = false,
                        aiGenerated = true
                    )
                }
                repository.createTasksBatch(currentUserId, tasks)
                _aiPlanState.value = AiPlanUiState.Idle
                _bannerMessage.value = "${tasks.size} sessions IA ajoutées à votre planning !"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _bannerMessage.value = e.localizedMessage ?: "Impossible d'ajouter les tâches IA."
            }
        }
    }

    fun resetAiPlan() {
        plannerRequestJob?.cancel()
        plannerRequestJob = null
        _aiPlanState.value = AiPlanUiState.Idle
    }

    fun setFocusKind(kind: FocusKind) {
        timerJob?.cancel()
        val settings = appSettings.value
        if (kind == FocusKind.STOPWATCH) {
            _focusState.value = _focusState.value.copy(
                kind = FocusKind.STOPWATCH,
                mode = FocusMode.STOPWATCH,
                totalSeconds = 60,
                remainingSeconds = 0,
                elapsedSeconds = 0,
                laps = emptyList(),
                isRunning = false
            )
        } else {
            val targetMode = if (_focusState.value.mode == FocusMode.STOPWATCH) FocusMode.POMODORO else _focusState.value.mode
            val secs = configuredMinutesFor(targetMode, settings) * 60
            _focusState.value = _focusState.value.copy(
                kind = FocusKind.POMODORO,
                mode = targetMode,
                totalSeconds = secs,
                remainingSeconds = secs,
                elapsedSeconds = 0,
                laps = emptyList(),
                isRunning = false
            )
        }
    }

    fun setFocusMode(mode: FocusMode) {
        timerJob?.cancel()
        val settings = appSettings.value
        if (mode == FocusMode.STOPWATCH) {
            setFocusKind(FocusKind.STOPWATCH)
            return
        }
        val secs = configuredMinutesFor(mode, settings) * 60
        _focusState.value = _focusState.value.copy(
            kind = FocusKind.POMODORO,
            mode = mode,
            totalSeconds = secs,
            remainingSeconds = secs,
            elapsedSeconds = 0,
            laps = emptyList(),
            isRunning = false
        )
    }

    fun setFocusTarget(
        courseId: String,
        taskTitle: String,
        taskId: String = "",
        focusProfileId: String = "",
        focusProfileTitle: String = ""
    ) {
        _focusState.value = _focusState.value.copy(
            selectedCourseId = courseId,
            selectedTaskTitle = taskTitle.ifBlank { "Session de concentration" },
            selectedTaskId = taskId,
            selectedFocusProfileId = focusProfileId,
            selectedFocusProfileTitle = focusProfileTitle
        )
    }

    fun selectFocusProfileForTimer(profile: FocusProfile?) {
        val current = _focusState.value
        val shouldApplyDuration = !current.isRunning &&
            current.kind == FocusKind.POMODORO &&
            profile != null &&
            current.remainingSeconds == current.totalSeconds
        val targetSeconds = if (shouldApplyDuration) {
            profile!!.defaultMinutes.coerceIn(5L, 180L).toInt() * 60
        } else {
            current.totalSeconds
        }
        _focusState.value = current.copy(
            selectedFocusProfileId = profile?.id ?: "",
            selectedFocusProfileTitle = profile?.title ?: "",
            totalSeconds = targetSeconds,
            remainingSeconds = if (shouldApplyDuration) targetSeconds else current.remainingSeconds
        )
    }

    fun startFocusForProfileTask(
        profile: FocusProfile,
        task: StudyTask,
        courses: List<Course>
    ) {
        timerJob?.cancel()
        val durationSecs = profile.defaultMinutes.coerceIn(5L, 180L).toInt() * 60
        val targetMode = if (profile.defaultMinutes >= 40L) FocusMode.DEEP_CODE else FocusMode.POMODORO
        _focusState.value = _focusState.value.copy(
            kind = FocusKind.POMODORO,
            mode = targetMode,
            totalSeconds = durationSecs,
            remainingSeconds = durationSecs,
            elapsedSeconds = 0,
            laps = emptyList(),
            isRunning = true,
            selectedCourseId = task.courseId,
            selectedTaskTitle = task.title,
            selectedTaskId = task.id,
            selectedFocusProfileId = profile.id,
            selectedFocusProfileTitle = profile.title
        )
        val settings = appSettings.value
        if (settings.autoPlayAudioWithFocus && !_audioPlaying.value) {
            val started = startAudioWithAdaptive(settings.selectedAudioTrackId)
            _audioPlaying.value = started
        }
        startFocusTimerLoop(courses)
        _bannerMessage.value = "En focus sur « ${task.title} » (${profile.title})"
    }

    fun recordStopwatchLap() {
        val current = _focusState.value
        if (current.kind != FocusKind.STOPWATCH || current.elapsedSeconds <= 0) return
        _focusState.value = current.copy(
            laps = current.laps + current.elapsedSeconds
        )
    }

    fun toggleFocusTimer(courses: List<Course>) {
        val current = _focusState.value
        val settings = appSettings.value
        if (current.isRunning) {
            timerJob?.cancel()
            _focusState.value = current.copy(isRunning = false)
            if (settings.autoPlayAudioWithFocus && _audioPlaying.value) {
                stopAudioPlayback()
            }
        } else {
            _focusState.value = current.copy(isRunning = true)
            if (settings.autoPlayAudioWithFocus && !_audioPlaying.value) {
                val started = startAudioWithAdaptive()
                _audioPlaying.value = started
            }
            startFocusTimerLoop(courses)
        }
    }

    private fun startFocusTimerLoop(courses: List<Course>) {
        val kindAtStart = _focusState.value.kind
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            if (kindAtStart == FocusKind.STOPWATCH) {
                while (_focusState.value.isRunning) {
                    delay(1000L)
                    val latest = _focusState.value
                    if (!latest.isRunning || latest.kind != FocusKind.STOPWATCH) break
                    _focusState.value = latest.copy(elapsedSeconds = latest.elapsedSeconds + 1)
                }
            } else {
                while (_focusState.value.isRunning && _focusState.value.remainingSeconds > 0) {
                    delay(1000L)
                    val latest = _focusState.value
                    if (!latest.isRunning || latest.kind != FocusKind.POMODORO) break
                    val next = (latest.remainingSeconds - 1).coerceAtLeast(0)
                    _focusState.value = latest.copy(remainingSeconds = next)
                    if (next == 0) {
                        _focusState.value = _focusState.value.copy(isRunning = false)
                        if (appSettings.value.autoPlayAudioWithFocus) {
                            stopAudioPlayback()
                        }
                        completeCurrentFocusSession(courses, completedFull = true)
                        break
                    }
                }
            }
        }
    }

    fun resetFocusTimer() {
        timerJob?.cancel()
        val current = _focusState.value
        _focusState.value = current.copy(
            remainingSeconds = if (current.kind == FocusKind.POMODORO) current.totalSeconds else 0,
            elapsedSeconds = 0,
            laps = emptyList(),
            isRunning = false
        )
        if (appSettings.value.autoPlayAudioWithFocus && _audioPlaying.value) {
            stopAudioPlayback()
        }
    }

    fun finishAndLogFocusNow(courses: List<Course>) {
        timerJob?.cancel()
        if (appSettings.value.autoPlayAudioWithFocus && _audioPlaying.value) {
            stopAudioPlayback()
        }
        completeCurrentFocusSession(courses, completedFull = false)
    }

    private fun completeCurrentFocusSession(courses: List<Course>, completedFull: Boolean) {
        val state = _focusState.value
        val settings = appSettings.value
        val elapsedMinutes = when {
            state.kind == FocusKind.STOPWATCH -> {
                val mins = (state.elapsedSeconds + 29L) / 60L
                mins.coerceAtLeast(1L)
            }
            completedFull -> (state.totalSeconds / 60L).coerceAtLeast(1L)
            else -> {
                val elapsedSec = (state.totalSeconds - state.remainingSeconds).coerceAtLeast(60)
                (elapsedSec / 60L).coerceAtLeast(1L)
            }
        }
        val selectedCourse = courses.firstOrNull { it.id == state.selectedCourseId }
        viewModelScope.launch {
            try {
                repository.logFocusSession(
                    userId = currentUserId,
                    courseId = selectedCourse?.id ?: "",
                    courseTitle = selectedCourse?.title ?: "Génie Logiciel",
                    taskTitle = state.selectedTaskTitle,
                    durationMinutes = elapsedMinutes,
                    mode = state.mode.id,
                    focusProfileId = state.selectedFocusProfileId,
                    focusProfileTitle = state.selectedFocusProfileTitle,
                    taskId = state.selectedTaskId
                )
                val secs = configuredMinutesFor(state.mode, settings) * 60
                _focusState.value = state.copy(
                    remainingSeconds = if (state.kind == FocusKind.POMODORO) secs else 0,
                    totalSeconds = if (state.kind == FocusKind.POMODORO) secs else 60,
                    elapsedSeconds = 0,
                    laps = emptyList(),
                    isRunning = false
                )
                val modeLabel = if (state.kind == FocusKind.STOPWATCH) "Chronomètre" else state.mode.label
                _bannerMessage.value = "Bravo ! Session $modeLabel de ${elapsedMinutes} min enregistrée."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _bannerMessage.value = e.localizedMessage ?: "Erreur lors de l'enregistrement de la session."
            }
        }
    }

    private suspend fun awaitAgentApproval(action: AgentActionApproval): Boolean {
        val continuation = CompletableDeferred<Boolean>()
        agentApprovalContinuation = continuation
        _pendingAgentApproval.value = action
        return try {
            continuation.await()
        } finally {
            if (agentApprovalContinuation === continuation) agentApprovalContinuation = null
            if (_pendingAgentApproval.value?.id == action.id) _pendingAgentApproval.value = null
        }
    }

    fun resolveAgentApproval(actionId: String, approved: Boolean) {
        if (_pendingAgentApproval.value?.id != actionId) return
        agentApprovalContinuation?.complete(approved)
    }

    private fun cancelPendingAgentApproval() {
        agentApprovalContinuation?.cancel()
        agentApprovalContinuation = null
        _pendingAgentApproval.value = null
    }

    private fun stoppedAgentMessage(message: AgentChatMessage, progress: AgentTurnProgress): AgentChatMessage {
        val partial = message.text.takeUnless { it == "…" }.orEmpty()
        return message.copy(text = if (partial.isBlank()) "Réponse interrompue." else "$partial\n\nRéponse interrompue.",
            actions = progress.tools, elapsedMillis = (SystemClock.elapsedRealtime() - progress.startedAtMillis).coerceAtLeast(0))
    }

    /** Réinitialise l'agent ET le registre de surfaces A2UI (nouvelle discussion / restauration). */
    private fun resetAgentConversation() {
        aiAgentRepository.resetConversation()
        LightA2uiRuntime.resetAll()
    }

    private fun restoreAgentConversation(messages: List<AgentChatMessage>) {
        aiAgentRepository.restoreConversation(messages)
        LightA2uiRuntime.resetAll()
    }

    /** Public stop for the current agent turn (used by the conversation UI's stop button). */
    fun stopAgentTurn() = interruptAgentTurn()

    private fun interruptAgentTurn() {
        val oldProgress = _agentProgress.value
        _agentProgress.value = null // Invalidate callbacks before changing thread or resuming a suspended tool.
        agentRequestJob?.cancel()
        cancelPendingAgentApproval()
        _agentBusy.value = false
        if (oldProgress != null) updateActiveThreadMessages(_agentMessages.value.map { message ->
            if (message.id == oldProgress.messageId) stoppedAgentMessage(message, oldProgress) else message
        }, persist = true)
    }

    fun sendAgentMessage(prompt: String, onStartFocusRequested: () -> Unit, displayPrompt: String? = null, skillKey: String? = null) {
        val trimmed = prompt.trim()
        if (trimmed.isBlank() || _agentBusy.value) return

        val userMsg = AgentChatMessage(isUser = true, text = displayPrompt?.takeIf { it.isNotBlank() } ?: trimmed)
        val assistantId = UUID.randomUUID().toString()
        val startedAt = SystemClock.elapsedRealtime()
        _agentProgress.value = AgentTurnProgress(assistantId, startedAt)
        val assistantPlaceholder = AgentChatMessage(id = assistantId, isUser = false, text = "…")
        updateActiveThreadMessages(_agentMessages.value + userMsg + assistantPlaceholder, persist = true)
        _agentBusy.value = true

        agentRequestJob = viewModelScope.launch {
            val currentCourses = (coursesState.value as? UiState.Success)?.data.orEmpty()
            val currentTasks = (tasksState.value as? UiState.Success)?.data.orEmpty()
            val currentProfile = (profileState.value as? UiState.Success)?.data
            val adapt = currentProfile.adaptation()
            val currentAgentSettings = appSettings.value
            val canReadStudyData = AgentCapabilities.READ_STUDY_DATA in currentAgentSettings.agentCapabilities
            val canReadTasks = AgentCapabilities.READ_TASKS in currentAgentSettings.agentCapabilities
            val canReadTheme = AgentCapabilities.CHANGE_THEME in currentAgentSettings.agentCapabilities
            val courseNames = if (canReadStudyData) currentCourses.joinToString(", ") { "${it.code}:${it.title}" }.ifBlank { "Aucun" } else "non autorisés"
            val pendingCount = if (canReadTasks) currentTasks.count { !it.completed }.toString() else "non autorisé"
            val projectNames = if (canReadStudyData) (projectsState.value as? UiState.Success)?.data.orEmpty()
                .joinToString(", ") { it.title }.ifBlank { "Aucun" } else "non autorisés"
            val themeName = if (canReadTheme) selectedGradientId.value else "non autorisé"
            val snapshot = "${adapt.aiPersonaInstruction} Matières=[$courseNames], projets=[$projectNames], tâches en cours=$pendingCount, thème actif=$themeName"

            val executor = object : StudyAgentToolExecutor {
                override suspend fun requestApproval(action: AgentActionApproval): Boolean =
                    _agentProgress.value.belongsTo(assistantId) && awaitAgentApproval(action)

                override suspend fun presentStudyPlan(plan: AgentPlanPreview): JsonObject {
                    if (!_agentProgress.value.belongsTo(assistantId)) throw CancellationException()
                    _agentMessages.value = _agentMessages.value.map { message ->
                        if (message.id == assistantId) message.copy(planPreview = plan) else message
                    }
                    return JsonObject(mapOf("success" to JsonPrimitive(true), "title" to JsonPrimitive(plan.title), "itemCount" to JsonPrimitive(plan.items.size)))
                }

                override suspend fun listTasks(filter: String, dateIso: String?): JsonObject {
                    val latestTasks = (tasksState.value as? UiState.Success)?.data ?: currentTasks
                    val filtered = latestTasks.filter { t ->
                        val statusOk = when (filter) {
                            "pending" -> !t.completed
                            "completed" -> t.completed
                            "high" -> t.priority == "high" && !t.completed
                            else -> true
                        }
                        val dateOk = dateIso == null || t.dueDateIso == dateIso
                        statusOk && dateOk
                    }
                    val arr = JsonArray(
                        filtered.take(15).map { t ->
                            JsonObject(
                                mapOf(
                                    "title" to JsonPrimitive(t.title),
                                    "course" to JsonPrimitive(t.courseTitle),
                                    "category" to JsonPrimitive(t.category),
                                    "priority" to JsonPrimitive(t.priority),
                                    "dueDateIso" to JsonPrimitive(t.dueDateIso),
                                    "scheduledTime" to JsonPrimitive(t.scheduledTime),
                                    "estimatedMinutes" to JsonPrimitive(t.estimatedMinutes),
                                    "completed" to JsonPrimitive(t.completed)
                                )
                            )
                        }
                    )
                    return JsonObject(
                        mapOf(
                            "count" to JsonPrimitive(filtered.size),
                            "tasks" to arr
                        )
                    )
                }

                override suspend fun listStudyData(): JsonObject {
                    val latestCourses = (coursesState.value as? UiState.Success)?.data ?: currentCourses
                    val latestProjects = (projectsState.value as? UiState.Success)?.data.orEmpty()
                    val latestHabits = (habitsState.value as? UiState.Success)?.data.orEmpty()
                    val latestCountdowns = (countdownsState.value as? UiState.Success)?.data.orEmpty()
                    return JsonObject(mapOf(
                        "courses" to JsonArray(latestCourses.take(30).map { course -> JsonObject(mapOf(
                            "code" to JsonPrimitive(course.code),
                            "title" to JsonPrimitive(course.title)
                        )) }),
                        "projects" to JsonArray(latestProjects.take(20).map { project -> JsonObject(mapOf(
                            "title" to JsonPrimitive(project.title),
                            "startDateIso" to JsonPrimitive(project.startDateIso),
                            "dueDateIso" to JsonPrimitive(project.dueDateIso),
                            "status" to JsonPrimitive(project.status)
                        )) }),
                        "habits" to JsonArray(latestHabits.take(30).map { habit -> JsonObject(mapOf(
                            "title" to JsonPrimitive(habit.title),
                            "category" to JsonPrimitive(habit.category),
                            "streakDays" to JsonPrimitive(habit.streakDays)
                        )) }),
                        "countdowns" to JsonArray(latestCountdowns.take(30).map { countdown -> JsonObject(mapOf(
                            "title" to JsonPrimitive(countdown.title),
                            "targetDateIso" to JsonPrimitive(countdown.targetDateIso),
                            "category" to JsonPrimitive(countdown.category)
                        )) })
                    ))
                }

                override suspend fun webSearch(query: String, maxResults: Int): JsonObject {
                    if (!currentAgentSettings.searchEnabled || currentAgentSettings.searchProvider == "none") {
                        return JsonObject(mapOf(
                            "success" to JsonPrimitive(false),
                            "error" to JsonPrimitive("Recherche web désactivée : activez-la dans Réglages → Recherche & Images (Tavily ou Exa + clé locale).")
                        ))
                    }
                    val provider = currentAgentSettings.searchProvider
                    val key = getSearchApiKey(provider)
                    if (key.isNullOrBlank()) {
                        return JsonObject(mapOf(
                            "success" to JsonPrimitive(false),
                            "error" to JsonPrimitive("Clé API $provider manquante : ajoutez-la dans Réglages → Recherche & Images.")
                        ))
                    }
                    return try {
                        val results = searchRepository.search(query, provider, key, maxResults)
                        JsonObject(mapOf(
                            "success" to JsonPrimitive(true),
                            "provider" to JsonPrimitive(provider),
                            "count" to JsonPrimitive(results.size),
                            "results" to JsonArray(results.map { result ->
                                JsonObject(mapOf(
                                    "title" to JsonPrimitive(result.title),
                                    "url" to JsonPrimitive(result.url),
                                    "snippet" to JsonPrimitive(result.snippet),
                                    "source" to JsonPrimitive(result.source)
                                ))
                            })
                        ))
                    } catch (e: Exception) {
                        JsonObject(mapOf("success" to JsonPrimitive(false), "error" to JsonPrimitive(e.message ?: "Recherche web impossible.")))
                    }
                }

                override suspend fun fetchPage(url: String): JsonObject = WebPageFetcher.fetchAsJson(url)

                override suspend fun academicSearch(query: String, maxResults: Int): JsonObject =
                    academicSearchRepository.searchAsJson(query, maxResults)

                override suspend fun composioSearchTools(query: String, toolkit: String?): JsonObject {
                    if (!currentAgentSettings.composioEnabled) {
                        return JsonObject(mapOf("success" to JsonPrimitive(false), "error" to JsonPrimitive("Connecteurs Composio désactivés : activez-les dans Réglages → Connecteurs (Composio).")))
                    }
                    val idToken = composioIdToken()
                    if (idToken.isNullOrBlank()) {
                        return JsonObject(mapOf("success" to JsonPrimitive(false), "error" to JsonPrimitive("Session Firebase indisponible : reconnectez-vous pour utiliser les connecteurs Composio.")))
                    }
                    return try {
                        composioClient.searchTools(idToken, listOfNotNull(toolkit, query).joinToString(" ").trim().take(300))
                    } catch (e: Exception) {
                        JsonObject(mapOf("success" to JsonPrimitive(false), "error" to JsonPrimitive(e.message ?: "Découverte Composio impossible.")))
                    }
                }

                override suspend fun composioExecute(toolSlug: String, argumentsJson: String): JsonObject {
                    if (!currentAgentSettings.composioEnabled) {
                        return JsonObject(mapOf("success" to JsonPrimitive(false), "error" to JsonPrimitive("Connecteurs Composio désactivés : activez-les dans Réglages → Connecteurs (Composio).")))
                    }
                    val toolkit = when {
                        toolSlug.startsWith("NOTION_") -> "notion"
                        toolSlug.startsWith("GOOGLESUPER_") -> "googlesuper"
                        else -> return JsonObject(mapOf("success" to JsonPrimitive(false), "error" to JsonPrimitive("Slug « $toolSlug » hors des connecteurs autorisés (préfixes : NOTION_, GOOGLESUPER_).")))
                    }
                    val toolkitEnabled = if (toolkit == "notion") currentAgentSettings.composioNotionEnabled else currentAgentSettings.composioGoogleSuperEnabled
                    if (!toolkitEnabled) {
                        val label = if (toolkit == "notion") "Notion" else "Google Super"
                        return JsonObject(mapOf("success" to JsonPrimitive(false), "error" to JsonPrimitive("Le connecteur $label n'est pas activé dans Réglages → Connecteurs (Composio).")))
                    }
                    val idToken = composioIdToken()
                    if (idToken.isNullOrBlank()) {
                        return JsonObject(mapOf("success" to JsonPrimitive(false), "error" to JsonPrimitive("Session Firebase indisponible : reconnectez-vous pour utiliser les connecteurs Composio.")))
                    }
                    val accountId = if (toolkit == "notion") currentAgentSettings.composioNotionAccount else currentAgentSettings.composioGoogleSuperAccount
                    val arguments = if (argumentsJson.isBlank()) JsonObject(emptyMap()) else runCatching {
                        Json.parseToJsonElement(argumentsJson) as? JsonObject
                    }.getOrNull() ?: return JsonObject(mapOf("success" to JsonPrimitive(false), "error" to JsonPrimitive("argumentsJson doit former un objet JSON.")))
                    return try {
                        composioClient.executeTool(idToken, toolSlug, arguments, accountId.ifBlank { null })
                    } catch (e: Exception) {
                        JsonObject(mapOf("success" to JsonPrimitive(false), "error" to JsonPrimitive(e.message ?: "Exécution Composio impossible.")))
                    }
                }

                override suspend fun createTask(
                    title: String,
                    courseCode: String,
                    category: String,
                    priority: String,
                    dueDateIso: String,
                    scheduledTime: String,
                    estimatedMinutes: Int,
                    notes: String
                ): JsonObject {
                    val latestCourses = (coursesState.value as? UiState.Success)?.data ?: currentCourses
                    val matched = latestCourses.firstOrNull {
                        it.code.equals(courseCode, ignoreCase = true) ||
                            it.title.contains(courseCode, ignoreCase = true)
                    }
                    val safeDate = if (Regex("""^\d{4}-\d{2}-\d{2}$""").matches(dueDateIso)) {
                        dueDateIso
                    } else {
                        LocalDate.now().toString()
                    }
                    val id = repository.createTask(
                        userId = currentUserId,
                        courseId = matched?.id ?: "",
                        courseTitle = matched?.title ?: courseCode,
                        title = title,
                        notes = notes,
                        dueDateIso = safeDate,
                        scheduledTime = scheduledTime,
                        priority = priority,
                        category = TaskCategory.sanitizeKey(category),
                        estimatedMinutes = estimatedMinutes.toLong().coerceIn(5L, 480L),
                        aiGenerated = true
                    )
                    return JsonObject(
                        mapOf(
                            "success" to JsonPrimitive(true),
                            "taskId" to JsonPrimitive(id),
                            "title" to JsonPrimitive(title),
                            "dueDateIso" to JsonPrimitive(safeDate)
                        )
                    )
                }

                override suspend fun completeTask(taskQuery: String): JsonObject {
                    val query = taskQuery.trim()
                    if (query.isBlank()) return JsonObject(mapOf("success" to JsonPrimitive(false), "reason" to JsonPrimitive("Indiquez le titre de la tâche.")))
                    val latestTasks = (tasksState.value as? UiState.Success)?.data ?: currentTasks
                    val exact = latestTasks.filter { it.title.equals(query, ignoreCase = true) }
                    val matches = if (exact.isNotEmpty()) exact else latestTasks.filter { it.title.contains(query, ignoreCase = true) }
                    if (matches.isEmpty()) {
                        return JsonObject(mapOf("success" to JsonPrimitive(false), "reason" to JsonPrimitive("Aucune tâche trouvée contenant '$query'.")))
                    }
                    if (matches.size > 1) {
                        return JsonObject(mapOf("success" to JsonPrimitive(false), "reason" to JsonPrimitive("Plusieurs tâches correspondent; précisez le titre exact."), "matches" to JsonArray(matches.take(5).map { JsonPrimitive(it.title) })))
                    }
                    val match = matches.single()
                    if (!match.completed) {
                        repository.toggleTaskCompleted(currentUserId, match)
                    }
                    return JsonObject(
                        mapOf(
                            "success" to JsonPrimitive(true),
                            "title" to JsonPrimitive(match.title)
                        )
                    )
                }

                override suspend fun deleteTask(taskQuery: String): JsonObject {
                    val latestTasks = (tasksState.value as? UiState.Success)?.data ?: currentTasks
                    val matches = latestTasks.filter { it.title.equals(taskQuery.trim(), ignoreCase = true) }
                    if (matches.isEmpty()) {
                        return JsonObject(mapOf("success" to JsonPrimitive(false), "reason" to JsonPrimitive("Aucune tâche trouvée pour '$taskQuery'.")))
                    }
                    if (matches.size > 1) {
                        return JsonObject(mapOf(
                            "success" to JsonPrimitive(false),
                            "reason" to JsonPrimitive("Plusieurs tâches correspondent; précisez le titre exact."),
                            "matches" to JsonArray(matches.take(5).map { JsonPrimitive(it.title) })
                        ))
                    }
                    val match = matches.single()
                    repository.deleteTask(currentUserId, match.id)
                    return JsonObject(
                        mapOf(
                            "success" to JsonPrimitive(true),
                            "deletedTitle" to JsonPrimitive(match.title)
                        )
                    )
                }

                override suspend fun addCourse(
                    code: String,
                    title: String,
                    professor: String,
                    targetHours: Int
                ): JsonObject {
                    val latestCourses = (coursesState.value as? UiState.Success)?.data ?: currentCourses
                    val id = repository.createCourse(
                        userId = currentUserId,
                        code = code,
                        title = title,
                        professor = professor,
                        colorIndex = (latestCourses.size % 6).toLong(),
                        targetMinutes = (targetHours.coerceIn(1, 200) * 60L),
                        grade = 15.0
                    )
                    return JsonObject(
                        mapOf(
                            "success" to JsonPrimitive(true),
                            "courseId" to JsonPrimitive(id),
                            "code" to JsonPrimitive(code)
                        )
                    )
                }

                override suspend fun createProject(
                    title: String,
                    description: String,
                    startDateIso: String,
                    dueDateIso: String
                ): JsonObject {
                    val start = runCatching { LocalDate.parse(startDateIso) }.getOrNull()
                    val due = runCatching { LocalDate.parse(dueDateIso) }.getOrNull()
                    if (title.isBlank() || start == null || due == null || due.isBefore(start)) {
                        return JsonObject(mapOf("success" to JsonPrimitive(false), "error" to JsonPrimitive("Vérifiez le titre et les dates du projet.")))
                    }
                    val id = repository.createProject(currentUserId, title.trim().take(120), description.take(500), start.toString(), due.toString())
                    return JsonObject(mapOf("success" to JsonPrimitive(true), "projectId" to JsonPrimitive(id), "title" to JsonPrimitive(title)))
                }

                override suspend fun setGradientTheme(gradientId: String): JsonObject {
                    val preset = LightGradients.byId(gradientId)
                    selectGradient(preset.id)
                    return JsonObject(
                        mapOf(
                            "success" to JsonPrimitive(true),
                            "gradientName" to JsonPrimitive(preset.name),
                            "gradientId" to JsonPrimitive(preset.id)
                        )
                    )
                }

                override suspend fun startFocusTimer(mode: String, taskTitle: String?): JsonObject {
                    val focusMode = when (mode) {
                        "deep_code" -> FocusMode.DEEP_CODE
                        "short_break" -> FocusMode.SHORT_BREAK
                        "stopwatch" -> FocusMode.STOPWATCH
                        else -> FocusMode.POMODORO
                    }
                    setFocusMode(focusMode)
                    if (!taskTitle.isNullOrBlank()) {
                        setFocusTarget("", taskTitle)
                    }
                    toggleFocusTimer((coursesState.value as? UiState.Success)?.data ?: currentCourses)
                    onStartFocusRequested()
                    return JsonObject(
                        mapOf(
                            "success" to JsonPrimitive(true),
                            "mode" to JsonPrimitive(focusMode.id),
                            "taskTitle" to JsonPrimitive(taskTitle ?: "Session de concentration")
                        )
                    )
                }

                override suspend fun createHabit(title: String, subtitle: String, category: String): JsonObject {
                    if (title.isBlank()) return JsonObject(mapOf("success" to JsonPrimitive(false), "error" to JsonPrimitive("Le nom de l'habitude est obligatoire.")))
                    val latestHabits = (habitsState.value as? UiState.Success)?.data.orEmpty()
                    val id = repository.createHabit(
                        userId = currentUserId,
                        title = title.trim().take(80),
                        subtitle = subtitle.trim().take(140),
                        category = HabitCategory.sanitizeKey(category),
                        iconKey = "sparkles",
                        colorIndex = (latestHabits.size % 6).toLong()
                    )
                    return JsonObject(mapOf("success" to JsonPrimitive(true), "habitId" to JsonPrimitive(id), "title" to JsonPrimitive(title.trim().take(80))))
                }

                override suspend fun createCountdown(title: String, notes: String, targetDateIso: String, category: String): JsonObject {
                    val date = runCatching { LocalDate.parse(targetDateIso) }.getOrNull()
                    if (title.isBlank() || date == null) {
                        return JsonObject(mapOf("success" to JsonPrimitive(false), "error" to JsonPrimitive("Le titre et une date valide au format AAAA-MM-JJ sont requis.")))
                    }
                    val latestCountdowns = (countdownsState.value as? UiState.Success)?.data.orEmpty()
                    val id = repository.createCountdown(
                        userId = currentUserId,
                        title = title.trim().take(100),
                        notes = notes.trim().take(300),
                        targetDateIso = date.toString(),
                        category = CountdownCategory.sanitizeKey(category),
                        colorIndex = (latestCountdowns.size % 6).toLong()
                    )
                    return JsonObject(mapOf("success" to JsonPrimitive(true), "countdownId" to JsonPrimitive(id), "title" to JsonPrimitive(title.trim().take(100)), "targetDateIso" to JsonPrimitive(date.toString())))
                }

                override suspend fun updateCourseGrade(courseQuery: String, grade: Double): JsonObject {
                    val latestCourses = (coursesState.value as? UiState.Success)?.data ?: currentCourses
                    when (val match = matchCourse(latestCourses, courseQuery)) {
                        AgentTitleMatch.None ->
                            return JsonObject(mapOf("success" to JsonPrimitive(false), "reason" to JsonPrimitive("Aucune matière trouvée pour '$courseQuery'.")))
                        is AgentTitleMatch.Ambiguous ->
                            return JsonObject(mapOf(
                                "success" to JsonPrimitive(false),
                                "reason" to JsonPrimitive("Plusieurs matières correspondent; précisez le code exact."),
                                "matches" to JsonArray(match.titles.map { JsonPrimitive(it) })
                            ))
                        is AgentTitleMatch.Unique -> {
                            val course = match.item
                            val safeGrade = grade.coerceIn(0.0, 20.0)
                            repository.updateCourseGrade(currentUserId, course.id, safeGrade)
                            return JsonObject(mapOf(
                                "success" to JsonPrimitive(true),
                                "code" to JsonPrimitive(course.code),
                                "title" to JsonPrimitive(course.title),
                                "grade" to JsonPrimitive(safeGrade)
                            ))
                        }
                    }
                }

                override suspend fun deleteCourse(courseQuery: String): JsonObject {
                    val latestCourses = (coursesState.value as? UiState.Success)?.data ?: currentCourses
                    when (val match = matchCourse(latestCourses, courseQuery, requireExact = true)) {
                        AgentTitleMatch.None ->
                            return JsonObject(mapOf("success" to JsonPrimitive(false), "reason" to JsonPrimitive("Aucune matière trouvée pour '$courseQuery' (code ou intitulé exact requis).")))
                        is AgentTitleMatch.Ambiguous ->
                            return JsonObject(mapOf(
                                "success" to JsonPrimitive(false),
                                "reason" to JsonPrimitive("Plusieurs matières portent ce nom exact."),
                                "matches" to JsonArray(match.titles.map { JsonPrimitive(it) })
                            ))
                        is AgentTitleMatch.Unique -> {
                            repository.deleteCourse(currentUserId, match.item.id)
                            return JsonObject(mapOf(
                                "success" to JsonPrimitive(true),
                                "deletedCode" to JsonPrimitive(match.item.code),
                                "deletedTitle" to JsonPrimitive(match.item.title)
                            ))
                        }
                    }
                }

                override suspend fun deleteCountdown(countdownQuery: String): JsonObject {
                    val latestCountdowns = (countdownsState.value as? UiState.Success)?.data.orEmpty()
                    when (val match = matchAgentTitle(latestCountdowns, countdownQuery, { it.title }, requireExact = true)) {
                        AgentTitleMatch.None ->
                            return JsonObject(mapOf("success" to JsonPrimitive(false), "reason" to JsonPrimitive("Aucune échéance trouvée pour '$countdownQuery' (nom exact requis).")))
                        is AgentTitleMatch.Ambiguous ->
                            return JsonObject(mapOf(
                                "success" to JsonPrimitive(false),
                                "reason" to JsonPrimitive("Plusieurs échéances portent ce nom exact."),
                                "matches" to JsonArray(match.titles.map { JsonPrimitive(it) })
                            ))
                        is AgentTitleMatch.Unique -> {
                            repository.deleteCountdown(currentUserId, match.item.id)
                            return JsonObject(mapOf(
                                "success" to JsonPrimitive(true),
                                "deletedTitle" to JsonPrimitive(match.item.title)
                            ))
                        }
                    }
                }

                override suspend fun updateLibraryItem(
                    itemQuery: String,
                    title: String?,
                    category: String?,
                    folderName: String?
                ): JsonObject {
                    val items = (libraryItemsState.value as? UiState.Success)?.data.orEmpty()
                    if (title == null && category == null && folderName == null) {
                        return JsonObject(mapOf("success" to JsonPrimitive(false), "error" to JsonPrimitive("Aucun changement demandé.")))
                    }
                    when (val match = matchAgentTitle(items, itemQuery, { it.title })) {
                        AgentTitleMatch.None ->
                            return JsonObject(mapOf("success" to JsonPrimitive(false), "reason" to JsonPrimitive("Aucun document trouvé pour '$itemQuery'.")))
                        is AgentTitleMatch.Ambiguous ->
                            return JsonObject(mapOf(
                                "success" to JsonPrimitive(false),
                                "reason" to JsonPrimitive("Plusieurs documents correspondent; précisez le titre exact."),
                                "matches" to JsonArray(match.titles.map { JsonPrimitive(it) })
                            ))
                        is AgentTitleMatch.Unique -> {
                            val item = match.item
                            val newFolderId = if (!folderName.isNullOrBlank()) {
                                val folders = (libraryFoldersState.value as? UiState.Success)?.data.orEmpty()
                                val existing = folders.firstOrNull { it.name.equals(folderName.trim(), ignoreCase = true) }
                                existing?.id ?: repository.createLibraryFolder(currentUserId, folderName.trim().take(80), LibraryFolderKind.AGENT.key)
                            } else null
                            repository.updateLibraryItem(
                                userId = currentUserId,
                                itemId = item.id,
                                title = title?.trim()?.takeIf { it.isNotEmpty() }?.take(120),
                                folderId = newFolderId,
                                category = category?.let { LibraryItemCategory.sanitize(it) }
                            )
                            return JsonObject(mapOf(
                                "success" to JsonPrimitive(true),
                                "id" to JsonPrimitive(item.id),
                                "title" to JsonPrimitive(title?.trim()?.take(120) ?: item.title),
                                "folder" to JsonPrimitive(folderName?.trim() ?: "")
                            ))
                        }
                    }
                }

                override suspend fun deleteLibraryItem(itemQuery: String): JsonObject {
                    val items = (libraryItemsState.value as? UiState.Success)?.data.orEmpty()
                    when (val match = matchAgentTitle(items, itemQuery, { it.title }, requireExact = true)) {
                        AgentTitleMatch.None ->
                            return JsonObject(mapOf("success" to JsonPrimitive(false), "reason" to JsonPrimitive("Aucun document trouvé pour '$itemQuery' (titre exact requis).")))
                        is AgentTitleMatch.Ambiguous ->
                            return JsonObject(mapOf(
                                "success" to JsonPrimitive(false),
                                "reason" to JsonPrimitive("Plusieurs documents portent ce titre exact."),
                                "matches" to JsonArray(match.titles.map { JsonPrimitive(it) })
                            ))
                        is AgentTitleMatch.Unique -> {
                            repository.deleteLibraryItem(currentUserId, match.item.id)
                            return JsonObject(mapOf(
                                "success" to JsonPrimitive(true),
                                "deletedTitle" to JsonPrimitive(match.item.title)
                            ))
                        }
                    }
                }

                override suspend fun setTaskQuadrant(taskQuery: String, quadrant: Int): JsonObject {
                    if (quadrant !in 1..4) {
                        return JsonObject(mapOf("success" to JsonPrimitive(false), "error" to JsonPrimitive("Quadrant invalide : 1 à 4.")))
                    }
                    val latestTasks = (tasksState.value as? UiState.Success)?.data ?: currentTasks
                    when (val match = matchAgentTitle(latestTasks, taskQuery, { it.title })) {
                        AgentTitleMatch.None ->
                            return JsonObject(mapOf("success" to JsonPrimitive(false), "reason" to JsonPrimitive("Aucune tâche trouvée pour '$taskQuery'.")))
                        is AgentTitleMatch.Ambiguous ->
                            return JsonObject(mapOf(
                                "success" to JsonPrimitive(false),
                                "reason" to JsonPrimitive("Plusieurs tâches correspondent; précisez le titre exact."),
                                "matches" to JsonArray(match.titles.map { JsonPrimitive(it) })
                            ))
                        is AgentTitleMatch.Unique -> {
                            repository.updateTaskQuadrant(currentUserId, match.item.id, quadrant.toLong())
                            return JsonObject(mapOf(
                                "success" to JsonPrimitive(true),
                                "title" to JsonPrimitive(match.item.title),
                                "quadrant" to JsonPrimitive(quadrant)
                            ))
                        }
                    }
                }

                override suspend fun updateTask(
                    taskQuery: String,
                    dueDateIso: String?,
                    priority: String?,
                    notes: String?,
                    scheduledTime: String?,
                    estimatedMinutes: Int?
                ): JsonObject {
                    val latestTasks = (tasksState.value as? UiState.Success)?.data ?: currentTasks
                    if (dueDateIso != null && runCatching { LocalDate.parse(dueDateIso) }.isFailure) {
                        return JsonObject(mapOf("success" to JsonPrimitive(false), "error" to JsonPrimitive("Échéance invalide : format AAAA-MM-JJ requis.")))
                    }
                    if (scheduledTime != null && !Regex("""^\d{2}:\d{2}$""").matches(scheduledTime)) {
                        return JsonObject(mapOf("success" to JsonPrimitive(false), "error" to JsonPrimitive("Heure invalide : format HH:mm requis.")))
                    }
                    when (val match = matchAgentTitle(latestTasks, taskQuery, { it.title })) {
                        AgentTitleMatch.None ->
                            return JsonObject(mapOf("success" to JsonPrimitive(false), "reason" to JsonPrimitive("Aucune tâche trouvée pour '$taskQuery'.")))
                        is AgentTitleMatch.Ambiguous ->
                            return JsonObject(mapOf(
                                "success" to JsonPrimitive(false),
                                "reason" to JsonPrimitive("Plusieurs tâches correspondent; précisez le titre exact."),
                                "matches" to JsonArray(match.titles.map { JsonPrimitive(it) })
                            ))
                        is AgentTitleMatch.Unique -> {
                            val task = match.item
                            if (dueDateIso != null || scheduledTime != null) {
                                val due = dueDateIso ?: task.dueDateIso
                                val existingStart = task.startDateIso.takeIf { runCatching { LocalDate.parse(it) }.isSuccess }
                                val start = when {
                                    dueDateIso != null -> (existingStart ?: due).let { s -> if (s > due) due else s }
                                    else -> existingStart ?: task.dueDateIso
                                }
                                repository.moveTask(currentUserId, task.id, start, due, scheduledTime ?: task.scheduledTime)
                            }
                            if (notes != null || priority != null || estimatedMinutes != null) {
                                repository.updateTaskDetails(
                                    currentUserId,
                                    task.id,
                                    notes = notes,
                                    priority = priority,
                                    estimatedMinutes = estimatedMinutes?.toLong()
                                )
                            }
                            return JsonObject(mapOf(
                                "success" to JsonPrimitive(true),
                                "title" to JsonPrimitive(task.title),
                                "notesUpdated" to JsonPrimitive(notes != null),
                                "priorityUpdated" to JsonPrimitive(priority != null),
                                "dueDateIso" to JsonPrimitive(dueDateIso ?: task.dueDateIso)
                            ))
                        }
                    }
                }

                override suspend fun updateProject(
                    projectQuery: String,
                    description: String?,
                    startDateIso: String?,
                    dueDateIso: String?,
                    status: String?
                ): JsonObject {
                    val latestProjects = (projectsState.value as? UiState.Success)?.data.orEmpty()
                    val startArg = startDateIso?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                    if (startDateIso != null && startArg == null) {
                        return JsonObject(mapOf("success" to JsonPrimitive(false), "error" to JsonPrimitive("Début invalide : format AAAA-MM-JJ requis.")))
                    }
                    val dueArg = dueDateIso?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                    if (dueDateIso != null && dueArg == null) {
                        return JsonObject(mapOf("success" to JsonPrimitive(false), "error" to JsonPrimitive("Échéance invalide : format AAAA-MM-JJ requis.")))
                    }
                    when (val match = matchAgentTitle(latestProjects, projectQuery, { it.title })) {
                        AgentTitleMatch.None ->
                            return JsonObject(mapOf("success" to JsonPrimitive(false), "reason" to JsonPrimitive("Aucun projet trouvé pour '$projectQuery'.")))
                        is AgentTitleMatch.Ambiguous ->
                            return JsonObject(mapOf(
                                "success" to JsonPrimitive(false),
                                "reason" to JsonPrimitive("Plusieurs projets correspondent; précisez le titre exact."),
                                "matches" to JsonArray(match.titles.map { JsonPrimitive(it) })
                            ))
                        is AgentTitleMatch.Unique -> {
                            val project = match.item
                            val start = startArg ?: runCatching { LocalDate.parse(project.startDateIso) }.getOrNull() ?: LocalDate.now()
                            val due = dueArg ?: runCatching { LocalDate.parse(project.dueDateIso) }.getOrNull() ?: start
                            if (due.isBefore(start)) {
                                return JsonObject(mapOf("success" to JsonPrimitive(false), "error" to JsonPrimitive("L'échéance doit être postérieure au début.")))
                            }
                            if (description == null && startDateIso == null && dueDateIso == null && status == null) {
                                return JsonObject(mapOf("success" to JsonPrimitive(false), "error" to JsonPrimitive("Aucun changement demandé.")))
                            }
                            val safeStatus = status?.takeIf { it in setOf("active", "on_hold", "completed") } ?: project.status
                            repository.updateProject(
                                project.copy(
                                    description = description?.take(500) ?: project.description,
                                    startDateIso = start.toString(),
                                    dueDateIso = due.toString(),
                                    status = safeStatus
                                )
                            )
                            return JsonObject(mapOf(
                                "success" to JsonPrimitive(true),
                                "title" to JsonPrimitive(project.title),
                                "status" to JsonPrimitive(safeStatus),
                                "startDateIso" to JsonPrimitive(start.toString()),
                                "dueDateIso" to JsonPrimitive(due.toString())
                            ))
                        }
                    }
                }

                override suspend fun completeProject(projectQuery: String): JsonObject {
                    val latestProjects = (projectsState.value as? UiState.Success)?.data.orEmpty()
                    when (val match = matchAgentTitle(latestProjects, projectQuery, { it.title })) {
                        AgentTitleMatch.None ->
                            return JsonObject(mapOf("success" to JsonPrimitive(false), "reason" to JsonPrimitive("Aucun projet trouvé pour '$projectQuery'.")))
                        is AgentTitleMatch.Ambiguous ->
                            return JsonObject(mapOf(
                                "success" to JsonPrimitive(false),
                                "reason" to JsonPrimitive("Plusieurs projets correspondent; précisez le titre exact."),
                                "matches" to JsonArray(match.titles.map { JsonPrimitive(it) })
                            ))
                        is AgentTitleMatch.Unique -> {
                            val project = match.item
                            if (project.status != "completed") {
                                repository.updateProject(project.copy(status = "completed"))
                            }
                            return JsonObject(mapOf(
                                "success" to JsonPrimitive(true),
                                "title" to JsonPrimitive(project.title),
                                "alreadyCompleted" to JsonPrimitive(project.status == "completed")
                            ))
                        }
                    }
                }

                override suspend fun deleteProject(projectQuery: String): JsonObject {
                    val latestProjects = (projectsState.value as? UiState.Success)?.data.orEmpty()
                    when (val match = matchAgentTitle(latestProjects, projectQuery, { it.title }, requireExact = true)) {
                        AgentTitleMatch.None ->
                            return JsonObject(mapOf("success" to JsonPrimitive(false), "reason" to JsonPrimitive("Aucun projet trouvé pour '$projectQuery' (titre exact requis).")))
                        is AgentTitleMatch.Ambiguous ->
                            return JsonObject(mapOf(
                                "success" to JsonPrimitive(false),
                                "reason" to JsonPrimitive("Plusieurs projets portent ce titre exact."),
                                "matches" to JsonArray(match.titles.map { JsonPrimitive(it) })
                            ))
                        is AgentTitleMatch.Unique -> {
                            repository.deleteProject(currentUserId, match.item.id)
                            return JsonObject(mapOf(
                                "success" to JsonPrimitive(true),
                                "deletedTitle" to JsonPrimitive(match.item.title)
                            ))
                        }
                    }
                }

                override suspend fun toggleHabit(habitQuery: String, dateIso: String?): JsonObject {
                    val latestHabits = (habitsState.value as? UiState.Success)?.data.orEmpty()
                    val date = dateIso?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                        ?: if (dateIso == null) LocalDate.now() else null
                    if (date == null) {
                        return JsonObject(mapOf("success" to JsonPrimitive(false), "error" to JsonPrimitive("Date invalide : format AAAA-MM-JJ requis.")))
                    }
                    when (val match = matchAgentTitle(latestHabits, habitQuery, { it.title })) {
                        AgentTitleMatch.None ->
                            return JsonObject(mapOf("success" to JsonPrimitive(false), "reason" to JsonPrimitive("Aucune habitude trouvée pour '$habitQuery'.")))
                        is AgentTitleMatch.Ambiguous ->
                            return JsonObject(mapOf(
                                "success" to JsonPrimitive(false),
                                "reason" to JsonPrimitive("Plusieurs habitudes correspondent; précisez le nom exact."),
                                "matches" to JsonArray(match.titles.map { JsonPrimitive(it) })
                            ))
                        is AgentTitleMatch.Unique -> {
                            val habit = match.item
                            val wasCompleted = date.toString() in habit.completedDates
                            repository.toggleHabitForDate(currentUserId, habit, date.toString())
                            return JsonObject(mapOf(
                                "success" to JsonPrimitive(true),
                                "title" to JsonPrimitive(habit.title),
                                "dateIso" to JsonPrimitive(date.toString()),
                                "completed" to JsonPrimitive(!wasCompleted)
                            ))
                        }
                    }
                }

                override suspend fun deleteHabit(habitQuery: String): JsonObject {
                    val latestHabits = (habitsState.value as? UiState.Success)?.data.orEmpty()
                    when (val match = matchAgentTitle(latestHabits, habitQuery, { it.title }, requireExact = true)) {
                        AgentTitleMatch.None ->
                            return JsonObject(mapOf("success" to JsonPrimitive(false), "reason" to JsonPrimitive("Aucune habitude trouvée pour '$habitQuery' (nom exact requis).")))
                        is AgentTitleMatch.Ambiguous ->
                            return JsonObject(mapOf(
                                "success" to JsonPrimitive(false),
                                "reason" to JsonPrimitive("Plusieurs habitudes portent ce nom exact."),
                                "matches" to JsonArray(match.titles.map { JsonPrimitive(it) })
                            ))
                        is AgentTitleMatch.Unique -> {
                            repository.deleteHabit(currentUserId, match.item.id)
                            return JsonObject(mapOf(
                                "success" to JsonPrimitive(true),
                                "deletedTitle" to JsonPrimitive(match.item.title)
                            ))
                        }
                    }
                }

                override suspend fun listLibrary(): JsonObject {
                    val folders = (libraryFoldersState.value as? UiState.Success)?.data.orEmpty()
                    val items = (libraryItemsState.value as? UiState.Success)?.data.orEmpty()
                    val folderNames = folders.associate { folder -> folder.id to folder.name }
                    return JsonObject(mapOf(
                        "folders" to JsonArray(folders.take(30).map { folder ->
                            JsonObject(mapOf(
                                "name" to JsonPrimitive(folder.name),
                                "kind" to JsonPrimitive(folder.kind)
                            ))
                        }),
                        "items" to JsonArray(items.take(40).map { item ->
                            JsonObject(mapOf(
                                "title" to JsonPrimitive(item.title),
                                "category" to JsonPrimitive(item.category),
                                "folder" to JsonPrimitive(folderNames[item.folderId] ?: ""),
                                "source" to JsonPrimitive(item.source),
                                "createdAt" to JsonPrimitive(item.createdAt?.toDate()?.toInstant()?.toString() ?: "")
                            ))
                        }),
                        "itemCount" to JsonPrimitive(items.size)
                    ))
                }

                override suspend fun addLibraryItem(
                    title: String,
                    textContent: String,
                    category: String?,
                    folderName: String?
                ): JsonObject {
                    if (title.isBlank() || textContent.isBlank()) {
                        return JsonObject(mapOf("success" to JsonPrimitive(false), "error" to JsonPrimitive("Le titre et le contenu sont obligatoires.")))
                    }
                    val folderId = if (!folderName.isNullOrBlank()) {
                        val folders = (libraryFoldersState.value as? UiState.Success)?.data.orEmpty()
                        val existing = folders.firstOrNull { it.name.equals(folderName.trim(), ignoreCase = true) }
                        existing?.id ?: repository.createLibraryFolder(currentUserId, folderName.trim().take(80), LibraryFolderKind.AGENT.key)
                    } else ""
                    val id = repository.createLibraryItem(
                        userId = currentUserId,
                        folderId = folderId,
                        title = title.trim().take(120),
                        category = LibraryItemCategory.sanitize(category),
                        source = LibraryItemSource.AGENT.key,
                        mimeType = "markdown",
                        textContent = textContent.take(20000),
                        fileName = ""
                    )
                    return JsonObject(mapOf(
                        "success" to JsonPrimitive(true),
                        "itemId" to JsonPrimitive(id),
                        "title" to JsonPrimitive(title.trim().take(120)),
                        "folder" to JsonPrimitive(folderName?.trim() ?: "")
                    ))
                }

                override suspend fun listProgress(): JsonObject {
                    val tasks = (tasksState.value as? UiState.Success)?.data ?: currentTasks
                    val total = tasks.size
                    val completed = tasks.count { it.completed }
                    val pending = total - completed
                    val highPriorityPending = tasks.count { !it.completed && it.priority == "high" }
                    val since = LocalDate.now().minusDays(30).toString()
                    val sessions = (sessionsState.value as? UiState.Success)?.data.orEmpty().filter { it.dateIso >= since }
                    val focusMinutes = sessions.sumOf { it.durationMinutes }
                    val minutesByCourse = sessions.groupBy { it.courseTitle.ifBlank { "Sans matière" } }
                        .mapValues { (_, list) -> list.sumOf { it.durationMinutes } }
                    val topCourses = minutesByCourse.entries
                        .sortedByDescending { it.value }
                        .take(10)
                        .map { (course, minutes) -> JsonObject(mapOf(
                            "course" to JsonPrimitive(course),
                            "minutes" to JsonPrimitive(minutes)
                        )) }
                    val habits = (habitsState.value as? UiState.Success)?.data.orEmpty()
                    val habitStreaks = habits
                        .sortedByDescending { it.streakDays }
                        .take(5)
                        .map { habit -> JsonObject(mapOf(
                            "title" to JsonPrimitive(habit.title),
                            "streakDays" to JsonPrimitive(habit.streakDays)
                        )) }
                    return JsonObject(mapOf(
                        "tasksTotal" to JsonPrimitive(total),
                        "tasksCompleted" to JsonPrimitive(completed),
                        "tasksPending" to JsonPrimitive(pending),
                        "completionRate" to JsonPrimitive(if (total == 0) 0.0 else completed.toDouble() / total),
                        "highPriorityPending" to JsonPrimitive(highPriorityPending),
                        "focusMinutesLast30Days" to JsonPrimitive(focusMinutes),
                        "focusSessionsLast30Days" to JsonPrimitive(sessions.size),
                        "focusMinutesByCourse" to JsonArray(topCourses),
                        "habitStreaks" to JsonArray(habitStreaks)
                    ))
                }

                override suspend fun generateImage(prompt: String): JsonObject {
                    val settings = currentAgentSettings
                    if (!settings.imageEnabled || settings.imageProvider == "none") {
                        return JsonObject(mapOf("success" to JsonPrimitive(false), "error" to JsonPrimitive("Génération désactivée. Activez-la dans Paramètres → Recherche & Images (OpenAI ou OpenRouter + clé locale).")))
                    }
                    val key = resolveImageKey(settings.imageProvider)
                    return try {
                        val images = imageGenerationRepository.generate(prompt, settings.imageProvider, key, settings.imageSize)
                        var saved = 0
                        for (image in images) {
                            val title = prompt.take(60).ifBlank { "Image générée" }
                            val content = "Image générée via ${settings.imageProvider} — prompt: $prompt\nURL: ${image.url}\n${image.revisedPrompt?.let { "Prompt révisé: $it" } ?: ""}".take(800000)
                            repository.createLibraryItem(
                                userId = currentUserId,
                                folderId = "",
                                title = title,
                                category = LibraryItemCategory.OTHER.key,
                                source = LibraryItemSource.AGENT.key,
                                mimeType = "text",
                                textContent = content,
                                fileName = ""
                            )
                            saved++
                        }
                        JsonObject(mapOf(
                            "success" to JsonPrimitive(true),
                            "provider" to JsonPrimitive(settings.imageProvider),
                            "imagesSaved" to JsonPrimitive(saved)
                        ))
                    } catch (e: CancellationException) { throw e } catch (e: Exception) {
                        JsonObject(mapOf("success" to JsonPrimitive(false), "error" to JsonPrimitive(e.localizedMessage ?: "Génération d'image impossible.")))
                    }
                }

                override suspend fun listFocusProfiles(): JsonObject {
                    val profiles = (focusProfilesState.value as? UiState.Success)?.data.orEmpty()
                    val arr = JsonArray(
                        profiles.take(30).map { profile ->
                            JsonObject(mapOf(
                                "title" to JsonPrimitive(profile.title),
                                "learningTopic" to JsonPrimitive(profile.learningTopic),
                                "iconKey" to JsonPrimitive(profile.iconKey),
                                "colorIndex" to JsonPrimitive(profile.colorIndex),
                                "defaultMinutes" to JsonPrimitive(profile.defaultMinutes),
                                "totalFocusMinutes" to JsonPrimitive(profile.totalFocusMinutes)
                            ))
                        }
                    )
                    return JsonObject(mapOf(
                        "count" to JsonPrimitive(profiles.size),
                        "profiles" to arr
                    ))
                }

                override suspend fun createFocusProfile(
                    title: String,
                    learningTopic: String,
                    iconKey: String,
                    colorIndex: Int,
                    defaultMinutes: Int
                ): JsonObject {
                    val safeTitle = title.trim().take(100)
                    if (safeTitle.isBlank()) {
                        return JsonObject(mapOf("success" to JsonPrimitive(false), "error" to JsonPrimitive("Le nom du profil de focus est obligatoire.")))
                    }
                    return try {
                        val createdId = repository.createFocusProfile(
                            userId = currentUserId,
                            title = safeTitle,
                            learningTopic = learningTopic.trim().take(220),
                            iconKey = iconKey.trim().take(40).ifBlank { "brain" },
                            colorIndex = colorIndex.toLong().coerceIn(0L, 15L),
                            defaultMinutes = defaultMinutes.toLong().coerceIn(5L, 180L)
                        )
                        JsonObject(mapOf(
                            "success" to JsonPrimitive(true),
                            "profileId" to JsonPrimitive(createdId),
                            "title" to JsonPrimitive(safeTitle)
                        ))
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        JsonObject(mapOf("success" to JsonPrimitive(false), "error" to JsonPrimitive(e.localizedMessage ?: "Impossible de créer le profil de focus.")))
                    }
                }

                override suspend fun deleteFocusProfile(profileQuery: String): JsonObject {
                    val items = (focusProfilesState.value as? UiState.Success)?.data.orEmpty()
                    when (val match = matchAgentTitle(items, profileQuery, { it.title }, requireExact = true)) {
                        AgentTitleMatch.None ->
                            return JsonObject(mapOf("success" to JsonPrimitive(false), "reason" to JsonPrimitive("Aucun profil Focus trouvé pour '$profileQuery' (titre exact requis).")))
                        is AgentTitleMatch.Ambiguous ->
                            return JsonObject(mapOf(
                                "success" to JsonPrimitive(false),
                                "reason" to JsonPrimitive("Plusieurs profils Focus correspondent; précisez le titre exact."),
                                "matches" to JsonArray(match.titles.map { JsonPrimitive(it) })
                            ))
                        is AgentTitleMatch.Unique -> {
                            repository.deleteFocusProfile(currentUserId, match.item.id)
                            if (_focusState.value.selectedFocusProfileId == match.item.id) {
                                _focusState.value = _focusState.value.copy(
                                    selectedFocusProfileId = "",
                                    selectedFocusProfileTitle = ""
                                )
                            }
                            return JsonObject(mapOf(
                                "success" to JsonPrimitive(true),
                                "deletedTitle" to JsonPrimitive(match.item.title),
                                "linkedTasks" to JsonPrimitive("Conservées, sans profil associé")
                            ))
                        }
                    }
                }

                override suspend fun updateUserProfile(
                    displayName: String?,
                    major: String?,
                    dailyGoalTasks: Int?,
                    gender: String?,
                    profession: String?,
                    customProfession: String?,
                    birthYear: Int?,
                    age: Int?
                ): JsonObject {
                    val current = (profileState.value as? UiState.Success)?.data
                        ?: return JsonObject(mapOf("success" to JsonPrimitive(false), "error" to JsonPrimitive("Profil introuvable.")))
                    val safeName = displayName?.trim()?.replace(Regex("\\s+"), " ")?.take(80)?.ifBlank { current.displayName } ?: current.displayName
                    val safeMajor = major?.trim()?.take(80)?.ifBlank { current.major } ?: current.major
                    val safeGoal = dailyGoalTasks?.toLong()?.coerceIn(1L, 50L) ?: current.dailyGoalTasks
                    return try {
                        repository.updateProfile(
                            userId = currentUserId,
                            displayName = safeName,
                            major = safeMajor,
                            dailyGoalTasks = safeGoal,
                            gender = gender,
                            birthYear = birthYear?.toLong(),
                            age = age?.toLong(),
                            profession = profession,
                            customProfession = customProfession
                        )
                        JsonObject(mapOf(
                            "success" to JsonPrimitive(true),
                            "displayName" to JsonPrimitive(safeName),
                            "major" to JsonPrimitive(safeMajor),
                            "dailyGoalTasks" to JsonPrimitive(safeGoal)
                        ))
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        JsonObject(mapOf("success" to JsonPrimitive(false), "error" to JsonPrimitive(e.localizedMessage ?: "Impossible de mettre à jour le profil.")))
                    }
                }

                override suspend fun listNavigationLayout(): JsonObject {
                    val layout = navigationLayout.value
                    return JsonObject(mapOf(
                        "order" to JsonArray(layout.order.map(::JsonPrimitive)),
                        "hidden" to JsonArray(layout.hidden.map(::JsonPrimitive)),
                        "visible" to JsonArray(layout.visible.map(::JsonPrimitive)),
                        "icons" to JsonObject(layout.icons.mapValues { (_, icon) -> JsonPrimitive(icon) })
                    ))
                }

                override suspend fun setNavigationItemVisibility(route: String, action: String): JsonObject {
                    val current = navigationLayout.value
                    val updated = current.setVisible(route, visible = action == "show")
                    if (updated == current) {
                        val reason = when {
                            action == "show" -> "Onglet déjà visible ou inconnu."
                            route == "home" -> "L'accueil ne peut pas être masqué."
                            else -> "Onglet déjà masqué ou limite de 8 onglets masqués atteinte."
                        }
                        return JsonObject(mapOf("success" to JsonPrimitive(false), "reason" to JsonPrimitive(reason)))
                    }
                    return try {
                        repository.saveNavigationLayout(currentUserId, updated)
                        JsonObject(mapOf(
                            "success" to JsonPrimitive(true),
                            "route" to JsonPrimitive(route),
                            "action" to JsonPrimitive(action),
                            "hidden" to JsonArray(updated.normalized().hidden.map(::JsonPrimitive))
                        ))
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        JsonObject(mapOf("success" to JsonPrimitive(false), "error" to JsonPrimitive(e.localizedMessage ?: "Impossible d'enregistrer la barre de navigation.")))
                    }
                }

                override suspend fun moveNavigationItem(route: String, direction: String): JsonObject {
                    val current = navigationLayout.value
                    val updated = current.move(route, if (direction == "left") -1 else 1)
                    if (updated == current) {
                        return JsonObject(mapOf("success" to JsonPrimitive(false), "reason" to JsonPrimitive("Déplacement impossible (bord de la barre ou onglet inconnu).")))
                    }
                    return try {
                        repository.saveNavigationLayout(currentUserId, updated)
                        JsonObject(mapOf(
                            "success" to JsonPrimitive(true),
                            "route" to JsonPrimitive(route),
                            "direction" to JsonPrimitive(direction),
                            "order" to JsonArray(updated.normalized().order.map(::JsonPrimitive))
                        ))
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        JsonObject(mapOf("success" to JsonPrimitive(false), "error" to JsonPrimitive(e.localizedMessage ?: "Impossible d'enregistrer la barre de navigation.")))
                    }
                }

                override suspend fun setNavigationItemIcon(route: String, icon: String): JsonObject {
                    val current = navigationLayout.value
                    val updated = current.copy(icons = current.icons + (route to icon)).normalized()
                    return try {
                        repository.saveNavigationLayout(currentUserId, updated)
                        JsonObject(mapOf(
                            "success" to JsonPrimitive(true),
                            "route" to JsonPrimitive(route),
                            "icon" to JsonPrimitive(icon)
                        ))
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        JsonObject(mapOf("success" to JsonPrimitive(false), "error" to JsonPrimitive(e.localizedMessage ?: "Impossible d'enregistrer la barre de navigation.")))
                    }
                }
            }

            try {
                val configuredKey = if (currentAgentSettings.agentProvider != AgentProvider.FIREBASE.id) {
                    resolveAgentKey(currentAgentSettings.agentProvider)
                } else null
                val result = aiAgentRepository.sendMessage(
                    userPrompt = trimmed,
                    contextSnapshot = snapshot,
                    executor = executor,
                    settings = currentAgentSettings,
                    apiKey = configuredKey,
                    skillKey = skillKey,
                    onTextUpdate = { partialText ->
                        if (_agentProgress.value.belongsTo(assistantId)) {
                            _agentMessages.value = _agentMessages.value.map { message ->
                                if (message.id == assistantId) message.copy(text = partialText.ifBlank { "…" }) else message
                            }
                        }
                    },
                    onActivity = { event ->
                        val turn = _agentProgress.value
                        if (turn != null && turn.belongsTo(assistantId)) _agentProgress.value = turn.record(event)
                    },
                )
                coroutineContext.ensureActive()
                if (!_agentProgress.value.belongsTo(assistantId)) return@launch
                val tokensIn = result.inputTokens ?: 0L
                val tokensOut = result.outputTokens ?: 0L
                val pricing = _agentModels.value.firstOrNull { it.id == currentAgentSettings.agentModel }
                val estimatedCost = if (result.inputTokens != null && result.outputTokens != null &&
                    pricing?.promptUsdPerMillion != null && pricing.outputUsdPerMillion != null
                ) {
                    tokensIn * pricing.promptUsdPerMillion / 1_000_000.0 + tokensOut * pricing.outputUsdPerMillion / 1_000_000.0
                } else null
                runCatching {
                    themePreferencesStore.recordAgentUsage(
                    AgentUsageRecord(
                        id = UUID.randomUUID().toString(),
                        providerId = currentAgentSettings.agentProvider,
                        modelId = currentAgentSettings.agentModel,
                        createdAtMillis = System.currentTimeMillis(),
                        inputTokens = tokensIn,
                        outputTokens = tokensOut,
                        estimatedCostUsd = estimatedCost,
                        costNote = when {
                            result.inputTokens == null || result.outputTokens == null -> "Le fournisseur n'a pas renvoyé les compteurs de tokens."
                            estimatedCost == null -> "Tokens reçus; tarif du modèle indisponible dans le catalogue chargé."
                            else -> "Estimation selon les tarifs renvoyés par le catalogue; vérifier la facture fournisseur."
                        }
                    )
                    )
                }
                coroutineContext.ensureActive()
                if (!_agentProgress.value.belongsTo(assistantId)) return@launch
                val completedMessages = _agentMessages.value.map { message ->
                    if (message.id == assistantId) message.copy(
                        text = result.replyText,
                        actions = result.actions,
                        elapsedMillis = (SystemClock.elapsedRealtime() - startedAt).coerceAtLeast(0),
                        reasoning = result.reasoningText.ifBlank { _agentProgress.value?.reasoningText.orEmpty() },
                    ) else message
                }
                updateActiveThreadMessages(completedMessages, persist = true)
            } catch (e: CancellationException) {
                val turn = _agentProgress.value?.takeIf { it.belongsTo(assistantId) }
                if (turn != null) updateActiveThreadMessages(_agentMessages.value.map { message ->
                    if (message.id == assistantId) stoppedAgentMessage(message, turn) else message
                }, persist = true)
                throw e
            } catch (e: Exception) {
                val turn = _agentProgress.value?.takeIf { it.belongsTo(assistantId) } ?: return@launch
                val errorMessages = _agentMessages.value.map { message ->
                    if (message.id == assistantId) message.copy(
                        text = e.localizedMessage ?: "Une erreur est survenue lors de l'appel au fournisseur IA.",
                        isError = true, actions = turn.tools,
                        elapsedMillis = (SystemClock.elapsedRealtime() - startedAt).coerceAtLeast(0),
                    ) else message
                }
                updateActiveThreadMessages(errorMessages, persist = true)
            } finally {
                if (_agentProgress.value.belongsTo(assistantId)) {
                    _agentProgress.value = null
                    _agentBusy.value = false
                }
            }
        }
    }

    fun updateAgentCapabilities(capabilities: Set<String>) {
        interruptAgentTurn()
        resetAgentConversation()
        viewModelScope.launch {
            themePreferencesStore.updateAgentCapabilities(capabilities)
        }
    }

    fun updateAgentPreferences(
        provider: String,
        baseUrl: String,
        model: String,
        reflection: String,
        capabilities: Set<String>,
        skills: List<AgentSkill>,
        newApiKey: String? = null,
        clearApiKey: Boolean = false
    ) {
        interruptAgentTurn()
        resetAgentConversation()
        viewModelScope.launch {
            themePreferencesStore.updateAgentPreferences(provider, baseUrl, model, reflection, capabilities, skills)
            if (clearApiKey) {
                themePreferencesStore.clearAgentApiKey(provider)
            } else if (!newApiKey.isNullOrBlank()) {
                themePreferencesStore.saveAgentApiKey(provider, newApiKey)
            }
            _agentApiKeyConfigured.value = isAgentConfigured(provider)
            resetAgentConversation()
        }
    }

    fun loadAgentModels(provider: String, baseUrl: String, apiKey: String?) {
        viewModelScope.launch {
            _agentModelsLoading.value = true
            _agentModelsError.value = null
            try {
                val storedKey = apiKey?.takeIf { it.isNotBlank() }
                    ?: resolveAgentKey(provider)
                _agentModels.value = agentModelCatalogRepository.loadModels(provider, baseUrl, storedKey)
                if (_agentModels.value.isEmpty()) _agentModelsError.value = "Aucun modèle de texte disponible pour ce fournisseur."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _agentModelsError.value = e.localizedMessage ?: "Impossible de charger les modèles."
                _agentModels.value = emptyList()
            } finally {
                _agentModelsLoading.value = false
            }
        }
    }

    fun clearAgentUsage() {
        viewModelScope.launch { themePreferencesStore.clearAgentUsage() }
    }

    // Phase 4a — recherche & images: gestion des clés locales et toggles explicites
    fun updateSearchSettings(provider: String, enabled: Boolean, apiKey: String? = null, clearKey: Boolean = false) {
        viewModelScope.launch {
            themePreferencesStore.updateSearchSettings(provider, enabled)
            if (clearKey) themePreferencesStore.clearSearchApiKey(provider)
            else if (!apiKey.isNullOrBlank()) themePreferencesStore.saveSearchApiKey(provider, apiKey)
        }
    }

    fun updateAgentGrounding(enabled: Boolean) {
        viewModelScope.launch { themePreferencesStore.updateAgentGrounding(enabled) }
    }

    fun updateAgentKoogResearch(enabled: Boolean) {
        viewModelScope.launch { themePreferencesStore.updateAgentKoogResearch(enabled) }
    }

    private val _composioStatus = MutableStateFlow<String?>(null)
    val composioStatus: StateFlow<String?> = _composioStatus.asStateFlow()

    /**
     * Crée un lien OAuth Composio (Connect Link) pour [toolkit] ("googlesuper" ou "notion") et
     * retourne l'URL à ouvrir dans le navigateur. Après autorisation, Composio redirige l'utilisateur
     * vers light://composio/oauth-return — MainActivity intercepte ce lien et rafraîchit les comptes.
     */
    suspend fun connectComposioToolkit(toolkit: String): String {
        val normalized = toolkit.lowercase().trim()
        require(normalized == "googlesuper" || normalized == "notion") { "Connecteur non pris en charge : $toolkit" }
        val idToken = composioIdToken()
            ?: error("Session Firebase indisponible : reconnectez-vous.")
        val label = if (normalized == "notion") "Notion" else "Google Super"
        _composioStatus.value = "Préparation de la connexion $label…"
        val link = composioClient.createConnectLink(idToken, normalized, "light://composio/oauth-return")
        _composioStatus.value = "Autorisez $label dans le navigateur, puis touchez « Rafraîchir les connexions »."
        return link.redirectUrl
    }

    fun updateComposio(enabled: Boolean, googleSuperEnabled: Boolean, notionEnabled: Boolean) {
        viewModelScope.launch {
            themePreferencesStore.updateComposioSettings(enabled, googleSuperEnabled, notionEnabled)
        }
    }

    /** Liste les comptes ACTIVE du user_id Composio et mémorise les identifiants par toolkit. */
    fun refreshComposioConnections() {
        viewModelScope.launch {
            val idToken = composioIdToken()
            if (idToken.isNullOrBlank()) {
                _composioStatus.value = "Session Firebase indisponible : reconnectez-vous pour utiliser les connecteurs Composio."
                return@launch
            }
            _composioStatus.value = "Connexion à Composio…"
            try {
                val accounts = composioClient.listConnectedAccounts(idToken)
                val google = accounts.firstOrNull { it.toolkit.contains("googlesuper") }
                val notion = accounts.firstOrNull { it.toolkit == "notion" }
                themePreferencesStore.saveComposioAccount("googlesuper", google?.id)
                themePreferencesStore.saveComposioAccount("notion", notion?.id)
                _composioStatus.value = buildString {
                    append("Google Super : ").append(google?.id?.let { "connecté (${it.take(12)}…)" } ?: "non connecté")
                    append(" · Notion : ").append(notion?.id?.let { "connecté (${it.take(12)}…)" } ?: "non connecté")
                }
            } catch (e: Exception) {
                _composioStatus.value = e.message ?: "Impossible de contacter Composio."
            }
        }
    }

    fun updateImageSettings(provider: String, enabled: Boolean, size: String, apiKey: String? = null, clearKey: Boolean = false) {
        viewModelScope.launch {
            themePreferencesStore.updateImageSettings(provider, enabled, size)
            if (clearKey) themePreferencesStore.clearImageApiKey(provider)
            else if (!apiKey.isNullOrBlank()) themePreferencesStore.saveImageApiKey(provider, apiKey)
        }
    }

    suspend fun getSearchApiKey(provider: String): String? = resolveSearchKey(provider)
    suspend fun getImageApiKey(provider: String): String? = resolveImageKey(provider)

    fun startNewAgentThread() {
        interruptAgentTurn()
        resetAgentConversation()
        val currentThread = _agentThreads.value.firstOrNull { it.id == _activeAgentThreadId.value }
        if (currentThread != null && _agentMessages.value.none { it.isUser }) {
            val resetMsgs = listOf(welcomeAgentMessage())
            _agentMessages.value = resetMsgs
            return
        }
        val fresh = createEmptyAgentThread()
        _agentThreads.value = listOf(fresh) + _agentThreads.value
        _activeAgentThreadId.value = fresh.id
        _agentMessages.value = fresh.messages
        persistThreads()
    }

    fun selectAgentThread(threadId: String) {
        if (threadId == _activeAgentThreadId.value) return
        val target = _agentThreads.value.firstOrNull { it.id == threadId } ?: return
        interruptAgentTurn()
        val restoredMsgs = target.messages.ifEmpty { listOf(welcomeAgentMessage()) }
        _activeAgentThreadId.value = target.id
        _agentMessages.value = restoredMsgs
        restoreAgentConversation(restoredMsgs)
    }

    fun deleteAgentThread(threadId: String) {
        val wasActive = threadId == _activeAgentThreadId.value
        if (wasActive) {
            interruptAgentTurn()
        }
        val remaining = _agentThreads.value.filterNot { it.id == threadId }
        if (remaining.isEmpty()) {
            val fresh = createEmptyAgentThread()
            _agentThreads.value = listOf(fresh)
            _activeAgentThreadId.value = fresh.id
            _agentMessages.value = fresh.messages
            resetAgentConversation()
        } else {
            _agentThreads.value = remaining
            if (wasActive) {
                val next = remaining.first()
                val restoredMsgs = next.messages.ifEmpty { listOf(welcomeAgentMessage()) }
                _activeAgentThreadId.value = next.id
                _agentMessages.value = restoredMsgs
                restoreAgentConversation(restoredMsgs)
            }
        }
        persistThreads()
    }

    fun clearAgentConversation() {
        interruptAgentTurn()
        resetAgentConversation()
        val resetMsgs = listOf(welcomeAgentMessage())
        val activeId = _activeAgentThreadId.value
        val updated = _agentThreads.value.map { thread ->
            if (thread.id == activeId) {
                thread.copy(
                    title = "Nouvelle discussion",
                    updatedAtMillis = System.currentTimeMillis(),
                    messages = resetMsgs
                )
            } else thread
        }
        _agentThreads.value = updated
        _agentMessages.value = resetMsgs
        persistThreads()
    }

    private fun updateActiveThreadMessages(messages: List<AgentChatMessage>, persist: Boolean) {
        _agentMessages.value = messages
        val activeId = _activeAgentThreadId.value
        val now = System.currentTimeMillis()
        val derivedTitle = deriveThreadTitle(messages)
        val existing = _agentThreads.value.firstOrNull { it.id == activeId }
        val updatedThread = (existing ?: AgentConversationThread(id = activeId)).copy(
            title = derivedTitle,
            updatedAtMillis = now,
            messages = messages
        )
        _agentThreads.value = listOf(updatedThread) + _agentThreads.value.filterNot { it.id == activeId }
        if (persist) persistThreads()
    }

    private fun persistThreads() {
        val store = agentThreadsStore ?: return
        val previousJob = persistThreadsJob
        persistThreadsJob = viewModelScope.launch {
            previousJob?.join()
            val snapshot = _agentThreads.value
            runCatching { store.saveThreads(snapshot) }
                .onFailure { Log.w(TAG, "Unable to persist agent threads", it) }
        }
    }

    private fun deriveThreadTitle(messages: List<AgentChatMessage>): String {
        val firstUserPrompt = messages.firstOrNull { it.isUser && it.text.isNotBlank() }?.text?.trim()
            ?: return "Nouvelle discussion"
        val clean = firstUserPrompt.replace('\n', ' ').trim()
        return if (clean.length > 42) "${clean.take(41).trimEnd()}…" else clean
    }

    private fun createEmptyAgentThread() = AgentConversationThread(
        title = "Nouvelle discussion",
        updatedAtMillis = System.currentTimeMillis(),
        messages = listOf(welcomeAgentMessage())
    )

    private fun welcomeAgentMessage() = AgentChatMessage(
        isUser = false,
        text = "Bonjour ! Je suis Light, votre assistant de travail. Selon les capacités autorisées, je peux consulter vos données d'étude, créer des tâches, matières, projets, habitudes et échéances, valider une tâche, changer le thème ou lancer Focus. Avant chaque action, je vous présente les détails et j'attends votre accord. Vous gérez mes accès dans Paramètres → Capacités de l’agent."
    )

    // Recherche web explicite (Tavily/Exa) — opt-in + clé locale, sources visibles
    private val _searchResults = MutableStateFlow<List<SearchResult>>(emptyList())
    val searchResults: StateFlow<List<SearchResult>> = _searchResults.asStateFlow()
    private val _searchLoading = MutableStateFlow(false)
    val searchLoading: StateFlow<Boolean> = _searchLoading.asStateFlow()
    private val _searchError = MutableStateFlow<String?>(null)
    val searchError: StateFlow<String?> = _searchError.asStateFlow()

    fun performSearch(query: String) {
        val settings = appSettings.value
        if (!settings.searchEnabled || settings.searchProvider == "none") {
            _searchError.value = "Recherche désactivée. Activez-la dans Paramètres → Recherche & Images."
            return
        }
        viewModelScope.launch {
            _searchLoading.value = true
            _searchError.value = null
            try {
                val key = resolveSearchKey(settings.searchProvider)
                val results = searchRepository.search(query, settings.searchProvider, key)
                _searchResults.value = results
                if (results.isEmpty()) _searchError.value = "Aucun résultat pour cette requête."
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                _searchError.value = e.localizedMessage ?: "Recherche indisponible."
                _searchResults.value = emptyList()
            } finally { _searchLoading.value = false }
        }
    }

    fun clearSearch() {
        _searchResults.value = emptyList()
        _searchError.value = null
    }

    // Génération d'images — OpenAI/OpenRouter, enregistrement en bibliothèque
    private val _imageGenerating = MutableStateFlow(false)
    val imageGenerating: StateFlow<Boolean> = _imageGenerating.asStateFlow()
    private val _imageError = MutableStateFlow<String?>(null)
    val imageError: StateFlow<String?> = _imageError.asStateFlow()

    fun generateImages(prompt: String, folderId: String = "", onSaved: (String) -> Unit = {}) {
        val settings = appSettings.value
        if (!settings.imageEnabled || settings.imageProvider == "none") {
            _imageError.value = "Génération désactivée. Activez-la dans Paramètres → Recherche & Images."
            return
        }
        viewModelScope.launch {
            _imageGenerating.value = true
            _imageError.value = null
            try {
                val key = resolveImageKey(settings.imageProvider)
                val images = imageGenerationRepository.generate(prompt, settings.imageProvider, key, settings.imageSize)
                for (img in images) {
                    // Enregistre chaque image comme artefact en bibliothèque (URL comme contenu, attribution)
                    val title = prompt.take(60).ifBlank { "Image générée" }
                    val content = "Image générée via ${settings.imageProvider} — prompt: $prompt\nURL: ${img.url}\n${img.revisedPrompt?.let { "Prompt révisé: $it" } ?: ""}".take(800000)
                    createLibraryItem(folderId, title, "other", "agent", "text", content, "")
                }
                onSaved("${images.size} image(s) enregistrée(s) dans la bibliothèque.")
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                _imageError.value = e.localizedMessage ?: "Génération indisponible."
            } finally { _imageGenerating.value = false }
        }
    }

    fun clearImageError() { _imageError.value = null }

    private fun unwrapFirestoreError(error: Throwable): FirebaseFirestoreException? =
        generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()

    override fun onCleared() {
        super.onCleared()
        timerJob?.cancel()
        focusAudioEngine.release()
    }
}
