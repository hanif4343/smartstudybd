package com.hanif.smartstudy.ui.quiz

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import kotlin.math.roundToInt
import com.hanif.smartstudy.data.model.*
import com.hanif.smartstudy.ui.ads.QuizBannerEvery10
import com.hanif.smartstudy.ui.ads.StickyBottomBannerView
import com.hanif.smartstudy.ui.shared.*
import com.hanif.smartstudy.ui.theme.NotoSansBengali
import com.hanif.smartstudy.ui.theme.AppTheme
import com.hanif.smartstudy.ui.theme.LocalAppTheme
import com.hanif.smartstudy.ui.theme.NordicSage
import com.hanif.smartstudy.ui.theme.NordicSageDeep
import com.hanif.smartstudy.util.AdManager
import com.hanif.smartstudy.util.LastTechniqueTracker
import com.hanif.smartstudy.util.SessionManager
import com.hanif.smartstudy.viewmodel.QuizViewModel
import kotlinx.coroutines.launch
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import java.util.concurrent.atomic.AtomicInteger

// ── Study রিকল-টাইপিং মোডে নিচের ফ্লোটিং "সাবমিট" বাটন চাপলে — বর্তমান
// পৃষ্ঠায় যে যে প্রশ্নে টাইপ-বক্সে খসড়া উত্তর লেখা আছে (Enter চাপা হোক
// বা না হোক) সবগুলো একসাথে AI দিয়ে চেক হয়, প্রতিটার ফলাফল এখানে জমা হয় ──
private data class StudyBulkItem(
    val questionId    : String,
    val questionNumber: Int,       // "#নম্বর" — বিস্তারিত লিস্টে দেখানো ও খুঁজে বের করার জন্য
    val localIndex    : Int,       // এই পাতায় (pagedQuestions) প্রশ্নটার পজিশন — ট্যাপ করলে সেখানে স্ক্রল করতে ব্যবহৃত
    val questionText  : String,
    val correctAnswer : String,
    val userAnswer    : String,
    val verdict       : Boolean?   // true=ঠিক, false=ভুল, null=AI যাচাই করতে পারেনি
)

/**
 * ── বাল্ক-সাবমিটের মূল চেকিং লজিক — একে একে (sequential) না চেক করে ৪টা করে
 * ব্যাচে প্যারালাল AI কল পাঠানো হয় (ফ্রি-টায়ার API rate-limit এর কথা মাথায়
 * রেখে concurrency=৪ এ সীমাবদ্ধ) — এতে ৪০টা প্রশ্ন চেক করতে অনেক কম সময় লাগে। ──
 */
private suspend fun gradeCandidatesInParallel(
    candidates       : List<Pair<Int, QuestionItem>>,   // (localIndex, question)
    pageOffset       : Int,
    recallLiveDrafts : Map<String, String>,
    onProgress       : (Int, Int) -> Unit,
    grade            : suspend (question: String, correctAnswer: String, userAnswer: String) -> Boolean?,
    markDone         : (String) -> Unit
): List<StudyBulkItem> = coroutineScope {
    val total = candidates.size
    val completed = AtomicInteger(0)
    val resultsArr = arrayOfNulls<StudyBulkItem>(total)
    candidates.withIndex().chunked(4).forEach { chunk ->
        chunk.map { (arrIdx, pair) ->
            async {
                val (localIdx, q) = pair
                val draft = recallLiveDrafts[q.id].orEmpty()
                val qText = q.question.ifBlank { q.explanation.ifBlank { q.answer } }
                val verdict = grade(qText, q.answer, draft)
                resultsArr[arrIdx] = StudyBulkItem(
                    questionId    = q.id,
                    questionNumber = pageOffset + localIdx + 1,
                    localIndex    = localIdx,
                    questionText  = qText,
                    correctAnswer = q.answer,
                    userAnswer    = draft,
                    verdict       = verdict
                )
                if (verdict != null) markDone(q.id)
                onProgress(completed.incrementAndGet(), total)
            }
        }.awaitAll()
    }
    resultsArr.filterNotNull()
}

/**
 * ── "🔁 আবার চেষ্টা করুন" বাটনে ব্যবহৃত — যেসব প্রশ্নে AI যাচাই ব্যর্থ হয়েছিল
 * (verdict == null) শুধু সেগুলোই আবার (একই ৪-প্যারালাল ব্যাচে) চেক করে। ──
 */
private suspend fun regradeItemsInParallel(
    items      : List<StudyBulkItem>,
    onProgress : (Int, Int) -> Unit,
    grade      : suspend (question: String, correctAnswer: String, userAnswer: String) -> Boolean?,
    markDone   : (String) -> Unit
): List<StudyBulkItem> = coroutineScope {
    val total = items.size
    val completed = AtomicInteger(0)
    val resultsArr = arrayOfNulls<StudyBulkItem>(total)
    items.withIndex().chunked(4).forEach { chunk ->
        chunk.map { (idx, item) ->
            async {
                val verdict = grade(item.questionText, item.correctAnswer, item.userAnswer)
                resultsArr[idx] = item.copy(verdict = verdict)
                if (verdict != null) markDone(item.questionId)
                onProgress(completed.incrementAndGet(), total)
            }
        }.awaitAll()
    }
    resultsArr.filterNotNull()
}

// ── Vibration helper (API 26+ VibrationEffect, পুরনো device এ fallback) ──
private fun vibrate(ctx: Context, pattern: LongArray, repeat: Int) {
    try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = ctx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
            vm.defaultVibrator.vibrate(VibrationEffect.createWaveform(pattern, repeat))
        } else {
            @Suppress("DEPRECATION")
            val vib = ctx.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vib.vibrate(VibrationEffect.createWaveform(pattern, repeat))
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(pattern, repeat)
            }
        }
    } catch (_: Exception) { }
}

// ── Admin "Move" ডায়ালগে Topic ড্রপডাউনে কোন Topic কতবার বাছা হয়েছে সেটার
// লোকাল (ডিভাইস-প্রতি) কাউন্ট — SharedPreferences-এ সেভ থাকে, App বন্ধ/চালু
// করলেও মনে থাকে। যত বেশিবার একটা Topic-এ move করা হবে, Topic ড্রপডাউনে
// সেটা তত ওপরে দেখাবে — ঘন ঘন ব্যবহৃত Topic খুঁজতে স্ক্রল করা লাগবে না। ──
private const val MOVE_TOPIC_USAGE_PREFS = "move_topic_usage_prefs"

private fun moveTopicUsageKey(subject: String, topic: String) = "${subject}␟${topic}"

private fun recordMoveTopicUsage(ctx: Context, subject: String, topic: String) {
    try {
        val prefs = ctx.getSharedPreferences(MOVE_TOPIC_USAGE_PREFS, Context.MODE_PRIVATE)
        val key   = moveTopicUsageKey(subject, topic)
        val count = prefs.getInt(key, 0)
        prefs.edit().putInt(key, count + 1).apply()
    } catch (_: Exception) { }
}

// ── Subject-ও একইভাবে: যে Subject-এ সবচেয়ে বেশিবার Move করা হয়েছে সেটা Move ডায়ালগে শুরুতে ──
private fun moveSubjectUsageKey(subject: String) = "subject␟${subject}"

private fun recordMoveSubjectUsage(ctx: Context, subject: String) {
    try {
        val prefs = ctx.getSharedPreferences(MOVE_TOPIC_USAGE_PREFS, Context.MODE_PRIVATE)
        val key   = moveSubjectUsageKey(subject)
        prefs.edit().putInt(key, prefs.getInt(key, 0) + 1).apply()
    } catch (_: Exception) { }
}

// ── Move ডায়ালগের Subject তালিকা এখন সবসময় এই নির্দিষ্ট সিরিয়ালে — "বেশি ব্যবহৃত আগে" লজিক
// বাদ, কারণ তাতে বারবার পজিশন বদলে যেত। তালিকায় নেই এমন Subject (নতুন/অন্য) এর পরে আসে, নিজেদের
// আগের ক্রমেই। Topic তালিকাও কোনো ব্যবহার-ভিত্তিক সর্টিং ছাড়াই স্থির ক্রমে (VM-এর ক্রম) থাকে। ──
private val MOVE_SUBJECT_ORDER = listOf(
    "বাংলা সাহিত্য", "বাংলা ব্যাকরণ", "English Literature", "English Grammar", "পাটিগণিত",
    "বীজগণিত", "জ্যামিতি", "বাংলাদেশ বিষয়াবলি", "আন্তর্জাতিক বিষয়াবলি", "সাধারণ জ্ঞান"
)

private fun moveSubjectNorm(s: String): String =
    s.replace(Regex("[\\u200B-\\u200D\\uFEFF\\u00A0\\s]"), "").lowercase().replace("litterature", "literature")

private fun sortSubjectsByUsage(@Suppress("UNUSED_PARAMETER") ctx: Context, subjects: List<String>): List<String> {
    val order = MOVE_SUBJECT_ORDER.map { moveSubjectNorm(it) }
    // sortedBy স্টেবল — তালিকার বাইরের Subject-গুলো আগের ক্রমেই শেষে থাকে
    return subjects.sortedBy { val i = order.indexOf(moveSubjectNorm(it)); if (i >= 0) i else Int.MAX_VALUE }
}

/** Topic-এর ক্রম আর বদলায় না — যে ক্রমে এসেছে সেটাই থাকে */
private fun sortTopicsByUsage(@Suppress("UNUSED_PARAMETER") ctx: Context, @Suppress("UNUSED_PARAMETER") subject: String, topics: List<String>): List<String> = topics

// ── 📍 লাস্ট মুভ — প্রতিটা প্রশ্নপত্রে (sheet + subject + topic + পদবী/প্রতিষ্ঠান) সর্বশেষ
// কোন জায়গায় Move করা হয়েছিল সেটা SharedPreferences-এ সেভ থাকে। অ্যাপ বন্ধ করে পরে
// একই প্রশ্নপত্রে ফিরলেও "📍 লাস্ট মুভ দেখুন" চাপলে সরাসরি সেই জায়গায় স্ক্রল করে যায়।
// Move করা প্রশ্ন লিস্ট থেকে সরে যায়, তাই সেই জায়গার ঠিক পরের (এখনো বাকি) প্রশ্নের
// id + আগের প্রশ্নের id + পজিশন — তিনটাই রাখা হয়, যাতে কিছু বদলালেও জায়গা খুঁজে পাওয়া যায়। ──
private const val LAST_MOVE_PREFS = "last_move_position_prefs"
private const val LM_SEP = "\u241F"

private data class LastMoveInfo(val tab: Int, val pos: Int, val nextId: String, val prevId: String)

private fun buildLastMoveKey(sheet: String, subject: String, subTopic: String, title: String?, inst: String?) =
    listOf(sheet, subject, subTopic, title.orEmpty(), inst.orEmpty()).joinToString(LM_SEP)

private fun readLastMoveRaw(ctx: Context, key: String): String? = try {
    ctx.getSharedPreferences(LAST_MOVE_PREFS, Context.MODE_PRIVATE).getString(key, null)
} catch (_: Exception) { null }

private fun writeLastMoveRaw(ctx: Context, key: String, raw: String?) {
    try {
        val e = ctx.getSharedPreferences(LAST_MOVE_PREFS, Context.MODE_PRIVATE).edit()
        if (raw == null) e.remove(key) else e.putString(key, raw)
        e.apply()
    } catch (_: Exception) { }
}

