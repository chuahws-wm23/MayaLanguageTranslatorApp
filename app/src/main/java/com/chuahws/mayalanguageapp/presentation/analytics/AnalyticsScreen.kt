package com.chuahws.mayalanguageapp.presentation.analytics

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.chuahws.mayalanguageapp.domain.model.SavedVocabularyItem
import com.chuahws.mayalanguageapp.domain.model.TranslationRecord
import com.chuahws.mayalanguageapp.presentation.components.AppGradientBackground
import com.chuahws.mayalanguageapp.presentation.history.ReportActivityChart
import com.chuahws.mayalanguageapp.presentation.history.weeklyScanActivity
import com.chuahws.mayalanguageapp.presentation.theme.MayaSize
import kotlinx.coroutines.CancellationException

@Composable
internal fun AnalyticsScreen(
    history: List<TranslationRecord>,
    saved: List<SavedVocabularyItem>,
    onOpenScan: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenReports: () -> Unit,
    onOpenForum: () -> Unit,
    loadForumPostCount: (suspend () -> Long)? = null,
    loading: Boolean = false,
) {
    val activity = remember(history, saved) { GlyphActivity(history, saved) }
    val days = remember(activity.scans) { weeklyScanActivity(activity.scans) }
    var postCount by remember(loadForumPostCount) { mutableStateOf<Long?>(null) }
    var failed by remember(loadForumPostCount) { mutableStateOf(false) }
    var attempt by remember(loadForumPostCount) { mutableIntStateOf(0) }
    LaunchedEffect(loadForumPostCount, attempt) {
        failed = false
        if (loadForumPostCount != null) {
            try {
                postCount = loadForumPostCount()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                failed = true
            }
        }
    }


    AppGradientBackground {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                Modifier.widthIn(max = MayaSize.contentMaxWidth).fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (loading && activity.scans.isEmpty() && activity.favouriteCount == 0) {
                    item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                } else {
                    item {
                        Text("Scan overview", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                    }
                    item { ActivityOverview(activity) }
                    item { ReportActivityChart(days) }
                    item {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (activity.scans.isEmpty()) {
                                FilledTonalButton(onClick = onOpenScan) { Text("Scan a glyph") }
                            } else {
                                OutlinedButton(onClick = onOpenHistory) {
                                    Icon(Icons.Rounded.History, null, Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("View scan history")
                                }
                            }
                            OutlinedButton(onClick = onOpenReports) {
                                Icon(Icons.Rounded.Description, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Create activity PDF")
                            }
                        }
                    }
                }
                item {
                    ForumActivityCard(postCount, loadForumPostCount != null, failed,
                        onRetry = { attempt++ }, onOpenForum = onOpenForum)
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
private fun ForumActivityCard(
    count: Long?,
    available: Boolean,
    failed: Boolean,
    onRetry: () -> Unit,
    onOpenForum: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    OutlinedCard(Modifier.fillMaxWidth(), colors = CardDefaults.outlinedCardColors(containerColor = colors.surface)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Forum, null, Modifier.size(20.dp), tint = colors.primary)
                Text("Forum posts", Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                count?.let { Text(it.toString(), style = MaterialTheme.typography.headlineSmall, color = colors.primary) }
            }
            Text(
                when {
                    !available -> "Connect to the forum to see your post count."
                    failed -> "Couldn’t load your post count."
                    count == null -> "Loading your post count…"
                    else -> "Discussions you’ve published."
                },
                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onOpenForum) { Text("Open forum") }
                if (failed) TextButton(onClick = onRetry) { Text("Retry") }
            }
        }
    }
}
