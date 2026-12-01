package com.chuahws.mayalanguageapp.presentation.dictionary

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.chuahws.mayalanguageapp.integration.glyph.GlyphLearningNotes
import com.chuahws.mayalanguageapp.integration.glyph.GlyphMoreLearningNotes
import com.chuahws.mayalanguageapp.presentation.components.ReferenceDrawing
import com.chuahws.mayalanguageapp.presentation.theme.MayaSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun ArchiveEntryCard(entry: ArchiveEntry, drawing: Int, clues: List<String>, onOpen: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    OutlinedCard(
        onClick = onOpen,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
        shape = MaterialTheme.shapes.extraLarge,
        border = BorderStroke(1.dp, colors.outlineVariant),
        colors = CardDefaults.outlinedCardColors(containerColor = colors.surface),
    ) {
        Column(
            Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(colors.primaryContainer, colors.surface)))
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(entry.typeLabel, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = colors.onPrimaryContainer)
                Text(entry.caption(drawing).substringBefore(" · "), style = MaterialTheme.typography.labelMedium, color = colors.onPrimaryContainer)
            }
            Text(entry.reading(), style = MaterialTheme.typography.headlineMedium)
            Text(
                if (entry.word != null) glosses(entry.title).joinToString(" · ") else "Represents a sound",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
            ArchiveDrawing(entry, drawing, height = 168)
            if (clues.isNotEmpty()) {
                Text(clues.joinToString(" · "), Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                    style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
            }
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    if (entry.count == 1) "View drawing and details" else "Explore ${entry.count} drawings",
                    Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = colors.primary,
                )
                Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, tint = colors.primary, modifier = Modifier.size(20.dp))
            }
        }
    }
}

private fun glosses(text: String) = text.split('|').map(String::trim).filter(String::isNotEmpty).distinct()