private fun parseLastMove(raw: String): LastMoveInfo? = try {
    val parts = raw.split(LM_SEP, limit = 4)
    if (parts.size < 4) null
    else LastMoveInfo(parts[0].toInt(), parts[1].toInt(), parts[2], parts[3])
} catch (_: Exception) { null }

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun QuestionListScreen(
    viewModel   : QuizViewModel,
    mode        : StudyMode,
    subject     : String,
    subTopic    : String,
    questions   : List<QuestionItem>,
    timerSec    : Int,
    totalTime   : Int,
    answered    : Int,
    currentPage : Int,
    totalQuestions: Int,   // Room থেকে মোট প্রশ্ন সংখ্যা (questions.size নয়)
    onBack      : () -> Unit,
    onSubmit    : () -> Unit,
    // QBank প্রশ্নপত্র হেডার: qbankTitle = পদবী (ওপরে), qbankInstitution = প্রতিষ্ঠান (নিচে, শুধু ১৬-২০ গ্রেডে)
    qbankTitle       : String? = null,
    qbankInstitution : String? = null,
    currentUser : com.hanif.smartstudy.data.model.User? = null,
    highlightQuestionId : String? = null,
    onHighlightConsumed : () -> Unit = {},
    onAdminEdit : ((sheet: String, rowKey: String, fields: Map<String, String>, preview: String) -> Unit)? = null,
    onAdminDelete : ((sheet: String, rowKey: String, preview: String) -> Unit)? = null,
    // ── Admin "Move" (ফাইল ম্যানেজারের মতো) — এক/একাধিক সিলেক্ট করা প্রশ্ন অন্য
    // Subject/Topic-এ move করে। sheet ঠিক onAdminDelete/onAdminEdit-এর মতোই ("Quiz"/
    // "QBank"/"Study")। null দিলে (student view) সিলেক্ট-মোড টগলটাই দেখানো হয় না। ──
    onAdminMoveQuestions: ((sheet: String, ids: List<String>, newSubject: String, newSubTopic: String) -> Unit)? = null,
    // ── Move/কপি ডায়ালগের Subject ও Topic তালিকায় Rename/Delete — sheet হলো ডায়ালগ যে sheet-এর
    // তালিকা দেখাচ্ছে সেটা (QBank-এ \"Quiz\", কারণ QBank-এ \"move\" মানে Quiz-এ কপি)। null হলে
    // ডায়ালগে ✏️ Rename/Delete বাটন দেখানো হয় না ──
    onAdminRenameSubject : ((sheet: String, oldName: String, newName: String) -> Unit)? = null,
    onAdminDeleteSubject : ((sheet: String, name: String) -> Unit)? = null,
    onAdminRenameSubTopic: ((sheet: String, subject: String, oldName: String, newName: String) -> Unit)? = null,
    onAdminDeleteSubTopic: ((sheet: String, subject: String, name: String) -> Unit)? = null,
    // ── QBank দুই-ভাগ (MCQ | লিখিত) — বাইরের QBankTwoPartBar ট্যাব ঠিক করে দিলে (০ = MCQ, ১ = লিখিত) ──
    forceTypeTab: Int? = null,
    // ── "প্রশ্ন" এডিটের সময় "🔄 Regenerate" বাটন দিয়ে AI দিয়ে অপশন/উত্তর আবার
    // জেনারেট করা — ডিফল্টভাবেই এই স্ক্রিনের নিজের viewModel (উপরের প্যারামিটার)
    // ব্যবহার করে, তাই CoreScreen.kt বা অন্য কোনো caller-এ আলাদা করে কিছু যোগ
    // করতে হবে না — এমনিতেই কাজ করবে। ইচ্ছা করলে override করাও যায় ──
    onRegenerateOptions: (suspend (String) -> com.hanif.smartstudy.data.remote.RegeneratedMcq?)? =
        { q -> viewModel.regenerateMcqOptions(q) },
    // ── Study Nav Phase 4: Study টুলবার থেকে অন্য ট্যাবে যাওয়া (Practice/Wrong Review) ──
    onStudyAction: ((StudyAction) -> Unit)? = null
) {
    // ── QBank: MCQ আর Written প্রশ্ন আলাদা ট্যাবে দেখানো। দুই ধরনের প্রশ্নই থাকলে
    // তবেই ট্যাব দেখায়; `questions` এখন ফিল্টার করা লিস্ট, আসল পুরো লিস্ট `allQuestions`
    // (ViewModel-এর index আসল লিস্ট ধরে চলে, তাই vmIdx দিয়ে ম্যাপ করা হয়)। ──
    val allQuestions = questions
    var qbankTypeTabState by rememberSaveable { mutableStateOf(0) }   // 0 = MCQ, 1 = Written
    // forceTypeTab != null হলে বাইরের দুই-ভাগ বার (QBankTwoPartBar) ট্যাব ঠিক করে দেয়, ভেতরের ট্যাব-সারি লুকানো থাকে
    val qbankTypeTab = forceTypeTab ?: qbankTypeTabState
    val qbankMcqCount = remember(allQuestions) { allQuestions.count { !it.isWritten() } }
    val qbankWrittenCount = remember(allQuestions) { allQuestions.count { it.isWritten() } }
    val qbankSplit = mode == StudyMode.QBANK && qbankMcqCount > 0 && qbankWrittenCount > 0
    @Suppress("NAME_SHADOWING")
    val questions = if (qbankSplit) {
        if (qbankTypeTab == 0) allQuestions.filter { !it.isWritten() } else allQuestions.filter { it.isWritten() }
    } else allQuestions
    // ── FIX (পরের পেজে অপশন সিলেক্ট হচ্ছিল না): `allQuestions` এ শুধু বর্তমান পেজের প্রশ্ন
    // থাকে, তাই এর index পেজ-লোকাল (০..৪৯)। কিন্তু ViewModel (answerMcq ইত্যাদি) নিজে
    // currentPage*PAGE_SIZE বাদ দিয়ে লোকাল index বানায় — ফলে ২য়+ পেজে ঋণাত্মক index হয়ে
    // getOrNull() null দিত, ট্যাপ চুপচাপ হারিয়ে যেত। এখন এখানেই পেজের base যোগ করে
    // গ্লোবাল index পাঠানো হচ্ছে, যাতে ViewModel-এর বিয়োগের পর সঠিক লোকাল index মেলে। ──
    val vmPageBase = if (mode == StudyMode.QBANK) 0 else currentPage * QuizViewModel.PAGE_SIZE
    val realIndexById = remember(allQuestions, vmPageBase) { allQuestions.withIndex().associate { it.value.id to (vmPageBase + it.index) } }
    // QBank-এ পেজিনেশন নেই — সব প্রশ্ন এক পেজে (pageSize বিশাল ধরা হয়)
    val pageSize = if (mode == StudyMode.QBANK) Int.MAX_VALUE else QuizViewModel.PAGE_SIZE
    // totalQuestions Room থেকে — questions.size শুধু current page এর count
    val effectiveTotal = if (qbankSplit) questions.size else if (totalQuestions > 0) totalQuestions else questions.size
    val totalPages = if (mode == StudyMode.QBANK) 1 else (effectiveTotal + pageSize - 1) / pageSize
    val safeCurrentPage = currentPage.coerceIn(0, (totalPages - 1).coerceAtLeast(0))
    val pageOffset = safeCurrentPage * pageSize
    // questions এখন শুধু current page এর data (Room থেকে loaded)
    val pagedQuestions = questions   // already paged from Room
    val isLastPage = safeCurrentPage >= totalPages - 1
    val listState = rememberLazyListState()
    val scrollScope = rememberCoroutineScope()
    var reportIdx by remember { mutableStateOf(-1) }
    var showSubmitDialog by remember { mutableStateOf(false) }
    var showNumberSheet by remember { mutableStateOf(false) }   // প্রশ্ন-নম্বর গ্রিড (১০টার বেশি প্রশ্নে)
    var activeHighlightId by remember { mutableStateOf<String?>(null) }
    // ── 🤖 প্রশ্ন-ভিত্তিক ভয়েস AI চ্যাট — কোন প্রশ্ন (local index, pagedQuestions-এর
    // ভেতরে) নিয়ে চ্যাট খোলা আছে। null মানে বন্ধ। "পরের প্রশ্ন" চাপলে/বললে +1 হয়ে
    // পরের প্রশ্নে চলে যায়, পেজের শেষ প্রশ্নে থাকলে বাটন/কমান্ড কাজ করে না (hasNext=false)। ──
    var voiceAiIdx by remember { mutableStateOf<Int?>(null) }

    // ── Study: "শুধু প্রশ্ন দেখ" মোড — এই টগলটা শুধু Study screen-এর
    //    টপবারেই থাকে (Settings/Menu-তে না), Quiz/QBank-এ এফেক্ট নেই।
    //    পছন্দটা DataStore-এ সেভ থাকে যাতে পরের বার Study খুললেও মনে থাকে। ──
    val ctxForPrefs = androidx.compose.ui.platform.LocalContext.current
    var studyRevealMode by remember { mutableStateOf(SessionManager(ctxForPrefs).isStudyRevealMode()) }
    val prefsScope = rememberCoroutineScope()
    val onToggleStudyRevealMode: () -> Unit = {
        val newValue = !studyRevealMode
        studyRevealMode = newValue
        prefsScope.launch {
            SessionManager(ctxForPrefs).setStudyRevealMode(newValue)
        }
    }

    // ── Study: ⌨️ রিকল-টাইপিং মোড — টগল করলে টাইপ-করে-উত্তর-মেলানো ফ্লো চালু/বন্ধ হয় ──
    var studyRecallMode by remember { mutableStateOf(SessionManager(ctxForPrefs).isStudyRecallMode()) }
    val onToggleStudyRecallMode: () -> Unit = {
        val newValue = !studyRecallMode
        studyRecallMode = newValue
        prefsScope.launch {
            SessionManager(ctxForPrefs).setStudyRecallMode(newValue)
        }
    }
    // প্রতিটা প্রশ্নের রিকল-টাইপিং টেক্সট-বক্সের FocusRequester — id অনুযায়ী ক্যাশ করা,
    // যাতে একটা প্রশ্ন গ্রেড করার পর পরেরটার বক্সে সরাসরি কার্সর ফোকাস করা যায়
    val recallFocusRequesters = remember { mutableMapOf<String, androidx.compose.ui.focus.FocusRequester>() }
    fun recallFocusRequesterFor(id: String) =
        recallFocusRequesters.getOrPut(id) { androidx.compose.ui.focus.FocusRequester() }

    // ── ⌨️ রিকল-টাইপিং মোডে Enter না চেপে টাইপ করার সময়ও প্রতি কি-স্ট্রোকে
    // এখানে (প্রশ্ন id অনুযায়ী) খসড়া উত্তর জমা থাকে — নিচের ফ্লোটিং "সাবমিট"
    // বাটন Enter চাপার অপেক্ষা না করেই এই খসড়া নিয়ে AI দিয়ে ম্যাচ করাতে পারে। ──
    val recallLiveDrafts = remember { androidx.compose.runtime.mutableStateMapOf<String, String>() }

    // ── নিচের ফ্লোটিং সাবমিট বাটনের ফলাফল — চেক চলছে কিনা (কতটার মধ্যে
    // কতটা হয়ে গেছে), আর সবগুলোর ফলাফল একসাথে (কয়টা সঠিক/কয়টা ভুল) ──
    var studySubmitChecking by remember { mutableStateOf(false) }
    var studySubmitProgress by remember { mutableStateOf(0 to 0) } // (checked, total)
    var studySubmitResults by remember { mutableStateOf<List<StudyBulkItem>?>(null) }
    var studySubmitShowDetails by remember { mutableStateOf(false) }

    // ── Admin "Move" (ফাইল ম্যানেজারের মতো) — এক/একাধিক প্রশ্ন সিলেক্ট করে অন্য
    // Subject/Topic-এ move করার জন্য। onAdminMoveQuestions না দিলে (student view) এই
    // টগলটাই দেখানো হয় না। ──
    var isSelectMode by remember { mutableStateOf(false) }
    val selectedQuestionIds = remember { mutableStateListOf<String>() }
    var showMoveQuestionsDialog by remember { mutableStateOf(false) }
    // ── একটা প্রশ্নের নিজস্ব 📦 Move বাটনে ট্যাপ করলে (কার্ডের মধ্যে থাকা single-move
    // আইকন) এখানে সেই প্রশ্নের id বসে — এটা selectedQuestionIds থেকে সম্পূর্ণ আলাদা,
    // তাই মাল্টিপল-সিলেকশনে অনেকগুলো মার্ক করা অবস্থায় মাঝে কোনো একটা প্রশ্নে single
    // move করলেও আগের মার্কগুলো কাটা/আনসিলেক্ট হয় না। null মানে single-move সক্রিয় নেই,
    // তখন নিচের floating bar-এর selectedQuestionIds দিয়েই বাল্ক move হয়। ──
    var singleMoveQuestionId by remember { mutableStateOf<String?>(null) }
    // ── ডায়ালগ এই মুহূর্তে আসলে কোন প্রশ্ন(গুলো) move করবে তার তালিকা — single-move
    // সক্রিয় থাকলে শুধু সেই একটা id, নাহলে মাল্টিপল-সিলেকশনের পুরো লিস্ট ──
    val moveTargetIds = singleMoveQuestionId?.let { listOf(it) } ?: selectedQuestionIds.toList()
    // ── কার্ডের Subject সেগমেন্টে ট্যাপ করলে false (Subject dropdown আগে খোলে),
    // Topic সেগমেন্টে ট্যাপ করলে true (বর্তমান Subject-এর Topic dropdown
    // সরাসরি/আগে থেকেই খোলা অবস্থায় দেখা যায় — এক ট্যাপেই কাজ হয়ে যায়) ──
    var moveDialogOpenTopicFirst by remember { mutableStateOf(false) }
    // ── onAdminEdit/onAdminDelete-এর মতোই "sheet" string — CoreScreen.kt-এর sheetKey
    // হিসাবের সাথে হুবহু মিলিয়ে (GAS/Room-এ এই ক্যাপিটালাইজড ফর্মটাই ব্যবহার হয়) ──
    val moveSheetKey = when (mode) {
        StudyMode.QUIZ  -> "Quiz"
        StudyMode.QBANK -> "QBank"
        StudyMode.STUDY -> "Study"
    }
    // ── QBank-এ "Move" = Quiz-এ কপি: QBank প্রশ্ন একই জায়গায় থাকে, আর destination
    // Subject/Topic তালিকা আসে Quiz থেকে (QBank-এর subject/topic বাল্ক আপলোডের সময়
    // শুধু ফরম্যাট মেলানোর জন্য দেওয়া — সেটা এখানে ব্যবহার হয় না) ──
    val isQBankCopyMode = mode == StudyMode.QBANK
    val movePickerSheetKey = if (isQBankCopyMode) "Quiz" else moveSheetKey
    // ── Move এখন সাথে সাথেই (dialog-এ confirm বাটন ছাড়াই) হয়ে যায় — ভুল ট্যাপে
    // move হয়ে গেলে ফেরানোর জন্য নিচে ৫ সেকেন্ডের "Undo" স্ন্যাকবার দেখানো হয়। ──
    val moveSnackbarHostState = remember { SnackbarHostState() }
    val moveSnackbarScope = rememberCoroutineScope()

    // ── 📍 লাস্ট মুভ: সেভ করা সর্বশেষ move-পজিশন + সেখানে স্ক্রল করার pending রিকোয়েস্ট ──
    val lastMoveKey = remember(moveSheetKey, subject, subTopic, qbankTitle, qbankInstitution) {
        buildLastMoveKey(moveSheetKey, subject, subTopic, qbankTitle, qbankInstitution)
    }
    var lastMoveRaw by remember(lastMoveKey) { mutableStateOf(readLastMoveRaw(ctxForPrefs, lastMoveKey)) }
    val lastMoveInfo = remember(lastMoveRaw) { lastMoveRaw?.let { parseLastMove(it) } }
    var pendingLastMove by remember { mutableStateOf<LastMoveInfo?>(null) }

    fun goToLastMove() {
        val info = lastMoveInfo
        if (info == null) {
            android.widget.Toast.makeText(ctxForPrefs, "এই প্রশ্নপত্রে এখনো কোনো প্রশ্ন Move করা হয়নি", android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        if (qbankSplit) {
            if (forceTypeTab != null) {
                if (forceTypeTab != info.tab) {
                    android.widget.Toast.makeText(
                        ctxForPrefs,
                        "লাস্ট মুভ ${if (info.tab == 0) "MCQ" else "লিখিত"} অংশে আছে — ওই অংশে যান",
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                    return
                }
            } else if (qbankTypeTabState != info.tab) {
                qbankTypeTabState = info.tab
            }
        }
        pendingLastMove = info
    }

    // pending থাকলে (ট্যাব/পেজ বদলে লিস্ট লোড হওয়ার পর) সঠিক প্রশ্নে স্ক্রল + হাইলাইট
    LaunchedEffect(pendingLastMove, pagedQuestions, safeCurrentPage, qbankTypeTab) {
        val p = pendingLastMove ?: return@LaunchedEffect
        if (pagedQuestions.isEmpty()) {
            kotlinx.coroutines.delay(1500)
            if (pagedQuestions.isEmpty()) pendingLastMove = null
            return@LaunchedEffect
        }
        val targetPage = if (pageSize == Int.MAX_VALUE) 0 else p.pos / pageSize
        var local: Int? = pagedQuestions.indexOfFirst { it.id == p.nextId }.takeIf { it >= 0 && p.nextId.isNotEmpty() }
            ?: pagedQuestions.indexOfFirst { it.id == p.prevId }
                .takeIf { it >= 0 && p.prevId.isNotEmpty() }
                ?.let { (it + 1).coerceAtMost(pagedQuestions.lastIndex) }
        if (local == null) {
            if (targetPage != safeCurrentPage) {
                viewModel.goToPage(targetPage)
                return@LaunchedEffect
            }
            local = (p.pos - pageOffset).coerceIn(0, pagedQuestions.lastIndex)
        }
        val finalLocal: Int = local
        val q = pagedQuestions.getOrNull(finalLocal)
        pendingLastMove = null
        scrollScope.launch {
            kotlinx.coroutines.delay(150)
            listState.animateScrollToItem(finalLocal)
            if (q != null) {
                activeHighlightId = q.id
                kotlinx.coroutines.delay(2500)
                if (activeHighlightId == q.id) activeHighlightId = null
            }
        }
    }

    // ── 📍 লাস্ট টেকনিক — এই লিস্টের প্রশ্নগুলোর মধ্যে সবচেয়ে সম্প্রতি টেকনিক যোগ করা প্রশ্ন ──
    var pendingTechniqueId by remember { mutableStateOf<String?>(null) }

    fun lastTechniqueQuestion() = run {
        val byId = allQuestions.associateBy { it.id }
        LastTechniqueTracker.recent(ctxForPrefs).firstNotNullOfOrNull { byId[it] }
    }
    fun lastTechniqueLabel(): String {
        val q = lastTechniqueQuestion() ?: return "💡 লাস্ট টেকনিক দেখুন (এখনো নেই)"
        val list = if (qbankSplit) { if (q.isWritten()) allQuestions.filter { it.isWritten() } else allQuestions.filter { !it.isWritten() } } else allQuestions
        val n = list.indexOfFirst { it.id == q.id }
        return if (n >= 0) "💡 লাস্ট টেকনিক দেখুন (প্রশ্ন #${vmPageBase + n + 1})" else "💡 লাস্ট টেকনিক দেখুন"
    }
    fun lastMoveLabel(): String =
        if (lastMoveInfo != null) "📍 লাস্ট মুভ দেখুন (প্রশ্ন #${lastMoveInfo.pos + 1})" else "📍 লাস্ট মুভ দেখুন (এখনো নেই)"
    fun goToLastTechnique() {
        val q = lastTechniqueQuestion()
        if (q == null) {
            android.widget.Toast.makeText(ctxForPrefs, "এই প্রশ্নপত্রে/পেজে এখনো কোনো টেকনিক যোগ করা হয়নি", android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        if (qbankSplit) {
            val tab = if (q.isWritten()) 1 else 0
            if (forceTypeTab != null) {
                if (forceTypeTab != tab) {
                    android.widget.Toast.makeText(ctxForPrefs, "লাস্ট টেকনিক ${if (tab == 0) "MCQ" else "লিখিত"} অংশে আছে — ওই অংশে যান", android.widget.Toast.LENGTH_SHORT).show()
                    return
                }
            } else if (qbankTypeTabState != tab) qbankTypeTabState = tab
        }
        pendingTechniqueId = q.id
    }
    LaunchedEffect(pendingTechniqueId, pagedQuestions, qbankTypeTab) {
        val id = pendingTechniqueId ?: return@LaunchedEffect
        val idx = pagedQuestions.indexOfFirst { it.id == id }
        if (idx < 0) return@LaunchedEffect        // ট্যাব বদলে লিস্ট আপডেট হওয়ার অপেক্ষা
        pendingTechniqueId = null
        scrollScope.launch {
            kotlinx.coroutines.delay(150)
            listState.animateScrollToItem(idx)
            activeHighlightId = id
            kotlinx.coroutines.delay(2500)
            if (activeHighlightId == id) activeHighlightId = null
        }
    }


    // ── বিস্তারিত লিস্টে কোনো ভুল প্রশ্নে ট্যাপ করলে ডায়ালগ বন্ধ করে সরাসরি
    // সেই প্রশ্নের কার্ডে স্ক্রল করে ২.৫ সেকেন্ড হাইলাইট করে দেখায় (রিপোর্ট
    // রেজল্ভড হাইলাইটের মতোই একই প্রক্রিয়া) ──
    fun scrollToAndHighlight(localIdx: Int, qId: String) {
        studySubmitResults = null
        studySubmitShowDetails = false
        scrollScope.launch {
            listState.animateScrollToItem(localIdx.coerceIn(0, pagedQuestions.lastIndex.coerceAtLeast(0)))
            activeHighlightId = qId
            kotlinx.coroutines.delay(2500)
            if (activeHighlightId == qId) activeHighlightId = null
        }
    }

    // ── Sound + Vibration feedback ──
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val feedbackEvent by viewModel.feedbackEvent.collectAsState()
    LaunchedEffect(feedbackEvent) {
        val isCorrect = feedbackEvent ?: return@LaunchedEffect
        if (isCorrect) {
            com.hanif.smartstudy.util.SoundManager.playCorrect()
            // সঠিক উত্তর: একটা ছোট confirmation vibration
            vibrate(ctx, longArrayOf(0, 60), -1)
        } else {
            com.hanif.smartstudy.util.SoundManager.playWrong()
            // ভুল উত্তর: দুটো ছোট jolt
            vibrate(ctx, longArrayOf(0, 80, 60, 80), -1)
        }
        viewModel.clearFeedback()
    }

    LaunchedEffect(highlightQuestionId, allQuestions) {
        val targetId = highlightQuestionId ?: return@LaunchedEffect
        val target = allQuestions.firstOrNull { it.id == targetId }
        if (qbankSplit && target != null && forceTypeTab == null) qbankTypeTabState = if (target.isWritten()) 1 else 0
        val globalIdx = if (qbankSplit && target != null) {
            val list = if (target.isWritten()) allQuestions.filter { it.isWritten() } else allQuestions.filter { !it.isWritten() }
            list.indexOfFirst { it.id == targetId }
        } else questions.indexOfFirst { it.id == targetId }
        if (globalIdx >= 0) {
            // সঠিক page-এ যাও প্রথমে
            val targetPage = globalIdx / pageSize
            if (targetPage != safeCurrentPage) viewModel.goToPage(targetPage)
            val localIdx = globalIdx % pageSize
            listState.animateScrollToItem(localIdx)
            activeHighlightId = targetId
            kotlinx.coroutines.delay(2500)
            activeHighlightId = null
            onHighlightConsumed()
        }
    }

    // Page পরিবর্তন হলে list এর উপরে scroll করো
    LaunchedEffect(safeCurrentPage, qbankTypeTab) {
        listState.scrollToItem(0)
    }

    // ── Model Test চলাকালীন Written প্রশ্ন হলে টাইপ-করে-মেলানোর বদলে
    //    "উত্তর দেখুন" + ঠিক/ভুল সেলফ-গ্রেড UI দেখাতে হবে ──
    val vmState by viewModel.state.collectAsState()
    val isModelTest = vmState.activeModelTest != null

    // ── Phase 6: Infinite-scroll wiring — পাতার শেষ কয়েকটা প্রশ্নের কাছাকাছি স্ক্রল
    // করলে "পরবর্তী ➜" বাটনে ট্যাপ না করেই অটোমেটিক পরের পাতা লোড হয়ে যায়।
    // ⚠️ ইচ্ছাকৃতভাবে ভেতরের pageOffset/goToPage()-ভিত্তিক আর্কিটেকচার অপরিবর্তিত
    // রাখা হলো (highlight/scroll-to-item/voice-AI ইনডেক্সিং, admin edit/delete —
    // সবকিছু এই page-based ইনডেক্সিং-এর ওপর নির্ভরশীল, পুরো ফাইল জুড়ে ছড়ানো, তাই
    // continuous-append এ রিরাইট করা এই ধাপে ঝুঁকিপূর্ণ) — শুধু পরের-পাতা-লোডের
    // ট্রিগারটা ম্যানুয়াল বাটন-ট্যাপ থেকে স্ক্রল-পজিশনে সরানো হলো। বাটনও রয়ে গেছে
    // (এক লাফে/অ্যাক্সেসিবিলিটির জন্য) — দুটোই একই goToPage() কল করে, দুবার একসাথে
    // ট্রিগার হলেও goToPage()-এর নিজের "safePage == currentPage হলে no-op" গার্ড
    // ডাবল-লোড আটকায়।
    val isNearListEnd by remember {
        derivedStateOf {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            pagedQuestions.isNotEmpty() && lastVisible >= pagedQuestions.lastIndex - 3
        }
    }
    LaunchedEffect(isNearListEnd, safeCurrentPage, isLastPage, vmState.questionsLoading) {
        if (isNearListEnd && !isLastPage && !vmState.questionsLoading) {
            viewModel.goToPage(safeCurrentPage + 1)
        }
    }

    // ── QBank: 👁️/⌨️ আইকন দুটো টপবারে শুধু তখনই দেখা যাবে যখন এই পাতায় (page)
    // কমপক্ষে একটা Written প্রশ্ন আছে — MCQ-ভিত্তিক subtopic-এ এই আইকন দুটোর
    // কোনো effect নেই, তাই দেখানোরও দরকার নেই। Study mode-এ আগের মতোই সবসময় দেখা যায়। ──
    val hasWrittenOnPage = remember(pagedQuestions) { pagedQuestions.any { it.isWritten() } }

    val readingIdx by remember { derivedStateOf { pageOffset + listState.firstVisibleItemIndex } }
    LaunchedEffect(readingIdx) { viewModel.updateReadingIndex(readingIdx) }

    // ── এক্সটার্নাল কিবোর্ড (Quiz/QBank): 1-4 = অপশন বাছা, ←/→ (বা ↑/↓) = আগের/পরের প্রশ্ন।
    // মাউস/টাচ ছাড়াই চলে; টাচ-ইউজারের কিছু বদলায় না (প্রথম কী চাপার আগে কোনো হাইলাইট নেই)। ──
    val kbFocus = remember { FocusRequester() }
    var kbIdx by remember { mutableStateOf(0) }
    var kbActive by remember { mutableStateOf(false) }
    var kbScrolling by remember { mutableStateOf(false) }
    var kbOption by remember { mutableStateOf(0) }                       // ↑/↓-এ বাছা অপশন (০ = কিছু না)
    var editMenuOpenId by remember { mutableStateOf<String?>(null) }       // Ctrl+E — এই প্রশ্নের এডিট মেনু খোলা
    var techniqueOpenId by remember { mutableStateOf<String?>(null) }    // Ctrl+T — এই প্রশ্নে টেকনিক-ডায়ালগ খোলা
    LaunchedEffect(kbIdx) { kbOption = 0 }
    LaunchedEffect(listState.firstVisibleItemIndex) {
        // হাতে স্ক্রল করলে কিবোর্ডের "বর্তমান প্রশ্ন" ও সেখানে সরে আসে
        if (!kbScrolling) kbIdx = listState.firstVisibleItemIndex
    }
    LaunchedEffect(showSubmitDialog, reportIdx, techniqueOpenId) {
        // ডায়ালগ বন্ধ হলে ফোকাস ফিরিয়ে আনা, নইলে কী-ইভেন্ট আর আসে না
        if (mode != StudyMode.STUDY && !showSubmitDialog && reportIdx < 0 && techniqueOpenId == null) runCatching { kbFocus.requestFocus() }
    }
    // ── FIX: উত্তর দেওয়ার পর (বা প্রশ্ন বদলালে) কিবোর্ড-ফোকাস অন্য কোথাও (নিচের Prev/Next নেভ বার) চলে যেত,
    // তখন ←/→ কী আর এই হ্যান্ডলারে আসত না — সিস্টেম নিজে ফোকাস সরিয়ে নেভ-বারে নিয়ে যেত।
    // এখন প্রতিবার উত্তর/প্রশ্ন বদলের পর ফোকাস আবার কিবোর্ড-বক্সে ফিরিয়ে আনা হয়। ──
    val answeredSig = questions.count { it.answerState !is AnswerState.Unanswered }
    LaunchedEffect(answeredSig, kbIdx) {
        if (mode != StudyMode.STUDY && !showSubmitDialog && reportIdx < 0 && techniqueOpenId == null) {
            kotlinx.coroutines.delay(80)   // রিকম্পোজিশন/AI-ব্যাখ্যা বক্স বসার পরে
            runCatching { kbFocus.requestFocus() }
        }
    }
    val kbKeyHandler: (androidx.compose.ui.input.key.KeyEvent) -> Boolean = handler@{ ev ->
        if (mode == StudyMode.STUDY || ev.type != KeyEventType.KeyDown || pagedQuestions.isEmpty()) return@handler false
        fun goTo(target: Int) {
            val t = target.coerceIn(0, pagedQuestions.lastIndex)
            kbActive = true
            kbIdx = t
            scrollScope.launch {
                kbScrolling = true
                listState.animateScrollToItem(t)
                kbScrolling = false
            }
        }
        // Ctrl+T = বর্তমান প্রশ্নে টেকনিক যোগ করার বক্স সরাসরি খোলো (টাইপ করে Ctrl+S দিলেই সেভ)
        if (ev.isCtrlPressed) {
            return@handler if (ev.key == Key.T || (ev.key == Key.E && vmState.isAdmin)) {
                kbActive = true
                // স্ক্রিনে যে প্রশ্নটা সবচেয়ে বেশি দেখা যাচ্ছে (ইউজার এখন যেটা পড়ছে) সেটাতেই খোলে —
                // firstVisibleItemIndex নয়, কারণ ওটা অর্ধেক-স্ক্রল-হয়ে-যাওয়া আগের প্রশ্নও হতে পারে
                val li = listState.layoutInfo
                val best = li.visibleItemsInfo.maxByOrNull { it ->
                    val top = maxOf(it.offset, li.viewportStartOffset)
                    val bottom = minOf(it.offset + it.size, li.viewportEndOffset)
                    bottom - top
                }
                val curIdx = (best?.index ?: kbIdx).coerceIn(0, pagedQuestions.lastIndex)
                kbIdx = curIdx
                pagedQuestions.getOrNull(curIdx)?.let {
                    if (ev.key == Key.E) editMenuOpenId = it.id else techniqueOpenId = it.id
                }
                true
            } else false
        }
        val cur = pagedQuestions.getOrNull(kbIdx)
        val availOpts = if (cur != null && cur.isMcq() && cur.answerState !is AnswerState.McqSelected)
            listOf(1 to cur.optionA, 2 to cur.optionB, 3 to cur.optionC, 4 to cur.optionD)
                .filter { it.second.isNotBlank() }.map { it.first }
        else emptyList()
        val opt = when (ev.key) {
            Key.One, Key.NumPad1 -> 1
            Key.Two, Key.NumPad2 -> 2
            Key.Three, Key.NumPad3 -> 3
            Key.Four, Key.NumPad4 -> 4
            else -> 0
        }
        when {
            // ←/→ = আগের/পরের প্রশ্ন
            ev.key == Key.DirectionRight -> { goTo(kbIdx + 1); true }
            ev.key == Key.DirectionLeft  -> { goTo(kbIdx - 1); true }
            // ↑/↓ = অপশন বাছা (হাইলাইট সরে), Enter = কনফার্ম। উত্তর দেওয়া/Written প্রশ্নে সাধারণ স্ক্রল চলবে
            ev.key == Key.DirectionDown && availOpts.isNotEmpty() -> {
                kbActive = true
                val i = availOpts.indexOf(kbOption)
                kbOption = if (i < 0) availOpts.first() else availOpts[(i + 1) % availOpts.size]
                true
            }
            ev.key == Key.DirectionUp && availOpts.isNotEmpty() -> {
                kbActive = true
                val i = availOpts.indexOf(kbOption)
                kbOption = if (i < 0) availOpts.last() else availOpts[(i - 1 + availOpts.size) % availOpts.size]
                true
            }
            (ev.key == Key.Enter || ev.key == Key.NumPadEnter) && kbOption > 0 && cur != null && kbOption in availOpts -> {
                viewModel.answerMcq(realIndexById[cur.id] ?: (pageOffset + kbIdx), kbOption)
                kbOption = 0
                true
            }
            // 1-4 = সরাসরি অপশন বাছা
            opt > 0 -> {
                kbActive = true
                if (cur != null && opt in availOpts) {
                    viewModel.answerMcq(realIndexById[cur.id] ?: (pageOffset + kbIdx), opt)
                }
                true
            }
            else -> false
        }
    }

    // ── Back button = Android system back ──
    BackHandler { onBack() }

    // ── QBank "মূল প্রশ্নপত্র": হেডারের বাটন দিয়ে খোলে/বন্ধ হয়; ছবিগুলো রিডিং-প্রগ্রেস বারের নিচে দেখায়।
    // Admin-এর ছবি-আপলোডও এখন এখানেই (আগে প্রতিটা প্রশ্নের এডিট-বাটনের নিচে ছিল) ──
    var paperExpanded by remember { mutableStateOf(false) }
    val paperCtx   = androidx.compose.ui.platform.LocalContext.current
    val paperScope = rememberCoroutineScope()
    var paperUploading by remember { mutableStateOf(false) }
    var paperError     by remember { mutableStateOf<String?>(null) }
    var paperProgress  by remember { mutableStateOf<String?>(null) }   // "২/৫" — একাধিক ছবি আপলোডের সময়
    var paperExtra     by remember { mutableStateOf(listOf<String>()) }
    val paperImages = remember(questions, paperExtra) {
        if (mode == StudyMode.QBANK)
            (questions.flatMap { it.questionPaperImageList() } + paperExtra).distinct()
        else emptyList()
    }
    // ── একসাথে একাধিক ছবি বাছা যায় (গ্যালারিতে multi-select); একটা একটা করে আপলোড হয়,
    // শেষে সব সফল ছবির লিংক একবারেই সেভ। কিছু ফেইল করলে যেগুলো গেছে সেগুলো থেকে যায়। ──
    val paperLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.GetMultipleContents()
    ) { uris: List<android.net.Uri> ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        val target = questions.firstOrNull() ?: return@rememberLauncherForActivityResult
        paperScope.launch {
            paperUploading = true; paperError = null
            val uploaded = mutableListOf<String>()
            var failed = 0
            var lastErr: String? = null
            uris.forEachIndexed { i, uri ->
                paperProgress = "${i + 1}/${uris.size}"
                when (val r = com.hanif.smartstudy.data.remote.CdnImageUploadService.uploadFromUri(
                    paperCtx, uri, "question-paper", "qp", maxDim = 1600   // প্রশ্নপত্র পড়ার জন্য বেশি রেজোলিউশন
                )) {
                    is com.hanif.smartstudy.data.remote.ApiResult.Success -> uploaded.add(r.data)
                    is com.hanif.smartstudy.data.remote.ApiResult.Error   -> { failed++; lastErr = r.message }
                }
            }
            if (uploaded.isNotEmpty()) {
                val all = (paperImages + uploaded).distinct()
                paperExtra = paperExtra + uploaded
                val sheetKey = target.sourceSheet.ifBlank { "QBank" }
                try {
                    onAdminEdit?.invoke(sheetKey, target.id, mapOf("QuestionPaper" to all.joinToString(",")), target.question.take(60))
                } catch (_: Exception) { }
            }
            if (failed > 0) paperError = "$failed টি ছবি আপলোড হয়নি" + (lastErr?.let { " — $it" } ?: "")
            paperProgress = null
            paperUploading = false
        }
    }

    BoxWithConstraints(
        Modifier.fillMaxSize()
            .focusRequester(kbFocus)
            .onKeyEvent(kbKeyHandler)
            .focusable()
    ) {
        Scaffold(
            topBar = {
                QuestionTopBar(
                    mode     = mode,
                    subject  = subject,
                    subTopic = subTopic,
                    qbankTitle = qbankTitle,
                    qbankInstitution = qbankInstitution,
                    answered = answered,
                    total    = questions.size,
                    onBack   = onBack,
                    onSubmit = if (mode != StudyMode.STUDY && mode != StudyMode.QBANK) {{ showSubmitDialog = true }} else null,
                    studyRevealMode = studyRevealMode,
                    onToggleStudyRevealMode = onToggleStudyRevealMode,
                    studyRecallMode = studyRecallMode,
                    onToggleStudyRecallMode = onToggleStudyRecallMode,
                    hasWrittenQuestions = hasWrittenOnPage,
                    isAdmin = vmState.isAdmin,
                    isReviewMode = vmState.isReviewMode,
                    onToggleReviewMode = { viewModel.toggleReviewMode() },
                    isSelectMode = isSelectMode,
                    onToggleSelectMode = if (onAdminMoveQuestions != null) {
                        {
                            isSelectMode = !isSelectMode
                            if (!isSelectMode) selectedQuestionIds.clear()
                        }
                    } else null,
                    isAdminControlsExpanded = vmState.isAdminControlsExpanded,
                    onToggleAdminControls = { viewModel.toggleAdminControlsExpanded() },
                    // ── QBank: "মূল প্রশ্নপত্র" বাটন এখন হেডারে ──
                    onToggleQbankPaper = if (mode == StudyMode.QBANK) { { paperExpanded = !paperExpanded } } else null,
                    qbankPaperCount    = paperImages.size,
                    qbankPaperEnabled  = paperImages.isNotEmpty() || vmState.isAdmin,
                    qbankPaperExpanded = paperExpanded,
                    // ── 📍 মুভ আইকনের পাশের ▾ মেনু: লাস্ট মুভ / লাস্ট টেকনিক ──
                    onGoLastMove = if (onAdminMoveQuestions != null) { { goToLastMove() } } else null,
                    lastMoveLabel = { lastMoveLabel() },
                    onGoLastTechnique = { goToLastTechnique() },
                    lastTechniqueLabel = { lastTechniqueLabel() }
                )
            },
            snackbarHost = { SnackbarHost(moveSnackbarHostState) }
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding)) {

                // Timer bar — ঘড়ি আইকনের বদলে "X/Y উত্তর" (Quiz/QBank মোডে)
                if (mode != StudyMode.STUDY && totalTime > 0) {
                    TimerBar(
                        timerSec = timerSec, totalSec = totalTime,
                        leadingContent = {
                            Text(
                                "$answered/${questions.size} উত্তর",
                                fontSize = 12.sp, fontWeight = FontWeight.Bold,
                                color = Color(0xFF059669), fontFamily = NotoSansBengali
                            )
                        }
                    )
                }

                // ── Quiz: প্রতি ১০ প্রশ্নে sticky top banner ──
                if (mode != StudyMode.STUDY) {
                    QuizBannerEvery10(
                        currentQuestionIndex = readingIdx,
                        adUnitId = AdManager.BANNER_QUIZ_LIST
                    )
                }

                // ── Study mode: bottom sticky banner ──
                // (Box layout এর নিচে আলাদাভাবে দেখানো হবে)

                // Reading progress bar
                ReadingProgressBar(current = readingIdx + 1, total = effectiveTotal)

                // ── নম্বর-গ্রিড: ১০টার বেশি প্রশ্ন থাকলে যেকোনো নম্বরে লাফ + সঠিক/ভুল/বাকি এক নজরে ──
                if (pagedQuestions.size > 10) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.End
                    ) {
                        Text(
                            "▦ সব নম্বর",
                            fontSize = 12.sp, fontWeight = FontWeight.SemiBold, fontFamily = NotoSansBengali,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f))
                                .clickable { showNumberSheet = true }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }

                // ── QBank: MCQ / Written আলাদা ট্যাব ──
                if (qbankSplit && forceTypeTab == null) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            Triple(0, "🔘 MCQ", qbankMcqCount),
                            Triple(1, "✍️ Written", qbankWrittenCount)
                        ).forEach { (tab, label, count) ->
                            val selected = qbankTypeTab == tab
                            Box(
                                Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) Indigo600 else MaterialTheme.colorScheme.surfaceVariant)
                                    .clickable { qbankTypeTabState = tab }
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    "$label ($count)",
                                    fontFamily = NotoSansBengali, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                                    color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // ── QBank: "মূল প্রশ্নপত্র" বাটন হেডারে সরানো হয়েছে (QuestionTopBar)।
                // বাটন চাপলে এখানে ছবিগুলো খোলে। ──
                if (mode == StudyMode.QBANK && paperExpanded && (paperImages.isNotEmpty() || vmState.isAdmin)) {
                    Box(Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                        com.hanif.smartstudy.ui.shared.QuestionPaperImagesPanel(
                            urls        = paperImages,
                            modifier    = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            isAdmin     = vmState.isAdmin && onAdminEdit != null,
                            isUploading = paperUploading,
                            errorMsg    = paperError,
                            uploadProgress = paperProgress,
                            onAddImage  = { paperLauncher.launch("image/*") }
                        )
                    }
                }

                // ── Study Nav Phase 4: 🎯 Exam Focus / ⚡ Quick Notes / 📝 Practice / 🔴 Wrong Review /
                // 🗓 Routine / ⏱ Focus — শুধু Study মোডে, LazyColumn-এর বাইরে (তাই আইটেম-ইনডেক্স-ভিত্তিক
                // স্ক্রলিং/হাইলাইট লজিক অপরিবর্তিত থাকে) ──
                if (mode == StudyMode.STUDY && subTopic.isNotBlank()) {
                    StudyTopicToolbar(
                        viewModel     = viewModel,
                        subject       = subject,
                        topic         = subTopic,
                        questions     = pagedQuestions,
                        onStudyAction = onStudyAction
                    )
                }

                // ⚠️ BUG FIX ("টপিকে ক্লিক করলে প্রশ্ন দেখা যাচ্ছে না — সম্পূর্ণ ফাঁকা
                // স্ক্রিন"): আগে pagedQuestions খালি থাকলে LazyColumn-ও খালি থাকত —
                // স্ক্রিনে না কোনো লোডিং ইন্ডিকেটর, না এরর মেসেজ, না রিট্রাই বাটন —
                // দেখতে মনে হতো অ্যাপ ভেঙে গেছে। এখন লোডিং/এরর/খালি — তিনটা অবস্থাই
                // স্পষ্ট মেসেজ + "🔄 আবার চেষ্টা করুন" বাটন সহ দেখানো হয় (সাময়িক
                // নেটওয়ার্ক/GAS ব্যর্থতার পর সরাসরি এখান থেকেই রিট্রাই করা যায়,
                // Back চেপে আবার টপিকে ঢোকা লাগবে না)।
                if (pagedQuestions.isEmpty()) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            if (vmState.isLoading) {
                                CircularProgressIndicator()
                                Spacer(Modifier.height(12.dp))
                                Text("লোড হচ্ছে...", fontFamily = NotoSansBengali, fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            } else {
                                Text(
                                    vmState.error ?: "কোনো প্রশ্ন পাওয়া যায়নি",
                                    fontFamily = NotoSansBengali, fontSize = 13.sp,
                                    textAlign = TextAlign.Center,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 24.dp)
                                )
                                Spacer(Modifier.height(14.dp))
                                Button(onClick = { viewModel.navigateToSubTopicLazy(subTopic) }) {
                                    Text("🔄 আবার চেষ্টা করুন", fontFamily = NotoSansBengali)
                                }
                            }
                        }
                    }
                } else {
                // ── 📝 টেকনিক/ব্যাখ্যার অসমাপ্ত ড্রাফট — সবসময় উপরে আটকানো (প্রশ্ন নিচে নামলেও) ──
                TechniqueDraftStrip(
                    questions  = pagedQuestions,
                    userId     = currentUser?.phone.orEmpty(),
                    pageOffset = pageOffset,
                    onOpen     = { qid, existingId ->
                        val i = pagedQuestions.indexOfFirst { it.id == qid }
                        if (i >= 0) scrollScope.launch {
                            listState.animateScrollToItem(i)
                            // নতুন-এন্ট্রির ড্রাফট সরাসরি খোলে; এডিটের ড্রাফট প্রশ্নের নিচের 📝 চিপ থেকে খোলে
                            if (existingId.isBlank()) techniqueOpenId = qid
                        }
                    }
                )
                // Question list
                LazyColumn(
                    state               = listState,
                    modifier            = Modifier.weight(1f),
                    contentPadding      = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 100.dp),
                    verticalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    itemsIndexed(pagedQuestions, key = { _, q -> q.id }) { localIdx, q ->
                        val globalIdx = pageOffset + localIdx   // দেখানোর নম্বর
                        val vmIdx = realIndexById[q.id] ?: globalIdx   // ViewModel-এর আসল index
                        val isHighlighted = q.id == activeHighlightId
                        // ── চেকমার্ক দিলে (study mode) পরের প্রশ্ন কার্ডটা স্মুথলি
                        //    স্ক্রল হয়ে স্ক্রিনে উঠে আসবে — এটা শুধুই স্ক্রল অ্যানিমেশন,
                        //    ডেটার আসল অর্ডার এখনই পাল্টাচ্ছে না (সেটা সাবটপিক পরের বার
                        //    খুললে হবে, ViewModel-এর loadQuestions-এই sort হয়) ──
                        val onStudyDoneWithScroll: () -> Unit = {
                            viewModel.toggleStudyDone(q.id)
                            scrollScope.launch {
                                val nextLocalIdx = (localIdx + 1).coerceAtMost(pagedQuestions.lastIndex)
                                listState.animateScrollToItem(nextLocalIdx)
                            }
                        }
                        // ── ⌨️ রিকল-টাইপিং মোড: ঠিক/ভুল বেছে Enter/ট্যাপ করলে এই প্রশ্নটা
                        //    "পড়া হয়েছে" মার্ক হবে, তারপর পরের প্রশ্নে স্ক্রল করে সেই
                        //    প্রশ্নের টাইপ-বক্সে সরাসরি কার্সর ফোকাস করে দেওয়া হয় — পুরোটা
                        //    কীবোর্ড দিয়েই এক প্রশ্ন থেকে পরের প্রশ্নে চলে যাওয়া যায় ──
                        val onRecallGradedAdvance: (Boolean) -> Unit = {
                            viewModel.toggleStudyDone(q.id)
                            scrollScope.launch {
                                val nextLocalIdx = (localIdx + 1).coerceAtMost(pagedQuestions.lastIndex)
                                listState.animateScrollToItem(nextLocalIdx)
                                if (nextLocalIdx != localIdx) {
                                    val nextQ = pagedQuestions.getOrNull(nextLocalIdx)
                                    if (nextQ != null) {
                                        kotlinx.coroutines.delay(120)
                                        runCatching { recallFocusRequesterFor(nextQ.id).requestFocus() }
                                    }
                                }
                            }
                        }
                        // ── QBank: Written প্রশ্নে ঠিক/ভুল গ্রেড হয়ে গেলে (AI দিয়ে অটো-চেক
                        // বা ম্যানুয়াল বাটনে) স্বয়ংক্রিয়ভাবে পরের প্রশ্নে স্ক্রল হয়ে যায় —
                        // Study-র রিকল-টাইপিং মোডের মতোই একই আচরণ। অন্য মোডে (Quiz/Model
                        // Test) আগের মতোই শুধু ফলাফল সেভ হয়, স্ক্রল হয় না। ──
                        val onWrittenSelfGradeAdvance: (Boolean) -> Unit = { correct ->
                            viewModel.answerWrittenSelfGrade(vmIdx, correct)
                            if (mode == StudyMode.QBANK) {
                                scrollScope.launch {
                                    val nextLocalIdx = (localIdx + 1).coerceAtMost(pagedQuestions.lastIndex)
                                    listState.animateScrollToItem(nextLocalIdx)
                                }
                            }
                        }
                        // ── Study mode-এ "পড়া হয়েছে" টিক দিলে আইটেম লিস্টের নিচে চলে যায় —
                        //    animateItemPlacement() দিয়ে এই পজিশন-চেঞ্জটা হালকা স্মূথ এনিমেশনে
                        //    হয়, পুরো স্ক্রিন/স্ক্রল জাম্প করে না, বাকি আইটেমগুলো নিজ জায়গায়
                        //    স্মূথভাবে সরে আসে আর পরের প্রশ্নটা এমনিতেই ভেসে ওঠে ──
                        // ── Phase 6: group_id-aware রেন্ডারিং — multi-part প্রশ্নের (একই
                        // instruction থেকে আসা কয়েকটা sub-question, Admin App-এর 🔗 Group Mode
                        // দিয়ে যোগ করা, যেমন "কারক নির্ণয় কর" এর ৫টা sub-question) প্রথম
                        // sub-question এর ঠিক আগে একটা connector-header, আর প্রতিটা grouped
                        // আইটেমেই একটা "সেট x/y" ব্যাজ দেখায় — শুধুই display, স্কোরিং/উত্তর
                        // এখনো প্রতিটা প্রশ্নে সম্পূর্ণ আলাদাভাবেই হয় (নিচের viewModel.answerMcq/
                        // answerWritten কল globalIdx/q.id ধরেই কাজ করে, তাতে কিছু বদলায়নি)।
                        // ⚠️ groupSize/position এই পাতায় (pagedQuestions, বর্তমানে loaded ৫০টা)
                        // যতগুলো আছে তা দিয়েই হিসাব হয় — কোনো group পেজ-বাউন্ডারিতে ভেঙে গেলে
                        // (পাতার একদম শেষ প্রশ্ন থেকে গ্রুপ শুরু হলে) সংখ্যাটা ভুল দেখাতে পারে,
                        // এটা গ্রহণযোগ্য edge case (Admin App-এর ModelTestGenerator-এর মতো এখানে
                        // group কখনো "ভাঙা" হয় না, শুধু বড় গ্রুপের count কখনো আন্ডার-কাউন্ট হতে পারে)।
                        Column(
                            modifier = Modifier.animateItemPlacement(
                                animationSpec = tween(durationMillis = 350, easing = FastOutSlowInEasing)
                            ).then(
                                // কিবোর্ডে বর্তমান প্রশ্নের হালকা বর্ডার (শুধু কিবোর্ড ব্যবহার করলে)
                                if (kbActive && mode != StudyMode.STUDY && localIdx == kbIdx)
                                    Modifier.border(2.dp, Indigo600.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
                                else Modifier
                            )
                        ) {
                        // ── Review System (Admin-only) — বড় ✓ বাটন, টাচ করলেই reviewed
                        // মার্ক/আনমার্ক হয়ে যায় (GAS + Room-এ লেখা হয়), আর নতুন-মার্ক করলে
                        // পরের প্রশ্ন কার্ডটা স্মুথলি স্ক্রল হয়ে ওপরে উঠে আসে — ঠিক Study
                        // mode-এর "পড়া হয়েছে" টিকের মতোই আচরণ (কার্ড হাইড হয় না)। student-
                        // দের কাছে সম্পূর্ণ অদৃশ্য (isReviewMode শুধু admin-এর জন্যই true হয়)।
                        if (vmState.isReviewMode && mode != StudyMode.QBANK) {
                            ReviewTickButton(
                                reviewed = q.reviewed,
                                onClick = {
                                    val nowMarking = !q.reviewed
                                    viewModel.markReviewed(q.id, nowMarking)
                                    if (nowMarking) {
                                        scrollScope.launch {
                                            val nextLocalIdx = (localIdx + 1).coerceAtMost(pagedQuestions.lastIndex)
                                            listState.animateScrollToItem(nextLocalIdx)
                                        }
                                    }
                                }
                            )
                        }
                        // ── Admin "Move" সিলেক্ট-মোড — চেকবক্স, ReviewTickButton-এর মতোই
                        // student-দের কাছে অদৃশ্য (isSelectMode শুধু isAdmin হলেই চালু হয়) ──
                        if (isSelectMode && vmState.isAdmin) {
                            val checked = selectedQuestionIds.contains(q.id)
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (checked) selectedQuestionIds.remove(q.id) else selectedQuestionIds.add(q.id)
                                    }
                                    .padding(horizontal = 4.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = {
                                        if (it) selectedQuestionIds.add(q.id) else selectedQuestionIds.remove(q.id)
                                    },
                                    colors = CheckboxDefaults.colors(checkedColor = Indigo600)
                                )
                                Text(
                                    if (checked) "✅ Move করার জন্য সিলেক্টেড" else "সিলেক্ট করতে ট্যাপ করুন",
                                    fontFamily = NotoSansBengali, fontSize = 11.sp,
                                    color = if (checked) Indigo600 else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (q.isGrouped()) {
                            val groupItems = pagedQuestions.filter { it.groupId == q.groupId }
                            val position   = groupItems.indexOfFirst { it.id == q.id } + 1
                            val groupSize  = groupItems.size
                            if (localIdx == 0 || pagedQuestions[localIdx - 1].groupId != q.groupId) {
                                GroupConnectorHeader(groupSize = groupSize)
                            }
                            GroupPositionBadge(position = position, groupSize = groupSize)
                        }
                        if (isHighlighted) {
                            // ── Report-resolved glow highlight ─────────────────
                            val hlTransition = rememberInfiniteTransition(label = "reportResolvedHL")
                            val hlAlpha by hlTransition.animateFloat(
                                initialValue = 0.08f, targetValue = 0.32f,
                                animationSpec = infiniteRepeatable(tween(550, easing = FastOutSlowInEasing), RepeatMode.Reverse),
                                label = "hlAlpha"
                            )
                            val hlBorder by hlTransition.animateFloat(
                                initialValue = 0.4f, targetValue = 1.0f,
                                animationSpec = infiniteRepeatable(tween(550, easing = FastOutSlowInEasing), RepeatMode.Reverse),
                                label = "hlBorder"
                            )
                            val hlScale by hlTransition.animateFloat(
                                initialValue = 1.0f, targetValue = 1.012f,
                                animationSpec = infiniteRepeatable(tween(550, easing = FastOutSlowInEasing), RepeatMode.Reverse),
                                label = "hlScale"
                            )
                            val resolvedGreen = Color(0xFF10B981)
                            Box(
                                modifier = Modifier
                                    .graphicsLayer(scaleX = hlScale, scaleY = hlScale)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(resolvedGreen.copy(alpha = hlAlpha))
                                    .border(2.dp, resolvedGreen.copy(alpha = hlBorder), RoundedCornerShape(16.dp))
                            ) {
                                QuestionCard(
                                    index       = globalIdx,
                                    item        = q,
                                    kbOption    = if (kbActive && localIdx == kbIdx) kbOption else 0,
                                    openTechniqueSignal = techniqueOpenId == q.id,
                                    onTechniqueSignalConsumed = { techniqueOpenId = null },
                                    openEditMenuSignal = editMenuOpenId == q.id,
                                    onEditMenuConsumed = { editMenuOpenId = null },
                                    mode        = mode,
                                    totalCount  = questions.size,
                                    onMcqAnswer = { opt -> viewModel.answerMcq(vmIdx, opt) },
                                    onWritten   = { text -> viewModel.answerWritten(vmIdx, text) },
                                    onWrittenDraft = { text -> viewModel.updateWrittenDraft(q.sourceKey(), text) },
                                    isModelTest = isModelTest,
                                    onWrittenSelfGrade = onWrittenSelfGradeAdvance,
                                    onBookmark  = { viewModel.toggleBookmark(q.id) },
                                    onStudyDone = onStudyDoneWithScroll,
                                    onReport    = { reportIdx = vmIdx },
                                    currentUser = currentUser,
                                    onAdminRefresh = { viewModel.adminRefreshContent() },
                                // ── Admin "Move" (ফাইল ম্যানেজারের মতো) — এক/একাধিক সিলেক্ট করা প্রশ্ন অন্য
    // Subject/Topic-এ move করে। sheet ঠিক onAdminDelete/onAdminEdit-এর মতোই ("Quiz"/
    // "QBank"/"Study")। null দিলে (student view) সিলেক্ট-মোড টগলটাই দেখানো হয় না। ──
    onAdminMoveQuestions: ((sheet: String, ids: List<String>, newSubject: String, newSubTopic: String) -> Unit)? = null,
    // ── Move/কপি ডায়ালগের Subject ও Topic তালিকায় Rename/Delete — sheet হলো ডায়ালগ যে sheet-এর
    // তালিকা দেখাচ্ছে সেটা (QBank-এ \"Quiz\", কারণ QBank-এ \"move\" মানে Quiz-এ কপি)। null হলে
    // ডায়ালগে ✏️ Rename/Delete বাটন দেখানো হয় না ──
    onAdminRenameSubject : ((sheet: String, oldName: String, newName: String) -> Unit)? = null,
    onAdminDeleteSubject : ((sheet: String, name: String) -> Unit)? = null,
    onAdminRenameSubTopic: ((sheet: String, subject: String, oldName: String, newName: String) -> Unit)? = null,
    onAdminDeleteSubTopic: ((sheet: String, subject: String, name: String) -> Unit)? = null,
    // ── QBank দুই-ভাগ (MCQ | লিখিত) — বাইরের QBankTwoPartBar ট্যাব ঠিক করে দিলে (০ = MCQ, ১ = লিখিত) ──
    forceTypeTab: Int? = null,
    // ── "প্রশ্ন" এডিটের সময় "🔄 Regenerate" বাটন দিয়ে AI দিয়ে অপশন/উত্তর আবার
    // জেনারেট করা — ডিফল্টভাবেই এই স্ক্রিনের নিজের viewModel (উপরের প্যারামিটার)
    // ব্যবহার করে, তাই CoreScreen.kt বা অন্য কোনো caller-এ আলাদা করে কিছু যোগ
    // করতে হবে না — এমনিতেই কাজ করবে। ইচ্ছা করলে override করাও যায় ──
    onRegenerateOptions: (suspend (String) -> com.hanif.smartstudy.data.remote.RegeneratedMcq?)? =
        { q -> viewModel.regenerateMcqOptions(q) },
    // ── Study Nav Phase 4: Study টুলবার থেকে অন্য ট্যাবে যাওয়া (Practice/Wrong Review) ──
    onStudyAction: ((StudyAction) -> Unit)? = null
) {
    // ── QBank: MCQ আর Written প্রশ্ন আলাদা ট্যাবে দেখানো। দুই ধরনের প্রশ্নই থাকলে
    // তবেই ট্যাব দেখায়; `questions` এখন ফিল্টার করা লিস্ট, আসল পুরো লিস্ট `allQuestions`
    // (ViewModel-এর index আসল লিস্ট ধরে চলে, তাই vmIdx দিয়ে ম্যাপ করা হয়)। ──
    val allQuestions = questions
    var qbankTypeTabState by rememberSaveable { mutableStateOf(0) }   // 0 = MCQ, 1 = Written
    // forceTypeTab != null হলে বাইরের দুই-ভাগ বার (QBankTwoPartBar) ট্যাব ঠিক করে দেয়, ভেতরের ট্যাব-সারি লুকানো থাকে
    val qbankTypeTab = forceTypeTab ?: qbankTypeTabState
    val qbankMcqCount = remember(allQuestions) { allQuestions.count { !it.isWritten() } }
    val qbankWrittenCount = remember(allQuestions) { allQuestions.count { it.isWritten() } }
    val qbankSplit = mode == StudyMode.QBANK && qbankMcqCount > 0 && qbankWrittenCount > 0
    @Suppress("NAME_SHADOWING")
    val questions = if (qbankSplit) {
        if (qbankTypeTab == 0) allQuestions.filter { !it.isWritten() } else allQuestions.filter { it.isWritten() }
    } else allQuestions
    // ── FIX (পরের পেজে অপশন সিলেক্ট হচ্ছিল না): `allQuestions` এ শুধু বর্তমান পেজের প্রশ্ন
    // থাকে, তাই এর index পেজ-লোকাল (০..৪৯)। কিন্তু ViewModel (answerMcq ইত্যাদি) নিজে
    // currentPage*PAGE_SIZE বাদ দিয়ে লোকাল index বানায় — ফলে ২য়+ পেজে ঋণাত্মক index হয়ে
    // getOrNull() null দিত, ট্যাপ চুপচাপ হারিয়ে যেত। এখন এখানেই পেজের base যোগ করে
    // গ্লোবাল index পাঠানো হচ্ছে, যাতে ViewModel-এর বিয়োগের পর সঠিক লোকাল index মেলে। ──
    val vmPageBase = if (mode == StudyMode.QBANK) 0 else currentPage * QuizViewModel.PAGE_SIZE
    val realIndexById = remember(allQuestions, vmPageBase) { allQuestions.withIndex().associate { it.value.id to (vmPageBase + it.index) } }
    // QBank-এ পেজিনেশন নেই — সব প্রশ্ন এক পেজে (pageSize বিশাল ধরা হয়)
    val pageSize = if (mode == StudyMode.QBANK) Int.MAX_VALUE else QuizViewModel.PAGE_SIZE
    // totalQuestions Room থেকে — questions.size শুধু current page এর count
    val effectiveTotal = if (qbankSplit) questions.size else if (totalQuestions > 0) totalQuestions else questions.size
    val totalPages = if (mode == StudyMode.QBANK) 1 else (effectiveTotal + pageSize - 1) / pageSize
    val safeCurrentPage = currentPage.coerceIn(0, (totalPages - 1).coerceAtLeast(0))
    val pageOffset = safeCurrentPage * pageSize
    // questions এখন শুধু current page এর data (Room থেকে loaded)
    val pagedQuestions = questions   // already paged from Room
    val isLastPage = safeCurrentPage >= totalPages - 1
    val listState = rememberLazyListState()
    val scrollScope = rememberCoroutineScope()
    var reportIdx by remember { mutableStateOf(-1) }
    var showSubmitDialog by remember { mutableStateOf(false) }
    var showNumberSheet by remember { mutableStateOf(false) }   // প্রশ্ন-নম্বর গ্রিড (১০টার বেশি প্রশ্নে)
    var activeHighlightId by remember { mutableStateOf<String?>(null) }
    // ── 🤖 প্রশ্ন-ভিত্তিক ভয়েস AI চ্যাট — কোন প্রশ্ন (local index, pagedQuestions-এর
    // ভেতরে) নিয়ে চ্যাট খোলা আছে। null মানে বন্ধ। "পরের প্রশ্ন" চাপলে/বললে +1 হয়ে
    // পরের প্রশ্নে চলে যায়, পেজের শেষ প্রশ্নে থাকলে বাটন/কমান্ড কাজ করে না (hasNext=false)। ──
    var voiceAiIdx by remember { mutableStateOf<Int?>(null) }

    // ── Study: "শুধু প্রশ্ন দেখ" মোড — এই টগলটা শুধু Study screen-এর
    //    টপবারেই থাকে (Settings/Menu-তে না), Quiz/QBank-এ এফেক্ট নেই।
    //    পছন্দটা DataStore-এ সেভ থাকে যাতে পরের বার Study খুললেও মনে থাকে। ──
    val ctxForPrefs = androidx.compose.ui.platform.LocalContext.current
    var studyRevealMode by remember { mutableStateOf(SessionManager(ctxForPrefs).isStudyRevealMode()) }
    val prefsScope = rememberCoroutineScope()
    val onToggleStudyRevealMode: () -> Unit = {
        val newValue = !studyRevealMode
        studyRevealMode = newValue
        prefsScope.launch {
            SessionManager(ctxForPrefs).setStudyRevealMode(newValue)
        }
    }

    // ── Study: ⌨️ রিকল-টাইপিং মোড — টগল করলে টাইপ-করে-উত্তর-মেলানো ফ্লো চালু/বন্ধ হয় ──
    var studyRecallMode by remember { mutableStateOf(SessionManager(ctxForPrefs).isStudyRecallMode()) }
    val onToggleStudyRecallMode: () -> Unit = {
        val newValue = !studyRecallMode
        studyRecallMode = newValue
        prefsScope.launch {
            SessionManager(ctxForPrefs).setStudyRecallMode(newValue)
        }
    }
    // প্রতিটা প্রশ্নের রিকল-টাইপিং টেক্সট-বক্সের FocusRequester — id অনুযায়ী ক্যাশ করা,
    // যাতে একটা প্রশ্ন গ্রেড করার পর পরেরটার বক্সে সরাসরি কার্সর ফোকাস করা যায়
    val recallFocusRequesters = remember { mutableMapOf<String, androidx.compose.ui.focus.FocusRequester>() }
    fun recallFocusRequesterFor(id: String) =
        recallFocusRequesters.getOrPut(id) { androidx.compose.ui.focus.FocusRequester() }

    // ── ⌨️ রিকল-টাইপিং মোডে Enter না চেপে টাইপ করার সময়ও প্রতি কি-স্ট্রোকে
    // এখানে (প্রশ্ন id অনুযায়ী) খসড়া উত্তর জমা থাকে — নিচের ফ্লোটিং "সাবমিট"
    // বাটন Enter চাপার অপেক্ষা না করেই এই খসড়া নিয়ে AI দিয়ে ম্যাচ করাতে পারে। ──
    val recallLiveDrafts = remember { androidx.compose.runtime.mutableStateMapOf<String, String>() }

    // ── নিচের ফ্লোটিং সাবমিট বাটনের ফলাফল — চেক চলছে কিনা (কতটার মধ্যে
    // কতটা হয়ে গেছে), আর সবগুলোর ফলাফল একসাথে (কয়টা সঠিক/কয়টা ভুল) ──
    var studySubmitChecking by remember { mutableStateOf(false) }
    var studySubmitProgress by remember { mutableStateOf(0 to 0) } // (checked, total)
    var studySubmitResults by remember { mutableStateOf<List<StudyBulkItem>?>(null) }
    var studySubmitShowDetails by remember { mutableStateOf(false) }

    // ── Admin "Move" (ফাইল ম্যানেজারের মতো) — এক/একাধিক প্রশ্ন সিলেক্ট করে অন্য
    // Subject/Topic-এ move করার জন্য। onAdminMoveQuestions না দিলে (student view) এই
    // টগলটাই দেখানো হয় না। ──
    var isSelectMode by remember { mutableStateOf(false) }
    val selectedQuestionIds = remember { mutableStateListOf<String>() }
    var showMoveQuestionsDialog by remember { mutableStateOf(false) }
    // ── একটা প্রশ্নের নিজস্ব 📦 Move বাটনে ট্যাপ করলে (কার্ডের মধ্যে থাকা single-move
    // আইকন) এখানে সেই প্রশ্নের id বসে — এটা selectedQuestionIds থেকে সম্পূর্ণ আলাদা,
    // তাই মাল্টিপল-সিলেকশনে অনেকগুলো মার্ক করা অবস্থায় মাঝে কোনো একটা প্রশ্নে single
    // move করলেও আগের মার্কগুলো কাটা/আনসিলেক্ট হয় না। null মানে single-move সক্রিয় নেই,
    // তখন নিচের floating bar-এর selectedQuestionIds দিয়েই বাল্ক move হয়। ──
    var singleMoveQuestionId by remember { mutableStateOf<String?>(null) }
    // ── ডায়ালগ এই মুহূর্তে আসলে কোন প্রশ্ন(গুলো) move করবে তার তালিকা — single-move
    // সক্রিয় থাকলে শুধু সেই একটা id, নাহলে মাল্টিপল-সিলেকশনের পুরো লিস্ট ──
    val moveTargetIds = singleMoveQuestionId?.let { listOf(it) } ?: selectedQuestionIds.toList()
    // ── কার্ডের Subject সেগমেন্টে ট্যাপ করলে false (Subject dropdown আগে খোলে),
    // Topic সেগমেন্টে ট্যাপ করলে true (বর্তমান Subject-এর Topic dropdown
    // সরাসরি/আগে থেকেই খোলা অবস্থায় দেখা যায় — এক ট্যাপেই কাজ হয়ে যায়) ──
    var moveDialogOpenTopicFirst by remember { mutableStateOf(false) }
    // ── onAdminEdit/onAdminDelete-এর মতোই "sheet" string — CoreScreen.kt-এর sheetKey
    // হিসাবের সাথে হুবহু মিলিয়ে (GAS/Room-এ এই ক্যাপিটালাইজড ফর্মটাই ব্যবহার হয়) ──
    val moveSheetKey = when (mode) {
        StudyMode.QUIZ  -> "Quiz"
        StudyMode.QBANK -> "QBank"
        StudyMode.STUDY -> "Study"
    }
    // ── QBank-এ "Move" = Quiz-এ কপি: QBank প্রশ্ন একই জায়গায় থাকে, আর destination
    // Subject/Topic তালিকা আসে Quiz থেকে (QBank-এর subject/topic বাল্ক আপলোডের সময়
    // শুধু ফরম্যাট মেলানোর জন্য দেওয়া — সেটা এখানে ব্যবহার হয় না) ──
    val isQBankCopyMode = mode == StudyMode.QBANK
    val movePickerSheetKey = if (isQBankCopyMode) "Quiz" else moveSheetKey
    // ── Move এখন সাথে সাথেই (dialog-এ confirm বাটন ছাড়াই) হয়ে যায় — ভুল ট্যাপে
    // move হয়ে গেলে ফেরানোর জন্য নিচে ৫ সেকেন্ডের "Undo" স্ন্যাকবার দেখানো হয়। ──
    val moveSnackbarHostState = remember { SnackbarHostState() }
    val moveSnackbarScope = rememberCoroutineScope()

    // ── 📍 লাস্ট মুভ: সেভ করা সর্বশেষ move-পজিশন + সেখানে স্ক্রল করার pending রিকোয়েস্ট ──
    val lastMoveKey = remember(moveSheetKey, subject, subTopic, qbankTitle, qbankInstitution) {
        buildLastMoveKey(moveSheetKey, subject, subTopic, qbankTitle, qbankInstitution)
    }
    var lastMoveRaw by remember(lastMoveKey) { mutableStateOf(readLastMoveRaw(ctxForPrefs, lastMoveKey)) }
    val lastMoveInfo = remember(lastMoveRaw) { lastMoveRaw?.let { parseLastMove(it) } }
    var pendingLastMove by remember { mutableStateOf<LastMoveInfo?>(null) }

    fun goToLastMove() {
        val info = lastMoveInfo
        if (info == null) {
            android.widget.Toast.makeText(ctxForPrefs, "এই প্রশ্নপত্রে এখনো কোনো প্রশ্ন Move করা হয়নি", android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        if (qbankSplit) {
            if (forceTypeTab != null) {
                if (forceTypeTab != info.tab) {
                    android.widget.Toast.makeText(
                        ctxForPrefs,
                        "লাস্ট মুভ ${if (info.tab == 0) "MCQ" else "লিখিত"} অংশে আছে — ওই অংশে যান",
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                    return
                }
            } else if (qbankTypeTabState != info.tab) {
                qbankTypeTabState = info.tab
            }
        }
        pendingLastMove = info
    }

    // pending থাকলে (ট্যাব/পেজ বদলে লিস্ট লোড হওয়ার পর) সঠিক প্রশ্নে স্ক্রল + হাইলাইট
    LaunchedEffect(pendingLastMove, pagedQuestions, safeCurrentPage, qbankTypeTab) {
        val p = pendingLastMove ?: return@LaunchedEffect
        if (pagedQuestions.isEmpty()) {
            kotlinx.coroutines.delay(1500)
            if (pagedQuestions.isEmpty()) pendingLastMove = null
            return@LaunchedEffect
        }
        val targetPage = if (pageSize == Int.MAX_VALUE) 0 else p.pos / pageSize
        var local: Int? = pagedQuestions.indexOfFirst { it.id == p.nextId }.takeIf { it >= 0 && p.nextId.isNotEmpty() }
            ?: pagedQuestions.indexOfFirst { it.id == p.prevId }
                .takeIf { it >= 0 && p.prevId.isNotEmpty() }
                ?.let { (it + 1).coerceAtMost(pagedQuestions.lastIndex) }
        if (local == null) {
            if (targetPage != safeCurrentPage) {
                viewModel.goToPage(targetPage)
                return@LaunchedEffect
            }
            local = (p.pos - pageOffset).coerceIn(0, pagedQuestions.lastIndex)
        }
        val finalLocal: Int = local
        val q = pagedQuestions.getOrNull(finalLocal)
        pendingLastMove = null
        scrollScope.launch {
            kotlinx.coroutines.delay(150)
            listState.animateScrollToItem(finalLocal)
            if (q != null) {
                activeHighlightId = q.id
                kotlinx.coroutines.delay(2500)
                if (activeHighlightId == q.id) activeHighlightId = null
            }
        }
    }

    // ── 📍 লাস্ট টেকনিক — এই লিস্টের প্রশ্নগুলোর মধ্যে সবচেয়ে সম্প্রতি টেকনিক যোগ করা প্রশ্ন ──
    var pendingTechniqueId by remember { mutableStateOf<String?>(null) }

    fun lastTechniqueQuestion() = run {
        val byId = allQuestions.associateBy { it.id }
        LastTechniqueTracker.recent(ctxForPrefs).firstNotNullOfOrNull { byId[it] }
    }
    fun lastTechniqueLabel(): String {
        val q = lastTechniqueQuestion() ?: return "💡 লাস্ট টেকনিক দেখুন (এখনো নেই)"
        val list = if (qbankSplit) { if (q.isWritten()) allQuestions.filter { it.isWritten() } else allQuestions.filter { !it.isWritten() } } else allQuestions
        val n = list.indexOfFirst { it.id == q.id }
        return if (n >= 0) "💡 লাস্ট টেকনিক দেখুন (প্রশ্ন #${vmPageBase + n + 1})" else "💡 লাস্ট টেকনিক দেখুন"
    }
    fun lastMoveLabel(): String =
        if (lastMoveInfo != null) "📍 লাস্ট মুভ দেখুন (প্রশ্ন #${lastMoveInfo.pos + 1})" else "📍 লাস্ট মুভ দেখুন (এখনো নেই)"
    fun goToLastTechnique() {
        val q = lastTechniqueQuestion()
        if (q == null) {
            android.widget.Toast.makeText(ctxForPrefs, "এই প্রশ্নপত্রে/পেজে এখনো কোনো টেকনিক যোগ করা হয়নি", android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        if (qbankSplit) {
            val tab = if (q.isWritten()) 1 else 0
            if (forceTypeTab != null) {
                if (forceTypeTab != tab) {
                    android.widget.Toast.makeText(ctxForPrefs, "লাস্ট টেকনিক ${if (tab == 0) "MCQ" else "লিখিত"} অংশে আছে — ওই অংশে যান", android.widget.Toast.LENGTH_SHORT).show()
                    return
                }
            } else if (qbankTypeTabState != tab) qbankTypeTabState = tab
        }
        pendingTechniqueId = q.id
    }
    LaunchedEffect(pendingTechniqueId, pagedQuestions, qbankTypeTab) {
        val id = pendingTechniqueId ?: return@LaunchedEffect
        val idx = pagedQuestions.indexOfFirst { it.id == id }
        if (idx < 0) return@LaunchedEffect        // ট্যাব বদলে লিস্ট আপডেট হওয়ার অপেক্ষা
        pendingTechniqueId = null
        scrollScope.launch {
            kotlinx.coroutines.delay(150)
            listState.animateScrollToItem(idx)
            activeHighlightId = id
            kotlinx.coroutines.delay(2500)
            if (activeHighlightId == id) activeHighlightId = null
        }
    }


    // ── বিস্তারিত লিস্টে কোনো ভুল প্রশ্নে ট্যাপ করলে ডায়ালগ বন্ধ করে সরাসরি
    // সেই প্রশ্নের কার্ডে স্ক্রল করে ২.৫ সেকেন্ড হাইলাইট করে দেখায় (রিপোর্ট
    // রেজল্ভড হাইলাইটের মতোই একই প্রক্রিয়া) ──
    fun scrollToAndHighlight(localIdx: Int, qId: String) {
        studySubmitResults = null
        studySubmitShowDetails = false
        scrollScope.launch {
            listState.animateScrollToItem(localIdx.coerceIn(0, pagedQuestions.lastIndex.coerceAtLeast(0)))
            activeHighlightId = qId
            kotlinx.coroutines.delay(2500)
            if (activeHighlightId == qId) activeHighlightId = null
        }
    }

    // ── Sound + Vibration feedback ──
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val feedbackEvent by viewModel.feedbackEvent.collectAsState()
    LaunchedEffect(feedbackEvent) {
        val isCorrect = feedbackEvent ?: return@LaunchedEffect
        if (isCorrect) {
            com.hanif.smartstudy.util.SoundManager.playCorrect()
            // সঠিক উত্তর: একটা ছোট confirmation vibration
            vibrate(ctx, longArrayOf(0, 60), -1)
        } else {
            com.hanif.smartstudy.util.SoundManager.playWrong()
            // ভুল উত্তর: দুটো ছোট jolt
            vibrate(ctx, longArrayOf(0, 80, 60, 80), -1)
        }
        viewModel.clearFeedback()
    }

    LaunchedEffect(highlightQuestionId, allQuestions) {
        val targetId = highlightQuestionId ?: return@LaunchedEffect
        val target = allQuestions.firstOrNull { it.id == targetId }
        if (qbankSplit && target != null && forceTypeTab == null) qbankTypeTabState = if (target.isWritten()) 1 else 0
        val globalIdx = if (qbankSplit && target != null) {
            val list = if (target.isWritten()) allQuestions.filter { it.isWritten() } else allQuestions.filter { !it.isWritten() }
            list.indexOfFirst { it.id == targetId }
        } else questions.indexOfFirst { it.id == targetId }
        if (globalIdx >= 0) {
            // সঠিক page-এ যাও প্রথমে
            val targetPage = globalIdx / pageSize
            if (targetPage != safeCurrentPage) viewModel.goToPage(targetPage)
            val localIdx = globalIdx % pageSize
            listState.animateScrollToItem(localIdx)
            activeHighlightId = targetId
            kotlinx.coroutines.delay(2500)
            activeHighlightId = null
            onHighlightConsumed()
        }
    }

    // Page পরিবর্তন হলে list এর উপরে scroll করো
    LaunchedEffect(safeCurrentPage, qbankTypeTab) {
        listState.scrollToItem(0)
    }

    // ── Model Test চলাকালীন Written প্রশ্ন হলে টাইপ-করে-মেলানোর বদলে
    //    "উত্তর দেখুন" + ঠিক/ভুল সেলফ-গ্রেড UI দেখাতে হবে ──
    val vmState by viewModel.state.collectAsState()
    val isModelTest = vmState.activeModelTest != null

    // ── Phase 6: Infinite-scroll wiring — পাতার শেষ কয়েকটা প্রশ্নের কাছাকাছি স্ক্রল
    // করলে "পরবর্তী ➜" বাটনে ট্যাপ না করেই অটোমেটিক পরের পাতা লোড হয়ে যায়।
    // ⚠️ ইচ্ছাকৃতভাবে ভেতরের pageOffset/goToPage()-ভিত্তিক আর্কিটেকচার অপরিবর্তিত
    // রাখা হলো (highlight/scroll-to-item/voice-AI ইনডেক্সিং, admin edit/delete —
    // সবকিছু এই page-based ইনডেক্সিং-এর ওপর নির্ভরশীল, পুরো ফাইল জুড়ে ছড়ানো, তাই
    // continuous-append এ রিরাইট করা এই ধাপে ঝুঁকিপূর্ণ) — শুধু পরের-পাতা-লোডের
    // ট্রিগারটা ম্যানুয়াল বাটন-ট্যাপ থেকে স্ক্রল-পজিশনে সরানো হলো। বাটনও রয়ে গেছে
    // (এক লাফে/অ্যাক্সেসিবিলিটির জন্য) — দুটোই একই goToPage() কল করে, দুবার একসাথে
    // ট্রিগার হলেও goToPage()-এর নিজের "safePage == currentPage হলে no-op" গার্ড
    // ডাবল-লোড আটকায়।
    val isNearListEnd by remember {
        derivedStateOf {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            pagedQuestions.isNotEmpty() && lastVisible >= pagedQuestions.lastIndex - 3
        }
    }
    LaunchedEffect(isNearListEnd, safeCurrentPage, isLastPage, vmState.questionsLoading) {
        if (isNearListEnd && !isLastPage && !vmState.questionsLoading) {
            viewModel.goToPage(safeCurrentPage + 1)
        }
    }

    // ── QBank: 👁️/⌨️ আইকন দুটো টপবারে শুধু তখনই দেখা যাবে যখন এই পাতায় (page)
    // কমপক্ষে একটা Written প্রশ্ন আছে — MCQ-ভিত্তিক subtopic-এ এই আইকন দুটোর
    // কোনো effect নেই, তাই দেখানোরও দরকার নেই। Study mode-এ আগের মতোই সবসময় দেখা যায়। ──
    val hasWrittenOnPage = remember(pagedQuestions) { pagedQuestions.any { it.isWritten() } }

    val readingIdx by remember { derivedStateOf { pageOffset + listState.firstVisibleItemIndex } }
    LaunchedEffect(readingIdx) { viewModel.updateReadingIndex(readingIdx) }

    // ── এক্সটার্নাল কিবোর্ড (Quiz/QBank): 1-4 = অপশন বাছা, ←/→ (বা ↑/↓) = আগের/পরের প্রশ্ন।
    // মাউস/টাচ ছাড়াই চলে; টাচ-ইউজারের কিছু বদলায় না (প্রথম কী চাপার আগে কোনো হাইলাইট নেই)। ──
    val kbFocus = remember { FocusRequester() }
    var kbIdx by remember { mutableStateOf(0) }
    var kbActive by remember { mutableStateOf(false) }
    var kbScrolling by remember { mutableStateOf(false) }
    var kbOption by remember { mutableStateOf(0) }                       // ↑/↓-এ বাছা অপশন (০ = কিছু না)
    var editMenuOpenId by remember { mutableStateOf<String?>(null) }       // Ctrl+E — এই প্রশ্নের এডিট মেনু খোলা
    var techniqueOpenId by remember { mutableStateOf<String?>(null) }    // Ctrl+T — এই প্রশ্নে টেকনিক-ডায়ালগ খোলা
    LaunchedEffect(kbIdx) { kbOption = 0 }
    LaunchedEffect(listState.firstVisibleItemIndex) {
        // হাতে স্ক্রল করলে কিবোর্ডের "বর্তমান প্রশ্ন" ও সেখানে সরে আসে
        if (!kbScrolling) kbIdx = listState.firstVisibleItemIndex
    }
    LaunchedEffect(showSubmitDialog, reportIdx, techniqueOpenId) {
        // ডায়ালগ বন্ধ হলে ফোকাস ফিরিয়ে আনা, নইলে কী-ইভেন্ট আর আসে না
        if (mode != StudyMode.STUDY && !showSubmitDialog && reportIdx < 0 && techniqueOpenId == null) runCatching { kbFocus.requestFocus() }
    }
    // ── FIX: উত্তর দেওয়ার পর (বা প্রশ্ন বদলালে) কিবোর্ড-ফোকাস অন্য কোথাও (নিচের Prev/Next নেভ বার) চলে যেত,
    // তখন ←/→ কী আর এই হ্যান্ডলারে আসত না — সিস্টেম নিজে ফোকাস সরিয়ে নেভ-বারে নিয়ে যেত।
    // এখন প্রতিবার উত্তর/প্রশ্ন বদলের পর ফোকাস আবার কিবোর্ড-বক্সে ফিরিয়ে আনা হয়। ──
    val answeredSig = questions.count { it.answerState !is AnswerState.Unanswered }
    LaunchedEffect(answeredSig, kbIdx) {
        if (mode != StudyMode.STUDY && !showSubmitDialog && reportIdx < 0 && techniqueOpenId == null) {
            kotlinx.coroutines.delay(80)   // রিকম্পোজিশন/AI-ব্যাখ্যা বক্স বসার পরে
            runCatching { kbFocus.requestFocus() }
        }
    }
    val kbKeyHandler: (androidx.compose.ui.input.key.KeyEvent) -> Boolean = handler@{ ev ->
        if (mode == StudyMode.STUDY || ev.type != KeyEventType.KeyDown || pagedQuestions.isEmpty()) return@handler false
        fun goTo(target: Int) {
            val t = target.coerceIn(0, pagedQuestions.lastIndex)
            kbActive = true
            kbIdx = t
            scrollScope.launch {
                kbScrolling = true
                listState.animateScrollToItem(t)
                kbScrolling = false
            }
        }
        // Ctrl+T = বর্তমান প্রশ্নে টেকনিক যোগ করার বক্স সরাসরি খোলো (টাইপ করে Ctrl+S দিলেই সেভ)
        if (ev.isCtrlPressed) {
            return@handler if (ev.key == Key.T || (ev.key == Key.E && vmState.isAdmin)) {
                kbActive = true
                // স্ক্রিনে যে প্রশ্নটা সবচেয়ে বেশি দেখা যাচ্ছে (ইউজার এখন যেটা পড়ছে) সেটাতেই খোলে —
                // firstVisibleItemIndex নয়, কারণ ওটা অর্ধেক-স্ক্রল-হয়ে-যাওয়া আগের প্রশ্নও হতে পারে
                val li = listState.layoutInfo
                val best = li.visibleItemsInfo.maxByOrNull { it ->
                    val top = maxOf(it.offset, li.viewportStartOffset)
                    val bottom = minOf(it.offset + it.size, li.viewportEndOffset)
                    bottom - top
                }
                val curIdx = (best?.index ?: kbIdx).coerceIn(0, pagedQuestions.lastIndex)
                kbIdx = curIdx
                pagedQuestions.getOrNull(curIdx)?.let {
                    if (ev.key == Key.E) editMenuOpenId = it.id else techniqueOpenId = it.id
                }
                true
            } else false
        }
        val cur = pagedQuestions.getOrNull(kbIdx)
        val availOpts = if (cur != null && cur.isMcq() && cur.answerState !is AnswerState.McqSelected)
            listOf(1 to cur.optionA, 2 to cur.optionB, 3 to cur.optionC, 4 to cur.optionD)
                .filter { it.second.isNotBlank() }.map { it.first }
        else emptyList()
        val opt = when (ev.key) {
            Key.One, Key.NumPad1 -> 1
            Key.Two, Key.NumPad2 -> 2
            Key.Three, Key.NumPad3 -> 3
            Key.Four, Key.NumPad4 -> 4
            else -> 0
        }
        when {
            // ←/→ = আগের/পরের প্রশ্ন
            ev.key == Key.DirectionRight -> { goTo(kbIdx + 1); true }
            ev.key == Key.DirectionLeft  -> { goTo(kbIdx - 1); true }
            // ↑/↓ = অপশন বাছা (হাইলাইট সরে), Enter = কনফার্ম। উত্তর দেওয়া/Written প্রশ্নে সাধারণ স্ক্রল চলবে
            ev.key == Key.DirectionDown && availOpts.isNotEmpty() -> {
                kbActive = true
                val i = availOpts.indexOf(kbOption)
                kbOption = if (i < 0) availOpts.first() else availOpts[(i + 1) % availOpts.size]
                true
            }
            ev.key == Key.DirectionUp && availOpts.isNotEmpty() -> {
                kbActive = true
                val i = availOpts.indexOf(kbOption)
                kbOption = if (i < 0) availOpts.last() else availOpts[(i - 1 + availOpts.size) % availOpts.size]
                true
            }
            (ev.key == Key.Enter || ev.key == Key.NumPadEnter) && kbOption > 0 && cur != null && kbOption in availOpts -> {
                viewModel.answerMcq(realIndexById[cur.id] ?: (pageOffset + kbIdx), kbOption)
                kbOption = 0
                true
            }
            // 1-4 = সরাসরি অপশন বাছা
            opt > 0 -> {
                kbActive = true
                if (cur != null && opt in availOpts) {
                    viewModel.answerMcq(realIndexById[cur.id] ?: (pageOffset + kbIdx), opt)
                }
                true
            }
            else -> false
        }
    }

    // ── Back button = Android system back ──
    BackHandler { onBack() }

    // ── QBank "মূল প্রশ্নপত্র": হেডারের বাটন দিয়ে খোলে/বন্ধ হয়; ছবিগুলো রিডিং-প্রগ্রেস বারের নিচে দেখায়।
    // Admin-এর ছবি-আপলোডও এখন এখানেই (আগে প্রতিটা প্রশ্নের এডিট-বাটনের নিচে ছিল) ──
    var paperExpanded by remember { mutableStateOf(false) }
    val paperCtx   = androidx.compose.ui.platform.LocalContext.current
    val paperScope = rememberCoroutineScope()
    var paperUploading by remember { mutableStateOf(false) }
    var paperError     by remember { mutableStateOf<String?>(null) }
    var paperProgress  by remember { mutableStateOf<String?>(null) }   // "২/৫" — একাধিক ছবি আপলোডের সময়
    var paperExtra     by remember { mutableStateOf(listOf<String>()) }
    val paperImages = remember(questions, paperExtra) {
        if (mode == StudyMode.QBANK)
            (questions.flatMap { it.questionPaperImageList() } + paperExtra).distinct()
        else emptyList()
    }
    // ── একসাথে একাধিক ছবি বাছা যায় (গ্যালারিতে multi-select); একটা একটা করে আপলোড হয়,
    // শেষে সব সফল ছবির লিংক একবারেই সেভ। কিছু ফেইল করলে যেগুলো গেছে সেগুলো থেকে যায়। ──
    val paperLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.GetMultipleContents()
    ) { uris: List<android.net.Uri> ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        val target = questions.firstOrNull() ?: return@rememberLauncherForActivityResult
        paperScope.launch {
            paperUploading = true; paperError = null
            val uploaded = mutableListOf<String>()
            var failed = 0
            var lastErr: String? = null
            uris.forEachIndexed { i, uri ->
                paperProgress = "${i + 1}/${uris.size}"
                when (val r = com.hanif.smartstudy.data.remote.CdnImageUploadService.uploadFromUri(
                    paperCtx, uri, "question-paper", "qp", maxDim = 1600   // প্রশ্নপত্র পড়ার জন্য বেশি রেজোলিউশন
                )) {
                    is com.hanif.smartstudy.data.remote.ApiResult.Success -> uploaded.add(r.data)
                    is com.hanif.smartstudy.data.remote.ApiResult.Error   -> { failed++; lastErr = r.message }
                }
            }
            if (uploaded.isNotEmpty()) {
                val all = (paperImages + uploaded).distinct()
                paperExtra = paperExtra + uploaded
                val sheetKey = target.sourceSheet.ifBlank { "QBank" }
                try {
                    onAdminEdit?.invoke(sheetKey, target.id, mapOf("QuestionPaper" to all.joinToString(",")), target.question.take(60))
                } catch (_: Exception) { }
            }
            if (failed > 0) paperError = "$failed টি ছবি আপলোড হয়নি" + (lastErr?.let { " — $it" } ?: "")
            paperProgress = null
            paperUploading = false
        }
    }

    BoxWithConstraints(
        Modifier.fillMaxSize()
            .focusRequester(kbFocus)
            .onKeyEvent(kbKeyHandler)
            .focusable()
    ) {
        Scaffold(
            topBar = {
                QuestionTopBar(
                    mode     = mode,
                    subject  = subject,
                    subTopic = subTopic,
                    qbankTitle = qbankTitle,
                    qbankInstitution = qbankInstitution,
                    answered = answered,
                    total    = questions.size,
                    onBack   = onBack,
                    onSubmit = if (mode != StudyMode.STUDY && mode != StudyMode.QBANK) {{ showSubmitDialog = true }} else null,
                    studyRevealMode = studyRevealMode,
                    onToggleStudyRevealMode = onToggleStudyRevealMode,
                    studyRecallMode = studyRecallMode,
                    onToggleStudyRecallMode = onToggleStudyRecallMode,
                    hasWrittenQuestions = hasWrittenOnPage,
                    isAdmin = vmState.isAdmin,
                    isReviewMode = vmState.isReviewMode,
                    onToggleReviewMode = { viewModel.toggleReviewMode() },
                    isSelectMode = isSelectMode,
                    onToggleSelectMode = if (onAdminMoveQuestions != null) {
                        {
                            isSelectMode = !isSelectMode
                            if (!isSelectMode) selectedQuestionIds.clear()
                        }
                    } else null,
                    isAdminControlsExpanded = vmState.isAdminControlsExpanded,
                    onToggleAdminControls = { viewModel.toggleAdminControlsExpanded() },
                    // ── QBank: "মূল প্রশ্নপত্র" বাটন এখন হেডারে ──
                    onToggleQbankPaper = if (mode == StudyMode.QBANK) { { paperExpanded = !paperExpanded } } else null,
                    qbankPaperCount    = paperImages.size,
                    qbankPaperEnabled  = paperImages.isNotEmpty() || vmState.isAdmin,
                    qbankPaperExpanded = paperExpanded,
                    // ── 📍 মুভ আইকনের পাশের ▾ মেনু: লাস্ট মুভ / লাস্ট টেকনিক ──
                    onGoLastMove = if (onAdminMoveQuestions != null) { { goToLastMove() } } else null,
                    lastMoveLabel = { lastMoveLabel() },
                    onGoLastTechnique = { goToLastTechnique() },
                    lastTechniqueLabel = { lastTechniqueLabel() }
                )
            },
            snackbarHost = { SnackbarHost(moveSnackbarHostState) }
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding)) {

                // Timer bar — ঘড়ি আইকনের বদলে "X/Y উত্তর" (Quiz/QBank মোডে)
                if (mode != StudyMode.STUDY && totalTime > 0) {
                    TimerBar(
                        timerSec = timerSec, totalSec = totalTime,
                        leadingContent = {
                            Text(
                                "$answered/${questions.size} উত্তর",
                                fontSize = 12.sp, fontWeight = FontWeight.Bold,
                                color = Color(0xFF059669), fontFamily = NotoSansBengali
                            )
                        }
                    )
                }

                // ── Quiz: প্রতি ১০ প্রশ্নে sticky top banner ──
                if (mode != StudyMode.STUDY) {
                    QuizBannerEvery10(
                        currentQuestionIndex = readingIdx,
                        adUnitId = AdManager.BANNER_QUIZ_LIST
                    )
                }

                // ── Study mode: bottom sticky banner ──
                // (Box layout এর নিচে আলাদাভাবে দেখানো হবে)

                // Reading progress bar
                ReadingProgressBar(current = readingIdx + 1, total = effectiveTotal)

                // ── নম্বর-গ্রিড: ১০টার বেশি প্রশ্ন থাকলে যেকোনো নম্বরে লাফ + সঠিক/ভুল/বাকি এক নজরে ──
                if (pagedQuestions.size > 10) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.End
                    ) {
                        Text(
                            "▦ সব নম্বর",
                            fontSize = 12.sp, fontWeight = FontWeight.SemiBold, fontFamily = NotoSansBengali,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f))
                                .clickable { showNumberSheet = true }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }

                // ── QBank: MCQ / Written আলাদা ট্যাব ──
                if (qbankSplit && forceTypeTab == null) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            Triple(0, "🔘 MCQ", qbankMcqCount),
                            Triple(1, "✍️ Written", qbankWrittenCount)
                        ).forEach { (tab, label, count) ->
                            val selected = qbankTypeTab == tab
                            Box(
                                Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) Indigo600 else MaterialTheme.colorScheme.surfaceVariant)
                                    .clickable { qbankTypeTabState = tab }
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    "$label ($count)",
                                    fontFamily = NotoSansBengali, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                                    color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // ── QBank: "মূল প্রশ্নপত্র" বাটন হেডারে সরানো হয়েছে (QuestionTopBar)।
                // বাটন চাপলে এখানে ছবিগুলো খোলে। ──
                if (mode == StudyMode.QBANK && paperExpanded && (paperImages.isNotEmpty() || vmState.isAdmin)) {
                    Box(Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                        com.hanif.smartstudy.ui.shared.QuestionPaperImagesPanel(
                            urls        = paperImages,
                            modifier    = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            isAdmin     = vmState.isAdmin && onAdminEdit != null,
                            isUploading = paperUploading,
                            errorMsg    = paperError,
                            uploadProgress = paperProgress,
                            onAddImage  = { paperLauncher.launch("image/*") }
                        )
                    }
                }

                // ── Study Nav Phase 4: 🎯 Exam Focus / ⚡ Quick Notes / 📝 Practice / 🔴 Wrong Review /
                // 🗓 Routine / ⏱ Focus — শুধু Study মোডে, LazyColumn-এর বাইরে (তাই আইটেম-ইনডেক্স-ভিত্তিক
                // স্ক্রলিং/হাইলাইট লজিক অপরিবর্তিত থাকে) ──
                if (mode == StudyMode.STUDY && subTopic.isNotBlank()) {
                    StudyTopicToolbar(
                        viewModel     = viewModel,
                        subject       = subject,
                        topic         = subTopic,
                        questions     = pagedQuestions,
                        onStudyAction = onStudyAction
                    )
                }

                // ⚠️ BUG FIX ("টপিকে ক্লিক করলে প্রশ্ন দেখা যাচ্ছে না — সম্পূর্ণ ফাঁকা
                // স্ক্রিন"): আগে pagedQuestions খালি থাকলে LazyColumn-ও খালি থাকত —
                // স্ক্রিনে না কোনো লোডিং ইন্ডিকেটর, না এরর মেসেজ, না রিট্রাই বাটন —
                // দেখতে মনে হতো অ্যাপ ভেঙে গেছে। এখন লোডিং/এরর/খালি — তিনটা অবস্থাই
                // স্পষ্ট মেসেজ + "🔄 আবার চেষ্টা করুন" বাটন সহ দেখানো হয় (সাময়িক
                // নেটওয়ার্ক/GAS ব্যর্থতার পর সরাসরি এখান থেকেই রিট্রাই করা যায়,
                // Back চেপে আবার টপিকে ঢোকা লাগবে না)।
                if (pagedQuestions.isEmpty()) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            if (vmState.isLoading) {
                                CircularProgressIndicator()
                                Spacer(Modifier.height(12.dp))
                                Text("লোড হচ্ছে...", fontFamily = NotoSansBengali, fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            } else {
                                Text(
                                    vmState.error ?: "কোনো প্রশ্ন পাওয়া যায়নি",
                                    fontFamily = NotoSansBengali, fontSize = 13.sp,
                                    textAlign = TextAlign.Center,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 24.dp)
                                )
                                Spacer(Modifier.height(14.dp))
                                Button(onClick = { viewModel.navigateToSubTopicLazy(subTopic) }) {
                                    Text("🔄 আবার চেষ্টা করুন", fontFamily = NotoSansBengali)
                                }
                            }
                        }
                    }
                } else {
                // ── 📝 টেকনিক/ব্যাখ্যার অসমাপ্ত ড্রাফট — সবসময় উপরে আটকানো (প্রশ্ন নিচে নামলেও) ──
                TechniqueDraftStrip(
                    questions  = pagedQuestions,
                    userId     = currentUser?.phone.orEmpty(),
                    pageOffset = pageOffset,
                    onOpen     = { qid, existingId ->
                        val i = pagedQuestions.indexOfFirst { it.id == qid }
                        if (i >= 0) scrollScope.launch {
                            listState.animateScrollToItem(i)
                            // নতুন-এন্ট্রির ড্রাফট সরাসরি খোলে; এডিটের ড্রাফট প্রশ্নের নিচের 📝 চিপ থেকে খোলে
                            if (existingId.isBlank()) techniqueOpenId = qid
                        }
                    }
                )
                // Question list
                LazyColumn(
                    state               = listState,
                    modifier            = Modifier.weight(1f),
                    contentPadding      = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 100.dp),
                    verticalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    itemsIndexed(pagedQuestions, key = { _, q -> q.id }) { localIdx, q ->
                        val globalIdx = pageOffset + localIdx   // দেখানোর নম্বর
                        val vmIdx = realIndexById[q.id] ?: globalIdx   // ViewModel-এর আসল index
                        val isHighlighted = q.id == activeHighlightId
                        // ── চেকমার্ক দিলে (study mode) পরের প্রশ্ন কার্ডটা স্মুথলি
                        //    স্ক্রল হয়ে স্ক্রিনে উঠে আসবে — এটা শুধুই স্ক্রল অ্যানিমেশন,
                        //    ডেটার আসল অর্ডার এখনই পাল্টাচ্ছে না (সেটা সাবটপিক পরের বার
                        //    খুললে হবে, ViewModel-এর loadQuestions-এই sort হয়) ──
                        val onStudyDoneWithScroll: () -> Unit = {
                            viewModel.toggleStudyDone(q.id)
                            scrollScope.launch {
                                val nextLocalIdx = (localIdx + 1).coerceAtMost(pagedQuestions.lastIndex)
                                listState.animateScrollToItem(nextLocalIdx)
                            }
                        }
                        // ── ⌨️ রিকল-টাইপিং মোড: ঠিক/ভুল বেছে Enter/ট্যাপ করলে এই প্রশ্নটা
                        //    "পড়া হয়েছে" মার্ক হবে, তারপর পরের প্রশ্নে স্ক্রল করে সেই
                        //    প্রশ্নের টাইপ-বক্সে সরাসরি কার্সর ফোকাস করে দেওয়া হয় — পুরোটা
                        //    কীবোর্ড দিয়েই এক প্রশ্ন থেকে পরের প্রশ্নে চলে যাওয়া যায় ──
                        val onRecallGradedAdvance: (Boolean) -> Unit = {
                            viewModel.toggleStudyDone(q.id)
                            scrollScope.launch {
                                val nextLocalIdx = (localIdx + 1).coerceAtMost(pagedQuestions.lastIndex)
                                listState.animateScrollToItem(nextLocalIdx)
                                if (nextLocalIdx != localIdx) {
                                    val nextQ = pagedQuestions.getOrNull(nextLocalIdx)
                                    if (nextQ != null) {
                                        kotlinx.coroutines.delay(120)
                                        runCatching { recallFocusRequesterFor(nextQ.id).requestFocus() }
                                    }
                                }
                            }
                        }
                        // ── QBank: Written প্রশ্নে ঠিক/ভুল গ্রেড হয়ে গেলে (AI দিয়ে অটো-চেক
                        // বা ম্যানুয়াল বাটনে) স্বয়ংক্রিয়ভাবে পরের প্রশ্নে স্ক্রল হয়ে যায় —
                        // Study-র রিকল-টাইপিং মোডের মতোই একই আচরণ। অন্য মোডে (Quiz/Model
                        // Test) আগের মতোই শুধু ফলাফল সেভ হয়, স্ক্রল হয় না। ──
                        val onWrittenSelfGradeAdvance: (Boolean) -> Unit = { correct ->
                            viewModel.answerWrittenSelfGrade(vmIdx, correct)
                            if (mode == StudyMode.QBANK) {
                                scrollScope.launch {
                                    val nextLocalIdx = (localIdx + 1).coerceAtMost(pagedQuestions.lastIndex)
                                    listState.animateScrollToItem(nextLocalIdx)
                                }
                            }
                        }
                        // ── Study mode-এ "পড়া হয়েছে" টিক দিলে আইটেম লিস্টের নিচে চলে যায় —
                        //    animateItemPlacement() দিয়ে এই পজিশন-চেঞ্জটা হালকা স্মূথ এনিমেশনে
                        //    হয়, পুরো স্ক্রিন/স্ক্রল জাম্প করে না, বাকি আইটেমগুলো নিজ জায়গায়
                        //    স্মূথভাবে সরে আসে আর পরের প্রশ্নটা এমনিতেই ভেসে ওঠে ──
                        // ── Phase 6: group_id-aware রেন্ডারিং — multi-part প্রশ্নের (একই
                        // instruction থেকে আসা কয়েকটা sub-question, Admin App-এর 🔗 Group Mode
                        // দিয়ে যোগ করা, যেমন "কারক নির্ণয় কর" এর ৫টা sub-question) প্রথম
                        // sub-question এর ঠিক আগে একটা connector-header, আর প্রতিটা grouped
                        // আইটেমেই একটা "সেট x/y" ব্যাজ দেখায় — শুধুই display, স্কোরিং/উত্তর
                        // এখনো প্রতিটা প্রশ্নে সম্পূর্ণ আলাদাভাবেই হয় (নিচের viewModel.answerMcq/
                        // answerWritten কল globalIdx/q.id ধরেই কাজ করে, তাতে কিছু বদলায়নি)।
                        // ⚠️ groupSize/position এই পাতায় (pagedQuestions, বর্তমানে loaded ৫০টা)
                        // যতগুলো আছে তা দিয়েই হিসাব হয় — কোনো group পেজ-বাউন্ডারিতে ভেঙে গেলে
                        // (পাতার একদম শেষ প্রশ্ন থেকে গ্রুপ শুরু হলে) সংখ্যাটা ভুল দেখাতে পারে,
                        // এটা গ্রহণযোগ্য edge case (Admin App-এর ModelTestGenerator-এর মতো এখানে
                        // group কখনো "ভাঙা" হয় না, শুধু বড় গ্রুপের count কখনো আন্ডার-কাউন্ট হতে পারে)।
                        Column(
                            modifier = Modifier.animateItemPlacement(
                                animationSpec = tween(durationMillis = 350, easing = FastOutSlowInEasing)
                            ).then(
                                // কিবোর্ডে বর্তমান প্রশ্নের হালকা বর্ডার (শুধু কিবোর্ড ব্যবহার করলে)
                                if (kbActive && mode != StudyMode.STUDY && localIdx == kbIdx)
                                    Modifier.border(2.dp, Indigo600.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
                                else Modifier
                            )
                        ) {
                        // ── Review System (Admin-only) — বড় ✓ বাটন, টাচ করলেই reviewed
                        // মার্ক/আনমার্ক হয়ে যায় (GAS + Room-এ লেখা হয়), আর নতুন-মার্ক করলে
                        // পরের প্রশ্ন কার্ডটা স্মুথলি স্ক্রল হয়ে ওপরে উঠে আসে — ঠিক Study
                        // mode-এর "পড়া হয়েছে" টিকের মতোই আচরণ (কার্ড হাইড হয় না)। student-
                        // দের কাছে সম্পূর্ণ অদৃশ্য (isReviewMode শুধু admin-এর জন্যই true হয়)।
                        if (vmState.isReviewMode && mode != StudyMode.QBANK) {
                            ReviewTickButton(
                                reviewed = q.reviewed,
                                onClick = {
                                    val nowMarking = !q.reviewed
                                    viewModel.markReviewed(q.id, nowMarking)
                                    if (nowMarking) {
                                        scrollScope.launch {
                                            val nextLocalIdx = (localIdx + 1).coerceAtMost(pagedQuestions.lastIndex)
                                            listState.animateScrollToItem(nextLocalIdx)
                                        }
                                    }
                                }
                            )
                        }
                        // ── Admin "Move" সিলেক্ট-মোড — চেকবক্স, ReviewTickButton-এর মতোই
                        // student-দের কাছে অদৃশ্য (isSelectMode শুধু isAdmin হলেই চালু হয়) ──
                        if (isSelectMode && vmState.isAdmin) {
                            val checked = selectedQuestionIds.contains(q.id)
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (checked) selectedQuestionIds.remove(q.id) else selectedQuestionIds.add(q.id)
                                    }
                                    .padding(horizontal = 4.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = {
                                        if (it) selectedQuestionIds.add(q.id) else selectedQuestionIds.remove(q.id)
                                    },
                                    colors = CheckboxDefaults.colors(checkedColor = Indigo600)
                                )
                                Text(
                                    if (checked) "✅ Move করার জন্য সিলেক্টেড" else "সিলেক্ট করতে ট্যাপ করুন",
                                    fontFamily = NotoSansBengali, fontSize = 11.sp,
                                    color = if (checked) Indigo600 else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (q.isGrouped()) {
                            val groupItems = pagedQuestions.filter { it.groupId == q.groupId }
                            val position   = groupItems.indexOfFirst { it.id == q.id } + 1
                            val groupSize  = groupItems.size
                            if (localIdx == 0 || pagedQuestions[localIdx - 1].groupId != q.groupId) {
                                GroupConnectorHeader(groupSize = groupSize)
                            }
                            GroupPositionBadge(position = position, groupSize = groupSize)
                        }
                        if (isHighlighted) {
                            // ── Report-resolved glow highlight ─────────────────
                            val hlTransition = rememberInfiniteTransition(label = "reportResolvedHL")
                            val hlAlpha by hlTransition.animateFloat(
                                initialValue = 0.08f, targetValue = 0.32f,
                                animationSpec = infiniteRepeatable(tween(550, easing = FastOutSlowInEasing), RepeatMode.Reverse),
                                label = "hlAlpha"
                            )
                            val hlBorder by hlTransition.animateFloat(
                                initialValue = 0.4f, targetValue = 1.0f,
                                animationSpec = infiniteRepeatable(tween(550, easing = FastOutSlowInEasing), RepeatMode.Reverse),
                                label = "hlBorder"
                            )
                            val hlScale by hlTransition.animateFloat(
                                initialValue = 1.0f, targetValue = 1.012f,
                                animationSpec = infiniteRepeatable(tween(550, easing = FastOutSlowInEasing), RepeatMode.Reverse),
                                label = "hlScale"
                            )
                            val resolvedGreen = Color(0xFF10B981)
                            Box(
                                modifier = Modifier
                                    .graphicsLayer(scaleX = hlScale, scaleY = hlScale)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(resolvedGreen.copy(alpha = hlAlpha))
                                    .border(2.dp, resolvedGreen.copy(alpha = hlBorder), RoundedCornerShape(16.dp))
                            ) {
                                QuestionCard(
                                    index       = globalIdx,
                                    item        = q,
                                    kbOption    = if (kbActive && localIdx == kbIdx) kbOption else 0,
                                    openTechniqueSignal = techniqueOpenId == q.id,
                                    onTechniqueSignalConsumed = { techniqueOpenId = null },
                                    openEditMenuSignal = editMenuOpenId == q.id,
                                    onEditMenuConsumed = { editMenuOpenId = null },
                                    mode        = mode,
                                    totalCount  = questions.size,
                                    onMcqAnswer = { opt -> viewModel.answerMcq(vmIdx, opt) },
                                    onWritten   = { text -> viewModel.answerWritten(vmIdx, text) },
                                    onWrittenDraft = { text -> viewModel.updateWrittenDraft(q.sourceKey(), text) },
                                    isModelTest = isModelTest,
                                    onWrittenSelfGrade = onWrittenSelfGradeAdvance,
                                    onBookmark  = { viewModel.toggleBookmark(q.id) },
                                    onStudyDone = onStudyDoneWithScroll,
                                    onReport    = { reportIdx = vmIdx },
                                    currentUser = currentUser,
                                    onAdminRefresh = { viewModel.adminRefreshContent() },
                                    // ── UX ফিক্স: Admin কন্ট্রোল ডিফল্ট-হাইড, "🔧 Admin Tools" টগল
                                    // (vmState.isAdminControlsExpanded) অন করলেই সব কার্ডে একসাথে
                                    // এই move-row/edit-pill-row দেখা যাবে ──
                                    onAdminEdit = onAdminEdit,   // সবসময় পাস — edit পিল সবসময় দেখা যায়; null হলে Firebase-এ সরাসরি লিখত (ভুল পথ)
                                    onAdminDelete = onAdminDelete,
                                    onMoveSubject = if (vmState.isAdminControlsExpanded && onAdminMoveQuestions != null) ({
                                        singleMoveQuestionId = q.id
                                        moveDialogOpenTopicFirst = false
                                        showMoveQuestionsDialog = true
                                    }) else null,
                                    onMoveTopic = if (vmState.isAdminControlsExpanded && onAdminMoveQuestions != null) ({
                                        singleMoveQuestionId = q.id
                                        moveDialogOpenTopicFirst = true
                                        showMoveQuestionsDialog = true
                                    }) else null,
                                    onRegenerateOptions = onRegenerateOptions,
                                    studyRecallMode = studyRecallMode,
                                    answerFocusRequester = recallFocusRequesterFor(q.id),
                                    onRecallGraded = onRecallGradedAdvance,
                                    onRecallDraftChange = { text -> recallLiveDrafts[q.id] = text },
                                    onAiGradeWritten = { question, correctAnswer, userAnswer ->
                                        viewModel.gradeWrittenWithAi(question, correctAnswer, userAnswer)
                                    },
                                    onAskAi = { voiceAiIdx = localIdx },
                                    onRequestAiExplanation = { question, answer, subjectTopic, options ->
                                        viewModel.explainQuestionWithAi(question, answer, subjectTopic, options)
                                    }
                                )
                            }
                        } else {
                        QuestionCard(
                            index       = globalIdx,
                            item        = q,
                            kbOption    = if (kbActive && localIdx == kbIdx) kbOption else 0,
                            openTechniqueSignal = techniqueOpenId == q.id,
                            onTechniqueSignalConsumed = { techniqueOpenId = null },
                            openEditMenuSignal = editMenuOpenId == q.id,
                            onEditMenuConsumed = { editMenuOpenId = null },
                            mode        = mode,
                            totalCount  = questions.size,
                            onMcqAnswer = { opt -> viewModel.answerMcq(vmIdx, opt) },
                            onWritten   = { text -> viewModel.answerWritten(vmIdx, text) },
                            onWrittenDraft = { text -> viewModel.updateWrittenDraft(q.sourceKey(), text) },
                            isModelTest = isModelTest,
                            onWrittenSelfGrade = onWrittenSelfGradeAdvance,
                            onBookmark  = { viewModel.toggleBookmark(q.id) },
                            onStudyDone = onStudyDoneWithScroll,
                            onReport    = { reportIdx = vmIdx },
                            currentUser = currentUser,
                            onAdminRefresh = { viewModel.adminRefreshContent() },
                            onAdminEdit = onAdminEdit,   // সবসময় পাস — edit পিল সবসময় দেখা যায়; null হলে Firebase-এ সরাসরি লিখত (ভুল পথ)
                            onAdminDelete = onAdminDelete,
                            onMoveSubject = if (vmState.isAdminControlsExpanded && onAdminMoveQuestions != null) ({
                                singleMoveQuestionId = q.id
                                moveDialogOpenTopicFirst = false
                                showMoveQuestionsDialog = true
                            }) else null,
                            onMoveTopic = if (vmState.isAdminControlsExpanded && onAdminMoveQuestions != null) ({
                                singleMoveQuestionId = q.id
                                moveDialogOpenTopicFirst = true
                                showMoveQuestionsDialog = true
                            }) else null,
                            onRegenerateOptions = onRegenerateOptions,
                            studyRevealMode = studyRevealMode,
                            studyRecallMode = studyRecallMode,
                            answerFocusRequester = recallFocusRequesterFor(q.id),
                            onRecallGraded = onRecallGradedAdvance,
                            onRecallDraftChange = { text -> recallLiveDrafts[q.id] = text },
                            onAiGradeWritten = { question, correctAnswer, userAnswer ->
                                viewModel.gradeWrittenWithAi(question, correctAnswer, userAnswer)
                            },
                            onAskAi = { voiceAiIdx = localIdx },
                            onRequestAiExplanation = { question, answer, subjectTopic, options ->
                                viewModel.explainQuestionWithAi(question, answer, subjectTopic, options)
                            }
                        )
                        }
                        }
                    }
                }
                }
            }
        }

        // ── Study mode: bottom sticky banner ──
        if (mode == StudyMode.STUDY) {
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
            ) {
                StickyBottomBannerView(adUnitId = AdManager.BANNER_STUDY)
            }
        }

        // ── Floating bottom bar — question counter + submit ──
        if (questions.isNotEmpty()) {
            // Nordic Pastel থিমে গাঢ় ইন্ডিগো গ্র্যাডিয়েন্টের বদলে সফট ডাবল-সেজ
            // গ্র্যাডিয়েন্ট — বাকি ইন্টারফেসের সাথে টোন মিলিয়ে রাখা হয়।
            val isNordic = LocalAppTheme.current.value == AppTheme.NORDIC
            val barBrush = if (isNordic)
                Brush.horizontalGradient(listOf(NordicSageDeep, NordicSage))
            else
                Brush.horizontalGradient(listOf(Color(0xFF1E1B4B), Color(0xFF4F46E5)))
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .shadow(8.dp, RoundedCornerShape(24.dp))
                        .clip(RoundedCornerShape(24.dp))
                        .background(barBrush)
                        .padding(horizontal = 18.dp, vertical = 10.dp)
                ) {
                    // ── Quiz/QBank: Prev | Submit | Next সারি — উপরের পেজ-নম্বর টেক্সট
                    // সরিয়ে দেওয়া হলো (ইউজারের অনুরোধে, অপ্রয়োজনীয়)। মাত্র ১টা পেজ
                    // থাকলে Prev/Next দুটোই disabled থাকবে, ব্যাকগ্রাউন্ড ও টেক্সট দুটোই
                    // হালকা রঙে (dim) দেখাবে — যাতে বোঝা যায় এগুলো এখন নিষ্ক্রিয়। ──
                    if (mode != StudyMode.STUDY) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = if (mode == StudyMode.QBANK) Arrangement.Center else Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // ── Prev ── (QBank-এ পেজিনেশন নেই, তাই Prev/Next লুকানো)
                            val prevEnabled = safeCurrentPage > 0
                            if (mode != StudyMode.QBANK) Button(
                                onClick = { viewModel.goToPage(safeCurrentPage - 1) },
                                enabled = prevEnabled,
                                shape   = RoundedCornerShape(16.dp),
                                colors  = ButtonDefaults.buttonColors(
                                    containerColor = Color.White.copy(alpha = 0.16f),
                                    disabledContainerColor = Color.White.copy(alpha = 0.06f)
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp)
                            ) {
                                Text(
                                    "← Prev",
                                    fontSize   = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color      = Color.White.copy(alpha = if (prevEnabled) 1f else 0.35f),
                                    fontFamily = NotoSansBengali
                                )
                            }

                            // ── সবসময়-অ্যাক্টিভ Submit — যেকোনো পেজ থেকেই সাবমিট করা
                            // যায় (একটা টপিকে ২০০+ প্রশ্ন/অনেকগুলো পেজ থাকতে পারে,
                            // শেষ পেজ পর্যন্ত আটকে থাকতে হবে না) ──
                            Button(
                                onClick = { showSubmitDialog = true },
                                shape   = RoundedCornerShape(16.dp),
                                colors  = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFF10B981)
                                ),
                                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 9.dp)
                            ) {
                                Text(
                                    "✅ সাবমিট",
                                    fontSize   = 12.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color      = Color.White,
                                    fontFamily = NotoSansBengali
                                )
                            }

                            // ── Next — শেষ পেজে disabled (হাইড না করে dim, বাটন
                            // এদিক-ওদিক লাফায় না) ──
                            val nextEnabled = !isLastPage
                            if (mode != StudyMode.QBANK) Button(
                                onClick = { viewModel.goToPage(safeCurrentPage + 1) },
                                enabled = nextEnabled,
                                shape   = RoundedCornerShape(16.dp),
                                colors  = ButtonDefaults.buttonColors(
                                    containerColor = Color.White.copy(alpha = 0.16f),
                                    disabledContainerColor = Color.White.copy(alpha = 0.06f)
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp)
                            ) {
                                Text(
                                    "Next →",
                                    fontSize   = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color      = Color.White.copy(alpha = if (nextEnabled) 1f else 0.35f),
                                    fontFamily = NotoSansBengali
                                )
                            }
                        }
                    } else {
                        // ── Study mode — অপরিবর্তিত, আগের মতোই শুধু প্রশ্ন-নম্বর
                        // কাউন্টার (পেজ-ভিত্তিক Prev/Submit এখানে প্রযোজ্য না,
                        // রিকল-টাইপিং সাবমিট বাটন নিচে আলাদাভাবে আছে) ──
                        Text(
                            "${readingIdx + 1}/$effectiveTotal",
                            fontSize = 20.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            fontFamily = NotoSansBengali
                        )
                        Text(
                            if (totalPages > 1) "পৃষ্ঠা ${safeCurrentPage + 1}/$totalPages" else "প্রশ্ন নম্বর",
                            fontSize = 10.sp,
                            color = Color.White.copy(alpha = 0.7f),
                            fontFamily = NotoSansBengali
                        )
                    }

                    // ── Study: ⌨️ রিকল-টাইপিং মোড চালু থাকলে এখানে একটা "সাবমিট"
                    // বাটন — Enter না চেপে একটা একটা করে অনেকগুলো প্রশ্নে টাইপ
                    // করে গেলেও, এই পাতায় যেসব প্রশ্নে খসড়া উত্তর লেখা আছে সেই
                    // সবগুলো একসাথে (৪টা করে প্যারালাল ব্যাচে, দ্রুত) ব্যাকগ্রাউন্ডে
                    // AI দিয়ে চেক হয়ে "কয়টা সঠিক / কয়টা ভুল" এর মোট হিসাব দেখায় —
                    // "বিস্তারিত" চাপলে কোন কোনগুলো ভুল হয়েছে তার তালিকা দেখা যায়,
                    // আর প্রতিটা গ্রেড হওয়া প্রশ্ন "পড়া হয়েছে" হিসেবেও মার্ক হয়ে যায়। ──
                    if (mode == StudyMode.STUDY && studyRecallMode) {
                        Button(
                            enabled = !studySubmitChecking,
                            onClick = {
                                // ── ⚠️ এখানে item.isWritten() দিয়ে ফিল্টার করা যাবে না —
                                // Study-র ⌨️ রিকল-টাইপিং বক্স MCQ/Study যেকোনো টাইপের
                                // প্রশ্নেই দেখা যায় (SharedComponents.kt-এর studyRecallActive
                                // এর শর্তের সাথে মিলিয়ে রাখা হলো), শুধু "Written" টাইপে না —
                                // আগে ভুলবশত isWritten() চেক থাকায় অন্য টাইপের প্রশ্নে টাইপ
                                // করা উত্তরগুলো সাবমিটে ধরা পড়ছিল না ──
                                val candidates = pagedQuestions.mapIndexedNotNull { localIdx, q ->
                                    if (q.answer.isNotBlank() && recallLiveDrafts[q.id]?.isNotBlank() == true)
                                        localIdx to q else null
                                }
                                studySubmitShowDetails = false
                                if (candidates.isEmpty()) {
                                    studySubmitResults = emptyList()
                                } else {
                                    studySubmitResults = null
                                    studySubmitChecking = true
                                    studySubmitProgress = 0 to candidates.size
                                    scrollScope.launch {
                                        studySubmitResults = gradeCandidatesInParallel(
                                            candidates = candidates,
                                            pageOffset = pageOffset,
                                            recallLiveDrafts = recallLiveDrafts,
                                            onProgress = { done, total -> studySubmitProgress = done to total },
                                            grade = { question, correct, user -> viewModel.gradeWrittenWithAi(question, correct, user) },
                                            markDone = { qId -> viewModel.markStudyDone(qId, true) }
                                        )
                                        studySubmitChecking = false
                                    }
                                }
                            },
                            shape   = RoundedCornerShape(20.dp),
                            colors  = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF10B981),
                                disabledContainerColor = Color(0xFF10B981).copy(alpha = 0.5f)
                            ),
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp)
                        ) {
                            if (studySubmitChecking) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = Color.White
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        "চেক হচ্ছে (${studySubmitProgress.first}/${studySubmitProgress.second})",
                                        fontSize = 12.sp, fontWeight = FontWeight.Bold,
                                        color = Color.White, fontFamily = NotoSansBengali
                                    )
                                }
                            } else {
                                Text(
                                    "✅ সাবমিট",
                                    fontSize   = 13.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color      = Color.White,
                                    fontFamily = NotoSansBengali
                                )
                            }
                        }
                    }
                }
            }
        }

        // ── Admin "Move" সিলেক্ট-মোড — নিচে floating bar: কতগুলো সিলেক্ট হয়েছে + Move/বাতিল
        // + 📍 লাস্ট মুভ দেখুন (সর্বশেষ যেখানে Move করা হয়েছিল সেখানে সরাসরি স্ক্রল) ──
        if (isSelectMode && vmState.isAdmin) {
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Column(
                    Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .shadow(8.dp, RoundedCornerShape(20.dp))
                            .clip(RoundedCornerShape(20.dp))
                            .background(Color(0xFF0F172A))
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "${selectedQuestionIds.size}টি প্রশ্ন সিলেক্টেড",
                            color = Color.White, fontFamily = NotoSansBengali,
                            fontSize = 13.sp, fontWeight = FontWeight.Bold
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = { isSelectMode = false; selectedQuestionIds.clear() }) {
                                Text("বাতিল", color = Color.White.copy(alpha = 0.75f), fontFamily = NotoSansBengali)
                            }
                            Button(
                                onClick = { moveDialogOpenTopicFirst = false; showMoveQuestionsDialog = true },
                                enabled = selectedQuestionIds.isNotEmpty(),
                                colors  = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFF0EA5E9),
                                    disabledContainerColor = Color(0xFF0EA5E9).copy(alpha = 0.4f)
                                )
                            ) {
                                Text("📦 Move", color = Color.White, fontFamily = NotoSansBengali, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        // ── UX ফিক্স ("অপশন চাপার পর ব্যাখ্যা নিচে আছে কিনা বোঝা যায় না, স্ক্রল
        // করে খুঁজতে হয়"): একটা ফ্লোটিং তীর বাটন — ড্র্যাগ করে (লং-প্রেস ধরে) উপরে-
        // নিচে সরানো যায়, পজিশন SharedPreferences-এ persist হয় (viewModel.
        // updateFloatingNavYFrac)। সাধারণ ট্যাপে বর্তমান প্রশ্নের পরের কার্ডটা
        // স্মুথলি স্ক্রল হয়ে উপরে উঠে আসে (ঠিক Study "পড়া হয়েছে" টিকের মতোই
        // animateScrollToItem রিইউজ — কোনো নতুন auto-scroll লজিক না, সম্পূর্ণ
        // ইউজার-নিয়ন্ত্রিত ট্যাপেই কাজ হয়)। অপশন এখনো না বেছে থাকলে অর্ধেক-স্বচ্ছ
        // (৫০%), উত্তর দেওয়ার পর পূর্ণ-অস্বচ্ছ (১০০%) — বোঝানোর জন্য যে নিচে
        // ব্যাখ্যা/ফিডব্যাক দেখার আছে। Study mode-এ দেখানো হয় না, কারণ সেখানে
        // ইতিমধ্যেই "পড়া হয়েছে" টিক দিলে একই কাজ (পরের প্রশ্নে স্ক্রল) হয়ে যায়। ──
        if (mode != StudyMode.STUDY && pagedQuestions.isNotEmpty()) {
            val density = LocalDensity.current
            val maxHeightPx = with(density) { maxHeight.toPx() }
            val btnSizePx = with(density) { 48.dp.toPx() }
            var dragOffsetPx by remember { mutableStateOf(vmState.floatingNavYFrac * maxHeightPx) }
            // অন্য কোথাও থেকে (অন্য প্রশ্ন-লিস্ট স্ক্রিন খুললে) persisted মান বদলালে সিঙ্ক করো
            LaunchedEffect(vmState.floatingNavYFrac, maxHeightPx) {
                dragOffsetPx = (vmState.floatingNavYFrac * maxHeightPx).coerceIn(0f, (maxHeightPx - btnSizePx).coerceAtLeast(0f))
            }
            val topVisibleIdx = listState.firstVisibleItemIndex.coerceIn(0, pagedQuestions.lastIndex)
            val currentAnswered = pagedQuestions.getOrNull(topVisibleIdx)?.answerState !is AnswerState.Unanswered
            val btnAlpha by animateFloatAsState(if (currentAnswered) 1f else 0.5f, label = "floatingNavAlpha")
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset { IntOffset(0, dragOffsetPx.roundToInt()) }
                    .padding(end = 10.dp)
                    .size(48.dp)
                    .graphicsLayer(alpha = btnAlpha)
                    .shadow(4.dp, CircleShape)
                    .clip(CircleShape)
                    .background(Indigo600)
                    // ── লং-প্রেস ধরে ড্র্যাগ করলে সরানো যায় — সাধারণ ছোট ট্যাপে drag
                    // detector কিছুই করে না, তাই নিচের .clickable ঠিকভাবে কাজ করে
                    // (tap আর drag-to-move-এর মধ্যে কোনো বিভ্রান্তি হয় না) ──
                    .pointerInput(maxHeightPx, btnSizePx) {
                        detectDragGesturesAfterLongPress(
                            onDragEnd = {
                                viewModel.updateFloatingNavYFrac(dragOffsetPx / maxHeightPx)
                            }
                        ) { change, dragAmount ->
                            change.consume()
                            dragOffsetPx = (dragOffsetPx + dragAmount.y)
                                .coerceIn(0f, (maxHeightPx - btnSizePx).coerceAtLeast(0f))
                        }
                    }
                    .clickable {
                        scrollScope.launch {
                            val nextIdx = (topVisibleIdx + 1).coerceAtMost(pagedQuestions.lastIndex)
                            listState.animateScrollToItem(nextIdx)
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.KeyboardArrowDown, contentDescription = "পরের প্রশ্ন", tint = Color.White)
            }
        }
    }

    // ── Admin "Move" — destination Subject/Topic ডায়ালগ ──
    if (showMoveQuestionsDialog && onAdminMoveQuestions != null) {
        AdminMoveQuestionsPickerDialog(
            subjects        = if (isQBankCopyMode) emptyList() else vmState.subjects.map { it.name },
            onLoadSubjects  = { viewModel.adminSubjectsForMove(movePickerSheetKey) },
            selectedCount   = moveTargetIds.size,
            copyToQuizMode  = isQBankCopyMode,
            // ── QBank-এ navPath-এর subject/subTopic আসলে পদবী/প্রতিষ্ঠান/সাল হতে পারে,
            // তাই প্রশ্নের নিজের আসল Subject/Topic ব্যবহার হয় ──
            // QBank-কপি মোডে "বর্তমান" Subject/Topic ফাঁকা — যাতে Quiz-এর কোনো Subject/Topic
            // QBank-এর (ফরম্যাট-মেলানো) নামের সাথে মিলে গেলেও কপি আটকে না যায়
            currentSubject  = if (isQBankCopyMode) "" else (moveTargetIds.firstOrNull()?.let { id -> allQuestions.firstOrNull { it.id == id }?.subject?.takeIf { it.isNotBlank() } } ?: subject),
            currentSubTopic = if (isQBankCopyMode) "" else (moveTargetIds.firstOrNull()?.let { id -> allQuestions.firstOrNull { it.id == id }?.subTopic?.takeIf { it.isNotBlank() } } ?: subTopic),
            openTopicFirst  = moveDialogOpenTopicFirst && !isQBankCopyMode,
            onLoadTopics    = { subj -> viewModel.adminTopicsForSubject(movePickerSheetKey, subj) },
            onRenameSubject = onAdminRenameSubject?.let { cb -> { old: String, new: String -> cb(movePickerSheetKey, old, new) } },
            onDeleteSubject = onAdminDeleteSubject?.let { cb -> { name: String -> cb(movePickerSheetKey, name) } },
            onRenameTopic   = onAdminRenameSubTopic?.let { cb -> { subj: String, old: String, new: String -> cb(movePickerSheetKey, subj, old, new) } },
            onDeleteTopic   = onAdminDeleteSubTopic?.let { cb -> { subj: String, name: String -> cb(movePickerSheetKey, subj, name) } },
            onConfirm = { newSubject, newSubTopic ->
                // ── সবচেয়ে বেশি ব্যবহৃত Topic উপরে দেখানোর জন্য প্রতিবার move
                // করার সময় সিলেকশন-কাউন্ট বাড়ানো হয় (ডিভাইস-লোকাল, SharedPreferences) ──
                val movedIds    = moveTargetIds
                val wasSingleMove = singleMoveQuestionId != null
                // ── 📍 লাস্ট মুভ পজিশন সেভ (Undo করলে আগেরটা ফেরত আসে) ──
                val prevLastMoveRaw = lastMoveRaw
                run {
                    val positions = movedIds.mapNotNull { id -> pagedQuestions.indexOfFirst { it.id == id }.takeIf { it >= 0 } }
                    val pm = positions.maxOrNull() ?: return@run
                    val movedSet = movedIds.toSet()
                    val nextId = pagedQuestions.drop(pm + 1).firstOrNull { it.id !in movedSet }?.id.orEmpty()
                    // QBank-এ প্রশ্ন লিস্ট থেকে সরে না (Quiz-এ কপি হয়), তাই শেষ কপি করা প্রশ্নটাই
                    // prevId, আর পজিশন = তার ঠিক পরের প্রশ্ন (সরে-যাওয়ার হিসাব বাদ) — লাস্ট মুভ চাপলে
                    // এখান থেকেই কাজ চালিয়ে যাওয়া যাবে। অন্য মোডে আগের হিসাবই থাকে।
                    val prevId = if (isQBankCopyMode) pagedQuestions.getOrNull(pm)?.id.orEmpty()
                                 else pagedQuestions.take(pm).lastOrNull { it.id !in movedSet }?.id.orEmpty()
                    val pos = if (isQBankCopyMode) (pageOffset + pm + 1)
                              else (pageOffset + pm + 1 - positions.size).coerceAtLeast(0)
                    val raw = listOf(qbankTypeTab.toString(), pos.toString(), nextId, prevId).joinToString(LM_SEP)
                    writeLastMoveRaw(ctxForPrefs, lastMoveKey, raw)
                    lastMoveRaw = raw
                }
                val fromSubject = subject
                val fromTopic   = subTopic
                onAdminMoveQuestions(moveSheetKey, movedIds, newSubject, newSubTopic)
                // ── single move হলে মাল্টিপল-সিলেকশন ও select-mode অক্ষত থাকে; শুধু
                // বাল্ক (floating bar থেকে) move হলেই সব ক্লিয়ার হয় ──
                if (wasSingleMove) {
                    singleMoveQuestionId = null
                } else {
                    isSelectMode = false
                    selectedQuestionIds.clear()
                }
                // ── ৫ সেকেন্ডের Undo স্ন্যাকবার — চাপলে ঠিক আগের Subject/Topic-এ ফিরিয়ে নেয় ──
                moveSnackbarScope.launch {
                    val autoDismiss = launch {
                        kotlinx.coroutines.delay(5000)
                        moveSnackbarHostState.currentSnackbarData?.dismiss()
                    }
                    val result = moveSnackbarHostState.showSnackbar(
                        message     = if (isQBankCopyMode)
                            "Quiz-এ পাঠানো হচ্ছে (${movedIds.size}টি) ➜ $newSubject / $newSubTopic"
                        else
                            "সরানো হয়েছে (${movedIds.size}টি) ➜ $newSubject / $newSubTopic",
                        // QBank-এ কপি হয় বলে Undo নেই (QBank-এর প্রশ্ন তো সরেইনি)
                        actionLabel = if (isQBankCopyMode) null else "Undo",
                        duration    = SnackbarDuration.Indefinite
                    )
                    autoDismiss.cancel()
                    if (result == SnackbarResult.ActionPerformed) {
                        onAdminMoveQuestions(moveSheetKey, movedIds, fromSubject, fromTopic)
                        writeLastMoveRaw(ctxForPrefs, lastMoveKey, prevLastMoveRaw)
                        lastMoveRaw = prevLastMoveRaw
                    }
                }
            },
            onDismiss = { showMoveQuestionsDialog = false; singleMoveQuestionId = null }
        )
    }

    // ── প্রশ্ন-নম্বর গ্রিড শিট ──
    if (showNumberSheet) {
        QuestionNumberSheet(
            cells     = pagedQuestions.map { it.toNumCell() },
            current   = listState.firstVisibleItemIndex,
            onPick    = { idx ->
                showNumberSheet = false
                scrollScope.launch { listState.animateScrollToItem(idx) }
            },
            onDismiss = { showNumberSheet = false }
        )
    }

    // ── Submit confirmation dialog ──
    if (showSubmitDialog) {
        val unanswered = effectiveTotal - answered
        AlertDialog(
            onDismissRequest = { showSubmitDialog = false },
            title = {
                Text("সাবমিট করবেন?", fontFamily = NotoSansBengali,
                    fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ResultStat("মোট প্রশ্ন", "${questions.size} টি", Color(0xFF4F46E5))
                    ResultStat("উত্তর দিয়েছেন", "$answered টি", Color(0xFF10B981))
                    if (unanswered > 0) {
                        ResultStat("উত্তর দেননি", "$unanswered টি", Color(0xFFEF4444))
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { showSubmitDialog = false; onSubmit() },
                    colors  = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                    shape   = RoundedCornerShape(12.dp)
                ) {
                    Text("সাবমিট করুন", fontFamily = NotoSansBengali, fontWeight = FontWeight.ExtraBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSubmitDialog = false }) {
                    Text("আরো দেখি", fontFamily = NotoSansBengali, color = Color(0xFF4F46E5))
                }
            },
            shape = RoundedCornerShape(20.dp)
        )
    }

    // ── Study: ⌨️ রিকল-টাইপিং মোডের নিচের "সাবমিট" বাটনের ফলাফল ডায়ালগ —
    // চেক চলাকালীন কতগুলার মধ্যে কতগুলো চেক হয়ে গেছে তা দেখায়, তারপর মোট
    // "কয়টা সঠিক / কয়টা ভুল" এর হিসাব — "বিস্তারিত" চাপলে কোন কোনগুলো ভুল
    // হয়েছে (সঠিক উত্তর সহ) তার তালিকা দেখা যাবে। ──
    if (mode == StudyMode.STUDY && studyRecallMode && (studySubmitChecking || studySubmitResults != null)) {
        AlertDialog(
            onDismissRequest = {
                if (!studySubmitChecking) {
                    studySubmitResults = null
                    studySubmitShowDetails = false
                }
            },
            title = {
                Text("সাবমিট ফলাফল", fontFamily = NotoSansBengali,
                    fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
            },
            text = {
                val results = studySubmitResults
                when {
                    studySubmitChecking -> {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color(0xFF4F46E5))
                                Spacer(Modifier.width(10.dp))
                                Text("🤖 AI দিয়ে যাচাই করা হচ্ছে…", fontFamily = NotoSansBengali, fontSize = 13.sp)
                            }
                            Text(
                                "${studySubmitProgress.first}/${studySubmitProgress.second} প্রশ্ন চেক হয়েছে",
                                fontFamily = NotoSansBengali, fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    results != null && results.isEmpty() -> {
                        Text("কোনো উত্তর টাইপ করা হয়নি — আগে টাইপ-বক্সে উত্তর লিখুন, তারপর সাবমিট করুন।",
                            fontFamily = NotoSansBengali, fontSize = 13.sp)
                    }
                    results != null -> {
                        val checkedResults = results.filter { it.verdict != null }
                        val unknownCount   = results.size - checkedResults.size
                        val correctCount   = checkedResults.count { it.verdict == true }
                        val wrongCount     = checkedResults.count { it.verdict == false }
                        val wrongItems     = results.filter { it.verdict == false }
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                SubmitStatChip("মোট", "${results.size}", Color(0xFF4F46E5), Modifier.weight(1f))
                                SubmitStatChip("✅ সঠিক", "$correctCount", Color(0xFF10B981), Modifier.weight(1f))
                                SubmitStatChip("❌ ভুল", "$wrongCount", Color(0xFFEF4444), Modifier.weight(1f))
                            }
                            if (unknownCount > 0) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        "⚠️ $unknownCount টা AI দিয়ে যাচাই করা যায়নি (Settings-এ API key নেই/সব ব্যর্থ হয়েছে)।",
                                        fontFamily = NotoSansBengali, fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    TextButton(
                                        enabled = !studySubmitChecking,
                                        onClick = {
                                            val retryList = results.filter { it.verdict == null }
                                            studySubmitChecking = true
                                            studySubmitProgress = 0 to retryList.size
                                            scrollScope.launch {
                                                val updatedSubset = regradeItemsInParallel(
                                                    items = retryList,
                                                    onProgress = { done, total -> studySubmitProgress = done to total },
                                                    grade = { question, correct, user -> viewModel.gradeWrittenWithAi(question, correct, user) },
                                                    markDone = { qId -> viewModel.markStudyDone(qId, true) }
                                                )
                                                studySubmitResults = results.map { old ->
                                                    updatedSubset.find { it.questionId == old.questionId } ?: old
                                                }
                                                studySubmitChecking = false
                                            }
                                        }
                                    ) {
                                        Text("🔁 আবার চেষ্টা করুন ($unknownCount)", fontFamily = NotoSansBengali,
                                            fontWeight = FontWeight.Bold, color = Color(0xFFF59E0B))
                                    }
                                }
                            }
                            if (wrongItems.isNotEmpty()) {
                                TextButton(onClick = { studySubmitShowDetails = !studySubmitShowDetails }) {
                                    Text(
                                        if (studySubmitShowDetails) "বিস্তারিত লুকান" else "🔍 বিস্তারিত (ভুলগুলো দেখুন)",
                                        fontFamily = NotoSansBengali, fontWeight = FontWeight.Bold, color = Color(0xFF4F46E5)
                                    )
                                }
                                if (studySubmitShowDetails) {
                                    Column(
                                        Modifier
                                            .heightIn(max = 280.dp)
                                            .verticalScroll(rememberScrollState()),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        wrongItems.forEach { item ->
                                            Column(
                                                Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(Color(0xFFEF4444).copy(alpha = 0.08f))
                                                    .clickable { scrollToAndHighlight(item.localIndex, item.questionId) }
                                                    .padding(10.dp),
                                                verticalArrangement = Arrangement.spacedBy(3.dp)
                                            ) {
                                                Text("#${item.questionNumber}  ${item.questionText}", fontFamily = NotoSansBengali,
                                                    fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 2)
                                                Text("সঠিক উত্তর: ${item.correctAnswer}", fontFamily = NotoSansBengali,
                                                    fontSize = 11.sp, color = Color(0xFF10B981))
                                                Text("তোমার উত্তর: ${item.userAnswer}", fontFamily = NotoSansBengali,
                                                    fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                Text("👆 ট্যাপ করে এই প্রশ্নে যাও", fontFamily = NotoSansBengali,
                                                    fontSize = 10.sp, color = Color(0xFF4F46E5))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    else -> {}
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !studySubmitChecking,
                    onClick = {
                        studySubmitResults = null
                        studySubmitShowDetails = false
                    }
                ) {
                    Text("বন্ধ করুন", fontFamily = NotoSansBengali, color = Color(0xFF4F46E5))
                }
            },
            shape = RoundedCornerShape(20.dp)
        )
    }

    // ── Report dialog ──
    if (reportIdx >= 0) {
        val q = allQuestions.getOrNull(reportIdx - vmPageBase)
        ReportDialog(
            questionId   = q?.id ?: "",
            questionText = q?.question ?: "",
            onReport     = { viewModel.reportQuestion(reportIdx, it); reportIdx = -1 },
            onDismiss    = { reportIdx = -1 }
        )
    }

    // ── 🤖 প্রশ্ন-ভিত্তিক ভয়েস AI চ্যাট — "পরের প্রশ্ন"-এ voiceAiIdx+1 হয়ে পরের
    // QuestionCard-এর context লোড হয়, পেজের শেষ প্রশ্নে পৌঁছালে hasNext=false
    // (পরের পেজ automatically টানার দরকার নেই — এটুকুই যথেষ্ট প্রথম ভার্সনের জন্য)। ──
    voiceAiIdx?.let { idx ->
        val vq = pagedQuestions.getOrNull(idx)
        if (vq != null) {
            // ── "একই ক্যাটাগরির আরও দেখুন" বাটনের জন্য — এখন লোড করা pagedQuestions
            // থেকেই একই subject+subTopic-এর বাকি প্রশ্নগুলো (নিজেরটা বাদ দিয়ে) ──
            val related = remember(vq.id) {
                pagedQuestions.filter {
                    it.id != vq.id && it.subject == vq.subject && it.subTopic == vq.subTopic
                }
            }
            com.hanif.smartstudy.ui.aichat.QuestionVoiceAiSheet(
                item             = vq,
                mode             = mode,
                hasNext          = idx < pagedQuestions.lastIndex,
                onNext           = { voiceAiIdx = (idx + 1).coerceAtMost(pagedQuestions.lastIndex) },
                onClose          = { voiceAiIdx = null },
                relatedQuestions = related,
                onSwitchTo       = { target ->
                    val targetIdx = pagedQuestions.indexOfFirst { it.id == target.id }
                    if (targetIdx >= 0) voiceAiIdx = targetIdx
                }
            )
        } else {
            voiceAiIdx = null
        }
    }
}

// ── Admin "Move Question(s)" ডায়ালগ — দুইটা পাশাপাশি dropdown চিপ: Subject ▼ আর
// Topic ▼ (Material3 ExposedDropdownMenuBox, standard dropdown UX)। Subject বাছলেই
// পুরনো Topic reset হয়ে যায়, নতুন subject-এর Topic লিস্ট (cache থেকে থাকলে সাথে সাথে,
// নাহলে ছোট loading) লোড হয় এবং সুবিধার জন্য Topic dropdown auto-open হয়ে যায় — একটা
// ট্যাপ বাঁচে। Topic বাছার সাথে সাথেই move হয়ে যায়, আলাদা "Move করুন" কনফার্ম বাটনের
// দরকার নেই — dialog নিজে থেকেই বন্ধ হয়ে যায় (onDismiss() finishMove()-এর ভেতর থেকেই
// কল হয়)। একই জায়গায় (current subject/topic) আবার
// বাছলে move হয় না, শুধু dialog বন্ধ হয়। "🆕 নতুন Topic" এখনও Topic dropdown-এর নিচেই
// আছে — টাইপ করে ✓ চাপলে সেই মুহূর্তেই move (ViewModel নিজে থেকেই নতুন Topic বানিয়ে নেয়,
// আলাদা করে আগে Topic বানানোর দরকার নেই)। ──
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AdminMoveQuestionsPickerDialog(
    subjects        : List<String>,
    // এই মোডের সব Subject (খালি/নতুনসহ) — লোড হলে `subjects`-এর জায়গা নেয়; ব্যর্থ/খালি হলে আগেরটাই
    onLoadSubjects  : suspend () -> List<String> = { emptyList() },
    selectedCount   : Int,
    // ── QBank-এর জন্য true: প্রশ্ন Move হয় না, Quiz-এ কপি হয় (শুধু টাইটেল/হিন্ট বদলায়) ──
    copyToQuizMode  : Boolean = false,
    currentSubject  : String,
    currentSubTopic : String,
    // ── true হলে ডায়ালগ খোলার সাথে সাথেই বর্তমান Subject-এর Topic dropdown
    // সরাসরি খোলা অবস্থায় দেখা যায় (কার্ডের Topic সেগমেন্টে ট্যাপ করলে) —
    // false হলে আগের মতোই Subject dropdown দিয়ে শুরু হয় (Subject সেগমেন্টে ট্যাপ করলে) ──
    openTopicFirst  : Boolean = false,
    onLoadTopics    : suspend (subject: String) -> List<String>,
    // ── Rename/Delete (Subject ও Topic তালিকায়) — সবগুলো null হলে ✏️ বাটনই দেখায় না।
    // ডায়ালগের তালিকা সাথে সাথে (instant) বদলায়; আসল ডাটাবেজ সেভ ব্যাকগ্রাউন্ডে হয়, আর দেরিতে
    // হলেও মুছে-ফেলা/পুরনো-নাম আর ফিরে আসে না (দেখো ContentRepository-র tombstone/override) ──
    onRenameSubject : ((old: String, new: String) -> Unit)? = null,
    onDeleteSubject : ((name: String) -> Unit)? = null,
    onRenameTopic   : ((subject: String, old: String, new: String) -> Unit)? = null,
    onDeleteTopic   : ((subject: String, name: String) -> Unit)? = null,
    onConfirm       : (newSubject: String, newSubTopic: String) -> Unit,
    onDismiss       : () -> Unit
) {
    val scope = rememberCoroutineScope()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val topicsCache = remember { mutableStateMapOf<String, List<String>>() }
    val canEdit = onRenameSubject != null || onDeleteSubject != null || onRenameTopic != null || onDeleteTopic != null
    var editMode by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<String?>(null) }
    var renameText by remember { mutableStateOf("") }
    var deleteTarget by remember { mutableStateOf<String?>(null) }   // এখনকার ধাপের (Subject/Topic) নাম

    var allSubjects by remember { mutableStateOf(subjects) }
    var addingNewSubject by remember { mutableStateOf(false) }
    var newSubjectText by remember { mutableStateOf("") }
    var pickedSubject by remember { mutableStateOf(currentSubject) }
    var pickedTopic by remember { mutableStateOf<String?>(null) }
    var topicsLoading by remember { mutableStateOf(false) }

    var subjectMenuExpanded by remember { mutableStateOf(false) }
    var topicMenuExpanded by remember { mutableStateOf(false) }

    var addingNewTopic by remember { mutableStateOf(false) }
    var newTopicText by remember { mutableStateOf("") }

    fun loadTopicsFor(subj: String, autoOpenTopicMenu: Boolean) {
        val cached = topicsCache[subj]
        if (cached != null) {
            if (autoOpenTopicMenu) topicMenuExpanded = true
            return
        }
        topicsLoading = true
        scope.launch {
            val topics = try { onLoadTopics(subj) } catch (e: Exception) { emptyList() }
            // ── বেশি ব্যবহৃত (বেশিবার move করা হয়েছে এমন) Topic উপরে ──
            topicsCache[subj] = sortTopicsByUsage(ctx, subj, topics)
            if (pickedSubject == subj) {
                topicsLoading = false
                if (autoOpenTopicMenu) topicMenuExpanded = true
            }
        }
    }

    // প্রথমবার ডায়ালগ খুললেই বর্তমান subject-এর Topic লোড হয়ে যাক — Topic
    // সেগমেন্ট থেকে খোলা হলে (openTopicFirst) সাথে সাথেই Topic dropdown-ও
    // auto-open হয়ে যায়, এক ট্যাপেই কাজ হয়ে যায়। Subject সেগমেন্ট থেকে খোলা
    // হলে (openTopicFirst == false) বদলে Subject dropdown-টাই সরাসরি auto-open হয়। ──
    LaunchedEffect(Unit) {
        val loaded = try { onLoadSubjects() } catch (e: Exception) { emptyList() }
        if (loaded.isNotEmpty()) allSubjects = loaded
        loadTopicsFor(currentSubject, autoOpenTopicMenu = false)
    }

    fun finishMove(newSubject: String, newSubTopic: String) {
        if (newSubject != currentSubject || newSubTopic != currentSubTopic) {
            // ── QBank → Quiz: গন্তব্য Subject ও Topic সাথে সাথে স্থায়ীভাবে মার্ক (✅) ──
            if (copyToQuizMode) com.hanif.smartstudy.util.QuizMovedMarkStore.mark(ctx, newSubject, newSubTopic)
            onConfirm(newSubject, newSubTopic)
        }
        onDismiss()   // move হোক বা না হোক (একই জায়গা হলে), dialog সবসময় বন্ধ হয়ে যাবে
    }

    // ── ২-ধাপ: ধাপ ০ = শুধু Subject তালিকা (৩ কলাম গ্রিড, সব Subject);
    // Subject-এ ট্যাপ করলে ধাপ ১ = সেই Subject-এর সব Topic (৩ কলাম গ্রিড, "আরও" নেই) ──
    var stage by remember { mutableStateOf(if (openTopicFirst) 1 else 0) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (copyToQuizMode) "📦 ${selectedCount}টি প্রশ্ন Quiz-এ পাঠান" else "📦 ${selectedCount}টি প্রশ্ন Move করুন", fontFamily = NotoSansBengali, fontWeight = FontWeight.ExtraBold, color = Color(0xFF0EA5E9)) },
        text = {
            val sortedSubjects = remember(allSubjects) { sortSubjectsByUsage(ctx, allSubjects) }
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (stage == 0) {
                    Text(
                        "প্রথমে Subject বেছে নিন, তারপর তার Topic দেখাবে",
                        fontFamily = NotoSansBengali, fontSize = 12.sp, color = Color(0xFF6B7280)
                    )
                    if (allSubjects.isEmpty()) {
                        Text("⚠️ কোনো Subject পাওয়া যায়নি", fontFamily = NotoSansBengali, fontSize = 12.sp, color = Color(0xFFEF4444))
                    }

                    // ── শুধু Subject গ্রিড (বেশি ব্যবহৃত আগে) ──
                    val subjectCells = buildList {
                        sortedSubjects.forEach { subj ->
                            val subjMarked = copyToQuizMode && com.hanif.smartstudy.util.QuizMovedMarkStore.isSubjectMarked(ctx, subj)
                            add(MoveCell(if (subjMarked) "✅ $subj" else subj, selected = subj == pickedSubject,
                                accent = if (subjMarked) Color(0xFF16A34A) else null) {
                                if (subj != pickedSubject) {
                                    pickedSubject = subj
                                    pickedTopic = null
                                    addingNewTopic = false
                                    newTopicText = ""
                                }
                                loadTopicsFor(subj, autoOpenTopicMenu = false)
                                stage = 1
                            })
                        }
                        add(MoveCell("🆕 নতুন Subject", accent = Color(0xFF16A34A)) { addingNewSubject = true; newSubjectText = "" })
                    }
                    if (canEdit) {
                        TextButton(onClick = { editMode = !editMode; renaming = null }) {
                            Text(if (editMode) "✔ সম্পাদনা শেষ" else "✏️ Rename / 🗑 Delete",
                                fontFamily = NotoSansBengali, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                    if (editMode && canEdit) {
                        MoveEditList(
                            names = sortedSubjects,
                            renaming = renaming, renameText = renameText,
                            canRename = onRenameSubject != null, canDelete = onDeleteSubject != null,
                            onRenameTextChange = { renameText = it },
                            onStartRename = { renaming = it; renameText = it },
                            onCancelRename = { renaming = null },
                            onConfirmRename = { old, new ->
                                val nn = new.trim()
                                if (nn.isNotBlank() && nn != old) {
                                    // ── instant: তালিকা + cache + বাছাই সাথে সাথে নতুন নামে ──
                                    allSubjects = allSubjects.map { if (it == old) nn else it }.distinct()
                                    topicsCache.remove(old)?.let { topicsCache[nn] = it }
                                    if (pickedSubject == old) pickedSubject = nn
                                    if (copyToQuizMode) com.hanif.smartstudy.util.QuizMovedMarkStore.renameSubject(ctx, old, nn)
                                    onRenameSubject?.invoke(old, nn)
                                }
                                renaming = null
                            },
                            onDelete = { deleteTarget = it }
                        )
                    } else {
                        MoveChipGrid(subjectCells, columns = 3)
                    }

                    // ── নতুন Subject টাইপ করার ফিল্ড — ✓ চাপলে সেই Subject সিলেক্ট হয়ে Topic ধাপে যায় ──
                    if (addingNewSubject) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedTextField(
                                value = newSubjectText,
                                onValueChange = { newSubjectText = it },
                                label = { Text("নতুন Subject-এর নাম", fontFamily = NotoSansBengali) },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = {
                                    val name = newSubjectText.trim()
                                    if (name.isNotBlank()) {
                                        if (name !in allSubjects) allSubjects = allSubjects + name
                                        pickedSubject = name
                                        pickedTopic = null
                                        topicsCache[name] = topicsCache[name] ?: emptyList()
                                        addingNewSubject = false
                                        // নতুন Subject-এ Topic নেই — সরাসরি নতুন-Topic ফিল্ড
                                        addingNewTopic = true
                                        newTopicText = ""
                                        stage = 1
                                    }
                                },
                                enabled = newSubjectText.isNotBlank()
                            ) {
                                Text("✓", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold,
                                    color = if (newSubjectText.isNotBlank()) Color(0xFF16A34A) else Color(0xFF9CA3AF))
                            }
                        }
                    }
                } else {
                    Text(
                        if (copyToQuizMode) "Topic-এ ট্যাপ করলেই MCQ-গুলো Quiz-এ যোগ হবে (QBank-এ প্রশ্ন যেমন আছে তেমনই থাকবে)" else "Topic-এ ট্যাপ করলেই সাথে সাথে Move হবে",
                        fontFamily = NotoSansBengali, fontSize = 12.sp, color = Color(0xFF6B7280)
                    )

                    // ── নির্বাচিত Subject-এর সব Topic (৩ কলাম, ট্যাপ করার সাথে সাথেই move) ──
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Topic  ·  $pickedSubject", fontFamily = NotoSansBengali, fontSize = 11.sp,
                            fontWeight = FontWeight.Bold, color = Color(0xFF0369A1), modifier = Modifier.weight(1f, fill = false),
                            maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        if (topicsLoading) CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                    }
                    val topics = topicsCache[pickedSubject].orEmpty()
                    if (!topicsLoading && topics.isEmpty()) {
                        Text("এই বিষয়ে এখনো কোনো Topic নেই", fontFamily = NotoSansBengali, fontSize = 12.sp, color = Color(0xFF6B7280))
                    }
                    val topicCells = buildList {
                        topics.forEach { topic ->
                            val topicMarked = copyToQuizMode && com.hanif.smartstudy.util.QuizMovedMarkStore.isTopicMarked(ctx, pickedSubject, topic)
                            add(MoveCell(if (topicMarked) "✅ $topic" else topic, selected = topic == pickedTopic,
                                accent = if (topicMarked) Color(0xFF16A34A) else null) {
                                pickedTopic = topic
                                finishMove(pickedSubject, topic)
                            })
                        }
                        if (!topicsLoading) {
                            add(MoveCell("🆕 নতুন Topic", accent = Color(0xFF16A34A)) { addingNewTopic = true; newTopicText = "" })
                        }
                    }
                    if (canEdit) {
                        TextButton(onClick = { editMode = !editMode; renaming = null }) {
                            Text(if (editMode) "✔ সম্পাদনা শেষ" else "✏️ Rename / 🗑 Delete",
                                fontFamily = NotoSansBengali, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                    if (editMode && canEdit) {
                        MoveEditList(
                            names = topics,
                            renaming = renaming, renameText = renameText,
                            canRename = onRenameTopic != null, canDelete = onDeleteTopic != null,
                            onRenameTextChange = { renameText = it },
                            onStartRename = { renaming = it; renameText = it },
                            onCancelRename = { renaming = null },
                            onConfirmRename = { old, new ->
                                val nn = new.trim()
                                if (nn.isNotBlank() && nn != old) {
                                    // ── instant: Topic তালিকায় সাথে সাথে নতুন নাম ──
                                    topicsCache[pickedSubject] = topics.map { if (it == old) nn else it }.distinct()
                                    if (copyToQuizMode) com.hanif.smartstudy.util.QuizMovedMarkStore.renameTopic(ctx, pickedSubject, old, nn)
                                    onRenameTopic?.invoke(pickedSubject, old, nn)
                                }
                                renaming = null
                            },
                            onDelete = { deleteTarget = it }
                        )
                    } else {
                        MoveChipGrid(topicCells, columns = 3)
                    }

                    // ── নতুন Topic টাইপ করার ফিল্ড — ✓ চাপলেই সেই মুহূর্তেই move ──
                    if (addingNewTopic) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedTextField(
                                value = newTopicText,
                                onValueChange = { newTopicText = it },
                                label = { Text("নতুন Topic-এর নাম", fontFamily = NotoSansBengali) },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = {
                                    val name = newTopicText.trim()
                                    if (name.isNotBlank()) {
                                        addingNewTopic = false
                                        finishMove(pickedSubject, name)
                                    }
                                },
                                enabled = newTopicText.isNotBlank()
                            ) {
                                Text("✓", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold,
                                    color = if (newTopicText.isNotBlank()) Color(0xFF16A34A) else Color(0xFF9CA3AF))
                            }
                        }
                    }
                }
            }
        },
        dismissButton = if (stage == 1) {
            { TextButton(onClick = { stage = 0; addingNewTopic = false }) { Text("← Subject তালিকা", fontFamily = NotoSansBengali) } }
        } else null,
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("বন্ধ করুন", fontFamily = NotoSansBengali) }
        }
    )

    // ── ডিলিট কনফার্ম — হ্যাঁ চাপলেই তালিকা থেকে সাথে সাথে সরে যায়; আসল ডিলিট ব্যাকগ্রাউন্ডে ──
    deleteTarget?.let { target ->
        val isSubjectStage = stage == 0
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("🗑 ডিলিট করবেন?", fontFamily = NotoSansBengali, fontWeight = FontWeight.ExtraBold, color = Color(0xFFEF4444)) },
            text = {
                Text(
                    if (isSubjectStage) "\"$target\" বিষয় এবং তার সব Topic ও প্রশ্ন চিরতরে মুছে যাবে। এই কাজ ফেরানো যাবে না!"
                    else "\"$target\" Topic-এর সব প্রশ্ন চিরতরে মুছে যাবে। এই কাজ ফেরানো যাবে না!",
                    fontFamily = NotoSansBengali, fontSize = 13.sp, fontWeight = FontWeight.Bold
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (isSubjectStage) {
                        allSubjects = allSubjects - target
                        topicsCache.remove(target)
                        if (pickedSubject == target) { pickedSubject = ""; pickedTopic = null }
                        if (copyToQuizMode) com.hanif.smartstudy.util.QuizMovedMarkStore.deleteSubject(ctx, target)
                        onDeleteSubject?.invoke(target)
                    } else {
                        topicsCache[pickedSubject] = topicsCache[pickedSubject].orEmpty().filter { it != target }
                        if (copyToQuizMode) com.hanif.smartstudy.util.QuizMovedMarkStore.deleteTopic(ctx, pickedSubject, target)
                        onDeleteTopic?.invoke(pickedSubject, target)
                    }
                    deleteTarget = null
                }) { Text("হ্যাঁ, ডিলিট করুন", fontFamily = NotoSansBengali, fontWeight = FontWeight.ExtraBold, color = Color(0xFFEF4444)) }
            },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("না, বাতিল", fontFamily = NotoSansBengali) } }
        )
    }
}

