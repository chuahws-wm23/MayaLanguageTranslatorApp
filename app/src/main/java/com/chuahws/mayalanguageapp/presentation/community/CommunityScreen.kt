package com.chuahws.mayalanguageapp.presentation.community

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.chuahws.mayalanguageapp.data.repository.CommunityPost
import com.chuahws.mayalanguageapp.data.repository.FirestoreCommunityRepository
import com.chuahws.mayalanguageapp.data.repository.POST_BODY_LIMIT
import com.chuahws.mayalanguageapp.data.repository.QUESTION_TITLE_LIMIT
import com.chuahws.mayalanguageapp.presentation.components.AppGradientBackground
import com.chuahws.mayalanguageapp.presentation.components.EmptyStatePanel
import com.google.firebase.firestore.DocumentSnapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import java.text.DateFormat

@Composable
internal fun CommunityScreen(
    repository: FirestoreCommunityRepository?,
    userId: String,
    profileName: String?,
    canModerate: Boolean,
) {
    var questionId by rememberSaveable { mutableStateOf<String?>(null) }
    var composerOpen by rememberSaveable { mutableStateOf(false) }
    var revision by remember { mutableIntStateOf(0) }
    var pendingRemoval by remember { mutableStateOf<CommunityPost?>(null) }
    var removing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    fun backToQuestions() {
        questionId = null
        revision++
        error = null
    }

    BackHandler(enabled = questionId != null && !removing) { backToQuestions() }
    val activeId = questionId
    if (repository == null) {
        AppGradientBackground {
            Column(Modifier.padding(20.dp)) {
                EmptyStatePanel(Icons.Rounded.Forum, "Community unavailable",
                    "The question board uses the app’s online account service.")
            }
        }
        return
    }

    val question by produceState<Result<CommunityPost?>?>(null, activeId, revision, repository) {
        value = null
        if (activeId != null) value = try {
            Result.success(repository.question(activeId))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            Result.failure(failure)
        }
    }
    val displayedQuestion = question?.getOrNull()?.takeIf { it.id == activeId }
    val displayName = profileName?.takeIf { it.isNotBlank() && it.length <= 80 && '@' !in it && '\n' !in it && '\r' !in it }
        ?: "Community member"
    val mayRemove: (CommunityPost) -> Boolean = { it.authorId == userId || canModerate }

    if (composerOpen) {
        CommunityComposer(
            isReply = activeId != null,
            displayName = displayName,
            onDismiss = { composerOpen = false },
            onSubmit = { title, body ->
                if (activeId == null) repository.postQuestion(userId, displayName, title, body)
                else repository.reply(activeId, userId, displayName, body)
                composerOpen = false
                revision++
            },
        )
    }
    pendingRemoval?.let { post ->
        AlertDialog(
            onDismissRequest = { if (!removing) pendingRemoval = null },
            title = { Text(if (post.title == null) "Remove this reply?" else "Remove this question?") },
            text = {
                Text(if (post.title == null) "The reply will be removed from the discussion."
                    else "The question and its replies will leave the board.")
            },
            confirmButton = {
                TextButton(enabled = !removing, onClick = {
                    removing = true
                    scope.launch {
                        try {
                            if (post.title != null) repository.remove(post.id)
                            else repository.remove(requireNotNull(activeId), post.id)
                            if (activeId == post.id) backToQuestions() else revision++
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            error = "This post could not be removed. Try again."
                        } finally {
                            removing = false
                            pendingRemoval = null
                        }
                    }
                }) { Text(if (removing) "Removing…" else "Remove") }
            },
            dismissButton = {
                TextButton(enabled = !removing, onClick = { pendingRemoval = null }) { Text("Cancel") }
            },
        )
    }

    AppGradientBackground {
        Column(Modifier.fillMaxSize()) {
            if (activeId != null) TextButton(
                onClick = ::backToQuestions, enabled = !removing,
                modifier = Modifier.padding(horizontal = 16.dp),
            ) { Text("Back to questions") }
            if (activeId != null && displayedQuestion == null) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    when {
                        question == null -> CircularProgressIndicator()
                        question?.isFailure == true -> {
                            Text("Couldn’t open the question.")
                            TextButton(onClick = { revision++ }) { Text("Retry") }
                        }
                        else -> Text("This question has been removed.")
                    }
                }
            } else {
                key(activeId) {
                    CommunityPostList(
                        repository = repository,
                        questionId = activeId,
                        revision = revision,
                        header = {
                            item {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (displayedQuestion == null) {
                                        Text("Glyph questions", Modifier.semantics { heading() },
                                            style = MaterialTheme.typography.headlineMedium)
                                        Text("Ask about a reading, a drawing, or a source. Check back for replies.",
                                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    } else {
                                        CommunityPostCard(displayedQuestion, onRemove =
                                            if (mayRemove(displayedQuestion)) ({ pendingRemoval = displayedQuestion }) else null)
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(onClick = { composerOpen = true }) {
                                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Text(if (activeId == null) "Ask a question" else "Write reply",
                                                Modifier.padding(start = 6.dp))
                                        }
                                        IconButton(onClick = { revision++ }) { Icon(Icons.Rounded.Refresh, "Refresh") }
                                    }
                                    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                                    if (activeId != null) {
                                        Text("Replies", Modifier.semantics { heading() },
                                            style = MaterialTheme.typography.titleLarge)
                                    }
                                }
                            }
                        },
                        onOpen = if (activeId == null) ({ post -> questionId = post.id; error = null }) else null,
                        onRemove = { post -> if (mayRemove(post)) ({ pendingRemoval = post }) else null },
                    )
                }
            }
        }
    }
}

