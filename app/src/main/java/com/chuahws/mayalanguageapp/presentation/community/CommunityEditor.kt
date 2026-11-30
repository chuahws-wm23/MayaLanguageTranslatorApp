package com.chuahws.mayalanguageapp.presentation.community

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.chuahws.mayalanguageapp.data.repository.CommunityThreadMissing
import com.chuahws.mayalanguageapp.data.repository.POST_BODY_LIMIT
import com.chuahws.mayalanguageapp.data.repository.QUESTION_TITLE_LIMIT
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

@Composable
internal fun CommunityEditor(
    commentOn: String?,
    onClose: () -> Unit,
    onPublish: suspend (String, String, String, String?) -> Unit,
    onPublished: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isComment = commentOn != null
    var title by rememberSaveable { mutableStateOf("") }
    var body by rememberSaveable { mutableStateOf("") }
    var imageUri by rememberSaveable { mutableStateOf<String?>(null) }
    val requestId by rememberSaveable(title, body, imageUri) { mutableStateOf(UUID.randomUUID().toString()) }
    var photo by remember(imageUri) { mutableStateOf<CommunityPhoto?>(null) }
    var photoLoading by remember(imageUri) { mutableStateOf(imageUri != null) }
    var photoError by remember(imageUri) { mutableStateOf<String?>(null) }
    var posting by remember { mutableStateOf(false) }
    var message by rememberSaveable { mutableStateOf<String?>(null) }

    BackHandler(enabled = true) { if (!posting) onClose() }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { candidate ->
        if (candidate != null) {
            imageUri = candidate.toString()
            message = null
        }
    }
    LaunchedEffect(imageUri) {
        val uri = imageUri ?: return@LaunchedEffect
        try {
            photo = withContext(Dispatchers.IO) { prepareCommunityPhoto(context, Uri.parse(uri)) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            photoError = "This image could not be prepared. Choose another photo or remove it."
        } finally {
            photoLoading = false
        }
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            TextButton(onClick = onClose, enabled = !posting) { Text("Cancel") }
            Text(if (isComment) "Add a comment" else "Ask a question", style = MaterialTheme.typography.headlineMedium)
            if (isComment) {
                Text(commentOn.orEmpty(), style = MaterialTheme.typography.titleMedium)
            } else {
                OutlinedTextField(title, { title = it.take(QUESTION_TITLE_LIMIT); message = null },
                    label = { Text("Question title") }, placeholder = { Text("What would you like to identify or understand?") },
                    enabled = !posting, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
            OutlinedTextField(body, { body = it.take(POST_BODY_LIMIT); message = null },
                label = { Text(if (isComment) "Comment" else "Details") },
                placeholder = { Text(if (isComment) "Share a reading or cite a source."
                    else "Include what you see, what you’ve tried, or where the glyph came from.") },
                enabled = !posting, minLines = 4, maxLines = 8, modifier = Modifier.fillMaxWidth(),
                supportingText = { Text("${body.length} / $POST_BODY_LIMIT") })
            if (!isComment) {
                Text("Glyph photo (optional)", style = MaterialTheme.typography.titleMedium)
                photo?.let {
                    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceVariant) {
                        Image(it.preview.asImageBitmap(), "Selected Maya glyph photo",
                            Modifier.fillMaxWidth().heightIn(min = 120.dp, max = 250.dp), contentScale = ContentScale.Fit)
                    }
                }
                if (photoLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
                photoError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = {
                        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }, enabled = !posting) {
                        Icon(Icons.Rounded.AddPhotoAlternate, null, Modifier.padding(end = 6.dp))
                        Text(if (imageUri == null) "Choose photo" else "Change photo")
                    }
                    if (imageUri != null) TextButton(onClick = { imageUri = null; message = null }, enabled = !posting) {
                        Text("Remove")
                    }
                }
                Text("Attach a Maya glyph photo or drawing. Other signed-in members can see it after you post.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        HorizontalDivider()
        message?.let {
            Surface(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 10.dp),
                shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer) {
                Text(it, Modifier.padding(14.dp).semantics { liveRegion = LiveRegionMode.Polite })
            }
        }
        Button(onClick = {
            posting = true
            message = null
            scope.launch {
                try {
                    onPublish(requestId, title.trim(), body.trim(), photo?.jpeg)
                    onPublished()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: CommunityThreadMissing) {
                    message = "This discussion is no longer available. Your comment is still here."
                } catch (_: Exception) {
                    message = "Couldn’t post right now. Check your connection and try again. Your draft is still here."
                } finally {
                    posting = false
                }
            }
        }, enabled = !posting && !photoLoading && (imageUri == null || photo != null) &&
            body.isNotBlank() && (isComment || title.isNotBlank()),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp)) {
            Text(if (posting) "Posting…" else if (isComment) "Post comment" else "Post question")
        }
    }
}
