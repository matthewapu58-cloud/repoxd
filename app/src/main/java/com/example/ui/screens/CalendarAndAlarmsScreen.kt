package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.calendar.DeviceCalendarEvent
import com.example.calendar.DeviceCalendarSyncManager
import com.example.data.model.AlarmType
import com.example.data.model.CalendarEventType
import com.example.data.model.GoalCategory
import com.example.data.model.LifestyleGoal
import com.example.data.model.RoutineAlarm
import com.example.data.model.SyncedCalendarEvent
import com.example.notifications.AlarmAndNotificationHelper

@Composable
fun CalendarAndAlarmsScreen(
    calendarEvents: List<SyncedCalendarEvent>,
    deviceCalendarEvents: List<DeviceCalendarEvent>,
    alarms: List<RoutineAlarm>,
    goals: List<LifestyleGoal>,
    onRefreshDeviceCalendar: () -> Unit,
    onCreateEvent: (title: String, desc: String, type: String, dateIso: String, time: String, durationMin: Long) -> Unit,
    onToggleEventCompleted: (SyncedCalendarEvent) -> Unit,
    onDeleteEvent: (String) -> Unit,
    onCreateAlarm: (label: String, type: String, hour: Int, minute: Int) -> Unit,
    onToggleAlarm: (RoutineAlarm, Boolean) -> Unit,
    onDeleteAlarm: (String) -> Unit,
    onCreateGoal: (title: String, category: String, target: Long, unit: String, targetDate: String, reminderTime: String) -> Unit,
    onIncrementGoal: (LifestyleGoal) -> Unit,
    onDeleteGoal: (String) -> Unit
) {
    val context = LocalContext.current
    val next7Days = remember { DeviceCalendarSyncManager.nextDaysIso(7) }
    var selectedDate by remember { mutableStateOf(next7Days.first()) }
    var hasCalendarPerms by remember { mutableStateOf(DeviceCalendarSyncManager.hasCalendarPermissions(context)) }
    var hasNotifPerm by remember { mutableStateOf(AlarmAndNotificationHelper.hasNotificationPermission(context)) }

    var showNewAlarmDialog by remember { mutableStateOf(false) }
    var showNewGoalDialog by remember { mutableStateOf(false) }
    var showNewEventDialog by remember { mutableStateOf(false) }

    val calendarPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        hasCalendarPerms = results[Manifest.permission.READ_CALENDAR] == true &&
            results[Manifest.permission.WRITE_CALENDAR] == true
        if (hasCalendarPerms) {
            onRefreshDeviceCalendar()
        }
    }

    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPerm = granted
    }

    val filteredGlowEvents = remember(calendarEvents, selectedDate) {
        calendarEvents.filter { it.dateIso == selectedDate }.sortedBy { it.startTime }
    }
    val filteredDeviceEvents = remember(deviceCalendarEvents, selectedDate) {
        deviceCalendarEvents.filter { it.dateIso == selectedDate }
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Text("Agenda, Alarmas y Metas", style = MaterialTheme.typography.headlineLarge)
                Text(
                    "Todo sincronizado entre GlowFit, tu calendario del dispositivo y tus alarmas.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Sync Status Card
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Filled.CalendarMonth, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                                Column {
                                    Text(
                                        text = if (hasCalendarPerms) "Calendario del dispositivo conectado" else "Conectar con tu Calendario",
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Text(
                                        text = if (hasCalendarPerms) "${deviceCalendarEvents.size} eventos leídos en los próximos 7 días"
                                        else "Permite sincronizar rutinas, dietas y metas automáticamente.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (hasCalendarPerms) {
                                IconButton(
                                    onClick = onRefreshDeviceCalendar,
                                    modifier = Modifier.testTag("refresh_device_calendar_button")
                                ) {
                                    Icon(Icons.Filled.Sync, contentDescription = "Sincronizar calendario")
                                }
                            } else {
                                Button(
                                    onClick = {
                                        calendarPermLauncher.launch(
                                            arrayOf(
                                                Manifest.permission.READ_CALENDAR,
                                                Manifest.permission.WRITE_CALENDAR
                                            )
                                        )
                                    },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("grant_calendar_permission_button")
                                ) {
                                    Text("Sincronizar")
                                }
                            }
                        }

                        if (!hasNotifPerm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            OutlinedButton(
                                onClick = { notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("grant_notif_permission_button")
                            ) {
                                Icon(Icons.Filled.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.size(8.dp))
                                Text("Activar notificaciones de progreso y alarmas")
                            }
                        }
                    }
                }
            }

            // 7-Day Date Strip
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(next7Days) { iso ->
                        FilterChip(
                            selected = selectedDate == iso,
                            onClick = { selectedDate = iso },
                            label = {
                                val label = if (iso == next7Days.first()) "Hoy (${iso.takeLast(5)})" else iso.takeLast(5)
                                Text(label)
                            }
                        )
                    }
                }
            }

            // Calendar Events for Selected Day
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Eventos del $selectedDate", style = MaterialTheme.typography.titleLarge)
                    OutlinedButton(
                        onClick = { showNewEventDialog = true },
                        modifier = Modifier
                            .heightIn(min = 44.dp)
                            .testTag("add_calendar_event_button")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.size(4.dp))
                        Text("Evento")
                    }
                }
            }

            if (filteredGlowEvents.isEmpty() && filteredDeviceEvents.isEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            "No hay eventos programados para esta fecha. Tus rutinas, dietas y metas sincronizadas aparecerán aquí.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(filteredGlowEvents, key = { "glow_${it.id}" }) { event ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            IconButton(onClick = { onToggleEventCompleted(event) }) {
                                Icon(
                                    imageVector = if (event.completed) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                                    contentDescription = "Marcar completado",
                                    tint = if (event.completed) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(event.title, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "${event.startTime} (${event.durationMinutes} min) · ${CalendarEventType.fromRaw(event.eventType).labelEs}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (event.description.isNotBlank()) {
                                    Text(
                                        event.description,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            IconButton(
                                onClick = {
                                    DeviceCalendarSyncManager.launchCalendarInsertIntent(
                                        context = context,
                                        title = event.title,
                                        description = event.description,
                                        dateIso = event.dateIso,
                                        startTime = event.startTime,
                                        durationMinutes = event.durationMinutes
                                    )
                                }
                            ) {
                                Icon(Icons.Filled.CalendarMonth, contentDescription = "Abrir en calendario", tint = MaterialTheme.colorScheme.secondary)
                            }
                            IconButton(onClick = { onDeleteEvent(event.id) }) {
                                Icon(Icons.Filled.DeleteOutline, contentDescription = "Eliminar evento")
                            }
                        }
                    }
                }

                items(filteredDeviceEvents, key = { "dev_${it.id}_${it.startMillis}" }) { devEvent ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(Icons.Filled.CalendarMonth, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(devEvent.title, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "${devEvent.startTime} · Desde tu calendario Android",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // Alarms Section
            item {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Alarmas para Rutina y Empezar", style = MaterialTheme.typography.titleLarge)
                    OutlinedButton(
                        onClick = { showNewAlarmDialog = true },
                        modifier = Modifier
                            .heightIn(min = 44.dp)
                            .testTag("add_alarm_button")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.size(4.dp))
                        Text("Alarma")
                    }
                }
            }

            if (alarms.isEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            "Programa una alarma para empezar tu rutina, hidratarte o preparar tus comidas.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(alarms, key = { it.id }) { alarm ->
                    val timeLabel = String.format("%02d:%02d", alarm.hour, alarm.minute)
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Alarm,
                                contentDescription = null,
                                tint = if (alarm.enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(timeLabel, style = MaterialTheme.typography.headlineMedium)
                                Text(
                                    "${alarm.label} · ${AlarmType.fromRaw(alarm.alarmType).labelEs}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            TextButton(
                                onClick = {
                                    AlarmAndNotificationHelper.launchSystemClockAlarm(
                                        context,
                                        alarm.hour.toInt(),
                                        alarm.minute.toInt(),
                                        alarm.label
                                    )
                                }
                            ) {
                                Text("Reloj")
                            }
                            Switch(
                                checked = alarm.enabled,
                                onCheckedChange = { onToggleAlarm(alarm, it) }
                            )
                            IconButton(onClick = { onDeleteAlarm(alarm.id) }) {
                                Icon(Icons.Filled.DeleteOutline, contentDescription = "Eliminar alarma")
                            }
                        }
                    }
                }
            }

            // Goals Management Section
            item {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Metas Progresivas", style = MaterialTheme.typography.titleLarge)
                    OutlinedButton(
                        onClick = { showNewGoalDialog = true },
                        modifier = Modifier
                            .heightIn(min = 44.dp)
                            .testTag("add_goal_button")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.size(4.dp))
                        Text("Meta")
                    }
                }
            }

            items(goals, key = { "goal_${it.id}" }) { goal ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        GoalProgressCard(goal = goal, onIncrement = { onIncrementGoal(goal) })
                    }
                    IconButton(onClick = { onDeleteGoal(goal.id) }) {
                        Icon(Icons.Filled.DeleteOutline, contentDescription = "Eliminar meta")
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }

    if (showNewAlarmDialog) {
        NewAlarmDialog(
            onDismiss = { showNewAlarmDialog = false },
            onConfirm = { label, type, hour, minute ->
                showNewAlarmDialog = false
                onCreateAlarm(label, type, hour, minute)
            }
        )
    }

    if (showNewGoalDialog) {
        NewGoalDialog(
            defaultDate = next7Days.last(),
            onDismiss = { showNewGoalDialog = false },
            onConfirm = { title, cat, target, unit, date, time ->
                showNewGoalDialog = false
                onCreateGoal(title, cat, target, unit, date, time)
            }
        )
    }

    if (showNewEventDialog) {
        NewCalendarEventDialog(
            defaultDate = selectedDate,
            onDismiss = { showNewEventDialog = false },
            onConfirm = { title, desc, type, time, duration ->
                showNewEventDialog = false
                onCreateEvent(title, desc, type, selectedDate, time, duration)
            }
        )
    }
}

