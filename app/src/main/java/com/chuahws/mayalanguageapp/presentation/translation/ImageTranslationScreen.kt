package com.chuahws.mayalanguageapp.presentation.translation

import com.chuahws.mayalanguageapp.integration.glyph.displayableReference
import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import com.chuahws.mayalanguageapp.R
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import com.chuahws.mayalanguageapp.domain.model.DictionaryEntry
import com.chuahws.mayalanguageapp.domain.model.InputType
import com.chuahws.mayalanguageapp.domain.model.GlyphScanCapture
import com.chuahws.mayalanguageapp.domain.model.GlyphScanCandidate
import com.chuahws.mayalanguageapp.domain.model.GlyphScanRecords
import com.chuahws.mayalanguageapp.presentation.components.fragmentStatus
import com.chuahws.mayalanguageapp.domain.model.TranslationRecord
import com.chuahws.mayalanguageapp.integration.glyph.GlyphScanPreviewCodec
import com.chuahws.mayalanguageapp.integration.glyph.GlyphCrop
import com.chuahws.mayalanguageapp.presentation.components.AppGradientBackground
import com.chuahws.mayalanguageapp.presentation.components.ScreenIntro
import com.chuahws.mayalanguageapp.presentation.components.TranslationResultCard

/** Photo entry point: new images use glyph recognition, not Latin-script OCR. */
@Composable
internal fun ImageTranslationScreen(
    viewModel: TranslationViewModel,
    onSaveEntry: (DictionaryEntry) -> Unit,
    replay: TranslationReplay? = null,
    onRecordGlyphScan: (GlyphScanCapture, (TranslationRecord?) -> Unit) -> Unit = { _, _ -> },
    onToggleGlyphFavorite: (TranslationRecord) -> Unit = {},
    onSetGlyphRegionDamage: ((TranslationRecord, Int, Boolean, (TranslationRecord?) -> Unit) -> Unit)? = null,
    savedGlyphIds: Set<String> = emptySet(),
    onOpenHistory: () -> Unit = {},
    onOpenFavourites: () -> Unit = {},
    onOpenDictionary: (() -> Unit)? = null,
    onOpenSign: ((Int, String) -> Unit)? = null,
    glyphModel: GlyphRecognitionViewModel = viewModel(key = "glyph-photo-v1"),
) {
    var legacy by remember(replay?.requestId) { mutableStateOf(replay != null) }
    if (legacy && replay != null) {
        LegacyPhotoReplay(viewModel, onSaveEntry, replay, onScanGlyph = { legacy = false })
        return
    }
    GlyphPhotoScreen(
        onRecordGlyphScan = onRecordGlyphScan,
        onToggleGlyphFavorite = onToggleGlyphFavorite,
        onSetGlyphRegionDamage = onSetGlyphRegionDamage,
        savedGlyphIds = savedGlyphIds,
        onOpenHistory = onOpenHistory,
        onOpenFavourites = onOpenFavourites,
        onOpenDictionary = onOpenDictionary,
        onOpenSign = onOpenSign,
        glyphModel = glyphModel,
    )
}

