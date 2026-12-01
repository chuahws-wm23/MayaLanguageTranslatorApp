package com.chuahws.mayalanguageapp.presentation.saved

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.chuahws.mayalanguageapp.domain.model.SavedVocabularyItem
import com.chuahws.mayalanguageapp.domain.model.TranslationRecord
import com.chuahws.mayalanguageapp.domain.service.GlyphDisplayPolicy
import com.chuahws.mayalanguageapp.domain.service.ListPaging
import com.chuahws.mayalanguageapp.presentation.components.AppGradientBackground
import com.chuahws.mayalanguageapp.presentation.components.ClearSearchButton
import com.chuahws.mayalanguageapp.presentation.components.EmptyStatePanel
import com.chuahws.mayalanguageapp.presentation.components.GlyphScanDetailsDialog
import com.chuahws.mayalanguageapp.presentation.components.ListPaginationControls
import com.chuahws.mayalanguageapp.presentation.components.ScanLibraryCard
import com.chuahws.mayalanguageapp.presentation.components.SpeakButton
import com.chuahws.mayalanguageapp.presentation.components.TranslationDetailsDialog
import com.chuahws.mayalanguageapp.presentation.components.scanDateLabel

@Composable
fun SavedScreen(
    items: List<SavedVocabularyItem>,
    onRemove: (SavedVocabularyItem) -> Unit,
    onTranslate: ((SavedVocabularyItem) -> Unit)? = null,
    onOpenScan: (() -> Unit)? = null,
    onOpenReference: ((Int, String?) -> Unit)? = null,
    onOpenHistory: (() -> Unit)? = null,
    updatingFavouriteIds: Set<String> = emptySet(),
) {
    var query by rememberSaveable { mutableStateOf("") }
    var pendingRemoval by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    var page by rememberSaveable(query) { mutableIntStateOf(1) }
    val listState = rememberLazyListState()
    val focus = LocalFocusManager.current
    val records = remember(items) {
        items.filter(SavedVocabularyItem::glyphScanRecord).associate { it.savedId to it.asScan() }
    }
    val filtered = remember(items, records, query) {
        val term = query.trim()
        items.filter { item ->
            if (term.isEmpty()) true
            else if (item.glyphScanRecord) {
                val candidates = records[item.savedId]?.glyphCandidates.orEmpty()
                candidates.any {
                    it.reading.contains(term, ignoreCase = true) || it.englishGloss.contains(term, ignoreCase = true) ||
                        it.twkmSign.toString().contains(term)
                } || (candidates.isEmpty() && "No results found Unidentified glyph".contains(term, ignoreCase = true))
            } else item.mayaText.contains(term, ignoreCase = true) || item.englishText.contains(term, ignoreCase = true)
        }.sortedWith(compareByDescending<SavedVocabularyItem> { it.glyphScanRecord }.thenByDescending { it.savedAtMillis })
    }
    val currentPage = ListPaging.safePage(page, filtered.size)
    LaunchedEffect(query, currentPage) {
        page = currentPage
        listState.scrollToItem(0)
    }
    val visibleItems = ListPaging.pageItems(filtered, currentPage)

    items.firstOrNull { pendingRemoval == null && it.savedId == selectedId }?.let { item ->
        val scan = records[item.savedId]
        if (scan != null) {
            GlyphScanDetailsDialog(
                title = "Saved Maya glyph", scan = scan, dateLabel = item.dateLabel(),
                saved = true, favouriteEnabled = item.savedId !in updatingFavouriteIds,
                onDismiss = { selectedId = null }, onFavourite = { pendingRemoval = item.savedId },
                onOpenReference = onOpenReference?.let { open -> { sign, graph -> selectedId = null; open(sign, graph) } },
            )
        } else {
            TranslationDetailsDialog(
                title = "Saved word", sourceLabel = "Yucatec Maya", sourceText = item.mayaText,
                translationLabel = "English", translationText = item.englishText,
                metadata = item.partOfSpeech ?: "Saved vocabulary", pronunciation = item.pronunciation,
                spokenMayaText = item.mayaText, onDismiss = { selectedId = null },
                onTranslate = onTranslate?.let { translate -> { selectedId = null; translate(item) } },
                onDelete = { pendingRemoval = item.savedId },
            )
        }
    }
    items.firstOrNull { it.savedId == pendingRemoval }?.let { item ->
        AlertDialog(
            onDismissRequest = { pendingRemoval = null },
            title = { Text(if (item.glyphScanRecord) "Remove favourite glyph?" else "Remove saved word?") },
            text = { Text(if (item.glyphScanRecord)
                "This removes your saved copy from Favourites. Any original scan in History stays available."
                else "Remove “${item.mayaText}” from your saved vocabulary?") },
            confirmButton = {
                TextButton(onClick = {
                    onRemove(item)
                    if (selectedId == item.savedId) selectedId = null
                    pendingRemoval = null
                }) { Text("Remove") }
            },
            dismissButton = { TextButton(onClick = { pendingRemoval = null }) { Text("Cancel") } },
        )
    }

    AppGradientBackground {
        Column(Modifier.fillMaxSize()) {
            if (items.isNotEmpty() || query.isNotBlank()) {
                OutlinedTextField(query, { query = it },
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), singleLine = true,
                    label = { Text("Search favourites") }, leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    trailingIcon = { ClearSearchButton(query) { query = "" } }, shape = MaterialTheme.shapes.large,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }))
                ListPaginationControls(filtered.size, currentPage, { page = it }, Modifier.padding(horizontal = 16.dp))
            }
            LazyColumn(
                state = listState, modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (filtered.isEmpty()) item {
                    if (items.isEmpty()) {
                        EmptyStatePanel(Icons.Rounded.StarBorder, "No favourites yet",
                            "Tap the star on a scan in History to save a copy here.",
                            actionLabel = if (onOpenHistory != null) "Open history" else "Scan a glyph",
                            onAction = onOpenHistory ?: onOpenScan)
                    } else {
                        EmptyStatePanel(Icons.Rounded.Search, "No matching favourites",
                            "Try a different Maya reading, English meaning or TWKM sign number.",
                            actionLabel = "Clear search", onAction = { query = "" })
                    }
                }
                items(visibleItems.filter(SavedVocabularyItem::glyphScanRecord), key = SavedVocabularyItem::savedId) { item ->
                    val scan = records.getValue(item.savedId)
                    ScanLibraryCard(scan, item.dateLabel(), saved = true, favouriteEnabled = item.savedId !in updatingFavouriteIds,
                        onFavourite = { pendingRemoval = item.savedId }, onOpen = { selectedId = item.savedId },
                        modifier = Modifier.animateItem())
                }
                val vocabulary = visibleItems.filterNot(SavedVocabularyItem::glyphScanRecord)
                if (vocabulary.isNotEmpty()) item {
                    Text("Saved vocabulary", style = MaterialTheme.typography.titleMedium)
                }
                items(vocabulary, key = SavedVocabularyItem::savedId) { item ->
                    OutlinedCard(onClick = { selectedId = item.savedId }, modifier = Modifier.fillMaxWidth().animateItem()) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(item.mayaText, style = MaterialTheme.typography.titleMedium)
                                Text(item.englishText, style = MaterialTheme.typography.bodyMedium)
                            }
                            SpeakButton(item.mayaText, languageTag = "yua")
                            IconButton(onClick = { pendingRemoval = item.savedId }, enabled = item.savedId !in updatingFavouriteIds) {
                                Icon(Icons.Rounded.DeleteOutline, "Remove saved word")
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun SavedVocabularyItem.dateLabel(): String = when {
    glyphScannedAtMillis > 0 -> scanDateLabel(glyphScannedAtMillis)
    savedAtMillis > 0 -> "Saved ${scanDateLabel(savedAtMillis)}"
    else -> "Date unavailable"
}

private fun SavedVocabularyItem.asScan() = TranslationRecord(
    translationId = savedId, userId = userId, createdAtMillis = glyphScannedAtMillis,
    glyphScanRecord = true, glyphImageBase64 = glyphImageBase64,
    glyphCandidates = GlyphDisplayPolicy.visible(glyphCandidates), glyphScanKind = glyphScanKind,
    glyphRegionCount = glyphRegionCount, glyphResultNote = glyphResultNote,
    glyphRegions = glyphRegions, glyphWorkingPreviewBase64 = glyphWorkingPreviewBase64,
    glyphDamagedRegions = glyphDamagedRegions,
)
