package com.chuahws.mayalanguageapp.data.repository

import com.google.firebase.firestore.AggregateSource
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.FieldValue
import kotlinx.coroutines.tasks.await
import java.util.Date

internal const val QUESTION_TITLE_LIMIT = 120
internal const val POST_BODY_LIMIT = 2000
internal const val COMMUNITY_IMAGE_LIMIT = 280_000
private const val PAGE_SIZE = 20L

internal data class CommunityPost(
    val id: String,
    val title: String?,
    val body: String,
    val authorId: String,
    val authorName: String,
    val createdAt: Date?,
    val hasImage: Boolean,
    val likeCount: Long = 0,
)

internal data class CommunityPage(
    val posts: List<CommunityPost>,
    val next: DocumentSnapshot?,
)

internal class CommunityThreadMissing : Exception()

internal class FirestoreCommunityRepository(
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(),
) {
    private val questions = firestore.collection("communityQuestions")
    private val images = firestore.collection("communityQuestionImages")
    private val removals = firestore.collection("communityQuestionRemovals")

    suspend fun question(id: String): CommunityPost? =
        questions.document(id).get(Source.SERVER).await().toPost()

    suspend fun page(questionId: String?, after: DocumentSnapshot?): CommunityPage {
        val posts = if (questionId == null) questions else questions.document(questionId).collection("replies")
        val ordered = posts.orderBy("createdAt", Query.Direction.DESCENDING).limit(PAGE_SIZE)
        val documents = (after?.let(ordered::startAfter) ?: ordered).get(Source.SERVER).await().documents
        return CommunityPage(documents.mapNotNull(DocumentSnapshot::toPost),
            documents.lastOrNull().takeIf { documents.size == PAGE_SIZE.toInt() })
    }

    suspend fun countPublishedQuestions(userId: String): Long {
        val ownPosts = questions.whereEqualTo("authorId", userId)
            .orderBy(FieldPath.documentId()).limit(PAGE_SIZE)
        val firstPageCount = ownPosts.count().get(AggregateSource.SERVER).await().count
        if (firstPageCount < PAGE_SIZE) return firstPageCount

        // Forum rules cap every list request. Follow the cursor for authors with more than one page.
        var cursor: DocumentSnapshot? = null
        var total = 0L
        while (true) {
            val page = (cursor?.let(ownPosts::startAfter) ?: ownPosts).get(Source.SERVER).await()
            total += page.size()
            if (page.size().toLong() < PAGE_SIZE) return total
            cursor = page.documents.last()
        }
    }

    suspend fun image(questionId: String): String? =
        images.document(questionId).get(Source.SERVER).await().getString("jpeg")

    suspend fun isLiked(questionId: String, userId: String): Boolean =
        questions.document(questionId).collection("likes").document(userId).get(Source.SERVER).await().exists()

    suspend fun setLiked(questionId: String, userId: String, liked: Boolean): Long {
        val question = questions.document(questionId)
        val like = question.collection("likes").document(userId)
        return firestore.runTransaction { transaction ->
            val current = transaction.get(question).getLong("likeCount") ?: 0L
            if (transaction.get(like).exists() == liked) return@runTransaction current
            if (liked) transaction.set(like, mapOf("createdAt" to FieldValue.serverTimestamp()))
            else transaction.delete(like)
            val delta = if (liked) 1L else -1L
            transaction.update(question, "likeCount", FieldValue.increment(delta))
            current + delta
        }.await()
    }

    suspend fun publish(
        userId: String,
        requestId: String,
        questionId: String?,
        title: String,
        body: String,
        image: String?,
    ) {
        val question = questionId?.let(questions::document)
        val destination = (question?.collection("replies") ?: questions).document(requestId)
        val profile = firestore.collection("users").document(userId)
        val published = firestore.runTransaction { transaction ->
            if (question != null && !transaction.get(question).exists()) {
                return@runTransaction false
            }
            val existing = transaction.get(destination)
            if (existing.exists()) {
                check(existing.getString("authorId") == userId)
                return@runTransaction true
            }
            val name = transaction.get(profile).get("displayName") as? String
            val post = mutableMapOf<String, Any>(
                "authorId" to userId,
                "authorName" to (name?.takeIf { it.length in 1..80 } ?: "Community member"),
                "body" to body,
                "createdAt" to FieldValue.serverTimestamp(),
            )
            if (question == null) {
                post["title"] = title
                post["hasImage"] = image != null
                if (image != null) transaction.set(images.document(requestId), mapOf("jpeg" to image))
            }
            transaction.set(destination, post)
            true
        }.await()
        if (!published) throw CommunityThreadMissing()
    }

    suspend fun remove(questionId: String, replyId: String? = null, hasImage: Boolean = false) {
        val question = questions.document(questionId)
        val batch = firestore.batch()
        if (replyId != null) batch.delete(question.collection("replies").document(replyId))
        else {
            batch.delete(question)
            batch.set(removals.document(questionId), mapOf("removedAt" to FieldValue.serverTimestamp()))
            if (hasImage) batch.delete(images.document(questionId))
        }
        batch.commit().await()
    }
}

private fun DocumentSnapshot.toPost(): CommunityPost? {
    val body = getString("body") ?: return null
    val author = getString("authorId") ?: return null
    return CommunityPost(id, getString("title"), body, author,
        getString("authorName").orEmpty().ifBlank { "Community member" },
        getTimestamp("createdAt")?.toDate(), getBoolean("hasImage") == true, getLong("likeCount") ?: 0L)
}
