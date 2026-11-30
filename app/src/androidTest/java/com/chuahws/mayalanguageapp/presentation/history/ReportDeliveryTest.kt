package com.chuahws.mayalanguageapp.presentation.history

import android.app.Activity
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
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

    @Suppress("DEPRECATION")
    @Test fun savesMixedEvidenceThenSharesTheSameReportWithoutImages() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val catalogue = requireNotNull(GlyphEnglishMeaningCatalogue.fromAssetsOrNull(context))
        val fire = catalogue.references.first { it.graph == "122bv" }
        val drawing = catalogue.imageFor(fire)
        val photo = try { GlyphScanPreviewCodec.encode(drawing, GlyphCrop()) } finally { drawing.recycle() }
        val candidate = GlyphScanCandidate(fire.twkmSign, fire.reading, fire.english, 1.0,
            referenceGraph = fire.graph, matchedReferenceDrawing = true)
        val scan = TranslationRecord(translationId = "exact", glyphScanRecord = true,
            createdAtMillis = 1700000000000L, glyphImageBase64 = photo, glyphCandidates = listOf(candidate))
        val scans = listOf(scan, scan.copy(translationId = "suggested",
            glyphCandidates = listOf(candidate.copy(visualOverlap = .93, matchedReferenceDrawing = false))),
            scan.copy(translationId = "unmatched", glyphCandidates = emptyList(), glyphResultNote = "No clear glyph region found."))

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
            compose.onNodeWithText("Save PDF").performClick()
            compose.waitUntil(60_000) { compose.onAllNodesWithText("PDF saved.").fetchSemanticsNodes().isNotEmpty() }
            assertTrue(saved.length() > 1000)
            ParcelFileDescriptor.open(saved, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
                android.graphics.pdf.PdfRenderer(descriptor).use { assertTrue(it.pageCount >= 2) }
            }
            saved.copyTo(File(results, "sample-scan-report.pdf"), overwrite = true)

            compose.onNodeWithText("Include images").performScrollTo().performClick()
            compose.onNodeWithText("Share PDF").performClick()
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
