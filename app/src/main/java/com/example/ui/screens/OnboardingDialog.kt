package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.data.model.FitnessLevel
import com.example.data.model.UserProfile
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileEditorDialog(
    initialProfile: UserProfile?,
    defaultName: String,
    isFirstTimeSetup: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        displayName: String,
        age: Int,
        fitnessLevel: String,
        primaryGoal: String,
        glowFocusList: List<String>,
        generateStarterPlan: Boolean
    ) -> Unit
) {
    var name by remember {
        mutableStateOf(initialProfile?.displayName?.ifBlank { defaultName } ?: defaultName)
    }
    var ageSlider by remember {
        mutableFloatStateOf((initialProfile?.age ?: 22L).toFloat().coerceIn(13f, 85f))
    }
    var selectedLevel by remember {
        mutableStateOf(FitnessLevel.fromRaw(initialProfile?.fitnessLevel ?: FitnessLevel.PRINCIPIANTE.name))
    }
    var primaryGoal by remember {
        mutableStateOf(initialProfile?.primaryGoal ?: "Glow-Up Integral y Tonificación")
    }
    val allFocusOptions = listOf("Ejercicio", "Skincare", "Hidratación", "Postura", "Sueño", "Nutrición", "Cardio", "Fuerza")
    var selectedFocus by remember {
        mutableStateOf(
            initialProfile?.glowFocusList?.toSet() ?: setOf("Ejercicio", "Hidratación", "Skincare", "Postura")
        )
    }
    var autoCreateGoals by remember { mutableStateOf(isFirstTimeSetup) }

    val goalPresets = listOf(
        "Glow-Up Integral y Tonificación",
        "Ganar Músculo y Fuerza",
        "Definición y Energía Diaria",
        "Transformar Hábitos Progresivamente"
    )

    Dialog(onDismissRequest = { if (!isFirstTimeSetup) onDismiss() }) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = if (isFirstTimeSetup) "Configura tu Perfil GlowUp" else "Editar Perfil y Edad",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Usamos tu edad y metas para que la IA ajuste la intensidad, las calorías y tus objetivos progresivos.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Tu nombre") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_name_input")
                )

                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Tu edad",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "${ageSlider.roundToInt()} años",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Slider(
                        value = ageSlider,
                        onValueChange = { ageSlider = it },
                        valueRange = 13f..85f,
                        modifier = Modifier.testTag("profile_age_slider")
                    )
                }

                Text("Nivel físico actual", style = MaterialTheme.typography.titleMedium)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FitnessLevel.entries.forEach { level ->
                        FilterChip(
                            selected = selectedLevel == level,
                            onClick = { selectedLevel = level },
                            label = { Text(level.labelEs) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Text("Meta de transformación", style = MaterialTheme.typography.titleMedium)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    goalPresets.forEach { preset ->
                        FilterChip(
                            selected = primaryGoal == preset,
                            onClick = { primaryGoal = preset },
                            label = { Text(preset) }
                        )
                    }
                }
                OutlinedTextField(
                    value = primaryGoal,
                    onValueChange = { primaryGoal = it },
                    label = { Text("Meta personalizada") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Áreas de enfoque Glow-Up", style = MaterialTheme.typography.titleMedium)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    allFocusOptions.forEach { item ->
                        val active = item in selectedFocus
                        FilterChip(
                            selected = active,
                            onClick = {
                                selectedFocus = if (active && selectedFocus.size > 1) {
                                    selectedFocus - item
                                } else {
                                    selectedFocus + item
                                }
                            },
                            label = { Text(item) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Crear 3 metas IA iniciales", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Sincronizadas automáticamente con tu calendario",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = autoCreateGoals,
                        onCheckedChange = { autoCreateGoals = it }
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (!isFirstTimeSetup) {
                        OutlinedButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                        ) {
                            Text("Cancelar")
                        }
                    }
                    Button(
                        onClick = {
                            onSave(
                                name.ifBlank { "Atleta Glow" },
                                ageSlider.roundToInt(),
                                selectedLevel.name,
                                primaryGoal.ifBlank { "Glow-Up Integral" },
                                selectedFocus.toList(),
                                autoCreateGoals
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("save_profile_button")
                    ) {
                        Text(if (isFirstTimeSetup) "Comenzar GlowUp" else "Guardar cambios")
                    }
                }
            }
        }
    }
}
