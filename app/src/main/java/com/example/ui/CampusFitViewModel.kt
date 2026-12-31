package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.data.ActivityEntry
import com.example.data.ActivityType
import com.example.data.CampusClock
import com.example.data.CampusFitData
import com.example.data.CampusFitStorage
import com.example.data.DEFAULT_DAILY_GOAL_MINUTES
import com.example.data.DayKey
import com.example.data.DaySummary
import com.example.data.MinutesValidationError
import com.example.data.MinutesValidationResult
import com.example.data.SystemCampusClock
import com.example.data.WATER_STEP_ML
import com.example.data.WaterEntry
import com.example.data.validateWholeMinutes
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID

enum class CampusTab {
    TODAY,
    WEEK,
}

sealed interface CampusUiEvent {
    data class ActivityDeleted(val entry: ActivityEntry) : CampusUiEvent
    data class ActivitySaved(val entry: ActivityEntry) : CampusUiEvent
    data object AllDataCleared : CampusUiEvent
}

data class CampusFitUiState(
    val todayKey: DayKey,
    val selectedDayKey: DayKey,
    val dailyGoalMinutes: Int = DEFAULT_DAILY_GOAL_MINUTES,
    val todayActiveMinutes: Int = 0,
    val todayWaterMl: Int = 0,
    val todayWaterCount: Int = 0,
    val todayActivities: List<ActivityEntry> = emptyList(),
    val weekDays: List<DaySummary> = emptyList(),
    val weeklyActiveMinutes: Int = 0,
    val weeklyWaterMl: Int = 0,
    val selectedDaySummary: DaySummary = DaySummary(
        date = todayKey,
        isToday = true,
        activeMinutes = 0,
        waterMl = 0,
        activities = emptyList(),
    ),
    val lastDeletedActivity: ActivityEntry? = null,
    val isLogSheetOpen: Boolean = false,
    val isEditGoalDialogOpen: Boolean = false,
    val isClearAllDialogOpen: Boolean = false,
    val isSavingActivity: Boolean = false,
) {
    val canUndoWater: Boolean get() = todayWaterCount > 0
    val ringFraction: Float
        get() = if (dailyGoalMinutes <= 0) 0f
        else (todayActiveMinutes.toFloat() / dailyGoalMinutes.toFloat()).coerceIn(0f, 1f)
    val rawPercent: Int
        get() = if (dailyGoalMinutes <= 0) 0
        else ((todayActiveMinutes.toFloat() / dailyGoalMinutes.toFloat()) * 100f).toInt()
}

private data class InternalState(
    val todayKey: DayKey,
    val selectedDayKey: DayKey,
    val data: CampusFitData,
    val lastDeletedActivity: ActivityEntry? = null,
    val isLogSheetOpen: Boolean = false,
    val isEditGoalDialogOpen: Boolean = false,
    val isClearAllDialogOpen: Boolean = false,
    val isSavingActivity: Boolean = false,
)

