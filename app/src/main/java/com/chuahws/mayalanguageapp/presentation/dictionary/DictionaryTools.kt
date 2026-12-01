package com.chuahws.mayalanguageapp.presentation.dictionary

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Search
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import com.chuahws.mayalanguageapp.presentation.components.ClearSearchButton
import com.chuahws.mayalanguageapp.presentation.components.EmptyStatePanel

internal const val CATALOGUE_URL = "https://classicmayan.org/portal/signcatalog"

internal fun ArchiveEntry.reading() = word?.reading ?: title
internal fun ArchiveEntry.meaning() = if (word != null) title else subtitle

internal fun copyDictionaryText(context: Context, label: String, text: String) {
    context.getSystemService(ClipboardManager::class.java)
        ?.setPrimaryClip(ClipData.newPlainText(label, text))
}

@Composable
internal fun DictionaryToolDialog(
    title: String,
    onClose: () -> Unit,
    confirm: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(title) },
        text = {
            Column(
                Modifier.fillMaxWidth().heightIn(max = 500.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                content = content,
            )
        },
        confirmButton = {
            if (confirm != null) confirm() else TextButton(onClick = onClose) { Text("Close") }
        },
        dismissButton = if (confirm != null) {
            { TextButton(onClick = onClose) { Text("Cancel") } }
        } else null,
    )
}

