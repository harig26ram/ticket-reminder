package com.ticketreminder.ui.tracking

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.util.DisplayMetrics
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.createBitmap
import com.ticketreminder.R
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.Style
import kotlin.math.cos
import kotlin.math.sin

internal suspend fun animateTrainEntry(onScale: (Float) -> Unit) {
    animate(.55f, 1f, animationSpec = spring(dampingRatio = .65f, stiffness = 240f)) { size, _ ->
        onScale(size)
    }
}

@Composable
internal fun TrainModelImage(map: MapLibreMap?, style: Style?, image: String, livery: TrainLivery) {
    val resources = LocalContext.current.resources
    val sprite = remember(resources, livery) {
        val asset = when (livery) {
            TrainLivery.EXPRESS -> R.drawable.map_train_express
            TrainLivery.RAJDHANI -> R.drawable.map_train_rajdhani
            else -> null
        }
        asset?.let {
            BitmapFactory.decodeResource(resources, it, BitmapFactory.Options().apply { inScaled = false })
                ?.apply { density = DisplayMetrics.DENSITY_XXXHIGH }
        }
    }
    DisposableEffect(map, style, image, livery, sprite) {
        if (map == null || style == null) return@DisposableEffect onDispose {}
        if (sprite != null) {
            style.addImage(image, sprite)
            return@DisposableEffect onDispose {}
        }
        // Reuse projections while tilting instead of drawing a fresh bitmap each frame.
        val projections = mutableMapOf<Int, Bitmap>()
        var previous = -1
        fun render() {
            val tilt = map.cameraPosition.tilt.toInt().coerceIn(0, 60) / 5 * 5
            if (tilt == previous || !style.isFullyLoaded) return
            previous = tilt
            style.addImage(image, projections.getOrPut(tilt) { trainModel(livery, tilt.toDouble()) })
        }
        render()
        val listener = MapLibreMap.OnCameraMoveListener { render() }
        map.addOnCameraMoveListener(listener)
        onDispose { map.removeOnCameraMoveListener(listener) }
    }
}

internal enum class TrainLivery(val body: Int, val stripe: Int) {
    VANDE_BHARAT(0xFF831F, 0xFFFFFF),
    TEJAS(0x1974DC, 0xFFFFFF),
    RAJDHANI(0xD93644, 0xD8E3ED),
    SHATABDI(0x58B9F2, 0x123E88),
    DURONTO(0x94CF38, 0xFFDA39),
    GARIB_RATH(0x168456, 0xFFD957),
    EXPRESS(0x29518B, 0x98E2FF),
}

internal fun trainLivery(name: String): TrainLivery {
    val words = name.uppercase().split(Regex("[^A-Z0-9]+"))
    val compact = words.joinToString("")
    return when {
        "VANDE" in compact || "VANDHE" in compact || "VB" in words -> TrainLivery.VANDE_BHARAT
        "TEJAS" in compact -> TrainLivery.TEJAS
        "RAJDHANI" in compact || "RAJ" in words || "RAJDHNI" in compact -> TrainLivery.RAJDHANI
        "SHATABDI" in compact || "SHTBDI" in compact -> TrainLivery.SHATABDI
        "DURONTO" in compact -> TrainLivery.DURONTO
        "GARIBRATH" in compact -> TrainLivery.GARIB_RATH
        else -> TrainLivery.EXPRESS
    }
}

