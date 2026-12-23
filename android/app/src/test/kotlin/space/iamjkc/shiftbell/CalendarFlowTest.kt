package space.iamjkc.shiftbell

import android.content.Context
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import space.iamjkc.shiftbell.core.Alarm
import space.iamjkc.shiftbell.core.ShiftbellSettings
import java.time.LocalDate
import java.time.LocalTime

/** The calendar as it is used: open it from Home, move around, and add an alarm on a chosen day. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w412dp-h915dp-xxhdpi")
class CalendarFlowTest {
    @get:Rule
    val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()

    // Wednesday 2026-12-23, 11:30.
    private var now = LocalDate.of(2026, 12, 23).atTime(11, 30)
    private val dentist = Alarm(id = "dentist0", name = "Dentist", date = LocalDate.of(2027, 1, 8), ringAt = LocalTime.of(15, 30), strict = false)

    /**
     * Seeds the store only when a test needs an alarm to be there: under Robolectric on Windows, AtomicFile cannot
     * replace a file that exists (the rename fails and is only logged), so a test gets one write.
     */
    private fun open(vararg seeded: Alarm) {
        if (seeded.isNotEmpty()) Store.saveSettings(context, seeded.fold(ShiftbellSettings().normalized()) { all, one -> all.with(one) })
        compose.setContent { ShiftbellScreens(clock = { now }) }
        compose.onNodeWithContentDescription("Calendar").performClick()
    }

    private fun day(spoken: String) = compose.onNodeWithContentDescription(spoken)

    @Test
    fun `it opens on today and leaves out repeating alarms`() {
        open()
        compose.onNodeWithText("December 2026").assertExists()
        day("Wednesday, December 23, today").assertIsSelected()
        compose.onNodeWithText("No one-time alarm on this day.").assertExists()
    }

    @Test
    fun `the next month opens on its first alarm and today comes back`() {
        open(dentist)
        compose.onNodeWithContentDescription("Next month").performClick()

        day("Friday, January 8, Dentist 3:30 PM").assertIsSelected()
        compose.onNodeWithText("Dentist · Rings in 16 days").assertExists()

        compose.onNodeWithText("Today").performClick()
        compose.onNodeWithText("December 2026").assertExists()
    }

    @Test
    fun `swiping the month moves one month each time`() {
        open(dentist)
        fun swipe(left: Boolean) = day(if (left) "Wednesday, December 23, today" else "Friday, January 8, Dentist 3:30 PM")
            .performTouchInput { if (left) swipeLeft(startX = 0f, endX = -600f) else swipeRight(startX = 0f, endX = 600f) }

        swipe(left = true)
        compose.onNodeWithText("January 2027").assertExists()
        swipe(left = false)
        compose.onNodeWithText("December 2026").assertExists()
    }

    @Test
    fun `an alarm added on a day is saved once on that date`() {
        open()
        day("Wednesday, December 30").performClick()
        compose.onNodeWithText("+  Alarm").performClick()
        compose.onNodeWithText("9:00 AM").assertExists()
        compose.onNodeWithText("Wednesday, Dec 30").assertExists()
        compose.onNodeWithText("Name").performTextInput("Passport")
        compose.onNodeWithText("Save").performScrollTo().performClick()

        day("Wednesday, December 30, Passport 9:00 AM").assertIsSelected()
        val saved = Store.settings(context).active.single { it.name == "Passport" }
        assertEquals(LocalDate.of(2026, 12, 30) to LocalTime.of(9, 0), saved.date to saved.ringAt)
    }

    @Test
    fun `a time that has passed is refused`() {
        open()
        compose.onNodeWithText("+  Alarm").performClick()
        compose.onNodeWithText("12:00 PM").assertExists()
        now = now.withHour(12).withMinute(1)
        compose.onNodeWithText("Save").performScrollTo().performClick()

        compose.onNodeWithText("That time has already passed. Pick a later time or date.").assertExists()
        assertEquals(2, Store.settings(context).active.size)
    }

    @Test
    fun `nothing can be added on a day that is over`() {
        open()
        day("Tuesday, December 22").performClick()

        compose.onNodeWithText("+  Alarm").assertDoesNotExist()
    }
}