/** Move/কপি ডায়ালগের সম্পাদনা-মোড: প্রতিটা নামের পাশে ✏️ Rename ও 🗑 Delete; Rename-এ নামের নিচেই ইনলাইন বক্স */
@Composable
internal fun MoveEditList(
    names: List<String>,
    renaming: String?,
    renameText: String,
    canRename: Boolean,
    canDelete: Boolean,
    onRenameTextChange: (String) -> Unit,
    onStartRename: (String) -> Unit,
    onCancelRename: () -> Unit,
    onConfirmRename: (old: String, new: String) -> Unit,
    onDelete: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (names.isEmpty()) {
            Text("কিছু পাওয়া যায়নি", fontFamily = NotoSansBengali, fontSize = 12.sp, color = Color(0xFF6B7280))
        }
        names.forEach { name ->
            Row(
                Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF0EA5E9).copy(alpha = 0.07f))
                    .padding(start = 10.dp, end = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(name, modifier = Modifier.weight(1f).padding(vertical = 8.dp),
                    fontFamily = NotoSansBengali, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                if (canRename) {
                    TextButton(onClick = { onStartRename(name) }, contentPadding = PaddingValues(horizontal = 8.dp)) {
                        Text("✏️", fontSize = 16.sp)
                    }
                }
                if (canDelete) {
                    TextButton(onClick = { onDelete(name) }, contentPadding = PaddingValues(horizontal = 8.dp)) {
                        Text("🗑", fontSize = 16.sp)
                    }
                }
            }
            if (renaming == name) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    OutlinedTextField(
                        value = renameText, onValueChange = onRenameTextChange,
                        label = { Text("নতুন নাম", fontFamily = NotoSansBengali) },
                        singleLine = true, modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = { onConfirmRename(name, renameText) },
                        enabled = renameText.trim().isNotBlank() && renameText.trim() != name
                    ) { Text("✓", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF16A34A)) }
                    TextButton(onClick = onCancelRename) { Text("✕", fontSize = 18.sp, color = Color(0xFF9CA3AF)) }
                }
            }
        }
    }
}

