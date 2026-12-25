package com.ticketreminder.importing

import android.app.Service
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.system.Os
import kotlin.math.roundToInt

internal const val MAX_PAGES = 6
private const val MAX_EDGE = 2560
private const val MAX_PIXELS = 4_500_000L

/** Isolate native PDF and image decoders from the app's data and permissions.
 * Each call owns one descriptor and returns at most one bounded bitmap.
 */
class TicketPageService : Service() {
    private val pages = object : ITicketPages.Stub() {
        override fun render(input: ParcelFileDescriptor, index: Int): Bitmap? = input.use { file ->
            require(index in 0 until MAX_PAGES)
            val head = ByteArray(5)
            if (Os.pread(file.fileDescriptor, head, 0, head.size, 0L) != head.size) return null
            if (head.decodeToString() == "%PDF-") {
                PdfRenderer(file).use { pdf ->
                    require(pdf.pageCount in 1..MAX_PAGES)
                    if (index >= pdf.pageCount) return null
                    pdf.openPage(index).use { page ->
                        val width = page.width
                        val height = page.height
                        require(width > 0 && height > 0)
                        val scale = minOf(
                            MAX_EDGE.toDouble() / maxOf(width, height),
                            kotlin.math.sqrt(MAX_PIXELS.toDouble() / width / height),
                        )
                        val bitmap = Bitmap.createBitmap(
                            (width * scale).roundToInt().coerceAtLeast(1),
                            (height * scale).roundToInt().coerceAtLeast(1),
                            Bitmap.Config.ARGB_8888,
                        )
                        bitmap.eraseColor(Color.WHITE)
                        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        bitmap
                    }
                }
            } else {
                if (index != 0) return null
                val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFileDescriptor(file.fileDescriptor, null, options)
                if (options.outMimeType !in setOf("image/png", "image/jpeg", "image/webp")) return null
                val w = options.outWidth
                val h = options.outHeight
                require(w in 1..32768 && h in 1..32768 && w.toLong() * h <= 100_000_000)
                options.inJustDecodeBounds = false
                options.inSampleSize = 1
                options.inPreferredConfig = Bitmap.Config.ARGB_8888
                while (maxOf(w, h) / options.inSampleSize > MAX_EDGE ||
                    (w.toLong() / options.inSampleSize) * (h / options.inSampleSize) > MAX_PIXELS
                ) options.inSampleSize *= 2
                BitmapFactory.decodeFileDescriptor(file.fileDescriptor, null, options)
            }
        }
    }

    override fun onBind(intent: Intent) = pages
}
