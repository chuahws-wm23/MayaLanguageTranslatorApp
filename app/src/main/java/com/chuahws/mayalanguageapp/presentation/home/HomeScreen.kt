package com.chuahws.mayalanguageapp.presentation.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Feedback
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.chuahws.mayalanguageapp.R
import com.chuahws.mayalanguageapp.domain.model.TranslationRecord
import com.chuahws.mayalanguageapp.domain.service.GlyphDisplayPolicy
import com.chuahws.mayalanguageapp.presentation.components.AccentIcon
import com.chuahws.mayalanguageapp.presentation.components.AppGradientBackground
import com.chuahws.mayalanguageapp.presentation.components.GlyphScanThumbnail
import com.chuahws.mayalanguageapp.presentation.components.SectionLabel

@Composable
fun HomeScreen(
    displayName: String,
    onImageTranslation: () -> Unit,
    onSaved: () -> Unit,
    onHistory: () -> Unit,
    onAnalytics: () -> Unit,
    onFeedback: () -> Unit,
    onDictionary: () -> Unit,
    onProfile: () -> Unit,
    recentScans: List<TranslationRecord> = emptyList(),
    onNotes: (() -> Unit)? = null,
    onReports: (() -> Unit)? = null,
    onOpenRecentScan: (TranslationRecord) -> Unit = { onHistory() },
    onCommunity: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    AppGradientBackground {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, top = 16.dp, end = 20.dp, bottom = 30.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (displayName.isNotBlank()) item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Welcome, $displayName", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    IconButton(onClick = onProfile) { Icon(Icons.Rounded.Person, "Open profile", tint = colors.primary) }
                }
            }
            item { ScanHero(onImageTranslation) }
            item {
                WorkspaceLink("Glyph dictionary", "Look up signs by meaning, reading or shape",
                    Icons.AutoMirrored.Rounded.MenuBook, onDictionary)
            }
            item { SectionLabel("Research") }
            if (onCommunity != null) item {
                WorkspaceLink("Community Q&A", "Ask about a glyph or reply to a question", Icons.Rounded.Forum, onCommunity)
            }
            if (onNotes != null) item {
                WorkspaceLink("Research notes", "Record observations and sources", Icons.Rounded.EditNote, onNotes)
            }
            if (onReports != null) item {
                WorkspaceLink("Reports", "Select scans or export your activity as a PDF", Icons.Rounded.Description, onReports)
            }
            item {
                WorkspaceLink("Favourites", "Revisit saved glyphs and words", Icons.Rounded.Bookmark, onSaved)
            }
            if (recentScans.isNotEmpty()) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SectionLabel("Recent scans", modifier = Modifier.weight(1f))
                        TextButton(onClick = onHistory) { Text("View history") }
                    }
                }
                items(recentScans, key = { it.translationId }) { scan ->
                    val best = GlyphDisplayPolicy.visible(scan.glyphCandidates).firstOrNull()
                    OutlinedCard(onClick = { onOpenRecentScan(scan) },
                        border = BorderStroke(1.dp, colors.outlineVariant),
                        colors = CardDefaults.outlinedCardColors(containerColor = colors.surface),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            GlyphScanThumbnail(scan.glyphImageBase64, side = 52.dp)
                            Column(Modifier.weight(1f)) {
                                Text(best?.reading ?: "No match found", style = MaterialTheme.typography.titleMedium)
                                if (best != null) Text("TWKM #${best.twkmSign} · Visual suggestion",
                                    style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                            }
                            Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, tint = colors.primary)
                        }
                    }
                }
            } else item {
                WorkspaceLink("History", "Find your scans and their results", Icons.Rounded.History, onHistory)
            }
            item {
                WorkspaceLink("My activity", "See a summary of your lookups", Icons.Rounded.Analytics, onAnalytics)
            }
            item {
                WorkspaceLink("Feedback", "Tell us what would make the app easier to use", Icons.Rounded.Feedback, onFeedback)
            }
        }
    }
}

@Composable
private fun ScanHero(onClick: () -> Unit) {
    val field = Color(0xFF184337)
    val paper = Color(0xFFF6F1DF)
    val jade = Color(0xFFB7D8C4)
    Surface(Modifier.fillMaxWidth(), color = field, shape = MaterialTheme.shapes.extraLarge) {
        BoxWithConstraints {
            val compact = maxWidth < 300.dp
            Image(
                painterResource(R.drawable.obsidian_ajaw_art), contentDescription = null,
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 10.dp, bottom = 12.dp).size(152.dp),
                alpha = .23f, colorFilter = ColorFilter.tint(jade),
            )
            Column(
                Modifier.fillMaxWidth().padding(if (compact) 16.dp else 22.dp),
                verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 12.dp),
            ) {
                Box(Modifier.width(35.dp).height(3.dp).background(Color(0xFFDBB17C)))
                Text(
                    if (compact) "Explore Maya glyphs" else "Explore\nMaya glyphs",
                    Modifier.semantics { heading() }, color = paper,
                    style = if (compact) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.displaySmall,
                )
                Text(
                    "Compare a photo with Classic Maya reference drawings.", color = paper,
                    modifier = Modifier.widthIn(max = 230.dp),
                    style = if (compact) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium,
                )
                Button(
                    onClick = onClick, colors = ButtonDefaults.buttonColors(containerColor = paper, contentColor = field),
                    shape = MaterialTheme.shapes.small, modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Icon(Icons.Rounded.CameraAlt, null, Modifier.size(19.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Scan a glyph")
                }
            }
        }
    }
}

@Composable
private fun WorkspaceLink(title: String, description: String, icon: ImageVector, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    OutlinedCard(
        modifier = Modifier.fillMaxWidth(), onClick = onClick,
        border = BorderStroke(1.dp, colors.outlineVariant),
        colors = CardDefaults.outlinedCardColors(containerColor = colors.surface),
    ) {
        Row(Modifier.fillMaxWidth().padding(13.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            AccentIcon(icon, colors.primary)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(description, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
            Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, Modifier.size(20.dp), tint = colors.primary)
        }
    }
}
