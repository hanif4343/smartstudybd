package com.hanif.smartstudy.util

import android.content.Context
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

    /** 0 = আংশিক (উপরে), 1 = টাচ না করা (মাঝে), 2 = সম্পন্ন (নিচে) */
    fun group(post: String, paper: String, paperType: Int, doneQ: Int, totalQ: Int): Int {
        if (key(post, paper, paperType) in submitted) return 2
        if (totalQ > 0 && doneQ * 100 >= totalQ * 80) return 2
        return if (doneQ > 0) 0 else 1
    }
}