@Composable
internal fun GlyphPhotoScreen(
    onRecordGlyphScan: (GlyphScanCapture, (TranslationRecord?) -> Unit) -> Unit,
    onToggleGlyphFavorite: (TranslationRecord) -> Unit,
    savedGlyphIds: Set<String>,
    onOpenHistory: () -> Unit,
    onOpenFavourites: () -> Unit,
    glyphModel: GlyphRecognitionViewModel = viewModel(key = "glyph-photo-v1"),
    onSetGlyphRegionDamage: ((TranslationRecord, Int, Boolean, (TranslationRecord?) -> Unit) -> Unit)? = null,
    onOpenDictionary: (() -> Unit)? = null,
    onOpenSign: ((Int, String) -> Unit)? = null,
) {
    val context=LocalContext.current
    val state by glyphModel.state.collectAsStateWithLifecycle()
    val mode=state.activeMode
    var selectedRegion by rememberSaveable(state.resultRevision) { mutableIntStateOf(0) }
    var editingCrop by rememberSaveable(state.resultRevision) { mutableStateOf(false) }
    var showCamera by remember { mutableStateOf(false) }
    var permissionMessage by remember { mutableStateOf<String?>(null) }
    val hasCamera=remember(context) { context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY) }
    val scroll=rememberScrollState()
    val gallery=rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if(uri!=null) { permissionMessage=null;glyphModel.load(uri) }
    }
    val permission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if(granted)showCamera=true else permissionMessage="Camera permission was denied. You can still choose a photo."
    }
    BackHandler(enabled=showCamera) { showCamera=false }
    if(showCamera) {
        CameraCaptureScreen(onCancel={showCamera=false},
            onImageCaptured={ uri -> showCamera=false;glyphModel.load(uri,ownedCapture=true) },
            onError={ message -> showCamera=false;permissionMessage=message })
        return
    }
    val adjustCrop: (() -> Unit)? = if (state.bitmap != null && !state.busy) {
        { editingCrop = true }
    } else null
    if (editingCrop) state.bitmap?.let { image ->
        val initialCrop = state.multiple.getOrNull(selectedRegion)?.region?.crop
            ?: state.scanBoxes.firstOrNull() ?: GlyphCrop()
        GlyphCropDialog(image, initialCrop, onDismiss = { editingCrop = false }, onRescan = { crop ->
            editingCrop = false
            glyphModel.rescanRegion(crop)
        })
    }
    var savingDamage by remember(state.resultRevision) { mutableStateOf(false) }
    val savedScan = state.savedScan
    val damagedRegions = savedScan?.glyphDamagedRegions.orEmpty()
    val setDamage: ((Int, Boolean) -> Unit)? = if (onSetGlyphRegionDamage != null && savedScan != null && !savingDamage) {
        { number, damaged ->
            savingDamage = true
            val revision = state.resultRevision
            onSetGlyphRegionDamage(savedScan, number, damaged) { updated ->
                savingDamage = false
                glyphModel.updateHistoryStatus(revision, updated ?: savedScan,
                    error = if (updated == null) "Couldn’t save the damage label. Try again." else null)
            }
        }
    } else null
    val completed=!state.busy && state.bitmap!=null && state.resultRevision > 0 &&
        ((mode=="single" && state.referenceMatches!=null) || mode=="multiple")
    LaunchedEffect(completed,state.resultRevision) {
        if(!completed || glyphModel.recordedResultRevision==state.resultRevision)return@LaunchedEffect
        val image=state.bitmap ?: return@LaunchedEffect
        val request=state.resultRevision
        try {
            val capture=withContext(Dispatchers.Default) {
                val candidates=if(mode=="multiple")state.multiple.take(64).flatMap { region ->
                    listOfNotNull(region.englishMatches.displayableReference()).map { it to region.number }
                } else listOfNotNull(state.referenceMatches.orEmpty().displayableReference()).map { it to 0 }
                GlyphScanCapture(previewBase64=GlyphScanPreviewCodec.encode(image,GlyphCrop()),
                    candidates=candidates.map { (match,number) -> GlyphScanCandidate(
                        twkmSign=match.reference.twkmSign,reading=match.reference.reading,
                        englishGloss=match.reference.english,visualOverlap=match.visualOverlap.toDouble(),
                        scholarlyLevel=match.reference.scholarlyLevel,regionIndex=number,
                        referenceGraph=match.reference.graph, matchedReferenceDrawing=match.identicalNormalizedDrawing) },
                    scanKind=if(mode=="multiple")"BLOCKS" else "WORD_SIGN",
                    regionCount=state.multiple.size.coerceIn(1, 64),
                    regions=state.scanBoxes.take(64).mapIndexed { index, crop -> crop.scanRegion(index + 1) },
                    workingPreviewBase64=state.workingPreviewBase64,
                    resultNote=if(candidates.isEmpty()) state.message ?: state.referenceHints.joinToString(" ") else "")
            }
            if(request==glyphModel.state.value.resultRevision && !glyphModel.state.value.busy) {
                glyphModel.recordedResultRevision=request
                onRecordGlyphScan(capture) { record ->
                    glyphModel.updateHistoryStatus(
                        request, record,
                        error = if (record == null) "The result is ready, but it could not be saved to history." else null,
                    )
                }
            }
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            glyphModel.updateHistoryStatus(request, error = "The photo preview could not be saved to history.")
        }
    }
    AppGradientBackground {
        Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(20.dp),
            verticalArrangement=Arrangement.spacedBy(16.dp)) {
            ScreenIntro(
                title = "Discover a glyph",
                description = when {
                    state.busy && state.bitmap == null -> "Opening your photo."
                    state.busy -> "Comparing the image with catalogue drawings."
                    state.bitmap == null -> "Choose a photo or take one in even light."
                    state.referenceMatches != null || state.multiple.isNotEmpty() -> "Review the boxed area and its results below."
                    else -> "Your photo is ready. Scan it to find and compare glyphs."
                },
            )
            Card(Modifier.fillMaxWidth(),shape=MaterialTheme.shapes.extraLarge,
                colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(14.dp)) {
                    if (state.bitmap == null) ScannerPlaceholder()
                    state.bitmap?.let { image ->
                        if (mode == "multiple" && state.multiple.isNotEmpty()) {
                            GlyphRegionOverlay(image,state.multiple,selectedRegion) { selectedRegion=it }
                            if(!state.busy && state.multiple.isNotEmpty())Text(
                                "Tap a box to select its result below.",style=MaterialTheme.typography.bodySmall,
                                color=MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        else if (state.scanBoxes.isNotEmpty()) GlyphScanBoxes(image, state.scanBoxes)
                        else Image(image.asImageBitmap(),contentDescription="Selected glyph photo",
                            modifier=Modifier.fillMaxWidth().height(240.dp),contentScale=ContentScale.Fit)
                    }
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick={gallery.launch("image/*")},enabled=!state.busy,
                            contentPadding = PaddingValues(horizontal = 7.dp, vertical = 8.dp),
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.weight(1f).fillMaxHeight().heightIn(min = 48.dp),
                        ) {
                            Icon(Icons.Rounded.PhotoLibrary, null, Modifier.size(17.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (state.bitmap == null) "Gallery" else "Change", maxLines = 1)
                        }
                        OutlinedButton(onClick={
                            if(ContextCompat.checkSelfPermission(context,Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED)
                                showCamera=true else permission.launch(Manifest.permission.CAMERA)
                        }, enabled = hasCamera && !state.busy,
                            contentPadding = PaddingValues(horizontal = 7.dp, vertical = 8.dp),
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.weight(1f).fillMaxHeight().heightIn(min = 48.dp),
                        ) {
                            Icon(Icons.Rounded.CameraAlt, null, Modifier.size(17.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Camera", maxLines = 1)
                        }
                    }
                    if(state.bitmap!=null) {
                        Button(
                            onClick = glyphModel::scanPicture,
                            enabled = !state.busy,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                            shape = MaterialTheme.shapes.small,
                        ) { Text("Scan picture") }
                    }
                }
            }
            if (state.bitmap == null && onOpenDictionary != null && !state.busy) {
                TextButton(onClick = onOpenDictionary) { Text("Browse the dictionary instead") }
            }
            if(state.busy) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                val progress = state.multipleProgress ?: if (state.bitmap == null) "Loading photo…" else "Comparing your photo…"
                Text(progress, style = MaterialTheme.typography.bodyMedium)
            }
            val panelTooLarge = state.message == GLYPH_PANEL_LIMIT_MESSAGE
            (if (panelTooLarge) state.message else permissionMessage ?: state.message)?.let {
                Surface(color=MaterialTheme.colorScheme.errorContainer,shape=MaterialTheme.shapes.large) {
                    Text(it,Modifier.padding(16.dp),color=MaterialTheme.colorScheme.onErrorContainer)
                }
            }
            if (panelTooLarge) {
                Button(onClick = { gallery.launch("image/*") }, modifier = Modifier.fillMaxWidth()) {
                    Text("Choose another photo")
                }
            } else if (!state.busy && state.message != null && state.referenceMatches == null && state.multiple.isEmpty()) {
                if (1 in damagedRegions) Text(fragmentStatus(false), style = MaterialTheme.typography.titleMedium)
                ScanRecoveryActions({ gallery.launch("image/*") }, onOpenDictionary, adjustCrop, 1 in damagedRegions)
                DamageMarkAction(1 in damagedRegions, setDamage?.let { change -> { change(1, it) } })
            }
            if(!state.busy && mode=="single")state.referenceMatches?.let { GlyphReferenceResults(it, photoHints = state.referenceHints, onOpenDictionary = onOpenDictionary, onTryAnother = { gallery.launch("image/*") }, photo = state.referenceComparisonImage ?: state.bitmap,
                photoDescription = if (state.scanBoxes.size == 1) "Boxed glyph area"
                    else if (state.referenceComparisonImage != null) "Glyph area with caption excluded"
                    else "Uploaded scan image", onOpenSign = onOpenSign, onAdjustCrop = adjustCrop,
                damaged = 1 in damagedRegions, onSetDamage = setDamage?.let { change -> { change(1, it) } }) }
            if(!state.busy && mode=="multiple" && state.multiple.isNotEmpty())state.bitmap?.let {
                MultiGlyphResultsPanel(bitmap=it,results=state.multiple,showOverview=false,
                    selectedIndex=selectedRegion,onRegionSelected={ selectedRegion=it },
                    onTryAnother = { gallery.launch("image/*") }, onOpenDictionary = onOpenDictionary, onOpenSign = onOpenSign,
                    onAdjustCrop = adjustCrop, damagedRegions = damagedRegions, onSetDamage = setDamage)
            }
            state.saveError?.let { Text(it,color=MaterialTheme.colorScheme.error) }
            state.savedScan?.let { record ->
                val favorite=GlyphScanRecords.favoriteId(record.userId,record.translationId) in savedGlyphIds
                Card(Modifier.fillMaxWidth(),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.secondaryContainer)) {
                    Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                        Text("Saved to history",style=MaterialTheme.typography.titleMedium)
                        TextButton(onClick={onToggleGlyphFavorite(record)}, enabled = !savingDamage) { Text(if(favorite)"Remove favourite" else "Add to favourites") }
                        TextButton(onClick = onOpenHistory) { Text("View history") }
                        TextButton(onClick = onOpenFavourites) { Text("View favourites") }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun ScannerPlaceholder() {
    val colors = MaterialTheme.colorScheme
    Surface(
        Modifier.fillMaxWidth(), color = colors.surfaceContainerLow,
        shape = MaterialTheme.shapes.medium, border = BorderStroke(1.dp, colors.outlineVariant),
    ) {
        Column(Modifier.fillMaxWidth().padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(118.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.matchParentSize()) {
                    val length = 16.dp.toPx()
                    val line = 2.dp.toPx()
                    for (x in listOf(0f, size.width)) for (y in listOf(0f, size.height)) {
                        val dx = if (x == 0f) length else -length
                        val dy = if (y == 0f) length else -length
                        drawLine(colors.primary, Offset(x, y), Offset(x + dx, y), line)
                        drawLine(colors.primary, Offset(x, y), Offset(x, y + dy), line)
                    }
                }
                Image(painterResource(R.drawable.obsidian_ajaw_art), null, Modifier.size(86.dp),
                    colorFilter = ColorFilter.tint(colors.onSurfaceVariant), alpha = .72f)
            }
            Text("Keep the complete glyph in frame", style = MaterialTheme.typography.labelLarge,
                color = colors.onSurfaceVariant)
        }
    }
}

@Composable
private fun LegacyPhotoReplay(
    viewModel: TranslationViewModel,
    onSaveEntry: (DictionaryEntry) -> Unit,
    replay: TranslationReplay,
    onScanGlyph: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(replay.requestId) {
        viewModel.replayStoredTranslation(replay.sourceText, replay.direction, InputType.IMAGE)
    }
    AppGradientBackground {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("Text from an older photo scan", style = MaterialTheme.typography.titleLarge)
            Text("This History item contains recognised text, not a glyph image. New photos use glyph recognition.")
            Text(replay.sourceText)
            Button(onClick = onScanGlyph, modifier = Modifier.fillMaxWidth()) { Text("Scan a Maya glyph instead") }
            if (state.loading) CircularProgressIndicator()
            state.message?.let { Text(it) }
            state.advice?.let { Text(it) }
            TranslationResultCard(
                output = state.output, entry = state.matchedEntry, alternatives = state.alternativeEntries,
                outputLanguageTag = if (state.direction == com.chuahws.mayalanguageapp.domain.model.TranslationDirection.MAYA_TO_ENGLISH) "en-US" else "yua",
                onSave = state.matchedEntry?.let { entry -> { onSaveEntry(entry) } },
                onSaveAlternative = onSaveEntry,
                approximate = state.approximate,
                needsReview = state.needsReview,
            )
        }
    }
}
