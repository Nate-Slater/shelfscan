package com.roaringbear.shelfscan.metadata

import com.roaringbear.shelfscan.data.Book
import com.roaringbear.shelfscan.data.Condition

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
    val provider: String = "unknown"
)

fun BookMetadata.toBook(source: String, condition: Condition = Condition.GOOD): Book = Book(
    isbn = isbn,
    title = title.ifBlank { "Untitled" },
    authors = authors,
    publisher = publisher,
    publishedYear = publishedYear,
    pageCount = pageCount,
    coverUrl = coverUrl,
    listPriceUsd = listPriceUsd,
    condition = condition,
    source = source
)
