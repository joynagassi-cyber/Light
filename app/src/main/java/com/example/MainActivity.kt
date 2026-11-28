package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.attemptAutoSignIn
import com.example.auth.authStateFlow
import com.example.auth.signOut
import com.example.data.firebase.configureAppCheck
import com.example.data.model.UiState
import com.example.data.network.NetworkMonitor
import com.example.data.preferences.AgentThreadsStore
import com.example.data.model.NotificationFrequency
import com.example.data.preferences.StudyAppSettings
import com.example.data.preferences.ThemePreferencesStore
import com.example.data.repository.AiPlannerRepository
import com.example.data.repository.StudyRepository
import com.example.data.repository.StudyWorkspaceRepository
import com.example.audio.FocusAudioTrack
import com.example.ui.FocusKind
import com.example.ui.StudyViewModel
import com.example.ui.components.AgentChatTopBar
import com.example.ui.components.AgentThreadsDrawerSheet
import com.example.ui.components.BottomNavTabUi
import com.example.ui.components.DualBottomNavigationBar
import com.example.ui.components.GradientPickerSheet
import com.example.ui.components.OfflineBanner
import com.example.ui.theme.GradientScreenSurface
import com.example.ui.screens.AgentChatScreen
import com.example.ui.screens.AgentCapabilitiesScreen
import com.example.ui.screens.NavigationSettingsScreen
import com.example.ui.screens.SettingsPageHeader
import com.example.ui.screens.WorkspaceProfilePage
import com.example.ui.screens.navigationIcon
import com.example.ui.theme.LightSpacing
import com.example.ui.screens.AuthScreen
import com.example.data.repository.LocalTestStudyRepository
import com.example.ui.screens.CountdownScreen
import com.example.ui.screens.EisenhowerScreen
import com.example.ui.screens.FocusAnalyticsScreen
import com.example.ui.screens.FocusProfilesScreen
import com.example.ui.screens.FocusScreen
import com.example.ui.screens.ImmersiveFocusSession
import com.example.ui.screens.GanttScreen
import com.example.ui.screens.HabitsScreen
import com.example.ui.screens.HomeDashboardScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.MoreHubScreen
import com.example.ui.screens.MoreSubPage
import com.example.ui.screens.StreamChatScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.PlannerScreen
import com.example.ui.screens.ProfileErrorScreen
import com.example.ui.screens.ProfileInitializingScreen
import com.example.ui.screens.ProgressScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TaskCreationScreen
import com.example.ui.theme.LightThemeProvider
import com.example.ui.theme.LocalLightGradient
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.PersistentCacheSettings
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

private enum class LightTab(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    HOME("home", R.string.nav_home, Icons.Rounded.Home, Icons.Outlined.Home),
    PLANNER("planner", R.string.nav_planner, Icons.Rounded.CalendarMonth, Icons.Outlined.CalendarMonth),
    FOCUS("focus", R.string.nav_focus, Icons.Rounded.Timer, Icons.Outlined.Timer),
    MATRIX("matrix", R.string.nav_matrix, Icons.Rounded.GridView, Icons.Outlined.GridView),
    LIBRARY("library", R.string.nav_library, Icons.Rounded.Description, Icons.Rounded.Description),
    AGENT("agent", R.string.nav_agent, Icons.Rounded.AutoAwesome, Icons.Rounded.AutoAwesome),
    SEARCH("search", R.string.nav_search, Icons.Rounded.Search, Icons.Rounded.Search),
    PROGRESS("progress", R.string.nav_progress, Icons.Rounded.BarChart, Icons.Rounded.BarChart),
    HABITS("habits", R.string.nav_habits, Icons.Rounded.SelfImprovement, Icons.Rounded.SelfImprovement),
    COUNTDOWN("countdown", R.string.nav_countdown, Icons.Rounded.Event, Icons.Rounded.Event),
    PROJECTS("projects", R.string.nav_projects, Icons.Rounded.DateRange, Icons.Rounded.DateRange),
    FOCUS_PROFILES("focus_profiles", R.string.nav_focus_profiles, Icons.Rounded.School, Icons.Rounded.School),
    FOCUS_ANALYTICS("focus_analytics", R.string.nav_focus_analytics, Icons.Rounded.Insights, Icons.Rounded.Insights),
    MORE("more", R.string.nav_more, Icons.Rounded.Explore, Icons.Rounded.Explore)
}

private enum class SettingsPage {
    NAVIGATION, CAPABILITIES, PROFILE,
    NOTIFICATIONS, NOTIF_FREQUENCY, CALENDAR_VIEW, APPEARANCE, TIMER_DURATIONS,
    COURSES, ADD_COURSE, FOCUS_UNIVERSE, THEMES, GRADIENTS, SEARCH_IMAGE
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)

        // App Check MUST be initialized with launch intent before setContent or ViewModels
        configureAppCheck(this, intent)
        enableEdgeToEdge()

        setContent {
            LightAppRoot()
        }
    }
}

@Composable
private fun LightAppRoot() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val themeStore = remember(context) { ThemePreferencesStore(context.applicationContext) }
    val localGradientId by themeStore.selectedGradientId.collectAsStateWithLifecycle(initialValue = "aurore_lavande")
    val themeSettings by themeStore.appSettings.collectAsStateWithLifecycle(initialValue = StudyAppSettings())
    val networkMonitor = remember(context) { NetworkMonitor(context.applicationContext) }
    DisposableEffect(networkMonitor) {
        networkMonitor.start()
        onDispose { networkMonitor.stop() }
    }
    val isOnline by networkMonitor.isOnline.collectAsStateWithLifecycle()

    val auth = remember {
        runCatching {
            val app = FirebaseApp.getApps(context).firstOrNull()
                ?: FirebaseApp.initializeApp(context)
            app?.let { FirebaseAuth.getInstance(it) }
        }.getOrNull()
    }
    val authState = remember(auth) { auth?.authStateFlow() ?: flowOf(auth?.currentUser) }
    val currentUser by authState.collectAsStateWithLifecycle(initialValue = auth?.currentUser)
    var startupChecked by remember { mutableStateOf(false) }

    LaunchedEffect(currentUser, auth) {
        when {
            auth == null -> startupChecked = true
            currentUser != null -> startupChecked = true
            else -> {
                val credentialManager = CredentialManager.create(context)
                attemptAutoSignIn(
                    context = context,
                    credentialManager = credentialManager,
                    onAuthSuccess = { startupChecked = true },
                    onUnauthenticated = { startupChecked = true },
                    scope = scope
                )
            }
        }
    }

    val user = currentUser
    var guestModeActive by rememberSaveable { mutableStateOf(false) }

    if (!startupChecked) {
        LightThemeProvider(
            selectedGradientId = localGradientId,
            selectedThemeId = themeSettings.selectedThemeId,
            appearanceModeKey = themeSettings.appearanceMode,
            glassEnabled = themeSettings.glassEnabled,
            wrapWithGradientSurface = true
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = LocalLightGradient.current.accentColor)
            }
        }
    } else if ((user != null && auth != null) || guestModeActive) {
        val activeUid = user?.uid ?: "local_guest_user"
        val activeAuth = auth
        val repositoryFactory: (android.app.Application) -> StudyWorkspaceRepository = { app ->
            if (user != null && activeAuth != null) {
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId).also { firestore ->
                    runCatching {
                        firestore.firestoreSettings = FirebaseFirestoreSettings.Builder()
                            .setLocalCacheSettings(PersistentCacheSettings.newBuilder().build())
                            .build()
                    }
                }
                StudyRepository(db, activeAuth)
            } else {
                LocalTestStudyRepository(app)
            }
        }
        key(activeUid) {
            AuthenticatedStudyShell(
                userId = activeUid,
                initialDisplayName = user?.displayName ?: "Étudiante",
                initialEmail = user?.email ?: "invite@light.app",
                photoUrl = user?.photoUrl?.toString(),
                isOnlineFlow = networkMonitor.isOnline,
                themeStore = themeStore,
                repositoryFactory = repositoryFactory,
            )
        }
    } else {
        LightThemeProvider(
            selectedGradientId = localGradientId,
            selectedThemeId = themeSettings.selectedThemeId,
            appearanceModeKey = themeSettings.appearanceMode,
            glassEnabled = themeSettings.glassEnabled
        ) {
            AuthScreen(
                onAuthSuccess = { startupChecked = true },
                onContinueAsGuest = { guestModeActive = true }
            )
        }
    }
}

