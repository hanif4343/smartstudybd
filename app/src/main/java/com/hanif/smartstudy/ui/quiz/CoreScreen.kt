package com.hanif.smartstudy.ui.quiz

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.*
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.ui.platform.LocalContext
import com.hanif.smartstudy.data.model.*
import com.hanif.smartstudy.util.SessionManager
import com.hanif.smartstudy.viewmodel.QuizViewModel

/**
 * CoreScreen — Quiz / Study / QBank এর master orchestrator.
 * NavPath depth অনুযায়ী সঠিক screen দেখায়:
 *   depth 0 → Subject list
 *   depth 1 → SubTopic list
 *   depth 2 → Question list
 *   isMockZone → Mock selection
 *   showResult → Result modal
 */
@Composable
fun CoreScreen(
    mode                  : StudyMode,
    viewModel             : QuizViewModel = viewModel(),
    onAchievementUnlocked : (com.hanif.smartstudy.data.model.Achievement) -> Unit = {},
    onStreakUpdated       : (Int) -> Unit = {},
    onAdminEdit           : ((sheet: String, rowKey: String, fields: Map<String, String>, preview: String) -> Unit)? = null,
    onAdminDelete         : ((sheet: String, rowKey: String, preview: String) -> Unit)? = null,
    // ── Admin "Move" (এক/একাধিক প্রশ্ন অন্য Subject/Topic-এ, ফাইল ম্যানেজারের মতো) —
    // QuestionListScreen-এর সিলেক্ট-মোড থেকে ট্রিগার হয় ──
    onAdminMoveQuestions  : ((sheet: String, ids: List<String>, newSubject: String, newSubTopic: String) -> Unit)? = null,
    // ── Subject/SubTopic-লেভেল Rename/Delete — SubjectListScreen/SubTopicListScreen-এর
    // "Admin" মেনু থেকে ট্রিগার হয়, বর্তমান sheet (নিচে sheetKey দেখো)-এর ওপরই কাজ করে ──
    onAdminRenameSubject  : ((sheet: String, oldName: String, newName: String) -> Unit)? = null,
    onAdminDeleteSubject  : ((sheet: String, name: String) -> Unit)? = null,
    onAdminRenameSubTopic : ((sheet: String, subject: String, oldName: String, newName: String) -> Unit)? = null,
    onAdminDeleteSubTopic : ((sheet: String, subject: String, name: String) -> Unit)? = null,
    // ── Subject/SubTopic "Move" (ফাইল ম্যানেজারের মতো — একটা Topic তার আন্ডারের সব
    // প্রশ্নসহ অন্য Subject-এ move) — SubTopicListScreen-এর "Admin" মেনুর "📦 Move to
    // Subject" থেকে ট্রিগার হয়। destination-এ same নামের Topic থাকলে auto-merge। ──
    onAdminMoveSubTopic   : ((sheet: String, subject: String, oldName: String, newSubject: String, newTopicName: String) -> Unit)? = null,
    // ── শুধু QBank: "QBank টপিক ম্যানেজার"-এর "🔀 মার্জ টু" — একটা QBank টপিকের সব MCQ Quiz-এর বেছে-নেওয়া
    // Subject › Topic-এ কপি (QBank-এর প্রশ্ন যেখানে ছিল সেখানেই থাকে)। null হলে ম্যানেজারে বাটন আসে না ──
    onAdminMergeQBankTopic: ((topicId: String, topicLabel: String, newSubject: String, newSubTopic: String) -> Unit)? = null,
    // ── 🔀 Merge To: বিষয়/অধ্যায় অন্যটার সাথে মার্জ (source আর থাকে না) — Rename/Delete/Move-এর পাশে ──
    onAdminMergeSubject   : ((sheet: String, source: String, target: String) -> Unit)? = null,
    onAdminMergeSubTopic  : ((sheet: String, subject: String, oldName: String, targetSubject: String, targetTopic: String) -> Unit)? = null,
    // ── Study Nav Phase 4: Study টুলবার থেকে Quiz/Wrong Review-তে যাওয়া — MainScreen হ্যান্ডেল করে ──
    onStudyAction         : ((StudyAction) -> Unit)? = null
) {
    val state by viewModel.state.collectAsState()
    val ctx   = LocalContext.current
    val currentUser = remember { SessionManager(ctx).getCurrentUser() }

    // ── FirebaseDataService/GasContentService-এ ব্যবহৃত sheet key — capitalized,
    // ঠিক QuizViewModel.reportQuestion()-এ ব্যবহৃত mapping-এর মতোই ──
    val sheetKey = when (mode) {
        StudyMode.QUIZ  -> "Quiz"
        StudyMode.QBANK -> "QBank"
        StudyMode.STUDY -> "Study"
    }

    // Collect and forward achievement/streak events
    val achievement by viewModel.pendingAchievement.collectAsState()
    val streak      by viewModel.pendingStreak.collectAsState()

    LaunchedEffect(achievement) {
        achievement?.let { onAchievementUnlocked(it); viewModel.consumeAchievement() }
    }
    LaunchedEffect(streak) {
        if (streak > 0) { onStreakUpdated(streak); viewModel.consumeStreak() }
    }

    // ── App feature request ৩: QBank Post/Institution/Year Rename/Delete/Move/Emoji
    // action-এর ফলাফল (সফল/ব্যর্থ) একটা ছোট Toast হিসেবে দেখানো হয় — OrderHintBar-এর
    // মতো UI-এ আলাদা জায়গা না নিয়ে, যেহেতু এই action গুলো reorder-মোডের বাইরেও ঘটে ──
    val qbankAdminMsg = state.qbankAdminMsg
    LaunchedEffect(qbankAdminMsg) {
        if (!qbankAdminMsg.isNullOrBlank()) {
            android.widget.Toast.makeText(ctx, qbankAdminMsg, android.widget.Toast.LENGTH_SHORT).show()
            viewModel.clearQBankAdminMsg()
        }
    }

    // ── Study Nav Phase 1: Study-তে কোনো Topic খুললে "Continue/Recent"-এর জন্য লোকালি
    // রেকর্ড করা হয়। প্রগ্রেস-% বদলালেও (subTopics রিলোড) আপডেট হয়। ──
    val recentStore = remember { StudyRecentStore(ctx) }
    // ── Phase 5: Smart Revision — Topic খুললে Spaced-revision ট্র্যাকিং-এ রেকর্ড ──
    val revisionStore = remember { StudyRevisionStore(ctx) }
    LaunchedEffect(mode, state.navPath, state.subTopics) {
        val subj  = state.navPath.subject
        val topic = state.navPath.subTopic
        if (mode == StudyMode.STUDY && subj != null && topic != null) {
            val pct = state.subTopics.firstOrNull { it.name == topic }?.progressPct ?: 0
            recentStore.record(subj, topic, pct)
        }
    }
    LaunchedEffect(mode, state.navPath.subject, state.navPath.subTopic) {
        val subj  = state.navPath.subject
        val topic = state.navPath.subTopic
        if (mode == StudyMode.STUDY && subj != null && topic != null) revisionStore.recordVisit(subj, topic)
    }
    // ── Phase 5: Study Topic-লিস্টে প্রতিটা Topic-এর স্ট্যাটাস-ব্যাজ (Weak/Strong/Needs Revision...) ──
    var topicStatuses by remember { mutableStateOf<Map<String, StudyTopicStatus>>(emptyMap()) }
    LaunchedEffect(mode, state.navPath.subject, state.subTopics) {
        val subj = state.navPath.subject
        if (mode == StudyMode.STUDY && subj != null && state.navPath.subTopic == null && state.subTopics.isNotEmpty()) {
            val now = System.currentTimeMillis()
            val entries = revisionStore.load().filter { it.subject == subj }.associateBy { it.topic }
            topicStatuses = state.subTopics.filter { !it.isModelTest }.associate { st ->
                val (att, cor) = viewModel.topicStats(subj, st.name)
                st.name to computeTopicStatus(entries[st.name], att, cor, now)
            }
        } else if (state.navPath.subject == null) {
            topicStatuses = emptyMap()
        }
    }

    // Mode init — শুধু প্রথমবার, পরে MainScreen থেকে আলাদা VM তাই দরকার নেই
    LaunchedEffect(Unit) {
        if (state.mode != mode) viewModel.setMode(mode)
    }

    // Back handler: depth > 0 বা isMockZone বা showResult হলে ভেতরে handle করো
    // depth 0 (subject list) হলে consume করি না — MainScreen এর BackHandler HOME এ নেবে
    // ── QBank প্রতিষ্ঠান-মোডে "প্রতিষ্ঠান বাছাই করা হয়েছে" অবস্থাতেও navPath এখনো
    // depth0-ই থাকে (ইচ্ছাকৃতভাবে — দেখো selectQBankInstitution()), তাই সেটাও এখানে
    // আলাদাভাবে ধরতে হচ্ছে, নইলে সিস্টেম ব্যাক সরাসরি HOME এ চলে যেত। ──
    val isInsideQBankInstitutionPicker = mode == StudyMode.QBANK &&
        state.qbankFilterMode == QBankFilterMode.INSTITUTION &&
        state.qbankSelectedInstitution != null
    // ── Phase 6: পদবী-মোডেও (আগে "পদ") ঠিক একই কারণে (navPath এখনো depth0-ই থাকে যখন
    // পদবী বাছাই করা হয়েছে কিন্তু প্রতিষ্ঠান এখনো না, দেখো selectQBankPost()) — নইলে
    // সিস্টেম ব্যাক সরাসরি HOME এ চলে যেত ──
    val isInsideQBankPostPicker = mode == StudyMode.QBANK &&
        (state.qbankFilterMode == QBankFilterMode.POST || state.qbankFilterMode == QBankFilterMode.DESIGNATION) &&
        state.qbankSelectedPost != null
    // ── QBank ক্যাটাগরি-হোমের ভেতরে (ক্যাটাগরি খোলা = প্রশ্নপত্রের তালিকা) থাকলেও
    // navPath depth0-ই থাকে — সিস্টেম ব্যাক যেন সরাসরি HOME এ না গিয়ে আগে
    // ক্যাটাগরি-হোমে ফেরে, তাই এটাও "ভেতরে আছি" হিসেবে ধরতে হচ্ছে। শুধু
    // ক্যাটাগরি-হোম (মূল পেজ) থেকে ব্যাক দিলেই HOME এ যাবে (মালিকের নিয়ম,
    // 2026-12-05)। সাল-মোডে সাল বাছাই করা অবস্থাও একই কারণে। ──
    val isInsideQBankCategory = mode == StudyMode.QBANK &&
        com.hanif.smartstudy.util.QBankCategory.categoryOpen
    val isInsideQBankYear = mode == StudyMode.QBANK &&
        state.qbankFilterMode == QBankFilterMode.YEAR && state.qbankSelectedYear != null
    val isInsideNav = state.isMockZone ||
                      state.ownScopeActive ||
                      state.isQBankMtZone ||
                      state.activeQBankMt != null ||
                      state.isQBankTopicTestZone ||
                      state.activeQBankTopicTest != null ||
                      state.isModelTestZone ||
                      state.isModelTestSubjectPicker ||
                      state.showResult ||
                      state.navPath.depth() > 0 ||
                      isInsideQBankInstitutionPicker ||
                      isInsideQBankPostPicker ||
                      isInsideQBankCategory ||
                      isInsideQBankYear
    BackHandler(enabled = isInsideNav) {
        // ── QBank-এর সবকটা ফিল্টার-মোডেই (পদবী/প্রতিষ্ঠান/সাল) এখন কাস্টম back লাগে —
        // generic navigateBack() শুধু plain Subject→SubTopic হায়ারার্কি বোঝে, এই
        // মোডগুলোর উল্টানো/flat হায়ারার্কি বোঝে না। Mock/Model Test/Result-এ আগের
        // মতোই generic navigateBack() ব্যবহার হয়। ──
        val useQBankFilterBack = mode == StudyMode.QBANK &&
            !state.isMockZone && !state.isModelTestZone &&
            !state.isModelTestSubjectPicker && !state.isQBankMtZone && state.activeQBankMt == null &&
            !state.isQBankTopicTestZone && state.activeQBankTopicTest == null && !state.showResult
        if (useQBankFilterBack) {
            viewModel.qbankFilterBack()
            // ক্যাটাগরির প্রশ্নপত্র-তালিকায় (depth0) থাকলে এক ব্যাকেই ক্যাটাগরি-হোমে
            // ফেরো — প্রশ্নপত্র থেকে ব্যাকে (depth2) ক্যাটাগরি খোলাই থাকে, তালিকায় ফেরে
            if (isInsideQBankCategory && state.navPath.depth() == 0) {
                com.hanif.smartstudy.util.QBankCategory.categoryOpen = false
            }
        } else viewModel.navigateBack()
    }

    // ── QBank প্রতিষ্ঠান/পদবী: MCQ + লিখিত দুটোই থাকলে "দুই-ভাগ" (আগে লিখিত থাকলে MCQ লুকিয়ে যেত) ──
    // MCQ | লিখিত কলাম থেকে ঢুকলে (QBankTypeScope) ভেতরে ভাগের বার নেই — শুধু সেই ধরন: 0 = MCQ, 1 = লিখিত, null = দুটোই (আগের আচরণ)
    val qbankTypeScope: Int? = if (mode == StudyMode.QBANK) com.hanif.smartstudy.util.QBankTypeScope.part else null
    val qbankTwoPart = mode == StudyMode.QBANK && qbankTypeScope == null &&
        (state.qbankFilterMode == QBankFilterMode.POST || state.qbankFilterMode == QBankFilterMode.DESIGNATION ||
         state.qbankFilterMode == QBankFilterMode.INSTITUTION) &&
        state.navPath.depth() == 2 &&
        state.questions.any { it.questionType.equals("written", ignoreCase = true) } &&
        state.questions.any { it.isMcq() }
    var qbankPart by androidx.compose.runtime.saveable.rememberSaveable(state.navPath.subject, state.navPath.subTopic) { mutableStateOf(0) }
    val qbankMcqN = if (qbankTwoPart) state.questions.count { it.isMcq() } else 0
    val qbankWrittenN = if (qbankTwoPart) state.questions.count { it.questionType.equals("written", ignoreCase = true) } else 0

    // ── QBank টপিক ম্যানেজার (আনমুভ ফিল্টার + মার্জ টু) — শুধু QBank + Admin ──
    var showQBankTopicManager by remember { mutableStateOf(false) }
    val openQBankManager: (() -> Unit)? =
        if (mode == StudyMode.QBANK && state.isAdmin) { { showQBankTopicManager = true } } else null
    if (showQBankTopicManager && openQBankManager != null) {
        QBankTopicManagerDialog(
            viewModel        = viewModel,
            onRenameSubject  = onAdminRenameSubject,
            onDeleteSubject  = onAdminDeleteSubject,
            onRenameSubTopic = onAdminRenameSubTopic,
            onDeleteSubTopic = onAdminDeleteSubTopic,
            onMergeToQuiz    = onAdminMergeQBankTopic,
            onDismiss        = { showQBankTopicManager = false }
        )
    }

    when {
        // ── Mock Zone ──
        state.isMockZone -> {
            MockSelectionScreen(
                subjects       = state.subjects,
                mockConfig     = state.mockConfig,
                onToggleTopic  = { viewModel.toggleMockTopic(it) },
                onSetLimit     = { viewModel.setMockLimit(it) },
                onStart        = { viewModel.startMock() },
                onBack         = { viewModel.navigateBack() }
            )
        }

        // ── QBank Model Test: ক্যাটাগরি → প্রশ্ন সংখ্যা → preview → শুরু ──
        state.isQBankMtZone -> {
            QBankModelTestScreen(
                category     = state.qbmtCategory,
                count        = state.qbmtCount,
                isLoading    = state.qbmtLoading,
                error        = state.qbmtError,
                plan         = state.qbmtPlan,
                onCategory   = { viewModel.setQBankMtCategory(it) },
                onCount      = { viewModel.setQBankMtCount(it) },
                onRegenerate = { if (state.qbmtKind == 1) viewModel.regenerateWrittenMt() else viewModel.regenerateQBankMt() },
                onStart      = { if (state.qbmtKind == 1) viewModel.startWrittenMt() else viewModel.startQBankMt() },
                onBack       = { viewModel.navigateBack() },
                // ── MCQ | লিখিত ট্যাব (লিখিত = সব বিষয় মিলিয়ে একটাই পেপার) ──
                kind         = state.qbmtKind,
                wPlan        = state.wmtPlan,
                wCount       = state.wmtCount,
                onKind       = { viewModel.setQBankMtKind(it) },
                onWCount     = { viewModel.setWrittenMtCount(it) }
            )
        }

        // ── QBank টপিক টেস্ট: বিষয় → টপিক → দৈর্ঘ্য → সিরিয়াল টেস্ট (প্রশ্নপত্র নয়) ──
        state.isQBankTopicTestZone -> {
            QBankTopicTestScreen(
                viewModel = viewModel,
                state     = state,
                onBack    = { viewModel.navigateBack() }
            )
        }

        // ── লিখিত মডেল টেস্ট: তৈরি পেপার (প্রতিটা সেকশন একটা ভার্চুয়াল গ্রুপ) লিখিত এক্সাম-পেপার স্ক্রিনে;
        // উত্তর প্রথমে লুকানো, নিচে ডানের বাটনে দেখা যায় ──
        state.activeQBankMt?.category == com.hanif.smartstudy.util.WrittenModelTestEngine.CATEGORY_KEY -> {
            QBankExamPaperScreen(
                institutionName = "লিখিত মডেল টেস্ট",
                postName        = "সব বিষয় · " + state.questions.size.toString().map { if (it in '0'..'9') "০১২৩৪৫৬৭৮৯"[it - '0'] else it }.joinToString("") + "টি প্রশ্ন",
                showInstitution = true,
                questions       = state.questions,
                isAdmin         = state.isAdmin,
                onBack          = { viewModel.navigateBack() },
                onBookmark      = { qid -> viewModel.toggleBookmark(qid) },
                onReport        = { idx, issue -> viewModel.reportQuestion(idx, issue) },
                hideAnswers     = true
            )
        }

        // ── Model Test — Subject Picker (Mock Test-এর মতো গ্লোবাল এন্ট্রি) ──
        state.isModelTestSubjectPicker -> {
            ModelTestSubjectPickerScreen(
                subjects = state.modelTestSubjectList,
                onSelect = { viewModel.openModelTestZone(it) },
                onBack   = { viewModel.navigateBack() }
            )
        }

        // ── Model Test Zone — ইউজার নিজে জেনারেট করা টেস্ট লিস্ট (লোকাল স্টোরেজ) ──
        state.isModelTestZone -> {
            ModelTestListScreen(
                subject       = state.modelTests.firstOrNull()?.subject
                    ?: if (state.isModelTestJobUser)
                           com.hanif.smartstudy.data.local.LocalModelTestStore.JOB_ALL_LABEL
                       else state.modelTestSubject,
                tests         = state.modelTests,
                warning       = state.modelTestGenWarning,
                onSelect      = { viewModel.selectModelTest(it) },
                onGenerateNew = { viewModel.openModelTestGenerateSheet() },
                onBack        = { viewModel.navigateBack() }
            )
            if (state.pendingModelTestType != null) {
                ModelTestTypeSheet(
                    test      = state.pendingModelTestType!!,
                    onPick    = { type -> viewModel.startModelTest(state.pendingModelTestType!!, type) },
                    onDismiss = { viewModel.dismissModelTestTypePicker() }
                )
            }
            if (state.showModelTestGenerateSheet) {
                ModelTestGenerateSheet(
                    isGenerating = state.isGeneratingModelTest,
                    onGenerate   = { type, perTest, count -> viewModel.generateLocalModelTests(type, perTest, count) },
                    onDismiss    = { viewModel.dismissModelTestGenerateSheet() }
                )
            }
        }

        // ── Result Modal ──
        state.showResult && state.result != null -> {
            // Show question list behind + result on top
            QuestionListScreen(
                viewModel      = viewModel,
                mode           = state.mode,
                subject        = state.navPath.subject ?: "",
                subTopic       = state.navPath.subTopic ?: "",
                questions      = state.questions,
                timerSec       = 0,
                totalTime      = state.totalTimeSec,
                answered       = state.answeredCount,
                currentPage    = state.currentPage,
                totalQuestions = state.totalQuestions,
                onBack         = { viewModel.navigateBack() },
                onSubmit       = {},
                currentUser    = currentUser,
                onAdminEdit    = onAdminEdit,
                onAdminDelete  = onAdminDelete,
                onAdminMoveQuestions = onAdminMoveQuestions,
                onAdminRenameSubject  = onAdminRenameSubject,
                onAdminDeleteSubject  = onAdminDeleteSubject,
                onAdminRenameSubTopic = onAdminRenameSubTopic,
                onAdminDeleteSubTopic = onAdminDeleteSubTopic
            )
            ResultModal(
                result  = state.result!!,
                onRetry = {
                    if (state.activeQBankTopicTest != null) {
                        viewModel.retryQBankTopicTest()
                    } else if (state.activeQBankMt != null) {
                        viewModel.retryQBankMt()
                    } else if (state.activeModelTest != null) {
                        viewModel.retryModelTest()
                    } else if (state.navPath.subject == "Mock Test") {
                        // Mock Test: navPath.subTopic আসল কোনো subTopic না (শুধু নেভিগেশন
                        // depth ঠিক রাখতে বসানো), তাই navigateToSubTopic() না করে আগের
                        // mockConfig দিয়েই নতুন র‍্যান্ডম সেট শুরু করি।
                        viewModel.retryMock()
                    } else if (state.navPath.subject == "সাল" && state.qbankSelectedYear != null) {
                        // QBank সাল-মোড: navPath আসল কোনো subject/subTopic pair না (শুধু
                        // ডেপথ ঠিক রাখতে বসানো placeholder), তাই সরাসরি ওই সালটাই আবার লোড করি।
                        viewModel.selectQBankYear(state.qbankSelectedYear!!)
                    } else if (mode == StudyMode.QBANK &&
                               (state.qbankFilterMode == QBankFilterMode.POST || state.qbankFilterMode == QBankFilterMode.DESIGNATION) &&
                               state.navPath.subject == "পদ") {
                        // পদবী-মোড (আগে "পদ") — navPath("পদ", institutionName) placeholder, আসল
                        // subject/subTopic pair না, তাই সরাসরি সেই institution আবার লোড করি
                        val institutionName = state.navPath.subTopic
                        viewModel.navigateBack()
                        if (institutionName != null) viewModel.selectQBankInstitutionUnderPost(institutionName)
                    } else if (mode == StudyMode.QBANK && state.qbankFilterMode == QBankFilterMode.INSTITUTION) {
                        // প্রতিষ্ঠান-মোড — navPath(institution, designation) আসল pair, কিন্তু এখন
                        // ID-ভিত্তিক ফ্ল্যাট-ফেচ (selectQBankDesignationUnderInstitution) —
                        // পুরনো raw navigateToSubTopic() আর কাজ করে না (সেই টেক্সট-কলাম নেই)
                        val designationName = state.navPath.subTopic
                        viewModel.navigateBack()
                        if (designationName != null) viewModel.selectQBankDesignationUnderInstitution(designationName)
                    } else {
                        // Same topic reload — বাকি সব জায়গায় (ডিফল্ট Quiz/Study) navPath এখন
                        // Phase 6-এর লেজি টপিক-নাম, তাই navigateToSubTopicLazy() ব্যবহার করতে
                        // হবে (topicId নাম দিয়ে state.subTopics থেকে resolve করে) — নাহলে পুরনো
                        // path Room-এ কিছু না পেয়ে আবার পুরো sheet fetch করতে যেত।
                        // নেভিগেশন ছাড়াই একই টপিক রিলোড (দেখো QuizViewModel.retryCurrentTopic())
                        viewModel.retryCurrentTopic()
                    }
                },
                onHome  = {
                    // ── FIX ("অ্যাড বন্ধ হওয়ার পর সাদা স্ক্রিন, ব্যাক বাটনও কাজ করে না"):
                    // QBank পদবী/প্রতিষ্ঠান/সাল-মোডে navPath একটা synthetic/placeholder
                    // path (আসল Subject→SubTopic হায়ারার্কি না) — generic navigateBack()
                    // এটা বুঝতে পারে না, ফলে state এমন এক অবস্থায় চলে যেত যেটা CoreScreen-এর
                    // কোনো when-branch-ই ম্যাচ করতো না (স্ক্রিন সাদা), আর BackHandler-ও
                    // ইতিমধ্যে ভাঙা navPath নিয়ে বিভ্রান্ত হয়ে যেত। এখন BackHandler-এর মতোই
                    // এখানেও চেক করে সঠিক ফাংশন কল হচ্ছে। ──
                    val useQBankFilterBack = mode == StudyMode.QBANK &&
                        !state.isMockZone && !state.isModelTestZone &&
                        !state.isModelTestSubjectPicker && !state.isQBankMtZone && state.activeQBankMt == null &&
                        !state.isQBankTopicTestZone && state.activeQBankTopicTest == null
                    if (useQBankFilterBack) viewModel.qbankFilterBack() else viewModel.navigateBack()
                },
                onRetryWrong = if (state.activeQBankTopicTest != null) {
                    { viewModel.retryQBankTopicTestWrongOnly() }
                } else null,
                wrongCount = state.result!!.reviewItems.count { it.status == "wrong" }
            )
        }

        // ── QBank পদবী/প্রতিষ্ঠান-মোডের ৩য় লেয়ার (প্রশ্নপত্র) — এক্সাম-পেপার স্টাইল
        // রিভিউ স্ক্রিন (উত্তর সরাসরি দেখানো, MCQ বাটন/টাইমার/সাবমিট নেই) — ব্যবহারকারীর
        // দেওয়া ডিজাইন অনুযায়ী। ── FIX: এই স্টাইল শুধু "written" প্রশ্নের জন্য — MCQ
        // প্রশ্ন থাকলে (এই institution/post-এর exam paper MCQ হলে) সাধারণ ইন্টারেক্টিভ
        // কুইজ স্ক্রিনই (নিচের depth==2 branch) দেখাবে, আগের মতোই। বাকি সব QBank/Quiz/
        // Study ফ্লো আগের মতোই অপরিবর্তিত। ──
        mode == StudyMode.QBANK &&
            (state.qbankFilterMode == QBankFilterMode.POST || state.qbankFilterMode == QBankFilterMode.DESIGNATION ||
             state.qbankFilterMode == QBankFilterMode.INSTITUTION) &&
            state.navPath.depth() == 2 &&
            state.questions.any { it.questionType.equals("written", ignoreCase = true) } &&
            !(qbankTwoPart && qbankPart == 0) && qbankTypeScope != 0 -> {
            val institutionOrSubject = when (state.qbankFilterMode) {
                QBankFilterMode.INSTITUTION -> state.navPath.subject ?: ""   // প্রতিষ্ঠান-মোডে navPath = (institution, designation)
                else -> state.navPath.subTopic ?: ""                        // পদবী-মোডে navPath = ("পদ", institution) placeholder
            }
            val postOrDesignation = when (state.qbankFilterMode) {
                QBankFilterMode.INSTITUTION -> state.navPath.subTopic ?: ""
                else -> state.qbankSelectedPost ?: state.qbankDirectPost ?: ""
            }
            val paperContent: @Composable () -> Unit = {
            QBankExamPaperScreen(
                institutionName = institutionOrSubject,
                postName        = postOrDesignation,
                // প্রতিষ্ঠানের নাম সবসময় দেখাবে (নাম থাকলে) — GRADE-গেট তুলে দেওয়া হয়েছে
                showInstitution = true,
                // ── শুধু written অংশ — এই institution-এ MCQ+written মিশে থাকলেও
                // MCQ গুলো এই এক্সাম-পেপার ভিউতে দেখাবে না (কুইজ-স্ক্রিনে আলাদা দেখা যাবে না
                // এখানে যেহেতু একটাই স্ক্রিন-স্লট — বর্তমানে প্রতি institution সাধারণত
                // এক টাইপেরই হয়, তবে ভবিষ্যতে মিশ্র হলে MCQ অংশও এখানেই যোগ করা যাবে) ──
                // Written + পেপার-টেমপ্লেটের গ্রুপ-করা MCQ (Replace/Choose — Admin PaperComposer): ছাপা পেপারের মতো একসাথে দেখাতে
                questions       = state.questions.filter {
                    it.questionType.equals("written", ignoreCase = true) ||
                        (it.isGrouped() && paperIsMcqHeading(it.groupHeading))
                },
                // হেডারের মোট সংখ্যা — written-only ফিল্টারের আগের আনফিল্টারড মোট
                totalCount        = state.questions.size,
                isAdmin         = state.isAdmin,
                onBack          = {
                    val useQBankFilterBack = !state.isMockZone && !state.isModelTestZone && !state.isModelTestSubjectPicker && !state.isQBankMtZone && state.activeQBankMt == null
                    if (useQBankFilterBack) viewModel.qbankFilterBack() else viewModel.navigateBack()
                },
                onBookmark      = { qid -> viewModel.toggleBookmark(qid) },
                onReport        = { idx, issue -> viewModel.reportQuestion(idx, issue) },
                onPaperTest     = { viewModel.startPaperTest() },
                paperTestLoading = state.paperTestLoading,
                paperTestError  = state.paperTestError,
                paperTestProgress = state.paperTestProgress
            )
            }
            if (qbankTwoPart) {
                androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.fillMaxSize()) {
                    QBankTwoPartBar(qbankPart, qbankMcqN, qbankWrittenN) { qbankPart = it }
                    androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.weight(1f)) { paperContent() }
                }
            } else paperContent()
        }

        // ── Question List (depth 2) ──
        state.navPath.depth() == 2 -> {
            // ── Display Mode: Paginated — কুইজ/টেস্টে একবারে একটা প্রশ্ন।
            // টপিক-কুইজে প্রশ্ন ৫০টা করে পেজে লোড হয় (totalQuestions > লোড
            // হওয়া সংখ্যা) — আগের শর্তে ঠিক সেই ক্ষেত্রেই Paginated চলত না,
            // সব স্ক্রলে দেখাত। এখন পেজ-করা লিস্টেও Paginated চলবে;
            // PaginatedTestScreen শেষ প্রশ্নে পরের পেজ নিজে লোড করে নেয়। ──
            if (state.questionPresentationMode == "paginated" && state.isQuizActive && state.questions.isNotEmpty()) {
                PaginatedTestScreen(
                    viewModel = viewModel,
                    mode = mode,
                    state = state,
                    onBack = {
                        val useQBankFilterBack = mode == StudyMode.QBANK &&
                            !state.isMockZone && !state.isModelTestZone &&
                            !state.isModelTestSubjectPicker && !state.isQBankMtZone && state.activeQBankMt == null &&
                            state.activeQBankTopicTest == null && !state.showResult
                        if (useQBankFilterBack) viewModel.qbankFilterBack() else viewModel.navigateBack()
                    },
                    currentUser = currentUser,
                    onAdminEdit = onAdminEdit,
                    onAdminDelete = onAdminDelete
                )
            } else {
            // ── QBank: ইউজার কোন প্রশ্নপত্রে আছে — প্রশ্ন-কার্ডের \"আরও এসেছে\" চিপ থেকে
            // বর্তমান প্রশ্নপত্রের appearance বাদ দিতে (দেখো ExamAppearanceInfo.kt) ──
            val appearanceCtx = if (mode == StudyMode.QBANK) when (state.qbankFilterMode) {
                QBankFilterMode.INSTITUTION -> com.hanif.smartstudy.ui.shared.QBankAppearanceCtx(
                    post = state.navPath.subTopic, institution = state.navPath.subject)
                QBankFilterMode.POST, QBankFilterMode.DESIGNATION -> com.hanif.smartstudy.ui.shared.QBankAppearanceCtx(
                    post = state.qbankSelectedPost ?: state.qbankDirectPost, institution = state.navPath.subTopic)
                QBankFilterMode.YEAR -> com.hanif.smartstudy.ui.shared.QBankAppearanceCtx(year = state.qbankSelectedYear)
            } else null
            val listContent: @Composable () -> Unit = {
            androidx.compose.runtime.CompositionLocalProvider(
                com.hanif.smartstudy.ui.shared.LocalQBankAppearanceCtx provides appearanceCtx
            ) {
            QuestionListScreen(
                viewModel           = viewModel,
                onStudyAction       = onStudyAction,
                mode                = state.mode,
                subject             = state.navPath.subject ?: "",
                subTopic            = state.navPath.subTopic ?: "",
                questions           = state.questions,
                timerSec            = state.timerSec,
                totalTime           = state.totalTimeSec,
                answered            = state.answeredCount,
                currentPage         = state.currentPage,
                totalQuestions      = state.totalQuestions,
                // ── FIX ("QBank-এ MCQ প্রশ্ন লিস্টে ফোনের Back বাটনে ফ্রিজ"):
                // QuestionListScreen-এর নিজের ভেতরের BackHandler (দেখো
                // QuestionListScreen.kt) সরাসরি এই onBack কল করে, CoreScreen-এর
                // উপরের BackHandler(enabled = isInsideNav)-কে বাইপাস করে — ফলে
                // এতদিন এখানে unconditional viewModel.navigateBack() কল হতো।
                // কিন্তু QBank-এর পদবী/প্রতিষ্ঠান/সাল ফিল্টার-মোডে navPath আসল
                // Subject→SubTopic pair না (flat/placeholder), navigateBack()
                // সেটা বুঝতে পারে না — path.subject-কে ভুল করে আসল subject ধরে
                // navigateToSubjectLazy() কল করে, কোনো SubTopic না পেয়ে state
                // এমন জায়গায় আটকে যায় যেটা CoreScreen-এর কোনো when-branch-ই
                // ম্যাচ করে না (সাদা/ফ্রিজ স্ক্রিন, MCQ প্রশ্নেই এই branch ব্যবহার
                // হয় বলে সমস্যাটা সেখানেই বেশি ধরা পড়ত)। এখন উপরের BackHandler-এর
                // মতোই সঠিক ফাংশন বেছে নেওয়া হচ্ছে। ──
                onBack              = {
                    val useQBankFilterBack = mode == StudyMode.QBANK &&
                        !state.isMockZone && !state.isModelTestZone &&
                        !state.isModelTestSubjectPicker && !state.isQBankMtZone && state.activeQBankMt == null &&
                        state.activeQBankTopicTest == null && !state.showResult
                    if (useQBankFilterBack) viewModel.qbankFilterBack() else viewModel.navigateBack()
                },
                onSubmit            = { viewModel.submitQuiz() },
                // ── QBank প্রশ্নপত্র হেডার: ওপরে পদবী, নিচে প্রতিষ্ঠান (GRADE-গেট তুলে দেওয়া হয়েছে) ──
                qbankTitle          = if (mode == StudyMode.QBANK) when (state.qbankFilterMode) {
                    QBankFilterMode.INSTITUTION -> state.navPath.subTopic
                    QBankFilterMode.POST, QBankFilterMode.DESIGNATION ->
                        state.qbankSelectedPost ?: state.qbankDirectPost
                    else -> null
                }?.takeIf { it.isNotBlank() } else null,
                // লোডিং হেডারের প্রথম লাইন: প্রশ্নপত্রের নাম (প্রতিষ্ঠান - সাল)
                qbankPaperLabel     = if (mode == StudyMode.QBANK) when (state.qbankFilterMode) {
                    QBankFilterMode.INSTITUTION -> state.navPath.subject
                    QBankFilterMode.POST, QBankFilterMode.DESIGNATION -> state.navPath.subTopic
                    else -> null
                }?.takeIf { it.isNotBlank() } else null,
                qbankInstitution    = if (mode == StudyMode.QBANK) when (state.qbankFilterMode) {
                    QBankFilterMode.INSTITUTION -> state.navPath.subject
                    QBankFilterMode.POST, QBankFilterMode.DESIGNATION -> state.navPath.subTopic
                    else -> null
                }?.takeIf { it.isNotBlank() } else null,
                currentUser         = currentUser,
                highlightQuestionId = state.highlightQuestionId,
                onHighlightConsumed = { viewModel.consumeHighlight() },
                onAdminEdit         = onAdminEdit,
                onAdminDelete       = onAdminDelete,
                onAdminMoveQuestions = onAdminMoveQuestions,
                onAdminRenameSubject  = onAdminRenameSubject,
                onAdminDeleteSubject  = onAdminDeleteSubject,
                onAdminRenameSubTopic = onAdminRenameSubTopic,
                onAdminDeleteSubTopic = onAdminDeleteSubTopic,
                forceTypeTab        = if (qbankTwoPart) 0 else qbankTypeScope
            )
            }
            }
            if (qbankTwoPart) {
                androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.fillMaxSize()) {
                    QBankTwoPartBar(qbankPart, qbankMcqN, qbankWrittenN) { qbankPart = it }
                    androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.weight(1f)) { listContent() }
                }
            } else listContent()
            }
        }

        // ── SubTopic List (depth 1) — Phase 6: এখন লেজি (Topics reference-টেবিল
        // থেকে, প্রশ্ন ডাউনলোড ছাড়াই) — দেখো QuizViewModel.navigateToSubjectLazy ──
        state.navPath.depth() == 1 -> {
            SubTopicListScreen(
                subject     = state.navPath.subject ?: "",
                mode        = state.mode,
                subTopics   = state.subTopics,
                cachedTopicIds = state.cachedTopicIds,
                isLoading   = state.isLoading,
                onSubTopic  = { viewModel.navigateToSubTopicLazy(it) },
                statusByTopic = if (mode == StudyMode.STUDY) topicStatuses else emptyMap(),
                reviewProgress = state.reviewProgressTopics,
                onModelTest = { viewModel.openModelTestZone(it) },
                onBack      = { viewModel.navigateBack() },
                initialScrollIndex   = state.subTopicScrollIndex,
                onScrollIndexChanged = { viewModel.updateSubTopicScrollIndex(it) },
                isAdmin         = state.isAdmin,
                isReorderMode   = state.isReorderMode,
                isSavingOrder   = state.isSavingOrder,
                orderSavedMsg   = state.orderSavedMsg,
                onToggleReorder = { viewModel.toggleReorderMode() },
                onMoveSubTopic  = { from, to -> viewModel.moveSubTopic(from, to) },
                enableSerialManager = true,
                onSaveSerialOrder = { viewModel.applySubTopicSerialOrder(it) },
                onRenameSubTopic = { old, new ->
                    onAdminRenameSubTopic?.invoke(sheetKey, state.navPath.subject ?: "", old, new)
                },
                onDeleteSubTopic = { name ->
                    onAdminDeleteSubTopic?.invoke(sheetKey, state.navPath.subject ?: "", name)
                },
                // ── Move-এর destination Subject picker — বর্তমান sheet-এর সব Subject
                // (বর্তমানটা বাদে) ──
                otherSubjectsForMove = state.subjects.map { it.name }.filterNot { it == state.navPath.subject },
                onMoveSubTopicToSubject = { old, newSubject, newTopicName ->
                    onAdminMoveSubTopic?.invoke(sheetKey, state.navPath.subject ?: "", old, newSubject, newTopicName)
                },
                // ── Move ডায়ালগের Subject তালিকায় Rename/Delete — ডায়ালগে সাথে সাথে দেখায়,
                // ডাটাবেজ সেভ ব্যাকগ্রাউন্ডে (দেরিতে হলেও মুছে-ফেলা/পুরনো নাম আর ফিরে আসে না) ──
                onRenameOtherSubject = if (onAdminRenameSubject != null) { { old: String, new: String -> onAdminRenameSubject.invoke(sheetKey, old, new) } } else null,
                onDeleteOtherSubject = if (onAdminDeleteSubject != null) { { name: String -> onAdminDeleteSubject.invoke(sheetKey, name) } } else null,
                onMergeSubTopic = if (onAdminMergeSubTopic != null) { { old: String, tSubject: String, tTopic: String ->
                    onAdminMergeSubTopic.invoke(sheetKey, state.navPath.subject ?: "", old, tSubject, tTopic)
                } } else null,
                onMergeOtherSubject = if (onAdminMergeSubject != null) { { src: String, tgt: String -> onAdminMergeSubject.invoke(sheetKey, src, tgt) } } else null,
                topicsBySubject = state.subjects.associate { sj -> sj.name to sj.subTopics.filterNot { it.isModelTest }.map { it.name } }
                    .filterValues { it.isNotEmpty() }
            )
        }

        // ── QBank প্রতিষ্ঠান-মোড, depth0, প্রতিষ্ঠান এখনো বাছাই করা হয়নি — প্রতিষ্ঠানের তালিকা ──
        mode == StudyMode.QBANK && state.qbankFilterMode == QBankFilterMode.INSTITUTION &&
            state.navPath.depth() == 0 && state.qbankSelectedInstitution == null -> {
            SubjectListScreen(
                audienceLabel = com.hanif.smartstudy.util.AudienceFilter.audienceGroupLabel(currentUser),
                onOpenQBankTopicManager = openQBankManager,
                mode       = state.mode,
                subjects   = state.qbankInstitutions,
                weakTopics = emptyList(),
                isReorderMode   = state.isReorderMode,
                isSavingOrder   = state.isSavingOrder,
                orderSavedMsg   = state.orderSavedMsg,
                onToggleReorder = { viewModel.toggleReorderMode() },
                onMoveSubject   = { from, to -> viewModel.moveQBankTop(from, to) },
                enableSerialManager = true,
                onSaveSerialOrder = { viewModel.applyQBankTopSerial(it) },
                isLoading  = state.isLoading,
                error      = state.error,
                // ── প্রতিটা নতুন প্রতিষ্ঠান খোলার সময় স্ক্রল ইনডেক্স রিসেট — নাহলে আগের
                // যেকোনো লিস্টের পুরনো স্ক্রল পজিশন ভুল করে এখানে দেখাতে পারে ──
                onSubject  = { viewModel.updateSubTopicScrollIndex(0); viewModel.selectQBankInstitution(it) },
                onMockZone = { viewModel.openMockZone() },
                onModelTestZone = { viewModel.openModelTestPicker() },
                // ── App feature request ৩: Institution লিস্টে Rename/Delete (Quiz-এর
                // Subject-এর মতোই) — নাম থেকে institutionId রিজলভ করে ভিউমডেলের নতুন
                // ref-table-aware ফাংশন কল করা হয় (দেখো QuizViewModel.adminRenameQBankInstitution) ──
                isAdmin         = state.isAdmin,
                onRenameSubject = { old, new ->
                    val id = state.qbankInstitutions.find { it.name == old }?.subjectId
                    if (!id.isNullOrBlank()) viewModel.adminRenameQBankInstitution(id, new)
                },
                onDeleteSubject = { name ->
                    val id = state.qbankInstitutions.find { it.name == name }?.subjectId
                    if (!id.isNullOrBlank()) viewModel.adminDeleteQBankInstitution(id)
                },
                onMergeSubject  = { src, tgt ->
                    val id = state.qbankInstitutions.find { it.name == src }?.subjectId
                    if (!id.isNullOrBlank()) viewModel.adminMoveQBankInstitution(id, tgt)
                },
                emojiOverrides  = state.emojiOverrides,
                refType         = "institutions",
                onEmojiChange   = { id, emoji -> viewModel.adminSetEmoji("institutions", id, emoji) },
                // ── QBank টপিক টেস্ট এন্ট্রি (বিষয় → টপিক ধরে সিরিয়াল টেস্ট) ──
                headerSlot      = {
                    Column {
                        QBankSyncStatusBar(state = state, onSyncNow = { viewModel.forceQBankSync() })
                        QBankTopicTestEntryButton { viewModel.openQBankTopicTest() }
                    }
                },
                showQBankFilterBar      = true,
                qbankFilterMode         = state.qbankFilterMode,
                onQBankFilterModeChange = { viewModel.setQBankFilterMode(it) },
                qbankSearchQuery        = state.qbankSearchQuery,
                onQBankSearchQueryChange = { viewModel.setQBankSearchQuery(it) },
                isRefreshing = state.isRefreshing,
                onRefresh    = { viewModel.refreshCurrentMode() }
            )
        }

        // ── QBank প্রতিষ্ঠান-মোড, প্রতিষ্ঠান বাছাই করা হয়েছে — এর আন্ডারে পদবীর তালিকা
        // (navPath এখনো depth0-ই, ইচ্ছাকৃতভাবে — দেখো selectQBankInstitution()) ──
        mode == StudyMode.QBANK && state.qbankFilterMode == QBankFilterMode.INSTITUTION &&
            state.navPath.depth() == 0 && state.qbankSelectedInstitution != null -> {
            SubTopicListScreen(
                subject     = state.qbankSelectedInstitution ?: "",
                mode        = state.mode,
                subTopics   = state.qbankDesignationsUnderInstitution,
                isReorderMode   = state.isReorderMode,
                isSavingOrder   = state.isSavingOrder,
                orderSavedMsg   = state.orderSavedMsg,
                onToggleReorder = { viewModel.toggleReorderMode() },
                onMoveSubTopic  = { from, to -> viewModel.moveQBankNested(from, to) },
                enableSerialManager = true,
                onSaveSerialOrder = { viewModel.applyQBankNestedSerial(it) },
                onSubTopic  = { viewModel.selectQBankDesignationUnderInstitution(it) },
                onModelTest = { viewModel.openModelTestZone(it) },
                onBack      = { viewModel.qbankFilterBack() },
                initialScrollIndex   = state.subTopicScrollIndex,
                onScrollIndexChanged = { viewModel.updateSubTopicScrollIndex(it) },
                // ── App feature request ৩: এই নেস্টেড লিস্টে পদবী Rename/Delete/Move —
                // topicId এখানে আসলে postId (দেখো rebuildQBankInstitutions()-এ
                // SubTopicEntry.topicId = postId) ──
                isAdmin          = state.isAdmin,
                onRenameSubTopic = { old, new ->
                    val id = state.qbankDesignationsUnderInstitution.find { it.name == old }?.topicId
                    if (!id.isNullOrBlank()) viewModel.adminRenameQBankPost(id, new)
                },
                onDeleteSubTopic = { name ->
                    val id = state.qbankDesignationsUnderInstitution.find { it.name == name }?.topicId
                    if (!id.isNullOrBlank()) viewModel.adminDeleteQBankPost(id)
                },
                // ── "Move" = এই পদবীটাকে অন্য পদবীর সাথে merge (সব প্রশ্ন-লিংক নতুন
                // পদবীতে সরে যায়) — otherSubjectsForMove এ বিদ্যমান সব পদবীর নাম (নিজেরটা
                // বাদে) দেখানো হয় ──
                otherSubjectsForMove = state.qbankPosts.map { it.name },
                onMoveSubTopicToSubject = { old, newPostName, _ ->
                    val id = state.qbankDesignationsUnderInstitution.find { it.name == old }?.topicId
                    if (!id.isNullOrBlank()) viewModel.adminMoveQBankPost(id, newPostName)
                },
                // ── Move ডায়ালগের "অন্য পদবী" তালিকায় Rename/Delete ──
                onRenameOtherSubject = { old, new ->
                    val id = state.qbankPosts.find { it.name == old }?.subjectId
                    if (!id.isNullOrBlank()) viewModel.adminRenameQBankPost(id, new)
                },
                onDeleteOtherSubject = { name ->
                    val id = state.qbankPosts.find { it.name == name }?.subjectId
                    if (!id.isNullOrBlank()) viewModel.adminDeleteQBankPost(id)
                }
            )
        }

        // ── QBank সাল-মোড, depth0 — সালের তালিকা (সাল বাছাই করলেই navPath সরাসরি
        // depth2-এ চলে যায় flat প্রশ্ন-লিস্ট নিয়ে, তাই এখানে দ্বিতীয় কোনো ধাপ নেই) ──
        mode == StudyMode.QBANK && state.qbankFilterMode == QBankFilterMode.YEAR &&
            state.navPath.depth() == 0 -> {
            SubjectListScreen(
                audienceLabel = com.hanif.smartstudy.util.AudienceFilter.audienceGroupLabel(currentUser),
                onOpenQBankTopicManager = openQBankManager,
                mode       = state.mode,
                subjects   = state.qbankYears,
                weakTopics = emptyList(),
                isReorderMode   = state.isReorderMode,
                isSavingOrder   = state.isSavingOrder,
                orderSavedMsg   = state.orderSavedMsg,
                onToggleReorder = { viewModel.toggleReorderMode() },
                onMoveSubject   = { from, to -> viewModel.moveQBankTop(from, to) },
                enableSerialManager = true,
                onSaveSerialOrder = { viewModel.applyQBankTopSerial(it) },
                isLoading  = state.isLoading,
                error      = state.error,
                onSubject  = { viewModel.selectQBankYear(it) },
                onMockZone = { viewModel.openMockZone() },
                onModelTestZone = { viewModel.openModelTestPicker() },
                // ── App feature request ৩: সালের Rename/Delete — "সাল" reference-টেবিল
                // না (নাম-ই সরাসরি year value, কোনো id নেই), তাই সরাসরি নাম দিয়েই কাজ করে ──
                isAdmin         = state.isAdmin,
                onRenameSubject = { old, new -> viewModel.adminRenameQBankYear(old, new) },
                onDeleteSubject = { name -> viewModel.adminDeleteQBankYear(name) },
                // ── QBank টপিক টেস্ট এন্ট্রি (বিষয় → টপিক ধরে সিরিয়াল টেস্ট) ──
                headerSlot      = {
                    Column {
                        QBankSyncStatusBar(state = state, onSyncNow = { viewModel.forceQBankSync() })
                        QBankTopicTestEntryButton { viewModel.openQBankTopicTest() }
                    }
                },
                showQBankFilterBar      = true,
                qbankFilterMode         = state.qbankFilterMode,
                onQBankFilterModeChange = { viewModel.setQBankFilterMode(it) },
                qbankSearchQuery        = state.qbankSearchQuery,
                onQBankSearchQueryChange = { viewModel.setQBankSearchQuery(it) },
                isRefreshing = state.isRefreshing,
                onRefresh    = { viewModel.refreshCurrentMode() }
            )
        }

        // ── QBank পদবী-মোড (আগে নাম ছিল "পদ"), depth0, পদবী এখনো বাছাই করা হয়নি —
        // পদবীর তালিকা। নতুন schema-র Posts/Institutions/Exam_Appearances
        // reference-টেবিল থেকে (দেখো QuizViewModel.rebuildQBankPosts) —
        // INSTITUTION মোডের প্যাটার্নেই ──
        mode == StudyMode.QBANK &&
            (state.qbankFilterMode == QBankFilterMode.POST || state.qbankFilterMode == QBankFilterMode.DESIGNATION) &&
            state.navPath.depth() == 0 && state.qbankSelectedPost == null -> {
            SubjectListScreen(
                audienceLabel = com.hanif.smartstudy.util.AudienceFilter.audienceGroupLabel(currentUser),
                onOpenQBankTopicManager = openQBankManager,
                mode       = state.mode,
                subjects   = state.qbankPosts,
                weakTopics = emptyList(),
                isReorderMode   = state.isReorderMode,
                isSavingOrder   = state.isSavingOrder,
                orderSavedMsg   = state.orderSavedMsg,
                onToggleReorder = { viewModel.toggleReorderMode() },
                onMoveSubject   = { from, to -> viewModel.moveQBankTop(from, to) },
                enableSerialManager = true,
                onSaveSerialOrder = { viewModel.applyQBankTopSerial(it) },
                isLoading  = state.isLoading,
                error      = state.error,
                onSubject  = { viewModel.updateSubTopicScrollIndex(0); viewModel.selectQBankPost(it) },
                // ── বিসিএস/প্রাথমিক/নিবন্ধন চিপে ট্যাপ করলে সরাসরি প্রশ্নপত্র (১৬-২০ গ্রেডে আগের মতো) ──
                onSubjectDirect = { viewModel.updateSubTopicScrollIndex(0); viewModel.selectQBankPostDirect(it) },
                onQBankCategoryPaper = { post, paper -> viewModel.updateSubTopicScrollIndex(0); viewModel.selectQBankCategoryPaper(post, paper) },
                onMockZone = { viewModel.openMockZone() },
                onModelTestZone = { viewModel.openModelTestPicker() },
                // ── App feature request ৩: পদবী লিস্টে Rename/Delete (Institution লিস্টের
                // মতোই প্যাটার্ন) ──
                isAdmin         = state.isAdmin,
                onRenameSubject = { old, new ->
                    val id = state.qbankPosts.find { it.name == old }?.subjectId
                    if (!id.isNullOrBlank()) viewModel.adminRenameQBankPost(id, new)
                },
                onDeleteSubject = { name ->
                    val id = state.qbankPosts.find { it.name == name }?.subjectId
                    if (!id.isNullOrBlank()) viewModel.adminDeleteQBankPost(id)
                },
                // 🔀 Merge To: পদবীর সব প্রশ্ন-লিংক অন্য পদবীতে, এটা আর থাকে না
                onMergeSubject  = { src, tgt ->
                    val id = state.qbankPosts.find { it.name == src }?.subjectId
                    if (!id.isNullOrBlank()) viewModel.adminMoveQBankPost(id, tgt)
                },
                emojiOverrides  = state.emojiOverrides,
                refType         = "posts",
                onEmojiChange   = { id, emoji -> viewModel.adminSetEmoji("posts", id, emoji) },
                // ── QBank টপিক টেস্ট এন্ট্রি (বিষয় → টপিক ধরে সিরিয়াল টেস্ট) ──
                headerSlot      = {
                    Column {
                        QBankSyncStatusBar(state = state, onSyncNow = { viewModel.forceQBankSync() })
                        QBankTopicTestEntryButton { viewModel.openQBankTopicTest() }
                    }
                },
                showQBankFilterBar      = true,
                qbankFilterMode         = state.qbankFilterMode,
                onQBankFilterModeChange = { viewModel.setQBankFilterMode(it) },
                qbankSearchQuery        = state.qbankSearchQuery,
                onQBankSearchQueryChange = { viewModel.setQBankSearchQuery(it) },
                isRefreshing = state.isRefreshing,
                onRefresh    = { viewModel.refreshCurrentMode() }
            )
        }

        // ── QBank পদবী-মোড, পদবী বাছাই করা হয়েছে — এর আন্ডারে প্রতিষ্ঠানের তালিকা
        // (navPath এখনো depth0-ই, ইচ্ছাকৃতভাবে — দেখো selectQBankPost()) ──
        mode == StudyMode.QBANK &&
            (state.qbankFilterMode == QBankFilterMode.POST || state.qbankFilterMode == QBankFilterMode.DESIGNATION) &&
            state.navPath.depth() == 0 && state.qbankSelectedPost != null -> {
            SubTopicListScreen(
                subject     = state.qbankSelectedPost ?: "",
                mode        = state.mode,
                subTopics   = state.qbankInstitutionsUnderPost,
                isReorderMode   = state.isReorderMode,
                isSavingOrder   = state.isSavingOrder,
                orderSavedMsg   = state.orderSavedMsg,
                onToggleReorder = { viewModel.toggleReorderMode() },
                onMoveSubTopic  = { from, to -> viewModel.moveQBankNested(from, to) },
                enableSerialManager = true,
                onSaveSerialOrder = { viewModel.applyQBankNestedSerial(it) },
                onSubTopic  = { viewModel.selectQBankInstitutionUnderPost(it) },
                onModelTest = { viewModel.openModelTestZone(it) },
                onBack      = { viewModel.qbankFilterBack() },
                initialScrollIndex   = state.subTopicScrollIndex,
                onScrollIndexChanged = { viewModel.updateSubTopicScrollIndex(it) },
                // ── App feature request ৩: এই নেস্টেড লিস্টে প্রতিষ্ঠান Rename/Delete/Move —
                // topicId এখানে আসলে institutionId (দেখো rebuildQBankPosts()-এ
                // SubTopicEntry.topicId = instId) ──
                isAdmin          = state.isAdmin,
                onRenameSubTopic = { old, new ->
                    val id = state.qbankInstitutionsUnderPost.find { it.name == old }?.topicId
                    if (!id.isNullOrBlank()) viewModel.adminRenameQBankInstitution(id, new)
                },
                onDeleteSubTopic = { name ->
                    val id = state.qbankInstitutionsUnderPost.find { it.name == name }?.topicId
                    if (!id.isNullOrBlank()) viewModel.adminDeleteQBankInstitution(id)
                },
                otherSubjectsForMove = state.qbankInstitutions.map { it.name },
                onMoveSubTopicToSubject = { old, newInstitutionName, _ ->
                    val id = state.qbankInstitutionsUnderPost.find { it.name == old }?.topicId
                    if (!id.isNullOrBlank()) viewModel.adminMoveQBankInstitution(id, newInstitutionName)
                },
                // ── Move ডায়ালগের "অন্য প্রতিষ্ঠান" তালিকায় Rename/Delete ──
                onRenameOtherSubject = { old, new ->
                    val id = state.qbankInstitutions.find { it.name == old }?.subjectId
                    if (!id.isNullOrBlank()) viewModel.adminRenameQBankInstitution(id, new)
                },
                onDeleteOtherSubject = { name ->
                    val id = state.qbankInstitutions.find { it.name == name }?.subjectId
                    if (!id.isNullOrBlank()) viewModel.adminDeleteQBankInstitution(id)
                }
            )
        }

        // ── Subject List (depth 0, root) — Quiz, Study (QBank-এর ৩টা ফিল্টার-মোডই
        // (পদবী/প্রতিষ্ঠান/সাল) উপরের কেসগুলোতে ধরা পড়ে, তাই QBank এখানে আসে না) —
        // Phase 6: এখন লেজি (Subjects reference-টেবিল থেকে) ──
        else -> {
            SubjectListScreen(
                audienceLabel = com.hanif.smartstudy.util.AudienceFilter.audienceGroupLabel(currentUser),
                onOpenQBankTopicManager = openQBankManager,
                mode       = state.mode,
                subjects   = state.subjects,
                weakTopics = state.weakTopics,
                isLoading  = state.isLoading,
                error      = state.error,
                onSubject  = { viewModel.updateSubTopicScrollIndex(0); viewModel.navigateToSubjectLazy(it) },
                reviewProgress = state.reviewProgressSubjects,
                onMockZone = { viewModel.openMockZone() },
                onModelTestZone = { viewModel.openModelTestPicker() },
                isAdmin         = state.isAdmin,
                isReorderMode   = state.isReorderMode,
                isSavingOrder   = state.isSavingOrder,
                orderSavedMsg   = state.orderSavedMsg,
                onToggleReorder = { viewModel.toggleReorderMode() },
                onMoveSubject   = { from, to -> viewModel.moveSubject(from, to) },
                enableSerialManager = true,
                onSaveSerialOrder = { viewModel.applySubjectSerialOrder(it) },
                onRenameSubject = { old, new -> onAdminRenameSubject?.invoke(sheetKey, old, new) },
                onDeleteSubject = { name -> onAdminDeleteSubject?.invoke(sheetKey, name) },
                onMergeSubject  = if (onAdminMergeSubject != null) { { src: String, tgt: String -> onAdminMergeSubject.invoke(sheetKey, src, tgt) } } else null,
                // ── App feature request ৪: Subject-এরও ইমুজি বদলানো যাবে (Quiz/Study/QBank
                // তিন মোডেই — একই "Subjects" শিট, subject_id প্রিফিক্স দিয়ে মোড আলাদা থাকে) ──
                emojiOverrides  = state.emojiOverrides,
                refType         = "subjects",
                onEmojiChange   = { id, emoji -> viewModel.adminSetEmoji("subjects", id, emoji) },
                // ── QBank-এ থাকলে ফিল্টার বার দেখাও (ডিফল্ট পদবী-চিপ সিলেক্টেড), Quiz/Study-তে না ──
                showQBankFilterBar      = mode == StudyMode.QBANK,
                qbankFilterMode         = state.qbankFilterMode,
                onQBankFilterModeChange = { viewModel.setQBankFilterMode(it) },
                qbankSearchQuery        = state.qbankSearchQuery,
                onQBankSearchQueryChange = { viewModel.setQBankSearchQuery(it) },
                isRefreshing = state.isRefreshing,
                onRefresh    = { viewModel.refreshCurrentMode() },
                // ── Quiz: গ্রিডের শেষে "+ Set Own Subject" (SSC/HSC/বিষয় বাছাই) ──
                ownPick         = state.ownPick,
                onOwnPickChange = if (mode == StudyMode.QUIZ) { { viewModel.setOwnPick(it) } } else null,
                onOwnPickOpen   = if (mode == StudyMode.QUIZ) { { viewModel.openOwnPick() } } else null,
                ownScopeActive  = state.ownScopeActive,
                // ── Study Nav Phase 1: শুধু Study ট্যাবে "আমার পড়াশোনা" ──
                headerSlot   = if (mode == StudyMode.STUDY) {
                    @Composable {
                        StudyHomeSection(
                            subjects    = state.subjects,
                            viewModel   = viewModel,
                            onOpenTopic = { subj, topic -> viewModel.openStudyTopicDirect(subj, topic) }
                        )
                    }
                } else null
            )
        }
    }
}

