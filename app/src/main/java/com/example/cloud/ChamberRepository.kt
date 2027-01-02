package com.example.cloud

import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.DocumentSnapshot.ServerTimestampBehavior
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.security.SecureRandom
import java.util.UUID

/**
 * Manages Chamber Pack shared tenancy, seat limits, team member roles, and single-use
 * invite codes backed by Firestore `/chambers/{chamberId}` and `/chamber_invites/{code}`.
 */
class ChamberRepository(
    private val db: FirebaseFirestore,
) {
    private val chambersCol get() = db.collection("chambers")
    private val invitesCol get() = db.collection("chamber_invites")
    private val usersCol get() = db.collection("users")

    private val codeAlphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    private val secureRandom = SecureRandom()

    private fun generateInviteCode(length: Int = 8): String = buildString(length) {
        repeat(length) {
            append(codeAlphabet[secureRandom.nextInt(codeAlphabet.length)])
        }
    }

    fun observeMyChambers(uid: String): Flow<List<CloudChamber>> = callbackFlow {
        if (uid.isBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val reg = chambersCol
            .whereArrayContains("memberUids", uid)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    FirestoreErrorHandler.handleFirestoreError(err, OperationType.LIST, "chambers?memberUids=$uid")
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap?.documents.orEmpty().map { doc ->
                    CloudChamber.fromMap(doc.id, doc.getData(ServerTimestampBehavior.ESTIMATE).orEmpty())
                }.sortedByDescending { it.ownerUid == uid }
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun observeMembers(chamberId: String): Flow<List<CloudChamberMember>> = callbackFlow {
        if (chamberId.isBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val path = "chambers/$chamberId/members"
        val reg = chambersCol.document(chamberId).collection("members")
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    FirestoreErrorHandler.handleFirestoreError(err, OperationType.LIST, path)
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap?.documents.orEmpty().map { doc ->
                    CloudChamberMember.fromMap(doc.id, doc.getData(ServerTimestampBehavior.ESTIMATE).orEmpty())
                }.sortedWith(
                    compareBy<CloudChamberMember> {
                        when (it.parsedRole) {
                            ChamberRole.OWNER -> 0
                            ChamberRole.ASSOCIATE -> 1
                            ChamberRole.CLERK -> 2
                        }
                    }.thenBy { it.displayName.ifBlank { it.email }.lowercase() },
                )
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun observeMyInvites(ownerUid: String): Flow<List<CloudChamberInvite>> = callbackFlow {
        if (ownerUid.isBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val reg = invitesCol
            .whereEqualTo("ownerUid", ownerUid)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    FirestoreErrorHandler.handleFirestoreError(err, OperationType.LIST, "chamber_invites?ownerUid=$ownerUid")
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap?.documents.orEmpty().map { doc ->
                    CloudChamberInvite.fromMap(doc.id, doc.getData(ServerTimestampBehavior.ESTIMATE).orEmpty())
                }.sortedByDescending { it.createdAt?.seconds ?: 0L }
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    suspend fun createChamber(
        owner: FirebaseUser,
        name: String,
        city: String,
        seatLimit: Int,
        displayNameFallback: String,
    ): Result<CloudChamber> {
        val cleanName = name.trim().take(200)
        val cleanCity = city.trim().take(120)
        if (cleanName.length < 2) {
            return Result.failure(IllegalArgumentException("Enter a chamber or law firm name (min 2 characters)."))
        }
        val boundedSeats = seatLimit.coerceIn(1, 25)
        val chamberId = "ch_${UUID.randomUUID().toString().replace("-", "").take(20)}"
        val chamberRef = chambersCol.document(chamberId)
        val ownerMemberRef = chamberRef.collection("members").document(owner.uid)
        val userRef = usersCol.document(owner.uid)

        return try {
            val batch = db.batch()
            val chamberPayload = mutableMapOf<String, Any>(
                "ownerUid" to owner.uid,
                "name" to cleanName,
                "seatLimit" to boundedSeats,
                "memberUids" to listOf(owner.uid),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (cleanCity.isNotEmpty()) {
                chamberPayload["city"] = cleanCity
            }
            batch.set(chamberRef, chamberPayload)

            batch.set(
                ownerMemberRef,
                mapOf(
                    "uid" to owner.uid,
                    "email" to owner.email.orEmpty().take(200),
                    "displayName" to displayNameFallback.ifBlank { owner.displayName.orEmpty() }.ifBlank { "Chamber Owner" }.take(160),
                    "role" to ChamberRole.OWNER.code,
                    "status" to "ACTIVE",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )
            batch.commit().await()

            // Best-effort profile link
            runCatching {
                userRef.update(
                    mapOf(
                        "chamberId" to chamberId,
                        "chamberName" to cleanName,
                        "role" to ChamberRole.OWNER.code,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                ).await()
            }

            Result.success(
                CloudChamber(
                    id = chamberId,
                    ownerUid = owner.uid,
                    name = cleanName,
                    city = cleanCity,
                    seatLimit = boundedSeats,
                    memberUids = listOf(owner.uid),
                ),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.CREATE, chamberRef.path)
            Result.failure(Exception(FirestoreErrorHandler.formatMessage(e, OperationType.CREATE, chamberRef.path)))
        }
    }

    suspend fun updateChamberDetails(chamberId: String, name: String, city: String): Result<Unit> {
        val cleanName = name.trim().take(200)
        val cleanCity = city.trim().take(120)
        if (cleanName.length < 2) {
            return Result.failure(IllegalArgumentException("Chamber name must be at least 2 characters."))
        }
        val ref = chambersCol.document(chamberId)
        return try {
            ref.update(
                mapOf(
                    "name" to cleanName,
                    "city" to cleanCity,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.UPDATE, ref.path)
            Result.failure(Exception(FirestoreErrorHandler.formatMessage(e, OperationType.UPDATE, ref.path)))
        }
    }

    suspend fun createInvite(
        chamber: CloudChamber,
        role: ChamberRole,
        inviteeEmail: String,
    ): Result<CloudChamberInvite> {
        if (role == ChamberRole.OWNER) {
            return Result.failure(IllegalArgumentException("Invite role must be Associate or Clerk."))
        }
        if (chamber.memberUids.size >= chamber.seatLimit) {
            return Result.failure(IllegalStateException("All ${chamber.seatLimit} seats are currently filled. Remove a seat first."))
        }
        val cleanEmail = inviteeEmail.trim().lowercase().take(200)
        if (cleanEmail.isNotEmpty() && !cleanEmail.contains("@")) {
            return Result.failure(IllegalArgumentException("Enter a valid email address or leave it blank for an open code."))
        }

        val code = generateInviteCode()
        val expiresAt = System.currentTimeMillis() + (7L * 24L * 60L * 60L * 1000L) // 7 days
        val ref = invitesCol.document(code)

        return try {
            val payload = mutableMapOf<String, Any>(
                "code" to code,
                "chamberId" to chamber.id,
                "chamberName" to chamber.name.take(200),
                "ownerUid" to chamber.ownerUid,
                "role" to role.code,
                "status" to ChamberInviteStatus.OPEN.code,
                "expiresAtMillis" to expiresAt,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (cleanEmail.isNotEmpty()) {
                payload["inviteeEmail"] = cleanEmail
            }
            ref.set(payload).await()
            Result.success(
                CloudChamberInvite(
                    id = code,
                    code = code,
                    chamberId = chamber.id,
                    chamberName = chamber.name,
                    ownerUid = chamber.ownerUid,
                    role = role.code,
                    inviteeEmail = cleanEmail,
                    status = ChamberInviteStatus.OPEN.code,
                    expiresAtMillis = expiresAt,
                ),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.CREATE, ref.path)
            Result.failure(Exception(FirestoreErrorHandler.formatMessage(e, OperationType.CREATE, ref.path)))
        }
    }

    suspend fun revokeInvite(code: String): Result<Unit> {
        val clean = code.trim().uppercase()
        val ref = invitesCol.document(clean)
        return try {
            ref.update(
                mapOf(
                    "status" to ChamberInviteStatus.REVOKED.code,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.UPDATE, ref.path)
            Result.failure(Exception(FirestoreErrorHandler.formatMessage(e, OperationType.UPDATE, ref.path)))
        }
    }

    suspend fun joinChamberWithCode(
        user: FirebaseUser,
        rawCode: String,
        displayNameFallback: String,
    ): Result<String> {
        val code = rawCode.trim().uppercase().replace(Regex("[^A-Z0-9]"), "")
        if (!code.matches(Regex("^[A-Z0-9]{6,12}$"))) {
            return Result.failure(IllegalArgumentException("Enter a valid 8-character chamber invite code."))
        }
        val inviteRef = invitesCol.document(code)
        return try {
            val inviteSnap = inviteRef.get().await()
            if (!inviteSnap.exists()) {
                return Result.failure(IllegalArgumentException("Invite code not found. Double-check the code with your chamber owner."))
            }
            val invite = CloudChamberInvite.fromMap(inviteSnap.id, inviteSnap.getData(ServerTimestampBehavior.ESTIMATE).orEmpty())
            when {
                invite.parsedStatus == ChamberInviteStatus.CLAIMED ->
                    return Result.failure(IllegalStateException("This invite code has already been used."))
                invite.parsedStatus == ChamberInviteStatus.REVOKED ->
                    return Result.failure(IllegalStateException("This invite code was revoked by the chamber owner."))
                invite.isExpired() ->
                    return Result.failure(IllegalStateException("This invite code has expired. Ask the chamber owner for a new code."))
                invite.inviteeEmail.isNotBlank() && !user.email.equals(invite.inviteeEmail, ignoreCase = true) ->
                    return Result.failure(IllegalStateException("This invite is restricted to ${invite.inviteeEmail}."))
            }

            val chamberRef = chambersCol.document(invite.chamberId)
            val memberRef = chamberRef.collection("members").document(user.uid)
            val batch = db.batch()
            batch.update(
                chamberRef,
                mapOf(
                    "memberUids" to FieldValue.arrayUnion(user.uid),
                    "lastJoinCode" to code,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )
            batch.set(
                memberRef,
                mapOf(
                    "uid" to user.uid,
                    "email" to user.email.orEmpty().take(200),
                    "displayName" to displayNameFallback.ifBlank { user.displayName.orEmpty() }.ifBlank { "Member" }.take(160),
                    "role" to invite.parsedRole.code,
                    "status" to "ACTIVE",
                    "joinCode" to code,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )
            batch.update(
                inviteRef,
                mapOf(
                    "status" to ChamberInviteStatus.CLAIMED.code,
                    "claimedByUid" to user.uid,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )
            batch.commit().await()

            runCatching {
                usersCol.document(user.uid).update(
                    mapOf(
                        "chamberId" to invite.chamberId,
                        "chamberName" to invite.chamberName,
                        "role" to invite.parsedRole.code,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                ).await()
            }

            Result.success(invite.chamberName)
        } catch (e: CancellationException) {
            throw e
        } catch (e: com.google.firebase.firestore.FirebaseFirestoreException) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.WRITE, inviteRef.path)
            val msg = if (e.code == com.google.firebase.firestore.FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                "Could not join this chamber. It may be full, you may already be a member, or your verified Google email does not match the invite."
            } else {
                FirestoreErrorHandler.formatMessage(e, OperationType.WRITE, inviteRef.path)
            }
            Result.failure(Exception(msg))
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.WRITE, inviteRef.path)
            Result.failure(Exception(FirestoreErrorHandler.formatMessage(e, OperationType.WRITE, inviteRef.path)))
        }
    }

    suspend fun updateMemberRole(chamberId: String, memberUid: String, newRole: ChamberRole): Result<Unit> {
        if (newRole == ChamberRole.OWNER) {
            return Result.failure(IllegalArgumentException("Cannot promote another member to Owner directly."))
        }
        val ref = chambersCol.document(chamberId).collection("members").document(memberUid)
        return try {
            ref.update(
                mapOf(
                    "role" to newRole.code,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.UPDATE, ref.path)
            Result.failure(Exception(FirestoreErrorHandler.formatMessage(e, OperationType.UPDATE, ref.path)))
        }
    }

    suspend fun removeMember(chamberId: String, ownerUid: String, targetMemberUid: String): Result<Unit> {
        if (targetMemberUid == ownerUid) {
            return Result.failure(IllegalArgumentException("The chamber owner seat cannot be removed."))
        }
        val chamberRef = chambersCol.document(chamberId)
        val memberRef = chamberRef.collection("members").document(targetMemberUid)
        return try {
            val batch = db.batch()
            batch.update(
                chamberRef,
                mapOf(
                    "memberUids" to FieldValue.arrayRemove(targetMemberUid),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )
            batch.delete(memberRef)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.DELETE, memberRef.path)
            Result.failure(Exception(FirestoreErrorHandler.formatMessage(e, OperationType.DELETE, memberRef.path)))
        }
    }

    suspend fun leaveChamber(chamberId: String, myUid: String, ownerUid: String): Result<Unit> {
        if (myUid == ownerUid) {
            return Result.failure(IllegalArgumentException("Owners cannot leave their own chamber. Remove members instead."))
        }
        val chamberRef = chambersCol.document(chamberId)
        val memberRef = chamberRef.collection("members").document(myUid)
        return try {
            val batch = db.batch()
            batch.update(
                chamberRef,
                mapOf(
                    "memberUids" to FieldValue.arrayRemove(myUid),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )
            batch.delete(memberRef)
            batch.commit().await()

            runCatching {
                usersCol.document(myUid).update(
                    mapOf(
                        "chamberId" to "",
                        "chamberName" to "",
                        "role" to ChamberRole.OWNER.code,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.DELETE, memberRef.path)
            Result.failure(Exception(FirestoreErrorHandler.formatMessage(e, OperationType.DELETE, memberRef.path)))
        }
    }
}
