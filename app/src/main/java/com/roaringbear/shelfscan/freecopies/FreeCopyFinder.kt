package com.roaringbear.shelfscan.freecopies

import com.roaringbear.shelfscan.metadata.Isbn
import com.roaringbear.shelfscan.util.HttpClient
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.URLEncoder

/**
 * Finds free, legal copies of a book.
 *
 * Sources, all public and key-less:
 *  - Project Gutenberg (via Gutendex)  — public-domain ebooks, EPUB + plain text
 *  - LibriVox (via archive.org)        — volunteer audiobooks of public-domain works
 *  - Internet Archive                  — scanned lending/library copies with full text
 *
 * The app never links to pirate sites. When nothing free exists it says so and
 * offers paid retail/search links instead.
 */
class FreeCopyFinder(private val http: HttpClient) {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    suspend fun find(title: String, author: String?, isbn: String? = null): FreeCopyResult {
        val query = title.trim()
        if (query.length < 2) return FreeCopyResult(emptyList(), emptyList(), "Need a title to search with.")

        val ebooks = findGutenberg(query, author) + findArchiveTexts(query, author, isbn)
        val audiobooks = findLibrivox(query, author)

        val note = when {
            ebooks.isEmpty() && audiobooks.isEmpty() ->
                "No free public-domain copy found. This title is most likely still in copyright."
            else -> null
        }
        return FreeCopyResult(
            ebooks = ebooks.distinctBy { it.url }.take(8),
            audiobooks = audiobooks.distinctBy { it.url }.take(8),
            note = note
        )
    }

    /** Convenience search links for titles with no free copy. */
    fun retailLinks(title: String, author: String?): List<FreeCopy> {
        val q = URLEncoder.encode(listOfNotNull(title, author).joinToString(" "), "UTF-8")
        val isbnQuery = URLEncoder.encode("$title $author".trim(), "UTF-8")
        return listOf(
            FreeCopy(
                title = title,
                creator = author,
                provider = "Open Library",
                format = FreeFormat.EBOOK,
                url = "https://openlibrary.org/search?q=$isbnQuery",
                note = "Borrowable scans, when a library copy exists"
            ),
            FreeCopy(
                title = title,
                creator = author,
                provider = "Google Books",
                format = FreeFormat.EBOOK,
                url = "https://www.google.com/search?tbm=bks&q=$q",
                note = "Preview and purchase options"
            ),
            FreeCopy(
                title = title,
                creator = author,
                provider = "Librivox catalogue",
                format = FreeFormat.AUDIOBOOK,
                url = "https://librivox.org/search?q=$q",
                note = "Check for a volunteer recording"
            )
        )
    }

    // ------------------------------------------------------------ Project Gutenberg

    private suspend fun findGutenberg(title: String, author: String?): List<FreeCopy> {
        val encoded = URLEncoder.encode(title, "UTF-8")
        val body = http.getText("https://gutendex.com/books?search=$encoded") ?: return emptyList()
        val response = runCatching { json.decodeFromString<GutendexResponse>(body) }.getOrNull()
            ?: return emptyList()

        return response.results.orEmpty()
            .filter { matches(it.title, title) }
            .take(4)
            .mapNotNull { book ->
                val formats = book.formats.orEmpty()
                val url = formats["application/epub+zip"]
                    ?: formats["text/html"]
                    ?: formats["text/plain; charset=utf-8"]
                    ?: return@mapNotNull null
                FreeCopy(
                    title = book.title.orEmpty(),
                    creator = book.authors?.firstOrNull()?.name,
                    provider = "Project Gutenberg",
                    format = FreeFormat.EBOOK,
                    url = url,
                    note = book.downloadCount?.let { "$it downloads" }
                )
            }
    }

    // -------------------------------------------------------------- Internet Archive

