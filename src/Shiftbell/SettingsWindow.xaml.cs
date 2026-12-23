using System.Globalization;
using System.Windows;
using System.Windows.Controls;
using System.Windows.Controls.Primitives;
using System.Windows.Input;
using System.Windows.Media;
using Shiftbell.Core;

namespace Shiftbell;

/// <summary>
/// Alarms, Calendar, General and Devices. Each change is saved as it is made (an alarm when its editor is saved, a general
/// value when its box loses focus), so there is no Save/Cancel bar and closing the window never loses anything.
/// </summary>
internal sealed partial class SettingsWindow : Window
{
    /// <summary>Trial runs (SHIFTBELL_HOME set) never register at startup; that is intended, so nothing is shown.</summary>
    public const string RegistrationSkipped = "skipped for this trial run";

    private ShiftbellSettings _settings;
    private ShiftbellState _state;
    private DateTime _shownAt;
    private string _syncCode = "";

    public SettingsWindow(ShiftbellSettings settings, ShiftbellState state, string? registrationProblem, DateTime now)
    {
        InitializeComponent();
        _settings = settings;
        _state = state;
        _selectedDay = DateOnly.FromDateTime(now);
        foreach (var day in AlarmCalendar.Week)
        {
            WeekHeader.Children.Add(new TextBlock { Text = day.ToString()[..3], Style = (Style)Resources["Hint"], HorizontalAlignment = HorizontalAlignment.Center });
        }

        ShowAlarms(settings, state, now);
        ShowGeneral(settings);
        ShowRegistration(registrationProblem);
    }

    /// <summary>An alarm added, edited, switched on or off, or deleted (as a tombstone).</summary>
    public event Action<Alarm>? AlarmSaved;

    /// <summary>Snooze, catch-up, volume and theme, carried on a settings object.</summary>
    public event Action<ShiftbellSettings>? GeneralSaved;

    /// <summary>Raised with the alarm to ring now as a test, exactly as it is in its editor.</summary>
    public event Action<Alarm>? TestRequested;

    /// <summary>Raised with a new pairing code, or "" to unpair.</summary>
    public event Action<string>? PairingChanged;

    private void OnNav(object sender, RoutedEventArgs e)
    {
        if (AlarmsPage is null)
        {
            return; // Raised once during InitializeComponent, before the pages exist.
        }

        AlarmsPage.Visibility = NavAlarms.IsChecked == true ? Visibility.Visible : Visibility.Collapsed;
        CalendarPage.Visibility = NavCalendar.IsChecked == true ? Visibility.Visible : Visibility.Collapsed;
        GeneralPage.Visibility = NavGeneral.IsChecked == true ? Visibility.Visible : Visibility.Collapsed;
        DevicesPage.Visibility = NavDevices.IsChecked == true ? Visibility.Visible : Visibility.Collapsed;
    }

    /// <summary>For <see cref="Previews"/>: opens on the calendar.</summary>
    public void OpenCalendar() => NavCalendar.IsChecked = true;

    /// <summary>For <see cref="Previews"/>: opens on the general page.</summary>
    public void OpenGeneral() => NavGeneral.IsChecked = true;

    // ----- Alarms -----

    public void ShowAlarms(ShiftbellSettings settings, ShiftbellState state, DateTime now)
    {
        _settings = settings;
        _state = state;
        AlarmList.Children.Clear();
        foreach (var alarm in settings.Active)
        {
            AlarmList.Children.Add(Row(alarm, Summary(alarm), dimmed: !alarm.Enabled));
        }

        _shownAt = default;
        Refresh(state, now);
    }

    /// <summary>
    /// Called on every tick. Once a minute it brings what moves with the clock up to date: the next alarm and the
    /// calendar, confirms made on the alarm screen or the phone included.
    /// </summary>
    public void Refresh(ShiftbellState state, DateTime now)
    {
        if (now.Date == _shownAt.Date && now.Hour == _shownAt.Hour && now.Minute == _shownAt.Minute)
        {
            return;
        }

        _shownAt = now;
        _state = state;
        var next = AlarmPlanner.Next(_settings, state, now);
        NextTime.Text = next is null ? "None" : AlarmCopy.Time(next.At);
        NextDetail.Text = next is null
            ? "No alarm is set."
            : $"{next.Alarm.Name}, {AlarmCopy.Day(next.At, now)}" + (next.Alarm.Deadline is { } due ? $"\ndue by {AlarmCopy.Time(due)}" : "");
        DrawCalendar(now);
    }

