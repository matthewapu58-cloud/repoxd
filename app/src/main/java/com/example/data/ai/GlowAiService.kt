package com.example.data.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.data.model.ExerciseItem
import com.example.data.model.FitnessLevel
import com.example.data.model.GoalCategory
import com.example.data.model.LifestyleGoal
import com.example.data.model.MealItem
import com.example.data.model.MealPlan
import com.example.data.model.UserProfile
import com.example.data.model.WorkoutRoutine
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject

private const val TAG = "GlowAiService"
private const val AI_TIMEOUT_MS = 60_000L

class GlowAiService {

    private val routineSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Nombre atractivo de la rutina en español"),
            "focusArea" to Schema.string(description = "Enfoque principal, ej. Cuerpo Completo y Glow"),
            "durationMinutes" to Schema.integer(description = "Duración total en minutos entre 10 y 90"),
            "difficulty" to Schema.enumeration(listOf("PRINCIPIANTE", "INTERMEDIO", "AVANZADO")),
            "caloriesEstimate" to Schema.integer(description = "Calorías estimadas quemadas"),
            "scheduledTime" to Schema.string(description = "Hora sugerida en formato HH:mm como 07:30"),
            "glowHabits" to Schema.array(
                items = Schema.string(),
                description = "2 a 4 hábitos glow-up post entreno como hidratación, postura o skincare"
            ),
            "exercises" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "name" to Schema.string(),
                        "sets" to Schema.integer(),
                        "repsOrSeconds" to Schema.string(),
                        "durationSec" to Schema.integer(),
                        "restSec" to Schema.integer(),
                        "instruction" to Schema.string()
                    )
                ),
                description = "4 a 8 ejercicios secuenciales"
            )
        )
    )

    private val mealPlanSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Título del plan nutricional en español"),
            "dailyCalories" to Schema.integer(description = "Calorías diarias recomendadas según edad y meta"),
            "waterTargetLiters" to Schema.double(description = "Meta de agua diaria en litros, ej 2.5"),
            "glowNutrientsFocus" to Schema.string(description = "Nutrientes clave para piel, cabello y energía"),
            "meals" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "mealType" to Schema.string(description = "Desayuno, Almuerzo, Merienda o Cena"),
                        "title" to Schema.string(),
                        "time" to Schema.string(description = "Hora HH:mm"),
                        "calories" to Schema.integer(),
                        "description" to Schema.string(),
                        "glowBenefit" to Schema.string()
                    )
                ),
                description = "4 comidas completas del día"
            )
        )
    )

    private val starterGoalsSchema = Schema.obj(
        properties = mapOf(
            "goals" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "title" to Schema.string(),
                        "category" to Schema.enumeration(listOf("EJERCICIO", "GLOW_UP", "NUTRICION", "HABITO")),
                        "targetValue" to Schema.integer(),
                        "unit" to Schema.string(),
                        "reminderTime" to Schema.string(description = "Hora HH:mm")
                    )
                ),
                description = "Exactamente 3 metas progresivas"
            )
        )
    )

    private val routineModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = routineSchema
            }
        )
    }

    private val mealPlanModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = mealPlanSchema
            }
        )
    }

    private val goalsModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = starterGoalsSchema
            }
        )
    }

    private val coachModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            systemInstruction = content {
                text(
                    """
                    Eres Aura, el coach personal de GlowFit en Android. Hablas en español natural, cálido, motivador y directo.
                    Ayudas al usuario con:
                    - Rutinas de ejercicio adaptadas a su edad y nivel físico.
                    - Hábitos de Glow-Up (hidratación, skincare, postura, descanso, confianza).
                    - Dietas y nutrición saludable sin extremos.
                    - Metas progresivas, alarmas para empezar y organización con su calendario.
                    Reglas de respuesta:
                    - Personaliza siempre tomando en cuenta la edad, nivel, metas y agenda del usuario.
                    - Si el usuario está en una llamada de voz, responde de forma breve (2 a 4 oraciones claras, sin markdown, asteriscos ni emojis excesivos) para que suene fluido al leerse en voz alta.
                    - En chat escrito, usa listas limpias y consejos accionables.
                    """.trimIndent()
                )
            }
        )
    }

    suspend fun generatePersonalizedRoutine(
        profile: UserProfile?,
        focusRequest: String,
        durationMinutes: Int,
        scheduledTime: String,
        scheduledDays: List<String>
    ): WorkoutRoutine {
        val age = profile?.age ?: 22L
        val level = profile?.fitnessLevel ?: FitnessLevel.PRINCIPIANTE.name
        val goal = profile?.primaryGoal ?: "Glow-Up Integral"
        val glowFocus = profile?.glowFocusList?.joinToString(", ").orEmpty().ifBlank { "Ejercicio, Hidratación, Postura" }

        val prompt = """
            Diseña una rutina personalizada de ejercicio y glow-up en español para:
            - Edad: $age años
            - Nivel físico: $level
            - Meta principal: $goal
            - Áreas glow-up: $glowFocus
            - Solicitud específica: $focusRequest
            - Duración objetivo: $durationMinutes minutos
            - Hora planeada: $scheduledTime
            Incluye ejercicios seguros para su edad, con durationSec (20 a 60 seg) y restSec (10 a 30 seg), más hábitos glow-up posteriores.
        """.trimIndent()

        val response = try {
            withTimeout(AI_TIMEOUT_MS) { routineModel.generateContent(prompt) }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Timeout generating routine", e)
            throw IllegalStateException("La IA tardó demasiado en crear tu rutina. Inténtalo de nuevo.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed generating routine", e)
            throw IllegalStateException(e.localizedMessage ?: "No se pudo generar la rutina con IA.")
        }

        val jsonText = response.text ?: throw IllegalStateException("Respuesta vacía del modelo.")
        val json = JSONObject(jsonText)
        val exArray = json.optJSONArray("exercises") ?: JSONArray()
        val exercises = (0 until exArray.length()).map { idx ->
            val item = exArray.getJSONObject(idx)
            ExerciseItem(
                name = item.optString("name", "Ejercicio ${idx + 1}"),
                sets = item.optInt("sets", 3).coerceIn(1, 10),
                repsOrSeconds = item.optString("repsOrSeconds", "40 seg"),
                durationSec = item.optInt("durationSec", 40).coerceIn(15, 180),
                restSec = item.optInt("restSec", 15).coerceIn(5, 60),
                instruction = item.optString("instruction", "Mantén control y buena postura.")
            ).toMap()
        }
        val habitsArray = json.optJSONArray("glowHabits") ?: JSONArray()
        val habits = (0 until habitsArray.length()).map { habitsArray.getString(it).take(80) }.take(6)

        return WorkoutRoutine(
            title = json.optString("title", "Rutina GlowFit"),
            focusArea = json.optString("focusArea", focusRequest.ifBlank { "Cuerpo Completo" }),
            durationMinutes = json.optLong("durationMinutes", durationMinutes.toLong()).coerceIn(5L, 180L),
            difficulty = FitnessLevel.fromRaw(json.optString("difficulty", level)).name,
            caloriesEstimate = json.optLong("caloriesEstimate", 200L).coerceIn(10L, 2000L),
            glowHabits = habits,
            exercises = exercises,
            scheduledDays = scheduledDays.ifEmpty { listOf("LUN", "MIE", "VIE") },
            scheduledTime = scheduledTime.ifBlank { json.optString("scheduledTime", "07:30") },
            alarmEnabled = true,
            calendarSynced = true
        )
    }

    suspend fun generatePersonalizedMealPlan(
        profile: UserProfile?,
        dietPreference: String,
        scheduledDateIso: String
    ): MealPlan {
        val age = profile?.age ?: 22L
        val level = profile?.fitnessLevel ?: FitnessLevel.PRINCIPIANTE.name
        val goal = profile?.primaryGoal ?: "Glow-Up Integral"

        val prompt = """
            Diseña un plan de dieta diaria Glow-Up saludable y realista en español para:
            - Edad: $age años
            - Nivel de actividad: $level
            - Meta: $goal
            - Preferencia o petición: $dietPreference
            Incluye exactamente 4 comidas (Desayuno, Almuerzo, Merienda, Cena) con horarios, calorías aproximadas, descripción apetitosa y su beneficio Glow-Up (piel, energía, recuperación muscular).
        """.trimIndent()

        val response = try {
            withTimeout(AI_TIMEOUT_MS) { mealPlanModel.generateContent(prompt) }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Timeout generating meal plan", e)
            throw IllegalStateException("La IA tardó demasiado en crear tu dieta. Inténtalo de nuevo.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed generating meal plan", e)
            throw IllegalStateException(e.localizedMessage ?: "No se pudo generar la dieta con IA.")
        }

        val jsonText = response.text ?: throw IllegalStateException("Respuesta vacía del modelo.")
        val json = JSONObject(jsonText)
        val mealsArray = json.optJSONArray("meals") ?: JSONArray()
        val meals = (0 until mealsArray.length()).map { idx ->
            val m = mealsArray.getJSONObject(idx)
            MealItem(
                mealType = m.optString("mealType", "Comida"),
                title = m.optString("title", "Menú saludable"),
                time = m.optString("time", "12:00"),
                calories = m.optInt("calories", 450).coerceIn(80, 1800),
                description = m.optString("description", "Ingredientes frescos balanceados."),
                glowBenefit = m.optString("glowBenefit", "Aporta energía y antioxidantes.")
            ).toMap()
        }

        return MealPlan(
            title = json.optString("title", "Dieta GlowUp Personalizada"),
            dailyCalories = json.optLong("dailyCalories", 1900L).coerceIn(1000L, 5000L),
            waterTargetLiters = json.optDouble("waterTargetLiters", 2.5).coerceIn(1.0, 6.0),
            glowNutrientsFocus = json.optString("glowNutrientsFocus", "Antioxidantes, proteína magra y omega-3"),
            meals = meals,
            scheduledDate = scheduledDateIso,
            calendarSynced = true
        )
    }

    suspend fun generateStarterGoals(
        profile: UserProfile,
        targetDateIso: String
    ): List<LifestyleGoal> {
        val prompt = """
            Genera exactamente 3 metas progresivas de transformación de estilo de vida para alguien de ${profile.age} años, nivel ${profile.fitnessLevel}, con meta principal "${profile.primaryGoal}" y áreas glow-up: ${profile.glowFocusList.joinToString(", ")}.
        """.trimIndent()

        val response = try {
            withTimeout(AI_TIMEOUT_MS) { goalsModel.generateContent(prompt) }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Timeout generating goals", e)
            throw IllegalStateException("Tiempo de espera agotado al crear metas.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed generating starter goals", e)
            throw IllegalStateException(e.localizedMessage ?: "No se pudieron crear metas con IA.")
        }

        val jsonText = response.text ?: throw IllegalStateException("Respuesta vacía del modelo.")
        val json = JSONObject(jsonText)
        val array = json.optJSONArray("goals") ?: JSONArray()
        return (0 until array.length()).map { idx ->
            val g = array.getJSONObject(idx)
            LifestyleGoal(
                title = g.optString("title", "Meta Glow ${idx + 1}"),
                category = GoalCategory.fromRaw(g.optString("category", "GLOW_UP")).name,
                targetValue = g.optLong("targetValue", 7L).coerceIn(1L, 100L),
                currentValue = 0L,
                unit = g.optString("unit", "días"),
                targetDate = targetDateIso,
                reminderTime = g.optString("reminderTime", "08:00"),
                alarmEnabled = true,
                calendarSynced = true,
                completed = false
            )
        }
    }

    fun streamCoachChat(
        userMessage: String,
        contextSummary: String,
        attachedImage: Bitmap? = null
    ): Flow<String> = flow {
        val fullPrompt = """
            [Contexto actual del usuario en GlowFit]
            $contextSummary

            [Mensaje del usuario]
            $userMessage
        """.trimIndent()

        val inputContent = content {
            if (attachedImage != null) {
                image(attachedImage)
            }
            text(fullPrompt)
        }

        val builder = StringBuilder()
        try {
            withTimeout(AI_TIMEOUT_MS) {
                coachModel.generateContentStream(inputContent).collect { chunk ->
                    val chunkText = chunk.text.orEmpty()
                    if (chunkText.isNotEmpty()) {
                        builder.append(chunkText)
                        emit(builder.toString())
                    }
                }
            }
            if (builder.isBlank()) {
                throw IllegalStateException("El coach no devolvió texto.")
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Coach chat timed out", e)
            throw IllegalStateException("La respuesta tardó demasiado. Reintenta por favor.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Coach chat stream error", e)
            throw IllegalStateException(e.localizedMessage ?: "Error al conectar con el Coach IA.")
        }
    }

    suspend fun generateVoiceCallReply(
        spokenText: String,
        contextSummary: String
    ): String {
        val prompt = """
            [MODO LLAMADA DE VOZ EN VIVO - responde en 2 o 3 oraciones naturales en español sin usar símbolos markdown, asteriscos ni viñetas]
            [Contexto del usuario]
            $contextSummary

            [Usuario dijo por voz]
            $spokenText
        """.trimIndent()

        return try {
            val response = withTimeout(AI_TIMEOUT_MS) { coachModel.generateContent(prompt) }
            response.text?.trim()?.replace("*", "")?.takeIf { it.isNotBlank() }
                ?: "Te escucho perfecto. Vamos a enfocarnos en tu siguiente paso hoy."
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Voice call reply timed out", e)
            throw IllegalStateException("La llamada tuvo un retraso de red. Intenta hablar de nuevo.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Voice call reply failed", e)
            throw IllegalStateException(e.localizedMessage ?: "Error de audio con el Coach IA.")
        }
    }
}
