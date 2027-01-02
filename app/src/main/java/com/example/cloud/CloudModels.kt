package com.example.cloud

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class PaymentMethod(val code: String, val label: String) {
    JAZZCASH("JAZZCASH", "JazzCash"),
    EASYPAISA("EASYPAISA", "Easypaisa"),
    RAAST("RAAST", "Raast"),
    BANK_TRANSFER("BANK_TRANSFER", "Bank Transfer");

    companion object {
        fun fromCode(raw: String?): PaymentMethod =
            entries.firstOrNull { it.code.equals(raw, ignoreCase = true) } ?: JAZZCASH
    }
}

enum class PaymentRequestStatus(val code: String, val label: String) {
    PENDING("PENDING", "Pending Review"),
    APPROVED("APPROVED", "Approved"),
    REJECTED("REJECTED", "Rejected");

    companion object {
        fun fromCode(raw: String?): PaymentRequestStatus =
            entries.firstOrNull { it.code.equals(raw, ignoreCase = true) } ?: PENDING
    }
}

@Keep
@IgnoreExtraProperties
data class CloudUserProfile(
    @DocumentId val id: String = "",
    val uid: String = "",
    val email: String = "",
    val displayName: String = "",
    val lawyerName: String = "",
    val barCouncilNo: String = "",
    val chamberId: String = "",
    val chamberName: String = "",
    val city: String = "",
    val phone: String = "",
    val website: String = "",
    val bio: String = "",
    val language: String = "en",
    val role: String = "OWNER",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toCreateMap(): Map<String, Any> = buildMap<String, Any?> {
        put("uid", uid)
        put("email", email)
        put("displayName", displayName)
        put("lawyerName", lawyerName)
        put("barCouncilNo", barCouncilNo)
        put("chamberId", chamberId)
        put("chamberName", chamberName)
        put("city", city)
        put("phone", phone)
        put("website", website)
        put("bio", bio)
        put("language", if (language == "ur") "ur" else "en")
        put("role", role.ifBlank { "OWNER" })
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }.filterValues { it != null }.mapValues { it.value!! }

    fun toUpdateMap(): Map<String, Any> = mapOf(
        "displayName" to displayName,
        "lawyerName" to lawyerName,
        "barCouncilNo" to barCouncilNo,
        "chamberId" to chamberId,
        "chamberName" to chamberName,
        "city" to city,
        "phone" to phone,
        "website" to website,
        "bio" to bio,
        "language" to (if (language == "ur") "ur" else "en"),
        "role" to role.ifBlank { "OWNER" },
        "updatedAt" to FieldValue.serverTimestamp(),
    )

    companion object {
        fun fromMap(id: String, data: Map<String, Any?>): CloudUserProfile = CloudUserProfile(
            id = id,
            uid = data["uid"] as? String ?: id,
            email = data["email"] as? String ?: "",
            displayName = data["displayName"] as? String ?: "",
            lawyerName = data["lawyerName"] as? String ?: "",
            barCouncilNo = data["barCouncilNo"] as? String ?: "",
            chamberId = data["chamberId"] as? String ?: "",
            chamberName = data["chamberName"] as? String ?: "",
            city = data["city"] as? String ?: "",
            phone = data["phone"] as? String ?: "",
            website = data["website"] as? String ?: "",
            bio = data["bio"] as? String ?: "",
            language = data["language"] as? String ?: "en",
            role = data["role"] as? String ?: "OWNER",
            createdAt = data["createdAt"] as? Timestamp,
            updatedAt = data["updatedAt"] as? Timestamp,
        )
    }
}

