package com.ticketreminder.ui.tracking

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.room.Room
import com.ticketreminder.data.AppDatabase
import com.ticketreminder.tracking.LiveTrackingSource
import com.ticketreminder.tracking.TrackingResult
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LiveTrackingLifecycleTest {
    @get:Rule val ui = createComposeRule()
    private val db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), AppDatabase::class.java)
        .allowMainThreadQueries().build()

    @After fun close() = db.close()

    @Test
    fun pollingPausesInBackgroundAndManualActionsStillWorkWhenDisabled() {
        val owner = object : LifecycleOwner {
            override val lifecycle = LifecycleRegistry(this)
        }
        val source = object : LiveTrackingSource {
            override val sourceName = "Fake"
            var calls = 0
            override suspend fun track(trainNumber: String, journeyDate: String): TrackingResult {
                calls++
                return TrackingResult.NoData
            }
        }
        fun moveTo(state: Lifecycle.State) = ui.runOnIdle { owner.lifecycle.currentState = state }
        fun expectCalls(count: Int) = ui.runOnIdle { assertEquals(count, source.calls) }

        ui.runOnUiThread { owner.lifecycle.currentState = Lifecycle.State.RESUMED }
        ui.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides owner) {
                EnhancedLiveTrackingScreen("00123", "Test train", "2026-12-25", {}, source, db.catalogDao())
            }
        }
        expectCalls(1)
        ui.mainClock.advanceTimeBy(61_000)
        expectCalls(2)
        moveTo(Lifecycle.State.CREATED)
        ui.mainClock.advanceTimeBy(61_000)
        expectCalls(2)
        moveTo(Lifecycle.State.RESUMED)
        expectCalls(3)

        ui.onNodeWithContentDescription("Auto-refresh on").performClick()
        ui.mainClock.advanceTimeBy(61_000)
        expectCalls(3)
        moveTo(Lifecycle.State.CREATED)
        moveTo(Lifecycle.State.RESUMED)
        expectCalls(3)
        ui.onNodeWithContentDescription("Refresh").performClick()
        expectCalls(4)
        ui.onNodeWithText("Retry").performClick()
        expectCalls(5)
        ui.onNodeWithContentDescription("Auto-refresh off").performClick()
        expectCalls(6)
    }
}