private data class MoveCell(
    val label: String,
    val selected: Boolean = false,
    val accent: Color? = null,
    val onClick: () -> Unit
)

/** সমান-প্রস্থের কলামে চিপ-গ্রিড (ডিফল্ট ৩ কলাম) — লম্বা তালিকাতেও স্ক্রল কম লাগে */
@Composable
private fun MoveChipGrid(cells: List<MoveCell>, columns: Int = 3) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        cells.chunked(columns).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { c ->
                    val base = c.accent ?: Color(0xFF0EA5E9)
                    val shape = RoundedCornerShape(10.dp)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 42.dp)
                            .clip(shape)
                            .background(if (c.selected) base else base.copy(alpha = 0.10f))
                            .border(1.dp, base.copy(alpha = if (c.selected) 1f else 0.35f), shape)
                            .clickable(onClick = c.onClick)
                            .padding(horizontal = 5.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            c.label,
                            fontFamily = NotoSansBengali, fontSize = 11.5.sp,
                            fontWeight = if (c.selected) FontWeight.ExtraBold else FontWeight.Medium,
                            color = if (c.selected) Color.White else (if (c.accent == null) Color(0xFF0369A1) else base),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            maxLines = 2, lineHeight = 14.sp,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                        )
                    }
                }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/**
 * Review System (Admin-only) — বড়, স্পষ্ট ✓ বাটন। রিভিউ করা হয়ে গেলে সবুজ+ভরাট,
 * না হলে ধূসর+ফাঁকা আউটলাইন — এক নজরে বোঝা যায় কোনটা বাকি।
 */
