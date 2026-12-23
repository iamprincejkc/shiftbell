package space.iamjkc.shiftbell

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.app.UiModeManager
import android.content.res.Configuration
import android.graphics.Canvas
import android.util.TypedValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.core.graphics.createBitmap
import androidx.core.graphics.get
import androidx.core.view.WindowCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog
import space.iamjkc.shiftbell.core.AppTheme

/** The app is light or dark as the system is, and follows a switch without closing what is open. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w412dp-h915dp-xxhdpi")
class ThemeTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    /** The colour in the corner of the screen. Drawn by hand: captureToImage waits for a frame Robolectric never sends. */
    private fun background(activity: MainActivity): Int {
        compose.waitForIdle()
        val view = activity.window.decorView
        val drawn = createBitmap(view.width, view.height)
        view.draw(Canvas(drawn))
        return drawn[2, 2]
    }

    private fun lightStatusBar(activity: MainActivity) =
        WindowCompat.getInsetsController(activity.window, activity.window.decorView).isAppearanceLightStatusBars

    /** Whether the picker that [open] brings up is light. Opened from the editor, whose sheet has a dark theme of its own. */
    private fun lightPicker(open: String): Boolean {
        compose.onNode(hasText(open) and hasAnyAncestor(isDialog())).performScrollTo().performClick()
        compose.waitForIdle()
        val picker = ShadowDialog.getLatestDialog()
        assertTrue("$open opened ${picker.javaClass.simpleName}", picker is TimePickerDialog || picker is DatePickerDialog)
        val value = TypedValue()
        picker.context.theme.resolveAttribute(android.R.attr.isLightTheme, value, true)
        picker.dismiss()
        return value.data != 0
    }

    private fun ActivityController<MainActivity>.turn(night: Int) {
        val config = Configuration(get().resources.configuration)
        config.uiMode = (config.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or night
        configurationChange(config)
        compose.waitForIdle()
    }

    @Test
    fun `it opens light when the system is light`() {
        val app = Robolectric.buildActivity(MainActivity::class.java).setup()
        assertEquals(0xFFF7F5F0.toInt(), background(app.get()))
        assertTrue(lightStatusBar(app.get()))
    }

    @Test
    @Config(qualifiers = "+night")
    fun `it opens dark when the system is dark`() {
        val app = Robolectric.buildActivity(MainActivity::class.java).setup()
        assertEquals(0xFF0B0D12.toInt(), background(app.get()))
        assertFalse(lightStatusBar(app.get()))
    }

    @Test
    fun `it follows a switch both ways`() {
        val app = Robolectric.buildActivity(MainActivity::class.java).setup()
        app.turn(Configuration.UI_MODE_NIGHT_YES)
        assertEquals(0xFF0B0D12.toInt(), background(app.get()))
        assertFalse(lightStatusBar(app.get()))
        app.turn(Configuration.UI_MODE_NIGHT_NO)
        assertEquals(0xFFF7F5F0.toInt(), background(app.get()))
        assertTrue(lightStatusBar(app.get()))
    }

    @Test
    fun `the time and date pickers follow a switch while an alarm is being edited`() {
        val app = Robolectric.buildActivity(MainActivity::class.java).setup()
        compose.onNodeWithText("Alarm", substring = true).performClick()
        compose.onNodeWithText("Once").performScrollTo().performClick()
        val time = shown(Regex("\\d+:\\d\\d [AP]M"))
        val date = shown(Regex("\\w+day, \\w{3} \\d+"))
        assertEquals(listOf(true, true), listOf(lightPicker(time), lightPicker(date)))
        app.turn(Configuration.UI_MODE_NIGHT_YES)
        assertEquals(listOf(false, false), listOf(lightPicker(time), lightPicker(date)))
        app.turn(Configuration.UI_MODE_NIGHT_NO)
        assertEquals(listOf(true, true), listOf(lightPicker(time), lightPicker(date)))
    }

    /** The one text in the open editor that looks like [pattern]. */
    private fun shown(pattern: Regex): String {
        val matches = SemanticsMatcher("text like $pattern") { node ->
            node.config.getOrNull(SemanticsProperties.Text)?.any { pattern.matches(it.text) } == true
        }
        return compose.onNode(matches and hasAnyAncestor(isDialog())).fetchSemanticsNode().config[SemanticsProperties.Text].first().text
    }

    @Test
    fun `the theme picked in settings is saved and handed to Android`() {
        val app = Robolectric.buildActivity(MainActivity::class.java).setup()
        val modes = shadowOf(app.get().getSystemService(UiModeManager::class.java))
        compose.onNodeWithContentDescription("Settings").performClick()
        compose.onNodeWithText("System").performScrollTo().assertIsSelected()
        compose.onNodeWithText("Dark").performClick()
        compose.onNodeWithText("Dark").assertIsSelected()
        compose.onNodeWithText("System").assertIsNotSelected()
        assertEquals(AppTheme.Dark, Store.settings(app.get()).theme)
        assertEquals(UiModeManager.MODE_NIGHT_YES, modes.applicationNightMode)
    }

    @Test
    fun `a switch keeps the alarm being edited`() {
        val app = Robolectric.buildActivity(MainActivity::class.java).setup()
        val before = app.get()
        compose.onNodeWithContentDescription("Calendar").performClick()
        compose.onNodeWithText("+  Alarm").performClick()
        compose.onNodeWithText("Name").performTextInput("Dentist")
        app.turn(Configuration.UI_MODE_NIGHT_YES)
        assertSame(before, app.get())
        compose.onNodeWithText("Dentist").assertExists()
    }
}
