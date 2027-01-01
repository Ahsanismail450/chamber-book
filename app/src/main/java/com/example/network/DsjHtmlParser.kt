package com.example.network

import com.example.core.CourtDate
import org.json.JSONArray
import org.jsoup.Jsoup
import org.jsoup.nodes.Element

/**
 * Pure, testable HTML & JSON parsers for https://dsj.punjab.gov.pk.
 * Rules strictly followed:
 * - Form-scoped captcha extraction (#frm_search vs #frm_causelist)
 * - Label-mapped table parsing on /casedetail/{uuid}
 * - Never invents missing fields; returns null on unparseable detail pages so saved data is never overwritten
 */
object DsjHtmlParser {
    private val caseDetailUuidRegex = Regex("/casedetail/([a-fA-F0-9]+)")

    fun parseHomePage(html: String): HomePageData {
        val doc = Jsoup.parse(html)

        val districts = mutableListOf<DistrictOption>()
        doc.select("select#district_id option").forEach { option ->
            val id = option.attr("value").trim().toIntOrNull()
            val name = option.text().trim()
            if (id != null && id > 0 && name.isNotEmpty()) {
                districts.add(DistrictOption(id = id, name = name))
            }
        }

        // CRITICAL: Both forms reuse id="captcha_code" — scope strictly by form id!
        val searchCaptcha = extractFormCaptcha(doc, "frm_search")
        val causeListCaptcha = extractFormCaptcha(doc, "frm_causelist")

        return HomePageData(
            districts = districts.distinctBy { it.id },
            searchCaptchaQuestion = searchCaptcha,
            causeListCaptchaQuestion = causeListCaptcha,
        )
    }

    private fun extractFormCaptcha(doc: org.jsoup.nodes.Document, formId: String): String? {
        val form = doc.selectFirst("form#$formId") ?: return null
        val candidates = listOfNotNull(
            form.selectFirst("#captcha_code")?.text(),
            form.selectFirst(".cls_captcha #captcha_code")?.text(),
            form.selectFirst(".cls_captcha b")?.text(),
            form.selectFirst("b#captcha_code")?.text(),
            form.select("b").firstOrNull {
                val t = it.text()
                t.contains("what is", ignoreCase = true) || t.contains("=") || t.contains("+") || t.contains("-")
            }?.text(),
        )
        return candidates
            .map { raw -> raw.replace('\u00A0', ' ').replace(Regex("\\s+"), " ").trim() }
            .firstOrNull { it.isNotEmpty() }
    }