@Composable
private fun ReviewTickButton(reviewed: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 2.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (reviewed) Color(0xFF16A34A).copy(alpha = 0.12f) else Color(0xFFF59E0B).copy(alpha = 0.10f))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            if (reviewed) Icons.Default.CheckCircle else Icons.Outlined.CheckCircle,
            contentDescription = null,
            tint = if (reviewed) Color(0xFF16A34A) else Color(0xFFF59E0B),
            modifier = Modifier.size(22.dp)
        )
        Text(
            if (reviewed) "রিভিউ করা হয়েছে ✓" else "রিভিউ করুন",
            fontFamily = NotoSansBengali,
            fontSize   = 13.sp,
            fontWeight = FontWeight.Bold,
            color      = if (reviewed) Color(0xFF16A34A) else Color(0xFFF59E0B)
        )
    }
}

/**
 * Phase 6 — group_id-aware রেন্ডারিং: multi-part প্রশ্নের (একই instruction থেকে আসা কয়েকটা
 * sub-question) প্রথম sub-question এর ঠিক আগে এই connector-header দেখা যায়, বাকিগুলোতে
 * না — যাতে ইউজার বুঝতে পারে নিচের কয়েকটা প্রশ্ন একই সেট থেকে এসেছে।
 */
@Composable
private fun GroupConnectorHeader(groupSize: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 2.dp, start = 4.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text("🔗", fontSize = 13.sp)
        Text(
            "নিচের ${groupSize}টি প্রশ্ন একই সেট থেকে (একসাথে এসেছে)",
            fontFamily = NotoSansBengali,
            fontSize   = 11.sp,
            fontWeight = FontWeight.Bold,
            color      = Color(0xFF7C3AED)
        )
    }
}

