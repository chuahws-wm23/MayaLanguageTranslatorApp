package com.chuahws.mayalanguageapp.presentation.translation

import com.chuahws.mayalanguageapp.integration.glyph.displayableReference
import androidx.compose.foundation.layout.*
import com.chuahws.mayalanguageapp.integration.glyph.GlyphReferenceDecision
import com.chuahws.mayalanguageapp.integration.glyph.referenceDecision
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.chuahws.mayalanguageapp.integration.glyph.GlyphEnglishMeaningCatalogue
import com.chuahws.mayalanguageapp.integration.glyph.GlyphEnglishMatch

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import com.chuahws.mayalanguageapp.presentation.components.ReferenceDrawing
import com.chuahws.mayalanguageapp.presentation.components.fragmentStatus

/** Exact drawing equality is not a verified historical identification. */
@Composable
internal fun GlyphReferenceResults(matches: List<GlyphEnglishMatch>, photoHints: List<String> = emptyList(), onOpenDictionary: (() -> Unit)? = null, onTryAnother: (() -> Unit)? = null,
    photo: Bitmap? = null,
    photoDescription: String = "Uploaded scan image",
    onOpenSign: ((Int, String) -> Unit)? = null,
    onAdjustCrop: (() -> Unit)? = null,
    damaged: Boolean = false,
    onSetDamage: ((Boolean) -> Unit)? = null,
) {
    val context=LocalContext.current
    val catalogue=remember(context) { GlyphEnglishMeaningCatalogue.fromAssetsOrNull(context) }
    val decision = matches.referenceDecision()
    val eligible = listOfNotNull(matches.displayableReference())
    val exact=eligible.filter { it.identicalNormalizedDrawing }.singleOrNull()
    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(12.dp)) {
        when {
            damaged -> {
                Text(fragmentStatus(eligible.isNotEmpty()), style = MaterialTheme.typography.headlineSmall)
                val possible = eligible.firstOrNull()
                if (catalogue != null && possible != null) {
                    if (photo != null) ReferenceComparison(photo, photoDescription, catalogue, possible, "Your fragment")
                    EnglishMeaningMatchRow(catalogue, possible, showArtwork = photo == null, showSimilarity = false)
                }
            }
            matches.isEmpty() -> {
                Text("No readable glyph found",style=MaterialTheme.typography.headlineSmall)
                Text(if (onAdjustCrop == null) "Try a clearer photo of one complete glyph."
                    else "Check that the box contains one complete glyph before you rescan.")
                Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.large) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Photo tips", style = MaterialTheme.typography.titleMedium)
                        photoHints.ifEmpty { listOf(
                            "Use soft, even light and keep the camera steady.",
                            "Include the whole glyph, with a little space around it.",
                        ) }.distinct().take(3).forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
                    }
                }
            }
            eligible.isEmpty() -> {
                Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.large) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("No match found", style = MaterialTheme.typography.titleLarge)
                        val reason = when (decision) {
                            GlyphReferenceDecision.CATALOGUE_CONFLICT -> "The catalogue uses this drawing for more than one sign."
                            GlyphReferenceDecision.AMBIGUOUS -> "Several references look too similar to suggest one reliably."
                            GlyphReferenceDecision.STROKES_DIFFER -> "The outline and strokes differ from the nearest drawing."
                            GlyphReferenceDecision.SYLLABLE_REFERENCE -> "A syllable drawing is closer. Browse Syllables in the dictionary."
                            else -> "No reference exceeded 85% visual similarity."
                        }
                        Text(reason, style = MaterialTheme.typography.bodyMedium)
                        photoHints.firstOrNull()?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                    }
                }
            }
            exact!=null -> {
                Text("Reference drawing matched",style=MaterialTheme.typography.headlineSmall)
                Text("Same reference drawing. Meaning depends on context.",
                    style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
                if (catalogue != null) {
                    if (photo != null) ReferenceComparison(photo, photoDescription, catalogue, exact)
                    EnglishMeaningMatchRow(catalogue, exact, showArtwork = photo == null)
                }
            }
            else -> {
                Surface(color=MaterialTheme.colorScheme.tertiaryContainer,shape=MaterialTheme.shapes.large) {
                    Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                        Text("Closest reference found",style=MaterialTheme.typography.titleLarge)
                        Text("Visual match, not a confirmed reading.",
                            style=MaterialTheme.typography.bodyMedium)
                    }
                }
                Text("Nearest reference",style=MaterialTheme.typography.titleLarge)
                if(catalogue!=null)eligible.take(MAX_CLOSEST_REFERENCES).forEachIndexed { rank,match ->
                    if (photo != null) ReferenceComparison(photo, photoDescription, catalogue, match)
                    EnglishMeaningMatchRow(catalogue, match, rank + 1, showArtwork = photo == null)
                }
            }
        }
        DamageMarkAction(damaged, onSetDamage)
        if (eligible.isEmpty()) ScanRecoveryActions(onTryAnother, onOpenDictionary, onAdjustCrop)
        eligible.firstOrNull()?.reference?.let { reference ->
            if (onOpenSign != null) {
                OutlinedButton(onClick = { onOpenSign(reference.twkmSign, reference.graph) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Open reference in dictionary")
                }
            }
        }
    }
}

@Composable
private fun ReferenceComparison(photo: Bitmap, photoDescription: String, catalogue: GlyphEnglishMeaningCatalogue,
    match: GlyphEnglishMatch, scanLabel: String = "Your scan") {
    val reference = match.reference
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(scanLabel, style = MaterialTheme.typography.labelLarge)
            Surface(shape = MaterialTheme.shapes.medium, color = Color.White) {
                Image(photo.asImageBitmap(), photoDescription,
                    Modifier.fillMaxWidth().height(124.dp).padding(8.dp), contentScale = ContentScale.Fit)
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("TWKM #${reference.twkmSign}", style = MaterialTheme.typography.labelLarge)
            Surface(shape = MaterialTheme.shapes.medium, color = Color.White) {
                ReferenceDrawing(reference.graph, "Reference drawing for ${reference.reading}",
                    Modifier.fillMaxWidth().height(124.dp).padding(8.dp)) { catalogue.imageFor(reference) }
            }
        }
    }
}

@Composable
internal fun ScanRecoveryActions(
    onTryAnother: (() -> Unit)?,
    onOpenDictionary: (() -> Unit)?,
    onAdjustCrop: (() -> Unit)? = null,
) {
    if (onAdjustCrop != null) {
        Button(onClick = onAdjustCrop, modifier = Modifier.fillMaxWidth()) { Text("Adjust crop and rescan") }
    }
    if (onOpenDictionary != null) {
        OutlinedButton(onClick = onOpenDictionary, modifier = Modifier.fillMaxWidth()) { Text("Browse dictionary references") }
    }
    if (onTryAnother != null) {
        if (onAdjustCrop == null) {
            Button(onClick = onTryAnother, modifier = Modifier.fillMaxWidth()) { Text("Try another photo") }
        } else {
            TextButton(onClick = onTryAnother, modifier = Modifier.fillMaxWidth()) { Text("Try another photo") }
        }
    }
}

@Composable
internal fun DamageMarkAction(damaged: Boolean, onSetDamage: ((Boolean) -> Unit)?) {
    if (damaged) {
        AssistChip(onClick = { onSetDamage?.invoke(false) }, enabled = onSetDamage != null,
            label = { Text("Damaged glyph · Remove label") })
    } else if (onSetDamage != null) {
        TextButton(onClick = { onSetDamage(true) }) { Text("Mark as damaged") }
    }
}
