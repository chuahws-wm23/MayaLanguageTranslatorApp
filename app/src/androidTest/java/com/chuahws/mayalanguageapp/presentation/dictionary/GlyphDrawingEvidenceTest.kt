package com.chuahws.mayalanguageapp.presentation.dictionary

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.chuahws.mayalanguageapp.integration.glyph.GlyphEnglishMeaningCatalogue
import com.chuahws.mayalanguageapp.presentation.theme.MayaTranslateTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GlyphDrawingEvidenceTest {
    @get:Rule val compose = createComposeRule()

    @Test fun changingFireVariantsUpdatesTheExplanationAndExactSource() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val catalogue = requireNotNull(GlyphEnglishMeaningCatalogue.fromAssetsOrNull(context))
        val drawings = catalogue.references.filter { it.twkmSign == 122 }
        val entry = ArchiveEntry("word-122", "fire", "K'AK'", "fire", drawings.size,
            image = { catalogue.imageFor(drawings[it]) },
            caption = { "TWKM #122 · ${drawings[it].graph}" },
            graph = { drawings[it].graph },
            word = drawings.first(),
            drawingSource = { drawings[it].drawingSource })
        val opened = mutableListOf<String>()
        val browser = object : UriHandler {
            override fun openUri(uri: String) { opened.add(uri) }
        }
        compose.setContent {
            MayaTranslateTheme {
                CompositionLocalProvider(LocalUriHandler provides browser) {
                    ArchiveEntryDialog(entry, drawings.indexOfFirst { it.graph == "122bv" },
                        compareLabel = "Compare", onCompare = {}, onStudy = {}, onNote = {},
                        closeLabel = "Close", onDismiss = {})
                }
            }
        }

        compose.onNodeWithText("Start with the two curls", substring = true).performScrollTo().assertIsDisplayed()
        compose.waitUntil(20_000) { compose.onAllNodesWithText("Oxpemul, Stela 7").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Oxpemul, Stela 7").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Open drawing source").performScrollTo().performClick()

        compose.onNodeWithContentDescription("Next drawing").performScrollTo().performClick()
        compose.onNodeWithText("Look for three curls", substring = true).performScrollTo().assertIsDisplayed()
        val noOccurrence = "The catalogue snapshot has no recorded occurrence for this form."
        compose.waitUntil(20_000) { compose.onAllNodesWithText(noOccurrence).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(noOccurrence).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Open drawing source").performScrollTo().performClick()

        compose.runOnIdle {
            assertEquals(listOf(
                "https://classicmayan.org/portal/sc/client/data/images/graphs/3r4st.0.jpg",
                "https://classicmayan.org/portal/sc/client/data/images/graphs/3r9hr.0.jpg",
            ), opened)
        }
    }
}
