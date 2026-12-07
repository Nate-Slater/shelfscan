package com.roaringbear.shelfscan

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.roaringbear.shelfscan.data.Condition
import com.roaringbear.shelfscan.ui.Screen
import com.roaringbear.shelfscan.ui.ShelfScanViewModel
import com.roaringbear.shelfscan.ui.detail.BookDetailScreen
import com.roaringbear.shelfscan.ui.library.LibraryScreen
import com.roaringbear.shelfscan.ui.scan.ScanScreen
import com.roaringbear.shelfscan.ui.settings.SettingsScreen
import com.roaringbear.shelfscan.ui.theme.ShelfScanTheme

class MainActivity : ComponentActivity() {

    private val viewModel: ShelfScanViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ShelfScanTheme {
                Surface(color = MaterialTheme.colorScheme.background) {
                    ShelfScanApp(viewModel)
                }
            }
        }
    }
}

@Composable
private fun ShelfScanApp(viewModel: ShelfScanViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var manualEntry by remember { mutableStateOf(false) }

    BackHandler(enabled = state.screen != Screen.Library) { viewModel.back() }

    when (val screen = state.screen) {
        Screen.Library -> LibraryScreen(
            state = state,
            onSearch = viewModel::setSearch,
            onOpenBook = { viewModel.open(Screen.Detail(it)) },
            onScan = { viewModel.open(Screen.Scan) },
            onSettings = { viewModel.open(Screen.Settings) }
        )

        Screen.Scan -> ScanScreen(
            isWorking = state.isWorking,
            message = state.message,
            onBarcode = viewModel::addByIsbn,
            onOcrText = viewModel::addFromScannedText,
            onManualEntry = { manualEntry = true },
            onBack = viewModel::back
        )

        Screen.Settings -> SettingsScreen(
            state = state,
            onReplay = { viewModel.open(Screen.Scan) },
            onClear = viewModel::clearLibrary,
            onBack = viewModel::back
        )

        is Screen.Detail -> {
            val book = state.book(screen.bookId)
            if (book == null) {
                // The book was removed while open; fall back to the shelf.
                androidx.compose.runtime.LaunchedEffect(screen.bookId) { viewModel.back() }
            } else {
                BookDetailScreen(
                    book = book,
                    estimate = state.estimateFor(book),
                    freeCopies = state.freeCopies[book.id],
                    loadingCopies = state.loadingFreeCopiesFor == book.id,
                    retailLinks = viewModel.retailLinks(book),
                    onCondition = { viewModel.setCondition(book, it) },
                    onFindFreeCopies = { viewModel.loadFreeCopies(book) },
                    onDelete = { viewModel.delete(book.id) },
                    onBack = viewModel::back
                )
            }
        }
    }

    if (manualEntry) {
        ManualEntryDialog(
            onDismiss = { manualEntry = false },
            onAdd = { title, authors, isbn, condition ->
                manualEntry = false
                viewModel.addManual(title, authors, isbn, condition)
            }
        )
    }
}

@Composable
private fun ManualEntryDialog(
    onDismiss: () -> Unit,
    onAdd: (String, String, String?, Condition) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var authors by remember { mutableStateOf("") }
    var isbn by remember { mutableStateOf("") }
    var condition by remember { mutableStateOf(Condition.GOOD) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add a book") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = authors,
                    onValueChange = { authors = it },
                    label = { Text("Author") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = isbn,
                    onValueChange = { isbn = it },
                    label = { Text("ISBN (optional)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Text("Condition", style = MaterialTheme.typography.labelLarge)
                Column {
                    Condition.entries.chunked(3).forEach { row ->
                        androidx.compose.foundation.layout.Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(vertical = 2.dp)
                        ) {
                            row.forEach { entry ->
                                androidx.compose.material3.FilterChip(
                                    selected = condition == entry,
                                    onClick = { condition = entry },
                                    label = { Text(entry.label) }
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onAdd(title, authors, isbn.ifBlank { null }, condition) },
                enabled = title.isNotBlank()
            ) { Text("Add") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
