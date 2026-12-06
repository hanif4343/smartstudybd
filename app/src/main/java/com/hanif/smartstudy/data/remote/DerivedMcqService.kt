package com.hanif.smartstudy.data.remote

import com.hanif.smartstudy.data.model.AiApiKeys
import com.hanif.smartstudy.data.model.QuestionItem
import com.hanif.smartstudy.util.TechniqueAiClient
import org.json.JSONObject
import java.text.Normalizer

/**
 * Written সাব-প্রশ্ন থেকে Model Test-এর জন্য MCQ বানানো।
 *
 * AI (Groq → Mistral → Cerebras → Gemini, TechniqueAiClient) স্মার্ট প্রশ্ন গঠন +
 * কাছাকাছি-ভুল অপশন সাজায়; কিন্তু AI-র আউটপুট সরাসরি টেস্টে যায় না —
 * validate() পাস করলেই DerivedMcq হয়। যাচাই ব্যর্থ হলে null (প্রশ্ন বাদ)।
 */
data class DerivedMcq(
    val sourceQuestionId: String,
    val question: String,
    val options: List<String>,
    val correctIndex: Int
)

object DerivedMcqService {

    private val NON_CONVERTIBLE = listOf(
        "প্যারাগ্রাফ", "paragraph", "রচনা", "ভাব সম্প্রসারণ", "ভাব-সম্প্রসারণ", "সারমর্ম",
        "পত্র লিখন", "অনুচ্ছেদ", "বাক্য রচনা", "বাক্য গঠন", "সমাধান করুন", "প্রমাণ কর"
    )

    /**
     * MCQ-র সঠিক অপশন হিসেবে ব্যবহারযোগ্য উত্তর-অংশ।
     * বাগধারা: "(অর্থ): বাক্য" → অর্থ; phrases: "অর্থ — বাক্য" → অর্থ।
     */
    fun effectiveAnswer(q: QuestionItem): String {
        val a = q.answer.trim()
        if (a.startsWith("(")) {
            val end = a.indexOf(')')
            if (end > 1) return a.substring(1, end).trim()
        }
        val dash = a.indexOf(" — ")
        if (dash > 0) return a.substring(0, dash).trim()
        return a
    }

    /** AI ডাকার আগেই বাদ: লম্বা উত্তর/রচনামূলক প্রশ্ন MCQ হয় না */
    fun isConvertibleCandidate(q: QuestionItem): Boolean {
        if (!q.isWritten()) return false
        if (q.question.isBlank() || q.answer.isBlank()) return false
        if (effectiveAnswer(q).length > 120) return false
        val text = (q.groupHeading + " " + q.question).lowercase()
        if (NON_CONVERTIBLE.any { text.contains(it.lowercase()) }) return false
        return true
    }

    /** Ok = তৈরি হয়েছে; Skip = স্থায়ীভাবে হবে না (আবার AI ডাকার দরকার নেই); Retry = সাময়িক ব্যর্থতা */
    sealed interface DeriveResult {
        data class Ok(val mcq: DerivedMcq) : DeriveResult
        data object Skip : DeriveResult
        data object Retry : DeriveResult
    }

    suspend fun generate(q: QuestionItem, keys: AiApiKeys): DerivedMcq? =
        (generateResult(q, keys) as? DeriveResult.Ok)?.mcq

    suspend fun generateResult(q: QuestionItem, keys: AiApiKeys): DeriveResult {
        if (!isConvertibleCandidate(q)) return DeriveResult.Skip
        if (!keys.hasAnyKey()) return DeriveResult.Retry
        val raw = TechniqueAiClient.ask(keys, buildPrompt(q), maxTokens = 500) ?: return DeriveResult.Retry
        if (raw.contains("\"convertible\"") && raw.contains("false") && !raw.contains("\"options\"")) {
            return DeriveResult.Skip
        }
        // যাচাই ব্যর্থ = সাময়িক (AI পরের বার ঠিক করতে পারে) — স্থায়ী Skip নয়
        return validate(q, raw)?.let { DeriveResult.Ok(it) } ?: DeriveResult.Retry
    }

