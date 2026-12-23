using System.Globalization;
using Shiftbell.Core;

namespace Shiftbell.Core.Tests;

public class AlarmCalendarTests
{
    // Wednesday 2026-12-23, 11:30.
    private static readonly DateOnly Today = new(2026, 12, 23);
    private static readonly DateTime Now = Today.ToDateTime(new TimeOnly(11, 30));

    private static Alarm Once(string id, DateOnly date, int hour, string name = "Dentist") => new()
    {
        Id = id, Name = name, RingAt = new TimeOnly(hour, 0), Date = date, Days = Alarm.Weekdays, Strict = false,
    };

    private static ShiftbellSettings With(params Alarm[] alarms) =>
        new ShiftbellSettings { Alarms = [Alarm.TimeIn(), Alarm.TimeOut(), .. alarms] }.Normalized();

    private static ShiftbellState State() => new() { ArmedSince = Now.AddDays(-200) };

    private static OneTimeAlarm Only(ShiftbellSettings settings, ShiftbellState state, DateOnly date) =>
        Assert.Single(AlarmCalendar.On(settings, state, date, Now));

    [Theory]
    [InlineData(2026, 12, 5, "2026-11-30", "2027-01-03")] // Starts on a Tuesday.
    [InlineData(2027, 2, 4, "2027-02-01", "2027-02-28")] // Exactly four Monday-to-Sunday weeks.
    [InlineData(2026, 8, 6, "2026-07-27", "2026-09-06")] // Starts on a Saturday, so it needs six.
    public void A_month_is_whole_weeks_from_monday_to_sunday(int year, int month, int weeks, string from, string to)
    {
        var days = AlarmCalendar.Month(With(), State(), new DateOnly(year, month, 17), Now);

        Assert.Equal(weeks * 7, days.Count);
        Assert.Equal(from, days[0].Date.ToString("O", CultureInfo.InvariantCulture));
        Assert.Equal(to, days[^1].Date.ToString("O", CultureInfo.InvariantCulture));
        Assert.Equal(DateTime.DaysInMonth(year, month), days.Count(d => d.InMonth));
        Assert.All(days, d => Assert.Equal(d.Date.Month == month, d.InMonth));
    }

    [Fact]
    public void Only_one_time_alarms_show_on_their_date_in_ring_order()
    {
        var settings = With(Once("b", Today, 15, "Call"), Once("a", Today, 13), Once("c", Today.AddDays(1), 9), Once("d", Today, 14) with { Deleted = true });

        var days = AlarmCalendar.Month(settings, State(), Today, Now);

        Assert.Equal(["Dentist", "Call"], days.Single(d => d.Date == Today).Alarms.Select(a => a.Alarm.Name));
        Assert.Equal(3, days.Sum(d => d.Alarms.Count));
    }

    [Theory]
    [InlineData(0, 12, "Rings today")]
    [InlineData(1, 9, "Rings tomorrow")]
    [InlineData(9, 9, "Rings in 9 days")]
    public void An_alarm_still_to_come_says_when(int daysAhead, int hour, string detail)
    {
        var date = Today.AddDays(daysAhead);
        var shown = Only(With(Once("a", date, hour)), State(), date);

        Assert.Equal((OneTimeStatus.Upcoming, detail), (shown.Status, shown.Detail));
    }

    [Fact]
    public void A_confirmed_alarm_says_when_it_was_done_even_if_turned_off_after()
    {
        var state = State();
        state.Acknowledge("a", Today, Today.ToDateTime(new TimeOnly(10, 2)));

        var shown = Only(With(Once("a", Today, 10) with { Enabled = false }), state, Today);

        Assert.Equal((OneTimeStatus.Done, "Done at 10:02 AM"), (shown.Status, shown.Detail));
    }

    [Fact]
    public void A_passed_alarm_nobody_confirmed_says_so_until_the_history_is_gone()
    {
        var kept = Today.AddDays(-ShiftbellState.KeepDays);
        var forgotten = kept.AddDays(-1);

        Assert.Equal(OneTimeStatus.NotConfirmed, Only(With(Once("a", Today, 10)), State(), Today).Status);
        Assert.Equal(OneTimeStatus.NotConfirmed, Only(With(Once("a", kept, 10)), State(), kept).Status);
        Assert.Equal(OneTimeStatus.Past, Only(With(Once("a", forgotten, 10)), State(), forgotten).Status);
    }

    [Fact]
    public void Off_day_off_and_snoozed_alarms_say_so()
    {
        var state = State();
        Assert.Equal(OneTimeStatus.Off, Only(With(Once("a", Today, 15) with { Enabled = false }), state, Today).Status);

        state.Snooze("a", Today, Now.AddMinutes(5));
        Assert.Equal("Snoozed until 11:35 AM", Only(With(Once("a", Today, 11)), state, Today).Detail);

        state.SetDayOff(Today, true, Now);
        Assert.Equal(OneTimeStatus.DayOff, Only(With(Once("a", Today, 15)), state, Today).Status);
    }

    [Fact]
    public void Opening_a_month_selects_today_then_its_first_alarm_then_the_first()
    {
        var settings = With(Once("a", new DateOnly(2027, 1, 20), 9), Once("b", new DateOnly(2027, 1, 8), 9));

        Assert.Equal(Today, AlarmCalendar.DayToShow(settings, new DateOnly(2026, 12, 1), Today));
        Assert.Equal(new DateOnly(2027, 1, 8), AlarmCalendar.DayToShow(settings, new DateOnly(2027, 1, 31), Today));
        Assert.Equal(new DateOnly(2027, 2, 1), AlarmCalendar.DayToShow(settings, new DateOnly(2027, 2, 9), Today));
    }

    [Fact]
    public void A_new_alarm_starts_at_a_time_that_can_still_ring()
    {
        var late = Today.ToDateTime(new TimeOnly(23, 10));

        Assert.Equal(new TimeOnly(12, 0), AlarmCalendar.SuggestedTime(Today, Now));
        Assert.Equal(new TimeOnly(23, 59), AlarmCalendar.SuggestedTime(Today, late));
        Assert.Equal(new TimeOnly(9, 0), AlarmCalendar.SuggestedTime(Today.AddDays(3), late));
    }

    [Fact]
    public void Only_a_one_time_alarm_can_be_over()
    {
        Assert.True(Once("a", Today, 11).IsOver(Now));
        Assert.False(Once("a", Today, 12).IsOver(Now));
        Assert.False(Alarm.TimeIn().IsOver(Now));
    }

    [Fact]
    public void Titles_read_like_a_calendar()
    {
        Assert.Equal("December 2026", AlarmCalendar.MonthTitle(Today));
        Assert.Equal("Wednesday, December 23", AlarmCalendar.DayTitle(Today));
    }
}
