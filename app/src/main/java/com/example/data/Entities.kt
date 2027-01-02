package com.example.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "cases",
    indices = [
        Index(value = ["ownerUid", "districtId", "caseNo"], unique = true),
        Index(value = ["ownerUid"]),
    ],
)
data class CaseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val caseNo: String,
    val districtId: Int,
    val districtName: String,
    val uuid: String = "",
    val titleEn: String,
    val titleUr: String = "",
    val status: String = "Pending",
    val category: String = "",
    val firNo: String = "",
    val firYear: String = "",
    val policeStation: String = "",
    val offence: String = "",
    val institutionNo: String = "",
    val institutionDate: String? = null,
    val courtName: String = "",
    val judgeName: String = "",
    val stage: String = "",
    val nextDate: String? = null,
    val isDateAwaited: Boolean = false,
    val isManualOnly: Boolean = false,
    val lastCheckedAt: Long = 0L,
    val verifiedAt: Long = 0L,
    val verifiedDateIso: String = "",
    val syncNeedsVerification: Boolean = false,
    val changedFlag: Boolean = false,
    val changeMessage: String = "",
    val causeListSerialNo: Int? = null,
    val causeListDateIso: String? = null,
    // Lawyer-owned fields — NEVER overwritten by online refresh
    val clientName: String = "",
    val clientPhone: String = "",
    val mySide: String = "",
    val notes: String = "",
    val feeNote: String = "",
    val tag: String = "",
    val archived: Boolean = false,
    // Offline-first cloud sync metadata & strict per-user cache isolation
    val ownerUid: String = "",
    val remoteId: String = "",
    val updatedAt: Long = 0L,
    val deletedAt: Long? = null,
    val syncStatus: String = "PENDING", // PENDING | SYNCED | CONFLICT
)

@Entity(
    tableName = "hearings",
    foreignKeys = [
        ForeignKey(
            entity = CaseEntity::class,
            parentColumns = ["id"],
            childColumns = ["caseId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["caseId", "srNo", "date"], unique = true),
        Index(value = ["caseId"]),
    ],
)
data class HearingEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val caseId: Long,
    val srNo: Int,
    val date: String,
    val judgeName: String,
    val stage: String,
    val shortOrder: String = "",
    val remoteId: String = "",
    val updatedAt: Long = 0L,
    val syncStatus: String = "PENDING",
)

@Entity(
    tableName = "disposals",
    foreignKeys = [
        ForeignKey(
            entity = CaseEntity::class,
            parentColumns = ["id"],
            childColumns = ["caseId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class DisposalEntity(
    @PrimaryKey val caseId: Long,
    val decidedBy: String = "",
    val decisionDate: String? = null,
    val decisionType: String = "",
    val result: String = "",
    val shortOrder: String = "",
)

@Entity(
    tableName = "manual_dates",
    foreignKeys = [
        ForeignKey(
            entity = CaseEntity::class,
            parentColumns = ["id"],
            childColumns = ["caseId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["caseId"])],
)
data class ManualDateEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val caseId: Long,
    val date: String,
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "cache")
data class CacheEntity(
    @PrimaryKey val key: String,
    val json: String,
    val fetchedAt: Long,
)

@Entity(tableName = "settings")
data class SettingsEntity(
    @PrimaryKey val id: Int = 1,
    val language: String = "en", // "en" or "ur"
    val themeMode: String = "system", // "system", "light", or "dark"
    val lastDistrictId: Int = 30, // Rawalpindi default
    val eveningReminderEnabled: Boolean = true,
    val eveningReminderHour: Int = 19,
    val eveningReminderMinute: Int = 0,
    val morningReminderEnabled: Boolean = true,
    val morningReminderHour: Int = 7,
    val morningReminderMinute: Int = 0,
    val remind3DaysBefore: Boolean = false,
    val remind7DaysBefore: Boolean = false,
    val remind1HourBefore: Boolean = true,
    val hearingTimeHour: Int = 9,
    val lastBackupAt: Long = 0L,
    val notificationsPrompted: Boolean = false,
    // Lawyer branding for attractive shareable client cards & digital visiting card
    val lawyerName: String = "",
    val barLicenseNo: String = "",
    val chamberName: String = "",
    val lawyerPhone: String = "",
    val lawyerCity: String = "",
    val lawyerPhotoPath: String = "",
    val lawyerEmail: String = "",
    val lawyerWebsite: String = "",
    val lawyerBio: String = "",
    // Cloud sync & cached server entitlement fields (scoped to activeUserUid)
    val activeUserUid: String = "",
    val cloudSyncEnabled: Boolean = true,
    val lastCloudSyncAt: Long = 0L,
    val serverPlanCode: String = "FREE",
    val serverPlanExpiresAt: Long = 0L,
    val serverSeatLimit: Int = 1,
)

enum class DateConfidence {
    VERIFIED,
    SYNCED,
    NEEDS_VERIFICATION,
}

data class CaseWithDetails(
    val caseEntity: CaseEntity,
    val hearings: List<HearingEntity>,
    val disposal: DisposalEntity?,
    val manualDates: List<ManualDateEntity>,
) {
    val isSample: Boolean
        get() = caseEntity.tag.equals("Sample", ignoreCase = true) && caseEntity.uuid.isBlank()

    /** Earliest upcoming manual date if set */
    fun latestManualDate(): ManualDateEntity? = manualDates.maxByOrNull { it.date }

    /** Parsed Main/Sub category with Urdu labels */
    fun parsedCategory(): com.example.core.ParsedCategory =
        com.example.core.CourtTaxonomy.parseCategory(caseEntity.category)

    /** Effective next hearing date for Today/Calendar/Reminders (prefers online date, falls back to manual date) */
    fun effectiveNextDate(todayIso: String): String? {
        val online = caseEntity.nextDate
        if (!online.isNullOrBlank() && online >= todayIso) return online
        val manual = manualDates.filter { it.date >= todayIso }.minByOrNull { it.date }?.date
        return manual
    }

    /** True when lawyer recorded a manual date that differs from the online court portal date */
    fun hasDateConflict(todayIso: String): Boolean {
        val online = caseEntity.nextDate ?: return false
        val manual = manualDates.filter { it.date >= todayIso }.minByOrNull { it.date }?.date ?: return false
        return online != manual
    }

    /** Confidence state separating lawyer-verified dates from best-effort portal syncs */
    fun dateConfidence(todayIso: String): DateConfidence {
        val isDisposed = caseEntity.status.contains("disposed", true)
        val effDate = if (isDisposed) {
            disposal?.decisionDate ?: caseEntity.nextDate ?: "DISPOSED"
        } else {
            effectiveNextDate(todayIso)
        }
        val matchesVerified = caseEntity.verifiedAt > 0L &&
            !effDate.isNullOrBlank() &&
            caseEntity.verifiedDateIso == effDate
        if (matchesVerified) return DateConfidence.VERIFIED

        if (caseEntity.syncNeedsVerification ||
            hasDateConflict(todayIso) ||
            isSample ||
            caseEntity.uuid.isBlank() ||
            com.example.core.CourtDate.isOlderThanHours(caseEntity.lastCheckedAt, 24)
        ) {
            return DateConfidence.NEEDS_VERIFICATION
        }
        return DateConfidence.SYNCED
    }

    /** Timestamp corresponding to the active verification/sync badge */
    fun confidenceTimestamp(todayIso: String): Long {
        return when (dateConfidence(todayIso)) {
            DateConfidence.VERIFIED -> caseEntity.verifiedAt
            else -> caseEntity.lastCheckedAt
        }
    }
}
