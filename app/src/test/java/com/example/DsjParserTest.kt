package com.example

import com.example.core.CourtDate
import com.example.core.UrduText
import com.example.network.DsjHtmlParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DsjParserTest {

    @Test
    fun parseHomePage_extractsSeparateFormScopedCaptchasAndDistricts() {
        val html = """
            <html><body>
              <form id="frm_causelist">
                <b id="captcha_code">What is 2 + 5 =</b>
              </form>
              <form id="frm_search">
                <select id="district_id">
                  <option value="1">Attock</option>
                  <option value="17">Lahore</option>
                  <option value="30">Rawalpindi</option>
                </select>
                <b id="captcha_code">What is 6 + 7 =</b>
              </form>
            </body></html>
        """.trimIndent()

        val parsed = DsjHtmlParser.parseHomePage(html)
        assertEquals(3, parsed.districts.size)
        assertEquals("What is 6 + 7 =", parsed.searchCaptchaQuestion)
        assertEquals("What is 2 + 5 =", parsed.causeListCaptchaQuestion)
    }

    @Test
    fun parseSearchResults_parsesSixCellsAndUuid() {
        val html = """
            <table id="dt_casesearch">
              <tbody>
                <tr>
                  <td>299453326</td>
                  <td><a href="https://dsj.punjab.gov.pk/casedetail/255fe153fc18583956ced4b53c36">State VS Muhammad Ahtisham</a></td>
                  <td>Narcotics Cases (S)<br>968/2026<br>Gujar Khan</td>
                  <td>Ms. Raheela Umar<div class="font-12">AD&amp;SJ</div></td>
                  <td>Framing of Charge</td>
                  <td>08-01-2027</td>
                </tr>
              </tbody>
            </table>
        """.trimIndent()

        val rows = DsjHtmlParser.parseSearchResults(html)
        assertNotNull(rows)
        assertEquals(1, rows!!.size)
        val r = rows[0]
        assertEquals("299453326", r.caseNo)
        assertEquals("255fe153fc18583956ced4b53c36", r.uuid)
        assertEquals("State VS Muhammad Ahtisham", r.titleEn)
        assertEquals("Narcotics Cases (S)", r.category)
        assertEquals("968/2026", r.firInfo)
        assertEquals("Gujar Khan", r.policeStation)
        assertEquals("Ms. Raheela Umar", r.judgeName)
        assertEquals("AD&SJ", r.judgeDesignation)
        assertEquals("Framing of Charge", r.stage)
        assertEquals("2027-01-08", r.nextOrDecisionDateIso)
    }

    @Test
    fun parseSearchResults_emptyTableReturnsEmptyList() {
        val html = """<table id="dt_casesearch"><tbody></tbody></table>"""
        val rows = DsjHtmlParser.parseSearchResults(html)
        assertNotNull(rows)
        assertTrue(rows!!.isEmpty())
    }

    @Test
    fun parseCaseDetail_pendingMultiJudgeHistoryAndFutureNextDate() {
        val html = """
            <h3 class="case-title">State VS Muhammad Ahtisham <span class="urdu-font-22">سرکار بنام محمد احتشام</span></h3>
            <table class="table table-bordered">
              <tr><th>Case Status</th><th>Case No.</th><th>Institution No. & Date</th><th>Case Category</th></tr>
              <tr><td><span class="label">Pending</span></td><td>299453326</td><td>0 / 25-11-2026</td><td>Narcotics Cases (S)</td></tr>
              <tr><th>FIR No</th><th>FIR Year</th><th>Police Station</th><th>Offence</th></tr>
              <tr><td>968</td><td>2026</td><td>Gujar Khan</td><td>9(1)3C</td></tr>
            </table>
            <h4>Proceeding History</h4>
            <table class="table table-bordered">
              <tr><td colspan="4"><h5>Ms. Raheela Umar, AD&amp;SJ, Gujjar Khan</h5></td></tr>
              <tr><th>Sr. #</th><th>Proceeding Date</th><th>Stage</th><th>Short Order</th></tr>
              <tr><td>7</td><td>08-01-2027</td><td>Framing of Charge</td><td></td></tr>
              <tr><td>6</td><td>17-12-2026</td><td>Further Proceedings</td><td></td></tr>
              <tr><td colspan="4"><h5>Syed Asghar Ali, DSJ, Rawalpindi</h5></td></tr>
              <tr><th>Sr. #</th><th>Proceeding Date</th><th>Stage</th><th>Short Order</th></tr>
              <tr><td>5</td><td>16-12-2026</td><td>Notice</td><td></td></tr>
            </table>
        """.trimIndent()

        val detail = DsjHtmlParser.parseCaseDetail(html, todayIso = "2027-01-01")
        assertNotNull(detail)
        assertEquals("299453326", detail!!.caseNo)
        assertEquals("State VS Muhammad Ahtisham", detail.titleEn)
        assertEquals("سرکار بنام محمد احتشام", detail.titleUr)
        assertEquals("Pending", detail.status)
        assertEquals("2026-11-25", detail.institutionDateIso)
        assertEquals("968", detail.firNo)
        assertEquals("Gujar Khan", detail.policeStation)
        assertEquals("2027-01-08", detail.nextDateIso)
        assertFalse(detail.isDateAwaited)
        assertEquals(3, detail.hearings.size)
        assertEquals("Ms. Raheela Umar, AD&SJ, Gujjar Khan", detail.currentJudgeName)

        // When today is after the latest hearing date, nextDate should be null & date awaited
        val pastCheck = DsjHtmlParser.parseCaseDetail(html, todayIso = "2027-02-01")!!
        assertNull(pastCheck.nextDateIso)
        assertTrue(pastCheck.isDateAwaited)
    }

    @Test
    fun parseCaseDetail_disposedCaseHasNoNextDateAndParsesDisposal() {
        val html = """
            <h3 class="case-title">Ali VS State</h3>
            <table class="table table-bordered">
              <tr><th>Case Status</th><th>Case No.</th></tr>
              <tr><td>Disposed-Off</td><td>123456</td></tr>
            </table>
            <h4>Disposal Detail</h4>
            <table class="table table-bordered">
              <tr><th>Decided By</th><th>Decision Date</th><th>Decision Type</th><th>Acquitted/Convicted</th><th>Short Order</th></tr>
              <tr><td>Mr. Naveed, CJ-I</td><td>15-12-2026</td><td>Dismissed</td><td>N/A</td><td>Dismissed for non-prosecution</td></tr>
            </table>
        """.trimIndent()

        val detail = DsjHtmlParser.parseCaseDetail(html, todayIso = "2027-01-01")
        assertNotNull(detail)
        assertEquals("Disposed-Off", detail!!.status)
        assertNull(detail.nextDateIso)
        assertFalse(detail.isDateAwaited)
        assertEquals("Dismissed", detail.disposal?.decisionType)
        assertEquals("2026-12-15", detail.disposal?.decisionDateIso)
    }

    @Test
    fun parseCaseDetail_brokenHtmlReturnsNull() {
        assertNull(DsjHtmlParser.parseCaseDetail("<html><body>500 Error</body></html>"))
    }

    @Test
    fun parseCauseList_parsesSerialNumbersAndCategories() {
        val html = """
            <table>
              <thead>
                <tr><th colspan="9">
                  <div class="urdu-font-18">سیشن کورٹ, راولپنڈی</div>
                  <h3>جناب سید اصغر علی صاحب</h3>
                  <span id="page_title_date">2026-12-22</span>
                </th></tr>
              </thead>
              <tbody>
                <tr><td colspan="9"><strong>منشیات مقدمات</strong></td></tr>
                <tr>
                  <td id="cp_next_hearing_1">نوٹس</td>
                  <td>06.01.2027</td>
                  <td>مزید کاروائی</td>
                  <td>سرکار بنام ناصر محمود</td>
                  <td>462-J</td>
                  <td>351/2026<div>ائیر پورٹ</div></td>
                  <td>17.12.2026</td>
                  <td><a href="https://dsj.punjab.gov.pk/casedetail/22349719ed18788789c939f0cee0">319936626</a></td>
                  <td>10</td>
                </tr>
              </tbody>
            </table>
        """.trimIndent()

        val cl = DsjHtmlParser.parseCauseList(html)
        assertNotNull(cl)
        assertEquals("2026-12-22", cl!!.dateIso)
        assertEquals(1, cl.rows.size)
        val row = cl.rows[0]
        assertEquals(10, row.serialNo)
        assertEquals("319936626", row.caseNo)
        assertEquals("2027-01-06", row.nextDateIso)
        assertEquals("منشیات مقدمات", row.categoryUr)
        assertEquals("ائیر پورٹ", row.policeStationUr)
    }

    @Test
    fun parsePoliceStations_keepsDuplicateNamesWithDistinctIds() {
        val json = """[{"id":912,"ps_name_eng":"Narcotics Control Station"},{"id":1092,"ps_name_eng":"Narcotics Control Station"}]"""
        val stations = DsjHtmlParser.parsePoliceStations(json)
        assertEquals(2, stations.size)
    }

    @Test
    fun urduNormalization_unifiesZwnjAndArabicVariants() {
        val normA = UrduText.normalize("سرکار\u200Cبنام  محمّد")
        val normB = UrduText.normalize("سرکار بنام محمد")
        assertEquals(normA, normB)
        assertTrue(UrduText.matchesQuery("كيس ي", "کیس ی"))
    }

    @Test
    fun courtDate_parsesMultipleFormats() {
        assertEquals("2027-01-08", CourtDate.parseToIso("08-01-2027"))
        assertEquals("2027-01-08", CourtDate.parseToIso("08.01.2027"))
        assertEquals("2027-01-08", CourtDate.parseToIso("2027-01-08"))
        assertEquals(7, CourtDate.daysBetween("2027-01-01", "2027-01-08"))
    }
}
