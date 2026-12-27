package com.lagradost.api

import com.lagradost.cloudstream3.EpisodeResponse
import com.lagradost.cloudstream3.LoadResponse
import com.lagradost.cloudstream3.MainPageRequest
import com.lagradost.cloudstream3.MovieLoadResponse
import com.lagradost.cloudstream3.SearchResponse
import com.lagradost.cloudstream3.utils.ExtractorLink
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

/**
 * Calls a loaded extension the way CloudStream does, and hands back plain data the app can
 * use: rows of titles for home, results for search, episodes for details, links for sources.
 *
 * These are the real CloudStream types (MainAPI / SearchResponse / LoadResponse /
 * ExtractorLink), so a .cs3 extension answers exactly like it does inside CloudStream.
 * Every call is bounded by a timeout and every failure returns an empty result instead of
 * throwing — one broken extension must never stall a screen.
 */
object CloudStreamAdapter {

    data class Item(val title: String, val url: String, val poster: String?, val provider: String)
    data class Row(val name: String, val items: List<Item>)
    data class Link(
        val url: String,
        val quality: String?,
        val provider: String,
        val referer: String? = null,
        val headers: Map<String, String> = emptyMap(),
        val isM3u8: Boolean = false
    )

    data class EpisodeInfo(
        val title: String,
        val season: Int?,
        val episode: Int?,
        val data: String
    )

    private const val CALL_TIMEOUT_MS = 20_000L

    private suspend fun <T> guarded(block: suspend () -> T, fallback: T): T =
        withContext(Dispatchers.IO) {
            runCatching {
                withTimeout(CALL_TIMEOUT_MS) { block() }
            }.getOrDefault(fallback)
        }

    /** Home rows for one provider. */
    suspend fun home(provider: CloudStreamProviders.Provider): List<Row> = guarded({
        val api = provider.api
        val page = api.mainPage.firstOrNull() ?: return@guarded emptyList()
        val request = MainPageRequest(page.name, page.data, page.horizontalImages)
        val response = api.getMainPage(1, request) ?: return@guarded emptyList()
        response.items.map { list ->
            Row(list.name, list.list.mapNotNull { toItem(it, provider.name) })
        }
    }, emptyList())

    /** Search results for one provider. */
    suspend fun search(provider: CloudStreamProviders.Provider, query: String): List<Item> = guarded({
        (provider.api.search(query) ?: emptyList()).mapNotNull { toItem(it, provider.name) }
    }, emptyList())

    /** Episodes of a series detail page (empty for a movie). */
    suspend fun episodes(provider: CloudStreamProviders.Provider, url: String): List<EpisodeInfo> = guarded({
        val load = provider.api.load(url) ?: return@guarded emptyList()
        val eps = (load as? EpisodeResponse)?.let { episodeListOf(load) } ?: emptyList()
        eps.map { EpisodeInfo(it.name.orEmpty(), it.season, it.episode, it.data) }
    }, emptyList())

    /**
     * Play sources for one title url.
     * CloudStream flow: load(url) -> dataUrl (movie) or episode.data (series) -> loadLinks.
     */
    suspend fun sources(
        provider: CloudStreamProviders.Provider,
        url: String,
        season: Int? = null,
        episode: Int? = null
    ): List<Link> = guarded({
        val api = provider.api
        val load = api.load(url) ?: return@guarded emptyList()
        val data = pickData(load, season, episode)
        if (data.isBlank()) return@guarded emptyList()
        val out = java.util.Collections.synchronizedList(mutableListOf<Link>())
        api.loadLinks(
            data = data,
            isCasting = false,
            subtitleCallback = { },
            callback = { link -> toLink(link, provider.name)?.let { out.add(it) } }
        )
        out.toList()
    }, emptyList())

    private fun episodeListOf(load: LoadResponse): List<com.lagradost.cloudstream3.Episode> = runCatching {
        val cls = load.javaClass
        val getter = cls.methods.firstOrNull { it.name == "getEpisodes" && it.parameterCount == 0 }
        @Suppress("UNCHECKED_CAST")
        (getter?.invoke(load) as? List<com.lagradost.cloudstream3.Episode>) ?: emptyList()
    }.getOrDefault(emptyList())

    /** The string loadLinks() expects: movie dataUrl, or the matching episode's data. */
    private fun pickData(load: LoadResponse, season: Int?, episode: Int?): String {
        if (load is MovieLoadResponse) return load.dataUrl
        val eps = episodeListOf(load)
        if (eps.isEmpty()) {
            return runCatching {
                load.javaClass.methods.firstOrNull { it.name == "getDataUrl" && it.parameterCount == 0 }
                    ?.invoke(load) as? String
            }.getOrNull().orEmpty()
        }
        val match = if (season != null && episode != null) {
            eps.firstOrNull { it.season == season && it.episode == episode }
        } else null
        return (match ?: eps.firstOrNull())?.data.orEmpty()
    }

    private fun toItem(card: SearchResponse, provider: String): Item? {
        if (card.url.isBlank()) return null
        return Item(card.name, card.url, card.posterUrl, provider)
    }

    private fun toLink(link: ExtractorLink, provider: String): Link? {
        val url = link.url
        if (url.isBlank()) return null
        return Link(
            url = url,
            quality = CloudStreamMapper.qualityLabel(link.quality.takeIf { it > 0 }),
            provider = provider,
            referer = link.referer.takeIf { it.isNotBlank() },
            headers = link.headers,
            isM3u8 = link.isM3u8
        )
    }

    /** Every loaded provider's home rows, provider by provider. */
    suspend fun homeAll(): List<Row> =
        CloudStreamProviders.all().flatMap { home(it) }

    /** Search every loaded provider and merge, provider name kept on each item. */
    suspend fun searchAll(query: String): List<Item> =
        CloudStreamProviders.all().flatMap { search(it, query) }
}
