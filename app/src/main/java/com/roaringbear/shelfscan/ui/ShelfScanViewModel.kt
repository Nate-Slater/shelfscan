package com.roaringbear.shelfscan.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.roaringbear.shelfscan.Services
import com.roaringbear.shelfscan.data.Book
import com.roaringbear.shelfscan.data.Condition
import com.roaringbear.shelfscan.freecopies.FreeCopy
import com.roaringbear.shelfscan.freecopies.FreeCopyResult
import com.roaringbear.shelfscan.metadata.Isbn
import com.roaringbear.shelfscan.metadata.TextScanParser
import com.roaringbear.shelfscan.metadata.toBook
import com.roaringbear.shelfscan.value.ValueEstimator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface Screen {
    data object Library : Screen
    data object Scan : Screen
    data object Settings : Screen
    data class Detail(val bookId: String) : Screen
}

/** Everything the screens render, in one immutable object. */
data class UiState(
    val screen: Screen = Screen.Library,
    val books: List<Book> = emptyList(),
    val search: String = "",
    val isWorking: Boolean = false,
    val message: String? = null,
    val lastScan: ScanOutcome? = null,
    val freeCopies: Map<String, FreeCopyResult> = emptyMap(),
    val loadingFreeCopiesFor: String? = null
) {
    val filtered: List<Book>
        get() {
            val query = search.trim().lowercase()
            if (query.isEmpty()) return books
            return books.filter { it.searchText.lowercase().contains(query) }
        }

    val totalValue: Double
        get() = books.sumOf { estimateFor(it).midUsd }

    fun estimateFor(book: Book): ValueEstimator.Estimate =
        ValueEstimator.estimate(book.listPriceUsd, book.condition, book.publishedYear, book.pageCount)

    fun book(id: String): Book? = books.firstOrNull { it.id == id }
}

data class ScanOutcome(
    val title: String,
    val isbn: String?,
    val added: Boolean,
    val detail: String
)

/**
 * One ViewModel for the whole app. Screens are tiny and share the library, so a
 * per-screen ViewModel would only add plumbing.
 */
class ShelfScanViewModel(app: Application) : AndroidViewModel(app) {