@Composable
private fun CommunityPostList(
    repository: FirestoreCommunityRepository,
    questionId: String?,
    revision: Int,
    header: LazyListScope.() -> Unit,
    onOpen: ((CommunityPost) -> Unit)?,
    onRemove: (CommunityPost) -> (() -> Unit)?,
) {
    val scope = rememberCoroutineScope()
    var posts by remember { mutableStateOf<List<CommunityPost>>(emptyList()) }
    var cursor by remember { mutableStateOf<DocumentSnapshot?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var pageJob by remember { mutableStateOf<Job?>(null) }

    suspend fun load(fromStart: Boolean) {
        loading = true
        error = null
        try {
            val page = repository.page(questionId, if (fromStart) null else cursor)
            posts = if (fromStart) page.posts else (posts + page.posts).distinctBy { it.id }
            cursor = page.next
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            error = "Couldn’t load the discussion. Check your connection and try again."
        } finally {
            loading = false
        }
    }

    LaunchedEffect(revision, repository) {
        pageJob?.cancelAndJoin()
        load(fromStart = true)
    }

    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        header()
        items(posts, key = { it.id }) { post ->
            CommunityPostCard(post, onOpen = onOpen?.let { open -> { open(post) } }, onRemove = onRemove(post))
        }
        if (loading) item { CircularProgressIndicator(Modifier.padding(8.dp)) }
        error?.let { message ->
            item {
                Text(message, color = MaterialTheme.colorScheme.error)
                TextButton(onClick = { pageJob = scope.launch { load(fromStart = true) } }) { Text("Retry") }
            }
        }
        if (!loading && error == null && posts.isEmpty()) item {
            Text(if (questionId == null) "No questions yet. Start the conversation."
                else "No replies yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (!loading && cursor != null) item {
            TextButton(onClick = { pageJob = scope.launch { load(fromStart = false) } }) {
                Text(if (questionId == null) "Older questions" else "Older replies")
            }
        }
    }
}

@Composable
private fun CommunityPostCard(
    post: CommunityPost,
    onOpen: (() -> Unit)? = null,
    onRemove: (() -> Unit)? = null,
) {
    val date = remember(post.createdAt) { post.createdAt?.let { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(it) } }
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(listOfNotNull(post.authorName, date).joinToString(" · "),
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            post.title?.let { Text(it, style = MaterialTheme.typography.titleLarge) }
            Text(post.body, style = MaterialTheme.typography.bodyMedium,
                maxLines = if (onOpen == null) Int.MAX_VALUE else 3, overflow = TextOverflow.Ellipsis)
            if (onOpen != null || onRemove != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    onOpen?.let { TextButton(onClick = it) { Text("Read replies") } }
                    onRemove?.let { TextButton(onClick = it) { Text("Remove") } }
                }
            }
        }
    }
}

@Composable
private fun CommunityComposer(
    isReply: Boolean,
    displayName: String,
    onDismiss: () -> Unit,
    onSubmit: suspend (title: String, body: String) -> Unit,
) {
    var title by rememberSaveable { mutableStateOf("") }
    var body by rememberSaveable { mutableStateOf("") }
    var posting by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = { if (!posting) onDismiss() },
        title = { Text(if (isReply) "Write a reply" else "Ask a question") },
        text = {
            Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Posting as $displayName", style = MaterialTheme.typography.bodySmall)
                if (!isReply) {
                    OutlinedTextField(
                        value = title, onValueChange = { title = it.take(QUESTION_TITLE_LIMIT) },
                        label = { Text("Question title") }, singleLine = true, enabled = !posting,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                OutlinedTextField(
                    value = body, onValueChange = { body = it.take(POST_BODY_LIMIT) },
                    label = { Text(if (isReply) "Reply" else "Details") },
                    minLines = 3, maxLines = 5, enabled = !posting, modifier = Modifier.fillMaxWidth(),
                    supportingText = { Text("${body.length} / $POST_BODY_LIMIT") },
                )
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            Button(enabled = !posting && body.isNotBlank() && (isReply || title.isNotBlank()), onClick = {
                posting = true
                error = null
                scope.launch {
                    try {
                        onSubmit(title.trim(), body.trim())
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        error = "Couldn’t post. Your text is still here."
                    } finally {
                        posting = false
                    }
                }
            }) { Text(if (posting) "Posting…" else if (isReply) "Post reply" else "Post question") }
        },
        dismissButton = { TextButton(enabled = !posting, onClick = onDismiss) { Text("Cancel") } },
    )
}
