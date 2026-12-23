using System.Globalization;
using System.Windows;
using System.Windows.Controls;
using System.Windows.Media;
using System.Windows.Threading;
using Shiftbell.Core;

namespace Shiftbell;

/// <summary>
/// The Calendar page: the one-time alarms by date. One selected day drives everything, the month shown included, so
/// moving to another month, clicking a neighbouring month's day and saving onto another date all just select a day.
/// </summary>
internal sealed partial class SettingsWindow
{
    /// <summary>Names that fit in a day's cell; with more alarms than this, the last line counts the rest.</summary>
    private const int CellLines = 2;

    private DateOnly _selectedDay;
    private IReadOnlyList<CalendarDay> _month = [];

    /// <summary>What is drawn, so a refresh that changes nothing leaves hover, focus and a click in progress alone.</summary>
    private string _calendarShown = "";

    /// <summary>
    /// Redraws the calendar if anything on it changed. <paramref name="now"/> is passed in because "today", "Rings
    /// tomorrow" and "Not confirmed" move with the clock while the window stays open.
    /// </summary>
    private void DrawCalendar(DateTime now)
    {
        var today = DateOnly.FromDateTime(now);
        _month = AlarmCalendar.Month(_settings, _state, _selectedDay, now);
        var shown = string.Join('\n', _month.SelectMany(d => d.Alarms).Select(a => $"{a.Alarm} {a.Detail}").Prepend($"{today:O} {_month[0].Date:O}"));
        if (shown == _calendarShown)
        {
            return;
        }

        _calendarShown = shown;
        MonthTitle.Text = AlarmCalendar.MonthTitle(_selectedDay);

        var hadFocus = MonthGrid.IsKeyboardFocusWithin;
        MonthGrid.Children.Clear();
        foreach (var day in _month)
        {
            MonthGrid.Children.Add(Cell(day, today));
        }

        if (hadFocus)
        {
            Dispatcher.BeginInvoke(() => SelectedCell()?.Focus(), DispatcherPriority.Loaded);
        }

        DrawDay(now);
    }

    /// <summary>The selected day's alarms, under the month.</summary>
    private void DrawDay(DateTime now)
    {
        var alarms = _month.First(d => d.Date == _selectedDay).Alarms;
        DayTitle.Text = AlarmCalendar.DayTitle(_selectedDay);
        AddOnDayButton.Visibility = _selectedDay >= DateOnly.FromDateTime(now) ? Visibility.Visible : Visibility.Collapsed;
        DayEmpty.Visibility = alarms.Count == 0 ? Visibility.Visible : Visibility.Collapsed;

        DayAlarms.Children.Clear();
        foreach (var once in alarms)
        {
            DayAlarms.Children.Add(Row(once.Alarm, once.Detail, dimmed: once.Status != OneTimeStatus.Upcoming, canSwitch: !once.Alarm.IsOver(now)));
        }
    }

    private RadioButton? SelectedCell() => MonthGrid.Children.OfType<RadioButton>().FirstOrDefault(c => c.IsChecked == true);

    private RadioButton Cell(CalendarDay day, DateOnly today)
    {
        var isToday = day.Date == today;
        var number = new Border
        {
            MinWidth = 22,
            Height = 22,
            CornerRadius = new CornerRadius(11),
            HorizontalAlignment = HorizontalAlignment.Left,
            Background = isToday ? new SolidColorBrush(Accent(AlarmRole.TimeIn)) : Brushes.Transparent,
            Child = new TextBlock
            {
                Text = day.Date.Day.ToString(CultureInfo.InvariantCulture),
                FontSize = 12,
                FontWeight = isToday ? FontWeights.SemiBold : FontWeights.Normal,
                HorizontalAlignment = HorizontalAlignment.Center,
                VerticalAlignment = VerticalAlignment.Center,
            },
        };
        if (isToday)
        {
            ((TextBlock)number.Child).Foreground = new SolidColorBrush(Color.FromRgb(0x1A, 0x1A, 0x1A));
        }

        var content = new StackPanel();
        content.Children.Add(number);
        var named = day.Alarms.Count > CellLines ? CellLines - 1 : day.Alarms.Count;
        // What is still to come first, so a finished alarm never hides it behind the count.
        foreach (var once in day.Alarms.OrderBy(a => a.Status != OneTimeStatus.Upcoming).Take(named))
        {
            content.Children.Add(Chip(once));
        }

        if (day.Alarms.Count > named)
        {
            content.Children.Add(new TextBlock { Text = $"+{day.Alarms.Count - named} more", FontSize = 11, Margin = new Thickness(5, 2, 0, 0), Opacity = 0.7 });
        }

        var cell = new RadioButton
        {
            Style = (Style)Resources["DayCell"],
            Content = content,
            IsChecked = day.Date == _selectedDay,
            Opacity = day.InMonth ? 1 : 0.45,
            ToolTip = day.Alarms.Count == 0 ? null : string.Join('\n', day.Alarms.Select(a => $"{AlarmCopy.Time(a.Alarm.RingAt)}  {a.Alarm.Name}")),
        };
        cell.Checked += (_, _) => SelectDay(day.Date);
        AutomationPropertiesHelper.Name(cell, string.Join(", ",
            day.Alarms.Select(a => $"{a.Alarm.Name} {AlarmCopy.Time(a.Alarm.RingAt)}").Prepend(AlarmCalendar.DayTitle(day.Date) + (isToday ? ", today" : ""))));
        return cell;
    }

    private static Border Chip(OneTimeAlarm once)
    {
        var accent = Accent(once.Alarm.Role);
        return new Border
        {
            Background = new SolidColorBrush(Color.FromArgb(0x4D, accent.R, accent.G, accent.B)),
            CornerRadius = new CornerRadius(3),
            Padding = new Thickness(5, 0, 4, 1),
            Margin = new Thickness(0, 2, 0, 0),
            Opacity = once.Status == OneTimeStatus.Upcoming ? 1 : 0.55,
            Child = new TextBlock { Text = once.Alarm.Name, FontSize = 11, TextTrimming = TextTrimming.CharacterEllipsis },
        };
    }

    private void SelectDay(DateOnly date)
    {
        _selectedDay = date;
        var now = DateTime.Now;
        var cell = _month.FirstOrDefault(d => d.Date == date);
        if (cell is { InMonth: true })
        {
            DrawDay(now);
        }
        else
        {
            DrawCalendar(now);
        }
    }

    /// <summary>Selects a day from outside the grid: the arrows, Today, or an alarm just saved onto another date.</summary>
    private void ShowDay(DateOnly date)
    {
        _selectedDay = date;
        _calendarShown = "";
        DrawCalendar(DateTime.Now);
    }

    private void ShowMonth(int step)
    {
        var month = new DateOnly(_selectedDay.Year, _selectedDay.Month, 1).AddMonths(step);
        ShowDay(AlarmCalendar.DayToShow(_settings, month, DateOnly.FromDateTime(DateTime.Now)));
    }

    private void OnPreviousMonth(object sender, RoutedEventArgs e) => ShowMonth(-1);

    private void OnNextMonth(object sender, RoutedEventArgs e) => ShowMonth(1);

    private void OnToday(object sender, RoutedEventArgs e) => ShowDay(DateOnly.FromDateTime(DateTime.Now));

    private void OnAddOnDay(object sender, RoutedEventArgs e) => Edit(
        new Alarm
        {
            Id = Alarm.NewId(), Date = _selectedDay, RingAt = AlarmCalendar.SuggestedTime(_selectedDay, DateTime.Now), Days = Alarm.Weekdays, Strict = false,
        },
        isNew: true);
}
