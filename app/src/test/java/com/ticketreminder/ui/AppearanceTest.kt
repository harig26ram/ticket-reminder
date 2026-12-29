package com.ticketreminder.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import com.ticketreminder.ui.newtrip.JourneyDateCard
import com.ticketreminder.ui.onboarding.OnboardingScreen
import com.ticketreminder.ui.theme.AppTheme
import com.ticketreminder.ui.theme.ThemeMode
import com.ticketreminder.update.UpdateDialog
import com.ticketreminder.update.UpdateInfo
import com.ticketreminder.update.UpdateState
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w360dp-h800dp-xhdpi")
class AppearanceTest {
    @get:Rule val ui = createComposeRule()

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun journeyDateCardIsOpaqueInLightAndDarkMode() {
        val backdrop = mutableStateOf(Color.White)
        val mode = mutableStateOf(ThemeMode.LIGHT)
        val day = LocalDate.of(2027, 3, 21)
        lateinit var view: View
        ui.setContent {
            view = LocalView.current
            AppTheme(themeMode = mode.value) {
                Box(Modifier.fillMaxWidth().background(backdrop.value).padding(horizontal = 16.dp)) {
                    JourneyDateCard(null, day, "BDNK", {})
                }
            }
        }
        fun draw(color: Color): Bitmap {
            ui.runOnIdle { backdrop.value = color }
            ui.waitForIdle()
            return ui.runOnIdle {
                Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).also {
                    view.draw(Canvas(it))
                }
            }
        }
        for (theme in listOf(ThemeMode.LIGHT, ThemeMode.DARK)) {
            ui.runOnIdle { mode.value = theme }
            val lightBackdrop = draw(Color.White)
            val darkBackdrop = draw(Color.Black)
            val picker = ui.onNodeWithText("Choose journey date").fetchSemanticsNode().boundsInRoot
            val y = picker.center.y.toInt()
            val centerX = lightBackdrop.width / 2
            assertNotEquals(lightBackdrop.getPixel(0, y), darkBackdrop.getPixel(0, y))
            for (x in centerX - 10..centerX + 10) {
                assertEquals("Journey picker background in $theme", lightBackdrop.getPixel(x, y), darkBackdrop.getPixel(x, y))
            }
        }
    }

    @Test fun setupProgressFollowsThePage() {
        ui.setContent { AppTheme { OnboardingScreen {} } }
        ui.onNodeWithContentDescription("Step 1 of 3").assertExists()
        ui.onNodeWithText("Set up reminders").performClick()
        ui.onNodeWithContentDescription("Step 2 of 3").assertExists()
    }

    @Test fun testUpdateIsIdentifiedAndCannotStartAnotherDownloadWhileBusy() {
        val info = UpdateInfo("1.2.9", "test-1.2.9", "A new theme", "", "")
        var starts = 0
        val busy = mutableStateOf(false)
        ui.setContent {
            AppTheme {
                UpdateDialog(UpdateState(updateInfo = info, showDialog = true, isDownloading = busy.value),
                    onUpdate = { starts++; busy.value = true }, onDismiss = {}, onLater = {})
            }
        }
        ui.onNodeWithText("Test release", substring = true).assertIsDisplayed()
        ui.onNodeWithText("Update").performClick()
        ui.onNodeWithText("Later").assertIsNotEnabled()
        assertEquals(1, starts)
    }
}
