package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class RoutineAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val label = intent.getStringExtra(EXTRA_ALARM_LABEL) ?: "¡Es hora de tu rutina GlowFit!"
        val alarmType = intent.getStringExtra(EXTRA_ALARM_TYPE) ?: "RUTINA"
        val routineId = intent.getStringExtra(EXTRA_ROUTINE_ID).orEmpty()
        val alarmId = intent.getStringExtra(EXTRA_ALARM_ID).orEmpty()

        val title = when (alarmType) {
            "DIETA" -> "Recordatorio de Nutrición"
            "HIDRATACION" -> "Hora de Hidratarte"
            "META" -> "Impulso para tu Meta"
            else -> "¡Hora de Empezar tu Rutina!"
        }
        AlarmAndNotificationHelper.showAlarmNotification(
            context = context,
            title = title,
            body = label,
            routineId = routineId,
            notificationId = alarmId.hashCode().let { if (it == 0) 9001 else it }
        )
    }

    companion object {
        const val EXTRA_ALARM_ID = "extra_alarm_id"
        const val EXTRA_ALARM_LABEL = "extra_alarm_label"
        const val EXTRA_ALARM_TYPE = "extra_alarm_type"
        const val EXTRA_ROUTINE_ID = "extra_routine_id"
    }
}
