package com.chuahws.mayalanguageapp.presentation.community

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
}
