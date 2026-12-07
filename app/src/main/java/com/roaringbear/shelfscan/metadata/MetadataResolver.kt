package com.roaringbear.shelfscan.metadata

import com.roaringbear.shelfscan.util.HttpClient
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

/**
 * Resolves an ISBN (or a title from an OCR pass) into catalogue metadata.
 *
 * Providers are free and key-less, tried in order:
 *  1. Open Library search  — broad, good for old and small-press editions
 *  2. Google Books volumes — has list prices and thumbnails
 *
 * Results are memoised per process so repeated scans of the same shelf do not
 * re-hit the network.
 */
class MetadataResolver(private val http: HttpClient) {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    private val cache = ConcurrentHashMap<String, BookMetadata?>()

    suspend fun byIsbn(rawIsbn: String): BookMetadata? {
        val isbn = Isbn.toIsbn13(rawIsbn) ?: return null
        return cache.getOrPut("isbn:$isbn") {
            openLibraryByIsbn(isbn) ?: googleBooksByIsbn(isbn)
        }
    }

    suspend fun byTitle(title: String, author: String? = null): BookMetadata? {
        val cleanTitle = title.trim()
        if (cleanTitle.isBlank()) return null
        val key = "title:${cleanTitle.lowercase()}:${author?.lowercase().orEmpty()}"
        return cache.getOrPut(key) {
            googleBooksByTitle(cleanTitle, author) ?: openLibraryByTitle(cleanTitle, author)
        }
    }

    // ---------------------------------------------------------------- Open Library

    private suspend fun openLibraryByIsbn(isbn: String): BookMetadata? {
        val url = "https://openlibrary.org/search.json?q=isbn:$isbn" +
            "&fields=title,author_name,first_publish_year,publisher,number_of_pages_median,cover_i" +
            "&limit=1"
        return parseOpenLibrary(http.getText(url), isbn)
    }

    private suspend fun openLibraryByTitle(title: String, author: String?): BookMetadata? {
        val encodedTitle = URLEncoder.encode(title, "UTF-8")
        val authorPart = author?.takeIf { it.isNotBlank() }
            ?.let { "&author=" + URLEncoder.encode(it, "UTF-8") }
            .orEmpty()
        val url = "https://openlibrary.org/search.json?title=$encodedTitle$authorPart" +
            "&fields=title,author_name,first_publish_year,publisher,number_of_pages_median,cover_i" +
            "&limit=1"
        return parseOpenLibrary(http.getText(url), null)
    }

    private fun parseOpenLibrary(body: String?, isbn: String?): BookMetadata? {
        if (body == null) return null
        val response = runCatching { json.decodeFromString<OlSearchResponse>(body) }.getOrNull() ?: return null
        val doc = response.docs?.firstOrNull() ?: return null
        val title = doc.title?.takeIf { it.isNotBlank() } ?: return null
        return BookMetadata(
            isbn = isbn,
            title = title,
            authors = doc.authorName.orEmpty().take(4),
            publisher = doc.publisher?.firstOrNull(),
            publishedYear = doc.firstPublishYear,
            pageCount = doc.pages,
            coverUrl = doc.coverId?.let { "https://covers.openlibrary.org/b/id/$it-L.jpg" },
            listPriceUsd = null,
            provider = "Open Library"
        )
    }

    // ----------------------------------------------------------------- Google Books

    private suspend fun googleBooksByIsbn(isbn: String): BookMetadata? {
        val url = "https://www.googleapis.com/books/v1/volumes?q=isbn:$isbn&maxResults=1"
        return parseGoogleBooks(http.getText(url), isbn)
    }

    private suspend fun googleBooksByTitle(title: String, author: String?): BookMetadata? {
        val encodedTitle = URLEncoder.encode(title, "UTF-8")
        val authorPart = author?.takeIf { it.isNotBlank() }
            ?.let { "+inauthor:" + URLEncoder.encode(it, "UTF-8") }
            .orEmpty()
        val url = "https://www.googleapis.com/books/v1/volumes?q=intitle:$encodedTitle$authorPart&maxResults=1"
        return parseGoogleBooks(http.getText(url), null)
    }

    private fun parseGoogleBooks(body: String?, isbn: String?): BookMetadata? {
        if (body == null) return null
        val response = runCatching { json.decodeFromString<GbResponse>(body) }.getOrNull() ?: return null
        val item = response.items?.firstOrNull() ?: return null
        val info = item.volumeInfo ?: return null
        val title = info.title?.takeIf { it.isNotBlank() } ?: return null
        val price = item.saleInfo?.listPrice
            ?.takeIf { it.currencyCode == null || it.currencyCode == "USD" }
            ?.amount
            ?.takeIf { it > 0 }
        return BookMetadata(
            isbn = isbn,
            title = title,
            authors = info.authors.orEmpty().take(4),
            publisher = info.publisher,
            publishedYear = info.publishedDate?.take(4)?.toIntOrNull(),
            pageCount = info.pageCount,
            coverUrl = info.imageLinks?.thumbnail?.replace("http://", "https://"),
            listPriceUsd = price,
            provider = "Google Books"
        )
    }

    // ---------------------------------------------------------------------- models

    @Serializable
    private data class OlSearchResponse(val docs: List<OlDoc>? = null)

    @Serializable
    private data class OlDoc(
        val title: String? = null,
        @SerialName("author_name") val authorName: List<String>? = null,
        @SerialName("first_publish_year") val firstPublishYear: Int? = null,
        val publisher: List<String>? = null,
        @SerialName("number_of_pages_median") val pages: Int? = null,
        @SerialName("cover_i") val coverId: Long? = null
    )

    @Serializable
    private data class GbResponse(val items: List<GbItem>? = null)

    @Serializable
    private data class GbItem(
        val volumeInfo: GbVolumeInfo? = null,
        val saleInfo: GbSaleInfo? = null
    )

    @Serializable
    private data class GbVolumeInfo(
        val title: String? = null,
        val authors: List<String>? = null,
        val publisher: String? = null,
        val publishedDate: String? = null,
        val pageCount: Int? = null,
        val imageLinks: GbImageLinks? = null
    )

    @Serializable
    private data class GbImageLinks(val thumbnail: String? = null)

    @Serializable
    private data class GbSaleInfo(@SerialName("listPrice") val listPrice: GbPrice? = null)

    @Serializable
    private data class GbPrice(
        val amount: Double? = null,
        @SerialName("currencyCode") val currencyCode: String? = null
    )
}
