package com.roaringbear.shelfscan.data

import kotlinx.serialization.Serializable
import java.util.UUID

/**
 * One physical copy on the shelf. This is the persisted record; catalog data
 * (title, authors, price) is a snapshot taken at scan time so the library keeps
 * working offline.
 */
@Serializable
data class Book(
    val id: String = UUID.randomUUID().toString(),
    val isbn: String? = null,
    val title: String = "",
    val authors: List<String> = emptyList(),
    val publisher: String? = null,
    val publishedYear: Int? = null,
    val pageCount: Int? = null,
    val coverUrl: String? = null,
    val listPriceUsd: Double? = null,
    /** Catalogue subject strings, kept for re-classification later. */
    val subjects: List<String> = emptyList(),
    /** Persisted [Genre] name; null on records scanned before genre sorting. */
    val genre: String? = null,
    val condition: Condition = Condition.GOOD,
    val notes: String = "",
    val location: String = "",
    val source: String = SOURCE_MANUAL,
    val addedAt: Long = System.currentTimeMillis()
) {
    val authorLine: String
        get() = if (authors.isEmpty()) "Unknown author" else authors.joinToString(", ")

    val searchText: String
        get() = buildString {
            append(title)
            append(' ')
            append(authorLine)
            if (isbn != null) {
                append(' ')
                append(isbn)
            }
            if (publisher != null) {
                append(' ')
                append(publisher)
            }
            append(' ')
            append(GenreClassifier.of(this).label)
        }

    /** Genre name shown in the UI, resolved from the stored value or subjects. */
    val genreLabel: String
        get() = GenreClassifier.labelOf(genre, subjects)

    companion object {
        const val SOURCE_MANUAL = "manual"
        const val SOURCE_BARCODE = "isbn_scan"
        const val SOURCE_OCR = "ocr"
        const val SOURCE_TITLE_SEARCH = "title_search"

        fun fromInput(
            title: String,
            authors: String,
            isbn: String?,
            condition: Condition = Condition.GOOD
        ): Book = Book(
            isbn = isbn,
            title = title.trim(),
            authors = authors.split(',', ';')
                .map { it.trim() }
                .filter { it.isNotEmpty() },
            condition = condition,
            source = SOURCE_MANUAL
        )
    }
}
