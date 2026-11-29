package com.chuahws.mayalanguageapp.presentation.community

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.util.Base64
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.core.app.ActivityOptionsCompat
import androidx.core.content.FileProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.chuahws.mayalanguageapp.data.repository.COMMUNITY_IMAGE_LIMIT
import com.chuahws.mayalanguageapp.data.repository.CommunityDecision
import com.chuahws.mayalanguageapp.presentation.theme.MayaTranslateTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class CommunityEditorTest {
    @get:Rule val compose = createComposeRule()

    private fun field(name: String) = compose.onNode(hasText(name) and hasSetTextAction())

    @Test fun previewRejectAndResubmitAQuestionWithoutTheOptionalPhoto() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = File(context.cacheDir, "images").apply { mkdirs() }
        val image = File.createTempFile("community-photo-", ".png", directory)
        val bitmap = Bitmap.createBitmap(1200, 700, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).drawColor(Color.WHITE)
        image.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", image)
        val owner = object : ActivityResultRegistryOwner {
            override val activityResultRegistry = object : ActivityResultRegistry() {
                override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I,
                    options: ActivityOptionsCompat?) {
                    assertTrue(contract is ActivityResultContracts.PickVisualMedia)
                    dispatchResult(requestCode, Activity.RESULT_OK, Intent().setData(uri))
                }
            }
        }
        val sentImages = mutableListOf<String?>()
        var final: CommunityDecision? = null
        try {
            compose.setContent {
                MayaTranslateTheme {
                    CompositionLocalProvider(LocalActivityResultRegistryOwner provides owner) {
                        CommunityEditor(replyTo = null, onClose = {},
                            onSubmit = { _, title, details, photo ->
                                assertEquals("How was the fire glyph used?", title)
                                assertEquals("Where does this glyph appear?", details)
                                sentImages += photo
                                if (photo != null) CommunityDecision("rejected", "The photo does not show Maya glyphs.", null)
                                else CommunityDecision("pending", "A reviewer will check the reading.", null)
                            }, onAccepted = { final = it })
                    }
                }
            }
            compose.onNodeWithText("Submit for review").assertIsNotEnabled()
            field("Question title").performScrollTo().performTextReplacement("How was the fire glyph used?")
            field("Details").performScrollTo().performTextReplacement("Where does this glyph appear?")
            compose.onNodeWithText("Choose photo").performScrollTo().performClick()
            compose.waitUntil(20_000) {
                compose.onAllNodesWithContentDescription("Selected Maya glyph photo").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithContentDescription("Selected Maya glyph photo").performScrollTo().assertIsDisplayed()
            val screenshots = requireNotNull(context.getExternalFilesDir("screenshots")).apply { mkdirs() }
            File(screenshots, "forum-photo-preview.png").outputStream().use {
                compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
            }
            compose.onNodeWithText("Submit for review").assertIsEnabled().performClick()
            compose.onNodeWithText("The photo does not show Maya glyphs.").assertIsDisplayed()
            field("Question title").assertTextContains("How was the fire glyph used?")
            assertNull(final)
            val encoded = requireNotNull(sentImages.single())
            val uploaded = Base64.decode(encoded, Base64.NO_WRAP)
            assertTrue(uploaded.size <= COMMUNITY_IMAGE_LIMIT)
            assertEquals(0xff, uploaded[0].toInt() and 255)
            assertEquals(0xd8, uploaded[1].toInt() and 255)
            compose.onNodeWithText("Remove").performScrollTo().performClick()
            compose.onNodeWithContentDescription("Selected Maya glyph photo").assertDoesNotExist()
            compose.onNodeWithText("Submit for review").performClick()
            compose.runOnIdle {
                assertEquals("pending", final?.status)
                assertEquals(2, sentImages.size)
                assertNull(sentImages[1])
            }
        } finally { image.delete() }
    }
}