    private fun buildPrompt(q: QuestionItem): String = """
তুমি বাংলাদেশের চাকরি-পরীক্ষার প্রশ্ন-বিশেষজ্ঞ। নিচের Written সাব-প্রশ্নটাকে একটা MCQ বানাও।

বিষয়: ${q.subject}
টপিক: ${q.subTopic}
গ্রুপ নির্দেশ (heading): ${q.groupHeading}
Written সাব-প্রশ্ন: ${q.question}
সঠিক উত্তর: ${effectiveAnswer(q)}

নিয়ম:
1. প্রশ্নটা পূর্ণ আকারে গঠন করো — heading + সাব-প্রশ্ন মিলিয়ে। যেমন কারকের ক্ষেত্রে বাক্যের লক্ষ্য-শব্দ ধরে "এখানে 'X' কোন কারকে কোন বিভক্তি?" আকারে লিখবে। শুধু সাব-প্রশ্নটা বসিয়ে দিলে হবে না।
2. ঠিক ৪টা অপশন দাও। সঠিক অপশনটা হুবহু উপরের "সঠিক উত্তর" হতে হবে।
3. বাকি ৩টা ভুল অপশন হতে হবে প্রশ্নের সাথে সামঞ্জস্যপূর্ণ কাছাকাছি-ভুল: একই ধরনের শব্দ/রূপ/শ্রেণি, সাধারণ ভুল ধারণা থেকে আসা। এলোমেলো অন্য উত্তর বসাবে না। অন্য কোনো অপশন যেন সঠিক না হয়।
4. প্রশ্নটা MCQ করা না গেলে (রচনা, প্যারাগ্রাফ, বাক্য বানানো ইত্যাদি) convertible=false দাও।
5. বিষয়ভিত্তিক অপশন-নিয়ম (ভুল অপশন বানান-কাছাকাছি নয়, প্রাসঙ্গিক হবে — যেন সহজে আন্দাজে ধরা না যায়):
${subjectSkill(q)}
6. শুধু JSON দাও, অন্য কিছু নয়:
{"convertible":true,"question":"...","options":["...","...","...","..."],"correctIndex":0}
""".trimIndent()

    private val SAMAS_NAMES = listOf(
        "দ্বন্দ্ব", "কর্মধারয়", "তৎপুরুষ", "বহুব্রীহি", "দ্বিগু", "অব্যয়ীভাব",
        "মধ্যপদলোপী বহুব্রীহি", "মধ্যপদলোপী কর্মধারয়", "উপপদ তৎপুরুষ", "নঞ তৎপুরুষ",
        "উপমান কর্মধারয়", "উপমিত কর্মধারয়", "রূপক কর্মধারয়", "ষষ্ঠী তৎপুরুষ", "অলুক তৎপুরুষ"
    )
    private val KARAK_NAMES = listOf("কর্তৃকারক", "কর্তা কারক", "কর্মকারক", "কর্ম কারক", "করণকারক", "করণ কারক",
        "সম্প্রদান", "অপাদান", "অধিকরণ", "সম্বন্ধ")
    private val BIVOKTI_NAMES = listOf("শূন্য", "১মা", "প্রথমা", "২য়া", "দ্বিতীয়া", "৩য়া", "তৃতীয়া", "৪র্থী", "চতুর্থী",
        "৫মী", "পঞ্চমী", "৬ষ্ঠী", "ষষ্ঠী", "৭মী", "সপ্তমী")

