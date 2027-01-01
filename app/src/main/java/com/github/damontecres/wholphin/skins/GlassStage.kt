package com.github.damontecres.wholphin.skins

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Matrix
import android.graphics.Shader
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.util.lerp
import androidx.core.graphics.createBitmap
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.BitmapImage
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.request.transformations
import coil3.size.Scale
import coil3.toBitmap
import com.github.damontecres.wholphin.ui.nav.ApplicationContentViewModel
import com.github.damontecres.wholphin.ui.nav.Destination
import java.time.LocalDate
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/*
 * Fork: what is behind the pages with the glass skin, see FORK_NOTES.md
 *
 * The picture of what is focused fills the screen, and a sheet of frosted glass covers part of it. Pages say where their
 * sheet goes (GlassSheet), and what floats over the picture takes its frost from here too (Modifier.frosted), so it is
 * always the frost of what is right behind.
 */

/**
 * A picture as it is, and frosted
 *
 * @param url null for the wave, which is there when there isn't a picture
 */
class GlassPicture(
    val url: String?,
    val sharp: Bitmap,
    val frost: Bitmap,
) {
    /** What the pages are on. The wave is dark enough to be seen as it is */
    val sheet = if (url == null) sharp else frost

    val size = Size(sharp.width.toFloat(), sharp.height.toFloat())
}

/** The one screen there is. The pages and what is behind them are apart in upstream's layout, and both need it */
object GlassStage {
    var picture by mutableStateOf<GlassPicture?>(null)
        private set

    /** The one that [picture] is fading in over */
    var previous by mutableStateOf<GlassPicture?>(null)
        private set
    var fade by mutableFloatStateOf(1f)
        private set
    var size by mutableStateOf(Size.Zero)
    var origin by mutableStateOf(Offset.Zero)

    /** Width of the picture beside the sheet, or 0. The picture is centered in it */
    var side by mutableFloatStateOf(0f)

    val sheets = mutableStateMapOf<Destination, GlassSheet>()

    fun show(next: GlassPicture?) {
        if (next != null && picture != null && next.url == picture?.url) return
        previous = picture
        picture = next
        fade = 0f
    }

    suspend fun fadeIn() {
        animate(fade, 1f, animationSpec = tween(FADE_MS)) { value, _ -> fade = value }
        previous = null
    }

    /** The player needs the memory */
    fun release() {
        picture = null
        previous = null
        fade = 1f
    }

    private const val FADE_MS = 250
}

/** Where the sheet of a page starts, in pixels of the screen. 0 for both when it covers everything */
class GlassSheet {
    var top by mutableFloatStateOf(0f)
    var left by mutableFloatStateOf(0f)

    val kind: Kind
        get() =
            when {
                left > 0f -> Kind.BESIDE
                top > 0f -> Kind.BELOW
                else -> Kind.EVERYWHERE
            }

    enum class Kind { EVERYWHERE, BELOW, BESIDE }
}

private fun kindOf(destination: Destination) = GlassStage.sheets[destination]?.kind ?: GlassSheet.Kind.EVERYWHERE

/** Of the page */
val LocalGlassSheet = staticCompositionLocalOf { GlassSheet() }

@Composable
fun rememberGlassSheet(destination: Destination): GlassSheet {
    val sheet = remember(destination) { GlassSheet() }
    DisposableEffect(destination) {
        GlassStage.sheets[destination] = sheet
        onDispose { if (GlassStage.sheets[destination] === sheet) GlassStage.sheets.remove(destination) }
    }
    return sheet
}

/** The sheet starts [below] the top of this, and follows it when the page scrolls */
@Composable
fun Modifier.glassSheetTop(below: Dp): Modifier {
    val sheet = LocalGlassSheet.current
    val offset = with(LocalDensity.current) { below.toPx() }
    DisposableEffect(sheet) { onDispose { sheet.top = 0f } }
    return onGloballyPositioned {
        // Out of the screen it covers everything
        sheet.top = max(0f, it.positionInRoot().y - GlassStage.origin.y + offset)
    }
}

