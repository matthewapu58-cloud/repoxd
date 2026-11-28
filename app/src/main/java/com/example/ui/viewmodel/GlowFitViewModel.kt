package com.example.ui.viewmodel

import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.calendar.DeviceCalendarEvent
import com.example.calendar.DeviceCalendarSyncManager
import com.example.data.ai.GlowAiService
import com.example.data.model.AlarmType
import com.example.data.model.CalendarEventType
import com.example.data.model.CoachMessage
import com.example.data.model.ExerciseItem
import com.example.data.model.LifestyleGoal
import com.example.data.model.MealPlan
import com.example.data.model.RoutineAlarm
import com.example.data.model.SyncedCalendarEvent
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.model.WorkoutRoutine
import com.example.data.repository.GlowFitRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface GlowUiEffect {
    data class ShowMessage(val message: String) : GlowUiEffect
    data class ScheduleAlarm(val alarm: RoutineAlarm) : GlowUiEffect
    data class CancelAlarm(val alarmId: String) : GlowUiEffect
    data class SyncCalendarEvent(
        val firestoreEventId: String,
        val title: String,
        val description: String,
        val dateIso: String,
        val startTime: String,
        val durationMinutes: Long
    ) : GlowUiEffect
    data class NotifyProgress(val title: String, val body: String) : GlowUiEffect
}

data class ActiveWorkoutState(
    val routine: WorkoutRoutine,
    val exercises: List<ExerciseItem>,
    val currentIndex: Int = 0,
    val isResting: Boolean = false,
    val secondsRemaining: Int = 40,
    val isPaused: Boolean = false,
    val isCompleted: Boolean = false
) {
    val currentExercise: ExerciseItem? get() = exercises.getOrNull(currentIndex)
    val nextExercise: ExerciseItem? get() = exercises.getOrNull(currentIndex + 1)
}

