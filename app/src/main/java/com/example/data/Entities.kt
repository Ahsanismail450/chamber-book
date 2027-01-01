package com.example.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "cases",
    indices = [
        Index(value = ["districtId", "caseNo"], unique = true),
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
    val lastBackupAt: Long = 0L,
    val notificationsPrompted: Boolean = false,
    // Lawyer branding for attractive shareable client cards
    val lawyerName: String = "",
    val barLicenseNo: String = "",
    val chamberName: String = "",
    val lawyerPhone: String = "",
    val lawyerCity: String = "",
)

data class CaseWithDetails(
    val caseEntity: CaseEntity,
    val hearings: List<HearingEntity>,
    val disposal: DisposalEntity?,
    val manualDates: List<ManualDateEntity>,
) {
    /** Earliest upcoming manual date if set */
    fun latestManualDate(): ManualDateEntity? = manualDates.maxByOrNull { it.date }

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
}
