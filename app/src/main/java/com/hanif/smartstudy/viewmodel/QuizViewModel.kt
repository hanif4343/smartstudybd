package com.hanif.smartstudy.viewmodel

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.hanif.smartstudy.data.local.ContentCache
import com.hanif.smartstudy.data.local.TestHistoryCache
import com.hanif.smartstudy.data.local.LocalModelTestStore
import com.hanif.smartstudy.BuildConfig
import kotlinx.coroutines.Dispatchers
import com.hanif.smartstudy.data.model.*
import com.hanif.smartstudy.data.repository.ContentRepository
import com.hanif.smartstudy.data.repository.DataState
import com.hanif.smartstudy.data.remote.ApiResult
import com.hanif.smartstudy.ui.quiz.StudyRevisionStore
import com.hanif.smartstudy.ui.quiz.StudyTopicStatus
import com.hanif.smartstudy.ui.quiz.computeTopicStatus
import com.hanif.smartstudy.util.SessionManager
import com.hanif.smartstudy.util.AudienceFilter.filterForUser
import com.hanif.smartstudy.util.AudienceFilter.forUser
import kotlinx.coroutines.*
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update

/** QBank টপিক টেস্ট — পিকার ডাটা: বিষয় + তার টপিকগুলো (QBank প্রশ্নসংখ্যাসহ) */
data class QBankTopicEntry(val topicId: String, val name: String, val qbankCount: Int)
data class QBankTopicSubject(val subjectId: String, val name: String, val topics: List<QBankTopicEntry>)
/** চলমান টপিক টেস্ট — back/retry-এর জন্য */
data class QBankTopicTestActive(
    val subjectId: String, val subjectName: String,
    val topicId: String, val topicName: String,
    val requested: Int, val questionIds: List<String>
)

data class QuizUiState(
    val mode          : StudyMode        = StudyMode.QUIZ,
    // ── Quiz "Set Own Subject" — SSC / HSC / একটা বিষয়ের key (QuizOwnPick.Option.key), null = সব ──
    val ownPick       : String?          = null,
    // true = ইউজার বাছা "নিজের বিষয়" খুলেছে — শুধু তখনই ownPick-এর audience/বিষয়-ফিল্টার কার্যকর;
    // মূল Quiz-এর সব বিষয় (ownScopeActive=false) সবসময় আগের মতোই দেখায়
    val ownScopeActive: Boolean          = false,
    val navPath       : NavPath          = NavPath(),
    val subjects      : List<SubjectEntry>   = emptyList(),
    val subTopics     : List<SubTopicEntry>  = emptyList(),
    // ── Fix 2: Room-এ ক্যাশ হওয়া topicId-গুলো ("ক্যাশে আছে" ব্যাজ) ──
    val cachedTopicIds: Set<String>         = emptySet(),
    val questions     : List<QuestionItem>   = emptyList(),
    val isLoading     : Boolean          = true,
    val error         : String?          = null,
    val isQuizActive  : Boolean          = false,
    // ── Room pagination ──
    val totalQuestions: Int              = 0,    // এই subTopic-এ মোট কতটা প্রশ্ন (Room count)
    val questionsLoading: Boolean        = false, // প্রশ্ন লোড হচ্ছে কিনা (page change এ)
    val timerSec      : Int              = 0,
    val totalTimeSec  : Int              = 0,
    val answeredCount : Int              = 0,
    val result        : QuizResult?      = null,
    val showResult    : Boolean          = false,
    val isMockZone    : Boolean          = false,
    val mockConfig    : MockTestConfig   = MockTestConfig(),
    // টাইমার শেষ হয়ে অটো-সাবমিট হওয়ার সময় written প্রশ্নে টাইপ-করা-কিন্তু-submit-না-করা
    // ড্রাফট টেক্সট হারিয়ে না যাওয়ার জন্য — key: QuestionItem.sourceKey()
    val writtenDrafts : Map<String, String> = emptyMap(),
    // ── Model Test (এডমিন-কিউরেটেড, ফিক্সড) ──
    // ── Model Test (এডমিন-কিউরেটেড, ফিক্সড) ──
    // Mock Test-এর মতোই একটা গ্লোবাল এন্ট্রি — Study/Quiz/QBank subject list-এর নিচে বাটন,
    // ট্যাপ করলে প্রথমে subject picker, তারপর সেই subject-এর test list
    val isModelTestSubjectPicker : Boolean              = false,
    val modelTestSubjectList     : List<Pair<String,Int>> = emptyList(),  // subject -> কতগুলো টেস্ট আছে
    // ── QBank Model Test (পরীক্ষা-ক্যাটাগরি → প্রশ্ন সংখ্যা → preview → শুরু) ──
    val isQBankMtZone        : Boolean            = false,
    val qbmtCategory         : String             = "",
    val qbmtCount            : Int                = 100,
    // ── লিখিত মডেল টেস্ট (সব বিষয় মিলিয়ে একটাই পেপার) ──
    val qbmtKind             : Int                = 0,        // 0 = MCQ, 1 = লিখিত (মডেল টেস্ট পেজের ট্যাব)
    val wmtPlan              : com.hanif.smartstudy.util.WrittenModelTestEngine.Plan? = null,
    val wmtCount             : Int                = 40,       // মোট প্রশ্ন: ২৫ / ৪০ / ৫০ (৫টা করে সেকশন)
    val qbmtLoading          : Boolean            = false,
    val qbmtPlan             : com.hanif.smartstudy.util.QBankModelTestEngine.Plan? = null,
    val qbmtError            : String?            = null,
    val activeQBankMt        : com.hanif.smartstudy.util.QBankModelTestEngine.Active? = null,
    // ── QBank টপিক টেস্ট (বিষয় → টপিক → টেস্ট) — প্রশ্নপত্র নয়, টপিক ধরে সিরিয়াল টেস্ট ──
    val isQBankTopicTestZone  : Boolean              = false,
    val qbttSubjects          : List<QBankTopicSubject> = emptyList(),
    val qbttSelectedSubjectId : String?             = null,
    val qbttSelectedSubjectName: String             = "",
    val qbttSelectedTopicId   : String?             = null,
    val qbttSelectedTopicName : String              = "",
    val qbttMcqCount          : Int                 = 0,
    val qbttLength            : Int                 = 20,   // 10 / 20 / 50, -1 = সব
    val qbttLoading           : Boolean             = false,
    val qbttError             : String?             = null,
    val activeQBankTopicTest  : QBankTopicTestActive? = null,
    // ── Display Mode সেটিং (Admin Settings থেকে, DataStore) ──
    val questionPresentationMode: String             = "scroll",    // "scroll" | "paginated"
    val answerFeedback          : String            = "immediate", // "immediate" | "on_submit"
    // ── On Submission: জমানো উত্তর (questionId → option 1..4), সাবমিটে apply হয় ──
    val pendingMcqSelections    : Map<String, Int>  = emptyMap(),
    val paperTestLoading     : Boolean            = false,
    val paperTestProgress    : String?            = null,
    val paperTestReturn      : List<QuestionItem> = emptyList(),
    val paperTestError       : String?            = null,
    val isModelTestZone      : Boolean            = false,   // Model Test list (test 1,2,3...) দেখানো হচ্ছে
    val modelTestSubject     : String             = "",
    val modelTests           : List<ModelTestMeta> = emptyList(),
    val pendingModelTestType : ModelTestMeta?      = null,    // type=="both" হলে MCQ/Written bottom sheet এর জন্য
    val activeModelTest      : ModelTestMeta?      = null,    // বর্তমানে চলমান/সদ্য-শেষ Model Test — back/retry নেভিগেশনের জন্য
    val activeModelTestType  : String?             = null,
    // ── Model Test — ইউজার নিজে জেনারেট করে (QBank-only entry, Quiz sheet থেকে পুল, লোকাল স্টোরেজ) ──
    val isModelTestJobUser       : Boolean         = false,   // true হলে subject picker স্কিপ হয়ে সরাসরি "সকল বিষয়" ব্যাচ খোলে
    val showModelTestGenerateSheet : Boolean       = false,   // "+ নতুন মডেল টেস্ট বানান" ফর্ম
    val isGeneratingModelTest    : Boolean         = false,
    val modelTestGenWarning      : String?         = null,    // জেনারেটরের warning (যেমন প্রশ্ন কম থাকলে)
    val readingIndex  : Int              = 0,
    // ── FIX ("৮ নম্বর টপিকে ঢুকে প্রশ্ন দেখে Back করলে টপিক লিস্ট আবার প্রথম থেকে
    // দেখায়"): SubTopicListScreen()-এর LazyColumn নিজের ভেতরের rememberLazyListState()
    // ব্যবহার করত, কিন্তু CoreScreen-এর when(depth) ব্লকে টপিক-লিস্ট (depth 1) আর
    // প্রশ্ন-লিস্ট (depth 2) আলাদা branch — একটায় গেলে অন্যটার পুরো composable
    // dispose হয়ে যায়, তাই ফিরে এলে ওই internal scroll state হারিয়ে যেত (সবসময়
    // ০-তে রিসেট)। এখন scroll position ViewModel-এ (SubTopicListScreen-এর
    // onScrollIndexChanged থেকে) রাখা হচ্ছে, back করলে সেই ইনডেক্স দিয়েই
    // LazyListState তৈরি হয় (দেখো SubTopicListScreen-এর initialScrollIndex)। ──
    val subTopicScrollIndex : Int        = 0,
    // ── ফ্লোটিং "পরের প্রশ্ন" তীর বাটনের Y-পজিশন (স্ক্রিন-হাইটের ভগ্নাংশ হিসেবে,
    // 0f=একদম উপরে, 1f=একদম নিচে) — ইউজার ড্র্যাগ করে যেখানে রাখে সেটাই SharedPreferences-এ
    // persist হয়ে থাকে (দেখো QuizViewModel-এর init ব্লক + updateFloatingNavYFrac) ──
    val floatingNavYFrac : Float         = 0.55f,
    val bookmarkedIds : Set<String>      = emptySet(),
    val weakTopics    : List<WeakTopic>  = emptyList(),
    val contentLoaded : Boolean          = false,
    val highlightQuestionId : String?    = null,
    // ── Pull-to-refresh (সব ইউজার) + Admin "Force Full Resync" — দেখো
    // QuizViewModel.refreshCurrentMode()/forceFullResync()। isRefreshing PullToRefreshBox-এর
    // isRefreshing প্যারামিটারে যায় (আলাদা isLoading থেকে — isLoading প্রথমবার/স্ক্রিন-বদলের
    // full-screen স্পিনার দেখায়, isRefreshing শুধু pull-gesture-এর সময়কার ছোট ইন্ডিকেটর)।
    val isRefreshing   : Boolean         = false,
    val forceResyncMsg : String?         = null,   // Admin force-resync শেষ হলে সংক্ষিপ্ত ফিডব্যাক (Snackbar-এর মতো)
    // ── Admin: ইনলাইন ক্রম সাজানো (Subject/SubTopic list screen-এই ▲▼ বাটন) ──
    val isAdmin        : Boolean         = false,
    val isReorderMode  : Boolean         = false,   // ▲▼ বাটন দেখানো হবে কিনা (admin টগল করে)
    val isSavingOrder  : Boolean         = false,
    // ── UX ফিক্স ("Admin কন্ট্রোল সবসময় দেখা যাচ্ছে, জায়গা নষ্ট হচ্ছে"): প্রতিটা
    // QuestionCard-এ Subject/Topic move-row + এডিট-পিল রো এখন ডিফল্ট লুকানো থাকবে,
    // এই একটা গ্লোবাল টগল (per-card না) দিয়ে সবগুলো একসাথে দেখানো/লুকানো যাবে ──
    val isAdminControlsExpanded : Boolean = false,
    val orderSavedMsg  : String?         = null,
    // ── Pagination ──
    val currentPage    : Int             = 0,        // 0-based page index
    // ═══ QBank-only ফিল্টার — শুধু QBank মোডে ব্যবহার হয় ═══
    // ডিফল্ট পদবী(Designation)-ভিত্তিক — এখনকার Subject→SubTopic হায়ারার্কি অপরিবর্তিত।
    // প্রতিষ্ঠান(Institution)-ভিত্তিক হলে হায়ারার্কি উল্টে যায় (আগে প্রতিষ্ঠান, তার
    // আন্ডারে পদবী)। সাল(Year)-ভিত্তিক হলে flat প্রশ্ন-লিস্ট (subject/subTopic নির্বিশেষে)।
    val qbankFilterMode : QBankFilterMode = QBankFilterMode.DESIGNATION,
    // প্রতিষ্ঠান-মোড: depth0-এ প্রতিষ্ঠানের লিস্ট (প্রতিটার subTopics ফিল্ডে সেই
    // প্রতিষ্ঠানের আন্ডারে যত পদবী আছে সেটাই নেস্টেড থাকে — rebuildSubjects()-এর
    // মতোই একই প্যাটার্নে একবারেই বিল্ড হয়)। একটা প্রতিষ্ঠান বাছাই করলে
    // qbankSelectedInstitution সেট হয় ও ওই নেস্টেড লিস্টই qbankDesignationsUnderInstitution-এ যায়।
    val qbankInstitutions : List<SubjectEntry> = emptyList(),
    val qbankSelectedInstitution : String? = null,
    val qbankDesignationsUnderInstitution : List<SubTopicEntry> = emptyList(),
    // সাল-মোড: depth0-এ সালের লিস্ট, একটা সাল বাছাই করলে flat প্রশ্ন-লিস্ট (Room-first pagination)
    val qbankYears : List<SubjectEntry> = emptyList(),
    val qbankSelectedYear : String? = null,
    // পদ-মোড (Phase 6, নতুন schema — Posts/Institutions/Exam_Appearances reference-টেবিল
    // থেকে): depth0-এ পদের লিস্ট, একটা পদ বাছাই করলে ওই পদের আন্ডারে যত প্রতিষ্ঠান আছে তার
    // লিস্ট (qbankInstitutionsUnderPost), প্রতিষ্ঠান বাছাই করলে flat প্রশ্ন-লিস্ট —
    // appearance-linked questionId দিয়ে সরাসরি Room থেকে (দেখো SubTopicEntry.linkedQuestionIds)।
    val qbankPosts : List<SubjectEntry> = emptyList(),
    val qbankSelectedPost : String? = null,
    // পদবী কার্ড থেকে সরাসরি প্রশ্নপত্র খুললে (selectQBankPostDirect) qbankSelectedPost ইচ্ছা করেই
    // null থাকে (back-লজিকের জন্য) — তাই প্রশ্নপত্রের হেডারে পদবীর নাম দেখানোর জন্য এটা আলাদা রাখা ──
    val qbankDirectPost : String? = null,
    val qbankInstitutionsUnderPost : List<SubTopicEntry> = emptyList(),
    // ── Review System (Admin-only) — student-দের কাছে সম্পূর্ণ অদৃশ্য, isAdmin==true
    // ছাড়া toggleReviewMode()/markReviewed() কিছুই করে না। ──
    val isReviewMode          : Boolean = false,
    val reviewProgressSubjects: Map<String, com.hanif.smartstudy.data.remote.GasContentService.ReviewCount> = emptyMap(),
    val reviewProgressTopics  : Map<String, com.hanif.smartstudy.data.remote.GasContentService.ReviewCount> = emptyMap(),
    // QBank-only সার্চ — শুধু depth0-এর নাম-লিস্ট (Designation/Institution/Year)
    // ক্লায়েন্ট-সাইড ফিল্টার করে, প্রশ্নের কনটেন্টে সার্চ করে না
    val qbankSearchQuery : String = "",
    // ── App feature request ৪: এডমিন সাবজেক্ট/টপিক/পদবী/প্রতিষ্ঠানের ইমুজি বদলাতে
    // পারবে — key = "$refType:$id" (যেমন "subjects:QZ_S01"), দেখো
    // data/local/EmojiOverrideStore.kt। খালি থাকলে ডিফল্ট keyword-ম্যাচ আইকন দেখাবে। ──
    val emojiOverrides : Map<String, String> = emptyMap(),
    // ── App feature request ৩: QBank Post/Institution/Year লিস্টে Rename/Delete/Move
    // (Quiz-এর Subject/SubTopic-এর মতোই) — action চলাকালীন/শেষে এই মেসেজটা toast-এর
    // মতো দেখানো হয় (orderSavedMsg-এর প্যাটার্নেই, শুধু আলাদা ফিল্ড যাতে দুটো একসাথে
    // ওভাররাইট না করে)। ──
    val qbankAdminMsg : String? = null,
    // ── QBank sync অবস্থা (QBank স্ক্রিনের উপরে ছোট করে দেখানো হয়):
    // লোকাল sync হওয়া manifest version, সার্ভারের version (জানা থাকলে),
    // শেষ সফল sync-এর সময় (epoch ms, 0 = কখনো হয়নি), শেষ ব্যর্থতার
    // আসল কারণ, sync চলছে কিনা, আর বাটন চাপার পরের সফল/ব্যর্থ বার্তা ──
    val qbankSyncLocalVersion : Int     = 0,
    val qbankSyncServerVersion: Int?    = null,
    val qbankLastSyncAt       : Long    = 0L,
    val qbankSyncError        : String? = null,
    val qbankSyncing          : Boolean = false,
    val qbankSyncMsg          : String? = null
)

class QuizViewModel(app: Application) : AndroidViewModel(app) {

    companion object {
        // সঠিক উত্তরে XP — written এ একটু বেশি (বেশি effort লাগে)
        private const val XP_PER_CORRECT_MCQ     = 2
        private const val XP_PER_CORRECT_WRITTEN = 3
        const val PAGE_SIZE = 50   // প্রতি পৃষ্ঠায় প্রশ্নের সংখ্যা
        // ── NAV-FIX: QBank ট্যাবে ঢোকার manifest-যাচাই সর্বোচ্চ ১৫ মিনিটে একবার
        // (শেষ সফল যাচাই থেকে) — প্রতিবার ঢুকলে চেক নয় ──
        private const val QBANK_TAB_CHECK_MIN_GAP_MS = 15 * 60 * 1000L
    }


    private val repo    = ContentRepository(app)
    private val cache   = ContentCache(app)
    private val session = SessionManager(app)

    // ═══════════════════════════════════════════════════════════════════════
    //  Quiz "Set Own Subject" (SSC / HSC / একটা বিষয়)
    //  ইউজারের বাছাই করা audience শুধু QUIZ মোডে কার্যকর — QBank/Study অপরিবর্তিত।
    //  এক জায়গা থেকেই (এই দুটো ফাংশন) সব audience-ফিল্টারে ঢোকে, তাই subject-লিস্ট,
    //  টপিক-লিস্ট আর প্রশ্ন — সব একই বাছাই মেনে চলে।
    // ═══════════════════════════════════════════════════════════════════════
    // DataStore-এর snapshot async আপডেট হয়, তাই বাছাই বদলানোর সাথে সাথেই সঠিক মান পেতে
    // মেমরিতেও রাখা হয়
    @Volatile private var quizOwnAudienceMem: String? = null
    @Volatile private var quizOwnPickMem: String? = null
    private fun quizOwnAudience(mode: StudyMode = _state.value.mode): String {
        if (mode != StudyMode.QUIZ || !_state.value.ownScopeActive) return ""
        return quizOwnAudienceMem ?: session.getQuizOwnAudience().also { quizOwnAudienceMem = it }
    }
    private fun quizOwnPickKey(): String =
        quizOwnPickMem ?: session.getQuizOwnPick().also { quizOwnPickMem = it }

    /** নন-অ্যাডমিন ইউজারের জন্য audience-ফিল্টারে ব্যবহারের "effective" ইউজার (প্রোফাইল সেভ হয় না) */
    private fun User?.withQuizOwnAudience(mode: StudyMode = _state.value.mode): User? {
        val tag = quizOwnAudience(mode)
        if (this == null || tag.isBlank() || canSwitchClass()) return this
        return if (tag.equals("Job", ignoreCase = true)) copy(classLevel = "", userType = "Job")
        else copy(classLevel = tag, userType = "Student")
    }

    /** অ্যাডমিনের ক্ষেত্রে audience override — নিজের বাছাই থাকলে সেটা, নাহলে আগের মতো Admin-tag */
    private fun quizAdminTag(user: User?, mode: StudyMode = _state.value.mode): String {
        if (user?.canSwitchClass() != true) return ""
        val own = quizOwnAudience(mode)
        return if (own.isNotBlank()) own else session.getAdminAudienceTag()
    }

    /** "Set Own Subject" ড্রপডাউন থেকে বাছাই (null = রিসেট, সব বিষয়) */
    fun setOwnPick(key: String?) {
        val opt = com.hanif.smartstudy.util.QuizOwnPick.find(key)
        viewModelScope.launch {
            var audience = ""
            if (opt != null) {
                if (opt.audienceTag != null) {
                    audience = opt.audienceTag
                } else {
                    // বিষয়: শিটে নামে-মেলা Subject-গুলোর tag_id থেকে audience বের করো
                    // (ইউজারের নিজের group থাকলে সেটাই, নাহলে প্রথমটা)
                    try {
                        val tagsById = repo.getRoomTags().associateBy({ it.tagId }, { it.name })
                        val tagNames = repo.getRoomSubjectsRefBySheet("Quiz")
                            .filter { com.hanif.smartstudy.util.QuizOwnPick.matches(opt, it.name) }
                            .flatMap { it.tagId.orEmpty().split(',', ';', '|') }
                            .map { it.trim() }.filter { it.isNotBlank() }
                            .mapNotNull { tagsById[it]?.trim()?.takeIf { n -> n.isNotBlank() } }
                            .distinct()
                        val mine = com.hanif.smartstudy.util.AudienceFilter.audienceGroupOf(session.getCurrentUser())
                        audience = tagNames.firstOrNull { it.equals(mine, ignoreCase = true) } ?: tagNames.firstOrNull().orEmpty()
                    } catch (e: Exception) {
                        Log.w("QuizVM", "setOwnPick audience lookup failed: ${e.message}")
                    }
                }
            }
            quizOwnPickMem = key.orEmpty()
            quizOwnAudienceMem = audience
            session.setQuizOwnPick(key.orEmpty(), audience)
            // শুধু বাছাই সেভ — মূল Quiz-এর বিষয়-তালিকা বদলায় না। কার্ড ট্যাপ করলে openOwnPick()
            _state.update { it.copy(ownPick = key?.takeIf { k -> k.isNotBlank() }) }
        }
    }

    /** বাছা বিষয়ের কার্ডে ট্যাপ — শুধু সেই বিষয়/SSC/HSC-এর ডেটা খোলে */
    fun openOwnPick() {
        val opt = com.hanif.smartstudy.util.QuizOwnPick.find(_state.value.ownPick) ?: return
        viewModelScope.launch {
            _state.update { it.copy(ownScopeActive = true, isLoading = true, subjects = emptyList(), navPath = NavPath(), error = null) }
            try { rebuildSubjectsLazy(StudyMode.QUIZ) } catch (e: Exception) {
                Log.w("QuizVM", "openOwnPick rebuild failed: ${e.message}")
            }
            _state.update { it.copy(isLoading = false) }
            // একটা নির্দিষ্ট বিষয় আর ঠিক ১টা মিললে সরাসরি তার টপিক-লিস্টে ঢোকো
            val only = _state.value.subjects.singleOrNull()
            if (opt.audienceTag == null && only != null) navigateToSubjectLazy(only.name)
        }
    }

    /** "নিজের বিষয়" স্কোপ থেকে বেরিয়ে মূল Quiz-এর সব বিষয়ে ফেরো */
    private fun exitOwnScope() {
        timerJob?.cancel()
        _state.update { it.copy(ownScopeActive = false, navPath = NavPath(), subTopics = emptyList(),
            subjects = emptyList(), isLoading = true, isQuizActive = false, showResult = false, result = null, timerSec = 0) }
        viewModelScope.launch {
            try { rebuildSubjectsLazy(StudyMode.QUIZ) } catch (e: Exception) {
                Log.w("QuizVM", "exitOwnScope rebuild failed: ${e.message}")
            }
            _state.update { it.copy(isLoading = false) }
        }
    }
    private val historyCache = TestHistoryCache(app)
    private val localModelTestStore = LocalModelTestStore(app)
    private val qbankMtStore = com.hanif.smartstudy.data.local.QBankModelTestStore(app)
    private val derivedMcqStore = com.hanif.smartstudy.data.local.DerivedMcqStore(app)
    // ক্যাটাগরি → পুল (মেমরি ক্যাশ), যাতে প্রশ্ন সংখ্যা বদলালে আবার ডাউনলোড/স্ক্যান না লাগে
    private val qbmtPoolCache = HashMap<String, List<QuestionItem>>()
    private val emojiStore = com.hanif.smartstudy.data.local.EmojiOverrideStore(app)
    // QBank পদবী/প্রতিষ্ঠান/সাল সিরিয়াল (স্থায়ী) — দেখো util/QBankOrderStore
    init { com.hanif.smartstudy.util.QBankOrderStore.init(app) }

    // ── Admin "Move Question(s)" ডায়ালগের Subject-এর পাশে Expand বাটনে ট্যাপ করলে
    // ওই Subject-এর Topic লিস্ট Room থেকে লাইভ আনতে (নাম দিয়ে subjectId রিজলভ করে) ──
    /**
     * Move ডায়ালগের Subject লিস্ট — শুধুমাত্র বর্তমান মোডের (Quiz/QBank/Study) সব Subject, প্রশ্ন
     * থাকুক বা না থাকুক (আগে state.subjects ব্যবহার হতো, যেটা "অন্তত একটা প্রশ্ন আছে" + audience
     * ফিল্টারে ছাঁটা, তাই খালি/নতুন Subject-এ কিছু সরানো যেত না)। প্রতিটা মোডের Subject/Topic
     * আলাদা: subjects.sheet কলাম অনুযায়ী, আর Topic সবসময় তার Subject-এর অধীনে।
     */
    suspend fun adminSubjectsForMove(sheet: String): List<String> {
        // Reference টেবিল + প্রশ্নে থাকা সব Subject মিলিয়ে (কোনোটা বাদ পড়বে না)
        val ref = repo.getRoomSubjectsRefBySheet(sheet).map { it.name }
        val fromQuestions = try { repo.getRoomQuestionSubjects(sheet) } catch (_: Exception) { emptyList() }
        val seen = HashSet<String>()
        return (ref + fromQuestions).map { it.trim() }.filter { it.isNotBlank() }
            .filter { seen.add(it.replace(" ", "").lowercase()) }
            .sortedWith { a, b -> com.hanif.smartstudy.util.TopicOrdering.naturalCompare(a, b) }
    }

    suspend fun adminTopicsForSubject(sheet: String, subject: String): List<String> {
        val subjectId = repo.resolveSubjectId(sheet, subject)
        val ref = if (subjectId != null) repo.getRoomTopicsForSubject(subjectId).map { it.name } else emptyList()
        val fromQuestions = try { repo.getRoomQuestionSubTopics(sheet, subject) } catch (_: Exception) { emptyList() }
        val seen = HashSet<String>()
        return (ref + fromQuestions).map { it.trim() }.filter { it.isNotBlank() }
            .filter { seen.add(it.replace(" ", "").lowercase()) }
            .sortedWith { a, b -> com.hanif.smartstudy.util.TopicOrdering.naturalCompare(a, b) }
    }

    private val _state = MutableStateFlow(QuizUiState())
    /** বর্তমান মোড (MainScreen-এর lazy-init-এর জন্য)। */
    val mode: StudyMode get() = _state.value.mode
    val state: StateFlow<QuizUiState> = _state.asStateFlow()

    private val _pendingAchievement = MutableStateFlow<Achievement?>(null)
    val pendingAchievement: StateFlow<Achievement?> = _pendingAchievement.asStateFlow()

    private val _pendingStreak = MutableStateFlow(0)
    val pendingStreak: StateFlow<Int> = _pendingStreak.asStateFlow()

    // Sound + Vibration এর জন্য — true=সঠিক, false=ভুল, null=কোনো event নেই
    private val _feedbackEvent = MutableStateFlow<Boolean?>(null)
    val feedbackEvent: StateFlow<Boolean?> = _feedbackEvent.asStateFlow()
    fun clearFeedback() { _feedbackEvent.value = null }

    fun consumeAchievement() { _pendingAchievement.value = null }
    fun consumeStreak()      { _pendingStreak.value = 0 }

    private var timerJob: Job? = null
    // ── Re-entrancy guard (Fix 3, 2026-12-12): submitQuiz() On Submission-এর
    // জমানো উত্তর apply করার সময় answerMcq() → maybeAutoSubmitOnLastAnswer()
    // আবার submitQuiz() ডাকতে পারে — এই ফ্ল্যাগ থাকলে ভেতরের ডাকটা আটকায়,
    // নইলে হিস্ট্রি/XP ডাবল হতো। শুধু maybeAutoSubmitOnLastAnswer() পড়ে। ──
    private var submittingQuiz = false

    // ── NAV-FIX (টেস্ট টাইমার): আগে প্রতি সেকেন্ডে পুরো QuizUiState বদলাতো,
    // তাই CoreScreen/PaginatedTestScreen পুরো আবার আঁকা হতো। এখন টিক শুধু এই
    // আলাদা Flow-তে — ঘড়ির লেখাটাই শুধু আপডেট হয়, বাকি স্ক্রিন নয়।
    // state.timerSec এখন শুধু শুরু/শেষের স্ন্যাপশট (submit-এর elapsed হিসাবের জন্য)। ──
    private val _timerSecFlow = MutableStateFlow(0)
    val timerSecFlow: StateFlow<Int> = _timerSecFlow.asStateFlow()

    // ── NAV-FIX: লগইন-করা ইউজার একবার VM-এ শুনে রাখা — CoreScreen-এ প্রতিবার
    // ঢুকলে runBlocking getCurrentUser() আর চলে না (composition থেকে সরানো) ──
    private val _currentUser = MutableStateFlow<User?>(null)
    val currentUser: StateFlow<User?> = _currentUser.asStateFlow()

    // ── NAV-FIX (Study টপিক-স্ট্যাটাস): CoreScreen-এ প্রতিবার ঢুকলে প্রতিটা
    // টপিকের জন্য Room aggregate চলত। এখন VM-এ ক্যাশে — একই সাবজেক্ট+প্রগ্রেসে
    // আবার ঢুকলে Room-এ হাতই দেওয়া হয় না; প্রগ্রেস বদলালে কী বদলায় বলে আবার হিসাব হয় ──
    private val revisionStore by lazy { StudyRevisionStore(getApplication()) }
    private var topicStatusCacheKey: Any? = null
    private var topicStatusCache: Map<String, StudyTopicStatus> = emptyMap()

    // ── NAV-FIX (তালিকার সাজানো/ফিল্টার): SubjectListScreen-এর remember
    // composition ছাড়লেই মুছে যেত, তাই প্রতিবার ঢুকলে আবার ফিল্টার+সর্ট হতো।
    // এখন VM-এ ক্যাশে — ইনপুট একই থাকলে আগের বানানো লিস্টই ফেরত যায় ──
    private var displaySubjectsCacheKey: Any? = null
    private var displaySubjectsCache: List<SubjectEntry> = emptyList()
    private var categoryPapersCacheKey: Any? = null
    private var categoryPapersCache: List<Pair<SubjectEntry, SubTopicEntry>> = emptyList()

    // ── FIX (টাইমআউটে/পেজ বদলালে রেজাল্ট ফাঁকা + উত্তর হারিয়ে যাওয়া): প্রশ্ন ৫০টা করে পেজে
    // লোড হয় আর goToPage() প্রতিবার লিস্ট নতুন (Unanswered) প্রশ্ন দিয়ে বদলে দিত — ফলে আগের
    // পেজের উত্তর হারাত, answeredCount ০ হতো আর টাইমারও নতুন করে শুরু হতো। এখন উত্তরগুলো
    // answerStore-এ (sourceKey → উত্তর-দেওয়া প্রশ্ন) জমা থাকে, পেজ বদলালে আবার বসানো হয়,
    // আর submitQuiz() পুরো কুইজের (quizAllItems) ওপর হিসাব করে ──
    private val answerStore = LinkedHashMap<String, QuestionItem>()
    // ── এই সেশনে (এই টেস্টে) উত্তর দেওয়া প্রশ্নের id — পত্র আবার খুললে আগের
    // সঠিক উত্তর ভরা অবস্থায় থাকে, সেটা দেখে ব্যাক চাপলেই যেন submit না হয়ে
    // যায় (hasAnyAnswer শুধু এই সেশনের উত্তর গোনে)। নতুন টেস্টে startTimer-এ খালি হয়। ──
    private val sessionAnsweredIds = mutableSetOf<String>()
    private var quizAllItems: List<QuestionItem> = emptyList()
    private var keepPageProgress = false

    // ── Item 5 (মালিকের নির্দেশ 2026-12-12): সাবমিট না করে বেরিয়ে যাওয়া পত্রের
    // টেস্টের "এখন পর্যন্ত" হিস্ট্রি এন্ট্রির id — পরে সাবমিট হলে একই এন্ট্রি
    // আপডেট হয় (ডুপ্লিকেট এন্ট্রি হয় না)। ──
    private var unsubmittedPaperHistoryId: String? = null

    // ── Item 6 (মালিকের নির্দেশ 2026-12-12): চলমান টেস্টে শেষ অবস্থান — কোন
    // প্রশ্নে ছিল (global index), কোন পত্র/পেজের তা (key)। ট্যাব বদল/ফিরে এলে
    // স্ক্রিন আবার একই প্রশ্নে খোলে। ──
    private var savedTestPosKey: String? = null
    private var savedTestPosIdx: Int = 0

    /** Item 6 — বর্তমান অবস্থান জমা রাখো (প্রশ্ন-তালিকা বদলালে key মেলবে না)। */
    fun saveTestPosition(key: String, idx: Int) { savedTestPosKey = key; savedTestPosIdx = idx }

    /** Item 6 — জমানো অবস্থান ফেরত নাও; key না মিললে 0 (শুরু থেকে)। */
    fun restoreTestPosition(key: String): Int =
        if (key == savedTestPosKey) savedTestPosIdx else 0

    /** পত্রের প্রশ্ন চোখে দেখা হয়েছে বলে save — উত্তর না দিয়ে এগিয়ে গেলে
     *  পরের বার খুললে সেটা "skip" দলে (দেখিনির পরে, ভুলের আগে) আসবে। */
    fun markPaperSeen(qIds: List<String>) {
        if (qIds.isEmpty()) return
        com.hanif.smartstudy.util.QBankPaperProgressStore.markSeen(
            getApplication<Application>(), qIds)
    }

    /** Item 5 — পত্রের টেস্টের জন্য হিস্ট্রি টাইটেল (পদ + পত্রের নাম + বছর)।
     *  পত্রের নাম/বছর প্রশ্নের examName/year থেকে (QBank প্রশ্নে থাকে);
     *  পদ qbankSelectedPost/qbankDirectPost থেকে। ── */
    private fun paperTestLabel(): String {
        val post = (_state.value.qbankSelectedPost ?: _state.value.qbankDirectPost)?.takeIf { it.isNotBlank() && it != "পদ" }
        val first = _state.value.questions.firstOrNull() ?: quizAllItems.firstOrNull()
        val exam = first?.examName?.takeIf { it.isNotBlank() }
        val year = first?.year?.takeIf { it.isNotBlank() && (exam == null || !exam.contains(it)) }
        val parts = listOfNotNull(post, exam, year)
        return if (parts.isNotEmpty()) parts.joinToString(" • ") else "পত্রের টেস্ট"
    }

    // ── গতি ফিক্স (প্রশ্ন-লোড ধীর — 2026-12-11): goToPage()-এর প্রতিটা পেজ-বদলে
    // পুরো টপিক আবার Room থেকে পড়া + derived MCQ আবার পড়া/তৈরি + CDN
    // manifest/hash যাচাই (cacheNextTopicBatch — নেট ছোঁয়) + regex-merge +
    // পুরো sort আবার চলত — ৫০টা প্রশ্ন দেখাতে পুরো টপিকের ভারী পাইপলাইন।
    // এখন একই টপিকের raw (merge করা, flag/sort-এর আগের) লিস্ট একবার ক্যাশে
    // রাখা হয় — পেজ বদলে Room/নেট/derived আর ছোঁয়া হয় না, শুধু ক্যাশ থেকে
    // flag+sort করে পেজ কাটা হয় (ক্রম আগের মতোই, কারণ sort প্রতিবার নতুন
    // mastered-অবস্থা দিয়েই চলে)। টপিক/মোড/sheet/tag বদলালে key বদলে ক্যাশ
    // অকার্যকর হয়; টপিক আবার খুললে নতুন করে লোড হয়। ──
    private var pageTurnCacheKey: String? = null
    private var pageTurnCacheBase: List<QuestionItem> = emptyList()

    private fun pageTurnKey(sheet: String, topicKey: String, tag: String): String =
        "${_state.value.mode}|$sheet|$topicKey|$tag"

    /** flag-mapping এক জায়গায় — isStudyDone() প্রতিটা প্রশ্নে prefs থেকে পুরো
     *  study_done_ids set পড়ত; এখন set একবারই পড়ে একই ফলাফল দেয় ── */
    private fun withTopicFlags(items: List<QuestionItem>, bookmarks: Set<String>): List<QuestionItem> {
        val studyDoneSet = prefs.getStringSet("study_done_ids", emptySet()) ?: emptySet()
        return items.map { q ->
            q.copy(
                isBookmarked = bookmarks.contains(q.id),
                isWeakTopic = isWeak(q.subTopic),
                isStudyDone = q.id.isNotBlank() && studyDoneSet.contains(q.id)
            )
        }
    }

    private fun snapshotAnswers() {
        _state.value.questions.forEach { q ->
            if (q.answerState !is AnswerState.Unanswered && q.answerState !is AnswerState.Skipped) {
                answerStore[q.sourceKey()] = q
            }
        }
    }
    private var loadJob: Job? = null   // cancellable load job

    // ── FIX: টপিক পরিবর্তনের রেস-কন্ডিশন বাগ — আগে দ্রুত একের পর এক টপিক পাল্টালে
    // ধীরগতির আগের টপিকের রেসপন্স পরে এসে নতুন টপিকের প্রশ্ন ওভাররাইট করে ফেলতো।
    // এখন (ক) আগের টপিক-লোড job সবসময় cancel করা হয়, এবং (খ) প্রতিটা রিকোয়েস্টের
    // নিজস্ব token থাকে — রেসপন্স ফিরলে token না মিললে (মানে ততক্ষণে অন্য টপিকে
    // চলে যাওয়া হয়েছে) সেই stale রেসপন্স চুপচাপ ফেলে দেওয়া হয়, state আপডেট হয় না। ──
    private var subTopicLoadJob: Job? = null
    private var subTopicLoadToken: Long = 0L
    // ── FIX ("QBank প্রতিষ্ঠান/পদের ভিতর ঢুকলে ২-৩ সেকেন্ড 'কোনো প্রশ্ন নেই' দেখায়,
    // তারপর নিজে থেকেই ঠিক হয়ে যায়") — নিচে selectQBankYear()-এ ব্যবহার হয় ──
    private var qbankYearLoadToken: Long = 0L
    // ── FIX (QBank সংখ্যা পুরনো থাকা): ট্যাবে ঢোকার manifest-যাচাই একবারে
    // একটাই চলবে — বারবার ট্যাব বদলালে আগেরটা শেষ না হওয়া পর্যন্ত নতুন নয় ──
    private var qbankTabSyncJob: Job? = null
    private val prefs = app.getSharedPreferences("quiz_prefs", android.content.Context.MODE_PRIVATE)

    init {
        // ── ফ্লোটিং "পরের প্রশ্ন" বাটনের আগের সেভ করা Y-পজিশন লোড করা (থাকলে) ──
        val savedYFrac = prefs.getFloat("floating_nav_y_frac", -1f)
        if (savedYFrac >= 0f) {
            _state.update { it.copy(floatingNavYFrac = savedYFrac) }
        }
        // ── Display Mode সেটিং (Admin Settings) — DataStore থেকে লাইভ শোনা ──
        // ডিফল্ট scroll/immediate = এখনকার আচরণ, তাই সেটিং না বদলালে কিছুই বদলায় না।
        viewModelScope.launch {
            session.questionPresentationModeFlow().collect { mode ->
                _state.update { it.copy(questionPresentationMode = mode) }
            }
        }
        viewModelScope.launch {
            session.answerFeedbackFlow().collect { fb ->
                _state.update { it.copy(answerFeedback = fb) }
            }
        }
        viewModelScope.launch {
            session.currentUserFlow().collect { _currentUser.value = it }
        }
    }

    /** ফ্লোটিং তীর বাটন ড্র্যাগ শেষে (drag-end) কল হয় — প্রতি পিক্সেলে না, তাই বারবার disk-write হয় না। */
    fun updateFloatingNavYFrac(frac: Float) {
        val clamped = frac.coerceIn(0.05f, 0.9f)
        _state.update { it.copy(floatingNavYFrac = clamped) }
        prefs.edit().putFloat("floating_nav_y_frac", clamped).apply()
    }

    /**
     * প্রশ্ন দেখানোর ধরন বদলানো — "paginated" (একবারে একটা প্রশ্ন) / "scroll"
     * (সব প্রশ্ন স্ক্রলে)। পত্র/টেস্ট পেজের ☰ মেনু থেকেই বদলানো যায় (মালিকের
     * নির্দেশ 2026-12-17: মূল মেনু নয়, এই পেজের মেনুতে); আগে শুধু মূল মেনুর
     * Admin Settings-এ ছিল বলে পত্র খুলে বদলানো যেত না। DataStore-এ সেভ হয়,
     * state সাথে সাথে আপডেট হয় যাতে চলমান টেস্টেই ধরন বদলে যায়।
     */
    fun setQuestionPresentationMode(mode: String) {
        val m = if (mode == "paginated") "paginated" else "scroll"
        _state.update { it.copy(questionPresentationMode = m) }
        viewModelScope.launch { session.setQuestionPresentationMode(m) }
    }

    /** Admin-only — Subject/Topic move-row + এডিট-পিল রো সব কার্ডে একসাথে দেখানো/লুকানো টগল */
    fun toggleAdminControlsExpanded() {
        _state.update { it.copy(isAdminControlsExpanded = !it.isAdminControlsExpanded) }
    }

    // init এ কিছু করি না — setMode() call আসার জন্য অপেক্ষা
    // MainScreen থেকে LaunchedEffect(Unit) { vm.setMode(...) } call হবে

    // ── setMode: সব কিছুর শুরু ──
    fun setMode(newMode: StudyMode) {
        Log.d("QuizVM", "setMode($newMode) called, current=${_state.value.mode}")
        // ── একই মোডে আবার ঢুকলে (ট্যাব বদলে ফিরে আসা/deep-link) তালিকা মুছে
        // "০টি/নেই" দেখানো হবে না — ক্যাশের তালিকাই সাথে সাথে থাকে, পেছনে রিফ্রেশ হয় ──
        if (newMode == _state.value.mode &&
            (_state.value.subjects.isNotEmpty() || _state.value.qbankPosts.isNotEmpty())) {
            _state.update { it.copy(isLoading = false) }
            loadJob?.cancel()
            loadJob = viewModelScope.launch {
                rebuildSubjectsLazy(newMode)
                if (newMode == StudyMode.QBANK) {
                    // ── PERF (তালিকা দুইবার বানানো, 2026-12-11): অ্যাপ-শুরুতে MainScreen
                    // আগেই setMode(QBANK) চালিয়ে তালিকা বানিয়ে রাখে; ট্যাবে ফিরে এলে
                    // তালিকা ইতিমধ্যেই state-এ আছে — আবার বানানো নয়, শুধু পেছনে
                    // manifest যাচাই (নতুন publish থাকলেই আবার বানানো হবে)। ──
                    if (_state.value.qbankPosts.isNotEmpty()) launchQBankSyncCheck { buildQBankPosts() }
                    else rebuildQBankPosts()
                }
            }
            return
        }

        // আগের load cancel করো
        loadJob?.cancel()

        _state.update {
            it.copy(
                mode         = newMode,
                ownScopeActive = false,
                navPath      = NavPath(),
                isQuizActive = false,
                result       = null,
                showResult   = false,
                isMockZone   = false,
                timerSec     = 0,
                subjects     = emptyList(),
                subTopics    = emptyList(),
                isLoading    = true,
                error        = null,
                // ── অন্য মোডে গেলে/অন্য মোড থেকে QBank-এ এলে ফিল্টার-সিলেকশন রিসেট ──
                qbankFilterMode = QBankFilterMode.DESIGNATION,
                qbankInstitutions = emptyList(),
                qbankSelectedInstitution = null,
                qbankDesignationsUnderInstitution = emptyList(),
                qbankYears = emptyList(),
                qbankSelectedYear = null,
                qbankPosts = emptyList(),
                qbankSelectedPost = null,
                qbankInstitutionsUnderPost = emptyList(),
                qbankSearchQuery = "",
                // ── মোড বদলালে টপিক-টেস্ট জোনও বন্ধ (অন্য ট্যাবের VM আলাদা, তবুও নিরাপদে) ──
                isQBankTopicTestZone = false,
                activeQBankTopicTest = null
            )
        }

        loadJob = viewModelScope.launch {
            val bookmarks  = prefs.getStringSet("bookmarks", emptySet()) ?: emptySet()
            val weakTopics = loadWeakTopics()
            val isAdmin    = session.getCurrentUser()?.isAdmin() == true
            // ── App feature request ৪: এডমিন ইমুজি-ওভাররাইড লোকাল স্টোর থেকে লোড ──
            val emojiOverrides = emojiStore.getAll()
            _state.update { it.copy(bookmarkedIds = bookmarks, weakTopics = weakTopics, isAdmin = isAdmin, emojiOverrides = emojiOverrides,
                ownPick = quizOwnPickKey().takeIf { k -> k.isNotBlank() }) }

            // ── Phase 6 লেজি-লোডিং ফিক্স (db-migration-v2) ────────────────────
            // আগে এখানে repo.getContent() দিয়ে পুরো ~১৪,০০০ row Quiz+QBank+Study
            // একসাথে টেনে তারপর subject বের করা হতো — Subject লিস্ট দেখানোর আগেই
            // পুরো fetch শেষ হওয়া লাগতো (৩০/৯০ সেকেন্ড টাইমআউট)। এখন Subject লিস্ট
            // সরাসরি Room-এর reference-টেবিল (Subjects, GAS getReferenceData দিয়ে
            // populate) থেকে আসে — ছোট, দ্রুত, প্রশ্ন ডাউনলোড করা লাগে না। Topic লিস্ট
            // ও প্রশ্ন — নিচে navigateToSubjectLazy()/navigateToSubTopicLazy() দেখো।
            rebuildSubjectsLazy(newMode)
            // ── FIX: "পদবী" (Designation/Post) মোড এখন QBank-এর ডিফল্ট QBank-filter,
            // আর এটা এখন Exam_Appearances-ভিত্তিক নতুন সিস্টেম (rebuildQBankPosts) দিয়ে
            // চলে (subject/subTopic টেক্সট-কলাম-নির্ভর পুরনো ভাঙা সিস্টেম না) — তাই QBank
            // মোডে ঢোকার সাথে সাথেই এটাও প্রি-লোড করে রাখা, নাহলে প্রথমবার "পদবী" চিপ
            // দেখানোর সময় তালিকা খালি থাকতো যতক্ষণ না ইউজার চিপে আলাদাভাবে ট্যাপ করতো ──
            if (newMode == StudyMode.QBANK) { refreshQBankSyncStatus(); rebuildQBankPosts() }
            _state.update { it.copy(isLoading = false) }
        }
    }

    /** NAV-FIX: মোড নিশ্চিত করো — ইতিমধ্যে সেই মোডে থাকলে কিছুই নয়
     *  (setMode-এর মতো আবার লোড নয়); না থাকলে setMode() দিয়ে বদলাও।
     *  Study ভিডিও ট্যাবে ঢুকলে আর setMode(STUDY) চলে না — শুধু যেই
     *  জায়গায় সত্যিই Study সাবজেক্ট লাগে (deep-link/focus/typing)
     *  সেখান থেকেই এটা ডাকা হয়। */
    fun ensureMode(mode: StudyMode) {
        if (_state.value.mode != mode) setMode(mode)
    }

    /** Repository-তে সংরক্ষিত QBank sync অবস্থা UI state-এ তোলা */
    fun refreshQBankSyncStatus() {
        val s = repo.qbankSyncStatus()
        _state.update {
            it.copy(
                qbankSyncLocalVersion  = s.localVersion,
                qbankSyncServerVersion = s.serverVersion,
                qbankLastSyncAt        = s.lastSyncAt,
                qbankSyncError         = s.lastError
            )
        }
    }

    /**
     * ── FIX (QBank সংখ্যা পুরনো থাকা): bottom tab-এ QBank-এ ঢুকলেই
     * MainScreen থেকে ডাকা হয়। আগে setMode() শুধু cold-open-এ একবার
     * চলত — ট্যাব বদলে QBank-এ ফিরলে কোনো sync/rebuild-ই হতো না, তাই
     * নতুন publish-এর পরেও পুরনো সংখ্যাই থেকে যেত। এখন প্রতিবার ঢুকলে
     * manifest version যাচাই হয়; সংরক্ষিতের চেয়ে বড় হলেই appearances+
     * reference sync (১০-মিনিট gate উপেক্ষা) হয়ে তালিকা rebuild হয়।
     * version একই হলে শুধু ছোট manifest যাচাই — ভারী ফাইল নামে না।
     * manifest ব্যর্থ হলে পুরনোকে টাটকা ধরা হয় না, পরের ঢোকায় retry। ──
     */
    fun onQBankTabEntered() {
        if (_state.value.mode != StudyMode.QBANK) return
        refreshQBankSyncStatus()
        // ── NAV-FIX: প্রতিবার ঢুকলে manifest যাচাই নয় — শেষ সফল যাচাই থেকে
        // ১৫ মিনিটের মধ্যে আবার ঢুকলে চেক বাদ; ব্যর্থ হলে টাটকা ধরা হয় না,
        // পরের ঢোকায় আবার retry হবে। চেক নীরবে ব্যাকগ্রাউন্ডে চলে — qbankSyncing
        // টগল নয়, তালিকা নতুন ডেটা এলে নিজেই আপডেট হয়। ──
        if (System.currentTimeMillis() - prefs.getLong("qbank_tab_check_ok_ms", 0L) < QBANK_TAB_CHECK_MIN_GAP_MS) return
        if (qbankTabSyncJob?.isActive == true) return
        qbankTabSyncJob = viewModelScope.launch {
            try {
                if (repo.syncQBankIfManifestNewer()) {
                    rebuildCurrentTopLevelList()
                }
                // manifest যাচাই সফল (নতুন ডেটা এসেছে বা আগেই টাটকা) —
                // lastError না থাকলেই সফল ধরা হয় (ব্যর্থতায় recordSyncError বসে)
                if (repo.qbankSyncStatus().lastError == null) {
                    prefs.edit().putLong("qbank_tab_check_ok_ms", System.currentTimeMillis()).apply()
                }
            } catch (e: Exception) {
                Log.w("QuizVM", "onQBankTabEntered sync failed: ${e.message}")
            }
        }
    }

    /**
     * ── "এখনই sync করো" বাটন: version মিললেও জোর করে
     * manifest+reference+exam-appearances পুরোটা sync করে, চলাকালীন
     * অবস্থা ও শেষে সফল/ব্যর্থ (কারণসহ) QBank স্ক্রিনেই দেখায়। ──
     */
    fun forceQBankSync() {
        if (_state.value.mode != StudyMode.QBANK) return
        if (_state.value.qbankSyncing) return
        qbankTabSyncJob = viewModelScope.launch {
            _state.update { it.copy(qbankSyncing = true, qbankSyncMsg = "sync হচ্ছে…") }
            var ok = false
            try {
                ok = repo.syncQBankIfManifestNewer(force = true)
                // আংশিক ডেটা এলেও তালিকা টাটকা করে দেখাও
                rebuildCurrentTopLevelList()
            } catch (e: Exception) {
                Log.w("QuizVM", "forceQBankSync failed: ${e.message}")
            } finally {
                _state.update { it.copy(qbankSyncing = false) }
                refreshQBankSyncStatus()
                val s = repo.qbankSyncStatus()
                _state.update {
                    it.copy(qbankSyncMsg = if (ok)
                        "✅ sync সফল — version ${s.localVersion}"
                    else
                        "❌ sync ব্যর্থ${s.lastError?.let { e -> ": $e" } ?: ""}")
                }
            }
        }
    }

    /**
     * ── Pull-to-refresh (সব ইউজার): Subject/QBank লিস্ট স্ক্রিনে টেনে-নামালে কল হয়।
     * শুধু reference টেবিল (subjects/topics/tags/posts/institutions + QBank হলে
     * exam_appearances) টাটকা করে — cache-gate (REF_SYNC_MIN_GAP_MS) উপেক্ষা করে
     * (force=true), কিন্তু আসল প্রশ্নের কনটেন্ট (Room `questions` টেবিল) স্পর্শ করে
     * না বলে হালকা/দ্রুত। forceFullResync()-এর মতো ভারী না, তাই Admin-Student
     * উভয়ের জন্যই নিরাপদ। বর্তমানে যেই টপ-লেভেল লিস্ট (Subject/পদবী/প্রতিষ্ঠান/সাল)
     * দেখানো হচ্ছে সেটাই আবার বিল্ড হয়। ──
     */
    fun refreshCurrentMode() {
        if (_state.value.isRefreshing) return
        viewModelScope.launch {
            _state.update { it.copy(isRefreshing = true) }
            repo.syncReferenceData(force = true)
            // ── QBank ইনডেক্স+শার্ড (ধাপ ১): ইনডেক্স থাকলে শুধু বদলানো শার্ড,
            // না থাকলে আগের মতো বাল্ক। ──
            if (_state.value.mode == StudyMode.QBANK) repo.syncQBankAppearances()
            rebuildCurrentTopLevelList()
            _state.update { it.copy(isRefreshing = false) }
        }
    }

    /**
     * ── Admin-only "🔄 Force Full Resync": Cache clear করে CDN থেকে সবকিছু টাটকা
     * টেনে আনার বাটন — স্কিমা-মাইগ্রেশনের পর পুরনো ক্যাশড প্রশ্ন-কনটেন্ট (যেমন নতুন
     * যোগ হওয়া groupHeading ফিল্ড) রিফ্রেশ হচ্ছে কিনা যাচাই করার জন্য দরকার হয়
     * (দেখো ContentRepository.forceFullResync()-এর কমেন্ট)। ভারী/ধীর — শুধু Admin।
     */
    fun forceFullResync() {
        if (!_state.value.isAdmin) return
        if (_state.value.isRefreshing) return
        viewModelScope.launch {
            _state.update { it.copy(isRefreshing = true, forceResyncMsg = null) }
            val ok = repo.forceFullResync()
            rebuildCurrentTopLevelList()
            _state.update {
                it.copy(
                    isRefreshing = false,
                    forceResyncMsg = if (ok) "✅ ক্যাশ মুছে CDN থেকে টাটকা ডেটা আনা হয়েছে"
                                     else "❌ রিফ্রেশ ব্যর্থ হয়েছে — ইন্টারনেট চেক করো"
                )
            }
        }
    }

    /** forceResyncMsg ব্যানার/Snackbar কয়েক সেকেন্ড পর বা ইউজার dismiss করলে মুছে ফেলার জন্য */
    fun clearForceResyncMsg() {
        _state.update { it.copy(forceResyncMsg = null) }
    }

    /** refreshCurrentMode()/forceFullResync() দুটোতেই একই "বর্তমান টপ-লেভেল লিস্ট
     *  আবার বিল্ড করো" লজিক লাগে — এখানে একবারই লেখা, ডুপ্লিকেট এড়াতে। */
    private suspend fun rebuildCurrentTopLevelList() {
        when (_state.value.mode) {
            StudyMode.QUIZ, StudyMode.STUDY -> rebuildSubjectsLazy(_state.value.mode)
            StudyMode.QBANK -> when (_state.value.qbankFilterMode) {
                QBankFilterMode.DESIGNATION, QBankFilterMode.POST -> rebuildQBankPosts()
                QBankFilterMode.INSTITUTION -> rebuildQBankInstitutions()
                QBankFilterMode.YEAR        -> rebuildQBankYears(AppContent())
            }
        }
    }

    /**
     * Phase 6 — Subject লিস্ট Room-এর reference-টেবিল (Subjects, GAS getReferenceData
     * দিয়ে populate) থেকে সরাসরি লোড করে — কোনো প্রশ্ন ডাউনলোড করা লাগে না, তাই
     * তাৎক্ষণিক। পুরনো rebuildSubjects(content, mode) (পুরো sheet স্ক্যান করে) এখনো
     * আছে (search/model-test-generation ইত্যাদির জন্য), শুধু এখানে আর ব্যবহার হয় না।
     */
    private suspend fun rebuildSubjectsLazy(mode: StudyMode) {
        val sheet = when (mode) {
            StudyMode.QUIZ  -> "Quiz"
            StudyMode.QBANK -> "QBank"
            StudyMode.STUDY -> "Study"
        }

        // ── FIX ("সাবজেক্ট/টপিক ঠিকমতো দেখালেও প্রশ্ন দেখাচ্ছে না" মূল সমস্যা):
        // Subjects রেফারেন্স-টেবিলের "tag_id" কলাম (SubjectEntity.tagId) আর
        // AudienceFilter.subjectVisibleForUser() — দুটোই আগে থেকেই কোডে ছিল, কিন্তু
        // এখানে কখনো ব্যবহারই হতো না! ফলে সব সাবজেক্ট/টপিক সব ইউজারকে দেখানো হতো
        // (audience-নিরপেক্ষ), আর তারপর টপিক খুলে আসল প্রশ্ন আনার সময় সেটা সঠিকভাবে
        // audience অনুযায়ী ফিল্টার হতো — এই দুই ধাপের অসামঞ্জস্যেই "সাবজেক্ট/টপিক
        // দেখাচ্ছে, প্রশ্ন দেখাচ্ছে না" বিভ্রান্তি তৈরি হতো। এখন বর্তমান ইউজারের
        // audience-এর সাথে না মেলা tag_id-ওয়ালা সাবজেক্ট শুরুতেই বাদ পড়বে (এবং তার
        // আন্ডারের টপিকও, যেহেতু সাবজেক্টই "মাদার")। tag_id ফাঁকা থাকা সাবজেক্ট
        // (পুরনো/আনরেস্ট্রিক্টেড) সবার জন্যই দেখাবে, ব্যাকওয়ার্ড-কম্প্যাটিবল। ──
        val user     = session.getCurrentUser().withQuizOwnAudience(mode)
        val adminTag = quizAdminTag(user, mode)
        // ── Set Own Subject: একটা নির্দিষ্ট বিষয় বাছা থাকলে (SSC/HSC না) শুধু নামে-মেলা Subject ──
        val ownSubjectOpt = if (mode == StudyMode.QUIZ && _state.value.ownScopeActive)
            com.hanif.smartstudy.util.QuizOwnPick.find(quizOwnPickKey())?.takeIf { it.audienceTag == null } else null
        val tagsById = repo.getRoomTags().associateBy({ it.tagId }, { it.name })
        // ── FIX ("যেই সাবজেক্ট ফাঁকা সেটা দেখানোর দরকার কী?"): এই sheet-এ অন্তত একটা
        // topic-এ সত্যিই প্রশ্ন আছে এমন subjectId গুলোর সেট — দেখো ContentRepository.
        // getRoomSubjectIdsWithContent()/ReferenceDao-এর নোট। এটা দিয়েই খালি সাবজেক্ট
        // (যেমন "English Grammar" যেটার Quiz sheet-এ আসলে কোনো প্রশ্নই নেই, শুধু
        // QBank-এ আছে) Quiz-এর লিস্ট থেকে বাদ পড়বে — subject.sheet ট্যাগ যাই থাকুক না
        // কেন, ব্যাকএন্ড ডেটার সেই অসামঞ্জস্য এখানেই এখন client-সাইডে ঢেকে দেওয়া হলো। ──
        val subjectIdsWithContent = repo.getRoomSubjectIdsWithContent(sheet)

        fun toSubjects(rows: List<com.hanif.smartstudy.data.local.SubjectEntity>) =
            rows
                .filter { s ->
                    com.hanif.smartstudy.util.AudienceFilter.subjectVisibleForUser(s.tagId, tagsById, user, adminTag)
                        && subjectIdsWithContent.contains(s.subjectId)
                        && (ownSubjectOpt == null || com.hanif.smartstudy.util.QuizOwnPick.matches(ownSubjectOpt, s.name))
                }
                .map { s ->
                    // totalQ/doneQ এখানে ইচ্ছাকৃতভাবে ০ — গণনা করতে হলে প্রশ্ন ডাউনলোড
                    // করা লাগতো, যেটা ঠিক যেই সমস্যা এড়াতে চাইছি সেটাই আবার তৈরি করত।
                    SubjectEntry(name = s.name, totalQ = 0, doneQ = 0, subTopics = emptyList(), subjectId = s.subjectId)
                }.sortedBy { it.name }

        // ⚠️ BUG FIX ("subject list ashte onek slow"): আগে এখানে repo.syncReferenceData()
        // কে সবসময় await করা হতো, তারপরই Room থেকে subjects পড়ে দেখানো হতো — মানে
        // Subject list দেখা যাওয়ার আগেই প্রতিবার একটা GAS নেটওয়ার্ক রাউন্ড-ট্রিপ শেষ
        // হওয়া লাগতো (Apps Script cold-start সহ কয়েক সেকেন্ড)। এখন Room-এ যা আগে থেকেই
        // আছে সেটা প্রথমে সাথে সাথে দেখানো হয় (instant, ননব্লকিং), তারপর ব্যাকগ্রাউন্ডে
        // syncReferenceData() (নিজের ১০-মিনিট cache-gate সহ) চলে ও নতুন ডেটা এলে আবার
        // আপডেট করে — প্রথমবার/Room খালি থাকলে এখনো ব্লকিং fetch হবে (কিছু দেখানোর
        // মতো ডেটাই নেই বলে), কিন্তু বারবার ভিজিটে আর অপেক্ষা করা লাগবে না।
        val cachedRows = repo.getRoomSubjectsRefBySheet(sheet)
        if (cachedRows.isNotEmpty()) {
            val cachedSubjects = toSubjects(cachedRows)
            Log.d("QuizVM", "rebuildSubjectsLazy mode=$mode subjects=${cachedSubjects.size} (from Room cache, instant)")
            _state.update { it.copy(subjects = cachedSubjects, contentLoaded = true, error = null) }
            // ব্যাকগ্রাউন্ডে ফ্রেশ করো — cache-gate-এর কারণে বেশিরভাগ সময় এটা নেটওয়ার্ক
            // কলই করবে না, gap পার হয়ে গেলে চুপচাপ রিফ্রেশ করবে
            viewModelScope.launch {
                if (repo.syncReferenceData()) {
                    val freshRows = repo.getRoomSubjectsRefBySheet(sheet)
                    if (freshRows.isNotEmpty()) {
                        val freshSubjects = toSubjects(freshRows)
                        // ── FIX ("cache theke dekhay, tarpor abar online theke dekhay" —
                        // flicker): আগে ব্যাকগ্রাউন্ড sync শেষ হলে ডেটা একই হলেও সবসময়
                        // state.update কল হতো, ফলে UI recompose করত আর মনে হতো "আবার
                        // দেখাচ্ছে/লাফাচ্ছে" — যদিও আসলে কিছুই বদলায়নি। এখন cache আর
                        // fresh ডেটা হুবহু এক হলে (বেশিরভাগ সময়েই তাই, cache-gate এর
                        // কারণে) কোনো update-ই হয় না — শুধু সত্যিকার পরিবর্তন থাকলেই
                        // (নতুন প্রশ্ন/সাবজেক্ট যোগ/মুছে যাওয়া) UI নতুন করে আঁকে। ──
                        if (freshSubjects != cachedSubjects) {
                            _state.update { it.copy(subjects = freshSubjects) }
                        }
                    }
                }
            }
            return
        }

        // Room-এ এখনো কিছু নেই (প্রথমবার/ফ্রেশ ইনস্টল) — এবারই একমাত্র সময় যখন
        // Subject list দেখানোর আগে সত্যিই GAS fetch শেষ হওয়া লাগবে
        repo.syncReferenceData()   // idempotent — ব্যর্থ হলে Room-এর পুরনো/খালি ডেটাই থাকবে
        val subjects = toSubjects(repo.getRoomSubjectsRefBySheet(sheet))
        Log.d("QuizVM", "rebuildSubjectsLazy mode=$mode subjects=${subjects.size} (first load)")
        _state.update {
            it.copy(subjects = subjects, contentLoaded = true, error = if (subjects.isEmpty()) "কোনো Subject পাওয়া যায়নি" else null)
        }
        // ⚠️ FIX: আগে এখানে "if (isAdmin) loadReviewProgress()" ছিল — প্রতিবার Subject
        // লিস্ট লোড হওয়ার সময় এটা GAS-এ getReviewProgress কল করতো, যেটা পুরো sheet
        // স্ক্যান করে (ঠিক যেই ভারী-fetch সমস্যা এড়াতে চেয়েছিলাম, সেটাই আবার তৈরি করছিল,
        // Review Mode ব্যবহার না করলেও!)। এখন loadReviewProgress() শুধু toggleReviewMode()
        // থেকেই চলে — যখন Admin সত্যিই Review Mode অন করে, তখনই একবার।
    }

    /**
     * Phase 6 — Subject-এ ঢুকলে Topic লিস্ট Room-এর reference-টেবিল (Topics) থেকে
     * সরাসরি (fast, প্রশ্ন ডাউনলোড ছাড়াই)। subjectId রিজলভ হয় ইতিমধ্যে-লোড হওয়া
     * state.subjects থেকে (নাম মিলিয়ে) — SubjectListScreen-এর onSubject callback
     * এখনো নাম-ভিত্তিক (String) বলে callback-signature বদলাতে হয়নি।
     */
    fun navigateToSubjectLazy(subjectName: String) {
        _state.update { it.copy(navPath = NavPath(subjectName), subTopics = emptyList(), isLoading = true) }
        val subjectId = _state.value.subjects.find { it.name == subjectName }?.subjectId.orEmpty()
        if (subjectId.isBlank()) {
            _state.update { it.copy(isLoading = false, error = "এই Subject-এর ID পাওয়া যায়নি — Admin App-এ Reference ঠিক আছে কিনা দেখো") }
            return
        }
        val mode = _state.value.mode
        viewModelScope.launch {
            var topicRows = repo.getRoomTopicsForSubject(subjectId)
            // ── ফিক্স ("অ্যাপ খুলে প্রথমবার কোনো সাবজেক্টে ঢুকলে টপিক ফাঁকা দেখায়,
            // Back করে আবার ঢুকলে ঠিক আসে"): Subject list দ্রুত দেখানোর জন্য Room
            // cache থেকে instant দেখানো হয়, আর সাথে সাথেই ব্যাকগ্রাউন্ডে
            // syncReferenceData() চলে সাবজেক্ট+টপিক দুটোই রিফ্রেশ করতে। এই
            // ব্যাকগ্রাউন্ড sync তখনো শেষ না হয়ে থাকলে এবং Room-এ এই subjectId-এর
            // জন্য টপিক row এখনো না থাকলে (স্টেল/আংশিক পুরনো cache),
            // getRoomTopicsForSubject() খালি লিস্ট ফেরত দিত এবং সেটাই সরাসরি
            // দেখানো হতো — পরে ফিরে গিয়ে আবার ঢুকলে ততক্ষণে ব্যাকগ্রাউন্ড sync
            // শেষ হয়ে ঠিক দেখাত। এখন প্রথমবার খালি পেলে হাল না ছেড়ে একবার
            // syncReferenceData() (নিজের cache-gate সহ, বারবার কল করলেও অপ্রয়োজনীয়
            // নেটওয়ার্ক হিট হয় না) চালিয়ে আবার চেষ্টা করা হয় — সত্যিই টপিক-শূন্য
            // সাবজেক্ট হলে (আসল ০) এটাও খালিই থাকবে, কোনো ক্ষতি নেই। ──
            if (topicRows.isEmpty()) {
                Log.d("QuizVM", "navigateToSubjectLazy: $subjectId — প্রথম কোয়েরিতে টপিক খালি, syncReferenceData() দিয়ে retry")
                repo.syncReferenceData()
                topicRows = repo.getRoomTopicsForSubject(subjectId)
            }
            // ── FIX ("progress bar একবার দেখায়, পরে দেখায় না"): আগে এখানে doneQ
            // হার্ডকোড ০ ছিল (কমেন্টে লেখা ছিল "গণনা করতে হলে প্রশ্ন ডাউনলোড করা
            // লাগতো" — কিন্তু এখন লাগে না, কারণ correct/attempted count আলাদা
            // Room টেবিলে (QuestionProgressEntity) topicId সহ আগে থেকেই সেভ করা
            // থাকে, দেখো ContentRepository.recordQuestionAnswer())। এক Room
            // aggregate query দিয়েই সব টপিকের accuracy % (সঠিক/মোট, attempted %
            // না) এক লাফে বের হয়ে যায় — প্রশ্ন ডাউনলোডের দরকারই নেই। ──
            val subTopics = buildSubTopicEntries(subjectName, mode, topicRows)
            Log.d("QuizVM", "navigateToSubjectLazy: $subjectName ($subjectId) topics=${subTopics.size}")
            _state.update { it.copy(subTopics = subTopics, isLoading = false) }
        }
    }

    /** Room-এর Topics সারি → SubTopicEntry লিস্ট (per-sheet কাউন্ট, accuracy, খালি টপিক বাদ)।
     *  navigateToSubjectLazy() আর reloadSubTopicsFromRoom() দুটোই এটা ব্যবহার করে —
     *  যাতে ফরোয়ার্ড-নেভিগেশন আর Admin rename/move-এর পর রিফ্রেশ হুবহু একই লজিকে চলে। */
    private suspend fun buildSubTopicEntries(
        subjectName: String, mode: StudyMode, topicRows: List<com.hanif.smartstudy.data.local.TopicEntity>
    ): List<SubTopicEntry> {
        val topicAccuracy = repo.getTopicAccuracy(mode.name, topicRows.map { it.topicId })
        return topicRows.map { t ->
            // ── FIX ("Article: 74 প্রশ্ন" দেখাতো, Quiz-এ ঢুকলে ভিতরে ২৩টা): t.rowCount
            // (generic legacy কলাম) সবসময় Study sheet-এর কাউন্ট বহন করতো, মোড যাই হোক
            // না কেন। এখন বর্তমান StudyMode অনুযায়ী সঠিক per-sheet কলাম বেছে নেওয়া হচ্ছে
            // — নতুন কলাম এখনো ০ থাকলে (rebuildIndex পুরনো ভার্সনে চলেছিল/এখনো চলেনি,
            // per-sheet কলাম ফাঁকা) legacy rowCount-এ fallback করে, যাতে rebuildIndex
            // নতুন করে না চালানো পর্যন্ত পুরোপুরি ০ না দেখায়। ──
            val perSheetCount = when (mode) {
                StudyMode.QUIZ  -> t.rowCountQuiz
                StudyMode.QBANK -> t.rowCountQbank
                StudyMode.STUDY -> t.rowCountStudy
            }
            // ── FIX ("সাবজেক্ট/টপিক দেখাচ্ছে যেখানে আসলে কোনো প্রশ্নই নেই" — যেমন
            // "English Grammar > Article" Quiz-মোডে "211 প্রশ্ন" দেখাতো, ভিতরে ঢুকলে
            // "কোনো প্রশ্ন পাওয়া যায়নি"): এই টপিকের rowCountQuiz আসলে সত্যিই ০ (এই
            // টপিকে Quiz sheet-এ সত্যিই কোনো প্রশ্ন নেই — শুধু QBank-এ আছে), কিন্তু
            // ঠিক নিচের ফলব্যাক-শর্তটাই (perSheetCount > 0 হলে সেটা, নাহলে legacy
            // t.rowCount) একটা GENUINE শূন্যকে "না-জানা" ধরে নিয়ে t.rowCount
            // (legacy কলাম, যেটা rebuildIndex-এর পুরনো ভার্সনে Quiz→QBank→Study
            // ক্রমে সবার শেষে যেই sheet প্রসেস হতো তারই কাউন্ট বহন করত) দিয়ে ওভাররাইট
            // করে দিত — ফলে আসল ০-কে ভুল করে QBank/Study-এর বড় সংখ্যা (211, 198…)
            // বানিয়ে দেখাতো। legacy fallback শুধু তখনই ব্যবহার করা ঠিক, যখন তিনটা
            // per-sheet কলামই একসাথে ০ (মানে rebuildIndex-এর নতুন ভার্সনই এখনো এই
            // topic row-টায় চলেনি, তাই per-sheet ডেটা সত্যিই অনুপস্থিত) — একটা sheet-এ
            // সত্যিকারের ০ (অন্য sheet-এ ডেটা থাকা সত্ত্বেও) কখনোই override হবে না। ──
            val allPerSheetZero = t.rowCountQuiz == 0 && t.rowCountQbank == 0 && t.rowCountStudy == 0
            // ── doneQ = কতগুলো প্রশ্নে উত্তর দেওয়া হয়েছে (attempted) — সঠিক-উত্তর নয়।
            // আগে এখানে accuracy (correct) ধরা হতো; কিন্তু "টপিক ১০০% শেষ" মানে সব প্রশ্ন করা
            // শেষ (ভুল হলেও) — সেটাই এখন প্রগ্রেস-বার আর "সম্পন্ন টপিক নিচে নামা"-র ভিত্তি।
            // প্রশ্ন ডিলিট হয়ে গেলে attempted > total হতে পারে, তাই total-এ আটকানো। ──
            val totalForTopic  = if (allPerSheetZero) t.rowCount else perSheetCount
            val attemptedCount = (topicAccuracy[t.topicId]?.second ?: 0).coerceIn(0, totalForTopic.coerceAtLeast(0))
            SubTopicEntry(
                name      = t.name,
                subject   = subjectName,
                totalQ    = totalForTopic,
                doneQ     = attemptedCount,
                subjectId = t.subjectId,
                topicId   = t.topicId,
                sortOrder = t.sortOrder
            )
        }
        // ── FIX ("যেই টপিক ফাঁকা সেটা দেখানোর দরকার কী?"): totalQ=০ এমন টপিক
        // (বর্তমান sheet-এ সত্যিই কোনো প্রশ্ন নেই) এখন লিস্ট থেকেই বাদ — শুধু
        // সংখ্যাটা ঠিক দেখানো না, পুরো এন্ট্রিটাই আর দেখাবে না। ──
        .filter { it.totalQ > 0 }
        .let { entries ->
            // করণী আলাদা টপিক নয় (মালিকের নির্দেশ, 2026-12-09) — সূচক ও লগারিদমের
            // সাথে মার্জ: এক এন্ট্রি, মোট প্রশ্ন যোগ, topicId দুটোই (কমা দিয়ে) যাতে
            // ঢুকলে দুই টপিকের প্রশ্নই আসে
            val karani = entries.firstOrNull { it.name.trim() == "করণী" }
            val suchok = entries.firstOrNull { it.name.trim() == "সূচক ও লগারিদম" }
            if (karani == null) entries
            else if (suchok == null) entries.map {
                if (it === karani) it.copy(name = "সূচক ও লগারিদম") else it
            } else entries.filter { it !== karani }.map {
                if (it === suchok) it.copy(
                    totalQ = it.totalQ + karani.totalQ,
                    doneQ = it.doneQ + karani.doneQ,
                    topicId = it.topicId + "," + karani.topicId
                ) else it
            }
        }
        .let { com.hanif.smartstudy.util.TopicOrdering.displayOrder(it) }   // ← একমাত্র সাজানোর জায়গা
    }

    /** FIX ("Topic Move/Rename করলে লিস্টে দেখা যায় না"): Admin edit-এর পর MainScreen
     *  adminRefreshContent() ডাকে — সেটা আগে টপিক-লিস্টে পুরনো bulk-content (rebuildSubTopics)
     *  দিয়ে লিস্ট আবার বানাত, অথচ স্ক্রিনের আসল সোর্স Room-এর Topics টেবিল (দেখো
     *  navigateToSubjectLazy)। এখন একই Room সোর্স থেকে নিঃশব্দে (spinner ছাড়া) রিলোড হয়। */
    private suspend fun reloadSubTopicsFromRoom(subjectName: String) {
        val mode  = _state.value.mode
        val sheet = when (mode) {
            StudyMode.QUIZ  -> "Quiz"
            StudyMode.QBANK -> "QBank"
            StudyMode.STUDY -> "Study"
        }
        val subjectId = _state.value.subjects.find { it.name == subjectName }?.subjectId
            ?.takeIf { it.isNotBlank() }
            ?: repo.resolveSubjectId(sheet, subjectName)
        if (subjectId.isNullOrBlank()) return
        val entries = buildSubTopicEntries(subjectName, mode, repo.getRoomTopicsForSubject(subjectId))
        _state.update { it.copy(subTopics = entries, isLoading = false) }
    }

    /**
     * Phase 6 — Topic-এ ঢুকলে প্রশ্ন Room-cache (progressive-fill) থেকে, নতুন ব্যাচ
     * অগ্রাধিকার সহ। topicId রিজলভ হয় state.subTopics থেকে (নাম মিলিয়ে)।
     *
     * আচরণ:
     * - অনলাইন + এই Topic এখনো সম্পূর্ণ লোকালে আসেনি → GAS `getQuestionsPage` থেকে
     *   পরের **নতুন** ৫০-ব্যাচ (আগের cursor থেকে, কখনো একই ব্যাচ দুইবার না) Room-এ
     *   যোগ হয়, তারপর Room-এ যা যা জমেছে (পুরনো+নতুন) সব একসাথে দেখানো হয়।
     * - অনলাইন + Topic সম্পূর্ণ লোকালে (hasMore=false) → নেটওয়ার্ক কল-ই হয় না, সরাসরি
     *   Room থেকে instant।
     * - অফলাইন (নেটওয়ার্ক এক্সসেপশন) → চুপচাপ ধরে Room-এ যা আছে তাই দেখানো হয়।
     */
    /**
     * Study Nav Phase 1 — "Continue Learning"/"Recent" থেকে সরাসরি Topic-এ ঢোকা।
     * আগে Subject-এর Topic লিস্ট লোড হওয়া পর্যন্ত অপেক্ষা করে (isLoading=false),
     * তারপর Topic খোলে — যাতে navigateToSubjectLazy()-এর ব্যাকগ্রাউন্ড আপডেট
     * পরে এসে প্রশ্ন-লিস্টের লোডিং স্টেট নষ্ট না করে।
     */
    fun openStudyTopicDirect(subject: String, topic: String) {
        viewModelScope.launch {
            navigateToSubjectLazy(subject)
            // navigateToSubjectLazy() সিঙ্ক্রোনাসলি isLoading=true করে, তাই এখানে সত্যিই অপেক্ষা হয়
            withTimeoutOrNull(5000L) {
                _state.first { !it.isLoading && it.navPath.subject == subject }
            }
            // Topic এই sheet-এ না থাকলে (যেমন Quiz-এ নেই) Subject-এর Topic লিস্টেই থামে
            if (_state.value.navPath.subject == subject && _state.value.subTopics.any { it.name == topic }) {
                navigateToSubTopicLazy(topic)
            }
        }
    }

    /** Study Nav Phase 5 — Topic-এর (attempted, correct), Topic-status হিসাবের জন্য */
    suspend fun topicStats(subject: String, topic: String): Pair<Int, Int> =
        runCatching { repo.getTopicStatsAllModes(subject, topic) }.getOrDefault(0 to 0)

    /**
     * ── NAV-FIX: Study টপিক-লিস্টের স্ট্যাটাস-ব্যাজ (Weak/Strong/Needs Revision)।
     * আগে CoreScreen-এ প্রতিবার ঢুকলে প্রতিটা টপিকের জন্য Room aggregate চলত।
     * এখন VM-এ ক্যাশে — একই সাবজেক্ট + একই প্রগ্রেসে আবার ঢুকলে Room-এ হাতই
     * দেওয়া হয় না; কোনো টপিকের প্রগ্রেস বদলালে (উত্তর দিলে) কী বদলায় বলে আবার হিসাব হয়। */
    suspend fun topicStatusesFor(subject: String, topics: List<SubTopicEntry>): Map<String, StudyTopicStatus> {
        val key = subject to topics.filter { !it.isModelTest }.map { it.name to it.progressPct }
        if (key == topicStatusCacheKey) return topicStatusCache
        val now = System.currentTimeMillis()
        val entries = runCatching { revisionStore.load() }.getOrDefault(emptyList())
            .filter { it.subject == subject }.associateBy { it.topic }
        val map = topics.filter { !it.isModelTest }.associate { st ->
            val (att, cor) = topicStats(subject, st.name)
            st.name to computeTopicStatus(entries[st.name], att, cor, now)
        }
        topicStatusCacheKey = key
        topicStatusCache = map
        return map
    }

    /**
     * ── NAV-FIX: SubjectListScreen-এর সাজানো+ফিল্টার করা সাবজেক্ট লিস্ট।
     * লজিক আগের remember ব্লকের হুবহু — শুধু VM-এ ক্যাশে, যাতে ট্যাব বদলে
     * ফিরে এলে (remember মুছে গেলেও) ইনপুট একই থাকলে আবার ফিল্টার+সর্ট না হয়। */
    fun cachedDisplaySubjects(
        categorySubjects: List<SubjectEntry>,
        qbankSearchQuery: String,
        sortChoice: com.hanif.smartstudy.util.QBankSort,
        qbankPinEnabled: Boolean,
        selectedExamCategory: String,
        showQBankFilterBar: Boolean,
        isAdmin: Boolean,
        isReorderMode: Boolean,
        qbankFilterMode: com.hanif.smartstudy.data.model.QBankFilterMode
    ): List<SubjectEntry> {
        val key = listOf(categorySubjects, qbankSearchQuery, sortChoice, qbankPinEnabled,
            selectedExamCategory, showQBankFilterBar, isAdmin, isReorderMode, qbankFilterMode)
        if (key == displaySubjectsCacheKey) return displaySubjectsCache
        var list = categorySubjects
        if (showQBankFilterBar && !(isAdmin && isReorderMode)) {
            if (qbankSearchQuery.isNotBlank() && selectedExamCategory == com.hanif.smartstudy.util.QBankCategory.GRADE) {
                list = list.filter { it.name.contains(qbankSearchQuery, ignoreCase = true) }
            }
            list = com.hanif.smartstudy.util.QBankSortStore.apply(
                list, sortChoice,
                name = { it.name }, subNames = { e -> e.subTopics.map { st -> st.name } },
                totalQ = { it.totalQ }, progressPct = { it.progressPct },
                years = { it.years },
                addedRank = { e -> e.subTopics.maxOfOrNull { it.addedRank } ?: 0L }
            )
            // 📌 পিন-করা পদবী সবার আগে (সাজানো/সার্চের পরেও) — ক্যাটাগরি অনুযায়ী আলাদা
            if (qbankPinEnabled) list = com.hanif.smartstudy.util.QBankPinStore.apply(selectedExamCategory, list) { it.name }
        }
        displaySubjectsCacheKey = key
        displaySubjectsCache = list
        return list
    }

    /**
     * ── NAV-FIX: QBank ক্যাটাগরি-হোমের ভেতরের প্রশ্নপত্র লিস্ট (MCQ/লিখিত)।
     * লজিক আগের remember ব্লকের হুবহু — শুধু VM-এ ক্যাশে, ট্যাব বদলে ফিরে
     * এলে flatMap+sort আবার না হয়। */
    fun cachedCategoryPapers(
        categorySubjects: List<SubjectEntry>,
        categoryOpen: Boolean
    ): List<Pair<SubjectEntry, SubTopicEntry>> {
        val key = categorySubjects to categoryOpen
        if (key == categoryPapersCacheKey) return categoryPapersCache
        val list = if (categoryOpen) categorySubjects.flatMap { post ->
            // hasQuestions() = isModelTest || totalQ > 0 — SubjectListScreen-এর
            // private এক্সটেনশন এখানে চলে না, তাই সংজ্ঞাটা সরাসরি লেখা
            post.subTopics.filter { (it.isModelTest || it.totalQ > 0) && it.paperType >= 0 }.map { post to it }
        }.sortedWith(
            // সর্বশেষ যোগ করা প্রশ্নপত্র সবার উপরে (নতুন → পুরনো); সমান হলে নতুন সাল আগে
            compareByDescending<Pair<SubjectEntry, SubTopicEntry>> { it.second.addedRank }
                .thenByDescending {
                    com.hanif.smartstudy.util.YearFormat.latin(it.second.paperYear).takeWhile { c -> c.isDigit() }.toIntOrNull() ?: 0
                }.thenBy { it.second.paperInst }.thenBy { it.first.name }
        ) else emptyList()
        categoryPapersCacheKey = key
        categoryPapersCache = list
        return list
    }

    /** Study Nav Phase 4 — বর্তমান Topic-এ মোট কয়টা প্রশ্ন ভুল (Quiz+QBank+Study) */
    suspend fun topicWrongCount(subject: String, topic: String): Int =
        runCatching { repo.getTopicWrongCountAllModes(subject, topic) }.getOrDefault(0)

    fun navigateToSubTopicLazy(topicName: String) {
        val subject = _state.value.navPath.subject ?: return
        var topicId = _state.value.subTopics.find { it.name == topicName }?.topicId.orEmpty()
        timerJob?.cancel()

        // আগের টপিকের জন্য চলমান লোড থাকলে সাথে সাথে বাতিল করো, আর এই রিকোয়েস্টের
        // নিজস্ব token নাও — নিচে রেসপন্স ফেরার পর এই token দিয়ে স্টেল-চেক হবে।
        subTopicLoadJob?.cancel()
        val myToken = ++subTopicLoadToken

        // ── FIX: টাইটেল/হেডার সাথে সাথে নতুন টপিকের নাম দেখায়, কিন্তু questions লিস্ট
        // খালি না করলে যতক্ষণ নতুন ডেটা না আসে ততক্ষণ পুরনো টপিকের প্রশ্নই নিচে দেখা
        // যেত (title=নতুন টপিক, content=পুরনো টপিক — এটাই বিভ্রান্তির আসল কারণ)।
        // এখন টপিক পাল্টানোর মুহূর্তেই লিস্ট খালি করে দেওয়া হচ্ছে, তাই নতুন ডেটা না
        // আসা পর্যন্ত স্ক্রিন লোডিং/খালি দেখাবে, কখনো ভুল টপিকের প্রশ্ন দেখাবে না। ──
        _state.update {
            it.copy(
                navPath        = NavPath(subject, topicName),
                currentPage    = 0,
                isLoading      = true,
                questions      = emptyList(),
                totalQuestions = 0,
                answeredCount  = 0,
                showResult     = false,
                result         = null,
                error          = null
            )
        }
        subTopicLoadJob = viewModelScope.launch {
            val sheet = when (_state.value.mode) {
                StudyMode.QUIZ  -> "Quiz"
                StudyMode.QBANK -> "QBank"
                StudyMode.STUDY -> "Study"
            }

            // ── FIX ("Submit → ad দেখানোর পর টপিকে ঢুকলে প্রশ্ন ফাঁকা দেখায়, Back-এও
            // একই সমস্যা"): আগে topicId শুধু state.subTopics থেকেই খোঁজা হতো, সরাসরি
            // এই ফাংশনের শুরুতেই (কোনো coroutine ছাড়া)। কিন্তু Result থেকে ফেরার সময়
            // navigateBack() নিজেই আগে navPath আপডেট করে তারপর rebuildSubTopics() একটা
            // আলাদা coroutine-এ async ভাবে চালায় — সেই coroutine শেষ হওয়ার আগেই যদি এই
            // ফাংশন কল হয় (যেমন Ad dismiss হওয়ার সাথে সাথেই বা onRetry-তে) তাহলে
            // state.subTopics তখনো পুরনো/খালি থাকতে পারে, topicId ফাঁকা থেকে যেত, আর
            // "এই Topic-এর ID পাওয়া যায়নি" এরর সেট হয়ে সাথে সাথেই রিটার্ন করে ফেলত —
            // ফলাফলে প্রশ্ন-লিস্ট চিরকাল ফাঁকাই থেকে যেত। এখন state.subTopics-এ না
            // পেলে সরাসরি Room থেকে (subjectId + topicName দিয়ে) topicId রিজলভ করার
            // চেষ্টা করা হয় — এটা coroutine-এর ভেতরে হওয়ায় rebuildSubTopics()-এর race
            // থাকে না। ──
            if (topicId.isBlank()) {
                val subjectId = _state.value.subjects.find { it.name == subject }?.subjectId
                    ?.takeIf { it.isNotBlank() }
                    ?: repo.resolveSubjectId(sheet, subject)
                if (!subjectId.isNullOrBlank()) {
                    topicId = repo.resolveTopicId(subjectId, topicName).orEmpty()
                }
            }

            if (myToken != subTopicLoadToken) return@launch

            if (topicId.isBlank()) {
                _state.update { it.copy(isLoading = false, error = "এই Topic-এর ID পাওয়া যায়নি — আবার চেষ্টা করুন") }
                return@launch
            }

            val user     = session.getCurrentUser().withQuizOwnAudience()
            val adminTag = quizAdminTag(user)
            val tag = com.hanif.smartstudy.util.AudienceFilter.audienceGroupOf(user)
                .let { if (user?.isAdmin() == true && adminTag.isNotBlank()) adminTag else it }

            // ── PERF (টপিক-খোলা ধীর — 2026-12-11): আগে নেটওয়ার্ক ব্যাচ
            // (cacheNextTopicBatch — পুরো টপিক-ফাইল ডাউনলোড) শেষ হওয়ার
            // পরেই Room পড়া হতো, আর sort Main থ্রেডে চলত। এখন উল্টো:
            // ব্যাচ পেছনে (async) চলে, Room-এর ক্যাশ থেকে ১ম পাতা সাথে
            // সাথে দেখায়, sort ব্যাকগ্রাউন্ডে (Dispatchers.Default) হয়।
            // ব্যাচ শেষ হলে নতুন প্রশ্ন এলে তালিকা একবার টাটকা হয়। ──
            val batchDeferred = async {
                try {
                    topicId.split(",").forEach { repo.cacheNextTopicBatch(sheet, it.trim()) }
                } catch (e: Exception) {
                    Log.w("QuizVM", "cacheNextTopicBatch failed (offline?): ${e.message}")
                }
            }

            // ── FIX: নেটওয়ার্ক কল চলাকালীন ইউজার অন্য টপিকে চলে গেলে (myToken আর
            // বর্তমান subTopicLoadToken এক থাকবে না) — এই stale রেসপন্স দিয়ে state
            // update করা চলবে না, নাহলে এটাই ছিল বাগ: পুরনো টপিকের প্রশ্ন পরে এসে
            // নতুন টপিকের প্রশ্ন ওভাররাইট করে ফেলতো। ──
            if (myToken != subTopicLoadToken) {
                Log.d("QuizVM", "navigateToSubTopicLazy: stale response for $topicName ($topicId) ignored")
                return@launch
            }

            val bookmarks = _state.value.bookmarkedIds
            // Room থেকে পুরো টপিক + derived + গ্লোবাল sort (সঠিক-উত্তর-দেওয়া
            // প্রশ্ন নিচে যাওয়ার নিয়ম অপরিবর্তিত — শুধু sort এখন ব্যাকগ্রাউন্ডে)।
            suspend fun loadAndSort(): List<QuestionItem> {
                val baseQuestions = topicId.split(",")
                    .flatMap { repo.getRoomAllQuestionsByTopic(sheet, it.trim(), tag) }
                    .distinctBy { it.id }
                val derivedQuestions = if (_state.value.mode == StudyMode.QUIZ) {
                    quizTopicDerivedMcqs(topicId, tag, generateMissing = false).also {
                        viewModelScope.launch {
                            runCatching { quizTopicDerivedMcqs(topicId, tag, generateMissing = true) }
                        }
                    }
                } else emptyList()
                val mergedRaw = mergeDerived(baseQuestions, derivedQuestions)
                return withContext(Dispatchers.Default) {
                    sortTopicQuestions(withTopicFlags(mergedRaw, bookmarks))
                }
            }
            var allSorted = loadAndSort()
            // Room খালি হলে নেটওয়ার্ক ব্যাচের জন্য একবার অপেক্ষা করো (নতুন টপিক),
            // তারপর আবার Room থেকে নাও — তাও খালি হলে তবেই এরর।
            if (allSorted.isEmpty()) {
                batchDeferred.await()
                if (myToken != subTopicLoadToken) return@launch
                allSorted = loadAndSort()
            }
            val total = allSorted.size
            // ── গতি ফিক্স (2026-12-11): raw লিস্ট পেজ-টার্ন ক্যাশে রাখো — পরের
            // পেজে goToPage() আর Room/derived/CDN ছোঁবে না ──
            pageTurnCacheKey = pageTurnKey(sheet, topicId, tag)
            pageTurnCacheBase = allSorted
            // QBank-এ পেজিনেশন নেই — সব প্রশ্ন একসাথে; Quiz/Study-তে আগের মতো ৫০টা করে
            val items = if (_state.value.mode == StudyMode.QBANK) allSorted else allSorted.take(PAGE_SIZE)
            quizAllItems = allSorted
            Log.d("QuizVM", "navigateToSubTopicLazy: $topicName ($topicId) cached=$total loaded_page1=${items.size}")

            // দ্বিতীয়বার চেক — Room থেকে items বের করতেও কিছুটা সময় লাগে, ততক্ষণে
            // আবার টপিক পাল্টে যেতে পারে, তাই state বসানোর ঠিক আগে আবার token যাচাই
            if (myToken != subTopicLoadToken) {
                Log.d("QuizVM", "navigateToSubTopicLazy: stale response (post-fetch) for $topicName ($topicId) ignored")
                return@launch
            }

            if (total == 0) {
                _state.update { it.copy(isLoading = false, error = "কোনো প্রশ্ন পাওয়া যায়নি — ইন্টারনেট চেক করো") }
                return@launch
            }
            _state.update {
                it.copy(
                    questions      = items,
                    totalQuestions = total,
                    currentPage    = 0,
                    isQuizActive   = true,
                    showResult     = false,
                    result         = null,
                    answeredCount  = 0,
                    timerSec       = 0,
                    isLoading      = false
                )
            }
            // ব্যাচ শেষ হলে নতুন প্রশ্ন এলে তালিকা একবার টাটকা করো (এখনো এই
            // টপিকের ১ম পাতায় থাকলে দেখানো লিস্টও বদলাবে, নইলে শুধু ক্যাশ)।
            viewModelScope.launch {
                batchDeferred.await()
                if (myToken != subTopicLoadToken) return@launch
                if (_state.value.navPath.subTopic != topicName) return@launch
                val fresh = loadAndSort()
                if (fresh.size == total) return@launch
                pageTurnCacheBase = fresh
                quizAllItems = fresh
                if (_state.value.currentPage == 0) {
                    _state.update {
                        it.copy(
                            questions = if (_state.value.mode == StudyMode.QBANK) fresh else fresh.take(PAGE_SIZE),
                            totalQuestions = fresh.size
                        )
                    }
                }
            }
            startTimer(total)
        }
    }

    // ═════════════════════════════════════════════════════════
    // Review System (Admin-only) — student-দের UI/behavior-এ কোনো প্রভাব নেই, সব
    // ফাংশন শুরুতেই isAdmin চেক করে চুপচাপ রিটার্ন করে যদি admin না হয়।
    // ═════════════════════════════════════════════════════════

    /** Review Mode টগল — চালু থাকলে QuestionListScreen-এ প্রতিটা প্রশ্নে বড় ✓ বাটন দেখা যায়। */
    fun toggleReviewMode() {
        if (!_state.value.isAdmin) return
        _state.update { it.copy(isReviewMode = !it.isReviewMode) }
        if (_state.value.isReviewMode) loadReviewProgress()
    }

    /**
     * একটা প্রশ্নকে reviewed মার্ক/আনমার্ক করে — GAS-এ লেখে (source of truth) + Room +
     * local state সব সিঙ্ক রাখে। Optimistic update: UI সাথে সাথে বদলায়, নেটওয়ার্ক ব্যর্থ
     * হলে চুপচাপ রিভার্ট হয়ে যায়।
     */
    fun markReviewed(questionId: String, reviewed: Boolean = true) {
        if (!_state.value.isAdmin) return
        val q = _state.value.questions.find { it.id == questionId } ?: return
        val sheet = when (_state.value.mode) {
            StudyMode.QUIZ  -> "Quiz"
            StudyMode.QBANK -> "QBank"
            StudyMode.STUDY -> "Study"
        }
        val nowMs = System.currentTimeMillis()
        _state.update {
            it.copy(questions = it.questions.map { item ->
                if (item.id == questionId) item.copy(reviewed = reviewed, reviewedAt = if (reviewed) nowMs else 0L) else item
            })
        }
        viewModelScope.launch {
            val ok = repo.markQuestionReviewed(sheet, q.id, reviewed)
            if (!ok) {
                _state.update {
                    it.copy(
                        questions = it.questions.map { item ->
                            if (item.id == questionId) item.copy(reviewed = !reviewed, reviewedAt = 0L) else item
                        },
                        error = "রিভিউ মার্ক করা যায়নি — নেটওয়ার্ক চেক করো"
                    )
                }
            } else {
                loadReviewProgress()
            }
        }
    }

    /** Review progress (subject+topic %) রিফ্রেশ — হালকা GAS কল, পুরো প্রশ্ন ডাউনলোড হয় না। */
    fun loadReviewProgress() {
        if (!_state.value.isAdmin) return
        viewModelScope.launch {
            val sheet = when (_state.value.mode) {
                StudyMode.QUIZ  -> "Quiz"
                StudyMode.QBANK -> "QBank"
                StudyMode.STUDY -> "Study"
            }
            val progress = repo.getReviewProgress(sheet)
            _state.update { it.copy(reviewProgressSubjects = progress.subjects, reviewProgressTopics = progress.topics) }
        }
    }

    // ── navigateToSubject/navigateToSubTopic — এখনো রাখা হয়েছে কারণ MainScreen.kt-এর
    // deep-link/focus-navigation (নোটিফিকেশন থেকে বা search থেকে এসে সরাসরি একটা
    // subject/subTopic-এ ঢোকা) এই ঠিক এই নামেই কল করে। CoreScreen.kt-এর সাধারণ
    // ব্রাউজিং ফ্লো এখন ওপরের navigateToSubjectLazy()/navigateToSubTopicLazy()
    // ব্যবহার করে — এই দুটো এখন শুধু deep-link/legacy call site গুলোর জন্য। ──
    fun navigateToSubject(subject: String) {
        _state.update { it.copy(navPath = NavPath(subject)) }
        viewModelScope.launch {
            val content = (repo.getContent() as? DataState.Success)?.data ?: AppContent()
            rebuildSubTopics(content, subject, _state.value.mode)
        }
    }

    fun navigateToSubTopic(subTopic: String) {
        val subject = _state.value.navPath.subject ?: return
        _state.update { it.copy(navPath = NavPath(subject, subTopic), currentPage = 0) }
        viewModelScope.launch {
            // Room-এ data আছে কিনা চেক করো
            val sheet = _state.value.mode.name
            val user  = session.getCurrentUser().withQuizOwnAudience()
            val adminTag = quizAdminTag(user)
            val tag = com.hanif.smartstudy.util.AudienceFilter.audienceGroupOf(user)
                .let { if (user?.isAdmin() == true && adminTag.isNotBlank()) adminTag else it }

            val roomCount = repo.getRoomTotalCount(sheet, subject, subTopic, tag)

            if (roomCount > 0) {
                // ── Room-first: instant load ──────────────────────────────────
                Log.d("QuizVM", "Room hit: $roomCount questions for $subject/$subTopic")
                loadQuestionsFromRoom(sheet, subject, subTopic, tag, page = 0)

                // Background-এ Firebase sync (REALTIME_DATA=true হলে)
                if (BuildConfig.REALTIME_DATA) {
                    launch(Dispatchers.IO) {
                        val content = (repo.getContent() as? DataState.Success)?.data
                        if (content != null) loadQuestions(content, subject, subTopic, _state.value.mode)
                    }
                }
            } else {
                // ── Room-এ নেই → Firebase থেকে আনো ─────────────────────────
                Log.d("QuizVM", "Room miss: fetching from Firebase for $subject/$subTopic")
                val content = (repo.getContent() as? DataState.Success)?.data ?: AppContent()
                loadQuestions(content, subject, subTopic, _state.value.mode)
            }
        }
    }

    /** নোটিফিকেশন থেকে এসে নির্দিষ্ট প্রশ্নে সরাসরি navigate করো */
    fun openQBankPost(postTitle: String) {
        if (postTitle.isBlank()) return
        viewModelScope.launch {
            val content = (repo.getContent() as? DataState.Success)?.data ?: return@launch
            val tokens = postTitle.lowercase()
                .split(Regex("[^\\p{L}\\p{N}]+"))
                .filter { it.length > 2 }
            val target = content.qbank
                .map { QuestionItem.fromQBankItem(it) }
                .firstOrNull { item ->
                    val hay = item.examName.lowercase()
                    tokens.isNotEmpty() && tokens.all { hay.contains(it) }
                } ?: return@launch
            navigateToQuestion(target.id)
        }
    }

    fun navigateToQuestion(questionId: String) {
        if (questionId.isBlank()) return
        viewModelScope.launch {
            val content = (repo.getContent() as? DataState.Success)?.data ?: AppContent()
            val pool = when (_state.value.mode) {
                StudyMode.QUIZ  -> content.quiz.map  { QuestionItem.fromQuizItem(it) }
                StudyMode.QBANK -> content.qbank.map { QuestionItem.fromQBankItem(it) }
                StudyMode.STUDY -> content.study.map { QuestionItem.fromStudyItem(it) }
            }
            val target = pool.find { it.id == questionId } ?: return@launch
            _state.update {
                it.copy(navPath = NavPath(target.subject, target.subTopic), highlightQuestionId = questionId)
            }
            loadQuestions(content, target.subject, target.subTopic, _state.value.mode)
        }
    }

    fun consumeHighlight() {
        _state.update { it.copy(highlightQuestionId = null) }
    }

    /**
     * Admin edit করার পর এই function call হয়। আগে এটা পুরো cache clear করে
     * setMode() call করত — যেটা navPath রিসেট করে দিত, ফলে admin যেই
     * subject/subTopic/question স্ক্রিনে ছিল সেখান থেকে subject list এ
     * ছিটকে যেত।
     *
     * এখন: in-memory content (যেটা ইতিমধ্যে ViewModel এর সাথে patch হয়ে গেছে)
     * থেকে navPath অপরিবর্তিত রেখেই শুধু বর্তমান স্ক্রিনের ডাটা rebuild করা হয়।
     * Admin ঠিক যেখানে ছিল সেখানেই থাকে, আর edit করা কনটেন্ট সাথে সাথে
     * স্ক্রিনে দেখা যায় — কোনো reload/navigation jump ছাড়াই।
     */
    /**
     * ── FIX ("Admin delete করলে প্রশ্ন কার্ড সাথে সাথে হারায় না, উপরের জায়গা খালি
     * থাকে যতক্ষণ না full refresh আসে"): MenuViewModel.adminDeleteQuestion() ডিলিট
     * নিজে async ভাবে করে আর শুধু contentEditVersion বাড়ায় — MainScreen-এর
     * LaunchedEffect(contentEditVersion) তখন adminRefreshContent() কল করে, যেটা
     * Room থেকে পুরো টপিক আবার fetch করে (নেটওয়ার্ক/DB রাউন্ড-ট্রিপ, তাই ইনস্ট্যান্ট
     * না)। এই ফাংশনটা admin delete-এর ঠিক পরপরই MainScreen থেকে সরাসরি কল হয়
     * (adminRefreshContent()-এর আগেই) — state.questions থেকে আইটেমটা সাথে সাথেই
     * ফিল্টার করে বাদ দেয়, তাই নিচের প্রশ্নগুলো নিজে থেকেই ওপরে উঠে জায়গা পূরণ করে,
     * কোনো ফাঁকা গ্যাপ দেখা যায় না। totalQuestions/subTopics/subjects-এর গণনাও
     * সাথে সাথেই ১ কমিয়ে দেওয়া হয় যাতে প্রগ্রেস % ভুল না দেখায়। পরে
     * adminRefreshContent() এসে Room থেকে আসল/চূড়ান্ত ডেটা দিয়ে সবকিছু ঠিক করে দেবে।
     */
    fun removeQuestionLocally(rowKey: String) {
        val current = _state.value
        val target  = current.questions.find { it.id == rowKey } ?: return
        _state.update {
            it.copy(
                questions      = it.questions.filterNot { q -> q.id == rowKey },
                totalQuestions = (it.totalQuestions - 1).coerceAtLeast(0),
                subTopics      = it.subTopics.map { st ->
                    if (st.name == target.subTopic || st.name == current.navPath.subTopic)
                        st.copy(totalQ = (st.totalQ - 1).coerceAtLeast(0))
                    else st
                },
                subjects       = it.subjects.map { subj ->
                    if (subj.name == target.subject || subj.name == current.navPath.subject)
                        subj.copy(totalQ = (subj.totalQ - 1).coerceAtLeast(0))
                    else subj
                }
            )
        }
    }

    /**
     * ── Admin "Move Question(s)" — removeQuestionLocally()-এরই বাল্ক ভার্সন। Move
     * confirm হওয়ার সাথে সাথেই (menuViewModel.adminMoveQuestions() এর network/Room কল
     * শেষ হওয়ার অপেক্ষা না করে) MainScreen থেকে এটা কল হয় — সরানো প্রশ্নগুলো
     * state.questions থেকে সাথে সাথে বাদ পড়ে, LazyColumn-এর animateItemPlacement()
     * (দেখো QuestionCard-এর modifier) বাকি প্রশ্নগুলোকে নিজে থেকেই স্মূথলি ওপরে তুলে
     * আনে — কোনো ফাঁকা গ্যাপ বা রিফ্রেশের অপেক্ষা ছাড়াই "সরানো হয়েছে" তাৎক্ষণিক অনুভূত হয়।
     *
     * এখনকার Topic-এর subTopics এন্ট্রির totalQ-ও সাথে সাথেই কমে যায় — এটা ০-তে নেমে
     * গেলে (এই Topic-এর সব প্রশ্নই move হয়ে গেছে) সেই Topic subTopics লিস্ট থেকে সাথে
     * সাথেই সরে যায় (নেভিগেট করে subject-এ আবার ঢোকার অপেক্ষা করা লাগে না) —
     * navigateToSubjectLazy()-এর লাইভ-কাউন্ট ফিল্টারের সাথে সামঞ্জস্যপূর্ণ আচরণ।
     * পরে adminRefreshContent() এসে Room থেকে আসল/চূড়ান্ত ডেটা দিয়ে সবকিছু নিশ্চিত করে দেবে।
     */
    fun removeQuestionsLocally(ids: Collection<String>) {
        if (ids.isEmpty()) return
        val idSet   = ids.toSet()
        val current = _state.value
        val removed = current.questions.filter { it.id in idSet }
        if (removed.isEmpty()) return
        val countBySubTopic = removed.groupingBy { it.subTopic.ifBlank { current.navPath.subTopic.orEmpty() } }.eachCount()
        val countBySubject  = removed.groupingBy { it.subject.ifBlank { current.navPath.subject.orEmpty() } }.eachCount()
        _state.update {
            it.copy(
                questions      = it.questions.filterNot { q -> q.id in idSet },
                totalQuestions = (it.totalQuestions - removed.size).coerceAtLeast(0),
                subTopics      = it.subTopics.mapNotNull { st ->
                    val dec = countBySubTopic[st.name] ?: 0
                    if (dec <= 0) return@mapNotNull st
                    val newTotal = (st.totalQ - dec).coerceAtLeast(0)
                    if (newTotal <= 0) null else st.copy(totalQ = newTotal)   // শূন্য হলে সাথে সাথেই লিস্ট থেকে হাইড
                },
                subjects       = it.subjects.map { subj ->
                    val dec = countBySubject[subj.name] ?: 0
                    if (dec <= 0) subj else subj.copy(totalQ = (subj.totalQ - dec).coerceAtLeast(0))
                }
            )
        }
    }

    fun adminRefreshContent() {
        viewModelScope.launch {
            val path = _state.value.navPath

            // ── FIX: টপিক-প্রশ্ন-স্ক্রিনে থাকা অবস্থায় (path.subTopic সেট) Room-এর
            // topicId দিয়ে রিফ্রেশ করো — এটাই আসলে স্ক্রিনে যা দেখানো হয় তার
            // উৎস (cacheNextTopicBatch/getRoomQuestionsForTopic, Phase 6)। আগে এখানে
            // পুরনো subject/subTopic নাম-ভিত্তিক bulk content ব্যবহার হতো, যেটা
            // QBank-এ কখনো মেলেনি (QBank শীটে subject/subTopic নামের কলামই নেই,
            // শুধু subject_id/topic_id) — ফলে QBank-এ এডিট করলে GAS-এ সেভ হতো
            // ঠিকই, স্ক্রিনে সাথে সাথে দেখা যেত না। ──
            if (path.subTopic != null && path.subject != null) {
                val topicId = _state.value.subTopics.find { it.name == path.subTopic }?.topicId
                if (!topicId.isNullOrBlank()) {
                    val sheet = when (_state.value.mode) {
                        StudyMode.QUIZ  -> "Quiz"
                        StudyMode.QBANK -> "QBank"
                        StudyMode.STUDY -> "Study"
                    }
                    refreshQuestionsInPlaceFromRoom(sheet, topicId)
                    return@launch
                }
                // topicId পাওয়া না গেলে (পুরনো/legacy টপিক) নিচের পুরনো path-এ fallback
            }

            // ── FIX ("Topic Move/Rename করলে দেখা যাচ্ছে না"): Subject/Topic লিস্ট স্ক্রিনগুলো
            // (depth 0/1) Room-এর reference-টেবিল থেকে আসে (দেখো rebuildSubjectsLazy/
            // navigateToSubjectLazy — navigateBack()-এও একই ফিক্স আগে হয়েছিল), কিন্তু এখানে
            // পুরনো bulk-content দিয়ে লিস্ট আবার বানানো হতো, যেটা Room-এর সাম্প্রতিক
            // move/rename/delete প্রতিফলিত করে না (আর subjectId/topicId-ও হারিয়ে ফেলত)।
            // তাই এই দুই লেভেলে সরাসরি Room থেকেই রিলোড — নেটওয়ার্ক/bulk fetch ছাড়াই। ──
            if (path.subTopic == null) {
                if (path.subject != null) reloadSubTopicsFromRoom(path.subject)
                else rebuildCurrentTopLevelList()
                return@launch
            }

            // ── আগে fetch ব্যর্থ হলে খালি AppContent() দিয়ে বিদ্যমান লিস্ট
            // replace হয়ে যেত (কারণ ঠিক এর আগে cache.clearCache()/clearMemCache()
            // চলে বলে fallback করার মতো কোনো cache-ও থাকতো না) — ফলে edit/delete/
            // rename করার পরপরই একটা transient network/Sheet ব্যর্থতায় পুরো
            // subject/QBank/Study list "উধাও" হয়ে যেত, যদিও আসল ডেটা অক্ষত ছিল।
            // এখন fetch ব্যর্থ হলে screen-এর বিদ্যমান state-ই অক্ষত থাকবে,
            // পরের successful refresh না আসা পর্যন্ত কিছু bদলাবে না। ──
            val content = (repo.getContent() as? DataState.Success)?.data
            if (content == null) {
                Log.w("QuizVM", "adminRefreshContent: fetch failed, বিদ্যমান content অক্ষত রাখা হলো")
                return@launch
            }
            when {
                path.subTopic != null && path.subject != null ->
                    refreshQuestionsInPlace(content, path.subject, path.subTopic, _state.value.mode)
                path.subject != null ->
                    rebuildSubTopics(content, path.subject, _state.value.mode)
                else ->
                    rebuildSubjects(content, _state.value.mode)
            }
        }
    }

    /**
     * Room থেকে বর্তমান টপিকের সদ্য-আপডেট প্রশ্নগুলো এনে in-place বসিয়ে দেয় —
     * refreshQuestionsInPlace()-এর মতোই (timer/answered/result কিছু ছোঁয় না),
     * শুধু matching নাম দিয়ে না, topicId দিয়ে — তাই QBank-সহ সব মোডেই নির্ভরযোগ্য।
     */
    private suspend fun refreshQuestionsInPlaceFromRoom(sheet: String, topicId: String) {
        val user     = session.getCurrentUser().withQuizOwnAudience()
        val adminTag = quizAdminTag(user)
        val tag = com.hanif.smartstudy.util.AudienceFilter.audienceGroupOf(user)
            .let { if (user?.isAdmin() == true && adminTag.isNotBlank()) adminTag else it }
        val fresh = repo.getRoomQuestionsForTopic(sheet, topicId, tag).associateBy { it.id }

        _state.update { st ->
            st.copy(questions = st.questions.map { existing ->
                fresh[existing.id]?.copy(
                    answerState  = existing.answerState,
                    isBookmarked = existing.isBookmarked,
                    isWeakTopic  = existing.isWeakTopic,
                    isStudyDone  = existing.isStudyDone
                ) ?: existing
            })
        }
    }

    /**
     * loadQuestions() এর মতো পুরো question list reset করে না — timer, answered
     * count, result কিছুই ছোঁয় না। শুধু প্রতিটি প্রশ্নের টেক্সট/অপশন/উত্তর
     * নতুন content দিয়ে আপডেট করে দেয় (id ধরে ধরে), answerState/bookmark এর
     * মতো runtime state অপরিবর্তিত রাখে। তাই admin চলমান quiz/qbank/study
     * স্ক্রিনে কোনো প্রশ্ন এডিট করলে মাঝপথে timer রিস্টার্ট হয় না বা উত্তর
     * দেওয়া প্রশ্নগুলো আনআনসারড হয়ে যায় না।
     */
    private suspend fun refreshQuestionsInPlace(content: AppContent, subject: String, subTopic: String, mode: StudyMode) {
        val user     = session.getCurrentUser().withQuizOwnAudience()
        val adminTag = quizAdminTag(user)
        val filtered = content.forUser(user, adminTag)
        val fresh = when (mode) {
            StudyMode.QUIZ  -> filtered.quiz.filter  { it.subject == subject && it.subTopic == subTopic }.map { QuestionItem.fromQuizItem(it)  }
            StudyMode.QBANK -> filtered.qbank.filter { it.subject == subject && it.subTopic == subTopic }.map { QuestionItem.fromQBankItem(it) }
            StudyMode.STUDY -> filtered.study.filter { it.subject == subject && it.subTopic == subTopic }.map { QuestionItem.fromStudyItem(it) }
        }.associateBy { it.id }

        _state.update { st ->
            st.copy(questions = st.questions.map { existing ->
                fresh[existing.id]?.copy(
                    answerState  = existing.answerState,
                    isBookmarked = existing.isBookmarked,
                    isWeakTopic  = existing.isWeakTopic
                ) ?: existing
            })
        }
    }

    fun navigateBack() {
        // ── মালিকের নির্দেশ 2026-12-12 (Fix 3): টেস্ট চলাকালীন ব্যাক চাপলে
        // উত্তর থাকলে সাবমিট হবে — সব ব্যাক-পথ (সিস্টেম ব্যাক, হেডারের ব্যাক)
        // এই একটাই ফাংশন দিয়ে যায়। ──
        if (submitOnBackIfNeeded()) return
        val path = _state.value.navPath
        timerJob?.cancel()
        // ── FIX ("প্রশ্ন লোড হওয়ার সময় Back চাপলে নেভিগেশন ফ্রিজ হয়ে যায় — না সামনে
        // না পেছনে যায়"): টপিক লোড হতে থাকা অবস্থায় (navigateToSubTopicLazy-এর
        // subTopicLoadJob তখনো চলছে) Back চাপলে আগে এই চলমান জব cancel হতো না —
        // token-ও বাড়ত না। ফলে ব্যাক করে অন্য জায়গায় চলে যাওয়ার পরও পুরনো লোড
        // ব্যাকগ্রাউন্ডে শেষ হয়ে (myToken == subTopicLoadToken মিলে যাওয়ায় "stale"
        // হিসেবে ধরা না পড়ে) navPath/questions বদলে পুরনো state দিয়ে ওভাররাইট করে
        // দিত — স্ক্রিন তখন কোনো চেনা when-branch এ না মিলে "আটকে" থাকত। এখন Back
        // চাপার সাথে সাথেই চলমান জব cancel এবং token বাড়িয়ে সেই রেসপন্সকে সবসময়
        // stale বানানো হচ্ছে — যেকোনো নেভিগেশনেই। ──
        subTopicLoadJob?.cancel()
        subTopicLoadToken++
        when {
            // ── "নিজের বিষয়" স্কোপ: স্কোপের রুট (বা একক-বিষয়ের টপিক-লিস্ট) থেকে back → মূল Quiz ──
            _state.value.ownScopeActive && !_state.value.showResult && !_state.value.isQuizActive &&
                !_state.value.isMockZone && !_state.value.isModelTestZone && !_state.value.isModelTestSubjectPicker &&
                (path.depth() == 0 ||
                 (path.depth() == 1 && com.hanif.smartstudy.util.QuizOwnPick.find(_state.value.ownPick)?.audienceTag == null &&
                  _state.value.subjects.size <= 1)) -> exitOwnScope()
            // ── QBank Model Test: চলমান টেস্ট/রেজাল্ট থেকে back → আবার সেটআপ স্ক্রিনে (প্ল্যান আগের মতোই) ──
            _state.value.activeQBankMt != null -> {
                // ── Item 5: পত্রের টেস্ট সাবমিট না করে বেরিয়ে গেলে "এখন পর্যন্ত"
                // ফলাফল হিস্ট্রিতে সেভ হয় (টেস্ট শেষ করার আগেই রেকর্ড করতে হবে) ──
                recordUnsubmittedPaperResult()
                timerJob?.cancel()
                val paperReturn = _state.value.paperTestReturn
                if (_state.value.activeQBankMt?.category == "PAPER" && paperReturn.isNotEmpty()) {
                    // পত্রের টেস্ট থেকে back → মূল পত্রেই ফেরত
                    _state.update {
                        it.copy(showResult = false, isQuizActive = false, result = null,
                                questions = paperReturn, totalQuestions = paperReturn.size,
                                timerSec = 0, activeQBankMt = null, paperTestReturn = emptyList())
                    }
                } else {
                    _state.update {
                        it.copy(showResult = false, isQuizActive = false, result = null, questions = emptyList(),
                                navPath = NavPath(), timerSec = 0, activeQBankMt = null, isQBankMtZone = true)
                    }
                }
            }
            // ── QBank টপিক টেস্ট: চলমান টেস্ট/রেজাল্ট থেকে back → আবার সেটআপ স্ক্রিনে ──
            _state.value.activeQBankTopicTest != null -> {
                timerJob?.cancel()
                _state.update {
                    it.copy(showResult = false, isQuizActive = false, result = null, questions = emptyList(),
                            navPath = NavPath(), timerSec = 0, activeQBankTopicTest = null, isQBankTopicTestZone = true)
                }
            }
            // QBank টপিক টেস্ট সেটআপ স্ক্রিন → বন্ধ, QBank লিস্টে ফিরে যাও
            _state.value.isQBankTopicTestZone -> _state.update {
                it.copy(isQBankTopicTestZone = false, qbttLoading = false, qbttError = null,
                        qbttSelectedTopicId = null, qbttSelectedSubjectId = null, qbttMcqCount = 0)
            }
            // QBank Model Test সেটআপ স্ক্রিন → বন্ধ, QBank লিস্টে ফিরে যাও
            _state.value.isQBankMtZone -> _state.update {
                it.copy(isQBankMtZone = false, qbmtLoading = false, qbmtError = null)
            }
            // Model Test list খোলা ছিল (এখনো কোনো টেস্ট শুরু হয়নি) → subject picker এ ফিরে যাও
            // (Job ইউজারের ক্ষেত্রে subject picker ছিলই না — সরাসরি বন্ধ করে বেস লিস্টে ফিরে যাও)
            _state.value.isModelTestZone -> _state.update {
                it.copy(isModelTestZone = false, modelTests = emptyList(),
                         modelTestSubject = "", pendingModelTestType = null,
                         isModelTestSubjectPicker = !it.isModelTestJobUser)
            }
            // Model Test subject picker খোলা ছিল → পুরোপুরি বন্ধ, বেস subject list এ ফিরে যাও
            _state.value.isModelTestSubjectPicker -> _state.update {
                it.copy(isModelTestSubjectPicker = false, modelTestSubjectList = emptyList())
            }
            _state.value.isMockZone -> _state.update {
                it.copy(isMockZone = false, navPath = NavPath(), isQuizActive = false,
                        result = null, showResult = false, timerSec = 0)
            }
            _state.value.showResult -> {
                val fromModelTest = _state.value.activeModelTest != null
                val fromMock      = path.subject == "Mock Test"
                // মডেল টেস্ট হলে NavPath-এ যে "subject" থাকে সেটা display label (যেমন "সকল বিষয় (মিশ্র)"),
                // কিন্তু স্টোরেজ/জোন খুলতে আসল subjectKey লাগে — সেটা modelTestSubject-এ এখনো ধরা আছে
                val modelSubjectKey = _state.value.modelTestSubject
                _state.update {
                    it.copy(showResult = false, isQuizActive = false, result = null,
                            navPath = if (fromMock) NavPath() else NavPath(path.subject), timerSec = 0,
                            activeModelTest = null, activeModelTestType = null)
                }
                // উত্তর দেওয়ার পর progress আপডেট হয়েছে — সঠিক লিস্টে ফিরে যাও
                if (fromModelTest) {
                    if (modelSubjectKey.isNotBlank()) openModelTestZone(modelSubjectKey)
                } else if (fromMock) {
                    // Mock Test — "Mock Test" কোনো আসল subject না, তাই subTopic rebuild না করে
                    // সরাসরি বেস subject list এ ফিরে যাও (subjects আগে থেকেই লোড করা আছে)।
                    viewModelScope.launch {
                        val content = (repo.getContent() as? DataState.Success)?.data ?: AppContent()
                        rebuildSubjects(content, _state.value.mode)
                    }
                } else if (path.subject != null) {
                    viewModelScope.launch {
                        val content = (repo.getContent() as? DataState.Success)?.data ?: AppContent()
                        rebuildSubTopics(content, path.subject, _state.value.mode)
                    }
                }
            }
            // Model Test চলাকালীন (submit না করে) back চাপলে → subTopic list না, Model Test list এ ফিরে যাও
            _state.value.activeModelTest != null && path.subTopic != null -> {
                val modelSubjectKey = _state.value.modelTestSubject
                _state.update {
                    it.copy(navPath = NavPath(path.subject), isQuizActive = false,
                             activeModelTest = null, activeModelTestType = null)
                }
                if (modelSubjectKey.isNotBlank()) openModelTestZone(modelSubjectKey)
            }
            // Mock Test চলাকালীন (submit না করে) back চাপলে → "Mock Test" নামের ভুয়া subTopic
            // list খুঁজতে যাওয়া যাবে না, সরাসরি বেস subject list এ ফিরে যাও।
            path.subject == "Mock Test" -> {
                _state.update {
                    it.copy(navPath = NavPath(), isQuizActive = false, questions = emptyList(), timerSec = 0)
                }
            }
            // ⚠️ ফিক্স ("টপিকে ক্লিক করলে ফাঁকা দেখাচ্ছে, Back চাপলে টপিক লিস্টও হারিয়ে
            // যাচ্ছে"): আগে এখানে পুরনো rebuildSubTopics(repo.getContent(), ...) কল হতো —
            // কিন্তু Phase 6 লেজি-লোডিং আর্কিটেকচারে (দেখো rebuildSubjectsLazy/
            // navigateToSubjectLazy-এর ওপরের কমেন্ট) repo.getContent()-এর পুরনো
            // full-content cache আর সরাসরি populate হয় না, তাই সেটা প্রায়ই খালি
            // AppContent() ফেরত দিত আর subTopics খালি হয়ে যেত। এখন forward-navigation-এর
            // মতোই navigateToSubjectLazy() ব্যবহার করছি (Room-এর Topics reference-টেবিল
            // থেকে, দ্রুত) — যাতে Back-এ ঠিক একই টপিক লিস্ট আবার দেখা যায়।
            path.subTopic != null -> {
                if (path.subject != null) {
                    navigateToSubjectLazy(path.subject)
                } else {
                    _state.update { it.copy(navPath = NavPath()) }
                }
            }
            path.subject  != null -> {
                _state.update { it.copy(navPath = NavPath()) }
                viewModelScope.launch { rebuildSubjectsLazy(_state.value.mode) }
            }
            else -> {}
        }
    }

    /**
     * QBank subject list-এর নিচে "🏆 মডেল টেস্ট" বাটনে ট্যাপ করলে কল হয়।
     * সোর্স সবসময় **Quiz sheet** (QBank sheet না) — এন্ট্রি পয়েন্টটা শুধু QBank স্ক্রিনে থাকে,
     * কিন্তু প্রশ্ন আসে Quiz থেকে।
     *   - Job seeker  → subject picker স্কিপ, Quiz-এর সব সাবজেক্ট মিশিয়ে একটাই ব্যাচ (JOB_ALL_KEY)
     *   - Student     → নিজের classLevel-এ Quiz-এ যেসব সাবজেক্ট আছে তার একটা বাছাই করতে হয়
     */
    fun openModelTestPicker() {
        // QBank-এর "🏆 মডেল টেস্ট" → নতুন QBank Model Test (ক্যাটাগরি → প্রশ্ন সংখ্যা)
        if (_state.value.mode == StudyMode.QBANK) { openQBankModelTest(); return }
        viewModelScope.launch {
            val user = session.getCurrentUser()
            val isJob = com.hanif.smartstudy.util.AudienceFilter.audienceGroupOf(user)
                .equals("Job", ignoreCase = true)

            if (isJob) {
                _state.update { it.copy(isModelTestJobUser = true) }
                openModelTestZone(LocalModelTestStore.JOB_ALL_KEY)
                return@launch
            }

            _state.update { it.copy(isModelTestJobUser = false, isModelTestSubjectPicker = true,
                modelTestSubjectList = emptyList()) }

            val content  = (repo.getContent() as? DataState.Success)?.data ?: AppContent()
            val adminTag = if (user?.isAdmin() == true) session.getAdminAudienceTag() else ""
            val filtered = content.forUser(user, adminTag)
            // ইউজারের classLevel অনুযায়ী Quiz sheet-এ যেসব সাবজেক্ট আছে (audience-filtered)
            val subjects = filtered.quiz.mapNotNull { it.subject }.filter { it.isNotBlank() }.toSet().sorted()

            val list = subjects.map { subj -> subj to localModelTestStore.countFor(subj) }

            _state.update { it.copy(modelTestSubjectList = list) }
        }
    }

    // ═════════════════════════════════════════════════════════
    // Model Test — ইউজার নিজে জেনারেট করে, শুধু এই ডিভাইসে সংরক্ষিত (LocalModelTestStore)।
    // প্রশ্নের পুল সবসময় Quiz sheet থেকে আসে।
    // ═════════════════════════════════════════════════════════

    /** Subject picker থেকে একটা subject বাছাই করলে (বা Job ইউজারের জন্য সরাসরি) কল হয় */
    fun openModelTestZone(subjectKey: String) {
        _state.update {
            it.copy(isModelTestZone = true, isModelTestSubjectPicker = false,
                     modelTestSubject = subjectKey, pendingModelTestType = null, modelTestGenWarning = null)
        }
        viewModelScope.launch {
            _state.update { it.copy(modelTests = localModelTestStore.getTests(subjectKey)) }
        }
    }

    /** "+ নতুন মডেল টেস্ট বানান" বাটনে ট্যাপ করলে ফর্ম খোলে */
    fun openModelTestGenerateSheet() {
        _state.update { it.copy(showModelTestGenerateSheet = true) }
    }

    fun dismissModelTestGenerateSheet() {
        _state.update { it.copy(showModelTestGenerateSheet = false) }
    }

    /**
     * ফর্ম সাবমিট করলে কল হয় — Quiz sheet থেকে পুল বানিয়ে ModelTestGenerator দিয়ে জেনারেট করে
     * LocalModelTestStore-এ সেভ করে (আগের ব্যাচ থাকলে রিপ্লেস হয়ে যায়)।
     *
     * subjectKey == JOB_ALL_KEY হলে Quiz-এর সব সাবজেক্ট মিশিয়ে পুল বানানো হয় (Job ইউজার),
     * নাহলে শুধু ওই একটা সাবজেক্টের সব সাবটপিক মিলিয়ে পুল বানানো হয় (Student ইউজার)।
     */
    fun generateLocalModelTests(type: String, perTest: Int, count: Int) {
        val subjectKey = _state.value.modelTestSubject
        if (subjectKey.isBlank()) return

        _state.update { it.copy(isGeneratingModelTest = true, modelTestGenWarning = null) }
        viewModelScope.launch {
            val content  = (repo.getContent() as? DataState.Success)?.data ?: AppContent()
            val user     = session.getCurrentUser().withQuizOwnAudience()
            val adminTag = quizAdminTag(user)
            val filtered = content.forUser(user, adminTag)

            val quizItems = if (subjectKey == LocalModelTestStore.JOB_ALL_KEY)
                filtered.quiz
            else
                filtered.quiz.filter { it.subject == subjectKey }

            var pool = quizItems.map { QuestionItem.fromQuizItem(it) }
            if (type != "both") {
                pool = pool.filter { if (type == "written") it.isWritten() else it.isMcq() }
            }

            val result = com.hanif.smartstudy.util.ModelTestGenerator.generate(pool, count, perTest)

            val displaySubject = if (subjectKey == LocalModelTestStore.JOB_ALL_KEY)
                LocalModelTestStore.JOB_ALL_LABEL else subjectKey

            val now = System.currentTimeMillis()
            val tests = result.tests.map { g ->
                ModelTestMeta(
                    subject    = displaySubject,
                    testNumber = g.testNumber,
                    title      = "মডেল টেস্ট ${g.testNumber}",
                    type       = type,
                    totalMarks = g.questionKeys.size,
                    questionIds = g.questionKeys,
                    createdAt  = now
                )
            }

            localModelTestStore.saveTests(subjectKey, tests)

            _state.update {
                it.copy(
                    modelTests = tests,
                    isGeneratingModelTest = false,
                    showModelTestGenerateSheet = false,
                    modelTestGenWarning = result.warning
                )
            }
        }
    }

    /** Model Test list থেকে একটা টেস্টে ট্যাপ — type "both" হলে MCQ/Written bottom sheet দেখাও */
    fun selectModelTest(test: ModelTestMeta) {
        if (test.type == "both") {
            _state.update { it.copy(pendingModelTestType = test) }
        } else {
            startModelTest(test, test.type)
        }
    }

    fun dismissModelTestTypePicker() {
        _state.update { it.copy(pendingModelTestType = null) }
    }

    /** Model Test শুরু করো — questionIds ("Quiz|id") resolve করে audience-filtered Quiz pool থেকে প্রশ্ন বসাও */
    fun startModelTest(test: ModelTestMeta, chosenType: String) {
        viewModelScope.launch {
            val content  = (repo.getContent() as? DataState.Success)?.data ?: AppContent()
            val user     = session.getCurrentUser().withQuizOwnAudience()
            val adminTag = quizAdminTag(user)
            val filtered = content.forUser(user, adminTag)

            val quizPool = filtered.quiz.map { QuestionItem.fromQuizItem(it) }.associateBy { it.sourceKey() }

            val resolved = test.questionIds.mapNotNull { key -> quizPool[key] }
            val typeFiltered = if (test.type == "both") {
                resolved.filter { if (chosenType == "written") it.isWritten() else it.isMcq() }
            } else resolved

            val questions = typeFiltered.map { it.copy(isWeakTopic = isWeak(it.subTopic)) }

            _state.update {
                it.copy(
                    isModelTestZone      = false,
                    pendingModelTestType = null,
                    questions            = questions,
                    isQuizActive         = true,
                    showResult           = false,
                    result               = null,
                    answeredCount        = 0,
                    navPath              = NavPath(test.subject, test.displayTitle()),
                    activeModelTest      = test,
                    activeModelTestType  = chosenType
                )
            }
            startTimer(questions.size)
        }
    }

    /**
     * ── FIX ("Retry চাপলে কাজ করে না"): আগে Retry = navigateBack() + navigateToSubTopicLazy()
     * ছিল — navigateBack() নিজের rebuildSubTopics() আলাদা coroutine-এ চালায়, সেটা পরে এসে
     * navPath/স্টেট ওভাররাইট করতে পারত (রেস), ফলে ট্যাপে কিছুই হতো না বা টপিক-লিস্টে চলে যেত।
     * এখন কোনো নেভিগেশন ছাড়াই (navPath অপরিবর্তিত) একই টপিকের ১ম পেজ নতুন করে লোড হয় —
     * উত্তর রিসেট, নতুন টাইমার, রেজাল্ট বন্ধ। ──
     */
    fun retryCurrentTopic() {
        val st0 = _state.value
        val subject  = st0.navPath.subject ?: return
        val subTopic = st0.navPath.subTopic ?: return
        timerJob?.cancel()
        subTopicLoadJob?.cancel()
        subTopicLoadToken++
        answerStore.clear()
        keepPageProgress = false
        _state.update {
            it.copy(showResult = false, result = null, isQuizActive = false,
                    answeredCount = 0, currentPage = 0, timerSec = 0)
        }
        viewModelScope.launch {
            val sheet = _state.value.mode.name
            val user     = session.getCurrentUser().withQuizOwnAudience()
            val adminTag = quizAdminTag(user)
            val tag      = com.hanif.smartstudy.util.AudienceFilter.audienceGroupOf(user)
                .let { if (user?.isAdmin() == true && adminTag.isNotBlank()) adminTag else it }
            var topicId = _state.value.subTopics.find { it.name == subTopic }?.topicId.orEmpty()
            if (topicId.isBlank()) {
                val subjectId = _state.value.subjects.find { it.name == subject }?.subjectId
                    ?.takeIf { it.isNotBlank() }
                    ?: repo.resolveSubjectId(sheet, subject)
                if (!subjectId.isNullOrBlank()) topicId = repo.resolveTopicId(subjectId, subTopic).orEmpty()
            }
            if (topicId.isNotBlank()) loadQuestionsFromRoomByTopic(sheet, topicId, tag, 0)
            else loadQuestionsFromRoom(sheet, subject, subTopic, tag, 0)
        }
    }

    // ═════════════════════════════════════════════════════════
    // QBank Model Test — দেখো util/QBankModelTestEngine.kt
    // ═════════════════════════════════════════════════════════

    fun openQBankModelTest() {
        val cat = com.hanif.smartstudy.util.QBankCategory.selected
        _state.update {
            it.copy(isQBankMtZone = true, qbmtCategory = cat, qbmtPlan = null, qbmtError = null, qbmtLoading = true, qbmtKind = 0)
        }
        rebuildQBankMtPlan()
    }

    fun setQBankMtCategory(cat: String) {
        if (cat == _state.value.qbmtCategory) return
        _state.update { it.copy(qbmtCategory = cat, qbmtPlan = null, qbmtError = null, qbmtLoading = true) }
        rebuildQBankMtPlan()
    }

    fun setQBankMtCount(n: Int) {
        if (n == _state.value.qbmtCount) return
        _state.update { it.copy(qbmtCount = n, qbmtPlan = null, qbmtError = null, qbmtLoading = true) }
        rebuildQBankMtPlan()
    }

    /** "🔄 আবার বানান" — একই ক্যাটাগরি/সংখ্যায় নতুন র‍্যান্ডম সেট */
    fun regenerateQBankMt() {
        _state.update { it.copy(qbmtPlan = null, qbmtError = null, qbmtLoading = true) }
        rebuildQBankMtPlan()
    }

    private var qbmtJob: Job? = null

    private fun rebuildQBankMtPlan() {
        qbmtJob?.cancel()
        qbmtJob = viewModelScope.launch {
            try {
                val cat   = _state.value.qbmtCategory
                val count = _state.value.qbmtCount
                val pool  = withDerivedMcqs(loadQBankMtPool(cat))
                val attempted = repo.getAttemptedQuestionIds(StudyMode.QBANK.name)
                val wrong     = repo.getWrongQuestionIds(StudyMode.QBANK.name)
                val recent    = qbankMtStore.recentIds(cat)
                val plan = com.hanif.smartstudy.util.QBankModelTestEngine.generate(
                    category = cat, pool = pool, count = count,
                    attempted = attempted, wrong = wrong, recent = recent
                )
                _state.update { it.copy(qbmtPlan = plan, qbmtLoading = false, qbmtError = null) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("QuizVM", "rebuildQBankMtPlan failed: ${e.message}")
                _state.update { it.copy(qbmtLoading = false, qbmtError = "প্রশ্ন লোড করা যায়নি — ইন্টারনেট চেক করে আবার চেষ্টা করুন") }
            }
        }
    }

    /**
     * Written প্রশ্ন থেকে AI-বানানো MCQ Model Test পুলে যোগ করে।
     * ক্যাশে থাকলে AI ডাকে না; না থাকলে প্রতি rebuild-এ সর্বোচ্চ ১২টা নতুন তৈরি হয়
     * (যাচাই পাস করলেই ক্যাশে যায়)। API key না থাকলে পুল অপরিবর্তিত থাকে।
     */
    private suspend fun withDerivedMcqs(pool: List<QuestionItem>): List<QuestionItem> {
        val written = pool.filter { com.hanif.smartstudy.data.remote.DerivedMcqService.isConvertibleCandidate(it) }
        if (written.isEmpty()) return pool
        return pool + derivedItemsFor(written, generateMissing = true)
    }

    /**
     * Written প্রশ্নগুলোর জন্য যাচাই-পাস করা derived MCQ আইটেম।
     * generateMissing=false হলে শুধু ক্যাশ থেকে আসে (পেজিনেশনে AI ডাকা হয় না)।
     */
    private suspend fun derivedItemsFor(
        written: List<QuestionItem>,
        generateMissing: Boolean,
        limit: Int = 12,
        attempts: Int = 1,
        onProgress: ((Int, Int) -> Unit)? = null
    ): List<QuestionItem> {
        if (written.isEmpty()) return emptyList()
        // ── ক্যাশের পুরনো derived MCQ-ও নতুন নিয়মে যাচাই হয় (অপশনে প্রশ্ন নিজে/
        // "নির্দেশ:" থাকলে বাতিল) — বাতিল হলে আবার তৈরি হবে, খারাপটা আর দেখাবে না ──
        val cached = derivedMcqStore.getAll().toMutableMap().also { map ->
            written.forEach { q ->
                val d = map[q.id]
                if (d != null) {
                    val clean = com.hanif.smartstudy.data.remote.DerivedMcqService.sanitizeRemote(q, d)
                    if (clean == null) map.remove(q.id) else map[q.id] = clean
                }
            }
        }
        val skipped = derivedMcqStore.getSkipped().toMutableSet()
        fun resolvedCount() = written.count { it.id in cached || it.id in skipped }
        onProgress?.invoke(resolvedCount(), written.size)
        val keys = session.getAiApiKeys()
        if (generateMissing) {
            var round = 0
            while (round < attempts) {
                val missingAll = written.filter { it.id !in cached && it.id !in skipped }
                // API key না থাকলেও কারক নিয়মে লোকালি বানানো যায়
                val missing = (if (keys.hasAnyKey()) missingAll
                    else missingAll.filter { it.groupHeading.contains("কারক") }).take(limit)
                if (missing.isEmpty()) break
                // ── ব্যাচ-জেনারেশন (১ কলে ১০টা) — একক কলের চেয়ে অনেক দ্রুত; না-হওয়া অল্প কয়টা একক কলে ──
                val batch = com.hanif.smartstudy.data.remote.DerivedMcqService.generateBatch(missing, keys)
                if (batch.ok.isNotEmpty()) {
                    derivedMcqStore.putAll(batch.ok)
                    batch.ok.forEach { cached[it.sourceQuestionId] = it }
                    onProgress?.invoke(resolvedCount(), written.size)
                }
                val singles = batch.failed.filter { it.id !in cached && it.id !in skipped }
                val chunks = singles.chunked(2)
                chunks.forEachIndexed { chunkIdx, chunk ->
                    val chunkMade = mutableListOf<com.hanif.smartstudy.data.remote.DerivedMcq>()
                    val chunkSkipped = mutableListOf<String>()
                    coroutineScope {
                        chunk.map { q ->
                            async(Dispatchers.IO) {
                                q.id to com.hanif.smartstudy.data.remote.DerivedMcqService.generateResult(q, keys)
                            }
                        }.forEach { d ->
                            val (qid, result) = d.await()
                            when (result) {
                                is com.hanif.smartstudy.data.remote.DerivedMcqService.DeriveResult.Ok -> chunkMade.add(result.mcq)
                                com.hanif.smartstudy.data.remote.DerivedMcqService.DeriveResult.Skip -> chunkSkipped.add(qid)
                                com.hanif.smartstudy.data.remote.DerivedMcqService.DeriveResult.Retry -> Unit
                            }
                        }
                    }
                    if (chunkMade.isNotEmpty()) {
                        derivedMcqStore.putAll(chunkMade)
                        chunkMade.forEach { cached[it.sourceQuestionId] = it }
                    }
                    if (chunkSkipped.isNotEmpty()) {
                        derivedMcqStore.putSkipped(chunkSkipped)
                        skipped.addAll(chunkSkipped)
                    }
                    onProgress?.invoke(resolvedCount(), written.size)
                    if (chunkIdx < chunks.lastIndex) delay(250)
                }
                round++
                if (round < attempts && written.any { it.id !in cached && it.id !in skipped }) delay(1200)
            }
        }
        return written.mapNotNull { q -> cached[q.id]?.let { d ->
            com.hanif.smartstudy.data.remote.DerivedMcqService.toQuestionItem(q, d)
        } }
    }

    /**
     * পত্রের টেস্ট: বর্তমান পত্রের প্রশ্ন দিয়েই MCQ টেস্ট।
     * MCQ পত্রে আসল MCQ; Written পত্রে derived MCQ — একবার তৈরি হলে সেভ থাকে,
     * পরের বার AI ডাকা হয় না।
     */
    fun startPaperTest() {
        if (_state.value.paperTestLoading) return
        val paper = _state.value.questions
        if (paper.isEmpty()) return
        // ── Item 5: নতুন পত্রের টেস্ট — আগের টেস্টের হিস্ট্রি id মুছে যাক ──
        unsubmittedPaperHistoryId = null
        _state.update { it.copy(paperTestLoading = true, paperTestError = null, paperTestProgress = "প্রশ্ন তৈরি হচ্ছে...") }
        viewModelScope.launch {
            try {
                val realMcqs = paper.filter { q ->
                    q.isMcq() && !q.isGrouped() &&
                        listOf(q.optionA, q.optionB, q.optionC, q.optionD).count { it.isNotBlank() } >= 2
                }
                val written = paper.filter {
                    com.hanif.smartstudy.data.remote.DerivedMcqService.isConvertibleCandidate(it)
                }
                // ── ক্যাশ-ফার্স্ট: এই পত্রের টেস্ট একবার তৈরি হয়ে থাকলে দ্বিতীয়বার
                // নেটওয়ার্ক/AI ছাড়াই instant খুলবে — সব Written ক্যাশে/skip-এ থাকলে
                // remote fetch-ই করা হয় না ──
                val cachedIds = derivedMcqStore.getAll().keys + derivedMcqStore.getSkipped()
                val allCached = written.all { it.id in cachedIds }
                // Muse-বানানো প্রকাশিত derived MCQ থাকলে আগে সেগুলো — AI ডাকার দরকার পড়ে না
                val remote = if (allCached) emptyList()
                    else repo.fetchDerivedMcqsForPaper(paper.map { it.id })
                if (remote.isNotEmpty()) {
                    val byId = paper.associateBy { it.id }
                    val clean = remote.mapNotNull { d ->
                        byId[d.sourceQuestionId]?.let { q ->
                            com.hanif.smartstudy.data.remote.DerivedMcqService.sanitizeRemote(q, d)
                        }
                    }
                    if (clean.isNotEmpty()) derivedMcqStore.putAll(clean)
                }
                // ── Fix 8 (গতি): ক্যাশ-ফার্স্ট — derived MCQ ক্যাশে/CDN-এ থাকলে AI একদমই ডাকা হয় না;
                // কিছু বাকি থাকলে সর্বোচ্চ ৮ সেকেন্ড AI-র জন্য অপেক্ষা, তারপর যা তৈরি হয়েছে তাই দিয়ে
                // টেস্ট শুরু (আংশিক ব্যাচ আগেই স্টোরে সেভ হয়ে যায়, তাই পরের বার আরও দ্রুত খুলবে) ──
                val derived = withTimeoutOrNull(8000) {
                    derivedItemsFor(
                        written, generateMissing = true, limit = Int.MAX_VALUE, attempts = 1,
                        onProgress = { done, total ->
                            _state.update { it.copy(paperTestProgress = "প্রশ্ন তৈরি হচ্ছে... $done/$total") }
                        }
                    )
                } ?: derivedItemsFor(written, generateMissing = false, limit = Int.MAX_VALUE, attempts = 1)
                val testQs = mergeDerived(realMcqs, derived).map {
                    it.copy(answerState = AnswerState.Unanswered)
                }
                if (testQs.isEmpty()) {
                    _state.update {
                        it.copy(paperTestLoading = false, paperTestProgress = null,
                            paperTestError = "এই পত্রের টেস্টের প্রশ্ন তৈরি করা যায়নি — API সেট আছে কিনা দেখুন")
                    }
                    return@launch
                }
                val title = "পত্রের টেস্ট (${testQs.size} প্রশ্ন)"
                _state.update {
                    it.copy(
                        paperTestReturn = paper,
                        paperTestLoading = false, paperTestError = null, paperTestProgress = null,
                        isQBankMtZone = false, mode = StudyMode.QBANK,
                        questions = testQs, totalQuestions = testQs.size, currentPage = 0,
                        isQuizActive = true, showResult = false, result = null, answeredCount = 0,
                        activeQBankMt = com.hanif.smartstudy.util.QBankModelTestEngine.Active(
                            category = "PAPER", requested = testQs.size, title = title,
                            questionIds = testQs.map { q -> q.id }
                        )
                    )
                }
                startTimer(testQs.size)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("QuizVM", "startPaperTest failed: ${e.message}")
                _state.update {
                    it.copy(paperTestLoading = false, paperTestProgress = null,
                        paperTestError = "টেস্ট তৈরি করা যায়নি — ইন্টারনেট দেখে আবার চেষ্টা করুন")
                }
            }
        }
    }

    /** Quiz টপিকের জন্য একই topicId-র QBank Written থেকে derived MCQ */
    private suspend fun quizTopicDerivedMcqs(topicId: String, tag: String, generateMissing: Boolean): List<QuestionItem> {
        if (topicId.isBlank()) return emptyList()
        try {
            topicId.split(",").forEach { repo.cacheNextTopicBatch("QBank", it.trim()) }
        } catch (e: Exception) {
            Log.w("QuizVM", "QBank topic cache failed (offline?): ${e.message}")
        }
        val written = topicId.split(",")
            .flatMap { repo.getRoomAllQuestionsByTopic("QBank", it.trim(), tag) }
            .distinctBy { it.id }
            .filter { com.hanif.smartstudy.data.remote.DerivedMcqService.isConvertibleCandidate(it) }
        return derivedItemsFor(written, generateMissing)
    }

    /** টেক্সট-ভিত্তিক পুরনো পাথের জন্য subject/subTopic মিলিয়ে ক্যাশের derived MCQ */
    private suspend fun quizTextDerivedMcqs(subject: String, subTopic: String, tag: String): List<QuestionItem> {
        val written = repo.getRoomAllQuestions("QBANK", subject, subTopic, tag)
            .filter { com.hanif.smartstudy.data.remote.DerivedMcqService.isConvertibleCandidate(it) }
        return derivedItemsFor(written, generateMissing = false)
    }

    /**
     * টপিকের প্রশ্নের ক্রম: সঠিক-উত্তর-দেওয়া (mastered) নিচে — আগের নিয়ম; তার ভেতরে
     * Quiz-এ সর্বশেষ যোগ করা প্রশ্ন সবার আগে (নতুন → পুরনো, মালিকের নিয়ম 2026-12-10)।
     * গ্রুপ-প্রশ্ন (groupId) একসাথে থাকে, ভেতরে subIndex ক্রমে। Study/QBank-এ আগের ক্রমই
     * (Study নোটের ধারাবাহিকতা, QBank প্রশ্নপত্রের আসল ক্রম নষ্ট করা যাবে না)।
     */
    private fun sortTopicQuestions(items: List<QuestionItem>): List<QuestionItem> {
        val mode = _state.value.mode
        // ── গতি: isMastered() প্রতিটা প্রশ্নে prefs থেকে ২টা বড় set (progress /
        // wrong_q_ids) পড়ত — আর compareBy-র comparator প্রতি তুলনায় সেটা ডাকত,
        // ফলে পুরো set বারবার কপি হতো। এখন set দুটো একবার snapshot নিয়ে
        // isMastered-এর মতোই লজিকে sort করা হয় (ফলাফল একই) ──
        val progressSet = prefs.getStringSet("progress", emptySet()) ?: emptySet()
        val wrongSet = prefs.getStringSet("wrong_q_ids", emptySet()) ?: emptySet()
        fun mastered(q: QuestionItem): Boolean {
            if (q.id.isBlank()) return false
            return progressSet.contains("${mode.name}:${q.id}") &&
                !wrongSet.contains("${sheetNameFor(mode)}:${q.id}")
        }
        if (mode != StudyMode.QUIZ) {
            return items.sortedBy { mastered(it) || it.isStudyDone }
        }
        val groupRank = HashMap<String, Long>()
        for (q in items) if (q.groupId.isNotBlank()) {
            val r = com.hanif.smartstudy.util.AddedOrder.questionRank(q.id)
            if (r > (groupRank[q.groupId] ?: 0L)) groupRank[q.groupId] = r
        }
        fun rank(q: QuestionItem): Long =
            if (q.groupId.isNotBlank()) groupRank[q.groupId] ?: 0L
            else com.hanif.smartstudy.util.AddedOrder.questionRank(q.id)
        return items.sortedWith(
            compareBy<QuestionItem> { mastered(it) || it.isStudyDone }
                .thenByDescending { rank(it) }
                .thenBy { it.subIndex }
        )
    }

    /** আসল Quiz প্রশ্নের সাথে derived MCQ মিশিয়ে ডুপ্লিকেট বাদ */
    private fun mergeDerived(base: List<QuestionItem>, derived: List<QuestionItem>): List<QuestionItem> {
        if (derived.isEmpty()) return base
        fun key(q: QuestionItem) = (q.question + "|" + q.answer).lowercase()
            .replace(Regex("[\\s\\p{P}]+"), "")
        val seen = base.map { key(it) }.toMutableSet()
        return base + derived.filter { seen.add(key(it)) }
    }

    /** ক্যাটাগরির (বিসিএস/প্রাথমিক/...) সব পদবী-প্রতিষ্ঠানের linked প্রশ্ন একসাথে — Room-এ না থাকলে টার্গেটেড fetch */
    private suspend fun loadQBankMtPool(category: String): List<QuestionItem> {
        qbmtPoolCache[category]?.let { return it }
        if (_state.value.qbankPosts.isEmpty()) rebuildQBankPosts()
        val matchingPosts = _state.value.qbankPosts
            .filter { com.hanif.smartstudy.util.QBankCategory.matches(listOf(it.name) + it.subTopics.map { st -> st.paperInst.ifBlank { st.name } }.distinct(), category) }
        var ids = matchingPosts
            .flatMap { e -> e.subTopics.flatMap { it.linkedQuestionIds } }
            .distinct()
        if (ids.isEmpty()) {
            // ── QBank ইনডেক্স+শার্ড (ধাপ ১): ইনডেক্স-বিল্ড এন্ট্রিতে
            // linkedQuestionIds খালি — মিলে যাওয়া পদগুলোর appearance Room
            // থেকে পড়ে ID জোগাড় করো (শুধু মডেল টেস্ট খুললেই, তালিকা নয়)। ──
            ids = matchingPosts.flatMap { post ->
                try { repo.getRoomAppearancesForPost(post.subjectId) } catch (e: Exception) { emptyList() }
            }.map { it.questionId }.distinct()
        }
        if (ids.isEmpty()) return emptyList()
        repo.ensureRoomQuestionsByIds(StudyMode.QBANK.name, ids)
        val user = session.getCurrentUser().withQuizOwnAudience(StudyMode.QBANK)
        val tag  = com.hanif.smartstudy.util.AudienceFilter.audienceGroupOf(user)
            .let { t -> if (user?.isAdmin() == true) quizAdminTag(user, StudyMode.QBANK).ifBlank { t } else t }
        val items = repo.getRoomQuestionsByIds(StudyMode.QBANK.name, ids, tag)
        qbmtPoolCache[category] = items
        return items
    }

    /** "▶ শুরু করুন" — preview-তে দেখানো ঠিক সেই প্রশ্ন-সেট দিয়েই টেস্ট শুরু */
    fun startQBankMt() {
        val plan = _state.value.qbmtPlan ?: return
        if (plan.questions.isEmpty()) return
        val bookmarks = _state.value.bookmarkedIds
        val qs = plan.questions.map {
            it.copy(answerState = AnswerState.Unanswered, isBookmarked = bookmarks.contains(it.id), isWeakTopic = isWeak(it.subTopic))
        }
        val title = "মডেল টেস্ট — ${plan.category} (${qs.size} প্রশ্ন)"
        _state.update {
            it.copy(
                isQBankMtZone = false, mode = StudyMode.QBANK,
                questions = qs, totalQuestions = 0, currentPage = 0,
                isQuizActive = true, showResult = false, result = null, answeredCount = 0,
                navPath = NavPath("Model Test", "${plan.category} · ${qs.size}"),
                activeQBankMt = com.hanif.smartstudy.util.QBankModelTestEngine.Active(
                    category = plan.category, requested = plan.requested, title = title, questionIds = qs.map { q -> q.id }
                )
            )
        }
        startTimer(qs.size)
    }

    /** রেজাল্ট থেকে "আবার চেষ্টা" — একই প্রশ্ন-সেট আবার (উত্তর রিসেট) */
    // ═════════ লিখিত মডেল টেস্ট ═════════
    private var wmtJob: Job? = null
    private var wmtPoolCache: List<QuestionItem>? = null

    /** MCQ | লিখিত ট্যাব বদল */
    fun setQBankMtKind(kind: Int) {
        if (kind == _state.value.qbmtKind) return
        qbmtJob?.cancel(); wmtJob?.cancel()
        _state.update { it.copy(qbmtKind = kind, qbmtError = null, qbmtLoading = false) }
        if (kind == 1) {
            if (_state.value.wmtPlan == null) generateWrittenMt()
        } else if (_state.value.qbmtPlan == null) {
            _state.update { it.copy(qbmtLoading = true) }
            rebuildQBankMtPlan()
        }
    }

    fun setWrittenMtCount(n: Int) {
        if (n == _state.value.wmtCount) return
        _state.update { it.copy(wmtCount = n) }
        generateWrittenMt()
    }

    /** "🔄 আবার বানান" — নতুন র‍্যান্ডম পেপার */
    fun regenerateWrittenMt() = generateWrittenMt()

    private fun generateWrittenMt() {
        wmtJob?.cancel()
        _state.update { it.copy(wmtPlan = null, qbmtError = null, qbmtLoading = true) }
        wmtJob = viewModelScope.launch {
            try {
                val pool   = loadWrittenMtPool()
                val recent = qbankMtStore.recentIds(com.hanif.smartstudy.util.WrittenModelTestEngine.CATEGORY_KEY)
                val count  = _state.value.wmtCount
                val plan = withContext(Dispatchers.Default) {
                    com.hanif.smartstudy.util.WrittenModelTestEngine.generate(pool, count, recent)
                }
                _state.update { it.copy(wmtPlan = plan, qbmtLoading = false, qbmtError = null) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("QuizVM", "generateWrittenMt failed: ${e.message}")
                _state.update { it.copy(qbmtLoading = false, qbmtError = "লিখিত প্রশ্ন আনতে সমস্যা হয়েছে। ইন্টারনেট দেখে আবার চেষ্টা করুন।") }
            }
        }
    }

    /** সব QBank-এর লিখিত প্রশ্ন (ক্যাটাগরি নির্বিশেষে — লিখিত প্রায় সবই চাকরির পদবীতে)। Room-এ না থাকলে ১২০টা করে ব্যাচে আনা হয়
     *  (এক URL-এ ১২০০+ আইডি গেলে GAS ফেল করে) */
    private suspend fun loadWrittenMtPool(): List<QuestionItem> {
        wmtPoolCache?.let { return it }
        repo.syncExamAppearances()
        val ids = repo.getQBankTypeMap().filterValues { it }.keys.toList()
        if (ids.isEmpty()) return emptyList()
        ids.chunked(120).forEach { part -> repo.ensureRoomQuestionsByIds(StudyMode.QBANK.name, part) }
        val user = session.getCurrentUser().withQuizOwnAudience(StudyMode.QBANK)
        val tag  = com.hanif.smartstudy.util.AudienceFilter.audienceGroupOf(user)
            .let { t -> if (user?.isAdmin() == true) quizAdminTag(user, StudyMode.QBANK).ifBlank { t } else t }
        val items = ids.chunked(400).flatMap { part -> repo.getRoomQuestionsByIds(StudyMode.QBANK.name, part, tag) }
        if (items.isNotEmpty()) wmtPoolCache = items
        return items
    }

    /** "▶ শুরু" — তৈরি পেপার লিখিত এক্সাম-পেপার স্ক্রিনে (উত্তর প্রথমে লুকানো) */
    fun startWrittenMt() {
        val plan = _state.value.wmtPlan ?: return
        if (plan.questions.isEmpty()) return
        val bookmarks = _state.value.bookmarkedIds
        val qs = plan.questions.map { it.copy(answerState = AnswerState.Unanswered, isBookmarked = bookmarks.contains(it.id)) }
        viewModelScope.launch {
            qbankMtStore.addRecent(com.hanif.smartstudy.util.WrittenModelTestEngine.CATEGORY_KEY, qs.map { it.id })
        }
        timerJob?.cancel()
        _state.update {
            it.copy(
                isQBankMtZone = false, mode = StudyMode.QBANK,
                questions = qs, totalQuestions = 0, currentPage = 0,
                isQuizActive = false, showResult = false, result = null, answeredCount = 0, timerSec = 0,
                navPath = NavPath("Model Test", "লিখিত · ${qs.size}"),
                activeQBankMt = com.hanif.smartstudy.util.QBankModelTestEngine.Active(
                    category = com.hanif.smartstudy.util.WrittenModelTestEngine.CATEGORY_KEY,
                    requested = plan.requested, title = "লিখিত মডেল টেস্ট (${qs.size}টি প্রশ্ন)", questionIds = qs.map { q -> q.id }
                )
            )
        }
    }

    fun retryQBankMt() {
        if (_state.value.qbmtPlan == null) return
        _state.update { it.copy(showResult = false, result = null, activeQBankMt = null) }
        startQBankMt()
    }

    fun setPendingMcqAnswer(questionId: String, option: Int) {
        _state.update { it.copy(pendingMcqSelections = it.pendingMcqSelections + (questionId to option)) }
        sessionAnsweredIds.add(questionId)
        if (_state.value.mode == StudyMode.QBANK) {
            val q = _state.value.questions.firstOrNull { it.id == questionId }
            if (q != null) {
                val selectedText = when (option) {
                    1 -> q.optionA; 2 -> q.optionB; 3 -> q.optionC; 4 -> q.optionD; else -> ""
                }
                val correctIdx = q.correctOptionIndex()
                val isCorrect = if (correctIdx in 1..4) option == correctIdx
                    else selectedText.trim().equals(resolveCorrectText(q).trim(), ignoreCase = true)
                com.hanif.smartstudy.util.QBankPaperProgressStore.saveAnswer(
                    getApplication<Application>(), questionId, option, isCorrect)
            }
        }
        // ── Item 7: শেষ প্রশ্নের উত্তর জমা হলেই (সব উত্তর দেওয়া থাকলে) রেজাল্ট ──
        val localIdx = _state.value.questions.indexOfFirst { it.id == questionId }
        if (localIdx >= 0) maybeAutoSubmitOnLastAnswer(localIdx)
    }

    // ═════════ QBank টপিক টেস্ট ═════════

    /** QBank → টপিক টেস্ট জোন খোলা — বিষয়+টপিক তালিকা reference-টেবিল থেকে (ডাউনলোড ছাড়াই) */
    fun openQBankTopicTest() {
        _state.update { it.copy(mode = StudyMode.QBANK, isQBankTopicTestZone = true, navPath = NavPath(), qbttLoading = true, qbttError = null) }
        viewModelScope.launch {
            try {
                val subjects = repo.getRoomSubjectsRefBySheet("QBank")
                val bySubject = repo.getRoomTopicsRef()
                    .filter { it.rowCountQbank > 0 }
                    .groupBy { it.subjectId }
                val list = subjects.mapNotNull { s ->
                    val ts = (bySubject[s.subjectId] ?: emptyList())
                        .sortedBy { it.sortOrder }
                        .map { QBankTopicEntry(it.topicId, it.name, it.rowCountQbank) }
                    if (ts.isEmpty()) null else QBankTopicSubject(s.subjectId, s.name, ts)
                }
                _state.update { it.copy(qbttSubjects = list, qbttLoading = false) }
            } catch (e: Exception) {
                Log.w("QuizVM", "openQBankTopicTest failed: ${e.message}")
                _state.update { it.copy(qbttLoading = false, qbttError = "টপিক তালিকা আনতে সমস্যা হয়েছে। ইন্টারনেট দেখে আবার চেষ্টা করুন।") }
            }
        }
    }

    fun closeQBankTopicTestZone() {
        _state.update {
            it.copy(isQBankTopicTestZone = false, qbttSelectedSubjectId = null, qbttSelectedTopicId = null,
                    qbttMcqCount = 0, qbttError = null)
        }
    }

    fun setQBankTopicTestLength(n: Int) {
        _state.update { it.copy(qbttLength = n) }
    }

    /** সেটআপে বাছা টপিক ছেড়ে আবার টপিক-তালিকায় ফেরা (জোন বন্ধ না করে) */
    fun clearQBankTopicTestTopic() {
        _state.update { it.copy(qbttSelectedTopicId = null, qbttSelectedSubjectId = null, qbttMcqCount = 0, qbttError = null) }
    }

    /** QBank টপিকের audience tag — লিখিত মডেল টেস্টের (loadWrittenMtPool) মতোই */
    private suspend fun qbankAudienceTag(): String {
        val user = session.getCurrentUser().withQuizOwnAudience(StudyMode.QBANK)
        return com.hanif.smartstudy.util.AudienceFilter.audienceGroupOf(user)
            .let { t -> if (user?.isAdmin() == true) quizAdminTag(user, StudyMode.QBANK).ifBlank { t } else t }
    }

    /** টপিক বাছাই — MCQ সংখ্যা জানতে (Room-এ না থাকলে) টপিকটা আগে ক্যাশে নামানো হয় */
    fun selectQBankTopicTestTopic(subjectId: String, subjectName: String, topicId: String, topicName: String) {
        _state.update {
            it.copy(qbttSelectedSubjectId = subjectId, qbttSelectedSubjectName = subjectName,
                    qbttSelectedTopicId = topicId, qbttSelectedTopicName = topicName,
                    qbttLoading = true, qbttError = null, qbttMcqCount = 0)
        }
        viewModelScope.launch {
            try {
                val tag = qbankAudienceTag()
                var mcqs = repo.getRoomAllQuestionsByTopic("QBank", topicId, tag).filter { it.isMcq() }
                if (mcqs.isEmpty()) {
                    // Room-এ এখনো নেই — CDN থেকে এই টপিকটা নামাও, তারপর আবার দেখো
                    repo.cacheNextTopicBatch("QBank", topicId)
                    mcqs = repo.getRoomAllQuestionsByTopic("QBank", topicId, tag).filter { it.isMcq() }
                }
                if (mcqs.isEmpty()) {
                    _state.update { it.copy(qbttLoading = false, qbttError = "এই টপিকে এখনো কোনো MCQ প্রশ্ন পাওয়া যায়নি।") }
                } else {
                    _state.update { it.copy(qbttLoading = false, qbttMcqCount = mcqs.size, qbttLength = minOf(_state.value.qbttLength, mcqs.size)) }
                }
            } catch (e: Exception) {
                Log.w("QuizVM", "selectQBankTopicTestTopic failed: ${e.message}")
                _state.update { it.copy(qbttLoading = false, qbttError = "প্রশ্ন আনতে সমস্যা হয়েছে। ইন্টারনেট দেখে আবার চেষ্টা করুন।") }
            }
        }
    }

    /** "▶ শুরু" — বাছা টপিকের MCQ সিরিয়ালি (Room ORDER BY fbKey = শিটের ক্রম) */
    fun startQBankTopicTest() {
        val st = _state.value
        val topicId = st.qbttSelectedTopicId ?: return
        if (st.qbttMcqCount <= 0) return
        viewModelScope.launch {
            try {
                val tag = qbankAudienceTag()
                val mcqs = repo.getRoomAllQuestionsByTopic("QBank", topicId, tag).filter { it.isMcq() }
                if (mcqs.isEmpty()) {
                    _state.update { it.copy(qbttError = "এই টপিকে এখনো কোনো MCQ প্রশ্ন পাওয়া যায়নি।") }
                    return@launch
                }
                val take = if (st.qbttLength <= 0) mcqs.size else minOf(st.qbttLength, mcqs.size)
                val bookmarks = _state.value.bookmarkedIds
                val qs = mcqs.take(take).map {
                    it.copy(answerState = AnswerState.Unanswered, isBookmarked = bookmarks.contains(it.id), isWeakTopic = isWeak(it.subTopic))
                }
                _state.update {
                    it.copy(
                        isQBankTopicTestZone = false, mode = StudyMode.QBANK,
                        questions = qs, totalQuestions = 0, currentPage = 0,
                        isQuizActive = true, showResult = false, result = null, answeredCount = 0,
                        navPath = NavPath(st.qbttSelectedSubjectName, "${st.qbttSelectedTopicName} · টপিক টেস্ট"),
                        activeQBankTopicTest = QBankTopicTestActive(
                            subjectId = st.qbttSelectedSubjectId ?: "", subjectName = st.qbttSelectedSubjectName,
                            topicId = topicId, topicName = st.qbttSelectedTopicName,
                            requested = take, questionIds = qs.map { q -> q.id }
                        )
                    )
                }
                startTimer(qs.size)
            } catch (e: Exception) {
                Log.w("QuizVM", "startQBankTopicTest failed: ${e.message}")
                _state.update { it.copy(qbttError = "টেস্ট শুরু করতে সমস্যা হয়েছে। আবার চেষ্টা করুন।") }
            }
        }
    }

    /** ResultModal-এর "আবার চেষ্টা" — একই টপিক, একই দৈর্ঘ্যে আবার */
    fun retryQBankTopicTest() {
        val active = _state.value.activeQBankTopicTest ?: return
        _state.update { it.copy(showResult = false, result = null, activeQBankTopicTest = null) }
        _state.update {
            it.copy(qbttSelectedTopicId = active.topicId, qbttSelectedTopicName = active.topicName,
                    qbttSelectedSubjectId = active.subjectId, qbttSelectedSubjectName = active.subjectName,
                    qbttLength = active.requested, qbttMcqCount = active.questionIds.size)
        }
        startQBankTopicTest()
    }

    /** "ভুলগুলো আবার দিন" — শুধু ভুল হওয়া প্রশ্নগুলো দিয়ে নতুন টেস্ট */
    fun retryQBankTopicTestWrongOnly() {
        val result = _state.value.result ?: return
        val active = _state.value.activeQBankTopicTest ?: return
        // reviewItems-এর number = প্রশ্নের ক্রম (1-based) — সেটা দিয়েই মেলানো হয়
        // (ResultReviewItem-এ আলাদা id নেই; প্রশ্নের লেখা দিয়ে মেলালে একই লেখার
        // দুটো প্রশ্ন গুলিয়ে যেত)।
        val wrongNumbers = result.reviewItems.filter { it.status == "wrong" }.map { it.number }.toSet()
        if (wrongNumbers.isEmpty()) return
        val qs = _state.value.questions.filterIndexed { idx, _ -> (idx + 1) in wrongNumbers }
            .map { it.copy(answerState = AnswerState.Unanswered) }
        if (qs.isEmpty()) return
        _state.update {
            it.copy(showResult = false, result = null, questions = qs, totalQuestions = 0, currentPage = 0,
                    isQuizActive = true, answeredCount = 0,
                    activeQBankTopicTest = active.copy(requested = qs.size, questionIds = qs.map { q -> q.id }))
        }
        startTimer(qs.size)
    }

    /** ResultModal-এর "আবার চেষ্টা" — Model Test হলে একই টেস্ট আবার শুরু করে */
    fun retryModelTest() {
        val mt = _state.value.activeModelTest ?: return
        val type = _state.value.activeModelTestType ?: (if (mt.type == "both") "mcq" else mt.type)
        startModelTest(mt, type)
    }

    /** Mock Test রেজাল্ট স্ক্রিন থেকে "আবার দাও" — আগের mockConfig (selectedTopics/limit)
     *  দিয়েই নতুন করে র‍্যান্ডম প্রশ্ন সেট শুরু হবে। */
    fun retryMock() {
        startMock()
    }

    /**
     * @param mode Home থেকে Quiz/QBank ট্যাব প্রথমবার ভিজিট না করেই সরাসরি Mock Test
     * খোলা হলে এই ViewModel এর state.mode তখনো ডিফল্ট (QUIZ) থাকতে পারে। সেক্ষেত্রে
     * CoreScreen এর mode-sync LaunchedEffect (state.mode != mode হলে setMode() কল করে)
     * পরে গিয়ে এই isMockZone=true ফ্ল্যাগটা রিসেট করে ফেলত (setMode সবসময় isMockZone=false
     * করে দেয়)। তাই এখানেই mode সেট করে দেওয়া হচ্ছে যাতে LaunchedEffect এর শর্ত মিলে যায়
     * এবং setMode() আর কল না হয়।
     */
    fun openMockZone(mode: StudyMode = _state.value.mode) {
        _state.update { it.copy(mode = mode, isMockZone = true, navPath = NavPath()) }
        viewModelScope.launch {
            val content = (repo.getContent() as? DataState.Success)?.data ?: AppContent()
            rebuildSubjects(content, mode, forMock = true)
        }
    }

    /**
     * রুটিন থেকে "এখন টেস্ট দাও" — নির্দিষ্ট subject/subTopic এর উপর সরাসরি
     * Mock Test শুরু করো। subTopic ফাঁকা থাকলে ওই subject এর সব subTopic
     * সিলেক্ট হবে।
     */
    fun startInstantTestFor(subject: String, subTopic: String, limit: Int = 10) {
        viewModelScope.launch {
            val content = (repo.getContent() as? DataState.Success)?.data ?: AppContent()
            rebuildSubjects(content, _state.value.mode, forMock = true)

            val subjectEntry = _state.value.subjects.find { it.name == subject }
            val keys = if (subTopic.isNotBlank()) {
                listOf("$subject||$subTopic")
            } else if (subjectEntry?.subTopics?.isNotEmpty() == true) {
                subjectEntry.subTopics.map { "$subject||${it.name}" }
            } else {
                // এই বিষয়ে কোনো SubTopic নেই — সরাসরি subject-ভিত্তিক প্রশ্ন (subTopic ফাঁকা)
                listOf("$subject||")
            }

            _state.update {
                it.copy(
                    isMockZone = true,
                    navPath    = NavPath(),
                    mockConfig = it.mockConfig.copy(
                        selectedTopics = keys,
                        questionLimit  = limit
                    )
                )
            }
            startMock()
        }
    }

    fun toggleMockTopic(key: String) {
        val current = _state.value.mockConfig.selectedTopics.toMutableList()
        if (current.contains(key)) current.remove(key) else current.add(key)
        _state.update { it.copy(mockConfig = it.mockConfig.copy(selectedTopics = current)) }
    }

    fun setMockLimit(n: Int) {
        _state.update { it.copy(mockConfig = it.mockConfig.copy(questionLimit = n)) }
    }

    fun startMock() {
        viewModelScope.launch {
            // ── লোকাল থেকে প্রশ্ন নেওয়া নিশ্চিত করা ──
            // repo.getContent() নিজে আগে memory cache / disk cache চেক করে, কিন্তু Home
            // থেকে সরাসরি Mock Test শুরু করলে (Quiz/QBank ট্যাব কখনো ভিজিট না করেই) কোনো
            // মুহূর্তে cache miss হলে খালি AppContent() পড়ে যেতে পারত। তাই এখানে আগে
            // shared memory cache (ContentRepository.getMemCache()) সরাসরি চেক করি —
            // সেটা থাকলে নেটওয়ার্ক/সাসপেন্ড কল ছাড়াই তাৎক্ষণিক লোকাল ডেটা পাওয়া যায়।
            val content = com.hanif.smartstudy.data.repository.ContentRepository.getMemCache()
                ?: (repo.getContent() as? DataState.Success)?.data
                ?: AppContent()
            val cfg     = _state.value.mockConfig
            val mode    = _state.value.mode
            val pool    = when (mode) {
                StudyMode.QUIZ  -> content.quiz.map  { QuestionItem.fromQuizItem(it) }
                StudyMode.QBANK -> content.qbank.map { QuestionItem.fromQBankItem(it) }
                StudyMode.STUDY -> content.study.map { QuestionItem.fromStudyItem(it) }
            }
            val filtered = if (cfg.selectedTopics.isEmpty()) pool
            else pool.filter { q ->
                cfg.selectedTopics.any { key ->
                    val parts = key.split("||")
                    q.subject == parts.getOrNull(0) && q.subTopic == parts.getOrNull(1)
                }
            }
            val questions = filtered.shuffled().take(cfg.questionLimit)
                .map { it.copy(isWeakTopic = isWeak(it.subTopic)) }
            _state.update {
                it.copy(isMockZone = false, questions = questions, isQuizActive = true,
                        totalQuestions = 0,
                        showResult = false, result = null, answeredCount = 0,
                        // NOTE: আগে এখানে NavPath("Mock Test") (শুধু subject, subTopic=null)
                        // ব্যবহার হতো — NavPath.depth() তখন 1 হতো, ফলে CoreScreen ভুলবশত
                        // SubTopicListScreen দেখাত (প্রশ্ন লিস্ট না দেখিয়ে "0 টি অধ্যায়" খালি স্ক্রিন)।
                        // subject+subTopic দুটোই সেট করে depth()==2 নিশ্চিত করা হলো যাতে
                        // QuestionListScreen সঠিকভাবে রেন্ডার হয়।
                        navPath = NavPath("Mock Test", "প্রশ্ন"))
            }
            startTimer(questions.size)
        }
    }

    // ── FIX ("পরের পেজে উত্তর ক্লিক করলে কিছু হয় না" বাগ): QuestionListScreen.kt
    // সবসময় globalIdx (= pageOffset + localIdx, পুরো লিস্টের সূচক) পাঠায় answerMcq/
    // answerWritten/answerWrittenSelfGrade/reportQuestion-এ। কিন্তু _state.value.questions
    // এ শুধু বর্তমান পেজের প্রশ্ন থাকে (goToPage()/loadQuestionsFromRoom...() প্রতিবার
    // পুরো লিস্ট বর্তমান পেজ দিয়ে replace করে দেয়, PAGE_SIZE=50 আইটেম)। ১ম পেজে
    // pageOffset=0 বলে globalIdx == localIdx মিলে যায়, তাই কাজ করে — কিন্তু ২য়+ পেজে
    // globalIdx (৫০+) বর্তমান পেজের লিস্টের bound-এর বাইরে চলে যায়, getOrNull(...)
    // null রিটার্ন করে, ফাংশন চুপচাপ কিছু না করেই রিটার্ন করে। এখন globalIdx-কে
    // currentPage*PAGE_SIZE বাদ দিয়ে বর্তমান পেজের লোকাল ইনডেক্সে কনভার্ট করা হচ্ছে। ──
    private fun toLocalPageIndex(globalIdx: Int): Int =
        globalIdx - _state.value.currentPage * PAGE_SIZE

    fun answerMcq(questionIndex: Int, selectedOption: Int) {
        val localIdx = toLocalPageIndex(questionIndex)
        val questions = _state.value.questions.toMutableList()
        val q = questions.getOrNull(localIdx) ?: return
        if (q.answerState !is AnswerState.Unanswered) return
        val selectedText = when (selectedOption) {
            1 -> q.optionA; 2 -> q.optionB; 3 -> q.optionC; 4 -> q.optionD; else -> ""
        }
        val correctIdx = q.correctOptionIndex()
        val isCorrect = if (correctIdx in 1..4) selectedOption == correctIdx
            else selectedText.trim().equals(resolveCorrectText(q).trim(), ignoreCase = true)
        questions[localIdx] = q.copy(answerState = AnswerState.McqSelected(selectedOption, isCorrect))
        _state.update { it.copy(questions = questions, answeredCount = it.answeredCount + 1) }
        _feedbackEvent.value = isCorrect
        sessionAnsweredIds.add(q.id)
        // পত্রের উত্তর সাথে সাথে save — app বন্ধ করলেও থাকে, আবার খুললে ক্রমে বসে
        if (_state.value.mode == StudyMode.QBANK) {
            com.hanif.smartstudy.util.QBankPaperProgressStore.saveAnswer(
                getApplication<Application>(), q.id, selectedOption, isCorrect)
        }
        recordAnswerProgress(q, isCorrect, _state.value.mode)
        viewModelScope.launch {
            if (isCorrect) {
                removeWrongQIdByMode(q.id, _state.value.mode)   // সঠিক হলে remove
                // STUDY mode এ per-answer XP award — QUIZ mode এ submitQuiz() এ bulk award হয় (double নয়)
                if (_state.value.mode == StudyMode.STUDY) {
                    session.getCurrentUser()?.phone?.let { phone ->
                        repo.awardXp(phone, XP_PER_CORRECT_MCQ)
                    }
                }
            } else {
                saveWeakTopic(q.subject, q.subTopic)
                saveWrongQId(q.id, _state.value.mode)     // ভুল হলে save
            }
        }
        // ── Item 7: শেষ প্রশ্নের উত্তর দিলেই (সব উত্তর দেওয়া থাকলে) রেজাল্ট ──
        maybeAutoSubmitOnLastAnswer(localIdx)
    }

    /**
     * Model Test-এর Written প্রশ্নের জন্য — টাইপ করে উত্তর মেলানোর বদলে "উত্তর দেখুন"
     * বাটনে আসল উত্তর দেখানো হয়, তারপর ইউজার নিজেই "ঠিক পেরেছি"/"ভুল হয়েছে" বেছে নেয়।
     * এখানে সরাসরি AnswerState.WrittenSubmitted ব্যবহার করা হচ্ছে (userText খালি, matchPct
     * 100/0) — তাতে submitQuiz() এ MCQ-র মতোই correct/wrong গণনা হয়ে যায়, ফলে একই মডেল
     * টেস্টে MCQ ও Written প্রশ্ন মিশিয়ে দিলেও রেজাল্ট ঠিকভাবে হিসাব হয়।
     */
    fun answerWrittenSelfGrade(questionIndex: Int, isCorrect: Boolean) {
        val localIdx = toLocalPageIndex(questionIndex)
        val questions = _state.value.questions.toMutableList()
        val q = questions.getOrNull(localIdx) ?: return
        if (q.answerState !is AnswerState.Unanswered) return
        questions[localIdx] = q.copy(
            answerState = AnswerState.WrittenSubmitted(userText = "", matchPct = if (isCorrect) 100 else 0, isCorrect = isCorrect)
        )
        _state.update { it.copy(questions = questions, answeredCount = it.answeredCount + 1) }
        _feedbackEvent.value = isCorrect
        sessionAnsweredIds.add(q.id)
        if (_state.value.mode == StudyMode.QBANK) {
            com.hanif.smartstudy.util.QBankPaperProgressStore.saveAnswer(
                getApplication<Application>(), q.id, 0, isCorrect)
        }
        recordAnswerProgress(q, isCorrect, _state.value.mode)
        viewModelScope.launch {
            if (isCorrect) {
                removeWrongQIdByMode(q.id, _state.value.mode)
            } else {
                saveWeakTopic(q.subject, q.subTopic)
                saveWrongQId(q.id, _state.value.mode)
            }
        }
        // ── Item 7: শেষ প্রশ্নের উত্তর দিলেই (সব উত্তর দেওয়া থাকলে) রেজাল্ট ──
        maybeAutoSubmitOnLastAnswer(localIdx)
    }

    fun answerWritten(questionIndex: Int, userText: String): Int {
        val localIdx = toLocalPageIndex(questionIndex)
        val questions = _state.value.questions.toMutableList()
        val q = questions.getOrNull(localIdx) ?: return 0

        // ── Model Test-এর written প্রশ্নে auto-match হয় না — শুধু রেকর্ড করে রাখা হয় ──
        val activeModelTest = _state.value.activeModelTest
        if (activeModelTest != null) {
            questions[localIdx] = q.copy(answerState = AnswerState.WrittenRecorded(userText))
            sessionAnsweredIds.add(q.id)
            _state.update { it.copy(questions = questions, answeredCount = it.answeredCount + 1) }
            markProgress(q.id, _state.value.mode)
            viewModelScope.launch {
                repo.saveModelTestWrittenAnswer(
                    subject      = activeModelTest.subject,
                    testNumber   = activeModelTest.testNumber,
                    questionKey  = q.sourceKey(),
                    questionText = q.question,
                    userText     = userText
                )
            }
            return 100  // UI-কে "সংরক্ষিত হয়েছে" দেখানোর সিগন্যাল — সঠিক/ভুল বিচার নয়
        }

        val matchPct = fuzzyMatch(userText, q.answer)
        val isCorrect = matchPct >= 70
        questions[localIdx] = q.copy(answerState = AnswerState.WrittenSubmitted(userText, matchPct, isCorrect))
        _state.update { it.copy(questions = questions, answeredCount = it.answeredCount + 1) }
        _feedbackEvent.value = isCorrect
        sessionAnsweredIds.add(q.id)
        if (_state.value.mode == StudyMode.QBANK) {
            com.hanif.smartstudy.util.QBankPaperProgressStore.saveAnswer(
                getApplication<Application>(), q.id, 0, isCorrect, userText)
        }
        recordAnswerProgress(q, isCorrect, _state.value.mode)
        viewModelScope.launch {
            if (isCorrect) {
                removeWrongQIdByMode(q.id, _state.value.mode)
                // STUDY mode এ per-answer XP award — QUIZ mode এ submitQuiz() এ bulk award হয়
                if (_state.value.mode == StudyMode.STUDY) {
                    session.getCurrentUser()?.phone?.let { phone ->
                        repo.awardXp(phone, XP_PER_CORRECT_WRITTEN)
                    }
                }
            } else {
                saveWeakTopic(q.subject, q.subTopic)
                saveWrongQId(q.id, _state.value.mode)
            }
        }
        // ── Item 7: শেষ প্রশ্নের উত্তর জমা হলেই (সব উত্তর দেওয়া থাকলে) রেজাল্ট ──
        maybeAutoSubmitOnLastAnswer(localIdx)
        return matchPct
    }

    fun updateWrittenDraft(key: String, text: String) {
        _state.update { it.copy(writtenDrafts = it.writtenDrafts + (key to text)) }
    }

    /**
     * ── Study রিকল-টাইপিং (⌨️) মোডে Written উত্তর AI দিয়ে অটো-চেক ──
     * Settings-এ সেভ করা key দিয়ে Groq → Mistral → Cerebras → Gemini ক্রমে চেষ্টা হয়।
     * কোনো key সেভ করা না থাকলে বা সবগুলো ব্যর্থ হলে null রিটার্ন করে — তখন
     * SharedComponents-এর QuestionCard সাথে সাথেই ম্যানুয়াল ঠিক/ভুল বাটনে ফলব্যাক করে।
     */
    suspend fun gradeWrittenWithAi(question: String, correctAnswer: String, userAnswer: String): Boolean? {
        val keys = session.getAiApiKeys()
        if (!keys.hasAnyKey()) return null
        return com.hanif.smartstudy.data.remote.WrittenAnswerAiService.gradeWrittenAnswer(
            question      = question,
            correctAnswer = correctAnswer,
            userAnswer    = userAnswer,
            keys          = keys
        )
    }

    /**
     * ── UX ফিচার: MCQ-তে অপশন সিলেক্ট করার সাথে সাথে (আগে ম্যানুয়াল "AI" বাটন
     * চাপতে হতো, এখন অটো) প্রশ্নের সম্পূর্ণ AI ব্যাখ্যা আনে — গণিত হলে ধাপে ধাপে,
     * ইংরেজি গ্রামার হলে গঠনতন্ত্র/লজিক বুঝিয়ে (দেখো
     * WrittenAnswerAiService.explainQuestion()-এর প্রম্পট, ঠিক এই নিয়মেই লেখা)।
     */
    suspend fun explainQuestionWithAi(
        question: String, correctAnswer: String, subjectTopic: String,
        options: List<String> = emptyList()
    ): String? {
        val keys = session.getAiApiKeysSuspend()
        if (!keys.hasAnyKey() || question.isBlank()) return null
        return com.hanif.smartstudy.data.remote.WrittenAnswerAiService.explainQuestion(
            question      = question,
            correctAnswer = correctAnswer,
            subjectTopic  = subjectTopic,
            keys          = keys,
            options       = options
        )
    }

    /**
     * ── Study রিকল-টাইপিং মোডের নিচের ফ্লোটিং "সাবমিট" বাটনে ফলাফলের
     * "বিস্তারিত" চাপলে — ভুলটা ঠিক কোথায় হয়েছে তার সংক্ষিপ্ত ব্যাখ্যা আনে। ──
     */
    suspend fun explainWrittenMistake(question: String, correctAnswer: String, userAnswer: String): String? {
        val keys = session.getAiApiKeys()
        if (!keys.hasAnyKey()) return null
        return com.hanif.smartstudy.data.remote.WrittenAnswerAiService.explainMistake(
            question      = question,
            correctAnswer = correctAnswer,
            userAnswer    = userAnswer,
            keys          = keys
        )
    }

    /**
     * ── "প্রশ্ন এডিট করুন" ডায়ালগে "🔄 Regenerate" বাটনে ব্যবহারের জন্য — প্রশ্ন
     * এডিট/পুনর্লিখন করার পর তার সাথে মিলিয়ে ৪টা অপশন ও সঠিক উত্তর AI দিয়ে আবার
     * তৈরি করে দেয় (SharedComponents.kt-এর AdminFieldEditDialog থেকে কল হয়)।
     * বাল্ক-আপলোড করা প্রশ্নে ভুল ধরা পড়লে প্রশ্ন ঠিক করার সাথে সাথেই অপশন/উত্তরও
     * মিলিয়ে নেওয়া যায় — আলাদাভাবে ম্যানুয়ালি ৪টা অপশন টাইপ করতে হয় না।
     */
    suspend fun regenerateMcqOptions(question: String): com.hanif.smartstudy.data.remote.RegeneratedMcq? {
        val keys = session.getAiApiKeys()
        if (!keys.hasAnyKey()) return null
        return com.hanif.smartstudy.data.remote.WrittenAnswerAiService.regenerateMcqOptions(
            question = question,
            keys     = keys
        )
    }


    // ── Item 5+7: submitQuiz() আর সাবমিট-ছাড়া রেকর্ড/অটো-সাবমিট — তিন জায়গায়
    // একই হিসাব (পেজ করা লিস্টের পুরো সেট + answerStore + জমানো উত্তর), তাই
    // একবারে লেখা — submitQuiz() নিজেও এখন এগুলোই ব্যবহার করে। ──

    /** পেজ করা টেস্টের পুরো প্রশ্ন-তালিকা (answerStore-এর উত্তর-সহ কপি)। */
    private fun resolveFullQuestions(): List<QuestionItem> {
        val pageQs = _state.value.questions
        val usePaged = _state.value.totalQuestions > pageQs.size &&
            quizAllItems.size == _state.value.totalQuestions &&
            pageQs.all { p -> quizAllItems.any { it.sourceKey() == p.sourceKey() } }
        return if (usePaged) quizAllItems.map { b -> answerStore[b.sourceKey()] ?: b } else pageQs
    }

    /** On Submission মোডের জমানো উত্তর (pendingMcqSelections) স্টেট না বদলে
     *  হিসাবে ধরো — সাবমিট না করে বেরিয়ে গেলেও "এখন পর্যন্ত" স্কোর ঠিক থাকে। */
    private fun applyPendingInMemory(questions: List<QuestionItem>, pending: Map<String, Int>): List<QuestionItem> {
        if (pending.isEmpty()) return questions
        return questions.map { q ->
            val opt = pending[q.id]
            if (q.answerState is AnswerState.Unanswered && opt != null && opt in 1..4) {
                val selectedText = when (opt) { 1 -> q.optionA; 2 -> q.optionB; 3 -> q.optionC; 4 -> q.optionD; else -> "" }
                val correctIdx = q.correctOptionIndex()
                val isCorrect = if (correctIdx in 1..4) opt == correctIdx
                    else selectedText.trim().equals(resolveCorrectText(q).trim(), ignoreCase = true)
                q.copy(answerState = AnswerState.McqSelected(opt, isCorrect))
            } else q
        }
    }

    /** প্রশ্নের তালিকা থেকে ফলাফল গণনা (সঠিক/ভুল/স্কিপ/সংরক্ষিত + সাবজেক্ট-ভাগ + রিভিউ)। */
    private fun buildResultFromQuestions(questions: List<QuestionItem>): QuizResult {
        val totalTime  = _state.value.totalTimeSec
        val elapsed    = (totalTime - _timerSecFlow.value).coerceAtLeast(0)
        var correct = 0; var wrong = 0; var skipped = 0; var recorded = 0
        val subjectMap = mutableMapOf<String, SubjectScore>()
        val reviewItems = ArrayList<ResultReviewItem>()

        questions.forEachIndexed { qi, q ->
            val st = q.answerState
            val statusKey = when {
                st is AnswerState.McqSelected      -> if (st.isCorrect) "correct" else "wrong"
                st is AnswerState.WrittenSubmitted -> if (st.isCorrect) "correct" else "wrong"
                st is AnswerState.WrittenRecorded  -> "recorded"
                else -> "skipped"
            }
            val yourText = when (st) {
                is AnswerState.McqSelected -> when (st.option) {
                    1 -> q.optionA; 2 -> q.optionB; 3 -> q.optionC; 4 -> q.optionD; else -> ""
                }
                is AnswerState.WrittenSubmitted -> st.userText
                is AnswerState.WrittenRecorded  -> st.userText
                else -> ""
            }
            reviewItems.add(
                ResultReviewItem(
                    number        = qi + 1,
                    question      = q.question.ifBlank { q.explanation.ifBlank { q.answer } },
                    yourAnswer    = yourText,
                    correctAnswer = resolveCorrectText(q),
                    status        = statusKey,
                    subject       = q.subject,
                    options       = listOf(q.optionA, q.optionB, q.optionC, q.optionD).let { o ->
                        if (o.all { it.isBlank() }) emptyList() else o
                    },
                    explanation   = q.explanation
                )
            )
            when (val a = q.answerState) {
                is AnswerState.McqSelected      -> { if (a.isCorrect) correct++ else wrong++ }
                is AnswerState.WrittenSubmitted -> { if (a.isCorrect) correct++ else wrong++ }
                is AnswerState.WrittenRecorded  -> { recorded++ }   // Model Test written — গ্রেডিং হয়নি, শুধু জমা হয়েছে
                else -> skipped++
            }
            val subj = q.subject.ifBlank { "অন্যান্য" }
            val prev = subjectMap[subj] ?: SubjectScore(subj, 0, 0)
            val isC  = q.answerState.let { it is AnswerState.McqSelected && it.isCorrect || it is AnswerState.WrittenSubmitted && it.isCorrect }
            subjectMap[subj] = prev.copy(correct = prev.correct + (if (isC) 1 else 0), total = prev.total + 1)
        }

        val xp = correct * 5 + (correct - wrong).coerceAtLeast(0) * 2
        return QuizResult(questions.size, correct, wrong, skipped, elapsed, xp, subjectMap, recorded, reviewItems)
    }

    /**
     * ── Item 5 (মালিকের নির্দেশ 2026-12-12): পত্রের টেস্ট সাবমিট না করে বেরিয়ে
     * গেলে (ব্যাক/ট্যাব বদল) "এখন পর্যন্ত" ফলাফল হিস্ট্রিতে সেভ/আপডেট করো —
     * পত্রের নাম + পাওয়া নম্বর সহ। পরে সাবমিট হলে একই এন্ট্রি আপডেট হয়
     * (upsertEntry + জমানো id), ডুপ্লিকেট হয় না। ──
     */
    /**
     * ── মালিকের নির্দেশ 2026-12-12: টেস্টের মাঝে ব্যাক চাপলে সাবমিট ধরা হবে ──
     * অন্তত একটা উত্তর থাকলে submitQuiz() চালায় (দেওয়া উত্তরগুলো নিয়ে স্কোর,
     * বাকিগুলো স্কিপ; রেজাল্ট দেখায়; হিস্ট্রি submitQuiz()-এর নিজের পথেই যায় —
     * পত্রের টেস্টে আগের "এখন পর্যন্ত" এন্ট্রি থাকলে সেটাই আপডেট হয়, ডুপ্লিকেট
     * নয়)। true ফিরলে ব্যাক-নেভিগেশন আর এগোবে না (রেজাল্ট স্ক্রিনেই থাকে)।
     * false ফিরলে (টেস্ট চলছে না / রেজাল্ট দেখা আছে / একটাও উত্তর নেই) ব্যাক
     * আগের মতোই চলে। navigateBack() থেকেই ডাকা হয় বলে সিস্টেম ব্যাক, হেডারের
     * ব্যাক — সব পথেই এক নিয়ম। ট্যাব বদল/রোটেশনে navigateBack() ডাকা হয় না,
     * তাই সেখানে ভুল করে সাবমিট হয় না (সেখানে আগের মতো শুধু পত্রের হিস্ট্রি
     * এন্ট্রি লেখা হয়)।
     */
    fun submitOnBackIfNeeded(): Boolean {
        val st = _state.value
        if (!st.isQuizActive || st.showResult) return false
        if (!hasAnyAnswer()) return false
        submitQuiz()
        return true
    }

    /** দেওয়া উত্তর আছে কি না — MCQ (সব পেজ মিলিয়ে + On Submission-এ জমানো
     *  উত্তর) বা লিখিত খসড়া। শূন্য উত্তর থাকলে ব্যাক-সাবমিট নয়, সাধারণ ব্যাক। */
    private fun hasAnyAnswer(): Boolean {
        val st = _state.value
        val full = applyPendingInMemory(resolveFullQuestions(), st.pendingMcqSelections)
        if (full.any { it.answerState !is AnswerState.Unanswered && it.id in sessionAnsweredIds }) return true
        return st.writtenDrafts.any { it.value.isNotBlank() }
    }

    fun recordUnsubmittedPaperResult() {
        val qmt = _state.value.activeQBankMt
        val st = _state.value
        if (qmt == null || qmt.category != "PAPER") return
        if (!st.isQuizActive || st.showResult) return
        val questions = applyPendingInMemory(resolveFullQuestions(), st.pendingMcqSelections)
        val total = questions.size
        if (total == 0) return
        val result = buildResultFromQuestions(questions)
        if (result.correct == 0 && result.wrong == 0 && result.recorded == 0) return
        val id = unsubmittedPaperHistoryId ?: "test_${System.currentTimeMillis()}".also { unsubmittedPaperHistoryId = it }
        // HistoryScreen topics.firstOrNull()-কে টাইটেল হিসেবে দেখায় — তাই পত্রের
        // লেবেল (পদ + প্রতিষ্ঠান + বছর) প্রথম টপিক হিসেবে বসে।
        val entry = result.toHistoryEntry(
            _state.value.mode.name,
            listOf(paperTestLabel()),
            source = "qbank_paper_unsubmitted"
        ).copy(id = id)
        viewModelScope.launch {
            historyCache.upsertEntry(entry, result.reviewItems)
        }
    }


    /**
     * ── Item 7 (মালিকের নির্দেশ 2026-12-12): শেষ প্রশ্নের উত্তর দেওয়ার সাথে
     * সাথেই রেজাল্ট দেখাও — "সাবমিট" চাপার অপেক্ষা নয়। শুধু তখনই, যখন —
     * (১) টেস্ট চলছে (STUDY মোডে isQuizActive=false, তাই সেখানে কিছু হয় না),
     * (২) উত্তর দেওয়া প্রশ্নটাই বর্তমান পেজের শেষ প্রশ্ন, (৩) আর কোনো পেজ বাকি
     * নেই, (৪) পুরো টেস্টের (সব পেজ + জমানো উত্তর) কোনো প্রশ্নই উত্তর-ছাড়া নেই।
     * কোনো প্রশ্ন বাকি থাকলে কিছু হয় না — ইউজার নিজে "সাবমিট" চাপলে ডায়ালগে
     * সতর্কবার্তা দেখে সাবমিট করবে। ──
     */
    private fun maybeAutoSubmitOnLastAnswer(answeredLocalIdx: Int) {
        val st = _state.value
        if (!st.isQuizActive || st.showResult || submittingQuiz) return
        // ── QBank পত্রে অটো-সাবমিট নয় (মালিকের নির্দেশ, 2026-12-25): ভুলগুলো
        // try করার পর শেষ প্রশ্নে Next-এর জায়গায় Submit বাটন আসবে, নিজে চেপে
        // submit করবে — শেষ উত্তর দিলেই নিজে থেকে রেজাল্টে যাবে না। ──
        if (st.questions.any { it.paperGroup >= 0 }) return
        if (answeredLocalIdx != st.questions.size - 1) return
        // ── FIX (মালিকের রিপোর্ট 2026-12-12): QBank-এ সব প্রশ্ন একবারেই লোড হয় —
        // "পরের পেজ" নেই, তাই totalQuestions > PAGE_SIZE হলেও অটো-সাবমিট আটকানো
        // যাবে না। আগের শর্তে ৫০-এর বেশি প্রশ্নের পত্রের টেস্টে শেষ প্রশ্নের উত্তর
        // দিলেও অটো-সাবমিট হতো না। ──
        if (st.mode != StudyMode.QBANK && st.totalQuestions > (st.currentPage + 1) * PAGE_SIZE) return
        // বর্তমান পেজের উত্তর answerStore-এ জমা করো (নইলে পেজ করা টেস্টে শেষ
        // প্রশ্নটা হিসাবে "উত্তর-ছাড়া" দেখাত) — তারপর পুরো টেস্ট মিলিয়ে গোনো।
        snapshotAnswers()
        val full = applyPendingInMemory(resolveFullQuestions(), _state.value.pendingMcqSelections)
        if (full.isNotEmpty() && full.none { it.answerState is AnswerState.Unanswered }) submitQuiz()
    }


    fun submitQuiz() {
        submittingQuiz = true
        timerJob?.cancel()
        _timerSecFlow.value = 0

        // ── On Submission: জমানো উত্তরগুলো এখন apply করো (টাইমার শেষে অটো-সাবমিটেও যেন না হারায়) ──
        val pending = _state.value.pendingMcqSelections
        if (pending.isNotEmpty()) {
            _state.value.questions.forEachIndexed { idx, q ->
                pending[q.id]?.let { opt ->
                    if (q.answerState is AnswerState.Unanswered) answerMcq(idx, opt)
                }
            }
            _state.update { it.copy(pendingMcqSelections = emptyMap()) }
        }

        // ── স্ট্রিক্ট টাইমার: সময় শেষ হয়ে অটো-সাবমিট হয়ে গেলেও যেসব written প্রশ্নে
        // ইউজার টাইপ করছিল কিন্তু এখনো "উত্তর জমা দিন" চাপেনি, তাদের ড্রাফট টেক্সট
        // এখানে finalize করে ফেলা হয় — কোনো লেখা হারিয়ে যায় না ──
        val drafts = _state.value.writtenDrafts
        if (drafts.isNotEmpty()) {
            _state.value.questions.forEachIndexed { idx, q ->
                if (q.answerState is AnswerState.Unanswered && q.isWritten()) {
                    drafts[q.sourceKey()]?.takeIf { it.isNotBlank() }?.let { draftText ->
                        answerWritten(idx, draftText)
                    }
                }
            }
        }

        // ── FIX: বর্তমান পেজের উত্তর জমা করে, পুরো কুইজ (সব পেজ) মিলিয়ে হিসাব — আগে শুধু
        // বর্তমান পেজের ≤৫০ প্রশ্ন গোনা হতো, তাই অন্য পেজে থাকা অবস্থায় টাইমআউট হলে আগের
        // পেজের উত্তরগুলো রেজাল্টে আসত না (সব স্কিপ/ফাঁকা)। ──
        snapshotAnswers()
        val result = buildResultFromQuestions(resolveFullQuestions())
        val xp = result.xpEarned
        _state.update { it.copy(result = result, showResult = true, isQuizActive = false, timerSec = 0) }
        submittingQuiz = false

        // ── "এখন টেস্ট দাও" (Mock Test) রেজাল্ট হিস্ট্রিতে জমা রাখো ──
        if (_state.value.navPath.subject == "Mock Test" && result.total > 0) {
            viewModelScope.launch {
                val cfg = _state.value.mockConfig
                val topicLabels = if (cfg.selectedTopics.isEmpty()) {
                    listOf("সব বিষয় (র‍্যান্ডম)")
                } else {
                    cfg.selectedTopics.map { key ->
                        val parts = key.split("||")
                        val subj  = parts.getOrNull(0) ?: ""
                        val sub   = parts.getOrNull(1)
                        if (!sub.isNullOrBlank()) "$subj - $sub" else subj
                    }
                }
                historyCache.addEntry(result.toHistoryEntry(_state.value.mode.name, topicLabels, source = "mock_test"), result.reviewItems)
            }
        }

        // ── Model Test রেজাল্ট হিস্ট্রিতে জমা রাখো — কবে দিয়েছিল, কত স্কোর, progress ট্র্যাক করার জন্য ──
        val mt = _state.value.activeModelTest
        if (mt != null && result.total > 0) {
            viewModelScope.launch {
                historyCache.addEntry(
                    result.toHistoryEntry(
                        mode   = _state.value.mode.name,
                        topics = listOf("${mt.subject} — ${mt.displayTitle()}"),
                        source = "model_test"
                    ),
                    result.reviewItems
                )
            }
        }

        // ── QBank Model Test রেজাল্ট হিস্ট্রিতে (রিভিউসহ) + সাম্প্রতিক-প্রশ্ন তালিকায় ──
        val qmt = _state.value.activeQBankMt
        if (qmt != null && result.total > 0) {
            viewModelScope.launch {
                if (qmt.category == "PAPER") {
                    // ── Item 5: পত্রের টেস্ট — সাবমিট না করে বেরিয়ে গেলে আগেই একটা
                    // "এখন পর্যন্ত" এন্ট্রি থাকতে পারে; সেটাই আপডেট হয় (ডুপ্লিকেট নয়)।
                    // হিস্ট্রিতে পত্রের লেবেল (পদ + প্রতিষ্ঠান + বছর) দেখায়। ──
                    val id = unsubmittedPaperHistoryId ?: "test_${System.currentTimeMillis()}"
                    val entry = result.toHistoryEntry(
                        mode   = StudyMode.QBANK.name,
                        topics = listOf(paperTestLabel()),
                        source = "model_test"
                    ).copy(id = id)
                    historyCache.upsertEntry(entry, result.reviewItems)
                    unsubmittedPaperHistoryId = null
                } else {
                    historyCache.addEntry(
                        result.toHistoryEntry(
                            mode   = StudyMode.QBANK.name,
                            topics = listOf(qmt.title),
                            source = "model_test"
                        ),
                        result.reviewItems
                    )
                }
                qbankMtStore.addRecent(qmt.category, qmt.questionIds)
            }
        }

        viewModelScope.launch {
            cache.markTodayActivity()
            val user = session.getCurrentUser()
            session.recordDailyXp(xp)
            // awardXp() local session + Firebase RTDB দুটোই update করে (atomic transaction)
            user?.phone?.let { phone -> repo.awardXp(phone, xp) }
            // cache.markTodayActivity() ইতিমধ্যে streak update করেছে (streak_days key) —
            // session.updateStreak() shared streak_last_date দেখে "already today" ভেবে increment করে না,
            // তাই সরাসরি cache থেকে পড়ো
            val streak = cache.getStreak()
            // ── FIX: আগে প্রতিটা সাবমিটেই Streak popup দেখাতো (বিরক্তিকর) — এখন
            // দিনে একবারই দেখাবে ──
            if (session.shouldShowStreakPopupToday()) {
                _pendingStreak.value = streak
                session.markStreakPopupShownToday()
            }

            checkAndUnlock("first_quiz")
            if (result.wrong == 0 && result.skipped == 0 && result.total > 0) checkAndUnlock("perfect_score")
            listOf(3 to "streak_3", 7 to "streak_7", 30 to "streak_30").forEach { (days, id) -> if (streak >= days) checkAndUnlock(id) }
            val bCount = _state.value.bookmarkedIds.size
            if (bCount >= 10) checkAndUnlock("bookmarked_10")
            val totalXp = (user?.xp ?: 0) + xp
            listOf(100 to "xp_100", 500 to "xp_500", 1000 to "xp_1000").forEach { (t, id) -> if (totalXp >= t) checkAndUnlock(id) }
        }
    }

    private suspend fun checkAndUnlock(id: String) {
        if (!session.hasAchievement(id)) {
            session.unlockAchievement(id)
            _pendingAchievement.value = Achievements.findById(id)
        }
    }

    fun reportQuestion(questionIndex: Int, issue: String) {
        val q    = _state.value.questions.getOrNull(toLocalPageIndex(questionIndex)) ?: return
        val user = session.getCurrentUser()
        val tab  = when (_state.value.mode) {
            StudyMode.QUIZ  -> "quiz"
            StudyMode.QBANK -> "qbank"
            StudyMode.STUDY -> "study"
        }
        val qsheet = when (_state.value.mode) {
            StudyMode.QUIZ  -> "Quiz"
            StudyMode.QBANK -> "QBank"
            StudyMode.STUDY -> "Study"
        }
        viewModelScope.launch {
            try {
                com.hanif.smartstudy.data.remote.FirebaseDataService.reportQuestion(
                    questionId = q.id,
                    question   = q.question,
                    issue      = issue,
                    userName   = user?.displayName() ?: "",
                    userPhone  = user?.phone ?: "",
                    tab        = tab,
                    qsheet     = qsheet
                )
                Log.d("QuizVM", "Reported question ${q.id} [$tab/$qsheet]: $issue")
            } catch (e: Exception) {
                Log.e("QuizVM", "Report failed: ${e.message}")
            }
        }
    }

    fun toggleBookmark(questionId: String) {
        val current = _state.value.bookmarkedIds.toMutableSet()
        if (current.contains(questionId)) current.remove(questionId) else current.add(questionId)
        prefs.edit().putStringSet("bookmarks", current).apply()
        // questions list এও isBookmarked update করো — UI immediately reflect করবে
        val updatedQuestions = _state.value.questions.map { q ->
            if (q.id == questionId) q.copy(isBookmarked = current.contains(questionId)) else q
        }
        _state.update { it.copy(bookmarkedIds = current, questions = updatedQuestions) }
    }

    private fun isStudyDone(qId: String): Boolean {
        if (qId.isBlank()) return false
        return prefs.getStringSet("study_done_ids", emptySet())?.contains(qId) == true
    }

    /**
     * Study মোডের টিকমার্ক বাটন — ক্লিক করলে "পড়া হয়েছে" হিসেবে সেভ হয় এবং
     * একই লিস্টের নিচে চলে যায় (quiz এর mastered question sink করার মতো)।
     * হাইড হয় না, শুধু নিচে সরে যায় — আবার ক্লিক করলে টিক উঠে যাবে (toggle)।
     */
    /**
     * Study মোডের টিকমার্ক বাটন — ক্লিক করলে "পড়া হয়েছে" হিসেবে সেভ হয়।
     * এখনই লিস্টে নিচে সরানো হয় না (তাহলে স্ক্রিন স্ক্রল করে নিচে চলে যায় এবং
     * ইউজারকে আবার উপরে স্ক্রল করে আসতে হয়) — শুধু চেকমার্কটা টিক হয়ে যাবে,
     * এই সাবটপিক পরের বার আবার ওপেন করলে (loadQuestions/loadQuestionsFromRoom)
     * তখন done আইটেমগুলো স্বয়ংক্রিয়ভাবে লিস্টের নিচে চলে যাবে।
     */
    fun toggleStudyDone(qId: String) {
        if (qId.isBlank()) return
        val current = prefs.getStringSet("study_done_ids", mutableSetOf())!!.toMutableSet()
        if (current.contains(qId)) current.remove(qId) else current.add(qId)
        prefs.edit().putStringSet("study_done_ids", current).apply()

        val updated = _state.value.questions
            .map { q -> if (q.id == qId) q.copy(isStudyDone = current.contains(qId)) else q }
            // এখানে reorder করা হচ্ছে না ইচ্ছাকৃতভাবে — position অপরিবর্তিত থাকবে
        _state.update { it.copy(questions = updated) }
    }

    /**
     * ── toggleStudyDone-এর মতোই, কিন্তু টগল না করে সরাসরি true/false সেট করে।
     * Study রিকল-টাইপিং বাল্ক-সাবমিটে ব্যবহৃত — AI দিয়ে গ্রেড হওয়া প্রতিটা
     * প্রশ্নকে "পড়া হয়েছে" মার্ক করার জন্য, আগে থেকে done থাকলে যাতে ভুলবশত
     * আনডান না হয়ে যায়। ──
     */
    fun markStudyDone(qId: String, done: Boolean) {
        if (qId.isBlank()) return
        val current = prefs.getStringSet("study_done_ids", mutableSetOf())!!.toMutableSet()
        val changed = if (done) current.add(qId) else current.remove(qId)
        if (!changed) return
        prefs.edit().putStringSet("study_done_ids", current).apply()

        val updated = _state.value.questions
            .map { q -> if (q.id == qId) q.copy(isStudyDone = current.contains(qId)) else q }
        _state.update { it.copy(questions = updated) }
    }

    fun updateReadingIndex(index: Int) {
        _state.update { it.copy(readingIndex = index) }
    }

    // ── SubTopicListScreen থেকে স্ক্রল পজিশন রিপোর্ট হয়, যাতে প্রশ্ন-লিস্টে ঢুকে
    // Back করলে ঠিক আগের স্ক্রল পজিশনেই টপিক লিস্ট আবার দেখা যায় ──
    fun updateSubTopicScrollIndex(index: Int) {
        if (_state.value.subTopicScrollIndex == index) return
        _state.update { it.copy(subTopicScrollIndex = index) }
    }

    fun startTimer(questionCount: Int) {
        val totalSec = questionCount * 60
        answerStore.clear()   // নতুন কুইজ শুরু — আগের কুইজের জমানো উত্তর বাদ
        sessionAnsweredIds.clear()
        timerJob?.cancel()
        _timerSecFlow.value = totalSec
        _state.update { it.copy(timerSec = totalSec, totalTimeSec = totalSec, isQuizActive = true, pendingMcqSelections = emptyMap()) }
        timerJob = viewModelScope.launch {
            // ── NAV-FIX: টিক শুধু _timerSecFlow-এ — পুরো QuizUiState আর
            // প্রতি সেকেন্ডে বদলায় না, তাই স্ক্রিনও প্রতি সেকেন্ডে আবার আঁকা হয় না ──
            var remaining = totalSec
            while (isActive && remaining > 0) {
                delay(1000)
                remaining = (remaining - 1).coerceAtLeast(0)
                _timerSecFlow.value = remaining
            }
            if (remaining <= 0 && _state.value.isQuizActive) {
                // ── টাইমআউট সাউন্ড (আগে playTimeUp() কোথাও ডাকাই হতো না) ──
                com.hanif.smartstudy.util.SoundManager.playTimeUp()
                submitQuiz()
            }
        }
    }

    // ── Phase 1 (সিরিয়াল-ফিক্স প্ল্যান): এই সেশনে কোন mode+tag / mode+tag+subject এর
    // জন্য auto-serial ইতিমধ্যে ট্রিগার হয়েছে সেটার ইন-মেমরি guard — নাহলে প্রতিবার
    // rebuildSubjects/rebuildSubTopics কল হলেই (প্রতি স্ক্রিন ভিজিটে) বারবার একই
    // Firebase write পাঠানো হতো ──
    private val autoFixedSubjectOrderKeys  = mutableSetOf<String>()
    private val autoFixedSubTopicOrderKeys = mutableSetOf<String>()

    private suspend fun rebuildSubjects(content: AppContent, mode: StudyMode, forMock: Boolean = false) {
        val user     = session.getCurrentUser().withQuizOwnAudience()
        val adminTag = quizAdminTag(user)
        val filtered = content.forUser(user, adminTag)
        val items = when (mode) {
            StudyMode.QUIZ  -> filtered.quiz.map  { QuestionItem.fromQuizItem(it)  }
            StudyMode.QBANK -> filtered.qbank.map { QuestionItem.fromQBankItem(it) }
            StudyMode.STUDY -> filtered.study.map { QuestionItem.fromStudyItem(it) }
        }
        Log.d("QuizVM", "rebuildSubjects mode=$mode items=${items.size}")

        // Canonical tag for order lookup — same logic as audienceGroupOf() / forUser() filter
        val effectiveTag = com.hanif.smartstudy.util.AudienceFilter.audienceGroupOf(user)
            .let { if (user?.isAdmin() == true && adminTag.isNotBlank()) adminTag else it }
        val encodedTag = com.hanif.smartstudy.data.model.AppContent.normalizedTagForPath(effectiveTag)

        val progressMap = loadProgressMap()
        val order = content.subjectOrder[mode.name]?.get(encodedTag) ?: emptyMap()
        val subjects = items
            .filter { it.subject.isNotBlank() }
            .groupBy { it.subject }
            .map { (subj, qs) ->
                SubjectEntry(
                    name      = subj,
                    totalQ    = qs.size,
                    doneQ     = qs.count { progressMap.contains("${mode.name}:${it.id}") },
                    subTopics = qs.filter { it.subTopic.isNotBlank() }
                                  .groupBy { it.subTopic }
                                  .map { (st, stQs) ->
                                      SubTopicEntry(
                                          name         = st,
                                          subject      = subj,
                                          totalQ       = stQs.size,
                                          doneQ        = stQs.count { progressMap.contains("${mode.name}:${it.id}") },
                                          isWeak       = isWeak(st),
                                          mcqCount     = stQs.count { it.isMcq() },
                                          writtenCount = stQs.count { it.isWritten() }
                                      )
                                  }
                )
            }
            // Admin সেট করা সিরিয়াল অনুযায়ী সাজাও (ছোট নাম্বার আগে) — এই mode+tag এর জন্য আলাদা ক্রম।
            // যে সাবজেক্টের serial সেট করা নেই, সেগুলো সবসময় শেষে — নাম অনুযায়ী sort হয়ে।
            .sortedWith(compareBy({ order[it.name] ?: Int.MAX_VALUE }, { it.name }))
        Log.d("QuizVM", "Subjects built: ${subjects.size} for mode=$mode tag=$effectiveTag")
        _state.update { it.copy(subjects = subjects, isLoading = false) }

        // ── Phase 1 — Auto-serial: এই তালিকায় যদি কোনো subject-এর explicit order না
        // থাকে (মানে উপরের sort-এ ওটা Int.MAX_VALUE ফলব্যাকে গিয়ে নাম-অনুযায়ী শেষে
        // বসেছে), admin-এর ডিভাইসে চুপচাপ পুরো লিস্টটা এখনকার (স্থিতিশীল) ক্রম
        // অনুযায়ী ১,২,৩...N নাম্বার বসিয়ে সেভ করে দাও। এতে existing serial-ওয়ালা
        // subject-গুলোর আপেক্ষিক ক্রম অক্ষুণ্ণ থাকে, আর নতুন/serial-হীন subject-ও
        // এখন থেকে একটা স্থায়ী নাম্বার পেয়ে যায় — আর কখনো "কখনো এই ক্রমে কখনো
        // অন্য ক্রমে" দেখাবে না। শুধু admin ডিভাইসেই ট্রিগার হয় (Firebase write
        // permission), আর প্রতি সেশনে একবারই (guard সেট) ──
        if (user?.isAdmin() == true && subjects.isNotEmpty() && subjects.size > order.size) {
            val guardKey = "${mode.name}|$encodedTag"
            if (autoFixedSubjectOrderKeys.add(guardKey)) {
                Log.d("QuizVM", "Auto-serial: $guardKey — ${subjects.size} subjects, ${order.size} had explicit order")
                persistSubjectOrder(subjects.map { it.name })
            }
        }
    }

    private suspend fun rebuildSubTopics(content: AppContent, subject: String, mode: StudyMode) {
        // ── Fix 2: একবার Room থেকে ক্যাশ হওয়া topicId নাও (ব্যাজের জন্য) ──
        val cachedIds = runCatching { repo.getCachedTopicIds() }.getOrElse { emptySet() }
        // ── FIX ("অনলাইনে একরকম, অফলাইনে আরেকরকম ক্রম"): আগে এই পথ (bulk content) নাম-ভিত্তিক
        // admin-map দিয়ে সাজাত, আর Room-পথ (navigateToSubjectLazy) শুধু নামের A-Z — দুটো আলাদা
        // ফল দিত। এখন Room-এর Topics পাওয়া গেলে হুবহু একই buildSubTopicEntries()/TopicOrdering
        // চলে; শুধু Room-এ subject-ই না থাকলে (পুরনো/sync-না-হওয়া ডেটা) নিচের fallback। ──
        run {
            val sheetKey = when (mode) { StudyMode.QUIZ -> "Quiz"; StudyMode.QBANK -> "QBank"; StudyMode.STUDY -> "Study" }
            val sid = repo.resolveSubjectId(sheetKey, subject)
            if (!sid.isNullOrBlank()) {
                val rows = repo.getRoomTopicsForSubject(sid)
                if (rows.isNotEmpty()) {
                    _state.update { it.copy(subTopics = buildSubTopicEntries(subject, mode, rows), cachedTopicIds = cachedIds) }
                    return
                }
            }
        }
        val user     = session.getCurrentUser().withQuizOwnAudience()
        val adminTag = quizAdminTag(user)
        val filtered = content.forUser(user, adminTag)
        val items = when (mode) {
            StudyMode.QUIZ  -> filtered.quiz.filter  { it.subject == subject }.map { QuestionItem.fromQuizItem(it)  }
            StudyMode.QBANK -> filtered.qbank.filter { it.subject == subject }.map { QuestionItem.fromQBankItem(it) }
            StudyMode.STUDY -> filtered.study.filter { it.subject == subject }.map { QuestionItem.fromStudyItem(it) }
        }
        val progressMap = loadProgressMap()

        val effectiveTag = com.hanif.smartstudy.util.AudienceFilter.audienceGroupOf(user)
            .let { if (user?.isAdmin() == true && adminTag.isNotBlank()) adminTag else it }
        val encodedTag = com.hanif.smartstudy.data.model.AppContent.normalizedTagForPath(effectiveTag)

        val order = content.subTopicOrder[mode.name]?.get(encodedTag)?.get(subject) ?: emptyMap()
        val subTopics = items.filter { it.subTopic.isNotBlank() }.groupBy { it.subTopic }.map { (st, qs) ->
            SubTopicEntry(
                name         = st,
                subject      = subject,
                totalQ       = qs.size,
                doneQ        = qs.count { progressMap.contains("${mode.name}:${it.id}") },
                isWeak       = isWeak(st),
                mcqCount     = qs.count { it.isMcq() },
                writtenCount = qs.count { it.isWritten() }
            )
        }
            .let { com.hanif.smartstudy.util.TopicOrdering.displayOrder(it) }

        // Model Test আগে এখানে subtopic list-এর ভেতর virtual card হিসেবে বসতো — এখন Mock Test-এর
        // মতোই subject list-এর নিচে একটা গ্লোবাল বাটন থেকে (openModelTestPicker) অ্যাক্সেস হয়,
        // তাই এখানে আর ইনজেক্ট করা হয় না।
        _state.update { it.copy(subTopics = subTopics, cachedTopicIds = cachedIds) }

        // (নাম-ভিত্তিক Auto-serial সরানো হয়েছে — সিরিয়াল এখন topicId-ভিত্তিক, admin নিজে সেট করেন;
        //  সিরিয়াল-না-দেওয়া টপিক নিজে থেকেই শেষে প্রাকৃতিক নামের ক্রমে যায়)
    }

    // ═════════════════════════════════════════════════════════
    // QBank-only ফিল্টার: পদবী(Designation, ডিফল্ট) / প্রতিষ্ঠান(Institution) / সাল(Year)
    //
    // পদবী-মোড: বিদ্যমান Subject→SubTopic হায়ারার্কি অপরিবর্তিত (rebuildSubjects/
    // rebuildSubTopics/navigateToSubject/navigateToSubTopic — কিছুই বদলায়নি)।
    //
    // প্রতিষ্ঠান-মোড: হায়ারার্কি উল্টে যায় — আগে প্রতিষ্ঠান(=আসল subTopic কলাম) বাছাই,
    // তারপর তার আন্ডারে পদবী(=আসল subject কলাম)। শেষ ধাপে navPath = (designation,
    // institution) — এটাই আসল Room/Firebase pair, তাই navigateToSubTopic()-এর
    // বিদ্যমান পুরো Room-first pagination/report/admin-edit পাইপলাইন অপরিবর্তিত রিইউজ হয়।
    //
    // সাল-মোড: subject/subTopic নির্বিশেষে flat প্রশ্ন-লিস্ট, তাই আলাদা Room query লাগে
    // (getRoomYearTotalCount/getRoomPagedQuestionsByYear — ContentRepository/QuestionDao)।
    // ═════════════════════════════════════════════════════════

    /** ফিল্টার চিপ ট্যাপ করলে কল হয় — শুধু QBank মোডে effective */
    fun setQBankFilterMode(newMode: QBankFilterMode) {
        if (_state.value.mode != StudyMode.QBANK) return
        if (_state.value.qbankFilterMode == newMode &&
            _state.value.qbankSelectedInstitution == null &&
            _state.value.qbankSelectedYear == null &&
            _state.value.navPath.depth() == 0) return

        timerJob?.cancel()
        _state.update {
            it.copy(
                qbankFilterMode = newMode,
                navPath = NavPath(),
                qbankSelectedInstitution = null,
                qbankDesignationsUnderInstitution = emptyList(),
                qbankSelectedYear = null,
                qbankSelectedPost = null,
                qbankInstitutionsUnderPost = emptyList(),
                qbankSearchQuery = "",
                isQuizActive = false,
                questions = emptyList(),
                showResult = false,
                result = null,
                isLoading = true
            )
        }
        viewModelScope.launch {
            when (newMode) {
                QBankFilterMode.DESIGNATION, QBankFilterMode.POST -> {
                    // ── PERF (তালিকা দুইবার বানানো, 2026-12-11): পদবী/পদ — দুই চিপেই
                    // একই qbankPosts তালিকা দেখায় (SubjectListScreen শুধু
                    // ক্যাটাগরি-ফিল্টার বদলায়), তাই তালিকা থাকলে আবার বানানো নয় —
                    // শুধু পেছনে manifest যাচাই। ──
                    if (_state.value.qbankPosts.isNotEmpty()) {
                        _state.update { it.copy(isLoading = false) }
                        launchQBankSyncCheck { buildQBankPosts() }
                    } else rebuildQBankPosts()
                }
                QBankFilterMode.INSTITUTION -> rebuildQBankInstitutions()
                QBankFilterMode.YEAR        -> rebuildQBankYears(AppContent()) // PERF: getContent() বাদ — param অব্যবহৃত, পুরো DB পড়া হতো
            }
        }
    }

    /** QBank-only সার্চ বক্সে টাইপ করলে কল হয় — শুধু নাম-লিস্ট ক্লায়েন্ট-সাইড ফিল্টার করে */
    fun setQBankSearchQuery(query: String) {
        _state.update { it.copy(qbankSearchQuery = query) }
    }

    /**
     * প্রতিষ্ঠান-মোড — Room-এর exam_appearances (Institution+Post ধরে group করা)
     * থেকে তালিকা, ঠিক rebuildQBankPosts()-এর প্যাটার্নেই শুধু Institution↔Post উল্টে।
     * ── FIX: আগে এই ফাংশন QuestionEntity-র পুরনো `subTopic` টেক্সট-কলাম (Institution
     * নাম হিসেবে ব্যবহৃত হতো) ধরে group করতো (নিচে দেখো cite নিচে) — কিন্তু QBank
     * শীটে এখন আর সেই plain subject/sub_topic কলামই নেই (subject_id/topic_id দিয়ে
     * রিপ্লেস হয়েছে), তাই এই তালিকা সবসময় ফাঁকা আসতো ("ডেটা আসেনি")। এখন এটা
     * সঠিক Institutions/Exam_Appearances রেফারেন্স-টেবিল থেকে তৈরি হয়, ঠিক "পদ"-মোডের
     * (এখন পদবী-তে merge হওয়া) মতোই নির্ভরযোগ্য। ──
     */
    private suspend fun rebuildQBankInstitutions() {
        if (repo.getRoomInstitutions().isNotEmpty()) {
            buildQBankInstitutionsFromRoom()
            launchQBankSyncCheck { buildQBankInstitutionsFromRoom() }
            return
        }
        repo.syncExamAppearances()
        buildQBankInstitutionsFromRoom()
    }

    private suspend fun buildQBankInstitutionsFromRoom() {
        val institutions = repo.getRoomInstitutions()
        val posts        = repo.getRoomPosts().associateBy { it.postId }
        val progressMap  = loadProgressMap()
        val typeMap = repo.getQBankTypeMap()   // কার্ডে MCQ/লিখিত আলাদা গোনার জন্য (Room + Exam_Appearances qtype)
        // ── PERF (QBank তালিকা ধীর, 2026-12-11): আগে প্রতিটা প্রতিষ্ঠানের জন্য আলাদা
        // কোয়েরি (শত শত) চলত — এখন একবারে পুরো টেবিল এনে মেমরিতে ভাগ করা হয়। ──
        val appearancesByInst = repo.getRoomAllAppearances().groupBy { it.institutionId }
        // ── PERF: ৩৬ হাজার রো-র group/sort — Main থ্রেডে নয়, ব্যাকগ্রাউন্ডে। ──
        val entries = withContext(Dispatchers.Default) {
            institutions.map { inst ->
                val appearances = appearancesByInst[inst.institutionId].orEmpty()
                val byPost = appearances.groupBy { it.postId }
                // ── প্রশ্নপত্র-ভিত্তিক: পদবী × সাল × ধরন প্রতিটা আলাদা কার্ড ("পদবী - সাল") ──
                val subTopics = byPost.flatMap { (postId, apps) ->
                    val postName = posts[postId]?.name?.takeIf { it.isNotBlank() } ?: return@flatMap emptyList<SubTopicEntry>()
                    qbankPapers(apps, postName, inst.name, postId, inst.institutionId, typeMap, progressMap)
                }.let { sortQBankPapers(it) }.let { l -> qbankSerial(l) }
                SubjectEntry(
                    name      = inst.name,
                    totalQ    = subTopics.sumOf { it.totalQ },
                    doneQ     = subTopics.sumOf { it.doneQ },
                    subTopics = subTopics,
                    subjectId = inst.institutionId
                )
            }.filter { it.subTopics.isNotEmpty() }.sortedBy { it.name }
                .let { l -> com.hanif.smartstudy.util.QBankOrderStore.apply(com.hanif.smartstudy.util.QBankOrderStore.INSTITUTION, l) { it.subjectId } }
        }

        Log.d("QuizVM", "rebuildQBankInstitutions: ${entries.size}")
        _state.update { it.copy(qbankInstitutions = entries, isLoading = false) }
    }

    /** প্রতিষ্ঠান-মোডের depth0 → একটা প্রতিষ্ঠান বাছাই — নেস্টেড ডেটা আগে থেকেই
     *  qbankInstitutions-এ আছে, তাই নতুন করে fetch লাগে না। */
    fun selectQBankInstitution(institution: String) {
        val designations = _state.value.qbankInstitutions
            .find { it.name == institution }?.subTopics ?: emptyList()
        _state.update {
            it.copy(
                qbankSelectedInstitution = institution,
                qbankDesignationsUnderInstitution = designations,
                qbankSearchQuery = ""
            )
        }
    }

    /**
     * প্রতিষ্ঠান-মোডের depth1 → একটা পদবী বাছাই — appearance-linked questionId
     * দিয়ে সরাসরি ফ্ল্যাট প্রশ্ন-লিস্ট (ঠিক selectQBankInstitutionUnderPost()-এর
     * প্যাটার্নেই)। আগে এখানে raw subject/subTopic টেক্সট-ম্যাচ (navigateToSubTopic)
     * রিইউজ হতো, যেটা এখন আর সেই কলামগুলো না থাকায় কখনো মেলে না — তাই "প্রশ্ন ০"।
     */
    fun selectQBankDesignationUnderInstitution(designation: String) {
        val entry = _state.value.qbankDesignationsUnderInstitution.findPaper(designation) ?: return
        val institution = _state.value.qbankSelectedInstitution ?: return
        timerJob?.cancel()
        // ── FIX ("প্রতিষ্ঠান/পদের ভিতর ঢুকলে ৪-৫ সেকেন্ড 'ডেটা আসেনি' দেখায়, তারপর
        // নিজে থেকেই ঠিক হয়ে যায়" — একই root cause যেটা আগে selectQBankYear()-এ
        // ফিক্স হয়েছিল, দেখো ওই ফাংশনের কমেন্ট): আগে এখানে isLoading কখনো true সেট
        // হতো না আর state.questions-ও ক্লিয়ার হতো না, তাই ensureRoomQuestionsByIds
        // (নেটওয়ার্ক, ৪-৫ সেকেন্ড লাগতে পারে) শেষ না হওয়া পর্যন্ত UI স্টেল/খালি
        // questions নিয়েই "ডেটা আসেনি" এরর দেখিয়ে দিত। এখন isLoading=true +
        // questions খালি করে স্পিনার দেখানো হয়, ডেটা এলে তবেই এরর/লিস্ট দেখাবে। ──
        _state.update {
            it.copy(
                navPath = NavPath(institution, designation),
                currentPage = 0,
                qbankSearchQuery = "",
                isLoading = true,
                questions = emptyList(),
                totalQuestions = 0,
                error = null
            )
        }
        viewModelScope.launch {
            val user     = session.getCurrentUser().withQuizOwnAudience()
            val adminTag = quizAdminTag(user)
            val tag = com.hanif.smartstudy.util.AudienceFilter.audienceGroupOf(user)
                .let { if (user?.isAdmin() == true && adminTag.isNotBlank()) adminTag else it }
            val bookmarks = _state.value.bookmarkedIds

            // ── FIX ("০/০ প্রশ্ন" বাগ): Room-এ না-থাকা linkedQuestionId গুলো
            // আগে GAS থেকে টার্গেটেড এনে ক্যাশ করে নাও, তারপর Room থেকে পড়ো ──
            repo.ensureRoomQuestionsByIds(StudyMode.QBANK.name, entry.linkedQuestionIds)

            val items = loadPaperItems(entry.linkedQuestionIds, tag, bookmarks)

            _state.update {
                it.copy(
                    questions      = items,
                    totalQuestions = items.size,
                    currentPage    = 0,
                    isQuizActive   = true,
                    showResult     = false,
                    result         = null,
                    answeredCount  = items.count { it.answerState !is AnswerState.Unanswered },
                    timerSec       = 0,
                    isLoading      = false
                )
            }
            startTimer(items.size)
        }
    }

    /** সাল-মোড: year কলাম ধরে group করা তালিকা — subject/subTopic নির্বিশেষে */
    // ── FIX ("সাল ট্যাবে ডেটা আসেনি"): এই ফাংশন আগে পুরনো raw `questions.year`
    // কলাম (QuestionItem.year, content.qbank থেকে) দিয়ে গোনা হতো। কিন্তু QBank
    // ইতিমধ্যে Posts/Institutions/Exam_Appearances রেফারেন্স-টেবিলে migrate হয়ে
    // গেছে (দেখো rebuildQBankPosts/rebuildQBankInstitutions-এর ওপরের কমেন্ট) —
    // নতুন এন্ট্রিগুলোর বছর প্রশ্নের নিজের কলামে না, প্রতিটা exam_appearances রো-তে
    // থাকে (একই প্রশ্ন একাধিক বছরে appear করতে পারে)। ফলে পুরনো raw-column
    // কোয়েরি সবসময় ফাঁকা ফেরত দিত। এখন এটাও exam_appearances থেকেই গোনে,
    // ঠিক পদবী/প্রতিষ্ঠান-মোডের প্যাটার্নেই — `content` প্যারামিটার আর লাগে না
    // (রাখা হয়েছে caller সাইট (setQBankFilterMode) না ভাঙার জন্য, ব্যবহার হয় না)। ──
    private suspend fun rebuildQBankYears(@Suppress("UNUSED_PARAMETER") content: AppContent) {
        if (repo.getRoomAppearanceYearCounts().isNotEmpty()) {
            buildQBankYearsFromRoom()
            launchQBankSyncCheck { buildQBankYearsFromRoom() }
            return
        }
        repo.syncExamAppearances()
        buildQBankYearsFromRoom()
    }

    private suspend fun buildQBankYearsFromRoom() {
        val years = repo.getRoomAppearanceYearCounts()
            .map { yc ->
                SubjectEntry(
                    name   = yc.subject,   // subject কলামেই বছর বসানো (SubjectCount reuse, দেখো ReferenceDao)
                    totalQ = yc.count,
                    doneQ  = 0,
                    linkedQuestionIds = emptyList()  // ভারী হতে পারে বলে লিস্ট-লেভেলে না এনে ট্যাপ করলে আনা হয় (নিচে selectQBankYear)
                )
            }
            .sortedByDescending { it.name }   // সাম্প্রতিক সাল আগে (ডিফল্ট)
            .let { l -> com.hanif.smartstudy.util.QBankOrderStore.apply(com.hanif.smartstudy.util.QBankOrderStore.YEAR, l) { it.name } }   // admin-সেট স্থায়ী ক্রম থাকলে সেটা
        Log.d("QuizVM", "rebuildQBankYears: ${years.size}")
        _state.update { it.copy(qbankYears = years, isLoading = false) }
    }

    /** সাল-মোডের depth0 → একটা সাল বাছাই — appearance-linked questionId দিয়ে সরাসরি
     *  ফ্ল্যাট প্রশ্ন-লিস্ট, ঠিক selectQBankInstitutionUnderPost()/
     *  selectQBankDesignationUnderInstitution()-এর প্যাটার্নেই (Exam_Appearances
     *  migration-এর অংশ, দেখো rebuildQBankYears-এর কমেন্ট — পুরনো raw
     *  questions.year-ভিত্তিক পেজিনেশন-লজিক বাদ দেওয়া হলো কারণ সেটা নতুন এন্ট্রির
     *  জন্য সবসময় খালি ফেরত দিত)। */
    fun selectQBankYear(year: String) {
        timerJob?.cancel()
        val myToken = ++qbankYearLoadToken
        // ── FIX ("সালের ভিতর ঢুকলে ৪-৫ সেকেন্ড 'ডেটা আসেনি' দেখায়, পরে ঠিক হয়ে
        // যায়" — একই root cause selectQBankDesignationUnderInstitution/
        // selectQBankInstitutionUnderPost-এও ছিল, ওদের কমেন্ট দেখো): isLoading=true
        // + questions খালি করে স্পিনার দেখানো হয়, নেটওয়ার্ক-কল শেষ না হওয়া পর্যন্ত
        // ভুল করে এরর দেখাবে না। token দিয়ে stale/race গার্ডও রাখা হলো, যাতে পুরনো
        // সালের রেসপন্স নতুন সাল সিলেক্ট করার পর এসে ওভাররাইট করতে না পারে। ──
        _state.update {
            it.copy(
                qbankSelectedYear = year,
                // navPath কে শুধু ডিসপ্লে/ডেপথ-ট্র্যাকিং এর জন্য একটা placeholder pair
                // দেওয়া হলো ("সাল", year) — আসল কোনো subject/subTopic না, তাই এখান
                // থেকে raw Room subject/subTopic query হয় না (নিচে linkedQuestionIds দিয়েই হয়)
                navPath = NavPath("সাল", year),
                currentPage = 0,
                qbankSearchQuery = "",
                isLoading = true,
                questions = emptyList(),
                totalQuestions = 0,
                error = null
            )
        }
        viewModelScope.launch {
            val user     = session.getCurrentUser().withQuizOwnAudience()
            val adminTag = quizAdminTag(user)
            val tag = com.hanif.smartstudy.util.AudienceFilter.audienceGroupOf(user)
                .let { if (user?.isAdmin() == true && adminTag.isNotBlank()) adminTag else it }
            val bookmarks = _state.value.bookmarkedIds

            val ids = repo.getRoomAppearanceQuestionIdsForYear(year)
            if (myToken != qbankYearLoadToken) return@launch

            // ── FIX ("০/০ প্রশ্ন" বাগ, একই প্যাটার্ন): Room-এ না-থাকা linkedQuestionId
            // গুলো আগে GAS থেকে টার্গেটেড এনে ক্যাশ করে নাও, তারপর Room থেকে পড়ো ──
            repo.ensureRoomQuestionsByIds(StudyMode.QBANK.name, ids)
            if (myToken != qbankYearLoadToken) return@launch

            val items = loadPaperItems(ids, tag, bookmarks)

            if (myToken != qbankYearLoadToken) return@launch
            _state.update {
                it.copy(
                    questions      = items,
                    totalQuestions = items.size,
                    currentPage    = 0,
                    isQuizActive   = true,
                    showResult     = false,
                    result         = null,
                    answeredCount  = items.count { it.answerState !is AnswerState.Unanswered },
                    timerSec       = 0,
                    isLoading      = false,
                    error          = if (items.isEmpty()) "কোনো প্রশ্ন পাওয়া যায়নি" else null
                )
            }
            startTimer(items.size)
        }
    }

    // ═════════════════════════════════════════════════════════
    // Phase 6 (db-migration-v2): "পদ অনুযায়ী ব্রাউজ" — নতুন Posts/Institutions/
    // Exam_Appearances reference-টেবিল থেকে (Room, দেখো data/local/ReferenceDao.kt)।
    // DESIGNATION/INSTITUTION মোডের মতো raw sheet subject/sub_topic টেক্সট থেকে না —
    // এখানে একই প্রশ্ন একাধিক পরীক্ষায় (ভিন্ন Institution/Year) আলাদা appearance-row
    // হিসেবে থাকতে পারে, তাই একই প্রশ্ন একাধিক Post/Institution-এ দেখা যেতে পারে।
    //
    // ⚠️ GAS-সাইডে (`code_updated.gs`) এখনো `getAllExamAppearances` action নেই (দেখো
    // GasContentService.fetchAllExamAppearances-এর কমেন্ট) — সেটা যোগ না হওয়া পর্যন্ত
    // Room-এর exam_appearances টেবিল খালিই থাকবে আর এই মোডে "কোনো পদ নেই" দেখাবে,
    // কিন্তু অ্যাপ ভাঙবে না।
    // ═════════════════════════════════════════════════════════

    /** পদ-মোড: Room-এর exam_appearances (Post+Institution ধরে group করা) থেকে তালিকা —
     *  প্রতিটা পদের ভিতরে (subTopics ফিল্ডে) সেই পদের আন্ডারে যত প্রতিষ্ঠান আছে তার নেস্টেড
     *  লিস্ট, ঠিক rebuildQBankInstitutions()-এর প্যাটার্নেই। */
    /** সালের তালিকা (কার্ডে দেখানোর জন্য): কোনো অঙ্কই নেই এমন placeholder ("-", "--", "..") বাদ,
     *  ইংরেজি/বাংলা অঙ্কে লেখা একই সাল ("2014" / "২০১৪") এক করে বাংলায়, নতুন → পুরনো */
    private fun yearsNewestFirst(raw: List<String>): List<String> =
        raw.map { com.hanif.smartstudy.util.YearFormat.latin(it) }
            .filter { it.isNotBlank() }
            .distinct()
            .sortedByDescending { y -> y.takeWhile { it.isDigit() }.toIntOrNull() ?: 0 }
            .map { com.hanif.smartstudy.util.YearFormat.toBn(it) }

    /**
     * QBank প্রশ্নপত্র ভাগ: একটা (পদবী+প্রতিষ্ঠান) জোড়ার (বা প্রতিষ্ঠান-মোডে (প্রতিষ্ঠান+পদবী) জোড়ার) সব
     * Exam_Appearances-রো থেকে আলাদা আলাদা প্রশ্নপত্র বানায় — প্রশ্নপত্র = সাল + ধরন (MCQ/লিখিত)।
     * যেমন "বিদ্যুৎ বিভাগ - ২০২৪" (MCQ), "বিদ্যুৎ বিভাগ - ২০২৫" (লিখিত), "বিদ্যুৎ বিভাগ - ২০২৬" (MCQ + লিখিত দুটো আলাদা)।
     *
     * ধরন-না-জানা প্রশ্ন (typeMap-এ নেই, যেমন CDN-এ এখনো প্রকাশ হয়নি) একই সালের টাইপ-জানা প্রশ্নের
     * সংখ্যাগরিষ্ঠ ধরনে যায়; সেটাও না থাকলে পুরো জোড়ার সংখ্যাগরিষ্ঠে; কোথাও ধরন জানা না থাকলে MCQ
     * (আগের আচরণ — ধরন-তথ্য ছাড়া সবটাই MCQ ধরা হতো)।
     */
    private fun qbankPapers(
        apps: List<com.hanif.smartstudy.data.local.ExamAppearanceEntity>,
        parentLabel: String,
        subjectName: String,
        otherId: String,
        subjectId: String,
        typeMap: Map<String, Boolean>,
        progressMap: Set<String>
    ): List<SubTopicEntry> {
        fun majority(ids: List<String>): Boolean? {
            val t = ids.mapNotNull { typeMap[it] }
            if (t.isEmpty()) return null
            val w = t.count { it }
            return w > t.size - w          // সমান সমান হলে MCQ
        }
        val groupMajority = majority(apps.map { it.questionId }.distinct())
        // সর্বশেষ যোগের ক্রম: প্রতিটা প্রশ্নের সবচেয়ে বড় EA নম্বর (বড় = পরে যোগ)
        val eaRankByQ = HashMap<String, Long>()
        for (a in apps) {
            val r = com.hanif.smartstudy.util.AddedOrder.appearanceRank(a.appearanceId)
            if (r > (eaRankByQ[a.questionId] ?: 0L)) eaRankByQ[a.questionId] = r
        }
        return apps.groupBy { com.hanif.smartstudy.util.YearFormat.latin(it.year) }.flatMap { (yLatin, yApps) ->
            val ids      = yApps.map { it.questionId }.distinct()
            val fallback = majority(ids) ?: groupMajority ?: false
            val written  = ids.filter { typeMap[it] ?: fallback }
            val mcq      = ids.filter { !(typeMap[it] ?: fallback) }
            val yBn      = if (yLatin.isBlank()) "" else com.hanif.smartstudy.util.YearFormat.toBn(yLatin)
            val title    = if (yBn.isBlank()) parentLabel else "$parentLabel - $yBn"
            listOf(0 to mcq, 1 to written).filter { it.second.isNotEmpty() }.map { (type, q) ->
                SubTopicEntry(
                    name              = title,
                    subject           = subjectName,
                    totalQ            = q.size,
                    doneQ             = q.count { progressMap.contains("${StudyMode.QBANK.name}:$it") },
                    subjectId         = subjectId,
                    topicId           = otherId,
                    linkedQuestionIds = q,
                    mcqCount          = if (type == 0) q.size else 0,
                    writtenCount      = if (type == 1) q.size else 0,
                    years             = if (yBn.isBlank()) emptyList() else listOf(yBn),
                    paperType         = type,
                    paperYear         = yBn,
                    paperInst         = parentLabel,
                    addedRank         = q.maxOfOrNull { eaRankByQ[it] ?: 0L }
                        ?.takeIf { it > 0L }
                        ?: (q.maxOfOrNull { com.hanif.smartstudy.util.AddedOrder.questionRank(it) } ?: 0L)
                )
            }
        }
    }

    /** প্রশ্নপত্রের ক্রম (মালিকের নিয়ম 2026-12-10): সর্বশেষ যোগ করা সবার উপরে
     *  (নতুন → পুরনো) → নতুন সাল আগে → নাম → MCQ আগে, লিখিত পরে।
     *  ── PERF (QBank তালিকা ধীর, 2026-12-11): আগে সালের সংখ্যা প্রতিটা
     *  তুলনায় আবার পার্স করা হতো; এখন প্রতিটা আলাদা সালের সংখ্যা একবারই
     *  বের করে ক্যাশে রাখা হয়। ── */
    private fun sortQBankPapers(list: List<SubTopicEntry>): List<SubTopicEntry> {
        val yearInt = HashMap<String, Int>()
        fun y(e: SubTopicEntry) = yearInt.getOrPut(e.paperYear) {
            com.hanif.smartstudy.util.YearFormat.latin(e.paperYear).takeWhile { c -> c.isDigit() }.toIntOrNull() ?: 0
        }
        return list.sortedWith(
            compareByDescending<SubTopicEntry> { it.addedRank }
                .thenByDescending { y(it) }
                .thenBy { it.paperInst }
                .thenBy { it.paperType }
        )
    }

    /** প্রশ্নপত্রের নাম একই হতে পারে (একই প্রতিষ্ঠান+সাল, MCQ ও লিখিত দুটো) — তাই ট্যাবের ধরন
     *  (QBankTypeScope.part) দিয়ে সঠিকটা বাছা হয়; ধরন-ভাগ না থাকলে আগের মতো শুধু নাম মেলে */
    private fun List<SubTopicEntry>.findPaper(name: String): SubTopicEntry? {
        val part = com.hanif.smartstudy.util.QBankTypeScope.part
        return firstOrNull { it.name == name && (part == null || it.paperType < 0 || it.paperType == part) }
            ?: firstOrNull { it.name == name }
    }

    /** পেছনে manifest যাচাই — manifest version সংরক্ষিতের চেয়ে বড় হলেই
     *  appearances+reference sync (১০-মিনিট gate উপেক্ষা), নইলে কিছুই নয়।
     *  (আগে manifest-ব্যর্থতায় version=0 ধরে পুরনো cached appearances টেনে
     *  "সফল" ধরা হতো, ফলে নতুন publish আটকে যেত — সেই ফিক্স এখানেই আছে,
     *  দেখো syncQBankIfManifestNewer।)
     *  তালিকা দুইবার বানানো এড়াতে (PERF, QBank তালিকা ধীর, 2026-12-11):
     *  অ্যাপ-শুরুতে MainScreen আগেই QBank তালিকা বানিয়ে রাখে, ট্যাবে ফিরে এলে বা
     *  পদবী/পদ চিপ বদলালে তালিকা ইতিমধ্যেই state-এ থাকে — তখন সামনে থেকে আবার
     *  না বানিয়ে শুধু এই যাচাইটুকুই চলে। */
    private fun launchQBankSyncCheck(rebuild: suspend () -> Unit) {
        // PERF: এক ট্যাব-ঢোকায় দুই sync-check নয় — চলমান থাকলে বাদ
        // (onQBankTabEntered-ও একই qbankTabSyncJob ব্যবহার করে)।
        if (qbankTabSyncJob?.isActive == true) return
        qbankTabSyncJob = viewModelScope.launch {
            if (repo.syncQBankIfManifestNewer()) rebuild()
            refreshQBankSyncStatus()
        }
    }

    private suspend fun rebuildQBankPosts() {
        // ── ক্যাশ-ফার্স্ট: Room-এ যা আছে তা দিয়ে তালিকা সাথে সাথে (instant),
        // নেটওয়ার্ক sync পেছনে — ঢুকতেই "MCQ — ০টি / প্রশ্নপত্র নেই" আর নয়।
        // Room একদম খালি হলেই (প্রথমবার) sync-এর জন্য অপেক্ষা। ──
        if (repo.getRoomPosts().isNotEmpty()) {
            buildQBankPosts()
            launchQBankSyncCheck { buildQBankPosts() }
            return
        }
        repo.syncExamAppearances()
        buildQBankPosts()
    }

    /**
     * QBank পদবী-তালিকা: ইনডেক্স থাকলে ইনডেক্স থেকে (৩৬ হাজার সারি না পড়েই),
     * না থাকলে আগের বাল্ক Room-পথ (05dedd8-এর ফিক্সসহ — একবারে পড়া, ক্যাশড
     * টাইপ-ম্যাপ, ব্যাকগ্রাউন্ড সাজানো)। দুই পথেই ক্রম/সাজানো/সিরিয়াল এক —
     * দেখতে একই তালিকা আসে, শুধু উৎস আলাদা।
     */
    // ── PERF (QBank তালিকা memo): তালিকা শুধু তখনই আবার বানানো হয় যখন
    // এর কোনো উপাদান বদলেছে (manifest version / appearances সংখ্যা /
    // progress / ফিল্টার-মোড) — ট্যাবে ফিরে আসা, chip বদলানো, admin
    // rename/delete-এ আর ৩৬ হাজার সারি আবার পড়া/সাজানো হয় না। ──
    private var qbankPostsKey: String? = null
    private suspend fun qbankPostsCacheKey(): String {
        val progress = loadProgressMap()
        return "${_state.value.qbankFilterMode}|${repo.qbankSyncStatus().localVersion}|" +
            "${repo.countExamAppearances()}|${progress.size}|${progress.hashCode()}"
    }

    private suspend fun buildQBankPosts() {
        val key = qbankPostsCacheKey()
        if (key == qbankPostsKey && _state.value.qbankPosts.isNotEmpty()) {
            _state.update { it.copy(isLoading = false) }
            return
        }
        val index = repo.getPersistedQBankIndex()
        if (index != null) buildQBankPostsFromIndex(index)
        else buildQBankPostsFromRoom()
        qbankPostsKey = key
    }

    /** ইনডেক্সের (পদ × প্রতিষ্ঠান × সাল × ধরন) সংখ্যা থেকে তালিকা — একটা
     *  appearance-সারিও পড়া হয় না। linkedQuestionIds খালি থাকে (YEAR
     *  মোডের মতোই) — পেপার খুললে Room থেকে আনা হয় (resolvePaperQuestionIds)।
     *  doneQ শুধু উত্তর-দেওয়া প্রশ্নগুলোর ছোট প্রজেকশন থেকে গোনা হয়। */
    private suspend fun buildQBankPostsFromIndex(index: com.hanif.smartstudy.data.model.QBankIndex) {
        val posts        = repo.getRoomPosts()
        val institutions = repo.getRoomInstitutions().associateBy { it.institutionId }
        val progressMap  = loadProgressMap()
        val doneCounts   = computeQBankDoneCounts(index, progressMap)
        // ── PERF: group/sort — Main থ্রেডে নয়, ব্যাকগ্রাউন্ডে (05dedd8-এর মতোই)। ──
        val entries = withContext(Dispatchers.Default) {
            posts.mapNotNull { post ->
                val idxPost = index.posts[post.postId] ?: return@mapNotNull null
                // একই (প্রতিষ্ঠান, সাল) দুইবার থাকলে (publish-এর ডুপ্লিকেট) এক করে নাও
                val mergedPapers = idxPost.papers.groupBy { it.institutionId to com.hanif.smartstudy.util.YearFormat.latin(it.year) }
                    .map { (_, grp) ->
                        grp.reduce { a, b -> a.copy(mcq = a.mcq + b.mcq, written = a.written + b.written, addedRank = maxOf(a.addedRank, b.addedRank)) }
                    }
                val subTopics = mergedPapers.mapNotNull { paper ->
                    val instName = institutions[paper.institutionId]?.name?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    val yLatin = com.hanif.smartstudy.util.YearFormat.latin(paper.year)
                    val yBn    = if (yLatin.isBlank()) "" else com.hanif.smartstudy.util.YearFormat.toBn(yLatin)
                    val title  = if (yBn.isBlank()) instName else "$instName - $yBn"
                    listOf(0 to paper.mcq, 1 to paper.written).filter { it.second > 0 }.map { (type, count) ->
                        SubTopicEntry(
                            name              = title,
                            subject           = post.name,
                            totalQ            = count,
                            doneQ             = doneCounts[QBankPaperKey(post.postId, paper.institutionId, yLatin, type)] ?: 0,
                            subjectId         = post.postId,
                            topicId           = paper.institutionId,
                            linkedQuestionIds = emptyList(),
                            mcqCount          = if (type == 0) count else 0,
                            writtenCount      = if (type == 1) count else 0,
                            years             = if (yBn.isBlank()) emptyList() else listOf(yBn),
                            paperType         = type,
                            paperYear         = yBn,
                            paperInst         = instName,
                            addedRank         = paper.addedRank
                        )
                    }
                }.flatten().let { sortQBankPapers(it) }.let { l -> qbankSerial(l) }
                if (subTopics.isEmpty()) return@mapNotNull null
                SubjectEntry(
                    name      = post.name,
                    totalQ    = subTopics.sumOf { it.totalQ },
                    doneQ     = subTopics.sumOf { it.doneQ },
                    subTopics = subTopics,
                    subjectId = post.postId,
                    years     = yearsNewestFirst(idxPost.papers.map { it.year })
                )
            }.sortedBy { it.name }
                .let { l -> com.hanif.smartstudy.util.QBankOrderStore.apply(com.hanif.smartstudy.util.QBankOrderStore.POST, l) { it.subjectId } }
                // ── শিক্ষক নিবন্ধন: একই পদবী কিন্তু প্রতিষ্ঠান আলাদা হলে
                // প্রশ্নপত্র মার্জ না হয়ে আলাদা কার্ড হবে (buildQBankPostsFromRoom-এর মতোই)। ──
                .flatMap { e -> splitNibondhonByInstitution(e) }
        }

        Log.d("QuizVM", "rebuildQBankPosts(index): ${entries.size}")
        _state.update { it.copy(qbankPosts = entries, isLoading = false) }
    }

    /** একটা প্রশ্নপত্রের চাবি (doneQ গোনার জন্য)। */
    private data class QBankPaperKey(
        val postId: String,
        val institutionId: String,
        val yearLatin: String,
        val paperType: Int
    )

    /**
     * doneQ — শুধু উত্তর-দেওয়া প্রশ্নগুলোর জন্য: progressMap-এর "QBANK:<id>"
     * কীগুলো থেকে Room-এ ওই প্রশ্নগুলোর (পদ, প্রতিষ্ঠান, সাল) এনে প্রতি পত্রে
     * গোনা হয়। ধরন (MCQ/লিখিত) typeMap থেকে; typeMap-এ না থাকলে ইনডেক্সের
     * সংখ্যাগরিষ্ঠ ধরন (লিখিত > MCQ হলে লিখিত) — qbankPapers-এর majority-
     * fallback-এর কাছাকাছি অনুমান; typeMap-এ থাকলে হুবহু মেলে।
     * উত্তর-দেওয়া প্রশ্ন না থাকলে কোনো কোয়েরিই চলে না।
     */
    private suspend fun computeQBankDoneCounts(
        index: com.hanif.smartstudy.data.model.QBankIndex,
        progressMap: Set<String>
    ): Map<QBankPaperKey, Int> {
        val attemptedIds = progressMap.mapNotNull { key ->
            if (key.startsWith("QBANK:")) key.removePrefix("QBANK:").takeIf { it.isNotBlank() } else null
        }.toSet()
        if (attemptedIds.isEmpty()) return emptyMap()
        val keys = repo.getAttemptedAppearanceKeys(attemptedIds.toList())
        if (keys.isEmpty()) return emptyMap()
        val typeMap = repo.getQBankTypeMap()
        val counts = HashMap<QBankPaperKey, Int>()
        // একই প্রশ্ন একই পত্রে দুই appearance-রো থাকলে একবারই গুনবে (Room-পথের distinct-এর মতো)
        val seen = HashSet<String>()
        for (k in keys) {
            val yLatin = com.hanif.smartstudy.util.YearFormat.latin(k.year)
            val dedupKey = "${k.questionId}|${k.postId}|${k.institutionId}|$yLatin"
            if (!seen.add(dedupKey)) continue
            // একই (প্রতিষ্ঠান, সাল) দুইবার থাকলে (publish-এর ডুপ্লিকেট) সংখ্যা যোগ করে নাও — তালিকার merge-এর মতোই
            val matchingPapers = index.posts[k.postId]?.papers?.filter {
                it.institutionId == k.institutionId && com.hanif.smartstudy.util.YearFormat.latin(it.year) == yLatin
            }.orEmpty()
            if (matchingPapers.isEmpty()) continue
            val written = matchingPapers.sumOf { it.written }
            val mcq = matchingPapers.sumOf { it.mcq }
            val isWritten = typeMap[k.questionId] ?: (written > mcq)
            val key = QBankPaperKey(k.postId, k.institutionId, yLatin, if (isWritten) 1 else 0)
            counts[key] = (counts[key] ?: 0) + 1
        }
        return counts
    }

    private suspend fun buildQBankPostsFromRoom() {
        val posts        = repo.getRoomPosts()
        val institutions = repo.getRoomInstitutions().associateBy { it.institutionId }
        val progressMap  = loadProgressMap()
        val typeMap = repo.getQBankTypeMap()   // কার্ডে MCQ/লিখিত আলাদা গোনার জন্য (Room + Exam_Appearances qtype)
        // ── PERF (QBank তালিকা ধীর, 2026-12-11): আগে প্রতিটা পদের জন্য আলাদা
        // কোয়েরি (শত শত) চলত — এখন একবারে পুরো টেবিল এনে মেমরিতে ভাগ করা হয়। ──
        val appearancesByPost = repo.getRoomAllAppearances().groupBy { it.postId }
        // ── PERF: ৩৬ হাজার রো-র group/sort — Main থ্রেডে নয়, ব্যাকগ্রাউন্ডে। ──
        val entries = withContext(Dispatchers.Default) {
            posts.map { post ->
                val appearances   = appearancesByPost[post.postId].orEmpty()
                val byInstitution = appearances.groupBy { it.institutionId }
                // ── প্রশ্নপত্র-ভিত্তিক: প্রতিষ্ঠান × সাল × ধরন (MCQ/লিখিত) প্রতিটা আলাদা কার্ড — দেখো qbankPapers() ──
                val subTopics = byInstitution.flatMap { (instId, apps) ->
                    val instName = institutions[instId]?.name?.takeIf { it.isNotBlank() } ?: return@flatMap emptyList<SubTopicEntry>()
                    qbankPapers(apps, instName, post.name, instId, post.postId, typeMap, progressMap)
                }.let { sortQBankPapers(it) }.let { l -> qbankSerial(l) }
                SubjectEntry(
                    name      = post.name,
                    totalQ    = subTopics.sumOf { it.totalQ },
                    doneQ     = subTopics.sumOf { it.doneQ },
                    subTopics = subTopics,
                    subjectId = post.postId,
                    years     = yearsNewestFirst(appearances.map { it.year })
                )
            }.filter { it.subTopics.isNotEmpty() }.sortedBy { it.name }
                .let { l -> com.hanif.smartstudy.util.QBankOrderStore.apply(com.hanif.smartstudy.util.QBankOrderStore.POST, l) { it.subjectId } }
                // ── শিক্ষক নিবন্ধন: একই পদবী (যেমন "১০ম শিক্ষক নিবন্ধন") কিন্তু প্রতিষ্ঠান আলাদা
                // (কলেজ পর্যায় / স্কুল পর্যায়) হলে প্রশ্নপত্র মার্জ না হয়ে আলাদা কার্ড হবে:
                // "১০ম শিক্ষক নিবন্ধন, কলেজ পর্যায়" ও "১০ম শিক্ষক নিবন্ধন, স্কুল পর্যায়"।
                // সিরিয়াল apply হয়ে যাওয়ার পরে ভাঙা হয়, তাই আগের ক্রম অক্ষুণ্ণ থাকে ──
                .flatMap { e -> splitNibondhonByInstitution(e) }
        }

        Log.d("QuizVM", "rebuildQBankPosts: ${entries.size}")
        _state.update { it.copy(qbankPosts = entries, isLoading = false) }
    }

    /** নিবন্ধন ক্যাটাগরির পদবীকে প্রতিষ্ঠান ধরে আলাদা SubjectEntry-তে ভাঙে (নাম = "পদবী, প্রতিষ্ঠান")।
     *  subjectId = আসল postId-ই থাকে, যাতে Admin Rename/Delete/Move আগের মতোই পদবীর ওপর কাজ করে। */
    private fun splitNibondhonByInstitution(e: SubjectEntry): List<SubjectEntry> {
        val isNibondhon = com.hanif.smartstudy.util.QBankCategory.matches(
            listOf(e.name) + e.subTopics.map { it.paperInst.ifBlank { it.name } }, "নিবন্ধন"
        )
        if (!isNibondhon || e.subTopics.isEmpty()) return listOf(e)
        // প্রশ্নপত্র (প্রতিষ্ঠান×সাল×ধরন) এখন subTopics — তাই প্রতিষ্ঠান ধরে (topicId = instId) গ্রুপ করে কার্ড ভাঙা হয়
        return e.subTopics.groupBy { it.topicId }.values.map { grp ->
            val instLabel = grp.first().paperInst.ifBlank { grp.first().name }
            val sameName = instLabel.trim().equals(e.name.trim(), ignoreCase = true)
            SubjectEntry(
                name      = if (sameName) e.name else e.name + ", " + instLabel,
                totalQ    = grp.sumOf { it.totalQ },
                doneQ     = grp.sumOf { it.doneQ },
                subTopics = grp,
                subjectId = e.subjectId
            )
        }
    }

    /**
     * ইনডেক্স-বিল্ড পেপার-এন্ট্রির linkedQuestionIds খালি থাকে — পেপার খুলতে
     * Room থেকে ওই পদের appearance পড়ে একই qbankPapers-ভাগে ID বের করা হয়,
     * তাই ধরন-ভাগ (MCQ/লিখিত) তালিকার মতোই হুবহু মেলে। Room-পথের এন্ট্রিতে
     * ID আগেই থাকে, তখন কিছুই করা হয় না। Room-এ ওই পদের সারি না থাকলে
     * একবার শার্ড sync-এর চেষ্টা হয় (ইনডেক্স থাকলে)।
     */
    private suspend fun resolvePaperQuestionIds(entry: SubTopicEntry): List<String> {
        if (entry.linkedQuestionIds.isNotEmpty()) return entry.linkedQuestionIds
        // ── PERF (পেপার-খোলা ধীর): আগে পুরো পদের সব appearance পড়ে qbankPapers
        // দিয়ে আবার ভাগ করা হতো — এখন শুধু ওই (পদ+প্রতিষ্ঠান)-এর সারি আসে,
        // সাল+ধরন মেমরিতে ছাঁকা হয় (qbankPapers-এর majority-fallback নিয়ম একই)।
        var apps = try { repo.getRoomAppearancesForPaper(entry.subjectId, entry.topicId) } catch (e: Exception) { emptyList() }
        if (apps.isEmpty()) {
            try { repo.syncQBankShardForPost(entry.subjectId) } catch (e: Exception) {
                Log.w("QuizVM", "resolvePaperQuestionIds shard sync failed: ${e.message}")
            }
            apps = try { repo.getRoomAppearancesForPaper(entry.subjectId, entry.topicId) } catch (e: Exception) { emptyList() }
        }
        if (apps.isEmpty()) return emptyList()
        val typeMap = repo.getQBankTypeMap()
        val yLatin = com.hanif.smartstudy.util.YearFormat.latin(entry.paperYear)
        val yearIds = apps.filter { com.hanif.smartstudy.util.YearFormat.latin(it.year) == yLatin }
            .map { it.questionId }.distinct()
        if (yearIds.isEmpty()) return emptyList()
        fun majority(ids: List<String>): Boolean? {
            val t = ids.mapNotNull { typeMap[it] }
            if (t.isEmpty()) return null
            val w = t.count { it }
            return w > t.size - w
        }
        val fallback = majority(yearIds) ?: majority(apps.map { it.questionId }.distinct()) ?: false
        return if (entry.paperType == 1) yearIds.filter { typeMap[it] ?: fallback }
        else yearIds.filter { !(typeMap[it] ?: fallback) }
    }

    /**
     * ── PERF (পেপার-খোলা ধীর): আগে map+sort Main থ্রেডে চলত, আর isMastered/
     * isStudyDone/isWeak প্রতিটা প্রশ্নে prefs থেকে পুরো set কপি করত।
     * এখন set তিনটে একবার snapshot নিয়ে ম্যাপ+সর্ট ব্যাকগ্রাউন্ডে
     * (Dispatchers.Default) হয় — ফলাফল একই, শুধু দ্রুত। ──
     */
    private suspend fun loadPaperItems(ids: List<String>, tag: String, bookmarks: Set<String>): List<QuestionItem> {
        if (ids.isEmpty()) return emptyList()
        val raw = repo.getRoomQuestionsByIds(StudyMode.QBANK.name, ids, tag)
        return withContext(Dispatchers.Default) {
            val progressSet = prefs.getStringSet("progress", emptySet()) ?: emptySet()
            val wrongSet = prefs.getStringSet("wrong_q_ids", emptySet()) ?: emptySet()
            val doneSet = prefs.getStringSet("study_done_ids", emptySet()) ?: emptySet()
            val weakTopics = loadWeakTopics().map { it.subTopic }.toSet()
            // ── পত্র আবার খুললে প্রশ্নের ক্রম (মালিকের নির্দেশ, 2026-12-25):
            // দেখিনি (0) → skip করা (1) → ভুল (2, শেষে আবার try) ; সঠিক (3)
            // মূল তালিকায় নয়, expand বাটনে ভরা উত্তরসহ দেখা যাবে।
            // উত্তর save থাকে SharedPreferences-এ (QBankPaperProgressStore),
            // আগের build-এর উত্তর save না থাকলে পুরনো progress/wrong তালিকা
            // দিয়েই সঠিক/ভুল বোঝা হয় (সঠিকের ভরা অপশন = সঠিক অপশনটাই)। ──
            val store = com.hanif.smartstudy.util.QBankPaperProgressStore
            val seenSet = store.seenIds(getApplication<Application>())
            val saved = store.savedAnswers(getApplication<Application>(), raw.map { it.id })
            raw.map { q ->
                val ans = saved[q.id]
                val legacyCorrect = q.id.isNotBlank() &&
                    progressSet.contains("QBANK:${q.id}") && !wrongSet.contains("qbank:${q.id}")
                val isCorrect = ans?.isCorrect ?: legacyCorrect
                val isWrong = if (ans != null) !ans.isCorrect else wrongSet.contains("qbank:${q.id}")
                val group = when {
                    isCorrect -> 3
                    isWrong -> 2
                    seenSet.contains(q.id) -> 1
                    else -> 0
                }
                val filled: AnswerState = when {
                    group != 3 -> AnswerState.Unanswered
                    q.isWritten() -> AnswerState.WrittenSubmitted(
                        ans?.writtenText?.takeIf { it.isNotBlank() } ?: q.answer, 100, true)
                    else -> AnswerState.McqSelected(
                        ans?.option?.takeIf { it in 1..4 } ?: q.correctOptionIndex(), true)
                }
                q.copy(
                    isBookmarked = bookmarks.contains(q.id),
                    isWeakTopic = weakTopics.contains(q.subTopic),
                    isStudyDone = doneSet.contains(q.id),
                    answerState = filled,
                    paperGroup = group
                )
            }.sortedWith(compareBy<QuestionItem> { it.paperGroup }.thenBy { it.isStudyDone })
        }
    }

    /** পদ-মোডের depth0 → একটা পদ বাছাই — নেস্টেড ডেটা আগে থেকেই qbankPosts-এ আছে,
     *  তাই selectQBankInstitution()-এর মতোই নতুন করে fetch লাগে না। */
    fun selectQBankPost(postName: String) {
        val entry = _state.value.qbankPosts.find { it.name == postName }
        _state.update {
            it.copy(
                qbankSelectedPost = postName,
                qbankInstitutionsUnderPost = entry?.subTopics ?: emptyList(),
                qbankSearchQuery = ""
            )
        }
        // প্রশ্নপত্রের তালিকা দেখানোর ফাঁকে সামনের কয়েকটি পত্র CDN থেকে এনে রাখো —
        // ট্যাপ করলেই যেন সঙ্গে সঙ্গে খুলে যায় (শুধু CDN, GAS prefetch নয়)
        val papers = entry?.subTopics ?: emptyList()
        if (papers.isNotEmpty()) {
            viewModelScope.launch {
                // PERF: ইনডেক্স-বিল্ড এন্ট্রির linkedQuestionIds খালি থাকে — তাই
                // ট্যাপের সময় শার্ড sync-এর অপেক্ষা লাগত। তালিকা দেখানোর ফাঁকেই
                // এই পদের শার্ড Room-এ এনে রাখো, ট্যাপে সাথে সাথে খুলবে।
                entry?.subjectId?.let { postId ->
                    try { repo.syncQBankShardForPost(postId) } catch (e: Exception) {
                        Log.w("QuizVM", "shard prefetch failed: ${e.message}")
                    }
                }
                papers.take(3).forEach { paper ->
                    try { repo.prefetchQBankPaper(paper.linkedQuestionIds) } catch (e: Exception) {
                        Log.w("QuizVM", "prefetchQBankPaper failed: ${e.message}")
                    }
                }
            }
        }
    }

    /** পদবী কার্ড ট্যাপ → প্রতিষ্ঠান-লিস্ট এড়িয়ে সরাসরি প্রশ্নপত্র, যদি পদবীর আন্ডারে ঠিক ১টা
     *  প্রতিষ্ঠান থাকে। qbankSelectedPost ইচ্ছা করেই সেট করা হয় না — তাহলে প্রশ্নপত্র থেকে
     *  back করলে প্রতিষ্ঠান-লিস্ট না দেখিয়ে সরাসরি পদবী-লিস্টে ফেরে (দেখো qbankFilterBack)।
     *  ১টার বেশি প্রতিষ্ঠান থাকলে আগের মতো প্রতিষ্ঠান-লিস্ট দেখায়। */
    fun selectQBankPostDirect(postName: String) {
        val entry = _state.value.qbankPosts.find { it.name == postName }
        val only  = entry?.subTopics?.singleOrNull()
        if (entry == null || only == null) {
            selectQBankPost(postName)
            return
        }
        _state.update { it.copy(qbankInstitutionsUnderPost = entry.subTopics, qbankDirectPost = postName) }
        selectQBankInstitutionUnderPost(only.name)
    }

    /** ক্যাটাগরি তালিকা থেকে প্রশ্নপত্র ট্যাপ: পদবী ধরে সেই পদের প্রশ্নপত্র-লিস্ট সেট করে
     *  সরাসরি প্রশ্নপত্র খোলে। ধরন (MCQ/লিখিত) UI আগেই QBankTypeScope.part-এ বসিয়ে দেয়,
     *  findPaper সেটা দিয়ে একই নামের দুই ধরনের মধ্যে সঠিকটা বাছে। back করলে
     *  qbankSelectedPost থেকে যায় বলে পদবীর প্রশ্নপত্র-লিস্ট আসে (আগের আচরণ)। */
    fun selectQBankCategoryPaper(postName: String, paperName: String) {
        val entry = _state.value.qbankPosts.find { it.name == postName } ?: return
        _state.update {
            it.copy(
                qbankSelectedPost = postName,
                qbankInstitutionsUnderPost = entry.subTopics,
                qbankSearchQuery = ""
            )
        }
        selectQBankInstitutionUnderPost(paperName)
    }

    /** পদ-মোডের depth1 → একটা প্রতিষ্ঠান বাছাই — appearance-linked questionId গুলো দিয়ে
     *  সরাসরি Room থেকে ফ্ল্যাট প্রশ্ন-লিস্ট। navigateToSubTopic() রিইউজ করা যায়নি কারণ
     *  এই ডেটার জন্য কোনো raw subject/sub_topic টেক্সট ম্যাচ নেই, শুধু Exam_Appearances-এর
     *  questionId লিংক আছে — ঠিক selectQBankYear()-এর মতোই সরাসরি ফ্ল্যাট-লোড প্যাটার্ন। */
    fun selectQBankInstitutionUnderPost(institutionName: String) {
        val entry = _state.value.qbankInstitutionsUnderPost.findPaper(institutionName) ?: return
        timerJob?.cancel()
        // ── FIX ("প্রতিষ্ঠান/পদের ভিতর ঢুকলে ৪-৫ সেকেন্ড 'ডেটা আসেনি' দেখায়, তারপর
        // নিজে থেকেই ঠিক হয়ে যায়" — দেখো selectQBankDesignationUnderInstitution/
        // selectQBankYear-এর একই ফিক্সের কমেন্ট, root cause অভিন্ন): isLoading=true +
        // questions খালি না করায় ensureRoomQuestionsByIds নেটওয়ার্ক-কল চলাকালীন UI
        // স্টেল/খালি অবস্থায় ভুল করে "ডেটা আসেনি" দেখিয়ে দিত। ──
        _state.update {
            it.copy(
                // শুধু ডেপথ/ডিসপ্লে প্লেসহোল্ডার (YEAR মোডের "সাল" প্যাটার্নেই) — আসল
                // subject/subTopic pair না, তাই এখান থেকে কোনো raw Room subject/subTopic
                // query হয় না (নিচে entry.linkedQuestionIds দিয়েই সরাসরি হয়)
                navPath = NavPath("পদ", institutionName),
                currentPage = 0,
                qbankSearchQuery = "",
                isLoading = true,
                questions = emptyList(),
                totalQuestions = 0,
                error = null
            )
        }
        viewModelScope.launch {
            val user     = session.getCurrentUser().withQuizOwnAudience()
            val adminTag = quizAdminTag(user)
            val tag = com.hanif.smartstudy.util.AudienceFilter.audienceGroupOf(user)
                .let { if (user?.isAdmin() == true && adminTag.isNotBlank()) adminTag else it }
            val bookmarks = _state.value.bookmarkedIds

            // ── QBank ইনডেক্স+শার্ড (ধাপ ১): ইনডেক্স-বিল্ড এন্ট্রির linkedQuestionIds
            // খালি থাকে — পেপার খুলতে Room থেকে ওই পদের appearance পড়ে ID বের
            // করা হয় (Room-পথের এন্ট্রিতে ID আগেই থাকে, তখন কিছুই বদলায় না)। ──
            val ids = resolvePaperQuestionIds(entry)

            // ── PERF (পেপার-খোলা ধীর): আগে ensureRoomQuestionsByIds (নেটওয়ার্ক)
            // শেষ হওয়ার পরেই Room পড়া হতো — এখন Room-এ যা আছে তা সাথে সাথে
            // দেখায়, নেটওয়ার্ক-ensure পেছনে চলে, নতুন প্রশ্ন এলে একবার টাটকা হয়।
            fun publish(list: List<QuestionItem>, first: Boolean) {
                _state.update {
                    if (first) it.copy(
                        questions      = list,
                        totalQuestions = list.size,
                        currentPage    = 0,
                        isQuizActive   = true,
                        showResult     = false,
                        result         = null,
                        answeredCount  = list.count { it.answerState !is AnswerState.Unanswered },
                        timerSec       = 0,
                        isLoading      = false,
                        error          = if (list.isEmpty()) "কোনো প্রশ্ন পাওয়া যায়নি" else null
                    ) else it.copy(
                        questions      = list,
                        totalQuestions = list.size,
                        isLoading      = false
                    )
                }
                if (first) startTimer(list.size)
            }
            var items = loadPaperItems(ids, tag, bookmarks)
            if (items.isNotEmpty()) publish(items, first = true)

            // ── FIX ("০/০ প্রশ্ন" বাগ): Room-এ না-থাকা linkedQuestionId গুলো
            // GAS থেকে টার্গেটেড এনে ক্যাশ করে নাও, তারপর Room থেকে আবার পড়ো ──
            repo.ensureRoomQuestionsByIds(StudyMode.QBANK.name, ids)
            val fresh = loadPaperItems(ids, tag, bookmarks)
            if (fresh.size != items.size || items.isEmpty()) publish(fresh, first = items.isEmpty())

        }
    }

    // ═════════════════════════════════════════════════════════
    // App feature request ৩: QBank Admin (পদবী/প্রতিষ্ঠান/সাল-এর উপর Rename/Delete/Move)
    // — Quiz-এর Subject/SubTopic AdminMenuButton (SubjectListScreen.kt) ঠিক একই ভাবে
    // এখানে qbankPosts/qbankInstitutions/qbankYears-এর ওপর কাজ করবে। প্রতিটা action
    // সফল/ব্যর্থ হলে qbankAdminMsg-এ শর্ট মেসেজ বসে (toast-এর মতো UI-তে দেখানো হয়),
    // আর সফল হলে সংশ্লিষ্ট rebuild ফাংশন কল করে লিস্ট রিফ্রেশ হয়।
    // ═════════════════════════════════════════════════════════
    fun clearQBankAdminMsg() { _state.update { it.copy(qbankAdminMsg = null) } }

    /** QBank পদবী/প্রতিষ্ঠান/সাল action-এর ফলাফল Admin Sync ইতিহাসে লেখে (সফল/ব্যর্থ + কারণ) */
    private fun logQBankAdmin(summary: String, ok: Boolean, reason: String? = null) {
        viewModelScope.launch {
            com.hanif.smartstudy.data.local.SyncHistoryStore(getApplication<Application>()).recordDirect(
                type = when {
                    summary.startsWith("Rename") -> "admin_rename"
                    summary.contains("Move") -> "admin_qbank_move"
                    else -> "admin_qbank_delete"
                },
                summary = summary, sheet = "QBank", success = ok, reason = reason)
        }
    }

    /** Post রিনেম — GAS-এর renameReferenceItem (Posts ট্যাব), সফল হলে qbankPosts রিফ্রেশ */
    fun adminRenameQBankPost(postId: String, newName: String) {
        if (!_state.value.isAdmin || postId.isBlank() || newName.isBlank()) return
        viewModelScope.launch {
            when (val r = com.hanif.smartstudy.data.remote.GasContentService.renameReferenceItem("posts", postId, newName)) {
                is ApiResult.Success -> { logQBankAdmin("Rename পদবী → \"$newName\"", true); rebuildQBankPosts(); _state.update { it.copy(qbankAdminMsg = "✅ পদবী rename হয়েছে") } }
                is ApiResult.Error   -> { logQBankAdmin("Rename পদবী → \"$newName\"", false, r.message); _state.update { it.copy(qbankAdminMsg = "❌ ${r.message}") } }
            }
        }
    }

    /** Post ডিলিট — cascade-এ সংশ্লিষ্ট Exam_Appearances রো-ও মুছে যায় (GAS সাইড), মূল প্রশ্ন অক্ষত থাকে */
    fun adminDeleteQBankPost(postId: String) {
        if (!_state.value.isAdmin || postId.isBlank()) return
        viewModelScope.launch {
            when (val r = com.hanif.smartstudy.data.remote.GasContentService.deleteReferenceItem("posts", postId)) {
                is ApiResult.Success -> { logQBankAdmin("পদবী ডিলিট (${_state.value.qbankPosts.find { it.subjectId == postId }?.name ?: postId})", true); rebuildQBankPosts(); _state.update { it.copy(qbankAdminMsg = "🗑️ পদবী ডিলিট হয়েছে") } }
                is ApiResult.Error   -> { logQBankAdmin("পদবী ডিলিট (${_state.value.qbankPosts.find { it.subjectId == postId }?.name ?: postId})", false, r.message); _state.update { it.copy(qbankAdminMsg = "❌ ${r.message}") } }
            }
        }
    }

    /** Post "Move" (merge) — fromPost-এর সব appearance toPost-এ সরে যায়, fromPost এন্ট্রি ডিলিট হয় */
    fun adminMoveQBankPost(fromPostId: String, toPostName: String) {
        if (!_state.value.isAdmin || fromPostId.isBlank() || toPostName.isBlank()) return
        val toPostId = _state.value.qbankPosts.find { it.name == toPostName }?.subjectId
        if (toPostId.isNullOrBlank()) { _state.update { it.copy(qbankAdminMsg = "❌ টার্গেট পদবী খুঁজে পাওয়া যায়নি") }; return }
        viewModelScope.launch {
            when (val r = com.hanif.smartstudy.data.remote.GasContentService.mergeReferenceItem("posts", fromPostId, toPostId)) {
                is ApiResult.Success -> { logQBankAdmin("পদবী Move/merge → \"$toPostName\" (${r.data}টা প্রশ্ন-লিংক)", true); rebuildQBankPosts(); _state.update { it.copy(qbankAdminMsg = "🔀 পদবী move/merge হয়েছে (${r.data}টা প্রশ্ন-লিংক)") } }
                is ApiResult.Error   -> { logQBankAdmin("পদবী Move/merge → \"$toPostName\"", false, r.message); _state.update { it.copy(qbankAdminMsg = "❌ ${r.message}") } }
            }
        }
    }

    /** Institution রিনেম */
    fun adminRenameQBankInstitution(institutionId: String, newName: String) {
        if (!_state.value.isAdmin || institutionId.isBlank() || newName.isBlank()) return
        viewModelScope.launch {
            when (val r = com.hanif.smartstudy.data.remote.GasContentService.renameReferenceItem("institutions", institutionId, newName)) {
                is ApiResult.Success -> { logQBankAdmin("Rename প্রতিষ্ঠান → \"$newName\"", true); rebuildQBankInstitutions(); _state.update { it.copy(qbankAdminMsg = "✅ প্রতিষ্ঠান rename হয়েছে") } }
                is ApiResult.Error   -> { logQBankAdmin("Rename প্রতিষ্ঠান → \"$newName\"", false, r.message); _state.update { it.copy(qbankAdminMsg = "❌ ${r.message}") } }
            }
        }
    }

    /** Institution ডিলিট */
    fun adminDeleteQBankInstitution(institutionId: String) {
        if (!_state.value.isAdmin || institutionId.isBlank()) return
        viewModelScope.launch {
            when (val r = com.hanif.smartstudy.data.remote.GasContentService.deleteReferenceItem("institutions", institutionId)) {
                is ApiResult.Success -> { logQBankAdmin("প্রতিষ্ঠান ডিলিট (${_state.value.qbankInstitutions.find { it.subjectId == institutionId }?.name ?: institutionId})", true); rebuildQBankInstitutions(); _state.update { it.copy(qbankAdminMsg = "🗑️ প্রতিষ্ঠান ডিলিট হয়েছে") } }
                is ApiResult.Error   -> { logQBankAdmin("প্রতিষ্ঠান ডিলিট (${_state.value.qbankInstitutions.find { it.subjectId == institutionId }?.name ?: institutionId})", false, r.message); _state.update { it.copy(qbankAdminMsg = "❌ ${r.message}") } }
            }
        }
    }

    /** Institution "Move" (merge) */
    fun adminMoveQBankInstitution(fromInstitutionId: String, toInstitutionName: String) {
        if (!_state.value.isAdmin || fromInstitutionId.isBlank() || toInstitutionName.isBlank()) return
        val toId = _state.value.qbankInstitutions.find { it.name == toInstitutionName }?.subjectId
        if (toId.isNullOrBlank()) { _state.update { it.copy(qbankAdminMsg = "❌ টার্গেট প্রতিষ্ঠান খুঁজে পাওয়া যায়নি") }; return }
        viewModelScope.launch {
            when (val r = com.hanif.smartstudy.data.remote.GasContentService.mergeReferenceItem("institutions", fromInstitutionId, toId)) {
                is ApiResult.Success -> { logQBankAdmin("প্রতিষ্ঠান Move/merge → \"$toInstitutionName\" (${r.data}টা প্রশ্ন-লিংক)", true); rebuildQBankInstitutions(); _state.update { it.copy(qbankAdminMsg = "🔀 প্রতিষ্ঠান move/merge হয়েছে (${r.data}টা প্রশ্ন-লিংক)") } }
                is ApiResult.Error   -> { logQBankAdmin("প্রতিষ্ঠান Move/merge → \"$toInstitutionName\"", false, r.message); _state.update { it.copy(qbankAdminMsg = "❌ ${r.message}") } }
            }
        }
    }

    /** সাল rename — QBank শিটের সব matching প্রশ্ন-রো-এর year কলাম bulk-update (দুই সাল এক করাও এভাবেই হয়) */
    fun adminRenameQBankYear(oldYear: String, newYear: String) {
        if (!_state.value.isAdmin || oldYear.isBlank() || newYear.isBlank()) return
        viewModelScope.launch {
            when (val r = com.hanif.smartstudy.data.remote.GasContentService.renameQBankYear(oldYear, newYear)) {
                is ApiResult.Success -> { logQBankAdmin("Rename সাল: $oldYear → $newYear (${r.data}টা প্রশ্ন)", true); rebuildQBankYearsPublic(); _state.update { it.copy(qbankAdminMsg = "✅ সাল rename হয়েছে (${r.data}টা প্রশ্ন)") } }
                is ApiResult.Error   -> { logQBankAdmin("Rename সাল: $oldYear → $newYear", false, r.message); _state.update { it.copy(qbankAdminMsg = "❌ ${r.message}") } }
            }
        }
    }

    /** সাল ডিলিট — সেই সালের সব QBank প্রশ্ন ডিলিট হয় (সাবধান — এটা প্রশ্ন-ই মুছে ফেলে, শুধু লিংক না) */
    fun adminDeleteQBankYear(year: String) {
        if (!_state.value.isAdmin || year.isBlank()) return
        viewModelScope.launch {
            when (val r = com.hanif.smartstudy.data.remote.GasContentService.deleteQBankYear(year)) {
                is ApiResult.Success -> { logQBankAdmin("সাল ডিলিট: $year (${r.data}টা প্রশ্ন)", true); rebuildQBankYearsPublic(); _state.update { it.copy(qbankAdminMsg = "🗑️ সালের ${r.data}টা প্রশ্ন ডিলিট হয়েছে") } }
                is ApiResult.Error   -> { logQBankAdmin("সাল ডিলিট: $year", false, r.message); _state.update { it.copy(qbankAdminMsg = "❌ ${r.message}") } }
            }
        }
    }

    /** rebuildQBankYears(content) private, বাইরে থেকে রিফ্রেশ করতে এই পাবলিক wrapper */
    private fun rebuildQBankYearsPublic() {
        viewModelScope.launch {
            rebuildQBankYears(AppContent()) // PERF: getContent() বাদ — param অব্যবহৃত
        }
    }

    /**
     * App feature request ৪: Subject/Topic/QBank Post/Institution-এর ইমুজি বদলানো —
     * লোকাল স্টোরে সাথে সাথে সেভ হয় (UI-তে instant দেখা যায়) + Sheet-এও best-effort
     * লেখা হয় (GAS updateReferenceField, offline/ব্যর্থ হলেও লোকাল কপিটা ঠিকই থাকে)।
     * refType: "subjects" | "topics" | "posts" | "institutions"
     */
    fun adminSetEmoji(refType: String, id: String, emoji: String) {
        if (!_state.value.isAdmin || id.isBlank()) return
        emojiStore.set(refType, id, emoji)
        _state.update {
            val key = "$refType:$id"
            val updated = it.emojiOverrides.toMutableMap()
            if (emoji.isBlank()) updated.remove(key) else updated[key] = emoji
            it.copy(emojiOverrides = updated, qbankAdminMsg = "🎨 ইমুজি বদলানো হয়েছে")
        }
        viewModelScope.launch {
            com.hanif.smartstudy.data.remote.GasContentService.updateReferenceField(refType, id, "emoji", emoji)
        }
    }

    /**
     * প্রতিষ্ঠান/সাল ফিল্টার মোডে থাকা অবস্থায় CoreScreen এই ফাংশন কল করে (generic
     * navigateBack()-এর বদলে) — কারণ generic navigateBack() শুধু পদবী(Designation)-মোডের
     * সাধারণ Subject→SubTopic হায়ারার্কি বোঝে, এই দুই বিশেষ মোডের কাস্টম ধাপ বোঝে না।
     */
    fun qbankFilterBack() {
        when (_state.value.qbankFilterMode) {
            // ── FIX: "পদ" রিপ্লেস হয়ে "পদবী" হয়েছে, একই qbankPosts/qbankSelectedPost
            // state পুনর্ব্যবহার করে — তাই back-লজিকও POST-এর মতোই হবে ──
            QBankFilterMode.DESIGNATION -> when {
                _state.value.navPath.depth() == 2 -> {
                    // প্রশ্ন-লিস্ট থেকে ফেরা: ক্যাটাগরি তালিকা থেকে ঢুকলে পুরো
                    // ক্যাটাগরির প্রশ্নপত্র-তালিকায় ফিরবে (শুধু ওই পদেরটা নয়)
                    timerJob?.cancel()
                    val fromCategory = com.hanif.smartstudy.util.QBankCategory.categoryOpen
                    _state.update {
                        it.copy(
                            navPath = NavPath(), isQuizActive = false, questions = emptyList(),
                            timerSec = 0, showResult = false, result = null,
                            qbankSelectedPost = if (fromCategory) null else it.qbankSelectedPost,
                            qbankInstitutionsUnderPost = if (fromCategory) emptyList() else it.qbankInstitutionsUnderPost,
                            qbankSearchQuery = ""
                        )
                    }
                }
                _state.value.qbankSelectedPost != null -> {
                    // প্রতিষ্ঠান-লিস্ট থেকে পদবী-লিস্টে ফিরে যাও
                    _state.update {
                        it.copy(
                            qbankSelectedPost = null,
                            qbankInstitutionsUnderPost = emptyList(),
                            qbankSearchQuery = ""
                        )
                    }
                }
                else -> {}
            }
            QBankFilterMode.INSTITUTION -> when {
                _state.value.navPath.depth() == 2 -> {
                    // প্রশ্ন-লিস্ট থেকে এই প্রতিষ্ঠানের আন্ডারে পদবী-লিস্টে ফিরে যাও
                    timerJob?.cancel()
                    _state.update {
                        it.copy(
                            navPath = NavPath(), isQuizActive = false, questions = emptyList(),
                            timerSec = 0, showResult = false, result = null
                        )
                    }
                }
                _state.value.qbankSelectedInstitution != null -> {
                    // পদবী-লিস্ট থেকে প্রতিষ্ঠান-লিস্টে ফিরে যাও
                    _state.update {
                        it.copy(
                            qbankSelectedInstitution = null,
                            qbankDesignationsUnderInstitution = emptyList(),
                            qbankSearchQuery = ""
                        )
                    }
                }
                else -> {}
            }
            QBankFilterMode.YEAR -> if (_state.value.qbankSelectedYear != null) {
                // ফ্ল্যাট প্রশ্ন-লিস্ট থেকে সালের লিস্টে ফিরে যাও
                timerJob?.cancel()
                _state.update {
                    it.copy(
                        navPath = NavPath(), qbankSelectedYear = null, isQuizActive = false,
                        questions = emptyList(), timerSec = 0, showResult = false, result = null
                    )
                }
            }
            QBankFilterMode.POST -> when {
                _state.value.navPath.depth() == 2 -> {
                    // প্রশ্ন-লিস্ট থেকে ফেরা: ক্যাটাগরি তালিকা থেকে ঢুকলে পুরো
                    // ক্যাটাগরির প্রশ্নপত্র-তালিকায় ফিরবে (শুধু ওই পদেরটা নয়)
                    timerJob?.cancel()
                    val fromCategory = com.hanif.smartstudy.util.QBankCategory.categoryOpen
                    _state.update {
                        it.copy(
                            navPath = NavPath(), isQuizActive = false, questions = emptyList(),
                            timerSec = 0, showResult = false, result = null,
                            qbankSelectedPost = if (fromCategory) null else it.qbankSelectedPost,
                            qbankInstitutionsUnderPost = if (fromCategory) emptyList() else it.qbankInstitutionsUnderPost,
                            qbankSearchQuery = ""
                        )
                    }
                }
                _state.value.qbankSelectedPost != null -> {
                    // প্রতিষ্ঠান-লিস্ট থেকে পদ-লিস্টে ফিরে যাও
                    _state.update {
                        it.copy(
                            qbankSelectedPost = null,
                            qbankInstitutionsUnderPost = emptyList(),
                            qbankSearchQuery = ""
                        )
                    }
                }
                else -> {}
            }
            else -> {}
        }
    }

    // ═════════════════════════════════════════════════════════
    // Admin: ইনলাইন সাবজেক্ট/সাবটপিক ক্রম সাজানো
    // (Subject List / SubTopic List screen-এই ▲▼ বাটন চেপে — Admin Panel এ আলাদা
    //  করে যেতে হয় না। যেহেতু এই স্ক্রিন আগে থেকেই mode (Quiz/QBank/Study) আর
    //  audience tag অনুযায়ী filter হয়ে subjects/subTopics দেখায়, এখানে সরাসরি
    //  ক্রম বদলালে সেটা ঠিক ওই mode এর জন্যই সংরক্ষিত হয় — অন্য mode প্রভাবিত হয় না।)
    // ═════════════════════════════════════════════════════════

    /** Admin "ক্রম সাজান" বাটনে চাপলে ▲▼ controls toggle হয় */
    fun toggleReorderMode() {
        if (!_state.value.isAdmin) return
        _state.update {
            val turningOn = !it.isReorderMode
            // টপিক-লিস্টে (depth 1): সাজানোর মোডে admin আসল সিরিয়াল-ক্রম দেখে (সম্পন্ন-নিচে-নামা
            // বন্ধ), বেরোলে আবার সবার মতো স্বাভাবিক ভিউ — দেখো util/TopicOrdering
            val list = if (it.navPath.depth() == 1 && it.subTopics.isNotEmpty()) {
                if (turningOn) com.hanif.smartstudy.util.TopicOrdering.serialOrder(it.subTopics)
                else           com.hanif.smartstudy.util.TopicOrdering.displayOrder(it.subTopics)
            } else it.subTopics
            it.copy(isReorderMode = turningOn, orderSavedMsg = null, subTopics = list)
        }
    }

    /** Subject list এ একটা subject উপরে/নিচে সরানো — শুধু local state, সাথে সাথেই Firebase এ সংরক্ষণ হয় */
    fun moveSubject(fromIndex: Int, toIndex: Int) {
        if (!_state.value.isAdmin) return
        val list = _state.value.subjects.toMutableList()
        if (fromIndex !in list.indices || toIndex !in list.indices) return
        val item = list.removeAt(fromIndex)
        list.add(toIndex, item)
        _state.update { it.copy(subjects = list) }
        persistSubjectOrder(list.map { it.name })
    }

    /** SubTopic list এ একটা টপিক উপরে/নিচে সরানো — UI-তে সাজানোর মোডে যে (সিরিয়াল) ক্রম দেখানো
     *  হয় সেটার ওপরেই কাজ করে; সাথে সাথে Room-এ, তারপর Sheet-এ (topicId-ভিত্তিক) সেভ হয়। */
    fun moveSubTopic(fromIndex: Int, toIndex: Int) {
        if (!_state.value.isAdmin) return
        val subject = _state.value.navPath.subject ?: return
        val list = com.hanif.smartstudy.util.TopicOrdering.serialOrder(_state.value.subTopics).toMutableList()
        if (fromIndex !in list.indices || toIndex !in list.indices) return
        val item = list.removeAt(fromIndex)
        list.add(toIndex, item)
        applyTopicOrder(subject, list)
    }

    /**
     * নতুন ক্রম (সিরিয়াল ১,২,৩…) স্টেটে বসিয়ে সেভ শুরু করে। সিরিয়াল topicId-ভিত্তিক — Rename/Move
     * করলেও হারায় না। topicId ফাঁকা (Room-এ এখনো resolve হয়নি) এমন টপিক থাকলে সেভ করা যায় না।
     */
    private fun applyTopicOrder(subject: String, ordered: List<SubTopicEntry>) {
        val real = ordered.filterNot { it.isModelTest }
        if (real.any { it.topicId.isBlank() }) {
            _state.update { it.copy(orderSavedMsg = "⚠️ কিছু টপিকের id এখনো লোড হয়নি — রিফ্রেশ করে আবার চেষ্টা করুন") }
            return
        }
        var n = 0
        val withSerial = ordered.map { if (it.isModelTest) it else it.copy(sortOrder = ++n) }
        _state.update {
            it.copy(subTopics = if (it.isReorderMode) withSerial
                                else com.hanif.smartstudy.util.TopicOrdering.displayOrder(withSerial))
        }
        persistTopicOrder(real.mapIndexed { idx, e -> e.topicId to (idx + 1) }.toMap())
    }

    private var orderSaveJob: Job? = null

    /**
     * বর্তমান subjects ক্রম অনুযায়ী ১,২,৩... সিরিয়াল বানিয়ে এই mode+tag এর জন্য Firebase এ সেভ করো।
     *
     * ⚠️ আগে এখানে শুধু Firebase কল success হলেই লোকাল cache patch হতো — মানে নেট/quota
     * সমস্যায় কল fail করলে reorder-টা কোথাও সংরক্ষিতই হতো না (admin অ্যাপ বন্ধ করে খুললেই
     * আগের ক্রম ফিরে আসত), আর সফল হলেও meta touch না হওয়ায় বাকি ইউজাররা নতুন ক্রম দেখতে
     * পেত না periodic full-resync-এর আগ পর্যন্ত।
     *
     * এখন: (adminEditQuestion-এর মতোই প্যাটার্নে)
     * ১) লোকাল cache-এ সবসময় সাথে সাথে patch হয় — Firebase সফল হোক বা না হোক, admin
     *    এই মুহূর্তেই আর অ্যাপ রিস্টার্টের পরও ঠিক ক্রম দেখবে।
     * ২) অফলাইন হলে সরাসরি Firebase কল না করে PendingQueue-তে রাখা হয়।
     * ৩) অনলাইনে কল fail করলে (quota/network) — PendingQueue-তে রাখা হয় + SyncWorker
     *    ব্যাকগ্রাউন্ডে auto-retry করবে নেট/quota ঠিক হলে।
     * ৪) সফল হলে FirebaseDataService.adminSetSubjectOrderBulk এখন নিজেই touchMetaUpdatedAt()
     *    কল করে, তাই বাকি সব ইউজারও পরের sync-এ নতুন ক্রম পেয়ে যাবে।
     */
    private fun persistSubjectOrder(orderedNames: List<String>) {
        val mode = _state.value.mode
        val user = session.getCurrentUser().withQuizOwnAudience()
        val adminTag = quizAdminTag(user)
        val effectiveTag = com.hanif.smartstudy.util.AudienceFilter.audienceGroupOf(user)
            .let { if (user?.isAdmin() == true && adminTag.isNotBlank()) adminTag else it }
        // ── Phase 3 (audience tag audit): reorder সবসময় mode+tag ভিত্তিক আলাদা ক্রম
        // হিসেবে সেভ হয় (persistSubjectOrder/persistSubTopicOrder এর ওপরের কমেন্ট
        // দেখো)। Admin ভুল ট্যাগে (বা admin panel-এ tag না বেছে blank রেখে) সেভ
        // করলে সেটা target audience-এর কাছে কখনোই দেখা যায় না, অথচ admin নিজে
        // (নিজের সেশনের tag দিয়ে) ঠিকই দেখেন বলে বাগটা ধরাই পড়ে না। তাই এখন সেভ
        // হওয়া tag-টা সরাসরি orderSavedMsg-এ দেখানো হচ্ছে, আর tag ফাঁকা থাকলে
        // আলাদা করে সতর্ক করা হচ্ছে — যাতে admin সাথে সাথেই বুঝতে পারেন কোন
        // audience-এর জন্য এই ক্রম প্রযোজ্য হলো। ──
        val tagLabel = effectiveTag.ifBlank { "⚠️ কোনো tag সেট নেই (সব audience-এর ডিফল্ট)" }
        orderSaveJob?.cancel()
        orderSaveJob = viewModelScope.launch {
            _state.update { it.copy(isSavingOrder = true, orderSavedMsg = null) }
            val order = orderedNames.mapIndexed { idx, name -> name to (idx + 1) }.toMap()
            val encodedTag = com.hanif.smartstudy.data.model.AppContent.normalizedTagForPath(effectiveTag)

            // ── Step 1: লোকাল cache-এ সাথে সাথেই patch — ফলাফল যাই হোক ──
            repo.patchSubjectOrderAndPersist(mode.name, encodedTag, order)

            val pendingQueue = com.hanif.smartstudy.data.local.PendingQueue(getApplication<Application>())

            if (!repo.isOnline()) {
                pendingQueue.enqueueAdminReorderSubject(mode.name, effectiveTag, order)
                _state.update { it.copy(isSavingOrder = false,
                    orderSavedMsg = "📴 অফলাইনে সংরক্ষিত (tag: $tagLabel) — net আসলে auto sync হবে") }
                return@launch
            }

            when (val r = com.hanif.smartstudy.data.remote.FirebaseDataService.adminSetSubjectOrderBulk(mode.name, effectiveTag, order)) {
                is com.hanif.smartstudy.data.remote.ApiResult.Success -> {
                    _state.update { it.copy(isSavingOrder = false, orderSavedMsg = "✅ ক্রম সংরক্ষিত হয়েছে (tag: $tagLabel) — এই audience-এর সব ইউজার দেখতে পাবে") }
                }
                is com.hanif.smartstudy.data.remote.ApiResult.Error -> {
                    // Online কিন্তু fail (যেমন Firebase quota শেষ) — queue এ রাখো, লোকাল
                    // cache তো আগেই patch হয়ে গেছে, তাই admin ঠিক ক্রমই দেখবে।
                    pendingQueue.enqueueAdminReorderSubject(mode.name, effectiveTag, order)
                    com.hanif.smartstudy.worker.SyncWorker.scheduleOneTime(getApplication<Application>())
                    _state.update { it.copy(isSavingOrder = false,
                        orderSavedMsg = "⚠️ এখনই sync হয়নি (${r.message}, tag: $tagLabel) — queue-তে রাখা হয়েছে, নেট/quota ঠিক হলে auto sync হবে") }
                }
            }
        }
    }

    /**
     * বর্তমান subTopics ক্রম অনুযায়ী ১,২,৩... সিরিয়াল বানিয়ে এই mode+tag+subject এর জন্য Firebase এ সেভ করো।
     * persistSubjectOrder-এর মতোই প্যাটার্ন — লোকাল cache সবসময় সাথে সাথে patch হয়, আর
     * offline/fail হলে PendingQueue-তে রাখা হয় (SyncWorker ব্যাকগ্রাউন্ডে auto-retry করবে)।
     */
    /**
     * টপিক-সিরিয়াল সেভ (topicId → ১,২,৩…): ১) Room-এ সাথে সাথে (UI ও অফলাইন একই ক্রম দেখায়),
     * ২) Sheet-এর Topics.sort_order-এ (GAS setTopicOrder) — সেখান থেকেই CDN হয়ে সব ইউজারের
     * কাছে যায়। অফলাইন বা ব্যর্থ হলে PendingQueue + SyncWorker পরে পাঠায়; লোকাল ক্রম
     * "override" হিসেবে থেকে যায় (দেখো ContentRepository.saveTopicOrderLocal), তাই admin
     * নিজের ক্রম কখনো হারায় না।
     */
    private fun persistTopicOrder(order: Map<String, Int>) {
        orderSaveJob?.cancel()
        orderSaveJob = viewModelScope.launch {
            _state.update { it.copy(isSavingOrder = true, orderSavedMsg = null) }
            repo.saveTopicOrderLocal(order)

            val pendingQueue = com.hanif.smartstudy.data.local.PendingQueue(getApplication<Application>())
            if (!repo.isOnline()) {
                pendingQueue.enqueueAdminSetTopicOrder(order)
                _state.update { it.copy(isSavingOrder = false,
                    orderSavedMsg = "📴 অফলাইনে সংরক্ষিত — net আসলে auto sync হবে") }
                return@launch
            }
            when (val r = com.hanif.smartstudy.data.remote.GasContentService.setTopicOrder(order)) {
                is com.hanif.smartstudy.data.remote.ApiResult.Success -> {
                    pendingQueue.dropPendingTopicOrder(order.keys)   // পুরনো pending (থাকলে) আর পাঠানো চলবে না
                    _state.update { it.copy(isSavingOrder = false,
                        orderSavedMsg = "✅ ক্রম সংরক্ষিত — সব ইউজার পরের sync-এ এই ক্রম দেখবে") }
                }
                is com.hanif.smartstudy.data.remote.ApiResult.Error -> {
                    pendingQueue.enqueueAdminSetTopicOrder(order)
                    com.hanif.smartstudy.worker.SyncWorker.scheduleOneTime(getApplication<Application>())
                    _state.update { it.copy(isSavingOrder = false,
                        orderSavedMsg = "⚠️ এখনই sync হয়নি (${r.message}) — queue-তে রাখা হয়েছে, পরে auto sync হবে") }
                }
            }
        }
    }


    // ═════════════════════════════════════════════════════════════════════════
    // QBank সিরিয়াল (পদবী / প্রতিষ্ঠান / সাল) — Quiz-এর টপিক-সিরিয়ালের মতোই স্থায়ী।
    // admin ▲▼ বা Serial Manager দিয়ে সাজালে: (১) সাথে সাথে লোকাল স্থায়ী স্টোরে (QBankOrderStore —
    // অনলাইন/অফলাইন/রিফ্রেশ/রিসিঙ্ক/রিস্টার্ট কিছুতেই যায় না), (২) পদবী/প্রতিষ্ঠান হলে Sheet-এ
    // sort_order (সব ইউজারের জন্য; ব্যর্থ/অফলাইনে হলে queue)। সাল-এর কোনো reference-টেবিল নেই,
    // তাই সাল-এর ক্রম admin-এর ডিভাইসে স্থায়ী। নেস্টেড লিস্টের (পদবীর ভেতরে প্রতিষ্ঠান / প্রতিষ্ঠানের
    // ভেতরে পদবী) সাজানোও ওই আইটেমের গ্লোবাল ক্রমেই বসে (স্লট-মার্জ, দেখো mergeOrder)।
    // ═════════════════════════════════════════════════════════════════════════

    private fun qbankSerial(list: List<SubTopicEntry>): List<SubTopicEntry> =
        list.mapIndexed { i, e -> e.copy(sortOrder = i + 1) }

    /** রিনেটওয়ার্ক ছাড়াই বর্তমান স্টেটের সব QBank লিস্ট সংরক্ষিত ক্রমে আবার সাজায় */
    private fun reapplyQBankOrderToState() {
        val S = com.hanif.smartstudy.util.QBankOrderStore
        _state.update { st ->
            st.copy(
                qbankPosts = S.apply(S.POST, st.qbankPosts) { it.subjectId }
                    .map { e -> e.copy(subTopics = qbankSerial(S.apply(S.INSTITUTION, e.subTopics) { it.topicId })) },
                qbankInstitutions = S.apply(S.INSTITUTION, st.qbankInstitutions) { it.subjectId }
                    .map { e -> e.copy(subTopics = qbankSerial(S.apply(S.POST, e.subTopics) { it.topicId })) },
                qbankYears = S.apply(S.YEAR, st.qbankYears) { it.name },
                qbankInstitutionsUnderPost = qbankSerial(S.apply(S.INSTITUTION, st.qbankInstitutionsUnderPost) { it.topicId }),
                qbankDesignationsUnderInstitution = qbankSerial(S.apply(S.POST, st.qbankDesignationsUnderInstitution) { it.topicId })
            )
        }
    }

    private fun commitQBankOrder(kind: String, shownBefore: List<String>, newSeq: List<String>) {
        val S = com.hanif.smartstudy.util.QBankOrderStore
        S.setLocal(kind, S.mergeOrder(S.getLocal(kind), shownBefore, newSeq))
        reapplyQBankOrderToState()
        if (kind == S.YEAR) {
            _state.update { it.copy(orderSavedMsg = "✅ সালের ক্রম সংরক্ষিত (এই ডিভাইসে স্থায়ী)") }
        } else {
            pushQBankOrder(kind)
        }
    }

    private fun pushQBankOrder(kind: String) {
        val S = com.hanif.smartstudy.util.QBankOrderStore
        orderSaveJob?.cancel()
        orderSaveJob = viewModelScope.launch {
            _state.update { it.copy(isSavingOrder = true, orderSavedMsg = null) }
            val refType = if (kind == S.POST) "posts" else "institutions"
            val ids = if (kind == S.POST) repo.getRoomPosts().sortedBy { it.name }.map { it.postId }
                      else repo.getRoomInstitutions().sortedBy { it.name }.map { it.institutionId }
            val order = S.apply(kind, ids) { it }.mapIndexed { i, id -> id to (i + 1) }.toMap()
            val pendingQueue = com.hanif.smartstudy.data.local.PendingQueue(getApplication<Application>())
            if (!repo.isOnline()) {
                pendingQueue.enqueueAdminSetReferenceOrder(refType, order)
                _state.update { it.copy(isSavingOrder = false, orderSavedMsg = "📴 অফলাইনে সংরক্ষিত — net আসলে auto sync হবে") }
                return@launch
            }
            when (val r = com.hanif.smartstudy.data.remote.GasContentService.setReferenceOrder(refType, order)) {
                is com.hanif.smartstudy.data.remote.ApiResult.Success -> {
                    pendingQueue.dropPendingReferenceOrder(refType)
                    _state.update { it.copy(isSavingOrder = false, orderSavedMsg = "✅ ক্রম সংরক্ষিত — সব ইউজার পরের sync-এ এই ক্রম দেখবে") }
                }
                is com.hanif.smartstudy.data.remote.ApiResult.Error -> {
                    pendingQueue.enqueueAdminSetReferenceOrder(refType, order)
                    com.hanif.smartstudy.worker.SyncWorker.scheduleOneTime(getApplication<Application>())
                    _state.update { it.copy(isSavingOrder = false,
                        orderSavedMsg = "⚠️ এখনই sync হয়নি (${r.message}) — queue-তে রাখা হয়েছে, পরে auto sync হবে") }
                }
            }
        }
    }

    private fun qbankTopKind(): String {
        val S = com.hanif.smartstudy.util.QBankOrderStore
        return when (_state.value.qbankFilterMode) {
            QBankFilterMode.INSTITUTION -> S.INSTITUTION
            QBankFilterMode.YEAR        -> S.YEAR
            else                        -> S.POST
        }
    }
    private fun qbankTopList(): List<SubjectEntry> = when (qbankTopKind()) {
        com.hanif.smartstudy.util.QBankOrderStore.INSTITUTION -> _state.value.qbankInstitutions
        com.hanif.smartstudy.util.QBankOrderStore.YEAR        -> _state.value.qbankYears
        else                                                  -> _state.value.qbankPosts
    }
    private fun qbankTopKey(kind: String, e: SubjectEntry) =
        if (kind == com.hanif.smartstudy.util.QBankOrderStore.YEAR) e.name else e.subjectId

    /** QBank টপ-লিস্টে (পদবী/প্রতিষ্ঠান/সাল) ▲▼ — index গুলো এখনকার (আন-ফিল্টার্ড) লিস্টের */
    fun moveQBankTop(from: Int, to: Int) {
        if (!_state.value.isAdmin) return
        val kind = qbankTopKind(); val list = qbankTopList()
        if (from !in list.indices || to !in list.indices) return
        val keys = list.map { qbankTopKey(kind, it) }
        val seq = keys.toMutableList().also { val k = it.removeAt(from); it.add(to, k) }
        commitQBankOrder(kind, keys, seq)
    }

    /** Serial Manager (টপ-লিস্ট) — নামের নতুন ক্রম */
    fun applyQBankTopSerial(orderedNames: List<String>) {
        if (!_state.value.isAdmin) return
        val kind = qbankTopKind(); val list = qbankTopList()
        val byName = list.associateBy { it.name }
        val seq = orderedNames.mapNotNull { byName[it] }.map { qbankTopKey(kind, it) }
        if (seq.size != list.size) return
        commitQBankOrder(kind, list.map { qbankTopKey(kind, it) }, seq)
    }

    private fun qbankNestedKind(): String =
        if (_state.value.qbankFilterMode == QBankFilterMode.INSTITUTION)
            com.hanif.smartstudy.util.QBankOrderStore.POST       // প্রতিষ্ঠানের ভেতরে পদবী
        else com.hanif.smartstudy.util.QBankOrderStore.INSTITUTION // পদবীর ভেতরে প্রতিষ্ঠান
    private fun qbankNestedList(): List<SubTopicEntry> =
        com.hanif.smartstudy.util.TopicOrdering.serialOrder(
            if (_state.value.qbankFilterMode == QBankFilterMode.INSTITUTION) _state.value.qbankDesignationsUnderInstitution
            else _state.value.qbankInstitutionsUnderPost
        )

    /** নেস্টেড লিস্টে (পদবীর ভেতরে প্রতিষ্ঠান / প্রতিষ্ঠানের ভেতরে পদবী) ▲▼ */
    fun moveQBankNested(from: Int, to: Int) {
        if (!_state.value.isAdmin) return
        val list = qbankNestedList().filterNot { it.isModelTest }
        if (from !in list.indices || to !in list.indices) return
        val keys = list.map { it.topicId }
        val seq = keys.toMutableList().also { val k = it.removeAt(from); it.add(to, k) }
        commitQBankOrder(qbankNestedKind(), keys, seq)
    }

    fun applyQBankNestedSerial(orderedNames: List<String>) {
        if (!_state.value.isAdmin) return
        val list = qbankNestedList().filterNot { it.isModelTest }
        val byName = list.associateBy { it.name }
        val seq = orderedNames.mapNotNull { byName[it] }.map { it.topicId }
        if (seq.size != list.size) return
        commitQBankOrder(qbankNestedKind(), list.map { it.topicId }, seq)
    }

    fun clearOrderSavedMsg() { _state.update { it.copy(orderSavedMsg = null) } }

    // ── Phase 4 (Serial Manager): admin সরাসরি প্রতিটা subject-এর পাশে নাম্বার
    // বসিয়ে দিলে (ড্র্যাগ না করে), এই ফাংশন সেই নাম্বার-অনুযায়ী সাজানো নামের লিস্ট
    // নিয়ে ঠিক moveSubject()-এর মতোই লোকাল state আপডেট করে persistSubjectOrder()
    // কল করে — একই অফলাইন-সেফ/sync পাইপলাইন রিইউজ হয়। ──
    fun applySubjectSerialOrder(orderedNames: List<String>) {
        if (!_state.value.isAdmin) return
        val byName = _state.value.subjects.associateBy { it.name }
        val reordered = orderedNames.mapNotNull { byName[it] }
        if (reordered.size != _state.value.subjects.size) return // safety: mismatch হলে কিছু করব না
        _state.update { it.copy(subjects = reordered) }
        persistSubjectOrder(orderedNames)
    }

    /** Serial Manager — subTopic লেভেল, উপরের applySubjectSerialOrder()-এর মতোই যুক্তি। */
    fun applySubTopicSerialOrder(orderedNames: List<String>) {
        if (!_state.value.isAdmin) return
        val subject = _state.value.navPath.subject ?: return
        val current = _state.value.subTopics
        val byName  = current.filterNot { it.isModelTest }.associateBy { it.name }
        val reordered = orderedNames.mapNotNull { byName[it] }
        if (reordered.size != byName.size) return
        applyTopicOrder(subject, current.filter { it.isModelTest } + reordered)
    }

    /** Pagination: নির্দিষ্ট page-এ যাও — Room থেকে instant load */
    fun goToPage(page: Int) {
        // QBank-এ পেজিনেশন নেই (সব প্রশ্ন একবারেই লোড হয়)
        if (_state.value.mode == StudyMode.QBANK) return
        val totalPages = (_state.value.totalQuestions + PAGE_SIZE - 1) / PAGE_SIZE
        val safePage = page.coerceIn(0, (totalPages - 1).coerceAtLeast(0))
        if (safePage == _state.value.currentPage) return

        // ── QBank সাল-মোড: Exam_Appearances migration-এর পর (দেখো selectQBankYear())
        // এই লিস্টও পদ-মোডের মতোই linkedQuestionId দিয়ে একবারেই সম্পূর্ণ ফ্ল্যাট লোড
        // হয় (raw questions.year কলামের Room subject/subTopic পেজিনেশন আর না), তাই
        // এখানে আলাদা কিছু করার নেই — নিচের সাধারণ subject/subTopic পেজিনেশন কোড
        // ভুল করে চালিয়ে দিলে ভুল ফলাফল (বা খালি) দিত বলে আগেভাগেই রিটার্ন। ──
        if (_state.value.qbankSelectedYear != null) return

        // ── Phase 6: QBank পদ-মোড — navPath = NavPath("পদ", institutionName) একটা
        // placeholder (দেখো selectQBankInstitutionUnderPost), আসল subject/subTopic pair
        // না। এই লিস্ট Exam_Appearances-লিংকড questionId দিয়ে একবারেই সম্পূর্ণ লোড হয়
        // (Room subject/subTopic pagination না), তাই এখানে goToPage() করার কিছু নেই —
        // এটা ছাড়া নিচের কোড ভুল subject="পদ" দিয়ে Room query চালিয়ে ফেলত (খালি ফল দিত)।
        if (_state.value.qbankFilterMode == QBankFilterMode.POST && _state.value.navPath.subject == "পদ") {
            return
        }

        val navPath  = _state.value.navPath
        val subject  = navPath.subject ?: return
        val subTopic = navPath.subTopic ?: return
        val sheet    = _state.value.mode.name
        val user     = session.getCurrentUser().withQuizOwnAudience()
        val adminTag = quizAdminTag(user)
        val tag      = com.hanif.smartstudy.util.AudienceFilter.audienceGroupOf(user)
            .let { if (user?.isAdmin() == true && adminTag.isNotBlank()) adminTag else it }

        // ── FIX ("পরবর্তী বাটনে ফাঁকা স্ক্রিন" বাগ, root cause): এই টপিক Phase 6-এর
        // লেজি topicId সিস্টেম দিয়ে খোলা হয়েছিল কিনা (navigateToSubTopicLazy) চেক করো —
        // থাকলে topicId দিয়েই paginate করো (getRoomQuestionsForTopic-এর মতো একই
        // ডেটা-পাথ), নাহলে আগের subject/subTopic টেক্সট-ভিত্তিক পাথে fallback করো
        // (QBank প্রতিষ্ঠান-মোডের মতো টেক্সট-pair-নির্ভর পুরনো flow-এর জন্য, যদি কোথাও
        // এখনো ব্যবহৃত হয়)। আগে সবসময় টেক্সট-ভিত্তিক পাথ ব্যবহার হতো, যেটা topicId-based
        // ক্যাশের সাথে বেমানান হওয়ায় ২য় পাতা থেকে সবসময় ফাঁকা ফলাফল দিত। ──
        val topicId = _state.value.subTopics.find { it.name == subTopic }?.topicId

        // পেজ বদলের আগে এই পেজের উত্তরগুলো জমা রাখো; লোডারকে বলো টাইমার/উত্তর রিসেট না করতে
        snapshotAnswers()
        keepPageProgress = _state.value.mode != StudyMode.STUDY && _state.value.isQuizActive

        viewModelScope.launch {
            if (!topicId.isNullOrBlank()) {
                loadQuestionsFromRoomByTopic(sheet, topicId, tag, safePage)
            } else {
                loadQuestionsFromRoom(sheet, subject, subTopic, tag, safePage)
            }
        }
    }

    /**
     * Room DB থেকে topicId দিয়ে paginated questions load করো — navigateToSubTopicLazy()-এর
     * প্রথম-পেজ-লোডের মতোই একই ডেটা-পাথ, শুধু এখানে LIMIT/OFFSET দিয়ে একটা page-ই আনা হয়।
     */
    private suspend fun loadQuestionsFromRoomByTopic(
        sheet   : String,
        topicId : String,
        tag     : String,
        page    : Int
    ) {
        _state.update { it.copy(questionsLoading = true) }

        // ── FIX: আগে getRoomPagedQuestionsByTopic দিয়ে SQL LIMIT/OFFSET-এ আগে
        // পেজ কাটা হতো, *তারপর* isMastered sort হতো — sort তখন শুধু ওই পেজের
        // ভেতরেই কাজ করত। এখন পুরো টপিকের সব প্রশ্ন একসাথে এনে গ্লোবালি sort
        // করে, তারপর পেজ কাটা হচ্ছে — তাই সঠিক-উত্তর-দেওয়া প্রশ্ন এখন সত্যিই
        // "নিচের পেজে" চলে যায় (আগের মতো নিজের পেজেই আটকে থাকে না)। ──
        val bookmarks  = _state.value.bookmarkedIds
        // ── গতি ফিক্স (2026-12-11): একই টপিকের পেজ বদলে পুরো Room+derived
        // পাইপলাইন (cacheNextTopicBatch-এর নেট-যাচাইসহ) আবার না চালিয়ে ক্যাশ করা
        // raw লিস্ট থেকেই flag+sort করে পেজ কাটা হয় — ক্রম আগের মতোই থাকে ──
        val cacheKey = pageTurnKey(sheet, topicId, tag)
        val cachedRaw = if (pageTurnCacheKey == cacheKey) pageTurnCacheBase else null
        val mergedRaw = cachedRaw ?: run {
            val baseQuestions = repo.getRoomAllQuestionsByTopic(sheet, topicId, tag)
            val derivedQuestions = if (_state.value.mode == StudyMode.QUIZ) {
                quizTopicDerivedMcqs(topicId, tag, generateMissing = false)
            } else emptyList()
            mergeDerived(baseQuestions, derivedQuestions).also {
                pageTurnCacheKey = cacheKey
                pageTurnCacheBase = it
            }
        }
        val allSorted = sortTopicQuestions(withTopicFlags(mergedRaw, bookmarks))

        val total     = allSorted.size
        val questions = allSorted.drop(page * PAGE_SIZE).take(PAGE_SIZE)

        Log.d("QuizVM", "loadQuestionsFromRoomByTopic: page=$page total=$total loaded=${questions.size}")

        val mode = _state.value.mode
        // ── পেজ-নেভিগেশন (goToPage) হলে উত্তর/টাইমার ধরে রাখো; নতুন কুইজ হলে রিসেট ──
        val keep = keepPageProgress
        keepPageProgress = false
        quizAllItems = allSorted
        val pageItems = if (keep) questions.map { q ->
            answerStore[q.sourceKey()]?.let { a -> q.copy(answerState = a.answerState) } ?: q
        } else questions
        _state.update {
            it.copy(
                questions       = pageItems,
                totalQuestions  = total,
                currentPage     = page,
                questionsLoading = false,
                isQuizActive    = if (keep) it.isQuizActive else mode != StudyMode.STUDY,
                showResult      = false,
                result          = null,
                answeredCount   = if (keep) answerStore.size else 0,
                timerSec        = if (keep) it.timerSec else 0
            )
        }
        if (mode != StudyMode.STUDY && !keep) startTimer(total)  // timer total প্রশ্ন দিয়ে
    }

    /**
     * Room DB থেকে paginated questions load করো — instant, Firebase call নেই।
     * goToPage() থেকেও এটা call হয়।
     */
    private suspend fun loadQuestionsFromRoom(
        sheet    : String,
        subject  : String,
        subTopic : String,
        tag      : String,
        page     : Int
    ) {
        _state.update { it.copy(questionsLoading = true) }

        // ── একই FIX — loadQuestionsFromRoomByTopic()-এর উপরের কমেন্ট দ্রষ্টব্য ──
        val bookmarks = _state.value.bookmarkedIds
        val cacheKey = pageTurnKey(sheet, "$subject|$subTopic", tag)
        val cachedRaw = if (pageTurnCacheKey == cacheKey) pageTurnCacheBase else null
        val mergedRaw = cachedRaw ?: run {
            val baseQuestions = repo.getRoomAllQuestions(sheet, subject, subTopic, tag)
            val derivedQuestions = if (_state.value.mode == StudyMode.QUIZ) {
                quizTextDerivedMcqs(subject, subTopic, tag)
            } else emptyList()
            mergeDerived(baseQuestions, derivedQuestions).also {
                pageTurnCacheKey = cacheKey
                pageTurnCacheBase = it
            }
        }
        val allSorted = sortTopicQuestions(withTopicFlags(mergedRaw, bookmarks))

        val total     = allSorted.size
        val questions = allSorted.drop(page * PAGE_SIZE).take(PAGE_SIZE)

        Log.d("QuizVM", "loadQuestionsFromRoom: page=$page total=$total loaded=${questions.size}")

        val mode = _state.value.mode
        // ── পেজ-নেভিগেশন (goToPage) হলে উত্তর/টাইমার ধরে রাখো; নতুন কুইজ হলে রিসেট ──
        val keep = keepPageProgress
        keepPageProgress = false
        quizAllItems = allSorted
        val pageItems = if (keep) questions.map { q ->
            answerStore[q.sourceKey()]?.let { a -> q.copy(answerState = a.answerState) } ?: q
        } else questions
        _state.update {
            it.copy(
                questions       = pageItems,
                totalQuestions  = total,
                currentPage     = page,
                questionsLoading = false,
                isQuizActive    = if (keep) it.isQuizActive else mode != StudyMode.STUDY,
                showResult      = false,
                result          = null,
                answeredCount   = if (keep) answerStore.size else 0,
                timerSec        = if (keep) it.timerSec else 0
            )
        }
        if (mode != StudyMode.STUDY && !keep) startTimer(total)  // timer total প্রশ্ন দিয়ে
    }

    private suspend fun loadQuestions(content: AppContent, subject: String, subTopic: String, mode: StudyMode) {
        val bookmarks = _state.value.bookmarkedIds
        val user      = session.getCurrentUser().withQuizOwnAudience()
        val adminTag  = quizAdminTag(user)
        val filtered  = content.forUser(user, adminTag)
        val items = when (mode) {
            StudyMode.QUIZ  -> filtered.quiz.filter  { it.subject == subject && it.subTopic == subTopic }.map { QuestionItem.fromQuizItem(it)  }
            StudyMode.QBANK -> filtered.qbank.filter { it.subject == subject && it.subTopic == subTopic }.map { QuestionItem.fromQBankItem(it) }
            StudyMode.STUDY -> filtered.study.filter { it.subject == subject && it.subTopic == subTopic }.map { QuestionItem.fromStudyItem(it) }
        }.map {
            it.copy(
                isBookmarked = bookmarks.contains(it.id),
                isWeakTopic  = isWeak(it.subTopic),
                isStudyDone  = isStudyDone(it.id)
            )
        }
            // আগে সঠিক হয়েছে এমন (mastered) প্রশ্নগুলো এই সাবটপিকে সবার নিচে শুরু হবে —
            // নতুন/ভুল করা প্রশ্নগুলো উপরে থাকবে, যাতে আগে সেগুলোর দিকেই নজর যায়
            // Study mode এ টিকমার্ক দেওয়া (পড়া হয়ে গেছে) আইটেমও একইভাবে নিচে যাবে
            .sortedBy { isMastered(it.id, mode) || it.isStudyDone }

        _state.update {
            it.copy(questions = items, isQuizActive = mode != StudyMode.STUDY,
                    showResult = false, result = null, answeredCount = 0, timerSec = 0,
                    currentPage = 0)
        }
        if (mode != StudyMode.STUDY) startTimer(items.size)
    }

    private fun loadProgressMap(): Set<String> = prefs.getStringSet("progress", emptySet()) ?: emptySet()

    // প্রশ্ন উত্তর দেওয়া হলে "done" সেট এ যোগ করো — নইলে progressPct সবসময় ০% থেকে যায়
    private fun markProgress(qId: String, mode: StudyMode) {
        if (qId.isBlank()) return
        val key   = "${mode.name}:$qId"
        val saved = prefs.getStringSet("progress", mutableSetOf())!!.toMutableSet()
        if (saved.add(key)) prefs.edit().putStringSet("progress", saved).apply()
    }

    // ── FIX ("% আসলে attempted, correct না" / "progress bar একবার দেখায় পরে
    // দেখায় না"): উপরের markProgress() শুধু "attempted" (উত্তর দেওয়া হয়েছে কিনা)
    // মনে রাখে — সেটা এখনো প্রশ্ন-লিস্ট সর্ট (isMastered) এর জন্য দরকার, তাই
    // অক্ষত রাখা হলো। কিন্তু Subject/Topic কার্ডের progress % এখন থেকে এই
    // ফাংশনের মাধ্যমে Room-এ (QuestionProgressEntity) subjectId/topicId সহ
    // persist হওয়া সঠিক/ভুল থেকে হিসাব হবে — accuracy-based, attempted-based না।
    // এটাই প্রতিটা MCQ/Written উত্তরের একমাত্র জায়গা যেখান থেকে correctness
    // persist হওয়া উচিত, তাই 4 জায়গার answerXxx() ফাংশন থেকে এটাই কল করা হয়। ──
    private fun recordAnswerProgress(q: QuestionItem, isCorrect: Boolean, mode: StudyMode) {
        markProgress(q.id, mode)
        viewModelScope.launch {
            repo.recordQuestionAnswer(
                questionId = q.id,
                subjectId  = q.subjectId,
                topicId    = q.topicId,
                mode       = mode.name,
                isCorrect  = isCorrect
            )
            // Routine: এই টপিকে আজ ১০টা উত্তর হলে রুটিন-আইটেম নিজে ✅ হয় (ব্যর্থ হলে চুপচাপ বাদ)
            com.hanif.smartstudy.data.local.RoutineAutoTracker.onAnswered(getApplication(), q.subject, q.subTopic)
        }
    }

    private fun saveWeakTopic(subject: String, subTopic: String) {
        if (subTopic.isBlank()) return
        val key = "weak_$subTopic"
        prefs.edit().putInt(key, prefs.getInt(key, 0) + 1).apply()
    }

    private fun saveWrongQId(qId: String, mode: StudyMode) {
        val sheet  = when (mode) { StudyMode.QUIZ -> "quiz"; StudyMode.QBANK -> "qbank"; StudyMode.STUDY -> "study" }
        val entry  = "$sheet:$qId"
        val ids    = prefs.getStringSet("wrong_q_ids", mutableSetOf())!!.toMutableSet()
        ids.add(entry)
        val counts = prefs.getStringSet("wrong_q_count", mutableSetOf())!!.toMutableSet()
        // count format: "sheet:id=N"
        val existing = counts.find { it.startsWith("$entry=") }
        val newCount = (existing?.split("=")?.getOrNull(1)?.toIntOrNull() ?: 0) + 1
        if (existing != null) counts.remove(existing)
        counts.add("$entry=$newCount")
        prefs.edit().putStringSet("wrong_q_ids", ids).putStringSet("wrong_q_count", counts).apply()
    }

    /** HomeScreen WrongReviewSection থেকে call হয় — সঠিক হলে সব sheet এর entry remove */
    fun removeWrongQId(qId: String) {
        if (qId.isBlank()) return
        val suffix = ":$qId"
        val ids    = prefs.getStringSet("wrong_q_ids", mutableSetOf())!!.toMutableSet()
        val counts = prefs.getStringSet("wrong_q_count", mutableSetOf())!!.toMutableSet()
        val removedIds    = ids.removeAll    { it.endsWith(suffix) }
        val removedCounts = counts.removeAll { it.substringBefore("=").endsWith(suffix) }
        if (removedIds || removedCounts) {
            prefs.edit()
                .putStringSet("wrong_q_ids",   ids)
                .putStringSet("wrong_q_count", counts)
                .apply()
        }
    }


    private fun removeWrongQIdByMode(qId: String, mode: StudyMode) {
        val sheet = when (mode) { StudyMode.QUIZ -> "quiz"; StudyMode.QBANK -> "qbank"; StudyMode.STUDY -> "study" }
        val entry = "$sheet:$qId"
        val ids    = prefs.getStringSet("wrong_q_ids",   mutableSetOf())!!.toMutableSet()
        val counts = prefs.getStringSet("wrong_q_count", mutableSetOf())!!.toMutableSet()
        ids.remove(entry)
        counts.removeAll { it.startsWith("$entry=") }
        prefs.edit()
            .putStringSet("wrong_q_ids",   ids)
            .putStringSet("wrong_q_count", counts)
            .apply()
    }

    // ── Routine bottom sheet এর জন্য — ইতিমধ্যে লোড হওয়া study content snapshot ──
    fun getStudyContentSnapshot(): List<StudyItem> {
        return com.hanif.smartstudy.data.repository.ContentRepository.getMemCache()?.study ?: emptyList()
    }

    // ── Routine bottom sheet এর জন্য — matching quiz snapshot (in-place mini-quiz এর জন্য) ──
    fun getQuizContentSnapshot(): List<QuizItem> {
        return com.hanif.smartstudy.data.repository.ContentRepository.getMemCache()?.quiz ?: emptyList()
    }

    // ── একটা প্রশ্নের উত্তরের log রাখা (routine mini-quiz থেকে — শেয়ার্ড _state ছোঁয় না) ──
    fun logRoutineQuizAnswer(questionId: String, isCorrect: Boolean) {
        viewModelScope.launch { repo.submitQuizAnswer(questionId, isCorrect) }
    }

    fun getWrongQuestions(): List<Pair<QuestionItem, Int>> {
        val content   = com.hanif.smartstudy.data.repository.ContentRepository.getMemCache() ?: return emptyList()
        val ids       = prefs.getStringSet("wrong_q_ids", emptySet()) ?: return emptyList()
        val counts    = prefs.getStringSet("wrong_q_count", emptySet()) ?: emptySet()
        val countMap  = counts.associate {
            val p = it.split("="); p.getOrElse(0){""} to (p.getOrElse(1){"1"}.toIntOrNull() ?: 1)
        }
        // ── পারফরম্যান্স ফিক্স: আগে প্রতিটা ভুল-প্রশ্নের জন্য পুরো Quiz/QBank/Study তালিকা
        // (হাজার হাজার সারি) নতুন করে QuestionItem-এ রূপান্তর করা হতো — Menu/Home খোলার সময়
        // মূল থ্রেডে এটাই অ্যাপ ধীর করত। এখন প্রতি শীটে একবার id-অনুযায়ী সূচি (raw item, কোনো
        // রূপান্তর ছাড়া) বানিয়ে শুধু মিলে যাওয়া প্রশ্নগুলোই রূপান্তর করা হয়। ফলাফল একই। ──
        val quizIdx  by lazy(LazyThreadSafetyMode.NONE) { content.quiz.associateBy  { it.id ?: "" } }
        val qbankIdx by lazy(LazyThreadSafetyMode.NONE) { content.qbank.associateBy { it.id ?: "" } }
        val studyIdx by lazy(LazyThreadSafetyMode.NONE) { content.study.associateBy { it.id ?: "" } }
        return ids.mapNotNull { entry ->
            val parts  = entry.split(":", limit = 2)
            val sheet  = parts.getOrElse(0) { "quiz" }
            val qId    = parts.getOrElse(1) { "" }
            val q = when (sheet) {
                "qbank" -> qbankIdx[qId]?.let { QuestionItem.fromQBankItem(it) }
                "study" -> studyIdx[qId]?.let { QuestionItem.fromStudyItem(it) }
                else    -> quizIdx[qId]?.let  { QuestionItem.fromQuizItem(it)  }
            } ?: return@mapNotNull null
            q to (countMap[entry] ?: 1)
        }.sortedByDescending { it.second }
    }

    fun startWrongReview() {
        val wrongItems = getWrongQuestions().map { (q, _) -> q }
        if (wrongItems.isEmpty()) return
        _state.update {
            it.copy(
                questions     = wrongItems,
                isQuizActive  = true,
                showResult    = false,
                result        = null,
                answeredCount = 0,
                navPath       = NavPath("ভুল প্রশ্ন Review")
            )
        }
        startTimer(wrongItems.size)
    }

    private fun isWeak(subTopic: String) = prefs.getInt("weak_$subTopic", 0) >= 2

    // ── একটা প্রশ্ন আগে সঠিকভাবে উত্তর দেওয়া (mastered) কিনা — অর্থাৎ আগে অন্তত
    // একবার উত্তর দেওয়া হয়েছে (progress এ আছে) এবং এখন আর "ভুল" তালিকায় নেই ──
    private fun sheetNameFor(mode: StudyMode) = when (mode) {
        StudyMode.QUIZ  -> "quiz"
        StudyMode.QBANK -> "qbank"
        StudyMode.STUDY -> "study"
    }

    private fun isMastered(qId: String, mode: StudyMode): Boolean {
        if (qId.isBlank()) return false
        val doneKey  = "${mode.name}:$qId"
        val wrongKey = "${sheetNameFor(mode)}:$qId"
        val progressSet = prefs.getStringSet("progress", emptySet()) ?: emptySet()
        val wrongSet     = prefs.getStringSet("wrong_q_ids", emptySet()) ?: emptySet()
        return progressSet.contains(doneKey) && !wrongSet.contains(wrongKey)
    }

    private fun loadWeakTopics(): List<WeakTopic> =
        prefs.all.entries
            .filter { it.key.startsWith("weak_") && (it.value as? Int ?: 0) >= 2 }
            .map { WeakTopic(it.key.removePrefix("weak_"), "", it.value as Int) }
            .sortedByDescending { it.wrongCount }

    /**
     * answer field এ যদি শুধু ক/খ/গ/ঘ অথবা a/b/c/d থাকে,
     * তাহলে সেই position এর option text return করে।
     * অন্যথায় original answer text ই return করে।
     */
    // কেন্দ্রীয় নিয়ম (QuizModels.resolveCorrectOptionIndex): অপশনের লেখা হুবহু
    // মিললে সেটাই সঠিক — "a" উত্তর মানে অপশনে "a" থাকলে সেটা, A নম্বর অপশন নয়।
    private fun resolveCorrectText(q: QuestionItem): String = q.correctOptionText()

    private fun fuzzyMatch(userText: String, correctText: String): Int {
        if (userText.isBlank()) return 0
        val uWords = userText.lowercase().split(Regex("[\\s,।.]+")).filter { it.length > 1 }.toSet()
        val cWords = correctText.lowercase().split(Regex("[\\s,।.]+")).filter { it.length > 1 }.toSet()
        if (cWords.isEmpty()) return 0
        return minOf(100, (uWords.intersect(cWords).size * 100) / cWords.size)
    }

    override fun onCleared() {
        super.onCleared()
        timerJob?.cancel()
        loadJob?.cancel()
    }
}

private suspend fun ContentCache.markTodayActivity() { updateStreak() }
