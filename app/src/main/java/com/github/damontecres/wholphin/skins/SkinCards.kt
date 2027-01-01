package com.github.damontecres.wholphin.skins

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.CardBorder
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.CardScale
import androidx.tv.material3.CardShape
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.MaterialTheme
import com.github.damontecres.wholphin.preferences.AppSkin

/*
 * Fork: the frame of the cards in each skin, see FORK_NOTES.md. Upstream's own defaults with the original skin
 */

@Composable
fun skinCardShape(): CardShape =
    when (LocalSkin.current) {
        AppSkin.SKIN_MARQUEE, AppSkin.SKIN_POSTER -> CardDefaults.shape(RectangleShape)
        AppSkin.SKIN_GLASS -> CardDefaults.shape(glassCard)
        else -> CardDefaults.shape()
    }

@Composable
fun skinCardScale(): CardScale =
    when (LocalSkin.current) {
        AppSkin.SKIN_MARQUEE -> CardDefaults.scale(focusedScale = 1.06f)
        AppSkin.SKIN_POSTER -> CardDefaults.scale(focusedScale = 1f)
        AppSkin.SKIN_GLASS -> CardDefaults.scale(focusedScale = 1.05f)
        else -> CardDefaults.scale()
    }

/** [round]: for people */
@Composable
fun skinCardBorder(round: Boolean = false): CardBorder =
    when (LocalSkin.current) {
        AppSkin.SKIN_MARQUEE -> CardDefaults.border(marqueeFrame, marqueeLit, marqueeLit)
        AppSkin.SKIN_POSTER -> CardDefaults.border(Border.None, posterFocused, posterFocused)
        AppSkin.SKIN_GLASS -> (if (round) glassLitRound else glassLit).let { CardDefaults.border(Border.None, it, it) }
        else -> CardDefaults.border()
    }

private val marqueeFrame by lazy { Border(BorderStroke(4.dp, Marquee.frame), shape = RectangleShape) }
private val marqueeLit by lazy { Border(BorderStroke(4.dp, Marquee.light), shape = RectangleShape) }
private val posterFocused by lazy { Border(BorderStroke(5.dp, Poster.paper), shape = RectangleShape) }

private val glassCard = RoundedCornerShape(5.dp)

/** As if lit from below. A real glow would be a blurred shadow */
private fun glassLit(shape: Shape) = Border(BorderStroke(4.dp, Brush.verticalGradient(listOf(Color.White, Glass.glow))), shape = shape)

private val glassLit by lazy { glassLit(glassCard) }
private val glassLitRound by lazy { glassLit(CircleShape) }

/** People and buttons, which upstream draws round */
@Composable
fun skinRoundShape(): Shape =
    when (LocalSkin.current) {
        AppSkin.SKIN_MARQUEE, AppSkin.SKIN_POSTER -> RectangleShape
        else -> CircleShape
    }

@Composable
fun skinButtonShape(): Shape =
    when (LocalSkin.current) {
        AppSkin.SKIN_MARQUEE -> ticket
        AppSkin.SKIN_POSTER -> RectangleShape
        else -> CircleShape
    }

/** Behind the other buttons */
@Composable
fun skinButtonColor(): Color =
    if (LocalSkin.current == AppSkin.SKIN_GLASS) {
        Color.Transparent
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.8f)
    }

@Composable
fun skinButtonContent(): Color =
    if (LocalSkin.current == AppSkin.SKIN_GLASS) Glass.text else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)

/** Behind the focused button */
@Composable
fun skinButtonFocused(): Color =
    when (LocalSkin.current) {
        AppSkin.SKIN_MARQUEE -> Marquee.light
        AppSkin.SKIN_GLASS -> Glass.ice
        else -> MaterialTheme.colorScheme.onSurface
    }

/** Inside the button, over its color */
@Composable
fun Modifier.skinButtonShine(): Modifier =
    if (LocalSkin.current == AppSkin.SKIN_GLASS) {
        // The letters are dark only while it is focused
        glassShine(lit = LocalContentColor.current.luminance() < .5f)
    } else {
        this
    }

/** The font of the tabs. Null: the system's */
@Composable
fun skinTabFont(): FontFamily? =
    when (LocalSkin.current) {
        AppSkin.SKIN_MARQUEE -> Marquee.font
        AppSkin.SKIN_POSTER -> Poster.font
        else -> null
    }

/** The marquee's font is much narrower than the others */
@Composable
fun skinTabSize(): TextUnit = if (LocalSkin.current == AppSkin.SKIN_MARQUEE) 22.sp else 16.sp

/** With a bite at each side */
private val ticket =
    GenericShape { size, _ ->
        val r = size.height * .12f
        val middle = size.height / 2
        lineTo(size.width, 0f)
        lineTo(size.width, middle - r)
        arcTo(Rect(Offset(size.width, middle), r), startAngleDegrees = 270f, sweepAngleDegrees = -180f, forceMoveTo = false)
        lineTo(size.width, size.height)
        lineTo(0f, size.height)
        lineTo(0f, middle + r)
        arcTo(Rect(Offset(0f, middle), r), startAngleDegrees = 90f, sweepAngleDegrees = -180f, forceMoveTo = false)
        close()
    }
