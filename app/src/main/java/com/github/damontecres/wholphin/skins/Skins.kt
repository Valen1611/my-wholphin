package com.github.damontecres.wholphin.skins

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.sp
import androidx.core.graphics.ColorUtils
import androidx.tv.material3.Typography
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.preferences.AppSkin
import com.github.damontecres.wholphin.services.BackdropResult
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.theme.ThemeColors
import com.github.damontecres.wholphin.ui.theme.colors.PurpleThemeColors
import org.jellyfin.sdk.model.api.BaseItemKind

/*
 * Fork: skins, see FORK_NOTES.md
 *
 * They run on a TV with 1 GB of memory: flat colors and plain shapes, without blurs, layers or endless animations.
 */

/** The skin of the whole app */
val LocalSkin = staticCompositionLocalOf { AppSkin.SKIN_ORIGINAL }

/** The skin of the rows and header of a page. The original one in pages that skins don't lay out */
val LocalPageSkin = staticCompositionLocalOf { AppSkin.SKIN_ORIGINAL }

val AppSkin.isOriginal: Boolean get() = this != AppSkin.SKIN_MARQUEE && this != AppSkin.SKIN_POSTER && this != AppSkin.SKIN_GLASS

/** Null: the colors chosen in "Application Theme" */
val AppSkin.themeColors: ThemeColors?
    get() =
        when (this) {
            AppSkin.SKIN_MARQUEE -> MarqueeColors
            AppSkin.SKIN_POSTER -> PosterColors
            AppSkin.SKIN_GLASS -> GlassColors
            else -> null
        }

val AppSkin.typography: Typography?
    get() =
        when (this) {
            AppSkin.SKIN_MARQUEE -> MarqueeTypography
            AppSkin.SKIN_POSTER -> PosterTypography
            AppSkin.SKIN_GLASS -> GlassTypography
            else -> null
        }

object Marquee {
    val font = FontFamily(Font(R.font.league_gothic))
    val curtain = Color(0xFF4A0B16)
    val dark = Color(0xFF23050A)
    val frame = Color(0xFF2C060D)
    val light = Color(0xFFFFD98A)
    val bulbOn = Color(0xFFFFE7AC)
    val bulbDim = Color(0xFFFFC44D)
    val sign = Color(0xFFFFF1CF)
    val signEdge = Color(0xFFB3202F)
    val signLine = Color(0xFFC9B58A)
    val letters = Color(0xFF1B1012)
}

object Poster {
    val font = FontFamily(Font(R.font.anton))
    val ground = Color(0xFF27343E)
    val dark = Color(0xFF12181D)
    val paper = Color(0xFFF7F1E3)
}

private fun colors(
    background: Color,
    surface: Color,
    surfaceVariant: Color,
    text: Color,
    dimText: Color,
    accent: Color,
    onAccent: Color,
    container: Color,
): ThemeColors =
    object : ThemeColors {
        override val darkScheme =
            PurpleThemeColors.darkScheme.copy(
                primary = accent,
                onPrimary = onAccent,
                primaryContainer = container,
                onPrimaryContainer = text,
                secondary = accent,
                onSecondary = onAccent,
                secondaryContainer = container,
                onSecondaryContainer = text,
                tertiary = accent,
                onTertiary = onAccent,
                tertiaryContainer = container,
                onTertiaryContainer = text,
                background = background,
                onBackground = text,
                surface = surface,
                onSurface = text,
                surfaceVariant = surfaceVariant,
                onSurfaceVariant = dimText,
                surfaceTint = accent,
                inverseSurface = text,
                inverseOnSurface = onAccent,
                border = accent,
            )
        override val darkSchemeMaterial =
            PurpleThemeColors.darkSchemeMaterial.copy(
                primary = accent,
                onPrimary = onAccent,
                primaryContainer = container,
                onPrimaryContainer = text,
                secondary = accent,
                onSecondary = onAccent,
                secondaryContainer = container,
                onSecondaryContainer = text,
                tertiary = accent,
                onTertiary = onAccent,
                tertiaryContainer = container,
                onTertiaryContainer = text,
                background = background,
                onBackground = text,
                surface = surface,
                onSurface = text,
                surfaceVariant = surfaceVariant,
                onSurfaceVariant = dimText,
                surfaceTint = accent,
                inverseSurface = text,
                inverseOnSurface = onAccent,
            )

        // The app is always dark
        override val lightScheme = darkScheme
        override val lightSchemeMaterial = darkSchemeMaterial
    }

