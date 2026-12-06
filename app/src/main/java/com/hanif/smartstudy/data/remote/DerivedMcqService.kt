package com.hanif.smartstudy.data.remote

import com.hanif.smartstudy.data.model.AiApiKeys
import com.hanif.smartstudy.data.model.QuestionItem
import com.hanif.smartstudy.util.TechniqueAiClient
import org.json.JSONObject
import java.text.Normalizer

/**
 * Written সাব-প্রশ্ন থেকে টেস্টের জন্য MCQ বানানো।
 *
 * AI (Groq → Mistral → Cerebras → Gemini, TechniqueAiClient) স্মার্ট প্রশ্ন গঠন +
 * প্রাসঙ্গিক ভুল অপশন সাজায়; কিন্তু সঠিক উত্তর AI বসায় না — অ্যাপ নিজে DB-র
 * আসল উত্তর বসায়, তাই AI উত্তর বদলে দিলে যাচাই ফেল হওয়ার পথ বন্ধ।
 * যাচাই পাস করলেই DerivedMcq হয়; ব্যর্থ হলে কারণসহ একবার মেরামতের চেষ্টা হয়।
 */
data class DerivedMcq(
    val sourceQuestionId: String,
    val question: String,
    val options: List<String>,
    val correctIndex: Int
)

object DerivedMcqService {

    private val NON_CONVERTIBLE_LONG = listOf(
        "প্যারাগ্রাফ", "paragraph", "write a paragraph", "write paragraph",
        "ভাব সম্প্রসারণ", "ভাব-সম্প্রসারণ", "ভাবসম্প্রসারণ", "সারমর্ম",
        "পত্র লিখন", "অনুচ্ছেদ", "প্রমাণ কর", "essay"
    )

    /** উত্তরের প্রথম অর্থবহ অংশ — বাগধারার বাক্য/উদাহরণ অংশ বাদ */
    private fun answerSegment(q: QuestionItem): String {
        var a = q.answer.trim()
        if (a.startsWith("(")) {
            val end = a.indexOf(')')
            if (end > 1) return a.substring(1, end).trim()
        }
        var cut = a.length
        for (marker in listOf("\n", "বাক্য:", "বাক্য :", "উদাহরণ:", " — ", " – ")) {
            val idx = a.indexOf(marker)
            if (idx > 0) cut = minOf(cut, idx)
        }
        a = a.substring(0, cut).trim().trim(':', '：')
        return a
    }

    /** "শুধু / মাত্র" জাতীয় বিকল্প উত্তর — প্রতিটা আলাদা বিকল্প */
    private fun answerAlternatives(segment: String): List<String> {
        val parts = segment.split(Regex("\\s+/\\s+")).map { it.trim() }.filter { it.isNotBlank() }
        return if (parts.size > 1 && parts.all { it.length <= 40 }) parts else listOf(segment)
    }

    /** MCQ-র সঠিক অপশন হিসেবে ব্যবহারযোগ্য উত্তর */
    fun effectiveAnswer(q: QuestionItem): String =
        answerAlternatives(answerSegment(q)).firstOrNull()?.trim().orEmpty()

    private fun allAnswerAlternatives(q: QuestionItem): List<String> =
        answerAlternatives(answerSegment(q))

    /** AI ডাকার আগেই বাদ: লম্বা উত্তর/রচনামূলক প্রশ্ন MCQ হয় না */
    fun isConvertibleCandidate(q: QuestionItem): Boolean {
        if (!q.isWritten()) return false
        if (q.question.isBlank() || q.answer.isBlank()) return false
        if (effectiveAnswer(q).length > 120) return false
        val h = q.groupHeading.lowercase()
        val text = (h + " " + q.question).lowercase()
        // অর্থসহ বাক্য/বাগধারা: বাক্য অংশ বাদ দিয়ে অর্থটা MCQ হয়
        val meaningConvertible = h.contains("বাগধারা") || h.contains("অর্থসহ") ||
            h.contains("phrase") || h.contains("phrases")
        if (!meaningConvertible &&
            (h.contains("বাক্য রচনা") || h.contains("বাক্য গঠন") ||
                h.contains("make sentence") || h.contains("make sentences"))
        ) return false
        if (NON_CONVERTIBLE_LONG.any { text.contains(it.lowercase()) }) return false
        return true
    }