    private val repository = Services.repository
    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            repository.load()
            repository.books.collect { books ->
                _state.value = _state.value.copy(books = books)
            }
        }
    }

    // ------------------------------------------------------------------ navigation

    fun open(screen: Screen) {
        _state.value = _state.value.copy(screen = screen, message = null)
    }

    fun back() {
        val target = when (_state.value.screen) {
            is Screen.Detail -> Screen.Library
            Screen.Scan, Screen.Settings -> Screen.Library
            Screen.Library -> Screen.Library
        }
        _state.value = _state.value.copy(screen = target, message = null)
    }

    fun setSearch(value: String) {
        _state.value = _state.value.copy(search = value)
    }

    fun clearMessage() {
        _state.value = _state.value.copy(message = null)
    }

    // --------------------------------------------------------------- adding books

    /** Entry point for a barcode or typed ISBN. */
    fun addByIsbn(rawIsbn: String) {
        val isbn = Isbn.toIsbn13(rawIsbn)
        if (isbn == null) {
            _state.value = _state.value.copy(message = "That is not a valid ISBN. Check the digits and try again.")
            return
        }
        if (repository.findByIsbn(isbn) != null) {
            _state.value = _state.value.copy(message = "Already on your shelf: ${Isbn.pretty(isbn)}")
            return
        }
        viewModelScope.launch {
            _state.value = _state.value.copy(isWorking = true, message = null)
            val metadata = Services.metadata.byIsbn(isbn)
            val book = metadata?.toBook(Book.SOURCE_BARCODE)
                ?: Book(isbn = isbn, title = "ISBN ${Isbn.pretty(isbn)}", source = Book.SOURCE_BARCODE)
            val result = repository.add(book)
            _state.value = _state.value.copy(
                isWorking = false,
                lastScan = ScanOutcome(
                    title = result.book.title,
                    isbn = isbn,
                    added = !result.duplicate,
                    detail = if (result.duplicate) {
                        "This ISBN was already on your shelf."
                    } else if (metadata == null) {
                        "Lookup found nothing — saved with the ISBN so you can fill in the title later."
                    } else {
                        "Matched in ${metadata.provider}."
                    }
                ),
                screen = if (result.duplicate) Screen.Library else Screen.Library
            )
        }
    }

    /** Entry point for OCR text from a cover or copyright page. */
    fun addFromScannedText(rawText: String) {
        val parsed = TextScanParser.parse(rawText)
        parsed.isbns.firstOrNull()?.let { isbn ->
            addByIsbn(isbn)
            return
        }
        val title = parsed.titleGuess
        if (title == null) {
            _state.value = _state.value.copy(
                message = "Could not read a title from that photo. Try the barcode, or search by title."
            )
            return
        }
        addByTitle(title, parsed.authorGuess)
    }

    fun addByTitle(title: String, author: String?) {
        if (title.isBlank()) return
        val cleanAuthor = author?.trim()?.takeIf { it.isNotEmpty() }
        viewModelScope.launch {
            _state.value = _state.value.copy(isWorking = true, message = null)
            val metadata = Services.metadata.byTitle(title, cleanAuthor)
            val book = metadata?.toBook(Book.SOURCE_TITLE_SEARCH)
                ?: Book(
                    title = title.trim(),
                    authors = listOfNotNull(cleanAuthor),
                    source = Book.SOURCE_TITLE_SEARCH
                )
            val result = repository.add(book)
            _state.value = _state.value.copy(
                isWorking = false,
                screen = Screen.Library,
                lastScan = ScanOutcome(
                    title = result.book.title,
                    isbn = result.book.isbn,
                    added = !result.duplicate,
                    detail = if (result.duplicate) {
                        "Already on your shelf."
                    } else if (metadata == null) {
                        "No catalogue match — added from your search text."
                    } else {
                        "Matched in ${metadata.provider}."
                    }
                )
            )
        }
    }

    fun addManual(title: String, authors: String, isbn: String?, condition: Condition) {
        if (title.isBlank()) {
            _state.value = _state.value.copy(message = "A title is required.")
            return
        }
        val normalized = isbn?.takeIf { it.isNotBlank() }?.let { raw ->
            Isbn.toIsbn13(raw) ?: run {
                _state.value = _state.value.copy(message = "That ISBN is not valid.")
                return
            }
        }
        viewModelScope.launch {
            val book = Book.fromInput(title, authors, normalized, condition)
            repository.add(book)
            _state.value = _state.value.copy(screen = Screen.Library, message = "Added \"${book.title}\".")
        }
    }

    // ------------------------------------------------------------ editing books

    fun save(book: Book) {
        viewModelScope.launch { repository.update(book) }
    }

    fun setCondition(book: Book, condition: Condition) {
        viewModelScope.launch { repository.update(book.copy(condition = condition)) }
    }

    fun delete(id: String) {
        viewModelScope.launch {
            repository.delete(id)
            _state.value = _state.value.copy(screen = Screen.Library, message = "Removed from your shelf.")
        }
    }

    fun clearLibrary() {
        viewModelScope.launch {
            repository.clear()
            _state.value = _state.value.copy(screen = Screen.Library, message = "Library cleared.")
        }
    }

    // -------------------------------------------------------- free copies lookup

    fun loadFreeCopies(book: Book) {
        if (_state.value.loadingFreeCopiesFor != null) return
        viewModelScope.launch {
            _state.value = _state.value.copy(loadingFreeCopiesFor = book.id)
            val result = runCatching {
                Services.freeCopies.find(book.title, book.authors.firstOrNull(), book.isbn)
            }.getOrElse { FreeCopyResult(emptyList(), emptyList(), "Search failed. Check your connection.") }
            _state.value = _state.value.copy(
                loadingFreeCopiesFor = null,
                freeCopies = _state.value.freeCopies + (book.id to result)
            )
        }
    }

    fun retailLinks(book: Book): List<FreeCopy> =
        Services.freeCopies.retailLinks(book.title, book.authors.firstOrNull())
}
