package com.example.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.WakeelDiaryApp
import com.example.billing.EntitlementState
import com.example.billing.SubscriptionConfig
import com.example.core.CourtDate
import com.example.core.PunjabDistricts
import com.example.core.UrduText
import com.example.data.CaseWithDetails
import com.example.data.SettingsEntity
import com.example.network.CauseListRow
import com.example.network.NetworkErrorType
import com.example.network.NetworkResult
import com.example.network.SearchResultRow
import android.net.Uri
import com.example.core.CourtTaxonomy
import com.example.share.CardTheme
import com.example.share.LawyerCardRenderer
import com.example.share.MessageLanguage
import com.example.ui.state.AddCaseUiState
import com.example.ui.state.AlertAction
import com.example.ui.state.AlertSeverity
import com.example.ui.state.CaseFilters
import com.example.ui.state.CauseListLookupState
import com.example.ui.state.DayClash
import com.example.ui.state.DiaryStats
import com.example.ui.state.FilteredCasesSummary
import com.example.ui.state.InternalAlert
import com.example.ui.state.QuickFilter
import com.example.ui.state.RefreshProgress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class DiaryViewModel(application: Application) : AndroidViewModel(application) {
    private val container = (application as WakeelDiaryApp).container
    private val repo = container.repository
    private val scheduler = container.reminderScheduler
    private val subManager = container.subscriptionManager
    val entitlement: EntitlementState = subManager.currentEntitlement()

    suspend fun isAtCaseLimit(): Boolean {
        val currentSettings = repo.getSettings()
        val evaluated = subManager.evaluate(
            planCodeRaw = currentSettings.serverPlanCode,
            serverStatus = "ACTIVE",
            expiresAtMillis = currentSettings.serverPlanExpiresAt,
            seatLimit = currentSettings.serverSeatLimit,
        )
        if (evaluated.canAddUnlimitedCases) return false
        val maxCases = evaluated.maxCases ?: SubscriptionConfig.FREE_TIER_CASE_LIMIT
        val activeCount = repo.getAllActiveCasesSnapshot().size
        return activeCount >= maxCases
    }

    val settings: StateFlow<SettingsEntity> = repo.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SettingsEntity(),
    )

    private val _filters = MutableStateFlow(CaseFilters())
    val filters: StateFlow<CaseFilters> = _filters.asStateFlow()

    private val _searchQueryInput = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQueryInput.asStateFlow()

    private val _refreshProgress = MutableStateFlow(RefreshProgress())
    val refreshProgress: StateFlow<RefreshProgress> = _refreshProgress.asStateFlow()

    private val _addCaseState = MutableStateFlow(
        AddCaseUiState(districts = PunjabDistricts.defaultList),
    )
    val addCaseState: StateFlow<AddCaseUiState> = _addCaseState.asStateFlow()

    private val _causeListState = MutableStateFlow(CauseListLookupState())
    val causeListState: StateFlow<CauseListLookupState> = _causeListState.asStateFlow()

    private val _snackbarMessage = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val snackbarMessage: SharedFlow<String> = _snackbarMessage.asSharedFlow()

    private val _requestNotificationPermission = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val requestNotificationPermission: SharedFlow<Unit> = _requestNotificationPermission.asSharedFlow()

    private var refreshJob: Job? = null
    @Volatile
    private var lastScheduledSignature: Int? = null

    @OptIn(FlowPreview::class)
    val summary: StateFlow<FilteredCasesSummary> = combine(
        repo.allCasesWithDetails,
        _filters,
        _searchQueryInput.debounce(120L).distinctUntilChanged(),
        settings,
    ) { all, filters, query, currentSettings ->
        computeSummary(all, filters, query, currentSettings)
    }
        .distinctUntilChanged()
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = FilteredCasesSummary(),
        )

    init {
        viewModelScope.launch {
            val savedSettings = repo.getSettings()
            val districts = repo.getCachedDistricts()
            _addCaseState.update {
                it.copy(
                    districts = districts,
                    selectedDistrictId = savedSettings.lastDistrictId,
                )
            }
            // Top up reminders on app launch
            val currentCases = repo.allCasesWithDetails.first()
            if (currentCases.isNotEmpty()) {
                lastScheduledSignature = buildReminderSignature(currentCases, savedSettings)
                scheduler.rescheduleAll(currentCases, savedSettings)
                autoRefreshStaleCasesIfNeeded(currentCases, savedSettings)
            }
        }
    }

    private fun autoRefreshStaleCasesIfNeeded(
        currentCases: List<CaseWithDetails>,
        savedSettings: SettingsEntity,
    ) {
        val stalePending = currentCases
            .map { it.caseEntity }
            .filter {
                !it.archived &&
                    !it.status.contains("disposed", true) &&
                    it.uuid.isNotBlank() &&
                    !it.tag.equals("Sample", ignoreCase = true) &&
                    CourtDate.isOlderThanHours(it.lastCheckedAt, 24)
            }
        if (stalePending.isEmpty() || refreshJob?.isActive == true) return

        refreshJob = viewModelScope.launch(Dispatchers.IO) {
            val isUrdu = savedSettings.language == "ur"
            var updatedCount = 0
            var consecutiveFailures = 0
            val changedLines = mutableListOf<String>()

            for (item in stalePending) {
                when (val res = repo.refreshCase(item.id)) {
                    is NetworkResult.Success -> {
                        updatedCount++
                        consecutiveFailures = 0
                        val updated = res.data
                        if (updated.changedFlag && updated.changeMessage.isNotBlank() && updated.changeMessage != item.changeMessage) {
                            val label = if (isUrdu && updated.titleUr.isNotBlank()) updated.titleUr else updated.titleEn
                            changedLines.add("• #${updated.caseNo} $label: ${updated.changeMessage}")
                        }
                    }
                    is NetworkResult.Error -> {
                        consecutiveFailures++
                        if (consecutiveFailures >= 3) break
                    }
                }
            }
            if (updatedCount > 0) {
                rescheduleRemindersNow()
            }
            if (changedLines.isNotEmpty()) {
                scheduler.sendAutoSyncSummaryNotification(
                    changedSummaries = changedLines,
                    checkedCount = updatedCount,
                    isUrdu = isUrdu,
                )
                emitMessage(
                    if (isUrdu) "خودکار چیک: ${changedLines.size} مقدمے میں تبدیلی (تصدیق کریں)"
                    else "Best-effort sync: ${changedLines.size} case(s) updated — please verify",
                )
            }
        }
    }

    fun observeCase(caseId: Long): Flow<CaseWithDetails?> = repo.observeCaseWithDetails(caseId)

    fun updateSearchQuery(query: String) {
        _searchQueryInput.value = query
    }

    fun updateQuickFilter(quick: QuickFilter) {
        _filters.update {
            if (it.quickFilter == quick) it else it.copy(quickFilter = quick)
        }
    }

    fun updateFilters(newFilters: CaseFilters) {
        _filters.value = newFilters
    }

    fun clearFacetFilters() {
        _filters.update {
            CaseFilters(
                searchQuery = _searchQueryInput.value,
                quickFilter = it.quickFilter,
            )
        }
    }

    fun toggleLanguage() {
        viewModelScope.launch {
            repo.updateSettings {
                it.copy(language = if (it.language == "ur") "en" else "ur")
            }
            rescheduleRemindersNow()
        }
    }

    fun updateLanguage(lang: String) {
        viewModelScope.launch {
            repo.updateSettings { it.copy(language = lang) }
            rescheduleRemindersNow()
        }
    }

    fun updateThemeMode(mode: String) {
        viewModelScope.launch {
            repo.updateSettings { it.copy(themeMode = mode) }
        }
    }

    fun updateReminderSettings(
        eveningEnabled: Boolean,
        eveningHour: Int,
        eveningMinute: Int,
        morningEnabled: Boolean,
        morningHour: Int,
        morningMinute: Int,
        remind3Days: Boolean,
        remind7Days: Boolean,
        remind1HourBefore: Boolean = settings.value.remind1HourBefore,
        hearingTimeHour: Int = settings.value.hearingTimeHour,
    ) {
        viewModelScope.launch {
            repo.updateSettings {
                it.copy(
                    eveningReminderEnabled = eveningEnabled,
                    eveningReminderHour = eveningHour,
                    eveningReminderMinute = eveningMinute,
                    morningReminderEnabled = morningEnabled,
                    morningReminderHour = morningHour,
                    morningReminderMinute = morningMinute,
                    remind3DaysBefore = remind3Days,
                    remind7DaysBefore = remind7Days,
                    remind1HourBefore = remind1HourBefore,
                    hearingTimeHour = hearingTimeHour.coerceIn(7, 22),
                )
            }
            rescheduleRemindersNow(force = true)
            emitMessage("Reminder settings saved.")
        }
    }

    fun areNotificationsAllowed(): Boolean = scheduler.areNotificationsAllowed()

    fun sendTestNotification() {
        val isUrdu = settings.value.language == "ur"
        val activeCount = summary.value.stats.totalActive
        val sent = scheduler.sendTestNotification(isUrdu, activeCount)
        if (sent) {
            emitMessage(if (isUrdu) "ٹیسٹ الرٹ بھیج دیا گیا!" else "Test push notification sent!")
        } else {
            _requestNotificationPermission.tryEmit(Unit)
            emitMessage("Please allow notification permission to receive hearing alerts.")
        }
    }

    fun requestNotificationPermissionNow() {
        _requestNotificationPermission.tryEmit(Unit)
    }

    fun updateLawyerProfile(
        name: String,
        barLicense: String,
        chamber: String,
        phone: String,
        city: String,
        email: String = settings.value.lawyerEmail,
        website: String = settings.value.lawyerWebsite,
        bio: String = settings.value.lawyerBio,
    ) {
        viewModelScope.launch {
            repo.updateSettings {
                it.copy(
                    lawyerName = name.trim(),
                    barLicenseNo = barLicense.trim(),
                    chamberName = chamber.trim(),
                    lawyerPhone = phone.trim(),
                    lawyerCity = city.trim(),
                    lawyerEmail = email.trim(),
                    lawyerWebsite = website.trim(),
                    lawyerBio = bio.trim(),
                )
            }
            emitMessage("ChamberBook Visiting Card saved.")
        }
    }

    fun saveLawyerProfilePhoto(context: Context, uri: Uri) {
        viewModelScope.launch {
            val savedPath = withContext(Dispatchers.IO) {
                LawyerCardRenderer.saveProfilePhotoFromUri(context, uri)
            }
            if (savedPath != null) {
                repo.updateSettings { it.copy(lawyerPhotoPath = savedPath) }
                emitMessage("Profile photo updated on your visiting card.")
            } else {
                emitMessage("Could not load selected photo.")
            }
        }
    }

    fun clearLawyerProfilePhoto() {
        viewModelScope.launch {
            val currentPath = settings.value.lawyerPhotoPath
            if (currentPath.isNotBlank()) {
                withContext(Dispatchers.IO) {
                    runCatching { java.io.File(currentPath).delete() }
                }
            }
            repo.updateSettings { it.copy(lawyerPhotoPath = "") }
            emitMessage("Profile photo removed.")
        }
    }

    fun prepareAddCaseScreen() {
        viewModelScope.launch {
            val savedDistrict = repo.getSettings().lastDistrictId
            val districts = repo.getCachedDistricts()
            _addCaseState.update {
                it.copy(
                    districts = districts,
                    selectedDistrictId = savedDistrict,
                    searchResults = null,
                    errorMessage = null,
                    causeListError = null,
                    lastSavedCaseId = null,
                )
            }
            loadPoliceStations(savedDistrict)
            loadAddCaseJudges(savedDistrict)
            loadSearchCaptcha()
        }
    }

    fun selectDistrict(districtId: Int) {
        _addCaseState.update {
            it.copy(
                selectedDistrictId = districtId,
                searchResults = null,
                fetchedCauseList = null,
                judges = emptyList(),
                errorMessage = null,
                causeListError = null,
            )
        }
        viewModelScope.launch {
            repo.updateSettings { it.copy(lastDistrictId = districtId) }
            loadPoliceStations(districtId)
            loadAddCaseJudges(districtId)
        }
    }

    private fun loadPoliceStations(districtId: Int) {
        viewModelScope.launch {
            _addCaseState.update { it.copy(isLoadingStations = true) }
            val stations = repo.getPoliceStations(districtId)
            _addCaseState.update { it.copy(policeStations = stations, isLoadingStations = false) }
        }
    }

    fun loadAddCaseJudges(districtId: Int) {
        viewModelScope.launch {
            _addCaseState.update { it.copy(isLoadingJudges = true) }
            val judges = repo.getJudges(districtId)
            _addCaseState.update { it.copy(judges = judges, isLoadingJudges = false) }
        }
    }

    fun loadSearchCaptcha(freshSession: Boolean = false) {
        viewModelScope.launch {
            _addCaseState.update { it.copy(isLoadingCaptcha = true, errorMessage = null) }
            when (val res = repo.loadHomeAndCaptcha(freshSession = freshSession)) {
                is NetworkResult.Success -> {
                    _addCaseState.update {
                        it.copy(
                            isLoadingCaptcha = false,
                            captchaQuestion = res.data.searchCaptchaQuestion,
                            causeListCaptchaQuestion = res.data.causeListCaptchaQuestion,
                            hasActiveSession = res.data.hasActiveSession,
                            cookieCount = res.data.cookieCount,
                            districts = res.data.districts.ifEmpty { it.districts },
                            errorMessage = if (res.data.searchCaptchaQuestion == null) {
                                "Captcha not found on court portal. Tap reload to retry."
                            } else null,
                        )
                    }
                }
                is NetworkResult.Error -> {
                    _addCaseState.update {
                        it.copy(
                            isLoadingCaptcha = false,
                            hasActiveSession = repo.hasActiveSession(),
                            cookieCount = repo.activeCookieCount(),
                            errorMessage = res.message,
                        )
                    }
                }
            }
        }
    }

    fun searchCasesOnline(
        caseNo: String,
        firNo: String,
        firYear: String,
        policeStationId: String,
        captchaAnswer: String,
    ) {
        val districtId = _addCaseState.value.selectedDistrictId
        if (!repo.hasActiveSession()) {
            _addCaseState.update {
                it.copy(
                    hasActiveSession = false,
                    cookieCount = repo.activeCookieCount(),
                    errorMessage = "Court session not active yet. Loading a fresh captcha first.",
                )
            }
            loadSearchCaptcha(freshSession = true)
            return
        }
        if (captchaAnswer.isBlank()) {
            _addCaseState.update { it.copy(errorMessage = "Please solve and enter the captcha shown above.") }
            return
        }
        viewModelScope.launch {
            _addCaseState.update { it.copy(isSearching = true, errorMessage = null, searchResults = null) }
            when (
                val res = repo.searchOnline(
                    districtId = districtId,
                    caseNo = caseNo,
                    firNo = firNo,
                    firYear = firYear,
                    policeStationId = policeStationId,
                    captchaAnswer = captchaAnswer,
                )
            ) {
                is NetworkResult.Success -> {
                    _addCaseState.update {
                        it.copy(
                            isSearching = false,
                            searchResults = res.data,
                            errorMessage = if (res.data.isEmpty()) {
                                "No case found. Check number, district and captcha."
                            } else null,
                        )
                    }
                }
                is NetworkResult.Error -> {
                    _addCaseState.update {
                        it.copy(
                            isSearching = false,
                            errorMessage = res.message,
                        )
                    }
                    if (res.type == NetworkErrorType.INVALID_CAPTCHA) {
                        loadSearchCaptcha()
                    }
                }
            }
        }
    }

    fun saveSelectedSearchResult(
        row: SearchResultRow,
        clientName: String,
        clientPhone: String,
        mySide: String,
        onSaved: (Long) -> Unit,
    ) {
        val state = _addCaseState.value
        val districtName = state.districts.firstOrNull { it.id == state.selectedDistrictId }?.name
            ?: PunjabDistricts.nameForId(state.selectedDistrictId)
        viewModelScope.launch {
            if (isAtCaseLimit()) {
                val limitMsg = "Free tier limit reached (25 cases). Upgrade to Advocate Pro or Chamber Pack for unlimited cases across all Punjab districts."
                _addCaseState.update { it.copy(isSavingDetail = false, errorMessage = limitMsg) }
                emitMessage(limitMsg)
                return@launch
            }
            _addCaseState.update { it.copy(isSavingDetail = true, errorMessage = null) }
            val hadZeroCases = repo.getAllActiveCasesSnapshot().isEmpty()
            when (
                val res = repo.saveFromOnlineDetail(
                    districtId = state.selectedDistrictId,
                    districtName = districtName,
                    uuid = row.uuid,
                    searchFallbackTitle = row.titleEn,
                    clientName = clientName,
                    clientPhone = clientPhone,
                    mySide = mySide,
                )
            ) {
                is NetworkResult.Success -> {
                    _addCaseState.update { it.copy(isSavingDetail = false, lastSavedCaseId = res.data) }
                    rescheduleRemindersNow()
                    if (hadZeroCases) maybePromptNotifications()
                    // Instant push notification confirming new case & auto reminders
                    val savedCase = repo.observeCaseWithDetails(res.data).first()
                    val currentSettings = repo.getSettings()
                    if (savedCase != null) {
                        val c = savedCase.caseEntity
                        scheduler.sendNewCaseAddedNotification(
                            caseTitle = if (currentSettings.language == "ur" && c.titleUr.isNotBlank()) c.titleUr else c.titleEn,
                            caseNo = c.caseNo,
                            nextDateIso = savedCase.effectiveNextDate(CourtDate.todayIso()),
                            isUrdu = currentSettings.language == "ur",
                            has1hReminder = currentSettings.remind1HourBefore,
                            hearingHour = currentSettings.hearingTimeHour,
                            caseId = c.id,
                        )
                    }
                    emitMessage("Case saved & hearing reminders scheduled.")
                    onSaved(res.data)
                }
                is NetworkResult.Error -> {
                    _addCaseState.update { it.copy(isSavingDetail = false, errorMessage = res.message) }
                }
            }
        }
    }

    fun fetchCauseListForImport(
        districtId: Int,
        courtId: Int,
        dateIso: String,
        captchaAnswer: String,
    ) {
        if (!repo.hasActiveSession()) {
            _addCaseState.update {
                it.copy(
                    hasActiveSession = false,
                    cookieCount = repo.activeCookieCount(),
                    causeListError = "Court session not active yet. Loading a fresh captcha first.",
                )
            }
            loadSearchCaptcha(freshSession = true)
            return
        }
        if (courtId <= 0) {
            _addCaseState.update { it.copy(causeListError = "Please select a court / judge first.") }
            return
        }
        if (captchaAnswer.isBlank()) {
            _addCaseState.update { it.copy(causeListError = "Please solve and enter the cause list captcha.") }
            return
        }
        viewModelScope.launch {
            _addCaseState.update {
                it.copy(
                    isFetchingCauseList = true,
                    causeListError = null,
                    fetchedCauseList = null,
                )
            }
            when (val res = repo.fetchCauseListData(courtId, dateIso, districtId, captchaAnswer)) {
                is NetworkResult.Success -> {
                    _addCaseState.update {
                        it.copy(
                            isFetchingCauseList = false,
                            fetchedCauseList = res.data,
                            hasActiveSession = repo.hasActiveSession(),
                            cookieCount = repo.activeCookieCount(),
                            causeListError = if (res.data.rows.isEmpty()) {
                                "No cases listed for this court on ${CourtDate.toDisplayDmy(dateIso)}."
                            } else null,
                        )
                    }
                }
                is NetworkResult.Error -> {
                    _addCaseState.update {
                        it.copy(
                            isFetchingCauseList = false,
                            hasActiveSession = repo.hasActiveSession(),
                            cookieCount = repo.activeCookieCount(),
                            causeListError = res.message,
                        )
                    }
                    if (res.type == NetworkErrorType.INVALID_CAPTCHA) {
                        loadSearchCaptcha(freshSession = false)
                    }
                }
            }
        }
    }

    fun clearFetchedCauseList() {
        _addCaseState.update {
            it.copy(
                fetchedCauseList = null,
                causeListError = null,
            )
        }
    }

    fun saveSelectedCauseListCases(
        rows: List<CauseListRow>,
        districtId: Int,
        onComplete: (savedCount: Int, lastSavedId: Long?) -> Unit,
    ) {
        val validRows = rows.filter { it.uuid.isNotBlank() }
        if (validRows.isEmpty()) {
            _addCaseState.update { it.copy(causeListError = "Selected rows do not have court case links.") }
            return
        }
        val state = _addCaseState.value
        val districtName = state.districts.firstOrNull { it.id == districtId }?.name
            ?: PunjabDistricts.nameForId(districtId)
        viewModelScope.launch {
            if (isAtCaseLimit()) {
                val limitMsg = "Free tier limit reached (25 cases). Upgrade to Advocate Pro or Chamber Pack for unlimited cases across all Punjab districts."
                _addCaseState.update { it.copy(causeListError = limitMsg) }
                emitMessage(limitMsg)
                return@launch
            }
            val hadZeroCases = repo.getAllActiveCasesSnapshot().isEmpty()
            var savedCount = 0
            var failedCount = 0
            var lastId: Long? = null
            _addCaseState.update {
                it.copy(
                    isSavingDetail = true,
                    bulkSaveCurrent = 0,
                    bulkSaveTotal = validRows.size,
                    causeListError = null,
                )
            }
            for ((index, row) in validRows.withIndex()) {
                _addCaseState.update { it.copy(bulkSaveCurrent = index + 1) }
                when (
                    val res = repo.saveFromOnlineDetail(
                        districtId = districtId,
                        districtName = districtName,
                        uuid = row.uuid,
                        searchFallbackTitle = row.titleUr,
                    )
                ) {
                    is NetworkResult.Success -> {
                        savedCount++
                        lastId = res.data
                    }
                    is NetworkResult.Error -> {
                        failedCount++
                    }
                }
            }
            _addCaseState.update {
                it.copy(
                    isSavingDetail = false,
                    bulkSaveCurrent = 0,
                    bulkSaveTotal = 0,
                    lastSavedCaseId = lastId,
                    causeListError = if (failedCount > 0) {
                        "Saved $savedCount case(s); $failedCount could not be fetched. Try again shortly."
                    } else null,
                )
            }
            if (savedCount > 0) {
                rescheduleRemindersNow()
                if (hadZeroCases) maybePromptNotifications()
                val currentSettings = repo.getSettings()
                val isUrdu = currentSettings.language == "ur"
                if (savedCount == 1 && lastId != null) {
                    val savedCase = repo.observeCaseWithDetails(lastId).first()
                    if (savedCase != null) {
                        val c = savedCase.caseEntity
                        scheduler.sendNewCaseAddedNotification(
                            caseTitle = if (isUrdu && c.titleUr.isNotBlank()) c.titleUr else c.titleEn,
                            caseNo = c.caseNo,
                            nextDateIso = savedCase.effectiveNextDate(CourtDate.todayIso()),
                            isUrdu = isUrdu,
                            has1hReminder = currentSettings.remind1HourBefore,
                            hearingHour = currentSettings.hearingTimeHour,
                            caseId = c.id,
                        )
                    }
                } else {
                    scheduler.sendNewCaseAddedNotification(
                        caseTitle = if (isUrdu) "$savedCount مقدمات کاز لسٹ سے محفوظ ہو گئے" else "$savedCount cases imported from Cause List",
                        caseNo = districtName,
                        nextDateIso = null,
                        isUrdu = isUrdu,
                        has1hReminder = currentSettings.remind1HourBefore,
                        hearingHour = currentSettings.hearingTimeHour,
                        caseId = lastId ?: 0L,
                    )
                }
                emitMessage(
                    if (isUrdu) "$savedCount مقدمات کامیابی سے محفوظ ہو گئے اور یاددہانی سیٹ کر دی گئی"
                    else "Imported $savedCount case(s) with UUIDs & scheduled hearing reminders.",
                )
                onComplete(savedCount, lastId)
            } else {
                emitMessage("Could not import selected cases. Please retry.")
            }
        }
    }

    fun addManualCaseEntry(
        districtId: Int,
        caseNo: String,
        titleEn: String,
        titleUr: String,
        judgeName: String,
        stage: String,
        nextDateInput: String,
        firNo: String,
        firYear: String,
        policeStation: String,
        offence: String,
        category: String,
        clientName: String,
        clientPhone: String,
        mySide: String,
        notes: String,
        onSaved: (Long) -> Unit,
    ) {
        if (titleEn.isBlank() && titleUr.isBlank()) {
            _addCaseState.update { it.copy(errorMessage = "Please enter the case title (English or Urdu).") }
            return
        }
        val parsedDate = if (nextDateInput.isNotBlank()) CourtDate.parseToIso(nextDateInput) else null
        if (nextDateInput.isNotBlank() && parsedDate == null) {
            _addCaseState.update { it.copy(errorMessage = "Use DD-MM-YYYY format for hearing date (e.g. 15-01-2027).") }
            return
        }
        val districtName = _addCaseState.value.districts.firstOrNull { it.id == districtId }?.name
            ?: PunjabDistricts.nameForId(districtId)

        viewModelScope.launch {
            if (isAtCaseLimit()) {
                val limitMsg = "Free tier limit reached (25 cases). Upgrade to Advocate Pro or Chamber Pack for unlimited cases across all Punjab districts."
                _addCaseState.update { it.copy(errorMessage = limitMsg) }
                emitMessage(limitMsg)
                return@launch
            }
            val hadZeroCases = repo.getAllActiveCasesSnapshot().isEmpty()
            val id = repo.addManualCase(
                districtId = districtId,
                districtName = districtName,
                caseNo = caseNo,
                titleEn = titleEn.ifBlank { titleUr },
                titleUr = titleUr,
                judgeName = judgeName,
                stage = stage,
                nextDateIso = parsedDate,
                firNo = firNo,
                firYear = firYear,
                policeStation = policeStation,
                offence = offence,
                category = category,
                clientName = clientName,
                clientPhone = clientPhone,
                mySide = mySide,
                notes = notes,
            )
            rescheduleRemindersNow()
            if (hadZeroCases) maybePromptNotifications()
            val currentSettings = repo.getSettings()
            scheduler.sendNewCaseAddedNotification(
                caseTitle = if (currentSettings.language == "ur" && titleUr.isNotBlank()) titleUr else titleEn.ifBlank { titleUr },
                caseNo = caseNo.ifBlank { "Manual" },
                nextDateIso = parsedDate,
                isUrdu = currentSettings.language == "ur",
                has1hReminder = currentSettings.remind1HourBefore,
                hearingHour = currentSettings.hearingTimeHour,
                caseId = id,
            )
            emitMessage("Case added & hearing reminders scheduled.")
            onSaved(id)
        }
    }

    fun refreshSingleCase(caseId: Long) {
        viewModelScope.launch {
            _refreshProgress.value = RefreshProgress(isRunning = true, current = 1, total = 1)
            when (val res = repo.refreshCase(caseId)) {
                is NetworkResult.Success -> {
                    rescheduleRemindersNow()
                    val msg = if (res.data.changeMessage.isNotBlank()) {
                        "Updated: ${res.data.changeMessage}"
                    } else {
                        "Checked — no new changes."
                    }
                    emitMessage(msg)
                }
                is NetworkResult.Error -> {
                    emitMessage(res.message)
                }
            }
            _refreshProgress.value = RefreshProgress()
        }
    }

    fun refreshAllPendingCases() {
        if (refreshJob?.isActive == true) return
        refreshJob = viewModelScope.launch {
            val allPending = repo.getAllActiveCasesSnapshot()
                .filter {
                    !it.status.contains("disposed", true) &&
                        it.uuid.isNotBlank() &&
                        !it.tag.equals("Sample", ignoreCase = true)
                }
                .sortedWith(compareBy<com.example.data.CaseEntity> { it.nextDate == null }.thenBy { it.nextDate ?: "9999-99-99" })

            if (allPending.isEmpty()) {
                emitMessage("No online-linked pending cases to refresh.")
                return@launch
            }

            var consecutiveFailures = 0
            var succeeded = 0
            var failed = 0

            for ((idx, item) in allPending.withIndex()) {
                _refreshProgress.value = RefreshProgress(
                    isRunning = true,
                    current = idx + 1,
                    total = allPending.size,
                    currentCaseNo = item.caseNo,
                    succeeded = succeeded,
                    failed = failed,
                )
                when (repo.refreshCase(item.id)) {
                    is NetworkResult.Success -> {
                        succeeded++
                        consecutiveFailures = 0
                    }
                    is NetworkResult.Error -> {
                        failed++
                        consecutiveFailures++
                        if (consecutiveFailures >= 3) {
                            emitMessage("Stopped after 3 consecutive errors. Saved dates preserved.")
                            break
                        }
                    }
                }
            }
            rescheduleRemindersNow()
            _refreshProgress.value = RefreshProgress()
            emitMessage("Refresh finished: $succeeded updated${if (failed > 0) ", $failed skipped" else ""}.")
        }
    }

    fun cancelRefresh() {
        refreshJob?.cancel()
        refreshJob = null
        _refreshProgress.value = RefreshProgress()
        emitMessage("Refresh cancelled. Saved dates preserved.")
    }

    fun saveLawyerFields(
        caseId: Long,
        clientName: String,
        clientPhone: String,
        mySide: String,
        notes: String,
        feeNote: String,
        tag: String,
        archived: Boolean,
    ) {
        viewModelScope.launch {
            repo.updateLawyerFields(caseId, clientName, clientPhone, mySide, notes, feeNote, tag, archived)
            emitMessage("Saved lawyer notes.")
        }
    }

    fun addManualDate(caseId: Long, rawDate: String, note: String) {
        val iso = CourtDate.parseToIso(rawDate)
        if (iso == null) {
            emitMessage("Enter date as DD-MM-YYYY.")
            return
        }
        viewModelScope.launch {
            repo.addManualDate(caseId, iso, note)
            rescheduleRemindersNow()
            emitMessage("Manual hearing date saved & reminder scheduled.")
        }
    }

    fun deleteManualDate(id: Long) {
        viewModelScope.launch {
            repo.deleteManualDate(id)
            rescheduleRemindersNow()
        }
    }

    fun clearChangeFlag(caseId: Long) {
        viewModelScope.launch { repo.clearChangedFlag(caseId) }
    }

    fun markCaseDateVerified(caseId: Long, effectiveDateIso: String) {
        viewModelScope.launch {
            repo.markCaseDateVerified(caseId, effectiveDateIso)
            val isUrdu = settings.value.language == "ur"
            emitMessage(
                if (isUrdu) "تاریخ تصدیق شدہ نشان زد کر دی گئی"
                else "Hearing date marked Verified.",
            )
        }
    }

    fun loadSampleCases() {
        viewModelScope.launch {
            val count = repo.seedSampleCases()
            val isUrdu = settings.value.language == "ur"
            if (count > 0) {
                emitMessage(
                    if (isUrdu) "$count نمونہ مقدمات شامل کیے گئے (سول، فوجداری، فیملی)"
                    else "Loaded $count sample cases (Criminal/FIR, Civil, Family).",
                )
            } else {
                emitMessage(
                    if (isUrdu) "نمونہ مقدمات پہلے ہی موجود ہیں"
                    else "Sample cases are already loaded.",
                )
            }
        }
    }

    fun clearSampleCases() {
        viewModelScope.launch {
            repo.clearSampleCases()
            rescheduleRemindersNow()
            val isUrdu = settings.value.language == "ur"
            emitMessage(
                if (isUrdu) "نمونہ مقدمات ہٹا دیے گئے"
                else "Sample cases removed.",
            )
        }
    }

    fun deleteCase(caseId: Long, onDeleted: () -> Unit) {
        viewModelScope.launch {
            repo.deleteCase(caseId)
            rescheduleRemindersNow()
            emitMessage("Case removed from diary.")
            onDeleted()
        }
    }

    // Optional Cause List Serial Lookup
    fun prepareCauseListLookup(districtId: Int, freshSession: Boolean = false) {
        viewModelScope.launch {
            val reloadJudges = _causeListState.value.judges.isEmpty() || !freshSession
            _causeListState.update {
                it.copy(
                    isLoadingCaptcha = true,
                    isLoadingJudges = reloadJudges,
                    errorMessage = null,
                    resultMessage = null,
                )
            }
            if (reloadJudges) {
                val judges = repo.getJudges(districtId)
                _causeListState.update { it.copy(judges = judges, isLoadingJudges = false) }
            }
            when (val home = repo.loadHomeAndCaptcha(freshSession = freshSession)) {
                is NetworkResult.Success -> {
                    _causeListState.update {
                        it.copy(
                            isLoadingCaptcha = false,
                            captchaQuestion = home.data.causeListCaptchaQuestion,
                            hasActiveSession = home.data.hasActiveSession,
                            cookieCount = home.data.cookieCount,
                            errorMessage = if (home.data.causeListCaptchaQuestion == null) {
                                "Cause list captcha not found. Retry."
                            } else null,
                        )
                    }
                }
                is NetworkResult.Error -> {
                    _causeListState.update {
                        it.copy(
                            isLoadingCaptcha = false,
                            hasActiveSession = repo.hasActiveSession(),
                            cookieCount = repo.activeCookieCount(),
                            errorMessage = home.message,
                        )
                    }
                }
            }
        }
    }

    fun fetchCauseListSerials(districtId: Int, courtId: Int, dateIso: String, captchaAnswer: String) {
        if (!repo.hasActiveSession()) {
            _causeListState.update {
                it.copy(
                    hasActiveSession = false,
                    cookieCount = repo.activeCookieCount(),
                    errorMessage = "Court session not active yet. Loading a fresh captcha first.",
                )
            }
            prepareCauseListLookup(districtId, freshSession = true)
            return
        }
        if (captchaAnswer.isBlank()) {
            _causeListState.update { it.copy(errorMessage = "Enter the cause list captcha answer.") }
            return
        }
        viewModelScope.launch {
            _causeListState.update { it.copy(isFetching = true, errorMessage = null, resultMessage = null) }
            when (val res = repo.lookupCauseListSerials(courtId, dateIso, districtId, captchaAnswer)) {
                is NetworkResult.Success -> {
                    val count = res.data
                    _causeListState.update {
                        it.copy(
                            isFetching = false,
                            hasActiveSession = repo.hasActiveSession(),
                            cookieCount = repo.activeCookieCount(),
                            resultMessage = if (count > 0) {
                                "Matched $count saved case(s) with today's serial numbers!"
                            } else {
                                "No saved cases appeared in this court's cause list for $dateIso."
                            },
                        )
                    }
                }
                is NetworkResult.Error -> {
                    _causeListState.update {
                        it.copy(
                            isFetching = false,
                            hasActiveSession = repo.hasActiveSession(),
                            cookieCount = repo.activeCookieCount(),
                            errorMessage = res.message,
                        )
                    }
                    if (res.type == NetworkErrorType.INVALID_CAPTCHA) {
                        prepareCauseListLookup(districtId, freshSession = false)
                    }
                }
            }
        }
    }

    fun shareImageCard(
        context: Context,
        item: CaseWithDetails,
        theme: CardTheme,
        mode: MessageLanguage = MessageLanguage.BILINGUAL,
    ) {
        viewModelScope.launch {
            val lawyer = settings.value
            val bitmap = withContext(Dispatchers.Default) {
                LawyerCardRenderer.renderCardBitmap(context, item, lawyer, theme)
            }
            val caption = LawyerCardRenderer.buildPlainTextSummary(item, lawyer, mode = mode)
            LawyerCardRenderer.shareCardImage(context, bitmap, item.caseEntity.caseNo, caption)
        }
    }

    fun shareTextSummary(
        context: Context,
        item: CaseWithDetails,
        mode: MessageLanguage = MessageLanguage.BILINGUAL,
    ) {
        val text = LawyerCardRenderer.buildPlainTextSummary(item, settings.value, mode = mode)
        LawyerCardRenderer.shareText(context, text)
    }

    fun shareVisitingCard(context: Context, theme: CardTheme) {
        viewModelScope.launch {
            val lawyer = settings.value
            val caseCount = summary.value.stats.totalActive
            val bitmap = withContext(Dispatchers.Default) {
                LawyerCardRenderer.renderVisitingCardBitmap(context, lawyer, theme, caseCount)
            }
            val caption = LawyerCardRenderer.buildVisitingCardCaption(lawyer)
            LawyerCardRenderer.shareVisitingCard(context, bitmap, caption)
        }
    }

    suspend fun exportEncryptedBackup(password: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val snapshot = repo.getBackupSnapshot()
            val encrypted = com.example.backup.EncryptedBackupManager.encrypt(snapshot, password)
            repo.updateSettings { it.copy(lastBackupAt = System.currentTimeMillis()) }
            encrypted
        }
    }

    suspend fun importEncryptedBackup(json: String, password: String): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val snapshot = com.example.backup.EncryptedBackupManager.decrypt(json, password)
            repo.restoreBackup(snapshot)
            rescheduleRemindersNow(force = true)
            snapshot.cases.size
        }
    }

    private fun maybePromptNotifications() {
        viewModelScope.launch {
            val s = repo.getSettings()
            if (!s.notificationsPrompted) {
                repo.updateSettings { it.copy(notificationsPrompted = true) }
                _requestNotificationPermission.tryEmit(Unit)
            }
        }
    }

    private suspend fun rescheduleRemindersNow(force: Boolean = false) {
        val cases = repo.allCasesWithDetails.first()
        val s = repo.getSettings()
        val signature = buildReminderSignature(cases, s)
        if (!force && signature == lastScheduledSignature) return
        lastScheduledSignature = signature
        scheduler.rescheduleAll(cases, s)
    }

    private fun buildReminderSignature(cases: List<CaseWithDetails>, s: SettingsEntity): Int {
        var hash = s.language.hashCode()
        hash = 31 * hash + s.eveningReminderEnabled.hashCode()
        hash = 31 * hash + s.eveningReminderHour
        hash = 31 * hash + s.eveningReminderMinute
        hash = 31 * hash + s.morningReminderEnabled.hashCode()
        hash = 31 * hash + s.morningReminderHour
        hash = 31 * hash + s.morningReminderMinute
        hash = 31 * hash + s.remind3DaysBefore.hashCode()
        hash = 31 * hash + s.remind7DaysBefore.hashCode()
        hash = 31 * hash + s.remind1HourBefore.hashCode()
        hash = 31 * hash + s.hearingTimeHour
        for (item in cases) {
            val c = item.caseEntity
            hash = 31 * hash + c.id.hashCode()
            hash = 31 * hash + (c.nextDate?.hashCode() ?: 0)
            hash = 31 * hash + c.archived.hashCode()
            hash = 31 * hash + c.status.hashCode()
            hash = 31 * hash + c.titleEn.hashCode()
            hash = 31 * hash + c.judgeName.hashCode()
            hash = 31 * hash + item.manualDates.hashCode()
        }
        return hash
    }

    private fun emitMessage(msg: String) {
        _snackbarMessage.tryEmit(msg)
    }

    private fun computeSummary(
        all: List<CaseWithDetails>,
        filters: CaseFilters,
        searchQuery: String,
        currentSettings: SettingsEntity,
    ): FilteredCasesSummary {
        val today = CourtDate.todayIso()
        val tomorrow = CourtDate.addDays(today, 1)
        val weekEnd = CourtDate.addDays(today, 7)

        val nonArchived = all.filter { !it.caseEntity.archived }
        val activePending = nonArchived.filter { !it.caseEntity.status.contains("disposed", true) }

        var todayCount = 0
        var tomorrowCount = 0
        var weekCount = 0
        var awaitedCount = 0
        var changedCount = 0
        var disposedCount = 0
        var latestChecked = 0L

        val upcomingByDate = linkedMapOf<String, MutableList<CaseWithDetails>>()

        for (item in nonArchived) {
            val c = item.caseEntity
            if (c.lastCheckedAt > latestChecked) latestChecked = c.lastCheckedAt
            if (c.changedFlag) changedCount++
            if (c.status.contains("disposed", true)) {
                disposedCount++
                continue
            }
            val next = item.effectiveNextDate(today)
            when {
                next == null -> awaitedCount++
                next == today -> {
                    todayCount++
                    weekCount++
                    upcomingByDate.getOrPut(next) { mutableListOf() }.add(item)
                }
                next == tomorrow -> {
                    tomorrowCount++
                    weekCount++
                    upcomingByDate.getOrPut(next) { mutableListOf() }.add(item)
                }
                next in today..weekEnd -> {
                    weekCount++
                    upcomingByDate.getOrPut(next) { mutableListOf() }.add(item)
                }
                else -> upcomingByDate.getOrPut(next) { mutableListOf() }.add(item)
            }
        }

        // Pin the single very next upcoming case for instant zero-tap visibility
        val nextUpcoming = activePending
            .filter { it.effectiveNextDate(today) != null }
            .minByOrNull { it.effectiveNextDate(today)!! }

        // Clash warning: any day with hearings in >1 court/judge or >1 district
        val clashes = linkedMapOf<String, DayClash>()
        for ((dateIso, dayList) in upcomingByDate) {
            if (dayList.size < 2) continue
            val courtKeys = dayList.map {
                "${it.caseEntity.districtName}|${it.caseEntity.judgeName.ifEmpty { it.caseEntity.courtName }}"
            }.distinct()
            if (courtKeys.size > 1) {
                clashes[dateIso] = DayClash(
                    dateIso = dateIso,
                    courts = dayList.map {
                        it.caseEntity.judgeName.substringBefore(",").ifEmpty { it.caseEntity.districtName }
                    }.distinct(),
                    caseCount = dayList.size,
                )
            }
        }

        // Build live internal alerts right from local SQLite state
        val alerts = mutableListOf<InternalAlert>()
        clashes.values.take(2).forEach { clash ->
            alerts.add(
                InternalAlert(
                    id = "clash_${clash.dateIso}",
                    title = "Court clash on ${CourtDate.formatDayMonth(clash.dateIso)}",
                    message = "${clash.caseCount} hearings across ${clash.courts.take(2).joinToString(" & ")}",
                    severity = AlertSeverity.CRITICAL,
                ),
            )
        }
        if (todayCount > 0) {
            alerts.add(
                InternalAlert(
                    id = "today_summary",
                    title = "$todayCount hearing${if (todayCount == 1) "" else "s"} today",
                    message = "Tap to review your most urgent court date.",
                    severity = AlertSeverity.WARNING,
                    caseId = nextUpcoming?.caseEntity?.id,
                    actionLabel = if (nextUpcoming != null) "Open" else null,
                    actionType = AlertAction.OPEN_CASE,
                ),
            )
        } else if (tomorrowCount > 0) {
            alerts.add(
                InternalAlert(
                    id = "tomorrow_summary",
                    title = "$tomorrowCount hearing${if (tomorrowCount == 1) "" else "s"} tomorrow",
                    message = "Evening reminder scheduled for ${currentSettings.eveningReminderHour}:00.",
                    severity = AlertSeverity.INFO,
                    caseId = nextUpcoming?.caseEntity?.id,
                    actionLabel = if (nextUpcoming != null) "Open" else null,
                    actionType = AlertAction.OPEN_CASE,
                ),
            )
        }
        activePending.filter { it.caseEntity.changedFlag }.take(3).forEach { ch ->
            alerts.add(
                InternalAlert(
                    id = "chg_${ch.caseEntity.id}",
                    title = "Update: #${ch.caseEntity.caseNo}",
                    message = ch.caseEntity.changeMessage.ifEmpty { "Court status updated on last refresh." },
                    severity = AlertSeverity.WARNING,
                    caseId = ch.caseEntity.id,
                    actionLabel = "View",
                    actionType = AlertAction.OPEN_CASE,
                ),
            )
        }
        val hasOnlinePending = activePending.any { it.caseEntity.uuid.isNotBlank() && !it.isSample }
        if (hasOnlinePending && CourtDate.isOlderThanHours(latestChecked, 24)) {
            alerts.add(
                InternalAlert(
                    id = "stale_data",
                    title = "Dates over 24h old — verify",
                    message = "Refresh online-linked cases (best-effort) or confirm manually with the court.",
                    severity = AlertSeverity.INFO,
                    actionLabel = "Refresh",
                    actionType = AlertAction.REFRESH_ALL,
                ),
            )
        }
        if (all.isNotEmpty() && CourtDate.isOlderThanHours(currentSettings.lastBackupAt, 24 * 30)) {
            alerts.add(
                InternalAlert(
                    id = "backup_reminder",
                    title = "Monthly backup recommended",
                    message = "Export an encrypted .wdiary backup to Drive or WhatsApp.",
                    severity = AlertSeverity.INFO,
                    actionLabel = "Settings",
                    actionType = AlertAction.OPEN_SETTINGS,
                ),
            )
        }

        val pool = if (filters.includeArchived) all else nonArchived
        val filtered = pool.filter { item ->
            val c = item.caseEntity
            val isDisposed = c.status.contains("disposed", true)
            val effDate = item.effectiveNextDate(today)

            val matchesQuick = when (filters.quickFilter) {
                QuickFilter.ALL_UPCOMING -> !isDisposed
                QuickFilter.TODAY -> !isDisposed && effDate == today
                QuickFilter.TOMORROW -> !isDisposed && effDate == tomorrow
                QuickFilter.THIS_WEEK -> !isDisposed && effDate != null && effDate in today..weekEnd
                QuickFilter.AWAITED -> !isDisposed && effDate == null
                QuickFilter.CHANGED -> c.changedFlag
                QuickFilter.DISPOSED -> isDisposed
            }
            if (!matchesQuick) return@filter false

            if (filters.district != null && !c.districtName.equals(filters.district, true)) return@filter false
            if (filters.judge != null && !c.judgeName.equals(filters.judge, true)) return@filter false
            if (filters.stage != null && !c.stage.equals(filters.stage, true)) return@filter false
            if (filters.status != null && !c.status.equals(filters.status, true)) return@filter false
            if (filters.policeStation != null && !c.policeStation.equals(filters.policeStation, true)) return@filter false
            if (filters.category != null && !c.category.equals(filters.category, true)) return@filter false
            if (filters.mainCategory != null || filters.subCategory != null) {
                val parsedCat = CourtTaxonomy.parseCategory(c.category)
                if (filters.mainCategory != null && !parsedCat.mainEn.equals(filters.mainCategory, true)) return@filter false
                if (filters.subCategory != null && !parsedCat.subEn.equals(filters.subCategory, true)) return@filter false
            }
            if (filters.tag != null && !c.tag.equals(filters.tag, true)) return@filter false

            if (filters.fromDateIso != null && (effDate == null || effDate < filters.fromDateIso)) return@filter false
            if (filters.toDateIso != null && (effDate == null || effDate > filters.toDateIso)) return@filter false

            if (searchQuery.isNotBlank()) {
                val parsedCat = CourtTaxonomy.parseCategory(c.category)
                val firCombined = if (c.firNo.isNotBlank() && c.firYear.isNotBlank()) "${c.firNo}/${c.firYear}" else c.firNo
                val ok = UrduText.matchesQuery(
                    searchQuery,
                    c.caseNo,
                    c.firNo,
                    c.firYear,
                    firCombined,
                    c.offence,
                    c.category,
                    parsedCat.mainEn,
                    parsedCat.mainUr,
                    parsedCat.subEn,
                    parsedCat.subUr,
                    c.stage,
                    CourtTaxonomy.stageUrdu(c.stage),
                    c.titleEn,
                    c.titleUr,
                    c.clientName,
                    c.policeStation,
                    c.judgeName,
                    c.districtName,
                    c.tag,
                )
                if (!ok) return@filter false
            }
            true
        }.sortedWith(
            compareBy<CaseWithDetails> {
                if (it.caseEntity.status.contains("disposed", true)) 2
                else if (it.effectiveNextDate(today) == null) 1
                else 0
            }.thenBy { it.effectiveNextDate(today) ?: "9999-99-99" },
        )

        val categoryCounts = nonArchived
            .mapNotNull { CourtTaxonomy.parseCategory(it.caseEntity.category).mainEn.takeIf { m -> m.isNotBlank() } }
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .map { it.key to it.value }

        return FilteredCasesSummary(
            allCases = all,
            filteredCases = filtered,
            nextUpcomingCase = nextUpcoming,
            clashesByDate = clashes,
            stats = DiaryStats(
                todayCount = todayCount,
                tomorrowCount = tomorrowCount,
                weekCount = weekCount,
                totalActive = activePending.size,
                awaitedCount = awaitedCount,
                changedCount = changedCount,
                disposedCount = disposedCount,
                latestCheckedAt = latestChecked,
            ),
            alerts = alerts,
            categoryCounts = categoryCounts,
        )
    }
}