class CampusFitViewModel(
    private val storage: CampusFitStorage,
    private val clock: CampusClock = SystemCampusClock,
) : ViewModel() {

    private val internalState: MutableStateFlow<InternalState>
    private val _uiState: MutableStateFlow<CampusFitUiState>
    val uiState: StateFlow<CampusFitUiState>

    private val _events = MutableStateFlow<CampusUiEvent?>(null)
    val pendingEvent: StateFlow<CampusUiEvent?> = _events.asStateFlow()

    init {
        val today = clock.today()
        val initialData = storage.load()
        val initialInternal = InternalState(
            todayKey = today,
            selectedDayKey = today,
            data = initialData,
        )
        internalState = MutableStateFlow(initialInternal)
        _uiState = MutableStateFlow(initialInternal.toUiState())
        uiState = _uiState.asStateFlow()
    }

    fun consumeEvent() {
        _events.value = null
    }

    fun millisUntilNextMidnight(): Long = clock.millisUntilNextMidnight()

    fun refreshDate() {
        val currentToday = clock.today()
        updateState { current ->
            if (current.todayKey == currentToday) {
                current
            } else {
                val newWeekStart = currentToday.minusDays(6)
                val nextSelected = when {
                    current.selectedDayKey == current.todayKey -> currentToday
                    current.selectedDayKey < newWeekStart || current.selectedDayKey > currentToday -> currentToday
                    else -> current.selectedDayKey
                }
                current.copy(
                    todayKey = currentToday,
                    selectedDayKey = nextSelected,
                )
            }
        }
    }

    fun openLogSheet() {
        refreshDate()
        updateState { it.copy(isLogSheetOpen = true, isSavingActivity = false) }
    }

    fun closeLogSheet() {
        updateState { it.copy(isLogSheetOpen = false, isSavingActivity = false) }
    }

    fun openEditGoalDialog() {
        updateState { it.copy(isEditGoalDialogOpen = true) }
    }

    fun closeEditGoalDialog() {
        updateState { it.copy(isEditGoalDialogOpen = false) }
    }

    fun openClearAllDialog() {
        updateState { it.copy(isClearAllDialogOpen = true) }
    }

    fun closeClearAllDialog() {
        updateState { it.copy(isClearAllDialogOpen = false) }
    }

    fun selectDay(dayKey: DayKey) {
        updateState { it.copy(selectedDayKey = dayKey) }
    }

    /**
     * Validates and persists a single activity entry for today.
     * Guards against duplicate taps while saving and closes the sheet immediately on success.
     */
    fun saveActivity(type: ActivityType, rawMinutes: String): MinutesValidationError? {
        val current = internalState.value
        if (current.isSavingActivity) return null

        val validation = validateWholeMinutes(rawMinutes)
        if (validation is MinutesValidationResult.Invalid) {
            return validation.error
        }
        val minutes = (validation as MinutesValidationResult.Valid).minutes

        val today = clock.today()
        val entry = ActivityEntry(
            id = UUID.randomUUID().toString(),
            date = today,
            type = type,
            minutes = minutes,
            createdAtMillis = clock.nowMillis(),
        )

        var saved = false
        updateState { state ->
            if (state.isSavingActivity) {
                state
            } else {
                saved = true
                val updatedData = state.data.copy(
                    activityEntries = state.data.activityEntries + entry,
                )
                storage.save(updatedData)
                val nextSelected = if (state.selectedDayKey == state.todayKey) today else state.selectedDayKey
                state.copy(
                    todayKey = today,
                    selectedDayKey = nextSelected,
                    data = updatedData,
                    isLogSheetOpen = false,
                    isSavingActivity = false,
                )
            }
        }
        if (saved) {
            _events.value = CampusUiEvent.ActivitySaved(entry)
        }
        return null
    }

    fun deleteActivity(entryId: String) {
        var deleted: ActivityEntry? = null
        updateState { state ->
            val target = state.data.activityEntries.firstOrNull { it.id == entryId } ?: return@updateState state
            deleted = target
            val updatedData = state.data.copy(
                activityEntries = state.data.activityEntries.filterNot { it.id == entryId },
            )
            storage.save(updatedData)
            state.copy(
                data = updatedData,
                lastDeletedActivity = target,
            )
        }
        deleted?.let { _events.value = CampusUiEvent.ActivityDeleted(it) }
    }

    fun undoDeleteActivity() {
        updateState { state ->
            val entry = state.lastDeletedActivity ?: return@updateState state
            if (state.data.activityEntries.any { it.id == entry.id }) {
                return@updateState state.copy(lastDeletedActivity = null)
            }
            val updatedData = state.data.copy(
                activityEntries = state.data.activityEntries + entry,
            )
            storage.save(updatedData)
            state.copy(
                data = updatedData,
                lastDeletedActivity = null,
            )
        }
    }

    fun addWater() {
        val today = clock.today()
        val entry = WaterEntry(
            id = UUID.randomUUID().toString(),
            date = today,
            amountMl = WATER_STEP_ML,
            createdAtMillis = clock.nowMillis(),
        )
        updateState { state ->
            val updatedData = state.data.copy(
                waterEntries = state.data.waterEntries + entry,
            )
            storage.save(updatedData)
            val nextSelected = if (state.selectedDayKey == state.todayKey) today else state.selectedDayKey
            state.copy(
                todayKey = today,
                selectedDayKey = nextSelected,
                data = updatedData,
            )
        }
    }

    fun undoLastWater() {
        val today = clock.today()
        updateState { state ->
            val todayWater = state.data.waterEntries
                .filter { it.date == today }
            if (todayWater.isEmpty()) return@updateState state
            val maxTime = todayWater.maxOf { it.createdAtMillis }
            val lastEntry = todayWater.last { it.createdAtMillis == maxTime }
            val updatedData = state.data.copy(
                waterEntries = state.data.waterEntries.filterNot { it.id == lastEntry.id },
            )
            storage.save(updatedData)
            state.copy(
                todayKey = today,
                data = updatedData,
            )
        }
    }

    fun saveDailyGoal(rawGoal: String): MinutesValidationError? {
        val validation = validateWholeMinutes(rawGoal)
        if (validation is MinutesValidationResult.Invalid) {
            return validation.error
        }
        val goal = (validation as MinutesValidationResult.Valid).minutes
        updateState { state ->
            val updatedData = state.data.copy(dailyGoalMinutes = goal)
            storage.save(updatedData)
            state.copy(
                data = updatedData,
                isEditGoalDialogOpen = false,
            )
        }
        return null
    }

    fun clearAllData() {
        updateState { state ->
            val goal = state.data.dailyGoalMinutes
            storage.clearEntriesKeepGoal(goal)
            state.copy(
                data = CampusFitData(
                    dailyGoalMinutes = goal,
                    activityEntries = emptyList(),
                    waterEntries = emptyList(),
                ),
                lastDeletedActivity = null,
                isClearAllDialogOpen = false,
            )
        }
        _events.value = CampusUiEvent.AllDataCleared
    }

    private fun updateState(transform: (InternalState) -> InternalState) {
        internalState.update { current ->
            val next = transform(current)
            _uiState.value = next.toUiState()
            next
        }
    }

    private fun InternalState.toUiState(): CampusFitUiState {
        val activitiesByDate = data.activityEntries.groupBy { it.date }
        val waterByDate = data.waterEntries.groupBy { it.date }

        val sortDesc: (ActivityEntry, ActivityEntry) -> Int = { a, b ->
            val timeCmp = b.createdAtMillis.compareTo(a.createdAtMillis)
            if (timeCmp != 0) timeCmp else b.id.compareTo(a.id)
        }

        val todayActivities = activitiesByDate[todayKey].orEmpty().sortedWith(sortDesc)
        val todayWaterEntries = waterByDate[todayKey].orEmpty()

        // Last 7 local calendar days ordered oldest -> today
        val weekDays = (6 downTo 0).map { offset ->
            val day = todayKey.minusDays(offset)
            val dayActivities = activitiesByDate[day].orEmpty().sortedWith(sortDesc)
            val dayWater = waterByDate[day].orEmpty().sumOf { it.amountMl }
            DaySummary(
                date = day,
                isToday = day == todayKey,
                activeMinutes = dayActivities.sumOf { it.minutes },
                waterMl = dayWater,
                activities = dayActivities,
            )
        }

        val selectedSummary = weekDays.firstOrNull { it.date == selectedDayKey }
            ?: weekDays.last()

        return CampusFitUiState(
            todayKey = todayKey,
            selectedDayKey = selectedSummary.date,
            dailyGoalMinutes = data.dailyGoalMinutes,
            todayActiveMinutes = todayActivities.sumOf { it.minutes },
            todayWaterMl = todayWaterEntries.sumOf { it.amountMl },
            todayWaterCount = todayWaterEntries.size,
            todayActivities = todayActivities,
            weekDays = weekDays,
            weeklyActiveMinutes = weekDays.sumOf { it.activeMinutes },
            weeklyWaterMl = weekDays.sumOf { it.waterMl },
            selectedDaySummary = selectedSummary,
            lastDeletedActivity = lastDeletedActivity,
            isLogSheetOpen = isLogSheetOpen,
            isEditGoalDialogOpen = isEditGoalDialogOpen,
            isClearAllDialogOpen = isClearAllDialogOpen,
            isSavingActivity = isSavingActivity,
        )
    }

    class Factory(
        private val storage: CampusFitStorage,
        private val clock: CampusClock = SystemCampusClock,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(CampusFitViewModel::class.java)) {
                return CampusFitViewModel(storage, clock) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
