package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.calendar.DeviceCalendarSyncManager
import com.example.data.ai.GlowAiService
import com.example.data.auth.attemptAutoSignIn
import com.example.data.auth.authStateFlow
import com.example.data.auth.signOut
import com.example.data.firebase.configureAppCheck
import com.example.data.model.UiState
import com.example.data.repository.GlowFitRepository
import com.example.notifications.AlarmAndNotificationHelper
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CalendarAndAlarmsScreen
import com.example.ui.screens.CoachChatScreen
import com.example.ui.screens.DietScreen
import com.example.ui.screens.HomeDashboardScreen
import com.example.ui.screens.ProfileEditorDialog
import com.example.ui.screens.RoutinesScreen
import com.example.ui.screens.VoiceCallOverlay
import com.example.ui.screens.WorkoutPlayerOverlay
import com.example.ui.theme.GlowFitTheme
import com.example.ui.viewmodel.GlowFitViewModel
import com.example.ui.viewmodel.GlowUiEffect
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private const val ROUTE_HOME = "home"
private const val ROUTE_ROUTINES = "routines"
private const val ROUTE_DIET = "diet"
private const val ROUTE_COACH = "coach"
private const val ROUTE_CALENDAR = "calendar"

private data class GlowNavItem(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

class MainActivity : ComponentActivity() {
    private var launchRoutineId by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Mandatory App Check configuration before UI, ViewModels, or Firebase ops
        configureAppCheck(this, intent)
        AlarmAndNotificationHelper.ensureChannels(this)
        launchRoutineId = intent?.getStringExtra(AlarmAndNotificationHelper.EXTRA_OPEN_ROUTINE_ID)

        enableEdgeToEdge()
        setContent {
            GlowFitTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    AppNavigation(
                        launchRoutineId = launchRoutineId,
                        onLaunchRoutineConsumed = { launchRoutineId = null }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        launchRoutineId = intent.getStringExtra(AlarmAndNotificationHelper.EXTRA_OPEN_ROUTINE_ID)
    }
}

@Composable
fun AppNavigation(
    launchRoutineId: String?,
    onLaunchRoutineConsumed: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val auth = Firebase.auth
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    var autoSignInAttempted by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (auth.currentUser == null && !autoSignInAttempted) {
            autoSignInAttempted = true
            attemptAutoSignIn(
                context = context,
                credentialManager = CredentialManager.create(context),
                onAuthSuccess = {},
                onUnauthenticated = {},
                scope = scope
            )
        }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = {})
    } else {
        val uid = user.uid
        val defaultName = user.displayName.orEmpty().ifBlank { "Atleta Glow" }
        key(uid) {
            AuthenticatedGlowFitApp(
                currentUserId = uid,
                defaultDisplayName = defaultName,
                launchRoutineId = launchRoutineId,
                onLaunchRoutineConsumed = onLaunchRoutineConsumed
            )
        }
    }
}

