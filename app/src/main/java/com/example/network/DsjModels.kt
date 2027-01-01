package com.example.network

data class DistrictOption(
    val id: Int,
    val name: String,
)

data class PoliceStationOption(
    val id: Int,
    val nameEng: String,
)

data class JudgeOption(
    val courtId: Int,
    val nameEng: String,
)

data class HomePageData(
    val districts: List<DistrictOption>,
    val searchCaptchaQuestion: String?,
    val causeListCaptchaQuestion: String?,
    val hasActiveSession: Boolean = false,
    val cookieCount: Int = 0,
)

data class SearchResultRow(
    val caseNo: String,
    val uuid: String,
    val titleEn: String,
    val category: String,
    val firInfo: String,
    val policeStation: String,
    val judgeName: String,
    val judgeDesignation: String,
    val stage: String,
    val nextOrDecisionDateIso: String?,
    val nextOrDecisionDateRaw: String,
)

data class HearingRow(
    val srNo: Int,
    val dateIso: String,
    val dateRaw: String,
    val judgeName: String,
    val stage: String,
    val shortOrder: String,
)

data class DisposalRow(
    val decidedBy: String,
    val decisionDateIso: String?,
    val decisionDateRaw: String,
    val decisionType: String,
    val result: String,
    val shortOrder: String,
)

data class CaseDetailData(
    val caseNo: String,
    val titleEn: String,
    val titleUr: String,
    val status: String,
    val institutionNo: String,
    val institutionDateIso: String?,
    val category: String,
    val firNo: String,
    val firYear: String,
    val policeStation: String,
    val offence: String,
    val currentJudgeName: String,
    val currentStage: String,
    val nextDateIso: String?,
    val isDateAwaited: Boolean,
    val hearings: List<HearingRow>,
    val disposal: DisposalRow?,
)

data class CauseListRow(
    val serialNo: Int,
    val caseNo: String,
    val uuid: String,
    val titleUr: String,
    val offence: String,
    val firInfo: String,
    val policeStationUr: String,
    val institutionDateIso: String?,
    val todayProceedingUr: String,
    val nextProceedingUr: String,
    val nextDateIso: String?,
    val categoryUr: String,
)

data class CauseListData(
    val dateIso: String?,
    val judgeHeadingUr: String,
    val courtHeadingUr: String,
    val rows: List<CauseListRow>,
)

sealed interface NetworkResult<out T> {
    data class Success<T>(val data: T) : NetworkResult<T>
    data class Error(
        val type: NetworkErrorType,
        val message: String,
    ) : NetworkResult<Nothing>
}

enum class NetworkErrorType {
    OFFLINE,
    TIMEOUT,
    INVALID_CAPTCHA,
    PARSE_FAILED,
    CASE_MISMATCH,
    HTTP_ERROR,
    RATE_LIMITED,
}
