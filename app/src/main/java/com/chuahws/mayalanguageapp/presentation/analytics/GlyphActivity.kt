package com.chuahws.mayalanguageapp.presentation.analytics

import com.chuahws.mayalanguageapp.domain.model.SavedVocabularyItem
import com.chuahws.mayalanguageapp.domain.model.TranslationRecord
import com.chuahws.mayalanguageapp.domain.service.GlyphDisplayPolicy

internal class GlyphActivity(history: List<TranslationRecord>, saved: List<SavedVocabularyItem>) {
    val scans = history.filter(TranslationRecord::glyphScanRecord)
        .distinctBy { it.userId to it.translationId }
    val foundCount = scans.count { GlyphDisplayPolicy.visible(it.glyphCandidates).isNotEmpty() }
    val unmatchedCount = scans.size - foundCount
    val favouriteCount = saved.filter(SavedVocabularyItem::glyphScanRecord)
        .distinctBy { it.userId to it.savedId }.size
}
