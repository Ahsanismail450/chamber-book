package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface DiaryDao {
    @Query("SELECT * FROM cases WHERE ownerUid = :ownerUid AND archived = 0 ORDER BY CASE WHEN nextDate IS NULL THEN 1 ELSE 0 END, nextDate ASC, id DESC")
    fun observeActiveCasesForOwner(ownerUid: String): Flow<List<CaseEntity>>

    @Query("SELECT * FROM cases WHERE ownerUid = :ownerUid AND deletedAt IS NULL ORDER BY CASE WHEN nextDate IS NULL THEN 1 ELSE 0 END, nextDate ASC, id DESC")
    fun observeAllCasesForOwner(ownerUid: String): Flow<List<CaseEntity>>

    @Query("SELECT * FROM cases WHERE id = :caseId AND ownerUid = :ownerUid LIMIT 1")
    fun observeCaseByIdForOwner(caseId: Long, ownerUid: String): Flow<CaseEntity?>

    @Query("SELECT * FROM cases WHERE id = :caseId AND ownerUid = :ownerUid LIMIT 1")
    suspend fun getCaseByIdForOwner(caseId: Long, ownerUid: String): CaseEntity?

    @Query("SELECT * FROM cases WHERE ownerUid = :ownerUid AND districtId = :districtId AND caseNo = :caseNo LIMIT 1")
    suspend fun findCaseForOwner(ownerUid: String, districtId: Int, caseNo: String): CaseEntity?

    @Query("SELECT * FROM cases WHERE ownerUid = :ownerUid AND archived = 0 AND deletedAt IS NULL")
    suspend fun getActiveCasesSnapshotForOwner(ownerUid: String): List<CaseEntity>

    @Query("SELECT * FROM cases WHERE ownerUid = :ownerUid AND deletedAt IS NULL")
    suspend fun getAllCasesSnapshotForOwner(ownerUid: String): List<CaseEntity>

    @Query("SELECT * FROM cases WHERE ownerUid = :ownerUid AND syncStatus = 'SYNCED'")
    suspend fun getSyncedCasesForOwner(ownerUid: String): List<CaseEntity>

    @Query("SELECT * FROM cases WHERE ownerUid = :ownerUid AND syncStatus != 'SYNCED' AND NOT (tag = 'Sample' AND uuid = '')")
    suspend fun getPendingSyncCasesForOwner(ownerUid: String): List<CaseEntity>

    @Query("UPDATE cases SET ownerUid = :ownerUid, syncStatus = 'PENDING' WHERE ownerUid = ''")
    suspend fun claimLegacyUnownedCases(ownerUid: String)

    @Query("DELETE FROM cases WHERE ownerUid = :ownerUid AND syncStatus = 'SYNCED'")
    suspend fun purgeSyncedCacheForOwner(ownerUid: String)

    @Query("DELETE FROM cases WHERE ownerUid = :ownerUid AND remoteId = :remoteId AND syncStatus = 'SYNCED'")
    suspend fun deleteSyncedByRemoteId(ownerUid: String, remoteId: String)

    @Query("DELETE FROM cases WHERE ownerUid = :ownerUid AND tag = 'Sample' AND uuid = ''")
    suspend fun deleteSampleCasesForOwner(ownerUid: String)

    @Query("SELECT * FROM cases WHERE archived = 0 ORDER BY CASE WHEN nextDate IS NULL THEN 1 ELSE 0 END, nextDate ASC, id DESC")
    fun observeActiveCases(): Flow<List<CaseEntity>>

    @Query("SELECT * FROM cases ORDER BY CASE WHEN nextDate IS NULL THEN 1 ELSE 0 END, nextDate ASC, id DESC")
    fun observeAllCases(): Flow<List<CaseEntity>>

    @Query("SELECT * FROM cases WHERE id = :caseId LIMIT 1")
    fun observeCaseById(caseId: Long): Flow<CaseEntity?>

    @Query("SELECT * FROM cases WHERE id = :caseId LIMIT 1")
    suspend fun getCaseById(caseId: Long): CaseEntity?

    @Query("SELECT * FROM cases WHERE districtId = :districtId AND caseNo = :caseNo LIMIT 1")
    suspend fun findCase(districtId: Int, caseNo: String): CaseEntity?

    @Query("SELECT * FROM cases WHERE archived = 0")
    suspend fun getAllActiveCasesSnapshot(): List<CaseEntity>

    @Query("SELECT * FROM cases")
    suspend fun getAllCasesSnapshot(): List<CaseEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertCase(caseEntity: CaseEntity): Long

    @Update
    suspend fun updateCase(caseEntity: CaseEntity)

    @Query("DELETE FROM cases WHERE id = :caseId")
    suspend fun deleteCaseById(caseId: Long)

    @Query("DELETE FROM cases WHERE id = :caseId AND ownerUid = :ownerUid")
    suspend fun deleteCaseByIdForOwner(caseId: Long, ownerUid: String)

    @Query("UPDATE cases SET changedFlag = 0, changeMessage = '' WHERE id = :caseId")
    suspend fun clearChangedFlag(caseId: Long)

    @Query("UPDATE cases SET causeListSerialNo = :serialNo, causeListDateIso = :dateIso WHERE id = :caseId")
    suspend fun updateCauseListSerial(caseId: Long, serialNo: Int, dateIso: String)

    @Query("UPDATE cases SET verifiedAt = :verifiedAt, verifiedDateIso = :verifiedDateIso, syncNeedsVerification = 0 WHERE id = :caseId")
    suspend fun markDateVerified(caseId: Long, verifiedAt: Long, verifiedDateIso: String)

    @Query("UPDATE cases SET syncNeedsVerification = :needsVerification WHERE id = :caseId")
    suspend fun setSyncNeedsVerification(caseId: Long, needsVerification: Boolean)

    @Query("DELETE FROM cases WHERE tag = 'Sample' AND uuid = ''")
    suspend fun deleteSampleCases()

    @Query("SELECT * FROM cases WHERE syncStatus != 'SYNCED' AND NOT (tag = 'Sample' AND uuid = '')")
    suspend fun getPendingSyncCases(): List<CaseEntity>

    @Query("UPDATE cases SET remoteId = :remoteId, syncStatus = 'SYNCED', updatedAt = :updatedAt WHERE id = :caseId AND ownerUid = :ownerUid")
    suspend fun markCaseSynced(caseId: Long, ownerUid: String, remoteId: String, updatedAt: Long)

    @Query("SELECT * FROM hearings WHERE caseId = :caseId ORDER BY date DESC, srNo DESC")
    suspend fun getHearingsForCaseSnapshot(caseId: Long): List<HearingEntity>

    // Hearings
    @Query("SELECT * FROM hearings WHERE caseId = :caseId ORDER BY date DESC, srNo DESC")
    fun observeHearingsForCase(caseId: Long): Flow<List<HearingEntity>>

    @Query("SELECT * FROM hearings")
    fun observeAllHearings(): Flow<List<HearingEntity>>

    @Query("SELECT * FROM hearings")
    suspend fun getAllHearingsSnapshot(): List<HearingEntity>

    @Query("DELETE FROM hearings WHERE caseId = :caseId")
    suspend fun deleteHearingsForCase(caseId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHearings(hearings: List<HearingEntity>)

    // Disposals
    @Query("SELECT * FROM disposals WHERE caseId = :caseId LIMIT 1")
    fun observeDisposalForCase(caseId: Long): Flow<DisposalEntity?>

    @Query("SELECT * FROM disposals")
    fun observeAllDisposals(): Flow<List<DisposalEntity>>

    @Query("SELECT * FROM disposals")
    suspend fun getAllDisposalsSnapshot(): List<DisposalEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDisposal(disposal: DisposalEntity)

    @Query("DELETE FROM disposals WHERE caseId = :caseId")
    suspend fun deleteDisposalForCase(caseId: Long)

    // Manual dates
    @Query("SELECT * FROM manual_dates WHERE caseId = :caseId ORDER BY date DESC")
    fun observeManualDatesForCase(caseId: Long): Flow<List<ManualDateEntity>>

    @Query("SELECT * FROM manual_dates ORDER BY date ASC")
    fun observeAllManualDates(): Flow<List<ManualDateEntity>>

    @Query("SELECT * FROM manual_dates")
    suspend fun getAllManualDatesSnapshot(): List<ManualDateEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertManualDate(manualDate: ManualDateEntity): Long

    @Query("DELETE FROM manual_dates WHERE id = :id")
    suspend fun deleteManualDateById(id: Long)

    @Query("DELETE FROM manual_dates WHERE caseId = :caseId")
    suspend fun deleteManualDatesForCase(caseId: Long)

    // Cache
    @Query("SELECT * FROM cache WHERE `key` = :key LIMIT 1")
    suspend fun getCache(key: String): CacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCache(entry: CacheEntity)

    // Settings
    @Query("SELECT * FROM settings WHERE id = 1 LIMIT 1")
    fun observeSettings(): Flow<SettingsEntity?>

    @Query("SELECT * FROM settings WHERE id = 1 LIMIT 1")
    suspend fun getSettings(): SettingsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSettings(settings: SettingsEntity)

    @Transaction
    suspend fun replaceCaseRecordsAtomically(
        updatedCase: CaseEntity,
        hearings: List<HearingEntity>,
        disposal: DisposalEntity?,
    ) {
        updateCase(updatedCase)
        deleteHearingsForCase(updatedCase.id)
        if (hearings.isNotEmpty()) insertHearings(hearings)
        if (disposal != null) {
            upsertDisposal(disposal)
        } else {
            deleteDisposalForCase(updatedCase.id)
        }
    }

    @Transaction
    suspend fun insertCaseWithRecords(
        caseEntity: CaseEntity,
        hearings: List<HearingEntity>,
        disposal: DisposalEntity?,
    ): Long {
        val newId = insertCase(caseEntity)
        if (hearings.isNotEmpty()) {
            insertHearings(hearings.map { it.copy(caseId = newId) })
        }
        if (disposal != null) {
            upsertDisposal(disposal.copy(caseId = newId))
        }
        return newId
    }

    @Transaction
    suspend fun restoreBackupAtomically(
        cases: List<CaseEntity>,
        hearings: List<HearingEntity>,
        disposals: List<DisposalEntity>,
        manualDates: List<ManualDateEntity>,
        settings: SettingsEntity?,
    ) {
        cases.forEach { incoming ->
            val existing = findCase(incoming.districtId, incoming.caseNo)
            val targetId = if (existing != null) {
                updateCase(incoming.copy(id = existing.id))
                existing.id
            } else {
                insertCase(incoming.copy(id = 0L))
            }

            deleteHearingsForCase(targetId)
            val matchingHearings = hearings.filter { it.caseId == incoming.id }.map { it.copy(id = 0L, caseId = targetId) }
            if (matchingHearings.isNotEmpty()) insertHearings(matchingHearings)

            val matchingDisposal = disposals.firstOrNull { it.caseId == incoming.id }
            if (matchingDisposal != null) upsertDisposal(matchingDisposal.copy(caseId = targetId))

            deleteManualDatesForCase(targetId)
            val matchingManual = manualDates.filter { it.caseId == incoming.id }.map { it.copy(id = 0L, caseId = targetId) }
            matchingManual.forEach { insertManualDate(it) }
        }
        if (settings != null) {
            upsertSettings(settings.copy(id = 1))
        }
    }
}