    private suspend fun findArchiveTexts(title: String, author: String?, isbn: String?): List<FreeCopy> {
        val query = buildString {
            append("title:(")
            append(escapeLucene(title))
            append(')')
            if (!author.isNullOrBlank()) {
                append(" AND creator:(")
                append(escapeLucene(author))
                append(')')
            }
            append(" AND mediatype:texts")
            if (isbn != null && Isbn.isValidIsbn13(isbn)) {
                append(" OR isbn:$isbn")
            }
        }
        val encoded = URLEncoder.encode(query, "UTF-8")
        val url = "https://archive.org/advancedsearch.php?q=$encoded" +
            "&fl%5B%5D=identifier&fl%5B%5D=title&fl%5B%5D=creator&rows=4&page=1&output=json"
        val body = http.getText(url) ?: return emptyList()
        val response = runCatching { json.decodeFromString<ArchiveResponse>(body) }.getOrNull()
            ?: return emptyList()

        return response.response?.docs.orEmpty().mapNotNull { doc ->
            val identifier = doc.identifier ?: return@mapNotNull null
            FreeCopy(
                title = doc.title ?: title,
                creator = doc.creator,
                provider = "Internet Archive",
                format = FreeFormat.TEXT,
                url = "https://archive.org/details/$identifier",
                note = "Read in browser or borrow"
            )
        }
    }

    // -------------------------------------------------------------------- LibriVox

    private suspend fun findLibrivox(title: String, author: String?): List<FreeCopy> {
        val query = buildString {
            append("title:(")
            append(escapeLucene(title))
            append(')')
            if (!author.isNullOrBlank()) {
                append(" AND creator:(")
                append(escapeLucene(author))
                append(')')
            }
            append(" AND collection:(librivoxaudio)")
        }
        val encoded = URLEncoder.encode(query, "UTF-8")
        val url = "https://archive.org/advancedsearch.php?q=$encoded" +
            "&fl%5B%5D=identifier&fl%5B%5D=title&fl%5B%5D=creator&rows=5&page=1&output=json"
        val body = http.getText(url) ?: return emptyList()
        val response = runCatching { json.decodeFromString<ArchiveResponse>(body) }.getOrNull()
            ?: return emptyList()

        return response.response?.docs.orEmpty().mapNotNull { doc ->
            val identifier = doc.identifier ?: return@mapNotNull null
            FreeCopy(
                title = doc.title ?: title,
                creator = doc.creator,
                provider = "LibriVox",
                format = FreeFormat.AUDIOBOOK,
                url = "https://archive.org/details/$identifier",
                note = "Public-domain volunteer recording"
            )
        }
    }

    // ---------------------------------------------------------------------- helpers

    /** Loose title guard so a Gutenberg hit for a different work is not shown. */
    private fun matches(candidate: String?, title: String): Boolean {
        val candidateWords = words(candidate.orEmpty())
        val titleWords = words(title)
        if (titleWords.isEmpty() || candidateWords.isEmpty()) return false
        val shared = titleWords.count { it in candidateWords }
        return shared.toDouble() / titleWords.size >= 0.6
    }

    private fun words(value: String): Set<String> =
        value.lowercase()
            .split(Regex("[^a-z0-9]+"))
            .filter { it.length > 2 && it !in STOP_WORDS }
            .toSet()

    private fun escapeLucene(value: String): String =
        value.replace(Regex("""[+\-&|!(){}\[\]^"~*?:\\/]"""), " ").trim()

    private companion object {
        val STOP_WORDS = setOf("the", "and", "of", "a", "an", "to", "in", "for")
    }

    // ----------------------------------------------------------------------- models

    @Serializable
    private data class GutendexResponse(val results: List<GutendexBook>? = null)

    @Serializable
    private data class GutendexBook(
        val title: String? = null,
        val authors: List<GutendexAuthor>? = null,
        val formats: Map<String, String>? = null,
        @SerialName("download_count") val downloadCount: Int? = null
    )

    @Serializable
    private data class GutendexAuthor(val name: String? = null)

    @Serializable
    private data class ArchiveResponse(val response: ArchiveBody? = null)

    @Serializable
    private data class ArchiveBody(val docs: List<ArchiveDoc>? = null)

    @Serializable
    private data class ArchiveDoc(
        val identifier: String? = null,
        val title: String? = null,
        val creator: String? = null
    )
}

data class FreeCopyResult(
    val ebooks: List<FreeCopy>,
    val audiobooks: List<FreeCopy>,
    val note: String? = null
) {
    val isEmpty: Boolean get() = ebooks.isEmpty() && audiobooks.isEmpty()
    val total: Int get() = ebooks.size + audiobooks.size
}
