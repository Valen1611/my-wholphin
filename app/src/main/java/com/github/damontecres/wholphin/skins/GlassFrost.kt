package com.github.damontecres.wholphin.skins

import android.graphics.Bitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.core.graphics.createBitmap
import coil3.size.Size
import coil3.transform.Transformation
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/*
 * Fork: the frosted picture of the glass skin, see FORK_NOTES.md
 *
 * Nothing is blurred while drawing. Each picture is blurred once, at 64 pixels wide and in the background, and the result
 * is a small bitmap that the GPU stretches over the screen like any other image. The dark tint is part of it already, so
 * the glass is opaque and is drawn in one pass. So are the slanted streaks of light that Windows 7 had in its glass.
 */

private const val BLUR_WIDTH = 64
private const val BLUR_RADIUS = 2

/** Straight from 64 pixels to the whole screen the steps between them show. From this size, and with grain, they don't */
const val FROST_WIDTH = 320

/** Blurring washes colors out */
private const val SATURATION = 2f

/** White ends up at KNEE / (1 + KNEE), so light text reads well over any picture, and dark colors stay almost as they are */
private const val KNEE = .28f

private const val PICTURE_SHARE = .92f
private const val GROUND_SHARE = .4f

/** In steps of 8 bit color. Hides the bands of such dark and wide gradients, and looks like frosted glass */
private const val GRAIN = 3f

class FrostTransformation : Transformation() {
    override val cacheKey = "glass_frost_2"

    override suspend fun transform(
        input: Bitmap,
        size: Size,
    ): Bitmap {
        val pixels = IntArray(input.width * input.height)
        input.getPixels(pixels, 0, input.width, 0, 0, input.width, input.height)
        val height = frostHeight(input.width, input.height)
        val output = createBitmap(FROST_WIDTH, height)
        output.setPixels(frost(pixels, input.width, input.height), 0, FROST_WIDTH, 0, 0, FROST_WIDTH, height)
        return output
    }
}

fun frostHeight(
    width: Int,
    height: Int,
): Int = scaledHeight(FROST_WIDTH, width, height)

private fun scaledHeight(
    to: Int,
    width: Int,
    height: Int,
) = (to.toFloat() * height / width).roundToInt().coerceIn(1, to * 3)

/** The pixels of the frosted picture, of [FROST_WIDTH] by [frostHeight] */
fun frost(
    pixels: IntArray,
    width: Int,
    height: Int,
): IntArray {
    val smallHeight = scaledHeight(BLUR_WIDTH, width, height)
    val planes = shrink(pixels, width, height, smallHeight)
    val spare = FloatArray(BLUR_WIDTH * smallHeight)
    for (plane in planes) {
        // Three passes of a box are close to a gaussian blur
        repeat(3) {
            box(plane, spare, count = smallHeight, length = BLUR_WIDTH, step = 1, next = BLUR_WIDTH)
            box(spare, plane, count = BLUR_WIDTH, length = smallHeight, step = BLUR_WIDTH, next = 1)
        }
    }
    tint(planes)
    return grow(planes, smallHeight, frostHeight(width, height))
}

/** Averages the pixels, into red, green and blue from 0 to 1 */
private fun shrink(
    pixels: IntArray,
    width: Int,
    height: Int,
    toHeight: Int,
): List<FloatArray> {
    val planes = List(3) { FloatArray(BLUR_WIDTH * toHeight) }
    for (y in 0 until toHeight) {
        val top = y * height / toHeight
        val bottom = max(top + 1, (y + 1) * height / toHeight)
        for (x in 0 until BLUR_WIDTH) {
            val left = x * width / BLUR_WIDTH
            val right = max(left + 1, (x + 1) * width / BLUR_WIDTH)
            var r = 0
            var g = 0
            var b = 0
            for (py in top until bottom) {
                for (px in left until right) {
                    val color = pixels[py * width + px]
                    r += color shr 16 and 0xFF
                    g += color shr 8 and 0xFF
                    b += color and 0xFF
                }
            }
            val scale = 1f / (255 * (bottom - top) * (right - left))
            val i = y * BLUR_WIDTH + x
            planes[0][i] = r * scale
            planes[1][i] = g * scale
            planes[2][i] = b * scale
        }
    }
    return planes
}