@Keep
@IgnoreExtraProperties
data class CloudSubscription(
    @DocumentId val id: String = "",
    val userId: String = "",
    val chamberId: String = "",
    val planCode: String = "FREE",
    val status: String = "ACTIVE",
    val seatLimit: Int = 1,
    val startsAtMillis: Long = 0L,
    val endsAtMillis: Long = 0L,
    val provider: String = "FREE_DEFAULT",
    val updatedBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    companion object {
        fun fromMap(id: String, data: Map<String, Any?>): CloudSubscription = CloudSubscription(
            id = id,
            userId = data["userId"] as? String ?: id,
            chamberId = data["chamberId"] as? String ?: "",
            planCode = data["planCode"] as? String ?: "FREE",
            status = data["status"] as? String ?: "ACTIVE",
            seatLimit = (data["seatLimit"] as? Number)?.toInt() ?: 1,
            startsAtMillis = (data["startsAtMillis"] as? Number)?.toLong() ?: 0L,
            endsAtMillis = (data["endsAtMillis"] as? Number)?.toLong() ?: 0L,
            provider = data["provider"] as? String ?: "FREE_DEFAULT",
            updatedBy = data["updatedBy"] as? String ?: "",
            createdAt = data["createdAt"] as? Timestamp,
            updatedAt = data["updatedAt"] as? Timestamp,
        )
    }
}

@Keep
@IgnoreExtraProperties
data class CloudPaymentRequest(
    @DocumentId val id: String = "",
    val userId: String = "",
    val userEmail: String = "",
    val userName: String = "",
    val chamberId: String = "",
    val planCode: String = "PRO_MONTHLY",
    val amountPkr: Int = 0,
    val method: String = "JAZZCASH",
    val referenceNo: String = "",
    val proofNote: String = "",
    val status: String = "PENDING",
    val reviewNote: String = "",
    val reviewedBy: String = "",
    val reviewedAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    companion object {
        fun fromMap(id: String, data: Map<String, Any?>): CloudPaymentRequest = CloudPaymentRequest(
            id = id,
            userId = data["userId"] as? String ?: "",
            userEmail = data["userEmail"] as? String ?: "",
            userName = data["userName"] as? String ?: "",
            chamberId = data["chamberId"] as? String ?: "",
            planCode = data["planCode"] as? String ?: "PRO_MONTHLY",
            amountPkr = (data["amountPkr"] as? Number)?.toInt() ?: 0,
            method = data["method"] as? String ?: "JAZZCASH",
            referenceNo = data["referenceNo"] as? String ?: "",
            proofNote = data["proofNote"] as? String ?: "",
            status = data["status"] as? String ?: "PENDING",
            reviewNote = data["reviewNote"] as? String ?: "",
            reviewedBy = data["reviewedBy"] as? String ?: "",
            reviewedAtMillis = (data["reviewedAtMillis"] as? Number)?.toLong() ?: 0L,
            createdAt = data["createdAt"] as? Timestamp,
            updatedAt = data["updatedAt"] as? Timestamp,
        )
    }
}

