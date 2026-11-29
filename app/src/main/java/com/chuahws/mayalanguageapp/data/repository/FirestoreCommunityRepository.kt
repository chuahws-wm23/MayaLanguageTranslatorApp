package com.chuahws.mayalanguageapp.data.repository

import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import kotlinx.coroutines.tasks.await
import java.util.Date

internal const val QUESTION_TITLE_LIMIT = 120
internal const val POST_BODY_LIMIT = 2000
private const val PAGE_SIZE = 20L

internal data class CommunityPost(
    val id: String,
    val title: String?,
    val body: String,
    val authorId: String,
    val authorName: String,
    val createdAt: Date?,
)

internal data class CommunityPage(
    val posts: List<CommunityPost>,
    val next: DocumentSnapshot?,
)

internal class FirestoreCommunityRepository(
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(),
) {
    private val questions = firestore.collection("communityQuestions")

    suspend fun question(id: String): CommunityPost? =
        questions.document(id).get(Source.SERVER).await().toPost()

    suspend fun page(questionId: String?, after: DocumentSnapshot?): CommunityPage {
        val posts = if (questionId == null) questions else questions.document(questionId).collection("replies")
        val ordered = posts.orderBy("createdAt", Query.Direction.DESCENDING).limit(PAGE_SIZE)
        val documents = (after?.let(ordered::startAfter) ?: ordered).get(Source.SERVER).await().documents
        return CommunityPage(documents.mapNotNull(DocumentSnapshot::toPost),
            documents.lastOrNull().takeIf { documents.size == PAGE_SIZE.toInt() })
    }

    suspend fun postQuestion(userId: String, authorName: String, title: String, body: String) {
        require(title.length in 1..QUESTION_TITLE_LIMIT)
        write(questions.document(), fields(userId, authorName, body) + ("title" to title))
    }

    suspend fun reply(questionId: String, userId: String, authorName: String, body: String) {
        write(questions.document(questionId).collection("replies").document(), fields(userId, authorName, body))
    }

    suspend fun remove(questionId: String, replyId: String? = null) {
        val question = questions.document(questionId)
        val post: DocumentReference = if (replyId == null) question else question.collection("replies").document(replyId)
        firestore.runTransaction { transaction ->
            transaction.delete(post)
            Unit
        }.await()
    }

    private suspend fun write(post: DocumentReference, fields: Map<String, Any>) {
        firestore.runTransaction { transaction ->
            transaction.set(post, fields)
            Unit
        }.await()
    }

    private fun fields(userId: String, authorName: String, body: String): Map<String, Any> {
        require(body.length in 1..POST_BODY_LIMIT)
        return mapOf(
            "authorId" to userId,
            "authorName" to authorName,
            "body" to body,
            "createdAt" to FieldValue.serverTimestamp(),
        )
    }
}

private fun DocumentSnapshot.toPost(): CommunityPost? {
    val body = getString("body") ?: return null
    val author = getString("authorId") ?: return null
    return CommunityPost(id, getString("title"), body, author,
        getString("authorName").orEmpty().ifBlank { "Community member" },
        getTimestamp("createdAt")?.toDate())
}
