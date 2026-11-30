package com.chuahws.mayalanguageapp.presentation.analytics

import com.chuahws.mayalanguageapp.domain.model.GlyphScanCandidate
import com.chuahws.mayalanguageapp.domain.model.GlyphScanRecords
import com.chuahws.mayalanguageapp.domain.model.InputType
import com.chuahws.mayalanguageapp.domain.model.SavedVocabularyItem
import com.chuahws.mayalanguageapp.domain.model.TranslationRecord
import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Test

class GlyphActivityTest {
    @Test fun groupsAndFiltersRealGlyphAttemptsAndIndependentFavourites() {
        val clock = Calendar.getInstance().apply {
            clear()
            set(2026, Calendar.DECEMBER, 1, 12, 0)
            add(Calendar.DAY_OF_YEAR, (firstDayOfWeek - get(Calendar.DAY_OF_WEEK) + 7) % 7 + 4)
        }
        fun scan(id: String, daysAgo: Int, score: Double = .98) = TranslationRecord(
            translationId = id, userId = "reader", glyphScanRecord = true,
            createdAtMillis = (clock.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -daysAgo) }.timeInMillis,
            glyphCandidates = listOf(GlyphScanCandidate(twkmSign = 122, visualOverlap = score)),
        )
        val today = scan("today", 0)
        val missed = scan("yesterday", 1, .7)
        val week = scan("week", 3)
        val earlier = scan("earlier", 8)
        val glyphFavourites = listOf(
            GlyphScanRecords.makeFavorite(today, clock.timeInMillis),
            GlyphScanRecords.makeFavorite(scan("deleted-scan", 9), clock.timeInMillis),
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
        val timeline = activity.timeline(ActivityFilter.ALL, clock.timeInMillis)
        assertEquals(ActivityPeriod.entries, timeline.keys.toList())
        assertEquals(listOf("today", "yesterday", "week", "earlier"), timeline.values.flatten().map { it.translationId })
        assertEquals(listOf("today", "week", "earlier"),
            activity.timeline(ActivityFilter.FOUND, clock.timeInMillis).values.flatten().map { it.translationId })
        assertEquals(listOf("yesterday"),
            activity.timeline(ActivityFilter.UNMATCHED, clock.timeInMillis).values.flatten().map { it.translationId })
        assertEquals(listOf("today"),
            activity.timeline(ActivityFilter.FAVOURITED, clock.timeInMillis).values.flatten().map { it.translationId })
    }
}
