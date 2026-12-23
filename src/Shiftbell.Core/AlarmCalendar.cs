using System.Globalization;

namespace Shiftbell.Core;

public enum OneTimeStatus
{
    /// <summary>Still to ring, snoozed included.</summary>
    Upcoming,
    Done,

    /// <summary>Its time passed and no device confirmed it.</summary>
    NotConfirmed,

    /// <summary>Older than the punch history, so whether it was confirmed is no longer known.</summary>
    Past,
    Off,
    DayOff,
}

/// <summary>A one-time alarm on its date. <paramref name="Detail"/> says how it stands: "Rings tomorrow", "Done at 10:02 AM".</summary>
public sealed record OneTimeAlarm(Alarm Alarm, DateOnly Date, OneTimeStatus Status, string Detail);

/// <param name="InMonth">False for the days of the neighbouring months that fill the first and last week.</param>
public sealed record CalendarDay(DateOnly Date, bool InMonth, IReadOnlyList<OneTimeAlarm> Alarms);

/// <summary>
/// The Calendar page's content: the alarms that ring once, by date. Repeating alarms are left out, because they would
/// fill every day and hide the ones the page is for. Pure like <see cref="AlarmPlanner"/>; the phone app mirrors it.
/// </summary>
public static class AlarmCalendar
{
    /// <summary>Monday first, as in the alarm editor.</summary>
    public static readonly IReadOnlyList<DayOfWeek> Week =
    [
        DayOfWeek.Monday, DayOfWeek.Tuesday, DayOfWeek.Wednesday, DayOfWeek.Thursday,
        DayOfWeek.Friday, DayOfWeek.Saturday, DayOfWeek.Sunday,
    ];

    /// <summary>Every day of the weeks that <paramref name="month"/> (any date in it) touches: 4 to 6 full weeks.</summary>
    public static IReadOnlyList<CalendarDay> Month(ShiftbellSettings settings, ShiftbellState state, DateOnly month, DateTime now)
    {
        var first = FirstOf(month);
        var last = first.AddMonths(1).AddDays(-1);
        var start = first.AddDays(-DaysIntoWeek(first));
        var end = last.AddDays(6 - DaysIntoWeek(last));

        var days = new List<CalendarDay>();
        for (var date = start; date <= end; date = date.AddDays(1))
        {
            days.Add(new CalendarDay(date, date >= first && date <= last, On(settings, state, date, now)));
        }

        return days;
    }

    /// <summary>The one-time alarms on a date, in the order they ring.</summary>
    public static IReadOnlyList<OneTimeAlarm> On(ShiftbellSettings settings, ShiftbellState state, DateOnly date, DateTime now) =>
        settings.Active.Where(alarm => alarm.Date == date).Select(alarm => Describe(state, alarm, date, now)).ToArray();

    /// <summary>The day to select when a month opens: today, else its first one-time alarm, else the 1st.</summary>
    public static DateOnly DayToShow(ShiftbellSettings settings, DateOnly month, DateOnly today)
    {
        var first = FirstOf(month);
        if (first == FirstOf(today))
        {
            return today;
        }

        return settings.Active.Select(alarm => alarm.Date).OfType<DateOnly>().Where(date => FirstOf(date) == first)
            .Order().Cast<DateOnly?>().FirstOrDefault() ?? first;
    }

    /// <summary>The time a new alarm on <paramref name="date"/> starts from: the next full hour today, 9:00 AM on any other day.</summary>
    public static TimeOnly SuggestedTime(DateOnly date, DateTime now)
    {
        if (date != DateOnly.FromDateTime(now))
        {
            return new TimeOnly(9, 0);
        }

        // After 11 PM the next full hour is tomorrow, which would already be over on today's date.
        return now.Hour == 23 ? new TimeOnly(23, 59) : new TimeOnly(now.Hour + 1, 0);
    }

    /// <summary>"December 2026".</summary>
    public static string MonthTitle(DateOnly month) => month.ToString("MMMM yyyy", CultureInfo.InvariantCulture);

    /// <summary>"Wednesday, December 23".</summary>
    public static string DayTitle(DateOnly date) => date.ToString("dddd, MMMM d", CultureInfo.InvariantCulture);

    private static OneTimeAlarm Describe(ShiftbellState state, Alarm alarm, DateOnly date, DateTime now)
    {
        var day = state.Find(date);
        var record = day?.Find(alarm.Id);
        var today = DateOnly.FromDateTime(now);
        var (status, detail) =
            record?.AcknowledgedAt is { } done ? (OneTimeStatus.Done, $"Done at {AlarmCopy.Time(done)}")
            : !alarm.Enabled ? (OneTimeStatus.Off, "Off")
            : day is { DayOff: true } ? (OneTimeStatus.DayOff, "Day off, does not ring")
            : record?.SnoozedUntil is { } until && until > now ? (OneTimeStatus.Upcoming, $"Snoozed until {AlarmCopy.Time(until)}")
            : date.ToDateTime(alarm.RingAt) > now ? (OneTimeStatus.Upcoming, RingsIn(date.DayNumber - today.DayNumber))
            : date < today.AddDays(-ShiftbellState.KeepDays) ? (OneTimeStatus.Past, "Past")
            : (OneTimeStatus.NotConfirmed, "Not confirmed");
        return new OneTimeAlarm(alarm, date, status, detail);
    }

    private static string RingsIn(int days) => days switch
    {
        0 => "Rings today",
        1 => "Rings tomorrow",
        _ => $"Rings in {days} days",
    };

    private static DateOnly FirstOf(DateOnly date) => new(date.Year, date.Month, 1);

    private static int DaysIntoWeek(DateOnly date) => ((int)date.DayOfWeek + 6) % 7;
}
