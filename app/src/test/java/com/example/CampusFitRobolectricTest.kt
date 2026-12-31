package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.ActivityType
import com.example.data.CampusClock
import com.example.data.DayKey
import com.example.data.MinutesValidationError
import com.example.data.SharedPreferencesCampusFitRepository
import com.example.data.validateWholeMinutes
import com.example.data.MinutesValidationResult
import com.example.ui.CampusFitApp
import com.example.ui.CampusFitViewModel
import com.example.ui.theme.CampusFitTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar
import java.util.TimeZone

private class FakeCampusClock(private var currentMillis: Long) : CampusClock {
    override fun nowMillis(): Long = currentMillis
    fun advanceDays(days: Int) {
        val cal = Calendar.getInstance(TimeZone.getDefault()).apply {
            timeInMillis = currentMillis
            add(Calendar.DAY_OF_MONTH, days)
        }
        currentMillis = cal.timeInMillis
    }
    fun setMillis(millis: Long) {
        currentMillis = millis
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CampusFitRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var clock: FakeCampusClock
    private lateinit var repository: SharedPreferencesCampusFitRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        val prefs = context.getSharedPreferences(
            SharedPreferencesCampusFitRepository.PREFS_NAME,
            Context.MODE_PRIVATE,
        )
        prefs.edit().clear().commit()
        repository = SharedPreferencesCampusFitRepository(prefs)

        val cal = Calendar.getInstance(TimeZone.getDefault()).apply {
            set(2026, Calendar.DECEMBER, 31, 10, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }
        clock = FakeCampusClock(cal.timeInMillis)
    }

    @Test
    fun `initial state starts empty with 30 min default goal`() {
        val vm = CampusFitViewModel(repository, clock)
        val state = vm.uiState.value

        assertEquals(30, state.dailyGoalMinutes)
        assertEquals(0, state.todayActiveMinutes)
        assertEquals(0, state.todayWaterMl)
        assertEquals(0, state.todayWaterCount)
        assertTrue(state.todayActivities.isEmpty())
        assertEquals(7, state.weekDays.size)
        assertEquals(0, state.weeklyActiveMinutes)
        assertEquals(0, state.weeklyWaterMl)
    }

    @Test
    fun `walking 12 plus badminton 18 reaches 30 deleting walk leaves 18 and water undo works`() {
        val vm = CampusFitViewModel(repository, clock)

        // Log 12 min walking
        assertNull(vm.saveActivity(ActivityType.WALKING, "12"))
        clock.setMillis(clock.nowMillis() + 60_000L)
        // Log 18 min badminton
        assertNull(vm.saveActivity(ActivityType.BADMINTON, "18"))

        assertEquals(30, vm.uiState.value.todayActiveMinutes)
        assertEquals(1f, vm.uiState.value.ringFraction)
        assertEquals(100, vm.uiState.value.rawPercent)

        // Delete the walking entry -> leaves 18
        val walkEntry = vm.uiState.value.todayActivities.first { it.type == ActivityType.WALKING }
        vm.deleteActivity(walkEntry.id)
        assertEquals(18, vm.uiState.value.todayActiveMinutes)
        assertEquals(1, vm.uiState.value.todayActivities.size)

        // Two water taps (+250 each = 500 mL) then Undo leaves 250 mL
        vm.addWater()
        clock.setMillis(clock.nowMillis() + 1_000L)
        vm.addWater()
        assertEquals(500, vm.uiState.value.todayWaterMl)
        assertEquals(2, vm.uiState.value.todayWaterCount)

        vm.undoLastWater()
        assertEquals(250, vm.uiState.value.todayWaterMl)
        assertEquals(1, vm.uiState.value.todayWaterCount)

        // Verify persistence across relaunch (new ViewModel reading SharedPreferences JSON)
        val relaunchedVm = CampusFitViewModel(repository, clock)
        assertEquals(18, relaunchedVm.uiState.value.todayActiveMinutes)
        assertEquals(250, relaunchedVm.uiState.value.todayWaterMl)
        assertEquals(1, relaunchedVm.uiState.value.todayActivities.size)
        assertEquals(ActivityType.BADMINTON, relaunchedVm.uiState.value.todayActivities.first().type)
    }

    @Test
    fun `ring caps at 100 percent while actual total stays above goal`() {
        val vm = CampusFitViewModel(repository, clock)
        assertNull(vm.saveActivity(ActivityType.GYM, "45"))

        val state = vm.uiState.value
        assertEquals(45, state.todayActiveMinutes)
        assertEquals(30, state.dailyGoalMinutes)
        assertEquals(1f, state.ringFraction)
        assertEquals(150, state.rawPercent)
    }

    @Test
    fun `activity and goal validation reject invalid inputs`() {
        val invalidCases = listOf(
            "" to MinutesValidationError.REQUIRED,
            "   " to MinutesValidationError.REQUIRED,
            "12.5" to MinutesValidationError.NOT_WHOLE,
            "12,5" to MinutesValidationError.NOT_WHOLE,
            "abc" to MinutesValidationError.NOT_WHOLE,
            "0" to MinutesValidationError.OUT_OF_RANGE,
            "-10" to MinutesValidationError.OUT_OF_RANGE,
            "1441" to MinutesValidationError.OUT_OF_RANGE,
        )
        invalidCases.forEach { (raw, expectedError) ->
            val result = validateWholeMinutes(raw)
            assertTrue("Expected invalid for '$raw'", result is MinutesValidationResult.Invalid)
            assertEquals(expectedError, (result as MinutesValidationResult.Invalid).error)
        }

        val vm = CampusFitViewModel(repository, clock)
        assertNotNull(vm.saveActivity(ActivityType.CYCLING, "0"))
        assertNotNull(vm.saveActivity(ActivityType.CYCLING, "1441"))
        assertNotNull(vm.saveActivity(ActivityType.CYCLING, "12.5"))
        assertEquals(0, vm.uiState.value.todayActiveMinutes)

        assertNotNull(vm.saveDailyGoal("0"))
        assertNotNull(vm.saveDailyGoal("1441"))
        assertEquals(30, vm.uiState.value.dailyGoalMinutes)

        assertNull(vm.saveDailyGoal("45"))
        assertEquals(45, vm.uiState.value.dailyGoalMinutes)
    }

    @Test
    fun `date refresh at midnight resets today totals and keeps history in week`() {
        val vm = CampusFitViewModel(repository, clock)
        val day1 = clock.today()
        vm.saveActivity(ActivityType.WALKING, "20")
        vm.addWater()

        // Advance to next local calendar day
        clock.advanceDays(1)
        val day2 = clock.today()
        vm.refreshDate()

        val state = vm.uiState.value
        assertEquals(day2, state.todayKey)
        assertEquals(0, state.todayActiveMinutes)
        assertEquals(0, state.todayWaterMl)
        assertEquals(20, state.weeklyActiveMinutes)
        assertEquals(250, state.weeklyWaterMl)

        // Select previous day in Week tab
        vm.selectDay(day1)
        assertEquals(20, vm.uiState.value.selectedDaySummary.activeMinutes)
        assertEquals(250, vm.uiState.value.selectedDaySummary.waterMl)
        assertEquals(1, vm.uiState.value.selectedDaySummary.activities.size)
    }

    @Test
    fun `delete activity undo and clear all work correctly`() {
        val vm = CampusFitViewModel(repository, clock)
        vm.saveDailyGoal("40")
        vm.saveActivity(ActivityType.OTHER, "15")
        val entry = vm.uiState.value.todayActivities.first()

        vm.deleteActivity(entry.id)
        assertEquals(0, vm.uiState.value.todayActiveMinutes)

        vm.undoDeleteActivity()
        assertEquals(15, vm.uiState.value.todayActiveMinutes)

        vm.addWater()
        vm.clearAllData()
        assertEquals(0, vm.uiState.value.todayActiveMinutes)
        assertEquals(0, vm.uiState.value.todayWaterMl)
        assertEquals(40, vm.uiState.value.dailyGoalMinutes)
    }

    @Test
    fun `compose UI flow walking 12 plus badminton 18 delete walk and water undo`() {
        val vm = CampusFitViewModel(repository, clock)
        composeTestRule.setContent {
            CampusFitTheme {
                CampusFitApp(viewModel = vm)
            }
        }
        composeTestRule.waitForIdle()

        // Log 12 min walking
        composeTestRule.onNodeWithTag("today_screen").performScrollToNode(hasTestTag("log_activity_button"))
        composeTestRule.onNodeWithTag("log_activity_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("activity_type_walking").performClick()
        composeTestRule.onNodeWithTag("minutes_input").performTextInput("12")
        composeTestRule.onNodeWithTag("save_activity_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("today_screen").performScrollToNode(hasTestTag("activity_progress_ring"))
        composeTestRule.onNodeWithTag("today_active_minutes_value", useUnmergedTree = true).assertTextEquals("12")

        // Log 18 min badminton
        composeTestRule.onNodeWithTag("today_screen").performScrollToNode(hasTestTag("log_activity_button"))
        composeTestRule.onNodeWithTag("log_activity_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("activity_type_badminton").performClick()
        composeTestRule.onNodeWithTag("minutes_input").performTextClearance()
        composeTestRule.onNodeWithTag("minutes_input").performTextInput("18")
        composeTestRule.onNodeWithTag("save_activity_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("today_screen").performScrollToNode(hasTestTag("activity_progress_ring"))
        composeTestRule.onNodeWithTag("today_active_minutes_value", useUnmergedTree = true).assertTextEquals("30")

        // Delete the walk entry -> leaves 18
        val walkId = vm.uiState.value.todayActivities.first { it.type == ActivityType.WALKING }.id
        composeTestRule.onNodeWithTag("today_screen").performScrollToNode(hasTestTag("delete_entry_button_$walkId"))
        composeTestRule.onNodeWithTag("delete_entry_button_$walkId").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("today_screen").performScrollToNode(hasTestTag("activity_progress_ring"))
        composeTestRule.onNodeWithTag("today_active_minutes_value", useUnmergedTree = true).assertTextEquals("18")

        // Tap +250 mL twice then Undo -> leaves 250 mL
        composeTestRule.onNodeWithTag("today_screen").performScrollToNode(hasTestTag("add_water_button"))
        composeTestRule.onNodeWithTag("add_water_button").performClick()
        composeTestRule.onNodeWithTag("add_water_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("today_water_value").assertTextEquals("500 mL")

        composeTestRule.onNodeWithTag("today_screen").performScrollToNode(hasTestTag("undo_water_button"))
        composeTestRule.onNodeWithTag("undo_water_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("today_water_value").assertTextEquals("250 mL")

        // Switch to Week tab and confirm weekly total shows 18 & 250 mL
        composeTestRule.onNodeWithTag("nav_week").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("week_total_active_value").assertIsDisplayed().assertTextEquals("18")
        composeTestRule.onNodeWithTag("week_total_water_value").assertIsDisplayed().assertTextEquals("250 mL")
    }

    @Test
    fun `day key parses strictly and handles leap year boundary`() {
        assertNull(DayKey.parseIsoOrNull("2026-02-30"))
        assertNull(DayKey.parseIsoOrNull("not-a-date"))
        val leap = DayKey.parseIsoOrNull("2024-03-01")
        assertNotNull(leap)
        assertEquals("2024-02-29", leap!!.minusDays(1).toIsoString())
    }
}
