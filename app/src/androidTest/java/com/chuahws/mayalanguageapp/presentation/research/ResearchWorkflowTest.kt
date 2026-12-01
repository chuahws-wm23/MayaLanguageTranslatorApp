package com.chuahws.mayalanguageapp.presentation.research

import android.graphics.Bitmap
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.chuahws.mayalanguageapp.domain.model.GlyphScanCandidate
import com.chuahws.mayalanguageapp.domain.model.TranslationRecord
import com.chuahws.mayalanguageapp.presentation.history.ReportPreview
import com.chuahws.mayalanguageapp.presentation.dictionary.ArchiveEntry
import com.chuahws.mayalanguageapp.presentation.dictionary.DictionaryNotebook
import com.chuahws.mayalanguageapp.presentation.dictionary.DictionaryNotebookStore
import com.chuahws.mayalanguageapp.presentation.dictionary.GlyphDictionaryHubScreen
import com.chuahws.mayalanguageapp.presentation.dictionary.ResearchNote
import com.chuahws.mayalanguageapp.presentation.dictionary.ResearchNoteEditor
import com.chuahws.mayalanguageapp.presentation.theme.MayaTranslateTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.util.UUID

class ResearchWorkflowTest {
    @get:Rule val compose = createComposeRule()

    @Test fun notesPageReadsAndEditsTheExistingDictionaryNotebook() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val account = UUID.randomUUID().toString()
        val store = DictionaryNotebookStore(context, account)
        val original = DictionaryNotebook(
            notes = mapOf("word-122" to ResearchNote("Compare the central panel", "Catalogue source")),
            sets = mapOf("Fire signs" to listOf("word-122")),
        )
        store.save(original)
        val session = mutableStateOf(0)
        try {
            compose.setContent {
                MayaTranslateTheme {
                    key(session.value) { GlyphDictionaryHubScreen(accountId = account, notesOnly = true) }
                }
            }
            compose.waitUntil(20_000) {
                compose.onAllNodesWithText("Compare the central panel").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("Search notes").performTextInput("unmatched")
            compose.onNodeWithText("No matching notes").assertExists()
            compose.onNodeWithText("Search notes").performTextClearance()
            compose.onNodeWithText("Edit").performScrollTo().performClick()
            compose.onNodeWithText("What can you see?").assertDoesNotExist()
            compose.onNodeWithText("Writing prompts").performScrollTo().performClick()
            compose.onNodeWithText("What can you see?").performScrollTo().assertIsDisplayed()
            compose.onNodeWithText("Writing prompts").performScrollTo().performClick()
            compose.onNodeWithText("Your note").performTextReplacement("Updated fire note")
            compose.onNodeWithText("Save note").performClick()
            compose.onNodeWithText("Updated fire note").assertExists()
            assertEquals(original.sets, store.load().sets)

            compose.runOnIdle { session.value++ }
            compose.waitUntil(20_000) {
                compose.onAllNodesWithText("Updated fire note").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("Catalogue source").assertExists()
        } finally {
            store.save(DictionaryNotebook())
        }
    }
    @Test fun newNoteShowsGuidanceAndSavesFreeTextOnACompactDarkScreen() {
        val entry = ArchiveEntry("word-122", "K’AK’", "fire", "fire", 1,
            image = { error("The note editor does not request artwork") }, caption = { "" }, graph = { "122bv" })
        var saved: ResearchNote? = null
        compose.setContent {
            MayaTranslateTheme(darkTheme = true) {
                ResearchNoteEditor(entry, ResearchNote(), onSave = { saved = it }, onClose = {})
            }
        }
        compose.onNodeWithText("What can you see?").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("What do you want to check?").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Save note").assertIsNotEnabled()

        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        instrumentation.uiAutomation.takeScreenshot()?.let { screenshot ->
            try {
                val folder = requireNotNull(context.getExternalFilesDir("screenshots"))
                File(folder, "guided-research-note.png").outputStream().use {
                    screenshot.compress(Bitmap.CompressFormat.PNG, 100, it)
                }
            } finally { screenshot.recycle() }
        }

        compose.onNodeWithText("Your note").performScrollTo().performTextReplacement("The lower edge is broken.")
        compose.onNodeWithText("Source link or citation").performScrollTo().performTextReplacement("Object A-17")
        compose.onNodeWithText("Save note").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(ResearchNote("The lower edge is broken.", "Object A-17"), saved) }
    }

    @Test fun reportPreviewIncludesSavedNotesOnlyWhenSelected() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val account = UUID.randomUUID().toString()
        val store = DictionaryNotebookStore(context, account)
        val savedNote = "Check the crosshatching against the original image"
        store.save(DictionaryNotebook(notes = mapOf("word-122" to ResearchNote(savedNote, "Object catalogue"))))
        try {
            val scan = TranslationRecord(
                translationId = "research-report", userId = account, glyphScanRecord = true,
                glyphCandidates = listOf(GlyphScanCandidate(twkmSign = 122, reading = "K'AK'", englishGloss = "fire", visualOverlap = .96)),
            )
            compose.setContent { MayaTranslateTheme { ReportPreview(listOf(scan), onClose = {}) } }
            val includeNotes = compose.onNodeWithText("Include saved research notes")
            includeNotes.performScrollTo().assertIsOff()
            compose.onNodeWithText(savedNote).assertDoesNotExist()
            includeNotes.performClick().assertIsOn()
            compose.onNodeWithText(savedNote).assertExists()
            compose.onNodeWithText("Object catalogue").assertExists()
        } finally {
            store.save(DictionaryNotebook())
        }
    }

}
