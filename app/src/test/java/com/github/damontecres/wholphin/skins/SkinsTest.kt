package com.github.damontecres.wholphin.skins

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.github.damontecres.wholphin.preferences.AppSkin
import com.github.damontecres.wholphin.services.BackdropResult
import com.github.damontecres.wholphin.ui.nav.Destination
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.BaseItemPerson
import org.jellyfin.sdk.model.api.PersonKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SkinsTest {
    private fun ground(color: Color) = posterGround(BackdropResult("id", "url", tertiaryColor = color.copy(alpha = .35f)))!!

    @Test
    fun `The poster's text reads well on any color`() {
        for (color in listOf(Color.Yellow, Color.White, Color.Red, Color.Blue, Color.Cyan, Color.Black, Color(0xFFF3C65A))) {
            val ground = ground(color)
            assertEquals(1f, ground.alpha)
            val contrast = (Poster.paper.luminance() + .05f) / (ground.luminance() + .05f)
            assertTrue("$color: $contrast", contrast >= 4.5f)
        }
    }

    @Test
    fun `Without colors there is no ground, and transparent ones are skipped`() {
        assertNull(posterGround(BackdropResult.NONE))
        val onlyPrimary =
            BackdropResult("id", "url", Color.Blue, Color.Transparent, Color.Transparent)
        assertEquals(ground(Color.Blue), posterGround(onlyPrimary))
    }

    @Test
    fun `Only pages of one item without a design keep upstream's`() {
        val id = UUID.randomUUID()
        assertTrue(Destination.MediaItem(id, BaseItemKind.PERSON).keepsLayout)
        assertTrue(Destination.MediaItem(id, BaseItemKind.MUSIC_ALBUM).keepsLayout)
        assertFalse(Destination.MediaItem(id, BaseItemKind.MOVIE).keepsLayout)
        assertFalse(Destination.SeriesOverview(id, BaseItemKind.SERIES).keepsLayout)
        assertFalse(Destination.MediaItem(id, BaseItemKind.COLLECTION_FOLDER).keepsLayout)
        assertFalse(Destination.Home().keepsLayout)
    }

    @Test
    fun `The main names of the credits`() {
        fun person(
            name: String?,
            kind: PersonKind,
        ) = BaseItemPerson(id = UUID.randomUUID(), name = name, type = kind)
        val people =
            listOf(
                person("Ana", PersonKind.ACTOR),
                person("Beto", PersonKind.DIRECTOR),
                person(" ", PersonKind.ACTOR),
                person("Ana", PersonKind.ACTOR),
                person("Caro", PersonKind.ACTOR),
                person("Dani", PersonKind.ACTOR),
            )
        assertEquals("Ana, Caro", people.names(PersonKind.ACTOR, 2))
        assertEquals("Beto", people.names(PersonKind.DIRECTOR, 2))
        assertNull(people.names(PersonKind.WRITER, 2))
        assertNull(null.names(PersonKind.ACTOR, 2))
    }

    @Test
    fun `Libraries have fewer columns, but always one`() {
        assertEquals(6, columnsFor(AppSkin.SKIN_ORIGINAL, 6))
        assertEquals(5, columnsFor(AppSkin.SKIN_MARQUEE, 6))
        assertEquals(4, columnsFor(AppSkin.SKIN_POSTER, 6))
        assertEquals(1, columnsFor(AppSkin.SKIN_MARQUEE, 1))
        assertEquals(1, columnsFor(AppSkin.SKIN_POSTER, 1))
    }

    @Test
    fun `The minute where it was left`() {
        assertNull(resumeMinute(null))
        assertNull(resumeMinute(0))
        assertNull(resumeMinute(599_999_999))
        assertEquals(38, resumeMinute(38 * 600_000_000L + 1))
    }
}
