package com.chuahws.mayalanguageapp.presentation.translation

import com.chuahws.mayalanguageapp.integration.glyph.displayableReference
import androidx.compose.ui.geometry.Offset
import com.chuahws.mayalanguageapp.presentation.profile.ProfileScreen
import com.chuahws.mayalanguageapp.domain.model.UserProfile
import android.graphics.Matrix
import android.app.Application
import android.graphics.Canvas
import android.graphics.Rect
import android.graphics.Bitmap
import android.graphics.Color
import androidx.core.content.FileProvider
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.unit.dp
import com.chuahws.mayalanguageapp.presentation.dictionary.GlyphDictionaryHubScreen
import com.chuahws.mayalanguageapp.presentation.home.HomeScreen
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.chuahws.mayalanguageapp.presentation.history.HistoryScreen
import com.chuahws.mayalanguageapp.domain.model.TranslationRecord
import com.chuahws.mayalanguageapp.domain.model.GlyphScanCandidate
import com.chuahws.mayalanguageapp.domain.model.GlyphScanCapture
import com.chuahws.mayalanguageapp.domain.model.GlyphScanRecords
import com.chuahws.mayalanguageapp.integration.glyph.*
import com.chuahws.mayalanguageapp.presentation.theme.MayaTranslateTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.json.JSONObject
import org.json.JSONArray
import java.io.File

/** Reference-only runtime smoke tests. These do NOT measure novel-photo accuracy. */
@RunWith(AndroidJUnit4::class)
class GlyphReferenceWorkflowTest {
    @get:Rule val compose = createComposeRule()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun savedScanReportExportsReadablePaginatedPdf() {
        val scan = TranslationRecord(
            glyphScanRecord = true,
            glyphScanKind = "BLOCKS",
            glyphRegionCount = 28,
            glyphCandidates = listOf(GlyphScanCandidate(
                twkmSign = 32, reading = "K'UH", englishGloss = "god",
                visualOverlap = .96, regionIndex = 2,
            )),
        )
        val file = java.io.File.createTempFile("scan-report-", ".pdf", context.cacheDir)
        try {
            file.outputStream().use {
                com.chuahws.mayalanguageapp.presentation.history.writeScanReport(context, scan, "Museum reference", it)
            }
            android.os.ParcelFileDescriptor.open(file, android.os.ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
                android.graphics.pdf.PdfRenderer(descriptor).use { pdf ->
                    check(pdf.pageCount > 1)
                    pdf.openPage(0).use { page ->
                        val image = android.graphics.Bitmap.createBitmap(page.width, page.height, android.graphics.Bitmap.Config.ARGB_8888)
                        try {
                            page.render(image, null, null, android.graphics.pdf.PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            check(image.width == 595)
                        } finally {
                            image.recycle()
                        }
                    }
                }
            }
        } finally {
            file.delete()
        }
    }

    @Test fun captionCropPreservesFireGlyphAndRejectsAnotherFullSizeSign() {
        val words = requireNotNull(GlyphEnglishMeaningCatalogue.fromAssetsOrNull(context))
        val sounds = requireNotNull(GlyphVisualCatalogue.fromAssetsOrNull(context))
        val reference = words.references.first { it.graph == "122hp" }
        val artwork = words.imageFor(reference)
        val labelled = android.graphics.Bitmap.createBitmap(180, 125, android.graphics.Bitmap.Config.ARGB_8888)
        val cropper = com.chuahws.mayalanguageapp.integration.glyph.GlyphCaptionCrop
        try {
            val canvas = android.graphics.Canvas(labelled)
            canvas.drawColor(android.graphics.Color.WHITE)
            canvas.drawBitmap(artwork, 58f, 8f, null)
            check(cropper.find(labelled) == null)
            val paint = android.graphics.Paint().apply { color = android.graphics.Color.BLACK; textSize = 10f }
            canvas.drawText("fire", 81f, 88f, paint)
            canvas.drawText("sample catalogue caption", 28f, 115f, paint)
            val crop = requireNotNull(cropper.find(labelled))
            val box = requireNotNull(GlyphArtworkBounds.find(labelled))
            assertTrue(box.left > 0f && box.right < 1f && box.bottom < .72f)
            val (x, y, width, height) = crop.pixels(labelled.width, labelled.height)
            val isolated = android.graphics.Bitmap.createBitmap(labelled, x, y, width, height)
            try {
                val best = words.search(isolated, sounds, 5).first()
                check(best.reference.twkmSign == 122 && best.visualOverlap > .85f)
            } finally {
                isolated.recycle()
            }
            canvas.drawColor(android.graphics.Color.WHITE)
            canvas.drawBitmap(artwork, 58f, 1f, null)
            canvas.drawBitmap(artwork, 58f, 62f, null)
            check(cropper.find(labelled) == null)
        } finally {
            artwork.recycle()
            labelled.recycle()
        }
    }

    @Test fun similarityFilterHidesCandidatesAtOrBelow85AndShowsPercentageAboveIt() {
        val catalogue = requireNotNull(GlyphEnglishMeaningCatalogue.fromAssetsOrNull(context))
        val ref = catalogue.references.first()
        val alternative = catalogue.references.first { it.twkmSign != ref.twkmSign }
        val runnerUp = mutableStateOf(.80f)
        val score = mutableStateOf(.84f)
        val strokeAgreement = mutableStateOf(.96f)
        var dictionaryOpened = false
        var retryRequested = false
        compose.setContent { MayaTranslateTheme {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                GlyphReferenceResults(listOf(GlyphEnglishMatch(ref, score.value, strokeAgreement = strokeAgreement.value), GlyphEnglishMatch(alternative, runnerUp.value)), onOpenDictionary = { dictionaryOpened = true }, onTryAnother = { retryRequested = true })
            }
        } }
        listOf(.84f, .85f).forEach { value ->
            compose.runOnIdle { score.value = value }
            compose.onNodeWithText("No match found").assertExists()
            compose.onAllNodes(numericSimilarity).assertCountEquals(0)
            compose.onAllNodesWithContentDescription("Reference drawing for ${ref.reading}").assertCountEquals(0)
        }
        compose.onNodeWithText("Try another photo").performScrollTo().performClick()
        compose.onNodeWithText("Browse dictionary references").performScrollTo().performClick()
        compose.runOnIdle {
            check(dictionaryOpened && retryRequested)
            score.value = .95f
        }
        compose.onNodeWithText("Browse dictionary references").assertDoesNotExist()
        compose.onNodeWithText("Try another photo").assertDoesNotExist()
        compose.onNodeWithText("Visual similarity 95.00%").assertExists()
        compose.onAllNodes(numericSimilarity).assertCountEquals(1)
        compose.waitUntil(20_000) {
            compose.onAllNodesWithContentDescription("Reference drawing for ${ref.reading}").fetchSemanticsNodes().size == 1
        }
        compose.runOnIdle { runnerUp.value = .94f }
        compose.onNodeWithText("Several references look too similar to suggest one reliably.").assertExists()
        compose.onAllNodes(numericSimilarity).assertCountEquals(0)
        compose.runOnIdle { runnerUp.value = .80f; strokeAgreement.value = .58f }
        compose.onNodeWithText("The outline and strokes differ from the nearest drawing.").assertExists()
        compose.onAllNodes(numericSimilarity).assertCountEquals(0)
        compose.onAllNodesWithContentDescription("Reference drawing for ${ref.reading}").assertCountEquals(0)
        compose.runOnIdle { score.value = .5f; runnerUp.value = .49f }
        compose.onNodeWithText("No match found").assertExists()
        compose.onAllNodesWithContentDescription("Reference drawing for ${ref.reading}").assertCountEquals(0)
    }

    @Test fun favouriteGlyphSearchDetailsAndConfirmedRemovalWork() {
        val saved = mutableStateOf(listOf(com.chuahws.mayalanguageapp.domain.model.SavedVocabularyItem(
            savedId = "saved-check", userId = "user", glyphScanRecord = true,
            englishText = "Validation favourite", glyphCandidates = listOf(GlyphScanCandidate(reading = "AJAW", englishGloss = "lord", visualOverlap = .99)))))
        var removals = 0
        compose.setContent { MayaTranslateTheme {
            com.chuahws.mayalanguageapp.presentation.saved.SavedScreen(saved.value,
                onRemove = { removals++; saved.value = emptyList() }, onTranslate = {})
        } }
        compose.onNodeWithText("Search favourites").performTextInput("missing")
        compose.onAllNodesWithText("lord").assertCountEquals(0)
        compose.onNodeWithContentDescription("Clear search").performClick()
        compose.onNodeWithText("lord").performClick()
        compose.onNodeWithText("Saved Maya glyph").assertIsDisplayed()
        compose.onNode(hasContentDescription("Remove from favourites") and hasAnyAncestor(isDialog())).performClick()
        compose.onNodeWithText("Remove favourite glyph?").assertIsDisplayed()
        compose.onNodeWithText("Cancel").performClick()
        assertEquals(0, removals)
        compose.onNodeWithText("Saved Maya glyph").assertIsDisplayed()
        compose.onNode(hasContentDescription("Remove from favourites") and hasAnyAncestor(isDialog())).performClick()
        compose.onNodeWithText("Remove", substring = false).performClick()
        compose.waitForIdle()
        assertEquals(1, removals)
        compose.onAllNodesWithText("lord").assertCountEquals(0)
    }

