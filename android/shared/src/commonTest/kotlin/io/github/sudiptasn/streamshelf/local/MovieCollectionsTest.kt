package io.github.sudiptasn.streamshelf.local

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MovieCollectionsTest {
    @Test
    fun avengersDoomsdayExcludesSpinoffsAnd1998Remake() {
        val col = MovieCollections.detectSingle("Avengers: Doomsday", 2026)
        assertEquals("The Avengers Collection", col)

        assertTrue(MovieCollections.belongsTo("The Avengers", col!!))
        assertTrue(MovieCollections.belongsTo("Avengers: Age of Ultron", col))
        assertTrue(MovieCollections.belongsTo("Avengers: Infinity War", col))
        assertTrue(MovieCollections.belongsTo("Avengers: Endgame", col))
        assertTrue(MovieCollections.belongsTo("Avengers: Doomsday", col))

        assertFalse(MovieCollections.belongsTo("Avengers Grimm", col))
        assertFalse(MovieCollections.belongsTo("Avengers Grimm: Time Wars", col))
        assertFalse(MovieCollections.belongsTo("Ultimate Avengers", col))
        assertFalse(MovieCollections.belongsTo("Next Avengers: Heroes of Tomorrow", col))
        assertFalse(MovieCollections.belongsTo("The Avengers: United They Stand", col))
        assertFalse(MovieCollections.belongsTo("The Avengers: Earth's Mightiest Heroes", col))
        assertFalse(MovieCollections.belongsTo("Avengers Confidential: Black Widow & Punisher", col))
        assertFalse(MovieCollections.belongsTo("LEGO Marvel Super Heroes: Avengers Reassembled", col))

        val candidates = listOf(
            MovieCollections.FallbackCandidate("tt0118661", "The Avengers", 1998),
            MovieCollections.FallbackCandidate("tt0848228", "The Avengers", 2012),
            MovieCollections.FallbackCandidate("tt2395427", "Avengers: Age of Ultron", 2015),
            MovieCollections.FallbackCandidate("tt4154756", "Avengers: Infinity War", 2018),
            MovieCollections.FallbackCandidate("tt4154796", "Avengers: Endgame", 2019),
            MovieCollections.FallbackCandidate("tt21357150", "Avengers: Doomsday", 2026),
            MovieCollections.FallbackCandidate("tt4296026", "Avengers Grimm", 2015),
            MovieCollections.FallbackCandidate("tt0491703", "Ultimate Avengers", 2006),
            MovieCollections.FallbackCandidate("tt3482378", "Avengers Confidential: Black Widow & Punisher", 2014),
        )
        val filtered = MovieCollections.filterFallbackCandidates(
            candidates = candidates,
            anchorId = "tt21357150",
            anchorYear = 2026,
            collectionName = col,
        )
        assertEquals(
            listOf("tt0848228", "tt2395427", "tt4154756", "tt4154796", "tt21357150"),
            filtered.map { it.id },
        )
    }

    @Test
    fun standalone1998AvengersAnd1984DuneAreNotGrouped() {
        assertNull(MovieCollections.detectSingle("The Avengers", 1998))
        assertNull(MovieCollections.detectSingle("Dune", 1984))
        assertNull(MovieCollections.detectSingle("Dune Drifter", 2020))
        assertEquals("Dune Collection", MovieCollections.detectSingle("Dune: Part Two", 2024))
    }

    @Test
    fun duneFallbackRejectsDrifterAnd1984Version() {
        val col = "Dune Collection"
        assertTrue(MovieCollections.belongsTo("Dune", col))
        assertTrue(MovieCollections.belongsTo("Dune: Part Two", col))
        assertTrue(MovieCollections.belongsTo("Dune: Part Three", col))
        assertFalse(MovieCollections.belongsTo("Dune Drifter", col))
        assertFalse(MovieCollections.belongsTo("Planet Dune", col))

        val filtered = MovieCollections.filterFallbackCandidates(
            candidates = listOf(
                MovieCollections.FallbackCandidate("tt0087182", "Dune", 1984),
                MovieCollections.FallbackCandidate("tt1160419", "Dune", 2021),
                MovieCollections.FallbackCandidate("tt15239678", "Dune: Part Two", 2024),
                MovieCollections.FallbackCandidate("tt11835714", "Dune Drifter", 2020),
            ),
            anchorId = "tt15239678",
            anchorYear = 2024,
            collectionName = col,
        )
        assertEquals(listOf("tt1160419", "tt15239678"), filtered.map { it.id })
    }

    @Test
    fun knivesOutAndDespicableMeCrossTitlesStillWork() {
        assertTrue(MovieCollections.belongsTo("Glass Onion", "Knives Out Collection"))
        assertTrue(MovieCollections.belongsTo("Minions", "Despicable Me Collection"))
        assertFalse(MovieCollections.belongsTo("Avatar: The Last Airbender", "Avatar Collection"))
    }
}
