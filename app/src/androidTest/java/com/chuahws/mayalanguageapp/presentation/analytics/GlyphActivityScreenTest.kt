package com.chuahws.mayalanguageapp.presentation.analytics

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.chuahws.mayalanguageapp.domain.model.GlyphScanCandidate
import com.chuahws.mayalanguageapp.domain.model.GlyphScanRecords
import com.chuahws.mayalanguageapp.domain.model.TranslationRecord
import com.chuahws.mayalanguageapp.presentation.history.weeklyScanActivity
import com.chuahws.mayalanguageapp.presentation.theme.MayaTranslateTheme
import java.io.File
import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class GlyphActivityScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test fun showsTheWeeklyChartAndReloadsTheForumCountAfterAnError() {
        val today = Calendar.getInstance()
        val found = TranslationRecord(translationId = "found", userId = "reader", glyphScanRecord = true,
            createdAtMillis = today.timeInMillis,
            glyphCandidates = listOf(GlyphScanCandidate(122, "K’AK’", "fire", .98, referenceGraph = "122bv")))
        val yesterday = (today.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -1) }
        val missed = found.copy(translationId = "missed", glyphCandidates = emptyList(), createdAtMillis = yesterday.timeInMillis)
        val history = listOf(found, missed)
        val days = weeklyScanActivity(history, today.timeInMillis)
        var attempts = 0
        var openedHistory = false
        var openedForum = false
        val loadCount: suspend () -> Long = {
            if (++attempts == 1) error("First request failed")
            12L
        }

        compose.setContent {
            MayaTranslateTheme {
                AnalyticsScreen(history, listOf(GlyphScanRecords.makeFavorite(found, found.createdAtMillis)),
                    onOpenScan = {}, onOpenHistory = { openedHistory = true }, onOpenReports = {},
                    onOpenForum = { openedForum = true }, loadForumPostCount = loadCount)
            }
        }

        fun scrollTo(text: String) = compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(text))
        scrollTo("Scan activity")
        compose.onNodeWithText("Last 7 days").assertExists()
        compose.onNodeWithText("Recent activity").assertDoesNotExist()
        val yesterdayColumn = compose.onNodeWithContentDescription(days[5].date)
        yesterdayColumn.performClick().assertIsSelected()
        compose.onNodeWithText("${days[5].date} · 0 with a reference, 1 without").assertExists()

        scrollTo("View scan history")
        compose.onNodeWithText("View scan history").performClick()
        assertEquals(true, openedHistory)
        scrollTo("Forum posts")
        compose.onNodeWithText("Couldn’t load your post count.").assertExists()
        compose.onNodeWithText("Retry").performClick()
        compose.onNodeWithText("12").assertExists()
        compose.onNodeWithText("Open forum").performClick()
        assertEquals(true, openedForum)

        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val folder = requireNotNull(context.getExternalFilesDir("screenshots")).apply { mkdirs() }
        File(folder, "activity-weekly-and-forum.png").outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }
}