/**
 * ── QBank sync অবস্থার ছোট বার (ক্যাটাগরি গ্রিডের উপরে):
 * লোকাল sync হওয়া manifest version, সার্ভারের version (জানা থাকলে),
 * শেষ সফল sync-এর সময়, ব্যর্থ হলে আসল কারণ, আর "এখনই sync করো"
 * বাটন — চলাকালীন স্পিনার+অবস্থা, শেষে সফল/ব্যর্থ বার্তা। ──
 */
@Composable
private fun QBankSyncStatusBar(
    state: com.hanif.smartstudy.viewmodel.QuizUiState,
    onSyncNow: () -> Unit
) {
    val lastSyncText = if (state.qbankLastSyncAt > 0L) {
        val fmt = java.text.SimpleDateFormat("dd MMM, hh:mm a", java.util.Locale.ENGLISH)
        fmt.format(java.util.Date(state.qbankLastSyncAt))
    } else "কখনো হয়নি"
    val versionText = buildString {
        append("ডেটা version: ${state.qbankSyncLocalVersion}")
        state.qbankSyncServerVersion?.let { append("  •  সার্ভার: $it") }
        append("  •  শেষ sync: $lastSyncText")
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = versionText,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            if (state.qbankSyncing) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(6.dp))
                Text("sync হচ্ছে…", fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
            } else {
                TextButton(onClick = onSyncNow) {
                    Text("🔄 এখনই sync করো", fontSize = 12.sp)
                }
            }
        }
        state.qbankSyncMsg?.takeIf { it.isNotBlank() }?.let { msg ->
            Text(
                text = msg,
                fontSize = 11.sp,
                color = if (msg.startsWith("✅")) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.error
            )
        }
        // ব্যর্থতার আসল কারণ — সফল বার্তা থাকলে পুরনো কারণ আর দেখানো হয় না
        if (!state.qbankSyncing && state.qbankSyncMsg?.startsWith("✅") != true) {
            state.qbankSyncError?.takeIf { it.isNotBlank() }?.let { err ->
                Text(
                    text = "⚠️ শেষ sync ব্যর্থ: $err",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}
