package com.example.data

import android.content.Context
import com.example.R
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

class PrivateCallRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Please sign in with Google to access PrivateCall.")

    private fun userDoc(uid: String) = db.collection("users").document(uid)
    private fun virtualNumbersCol(uid: String) = userDoc(uid).collection("virtual_numbers")
    private fun callLogsCol(uid: String) = userDoc(uid).collection("call_logs")
    private fun blockedCol(uid: String) = userDoc(uid).collection("blocked_numbers")
    private fun contactsCol(uid: String) = userDoc(uid).collection("contacts")

    fun observeProfile(userId: String): Flow<UserProfile?> = flow {
        val path = "users/$userId"
        emitAll(
            userDoc(userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    handleStreamError(error, OperationType.GET, path, userId)
                    throw error
                }
        )
    }

    fun observeVirtualNumbers(userId: String): Flow<List<VirtualNumber>> = flow {
        val path = "users/$userId/virtual_numbers"
        emitAll(
            virtualNumbersCol(userId)
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(VirtualNumber::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    handleStreamError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    fun observeCallLogs(userId: String): Flow<List<CallLog>> = flow {
        val path = "users/$userId/call_logs"
        emitAll(
            callLogsCol(userId)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(100)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(CallLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    handleStreamError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    fun observeBlockedNumbers(userId: String): Flow<List<BlockedNumber>> = flow {
        val path = "users/$userId/blocked_numbers"
        emitAll(
            blockedCol(userId)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(BlockedNumber::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    handleStreamError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    fun observeContacts(userId: String): Flow<List<PrivateContact>> = flow {
        val path = "users/$userId/contacts"
        emitAll(
            contactsCol(userId)
                .orderBy("name", Query.Direction.ASCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(PrivateContact::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    handleStreamError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    private fun handleStreamError(error: Throwable, op: OperationType, path: String, expectedUid: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) return
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(exceptionToLog, op, path)
        }
    }

    suspend fun ensureProfileInitialized(
        userId: String,
        displayName: String,
        email: String?,
    ): Result<Unit> = runMutation(OperationType.WRITE, "users/$userId") {
        val uid = requireUserId()
        check(uid == userId) { "Account changed before initialization." }
        val docRef = userDoc(uid)
        val snap = docRef.get().await()
        if (!snap.exists()) {
            val cleanName = displayName.trim().ifBlank { "Private User" }.take(80)
            val normalizedEmail = email?.trim()?.lowercase()?.takeIf { it.isNotBlank() }?.take(160)
            val payload = mapOf<String, Any?>(
                "userId" to uid,
                "displayName" to cleanName,
                "email" to normalizedEmail,
                "defaultCallerIdMode" to CallerIdMode.PRIVATE_NUMBER.name,
                "themePreference" to ThemePreference.DARK.name,
                "callNotificationsEnabled" to true,
                "voipEncryptionEnabled" to true,
                "indiaComplianceAccepted" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }
            docRef.set(payload).await()
        }
    }

    suspend fun updateProfilePreferences(
        userId: String,
        defaultCallerIdMode: CallerIdMode? = null,
        activeVirtualNumberId: String? = null,
        themePreference: ThemePreference? = null,
        callNotificationsEnabled: Boolean? = null,
        voipEncryptionEnabled: Boolean? = null,
        indiaComplianceAccepted: Boolean? = null,
        displayName: String? = null,
    ): Result<Unit> = runMutation(OperationType.UPDATE, "users/$userId") {
        val uid = requireUserId()
        check(uid == userId) { "Account mismatch." }
        val updates = mutableMapOf<String, Any>(
            "updatedAt" to FieldValue.serverTimestamp(),
        )
        defaultCallerIdMode?.let { updates["defaultCallerIdMode"] = it.name }
        activeVirtualNumberId?.let { updates["activeVirtualNumberId"] = it.take(128) }
        themePreference?.let { updates["themePreference"] = it.name }
        callNotificationsEnabled?.let { updates["callNotificationsEnabled"] = it }
        voipEncryptionEnabled?.let { updates["voipEncryptionEnabled"] = it }
        indiaComplianceAccepted?.let { updates["indiaComplianceAccepted"] = it }
        displayName?.trim()?.takeIf { it.isNotBlank() }?.let { updates["displayName"] = it.take(80) }
        userDoc(uid).update(updates).await()
    }

    suspend fun provisionVirtualNumber(
        userId: String,
        option: AvailableVirtualNumberOption,
        label: String,
        makeDefault: Boolean,
    ): Result<String> = runMutationWithValue(OperationType.CREATE, "users/$userId/virtual_numbers") {
        val uid = requireUserId()
        check(uid == userId) { "Account mismatch." }
        val cleanLabel = label.trim().ifBlank { "${option.region} Line" }.take(40)
        val col = virtualNumbersCol(uid)
        val existing = col.get().await().documents
        val batch = db.batch()
        if (makeDefault) {
            existing.forEach { doc ->
                batch.update(
                    doc.reference,
                    mapOf("defaultNumber" to false, "updatedAt" to FieldValue.serverTimestamp()),
                )
            }
        }
        val newRef = col.document()
        val payload = mapOf(
            "userId" to uid,
            "e164Number" to option.e164Number,
            "label" to cleanLabel,
            "countryCode" to option.countryCode.take(4),
            "region" to option.region.take(60),
            "provider" to option.provider.name,
            "status" to VirtualNumberStatus.ACTIVE.name,
            "supportsPrivateId" to option.supportsPrivateId,
            "supportsInternational" to option.supportsInternational,
            "defaultNumber" to (makeDefault || existing.isEmpty()),
            "capabilities" to option.capabilities.take(6),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
        )
        batch.set(newRef, payload)
        val profileSnap = userDoc(uid).get().await()
        if (!profileSnap.exists()) {
            val initPayload = mapOf<String, Any?>(
                "userId" to uid,
                "displayName" to (auth.currentUser?.displayName?.trim()?.ifBlank { "Private User" }?.take(80) ?: "Private User"),
                "email" to auth.currentUser?.email?.trim()?.lowercase()?.takeIf { it.isNotBlank() }?.take(160),
                "defaultCallerIdMode" to CallerIdMode.PRIVATE_NUMBER.name,
                "activeVirtualNumberId" to newRef.id,
                "themePreference" to ThemePreference.DARK.name,
                "callNotificationsEnabled" to true,
                "voipEncryptionEnabled" to true,
                "indiaComplianceAccepted" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }
            batch.set(userDoc(uid), initPayload)
        } else if (makeDefault || existing.isEmpty()) {
            batch.update(
                userDoc(uid),
                mapOf(
                    "activeVirtualNumberId" to newRef.id,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )
        }
        batch.commit().await()
        newRef.id
    }

    suspend fun setDefaultVirtualNumber(userId: String, numberId: String): Result<Unit> =
        runMutation(OperationType.UPDATE, "users/$userId/virtual_numbers/$numberId") {
            val uid = requireUserId()
            check(uid == userId) { "Account mismatch." }
            val docs = virtualNumbersCol(uid).get().await().documents
            val batch = db.batch()
            docs.forEach { doc ->
                val isTarget = doc.id == numberId
                batch.update(
                    doc.reference,
                    mapOf(
                        "defaultNumber" to isTarget,
                        "status" to if (isTarget) VirtualNumberStatus.ACTIVE.name else (doc.getString("status") ?: VirtualNumberStatus.ACTIVE.name),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
            }
            val profileSnap = userDoc(uid).get().await()
            if (profileSnap.exists()) {
                batch.update(
                    userDoc(uid),
                    mapOf(
                        "activeVirtualNumberId" to numberId,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
            } else {
                val initPayload = mapOf<String, Any?>(
                    "userId" to uid,
                    "displayName" to (auth.currentUser?.displayName?.trim()?.ifBlank { "Private User" }?.take(80) ?: "Private User"),
                    "email" to auth.currentUser?.email?.trim()?.lowercase()?.takeIf { it.isNotBlank() }?.take(160),
                    "defaultCallerIdMode" to CallerIdMode.PRIVATE_NUMBER.name,
                    "activeVirtualNumberId" to numberId,
                    "themePreference" to ThemePreference.DARK.name,
                    "callNotificationsEnabled" to true,
                    "voipEncryptionEnabled" to true,
                    "indiaComplianceAccepted" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ).filterValues { it != null }
                batch.set(userDoc(uid), initPayload)
            }
            batch.commit().await()
        }

    suspend fun updateVirtualNumber(
        userId: String,
        numberId: String,
        label: String? = null,
        status: VirtualNumberStatus? = null,
    ): Result<Unit> = runMutation(OperationType.UPDATE, "users/$userId/virtual_numbers/$numberId") {
        val uid = requireUserId()
        check(uid == userId) { "Account mismatch." }
        val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
        label?.trim()?.takeIf { it.isNotBlank() }?.let { updates["label"] = it.take(40) }
        status?.let { updates["status"] = it.name }
        virtualNumbersCol(uid).document(numberId).update(updates).await()
    }

    suspend fun deleteVirtualNumber(userId: String, numberId: String): Result<Unit> =
        runMutation(OperationType.DELETE, "users/$userId/virtual_numbers/$numberId") {
            val uid = requireUserId()
            check(uid == userId) { "Account mismatch." }
            virtualNumbersCol(uid).document(numberId).delete().await()
        }

    suspend fun logCall(
        userId: String,
        remoteNumber: String,
        remoteDisplayName: String?,
        direction: CallDirection,
        callerIdMode: CallerIdMode,
        virtualNumber: VirtualNumber?,
        durationSeconds: Long,
        status: CallStatus,
        routeType: CallRouteType,
        errorReason: String? = null,
        notePlaintext: String? = null,
    ): Result<String> = runMutationWithValue(OperationType.CREATE, "users/$userId/call_logs") {
        val uid = requireUserId()
        check(uid == userId) { "Account mismatch." }
        val normalized = normalizeDialNumber(remoteNumber).ifBlank { "000" }
        val encryptedNote = notePlaintext?.takeIf { it.isNotBlank() }?.let { PrivacyCrypto.encrypt(it) }?.take(2000)
        val newRef = callLogsCol(uid).document()
        val payload = mapOf<String, Any?>(
            "userId" to uid,
            "remoteNumber" to normalized,
            "remoteDisplayName" to remoteDisplayName?.trim()?.takeIf { it.isNotBlank() }?.take(80),
            "direction" to direction.name,
            "callerIdMode" to callerIdMode.name,
            "virtualNumberId" to virtualNumber?.id?.takeIf { it.isNotBlank() },
            "virtualNumberMasked" to virtualNumber?.maskedDisplay(),
            "durationSeconds" to durationSeconds.coerceIn(0L, 86400L),
            "status" to status.name,
            "routeType" to routeType.name,
            "errorReason" to errorReason?.trim()?.takeIf { it.isNotBlank() }?.take(200),
            "encryptedNote" to encryptedNote,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
        ).filterValues { it != null }
        newRef.set(payload).await()
        newRef.id
    }

    suspend fun updateCallNote(userId: String, callId: String, notePlaintext: String): Result<Unit> =
        runMutation(OperationType.UPDATE, "users/$userId/call_logs/$callId") {
            val uid = requireUserId()
            check(uid == userId) { "Account mismatch." }
            val encrypted = if (notePlaintext.isBlank()) "" else PrivacyCrypto.encrypt(notePlaintext).take(2000)
            callLogsCol(uid).document(callId).update(
                mapOf(
                    "encryptedNote" to encrypted,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
        }

    suspend fun deleteCallLog(userId: String, callId: String): Result<Unit> =
        runMutation(OperationType.DELETE, "users/$userId/call_logs/$callId") {
            val uid = requireUserId()
            check(uid == userId) { "Account mismatch." }
            callLogsCol(uid).document(callId).delete().await()
        }

    suspend fun clearAllCallLogs(userId: String): Result<Unit> =
        runMutation(OperationType.DELETE, "users/$userId/call_logs") {
            val uid = requireUserId()
            check(uid == userId) { "Account mismatch." }
            val docs = callLogsCol(uid).get().await().documents
            docs.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
        }

    suspend fun blockNumber(
        userId: String,
        phoneNumber: String,
        label: String?,
        reason: String?,
    ): Result<Unit> = runMutation(OperationType.CREATE, "users/$userId/blocked_numbers") {
        val uid = requireUserId()
        check(uid == userId) { "Account mismatch." }
        val normalized = normalizeDialNumber(phoneNumber)
        require(isValidDialableNumber(normalized)) { "Enter a valid phone number to block." }
        val payload = mapOf<String, Any?>(
            "userId" to uid,
            "phoneNumber" to normalized,
            "label" to label?.trim()?.takeIf { it.isNotBlank() }?.take(60),
            "reason" to reason?.trim()?.takeIf { it.isNotBlank() }?.take(160),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
        ).filterValues { it != null }
        blockedCol(uid).document().set(payload).await()
    }

    suspend fun unblockNumber(userId: String, blockId: String): Result<Unit> =
        runMutation(OperationType.DELETE, "users/$userId/blocked_numbers/$blockId") {
            val uid = requireUserId()
            check(uid == userId) { "Account mismatch." }
            blockedCol(uid).document(blockId).delete().await()
        }

    suspend fun saveContact(
        userId: String,
        existingContactId: String?,
        name: String,
        phoneNumber: String,
        notePlaintext: String?,
        favorite: Boolean,
    ): Result<Unit> = runMutation(OperationType.WRITE, "users/$userId/contacts") {
        val uid = requireUserId()
        check(uid == userId) { "Account mismatch." }
        val cleanName = name.trim().take(80)
        val normalized = normalizeDialNumber(phoneNumber)
        require(cleanName.isNotEmpty()) { "Contact name is required." }
        require(isValidDialableNumber(normalized)) { "Enter a valid phone number." }
        val encryptedNote = notePlaintext?.takeIf { it.isNotBlank() }?.let { PrivacyCrypto.encrypt(it) }?.take(1000)

        if (!existingContactId.isNullOrBlank()) {
            val updates = mutableMapOf<String, Any>(
                "name" to cleanName,
                "phoneNumber" to normalized,
                "favorite" to favorite,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (encryptedNote != null) updates["encryptedNote"] = encryptedNote
            contactsCol(uid).document(existingContactId).update(updates).await()
        } else {
            val payload = mapOf<String, Any?>(
                "userId" to uid,
                "name" to cleanName,
                "phoneNumber" to normalized,
                "encryptedNote" to encryptedNote,
                "favorite" to favorite,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }
            contactsCol(uid).document().set(payload).await()
        }
    }

    suspend fun importContacts(userId: String, entries: List<DeviceContactEntry>, existingPhones: Set<String>): Result<Int> =
        runMutationWithValue(OperationType.CREATE, "users/$userId/contacts") {
            val uid = requireUserId()
            check(uid == userId) { "Account mismatch." }
            val toAdd = entries.filter { it.phoneNumber !in existingPhones }.take(30)
            if (toAdd.isEmpty()) return@runMutationWithValue 0
            val batch = db.batch()
            toAdd.forEach { entry ->
                val ref = contactsCol(uid).document()
                val payload = mapOf(
                    "userId" to uid,
                    "name" to entry.name.take(80),
                    "phoneNumber" to entry.phoneNumber,
                    "favorite" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                batch.set(ref, payload)
            }
            batch.commit().await()
            toAdd.size
        }

    suspend fun toggleContactFavorite(userId: String, contactId: String, favorite: Boolean): Result<Unit> =
        runMutation(OperationType.UPDATE, "users/$userId/contacts/$contactId") {
            val uid = requireUserId()
            check(uid == userId) { "Account mismatch." }
            contactsCol(uid).document(contactId).update(
                mapOf("favorite" to favorite, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
        }

    suspend fun deleteContact(userId: String, contactId: String): Result<Unit> =
        runMutation(OperationType.DELETE, "users/$userId/contacts/$contactId") {
            val uid = requireUserId()
            check(uid == userId) { "Account mismatch." }
            contactsCol(uid).document(contactId).delete().await()
        }

    suspend fun deleteAllUserData(userId: String): Result<Unit> =
        runMutation(OperationType.DELETE, "users/$userId") {
            val uid = requireUserId()
            check(uid == userId) { "Account mismatch." }
            listOf(
                virtualNumbersCol(uid),
                callLogsCol(uid),
                blockedCol(uid),
                contactsCol(uid),
            ).forEach { col ->
                val docs = col.get().await().documents
                docs.chunked(400).forEach { chunk ->
                    val batch = db.batch()
                    chunk.forEach { batch.delete(it.reference) }
                    batch.commit().await()
                }
            }
            userDoc(uid).delete().await()
        }

    suspend fun fetchIdToken(): String? = try {
        auth.currentUser?.getIdToken(false)?.await()?.token
    } catch (_: Exception) {
        null
    }

    private suspend fun runMutation(
        op: OperationType,
        path: String,
        block: suspend () -> Unit,
    ): Result<Unit> = try {
        block()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, op, path)
        Result.failure(e)
    }

    private suspend fun <T> runMutationWithValue(
        op: OperationType,
        path: String,
        block: suspend () -> T,
    ): Result<T> = try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, op, path)
        Result.failure(e)
    }
}
