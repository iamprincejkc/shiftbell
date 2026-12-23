package space.iamjkc.shiftbell

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import space.iamjkc.shiftbell.core.AlarmTone

/**
 * The PC app's colours, so both alarms look like the same product. The night colours are the ringing screen's,
 * which is dark whatever the system theme; the ones read from [LocalThemeColors] follow the theme.
 */
object Palette {
    val Night = Color(0xFF0B0D12)
    val NightCard = Color(0xFF141821)
    val NightLine = Color(0xFF262B36)
    val NightButton = Color(0xFF1C212C)
    val OnNight = Color(0xFFF4F5F7)
    val OnNightSoft = Color(0xFFB9BEC9)
    val OnNightFaint = Color(0xFF6E7482)

    val Amber = Color(0xFFF5A623)
    val Blue = Color(0xFF6CA8FF)
    val Red = Color(0xFFFF5A5F)
    val Violet = Color(0xFFB18CFF)

    /** Text on amber, blue, red or violet, which are the same in both themes. */
    val OnAccent = Color(0xFF14161C)

    val Paper: Color @Composable @ReadOnlyComposable get() = LocalThemeColors.current.paper
    val Card: Color @Composable @ReadOnlyComposable get() = LocalThemeColors.current.card
    val Line: Color @Composable @ReadOnlyComposable get() = LocalThemeColors.current.line
    val Ink: Color @Composable @ReadOnlyComposable get() = LocalThemeColors.current.ink
    val InkSoft: Color @Composable @ReadOnlyComposable get() = LocalThemeColors.current.inkSoft
    val InkFaint: Color @Composable @ReadOnlyComposable get() = LocalThemeColors.current.inkFaint

    /** Text on [Ink]: the filled buttons, the selected days and the switch thumb. */
    val OnInk: Color @Composable @ReadOnlyComposable get() = LocalThemeColors.current.onInk
    val Good: Color @Composable @ReadOnlyComposable get() = LocalThemeColors.current.good
    val Notice: Color @Composable @ReadOnlyComposable get() = LocalThemeColors.current.notice
    val NoticeLine: Color @Composable @ReadOnlyComposable get() = LocalThemeColors.current.noticeLine

    fun accent(tone: AlarmTone): Color = when (tone) {
        AlarmTone.TimeIn -> Amber
        AlarmTone.TimeOut -> Blue
        AlarmTone.Custom -> Violet
        AlarmTone.Late -> Red
    }
}
