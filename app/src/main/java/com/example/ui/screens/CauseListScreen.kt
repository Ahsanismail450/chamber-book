package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.core.CourtDate
import com.example.core.PunjabDistricts
import com.example.data.SettingsEntity
import com.example.ui.components.DiaryCaptchaCard
import com.example.ui.components.DiaryDistrictDropdown
import com.example.ui.components.DiaryNoticeBanner
import com.example.ui.components.DiaryNoticeTone
import com.example.ui.components.DiaryPrimaryButton
import com.example.ui.components.JudicialCurvedHeader
import com.example.ui.components.UnofficialDisclaimerFooter
import com.example.ui.state.CauseListLookupState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CauseListScreen(
    uiState: CauseListLookupState,
    settings: SettingsEntity,
    onPrepare: (Int, Boolean) -> Unit,
    onFetch: (Int, Int, String, String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isUrdu = settings.language == "ur"
    var districtId by remember { mutableIntStateOf(settings.lastDistrictId) }
    var judgeExpanded by remember { mutableStateOf(false) }
    var selectedCourtId by remember { mutableIntStateOf(-1) }
    var selectedJudgeName by remember { mutableStateOf("") }
    var dateInput by remember { mutableStateOf(CourtDate.toDisplayDmy(CourtDate.todayIso())) }
    var captchaAnswer by remember { mutableStateOf("") }

    LaunchedEffect(districtId) {
        selectedCourtId = -1
        selectedJudgeName = ""
        onPrepare(districtId, false)
    }

    Column(modifier = modifier.fillMaxSize()) {
        JudicialCurvedHeader(showBackButton = true, onBackClick = onBack) {
            Text("Cause List Serial #", style = MaterialTheme.typography.displaySmall, color = Color.White)
            Text(
                "Check today's serial number for your saved cases only.",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.72f),
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                DiaryDistrictDropdown(
                    districts = PunjabDistricts.defaultList,
                    selectedDistrictId = districtId,
                    label = "District",
                    onSelect = { districtId = it },
                )
            }

            item {
                ExposedDropdownMenuBox(
                    expanded = judgeExpanded,
                    onExpandedChange = { judgeExpanded = !judgeExpanded },
                ) {
                    OutlinedTextField(
                        value = selectedJudgeName.ifEmpty {
                            if (uiState.isLoadingJudges) "Loading courts..." else "Select Judge / Court"
                        },
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Court") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = judgeExpanded) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
                    )
                    ExposedDropdownMenu(expanded = judgeExpanded, onDismissRequest = { judgeExpanded = false }) {
                        uiState.judges.forEach { j ->
                            DropdownMenuItem(
                                text = { Text(j.nameEng) },
                                onClick = {
                                    selectedCourtId = j.courtId
                                    selectedJudgeName = j.nameEng
                                    judgeExpanded = false
                                },
                            )
                        }
                    }
                }
            }

            item {
                OutlinedTextField(
                    value = dateInput,
                    onValueChange = { dateInput = it },
                    label = { Text("Cause list date (DD-MM-YYYY)") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            item {
                DiaryCaptchaCard(
                    title = "Cause list captcha",
                    question = uiState.captchaQuestion,
                    isLoading = uiState.isLoadingCaptcha,
                    answer = captchaAnswer,
                    onAnswerChange = { captchaAnswer = it },
                    hasActiveSession = uiState.hasActiveSession,
                    cookieCount = uiState.cookieCount,
                    onReload = {
                        captchaAnswer = ""
                        onPrepare(districtId, false)
                    },
                    onResetSession = {
                        captchaAnswer = ""
                        onPrepare(districtId, true)
                    },
                    inputTestTag = "causelist_captcha_input",
                    reloadTestTag = "causelist_reload_captcha",
                )
            }

            uiState.errorMessage?.let { err ->
                item { DiaryNoticeBanner(text = err, tone = DiaryNoticeTone.DANGER) }
            }

            uiState.resultMessage?.let { ok ->
                item { DiaryNoticeBanner(text = ok, tone = DiaryNoticeTone.SUCCESS) }
            }

            item {
                DiaryPrimaryButton(
                    text = "Check my serial numbers",
                    loadingText = "Checking cause list...",
                    enabled = selectedCourtId > 0,
                    isLoading = uiState.isFetching,
                    onClick = {
                        val dateIso = CourtDate.parseToIso(dateInput) ?: CourtDate.todayIso()
                        if (selectedCourtId > 0) {
                            onFetch(districtId, selectedCourtId, dateIso, captchaAnswer)
                        }
                    },
                )
            }

            item { UnofficialDisclaimerFooter(isUrdu = isUrdu) }
        }
    }
}