    fun parsePoliceStations(json: String): List<PoliceStationOption> {
        val arr = JSONArray(json)
        val result = mutableListOf<PoliceStationOption>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val id = obj.optInt("id", -1)
            val name = obj.optString("ps_name_eng").trim()
            if (id > 0 && name.isNotEmpty()) {
                result.add(PoliceStationOption(id = id, nameEng = name))
            }
        }
        return result.distinctBy { it.id }
    }

    fun parseJudges(json: String): List<JudgeOption> {
        val arr = JSONArray(json)
        val result = mutableListOf<JudgeOption>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val courtId = obj.optInt("court_id", -1)
            val name = obj.optString("j_name_eng").trim()
            if (courtId > 0 && name.isNotEmpty()) {
                result.add(JudgeOption(courtId = courtId, nameEng = name))
            }
        }
        return result.distinctBy { it.courtId }
    }

    fun looksLikeInvalidCaptcha(html: String): Boolean {
        val lower = html.lowercase()
        return lower.contains("invalid captcha") ||
            lower.contains("wrong captcha") ||
            lower.contains("incorrect captcha") ||
            lower.contains("captcha does not match") ||
            lower.contains("please enter correct captcha")
    }

    fun parseSearchResults(html: String): List<SearchResultRow>? {
        val doc = Jsoup.parse(html)
        val table = doc.selectFirst("table#dt_casesearch") ?: return null
        val rows = table.select("tbody tr")
        val results = mutableListOf<SearchResultRow>()

        for (tr in rows) {
            val tds = tr.select("td")
            if (tds.size < 6) continue

            val caseNo = tds[0].text().trim()
            val titleLink = tds[1].selectFirst("a[href*=/casedetail/]")
            val titleEn = (titleLink?.text() ?: tds[1].text()).trim()
            val href = titleLink?.attr("href").orEmpty()
            val uuid = caseDetailUuidRegex.find(href)?.groupValues?.get(1).orEmpty()

            if (caseNo.isEmpty() || uuid.isEmpty()) continue

            // Cell 2: Category, FIR/year, police station separated by <br> or lines
            val cell2Parts = splitCellLines(tds[2])
            val category = cell2Parts.getOrNull(0).orEmpty()
            val firInfo = cell2Parts.getOrNull(1).orEmpty()
            val policeStation = cell2Parts.getOrNull(2).orEmpty()

            // Cell 3: Judge name + optional div.font-12 designation
            val designation = tds[3].selectFirst("div.font-12")?.text()?.trim().orEmpty()
            val judgeClone = tds[3].clone()
            judgeClone.select("div.font-12").remove()
            val judgeName = judgeClone.text().trim()

            val stage = tds[4].text().trim()
            val dateRaw = tds[5].text().trim()
            val dateIso = CourtDate.parseToIso(dateRaw)

            results.add(
                SearchResultRow(
                    caseNo = caseNo,
                    uuid = uuid,
                    titleEn = titleEn,
                    category = category,
                    firInfo = firInfo,
                    policeStation = policeStation,
                    judgeName = judgeName,
                    judgeDesignation = designation,
                    stage = stage,
                    nextOrDecisionDateIso = dateIso,
                    nextOrDecisionDateRaw = dateRaw,
                ),
            )
        }
        return results
    }

    fun parseCaseDetail(html: String, todayIso: String = CourtDate.todayIso()): CaseDetailData? {
        val doc = Jsoup.parse(html)
        val titleEl = doc.selectFirst("h3.case-title") ?: return null

        val urduTitle = titleEl.selectFirst("span.urdu-font-22")?.text()?.trim().orEmpty()
        val titleEn = titleEl.ownText().replace(Regex("\\s+"), " ").trim()

        val tables = doc.select("table.table-bordered")
        if (tables.isEmpty()) return null

        // Map metadata strictly by label text, never position
        val metadataMap = extractLabelValueMap(tables[0])
        val caseNo = findByLabelContains(metadataMap, "case no")?.trim().orEmpty()
        if (caseNo.isEmpty()) return null

        val statusRaw = findByLabelContains(metadataMap, "case status").orEmpty()
        val status = when {
            statusRaw.contains("disposed", ignoreCase = true) -> "Disposed-Off"
            statusRaw.contains("pending", ignoreCase = true) -> "Pending"
            statusRaw.isNotBlank() -> statusRaw.trim()
            else -> "Pending"
        }

        val institutionCombined = findByLabelContains(metadataMap, "institution").orEmpty()
        val instParts = institutionCombined.split("/").map { it.trim() }
        val institutionNo = instParts.getOrNull(0).orEmpty()
        val institutionDateIso = instParts.getOrNull(1)?.let { CourtDate.parseToIso(it) }
            ?: CourtDate.parseToIso(institutionCombined)

        val category = findByLabelContains(metadataMap, "category").orEmpty()
        val firNo = findByLabelContains(metadataMap, "fir no").orEmpty()
        val firYear = findByLabelContains(metadataMap, "fir year").orEmpty()
        val policeStation = findByLabelContains(metadataMap, "police station").orEmpty()
        val offence = findByLabelContains(metadataMap, "offence").orEmpty()

        // Optional Disposal Detail table after h4 containing "Disposal Detail"
        val disposal = parseDisposalDetail(doc)

        // Proceeding History table after h4 containing "Proceeding History"
        val hearings = parseProceedingHistory(doc, tables)

        val latestHearing = hearings.maxWithOrNull(
            compareBy<HearingRow> { it.dateIso }.thenBy { it.srNo },
        )
        val isDisposed = status.equals("Disposed-Off", ignoreCase = true) ||
            status.contains("disposed", ignoreCase = true)

        val nextDateIso: String?
        val isDateAwaited: Boolean
        if (isDisposed) {
            nextDateIso = null
            isDateAwaited = false
        } else {
            val latestDate = latestHearing?.dateIso
            if (latestDate != null && latestDate >= todayIso) {
                nextDateIso = latestDate
                isDateAwaited = false
            } else {
                nextDateIso = null
                isDateAwaited = true
            }
        }

        return CaseDetailData(
            caseNo = caseNo,
            titleEn = titleEn.ifEmpty { urduTitle.ifEmpty { "Case #$caseNo" } },
            titleUr = urduTitle,
            status = status,
            institutionNo = institutionNo,
            institutionDateIso = institutionDateIso,
            category = category,
            firNo = firNo,
            firYear = firYear,
            policeStation = policeStation,
            offence = offence,
            currentJudgeName = latestHearing?.judgeName ?: disposal?.decidedBy.orEmpty(),
            currentStage = if (isDisposed) {
                disposal?.decisionType?.ifEmpty { "Disposed" } ?: "Disposed"
            } else {
                latestHearing?.stage.orEmpty()
            },
            nextDateIso = nextDateIso,
            isDateAwaited = isDateAwaited,
            hearings = hearings.sortedWith(compareByDescending<HearingRow> { it.dateIso }.thenByDescending { it.srNo }),
            disposal = disposal,
        )
    }

    fun parseCauseList(html: String): CauseListData? {
        val doc = Jsoup.parse(html)
        val rows = mutableListOf<CauseListRow>()
        val hasCauseListMarkers = doc.select("td[id^=cp_next_hearing_]").isNotEmpty()
        val dateRaw = doc.selectFirst("#page_title_date")?.text()?.trim()
        val dateIso = CourtDate.parseToIso(dateRaw)

        if (!hasCauseListMarkers && dateIso == null) return null

        val judgeHeadingUr = doc.selectFirst("table thead h3")?.text()?.trim().orEmpty()
        val courtHeadingUr = doc.selectFirst("table thead th div.urdu-font-18")?.text()?.trim().orEmpty()

        var currentCategory = ""
        val bodyRows = doc.select("table tbody tr")
        for (tr in bodyRows) {
            val colspanCell = tr.selectFirst("td[colspan=9]")
            if (colspanCell != null) {
                val strong = colspanCell.selectFirst("strong")?.text()?.trim().orEmpty()
                if (strong.isNotEmpty()) {
                    currentCategory = strong
                }
                continue
            }

            val nextHearingCell = tr.selectFirst("td[id^=cp_next_hearing_]") ?: continue
            val tds = tr.select("td")
            if (tds.size < 9) continue

            val nextProceedingUr = nextHearingCell.text().trim()
            val nextDateRaw = tds[1].text().trim()
            val nextDateIso = CourtDate.parseToIso(nextDateRaw)
            val todayProceedingUr = tds[2].text().trim()
            val titleUr = tds[3].text().trim()
            val offence = tds[4].text().trim()

            val psDiv = tds[5].selectFirst("div")?.text()?.trim().orEmpty()
            val firClone = tds[5].clone()
            firClone.select("div").remove()
            val firInfo = firClone.text().trim()

            val instDateIso = CourtDate.parseToIso(tds[6].text().trim())
            val caseLink = tds[7].selectFirst("a[href*=/casedetail/]")
            val caseNo = (caseLink?.text() ?: tds[7].text()).trim()
            val uuid = caseLink?.attr("href")?.let { caseDetailUuidRegex.find(it)?.groupValues?.get(1) }.orEmpty()
            val serialNo = tds[8].text().trim().toIntOrNull() ?: 0

            if (caseNo.isEmpty()) continue

            rows.add(
                CauseListRow(
                    serialNo = serialNo,
                    caseNo = caseNo,
                    uuid = uuid,
                    titleUr = titleUr,
                    offence = offence,
                    firInfo = firInfo,
                    policeStationUr = psDiv,
                    institutionDateIso = instDateIso,
                    todayProceedingUr = todayProceedingUr,
                    nextProceedingUr = nextProceedingUr,
                    nextDateIso = nextDateIso,
                    categoryUr = currentCategory,
                ),
            )
        }

        return CauseListData(
            dateIso = dateIso,
            judgeHeadingUr = judgeHeadingUr,
            courtHeadingUr = courtHeadingUr,
            rows = rows,
        )
    }

    private fun extractLabelValueMap(table: Element): Map<String, String> {
        val map = linkedMapOf<String, String>()
        val trs = table.select("tr")
        var pendingHeaders: List<String> = emptyList()

        for (tr in trs) {
            val ths = tr.select("th")
            val tds = tr.select("td")
            if (ths.isNotEmpty() && tds.isEmpty()) {
                pendingHeaders = ths.map { it.text().trim().lowercase() }
            } else if (tds.isNotEmpty() && pendingHeaders.isNotEmpty()) {
                pendingHeaders.forEachIndexed { index, label ->
                    if (index < tds.size && label.isNotEmpty()) {
                        map[label] = tds[index].text().replace(Regex("\\s+"), " ").trim()
                    }
                }
                pendingHeaders = emptyList()
            } else if (ths.isNotEmpty() && tds.isNotEmpty()) {
                // Fallback for side-by-side label/value rows
                for (i in 0 until minOf(ths.size, tds.size)) {
                    val label = ths[i].text().trim().lowercase()
                    if (label.isNotEmpty()) {
                        map[label] = tds[i].text().replace(Regex("\\s+"), " ").trim()
                    }
                }
            }
        }
        return map
    }

    private fun findByLabelContains(map: Map<String, String>, keyFragment: String): String? {
        return map.entries.firstOrNull { it.key.contains(keyFragment, ignoreCase = true) }?.value
    }

    private fun parseDisposalDetail(doc: org.jsoup.nodes.Document): DisposalRow? {
        val heading = doc.select("h4").firstOrNull {
            it.text().contains("disposal", ignoreCase = true)
        } ?: return null

        val table = findNextTable(heading) ?: return null
        val map = extractLabelValueMap(table)
        if (map.isEmpty()) return null

        val decisionDateRaw = findByLabelContains(map, "decision date")
            ?: findByLabelContains(map, "date")
            ?: ""

        return DisposalRow(
            decidedBy = findByLabelContains(map, "decided by").orEmpty(),
            decisionDateIso = CourtDate.parseToIso(decisionDateRaw),
            decisionDateRaw = decisionDateRaw,
            decisionType = findByLabelContains(map, "decision type").orEmpty(),
            result = findByLabelContains(map, "acquitted")
                ?: findByLabelContains(map, "convicted")
                ?: findByLabelContains(map, "result")
                ?: "",
            shortOrder = findByLabelContains(map, "short order")
                ?: findByLabelContains(map, "order")
                ?: "",
        )
    }

    private fun parseProceedingHistory(
        doc: org.jsoup.nodes.Document,
        fallbackTables: List<Element>,
    ): List<HearingRow> {
        val historyHeading = doc.select("h4").firstOrNull {
            it.text().contains("proceeding", ignoreCase = true) ||
                it.text().contains("history", ignoreCase = true)
        }
        val historyTable = historyHeading?.let { findNextTable(it) }
            ?: fallbackTables.lastOrNull { it.select("h5").isNotEmpty() }
            ?: fallbackTables.getOrNull(1)
            ?: return emptyList()

        val hearings = mutableListOf<HearingRow>()
        var currentJudge = ""

        for (tr in historyTable.select("tr")) {
            val h5 = tr.selectFirst("h5")
            if (h5 != null) {
                currentJudge = h5.text().replace(Regex("\\s+"), " ").trim()
                continue
            }
            if (tr.select("th").isNotEmpty()) continue

            val tds = tr.select("td")
            if (tds.size < 4) continue

            val srNo = tds[0].text().trim().toIntOrNull() ?: continue
            val dateRaw = tds[1].text().trim()
            val dateIso = CourtDate.parseToIso(dateRaw) ?: continue
            val stage = tds[2].text().replace(Regex("\\s+"), " ").trim()
            val shortOrder = tds[3].text().replace(Regex("\\s+"), " ").trim()

            hearings.add(
                HearingRow(
                    srNo = srNo,
                    dateIso = dateIso,
                    dateRaw = dateRaw,
                    judgeName = currentJudge,
                    stage = stage,
                    shortOrder = shortOrder,
                ),
            )
        }
        return hearings
    }

    private fun findNextTable(heading: Element): Element? {
        var sibling = heading.nextElementSibling()
        var steps = 0
        while (sibling != null && steps < 5) {
            if (sibling.tagName().equals("table", ignoreCase = true)) return sibling
            sibling.selectFirst("table")?.let { return it }
            sibling = sibling.nextElementSibling()
            steps++
        }
        return null
    }

    private fun splitCellLines(td: Element): List<String> {
        val rawHtml = td.html()
            .replace(Regex("(?i)<br\\s*/?>"), "\n")
            .replace(Regex("(?i)</(div|p)>"), "\n")
        return rawHtml
            .split("\n")
            .map { Jsoup.parse(it).text().replace(Regex("\\s+"), " ").trim() }
            .filter { it.isNotEmpty() }
    }
}
