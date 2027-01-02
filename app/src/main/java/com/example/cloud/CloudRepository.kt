package com.example.cloud

import com.example.billing.PlanCode
import com.example.billing.SubscriptionConfig
import com.example.data.CaseEntity
import com.example.data.DiaryRepository
import com.example.data.HearingEntity
import com.example.data.SettingsEntity
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.DocumentSnapshot.ServerTimestampBehavior
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.util.UUID

/**
 * Server-backed Firestore repository synchronized with the offline-first Room DiaryRepository.
 * Always receives the named FirebaseFirestore instance initialized from `R.string.firestore_database_id`.
 */
class CloudRepository(
    private val db: FirebaseFirestore,
) {
    private val usersCol get() = db.collection("users")
    private val adminsCol get() = db.collection("admins")
    private val subscriptionsCol get() = db.collection("subscriptions")
    private val paymentRequestsCol get() = db.collection("payment_requests")

    fun isEmailAdmin(user: FirebaseUser?): Boolean {
        if (user == null) return false
        return user.email.equals(SubscriptionConfig.ADMIN_EMAIL, ignoreCase = true) && user.isEmailVerified
    }

    suspend fun checkIsAdmin(user: FirebaseUser?): Boolean {
        if (user == null) return false
        if (isEmailAdmin(user)) return true
        return try {
            adminsCol.document(user.uid).get().await().exists()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }

    suspend fun ensureUserProfile(user: FirebaseUser, localSettings: SettingsEntity): Result<CloudUserProfile> {
        val docRef = usersCol.document(user.uid)
        val path = docRef.path
        return try {
            val snap = docRef.get().await()
            if (snap.exists()) {
                val data = snap.getData(ServerTimestampBehavior.ESTIMATE).orEmpty()
                Result.success(CloudUserProfile.fromMap(snap.id, data))
            } else {
                val fallbackName = localSettings.lawyerName.ifBlank { user.displayName.orEmpty() }.ifBlank { "Advocate" }
                val profile = CloudUserProfile(
                    id = user.uid,
                    uid = user.uid,
                    email = user.email.orEmpty(),
                    displayName = user.displayName.orEmpty().ifBlank { fallbackName },
                    lawyerName = fallbackName,
                    barCouncilNo = localSettings.barLicenseNo,
                    chamberName = localSettings.chamberName,
                    city = localSettings.lawyerCity,
                    phone = localSettings.lawyerPhone,
                    website = localSettings.lawyerWebsite,
                    bio = localSettings.lawyerBio,
                    language = localSettings.language,
                    role = "OWNER",
                )
                docRef.set(profile.toCreateMap()).await()
                Result.success(profile)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(Exception(FirestoreErrorHandler.formatMessage(e, OperationType.WRITE, path)))
        }
    }

    suspend fun updateUserProfileFromSettings(uid: String, settings: SettingsEntity, googleDisplayName: String): Result<Unit> {
        val docRef = usersCol.document(uid)
        val path = docRef.path
        return try {
            val snap = docRef.get().await()
            if (!snap.exists()) {
                val email = ""
                val createMap = mapOf(
                    "uid" to uid,
                    "email" to email,
                    "displayName" to googleDisplayName.ifBlank { settings.lawyerName }.ifBlank { "Advocate" },
                    "lawyerName" to settings.lawyerName,
                    "barCouncilNo" to settings.barLicenseNo,
                    "chamberId" to "",
                    "chamberName" to settings.chamberName,
                    "city" to settings.lawyerCity,
                    "phone" to settings.lawyerPhone,
                    "website" to settings.lawyerWebsite,
                    "bio" to settings.lawyerBio,
                    "language" to (if (settings.language == "ur") "ur" else "en"),
                    "role" to "OWNER",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                docRef.set(createMap).await()
            } else {
                docRef.update(
                    mapOf(
                        "lawyerName" to settings.lawyerName.take(160),
                        "barCouncilNo" to settings.barLicenseNo.take(80),
                        "chamberName" to settings.chamberName.take(200),
                        "city" to settings.lawyerCity.take(120),
                        "phone" to settings.lawyerPhone.take(40),
                        "website" to settings.lawyerWebsite.take(240),
                        "bio" to settings.lawyerBio.take(600),
                        "language" to (if (settings.language == "ur") "ur" else "en"),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(Exception(FirestoreErrorHandler.formatMessage(e, OperationType.UPDATE, path)))
        }
    }

    fun observeSubscription(uid: String): Flow<CloudSubscription?> = callbackFlow {
        val reg = subscriptionsCol.document(uid).addSnapshotListener { snap, err ->
            if (err != null) {
                FirestoreErrorHandler.handleFirestoreError(err, OperationType.GET, "subscriptions/$uid")
                trySend(null)
                return@addSnapshotListener
            }
            if (snap != null && snap.exists()) {
                val data = snap.getData(ServerTimestampBehavior.ESTIMATE).orEmpty()
                trySend(CloudSubscription.fromMap(snap.id, data))
            } else {
                trySend(null)
            }
        }
        awaitClose { reg.remove() }
    }

    fun observeMyPaymentRequests(uid: String): Flow<List<CloudPaymentRequest>> = callbackFlow {
        val reg = paymentRequestsCol
            .whereEqualTo("userId", uid)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    FirestoreErrorHandler.handleFirestoreError(err, OperationType.LIST, "payment_requests?userId=$uid")
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap?.documents.orEmpty().map { doc ->
                    CloudPaymentRequest.fromMap(doc.id, doc.getData(ServerTimestampBehavior.ESTIMATE).orEmpty())
                }.sortedByDescending { it.createdAt?.seconds ?: 0L }
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun observeAllPaymentRequestsForAdmin(): Flow<List<CloudPaymentRequest>> = callbackFlow {
        val reg = paymentRequestsCol
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    FirestoreErrorHandler.handleFirestoreError(err, OperationType.LIST, "payment_requests")
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap?.documents.orEmpty().map { doc ->
                    CloudPaymentRequest.fromMap(doc.id, doc.getData(ServerTimestampBehavior.ESTIMATE).orEmpty())
                }
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun observeAllUsersForAdmin(): Flow<List<CloudUserProfile>> = callbackFlow {
        val reg = usersCol.addSnapshotListener { snap, err ->
            if (err != null) {
                FirestoreErrorHandler.handleFirestoreError(err, OperationType.LIST, "users")
                trySend(emptyList())
                return@addSnapshotListener
            }
            val list = snap?.documents.orEmpty().map { doc ->
                CloudUserProfile.fromMap(doc.id, doc.getData(ServerTimestampBehavior.ESTIMATE).orEmpty())
            }.sortedByDescending { it.updatedAt?.seconds ?: 0L }
            trySend(list)
        }
        awaitClose { reg.remove() }
    }

    fun observeAllSubscriptionsForAdmin(): Flow<Map<String, CloudSubscription>> = callbackFlow {
        val reg = subscriptionsCol.addSnapshotListener { snap, err ->
            if (err != null) {
                FirestoreErrorHandler.handleFirestoreError(err, OperationType.LIST, "subscriptions")
                trySend(emptyMap())
                return@addSnapshotListener
            }
            val map = snap?.documents.orEmpty().associate { doc ->
                val sub = CloudSubscription.fromMap(doc.id, doc.getData(ServerTimestampBehavior.ESTIMATE).orEmpty())
                doc.id to sub
            }
            trySend(map)
        }
        awaitClose { reg.remove() }
    }

    suspend fun submitPaymentRequest(
        user: FirebaseUser,
        userName: String,
        planCode: PlanCode,
        method: PaymentMethod,
        referenceNo: String,
        proofNote: String,
    ): Result<String> {
        val cleanRef = referenceNo.trim()
        if (!planCode.isPaid) {
            return Result.failure(IllegalArgumentException("Select a paid plan to request an upgrade."))
        }
        if (cleanRef.length < 3) {
            return Result.failure(IllegalArgumentException("Enter a valid transaction ID / reference (min 3 characters)."))
        }
        val requestId = "pr_${UUID.randomUUID().toString().replace("-", "").take(20)}"
        val docRef = paymentRequestsCol.document(requestId)
        val path = docRef.path
        return try {
            val payload = mapOf(
                "userId" to user.uid,
                "userEmail" to user.email.orEmpty().take(200),
                "userName" to userName.ifBlank { user.displayName.orEmpty() }.ifBlank { "Advocate" }.take(160),
                "planCode" to planCode.code,
                "amountPkr" to planCode.amountPkr,
                "method" to method.code,
                "referenceNo" to cleanRef.take(120),
                "proofNote" to proofNote.trim().take(600),
                "status" to PaymentRequestStatus.PENDING.code,
                "reviewNote" to "",
                "reviewedBy" to "",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            docRef.set(payload).await()
            Result.success(requestId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(Exception(FirestoreErrorHandler.formatMessage(e, OperationType.CREATE, path)))
        }
    }

    /**
     * Atomically approves a payment request AND activates the authoritative subscription document.
     */
    suspend fun approvePaymentRequestAdmin(
        request: CloudPaymentRequest,
        adminEmail: String,
        reviewNote: String = "Approved via Admin Dashboard",
    ): Result<Unit> {
        val plan = PlanCode.fromCode(request.planCode)
        val now = System.currentTimeMillis()
        val durationMs = when (plan) {
            PlanCode.PRO_ANNUAL, PlanCode.CHAMBER_ANNUAL -> 365L * 24L * 60L * 60L * 1000L
            else -> 30L * 24L * 60L * 60L * 1000L
        }
        val reqRef = paymentRequestsCol.document(request.id)
        val subRef = subscriptionsCol.document(request.userId)
        return try {
            val existingSub = subRef.get().await()
            val batch = db.batch()
            batch.update(
                reqRef,
                mapOf(
                    "status" to PaymentRequestStatus.APPROVED.code,
                    "reviewNote" to reviewNote.trim().take(600),
                    "reviewedBy" to adminEmail.take(200),
                    "reviewedAtMillis" to now,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )
            if (existingSub.exists()) {
                batch.update(
                    subRef,
                    mapOf(
                        "planCode" to plan.code,
                        "status" to "ACTIVE",
                        "seatLimit" to plan.seatLimit,
                        "startsAtMillis" to now,
                        "endsAtMillis" to (now + durationMs),
                        "provider" to "DIRECT_MANUAL",
                        "updatedBy" to adminEmail.take(200),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
            } else {
                batch.set(
                    subRef,
                    mapOf(
                        "userId" to request.userId,
                        "planCode" to plan.code,
                        "status" to "ACTIVE",
                        "seatLimit" to plan.seatLimit,
                        "startsAtMillis" to now,
                        "endsAtMillis" to (now + durationMs),
                        "provider" to "DIRECT_MANUAL",
                        "updatedBy" to adminEmail.take(200),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.WRITE, reqRef.path)
            Result.failure(Exception(FirestoreErrorHandler.formatMessage(e, OperationType.WRITE, reqRef.path)))
        }
    }

    suspend fun rejectPaymentRequestAdmin(
        request: CloudPaymentRequest,
        adminEmail: String,
        reviewNote: String,
    ): Result<Unit> {
        val reqRef = paymentRequestsCol.document(request.id)
        return try {
            reqRef.update(
                mapOf(
                    "status" to PaymentRequestStatus.REJECTED.code,
                    "reviewNote" to reviewNote.trim().ifBlank { "Payment reference could not be verified." }.take(600),
                    "reviewedBy" to adminEmail.take(200),
                    "reviewedAtMillis" to System.currentTimeMillis(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.UPDATE, reqRef.path)
            Result.failure(Exception(FirestoreErrorHandler.formatMessage(e, OperationType.UPDATE, reqRef.path)))
        }
    }

    suspend fun assignPlanAdmin(
        targetUserId: String,
        planCode: PlanCode,
        daysValid: Int,
        adminEmail: String,
    ): Result<Unit> {
        val subRef = subscriptionsCol.document(targetUserId)
        val now = System.currentTimeMillis()
        val endsAt = if (planCode.isPaid) now + daysValid.coerceAtLeast(1) * 24L * 60L * 60L * 1000L else 0L
        return try {
            val snap = subRef.get().await()
            if (snap.exists()) {
                subRef.update(
                    mapOf(
                        "planCode" to planCode.code,
                        "status" to "ACTIVE",
                        "seatLimit" to planCode.seatLimit,
                        "startsAtMillis" to now,
                        "endsAtMillis" to endsAt,
                        "provider" to if (planCode.isPaid) "ADMIN_GRANT" else "FREE_DEFAULT",
                        "updatedBy" to adminEmail.take(200),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                ).await()
            } else {
                subRef.set(
                    mapOf(
                        "userId" to targetUserId,
                        "planCode" to planCode.code,
                        "status" to "ACTIVE",
                        "seatLimit" to planCode.seatLimit,
                        "startsAtMillis" to now,
                        "endsAtMillis" to endsAt,
                        "provider" to if (planCode.isPaid) "ADMIN_GRANT" else "FREE_DEFAULT",
                        "updatedBy" to adminEmail.take(200),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.WRITE, subRef.path)
            Result.failure(Exception(FirestoreErrorHandler.formatMessage(e, OperationType.WRITE, subRef.path)))
        }
    }

    /**
     * Offline-first incremental PUSH + PULL sync between Room and Firestore.
     * Preserves case_uuid, verification_state, and lawyer-owned notes.
     */
    suspend fun syncCasesWithRoom(
        uid: String,
        localRepo: DiaryRepository,
        lastSyncAtMillis: Long,
    ): Result<Pair<Int, Int>> {
        val casesCol = usersCol.document(uid).collection("cases")
        return try {
            // 1. PUSH pending local cases strictly owned by this authenticated uid
            val pending = localRepo.getPendingSyncCasesForOwner(uid)
            var pushed = 0
            for (local in pending) {
                val safeCaseNo = local.caseNo.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(80).ifBlank { "case_${local.id}" }
                val remoteId = local.remoteId.ifBlank { "c_${local.districtId}_$safeCaseNo" }.take(128)
                val docRef = casesCol.document(remoteId)
                val now = System.currentTimeMillis()
                val verificationState = when {
                    local.verifiedAt > 0L && !local.nextDate.isNullOrBlank() && local.verifiedDateIso == local.nextDate -> "VERIFIED"
                    local.syncNeedsVerification || local.uuid.isBlank() -> "NEEDS_VERIFICATION"
                    else -> "SYNCED"
                }
                val existsSnap = docRef.get().await()
                val basePayload = mutableMapOf<String, Any>(
                    "userId" to uid,
                    "caseNo" to local.caseNo.take(100),
                    "districtId" to local.districtId,
                    "districtName" to local.districtName.take(100),
                    "caseUuid" to local.uuid.take(160),
                    "titleEn" to local.titleEn.take(400),
                    "titleUr" to local.titleUr.take(400),
                    "status" to local.status.take(80),
                    "category" to local.category.take(200),
                    "firNo" to local.firNo.take(80),
                    "firYear" to local.firYear.take(20),
                    "policeStation" to local.policeStation.take(160),
                    "offence" to local.offence.take(200),
                    "courtName" to local.courtName.take(240),
                    "judgeName" to local.judgeName.take(240),
                    "stage" to local.stage.take(200),
                    "nextDateIso" to local.nextDate.orEmpty().take(40),
                    "verificationState" to verificationState,
                    "lastCheckedAtMillis" to local.lastCheckedAt,
                    "verifiedAtMillis" to local.verifiedAt,
                    "verifiedDateIso" to local.verifiedDateIso.take(40),
                    "clientName" to local.clientName.take(160),
                    "clientPhone" to local.clientPhone.take(40),
                    "mySide" to local.mySide.take(80),
                    "notes" to local.notes.take(4000),
                    "feeNote" to local.feeNote.take(500),
                    "tag" to local.tag.take(80),
                    "archived" to local.archived,
                    "clientUpdatedAtMillis" to (if (local.updatedAt > 0L) local.updatedAt else now),
                    "deletedAtMillis" to (local.deletedAt ?: 0L),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                if (!existsSnap.exists()) {
                    basePayload["createdAt"] = FieldValue.serverTimestamp()
                    docRef.set(basePayload).await()
                } else {
                    docRef.set(basePayload, SetOptions.merge()).await()
                }

                // Sync hearings subcollection (latest 20 rows for fast cloud backup)
                val hearings = localRepo.getHearingsForCaseSnapshot(local.id).take(20)
                if (hearings.isNotEmpty()) {
                    val batch = db.batch()
                    hearings.forEach { h ->
                        val hId = "h_${h.srNo}_${h.date.replace(Regex("[^a-zA-Z0-9._-]"), "_")}".take(128)
                        val hRef = docRef.collection("hearings").document(hId)
                        batch.set(
                            hRef,
                            mapOf(
                                "userId" to uid,
                                "srNo" to h.srNo,
                                "dateIso" to h.date.take(40),
                                "judgeName" to h.judgeName.take(240),
                                "stage" to h.stage.take(240),
                                "shortOrder" to h.shortOrder.take(2000),
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp(),
                            ),
                        )
                    }
                    batch.commit().await()
                }
                localRepo.markCaseSynced(local.id, uid, remoteId, now)
                pushed++
            }

            // 2. PULL only server-authorized cases under users/{uid}/cases
            val isFullPull = lastSyncAtMillis <= 0L
            val pullQuery = if (!isFullPull) {
                casesCol.whereGreaterThan("clientUpdatedAtMillis", lastSyncAtMillis)
            } else {
                casesCol
            }
            val remoteDocs = pullQuery.get().await().documents
            val allowedRemoteIds = HashSet<String>(remoteDocs.size)
            var pulled = 0
            for (doc in remoteDocs) {
                val data = doc.getData(ServerTimestampBehavior.ESTIMATE) ?: continue
                val caseNo = data["caseNo"] as? String ?: continue
                val deletedMillis = (data["deletedAtMillis"] as? Number)?.toLong() ?: 0L
                if (deletedMillis <= 0L) {
                    allowedRemoteIds.add(doc.id)
                }
                val districtId = (data["districtId"] as? Number)?.toInt() ?: 30
                val verState = data["verificationState"] as? String ?: "NEEDS_VERIFICATION"
                val nextDate = (data["nextDateIso"] as? String).takeIf { !it.isNullOrBlank() }
                val remoteCase = CaseEntity(
                    caseNo = caseNo,
                    districtId = districtId,
                    districtName = data["districtName"] as? String ?: "",
                    uuid = data["caseUuid"] as? String ?: "",
                    titleEn = data["titleEn"] as? String ?: caseNo,
                    titleUr = data["titleUr"] as? String ?: "",
                    status = data["status"] as? String ?: "Pending",
                    category = data["category"] as? String ?: "",
                    firNo = data["firNo"] as? String ?: "",
                    firYear = data["firYear"] as? String ?: "",
                    policeStation = data["policeStation"] as? String ?: "",
                    offence = data["offence"] as? String ?: "",
                    courtName = data["courtName"] as? String ?: "",
                    judgeName = data["judgeName"] as? String ?: "",
                    stage = data["stage"] as? String ?: "",
                    nextDate = nextDate,
                    isDateAwaited = nextDate == null,
                    isManualOnly = (data["caseUuid"] as? String).isNullOrBlank(),
                    lastCheckedAt = (data["lastCheckedAtMillis"] as? Number)?.toLong() ?: 0L,
                    verifiedAt = (data["verifiedAtMillis"] as? Number)?.toLong() ?: 0L,
                    verifiedDateIso = data["verifiedDateIso"] as? String ?: "",
                    syncNeedsVerification = verState == "NEEDS_VERIFICATION",
                    clientName = data["clientName"] as? String ?: "",
                    clientPhone = data["clientPhone"] as? String ?: "",
                    mySide = data["mySide"] as? String ?: "",
                    notes = data["notes"] as? String ?: "",
                    feeNote = data["feeNote"] as? String ?: "",
                    tag = data["tag"] as? String ?: "",
                    archived = data["archived"] as? Boolean ?: false,
                    ownerUid = uid,
                    remoteId = doc.id,
                    updatedAt = (data["clientUpdatedAtMillis"] as? Number)?.toLong() ?: 0L,
                    deletedAt = deletedMillis.takeIf { it > 0L },
                    syncStatus = "SYNCED",
                )
                val remoteHearings = if (deletedMillis > 0L) {
                    emptyList()
                } else {
                    runCatching {
                        doc.reference.collection("hearings").get().await().documents.mapNotNull { hDoc ->
                            val hData = hDoc.getData(ServerTimestampBehavior.ESTIMATE) ?: return@mapNotNull null
                            HearingEntity(
                                caseId = 0L,
                                srNo = (hData["srNo"] as? Number)?.toInt() ?: 0,
                                date = hData["dateIso"] as? String ?: return@mapNotNull null,
                                judgeName = hData["judgeName"] as? String ?: "",
                                stage = hData["stage"] as? String ?: "",
                                shortOrder = hData["shortOrder"] as? String ?: "",
                                remoteId = hDoc.id,
                                syncStatus = "SYNCED",
                            )
                        }
                    }.getOrDefault(emptyList())
                }
                localRepo.upsertFromCloudPull(uid, remoteCase, remoteHearings)
                pulled++
            }
            // On a full reconciliation pull, prune any locally cached SYNCED records removed on server
            if (isFullPull) {
                localRepo.pruneUnauthorizedSyncedCases(uid, allowedRemoteIds)
            }
            Result.success(pushed to pulled)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.WRITE, casesCol.path)
            Result.failure(Exception(FirestoreErrorHandler.formatMessage(e, OperationType.WRITE, casesCol.path)))
        }
    }
}
