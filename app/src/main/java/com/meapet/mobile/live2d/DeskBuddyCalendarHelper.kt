package com.meapet.mobile.live2d

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Serializable
data class DeskBuddyReminder(
    val id: String,
    val title: String,
    val timeHm: String = "",
    val fromCalendar: Boolean = false,
    val done: Boolean = false
)

/**
 * Combines quick in-app reminders with optional read-only Android Calendar events for today.
 */
object DeskBuddyCalendarHelper {

    private val json = Json { ignoreUnknownKeys = true }
    private val hmFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)

    fun encodeReminders(reminders: List<DeskBuddyReminder>): String {
        return try {
            json.encodeToString(reminders)
        } catch (_: Throwable) {
            "[]"
        }
    }

    fun decodeReminders(raw: String): List<DeskBuddyReminder> {
        if (raw.isBlank()) return emptyList()
        return try {
            json.decodeFromString<List<DeskBuddyReminder>>(raw)
        } catch (_: Throwable) {
            emptyList()
        }
    }

    fun hasCalendarPermission(context: Context): Boolean {
        return try {
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) ==
                PackageManager.PERMISSION_GRANTED
        } catch (_: Throwable) {
            false
        }
    }

    fun queryTodayCalendarEvents(context: Context, maxEvents: Int = 5): List<DeskBuddyReminder> {
        if (!hasCalendarPermission(context)) return emptyList()
        val nowMs = System.currentTimeMillis()
        val startWindowMs = nowMs - 15 * 60_000L
        val zone = ZoneId.systemDefault()
        val endOfDayMs = LocalDateTime.now(zone)
            .toLocalDate()
            .atTime(23, 59, 59)
            .atZone(zone)
            .toInstant()
            .toEpochMilli()

        val results = mutableListOf<DeskBuddyReminder>()
        try {
            val builder = CalendarContract.Instances.CONTENT_URI.buildUpon()
            ContentUris.appendId(builder, startWindowMs)
            ContentUris.appendId(builder, endOfDayMs)

            val projection = arrayOf(
                CalendarContract.Instances.EVENT_ID,
                CalendarContract.Instances.TITLE,
                CalendarContract.Instances.BEGIN,
                CalendarContract.Instances.ALL_DAY
            )
            context.contentResolver.query(
                builder.build(),
                projection,
                null,
                null,
                "${CalendarContract.Instances.BEGIN} ASC"
            )?.use { cursor ->
                val idxId = cursor.getColumnIndex(CalendarContract.Instances.EVENT_ID)
                val idxTitle = cursor.getColumnIndex(CalendarContract.Instances.TITLE)
                val idxBegin = cursor.getColumnIndex(CalendarContract.Instances.BEGIN)
                val idxAllDay = cursor.getColumnIndex(CalendarContract.Instances.ALL_DAY)
                while (cursor.moveToNext() && results.size < maxEvents) {
                    val title = if (idxTitle >= 0) cursor.getString(idxTitle).orEmpty().trim() else ""
                    if (title.isBlank()) continue
                    val eventId = if (idxId >= 0) cursor.getLong(idxId) else results.size.toLong()
                    val beginMs = if (idxBegin >= 0) cursor.getLong(idxBegin) else nowMs
                    val isAllDay = idxAllDay >= 0 && cursor.getInt(idxAllDay) == 1
                    val hm = if (isAllDay) {
                        ""
                    } else {
                        Instant.ofEpochMilli(beginMs).atZone(zone).toLocalTime().format(hmFormatter)
                    }
                    results += DeskBuddyReminder(
                        id = "cal_${eventId}_$beginMs",
                        title = title,
                        timeHm = hm,
                        fromCalendar = true
                    )
                }
            }
        } catch (_: Throwable) {
            return emptyList()
        }
        return results
    }
}
