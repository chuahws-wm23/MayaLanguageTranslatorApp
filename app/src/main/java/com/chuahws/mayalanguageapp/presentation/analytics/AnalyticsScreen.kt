package com.chuahws.mayalanguageapp.presentation.analytics

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.chuahws.mayalanguageapp.domain.model.GlyphScanRecords
import com.chuahws.mayalanguageapp.domain.model.SavedVocabularyItem
import com.chuahws.mayalanguageapp.domain.model.TranslationRecord
import com.chuahws.mayalanguageapp.presentation.components.AppGradientBackground
import com.chuahws.mayalanguageapp.presentation.components.EmptyStatePanel
import com.chuahws.mayalanguageapp.presentation.components.GlyphScanDetailsDialog
import com.chuahws.mayalanguageapp.presentation.components.ScanLibraryCard
import com.chuahws.mayalanguageapp.presentation.components.scanDateLabel
import com.chuahws.mayalanguageapp.presentation.history.ScanReportDialog
import com.chuahws.mayalanguageapp.presentation.theme.MayaSize

@Composable
internal fun AnalyticsScreen(
    history: List<TranslationRecord>,
    saved: List<SavedVocabularyItem>,
    onDelete: (TranslationRecord) -> Unit,
    onClearActivity: () -> Unit,
    onToggleFavourite: (TranslationRecord) -> Unit,
    onOpenScan: () -> Unit,
    onOpenFavourites: () -> Unit,
    onOpenReports: () -> Unit,
    onOpenReference: (Int, String?) -> Unit,
    loading: Boolean = false,
    clearing: Boolean = false,
    deletingIds: Set<String> = emptySet(),
    updatingFavouriteIds: Set<String> = emptySet(),
) {
    val activity = remember(history, saved) { GlyphActivity(history, saved) }
    var filter by rememberSaveable { mutableStateOf(ActivityFilter.ALL) }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    var reportId by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingDeleteId by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmClear by rememberSaveable { mutableStateOf(false) }
    val groups = remember(activity, filter) { activity.timeline(filter) }
    val canDelete: (TranslationRecord) -> Boolean = { !clearing && it.translationId !in deletingIds }
    val selected = activity.scans.firstOrNull { it.translationId == selectedId }

    activity.scans.firstOrNull { it.translationId == reportId }?.let { scan ->
        ScanReportDialog(scan) { reportId = null }
    }
    if (selected != null && reportId == null && pendingDeleteId == null) {
        GlyphScanDetailsDialog(
            title = "Scan activity",
            scan = selected,
            dateLabel = scanDateLabel(selected.createdAtMillis),
            saved = activity.isFavourited(selected),
            favouriteEnabled = GlyphScanRecords.favoriteId(selected.userId, selected.translationId) !in updatingFavouriteIds,
            onDismiss = { selectedId = null },
            onFavourite = { onToggleFavourite(selected) },
            onExport = { reportId = selected.translationId },
            onOpenReference = { sign, graph -> selectedId = null; onOpenReference(sign, graph) },
            onDelete = if (canDelete(selected)) ({ pendingDeleteId = selected.translationId }) else null,
        )
    }
    activity.scans.firstOrNull { it.translationId == pendingDeleteId }?.let { scan ->
        AlertDialog(
            onDismissRequest = { pendingDeleteId = null },
            title = { Text("Delete this scan?") },
            text = { Text("This removes the scan from Activity and History. Its saved Favourite stays available.") },
            confirmButton = { TextButton(enabled = canDelete(scan), onClick = {
                pendingDeleteId = null
                selectedId = null
                onDelete(scan)
            }) { Text("Delete scan") } },
            dismissButton = { TextButton(onClick = { pendingDeleteId = null }) { Text("Keep scan") } },
        )
    }
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Clear all scan activity?") },
            text = { Text("This permanently removes all your glyph scans from Activity and History. Saved Favourites stay available.") },
            confirmButton = { TextButton(enabled = !clearing && deletingIds.isEmpty(), onClick = {
                confirmClear = false
                onClearActivity()
            }) { Text("Clear all scans") } },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } },
        )
    }

    AppGradientBackground {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                Modifier.widthIn(max = MayaSize.contentMaxWidth).fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (loading && activity.scans.isEmpty() && activity.favouriteCount == 0) {
                    item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                } else {
                    item {
                        Text("Scan overview", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                    }
                    item { ActivityOverview(activity) }
                    item {
                        OutlinedButton(onClick = onOpenReports) {
                            Icon(Icons.Rounded.Description, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Create activity PDF")
                        }
                    }
                    item {
                        FlowRow(
                            Modifier.fillMaxWidth().padding(top = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            itemVerticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Recent activity", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                            if (activity.scans.isNotEmpty() || clearing) {
                                TextButton(enabled = !clearing && deletingIds.isEmpty(), onClick = { confirmClear = true }) {
                                    Text(if (clearing) "Clearing…" else "Clear activity")
                                }
                            }
                        }
                    }
                    item {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ActivityFilter.entries.forEach { option ->
                                FilterChip(selected = filter == option, onClick = { filter = option },
                                    label = { Text(option.label) })
                            }
                        }
                    }
                    if (groups.isEmpty()) item {
                        ActivityEmptyState(filter, onOpenScan, onOpenFavourites) { filter = ActivityFilter.ALL }
                    }
                    groups.forEach { (period, scans) ->
                        item(key = period.name) {
                            Text(period.label, Modifier.padding(top = 8.dp).semantics { heading() },
                                style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                        }
                        items(scans, key = { "scan-${it.translationId}" }) { scan ->
                            ScanLibraryCard(
                                scan, scanDateLabel(scan.createdAtMillis), activity.isFavourited(scan),
                                favouriteEnabled = GlyphScanRecords.favoriteId(scan.userId, scan.translationId) !in updatingFavouriteIds,
                                onFavourite = { onToggleFavourite(scan) },
                                onOpen = { selectedId = scan.translationId },
                                onDelete = if (canDelete(scan)) ({ pendingDeleteId = scan.translationId }) else null,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ActivityOverview(activity: GlyphActivity) {
    val metrics = listOf(
        Triple("Total scans", activity.scans.size, Icons.Rounded.CameraAlt),
        Triple("Successful recognitions", activity.foundCount, Icons.Rounded.CheckCircle),
        Triple("Unsuccessful recognitions", activity.unmatchedCount, Icons.Rounded.SearchOff),
        Triple("Favourites added", activity.favouriteCount, Icons.Rounded.Star),
    )
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = if (maxWidth >= 640.dp) 4 else 2
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            metrics.chunked(columns).forEach { row ->
                Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { (label, value, icon) ->
                        ActivityMetric(label, value, icon, Modifier.weight(1f).fillMaxHeight())
                    }
                }
            }
        }
    }
}

@Composable
private fun ActivityMetric(label: String, value: Int, icon: ImageVector, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    OutlinedCard(modifier, colors = CardDefaults.outlinedCardColors(containerColor = colors.surface)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(icon, null, Modifier.size(19.dp), tint = colors.primary)
                Text(value.toString(), style = MaterialTheme.typography.headlineSmall, color = colors.primary)
            }
            Text(label, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
    }
}

@Composable
private fun ActivityEmptyState(filter: ActivityFilter, onOpenScan: () -> Unit,
    onOpenFavourites: () -> Unit, onShowAll: () -> Unit) {
    when (filter) {
        ActivityFilter.ALL -> EmptyStatePanel(Icons.Rounded.History, filter.emptyTitle,
            "Your glyph recognition attempts will appear here once you start scanning.", actionLabel = "Scan a glyph", onAction = onOpenScan)
        ActivityFilter.FOUND -> EmptyStatePanel(Icons.Rounded.SearchOff, filter.emptyTitle,
            "Try a clear photo with space around the whole glyph.", actionLabel = "Scan a glyph", onAction = onOpenScan)
        ActivityFilter.UNMATCHED -> EmptyStatePanel(Icons.Rounded.CheckCircle, filter.emptyTitle,
            "You can still review your other scans.", actionLabel = "Show all activity", onAction = onShowAll)
        ActivityFilter.FAVOURITED -> EmptyStatePanel(Icons.Rounded.Star, filter.emptyTitle,
            "Tap the star on a scan to save it. Saved copies are available in Favourites.", actionLabel = "Open Favourites", onAction = onOpenFavourites)
    }
}
