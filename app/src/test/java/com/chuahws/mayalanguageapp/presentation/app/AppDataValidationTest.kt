package com.chuahws.mayalanguageapp.presentation.app

import com.chuahws.mayalanguageapp.data.repository.*
import com.chuahws.mayalanguageapp.domain.model.*
import com.chuahws.mayalanguageapp.domain.repository.*
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import org.junit.*
import org.junit.Assert.*

@OptIn(ExperimentalCoroutinesApi::class)
class AppDataValidationTest {
    @Before fun setup() { Dispatchers.setMain(StandardTestDispatcher()) }
    @After fun cleanup() { Dispatchers.resetMain() }
    private fun vm(data: UserDataRepository = InMemoryUserDataRepository(), profiles: UserProfileRepository = InMemoryUserProfileRepository()) =
        AppDataViewModel(data, profiles, InMemoryDictionaryRepository(emptyList()))

    @Test fun switchingAccountsClearsPreviousDataBeforeNewLoad() = runTest {
        val profiles = InMemoryUserProfileRepository()
        profiles.createProfile(UserProfile(userId = "a", displayName = "Alice"))
        profiles.createProfile(UserProfile(userId = "b", displayName = "Bob"))
        val data = InMemoryUserDataRepository()
        data.recordTranslation(TranslationRecord(translationId = "a-scan", userId = "a", glyphScanRecord = true))
        val model = vm(data, profiles)
        model.loadForUser("a"); advanceUntilIdle()
        assertEquals("Alice", model.uiState.value.profile?.displayName)
        model.loadForUser("b")
        assertNull(model.uiState.value.profile)
        assertTrue(model.uiState.value.history.isEmpty())
        advanceUntilIdle()
        assertEquals("Bob", model.uiState.value.profile?.displayName)
        model.clearUser()
    }

    @Test fun delayedRefreshCannotRepopulateSignedOutState() = runTest {
        val gate = CompletableDeferred<Unit>()
        val profiles = object : UserProfileRepository by InMemoryUserProfileRepository() {
            override suspend fun getProfile(userId: String): UserProfile = withContext(NonCancellable) {
                gate.await(); UserProfile(userId = userId, displayName = "Old account")
            }
        }
        val model = vm(profiles = profiles)
        model.loadForUser("a"); runCurrent()
        model.clearUser(); gate.complete(Unit); advanceUntilIdle()
        assertEquals(AppUiState(), model.uiState.value)
    }

    @Test fun savedAndHistoryMutationsRejectRecordsFromAnotherAccount() = runTest {
        var calls = 0
        val data = object : UserDataRepository by InMemoryUserDataRepository() {
            override suspend fun removeSavedVocabulary(savedId: String) { calls++ }
            override suspend fun deleteTranslation(translationId: String, userId: String) { calls++ }
        }
        val model = vm(data)
        model.loadForUser("a"); advanceUntilIdle()
        model.removeSaved(SavedVocabularyItem(savedId = "b-saved", userId = "b"))
        model.deleteHistory(TranslationRecord(translationId = "b-scan", userId = "b"))
        advanceUntilIdle()
        assertEquals(0, calls)
        model.clearUser()
    }

    @Test fun deletingHistoryRefreshesActivityTotals() = runTest {
        val data = InMemoryUserDataRepository()
        val record = TranslationRecord(translationId = "scan", userId = "a", glyphScanRecord = true)
        data.recordTranslation(record)
        val model = vm(data)
        model.loadForUser("a"); advanceUntilIdle()
        assertEquals(1L, model.uiState.value.analytics.totalTranslations)
        model.deleteHistory(record); advanceUntilIdle()
        assertTrue(model.uiState.value.history.isEmpty())
        assertEquals(0L, model.uiState.value.analytics.totalTranslations)
        model.clearUser()
    }

    @Test fun starredScanSurvivesClearAndReloadWhileUnstarringLeavesHistory() = runTest {
        val records = InMemoryUserDataRepository()
        var blockRefresh = false
        val release = CompletableDeferred<Unit>()
        val data = object : UserDataRepository by records {
            override suspend fun getSavedVocabulary(userId: String): List<SavedVocabularyItem> {
                val snapshot = records.getSavedVocabulary(userId)
                if (blockRefresh) release.await()
                return snapshot
            }
        }
        val scan = GlyphScanRecords.makeHistory("a", "scan", 123, GlyphScanCapture("saved-photo",
            listOf(GlyphScanCandidate(twkmSign = 122, reading = "K’AK’", englishGloss = "fire",
                visualOverlap = .98, referenceGraph = "122bv")), resultNote = "Original result"))
        val legacy = TranslationRecord(translationId = "text", userId = "a")
        val other = scan.copy(translationId = "other", userId = "b")
        listOf(scan, legacy, other).forEach { records.recordTranslation(it) }

        val model = vm(data)
        model.loadForUser("a")
        advanceUntilIdle()
        blockRefresh = true
        model.refresh()
        runCurrent()
        model.toggleGlyphFavorite(scan.copy(glyphCandidates = emptyList()))
        runCurrent()
        assertEquals("122bv", model.uiState.value.savedVocabulary.single().glyphCandidates.single().referenceGraph)
        blockRefresh = false
        release.complete(Unit)
        advanceUntilIdle()
        val saved = model.uiState.value.savedVocabulary.single()
        assertEquals(scan.createdAtMillis, saved.glyphScannedAtMillis)
        assertEquals(scan.glyphImageBase64, saved.glyphImageBase64)
        assertEquals(scan.glyphResultNote, saved.glyphResultNote)

        model.removeSaved(saved)
        advanceUntilIdle()
        assertTrue(model.uiState.value.savedVocabulary.isEmpty())
        assertTrue(model.uiState.value.history.contains(scan))
        model.toggleGlyphFavorite(scan)
        advanceUntilIdle()
        model.clearGlyphHistory()
        advanceUntilIdle()
        assertEquals(listOf(other), records.getHistory("b"))
        model.clearUser()

        val reopened = vm(data)
        reopened.loadForUser("a")
        advanceUntilIdle()
        assertEquals(listOf(legacy), reopened.uiState.value.history)
        assertEquals(scan.translationId, reopened.uiState.value.savedVocabulary.single().glyphSourceScanId)
        reopened.clearUser()
    }

    @Test fun profileRejectsBlankNameAndTrimsValidName() = runTest {
        val profiles = InMemoryUserProfileRepository()
        profiles.createProfile(UserProfile(userId = "a", displayName = "Alice"))
        val model = vm(profiles = profiles)
        model.loadForUser("a"); advanceUntilIdle()
        model.updateDisplayName("  "); advanceUntilIdle()
        assertEquals("Alice", profiles.getProfile("a")?.displayName)
        model.updateDisplayName("  Explorer  "); advanceUntilIdle()
        assertEquals("Explorer", profiles.getProfile("a")?.displayName)
        model.clearUser()
    }
}
