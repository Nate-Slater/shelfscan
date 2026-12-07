package com.roaringbear.shelfscan.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Single source of truth for the library. Mutations are serialised through a
 * mutex, applied to the in-memory flow immediately (so the UI never waits on
 * disk), then persisted off the main thread.
 */
class BookRepository(private val store: LibraryStore) {

    private val _books = MutableStateFlow<List<Book>>(emptyList())
    val books: StateFlow<List<Book>> = _books.asStateFlow()

    private val mutex = Mutex()

    suspend fun load() {
        val loaded = withContext(Dispatchers.IO) { store.load() }
        mutex.withLock { _books.value = loaded.sortedByDescending { it.addedAt } }
    }

    /**
     * Adds a book. A book with the same ISBN already on the shelf is not added
     * twice; the existing record is returned with [AddResult.duplicate] set.
     */
    suspend fun add(book: Book): AddResult {
        var duplicate: Book? = null
        mutate { current ->
            val clash = book.isbn?.let { isbn -> current.firstOrNull { it.isbn == isbn } }
            if (clash != null) {
                duplicate = clash
                current
            } else {
                listOf(book) + current
            }
        }
        return duplicate?.let { AddResult(book = it, duplicate = true) }
            ?: AddResult(book = book, duplicate = false)
    }

    suspend fun update(book: Book) = mutate { current ->
        current.map { if (it.id == book.id) book else it }
    }

    suspend fun delete(id: String) = mutate { current -> current.filterNot { it.id == id } }

    suspend fun clear() = mutate { emptyList() }

    fun find(id: String): Book? = _books.value.firstOrNull { it.id == id }

    fun findByIsbn(isbn: String): Book? = _books.value.firstOrNull { it.isbn == isbn }

    fun snapshot(): List<Book> = _books.value

    private suspend fun mutate(block: (List<Book>) -> List<Book>) {
        mutex.withLock {
            val next = block(_books.value)
            if (next === _books.value) return@withLock
            _books.value = next
            withContext(Dispatchers.IO) { runCatching { store.save(next) } }
        }
    }

    data class AddResult(val book: Book, val duplicate: Boolean)
}
