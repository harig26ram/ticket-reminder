package com.ticketreminder.ui.tracking

import android.graphics.Bitmap
import androidx.compose.runtime.MonotonicFrameClock
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TrainModelTest {
    @Test fun trainAppearsOverMultipleFramesAndSettlesAtNormalSize() {
        val frames = mutableListOf<Float>()
        val clock = object : MonotonicFrameClock {
            var nanos = 0L
            override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R {
                nanos += 16_666_667L
                return onFrame(nanos)
            }
        }
        runBlocking(clock) { animateTrainEntry { frames += it } }
        assertTrue(frames.first() < 1f)
        assertTrue(frames.distinct().size > 5)
        assertTrue(frames.all { it in 0.1f..1.2f })
        assertEquals(1f, frames.last(), .001f)
    }

    @Test fun cameraTiltChangesTheProjectionWithoutLosingTrainColours() {
        for (livery in listOf(TrainLivery.VANDE_BHARAT, TrainLivery.TEJAS)) {
            val flat = trainModel(livery)
            val tilted = trainModel(livery, 55.0)
            assertFalse(flat.sameAs(tilted))
            for (image in listOf(flat, tilted)) {
                val pixels = image.pixels()
                assertTrue(pixels.count { it == (livery.body or 0xff000000.toInt()) } > 100)
                assertTrue(pixels.any { it == -1 })
            }
        }
    }

    private fun Bitmap.pixels() = IntArray(width * height).also {
        getPixels(it, 0, width, 0, 0, width, height)
    }
}
