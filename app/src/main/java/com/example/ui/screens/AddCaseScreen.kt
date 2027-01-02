package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.billing.EntitlementState
import com.example.core.CourtDate
import com.example.data.SettingsEntity
import com.example.network.CauseListRow
import com.example.network.SearchResultRow
import com.example.ui.components.CauseListImportPanel
import com.example.ui.components.DiaryCaptchaCard
import com.example.ui.components.DiaryCard
import com.example.ui.components.DiaryDistrictDropdown
import com.example.ui.components.DiaryNoticeBanner
import com.example.ui.components.DiaryNoticeTone
import com.example.ui.components.DiaryPrimaryButton
import com.example.ui.components.JudicialCurvedHeader
import com.example.ui.components.UnofficialDisclaimerFooter
import com.example.ui.state.AddCaseUiState
import com.example.ui.theme.WakeelColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddCaseScreen(
    uiState: AddCaseUiState,
    settings: SettingsEntity,
    existingCaseNos: Set<String> = emptySet(),
    entitlement: EntitlementState = EntitlementState(),
    activeCaseCount: Int = existingCaseNos.size,
    onOpenPlans: () -> Unit = {},
    onPrepare: () -> Unit,
    onDistrictSelected: (Int) -> Unit,
    onReloadCaptcha: () -> Unit,
    onResetSession: () -> Unit,
    onReloadJudges: (Int) -> Unit = {},
    onSearchOnline: (String, String, String, String, String) -> Unit,
    onSaveSearchResult: (SearchResultRow, String, String, String, (Long) -> Unit) -> Unit,
    onFetchCauseList: (districtId: Int, courtId: Int, dateIso: String, captchaAnswer: String) -> Unit = { _, _, _, _ -> },
    onClearFetchedCauseList: () -> Unit = {},
    onImportCauseListCases: (rows: List<CauseListRow>, districtId: Int, onComplete: (Int, Long?) -> Unit) -> Unit = { _, _, _ -> },
    onSaveManualCase: (Int, String, String, String, String, String, String, String, String, String, String, String, String, String, String, String, (Long) -> Unit) -> Unit,
    onCaseSaved: (Long) -> Unit,
    onBulkCasesSaved: (Int, Long?) -> Unit = { _, lastId -> if (lastId != null) onCaseSaved(lastId) },
    modifier: Modifier = Modifier,
) {
    val wc = WakeelColors
    val isUrdu = settings.language == "ur"
    LaunchedEffect(Unit) { onPrepare() }

    var entryMode by remember { mutableIntStateOf(0) }
    var searchMode by remember { mutableIntStateOf(0) }
    var stationExpanded by remember { mutableStateOf(false) }

    var caseNoInput by remember { mutableStateOf("") }
    var firNoInput by remember { mutableStateOf("") }
    var firYearInput by remember { mutableStateOf("2026") }
    var selectedStationId by remember { mutableStateOf("") }
    var selectedStationName by remember { mutableStateOf("") }
    var captchaInput by remember { mutableStateOf("") }

    var pendingPickRow by remember { mutableStateOf<SearchResultRow?>(null) }

    // Manual diary entry inputs
    var mCaseNo by remember { mutableStateOf("") }
    var mTitleEn by remember { mutableStateOf("") }
    var mTitleUr by remember { mutableStateOf("") }
    var mJudge by remember { mutableStateOf("") }
    var mStage by remember { mutableStateOf("Framing of Charge") }
    var mNextDate by remember { mutableStateOf(CourtDate.toDisplayDmy(CourtDate.addDays(CourtDate.todayIso(), 7))) }
    var mFirNo by remember { mutableStateOf("") }
    var mFirYear by remember { mutableStateOf("2026") }
    var mStation by remember { mutableStateOf("") }
    var mOffence by remember { mutableStateOf("") }
    var mCategory by remember { mutableStateOf("") }
    var mClientName by remember { mutableStateOf("") }
    var mClientPhone by remember { mutableStateOf("") }
    var mMySide by remember { mutableStateOf("") }
    var mNotes by remember { mutableStateOf("") }

    Column(modifier = modifier.fillMaxSize()) {
        JudicialCurvedHeader {
            Text(
                text = if (isUrdu) "نیا مقدمہ شامل کریں" else "Add a case",
                style = MaterialTheme.typography.displaySmall,
                color = Color.White,
            )
            Text(
                text = if (isUrdu) "صرف ایک بار — پھر بس ریفریش کریں۔" else "Only once. Then just refresh.",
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
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = entryMode == 0,
                        onClick = { entryMode = 0 },
                        shape = SegmentedButtonDefaults.itemShape(0, 2),
                        modifier = Modifier.testTag("add_mode_online"),
                    ) { Text("Court Portal") }
                    SegmentedButton(
                        selected = entryMode == 1,
                        onClick = { entryMode = 1 },
                        shape = SegmentedButtonDefaults.itemShape(1, 2),
                        modifier = Modifier.testTag("add_mode_manual"),
                    ) { Text("Manual Entry") }
                }
            }

            if (!entitlement.canAddUnlimitedCases && activeCaseCount >= (entitlement.maxCases ?: 25)) {
                item {
                    DiaryNoticeBanner(
                        title = if (isUrdu) "مفت پلان کی حد (${activeCaseCount}/${entitlement.maxCases ?: 25})" else "Free Plan Limit (${activeCaseCount}/${entitlement.maxCases ?: 25} cases)",
                        text = if (isUrdu) {
                            "آپ کے پاس 25 مفت کیسز کی حد مکمل ہو چکی ہے۔ تمام 36 اضلاع میں لامحدود مقدمات کے لیے ایڈووکیٹ پرو یا چیمبر پیک میں اپ گریڈ کریں۔"
                        } else {
                            "You have reached the 25-case limit on the Free plan. Upgrade to Advocate Pro or Chamber Pack for unlimited cases across all Punjab districts."
                        },
                        tone = DiaryNoticeTone.WARNING,
                        actionLabel = if (isUrdu) "اپ گریڈ کریں" else "Upgrade Plan",
                        onAction = onOpenPlans,
                    )
                }
            }

            item {
                Text("1. District", style = MaterialTheme.typography.labelLarge)
                Spacer(modifier = Modifier.height(6.dp))
                DiaryDistrictDropdown(
                    districts = uiState.districts,
                    selectedDistrictId = uiState.selectedDistrictId,
                    onSelect = { id ->
                        selectedStationId = ""
                        selectedStationName = ""
                        onDistrictSelected(id)
                    },
                )
            }

            if (entryMode == 0) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(
                            Triple(if (isUrdu) "کیس نمبر" else "Case No.", 0, "search_by_caseno_tab"),
                            Triple(if (isUrdu) "ایف آئی آر" else "FIR No.", 1, "search_by_fir_tab"),
                            Triple(if (isUrdu) "کاز لسٹ" else "Court List", 2, "search_by_court_list_tab"),
                        ).forEach { (label, idx, tag) ->
                            val selected = searchMode == idx
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .clickable {
                                        searchMode = idx
                                        if (idx == 2 && uiState.judges.isEmpty()) {
                                            onReloadJudges(uiState.selectedDistrictId)
                                        }
                                    }
                                    .testTag(tag),
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) wc.activeChipBg else MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, if (selected) wc.activeChipBorder else MaterialTheme.colorScheme.outline),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        ),
                                        color = if (selected) wc.activeChipText else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }

                if (searchMode == 2) {
                    item {
                        CauseListImportPanel(
                            uiState = uiState,
                            existingCaseNos = existingCaseNos,
                            isUrdu = isUrdu,
                            onReloadCaptcha = onReloadCaptcha,
                            onResetSession = onResetSession,
                            onReloadJudges = onReloadJudges,
                            onFetchCauseList = onFetchCauseList,
                            onClearFetchedList = onClearFetchedCauseList,
                            onImportSelected = { rows, districtId ->
                                onImportCauseListCases(rows, districtId, onBulkCasesSaved)
                            },
                        )
                    }
                } else {
                    if (searchMode == 0) {
                        item {
                            Text("2. Case number", style = MaterialTheme.typography.labelLarge)
                            Spacer(modifier = Modifier.height(6.dp))
                            OutlinedTextField(
                                value = caseNoInput,
                                onValueChange = { caseNoInput = it },
                                placeholder = { Text("e.g. 299453326") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth().testTag("case_no_input"),
                            )
                        }
                    } else {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    OutlinedTextField(
                                        value = firNoInput,
                                        onValueChange = { firNoInput = it },
                                        label = { Text("FIR No.") },
                                        placeholder = { Text("968") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        singleLine = true,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.weight(1f),
                                    )
                                    OutlinedTextField(
                                        value = firYearInput,
                                        onValueChange = { firYearInput = it },
                                        label = { Text("Year") },
                                        placeholder = { Text("2026") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        singleLine = true,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.weight(0.75f),
                                    )
                                }
                                ExposedDropdownMenuBox(
                                    expanded = stationExpanded,
                                    onExpandedChange = { stationExpanded = !stationExpanded },
                                ) {
                                    OutlinedTextField(
                                        value = selectedStationName.ifEmpty {
                                            if (uiState.isLoadingStations) "Loading police stations..." else "Select Police Station"
                                        },
                                        onValueChange = {},
                                        readOnly = true,
                                        label = { Text("Police Station") },
                                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = stationExpanded) },
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
                                    )
                                    ExposedDropdownMenu(expanded = stationExpanded, onDismissRequest = { stationExpanded = false }) {
                                        uiState.policeStations.forEach { ps ->
                                            DropdownMenuItem(
                                                text = { Text(ps.nameEng) },
                                                onClick = {
                                                    selectedStationId = ps.id.toString()
                                                    selectedStationName = ps.nameEng
                                                    stationExpanded = false
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item {
                        DiaryCaptchaCard(
                            title = "3. Verify court captcha",
                            question = uiState.captchaQuestion,
                            isLoading = uiState.isLoadingCaptcha,
                            answer = captchaInput,
                            onAnswerChange = { captchaInput = it },
                            hasActiveSession = uiState.hasActiveSession,
                            cookieCount = uiState.cookieCount,
                            onReload = {
                                captchaInput = ""
                                onReloadCaptcha()
                            },
                            onResetSession = {
                                captchaInput = ""
                                onResetSession()
                            },
                        )
                    }

                    uiState.errorMessage?.let { err ->
                        item {
                            DiaryNoticeBanner(text = err, tone = DiaryNoticeTone.DANGER)
                        }
                    }

                    item {
                        DiaryPrimaryButton(
                            text = "Find my case",
                            loadingText = if (uiState.isSavingDetail) "Fetching full history..." else "Searching court portal...",
                            isLoading = uiState.isSearching || uiState.isSavingDetail,
                            onClick = {
                                if (searchMode == 0) {
                                    onSearchOnline(caseNoInput, "", "", "", captchaInput)
                                } else {
                                    onSearchOnline("", firNoInput, firYearInput, selectedStationId, captchaInput)
                                }
                            },
                            modifier = Modifier.testTag("search_case_button"),
                        )
                    }

                    item {
                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            TextButton(onClick = { entryMode = 1 }) {
                                Text("Court website offline? Add manually from register")
                            }
                        }
                    }

                    uiState.searchResults?.let { rows ->
                        if (rows.isNotEmpty()) {
                            item {
                                Text("Tap your case to save it:", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                            }
                            items(rows) { row ->
                                DiaryCard(
                                    borderColor = wc.accent,
                                    onClick = { pendingPickRow = row },
                                ) {
                                    Text(row.titleEn, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                                    Text("Case #${row.caseNo} · ${row.category} · ${row.firInfo}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text("${row.judgeName} ${row.judgeDesignation}", style = MaterialTheme.typography.bodySmall)
                                    Text("${row.stage} · ${row.nextOrDecisionDateRaw}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }
            } else {
                item {
                    DiaryCard {
                        Text("Register / Manual Diary Entry", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                        OutlinedTextField(value = mCaseNo, onValueChange = { mCaseNo = it }, label = { Text("Case No. (e.g. 299453326)") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("manual_caseno_input"))
                        OutlinedTextField(value = mTitleEn, onValueChange = { mTitleEn = it }, label = { Text("Case title (English) *") }, placeholder = { Text("State vs Muhammad Ali") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("manual_title_en_input"))
                        OutlinedTextField(value = mTitleUr, onValueChange = { mTitleUr = it }, label = { Text("Case title (Urdu, optional)") }, placeholder = { Text("سرکار بنام محمد علی") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = mNextDate, onValueChange = { mNextDate = it }, label = { Text("Next hearing date (DD-MM-YYYY)") }, placeholder = { Text("08-01-2027") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("manual_date_input"))
                        OutlinedTextField(value = mJudge, onValueChange = { mJudge = it }, label = { Text("Judge / Court name") }, placeholder = { Text("Ms. Raheela Umar, AD&SJ, Gujjar Khan") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = mStage, onValueChange = { mStage = it }, label = { Text("Stage") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = mFirNo, onValueChange = { mFirNo = it }, label = { Text("FIR No.") }, singleLine = true, modifier = Modifier.weight(1f))
                            OutlinedTextField(value = mFirYear, onValueChange = { mFirYear = it }, label = { Text("Year") }, singleLine = true, modifier = Modifier.weight(0.75f))
                        }
                        OutlinedTextField(value = mStation, onValueChange = { mStation = it }, label = { Text("Police Station") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = mOffence, onValueChange = { mOffence = it }, label = { Text("Offence / Section") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = mCategory, onValueChange = { mCategory = it }, label = { Text("Category") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = mClientName, onValueChange = { mClientName = it }, label = { Text("Client name (private)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = mClientPhone, onValueChange = { mClientPhone = it }, label = { Text("Client phone (private)") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = mMySide, onValueChange = { mMySide = it }, label = { Text("My side (e.g. Defence / Petitioner)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = mNotes, onValueChange = { mNotes = it }, label = { Text("Notes") }, maxLines = 3, modifier = Modifier.fillMaxWidth())
                    }
                }

                uiState.errorMessage?.let { err ->
                    item { DiaryNoticeBanner(text = err, tone = DiaryNoticeTone.DANGER) }
                }

                item {
                    DiaryPrimaryButton(
                        text = "Save to diary",
                        icon = Icons.Default.CheckCircle,
                        onClick = {
                            onSaveManualCase(
                                uiState.selectedDistrictId,
                                mCaseNo, mTitleEn, mTitleUr, mJudge, mStage, mNextDate,
                                mFirNo, mFirYear, mStation, mOffence, mCategory,
                                mClientName, mClientPhone, mMySide, mNotes,
                                onCaseSaved,
                            )
                        },
                        modifier = Modifier.testTag("save_manual_case_button"),
                    )
                }
            }

            item { UnofficialDisclaimerFooter(isUrdu = isUrdu) }
        }
    }

    pendingPickRow?.let { picked ->
        var clientName by remember { mutableStateOf("") }
        var clientPhone by remember { mutableStateOf("") }
        var mySide by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { pendingPickRow = null },
            title = { Text("Save ${picked.titleEn}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Optional private client details (never sent to any website):",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(value = clientName, onValueChange = { clientName = it }, label = { Text("Client name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = clientPhone, onValueChange = { clientPhone = it }, label = { Text("Client phone") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = mySide, onValueChange = { mySide = it }, label = { Text("My side") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                DiaryPrimaryButton(
                    text = "Save Case",
                    onClick = {
                        pendingPickRow = null
                        onSaveSearchResult(picked, clientName, clientPhone, mySide, onCaseSaved)
                    },
                    modifier = Modifier.fillMaxWidth(0.55f),
                )
            },
            dismissButton = {
                OutlinedButton(onClick = { pendingPickRow = null }) { Text("Cancel") }
            },
        )
    }
}
