package com.example.hisaab.ui.components

import com.example.hisaab.ui.theme.Appearance
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.IntSize
import com.example.hisaab.ui.theme.PageTop
import com.example.hisaab.ui.theme.ScreenBackground
import kotlin.math.roundToInt

/**
 * The background picture, painted once for the size of the window: [sharp] is what shows between the cards and [frosted]
 * is the same picture blurred, which is what shows through a glass card. Blurring it ahead of time makes frosted glass
 * cost almost nothing, on every Android version.
 */
class Backdrop(val sharp: ImageBitmap, val frosted: ImageBitmap, val window: IntSize)

val LocalBackdrop = staticCompositionLocalOf<Backdrop?> { null }

@Composable
fun ProvideBackdrop(content: @Composable () -> Unit) {
    val window = LocalWindowInfo.current.containerSize
    // Dialogs and sheets are windows of their own; they take the picture of the main one from here.
    val dark = Appearance.dark
    val backdrop = remember(window, dark) { if (window.width > 0 && window.height > 0) paintBackdrop(window, dark) else null }
    CompositionLocalProvider(LocalBackdrop provides backdrop, content = content)
}

/** The aurora: a pale wash with soft pools of colour, calm to look at, with enough colour for the glass to show. */
private fun paintBackdrop(window: IntSize, dark: Boolean): Backdrop {
    // Half size is enough for colours this soft.
    val width = (window.width / 2).coerceAtLeast(1)
    val height = (window.height / 2).coerceAtLeast(1)
    val w = width.toFloat()
    val h = height.toFloat()
    val sharp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(sharp)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    paint.shader = LinearGradient(0f, 0f, 0f, h, PageTop.toArgb(), ScreenBackground.toArgb(), Shader.TileMode.CLAMP)
    canvas.drawRect(0f, 0f, w, h, paint)

    fun glow(colour: Int, x: Float, y: Float, radius: Float) {
        paint.shader = RadialGradient(x, y, radius, colour, colour and 0x00FFFFFF, Shader.TileMode.CLAMP)
        canvas.drawCircle(x, y, radius, paint)
    }
    // Six wide, soft pools of colour that run into one another.
    // In the dark the same pools are deep and quiet, like the colours at night.
    fun pool(light: Long, night: Long) = (if (dark) night else light).toInt()
    glow(pool(0xE0ADE9DE, 0xC0115049), 0f, h * 0.08f, w * 0.95f)
    glow(pool(0xD9D3CAF9, 0xB0322A66), w * 1.05f, h * 0.24f, w * 0.8f)
    glow(pool(0xD9C2D3FC, 0xA61C3264), w * 0.2f, h * 0.45f, w * 0.85f)
    glow(pool(0xD9F8CFE8, 0x99481F42), w, h * 0.66f, w * 0.85f)
    glow(pool(0xE0FFD8BC, 0x80432A22), w * 0.05f, h * 0.82f, w * 0.8f)
    glow(pool(0xD9BFE2F9, 0xA615344F), w * 0.75f, h, w * 0.8f)

    // A little light in the middle: a tall oval that fades out gradually, so colour still comes through around it.
    paint.shader = RadialGradient(
        w * 0.5f, h * 0.5f, w * 0.72f,
        if (dark) intArrayOf(0x0DFFFFFF, 0x0AFFFFFF, 0x05FFFFFF, 0x00FFFFFF) else intArrayOf(0x66FFFFFF, 0x4DFFFFFF, 0x1FFFFFFF, 0x00FFFFFF),
        floatArrayOf(0f, 0.35f, 0.7f, 1f), Shader.TileMode.CLAMP,
    ).apply { setLocalMatrix(Matrix().apply { setScale(1f, 1.45f, w * 0.5f, h * 0.5f) }) }
    canvas.drawRect(0f, 0f, w, h, paint)

    return Backdrop(sharp.asImageBitmap(), frost(sharp).asImageBitmap(), window)
}

/** Shrinks the picture and smooths it; drawn large again, it looks like the view through frosted glass. */
private fun frost(source: Bitmap): Bitmap {
    val width = (source.width / 5f).roundToInt().coerceAtLeast(1)
    val height = (source.height / 5f).roundToInt().coerceAtLeast(1)
    val small = Bitmap.createScaledBitmap(source, width, height, true)
    val pixels = IntArray(width * height)
    small.getPixels(pixels, 0, width, 0, 0, width, height)
    repeat(3) {
        boxBlur(pixels, lines = height, length = width, step = 1, lineStep = width)
        boxBlur(pixels, lines = width, length = height, step = width, lineStep = 1)
    }
    return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
}

private fun boxBlur(pixels: IntArray, lines: Int, length: Int, step: Int, lineStep: Int, radius: Int = 2) {
    val line = IntArray(length)
    for (l in 0 until lines) {
        val start = l * lineStep
        for (i in 0 until length) line[i] = pixels[start + i * step]
        for (i in 0 until length) {
            var r = 0
            var g = 0
            var b = 0
            for (k in -radius..radius) {
                val c = line[(i + k).coerceIn(0, length - 1)]
                r += c shr 16 and 0xFF
                g += c shr 8 and 0xFF
                b += c and 0xFF
            }
            val n = radius * 2 + 1
            pixels[start + i * step] = -0x1000000 or (r / n shl 16) or (g / n shl 8) or (b / n)
        }
    }
}
