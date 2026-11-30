package com.chuahws.mayalanguageapp.presentation.analytics

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.chuahws.mayalanguageapp.domain.model.GlyphScanCandidate
import com.chuahws.mayalanguageapp.domain.model.GlyphScanRecords
import com.chuahws.mayalanguageapp.domain.model.TranslationRecord
import com.chuahws.mayalanguageapp.integration.glyph.GlyphCrop
import com.chuahws.mayalanguageapp.integration.glyph.GlyphScanPreviewCodec
import com.chuahws.mayalanguageapp.presentation.theme.MayaTranslateTheme
import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class GlyphActivityScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test fun filtersOpensDetailsAndConfirmsActivityDeletion() {
        val jpeg = Bitmap.createBitmap(14, 14, Bitmap.Config.ARGB_8888).let { image ->
            try {
                image.eraseColor(Color.WHITE)
                GlyphScanPreviewCodec.encode(image, GlyphCrop())
            } finally {
                image.recycle()
            }
        }
        val now = Calendar.getInstance()
        val found = TranslationRecord(translationId = "found", userId = "reader", glyphScanRecord = true,
            glyphImageBase64 = jpeg, createdAtMillis = now.timeInMillis,
            glyphCandidates = listOf(GlyphScanCandidate(122, "K’AK’", "fire", .98, referenceGraph = "122bv")))
        val missed = found.copy(translationId = "missed", glyphCandidates = emptyList(),
            createdAtMillis = now.apply { add(Calendar.DAY_OF_YEAR, -1) }.timeInMillis)
        val history = mutableStateOf(listOf(found, missed, found.copy(translationId = "legacy", glyphScanRecord = false)))
        val saved = listOf(GlyphScanRecords.makeFavorite(found, found.createdAtMillis))
        var deleted: String? = null
        var cleared = false
        var openedScanner = false

        compose.setContent {
            MayaTranslateTheme {
                AnalyticsScreen(history.value, saved,
                    onDelete = { scan -> deleted = scan.translationId; history.value = history.value - scan },
                    onClearActivity = { cleared = true; history.value = history.value.filterNot { it.glyphScanRecord } },
                    onToggleFavourite = {}, onOpenScan = { openedScanner = true }, onOpenFavourites = {},
                    onOpenReports = {}, onOpenReference = { _, _ -> })
            }
        }

        fun scrollTo(label: String) {
            compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(label))
        }
        scrollTo("Total scans")
        compose.onNodeWithText("Total scans").assertExists()
        compose.onNodeWithText("Text translation").assertDoesNotExist()
        scrollTo("Favourited")
        compose.onNodeWithText("Favourited").performClick().assertIsSelected()
        scrollTo("K’AK’")
        compose.onNodeWithText("K’AK’").performClick()
        compose.onNodeWithText("Scan activity").assertExists()
        compose.onNodeWithText("Your scan image").performScrollTo().assertExists()
        compose.onNodeWithText("Catalogue reference").assertExists()
        compose.onNodeWithText("Delete from history").performScrollTo().performClick()
        compose.onNodeWithText("Keep scan").performClick()
        assertEquals(null, deleted)
        compose.onNodeWithText("Delete from history").performScrollTo().performClick()
        compose.onNodeWithText("Delete scan").performClick()
        assertEquals("found", deleted)

        scrollTo("No favourited scans here")
        compose.onNodeWithText("No favourited scans here").assertExists()
        scrollTo("No Results Found")
        compose.onAllNodesWithText("No Results Found").filter(isSelectable()).onFirst().performClick().assertIsSelected()
        scrollTo("Unidentified glyph")
        compose.onNodeWithText("Unidentified glyph").performClick()
        compose.onNodeWithText("No suitable reference was found for this scan.").performScrollTo().assertExists()
        compose.onNodeWithText("Catalogue reference").assertDoesNotExist()
        compose.onNodeWithContentDescription("Close scan details").performClick()

        scrollTo("Clear activity")
        compose.onNodeWithText("Clear activity").performClick()
        compose.onNodeWithText("Clear all scans").performClick()
        assertEquals(true, cleared)
        assertEquals(1, saved.size)
        scrollTo("All Activities")
        compose.onNodeWithText("All Activities").performClick()
        scrollTo("Scan a glyph")
        compose.onNodeWithText("Scan a glyph").performClick()
        assertEquals(true, openedScanner)
    }
}
