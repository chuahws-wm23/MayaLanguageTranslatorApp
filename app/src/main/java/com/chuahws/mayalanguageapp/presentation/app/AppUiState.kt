package com.chuahws.mayalanguageapp.presentation.app

import com.chuahws.mayalanguageapp.domain.model.DictionaryEntry
import com.chuahws.mayalanguageapp.domain.model.SavedVocabularyItem
import com.chuahws.mayalanguageapp.domain.model.TranslationRecord
import com.chuahws.mayalanguageapp.domain.model.UsageAnalytics
import com.chuahws.mayalanguageapp.domain.model.UserProfile

data class AppUiState(
    val userId: String? = null,
    val profile: UserProfile? = null,
    val history: List<TranslationRecord> = emptyList(),
    val savedVocabulary: List<SavedVocabularyItem> = emptyList(),
    val analytics: UsageAnalytics = UsageAnalytics(),
    val updatingFavouriteIds: Set<String> = emptySet(),
    val deletingHistoryIds: Set<String> = emptySet(),
    val clearingGlyphHistory: Boolean = false,

    val dictionaryEntries: List<DictionaryEntry> = emptyList(),
    val dictionaryLoading: Boolean = false,
    val dictionaryQuery: String = "",
    val dictionaryLimit: Int = 100,
    val dictionaryHasMore: Boolean = false,


    val loading: Boolean = false,
    val message: String? = null,
)
