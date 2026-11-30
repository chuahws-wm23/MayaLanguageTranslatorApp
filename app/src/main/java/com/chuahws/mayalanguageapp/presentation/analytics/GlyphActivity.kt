package com.chuahws.mayalanguageapp.presentation.analytics

import com.chuahws.mayalanguageapp.domain.model.GlyphScanRecords
import com.chuahws.mayalanguageapp.domain.model.SavedVocabularyItem
import com.chuahws.mayalanguageapp.domain.model.TranslationRecord
import com.chuahws.mayalanguageapp.domain.service.GlyphDisplayPolicy
import java.util.Calendar

internal enum class ActivityFilter(val label: String, val emptyTitle: String) {
    ALL("All Activities", "No scan activity yet"),
    FOUND("Results Found", "No successful recognitions yet"),
    UNMATCHED("No Results Found", "No unsuccessful recognitions to display"),
    FAVOURITED("Favourited", "No favourited scans here"),
}

internal enum class ActivityPeriod(val label: String) {
    TODAY("Today"),
    YESTERDAY("Yesterday"),
    THIS_WEEK("This Week"),
    EARLIER("Earlier"),
}

internal class GlyphActivity(history: List<TranslationRecord>, saved: List<SavedVocabularyItem>) {
    val scans = history.asSequence().filter(TranslationRecord::glyphScanRecord)
        .sortedByDescending(TranslationRecord::createdAtMillis)
        .distinctBy { it.userId to it.translationId }
        .map { it.copy(glyphCandidates = GlyphDisplayPolicy.visible(it.glyphCandidates)) }
        .toList()
    private val favourites = saved.filter(SavedVocabularyItem::glyphScanRecord)
        .distinctBy { it.userId to it.savedId }
    private val favouriteIds = favourites.map { it.userId to it.savedId }.toSet()
    private val favouriteSources = favourites.filter { it.glyphSourceScanId.isNotBlank() }
        .map { it.userId to it.glyphSourceScanId }.toSet()

    val foundCount = scans.count { it.glyphCandidates.isNotEmpty() }
    val unmatchedCount = scans.size - foundCount
    val favouriteCount = favourites.size

    fun isFavourited(scan: TranslationRecord): Boolean =
        (scan.userId to scan.translationId) in favouriteSources ||
            (scan.userId to GlyphScanRecords.favoriteId(scan.userId, scan.translationId)) in favouriteIds

    fun timeline(filter: ActivityFilter, now: Long = System.currentTimeMillis()): Map<ActivityPeriod, List<TranslationRecord>> {
        val today = Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val yesterday = (today.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -1) }
        val weekStart = (today.clone() as Calendar).apply {
            add(Calendar.DAY_OF_YEAR, -((get(Calendar.DAY_OF_WEEK) - firstDayOfWeek + 7) % 7))
        }
        return scans.filter { scan ->
            when (filter) {
                ActivityFilter.ALL -> true
                ActivityFilter.FOUND -> scan.glyphCandidates.isNotEmpty()
                ActivityFilter.UNMATCHED -> scan.glyphCandidates.isEmpty()
                ActivityFilter.FAVOURITED -> isFavourited(scan)
            }
        }.groupBy { scan ->
            when {
                scan.createdAtMillis >= today.timeInMillis -> ActivityPeriod.TODAY
                scan.createdAtMillis >= yesterday.timeInMillis -> ActivityPeriod.YESTERDAY
                scan.createdAtMillis >= weekStart.timeInMillis -> ActivityPeriod.THIS_WEEK
                else -> ActivityPeriod.EARLIER
            }
        }
    }
}
