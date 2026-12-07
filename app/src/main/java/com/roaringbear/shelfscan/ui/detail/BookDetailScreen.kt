package com.roaringbear.shelfscan.ui.detail

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.roaringbear.shelfscan.data.Book
import com.roaringbear.shelfscan.data.Condition
import com.roaringbear.shelfscan.freecopies.FreeCopy
import com.roaringbear.shelfscan.freecopies.FreeCopyResult
import com.roaringbear.shelfscan.metadata.Isbn
import com.roaringbear.shelfscan.ui.library.Cover
import com.roaringbear.shelfscan.value.ValueEstimator

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookDetailScreen(
    book: Book,
    estimate: ValueEstimator.Estimate,
    freeCopies: FreeCopyResult?,
    loadingCopies: Boolean,
    retailLinks: List<FreeCopy>,
    onCondition: (Condition) -> Unit,
    onFindFreeCopies: () -> Unit,
    onDelete: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current

    fun open(url: String) {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Book", style = MaterialTheme.typography.headlineSmall) },
                navigationIcon = { TextButton(onClick = onBack) { Text("Back") } },
                actions = { TextButton(onClick = onDelete) { Text("Remove") } }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(verticalAlignment = Alignment.Top) {
                Cover(book, size = 132)
                Spacer(Modifier.fillMaxWidth(0.06f))
                Column {
                    Text(book.title, style = MaterialTheme.typography.headlineSmall)
                    Text(
                        book.authorLine,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(6.dp))
                    val facts = listOfNotNull(
                        book.publisher,
                        book.publishedYear?.toString(),
                        book.pageCount?.let { "$it pages" }
                    )
                    if (facts.isNotEmpty()) {
                        Text(
                            facts.joinToString(" · "),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (book.isbn != null) {
                        Text(
                            "ISBN ${Isbn.pretty(book.isbn)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // ------------------------------------------------------------ value
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer
                )
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text("Estimated resale value", style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        ValueEstimator.formatUsd(estimate.midUsd),
                        style = MaterialTheme.typography.displaySmall
                    )
                    Text(
                        "Range ${ValueEstimator.formatUsd(estimate.lowUsd)} – " +
                            ValueEstimator.formatUsd(estimate.highUsd) +
                            " · ${estimate.confidence.name.lowercase()} confidence",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Based on: ${estimate.basis.lowercase()}, adjusted for ${book.condition.label.lowercase()} " +
                            "condition. This is an estimate, not a sold-price comp.",
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }

            Text("Condition", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Condition.entries.take(3).forEach { condition ->
                    FilterChip(
                        selected = book.condition == condition,
                        onClick = { onCondition(condition) },
                        label = { Text(condition.label) }
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Condition.entries.drop(3).forEach { condition ->
                    FilterChip(
                        selected = book.condition == condition,
                        onClick = { onCondition(condition) },
                        label = { Text(condition.label) }
                    )
                }
            }

            // ------------------------------------------------------ free copies
            Text("Free copies", style = MaterialTheme.typography.labelLarge)
            Text(
                "Searches Project Gutenberg, LibriVox and the Internet Archive for a legal free edition.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedButton(
                onClick = onFindFreeCopies,
                enabled = !loadingCopies
            ) {
                if (loadingCopies) {
                    CircularProgressIndicator(modifier = Modifier.height(16.dp), strokeWidth = 2.dp)
                } else {
                    Text(if (freeCopies == null) "Search for free copies" else "Search again")
                }
            }

            freeCopies?.let { result ->
                if (result.note != null) {
                    Text(
                        result.note,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                CopyGroup("Ebooks", result.ebooks, ::open)
                CopyGroup("Audiobooks", result.audiobooks, ::open)
                if (result.isEmpty) {
                    Text("Where to buy or borrow", style = MaterialTheme.typography.labelLarge)
                    CopyGroup(null, retailLinks, ::open)
                }
            }

            Spacer(Modifier.height(32.dp))
        }
    }
}

@Composable
private fun CopyGroup(
    heading: String?,
    copies: List<FreeCopy>,
    onOpen: (String) -> Unit
) {
    if (copies.isEmpty()) return
    if (heading != null) Text(heading, style = MaterialTheme.typography.labelLarge)
    copies.forEach { copy ->
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(14.dp)) {
                Text(copy.title, style = MaterialTheme.typography.titleMedium)
                Text(
                    listOfNotNull(copy.provider, copy.format.label, copy.note).joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
                TextButton(onClick = { onOpen(copy.url) }) { Text("Open") }
            }
        }
    }
}