    @Test fun uploadedReferenceRetrievesItsActualArtworkAndFiveDistinctAlternatives() {
        val words = requireNotNull(GlyphEnglishMeaningCatalogue.fromAssetsOrNull(context))
        val sounds = requireNotNull(GlyphVisualCatalogue.fromAssetsOrNull(context))
        // Test actual licensed images, not a hardcoded prediction or fake confidence.
        listOf(32, 44, 548).forEach { sign ->
            val reference = words.references.first { it.twkmSign == sign }
            val original = words.imageFor(reference)
            val folder = File(context.cacheDir, "images").apply { mkdirs() }
            val file = File(folder, "glyph-runtime-$sign.png")
            try {
                file.outputStream().use { original.compress(Bitmap.CompressFormat.PNG, 100, it) }
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                val loaded = GlyphImageLoader.load(context, uri)
                try {
                    val matches = words.search(loaded, sounds, 5)
                    assertEquals(5, matches.size)
                    assertEquals(5, matches.map { it.reference.twkmSign }.distinct().size)
                    assertEquals(sign, matches.first().reference.twkmSign)
                    assertTrue(matches.first().identicalNormalizedDrawing)
                    assertEquals(reference.graph, matches.first().reference.graph)
                    assertTrue(matches.all { it.visualOverlap.isFinite() })
                } finally { if (loaded !== original) loaded.recycle() }
            } finally { original.recycle(); file.delete() }
        }
    }

    @Test fun comparisonUiShowsOneImageAndClearsItWhenPhotoChangesInBothThemes() {
        val words = requireNotNull(GlyphEnglishMeaningCatalogue.fromAssetsOrNull(context))
        val reference = words.references.first { it.twkmSign == 32 }
        val photo = words.imageFor(reference)
        val blank = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
        val selected = mutableStateOf(photo)
        val dark = mutableStateOf(false)
        var saved: GlyphScanCapture? = null
        compose.setContent {
            MayaTranslateTheme(darkTheme = dark.value) {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    EnglishMeaningExploreCard(selected.value, GlyphCrop(), busy = false,
                        matchOnly = true, onSearchCompleted = { saved = it })
                }
            }
        }
        compose.onNodeWithText("Compare with the archive").performClick()
        compose.waitUntil(60_000) { saved != null }
        compose.onAllNodes(numericSimilarity).assertCountEquals(1)
        assertEquals(5, saved!!.candidates.size)
        compose.waitUntil(20_000) {
            compose.onAllNodesWithContentDescription("Reference drawing for ${reference.reading}").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription("Reference drawing for ${reference.reading}").assertExists()
        screenshot("reference-results-light")
        compose.runOnIdle { dark.value = true }
        compose.onAllNodes(numericSimilarity).assertCountEquals(1)
        screenshot("reference-results-dark")
        compose.runOnIdle { selected.value = blank; saved = null }
        compose.waitForIdle()
        compose.onAllNodes(numericSimilarity).assertCountEquals(0)
        compose.onNodeWithText("Compare with the archive").performScrollTo().performClick()
        compose.waitUntil(60_000) { saved != null }
        assertTrue(saved!!.candidates.isEmpty())
        compose.onNodeWithText("No usable sign strokes found.", substring = true).assertExists()
        // Bitmaps remain alive until the Compose test activity is disposed.
    }
    @Test fun separatedReferencePanelsReturnOneCorrectReferencePerDetectedRegion() {
        val words = requireNotNull(GlyphEnglishMeaningCatalogue.fromAssetsOrNull(context))
        val sounds = requireNotNull(GlyphVisualCatalogue.fromAssetsOrNull(context))
        val signs = listOf(32,44,548,4)
        for ((rows, columns) in listOf(2 to 2, 1 to 3)) {
            val width=columns*176+48; val height=rows*176+48
            val panel=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888)
            val canvas=Canvas(panel);canvas.drawColor(Color.WHITE)
            try {
                for(i in 0 until rows*columns) {
                    val ref=words.references.first { it.twkmSign==signs[i] }
                    val image=words.imageFor(ref)
                    try {
                        val x=48+(i%columns)*176;val y=48+(i/columns)*176
                        canvas.drawBitmap(image,null,Rect(x,y,x+128,y+128),null)
                    } finally { image.recycle() }
                }
                val regions=GlyphWhitespaceDetector.detect(panel)
                assertEquals("Wrong region count for $rows x $columns reference fixture",rows*columns,regions.size)
                regions.forEachIndexed { index, region ->
                    assertEquals(index/columns+1,region.row)
                    assertEquals(index%columns+1,region.column)
                    val(x,y,w,h)=region.crop.pixels(width,height)
                    val crop=Bitmap.createBitmap(panel,x,y,w,h)
                    try {
                        val matches=words.search(crop,sounds,5)
                        assertEquals("Wrong sign for reference-fixture region ${index+1}",
                            signs[index],matches.first().reference.twkmSign)
                        assertEquals(5,matches.size)
                    } finally { if(crop !== panel)crop.recycle() }
                }
            } finally { panel.recycle() }
        }
        val blank=Bitmap.createBitmap(400,400,Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
        try { assertTrue(GlyphWhitespaceDetector.detect(blank).isEmpty()) } finally { blank.recycle() }
    }

