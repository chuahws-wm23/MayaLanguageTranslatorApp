package com.chuahws.mayalanguageapp.presentation.community

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.chuahws.mayalanguageapp.data.repository.CommunityPost
import com.chuahws.mayalanguageapp.data.repository.CommunitySubmission
import com.chuahws.mayalanguageapp.data.repository.FirestoreCommunityRepository
import com.chuahws.mayalanguageapp.presentation.components.AppGradientBackground
import com.chuahws.mayalanguageapp.presentation.components.EmptyStatePanel
import com.google.firebase.firestore.DocumentSnapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat

@Composable
internal fun CommunityScreen(repository: FirestoreCommunityRepository?, userId: String, canModerate: Boolean) {
    if (repository == null) {
        AppGradientBackground {
            Column(Modifier.padding(20.dp)) {
                EmptyStatePanel(Icons.Rounded.Forum, "Community unavailable",
                    "Connect to the app’s online account service to browse the forum.")
            }
        }
        return
    }
    var questionId by rememberSaveable { mutableStateOf<String?>(null) }
    var mine by rememberSaveable { mutableStateOf(false) }
    var editor by rememberSaveable { mutableStateOf(false) }
    var revision by remember { mutableIntStateOf(0) }
    var message by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingRemoval by remember { mutableStateOf<CommunityPost?>(null) }
    var removing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val activeId = questionId
    fun back() { questionId = null; message = null }
    BackHandler(enabled = activeId != null && !editor && !removing, onBack = ::back)

    val question = loadForumData(activeId, revision) { activeId?.let { repository.question(it) } }
    val displayedQuestion = question?.getOrNull()?.takeIf { it.id == activeId }

    if (editor && (activeId == null || displayedQuestion != null)) {
        AppGradientBackground {
            CommunityEditor(
                replyTo = displayedQuestion?.title,
                onClose = { editor = false },
                onSubmit = { id, title, body, photo -> repository.submit(id, activeId, title, body, photo) },
                onAccepted = { decision ->
                    editor = false
                    message = if (decision.status == "pending") "Sent for review. Follow its status in My submissions."
                    else "Published to the forum."
                    revision++
                },
            )
        }
        return
    }

    pendingRemoval?.let { post ->
        AlertDialog(onDismissRequest = { if (!removing) pendingRemoval = null },
            title = { Text(if (post.title == null) "Remove this reply?" else "Remove this question?") },
            text = { Text(if (post.title == null) "The reply will leave the discussion." else "The question and its replies will leave the board.") },
            dismissButton = { TextButton(onClick = { pendingRemoval = null }, enabled = !removing) { Text("Cancel") } },
            confirmButton = {
                TextButton(enabled = !removing, onClick = {
                    removing = true
                    scope.launch {
                        try {
                            if (post.title == null) repository.remove(requireNotNull(activeId), post.id)
                            else repository.remove(post.id, hasImage = post.hasImage)
                            if (post.id == activeId) back()
                            revision++
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            message = "Couldn’t remove this post. Try again."
                        } finally {
                            pendingRemoval = null
                            removing = false
                        }
                    }
                }) { Text(if (removing) "Removing…" else "Remove") }
            })
    }

    val canRemove: (CommunityPost) -> (() -> Unit)? = { post ->
        if (post.authorId == userId || canModerate) ({ pendingRemoval = post }) else null
    }
    AppGradientBackground {
        Column(Modifier.fillMaxSize()) {
            if (activeId == null) {
                Column(Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Maya glyph discussions", Modifier.semantics { heading() },
                        style = MaterialTheme.typography.headlineMedium)
                    Text("Compare readings, identify drawings, and discuss inscriptions.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Button(onClick = { editor = true; message = null }) {
                            Icon(Icons.Rounded.Add, null, Modifier.size(18.dp))
                            Text("Ask a question", Modifier.padding(start = 6.dp))
                        }
                        IconButton(onClick = { revision++ }) { Icon(Icons.Rounded.Refresh, "Refresh questions and submissions") }
                    }
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        SegmentedButton(!mine, { mine = false }, SegmentedButtonDefaults.itemShape(0, 2)) { Text("Questions") }
                        SegmentedButton(mine, { mine = true }, SegmentedButtonDefaults.itemShape(1, 2)) { Text("My submissions") }
                    }
                    CommunityNotice(message)
                }
                if (mine) MySubmissions(repository, userId, revision, onOpen = { id -> questionId = id; message = null })
                else CommunityPostList(repository, null, revision,
                    onOpen = { post -> questionId = post.id; message = null }, onRemove = canRemove)
            } else {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = ::back, enabled = !removing, modifier = Modifier.weight(1f)) { Text("Back to questions") }
                    IconButton(onClick = { revision++ }) { Icon(Icons.Rounded.Refresh, "Refresh discussion") }
                }
                if (displayedQuestion == null) {
                    Column(Modifier.padding(20.dp)) {
                        when {
                            question == null -> CircularProgressIndicator()
                            question.isFailure -> {
                                Text("Couldn’t open this discussion.")
                                TextButton(onClick = { revision++ }) { Text("Retry") }
                            }
                            else -> Text("This question is no longer available.")
                        }
                    }
                } else key(activeId) {
                    CommunityPostList(repository, activeId, revision, onRemove = canRemove, header = {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                CommunityPostCard(repository, displayedQuestion, onRemove = canRemove(displayedQuestion))
                                Button(onClick = { editor = true; message = null }) { Text("Write a reply") }
                                CommunityNotice(message)
                                HorizontalDivider()
                                Text("Replies", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                            }
                        }
                    })
                }
            }
        }
    }
}

