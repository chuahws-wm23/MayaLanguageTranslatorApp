package com.chuahws.mayalanguageapp.presentation.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chuahws.mayalanguageapp.domain.model.DictionaryEntry
import com.chuahws.mayalanguageapp.domain.model.GlyphScanCapture
import com.chuahws.mayalanguageapp.domain.model.GlyphScanRecords
import com.chuahws.mayalanguageapp.domain.model.SavedVocabularyItem
import com.chuahws.mayalanguageapp.domain.model.TranslationRecord
import com.chuahws.mayalanguageapp.domain.repository.DictionaryRepository
import com.chuahws.mayalanguageapp.domain.repository.UserDataRepository
import com.chuahws.mayalanguageapp.domain.repository.UserProfileRepository
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class AppDataViewModel(
    private val userDataRepository: UserDataRepository,
    private val userProfileRepository: UserProfileRepository,
    private val dictionaryRepository: DictionaryRepository,
) : ViewModel() {

    private var sessionVersion = 0L
    private val savingEntryIds = mutableSetOf<String>()
    private var refreshQueued = false

    private val _uiState = MutableStateFlow(AppUiState())
    val uiState: StateFlow<AppUiState> = _uiState.asStateFlow()

    fun loadForUser(userId: String) {
        if (
            _uiState.value.userId == userId &&
            _uiState.value.profile != null
        ) {
            return
        }

        if (_uiState.value.userId != userId) clearUser()
        _uiState.update { it.copy(userId = userId) }
        refresh()
    }

    fun clearUser() {
        sessionVersion++
        viewModelScope.coroutineContext.cancelChildren()
        savingEntryIds.clear()
        refreshQueued = false
        _uiState.value = AppUiState()
    }

    fun refresh() {
        val userId = _uiState.value.userId ?: return
        val session = sessionVersion
        if (_uiState.value.loading) {
            refreshQueued = true
            return
        }

        _uiState.update {
            it.copy(loading = true)
        }

        viewModelScope.launch {
            val loaded = runCatching {
                coroutineScope {
                    val profile = async {
                        userProfileRepository.getProfile(userId)
                    }
                    val history = async {
                        userDataRepository.getGlyphHistory(userId)
                    }
                    val saved = async {
                        userDataRepository.getSavedVocabulary(userId)
                    }

                    LoadedUserData(
                        profile = profile.await(),
                        history = history.await(),
                        saved = saved.await(),
                    )
                }
            }
            if (session != sessionVersion) return@launch
            if (refreshQueued) {
                refreshQueued = false
                _uiState.update { it.copy(loading = false) }
                refresh()
                return@launch
            }
            loaded.onSuccess { data ->
                _uiState.update {
                    it.copy(profile = data.profile, history = data.history,
                        savedVocabulary = data.saved, loading = false)
                }
            }.onFailure {
                _uiState.update {
                    it.copy(loading = false, message = "Could not refresh your data. Check your connection and try again.")
                }
            }
        }
    }

    fun loadDictionary(
        query: String = "",
    ) {
        if (_uiState.value.dictionaryLoading) return

        val cleanQuery = query.trim()
        loadDictionaryPage(
            query = cleanQuery,
            limit = DICTIONARY_PAGE_SIZE,
        )
    }

    fun loadMoreDictionary() {
        val state = _uiState.value

        if (
            state.dictionaryLoading ||
            !state.dictionaryHasMore
        ) {
            return
        }

        loadDictionaryPage(
            query = state.dictionaryQuery,
            limit =
                state.dictionaryLimit +
                    DICTIONARY_PAGE_SIZE,
        )
    }

    private fun loadDictionaryPage(
        query: String,
        limit: Int,
    ) {
        _uiState.update {
            it.copy(
                dictionaryLoading = true,
                dictionaryQuery = query,
            )
        }

        viewModelScope.launch {
            runCatching {
                if (query.isBlank()) {
                    dictionaryRepository
                        .browseEntries(limit + 1)
                } else {
                    dictionaryRepository
                        .searchEntries(
                            query = query,
                            limit = limit + 1,
                        )
                }
            }.onSuccess { entries ->
                val hasMore =
                    entries.size > limit

                _uiState.update {
                    it.copy(
                        dictionaryEntries =
                            entries.take(limit),
                        dictionaryLoading =
                            false,
                        dictionaryQuery =
                            query,
                        dictionaryLimit =
                            limit,
                        dictionaryHasMore =
                            hasMore,
                    )
                }
            }.onFailure {
                _uiState.update {
                    it.copy(
                        dictionaryLoading = false,
                        message =
                            "Could not load the dictionary. Check your connection and try again.",
                    )
                }
            }
        }
    }

    fun saveEntry(entry: DictionaryEntry) {
        val userId = _uiState.value.userId ?: return

        if (!savingEntryIds.add(entry.entryId)) {
            return
        }

        if (
            _uiState.value.savedVocabulary.any {
                it.entryId == entry.entryId
            }
        ) {
            savingEntryIds.remove(entry.entryId)
            _uiState.update {
                it.copy(
                    message = "This word is already saved."
                )
            }
            return
        }

        viewModelScope.launch {
            val item = SavedVocabularyItem(
                savedId = "${userId}_${entry.entryId}",
                userId = userId,
                entryId = entry.entryId,
                mayaText = entry.mayaText,
                englishText = entry.englishText,
                pronunciation = entry.pronunciation,
                partOfSpeech = entry.partOfSpeech,
                savedAtMillis = System.currentTimeMillis(),
            )

            runCatching {
                userDataRepository.saveVocabulary(item)
            }.onSuccess {
                _uiState.update {
                    it.copy(
                        message = "Saved to vocabulary."
                    )
                }
                refresh()
            }.onFailure(::showError)

            savingEntryIds.remove(entry.entryId)
        }
    }

    /**
     * Called only after the user starts a glyph image search or deliberately
     * saves a completed research scan. Store the image preview and candidate metadata with the scan.
     */
    fun recordGlyphScan(
        capture: GlyphScanCapture,
        onRecorded: (TranslationRecord?) -> Unit,
    ) {
        val userId = _uiState.value.userId ?: return
        val session = sessionVersion
        if (capture.previewBase64.isEmpty()) {
            _uiState.update {
                it.copy(message = "This glyph preview could not be saved. Try a smaller picture.")
            }
            onRecorded(null)
            return
        }
        val record = GlyphScanRecords.makeHistory(
            userId = userId,
            id = UUID.randomUUID().toString(),
            millis = System.currentTimeMillis(),
            capture = capture,
        )
        viewModelScope.launch {
            runCatching { userDataRepository.recordTranslation(record) }
                .onSuccess {
                    // Protect against a previous user's asynchronous result
                    // appearing after sign-out/account switching.
                    if (session == sessionVersion) {
                        _uiState.update { state ->
                            state.copy(
                                history = (listOf(record) + state.history)
                                    .distinctBy { it.translationId }
                                    .sortedByDescending { it.createdAtMillis },
                            )
                        }
                        onRecorded(record)
                        refresh()
                    }
                }
                .onFailure { error ->
                    if (session == sessionVersion) {
                        showError(error)
                        onRecorded(null)
                    }
                }
        }
    }

    fun setGlyphRegionDamage(
        record: TranslationRecord,
        region: Int,
        damaged: Boolean,
        onSaved: (TranslationRecord?) -> Unit,
    ) {
        val state = _uiState.value
        val userId = state.userId
        val favouriteId = GlyphScanRecords.favoriteId(record.userId, record.translationId)
        if (userId == null || record.userId != userId || !record.glyphScanRecord ||
            region !in 1..record.glyphRegionCount.coerceIn(1, 64) ||
            favouriteId in state.updatingFavouriteIds || state.clearingGlyphHistory ||
            record.translationId in state.deletingHistoryIds
        ) {
            onSaved(null)
            return
        }

        changeFavourite(favouriteId) { session ->
            try {
                val regions = userDataRepository.setGlyphRegionDamage(userId, record.translationId, region, damaged)
                if (session != sessionVersion) return@changeFavourite
                _uiState.update { current ->
                    current.copy(
                        history = current.history.map { scan ->
                            if (scan.translationId == record.translationId) scan.copy(glyphDamagedRegions = regions) else scan
                        },
                        savedVocabulary = current.savedVocabulary.map { item ->
                            if (item.savedId == favouriteId && item.glyphScanRecord && item.glyphSourceScanId == record.translationId) {
                                item.copy(glyphDamagedRegions = regions)
                            } else item
                        },
                    )
                }
                onSaved(record.copy(glyphDamagedRegions = regions))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (session == sessionVersion) onSaved(null)
                throw error
            }
        }
    }

    fun toggleGlyphFavorite(record: TranslationRecord) {
        val userId = _uiState.value.userId ?: return
        if (!record.glyphScanRecord || record.userId != userId) return
        val id = GlyphScanRecords.favoriteId(userId, record.translationId)
        val existing = _uiState.value.savedVocabulary.firstOrNull { it.savedId == id }
        if (existing != null) {
            removeSaved(existing)
            return
        }

        val sourceScan = _uiState.value.history.firstOrNull { it.translationId == record.translationId } ?: record
        changeFavourite(id) { session ->
            val favorite = GlyphScanRecords.makeFavorite(sourceScan, System.currentTimeMillis())
            userDataRepository.saveVocabulary(favorite)
            if (session != sessionVersion) return@changeFavourite
            _uiState.update {
                it.copy(savedVocabulary = listOf(favorite) + it.savedVocabulary.filterNot { entry -> entry.savedId == id },
                    message = "Scan saved to favourites.")
            }
        }
    }

    fun removeSaved(item: SavedVocabularyItem) {
        if (item.userId != _uiState.value.userId) return
        changeFavourite(item.savedId) { session ->
            userDataRepository.removeSavedVocabulary(item.savedId)
            if (session != sessionVersion) return@changeFavourite
            _uiState.update {
                it.copy(savedVocabulary = it.savedVocabulary.filterNot { entry -> entry.savedId == item.savedId },
                    message = if (item.glyphScanRecord) "Removed from favourites." else "Removed from saved vocabulary.")
            }
        }
    }

    private fun changeFavourite(id: String, change: suspend (Long) -> Unit) {
        val session = sessionVersion
        if (_uiState.value.userId == null || id in _uiState.value.updatingFavouriteIds) return
        _uiState.update { it.copy(updatingFavouriteIds = it.updatingFavouriteIds + id) }
        viewModelScope.launch {
            try {
                change(session)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (session == sessionVersion) showError(error)
            } finally {
                if (session == sessionVersion) {
                    _uiState.update { it.copy(updatingFavouriteIds = it.updatingFavouriteIds - id) }
                    refresh()
                }
            }
        }
    }

    fun deleteHistory(record: TranslationRecord) {
        val userId = _uiState.value.userId ?: return
        val session = sessionVersion
        if (record.userId != userId || _uiState.value.clearingGlyphHistory ||
            record.translationId in _uiState.value.deletingHistoryIds) return
        val id = record.translationId
        _uiState.update { it.copy(deletingHistoryIds = it.deletingHistoryIds + id) }
        viewModelScope.launch {
            try {
                userDataRepository.deleteTranslation(id, userId)
                if (session == sessionVersion) _uiState.update {
                    it.copy(history = it.history.filterNot { item -> item.translationId == id },
                        message = "Scan removed from history.")
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (session == sessionVersion) showError(error)
            } finally {
                if (session == sessionVersion) {
                    _uiState.update { it.copy(deletingHistoryIds = it.deletingHistoryIds - id) }
                    refresh()
                }
            }
        }
    }

    fun clearGlyphHistory() {
        val userId = _uiState.value.userId ?: return
        val session = sessionVersion
        if (_uiState.value.clearingGlyphHistory || _uiState.value.deletingHistoryIds.isNotEmpty()) return
        val visibleScanIds = _uiState.value.history.filter(TranslationRecord::glyphScanRecord)
            .map(TranslationRecord::translationId).toSet()
        _uiState.update { it.copy(clearingGlyphHistory = true) }
        viewModelScope.launch {
            try {
                userDataRepository.clearGlyphHistory(userId)
                if (session == sessionVersion) _uiState.update {
                    it.copy(history = it.history.filterNot { record -> record.translationId in visibleScanIds },
                        message = "Scan history cleared.")
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (session == sessionVersion) _uiState.update {
                    it.copy(message = "Couldn’t finish clearing scan history. Check your connection and try again.")
                }
            } finally {
                if (session == sessionVersion) {
                    _uiState.update { it.copy(clearingGlyphHistory = false) }
                    refresh()
                }
            }
        }
    }

    fun updateDisplayName(displayName: String) {
        val profile = _uiState.value.profile ?: return
        val userId = _uiState.value.userId ?: return
        val session = sessionVersion
        if (profile.userId != userId) return
        val cleanName = displayName.trim()

        if (cleanName.length < 2) {
            _uiState.update {
                it.copy(
                    message =
                        "Enter at least two characters."
                )
            }
            return
        }

        viewModelScope.launch {
            val updated = profile.copy(
                displayName = cleanName,
                updatedAtMillis =
                    System.currentTimeMillis(),
            )

            runCatching {
                userProfileRepository.updateProfile(updated)
            }.onSuccess {
                if (_uiState.value.userId != userId || session != sessionVersion) return@launch
                _uiState.update {
                    it.copy(
                        profile = updated,
                        message = "Profile updated.",
                    )
                }
            }.onFailure { error ->
                if (_uiState.value.userId == userId && session == sessionVersion) showError(error)
            }
        }
    }

    fun clearMessage() {
        _uiState.update {
            it.copy(message = null)
        }
    }

    private fun showError(error: Throwable) {
        _uiState.update {
            it.copy(
                loading = false,
                dictionaryLoading = false,
                message =
                    error.message
                        ?.takeIf { it.isNotBlank() }
                        ?: "Something went wrong. Please try again.",
            )
        }
    }

    private data class LoadedUserData(
        val profile:
            com.chuahws.mayalanguageapp.domain.model.UserProfile?,
        val history:
            List<com.chuahws.mayalanguageapp.domain.model.TranslationRecord>,
        val saved: List<SavedVocabularyItem>,
    )

    private companion object {
        const val DICTIONARY_PAGE_SIZE = 100
    }
}
