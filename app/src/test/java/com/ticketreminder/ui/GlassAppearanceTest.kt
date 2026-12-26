package com.ticketreminder.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.ticketreminder.core.TravelClass
import com.ticketreminder.data.Route
import com.ticketreminder.ui.newtrip.JourneyDateCard
import com.ticketreminder.ui.onboarding.OnboardingScreen
import com.ticketreminder.ui.routes.RouteCard
import com.ticketreminder.ui.theme.AppTheme
import com.ticketreminder.ui.theme.LocalGlassEnabled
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
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w360dp-h800dp-xhdpi")
class GlassAppearanceTest {
    @get:Rule val ui = createComposeRule()

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun switchingGlassRepaintsBothDateAndRouteCardsAndRestoresSolidMode() {
        val glass = mutableStateOf(false)
        val mode = mutableStateOf(ThemeMode.LIGHT)
        val day = LocalDate.of(2027, 3, 21)
        val route = Route(1, "Express", "20602", "BDNK", "MAS", LocalTime.NOON,
            LocalTime.of(22, 0), TravelClass.SLEEPER, createdAt = Instant.EPOCH)
        lateinit var view: View
        ui.setContent {
            view = LocalView.current
            AppTheme(themeMode = mode.value) {
                CompositionLocalProvider(LocalGlassEnabled provides glass.value) {
                    Surface {
                        Column {
                            JourneyDateCard(null, day, "BDNK", {})
                            RouteCard(route, 0, {}, {}, {}, onDelete = {})
                        }
                    }
                }
            }
        }
        fun draw(enabled: Boolean): Bitmap {
            ui.runOnIdle { glass.value = enabled }
            ui.waitForIdle()
            return ui.runOnIdle {
                Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).also {
                    view.draw(Canvas(it))
                }
            }
        }
        for (theme in listOf(ThemeMode.LIGHT, ThemeMode.DARK)) {
            ui.runOnIdle { mode.value = theme }
            val solid = draw(false)
            val dateBottom = ui.onNodeWithText("Choose journey date").fetchSemanticsNode().boundsInRoot.bottom.toInt()
            val pane = draw(true)
            fun changes(top: Int, bottom: Int) = (top until bottom step 4).any { y ->
                (0 until solid.width step 4).any { x -> solid.getPixel(x, y) != pane.getPixel(x, y) }
            }
            assertTrue("Journey picker ignored glass in $theme", changes(0, dateBottom))
            assertTrue("Route ignored glass in $theme", changes(dateBottom + 8, solid.height))
            assertTrue("Solid mode did not return", solid.sameAs(draw(false)))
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