@Composable
private fun AuthenticatedGlowFitApp(
    currentUserId: String,
    defaultDisplayName: String,
    launchRoutineId: String?,
    onLaunchRoutineConsumed: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }

    val viewModel: GlowFitViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                GlowFitViewModel(
                    repository = GlowFitRepository(db),
                    aiService = GlowAiService(),
                    currentUserId = currentUserId
                )
            }
        }
    )

    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val routinesState by viewModel.routinesState.collectAsStateWithLifecycle()
    val mealPlansState by viewModel.mealPlansState.collectAsStateWithLifecycle()
    val goalsState by viewModel.goalsState.collectAsStateWithLifecycle()
    val alarmsState by viewModel.alarmsState.collectAsStateWithLifecycle()
    val calendarEventsState by viewModel.calendarEventsState.collectAsStateWithLifecycle()
    val chatMessagesState by viewModel.chatMessagesState.collectAsStateWithLifecycle()

    val isGeneratingRoutine by viewModel.isGeneratingRoutine.collectAsStateWithLifecycle()
    val routineGenError by viewModel.routineGenError.collectAsStateWithLifecycle()
    val isGeneratingMeal by viewModel.isGeneratingMeal.collectAsStateWithLifecycle()
    val mealGenError by viewModel.mealGenError.collectAsStateWithLifecycle()
    val coachStreamingText by viewModel.coachStreamingText.collectAsStateWithLifecycle()
    val isCoachBusy by viewModel.isCoachBusy.collectAsStateWithLifecycle()
    val coachError by viewModel.coachError.collectAsStateWithLifecycle()
    val deviceCalendarEvents by viewModel.deviceCalendarEvents.collectAsStateWithLifecycle()
    val activeWorkout by viewModel.activeWorkout.collectAsStateWithLifecycle()

    var showProfileDialog by rememberSaveable { mutableStateOf(false) }
    var dismissedOnboardingOnce by rememberSaveable { mutableStateOf(false) }
    var showVoiceCall by rememberSaveable { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: ROUTE_HOME

    val navItems = remember {
        listOf(
            GlowNavItem(ROUTE_HOME, R.string.nav_home, Icons.Filled.Home, Icons.Outlined.Home, "nav_home"),
            GlowNavItem(ROUTE_ROUTINES, R.string.nav_routines, Icons.Filled.FitnessCenter, Icons.Outlined.FitnessCenter, "nav_routines"),
            GlowNavItem(ROUTE_DIET, R.string.nav_diet, Icons.Filled.Restaurant, Icons.Outlined.Restaurant, "nav_diet"),
            GlowNavItem(ROUTE_COACH, R.string.nav_coach, Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome, "nav_coach"),
            GlowNavItem(ROUTE_CALENDAR, R.string.nav_calendar, Icons.Filled.CalendarMonth, Icons.Outlined.CalendarMonth, "nav_calendar")
        )
    }

    LaunchedEffect(Unit) {
        if (DeviceCalendarSyncManager.hasCalendarPermissions(context)) {
            viewModel.updateDeviceCalendarEvents(DeviceCalendarSyncManager.readUpcomingDeviceEvents(context))
        }
        viewModel.effects.collect { effect ->
            when (effect) {
                is GlowUiEffect.ShowMessage -> snackbarHostState.showSnackbar(effect.message)
                is GlowUiEffect.ScheduleAlarm -> AlarmAndNotificationHelper.scheduleRoutineAlarm(context, effect.alarm)
                is GlowUiEffect.CancelAlarm -> AlarmAndNotificationHelper.cancelRoutineAlarm(context, effect.alarmId)
                is GlowUiEffect.SyncCalendarEvent -> {
                    val deviceEventId = DeviceCalendarSyncManager.upsertEventToDeviceCalendar(
                        context = context,
                        title = effect.title,
                        description = effect.description,
                        dateIso = effect.dateIso,
                        startTime = effect.startTime,
                        durationMinutes = effect.durationMinutes
                    )
                    if (deviceEventId > 0L) {
                        viewModel.saveDeviceCalendarEventId(effect.firestoreEventId, deviceEventId)
                        viewModel.updateDeviceCalendarEvents(DeviceCalendarSyncManager.readUpcomingDeviceEvents(context))
                    }
                }
                is GlowUiEffect.NotifyProgress -> {
                    AlarmAndNotificationHelper.showProgressNotification(context, effect.title, effect.body)
                    snackbarHostState.showSnackbar(effect.title)
                }
            }
        }
    }

    val routines = (routinesState as? UiState.Success)?.data.orEmpty()
    LaunchedEffect(launchRoutineId, routines) {
        if (!launchRoutineId.isNullOrBlank() && routines.isNotEmpty()) {
            val match = routines.firstOrNull { it.id == launchRoutineId }
            if (match != null) {
                viewModel.startWorkout(match)
                onLaunchRoutineConsumed()
            }
        }
    }

    val profile = (profileState as? UiState.Success)?.data
    val needsInitialOnboarding = profileState is UiState.Success && profile == null && !dismissedOnboardingOnce

    fun navigateToTab(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar {
                        navItems.forEach { item ->
                            val selected = currentRoute == item.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateToTab(item.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = stringResource(item.labelRes)
                                    )
                                },
                                label = { Text(stringResource(item.labelRes)) },
                                modifier = Modifier.testTag(item.testTag)
                            )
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
                if (useRail) {
                    NavigationRail(modifier = Modifier.fillMaxHeight()) {
                        navItems.forEach { item ->
                            val selected = currentRoute == item.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTab(item.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = stringResource(item.labelRes)
                                    )
                                },
                                label = { Text(stringResource(item.labelRes)) },
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    if (profileState is UiState.Loading) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    } else {
                        val mealPlans = (mealPlansState as? UiState.Success)?.data.orEmpty()
                        val goals = (goalsState as? UiState.Success)?.data.orEmpty()
                        val alarms = (alarmsState as? UiState.Success)?.data.orEmpty()
                        val calendarEvents = (calendarEventsState as? UiState.Success)?.data.orEmpty()
                        val chatMessages = (chatMessagesState as? UiState.Success)?.data.orEmpty()

                        NavHost(
                            navController = navController,
                            startDestination = ROUTE_HOME
                        ) {
                            composable(ROUTE_HOME) {
                                HomeDashboardScreen(
                                    profile = profile,
                                    routines = routines,
                                    goals = goals,
                                    upcomingEvents = calendarEvents,
                                    onEditProfile = { showProfileDialog = true },
                                    onSignOut = {
                                        signOut(credentialManager, scope)
                                    },
                                    onAddWater = {
                                        viewModel.incrementWaterGlass(profile?.waterGlassesToday ?: 0L)
                                    },
                                    onStartWorkout = { viewModel.startWorkout(it) },
                                    onOpenCoachCall = { showVoiceCall = true },
                                    onOpenRoutinesTab = { navigateToTab(ROUTE_ROUTINES) },
                                    onOpenCalendarTab = { navigateToTab(ROUTE_CALENDAR) },
                                    onIncrementGoal = { viewModel.incrementGoal(it) },
                                    onSendProgressNotification = { viewModel.sendProgressNotificationNow() }
                                )
                            }

                            composable(ROUTE_ROUTINES) {
                                RoutinesScreen(
                                    profile = profile,
                                    routines = routines,
                                    isGenerating = isGeneratingRoutine,
                                    errorMessage = routineGenError,
                                    onGenerateRoutine = { focus, duration, time, days, syncAll ->
                                        viewModel.generateAndSaveRoutine(focus, duration, time, days, syncAll)
                                    },
                                    onStartWorkout = { viewModel.startWorkout(it) },
                                    onToggleSync = { routine, enabled ->
                                        viewModel.toggleRoutineAlarmAndCalendar(routine, enabled)
                                    },
                                    onDeleteRoutine = { viewModel.deleteRoutine(it) }
                                )
                            }

                            composable(ROUTE_DIET) {
                                DietScreen(
                                    profile = profile,
                                    mealPlans = mealPlans,
                                    isGenerating = isGeneratingMeal,
                                    errorMessage = mealGenError,
                                    onGenerateMealPlan = { pref, dateIso ->
                                        viewModel.generateAndSaveMealPlan(pref, dateIso)
                                    },
                                    onSyncMealToCalendar = { title, type, time, desc ->
                                        viewModel.syncMealToCalendar(title, type, time, desc)
                                    },
                                    onDeleteMealPlan = { viewModel.deleteMealPlan(it) }
                                )
                            }

                            composable(ROUTE_COACH) {
                                CoachChatScreen(
                                    profile = profile,
                                    messages = chatMessages,
                                    streamingText = coachStreamingText,
                                    isCoachBusy = isCoachBusy,
                                    coachError = coachError,
                                    onSendMessage = { txt, bmp ->
                                        viewModel.sendCoachMessage(txt, bmp)
                                    },
                                    onStartVoiceCall = { showVoiceCall = true }
                                )
                            }

                            composable(ROUTE_CALENDAR) {
                                CalendarAndAlarmsScreen(
                                    calendarEvents = calendarEvents,
                                    deviceCalendarEvents = deviceCalendarEvents,
                                    alarms = alarms,
                                    goals = goals,
                                    onRefreshDeviceCalendar = {
                                        viewModel.updateDeviceCalendarEvents(
                                            DeviceCalendarSyncManager.readUpcomingDeviceEvents(context)
                                        )
                                    },
                                    onCreateEvent = { title, desc, type, dateIso, time, dur ->
                                        viewModel.createSyncedEvent(title, desc, type, dateIso, time, dur)
                                    },
                                    onToggleEventCompleted = { viewModel.toggleCalendarEventCompleted(it) },
                                    onDeleteEvent = { viewModel.deleteCalendarEvent(it) },
                                    onCreateAlarm = { label, type, hour, minute ->
                                        viewModel.createAlarm(label, type, hour, minute, listOf(1L, 2L, 3L, 4L, 5L, 6L, 7L))
                                    },
                                    onToggleAlarm = { alarm, enabled ->
                                        viewModel.toggleAlarm(alarm, enabled)
                                    },
                                    onDeleteAlarm = { viewModel.deleteAlarm(it) },
                                    onCreateGoal = { title, cat, target, unit, date, time ->
                                        viewModel.createGoal(title, cat, target, unit, date, time, true)
                                    },
                                    onIncrementGoal = { viewModel.incrementGoal(it) },
                                    onDeleteGoal = { viewModel.deleteGoal(it) }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Integrated Guided Workout Player Overlay
        activeWorkout?.let { workoutState ->
            WorkoutPlayerOverlay(
                state = workoutState,
                onTogglePause = { viewModel.togglePauseWorkout() },
                onSkip = { viewModel.skipWorkoutPhase() },
                onClose = { viewModel.closeWorkoutPlayer() }
            )
        }

        // Live Voice Call with Coach IA Overlay
        if (showVoiceCall) {
            VoiceCallOverlay(
                onVoiceTurn = { spoken -> viewModel.handleVoiceCallTurn(spoken) },
                onCloseCall = { showVoiceCall = false }
            )
        }

        // Profile & Age Setup / Editor Dialog
        if (showProfileDialog || needsInitialOnboarding) {
            ProfileEditorDialog(
                initialProfile = profile,
                defaultName = defaultDisplayName,
                isFirstTimeSetup = profile == null,
                onDismiss = {
                    showProfileDialog = false
                    dismissedOnboardingOnce = true
                },
                onSave = { name, age, level, goal, focusList, starterGoals ->
                    showProfileDialog = false
                    dismissedOnboardingOnce = true
                    viewModel.saveProfile(name, age, level, goal, focusList, starterGoals)
                }
            )
        }
    }
}
