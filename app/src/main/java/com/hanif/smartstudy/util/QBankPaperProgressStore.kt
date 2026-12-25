package com.hanif.smartstudy.util

import android.content.Context
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * QBank প্রশ্নপত্রের অগ্রগতি-ক্রম (মালিকের নির্দেশ, 2026-12-25):
 *  1) আংশিক সম্পূর্ণ (কিছু উত্তর দেওয়া, submit হয়নি, ৮০%-এর কম) — সবার উপরে
 *  2) একেবারে টাচ না করা — মাঝে
 *  3) সম্পন্ন (quiz test submit করে final result দেখা, অথবা অন্তত ৮০% উত্তর) — একদম নিচে
 * Submit-এর তথ্য ফোনে SharedPreferences-এ থাকে, app বন্ধ করলেও থাকে।
 * উত্তর-সংখ্যা (doneQ) আগের মতোই ডাটাবেজের attempt থেকে আসে।
 */
object QBankPaperProgressStore {
    private const val PREFS = "qbank_paper_progress"
    private const val KEY_SUBMITTED = "submitted_keys"
    private const val KEY_SEEN = "seen_qids"
    private var loaded = false

    /** submit করা পত্রের key-সেট; বদলালে তালিকা নিজে আবার সাজে */
    var submitted by mutableStateOf<Set<String>>(emptySet())
        private set

    fun key(post: String, paper: String, paperType: Int): String =
        "${post.trim()}|${paper.trim()}|$paperType"

    fun init(ctx: Context) {
        if (loaded) return
        loaded = true
        try {
            submitted = ctx.applicationContext
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getStringSet(KEY_SUBMITTED, emptySet())?.toSet() ?: emptySet()
        } catch (_: Exception) { /* খালি থাকবে */ }
    }

    /** quiz test submit করে final result দেখা হলে ডাকো — পত্রটা নিচে যাবে */
    fun markSubmitted(ctx: Context, vararg keys: String) {
        init(ctx)
        val clean = keys.filter { it.isNotBlank() }
        if (clean.isEmpty() || submitted.containsAll(clean)) return
        submitted = submitted + clean
        try {
            ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putStringSet(KEY_SUBMITTED, submitted).apply()
        } catch (_: Exception) { /* মেমোরিতে থাকবে */ }
    }

    // ── পত্রের প্রশ্নভিত্তিক উত্তর/অগ্রগতি (মালিকের নির্দেশ, 2026-12-25) ──
    // উত্তর দেওয়ার সাথে সাথে SharedPreferences-এ save — app বন্ধ করলেও থাকে।
    // পত্র আবার খুললে ক্রম: দেখিনি → skip → ভুল (try) ; সঠিক expand-এর আড়ালে।
    data class SavedAnswer(val option: Int, val isCorrect: Boolean, val writtenText: String = "")

    private fun prefs(ctx: Context) =
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** MCQ (option 1..4) / Written self-grade (option 0) / টাইপ-করা Written উত্তর save */
    fun saveAnswer(ctx: Context, qId: String, option: Int, isCorrect: Boolean, writtenText: String = "") {
        if (qId.isBlank()) return
        try {
            val encoded = Base64.encodeToString(writtenText.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
            prefs(ctx).edit()
                .putString("ans_$qId", "$option|${if (isCorrect) 1 else 0}|$encoded")
                .apply()
        } catch (_: Exception) { /* save না হলেও আগের progress/wrong তালিকা আছে */ }
    }

    fun savedAnswers(ctx: Context, qIds: List<String>): Map<String, SavedAnswer> {
        val out = HashMap<String, SavedAnswer>()
        try {
            val p = prefs(ctx)
            for (id in qIds) {
                if (id.isBlank() || out.containsKey(id)) continue
                val raw = p.getString("ans_$id", null) ?: continue
                val parts = raw.split("|", limit = 3)
                if (parts.size < 2) continue
                val text = if (parts.size == 3 && parts[2].isNotEmpty()) {
                    try { String(Base64.decode(parts[2], Base64.NO_WRAP), Charsets.UTF_8) }
                    catch (_: Exception) { "" }
                } else ""
                out[id] = SavedAnswer(parts[0].toIntOrNull() ?: 0, parts[1] == "1", text)
            }
        } catch (_: Exception) { /* খালি ফিরবে — legacy progress/wrong দিয়ে চলবে */ }
        return out
    }

    /** যেসব প্রশ্ন চোখে দেখা হয়েছে (skip বের করতে: দেখেছে কিন্তু উত্তর দেয়নি) */
    fun seenIds(ctx: Context): Set<String> = try {
        prefs(ctx).getStringSet(KEY_SEEN, emptySet())?.toSet() ?: emptySet()
    } catch (_: Exception) { emptySet() }

    fun markSeen(ctx: Context, qIds: Collection<String>) {
        val clean = qIds.filter { it.isNotBlank() }
        if (clean.isEmpty()) return
        try {
            val cur = prefs(ctx).getStringSet(KEY_SEEN, emptySet())?.toMutableSet() ?: mutableSetOf()
            if (cur.addAll(clean)) prefs(ctx).edit().putStringSet(KEY_SEEN, cur).apply()
        } catch (_: Exception) { /* পরের বার আবার চেষ্টা হবে */ }
    }

    /** 0 = আংশিক (উপরে), 1 = টাচ না করা (মাঝে), 2 = সম্পন্ন (নিচে) */
    fun group(post: String, paper: String, paperType: Int, doneQ: Int, totalQ: Int): Int {
        if (key(post, paper, paperType) in submitted) return 2
        if (totalQ > 0 && doneQ * 100 >= totalQ * 80) return 2
        return if (doneQ > 0) 0 else 1
    }
}