@Keep
@IgnoreExtraProperties
data class CloudCase(
    @DocumentId val id: String = "",
    val userId: String = "",
    val caseNo: String = "",
    val districtId: Int = 30,
    val districtName: String = "",
    val caseUuid: String = "",
    val titleEn: String = "",
    val titleUr: String = "",
    val status: String = "Pending",
    val category: String = "",
    val firNo: String = "",
    val firYear: String = "",
    val policeStation: String = "",
    val offence: String = "",
    val courtName: String = "",
    val judgeName: String = "",
    val stage: String = "",
    val nextDateIso: String = "",
    val verificationState: String = "NEEDS_VERIFICATION",
    val lastCheckedAtMillis: Long = 0L,
    val verifiedAtMillis: Long = 0L,
    val verifiedDateIso: String = "",
    val clientName: String = "",
    val clientPhone: String = "",
    val mySide: String = "",
    val notes: String = "",
    val feeNote: String = "",
    val tag: String = "",
    val archived: Boolean = false,
    val clientUpdatedAtMillis: Long = 0L,
    val deletedAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

data class CloudSyncSummary(
    val isSyncing: Boolean = false,
    val lastSyncAtMillis: Long = 0L,
    val pendingCount: Int = 0,
    val pushedCount: Int = 0,
    val pulledCount: Int = 0,
    val errorMessage: String? = null,
)

enum class ChamberRole(val code: String, val label: String) {
    OWNER("OWNER", "Owner"),
    ASSOCIATE("ASSOCIATE", "Associate"),
    CLERK("CLERK", "Clerk (Munshi)");

    companion object {
        fun fromCode(raw: String?): ChamberRole =
            entries.firstOrNull { it.code.equals(raw, ignoreCase = true) } ?: CLERK
    }
}

enum class ChamberInviteStatus(val code: String, val label: String) {
    OPEN("OPEN", "Active"),
    CLAIMED("CLAIMED", "Used"),
    REVOKED("REVOKED", "Revoked");

    companion object {
        fun fromCode(raw: String?): ChamberInviteStatus =
            entries.firstOrNull { it.code.equals(raw, ignoreCase = true) } ?: OPEN
    }
}

@Keep
@IgnoreExtraProperties
data class CloudChamber(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val name: String = "",
    val city: String = "",
    val seatLimit: Int = 5,
    val memberUids: List<String> = emptyList(),
    val lastJoinCode: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    companion object {
        fun fromMap(id: String, data: Map<String, Any?>): CloudChamber = CloudChamber(
            id = id,
            ownerUid = data["ownerUid"] as? String ?: "",
            name = data["name"] as? String ?: "Chamber",
            city = data["city"] as? String ?: "",
            seatLimit = (data["seatLimit"] as? Number)?.toInt() ?: 5,
            memberUids = (data["memberUids"] as? List<*>)?.filterIsInstance<String>().orEmpty(),
            lastJoinCode = data["lastJoinCode"] as? String ?: "",
            createdAt = data["createdAt"] as? Timestamp,
            updatedAt = data["updatedAt"] as? Timestamp,
        )
    }
}

@Keep
@IgnoreExtraProperties
data class CloudChamberMember(
    @DocumentId val id: String = "",
    val uid: String = "",
    val email: String = "",
    val displayName: String = "",
    val role: String = "CLERK",
    val status: String = "ACTIVE",
    val joinCode: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val parsedRole: ChamberRole get() = ChamberRole.fromCode(role)

    companion object {
        fun fromMap(id: String, data: Map<String, Any?>): CloudChamberMember = CloudChamberMember(
            id = id,
            uid = data["uid"] as? String ?: id,
            email = data["email"] as? String ?: "",
            displayName = data["displayName"] as? String ?: "",
            role = data["role"] as? String ?: "CLERK",
            status = data["status"] as? String ?: "ACTIVE",
            joinCode = data["joinCode"] as? String ?: "",
            createdAt = data["createdAt"] as? Timestamp,
            updatedAt = data["updatedAt"] as? Timestamp,
        )
    }
}

@Keep
@IgnoreExtraProperties
data class CloudChamberInvite(
    @DocumentId val id: String = "",
    val code: String = "",
    val chamberId: String = "",
    val chamberName: String = "",
    val ownerUid: String = "",
    val role: String = "CLERK",
    val inviteeEmail: String = "",
    val status: String = "OPEN",
    val claimedByUid: String = "",
    val expiresAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val parsedRole: ChamberRole get() = ChamberRole.fromCode(role)
    val parsedStatus: ChamberInviteStatus get() = ChamberInviteStatus.fromCode(status)
    fun isExpired(nowMillis: Long = System.currentTimeMillis()): Boolean =
        expiresAtMillis in 1..nowMillis

    companion object {
        fun fromMap(id: String, data: Map<String, Any?>): CloudChamberInvite = CloudChamberInvite(
            id = id,
            code = data["code"] as? String ?: id,
            chamberId = data["chamberId"] as? String ?: "",
            chamberName = data["chamberName"] as? String ?: "",
            ownerUid = data["ownerUid"] as? String ?: "",
            role = data["role"] as? String ?: "CLERK",
            inviteeEmail = data["inviteeEmail"] as? String ?: "",
            status = data["status"] as? String ?: "OPEN",
            claimedByUid = data["claimedByUid"] as? String ?: "",
            expiresAtMillis = (data["expiresAtMillis"] as? Number)?.toLong() ?: 0L,
            createdAt = data["createdAt"] as? Timestamp,
            updatedAt = data["updatedAt"] as? Timestamp,
        )
    }
}