    /** Ok = তৈরি হয়েছে; Skip = স্থায়ীভাবে হবে না; Retry = সাময়িক ব্যর্থতা */
    sealed interface DeriveResult {
        data class Ok(val mcq: DerivedMcq) : DeriveResult
        data object Skip : DeriveResult
        data object Retry : DeriveResult
    }

    suspend fun generate(q: QuestionItem, keys: AiApiKeys): DerivedMcq? =
        (generateResult(q, keys) as? DeriveResult.Ok)?.mcq

    suspend fun generateResult(q: QuestionItem, keys: AiApiKeys): DeriveResult {
        if (!isConvertibleCandidate(q)) return DeriveResult.Skip
        // কারক: নিয়ম নির্দিষ্ট — AI ছাড়াই নির্ভরযোগ্যভাবে বানানো যায়
        karakFallback(q)?.let { return DeriveResult.Ok(it) }
        if (!keys.hasAnyKey()) return DeriveResult.Retry
        val raw = TechniqueAiClient.ask(keys, buildPrompt(q), maxTokens = 1600)
            ?: return DeriveResult.Retry
        val first = validateDetailed(q, raw)
        first.mcq?.let { return DeriveResult.Ok(it) }
        if (first.skip) return DeriveResult.Skip
        // যাচাই ব্যর্থ হলে কারণ জানিয়ে একবার মেরামতের চেষ্টা
        val raw2 = TechniqueAiClient.ask(keys, buildRepairPrompt(q, raw, first.reason), maxTokens = 1600)
            ?: return DeriveResult.Retry
        val second = validateDetailed(q, raw2)
        second.mcq?.let { return DeriveResult.Ok(it) }
        return if (second.skip) DeriveResult.Skip else DeriveResult.Retry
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
2. শুধু ৩টা ভুল অপশন দাও। সঠিক উত্তরটা অপশনে দেবে না — অ্যাপ নিজে সঠিক অপশন বসাবে।
3. ভুল অপশন হতে হবে প্রশ্নের সাথে সামঞ্জস্যপূর্ণ কাছাকাছি-ভুল: একই ধরনের শব্দ/রূপ/শ্রেণি, সাধারণ ভুল ধারণা থেকে আসা। এলোমেলো অন্য উত্তর বসাবে না। অন্য কোনো অপশন যেন সঠিক না হয়।
4. প্রশ্নটা MCQ করা না গেলে (রচনা, প্যারাগ্রাফ, বাক্য বানানো ইত্যাদি) convertible=false দাও।
5. বিষয়ভিত্তিক অপশন-নিয়ম (ভুল অপশন বানান-কাছাকাছি নয়, প্রাসঙ্গিক হবে — যেন সহজে আন্দাজে ধরা না যায়):
${subjectSkill(q)}
6. শুধু JSON দাও, অন্য কিছু নয়:
{"convertible":true,"question":"...","distractors":["...","...","..."]}
""".trimIndent()

    private fun buildRepairPrompt(q: QuestionItem, previousRaw: String, reason: String): String = """
আগের উত্তরটা যাচাইয়ে ব্যর্থ হয়েছে। কারণ: $reason

আগের উত্তর:
$previousRaw

নিচের Written সাব-প্রশ্নের জন্য আবার ঠিক করে দাও।
গ্রুপ নির্দেশ (heading): ${q.groupHeading}
Written সাব-প্রশ্ন: ${q.question}
সঠিক উত্তর: ${effectiveAnswer(q)}
${subjectSkill(q)}

শুধু JSON দাও, অন্য কিছু নয়। ঠিক ৩টা ভুল অপশন দাও; সঠিক উত্তরটা ভুল অপশনের মধ্যে দেবে না:
{"convertible":true,"question":"...","distractors":["...","...","..."]}
""".trimIndent()

    private val SAMAS_NAMES = listOf(
        "দ্বন্দ্ব", "কর্মধারয়", "তৎপুরুষ", "বহুব্রীহি", "দ্বিগু", "অব্যয়ীভাব",
        "মধ্যপদলোপী বহুব্রীহি", "মধ্যপদলোপী কর্মধারয়", "উপপদ তৎপুরুষ", "নঞ তৎপুরুষ",
        "উপমান কর্মধারয়", "উপমিত কর্মধারয়", "রূপক কর্মধারয়", "ষষ্ঠী তৎপুরুষ", "অলুক তৎপুরুষ"
    )
    private val KARAK_STEMS = listOf("কর্তৃ", "কর্ম", "করণ", "সম্প্রদান", "অপাদান", "অধিকরণ", "সম্বন্ধ")
    private val BIVOKTI_STEMS = listOf(
        "শূন্য", "১মা", "প্রথমা", "২য়া", "দ্বিতীয়া", "৩য়া", "তৃতীয়া", "৪র্থী", "চতুর্থী",
        "৫মী", "পঞ্চমী", "৬ষ্ঠী", "ষষ্ঠী", "৭মী", "সপ্তমী"
    )

    /** বিষয়/ধরন অনুযায়ী অপশন বানানোর দক্ষতা — আসল পরীক্ষার MCQ ধাঁচ অনুসরণ করে */
    private fun subjectSkill(q: QuestionItem): String {
        val h = q.groupHeading
        val subj = q.subject
        return when {
            h.contains("সমাস") ->
                "সমাস: অপশন হবে আসল সমাসের নাম থেকে — দ্বন্দ্ব, কর্মধারয়, তৎপুরুষ, বহুব্রীহি, দ্বিগু, অব্যয়ীভাব (ও এদের প্রকার)। বানানো নাম (ত্রিগু, একগু, সাধারণ সমাস ইত্যাদি) একদম নয়। সঠিক উত্তরে ব্যাসবাক্য থাকলে ভুল অপশনেও একই ধাঁচে ব্যাসবাক্য + (সমাসের নাম) রাখবে, ভুল অপশনে প্রাসঙ্গিক অন্য সমাসের নাম বসাবে।"
            h.contains("কারক") ->
                "কারক: অপশন হবে আসল কারক ও আসল বিভক্তি দিয়ে — যেমন 'কর্মে শূন্য', 'করণে ৭মী', 'কর্তৃকারকে শূন্য'। ভুল অপশনে হয় কারক বদলাবে নয় বিভক্তি বদলাবে। 'একবচন/দ্বিবচন বিভক্তি' জাতীয় বানানো পরিভাষা নয়।"
            h.contains("বাগধারা") || h.contains("অর্থসহ") ->
                "বাগধারা: প্রশ্ন হবে '‘X’ বাগধারার অর্থ কোনটি?' ভুল অপশন: একটা আক্ষরিক অর্থ (শব্দ ধরে বোঝা অর্থ), একটা কাছাকাছি অর্থ, একটা বিপরীত/অন্য অর্থ — সবই অর্থ-বাক্যাংশ আকারে।"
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
                "Translate: ভুল বাক্যগুলোতে সঠিক বাক্যের তুলনায় মাত্র একটা করে বদল থাকবে — tense, preposition, article বা শব্দের ক্রমে — যেন মনোযোগ না দিলে ধরা না যায়।"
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

    /** তুলনার জন্য শক্ত normalization: বাংলা সংখ্যা, যতিচিহ্ন, ফাঁকা — সব এক আকারে */
    private fun norm(s: String): String {
        var t = Normalizer.normalize(s, Normalizer.Form.NFC).lowercase()
        t = t.map { ch -> if (ch in '০'..'৯') ('0' + (ch - '০')) else ch }.joinToString("")
        t = t.replace(Regex("(?<=\\d),(?=\\d)"), "")
        t = t.replace(Regex("\\s*\\+\\s*"), "+")
        t = t.replace(Regex("\\s*/\\s*"), "/")
        t = t.replace(Regex("[^\\p{L}\\p{M}\\p{N}+./-]"), " ")
        return t.replace(Regex("\\s+"), "")
    }

    private fun shuffledOptions(q: QuestionItem, correct: String, distractors: List<String>): List<String> =
        (distractors + correct).sortedBy { (q.id + "|" + it).hashCode() }

    private fun targetWords(q: QuestionItem): List<String> {
        val underlined = Regex("<u>(.*?)</u>", RegexOption.IGNORE_CASE).findAll(q.question)
            .map { it.groupValues[1].replace(Regex("<[^>]+>"), "").trim() }
            .filter { it.isNotBlank() }.toList()
        if (underlined.isNotEmpty()) return underlined
        val highlighted = Regex("_+([^_]+)_+").findAll(q.question)
            .map { it.groupValues[1].trim() }.filter { it.isNotBlank() }.toList()
        if (highlighted.isNotEmpty()) return highlighted
        val clean = q.question.replace(Regex("<[^>]+>"), " ")
            .replace("_", " ").replace("*", " ")
        return clean.split(Regex("[\\s,;:.।!?()\\[\\]{}'\"‘’“”]+"))
            .filter { it.length >= 3 }
    }

    private data class Validation(val mcq: DerivedMcq?, val reason: String, val skip: Boolean = false)

    private fun validateDetailed(q: QuestionItem, raw: String): Validation {
        val jsonText = TechniqueAiClient.extractJson(raw)
            ?: return Validation(null, "JSON পাওয়া যায়নি")
        val obj = runCatching { JSONObject(jsonText) }.getOrNull()
            ?: return Validation(null, "JSON পড়া যায়নি")
        if (!obj.optBoolean("convertible", false)) {
            return Validation(null, "convertible=false", skip = true)
        }
        val question = obj.optString("question").trim()
        if (question.length < 8) return Validation(null, "প্রশ্ন খুব ছোট")
        val correct = effectiveAnswer(q)
        val alternatives = allAnswerAlternatives(q).map { norm(it) }.toSet()
        val arr = obj.optJSONArray("distractors")
        val distractors: List<String> = if (arr != null) {
            (0 until arr.length()).map { arr.optString(it).trim() }
        } else {
            // পুরনো ধাঁচের options এলে সঠিকটা বাদ দিয়ে বাকিগুলো নেওয়া হয়
            val opts = obj.optJSONArray("options")
                ?: return Validation(null, "distractors নেই")
            (0 until opts.length()).map { opts.optString(it).trim() }
                .filter { norm(it) !in alternatives }
        }
        if (distractors.size != 3) return Validation(null, "ঠিক ৩টা ভুল অপশন নেই")
        if (distractors.any { it.isBlank() || it.length > 130 }) {
            return Validation(null, "ভুল অপশন ফাঁকা বা বেশি লম্বা")
        }
        if (distractors.map { norm(it) }.distinct().size != 3) {
            return Validation(null, "ভুল অপশনগুলো আলাদা নয়")
        }
        if (distractors.any { norm(it) in alternatives }) {
            return Validation(null, "ভুল অপশনের মধ্যে সঠিক উত্তর ঢুকে গেছে")
        }
        if (q.groupHeading.contains("সমাস")) {
            if (distractors.any { opt -> SAMAS_NAMES.none { opt.contains(it) } }) {
                return Validation(null, "সমাসের অপশনে আসল সমাসের নাম নেই")
            }
        }
        if (q.groupHeading.contains("কারক")) {
            if (distractors.any { opt ->
                    KARAK_STEMS.none { opt.contains(it) } || BIVOKTI_STEMS.none { opt.contains(it) }
                }
            ) return Validation(null, "কারকের অপশনে আসল কারক/বিভক্তি নেই")
        }
        val targets = targetWords(q)
        val hasCore = question.contains("___") ||
            targets.any { norm(question).contains(norm(it)) }
        if (targets.isNotEmpty() && !hasCore) {
            return Validation(null, "প্রশ্নে মূল সাব-প্রশ্নের শব্দ নেই")
        }
        val options = shuffledOptions(q, correct, distractors)
        return Validation(DerivedMcq(q.id, question, options, options.indexOf(correct)), "")
    }

    /** যাচাই: পাস করলে DerivedMcq, না হলে null */
    fun validate(q: QuestionItem, raw: String): DerivedMcq? = validateDetailed(q, raw).mcq

    /** প্রকাশিত (Muse-বানানো) derived MCQ যাচাই করে নিরাপদ আকারে ফেরত দেয় */
    fun sanitizeRemote(q: QuestionItem, d: DerivedMcq): DerivedMcq? {
        if (d.sourceQuestionId != q.id) return null
        if (d.question.length < 8 || d.options.size != 4) return null
        if (d.correctIndex !in 0..3) return null
        val options = d.options.map { it.trim() }
        if (options.any { it.isBlank() || it.length > 130 }) return null
        if (options.map { norm(it) }.distinct().size != 4) return null
        val alternatives = allAnswerAlternatives(q).map { norm(it) }.toSet()
        if (norm(options[d.correctIndex]) !in alternatives) return null
        val distractors = options.filterIndexed { i, _ -> i != d.correctIndex }
        if (distractors.any { norm(it) in alternatives }) return null
        if (q.groupHeading.contains("সমাস") &&
            distractors.any { opt -> SAMAS_NAMES.none { opt.contains(it) } }
        ) return null
        if (q.groupHeading.contains("কারক") &&
            distractors.any { opt ->
                KARAK_STEMS.none { opt.contains(it) } || BIVOKTI_STEMS.none { opt.contains(it) }
            }
        ) return null
        val correct = effectiveAnswer(q)
        val fixed = options.toMutableList().also { it[d.correctIndex] = correct }
        return DerivedMcq(q.id, d.question.trim(), fixed, d.correctIndex)
    }

    /** কারক: লক্ষ্য-শব্দ ও সঠিক উত্তর থেকে নিয়মমাফিক MCQ — AI ছাড়াই */
    private fun karakFallback(q: QuestionItem): DerivedMcq? {
        if (!q.groupHeading.contains("কারক")) return null
        val target = Regex("<u>(.*?)</u>", RegexOption.IGNORE_CASE).find(q.question)
            ?.groupValues?.get(1)?.replace(Regex("<[^>]+>"), "")?.trim()
            ?: Regex("_+([^_]+)_+").find(q.question)?.groupValues?.get(1)?.trim()
            ?: return null
        val sentence = q.question.replace(Regex("<[^>]+>"), "")
            .replace(Regex("_+"), "").trim()
        val ans = effectiveAnswer(q)
        val karaks = listOf(
            "কর্তৃকারকে" to listOf("কর্তৃকারক", "কর্তৃকারকে", "কর্তা"),
            "কর্মে" to listOf("কর্মকারক", "কর্মে", "কর্ম"),
            "করণে" to listOf("করণকারক", "করণে", "করণ"),
            "সম্প্রদানে" to listOf("সম্প্রদান"),
            "অপাদানে" to listOf("অপাদান"),
            "অধিকরণে" to listOf("অধিকরণ"),
            "সম্বন্ধে" to listOf("সম্বন্ধ")
        )
        val bivoktis = listOf(
            "শূন্য" to listOf("শূন্য"),
            "১মা" to listOf("১মা", "প্রথমা"),
            "২য়া" to listOf("২য়া", "দ্বিতীয়া"),
            "৩য়া" to listOf("৩য়া", "তৃতীয়া"),
            "৪র্থী" to listOf("৪র্থী", "চতুর্থী"),
            "৫মী" to listOf("৫মী", "পঞ্চমী"),
            "৬ষ্ঠী" to listOf("৬ষ্ঠী", "ষষ্ঠী"),
            "৭মী" to listOf("৭মী", "সপ্তমী")
        )
        val karak = karaks.firstOrNull { (_, forms) -> forms.any { ans.contains(it) } }?.first
            ?: return null
        val biv = bivoktis.firstOrNull { (_, forms) -> forms.any { ans.contains(it) } }?.first
            ?: return null
        val karakNames = karaks.map { it.first }
        val bivNames = bivoktis.map { it.first }
        val ki = karakNames.indexOf(karak)
        val bi = bivNames.indexOf(biv)
        val correct = "$karak $biv"
        val distractors = listOf(
            "${karakNames[(ki + 1) % karakNames.size]} $biv",
            "${karakNames[(ki + 2) % karakNames.size]} $biv",
            "$karak ${bivNames[(bi + 1) % bivNames.size]}"
        )
        val question = "‘$sentence’ বাক্যে ‘$target’ কোন কারকে কোন বিভক্তি?"
        val options = shuffledOptions(q, correct, distractors)
        return DerivedMcq(q.id, question, options, options.indexOf(correct))
    }

    /** DerivedMcq → টেস্টে ব্যবহারযোগ্য MCQ QuestionItem */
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