@Composable
internal fun ArchiveDrawing(entry: ArchiveEntry, index: Int, height: Int, artworkPadding: Int = 16) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = Color.White,
        contentColor = Color(0xFF245744),
        border = BorderStroke(1.dp, Color(0xFFD9D9C9)),
    ) {
        ReferenceDrawing(
            entry.graph(index), "Reference drawing for ${entry.title}",
            modifier = Modifier.fillMaxWidth().height(height.dp).padding(artworkPadding.dp),
            fallback = { entry.image(index) },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ArchiveEntryDialog(
    entry: ArchiveEntry,
    initialIndex: Int,
    compareLabel: String,
    onCompare: (() -> Unit)?,
    onStudy: () -> Unit,
    onNote: (Int) -> Unit,
    closeLabel: String,
    onDismiss: () -> Unit,
    onGeneralNote: ((Int) -> Unit)? = null,
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val word = entry.word
    val colors = MaterialTheme.colorScheme
    val note = remember(word?.twkmSign) {
        word?.let { GlyphLearningNotes.forSign(it.twkmSign) ?: GlyphMoreLearningNotes.forSign(it.twkmSign) }
    }
    var index by rememberSaveable(entry.key, initialIndex) { mutableIntStateOf(initialIndex) }
    val graph = entry.graph(index)
    val loadedEvidence by produceState<Pair<String, DrawingEvidence?>?>(null, context, graph) {
        value = graph to withContext(Dispatchers.IO) { GlyphDrawingEvidence.find(context, graph) }
    }
    val evidence = loadedEvidence?.takeIf { it.first == graph }?.second
    val drawingNote = drawingStudyNotes[graph]
    val source = evidence?.source ?: entry.drawingSource(index)
    val usage = remember(entry.key) { signUsage(entry) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        CompositionLocalProvider(LocalUriHandler provides uriHandler) {
            Scaffold(
                modifier = Modifier.fillMaxSize(),
                containerColor = colors.background,
                topBar = {
                    TopAppBar(
                        title = { Text("Glyph reference", style = MaterialTheme.typography.titleLarge) },
                        actions = { TextButton(onClick = onDismiss) { Text(closeLabel) } },
                        colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.surface),
                    )
                },
            ) { insets ->
                Box(Modifier.fillMaxSize().padding(insets), contentAlignment = Alignment.TopCenter) {
                    Column(
                        Modifier.widthIn(max = MayaSize.contentMaxWidth).fillMaxSize()
                            .verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Surface(
                            shape = MaterialTheme.shapes.extraLarge,
                            color = colors.primaryContainer,
                            contentColor = colors.onPrimaryContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    if (word == null) "Syllable sound" else "Word sign · Proposed reading",
                                    style = MaterialTheme.typography.labelLarge,
                                )
                                Text(entry.reading(), style = MaterialTheme.typography.displaySmall)
                                if (word != null) {
                                    Text("English meanings", style = MaterialTheme.typography.titleSmall)
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        glosses(word.english).forEach { gloss ->
                                            Surface(
                                                shape = MaterialTheme.shapes.small,
                                                color = colors.surface,
                                                contentColor = colors.onSurface,
                                            ) {
                                                Text(gloss, Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                                    style = MaterialTheme.typography.bodyMedium)
                                            }
                                        }
                                    }
                                } else {
                                    Text("Syllable signs spell sounds. They can be combined to write words or clarify a word sign’s reading.",
                                        style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }

                        ReferenceGallery(entry, index, onSelect = { index = it })

                        DrawingExplanation(entry, index, drawingNote, evidence, source?.sourceUrl)

                        ReferenceSection("How it was used") {
                            when {
                                usage != null -> {
                                    Text(usage.example, style = MaterialTheme.typography.titleSmall, color = colors.primary)
                                    Text(usage.explanation)
                                    SourceLink(usage.source.title, usage.source.url)
                                }
                                note != null -> {
                                    Text(note.category, style = MaterialTheme.typography.titleSmall, color = colors.primary)
                                    Text(note.explanation)
                                    Text(note.historicalContext)
                                    SourceLink("Read about this sign", note.sourceUrl)
                                }
                                word != null -> {
                                    Text("Read ${entry.reading()} as a word sign. Check the neighbouring signs to see how it fits the phrase and which English meaning applies.")
                                }
                                else -> {
                                    Text("This sign supplies the sound ${entry.reading()}. Syllable signs can spell parts of a word or help clarify how a nearby word sign is read.")
                                }
                            }
                        }

                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            FilledTonalButton(onClick = onStudy) {
                                Icon(Icons.Rounded.BookmarkAdd, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Add to study set")
                            }
                            OutlinedButton(onClick = { onNote(index) }) {
                                Icon(Icons.Rounded.EditNote, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Write research note")
                            }
                            if (onGeneralNote != null) {
                                TextButton(onClick = { onGeneralNote(index) }) { Text("General glyph note") }
                            }
                            if (onCompare != null) {
                                OutlinedButton(onClick = onCompare) { Text(compareLabel) }
                            }
                        }

                        ReferenceSection("Catalogue and sources") {
                            if (word != null) {
                                Text("TWKM reading evidence · Level ${word.scholarlyLevel} of 8", style = MaterialTheme.typography.titleSmall)
                                Text("Levels describe the evidence for a reading. Level 1 is the most established and level 8 is the most tentative.",
                                    style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                            }
                            val credit = if (source == null) {
                                "Drawing by Christian Prager, TWKM / University of Bonn. CC BY 4.0."
                            } else {
                                "Drawing by ${source.creator}. ${source.license}. ${source.adaptation}"
                            }
                            Text(credit, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                            val licenseCode = when (source?.license ?: "CC BY 4.0") {
                                "CC BY 4.0" -> "by"
                                "CC BY-SA 4.0" -> "by-sa"
                                else -> null
                            }
                            if (licenseCode != null) {
                                SourceLink("View artwork license", "https://creativecommons.org/licenses/$licenseCode/4.0/")
                            }
                            TextButton(onClick = {
                                copyDictionaryText(context, "Glyph details",
                                    listOfNotNull(entry.reading(), entry.meaning(), entry.caption(index), "Drawing ID $graph",
                                        credit, source?.sourceUrl, drawingNote?.source?.url, usage?.source?.url,
                                        evidence?.snapshotUrl, CATALOGUE_URL).distinct().joinToString("\n"))
                            }) {
                                Icon(Icons.Rounded.ContentCopy, null, Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Copy glyph details")
                            }
                            SourceLink("View catalogue source", CATALOGUE_URL)
                            SourceLink("Cross-check catalogue IDs online", "https://mayaglyphs.org/concordances.html")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReferenceGallery(entry: ArchiveEntry, index: Int, onSelect: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Reference drawings", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
        Text(entry.caption(index), style = MaterialTheme.typography.labelMedium, color = colors.primary)
        if (entry.count > 1) {
            val thumbnails = rememberLazyListState(initialFirstVisibleItemIndex = index)
            LaunchedEffect(index) {
                if (thumbnails.layoutInfo.visibleItemsInfo.none { it.index == index }) thumbnails.scrollToItem(index)
            }
            LazyRow(state = thumbnails, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items((0 until entry.count).toList(), key = { it }) { drawing ->
                    Surface(
                        onClick = { onSelect(drawing) },
                        modifier = Modifier.size(60.dp).semantics {
                            selected = drawing == index
                            contentDescription = "Show drawing ${drawing + 1}, ${entry.graph(drawing)}"
                        },
                        shape = MaterialTheme.shapes.small,
                        color = Color.White,
                        contentColor = Color(0xFF245744),
                        border = BorderStroke(
                            if (drawing == index) 2.dp else 1.dp,
                            if (drawing == index) colors.primary else colors.outlineVariant,
                        ),
                    ) {
                        val thumbnail = remember(entry.key, drawing) { entry.image(drawing).asImageBitmap() }
                        Image(
                            thumbnail, contentDescription = null,
                            modifier = Modifier.fillMaxSize().padding(7.dp),
                            contentScale = ContentScale.Fit,
                        )
                    }
                }
            }
        }
        ArchiveDrawing(entry, index, height = 232, artworkPadding = 12)
        if (entry.count > 1) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(onClick = { onSelect(index - 1) }, enabled = index > 0) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Previous drawing")
                }
                Text("Drawing ${index + 1} of ${entry.count}", style = MaterialTheme.typography.labelLarge)
                IconButton(onClick = { onSelect(index + 1) }, enabled = index < entry.count - 1) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, "Next drawing")
                }
            }
        }
    }
}

@Composable
private fun DrawingExplanation(
    entry: ArchiveEntry,
    index: Int,
    study: DrawingStudyNote?,
    evidence: DrawingEvidence?,
    drawingUrl: String?,
) {
    val colors = MaterialTheme.colorScheme
    ReferenceSection("About this drawing") {
        Text(entry.graph(index), style = MaterialTheme.typography.labelLarge, color = colors.primary)
        Text("What to notice", style = MaterialTheme.typography.titleSmall)
        if (study != null) {
            Text(study.appearance)
            if (study.context == null) study.source?.let { SourceLink(it.title, it.url) }
        } else if (!evidence?.clues.isNullOrEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                evidence?.clues?.forEach { clue ->
                    Surface(shape = MaterialTheme.shapes.small, color = colors.secondaryContainer,
                        contentColor = colors.onSecondaryContainer) {
                        Text(clue, Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        } else {
            Text("Start with the outer shape, then compare where the smaller marks sit inside it.")
        }

        if (study?.context != null) {
            HorizontalDivider(color = colors.outlineVariant)
            Text(study.contextTitle.orEmpty(), style = MaterialTheme.typography.titleSmall)
            Text(study.context)
            study.source?.let { SourceLink(it.title, it.url) }
        }

        evidence?.occurrences?.let { count ->
            HorizontalDivider(color = colors.outlineVariant)
            Text("Catalogue records", style = MaterialTheme.typography.titleSmall)
            if (count == 0) {
                Text("The catalogue snapshot has no recorded occurrence for this form.",
                    style = MaterialTheme.typography.bodyMedium)
            } else {
                val occurrences = if (count == 1) "1 recorded occurrence" else "$count recorded occurrences"
                val objects = when (evidence.objectCount) {
                    0 -> ""
                    1 -> " · 1 linked object"
                    else -> " · ${evidence.objectCount} linked objects"
                }
                Text(occurrences + objects, style = MaterialTheme.typography.bodyMedium)
                evidence.examples.forEach { example ->
                    Column(Modifier.padding(start = 10.dp)) {
                        Text(example.name, style = MaterialTheme.typography.bodyMedium)
                        example.dateLabel()?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                        }
                    }
                }
            }
            SourceLink("Open TWKM data snapshot", evidence.snapshotUrl)
        }
        evidence?.publication?.let { publication ->
            Text("Listed bibliography", style = MaterialTheme.typography.titleSmall)
            publication.pages?.let { Text("Page $it", style = MaterialTheme.typography.bodySmall) }
            SourceLink(publication.title, publication.url)
        }
        drawingUrl?.let { SourceLink("Open drawing source", it) }
    }
}

@Composable
private fun SourceLink(label: String, url: String) {
    val uri = LocalUriHandler.current
    TextButton(onClick = { uri.openUri(url) }, contentPadding = PaddingValues(horizontal = 0.dp, vertical = 6.dp)) {
        Text(label, Modifier.weight(1f, fill = false))
        Spacer(Modifier.width(6.dp))
        Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, Modifier.size(16.dp))
    }
}

@Composable
private fun ReferenceSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    OutlinedCard(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
            content()
        }
    }
}
