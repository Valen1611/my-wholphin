package com.github.damontecres.wholphin.recommendations

import android.content.Context
import com.github.damontecres.wholphin.data.model.HomeRowConfig
import com.github.damontecres.wholphin.recommendations.cache.LibraryItem
import com.github.damontecres.wholphin.recommendations.profile.Affinity
import com.github.damontecres.wholphin.recommendations.profile.Dimension
import com.github.damontecres.wholphin.recommendations.profile.PersonItems
import com.github.damontecres.wholphin.recommendations.profile.TasteProfile
import com.github.damontecres.wholphin.recommendations.rows.CachedRow
import com.github.damontecres.wholphin.recommendations.rows.RowContext
import com.github.damontecres.wholphin.recommendations.rows.RowSelector
import com.github.damontecres.wholphin.recommendations.rows.TemplateType
import com.github.damontecres.wholphin.recommendations.rows.dailySeed
import io.mockk.every
import io.mockk.mockk
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.NameGuidPair
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.util.UUID

class RowSelectorTest {
    private val context =
        mockk<Context> {
            every { getString(any()) } answers { "res${firstArg<Int>()}" }
            every { getString(any(), *anyVararg()) } answers {
                "res${firstArg<Int>()}:" + (secondArg<Array<Any>>()).joinToString()
            }
        }

    private val drama = NameGuidPair("Drama", UUID.nameUUIDFromBytes("drama".toByteArray()))
    private val comedy = NameGuidPair("Comedy", UUID.nameUUIDFromBytes("comedy".toByteArray()))
    private val horror = NameGuidPair("Horror", UUID.nameUUIDFromBytes("horror".toByteArray()))
    private val scifi = NameGuidPair("SciFi", UUID.nameUUIDFromBytes("scifi".toByteArray()))
    private val genres = listOf(drama, comedy, horror, scifi)

    private val userA = UUID.nameUUIDFromBytes("userA".toByteArray())
    private val userB = UUID.nameUUIDFromBytes("userB".toByteArray())
    private val now = 1_800_000_000_000L

    private var counter = 0

    private fun item(
        kind: BaseItemKind,
        genre: NameGuidPair,
        year: Int,
        played: Boolean = false,
        rating: Float = 6.5f,
    ): LibraryItem {
        val n = counter++
        return LibraryItem(
            id = UUID.nameUUIDFromBytes("item$n".toByteArray()),
            type = kind,
            name = "Item $n",
            genres = listOf(genre),
            studios = emptyList(),
            tags = emptyList(),
            productionYear = year,
            communityRating = rating,
            runTimeTicks = 120L * 60 * 10_000_000,
            dateCreatedMs = null,
            played = played,
            playCount = if (played) 1 else 0,
            lastPlayedMs = if (played) now - 86_400_000L else null,
            isFavorite = false,
            dtoJson = "{}",
        )
    }

    /** 8 unwatched movies per genre & decade combination, plus 8 series per genre */
    private val library: List<LibraryItem> =
        buildList {
            genres.forEach { genre ->
                listOf(1985, 1995, 2005, 2015).forEach { year ->
                    repeat(3) { add(item(BaseItemKind.MOVIE, genre, year)) }
                }
                repeat(8) { add(item(BaseItemKind.SERIES, genre, 2018)) }
            }
        }

    private fun profile(vararg dims: Pair<Dimension, Map<String, Double>>) =
        TasteProfile(
            dimensions =
                dims.associate { (dim, values) ->
                    dim to values.mapValues { Affinity(it.key, it.value) }
                },
            itemCount = 10,
        )

    private fun select(
        profile: TasteProfile,
        userId: UUID = userA,
        date: LocalDate = LocalDate.of(2026, 11, 21),
        items: List<LibraryItem> = library,
    ): List<CachedRow> = RowSelector.select(RowContext(context, items, profile, dailySeed(userId, date), now))

    private val List<CachedRow>.titles get() = map { (it.display.config as HomeRowConfig.GetItems).title }

    private val dramaFan =
        profile(
            Dimension.GENRE to mapOf(drama.id.toString() to 1.0, scifi.id.toString() to 0.6),
            Dimension.DECADE to mapOf("1990" to 1.0),
        )
    private val comedyFan =
        profile(
            Dimension.GENRE to mapOf(comedy.id.toString() to 1.0, horror.id.toString() to 0.7),
            Dimension.DECADE to mapOf("2010" to 1.0),
        )

    @Test
    fun `no row mixes movies and series`() {
        select(dramaFan).forEach { row ->
            val kinds = row.items.map { it.type }.toSet()
            assertEquals("Row ${row.display.title} has $kinds", 1, kinds.size)
            val filter = (row.display.config as HomeRowConfig.GetItems).filter
            assertEquals(kinds.toList(), filter.includeItemTypes)
        }
    }