@Composable
fun GlassSheetSide(width: Dp) {
    val sheet = LocalGlassSheet.current
    val px = with(LocalDensity.current) { width.toPx() }
    DisposableEffect(sheet, px) {
        sheet.left = px
        onDispose { sheet.left = 0f }
    }
}

@Composable
fun GlassBackdrop(
    destination: Destination,
    viewModel: ApplicationContentViewModel,
) {
    val context = LocalContext.current
    val backdrop by viewModel.backdropService.backdropFlow.collectAsStateWithLifecycle()
    LaunchedEffect(backdrop.imageUrl) {
        val url = backdrop.imageUrl
        // It is also null while the next one is on its way
        if (url == null && GlassStage.picture != null) delay(NO_PICTURE_MS)
        if (GlassStage.picture == null || GlassStage.picture?.url != url) {
            GlassStage.show(url?.let { loadPicture(context, it) } ?: wavePicture())
        }
    }
    GlassBackdrop(destination)
}

@Composable
fun GlassBackdrop(destination: Destination) {
    LaunchedEffect(GlassStage.picture) { GlassStage.fadeIn() }
    DisposableEffect(Unit) { onDispose { GlassStage.release() } }

    val shown = remember { ShownSheet() }
    val kind by remember(destination) { derivedStateOf { kindOf(destination) } }
    // The sheet slides when going to another page or tab, and otherwise follows the scroll
    val slide = remember(destination, kind) { Animatable(0f).also { shown.leave() } }
    LaunchedEffect(slide) { slide.animateTo(1f, tween(SLIDE_MS)) }
    LaunchedEffect(destination, kind) { GlassStage.side = GlassStage.sheets[destination]?.left ?: 0f }

    Spacer(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned {
                GlassStage.size = it.size.toSize()
                GlassStage.origin = it.positionInRoot()
            }.drawWithCache {
                val current = GlassStage.picture
                val previous = GlassStage.previous
                val frost = bitmapBrush(current?.sheet, coverRect(current, size, 0f), Offset.Zero)
                val previousFrost = bitmapBrush(previous?.sheet, coverRect(previous, size, 0f), Offset.Zero)
                val radius = SHEET_RADIUS.toPx()
                val inset = SHEET_INSET.toPx()
                val opened = SHEET_OPENED.toPx()
                val band = SHINE_BAND.toPx()
                val line = 1.dp.toPx()
                onDrawBehind {
                    // While they differ, the slide for the new one hasn't started
                    if (kindOf(destination) == kind) {
                        val sheet = GlassStage.sheets[destination]
                        shown.update(sheet?.left ?: 0f, sheet?.top ?: 0f, slide.value)
                    }
                    val beside = shown.left > 0f
                    val open = min(1f, max(shown.top, shown.left) / opened)
                    val rect = sheetRect(size, shown.left, shown.top, inset * open, radius)
                    val fade = GlassStage.fade

                    if (open > 0f) {
                        // Beside the sheet, nothing is drawn under it
                        clipRect(right = if (beside) rect.left + 1 else size.width) {
                            if (fade < 1f) drawSharp(previous, shown.left, 1f)
                            drawSharp(current, shown.left, fade)
                        }
                    }
                    val corner = CornerRadius(radius * open)
                    if (fade < 1f) drawRoundRect(previousFrost, rect.topLeft, rect.size, corner)
                    drawRoundRect(frost, rect.topLeft, rect.size, corner, alpha = fade)
                    if (open > 0f) {
                        if (!beside) {
                            // Like the title bar of a window, with the name of the first row in it
                            clipRect(bottom = rect.top + band) {
                                val shine = whiteFade(Glass.SHINE_TOP, Glass.SHINE_MIDDLE, rect.top, rect.top + band)
                                drawRoundRect(shine, rect.topLeft, rect.size, corner, alpha = open)
                            }
                        }
                        glassEdge(rect, corner, line, open)
                    }
                }
            },
    )
}

