package com.chuahws.mayalanguageapp.presentation.history

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.chuahws.mayalanguageapp.domain.model.GlyphScanRecords
import com.chuahws.mayalanguageapp.domain.model.TranslationRecord
import com.chuahws.mayalanguageapp.domain.service.GlyphDisplayPolicy
import com.chuahws.mayalanguageapp.domain.service.ListPaging
import com.chuahws.mayalanguageapp.presentation.components.AppGradientBackground
import com.chuahws.mayalanguageapp.presentation.components.ClearSearchButton
import com.chuahws.mayalanguageapp.presentation.components.EmptyStatePanel
import com.chuahws.mayalanguageapp.presentation.components.GlyphScanDetailsDialog
import com.chuahws.mayalanguageapp.presentation.components.ListPaginationControls
import com.chuahws.mayalanguageapp.presentation.components.ScanLibraryCard
import com.chuahws.mayalanguageapp.presentation.components.scanDateLabel

private enum class HistoryFilter(val label: String) {
    ALL("All Results"), FOUND("Results Found"), EMPTY("No Results Found");

    fun accepts(found: Boolean): Boolean = when (this) {
        ALL -> true
        FOUND -> found
        EMPTY -> !found
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HistoryScreen(
    history: List<TranslationRecord>,
    onDelete: (TranslationRecord) -> Unit,
    savedGlyphIds: Set<String> = emptySet(),
    onToggleGlyphFavorite: (TranslationRecord) -> Unit = {},
    onOpenReports: (() -> Unit)? = null,
    onOpenScan: (() -> Unit)? = null,
    onOpenReference: ((Int, String?) -> Unit)? = null,
    requestedScanId: String? = null,
    onRequestedScanOpened: () -> Unit = {},
    onClearHistory: (() -> Unit)? = null,
    clearing: Boolean = false,
    deletingIds: Set<String> = emptySet(),
    updatingFavouriteIds: Set<String> = emptySet(),
) {
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(HistoryFilter.ALL) }
    var newestFirst by rememberSaveable { mutableStateOf(true) }
    var page by rememberSaveable(query, filter, newestFirst) { mutableIntStateOf(1) }
    val listState = rememberLazyListState()
    val focus = LocalFocusManager.current
    var reportId by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingDeleteId by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmClear by rememberSaveable { mutableStateOf(false) }
    var sortMenu by remember { mutableStateOf(false) }
    val scans = remember(history) {
        history.filter(TranslationRecord::glyphScanRecord)
            .map { it.copy(glyphCandidates = GlyphDisplayPolicy.visible(it.glyphCandidates)) }
    }
    val filtered = remember(scans, query, filter, newestFirst) {
        val term = query.trim()
        val matching = scans.filter { scan ->
            val matchesSearch = term.isEmpty() || scan.glyphCandidates.any {
                it.reading.contains(term, ignoreCase = true) ||
                    it.englishGloss.contains(term, ignoreCase = true) || it.twkmSign.toString().contains(term)
            } || (scan.glyphCandidates.isEmpty() && "No results found Unidentified glyph".contains(term, ignoreCase = true))
            matchesSearch && filter.accepts(scan.glyphCandidates.isNotEmpty())
        }
        if (newestFirst) matching.sortedByDescending(TranslationRecord::createdAtMillis)
        else matching.sortedBy(TranslationRecord::createdAtMillis)
    }
    val currentPage = ListPaging.safePage(page, filtered.size)
    LaunchedEffect(query, filter, newestFirst, currentPage) {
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
    scans.firstOrNull { reportId == null && pendingDeleteId == null && it.translationId == selectedId }?.let { scan ->
        val favouriteId = GlyphScanRecords.favoriteId(scan.userId, scan.translationId)
        GlyphScanDetailsDialog(
            title = "Scan details", scan = scan, dateLabel = scanDateLabel(scan.createdAtMillis),
            saved = favouriteId in savedGlyphIds, favouriteEnabled = favouriteId !in updatingFavouriteIds,
            onDismiss = { selectedId = null }, onFavourite = { onToggleGlyphFavorite(scan) },
            onExport = { reportId = scan.translationId },
            onOpenReference = onOpenReference?.let { open -> { sign, graph -> selectedId = null; open(sign, graph) } },
            onDelete = if (clearing || scan.translationId in deletingIds) null else { { pendingDeleteId = scan.translationId } },
        )
    }
    scans.firstOrNull { it.translationId == pendingDeleteId }?.let { scan ->
        AlertDialog(
            onDismissRequest = { pendingDeleteId = null },
            title = { Text("Delete this scan?") },
            text = { Text("This permanently removes the scan from History. Any copy saved to Favourites stays available.") },
            confirmButton = { TextButton(onClick = {
                onDelete(scan)
                selectedId = null
                pendingDeleteId = null
            }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { pendingDeleteId = null }) { Text("Keep scan") } },
        )
    }
    if (confirmClear && onClearHistory != null) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Clear scan history?") },
            text = { Text("This permanently deletes all of your Maya glyph scans from History. Saved copies remain in Favourites.") },
            confirmButton = { TextButton(onClick = { confirmClear = false; onClearHistory() }) { Text("Clear history") } },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } },
        )
    }

    AppGradientBackground {
        LazyColumn(
            modifier = Modifier.fillMaxSize(), state = listState,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (scans.isNotEmpty()) item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    onOpenReports?.let { open ->
                        OutlinedButton(onClick = open) {
                            Icon(Icons.Rounded.Description, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Create a report")
                        }
                    }
                    onClearHistory?.let {
                        TextButton(onClick = { confirmClear = true }, enabled = !clearing && deletingIds.isEmpty()) {
                            Text(if (clearing) "Clearing history…" else "Clear history")
                        }
                    }
                }
            }
            if (scans.isNotEmpty() || query.isNotBlank()) stickyHeader {
                Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).padding(vertical = 4.dp)) {
                    OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
                        leadingIcon = { Icon(Icons.Rounded.Search, null) },
                        trailingIcon = { ClearSearchButton(query) { query = "" } },
                        label = { Text("Search scans") }, shape = MaterialTheme.shapes.large)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        HistoryFilter.entries.forEach { option ->
                            FilterChip(filter == option, { filter = option }, { Text(option.label) })
                        }
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween) {
                        val count = filtered.size
                        Text(if (count == 0) "0 entries" else
                            "${ListPaging.firstVisibleIndex(currentPage, count)}–${ListPaging.lastVisibleIndex(currentPage, count)} of $count " +
                                if (count == 1) "entry" else "entries",
                            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Box {
                            TextButton(onClick = { sortMenu = true }) {
                                Text(if (newestFirst) "Newest first" else "Oldest first")
                                Icon(Icons.Rounded.KeyboardArrowDown, null)
                            }
                            DropdownMenu(sortMenu, onDismissRequest = { sortMenu = false }) {
                                DropdownMenuItem(text = { Text("Newest first") }, onClick = { newestFirst = true; sortMenu = false })
                                DropdownMenuItem(text = { Text("Oldest first") }, onClick = { newestFirst = false; sortMenu = false })
                            }
                        }
                    }
                    ListPaginationControls(filtered.size, currentPage, { page = it })
                }
            }
            if (filtered.isEmpty()) item {
                when {
                    scans.isEmpty() -> EmptyStatePanel(Icons.Rounded.History, "No scans yet",
                        "Your uploaded glyphs and their results will appear here.",
                        actionLabel = "Scan a glyph", onAction = onOpenScan)
                    query.isNotBlank() -> EmptyStatePanel(Icons.Rounded.Search, "No matching scans",
                        "Try a different Maya reading, English meaning or TWKM sign number.",
                        actionLabel = "Clear search", onAction = { query = "" })
                    else -> EmptyStatePanel(Icons.Rounded.History,
                        if (filter == HistoryFilter.FOUND) "No scans with results" else "No scans without results",
                        "Use All Results to see your complete scan history.",
                        actionLabel = "Show all results", onAction = { filter = HistoryFilter.ALL })
                }
            }
            items(ListPaging.pageItems(filtered, currentPage), key = TranslationRecord::translationId) { scan ->
                val favouriteId = GlyphScanRecords.favoriteId(scan.userId, scan.translationId)
                ScanLibraryCard(scan, scanDateLabel(scan.createdAtMillis), favouriteId in savedGlyphIds,
                    favouriteEnabled = favouriteId !in updatingFavouriteIds,
                    onFavourite = { onToggleGlyphFavorite(scan) }, onOpen = { selectedId = scan.translationId },
                    modifier = Modifier.animateItem(), onExport = { reportId = scan.translationId },
                    onDelete = if (clearing || scan.translationId in deletingIds) null else { { pendingDeleteId = scan.translationId } })
            }
        }
    }
}
