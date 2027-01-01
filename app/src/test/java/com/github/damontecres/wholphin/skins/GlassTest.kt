package com.github.damontecres.wholphin.skins

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import com.github.damontecres.wholphin.preferences.AppSkin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GlassTest {
    private fun contrast(
        text: Color,
        behind: Color,
    ) = (text.luminance() + .05f) / (behind.luminance() + .05f)

    private fun List<Color>.lightest() = maxBy { it.luminance() }

    private fun frosted(
        width: Int = 160,
        height: Int = 90,
        color: (x: Int, y: Int) -> Color,
    ) = frost(IntArray(width * height) { color(it % width, it / width).toArgb() }, width, height).map { Color(it) }

    private val pictures =
        listOf(Color.White, Color.Yellow, Color.Cyan, Color.Magenta, Color.Red, Color.Green, Color.Blue, Color.Black)
            .associate { it.toString() to frosted { _, _ -> it } } +
            mapOf(
                "half white" to frosted { x, _ -> if (x < 80) Color.White else Color.Black },
                "white square" to frosted { x, y -> if (x in 70..90 && y in 35..55) Color.White else Color(0xFF301060) },
            )

    @Test
    fun `Text reads well on the glass over any picture, where it shines the most`() {
        for ((name, pixels) in pictures) {
            assertTrue(name, pixels.all { it.alpha == 1f })
            val behind = Color.White.copy(alpha = Glass.SHINE_TOP).compositeOver(pixels.lightest())
            for (text in listOf(Glass.text, Glass.dimText)) {
                val contrast = contrast(text, behind)
                assertTrue("$name: $contrast", contrast >= 4.5f)
            }
        }
    }

    @Test
    fun `The selected tab reads well over a white picture`() {
        val glass = pictures.values.flatten().lightest()

        // The letters start about a quarter of the way down, halfway through the shine
        fun shine(
            top: Float,
            middle: Float,
        ) = Color.White.copy(alpha = (top + middle) / 2)
        val pane = shine(Glass.SHINE_TOP, Glass.SHINE_MIDDLE).compositeOver(glass)
        val contrast = contrast(Glass.text, shine(Glass.TILE_TOP, Glass.TILE_MIDDLE).compositeOver(pane))
        assertTrue("$contrast", contrast >= 4.5f)
        // And its foot, where the blue light is
        val foot = Glass.glow.copy(alpha = .2f).compositeOver(Color.White.copy(alpha = Glass.SHINE_FOOT).compositeOver(glass))
        assertTrue("${contrast(Glass.text, foot)}", contrast(Glass.text, foot) >= 4.5f)
    }

    @Test
    fun `Text reads well on the wave of any month`() {
        for (month in 1..12) {
            val pixels = wave(month)
            assertEquals(WAVE_WIDTH * WAVE_HEIGHT, pixels.size)
            val contrast = contrast(Glass.dimText, pixels.map { Color(it) }.lightest())
            assertTrue("$month: $contrast", contrast >= 4.5f)
        }
    }

    @Test
    fun `Focused buttons have dark letters on light glass`() {
        assertTrue(contrast(Glass.glow, Glass.dark) >= 4.5f)
        assertTrue(Glass.dark.luminance() < .5f)
        assertTrue(Glass.text.luminance() > .5f)
    }

    @Test
    fun `The frost keeps the colors and the proportions of the picture`() {
        val pixels = frosted { x, _ -> if (x < 80) Color.Red else Color.Blue }
        assertEquals(FROST_WIDTH * 180, pixels.size)
        val left = pixels[90 * FROST_WIDTH + 20]
        val right = pixels[90 * FROST_WIDTH + 300]
        assertTrue(left.red > left.blue)
        assertTrue(right.blue > right.red)
        // Portrait, and one so thin that it would have no height
        assertEquals(480, frostHeight(100, 150))
        assertEquals(1, frostHeight(2000, 1))
        assertEquals(FROST_WIDTH, frost(IntArray(2000), 2000, 1).size)
    }

    @Test
    fun `The picture covers the screen, or the part beside the sheet`() {
        val screen = Size(1280f, 720f)
        assertEquals(Rect(Offset.Zero, screen), coverRect(Size(640f, 360f), screen, 0f))
        for (picture in listOf(Size(1000f, 400f), Size(400f, 600f), Size(1920f, 1080f))) {
            for (side in listOf(0f, 400f)) {
                val rect = coverRect(picture, screen, side)
                assertTrue("$picture $side $rect", rect.left <= 0f && rect.top <= 0f && rect.bottom >= 719.9f)
                assertTrue("$picture $side $rect", rect.right >= (if (side > 0f) side else screen.width) - .1f)
            }
        }
        // Before the sizes are known
        coverRect(Size.Zero, screen, 0f)
        coverRect(screen, Size.Zero, 0f)
    }

    @Test
    fun `The sheet reaches the sides of the screen that it has to`() {
        val screen = Size(1280f, 720f)
        assertEquals(Rect(0f, 0f, 1280f, 730f), sheetRect(screen, 0f, 0f, 0f, 10f))
        assertEquals(Rect(16f, 300f, 1264f, 730f), sheetRect(screen, 0f, 300f, 16f, 10f))
        assertEquals(Rect(400f, -10f, 1290f, 730f), sheetRect(screen, 400f, 0f, 16f, 10f))
    }

    @Test
    fun `It is a skin with its own look`() {
        assertFalse(AppSkin.SKIN_GLASS.isOriginal)
        assertTrue(AppSkin.SKIN_GLASS.themeColors != null && AppSkin.SKIN_GLASS.typography != null)
        assertEquals(4, columnsFor(AppSkin.SKIN_GLASS, 6))
        assertEquals(1, columnsFor(AppSkin.SKIN_GLASS, 1))
    }
}