/** প্রতিটা grouped প্রশ্নের কার্ডের ঠিক ওপরে ছোট্ট "🔗 সেট ২/৫" ব্যাজ — স্কোরিং প্রতিটা প্রশ্নে সম্পূর্ণ আলাদাই থাকে */
@Composable
private fun GroupPositionBadge(position: Int, groupSize: Int) {
    Box(modifier = Modifier.padding(start = 4.dp, top = 2.dp, bottom = 4.dp)) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF7C3AED).copy(alpha = 0.12f))
                .padding(horizontal = 8.dp, vertical = 3.dp)
        ) {
            Text(
                "🔗 সেট $position/$groupSize",
                fontFamily = NotoSansBengali,
                fontSize   = 10.sp,
                fontWeight = FontWeight.Bold,
                color      = Color(0xFF7C3AED)
            )
        }
    }
}

@Composable
private fun SubmitStatChip(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(10.dp))
            .background(color.copy(alpha = 0.1f))
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(value, fontFamily = NotoSansBengali, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = color)
        Text(label, fontFamily = NotoSansBengali, fontSize = 10.sp, color = color)
    }
}

@Composable
private fun ResultStat(label: String, value: String, color: Color) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontFamily = NotoSansBengali, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Box(
            Modifier.clip(RoundedCornerShape(8.dp))
                .background(color.copy(alpha = 0.1f))
                .padding(horizontal = 10.dp, vertical = 4.dp)
        ) {
            Text(value, fontFamily = NotoSansBengali, fontSize = 13.sp,
                fontWeight = FontWeight.ExtraBold, color = color)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuestionTopBar(
    mode     : StudyMode,
    subject  : String,
    subTopic : String,
    answered : Int,
    total    : Int,
    onBack   : () -> Unit,
    onSubmit : (() -> Unit)?,
    qbankTitle       : String? = null,
    qbankInstitution : String? = null,
    studyRevealMode         : Boolean = false,
    onToggleStudyRevealMode : (() -> Unit)? = null,
    studyRecallMode         : Boolean = false,
    onToggleStudyRecallMode : (() -> Unit)? = null,
    // ── QBank-এ 👁️/⌨️ আইকন দুটো শুধু তখনই দেখাতে হবে যখন এই পাতায় Written
    // প্রশ্ন আছে। Study mode-এ এই ফ্ল্যাগের কোনো effect নেই (আগের মতোই সবসময় দেখা যায়)। ──
    hasWrittenQuestions     : Boolean = false,
    // ── Review System (Admin-only) — student-দের কাছে এই আইকনটা সম্পূর্ণ অদৃশ্য ──
    isAdmin                 : Boolean = false,
    isReviewMode            : Boolean = false,
    onToggleReviewMode      : (() -> Unit)? = null,
    // ── Admin "Move" সিলেক্ট-মোড টগল — Review আইকনের পাশেই, একই স্টাইলে ──
    isSelectMode            : Boolean = false,
    onToggleSelectMode      : (() -> Unit)? = null,
    // ── UX ফিক্স ("Admin কন্ট্রোল সবসময় দেখা যাচ্ছে"): এই টগল অন করলেই সব কার্ডে
    // একসাথে Subject/Topic move-row + এডিট-পিল রো দেখা যাবে, ডিফল্ট বন্ধ (হাইড) ──
    isAdminControlsExpanded : Boolean = false,
    onToggleAdminControls   : (() -> Unit)? = null,
    // ── QBank "মূল প্রশ্নপত্র" হেডার-বাটন ──
    onToggleQbankPaper      : (() -> Unit)? = null,
    qbankPaperEnabled       : Boolean = false,
    qbankPaperExpanded      : Boolean = false,
    qbankPaperCount         : Int = 0,
    // ── 📍 এক্সপ্যান্ড (▾) মেনু ──
    onGoLastMove            : (() -> Unit)? = null,
    lastMoveLabel           : () -> String = { "" },
    onGoLastTechnique       : (() -> Unit)? = null,
    lastTechniqueLabel      : () -> String = { "" }
) {
    // Study তে সবসময়, QBank-এ শুধু Written প্রশ্ন থাকলে
    val showRevealRecallIcons = mode == StudyMode.STUDY ||
        (mode == StudyMode.QBANK && hasWrittenQuestions)
    TopAppBar(
        title = {
            if (mode == StudyMode.QBANK && !qbankTitle.isNullOrBlank()) {
                // ── QBank প্রশ্নপত্র: ওপরে পদবী, তার নিচে সুন্দর করে প্রতিষ্ঠান (শুধু ১৬-২০ গ্রেডে) ──
                Column {
                    Text(qbankTitle, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface, fontFamily = NotoSansBengali,
                        maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    if (!qbankInstitution.isNullOrBlank()) {
                        Text("🏛 $qbankInstitution", fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF0891B2), fontFamily = NotoSansBengali,
                            maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    }
                    // উত্তর-সংখ্যা শুধু নিচের টাইমার-বারে একবারই দেখানো হয়
                }
            } else
            Column {
                Text(subTopic.ifBlank { subject }, fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface, fontFamily = NotoSansBengali, maxLines = 1)
                if (mode != StudyMode.STUDY) {
                    Text(subject, fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = NotoSansBengali)
                } else {
                    Text(subject, fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = NotoSansBengali)
                }
            }
        },
        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(Icons.Default.ArrowBack, null)
            }
        },
        actions = {
            // ── QBank: "মূল প্রশ্নপত্র" বাটন — হেডারের ডান পাশে ──
            if (mode == StudyMode.QBANK && onToggleQbankPaper != null) {
                QuestionPaperHeaderButton(
                    enabled  = qbankPaperEnabled,
                    expanded = qbankPaperExpanded,
                    onClick  = onToggleQbankPaper,
                    modifier = Modifier.padding(end = 8.dp),
                    count    = qbankPaperCount
                )
            }
            // ── UX ফিক্স ("Admin কন্ট্রোল সবসময় দেখা যাচ্ছে, জায়গা নষ্ট হচ্ছে"): এই
            // একটা 🔧 টগল দিয়ে সব কার্ডের move-row/edit-pill-row একসাথে দেখানো/লুকানো
            // যায় — ডিফল্ট বন্ধ (student-এর মতো ক্লিন ভিউ), Admin ইচ্ছা করলেই খুলবে ──
            if (isAdmin && onToggleAdminControls != null) {
                IconButton(onClick = onToggleAdminControls) {
                    Icon(
                        Icons.Default.Build,
                        contentDescription = "Admin Tools",
                        modifier = Modifier.size(20.dp),
                        tint = if (isAdminControlsExpanded) Indigo600 else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            // ── Review System (Admin-only) — শুধু Admin দেখে, student-দের কাছে অদৃশ্য।
            // ইতিমধ্যে থাকা 👁️/⌨️ আইকনের পাশেই বসে, একই স্টাইলে ──
            if (isAdmin && onToggleReviewMode != null && mode != StudyMode.QBANK) {
                IconButton(onClick = onToggleReviewMode) {
                    Icon(
                        Icons.Default.FactCheck,
                        contentDescription = if (isReviewMode) "রিভিউ মোড: চালু" else "রিভিউ মোড: বন্ধ",
                        tint = if (isReviewMode) Indigo600 else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            // ── Admin "Move" সিলেক্ট-মোড টগল — চালু থাকলে প্রতিটা কার্ডের পাশে চেকবক্স
            // দেখা যায়, এক/একাধিক প্রশ্ন সিলেক্ট করে নিচের floating bar দিয়ে move করা যায় ──
            if (isAdmin && onToggleSelectMode != null) {
                IconButton(onClick = onToggleSelectMode) {
                    Icon(
                        if (isSelectMode) Icons.Default.CheckBox else Icons.Default.CheckBoxOutlineBlank,
                        contentDescription = if (isSelectMode) "সিলেক্ট মোড: চালু" else "সিলেক্ট মোড: বন্ধ",
                        tint = if (isSelectMode) Indigo600 else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            // ── ▾ এক্সপ্যান্ড — মুভ আইকনের ঠিক পাশে। ট্যাপ করলে "📍 লাস্ট মুভ দেখুন" (শুধু Admin)
            // আর "💡 লাস্ট টেকনিক দেখুন" অপশন আসে — চাপলে সরাসরি সেই প্রশ্নে স্ক্রল হয় ──
            if ((isAdmin && onGoLastMove != null) || onGoLastTechnique != null) {
                var lastMenuOpen by remember { mutableStateOf(false) }
                Box {
                    IconButton(onClick = { lastMenuOpen = true }, modifier = Modifier.size(28.dp)) {
                        Icon(
                            Icons.Default.KeyboardArrowDown,
                            contentDescription = "লাস্ট মুভ / টেকনিক",
                            tint = if (lastMenuOpen) Indigo600 else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    DropdownMenu(expanded = lastMenuOpen, onDismissRequest = { lastMenuOpen = false }) {
                        if (isAdmin && onGoLastMove != null) {
                            DropdownMenuItem(
                                text = { Text(lastMoveLabel(), fontFamily = NotoSansBengali, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) },
                                onClick = { lastMenuOpen = false; onGoLastMove() }
                            )
                        }
                        if (onGoLastTechnique != null) {
                            DropdownMenuItem(
                                text = { Text(lastTechniqueLabel(), fontFamily = NotoSansBengali, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) },
                                onClick = { lastMenuOpen = false; onGoLastTechnique() }
                            )
                        }
                    }
                }
            }
            if (onSubmit != null) {
                TextButton(onClick = onSubmit) {
                    Text("সাবমিট", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold,
                        color = Indigo600, fontFamily = NotoSansBengali)
                }
            }
            // ── Study/QBank: "শুধু প্রশ্ন দেখ" টগল — QBank-এ শুধু Written প্রশ্ন
            //    থাকলেই দেখা যায় (MCQ-তে উত্তর এমনিতেই সিলেক্ট করার আগ পর্যন্ত হাইড থাকে) ──
            // ── Study Nav Phase 2: "Aa" পড়ার সেটিংস (ফন্ট/লাইন স্পেসিং/উইডথ/থিম/ফুলস্ক্রিন) ──
            if (mode == StudyMode.STUDY) {
                var showReaderSettings by remember { mutableStateOf(false) }
                StudyFullscreenEffect(StudyReaderStore.settings.fullscreen)
                StudyFocusTicker()
                IconButton(onClick = { showReaderSettings = true }) {
                    Text(
                        "Aa",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontFamily = NotoSansBengali
                    )
                }
                if (showReaderSettings) {
                    StudyReaderSettingsSheet(onDismiss = { showReaderSettings = false })
                }
            }
            if (showRevealRecallIcons && onToggleStudyRevealMode != null) {
                IconButton(onClick = onToggleStudyRevealMode) {
                    Icon(
                        if (studyRevealMode) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                        contentDescription = if (studyRevealMode) "শুধু প্রশ্ন মোড: চালু" else "শুধু প্রশ্ন মোড: বন্ধ",
                        tint = if (studyRevealMode) Indigo600 else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            // ── ⌨️ রিকল-টাইপিং মোড টগল — চালু করলে উত্তর দেখার আগে টাইপ-বক্সে
            //    নিজে লিখে Enter চাপতে হয়, তারপর ঠিক/ভুল বেছে Enter চাপলেই
            //    পরের প্রশ্নে চলে যায়। বন্ধ থাকলে সবকিছু আগের মতোই। QBank-এ শুধু
            //    Written প্রশ্ন থাকলেই দেখা যায়। ──
            if (showRevealRecallIcons && onToggleStudyRecallMode != null) {
                IconButton(onClick = onToggleStudyRecallMode) {
                    Icon(
                        Icons.Default.Keyboard,
                        contentDescription = if (studyRecallMode) "টাইপ করে উত্তর মেলানো মোড: চালু" else "টাইপ করে উত্তর মেলানো মোড: বন্ধ",
                        tint = if (studyRecallMode) Indigo600 else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
    )
}
