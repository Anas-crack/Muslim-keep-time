package com.muslimtimekeeper.app.core

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class AiKnowledgeEntry(
    val keywords: List<String>,
    val answerAr: String,
    val answerEn: String
)

/**
 * مسلم AI (Muslim AI) — Internet-Powered Islamic Search & Hadith Verification Assistant.
 * Searches Dorar.net Hadith Encyclopedia + Arabic/English Wikipedia live over HTTPS,
 * returning clear answers with authentic evidence and sources.
 */
object MuslimAiEngine {
    private fun normalize(text: String): String {
        val sb = StringBuilder()
        for (ch in text.lowercase()) {
            when (ch) {
                '\u064B', '\u064C', '\u064D', '\u064E', '\u064F', '\u0650', '\u0651', '\u0652', '\u0640' -> continue
                'أ', 'إ', 'آ' -> sb.append('ا')
                'ة' -> sb.append('ه')
                'ى' -> sb.append('ي')
                else -> sb.append(ch)
            }
        }
        return sb.toString().trim()
    }

    private fun stripHtml(html: String): String {
        return html
            .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("<[^>]+>"), " ")
            .replace("&nbsp;", " ")
            .replace("&quot;", "\"")
            .replace("&amp;", "&")
            .replace("&#39;", "'")
            .replace(Regex("[ \\t]+"), " ")
            .replace(Regex("\\n\\s*\\n+"), "\n")
            .trim()
    }

    private fun httpGet(urlStr: String, timeoutMs: Int = 9000): String? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = true
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                setRequestProperty("User-Agent", "MuslimTimeKeeper/3.9 (Android)")
                setRequestProperty("Accept", "application/json, text/plain, */*")
            }
            if (conn.responseCode in 200..299) {
                conn.inputStream.bufferedReader(Charsets.UTF_8).readText()
            } else null
        } catch (_: Exception) {
            null
        } finally {
            try { conn?.disconnect() } catch (_: Exception) { }
        }
    }

    private fun hasInternet(): Boolean {
        return try {
            val conn = (URL("https://ar.wikipedia.org/w/api.php?action=query&meta=siteinfo&format=json").openConnection() as HttpURLConnection).apply {
                requestMethod = "HEAD"
                connectTimeout = 5000
                readTimeout = 5000
                setRequestProperty("User-Agent", "MuslimTimeKeeper/3.9")
            }
            val code = conn.responseCode
            conn.disconnect()
            code in 200..399
        } catch (_: Exception) {
            false
        }
    }

    private fun searchDorarHadith(query: String): String? {
        return try {
            val cleanQ = query
                .replace(Regex("(ما صحة|هل صح|تحقق من|دليل|حديث|صحة حديث)"), "")
                .trim()
                .ifBlank { query }
            val enc = URLEncoder.encode(cleanQ, "UTF-8")
            val raw = httpGet("https://dorar.net/dorar_api.json?skey=$enc", 9000) ?: return null
            val obj = JSONObject(raw)
            val ahadith = obj.optJSONObject("ahadith") ?: return null
            val resultHtml = ahadith.optString("result", "")
            if (resultHtml.isBlank()) return null
            val plain = stripHtml(resultHtml)
            if (plain.length < 25) return null
            val trimmed = if (plain.length > 900) plain.substring(0, 900) + "..." else plain
            "📜 نتيجة التحقق من الموسوعة الحديثية (الدرر السنية):\n\n$trimmed\n\n🔗 المصدر: dorar.net"
        } catch (_: Exception) {
            null
        }
    }

    private fun searchWikipedia(query: String, isAr: Boolean): String? {
        return try {
            val lang = if (isAr) "ar" else "en"
            val encQ = URLEncoder.encode(query, "UTF-8")
            val searchJson = httpGet(
                "https://$lang.wikipedia.org/w/api.php?action=query&list=search&srsearch=$encQ&format=json&utf8=1&srlimit=2",
                9000
            ) ?: return null
            val arr = JSONObject(searchJson).optJSONObject("query")?.optJSONArray("search") ?: return null
            if (arr.length() == 0) return null
            val top = arr.getJSONObject(0)
            val title = top.optString("title", "")
            val snippet = stripHtml(top.optString("snippet", ""))
            if (title.isBlank()) return null

            val encTitle = URLEncoder.encode(title.replace(" ", "_"), "UTF-8")
            val sumJson = httpGet("https://$lang.wikipedia.org/api/rest_v1/page/summary/$encTitle", 9000)
            val extract = if (sumJson != null) {
                JSONObject(sumJson).optString("extract", "").trim()
            } else ""

            val body = extract.ifBlank { snippet }
            if (body.length < 20) return null
            val clipped = if (body.length > 850) body.substring(0, 850) + "..." else body
            if (isAr) {
                "📖 $title\n\n$clipped\n\n🔗 المصدر: ويكيبيديا العربية ($lang.wikipedia.org)"
            } else {
                "📖 $title\n\n$clipped\n\n🔗 Source: Wikipedia ($lang.wikipedia.org)"
            }
        } catch (_: Exception) {
            null
        }
    }

    // Verified quick-hit local knowledge for exact famous Islamic questions & weak Hadith checks
    private val verifiedQuickFacts: List<AiKnowledgeEntry> = listOf(
        AiKnowledgeEntry(
            listOf("اول من اسلم من النساء", "من اول من اسلمت", "اول امراه اسلمت"),
            "📖 أول من أسلم من النساء (ومن البشر إطلاقاً) هي أم المؤمنين السيدة **خديجة بنت خويلد** رضي الله عنها، زوجة النبي ﷺ، وقد آمنت به فور نزول الوحي وآزرته بنفسها ومالها.\n\n• وأول من أسلم من الرجال: أبو بكر الصديق رضي الله عنه.\n• وأول من أسلم من الصبيان: علي بن أبي طالب رضي الله عنه.\n• وأول من أسلم من الموالي: زيد بن حارثة رضي الله عنه.\n\n🔗 المصدر: السيرة النبوية لابن هشام وصحيح البخاري (باب بدء الوحي).",
            "The first woman (and first person) to embrace Islam was Khadijah bint Khuwaylid (RA), the wife of Prophet Muhammad ﷺ (Sahih al-Bukhari)."
        ),
        AiKnowledgeEntry(
            listOf("اطلبوا العلم ولو في الصين", "ولو بالصين"),
            "⚠️ حديث ضعيف جداً / باطل لا يصح عن النبي ﷺ (حكم عليه ابن الجوزي بالوضع وضعّفه الألباني).\n\n✅ والبديل الصحيح في صحيح مسلم عن أبي هريرة رضي الله عنه: «من سلك طريقاً يلتمس فيه علماً سهّل الله له به طريقاً إلى الجنة».",
            "Warning: 'Seek knowledge even in China' is NOT authentic. The authentic Hadith is in Sahih Muslim."
        ),
        AiKnowledgeEntry(
            listOf("النظافه من الايمان"),
            "⚠️ لا يصح كحديث نبوي بهذا اللفظ.\n\n✅ والبديل الصحيح في صحيح مسلم عن أبي مالك الأشعري رضي الله عنه: «الطُّهور شَطرُ الإيمان».",
            "Not an authentic Hadith with that wording; the authentic Hadith in Sahih Muslim is 'Purity is half of faith.'"
        )
    )

    fun answerOnline(question: String, isAr: Boolean): String {
        val norm = normalize(question)
        if (norm.length < 2) {
            return if (isAr) "اكتب سؤالك الديني أو الحديث الذي تريد البحث عنه وسأبحث لك على الإنترنت بالدليل."
            else "Type your Islamic question or Hadith to search online with evidence."
        }

        // Require active internet connection as requested!
        if (!hasInternet()) {
            return if (isAr) {
                "📡 «مسلم AI» يحتاج إلى اتصال بالإنترنت للبحث عن الإجابات والأدلة.\nيرجى تشغيل الواي فاي أو بيانات الهاتف ثم أعد إرسال سؤالك."
            } else {
                "📡 Muslim AI requires an internet connection to search for verified answers and evidence. Please connect to Wi-Fi or mobile data and try again."
            }
        }

        // 1. Check high-precision verified facts first (instant + accurate)
        for (entry in verifiedQuickFacts) {
            if (entry.keywords.any { norm.contains(normalize(it)) }) {
                return if (isAr) entry.answerAr else entry.answerEn
            }
        }

        // 2. If asking about a Hadith or its authenticity -> query Dorar.net Hadith Encyclopedia first!
        val isHadithQuery = norm.contains("حديث") || norm.contains("صحه") || norm.contains("دليل") ||
            norm.contains("رواه") || norm.contains("قال رسول") || norm.contains("النبي")
        if (isAr && isHadithQuery) {
            searchDorarHadith(question)?.let { return it }
        }

        // 3. Live Wikipedia Search + Summary (answers Seerah, Sahaba, Islamic history, Fiqh terms, Quran surahs, etc.)
        searchWikipedia(question, isAr)?.let { return it }

        // 4. Secondary fallback to Dorar Hadith API for any Arabic religious phrase
        if (isAr) {
            searchDorarHadith(question)?.let { return it }
        }

        return if (isAr) {
            "🔍 لم أجد نتيجة مباشرة مطابقة لعبارة البحث. جرّب صياغة السؤال بكلمات أوضح (مثل: «أول من أسلم من النساء» أو «صلاة الوتر» أو نص الحديث مباشرة)."
        } else {
            "🔍 No exact result found. Try rephrasing with clearer keywords."
        }
    }
}