/** A dark line around the glass and a light one inside, which make it look thick */
private fun DrawScope.glassEdge(
    rect: Rect,
    corner: CornerRadius,
    line: Float,
    alpha: Float = 1f,
) {
    val stroke = Stroke(line)
    val outer = rect.deflate(line / 2)
    val inner = rect.deflate(line * 1.5f)
    drawRoundRect(darkEdge, outer.topLeft, outer.size, corner, stroke, alpha)
    drawRoundRect(lightEdge, inner.topLeft, inner.size, corner, stroke, alpha)
}

/** What is drawn, on its way from where the last page had it. Only used while drawing, so it isn't state */
private class ShownSheet {
    var left = 0f
        private set
    var top = 0f
        private set
    private var fromLeft = 0f
    private var fromTop = 0f

    fun leave() {
        fromLeft = left
        fromTop = top
    }

    fun update(
        toLeft: Float,
        toTop: Float,
        progress: Float,
    ) {
        left = lerp(fromLeft, toLeft, progress)
        top = lerp(fromTop, toTop, progress)
    }
}

private fun DrawScope.drawSharp(
    picture: GlassPicture?,
    side: Float,
    alpha: Float,
) {
    if (picture == null) {
        drawRect(Glass.dark, alpha = alpha)
        return
    }
    val rect = coverRect(picture, size, side)
    drawImage(
        image = picture.sharp.asImageBitmap(),
        dstOffset = IntOffset(rect.left.roundToInt(), rect.top.roundToInt()),
        dstSize = IntSize(rect.width.roundToInt(), rect.height.roundToInt()),
        alpha = alpha,
    )
}

/** A pane of glass over the picture, for what isn't on the sheet. Without [radius] it is a bar along the top of the screen */
@Composable
fun Modifier.frosted(radius: Dp? = null): Modifier {
    var origin by remember { mutableStateOf(Offset.Zero) }
    return onGloballyPositioned { origin = it.positionInRoot() - GlassStage.origin }
        .drawWithCache {
            val current = GlassStage.picture
            val previous = GlassStage.previous
            val stage = GlassStage.size
            val side = GlassStage.side
            val frost = bitmapBrush(current?.frost, coverRect(current, stage, side), origin)
            val previousFrost = bitmapBrush(previous?.frost, coverRect(previous, stage, side), origin)
            val corner = CornerRadius(radius?.toPx() ?: 0f)
            val shine = shine(Glass.SHINE_TOP, Glass.SHINE_MIDDLE, 0f, Glass.SHINE_FOOT, Color.White, size.height)
            val line = 1.dp.toPx()
            onDrawBehind {
                val fade = GlassStage.fade
                if (fade < 1f) drawRoundRect(previousFrost, cornerRadius = corner)
                drawRoundRect(frost, cornerRadius = corner, alpha = fade)
                drawRoundRect(shine, cornerRadius = corner)
                if (radius != null) {
                    glassEdge(Rect(Offset.Zero, size), corner, line)
                } else {
                    drawRect(lightEdge, Offset(0f, size.height - 2 * line), Size(size.width, line))
                    drawRect(darkEdge, Offset(0f, size.height - line), Size(size.width, line))
                }
            }
        }
}

/** A button of the menu or a tab, like the ones of the Windows 7 taskbar. Draws nothing if it is neither focused nor selected */
fun Modifier.glassTile(
    focused: Boolean,
    selected: Boolean,
    radius: Dp = TILE_RADIUS,
): Modifier =
    if (!focused && !selected) {
        this
    } else {
        drawWithCache {
            val corner = CornerRadius(min(radius.toPx(), size.minDimension / 2))
            val brush =
                if (focused) {
                    litShine(size.height)
                } else {
                    shine(Glass.TILE_TOP, Glass.TILE_MIDDLE, .02f, .2f, Glass.glow, size.height)
                }
            val line = 1.dp.toPx()
            val edge = Rect(Offset.Zero, size).deflate(line / 2)
            onDrawBehind {
                drawRoundRect(brush, cornerRadius = corner)
                drawRoundRect(lightEdge, edge.topLeft, edge.size, corner, Stroke(line))
            }
        }
    }

