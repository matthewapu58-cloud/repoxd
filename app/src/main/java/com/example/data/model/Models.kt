package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class FitnessLevel(val labelEs: String) {
    PRINCIPIANTE("Principiante"),
    INTERMEDIO("Intermedio"),
    AVANZADO("Avanzado");

    companion object {
        fun fromRaw(raw: String): FitnessLevel =
            entries.firstOrNull { it.name == raw.uppercase() } ?: PRINCIPIANTE
    }
}

enum class GoalCategory(val labelEs: String) {
    EJERCICIO("Ejercicio"),
    GLOW_UP("Glow-Up"),
    NUTRICION("Nutrición"),
    HABITO("Hábito");

    companion object {
        fun fromRaw(raw: String): GoalCategory =
            entries.firstOrNull { it.name == raw.uppercase() } ?: GLOW_UP
    }
}

enum class AlarmType(val labelEs: String) {
    RUTINA("Rutina"),
    DIETA("Dieta"),
    META("Meta"),
    HIDRATACION("Hidratación");

    companion object {
        fun fromRaw(raw: String): AlarmType =
            entries.firstOrNull { it.name == raw.uppercase() } ?: RUTINA
    }
}

enum class CalendarEventType(val labelEs: String) {
    RUTINA("Rutina"),
    DIETA("Dieta"),
    META("Meta"),
    ALARMA("Alarma");

    companion object {
        fun fromRaw(raw: String): CalendarEventType =
            entries.firstOrNull { it.name == raw.uppercase() } ?: RUTINA
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val age: Long = 22L,
    val fitnessLevel: String = FitnessLevel.PRINCIPIANTE.name,
    val primaryGoal: String = "Glow-Up Integral y Energía",
    val glowFocusList: List<String> = listOf("Ejercicio", "Hidratación", "Skincare", "Postura"),
    val streakDays: Long = 0L,
    val totalWorkouts: Long = 0L,
    val totalMinutes: Long = 0L,
    val xpPoints: Long = 0L,
    val waterGlassesToday: Long = 0L,
    val lastWorkoutDate: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class ExerciseItem(
    val name: String = "",
    val sets: Int = 3,
    val repsOrSeconds: String = "12 reps",
    val durationSec: Int = 40,
    val restSec: Int = 15,
    val instruction: String = ""
) {
    fun toMap(): Map<String, Any> = mapOf(
        "name" to name.take(80),
        "sets" to sets.coerceIn(1, 10),
        "repsOrSeconds" to repsOrSeconds.take(40),
        "durationSec" to durationSec.coerceIn(10, 300),
        "restSec" to restSec.coerceIn(5, 120),
        "instruction" to instruction.take(220)
    )

    companion object {
        fun fromMap(map: Map<String, Any?>): ExerciseItem = ExerciseItem(
            name = (map["name"] as? String).orEmpty().ifBlank { "Ejercicio" },
            sets = (map["sets"] as? Number)?.toInt()?.coerceIn(1, 10) ?: 3,
            repsOrSeconds = (map["repsOrSeconds"] as? String).orEmpty().ifBlank { "40 seg" },
            durationSec = (map["durationSec"] as? Number)?.toInt()?.coerceIn(10, 300) ?: 40,
            restSec = (map["restSec"] as? Number)?.toInt()?.coerceIn(5, 120) ?: 15,
            instruction = (map["instruction"] as? String).orEmpty()
        )
    }
}

@Keep
@IgnoreExtraProperties
data class WorkoutRoutine(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val focusArea: String = "",
    val durationMinutes: Long = 20L,
    val difficulty: String = FitnessLevel.PRINCIPIANTE.name,
    val caloriesEstimate: Long = 180L,
    val glowHabits: List<String> = emptyList(),
    val exercises: List<Map<String, Any>> = emptyList(),
    val scheduledDays: List<String> = listOf("LUN", "MIE", "VIE"),
    val scheduledTime: String = "07:30",
    val alarmEnabled: Boolean = true,
    val calendarSynced: Boolean = true,
    val calendarEventId: Long = 0L,
    val completedCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedExercises(): List<ExerciseItem> =
        exercises.map { ExerciseItem.fromMap(it) }
}

data class MealItem(
    val mealType: String = "Desayuno",
    val title: String = "",
    val time: String = "08:30",
    val calories: Int = 400,
    val description: String = "",
    val glowBenefit: String = ""
) {
    fun toMap(): Map<String, Any> = mapOf(
        "mealType" to mealType.take(40),
        "title" to title.take(80),
        "time" to time.take(10),
        "calories" to calories.coerceIn(50, 2000),
        "description" to description.take(260),
        "glowBenefit" to glowBenefit.take(160)
    )

    companion object {
        fun fromMap(map: Map<String, Any?>): MealItem = MealItem(
            mealType = (map["mealType"] as? String).orEmpty().ifBlank { "Comida" },
            title = (map["title"] as? String).orEmpty().ifBlank { "Platillo saludable" },
            time = (map["time"] as? String).orEmpty().ifBlank { "12:00" },
            calories = (map["calories"] as? Number)?.toInt()?.coerceIn(50, 2000) ?: 400,
            description = (map["description"] as? String).orEmpty(),
            glowBenefit = (map["glowBenefit"] as? String).orEmpty()
        )
    }
}

@Keep
@IgnoreExtraProperties
data class MealPlan(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val dailyCalories: Long = 1900L,
    val waterTargetLiters: Double = 2.5,
    val glowNutrientsFocus: String = "",
    val meals: List<Map<String, Any>> = emptyList(),
    val scheduledDate: String = "",
    val calendarSynced: Boolean = true,
    val calendarEventId: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedMeals(): List<MealItem> =
        meals.map { MealItem.fromMap(it) }
}

@Keep
@IgnoreExtraProperties
data class LifestyleGoal(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val category: String = GoalCategory.GLOW_UP.name,
    val targetValue: Long = 7L,
    val currentValue: Long = 0L,
    val unit: String = "días",
    val targetDate: String = "",
    val reminderTime: String = "08:00",
    val alarmEnabled: Boolean = true,
    val calendarSynced: Boolean = true,
    val calendarEventId: Long = 0L,
    val completed: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class RoutineAlarm(
    @DocumentId val id: String = "",
    val userId: String = "",
    val label: String = "",
    val alarmType: String = AlarmType.RUTINA.name,
    val hour: Long = 7L,
    val minute: Long = 30L,
    val daysOfWeek: List<Long> = listOf(1L, 3L, 5L),
    val enabled: Boolean = true,
    val linkedRoutineId: String = "",
    val calendarSynced: Boolean = true,
    val calendarEventId: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SyncedCalendarEvent(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val description: String = "",
    val eventType: String = CalendarEventType.RUTINA.name,
    val dateIso: String = "",
    val startTime: String = "08:00",
    val durationMinutes: Long = 30L,
    val completed: Boolean = false,
    val deviceCalendarEventId: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CoachMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val sender: String = "COACH",
    val text: String = "",
    val viaVoiceCall: Boolean = false,
    val actionTag: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