/** Blurs [count] lines of [length] pixels, repeating the ones at the ends */
private fun box(
    from: FloatArray,
    to: FloatArray,
    count: Int,
    length: Int,
    step: Int,
    next: Int,
) {
    for (line in 0 until count) {
        val start = line * next
        for (i in 0 until length) {
            var sum = 0f
            for (j in i - BLUR_RADIUS..i + BLUR_RADIUS) sum += from[start + j.coerceIn(0, length - 1) * step]
            to[start + i * step] = sum / (2 * BLUR_RADIUS + 1)
        }
    }
}

private fun tint(planes: List<FloatArray>) {
    val ground = floatArrayOf(Glass.ground.red, Glass.ground.green, Glass.ground.blue)
    val (red, green, blue) = planes
    for (i in red.indices) {
        val gray = .299f * red[i] + .587f * green[i] + .114f * blue[i]
        for (plane in planes) plane[i] = (gray + (plane[i] - gray) * SATURATION).coerceIn(0f, 1f)
        val darker = KNEE / (KNEE + max(red[i], max(green[i], blue[i]))) * PICTURE_SHARE
        planes.forEachIndexed { c, plane -> plane[i] = plane[i] * darker + ground[c] * GROUND_SHARE }
    }
}

private fun grow(
    planes: List<FloatArray>,
    height: Int,
    toHeight: Int,
): IntArray {
    val random = Random(1)
    val pixels = IntArray(FROST_WIDTH * toHeight)
    for (y in 0 until toHeight) {
        val sy = ((y + .5f) * height / toHeight - .5f).coerceIn(0f, height - 1f)
        val y0 = sy.toInt()
        val y1 = min(y0 + 1, height - 1)
        val fy = sy - y0
        for (x in 0 until FROST_WIDTH) {
            val sx = ((x + .5f) * BLUR_WIDTH / FROST_WIDTH - .5f).coerceIn(0f, BLUR_WIDTH - 1f)
            val x0 = sx.toInt()
            val x1 = min(x0 + 1, BLUR_WIDTH - 1)
            val fx = sx - x0
            // The same for the three colors: it is lighter and darker, not of other colors
            val grain = (random.nextFloat() - .5f) * GRAIN + .5f
            val light = streak(x.toFloat() / FROST_WIDTH, y.toFloat() / toHeight)
            var color = 0xFF
            for (plane in planes) {
                val top = plane[y0 * BLUR_WIDTH + x0] * (1 - fx) + plane[y0 * BLUR_WIDTH + x1] * fx
                val bottom = plane[y1 * BLUR_WIDTH + x0] * (1 - fx) + plane[y1 * BLUR_WIDTH + x1] * fx
                val plain = top * (1 - fy) + bottom * fy
                val value = ((plain + (1 - plain) * light) * 255 + grain).toInt().coerceIn(0, 255)
                color = color shl 8 or value
            }
            pixels[y * FROST_WIDTH + x] = color
        }
    }
    return pixels
}

private class Streak(
    val center: Float,
    val halfWidth: Float,
    val light: Float,
)

private val streaks =
    listOf(
        Streak(.42f, .10f, .04f),
        Streak(.60f, .035f, .055f),
        Streak(1.18f, .16f, .035f),
        Streak(1.44f, .03f, .05f),
        Streak(1.95f, .12f, .035f),
    )

/** How much light the streaks add at a point of the screen, whose sides go from 0 to 1. Less towards the bottom */
private fun streak(
    x: Float,
    y: Float,
): Float {
    val across = x * 16 / 9 + y * .55f
    var light = 0f
    for (streak in streaks) {
        light += streak.light * ((streak.halfWidth - abs(across - streak.center)) / .012f).coerceIn(0f, 1f)
    }
    return light * (1 - .55f * y)
}

const val WAVE_WIDTH = 480
const val WAVE_HEIGHT = 270
private const val WAVE_LUMINANCE = .035f

/** Like the PlayStation 3, one color a month. In degrees */
private val monthHues = listOf(205f, 48f, 95f, 330f, 140f, 270f, 188f, 222f, 285f, 32f, 18f, 355f)

private class Wave(
    val bends: Float,
    val start: Float,
    val height: Float,
    val middle: Float,
    val body: Float,
)