    @Test fun recordWholeCataloguePanelDiagnosticWithoutCallingItPhotoAccuracy() {
        val words=requireNotNull(GlyphEnglishMeaningCatalogue.fromAssetsOrNull(context))
        val sounds=requireNotNull(GlyphVisualCatalogue.fromAssetsOrNull(context))
        val outcomes=JSONArray()
        var expectedCount=0;var proposedCount=0;var matchedCount=0;var top1=0;var top5=0
        for (batch in words.distinctSigns.chunked(4)) {
            val width=400;val height=400
            val panel=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888)
            val canvas=Canvas(panel);canvas.drawColor(Color.WHITE)
            val truths=mutableListOf<GlyphCrop>()
            try {
                batch.forEachIndexed { i, ref ->
                    val image=words.imageFor(ref)
                    try {
                        val px=IntArray(64*64);image.getPixels(px,0,64,0,0,64,64)
                        val ink=px.indices.filter { Color.red(px[it])<128 }
                        val left=ink.minOf { it%64 };val right=ink.maxOf { it%64 }+1
                        val top=ink.minOf { it/64 };val bottom=ink.maxOf { it/64 }+1
                        val x=48+(i%2)*176;val y=48+(i/2)*176
                        canvas.drawBitmap(image,null,Rect(x,y,x+128,y+128),null)
                        truths.add(GlyphCrop((x+2*left)/400f,(y+2*top)/400f,
                            (x+2*right)/400f,(y+2*bottom)/400f))
                    } finally { image.recycle() }
                }
                val regions=GlyphWhitespaceDetector.detect(panel)
                expectedCount+=batch.size;proposedCount+=regions.size
                val unused=regions.indices.toMutableSet()
                batch.forEachIndexed { i, ref ->
                    val candidate=unused.maxByOrNull { overlap(truths[i],regions[it].crop) }
                    val paired=candidate?.takeIf { overlap(truths[i],regions[it].crop)>=.5f }
                    val row=JSONObject().put("expected_sign",ref.twkmSign).put("graph",ref.graph)
                    if(paired==null) {
                        row.put("detected",false).put("top5",JSONArray())
                    } else {
                        unused.remove(paired);matchedCount++
                        val region=regions[paired]
                        val(x,y,w,h)=region.crop.pixels(width,height)
                        val crop=Bitmap.createBitmap(panel,x,y,w,h)
                        val result=try { GlyphRegionMatcher.compare(crop,words,sounds) }
                            finally { if(crop !== panel)crop.recycle() }
                        val signs=result.matches.map { it.reference.twkmSign }
                        if(signs.firstOrNull()==ref.twkmSign)top1++
                        if(ref.twkmSign in signs)top5++
                        row.put("detected",true).put("iou",overlap(truths[i],region.crop).toDouble())
                            .put("top5",JSONArray(signs)).put("note",result.note)
                    }
                    outcomes.put(row)
                }
            } finally { panel.recycle() }
        }
        assertEquals(words.distinctSigns.size,expectedCount)
        val report=JSONObject().put("study","Constructed panels from existing reference drawings; not independent photos")
            .put("expected_regions",expectedCount).put("proposed_regions",proposedCount)
            .put("correct_regions_iou_at_least_0_5",matchedCount)
            .put("correct_detected_and_top1",top1).put("correct_detected_and_top5",top5)
            .put("outcomes",outcomes)
        File(requireNotNull(context.getExternalFilesDir("screenshots")),"catalogue-multi-diagnostic.json")
            .writeText(report.toString(2))
    }

    private fun overlap(a: GlyphCrop,b: GlyphCrop): Float {
        val intersection=maxOf(0f,minOf(a.right,b.right)-maxOf(a.left,b.left))*
            maxOf(0f,minOf(a.bottom,b.bottom)-maxOf(a.top,b.top))
        val union=(a.right-a.left)*(a.bottom-a.top)+(b.right-b.left)*(b.bottom-b.top)-intersection
        return if(union>0f)intersection/union else 0f
    }

    @Test fun markingDamageChangesOnlyTheSelectedRegion() {
        val photo = Bitmap.createBitmap(160, 80, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
        val catalogue = requireNotNull(GlyphEnglishMeaningCatalogue.fromAssetsOrNull(context))
        val fire = catalogue.references.first { it.graph == "122bv" }
        val regions = listOf(
            MultiGlyphItem(1, GlyphDetectedRegion(GlyphCrop(right = .5f), 1, 1), null, null, "",
                englishMatches = listOf(GlyphEnglishMatch(fire, 1f, identicalNormalizedDrawing = true))),
            MultiGlyphItem(2, GlyphDetectedRegion(GlyphCrop(left = .5f), 1, 2), null, null, ""),
        )
        val damage = mutableStateOf(emptyList<Int>())
        var dictionaryOpened = false
        var referenceOpened: Pair<Int, String>? = null
        compose.setContent {
            MayaTranslateTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    MultiGlyphResultsPanel(photo, regions, showOverview = false, onOpenDictionary = { dictionaryOpened = true },
                        onOpenSign = { sign, drawing -> referenceOpened = sign to drawing },
                        damagedRegions = damage.value, onSetDamage = { number, marked ->
                            damage.value = if (marked) damage.value + number else damage.value - number
                        })
                }
            }
        }
        compose.onNodeWithText("Reference drawing matched").assertExists()
        compose.onNodeWithContentDescription("Show region 2").performClick()
        compose.onNodeWithText("Mark as damaged").performScrollTo().performClick()
        assertEquals(listOf(2), damage.value)
        compose.onNodeWithText("No reference found for this fragment").assertExists()
        compose.onNodeWithText("Browse drawings for features you can still see, such as lines or shapes.").assertExists()
        compose.onNodeWithText("Open reference in dictionary").assertDoesNotExist()
        compose.onNodeWithText("Browse dictionary references").performScrollTo().performClick()
        compose.runOnIdle { assertTrue(dictionaryOpened) }

        compose.onNodeWithContentDescription("Show region 1").performScrollTo().performClick()
        compose.onNodeWithText("Reference drawing matched").assertExists()
        compose.onNodeWithText("Mark as damaged").performScrollTo().performClick()
        compose.onNodeWithText("Possible reference for this fragment").assertExists()
        compose.onNodeWithText("Reference drawing matched").assertDoesNotExist()
        compose.onNodeWithText("Open reference in dictionary").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(fire.twkmSign to fire.graph, referenceOpened) }
        compose.onNodeWithText("Damaged glyph · Remove label").performScrollTo().performClick()
        assertEquals(listOf(2), damage.value)
        compose.onNodeWithText("Reference drawing matched").assertExists()
    }

    @Test fun multiResultsShowDetectedRegionsWithoutManualCropControls() {
        val words=requireNotNull(GlyphEnglishMeaningCatalogue.fromAssetsOrNull(context))
        val sounds=requireNotNull(GlyphVisualCatalogue.fromAssetsOrNull(context))
        val panel=Bitmap.createBitmap(400,400,Bitmap.Config.ARGB_8888)
        val canvas=Canvas(panel);canvas.drawColor(Color.WHITE)
        listOf(32,44,548,4).forEachIndexed { i, sign ->
            val image=words.imageFor(words.references.first { it.twkmSign==sign })
            try {
                val x=48+(i%2)*176;val y=48+(i/2)*176
                canvas.drawBitmap(image,null,Rect(x,y,x+128,y+128),null)
            }
            finally { image.recycle() }
        }
        val regions=GlyphWhitespaceDetector.detect(panel)
        assertEquals(4,regions.size)
        val items=regions.mapIndexed { i,region ->
            val(x,y,w,h)=region.crop.pixels(panel.width,panel.height)
            val crop=Bitmap.createBitmap(panel,x,y,w,h)
            val comparison=try { GlyphRegionMatcher.compare(crop,words,sounds) }
                finally { if(crop !== panel)crop.recycle() }
            MultiGlyphItem(i+1,region,null,null,comparison.note,englishMatches=comparison.matches)
        }
        compose.setContent {
            MayaTranslateTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    MultiGlyphResultsPanel(panel,items)
                }
            }
        }
        compose.onNodeWithContentDescription("Scan image with 4 numbered glyph boxes").assertExists()
        compose.onNodeWithContentDescription("Detected glyph region 1").assertExists()
        compose.onAllNodesWithText("Inspect / correct crop").assertCountEquals(0)
        for(number in 1..4)compose.onNodeWithContentDescription("Show region $number").assertIsDisplayed()
        screenshot("multi-region-review")
        compose.onNodeWithContentDescription("Show region 4").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Detected glyph region 4").assertExists()

    }

    @Test fun scannerBoxTapsAndRegionControlsStayInSync() {
        val words=requireNotNull(GlyphEnglishMeaningCatalogue.fromAssetsOrNull(context))
        val panel=Bitmap.createBitmap(400,224,Bitmap.Config.ARGB_8888)
        val canvas=Canvas(panel);canvas.drawColor(Color.WHITE)
        listOf(32,44).forEachIndexed { i, sign ->
            val image=words.imageFor(words.references.first { it.twkmSign==sign })
            try { canvas.drawBitmap(image,null,Rect(48+i*176,48,176+i*176,176),null) }
            finally { image.recycle() }
        }
        val folder=File(context.cacheDir,"images").apply { mkdirs() }
        val file=File(folder,"interactive-regions.png")
        try { file.outputStream().use { panel.compress(Bitmap.CompressFormat.PNG,100,it) } }
        finally { panel.recycle() }
        val model=GlyphRecognitionViewModel(context.applicationContext as Application)
        compose.setContent { MayaTranslateTheme { GlyphPhotoScreen(
            onRecordGlyphScan={_,_->},onToggleGlyphFavorite={},savedGlyphIds=emptySet(),
            onOpenHistory={},onOpenFavourites={},glyphModel=model) } }
        try {
            val uri=FileProvider.getUriForFile(context,"${context.packageName}.fileprovider",file)
            compose.runOnIdle { model.load(uri) }
            compose.waitUntil(30_000) { model.state.value.bitmap!=null && !model.state.value.busy }
            compose.onNodeWithText("Scan picture").performScrollTo().performClick()
            compose.waitUntil(60_000) { model.state.value.multiple.size==2 && !model.state.value.busy }
            val overlay=compose.onNodeWithContentDescription("Scan image with 2 numbered glyph boxes")
            overlay.performScrollTo()
            val image=requireNotNull(model.state.value.bitmap)
            val target=model.state.value.multiple[1].region.crop
            overlay.performTouchInput {
                val viewport=GlyphImageViewport.fit(image.width,image.height,width.toFloat(),height.toFloat())
                click(Offset(viewport.left+(target.left+target.right)/2*viewport.width,
                    viewport.top+(target.top+target.bottom)/2*viewport.height))
            }
            overlay.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription,"Region 2 selected"))
            compose.onAllNodesWithContentDescription("Show region 2").assertCountEquals(1)
            compose.onNodeWithContentDescription("Show region 2").assertIsSelected()
            compose.onNodeWithContentDescription("Detected glyph region 2").assertExists()
            screenshot("scanner-tappable-regions")
            compose.onAllNodesWithContentDescription("Previous region").assertCountEquals(0)
            compose.onAllNodesWithContentDescription("Next region").assertCountEquals(0)
            // The chips live inside a horizontal list. First reveal the result
            // vertically, then scroll the number row and tap its visible chip.
            compose.onNodeWithContentDescription("Detected glyph region 2").performScrollTo()
            compose.onNodeWithContentDescription("Show region 1").performScrollTo().assertIsDisplayed().performClick()
            compose.onNodeWithContentDescription("Detected glyph region 1").assertExists()
            overlay.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription,"Region 1 selected"))
            compose.onNodeWithContentDescription("Show region 2").performScrollTo().performClick()
            compose.onNodeWithContentDescription("Detected glyph region 2").performScrollTo().assertExists()
            screenshot("scanner-region-result-controls")
            overlay.performScrollTo().performTouchInput { click(Offset(5f,5f)) }
            overlay.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription,"Region 2 selected"))
        } finally { file.delete() }
    }

    @Test fun reportsCanSelectHistoryOrPreviewActivity() {
        val records = listOf(
            TranslationRecord(translationId = "report-a", glyphScanRecord = true, createdAtMillis = 1700000000000,
                glyphCandidates = listOf(GlyphScanCandidate(twkmSign = 122, reading = "K’AK’", englishGloss = "fire",
                    visualOverlap = .98, referenceGraph = "122bv"))),
            TranslationRecord(translationId = "report-b", glyphScanRecord = true, createdAtMillis = 1700000100000),
        )
        compose.setContent { MayaTranslateTheme {
            com.chuahws.mayalanguageapp.presentation.history.ReportsScreen(
                records, loading = false,
            )
        } }
        compose.onNodeWithText("Preview PDF · 0 selected").assertIsNotEnabled()
        compose.onNodeWithText("With reference").performScrollTo().performClick()
        compose.onNodeWithText("Select shown scans").performScrollTo().performClick()
        compose.onNodeWithText("No match", substring = false).performScrollTo().performClick()
        compose.onNodeWithText("Select shown scans").performScrollTo().performClick()
        compose.onNodeWithText("Preview PDF · 2 selected").performClick()
        compose.onNodeWithText("Scan report preview").assertExists()
        compose.onNodeWithText("Save PDF").assertIsEnabled()
        compose.onNodeWithText("Without match").assertExists()
        compose.onNode(hasScrollToIndexAction() and hasAnyAncestor(isDialog()))
            .performScrollToNode(hasText("View region results"))
        compose.onAllNodesWithText("View region results").onFirst().performClick()
        compose.onNodeWithText("No match found in the saved results.").performScrollTo().assertExists()
        screenshot("scan-report-visual-preview", dialog = true)
        compose.onNodeWithText("Close").performClick()
        compose.onNodeWithText("Overall activity").performClick()
        compose.onNodeWithText("Preview activity PDF").performClick()
        compose.onNodeWithText("Activity report preview").assertExists()
        compose.onNodeWithText("Share PDF").assertIsEnabled()
    }

    @Test fun historyShowsPictureMeaningAndSearchableScanDetails() {
        val words=requireNotNull(GlyphEnglishMeaningCatalogue.fromAssetsOrNull(context))
        val reference=words.references.first { it.twkmSign==32 }
        val picture=words.imageFor(reference)
        val packed=try { GlyphScanPreviewCodec.encode(picture,GlyphCrop()) } finally { picture.recycle() }
        val record=TranslationRecord(translationId="history-ui-fixture",userId="fixture",glyphScanRecord=true,
            glyphImageBase64=packed,glyphCandidates=listOf(GlyphScanCandidate(
                twkmSign=reference.twkmSign,reading=reference.reading,englishGloss=reference.english,visualOverlap=.99)))
        compose.setContent { MayaTranslateTheme { HistoryScreen(listOf(record),onDelete={}) } }
        compose.onNodeWithText(reference.english).assertExists()
        compose.onNodeWithContentDescription("Saved preview of the scanned Maya glyph").assertExists()
        screenshot("history-picture-and-meaning")
        compose.onNodeWithText("Search scans").performTextInput("no-matching-fixture")
        compose.onAllNodesWithText(reference.english).assertCountEquals(0)
        compose.onNodeWithText("Search scans").performTextClearance()
        compose.onNodeWithText("Search scans").performImeAction()
        compose.onNodeWithText(reference.english).performClick()
        compose.onNodeWithText("Scan details").assertExists()
        compose.onNodeWithText("Your scan image").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Catalogue reference").assertIsDisplayed()
        compose.waitUntil(20_000) {
            compose.onAllNodesWithContentDescription("Catalogue drawing for ${reference.reading}")
                .fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Export PDF").performScrollTo().performClick()
        compose.onNodeWithText("Scan report preview").assertExists()
        compose.onNodeWithText("Save PDF").assertIsEnabled()
        compose.onNodeWithText("Share PDF").assertIsEnabled()
    }

    @Test fun historyPaginatesTenEntriesResetsSearchAndClampsAfterDeletion() {
        val records=mutableStateOf((1..13).map { number -> TranslationRecord(
            translationId="paging-$number",userId="fixture",createdAtMillis=1700000000000L+number*1000L,glyphScanRecord=true,
            glyphCandidates=listOf(GlyphScanCandidate(visualOverlap=.99,twkmSign=number,reading="READING-$number",englishGloss="Meaning $number"))) })
        compose.setContent { MayaTranslateTheme { HistoryScreen(records.value,onDelete={ record ->
            records.value=records.value.filterNot { it.translationId==record.translationId }
        }) } }
        compose.onNodeWithText("1–10 of 13 entries").assertExists()
        compose.onNodeWithContentDescription("Next page").performClick()
        compose.onNodeWithText("11–13 of 13 entries").assertExists()
        screenshot("history-entry-pagination")
        compose.onNodeWithText("Search scans").performTextInput("Meaning 13")
        compose.onNodeWithText("Search scans").performImeAction()
        compose.onNodeWithText("1–1 of 1 entry").assertExists()
        compose.onNode(hasText("Meaning 13") and !hasSetTextAction()).assertExists()
        compose.onNodeWithText("Search scans").performTextClearance()
        compose.onNodeWithText("Search scans").performImeAction()
        compose.onNodeWithText("1–10 of 13 entries").assertExists()
        compose.onNodeWithContentDescription("Next page").performClick()
        compose.runOnIdle { records.value=records.value.takeLast(10) }
        compose.onNodeWithText("1–10 of 10 entries").assertExists()
        compose.onAllNodesWithContentDescription("Next page").assertCountEquals(0)
    }

    @Test fun historyFiltersSortsAndConfirmsDeletion() {
        val found = TranslationRecord(translationId = "found", userId = "reader", createdAtMillis = 2,
            glyphScanRecord = true, glyphCandidates = listOf(GlyphScanCandidate(
                reading = "K’AK’", englishGloss = "fire", visualOverlap = .98)))
        val missed = TranslationRecord(translationId = "missed", userId = "reader", createdAtMillis = 1,
            glyphScanRecord = true, glyphResultNote = "No clear glyph region found.")
        val records = mutableStateOf(listOf(found, missed))
        val starred = mutableStateOf(emptySet<String>())
        compose.setContent {
            MayaTranslateTheme {
                HistoryScreen(records.value,
                    onDelete = { removed -> records.value = records.value - removed },
                    savedGlyphIds = starred.value,
                    onToggleGlyphFavorite = { item -> starred.value = setOf(GlyphScanRecords.favoriteId(item.userId, item.translationId)) },
                    onClearHistory = { records.value = emptyList() })
            }
        }

        compose.onNodeWithText("Results Found").performClick()
        compose.onNodeWithText("fire").assertIsDisplayed()
        compose.onNodeWithText("Unidentified glyph").assertDoesNotExist()
        compose.onNodeWithContentDescription("Add to favourites").performClick()
        compose.onNodeWithContentDescription("Remove from favourites").assertIsDisplayed()

        compose.onNodeWithText("No Results Found").performClick()
        compose.onNodeWithText("fire").assertDoesNotExist()
        compose.onNodeWithText("Unidentified glyph").performClick()
        compose.onNodeWithText("No clear glyph region found.").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Catalogue reference").assertDoesNotExist()
        compose.onNodeWithContentDescription("Close scan details").performClick()

        compose.onNodeWithText("All Results").performClick()
        compose.onNodeWithText("Newest first").performClick()
        compose.onNodeWithText("Oldest first").performClick()
        assertTrue(compose.onNodeWithText("Unidentified glyph").getUnclippedBoundsInRoot().top <
            compose.onNodeWithText("fire").getUnclippedBoundsInRoot().top)

        compose.onNodeWithText("Unidentified glyph").performClick()
        compose.onNodeWithText("Delete from history").performScrollTo().performClick()
        compose.onNodeWithText("Keep scan").performClick()
        compose.onNodeWithText("Delete from history").performScrollTo().performClick()
        compose.onNodeWithText("Delete", substring = false).performClick()
        compose.onNodeWithText("Unidentified glyph").assertDoesNotExist()

        compose.onNodeWithText("Clear history").performClick()
        compose.onNodeWithText("Cancel").performClick()
        compose.onNodeWithText("fire").assertIsDisplayed()
        compose.onNodeWithText("Clear history").performClick()
        compose.onNodeWithText("Clear scan history?").assertIsDisplayed()
        compose.onAllNodesWithText("Clear history").onLast().performClick()
        compose.onNodeWithText("No scans yet").assertExists()
    }

    @Test fun profileRefreshKeepsEditingRecoveryAndAccountActionsWorking() {
        val profile=mutableStateOf(UserProfile(userId="profile-ui-fixture",displayName="Maya explorer",
            email="explorer@example.com",createdAtMillis=1700000000000L))
        val dark=mutableStateOf(false)
        var resetCount=0
        var signOutCount=0
        compose.setContent { MayaTranslateTheme(darkTheme=dark.value) { androidx.compose.runtime.key(dark.value) { ProfileScreen(
            profile=profile.value,email=profile.value.email,onOpenMenu={},
            onUpdateName={ profile.value=profile.value.copy(displayName=it) },
            onResetPassword={ resetCount++ },onSignOut={ signOutCount++ }) } } }
        compose.onNodeWithText("Your profile").assertExists()
        compose.onAllNodesWithText("Admin dashboard").assertCountEquals(0)
        screenshot("profile-archive-light")
        compose.onNodeWithContentDescription("Profile photo settings").performClick()
        compose.onNodeWithText("Choose photo").assertExists()
        screenshot("profile-photo-settings")
        compose.onNodeWithContentDescription("Back to profile").performClick()
        compose.onNodeWithText("Edit profile").performClick()
        compose.onNodeWithText("Save changes").assertIsNotEnabled()
        compose.onNodeWithText("Display name").performTextReplacement("  Updated explorer  ")
        compose.onNodeWithText("Save changes").performScrollTo().performClick()
        compose.runOnIdle { assertEquals("Updated explorer",profile.value.displayName) }
        compose.onNodeWithText("Password recovery").performScrollTo().performClick()
        compose.onNodeWithText("Send password reset link").performScrollTo().performClick()
        assertEquals(1,resetCount)
        compose.onNodeWithContentDescription("Back to profile").performClick()
        compose.onNodeWithText("About the archive").performScrollTo().performClick()
        compose.onNodeWithText("Photo recognition is experimental.",substring=true).assertExists()
        compose.onNodeWithContentDescription("Back to profile").performClick()
        // Render the second palette with fresh nodes so screenshot capture
        // does not omit cached child layers during an in-place theme switch.
        compose.runOnIdle { dark.value=true }
        compose.onNodeWithText("Updated explorer").assertIsDisplayed()
        compose.onNodeWithText("explorer@example.com").assertIsDisplayed()
        compose.onNodeWithContentDescription("Default profile photo").assertIsDisplayed()
        screenshot("profile-archive-dark")
        compose.onNodeWithText("Sign out").performScrollTo().performClick()
        assertEquals(1,signOutCount)
    }

    @Test fun dictionarySavesAndReviewsAGlyphInANamedStudySet() {
        val catalogue = requireNotNull(GlyphEnglishMeaningCatalogue.fromAssetsOrNull(context))
        val sign = catalogue.distinctSigns.first()
        val account = "study-${java.util.UUID.randomUUID()}"
        val dictionarySession = mutableStateOf(0)
        compose.setContent {
            MayaTranslateTheme { androidx.compose.runtime.key(dictionarySession.value) { GlyphDictionaryHubScreen(accountId = account) } }
        }
        compose.onNodeWithText("Meaning, reading or ID").performTextReplacement(sign.graph)
        compose.onNodeWithText("Meaning, reading or ID").performImeAction()
        compose.waitUntil(20_000) { compose.onAllNodesWithText(sign.reading).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(sign.reading).performScrollTo().performClick()
        compose.onNodeWithText("Add to study set").performScrollTo().performClick()
        compose.onNodeWithText("New set name").performTextReplacement("Reading practice")
        compose.onNodeWithText("New set name").performImeAction()
        compose.onNodeWithText("Review set").assertExists()
        compose.runOnIdle { dictionarySession.value++ }
        compose.waitUntil(20_000) {
            compose.onAllNodesWithContentDescription("Next page").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription("Dictionary tools").performClick()
        compose.onNodeWithText("Study sets").performClick()
        compose.onNodeWithText("Reading practice · 1 glyph").performClick()
        compose.onNodeWithText("Review set").performClick()
        compose.onNodeWithText("Reveal reading").performClick()
        compose.onNodeWithText(sign.reading).assertExists()
        compose.onNodeWithText("Got it").performClick()
        compose.onNodeWithText("Review complete").assertExists()
    }

    @Test fun scannerReferenceOpensTheSameDictionaryDrawing() {
        val catalogue = requireNotNull(GlyphEnglishMeaningCatalogue.fromAssetsOrNull(context))
        val sign = catalogue.references.groupBy { it.twkmSign }.values.first { it.size > 1 }
        val drawing = sign[1]
        val opened = mutableStateOf(false)
        val photo = catalogue.imageFor(drawing)
        compose.setContent {
            MayaTranslateTheme {
                if (opened.value) GlyphDictionaryHubScreen(requestedSign = drawing.twkmSign, requestedDrawing = drawing.graph)
                else Column(Modifier.verticalScroll(rememberScrollState())) {
                    GlyphReferenceResults(
                        listOf(GlyphEnglishMatch(drawing, .95f, strokeAgreement = .94f)),
                        photo = photo,
                        onOpenSign = { id, graph ->
                            check(id == drawing.twkmSign && graph == drawing.graph)
                            opened.value = true
                        },
                    )
                }
            }
        }
        val scan = compose.onNodeWithContentDescription("Uploaded scan image")
        val open = compose.onNodeWithText("Open reference in dictionary").performScrollTo()
        assertTrue(open.fetchSemanticsNode().positionInRoot.y < scan.fetchSemanticsNode().positionInRoot.y)
        open.assertIsDisplayed().performClick()
        compose.waitUntil(20_000) {
            compose.onAllNodesWithText("Drawing 2 of ${sign.size}").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("TWKM #${drawing.twkmSign} · ${drawing.graph}").assertExists()
    }

    @Test fun dictionaryUsesLargeDrawingsAndOpensAlternateReferenceViews() {
        val words=requireNotNull(GlyphEnglishMeaningCatalogue.fromAssetsOrNull(context))
        val sounds=requireNotNull(GlyphVisualCatalogue.fromAssetsOrNull(context))
        val ref=words.distinctSigns.first()
        val drawings = words.references.filter { it.twkmSign == ref.twkmSign }
        val dark = mutableStateOf(false)
        compose.setContent { MayaTranslateTheme(darkTheme = dark.value) { GlyphDictionaryHubScreen() } }
        compose.waitUntil(20_000) {
            compose.onAllNodesWithContentDescription("Next page").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription("Next page").performClick()
        compose.onNodeWithText("2").assertExists()
        compose.onNodeWithText("Meaning, reading or ID").performTextInput("TWKM #${drawings[1].graph}")
        compose.onNodeWithText("Meaning, reading or ID").performImeAction()
        compose.waitUntil(20_000) {
            compose.onAllNodesWithContentDescription("Reference drawing for ${ref.english}")
                .fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(ref.reading).performScrollTo()
        compose.onNodeWithContentDescription("Reference drawing for ${ref.english}", useUnmergedTree = true)
            .assertHeightIsAtLeast(120.dp)
        screenshot("dictionary-large-word-cards")
        compose.onNodeWithText(ref.reading).performClick()
        compose.onNodeWithText("English meanings").assertIsDisplayed()
        compose.onNodeWithText("Drawing 2 of ${drawings.size}").assertExists()
        compose.onNodeWithText("TWKM #${ref.twkmSign} · ${drawings[1].graph}").assertExists()
        compose.onNodeWithContentDescription("Previous drawing").performScrollTo().performClick()
        compose.onNodeWithText("Drawing 1 of ${drawings.size}").assertExists()
        compose.onNodeWithContentDescription("Show drawing 2, ${drawings[1].graph}").assertIsDisplayed().performClick()
        compose.onNodeWithText("Drawing 2 of ${drawings.size}").assertExists()
        compose.onNodeWithText("Glyph reference").assertIsDisplayed()
        compose.waitUntil(20_000) {
            compose.onAllNodesWithContentDescription("Reference drawing for ${ref.english}").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("English meanings").performScrollTo()
        screenshot("dictionary-enlarged-reference", dialog = true)
        compose.runOnIdle { dark.value = true }
        screenshot("dictionary-reference-dark", dialog = true)
        compose.runOnIdle { dark.value = false }
        compose.onNodeWithText("Close").performClick()
        compose.onNodeWithText("Syllables").performClick()
        compose.waitForIdle()
        val syllable=sounds.syllables.first()
        compose.onNodeWithText(syllable).performScrollTo()
        compose.waitUntil(20_000) {
            compose.onAllNodesWithContentDescription("Reference drawing for $syllable").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription("Reference drawing for $syllable", useUnmergedTree = true)
            .assertHeightIsAtLeast(120.dp)
        screenshot("dictionary-large-syllables")
        compose.onNodeWithText(syllable).performClick()
        compose.onNodeWithText("Syllable sound").assertIsDisplayed()
        compose.onNodeWithText("Syllable signs spell sounds.", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Close").performClick()
        compose.onNodeWithText("Search syllable or sign number").performTextInput("zzzzzz-fixture")
        compose.onAllNodesWithText(syllable).assertCountEquals(0)
    }

    @Test fun refreshedHomeKeepsItsPrimaryScanActionAccessible() {
        var scanned=false
        compose.setContent { MayaTranslateTheme { HomeScreen(
            displayName="Maya explorer",onImageTranslation={ scanned=true },
            onHistory={},onDictionary={},onProfile={}) } }
        compose.onNodeWithText("Scan a glyph").assertExists()
        screenshot("home-archive-design")
        compose.onNodeWithText("Scan a glyph").performClick()
        assertTrue(scanned)
    }

    @Test fun scanPictureKeepsOneConnectedCatalogueDrawingTogether() {
        val catalogue = requireNotNull(GlyphEnglishMeaningCatalogue.fromAssetsOrNull(context))
        val drawing = catalogue.references.first { it.graph == "44bb" }
        val original = catalogue.imageFor(drawing)
        val large = Bitmap.createScaledBitmap(original, 256, 256, false)
        val directory = File(context.cacheDir, "images").apply { mkdirs() }
        val file = File.createTempFile("single-outlined-glyph-", ".png", directory)
        val model = GlyphRecognitionViewModel(context.applicationContext as Application)
        val saved = java.util.concurrent.atomic.AtomicReference<com.chuahws.mayalanguageapp.domain.model.GlyphScanCapture>()
        try {
            file.outputStream().use { large.compress(Bitmap.CompressFormat.PNG, 100, it) }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            compose.setContent { MayaTranslateTheme { GlyphPhotoScreen(
                onRecordGlyphScan = { capture, _ -> saved.set(capture) }, onToggleGlyphFavorite = {}, savedGlyphIds = emptySet(),
                onOpenHistory = {}, onOpenFavourites = {}, glyphModel = model,
            ) } }
            compose.runOnIdle { model.load(uri) }
            compose.waitUntil(30_000) { model.state.value.bitmap != null && !model.state.value.busy }
            compose.onNodeWithText("Scan picture").performScrollTo().performClick()
            compose.waitUntil(60_000) { !model.state.value.busy }
            val result = model.state.value
            check(result.multiple.isEmpty())
            check(result.referenceMatches?.firstOrNull()?.reference?.twkmSign == drawing.twkmSign)
            val box = result.scanBoxes.single()
            val (_, _, width, height) = box.pixels(large.width, large.height)
            assertEquals(width, result.referenceComparisonImage?.width)
            assertEquals(height, result.referenceComparisonImage?.height)
            compose.onNodeWithContentDescription("Detected glyph region").assertExists()
            compose.waitUntil(30_000) { saved.get() != null }
            assertEquals(listOf(box.scanRegion(1)), saved.get().regions)
        } finally {
            original.recycle()
            large.recycle()
            file.delete()
        }
    }

    @Test fun scanPictureRejectsOversizedPanelsAndStillAcceptsExactly48Regions() {
        val folder = File(context.cacheDir, "images").apply { mkdirs() }
        val file = File.createTempFile("glyph-panel-limit-", ".png", folder)
        val photo = Bitmap.createBitmap(320, 320, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
        val regionCount = java.util.concurrent.atomic.AtomicInteger(MAX_GLYPH_SCAN_REGIONS + 1)
        val recorded = java.util.concurrent.atomic.AtomicInteger()
        val model = GlyphRecognitionViewModel(context.applicationContext as Application) {
            // Small crops exercise the panel boundary without running the matcher 48 times.
            List(regionCount.get()) { index ->
                val left = (index % 7) * .12f
                val top = (index / 7) * .12f
                GlyphDetectedRegion(GlyphCrop(left, top, left + .02f, top + .02f), index / 7 + 1, index % 7 + 1)
            }
        }
        try {
            file.outputStream().use { photo.compress(Bitmap.CompressFormat.PNG, 100, it) }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            compose.setContent {
                MayaTranslateTheme {
                    GlyphPhotoScreen(onRecordGlyphScan = { capture, _ -> recorded.set(capture.regionCount) },
                        onToggleGlyphFavorite = {}, savedGlyphIds = emptySet(), onOpenHistory = {},
                        onOpenFavourites = {}, glyphModel = model)
                }
            }
            compose.runOnIdle { model.load(uri) }
            compose.waitUntil(30_000) { model.state.value.bitmap != null && !model.state.value.busy }
            compose.onNodeWithText("Scan picture").performScrollTo().performClick()
            compose.waitUntil(30_000) { model.state.value.message == GLYPH_PANEL_LIMIT_MESSAGE }
            compose.onNodeWithText(GLYPH_PANEL_LIMIT_MESSAGE).performScrollTo().assertIsDisplayed()
            compose.onNodeWithText("Choose another photo").performScrollTo().assertIsDisplayed()
            assertTrue(model.state.value.scanBoxes.isEmpty())
            assertEquals(0, model.state.value.resultRevision)
            assertEquals(0, recorded.get())

            regionCount.set(MAX_GLYPH_SCAN_REGIONS)
            compose.onNodeWithText("Scan picture").performScrollTo().performClick()
            compose.waitUntil(90_000) { recorded.get() == MAX_GLYPH_SCAN_REGIONS }
            assertEquals(MAX_GLYPH_SCAN_REGIONS, model.state.value.multiple.size)
            compose.onNodeWithText(GLYPH_PANEL_LIMIT_MESSAGE).assertDoesNotExist()
        } finally {
            compose.runOnIdle { model.clear() }
            photo.recycle()
            file.delete()
        }
    }

    @Test fun scanPictureChecksTheWholeLayoutWhenTheDetectorReturnsOneBox() {
        val words = requireNotNull(GlyphEnglishMeaningCatalogue.fromAssetsOrNull(context))
        val drawing = words.references.first { it.graph == "44bb" }
        val sign = words.imageFor(drawing)
        val panel = Bitmap.createBitmap(184, 64, Bitmap.Config.ARGB_8888)
        Canvas(panel).apply {
            drawColor(Color.WHITE)
            drawBitmap(sign, 0f, 0f, null)
            drawBitmap(sign, 120f, 0f, null)
        }
        val folder = File(context.cacheDir, "images").apply { mkdirs() }
        val file = File.createTempFile("singleton-proposal-", ".png", folder)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val model = GlyphRecognitionViewModel(context.applicationContext as Application) { image ->
            listOf(GlyphDetectedRegion(GlyphCrop(right = 64f / image.width, bottom = .95f), 1, 1))
        }
        try {
            compose.setContent { MayaTranslateTheme { GlyphPhotoScreen(
                onRecordGlyphScan = { _, _ -> }, onToggleGlyphFavorite = {}, savedGlyphIds = emptySet(),
                onOpenHistory = {}, onOpenFavourites = {}, glyphModel = model,
            ) } }
            fun scan(image: Bitmap): GlyphUiState {
                file.outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
                compose.runOnIdle { model.load(uri) }
                compose.waitUntil(30_000) { model.state.value.bitmap?.width == image.width && !model.state.value.busy }
                compose.onNodeWithText("Scan picture").performScrollTo().performClick()
                compose.waitUntil(60_000) { !model.state.value.busy }
                return model.state.value
            }
            val single = scan(sign)
            assertEquals("single", single.activeMode)
            assertTrue(single.multiple.isEmpty())
            assertEquals(drawing.twkmSign, single.referenceMatches.orEmpty().displayableReference()?.reference?.twkmSign)

            val multiple = scan(panel)
            assertEquals("multiple", multiple.activeMode)
            assertEquals(listOf(1 to 1, 1 to 2), multiple.multiple.map { it.region.row to it.region.column })
        } finally {
            sign.recycle()
            panel.recycle()
            file.delete()
        }
    }

    @Test fun darkBackgroundFilledArtworkCanBeComparedWithTheGallery() {
        val words = requireNotNull(GlyphEnglishMeaningCatalogue.fromAssetsOrNull(context))
        val sounds = requireNotNull(GlyphVisualCatalogue.fromAssetsOrNull(context))
        val image = Bitmap.createBitmap(160, 160, Bitmap.Config.ARGB_8888)
        val paint = android.graphics.Paint()
        try {
            Canvas(image).apply {
                drawColor(Color.BLACK)
                paint.color = Color.RED
                drawOval(40f, 39f, 120f, 121f, paint)
                paint.color = Color.rgb(246, 114, 18)
                drawOval(44f, 43f, 116f, 117f, paint)
                paint.color = Color.BLACK
                drawRect(77f, 55f, 83f, 105f, paint)
                drawOval(55f, 70f, 70f, 90f, paint)
            }
            assertNotNull(sounds.canonicalBitplane(image))
            assertTrue(words.search(image, sounds, 5).isNotEmpty())
        } finally {
            image.recycle()
        }
    }

    @Test fun scanReturnsAnIdenticalFireDrawingDirectly() {
        val words = requireNotNull(GlyphEnglishMeaningCatalogue.fromAssetsOrNull(context))
        val sounds = requireNotNull(GlyphVisualCatalogue.fromAssetsOrNull(context))
        val reference = words.references.first { it.graph == "122bv" }
        val drawing = words.imageFor(reference)
        val photo = Bitmap.createBitmap(140, 100, Bitmap.Config.ARGB_8888)
        try {
            Canvas(photo).apply {
                drawColor(Color.WHITE)
                drawBitmap(drawing, 49f, 17f, null)
            }
            val match = words.searchForScan(photo, sounds).single()
            assertEquals(122, match.reference.twkmSign)
            assertEquals(reference.graph, match.reference.graph)
            assertTrue(match.identicalNormalizedDrawing)
            assertEquals(1f, match.visualOverlap, 0f)
            assertNull(match.strokeAgreement)
            assertEquals(match, listOf(match).displayableReference())
        } finally {
            drawing.recycle()
            photo.recycle()
        }
    }

    @Test fun syllableDrawingsDoNotPassAsTheFireLogogram() {
        val words = requireNotNull(GlyphEnglishMeaningCatalogue.fromAssetsOrNull(context))
        val sounds = requireNotNull(GlyphVisualCatalogue.fromAssetsOrNull(context))
        for (graph in listOf("126ex", "108md", "563st", "44bb")) {
            val drawing = sounds.references.first { it.graph == graph }
            val bitmap = sounds.referenceBitmap(drawing)
            try {
                val matches = words.searchForScan(bitmap, sounds)
                if (graph == "44bb") {
                    assertEquals(drawing.twkmSign, matches.displayableReference()?.reference?.twkmSign)
                } else {
                    assertEquals(GlyphReferenceDecision.SYLLABLE_REFERENCE, matches.referenceDecision())
                    assertNull(matches.displayableReference())
                }
            } finally {
                bitmap.recycle()
            }
        }
    }

    @Test fun scanPictureIgnoresDisplayGridAndLabelsWhileKeepingSeparateGlyphs() {
        val catalogue = requireNotNull(GlyphEnglishMeaningCatalogue.fromAssetsOrNull(context))
        val directory = File(context.cacheDir, "images").apply { mkdirs() }
        val file = File.createTempFile("photographed-display-", ".jpg", directory)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val model = GlyphRecognitionViewModel(context.applicationContext as Application)

        fun scan(drawings: List<GlyphEnglishReference>) {
            val photo = displayPhoto(catalogue, drawings)
            try {
                file.outputStream().use { photo.compress(Bitmap.CompressFormat.JPEG, 94, it) }
            } finally {
                photo.recycle()
            }
            compose.runOnIdle { model.load(uri) }
            compose.waitUntil(30_000) { model.state.value.bitmap != null && !model.state.value.busy }
            compose.onNodeWithText("Scan picture").performScrollTo().performClick()
            // Software emulators can spend more than a minute comparing a textured panel.
            compose.waitUntil(180_000) { !model.state.value.busy }
        }

        try {
            compose.setContent {
                MayaTranslateTheme {
                    GlyphPhotoScreen(
                        onRecordGlyphScan = { _, _ -> }, onToggleGlyphFavorite = {}, savedGlyphIds = emptySet(),
                        onOpenHistory = {}, onOpenFavourites = {}, glyphModel = model,
                    )
                }
            }
            val night = catalogue.references.first { it.graph == "504st" }
            scan(listOf(night))
            val single = model.state.value
            assertTrue(single.multiple.isEmpty())
            assertEquals(night.twkmSign, single.referenceMatches.orEmpty().displayableReference()?.reference?.twkmSign)
            compose.onAllNodesWithText("Glyph by glyph").assertCountEquals(0)

            val panel = listOf(32, 44, 548, 4).map { sign -> catalogue.references.first { it.twkmSign == sign } }
            scan(panel)
            val regions = model.state.value.multiple
            assertEquals(panel.size, regions.size)
            assertEquals(panel.map { it.twkmSign }, regions.map { it.englishMatches.displayableReference()?.reference?.twkmSign })
            assertEquals(listOf(1 to 1, 1 to 2, 2 to 1, 2 to 2), regions.map { it.region.row to it.region.column })
            compose.waitForIdle()
            val screenshot = checkNotNull(InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot())
            try {
                val output = requireNotNull(context.getExternalFilesDir("screenshots"))
                File(output, "scanner-display-photo-panel.png").outputStream().use {
                    screenshot.compress(Bitmap.CompressFormat.PNG, 100, it)
                }
            } finally {
                screenshot.recycle()
            }
        } finally {
            file.delete()
        }
    }

    @Test fun scanPictureSeparatesLightGlyphsOnDarkBackground() {
        val catalogue = requireNotNull(GlyphEnglishMeaningCatalogue.fromAssetsOrNull(context))
        val expectedSigns = listOf(32, 44)
        val panel = Bitmap.createBitmap(400, 224, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(panel).apply { drawColor(Color.WHITE) }
        val directory = File(context.cacheDir, "images").apply { mkdirs() }
        val file = File.createTempFile("dark-panel-", ".png", directory)
        val model = GlyphRecognitionViewModel(context.applicationContext as Application)
        try {
            expectedSigns.forEachIndexed { index, sign ->
                val drawing = catalogue.imageFor(catalogue.references.first { it.twkmSign == sign })
                val left = 48 + index * 176
                try {
                    canvas.drawBitmap(drawing, null, Rect(left, 48, left + 128, 176), null)
                } finally {
                    drawing.recycle()
                }
            }
            val pixels = IntArray(panel.width * panel.height)
            panel.getPixels(pixels, 0, panel.width, 0, 0, panel.width, panel.height)
            for (index in pixels.indices) pixels[index] = pixels[index] xor 0x00FFFFFF
            panel.setPixels(pixels, 0, panel.width, 0, 0, panel.width, panel.height)
            file.outputStream().use { panel.compress(Bitmap.CompressFormat.PNG, 100, it) }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

            compose.setContent {
                MayaTranslateTheme {
                    GlyphPhotoScreen(
                        onRecordGlyphScan = { _, _ -> }, onToggleGlyphFavorite = {}, savedGlyphIds = emptySet(),
                        onOpenHistory = {}, onOpenFavourites = {}, glyphModel = model,
                    )
                }
            }
            compose.runOnIdle { model.load(uri) }
            compose.waitUntil(30_000) { model.state.value.bitmap != null && !model.state.value.busy }
            compose.onNodeWithText("Scan picture").performScrollTo().performClick()
            compose.waitUntil(60_000) { !model.state.value.busy }

            val regions = model.state.value.multiple
            assertEquals(expectedSigns.size, regions.size)
            assertEquals(expectedSigns, regions.map { it.englishMatches.displayableReference()?.reference?.twkmSign })
            assertEquals(listOf(1 to 1, 1 to 2), regions.map { it.region.row to it.region.column })
            compose.onNodeWithContentDescription("Scan image with 2 numbered glyph boxes").assertExists()
            screenshot("scanner-dark-background-panel")
        } finally {
            compose.runOnIdle { model.clear() }
            file.delete()
            panel.recycle()
        }
    }

    /** Simulates screen texture, surrounding text, dark margins, and uneven brightness. */
    private fun displayPhoto(catalogue: GlyphEnglishMeaningCatalogue, drawings: List<GlyphEnglishReference>): Bitmap {
        val width = 600
        val height = 640
        val photo = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(photo)
        canvas.drawColor(Color.WHITE)
        val caption = android.graphics.Paint().apply { color = Color.BLACK; textSize = 16f }
        canvas.drawText("Catalogue example · screen photo", 94f, 57f, caption)
        canvas.drawText("Source label · reading and notes", 100f, 602f, caption)
        drawings.forEachIndexed { index, reference ->
            val bounds = if (drawings.size == 1) Rect(95, 99, 505, 509) else {
                val x = 87 + index % 2 * 240
                val y = 115 + index / 2 * 235
                Rect(x, y, x + 180, y + 180)
            }
            val artwork = catalogue.imageFor(reference)
            try {
                canvas.drawBitmap(artwork, null, bounds, android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG))
            } finally {
                artwork.recycle()
            }
        }
        val backdrop = if (drawings.size == 1) 192 else 226
        val columnTexture = if (drawings.size == 1) 45 else 53
        val rowTexture = if (drawings.size == 1) 35 else 41
        val pixels = IntArray(width * height)
        photo.getPixels(pixels, 0, width, 0, 0, width, height)
        for (i in pixels.indices) {
            val x = i % width
            val y = i / width
            val light = backdrop - (x + y) / 70
            val grid = (if (x % 4 == 0) columnTexture else 0) + (if (y % 3 == 0) rowTexture else 0)
            val shade = if (x < 62 || x >= width - 62) 20 else {
                val ink = Color.red(pixels[i]) / 255f
                (26 + (light - grid - 26) * ink).toInt()
            }
            pixels[i] = Color.rgb(shade, shade, shade)
        }
        photo.setPixels(pixels, 0, width, 0, 0, width, height)
        return photo
    }

    @Test fun scannerOffersOneActionAfterPhotoAndShowsResults() {
        val words=requireNotNull(GlyphEnglishMeaningCatalogue.fromAssetsOrNull(context))
        val original=words.imageFor(words.references.first { it.twkmSign==32 })
        val rotated=Bitmap.createBitmap(original,0,0,original.width,original.height,
            Matrix().apply { postRotate(11f) },true)
        val folder=File(context.cacheDir,"images").apply { mkdirs() }
        val file=File(folder,"scanner-mode-fixture.png")
        try { file.outputStream().use { rotated.compress(Bitmap.CompressFormat.PNG,100,it) } }
        finally { if(rotated!==original)rotated.recycle();original.recycle() }
        val model=GlyphRecognitionViewModel(context.applicationContext as Application)
        val recorded=java.util.concurrent.atomic.AtomicInteger()
        compose.setContent { MayaTranslateTheme { GlyphPhotoScreen(
            onRecordGlyphScan={_,_->recorded.incrementAndGet()},onToggleGlyphFavorite={},savedGlyphIds=emptySet(),
            onOpenHistory={},onOpenFavourites={},glyphModel=model) } }
        compose.onAllNodesWithText("Scan picture").assertCountEquals(0)
        val uri=FileProvider.getUriForFile(context,"${context.packageName}.fileprovider",file)
        compose.runOnIdle { model.load(uri) }
        compose.waitUntil(30_000) { model.state.value.bitmap!=null && !model.state.value.busy }
        compose.onNodeWithText("Scan picture").assertExists()
        compose.onAllNodesWithText("Single glyph").assertCountEquals(0)
        compose.onAllNodesWithText("Multiple glyphs").assertCountEquals(0)
        screenshot("scanner-photo-mode-selection")
        compose.onNodeWithText("Scan picture").performScrollTo().performClick()
        compose.waitUntil(60_000) { (model.state.value.referenceMatches != null || model.state.value.multiple.isNotEmpty()) && !model.state.value.busy }
        compose.onAllNodesWithText("Frame your glyph").assertCountEquals(0)
        compose.onAllNodesWithText("Reset crop").assertCountEquals(0)
        compose.onAllNodesWithText("Advanced AI models & research settings").assertCountEquals(0)
        val result = model.state.value
        val matches = result.referenceMatches ?: result.multiple.first().englishMatches
        val reference = matches.displayableReference()
        if (reference != null) {
            compose.onNodeWithText("Closest reference found").performScrollTo().assertExists()
            compose.onAllNodes(numericSimilarity).assertCountEquals(1)
        } else {
            compose.onNodeWithText(if (matches.isEmpty()) "No readable glyph found" else "No match found")
                .performScrollTo().assertExists()
            compose.onAllNodes(numericSimilarity).assertCountEquals(0)
        }
        screenshot("scanner-simple-nearest-results")
        compose.waitUntil(20_000) { recorded.get()==1 }
        val exactPhoto=words.imageFor(words.references.first { it.twkmSign==32 })
        try { file.outputStream().use { exactPhoto.compress(Bitmap.CompressFormat.PNG,100,it) } }
        finally { exactPhoto.recycle() }
        compose.runOnIdle { model.load(uri) }
        compose.waitUntil(30_000) { model.state.value.bitmap!=null && !model.state.value.busy }
        compose.onAllNodes(numericSimilarity).assertCountEquals(0)
        compose.onNodeWithText("Scan picture").performScrollTo().performClick()
        compose.waitUntil(60_000) { (model.state.value.referenceMatches != null || model.state.value.multiple.isNotEmpty()) && !model.state.value.busy }
        compose.onNodeWithText("Reference drawing matched").performScrollTo().assertExists()
        compose.onAllNodesWithText("Closest reference found").assertCountEquals(0)
        compose.onAllNodesWithText("Nearest reference").assertCountEquals(0)
        compose.onAllNodes(numericSimilarity).assertCountEquals(1)
        compose.waitUntil(20_000) { recorded.get()==2 }
        screenshot("scanner-exact-reference")
        val blank=Bitmap.createBitmap(128,128,Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
        try { file.outputStream().use { blank.compress(Bitmap.CompressFormat.PNG,100,it) } }
        finally { blank.recycle() }
        compose.runOnIdle { model.load(uri) }
        compose.waitUntil(30_000) { model.state.value.bitmap!=null && !model.state.value.busy }
        compose.onNodeWithText("Scan picture").performScrollTo().performClick()
        compose.waitUntil(60_000) { (model.state.value.referenceMatches != null || model.state.value.multiple.isNotEmpty()) && !model.state.value.busy }
        compose.onNodeWithText("No readable glyph found").assertExists()
        assertTrue(model.state.value.scanBoxes.isEmpty())
        compose.onNodeWithText("Photo tips").performScrollTo().assertExists()
        compose.onNodeWithText("Contrast is low.",substring=true).assertExists()
        compose.onAllNodes(numericSimilarity).assertCountEquals(0)
        screenshot("scanner-unreadable-photo-tips")
        file.delete()
    }

    @Test fun unreadableCropCanBeEditedAndRescannedOnTheSamePhoto() {
        val catalogue = requireNotNull(GlyphEnglishMeaningCatalogue.fromAssetsOrNull(context))
        val fire = catalogue.references.first { it.graph == "122bv" }
        val glyph = catalogue.imageFor(fire)
        val photo = Bitmap.createBitmap(400, 200, Bitmap.Config.ARGB_8888)
        val folder = File(context.cacheDir, "images").apply { mkdirs() }
        val file = File.createTempFile("crop-recovery-", ".png", folder)
        val model = GlyphRecognitionViewModel(context.applicationContext as Application)
        val saved = java.util.concurrent.CopyOnWriteArrayList<GlyphScanCapture>()
        var dictionaryOpened = false
        val badBox = GlyphCrop(.55f, .1f, .95f, .9f)
        try {
            Canvas(photo).apply {
                drawColor(Color.WHITE)
                drawBitmap(glyph, null, Rect(44, 44, 156, 156), null)
            }
            file.outputStream().use { photo.compress(Bitmap.CompressFormat.PNG, 100, it) }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            compose.setContent {
                MayaTranslateTheme(darkTheme = true) {
                    GlyphPhotoScreen(onRecordGlyphScan = { capture, _ -> saved.add(capture) },
                        onToggleGlyphFavorite = {}, savedGlyphIds = emptySet(), onOpenHistory = {},
                        onOpenFavourites = {}, glyphModel = model, onOpenDictionary = { dictionaryOpened = true })
                }
            }
            compose.runOnIdle { model.load(uri) }
            compose.waitUntil(30_000) { model.state.value.bitmap != null && !model.state.value.busy }
            compose.runOnIdle { model.rescanRegion(badBox) }
            compose.waitUntil(60_000) { saved.size == 1 }
            assertTrue(saved.single().candidates.isEmpty())
            assertEquals(listOf(badBox.scanRegion(1)), saved.single().regions)
            compose.onNodeWithContentDescription("Detected glyph region").assertExists()
            compose.onNodeWithText("Browse dictionary references").performScrollTo().performClick()
            assertTrue(dictionaryOpened)
            compose.onNodeWithText("Adjust crop and rescan").performScrollTo().assertExists()
            screenshot("scanner-no-match-recovery")
            compose.onNodeWithText("Adjust crop and rescan").performClick()
            compose.onNodeWithText("Cancel").performClick()
            assertEquals(listOf(badBox), model.state.value.scanBoxes)
            compose.onNodeWithText("Adjust crop and rescan").performScrollTo().performClick()
            compose.onNodeWithContentDescription("Crop preview. Drag around one glyph.").performTouchInput {
                val imageHeight = width * .5f
                val top = (height - imageHeight) / 2
                swipe(Offset(width * .04f, top + imageHeight * .08f),
                    Offset(width * .47f, top + imageHeight * .92f), durationMillis = 550)
            }
            screenshot("scanner-crop-editor", dialog = true)
            compose.onNodeWithText("Rescan crop").performScrollTo().performClick()
            compose.waitUntil(60_000) { saved.size == 2 }
            assertEquals(fire.twkmSign, saved.last().candidates.single().twkmSign)
            val correctedBox = model.state.value.scanBoxes.single()
            assertTrue(correctedBox.right < .5f)
            assertEquals(listOf(correctedBox.scanRegion(1)), saved.last().regions)
            val comparison = hasContentDescription("Reference drawing for ${saved.last().candidates.single().reading}")
            compose.waitUntil(30_000) { compose.onAllNodes(comparison).fetchSemanticsNodes().isNotEmpty() }
            compose.onNode(comparison).performScrollTo().assertIsDisplayed()
            screenshot("scanner-crop-recovered")
        } finally {
            compose.runOnIdle { model.clear() }
            glyph.recycle()
            photo.recycle()
            file.delete()
        }
    }

    @Test fun originalReferenceArtworkHasVerifiedSourceResolution() {
        val bitmap=requireNotNull(GlyphReferenceArtwork.load(context,"32vb"))
        assertEquals(512,bitmap.width)
        assertEquals(242,bitmap.height)
        val catalogue = requireNotNull(GlyphEnglishMeaningCatalogue.fromAssetsOrNull(context))
        val fireDrawings = catalogue.references.filter { it.twkmSign == 122 && it.drawingSource != null }
        assertEquals(setOf("122-gallet", "122-la-amelia", "122-crosshatched-study", "122-kerr-955"),
            fireDrawings.map { it.graph }.toSet())
        val study = fireDrawings.single { it.graph == "122-crosshatched-study" }
        assertTrue(requireNotNull(study.drawingSource).adaptation.startsWith("Digital study adaptation"))
        fireDrawings.forEach { drawing ->
            assertEquals("fire", drawing.english)
            assertTrue(requireNotNull(drawing.drawingSource).sourceUrl.startsWith("https://"))
            assertTrue(requireNotNull(GlyphReferenceArtwork.load(context, drawing.graph)).width > 64)
        }
    }

    @Test fun supplementalDrawingsAreIndexedWithTheirOwnAttribution() {
        val words = requireNotNull(GlyphEnglishMeaningCatalogue.fromAssetsOrNull(context))
        val sounds = requireNotNull(GlyphVisualCatalogue.fromAssetsOrNull(context))
        val expected = mapOf(
            "122-kerr-955" to 122,
            "168-palenque-g9" to 168,
            "168-dresden-53" to 168,
            "1697-morley-head" to 1697,
        )
        for ((graph, sign) in expected) {
            val reference = words.references.single { it.graph == graph }
            assertEquals(sign, reference.twkmSign)
            val source = requireNotNull(reference.drawingSource)
            assertEquals(if (sign == 1697) "Public domain" else "CC BY 4.0", source.license)
            assertTrue(source.sourceUrl.startsWith("https://"))
            assertTrue(source.adaptation.isNotBlank())
            assertNotNull("Missing artwork for $graph", GlyphReferenceArtwork.load(context, graph))
            val drawing = words.imageFor(reference)
            try {
                val selected = words.searchForScan(drawing, sounds).displayableReference()
                assertEquals(graph, selected?.reference?.graph)
                assertTrue(selected?.identicalNormalizedDrawing == true)
            } finally {
                drawing.recycle()
            }
        }
    }

    @Test fun sharedCatalogueDrawingDoesNotGetAnUnrelatedReading() {
        val words = requireNotNull(GlyphEnglishMeaningCatalogue.fromAssetsOrNull(context))
        val sounds = requireNotNull(GlyphVisualCatalogue.fromAssetsOrNull(context))
        val source = InstrumentationRegistry.getInstrumentation().context.assets
            .open("reference_test/twkm-544st-184vc.jpg").use {
                requireNotNull(android.graphics.BitmapFactory.decodeStream(it))
            }
        try {
            val bounds = requireNotNull(GlyphArtworkBounds.find(source))
            val (x, y, width, height) = bounds.pixels(source.width, source.height)
            val drawing = Bitmap.createBitmap(source, x, y, width, height)
            try {
                val matches = words.searchForScan(drawing, sounds)
                assertEquals(GlyphReferenceDecision.CATALOGUE_CONFLICT, matches.referenceDecision())
                assertNull(matches.displayableReference())
            } finally {
                if (drawing !== source) drawing.recycle()
            }
        } finally {
            source.recycle()
        }
    }

    private val numericSimilarity = SemanticsMatcher("numeric appearance similarity") { node ->
        node.config.contains(SemanticsProperties.Text) &&
            node.config[SemanticsProperties.Text].any { text ->
                text.text.startsWith("Visual similarity ") &&
                    text.text.removePrefix("Visual similarity ").removeSuffix("%").toFloatOrNull() != null
            }
    }

    private fun screenshot(name: String, dialog: Boolean = false) {
        compose.waitForIdle()
        val node = if (dialog) compose.onNode(isDialog()) else compose.onRoot()
        val bitmap = node.captureToImage().asAndroidBitmap()
        try {
            val folder = requireNotNull(context.getExternalFilesDir("screenshots"))
            File(folder, "$name.png").outputStream().use {
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
        } finally { bitmap.recycle() }
    }

}
