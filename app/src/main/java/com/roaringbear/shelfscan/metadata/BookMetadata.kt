package com.roaringbear.shelfscan.metadata

import com.roaringbear.shelfscan.data.Book
import com.roaringbear.shelfscan.data.Condition
import com.roaringbear.shelfscan.data.GenreClassifier

/** Provider-agnostic catalogue record, before it becomes a [Book]. */
data class BookMetadata(
    val isbn: String? = null,
    val title: String = "",
    val authors: List<String> = emptyList(),
    val publisher: String? = null,
    val publishedYear: Int? = null,
    val pageCount: Int? = null,
    val coverUrl: String? = null,
    val listPriceUsd: Double? = null,
    /** Open Library `subject` / Google Books `categories`, cleaned and de-duplicated. */
    val subjects: List<String> = emptyList(),
    val provider: String = "unknown"
) {
    /** Normalised genre name for persistence, or null when the record had no subjects. */
    val genre: String? get() = GenreClassifier.storageValue(subjects)

    val genreLabel: String get() = GenreClassifier.classifyAll(subjects).label
}

fun BookMetadata.toBook(source: String, condition: Condition = Condition.GOOD): Book = Book(
    isbn = isbn,
    title = title.ifBlank { "Untitled" },
    authors = authors,
    publisher = publisher,
    publishedYear = publishedYear,
    pageCount = pageCount,
    coverUrl = coverUrl,
    listPriceUsd = listPriceUsd,
    subjects = subjects,
    genre = genre,
    condition = condition,
    source = source
)