@Composable
private fun AuthenticatedStudyShell(
    userId: String,
    initialDisplayName: String,
    initialEmail: String,
    photoUrl: String?,
    isOnlineFlow: StateFlow<Boolean>,
    themeStore: ThemePreferencesStore,
    repositoryFactory: (android.app.Application) -> StudyWorkspaceRepository,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }

    val viewModel: StudyViewModel = viewModel(
        key = userId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                StudyViewModel(
                    repository = repositoryFactory(app),
                    aiPlannerRepository = AiPlannerRepository(),
                    themePreferencesStore = themeStore,
                    currentUserId = userId,
                    initialDisplayName = initialDisplayName,
                    initialEmail = initialEmail,
                    isOnline = isOnlineFlow,
                    isLocalMode = false,
                    agentThreadsStore = AgentThreadsStore(app, userId)
                )
            }
        }
    )

    val selectedGradientId by viewModel.selectedGradientId.collectAsStateWithLifecycle()
    val appSettings by viewModel.appSettings.collectAsStateWithLifecycle()
    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val coursesState by viewModel.coursesState.collectAsStateWithLifecycle()
    val tasksState by viewModel.tasksState.collectAsStateWithLifecycle()
    val projectsState by viewModel.projectsState.collectAsStateWithLifecycle()
    val sessionsState by viewModel.sessionsState.collectAsStateWithLifecycle()
    val focusProfilesState by viewModel.focusProfilesState.collectAsStateWithLifecycle()
    val habitsState by viewModel.habitsState.collectAsStateWithLifecycle()
    val countdownsState by viewModel.countdownsState.collectAsStateWithLifecycle()
    val selectedDateIso by viewModel.selectedDateIso.collectAsStateWithLifecycle()
    val focusState by viewModel.focusState.collectAsStateWithLifecycle()
    val audioState by viewModel.audioState.collectAsStateWithLifecycle()
    val navigationLayout by viewModel.navigationLayout.collectAsStateWithLifecycle()
    val featureTabs = LightTab.entries.filterNot { it == LightTab.MORE }
    val navTabByRoute = featureTabs.associateBy { it.route }
    val navTabs = navigationLayout.visible.mapNotNull(navTabByRoute::get) + LightTab.MORE
    val excessTabs = navigationLayout.overflow.mapNotNull(navTabByRoute::get)
    val aiPlanState by viewModel.aiPlanState.collectAsStateWithLifecycle()
    val agentMessages by viewModel.agentMessages.collectAsStateWithLifecycle()
    val agentThreads by viewModel.agentThreads.collectAsStateWithLifecycle()
    val activeAgentThreadId by viewModel.activeAgentThreadId.collectAsStateWithLifecycle()
    val agentBusy by viewModel.agentBusy.collectAsStateWithLifecycle()
    val agentProgress by viewModel.agentProgress.collectAsStateWithLifecycle()
    val pendingAgentApproval by viewModel.pendingAgentApproval.collectAsStateWithLifecycle()
    val agentApiKeyConfigured by viewModel.agentApiKeyConfigured.collectAsStateWithLifecycle()
    val agentModels by viewModel.agentModels.collectAsStateWithLifecycle()
    val agentModelsLoading by viewModel.agentModelsLoading.collectAsStateWithLifecycle()
    val agentModelsError by viewModel.agentModelsError.collectAsStateWithLifecycle()
    val agentUsage by viewModel.agentUsage.collectAsStateWithLifecycle()
    val bannerMessage by viewModel.bannerMessage.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val isCreatingProfile by viewModel.isCreatingProfile.collectAsStateWithLifecycle()
    val profileInitError by viewModel.profileInitError.collectAsStateWithLifecycle()

    val profile = (profileState as? UiState.Success)?.data
    val profileGate = com.example.data.model.resolveProfileGate(profileState, isCreatingProfile, profileInitError)
    val profileErrorMessage = (profileGate as? com.example.data.model.ProfileGate.Error)?.message
    val courses = (coursesState as? UiState.Success)?.data.orEmpty()
    val tasks = (tasksState as? UiState.Success)?.data.orEmpty()
    val projects = (projectsState as? UiState.Success)?.data.orEmpty()
    val sessions = (sessionsState as? UiState.Success)?.data.orEmpty()
    val focusProfiles = (focusProfilesState as? UiState.Success)?.data.orEmpty()
    val habits = (habitsState as? UiState.Success)?.data.orEmpty()
    val countdowns = (countdownsState as? UiState.Success)?.data.orEmpty()
    val libraryFoldersState by viewModel.libraryFoldersState.collectAsStateWithLifecycle()
    val libraryItemsState by viewModel.libraryItemsState.collectAsStateWithLifecycle()
    val libraryItems = (libraryItemsState as? UiState.Success)?.data.orEmpty()
    val searchResults by viewModel.searchResults.collectAsStateWithLifecycle()
    val searchLoading by viewModel.searchLoading.collectAsStateWithLifecycle()
    val searchError by viewModel.searchError.collectAsStateWithLifecycle()
    val imageGenerating by viewModel.imageGenerating.collectAsStateWithLifecycle()
    val imageError by viewModel.imageError.collectAsStateWithLifecycle()

    var currentTab by rememberSaveable { mutableStateOf(LightTab.HOME) }
    var activeMorePage by rememberSaveable { mutableStateOf<MoreSubPage?>(null) }
    var moreMenuExpanded by remember { mutableStateOf(false) }
    var upperNavExpanded by rememberSaveable { mutableStateOf(false) }
    var focusProfileCreateTrigger by remember { mutableIntStateOf(0) }
    var initialFocusProfileDetailId by rememberSaveable { mutableStateOf("") }
    var habitCreateTrigger by remember { mutableIntStateOf(0) }
    var countdownCreateTrigger by remember { mutableIntStateOf(0) }
    var ganttCreateTrigger by remember { mutableIntStateOf(0) }
    var agentConfigTrigger by remember { mutableIntStateOf(0) }
    val agentDrawerState = rememberDrawerState(DrawerValue.Closed)
    var pendingTaskQuadrant by rememberSaveable { mutableStateOf<Int?>(null) }
    var pendingProjectId by rememberSaveable { mutableStateOf("") }
    var pendingFocusProfileId by rememberSaveable { mutableStateOf("") }
    var showGradientSheet by remember { mutableStateOf(false) }
    var showTaskCreation by rememberSaveable { mutableStateOf(false) }
    var showSettingsOverlay by rememberSaveable { mutableStateOf(false) }
    var settingsPage by rememberSaveable { mutableStateOf<SettingsPage?>(null) }
    var profileOpenedFromAvatar by rememberSaveable { mutableStateOf(false) }
    var navigationOpenedDirectly by rememberSaveable { mutableStateOf(false) }
    val openNavigationEditorDirectly: () -> Unit = {
        upperNavExpanded = false
        moreMenuExpanded = false
        navigationOpenedDirectly = true
        settingsPage = SettingsPage.NAVIGATION
        showSettingsOverlay = true
    }
    val backFromSettingsPage: () -> Unit = {
        when (settingsPage) {
            SettingsPage.ADD_COURSE -> settingsPage = SettingsPage.COURSES
            SettingsPage.PROFILE -> {
                if (profileOpenedFromAvatar) showSettingsOverlay = false
                profileOpenedFromAvatar = false
                settingsPage = null
            }
            SettingsPage.NAVIGATION -> {
                if (navigationOpenedDirectly) showSettingsOverlay = false
                navigationOpenedDirectly = false
                settingsPage = null
            }
            else -> {
                profileOpenedFromAvatar = false
                navigationOpenedDirectly = false
                settingsPage = null
            }
        }
    }
    var showOnboardingOverlay by rememberSaveable { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    val startFocusForTask: (com.example.data.model.StudyTask) -> Unit = { task ->
        val matchedFp = focusProfiles.firstOrNull { it.id == task.focusProfileId }
        viewModel.setFocusTarget(
            courseId = task.courseId,
            taskTitle = task.title,
            taskId = task.id,
            focusProfileId = matchedFp?.id ?: task.focusProfileId,
            focusProfileTitle = matchedFp?.title ?: task.focusProfileTitle
        )
        currentTab = LightTab.FOCUS
    }

    val handleSelectAudioTrack: (FocusAudioTrack) -> Unit = { track ->
        val wasSameAndPlaying = audioState.selectedTrack.id == track.id && audioState.isPlaying
        viewModel.selectAudioTrack(track.id)
        if (!audioState.isPlaying || wasSameAndPlaying) {
            viewModel.toggleAudioPlayback()
        }
    }

    LaunchedEffect(bannerMessage) {
        val msg = bannerMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearBanner()
        }
    }

    val isProfileError = profileGate is com.example.data.model.ProfileGate.Error
    val isInitializingProfile = profileGate is com.example.data.model.ProfileGate.Initializing
    val needsOnboarding = profileGate is com.example.data.model.ProfileGate.NeedsOnboarding || (showOnboardingOverlay && !isInitializingProfile && !isProfileError)
    var immersiveDismissed by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(focusState.isRunning) {
        if (!focusState.isRunning) immersiveDismissed = false
    }
    val showImmersiveFocus = currentTab == LightTab.FOCUS && focusState.isRunning && !immersiveDismissed &&
        !showSettingsOverlay && !showTaskCreation && !needsOnboarding && !isInitializingProfile && !isProfileError
    val isOnAgentChat = !needsOnboarding && !isInitializingProfile && !isProfileError &&
        currentTab == LightTab.MORE && activeMorePage == MoreSubPage.AGENT &&
        !showSettingsOverlay && !showTaskCreation

    if (!needsOnboarding && !isInitializingProfile && !isProfileError) {
        if (showImmersiveFocus) {
            BackHandler { immersiveDismissed = true }
        } else if (isOnAgentChat && agentDrawerState.isOpen) {
            BackHandler {
                scope.launch { agentDrawerState.close() }
            }
        } else if (showSettingsOverlay && !showTaskCreation) {
            BackHandler {
                if (settingsPage != null) backFromSettingsPage() else showSettingsOverlay = false
            }
        } else if (upperNavExpanded && !showSettingsOverlay && !showTaskCreation) {
            BackHandler {
                upperNavExpanded = false
            }
        } else if (currentTab == LightTab.MORE && activeMorePage != null && !showTaskCreation) {
            BackHandler {
                initialFocusProfileDetailId = ""
                activeMorePage = null
            }
        } else if (currentTab != LightTab.HOME && !showTaskCreation) {
            BackHandler {
                currentTab = LightTab.HOME
            }
        }
    }

    LightThemeProvider(
        selectedGradientId = selectedGradientId,
        selectedThemeId = appSettings.selectedThemeId,
        appearanceModeKey = appSettings.appearanceMode,
        glassEnabled = appSettings.glassEnabled,
        onSelectGradient = viewModel::selectGradient,
        wrapWithGradientSurface = !needsOnboarding
    ) {
        val gradient = LocalLightGradient.current

        if (isInitializingProfile) {
            ProfileInitializingScreen(accentColor = gradient.accentColor, isCreating = isCreatingProfile)
        } else if (isProfileError) {
            ProfileErrorScreen(
                message = profileErrorMessage ?: "Impossible de charger le profil.",
                onRetry = viewModel::retryProfileInit,
                accentColor = gradient.accentColor,
                isOnline = isOnline,
                isCreating = isCreatingProfile
            )
        } else if (needsOnboarding) {
            OnboardingScreen(
                initialProfile = profile,
                appSettings = appSettings,
                selectedGradientId = selectedGradientId,
                canSkipOrDismiss = profile?.onboardingCompleted == true,
                onPreviewGradient = viewModel::selectGradient,
                onFinishOnboarding = { name, gender, birthYear, age, profession, customProf, major, gradId, dailyGoal, notifEnabled, notifFreq, haptics, autoAudio, habitsList, adaptModules ->
                    viewModel.completeOnboarding(
                        context = context,
                        displayName = name,
                        gender = gender,
                        birthYear = birthYear,
                        age = age,
                        profession = profession,
                        customProfession = customProf,
                        major = major,
                        selectedGradientId = gradId,
                        dailyGoalTasks = dailyGoal,
                        notificationsEnabled = notifEnabled,
                        notificationFrequency = notifFreq,
                        hapticsEnabled = haptics,
                        autoPlayAudioWithFocus = autoAudio,
                        selectedHabits = habitsList,
                        adaptModulesToProfession = adaptModules,
                        onComplete = { showOnboardingOverlay = false }
                    )
                },
                onSkip = { showOnboardingOverlay = false }
            )
        } else if (showImmersiveFocus) {
            ImmersiveFocusSession(focusState, onExit = { immersiveDismissed = true })
        } else {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 700.dp

            val showContextFab = !showSettingsOverlay && !showTaskCreation && when {
                currentTab == LightTab.MORE -> activeMorePage in setOf(
                    MoreSubPage.FOCUS_PROFILES,
                    MoreSubPage.FOCUS_ANALYTICS,
                    MoreSubPage.PROGRESS,
                    MoreSubPage.HABITS,
                    MoreSubPage.COUNTDOWN,
                    MoreSubPage.SEARCH,
                    MoreSubPage.PROJECTS
                )
                else -> true
            }

            @Composable
            fun MoreOverflowDropdown(expanded: Boolean, onDismiss: () -> Unit) {
                DropdownMenu(
                    expanded = expanded,
                    onDismissRequest = onDismiss,
                    modifier = Modifier.testTag("more_overflow_menu")
                ) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = "Toutes les pages (Explorer)",
                                fontWeight = if (currentTab == LightTab.MORE && activeMorePage == null) FontWeight.Bold else FontWeight.Normal,
                                color = if (currentTab == LightTab.MORE && activeMorePage == null) gradient.accentColor else MaterialTheme.colorScheme.onSurface
                            )
                        },
                        leadingIcon = {
                            Icon(
                                Icons.Rounded.Explore,
                                contentDescription = null,
                                tint = if (currentTab == LightTab.MORE && activeMorePage == null) gradient.accentColor else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        onClick = {
                            onDismiss()
                            initialFocusProfileDetailId = ""
                            activeMorePage = null
                            currentTab = LightTab.MORE
                        },
                        modifier = Modifier.testTag("more_menu_explorer")
                    )
                    DropdownMenuItem(
                        text = { Text("Organiser la barre (Drag & Drop)") },
                        leadingIcon = {
                            Icon(
                                Icons.Rounded.Tune,
                                contentDescription = null,
                                tint = gradient.accentColor
                            )
                        },
                        onClick = {
                            onDismiss()
                            openNavigationEditorDirectly()
                        },
                        modifier = Modifier.testTag("more_menu_customize_nav")
                    )
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = "Assistant Light · IA",
                                fontWeight = if (currentTab == LightTab.MORE && activeMorePage == MoreSubPage.AGENT) FontWeight.Bold else FontWeight.Normal
                            )
                        },
                        leadingIcon = {
                            Icon(
                                Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = gradient.accentColor
                            )
                        },
                        onClick = {
                            onDismiss()
                            initialFocusProfileDetailId = ""
                            activeMorePage = MoreSubPage.AGENT
                            currentTab = LightTab.MORE
                        },
                        modifier = Modifier.testTag("more_menu_agent")
                    )
                }
            }

            val activeThreadTitle = remember(agentThreads, activeAgentThreadId) {
                agentThreads.firstOrNull { it.id == activeAgentThreadId }?.title ?: "Nouvelle discussion"
            }

            ModalNavigationDrawer(
                drawerState = agentDrawerState,
                gesturesEnabled = isOnAgentChat,
                drawerContent = {
                    AgentThreadsDrawerSheet(
                        threads = agentThreads,
                        activeThreadId = activeAgentThreadId,
                        onSelectThread = viewModel::selectAgentThread,
                        onNewThread = viewModel::startNewAgentThread,
                        onDeleteThread = viewModel::deleteAgentThread,
                        onCloseDrawer = { scope.launch { agentDrawerState.close() } },
                        drawerOpen = agentDrawerState.isOpen
                    )
                }
            ) {
            Scaffold(
                modifier = Modifier.fillMaxSize(),
                containerColor = Color.Transparent,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                topBar = {
                    if (isOnAgentChat) {
                        AgentChatTopBar(
                            activeThreadTitle = activeThreadTitle,
                            onOpenDrawer = { scope.launch { agentDrawerState.open() } },
                            onClearConversation = viewModel::clearAgentConversation,
                            onOpenAgentConfig = { agentConfigTrigger++ },
                            onOpenSettings = { showSettingsOverlay = true }
                        )
                    }
                },
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                floatingActionButton = {
                    if (showContextFab) {
                        val (fabIcon, fabLabel, fabContentDesc) = when {
                            currentTab == LightTab.FOCUS -> if (focusState.isRunning) {
                                Triple(Icons.Rounded.Pause, "Pause", "Mettre en pause Focus")
                            } else {
                                Triple(Icons.Rounded.PlayArrow, "Focus", "Démarrer le minuteur Focus")
                            }
                            currentTab == LightTab.MORE && activeMorePage == MoreSubPage.FOCUS_PROFILES ->
                                Triple(Icons.Rounded.Add, "Profil", "Nouveau profil de Focus")
                            currentTab == LightTab.MORE && activeMorePage == MoreSubPage.FOCUS_ANALYTICS ->
                                Triple(Icons.Rounded.PlayArrow, "Focus", "Ouvrir le minuteur Focus")
                            currentTab == LightTab.MORE && activeMorePage == MoreSubPage.HABITS ->
                                Triple(Icons.Rounded.Add, "Habitude", "Nouvelle habitude")
                            currentTab == LightTab.MORE && activeMorePage == MoreSubPage.COUNTDOWN ->
                                Triple(Icons.Rounded.Add, "Échéance", "Nouvelle échéance")
                            currentTab == LightTab.MORE && activeMorePage == MoreSubPage.PROJECTS ->
                                Triple(Icons.Rounded.Add, "Ajouter", "Ajouter une tâche ou un projet")
                            else -> Triple(Icons.Rounded.Add, "Tâche", "Ajouter une tâche")
                        }
                        ExtendedFloatingActionButton(
                            onClick = {
                                when {
                                    currentTab == LightTab.FOCUS -> viewModel.toggleFocusTimer(courses)
                                    currentTab == LightTab.MORE && activeMorePage == MoreSubPage.FOCUS_PROFILES ->
                                        focusProfileCreateTrigger++
                                    currentTab == LightTab.MORE && activeMorePage == MoreSubPage.FOCUS_ANALYTICS ->
                                        currentTab = LightTab.FOCUS
                                    currentTab == LightTab.MORE && activeMorePage == MoreSubPage.HABITS -> habitCreateTrigger++
                                    currentTab == LightTab.MORE && activeMorePage == MoreSubPage.COUNTDOWN -> countdownCreateTrigger++
                                    currentTab == LightTab.MORE && activeMorePage == MoreSubPage.PROJECTS -> ganttCreateTrigger++
                                    currentTab == LightTab.MATRIX -> {
                                        pendingTaskQuadrant = 1
                                        pendingProjectId = ""
                                        pendingFocusProfileId = ""
                                        showTaskCreation = true
                                    }
                                    else -> {
                                        pendingTaskQuadrant = null
                                        pendingProjectId = ""
                                        pendingFocusProfileId = ""
                                        showTaskCreation = true
                                    }
                                }
                            },
                            icon = { Icon(imageVector = fabIcon, contentDescription = fabContentDesc) },
                            text = { Text(text = fabLabel, fontWeight = FontWeight.SemiBold) },
                            containerColor = gradient.accentColor,
                            contentColor = Color.White,
                            shape = CircleShape,
                            modifier = Modifier.testTag("context_fab")
                        )
                    }
                },
                bottomBar = {
                    if (!useRail) {
                        val lowerUiTabs = navTabs.map { tab ->
                            val resolvedIcon = navigationIcon(navigationLayout.icons[tab.route])
                            BottomNavTabUi(
                                route = tab.route,
                                label = stringResource(tab.labelRes),
                                selectedIcon = resolvedIcon ?: tab.selectedIcon,
                                unselectedIcon = resolvedIcon ?: tab.unselectedIcon,
                                isExplorer = tab == LightTab.MORE
                            )
                        }
                        val excessUiTabs = excessTabs.map { tab ->
                            val resolvedIcon = navigationIcon(navigationLayout.icons[tab.route])
                            BottomNavTabUi(
                                route = tab.route,
                                label = stringResource(tab.labelRes),
                                selectedIcon = resolvedIcon ?: tab.selectedIcon,
                                unselectedIcon = resolvedIcon ?: tab.unselectedIcon
                            )
                        }
                        DualBottomNavigationBar(
                            lowerTabs = lowerUiTabs,
                            excessTabs = excessUiTabs,
                            activeRoute = currentTab.route,
                            upperExpanded = upperNavExpanded,
                            onSelectLowerTab = { route ->
                                if (route == LightTab.MORE.route) {
                                    upperNavExpanded = false
                                    moreMenuExpanded = true
                                } else {
                                    navTabByRoute[route]?.let {
                                        currentTab = it
                                        upperNavExpanded = false
                                    }
                                }
                            },
                            onSelectExcessTab = { route ->
                                navTabByRoute[route]?.let {
                                    currentTab = it
                                    upperNavExpanded = false
                                }
                            },
                            onToggleUpperNav = {
                                moreMenuExpanded = false
                                upperNavExpanded = !upperNavExpanded
                            },
                            onOpenNavigationEditor = openNavigationEditorDirectly,
                            explorerDropdownContent = {
                                MoreOverflowDropdown(
                                    expanded = moreMenuExpanded,
                                    onDismiss = { moreMenuExpanded = false }
                                )
                            }
                        )
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useRail) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surface,
                            modifier = Modifier
                                .fillMaxHeight()
                                .then(if (isOnAgentChat) Modifier else Modifier.statusBarsPadding())
                        ) {
                            navTabs.forEach { tab ->
                                val selected = currentTab == tab
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = {
                                        if (tab == LightTab.MORE) {
                                            moreMenuExpanded = true
                                        } else {
                                            currentTab = tab
                                        }
                                    },
                                    icon = {
                                        Box {
                                            Icon(
                                                imageVector = navigationIcon(navigationLayout.icons[tab.route]) ?: if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = stringResource(tab.labelRes)
                                            )
                                            if (tab == LightTab.MORE) {
                                                MoreOverflowDropdown(
                                                    expanded = moreMenuExpanded,
                                                    onDismiss = { moreMenuExpanded = false }
                                                )
                                            }
                                        }
                                    },
                                    label = { Text(stringResource(tab.labelRes)) },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = gradient.accentColor,
                                        selectedTextColor = gradient.accentColor,
                                        indicatorColor = gradient.softContainer,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    ),
                                    modifier = Modifier.testTag("nav_rail_${tab.route}")
                                )
                            }
                            NavigationRailItem(
                                selected = upperNavExpanded || currentTab in excessTabs,
                                onClick = { upperNavExpanded = !upperNavExpanded },
                                icon = {
                                    Box {
                                        Icon(
                                            imageVector = Icons.Rounded.MoreVert,
                                            contentDescription = "Pages excédentes"
                                        )
                                        DropdownMenu(
                                            expanded = upperNavExpanded,
                                            onDismissRequest = { upperNavExpanded = false }
                                        ) {
                                            excessTabs.forEach { tab ->
                                                DropdownMenuItem(
                                                    text = { Text(stringResource(tab.labelRes)) },
                                                    leadingIcon = {
                                                        Icon(
                                                            navigationIcon(navigationLayout.icons[tab.route]) ?: tab.selectedIcon,
                                                            contentDescription = null
                                                        )
                                                    },
                                                    onClick = {
                                                        upperNavExpanded = false
                                                        currentTab = tab
                                                    }
                                                )
                                            }
                                            HorizontalDivider()
                                            DropdownMenuItem(
                                                text = { Text("Organiser la barre (Drag & Drop)") },
                                                leadingIcon = { Icon(Icons.Rounded.Tune, contentDescription = null) },
                                                onClick = { openNavigationEditorDirectly() }
                                            )
                                        }
                                    }
                                },
                                label = { Text("Plus") },
                                modifier = Modifier.testTag("nav_rail_more_dots")
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .then(if (isOnAgentChat) Modifier else Modifier.statusBarsPadding()),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        AnimatedContent(
                            targetState = currentTab,
                            transitionSpec = {
                                (fadeIn(tween(240, easing = FastOutSlowInEasing)) +
                                    scaleIn(initialScale = 0.98f, animationSpec = tween(240, easing = FastOutSlowInEasing)))
                                    .togetherWith(fadeOut(tween(160)))
                            },
                            modifier = Modifier
                                .widthIn(max = 760.dp)
                                .fillMaxSize(),
                            label = "tabTransition"
                        ) { tab ->
                            val openSettingsAction: () -> Unit = {
                                showSettingsOverlay = true
                            }

                            when (tab) {
                                LightTab.HOME -> Column(modifier = Modifier.fillMaxSize()) {
                                    OfflineBanner(isOnline = isOnline)
                                    HomeDashboardScreen(
                                    profile = profile,
                                    photoUrl = photoUrl,
                                    courses = courses,
                                    tasks = tasks,
                                    sessions = sessions,
                                    onToggleTask = viewModel::toggleTaskCompleted,
                                    onStartFocusForTask = startFocusForTask,
                                    onNavigateToPlanner = { currentTab = LightTab.PLANNER },
                                    onNavigateToProgress = {
                                        activeMorePage = MoreSubPage.PROGRESS
                                        currentTab = LightTab.MORE
                                    },
                                    onNavigateToAgent = {
                                        activeMorePage = MoreSubPage.AGENT
                                        currentTab = LightTab.MORE
                                    },
                                    onOpenStopwatch = {
                                        viewModel.setFocusKind(FocusKind.STOPWATCH)
                                        currentTab = LightTab.FOCUS
                                    },
                                    onOpenSettings = openSettingsAction,
                                    onOpenProfile = {
                                        profileOpenedFromAvatar = true
                                        settingsPage = SettingsPage.PROFILE
                                        showSettingsOverlay = true
                                    },
                                    onOpenGradientPicker = { showGradientSheet = true },
                                    onOpenCreateTask = {
                                        pendingTaskQuadrant = null
                                        pendingProjectId = ""
                                        pendingFocusProfileId = ""
                                        showTaskCreation = true
                                    }
                                    )
                                }

                                LightTab.PLANNER -> PlannerScreen(
                                    selectedDateIso = selectedDateIso,
                                    defaultCalendarViewKey = appSettings.defaultCalendarView,
                                    onSelectDate = viewModel::selectDate,
                                    courses = courses,
                                    tasks = tasks,
                                    aiPlanState = aiPlanState,
                                    onGenerateAiPlan = { goal, targetIso, dailyMins ->
                                        viewModel.generateAiStudyPlan(goal, targetIso, dailyMins, courses)
                                    },
                                    onApplyAiPlan = { plan ->
                                        viewModel.applyAiPlan(plan, courses)
                                    },
                                    onResetAiPlan = viewModel::resetAiPlan,
                                    onOpenCreateTask = {
                                        pendingTaskQuadrant = null
                                        pendingProjectId = ""
                                        pendingFocusProfileId = ""
                                        showTaskCreation = true
                                    },
                                    onOpenSettings = openSettingsAction,
                                    onOpenGantt = {
                                        activeMorePage = MoreSubPage.PROJECTS
                                        currentTab = LightTab.MORE
                                    },
                                    onToggleTask = viewModel::toggleTaskCompleted,
                                    onDeleteTask = viewModel::deleteTask,
                                    onStartFocusForTask = startFocusForTask
                                )

                                LightTab.FOCUS -> FocusScreen(
                                    focusState = focusState,
                                    audioState = audioState,
                                    appSettings = appSettings,
                                    courses = courses,
                                    sessions = sessions,
                                    focusProfiles = focusProfiles,
                                    onSelectKind = viewModel::setFocusKind,
                                    onSelectMode = viewModel::setFocusMode,
                                    onSelectCourse = { course ->
                                        viewModel.setFocusTarget(
                                            courseId = course?.id ?: "",
                                            taskTitle = course?.title ?: "Session de concentration",
                                            focusProfileId = focusState.selectedFocusProfileId,
                                            focusProfileTitle = focusState.selectedFocusProfileTitle
                                        )
                                    },
                                    onSelectFocusProfile = viewModel::selectFocusProfileForTimer,
                                    onOpenFocusProfiles = {
                                        initialFocusProfileDetailId = focusState.selectedFocusProfileId
                                        activeMorePage = MoreSubPage.FOCUS_PROFILES
                                        currentTab = LightTab.MORE
                                    },
                                    onTogglePlayPause = { viewModel.toggleFocusTimer(courses) },
                                    onRecordLap = viewModel::recordStopwatchLap,
                                    onReset = viewModel::resetFocusTimer,
                                    onFinishAndLog = { viewModel.finishAndLogFocusNow(courses) },
                                    onSelectAudioTrack = handleSelectAudioTrack,
                                    onToggleAudioPlayPause = viewModel::toggleAudioPlayback,
                                    onAudioVolumeChange = viewModel::setAudioVolume,
                                    onToggleAutoPlayAudio = viewModel::setAutoPlayAudioWithFocus,
                                    onToggleAdaptiveSoundscapes = viewModel::setAdaptiveSoundscapesEnabled,
                                    onSelectFocusIllustration = viewModel::selectFocusIllustration,
                                    onSelectFocusTheme = viewModel::selectFocusTheme,
                                    onUpdateTimerDurations = viewModel::updateTimerDurations,
                                    onUpdateAutoLogStopwatch = viewModel::updateAutoLogStopwatch,
                                    onOpenSettings = openSettingsAction
                                )

                                LightTab.MATRIX -> EisenhowerScreen(
                                    tasks = tasks,
                                    onToggleTask = viewModel::toggleTaskCompleted,
                                    onMoveTaskQuadrant = viewModel::updateTaskQuadrant,
                                    onStartFocusForTask = startFocusForTask,
                                    onOpenCreateTaskForQuadrant = { quadrant ->
                                        pendingTaskQuadrant = quadrant
                                        pendingProjectId = ""
                                        pendingFocusProfileId = ""
                                        showTaskCreation = true
                                    },
                                    onOpenSettings = openSettingsAction
                                )

                                LightTab.LIBRARY -> LibraryScreen(
                                    foldersState = libraryFoldersState,
                                    itemsState = libraryItemsState,
                                    onCreateFolder = viewModel::createLibraryFolder,
                                    onRenameFolder = viewModel::renameLibraryFolder,
                                    onDeleteFolder = viewModel::deleteLibraryFolder,
                                    onCreateItem = { folderId, title, category, source, mimeType, textContent, fileName ->
                                        viewModel.createLibraryItem(folderId, title, category, source, mimeType, textContent, fileName)
                                    },
                                    onDeleteItem = viewModel::deleteLibraryItem,
                                    onMoveItem = viewModel::moveLibraryItem
                                )
                                LightTab.AGENT -> AgentChatScreen(
                                    messages = agentMessages,
                                    threads = agentThreads,
                                    activeThreadId = activeAgentThreadId,
                                    isBusy = agentBusy,
                                    liveProgress = agentProgress,
                                    pendingAction = pendingAgentApproval,
                                    onResolveAgentAction = viewModel::resolveAgentApproval,
                                    onStopAgentTurn = viewModel::stopAgentTurn,
                                    onSendMessage = { prompt, visibleMessage, skillKey ->
                                        viewModel.sendAgentMessage(prompt = prompt, displayPrompt = visibleMessage, skillKey = skillKey, onStartFocusRequested = { currentTab = LightTab.FOCUS })
                                    },
                                    onClearConversation = viewModel::clearAgentConversation,
                                    onSelectThread = viewModel::selectAgentThread,
                                    onNewThread = viewModel::startNewAgentThread,
                                    onDeleteThread = viewModel::deleteAgentThread,
                                    onOpenSettings = openSettingsAction,
                                    settings = appSettings,
                                    apiKeyConfigured = agentApiKeyConfigured,
                                    agentModels = agentModels,
                                    agentModelsLoading = agentModelsLoading,
                                    agentModelsError = agentModelsError,
                                    agentUsage = agentUsage,
                                    onClearAgentUsage = viewModel::clearAgentUsage,
                                    onLoadAgentModels = viewModel::loadAgentModels,
                                    onSaveAgentSettings = viewModel::updateAgentPreferences,
                                    showEmbeddedNavigationChrome = true,
                                    externalConfigTrigger = agentConfigTrigger,
                                    libraryFoldersState = libraryFoldersState,
                                    libraryItemsState = libraryItemsState,
                                    onSaveToLibrary = { folderId, title, category, source, mimeType, textContent, fileName ->
                                        viewModel.createLibraryItem(folderId, title, category, source, mimeType, textContent, fileName)
                                    },
                                    searchResults = searchResults,
                                    searchLoading = searchLoading,
                                    searchError = searchError,
                                    onSearch = viewModel::performSearch,
                                    onClearSearch = viewModel::clearSearch,
                                    imageGenerating = imageGenerating,
                                    imageError = imageError,
                                    onGenerateImage = { prompt, folderId -> viewModel.generateImages(prompt, folderId) },
                                    onClearImageError = viewModel::clearImageError
                                )
                                LightTab.SEARCH -> SearchScreen(tasks = tasks, courses = courses, habits = habits, countdowns = countdowns, onToggleTask = viewModel::toggleTaskCompleted, onStartFocusForTask = startFocusForTask, onToggleHabitToday = viewModel::toggleHabitToday)
                                LightTab.PROGRESS -> ProgressScreen(profile = profile, courses = courses, tasks = tasks, sessions = sessions, onUpdateCourseGrade = viewModel::updateCourseGrade, onOpenSettings = openSettingsAction, habits = habits, focusProfiles = focusProfiles)
                                LightTab.HABITS -> HabitsScreen(habits = habits, onToggleHabitToday = viewModel::toggleHabitToday, onCreateHabit = viewModel::createHabit, onDeleteHabit = viewModel::deleteHabit, externalCreateTrigger = habitCreateTrigger)
                                LightTab.COUNTDOWN -> CountdownScreen(countdowns = countdowns, onCreateCountdown = viewModel::createCountdown, onDeleteCountdown = viewModel::deleteCountdown, externalCreateTrigger = countdownCreateTrigger)
                                LightTab.PROJECTS -> GanttScreen(tasks = tasks, courses = courses, projects = projects, onCreateProject = viewModel::createProject, onUpdateProject = viewModel::updateProject, onDeleteProject = viewModel::deleteProject, onCreateTask = { projectId -> pendingTaskQuadrant = null; pendingProjectId = projectId; pendingFocusProfileId = ""; showTaskCreation = true }, onToggleTask = viewModel::toggleTaskCompleted, onDeleteTask = viewModel::deleteTask, onMoveTask = viewModel::moveTask, onSetPredecessors = viewModel::setTaskPredecessors, externalCreateTrigger = ganttCreateTrigger)
                                LightTab.FOCUS_PROFILES -> FocusProfilesScreen(profiles = focusProfiles, tasks = tasks, sessions = sessions, focusState = focusState, initialSelectedProfileId = initialFocusProfileDetailId, externalCreateTrigger = focusProfileCreateTrigger, onCreateProfile = viewModel::createFocusProfile, onDeleteProfile = viewModel::deleteFocusProfile, onAssignTaskToProfile = viewModel::assignTaskToFocusProfile, onToggleTaskCompleted = viewModel::toggleTaskCompleted, onStartFocusForTaskInProfile = { fp, task -> viewModel.startFocusForProfileTask(fp, task, courses) }, onToggleTimerPlayPause = { viewModel.toggleFocusTimer(courses) }, onOpenTimerScreen = { currentTab = LightTab.FOCUS }, onOpenCreateTaskForProfile = { fp -> pendingTaskQuadrant = null; pendingProjectId = ""; pendingFocusProfileId = fp.id; showTaskCreation = true })
                                LightTab.FOCUS_ANALYTICS -> FocusAnalyticsScreen(sessions = sessions, courses = courses, onStartFocusSession = { currentTab = LightTab.FOCUS }, onOpenSettings = openSettingsAction, focusProfiles = focusProfiles)

                                LightTab.MORE -> {
                                    AnimatedContent(
                                        targetState = activeMorePage,
                                        transitionSpec = {
                                            (fadeIn(tween(220, easing = FastOutSlowInEasing)) +
                                                scaleIn(initialScale = 0.985f, animationSpec = tween(220, easing = FastOutSlowInEasing)))
                                                .togetherWith(fadeOut(tween(140)))
                                        },
                                        modifier = Modifier.fillMaxSize(),
                                        label = "moreSubPageTransition"
                                    ) { subPage ->
                                        if (subPage == null) {
                                            MoreHubScreen(
                                                habitsCount = habits.size,
                                                countdownsCount = countdowns.size,
                                                pendingTasksCount = tasks.count { !it.completed },
                                                focusProfilesCount = focusProfiles.size,
                                                navigationLayout = navigationLayout,
                                                onOpenNavigationEditor = openNavigationEditorDirectly,
                                                onOpenPrimaryRoute = { route ->
                                                    navTabByRoute[route]?.let { currentTab = it }
                                                },
                                                onOpenPage = { page ->
                                                    if (page != MoreSubPage.FOCUS_PROFILES) initialFocusProfileDetailId = ""
                                                    activeMorePage = page
                                                },
                                                onOpenGradientPicker = { showGradientSheet = true }
                                            )
                                        } else if (subPage == MoreSubPage.CHAT) {
                                            StreamChatScreen(
                                                onBack = {
                                                    initialFocusProfileDetailId = ""
                                                    activeMorePage = null
                                                }
                                            )
                                        } else if (subPage == MoreSubPage.AGENT) {
                                            AgentChatScreen(
                                                messages = agentMessages,
                                                threads = agentThreads,
                                                activeThreadId = activeAgentThreadId,
                                                isBusy = agentBusy,
                                                liveProgress = agentProgress,
                                                pendingAction = pendingAgentApproval,
                                                onResolveAgentAction = viewModel::resolveAgentApproval,
                                                onStopAgentTurn = viewModel::stopAgentTurn,
                                                onSendMessage = { prompt, visibleMessage, skillKey ->
                                                    viewModel.sendAgentMessage(
                                                        prompt = prompt,
                                                        displayPrompt = visibleMessage,
                                                        skillKey = skillKey,
                                                        onStartFocusRequested = { currentTab = LightTab.FOCUS }
                                                    )
                                                },
                                                onClearConversation = viewModel::clearAgentConversation,
                                                onSelectThread = viewModel::selectAgentThread,
                                                onNewThread = viewModel::startNewAgentThread,
                                                onDeleteThread = viewModel::deleteAgentThread,
                                                onOpenSettings = openSettingsAction,
                                                settings = appSettings,
                                                apiKeyConfigured = agentApiKeyConfigured,
                                                agentModels = agentModels,
                                                agentModelsLoading = agentModelsLoading,
                                                agentModelsError = agentModelsError,
                                                agentUsage = agentUsage,
                                                onClearAgentUsage = viewModel::clearAgentUsage,
                                                onLoadAgentModels = viewModel::loadAgentModels,
                                                onSaveAgentSettings = viewModel::updateAgentPreferences,
                                                showEmbeddedNavigationChrome = false,
                                                externalConfigTrigger = agentConfigTrigger,
                                                libraryFoldersState = libraryFoldersState,
                                                libraryItemsState = libraryItemsState,
                                                onSaveToLibrary = { folderId, title, category, source, mimeType, textContent, fileName ->
                                                    viewModel.createLibraryItem(folderId, title, category, source, mimeType, textContent, fileName)
                                                },
                                                searchResults = searchResults,
                                                searchLoading = searchLoading,
                                                searchError = searchError,
                                                onSearch = viewModel::performSearch,
                                                onClearSearch = viewModel::clearSearch,
                                                imageGenerating = imageGenerating,
                                                imageError = imageError,
                                                onGenerateImage = { prompt, folderId -> viewModel.generateImages(prompt, folderId) },
                                                onClearImageError = viewModel::clearImageError
                                            )
                                        } else {
                                            Column(modifier = Modifier.fillMaxSize()) {
                                                // Clean iOS sub-page back bar to return to indexed directory
                                                run {
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .padding(horizontal = 16.dp, vertical = 8.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                                    ) {
                                                        Surface(
                                                            onClick = {
                                                                initialFocusProfileDetailId = ""
                                                                activeMorePage = null
                                                            },
                                                            shape = CircleShape,
                                                            color = MaterialTheme.colorScheme.surface,
                                                            border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant),
                                                            shadowElevation = 2.dp,
                                                            modifier = Modifier
                                                                .size(48.dp)
                                                                .testTag("more_subpage_back_button")
                                                        ) {
                                                            Box(contentAlignment = Alignment.Center) {
                                                                Icon(
                                                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                                                    contentDescription = "Retour aux pages indexées",
                                                                    tint = MaterialTheme.colorScheme.onSurface,
                                                                    modifier = Modifier.size(20.dp)
                                                                )
                                                            }
                                                        }
                                                        Column {
                                                            Text(
                                                                text = "Explorer",
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = gradient.accentColor
                                                            )
                                                            Text(
                                                                text = subPage.title,
                                                                style = MaterialTheme.typography.titleMedium,
                                                                color = MaterialTheme.colorScheme.onSurface
                                                            )
                                                        }
                                                    }
                                                }

                                                Box(modifier = Modifier.weight(1f)) {
                                                    when (subPage) {
                                                        MoreSubPage.LIBRARY -> LibraryScreen(
                                                            foldersState = libraryFoldersState,
                                                            itemsState = libraryItemsState,
                                                            onCreateFolder = viewModel::createLibraryFolder,
                                                            onRenameFolder = viewModel::renameLibraryFolder,
                                                            onDeleteFolder = viewModel::deleteLibraryFolder,
                                                            onCreateItem = { folderId, title, category, source, mimeType, textContent, fileName ->
                                                                viewModel.createLibraryItem(folderId, title, category, source, mimeType, textContent, fileName)
                                                            },
                                                            onDeleteItem = viewModel::deleteLibraryItem,
                                                            onMoveItem = viewModel::moveLibraryItem
                                                        )

                                                        MoreSubPage.AGENT -> Unit

                                                        MoreSubPage.CHAT -> Unit

                                                        MoreSubPage.FOCUS_PROFILES -> FocusProfilesScreen(
                                                            profiles = focusProfiles,
                                                            tasks = tasks,
                                                            sessions = sessions,
                                                            focusState = focusState,
                                                            initialSelectedProfileId = initialFocusProfileDetailId,
                                                            externalCreateTrigger = focusProfileCreateTrigger,
                                                            onCreateProfile = viewModel::createFocusProfile,
                                                            onDeleteProfile = viewModel::deleteFocusProfile,
                                                            onAssignTaskToProfile = viewModel::assignTaskToFocusProfile,
                                                            onToggleTaskCompleted = viewModel::toggleTaskCompleted,
                                                            onStartFocusForTaskInProfile = { fp, task ->
                                                                viewModel.startFocusForProfileTask(fp, task, courses)
                                                            },
                                                            onToggleTimerPlayPause = { viewModel.toggleFocusTimer(courses) },
                                                            onOpenTimerScreen = { currentTab = LightTab.FOCUS },
                                                            onOpenCreateTaskForProfile = { fp ->
                                                                pendingTaskQuadrant = null
                                                                pendingProjectId = ""
                                                                pendingFocusProfileId = fp.id
                                                                showTaskCreation = true
                                                            }
                                                        )

                                                        MoreSubPage.FOCUS_ANALYTICS -> FocusAnalyticsScreen(
                                                            sessions = sessions,
                                                            courses = courses,
                                                            onStartFocusSession = { currentTab = LightTab.FOCUS },
                                                            onOpenSettings = openSettingsAction,
                                                            focusProfiles = focusProfiles
                                                        )

                                                        MoreSubPage.PROGRESS -> ProgressScreen(
                                                            profile = profile,
                                                            courses = courses,
                                                            tasks = tasks,
                                                            sessions = sessions,
                                                            onUpdateCourseGrade = viewModel::updateCourseGrade,
                                                            onOpenSettings = openSettingsAction,
                                                            habits = habits,
                                                            focusProfiles = focusProfiles
                                                        )

                                                        MoreSubPage.HABITS -> HabitsScreen(
                                                            habits = habits,
                                                            onToggleHabitToday = viewModel::toggleHabitToday,
                                                            onCreateHabit = viewModel::createHabit,
                                                            onDeleteHabit = viewModel::deleteHabit,
                                                            externalCreateTrigger = habitCreateTrigger
                                                        )

                                                        MoreSubPage.COUNTDOWN -> CountdownScreen(
                                                            countdowns = countdowns,
                                                            onCreateCountdown = viewModel::createCountdown,
                                                            onDeleteCountdown = viewModel::deleteCountdown,
                                                            externalCreateTrigger = countdownCreateTrigger
                                                        )

                                                        MoreSubPage.SEARCH -> SearchScreen(
                                                            tasks = tasks,
                                                            courses = courses,
                                                            habits = habits,
                                                            countdowns = countdowns,
                                                            onToggleTask = viewModel::toggleTaskCompleted,
                                                            onStartFocusForTask = startFocusForTask,
                                                            onToggleHabitToday = viewModel::toggleHabitToday
                                                        )

                                                        MoreSubPage.PROJECTS -> GanttScreen(
                                                            tasks = tasks,
                                                            courses = courses,
                                                            projects = projects,
                                                            onCreateProject = viewModel::createProject,
                                                            onUpdateProject = viewModel::updateProject,
                                                            onDeleteProject = viewModel::deleteProject,
                                                            onCreateTask = { projectId ->
                                                                pendingTaskQuadrant = null
                                                                pendingProjectId = projectId
                                                                pendingFocusProfileId = ""
                                                                showTaskCreation = true
                                                            },
                                                            onToggleTask = viewModel::toggleTaskCompleted,
                                                            onDeleteTask = viewModel::deleteTask,
                                                            onMoveTask = viewModel::moveTask,
                                                            onSetPredecessors = viewModel::setTaskPredecessors,
                                                            externalCreateTrigger = ganttCreateTrigger
                                                        )


                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            }
        }

        if (showGradientSheet) {
            GradientPickerSheet(
                selectedGradientId = selectedGradientId,
                onSelectGradient = { id ->
                    viewModel.selectGradient(id)
                },
                onDismiss = { showGradientSheet = false }
            )
        }

        // Slide-in Settings overlay on handheld screens
        AnimatedVisibility(
            visible = showSettingsOverlay,
            enter = slideInVertically(
                animationSpec = tween(260, easing = FastOutSlowInEasing)
            ) { fullHeight -> fullHeight } + fadeIn(tween(200)),
            exit = slideOutVertically(
                animationSpec = tween(220, easing = FastOutSlowInEasing)
            ) { fullHeight -> fullHeight } + fadeOut(tween(160))
        ) {
            GradientScreenSurface {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .imePadding(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    val pageModifier = Modifier.widthIn(max = 760.dp).fillMaxSize()
                    when (settingsPage) {
                        SettingsPage.NAVIGATION -> NavigationSettingsScreen(
                            layout = navigationLayout,
                            labels = featureTabs.associate { it.route to stringResource(it.labelRes) },
                            defaultIcons = featureTabs.associate { it.route to it.selectedIcon },
                            onSave = { viewModel.saveNavigationLayout(it); backFromSettingsPage() },
                            onBack = backFromSettingsPage,
                            modifier = pageModifier,
                        )
                        SettingsPage.CAPABILITIES -> Column(pageModifier.padding(LightSpacing.two)) {
                            SettingsPageHeader("Capacités de l’agent", backFromSettingsPage)
                            AgentCapabilitiesScreen(appSettings.agentCapabilities, viewModel::updateAgentCapabilities, Modifier.weight(1f))
                        }
                        SettingsPage.PROFILE -> WorkspaceProfilePage(profile, photoUrl, viewModel::updateProfile, backFromSettingsPage, pageModifier)
                        SettingsPage.NOTIF_FREQUENCY -> NotificationFrequencyPage(
                            currentFrequency = NotificationFrequency.fromKey(profile?.notificationFrequency ?: appSettings.notificationFrequency),
                            notifEnabled = profile?.notificationsEnabled ?: appSettings.notificationsEnabled,
                            onUpdateNotifications = { enabled: Boolean, freq: NotificationFrequency -> viewModel.updateNotificationSettings(context, enabled, freq) },
                            onBack = backFromSettingsPage,
                            modifier = pageModifier
                        )
                        SettingsPage.CALENDAR_VIEW -> CalendarViewPage(
                            currentViewKey = appSettings.defaultCalendarView,
                            onUpdateDefaultCalendarView = viewModel::updateDefaultCalendarView,
                            onBack = backFromSettingsPage,
                            modifier = pageModifier
                        )
                        SettingsPage.APPEARANCE -> AppearancePage(
                            currentModeKey = appSettings.appearanceMode,
                            onSelectAppearanceMode = viewModel::selectAppearanceMode,
                            onBack = backFromSettingsPage,
                            modifier = pageModifier
                        )
                        SettingsPage.TIMER_DURATIONS -> TimerDurationsPage(
                            appSettings = appSettings,
                            onUpdateTimerDurations = viewModel::updateTimerDurations,
                            onBack = backFromSettingsPage,
                            modifier = pageModifier
                        )
                        SettingsPage.COURSES -> CoursesPage(
                            courses = courses,
                            onDeleteCourse = viewModel::deleteCourse,
                            onAddCourse = { settingsPage = SettingsPage.ADD_COURSE },
                            onBack = backFromSettingsPage,
                            modifier = pageModifier
                        )
                        SettingsPage.ADD_COURSE -> AddCoursePage(
                            courses = courses,
                            onCreateCourse = viewModel::createCourse,
                            onBack = { settingsPage = SettingsPage.COURSES },
                            modifier = pageModifier
                        )
                        SettingsPage.FOCUS_UNIVERSE -> FocusUniversePage(
                            appSettings = appSettings,
                            audioState = audioState,
                            onSelectIllustration = viewModel::selectFocusIllustration,
                            onSelectTheme = viewModel::selectFocusTheme,
                            onSelectAudioTrack = handleSelectAudioTrack,
                            onToggleAudioPlayPause = viewModel::toggleAudioPlayback,
                            onAudioVolumeChange = viewModel::setAudioVolume,
                            onToggleAutoPlayAudio = viewModel::setAutoPlayAudioWithFocus,
                            onBack = backFromSettingsPage,
                            modifier = pageModifier
                        )
                        SettingsPage.THEMES -> ThemesPage(
                            selectedThemeId = appSettings.selectedThemeId,
                            onSelectTheme = viewModel::selectTheme,
                            onBack = backFromSettingsPage,
                            modifier = pageModifier
                        )
                        SettingsPage.GRADIENTS -> GradientsPage(
                            selectedGradientId = selectedGradientId,
                            selectedThemeId = appSettings.selectedThemeId,
                            onSelectGradient = viewModel::selectGradient,
                            onSelectTheme = viewModel::selectTheme,
                            onBack = backFromSettingsPage,
                            modifier = pageModifier
                        )
                        SettingsPage.NOTIFICATIONS -> NotificationFrequencyPage(
                            currentFrequency = NotificationFrequency.fromKey(profile?.notificationFrequency ?: appSettings.notificationFrequency),
                            notifEnabled = profile?.notificationsEnabled ?: appSettings.notificationsEnabled,
                            onUpdateNotifications = { enabled: Boolean, freq: NotificationFrequency -> viewModel.updateNotificationSettings(context, enabled, freq) },
                            onBack = backFromSettingsPage,
                            modifier = pageModifier
                        )
                        SettingsPage.SEARCH_IMAGE -> Column(pageModifier.padding(LightSpacing.two)) {
                            SettingsPageHeader("Recherche & Images", backFromSettingsPage)
                            Text("Configurez vos fournisseurs de recherche et d'images. Cette section est accessible depuis les paramètres complets.", style = MaterialTheme.typography.bodyMedium)
                        }
                        null -> SettingsScreen(
                            profile = profile,
                            photoUrl = photoUrl,
                            selectedGradientId = selectedGradientId,
                            appSettings = appSettings,
                            courses = courses,
                            onSelectGradient = viewModel::selectGradient,
                            onUpdateProfile = viewModel::updateProfile,
                            onUpdateNotifications = { enabled: Boolean, freq: NotificationFrequency ->
                                viewModel.updateNotificationSettings(context, enabled, freq)
                            },
                            onReopenOnboarding = {
                                showSettingsOverlay = false
                                showOnboardingOverlay = true
                            },
                            onUpdateTimerDurations = viewModel::updateTimerDurations,
                            onUpdateDefaultCalendarView = viewModel::updateDefaultCalendarView,
                            onUpdateHapticsEnabled = viewModel::updateHapticsEnabled,
                            onUpdateAutoLogStopwatch = viewModel::updateAutoLogStopwatch,
                            onUpdateAutoPlayAudioWithFocus = viewModel::setAutoPlayAudioWithFocus,
                            onUpdateAdaptiveSoundscapes = viewModel::setAdaptiveSoundscapesEnabled,
                            audioState = audioState,
                            onSelectAudioTrack = handleSelectAudioTrack,
                            onToggleAudioPlayPause = viewModel::toggleAudioPlayback,
                            onAudioVolumeChange = viewModel::setAudioVolume,
                            onSelectFocusIllustration = viewModel::selectFocusIllustration,
                            onSelectFocusTheme = viewModel::selectFocusTheme,
                            onSelectTheme = viewModel::selectTheme,
                            onSelectAppearanceMode = viewModel::selectAppearanceMode,
                            onSetGlassEnabled = viewModel::setGlassEnabled,
                            onCreateCourse = viewModel::createCourse,
                            onDeleteCourse = viewModel::deleteCourse,
                            onSignOut = {
                                showSettingsOverlay = false
                                scope.launch {
                                    signOut(credentialManager = credentialManager, scope = scope)
                                }
                            },
                            onOpenNavigationLayout = { settingsPage = SettingsPage.NAVIGATION },
                            onOpenCapabilities = { settingsPage = SettingsPage.CAPABILITIES },
                            onOpenProfile = { settingsPage = SettingsPage.PROFILE },
                            onOpenNotificationFrequency = { settingsPage = SettingsPage.NOTIF_FREQUENCY },
                            onOpenCalendarView = { settingsPage = SettingsPage.CALENDAR_VIEW },
                            onOpenAppearance = { settingsPage = SettingsPage.APPEARANCE },
                            onOpenTimerDurations = { settingsPage = SettingsPage.TIMER_DURATIONS },
                            onOpenCourses = { settingsPage = SettingsPage.COURSES },
                            onOpenAddCourse = { settingsPage = SettingsPage.ADD_COURSE },
                            onOpenFocusUniverse = { settingsPage = SettingsPage.FOCUS_UNIVERSE },
                            onOpenThemes = { settingsPage = SettingsPage.THEMES },
                            onOpenGradients = { settingsPage = SettingsPage.GRADIENTS },
                            onClose = { showSettingsOverlay = false },
                            onUpdateSearchSettings = viewModel::updateSearchSettings,
                            onUpdateImageSettings = viewModel::updateImageSettings,
                            modifier = Modifier
                                .widthIn(max = 760.dp)
                                .fillMaxSize()
                        )
                        else -> Box(Modifier.fillMaxSize()) {}
                    }
                }
            }
        }

        if (showTaskCreation) {
            TaskCreationScreen(
                courses = courses,
                projects = projects,
                focusProfiles = focusProfiles,
                initialDateIso = selectedDateIso,
                initialQuadrant = pendingTaskQuadrant,
                initialProjectId = pendingProjectId,
                initialFocusProfileId = pendingFocusProfileId,
                onCancel = {
                    pendingTaskQuadrant = null
                    pendingProjectId = ""
                    pendingFocusProfileId = ""
                    showTaskCreation = false
                },
                onCreateTask = { course, title, notes, startDateIso, dueDateIso, scheduledTime, priority, category, estimatedMinutes, quadrant, projectId, focusProfileId, focusProfileTitle, subtasks ->
                    viewModel.createTask(
                        course = course,
                        title = title,
                        notes = notes,
                        startDateIso = startDateIso,
                        dueDateIso = dueDateIso,
                        scheduledTime = scheduledTime,
                        priority = priority,
                        category = category,
                        estimatedMinutes = estimatedMinutes,
                        quadrant = quadrant,
                        projectId = projectId,
                        focusProfileId = focusProfileId,
                        focusProfileTitle = focusProfileTitle,
                        subtasks = subtasks
                    )
                    viewModel.selectDate(dueDateIso)
                    pendingTaskQuadrant = null
                    pendingProjectId = ""
                    pendingFocusProfileId = ""
                    showTaskCreation = false
                }
            )
        }
        }
    }
}

@Composable
private fun NotificationFrequencyPage(
    currentFrequency: com.example.data.model.NotificationFrequency,
    notifEnabled: Boolean,
    onUpdateNotifications: (Boolean, com.example.data.model.NotificationFrequency) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        com.example.ui.screens.SettingsPageHeader("Fréquence des rappels", onBack)
        Text("Actuel: ${currentFrequency.label}")
        com.example.data.model.NotificationFrequency.entries.forEach { freq ->
            androidx.compose.material3.TextButton(onClick = { onUpdateNotifications(freq != com.example.data.model.NotificationFrequency.OFF, freq); onBack() }) { Text(freq.label) }
        }
    }
}

@Composable
private fun CalendarViewPage(
    currentViewKey: String,
    onUpdateDefaultCalendarView: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        com.example.ui.screens.SettingsPageHeader("Vue Calendrier", onBack)
        Text("Actuel: $currentViewKey")
        androidx.compose.material3.TextButton(onClick = { onUpdateDefaultCalendarView("week"); onBack() }) { Text("Semaine") }
        androidx.compose.material3.TextButton(onClick = { onUpdateDefaultCalendarView("month"); onBack() }) { Text("Mois") }
    }
}

@Composable
private fun AppearancePage(
    currentModeKey: String,
    onSelectAppearanceMode: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        com.example.ui.screens.SettingsPageHeader("Apparence", onBack)
        Text("Actuel: $currentModeKey")
        androidx.compose.material3.TextButton(onClick = { onSelectAppearanceMode("light"); onBack() }) { Text("Clair") }
        androidx.compose.material3.TextButton(onClick = { onSelectAppearanceMode("oled"); onBack() }) { Text("OLED") }
    }
}

@Composable
private fun TimerDurationsPage(
    appSettings: com.example.data.preferences.StudyAppSettings,
    onUpdateTimerDurations: (Int, Int, Int) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        com.example.ui.screens.SettingsPageHeader("Durées du minuteur", onBack)
        Text("Pomodoro: ${appSettings.pomodoroMinutes} min, Deep: ${appSettings.deepCodeMinutes}, Pause: ${appSettings.shortBreakMinutes}")
        androidx.compose.material3.Button(onClick = onBack) { Text("Fermer") }
    }
}

