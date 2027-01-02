package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.CourtDate
import com.example.core.UrduText
import com.example.network.CauseListData
import com.example.network.CauseListRow
import com.example.ui.state.AddCaseUiState
import com.example.ui.theme.UrduSubtitleStyle
import com.example.ui.theme.WakeelColors

private enum class CauseListStatusFilter(val labelEn: String, val labelUr: String) {
    ALL("All", "تمام"),
    PENDING("Pending", "زیر سماعت"),
    TRANSFERRED("Transferred", "ٹرانسفر"),
    DISPOSED("Disposed", "فیصلہ شد"),
}

private fun classifyCauseListStatus(row: CauseListRow): CauseListStatusFilter {
    val nextProc = row.nextProceedingUr.trim()
    val todayProc = row.todayProceedingUr.trim()
    return when {
        nextProc.contains("فیصلہ") || todayProc.contains("فیصلہ") ||
            nextProc.contains("خارج") || nextProc.contains("منظور") -> CauseListStatusFilter.DISPOSED
        nextProc.contains("ٹرانسفر") || todayProc.contains("ٹرانسفر") ||
            nextProc.contains("منتقل") -> CauseListStatusFilter.TRANSFERRED
        else -> CauseListStatusFilter.PENDING
    }
}

/**
 * 3rd case entry flow inside AddCaseScreen: allows lawyers who don't know a case number
 * to fetch a court's daily cause list by District + Judge + Wheel Calendar Date,
 * filter/search by party name, FIR, offence/article (e.g. 462J/109, 9(1)3C, CNSA),
 * category or status, and multi-select cases to import with their court UUIDs.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CauseListImportPanel(
    uiState: AddCaseUiState,
    existingCaseNos: Set<String>,
    isUrdu: Boolean,
    onReloadCaptcha: () -> Unit,
    onResetSession: () -> Unit,
    onReloadJudges: (Int) -> Unit,
    onFetchCauseList: (districtId: Int, courtId: Int, dateIso: String, captchaAnswer: String) -> Unit,
    onClearFetchedList: () -> Unit,
    onImportSelected: (rows: List<CauseListRow>, districtId: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val wc = WakeelColors
    val todayIso = remember { CourtDate.todayIso() }
    val currentYear = remember(todayIso) { todayIso.take(4).toIntOrNull() ?: 2027 }
    val yearRange = remember(currentYear) { (currentYear - 1)..(currentYear + 1) }

    var judgeExpanded by remember { mutableStateOf(false) }
    var selectedCourtId by remember(uiState.selectedDistrictId) { mutableIntStateOf(0) }
    var selectedJudgeName by remember(uiState.selectedDistrictId) { mutableStateOf("") }
    var selectedDateIso by remember { mutableStateOf(todayIso) }
    var showWheelPicker by remember { mutableStateOf(true) }
    var captchaAnswer by remember { mutableStateOf("") }

    // Default to first judge when list loads for the selected district
    LaunchedEffect(uiState.judges) {
        if (selectedCourtId == 0 && uiState.judges.isNotEmpty()) {
            selectedCourtId = uiState.judges.first().courtId
            selectedJudgeName = uiState.judges.first().nameEng
        }
    }

    val fetched: CauseListData? = uiState.fetchedCauseList

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (fetched == null || fetched.rows.isEmpty()) {
            // STEP 2: Judge / Court Selector
            DiaryCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (isUrdu) "2. عدالت / جج منتخب کریں" else "2. Select Court / Judge",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    )
                    if (uiState.judges.isEmpty() && !uiState.isLoadingJudges) {
                        TextButton(onClick = { onReloadJudges(uiState.selectedDistrictId) }) {
                            Text(if (isUrdu) "لوڈ کریں" else "Reload")
                        }
                    }
                }
                ExposedDropdownMenuBox(
                    expanded = judgeExpanded,
                    onExpandedChange = { if (uiState.judges.isNotEmpty()) judgeExpanded = !judgeExpanded },
                ) {
                    OutlinedTextField(
                        value = selectedJudgeName.ifEmpty {
                            when {
                                uiState.isLoadingJudges -> if (isUrdu) "عدالتیں لوڈ ہو رہی ہیں..." else "Loading courts..."
                                uiState.judges.isEmpty() -> if (isUrdu) "کوئی عدالت نہیں ملی" else "No courts loaded — tap Reload"
                                else -> if (isUrdu) "عدالت منتخب کریں" else "Select Court / Judge"
                            }
                        },
                        onValueChange = {},
                        readOnly = true,
                        leadingIcon = { Icon(Icons.Default.Gavel, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = judgeExpanded) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth()
                            .testTag("cause_list_judge_dropdown"),
                    )
                    ExposedDropdownMenu(
                        expanded = judgeExpanded,
                        onDismissRequest = { judgeExpanded = false },
                        modifier = Modifier.heightIn(max = 320.dp),
                    ) {
                        uiState.judges.forEach { judge ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = judge.nameEng,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                onClick = {
                                    selectedCourtId = judge.courtId
                                    selectedJudgeName = judge.nameEng
                                    judgeExpanded = false
                                },
                            )
                        }
                    }
                }
            }

            // STEP 3: Mandatory iPhone-style Wheel Calendar Date Selector
            DiaryCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showWheelPicker = !showWheelPicker }
                        .padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.CalendarMonth,
                            contentDescription = null,
                            tint = wc.accent,
                            modifier = Modifier.size(20.dp),
                        )
                        Column {
                            Text(
                                text = if (isUrdu) "3. کاز لسٹ کی تاریخ" else "3. Cause List Date",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            )
                            Text(
                                text = CourtDate.toDisplayDmy(selectedDateIso),
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.primary,
                                ),
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = wc.accentSoft,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = if (showWheelPicker) {
                                    if (isUrdu) "چھپائیں" else "Hide"
                                } else {
                                    if (isUrdu) "تبدیل کریں" else "Change"
                                },
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = wc.accentSoftText,
                            )
                            Icon(
                                imageVector = if (showWheelPicker) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = null,
                                tint = wc.accentSoftText,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }

                // Quick date chips
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(
                        CourtDate.addDays(todayIso, -1) to (if (isUrdu) "گزشتہ" else "Yesterday"),
                        todayIso to (if (isUrdu) "آج" else "Today"),
                        CourtDate.addDays(todayIso, 1) to (if (isUrdu) "کل" else "Tomorrow"),
                    ).forEach { (iso, label) ->
                        val active = selectedDateIso == iso
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clickable { selectedDateIso = iso },
                            shape = RoundedCornerShape(12.dp),
                            color = if (active) wc.activeChipBg else MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(
                                1.dp,
                                if (active) wc.activeChipBorder else MaterialTheme.colorScheme.outlineVariant,
                            ),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    ),
                                    color = if (active) wc.activeChipText else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }

                AnimatedVisibility(
                    visible = showWheelPicker,
                    enter = expandVertically(),
                    exit = shrinkVertically(),
                ) {
                    IosWheelCalendarCard(
                        selectedDateIso = selectedDateIso,
                        yearRange = yearRange,
                        hearingCountsByDate = emptyMap(),
                        clashDates = emptySet(),
                        isUrdu = isUrdu,
                        onDateSelected = { selectedDateIso = it },
                    )
                }
            }

            // STEP 4: Cause List Captcha (manual only — never auto-solved)
            DiaryCaptchaCard(
                title = if (isUrdu) "4. کاز لسٹ کیپچا حل کریں" else "4. Verify cause list captcha",
                question = uiState.causeListCaptchaQuestion ?: uiState.captchaQuestion,
                isLoading = uiState.isLoadingCaptcha,
                answer = captchaAnswer,
                onAnswerChange = { captchaAnswer = it },
                hasActiveSession = uiState.hasActiveSession,
                cookieCount = uiState.cookieCount,
                onReload = {
                    captchaAnswer = ""
                    onReloadCaptcha()
                },
                onResetSession = {
                    captchaAnswer = ""
                    onResetSession()
                },
            )

            uiState.causeListError?.let { err ->
                DiaryNoticeBanner(text = err, tone = DiaryNoticeTone.DANGER)
            }

            DiaryPrimaryButton(
                text = if (isUrdu) "کاز لسٹ تلاش کریں" else "Fetch Court Cause List",
                loadingText = if (isUrdu) "کاز لسٹ لوڈ ہو رہی ہے..." else "Loading court cause list...",
                isLoading = uiState.isFetchingCauseList,
                onClick = {
                    onFetchCauseList(
                        uiState.selectedDistrictId,
                        selectedCourtId,
                        selectedDateIso,
                        captchaAnswer,
                    )
                },
                modifier = Modifier.testTag("fetch_cause_list_import_button"),
            )
        } else {
            // RESULTS: Searchable, Filterable, Multi-Select Cause List Cards
            CauseListResultsBrowser(
                causeList = fetched,
                judgeName = selectedJudgeName,
                dateIso = fetched.dateIso ?: selectedDateIso,
                existingCaseNos = existingCaseNos,
                isUrdu = isUrdu,
                isSaving = uiState.isSavingDetail,
                saveCurrent = uiState.bulkSaveCurrent,
                saveTotal = uiState.bulkSaveTotal,
                errorMessage = uiState.causeListError,
                onChangeQuery = {
                    captchaAnswer = ""
                    onClearFetchedList()
                    onReloadCaptcha()
                },
                onImportSelected = { selectedRows ->
                    onImportSelected(selectedRows, uiState.selectedDistrictId)
                },
            )
        }
    }
}

@Composable
private fun CauseListResultsBrowser(
    causeList: CauseListData,
    judgeName: String,
    dateIso: String,
    existingCaseNos: Set<String>,
    isUrdu: Boolean,
    isSaving: Boolean,
    saveCurrent: Int,
    saveTotal: Int,
    errorMessage: String?,
    onChangeQuery: () -> Unit,
    onImportSelected: (List<CauseListRow>) -> Unit,
) {
    val wc = WakeelColors
    var searchText by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf(CauseListStatusFilter.ALL) }
    var selectedCategory by remember { mutableStateOf<String?>(null) }

    // Selection keyed by unique caseNo (fallback to uuid/serial)
    val selectedMap = remember(causeList) { mutableStateMapOf<String, CauseListRow>() }

    val categories = remember(causeList.rows) {
        causeList.rows
            .map { it.categoryUr.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
    }

    val filteredRows = remember(causeList.rows, searchText, statusFilter, selectedCategory) {
        causeList.rows.filter { row ->
            val matchesStatus = statusFilter == CauseListStatusFilter.ALL ||
                classifyCauseListStatus(row) == statusFilter
            if (!matchesStatus) return@filter false

            val matchesCat = selectedCategory == null || row.categoryUr.trim() == selectedCategory
            if (!matchesCat) return@filter false

            if (searchText.isBlank()) return@filter true
            UrduText.matchesQuery(
                searchText,
                row.caseNo,
                row.titleUr,
                row.offence,
                row.firInfo,
                row.policeStationUr,
                row.categoryUr,
                row.todayProceedingUr,
                row.nextProceedingUr,
                row.serialNo.toString(),
            )
        }
    }

    val rowKey: (CauseListRow) -> String = { row ->
        row.caseNo.ifBlank { row.uuid.ifBlank { "sr_${row.serialNo}" } }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Header Summary Card
        DiaryCard(
            containerColor = wc.accentSoft,
            borderColor = wc.accentBorder,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = judgeName.ifBlank { causeList.judgeHeadingUr.ifBlank { "Court Cause List" } },
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = wc.accentSoftText,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${CourtDate.toDisplayDmy(dateIso)} · ${causeList.rows.size} ${if (isUrdu) "مقدمات" else "cases listed"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = wc.accentSoftText.copy(alpha = 0.85f),
                    )
                }
                OutlinedButton(
                    onClick = onChangeQuery,
                    enabled = !isSaving,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.height(48.dp),
                ) {
                    Text(if (isUrdu) "تبدیل" else "Change", maxLines = 1)
                }
            }
        }

        // Instant Search Bar (Party, Case #, FIR, Offence/Article like 462J/109, 9(1)3C, CNSA)
        OutlinedTextField(
            value = searchText,
            onValueChange = { searchText = it },
            placeholder = {
                Text(
                    text = if (isUrdu) "نام، کیس نمبر، دفعہ 9(1)3C، 462J یا تھانہ تلاش کریں" else "Search name, case #, FIR, 9(1)3C, 462J/109, CNSA...",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            trailingIcon = {
                if (searchText.isNotEmpty()) {
                    IconButton(onClick = { searchText = "" }) {
                        Icon(Icons.Default.Close, contentDescription = "Clear search")
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = wc.searchFieldBg,
                unfocusedContainerColor = wc.searchFieldBg,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("cause_list_search_input"),
        )

        // Status Filter Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CauseListStatusFilter.entries.forEach { st ->
                val active = statusFilter == st
                val count = if (st == CauseListStatusFilter.ALL) {
                    causeList.rows.size
                } else {
                    causeList.rows.count { classifyCauseListStatus(it) == st }
                }
                if (st == CauseListStatusFilter.ALL || count > 0) {
                    FilterChip(
                        selected = active,
                        onClick = { statusFilter = st },
                        label = { Text("${if (isUrdu) st.labelUr else st.labelEn} ($count)", maxLines = 1) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = wc.activeChipBg,
                            selectedLabelColor = wc.activeChipText,
                        ),
                    )
                }
            }
        }

        // Dynamic Urdu Category Filter Pills
        if (categories.size > 1) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FilterChip(
                    selected = selectedCategory == null,
                    onClick = { selectedCategory = null },
                    label = { Text(if (isUrdu) "تمام اقسام" else "All Categories", maxLines = 1) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = wc.accentSoft,
                        selectedLabelColor = wc.accentSoftText,
                    ),
                )
                categories.forEach { cat ->
                    val active = selectedCategory == cat
                    FilterChip(
                        selected = active,
                        onClick = { selectedCategory = if (active) null else cat },
                        label = {
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                Text(cat, maxLines = 1)
                            }
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = wc.accentSoft,
                            selectedLabelColor = wc.accentSoftText,
                        ),
                    )
                }
            }
        }

        // Selected Cases Removable Pills Strip + Select All Filtered / Clear
        DiaryCard(
            contentPadding = PaddingValues(12.dp),
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (isUrdu) {
                        "منتخب مقدمات: ${selectedMap.size}"
                    } else {
                        "Selected: ${selectedMap.size} · Showing ${filteredRows.size}"
                    },
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        enabled = !isSaving && filteredRows.isNotEmpty(),
                        onClick = {
                            filteredRows.forEach { r ->
                                if (r.uuid.isNotBlank()) selectedMap[rowKey(r)] = r
                            }
                        },
                    ) {
                        Text(if (isUrdu) "سب منتخب" else "Select All")
                    }
                    if (selectedMap.isNotEmpty()) {
                        TextButton(
                            enabled = !isSaving,
                            onClick = { selectedMap.clear() },
                        ) {
                            Text(if (isUrdu) "صاف کریں" else "Clear", color = wc.dangerText)
                        }
                    }
                }
            }

            if (selectedMap.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    selectedMap.values.forEach { picked ->
                        val key = rowKey(picked)
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = wc.activeChipBg,
                            modifier = Modifier
                                .height(36.dp)
                                .clickable(enabled = !isSaving) { selectedMap.remove(key) },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Text(
                                    text = "#${picked.serialNo} · ${picked.caseNo.ifBlank { picked.titleUr.take(10) }}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = wc.activeChipText,
                                    maxLines = 1,
                                )
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Remove selection",
                                    tint = wc.activeChipText,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Progress bar while sequentially fetching /casedetail/{uuid}
            if (isSaving && saveTotal > 0) {
                LinearProgressIndicator(
                    progress = { (saveCurrent.toFloat() / saveTotal.toFloat()).coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = wc.accent,
                )
                Text(
                    text = if (isUrdu) {
                        "محفوظ ہو رہا ہے: $saveCurrent / $saveTotal (UUID کے ساتھ)..."
                    } else {
                        "Importing $saveCurrent of $saveTotal with court UUID..."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            DiaryPrimaryButton(
                text = if (selectedMap.isEmpty()) {
                    if (isUrdu) "نیچے سے مقدمات منتخب کریں" else "Tap cases below to select"
                } else {
                    if (isUrdu) "منتخب (${selectedMap.size}) مقدمات محفوظ کریں" else "Save Selected (${selectedMap.size}) Cases"
                },
                loadingText = if (saveTotal > 0) "Importing $saveCurrent / $saveTotal..." else "Saving cases...",
                icon = Icons.Default.CheckCircle,
                enabled = selectedMap.isNotEmpty() && !isSaving,
                isLoading = isSaving,
                onClick = { onImportSelected(selectedMap.values.toList()) },
                modifier = Modifier.testTag("import_selected_cause_list_button"),
            )
        }

        errorMessage?.let { err ->
            DiaryNoticeBanner(text = err, tone = DiaryNoticeTone.WARNING)
        }

        if (filteredRows.isEmpty()) {
            DiaryNoticeBanner(
                text = if (isUrdu) "فلٹر کے مطابق کوئی مقدمہ نہیں ملا۔" else "No listed cases match your search or filters.",
                tone = DiaryNoticeTone.INFO,
            )
        } else {
            // Clean scrollable cards representing every row in the fetched cause list
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                filteredRows.forEach { row ->
                    val key = rowKey(row)
                    val isSelected = selectedMap.containsKey(key)
                    val isAlreadySaved = row.caseNo.isNotBlank() && existingCaseNos.contains(row.caseNo.trim())
                    CauseListSelectableCard(
                        row = row,
                        isSelected = isSelected,
                        isAlreadySaved = isAlreadySaved,
                        enabled = !isSaving && row.uuid.isNotBlank(),
                        onToggle = {
                            if (isSelected) selectedMap.remove(key) else selectedMap[key] = row
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun CauseListSelectableCard(
    row: CauseListRow,
    isSelected: Boolean,
    isAlreadySaved: Boolean,
    enabled: Boolean,
    onToggle: () -> Unit,
) {
    val wc = WakeelColors
    val status = remember(row) { classifyCauseListStatus(row) }
    val bgColor by animateColorAsState(
        targetValue = if (isSelected) wc.accentSoft.copy(alpha = if (wc.isDark) 0.55f else 0.72f) else MaterialTheme.colorScheme.surface,
        label = "cl_card_bg",
    )
    val borderColor by animateColorAsState(
        targetValue = if (isSelected) wc.accent else MaterialTheme.colorScheme.outlineVariant,
        label = "cl_card_border",
    )

    val statusBg: Color
    val statusFg: Color
    val statusLabel: String
    when (status) {
        CauseListStatusFilter.DISPOSED -> {
            statusBg = wc.successBg
            statusFg = wc.successText
            statusLabel = row.nextProceedingUr.ifBlank { "فیصلہ شد" }
        }
        CauseListStatusFilter.TRANSFERRED -> {
            statusBg = wc.infoBg
            statusFg = wc.infoText
            statusLabel = row.nextProceedingUr.ifBlank { "ٹرانسفر" }
        }
        else -> {
            statusBg = wc.warningBg
            statusFg = wc.warningText
            statusLabel = row.nextProceedingUr.ifBlank { row.todayProceedingUr.ifBlank { "Pending" } }
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onToggle)
            .testTag("cause_list_row_${row.caseNo.ifBlank { row.serialNo }}"),
        shape = RoundedCornerShape(16.dp),
        color = bgColor,
        border = BorderStroke(if (isSelected) 1.8.dp else 1.dp, borderColor),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Top Row: Checkbox + Serial badge + Case # + Status badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(if (isSelected) wc.accent else Color.Transparent),
                    contentAlignment = Alignment.Center,
                ) {
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = "Selected",
                            tint = wc.accentInk,
                            modifier = Modifier.size(16.dp),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.Circle,
                            contentDescription = "Not selected",
                            tint = MaterialTheme.colorScheme.outline,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }

                // Serial # Pill
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = wc.todayBadgeBg,
                ) {
                    Text(
                        text = "#${row.serialNo}",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                        color = wc.todayBadgeFg,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }

                if (row.caseNo.isNotBlank()) {
                    Text(
                        text = row.caseNo,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                } else {
                    Spacer(modifier = Modifier.weight(1f))
                }

                StatusTagBadge(
                    text = statusLabel.take(18),
                    bg = statusBg,
                    fg = statusFg,
                )
            }

            // Urdu Case Title (RTL)
            if (row.titleUr.isNotBlank()) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Text(
                        text = row.titleUr,
                        style = UrduSubtitleStyle.copy(
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            // Highlighted Metadata Chips: Offence/Article, FIR/PS, Category
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (row.offence.isNotBlank()) {
                    StatusTagBadge(
                        text = "§ ${row.offence}",
                        bg = wc.dangerBg,
                        fg = wc.dangerText,
                    )
                }
                if (row.firInfo.isNotBlank()) {
                    val firLabel = buildString {
                        append("FIR ")
                        append(row.firInfo)
                        if (row.policeStationUr.isNotBlank()) {
                            append(" · ")
                            append(row.policeStationUr)
                        }
                    }
                    StatusTagBadge(
                        text = firLabel,
                        bg = wc.infoBg,
                        fg = wc.infoText,
                    )
                }
                if (row.categoryUr.isNotBlank()) {
                    StatusTagBadge(
                        text = row.categoryUr,
                        bg = MaterialTheme.colorScheme.surfaceVariant,
                        fg = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

            // Footer: Next Date / Proceeding + UUID / Saved badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val dateText = when {
                    row.nextDateIso != null -> "Next: ${CourtDate.toDisplayDmy(row.nextDateIso)}"
                    status == CauseListStatusFilter.TRANSFERRED -> "Transferred / ٹرانسفر"
                    status == CauseListStatusFilter.DISPOSED -> "Disposed / فیصلہ شد"
                    else -> "Instituted: ${row.institutionDateIso?.let(CourtDate::toDisplayDmy) ?: "—"}"
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    if (status == CauseListStatusFilter.TRANSFERRED) {
                        Icon(Icons.Default.SwapHoriz, contentDescription = null, tint = wc.infoText, modifier = Modifier.size(14.dp))
                    }
                    Text(
                        text = dateText,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                when {
                    isAlreadySaved -> StatusTagBadge(
                        text = "SAVED",
                        bg = wc.successBg,
                        fg = wc.successText,
                    )
                    row.uuid.isNotBlank() -> Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Icon(Icons.Default.Link, contentDescription = null, tint = wc.accentSoftText, modifier = Modifier.size(13.dp))
                        Text(
                            text = "UUID Ready",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = wc.accentSoftText,
                        )
                    }
                }
            }
        }
    }
}
