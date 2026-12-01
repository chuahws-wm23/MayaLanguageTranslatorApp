package com.chuahws.mayalanguageapp.presentation.history

import android.app.Activity
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.core.app.ActivityOptionsCompat
import androidx.core.content.FileProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.chuahws.mayalanguageapp.domain.model.GlyphScanCandidate
import com.chuahws.mayalanguageapp.domain.model.TranslationRecord
import com.chuahws.mayalanguageapp.integration.glyph.GlyphCrop
import com.chuahws.mayalanguageapp.integration.glyph.GlyphEnglishMeaningCatalogue
import com.chuahws.mayalanguageapp.integration.glyph.GlyphScanPreviewCodec
import com.chuahws.mayalanguageapp.presentation.theme.MayaTranslateTheme
import java.io.File
import java.util.concurrent.atomic.AtomicReference
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReportDeliveryTest {
    @get:Rule val compose = createComposeRule()

    @Test fun exportsTheWeeklyActivitySummaryOnOnePage() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = requireNotNull(context.getExternalFilesDir("screenshots")).apply { mkdirs() }
        val report = File(directory, "sample-activity-report.pdf")
        val days = weeklyScanActivity(listOf(TranslationRecord(glyphScanRecord = true,
            createdAtMillis = 1700000000000L)), now = 1700000060000L)
        report.outputStream().use { output ->
            writeReport(context, emptyList(), listOf("Saved scans: 1", "No reference: 1"), days, "Review the unmatched scan.", output)
        }
        ParcelFileDescriptor.open(report, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
            android.graphics.pdf.PdfRenderer(descriptor).use { assertEquals(1, it.pageCount) }
        }
    }

    @Suppress("DEPRECATION")
    @Test fun savesMixedEvidenceThenSharesTheSameReportWithoutImages() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val catalogue = requireNotNull(GlyphEnglishMeaningCatalogue.fromAssetsOrNull(context))
        val fire = catalogue.references.first { it.graph == "122bv" }
        val god = catalogue.references.first { it.twkmSign == 32 }
        val fireDrawing = catalogue.imageFor(fire)
        val godDrawing = catalogue.imageFor(god)
        val photo = Bitmap.createBitmap(320, 160, Bitmap.Config.ARGB_8888)
        val packed = try {
            Canvas(photo).apply {
                drawColor(Color.WHITE)
                drawBitmap(fireDrawing, null, Rect(26, 24, 134, 132), null)
                drawBitmap(godDrawing, null, Rect(186, 24, 294, 132), null)
            }
            GlyphScanPreviewCodec.encode(photo, GlyphCrop())
        } finally {
            fireDrawing.recycle()
            godDrawing.recycle()
            photo.recycle()
        }
        val candidate = GlyphScanCandidate(fire.twkmSign, fire.reading, fire.english, 1.0,
            referenceGraph = fire.graph, matchedReferenceDrawing = true)
        val scan = TranslationRecord(translationId = "exact", glyphScanRecord = true,
            createdAtMillis = 1700000000000L, glyphImageBase64 = packed, glyphScanKind = "BLOCKS", glyphRegionCount = 2,
            glyphDamagedRegions = listOf(2), glyphRegions = listOf(GlyphCrop(.075f, .125f, .425f, .85f).scanRegion(1),
                GlyphCrop(.575f, .125f, .925f, .85f).scanRegion(2)),
            glyphCandidates = listOf(candidate.copy(regionIndex = 1),
                GlyphScanCandidate(god.twkmSign, god.reading, god.english, .93,
                    regionIndex = 2, referenceGraph = god.graph)))
        val scans = listOf(scan, scan.copy(translationId = "unmatched", glyphScanKind = "", glyphRegionCount = 1,
            glyphDamagedRegions = listOf(1), glyphRegions = emptyList(), glyphCandidates = emptyList(), glyphResultNote = "No clear glyph region found."))

        val directory = File(context.cacheDir, "reports").apply { mkdirs() }
        val saved = File.createTempFile("device-save-", ".pdf", directory)
        val destination = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", saved)
        val owner = object : ActivityResultRegistryOwner {
            override val activityResultRegistry = object : ActivityResultRegistry() {
                override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {
                    assertTrue(contract is ActivityResultContracts.CreateDocument)
                    assertTrue(input.toString().startsWith("Maya-glyph-scans-"))
                    dispatchResult(requestCode, Activity.RESULT_OK, Intent().setData(destination))
                }
            }
        }
        val chooser = AtomicReference<Intent>()
        val sharingContext = object : ContextWrapper(context) {
            override fun startActivity(intent: Intent) { chooser.set(intent) }
        }
        val results = requireNotNull(context.getExternalFilesDir("screenshots")).apply { mkdirs() }
        try {
            compose.setContent {
                MayaTranslateTheme {
                    CompositionLocalProvider(LocalActivityResultRegistryOwner provides owner, LocalContext provides sharingContext) {
                        ReportPreview(scans, onClose = {})
                    }
                }
            }
            compose.onNode(hasText("Research note (optional)") and hasSetTextAction())
                .performScrollTo().performTextReplacement("Museum object AML 01")
            compose.onNodeWithText("Add a source or follow-up").performScrollTo().performClick()
            compose.onNode(hasText("Image source or object ID") and hasSetTextAction())
                .performScrollTo().performTextReplacement("Teaching collection")
            compose.onNode(hasText("What to verify") and hasSetTextAction())
                .performScrollTo().performTextReplacement("Check the second region")
            compose.onNodeWithText("Save PDF").performClick()
            compose.waitUntil(60_000) { compose.onAllNodesWithText("PDF saved.").fetchSemanticsNodes().isNotEmpty() }
            assertTrue(saved.length() > 1000)
            ParcelFileDescriptor.open(saved, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
                android.graphics.pdf.PdfRenderer(descriptor).use { assertTrue(it.pageCount >= 2) }
            }
            saved.copyTo(File(results, "sample-scan-report.pdf"), overwrite = true)

            compose.onNode(hasText("Include images") and isToggleable())
                .performScrollTo().performSemanticsAction(SemanticsActions.OnClick).assertIsOff()
            compose.onNodeWithText("Share PDF").assertIsEnabled().performSemanticsAction(SemanticsActions.OnClick)
            compose.waitUntil(60_000) { chooser.get() != null }
            val send = requireNotNull(chooser.get()?.getParcelableExtra<Intent>(Intent.EXTRA_INTENT))
            assertEquals(Intent.ACTION_SEND, send.action)
            assertEquals("application/pdf", send.type)
            assertTrue(send.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
            val uri = requireNotNull(send.getParcelableExtra<Uri>(Intent.EXTRA_STREAM))
            val textOnly = File(results, "sample-text-only-report.pdf")
            requireNotNull(context.contentResolver.openInputStream(uri)).use { input ->
                textOnly.outputStream().use { input.copyTo(it) }
            }
            assertTrue(textOnly.length() in 1 until saved.length())
        } finally {
            saved.delete()
        }
    }
}