    /** বিষয়/ধরন অনুযায়ী অপশন বানানোর দক্ষতা — আসল পরীক্ষার MCQ ধাঁচ অনুসরণ করে */
    private fun subjectSkill(q: QuestionItem): String {
        val h = q.groupHeading
        val subj = q.subject
        return when {
            h.contains("সমাস") ->
                "সমাস: অপশন হবে আসল সমাসের নাম থেকে — দ্বন্দ্ব, কর্মধারয়, তৎপুরুষ, বহুব্রীহি, দ্বিগু, অব্যয়ীভাব (ও এদের প্রকার)। বানানো নাম (ত্রিগু, একগু, সাধারণ সমাস ইত্যাদি) একদম নয়। সঠিক উত্তরে ব্যাসবাক্য থাকলে অপশনগুলোতেও একই ধাঁচে ব্যাসবাক্য + (সমাসের নাম) রাখবে, ভুল অপশনে প্রাসঙ্গিক অন্য সমাসের নাম বসাবে।"
            h.contains("কারক") ->
                "কারক: অপশন হবে আসল কারক (কর্তৃ/কর্ম/করণ/সম্প্রদান/অপাদান/অধিকরণ/সম্বন্ধ) ও আসল বিভক্তি (শূন্য, ১মা–৭মী) দিয়ে। ভুল অপশনে হয় কারক বদলাবে নয় বিভক্তি বদলাবে — যেমন সঠিক 'কর্তৃকারকে শূন্য' হলে ভুল হবে 'কর্মকারকে শূন্য', 'করণে শূন্য', 'কর্তৃকারকে ৭মী'। 'একবচন/দ্বিবচন বিভক্তি' জাতীয় বানানো পরিভাষা নয়।"
            h.contains("বাগধারা") ->
                "বাগধারা: প্রশ্ন হবে '‘X’ বাগধারার অর্থ কোনটি?' সঠিক অপশন = দেওয়া অর্থ। ভুল অপশন: একটা আক্ষরিক অর্থ (শব্দ ধরে বোঝা অর্থ), একটা কাছাকাছি অর্থ, একটা বিপরীত/অন্য অর্থ — সবই অর্থ-বাক্যাংশ আকারে।"
            h.contains("বিপরীত") ->
                "বিপরীত শব্দ: ভুল অপশন হবে মূল শব্দের সমার্থক/কাছাকাছি অর্থের শব্দ বা একই শ্রেণির অন্য শব্দ — যেন অর্থ না জানলে আন্দাজে ধরা না যায়।"
            h.contains("সন্ধি") ->
                "সন্ধি: ভুল অপশনে সন্ধির অংশগুলো আসল শব্দাংশ দিয়ে বদলাবে (যেমন মৃৎ+ময়-এর বদলে মৃন+ময় জাতীয় প্রাসঙ্গিক ভুল), এলোমেলো অক্ষর নয়।"
            h.contains("এক কথায়") ->
                "এক কথায় প্রকাশ: ভুল অপশন হবে কাছাকাছি অর্থের আসল শব্দ — একই ক্ষেত্রের, যেন অর্থের সূক্ষ্ম পার্থক্য না জানলে ধরা কঠিন হয়।"
            h.contains("বানান") || h.contains("শুদ্ধ") ->
                "শুদ্ধ বানান: ভুল অপশন হবে একই শব্দের প্রচলিত ভুল বানানরূপ (এখানেই বানান-কাছাকাছি প্রাসঙ্গিক)।"
            h.contains("preposition", true) ->
                "Preposition: ভুল অপশন আসবে প্রচলিত preposition থেকে (of, for, to, in, on, at, by, with, from) — যেগুলো ওই verb/adjective-এর সাথে সাধারণত গুলিয়ে ফেলা হয়।"
            h.contains("verb", true) ->
                "Right form of verb: অপশন হবে একই verb-এর বিভিন্ন রূপ (take, takes, took, taking, taken, will take) — tense/structure অনুযায়ী প্রাসঙ্গিক রূপগুলো।"
            h.contains("Translate", true) ->
                "Translate: সঠিক বাক্যের পাশাপাশি ভুল বাক্যগুলোতে মাত্র একটা করে বদল থাকবে — tense, preposition, article বা শব্দের ক্রমে — যেন মনোযোগ না দিলে ধরা না যায়।"
            h.contains("phrases", true) || h.contains("phrase", true) ->
                "Phrases: প্রশ্ন হবে phrase-টির অর্থ কোনটি; ভুল অপশন হবে কাছাকাছি অর্থের phrase-অর্থ, আক্ষরিক অর্থসহ।"
            subj.contains("পাটিগণিত") || subj.contains("বীজগণিত") || subj.contains("জ্যামিতি") || subj.contains("গণিত") ->
                "গণিত: ভুল অপশন হবে সাধারণ হিসাব-ভুলের ফল — অনুপাত উল্টে ধরা, শতকরার ভিত্তি ভুল ধরা, এক ধাপ বাদ দেওয়া ইত্যাদি থেকে আসা সংখ্যা; একই একক ও একই আকারে (ভগ্নাংশ/দশমিক যেমন সঠিকটায়)। এলোমেলো সংখ্যা নয়।"
            subj.contains("বিষয়াবলি") || subj.contains("সাধারণ জ্ঞান") || subj.contains("সাহিত্য") ->
                "সাধারণ জ্ঞান: ভুল অপশন হবে একই শ্রেণির — সাল হলে কাছাকাছি সাল ও সংশ্লিষ্ট ঘটনার সাল, ব্যক্তি হলে একই ক্ষেত্র/যুগের ব্যক্তি, দেশ/স্থান হলে একই অঞ্চলের, পূর্ণরূপ হলে একটা শব্দ বদলে।"
            subj.contains("English", true) ->
                "English: ভুল অপশন হবে একই grammatical শ্রেণির — একই verb-এর রূপ, কাছাকাছি preposition, বা সমার্থক শব্দের ভুল প্রয়োগ।"
            else ->
                "সাধারণ: ভুল অপশন হবে সঠিক উত্তরের একই শ্রেণি ও একই আকারের, প্রাসঙ্গিক কিন্তু ভুল — যেন বিষয় না জানলে আন্দাজে ধরা না যায়।"
        }
    }

