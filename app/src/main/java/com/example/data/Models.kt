package com.example.data

import androidx.annotation.StringRes
import com.example.R
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

const val MIN_MINUTES = 1
const val MAX_MINUTES = 1440
const val DEFAULT_DAILY_GOAL_MINUTES = 30
const val WATER_STEP_ML = 250

enum class ActivityType(
    @StringRes val labelRes: Int,
) {
    WALKING(R.string.activity_walking),
    CYCLING(R.string.activity_cycling),
    BADMINTON(R.string.activity_badminton),
    GYM(R.string.activity_gym),
    OTHER(R.string.activity_other),
    ;

    companion object {
        fun fromStoredName(raw: String?): ActivityType? {
            if (raw.isNullOrBlank()) return null
            return entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) }
        }
    }
}

/**
 * Local calendar date key (YYYY-MM-DD) implemented with [Calendar] so it runs cleanly
 * down to minSdk 24 without requiring core library desugaring.
 */
data class DayKey(
    val year: Int,
    val month: Int, // 1..12
    val day: Int,   // 1..31
) : Comparable<DayKey> {

    fun toIsoString(): String =
        String.format(Locale.US, "%04d-%02d-%02d", year, month, day)

    override fun compareTo(other: DayKey): Int {
        if (year != other.year) return year.compareTo(other.year)
        if (month != other.month) return month.compareTo(other.month)
        return day.compareTo(other.day)
    }

    fun minusDays(days: Int, timeZone: TimeZone = TimeZone.getDefault()): DayKey {
        val cal = toCalendar(timeZone)
        cal.add(Calendar.DAY_OF_MONTH, -days)
        return fromCalendar(cal)
    }

    fun toCalendar(timeZone: TimeZone = TimeZone.getDefault()): Calendar {
        return Calendar.getInstance(timeZone).apply {
            clear()
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month - 1)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, 12) // noon avoids DST edge shifts during date arithmetic
        }
    }

    fun formatLongDate(locale: Locale = Locale.getDefault()): String {
        val pattern = android.text.format.DateFormat.getBestDateTimePattern(locale, "EEEEMMMd")
        return SimpleDateFormat(pattern, locale).format(toCalendar().time)
    }

    fun formatShortMonthDay(locale: Locale = Locale.getDefault()): String {
        val pattern = android.text.format.DateFormat.getBestDateTimePattern(locale, "MMMd")
        return SimpleDateFormat(pattern, locale).format(toCalendar().time)
    }

    fun formatWeekdayShort(locale: Locale = Locale.getDefault()): String {
        return SimpleDateFormat("EEE", locale).format(toCalendar().time)
    }

    companion object {
        private val ISO_REGEX = Regex("^(\\d{4})-(\\d{2})-(\\d{2})$")

        fun fromCalendar(calendar: Calendar): DayKey = DayKey(
            year = calendar.get(Calendar.YEAR),
            month = calendar.get(Calendar.MONTH) + 1,
            day = calendar.get(Calendar.DAY_OF_MONTH),
        )

        fun fromEpochMillis(
            epochMillis: Long,
            timeZone: TimeZone = TimeZone.getDefault(),
        ): DayKey {
            val cal = Calendar.getInstance(timeZone).apply { timeInMillis = epochMillis }
            return fromCalendar(cal)
        }

        fun parseIsoOrNull(raw: String?): DayKey? {
            if (raw.isNullOrBlank()) return null
            val match = ISO_REGEX.matchEntire(raw.trim()) ?: return null
            val y = match.groupValues[1].toIntOrNull() ?: return null
            val m = match.groupValues[2].toIntOrNull() ?: return null
            val d = match.groupValues[3].toIntOrNull() ?: return null
            if (m !in 1..12 || d !in 1..31) return null
            val cal = Calendar.getInstance().apply {
                isLenient = false
                clear()
                set(Calendar.YEAR, y)
                set(Calendar.MONTH, m - 1)
                set(Calendar.DAY_OF_MONTH, d)
            }
            return try {
                // Triggers validation when isLenient = false
                cal.timeInMillis
                DayKey(y, m, d)
            } catch (_: IllegalArgumentException) {
                null
            }
        }
    }
}

interface CampusClock {
    fun nowMillis(): Long
    fun today(): DayKey = DayKey.fromEpochMillis(nowMillis())
    fun millisUntilNextMidnight(): Long {
        val now = nowMillis()
        val cal = Calendar.getInstance().apply {
            timeInMillis = now
            add(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 100)
        }
        return (cal.timeInMillis - now).coerceAtLeast(1_000L)
    }
}

object SystemCampusClock : CampusClock {
    override fun nowMillis(): Long = System.currentTimeMillis()
}

data class ActivityEntry(
    val id: String,
    val date: DayKey,
    val type: ActivityType,
    val minutes: Int,
    val createdAtMillis: Long,
)

data class WaterEntry(
    val id: String,
    val date: DayKey,
    val amountMl: Int = WATER_STEP_ML,
    val createdAtMillis: Long,
)

data class CampusFitData(
    val dailyGoalMinutes: Int = DEFAULT_DAILY_GOAL_MINUTES,
    val activityEntries: List<ActivityEntry> = emptyList(),
    val waterEntries: List<WaterEntry> = emptyList(),
)

data class DaySummary(
    val date: DayKey,
    val isToday: Boolean,
    val activeMinutes: Int,
    val waterMl: Int,
    val activities: List<ActivityEntry>,
)

enum class MinutesValidationError {
    REQUIRED,
    NOT_WHOLE,
    OUT_OF_RANGE,
}

sealed class MinutesValidationResult {
    data class Valid(val minutes: Int) : MinutesValidationResult()
    data class Invalid(val error: MinutesValidationError) : MinutesValidationResult()
}

fun validateWholeMinutes(raw: String): MinutesValidationResult {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) {
        return MinutesValidationResult.Invalid(MinutesValidationError.REQUIRED)
    }
    if (trimmed.contains('.') || trimmed.contains(',')) {
        return MinutesValidationResult.Invalid(MinutesValidationError.NOT_WHOLE)
    }
    val parsed = trimmed.toLongOrNull()
        ?: return MinutesValidationResult.Invalid(MinutesValidationError.NOT_WHOLE)
    if (parsed < MIN_MINUTES || parsed > MAX_MINUTES) {
        return MinutesValidationResult.Invalid(MinutesValidationError.OUT_OF_RANGE)
    }
    return MinutesValidationResult.Valid(parsed.toInt())
}

fun formatTimeShort(epochMillis: Long, locale: Locale = Locale.getDefault()): String {
    return DateFormat.getTimeInstance(DateFormat.SHORT, locale).format(java.util.Date(epochMillis))
}

fun formatDateRange(start: DayKey, end: DayKey, locale: Locale = Locale.getDefault()): String {
    return "${start.formatShortMonthDay(locale)} – ${end.formatShortMonthDay(locale)}"
}
