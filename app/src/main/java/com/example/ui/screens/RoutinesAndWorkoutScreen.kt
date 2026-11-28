package com.example.ui.screens

import android.speech.tts.TextToSpeech
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.model.UserProfile
import com.example.data.model.WorkoutRoutine
import com.example.ui.viewmodel.ActiveWorkoutState
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RoutinesScreen(
    profile: UserProfile?,
    routines: List<WorkoutRoutine>,
    isGenerating: Boolean,
    errorMessage: String?,
    onGenerateRoutine: (focus: String, durationMin: Int, time: String, days: List<String>, syncAll: Boolean) -> Unit,
    onStartWorkout: (WorkoutRoutine) -> Unit,
    onToggleSync: (WorkoutRoutine, Boolean) -> Unit,
    onDeleteRoutine: (String) -> Unit
) {
    var focusInput by remember { mutableStateOf("Cuerpo completo, postura y energía GlowUp") }
    var selectedDuration by remember { mutableIntStateOf(20) }
    var scheduledTime by remember { mutableStateOf("07:30") }
    var syncAlarmAndCalendar by remember { mutableStateOf(true) }
    val allDays = listOf("LUN", "MAR", "MIE", "JUE", "VIE", "SAB", "DOM")
    var selectedDays by remember { mutableStateOf(setOf("LUN", "MIE", "VIE")) }

    val focusPresets = listOf(
        "Cuerpo completo y GlowUp",
        "Glúteos, abdomen y postura",
        "Cardio quemagrasa sin impacto",
        "Fuerza y tonificación en casa"
    )

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Text("Rutinas & Ejercicio Integrado", style = MaterialTheme.typography.headlineLarge)
                Text(
                    "Adaptadas a tus ${profile?.age ?: 22} años y sincronizadas con tus alarmas y calendario.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // AI Routine Generator Card
            item {
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text("Generador de Rutina IA", style = MaterialTheme.typography.titleLarge)
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            focusPresets.forEach { preset ->
                                FilterChip(
                                    selected = focusInput == preset,
                                    onClick = { focusInput = preset },
                                    label = { Text(preset) }
                                )
                            }
                        }

                        OutlinedTextField(
                            value = focusInput,
                            onValueChange = { focusInput = it },
                            label = { Text("¿Qué quieres trabajar hoy?") },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("routine_focus_input")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            listOf(15, 25, 40).forEach { mins ->
                                FilterChip(
                                    selected = selectedDuration == mins,
                                    onClick = { selectedDuration = mins },
                                    label = { Text("$mins min") },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            OutlinedTextField(
                                value = scheduledTime,
                                onValueChange = { scheduledTime = it.take(5) },
                                label = { Text("Hora") },
                                singleLine = true,
                                modifier = Modifier.weight(1.1f)
                            )
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            allDays.forEach { day ->
                                val active = day in selectedDays
                                FilterChip(
                                    selected = active,
                                    onClick = {
                                        selectedDays = if (active && selectedDays.size > 1) {
                                            selectedDays - day
                                        } else {
                                            selectedDays + day
                                        }
                                    },
                                    label = { Text(day) }
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Crear alarma y agendar en calendario",
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f)
                            )
                            Switch(
                                checked = syncAlarmAndCalendar,
                                onCheckedChange = { syncAlarmAndCalendar = it }
                            )
                        }

                        AnimatedVisibility(visible = errorMessage != null) {
                            Text(
                                text = errorMessage.orEmpty(),
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }

                        Button(
                            onClick = {
                                onGenerateRoutine(
                                    focusInput,
                                    selectedDuration,
                                    scheduledTime,
                                    selectedDays.toList(),
                                    syncAlarmAndCalendar
                                )
                            },
                            enabled = !isGenerating,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 50.dp)
                                .testTag("generate_routine_button")
                        ) {
                            if (isGenerating) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.size(10.dp))
                                Text("Diseñando tu rutina...")
                            } else {
                                Icon(Icons.Filled.AutoAwesome, contentDescription = null)
                                Spacer(modifier = Modifier.size(8.dp))
                                Text("Generar Rutina Personalizada")
                            }
                        }
                    }
                }
            }

            item {
                Text("Mis Rutinas (${routines.size})", style = MaterialTheme.typography.titleLarge)
            }

            if (routines.isEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Genera tu primera rutina arriba para entrenar aquí dentro con temporizador, voz guía y alarmas automáticas.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(18.dp)
                        )
                    }
                }
            } else {
                items(routines, key = { it.id }) { routine ->
                    RoutineCard(
                        routine = routine,
                        onStart = { onStartWorkout(routine) },
                        onToggleSync = { onToggleSync(routine, it) },
                        onDelete = { onDeleteRoutine(routine.id) }
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun RoutineCard(
    routine: WorkoutRoutine,
    onStart: () -> Unit,
    onToggleSync: (Boolean) -> Unit,
    onDelete: () -> Unit
) {
    val exercises = routine.parsedExercises()
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("routine_card_${routine.id}")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(routine.title, style = MaterialTheme.typography.titleLarge)
                    Text(
                        "${routine.durationMinutes} min · ~${routine.caloriesEstimate} kcal · ${routine.focusArea}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = "Eliminar rutina",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Exercise preview
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                exercises.take(4).forEachIndexed { index, ex ->
                    Text(
                        text = "${index + 1}. ${ex.name} · ${ex.sets}x ${ex.repsOrSeconds}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                if (exercises.size > 4) {
                    Text(
                        text = "+${exercises.size - 4} ejercicios más",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            if (routine.glowHabits.isNotEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            "Hábitos Glow-Up incluidos:",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.secondary
                        )
                        Text(
                            routine.glowHabits.joinToString(" · "),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Alarm,
                        contentDescription = null,
                        tint = if (routine.alarmEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Icon(
                        imageVector = Icons.Filled.CalendarMonth,
                        contentDescription = null,
                        tint = if (routine.calendarSynced) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "${routine.scheduledTime} · ${routine.scheduledDays.joinToString(",")}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = routine.alarmEnabled && routine.calendarSynced,
                    onCheckedChange = onToggleSync
                )
            }

            Button(
                onClick = onStart,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("start_workout_${routine.id}")
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null)
                Spacer(modifier = Modifier.size(6.dp))
                Text("Entrenar Ahora (${routine.completedCount} completadas)")
            }
        }
    }
}

@Composable
fun WorkoutPlayerOverlay(
    state: ActiveWorkoutState,
    onTogglePause: () -> Unit,
    onSkip: () -> Unit,
    onClose: () -> Unit
) {
    BackHandler(onBack = onClose)

    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    var voiceEnabled by remember { mutableStateOf(true) }
    var ttsReady by remember { mutableStateOf(false) }

    val tts = remember {
        var instance: TextToSpeech? = null
        instance = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                instance?.language = Locale("es", "ES")
                ttsReady = true
            }
        }
        instance
    }

    DisposableEffect(Unit) {
        onDispose {
            tts.stop()
            tts.shutdown()
        }
    }

    LaunchedEffect(state.currentIndex, state.isResting, state.isCompleted, voiceEnabled, ttsReady) {
        if (!voiceEnabled || !ttsReady) return@LaunchedEffect
        val message = when {
            state.isCompleted -> "¡Felicidades! Completaste tu rutina ${state.routine.title}. Excelente trabajo."
            state.isResting -> "Descansa ${state.secondsRemaining} segundos. Prepárate para ${state.nextExercise?.name ?: "terminar"}."
            else -> {
                val ex = state.currentExercise
                if (ex != null) "Ahora: ${ex.name}. ${ex.instruction}" else ""
            }
        }
        if (message.isNotBlank()) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            tts.speak(message, TextToSpeech.QUEUE_FLUSH, null, "workout_cue")
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                            MaterialTheme.colorScheme.background
                        )
                    )
                )
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 560.dp)
                    .fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Top Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onClose, modifier = Modifier.testTag("close_workout_button")) {
                        Icon(Icons.Filled.Close, contentDescription = "Salir del entrenamiento")
                    }
                    Text(
                        text = state.routine.title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1
                    )
                    IconButton(onClick = { voiceEnabled = !voiceEnabled }) {
                        Icon(
                            imageVector = if (voiceEnabled) Icons.Filled.VolumeUp else Icons.Filled.VolumeOff,
                            contentDescription = "Alternar guía por voz"
                        )
                    }
                }

                if (state.isCompleted) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(110.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.secondaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(64.dp)
                            )
                        }
                        Text("¡Rutina Completada!", style = MaterialTheme.typography.displayLarge, textAlign = TextAlign.Center)
                        Text(
                            "+50 XP sumados a tu progreso y racha actualizada. No olvides hidratarte y seguir con tu Glow-Up.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Button(
                            onClick = onClose,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .testTag("finish_workout_done_button")
                        ) {
                            Text("Volver al Panel")
                        }
                    }
                } else {
                    val ex = state.currentExercise
                    val totalExercises = state.exercises.size.coerceAtLeast(1)
                    val progress = (state.currentIndex + 1).toFloat() / totalExercises.toFloat()

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp)),
                            color = if (state.isResting) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
                        )

                        Text(
                            text = if (state.isResting) "DESCANSO ACTIVO" else "EJERCICIO ${state.currentIndex + 1} DE $totalExercises",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (state.isResting) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
                        )

                        Text(
                            text = if (state.isResting) "Siguiente: ${state.nextExercise?.name ?: "Final"}" else (ex?.name ?: ""),
                            style = MaterialTheme.typography.headlineLarge,
                            textAlign = TextAlign.Center
                        )

                        Box(
                            modifier = Modifier
                                .size(210.dp)
                                .clip(CircleShape)
                                .background(
                                    if (state.isResting) MaterialTheme.colorScheme.secondaryContainer
                                    else MaterialTheme.colorScheme.primaryContainer
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "${state.secondsRemaining}s",
                                    style = MaterialTheme.typography.displayLarge,
                                    color = if (state.isResting) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = if (state.isResting) "Respira profundo" else "${ex?.sets ?: 3} series · ${ex?.repsOrSeconds ?: ""}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        if (!state.isResting && ex != null) {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = ex.instruction,
                                    style = MaterialTheme.typography.bodyLarge,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Button(
                            onClick = onTogglePause,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 54.dp)
                                .testTag("workout_pause_button")
                        ) {
                            Icon(
                                imageVector = if (state.isPaused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                                contentDescription = null
                            )
                            Spacer(modifier = Modifier.size(8.dp))
                            Text(if (state.isPaused) "Reanudar" else "Pausar")
                        }
                        OutlinedButton(
                            onClick = onSkip,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 54.dp)
                                .testTag("workout_skip_button")
                        ) {
                            Icon(Icons.Filled.SkipNext, contentDescription = null)
                            Spacer(modifier = Modifier.size(6.dp))
                            Text("Siguiente")
                        }
                    }
                }
            }
        }
    }
}
