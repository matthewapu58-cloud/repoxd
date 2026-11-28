package com.example.calendar

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.CalendarContract
import android.util.Log
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

data class DeviceCalendarEvent(
    val id: Long,
    val title: String,
    val startMillis: Long,
    val endMillis: Long,
    val dateIso: String,
    val startTime: String
)

object DeviceCalendarSyncManager {
    private const val TAG = "DeviceCalendarSync"

    fun hasCalendarPermissions(context: Context): Boolean {
        val readGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CALENDAR
        ) == PackageManager.PERMISSION_GRANTED
        val writeGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.WRITE_CALENDAR
        ) == PackageManager.PERMISSION_GRANTED
        return readGranted && writeGranted
    }

    fun getPrimaryWritableCalendarId(context: Context): Long? {
        if (!hasCalendarPermissions(context)) return null
        val projection = arrayOf(
            CalendarContract.Calendars._ID,
            CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL,
            CalendarContract.Calendars.IS_PRIMARY
        )
        return try {
            context.contentResolver.query(
                CalendarContract.Calendars.CONTENT_URI,
                projection,
                "${CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL} >= ?",
                arrayOf(CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR.toString()),
                "${CalendarContract.Calendars.IS_PRIMARY} DESC"
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getLong(0) else null
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "Calendar read security exception", e)
            null
        } catch (e: Exception) {
            Log.e(TAG, "Failed querying primary calendar", e)
            null
        }
    }

    fun readUpcomingDeviceEvents(context: Context, daysAhead: Int = 7): List<DeviceCalendarEvent> {
        if (!hasCalendarPermissions(context)) return emptyList()
        val now = System.currentTimeMillis()
        val startRange = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
        }.timeInMillis
        val endRange = now + daysAhead * 24L * 60L * 60L * 1000L

        val uriBuilder = CalendarContract.Instances.CONTENT_URI.buildUpon()
        ContentUris.appendId(uriBuilder, startRange)
        ContentUris.appendId(uriBuilder, endRange)

        val projection = arrayOf(
            CalendarContract.Instances.EVENT_ID,
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END
        )

        val isoFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val timeFormat = SimpleDateFormat("HH:mm", Locale.US)
        val results = mutableListOf<DeviceCalendarEvent>()

        try {
            context.contentResolver.query(
                uriBuilder.build(),
                projection,
                null,
                null,
                "${CalendarContract.Instances.BEGIN} ASC"
            )?.use { cursor ->
                while (cursor.moveToNext() && results.size < 40) {
                    val eventId = cursor.getLong(0)
                    val title = cursor.getString(1).orEmpty().ifBlank { "Evento" }
                    val begin = cursor.getLong(2)
                    val end = cursor.getLong(3)
                    val date = java.util.Date(begin)
                    results.add(
                        DeviceCalendarEvent(
                            id = eventId,
                            title = title,
                            startMillis = begin,
                            endMillis = end,
                            dateIso = isoFormat.format(date),
                            startTime = timeFormat.format(date)
                        )
                    )
                }
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "Calendar instances security exception", e)
        } catch (e: Exception) {
            Log.e(TAG, "Failed reading device calendar events", e)
        }
        return results
    }

    fun upsertEventToDeviceCalendar(
        context: Context,
        title: String,
        description: String,
        dateIso: String,
        startTime: String,
        durationMinutes: Long,
        existingEventId: Long = 0L
    ): Long {
        if (!hasCalendarPermissions(context)) return 0L
        val calendarId = getPrimaryWritableCalendarId(context) ?: return 0L

        val startMillis = parseDateTimeMillis(dateIso, startTime)
        val endMillis = startMillis + durationMinutes.coerceIn(5L, 480L) * 60_000L

        val values = ContentValues().apply {
            put(CalendarContract.Events.CALENDAR_ID, calendarId)
            put(CalendarContract.Events.TITLE, "[GlowFit] $title")
            put(CalendarContract.Events.DESCRIPTION, description)
            put(CalendarContract.Events.DTSTART, startMillis)
            put(CalendarContract.Events.DTEND, endMillis)
            put(CalendarContract.Events.EVENT_TIMEZONE, TimeZone.getDefault().id)
        }

        return try {
            if (existingEventId > 0L) {
                val updateUri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, existingEventId)
                val updated = context.contentResolver.update(updateUri, values, null, null)
                if (updated > 0) return existingEventId
            }
            val insertedUri = context.contentResolver.insert(CalendarContract.Events.CONTENT_URI, values)
            val newId = insertedUri?.lastPathSegment?.toLongOrNull() ?: 0L
            if (newId > 0L) {
                val reminderValues = ContentValues().apply {
                    put(CalendarContract.Reminders.EVENT_ID, newId)
                    put(CalendarContract.Reminders.MINUTES, 15)
                    put(CalendarContract.Reminders.METHOD, CalendarContract.Reminders.METHOD_ALERT)
                }
                context.contentResolver.insert(CalendarContract.Reminders.CONTENT_URI, reminderValues)
            }
            newId
        } catch (e: SecurityException) {
            Log.w(TAG, "Calendar write security exception", e)
            0L
        } catch (e: Exception) {
            Log.e(TAG, "Failed upserting calendar event", e)
            0L
        }
    }

    fun deleteDeviceCalendarEvent(context: Context, eventId: Long) {
        if (eventId <= 0L || !hasCalendarPermissions(context)) return
        try {
            val deleteUri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, eventId)
            context.contentResolver.delete(deleteUri, null, null)
        } catch (e: Exception) {
            Log.w(TAG, "Failed deleting device calendar event $eventId", e)
        }
    }

    fun launchCalendarInsertIntent(
        context: Context,
        title: String,
        description: String,
        dateIso: String,
        startTime: String,
        durationMinutes: Long
    ): Boolean {
        val startMillis = parseDateTimeMillis(dateIso, startTime)
        val endMillis = startMillis + durationMinutes.coerceIn(5L, 480L) * 60_000L
        return try {
            val intent = Intent(Intent.ACTION_INSERT).apply {
                data = CalendarContract.Events.CONTENT_URI
                putExtra(CalendarContract.Events.TITLE, "[GlowFit] $title")
                putExtra(CalendarContract.Events.DESCRIPTION, description)
                putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, startMillis)
                putExtra(CalendarContract.EXTRA_EVENT_END_TIME, endMillis)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (e: Exception) {
            Log.w(TAG, "No calendar app available for insert intent", e)
            false
        }
    }

    fun parseDateTimeMillis(dateIso: String, startTime: String): Long {
        val cal = Calendar.getInstance()
        val dateParts = dateIso.split("-")
        if (dateParts.size == 3) {
            val year = dateParts[0].toIntOrNull() ?: cal.get(Calendar.YEAR)
            val month = (dateParts[1].toIntOrNull() ?: (cal.get(Calendar.MONTH) + 1)) - 1
            val day = dateParts[2].toIntOrNull() ?: cal.get(Calendar.DAY_OF_MONTH)
            cal.set(year, month.coerceIn(0, 11), day.coerceIn(1, 31))
        }
        val timeParts = startTime.split(":")
        val hour = timeParts.getOrNull(0)?.toIntOrNull() ?: 8
        val minute = timeParts.getOrNull(1)?.toIntOrNull() ?: 0
        cal.set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
        cal.set(Calendar.MINUTE, minute.coerceIn(0, 59))
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    fun todayIso(): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return sdf.format(java.util.Date())
    }

    fun nextDaysIso(count: Int = 7): List<String> {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val cal = Calendar.getInstance()
        return (0 until count).map { offset ->
            val dayCal = (cal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, offset) }
            sdf.format(dayCal.time)
        }
    }
}
