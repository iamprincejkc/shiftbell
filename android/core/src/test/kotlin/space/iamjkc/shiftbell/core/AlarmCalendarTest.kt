package space.iamjkc.shiftbell.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth

/** The same cases as the PC's AlarmCalendarTests, so both calendars say the same thing about an alarm. */
class AlarmCalendarTest {
    // Wednesday 2026-12-23, 11:30.
    private val today = LocalDate.of(2026, 12, 23)
    private val now: LocalDateTime = today.atTime(11, 30)
    private val state = ShiftbellState(armedSince = now.minusDays(200))

    private fun once(id: String, date: LocalDate, hour: Int, name: String = "Dentist") =
        Alarm(id = id, name = name, ringAt = LocalTime.of(hour, 0), date = date, days = Alarm.WEEKDAYS, strict = false)

    private fun with(vararg alarms: Alarm) = ShiftbellSettings(alarms = listOf(Alarm.timeIn(), Alarm.timeOut()) + alarms).normalized()

    private fun only(settings: ShiftbellSettings, state: ShiftbellState, date: LocalDate) = AlarmCalendar.on(settings, state, date, now).single()

    private fun assertMonth(month: YearMonth, weeks: Int, from: String, to: String) {
        val days = AlarmCalendar.month(with(), state, month, now)
        assertEquals(weeks * 7, days.size)
        assertEquals(LocalDate.parse(from), days.first().date)
        assertEquals(LocalDate.parse(to), days.last().date)
        assertEquals(month.lengthOfMonth(), days.count { it.inMonth })
    }

    @Test
    fun `a month is whole weeks from monday to sunday`() {
        assertMonth(YearMonth.of(2026, 12), 5, "2026-11-30", "2027-01-03")
        assertMonth(YearMonth.of(2027, 2), 4, "2027-02-01", "2027-02-28")
        assertMonth(YearMonth.of(2026, 8), 6, "2026-07-27", "2026-09-06")
    }

    @Test
    fun `only one time alarms show on their date in ring order`() {
        val settings = with(once("b", today, 15, "Call"), once("a", today, 13), once("c", today.plusDays(1), 9), once("d", today, 14).copy(deleted = true))

        val days = AlarmCalendar.month(settings, state, YearMonth.from(today), now)

        assertEquals(listOf("Dentist", "Call"), days.single { it.date == today }.alarms.map { it.alarm.name })
        assertEquals(3, days.sumOf { it.alarms.size })
    }

    @Test
    fun `an alarm still to come says when`() {
        for ((days, hour, detail) in listOf(Triple(0L, 12, "Rings today"), Triple(1L, 9, "Rings tomorrow"), Triple(9L, 9, "Rings in 9 days"))) {
            val date = today.plusDays(days)
            val shown = only(with(once("a", date, hour)), state, date)
            assertEquals(OneTimeStatus.Upcoming to detail, shown.status to shown.detail)
        }
    }

    @Test
    fun `a confirmed alarm says when it was done even if turned off after`() {
        val done = state.acknowledge("a", today, today.atTime(10, 2))

        val shown = only(with(once("a", today, 10).copy(enabled = false)), done, today)

        assertEquals(OneTimeStatus.Done to "Done at 10:02 AM", shown.status to shown.detail)
    }

    @Test
    fun `a passed alarm nobody confirmed says so until the history is gone`() {
        val kept = today.minusDays(ShiftbellState.KEEP_DAYS)
        val forgotten = kept.minusDays(1)

        assertEquals(OneTimeStatus.NotConfirmed, only(with(once("a", today, 10)), state, today).status)
        assertEquals(OneTimeStatus.NotConfirmed, only(with(once("a", kept, 10)), state, kept).status)
        assertEquals(OneTimeStatus.Past, only(with(once("a", forgotten, 10)), state, forgotten).status)
    }

    @Test
    fun `off day off and snoozed alarms say so`() {
        assertEquals(OneTimeStatus.Off, only(with(once("a", today, 15).copy(enabled = false)), state, today).status)
        assertEquals("Snoozed until 11:35 AM", only(with(once("a", today, 11)), state.snooze("a", today, now.plusMinutes(5)), today).detail)
        assertEquals(OneTimeStatus.DayOff, only(with(once("a", today, 15)), state.setDayOff(today, true, now), today).status)
    }

    @Test
    fun `opening a month selects today then its first alarm then the first`() {
        val settings = with(once("a", LocalDate.of(2027, 1, 20), 9), once("b", LocalDate.of(2027, 1, 8), 9))

        assertEquals(today, AlarmCalendar.dayToShow(settings, YearMonth.of(2026, 12), today))
        assertEquals(LocalDate.of(2027, 1, 8), AlarmCalendar.dayToShow(settings, YearMonth.of(2027, 1), today))
        assertEquals(LocalDate.of(2027, 2, 1), AlarmCalendar.dayToShow(settings, YearMonth.of(2027, 2), today))
    }

    @Test
    fun `a new alarm starts at a time that can still ring`() {
        val late = today.atTime(23, 10)

        assertEquals(LocalTime.of(12, 0), AlarmCalendar.suggestedTime(today, now))
        assertEquals(LocalTime.of(23, 59), AlarmCalendar.suggestedTime(today, late))
        assertEquals(LocalTime.of(9, 0), AlarmCalendar.suggestedTime(today.plusDays(3), late))
    }

    @Test
    fun `only a one time alarm can be over`() {
        assertTrue(once("a", today, 11).isOver(now))
        assertFalse(once("a", today, 12).isOver(now))
        assertFalse(Alarm.timeIn().isOver(now))
    }

    @Test
    fun `titles read like a calendar`() {
        assertEquals("December 2026", AlarmCalendar.monthTitle(YearMonth.from(today)))
        assertEquals("Wednesday, December 23", AlarmCalendar.dayTitle(today))
    }
}
