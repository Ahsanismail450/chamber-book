package com.example.data

import com.example.core.CourtDate
import com.example.core.PunjabDistricts
import com.example.network.CaseDetailData
import com.example.network.CauseListData
import com.example.network.DistrictOption
import com.example.network.DsjApiClient
import com.example.network.HomePageData
import com.example.network.JudgeOption
import com.example.network.NetworkErrorType
import com.example.network.NetworkResult
import com.example.network.PoliceStationOption
import com.example.network.SearchResultRow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

class DiaryRepository(
    private val dao: DiaryDao,
    private val api: DsjApiClient,
) {
    @Volatile
    private var memoryDistricts: List<DistrictOption>? = null
    private val memoryStations = ConcurrentHashMap<Int, Pair<Long, List<PoliceStationOption>>>()
    private val memoryJudges = ConcurrentHashMap<Int, Pair<Long, List<JudgeOption>>>()
    val allCasesWithDetails: Flow<List<CaseWithDetails>> = combine(
        dao.observeAllCases(),
        dao.observeAllHearings(),
        dao.observeAllDisposals(),
        dao.observeAllManualDates(),
    ) { cases, hearings, disposals, manualDates ->
        val hearingsByCase = hearings.groupBy { it.caseId }
        val disposalsByCase = disposals.associateBy { it.caseId }
        val manualByCase = manualDates.groupBy { it.caseId }
        cases.map { caseEntity ->
            CaseWithDetails(
                caseEntity = caseEntity,
                hearings = hearingsByCase[caseEntity.id].orEmpty().sortedWith(compareByDescending<HearingEntity> { it.date }.thenByDescending { it.srNo }),
                disposal = disposalsByCase[caseEntity.id],
                manualDates = manualByCase[caseEntity.id].orEmpty().sortedByDescending { it.date },
            )
        }
    }

    val settingsFlow: Flow<SettingsEntity> = dao.observeSettings().map { it ?: SettingsEntity() }

    fun observeCaseWithDetails(caseId: Long): Flow<CaseWithDetails?> = combine(
        dao.observeCaseById(caseId),
        dao.observeHearingsForCase(caseId),
        dao.observeDisposalForCase(caseId),
        dao.observeManualDatesForCase(caseId),
    ) { caseEntity, hearings, disposal, manualDates ->
        caseEntity?.let {
            CaseWithDetails(
                caseEntity = it,
                hearings = hearings,
                disposal = disposal,
                manualDates = manualDates,
            )
        }
    }

    suspend fun getSettings(): SettingsEntity = dao.getSettings() ?: SettingsEntity()

    suspend fun updateSettings(transform: (SettingsEntity) -> SettingsEntity) {
        val current = getSettings()
        dao.upsertSettings(transform(current).copy(id = 1))
    }

    fun hasActiveSession(): Boolean = api.hasActiveSession()

    fun activeCookieCount(): Int = api.activeCookieCount()

    suspend fun loadHomeAndCaptcha(freshSession: Boolean = false): NetworkResult<HomePageData> {
        val result = api.fetchHome(freshSession = freshSession)
        if (result is NetworkResult.Success && result.data.districts.isNotEmpty()) {
            cacheDistricts(result.data.districts)
        }
        return result
    }

    suspend fun getCachedDistricts(): List<DistrictOption> {
        memoryDistricts?.let { if (it.isNotEmpty()) return it }
        val cached = dao.getCache("districts") ?: return PunjabDistricts.defaultList.also {
            memoryDistricts = it
        }
        return runCatching {
            val arr = JSONArray(cached.json)
            (0 until arr.length()).mapNotNull { i ->
                val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                DistrictOption(obj.getInt("id"), obj.getString("name"))
            }.ifEmpty { PunjabDistricts.defaultList }
        }.getOrDefault(PunjabDistricts.defaultList).also {
            memoryDistricts = it
        }
    }

    suspend fun getPoliceStations(districtId: Int, forceRefresh: Boolean = false): List<PoliceStationOption> {
        val now = System.currentTimeMillis()
        if (!forceRefresh) {
            memoryStations[districtId]?.let { (fetchedAt, list) ->
                if (list.isNotEmpty() && (now - fetchedAt) < SEVEN_DAYS_MS) return list
            }
        }
        val key = "stations_$districtId"
        val cached = dao.getCache(key)
        val isFresh = cached != null && (now - cached.fetchedAt) < SEVEN_DAYS_MS
        if (!forceRefresh && isFresh) {
            parseStationsCache(cached.json)?.let {
                if (it.isNotEmpty()) {
                    memoryStations[districtId] = cached.fetchedAt to it
                    return it
                }
            }
        }
        val net = api.fetchPoliceStations(districtId)
        if (net is NetworkResult.Success && net.data.isNotEmpty()) {
            val arr = JSONArray()
            net.data.forEach {
                arr.put(JSONObject().put("id", it.id).put("name", it.nameEng))
            }
            dao.upsertCache(CacheEntity(key, arr.toString(), now))
            memoryStations[districtId] = now to net.data
            return net.data
        }
        return cached?.let { parseStationsCache(it.json) }?.also {
            if (it.isNotEmpty()) memoryStations[districtId] = cached.fetchedAt to it
        }.orEmpty()
    }

    suspend fun getJudges(districtId: Int, forceRefresh: Boolean = false): List<JudgeOption> {
        val now = System.currentTimeMillis()
        if (!forceRefresh) {
            memoryJudges[districtId]?.let { (fetchedAt, list) ->
                if (list.isNotEmpty() && (now - fetchedAt) < SEVEN_DAYS_MS) return list
            }
        }
        val key = "judges_$districtId"
        val cached = dao.getCache(key)
        val isFresh = cached != null && (now - cached.fetchedAt) < SEVEN_DAYS_MS
        if (!forceRefresh && isFresh) {
            parseJudgesCache(cached.json)?.let {
                if (it.isNotEmpty()) {
                    memoryJudges[districtId] = cached.fetchedAt to it
                    return it
                }
            }
        }
        val net = api.fetchJudges(districtId)
        if (net is NetworkResult.Success && net.data.isNotEmpty()) {
            val arr = JSONArray()
            net.data.forEach {
                arr.put(JSONObject().put("courtId", it.courtId).put("name", it.nameEng))
            }
            dao.upsertCache(CacheEntity(key, arr.toString(), now))
            memoryJudges[districtId] = now to net.data
            return net.data
        }
        return cached?.let { parseJudgesCache(it.json) }?.also {
            if (it.isNotEmpty()) memoryJudges[districtId] = cached.fetchedAt to it
        }.orEmpty()
    }

    suspend fun searchOnline(
        districtId: Int,
        caseNo: String = "",
        firNo: String = "",
        firYear: String = "",
        policeStationId: String = "",
        captchaAnswer: String,
    ): NetworkResult<List<SearchResultRow>> {
        return api.searchCases(
            districtId = districtId,
            caseNo = caseNo,
            firNo = firNo,
            firYear = firYear,
            policeStationId = policeStationId,
            captchaAnswer = captchaAnswer,
        )
    }

    suspend fun saveFromOnlineDetail(
        districtId: Int,
        districtName: String,
        uuid: String,
        searchFallbackTitle: String = "",
        clientName: String = "",
        clientPhone: String = "",
        mySide: String = "",
    ): NetworkResult<Long> {
        val detailResult = api.fetchCaseDetail(uuid = uuid)
        return when (detailResult) {
            is NetworkResult.Error -> detailResult
            is NetworkResult.Success -> {
                val detail = detailResult.data
                val existing = dao.findCase(districtId, detail.caseNo)
                val now = System.currentTimeMillis()
                val entity = if (existing != null) {
                    mergeDetailPreservingLawyerFields(existing, detail, uuid, now)
                } else {
                    CaseEntity(
                        caseNo = detail.caseNo,
                        districtId = districtId,
                        districtName = districtName,
                        uuid = uuid,
                        titleEn = detail.titleEn.ifEmpty { searchFallbackTitle },
                        titleUr = detail.titleUr,
                        status = detail.status,
                        category = detail.category,
                        firNo = detail.firNo,
                        firYear = detail.firYear,
                        policeStation = detail.policeStation,
                        offence = detail.offence,
                        institutionNo = detail.institutionNo,
                        institutionDate = detail.institutionDateIso,
                        courtName = extractCourtLabel(detail.currentJudgeName),
                        judgeName = detail.currentJudgeName,
                        stage = detail.currentStage,
                        nextDate = detail.nextDateIso,
                        isDateAwaited = detail.isDateAwaited,
                        isManualOnly = false,
                        lastCheckedAt = now,
                        clientName = clientName.trim(),
                        clientPhone = clientPhone.trim(),
                        mySide = mySide.trim(),
                    )
                }
                val hearings = detail.hearings.map {
                    HearingEntity(
                        caseId = existing?.id ?: 0L,
                        srNo = it.srNo,
                        date = it.dateIso,
                        judgeName = it.judgeName,
                        stage = it.stage,
                        shortOrder = it.shortOrder,
                    )
                }
                val disposal = detail.disposal?.let {
                    DisposalEntity(
                        caseId = existing?.id ?: 0L,
                        decidedBy = it.decidedBy,
                        decisionDate = it.decisionDateIso,
                        decisionType = it.decisionType,
                        result = it.result,
                        shortOrder = it.shortOrder,
                    )
                }
                val id = if (existing != null) {
                    dao.replaceCaseRecordsAtomically(entity, hearings, disposal)
                    existing.id
                } else {
                    dao.insertCaseWithRecords(entity, hearings, disposal)
                }
                updateSettings { it.copy(lastDistrictId = districtId) }
                NetworkResult.Success(id)
            }
        }
    }

    suspend fun addManualCase(
        districtId: Int,
        districtName: String,
        caseNo: String,
        titleEn: String,
        titleUr: String,
        judgeName: String,
        stage: String,
        nextDateIso: String?,
        firNo: String,
        firYear: String,
        policeStation: String,
        offence: String,
        category: String,
        clientName: String,
        clientPhone: String,
        mySide: String,
        notes: String,
    ): Long {
        val cleanNo = caseNo.trim().ifEmpty { "MANUAL-${System.currentTimeMillis() % 100000}" }
        val existing = dao.findCase(districtId, cleanNo)
        val now = System.currentTimeMillis()
        val entity = CaseEntity(
            id = existing?.id ?: 0L,
            caseNo = cleanNo,
            districtId = districtId,
            districtName = districtName,
            uuid = existing?.uuid.orEmpty(),
            titleEn = titleEn.trim(),
            titleUr = titleUr.trim(),
            status = "Pending",
            category = category.trim(),
            firNo = firNo.trim(),
            firYear = firYear.trim(),
            policeStation = policeStation.trim(),
            offence = offence.trim(),
            courtName = extractCourtLabel(judgeName.trim()),
            judgeName = judgeName.trim(),
            stage = stage.trim().ifEmpty { "Hearing" },
            nextDate = nextDateIso,
            isDateAwaited = nextDateIso == null,
            isManualOnly = existing?.uuid.isNullOrBlank(),
            lastCheckedAt = now,
            clientName = clientName.trim(),
            clientPhone = clientPhone.trim(),
            mySide = mySide.trim(),
            notes = notes.trim(),
        )
        val hearings = if (!nextDateIso.isNullOrBlank()) {
            listOf(
                HearingEntity(
                    caseId = existing?.id ?: 0L,
                    srNo = 1,
                    date = nextDateIso,
                    judgeName = entity.judgeName,
                    stage = entity.stage,
                    shortOrder = "Added from court diary",
                ),
            )
        } else emptyList()
        val id = if (existing != null) {
            dao.replaceCaseRecordsAtomically(entity, hearings, existing.let { null })
            existing.id
        } else {
            dao.insertCaseWithRecords(entity, hearings, null)
        }
        updateSettings { it.copy(lastDistrictId = districtId) }
        return id
    }

    /**
     * Refresh a single saved case by UUID.
     * On failure: NEVER modifies or deletes saved data!
     */
    suspend fun refreshCase(caseId: Long): NetworkResult<CaseEntity> {
        val existing = dao.getCaseById(caseId)
            ?: return NetworkResult.Error(NetworkErrorType.PARSE_FAILED, "Case not found locally.")
        if (existing.uuid.isBlank()) {
            return NetworkResult.Error(
                NetworkErrorType.PARSE_FAILED,
                "Manual diary entry has no online court ID yet. Use Find Online to link it.",
            )
        }

        val result = api.fetchCaseDetail(
            uuid = existing.uuid,
            expectedCaseNo = existing.caseNo,
        )
        return when (result) {
            is NetworkResult.Error -> {
                dao.setSyncNeedsVerification(existing.id, true)
                result
            }
            is NetworkResult.Success -> {
                val detail = result.data
                val updated = mergeDetailPreservingLawyerFields(
                    existing = existing,
                    detail = detail,
                    uuid = existing.uuid,
                    checkedAt = System.currentTimeMillis(),
                )
                val hearings = detail.hearings.map {
                    HearingEntity(
                        caseId = existing.id,
                        srNo = it.srNo,
                        date = it.dateIso,
                        judgeName = it.judgeName,
                        stage = it.stage,
                        shortOrder = it.shortOrder,
                    )
                }
                val disposal = detail.disposal?.let {
                    DisposalEntity(
                        caseId = existing.id,
                        decidedBy = it.decidedBy,
                        decisionDate = it.decisionDateIso,
                        decisionType = it.decisionType,
                        result = it.result,
                        shortOrder = it.shortOrder,
                    )
                }
                dao.replaceCaseRecordsAtomically(updated, hearings, disposal)
                NetworkResult.Success(updated)
            }
        }
    }

    suspend fun lookupCauseListSerials(
        courtId: Int,
        dateIso: String,
        districtId: Int,
        captchaAnswer: String,
    ): NetworkResult<Int> {
        val net = api.fetchCauseList(courtId, dateIso, districtId, captchaAnswer)
        return when (net) {
            is NetworkResult.Error -> net
            is NetworkResult.Success -> {
                val causeList: CauseListData = net.data
                val activeCases = dao.getAllActiveCasesSnapshot()
                val byCaseNo = activeCases.associateBy { it.caseNo.trim() }
                var matchedCount = 0
                // Rule: keep ONLY rows matching saved case numbers; discard the rest!
                for (row in causeList.rows) {
                    val saved = byCaseNo[row.caseNo.trim()] ?: continue
                    if (row.serialNo > 0) {
                        dao.updateCauseListSerial(
                            caseId = saved.id,
                            serialNo = row.serialNo,
                            dateIso = causeList.dateIso ?: dateIso,
                        )
                        matchedCount++
                    }
                }
                NetworkResult.Success(matchedCount)
            }
        }
    }

    suspend fun fetchCauseListData(
        courtId: Int,
        dateIso: String,
        districtId: Int,
        captchaAnswer: String,
    ): NetworkResult<CauseListData> {
        return api.fetchCauseList(courtId, dateIso, districtId, captchaAnswer)
    }

    suspend fun updateLawyerFields(
        caseId: Long,
        clientName: String,
        clientPhone: String,
        mySide: String,
        notes: String,
        feeNote: String,
        tag: String,
        archived: Boolean,
    ) {
        val current = dao.getCaseById(caseId) ?: return
        dao.updateCase(
            current.copy(
                clientName = clientName.trim(),
                clientPhone = clientPhone.trim(),
                mySide = mySide.trim(),
                notes = notes.trim(),
                feeNote = feeNote.trim(),
                tag = tag.trim(),
                archived = archived,
                updatedAt = System.currentTimeMillis(),
                syncStatus = "PENDING",
            ),
        )
    }

    suspend fun clearChangedFlag(caseId: Long) = dao.clearChangedFlag(caseId)

    suspend fun markCaseDateVerified(caseId: Long, effectiveDateIso: String) {
        val now = System.currentTimeMillis()
        dao.markDateVerified(
            caseId = caseId,
            verifiedAt = now,
            verifiedDateIso = effectiveDateIso,
        )
        val current = dao.getCaseById(caseId)
        if (current != null) {
            dao.updateCase(current.copy(updatedAt = now, syncStatus = "PENDING"))
        }
    }

    suspend fun getPendingSyncCases(): List<CaseEntity> = dao.getPendingSyncCases()

    suspend fun getHearingsForCaseSnapshot(caseId: Long): List<HearingEntity> =
        dao.getHearingsForCaseSnapshot(caseId)

    suspend fun markCaseSynced(caseId: Long, remoteId: String, updatedAt: Long) {
        dao.markCaseSynced(caseId, remoteId, updatedAt)
    }

    suspend fun upsertFromCloudPull(incoming: CaseEntity, incomingHearings: List<HearingEntity>) {
        val existing = dao.findCase(incoming.districtId, incoming.caseNo)
        if (existing != null) {
            if (existing.syncStatus == "PENDING" && existing.updatedAt > incoming.updatedAt) {
                return
            }
            val merged = incoming.copy(
                id = existing.id,
                syncStatus = "SYNCED",
                clientName = incoming.clientName.ifBlank { existing.clientName },
                clientPhone = incoming.clientPhone.ifBlank { existing.clientPhone },
                mySide = incoming.mySide.ifBlank { existing.mySide },
                notes = incoming.notes.ifBlank { existing.notes },
                feeNote = incoming.feeNote.ifBlank { existing.feeNote },
                tag = incoming.tag.ifBlank { existing.tag },
            )
            dao.updateCase(merged)
            if (incomingHearings.isNotEmpty()) {
                dao.deleteHearingsForCase(existing.id)
                dao.insertHearings(incomingHearings.map { it.copy(id = 0L, caseId = existing.id, syncStatus = "SYNCED") })
            }
        } else {
            val newId = dao.insertCase(incoming.copy(id = 0L, syncStatus = "SYNCED"))
            if (incomingHearings.isNotEmpty()) {
                dao.insertHearings(incomingHearings.map { it.copy(id = 0L, caseId = newId, syncStatus = "SYNCED") })
            }
        }
    }

    suspend fun clearSampleCases() = dao.deleteSampleCases()

    /**
     * Seeds 3 realistic sample cases (Criminal/FIR, Civil, Family) tagged as "Sample"
     * with empty uuid so background auto-sync never hits the judiciary portal for them.
     */
    suspend fun seedSampleCases(): Int {
        val today = CourtDate.todayIso()
        val now = System.currentTimeMillis()
        var inserted = 0

        // 1. Criminal / FIR — Narcotics Cases (S) with multi-court transfer history
        val crimNo = "299453326"
        if (dao.findCase(30, crimNo) == null) {
            val d1 = CourtDate.addDays(today, 2)
            val hPrev = CourtDate.addDays(today, -14)
            val hOld = CourtDate.addDays(today, -36)
            val criminalCase = CaseEntity(
                caseNo = crimNo,
                districtId = 30,
                districtName = "Rawalpindi",
                uuid = "",
                titleEn = "State VS Muhammad Ahtisham",
                titleUr = "سرکار بنام محمد احتشام",
                status = "Pending",
                category = "Narcotics Cases (S)",
                firNo = "968",
                firYear = "2026",
                policeStation = "Gujar Khan",
                offence = "9(1)3C CNSA",
                institutionNo = "0",
                institutionDate = CourtDate.addDays(today, -45),
                courtName = "Additional District & Sessions Judge, Gujjar Khan",
                judgeName = "Ms. Raheela Umar, Additional District & Sessions Judge, Gujjar Khan, Rawalpindi",
                stage = "Framing of Charge",
                nextDate = d1,
                isManualOnly = true,
                lastCheckedAt = now,
                clientName = "Muhammad Ahtisham",
                mySide = "Defence",
                notes = "Sample criminal/FIR case demonstrating CNSA offence search, Urdu stage, and multi-court transfer timeline.",
                tag = "Sample",
            )
            val crimHearings = listOf(
                HearingEntity(
                    caseId = 0L,
                    srNo = 7,
                    date = d1,
                    judgeName = "Ms. Raheela Umar, Additional District & Sessions Judge, Gujjar Khan, Rawalpindi",
                    stage = "Framing of Charge",
                    shortOrder = "",
                ),
                HearingEntity(
                    caseId = 0L,
                    srNo = 6,
                    date = hPrev,
                    judgeName = "Ms. Raheela Umar, Additional District & Sessions Judge, Gujjar Khan, Rawalpindi",
                    stage = "Further Proceedings & Appropriate Order",
                    shortOrder = "Copies delivered; adjourned for framing of charge.",
                ),
                HearingEntity(
                    caseId = 0L,
                    srNo = 5,
                    date = hOld,
                    judgeName = "Syed Asghar Ali, District & Sessions Judge, Rawalpindi",
                    stage = "Entrustment / Transfer",
                    shortOrder = "Transferred to Addl. Sessions Judge, Gujjar Khan.",
                ),
            )
            dao.insertCaseWithRecords(criminalCase, crimHearings, null)
            inserted++
        }

        // 2. Civil — Regular Civil Suit / Suit for Declaration (empty FIR hidden + prior disposal card)
        val civilNo = "277011426"
        if (dao.findCase(30, civilNo) == null) {
            val d2 = CourtDate.addDays(today, 5)
            val civilPrev1 = CourtDate.addDays(today, -16)
            val civilPrev2 = CourtDate.addDays(today, -32)
            val civilCase = CaseEntity(
                caseNo = civilNo,
                districtId = 30,
                districtName = "Rawalpindi",
                uuid = "",
                titleEn = "Mian Shah Faraz & Sons VS Pakistan Engineering Council etc",
                titleUr = "میاں شاہ فراز اینڈ سنز بنام پاکستان انجینئرنگ کونسل وغیرہ",
                status = "Pending",
                category = "Regular Civil Suit/Suit for Declaration",
                institutionNo = "733",
                institutionDate = CourtDate.addDays(today, -60),
                courtName = "District & Sessions Judge, Rawalpindi",
                judgeName = "Syed Asghar Ali, District & Sessions Judge, Rawalpindi",
                stage = "Notice",
                nextDate = d2,
                isManualOnly = true,
                lastCheckedAt = now,
                clientName = "Mian Shah Faraz",
                mySide = "Petitioner",
                notes = "Sample civil case showing clean metadata (empty FIR rows hidden) and prior interim disposal note.",
                tag = "Sample",
            )
            val civilHearings = listOf(
                HearingEntity(
                    caseId = 0L,
                    srNo = 4,
                    date = d2,
                    judgeName = "Syed Asghar Ali, District & Sessions Judge, Rawalpindi",
                    stage = "Notice",
                    shortOrder = "",
                ),
                HearingEntity(
                    caseId = 0L,
                    srNo = 3,
                    date = civilPrev1,
                    judgeName = "Syed Asghar Ali, District & Sessions Judge, Rawalpindi",
                    stage = "Notice",
                    shortOrder = "Fresh notice issued to respondent No. 2.",
                ),
                HearingEntity(
                    caseId = 0L,
                    srNo = 2,
                    date = civilPrev2,
                    judgeName = "Syed Asghar Ali, District & Sessions Judge, Rawalpindi",
                    stage = "Comments/Report",
                    shortOrder = "Reply sought from department.",
                ),
            )
            val priorDisposal = DisposalEntity(
                caseId = 0L,
                decidedBy = "Civil Judge Class-I, Rawalpindi",
                decisionDate = CourtDate.addDays(today, -90),
                decisionType = "Dismissed",
                result = "Appeal Pending",
                shortOrder = "Prior stay application declined; main suit pending.",
            )
            dao.insertCaseWithRecords(civilCase, civilHearings, priorDisposal)
            inserted++
        }

        // 3. Family — Civil Appeal / Family Appeal (Argument / Notice stages)
        val famNo = "257830426"
        if (dao.findCase(30, famNo) == null) {
            val d3 = CourtDate.addDays(today, 9)
            val famPrev = CourtDate.addDays(today, -15)
            val familyCase = CaseEntity(
                caseNo = famNo,
                districtId = 30,
                districtName = "Rawalpindi",
                uuid = "",
                titleEn = "Amna Bibi VS Babar Naseem",
                titleUr = "آمنہ بی بی بنام بابر نسیم",
                status = "Pending",
                category = "Civil Appeal/Family Appeal",
                institutionNo = "1",
                institutionDate = CourtDate.addDays(today, -75),
                courtName = "District & Sessions Judge, Rawalpindi",
                judgeName = "Syed Asghar Ali, District & Sessions Judge, Rawalpindi",
                stage = "Argument",
                nextDate = d3,
                isManualOnly = true,
                lastCheckedAt = now,
                verifiedAt = now,
                verifiedDateIso = d3,
                clientName = "Amna Bibi",
                mySide = "Appellant",
                notes = "Sample family appeal demonstrating Verified Date badge vs Needs check badge.",
                tag = "Sample",
            )
            val famHearings = listOf(
                HearingEntity(
                    caseId = 0L,
                    srNo = 4,
                    date = d3,
                    judgeName = "Syed Asghar Ali, District & Sessions Judge, Rawalpindi",
                    stage = "Argument",
                    shortOrder = "",
                ),
                HearingEntity(
                    caseId = 0L,
                    srNo = 3,
                    date = famPrev,
                    judgeName = "Syed Asghar Ali, District & Sessions Judge, Rawalpindi",
                    stage = "Notice",
                    shortOrder = "Record summoned for final arguments.",
                ),
            )
            dao.insertCaseWithRecords(familyCase, famHearings, null)
            inserted++
        }

        return inserted
    }

    suspend fun deleteCase(caseId: Long) = dao.deleteCaseById(caseId)

    suspend fun addManualDate(caseId: Long, dateIso: String, note: String) {
        dao.insertManualDate(ManualDateEntity(caseId = caseId, date = dateIso, note = note.trim()))
    }

    suspend fun deleteManualDate(id: Long) = dao.deleteManualDateById(id)

    suspend fun getAllActiveCasesSnapshot(): List<CaseEntity> = dao.getAllActiveCasesSnapshot()

    suspend fun getBackupSnapshot(): BackupSnapshot {
        return BackupSnapshot(
            cases = dao.getAllCasesSnapshot(),
            hearings = dao.getAllHearingsSnapshot(),
            disposals = dao.getAllDisposalsSnapshot(),
            manualDates = dao.getAllManualDatesSnapshot(),
            settings = getSettings(),
        )
    }

    suspend fun restoreBackup(snapshot: BackupSnapshot) {
        dao.restoreBackupAtomically(
            cases = snapshot.cases,
            hearings = snapshot.hearings,
            disposals = snapshot.disposals,
            manualDates = snapshot.manualDates,
            settings = snapshot.settings,
        )
    }

    internal fun mergeDetailPreservingLawyerFields(
        existing: CaseEntity,
        detail: CaseDetailData,
        uuid: String,
        checkedAt: Long,
    ): CaseEntity {
        val changes = mutableListOf<String>()
        if (existing.nextDate != null && detail.nextDateIso != null && existing.nextDate != detail.nextDateIso) {
            changes.add("Date changed ${CourtDate.formatDayMonth(existing.nextDate)} → ${CourtDate.formatDayMonth(detail.nextDateIso)}")
        } else if (existing.nextDate == null && detail.nextDateIso != null) {
            changes.add("New date: ${CourtDate.formatDayMonth(detail.nextDateIso)}")
        }
        if (existing.judgeName.isNotBlank() && detail.currentJudgeName.isNotBlank() && existing.judgeName != detail.currentJudgeName) {
            changes.add("Judge changed")
        }
        if (!existing.status.equals("Disposed-Off", true) && detail.status.equals("Disposed-Off", true)) {
            val type = detail.disposal?.decisionType?.ifEmpty { "Disposed" } ?: "Disposed"
            changes.add("Case decided: $type")
        }
        val changeMessage = changes.joinToString(" · ")
        val hasChanged = changeMessage.isNotEmpty()

        return existing.copy(
            uuid = uuid,
            titleEn = detail.titleEn.ifEmpty { existing.titleEn },
            titleUr = detail.titleUr.ifEmpty { existing.titleUr },
            status = detail.status,
            category = detail.category.ifEmpty { existing.category },
            firNo = detail.firNo.ifEmpty { existing.firNo },
            firYear = detail.firYear.ifEmpty { existing.firYear },
            policeStation = detail.policeStation.ifEmpty { existing.policeStation },
            offence = detail.offence.ifEmpty { existing.offence },
            institutionNo = detail.institutionNo.ifEmpty { existing.institutionNo },
            institutionDate = detail.institutionDateIso ?: existing.institutionDate,
            courtName = extractCourtLabel(detail.currentJudgeName).ifEmpty { existing.courtName },
            judgeName = detail.currentJudgeName.ifEmpty { existing.judgeName },
            stage = detail.currentStage.ifEmpty { existing.stage },
            nextDate = detail.nextDateIso,
            isDateAwaited = detail.isDateAwaited,
            isManualOnly = false,
            lastCheckedAt = checkedAt,
            syncNeedsVerification = false,
            verifiedAt = existing.verifiedAt,
            verifiedDateIso = existing.verifiedDateIso,
            changedFlag = if (hasChanged) true else existing.changedFlag,
            changeMessage = if (hasChanged) changeMessage else existing.changeMessage,
            // Lawyer-owned fields strictly preserved!
            clientName = existing.clientName,
            clientPhone = existing.clientPhone,
            mySide = existing.mySide,
            notes = existing.notes,
            feeNote = existing.feeNote,
            tag = existing.tag,
            archived = existing.archived,
            updatedAt = checkedAt,
            syncStatus = "PENDING",
        )
    }

    private suspend fun cacheDistricts(districts: List<DistrictOption>) {
        memoryDistricts = districts
        val arr = JSONArray()
        districts.forEach {
            arr.put(JSONObject().put("id", it.id).put("name", it.name))
        }
        dao.upsertCache(CacheEntity("districts", arr.toString(), System.currentTimeMillis()))
    }

    private fun parseStationsCache(json: String): List<PoliceStationOption>? = runCatching {
        val arr = JSONArray(json)
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            PoliceStationOption(o.getInt("id"), o.getString("name"))
        }
    }.getOrNull()

    private fun parseJudgesCache(json: String): List<JudgeOption>? = runCatching {
        val arr = JSONArray(json)
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            JudgeOption(o.getInt("courtId"), o.getString("name"))
        }
    }.getOrNull()

    private fun extractCourtLabel(judgeFull: String): String {
        if (judgeFull.isBlank()) return ""
        val parts = judgeFull.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        return if (parts.size >= 2) parts.drop(1).take(2).joinToString(", ") else judgeFull
    }

    companion object {
        private const val SEVEN_DAYS_MS = 7L * 24L * 60L * 60L * 1000L
    }
}

data class BackupSnapshot(
    val cases: List<CaseEntity>,
    val hearings: List<HearingEntity>,
    val disposals: List<DisposalEntity>,
    val manualDates: List<ManualDateEntity>,
    val settings: SettingsEntity?,
)
