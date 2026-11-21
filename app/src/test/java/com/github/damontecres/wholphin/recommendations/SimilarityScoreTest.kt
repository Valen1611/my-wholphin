package com.github.damontecres.wholphin.recommendations

import com.github.damontecres.wholphin.recommendations.cache.LibraryItem
import com.github.damontecres.wholphin.recommendations.profile.Dimension
import com.github.damontecres.wholphin.recommendations.profile.PersonRef
import com.github.damontecres.wholphin.recommendations.profile.UserProfileBuilder.Companion.similarityScore
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.NameGuidPair
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

/**
 * Based on a real case: /Similar for Dunkirk returned every movie sharing a single genre
 */
class SimilarityScoreTest {
    private fun pair(name: String) = NameGuidPair(name, UUID.nameUUIDFromBytes(name.toByteArray()))

    private fun movie(
        year: Int,
        genres: List<String>,
        studios: List<String> = emptyList(),
    ) = LibraryItem(
        id = UUID.randomUUID(),
        type = BaseItemKind.MOVIE,
        name = "",
        genres = genres.map(::pair),
        studios = studios.map(::pair),
        tags = emptyList(),
        productionYear = year,
        communityRating = null,
        runTimeTicks = null,
        dateCreatedMs = null,
        played = false,
        playCount = 0,
        lastPlayedMs = null,
        isFavorite = false,
        dtoJson = "{}",
    )

    private fun person(
        name: String,
        dimension: Dimension,
    ) = PersonRef(UUID.nameUUIDFromBytes(name.toByteArray()).toString(), name, dimension)

    private val dunkirk = movie(2017, listOf("Action", "War", "Drama"), listOf("Syncopy", "Warner Bros."))
    private val dunkirkPeople =
        listOf(person("Christopher Nolan", Dimension.DIRECTOR), person("Michael Caine", Dimension.ACTOR))

    private fun passes(score: Int) = score >= RecommendationTuning.SIMILAR_MIN_SCORE

    @Test
    fun `same director and studios is similar`() {
        val prestige = movie(2006, listOf("Drama", "Mystery"), listOf("Syncopy", "Warner Bros."))
        val people = listOf(person("Christopher Nolan", Dimension.DIRECTOR), person("Michael Caine", Dimension.ACTOR))
        assertTrue(passes(similarityScore(dunkirk, dunkirkPeople, prestige, people)))
    }

    @Test
    fun `sharing only generic genres and the decade is not similar`() {
        val apes = movie(2017, listOf("War", "Drama"), listOf("20th Century"))
        val casinoRoyale = movie(2006, listOf("Action"), listOf("Eon"))
        assertTrue(!passes(similarityScore(dunkirk, dunkirkPeople, apes, emptyList())))
        assertTrue(!passes(similarityScore(dunkirk, dunkirkPeople, casinoRoyale, emptyList())))
    }

    @Test
    fun `same director alone is similar`() {
        val other = movie(1998, listOf("Thriller"))
        assertTrue(passes(similarityScore(dunkirk, dunkirkPeople, other, listOf(person("Christopher Nolan", Dimension.DIRECTOR)))))
    }
}
