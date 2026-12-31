package com.example.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

interface CampusFitStorage {
    fun load(): CampusFitData
    fun save(data: CampusFitData)
    fun clearEntriesKeepGoal(goalMinutes: Int)
}

/**
 * Beginner-friendly offline persistence backed by [SharedPreferences] and JSON (`org.json`).
 * Stores only raw dated entries and the daily goal; totals are always derived from entries.
 */
class SharedPreferencesCampusFitRepository(
    private val prefs: SharedPreferences,
) : CampusFitStorage {

    constructor(context: Context) : this(
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE),
    )

    override fun load(): CampusFitData {
        val storedGoal = prefs.getInt(KEY_DAILY_GOAL, DEFAULT_DAILY_GOAL_MINUTES)
        val validGoal = if (storedGoal in MIN_MINUTES..MAX_MINUTES) {
            storedGoal
        } else {
            DEFAULT_DAILY_GOAL_MINUTES
        }
        val activities = parseActivities(prefs.getString(KEY_ACTIVITIES_JSON, null))
        val water = parseWater(prefs.getString(KEY_WATER_JSON, null))
        return CampusFitData(
            dailyGoalMinutes = validGoal,
            activityEntries = activities,
            waterEntries = water,
        )
    }

    override fun save(data: CampusFitData) {
        val safeGoal = data.dailyGoalMinutes.coerceIn(MIN_MINUTES, MAX_MINUTES)
        prefs.edit()
            .putInt(KEY_DAILY_GOAL, safeGoal)
            .putString(KEY_ACTIVITIES_JSON, encodeActivities(data.activityEntries))
            .putString(KEY_WATER_JSON, encodeWater(data.waterEntries))
            .apply()
    }

    override fun clearEntriesKeepGoal(goalMinutes: Int) {
        val safeGoal = goalMinutes.coerceIn(MIN_MINUTES, MAX_MINUTES)
        prefs.edit()
            .putInt(KEY_DAILY_GOAL, safeGoal)
            .putString(KEY_ACTIVITIES_JSON, "[]")
            .putString(KEY_WATER_JSON, "[]")
            .apply()
    }

    private fun encodeActivities(entries: List<ActivityEntry>): String {
        val array = JSONArray()
        entries.forEach { entry ->
            val obj = JSONObject().apply {
                put(FIELD_ID, entry.id)
                put(FIELD_DATE, entry.date.toIsoString())
                put(FIELD_TYPE, entry.type.name)
                put(FIELD_MINUTES, entry.minutes)
                put(FIELD_CREATED_AT, entry.createdAtMillis)
            }
            array.put(obj)
        }
        return array.toString()
    }

    private fun parseActivities(json: String?): List<ActivityEntry> {
        if (json.isNullOrBlank()) return emptyList()
        return try {
            val array = JSONArray(json)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val id = obj.optString(FIELD_ID).takeIf { it.isNotBlank() } ?: continue
                    val date = DayKey.parseIsoOrNull(obj.optString(FIELD_DATE)) ?: continue
                    val type = ActivityType.fromStoredName(obj.optString(FIELD_TYPE)) ?: continue
                    val minutes = obj.optInt(FIELD_MINUTES, -1)
                    if (minutes !in MIN_MINUTES..MAX_MINUTES) continue
                    val createdAt = obj.optLong(FIELD_CREATED_AT, 0L)
                    add(
                        ActivityEntry(
                            id = id,
                            date = date,
                            type = type,
                            minutes = minutes,
                            createdAtMillis = createdAt,
                        ),
                    )
                }
            }
        } catch (_: JSONException) {
            emptyList()
        }
    }

    private fun encodeWater(entries: List<WaterEntry>): String {
        val array = JSONArray()
        entries.forEach { entry ->
            val obj = JSONObject().apply {
                put(FIELD_ID, entry.id)
                put(FIELD_DATE, entry.date.toIsoString())
                put(FIELD_AMOUNT_ML, entry.amountMl)
                put(FIELD_CREATED_AT, entry.createdAtMillis)
            }
            array.put(obj)
        }
        return array.toString()
    }

    private fun parseWater(json: String?): List<WaterEntry> {
        if (json.isNullOrBlank()) return emptyList()
        return try {
            val array = JSONArray(json)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val id = obj.optString(FIELD_ID).takeIf { it.isNotBlank() } ?: continue
                    val date = DayKey.parseIsoOrNull(obj.optString(FIELD_DATE)) ?: continue
                    val amountMl = obj.optInt(FIELD_AMOUNT_ML, -1)
                    if (amountMl <= 0) continue
                    val createdAt = obj.optLong(FIELD_CREATED_AT, 0L)
                    add(
                        WaterEntry(
                            id = id,
                            date = date,
                            amountMl = amountMl,
                            createdAtMillis = createdAt,
                        ),
                    )
                }
            }
        } catch (_: JSONException) {
            emptyList()
        }
    }

    companion object {
        const val PREFS_NAME = "campusfit_prefs"
        private const val KEY_DAILY_GOAL = "daily_goal_minutes"
        private const val KEY_ACTIVITIES_JSON = "activity_entries_json"
        private const val KEY_WATER_JSON = "water_entries_json"

        private const val FIELD_ID = "id"
        private const val FIELD_DATE = "date"
        private const val FIELD_TYPE = "type"
        private const val FIELD_MINUTES = "minutes"
        private const val FIELD_AMOUNT_ML = "amountMl"
        private const val FIELD_CREATED_AT = "createdAtMillis"
    }
}
