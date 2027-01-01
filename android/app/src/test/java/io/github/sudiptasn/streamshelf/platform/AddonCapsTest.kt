package io.github.sudiptasn.streamshelf.platform

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AddonCapsTest {
    @Test
    fun preservesTokenQueryParametersAndCinemetaFallbacks() {
        val ep = AndroidPlatform.parseAddonEndpoint("https://addon.example/abc/manifest.json?token=secret123#frag")
        assertNotNull(ep)
        assertEquals("https://addon.example/abc", ep!!.baseUrl)
        assertEquals("token=secret123", ep.query)
        assertEquals("https://addon.example/abc/catalog/movie/sim/id=tt1.json?token=secret123", ep.url("catalog/movie/sim/id=tt1.json"))
        assertNull(AndroidPlatform.parseAddonEndpoint("ftp://invalid.example/manifest.json"))

        val urls = AndroidPlatform.cinemetaSimilarUrls("movie", listOf("Sci-Fi & Fantasy", "Drama"))
        assertTrue(urls.any { it.contains("genre=Sci-Fi") })
        assertTrue(urls.any { it.contains("genre=Fantasy") })
        assertTrue(urls.any { it.contains("genre=Drama") })
        assertTrue(urls.last().endsWith("/catalog/movie/top.json"))
    }

    @Test
    fun doesNotCacheHtmlOrNullResponsesAndUsesDeclaredExtrasOnly() = runBlocking {
        val cache = HashMap<String, AndroidPlatform.AddonCaps>()
        val ep = AndroidPlatform.parseAddonEndpoint("https://meta.example/manifest.json?token=t1")!!

        // First call gets HTML error page -> must NOT be cached.
        var attempts = 0
        val failed = AndroidPlatform.discoverAddonCapsWith(ep, cache) {
            attempts++
            "<html>502 Bad Gateway</html>"
        }
        assertFalse(failed.servesMovieMeta)
        assertTrue(failed.similarCatalogs.isEmpty())
        assertFalse(ep.cacheKey in cache)

        // Second call gets valid manifest with one declared extra and one unrelated catalog.
        val manifest = """
            {
              "id": "org.example.meta",
              "resources": ["meta"],
              "types": ["movie"],
              "catalogs": [
                {"type": "movie", "id": "sim_cat", "name": "Similar Movies", "extra": [{"name": "similar"}]},
                {"type": "movie", "id": "trending", "name": "Similar Picks Without Extra"}
              ]
            }
        """.trimIndent()
        val ok = AndroidPlatform.discoverAddonCapsWith(ep, cache) {
            attempts++
            manifest
        }
        assertEquals(2, attempts)
        assertTrue(ok.servesMovieMeta)
        assertEquals(1, ok.similarCatalogs.size)
        assertEquals("sim_cat", ok.similarCatalogs.single().catalogId)
        assertEquals("similar", ok.similarCatalogs.single().extraName)
        assertTrue(ep.cacheKey in cache)

        // Third call hits cache without fetching.
        AndroidPlatform.discoverAddonCapsWith(ep, cache) {
            attempts++
            error("should hit cache")
        }
        assertEquals(2, attempts)
    }
}
