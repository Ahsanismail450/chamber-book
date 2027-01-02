package com.example.ui.state

import com.example.data.CaseWithDetails
import com.example.network.CauseListData
import com.example.network.DistrictOption
import com.example.network.JudgeOption
import com.example.network.PoliceStationOption
import com.example.network.SearchResultRow

enum class QuickFilter(val labelEn: String, val labelUr: String) {
    ALL_UPCOMING("All upcoming", "تمام آئندہ"),
    TODAY("Today", "آج"),
    TOMORROW("Tomorrow", "کل"),
    THIS_WEEK("Next 7 days", "اگلے 7 دن"),
    AWAITED("Date awaited", "تاریخ منتظر"),
    CHANGED("Changed", "تبدیل شدہ"),
    DISPOSED("Disposed", "فیصلہ شدہ"),
}

data class CaseFilters(
    val searchQuery: String = "",
    val quickFilter: QuickFilter = QuickFilter.ALL_UPCOMING,
    val district: String? = null,
    val judge: String? = null,
    val stage: String? = null,
    val status: String? = null,
    val policeStation: String? = null,
    val category: String? = null,
    val mainCategory: String? = null,
    val subCategory: String? = null,
    val tag: String? = null,
    val fromDateIso: String? = null,
    val toDateIso: String? = null,
    val includeArchived: Boolean = false,
) {
    val activeFacetCount: Int
        get() = listOfNotNull(
            district, judge, stage, status, policeStation,
            category, mainCategory, subCategory, tag, fromDateIso, toDateIso,
        ).size + if (includeArchived) 1 else 0
}

data class RefreshProgress(
    val isRunning: Boolean = false,
    val current: Int = 0,
    val total: Int = 0,
    val currentCaseNo: String = "",
    val succeeded: Int = 0,
    val failed: Int = 0,
)

data class DayClash(
    val dateIso: String,
    val courts: List<String>,
    val caseCount: Int,
)

data class AddCaseUiState(
    val isLoadingCaptcha: Boolean = false,
    val captchaQuestion: String? = null,
    val hasActiveSession: Boolean = false,
    val cookieCount: Int = 0,
    val districts: List<DistrictOption> = emptyList(),
    val selectedDistrictId: Int = 30,
    val policeStations: List<PoliceStationOption> = emptyList(),
    val isLoadingStations: Boolean = false,
    val isSearching: Boolean = false,
    val searchResults: List<SearchResultRow>? = null,
    val isSavingDetail: Boolean = false,
    val errorMessage: String? = null,
    val lastSavedCaseId: Long? = null,
    // 3rd Entry Mode: Import directly from Court Cause List (District + Judge + Date)
    val judges: List<JudgeOption> = emptyList(),
    val isLoadingJudges: Boolean = false,
    val causeListCaptchaQuestion: String? = null,
    val isFetchingCauseList: Boolean = false,
    val fetchedCauseList: CauseListData? = null,
    val causeListError: String? = null,
    val bulkSaveCurrent: Int = 0,
    val bulkSaveTotal: Int = 0,
)

data class CauseListLookupState(
    val isLoadingCaptcha: Boolean = false,
    val captchaQuestion: String? = null,
    val hasActiveSession: Boolean = false,
    val cookieCount: Int = 0,
    val judges: List<JudgeOption> = emptyList(),
    val isLoadingJudges: Boolean = false,
    val isFetching: Boolean = false,
    val resultMessage: String? = null,
    val errorMessage: String? = null,
)

data class DiaryStats(
    val todayCount: Int = 0,
    val tomorrowCount: Int = 0,
    val weekCount: Int = 0,
    val totalActive: Int = 0,
    val awaitedCount: Int = 0,
    val changedCount: Int = 0,
    val disposedCount: Int = 0,
    val latestCheckedAt: Long = 0L,
)

enum class AlertSeverity { CRITICAL, WARNING, INFO }

enum class AlertAction { NONE, OPEN_CASE, REFRESH_ALL, OPEN_SETTINGS }

data class InternalAlert(
    val id: String,
    val title: String,
    val message: String,
    val severity: AlertSeverity,
    val caseId: Long? = null,
    val actionLabel: String? = null,
    val actionType: AlertAction = AlertAction.NONE,
)

data class FilteredCasesSummary(
    val allCases: List<CaseWithDetails> = emptyList(),
    val filteredCases: List<CaseWithDetails> = emptyList(),
    val nextUpcomingCase: CaseWithDetails? = null,
    val clashesByDate: Map<String, DayClash> = emptyMap(),
    val stats: DiaryStats = DiaryStats(),
    val alerts: List<InternalAlert> = emptyList(),
    val categoryCounts: List<Pair<String, Int>> = emptyList(),
)
