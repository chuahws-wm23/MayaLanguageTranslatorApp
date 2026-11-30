package com.chuahws.mayalanguageapp.presentation.history

import androidx.compose.foundation.BorderStroke
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Search
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.chuahws.mayalanguageapp.domain.model.TranslationRecord
import com.chuahws.mayalanguageapp.domain.model.UsageAnalytics
import com.chuahws.mayalanguageapp.domain.service.GlyphDisplayPolicy
import com.chuahws.mayalanguageapp.presentation.components.AppGradientBackground
import com.chuahws.mayalanguageapp.presentation.components.ClearSearchButton
import com.chuahws.mayalanguageapp.presentation.components.GlyphScanThumbnail
import com.chuahws.mayalanguageapp.presentation.components.EmptyStatePanel
import com.chuahws.mayalanguageapp.presentation.components.SectionLabel

private enum class ReportSelectionFilter(val label: String) {
    ALL("All scans"), FOUND("With reference"), UNMATCHED("No match")
}
private val reportSignPrefix = Regex("^(?:TWKM\\s*#?\\s*|#\\s*)(?=\\d)", RegexOption.IGNORE_CASE)

@Composable
internal fun ReportsScreen(
    history: List<TranslationRecord>,
    analytics: UsageAnalytics,
    loading: Boolean,
    startWithActivity: Boolean = false,
    onOpenScan: (() -> Unit)? = null,
    onModeChanged: (Boolean) -> Unit = {},
) {
    val scans = remember(history) {
        history.filter { it.glyphScanRecord }.sortedByDescending { it.createdAtMillis }
    }
    var activityMode by rememberSaveable { mutableStateOf(startWithActivity) }
    LaunchedEffect(startWithActivity) { activityMode = startWithActivity }
    var selection by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
    var preview by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(ReportSelectionFilter.ALL) }
    val focus = LocalFocusManager.current
    val evidence = remember(scans) { scans.map(TranslationRecord::reportEvidence) }
    val selectionIds = remember(selection) { selection.toSet() }
    val selected = scans.filter { it.translationId in selectionIds }
    val visible = remember(evidence, query, filter) {
        val term = query.trim().replace(reportSignPrefix, "")
        evidence.filter { item ->
            val outcomeMatches = when (filter) {
                ReportSelectionFilter.ALL -> true
                ReportSelectionFilter.FOUND -> item.lead != null
                ReportSelectionFilter.UNMATCHED -> item.lead == null
            }
            outcomeMatches && (term.isEmpty() || item.regions.any { region ->
                region.candidate?.let { item ->
                    item.reading.contains(term, ignoreCase = true) || item.englishGloss.contains(term, ignoreCase = true) ||
                        item.twkmSign.toString().startsWith(term) || item.referenceGraph.contains(term, ignoreCase = true)
                } == true
            })
        }
    }
    val days = remember(scans) { weeklyScanActivity(scans) }
    val activity = listOf(
        "All recorded lookups: ${analytics.totalTranslations}",
        "Image lookups: ${analytics.imageTranslations}",
        "Saved items: ${analytics.savedWords}",
        "Saved scans in the last 7 days: ${days.sumOf { it.total }}",
        "Glyph scans in available history: ${scans.size}",
        "Scans with a suggested reference in available history: ${scans.count { GlyphDisplayPolicy.visible(it.glyphCandidates).isNotEmpty() }}",
        "Activity totals reflect the account. Scan breakdown covers the History entries available in the app.",
    )
    if (preview) {
        var reportScans by remember(activityMode) { mutableStateOf(selected.takeUnless { activityMode || it.isEmpty() }) }
        val reportActivity = remember(activityMode) { activity.takeIf { activityMode } }
        val reportDays = remember(activityMode) { days.takeIf { activityMode }.orEmpty() }
        if (reportActivity != null || reportScans != null) {
            ReportPreview(reportScans.orEmpty(), reportActivity, reportDays) { preview = false }
        } else LaunchedEffect(loading, selected) {
            if (selected.isNotEmpty()) reportScans = selected
            else if (!loading) preview = false
        }
    }
    AppGradientBackground {
        Column(Modifier.fillMaxSize()) {
            val colors = MaterialTheme.colorScheme
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    Surface(
                        color = colors.tertiaryContainer, contentColor = colors.onTertiaryContainer,
                        shape = MaterialTheme.shapes.large,
                    ) {
                        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Icon(Icons.Rounded.Description, null, Modifier.size(24.dp))
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text("Research reports", style = MaterialTheme.typography.titleLarge)
                                Text("Select scans or summarise your activity.", style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(!activityMode, {
                            activityMode = false
                            onModeChanged(false)
                        }, { Text("Scan history", style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis) })
                        FilterChip(activityMode, {
                            activityMode = true
                            onModeChanged(true)
                        }, { Text("Overall activity", style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis) })
                    }
                }
                if (activityMode) {
                    item {
                        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ReportOverviewMetric(analytics.totalTranslations.toString(), "Lookups", Modifier.weight(1f).fillMaxHeight())
                            ReportOverviewMetric(analytics.imageTranslations.toString(), "Image lookups", Modifier.weight(1f).fillMaxHeight())
                            ReportOverviewMetric(analytics.savedWords.toString(), "Saved items", Modifier.weight(1f).fillMaxHeight())
                        }
                    }
                    item { ReportActivityChart(days) }
                    item { Text(activity.last(), style = MaterialTheme.typography.bodySmall) }
                } else {
                    item {
                        if (scans.isEmpty()) EmptyStatePanel(
                            Icons.Rounded.PictureAsPdf, "No scans to include",
                            "Scan a glyph to start a report, or switch to Overall activity.",
                            actionLabel = "Scan a glyph", onAction = onOpenScan,
                        ) else {
                            SectionLabel("Select scans", "${selected.size} selected · ${visible.size} shown")
                            OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
                                label = { Text("Search scans") }, leadingIcon = { Icon(Icons.Rounded.Search, null) },
                                trailingIcon = { ClearSearchButton(query) { query = "" } },
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }))
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ReportSelectionFilter.entries.forEach { option ->
                                    FilterChip(filter == option, { filter = option }, { Text(option.label) })
                                }
                            }
                            val shownIds = visible.map { it.record.translationId }.toSet()
                            val allShownSelected = shownIds.isNotEmpty() && selectionIds.containsAll(shownIds)
                            val hiddenSelection = selected.any { it.translationId !in shownIds }
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(enabled = shownIds.isNotEmpty(), onClick = {
                                    selection = ArrayList(if (allShownSelected) selection - shownIds else (selection + shownIds).distinct())
                                }) {
                                    Text(when {
                                        allShownSelected && !hiddenSelection -> "Clear selection"
                                        allShownSelected -> "Deselect shown scans"
                                        shownIds.size == scans.size -> "Select all available scans"
                                        else -> "Select shown scans"
                                    })
                                }
                                if (hiddenSelection) TextButton(onClick = { selection = arrayListOf() }) { Text("Clear selection") }
                            }
                            if (visible.isEmpty()) Text("No scans match these filters.", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    items(visible, key = { it.record.translationId }) { evidence ->
                        val scan = evidence.record
                        val checked = scan.translationId in selectionIds
                        val best = evidence.lead
                        OutlinedCard(
                            modifier = Modifier.fillMaxWidth().toggleable(checked, role = Role.Checkbox) { mark ->
                                selection = ArrayList(selection.filterNot { it == scan.translationId }).apply {
                                    if (mark) add(scan.translationId)
                                }
                            },
                            colors = CardDefaults.outlinedCardColors(containerColor = if (checked) colors.primaryContainer else colors.surface),
                            border = BorderStroke(1.dp, if (checked) colors.primary else colors.outlineVariant),
                        ) {
                            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                GlyphScanThumbnail(scan.glyphImageBase64, side = 56.dp)
                                Column(Modifier.weight(1f)) {
                                    Text(best?.reading ?: "Unidentified glyph", style = MaterialTheme.typography.titleSmall)
                                    best?.englishGloss?.takeIf { it.isNotBlank() }?.let {
                                        Text(it, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    }
                                    Text(evidence.outcome.label, style = MaterialTheme.typography.labelMedium, color = colors.primary)
                                    Text(reportScanDate(scan), style = MaterialTheme.typography.bodySmall)
                                }
                                Checkbox(checked, onCheckedChange = null)
                            }
                        }
                    }
                }
            }
            if (activityMode || scans.isNotEmpty()) {
                HorizontalDivider()
                Surface(color = colors.surface) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (!activityMode && selected.isEmpty()) Text("Select at least one scan to preview.",
                            style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                        Button(
                            onClick = { preview = true },
                            enabled = if (activityMode) !loading else selected.isNotEmpty(),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                            shape = MaterialTheme.shapes.small,
                        ) {
                            Text(if (activityMode) "Preview activity PDF" else "Preview PDF · ${selected.size} selected")
                            Spacer(Modifier.width(8.dp))
                            Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}
