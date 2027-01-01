# Lawyer Case Diary: Build Plan for a Coding Agent

## 0. Agent instructions
Build a mobile app in which a lawyer in Punjab, Pakistan saves their cases once and then sees every hearing date, gets reminders and refreshes on demand. Data comes from the public site `https://dsj.punjab.gov.pk`. There is **no backend**. All data stays on the phone.

Build phase by phase (section 12). Write parser tests before UI. Never invent a field or endpoint. If a response differs from this document, save it as a fixture and report it.

## 1. Fixed rules
1. The **lawyer answers the captcha**. The app shows the site's question and sends the typed answer. Do not solve it in code.
2. One request at a time, at least 2 s apart. No bulk crawling of case numbers, courts or dates.
3. A failed or unreadable refresh must **never** overwrite or delete saved data.
4. Every hearing date shows "last checked" time.
5. Show: "Unofficial app. Confirm dates with the court."
6. No analytics or crash logs containing case numbers, names or offences.

## 2. Tech stack
| Need | Choice |
|---|---|
| App | Flutter (Android first, then iOS) |
| State | Riverpod |
| HTTP | dio + cookie_jar (persisted) |
| HTML parsing | `html` package |
| Database | drift (SQLite), encrypted with SQLCipher |
| Reminders | flutter_local_notifications + timezone (`Asia/Karachi`) |
| Subscription | in_app_purchase (Google Play / App Store) |
| Urdu | Noto Nastaliq Urdu font, per-widget RTL |

## 3. Endpoints and responses

Keep one cookie jar for all calls. Assumption to verify first: the captcha belongs to the server session.

### 3.1 `GET /` (home, HTML)
Contains:
- `select#district_id`: 36 options, value and name (Attock=1, Lahore=17, Rawalpindi=30, ... Vehari=36). Parse and cache.
- **Two captchas, both using `id="captcha_code"`**:
  - `form#frm_causelist #captcha_code` → answer goes in `confirmCaptchaCList`
  - `form#frm_search #captcha_code` → answer goes in `confirmCaptcha`

Always select inside the correct form. Taking the first `#captcha_code` gives the wrong one for search.

Text looks like `What is 7 + 3 =`. Show it exactly as received.

### 3.2 `GET /getpolicestations/{districtId}` (JSON)
```json
[{"id":737,"ps_name_eng":"Gujar Khan"},{"id":752,"ps_name_eng":"Rawat"}]
```
Names can repeat with different ids (e.g. "Narcotics Control Station": 912, 1092). Key by id.

### 3.3 `GET /getjudges/{districtId}/0` (JSON)
```json
[{"j_name_eng":"Syed Asghar Ali, DSJ, Rawalpindi","court_id":752}]
```
`court_id` is the `clist_cid` of the cause list. Some entries read "Vacant Court of ...". Cache 7 days.

### 3.4 `GET /search` (HTML)
```
/search?district_id=30&case_no=299453326&fir_no=&fir_year=&policestation_id=&confirmCaptcha={answer}
```
Two modes: by case number, or by FIR number + year + police station. There is no search by lawyer or party name.

Result: `table#dt_casesearch tbody tr`, six cells:

| td | Content | Example |
|---|---|---|
| 0 | Case no | 299453326 |
| 1 | Title in `<a href=".../casedetail/{uuid}">` | State VS Muhammad Ahtisham |
| 2 | Category, FIR/year, police station (split on `<br>` and lines) | Narcotics Cases (S), 968/2026, Gujar Khan |
| 3 | Judge name; `div.font-12` = designation | Ms. Raheela Umar |
| 4 | Stage | Framing of Charge |
| 5 | Next hearing / decision date, DD-MM-YYYY | 08-01-2027 |

`{uuid}` is a hex string (e.g. `255fe153fc18583956ced4b53c36`). Several rows are possible: let the lawyer pick. Zero rows: "No case found. Check number, district and captcha."

### 3.5 `GET /casedetail/{uuid}` (HTML)
Used for every later refresh. The sample calls carry no captcha parameter.