// Orthographic model in local coordinates. +Y is the nose, Z is height.
// Project only the visible side, front and roof into a high density MapLibre sprite.
internal fun trainModel(livery: TrainLivery, tilt: Double = 0.0): Bitmap {
    val bitmap = createBitmap(240, 240)
    bitmap.density = DisplayMetrics.DENSITY_XXXHIGH
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeJoin = Paint.Join.ROUND }
    val elevation = Math.toRadians(32.0 - tilt.coerceIn(0.0, 60.0) * 0.32)
    val vertical = sin(elevation).toFloat()
    val height = cos(elevation).toFloat()
    fun u(x: Float, y: Float) = 120f + x * .8f + y * .6f
    fun v(x: Float, y: Float, z: Float) = 120f + (y * .8f - x * .6f) * vertical - (z - 50) * height
    fun color(rgb: Int, light: Float = 1f): Int {
        fun channel(shift: Int) = (((rgb shr shift) and 255) * light).toInt().coerceAtMost(255)
        return android.graphics.Color.rgb(channel(16), channel(8), channel(0))
    }
    fun face(rgb: Int, vararg vertices: Float, light: Float = 1f) {
        val path = Path()
        for (i in vertices.indices step 3) {
            val x = u(vertices[i], vertices[i+1])
            val y = v(vertices[i], vertices[i+1], vertices[i+2])
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        paint.color = color(rgb, light)
        paint.style = Paint.Style.FILL_AND_STROKE
        paint.strokeWidth = 1.1f
        canvas.drawPath(path, paint)
    }
    fun box(w: Float, rear: Float, front: Float, bottom: Float, top: Float, rgb: Int) {
        face(rgb, -w,rear,bottom, -w,front,bottom, -w,front,top, -w,rear,top, light = .74f)
        face(rgb, -w,front,bottom, w,front,bottom, w,front,top, -w,front,top)
        face(rgb, -w,rear,top, w,rear,top, w,front,top, -w,front,top, light = 1.14f)
    }
    paint.color = 0x55000916
    canvas.drawOval(17f, 128f, 221f, 209f, paint)
    val ink = 0x112538
    // Sleepers and two rails under the bogies.
    for (y in -90..90 step 30) {
        box(51f, y-4f, y+4f, -3f, 0f, 0x4A5A72)
    }
    for (x in listOf(-36f, 36f)) {
        face(0xCEDAE7, x-3,-103f,1f, x+3,-103f,1f, x+3,103f,1f, x-3,103f,1f)
    }
    val white = 0xF6FCFF
    val body = livery.body
    val streamlined = livery == TrainLivery.VANDE_BHARAT || livery == TrainLivery.TEJAS
    val nose = if (streamlined) 62f else 78f
    box(41f, -78f, 77f, 6f, 24f, ink)
    for (y in listOf(-62f, -37f, 30f, 55f)) {
        val x0 = u(-42f, y)
        val y0 = v(-42f, y, 14f)
        paint.color = color(ink)
        canvas.drawOval(x0-9, y0-13, x0+9, y0+13, paint)
        paint.color = color(0x8294AA)
        canvas.drawOval(x0-5, y0-8, x0+5, y0+8, paint)
    }
    box(48f, -82f, 83f, 21f, 30f, 0xB3C6D7)
    box(51f, -84f, 85f, 30f, 49f, body)
    box(51f, -84f, 85f, 48f, 57f, livery.stripe)
    face(body, -51f,-84f,57f, -51f,85f,57f, -51f,nose,99f, -51f,-84f,99f, light = .84f)
    face(body, -51f,85f,57f, 51f,85f,57f, 51f,nose,99f, -51f,nose,99f)
    for (y in listOf(-74f, -40f, -6f, 28f)) {
        face(ink, -51f,y,64f, -51f,y+24,64f, -51f,y+24,90f, -51f,y,90f)
        face(0x89CCE6, -51f,y,86f, -51f,y+24,86f, -51f,y+24,90f, -51f,y,90f)
    }
    face(ink, -45f,84f,60f, 45f,84f,60f, 39f,nose+2,95f, -39f,nose+2,95f)
    face(0x3E7595, -36f,nose+4,92f, 32f,nose+4,92f, 26f,nose+9,84f, -39f,nose+9,84f)
    for (x in listOf(-26f, 26f)) {
        paint.color = color(white)
        val eye = if (streamlined) 76f else 82f
        canvas.drawCircle(u(x, eye), v(x, eye, 75f), 6.5f, paint)
        paint.color = color(0xFF9286)
        canvas.drawCircle(u(x, eye), v(x, eye, 65f), 3f, paint)
        paint.color = color(0xFFF6AC)
        canvas.drawCircle(u(x, 86f), v(x, 86f, 41f), 6f, paint)
    }
    val smile = Path().apply {
        moveTo(u(-8f,81f), v(-8f,81f,72f))
        quadTo(u(0f,81f), v(0f,81f,60f), u(8f,81f), v(8f,81f,72f))
    }
    paint.style = Paint.Style.STROKE
    paint.strokeCap = Paint.Cap.ROUND
    paint.strokeWidth = 3.2f
    paint.color = color(white)
    canvas.drawPath(smile, paint)
    box(17f, 83f, 88f, 29f, 35f, ink)
    box(49f, -83f, nose, 99f, 105f, white)
    box(28f, -60f, -12f, 105f, 114f, 0xB8CADA)
    for (y in listOf(-52f,-40f,-28f)) box(20f, y, y+4f, 114f, 115f, 0x62758A)
    return bitmap
}
