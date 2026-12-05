package com.muslimtimekeeper.app.ui

import android.app.AlertDialog
import android.app.Dialog
import android.app.TimePickerDialog
import android.app.admin.DevicePolicyManager
import android.app.usage.UsageStatsManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Paint
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.view.animation.OvershootInterpolator
import android.Manifest
import android.app.NotificationManager
import android.hardware.GeomagneticField
import android.location.Geocoder
import java.util.TimeZone
import android.location.LocationManager
import androidx.core.app.ActivityCompat
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.icu.util.IslamicCalendar
import android.media.MediaPlayer
import android.net.Uri
import android.net.VpnService
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.muslimtimekeeper.app.R
import com.muslimtimekeeper.app.core.AdhkarData
import com.muslimtimekeeper.app.core.MuslimAiEngine
import com.muslimtimekeeper.app.core.AppRule
import com.muslimtimekeeper.app.core.PrayerCalculator
import com.muslimtimekeeper.app.core.PrefsStore
import com.muslimtimekeeper.app.core.QuranData
import com.muslimtimekeeper.app.core.ScheduleItem
import com.muslimtimekeeper.app.core.Strings
import com.muslimtimekeeper.app.core.UpdateManager
import com.muslimtimekeeper.app.service.DeviceAdminProtectionReceiver
import com.muslimtimekeeper.app.service.GuardianService
import com.muslimtimekeeper.app.service.SafeDnsVpnService
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {
    private lateinit var store: PrefsStore
    private var parentUnlocked = false
    private var currentTab = 0
    private var testPlayer: MediaPlayer? = null
    private var prayerWaveView: AdhanWaveView? = null
    private var tasbeehTts: TextToSpeech? = null
    private var tasbeehSessionCount = 0
    private var adhkarCategory = 0 // 0=Daily, 1=Morning, 2=Evening, 3=Sleep, 4=Waking
    private var adhkarCatIdx = 0
    private var manageSubTab = 0 // 0=Apps, 1=Data, 2=Safety
    private var mushafDownloading = false
    private var mushafDownloadCancelled = false
    private var showFadlInTasbeeh = true
    private var adhkarMenuOpen = true
    private var adhkarFontSp = 22f
    private lateinit var contentContainer: FrameLayout
    private lateinit var navButtons: List<TextView>
    private var liquidNavBar: LiquidGlassNavBar? = null
    private var permissionsGateSkipped = false
    private var waterRippleOverlay: WaterRippleOverlay? = null
    private lateinit var lockStatusChip: TextView

    private var liveTimerTv: TextView? = null
    private var livePctTv: TextView? = null
    private var liveBar: ProgressBar? = null
    private var liveMosqueSky: MosqueSkyView? = null
    private var selectedScheduleDay: Int = Calendar.getInstance().get(Calendar.DAY_OF_WEEK)
    private var selectedPrayerKey: String? = null
    private val uiHandler = Handler(Looper.getMainLooper())
    private val liveClockRunnable = object : Runnable {
        override fun run() {
            if (currentTab == 0) updateLiveTimerUi()
            if (currentTab == 4) updateLiveMosqueSky()
            uiHandler.postDelayed(this, 1000L)
        }
    }

    private val muslimAiHistory = mutableListOf<Pair<Boolean, String>>() // Pair(isUser, text)

    private val googleAccountPickerLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == RESULT_OK) {
            val email = res.data?.getStringExtra(android.accounts.AccountManager.KEY_ACCOUNT_NAME) ?: ""
            if (email.isNotBlank()) {
                store.googleEmail = email
                if (store.userName.isBlank()) {
                    store.userName = email.substringBefore("@")
                }
                Toast.makeText(this, if (store.isArabic) "✅ تم تسجيل الدخول بحساب جوجل: $email" else "✅ Signed in: $email", Toast.LENGTH_LONG).show()
                buildShell()
                renderTab(currentTab)
            }
        }
    }

    private fun launchGoogleAccountSignIn() {
        try {
            val intent = android.accounts.AccountManager.newChooseAccountIntent(
                null, null, arrayOf("com.google"), null, null, null, null
            )
            googleAccountPickerLauncher.launch(intent)
        } catch (_: Exception) {
            Toast.makeText(this, if (store.isArabic) "⚠️ تعذر فتح قائمة حسابات جوجل" else "⚠️ Could not open Google account picker", Toast.LENGTH_SHORT).show()
        }
    }

    private fun openParentRemoteDashboard() {
        val ar = store.isArabic
        if (store.familyCode.length < 4) {
            store.familyCode = com.muslimtimekeeper.app.core.FamilyCloudSync.generateFamilyCode()
        }
        val code = store.familyCode

        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(16))
            background = NeonGlassStyle.curvedNeonCard(this@MainActivity, store.isDarkMode, "#38BDF8", 24)
        }
        box.addView(TextView(this).apply {
            text = if (ar) "👨‍👩‍👦 لوحة متابعة الأبناء عن بُعد (Firebase Live)" else "👨‍👩‍👦 Remote Child Monitor (Firebase Live)"
            textSize = 16f; setTypeface(null, Typeface.BOLD); setTextColor(Color.parseColor("#38BDF8"))
            gravity = Gravity.CENTER; setPadding(0, 0, 0, dp(6))
        })
        box.addView(TextView(this).apply {
            text = if (ar) "كود الربط العائلي الخاص بك:  $code\n(أدخله في هاتف ابنك من تبويب الإدارة ← الربط العائلي)" else "Your Family Pairing Code: $code"
            textSize = 13f; setTypeface(null, Typeface.BOLD); setTextColor(Color.parseColor("#FDE68A"))
            gravity = Gravity.CENTER; setPadding(0, 0, 0, dp(10))
        })

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(420))
        }
        val listCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val loadingTv = TextView(this).apply {
            text = if (ar) "⏳ جاري تحميل تقارير الأبناء الحية من السحابة..." else "⏳ Loading live child reports..."
            textSize = 13f; setTextColor(textMuted()); gravity = Gravity.CENTER; setPadding(0, dp(20), 0, dp(20))
        }
        listCol.addView(loadingTv)
        scroll.addView(listCol)
        box.addView(scroll)

        val dlg = AlertDialog.Builder(this).setView(box).create()
        dlg.window?.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))

        val closeBtn = TextView(this).apply {
            text = if (ar) "إغلاق" else "Close"; gravity = Gravity.CENTER; textSize = 13.5f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE)
            background = gradientBg("#475569", "#334155", 16); setPadding(dp(14), dp(10), dp(14), dp(10))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(10) }
            setOnClickListener { dlg.dismiss() }
        }
        box.addView(closeBtn)
        dlg.show()

        Thread {
            val children = com.muslimtimekeeper.app.core.FamilyCloudSync.fetchLinkedChildren(code)
            uiHandler.post {
                listCol.removeAllViews()
                if (children.isEmpty()) {
                    listCol.addView(TextView(this@MainActivity).apply {
                        text = if (ar) "لا يوجد أبناء مربوطون بهذا الكود ($code) بعد.\nافتح التطبيق على هاتف ابنك (فئة ≤ 15 سنة) وأدخل الكود $code واضغط «مزامنة الآن»." else "No linked children yet for code $code."
                        textSize = 13f; setTextColor(textPrimary()); gravity = Gravity.CENTER; setPadding(dp(8), dp(24), dp(8), dp(24))
                    })
                    return@post
                }
                for (ch in children) {
                    val cCard = LinearLayout(this@MainActivity).apply {
                        orientation = LinearLayout.VERTICAL
                        background = NeonGlassStyle.curvedNeonCard(this@MainActivity, store.isDarkMode, if (ch.isBanned) "#EF4444" else "#10B981", 18)
                        setPadding(dp(12), dp(12), dp(12), dp(14))
                        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(12) }
                    }
                    val agoMin = maxOf(0L, (System.currentTimeMillis() - ch.lastSeenMs) / 60_000L)
                    cCard.addView(TextView(this@MainActivity).apply {
                        text = "👦 ${ch.name} (${ch.age} سنة)  •  آخر تحديث منذ $agoMin د"
                        textSize = 14.5f; setTypeface(null, Typeface.BOLD); setTextColor(Color.parseColor("#34D399"))
                    })
                    val tH = ch.todayTotalMinutes / 60; val tM = ch.todayTotalMinutes % 60
                    val wH = ch.weeklyTotalMinutes / 60; val wM = ch.weeklyTotalMinutes % 60
                    cCard.addView(TextView(this@MainActivity).apply {
                        text = if (ar) "⏱️ استخدام اليوم: ${tH}س ${tM}د  |  الأسبوع: ${wH}س ${wM}د" else "⏱️ Today: ${tH}h ${tM}m | Week: ${wH}h ${wM}m"
                        textSize = 12.5f; setTypeface(null, Typeface.BOLD); setTextColor(textPrimary()); setPadding(0, dp(4), 0, dp(4))
                    })
                    if (ch.isBanned) {
                        cCard.addView(TextView(this@MainActivity).apply {
                            text = if (ar) "⛔ الهاتف متبند حاليًا (متبقي ${ch.banRemainingMinutes} دقيقة)" else "⛔ Phone currently banned (${ch.banRemainingMinutes}m left)"
                            textSize = 12.5f; setTypeface(null, Typeface.BOLD); setTextColor(Color.parseColor("#F87171"))
                        })
                    }
                    // Prayer statuses summary
                    val pSummary = listOf("Fajr" to "الفجر", "Dhuhr" to "الظهر", "Asr" to "العصر", "Maghrib" to "المغرب", "Isha" to "العشاء")
                        .joinToString("  ") { (k, nm) ->
                            val ic = when (ch.prayers[k]) { "done" -> "✅"; "excused" -> "🟡"; "missed" -> "❌"; else -> "⏳" }
                            "$nm $ic"
                        }
                    cCard.addView(TextView(this@MainActivity).apply {
                        text = pSummary; textSize = 11.5f; setTextColor(Color.parseColor("#FDE68A")); setPadding(0, dp(4), 0, dp(8))
                    })

                    // Remote Control Buttons (Unban + Add 30m)
                    val ctrlRow = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.HORIZONTAL; layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) } }
                    ctrlRow.addView(TextView(this@MainActivity).apply {
                        text = if (ar) "🔓 فك التبنيد عن بُعد" else "🔓 Remote Unban"
                        gravity = Gravity.CENTER; textSize = 12f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE)
                        background = gradientBg("#059669", "#10B981", 12); setPadding(dp(10), dp(8), dp(10), dp(8))
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) }
                        setOnClickListener {
                            Thread {
                                val ok = com.muslimtimekeeper.app.core.FamilyCloudSync.sendRemoteCommand(code, ch.childId, "UNBAN")
                                uiHandler.post { Toast.makeText(this@MainActivity, if (ok) "✅ تم إرسال أمر فك التبنيد لهاتف ${ch.name}!" else "⚠️ تعذر الإرسال", Toast.LENGTH_LONG).show() }
                            }.start()
                        }
                    })
                    ctrlRow.addView(TextView(this@MainActivity).apply {
                        text = if (ar) "⏱️ +30 دقيقة" else "⏱️ +30 Min"
                        gravity = Gravity.CENTER; textSize = 12f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE)
                        background = gradientBg("#0284C7", "#0EA5E9", 12); setPadding(dp(10), dp(8), dp(10), dp(8))
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                        setOnClickListener {
                            Thread {
                                val ok = com.muslimtimekeeper.app.core.FamilyCloudSync.sendRemoteCommand(code, ch.childId, "ADD_30_MIN")
                                uiHandler.post { Toast.makeText(this@MainActivity, if (ok) "✅ تم إرسال +30 دقيقة لهاتف ${ch.name}!" else "⚠️ تعذر الإرسال", Toast.LENGTH_LONG).show() }
                            }.start()
                        }
                    })
                    cCard.addView(ctrlRow)
                    cCard.addView(TextView(this@MainActivity).apply {
                        text = if (ar) "🌐 تحديد باقة الإنترنت للابن عن بُعد (MB)" else "🌐 Set Remote Internet Quota (MB)"
                        gravity = Gravity.CENTER; textSize = 12f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE)
                        background = gradientBg("#7C3AED", "#8B5CF6", 12); setPadding(dp(10), dp(8), dp(10), dp(8))
                        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) }
                        setOnClickListener {
                            val opts = arrayOf("200 MB", "500 MB", "1000 MB (1 GB)", "2000 MB (2 GB)", if (ar) "إلغاء حد الإنترنت" else "Remove Limit")
                            val vals = intArrayOf(200, 500, 1000, 2000, 0)
                            AlertDialog.Builder(this@MainActivity)
                                .setTitle(if (ar) "🌐 حد الإنترنت اليومي لـ ${ch.name}" else "🌐 Daily Data Quota")
                                .setItems(opts) { _, which ->
                                    val mb = vals[which]
                                    Thread {
                                        val ok = com.muslimtimekeeper.app.core.FamilyCloudSync.sendRemoteCommand(code, ch.childId, "SET_DATA_LIMIT", minutes = mb)
                                        uiHandler.post { Toast.makeText(this@MainActivity, if (ok) "✅ تم إرسال حد الإنترنت (${opts[which]}) لهاتف ${ch.name}!" else "⚠️ تعذر الإرسال", Toast.LENGTH_LONG).show() }
                                    }.start()
                                }
                                .show()
                        }
                    })

                    // Detailed Per-App Usage Breakdown (Today & Week) with visual usage bars!
                    cCard.addView(TextView(this@MainActivity).apply {
                        text = if (ar) "📱 التطبيقات التي فتحها اليوم والأسبوع:" else "📱 Apps Used Today & This Week:"
                        textSize = 12f; setTypeface(null, Typeface.BOLD); setTextColor(accentCol()); setPadding(0, dp(2), 0, dp(4))
                    })
                    val maxMin = maxOf(1, ch.apps.maxOfOrNull { it.todayMinutes } ?: 1)
                    for (ap in ch.apps.take(10)) {
                        val aRow = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dp(3), 0, dp(3)) }
                        val aHdr = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
                        aHdr.addView(TextView(this@MainActivity).apply {
                            text = "• ${ap.appName} — اليوم: ${ap.todayMinutes} د | الأسبوع: ${ap.weeklyMinutes} د"
                            textSize = 11.5f; setTextColor(textPrimary())
                            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                        })
                        aHdr.addView(TextView(this@MainActivity).apply {
                            text = if (ar) "🚫 قفل/تقييد" else "🚫 Block"
                            textSize = 10.5f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE)
                            background = gradientBg("#DC2626", "#EF4444", 10); setPadding(dp(8), dp(4), dp(8), dp(4))
                            setOnClickListener {
                                val opts = arrayOf(if (ar) "🚫 حظر كامل اليوم" else "🚫 Block All Day", "⏱️ 15 دقيقة", "⏱️ 30 دقيقة", "⏱️ 60 دقيقة")
                                val minsArr = intArrayOf(0, 15, 30, 60)
                                AlertDialog.Builder(this@MainActivity)
                                    .setTitle(if (ar) "تقييد ${ap.appName} على هاتف ${ch.name}" else "Restrict ${ap.appName}")
                                    .setItems(opts) { _, which ->
                                        val lim = minsArr[which]
                                        Thread {
                                            val ok = com.muslimtimekeeper.app.core.FamilyCloudSync.sendRemoteCommand(code, ch.childId, "LIMIT_APP", pkg = ap.packageName, appName = ap.appName, minutes = lim)
                                            uiHandler.post { Toast.makeText(this@MainActivity, if (ok) "✅ تم إرسال أمر تقييد ${ap.appName}!" else "⚠️ تعذر الإرسال", Toast.LENGTH_LONG).show() }
                                        }.start()
                                    }
                                    .show()
                            }
                        })
                        aRow.addView(aHdr)
                        aRow.addView(ProgressBar(this@MainActivity, null, android.R.attr.progressBarStyleHorizontal).apply {
                            max = maxMin; progress = ap.todayMinutes
                            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(6))
                        })
                        cCard.addView(aRow)
                    }
                    listCol.addView(cCard)
                }
            }
        }.start()
    }

    private val exportMtkLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) {
            try {
                val json = store.exportToMtkJson()
                contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                Toast.makeText(this, if (store.isArabic) "✅ تم تصدير ملف النسخة الاحتياطية (.mtk) بنجاح!" else "✅ Backup (.mtk) exported!", Toast.LENGTH_LONG).show()
            } catch (_: Exception) {
                Toast.makeText(this, if (store.isArabic) "⚠️ تعذر تصدير الملف" else "⚠️ Export failed", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private val importMtkLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            importMtkFromUri(uri)
        }
    }

    private fun importMtkFromUri(uri: Uri) {
        try {
            val raw = contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.readText() ?: ""
            if (store.importFromMtkJson(raw)) {
                Toast.makeText(this, if (store.isArabic) "✅ تم استرجاع كل إعداداتك وجداولك بنجاح!" else "✅ All settings & schedules restored!", Toast.LENGTH_LONG).show()
                buildShell()
                renderTab(0)
            } else {
                Toast.makeText(this, if (store.isArabic) "❌ هذا الملف ليس نسخة احتياطية صالحة (.mtk)" else "❌ Invalid .mtk backup file", Toast.LENGTH_LONG).show()
            }
        } catch (_: Exception) {
            Toast.makeText(this, if (store.isArabic) "⚠️ تعذر قراءة ملف النسخة الاحتياطية" else "⚠️ Could not read backup file", Toast.LENGTH_SHORT).show()
        }
    }

    private fun promptAgeAndRole() {
        val ar = store.isArabic
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(22), dp(20), dp(22), dp(18))
            background = NeonGlassStyle.curvedNeonCard(this@MainActivity, store.isDarkMode, "#38BDF8", 26)
        }
        box.addView(TextView(this).apply {
            text = if (ar) "👥 اختر الفئة العمرية ونوع الحساب" else "👥 Choose Age Group & Role"
            textSize = 16.5f; setTypeface(null, Typeface.BOLD); setTextColor(Color.parseColor("#38BDF8"))
            gravity = Gravity.CENTER; setPadding(0, 0, 0, dp(8))
        })
        box.addView(TextView(this).apply {
            text = if (ar)
                "يتم ضبط خصائص التطبيق تلقائيًا حسب العمر:\n• حتى 15 سنة (طفل/طالب): يشمل المراقبة والمؤقتات وحماية الويب والتبنيد.\n• 16 سنة فأكثر (والد/كبير): واجهة عبادة وتنظيم بدون قيود المراقبة."
            else
                "App features adapt to your age:\n• Up to 15 (Child/Student): Full timers, Safe DNS & limits.\n• 16+ (Parent/Adult): Clean worship & schedule experience."
            textSize = 12.5f; setTextColor(textPrimary()); gravity = Gravity.CENTER; setPadding(0, 0, 0, dp(14))
        })
        val ageInput = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            if (store.userAge > 0) setText(store.userAge.toString())
            hint = if (ar) "اكتب عمرك بالأرقام (مثال: 15 أو 35)" else "Enter your age (e.g. 15 or 35)"
            setTextColor(textPrimary()); setHintTextColor(textMuted())
            background = gradientBg(btnNeutralBg(), btnNeutralBg(), 14)
            setPadding(dp(14), dp(10), dp(14), dp(10))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(12) }
        }
        box.addView(ageInput)

        val dlg = AlertDialog.Builder(this).setView(box).setCancelable(false).create()
        dlg.window?.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))

        box.addView(TextView(this).apply {
            text = if (ar) "👦 فئة الأطفال / الطلاب (حتى 15 سنة — وضع المراقبة)" else "👦 Child / Student (Up to 15 — Monitored)"
            gravity = Gravity.CENTER; textSize = 13f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE)
            background = gradientBg("#0284C7", "#0EA5E9", 16)
            setPadding(dp(14), dp(11), dp(14), dp(11))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) }
            setOnClickListener {
                val ageVal = ageInput.text.toString().toIntOrNull()?.coerceIn(5, 15) ?: 15
                store.userAge = ageVal
                store.userRole = "child"
                dlg.dismiss()
                buildShell()
                renderTab(0)
            }
        })
        box.addView(TextView(this).apply {
            text = if (ar) "👨‍👩‍👦 فئة الوالد / الكبار (16 سنة فأكثر — وضع التحكم)" else "👨‍👩‍👦 Parent / Adult (16+ — Control Mode)"
            gravity = Gravity.CENTER; textSize = 13f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE)
            background = gradientBg("#059669", "#10B981", 16)
            setPadding(dp(14), dp(11), dp(14), dp(11))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            setOnClickListener {
                val ageVal = ageInput.text.toString().toIntOrNull()?.coerceAtLeast(16) ?: 18
                store.userAge = ageVal
                store.userRole = "parent"
                store.dailyTimerEnabled = false
                store.bedtimeEnabled = false
                store.webSafetyEnabled = false
                dlg.dismiss()
                buildShell()
                renderTab(0)
            }
        })
        dlg.show()
    }

    private val avatarPickerLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            try {
                contentResolver.openInputStream(uri)?.use { inp ->
                    val raw = android.graphics.BitmapFactory.decodeStream(inp)
                    if (raw != null) {
                        val size = minOf(raw.width, raw.height)
                        val sq = android.graphics.Bitmap.createBitmap(raw, (raw.width - size) / 2, (raw.height - size) / 2, size, size)
                        val scaled = android.graphics.Bitmap.createScaledBitmap(sq, 256, 256, true)
                        val outFile = java.io.File(filesDir, "user_avatar.jpg")
                        java.io.FileOutputStream(outFile).use { fos ->
                            scaled.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, fos)
                        }
                        store.userAvatarPath = outFile.absolutePath
                        Toast.makeText(this, if (store.isArabic) "✅ تم حفظ صورتك الشخصية!" else "✅ Profile photo saved!", Toast.LENGTH_SHORT).show()
                        buildShell()
                        renderTab(currentTab)
                    }
                }
            } catch (_: Exception) {
                Toast.makeText(this, if (store.isArabic) "⚠️ تعذر قراءة الصورة" else "⚠️ Could not load image", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun loadUserAvatarBitmap(): android.graphics.Bitmap? {
        val p = store.userAvatarPath
        if (p.isBlank()) return null
        val f = java.io.File(p)
        if (!f.exists()) return null
        return try {
            val bmp = android.graphics.BitmapFactory.decodeFile(f.absolutePath)
            if (bmp != null) NeonGlassStyle.makeCircularBitmap(bmp) else null
        } catch (_: Exception) { null }
    }

    private fun makeSenderAvatarView(isUser: Boolean, sizeDp: Int = 36): View {
        val sz = dp(sizeDp)
        if (!isUser) {
            val raw = android.graphics.BitmapFactory.decodeResource(resources, R.drawable.muslim_ai_badge)
            return ImageView(this).apply {
                if (raw != null) setImageBitmap(NeonGlassStyle.makeCircularBitmap(raw))
                else setImageResource(R.drawable.muslim_ai_logo)
                scaleType = ImageView.ScaleType.CENTER_CROP
                layoutParams = LinearLayout.LayoutParams(sz, sz)
            }
        }
        val userBmp = loadUserAvatarBitmap()
        return if (userBmp != null) {
            ImageView(this).apply {
                setImageBitmap(userBmp)
                scaleType = ImageView.ScaleType.CENTER_CROP
                layoutParams = LinearLayout.LayoutParams(sz, sz)
            }
        } else {
            val initial = store.userName.trim().firstOrNull()?.toString() ?: "أ"
            TextView(this).apply {
                text = initial
                gravity = Gravity.CENTER
                textSize = 14f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE)
                background = gradientBg("#0284C7", "#10B981", sizeDp)
                layoutParams = LinearLayout.LayoutParams(sz, sz)
            }
        }
    }

    private val vpnLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == RESULT_OK) {
            startService(Intent(this, SafeDnsVpnService::class.java))
            store.webSafetyEnabled = true
            renderTab(currentTab)
        }
    }

    // Translucent Frosted Glass (Glassmorphism Wallpaper Blur) Palette — Dark & Light Glass
    private fun bgCanvas(): Int = when (activeSeason()) {
        "RAMADAN" -> Color.parseColor("#D9160A2E")
        "EID" -> Color.parseColor("#D906241C")
        else -> Color.parseColor(if (store.isDarkMode) "#7807111F" else "#96EBF3F9")
    }
    private fun activeSeason(): String = PrayerCalculator.getActiveSeason(store.hijriOffsetDays, store.seasonThemeOverride)

    private fun bgBar(): Int {
        return when (activeSeason()) {
            "RAMADAN" -> Color.parseColor("#DD140D2E")
            "EID" -> Color.parseColor("#DD0B2D2A")
            else -> Color.parseColor(if (store.isDarkMode) "#99091526" else "#B8FFFFFF")
        }
    }
    private fun bgCard(): Int = Color.parseColor(if (store.isDarkMode) "#6E0F2036" else "#99FFFFFF")
    private fun borderCol(): Int = Color.parseColor(if (store.isDarkMode) "#447DD3FC" else "#6694A3B8")
    private fun textPrimary(): Int = Color.parseColor(if (store.isDarkMode) "#F8FAFC" else "#0F172A")
    private fun textMuted(): Int = Color.parseColor(if (store.isDarkMode) "#CBD5E1" else "#475569")
    private fun btnNeutralBg(): String = if (store.isDarkMode) "#661E293B" else "#88E2E8F0"
    private fun btnNeutralFg(): String = if (store.isDarkMode) "#F8FAFC" else "#0F172A"
    private fun accentCol(): Int {
        return when (activeSeason()) {
            "RAMADAN" -> Color.parseColor("#FBBF24")
            "EID" -> Color.parseColor("#34D399")
            else -> Color.parseColor(if (store.isDarkMode) "#38BDF8" else "#0284C7")
        }
    }

    override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean {
        return super.dispatchTouchEvent(ev)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                window.attributes = window.attributes.apply { blurBehindRadius = 60 }
                window.setBackgroundBlurRadius(55)
            } catch (_: Exception) { }
        }
        store = PrefsStore(this)
        ContextCompat.startForegroundService(this, Intent(this, GuardianService::class.java))
        buildShell()
        renderTab(0)
        intent?.data?.let { dataUri ->
            if (dataUri.toString().endsWith(".mtk", ignoreCase = true) || intent.action == Intent.ACTION_VIEW) {
                importMtkFromUri(dataUri)
            }
        }
        uiHandler.post(liveClockRunnable)
        if (!store.languageChosen) {
            uiHandler.postDelayed({ showLanguagePickerDialog(true) }, 300L)
        } else {
            if (store.userName.isBlank()) promptUserName()
            else if (store.userRole.isBlank()) uiHandler.postDelayed({ promptAgeAndRole() }, 350L)
            if (store.autoLocationEnabled) detectLocationAndCityAsync(silent = true)
        }
    }

    private var autoUpdateCheckedOnce = false

    private fun vibrateDhikr(completed: Boolean) {
        try {
            val vib: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            if (vib == null || !vib.hasVibrator()) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                if (completed) {
                    // Distinct double-pulse vibration whenever any Dhikr finishes (even target == 1)
                    vib.vibrate(VibrationEffect.createWaveform(longArrayOf(0L, 120L, 65L, 150L), -1))
                } else {
                    vib.vibrate(VibrationEffect.createOneShot(18L, VibrationEffect.DEFAULT_AMPLITUDE))
                }
            } else {
                @Suppress("DEPRECATION")
                if (completed) vib.vibrate(longArrayOf(0L, 120L, 65L, 150L), -1)
                else vib.vibrate(18L)
            }
        } catch (_: Exception) { }
    }

    private fun launchApkUpdate(apkUrl: String) {
        val ar = store.isArabic
        if (UpdateManager.needsInstallPermission(this)) {
            Toast.makeText(
                this,
                if (ar) "يرجى تفعيل إذن (تثبيت التطبيقات غير المعروفة) لـ حارس وقت المسلم ثم الضغط على تحديث مرة أخرى"
                else "Please allow 'Install unknown apps' for Muslim Time Keeper, then tap Update again",
                Toast.LENGTH_LONG
            ).show()
            UpdateManager.openInstallPermissionSettings(this)
            return
        }
        Toast.makeText(
            this,
            if (ar) "جاري تحميل التحديث الآن، يرجى الانتظار..." else "Downloading update, please wait...",
            Toast.LENGTH_LONG
        ).show()
        Thread {
            val (ok, err) = UpdateManager.downloadAndInstallApk(this, apkUrl)
            uiHandler.post {
                if (!ok) {
                    Toast.makeText(
                        this,
                        if (ar) "تعذر تحميل التحديث: ${err ?: "خطأ في الشبكة"}" else "Update failed: ${err ?: "Network error"}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }.start()
    }

    private fun autoCheckUpdateOnStart() {
        if (autoUpdateCheckedOnce) return
        autoUpdateCheckedOnce = true
        val repo = store.updateRepo.ifBlank { "Anas-crack/Muslim-keep-time" }
        Thread {
            val res = UpdateManager.checkLatestReleaseDetailed(this, repo)
            val rel = res.release ?: return@Thread
            uiHandler.post {
                if (isFinishing || isDestroyed) return@post
                val ar = store.isArabic
                AlertDialog.Builder(this)
                    .setTitle(if (ar) "🚀 تحديث جديد متاح (${rel.versionTag})" else "🚀 New Update Available (${rel.versionTag})")
                    .setMessage(
                        if (ar) "يتوفر إصدار أحدث من حارس وقت المسلم (${rel.versionTag}).\nهل تريد تحميله وتثبيته الآن؟"
                        else "A newer version (${rel.versionTag}) is available.\nDownload and install now?"
                    )
                    .setPositiveButton(if (ar) "تحديث الآن" else "Update Now") { _, _ ->
                        launchApkUpdate(rel.apkDownloadUrl)
                    }
                    .setNegativeButton(if (ar) "لاحقاً" else "Later", null)
                    .show()
            }
        }.start()
    }

    private fun promptUserName() {
        val ar = store.isArabic
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(22), dp(20), dp(22), dp(18))
            background = NeonGlassStyle.curvedNeonCard(this@MainActivity, store.isDarkMode, "#38BDF8", 26)
        }
        box.addView(TextView(this).apply {
            text = if (ar) "👤 ملفك الشخصي في حارس وقت المسلم" else "👤 Your Profile"
            textSize = 16.5f; setTypeface(null, Typeface.BOLD); setTextColor(Color.parseColor("#38BDF8"))
            gravity = Gravity.CENTER; setPadding(0, 0, 0, dp(12))
        })
        val avPreview = makeSenderAvatarView(true, 68).apply {
            layoutParams = LinearLayout.LayoutParams(dp(68), dp(68)).apply { bottomMargin = dp(8) }
        }
        box.addView(avPreview)
        val pickPhotoBtn = TextView(this).apply {
            text = if (ar) "📷 اختيار صورة شخصية من المعرض" else "📷 Choose Profile Photo"
            textSize = 12.5f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE); gravity = Gravity.CENTER
            background = gradientBg("#0284C7", "#0EA5E9", 14)
            setPadding(dp(14), dp(8), dp(14), dp(8))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(12) }
        }
        box.addView(pickPhotoBtn)

        val input = EditText(this).apply {
            setText(store.userName)
            hint = if (ar) "اكتب اسمك (مثال: أنس)" else "Enter your name (e.g. Anas)"
            setTextColor(textPrimary()); setHintTextColor(textMuted())
            background = gradientBg(btnNeutralBg(), btnNeutralBg(), 14)
            setPadding(dp(14), dp(10), dp(14), dp(10))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(14) }
        }
        box.addView(input)

        val dlg = AlertDialog.Builder(this).setView(box).setCancelable(true).create()
        dlg.window?.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))

        pickPhotoBtn.setOnClickListener {
            dlg.dismiss()
            avatarPickerLauncher.launch("image/*")
        }

        val saveBtn = TextView(this).apply {
            text = if (ar) "💾 حفظ الاسم والصورة" else "💾 Save Profile"
            textSize = 14f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE); gravity = Gravity.CENTER
            background = gradientBg("#059669", "#10B981", 16)
            setPadding(dp(16), dp(11), dp(16), dp(11))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            setOnClickListener {
                store.userName = input.text.toString().trim().ifEmpty { if (ar) "أنس" else "Anas" }
                dlg.dismiss()
                if (store.userRole.isBlank()) {
                    promptAgeAndRole()
                } else {
                    buildShell()
                    renderTab(currentTab)
                }
            }
        }
        box.addView(saveBtn)
        dlg.show()
    }

    private fun s(key: String): String = Strings.get(store.appLanguage, key)
    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun cardBg(borderHex: String? = null): GradientDrawable = GradientDrawable().apply {
        setColor(bgCard())
        cornerRadius = dp(20).toFloat()
        setStroke(dp(1), if (borderHex != null) Color.parseColor(borderHex) else borderCol())
    }

    private fun showCurvedNeonDialog(
        title: String,
        message: String,
        neonHex: String = "#38BDF8",
        positiveText: String,
        negativeText: String? = null,
        onPositive: () -> Unit
    ) {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(20), dp(22), dp(18))
            background = NeonGlassStyle.curvedNeonCard(this@MainActivity, store.isDarkMode, neonHex, 26)
        }
        box.addView(TextView(this).apply {
            text = title
            textSize = 17f; setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor(neonHex))
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(10))
        })
        box.addView(TextView(this).apply {
            text = message
            textSize = 14f; setTextColor(textPrimary())
            gravity = Gravity.CENTER
            setLineSpacing(dp(3).toFloat(), 1.0f)
            setPadding(0, 0, 0, dp(18))
        })
        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER
        }
        val dlg = AlertDialog.Builder(this).setView(box).setCancelable(negativeText != null).create()
        dlg.window?.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))

        val bPos = TextView(this).apply {
            text = positiveText; gravity = Gravity.CENTER; textSize = 13.5f; setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            background = gradientBg(neonHex, "#0284C7", 16)
            setPadding(dp(16), dp(10), dp(16), dp(10))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) }
            setOnClickListener { dlg.dismiss(); onPositive() }
        }
        btnRow.addView(bPos)
        if (negativeText != null) {
            val bNeg = TextView(this).apply {
                text = negativeText; gravity = Gravity.CENTER; textSize = 13f; setTypeface(null, Typeface.BOLD)
                setTextColor(textPrimary())
                background = gradientBg(btnNeutralBg(), btnNeutralBg(), 16)
                setPadding(dp(14), dp(10), dp(14), dp(10))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(6) }
                setOnClickListener { dlg.dismiss() }
            }
            btnRow.addView(bNeg)
        }
        box.addView(btnRow)
        dlg.show()
    }

    private fun activateFourHourPrayerBan(prayerLabel: String) {
        if (store.isParentRole) return
        val banMs = 4L * 60L * 60L * 1000L
        store.prayerBanUntilMs = System.currentTimeMillis() + banMs
        val reason = if (store.isArabic)
            "⛔ تم تفعيل تبنيد الهاتف لمدة 4 ساعات بسبب التقصير في صلاة $prayerLabel.\nاستغفر الله واقضِ صلاتك وحافظ على مواقيتك."
        else
            "⛔ 4-Hour Phone Ban activated due to missed $prayerLabel prayer."
        try {
            startActivity(Intent(this, LockOverlayActivity::class.java).apply {
                putExtra("LOCK_MODE", "PRAYER_BAN")
                putExtra("LOCK_REASON", reason)
                putExtra("DURATION_MS", banMs)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            })
        } catch (_: Exception) { }
    }

    private fun gradientBg(c1: String, c2: String, radius: Int = 20): GradientDrawable = GradientDrawable(
        GradientDrawable.Orientation.TL_BR,
        intArrayOf(Color.parseColor(c1), Color.parseColor(c2))
    ).apply { cornerRadius = dp(radius).toFloat() }

    private fun requireParentPin(onSuccess: () -> Unit) {
        requireParentPinWithCancel(onCancel = null, onSuccess = onSuccess)
    }

    private fun requireParentPinWithCancel(onCancel: (() -> Unit)?, onSuccess: () -> Unit) {
        if (parentUnlocked) { onSuccess(); return }
        val input = EditText(this).apply {
            hint = s("auth_msg")
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        var handled = false
        val dlg = AlertDialog.Builder(this)
            .setTitle(s("auth_title"))
            .setMessage(s("auth_msg"))
            .setView(input)
            .setPositiveButton(s("save")) { _, _ ->
                handled = true
                if (store.verifyPin(input.text.toString())) {
                    parentUnlocked = true; updateLockChip(); onSuccess()
                } else {
                    Toast.makeText(this, s("wrong_pin"), Toast.LENGTH_SHORT).show()
                    onCancel?.invoke()
                }
            }
            .setNegativeButton(s("cancel")) { _, _ ->
                handled = true
                onCancel?.invoke()
            }
            .create()
        dlg.setOnDismissListener { if (!handled) onCancel?.invoke() }
        dlg.show()
    }

    private fun bindProtectedSwitch(sw: Switch, getVal: () -> Boolean, applyVal: (Boolean) -> Unit) {
        sw.isChecked = getVal()
        sw.setOnClickListener {
            val want = sw.isChecked
            sw.isChecked = getVal()
            requireParentPinWithCancel(
                onCancel = { sw.isChecked = getVal() },
                onSuccess = {
                    applyVal(want)
                    sw.isChecked = getVal()
                }
            )
        }
    }

    private fun updateLockChip() {
        lockStatusChip.text = if (parentUnlocked) s("unlocked") else s("locked")
        lockStatusChip.background = if (parentUnlocked) gradientBg("#059669", "#10B981", 12) else gradientBg(btnNeutralBg(), btnNeutralBg(), 12)
        lockStatusChip.setTextColor(if (parentUnlocked) Color.WHITE else Color.parseColor(btnNeutralFg()))
    }

    private fun showLanguagePickerDialog(isFirstLaunch: Boolean) {
        val labels = Strings.supportedLanguages.map { "${it.third}  ${it.second}" }.toTypedArray()
        val builder = AlertDialog.Builder(this)
            .setTitle("🌐 Choose Your Language / اختر لغتك")
            .setItems(labels) { _, which ->
                val code = Strings.supportedLanguages[which].first
                store.appLanguage = code
                store.languageChosen = true
                buildShell()
                renderTab(currentTab)
                if (isFirstLaunch) {
                    val hasFine = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                    if (!hasFine) {
                        ActivityCompat.requestPermissions(
                            this,
                            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                            2027
                        )
                    }
                    detectLocationAndCityAsync(silent = true)
                    if (store.userName.isBlank()) promptUserName()
                }
            }
        if (!isFirstLaunch) builder.setNegativeButton(s("cancel"), null)
        builder.show()
    }

    private fun detectLocationAndCityAsync(silent: Boolean) {
        val hasFine = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!hasFine && !hasCoarse) {
            if (!silent) {
                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                    2027
                )
            }
            return
        }
        Thread {
            val gotGps = tryUpdateLocationFromGps()
            if (gotGps) {
                store.timezoneOffset = TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 3_600_000.0
                try {
                    val geo = Geocoder(this, Locale(store.appLanguage))
                    @Suppress("DEPRECATION")
                    val list = geo.getFromLocation(store.latitude, store.longitude, 1)
                    if (!list.isNullOrEmpty()) {
                        val addr = list[0]
                        val city = addr.locality ?: addr.subAdminArea ?: addr.adminArea ?: ""
                        val country = addr.countryName ?: ""
                        val combined = listOf(city, country).filter { it.isNotBlank() }.joinToString("، ")
                        if (combined.isNotBlank()) store.cityName = combined
                    }
                } catch (_: Exception) { }
                uiHandler.post {
                    if (!silent) {
                        Toast.makeText(
                            this,
                            if (store.isArabic) "📍 تم تحديث موقعك وتوقيت الصلاة: ${store.cityName}" else "📍 Location updated: ${store.cityName}",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                    if (currentTab == 4) renderTab(4)
                }
            } else if (!silent) {
                uiHandler.post {
                    Toast.makeText(
                        this,
                        if (store.isArabic) "تأكد من تشغيل GPS ثم حاول مجدداً أو اختر مدينتك من القائمة" else "Enable GPS and retry, or select your city below",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }.start()
    }

    private fun skyPhaseForKey(k: String): String = when (k) {
        "Fajr" -> "FAJR"
        "Sunrise" -> "SUNRISE"
        "Dhuhr" -> "DHUHR"
        "Asr" -> "ASR"
        "Maghrib" -> "MAGHRIB"
        else -> "ISHA"
    }

    private fun updateLiveMosqueSky() {
        val sky = liveMosqueSky ?: return
        val ar = store.isArabic
        val now = System.currentTimeMillis()
        val selK = selectedPrayerKey
        if (selK != null) {
            val disp = PrayerCalculator.calculateDisplayTimes(store.latitude, store.longitude, store.timezoneOffset)
            val targetMs = disp[selK]?.timeInMillis ?: now
            val locName = PrayerCalculator.localizedName(selK, ar)
            sky.skyPhase = skyPhaseForKey(selK)
            if (targetMs >= now) {
                sky.nextPrayerLabel = if (ar) "$locName بعد" else "$locName in"
                sky.countdownHms = PrayerCalculator.formatCountdownHms(targetMs - now)
            } else {
                sky.nextPrayerLabel = if (ar) "$locName منذ" else "$locName ago"
                sky.countdownHms = PrayerCalculator.formatCountdownHms(now - targetMs)
            }
        } else {
            val nxt = PrayerCalculator.getNextPrayer(store.latitude, store.longitude, store.timezoneOffset, ar)
            sky.skyPhase = PrayerCalculator.getCurrentSkyPhase(store.latitude, store.longitude, store.timezoneOffset)
            sky.nextPrayerLabel = if (ar) "${nxt.first} بعد" else "${nxt.first} in"
            sky.countdownHms = PrayerCalculator.formatCountdownHms(nxt.second - now)
        }
        sky.locationLabel = "📍 ${store.cityName}"
    }

    private fun openMuslimAiDialog() {
        renderTab(6)
    }

    private fun buildMuslimAiTab(): View {
        val ar = store.isArabic
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(8), dp(12), dp(8))
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        }

        // Curved Dark Neon Header Card with User's Official Muslim AI Logo!
        val hdrCard = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            background = NeonGlassStyle.curvedNeonCard(this@MainActivity, store.isDarkMode, "#38BDF8", 24)
            setPadding(dp(14), dp(12), dp(14), dp(14))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) }
        }
        val logoView = ImageView(this).apply {
            val raw = android.graphics.BitmapFactory.decodeResource(resources, R.drawable.muslim_ai_logo)
            if (raw != null) setImageBitmap(NeonGlassStyle.makeCircularBitmap(raw))
            else setImageResource(R.drawable.muslim_ai_logo)
            scaleType = ImageView.ScaleType.CENTER_CROP
            layoutParams = LinearLayout.LayoutParams(dp(56), dp(56)).apply { marginEnd = dp(12) }
        }
        val hdrText = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        hdrText.addView(TextView(this).apply {
            text = if (ar) "مسلم AI — المساعد الشرعي" else "Muslim AI — Islamic Assistant"
            textSize = 15.5f; setTypeface(null, Typeface.BOLD); setTextColor(Color.parseColor("#38BDF8"))
        })
        hdrText.addView(TextView(this).apply {
            text = if (ar) "اسأل أي سؤال ديني أو تحقق من صحة حديث بالأدلة ✨" else "Ask any Islamic question or verify Hadith with evidence ✨"
            textSize = 11.5f; setTextColor(textMuted())
        })
        val avatarEditBtn = makeSenderAvatarView(true, 38).apply {
            setOnClickListener { promptUserName() }
        }
        hdrCard.addView(logoView); hdrCard.addView(hdrText); hdrCard.addView(avatarEditBtn)
        root.addView(hdrCard)

        // Quick question chips
        val chipScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) }
        }
        val chipRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val quickQs = listOf(
            "أول من أسلم من الرجال؟",
            "أول من أسلم من النساء؟",
            "ما حكم تأخير الصلاة؟",
            "صحة حديث: اطلبوا العلم ولو بالصين؟"
        )
        chipScroll.addView(chipRow)
        root.addView(chipScroll)

        // Chat Messages Scroll Area
        val chatScroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
            isVerticalScrollBarEnabled = false
        }
        val chatBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(2), dp(4), dp(2), dp(10))
        }
        chatScroll.addView(chatBox)
        root.addView(chatScroll)

        fun addChatBubble(isUser: Boolean, textStr: String) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = if (isUser) Gravity.END or Gravity.TOP else Gravity.START or Gravity.TOP
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) }
            }
            val avatar = makeSenderAvatarView(isUser, 36).apply {
                layoutParams = LinearLayout.LayoutParams(dp(36), dp(36)).apply {
                    marginStart = dp(6); marginEnd = dp(6); topMargin = dp(2)
                }
            }
            val bubble = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = NeonGlassStyle.curvedNeonCard(
                    this@MainActivity, store.isDarkMode,
                    if (isUser) "#10B981" else "#38BDF8",
                    20
                )
                setPadding(dp(14), dp(10), dp(14), dp(12))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            bubble.addView(TextView(this).apply {
                text = if (isUser) store.userName.ifBlank { if (ar) "أنت" else "You" } else (if (ar) "مسلم AI" else "Muslim AI")
                textSize = 11f; setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor(if (isUser) "#34D399" else "#38BDF8"))
                setPadding(0, 0, 0, dp(3))
            })
            bubble.addView(TextView(this).apply {
                text = textStr
                textSize = 13.5f; setTextColor(textPrimary())
                setLineSpacing(dp(3).toFloat(), 1.0f)
                setTextIsSelectable(true)
            })
            if (isUser) {
                row.addView(bubble); row.addView(avatar)
            } else {
                row.addView(avatar); row.addView(bubble)
            }
            chatBox.addView(row)
            chatScroll.post { chatScroll.fullScroll(View.FOCUS_DOWN) }
        }

        if (muslimAiHistory.isEmpty()) {
            muslimAiHistory.add(
                false to (if (ar)
                    "السلام عليكم ورحمة الله وبركاته 👋\nأنا مسلم AI — اسألني أي سؤال شرعي أو تحقق من صحة أي حديث بالأدلة والمصادر الموثّقة."
                else
                    "Assalamu Alaikum 👋\nI am Muslim AI — ask any Islamic question or verify a Hadith with authentic references.")
            )
        }
        muslimAiHistory.forEach { (isU, msg) -> addChatBubble(isU, msg) }

        // Curved Floating Input Bar with Neon Rim
        val inputBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            background = NeonGlassStyle.curvedNeonCard(this@MainActivity, store.isDarkMode, "#10B981", 24)
            setPadding(dp(12), dp(8), dp(10), dp(10))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(6) }
        }
        val inputEt = EditText(this).apply {
            hint = if (ar) "اكتب سؤالك الشرعي أو الحديث هنا..." else "Ask your question here..."
            setTextColor(textPrimary()); setHintTextColor(textMuted())
            background = null; textSize = 13.5f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) }
        }
        val sendBtn = TextView(this).apply {
            text = if (ar) "إرسال 🚀" else "Send 🚀"
            textSize = 13f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE); gravity = Gravity.CENTER
            background = gradientBg("#059669", "#10B981", 16)
            setPadding(dp(14), dp(9), dp(14), dp(9))
        }

        fun submitQuestion(qText: String) {
            val clean = qText.trim()
            if (clean.length < 2) return
            inputEt.setText("")
            muslimAiHistory.add(true to clean)
            addChatBubble(true, clean)
            sendBtn.isEnabled = false
            sendBtn.alpha = 0.6f

            Thread {
                val histSnap = muslimAiHistory.dropLast(1).toList()
                val reply = MuslimAiEngine.answerWithHistory(clean, histSnap, ar)
                uiHandler.post {
                    muslimAiHistory.add(false to reply)
                    if (currentTab == 6) {
                        addChatBubble(false, reply)
                        sendBtn.isEnabled = true
                        sendBtn.alpha = 1f
                    }
                }
            }.start()
        }

        sendBtn.setOnClickListener { submitQuestion(inputEt.text.toString()) }
        quickQs.forEach { q ->
            chipRow.addView(TextView(this).apply {
                text = q; textSize = 11.5f; setTypeface(null, Typeface.BOLD); setTextColor(textPrimary())
                background = NeonGlassStyle.curvedNeonCard(this@MainActivity, store.isDarkMode, "#38BDF8", 16)
                setPadding(dp(12), dp(7), dp(12), dp(9))
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(6) }
                setOnClickListener { submitQuestion(q) }
            })
        }

        inputBar.addView(inputEt); inputBar.addView(sendBtn)
        root.addView(inputBar)
        return root
    }

    private fun legacyUnusedMuslimAiDialog() {
        val ar = store.isArabic
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }

        // Quick suggestion chips
        val chipsScroll = HorizontalScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) }
        }
        val chipsRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val quickQs = if (ar) listOf(
            "من أول من أسلم من النساء؟",
            "ما صحة حديث اطلبوا العلم ولو في الصين؟",
            "حكم صلاة الوتر",
            "فضل الصلاة على النبي",
            "نواقض الوضوء",
            "النظافة من الإيمان",
            "أدعية المذاكرة"
        ) else listOf("Pillars of Islam", "Witr prayer", "Salawat virtue", "Wudu steps")

        val chatScroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(300)).apply { bottomMargin = dp(8) }
        }
        val chatCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }
        chatScroll.addView(chatCol)

        fun addBubble(sender: String, body: String, isUser: Boolean) {
            val bubble = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = if (isUser) gradientBg("#0284C7", "#0369A1", 14) else gradientBg("#1E293B", "#0F172A", 14)
                setPadding(dp(12), dp(8), dp(12), dp(8))
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(8)
                    if (isUser) marginStart = dp(28) else marginEnd = dp(18)
                }
            }
            bubble.addView(TextView(this).apply {
                text = sender; textSize = 11f; setTypeface(null, Typeface.BOLD)
                setTextColor(if (isUser) Color.parseColor("#E0F2FE") else Color.parseColor("#34D399"))
            })
            bubble.addView(TextView(this).apply {
                text = body; textSize = 13.5f; setTextColor(Color.WHITE)
                setLineSpacing(dp(3).toFloat(), 1.12f)
            })
            chatCol.addView(bubble)
            chatScroll.post { chatScroll.fullScroll(View.FOCUS_DOWN) }
        }

        addBubble(
            if (ar) "🤖 مسلم AI" else "🤖 Muslim AI",
            if (ar) "السلام عليكم! أنا «مسلم AI» — اسألني أي سؤال ديني أو تحقق من دليل وصحة الأحاديث المشهورة."
            else "Assalamu Alaikum! I am Muslim AI. Ask me any Islamic question or verify famous Hadiths.",
            isUser = false
        )

        val inputRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val qInput = EditText(this).apply {
            hint = if (ar) "اكتب سؤالك أو الحديث هنا..." else "Type your question..."
            textSize = 13.5f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) }
        }
        fun sendQ(q: String) {
            val clean = q.trim()
            if (clean.isEmpty()) return
            addBubble(if (ar) "👤 أنت" else "👤 You", clean, isUser = true)
            qInput.text.clear()
            val loadingTv = TextView(this).apply {
                text = if (ar) "⏳ جاري البحث على الإنترنت عن الإجابة والدليل..." else "⏳ Searching online for verified answer..."
                textSize = 13f; setTextColor(Color.parseColor("#38BDF8")); setPadding(dp(8), dp(6), dp(8), dp(6))
            }
            chatCol.addView(loadingTv)
            chatScroll.post { chatScroll.fullScroll(View.FOCUS_DOWN) }
            Thread {
                val ans = MuslimAiEngine.answerOnline(clean, ar)
                uiHandler.post {
                    chatCol.removeView(loadingTv)
                    addBubble(if (ar) "🤖 مسلم AI" else "🤖 Muslim AI", ans, isUser = false)
                }
            }.start()
        }
        val sendBtn = Button(this).apply {
            text = if (ar) "إرسال" else "Ask"
            isAllCaps = false; textSize = 12.5f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE)
            background = gradientBg("#059669", "#10B981", 10)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(40))
            setOnClickListener { sendQ(qInput.text.toString()) }
        }
        inputRow.addView(qInput); inputRow.addView(sendBtn)

        for (sq in quickQs) {
            chipsRow.addView(TextView(this).apply {
                text = sq; textSize = 11.5f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE)
                background = gradientBg("#334155", "#475569", 12)
                setPadding(dp(10), dp(6), dp(10), dp(6))
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(6) }
                setOnClickListener { sendQ(sq) }
            })
        }
        chipsScroll.addView(chipsRow)

        box.addView(chipsScroll)
        box.addView(chatScroll)
        box.addView(inputRow)

        AlertDialog.Builder(this)
            .setTitle(if (ar) "🤖 مسلم AI — المساعد الديني والحديثي" else "🤖 Muslim AI Assistant")
            .setView(box)
            .setPositiveButton(if (ar) "إغلاق" else "Close", null)
            .show()
    }

    private fun buildShell() {
        window.decorView.layoutDirection = if (Strings.isRtl(store.appLanguage)) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
        window.statusBarColor = bgBar()
        window.navigationBarColor = bgBar()

        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(bgCanvas()) }

        // Top Bar: Logo + Title + Theme Toggle (🌙/☀️) + Language Toggle (EN/عربي) + Lock Chip
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(bgBar()); setPadding(dp(14), dp(12), dp(14), dp(12))
        }
        val logo = ImageView(this).apply {
            setImageResource(R.drawable.app_logo)
            layoutParams = LinearLayout.LayoutParams(dp(40), dp(40)).apply { marginEnd = dp(10) }
            // Smooth breathing & gentle wave/tilt animation on the app logo!
            ObjectAnimator.ofFloat(this, "rotation", -6f, 6f).apply {
                duration = 2200L
                repeatCount = ValueAnimator.INFINITE
                repeatMode = ValueAnimator.REVERSE
                start()
            }
            ObjectAnimator.ofFloat(this, "scaleX", 0.96f, 1.06f).apply {
                duration = 1800L
                repeatCount = ValueAnimator.INFINITE
                repeatMode = ValueAnimator.REVERSE
                start()
            }
            ObjectAnimator.ofFloat(this, "scaleY", 0.96f, 1.06f).apply {
                duration = 1800L
                repeatCount = ValueAnimator.INFINITE
                repeatMode = ValueAnimator.REVERSE
                start()
            }
        }
        val titleBox = LinearLayout(this).apply {
            setOnClickListener { promptUserName() }
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        titleBox.addView(TextView(this).apply {
            val sNow = activeSeason()
            text = when (sNow) {
                "RAMADAN" -> "🏮 " + s("app_name")
                "EID" -> "🎉 " + s("app_name")
                else -> s("app_name")
            }
            textSize = 15.5f
            setTypeface(if (sNow != "NORMAL") Typeface.SERIF else null, Typeface.BOLD)
            setTextColor(if (sNow == "RAMADAN") Color.parseColor("#FDE68A") else if (sNow == "EID") Color.parseColor("#A7F3D0") else textPrimary())
        })
        titleBox.addView(TextView(this).apply {
            text = if (store.isArabic) "أهلاً ${store.userName.ifBlank { "" }}" else "Hi ${store.userName.ifBlank { "" }}"
            textSize = 11.5f; setTextColor(textMuted())
        })

        val themeBtn = TextView(this).apply {
            text = if (store.isDarkMode) "☀️" else "🌙"
            textSize = 14f; background = gradientBg(btnNeutralBg(), btnNeutralBg(), 10); setPadding(dp(9), dp(6), dp(9), dp(6))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(6) }
            setOnClickListener { store.isDarkMode = !store.isDarkMode; buildShell(); renderTab(currentTab) }
        }

        val langBtn = TextView(this).apply {
            text = "🌐 " + store.appLanguage.uppercase(Locale.US)
            textSize = 11.5f; setTypeface(null, Typeface.BOLD); setTextColor(accentCol())
            background = gradientBg(btnNeutralBg(), btnNeutralBg(), 10); setPadding(dp(8), dp(6), dp(8), dp(6))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(6) }
            setOnClickListener { showLanguagePickerDialog(false) }
        }

        lockStatusChip = TextView(this).apply {
            textSize = 11.5f; setTypeface(null, Typeface.BOLD); setPadding(dp(10), dp(6), dp(10), dp(6))
            setOnClickListener { if (parentUnlocked) { parentUnlocked = false; updateLockChip() } else requireParentPin { } }
        }
        updateLockChip()
        topBar.addView(logo); topBar.addView(titleBox); topBar.addView(themeBtn); topBar.addView(langBtn); topBar.addView(lockStatusChip)

        contentContainer = FrameLayout(this).apply { layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f) }

        val labels = listOf(s("tab_home"), s("tab_quran"), s("tab_tasbeeh"), s("tab_schedule"), s("tab_prayer"), s("tab_manage"), if (store.isArabic) "🤖 AI" else "🤖 AI")
        val navBar = LiquidGlassNavBar(
            context = this,
            isDarkMode = store.isDarkMode,
            isRtl = (store.appLanguage == "ar" || store.appLanguage == "ur"),
            labels = labels,
            seasonTheme = activeSeason(),
            onTabSelected = { idx -> renderTab(idx) }
        ).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(62)).apply {
                marginStart = dp(12); marginEnd = dp(12); topMargin = dp(4); bottomMargin = dp(10)
            }
            elevation = dp(10).toFloat()
        }
        liquidNavBar = navBar
        navButtons = navBar.tabViews

        // Animated Rotating Crescent Ramadan Countdown Strip (opens on launch, spins & folds automatically!)
        val arShell = store.isArabic
        val (ramDays, ramCurDay) = PrayerCalculator.getRamadanCountdown(store.hijriOffsetDays)
        val ramTextStr = when {
            ramCurDay > 0 -> if (arShell) "رمضان مبارك! اليوم $ramCurDay من شهر رمضان ✨" else "Ramadan Mubarak! Day $ramCurDay ✨"
            ramDays > 0 -> if (arShell) "باقي $ramDays يومًا على شهر رمضان المبارك ✨" else "$ramDays days remaining until Ramadan ✨"
            else -> if (arShell) "اللهم بلغنا رمضان ✨" else "May Allah let us reach Ramadan ✨"
        }
        val ramBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            background = gradientBg("#0F2A3E", "#134E4A", 14)
            setPadding(dp(10), dp(6), dp(12), dp(6))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                marginStart = dp(10); marginEnd = dp(10); topMargin = dp(4); bottomMargin = dp(4)
            }
        }
        val crescentTv = TextView(this).apply {
            text = "🌙"; textSize = 18f; gravity = Gravity.CENTER
            setPadding(dp(4), 0, dp(6), 0)
        }
        val ramMsgTv = TextView(this).apply {
            text = ramTextStr; textSize = 12.5f; setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#FDE68A"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val hijriQuickBtn = TextView(this).apply {
            text = if (arShell) "🗓️ هجري" else "🗓️ Hijri"
            textSize = 11.5f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE)
            background = gradientBg("#0284C7", "#0EA5E9", 10)
            setPadding(dp(8), dp(4), dp(8), dp(4))
            setOnClickListener { openHijriCalendarDialog() }
        }
        ramBar.addView(crescentTv); ramBar.addView(ramMsgTv); ramBar.addView(hijriQuickBtn)

        var ramExpanded = true
        fun toggleRamadanRibbon(expand: Boolean) {
            ramExpanded = expand
            ObjectAnimator.ofFloat(crescentTv, "rotation", crescentTv.rotation, crescentTv.rotation + 360f).apply {
                duration = 650L; start()
            }
            if (expand) {
                ramMsgTv.visibility = View.VISIBLE
                hijriQuickBtn.visibility = View.VISIBLE
                ramBar.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    marginStart = dp(10); marginEnd = dp(10); topMargin = dp(4); bottomMargin = dp(4)
                }
            } else {
                ramMsgTv.visibility = View.GONE
                hijriQuickBtn.visibility = View.GONE
                ramBar.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    marginStart = dp(10); marginEnd = dp(10); topMargin = dp(4); bottomMargin = dp(4)
                }
            }
        }
        ramBar.setOnClickListener { toggleRamadanRibbon(!ramExpanded) }
        // Spin open on launch, then auto-fold after 4.5s
        uiHandler.postDelayed({
            ObjectAnimator.ofFloat(crescentTv, "rotation", 0f, 360f).apply { duration = 700L; start() }
        }, 250L)
        uiHandler.postDelayed({
            if (ramExpanded) toggleRamadanRibbon(false)
        }, 4600L)

        val curSeason = activeSeason()
        if (curSeason == "RAMADAN") {
            ramMsgTv.text = if (arShell) "🏮 رمضان كريم ومبارك — تقبل الله صيامكم وقيامكم ✨" else "🏮 Ramadan Kareem — May Allah accept your fasting ✨"
            ramBar.background = gradientBg("#2E1065", "#78350F", 14)
        } else if (curSeason == "EID") {
            ramMsgTv.text = if (arShell) "🎉 عيد مبارك وسعيد — كل عام وأنتم بخير 🍪💵🌙" else "🎉 Eid Mubarak — Joy & Blessings to You 🍪💵🌙"
            ramBar.background = gradientBg("#065F46", "#B45309", 14)
        }
        root.addView(topBar); root.addView(ramBar); root.addView(contentContainer); root.addView(navBar)

        val masterFrame = FrameLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
            addView(root, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
            waterRippleOverlay = WaterRippleOverlay(this@MainActivity).also {
                addView(it, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
            }
        }
        setContentView(masterFrame)
    }

    private fun hasOverlayPerm(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(this)

    private fun hasUsagePerm(): Boolean {
        return try {
            val appOps = getSystemService(Context.APP_OPS_SERVICE) as android.app.AppOpsManager
            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                appOps.unsafeCheckOpNoThrow(android.app.AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), packageName)
            } else {
                @Suppress("DEPRECATION")
                appOps.checkOpNoThrow(android.app.AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), packageName)
            }
            mode == android.app.AppOpsManager.MODE_ALLOWED
        } catch (_: Exception) { false }
    }

    private fun hasDndPerm(): Boolean {
        return try {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            Build.VERSION.SDK_INT < Build.VERSION_CODES.M || nm.isNotificationPolicyAccessGranted
        } catch (_: Exception) { true }
    }

    private fun hasBatteryIgnorePerm(): Boolean {
        return try {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) true
            else {
                val pm = getSystemService(Context.POWER_SERVICE) as android.os.PowerManager
                pm.isIgnoringBatteryOptimizations(packageName)
            }
        } catch (_: Exception) { true }
    }

    private fun areAllRequiredPermissionsGranted(): Boolean =
        hasOverlayPerm() && hasUsagePerm() && hasDndPerm()

    private fun buildPermissionsGateView(): View {
        val ar = store.isArabic
        val scroll = ScrollView(this)
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(22), dp(18), dp(28))
        }

        val hdr = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
            background = NeonGlassStyle.curvedNeonCard(this@MainActivity, store.isDarkMode, "#F59E0B", 24)
            setPadding(dp(18), dp(18), dp(18), dp(20))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(14) }
        }
        hdr.addView(TextView(this).apply {
            text = if (ar) "🛡️ لوحة تفعيل صلاحيات الحماية الإجبارية" else "🛡️ Mandatory Protection Permissions"
            textSize = 17.5f; setTypeface(null, Typeface.BOLD); setTextColor(Color.parseColor("#F59E0B"))
            gravity = Gravity.CENTER; setPadding(0, 0, 0, dp(8))
        })
        hdr.addView(TextView(this).apply {
            text = if (ar)
                "لن يعمل التطبيق إلا بعد تفعيل جميع الصلاحيات التالية، لضمان عمل قفل الصلاة، والتبنيد، والصامت التلقائي وإلغائه، والتذكيرات بدقة 100%."
            else
                "Please enable all required permissions below so Prayer Lock, 4h Ban, Auto-Silent, and Reminders work reliably."
            textSize = 13f; setTextColor(textPrimary()); gravity = Gravity.CENTER
            setLineSpacing(dp(3).toFloat(), 1.0f)
        })
        col.addView(hdr)

        data class PermRow(val title: String, val desc: String, val granted: Boolean, val onGrant: () -> Unit)
        val rows = listOf(
            PermRow(
                if (ar) "1. الظهور فوق التطبيقات" else "1. Display Over Other Apps",
                if (ar) "ضروري لقفل الشاشة وقت الصلاة وتبنيد الـ 4 ساعات." else "Required for Prayer Lock & 4-Hour Ban.",
                hasOverlayPerm()
            ) {
                try {
                    startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
                } catch (_: Exception) { }
            },
            PermRow(
                if (ar) "2. الوصول لإحصائيات الاستخدام" else "2. Usage Access",
                if (ar) "لو ظهر «إعداد محظور»: اضغط زر (فك الحظر) أسفل ← الثلاث نقاط (⋮) ← السماح بالإعدادات المحظورة، ثم ارجع وفعّله." else "If Restricted: tap Unlock below → 3 dots (⋮) → Allow restricted settings, then enable.",
                hasUsagePerm()
            ) {
                try { startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) } catch (_: Exception) { }
            },
            PermRow(
                if (ar) "3. صلاحية عدم الإزعاج والصامت" else "3. Do Not Disturb Access",
                if (ar) "ضروري لكتم الهاتف وقت الإقامة وإلغاء الصامت تلقائيًا بعد الصلاة." else "Required to mute during Iqama & auto-unmute after prayer.",
                hasDndPerm()
            ) {
                try { startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)) } catch (_: Exception) { }
            },
            PermRow(
                if (ar) "4. استثناء البطارية في الخلفية (اختياري)" else "4. Battery Optimization (Optional)",
                if (ar) "اختياري (لا يمنع فتح التطبيق) — يُنصح بتفعيله إن أمكن لثبات التذكير." else "Optional (not required to enter) — recommended for 24/7 alerts.",
                hasBatteryIgnorePerm()
            ) {
                try {
                    val i = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName"))
                    startActivity(i)
                } catch (_: Exception) {
                    try {
                        startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
                    } catch (_: Exception) { }
                }
            }
        )

        rows.forEach { r ->
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                background = NeonGlassStyle.curvedNeonCard(this@MainActivity, store.isDarkMode, if (r.granted) "#10B981" else "#EF4444", 20)
                setPadding(dp(14), dp(12), dp(14), dp(14))
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) }
            }
            card.addView(TextView(this).apply {
                text = if (r.granted) "✅" else "❌"
                textSize = 22f; gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(dp(38), dp(38)).apply { marginEnd = dp(10) }
            })
            val txtCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            txtCol.addView(TextView(this).apply {
                text = r.title; textSize = 14f; setTypeface(null, Typeface.BOLD)
                setTextColor(if (r.granted) Color.parseColor("#10B981") else textPrimary())
            })
            txtCol.addView(TextView(this).apply {
                text = r.desc; textSize = 11.5f; setTextColor(textMuted())
            })
            card.addView(txtCol)

            if (!r.granted) {
                card.addView(TextView(this).apply {
                    text = if (ar) "تفعيل" else "Enable"
                    textSize = 12f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE); gravity = Gravity.CENTER
                    background = gradientBg("#DC2626", "#EF4444", 14)
                    setPadding(dp(12), dp(8), dp(12), dp(8))
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(8) }
                    setOnClickListener { r.onGrant() }
                })
            } else {
                card.addView(TextView(this).apply {
                    text = if (ar) "مفعّل ✓" else "Active ✓"
                    textSize = 12f; setTypeface(null, Typeface.BOLD); setTextColor(Color.parseColor("#10B981"))
                    setPadding(dp(8), dp(6), dp(8), dp(6))
                })
            }
            col.addView(card)
        }

        val checkBtn = TextView(this).apply {
            text = if (ar) "🔄 التحقق من الصلاحيات والدخول للتطبيق" else "🔄 Verify Permissions & Enter App"
            textSize = 14f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE); gravity = Gravity.CENTER
            background = gradientBg("#0284C7", "#10B981", 18)
            setPadding(dp(16), dp(13), dp(16), dp(13))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) }
            setOnClickListener {
                if (areAllRequiredPermissionsGranted()) {
                    Toast.makeText(this@MainActivity, if (ar) "✅ تم تفعيل جميع الصلاحيات بنجاح!" else "✅ All permissions granted!", Toast.LENGTH_SHORT).show()
                    renderTab(0)
                } else {
                    Toast.makeText(this@MainActivity, if (ar) "⚠️ يرجى تفعيل جميع الصلاحيات التي بجانبها ❌ أولًا" else "⚠️ Please enable all ❌ permissions first", Toast.LENGTH_SHORT).show()
                    renderTab(currentTab)
                }
            }
        }
        col.addView(checkBtn)

        val appInfoBtn = TextView(this).apply {
            text = if (ar) "🔓 فك حظر الإعدادات المحظورة (معلومات التطبيق ← ⋮)" else "🔓 Unlock Restricted Settings (App Info → ⋮)"
            textSize = 12.5f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE); gravity = Gravity.CENTER
            background = gradientBg("#D97706", "#F59E0B", 16)
            setPadding(dp(14), dp(11), dp(14), dp(11))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(10) }
            setOnClickListener {
                try {
                    startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
                } catch (_: Exception) { }
            }
        }
        col.addView(appInfoBtn)

        val guideBtn = TextView(this).apply {
            text = if (ar) "📖 دليل فك حظر «الإعداد المقيد» على كل الهواتف (تكنو / شاومي / سامسونج...)" else "📖 How to Unlock Restricted Settings (Tecno / Xiaomi / Samsung...)"
            textSize = 12.5f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE); gravity = Gravity.CENTER
            background = gradientBg("#0284C7", "#0EA5E9", 16)
            setPadding(dp(14), dp(11), dp(14), dp(11))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) }
            setOnClickListener {
                val guideMsg = if (ar)
                    "📱 هواتف Tecno / Infinix / Itel (مثل Tecno Spark):\n" +
                    "1. اضغط زر «افتح معلومات التطبيق الآن» بالأسفل.\n" +
                    "2. اضغط الثلاث نقاط (⋮) في أعلى الزاوية.\n" +
                    "3. اختر «السماح بالإعدادات المقيدة» وأكد ببصمتك أو رمز الهاتف.\n" +
                    "4. ارجع للتطبيق واضغط «تفعيل» أمام إحصائيات الاستخدام.\n\n" +
                    "📱 هواتف Xiaomi / Redmi / Poco:\n" +
                    "1. افتح «معلومات التطبيق» وانزل لأسفل الصفحة (أو اضغط ⋮ بالأعلى).\n" +
                    "2. فعّل خيار «السماح بالإعدادات المقيدة» ثم ارجع وفعّل الإذن.\n\n" +
                    "📱 هواتف Samsung / Oppo / Realme / Vivo:\n" +
                    "1. افتح «معلومات التطبيق» ← اضغط الثلاث نقاط (⋮) بالأعلى.\n" +
                    "2. اختر «السماح بالإعدادات المقيدة» (Allow restricted settings) ثم ارجع وفعّل الإذن."
                else
                    "📱 Tecno / Infinix / Samsung / Oppo / Realme / Android 13+:\n" +
                    "1. Tap 'Open App Info Now' below.\n" +
                    "2. Tap the 3 dots (⋮) in the top corner.\n" +
                    "3. Select 'Allow restricted settings' and confirm with PIN/fingerprint.\n" +
                    "4. Return and enable Usage Access.\n\n" +
                    "📱 Xiaomi / Redmi / Poco:\n" +
                    "Open App Info → scroll to bottom → enable 'Allow restricted settings'."
                showCurvedNeonDialog(
                    title = if (ar) "📖 دليل فك حظر الإعدادات المقيدة" else "📖 Restricted Settings Guide",
                    message = guideMsg,
                    neonHex = "#38BDF8",
                    positiveText = if (ar) "🔓 افتح معلومات التطبيق الآن" else "🔓 Open App Info Now",
                    negativeText = if (ar) "إغلاق" else "Close"
                ) {
                    try {
                        startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
                    } catch (_: Exception) { }
                }
            }
        }
        col.addView(guideBtn)

        val skipBtn = TextView(this).apply {
            text = if (ar) "⏭️ دخول للتطبيق الآن (تفعيل الباقي لاحقًا)" else "⏭️ Enter App Now (Enable Rest Later)"
            textSize = 12.5f; setTypeface(null, Typeface.BOLD); setTextColor(textMuted()); gravity = Gravity.CENTER
            background = gradientBg(btnNeutralBg(), btnNeutralBg(), 16)
            setPadding(dp(14), dp(10), dp(14), dp(10))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) }
            setOnClickListener {
                permissionsGateSkipped = true
                renderTab(0)
            }
        }
        col.addView(skipBtn)
        scroll.addView(col)
        return scroll
    }

    override fun onResume() {
        super.onResume()
        if (::contentContainer.isInitialized) {
            renderTab(currentTab)
        }
    }

    private fun renderTab(index: Int) {
        if (index != 4) selectedPrayerKey = null
        currentTab = index
        liveTimerTv = null; livePctTv = null; liveBar = null; liveMosqueSky = null
        if (!permissionsGateSkipped && !areAllRequiredPermissionsGranted()) {
            liquidNavBar?.visibility = View.GONE
            contentContainer.removeAllViews()
            contentContainer.addView(buildPermissionsGateView())
            return
        }
        liquidNavBar?.visibility = View.VISIBLE
        liquidNavBar?.selectTab(index, animate = true)
        val pageView = when (index) {
            0 -> buildHomeTab()
            1 -> buildQuranTab()
            2 -> buildTasbeehTab()
            3 -> buildScheduleTab()
            4 -> buildPrayerTab()
            5 -> buildManageTab()
            else -> buildMuslimAiTab()
        }
        contentContainer.removeAllViews()
        pageView.alpha = 0f
        contentContainer.addView(pageView)
        pageView.animate().alpha(1f).setDuration(120L).start()
    }

    private fun updateLiveTimerUi() {
        if (!store.dailyTimerEnabled) {
            liveTimerTv?.text = if (store.isArabic) "مغلق" else "OFF"
            livePctTv?.text = if (store.isArabic) "مغلق" else "OFF"
            liveBar?.progress = 0
            return
        }
        val totalSec = maxOf(1, store.dailyPhoneLimitMinutes * 60)
        val remSec = maxOf(0, totalSec - store.phoneSecondsUsedToday)
        liveTimerTv?.text = String.format("%02d:%02d:%02d", remSec / 3600, (remSec % 3600) / 60, remSec % 60)
        val pct = ((store.phoneSecondsUsedToday * 100.0) / totalSec).toInt().coerceIn(0, 100)
        livePctTv?.text = "$pct%"
        liveBar?.progress = pct
    }

    private fun makeCard(title: String? = null, borderHex: String? = null): LinearLayout {
        val season = activeSeason()
        val effectiveBorder = borderHex ?: when (season) {
            "RAMADAN" -> "#D97706"
            "EID" -> "#10B981"
            else -> null
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = when (season) {
                "RAMADAN" -> gradientBg("#CC1D1144", "#CC120B2E", 18).apply { setStroke(dp(1), Color.parseColor(effectiveBorder ?: "#D97706")) }
                "EID" -> gradientBg("#CC0B332E", "#CC072420", 18).apply { setStroke(dp(1), Color.parseColor(effectiveBorder ?: "#F59E0B")) }
                else -> cardBg(borderHex)
            }
            setPadding(dp(16), dp(16), dp(16), dp(16))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(14) }
            if (title != null) addView(TextView(this@MainActivity).apply {
                text = when (season) {
                    "RAMADAN" -> "۞ $title ۞"
                    "EID" -> "✨ $title ✨"
                    else -> title
                }
                textSize = 15f
                setTypeface(if (season != "NORMAL") Typeface.SERIF else null, Typeface.BOLD)
                setTextColor(accentCol())
                setPadding(0, 0, 0, dp(10))
            })
        }
    }

    private fun makeBtn(label: String, c1: String, c2: String, fgHex: String = "#FFFFFF", onClick: () -> Unit): Button {
        return Button(this).apply {
            text = label; background = gradientBg(c1, c2, 12); setTextColor(Color.parseColor(fgHex)); isAllCaps = false; textSize = 13.5f; setTypeface(null, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(46)).apply { topMargin = dp(10) }
            setOnClickListener { onClick() }
        }
    }

    // --- Tab 0: Emerald Hero Card (Matching User's Reference Screenshots — No Pomodoro!) ---
    private fun buildHomeTab(): View {
        val scroll = ScrollView(this)
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(12), dp(16), dp(24)) }

        // 0. Interactive 3D HTML5/CSS3/JS Glassmorphism Hero Card (Touch-Tilt 3D + Ramadan Lanterns!)
        try {
            val wv3d = android.webkit.WebView(this).apply {
                setBackgroundColor(Color.TRANSPARENT)
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                isVerticalScrollBarEnabled = false
                isHorizontalScrollBarEnabled = false
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(218)).apply { bottomMargin = dp(10) }
                val ar3d = store.isArabic
                val season3d = activeSeason()
                val nextP = PrayerCalculator.getNextPrayer(store.latitude, store.longitude, store.timezoneOffset, ar3d)
                val nextName = nextP.first
                val nextTime = PrayerCalculator.formatExactTime(nextP.second, ar3d)
                val diffMin = maxOf(0L, (nextP.second - System.currentTimeMillis()) / 60_000L)
                val cdStr = String.format("%02d:%02d", diffMin / 60L, diffMin % 60L)
                val badgeTxt = when (season3d) {
                    "RAMADAN" -> if (ar3d) "🏮 رمضان كريم • وضع 3D" else "🏮 Ramadan 3D"
                    "EID" -> if (ar3d) "🎉 عيد مبارك • وضع 3D" else "🎉 Eid 3D"
                    else -> if (ar3d) "✨ حارس وقت المسلم • 3D" else "✨ Muslim Time Keeper 3D"
                }
                val dispN = (if (ar3d) "أهلاً يا " else "Hello, ") + store.userName.ifBlank { if (ar3d) "أنس" else "Anas" }
                val hijriS = PrayerCalculator.formatHijriDate(ar3d, store.hijriOffsetDays)
                val jsonPayload = org.json.JSONObject().apply {
                    put("season", season3d)
                    put("isDark", store.isDarkMode)
                    put("isRtl", ar3d)
                    put("badge", badgeTxt)
                    put("name", dispN)
                    put("hijri", hijriS)
                    put("nextPrayer", nextTime)
                    put("nextPrayerLbl", if (ar3d) "صلاة $nextName" else nextName)
                    put("countdown", cdStr)
                    put("countdownLbl", if (ar3d) "المتبقي (س:د)" else "Remaining")
                    put("tasbeeh", store.totalTasbeehCount.toString())
                    put("tasbeehLbl", if (ar3d) "إجمالي التسبيح" else "Tasbeeh")
                }.toString()
                webViewClient = object : android.webkit.WebViewClient() {
                    override fun onPageFinished(view: android.webkit.WebView?, url: String?) {
                        view?.evaluateJavascript("window.updateHero3D($jsonPayload);", null)
                    }
                }
                loadUrl("file:///android_asset/ui/home_3d.html")
            }
            col.addView(wv3d)
        } catch (_: Exception) { }

        // 1. Seasonal Hero Greeting Card (with Hanging Ramadan Lanterns or Eid Bunting/Kahk/Eidiya on the Card itself!)
        val seasonNow = activeSeason()
        val heroBg = when (seasonNow) {
            "RAMADAN" -> gradientBg("#2E1065", "#78350F", 22).apply { setStroke(dp(2), Color.parseColor("#F59E0B")) }
            "EID" -> gradientBg("#064E3B", "#B45309", 22).apply { setStroke(dp(2), Color.parseColor("#FDE047")) }
            else -> gradientBg(if (store.isDarkMode) "#880F2942" else "#B80284C7", if (store.isDarkMode) "#780C4A6E" else "#A80369A1", 22).apply { setStroke(dp(1), Color.parseColor("#557DD3FC")) }
        }
        val heroFrame = FrameLayout(this).apply {
            background = heroBg
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(16) }
        }
        val heroTopPad = if (seasonNow != "NORMAL") dp(42) else dp(18)
        val heroSidePad = if (seasonNow != "NORMAL") dp(36) else dp(18)
        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(heroSidePad, heroTopPad, heroSidePad, dp(18))
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT)
        }
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val greetWord = when (seasonNow) {
            "RAMADAN" -> if (store.isArabic) "🏮 رمضان كريم ومبارك" else "🏮 Ramadan Kareem"
            "EID" -> if (store.isArabic) "🎉 عيد سعيد ومبارك" else "🎉 Eid Mubarak"
            else -> if (store.isArabic) (if (hour < 12) "☀️ صباح الخير" else "🌙 مساء الخير") else (if (hour < 12) "☀️ Good Morning" else "🌙 Good Evening")
        }
        val displayName = store.userName.ifBlank { if (store.isArabic) "أنس" else "Anas" }

        hero.addView(TextView(this).apply {
            text = greetWord; textSize = 13.5f
            setTypeface(if (seasonNow != "NORMAL") Typeface.SERIF else null, Typeface.BOLD)
            setTextColor(if (seasonNow != "NORMAL") Color.parseColor("#FDE68A") else Color.parseColor("#D1FAE5"))
            gravity = if (seasonNow != "NORMAL") Gravity.CENTER else Gravity.START
        })
        val nameRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = if (seasonNow != "NORMAL") Gravity.CENTER else Gravity.CENTER_VERTICAL
            setPadding(0, dp(4), 0, dp(4))
            setOnClickListener { promptUserName() }
        }
        val homeAvatarRing = FrameLayout(this).apply {
            background = gradientBg("#66FFFFFF", "#4438BDF8", 28)
            setPadding(dp(2), dp(2), dp(2), dp(2))
            layoutParams = LinearLayout.LayoutParams(dp(48), dp(48)).apply { marginEnd = dp(10) }
            addView(makeSenderAvatarView(true, 44).apply {
                layoutParams = FrameLayout.LayoutParams(dp(44), dp(44), Gravity.CENTER)
            })
        }
        nameRow.addView(homeAvatarRing)
        val nameTv = TextView(this).apply {
            text = if (seasonNow != "NORMAL") "۞ $displayName ۞" else displayName
            textSize = 24f
            setTypeface(if (seasonNow != "NORMAL") Typeface.SERIF else null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            alpha = 0f
            translationX = if (store.isArabic) 28f else -28f
            animate().alpha(1f).translationX(0f).setDuration(550L).setInterpolator(OvershootInterpolator(1.2f)).start()
        }
        val waveHandTv = TextView(this).apply {
            text = " 👋"
            textSize = 23f
            pivotX = dp(12).toFloat()
            pivotY = dp(20).toFloat()
            // Cheerful continuous waving hand animation!
            ObjectAnimator.ofFloat(this, "rotation", -14f, 22f).apply {
                duration = 650L
                repeatCount = ValueAnimator.INFINITE
                repeatMode = ValueAnimator.REVERSE
                start()
            }
        }
        nameRow.addView(nameTv)
        nameRow.addView(waveHandTv)
        hero.addView(nameRow)
        val dateFmt = SimpleDateFormat("EEEE • dd MMMM", if (store.isArabic) Locale("ar") else Locale.US)
        hero.addView(TextView(this).apply { text = dateFmt.format(Date()); textSize = 12f; setTextColor(Color.parseColor("#A7F3D0")); setPadding(0, 0, 0, dp(14)) })

        // 4 Mini Translucent Stat Pills inside Emerald Hero (just like reference image!)
        val nextP = PrayerCalculator.getNextPrayer(store.latitude, store.longitude, store.timezoneOffset, store.isArabic)
        val timeFmt = SimpleDateFormat("hh:mm", Locale.US)

        val pillsRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        fun addMiniPill(valText: String, lblText: String, captureTimer: Boolean = false) {
            val pill = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
                background = GradientDrawable().apply { setColor(Color.argb(46, 255, 255, 255)); cornerRadius = dp(14).toFloat() }
                setPadding(dp(6), dp(10), dp(6), dp(10))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(3); marginEnd = dp(3) }
            }
            val vTv = TextView(this).apply {
                text = valText; textSize = if (captureTimer) 13.5f else 14f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE); gravity = Gravity.CENTER
            }
            if (captureTimer) liveTimerTv = vTv
            pill.addView(vTv)
            pill.addView(TextView(this).apply { text = lblText; textSize = 10f; setTextColor(Color.parseColor("#D1FAE5")); gravity = Gravity.CENTER })
            pillsRow.addView(pill)
        }
        addMiniPill("03:00:00", if (store.isArabic) "المتبقي" else "Left", true)
        addMiniPill("${nextP.first}\n${timeFmt.format(Date(nextP.second))}", if (store.isArabic) "الصلاة" else "Prayer")
        addMiniPill("${store.getAppRules().size}", if (store.isArabic) "تطبيقات" else "Apps")
        addMiniPill(if (store.webSafetyEnabled) "✓" else "✕", if (store.isArabic) "الويب" else "Web")
        hero.addView(pillsRow)
        heroFrame.addView(hero)
        if (seasonNow != "NORMAL") {
            val heroDecor = SeasonalOverlayView(this).apply {
                seasonMode = seasonNow
                layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
            }
            heroFrame.addView(heroDecor)
        }
        col.addView(heroFrame)
        col.addView(makeBtn(
            if (store.isArabic) "🤖 اسأل مسلم AI (أسئلة دينية والتحقق من الأحاديث)" else "🤖 Ask Muslim AI (Islamic Q&A & Hadith Check)",
            "#0F766E", "#0284C7"
        ) { openMuslimAiDialog() }.apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(44)).apply { bottomMargin = dp(12) }
        })

        // 2. Daily Screen Time Progress Card (Clean modern style)
        val progCard = makeCard()
        val swDailyTimer = Switch(this).apply {
            text = if (store.isArabic) "⏱️ تفعيل مؤقت الوقت اليومي (اختياري للكبار)" else "⏱️ Enable Daily Phone Timer (Optional)"
            setTextColor(textPrimary())
            setPadding(0, 0, 0, dp(8))
        }
        bindProtectedSwitch(swDailyTimer, { store.dailyTimerEnabled }) { checked ->
            store.dailyTimerEnabled = checked
            if (!checked) {
                store.isPhoneLockedToday = false
                store.lockReason = ""
            }
            renderTab(0)
        }
        progCard.addView(swDailyTimer)
        val topRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        topRow.addView(TextView(this).apply {
            text = "⏱️  ${s("daily_limit")} (${store.dailyPhoneLimitMinutes} ${s("minutes")})"
            textSize = 15f; setTypeface(null, Typeface.BOLD); setTextColor(textPrimary())
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        livePctTv = TextView(this).apply { text = "0%"; textSize = 18f; setTypeface(null, Typeface.BOLD); setTextColor(Color.parseColor("#10B981")) }
        topRow.addView(livePctTv)
        progCard.addView(topRow)

        liveBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(14)).apply { topMargin = dp(12); bottomMargin = dp(14) }
        }
        progCard.addView(liveBar)

        val btnRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        for (delta in listOf(-30, -15, 15, 30)) {
            val b = Button(this).apply {
                text = if (delta > 0) "+${delta}m" else "${delta}m"
                background = gradientBg(btnNeutralBg(), btnNeutralBg(), 10)
                setTextColor(Color.parseColor(btnNeutralFg())); isAllCaps = false
                layoutParams = LinearLayout.LayoutParams(0, dp(38), 1f).apply { marginStart = dp(3); marginEnd = dp(3) }
                setOnClickListener {
                    requireParentPin {
                        store.dailyPhoneLimitMinutes = (store.dailyPhoneLimitMinutes + delta).coerceIn(15, 720)
                        renderTab(0)
                    }
                }
            }
            btnRow.addView(b)
        }
        progCard.addView(btnRow)
        col.addView(progCard)

        // 3. Bedtime Lock Card (Automatic Overnight Sleep Schedule)
        val bedCard = makeCard(if (store.isArabic) "🌙 وضع النوم التلقائي (Bedtime Lock)" else "🌙 Bedtime Lock (Auto Sleep)", "#818CF8")
        val swBed = Switch(this).apply {
            text = if (store.isArabic) "قفل الهاتف تلقائياً وقت النوم (المكالمات الطارئة متاحة)" else "Auto-lock phone during bedtime (Emergency calls allowed)"
            setTextColor(textPrimary())
        }
        bindProtectedSwitch(swBed, { store.bedtimeEnabled }) { checked ->
            store.bedtimeEnabled = checked; renderTab(0)
        }
        bedCard.addView(swBed)

        val bedTimeRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(8), 0, dp(6)) }
        fun addHourCtrl(label: String, hourVal: Int, onChange: (Int) -> Unit) {
            val box = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
                background = gradientBg(btnNeutralBg(), btnNeutralBg(), 12)
                setPadding(dp(8), dp(8), dp(8), dp(8))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(4); marginEnd = dp(4) }
            }
            box.addView(TextView(this).apply { text = label; textSize = 11f; setTextColor(textMuted()); gravity = Gravity.CENTER })
            box.addView(TextView(this).apply { text = String.format(Locale.US, "%02d:00", hourVal); textSize = 17f; setTypeface(null, Typeface.BOLD); setTextColor(Color.parseColor("#818CF8")); gravity = Gravity.CENTER })
            val bRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
            val bMinus = Button(this).apply {
                text = "-"; isAllCaps = false; textSize = 13f
                background = gradientBg("#1E293B", "#1E293B", 8); setTextColor(Color.WHITE)
                layoutParams = LinearLayout.LayoutParams(0, dp(32), 1f).apply { marginEnd = dp(4) }
                setOnClickListener { requireParentPin { onChange((hourVal + 23) % 24); renderTab(0) } }
            }
            val bPlus = Button(this).apply {
                text = "+"; isAllCaps = false; textSize = 13f
                background = gradientBg("#1E293B", "#1E293B", 8); setTextColor(Color.WHITE)
                layoutParams = LinearLayout.LayoutParams(0, dp(32), 1f)
                setOnClickListener { requireParentPin { onChange((hourVal + 1) % 24); renderTab(0) } }
            }
            bRow.addView(bMinus); bRow.addView(bPlus)
            box.addView(bRow)
            bedTimeRow.addView(box)
        }
        addHourCtrl(if (store.isArabic) "بداية النوم" else "Sleep Start", store.bedtimeStartHour) { store.bedtimeStartHour = it }
        addHourCtrl(if (store.isArabic) "الاستيقاظ" else "Wake Up", store.bedtimeEndHour) { store.bedtimeEndHour = it }
        bedCard.addView(bedTimeRow)

        val btnSleepTime = makeBtn(
            if (store.isArabic) "⏰ تحديد ميعاد النوم بدقة (${String.format(Locale.US, "%02d:%02d", store.bedtimeStartHour, store.bedtimeStartMinute)})"
            else "⏰ Set Exact Bedtime (${String.format(Locale.US, "%02d:%02d", store.bedtimeStartHour, store.bedtimeStartMinute)})",
            btnNeutralBg(), btnNeutralBg(), btnNeutralFg()
        ) {
            TimePickerDialog(this, { _, h, m ->
                store.bedtimeStartHour = h
                store.bedtimeStartMinute = m
                renderTab(0)
            }, store.bedtimeStartHour, store.bedtimeStartMinute, false).show()
        }
        bedCard.addView(btnSleepTime)

        val swSleepAdhkar = Switch(this).apply {
            text = if (store.isArabic) "📿 تذكير بأذكار النوم والدلائل قبل الميعاد بـ 10 و5 دقائق" else "📿 Remind Sleep Adhkar & Evidence 10m & 5m before bedtime"
            isChecked = store.sleepAdhkarReminderEnabled
            setTextColor(textPrimary())
            setPadding(0, dp(8), 0, 0)
            setOnCheckedChangeListener { _, checked -> store.sleepAdhkarReminderEnabled = checked }
        }
        bedCard.addView(swSleepAdhkar)
        col.addView(bedCard)

        // 4. Daily & Weekly Usage Reports Card (with Auto-Weekly Reset + Manual Reset!)
        val repCard = makeCard(if (store.isArabic) "📊 تقارير الاستهلاك (اليومي والأسبوعي)" else "📊 Daily & Weekly Usage Reports", "#10B981")
        repCard.addView(TextView(this).apply {
            text = if (store.isArabic) "تابع استهلاكك اليومي والأسبوعي للتطبيقات والإنترنت (يتجدد التقرير الأسبوعي تلقائياً كل أسبوع، ويمكنك التصفير في أي وقت)."
            else "Track daily & weekly app and data usage (weekly report auto-resets each week; manual reset anytime)."
            textSize = 12.5f; setTextColor(textMuted())
        })
        val repBtnRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(8), 0, dp(4)) }
        repBtnRow.addView(Button(this).apply {
            text = if (store.isArabic) "📅 التقرير اليومي" else "📅 Daily Report"
            isAllCaps = false; textSize = 12.5f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE)
            background = gradientBg("#0284C7", "#0EA5E9", 10)
            layoutParams = LinearLayout.LayoutParams(0, dp(42), 1f).apply { marginEnd = dp(5) }
            setOnClickListener { showDailyReportDialog() }
        })
        repBtnRow.addView(Button(this).apply {
            text = if (store.isArabic) "📈 التقرير الأسبوعي" else "📈 Weekly Report"
            isAllCaps = false; textSize = 12.5f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE)
            background = gradientBg("#059669", "#10B981", 10)
            layoutParams = LinearLayout.LayoutParams(0, dp(42), 1f).apply { marginStart = dp(5) }
            setOnClickListener { showWeeklyReportDialog() }
        })
        repCard.addView(repBtnRow)

        val resetRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(4), 0, 0) }
        resetRow.addView(Button(this).apply {
            text = if (store.isArabic) "🔄 تصفير اليوم" else "🔄 Reset Today"
            isAllCaps = false; textSize = 11.5f; setTypeface(null, Typeface.BOLD)
            background = gradientBg(btnNeutralBg(), btnNeutralBg(), 10); setTextColor(Color.parseColor(btnNeutralFg()))
            layoutParams = LinearLayout.LayoutParams(0, dp(36), 1f).apply { marginEnd = dp(5) }
            setOnClickListener {
                requireParentPin({
                    store.resetTodayUsageOnly()
                    Toast.makeText(this@MainActivity, if (store.isArabic) "✅ تم تصفير استهلاك اليوم والبدء من جديد" else "✅ Today's usage reset", Toast.LENGTH_SHORT).show()
                    renderTab(0)
                })
            }
        })
        resetRow.addView(Button(this).apply {
            text = if (store.isArabic) "🗑️ تصفير الأسبوع" else "🗑️ Reset Week"
            isAllCaps = false; textSize = 11.5f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE)
            background = gradientBg("#B91C1C", "#DC2626", 10)
            layoutParams = LinearLayout.LayoutParams(0, dp(36), 1f).apply { marginStart = dp(5) }
            setOnClickListener {
                requireParentPin({
                    store.resetWeeklyUsage()
                    Toast.makeText(this@MainActivity, if (store.isArabic) "✅ تم تصفير التقرير الأسبوعي بالكامل" else "✅ Weekly report reset", Toast.LENGTH_SHORT).show()
                    renderTab(0)
                })
            }
        })
        repCard.addView(resetRow)
        col.addView(repCard)

        // 3. Quick Reset Card
        col.addView(makeBtn(s("reset_today"), btnNeutralBg(), btnNeutralBg(), btnNeutralFg()) {
            requireParentPin { store.resetAllToday(); renderTab(0) }
        })

        updateLiveTimerUi()
        scroll.addView(col)
        return scroll
    }

    private fun showDailyReportDialog() {
        val ar = store.isArabic
        val now = System.currentTimeMillis()
        val startOfDay = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val fromMs = maxOf(startOfDay, store.dailyResetMillis)
        val usm = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager

        val appMap = mutableMapOf<String, Long>()
        var totalMs = 0L
        try {
            val agg = usm.queryAndAggregateUsageStats(fromMs, now) ?: emptyMap()
            for ((pkg, u) in agg) {
                if (u.totalTimeInForeground > 15_000L && pkg != packageName) {
                    appMap[pkg] = u.totalTimeInForeground
                    totalMs += u.totalTimeInForeground
                }
            }
        } catch (_: Exception) { }

        val topApps = appMap.entries.sortedByDescending { it.value }.take(8)
        val phoneMin = maxOf(store.phoneSecondsUsedToday / 60, (totalMs / 60_000L).toInt())
        val dataMb = store.dataUsedTodayBytes / (1024.0 * 1024.0)
        val taskPct = store.getTaskDayPct(store.todayStr())

        val scroll = ScrollView(this)
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(12), dp(16), dp(12)) }
        col.addView(TextView(this).apply {
            text = if (ar) "⏱️ وقت الشاشة اليوم: ${phoneMin / 60} س ${phoneMin % 60} د\n📶 استهلاك الإنترنت اليوم: ${String.format(Locale.US, "%.1f", dataMb)} MB\n✅ إنجاز مهام الجدول اليوم: $taskPct%"
            else "⏱️ Screen Time Today: ${phoneMin / 60}h ${phoneMin % 60}m\n📶 Data Today: ${String.format(Locale.US, "%.1f", dataMb)} MB\n✅ Tasks Completed: $taskPct%"
            textSize = 14f; setTypeface(null, Typeface.BOLD); setTextColor(accentCol())
            setPadding(0, 0, 0, dp(10))
        })

        col.addView(TextView(this).apply {
            text = if (ar) "📱 أكثر التطبيقات استخداماً اليوم:" else "📱 Top Apps Used Today:"
            textSize = 13.5f; setTypeface(null, Typeface.BOLD); setTextColor(textPrimary()); setPadding(0, 0, 0, dp(6))
        })
        if (topApps.isEmpty()) {
            col.addView(TextView(this).apply {
                text = if (ar) "لا يوجد استهلاك مسجّل حتى الآن اليوم." else "No app usage recorded yet today."
                textSize = 13f; setTextColor(textMuted())
            })
        } else {
            val pm = packageManager
            for ((pkg, ms) in topApps) {
                val appName = try { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() } catch (_: Exception) { pkg.substringAfterLast('.') }
                val mins = (ms / 60_000L).toInt()
                col.addView(TextView(this).apply {
                    text = "• $appName — ${if (ar) "$mins دقيقة" else "$mins min"}"
                    textSize = 13f; setTextColor(textPrimary()); setPadding(0, dp(3), 0, dp(3))
                })
            }
        }
        scroll.addView(col)
        AlertDialog.Builder(this)
            .setTitle(if (ar) "📅 تقرير الاستهلاك اليومي" else "📅 Daily Usage Report")
            .setView(scroll)
            .setPositiveButton(if (ar) "إغلاق" else "Close", null)
            .setNeutralButton(if (ar) "🔄 تصفير اليوم" else "🔄 Reset Today") { _, _ ->
                requireParentPin({ store.resetTodayUsageOnly(); renderTab(0) })
            }
            .show()
    }

    private fun showWeeklyReportDialog() {
        val ar = store.isArabic
        val dayMs = 24L * 60L * 60L * 1000L
        val now = System.currentTimeMillis()
        val usm = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager

        // Aggregate screen time for this week (last 7d) vs previous week (days 8..14)
        val thisWeekMap = mutableMapOf<String, Long>()
        var thisWeekMs = 0L
        var prevWeekMs = 0L
        try {
            store.ensureCurrentWeek()
            val wkFrom = maxOf(now - 7L * dayMs, store.weeklyResetMillis)
            val curStats = usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, wkFrom, now) ?: emptyList()
            for (u in curStats) {
                if (u.totalTimeInForeground > 0L && u.packageName != packageName) {
                    thisWeekMap[u.packageName] = (thisWeekMap[u.packageName] ?: 0L) + u.totalTimeInForeground
                    thisWeekMs += u.totalTimeInForeground
                }
            }
            val prevStats = usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, now - 14L * dayMs, now - 7L * dayMs) ?: emptyList()
            for (u in prevStats) {
                if (u.totalTimeInForeground > 0L && u.packageName != packageName) {
                    prevWeekMs += u.totalTimeInForeground
                }
            }
        } catch (_: Exception) { }

        // Aggregate daily history data (Internet bytes) for this week vs previous week
        val hist = store.getDailyHistoryMap()
        val fmtDay = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        var thisWeekDataBytes = 0L
        var prevWeekDataBytes = 0L
        for (d in 0 until 7) {
            val kCur = fmtDay.format(Date(now - d * dayMs))
            val kPrev = fmtDay.format(Date(now - (d + 7) * dayMs))
            thisWeekDataBytes += hist[kCur]?.second ?: 0L
            prevWeekDataBytes += hist[kPrev]?.second ?: 0L
        }
        if (thisWeekDataBytes == 0L) thisWeekDataBytes = store.dataUsedBytes

        val thisMin = (thisWeekMs / 60_000L).toInt()
        val prevMin = (prevWeekMs / 60_000L).toInt()
        val diffTimeStr = if (prevMin > 0) {
            val pct = ((thisMin - prevMin) * 100) / prevMin
            if (pct >= 0) "▲ +$pct%" else "▼ $pct%"
        } else {
            if (ar) "أول أسبوع" else "First week"
        }
        val diffDataStr = if (prevWeekDataBytes > 0L) {
            val pct = (((thisWeekDataBytes - prevWeekDataBytes) * 100L) / prevWeekDataBytes).toInt()
            if (pct >= 0) "▲ +$pct%" else "▼ $pct%"
        } else {
            if (ar) "أول أسبوع" else "First week"
        }

        val pm = packageManager
        val topApps = thisWeekMap.entries.sortedByDescending { it.value }.take(5)

        val scroll = ScrollView(this)
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = if (ar) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
            setPadding(dp(18), dp(14), dp(18), dp(14))
        }

        fun addSummaryLine(title: String, value: String, badge: String, colHex: String) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                background = gradientBg(btnNeutralBg(), btnNeutralBg(), 12)
                setPadding(dp(12), dp(10), dp(12), dp(10))
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) }
            }
            val left = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            left.addView(TextView(this).apply { text = title; textSize = 12f; setTextColor(textMuted()) })
            left.addView(TextView(this).apply { text = value; textSize = 16f; setTypeface(null, Typeface.BOLD); setTextColor(Color.parseColor(colHex)) })
            row.addView(left)
            row.addView(TextView(this).apply { text = badge; textSize = 12.5f; setTypeface(null, Typeface.BOLD); setTextColor(Color.parseColor("#F59E0B")) })
            box.addView(row)
        }

        val hThis = thisMin / 60; val mThis = thisMin % 60
        addSummaryLine(
            if (ar) "⏱️ إجمالي وقت الشاشة (آخر 7 أيام)" else "⏱️ Total Screen Time (Last 7 Days)",
            if (ar) "${hThis}س ${mThis}د" else "${hThis}h ${mThis}m",
            diffTimeStr,
            "#10B981"
        )
        addSummaryLine(
            if (ar) "📶 إجمالي استهلاك الإنترنت (آخر 7 أيام)" else "📶 Total Internet Usage (Last 7 Days)",
            formatDataMb(thisWeekDataBytes),
            diffDataStr,
            "#0284C7"
        )

        box.addView(TextView(this).apply {
            text = if (ar) "\n🏆 أكثر 5 تطبيقات استخداماً هذا الأسبوع:" else "\n🏆 Top 5 Most Used Apps This Week:"
            textSize = 14f; setTypeface(null, Typeface.BOLD); setTextColor(textPrimary())
            setPadding(0, dp(4), 0, dp(8))
        })

        if (topApps.isEmpty()) {
            box.addView(TextView(this).apply {
                text = if (ar) "لا توجد بيانات كافية بعد — تأكد من تفعيل صلاحية تتبع التطبيقات (Usage Access)." else "No usage data yet — make sure Usage Access permission is granted."
                textSize = 12.5f; setTextColor(textMuted())
            })
        } else {
            val maxMs = maxOf(1L, topApps.first().value)
            for ((pkg, ms) in topApps) {
                val appLabel = try { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() } catch (_: Exception) { pkg }
                val mins = (ms / 60_000L).toInt()
                val hrs = mins / 60; val remM = mins % 60
                val timeStr = if (hrs > 0) "${hrs}h ${remM}m" else "${remM}m"

                val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                row.addView(TextView(this).apply { text = appLabel; textSize = 13.5f; setTypeface(null, Typeface.BOLD); setTextColor(textPrimary()); layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) })
                row.addView(TextView(this).apply { text = timeStr; textSize = 13f; setTextColor(Color.parseColor("#10B981")) })
                box.addView(row)

                val bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
                    max = 100
                    progress = ((ms * 100L) / maxMs).toInt().coerceIn(5, 100)
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(10)).apply { topMargin = dp(3); bottomMargin = dp(10) }
                }
                box.addView(bar)
            }
        }

        scroll.addView(box)
        AlertDialog.Builder(this)
            .setTitle(if (ar) "📊 التقرير الأسبوعي السريع" else "📊 Quick Weekly Report")
            .setView(scroll)
            .setPositiveButton(if (ar) "إغلاق" else "Close", null)
            .show()
    }

    // --- Tab 1: Apps Picker ---
    private fun showInstalledAppPicker() {
        val pm = packageManager
        val installed = pm.getInstalledApplications(PackageManager.GET_META_DATA)
            .filter { pm.getLaunchIntentForPackage(it.packageName) != null && it.packageName != packageName }
            .map { Pair(pm.getApplicationLabel(it).toString(), it.packageName) }
            .sortedBy { it.first.lowercase() }

        val dialogLayout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(14), dp(16), dp(14)) }
        val searchIn = EditText(this).apply { hint = s("search_hint") }
        val listView = ListView(this).apply { layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(360)) }
        dialogLayout.addView(searchIn); dialogLayout.addView(listView)

        val dlg = AlertDialog.Builder(this).setTitle(s("pick_app_title")).setView(dialogLayout).setNegativeButton(s("cancel"), null).create()
        fun refreshList(q: String) {
            val filtered = if (q.isEmpty()) installed else installed.filter { it.first.contains(q, true) || it.second.contains(q, true) }
            listView.adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, filtered.map { it.first })
            listView.setOnItemClickListener { _, _, pos, _ -> dlg.dismiss(); askAppLimitDialog(filtered[pos].first, filtered[pos].second) }
        }
        refreshList("")
        searchIn.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) { refreshList(s?.toString() ?: "") }
            override fun afterTextChanged(s: Editable?) {}
        })
        dlg.show()
    }

    private fun askAppLimitDialog(appName: String, pkg: String) {
        val limIn = EditText(this).apply { setText("60"); inputType = InputType.TYPE_CLASS_NUMBER }
        AlertDialog.Builder(this).setTitle("$appName — ${s("limit_min")}").setView(limIn)
            .setPositiveButton(s("save")) { _, _ ->
                val lim = (limIn.text.toString().toIntOrNull() ?: 60).coerceIn(1, 720)
                val list = store.getAppRules(); list.removeAll { it.packageName.equals(pkg, true) }
                list.add(AppRule(pkg, appName, lim)); store.saveAppRules(list); run { manageSubTab = 0; renderTab(5) }
            }.setNegativeButton(s("cancel"), null).show()
    }

    private fun buildAppsTab(): View {
        val scroll = ScrollView(this)
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(16), dp(16), dp(24)) }
        col.addView(makeBtn(s("add_app_btn"), "#059669", "#10B981") { requireParentPin { showInstalledAppPicker() } })
        col.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(1, dp(14)) })

        for (rule in store.getAppRules()) {
            val itemCard = makeCard()
            itemCard.addView(TextView(this).apply { text = "${rule.displayName}  (${rule.dailyLimitMinutes} ${s("minutes")})"; textSize = 15.5f; setTypeface(null, Typeface.BOLD); setTextColor(textPrimary()) })
            itemCard.addView(TextView(this).apply { text = "${s("used_today")}: ${rule.secondsUsedToday / 60}m  •  ${rule.packageName}"; textSize = 12f; setTextColor(textMuted()) })

            val actionRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(10) }
            }
            val btnEdit = Button(this).apply {
                text = if (store.isArabic) "✏️ تعديل الوقت" else "✏️ Edit Time"
                background = gradientBg("#0284C7", "#0EA5E9", 12)
                setTextColor(Color.WHITE); isAllCaps = false; textSize = 13f; setTypeface(null, Typeface.BOLD)
                layoutParams = LinearLayout.LayoutParams(0, dp(42), 1.2f).apply { marginEnd = dp(8) }
                setOnClickListener {
                    requireParentPin {
                        val limIn = EditText(this@MainActivity).apply {
                            setText(rule.dailyLimitMinutes.toString())
                            inputType = InputType.TYPE_CLASS_NUMBER
                            setSelection(text.length)
                        }
                        AlertDialog.Builder(this@MainActivity)
                            .setTitle(if (store.isArabic) "تعديل وقت ${rule.displayName} (بالدقائق)" else "Edit ${rule.displayName} Limit (min)")
                            .setMessage(if (store.isArabic) "اكتب الوقت الجديد مباشرة (مثلاً 120) بدون حذف المؤقت:" else "Enter the new daily limit in minutes directly:")
                            .setView(limIn)
                            .setPositiveButton(s("save")) { _, _ ->
                                val newLim = (limIn.text.toString().toIntOrNull() ?: rule.dailyLimitMinutes).coerceIn(1, 1440)
                                val list = store.getAppRules()
                                for (i in list.indices) {
                                    if (list[i].packageName.equals(rule.packageName, true)) {
                                        list[i] = list[i].copy(dailyLimitMinutes = newLim, reopenAttempts = 0)
                                        break
                                    }
                                }
                                store.saveAppRules(list)
                                Toast.makeText(this@MainActivity, if (store.isArabic) "تم تعديل الوقت إلى $newLim دقيقة!" else "Updated limit to $newLim min!", Toast.LENGTH_SHORT).show()
                                run { manageSubTab = 0; renderTab(5) }
                            }
                            .setNegativeButton(s("cancel"), null)
                            .show()
                    }
                }
            }
            val btnRemove = Button(this).apply {
                text = s("remove")
                background = gradientBg("#DC2626", "#EF4444", 12)
                setTextColor(Color.WHITE); isAllCaps = false; textSize = 13f; setTypeface(null, Typeface.BOLD)
                layoutParams = LinearLayout.LayoutParams(0, dp(42), 1f)
                setOnClickListener {
                    requireParentPin { val list = store.getAppRules(); list.removeAll { it.packageName.equals(rule.packageName, true) }; store.saveAppRules(list); run { manageSubTab = 0; renderTab(5) } }
                }
            }
            actionRow.addView(btnEdit); actionRow.addView(btnRemove)
            itemCard.addView(actionRow)
            col.addView(itemCard)
        }
        scroll.addView(col)
        return scroll
    }

    // --- Tab 2: Prayer & Adhan (Localized Prayer Names!) ---
    private fun buildPrayerTab(): View {
        val ar = store.isArabic
        val scroll = ScrollView(this)
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), dp(10), dp(12), dp(24)) }

        // 0. Animated Dynamic Mosque Sky Hero (Fajr / Sunrise / Dhuhr / Asr / Maghrib / Isha)
        val skyView = MosqueSkyView(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(248)).apply { bottomMargin = dp(8) }
        }
        liveMosqueSky = skyView
        updateLiveMosqueSky()
        col.addView(skyView)

        // 0B. Compact Horizontal 6-Prayer Strip + Hijri Date Header
        val stripCard = makeCard()
        stripCard.addView(TextView(this).apply {
            text = "🗓️ ${PrayerCalculator.formatHijriDate(ar, store.hijriOffsetDays)}"
            textSize = 13f; setTypeface(null, Typeface.BOLD); setTextColor(accentCol()); gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(8))
            setOnClickListener { openHijriCalendarDialog() }
        })
        val dispTimes = PrayerCalculator.calculateDisplayTimes(store.latitude, store.longitude, store.timezoneOffset)
        val nextPInfo = PrayerCalculator.getNextPrayer(store.latitude, store.longitude, store.timezoneOffset, ar)
        val stripRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            // Explicitly follow language direction: RTL (Fajr on right -> Isha on left) for Arabic/Urdu, LTR for English/French/etc.
            layoutDirection = if (Strings.isRtl(store.appLanguage)) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
        }
        val orderedKeys = if (Strings.isRtl(store.appLanguage))
            listOf("Isha", "Maghrib", "Asr", "Dhuhr", "Sunrise", "Fajr")
        else
            listOf("Fajr", "Sunrise", "Dhuhr", "Asr", "Maghrib", "Isha")
        for (k in orderedKeys) {
            val calP = dispTimes[k] ?: continue
            val locName = PrayerCalculator.localizedName(k, ar)
            val isDefaultNext = (selectedPrayerKey == null && locName == nextPInfo.first)
            val isUserSelected = (selectedPrayerKey == k)
            val highlight = isDefaultNext || isUserSelected
            val cell = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
                setPadding(dp(2), dp(6), dp(2), dp(6))
                if (isUserSelected) {
                    background = gradientBg("#0284C7", "#0EA5E9", 10)
                } else if (isDefaultNext) {
                    background = gradientBg("#059669", "#10B981", 10)
                }
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener {
                    selectedPrayerKey = k
                    renderTab(4)
                }
            }
            val iconStr = when (k) {
                "Fajr" -> "🌌"; "Sunrise" -> "🌅"; "Dhuhr" -> "☀️"; "Asr" -> "🌤️"; "Maghrib" -> "🌇"; else -> "🌙"
            }
            cell.addView(TextView(this).apply { text = iconStr; textSize = 14f; gravity = Gravity.CENTER })
            cell.addView(TextView(this).apply {
                text = locName; textSize = 10.5f; setTypeface(null, Typeface.BOLD)
                setTextColor(if (highlight) Color.WHITE else textPrimary()); gravity = Gravity.CENTER
            })
            cell.addView(TextView(this).apply {
                text = SimpleDateFormat("hh:mm", Locale.US).format(calP.time)
                textSize = 10.5f; setTypeface(null, Typeface.BOLD)
                setTextColor(if (highlight) Color.parseColor("#FEF08A") else accentCol()); gravity = Gravity.CENTER
            })
            stripRow.addView(cell)
        }
        stripCard.addView(stripRow)
        if (selectedPrayerKey != null) {
            stripCard.addView(TextView(this).apply {
                text = if (ar) "🔄 اضغط هنا للعودة للصلاة القادمة الحالية" else "🔄 Tap to return to live next prayer"
                textSize = 11.5f; setTypeface(null, Typeface.BOLD); setTextColor(Color.parseColor("#F59E0B"))
                gravity = Gravity.CENTER; setPadding(0, dp(6), 0, dp(2))
                setOnClickListener { selectedPrayerKey = null; renderTab(4) }
            })
        }
        stripCard.addView(makeBtn(
            if (ar) "📍 تحديد موقعي وتوقيت بلدي تلقائياً (GPS)" else "📍 Auto-Detect My Country & Prayer Times (GPS)",
            "#0284C7", "#0EA5E9"
        ) {
            store.autoLocationEnabled = true
            detectLocationAndCityAsync(silent = false)
        }.apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(38)).apply { topMargin = dp(8) }
            textSize = 12.5f
        })
        col.addView(stripCard)

        val ctrlCard = makeCard(s("prayer_title"), "#10B981")
        val swLock = Switch(this).apply {
            text = s("prayer_lock_sw")
            isChecked = store.prayerLockEnabled
            setTextColor(textPrimary())
            setOnClickListener {
                val wantOn = isChecked
                if (wantOn) {
                    isChecked = false
                    AlertDialog.Builder(this@MainActivity)
                        .setTitle(if (store.isArabic) "⚠️ تنبيه مهم قبل تفعيل قفل الصلاة" else "⚠️ Important Warning Before Enabling")
                        .setMessage(if (store.isArabic) "عند تفعيل هذا الخيار، سيتم قفل الهاتف وقت الصلاة ولن تستطيع فتح الموبايل إلا برمز الوالدين (أو بعد انتهاء مدة الصلاة). المكالمات الطارئة فقط ستبقى متاحة.\n\nيرجى التأكد من قرارك قبل التفعيل." else "When enabled, your phone will lock automatically at prayer time and can only be unlocked with the Parent PIN (or when the prayer break ends). Emergency calls remain available.\n\nPlease confirm your decision.")
                        .setPositiveButton(if (store.isArabic) "تأكيد التفعيل" else "Confirm & Enable") { _, _ ->
                            requireParentPin {
                                store.prayerLockEnabled = true
                                isChecked = true
                            }
                        }
                        .setNegativeButton(s("cancel"), null)
                        .show()
                } else {
                    isChecked = true
                    requireParentPin {
                        store.prayerLockEnabled = false
                        isChecked = false
                    }
                }
            }
        }
        val swAdhan = Switch(this).apply { text = s("adhan_sw"); setTextColor(textPrimary()) }; bindProtectedSwitch(swAdhan, { store.adhanAudioEnabled }) { store.adhanAudioEnabled = it }
        val swSilent = Switch(this).apply {
            text = if (store.isArabic) "🔇 وضع الصمت التلقائي للمسجد (كتم الرنين وإعادته)" else "🔇 Mosque Auto-Silent (Mute & restore ringer)"
            setTextColor(textPrimary())
        }
        bindProtectedSwitch(swSilent, { store.mosqueAutoSilentEnabled }) { store.mosqueAutoSilentEnabled = it }
        val swAdhkar = Switch(this).apply {
            text = if (store.isArabic) "📿 إلزام أذكار بعد الصلاة لفتح الموبايل" else "📿 Require Post-Prayer Adhkar to unlock phone"
            setTextColor(textPrimary())
        }
        bindProtectedSwitch(swAdhkar, { store.postPrayerAdhkarEnabled }) { store.postPrayerAdhkarEnabled = it }
        ctrlCard.addView(swLock); ctrlCard.addView(swAdhan); ctrlCard.addView(swSilent); ctrlCard.addView(swAdhkar)

        ctrlCard.addView(TextView(this).apply { text = "\n${s("prayer_dur_label")} ${store.prayerDurationMinutes} ${s("minutes")}"; setTextColor(Color.parseColor("#10B981")); setTypeface(null, Typeface.BOLD) })
        val durRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(8), 0, dp(4)) }
        for (mins in listOf(15, 30, 45, 60)) {
            val sel = (store.prayerDurationMinutes == mins)
            val b = Button(this).apply {
                text = "${mins}m"
                background = if (sel) gradientBg("#059669", "#10B981", 10) else gradientBg(btnNeutralBg(), btnNeutralBg(), 10)
                setTextColor(if (sel) Color.WHITE else Color.parseColor(btnNeutralFg()))
                layoutParams = LinearLayout.LayoutParams(0, dp(38), 1f).apply { marginStart = dp(3); marginEnd = dp(3) }
                setOnClickListener { requireParentPin { store.prayerDurationMinutes = mins; renderTab(4) } }
            }
            durRow.addView(b)
        }
        ctrlCard.addView(durRow)

        prayerWaveView = AdhanWaveView(this).apply {
            isPlayingWave = (testPlayer?.isPlaying == true)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(48)).apply {
                topMargin = dp(10); bottomMargin = dp(4)
            }
        }
        ctrlCard.addView(prayerWaveView)
        // Iqama Settings (El-Hosary Audio + Delay after Adhan)
        val swIqama = Switch(this).apply {
            text = if (store.isArabic) "📢 تشغيل صوت الإقامة (الشيخ الحصري) وقفل الشاشة عند الإقامة" else "📢 Play Iqama Audio (El-Hosary) & Lock at Iqama"
            setTextColor(textPrimary())
        }
        bindProtectedSwitch(swIqama, { store.iqamaAudioEnabled }) { store.iqamaAudioEnabled = it }
        ctrlCard.addView(swIqama)
        val nmCheck = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (!nmCheck.isNotificationPolicyAccessGranted) {
            ctrlCard.addView(makeBtn(
                if (store.isArabic) "🔕 تفعيل صلاحية الصامت التلقائي وقت الصلاة" else "🔕 Grant Auto-Silent (DND) Permission",
                "#D97706", "#F59E0B"
            ) {
                try {
                    startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
                } catch (_: Exception) { }
            })
        }
        ctrlCard.addView(TextView(this).apply {
            text = if (store.isArabic) "⏱️ موعد الإقامة بعد الأذان بـ ${store.iqamaDelayMinutes} دقيقة:" else "⏱️ Iqama delay after Adhan: ${store.iqamaDelayMinutes} min:"
            setTextColor(accentCol()); setTypeface(null, Typeface.BOLD); setPadding(0, dp(6), 0, dp(4))
        })
        val iqRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, 0, 0, dp(8)) }
        for (mins in listOf(5, 10, 15, 20)) {
            val sel = (store.iqamaDelayMinutes == mins)
            iqRow.addView(Button(this).apply {
                text = if (store.isArabic) "$mins د" else "${mins}m"
                background = if (sel) gradientBg("#0284C7", "#0EA5E9", 10) else gradientBg(btnNeutralBg(), btnNeutralBg(), 10)
                setTextColor(if (sel) Color.WHITE else Color.parseColor(btnNeutralFg()))
                layoutParams = LinearLayout.LayoutParams(0, dp(36), 1f).apply { marginStart = dp(3); marginEnd = dp(3) }
                setOnClickListener { requireParentPin { store.iqamaDelayMinutes = mins; renderTab(4) } }
            })
        }
        ctrlCard.addView(iqRow)

        // Qibla Compass + Hijri Calendar quick tools row
        val islamicToolsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) }
        }
        islamicToolsRow.addView(Button(this).apply {
            text = if (store.isArabic) "🧭 بوصلة القبلة" else "🧭 Qibla Compass"
            isAllCaps = false; textSize = 13f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE)
            background = gradientBg("#059669", "#10B981", 12)
            layoutParams = LinearLayout.LayoutParams(0, dp(42), 1f).apply { marginEnd = dp(6) }
            setOnClickListener { openQiblaCompassDialog() }
        })
        islamicToolsRow.addView(Button(this).apply {
            text = if (store.isArabic) "🗓️ التقويم الهجري" else "🗓️ Hijri Calendar"
            isAllCaps = false; textSize = 13f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE)
            background = gradientBg("#0284C7", "#0EA5E9", 12)
            layoutParams = LinearLayout.LayoutParams(0, dp(42), 1f)
            setOnClickListener { openHijriCalendarDialog() }
        })
        ctrlCard.addView(islamicToolsRow)

        ctrlCard.addView(makeBtn(if (store.isArabic) "📢 تجربة صوت الإقامة (الشيخ الحصري)" else "📢 Test Iqama Audio (El-Hosary)", "#059669", "#10B981") {
            try {
                testPlayer?.stop(); testPlayer?.release()
                testPlayer = MediaPlayer.create(this, R.raw.iqama)
                testPlayer?.setOnCompletionListener { prayerWaveView?.isPlayingWave = false }
                testPlayer?.start()
                prayerWaveView?.isPlayingWave = true
            } catch (_: Exception) { }
        })
        ctrlCard.addView(makeBtn(s("test_adhan"), "#D97706", "#F59E0B") {
            try {
                testPlayer?.stop(); testPlayer?.release()
                testPlayer = MediaPlayer.create(this, R.raw.adhan)
                testPlayer?.setOnCompletionListener { prayerWaveView?.isPlayingWave = false }
                testPlayer?.start()
                prayerWaveView?.isPlayingWave = true
            } catch (_: Exception) { }
        })
        ctrlCard.addView(makeBtn(s("stop"), btnNeutralBg(), btnNeutralBg(), btnNeutralFg()) {
            try { testPlayer?.stop(); testPlayer?.release() } catch (_: Exception) { }
            testPlayer = null
            prayerWaveView?.isPlayingWave = false
        })
        ctrlCard.addView(makeBtn(s("test_lock"), "#0D9488", "#0284C7") {
            requireParentPin {
                startActivity(Intent(this, LockOverlayActivity::class.java).apply {
                    putExtra("MODE", "PRAYER_LOCK")
                    putExtra("REASON", if (store.isArabic) "صلاة العصر (تجربة)" else "Asr (Test)")
                    putExtra("END_MILLIS", System.currentTimeMillis() + store.prayerDurationMinutes * 60_000L)
                })
            }
        })
        ctrlCard.addView(makeBtn(if (store.isArabic) "📿 تجربة شاشة أذكار بعد الصلاة" else "📿 Test Post-Prayer Adhkar Screen", "#059669", "#10B981") {
            startActivity(Intent(this, LockOverlayActivity::class.java).apply {
                putExtra("MODE", "ADHKAR_LOCK")
                putExtra("REASON", if (store.isArabic) "يرجى قراءة أذكار بعد الصلاة لفتح الموبايل" else "Please read Post-Prayer Adhkar to unlock your phone")
            })
        })
        col.addView(ctrlCard)

        val fmt = SimpleDateFormat("hh:mm a", Locale.US)
        val times = PrayerCalculator.calculateDisplayTimes(store.latitude, store.longitude, store.timezoneOffset)
        for ((enName, cal) in times) {
            val rowCard = makeCard()
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            row.addView(TextView(this).apply { text = PrayerCalculator.localizedName(enName, store.isArabic); textSize = 16f; setTypeface(null, Typeface.BOLD); setTextColor(textPrimary()); layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) })
            row.addView(TextView(this).apply { text = fmt.format(cal.time); textSize = 16f; setTypeface(null, Typeface.BOLD); setTextColor(Color.parseColor("#10B981")) })
            rowCard.addView(row); col.addView(rowCard)
        }
        scroll.addView(col)
        return scroll
    }

    private fun tryUpdateLocationFromGps(): Boolean {
        val hasFine = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!hasFine && !hasCoarse) return false
        return try {
            val lm = getSystemService(Context.LOCATION_SERVICE) as LocationManager
            val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)
            var best: android.location.Location? = null
            for (p in providers) {
                if (lm.isProviderEnabled(p)) {
                    val loc = lm.getLastKnownLocation(p)
                    if (loc != null && (best == null || loc.accuracy < best.accuracy)) best = loc
                }
            }
            if (best != null) {
                store.latitude = best.latitude
                store.longitude = best.longitude
                true
            } else false
        } catch (_: Exception) { false }
    }

    private fun openQiblaCompassDialog() {
        val ar = store.isArabic
        // Request Location permission so Qibla & Magnetic Declination use exact real coordinates!
        val hasFine = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!hasFine) {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                2026
            )
        }
        val gpsUsed = tryUpdateLocationFromGps()

        val lat = store.latitude
        val lon = store.longitude
        val qiblaBearing = PrayerCalculator.calculateQiblaBearing(lat, lon)
        val magDeclination = try {
            GeomagneticField(lat.toFloat(), lon.toFloat(), 0f, System.currentTimeMillis()).declination
        } catch (_: Exception) { 4.8f }

        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
        }
        val statusTv = TextView(this).apply {
            text = if (ar) "ضع الهاتف أفقيًا تمامًا وأدره حتى يصبح السهم أخضر للأعلى" else "Hold phone flat and rotate until arrow turns green pointing up"
            textSize = 13f; setTypeface(null, Typeface.BOLD); setTextColor(accentCol()); gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(6))
        }
        val accTv = TextView(this).apply {
            text = if (ar) (if (gpsUsed) "📍 تم تحديد موقعك بدقة عبر GPS" else "📍 الموقع: إحداثيات المدينة المحفوظة")
            else (if (gpsUsed) "📍 Exact GPS location active" else "📍 Using saved city coordinates")
            textSize = 11.5f; setTextColor(textMuted()); gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(8))
        }
        val compass = QiblaCompassView(this).apply {
            qiblaBearingDeg = qiblaBearing
            layoutParams = LinearLayout.LayoutParams(dp(260), dp(260))
        }
        val degTv = TextView(this).apply {
            text = if (ar) "زاوية القبلة الحقيقية: ${qiblaBearing.toInt()}°" else "True Qibla Bearing: ${qiblaBearing.toInt()}°"
            textSize = 13.5f; setTypeface(null, Typeface.BOLD); setTextColor(textPrimary()); gravity = Gravity.CENTER
            setPadding(0, dp(10), 0, 0)
        }
        box.addView(statusTv); box.addView(accTv); box.addView(compass); box.addView(degTv)

        val sm = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val accelSensor = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val magSensor = sm.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
        val gravity = FloatArray(3)
        val geomag = FloatArray(3)
        var hasGrav = false
        var hasMag = false
        var smoothAz: Float? = null
        var lastAlignedVibrated = false

        val listener = object : SensorEventListener {
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
                if (sensor?.type == Sensor.TYPE_MAGNETIC_FIELD) {
                    val calMsg = when (accuracy) {
                        SensorManager.SENSOR_STATUS_ACCURACY_HIGH -> if (ar) "✅ دقة البوصلة: عالية جدًا" else "✅ Compass Accuracy: High"
                        SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM -> if (ar) "ℹ️ دقة البوصلة: متوسطة" else "ℹ️ Compass Accuracy: Medium"
                        else -> if (ar) "⚠️ حرّك الهاتف على شكل ∞ في الهواء لمعايرة البوصلة" else "⚠️ Move phone in a figure-8 (∞) to calibrate"
                    }
                    accTv.text = calMsg
                }
            }

            override fun onSensorChanged(event: SensorEvent) {
                val alphaRaw = 0.25f
                if (event.sensor.type == Sensor.TYPE_ACCELEROMETER) {
                    if (!hasGrav) {
                        System.arraycopy(event.values, 0, gravity, 0, 3); hasGrav = true
                    } else {
                        for (i in 0..2) gravity[i] += alphaRaw * (event.values[i] - gravity[i])
                    }
                } else if (event.sensor.type == Sensor.TYPE_MAGNETIC_FIELD) {
                    if (!hasMag) {
                        System.arraycopy(event.values, 0, geomag, 0, 3); hasMag = true
                    } else {
                        for (i in 0..2) geomag[i] += alphaRaw * (event.values[i] - geomag[i])
                    }
                }
                if (!hasGrav || !hasMag) return
                val rm = FloatArray(9)
                val im = FloatArray(9)
                if (!SensorManager.getRotationMatrix(rm, im, gravity, geomag)) return
                val ori = FloatArray(3)
                SensorManager.getOrientation(rm, ori)
                // Convert magnetic azimuth -> TRUE NORTH using GeomagneticField declination!
                val rawTrueAz = ((Math.toDegrees(ori[0].toDouble()).toFloat() + magDeclination + 360f) % 360f)

                // Shortest-angle circular smoothing (zero 359->0 jump, zero lag!)
                val cur = smoothAz
                val nextAz = if (cur == null) {
                    rawTrueAz
                } else {
                    var delta = rawTrueAz - cur
                    if (delta > 180f) delta -= 360f
                    if (delta < -180f) delta += 360f
                    ((cur + 0.20f * delta) + 360f) % 360f
                }
                smoothAz = nextAz
                compass.azimuthDeg = nextAz

                val aligned = compass.isAlignedToQibla()
                if (aligned) {
                    statusTv.text = if (ar) "✅ ممتاز! أنت متجه الآن نحو القبلة بدقة" else "✅ Aligned with Qibla!"
                    statusTv.setTextColor(Color.parseColor("#10B981"))
                    if (!lastAlignedVibrated) {
                        lastAlignedVibrated = true
                        vibrateDhikr(false)
                    }
                } else {
                    lastAlignedVibrated = false
                    statusTv.text = if (ar) "أدِر الهاتف أفقيًا حتى يشير السهم الأخضر للأعلى" else "Rotate flat until green arrow points up"
                    statusTv.setTextColor(accentCol())
                }
                degTv.text = if (ar) "اتجاهك الحقيقي: ${nextAz.toInt()}°  •  القبلة: ${qiblaBearing.toInt()}°" else "True Heading: ${nextAz.toInt()}° • Qibla: ${qiblaBearing.toInt()}°"
            }
        }

        val dlg = AlertDialog.Builder(this)
            .setTitle(if (ar) "🧭 بوصلة القبلة الدقيقة" else "🧭 Accurate Qibla Compass")
            .setView(box)
            .setPositiveButton(if (ar) "إغلاق" else "Close", null)
            .create()
        dlg.setOnDismissListener { sm.unregisterListener(listener) }
        if (accelSensor != null && magSensor != null) {
            sm.registerListener(listener, accelSensor, SensorManager.SENSOR_DELAY_GAME)
            sm.registerListener(listener, magSensor, SensorManager.SENSOR_DELAY_GAME)
        } else {
            statusTv.text = if (ar) "⚠️ هذا الهاتف لا يحتوي على حساس بوصلة مغناطيسية — زاوية القبلة ${qiblaBearing.toInt()}° (جنوب شرق)" else "No magnetic compass sensor — Qibla is ${qiblaBearing.toInt()}°"
        }
        dlg.show()
    }

    private fun openHijriCalendarDialog() {
        val ar = store.isArabic
        var nowH = PrayerCalculator.getUmmAlQuraNow(store.hijriOffsetDays)
        var viewYear = nowH.get(IslamicCalendar.YEAR)
        var viewMonth = nowH.get(IslamicCalendar.MONTH)
        var todayY = viewYear; var todayM = viewMonth; var todayD = nowH.get(IslamicCalendar.DAY_OF_MONTH)
        val monthsAr = arrayOf("محرم", "صفر", "ربيع الأول", "ربيع الثاني", "جمادى الأولى", "جمادى الثاني", "رجب", "شعبان", "رمضان", "شوال", "ذو القعدة", "ذو الحجة")
        val monthsEn = arrayOf("Muharram", "Safar", "Rabi I", "Rabi II", "Jumada I", "Jumada II", "Rajab", "Sha'ban", "Ramadan", "Shawwal", "Dhul Qi'dah", "Dhul Hijjah")
        val wkAr = arrayOf("سبت", "أحد", "إثن", "ثلا", "أرب", "خمي", "جمع")
        val wkEn = arrayOf("Sat", "Sun", "Mon", "Tue", "Wed", "Thu", "Fri")

        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(14), dp(12), dp(14), dp(12)) }
        val navRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val prevBtn = Button(this).apply { text = "◀"; layoutParams = LinearLayout.LayoutParams(dp(44), dp(38)) }
        val monthTitle = TextView(this).apply {
            textSize = 16f; setTypeface(null, Typeface.BOLD); setTextColor(accentCol()); gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val nextBtn = Button(this).apply { text = "▶"; layoutParams = LinearLayout.LayoutParams(dp(44), dp(38)) }
        navRow.addView(prevBtn); navRow.addView(monthTitle); navRow.addView(nextBtn)

        val gridContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dp(8), 0, dp(8)) }
        val footerTv = TextView(this).apply {
            textSize = 13f; setTypeface(null, Typeface.BOLD); setTextColor(Color.parseColor("#10B981")); gravity = Gravity.CENTER
        }

        // ±1 day fine-tuning row for local moon sighting
        val adjRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, 0)
        }
        val btnMinus1 = Button(this).apply { text = if (ar) "-1 يوم" else "-1d"; isAllCaps = false; textSize = 11.5f; layoutParams = LinearLayout.LayoutParams(0, dp(34), 1f).apply { marginEnd = dp(4) } }
        val btnReset0 = Button(this).apply { text = if (ar) "أم القرى" else "Auto"; isAllCaps = false; textSize = 11.5f; layoutParams = LinearLayout.LayoutParams(0, dp(34), 1f).apply { marginEnd = dp(4) } }
        val btnPlus1 = Button(this).apply { text = if (ar) "+1 يوم" else "+1d"; isAllCaps = false; textSize = 11.5f; layoutParams = LinearLayout.LayoutParams(0, dp(34), 1f) }
        adjRow.addView(btnMinus1); adjRow.addView(btnReset0); adjRow.addView(btnPlus1)

        fun renderMonth() {
            nowH = PrayerCalculator.getUmmAlQuraNow(store.hijriOffsetDays)
            todayY = nowH.get(IslamicCalendar.YEAR)
            todayM = nowH.get(IslamicCalendar.MONTH)
            todayD = nowH.get(IslamicCalendar.DAY_OF_MONTH)

            val mName = if (ar) monthsAr[viewMonth.coerceIn(0, 11)] else monthsEn[viewMonth.coerceIn(0, 11)]
            monthTitle.text = if (ar) "$mName $viewYear هـ" else "$mName $viewYear AH"
            gridContainer.removeAllViews()

            val wkRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            val wkNames = if (ar) wkAr else wkEn
            for (w in wkNames) {
                wkRow.addView(TextView(this).apply {
                    text = w; textSize = 11.5f; setTypeface(null, Typeface.BOLD); setTextColor(textMuted()); gravity = Gravity.CENTER
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                })
            }
            gridContainer.addView(wkRow)

            val firstDay = IslamicCalendar().apply {
                try { calculationType = IslamicCalendar.CalculationType.ISLAMIC_UMALQURA } catch (_: Exception) { }
                set(IslamicCalendar.YEAR, viewYear)
                set(IslamicCalendar.MONTH, viewMonth)
                set(IslamicCalendar.DAY_OF_MONTH, 1)
            }
            val daysInMonth = firstDay.getActualMaximum(IslamicCalendar.DAY_OF_MONTH)
            val dow = firstDay.get(IslamicCalendar.DAY_OF_WEEK)
            val startCol = if (dow == Calendar.SATURDAY) 0 else dow

            var d = 1
            for (r in 0 until 6) {
                if (d > daysInMonth) break
                val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(4), 0, dp(4)) }
                for (c in 0 until 7) {
                    val cell = TextView(this).apply {
                        gravity = Gravity.CENTER; textSize = 13f; setPadding(0, dp(6), 0, dp(6))
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    }
                    if ((r == 0 && c < startCol) || d > daysInMonth) {
                        cell.text = ""
                    } else {
                        cell.text = d.toString()
                        val isToday = (viewYear == todayY && viewMonth == todayM && d == todayD)
                        if (isToday) {
                            cell.background = gradientBg("#059669", "#10B981", 10)
                            cell.setTextColor(Color.WHITE)
                            cell.setTypeface(null, Typeface.BOLD)
                        } else {
                            cell.setTextColor(textPrimary())
                        }
                        d++
                    }
                    row.addView(cell)
                }
                gridContainer.addView(row)
            }
            val (ramDays, ramCurDay) = PrayerCalculator.getRamadanCountdown(store.hijriOffsetDays)
            footerTv.text = if (ramCurDay > 0) (if (ar) "🌙 اليوم $ramCurDay من شهر رمضان المبارك" else "🌙 Day $ramCurDay of Ramadan")
            else (if (ar) "🌙 باقي $ramDays يومًا على شهر رمضان المبارك • اليوم: ${PrayerCalculator.formatHijriDate(ar, store.hijriOffsetDays)}" else "🌙 $ramDays days until Ramadan")
        }

        btnMinus1.setOnClickListener { store.hijriOffsetDays = (store.hijriOffsetDays - 1).coerceIn(-2, 2); renderMonth() }
        btnReset0.setOnClickListener { store.hijriOffsetDays = 0; renderMonth() }
        btnPlus1.setOnClickListener { store.hijriOffsetDays = (store.hijriOffsetDays + 1).coerceIn(-2, 2); renderMonth() }
        prevBtn.setOnClickListener {
            viewMonth--
            if (viewMonth < 0) { viewMonth = 11; viewYear-- }
            renderMonth()
        }
        nextBtn.setOnClickListener {
            viewMonth++
            if (viewMonth > 11) { viewMonth = 0; viewYear++ }
            renderMonth()
        }
        renderMonth()
        box.addView(navRow); box.addView(gridContainer); box.addView(footerTv); box.addView(adjRow)

        AlertDialog.Builder(this)
            .setTitle(if (ar) "🗓️ التقويم الهجري (أم القرى)" else "🗓️ Hijri Calendar (Umm Al-Qura)")
            .setView(box)
            .setPositiveButton(if (ar) "إغلاق" else "Close", null)
            .show()
    }

    private fun speakTasbeeh(text: String) {
        try {
            if (tasbeehTts == null) {
                tasbeehTts = TextToSpeech(this) { status ->
                    if (status == TextToSpeech.SUCCESS) {
                        val loc = if (store.isArabic) Locale("ar", "EG") else Locale.US
                        val res = tasbeehTts?.setLanguage(loc)
                        if (store.isArabic && (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED)) {
                            tasbeehTts?.setLanguage(Locale("ar"))
                        }
                        tasbeehTts?.setSpeechRate(0.90f)
                        tasbeehTts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "tasbeeh_tts")
                    }
                }
            } else {
                tasbeehTts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "tasbeeh_tts")
            }
        } catch (_: Exception) { }
    }

    // --- Tab 1: Authentic King Fahd Madinah Mushaf (مصحف المدينة المنورة — 604 صفحة) ---
    private fun buildQuranTab(): View {
        val ar = store.isArabic
        val scroll = ScrollView(this)
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), dp(12), dp(12), dp(24)) }

        val curPage = store.lastMushafPage.coerceIn(1, 604)
        val surah = QuranData.getSurahForPage(curPage)
        val juz = QuranData.getJuzForPage(curPage)

        // 1. Mushaf Header Bar (Surah Index + Juz Jump + Page Jump + Night Mode)
        val barCard = makeCard(if (ar) "📖 مصحف المدينة المنورة الأصلي" else "📖 Al-Mushaf Al-Madani")
        barCard.addView(TextView(this).apply {
            text = if (ar) "سورة ${surah.nameAr}  •  الجزء $juz  •  صفحة $curPage / 604"
            else "Surah ${surah.nameEn}  •  Juz $juz  •  Page $curPage / 604"
            textSize = 14f; setTypeface(null, Typeface.BOLD); setTextColor(accentCol()); gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(8))
        })

        val toolsRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        fun addTool(lbl: String, onClick: () -> Unit) {
            val b = Button(this).apply {
                text = lbl; isAllCaps = false; textSize = 11.5f; setTypeface(null, Typeface.BOLD)
                background = gradientBg(btnNeutralBg(), btnNeutralBg(), 10)
                setTextColor(Color.parseColor(btnNeutralFg()))
                layoutParams = LinearLayout.LayoutParams(0, dp(38), 1f).apply { marginStart = dp(3); marginEnd = dp(3) }
                setOnClickListener { onClick() }
            }
            toolsRow.addView(b)
        }

        addTool(if (ar) "📚 السور" else "📚 Surahs") {
            val dlgCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(14), dp(12), dp(14), dp(12)) }
            val searchIn = EditText(this).apply { hint = if (ar) "ابحث باسم السورة..." else "Search Surah..." }
            val lv = ListView(this).apply { layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(380)) }
            dlgCol.addView(searchIn); dlgCol.addView(lv)
            val dlg = AlertDialog.Builder(this).setTitle(if (ar) "فهرس السور (114 سورة)" else "Surah Index (114)").setView(dlgCol).setNegativeButton(s("cancel"), null).create()
            fun fill(q: String) {
                val list = if (q.isBlank()) QuranData.surahs else QuranData.surahs.filter { it.nameAr.contains(q) || it.nameEn.contains(q, true) || it.number.toString() == q }
                lv.adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, list.map {
                    if (ar) "${it.number}. سورة ${it.nameAr}  (ص ${it.startPage} • ${it.ayahs} آية)" else "${it.number}. ${it.nameEn} (p.${it.startPage})"
                })
                lv.setOnItemClickListener { _, _, pos, _ ->
                    store.lastMushafPage = list[pos].startPage
                    dlg.dismiss()
                    renderTab(1)
                }
            }
            fill("")
            searchIn.addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
                override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) { fill(s?.toString() ?: "") }
                override fun afterTextChanged(s: Editable?) {}
            })
            dlg.show()
        }

        addTool(if (ar) "📑 الأجزاء" else "📑 Juz") {
            val items = (1..30).map { if (ar) "الجزء $it  (صفحة ${QuranData.juzStartPages[it - 1]})" else "Juz $it (p.${QuranData.juzStartPages[it - 1]})" }.toTypedArray()
            AlertDialog.Builder(this).setTitle(if (ar) "اختر الجزء" else "Select Juz").setItems(items) { _, which ->
                store.lastMushafPage = QuranData.juzStartPages[which]
                renderTab(1)
            }.show()
        }

        addTool(if (ar) "🔢 صفحة" else "🔢 Page") {
            val pin = EditText(this).apply { setText(curPage.toString()); inputType = InputType.TYPE_CLASS_NUMBER }
            AlertDialog.Builder(this).setTitle(if (ar) "انتقال إلى صفحة (1 - 604)" else "Go to Page (1 - 604)").setView(pin)
                .setPositiveButton(s("save")) { _, _ ->
                    val p = (pin.text.toString().toIntOrNull() ?: curPage).coerceIn(1, 604)
                    store.lastMushafPage = p
                    renderTab(1)
                }.setNegativeButton(s("cancel"), null).show()
        }

        addTool(if (store.mushafNightMode) (if (ar) "☀️ نهار" else "☀️ Day") else (if (ar) "🌙 ليل" else "🌙 Night")) {
            store.mushafNightMode = !store.mushafNightMode
            renderTab(1)
        }
        barCard.addView(toolsRow)
        barCard.addView(makeBtn(if (ar) "⛶ فتح المصحف بوضع ملء الشاشة" else "⛶ Open Fullscreen Reader", "#0284C7", "#0EA5E9") {
            openMushafFullscreen()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(40)).apply { topMargin = dp(8) }
            textSize = 13f
        })
        col.addView(barCard)

        // 1B. Full Offline Mushaf Downloader Card (0% -> 100% Resumable!)
        val cachedNow = QuranData.countCachedPages(this)
        val dlCard = makeCard()
        if (cachedNow >= 604) {
            dlCard.addView(TextView(this).apply {
                text = if (ar) "✅ المصحف الشريف محمّل بالكامل (604/604) ويعمل أوفلاين بدون إنترنت!"
                else "✅ Full Madinah Mushaf downloaded (604/604) — Ready 100% Offline!"
                textSize = 13f; setTypeface(null, Typeface.BOLD); setTextColor(Color.parseColor("#10B981")); gravity = Gravity.CENTER
            })
        } else {
            val initPct = (cachedNow * 100) / 604
            val dlStatusTv = TextView(this).apply {
                text = if (ar) "📥 تحميل المصحف للعمل بدون نت: $cachedNow / 604 صفحة ($initPct%)"
                else "📥 Offline Mushaf Download: $cachedNow / 604 pages ($initPct%)"
                textSize = 13f; setTypeface(null, Typeface.BOLD); setTextColor(textPrimary())
            }
            val dlBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
                max = 100
                progress = initPct
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(12)).apply {
                    topMargin = dp(8); bottomMargin = dp(8)
                }
            }
            lateinit var dlBtn: Button
            dlBtn = makeBtn(
                if (mushafDownloading) (if (ar) "⏹️ إيقاف التحميل مؤقتاً" else "⏹️ Pause Download")
                else if (cachedNow > 0) (if (ar) "⬇️ استكمال تحميل المصحف كاملاً ($initPct%)" else "⬇️ Resume Full Mushaf Download ($initPct%)")
                else (if (ar) "⬇️ تحميل المصحف كاملاً مرة واحدة (604 صفحة)" else "⬇️ Download Full Mushaf Once (604 Pages)"),
                if (mushafDownloading) "#D97706" else "#059669",
                if (mushafDownloading) "#F59E0B" else "#10B981"
            ) {
                if (mushafDownloading) {
                    mushafDownloadCancelled = true
                    mushafDownloading = false
                    dlBtn.text = if (ar) "⬇️ استكمال تحميل المصحف كاملاً" else "⬇️ Resume Full Mushaf Download"
                    Toast.makeText(this, if (ar) "تم إيقاف التحميل مؤقتاً — يمكنك الاستكمال لاحقاً!" else "Download paused — you can resume anytime!", Toast.LENGTH_SHORT).show()
                } else {
                    mushafDownloading = true
                    mushafDownloadCancelled = false
                    dlBtn.text = if (ar) "⏹️ إيقاف التحميل مؤقتاً" else "⏹️ Pause Download"
                    dlBtn.background = gradientBg("#D97706", "#F59E0B", 12)
                    Thread {
                        val completed = QuranData.downloadAllPages(
                            context = this,
                            isCancelled = { mushafDownloadCancelled },
                            onProgress = { done, total ->
                                val pct = (done * 100) / total
                                uiHandler.post {
                                    dlBar.progress = pct
                                    dlStatusTv.text = if (ar) "📥 جاري التحميل: $done / $total صفحة ($pct%)" else "📥 Downloading: $done / $total pages ($pct%)"
                                }
                            }
                        )
                        mushafDownloading = false
                        uiHandler.post {
                            if (completed) {
                                Toast.makeText(this, if (ar) "ما شاء الله! اكتمل تحميل المصحف كاملاً (100%) ويعمل الآن بدون إنترنت!" else "Full Mushaf downloaded (100%) — Now works offline!", Toast.LENGTH_LONG).show()
                                if (currentTab == 1) renderTab(1)
                            } else if (!mushafDownloadCancelled) {
                                dlBtn.text = if (ar) "⬇️ استكمال تحميل المصحف كاملاً" else "⬇️ Resume Download"
                                dlBtn.background = gradientBg("#059669", "#10B981", 12)
                            }
                        }
                    }.start()
                }
            }
            dlCard.addView(dlStatusTv)
            dlCard.addView(dlBar)
            dlCard.addView(dlBtn)
        }
        col.addView(dlCard)

        // 2. Authentic Madinah Mushaf Page Viewer Card (Offline Cached!)
        val pageCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            background = gradientBg(
                if (store.mushafNightMode) "#101622" else "#FCF8EC",
                if (store.mushafNightMode) "#0B101A" else "#F7EED7",
                18
            ).apply { setStroke(dp(1), Color.parseColor("#B48A3E")) }
            setPadding(dp(8), dp(10), dp(8), dp(10))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(12) }
        }
        val statusTv = TextView(this).apply {
            text = if (ar) "جاري تحميل صفحة $curPage من مصحف المدينة..." else "Loading Madinah Mushaf page $curPage..."
            textSize = 13f; setTextColor(if (store.mushafNightMode) Color.parseColor("#CBD5E1") else Color.parseColor("#475569"))
            gravity = Gravity.CENTER; setPadding(dp(8), dp(20), dp(8), dp(20))
        }
        val pageImg = ImageView(this).apply {
            adjustViewBounds = true
            scaleType = ImageView.ScaleType.FIT_CENTER
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            visibility = View.GONE
            if (store.mushafNightMode) {
                val inv = ColorMatrix(floatArrayOf(
                    -1f, 0f, 0f, 0f, 255f,
                    0f, -1f, 0f, 0f, 255f,
                    0f, 0f, -1f, 0f, 255f,
                    0f, 0f, 0f, 1f, 0f
                ))
                colorFilter = ColorMatrixColorFilter(inv)
            }
        }
        pageImg.setOnClickListener { openMushafFullscreen() }
        pageCard.addView(statusTv)
        pageCard.addView(pageImg)
        col.addView(pageCard)

        fun applyMushafResult(res: com.muslimtimekeeper.app.core.MushafPageResult) {
            if (res.bitmap != null) {
                pageImg.setImageBitmap(res.bitmap)
                pageImg.visibility = View.VISIBLE
                statusTv.visibility = View.GONE
            } else if (!res.fallbackText.isNullOrEmpty()) {
                statusTv.text = res.fallbackText
                statusTv.textSize = 20f
                statusTv.setLineSpacing(dp(10).toFloat(), 1.15f)
                statusTv.setTextColor(if (store.mushafNightMode) Color.parseColor("#F8FAFC") else Color.parseColor("#1E293B"))
                statusTv.gravity = Gravity.CENTER
                statusTv.setPadding(dp(12), dp(14), dp(12), dp(14))
            } else {
                statusTv.text = if (ar) "تعذّر تحميل الصفحة — تأكد من اتصال الإنترنت لأول مرة (يتم حفظ كل صفحة تلقائياً للقراءة بدون إنترنت لاحقاً)."
                else "Could not load page — check internet connection for first-time download (pages are cached offline automatically)."
            }
        }

        val targetPage = curPage
        val instant = QuranData.getCachedPageInstant(this, targetPage)
        if (instant != null) {
            applyMushafResult(instant)
        } else {
            Thread {
                val res = QuranData.loadMushafPage(this, targetPage)
                uiHandler.post {
                    if (store.lastMushafPage == targetPage) applyMushafResult(res)
                }
            }.start()
        }

        // 3. Previous / Next Page Navigation Row
        val navRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val btnPrev = Button(this).apply {
            text = if (ar) "◀ الصفحة السابقة" else "◀ Prev Page"
            isAllCaps = false; textSize = 13.5f; setTypeface(null, Typeface.BOLD)
            background = gradientBg(btnNeutralBg(), btnNeutralBg(), 12); setTextColor(Color.parseColor(btnNeutralFg()))
            layoutParams = LinearLayout.LayoutParams(0, dp(44), 1f).apply { marginEnd = dp(6) }
            setOnClickListener { if (curPage > 1) { store.lastMushafPage = curPage - 1; renderTab(1) } }
        }
        val btnNext = Button(this).apply {
            text = if (ar) "الصفحة التالية ▶" else "Next Page ▶"
            isAllCaps = false; textSize = 13.5f; setTypeface(null, Typeface.BOLD)
            background = gradientBg("#059669", "#10B981", 12); setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0, dp(44), 1f).apply { marginStart = dp(6) }
            setOnClickListener { if (curPage < 604) { store.lastMushafPage = curPage + 1; renderTab(1) } }
        }
        navRow.addView(btnPrev); navRow.addView(btnNext)
        col.addView(navRow)

        scroll.addView(col)
        return scroll
    }

    private fun openMushafFullscreen() {
        val ar = store.isArabic
        val dlg = Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        dlg.window?.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN or WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val root = FrameLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        }
        val fsStatus = TextView(this).apply {
            textSize = 14f; gravity = Gravity.CENTER
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        }
        val fsImg = ImageView(this).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            adjustViewBounds = true
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        }

        // Top overlay bar (Surah/Page title + Night Mode + Exit)
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.parseColor("#CC0F172A"))
            setPadding(dp(10), dp(10), dp(10), dp(10))
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP)
        }
        val titleTv = TextView(this).apply {
            textSize = 13.5f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val btnNight = Button(this).apply {
            isAllCaps = false; textSize = 12f; setTextColor(Color.WHITE)
            background = gradientBg("#334155", "#475569", 10)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(36)).apply { marginEnd = dp(6) }
        }
        val btnExit = Button(this).apply {
            text = if (ar) "✕ خروج" else "✕ Exit"
            isAllCaps = false; textSize = 12f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE)
            background = gradientBg("#DC2626", "#EF4444", 10)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(36))
            setOnClickListener { dlg.dismiss() }
        }
        topBar.addView(titleTv); topBar.addView(btnNight); topBar.addView(btnExit)

        // Bottom overlay bar (Prev / Next)
        val botBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#CC0F172A"))
            setPadding(dp(12), dp(8), dp(12), dp(10))
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM)
        }
        val btnPrev = Button(this).apply {
            text = if (ar) "◀ السابقة" else "◀ Prev"
            isAllCaps = false; textSize = 13f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE)
            background = gradientBg("#334155", "#475569", 10)
            layoutParams = LinearLayout.LayoutParams(0, dp(40), 1f).apply { marginEnd = dp(8) }
        }
        val btnNext = Button(this).apply {
            text = if (ar) "التالية ▶" else "Next ▶"
            isAllCaps = false; textSize = 13f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE)
            background = gradientBg("#059669", "#10B981", 10)
            layoutParams = LinearLayout.LayoutParams(0, dp(40), 1f).apply { marginStart = dp(8) }
        }
        botBar.addView(btnPrev); botBar.addView(btnNext)

        fun applyTheme() {
            val nm = store.mushafNightMode
            root.setBackgroundColor(if (nm) Color.parseColor("#0B101A") else Color.parseColor("#FCF8EC"))
            fsStatus.setTextColor(if (nm) Color.parseColor("#CBD5E1") else Color.parseColor("#475569"))
            btnNight.text = if (nm) (if (ar) "☀️ نهاري" else "☀️ Day") else (if (ar) "🌙 ليلي" else "🌙 Night")
            if (nm) {
                val inv = ColorMatrix(floatArrayOf(
                    -1f, 0f, 0f, 0f, 255f,
                    0f, -1f, 0f, 0f, 255f,
                    0f, 0f, -1f, 0f, 255f,
                    0f, 0f, 0f, 1f, 0f
                ))
                fsImg.colorFilter = ColorMatrixColorFilter(inv)
            } else {
                fsImg.colorFilter = null
            }
        }

        fun loadFsPage(p: Int) {
            val target = p.coerceIn(1, 604)
            store.lastMushafPage = target
            val surah = QuranData.getSurahForPage(target)
            val juz = QuranData.getJuzForPage(target)
            titleTv.text = if (ar) "سورة ${surah.nameAr} • ج $juz • ص $target/604" else "${surah.nameEn} • J$juz • $target/604"
            val instant = QuranData.getCachedPageInstant(this, target)
            if (instant?.bitmap != null) {
                fsImg.setImageBitmap(instant.bitmap)
                fsImg.visibility = View.VISIBLE
                fsStatus.visibility = View.GONE
            } else {
                fsImg.visibility = View.GONE
                fsStatus.visibility = View.VISIBLE
                fsStatus.text = if (ar) "⏳ جاري تحميل صفحة $target..." else "⏳ Loading page $target..."
                Thread {
                    val res = QuranData.loadMushafPage(this, target)
                    uiHandler.post {
                        if (store.lastMushafPage == target) {
                            if (res.bitmap != null) {
                                fsImg.setImageBitmap(res.bitmap)
                                fsImg.visibility = View.VISIBLE
                                fsStatus.visibility = View.GONE
                            } else {
                                fsStatus.text = if (ar) "⚠️ تعذّر تحميل الصفحة — تأكد من الإنترنت" else "⚠️ Could not load page"
                            }
                        }
                    }
                }.start()
            }
        }

        btnNight.setOnClickListener {
            store.mushafNightMode = !store.mushafNightMode
            applyTheme()
        }
        btnPrev.setOnClickListener { if (store.lastMushafPage > 1) loadFsPage(store.lastMushafPage - 1) }
        btnNext.setOnClickListener { if (store.lastMushafPage < 604) loadFsPage(store.lastMushafPage + 1) }

        var controlsVisible = true
        var downX = 0f
        var downY = 0f
        fsImg.setOnTouchListener { _, ev ->
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> { downX = ev.x; downY = ev.y; true }
                MotionEvent.ACTION_UP -> {
                    val dx = ev.x - downX
                    val dy = ev.y - downY
                    if (kotlin.math.abs(dx) > 90f && kotlin.math.abs(dx) > kotlin.math.abs(dy)) {
                        if (dx > 0) {
                            if (store.lastMushafPage < 604) loadFsPage(store.lastMushafPage + 1)
                        } else {
                            if (store.lastMushafPage > 1) loadFsPage(store.lastMushafPage - 1)
                        }
                    } else if (kotlin.math.abs(dx) < 25f && kotlin.math.abs(dy) < 25f) {
                        controlsVisible = !controlsVisible
                        val vis = if (controlsVisible) View.VISIBLE else View.GONE
                        topBar.visibility = vis
                        botBar.visibility = vis
                    }
                    true
                }
                else -> false
            }
        }

        root.addView(fsStatus)
        root.addView(fsImg)
        root.addView(topBar)
        root.addView(botBar)
        dlg.setContentView(root)
        dlg.setOnDismissListener { if (currentTab == 1) renderTab(1) }

        applyTheme()
        loadFsPage(store.lastMushafPage)
        dlg.show()
    }

    // --- Tab 2: Modern Visual Adhkar Grid + Spacious Full-Size Reader (with Original BeadTasbeehView!) ---
    private fun buildTasbeehTab(): View {
        val ar = store.isArabic
        val scroll = ScrollView(this)
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), dp(12), dp(12), dp(24)) }

        data class CatMeta(val idx: Int, val icon: String, val arTitle: String, val enTitle: String, val count: Int, val bgLight: String, val bgDark: String)
        val categories = listOf(
            CatMeta(1, "☀️", "أذكار الصباح", "Morning", AdhkarData.morningAdhkar.size, "#FEF9C3", "#3B3112"),
            CatMeta(2, "🌙", "أذكار المساء", "Evening", AdhkarData.eveningAdhkar.size, "#E0E7FF", "#1E224A"),
            CatMeta(3, "🛏️", "أذكار النوم", "Sleep", AdhkarData.sleepAdhkar.size, "#F3E8FF", "#2D1B4E"),
            CatMeta(6, "🕌", "أذكار بعد الصلاة", "Post-Prayer", AdhkarData.postPrayerAdhkarTasbeeh.size, "#D1FAE5", "#10382C"),
            CatMeta(4, "🌅", "الاستيقاظ", "Waking Up", AdhkarData.wakingAdhkar.size, "#FFEDD5", "#3E2414"),
            CatMeta(0, "📿", "تسبيح يومي", "Daily Tasbeeh", AdhkarData.tasbeehLibrary.size, "#E0F2FE", "#102E44"),
            CatMeta(5, "🛡️", "حصن المسلم", "Hisn Al-Muslim", AdhkarData.hisnSimpleAdhkar.size, "#DCFCE7", "#123824"),
            CatMeta(7, "💚", "ورد الصلاة على النبي", "Salawat (100x)", AdhkarData.salawatWird.size, "#FCE7F3", "#3B122B")
        )

        if (adhkarMenuOpen) {
            // === SCREEN A: Visual Category Grid Menu (Inspired by Reference Screenshot!) ===
            val heroCard = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = gradientBg("#0284C7", "#0369A1", 20)
                setPadding(dp(16), dp(16), dp(16), dp(16))
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(12) }
            }
            heroCard.addView(TextView(this).apply {
                text = if (ar) "📿 قائمة الأذكار ووردك اليومي" else "📿 Adhkar Library & Daily Wird"
                textSize = 18f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE); gravity = Gravity.CENTER
            })
            heroCard.addView(TextView(this).apply {
                text = if (ar) "🗓️ ${PrayerCalculator.formatHijriDate(true, store.hijriOffsetDays)}  •  إجمالي تسبيحاتك: ${store.totalTasbeehCount}"
                else "🗓️ ${PrayerCalculator.formatHijriDate(false, store.hijriOffsetDays)} • Total Tasbeeh: ${store.totalTasbeehCount}"
                textSize = 12.5f; setTextColor(Color.parseColor("#E0F2FE")); gravity = Gravity.CENTER; setPadding(0, dp(6), 0, dp(4))
            })
            heroCard.addView(TextView(this).apply {
                text = if (ar) "اختر قسم الأذكار للبدء بالقراءة بخط كبير وواضح مع السبحة" else "Choose an Adhkar category to start reading with beads"
                textSize = 12f; setTextColor(Color.parseColor("#BAE6FD")); gravity = Gravity.CENTER
            })
            heroCard.addView(makeBtn(if (ar) "🤖 اسأل مسلم AI عن أي دليل أو حديث" else "🤖 Ask Muslim AI about any Hadith", "#059669", "#10B981") {
                openMuslimAiDialog()
            }.apply { layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(38)).apply { topMargin = dp(8) }; textSize = 12.5f })
            col.addView(heroCard)

            // 3-column visual category cards grid
            for (rStart in categories.indices step 3) {
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) }
                }
                for (c in 0 until 3) {
                    val pos = rStart + c
                    if (pos < categories.size) {
                        val meta = categories[pos]
                        val tile = LinearLayout(this).apply {
                            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
                            val tileBg = if (store.isDarkMode) meta.bgDark else meta.bgLight
                            background = gradientBg(tileBg, tileBg, 18).apply {
                                setStroke(dp(1), Color.parseColor(if (store.isDarkMode) "#334155" else "#CBD5E1"))
                            }
                            setPadding(dp(8), dp(16), dp(8), dp(14))
                            layoutParams = LinearLayout.LayoutParams(0, dp(122), 1f).apply { marginStart = dp(4); marginEnd = dp(4) }
                            setOnClickListener {
                                adhkarCategory = meta.idx
                                adhkarCatIdx = 0
                                tasbeehSessionCount = 0
                                adhkarMenuOpen = false
                                renderTab(2)
                            }
                        }
                        tile.addView(TextView(this).apply { text = meta.icon; textSize = 32f; gravity = Gravity.CENTER })
                        tile.addView(TextView(this).apply {
                            text = if (ar) meta.arTitle else meta.enTitle
                            textSize = 12.5f; setTypeface(null, Typeface.BOLD); setTextColor(textPrimary()); gravity = Gravity.CENTER
                            setPadding(0, dp(8), 0, dp(2))
                        })
                        tile.addView(TextView(this).apply {
                            text = if (ar) "${meta.count} ذكر" else "${meta.count}"
                            textSize = 10.5f; setTextColor(textMuted()); gravity = Gravity.CENTER
                        })
                        row.addView(tile)
                    } else {
                        row.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(0, dp(10), 1f).apply { marginStart = dp(4); marginEnd = dp(4) } })
                    }
                }
                col.addView(row)
            }
            scroll.addView(col)
            return scroll
        }

        // === SCREEN B: Full-Size Spacious Adhkar Reader (with Original Falling-Bead Tasbeeh!) ===
        val curMeta = categories.firstOrNull { it.idx == adhkarCategory } ?: categories.first()
        val list = when (adhkarCategory) {
            1 -> AdhkarData.morningAdhkar
            2 -> AdhkarData.eveningAdhkar
            3 -> AdhkarData.sleepAdhkar
            4 -> AdhkarData.wakingAdhkar
            5 -> AdhkarData.hisnSimpleAdhkar
            6 -> AdhkarData.postPrayerAdhkarTasbeeh
            7 -> AdhkarData.salawatWird
            else -> AdhkarData.tasbeehLibrary
        }
        val selIdx = if (adhkarCategory == 0) store.selectedTasbeehIndex.coerceIn(0, list.lastIndex) else adhkarCatIdx.coerceIn(0, list.lastIndex)
        val item = list[selIdx]

        // 1. Reader Top Header Bar (Back to Grid + Category Name + Font T+/T- + Index)
        val topBarCard = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            background = gradientBg("#0284C7", "#0369A1", 16)
            setPadding(dp(10), dp(10), dp(10), dp(10))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) }
        }
        topBarCard.addView(Button(this).apply {
            text = if (ar) "◀ القائمة" else "◀ Menu"
            isAllCaps = false; textSize = 12f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE)
            background = gradientBg("#0369A1", "#075985", 10)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(34)).apply { marginEnd = dp(6) }
            setOnClickListener { adhkarMenuOpen = true; renderTab(2) }
        })
        topBarCard.addView(TextView(this).apply {
            text = "${curMeta.icon} " + (if (ar) curMeta.arTitle else curMeta.enTitle)
            textSize = 15f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE); gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        topBarCard.addView(Button(this).apply {
            text = "T+"; isAllCaps = false; textSize = 12f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE)
            background = gradientBg("#0369A1", "#075985", 10)
            layoutParams = LinearLayout.LayoutParams(dp(38), dp(34)).apply { marginEnd = dp(4) }
            setOnClickListener { adhkarFontSp = (adhkarFontSp + 2f).coerceAtMost(32f); renderTab(2) }
        })
        topBarCard.addView(Button(this).apply {
            text = "T-"; isAllCaps = false; textSize = 12f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE)
            background = gradientBg("#0369A1", "#075985", 10)
            layoutParams = LinearLayout.LayoutParams(dp(38), dp(34)).apply { marginEnd = dp(4) }
            setOnClickListener { adhkarFontSp = (adhkarFontSp - 2f).coerceAtLeast(16f); renderTab(2) }
        })
        topBarCard.addView(Button(this).apply {
            text = "📖"; isAllCaps = false; textSize = 13f; setTextColor(Color.WHITE)
            background = gradientBg("#0369A1", "#075985", 10)
            layoutParams = LinearLayout.LayoutParams(dp(38), dp(34))
            setOnClickListener {
                val titles = list.map { if (ar) "${it.titleAr} (${it.target})" else "${it.titleEn} (${it.target})" }.toTypedArray()
                AlertDialog.Builder(this@MainActivity)
                    .setTitle(if (ar) curMeta.arTitle else curMeta.enTitle)
                    .setItems(titles) { _, which ->
                        if (adhkarCategory == 0) store.selectedTasbeehIndex = which else adhkarCatIdx = which
                        tasbeehSessionCount = 0
                        renderTab(2)
                    }.setNegativeButton(s("cancel"), null).show()
            }
        })
        col.addView(topBarCard)

        // 2. LARGE Spacious Reading Card (like the right phone in the screenshot!)
        val readCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val cBg = if (store.isDarkMode) "#111C30" else "#FFFDF7"
            background = gradientBg(cBg, cBg, 20).apply {
                setStroke(dp(1), Color.parseColor(if (store.isDarkMode) "#334155" else "#E2E8F0"))
            }
            setPadding(dp(18), dp(22), dp(18), dp(18))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) }
        }
        readCard.addView(TextView(this).apply {
            text = if (ar) item.textAr else item.textEn
            textSize = adhkarFontSp
            setTypeface(null, Typeface.BOLD)
            setTextColor(if (store.isDarkMode) Color.parseColor("#F8FAFC") else Color.parseColor("#0F172A"))
            gravity = Gravity.CENTER
            setLineSpacing(dp(8).toFloat(), 1.25f)
            setPadding(0, dp(6), 0, dp(14))
        })

        // Evidence / Fadl box (toggled by "إظهار الدليل")
        val fadlTv = TextView(this).apply {
            text = "✨ " + (if (ar) item.fadlAr else item.fadlEn)
            textSize = 13f; setTextColor(if (store.isDarkMode) Color.parseColor("#A7F3D0") else Color.parseColor("#047857"))
            gravity = Gravity.CENTER
            background = gradientBg(if (store.isDarkMode) "#1E293B" else "#ECFDF5", if (store.isDarkMode) "#1E293B" else "#ECFDF5", 12)
            setPadding(dp(12), dp(8), dp(12), dp(8))
            visibility = if (showFadlInTasbeeh) View.VISIBLE else View.GONE
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(12) }
        }
        readCard.addView(fadlTv)

        // Action Bar right below text (Show Dalil + Listen + Previous + Next)
        val actStrip = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        fun addAct(lbl: String, onClick: () -> Unit) {
            actStrip.addView(Button(this).apply {
                text = lbl; isAllCaps = false; textSize = 11.5f; setTypeface(null, Typeface.BOLD)
                background = gradientBg(btnNeutralBg(), btnNeutralBg(), 10); setTextColor(Color.parseColor(btnNeutralFg()))
                layoutParams = LinearLayout.LayoutParams(0, dp(36), 1f).apply { marginStart = dp(3); marginEnd = dp(3) }
                setOnClickListener { onClick() }
            })
        }
        addAct(if (ar) "ℹ️ الدليل" else "ℹ️ Dalil") {
            showFadlInTasbeeh = !showFadlInTasbeeh
            fadlTv.visibility = if (showFadlInTasbeeh) View.VISIBLE else View.GONE
        }
        addAct(if (ar) "🔊 استماع" else "🔊 Listen") {
            speakTasbeeh(if (ar) item.textAr else item.textEn)
        }
        addAct(if (ar) "↩️ السابق" else "↩️ Prev") {
            val prev = if (selIdx > 0) selIdx - 1 else list.lastIndex
            if (adhkarCategory == 0) store.selectedTasbeehIndex = prev else adhkarCatIdx = prev
            tasbeehSessionCount = 0
            renderTab(2)
        }
        addAct(if (ar) "التالي ◀" else "Next ▶") {
            val nxt = (selIdx + 1) % list.size
            if (adhkarCategory == 0) store.selectedTasbeehIndex = nxt else adhkarCatIdx = nxt
            tasbeehSessionCount = 0
            renderTab(2)
        }
        readCard.addView(actStrip)
        col.addView(readCard)

        // 3. Stats Row (Total Adhkar X/N & Repetitions Count) + ORIGINAL Falling-Bead Tasbeeh!
        val beadCard = makeCard()
        val statsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), 0, dp(4), dp(6))
        }
        val totalAdhkarTv = TextView(this).apply {
            text = if (ar) "إجمالي الأذكار: ${selIdx + 1} / ${list.size}" else "Adhkar: ${selIdx + 1} / ${list.size}"
            textSize = 13f; setTypeface(null, Typeface.BOLD); setTextColor(accentCol())
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val countTv = TextView(this).apply {
            text = if (ar) "التكرار: $tasbeehSessionCount / ${item.target}" else "Count: $tasbeehSessionCount / ${item.target}"
            textSize = 14f; setTypeface(null, Typeface.BOLD); setTextColor(Color.parseColor("#10B981"))
        }
        statsRow.addView(totalAdhkarTv); statsRow.addView(countTv)
        beadCard.addView(statsRow)

        // Keep ORIGINAL Falling-Bead Tasbeeh View!
        val beadView = BeadTasbeehView(this).apply {
            beadTheme = store.selectedBeadTheme
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(168))
            onBeadTapped = {
                tasbeehSessionCount++
                store.totalTasbeehCount = store.totalTasbeehCount + 1
                countTv.text = if (ar) "التكرار: $tasbeehSessionCount / ${item.target}" else "Count: $tasbeehSessionCount / ${item.target}"
                if (tasbeehSessionCount >= item.target) {
                    vibrateDhikr(true)
                    if (adhkarCategory > 0 && selIdx < list.lastIndex) {
                        adhkarCatIdx = selIdx + 1
                        tasbeehSessionCount = 0
                        renderTab(2)
                    } else {
                        if (adhkarCategory == 0) tasbeehSessionCount = 0
                        Toast.makeText(
                            this@MainActivity,
                            if (ar) "ما شاء الله! أتممت الأذكار بنجاح" else "MashaAllah! Completed!",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                } else {
                    vibrateDhikr(false)
                }
            }
        }
        beadCard.addView(beadView)

        // Bead theme pills + Reset counter
        val themeRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(6), 0, 0) }
        val themeLabels = if (ar) listOf("⚪ لؤلؤي", "🔵 سماوي", "🟢 زمردي", "🟡 ذهبي") else listOf("⚪ Pearl", "🔵 Blue", "🟢 Green", "🟡 Gold")
        themeLabels.forEachIndexed { tIdx, lbl ->
            val sel = (store.selectedBeadTheme == tIdx)
            themeRow.addView(Button(this).apply {
                text = lbl; isAllCaps = false; textSize = 11f
                background = if (sel) gradientBg("#0284C7", "#0369A1", 10) else gradientBg(btnNeutralBg(), btnNeutralBg(), 10)
                setTextColor(if (sel) Color.WHITE else Color.parseColor(btnNeutralFg()))
                layoutParams = LinearLayout.LayoutParams(0, dp(32), 1f).apply { marginStart = dp(2); marginEnd = dp(2) }
                setOnClickListener { store.selectedBeadTheme = tIdx; renderTab(2) }
            })
        }
        beadCard.addView(themeRow)
        col.addView(beadCard)

        scroll.addView(col)
        return scroll
    }

    private fun dayLabel(dow: Int, ar: Boolean): String = when (dow) {
        Calendar.SATURDAY -> if (ar) "السبت" else "Sat"
        Calendar.SUNDAY -> if (ar) "الأحد" else "Sun"
        Calendar.MONDAY -> if (ar) "الإثنين" else "Mon"
        Calendar.TUESDAY -> if (ar) "الثلاثاء" else "Tue"
        Calendar.WEDNESDAY -> if (ar) "الأربعاء" else "Wed"
        Calendar.THURSDAY -> if (ar) "الخميس" else "Thu"
        Calendar.FRIDAY -> if (ar) "الجمعة" else "Fri"
        else -> ""
    }

    // --- Tab 3: Day-by-Day Weekly Task Planner (Start->End Time + Done/Missed Checkboxes + Edit) ---
    private fun openScheduleTaskDialog(existing: ScheduleItem?) {
        val ar = store.isArabic
        var startH = existing?.hour ?: 16
        var startM = existing?.minute ?: 0
        var endH = if (existing != null && existing.endHour >= 0) existing.endHour else ((startH + 1) % 24)
        var endM = if (existing != null && existing.endMinute >= 0) existing.endMinute else startM
        val allDays = listOf(
            Calendar.SATURDAY, Calendar.SUNDAY, Calendar.MONDAY, Calendar.TUESDAY,
            Calendar.WEDNESDAY, Calendar.THURSDAY, Calendar.FRIDAY
        )
        val selectedDays = linkedSetOf<Int>()
        if (existing != null && existing.days.isNotEmpty()) {
            selectedDays.addAll(existing.days)
        } else {
            selectedDays.add(selectedScheduleDay)
        }

        val dlgBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(18), dp(12), dp(18), dp(12)) }
        val titleIn = EditText(this).apply {
            hint = if (ar) "اسم المهمة أو الدرس (مثلاً: درس دراسات / ركوب عربية)" else "Task or lesson title"
            if (existing != null) setText(existing.title)
        }
        fun fmtHm(h: Int, m: Int): String {
            val c = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, h); set(Calendar.MINUTE, m) }
            return PrayerCalculator.formatExactTime(c.timeInMillis, ar)
        }

        val timeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(6) }
        }
        val startBtn = Button(this).apply {
            text = (if (ar) "من: " else "From: ") + fmtHm(startH, startM)
            isAllCaps = false; textSize = 12f
            layoutParams = LinearLayout.LayoutParams(0, dp(40), 1f).apply { marginEnd = dp(4) }
            setOnClickListener {
                TimePickerDialog(this@MainActivity, { _, h, m ->
                    startH = h; startM = m
                    text = (if (ar) "من: " else "From: ") + fmtHm(h, m)
                }, startH, startM, false).show()
            }
        }
        val endBtn = Button(this).apply {
            text = (if (ar) "إلى: " else "To: ") + fmtHm(endH, endM)
            isAllCaps = false; textSize = 12f
            layoutParams = LinearLayout.LayoutParams(0, dp(40), 1f).apply { marginStart = dp(4) }
            setOnClickListener {
                TimePickerDialog(this@MainActivity, { _, h, m ->
                    endH = h; endM = m
                    text = (if (ar) "إلى: " else "To: ") + fmtHm(h, m)
                }, endH, endM, false).show()
            }
        }
        // In RTL (Arabic/Urdu): put "إلى" on LEFT and "من" on RIGHT so reading right-to-left is "من ... إلى ..."!
        if (Strings.isRtl(store.appLanguage)) {
            timeRow.addView(endBtn); timeRow.addView(startBtn)
        } else {
            timeRow.addView(startBtn); timeRow.addView(endBtn)
        }

        val daysHeader = TextView(this).apply {
            text = if (ar) "📅 أيام المهمة (متاح حتى كل أيام الأسبوع): ${selectedDays.size} / 7" else "📅 Task Days (up to all 7 days): ${selectedDays.size} / 7"
            textSize = 12.5f; setTypeface(null, Typeface.BOLD); setTextColor(accentCol())
            setPadding(0, dp(10), 0, dp(6))
        }
        fun refreshDayCount() {
            daysHeader.text = if (ar) "📅 أيام المهمة (متاح حتى كل أيام الأسبوع): ${selectedDays.size} / 7" else "📅 Task Days (up to all 7 days): ${selectedDays.size} / 7"
        }
        fun makeDayChip(dow: Int): TextView {
            val isSel = dow in selectedDays
            return TextView(this).apply {
                text = dayLabel(dow, ar); gravity = Gravity.CENTER; textSize = 12f; setTypeface(null, Typeface.BOLD)
                setPadding(dp(6), dp(8), dp(6), dp(8))
                background = if (isSel) gradientBg("#059669", "#10B981", 10) else gradientBg(btnNeutralBg(), btnNeutralBg(), 10)
                setTextColor(if (isSel) Color.WHITE else Color.parseColor(btnNeutralFg()))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = dp(3); marginEnd = dp(3); bottomMargin = dp(6)
                }
                setOnClickListener {
                    if (dow in selectedDays) {
                        selectedDays.remove(dow)
                        background = gradientBg(btnNeutralBg(), btnNeutralBg(), 10)
                        setTextColor(Color.parseColor(btnNeutralFg()))
                    } else {

                        selectedDays.add(dow)
                        background = gradientBg("#059669", "#10B981", 10)
                        setTextColor(Color.WHITE)
                    }
                    refreshDayCount()
                }
            }
        }
        val row1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val row2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        for (i in 0..3) row1.addView(makeDayChip(allDays[i]))
        for (i in 4..6) row2.addView(makeDayChip(allDays[i]))

        val allWeekBtn = Button(this).apply {
            text = if (ar) "✅ تحديد كل أيام الأسبوع (7 أيام)" else "✅ Select All 7 Days"
            isAllCaps = false; textSize = 11.5f
            setOnClickListener {
                selectedDays.clear(); selectedDays.addAll(allDays)
                for (r in listOf(row1, row2)) {
                    for (ci in 0 until r.childCount) {
                        val v = r.getChildAt(ci) as? TextView ?: continue
                        v.background = gradientBg("#059669", "#10B981", 10)
                        v.setTextColor(Color.WHITE)
                    }
                }
                refreshDayCount()
            }
        }
        dlgBox.addView(titleIn); dlgBox.addView(timeRow); dlgBox.addView(daysHeader); dlgBox.addView(row1); dlgBox.addView(row2); dlgBox.addView(allWeekBtn)

        val dlg = AlertDialog.Builder(this)
            .setTitle(if (existing == null) (if (ar) "➕ إضافة مهمة جديدة" else "➕ New Task") else (if (ar) "✏️ تعديل المهمة" else "✏️ Edit Task"))
            .setView(dlgBox)
            .setPositiveButton(s("save"), null)
            .setNegativeButton(s("cancel"), null)
            .create()
        dlg.show()
        dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val t = titleIn.text.toString().trim()
            if (t.isEmpty()) {
                Toast.makeText(this, if (ar) "اكتب اسم المهمة أولاً" else "Enter task title", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            if (selectedDays.isEmpty()) {
                Toast.makeText(this, if (ar) "اختر يومًا واحدًا على الأقل" else "Select at least 1 day", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val orderedDays = allDays.filter { it in selectedDays }
            val items = store.getScheduleItems()
            if (existing == null) {
                items.add(ScheduleItem(System.currentTimeMillis().toString(), t, startH, startM, true, "", orderedDays, endH, endM, "", ""))
            } else {
                val idx = items.indexOfFirst { it.id == existing.id }
                if (idx >= 0) items[idx] = existing.copy(title = t, hour = startH, minute = startM, days = orderedDays, endHour = endH, endMinute = endM)
            }
            store.saveScheduleItems(items)
            dlg.dismiss()
            renderTab(3)
        }
    }

    private fun buildScheduleTab(): View {
        val ar = store.isArabic
        val scroll = ScrollView(this)
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), dp(12), dp(12), dp(24)) }

        val today = store.todayStr()
        val todayDow = Calendar.getInstance().get(Calendar.DAY_OF_WEEK)
        val allDays = listOf(
            Calendar.SATURDAY, Calendar.SUNDAY, Calendar.MONDAY, Calendar.TUESDAY,
            Calendar.WEDNESDAY, Calendar.THURSDAY, Calendar.FRIDAY
        )

        val hdrCard = makeCard(
            if (ar) "📅 مهام يوم ${dayLabel(selectedScheduleDay, true)}" + (if (selectedScheduleDay == todayDow) " (اليوم)" else "")
            else "📅 ${dayLabel(selectedScheduleDay, false)} Tasks" + (if (selectedScheduleDay == todayDow) " (Today)" else "")
        )
        val dayRow1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, 0, 0, dp(4)) }
        val dayRow2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, 0, 0, dp(8)) }
        for (i in allDays.indices) {
            val dow = allDays[i]
            val isSel = (dow == selectedScheduleDay)
            val isToday = (dow == todayDow)
            val chip = TextView(this).apply {
                text = dayLabel(dow, ar) + (if (isToday) " •" else "")
                gravity = Gravity.CENTER; textSize = 12f; setTypeface(null, Typeface.BOLD)
                setPadding(dp(4), dp(8), dp(4), dp(8))
                background = if (isSel) gradientBg("#059669", "#10B981", 10) else gradientBg(btnNeutralBg(), btnNeutralBg(), 10)
                setTextColor(if (isSel) Color.WHITE else Color.parseColor(btnNeutralFg()))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(3); marginEnd = dp(3) }
                setOnClickListener { selectedScheduleDay = dow; renderTab(3) }
            }
            if (i < 4) dayRow1.addView(chip) else dayRow2.addView(chip)
        }
        hdrCard.addView(dayRow1); hdrCard.addView(dayRow2)

        val curLead = store.scheduleReminderMinutes
        hdrCard.addView(TextView(this).apply {
            text = if (ar) "🔔 وقت التذكير (رسالة + هزاز) قبل كل مهمة:" else "🔔 Reminder before tasks (Alert + Vibrate):"
            textSize = 12f; setTypeface(null, Typeface.BOLD); setTextColor(accentCol()); setPadding(0, dp(2), 0, dp(6))
        })
        val remRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) }
        }
        for ((mins, lbl) in listOf(5 to (if (ar) "5 د" else "5m"), 10 to (if (ar) "10 د" else "10m"), 30 to (if (ar) "نصف ساعة" else "30m"), 60 to (if (ar) "ساعة" else "1h"))) {
            val active = (curLead == mins)
            remRow.addView(Button(this).apply {
                text = lbl; isAllCaps = false; textSize = 11.5f; setTypeface(null, Typeface.BOLD)
                background = if (active) gradientBg("#0284C7", "#0EA5E9", 10) else gradientBg(btnNeutralBg(), btnNeutralBg(), 10)
                setTextColor(if (active) Color.WHITE else Color.parseColor(btnNeutralFg()))
                layoutParams = LinearLayout.LayoutParams(0, dp(34), 1f).apply { marginStart = dp(2); marginEnd = dp(2) }
                setOnClickListener { store.scheduleReminderMinutes = mins; vibrateDhikr(false); renderTab(3) }
            })
        }
        hdrCard.addView(remRow)

        hdrCard.addView(makeBtn(
            if (ar) "➕ إضافة مهمة ليوم ${dayLabel(selectedScheduleDay, true)}" else "➕ Add Task for ${dayLabel(selectedScheduleDay, false)}",
            "#059669", "#10B981"
        ) { openScheduleTaskDialog(null) })
        col.addView(hdrCard)

        // 1A. Live Task Progress Bar (0%..100%) + 7-Day Completion Vertical Column Chart!
        val dayItemsForPct = store.getScheduleItems().filter { it.days.isEmpty() || selectedScheduleDay in it.days }
        val pctScopeKey = if (selectedScheduleDay == todayDow) today else "${today}_dow_$selectedScheduleDay"
        val prayerKeys6 = listOf("Fajr", "Dhuhr", "Asr", "Maghrib", "Isha", "Salawat100")
        val donePrayersCount = prayerKeys6.count { store.getPrayerTaskStatus(pctScopeKey, it) == "done" }
        val excusedPrayersCount = prayerKeys6.count { store.getPrayerTaskStatus(pctScopeKey, it) == "excused" }
        val doneCustomCount = dayItemsForPct.count { it.statusDate == today && it.statusState == "done" }
        val excusedCustomCount = dayItemsForPct.count { it.statusDate == today && it.statusState == "excused" }
        val totalDayTasks = maxOf(1, (6 - excusedPrayersCount) + (dayItemsForPct.size - excusedCustomCount))
        val doneDayTasks = donePrayersCount + doneCustomCount
        val dayPct = if (totalDayTasks > 0) (doneDayTasks * 100) / totalDayTasks else 0
        if (selectedScheduleDay == todayDow) {
            store.recordTaskDayPct(today, dayPct)
        }

        val progCard = makeCard(if (ar) "📊 نسبة إنجاز مهام اليوم ($dayPct%)" else "📊 Today's Task Progress ($dayPct%)")
        progCard.addView(TextView(this).apply {
            text = if (ar) "أنجزت $doneDayTasks من $totalDayTasks مهمة ($dayPct%)" else "Completed $doneDayTasks of $totalDayTasks tasks ($dayPct%)"
            textSize = 13f; setTypeface(null, Typeface.BOLD); setTextColor(Color.parseColor("#10B981"))
        })
        progCard.addView(ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100; progress = dayPct
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(14)).apply { topMargin = dp(6); bottomMargin = dp(10) }
        })

        // 7-Day Vertical Column Bar Chart (Yesterday vs Today vs Last 7 Days!)
        progCard.addView(TextView(this).apply {
            text = if (ar) "📈 مقارنة الإنجاز خلال آخر 7 أيام (أمس واليوم):" else "📈 7-Day Completion History (Columns):"
            textSize = 12f; setTypeface(null, Typeface.BOLD); setTextColor(accentCol()); setPadding(0, 0, 0, dp(6))
        })
        val chartRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.BOTTOM
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(104))
        }
        val sdfKey = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val calIter = Calendar.getInstance()
        for (offset in 6 downTo 0) {
            calIter.timeInMillis = System.currentTimeMillis() - offset * 86_400_000L
            val dKey = sdfKey.format(calIter.time)
            val pctVal = if (offset == 0) store.getTaskDayPct(today) else store.getTaskDayPct(dKey)
            val barH = dp(8 + (pctVal * 56) / 100)
            val barCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply { marginStart = dp(2); marginEnd = dp(2) }
            }
            barCol.addView(TextView(this).apply {
                text = "$pctVal%"; textSize = 9.5f; setTypeface(null, Typeface.BOLD)
                setTextColor(if (pctVal == 100) Color.parseColor("#10B981") else textMuted()); gravity = Gravity.CENTER
            })
            barCol.addView(View(this).apply {
                val c1 = when {
                    pctVal >= 100 -> "#059669"
                    pctVal >= 50 -> "#0284C7"
                    pctVal > 0 -> "#D97706"
                    else -> "#334155"
                }
                val c2 = when {
                    pctVal >= 100 -> "#10B981"
                    pctVal >= 50 -> "#38BDF8"
                    pctVal > 0 -> "#F59E0B"
                    else -> "#475569"
                }
                background = gradientBg(c1, c2, 8)
                layoutParams = LinearLayout.LayoutParams(dp(20), barH).apply { topMargin = dp(2); bottomMargin = dp(3) }
            })
            val lblTxt = when (offset) {
                0 -> if (ar) "اليوم" else "Today"
                1 -> if (ar) "أمس" else "Yest"
                else -> dayLabel(calIter.get(Calendar.DAY_OF_WEEK), ar).take(3)
            }
            barCol.addView(TextView(this).apply {
                text = lblTxt; textSize = 9.5f; setTypeface(null, if (offset == 0) Typeface.BOLD else Typeface.NORMAL)
                setTextColor(if (offset == 0) accentCol() else textMuted()); gravity = Gravity.CENTER
            })
            chartRow.addView(barCol)
        }
        progCard.addView(chartRow)
        col.addView(progCard)

        // 1B. Fixed 5 Daily Prayers Card for EVERY day in the schedule (with customizable duration: 15/20/30/45 min)
        val fixedPrayersCard = makeCard(if (ar) "🕌 الصلوات الخمس الثابتة في الجدول" else "🕌 Fixed 5 Daily Prayers")
        val pDurRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) }
        }
        pDurRow.addView(TextView(this).apply {
            text = if (ar) "⏱️ مدة الصلاة:" else "⏱️ Duration:"
            textSize = 12f; setTypeface(null, Typeface.BOLD); setTextColor(accentCol())
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(6) }
        })
        for (pMins in listOf(15, 20, 30, 45)) {
            val active = (store.prayerDurationMinutes == pMins)
            pDurRow.addView(Button(this).apply {
                text = if (ar) "$pMins د" else "${pMins}m"
                isAllCaps = false; textSize = 11f; setTypeface(null, Typeface.BOLD)
                background = if (active) gradientBg("#059669", "#10B981", 8) else gradientBg(btnNeutralBg(), btnNeutralBg(), 8)
                setTextColor(if (active) Color.WHITE else Color.parseColor(btnNeutralFg()))
                layoutParams = LinearLayout.LayoutParams(0, dp(32), 1f).apply { marginStart = dp(2); marginEnd = dp(2) }
                setOnClickListener {
                    store.prayerDurationMinutes = pMins
                    renderTab(3)
                }
            })
        }
        fixedPrayersCard.addView(pDurRow)

        val todayPrayers = PrayerCalculator.calculateToday(store.latitude, store.longitude, store.timezoneOffset)
        val pDurMs = store.prayerDurationMinutes * 60_000L
        val statusScopeKey = if (selectedScheduleDay == todayDow) today else "${today}_dow_$selectedScheduleDay"
        for ((pKey, pCal) in todayPrayers) {
            val pStart = PrayerCalculator.formatExactTime(pCal.timeInMillis, ar)
            val pEnd = PrayerCalculator.formatExactTime(pCal.timeInMillis + pDurMs, ar)
            val pStatus = store.getPrayerTaskStatus(statusScopeKey, pKey)
            val pDone = (pStatus == "done")
            val pMissed = (pStatus == "missed")
            val pExcused = (pStatus == "excused")
            val pLoc = PrayerCalculator.localizedName(pKey, ar)

            val pRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(8), dp(7), dp(8), dp(7))
                background = gradientBg(if (store.isDarkMode) "#280F172A" else "#28E2E8F0", if (store.isDarkMode) "#280F172A" else "#28E2E8F0", 10)
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) }
            }
            val pInfo = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            pInfo.addView(TextView(this).apply {
                text = when {
                    pDone -> "✅ " + (if (ar) "صلاة $pLoc" else "$pLoc Prayer")
                    pExcused -> "🟡 " + (if (ar) "صلاة $pLoc (معذور — لا تنقص نسبتك)" else "$pLoc Prayer (Excused)")
                    pMissed -> "❌ " + (if (ar) "صلاة $pLoc" else "$pLoc Prayer")
                    else -> "🕌 " + (if (ar) "صلاة $pLoc" else "$pLoc Prayer")
                }
                if (pDone) paintFlags = paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
                textSize = 14f; setTypeface(null, Typeface.BOLD)
                setTextColor(when {
                    pDone -> Color.parseColor("#10B981")
                    pExcused -> Color.parseColor("#F59E0B")
                    pMissed -> Color.parseColor("#EF4444")
                    else -> textPrimary()
                })
            })
            pInfo.addView(TextView(this).apply {
                text = if (ar) "⏰ من $pStart إلى $pEnd" else "⏰ $pStart - $pEnd"
                textSize = 11.5f; setTypeface(null, Typeface.BOLD); setTextColor(accentCol())
            })
            pRow.addView(pInfo)

            val btnPDone = TextView(this).apply {
                text = "✓"; gravity = Gravity.CENTER; textSize = 17f; setTypeface(null, Typeface.BOLD)
                background = if (pDone) gradientBg("#059669", "#10B981", 9) else gradientBg(btnNeutralBg(), btnNeutralBg(), 9)
                setTextColor(if (pDone) Color.WHITE else Color.parseColor("#10B981"))
                layoutParams = LinearLayout.LayoutParams(dp(36), dp(36)).apply { marginEnd = dp(5) }
                setOnClickListener {
                    if (pDone) {
                        Toast.makeText(this@MainActivity, if (ar) "تم إنجاز هذه الصلاة وإقفالها ✓" else "Already completed & locked ✓", Toast.LENGTH_SHORT).show()
                        return@setOnClickListener
                    }
                    showCurvedNeonDialog(
                        title = if (ar) "🤲 الأمانة والصدق مع الله ✨" else "🤲 Honesty Before Allah ✨",
                        message = if (ar)
                            "تذكّر أن الله يراك ويعلم ما في قلبك 🤍\nلا تسجّل أنك صليت «صلاة $pLoc» إلا إذا أدّيتها فعلًا بخشوع وإتقان، ولا تخدع نفسك."
                        else
                            "Remember Allah sees you 🤍 Only mark $pLoc Prayer as done if you truly prayed it.",
                        neonHex = "#10B981",
                        positiveText = if (ar) "✅ نعم، صليت بحمد الله" else "✅ Yes, I prayed",
                        negativeText = if (ar) "❌ لم أصلِّ بعد" else "❌ Not yet"
                    ) {
                        store.setPrayerTaskStatus(statusScopeKey, pKey, "done")
                        vibrateDhikr(true)
                        renderTab(3)
                    }
                }
            }
            val btnPMiss = TextView(this).apply {
                text = "✕"; gravity = Gravity.CENTER; textSize = 16f; setTypeface(null, Typeface.BOLD)
                background = if (pMissed) gradientBg("#DC2626", "#EF4444", 9) else gradientBg(btnNeutralBg(), btnNeutralBg(), 9)
                setTextColor(if (pMissed) Color.WHITE else Color.parseColor("#EF4444"))
                layoutParams = LinearLayout.LayoutParams(dp(36), dp(36))
                setOnClickListener {
                    if (pDone) {
                        Toast.makeText(this@MainActivity, if (ar) "لا يمكن التغيير بعد إتمام الصلاة ✓" else "Locked once completed ✓", Toast.LENGTH_SHORT).show()
                        return@setOnClickListener
                    }
                    if (pMissed || pExcused) {
                        store.setPrayerTaskStatus(statusScopeKey, pKey, "")
                        vibrateDhikr(false)
                        renderTab(3)
                    } else {
                        val exBox = LinearLayout(this@MainActivity).apply {
                            orientation = LinearLayout.VERTICAL
                            setPadding(dp(20), dp(18), dp(20), dp(16))
                            background = NeonGlassStyle.curvedNeonCard(this@MainActivity, store.isDarkMode, "#F59E0B", 26)
                        }
                        exBox.addView(TextView(this@MainActivity).apply {
                            text = if (ar) "🕌 هل تأخرت عن صلاة $pLoc لعذر؟" else "🕌 Excuse for $pLoc Prayer?"
                            textSize = 16f; setTypeface(null, Typeface.BOLD); setTextColor(Color.parseColor("#F59E0B"))
                            gravity = Gravity.CENTER; setPadding(0, 0, 0, dp(8))
                        })
                        exBox.addView(TextView(this@MainActivity).apply {
                            text = if (ar) "اكتب عذرك ليقيّمه «مسلم AI» (مثل: في الدرس وقت الأذان / مريض / نسيان)، أو اختر عدم وجود عذر لتفعيل التبنيد 4 ساعات فورًا:" else "Enter your excuse for Muslim AI to evaluate, or trigger the 4h ban immediately:"
                            textSize = 12.5f; setTextColor(textPrimary()); gravity = Gravity.CENTER; setPadding(0, 0, 0, dp(10))
                        })
                        val exInput = EditText(this@MainActivity).apply {
                            hint = if (ar) "اكتب السبب هنا (مثال: كنت في الدرس وقت الأذان)..." else "Write your reason..."
                            setTextColor(textPrimary()); setHintTextColor(textMuted())
                            background = gradientBg(btnNeutralBg(), btnNeutralBg(), 14)
                            setPadding(dp(12), dp(9), dp(12), dp(9))
                            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) }
                        }
                        val quickRow = LinearLayout(this@MainActivity).apply {
                            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER
                            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) }
                        }
                        listOf("في الدرس وقت الأذان", "مريض أو متعب", "نسيان غير متعمد").forEach { qEx ->
                            quickRow.addView(TextView(this@MainActivity).apply {
                                text = qEx; textSize = 10.5f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE)
                                background = gradientBg("#0284C7", "#0EA5E9", 12)
                                setPadding(dp(8), dp(5), dp(8), dp(5))
                                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(4) }
                                setOnClickListener { exInput.setText(qEx) }
                            })
                        }
                        exBox.addView(quickRow)
                        exBox.addView(exInput)

                        val exDlg = AlertDialog.Builder(this@MainActivity).setView(exBox).create()
                        exDlg.window?.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))

                        val bEval = TextView(this@MainActivity).apply {
                            text = if (ar) "🤖 تقييم العذر بـ مسلم AI" else "🤖 Evaluate Excuse with Muslim AI"
                            gravity = Gravity.CENTER; textSize = 13.5f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE)
                            background = gradientBg("#059669", "#10B981", 16)
                            setPadding(dp(14), dp(10), dp(14), dp(10))
                            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) }
                            setOnClickListener {
                                val reasonTxt = exInput.text.toString().trim()
                                exDlg.dismiss()
                                Toast.makeText(this@MainActivity, if (ar) "⏳ مسلم AI يقيّم عذرك..." else "⏳ Evaluating excuse...", Toast.LENGTH_SHORT).show()
                                Thread {
                                    val (accepted, verdictMsg) = MuslimAiEngine.evaluatePrayerExcuse(reasonTxt, ar)
                                    uiHandler.post {
                                        if (accepted) {
                                            store.setPrayerTaskStatus(statusScopeKey, pKey, "excused")
                                            renderTab(3)
                                            showCurvedNeonDialog(
                                                title = if (ar) "✅ عذر مقبول — معذور" else "✅ Excuse Accepted",
                                                message = verdictMsg,
                                                neonHex = "#10B981",
                                                positiveText = if (ar) "🤲 سأصليها فور انتهاء العذر" else "🤲 Understood"
                                            ) { }
                                        } else {
                                            store.setPrayerTaskStatus(statusScopeKey, pKey, "missed")
                                            vibrateDhikr(false)
                                            renderTab(3)
                                            Toast.makeText(this@MainActivity, verdictMsg, Toast.LENGTH_LONG).show()
                                            activateFourHourPrayerBan(pLoc)
                                        }
                                    }
                                }.start()
                            }
                        }
                        val bNoExcuse = TextView(this@MainActivity).apply {
                            text = if (ar) "⛔ لم أصلِّ بدون عذر (تبنيد 4 ساعات فورًا)" else "⛔ No Excuse (Instant 4h Ban)"
                            gravity = Gravity.CENTER; textSize = 13f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE)
                            background = gradientBg("#DC2626", "#EF4444", 16)
                            setPadding(dp(14), dp(10), dp(14), dp(10))
                            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                            setOnClickListener {
                                exDlg.dismiss()
                                store.setPrayerTaskStatus(statusScopeKey, pKey, "missed")
                                vibrateDhikr(false)
                                renderTab(3)
                                activateFourHourPrayerBan(pLoc)
                            }
                        }
                        exBox.addView(bEval)
                        exBox.addView(bNoExcuse)
                        exDlg.show()
                    }
                }
            }
            pRow.addView(btnPDone); pRow.addView(btnPMiss)
            fixedPrayersCard.addView(pRow)
        }
        // Fixed 6th Daily Worship Task: Daily 100x Salawat on the Prophet ﷺ!
        val salStatus = store.getPrayerTaskStatus(statusScopeKey, "Salawat100")
        val salDone = (salStatus == "done")
        val salMissed = (salStatus == "missed")
        val salRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(8), dp(8), dp(8))
            background = gradientBg(if (store.isDarkMode) "#33064E3B" else "#33A7F3D0", if (store.isDarkMode) "#33064E3B" else "#33A7F3D0", 10)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(2) }
        }
        val salInfo = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener {
                adhkarCategory = 7; adhkarCatIdx = 0; tasbeehSessionCount = 0; adhkarMenuOpen = false
                renderTab(2)
            }
        }
        salInfo.addView(TextView(this).apply {
            text = when {
                salDone -> "✅ " + (if (ar) "ورد الصلاة على النبي ﷺ (100 مرة)" else "Daily Salawat Wird (100x)")
                salMissed -> "❌ " + (if (ar) "ورد الصلاة على النبي ﷺ (100 مرة)" else "Daily Salawat Wird (100x)")
                else -> "💚 " + (if (ar) "ورد الصلاة على النبي ﷺ (100 مرة)" else "Daily Salawat Wird (100x)")
            }
            if (salDone) paintFlags = paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
            textSize = 14f; setTypeface(null, Typeface.BOLD)
            setTextColor(when {
                salDone -> Color.parseColor("#10B981")
                salMissed -> Color.parseColor("#EF4444")
                else -> textPrimary()
            })
        })
        salInfo.addView(TextView(this).apply {
            text = if (ar) "📿 ثابت يومياً • اضغط هنا لفتح السبحة والعدّ" else "📿 Daily fixed wird • Tap to open counter"
            textSize = 11f; setTextColor(accentCol())
        })
        salRow.addView(salInfo)
        salRow.addView(TextView(this).apply {
            text = "✓"; gravity = Gravity.CENTER; textSize = 17f; setTypeface(null, Typeface.BOLD)
            background = if (salDone) gradientBg("#059669", "#10B981", 9) else gradientBg(btnNeutralBg(), btnNeutralBg(), 9)
            setTextColor(if (salDone) Color.WHITE else Color.parseColor("#10B981"))
            layoutParams = LinearLayout.LayoutParams(dp(36), dp(36)).apply { marginEnd = dp(5) }
            setOnClickListener {
                if (salDone) {
                    Toast.makeText(this@MainActivity, if (ar) "تم إنجاز ورد اليوم وإقفاله ✓" else "Completed & locked ✓", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                store.setPrayerTaskStatus(statusScopeKey, "Salawat100", "done")
                vibrateDhikr(true)
                renderTab(3)
            }
        })
        salRow.addView(TextView(this).apply {
            text = "✕"; gravity = Gravity.CENTER; textSize = 16f; setTypeface(null, Typeface.BOLD)
            background = if (salMissed) gradientBg("#DC2626", "#EF4444", 9) else gradientBg(btnNeutralBg(), btnNeutralBg(), 9)
            setTextColor(if (salMissed) Color.WHITE else Color.parseColor("#EF4444"))
            layoutParams = LinearLayout.LayoutParams(dp(36), dp(36))
            setOnClickListener {
                if (salDone) {
                    Toast.makeText(this@MainActivity, if (ar) "لا يمكن التغيير بعد إتمام الورد ✓" else "Locked once completed ✓", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                store.setPrayerTaskStatus(statusScopeKey, "Salawat100", if (salMissed) "" else "missed")
                vibrateDhikr(false)
                renderTab(3)
            }
        })
        fixedPrayersCard.addView(salRow)
        col.addView(fixedPrayersCard)

        val dayItems = store.getScheduleItems().filter { it.days.isEmpty() || selectedScheduleDay in it.days }
        if (dayItems.isEmpty()) {
            val emptyCard = makeCard()
            emptyCard.addView(TextView(this).apply {
                text = if (ar) "لا توجد مهام مسجلة ليوم ${dayLabel(selectedScheduleDay, true)} — اضغط الزر أعلاه لإضافة أول مهمة!"
                else "No tasks scheduled for ${dayLabel(selectedScheduleDay, false)} — tap above to add one!"
                textSize = 13.5f; setTextColor(textMuted()); gravity = Gravity.CENTER; setPadding(dp(8), dp(18), dp(8), dp(18))
            })
            col.addView(emptyCard)
        } else {
            for (item in dayItems) {
                val curStatus = if (item.statusDate == today) item.statusState else ""
                val isDone = (curStatus == "done")
                val isMissed = (curStatus == "missed")
                val isExcused = (curStatus == "excused")

                val itemCard = makeCard()
                val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }

                val cStart = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, item.hour); set(Calendar.MINUTE, item.minute) }
                val startStr = PrayerCalculator.formatExactTime(cStart.timeInMillis, ar)
                val timeStr = if (item.endHour >= 0 && item.endMinute >= 0) {
                    val cEnd = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, item.endHour); set(Calendar.MINUTE, item.endMinute) }
                    val endStr = PrayerCalculator.formatExactTime(cEnd.timeInMillis, ar)
                    if (ar) "⏰ من $startStr إلى $endStr" else "⏰ $startStr - $endStr"
                } else {
                    "⏰ $startStr"
                }

                val infoCol = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                }
                infoCol.addView(TextView(this).apply {
                    text = when {
                        isDone -> "✅ ${item.title}"
                        isExcused -> "🟡 ${item.title} " + (if (ar) "(معذور — المدرس غاب/ظرف)" else "(Excused)")
                        isMissed -> "❌ ${item.title}"
                        else -> item.title
                    }
                    if (isDone) paintFlags = paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
                    textSize = 15.5f; setTypeface(null, Typeface.BOLD)
                    setTextColor(when {
                        isDone -> Color.parseColor("#10B981")
                        isExcused -> Color.parseColor("#F59E0B")
                        isMissed -> Color.parseColor("#EF4444")
                        else -> textPrimary()
                    })
                })
                infoCol.addView(TextView(this).apply {
                    text = timeStr; textSize = 12.5f; setTypeface(null, Typeface.BOLD); setTextColor(accentCol())
                    setPadding(0, dp(3), 0, 0)
                })
                top.addView(infoCol)

                val btnCheckDone = TextView(this).apply {
                    text = "✓"; gravity = Gravity.CENTER; textSize = 18f; setTypeface(null, Typeface.BOLD)
                    background = if (isDone) gradientBg("#059669", "#10B981", 10) else gradientBg(btnNeutralBg(), btnNeutralBg(), 10)
                    setTextColor(if (isDone) Color.WHITE else Color.parseColor("#10B981"))
                    layoutParams = LinearLayout.LayoutParams(dp(40), dp(40)).apply { marginEnd = dp(6) }
                    setOnClickListener {
                        if (isDone) {
                            Toast.makeText(this@MainActivity, if (ar) "تم إنجاز هذه المهمة وإقفالها ✓" else "Already completed & locked ✓", Toast.LENGTH_SHORT).show()
                            return@setOnClickListener
                        }
                        val updated = store.getScheduleItems().map {
                            if (it.id == item.id) it.copy(doneDate = today, statusDate = today, statusState = "done") else it
                        }
                        store.saveScheduleItems(updated)
                        vibrateDhikr(true)
                        renderTab(3)
                    }
                }
                val btnCheckMiss = TextView(this).apply {
                    text = "✕"; gravity = Gravity.CENTER; textSize = 17f; setTypeface(null, Typeface.BOLD)
                    background = if (isMissed) gradientBg("#DC2626", "#EF4444", 10) else gradientBg(btnNeutralBg(), btnNeutralBg(), 10)
                    setTextColor(if (isMissed) Color.WHITE else Color.parseColor("#EF4444"))
                    layoutParams = LinearLayout.LayoutParams(dp(40), dp(40))
                    setOnClickListener {
                        if (isDone) {
                            Toast.makeText(this@MainActivity, if (ar) "لا يمكن التغيير بعد إتمام المهمة ✓" else "Locked once completed ✓", Toast.LENGTH_SHORT).show()
                            return@setOnClickListener
                        }
                        if (isMissed || isExcused) {
                            val updated = store.getScheduleItems().map {
                                if (it.id == item.id) it.copy(doneDate = "", statusDate = "", statusState = "") else it
                            }
                            store.saveScheduleItems(updated)
                            vibrateDhikr(false)
                            renderTab(3)
                        } else {
                            val tBox = LinearLayout(this@MainActivity).apply {
                                orientation = LinearLayout.VERTICAL
                                setPadding(dp(20), dp(18), dp(20), dp(16))
                                background = NeonGlassStyle.curvedNeonCard(this@MainActivity, store.isDarkMode, "#F59E0B", 26)
                            }
                            tBox.addView(TextView(this@MainActivity).apply {
                                text = if (ar) "📝 سبب عدم إتمام «${item.title}»" else "📝 Reason for «${item.title}»"
                                textSize = 15.5f; setTypeface(null, Typeface.BOLD); setTextColor(Color.parseColor("#F59E0B"))
                                gravity = Gravity.CENTER; setPadding(0, 0, 0, dp(8))
                            })
                            tBox.addView(TextView(this@MainActivity).apply {
                                text = if (ar) "اختر السبب بصدق 🤍: إذا كان المدرس غاب أو اعتذر لن تقل نسبتك المئوية أبدًا!" else "Choose honestly 🤍: Teacher absence won't lower your percentage!"
                                textSize = 13f; setTextColor(textPrimary()); gravity = Gravity.CENTER; setPadding(0, 0, 0, dp(14))
                            })
                            val tDlg = AlertDialog.Builder(this@MainActivity).setView(tBox).create()
                            tDlg.window?.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))

                            tBox.addView(TextView(this@MainActivity).apply {
                                text = if (ar) "🏫 المدرس غاب / اعتذر (عذر — لا يقلّل النسبة)" else "🏫 Teacher Absent (Excused)"
                                gravity = Gravity.CENTER; textSize = 13f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE)
                                background = gradientBg("#D97706", "#F59E0B", 16)
                                setPadding(dp(14), dp(10), dp(14), dp(10))
                                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) }
                                setOnClickListener {
                                    tDlg.dismiss()
                                    val updated = store.getScheduleItems().map {
                                        if (it.id == item.id) it.copy(doneDate = "", statusDate = today, statusState = "excused") else it
                                    }
                                    store.saveScheduleItems(updated)
                                    vibrateDhikr(true)
                                    renderTab(3)
                                }
                            })
                            tBox.addView(TextView(this@MainActivity).apply {
                                text = if (ar) "❌ لم أذهب / تقصير مني" else "❌ I Skipped It"
                                gravity = Gravity.CENTER; textSize = 13f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE)
                                background = gradientBg("#DC2626", "#EF4444", 16)
                                setPadding(dp(14), dp(10), dp(14), dp(10))
                                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                                setOnClickListener {
                                    tDlg.dismiss()
                                    val updated = store.getScheduleItems().map {
                                        if (it.id == item.id) it.copy(doneDate = "", statusDate = today, statusState = "missed") else it
                                    }
                                    store.saveScheduleItems(updated)
                                    vibrateDhikr(false)
                                    renderTab(3)
                                }
                            })
                            tDlg.show()
                        }
                    }
                }
                top.addView(btnCheckDone); top.addView(btnCheckMiss)
                itemCard.addView(top)

                val rowBtns = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) }
                }
                rowBtns.addView(Button(this).apply {
                    text = if (ar) "✏️ تعديل" else "✏️ Edit"
                    isAllCaps = false; textSize = 12f
                    background = gradientBg(btnNeutralBg(), btnNeutralBg(), 10); setTextColor(Color.parseColor(btnNeutralFg()))
                    layoutParams = LinearLayout.LayoutParams(0, dp(34), 1f).apply { marginEnd = dp(6) }
                    setOnClickListener { openScheduleTaskDialog(item) }
                })
                rowBtns.addView(Button(this).apply {
                    text = s("remove"); isAllCaps = false; textSize = 12f
                    background = gradientBg("#DC2626", "#EF4444", 10); setTextColor(Color.WHITE)
                    layoutParams = LinearLayout.LayoutParams(0, dp(34), 1f)
                    setOnClickListener {
                        val updated = store.getScheduleItems().filter { it.id != item.id }
                        store.saveScheduleItems(updated); renderTab(3)
                    }
                })
                itemCard.addView(rowBtns)
                col.addView(itemCard)
            }
        }
        scroll.addView(col)
        return scroll
    }

    // --- Tab 5: Management Hub (Apps + Internet Data Quota + Safety & OTA) ---
    private fun buildManageTab(): View {
        val ar = store.isArabic
        val wrapper = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        val subBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(12), dp(10), dp(12), dp(4))
        }
        val subLabels = if (ar) listOf("🎮 التطبيقات", "📶 الإنترنت", "🛡️ الحماية والتحديث") else listOf("🎮 Apps", "📶 Data", "🛡️ Safety & OTA")
        subLabels.forEachIndexed { idx, lbl ->
            val sel = (manageSubTab == idx)
            val b = Button(this).apply {
                text = lbl; isAllCaps = false; textSize = 12f; setTypeface(null, Typeface.BOLD)
                background = if (sel) gradientBg("#0284C7", "#0EA5E9", 12) else gradientBg(btnNeutralBg(), btnNeutralBg(), 12)
                setTextColor(if (sel) Color.WHITE else Color.parseColor(btnNeutralFg()))
                layoutParams = LinearLayout.LayoutParams(0, dp(38), 1f).apply { marginStart = dp(3); marginEnd = dp(3) }
                setOnClickListener { manageSubTab = idx; renderTab(5) }
            }
            subBar.addView(b)
        }
        wrapper.addView(subBar)

        val content = when (manageSubTab) {
            0 -> buildAppsTab()
            1 -> buildDataTab()
            else -> buildSafetyTab()
        }
        content.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        wrapper.addView(content)
        return wrapper
    }

    // --- Tab 4: Device Internet Data Quota (GB Ring, Consumed, Remaining, %, Auto Cut-off) ---
    private fun formatDataMb(bytes: Long): String {
        val mb = bytes / (1024.0 * 1024.0)
        return if (mb >= 1024.0) String.format(Locale.US, "%.2f GB", mb / 1024.0)
        else String.format(Locale.US, "%.0f MB", mb)
    }

    private fun buildDataTab(): View {
        val scroll = ScrollView(this)
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(16), dp(16), dp(24)) }

        val limitBytes = maxOf(1L, store.dataLimitMb.toLong() * 1024L * 1024L)
        val usedBytes = store.dataUsedBytes
        val remBytes = maxOf(0L, limitBytes - usedBytes)
        val ratio = (usedBytes.toDouble() / limitBytes.toDouble()).toFloat().coerceIn(0f, 1f)
        val pct = (ratio * 100f).toInt()

        // 1. Main Circular Quota Gauge Card
        val gaugeCard = makeCard(if (store.isArabic) "📶 استهلاك الإنترنت لهذا الجهاز" else "📶 Device Internet Data Quota", "#10B981")

        val ringFrame = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(210), dp(210)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                topMargin = dp(6); bottomMargin = dp(14)
            }
        }
        val ring = DataQuotaRingView(this).apply { setQuota(ratio, store.isDarkMode) }
        val centerBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER)
        }
        centerBox.addView(TextView(this).apply {
            text = "$pct%"
            textSize = 32f; setTypeface(null, Typeface.BOLD)
            setTextColor(if (pct >= 95) Color.parseColor("#EF4444") else if (pct >= 75) Color.parseColor("#F59E0B") else Color.parseColor("#10B981"))
        })
        centerBox.addView(TextView(this).apply {
            text = if (store.isArabic) "نسبة الاستهلاك" else "USED"
            textSize = 11.5f; setTextColor(textMuted())
        })
        ringFrame.addView(ring); ringFrame.addView(centerBox)
        gaugeCard.addView(ringFrame)

        // 3 Stat Pills: Consumed | Remaining | Total Quota
        val statsRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        fun addStat(lbl: String, valStr: String, colHex: String) {
            val box = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
                background = gradientBg(btnNeutralBg(), btnNeutralBg(), 14)
                setPadding(dp(8), dp(10), dp(8), dp(10))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(4); marginEnd = dp(4) }
            }
            box.addView(TextView(this).apply { text = valStr; textSize = 14.5f; setTypeface(null, Typeface.BOLD); setTextColor(Color.parseColor(colHex)); gravity = Gravity.CENTER })
            box.addView(TextView(this).apply { text = lbl; textSize = 10.5f; setTextColor(textMuted()); gravity = Gravity.CENTER })
            statsRow.addView(box)
        }
        addStat(if (store.isArabic) "المستهلك" else "Used", formatDataMb(usedBytes), "#F59E0B")
        addStat(if (store.isArabic) "المتبقي" else "Remaining", formatDataMb(remBytes), "#10B981")
        addStat(if (store.isArabic) "الباقة" else "Limit", formatDataMb(limitBytes), btnNeutralFg())
        gaugeCard.addView(statsRow)
        val backupCard = makeCard(if (store.isArabic) "💾 النسخ الاحتياطي (.mtk) والفئة العمرية" else "💾 Backup (.mtk) & Account Role")
        val roleStr = if (store.isParentRole) {
            if (store.isArabic) "👨‍👩‍👦 الوضع الحالي: والد / كبير (${if (store.userAge > 0) store.userAge else 18}+ سنة) — قيود الأطفال مخفية"
            else "👨‍👩‍👦 Current Role: Parent / Adult (16+)"
        } else {
            if (store.isArabic) "👦 الوضع الحالي: طفل / طالب (${if (store.userAge > 0) store.userAge else 15} سنة) — المراقبة مفعّلة"
            else "👦 Current Role: Child / Student (≤ 15)"
        }
        backupCard.addView(TextView(this).apply {
            text = roleStr; textSize = 12.5f; setTypeface(null, Typeface.BOLD); setTextColor(accentCol())
            setPadding(0, 0, 0, dp(8))
        })
        val bRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        bRow.addView(TextView(this).apply {
            text = if (store.isArabic) "💾 تصدير (.mtk)" else "💾 Export (.mtk)"
            gravity = Gravity.CENTER; textSize = 12.5f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE)
            background = gradientBg("#059669", "#10B981", 14); setPadding(dp(10), dp(10), dp(10), dp(10))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) }
            setOnClickListener {
                val fn = "MuslimTimeKeeper_Backup_${java.text.SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())}.mtk"
                exportMtkLauncher.launch(fn)
            }
        })
        bRow.addView(TextView(this).apply {
            text = if (store.isArabic) "📂 استيراد (.mtk)" else "📂 Import (.mtk)"
            gravity = Gravity.CENTER; textSize = 12.5f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE)
            background = gradientBg("#0284C7", "#0EA5E9", 14); setPadding(dp(10), dp(10), dp(10), dp(10))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener { importMtkLauncher.launch(arrayOf("*/*")) }
        })
        backupCard.addView(bRow)
        backupCard.addView(TextView(this).apply {
            text = if (store.isArabic) "👥 تغيير الفئة العمرية (طفل ≤ 15 / والد 16+)" else "👥 Change Age Group / Role"
            gravity = Gravity.CENTER; textSize = 12f; setTypeface(null, Typeface.BOLD); setTextColor(textPrimary())
            background = gradientBg(btnNeutralBg(), btnNeutralBg(), 14); setPadding(dp(10), dp(9), dp(10), dp(9))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) }
            setOnClickListener { requireParentPin { promptAgeAndRole() } }
        })
        col.addView(backupCard)

        // Family Cloud Sync & Google Sign-In Card (Firebase RTDB)
        val famCard = makeCard(if (store.isArabic) "☁️ حساب جوجل والربط العائلي (الوالد والطفل)" else "☁️ Google Sign-In & Family Cloud")
        val emailStatus = if (store.googleEmail.isNotBlank()) "📧 ${store.googleEmail}" else (if (store.isArabic) "لم يتم ربط حساب جوجل بعد" else "Not signed in with Google yet")
        famCard.addView(TextView(this).apply {
            text = emailStatus; textSize = 12.5f; setTypeface(null, Typeface.BOLD); setTextColor(Color.parseColor("#38BDF8"))
            setPadding(0, 0, 0, dp(8))
        })
        famCard.addView(TextView(this).apply {
            text = if (store.isArabic) "🔵 تسجيل الدخول / اختيار حساب جوجل" else "🔵 Sign in with Google Account"
            gravity = Gravity.CENTER; textSize = 13f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE)
            background = gradientBg("#2563EB", "#3B82F6", 14); setPadding(dp(12), dp(10), dp(12), dp(10))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) }
            setOnClickListener { launchGoogleAccountSignIn() }
        })
        if (store.googleEmail.isNotBlank() || store.familyCode.isNotBlank()) {
            famCard.addView(TextView(this).apply {
                text = if (store.isArabic) "🚪 تسجيل الخروج من الحساب" else "🚪 Sign Out"
                gravity = Gravity.CENTER; textSize = 12.5f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE)
                background = gradientBg("#DC2626", "#EF4444", 14); setPadding(dp(12), dp(9), dp(12), dp(9))
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) }
                setOnClickListener {
                    store.googleEmail = ""
                    store.familyCode = ""
                    Toast.makeText(this@MainActivity, if (store.isArabic) "✅ تم تسجيل الخروج بنجاح" else "✅ Signed out", Toast.LENGTH_SHORT).show()
                    renderTab(5)
                }
            })
        }
        if (store.isParentRole) {
            famCard.addView(TextView(this).apply {
                text = if (store.isArabic) "👨‍👩‍👦 فتح لوحة متابعة الأبناء عن بُعد (التطبيقات وفك التبنيد)" else "👨‍👩‍👦 Open Remote Child Monitor Dashboard"
                gravity = Gravity.CENTER; textSize = 13f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE)
                background = gradientBg("#059669", "#10B981", 14); setPadding(dp(12), dp(11), dp(12), dp(11))
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                setOnClickListener { openParentRemoteDashboard() }
            })
        } else {
            val codeInfo = if (store.familyCode.length >= 4) "🔗 مرتبط بكود الوالد: ${store.familyCode}" else "🔗 غير مربوط بهاتف الوالد بعد"
            famCard.addView(TextView(this).apply {
                text = codeInfo; textSize = 12f; setTextColor(Color.parseColor("#FDE68A")); setPadding(0, 0, 0, dp(6))
            })
            val cRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            cRow.addView(TextView(this).apply {
                text = if (store.isArabic) "🔗 ربط بكود الوالد" else "🔗 Link Parent Code"
                gravity = Gravity.CENTER; textSize = 12.5f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE)
                background = gradientBg("#D97706", "#F59E0B", 14); setPadding(dp(10), dp(10), dp(10), dp(10))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) }
                setOnClickListener {
                    val inp = EditText(this@MainActivity).apply {
                        inputType = InputType.TYPE_CLASS_NUMBER
                        hint = if (store.isArabic) "أدخل كود الوالد (6 أرقام)" else "Enter 6-digit Parent Code"
                        setText(store.familyCode)
                    }
                    AlertDialog.Builder(this@MainActivity)
                        .setTitle(if (store.isArabic) "🔗 الربط بحساب الوالد" else "🔗 Link to Parent")
                        .setView(inp)
                        .setPositiveButton(if (store.isArabic) "ربط ومزامنة" else "Link & Sync") { _, _ ->
                            val c = inp.text.toString().trim()
                            if (c.length >= 4) {
                                store.familyCode = c
                                Thread {
                                    val ok = com.muslimtimekeeper.app.core.FamilyCloudSync.uploadChildTelemetry(this@MainActivity, store)
                                    uiHandler.post {
                                        Toast.makeText(this@MainActivity, if (ok) "✅ تم الربط والمزامنة مع هاتف الوالد بنجاح!" else "⚠️ تحقق من الإنترنت", Toast.LENGTH_LONG).show()
                                        renderTab(5)
                                    }
                                }.start()
                            }
                        }
                        .setNegativeButton(if (store.isArabic) "إلغاء" else "Cancel", null)
                        .show()
                }
            })
            cRow.addView(TextView(this).apply {
                text = if (store.isArabic) "☁️ مزامنة الآن" else "☁️ Sync Now"
                gravity = Gravity.CENTER; textSize = 12.5f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE)
                background = gradientBg("#059669", "#10B981", 14); setPadding(dp(10), dp(10), dp(10), dp(10))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener {
                    Thread {
                        val ok = com.muslimtimekeeper.app.core.FamilyCloudSync.uploadChildTelemetry(this@MainActivity, store)
                        uiHandler.post { Toast.makeText(this@MainActivity, if (ok) "✅ تمت المزامنة مع السحابة!" else "⚠️ أدخل كود الوالد أولًا أو تحقق من الإنترنت", Toast.LENGTH_SHORT).show() }
                    }.start()
                }
            })
            famCard.addView(cRow)
        }
        col.addView(famCard)
        col.addView(gaugeCard)

        // 2. Enable Data Cut-off + Adjust GB Quota Card
        val ctrlCard = makeCard(if (store.isArabic) "⚙️ التحكم في الباقة وقطع الإنترنت" else "⚙️ Quota Limit & Auto Cut-Off")
        val swQuota = Switch(this).apply {
            text = if (store.isArabic) "قطع الإنترنت تلقائياً عند انتهاء الجيجات (يتطلب موافقة الوالدين)" else "Block internet automatically when quota ends (Parent PIN)"
            setTextColor(textPrimary())
        }
        bindProtectedSwitch(swQuota, { store.dataLimitEnabled }) { checked ->
            store.dataLimitEnabled = checked
            if (checked) {
                val prep = VpnService.prepare(this@MainActivity)
                if (prep != null) vpnLauncher.launch(prep)
            } else if (store.isInternetBlockedByQuota) {
                store.isInternetBlockedByQuota = false
                startService(Intent(this@MainActivity, SafeDnsVpnService::class.java).apply { action = if (store.webSafetyEnabled) "SAFE_DNS" else "STOP_VPN" })
            }
            manageSubTab = 1; renderTab(5)
        }
        ctrlCard.addView(swQuota)

        ctrlCard.addView(TextView(this).apply {
            text = if (store.isArabic) "\nتعديل حد الباقة المسموح لهذا الجهاز:" else "\nAdjust allowed data quota:"
            setTextColor(textMuted()); textSize = 12.5f
        })
        val adjRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(8), 0, dp(6)) }
        for (pair in listOf(Pair("-500MB", -512), Pair("+500MB", 512), Pair("+1GB", 1024), Pair("+5GB", 5120))) {
            val b = Button(this).apply {
                text = pair.first
                background = gradientBg(btnNeutralBg(), btnNeutralBg(), 10)
                setTextColor(Color.parseColor(btnNeutralFg())); isAllCaps = false; textSize = 12f
                layoutParams = LinearLayout.LayoutParams(0, dp(40), 1f).apply { marginStart = dp(3); marginEnd = dp(3) }
                setOnClickListener {
                    requireParentPin {
                        store.dataLimitMb = (store.dataLimitMb + pair.second).coerceIn(100, 512000)
                        if (store.dataUsedBytes < store.dataLimitMb.toLong() * 1024L * 1024L && store.isInternetBlockedByQuota) {
                            store.isInternetBlockedByQuota = false
                            startService(Intent(this@MainActivity, SafeDnsVpnService::class.java).apply { action = if (store.webSafetyEnabled) "SAFE_DNS" else "STOP_VPN" })
                        }
                        run { manageSubTab = 1; renderTab(5) }
                    }
                }
            }
            adjRow.addView(b)
        }
        ctrlCard.addView(adjRow)

        ctrlCard.addView(makeBtn(if (store.isArabic) "🔄 تصفير عداد الاستهلاك وفتح الإنترنت" else "🔄 Reset Data Counter & Restore Internet", "#059669", "#10B981") {
            requireParentPin {
                store.dataUsedBytes = 0L
                store.isInternetBlockedByQuota = false
                startService(Intent(this, SafeDnsVpnService::class.java).apply { action = if (store.webSafetyEnabled) "SAFE_DNS" else "STOP_VPN" })
                Toast.makeText(this, if (store.isArabic) "تم تصفير استهلاك الإنترنت!" else "Data usage reset!", Toast.LENGTH_SHORT).show()
                run { manageSubTab = 1; renderTab(5) }
            }
        })
        col.addView(ctrlCard)

        scroll.addView(col)
        return scroll
    }

    // --- Tab 3: Safety, Permissions & In-App OTA Update ---
    private fun buildSafetyTab(): View {
        val scroll = ScrollView(this)
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(16), dp(16), dp(24)) }

        val webCard = makeCard(s("web_title"), "#10B981")
        webCard.addView(TextView(this).apply { text = s("web_desc"); setTextColor(textMuted()); textSize = 13.5f })
        webCard.addView(makeBtn(s("enable_dns"), "#059669", "#10B981") {
            requireParentPin {
                val prep = VpnService.prepare(this)
                if (prep != null) vpnLauncher.launch(prep)
                else { startService(Intent(this, SafeDnsVpnService::class.java)); store.webSafetyEnabled = true; renderTab(5) }
            }
        })
        webCard.addView(makeBtn(s("disable_dns"), btnNeutralBg(), btnNeutralBg(), btnNeutralFg()) {
            requireParentPin { startService(Intent(this, SafeDnsVpnService::class.java).apply { action = "STOP_VPN" }); store.webSafetyEnabled = false; renderTab(5) }
        })
        col.addView(webCard)

        val permCard = makeCard(s("perm_title"), "#F59E0B")
        permCard.addView(makeBtn(s("perm_usage"), btnNeutralBg(), btnNeutralBg(), btnNeutralFg()) { startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) })
        permCard.addView(makeBtn(s("perm_overlay"), btnNeutralBg(), btnNeutralBg(), btnNeutralFg()) { startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))) })
        permCard.addView(makeBtn(s("perm_admin"), "#059669", "#10B981") {
            val comp = ComponentName(this, DeviceAdminProtectionReceiver::class.java)
            startActivity(Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply { putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, comp) })
        })
        permCard.addView(makeBtn(if (store.isArabic) "4️⃣ صلاحية عدم الإزعاج (للوضع الصامت في المسجد)" else "4️⃣ Grant Do Not Disturb Access (Mosque Auto-Silent)", btnNeutralBg(), btnNeutralBg(), btnNeutralFg()) {
            try { startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)) } catch (_: Exception) { }
        })
        col.addView(permCard)

        val pinCard = makeCard(s("pin_title"))
        val newPinIn = EditText(this).apply { hint = s("new_pin_hint"); setTextColor(textPrimary()); inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD }
        pinCard.addView(newPinIn)
        pinCard.addView(makeBtn(s("update_pin"), "#D97706", "#F59E0B") {
            requireParentPin { val np = newPinIn.text.toString().trim(); if (np.length >= 4) { store.updatePin(np); newPinIn.text.clear(); Toast.makeText(this, "OK!", Toast.LENGTH_SHORT).show() } }
        })
        pinCard.addView(makeBtn(s("allow_uninstall"), "#DC2626", "#EF4444") {
            requireParentPin {
                val dpm = getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
                val comp = ComponentName(this, DeviceAdminProtectionReceiver::class.java)
                if (dpm.isAdminActive(comp)) dpm.removeActiveAdmin(comp)
            }
        })
        col.addView(pinCard)

        // Seasonal Theme Card (Auto Ramadan & Eid + Instant Preview!)
        val seasonCard = makeCard(if (store.isArabic) "🏮 ثيم رمضان والعيد التلقائي" else "🏮 Auto Ramadan & Eid Themes", "#F59E0B")
        seasonCard.addView(TextView(this).apply {
            text = if (store.isArabic) "يعمل ستايل رمضان تلقائيًا في 1 رمضان ويتحول لستايل العيد تلقائيًا يوم الوقفة وأيام العيد، ويمكنك معاينتهما الآن:"
            else "Ramadan theme activates automatically on 1 Ramadan and switches to Eid theme on Eid Eve. You can also preview either theme anytime:"
            textSize = 12f; setTextColor(textMuted()); setPadding(0, 0, 0, dp(8))
        })
        val sRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val sModes = listOf(
            "AUTO" to (if (store.isArabic) "🔄 تلقائي" else "🔄 Auto"),
            "RAMADAN" to (if (store.isArabic) "🏮 رمضان" else "🏮 Ramadan"),
            "EID" to (if (store.isArabic) "🎉 العيد" else "🎉 Eid")
        )
        for ((code, lbl) in sModes) {
            val isAct = (store.seasonThemeOverride == code)
            sRow.addView(Button(this).apply {
                text = lbl; isAllCaps = false; textSize = 12f; setTypeface(null, Typeface.BOLD)
                background = if (isAct) gradientBg("#D97706", "#F59E0B", 10) else gradientBg(btnNeutralBg(), btnNeutralBg(), 10)
                setTextColor(if (isAct) Color.WHITE else Color.parseColor(btnNeutralFg()))
                layoutParams = LinearLayout.LayoutParams(0, dp(38), 1f).apply { marginStart = dp(3); marginEnd = dp(3) }
                setOnClickListener {
                    store.seasonThemeOverride = code
                    buildShell()
                    renderTab(currentTab)
                }
            })
        }
        seasonCard.addView(sRow)
        col.addView(seasonCard)

        // OTA Update Card
        val updCard = makeCard(if (store.isArabic) "🔄 تحديث التطبيق تلقائياً (OTA)" else "🔄 In-App Auto-Update (OTA)", "#0284C7")
        val repoIn = EditText(this).apply { hint = UpdateManager.DEFAULT_REPO; setTextColor(textPrimary()); setText(store.updateRepo.ifBlank { UpdateManager.DEFAULT_REPO }) }
        updCard.addView(repoIn)
        updCard.addView(TextView(this).apply { text = (if (store.isArabic) "الإصدار الحالي: v" else "Current Version: v") + UpdateManager.getCurrentVersionName(this@MainActivity); setTextColor(textMuted()); textSize = 12.5f })
        updCard.addView(makeBtn(if (store.isArabic) "🚀 التحقق من التحديثات وتنزيلها" else "🚀 Check & Install Update", "#0284C7", "#0369A1") {
            val repo = repoIn.text.toString().trim(); store.updateRepo = repo
            if (!repo.contains("/")) return@makeBtn
            AlertDialog.Builder(this)
                .setTitle(if (store.isArabic) "📋 إرشادات مهمة قبل تحديث التطبيق" else "📋 Important Pre-Update Instructions")
                .setMessage(if (store.isArabic) "يرجى قبل تحديث التطبيق الدخول إلى مدير الملفات ← قسم ملفات APK (أو التنزيلات) وحذف أي ملف APK متبقٍ خاص بالتطبيق من إصدارات سابقة أو حديثة، حتى يتم التثبيت بنجاح بدون خطأ تحليل الحزمة.\n\nهل قمت بحذف الملفات القديمة وتريد المتابعة الآن؟" else "Before updating, please open your File Manager -> APK files (or Downloads) and delete any old or previous APK files for this app so the update installs smoothly without package parsing errors.\n\nProceed with checking for updates now?")
                .setPositiveButton(if (store.isArabic) "نعم، متابعة التحديث" else "Yes, Continue") { _, _ ->
                    Toast.makeText(this, if (store.isArabic) "جاري البحث..." else "Checking...", Toast.LENGTH_SHORT).show()
                    Thread {
                        val res = UpdateManager.checkLatestReleaseDetailed(this, repo)
                        uiHandler.post {
                            val rel = res.release
                            if (rel == null) {
                                val msg = if (res.error != null) {
                                    if (store.isArabic) "تعذر التحقق من التحديث: ${res.error}" else "Update check failed: ${res.error}"
                                } else {
                                    if (store.isArabic) "أنت على أحدث إصدار (الحالي: v${UpdateManager.getCurrentVersionName(this)} — الأحدث على السيرفر: ${res.latestRemoteTag ?: "لا يوجد Release"})" else "Up to date (v${UpdateManager.getCurrentVersionName(this)}, latest: ${res.latestRemoteTag ?: "none"})"
                                }
                                Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
                            } else AlertDialog.Builder(this)
                                .setTitle(if (store.isArabic) "تحديث جديد (${rel.versionTag})" else "New Update (${rel.versionTag})")
                                .setMessage(if (store.isArabic) "هل تريد تحميل وتثبيت التحديث الآن؟" else "Download and install now?")
                                .setPositiveButton(if (store.isArabic) "تحديث الآن" else "Update Now") { _, _ ->
                                    launchApkUpdate(rel.apkDownloadUrl)
                                }.setNegativeButton(s("cancel"), null).show()
                        }
                    }.start()
                }
                .setNegativeButton(s("cancel"), null)
                .show()
        })
        col.addView(updCard)

        scroll.addView(col)
        return scroll
    }

    override fun onDestroy() {
        uiHandler.removeCallbacks(liveClockRunnable); testPlayer?.release(); try { tasbeehTts?.stop(); tasbeehTts?.shutdown() } catch (_: Exception) { }; super.onDestroy()
    }
}