- Title: `h3.case-title` own text; Urdu title: `h3.case-title span.urdu-font-22`.
- First `table.table-bordered`: rows of `th` labels followed by rows of `td` values. **Map by label text, not position.** Labels: Case Status, Case No., Institution No. & Date (`0 / 25-11-2026`), Case Category, FIR No, FIR Year, Police Station, Offence.
- Status: `Pending` or `Disposed-Off`.
- Disposed cases also show "Disposal Detail": Decided By, Decision Date, Decision Type (e.g. Dismissed), Acquitted/Convicted, Short Order. Find the table after that `h4`. (Known from a screenshot only: capture a real fixture.)
- "Proceeding History" table, newest first:
  - a row containing `h5` = judge heading for the rows under it
  - a row of `th` = column header, skip
  - a row of 4 `td` = Sr#, Proceeding Date, Stage, Short Order
- A case can pass through several judges. The newest judge heading is the current court.

**Next hearing:** for a Pending case, take the latest date in history. If it is today or later, it is the next hearing. If it is in the past, show "Date awaited: refresh". Disposed cases have no next hearing.

### 3.6 `GET /causelist` (HTML), optional feature
```
/causelist?clist_cid=752&clist_dated=22-12-2026&district=30&confirmCaptchaCList={answer}
```
Case rows are those having `td[id^="cp_next_hearing_"]`. Cells in DOM order:

| td | Content |
|---|---|
| 0 | Next proceeding (ٹرانسفر = transferred, فیصلہ‌شد = decided, or a stage) |
| 1 | Next date DD.MM.YYYY, may be empty |
| 2 | Today's proceeding |
| 3 | Title (Urdu) |
| 4 | Offence |
| 5 | FIR/year; `div` = police station |
| 6 | Institution date DD.MM.YYYY |
| 7 | Case no + casedetail link |
| 8 | Serial in list |

Rows with `colspan=9` are category headings (e.g. منشیات مقدمات). `#page_title_date` is YYYY-MM-DD.

Use it to show "your serial number today" for saved cases. Keep only rows matching saved case numbers; discard the rest.

## 4. Local database
```
cases(id, case_no, district_id, uuid, title_en, title_ur, status, category,
      fir_no, fir_year, police_station, offence, institution_no, institution_date,
      court_name, judge_name, stage, next_date, last_checked_at, changed_flag,
      -- lawyer's own, never overwritten by refresh:
      client_name, client_phone, my_side, notes, fee_note, tag, archived)
      UNIQUE(district_id, case_no)
hearings(id, case_id, sr_no, date, judge_name, stage, short_order)
      UNIQUE(case_id, sr_no, date)
disposals(case_id, decided_by, decision_date, decision_type, result, short_order)
manual_dates(id, case_id, date, note)      -- date told in court, not yet online
cache(key, json, fetched_at)               -- districts, stations, judges
settings(reminder_times, language, last_backup_at)
```
Store dates as ISO `YYYY-MM-DD`.

## 5. Core flows
**Add case (once)**
1. Pick district (remember last used).
2. Enter case no, or FIR no + year + police station.
3. App loads `/`, shows the search captcha; lawyer types the answer.
4. Call search, show matches, lawyer taps one.
5. Fetch detail, save, schedule reminders.
6. Ask optional client name, phone, side.

**Refresh one case:** GET detail by uuid → parse → validate case_no matches → compare → save in one transaction → flag changes → reschedule reminders.

**Refresh all:** queue pending cases, nearest date first, 2 s apart, with progress "7 of 23" and Cancel. Stop after 3 failures in a row. Skip disposed cases.

**If uuid stops working:** keep old data and offer "Find again" (search with captcha).

**Change messages:** "Date changed 08-01 → 15-01", "Judge changed", "Case decided: Dismissed".

## 6. Reminders
- Defaults: 7:00 PM the day before and 7:00 AM on the day (editable, plus 3 or 7 days before).
- One summary per day: "3 hearings tomorrow", tap opens that day.
- Manual dates also get reminders. If the site date differs from a manual date, show both and warn.
- iOS allows 64 pending local notifications: schedule only the nearest ones and top up on app open.
- Reminders use the **last saved** date. Do not promise automatic updates. On app open, if data is over 24 h old, show "Refresh now".
- Request notification permission after the first case is saved.