@Composable
private fun NewAlarmDialog(
    onDismiss: () -> Unit,
    onConfirm: (label: String, type: String, hour: Int, minute: Int) -> Unit
) {
    var label by remember { mutableStateOf("¡Hora de empezar tu rutina GlowFit!") }
    var selectedType by remember { mutableStateOf(AlarmType.RUTINA) }
    var hour by remember { mutableIntStateOf(7) }
    var minute by remember { mutableIntStateOf(30) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nueva Alarma GlowFit") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Recordatorio") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = hour.toString(),
                        onValueChange = { hour = (it.toIntOrNull() ?: 7).coerceIn(0, 23) },
                        label = { Text("Hora (0-23)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = minute.toString(),
                        onValueChange = { minute = (it.toIntOrNull() ?: 0).coerceIn(0, 59) },
                        label = { Text("Minuto (0-59)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(AlarmType.entries) { type ->
                        FilterChip(
                            selected = selectedType == type,
                            onClick = { selectedType = type },
                            label = { Text(type.labelEs) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(label.ifBlank { "Alarma GlowFit" }, selectedType.name, hour, minute) },
                modifier = Modifier.testTag("confirm_new_alarm_button")
            ) {
                Text("Activar y Agendar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

@Composable
private fun NewGoalDialog(
    defaultDate: String,
    onDismiss: () -> Unit,
    onConfirm: (title: String, category: String, target: Long, unit: String, date: String, time: String) -> Unit
) {
    var title by remember { mutableStateOf("Entrenar 5 días esta semana") }
    var category by remember { mutableStateOf(GoalCategory.EJERCICIO) }
    var target by remember { mutableStateOf("5") }
    var unit by remember { mutableStateOf("sesiones") }
    var reminderTime by remember { mutableStateOf("08:00") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nueva Meta Progresiva") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Meta") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(GoalCategory.entries) { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat.labelEs) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = target,
                        onValueChange = { target = it },
                        label = { Text("Meta numérica") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = unit,
                        onValueChange = { unit = it },
                        label = { Text("Unidad") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = reminderTime,
                    onValueChange = { reminderTime = it.take(5) },
                    label = { Text("Alarma diaria (HH:mm)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val t = (target.toLongOrNull() ?: 5L).coerceIn(1L, 1000L)
                    onConfirm(title.ifBlank { "Meta Glow" }, category.name, t, unit.ifBlank { "días" }, defaultDate, reminderTime)
                },
                modifier = Modifier.testTag("confirm_new_goal_button")
            ) {
                Text("Crear Meta")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

@Composable
private fun NewCalendarEventDialog(
    defaultDate: String,
    onDismiss: () -> Unit,
    onConfirm: (title: String, desc: String, type: String, time: String, duration: Long) -> Unit
) {
    var title by remember { mutableStateOf("Sesión GlowUp") }
    var desc by remember { mutableStateOf("Bloque reservado en mi agenda") }
    var time by remember { mutableStateOf("18:00") }
    var duration by remember { mutableStateOf("30") }
    var eventType by remember { mutableStateOf(CalendarEventType.RUTINA) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Agendar en $defaultDate") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Título") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = desc,
                    onValueChange = { desc = it },
                    label = { Text("Descripción") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(CalendarEventType.entries) { type ->
                        FilterChip(
                            selected = eventType == type,
                            onClick = { eventType = type },
                            label = { Text(type.labelEs) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = time,
                        onValueChange = { time = it.take(5) },
                        label = { Text("Hora (HH:mm)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = duration,
                        onValueChange = { duration = it },
                        label = { Text("Minutos") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val dur = (duration.toLongOrNull() ?: 30L).coerceIn(5L, 240L)
                    onConfirm(title.ifBlank { "Evento GlowFit" }, desc, eventType.name, time, dur)
                },
                modifier = Modifier.testTag("confirm_new_event_button")
            ) {
                Text("Guardar y Sincronizar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}