    private fun norm(s: String): String =
        Normalizer.normalize(s, Normalizer.Form.NFC).lowercase()
            .replace(Regex("[\\s]+"), " ")
            .replace(Regex("\\s*\\+\\s*"), "+")
            .trim().trim('.', '।', ',', ';', ':')

    /** যাচাই: JSON ঠিক আছে কিনা, অপশন ৪টা আলাদা কিনা, সঠিক অপশন আসল উত্তরের সাথে মেলে কিনা, প্রশ্ন পূর্ণ কিনা */
    fun validate(q: QuestionItem, raw: String): DerivedMcq? {
        val jsonText = raw.substringAfter('{', "").let { if (it.isBlank()) raw else "{$it" }
            .substringBeforeLast('}') + "}"
        val obj = runCatching { JSONObject(jsonText) }.getOrNull() ?: return null
        if (!obj.optBoolean("convertible", false)) return null
        val question = obj.optString("question").trim()
        if (question.length < 8) return null
        val arr = obj.optJSONArray("options") ?: return null
        if (arr.length() != 4) return null
        val options = (0 until 4).map { arr.optString(it).trim() }
        if (options.any { it.isBlank() || it.length > 130 }) return null
        if (options.map { norm(it) }.distinct().size != 4) return null
        val correctIndex = obj.optInt("correctIndex", -1)
        if (correctIndex !in 0..3) return null
        if (norm(options[correctIndex]) != norm(effectiveAnswer(q))) return null
        // বানানো পরিভাষা ঠেকানো: সমাস/কারকে অপশনের নাম আসল তালিকা থেকে হতে হবে
        if (q.groupHeading.contains("সমাস")) {
            if (options.any { opt -> SAMAS_NAMES.none { opt.contains(it) } }) return null
        }
        if (q.groupHeading.contains("কারক")) {
            if (options.any { opt ->
                KARAK_NAMES.none { opt.contains(it) } || BIVOKTI_NAMES.none { opt.contains(it) }
            }) return null
        }
        // প্রশ্নে মূল সাব-প্রশ্নের অন্তত একটা মূল শব্দ থাকতে হবে (fill-blank হলে শূন্যস্থান)
        val coreWords = q.question.split(Regex("[\\s,;:.।]+")).filter { it.length >= 3 }
        val hasCore = question.contains("___") || question.contains("_") ||
            coreWords.any { question.contains(it) }
        if (!hasCore) return null
        return DerivedMcq(q.id, question, options, correctIndex)
    }

    /** DerivedMcq → Model Test ইঞ্জিনে ব্যবহারযোগ্য MCQ QuestionItem */
    fun toQuestionItem(q: QuestionItem, d: DerivedMcq): QuestionItem = q.copy(
        id = "DMQ-" + q.id,
        question = d.question,
        optionA = d.options[0], optionB = d.options[1],
        optionC = d.options[2], optionD = d.options[3],
        answer = d.options[d.correctIndex],
        questionType = "mcq",
        groupId = "", groupHeading = "", formatStyle = "",
        answerState = com.hanif.smartstudy.data.model.AnswerState.Unanswered
    )
}