    @Test
    fun `different histories give different rows`() {
        assertNotEquals(select(dramaFan).titles, select(comedyFan).titles)
    }

    @Test
    fun `stable within a day and across devices`() {
        // A fresh selection with the same inputs, like another TV with the same profile
        assertEquals(select(dramaFan).titles, select(dramaFan).titles)
        assertEquals(
            select(dramaFan).map { row -> row.items.map { it.id } },
            select(dramaFan).map { row -> row.items.map { it.id } },
        )
    }

    @Test
    fun `changes from day to day`() {
        val days = (1..14).map { select(dramaFan, date = LocalDate.of(2026, 11, it)) }
        val distinct = days.map { day -> day.titles to day.map { row -> row.items.map { it.id } } }.distinct()
        assertTrue("Expected variation across days, got ${distinct.size}", distinct.size > 1)
    }

    @Test
    fun `decade fan sees the decade row while it has unwatched items`() {
        val rows = select(dramaFan).titles
        assertTrue(rows.toString(), rows.any { it.contains(":90") })

        // Watch all 1990s movies: the decade row must go away
        val watched = library.map { if (it.productionYear == 1995) it.copy(played = true) else it }
        assertTrue(select(dramaFan, items = watched).titles.none { it.contains(":90") })
    }

    @Test
    fun `actor fan sees the actor row`() {
        val actorMovies = library.filter { it.type == BaseItemKind.MOVIE }.take(6)
        val actorFan =
            dramaFan.copy(
                people =
                    listOf(
                        PersonItems(
                            personId = UUID.randomUUID().toString(),
                            name = "Famous Actor",
                            dimension = Dimension.ACTOR,
                            affinity = 1.0,
                            itemIds = actorMovies.map { it.id.toString() },
                        ),
                    ),
            )
        assertTrue(select(actorFan).titles.any { it.contains("Famous Actor") })
    }

    @Test
    fun `rows with too few unwatched items are dropped`() {
        select(dramaFan).forEach { row ->
            val unwatched = row.items.count { !it.played }
            assertTrue(
                "${row.display.title} has $unwatched unwatched",
                unwatched >= RecommendationTuning.MIN_UNWATCHED_ITEMS || row.items.all { it.played },
            )
        }
    }

    @Test
    fun `unwatched items come first`() {
        val mixed = library.mapIndexed { i, it -> if (i % 3 == 0) it.copy(played = true) else it }
        select(dramaFan, items = mixed).forEach { row ->
            val firstWatched = row.items.indexOfFirst { it.played }
            if (firstWatched >= 0) {
                assertTrue(row.items.drop(firstWatched).all { it.played })
            }
        }
    }

    @Test
    fun `respects template caps`() {
        val rows = select(dramaFan)
        val genreRows = rows.count { (it.display.config as HomeRowConfig.GetItems).filter.genreIds != null }
        // Genre template cap + 1 exploration row
        assertTrue("$genreRows genre rows", genreRows <= RecommendationTuning.TEMPLATE_CAPS.getValue(TemplateType.GENRE) + 1)
        assertTrue(rows.size <= RecommendationTuning.MAX_DYNAMIC_ROWS + 1)
    }

    @Test
    fun `exploration row is a rarely watched genre`() {
        val exploration = select(dramaFan).titles.filter { it.contains(":") && (it.contains("Horror") || it.contains("Comedy")) }
        assertTrue(select(dramaFan).titles.toString(), exploration.size <= 2)
    }

    @Test
    fun `fallback without history shows genre and highly rated rows`() {
        val rated = library.mapIndexed { i, it -> if (i % 2 == 0) it.copy(communityRating = 8.2f) else it }
        val rows = RowSelector.fallback(RowContext(context, rated, TasteProfile.EMPTY, dailySeed(userB), now))
        assertTrue(rows.isNotEmpty())
        rows.forEach { row -> assertEquals(1, row.items.map { it.type }.toSet().size) }
    }

    @Test
    fun `for you list is one kind, unwatched, distinct and limited`() {
        val mixed = library.mapIndexed { i, it -> if (i % 4 == 0) it.copy(played = true) else it }
        listOf(BaseItemKind.MOVIE, BaseItemKind.SERIES).forEach { kind ->
            val forYou =
                RowSelector.forYou(RowContext(context, mixed, dramaFan, dailySeed(userA), now), kind, 15)
            assertTrue(forYou.isNotEmpty())
            assertTrue(forYou.size <= 15)
            assertTrue(forYou.all { it.type == kind && !it.played })
            assertEquals(forYou.size, forYou.distinctBy { it.id }.size)
        }
    }
}