private val waves =
    listOf(
        Wave(.88f, .40f, .10f, .56f, .20f),
        Wave(1.2f, 1.9f, .07f, .60f, .13f),
        Wave(.64f, 3f, .12f, .52f, .26f),
    )

/** What is behind when there is no picture, of [WAVE_WIDTH] by [WAVE_HEIGHT]. It is drawn once and it doesn't move */
fun wave(month: Int): IntArray {
    val hue = monthHues[(month - 1).coerceIn(0, 11)]
    val dark = Color.hsv(hue, .9f, .13f)
    // Yellow and green are much lighter than blue with the same value
    val value = .34f * (WAVE_LUMINANCE / Color.hsv(hue, .8f, .34f).luminance()).coerceAtMost(1f).pow(1 / 2.2f)
    val light = Color.hsv(hue, .8f, value)
    val pixels = IntArray(WAVE_WIDTH * WAVE_HEIGHT)
    val random = Random(1)
    val middles = FloatArray(waves.size)
    for (px in 0 until WAVE_WIDTH) {
        val x = px.toFloat() / WAVE_WIDTH
        waves.forEachIndexed { i, wave ->
            middles[i] = wave.middle + wave.height * sin(2 * PI.toFloat() * (wave.bends * x + wave.start * .3f))
        }
        for (py in 0 until WAVE_HEIGHT) {
            val y = py.toFloat() / WAVE_HEIGHT
            val towards = (.15f + .75f * y * (.5f + .5f * x) + .25f * x * (1 - y)).coerceIn(0f, 1f)
            var bodies = 0f
            var lines = 0f
            waves.forEachIndexed { i, wave ->
                val below = (y - middles[i]) * WAVE_HEIGHT
                val body = (below + .5f).coerceIn(0f, 1f) * (1 - below / WAVE_HEIGHT / wave.body).coerceIn(0f, 1f)
                val line = if (abs(below) < 5) exp(-(below / 1.3f) * (below / 1.3f)) else 0f
                bodies += body * .035f
                // The brightest one where they cross, so there is no spot too light for the text
                lines = max(lines, line * .15f)
            }
            val white = bodies + lines
            val grain = (random.nextFloat() - .5f) * GRAIN + .5f

            fun channel(
                from: Float,
                to: Float,
            ): Int {
                val plain = from + (to - from) * towards
                return ((plain + (1 - plain) * white) * 255 + grain).toInt().coerceIn(0, 255)
            }
            pixels[py * WAVE_WIDTH + px] =
                (0xFF shl 24) or (channel(dark.red, light.red) shl 16) or
                (channel(dark.green, light.green) shl 8) or channel(dark.blue, light.blue)
        }
    }
    return pixels
}

/** The foot of a poster upside down and fading out, to go below it. Like the shiny floors of the Xbox 360's menus */
class ReflectionTransformation : Transformation() {
    override val cacheKey = "glass_reflection_1"

    override suspend fun transform(
        input: Bitmap,
        size: Size,
    ): Bitmap {
        val height = (input.height * REFLECTION).roundToInt().coerceAtLeast(1)
        val row = IntArray(input.width)
        val output = createBitmap(input.width, height)
        for (y in 0 until height) {
            input.getPixels(row, 0, input.width, 0, input.height - 1 - y, input.width, 1)
            val alpha = (REFLECTION_ALPHA * 255 * (1 - y.toFloat() / height)).toInt()
            for (x in row.indices) row[x] = row[x] and 0xFFFFFF or (alpha shl 24)
            output.setPixels(row, 0, input.width, 0, y, input.width, 1)
        }
        return output
    }
}

/** Of the height of the poster */
const val REFLECTION = .18f
private const val REFLECTION_ALPHA = .45f

object Glass {
    /** Part of the tint of every picture */
    val ground = Color(0xFF0A1E38)
    val text = Color(0xFFF7FAFF)
    val dimText = Color(0xFFE6EEF8)
    val dark = Color(0xFF0B1A2C)
    val ice = Color(0xFFBFE9FF)
    val glow = Color(0xFF6ECDFF)

    /** The shine on the top half of the glass, which ends at once in the middle */
    const val SHINE_TOP = .18f
    const val SHINE_MIDDLE = .08f
    const val SHINE_FOOT = .05f

    /** Of the selected tab or button of the menu, over the shine of the glass it is on */
    const val TILE_TOP = .13f
    const val TILE_MIDDLE = .06f
}