class GlowFitViewModel(
    private val repository: GlowFitRepository,
    private val aiService: GlowAiService,
    private val currentUserId: String
) : ViewModel() {

    private companion object {
        const val TAG = "GlowFitVM"
        const val STOP_TIMEOUT_MS = 5000L
    }

    private fun <T> Flow<T>.toUiState(errorMessage: String): StateFlow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, errorMessage, rootError)
                emit(UiState.Error(rootError.localizedMessage ?: errorMessage))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading
            )

    val profileState: StateFlow<UiState<UserProfile?>> =
        repository.observeUserProfile(currentUserId).toUiState("No se pudo cargar tu perfil")

    val routinesState: StateFlow<UiState<List<WorkoutRoutine>>> =
        repository.observeRoutines(currentUserId).toUiState("No se pudieron cargar tus rutinas")

    val mealPlansState: StateFlow<UiState<List<MealPlan>>> =
        repository.observeMealPlans(currentUserId).toUiState("No se pudieron cargar tus dietas")

    val goalsState: StateFlow<UiState<List<LifestyleGoal>>> =
        repository.observeGoals(currentUserId).toUiState("No se pudieron cargar tus metas")

    val alarmsState: StateFlow<UiState<List<RoutineAlarm>>> =
        repository.observeAlarms(currentUserId).toUiState("No se pudieron cargar tus alarmas")

    val calendarEventsState: StateFlow<UiState<List<SyncedCalendarEvent>>> =
        repository.observeCalendarEvents(currentUserId).toUiState("No se pudo cargar tu agenda")

    val chatMessagesState: StateFlow<UiState<List<CoachMessage>>> =
        repository.observeChatMessages(currentUserId).toUiState("No se pudo cargar el chat")

    private val _effects = MutableSharedFlow<GlowUiEffect>()
    val effects: SharedFlow<GlowUiEffect> = _effects.asSharedFlow()

    private val _isGeneratingRoutine = MutableStateFlow(false)
    val isGeneratingRoutine: StateFlow<Boolean> = _isGeneratingRoutine.asStateFlow()

    private val _routineGenError = MutableStateFlow<String?>(null)
    val routineGenError: StateFlow<String?> = _routineGenError.asStateFlow()

    private val _isGeneratingMeal = MutableStateFlow(false)
    val isGeneratingMeal: StateFlow<Boolean> = _isGeneratingMeal.asStateFlow()

    private val _mealGenError = MutableStateFlow<String?>(null)
    val mealGenError: StateFlow<String?> = _mealGenError.asStateFlow()

    private val _coachStreamingText = MutableStateFlow<String?>(null)
    val coachStreamingText: StateFlow<String?> = _coachStreamingText.asStateFlow()

    private val _isCoachBusy = MutableStateFlow(false)
    val isCoachBusy: StateFlow<Boolean> = _isCoachBusy.asStateFlow()

    private val _coachError = MutableStateFlow<String?>(null)
    val coachError: StateFlow<String?> = _coachError.asStateFlow()

    private val _deviceCalendarEvents = MutableStateFlow<List<DeviceCalendarEvent>>(emptyList())
    val deviceCalendarEvents: StateFlow<List<DeviceCalendarEvent>> = _deviceCalendarEvents.asStateFlow()

    private val _activeWorkout = MutableStateFlow<ActiveWorkoutState?>(null)
    val activeWorkout: StateFlow<ActiveWorkoutState?> = _activeWorkout.asStateFlow()

    private var workoutTimerJob: Job? = null

    fun updateDeviceCalendarEvents(events: List<DeviceCalendarEvent>) {
        _deviceCalendarEvents.value = events
    }

    fun clearAiErrors() {
        _routineGenError.value = null
        _mealGenError.value = null
        _coachError.value = null
    }

    fun saveProfile(
        displayName: String,
        age: Int,
        fitnessLevel: String,
        primaryGoal: String,
        glowFocusList: List<String>,
        generateStarterPlan: Boolean
    ) {
        viewModelScope.launch {
            val result = repository.saveUserProfile(
                userId = currentUserId,
                displayName = displayName,
                age = age,
                fitnessLevel = fitnessLevel,
                primaryGoal = primaryGoal,
                glowFocusList = glowFocusList
            )
            if (result.isFailure) {
                _effects.emit(GlowUiEffect.ShowMessage(result.exceptionOrNull()?.localizedMessage ?: "Error guardando perfil"))
                return@launch
            }
            _effects.emit(GlowUiEffect.ShowMessage("Perfil GlowFit actualizado"))

            if (generateStarterPlan) {
                val profile = UserProfile(
                    userId = currentUserId,
                    displayName = displayName,
                    age = age.toLong(),
                    fitnessLevel = fitnessLevel,
                    primaryGoal = primaryGoal,
                    glowFocusList = glowFocusList
                )
                try {
                    val targetDate = DeviceCalendarSyncManager.nextDaysIso(7).lastOrNull() ?: DeviceCalendarSyncManager.todayIso()
                    val goals = aiService.generateStarterGoals(profile, targetDate)
                    goals.forEach { goal ->
                        val goalRes = repository.saveGoal(currentUserId, goal)
                        if (goalRes.isSuccess) {
                            createSyncedEvent(
                                title = "Meta: ${goal.title}",
                                description = "Meta progresiva (${goal.targetValue} ${goal.unit})",
                                eventType = CalendarEventType.META.name,
                                dateIso = goal.targetDate,
                                startTime = goal.reminderTime,
                                durationMinutes = 15L
                            )
                        }
                    }
                    _effects.emit(
                        GlowUiEffect.NotifyProgress(
                            "¡Plan GlowUp Activado!",
                            "Creamos 3 metas personalizadas para tus $age años y las sincronizamos con tu calendario."
                        )
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Starter goals AI skipped: ${e.message}")
                }
            }
        }
    }

    fun incrementWaterGlass(currentGlasses: Long) {
        viewModelScope.launch {
            val next = (currentGlasses + 1L).coerceAtMost(20L)
            val res = repository.updateWaterGlasses(currentUserId, next)
            if (res.isSuccess && next == 8L) {
                _effects.emit(
                    GlowUiEffect.NotifyProgress(
                        "¡Meta de hidratación lograda!",
                        "Completaste 8 vasos de agua hoy. Tu piel y energía te lo agradecen."
                    )
                )
            }
        }
    }

    fun generateAndSaveRoutine(
        focusRequest: String,
        durationMinutes: Int,
        scheduledTime: String,
        scheduledDays: List<String>,
        syncAlarmAndCalendar: Boolean = true
    ) {
        viewModelScope.launch {
            _isGeneratingRoutine.value = true
            _routineGenError.value = null
            try {
                val profile = (profileState.value as? UiState.Success)?.data
                val generated = aiService.generatePersonalizedRoutine(
                    profile = profile,
                    focusRequest = focusRequest,
                    durationMinutes = durationMinutes,
                    scheduledTime = scheduledTime,
                    scheduledDays = scheduledDays
                ).copy(alarmEnabled = syncAlarmAndCalendar, calendarSynced = syncAlarmAndCalendar)

                val saveResult = repository.saveRoutine(currentUserId, generated)
                val routineId = saveResult.getOrNull()
                if (routineId != null && syncAlarmAndCalendar) {
                    val savedRoutine = generated.copy(id = routineId)
                    syncRoutineToAlarmAndCalendar(savedRoutine)
                    _effects.emit(GlowUiEffect.ShowMessage("Rutina creada y sincronizada con tu calendario"))
                } else if (saveResult.isFailure) {
                    _routineGenError.value = saveResult.exceptionOrNull()?.localizedMessage ?: "Error al guardar rutina"
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _routineGenError.value = e.localizedMessage ?: "Error generando rutina con IA"
            } finally {
                _isGeneratingRoutine.value = false
            }
        }
    }

    fun toggleRoutineAlarmAndCalendar(routine: WorkoutRoutine, enabled: Boolean) {
        viewModelScope.launch {
            val res = repository.updateRoutineSyncState(
                userId = currentUserId,
                routineId = routine.id,
                alarmEnabled = enabled,
                calendarSynced = enabled,
                calendarEventId = routine.calendarEventId
            )
            if (res.isSuccess && enabled) {
                syncRoutineToAlarmAndCalendar(routine.copy(alarmEnabled = true, calendarSynced = true))
                _effects.emit(GlowUiEffect.ShowMessage("Alarma y calendario activados para ${routine.title}"))
            }
        }
    }

    private suspend fun syncRoutineToAlarmAndCalendar(routine: WorkoutRoutine) {
        val parts = routine.scheduledTime.split(":")
        val hour = parts.getOrNull(0)?.toLongOrNull()?.coerceIn(0L, 23L) ?: 7L
        val minute = parts.getOrNull(1)?.toLongOrNull()?.coerceIn(0L, 59L) ?: 30L
        val alarm = RoutineAlarm(
            userId = currentUserId,
            label = "Empezar: ${routine.title}",
            alarmType = AlarmType.RUTINA.name,
            hour = hour,
            minute = minute,
            daysOfWeek = mapDaysToInts(routine.scheduledDays),
            enabled = true,
            linkedRoutineId = routine.id,
            calendarSynced = true
        )
        val alarmRes = repository.saveAlarm(currentUserId, alarm)
        alarmRes.getOrNull()?.let { alarmId ->
            _effects.emit(GlowUiEffect.ScheduleAlarm(alarm.copy(id = alarmId)))
        }
        createSyncedEvent(
            title = routine.title,
            description = "${routine.durationMinutes} min · ${routine.focusArea}",
            eventType = CalendarEventType.RUTINA.name,
            dateIso = DeviceCalendarSyncManager.todayIso(),
            startTime = routine.scheduledTime,
            durationMinutes = routine.durationMinutes
        )
    }

    fun deleteRoutine(routineId: String) {
        viewModelScope.launch {
            repository.deleteRoutine(currentUserId, routineId)
        }
    }

    fun generateAndSaveMealPlan(dietPreference: String, dateIso: String) {
        viewModelScope.launch {
            _isGeneratingMeal.value = true
            _mealGenError.value = null
            try {
                val profile = (profileState.value as? UiState.Success)?.data
                val plan = aiService.generatePersonalizedMealPlan(profile, dietPreference, dateIso)
                val res = repository.saveMealPlan(currentUserId, plan)
                if (res.isSuccess) {
                    val firstMeal = plan.parsedMeals().firstOrNull()
                    createSyncedEvent(
                        title = "Dieta: ${plan.title}",
                        description = "${plan.dailyCalories} kcal · ${plan.glowNutrientsFocus}",
                        eventType = CalendarEventType.DIETA.name,
                        dateIso = dateIso,
                        startTime = firstMeal?.time ?: "08:30",
                        durationMinutes = 30L
                    )
                    _effects.emit(GlowUiEffect.ShowMessage("Plan nutricional creado y agregado a tu agenda"))
                } else {
                    _mealGenError.value = res.exceptionOrNull()?.localizedMessage ?: "No se pudo guardar la dieta"
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _mealGenError.value = e.localizedMessage ?: "Error generando dieta con IA"
            } finally {
                _isGeneratingMeal.value = false
            }
        }
    }

    fun syncMealToCalendar(mealTitle: String, mealType: String, time: String, description: String) {
        viewModelScope.launch {
            createSyncedEvent(
                title = "$mealType: $mealTitle",
                description = description,
                eventType = CalendarEventType.DIETA.name,
                dateIso = DeviceCalendarSyncManager.todayIso(),
                startTime = time,
                durationMinutes = 30L
            )
            _effects.emit(GlowUiEffect.ShowMessage("Comida sincronizada con tu calendario"))
        }
    }

    fun deleteMealPlan(mealPlanId: String) {
        viewModelScope.launch {
            repository.deleteMealPlan(currentUserId, mealPlanId)
        }
    }

    fun createGoal(
        title: String,
        category: String,
        targetValue: Long,
        unit: String,
        targetDate: String,
        reminderTime: String,
        enableAlarmAndCalendar: Boolean
    ) {
        viewModelScope.launch {
            val goal = LifestyleGoal(
                userId = currentUserId,
                title = title,
                category = category,
                targetValue = targetValue.coerceAtLeast(1L),
                currentValue = 0L,
                unit = unit,
                targetDate = targetDate,
                reminderTime = reminderTime,
                alarmEnabled = enableAlarmAndCalendar,
                calendarSynced = enableAlarmAndCalendar
            )
            val res = repository.saveGoal(currentUserId, goal)
            if (res.isSuccess && enableAlarmAndCalendar) {
                val parts = reminderTime.split(":")
                val hour = parts.getOrNull(0)?.toLongOrNull()?.coerceIn(0L, 23L) ?: 8L
                val min = parts.getOrNull(1)?.toLongOrNull()?.coerceIn(0L, 59L) ?: 0L
                val alarm = RoutineAlarm(
                    userId = currentUserId,
                    label = "Meta: $title",
                    alarmType = AlarmType.META.name,
                    hour = hour,
                    minute = min,
                    daysOfWeek = listOf(1L, 2L, 3L, 4L, 5L, 6L, 7L),
                    enabled = true,
                    linkedRoutineId = "",
                    calendarSynced = true
                )
                repository.saveAlarm(currentUserId, alarm).getOrNull()?.let { alarmId ->
                    _effects.emit(GlowUiEffect.ScheduleAlarm(alarm.copy(id = alarmId)))
                }
                createSyncedEvent(
                    title = "Meta: $title",
                    description = "Objetivo: $targetValue $unit",
                    eventType = CalendarEventType.META.name,
                    dateIso = targetDate,
                    startTime = reminderTime,
                    durationMinutes = 20L
                )
                _effects.emit(GlowUiEffect.ShowMessage("Meta guardada con alarma y calendario"))
            } else if (res.isFailure) {
                _effects.emit(GlowUiEffect.ShowMessage(res.exceptionOrNull()?.localizedMessage ?: "Error al guardar meta"))
            }
        }
    }

    fun incrementGoal(goal: LifestyleGoal) {
        viewModelScope.launch {
            val next = (goal.currentValue + 1L).coerceAtMost(goal.targetValue)
            val res = repository.updateGoalProgress(currentUserId, goal, next)
            if (res.isSuccess) {
                val completedNow = res.getOrDefault(false)
                if (completedNow && !goal.completed) {
                    _effects.emit(
                        GlowUiEffect.NotifyProgress(
                            "¡Meta Cumplida! +40 XP",
                            "Lograste '${goal.title}'. Sigue transformando tu estilo de vida."
                        )
                    )
                } else {
                    _effects.emit(GlowUiEffect.ShowMessage("Progreso actualizado ($next/${goal.targetValue})"))
                }
            }
        }
    }

    fun deleteGoal(goalId: String) {
        viewModelScope.launch {
            repository.deleteGoal(currentUserId, goalId)
        }
    }

    fun createAlarm(
        label: String,
        alarmType: String,
        hour: Int,
        minute: Int,
        daysOfWeek: List<Long>,
        linkedRoutineId: String = ""
    ) {
        viewModelScope.launch {
            val alarm = RoutineAlarm(
                userId = currentUserId,
                label = label,
                alarmType = alarmType,
                hour = hour.toLong(),
                minute = minute.toLong(),
                daysOfWeek = daysOfWeek,
                enabled = true,
                linkedRoutineId = linkedRoutineId,
                calendarSynced = true
            )
            val res = repository.saveAlarm(currentUserId, alarm)
            res.getOrNull()?.let { alarmId ->
                val saved = alarm.copy(id = alarmId)
                _effects.emit(GlowUiEffect.ScheduleAlarm(saved))
                val timeStr = String.format("%02d:%02d", hour, minute)
                createSyncedEvent(
                    title = label,
                    description = "Alarma programada (${AlarmType.fromRaw(alarmType).labelEs})",
                    eventType = CalendarEventType.ALARMA.name,
                    dateIso = DeviceCalendarSyncManager.todayIso(),
                    startTime = timeStr,
                    durationMinutes = 15L
                )
                _effects.emit(GlowUiEffect.ShowMessage("Alarma activada para las $timeStr y agregada al calendario"))
            }
        }
    }

    fun toggleAlarm(alarm: RoutineAlarm, enabled: Boolean) {
        viewModelScope.launch {
            val res = repository.toggleAlarm(currentUserId, alarm.id, enabled)
            if (res.isSuccess) {
                if (enabled) {
                    _effects.emit(GlowUiEffect.ScheduleAlarm(alarm.copy(enabled = true)))
                } else {
                    _effects.emit(GlowUiEffect.CancelAlarm(alarm.id))
                }
            }
        }
    }

    fun deleteAlarm(alarmId: String) {
        viewModelScope.launch {
            repository.deleteAlarm(currentUserId, alarmId)
            _effects.emit(GlowUiEffect.CancelAlarm(alarmId))
        }
    }

    fun createSyncedEvent(
        title: String,
        description: String,
        eventType: String,
        dateIso: String,
        startTime: String,
        durationMinutes: Long
    ) {
        viewModelScope.launch {
            val event = SyncedCalendarEvent(
                userId = currentUserId,
                title = title,
                description = description,
                eventType = eventType,
                dateIso = dateIso,
                startTime = startTime,
                durationMinutes = durationMinutes,
                completed = false,
                deviceCalendarEventId = 0L
            )
            val res = repository.saveCalendarEvent(currentUserId, event)
            res.getOrNull()?.let { docId ->
                _effects.emit(
                    GlowUiEffect.SyncCalendarEvent(
                        firestoreEventId = docId,
                        title = title,
                        description = description,
                        dateIso = dateIso,
                        startTime = startTime,
                        durationMinutes = durationMinutes
                    )
                )
            }
        }
    }

    fun saveDeviceCalendarEventId(firestoreEventId: String, deviceEventId: Long) {
        if (deviceEventId <= 0L) return
        viewModelScope.launch {
            repository.updateCalendarEventDeviceId(currentUserId, firestoreEventId, deviceEventId)
        }
    }

    fun toggleCalendarEventCompleted(event: SyncedCalendarEvent) {
        viewModelScope.launch {
            repository.toggleCalendarEventCompleted(currentUserId, event.id, !event.completed)
        }
    }

    fun deleteCalendarEvent(eventId: String) {
        viewModelScope.launch {
            repository.deleteCalendarEvent(currentUserId, eventId)
        }
    }

    // --- INTEGRATED WORKOUT PLAYER ---

    fun startWorkout(routine: WorkoutRoutine) {
        val exercises = routine.parsedExercises()
        if (exercises.isEmpty()) return
        workoutTimerJob?.cancel()
        _activeWorkout.value = ActiveWorkoutState(
            routine = routine,
            exercises = exercises,
            currentIndex = 0,
            isResting = false,
            secondsRemaining = exercises.first().durationSec,
            isPaused = false,
            isCompleted = false
        )
        startWorkoutTicker()
    }

    fun togglePauseWorkout() {
        val current = _activeWorkout.value ?: return
        if (current.isCompleted) return
        _activeWorkout.value = current.copy(isPaused = !current.isPaused)
    }

    fun skipWorkoutPhase() {
        advanceWorkoutPhase()
    }

    fun closeWorkoutPlayer() {
        workoutTimerJob?.cancel()
        workoutTimerJob = null
        _activeWorkout.value = null
    }

    private fun startWorkoutTicker() {
        workoutTimerJob?.cancel()
        workoutTimerJob = viewModelScope.launch {
            while (true) {
                delay(1000L)
                val state = _activeWorkout.value ?: break
                if (state.isCompleted) break
                if (state.isPaused) continue
                if (state.secondsRemaining > 1) {
                    _activeWorkout.value = state.copy(secondsRemaining = state.secondsRemaining - 1)
                } else {
                    advanceWorkoutPhase()
                }
            }
        }
    }

    private fun advanceWorkoutPhase() {
        val state = _activeWorkout.value ?: return
        if (state.isCompleted) return

        val currentEx = state.currentExercise
        if (!state.isResting && currentEx != null && state.currentIndex < state.exercises.lastIndex) {
            _activeWorkout.value = state.copy(
                isResting = true,
                secondsRemaining = currentEx.restSec
            )
        } else {
            val nextIdx = state.currentIndex + 1
            if (nextIdx >= state.exercises.size) {
                workoutTimerJob?.cancel()
                _activeWorkout.value = state.copy(isCompleted = true, secondsRemaining = 0)
                onWorkoutFinished(state.routine)
            } else {
                val nextEx = state.exercises[nextIdx]
                _activeWorkout.value = state.copy(
                    currentIndex = nextIdx,
                    isResting = false,
                    secondsRemaining = nextEx.durationSec
                )
            }
        }
    }

    private fun onWorkoutFinished(routine: WorkoutRoutine) {
        viewModelScope.launch {
            val today = DeviceCalendarSyncManager.todayIso()
            repository.recordWorkoutCompletion(
                userId = currentUserId,
                routineId = routine.id,
                durationMinutes = routine.durationMinutes,
                todayIso = today
            )
            // Increment active exercise goals automatically
            val goals = (goalsState.value as? UiState.Success)?.data.orEmpty()
            goals.filter { !it.completed && it.category == "EJERCICIO" }.forEach { goal ->
                repository.updateGoalProgress(currentUserId, goal, goal.currentValue + 1L)
            }
            _effects.emit(
                GlowUiEffect.NotifyProgress(
                    "¡Entreno Completado! +50 XP",
                    "Terminaste '${routine.title}' (${routine.durationMinutes} min). ¡Tu Glow-Up avanza!"
                )
            )
        }
    }

    // --- COACH IA CHAT & LIVE VOICE CALL ---

    private fun buildUserContextSummary(): String {
        val profile = (profileState.value as? UiState.Success)?.data
        val routines = (routinesState.value as? UiState.Success)?.data.orEmpty()
        val meals = (mealPlansState.value as? UiState.Success)?.data.orEmpty()
        val goals = (goalsState.value as? UiState.Success)?.data.orEmpty()
        val events = (calendarEventsState.value as? UiState.Success)?.data.orEmpty()
        val deviceEvents = _deviceCalendarEvents.value

        return buildString {
            if (profile != null) {
                appendLine("Nombre: ${profile.displayName}, Edad: ${profile.age} años, Nivel: ${profile.fitnessLevel}")
                appendLine("Meta principal: ${profile.primaryGoal}, Áreas Glow: ${profile.glowFocusList.joinToString(", ")}")
                appendLine("Racha: ${profile.streakDays} días, Entrenos totales: ${profile.totalWorkouts}, Agua hoy: ${profile.waterGlassesToday} vasos")
            } else {
                appendLine("Usuario aún sin perfil completo.")
            }
            if (routines.isNotEmpty()) {
                appendLine("Rutinas activas: ${routines.take(3).joinToString { "${it.title} (${it.scheduledTime})" }}")
            }
            if (meals.isNotEmpty()) {
                appendLine("Dieta actual: ${meals.first().title} (${meals.first().dailyCalories} kcal)")
            }
            if (goals.isNotEmpty()) {
                appendLine("Metas: ${goals.take(3).joinToString { "${it.title} (${it.currentValue}/${it.targetValue} ${it.unit})" }}")
            }
            if (events.isNotEmpty() || deviceEvents.isNotEmpty()) {
                val combined = events.take(4).map { "${it.dateIso} ${it.startTime} ${it.title}" } +
                    deviceEvents.take(4).map { "${it.dateIso} ${it.startTime} ${it.title}" }
                appendLine("Agenda próxima: ${combined.joinToString("; ")}")
            }
        }
    }

    fun sendCoachMessage(text: String, attachedImage: Bitmap? = null) {
        if (text.isBlank() && attachedImage == null) return
        val promptText = text.trim().ifBlank { "Analiza esta imagen para mi rutina o dieta Glow-Up." }
        viewModelScope.launch {
            _isCoachBusy.value = true
            _coachError.value = null
            _coachStreamingText.value = ""
            repository.saveChatMessage(currentUserId, "USER", promptText, viaVoiceCall = false)

            val fullReply = StringBuilder()
            try {
                aiService.streamCoachChat(promptText, buildUserContextSummary(), attachedImage).collect { partial ->
                    fullReply.clear()
                    fullReply.append(partial)
                    _coachStreamingText.value = partial
                }
                val finalText = fullReply.toString().trim()
                if (finalText.isNotEmpty()) {
                    repository.saveChatMessage(currentUserId, "COACH", finalText, viaVoiceCall = false)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _coachError.value = e.localizedMessage ?: "No se pudo obtener respuesta del Coach IA."
            } finally {
                _coachStreamingText.value = null
                _isCoachBusy.value = false
            }
        }
    }

    suspend fun handleVoiceCallTurn(spokenText: String): Result<String> {
        return try {
            repository.saveChatMessage(currentUserId, "USER", spokenText, viaVoiceCall = true)
            val reply = aiService.generateVoiceCallReply(spokenText, buildUserContextSummary())
            repository.saveChatMessage(currentUserId, "COACH", reply, viaVoiceCall = true)
            Result.success(reply)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Voice call turn error", e)
            Result.failure(e)
        }
    }

    fun sendProgressNotificationNow() {
        viewModelScope.launch {
            val profile = (profileState.value as? UiState.Success)?.data
            val streak = profile?.streakDays ?: 1L
            val xp = profile?.xpPoints ?: 25L
            _effects.emit(
                GlowUiEffect.NotifyProgress(
                    "Resumen GlowFit · Racha de $streak días",
                    "Llevas $xp XP acumulados. ¡Tu rutina y calendario están listos para hoy!"
                )
            )
        }
    }

    private fun mapDaysToInts(days: List<String>): List<Long> {
        val map = mapOf(
            "LUN" to 1L, "MAR" to 2L, "MIE" to 3L,
            "JUE" to 4L, "VIE" to 5L, "SAB" to 6L, "DOM" to 7L
        )
        return days.mapNotNull { map[it.uppercase()] }.ifEmpty { listOf(1L, 3L, 5L) }
    }

    override fun onCleared() {
        super.onCleared()
        workoutTimerJob?.cancel()
    }
}
