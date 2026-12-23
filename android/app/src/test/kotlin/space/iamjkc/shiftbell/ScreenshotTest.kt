package space.iamjkc.shiftbell

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import space.iamjkc.shiftbell.core.Alarm
import space.iamjkc.shiftbell.core.DueAlarm
import space.iamjkc.shiftbell.core.ShiftbellSettings
import space.iamjkc.shiftbell.core.ShiftbellState
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * The phone screenshots in the README, drawn on the JVM by Robolectric. Not a behaviour test.
 * Record with `gradlew :app:recordRoborazziDebug`; files land in docs/screenshots/phone.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w412dp-h915dp-xxhdpi")
class ScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private val settings = ShiftbellSettings().normalized()

    // A Wednesday, so every screenshot shows the default schedule.
    private val day = LocalDate.of(2026, 10, 28)
    private val link = "https://hr.example.com/attendance"

    private fun session(alarm: Alarm, deadline: LocalTime?, snoozesLeft: Int = 2) =
        RingSession(DueAlarm(alarm, day, day.atTime(alarm.ringAt), deadline?.let { day.atTime(it) }, snoozesLeft), settings, isTest = false)

    private fun render(session: RingSession, at: LocalDateTime, name: String) {
        compose.setContent {
            AlarmScreen(session, onConfirm = {}, onSnooze = {}, onStepAside = {}, onOpenAttendance = {}, clock = { at })
        }
        compose.onRoot().captureRoboImage("../../docs/screenshots/phone/$name.png")
    }

    @Test
    fun timeIn() = render(session(Alarm.timeIn().copy(link = link), LocalTime.of(8, 0)), day.atTime(7, 47), "alarm-time-in")

    @Test
    fun late() = render(session(Alarm.timeIn().copy(link = link), LocalTime.of(8, 0), snoozesLeft = 0), day.atTime(8, 14), "alarm-late")

    @Test
    fun custom() = render(session(STANDUP, null), day.atTime(10, 1), "alarm-custom")

    @Test
    fun calendar() = renderCalendar("../../docs/screenshots/phone/calendar.png")

    @Test
    @Config(qualifiers = "+night")
    fun calendarDark() = renderCalendar("build/dark/calendar.png")

    /** One alarm in every state, on a fixed date: done, still to come, off, and one nobody confirmed. */
    private fun renderCalendar(path: String) {
        val today = LocalDate.of(2026, 10, 14)
        val now = today.atTime(11, 30)
        fun once(id: String, name: String, date: LocalDate, hour: Int, minute: Int = 0) =
            Alarm(id = id, name = name, date = date, ringAt = LocalTime.of(hour, minute), strict = false)
        val shown = ShiftbellSettings(
            alarms = listOf(
                Alarm.timeIn(), Alarm.timeOut(),
                once("done", "Demo call", today, 10), once("today", "Dentist", today, 15, 30), once("off", "Gym", today, 18).copy(enabled = false),
                once("missed", "Car service", today.minusDays(6), 9), once("next", "Client review", today.plusDays(5), 14),
                once("trip", "Airport pickup", today.plusDays(9), 6, 15), once("bill", "Pay rent", today.plusDays(9), 9),
            ),
        ).normalized()
        val state = ShiftbellState(armedSince = now.minusDays(30)).acknowledge("done", today, today.atTime(10, 2))
        compose.setContent {
            ShiftbellTheme {
                CalendarScreen(shown, state, now, today, onSelect = {}, onBack = {}, onToggle = { _, _ -> }, onEdit = {}, onAdd = {})
            }
        }
        compose.onRoot().captureRoboImage(path)
    }
}

private val STANDUP = Alarm(
    id = "standup0", name = "Standup", ringAt = LocalTime.of(10, 0), days = Alarm.WEEKDAYS, strict = false,
    link = "https://meet.example.com/standup", updatedAt = LocalDateTime.of(2026, 10, 28, 9, 0),
)

/** Home, the alarm editor and Settings, as they open with time in, time out and a standup. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w412dp-h915dp-xxhdpi")
class HomeScreenshotTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Before
    fun seed() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        Store.saveSettings(context, ShiftbellSettings().normalized().with(STANDUP))
        compose.activityRule.scenario.recreate()
    }

    @Test
    fun home() = renderHome("../../docs/screenshots/phone/home.png")

    @Test
    @Config(qualifiers = "+night")
    fun homeDark() = renderHome("../../docs/screenshots/phone/home-dark.png")

    private fun renderHome(path: String) {
        compose.waitForIdle()
        compose.onRoot().captureRoboImage(path)
    }

    @Test
    fun editor() = renderEditor("../../docs/screenshots/phone/editor.png")

    @Test
    @Config(qualifiers = "+night")
    fun editorDark() = renderEditor("build/dark/editor.png")

    private fun renderEditor(path: String) {
        compose.onNodeWithText("Standup · Mon–Fri").performClick()
        compose.waitForIdle()
        compose.onRoot().captureRoboImage(path)
    }

    @Test
    fun settings() = renderSettings("../../docs/screenshots/phone/settings.png")

    @Test
    @Config(qualifiers = "+night")
    fun settingsDark() = renderSettings("build/dark/settings.png")

    private fun renderSettings(path: String) {
        compose.onNodeWithContentDescription("Settings").performClick()
        compose.waitForIdle()
        compose.onRoot().captureRoboImage(path)
    }
}
