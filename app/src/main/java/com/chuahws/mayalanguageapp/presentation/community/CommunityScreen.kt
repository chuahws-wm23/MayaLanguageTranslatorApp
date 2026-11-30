package com.chuahws.mayalanguageapp.presentation.community

import android.graphics.Bitmap
import android.text.format.DateUtils
import android.util.LruCache
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Image as PhotoIcon
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.chuahws.mayalanguageapp.data.repository.CommunityPost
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
    var editor by rememberSaveable { mutableStateOf(false) }
    var revision by remember { mutableIntStateOf(0) }
    var message by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingRemoval by remember { mutableStateOf<CommunityPost?>(null) }
    var removing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val thumbnails = remember(repository, userId) { LruCache<String, ImageBitmap>(24) }
    val activeId = questionId
    fun back() { questionId = null; message = null }
    BackHandler(enabled = activeId != null && !editor && !removing, onBack = ::back)

    val question = loadForumData(activeId, revision) { activeId?.let { repository.question(it) } }
    val displayedQuestion = question?.getOrNull()?.takeIf { it.id == activeId }

    if (editor && (activeId == null || displayedQuestion != null)) {
        AppGradientBackground {
            CommunityEditor(
                commentOn = displayedQuestion?.title,
                onClose = { editor = false },
                onPublish = { id, title, body, photo -> repository.publish(userId, id, activeId, title, body, photo) },
                onPublished = {
                    editor = false
                    message = if (activeId == null) "Question posted." else "Comment posted."
                    revision++
                },
            )
        }
        return
    }

    pendingRemoval?.let { post ->
        AlertDialog(onDismissRequest = { if (!removing) pendingRemoval = null },
            title = { Text(if (post.title == null) "Remove this comment?" else "Remove this question?") },
            text = { Text(if (post.title == null) "The comment will leave the discussion." else "The question and its comments will leave the board.") },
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
                Row(
                    Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 8.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Maya glyph discussions", Modifier.weight(1f).semantics { heading() },
                        style = MaterialTheme.typography.headlineSmall)
                    IconButton(onClick = { revision++ }) { Icon(Icons.Rounded.Refresh, "Refresh questions") }
                }
                Column(Modifier.padding(horizontal = 20.dp)) { CommunityNotice(message) }
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    CommunityPostList(repository, null, revision, bottomPadding = 92.dp) { post ->
                        val thumbnail = if (post.hasImage) {
                            loadForumData(post.id, revision) {
                                thumbnails.get(post.id) ?: repository.image(post.id)?.let { encoded ->
                                    withContext(Dispatchers.Default) {
                                        decodeCommunityPhoto(encoded, previewEdge = 200)?.asImageBitmap()
                                    }?.also { thumbnails.put(post.id, it) }
                                }
                            }?.getOrNull()
                        } else null
                        CommunityDiscussionCard(post, thumbnail) {
                            questionId = post.id
                            message = null
                        }
                    }
                    ExtendedFloatingActionButton(
                        onClick = { editor = true; message = null },
                        modifier = Modifier.align(Alignment.BottomEnd).padding(end = 20.dp, bottom = 16.dp),
                        icon = { Icon(Icons.Rounded.Add, null) },
                        text = { Text("Ask a question") },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    )
                }
            } else {
                DiscussionToolbar(onBack = ::back, onRefresh = { revision++ }, enabled = !removing)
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
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        CommunityPostList(repository, activeId, revision, header = {
                            item {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    CommunityPostCard(repository, displayedQuestion, onRemove = canRemove(displayedQuestion))
                                    CommunityNotice(message)
                                    HorizontalDivider()
                                    Text("Comments", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                                }
                            }
                        }) { comment -> CommunityPostCard(repository, comment, onRemove = canRemove(comment)) }
                    }
                    DiscussionInteractions(repository, activeId, userId, displayedQuestion.likeCount, revision,
                        onComment = { editor = true; message = null })
                }
            }
        }
    }
}

@Composable
internal fun DiscussionToolbar(onBack: () -> Unit, onRefresh: () -> Unit, enabled: Boolean) {
    Surface {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onBack, enabled = enabled) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Back to forum")
            }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onRefresh, enabled = enabled) {
                Icon(Icons.Rounded.Refresh, "Refresh discussion")
            }
        }
    }
}