@Composable
private fun CoursesPage(
    courses: List<com.example.data.model.Course>,
    onDeleteCourse: (String) -> Unit,
    onAddCourse: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        com.example.ui.screens.SettingsPageHeader("Matières", onBack)
        Text("${courses.size} matière(s)")
        androidx.compose.material3.Button(onClick = onAddCourse) { Text("Ajouter") }
        courses.forEach { c ->
            androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth().padding(8.dp)) {
                Text("${c.code} · ${c.title}", modifier = Modifier.weight(1f))
                androidx.compose.material3.TextButton(onClick = { onDeleteCourse(c.id) }) { Text("Supprimer") }
            }
        }
    }
}

@Composable
private fun AddCoursePage(
    courses: List<com.example.data.model.Course>,
    onCreateCourse: (String, String, String, Long, Int, Double, String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        com.example.ui.screens.SettingsPageHeader("Nouvelle matière", onBack)
        var code by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf("GL-307") }
        var title by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf("") }
        androidx.compose.material3.OutlinedTextField(value = code, onValueChange = { code = it }, label = { Text("Code") }, modifier = Modifier.fillMaxWidth())
        androidx.compose.material3.OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Intitulé") }, modifier = Modifier.fillMaxWidth())
        androidx.compose.material3.Button(onClick = { if (title.isNotBlank() && code.isNotBlank()) { onCreateCourse(code, title, "", 0, 20, 15.0, "book"); onBack() } }, enabled = title.isNotBlank() && code.isNotBlank()) { Text("Ajouter") }
    }
}

