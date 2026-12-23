package space.iamjkc.shiftbell.core

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class OneTimeStatus {
    /** Still to ring, snoozed included. */
    Upcoming,
    Done,

    /** Its time passed and no device confirmed it. */
    NotConfirmed,

    /** Older than the punch history, so whether it was confirmed is no longer known. */
    Past,
    Off,
    DayOff,
}

/** A one-time alarm on its date. [detail] says how it stands: "Rings tomorrow", "Done at 10:02 AM". */
data class OneTimeAlarm(val alarm: Alarm, val date: LocalDate, val status: OneTimeStatus, val detail: String)

/** [inMonth] is false for the days of the neighbouring months that fill the first and last week. */
data class CalendarDay(val date: LocalDate, val inMonth: Boolean, val alarms: List<OneTimeAlarm>)

/**
 * The Calendar screen's content: the alarms that ring once, by date. Repeating alarms are left out, because they
 * would fill every day and hide the ones the screen is for. Pure like [AlarmPlanner]; the PC app mirrors it.
 */
object AlarmCalendar {
    private val MONTH: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US)
    private val DAY: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE, MMMM d", Locale.US)

    /** Every day of the weeks that [month] touches, Monday first: 4 to 6 full weeks. */
    fun month(settings: ShiftbellSettings, state: ShiftbellState, month: YearMonth, now: LocalDateTime): List<CalendarDay> {
        val first = month.atDay(1)
        val last = month.atEndOfMonth()
        val start = first.minusDays(daysIntoWeek(first))
        val end = last.plusDays(6 - daysIntoWeek(last))
        return generateSequence(start) { it.plusDays(1) }
            .takeWhile { it <= end }
            .map { CalendarDay(it, YearMonth.from(it) == month, on(settings, state, it, now)) }
            .toList()
    }

    /** The one-time alarms on a date, in the order they ring. */
    fun on(settings: ShiftbellSettings, state: ShiftbellState, date: LocalDate, now: LocalDateTime): List<OneTimeAlarm> =
        settings.active.filter { it.date == date }.map { describe(state, it, date, now) }

    /** The day to select when a month opens: today, else its first one-time alarm, else the 1st. */
    fun dayToShow(settings: ShiftbellSettings, month: YearMonth, today: LocalDate): LocalDate =
        if (YearMonth.from(today) == month) {
            today
        } else {
            settings.active.mapNotNull { it.date }.filter { YearMonth.from(it) == month }.minOrNull() ?: month.atDay(1)
        }

    /** The time a new alarm on [date] starts from: the next full hour today, 9:00 AM on any other day. */
    fun suggestedTime(date: LocalDate, now: LocalDateTime): LocalTime = when {
        date != now.toLocalDate() -> LocalTime.of(9, 0)
        // After 11 PM the next full hour is tomorrow, which would already be over on today's date.
        now.hour == 23 -> LocalTime.of(23, 59)
        else -> LocalTime.of(now.hour + 1, 0)
    }

    /** "December 2026". */
    fun monthTitle(month: YearMonth): String = MONTH.format(month)

    /** "Wednesday, December 23". */
    fun dayTitle(date: LocalDate): String = DAY.format(date)

    private fun describe(state: ShiftbellState, alarm: Alarm, date: LocalDate, now: LocalDateTime): OneTimeAlarm {
        val day = state.find(date)
        val record = day?.of(alarm.id)
        val today = now.toLocalDate()
        val done = record?.acknowledgedAt
        val snoozed = record?.snoozedUntil
        val (status, detail) = when {
            done != null -> OneTimeStatus.Done to "Done at ${AlarmCopy.time(done)}"
            !alarm.enabled -> OneTimeStatus.Off to "Off"
            day?.dayOff == true -> OneTimeStatus.DayOff to "Day off, does not ring"
            snoozed != null && snoozed > now -> OneTimeStatus.Upcoming to "Snoozed until ${AlarmCopy.time(snoozed)}"
            date.atTime(alarm.ringAt) > now -> OneTimeStatus.Upcoming to ringsIn(date.toEpochDay() - today.toEpochDay())
            date < today.minusDays(ShiftbellState.KEEP_DAYS) -> OneTimeStatus.Past to "Past"
            else -> OneTimeStatus.NotConfirmed to "Not confirmed"
        }
        return OneTimeAlarm(alarm, date, status, detail)
    }

    private fun ringsIn(days: Long): String = when (days) {
        0L -> "Rings today"
        1L -> "Rings tomorrow"
        else -> "Rings in $days days"
    }

    private fun daysIntoWeek(date: LocalDate): Long = (date.dayOfWeek.value - DayOfWeek.MONDAY.value).toLong()
}
