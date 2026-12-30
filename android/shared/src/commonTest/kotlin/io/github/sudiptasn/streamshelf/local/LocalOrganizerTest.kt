package io.github.sudiptasn.streamshelf.local

import io.github.sudiptasn.streamshelf.platform.CinemetaMatch
import io.github.sudiptasn.streamshelf.platform.LocalFolderEntry
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LocalOrganizerTest {
    private fun file(rel: String, size: Long = 1000L): LocalFolderEntry = LocalFolderEntry(
        uri = "/root/$rel",
        name = rel.substringAfterLast('/'),
        relativePath = rel,
        isDir = false,
        sizeBytes = size,
        root = "/root",
    )

    private fun dir(rel: String): LocalFolderEntry = LocalFolderEntry(
        uri = "/root/$rel",
        name = rel.substringAfterLast('/'),
        relativePath = rel,
        isDir = true,
        sizeBytes = 0L,
        root = "/root",
    )

    @Test
    fun movieCollectionsDetectAndClusterConservatively() {
        assertEquals("Dune Collection", MovieCollections.detectSingle("Dune: Part Two"))
        assertEquals("Harry Potter Collection", MovieCollections.detectSingle("Harry Potter and the Chamber of Secrets"))
        assertEquals("John Wick Collection", MovieCollections.detectSingle("John Wick: Chapter 4"))
        assertEquals("My Saga Collection", MovieCollections.detectSingle("My Saga: Part II"))
        assertNull(MovieCollections.detectSingle("Inception"))
        assertNull(MovieCollections.detectSingle("Interstellar"))

        val clustered = MovieCollections.clusterByFranchise(
            listOf("Extraction", "Extraction 2", "Inception"),
        )
        assertEquals("Extraction Collection", clustered["extraction"])
        assertEquals("Extraction Collection", clustered["extraction 2"])
        assertNull(clustered["inception"])
    }

    @Test
    fun organizesShowsCollectionsMoviesAndSidecarsKeepingSourceNames() {
        val entries = listOf(
            file("Breaking.Bad.S01E03.1080p.WEB.x265.mkv"),
            file("Breaking.Bad.S01E03.1080p.WEB.x265.en.srt"),
            file("Dune.2021.1080p.BluRay.mkv"),
            file("Dune.Part.Two.2024.1080p.BluRay.mkv"),
            file("Inception.2010.1080p.BluRay.mkv"),
            file("Inception.2010.1080p.BluRay.srt"),
            file("VID_20261227_120000.mp4"),
        )
        val plan = LocalOrganizer.plan("/root", entries)
        assertEquals(1, plan.showCount)
        assertEquals(2, plan.collectionCount)
        assertEquals(1, plan.movieCount)
        assertEquals(2, plan.subtitleCount)
        assertEquals(1, plan.skippedUnrecognized)

        val show = plan.items.first { it.category == OrganizedCategory.SHOW }
        assertEquals(
            "Shows/Breaking Bad/Season 01/Breaking.Bad.S01E03.1080p.WEB.x265.mkv",
            show.videoMove.targetRel,
        )
        assertEquals(
            "Shows/Breaking Bad/Season 01/Breaking.Bad.S01E03.1080p.WEB.x265.en.srt",
            show.sidecarMoves.single().targetRel,
        )

        val duneTargets = plan.items.filter { it.category == OrganizedCategory.COLLECTION }.map { it.videoMove.targetRel }.toSet()
        assertEquals(
            setOf(
                "Movies/Dune Collection/Dune.2021.1080p.BluRay.mkv",
                "Movies/Dune Collection/Dune.Part.Two.2024.1080p.BluRay.mkv",
            ),
            duneTargets,
        )

        val movie = plan.items.first { it.category == OrganizedCategory.MOVIE }
        assertEquals("Movies/Inception (2010)/Inception.2010.1080p.BluRay.mkv", movie.videoMove.targetRel)
        assertEquals("Movies/Inception (2010)/Inception.2010.1080p.BluRay.srt", movie.sidecarMoves.single().targetRel)
    }

    @Test
    fun movesPackFoldersIntactAndSkipsAppManagedAlreadyOrganizedAndCollisions() {
        val entries = listOf(
            // Season pack folder with 2 episodes: moved intact to Shows/Andor/Season 01/<pack folder>/.
            dir("Andor.S01.1080p.WEB-DL"),
            file("Andor.S01.1080p.WEB-DL/Andor.S01E01.mkv"),
            file("Andor.S01.1080p.WEB-DL/Andor.S01E02.mkv"),
            // Trilogy pack folder with 2 movies: moved intact to Movies/LOTR Trilogy/<pack folder>/.
            dir("LOTR.Trilogy.1080p.BluRay"),
            file("LOTR.Trilogy.1080p.BluRay/LOTR.1.mkv"),
            file("LOTR.Trilogy.1080p.BluRay/LOTR.2.mkv"),
            // App-managed folder containing .streamshelf.json: skipped.
            dir("Movies/Managed (2022)"),
            file("Movies/Managed (2022)/.streamshelf.json"),
            file("Movies/Managed (2022)/Managed.2022.mkv"),
            // Already organized standalone movie.
            dir("Movies/Heat (1995)"),
            file("Movies/Heat (1995)/Heat.1995.mkv"),
            // Duplicate of already-organized Heat -> collision skip.
            file("Heat.1995.mkv"),
        )
        val plan = LocalOrganizer.plan(
            "/root",
            entries,
            metadataByRel = mapOf(
                "Heat.1995.mkv" to CinemetaMatch("tt0113277", "movie", "Heat", 1995, null, null),
                "Movies/Heat (1995)/Heat.1995.mkv" to CinemetaMatch("tt0113277", "movie", "Heat", 1995, null, null),
            ),
        )
        assertEquals(2, plan.packCount)
        assertEquals(0, plan.skippedPacks)
        assertEquals(1, plan.skippedAppManaged)
        assertEquals(1, plan.alreadyOrganized)
        assertEquals(1, plan.skippedCollisions)

        val showPack = plan.items.single { it.category == OrganizedCategory.SHOW }
        assertTrue(showPack.isPack)
        assertEquals("Shows/Andor/Season 01/Andor.S01.1080p.WEB-DL", showPack.folderLabel)
        assertEquals(
            setOf(
                "Shows/Andor/Season 01/Andor.S01.1080p.WEB-DL/Andor.S01E01.mkv",
                "Shows/Andor/Season 01/Andor.S01.1080p.WEB-DL/Andor.S01E02.mkv",
            ),
            (listOf(showPack.videoMove) + showPack.sidecarMoves).map { it.targetRel }.toSet(),
        )

        val colPack = plan.items.single { it.category == OrganizedCategory.COLLECTION }
        assertTrue(colPack.isPack)
        assertEquals("Movies/LOTR Trilogy/LOTR.Trilogy.1080p.BluRay", colPack.folderLabel)
        assertEquals(
            setOf(
                "Movies/LOTR Trilogy/LOTR.Trilogy.1080p.BluRay/LOTR.1.mkv",
                "Movies/LOTR Trilogy/LOTR.Trilogy.1080p.BluRay/LOTR.2.mkv",
            ),
            (listOf(colPack.videoMove) + colPack.sidecarMoves).map { it.targetRel }.toSet(),
        )
    }

    @Test
    fun belongsToRejectsRandomPrefixCollisionsAndDocumentaries() {
        // Real sequels / franchise entries pass.
        assertTrue(MovieCollections.belongsTo("Dune", "Dune Collection"))
        assertTrue(MovieCollections.belongsTo("Dune: Part Two", "Dune Collection"))
        assertTrue(MovieCollections.belongsTo("Dune: Messiah", "Dune Collection"))
        assertTrue(MovieCollections.belongsTo("Harry Potter and the Chamber of Secrets", "Harry Potter Collection"))
        assertTrue(MovieCollections.belongsTo("John Wick: Chapter 4", "John Wick Collection"))
        assertTrue(MovieCollections.belongsTo("Frozen II", "Frozen Collection"))
        assertTrue(MovieCollections.belongsTo("Avatar: The Way of Water", "Avatar Collection"))

        // Random prefix collisions, TV adaptations, and docs/specials are rejected.
        kotlin.test.assertFalse(MovieCollections.belongsTo("Dune Drifter", "Dune Collection"))
        kotlin.test.assertFalse(MovieCollections.belongsTo("Frozen River", "Frozen Collection"))
        kotlin.test.assertFalse(MovieCollections.belongsTo("Avatar: The Last Airbender", "Avatar Collection"))
        kotlin.test.assertFalse(MovieCollections.belongsTo("Harry Potter 20th Anniversary: Return to Hogwarts", "Harry Potter Collection"))
        kotlin.test.assertFalse(MovieCollections.belongsTo("Harry Potter: A History of Magic", "Harry Potter Collection"))
        kotlin.test.assertFalse(MovieCollections.belongsTo("Creating the World of Harry Potter", "Harry Potter Collection"))
        kotlin.test.assertFalse(MovieCollections.belongsTo("John Wick: The Making of a Legend", "John Wick Collection"))
    }
}
