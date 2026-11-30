package com.chuahws.mayalanguageapp.presentation.analytics

import com.chuahws.mayalanguageapp.domain.model.GlyphScanCandidate
import com.chuahws.mayalanguageapp.domain.model.GlyphScanRecords
import com.chuahws.mayalanguageapp.domain.model.InputType
import com.chuahws.mayalanguageapp.domain.model.SavedVocabularyItem
import com.chuahws.mayalanguageapp.domain.model.TranslationRecord
import org.junit.Assert.assertEquals
import org.junit.Test

class GlyphActivityTest {
    @Test fun countsRealGlyphAttemptsAndIndependentFavourites() {
        fun scan(id: String, score: Double = .98) = TranslationRecord(
            translationId = id, userId = "reader", glyphScanRecord = true,
            glyphCandidates = listOf(GlyphScanCandidate(twkmSign = 122, visualOverlap = score)),
        )
        val today = scan("today")
        val missed = scan("yesterday", .7)
        val week = scan("week")
        val earlier = scan("earlier")
        val glyphFavourites = listOf(
            GlyphScanRecords.makeFavorite(today, 1234L),
            GlyphScanRecords.makeFavorite(scan("deleted-scan"), 1234L),
        )
        val activity = GlyphActivity(
            listOf(today, earlier, week, missed, today,
                today.copy(translationId = "old-text", inputType = InputType.TEXT.name, glyphScanRecord = false),
                today.copy(translationId = "old-voice", inputType = InputType.VOICE.name, glyphScanRecord = false)),
            glyphFavourites + SavedVocabularyItem(savedId = "old-vocabulary"),
        )

        assertEquals(4, activity.scans.size)
        assertEquals(3, activity.foundCount)
        assertEquals(1, activity.unmatchedCount)
        assertEquals(2, activity.favouriteCount)
    }
}
