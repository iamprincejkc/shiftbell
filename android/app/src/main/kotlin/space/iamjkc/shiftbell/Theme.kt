package space.iamjkc.shiftbell

import android.app.UiModeManager
import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import space.iamjkc.shiftbell.core.AppTheme

/** The colours that differ between the light and the dark theme. Read them through [Palette]. */
@Immutable
internal data class ThemeColors(
    val paper: Color,
    val card: Color,
    val line: Color,
    val ink: Color,
    val inkSoft: Color,
    val inkFaint: Color,
    val onInk: Color,
    val good: Color,
    val notice: Color,
    val noticeLine: Color,
)

private val Light = ThemeColors(
    paper = Color(0xFFF7F5F0),
    card = Color(0xFFFFFFFF),
    line = Color(0xFFE7E3DA),
    ink = Color(0xFF14161C),
    inkSoft = Color(0xFF5B606B),
    inkFaint = Color(0xFF8D919A),
    onInk = Color(0xFFFFFFFF),
    good = Color(0xFF2E8B57),
    notice = Color(0xFFFFF4DF),
    noticeLine = Color(0xFFF3D9A6),
)

/** The ringing screen's night colours, with the faint text a step lighter: here it is small and sits on cards too. */
private val Dark = ThemeColors(
    paper = Palette.Night,
    card = Palette.NightCard,
    line = Palette.NightLine,
    ink = Palette.OnNight,
    inkSoft = Palette.OnNightSoft,
    inkFaint = Color(0xFF868C9A),
    onInk = Color(0xFF14161C),
    good = Color(0xFF5CCB8F),
    notice = Color(0xFF2A2113),
    noticeLine = Color(0xFF57431D),
)

internal val LocalThemeColors = staticCompositionLocalOf { Light }

/**
 * Tells Android which theme this app runs in. It remembers it, and applies it to the launch screen and the time and
 * date pickers too, so [isSystemInDarkTheme] below already answers for the picked theme.
 */
internal fun applyTheme(context: Context, theme: AppTheme) = context.getSystemService(UiModeManager::class.java).setApplicationNightMode(
    when (theme) {
        // Documented as following the sunset, but for one app it only clears the override: back to the system's theme.
        AppTheme.System -> UiModeManager.MODE_NIGHT_AUTO
        AppTheme.Light -> UiModeManager.MODE_NIGHT_NO
        AppTheme.Dark -> UiModeManager.MODE_NIGHT_YES
    },
)

/** Every screen but the ringing one: light or dark, as the system is or as picked in Settings. */
@Composable
internal fun ShiftbellTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val colors = if (dark) Dark else Light
    // What Material draws by itself: field labels, the cursor, outlines, the sheet's handle, a switch that is off.
    val scheme = (if (dark) darkColorScheme() else lightColorScheme()).copy(
        primary = colors.ink,
        onPrimary = colors.onInk,
        background = colors.paper,
        onBackground = colors.ink,
        surface = colors.card,
        onSurface = colors.ink,
        onSurfaceVariant = colors.inkSoft,
        surfaceContainerHighest = colors.line,
        outline = colors.inkFaint,
        outlineVariant = colors.line,
        error = Palette.Red,
    )
    CompositionLocalProvider(LocalThemeColors provides colors) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
