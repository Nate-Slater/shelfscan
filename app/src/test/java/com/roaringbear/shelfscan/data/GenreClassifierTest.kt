package com.roaringbear.shelfscan.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GenreClassifierTest {

    @Test
    fun `specific shelf beats generic fiction`() {
        assertEquals(
            Genre.MYSTERY,
            GenreClassifier.classifyAll(listOf("Fiction", "Detective and mystery stories"))
        )
    }

    @Test
    fun `google books path style subjects are split and classified`() {
        // MetadataResolver splits Google's "Fiction / Mystery & Detective / General".
        val subjects = listOf("Fiction", "Mystery & Detective", "General")
        assertEquals(Genre.MYSTERY, GenreClassifier.classifyAll(subjects))
    }

    @Test
    fun `empty subjects are uncategorised`() {
        assertEquals(Genre.UNCATEGORISED, GenreClassifier.classifyAll(emptyList()))
        assertEquals(Genre.UNCATEGORISED, GenreClassifier.classifySubject(""))
    }

    @Test
    fun `words inside longer words do not match`() {
        // "history" must not be picked out of "historiography-ish" text.
        assertEquals(Genre.SCIENCE, GenreClassifier.classifySubject("Natural science"))
        assertEquals(Genre.UNCATEGORISED, GenreClassifier.classifySubject("Conspiracy"))
    }

    @Test
    fun `storage value round trips through label lookup`() {
        val genre = Genre.SCIFI_FANTASY
        assertEquals(genre.name, GenreClassifier.storageValue(listOf("Science fiction")))
        assertEquals(
            genre,
            GenreClassifier.of(
                Book(
                    id = "1",
                    title = "Dune",
                    authors = listOf("Frank Herbert"),
                    genre = genre.name
                )
            )
        )
    }

    @Test
    fun `books without a stored genre fall back to their subjects`() {
        val book = Book(
            id = "2",
            title = "The Hound of the Baskervilles",
            authors = listOf("Arthur Conan Doyle"),
            subjects = listOf("Detective and mystery stories")
        )
        assertEquals(Genre.MYSTERY, GenreClassifier.of(book))
    }

    @Test
    fun `sections are alphabetical with uncategorised last`() {
        val books = listOf(
            Book(id = "a", title = "Zebra", authors = listOf("A"), genre = Genre.UNCATEGORISED.name),
            Book(id = "b", title = "Beta", authors = listOf("B"), genre = Genre.POETRY.name),
            Book(id = "c", title = "Alpha", authors = listOf("C"), genre = Genre.BIOGRAPHY.name),
            Book(id = "d", title = "Gamma", authors = listOf("D"), genre = Genre.BIOGRAPHY.name)
        )

        val sections = GenreShelves.build(books)

        assertEquals(Genre.UNCATEGORISED, sections.last().genre)
        val names = sections.dropLast(1).map { it.genre }
        assertEquals(names.sortedBy { it.label.lowercase() }, names)
        assertEquals(
            listOf("Alpha", "Gamma"),
            sections.first { it.genre == Genre.BIOGRAPHY }.books.map { it.title }
        )
    }

    @Test
    fun `sections drop empty genres and count correctly`() {
        val books = listOf(
            Book(id = "a", title = "Solo", authors = listOf("A"), genre = Genre.HISTORY.name)
        )
        val sections = GenreShelves.build(books)
        assertTrue(sections.all { it.books.isNotEmpty() })
        assertEquals(1, sections.size)
        assertEquals(1, sections.single().books.size)
    }
}
