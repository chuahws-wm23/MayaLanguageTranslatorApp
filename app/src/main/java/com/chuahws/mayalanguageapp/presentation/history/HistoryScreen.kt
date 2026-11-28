package com.chuahws.mayalanguageapp.presentation.history

import com.chuahws.mayalanguageapp.presentation.components.ClearSearchButton
import com.chuahws.mayalanguageapp.domain.service.GlyphDisplayPolicy

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import com.chuahws.mayalanguageapp.domain.service.ListPaging
import com.chuahws.mayalanguageapp.presentation.components.ListPaginationControls
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.chuahws.mayalanguageapp.domain.model.GlyphScanRecords
import com.chuahws.mayalanguageapp.domain.model.TranslationRecord
import com.chuahws.mayalanguageapp.presentation.components.AppGradientBackground
import com.chuahws.mayalanguageapp.presentation.components.GlyphScanThumbnail
import com.chuahws.mayalanguageapp.presentation.components.EmptyStatePanel
import com.chuahws.mayalanguageapp.presentation.components.ScreenIntro
import com.chuahws.mayalanguageapp.presentation.components.GlyphScanDetailsDialog
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HistoryScreen(
    history: List<TranslationRecord>,
    onDelete: (TranslationRecord) -> Unit,
    savedGlyphIds: Set<String> = emptySet(),
    onToggleGlyphFavorite: (TranslationRecord) -> Unit = {},
    onOpenReports: (() -> Unit)? = null,
    onOpenScan: (() -> Unit)? = null,
    onOpenReference: ((Int) -> Unit)? = null,
    requestedScanId: String? = null,
    onRequestedScanOpened: () -> Unit = {},
) {
    var query by rememberSaveable { mutableStateOf("") }
    var reviewOnly by rememberSaveable { mutableStateOf(false) }
    var page by rememberSaveable(query, reviewOnly) { mutableIntStateOf(1) }
    val listState = rememberLazyListState()
    val focus = LocalFocusManager.current
    var reportId by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingDeleteId by rememberSaveable { mutableStateOf<String?>(null) }
    val scans = remember(history) {
        history.filter { it.glyphScanRecord }.map { scan ->
            val visible = GlyphDisplayPolicy.visible(scan.glyphCandidates)
            scan.copy(glyphCandidates = visible,
                translatedText = visible.joinToString(" · ") { "${it.reading}: ${it.englishGloss}" }.ifEmpty { "No match found" })
        }.sortedByDescending { it.createdAtMillis }
    }
    val filtered = remember(scans, query, reviewOnly) {
        val q = query.trim()
        scans.filter { scan ->
            val matchesQuery = q.isEmpty() || scan.glyphCandidates.any {
                it.englishGloss.contains(q,true) || it.reading.contains(q,true) || it.twkmSign.toString().contains(q)
            } || scan.translatedText.contains(q,true)
            val hasUnmatchedRegion = scan.glyphCandidates.size < scan.glyphRegionCount.coerceAtLeast(1)
            matchesQuery && (!reviewOnly || hasUnmatchedRegion)
        }
    }
    val currentPage = ListPaging.safePage(page, filtered.size)
    val entries = ListPaging.pageItems(filtered, currentPage)
    LaunchedEffect(query, reviewOnly, currentPage) {
        page = currentPage
        listState.scrollToItem(0)
    }
    LaunchedEffect(requestedScanId, scans) {
        if (requestedScanId != null && scans.any { it.translationId == requestedScanId }) {
            selectedId = requestedScanId
            onRequestedScanOpened()
        }
    }
    scans.firstOrNull { it.translationId == reportId }?.let { ScanReportDialog(it) { reportId = null } }
    scans.firstOrNull { reportId == null && it.translationId == selectedId }?.let { scan ->
        val saved = GlyphScanRecords.favoriteId(scan.userId,scan.translationId) in savedGlyphIds
        GlyphScanDetailsDialog(
            title = "Scan details", imageBase64 = scan.glyphImageBase64,
            candidates = scan.glyphCandidates, secondaryText = dateLabel(scan.createdAtMillis),
            scanKind = scan.glyphScanKind, onDismiss = { selectedId = null },
            actionLabel = if (saved) "Remove favourite" else "Save to favourites",
            onAction = { onToggleGlyphFavorite(scan) },
            onExport = { reportId = scan.translationId },
            onOpenReference = onOpenReference?.let { open ->
                { sign -> selectedId = null; open(sign) }
            },
            onDelete = { selectedId = null; pendingDeleteId = scan.translationId },
        )
    }
    scans.firstOrNull { it.translationId == pendingDeleteId }?.let { scan ->
        AlertDialog(
            onDismissRequest = { pendingDeleteId = null },
            title = { Text("Delete this scan?") },
            text = { Text("This removes the scan from your history.") },
            confirmButton = { TextButton(onClick = { onDelete(scan); pendingDeleteId = null }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { pendingDeleteId = null }) { Text("Keep scan") } },
        )
    }
    AppGradientBackground {
        LazyColumn(
            modifier = Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                ScreenIntro("Scan history", "Review saved images, revisit catalogue entries, or prepare a report.")
                if (onOpenReports != null && scans.isNotEmpty()) {
                    OutlinedButton(onClick = onOpenReports, modifier = Modifier.padding(top = 10.dp)) {
                        Icon(Icons.Rounded.Description, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Create a report")
                    }
                }
            }
            stickyHeader {
                Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background)
                    .padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = query, onValueChange = { query = it },
                        modifier = Modifier.fillMaxWidth(), singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
                        leadingIcon = { Icon(Icons.Rounded.Search, null) },
                        trailingIcon = { ClearSearchButton(query) { query = "" } },
                        label = { Text("Search meaning, reading or sign number") },
                        shape = MaterialTheme.shapes.large)
                    if (scans.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(!reviewOnly, { reviewOnly = false }, { Text("All scans") })
                        FilterChip(reviewOnly, { reviewOnly = true }, { Text("Needs review") })
                    }
                    ListPaginationControls(filtered.size, currentPage, { page = it })
                    Text(if (filtered.isEmpty()) "0 entries" else
                        "${ListPaging.firstVisibleIndex(currentPage,filtered.size)}–${ListPaging.lastVisibleIndex(currentPage,filtered.size)} of ${filtered.size} " +
                            if (filtered.size == 1) "entry" else "entries",
                        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
            }
            if (filtered.isEmpty()) item {
                when {
                    scans.isEmpty() -> EmptyStatePanel(Icons.Rounded.History, "Your first discovery starts here",
                        "After you scan a glyph, its image and results will appear here.",
                        actionLabel = "Scan a glyph", onAction = onOpenScan)
                    reviewOnly && query.isBlank() -> EmptyStatePanel(Icons.Rounded.History, "No scans need review",
                        "Scans with at least one unmatched region will appear here.",
                        actionLabel = "Show all scans", onAction = { reviewOnly = false })
                    else -> EmptyStatePanel(Icons.Rounded.Search, "No matching scans",
                        "Search for a different meaning, Maya reading, or TWKM sign number.",
                        actionLabel = "Clear search", onAction = { query = "" })
                }
            }
            items(entries, key = { it.translationId }) { scan ->
                val best = scan.glyphCandidates.firstOrNull()
                val saved = GlyphScanRecords.favoriteId(scan.userId,scan.translationId) in savedGlyphIds
                Card(onClick = { selectedId = scan.translationId },
                    modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Row(Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Surface(shape = RoundedCornerShape(14.dp)) {
                            GlyphScanThumbnail(scan.glyphImageBase64, side = 100.dp)
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text(if (scan.glyphRegionCount > 1) "${scan.glyphRegionCount} scanned regions" else "Glyph scan",
                                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            Text(best?.englishGloss ?: "No match found",
                                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                            best?.let { Text("${it.reading} · TWKM #${it.twkmSign}",
                                style = MaterialTheme.typography.bodyMedium) }
                            Text(if (best != null && scan.glyphRegionCount > 1) "First candidate · tap for all saved results"
                                else if (best != null) "Possible meaning · unconfirmed" else "Needs review",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(dateLabel(scan.createdAtMillis), style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    HorizontalDivider(Modifier.padding(horizontal = 14.dp))
                    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween) {
                        TextButton(onClick = { onToggleGlyphFavorite(scan) }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.Bookmark, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (saved) "Favourited" else "Favourite")
                        }
                        TextButton(onClick = { reportId = scan.translationId }, modifier = Modifier.weight(1f)) {
                            Text("PDF report")
                        }
                    }
                }
            }
        }
    }
}

private fun dateLabel(millis: Long): String =
    if (millis > 0) DateFormat.getDateTimeInstance(DateFormat.MEDIUM,DateFormat.SHORT).format(Date(millis))
    else "Date unavailable"
