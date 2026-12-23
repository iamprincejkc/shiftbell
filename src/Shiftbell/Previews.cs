using System.IO;
using System.Windows;
using System.Windows.Media;
using System.Windows.Media.Imaging;
using Shiftbell.Core;

namespace Shiftbell;

/// <summary>
/// `Shiftbell.exe --render-previews &lt;folder&gt;` draws every alarm state and the settings pages to PNG without showing
/// anything on screen, playing a sound or touching the volume, so the design can be reviewed on a machine someone is using.
/// </summary>
internal static class Previews
{
    public static void Render(string folder)
    {
        Directory.CreateDirectory(folder);
        var day = DateOnly.FromDateTime(DateTime.Now);
        DateTime At(int h, int m) => day.ToDateTime(new TimeOnly(h, m));

        var settings = new ShiftbellSettings().Normalized();
        const string link = "https://hr.example.com/attendance";
        var timeIn = new DueAlarm(Alarm.TimeIn() with { Link = link }, day, At(7, 45), At(8, 0), 2);
        var timeOut = new DueAlarm(Alarm.TimeOut() with { Link = link }, day, At(17, 0), null, 2);
        var standup = new DueAlarm(
            new Alarm { Id = "standup0", Name = "Standup", RingAt = new TimeOnly(10, 0), Days = Alarm.Weekdays, Strict = false, Link = "https://meet.example.com/standup" },
            day, At(10, 0), null, 2);

        RenderFull(folder, "full-time-in", timeIn, settings, At(7, 47), primary: true);
        RenderFull(folder, "full-time-in-no-link", timeIn with { Alarm = timeIn.Alarm with { Link = "" } }, settings, At(7, 47), primary: true);
        RenderFull(folder, "full-late", timeIn with { SnoozesLeft = 0 }, settings, At(8, 14), primary: true);
        RenderFull(folder, "full-time-out", timeOut, settings, At(17, 6), primary: true);
        RenderFull(folder, "full-custom", standup, settings, At(10, 1), primary: true);
        RenderFull(folder, "full-secondary", timeIn, settings, At(7, 47), primary: false);
        RenderFull(folder, "full-no-typing", timeOut with { Alarm = timeOut.Alarm with { Strict = false } }, settings, At(17, 0), primary: true);
        RenderDock(folder, "dock-time-in", timeIn, settings, At(7, 48));

        var light = Color.FromRgb(0xF3, 0xF3, 0xF3);
        var dark = Color.FromRgb(0x20, 0x20, 0x20);
        RenderSettings(folder, "alarms-dark", ThemeMode.Dark, dark, 760, 640, calendar: false);
        RenderSettings(folder, "general-light", ThemeMode.Light, light, 760, 740, calendar: false, general: true);
        RenderSettings(folder, "general-dark", ThemeMode.Dark, dark, 760, 740, calendar: false, general: true);
        RenderSettings(folder, "calendar-light", ThemeMode.Light, light, 760, 900, calendar: true);
        RenderSettings(folder, "calendar-dark", ThemeMode.Dark, dark, 760, 900, calendar: true);
        RenderSettings(folder, "calendar-wide", ThemeMode.Dark, dark, 1280, 760, calendar: true);
    }

