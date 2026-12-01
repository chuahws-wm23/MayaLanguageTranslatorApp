package com.chuahws.mayalanguageapp.presentation.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.chuahws.mayalanguageapp.domain.model.GlyphScanCandidate
import com.chuahws.mayalanguageapp.domain.model.TranslationRecord
import com.chuahws.mayalanguageapp.domain.service.GlyphDisplayPolicy
import com.chuahws.mayalanguageapp.integration.glyph.GlyphCrop
import com.chuahws.mayalanguageapp.integration.glyph.GlyphEnglishMeaningCatalogue
import com.chuahws.mayalanguageapp.presentation.history.reportEvidence
import com.chuahws.mayalanguageapp.integration.glyph.GlyphLearningNotes
import com.chuahws.mayalanguageapp.integration.glyph.GlyphMoreLearningNotes
import com.chuahws.mayalanguageapp.integration.glyph.GlyphScanPreviewCodec
import com.chuahws.mayalanguageapp.presentation.theme.MayaSize
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The image stored with the scan is a bounded preview of the user's input. */
@Composable
fun GlyphScanThumbnail(
    imageBase64: String,
    side: Dp = 74.dp,
    modifier: Modifier = Modifier.size(side),
    description: String = "Saved preview of the scanned Maya glyph",
    crop: GlyphCrop? = null,
) {
    val image = remember(imageBase64) { GlyphScanPreviewCodec.decode(imageBase64)?.asImageBitmap() }
    if (image != null) {
        val painter = remember(image, crop) {
            if (crop == null) BitmapPainter(image) else {
                val (x, y, width, height) = crop.pixels(image.width, image.height)
                BitmapPainter(image, IntOffset(x, y), IntSize(width, height))
            }
        }
        Image(painter, description, modifier.background(Color.White), contentScale = ContentScale.Fit)
    } else {
        Surface(modifier, shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceVariant) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.CameraAlt, "No saved glyph photo preview")
            }
        }
    }
}

internal fun scanDateLabel(millis: Long): String =
    if (millis > 0) DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(millis))
    else "Date unavailable"

internal fun fragmentStatus(hasReference: Boolean): String = if (hasReference)
    "Possible reference for this fragment" else "No reference found for this fragment"

