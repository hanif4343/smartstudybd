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

    /** AI ডাকার আগেই বাদ: লম্বা উত্তর/রচনামূলক প্রশ্ন MCQ হয় না */
    fun isConvertibleCandidate(q: QuestionItem): Boolean {
        if (!q.isWritten()) return false
        if (q.question.isBlank() || q.answer.isBlank()) return false
        if (q.answer.trim().length > 120) return false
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
        // AI সাড়া দিয়েছে কিন্তু যাচাই পাস করেনি — একই প্রশ্নে বারবার ডাকলে একই ফল, তাই Skip
        return validate(q, raw)?.let { DeriveResult.Ok(it) } ?: DeriveResult.Skip
    }

    private fun buildPrompt(q: QuestionItem): String = """
তুমি বাংলাদেশের চাকরি-পরীক্ষার প্রশ্ন-বিশেষজ্ঞ। নিচের Written সাব-প্রশ্নটাকে একটা MCQ বানাও।

বিষয়: ${q.subject}
টপিক: ${q.subTopic}
গ্রুপ নির্দেশ (heading): ${q.groupHeading}
Written সাব-প্রশ্ন: ${q.question}
সঠিক উত্তর: ${q.answer}

নিয়ম:
1. প্রশ্নটা পূর্ণ আকারে গঠন করো — heading + সাব-প্রশ্ন মিলিয়ে। যেমন কারকের ক্ষেত্রে বাক্যের লক্ষ্য-শব্দ ধরে "এখানে 'X' কোন কারকে কোন বিভক্তি?" আকারে লিখবে। শুধু সাব-প্রশ্নটা বসিয়ে দিলে হবে না।
2. ঠিক ৪টা অপশন দাও। সঠিক অপশনটা হুবহু উপরের "সঠিক উত্তর" হতে হবে।
3. বাকি ৩টা ভুল অপশন হতে হবে প্রশ্নের সাথে সামঞ্জস্যপূর্ণ কাছাকাছি-ভুল: একই ধরনের শব্দ/রূপ/শ্রেণি, সাধারণ ভুল ধারণা থেকে আসা। এলোমেলো অন্য উত্তর বসাবে না। অন্য কোনো অপশন যেন সঠিক না হয়।
4. প্রশ্নটা MCQ করা না গেলে (রচনা, প্যারাগ্রাফ, বাক্য বানানো ইত্যাদি) convertible=false দাও।
5. শুধু JSON দাও, অন্য কিছু নয়:
{"convertible":true,"question":"...","options":["...","...","...","..."],"correctIndex":0}
""".trimIndent()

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
        if (options.any { it.isBlank() || it.length > 90 }) return null
        if (options.map { norm(it) }.distinct().size != 4) return null
        val correctIndex = obj.optInt("correctIndex", -1)
        if (correctIndex !in 0..3) return null
        if (norm(options[correctIndex]) != norm(q.answer)) return null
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