    /// <param name="detail">The small line: how it repeats and stops, or how a one-time alarm stands.</param>
    /// <param name="canSwitch">False for an alarm that is over, where on or off means nothing.</param>
    private Border Row(Alarm alarm, string detail, bool dimmed, bool canSwitch = true)
    {
        var bar = new Border { Width = 4, Height = 40, CornerRadius = new CornerRadius(0, 3, 3, 0), Background = new SolidColorBrush(Accent(alarm.Role)), VerticalAlignment = VerticalAlignment.Center };

        var time = new TextBlock { FontSize = 20, FontWeight = FontWeights.SemiBold };
        time.Inlines.Add(new System.Windows.Documents.Run(AlarmCopy.Time(alarm.RingAt)));
        if (alarm.Deadline is { } due)
        {
            var dueBy = new System.Windows.Documents.Run($"   due {AlarmCopy.Time(due)}") { FontSize = 12, FontWeight = FontWeights.Normal };
            dueBy.SetResourceReference(System.Windows.Documents.TextElement.ForegroundProperty, "TextFillColorSecondaryBrush");
            time.Inlines.Add(dueBy);
        }

        var text = new StackPanel { Margin = new Thickness(14, 0, 12, 0), VerticalAlignment = VerticalAlignment.Center };
        text.Children.Add(time);
        text.Children.Add(new TextBlock { Text = alarm.Name });
        // A resource reference, not the brush of the moment: it follows Windows switching between light and dark.
        var small = new TextBlock { Text = detail, FontSize = 12, TextTrimming = TextTrimming.CharacterEllipsis };
        small.SetResourceReference(TextBlock.ForegroundProperty, "TextFillColorSecondaryBrush");
        text.Children.Add(small);

        var toggle = new ToggleButton { Style = (Style)Resources["Switch"], IsChecked = alarm.Enabled, VerticalAlignment = VerticalAlignment.Center, Visibility = canSwitch ? Visibility.Visible : Visibility.Collapsed, ToolTip = alarm.Enabled ? "Turn off" : "Turn on" };
        toggle.Click += (_, e) =>
        {
            e.Handled = true;
            AlarmSaved?.Invoke(alarm with { Enabled = toggle.IsChecked == true });
        };

        var grid = new Grid();
        grid.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });
        grid.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(1, GridUnitType.Star) });
        grid.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });
        grid.Children.Add(bar);
        Grid.SetColumn(text, 1);
        grid.Children.Add(text);
        Grid.SetColumn(toggle, 2);
        grid.Children.Add(toggle);

        var row = new Border { Style = (Style)Resources["Card"], Padding = new Thickness(0, 12, 16, 12), Child = grid, Cursor = Cursors.Hand, Opacity = dimmed ? 0.55 : 1 };
        row.MouseLeftButtonUp += (_, _) => Edit(alarm, isNew: false);
        AutomationPropertiesHelper.Name(row, $"{alarm.Name}, {AlarmCopy.Time(alarm.RingAt)}");
        return row;
    }

    /// <summary>"Mon–Fri · type done · Open attendance".</summary>
    private static string Summary(Alarm alarm)
    {
        var parts = new List<string> { AlarmCopy.Repeat(alarm), alarm.Strict ? "type done" : "Dismiss" };
        if (alarm.Link.Length > 0)
        {
            parts.Add(alarm.Role == AlarmRole.Custom ? "link" : "attendance link");
        }

        return string.Join(" · ", parts);
    }

    private static Color Accent(AlarmRole role) => role switch
    {
        AlarmRole.TimeIn => Color.FromRgb(0xF5, 0xA6, 0x23),
        AlarmRole.TimeOut => Color.FromRgb(0x6C, 0xA8, 0xFF),
        _ => Color.FromRgb(0xB1, 0x8C, 0xFF),
    };

    private void OnAdd(object sender, RoutedEventArgs e)
    {
        var now = DateTime.Now;
        var fresh = new Alarm { Id = Alarm.NewId(), Name = "", RingAt = new TimeOnly(now.Hour, 0).AddHours(1), Days = Alarm.Weekdays, Strict = false };
        Edit(fresh, isNew: true);
    }

    private void Edit(Alarm alarm, bool isNew)
    {
        var editor = new AlarmEditorWindow(alarm, isNew) { Owner = this };
        editor.TestRequested += a => TestRequested?.Invoke(a);
        if (editor.ShowDialog() == true && editor.Result is { } result)
        {
            AlarmSaved?.Invoke(result);
            if (NavCalendar.IsChecked == true && result is { Deleted: false, Date: { } date } && date != _selectedDay)
            {
                ShowDay(date);
            }
        }
    }

    // ----- General -----

    private void ShowGeneral(ShiftbellSettings s)
    {
        SnoozeMinutes.Text = s.SnoozeMinutes.ToString(CultureInfo.InvariantCulture);
        MaxSnoozes.Text = s.MaxSnoozes.ToString(CultureInfo.InvariantCulture);
        CatchUpHours.Text = s.CatchUpHours.ToString(CultureInfo.InvariantCulture);
        MinimumVolume.Text = s.MinimumVolumePercent.ToString(CultureInfo.InvariantCulture);
        ThemeBox.SelectedIndex = (int)s.Theme;
    }

    /// <summary>On its own, so a number still being corrected above never holds the theme back.</summary>
    private void OnThemeChanged(object sender, SelectionChangedEventArgs e)
    {
        var picked = (AppTheme)ThemeBox.SelectedIndex;
        if (picked != _settings.Theme)
        {
            _settings = _settings with { Theme = picked };
            GeneralSaved?.Invoke(_settings);
        }
    }

    private void OnGeneralChanged(object sender, RoutedEventArgs e)
    {
        var errors = new List<string>();

        int Number(TextBox box, string what, int min, int max)
        {
            if (int.TryParse(box.Text.Trim(), NumberStyles.Integer, CultureInfo.InvariantCulture, out var value) && value >= min && value <= max)
            {
                return value;
            }

            errors.Add($"{what} must be a whole number from {min} to {max}.");
            return -1;
        }

        var general = _settings with
        {
            SnoozeMinutes = Number(SnoozeMinutes, "Snooze length", 1, 60),
            MaxSnoozes = Number(MaxSnoozes, "Snoozes", 0, 10),
            CatchUpHours = Number(CatchUpHours, "Missed alarms", 0, 12),
            MinimumVolumePercent = Number(MinimumVolume, "Lowest speaker volume", 0, 100),
        };

        GeneralError.Text = string.Join(Environment.NewLine, errors);
        GeneralError.Visibility = errors.Count > 0 ? Visibility.Visible : Visibility.Collapsed;
        if (errors.Count == 0 && general != _settings)
        {
            _settings = general;
            GeneralSaved?.Invoke(general);
        }
    }

    public void ShowRegistration(string? problem)
    {
        StatusBorder.Visibility = problem == RegistrationSkipped ? Visibility.Collapsed : Visibility.Visible;
        StatusIcon.Text = problem is null ? "" : "";
        StatusIcon.Foreground = new SolidColorBrush(problem is null ? Color.FromRgb(0x3F, 0xB2, 0x7F) : Color.FromRgb(0xF5, 0xA6, 0x23));
        StatusText.Text = problem is null
            ? "Starts when you sign in, comes back within 15 minutes if it is closed, and wakes the PC from sleep 2 minutes before each alarm."
            : $"Starts when you sign in, but the wake-and-restart task could not be set up: {problem}";
    }

    // ----- Devices -----

    /// <summary>Shows the pairing state. The QR code appears only after Pair is pressed, never on open.</summary>
    public void ShowSync(string code, string status)
    {
        _syncCode = code;
        SyncStatusText.Text = status;
        var paired = code.Length > 0;
        PairButton.Content = paired ? "Show pairing code" : "Pair a phone";
        UnpairButton.Visibility = paired ? Visibility.Visible : Visibility.Collapsed;
        if (!paired)
        {
            PairPanel.Visibility = Visibility.Collapsed;
        }
        else if (PairPanel.Visibility == Visibility.Visible)
        {
            ShowCode(code);
        }
    }

    private void ShowCode(string code)
    {
        PairCode.Text = code;
        PairQr.Source = PairingQr.Render(code);
        PairPanel.Visibility = Visibility.Visible;
        Dispatcher.BeginInvoke(() => PairPanel.BringIntoView(), System.Windows.Threading.DispatcherPriority.Loaded);
    }

    private void OnPair(object sender, RoutedEventArgs e)
    {
        if (_syncCode.Length == 0)
        {
            PairingChanged?.Invoke(SyncKeys.NewCode());
        }

        ShowCode(_syncCode);
    }

    private void OnUnpair(object sender, RoutedEventArgs e)
    {
        var answer = MessageBox.Show(
            this,
            "Unpair your phone?\n\nThe PC and the phone will ring and be confirmed separately again. To pair later you scan a new code.",
            "Shiftbell",
            MessageBoxButton.OKCancel,
            MessageBoxImage.Question,
            MessageBoxResult.Cancel);
        if (answer == MessageBoxResult.OK)
        {
            PairingChanged?.Invoke("");
        }
    }

    private void OnCopyCode(object sender, RoutedEventArgs e) => Clipboard.SetText(PairCode.Text);
}

/// <summary>Names a code-built element for screen readers and UI Automation.</summary>
internal static class AutomationPropertiesHelper
{
    public static void Name(DependencyObject element, string name) => System.Windows.Automation.AutomationProperties.SetName(element, name);
}