/** Over the plain color of a round button. [lit]: it is focused */
fun Modifier.glassShine(lit: Boolean): Modifier =
    drawWithCache {
        val corner = CornerRadius(size.minDimension / 2)
        val brush =
            if (lit) {
                litShine(size.height)
            } else {
                shine(Glass.SHINE_TOP, Glass.SHINE_MIDDLE, 0f, Glass.SHINE_FOOT, Color.White, size.height)
            }
        val line = 1.dp.toPx()
        val edge = Rect(Offset.Zero, size).deflate(line / 2)
        onDrawBehind {
            drawRoundRect(brush, cornerRadius = corner)
            drawRoundRect(lightEdge, edge.topLeft, edge.size, corner, Stroke(line))
        }
    }

/** The round blue button at the start of the menu */
fun Modifier.glassOrb(): Modifier =
    drawWithCache {
        val radius = size.minDimension / 2
        val middle = size.center
        val blue =
            Brush.radialGradient(
                0f to Color(0xFF7FD6FF),
                .5f to Color(0xFF1F7FD0),
                1f to Color(0xFF0A3A78),
                center = Offset(middle.x, middle.y + radius * .9f),
                radius = radius * 2,
            )
        val line = 1.dp.toPx()
        onDrawBehind {
            drawCircle(blue, radius, middle)
            drawCircle(lightEdge, radius - line / 2, middle, style = Stroke(line))
        }
    }

/** The slanted shine over a poster, and an edge: a dark one would be lost over a dark picture */
fun Modifier.glassCover(radius: Dp): Modifier =
    drawWithCache {
        val shine =
            Path().apply {
                lineTo(size.width, 0f)
                lineTo(size.width, size.height * .22f)
                lineTo(0f, size.height * .58f)
                close()
            }
        val brush = whiteFade(.28f, .05f, 0f, size.height * .58f)
        val line = 1.dp.toPx()
        val edge = Rect(Offset.Zero, size).deflate(line / 2)
        val corner = CornerRadius(radius.toPx())
        onDrawWithContent {
            drawContent()
            drawPath(shine, brush)
            drawRoundRect(lightEdge, edge.topLeft, edge.size, corner, Stroke(line))
        }
    }

/** The picture as it is, in a window in the glass */
fun Modifier.clearWindow(radius: Dp): Modifier =
    drawWithCache {
        val current = GlassStage.picture
        val image = bitmapBrush(current?.sharp, coverRect(current, size, 0f), Offset.Zero)
        val corner = CornerRadius(radius.toPx())
        val line = 1.dp.toPx()
        onDrawBehind {
            drawRoundRect(image, cornerRadius = corner)
            glassEdge(Rect(Offset.Zero, size), corner, line)
        }
    }

/** Where the picture goes to cover [area], or only the [side] of it. A bit above the middle, where the faces are */
fun coverRect(
    picture: Size,
    area: Size,
    side: Float,
): Rect {
    if (picture.isEmpty() || area.isEmpty()) return Rect(Offset.Zero, area)
    val scale = max(area.width / picture.width, area.height / picture.height)
    val width = picture.width * scale
    val height = picture.height * scale
    val x = (if (side > 0f) side - width else area.width - width) / 2
    return Rect(Offset(x, (area.height - height) * .3f), Size(width, height))
}

private fun coverRect(
    picture: GlassPicture?,
    area: Size,
    side: Float,
) = coverRect(picture?.size ?: Size.Zero, area, side)

/** The sheet hangs out of the screen at the sides it reaches, so its edge doesn't show there */
fun sheetRect(
    screen: Size,
    left: Float,
    top: Float,
    inset: Float,
    radius: Float,
): Rect =
    if (left > 0f) {
        Rect(left, if (top > 0f) top else -radius, screen.width + radius, screen.height + radius)
    } else {
        Rect(inset, top, screen.width - inset, screen.height + radius)
    }

