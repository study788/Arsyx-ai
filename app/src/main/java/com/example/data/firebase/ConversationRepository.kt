package com.example.data.firebase

import android.content.Context
import com.example.R
import com.example.data.model.ArsyxPersona
import com.example.data.model.ChatConversation
import com.example.data.model.ChatMessage
import com.example.data.model.EncryptedConversation
import com.example.data.model.EncryptedMessage
import com.example.security.CryptoManager
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class ConversationRepository(
    private val db: FirebaseFirestore,
    private val crypto: CryptoManager = CryptoManager(),
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun conversationsRef(userId: String) =
        db.collection("users").document(userId).collection("conversations")

    private fun messagesRef(userId: String, conversationId: String) =
        conversationsRef(userId).document(conversationId).collection("messages")

    fun observeConversations(userId: String): Flow<List<ChatConversation>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank." }
        val path = "users/$userId/conversations"
        emitAll(
            conversationsRef(userId)
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    val docs = snapshot.toObjects(
                        EncryptedConversation::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                    docs.map { doc ->
                        val titleRes = crypto.decrypt(userId, doc.encryptedTitle, "$userId:${doc.id}:title")
                        val previewRes = crypto.decrypt(userId, doc.encryptedPreview, "$userId:${doc.id}:preview")
                        val unavailable = titleRes is CryptoManager.DecryptedResult.Unavailable ||
                            previewRes is CryptoManager.DecryptedResult.Unavailable
                        ChatConversation(
                            id = doc.id,
                            title = (titleRes as? CryptoManager.DecryptedResult.Success)?.plaintext
                                ?: "Encrypted Conversation",
                            preview = (previewRes as? CryptoManager.DecryptedResult.Success)?.plaintext
                                ?: "Encrypted on another device",
                            persona = ArsyxPersona.fromRaw(doc.persona),
                            cipherSuite = doc.cipherSuite,
                            keyVersion = doc.keyVersion,
                            messageCount = doc.messageCount.toInt(),
                            updatedAt = doc.updatedAt ?: doc.createdAt,
                            decryptionUnavailable = unavailable
                        )
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeMessages(userId: String, conversationId: String): Flow<List<ChatMessage>> = flow {
        require(userId.isNotBlank() && conversationId.isNotBlank()) {
            "User ID and conversation ID must not be blank."
        }
        val path = "users/$userId/conversations/$conversationId/messages"
        emitAll(
            messagesRef(userId, conversationId)
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .snapshots()
                .map { snapshot ->
                    val docs = snapshot.toObjects(
                        EncryptedMessage::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                    docs.map { doc ->
                        val decrypted = crypto.decrypt(
                            userId = userId,
                            encryptedPayload = doc.encryptedText,
                            aadContext = "$userId:$conversationId:${doc.id}"
                        )
                        ChatMessage(
                            id = doc.id,
                            conversationId = doc.conversationId,
                            role = doc.role,
                            text = (decrypted as? CryptoManager.DecryptedResult.Success)?.plaintext
                                ?: "Encrypted with a hardware key from another device.",
                            hasAttachment = doc.hasAttachment,
                            createdAt = doc.createdAt,
                            decryptionUnavailable = decrypted is CryptoManager.DecryptedResult.Unavailable
                        )
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createConversationWithUserMessage(
        userId: String,
        title: String,
        userText: String,
        hasAttachment: Boolean,
        persona: ArsyxPersona
    ): Result<Pair<String, String>> {
        var docPath = "users/$userId/conversations"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user write." }
            require(userText.isNotBlank()) { "Message text cannot be empty." }

            val convDoc = conversationsRef(uid).document()
            val convId = convDoc.id
            docPath = convDoc.path

            val msgDoc = convDoc.collection("messages").document()
            val msgId = msgDoc.id

            val safeTitle = title.trim().ifBlank { "New Conversation" }.take(80)
            val safePreview = userText.trim().take(120)

            val encryptedTitle = crypto.encrypt(uid, safeTitle, "$uid:$convId:title")
            val encryptedPreview = crypto.encrypt(uid, safePreview, "$uid:$convId:preview")
            val encryptedBody = crypto.encrypt(uid, userText.take(24000), "$uid:$convId:$msgId")

            require(encryptedTitle.length <= 4096) { "Encrypted title exceeds rule limit." }
            require(encryptedPreview.length <= 4096) { "Encrypted preview exceeds rule limit." }
            require(encryptedBody.length <= 65536) { "Encrypted message exceeds rule limit." }

            val batch = db.batch()
            batch.set(
                convDoc,
                mapOf(
                    "userId" to uid,
                    "encryptedTitle" to encryptedTitle,
                    "encryptedPreview" to encryptedPreview,
                    "persona" to persona.name,
                    "cipherSuite" to CryptoManager.CIPHER_SUITE,
                    "keyVersion" to CryptoManager.KEY_VERSION,
                    "messageCount" to 1L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                msgDoc,
                mapOf(
                    "userId" to uid,
                    "conversationId" to convId,
                    "role" to "user",
                    "encryptedText" to encryptedBody,
                    "hasAttachment" to hasAttachment,
                    "cipherSuite" to CryptoManager.CIPHER_SUITE,
                    "keyVersion" to CryptoManager.KEY_VERSION,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(convId to msgId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun appendMessage(
        userId: String,
        conversationId: String,
        role: String,
        plainText: String,
        hasAttachment: Boolean,
        newMessageCount: Long,
        persona: ArsyxPersona,
        updatedTitle: String? = null
    ): Result<String> {
        var docPath = "users/$userId/conversations/$conversationId/messages"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user write." }
            require(conversationId.isNotBlank()) { "Conversation ID cannot be blank." }
            require(role == "user" || role == "model") { "Invalid role: $role" }
            require(plainText.isNotBlank()) { "Message cannot be blank." }

            val convDoc = conversationsRef(uid).document(conversationId)
            val msgDoc = convDoc.collection("messages").document()
            val msgId = msgDoc.id
            docPath = msgDoc.path

            val encryptedBody = crypto.encrypt(uid, plainText.take(24000), "$uid:$conversationId:$msgId")
            val encryptedPreview = crypto.encrypt(
                uid,
                plainText.trim().take(120),
                "$uid:$conversationId:preview"
            )

            require(encryptedBody.length <= 65536) { "Encrypted message exceeds rule limit." }
            require(encryptedPreview.length <= 4096) { "Encrypted preview exceeds rule limit." }

            val convUpdates = mutableMapOf<String, Any>(
                "encryptedPreview" to encryptedPreview,
                "persona" to persona.name,
                "messageCount" to newMessageCount,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!updatedTitle.isNullOrBlank()) {
                val encTitle = crypto.encrypt(uid, updatedTitle.trim().take(80), "$uid:$conversationId:title")
                require(encTitle.length <= 4096) { "Encrypted title exceeds rule limit." }
                convUpdates["encryptedTitle"] = encTitle
            }

            val batch = db.batch()
            batch.set(
                msgDoc,
                mapOf(
                    "userId" to uid,
                    "conversationId" to conversationId,
                    "role" to role,
                    "encryptedText" to encryptedBody,
                    "hasAttachment" to hasAttachment,
                    "cipherSuite" to CryptoManager.CIPHER_SUITE,
                    "keyVersion" to CryptoManager.KEY_VERSION,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(convDoc, convUpdates)
            batch.commit().await()
            Result.success(msgId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateConversationTitle(
        userId: String,
        conversationId: String,
        newTitle: String
    ): Result<Unit> {
        val docPath = "users/$userId/conversations/$conversationId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user write." }
            val encTitle = crypto.encrypt(uid, newTitle.trim().take(80), "$uid:$conversationId:title")
            require(encTitle.length <= 4096) { "Encrypted title exceeds rule limit." }
            conversationsRef(uid).document(conversationId).update(
                mapOf(
                    "encryptedTitle" to encTitle,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateConversationPersona(
        userId: String,
        conversationId: String,
        persona: ArsyxPersona
    ): Result<Unit> {
        val docPath = "users/$userId/conversations/$conversationId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user write." }
            conversationsRef(uid).document(conversationId).update(
                mapOf(
                    "persona" to persona.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteConversation(userId: String, conversationId: String): Result<Unit> {
        val docPath = "users/$userId/conversations/$conversationId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user delete." }
            val msgSnapshot = messagesRef(uid, conversationId).get().await()
            val chunks = msgSnapshot.documents.chunked(400)
            for (chunk in chunks) {
                val batch = db.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
            conversationsRef(uid).document(conversationId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    fun getEncryptionFingerprint(userId: String): String = crypto.getKeyFingerprint(userId)

    fun isEncryptionReady(userId: String): Boolean = crypto.isHardwareKeyReady(userId)
}
