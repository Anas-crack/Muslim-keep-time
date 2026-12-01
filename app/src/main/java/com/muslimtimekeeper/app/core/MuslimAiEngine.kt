package com.muslimtimekeeper.app.core

data class AiKnowledgeEntry(
    val keywords: List<String>,
    val answerAr: String,
    val answerEn: String
)

/**
 * مسلم AI (Muslim AI) — Simple, fast, 100% offline Islamic Q&A & Hadith verification assistant.
 * Grounded strictly in verified Quranic verses and authentic Hadith references (never fabricates rulings).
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

    private val knowledgeBase: List<AiKnowledgeEntry> = listOf(
        // Greetings
        AiKnowledgeEntry(
            listOf("السلام", "اهلا", "مرحبا", "ازيك", "hello", "hi", "salam"),
            "وعليكم السلام ورحمة الله وبركاته! أهلاً بك في «مسلم AI» 🤖\nيمكنك سؤالي عن أحكام الصلاة والوضوء والصيام والزكاة والأذكار، أو التحقق من صحة الأحاديث المشهورة.",
            "Wa Alaikum Assalam! Welcome to Muslim AI. Ask me about prayer, wudu, fasting, adhkar, or verifying famous Hadiths."
        ),
        // Pillars of Islam & Iman
        AiKnowledgeEntry(
            listOf("اركان الاسلام", "اركان الايمان", "الاحسان", "حديث جبريل", "pillars"),
            "🕌 أركان الإسلام خمسة (رواه البخاري ومسلم عن ابن عمر رضي الله عنهما):\n1. شهادة أن لا إله إلا الله وأن محمداً رسول الله\n2. إقام الصلاة\n3. إيتاء الزكاة\n4. صوم رمضان\n5. حج البيت لمن استطاع إليه سبيلاً.\n\n✨ وأركان الإيمان ستة (حديث جبريل في صحيح مسلم): الإيمان بالله، وملائكته، وكتبه، ورسله، واليوم الآخر، والقدر خيره وشره.",
            "The 5 Pillars of Islam: Shahadah, Prayer, Zakah, Fasting Ramadan, and Hajj (Bukhari & Muslim). The 6 Pillars of Iman: Belief in Allah, Angels, Books, Messengers, Last Day, and Qadar (Sahih Muslim)."
        ),
        // Wudu & Nullifiers
        AiKnowledgeEntry(
            listOf("الوضوء", "نواقض الوضوء", "شروط الوضوء", "التيمم", "wudu"),
            "💧 فروض الوضوء (سورة المائدة: آية 6): غسل الوجه (مع المضمضة والاستنشاق)، وغسل اليدين إلى المرفقين، ومسح الرأس (مع الأذنين)، وغسل الرجلين إلى الكعبين، والترتيب.\n\n⚠️ نواقض الوضوء: الخارج من السبيلين، النوم العميق المستغرق، زوال العقل، وأكل لحم الإبل (رواه مسلم عن جابر بن سمرة).",
            "Obligatory acts of Wudu (Quran 5:6): washing face, arms to elbows, wiping head, and washing feet to ankles."
        ),
        // Witr & Sunnah Rawatib
        AiKnowledgeEntry(
            listOf("الوتر", "صلاه الوتر", "السنن الرواتب", "الرواتب", "witr", "sunnah"),
            "🌙 صلاة الوتر: سُنّة مؤكدة حثّ عليها النبي ﷺ وقال: «إن الله وتر يحب الوتر فأوتروا يا أهل القرآن» (رواه أبو داود والترمذي وصححه الألباني). وقتها من بعد صلاة العشاء حتى أذان الفجر، وأقلها ركعة واحدة.\n\n🕌 السنن الرواتب (12 ركعة في اليوم والليلة): 2 قبل الفجر، 4 قبل الظهر و2 بعدها، 2 بعد المغرب، 2 بعد العشاء. قال ﷺ: «من صلى اثنتي عشرة ركعة في يوم وليلة بُني له بهن بيت في الجنة» (رواه مسلم عن أم حبيبة رضي الله عنها).",
            "Witr is a strongly emphasized Sunnah between Isha and Fajr (min 1 rak'ah). The 12 daily Sunnah Rawatib earn a house in Paradise (Sahih Muslim)."
        ),
        // Duha & Qiyam
        AiKnowledgeEntry(
            listOf("الضحي", "صلاه الضحي", "قيام الليل", "التهجد", "duha", "qiyam"),
            "☀️ صلاة الضحى: وقتها بعد شروق الشمس بـ 15 دقيقة وحتى قبل الظهر بـ 10 دقائق، أقلها ركعتان. قال ﷺ: «يُصبح على كل سُلامى من أحدكم صدقة... ويجزئ من ذلك ركعتان يركعهما من الضحى» (رواه مسلم عن أبي ذر).\n\n🌌 قيام الليل: أفضل الصلاة بعد الفريضة (رواه مسلم)، ووقته بعد العشاء إلى الفجر وأفضله الثلث الأخير من الليل.",
            "Duha starts ~15 min after sunrise until ~10 min before Dhuhr (min 2 rak'ahs, Sahih Muslim). Night prayer (Qiyam) is the best voluntary prayer."
        ),
        // Salawat on the Prophet
        AiKnowledgeEntry(
            listOf("الصلاه علي النبي", "صلاه علي النبي", "صلوات", "صل علي محمد", "salawat"),
            "💚 فضل الصلاة على النبي ﷺ:\n1. عن أبي هريرة رضي الله عنه قال رسول الله ﷺ: «من صلّى عليّ واحدة صلّى الله عليه عشراً» (رواه مسلم).\n2. عن عبد الله بن مسعود رضي الله عنه: «أولى الناس بي يوم القيامة أكثرهم عليّ صلاة» (رواه الترمذي وحسّنه الألباني).\n3. وفي يوم الجمعة: «فأكثروا عليّ من الصلاة فيه، فإن صلاتكم معروضة عليّ» (رواه أبو داود والنسائي).",
            "Narrated by Abu Hurairah (RA): Whoever sends blessings upon me once, Allah sends ten upon him (Sahih Muslim)."
        ),
        // Friday & Surah Al-Kahf
        AiKnowledgeEntry(
            listOf("الجمعه", "سوره الكهف", "الكهف", "ساعه الاجابه", "friday", "kahf"),
            "🕌 سنن يوم الجمعة:\n• الغُسل والتطيب ولبس أحسن الثياب والتبكير للمسجد.\n• قراءة سورة الكهف: «من قرأ سورة الكهف في يوم الجمعة أضاء له من النور ما بين الجمعتين» (رواه الحاكم والبيهقي وصححه الألباني).\n• الإكثار من الصلاة على النبي ﷺ، وتحري ساعة الاستجابة (أرجحها آخر ساعة قبل المغرب).",
            "Friday Sunnahs: Ghusl, reciting Surah Al-Kahf, increasing Salawat, and making Dua in the last hour before Maghrib."
        ),
        // Fasting & Ramadan
        AiKnowledgeEntry(
            listOf("الصيام", "رمضان", "مبطلات الصيام", "عرفه", "عاشوراء", "الاثنين والخميس", "ليله القدر", "fasting", "ramadan"),
            "🌙 أحكام الصيام وفضله:\n• مبطلات الصيام: الأكل والشرب عمداً، والجماع، والقيء عمداً. أما من أكل أو شرب ناسياً فليُتم صومه فإنما أطعمه الله وسقاه (متفق عليه).\n• صيام يوم عرفة: «يكفر السنة الماضية والباقية» (رواه مسلم).\n• صيام عاشوراء: «يكفر السنة الماضية» (رواه مسلم).\n• صيام الاثنين والخميس: «تُعرض الأعمال يوم الاثنين والخميس فأحب أن يُعرض عملي وأنا صائم» (رواه الترمذي).",
            "Eating/drinking forgetfully does NOT break your fast (Bukhari & Muslim). Fasting Arafah expiates 2 years of minor sins (Sahih Muslim)."
        ),
        // Parents & Good Character
        AiKnowledgeEntry(
            listOf("بر الوالدين", "الوالدين", "امي", "ابي", "صله الرحم", "الغيبه", "النميمه", "الصدق", "parents"),
            "❤️ بر الوالدين: قرنه الله بالتوحيد في القرآن: ﴿وَقَضَىٰ رَبُّكَ أَلَّا تَعْبُدُوا إِلَّا إِيَّاهُ وَبِالْوَالِدَيْنِ إِحْسَانًا﴾ (الإسراء: 23). وعن أبي هريرة رضي الله عنه: سُئل النبي ﷺ: من أحق الناس بحسن صحابتي؟ قال: «أمك» ثلاثاً، ثم قال: «أبوك» (متفق عليه).\n\n🤝 وحسن الخلق أثقل شيء في ميزان المؤمن يوم القيامة (رواه أبو داود والترمذي وصححه الألباني).",
            "Kindness to parents is paired with worship of Allah (Quran 17:23). The Prophet ﷺ prioritized the mother three times, then the father (Bukhari & Muslim)."
        ),
        // Famous Hadith Verification — Authentic!
        AiKnowledgeEntry(
            listOf("انما الاعمال بالنيات", "الاعمال بالنيات", "نية"),
            "✅ حديث صحيح متفق عليه (أول حديث في صحيح البخاري ورواه مسلم):\nعن عمر بن الخطاب رضي الله عنه قال: سمعت رسول الله ﷺ يقول: «إنما الأعمال بالنيات، وإنما لكل امرئ ما نوى...».",
            "Authentic (Sahih, Bukhari & Muslim), narrated by Umar ibn al-Khattab (RA)."
        ),
        AiKnowledgeEntry(
            listOf("خيركم من تعلم القران", "تعلم القران وعلمه"),
            "✅ حديث صحيح (رواه البخاري):\nعن عثمان بن عفان رضي الله عنه عن النبي ﷺ قال: «خيركم من تعلّم القرآن وعلّمه».",
            "Authentic (Sahih al-Bukhari), narrated by Uthman ibn Affan (RA)."
        ),
        AiKnowledgeEntry(
            listOf("من سلك طريقا يلتمس فيه علما", "طلب العلم", "طريقا للعلم"),
            "✅ حديث صحيح (رواه مسلم):\nعن أبي هريرة رضي الله عنه قال رسول الله ﷺ: «ومن سلك طريقاً يلتمس فيه علماً سهّل الله له به طريقاً إلى الجنة».",
            "Authentic (Sahih Muslim), narrated by Abu Hurairah (RA)."
        ),
        // Famous Hadith Verification — WEAK / FABRICATED warnings!
        AiKnowledgeEntry(
            listOf("اطلبوا العلم ولو في الصين", "ولو بالصين", "الصين"),
            "⚠️ تنبيه مهم (حديث ضعيف جداً / باطل):\nعبارة «اطلبوا العلم ولو بالصين» لا تصح عن النبي ﷺ (حكم عليها ابن الجوزي بالوضع وضعّفها الألباني جداً).\n\n✅ والبديل الصحيح في فضل العلم: «طلب العلم فريضة على كل مسلم» (رواه ابن ماجه وصححه الألباني)، وحديث مسلم: «من سلك طريقاً يلتمس فيه علماً سهّل الله له به طريقاً إلى الجنة».",
            "Warning: 'Seek knowledge even in China' is NOT an authentic Hadith (very weak/fabricated). Use the authentic Sahih Muslim Hadith instead."
        ),
        AiKnowledgeEntry(
            listOf("النظافه من الايمان", "النظافة من الايمان"),
            "⚠️ تنبيه (لا يصح كحديث مرفوع بهذا اللفظ):\nعبارة «النظافة من الإيمان» ليست حديثاً صحيحاً بهذا اللفظ.\n\n✅ والبديل الصحيح في صحيح مسلم عن أبي مالك الأشعري رضي الله عنه: قال رسول الله ﷺ: «الطُّهور شَطرُ الإيمان».",
            "Note: 'Cleanliness is from faith' is not an authentic Hadith with that exact wording. The authentic Hadith in Sahih Muslim is: 'Purity (At-Tuhur) is half of faith.'"
        ),
        AiKnowledgeEntry(
            listOf("اختلاف امتي رحمه", "اختلاف الامه"),
            "⚠️ تنبيه (لا أصل له عن النبي ﷺ):\nعبارة «اختلاف أمتي رحمة» قال عنها المحدّثون (كالسبكي والألباني): لا أصل لها ولا تصح عن النبي ﷺ.",
            "Warning: 'Difference of my Ummah is a mercy' has no authentic chain to the Prophet ﷺ."
        ),
        AiKnowledgeEntry(
            listOf("الساكت عن الحق شيطان اخرس", "شيطان اخرس"),
            "ℹ️ توضيح:\nعبارة «الساكت عن الحق شيطان أخرس» ليست حديثاً نبوياً، وإنما هي من كلام الإمام أبي علي الدقاق رحمه الله.\n\n✅ والبديل الصحيح في صحيح مسلم: «من رأى منكم منكراً فليغيره بيده، فإن لم يستطع فبلسانه، فإن لم يستطع فبقلبه وذلك أضعف الإيمان».",
            "Clarification: This is a scholarly saying, not a Prophetic Hadith. The authentic Hadith on enjoining good is in Sahih Muslim."
        ),
        AiKnowledgeEntry(
            listOf("تفاءلوا بالخير تجدوه", "تفائلوا بالخير"),
            "ℹ️ توضيح:\nعبارة «تفاءلوا بالخير تجدوه» ليست حديثاً ثابتاً بهذا اللفظ، لكن معناها جميل.\n\n✅ والبديل الصحيح في الصحيحين (البخاري ومسلم) عن أنس رضي الله عنه: «لا عدوى ولا طيرة، ويعجبني الفأل» قالوا: وما الفأل؟ قال: «الكلمة الطيبة».",
            "Clarification: The exact wording is not a Hadith, though the Prophet ﷺ loved optimism (Al-Fa'l) as narrated in Bukhari & Muslim."
        ),
        // Study & Exam Duas
        AiKnowledgeEntry(
            listOf("المذاكره", "الامتحان", "الحفظ", "النسيان", "دعاء المذاكره", "exam", "study"),
            "📚 أدعية نافعة للمذاكرة والامتحانات:\n1. «اللهم لا سهل إلا ما جعلته سهلاً، وأنت تجعل الحزن إذا شئت سهلاً» (صححه الألباني في السلسلة الصحيحة).\n2. ﴿رَّبِّ زِدْنِي عِلْمًا﴾ (سورة طه: 114).\n3. «اللهم إني أسألك علماً نافعاً، ورزقاً طيباً، وعملاً متقبلاً» (رواه ابن ماجه).\n4. وعند النسيان: ﴿وَاذْكُر رَّبَّكَ إِذَا نَسِيتَ﴾.",
            "Beneficial Duas for studying: 'Allahumma la sahla illa ma ja'altahu sahla' & 'Rabbi zidni ilma' (Quran 20:114)."
        ),
        // Ayat al-Kursi & Adhkar
        AiKnowledgeEntry(
            listOf("ايه الكرسي", "سيد الاستغفار", "الباقيات الصالحات", "الاستغفار", "اذكار"),
            "✨ من أعظم الأذكار الثابتة:\n• آية الكرسي: من قرأها دبر كل صلاة لم يمنعه من دخول الجنة إلا الموت (النسائي)، ومن قرأها عند النوم لا يزال عليه من الله حافظ (البخاري).\n• سيد الاستغفار: من قالها موقناً بها حين يصبح أو يمسي فمات دخل الجنة (البخاري).\n• الباقيات الصالحات: «سبحان الله، والحمد لله، ولا إله إلا الله، والله أكبر» أحب الكلام إلى الله (مسلم).",
            "Ayat al-Kursi after prayers & before sleep (Bukhari/Nasa'i), Sayyidul Istighfar (Bukhari), and Al-Baqiyat As-Salihat (Sahih Muslim)."
        )
    )

    fun answer(question: String, isAr: Boolean): String {
        val norm = normalize(question)
        if (norm.length < 2) {
            return if (isAr) "اكتب سؤالك الديني أو نص الحديث الذي تريد التحقق منه، وسأجيبك فورًا بإذن الله."
            else "Type your Islamic question or Hadith to verify."
        }

        var bestScore = 0
        var bestEntry: AiKnowledgeEntry? = null
        val qWords = norm.split(Regex("\\s+")).filter { it.length >= 2 }

        for (entry in knowledgeBase) {
            var score = 0
            for (kw in entry.keywords) {
                val nKw = normalize(kw)
                if (norm.contains(nKw)) {
                    score += 10 + nKw.length
                } else {
                    for (w in qWords) {
                        if (nKw.contains(w) && w.length >= 3) score += 3
                    }
                }
            }
            if (score > bestScore) {
                bestScore = score
                bestEntry = entry
            }
        }

        if (bestEntry != null && bestScore >= 6) {
            return if (isAr) bestEntry.answerAr else bestEntry.answerEn
        }

        return if (isAr) {
            "🤖 لم أجد إجابة موثّقة مطابقة تمامًا لهذا السؤال في قاعدتي المحلية، ولا أفتي بغير علم أو دليل.\n\n" +
                "📌 يمكنك سؤالي عن: (أركان الإسلام والإيمان، الوضوء ونواقضه، صلاة الوتر والرواتب والضحى، فضل الصلاة على النبي، سنن الجمعة، الصيام ومبطلاته، بر الوالدين، أدعية المذاكرة، أو التحقق من صحة الأحاديث المشهورة).\n\n" +
                "وللمسائل الفقهية الخاصة أو تخريج حديث غير موجود هنا، يُنصح بمراجعة موقع الدرر السنية أو دار الإفتاء."
        } else {
            "I don't have a verified offline answer for that specific question and won't guess on religious rulings. Try asking about prayer, wudu, fasting, Salawat, Duha, Witr, or famous Hadiths, or consult a trusted scholar."
        }
    }
}