/** [where] the bitmap goes in the screen, as seen from something at [origin] */
private fun bitmapBrush(
    bitmap: Bitmap?,
    where: Rect,
    origin: Offset,
): Brush {
    // Only until the first one is ready
    if (bitmap == null) return SolidColor(Glass.dark)
    val shader = BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
    shader.setLocalMatrix(
        Matrix().apply {
            setScale(where.width / bitmap.width, where.height / bitmap.height)
            postTranslate(where.left - origin.x, where.top - origin.y)
        },
    )
    return ShaderBrush(shader)
}

/** Light on the top half, and at once less below. [foot] is of another color, like light coming from under it */
private fun shine(
    top: Float,
    middle: Float,
    below: Float,
    foot: Float,
    footColor: Color,
    height: Float,
) = Brush.verticalGradient(
    0f to Color.White.copy(alpha = top),
    .48f to Color.White.copy(alpha = middle),
    .48f to footColor.copy(alpha = below),
    1f to footColor.copy(alpha = foot),
    endY = height,
)

private fun litShine(height: Float) =
    Brush.verticalGradient(
        0f to Color.White,
        .48f to Color(0xFFD3EFFF),
        .48f to Color(0xFF9BDBFF),
        1f to Color(0xFFCDF0FF),
        endY = height,
    )

private fun whiteFade(
    from: Float,
    to: Float,
    top: Float,
    bottom: Float,
) = Brush.verticalGradient(listOf(Color.White.copy(alpha = from), Color.White.copy(alpha = to)), top, bottom)

private suspend fun wavePicture(): GlassPicture =
    withContext(Dispatchers.Default) {
        val pixels = wave(LocalDate.now().monthValue)
        val sharp = createBitmap(WAVE_WIDTH, WAVE_HEIGHT).apply { setPixels(pixels, 0, WAVE_WIDTH, 0, 0, WAVE_WIDTH, WAVE_HEIGHT) }
        val height = frostHeight(WAVE_WIDTH, WAVE_HEIGHT)
        val frosted = frost(pixels, WAVE_WIDTH, WAVE_HEIGHT)
        val frost = createBitmap(FROST_WIDTH, height).apply { setPixels(frosted, 0, FROST_WIDTH, 0, 0, FROST_WIDTH, height) }
        GlassPicture(null, sharp, frost)
    }

/** Null if it can't be loaded */
private suspend fun loadPicture(
    context: Context,
    url: String,
): GlassPicture? {
    val metrics = context.resources.displayMetrics

    suspend fun load(build: ImageRequest.Builder.() -> Unit) =
        (context.imageLoader.execute(ImageRequest.Builder(context).data(url).scale(Scale.FILL).apply(build).build()) as? SuccessResult)
            ?.image
            ?.let { (it as? BitmapImage)?.bitmap ?: it.toBitmap() }
    val sharp = load { size(metrics.widthPixels, metrics.heightPixels) } ?: return null
    // The same file, which is on the disk by now, read at an eighth of its size: it asks the server for nothing else
    val frost =
        load {
            size(metrics.widthPixels / 8, metrics.heightPixels / 8)
            allowHardware(false)
            transformations(FrostTransformation())
        } ?: return null
    return GlassPicture(url, sharp, frost)
}

private const val NO_PICTURE_MS = 1_200L
private const val SLIDE_MS = 250

private val darkEdge = Color(0xC0040E1C)
private val lightEdge = Color(0x5CFFFFFF)

private val SHEET_RADIUS = 9.dp
private val TILE_RADIUS = 4.dp

/** Of the picture at both sides of the sheet, until it has [SHEET_OPENED] above */
private val SHEET_INSET = 12.dp
private val SHEET_OPENED = 60.dp
private val SHINE_BAND = 38.dp