@Composable
internal fun CompareEntries(first: ArchiveEntry, second: ArchiveEntry, onClose: () -> Unit) {
    val uri = LocalUriHandler.current
    DictionaryToolDialog("Compare glyphs", onClose) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            listOf(first, second).forEach { entry ->
                key(entry.key) {
                    var drawing by remember(entry.key) { mutableIntStateOf(0) }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ArchiveDrawing(entry, drawing, 112, artworkPadding = 6)
                        Text(entry.reading(), style = MaterialTheme.typography.titleMedium)
                        Text(entry.meaning())
                        Text(entry.caption(drawing), style = MaterialTheme.typography.labelMedium)
                        TextButton(onClick = { uri.openUri(entry.drawingSource(drawing)?.sourceUrl ?: CATALOGUE_URL) }) {
                            Text("Source")
                        }
                        if (entry.count > 1) {
                            TextButton(onClick = { drawing = (drawing + 1) % entry.count }) {
                                Text("Another drawing")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ResearchNoteEditor(
    entry: ArchiveEntry,
    initial: ResearchNote,
    onSave: (ResearchNote) -> Unit,
    onClose: () -> Unit,
) {
    var note by rememberSaveable(entry.key) { mutableStateOf(initial.text) }
    var source by rememberSaveable(entry.key) { mutableStateOf(initial.source) }
    var confirmDelete by rememberSaveable(entry.key) { mutableStateOf(false) }
    var showPrompts by rememberSaveable(entry.key) { mutableStateOf(initial.text.isBlank()) }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete this note?") },
            text = { Text("The note and its citation will be removed from your notebook.") },
            confirmButton = { TextButton(onClick = { onSave(ResearchNote()) }) { Text("Delete note") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Keep note") } },
        )
    } else {
        DictionaryToolDialog("Research note", onClose, confirm = {
            Button(
                onClick = { onSave(ResearchNote(note.trim(), source.trim())) },
                enabled = note.isNotBlank() || source.isNotBlank(),
            ) { Text("Save note") }
        }) {
            Text(entry.reading(), style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(
                note, { note = it }, label = { Text("Your note") },
                minLines = 3, maxLines = 6, modifier = Modifier.fillMaxWidth(),
            )
            NoteWritingPrompts(showPrompts) { showPrompts = !showPrompts }
            OutlinedTextField(source, { source = it }, label = { Text("Source link or citation") },
                supportingText = { Text("Optional. Add an object ID, museum label, or photo link.") },
                modifier = Modifier.fillMaxWidth())
            if (initial.text.isNotBlank() || initial.source.isNotBlank()) {
                TextButton(onClick = { confirmDelete = true }) { Text("Delete note") }
            }
        }
    }
}

@Composable
private fun NoteWritingPrompts(expanded: Boolean, onToggle: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = colors.surfaceContainerLow,
        border = BorderStroke(1.dp, colors.outlineVariant),
    ) {
        Column {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .semantics { stateDescription = if (expanded) "Expanded" else "Collapsed" }
                    .clickable(role = Role.Button, onClick = onToggle)
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.EditNote, null, Modifier.size(20.dp), tint = colors.primary)
                Text("Writing prompts", Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                Icon(if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null, Modifier.size(20.dp))
            }
            if (expanded) Column(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("What can you see?", style = MaterialTheme.typography.labelLarge)
                    Text("Describe visible details, like two curls or a broken edge.",
                        style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("What do you want to check?", style = MaterialTheme.typography.labelLarge)
                    Text("Name a possible reading or a drawing to compare.",
                        style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
internal fun ResearchNotes(
    entries: Map<String, ArchiveEntry>,
    notes: Map<String, ResearchNote>,
    onEdit: (ArchiveEntry) -> Unit,
    onClose: () -> Unit,
) {
    DictionaryToolDialog("Research notes", onClose) {
        ResearchNotesContent(entries, notes, onEdit)
    }
}

@Composable
internal fun ResearchNotesContent(
    entries: Map<String, ArchiveEntry>,
    notes: Map<String, ResearchNote>,
    onEdit: (ArchiveEntry) -> Unit,
) {
    val context = LocalContext.current
    var query by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(query, { query = it }, label = { Text("Search notes") },
            leadingIcon = { Icon(Icons.Rounded.Search, null) },
            trailingIcon = { ClearSearchButton(query) { query = "" } },
            singleLine = true, modifier = Modifier.fillMaxWidth())
        val matches = notes.mapNotNull { (key, note) ->
            val entry = entries[key] ?: return@mapNotNull null
            if (listOf(entry.reading(), note.text, note.source).none { it.contains(query.trim(), true) }) {
                return@mapNotNull null
            }
            entry to note
        }
        if (matches.isEmpty()) {
            EmptyStatePanel(
                Icons.Rounded.EditNote,
                if (notes.isEmpty()) "No notes yet" else "No matching notes",
                if (notes.isEmpty()) "Open a dictionary entry and choose Write research note." else "Search for a reading, note, or source.",
                actionLabel = "Clear search", onAction = if (query.isNotBlank()) ({ query = "" }) else null,
            )
        }
        matches.forEach { (entry, note) ->
            OutlinedCard(
                Modifier.fillMaxWidth(), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(Modifier.width(58.dp)) { ArchiveDrawing(entry, 0, 54, artworkPadding = 4) }
                        Column(Modifier.weight(1f)) {
                            Text(entry.reading(), style = MaterialTheme.typography.titleMedium)
                            Text(entry.meaning(), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    if (note.text.isNotBlank()) Text(note.text)
                    if (note.source.isNotBlank()) Text(note.source, style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { onEdit(entry) }) { Text("Edit") }
                        TextButton(onClick = {
                            copyDictionaryText(context, "Research note", listOf(entry.reading(), entry.caption(0), note.text, note.source)
                                .filter { it.isNotBlank() }.joinToString("\n"))
                        }) { Text("Copy note") }
                    }
                }
            }
        }
    }
}

@Composable
internal fun StudyReview(entries: List<ArchiveEntry>, onClose: () -> Unit) {
    var queue by remember(entries) { mutableStateOf(entries) }
    var revealed by remember { mutableStateOf(false) }
    val attempts = remember(entries) { mutableStateMapOf<String, Int>() }
    val entry = queue.firstOrNull()
    DictionaryToolDialog("Review glyphs", onClose) {
        if (entry == null) {
            Text("Review complete")
        } else {
            Text("${queue.size} left", style = MaterialTheme.typography.labelMedium)
            ArchiveDrawing(entry, (attempts[entry.key] ?: 0) % entry.count, 176)
            if (revealed) {
                Text(entry.reading(), style = MaterialTheme.typography.headlineSmall)
                Text(entry.meaning())
                Row {
                    TextButton(onClick = {
                        attempts[entry.key] = (attempts[entry.key] ?: 0) + 1
                        queue = queue.drop(1) + queue.first()
                        revealed = false
                    }) { Text("Again") }
                    Button(onClick = { queue = queue.drop(1); revealed = false }) { Text("Got it") }
                }
            } else Button(onClick = { revealed = true }) { Text("Reveal reading") }
        }
    }
}