@Composable
private fun ScanOutcome(found: Boolean, damaged: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    Surface(shape = MaterialTheme.shapes.extraSmall,
        color = if (found && !damaged) colors.primaryContainer else colors.tertiaryContainer,
        contentColor = if (found && !damaged) colors.onPrimaryContainer else colors.onTertiaryContainer) {
        Text(if (damaged) fragmentStatus(found) else if (found) "Results found" else "No results found",
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp), style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun FavouriteStar(saved: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val gold = if (colors.surface.luminance() > .5f) Color(0xFFAA7300) else Color(0xFFFFD24B)
    val tint by animateColorAsState(
        if (saved) gold else colors.onSurfaceVariant,
        label = "Favourite star",
    )
    IconButton(enabled = enabled, onClick = onClick) {
        Icon(
            if (saved) Icons.Rounded.Star else Icons.Rounded.StarBorder,
            contentDescription = if (saved) "Remove from favourites" else "Add to favourites",
            tint = if (enabled) tint else tint.copy(alpha = .55f),
        )
    }
}

@Composable
internal fun ScanLibraryCard(
    scan: TranslationRecord,
    dateLabel: String,
    saved: Boolean,
    favouriteEnabled: Boolean,
    onFavourite: () -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    onExport: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
) {
    val best = scan.glyphCandidates.firstOrNull()
    var menu by remember { mutableStateOf(false) }
    OutlinedCard(onClick = onOpen, modifier = modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large,
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Row(Modifier.padding(start = 12.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Surface(shape = MaterialTheme.shapes.medium) {
                GlyphScanThumbnail(scan.glyphImageBase64, side = 70.dp)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                ScanOutcome(best != null, scan.glyphRegionCount <= 1 && 1 in scan.glyphDamagedRegions)
                if (scan.glyphDamagedRegions.isNotEmpty()) {
                    val label = if (scan.glyphRegionCount <= 1) "Damaged glyph" else "Contains damaged regions"
                    Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
                }
                Text(best?.reading?.takeIf(String::isNotBlank) ?: "Unidentified glyph",
                    style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                best?.englishGloss?.takeIf(String::isNotBlank)?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Text(dateLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                FavouriteStar(saved, favouriteEnabled, onFavourite)
                if (onExport != null || onDelete != null) {
                    Box {
                        IconButton(onClick = { menu = true }) {
                            Icon(Icons.Rounded.MoreVert, "Scan actions")
                        }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            onExport?.let { action ->
                                DropdownMenuItem(text = { Text("Export PDF") }, onClick = { menu = false; action() })
                            }
                            onDelete?.let { action ->
                                DropdownMenuItem(text = { Text("Delete from history") }, onClick = { menu = false; action() })
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GlyphScanDetailsDialog(
    title: String,
    scan: TranslationRecord,
    dateLabel: String,
    saved: Boolean,
    favouriteEnabled: Boolean,
    onDismiss: () -> Unit,
    onFavourite: () -> Unit,
    onDelete: (() -> Unit)? = null,
    onExport: (() -> Unit)? = null,
    onOpenReference: ((Int, String?) -> Unit)? = null,
) {
    val context = LocalContext.current
    val uri = LocalUriHandler.current
    val regions = remember(scan) { scan.reportEvidence().regions.filter { it.candidate != null || it.damaged } }
    var selected by rememberSaveable(scan.translationId) { mutableIntStateOf(0) }
    val region = regions.firstOrNull { it.number == selected } ?: regions.firstOrNull()
    val candidate = region?.candidate
    val damaged = region?.damaged == true
    val fragmentCrop = region?.crop?.takeIf { damaged }
    var showReferenceDetails by rememberSaveable(scan.translationId, region?.number) { mutableStateOf(false) }
    val catalogue by produceState<GlyphEnglishMeaningCatalogue?>(null, context, candidate != null) {
        if (candidate != null) value = withContext(Dispatchers.IO) {
            runCatching { GlyphEnglishMeaningCatalogue.fromAssetsOrNull(context) }.getOrNull()
        }
    }
    val reference = candidate?.let { catalogue?.referenceFor(it.twkmSign, it.referenceGraph) }
    val colors = MaterialTheme.colorScheme
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Scaffold(
            containerColor = colors.background,
            modifier = Modifier.fillMaxSize(),
            topBar = {
                TopAppBar(
                    title = { Text(title) },
                    navigationIcon = { IconButton(onClick = onDismiss) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Close scan details") } },
                    actions = { FavouriteStar(saved, favouriteEnabled, onFavourite) },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.surface),
                )
            },
        ) { insets ->
            Box(Modifier.fillMaxSize().padding(insets), contentAlignment = Alignment.TopCenter) {
                Column(
                    Modifier.widthIn(max = MayaSize.contentMaxWidth).fillMaxHeight().fillMaxWidth()
                        .verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Surface(shape = MaterialTheme.shapes.large, color = colors.surface, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (damaged) Text("Damaged glyph", style = MaterialTheme.typography.labelLarge)
                            ScanOutcome(candidate != null, damaged)
                            Text(candidate?.reading?.takeIf(String::isNotBlank) ?: "Unidentified glyph",
                                Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
                            candidate?.englishGloss?.takeIf(String::isNotBlank)?.let {
                                Text(it, style = MaterialTheme.typography.titleMedium)
                            }
                            Text(dateLabel, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                            if (scan.glyphRegionCount > 1) {
                                Text("${regions.count { it.candidate != null }} of ${scan.glyphRegionCount} regions with a suggested reference",
                                    style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                    if (regions.size > 1 || (damaged && scan.glyphRegionCount > 1)) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            regions.forEach { result ->
                                FilterChip(region?.number == result.number, { selected = result.number }, {
                                    Text(if (result.damaged) "Region ${result.number} · Damaged" else "Region ${result.number}")
                                })
                            }
                        }
                    }
                    BoxWithConstraints(Modifier.fillMaxWidth()) {
                        val uploaded: @Composable (Modifier) -> Unit = { modifier ->
                            ScanImagePanel(if (fragmentCrop == null) "Your scan image" else "Your fragment", modifier) {
                                GlyphScanThumbnail(scan.glyphImageBase64, crop = fragmentCrop,
                                    modifier = Modifier.fillMaxWidth().height(if (candidate == null) 224.dp else 172.dp),
                                    description = "Your saved scan image")
                            }
                        }
                        val result: @Composable (Modifier) -> Unit = { modifier ->
                            ScanImagePanel("Catalogue reference", modifier) {
                                val currentCatalogue = catalogue
                                if (reference != null && currentCatalogue != null) {
                                    key(reference.graph) {
                                        ReferenceDrawing(reference.graph, "Catalogue drawing for ${reference.reading}",
                                            Modifier.fillMaxWidth().height(172.dp).padding(6.dp),
                                            fallback = { currentCatalogue.imageFor(reference) })
                                    }
                                } else {
                                    Box(Modifier.fillMaxWidth().height(172.dp).padding(8.dp), contentAlignment = Alignment.Center) {
                                        Text("Reference image unavailable", style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }
                        if (candidate == null) {
                            uploaded(Modifier.fillMaxWidth())
                        } else if (maxWidth < 252.dp) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                uploaded(Modifier.fillMaxWidth())
                                result(Modifier.fillMaxWidth())
                            }
                        } else {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                uploaded(Modifier.weight(1f))
                                result(Modifier.weight(1f))
                            }
                        }
                    }
                    if (candidate == null) {
                        if (!damaged) Text(scan.glyphResultNote.ifBlank { "No suitable reference was found for this scan." },
                            style = MaterialTheme.typography.bodyMedium)
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (candidate.twkmSign > 0) {
                                Text(buildString {
                                    append("TWKM #${candidate.twkmSign}")
                                    reference?.let {
                                        append(if (candidate.referenceGraph == it.graph) " · ${it.graph}" else " · Catalogue example ${it.graph}")
                                    }
                                }, style = MaterialTheme.typography.titleSmall)
                            }
                            Text("Proposed reading from visual comparison. Check the surrounding inscription for context.",
                                style = MaterialTheme.typography.bodyMedium)
                            if (!damaged && scan.glyphScanKind != "RESEARCH" && GlyphDisplayPolicy.accepts(candidate.visualOverlap.toFloat())) {
                                Text("Visual similarity ${GlyphDisplayPolicy.percent(candidate.visualOverlap.toFloat())}",
                                    style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                            }
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (onOpenReference != null && candidate.twkmSign > 0) {
                                    FilledTonalButton(onClick = { onOpenReference(candidate.twkmSign, reference?.graph) }) {
                                        Text("Open in dictionary")
                                    }
                                }
                                TextButton(onClick = { showReferenceDetails = !showReferenceDetails }) {
                                    Text(if (showReferenceDetails) "Hide reference details" else "Reference details")
                                }
                            }
                            if (showReferenceDetails) {
                                val note = GlyphLearningNotes.forSign(candidate.twkmSign)
                                    ?: GlyphMoreLearningNotes.forSign(candidate.twkmSign)
                                note?.let {
                                    Text(it.explanation)
                                    Text(it.historicalContext, style = MaterialTheme.typography.bodyMedium)
                                }
                                TextButton(onClick = { uri.openUri(note?.sourceUrl ?: "https://classicmayan.org/portal/signcatalog") }) {
                                    Text("Read original source")
                                }
                            }
                        }
                    }
                    if (onExport != null || onDelete != null) {
                        HorizontalDivider()
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            onExport?.let { OutlinedButton(onClick = it) { Text("Export PDF") } }
                            onDelete?.let { TextButton(onClick = it) { Text("Delete from history") } }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScanImagePanel(label: String, modifier: Modifier, content: @Composable () -> Unit) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = MaterialTheme.typography.titleSmall)
        Surface(shape = MaterialTheme.shapes.medium, color = Color.White, contentColor = Color(0xFF274139)) {
            content()
        }
    }
}
