package com.example.backup

import android.util.Base64
import com.example.data.BackupSnapshot
import com.example.data.CaseEntity
import com.example.data.DisposalEntity
import com.example.data.HearingEntity
import com.example.data.ManualDateEntity
import com.example.data.SettingsEntity
import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Password-encrypted AES-256-GCM local backup (.wdiary) so lawyers can save to Drive or WhatsApp
 * and restore on a new phone without any backend server.
 */
object EncryptedBackupManager {
    private const val FORMAT_VERSION = 1
    private const val SALT_LEN = 16
    private const val IV_LEN = 12
    private const val ITERATIONS = 100_000
    private const val KEY_BITS = 256

    fun encrypt(snapshot: BackupSnapshot, password: String): String {
        require(password.length >= 6) { "Password must be at least 6 characters." }
        val plainBytes = serializeSnapshot(snapshot).toByteArray(Charsets.UTF_8)

        val random = SecureRandom()
        val salt = ByteArray(SALT_LEN).also { random.nextBytes(it) }
        val iv = ByteArray(IV_LEN).also { random.nextBytes(it) }
        val key = deriveKey(password, salt)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
        val cipherBytes = cipher.doFinal(plainBytes)

        return JSONObject().apply {
            put("app", "wakeel_diary")
            put("version", FORMAT_VERSION)
            put("createdAt", System.currentTimeMillis())
            put("salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            put("iv", Base64.encodeToString(iv, Base64.NO_WRAP))
            put("data", Base64.encodeToString(cipherBytes, Base64.NO_WRAP))
        }.toString()
    }

    fun decrypt(envelopeJson: String, password: String): BackupSnapshot {
        val env = JSONObject(envelopeJson)
        require(env.optString("app") == "wakeel_diary") { "Not a valid Wakeel Diary backup file." }

        val salt = Base64.decode(env.getString("salt"), Base64.NO_WRAP)
        val iv = Base64.decode(env.getString("iv"), Base64.NO_WRAP)
        val cipherBytes = Base64.decode(env.getString("data"), Base64.NO_WRAP)
        val key = deriveKey(password, salt)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        val plainBytes = cipher.doFinal(cipherBytes)

        return deserializeSnapshot(String(plainBytes, Charsets.UTF_8))
    }

    private fun deriveKey(password: String, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(password.toCharArray(), salt, ITERATIONS, KEY_BITS)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val bytes = factory.generateSecret(spec).encoded
        return SecretKeySpec(bytes, "AES")
    }

    private fun serializeSnapshot(s: BackupSnapshot): String {
        val root = JSONObject()
        root.put("cases", JSONArray().apply {
            s.cases.forEach { c ->
                put(
                    JSONObject().apply {
                        put("id", c.id)
                        put("caseNo", c.caseNo)
                        put("districtId", c.districtId)
                        put("districtName", c.districtName)
                        put("uuid", c.uuid)
                        put("titleEn", c.titleEn)
                        put("titleUr", c.titleUr)
                        put("status", c.status)
                        put("category", c.category)
                        put("firNo", c.firNo)
                        put("firYear", c.firYear)
                        put("policeStation", c.policeStation)
                        put("offence", c.offence)
                        put("institutionNo", c.institutionNo)
                        put("institutionDate", c.institutionDate ?: "")
                        put("courtName", c.courtName)
                        put("judgeName", c.judgeName)
                        put("stage", c.stage)
                        put("nextDate", c.nextDate ?: "")
                        put("isDateAwaited", c.isDateAwaited)
                        put("isManualOnly", c.isManualOnly)
                        put("lastCheckedAt", c.lastCheckedAt)
                        put("verifiedAt", c.verifiedAt)
                        put("verifiedDateIso", c.verifiedDateIso)
                        put("syncNeedsVerification", c.syncNeedsVerification)
                        put("changedFlag", c.changedFlag)
                        put("changeMessage", c.changeMessage)
                        put("causeListSerialNo", c.causeListSerialNo ?: -1)
                        put("causeListDateIso", c.causeListDateIso ?: "")
                        put("clientName", c.clientName)
                        put("clientPhone", c.clientPhone)
                        put("mySide", c.mySide)
                        put("notes", c.notes)
                        put("feeNote", c.feeNote)
                        put("tag", c.tag)
                        put("archived", c.archived)
                    },
                )
            }
        })
        root.put("hearings", JSONArray().apply {
            s.hearings.forEach { h ->
                put(
                    JSONObject().apply {
                        put("caseId", h.caseId)
                        put("srNo", h.srNo)
                        put("date", h.date)
                        put("judgeName", h.judgeName)
                        put("stage", h.stage)
                        put("shortOrder", h.shortOrder)
                    },
                )
            }
        })
        root.put("disposals", JSONArray().apply {
            s.disposals.forEach { d ->
                put(
                    JSONObject().apply {
                        put("caseId", d.caseId)
                        put("decidedBy", d.decidedBy)
                        put("decisionDate", d.decisionDate ?: "")
                        put("decisionType", d.decisionType)
                        put("result", d.result)
                        put("shortOrder", d.shortOrder)
                    },
                )
            }
        })
        root.put("manualDates", JSONArray().apply {
            s.manualDates.forEach { m ->
                put(
                    JSONObject().apply {
                        put("caseId", m.caseId)
                        put("date", m.date)
                        put("note", m.note)
                        put("createdAt", m.createdAt)
                    },
                )
            }
        })
        s.settings?.let { st ->
            root.put(
                "settings",
                JSONObject().apply {
                    put("language", st.language)
                    put("themeMode", st.themeMode)
                    put("lastDistrictId", st.lastDistrictId)
                    put("eveningReminderEnabled", st.eveningReminderEnabled)
                    put("eveningReminderHour", st.eveningReminderHour)
                    put("eveningReminderMinute", st.eveningReminderMinute)
                    put("morningReminderEnabled", st.morningReminderEnabled)
                    put("morningReminderHour", st.morningReminderHour)
                    put("morningReminderMinute", st.morningReminderMinute)
                    put("remind3DaysBefore", st.remind3DaysBefore)
                    put("remind7DaysBefore", st.remind7DaysBefore)
                    put("remind1HourBefore", st.remind1HourBefore)
                    put("hearingTimeHour", st.hearingTimeHour)
                    put("lawyerName", st.lawyerName)
                    put("barLicenseNo", st.barLicenseNo)
                    put("chamberName", st.chamberName)
                    put("lawyerPhone", st.lawyerPhone)
                    put("lawyerCity", st.lawyerCity)
                    put("lawyerEmail", st.lawyerEmail)
                    put("lawyerWebsite", st.lawyerWebsite)
                    put("lawyerBio", st.lawyerBio)
                },
            )
        }
        return root.toString()
    }

    private fun deserializeSnapshot(json: String): BackupSnapshot {
        val root = JSONObject(json)
        val casesArr = root.optJSONArray("cases") ?: JSONArray()
        val cases = (0 until casesArr.length()).map { i ->
            val o = casesArr.getJSONObject(i)
            val serial = o.optInt("causeListSerialNo", -1)
            CaseEntity(
                id = o.optLong("id", 0L),
                caseNo = o.getString("caseNo"),
                districtId = o.getInt("districtId"),
                districtName = o.optString("districtName"),
                uuid = o.optString("uuid"),
                titleEn = o.optString("titleEn"),
                titleUr = o.optString("titleUr"),
                status = o.optString("status", "Pending"),
                category = o.optString("category"),
                firNo = o.optString("firNo"),
                firYear = o.optString("firYear"),
                policeStation = o.optString("policeStation"),
                offence = o.optString("offence"),
                institutionNo = o.optString("institutionNo"),
                institutionDate = o.optString("institutionDate").ifEmpty { null },
                courtName = o.optString("courtName"),
                judgeName = o.optString("judgeName"),
                stage = o.optString("stage"),
                nextDate = o.optString("nextDate").ifEmpty { null },
                isDateAwaited = o.optBoolean("isDateAwaited", false),
                isManualOnly = o.optBoolean("isManualOnly", false),
                lastCheckedAt = o.optLong("lastCheckedAt", 0L),
                verifiedAt = o.optLong("verifiedAt", 0L),
                verifiedDateIso = o.optString("verifiedDateIso", ""),
                syncNeedsVerification = o.optBoolean("syncNeedsVerification", false),
                changedFlag = o.optBoolean("changedFlag", false),
                changeMessage = o.optString("changeMessage"),
                causeListSerialNo = if (serial > 0) serial else null,
                causeListDateIso = o.optString("causeListDateIso").ifEmpty { null },
                clientName = o.optString("clientName"),
                clientPhone = o.optString("clientPhone"),
                mySide = o.optString("mySide"),
                notes = o.optString("notes"),
                feeNote = o.optString("feeNote"),
                tag = o.optString("tag"),
                archived = o.optBoolean("archived", false),
            )
        }
        val hearingsArr = root.optJSONArray("hearings") ?: JSONArray()
        val hearings = (0 until hearingsArr.length()).map { i ->
            val o = hearingsArr.getJSONObject(i)
            HearingEntity(
                caseId = o.getLong("caseId"),
                srNo = o.getInt("srNo"),
                date = o.getString("date"),
                judgeName = o.optString("judgeName"),
                stage = o.optString("stage"),
                shortOrder = o.optString("shortOrder"),
            )
        }
        val disposalsArr = root.optJSONArray("disposals") ?: JSONArray()
        val disposals = (0 until disposalsArr.length()).map { i ->
            val o = disposalsArr.getJSONObject(i)
            DisposalEntity(
                caseId = o.getLong("caseId"),
                decidedBy = o.optString("decidedBy"),
                decisionDate = o.optString("decisionDate").ifEmpty { null },
                decisionType = o.optString("decisionType"),
                result = o.optString("result"),
                shortOrder = o.optString("shortOrder"),
            )
        }
        val manualArr = root.optJSONArray("manualDates") ?: JSONArray()
        val manualDates = (0 until manualArr.length()).map { i ->
            val o = manualArr.getJSONObject(i)
            ManualDateEntity(
                caseId = o.getLong("caseId"),
                date = o.getString("date"),
                note = o.optString("note"),
                createdAt = o.optLong("createdAt", System.currentTimeMillis()),
            )
        }
        val settings = root.optJSONObject("settings")?.let { st ->
            SettingsEntity(
                id = 1,
                language = st.optString("language", "en"),
                themeMode = st.optString("themeMode", "system"),
                lastDistrictId = st.optInt("lastDistrictId", 30),
                eveningReminderEnabled = st.optBoolean("eveningReminderEnabled", true),
                eveningReminderHour = st.optInt("eveningReminderHour", 19),
                eveningReminderMinute = st.optInt("eveningReminderMinute", 0),
                morningReminderEnabled = st.optBoolean("morningReminderEnabled", true),
                morningReminderHour = st.optInt("morningReminderHour", 7),
                morningReminderMinute = st.optInt("morningReminderMinute", 0),
                remind3DaysBefore = st.optBoolean("remind3DaysBefore", false),
                remind7DaysBefore = st.optBoolean("remind7DaysBefore", false),
                remind1HourBefore = st.optBoolean("remind1HourBefore", true),
                hearingTimeHour = st.optInt("hearingTimeHour", 9),
                lastBackupAt = System.currentTimeMillis(),
                lawyerName = st.optString("lawyerName"),
                barLicenseNo = st.optString("barLicenseNo"),
                chamberName = st.optString("chamberName"),
                lawyerPhone = st.optString("lawyerPhone"),
                lawyerCity = st.optString("lawyerCity"),
                lawyerEmail = st.optString("lawyerEmail"),
                lawyerWebsite = st.optString("lawyerWebsite"),
                lawyerBio = st.optString("lawyerBio"),
            )
        }
        return BackupSnapshot(cases, hearings, disposals, manualDates, settings)
    }
}