private val MarqueeColors by lazy {
    colors(
        background = Marquee.curtain,
        surface = Color(0xFF3A0811),
        surfaceVariant = Marquee.frame,
        text = Color(0xFFFFF3DC),
        dimText = Color(0xFFE9C9C2),
        accent = Marquee.light,
        onAccent = Marquee.letters,
        container = Color(0xFF7A1726),
    )
}

private val PosterColors by lazy {
    colors(
        background = Poster.ground,
        surface = Color(0xFF1B242B),
        surfaceVariant = Poster.dark,
        text = Poster.paper,
        dimText = Color(0xFFD8D3C6),
        accent = Poster.paper,
        onAccent = Poster.dark,
        container = Color(0xFF465663),
    )
}

private val GlassColors by lazy {
    colors(
        background = Glass.ground,
        surface = Color(0xFF14283F),
        surfaceVariant = Color(0xFF274059),
        text = Glass.text,
        dimText = Glass.dimText,
        accent = Glass.ice,
        onAccent = Glass.dark,
        container = Color(0xFF2F5478),
    )
}

/** Titles in the skin's font, the rest in the system's: long texts read better, and there is less to load */
private fun titlesIn(
    font: FontFamily,
    titleLarge: Int,
): Typography {
    val base = Typography()

    fun TextStyle.skin() = copy(fontFamily = font)
    return base.copy(
        displayLarge = base.displayLarge.skin(),
        displayMedium = base.displayMedium.skin(),
        displaySmall = base.displaySmall.skin(),
        headlineLarge = base.headlineLarge.skin(),
        headlineMedium = base.headlineMedium.skin(),
        headlineSmall = base.headlineSmall.skin(),
        titleLarge = base.titleLarge.skin().copy(fontSize = titleLarge.sp),
    )
}

private val MarqueeTypography by lazy { titlesIn(Marquee.font, titleLarge = 26) }
private val PosterTypography by lazy { titlesIn(Poster.font, titleLarge = 20) }
private val GlassTypography by lazy { titlesIn(FontFamily.SansSerif, titleLarge = 19) }

/**
 * The flat color behind the poster skin, taken from what is focused. Always dark: it fills the screen, often at night,
 * and light text has to read well on it.
 */
fun posterGround(backdrop: BackdropResult): Color? {
    val color =
        listOf(backdrop.tertiaryColor, backdrop.secondaryColor, backdrop.primaryColor)
            .firstOrNull { it.isSpecified && it.alpha > 0f }
            ?: return null
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(color.copy(alpha = 1f).toArgb(), hsl)
    return Color.hsl(hsl[0], hsl[1].coerceAtMost(MAX_SATURATION), GROUND_LIGHTNESS)
}

private const val MAX_SATURATION = .5f
private const val GROUND_LIGHTNESS = .24f

/** Libraries and the like: their pages are drawn with rows or grids, without the picture of one item behind */
private val folders =
    setOf(
        BaseItemKind.COLLECTION_FOLDER,
        BaseItemKind.USER_VIEW,
        BaseItemKind.FOLDER,
        BaseItemKind.PLAYLISTS_FOLDER,
    )

private val laidOut =
    setOf(
        BaseItemKind.MOVIE,
        BaseItemKind.VIDEO,
        BaseItemKind.MUSIC_VIDEO,
        BaseItemKind.SERIES,
        BaseItemKind.EPISODE,
    )

/**
 * Whether the page is about one item that skins have no design for, like a person or an album: they show its picture
 * behind and leave the page as it is
 */
val Destination.keepsLayout: Boolean
    get() =
        when (this) {
            is Destination.MediaItem -> type !in folders && type !in laidOut
            is Destination.DiscoveredItem -> true
            else -> false
        }
