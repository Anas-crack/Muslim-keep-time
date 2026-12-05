package com.muslimtimekeeper.app.core

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class AppRule(
    val packageName: String,
    val displayName: String,
    val dailyLimitMinutes: Int = 60,
    var secondsUsedToday: Int = 0,
    var reopenAttempts: Int = 0,
    var graceUsedDate: String = ""
)

data class ScheduleItem(
    val id: String,
    val title: String,
    val hour: Int,
    val minute: Int,
    val enabled: Boolean = true,
    val doneDate: String = "",
    val days: List<Int> = emptyList(),
    val endHour: Int = -1,
    val endMinute: Int = -1,
    val statusDate: String = "",
    val statusState: String = "" // "done", "missed", or ""
)

class PrefsStore(context: Context) {
    private val prefs = context.getSharedPreferences("mtk_prefs", Context.MODE_PRIVATE)

    init {
        if (!prefs.contains("pin_hash")) {
            prefs.edit().putString("pin_hash", hashPin("1234")).apply()
        }
        ensureToday()
    }

    private fun hashPin(pin: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        val bytes = md.digest("MTK_ANDROID_2026:$pin".toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun verifyPin(pin: String): Boolean = hashPin(pin) == prefs.getString("pin_hash", "")
    fun updatePin(newPin: String) = prefs.edit().putString("pin_hash", hashPin(newPin)).apply()

    fun todayStr(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    fun ensureToday() {
        val today = todayStr()
        val prevDate = prefs.getString("usage_date", "") ?: ""
        if (prevDate != today) {
            if (prevDate.isNotEmpty()) {
                recordDayStats(prevDate, prefs.getInt("phone_seconds_used", 0), prefs.getLong("data_used_today_bytes", 0L))
            }
            prefs.edit()
                .putString("usage_date", today)
                .putInt("phone_seconds_used", 0)
                .putLong("data_used_today_bytes", 0L)
                .putBoolean("is_phone_locked_today", false)
                .putString("lock_reason", "")
                .apply()
            val rules = getAppRules().map { it.copy(secondsUsedToday = 0, reopenAttempts = 0) }
            saveAppRules(rules)
        }
    }

    fun recordDayStats(dateKey: String, screenSec: Int, dataBytes: Long) {
        try {
            val raw = prefs.getString("daily_history_json", "{}") ?: "{}"
            val obj = JSONObject(raw)
            val entry = JSONObject().apply {
                put("sec", screenSec)
                put("bytes", dataBytes)
            }
            obj.put(dateKey, entry)
            // Keep last 21 days to keep prefs lightweight
            val keys = mutableListOf<String>()
            val it = obj.keys()
            while (it.hasNext()) keys.add(it.next())
            keys.sort()
            while (keys.size > 21) {
                obj.remove(keys.removeAt(0))
            }
            prefs.edit().putString("daily_history_json", obj.toString()).apply()
        } catch (_: Exception) { }
    }

    fun getDailyHistoryMap(): Map<String, Pair<Int, Long>> {
        val map = mutableMapOf<String, Pair<Int, Long>>()
        try {
            val raw = prefs.getString("daily_history_json", "{}") ?: "{}"
            val obj = JSONObject(raw)
            val it = obj.keys()
            while (it.hasNext()) {
                val k = it.next()
                val e = obj.optJSONObject(k) ?: continue
                map[k] = Pair(e.optInt("sec", 0), e.optLong("bytes", 0L))
            }
        } catch (_: Exception) { }
        // Always include live today stats
        map[todayStr()] = Pair(phoneSecondsUsedToday, dataUsedTodayBytes)
        return map
    }

    var userName: String
        get() = prefs.getString("user_name", "") ?: ""
        set(v) = prefs.edit().putString("user_name", v).apply()

    var isDarkMode: Boolean
        get() = prefs.getBoolean("is_dark_mode", true)
        set(v) = prefs.edit().putBoolean("is_dark_mode", v).apply()

    var appLanguage: String
        get() = prefs.getString("app_language", if (prefs.getBoolean("is_arabic", true)) "ar" else "en") ?: "ar"
        set(v) = prefs.edit().putString("app_language", v).putBoolean("is_arabic", v == "ar").apply()

    var languageChosen: Boolean
        get() = prefs.getBoolean("language_chosen", false)
        set(v) = prefs.edit().putBoolean("language_chosen", v).apply()

    var autoLocationEnabled: Boolean
        get() = prefs.getBoolean("auto_location_enabled", true)
        set(v) = prefs.edit().putBoolean("auto_location_enabled", v).apply()

    var isArabic: Boolean
        get() = appLanguage == "ar"
        set(v) { appLanguage = if (v) "ar" else "en" }

    var dailyTimerEnabled: Boolean
        get() = prefs.getBoolean("daily_timer_enabled", true)
        set(v) = prefs.edit().putBoolean("daily_timer_enabled", v).apply()

    var totalTasbeehCount: Int
        get() = prefs.getInt("total_tasbeeh_count", 0)
        set(v) = prefs.edit().putInt("total_tasbeeh_count", v).apply()

    var selectedBeadTheme: Int
        get() = prefs.getInt("selected_bead_theme", 0)
        set(v) = prefs.edit().putInt("selected_bead_theme", v).apply()

    var selectedTasbeehIndex: Int
        get() = prefs.getInt("selected_tasbeeh_idx", 0)
        set(v) = prefs.edit().putInt("selected_tasbeeh_idx", v).apply()

    var dailyPhoneLimitMinutes: Int
        get() = prefs.getInt("daily_phone_limit_min", 180)
        set(v) = prefs.edit().putInt("daily_phone_limit_min", v).apply()

    var maxReopenAttempts: Int
        get() = prefs.getInt("max_reopen_attempts", 2)
        set(v) = prefs.edit().putInt("max_reopen_attempts", v).apply()

    var phoneSecondsUsedToday: Int
        get() { ensureToday(); return prefs.getInt("phone_seconds_used", 0) }
        set(v) = prefs.edit().putInt("phone_seconds_used", v).apply()

    var dataUsedTodayBytes: Long
        get() { ensureToday(); return prefs.getLong("data_used_today_bytes", 0L) }
        set(v) = prefs.edit().putLong("data_used_today_bytes", v).apply()

    var isPhoneLockedToday: Boolean
        get() { ensureToday(); return prefs.getBoolean("is_phone_locked_today", false) }
        set(v) = prefs.edit().putBoolean("is_phone_locked_today", v).apply()

    var lockReason: String
        get() = prefs.getString("lock_reason", "") ?: ""
        set(v) = prefs.edit().putString("lock_reason", v).apply()

    var prayerLockEnabled: Boolean
        get() = prefs.getBoolean("prayer_lock_enabled", true)
        set(v) = prefs.edit().putBoolean("prayer_lock_enabled", v).apply()

    var seasonThemeOverride: String
        get() = prefs.getString("season_theme_override", "AUTO") ?: "AUTO"
        set(v) = prefs.edit().putString("season_theme_override", v).apply()

    var hijriOffsetDays: Int
        get() = prefs.getInt("hijri_offset_days", 0)
        set(v) = prefs.edit().putInt("hijri_offset_days", v.coerceIn(-2, 2)).apply()

    var iqamaAudioEnabled: Boolean
        get() = prefs.getBoolean("iqama_audio_enabled", true)
        set(v) = prefs.edit().putBoolean("iqama_audio_enabled", v).apply()

    var iqamaDelayMinutes: Int
        get() = prefs.getInt("iqama_delay_minutes", 15)
        set(v) = prefs.edit().putInt("iqama_delay_minutes", v.coerceIn(5, 30)).apply()

    var adhanAudioEnabled: Boolean
        get() = prefs.getBoolean("adhan_audio_enabled", true)
        set(v) = prefs.edit().putBoolean("adhan_audio_enabled", v).apply()

    var mosqueAutoSilentEnabled: Boolean
        get() = prefs.getBoolean("mosque_auto_silent", true)
        set(v) = prefs.edit().putBoolean("mosque_auto_silent", v).apply()

    var savedRingerMode: Int
        get() = prefs.getInt("saved_ringer_mode", -1)
        set(v) = prefs.edit().putInt("saved_ringer_mode", v).apply()

    var postPrayerAdhkarEnabled: Boolean
        get() = prefs.getBoolean("post_prayer_adhkar_enabled", true)
        set(v) = prefs.edit().putBoolean("post_prayer_adhkar_enabled", v).apply()

    var pendingAdhkarPrayerKey: String
        get() = prefs.getString("pending_adhkar_prayer_key", "") ?: ""
        set(v) = prefs.edit().putString("pending_adhkar_prayer_key", v).apply()

    var lastAdhkarCompletedKey: String
        get() = prefs.getString("last_adhkar_completed_key", "") ?: ""
        set(v) = prefs.edit().putString("last_adhkar_completed_key", v).apply()

    var bedtimeEnabled: Boolean
        get() = prefs.getBoolean("bedtime_enabled", false)
        set(v) = prefs.edit().putBoolean("bedtime_enabled", v).apply()

    var bedtimeStartMinute: Int
        get() = prefs.getInt("bedtime_start_min", 0)
        set(v) = prefs.edit().putInt("bedtime_start_min", v).apply()

    var sleepAdhkarReminderEnabled: Boolean
        get() = prefs.getBoolean("sleep_adhkar_rem_enabled", true)
        set(v) = prefs.edit().putBoolean("sleep_adhkar_rem_enabled", v).apply()

    var scheduleReminderMinutes: Int
        get() = prefs.getInt("schedule_reminder_minutes", 5)
        set(v) = prefs.edit().putInt("schedule_reminder_minutes", v.coerceIn(5, 60)).apply()

    var lastMushafPage: Int
        get() = prefs.getInt("last_mushaf_page", 1)
        set(v) = prefs.edit().putInt("last_mushaf_page", v.coerceIn(1, 604)).apply()

    var mushafNightMode: Boolean
        get() = prefs.getBoolean("mushaf_night_mode", false)
        set(v) = prefs.edit().putBoolean("mushaf_night_mode", v).apply()

    fun getScheduleItems(): MutableList<ScheduleItem> {
        val raw = prefs.getString("daily_schedule_json", "[]") ?: "[]"
        val arr = JSONArray(raw)
        val list = mutableListOf<ScheduleItem>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val daysArr = o.optJSONArray("days")
            val daysList = mutableListOf<Int>()
            if (daysArr != null) {
                for (dIdx in 0 until daysArr.length()) {
                    daysList.add(daysArr.optInt(dIdx))
                }
            }
            list.add(
                ScheduleItem(
                    id = o.optString("id", "${i}"),
                    title = o.optString("title", ""),
                    hour = o.optInt("h", 16),
                    minute = o.optInt("m", 0),
                    enabled = o.optBoolean("en", true),
                    doneDate = o.optString("done", ""),
                    days = daysList,
                    endHour = o.optInt("eh", -1),
                    endMinute = o.optInt("em", -1),
                    statusDate = o.optString("sdate", o.optString("done", "")),
                    statusState = o.optString("sstate", if (o.optString("done", "").isNotEmpty()) "done" else "")
                )
            )
        }
        return list.sortedBy { it.hour * 60 + it.minute }.toMutableList()
    }

    fun saveScheduleItems(items: List<ScheduleItem>) {
        val arr = JSONArray()
        for (it in items) {
            arr.put(JSONObject().apply {
                put("id", it.id)
                put("title", it.title)
                put("h", it.hour)
                put("m", it.minute)
                put("en", it.enabled)
                put("done", it.doneDate)
                put("days", JSONArray().apply { it.days.forEach { d -> put(d) } })
                put("eh", it.endHour)
                put("em", it.endMinute)
                put("sdate", it.statusDate)
                put("sstate", it.statusState)
            })
        }
        prefs.edit().putString("daily_schedule_json", arr.toString()).apply()
    }

    var bedtimeStartHour: Int
        get() = prefs.getInt("bedtime_start_hour", 23)
        set(v) = prefs.edit().putInt("bedtime_start_hour", v).apply()

    var bedtimeEndHour: Int
        get() = prefs.getInt("bedtime_end_hour", 6)
        set(v) = prefs.edit().putInt("bedtime_end_hour", v).apply()

    var prayerDurationMinutes: Int
        get() = prefs.getInt("prayer_duration_min", 30)
        set(v) = prefs.edit().putInt("prayer_duration_min", v).apply()

    var cityName: String
        get() = prefs.getString("city_name", "Zagazig (Al-Sharqia)") ?: "Zagazig (Al-Sharqia)"
        set(v) = prefs.edit().putString("city_name", v).apply()

    var latitude: Double
        get() = java.lang.Double.longBitsToDouble(prefs.getLong("lat", java.lang.Double.doubleToRawLongBits(30.5877)))
        set(v) = prefs.edit().putLong("lat", java.lang.Double.doubleToRawLongBits(v)).apply()

    var longitude: Double
        get() = java.lang.Double.longBitsToDouble(prefs.getLong("lon", java.lang.Double.doubleToRawLongBits(31.5020)))
        set(v) = prefs.edit().putLong("lon", java.lang.Double.doubleToRawLongBits(v)).apply()

    var timezoneOffset: Double
        get() = java.lang.Double.longBitsToDouble(prefs.getLong("tz", java.lang.Double.doubleToRawLongBits(2.0)))
        set(v) = prefs.edit().putLong("tz", java.lang.Double.doubleToRawLongBits(v)).apply()

    var updateRepo: String
        get() = (prefs.getString("update_repo", UpdateManager.DEFAULT_REPO) ?: "").ifBlank { UpdateManager.DEFAULT_REPO }
        set(v) = prefs.edit().putString("update_repo", v.trim().ifBlank { UpdateManager.DEFAULT_REPO }).apply()

    var dataLimitEnabled: Boolean
        get() = prefs.getBoolean("data_limit_enabled", false)
        set(v) = prefs.edit().putBoolean("data_limit_enabled", v).apply()

    var dataLimitMb: Int
        get() = prefs.getInt("data_limit_mb", 2048) // Default 2 GB
        set(v) = prefs.edit().putInt("data_limit_mb", v).apply()

    var dataUsedBytes: Long
        get() = prefs.getLong("data_used_bytes", 0L)
        set(v) = prefs.edit().putLong("data_used_bytes", v).apply()

    var lastTrafficSnapshot: Long
        get() = prefs.getLong("last_traffic_snapshot", -1L)
        set(v) = prefs.edit().putLong("last_traffic_snapshot", v).apply()

    var isInternetBlockedByQuota: Boolean
        get() = prefs.getBoolean("internet_blocked_quota", false)
        set(v) = prefs.edit().putBoolean("internet_blocked_quota", v).apply()

    var webSafetyEnabled: Boolean
        get() = prefs.getBoolean("web_safety_enabled", false)
        set(v) = prefs.edit().putBoolean("web_safety_enabled", v).apply()

    fun getAppRules(): MutableList<AppRule> {
        val raw = prefs.getString("app_rules_json", "[]") ?: "[]"
        val arr = JSONArray(raw)
        val list = mutableListOf<AppRule>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            list.add(
                AppRule(
                    packageName = o.getString("pkg"),
                    displayName = o.getString("name"),
                    dailyLimitMinutes = o.optInt("limit", 60),
                    secondsUsedToday = o.optInt("used", 0),
                    reopenAttempts = o.optInt("viol", 0)
                )
            )
        }
        return list
    }

    fun saveAppRules(rules: List<AppRule>) {
        val arr = JSONArray()
        for (r in rules) {
            arr.put(JSONObject().apply {
                put("pkg", r.packageName)
                put("name", r.displayName)
                put("limit", r.dailyLimitMinutes)
                put("used", r.secondsUsedToday)
                put("viol", r.reopenAttempts)
            })
        }
        prefs.edit().putString("app_rules_json", arr.toString()).apply()
    }

    fun resetAllToday() {
        prefs.edit()
            .putInt("phone_seconds_used", 0)
            .putBoolean("is_phone_locked_today", false)
            .putString("lock_reason", "")
            .putString("pending_adhkar_prayer_key", "")
            .apply()
        saveAppRules(getAppRules().map { it.copy(secondsUsedToday = 0, reopenAttempts = 0) })
    }

    fun getPrayerTaskStatus(dateOrDayKey: String, prayerKey: String): String {
        return prefs.getString("prayer_task_${dateOrDayKey}_$prayerKey", "") ?: ""
    }

    fun setPrayerTaskStatus(dateOrDayKey: String, prayerKey: String, status: String) {
        prefs.edit().putString("prayer_task_${dateOrDayKey}_$prayerKey", status).apply()
    }

    fun recordTaskDayPct(dateStr: String, pct: Int) {
        prefs.edit().putInt("task_pct_$dateStr", pct.coerceIn(0, 100)).apply()
    }

    fun getTaskDayPct(dateStr: String): Int {
        return prefs.getInt("task_pct_$dateStr", 0).coerceIn(0, 100)
    }

    var dailyResetMillis: Long
        get() = prefs.getLong("daily_reset_ms", 0L)
        set(v) = prefs.edit().putLong("daily_reset_ms", v).apply()

    var weeklyResetMillis: Long
        get() = prefs.getLong("weekly_reset_ms", 0L)
        set(v) = prefs.edit().putLong("weekly_reset_ms", v).apply()

    private fun currentIsoWeek(): String {
        val c = Calendar.getInstance()
        return "${c.get(Calendar.YEAR)}-W${c.get(Calendar.WEEK_OF_YEAR)}"
    }

    fun ensureCurrentWeek() {
        val wk = currentIsoWeek()
        val saved = prefs.getString("last_iso_week", "") ?: ""
        if (saved != wk) {
            val startOfWeekMs = Calendar.getInstance().apply {
                set(Calendar.DAY_OF_WEEK, firstDayOfWeek)
                set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            prefs.edit()
                .putString("last_iso_week", wk)
                .putString("daily_history_json", "{}")
                .putLong("weekly_reset_ms", startOfWeekMs)
                .apply()
        }
    }

    fun resetTodayUsageOnly() {
        val now = System.currentTimeMillis()
        phoneSecondsUsedToday = 0
        dataUsedTodayBytes = 0L
        isPhoneLockedToday = false
        lockReason = ""
        dailyResetMillis = now
        val rules = getAppRules()
        for (r in rules) { r.secondsUsedToday = 0; r.reopenAttempts = 0; r.graceUsedDate = "" }
        saveAppRules(rules)
    }

    fun resetWeeklyUsage() {
        val now = System.currentTimeMillis()
        prefs.edit()
            .putString("daily_history_json", "{}")
            .putString("last_iso_week", currentIsoWeek())
            .putLong("weekly_reset_ms", now)
            .apply()
        resetTodayUsageOnly()
    }

    fun canUseFiveMinGrace(pkg: String): Boolean {
        if (pkg.isBlank()) return false
        val rule = getAppRules().firstOrNull { it.packageName.equals(pkg, ignoreCase = true) } ?: return false
        return rule.graceUsedDate != todayStr()
    }

    fun grantFiveMinGrace(pkg: String): Boolean {
        if (pkg.isBlank()) return false
        val rules = getAppRules()
        val rule = rules.firstOrNull { it.packageName.equals(pkg, ignoreCase = true) } ?: return false
        if (rule.graceUsedDate == todayStr()) return false
        rule.graceUsedDate = todayStr()
        // Give 5 full extra minutes (300s) before blocking again
        val limitSec = rule.dailyLimitMinutes * 60
        rule.secondsUsedToday = maxOf(0, limitSec - 300)
        rule.reopenAttempts = 0
        saveAppRules(rules)
        return true
    }

    var prayerBanUntilMs: Long
        get() = prefs.getLong("prayer_ban_until_ms", 0L)
        set(v) = prefs.edit().putLong("prayer_ban_until_ms", v).apply()

    var scheduleWarnedDate: String
        get() = prefs.getString("schedule_warned_date", "") ?: ""
        set(v) = prefs.edit().putString("schedule_warned_date", v).apply()

    var userAvatarPath: String
        get() = prefs.getString("user_avatar_path", "") ?: ""
        set(v) = prefs.edit().putString("user_avatar_path", v).apply()

    var lastAdhanPlayedKey: String
        get() = prefs.getString("last_adhan_played_key", "") ?: ""
        set(v) = prefs.edit().putString("last_adhan_played_key", v).apply()

    var lastIqamaPlayedKey: String
        get() = prefs.getString("last_iqama_played_key", "") ?: ""
        set(v) = prefs.edit().putString("last_iqama_played_key", v).apply()

    var userAge: Int
        get() = prefs.getInt("user_age", 0)
        set(v) = prefs.edit().putInt("user_age", v).apply()

    var userRole: String
        get() = prefs.getString("user_role", "") ?: ""
        set(v) = prefs.edit().putString("user_role", v).apply()

    val isParentRole: Boolean
        get() = userRole == "parent" || userAge >= 16

    fun exportToMtkJson(): String {
        val root = org.json.JSONObject()
        root.put("format", "MTK_BACKUP_V1")
        root.put("exported_at", System.currentTimeMillis())
        val data = org.json.JSONObject()
        for ((k, v) in prefs.all) {
            if (v == null) continue
            val entry = org.json.JSONObject()
            when (v) {
                is Boolean -> { entry.put("t", "b"); entry.put("v", v) }
                is Int -> { entry.put("t", "i"); entry.put("v", v) }
                is Long -> { entry.put("t", "l"); entry.put("v", v) }
                is Float -> { entry.put("t", "f"); entry.put("v", v.toDouble()) }
                is String -> { entry.put("t", "s"); entry.put("v", v) }
                else -> continue
            }
            data.put(k, entry)
        }
        root.put("prefs", data)
        return root.toString(2)
    }

    fun importFromMtkJson(raw: String): Boolean {
        return try {
            val root = org.json.JSONObject(raw)
            if (root.optString("format") != "MTK_BACKUP_V1") return false
            val data = root.optJSONObject("prefs") ?: return false
            val ed = prefs.edit()
            val keys = data.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val entry = data.optJSONObject(k) ?: continue
                when (entry.optString("t")) {
                    "b" -> ed.putBoolean(k, entry.optBoolean("v"))
                    "i" -> ed.putInt(k, entry.optInt("v"))
                    "l" -> ed.putLong(k, entry.optLong("v"))
                    "f" -> ed.putFloat(k, entry.optDouble("v").toFloat())
                    "s" -> ed.putString(k, entry.optString("v"))
                }
            }
            ed.apply()
            true
        } catch (_: Exception) {
            false
        }
    }

    var googleEmail: String
        get() = prefs.getString("google_email", "") ?: ""
        set(v) = prefs.edit().putString("google_email", v).apply()

    var familyCode: String
        get() = prefs.getString("family_code", "") ?: ""
        set(v) = prefs.edit().putString("family_code", v).apply()

    val deviceChildId: String
        get() {
            var id = prefs.getString("device_child_id", "") ?: ""
            if (id.isEmpty()) {
                id = "child_" + java.util.UUID.randomUUID().toString().take(8)
                prefs.edit().putString("device_child_id", id).apply()
            }
            return id
        }

    var lastRemoteCmdTs: Long
        get() = prefs.getLong("last_remote_cmd_ts", 0L)
        set(v) = prefs.edit().putLong("last_remote_cmd_ts", v).apply()
}
