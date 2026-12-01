package com.chuahws.mayalanguageapp.presentation.history

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.core.content.FileProvider
import com.chuahws.mayalanguageapp.domain.model.TranslationRecord
import com.chuahws.mayalanguageapp.presentation.dictionary.DictionaryNotebookStore
import com.chuahws.mayalanguageapp.presentation.dictionary.researchNoteKey
import com.chuahws.mayalanguageapp.domain.service.GlyphDisplayPolicy
import com.chuahws.mayalanguageapp.integration.glyph.GlyphEnglishMeaningCatalogue
import com.chuahws.mayalanguageapp.integration.glyph.GlyphScanPreviewCodec
import com.chuahws.mayalanguageapp.presentation.components.GlyphScanThumbnail
import com.chuahws.mayalanguageapp.presentation.components.ReferenceDrawing
import com.chuahws.mayalanguageapp.presentation.components.fragmentStatus
import com.chuahws.mayalanguageapp.presentation.translation.GlyphBoxPreview
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun ScanReportDialog(scan: TranslationRecord, onClose: () -> Unit) =
    ReportPreview(listOf(scan), onClose = onClose)

@Composable
internal fun ReportPreview(
    scans: List<TranslationRecord>,
    activity: List<String>? = null,
    activityDays: List<ScanDay> = emptyList(),
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scan = scans.singleOrNull()
    var note by rememberSaveable(scan?.translationId, activity != null) { mutableStateOf("") }
    var source by rememberSaveable { mutableStateOf("") }
    var followUp by rememberSaveable { mutableStateOf("") }
    var showStudyFields by rememberSaveable { mutableStateOf(false) }
    val savedNotes = remember(context, scans, activity) {
        if (activity != null) emptyList() else scans.groupBy { it.userId.ifBlank { "local" } }.flatMap { (account, records) ->
            val notebook = DictionaryNotebookStore(context, account).load()
            records.flatMap { GlyphDisplayPolicy.visible(it.glyphCandidates) }
                .groupBy { it.twkmSign }
                .flatMap { (sign, candidates) ->
                    val entryKey = "word-$sign"
                    val reading = candidates.first().reading
                    buildList {
                        notebook.notes[entryKey]?.let { add(ReportResearchNote(sign, reading, it)) }
                        candidates.map { it.referenceGraph }.filter { it.isNotBlank() }.distinct().forEach { drawingId ->
                            notebook.notes[researchNoteKey(entryKey, drawingId)]?.let {
                                add(ReportResearchNote(sign, reading, it, drawingId))
                            }
                        }
                    }
                }
        }
    }
    var includeNotes by rememberSaveable { mutableStateOf(false) }
    var includeImages by rememberSaveable { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var choosingFile by rememberSaveable { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    val working = busy || choosingFile
    val summaries = remember(scans) { scans.map(TranslationRecord::reportEvidence) }
    val matched = summaries.sumOf(ScanReportEvidence::matchedCount)
    val unmatched = summaries.sumOf { it.regions.size } - matched
    val fileName = remember(activity != null) {
        val date = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(Date())
        "Maya-glyph-${if (activity != null) "activity" else "scans"}-$date.pdf"
    }

    fun export(destination: Uri?) {
        if (busy) return
        val reportNote = note
        val studyNotes = ReportStudyNotes(source, followUp)
        val researchNotes = if (includeNotes) savedNotes else emptyList()
        val images = includeImages
        busy = true
        status = null
        scope.launch {
            var staged: File? = null
            var shared = false
            try {
                val file = withContext(Dispatchers.IO) {
                    val directory = File(context.cacheDir, "reports").apply { mkdirs() }
                    val expiry = System.currentTimeMillis() - 7 * 24 * 60 * 60 * 1000L
                    directory.listFiles()?.filter {
                        it.name.startsWith("glyph-") && it.extension == "pdf" && it.lastModified() < expiry
                    }?.forEach(File::delete)
                    File.createTempFile("glyph-", ".pdf", directory).also { entry ->
                        staged = entry
                        entry.outputStream().use {
                            writeReport(context, summaries, activity, activityDays, reportNote, it, researchNotes, images,
                                studyNotes)
                        }
                    }
                }
                if (destination != null) {
                    withContext(Dispatchers.IO) {
                        requireNotNull(context.contentResolver.openOutputStream(destination, "wt")).use { target ->
                            file.inputStream().use { it.copyTo(target) }
                        }
                    }
                    status = "PDF saved."
                } else {
                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file, fileName)
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "application/pdf"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        clipData = android.content.ClipData.newRawUri("Maya glyph report", uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(send, "Share Maya glyph report"))
                    shared = true
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                status = if (destination != null) "Couldn’t save the PDF. Try a different folder or use Share PDF."
                else "Couldn’t share the PDF. Try Save PDF instead."
            } finally {
                if (!shared) staged?.delete()
                busy = false
            }
        }
    }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        choosingFile = false
        if (uri != null) export(uri)
    }

    Dialog(
        onDismissRequest = { if (!working) onClose() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        if (activity != null) "Activity report preview" else "Scan report preview",
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleLarge,
                    )
                    TextButton(onClick = onClose, enabled = !working) { Text("Close") }
                }
                HorizontalDivider()
                LazyColumn(
                    Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    if (activity != null) {
                        item {
                            ReportActivityChart(activityDays)
                        }
                        itemsIndexed(activity) { _, metric ->
                            val label = metric.substringBefore(": ")
                            val value = metric.substringAfter(": ", "")
                            if (value.toIntOrNull() != null) {
                                ElevatedCard(Modifier.fillMaxWidth()) {
                                    Row(Modifier.fillMaxWidth().padding(16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        verticalAlignment = Alignment.CenterVertically) {
                                        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                                        Text(value, style = MaterialTheme.typography.headlineSmall,
                                            color = MaterialTheme.colorScheme.primary)
                                    }
                                }
                            } else Text(metric, style = MaterialTheme.typography.bodySmall)
                        }
                    } else {
                        item {
                            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ReportMetric(scans.size, "Scans", Modifier.weight(1f))
                                ReportMetric(matched, "Suggested matches", Modifier.weight(1f))
                                ReportMetric(unmatched, "Without match", Modifier.weight(1f))
                            }
                        }
                        item {
                            ReportOption("Include images", includeImages, !working) { includeImages = it }
                        }
                        if (savedNotes.isNotEmpty()) item {
                            OutlinedCard(Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        Modifier.fillMaxWidth().toggleable(includeNotes, enabled = !working,
                                            role = Role.Checkbox, onValueChange = { includeNotes = it }).heightIn(min = 48.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Checkbox(includeNotes, onCheckedChange = null)
                                        Text("Include saved research notes", style = MaterialTheme.typography.titleSmall)
                                    }
                                    if (includeNotes) savedNotes.forEach { entry ->
                                        Text(entry.label, style = MaterialTheme.typography.titleSmall)
                                        if (entry.note.text.isNotBlank()) Text(entry.note.text)
                                        if (entry.note.source.isNotBlank()) Text(entry.note.source, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }
                        item {
                            ReportNoteField(note, { note = it }, !working, "Describe what you see in the inscription.")
                            TextButton(onClick = { showStudyFields = !showStudyFields }, enabled = !working) {
                                Text(if (showStudyFields) "Hide source and follow-up fields" else "Add a source or follow-up")
                            }
                            if (showStudyFields) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(source, { source = it.take(500) }, enabled = !working,
                                    label = { Text("Image source or object ID") }, modifier = Modifier.fillMaxWidth())
                                OutlinedTextField(followUp, { followUp = it.take(1000) }, enabled = !working,
                                    label = { Text("What to verify") }, modifier = Modifier.fillMaxWidth())
                            }
                        }
                        itemsIndexed(summaries, key = { _, evidence -> evidence.record.translationId }) { index, evidence ->
                            ScanPreviewCard(evidence, index + 1, includeImages, initiallyExpanded = scans.size == 1)
                        }
                        item {
                            Text(REPORT_READING_NOTE, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    if (activity != null) item {
                        ReportNoteField(note, { note = it }, !working, "Add context for this activity summary.",
                            limit = 240, label = "Activity note (optional)")
                    }
                }
                HorizontalDivider()
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                    status?.let { Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodySmall) }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = { export(null) }, enabled = !working, modifier = Modifier.weight(1f)) {
                            Text("Share PDF")
                        }
                        Button(onClick = {
                            choosingFile = true
                            status = null
                            try {
                                save.launch(fileName)
                            } catch (_: IllegalStateException) {
                                choosingFile = false
                                status = "Could not open the file picker. Try Share PDF instead."
                            } catch (_: android.content.ActivityNotFoundException) {
                                choosingFile = false
                                status = "Could not open the file picker. Try Share PDF instead."
                            }
                        }, enabled = !working, modifier = Modifier.weight(1f)) {
                            Text("Save PDF")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReportMetric(count: Int, label: String, modifier: Modifier) {
    Card(modifier.fillMaxHeight(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(count.toString(), style = MaterialTheme.typography.titleLarge)
            Text(label, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun ReportOption(label: String, checked: Boolean, enabled: Boolean, onChecked: (Boolean) -> Unit) {
    OutlinedCard(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().toggleable(checked, enabled = enabled, role = Role.Checkbox, onValueChange = onChecked)
            .padding(horizontal = 12.dp, vertical = 6.dp).heightIn(min = 44.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Checkbox(checked, onCheckedChange = null, enabled = enabled)
            Text(label, style = MaterialTheme.typography.titleSmall)
        }
    }
}

@Composable
private fun ReportNoteField(
    note: String,
    onChange: (String) -> Unit,
    enabled: Boolean,
    prompt: String,
    limit: Int = 2000,
    label: String = "Research note (optional)",
) {
    OutlinedTextField(note, { onChange(it.take(limit)) }, enabled = enabled,
        label = { Text(label) }, supportingText = { Text(prompt) },
        minLines = 2, maxLines = 5, modifier = Modifier.fillMaxWidth())
}

@Composable
private fun ScanPreviewCard(
    scan: ScanReportEvidence,
    number: Int,
    includeImages: Boolean,
    initiallyExpanded: Boolean,
) {
    val record = scan.record
    val best = scan.lead
    var expanded by rememberSaveable(record.translationId) { mutableStateOf(initiallyExpanded) }
    val context = LocalContext.current
    val catalogue by produceState<GlyphEnglishMeaningCatalogue?>(null, context, expanded) {
        if (expanded && best != null) value = withContext(Dispatchers.IO) {
            runCatching { GlyphEnglishMeaningCatalogue.fromAssetsOrNull(context) }.getOrNull()
        }
    }
    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                if (includeImages && !expanded) GlyphScanThumbnail(record.glyphImageBase64, side = 60.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Scan $number · ${reportScanDate(record)}", style = MaterialTheme.typography.labelMedium)
                    Text(scan.resultLabel, style = MaterialTheme.typography.titleMedium)
                    best?.let {
                        Text("${it.reading} · ${it.englishGloss}", style = MaterialTheme.typography.bodyMedium, maxLines = 2)
                    }
                    if (scan.regions.size > 1) {
                        Text("${scan.matchedCount} of ${scan.regions.size} regions with a reference",
                            style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            TextButton(onClick = { expanded = !expanded }) {
                Text(if (expanded) "Hide region results" else "View region results")
            }
            if (expanded) {
                val book = catalogue
                val numbered = scan.regions.mapNotNull { region -> region.crop?.let { region.number to it } }
                val original by produceState<Bitmap?>(null, record.glyphImageBase64, includeImages) {
                    value = if (includeImages && numbered.isNotEmpty()) withContext(Dispatchers.Default) {
                        GlyphScanPreviewCodec.decode(record.glyphImageBase64)
                    } else null
                }
                val cleaned by produceState<Bitmap?>(null, record.glyphWorkingPreviewBase64, includeImages) {
                    value = if (includeImages && numbered.isNotEmpty()) withContext(Dispatchers.Default) {
                        GlyphScanPreviewCodec.decode(record.glyphWorkingPreviewBase64)
                    } else null
                }
                if (includeImages) {
                    Text(if (numbered.isNotEmpty()) "Full scan" else "Saved scan image", style = MaterialTheme.typography.labelMedium)
                    val photo = original
                    if (photo != null) {
                        GlyphBoxPreview(photo, numbered.map { it.second }, numbered.map { it.first }, height = 160.dp)
                    } else {
                        GlyphScanThumbnail(record.glyphImageBase64, modifier = Modifier.fillMaxWidth().height(110.dp))
                    }
                    if (numbered.isEmpty()) Text("Region coordinates are unavailable for this scan.",
                        style = MaterialTheme.typography.bodySmall)
                }
                scan.regions.forEach { region ->
                    val candidate = region.candidate
                    val reference = candidate?.let { book?.referenceFor(it.twkmSign, it.referenceGraph) }
                    HorizontalDivider()
                    Text(if (region.damaged) "${region.label} · Damaged glyph" else region.label,
                        style = MaterialTheme.typography.titleSmall)
                    Text(candidate?.reportText(damaged = region.damaged) ?:
                        if (region.damaged) fragmentStatus(false) else "No match found in the saved results.",
                        style = MaterialTheme.typography.bodySmall)
                    if (reference != null) {
                        val label = if (reference.graph == candidate.referenceGraph) "Drawing ID" else "Catalogue example"
                        Text("$label ${reference.graph}", style = MaterialTheme.typography.labelMedium)
                    }
                    if (includeImages && (region.crop != null || reference != null)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val crop = region.crop
                            val image = cleaned ?: original
                            if (crop != null && image != null) {
                                val painter = remember(crop, image) {
                                    val (x, y, width, height) = crop.pixels(image.width, image.height)
                                    BitmapPainter(image.asImageBitmap(), IntOffset(x, y), IntSize(width, height))
                                }
                                val label = if (cleaned != null) "Cleaned crop" else "Scan crop"
                                Column(Modifier.weight(1f)) {
                                    Text(label, style = MaterialTheme.typography.labelMedium)
                                    Image(painter, "$label of region ${region.number}",
                                        modifier = Modifier.fillMaxWidth().height(110.dp), contentScale = ContentScale.Fit)
                                }
                            }
                            if (book != null && reference != null) Column(Modifier.weight(1f)) {
                                val label = if (reference.graph == candidate.referenceGraph) "Catalogue reference" else "Catalogue example"
                                Text(label, style = MaterialTheme.typography.labelMedium)
                                Surface(color = Color.White, shape = MaterialTheme.shapes.small) {
                                    ReferenceDrawing(reference.graph, "Drawing ${reference.graph}",
                                        Modifier.fillMaxWidth().height(110.dp).padding(4.dp)) { book.imageFor(reference) }
                                }
                            }
                        }
                    }
                }
                if (scan.outcome == ReportOutcome.UNMATCHED && record.glyphResultNote.isNotBlank()) {
                    Text(record.glyphResultNote, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