@Composable
private fun FocusUniversePage(
    appSettings: com.example.data.preferences.StudyAppSettings,
    audioState: com.example.ui.FocusAudioUiState,
    onSelectIllustration: (String) -> Unit,
    onSelectTheme: (String) -> Unit,
    onSelectAudioTrack: (com.example.audio.FocusAudioTrack) -> Unit,
    onToggleAudioPlayPause: () -> Unit,
    onAudioVolumeChange: (Float) -> Unit,
    onToggleAutoPlayAudio: (Boolean) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        com.example.ui.screens.SettingsPageHeader("Univers & audio Focus", onBack)
        Text("Illustration: ${appSettings.focusIllustrationId}")
        Text("Thème: ${appSettings.focusThemeId}")
    }
}

@Composable
private fun ThemesPage(
    selectedThemeId: String,
    onSelectTheme: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        com.example.ui.screens.SettingsPageHeader("Palettes classiques", onBack)
        Text("Actuel: $selectedThemeId")
        androidx.compose.material3.TextButton(onClick = { onSelectTheme("paper"); onBack() }) { Text("Papier") }
        androidx.compose.material3.TextButton(onClick = { onSelectTheme("ocean"); onBack() }) { Text("Océan") }
    }
}

@Composable
private fun GradientsPage(
    selectedGradientId: String,
    selectedThemeId: String,
    onSelectGradient: (String) -> Unit,
    onSelectTheme: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        com.example.ui.screens.SettingsPageHeader("Studio dégradés", onBack)
        Text("Actuel: $selectedGradientId")
        androidx.compose.material3.TextButton(onClick = { onSelectTheme("gradient"); onSelectGradient("aurore_lavande"); onBack() }) { Text("Aurore Lavande") }
    }
}