    /// <summary>
    /// The settings window: its alarm list, its General page, or its Calendar page with one alarm in every state. A window takes its theme only once it
    /// is shown, so it is shown far outside every screen, without focus or a taskbar button, and closed again.
    /// </summary>
    private static void RenderSettings(string folder, string name, ThemeMode theme, Color background, int width, int height, bool calendar, bool general = false)
    {
        var now = new DateTime(2026, 10, 14, 11, 30, 0);
        var today = DateOnly.FromDateTime(now);
        static Alarm Once(string id, string name, DateOnly date, int hour, int minute = 0) => new()
        {
            Id = id, Name = name, Date = date, RingAt = new TimeOnly(hour, minute), Strict = false,
        };

        const string link = "https://hr.example.com/attendance";
        Alarm[] daily = [Alarm.TimeIn() with { Link = link }, Alarm.TimeOut() with { Link = link }];
        var standup = new Alarm
        {
            Id = "standup", Name = "Standup", RingAt = new TimeOnly(10, 0), Days = Alarm.Weekdays, Strict = false, Link = "https://meet.example.com/standup",
        };
        Alarm[] dated =
        [
            Once("done", "Demo call", today, 10), Once("today", "Dentist", today, 15, 30), Once("off", "Gym", today, 18) with { Enabled = false },
            Once("missed", "Car service", today.AddDays(-6), 9), Once("next", "Client review", today.AddDays(5), 14),
            Once("trip", "Airport pickup", today.AddDays(9), 6, 15), Once("bill", "Pay rent", today.AddDays(9), 9),
        ];
        var settings = new ShiftbellSettings { Alarms = calendar ? [.. daily, .. dated] : [.. daily, standup] }.Normalized();
        var state = new ShiftbellState();
        state.Acknowledge("done", today, now.AddMinutes(-88));

        // On the app, as the theme setting does it.
        Application.Current.ThemeMode = theme;
        var window = new SettingsWindow(settings with { Theme = theme == ThemeMode.Dark ? AppTheme.Dark : AppTheme.Light }, state, general ? null : SettingsWindow.RegistrationSkipped, now)
        {
            Width = width, Height = height, WindowStartupLocation = WindowStartupLocation.Manual,
            Left = -20000, Top = -20000, ShowActivated = false, ShowInTaskbar = false,
        };
        if (calendar)
        {
            window.OpenCalendar();
        }
        else if (general)
        {
            window.OpenGeneral();
        }

        window.Show();
        var content = (FrameworkElement)window.Content;
        Save(content, (int)content.ActualWidth, (int)content.ActualHeight, Path.Combine(folder, name + ".png"), background);
        window.Close();
    }

    private static void RenderFull(string folder, string name, DueAlarm alarm, ShiftbellSettings settings, DateTime now, bool primary)
    {
        var window = Build(alarm, settings, now, primary, "");
        window.ShowFullLayoutForPreview();
        Save(window.PreviewRoot, 1920, 1080, Path.Combine(folder, name + ".png"));
    }

    private static void RenderDock(string folder, string name, DueAlarm alarm, ShiftbellSettings settings, DateTime now)
    {
        var window = Build(alarm, settings, now, primary: true, "· full screen again in 2:41");
        window.ShowDockLayoutForPreview();
        Save(window.PreviewRoot, 560, 112, Path.Combine(folder, name + ".png"));
    }

    private static AlarmWindow Build(DueAlarm alarm, ShiftbellSettings settings, DateTime now, bool primary, string dock)
    {
        var session = new AlarmSession(alarm, settings, isTest: true, () => now);
        var window = new AlarmWindow(session, primary);
        window.Apply(AlarmCopy.For(alarm, now), AlarmCopy.Snooze(settings, alarm), alarm.SnoozesLeft > 0,
            alarm.Alarm.Link.Length > 0, alarm.Alarm.Strict, dock);
        return window;
    }

    private static void Save(FrameworkElement root, int width, int height, string path, Color? background = null)
    {
        root.Measure(new Size(width, height));
        root.Arrange(new Rect(0, 0, width, height));
        root.UpdateLayout();

        var bitmap = new RenderTargetBitmap(width, height, 96, 96, PixelFormats.Pbgra32);
        var fill = new DrawingVisual();
        using (var dc = fill.RenderOpen())
        {
            dc.DrawRectangle(new SolidColorBrush(background ?? Color.FromRgb(0x0D, 0x10, 0x15)), null, new Rect(0, 0, width, height));
        }

        bitmap.Render(fill);
        bitmap.Render(root);
        var encoder = new PngBitmapEncoder();
        encoder.Frames.Add(BitmapFrame.Create(bitmap));
        using var file = File.Create(path);
        encoder.Save(file);
    }
}
