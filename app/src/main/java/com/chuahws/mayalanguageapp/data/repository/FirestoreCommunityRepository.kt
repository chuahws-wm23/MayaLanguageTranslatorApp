package com.chuahws.mayalanguageapp.data.repository

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import com.google.firebase.functions.FirebaseFunctions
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
)

internal data class CommunityPage(
    val posts: List<CommunityPost>,
    val next: DocumentSnapshot?,
)

internal data class CommunityDecision(val status: String, val reason: String, val postId: String?)
internal data class CommunitySubmission(
    val id: String,
    val title: String,
    val questionId: String?,
    val decision: CommunityDecision,
)

internal class FirestoreCommunityRepository(
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(),
    private val functions: FirebaseFunctions = FirebaseFunctions.getInstance("us-central1"),
) {
    private val questions = firestore.collection("communityQuestions")

    suspend fun question(id: String): CommunityPost? =
        questions.document(id).get(Source.SERVER).await().toPost()

    suspend fun page(questionId: String?, after: DocumentSnapshot?): CommunityPage {
        val posts = if (questionId == null) questions else questions.document(questionId).collection("replies")
        val ordered = posts.whereEqualTo("moderationStatus", "approved")
            .orderBy("createdAt", Query.Direction.DESCENDING).limit(PAGE_SIZE)
        val documents = (after?.let(ordered::startAfter) ?: ordered).get(Source.SERVER).await().documents
        return CommunityPage(documents.mapNotNull(DocumentSnapshot::toPost),
            documents.lastOrNull().takeIf { documents.size == PAGE_SIZE.toInt() })
    }

    suspend fun submissions(userId: String): List<CommunitySubmission> =
        firestore.collection("communitySubmissions").document(userId).collection("items")
            .orderBy("createdAt", Query.Direction.DESCENDING).limit(PAGE_SIZE)
            .get(Source.SERVER).await().documents.mapNotNull { doc ->
                CommunitySubmission(doc.id, doc.getString("title") ?: return@mapNotNull null,
                    doc.getString("questionId"), CommunityDecision(doc.getString("status") ?: return@mapNotNull null,
                        doc.getString("reason").orEmpty(), doc.getString("postId")))
            }

    suspend fun image(questionId: String): String? =
        firestore.collection("communityQuestionImages").document(questionId).get(Source.SERVER).await()
            .getString("jpeg")

    suspend fun submit(
        requestId: String,
        questionId: String?,
        title: String,
        body: String,
        image: String?,
    ): CommunityDecision {
        val data = functions.getHttpsCallable("submitCommunityPost").call(
            mapOf("requestId" to requestId, "questionId" to questionId, "title" to title, "body" to body, "image" to image)
        ).await().data as? Map<*, *> ?: error("Missing moderation decision")
        val status = data["status"] as? String ?: error("Missing moderation status")
        require(status in setOf("approved", "pending", "rejected"))
        return CommunityDecision(status, data["reason"] as? String ?: error("Missing explanation"), data["postId"] as? String)
    }

    suspend fun remove(questionId: String, replyId: String? = null, hasImage: Boolean = false) {
        val question = questions.document(questionId)
        val batch = firestore.batch()
        if (replyId != null) batch.delete(question.collection("replies").document(replyId))
        else {
            batch.delete(question)
            if (hasImage) batch.delete(firestore.collection("communityQuestionImages").document(questionId))
        }
        batch.commit().await()
    }
}

private fun DocumentSnapshot.toPost(): CommunityPost? {
    val body = getString("body") ?: return null
    val author = getString("authorId") ?: return null
    return CommunityPost(id, getString("title"), body, author,
        getString("authorName").orEmpty().ifBlank { "Community member" },
        getTimestamp("createdAt")?.toDate(), getBoolean("hasImage") == true)
}
