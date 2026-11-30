package com.chuahws.mayalanguageapp.presentation.community

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.chuahws.mayalanguageapp.data.repository.CommunityPost
import com.chuahws.mayalanguageapp.presentation.theme.MayaTranslateTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CommunityDiscussionCardTest {
    @get:Rule val compose = createComposeRule()

    @Test fun photoAndTextCardsBothOpenTheirDiscussions() {
        val photoPost = CommunityPost("fire", "Fire glyph variant", "Where does this form occur?",
            "reader", "Maya reader", null, true)
        val textPost = photoPost.copy(id = "context", title = "Reading an inscription", hasImage = false)
        val opened = mutableListOf<String>()
        val photo = ImageBitmap(30, 30)
        compose.setContent {
            MayaTranslateTheme {
                Column(Modifier.width(280.dp)) {
                    CommunityDiscussionCard(photoPost, photo) { opened += photoPost.id }
                    CommunityDiscussionCard(textPost, null) { opened += textPost.id }
                }
            }
        }
        compose.onNodeWithContentDescription("Attached glyph photo").assertIsDisplayed().performClick()
        compose.onNodeWithText("Reading an inscription").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(listOf("fire", "context"), opened) }
    }

    @Test fun backAndActionsStayVisibleAfterScrollingComments() {
        var returnedToForum = false
        var postedComment: String? = null
        compose.setContent {
            MayaTranslateTheme {
                var liked by remember { mutableStateOf(false) }
                var showEditor by remember { mutableStateOf(false) }
                if (showEditor) {
                    CommunityEditor(commentOn = "Fire glyph variant", onClose = { showEditor = false },
                        onPublish = { _, _, body, _ -> postedComment = body },
                        onPublished = { showEditor = false })
                } else {
                    Column(Modifier.fillMaxSize()) {
                        DiscussionToolbar(onBack = { returnedToForum = true }, onRefresh = {}, enabled = true)
                        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                            repeat(60) { Text("Comment ${it + 1}") }
                        }
                        DiscussionActionBar(liked, if (liked) 1L else 0L, canLike = true, error = null,
                            onLike = { liked = !liked }, onComment = { showEditor = true })
                    }
                }
            }
        }

        compose.onNodeWithText("Comment 60").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Back to forum").assertIsDisplayed()
        compose.onNodeWithText("Like").assertIsDisplayed().performClick()
        compose.onNodeWithText("1").assertIsDisplayed()
        compose.onNodeWithText("Liked").assertIsDisplayed().performClick()
        compose.onNodeWithText("Like").assertIsDisplayed()
        compose.onNodeWithText("Add comment").assertIsDisplayed().performClick()
        compose.onNode(hasText("Comment") and hasSetTextAction()).performTextReplacement("Compare the second sign.")
        compose.onNodeWithText("Post comment").performClick()
        compose.onNodeWithText("Back to forum").performClick()
        compose.runOnIdle {
            assertEquals("Compare the second sign.", postedComment)
            assertEquals(true, returnedToForum)
        }
    }
}