@Composable
private fun <T> loadForumData(key: Any?, revision: Int, load: suspend () -> T): Result<T>? =
    produceState<Result<T>?>(null, key, revision) {
        value = null
        value = try {
            Result.success(load())
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            Result.failure(failure)
        }
    }.value

@Composable
private fun CommunityNotice(message: String?) {
    if (message == null) return
    Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.medium) {
        Text(message, Modifier.fillMaxWidth().padding(10.dp).semantics { liveRegion = LiveRegionMode.Polite })
    }
}

@Composable
private fun MySubmissions(repository: FirestoreCommunityRepository, userId: String, revision: Int, onOpen: (String) -> Unit) {
    val response = loadForumData(userId, revision) { repository.submissions(userId) }
    val submissions = response?.getOrNull().orEmpty()
    LazyColumn(contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        when {
            response == null -> item { CircularProgressIndicator() }
            response.isFailure -> item { Text("Couldn’t load your submissions. Tap Refresh to try again.") }
            submissions.isEmpty() -> item { Text("Your recent questions, replies, and moderation decisions will appear here.") }
        }
        items(submissions, key = CommunitySubmission::id) { item ->
            val status = when (item.decision.status) {
                "approved" -> "Published"
                "rejected" -> "Rejected"
                else -> "In review"
            }
            val accent = if (item.decision.status == "rejected") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
            val published = item.decision.postId
            OutlinedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(status, style = MaterialTheme.typography.labelLarge, color = accent)
                    Text(item.title, style = MaterialTheme.typography.titleMedium)
                    Text(item.decision.reason, style = MaterialTheme.typography.bodyMedium)
                    if (published != null) TextButton(onClick = { onOpen(item.questionId ?: published) }) { Text("Open discussion") }
                }
            }
        }
    }
}

@Composable
private fun CommunityPostList(
    repository: FirestoreCommunityRepository, questionId: String?, revision: Int,
    onRemove: (CommunityPost) -> (() -> Unit)?, onOpen: ((CommunityPost) -> Unit)? = null,
    header: LazyListScope.() -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    var posts by remember { mutableStateOf<List<CommunityPost>>(emptyList()) }
    var cursor by remember { mutableStateOf<DocumentSnapshot?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var pagination by remember { mutableStateOf<Job?>(null) }
    suspend fun load(reset: Boolean) {
        loading = true
        error = null
        try {
            val page = repository.page(questionId, if (reset) null else cursor)
            posts = if (reset) page.posts else (posts + page.posts).distinctBy { it.id }
            cursor = page.next
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            if (reset) { posts = emptyList(); cursor = null }
            error = "Couldn’t load the discussion. Try again."
        } finally {
            loading = false
        }
    }
    LaunchedEffect(revision, repository) {
        pagination?.cancelAndJoin()
        load(reset = true)
    }
    LazyColumn(contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        header()
        items(posts, key = CommunityPost::id) { post ->
            CommunityPostCard(repository, post, onRemove(post), onOpen?.let { { it(post) } })
        }
        if (loading) item { CircularProgressIndicator(Modifier.padding(4.dp)) }
        error?.let { message -> item {
            Text(message, color = MaterialTheme.colorScheme.error)
            TextButton(onClick = { pagination = scope.launch { load(reset = true) } }) { Text("Retry") }
        } }
        if (!loading && error == null && posts.isEmpty()) item {
            Text(if (questionId == null) "No published questions yet." else "No published replies yet.",
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (!loading && error == null && cursor != null) item {
            TextButton(onClick = { pagination = scope.launch { load(reset = false) } }) {
                Text(if (questionId == null) "Older questions" else "Older replies")
            }
        }
    }
}

@Composable
private fun CommunityPostCard(
    repository: FirestoreCommunityRepository, post: CommunityPost, onRemove: (() -> Unit)?, onOpen: (() -> Unit)? = null,
) {
    val date = remember(post.createdAt) { post.createdAt?.let { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(it) } }
    val colors = MaterialTheme.colorScheme
    OutlinedCard(Modifier.fillMaxWidth(), colors = CardDefaults.outlinedCardColors(containerColor = colors.surface)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(listOfNotNull(post.authorName, date).joinToString(" · "),
                style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
            post.title?.let { Text(it, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge) }
            Text(post.body, style = MaterialTheme.typography.bodyMedium,
                maxLines = if (onOpen == null) Int.MAX_VALUE else 3, overflow = TextOverflow.Ellipsis)
            if (post.hasImage) {
                if (onOpen != null) Text("Glyph photo attached", style = MaterialTheme.typography.labelLarge, color = colors.primary)
                else CommunityImage(repository, post.id)
            }
            if (onOpen != null || onRemove != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    onOpen?.let { TextButton(onClick = it) {
                        Text("Open discussion")
                        Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, Modifier.padding(start = 6.dp).size(20.dp))
                    } }
                    onRemove?.let { TextButton(onClick = it) { Text(if (post.title == null) "Remove reply" else "Remove question") } }
                }
            }
        }
    }
}

@Composable
private fun CommunityImage(repository: FirestoreCommunityRepository, id: String) {
    val loaded = loadForumData(id, 0) {
        repository.image(id)?.let { encoded -> withContext(Dispatchers.Default) { decodeCommunityPhoto(encoded) } }
    }
    val bitmap: Bitmap? = loaded?.getOrNull()
    if (bitmap != null) {
        Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceVariant) {
            Image(bitmap.asImageBitmap(), "Photograph or drawing attached to this question",
                Modifier.fillMaxWidth().heightIn(min = 120.dp, max = 320.dp), contentScale = ContentScale.Fit)
        }
    } else if (loaded == null) LinearProgressIndicator(Modifier.fillMaxWidth())
    else Text("Photo unavailable", color = MaterialTheme.colorScheme.onSurfaceVariant)
}