## 7. Search and filters (all offline)
Search: case no, FIR no, title (English or Urdu), client name, police station.
Normalize Urdu before matching: replace U+200C with a space, collapse spaces, unify ي/ی and ك/ک.
Filters: Today, Tomorrow, This week, Date range, District, Court/Judge, Stage, Status, Police station, Category, Tag, Changed, Date awaited.
Extra: **clash warning** when one day has hearings in more than one court or district.

## 8. UX
Rules for a non-technical lawyer: large text, Urdu/English switch, three bottom tabs, date first on every card, no HTML or web views, colour always paired with a word.

**Today (home)**
```
┌──────────────────────────────┐
│ میری ڈائری        ⟳  ⚙      │
│ Checked: 2 Jan, 9:10 AM      │
│ [Today 0][Tomorrow 0][Week 1]│
├──────────────────────────────┤
│ FRI 8 JAN · in 6 days        │
│ State vs M. Ahtisham         │
│ Framing of Charge            │
│ Ms. Raheela Umar, Gujjar Khan│
│ # 299453326      [Changed]   │
├──────────────────────────────┤
│  Today    |  Cases  |  + Add │
└──────────────────────────────┘
```
**Add case**
```
┌──────────────────────────────┐
│ ← Add case                   │
│ District   [Rawalpindi    ▾] │
│ (•) Case No   ( ) FIR        │
│ [ 299453326                ] │
│ What is 7 + 3 ?  [    ] ⟳    │
│ [          SEARCH          ] │
└──────────────────────────────┘
```
**Case detail**
```
┌──────────────────────────────┐
│ ← State vs M. Ahtisham    ⟳  │
│ سرکار بنام محمد احتشام        │
│ NEXT: Fri 8 Jan 2027         │
│ Framing of Charge   [Pending]│
│ Ms. Raheela Umar, AD&SJ      │
│ FIR 968/2026 · Gujar Khan    │
│ Offence 9(1)3C               │
│ [Call client][Note][Share]   │
│ History                      │
│ ● 08-01-27 Framing of Charge │
│ ● 17-12-26 Further Proceed.  │
│ ▸ Earlier courts (2)         │
└──────────────────────────────┘
```
**Cases tab:** search bar, filter chips, list, calendar toggle.
**Settings:** language, reminder times, backup/restore, subscription.

Share button: plain text message (title, case no, date, court) for sending to a client on WhatsApp.

## 9. Errors
| Situation | Show |
|---|---|
| Offline | Saved data + "No internet" |
| Wrong/expired captcha | New question, keep the form filled |
| Site down or timeout (20 s) | "Court website not responding. Saved dates shown." |
| Layout changed / parse fails | Keep old data, "Could not read update" |

## 10. Subscription and backup
- Monthly auto-renewing subscription through the store's billing, no own server. Pakistan is listed for Google Play merchant registration.
- Free: up to 3 cases. Paid: unlimited cases, reminders for all, clash warnings, backup.
- Cache the entitlement with a 7-day offline grace period.
- After expiry, saved dates **stay visible**; only adding and refreshing paid-tier cases stops.
- Local check can be bypassed on modified phones. Accept this for v1.
- Backup: password-encrypted export file the lawyer saves to Drive or WhatsApp; restore on a new phone. Remind monthly.

## 11. Tests
Fixtures in `test/fixtures/`: home.html, search.html, detail_pending.html, detail_disposed.html, causelist.html, judges.json, stations.json.
Must cover: correct captcha per form, six-cell search row, multi-judge history, next-date logic (future, past, disposed), Urdu normalization, empty result, broken HTML not overwriting data, refresh keeping notes.

## 12. Phases
1. Network + parsers + tests, including a check that cookies, captcha and detail-without-captcha behave as assumed.
2. Database, add case, case detail.
3. Today screen, refresh all, change flags.
4. Reminders, search, filters, calendar.
5. Urdu, backup, subscription.
6. Cause list serial number.

**Done when:** a lawyer adds a case in under 1 minute, sees the next date offline and gets a reminder the evening before.

## 13. Before launch (owner's tasks)
- Write to PITB / District Judiciary for permission or an official API, since this is a paid app using their site.
- Publish a privacy policy.
- Test with 5 lawyers from at least 2 districts for 2 weeks and compare app dates with the court diary.