@Composable
private fun DiscussionInteractions(
    repository: FirestoreCommunityRepository,
    questionId: String,
    userId: String,
    initialLikeCount: Long,
    revision: Int,
    onComment: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var liked by remember(questionId, userId) { mutableStateOf<Boolean?>(null) }
    var likeCount by remember(questionId, initialLikeCount) { mutableLongStateOf(initialLikeCount) }
    var loading by remember { mutableStateOf(true) }
    var updating by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(repository, questionId, userId, revision) {
        loading = true
        error = null
        try {
            liked = repository.isLiked(questionId, userId)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            error = "Couldn’t load your like. Refresh the discussion to try again."
        } finally {
            loading = false
        }
    }
    DiscussionActionBar(liked, likeCount, canLike = !loading && !updating && liked != null, error = error,
        onLike = {
            val next = liked != true
            updating = true
            error = null
            scope.launch {
                try {
                    likeCount = repository.setLiked(questionId, userId, next)
                    liked = next
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    error = "Couldn’t update your like. Try again."
                } finally {
                    updating = false
                }
            }
        }, onComment = onComment)
}

@Composable
internal fun DiscussionActionBar(
    liked: Boolean?,
    likeCount: Long,
    canLike: Boolean,
    error: String?,
    onLike: () -> Unit,
    onComment: () -> Unit,
) {
    Surface(tonalElevation = 2.dp) {
        Column {
            HorizontalDivider()
            error?.let {
                Text(it, Modifier.padding(horizontal = 20.dp).padding(top = 8.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
                    color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(onClick = onLike, enabled = canLike,
                    modifier = Modifier.semantics {
                        stateDescription = if (liked == true) "Liked" else "Not liked"
                    }) {
                    Icon(if (liked == true) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (liked == true) "Liked" else "Like")
                    if (likeCount > 0) {
                        Spacer(Modifier.width(6.dp))
                        Text(likeCount.toString(), style = MaterialTheme.typography.labelMedium)
                    }
                }
                Button(onClick = onComment, modifier = Modifier.weight(1f)) { Text("Add comment") }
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
private fun CommunityPostList(
    repository: FirestoreCommunityRepository, questionId: String?, revision: Int,
    bottomPadding: Dp = 10.dp,
    header: LazyListScope.() -> Unit = {},
    postContent: @Composable (CommunityPost) -> Unit,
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
    LazyColumn(contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = bottomPadding),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        header()
        items(posts, key = CommunityPost::id) { post ->
            postContent(post)
        }
        if (loading) item { CircularProgressIndicator(Modifier.padding(4.dp)) }
        error?.let { message -> item {
            Text(message, color = MaterialTheme.colorScheme.error)
            TextButton(onClick = { pagination = scope.launch { load(reset = true) } }) { Text("Retry") }
        } }
        if (!loading && error == null && posts.isEmpty()) item {
            Text(if (questionId == null) "No questions yet." else "No comments yet.",
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (!loading && error == null && cursor != null) item {
            TextButton(onClick = { pagination = scope.launch { load(reset = false) } }) {
                Text(if (questionId == null) "Older questions" else "Older comments")
            }
        }
    }
}

@Composable
internal fun CommunityDiscussionCard(
    post: CommunityPost,
    thumbnail: ImageBitmap?,
    onOpen: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val metadata = listOfNotNull(
        post.authorName,
        post.createdAt?.let {
            DateUtils.getRelativeTimeSpanString(it.time, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString()
        },
    ).joinToString(" · ")
    val shape = MaterialTheme.shapes.large
    OutlinedCard(
        modifier = Modifier.fillMaxWidth().clip(shape)
            .clickable(role = Role.Button, onClickLabel = "Open discussion", onClick = onOpen),
        shape = shape,
        colors = CardDefaults.outlinedCardColors(containerColor = colors.surface),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(metadata, style = MaterialTheme.typography.labelMedium, color = colors.primary,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                post.title?.let {
                    Text(it, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Text(post.body, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (post.hasImage) Surface(
                modifier = Modifier.size(66.dp),
                shape = MaterialTheme.shapes.medium,
                color = colors.surfaceVariant,
            ) {
                if (thumbnail != null) {
                    Image(thumbnail, "Attached glyph photo", modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                } else {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.PhotoIcon, "Photo attachment", tint = colors.onSurfaceVariant)
                    }
                }
            } else {
                Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, Modifier.size(18.dp), tint = colors.primary)
            }
        }
    }
}

@Composable
private fun CommunityPostCard(
    repository: FirestoreCommunityRepository, post: CommunityPost, onRemove: (() -> Unit)?,
) {
    val date = remember(post.createdAt) { post.createdAt?.let { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(it) } }
    val colors = MaterialTheme.colorScheme
    OutlinedCard(Modifier.fillMaxWidth(), colors = CardDefaults.outlinedCardColors(containerColor = colors.surface)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(listOfNotNull(post.authorName, date).joinToString(" · "),
                style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
            post.title?.let { Text(it, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge) }
            Text(post.body, style = MaterialTheme.typography.bodyMedium)
            if (post.hasImage) CommunityImage(repository, post.id)
            onRemove?.let { TextButton(onClick = it) { Text(if (post.title == null) "Remove comment" else "Remove question") } }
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
