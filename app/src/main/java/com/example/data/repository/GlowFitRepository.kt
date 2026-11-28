package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.model.CoachMessage
import com.example.data.model.LifestyleGoal
import com.example.data.model.MealPlan
import com.example.data.model.RoutineAlarm
import com.example.data.model.SyncedCalendarEvent
import com.example.data.model.UserProfile
import com.example.data.model.WorkoutRoutine
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot.ServerTimestampBehavior
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class GlowFitRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireVerifiedUserId(expectedUserId: String): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("Debes iniciar sesión con Google para guardar tu progreso.")
        check(uid == expectedUserId) { "La sesión activa cambió; operación cancelada." }
        return uid
    }

    private fun userDoc(userId: String) = db.collection("users").document(userId)

    fun observeUserProfile(userId: String): Flow<UserProfile?> =
        userDoc(userId).snapshots().map { snapshot ->
            if (snapshot.exists()) {
                snapshot.toObject(UserProfile::class.java, ServerTimestampBehavior.ESTIMATE)
            } else {
                null
            }
        }

    fun observeRoutines(userId: String): Flow<List<WorkoutRoutine>> =
        userDoc(userId).collection("routines")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(WorkoutRoutine::class.java, ServerTimestampBehavior.ESTIMATE)
            }

    fun observeMealPlans(userId: String): Flow<List<MealPlan>> =
        userDoc(userId).collection("mealPlans")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(MealPlan::class.java, ServerTimestampBehavior.ESTIMATE)
            }

    fun observeGoals(userId: String): Flow<List<LifestyleGoal>> =
        userDoc(userId).collection("goals")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(LifestyleGoal::class.java, ServerTimestampBehavior.ESTIMATE)
            }

    fun observeAlarms(userId: String): Flow<List<RoutineAlarm>> =
        userDoc(userId).collection("alarms")
            .orderBy("hour", Query.Direction.ASCENDING)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(RoutineAlarm::class.java, ServerTimestampBehavior.ESTIMATE)
            }

    fun observeCalendarEvents(userId: String): Flow<List<SyncedCalendarEvent>> =
        userDoc(userId).collection("calendarEvents")
            .orderBy("dateIso", Query.Direction.ASCENDING)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(SyncedCalendarEvent::class.java, ServerTimestampBehavior.ESTIMATE)
            }

    fun observeChatMessages(userId: String): Flow<List<CoachMessage>> =
        userDoc(userId).collection("chatMessages")
            .orderBy("createdAt", Query.Direction.ASCENDING)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(CoachMessage::class.java, ServerTimestampBehavior.ESTIMATE)
            }

    suspend fun saveUserProfile(
        userId: String,
        displayName: String,
        age: Int,
        fitnessLevel: String,
        primaryGoal: String,
        glowFocusList: List<String>
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireVerifiedUserId(userId)
            val cleanName = displayName.trim().take(60).ifBlank { "Atleta Glow" }
            val cleanAge = age.coerceIn(13, 100).toLong()
            val cleanGoal = primaryGoal.trim().take(80).ifBlank { "Glow-Up Integral" }
            val cleanFocus = glowFocusList.map { it.trim().take(30) }.filter { it.isNotBlank() }.take(8)
            val docRef = userDoc(uid)
            val existing = docRef.get().await()
            if (existing.exists()) {
                docRef.update(
                    mapOf(
                        "displayName" to cleanName,
                        "age" to cleanAge,
                        "fitnessLevel" to fitnessLevel,
                        "primaryGoal" to cleanGoal,
                        "glowFocusList" to cleanFocus,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "displayName" to cleanName,
                        "age" to cleanAge,
                        "fitnessLevel" to fitnessLevel,
                        "primaryGoal" to cleanGoal,
                        "glowFocusList" to cleanFocus,
                        "streakDays" to 1L,
                        "totalWorkouts" to 0L,
                        "totalMinutes" to 0L,
                        "xpPoints" to 25L,
                        "waterGlassesToday" to 0L,
                        "lastWorkoutDate" to "",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateWaterGlasses(userId: String, glasses: Long): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireVerifiedUserId(userId)
            userDoc(uid).update(
                mapOf(
                    "waterGlassesToday" to glasses.coerceIn(0L, 30L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun recordWorkoutCompletion(
        userId: String,
        routineId: String,
        durationMinutes: Long,
        todayIso: String
    ): Result<Unit> {
        val userPath = "users/$userId"
        return try {
            val uid = requireVerifiedUserId(userId)
            val userSnap = userDoc(uid).get().await()
            val prevLastDate = userSnap.getString("lastWorkoutDate").orEmpty()
            val prevStreak = userSnap.getLong("streakDays") ?: 0L
            val newStreak = if (prevLastDate == todayIso) prevStreak.coerceAtLeast(1L) else prevStreak + 1L

            userDoc(uid).update(
                mapOf(
                    "streakDays" to newStreak.coerceAtMost(3650L),
                    "totalWorkouts" to FieldValue.increment(1L),
                    "totalMinutes" to FieldValue.increment(durationMinutes.coerceIn(1L, 300L)),
                    "xpPoints" to FieldValue.increment(50L),
                    "lastWorkoutDate" to todayIso.take(20),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            if (routineId.isNotBlank()) {
                userDoc(uid).collection("routines").document(routineId).update(
                    mapOf(
                        "completedCount" to FieldValue.increment(1L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, userPath)
            Result.failure(e)
        }
    }

    suspend fun saveRoutine(userId: String, routine: WorkoutRoutine): Result<String> {
        val basePath = "users/$userId/routines"
        return try {
            val uid = requireVerifiedUserId(userId)
            val docRef = if (routine.id.isNotBlank()) {
                userDoc(uid).collection("routines").document(routine.id)
            } else {
                userDoc(uid).collection("routines").document()
            }
            val cleanExercises = routine.exercises.take(15).ifEmpty {
                listOf(
                    mapOf(
                        "name" to "Activación Glow",
                        "sets" to 3,
                        "repsOrSeconds" to "40 seg",
                        "durationSec" to 40,
                        "restSec" to 15,
                        "instruction" to "Mantén postura erguida y respiración constante."
                    )
                )
            }
            if (routine.id.isNotBlank()) {
                docRef.update(
                    mapOf(
                        "title" to routine.title.trim().take(80).ifBlank { "Rutina Glow" },
                        "focusArea" to routine.focusArea.trim().take(60).ifBlank { "Cuerpo Completo" },
                        "durationMinutes" to routine.durationMinutes.coerceIn(5L, 180L),
                        "difficulty" to routine.difficulty,
                        "caloriesEstimate" to routine.caloriesEstimate.coerceIn(10L, 2000L),
                        "glowHabits" to routine.glowHabits.take(6),
                        "exercises" to cleanExercises,
                        "scheduledDays" to routine.scheduledDays.take(7),
                        "scheduledTime" to routine.scheduledTime.take(10),
                        "alarmEnabled" to routine.alarmEnabled,
                        "calendarSynced" to routine.calendarSynced,
                        "calendarEventId" to routine.calendarEventId.coerceAtLeast(0L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "title" to routine.title.trim().take(80).ifBlank { "Rutina Glow" },
                        "focusArea" to routine.focusArea.trim().take(60).ifBlank { "Cuerpo Completo" },
                        "durationMinutes" to routine.durationMinutes.coerceIn(5L, 180L),
                        "difficulty" to routine.difficulty,
                        "caloriesEstimate" to routine.caloriesEstimate.coerceIn(10L, 2000L),
                        "glowHabits" to routine.glowHabits.take(6),
                        "exercises" to cleanExercises,
                        "scheduledDays" to routine.scheduledDays.take(7),
                        "scheduledTime" to routine.scheduledTime.take(10),
                        "alarmEnabled" to routine.alarmEnabled,
                        "calendarSynced" to routine.calendarSynced,
                        "calendarEventId" to routine.calendarEventId.coerceAtLeast(0L),
                        "completedCount" to routine.completedCount.coerceIn(0L, 10000L),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, basePath)
            Result.failure(e)
        }
    }

    suspend fun updateRoutineSyncState(
        userId: String,
        routineId: String,
        alarmEnabled: Boolean,
        calendarSynced: Boolean,
        calendarEventId: Long
    ): Result<Unit> {
        val path = "users/$userId/routines/$routineId"
        return try {
            val uid = requireVerifiedUserId(userId)
            userDoc(uid).collection("routines").document(routineId).update(
                mapOf(
                    "alarmEnabled" to alarmEnabled,
                    "calendarSynced" to calendarSynced,
                    "calendarEventId" to calendarEventId.coerceAtLeast(0L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteRoutine(userId: String, routineId: String): Result<Unit> {
        val path = "users/$userId/routines/$routineId"
        return try {
            val uid = requireVerifiedUserId(userId)
            userDoc(uid).collection("routines").document(routineId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun saveMealPlan(userId: String, plan: MealPlan): Result<String> {
        val basePath = "users/$userId/mealPlans"
        return try {
            val uid = requireVerifiedUserId(userId)
            val docRef = userDoc(uid).collection("mealPlans").document()
            val cleanMeals = plan.meals.take(8).ifEmpty {
                listOf(
                    mapOf(
                        "mealType" to "Desayuno",
                        "title" to "Bowl Glow Antioxidante",
                        "time" to "08:30",
                        "calories" to 420,
                        "description" to "Yogur griego, frutos rojos, chía y miel.",
                        "glowBenefit" to "Antioxidantes y probióticos para piel radiante."
                    )
                )
            }
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "title" to plan.title.trim().take(80).ifBlank { "Plan GlowUp" },
                    "dailyCalories" to plan.dailyCalories.coerceIn(800L, 6000L),
                    "waterTargetLiters" to plan.waterTargetLiters.coerceIn(0.5, 8.0),
                    "glowNutrientsFocus" to plan.glowNutrientsFocus.trim().take(140).ifBlank { "Hidratación y proteínas limpias" },
                    "meals" to cleanMeals,
                    "scheduledDate" to plan.scheduledDate.take(20),
                    "calendarSynced" to plan.calendarSynced,
                    "calendarEventId" to plan.calendarEventId.coerceAtLeast(0L),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, basePath)
            Result.failure(e)
        }
    }

    suspend fun deleteMealPlan(userId: String, mealPlanId: String): Result<Unit> {
        val path = "users/$userId/mealPlans/$mealPlanId"
        return try {
            val uid = requireVerifiedUserId(userId)
            userDoc(uid).collection("mealPlans").document(mealPlanId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun saveGoal(userId: String, goal: LifestyleGoal): Result<String> {
        val basePath = "users/$userId/goals"
        return try {
            val uid = requireVerifiedUserId(userId)
            val docRef = userDoc(uid).collection("goals").document()
            val targetVal = goal.targetValue.coerceIn(1L, 10000L)
            val currentVal = goal.currentValue.coerceIn(0L, targetVal)
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "title" to goal.title.trim().take(80).ifBlank { "Meta Glow" },
                    "category" to goal.category,
                    "targetValue" to targetVal,
                    "currentValue" to currentVal,
                    "unit" to goal.unit.trim().take(20).ifBlank { "días" },
                    "targetDate" to goal.targetDate.take(20),
                    "reminderTime" to goal.reminderTime.take(10),
                    "alarmEnabled" to goal.alarmEnabled,
                    "calendarSynced" to goal.calendarSynced,
                    "calendarEventId" to goal.calendarEventId.coerceAtLeast(0L),
                    "completed" to (currentVal >= targetVal),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, basePath)
            Result.failure(e)
        }
    }

    suspend fun updateGoalProgress(userId: String, goal: LifestyleGoal, newValue: Long): Result<Boolean> {
        val path = "users/$userId/goals/${goal.id}"
        return try {
            val uid = requireVerifiedUserId(userId)
            val clamped = newValue.coerceIn(0L, goal.targetValue)
            val nowCompleted = clamped >= goal.targetValue
            userDoc(uid).collection("goals").document(goal.id).update(
                mapOf(
                    "currentValue" to clamped,
                    "completed" to nowCompleted,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            if (nowCompleted && !goal.completed) {
                userDoc(uid).update(
                    mapOf(
                        "xpPoints" to FieldValue.increment(40L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(nowCompleted)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteGoal(userId: String, goalId: String): Result<Unit> {
        val path = "users/$userId/goals/$goalId"
        return try {
            val uid = requireVerifiedUserId(userId)
            userDoc(uid).collection("goals").document(goalId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun saveAlarm(userId: String, alarm: RoutineAlarm): Result<String> {
        val basePath = "users/$userId/alarms"
        return try {
            val uid = requireVerifiedUserId(userId)
            val docRef = if (alarm.id.isNotBlank()) {
                userDoc(uid).collection("alarms").document(alarm.id)
            } else {
                userDoc(uid).collection("alarms").document()
            }
            if (alarm.id.isNotBlank()) {
                docRef.update(
                    mapOf(
                        "label" to alarm.label.trim().take(80).ifBlank { "Alarma GlowFit" },
                        "alarmType" to alarm.alarmType,
                        "hour" to alarm.hour.coerceIn(0L, 23L),
                        "minute" to alarm.minute.coerceIn(0L, 59L),
                        "daysOfWeek" to alarm.daysOfWeek.take(7),
                        "enabled" to alarm.enabled,
                        "linkedRoutineId" to alarm.linkedRoutineId.take(128),
                        "calendarSynced" to alarm.calendarSynced,
                        "calendarEventId" to alarm.calendarEventId.coerceAtLeast(0L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "label" to alarm.label.trim().take(80).ifBlank { "Alarma GlowFit" },
                        "alarmType" to alarm.alarmType,
                        "hour" to alarm.hour.coerceIn(0L, 23L),
                        "minute" to alarm.minute.coerceIn(0L, 59L),
                        "daysOfWeek" to alarm.daysOfWeek.take(7),
                        "enabled" to alarm.enabled,
                        "linkedRoutineId" to alarm.linkedRoutineId.take(128),
                        "calendarSynced" to alarm.calendarSynced,
                        "calendarEventId" to alarm.calendarEventId.coerceAtLeast(0L),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, basePath)
            Result.failure(e)
        }
    }

    suspend fun toggleAlarm(userId: String, alarmId: String, enabled: Boolean): Result<Unit> {
        val path = "users/$userId/alarms/$alarmId"
        return try {
            val uid = requireVerifiedUserId(userId)
            userDoc(uid).collection("alarms").document(alarmId).update(
                mapOf(
                    "enabled" to enabled,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteAlarm(userId: String, alarmId: String): Result<Unit> {
        val path = "users/$userId/alarms/$alarmId"
        return try {
            val uid = requireVerifiedUserId(userId)
            userDoc(uid).collection("alarms").document(alarmId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun saveCalendarEvent(userId: String, event: SyncedCalendarEvent): Result<String> {
        val basePath = "users/$userId/calendarEvents"
        return try {
            val uid = requireVerifiedUserId(userId)
            val docRef = userDoc(uid).collection("calendarEvents").document()
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "title" to event.title.trim().take(100).ifBlank { "Evento GlowFit" },
                    "description" to event.description.trim().take(300),
                    "eventType" to event.eventType,
                    "dateIso" to event.dateIso.take(20),
                    "startTime" to event.startTime.take(10),
                    "durationMinutes" to event.durationMinutes.coerceIn(5L, 480L),
                    "completed" to event.completed,
                    "deviceCalendarEventId" to event.deviceCalendarEventId.coerceAtLeast(0L),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, basePath)
            Result.failure(e)
        }
    }

    suspend fun updateCalendarEventDeviceId(
        userId: String,
        eventId: String,
        deviceEventId: Long
    ): Result<Unit> {
        val path = "users/$userId/calendarEvents/$eventId"
        return try {
            val uid = requireVerifiedUserId(userId)
            userDoc(uid).collection("calendarEvents").document(eventId).update(
                mapOf(
                    "deviceCalendarEventId" to deviceEventId.coerceAtLeast(0L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleCalendarEventCompleted(
        userId: String,
        eventId: String,
        completed: Boolean
    ): Result<Unit> {
        val path = "users/$userId/calendarEvents/$eventId"
        return try {
            val uid = requireVerifiedUserId(userId)
            userDoc(uid).collection("calendarEvents").document(eventId).update(
                mapOf(
                    "completed" to completed,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteCalendarEvent(userId: String, eventId: String): Result<Unit> {
        val path = "users/$userId/calendarEvents/$eventId"
        return try {
            val uid = requireVerifiedUserId(userId)
            userDoc(uid).collection("calendarEvents").document(eventId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun saveChatMessage(
        userId: String,
        sender: String,
        text: String,
        viaVoiceCall: Boolean = false,
        actionTag: String = ""
    ): Result<String> {
        val basePath = "users/$userId/chatMessages"
        return try {
            val uid = requireVerifiedUserId(userId)
            val docRef = userDoc(uid).collection("chatMessages").document()
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "sender" to if (sender == "USER") "USER" else "COACH",
                    "text" to text.trim().take(4000).ifBlank { "..." },
                    "viaVoiceCall" to viaVoiceCall,
                    "actionTag" to actionTag.take(40),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, basePath)
            Result.failure(e)
        }
    }
}
