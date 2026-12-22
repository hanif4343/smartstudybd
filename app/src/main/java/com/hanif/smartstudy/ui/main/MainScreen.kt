package com.hanif.smartstudy.ui.main

import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.ui.platform.LocalContext
import com.hanif.smartstudy.ui.shared.OfflineBanner
import com.hanif.smartstudy.util.ConnectivityObserver
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hanif.smartstudy.data.model.Achievement
import com.hanif.smartstudy.data.model.StudyMode
import com.hanif.smartstudy.ui.home.HomeScreen
import com.hanif.smartstudy.ui.menu.MenuScreen
import com.hanif.smartstudy.ui.challenge.ChallengeZone
import com.hanif.smartstudy.ui.quiz.CoreScreen
import com.hanif.smartstudy.ui.search.GlobalSearchScreen
import com.hanif.smartstudy.ui.theme.NotoSansBengali
import com.hanif.smartstudy.ui.typing.TypingPracticeScreen
import com.hanif.smartstudy.util.DeepLinkAction
import com.hanif.smartstudy.util.toDeepLinkAction
import com.hanif.smartstudy.viewmodel.ChallengeViewModel
import com.hanif.smartstudy.viewmodel.MenuViewModel
import com.hanif.smartstudy.viewmodel.QuizViewModel
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

enum class BottomTab(val icon: String, val label: String) {
    HOME(      "🏠", "Home"),
    QUIZ(      "🎯", "Quiz"),
    QBANK(     "📚", "QBank"),
    STUDY(     "📖", "Study"),
    HISTORY(   "🕘", "History"),
    CHALLENGE( "⚔️", "চ্যালেঞ্জ"),
    MENU(      "☰", "Menu")
}

@Composable
fun MainScreen(
    deepLink              : DeepLinkAction = DeepLinkAction(DeepLinkAction.Type.NONE),
    onLogout              : () -> Unit     = {},
    onAchievementUnlocked : (Achievement) -> Unit = {},
    onStreakUpdated       : (Int) -> Unit  = {}
) {
    val context    = LocalContext.current
    val isOnline   by ConnectivityObserver.observe(context)
                        .collectAsStateWithLifecycle(initialValue = true)
    var currentTab     by remember { mutableStateOf(BottomTab.HOME) }
    var showSearch     by remember { mutableStateOf(false) }
    var showTyping     by remember { mutableStateOf(false) }
    // ── পর্ব ৩/৫.৩ ধাপ ৩: এখন থেকে টাইপিং-এর "সামনের দরজা" এই মোড-সিলেক্ট স্ক্রিন —
    // Focus-Mode নাজ-চেক পাস হওয়ার পর (openTypingWithFocusCheck() ইত্যাদি) সরাসরি
    // পুরনো TypingPracticeScreen-এ না গিয়ে এখানে আসবে, তারপর ইউজার নিজে Normal/
    // Smart/Exam/পুরনো-স্ক্রিন বেছে নেবে ──
    var showModeSelect by remember { mutableStateOf(false) }
    // ── পর্ব ৩/৫.৩ — মোড-সেপারেশন: নতুন, স্বতন্ত্র NormalTypingScreen-এর জন্য আলাদা
    // state — showTyping (পুরনো TypingPracticeScreen, Smart/Exam/curriculum সহ)
    // থেকে সম্পূর্ণ স্বতন্ত্র, একটাও অন্যটাকে প্রভাবিত করে না ──
    var showNormalTyping by remember { mutableStateOf(false) }
    // ── পর্ব ৩/৫.৩ ধাপ ৩: Smart Typing-এর জন্যও আলাদা, স্বতন্ত্র state ──
    var showSmartTyping by remember { mutableStateOf(false) }
    // ── পর্ব ৩/৫.৩ ধাপ ৪: Exam/Govt Mock-এর জন্য তৃতীয় স্বতন্ত্র state ──
    var showExamTyping by remember { mutableStateOf(false) }
    var showTypingRace by remember { mutableStateOf(false) }
    var showFocusModeInfo by remember { mutableStateOf(false) }
    var showAiChat     by remember { mutableStateOf(false) }
    var showViva       by remember { mutableStateOf(false) }
    var showExitDialog        by remember { mutableStateOf(false) }
    var pendingRoutineItemId  by remember { mutableStateOf<String?>(null) }

    // ── Typing/Search achievement unlock এর জন্য ──
    // এই দুটো screen এর নিজস্ব ViewModel নেই (শুধু stateless composable),
    // তাই QuizViewModel.checkAndUnlock() এর মতো একই কাজ এখানে সরাসরি
    // SessionManager দিয়ে করা হলো (CoreScreen/MenuScreen এও একই pattern
    // ব্যবহৃত হয়েছে)।
    val session = remember { com.hanif.smartstudy.util.SessionManager(context) }
    val scope   = rememberCoroutineScope()
    fun unlockAchievement(id: String) {
        scope.launch {
            if (!session.hasAchievement(id)) {
                session.unlockAchievement(id)
                com.hanif.smartstudy.data.model.Achievements.findById(id)?.let { onAchievementUnlocked(it) }
            }
        }
    }

    // Exit confirmation dialog
    if (showExitDialog) {
        AlertDialog(
            onDismissRequest = { showExitDialog = false },
            title   = { Text("অ্যাপ বন্ধ করবেন?", fontFamily = NotoSansBengali) },
            text    = { Text("আপনি কি SmartStudy বন্ধ করতে চান?", fontFamily = NotoSansBengali) },
            confirmButton = {
                TextButton(onClick = {
                    showExitDialog = false
                    (context as? androidx.activity.ComponentActivity)?.finish()
                }) { Text("হ্যাঁ, বন্ধ করুন", fontFamily = NotoSansBengali) }
            },
            dismissButton = {
                TextButton(onClick = { showExitDialog = false }) {
                    Text("না", fontFamily = NotoSansBengali)
                }
            }
        )
    }

    // Back button:
    // 1) search/typing/focus-mode-info খোলা থাকলে বন্ধ করো
    // 2) Menu ট্যাবের সাবপেজে থাকলে MenuScreen এর নিজস্ব (nested) BackHandler
    //    আগেই handle করে ফেলবে (Home থেকে শর্টকাটে আসা সাবপেজ হলে সরাসরি Home এ
    //    ফিরিয়ে দেয়, নাহলে Menu-র MAIN লিস্টে ফেরত যায়) — তাই এখানে আলাদা কিছু
    //    করার দরকার নেই।
    // 3) অন্য যেকোনো tab এ (Menu-র MAIN root সহ) থাকলে Home এ যাও
    // 4) Home এ থাকলে exit dialog দেখাও
    BackHandler(enabled = true) {
        when {
            showSearch                    -> showSearch = false
            showModeSelect                -> showModeSelect = false
            showTyping                    -> showTyping = false
            showNormalTyping              -> showNormalTyping = false
            showSmartTyping               -> showSmartTyping = false
            showExamTyping                -> showExamTyping = false
            showTypingRace                -> showTypingRace = false
            showFocusModeInfo             -> showFocusModeInfo = false
            // Support (AI Chat টাইল) ও Viva স্ক্রিনে সিস্টেম Back = স্ক্রিন বন্ধ, exit dialog নয়
            showAiChat                    -> showAiChat = false
            showViva                      -> showViva = false
            currentTab != BottomTab.HOME  -> currentTab = BottomTab.HOME
            else                          -> showExitDialog = true
        }
    }

    // FIX: তিনটা আলাদা ViewModel — একটাতে mode switch করলে অন্যটার data নষ্ট হবে না
    val quizViewModel  : QuizViewModel = viewModel(key = "quiz_vm")
    val qbankViewModel : QuizViewModel = viewModel(key = "qbank_vm")
    val studyViewModel : QuizViewModel = viewModel(key = "study_vm")
    val menuViewModel       : MenuViewModel       = viewModel()
    // NAV-FIX: Challenge/Battle VM অ্যাপ-শুরুতেই বানানো হতো (ChallengeViewModel.init
    // তখন পুরো কনটেন্ট লোড করত) — এখন শুধু CHALLENGE ট্যাবে প্রথম ঢুকলে বানানো হয়
    // (নিচে BottomTab.CHALLENGE শাখায়)। pendingInvites কোথাও ব্যবহৃত হতো না, তাই
    // challengeState-এর পুরো collect-ও তোলা হলো — MainScreen আর Challenge-এর
    // প্রতিটা state-বদলে আবার আঁকা হয় না।

    // PERF: শুধু Quiz মোডই চালুতে init — QBank/Study মোড প্রথম ট্যাব-ঢোকায়
    // lazy-init হবে (নইলে অ্যাপ খুলতেই তিনটা তালিকাই একসাথে বানানো হতো)।
    LaunchedEffect(Unit) {
        quizViewModel.setMode(StudyMode.QUIZ)
        // PERF: অ্যাপ খোলার ৩ সেকেন্ড পর (Home দেখানো শেষ হলে) QBank তালিকা
        // ব্যাকগ্রাউন্ডে তৈরি রাখা — প্রথমবার QBank ট্যাবে গেলে অপেক্ষা নয়।
        kotlinx.coroutines.delay(3000)
        if (qbankViewModel.mode != StudyMode.QBANK) qbankViewModel.setMode(StudyMode.QBANK)
    }

    // ── FIX (QBank সংখ্যা পুরনো থাকা): bottom tab-এ QBank-এ ঢুকলেই
    // manifest version যাচাই — আগে setMode শুধু cold-open-এ একবার চলত,
    // ট্যাব বদলে ফিরলে কোনো sync/rebuild হতো না বলে নতুন publish-এর
    // সংখ্যা ফোনে আসত না। version নতুন হলেই sync+rebuild হবে
    // (দেখো QuizViewModel.onQBankTabEntered)। ──
    LaunchedEffect(currentTab) {
        // PERF (lazy-init): QBank প্রথমবার ট্যাবে ঢুকলেই mode set হয় —
        // তার আগে ওই VM-এর তালিকা বানানো হয় না।
        if (currentTab == BottomTab.QBANK) {
            if (qbankViewModel.mode != StudyMode.QBANK) qbankViewModel.setMode(StudyMode.QBANK)
            else qbankViewModel.onQBankTabEntered()
        }
        // NAV-FIX: STUDY ট্যাবে শুধু ভিডিও স্ক্রিন (StudyVideoScreen) — Study
        // সাবজেক্ট-তালিকা সেখানে দেখায় না, তাই ট্যাবে ঢুকলে আর setMode(STUDY)
        // চলে না। যেই জায়গায় সত্যিই Study সাবজেক্ট লাগে (deep-link/focus/
        // typing) সেখান থেকে ensureMode(STUDY) ডাকা হয়।
        if (currentTab == BottomTab.QUIZ && quizViewModel.mode != StudyMode.QUIZ) {
            quizViewModel.setMode(StudyMode.QUIZ)
        }
    }

    // ── Private technique background sync — app খোলার সময় একবার (idempotent,
    // বারবার চালালেও সমস্যা নেই — শুধু synced=false থাকা entry-গুলোই পাঠায়)।
    // ব্যর্থ হলে (অফলাইন ইত্যাদি) চুপচাপ থেমে যায়, পরের বার app খুললে বা
    // SyncWorker periodic run-এ আবার চেষ্টা হবে — UI-কে ব্লক করে না। ──
    LaunchedEffect(Unit) {
        val u = session.getCurrentUser()
        val phone = u?.phone
        if (!phone.isNullOrBlank()) {
            scope.launch {
                try {
                    com.hanif.smartstudy.util.PrivateTechniqueSync.syncNow(
                        context  = context,
                        userId   = phone,
                        userName = u.displayName()
                    )
                } catch (e: Exception) {
                    android.util.Log.w("MainScreen", "PrivateTechniqueSync failed: ${e.message}")
                }
            }
        }
    }

    // Admin audience tag পরিবর্তন হলে সব ViewModel reload
    val menuState by menuViewModel.state.collectAsStateWithLifecycle()
    // Class 8 system (2026-12-22): শুধু classLevel="Class 8" হলে (admin হলে
    // Class 8 tag বাছলে) Quiz/QBank ট্যাবে নতুন Class 8 পথ; Job/default-এ
    // আগের CoreScreen হুবহু অপরিবর্তিত।
    val isClass8Mode = (if (menuState.canSwitchClass && menuState.adminViewingTag.isNotBlank())
        menuState.adminViewingTag else session.getCurrentUser()?.classLevel)
        ?.trim().equals("Class 8", ignoreCase = true)
    // Home-এর "Challenge চালু করুন" → সেটিং সেভ হওয়ার পর (state আপডেট হলে) ট্যাব খোলা, নইলে নিচের গার্ড ফিরিয়ে দিত
    var openChallengeWhenEnabled by remember { mutableStateOf(false) }
    LaunchedEffect(openChallengeWhenEnabled, menuState.challengesEnabled) {
        if (openChallengeWhenEnabled && menuState.challengesEnabled) {
            currentTab = BottomTab.CHALLENGE
            openChallengeWhenEnabled = false
        }
    }
    // 🩺 Nursing Admission → QBank-এ Midwife / BSc Nursing / Diploma In Nursing ক্যাটাগরি।
    // Admin হলে "দেখার tag" (adminViewingTag) অনুযায়ী, নইলে ইউজারের নিজের classLevel অনুযায়ী।
    LaunchedEffect(menuState.adminViewingTag, menuState.canSwitchClass) {
        val cl = if (menuState.canSwitchClass && menuState.adminViewingTag.isNotBlank()) menuState.adminViewingTag
                 else session.getCurrentUser()?.classLevel
        com.hanif.smartstudy.util.QBankCategory.applyAudience(cl)
    }
    LaunchedEffect(menuState.adminViewingTag) {
        if (menuState.canSwitchClass) {
            quizViewModel.adminRefreshContent()
            qbankViewModel.adminRefreshContent()
            studyViewModel.adminRefreshContent()
        }
    }

    // Admin question edit হলে সব ViewModel fresh reload করো
    LaunchedEffect(menuState.contentEditVersion) {
        if (menuState.contentEditVersion > 0) {
            quizViewModel.adminRefreshContent()
            qbankViewModel.adminRefreshContent()
            studyViewModel.adminRefreshContent()
        }
    }

    // deepLink থেকে menuPage বের করো (এখন mutable — Home এর grid card থেকেও, বা
    // 🔔 notification tap থেকেও applyDeepLink() এর মাধ্যমে set করা যায়)
    var menuInitialPage by remember { mutableStateOf<String?>(null) }

    fun applyDeepLink(action: DeepLinkAction) {
        when (action.type) {
            DeepLinkAction.Type.QUIZ       -> {
                currentTab = BottomTab.QUIZ
                action.questionId?.let { quizViewModel.navigateToQuestion(it) }
            }
            DeepLinkAction.Type.QBANK      -> {
                currentTab = BottomTab.QBANK
                action.questionId?.let { qbankViewModel.navigateToQuestion(it) }
                action.query?.let { qbankViewModel.openQBankPost(it) }
            }
            DeepLinkAction.Type.STUDY      -> {
                currentTab = BottomTab.STUDY
                studyViewModel.ensureMode(StudyMode.STUDY)
                action.questionId?.let { studyViewModel.navigateToQuestion(it) }
                // ── Study Nav Phase 6: "একসাথে পড়বি?" আমন্ত্রণ → সরাসরি ওই Topic-এ ──
                val dlSubject = action.subject
                val dlTopic   = action.topic
                if (action.questionId == null && !dlSubject.isNullOrBlank() && !dlTopic.isNullOrBlank()) {
                    studyViewModel.openStudyTopicDirect(dlSubject, dlTopic)
                }
            }
            DeepLinkAction.Type.SEARCH     -> { showSearch = true }
            DeepLinkAction.Type.REPORTS    -> {
                val qid = action.questionId
                if (!qid.isNullOrBlank()) {
                    when (action.tab?.lowercase()) {
                        "qbank" -> { currentTab = BottomTab.QBANK; qbankViewModel.navigateToQuestion(qid) }
                        "study" -> { currentTab = BottomTab.STUDY; studyViewModel.ensureMode(StudyMode.STUDY); studyViewModel.navigateToQuestion(qid) }
                        else    -> { currentTab = BottomTab.QUIZ;  quizViewModel.navigateToQuestion(qid) }
                    }
                } else {
                    currentTab = BottomTab.MENU
                }
            }
            DeepLinkAction.Type.TECHNIQUES -> { currentTab = BottomTab.MENU  }
            DeepLinkAction.Type.MENU       -> { currentTab = BottomTab.MENU  }
            DeepLinkAction.Type.CHALLENGE  -> { if (menuState.challengesEnabled) currentTab = BottomTab.CHALLENGE }
            DeepLinkAction.Type.ROUTINE    -> {
                currentTab = BottomTab.MENU
                pendingRoutineItemId = action.routineItemId
            }
            DeepLinkAction.Type.FOCUS      -> {
                currentTab = BottomTab.STUDY
                studyViewModel.ensureMode(StudyMode.STUDY)
                action.subject?.let { studyViewModel.navigateToSubject(it) }
            }
            DeepLinkAction.Type.NONE       -> {}
        }
        // ── Menu ট্যাবের কোন সাব-পেজে যেতে হবে সেটাও এখানেই সেট করা হলো —
        // আগে এটা আলাদা LaunchedEffect(deepLink) এ ছিল যেটা শুধু top-level
        // deepLink prop বদলালেই চলত, in-app notification tap থেকে চললে চলত না ──
        menuInitialPage = when (action.type) {
            DeepLinkAction.Type.REPORTS    -> if (action.questionId.isNullOrBlank()) "admin" else null
            DeepLinkAction.Type.TECHNIQUES -> "admin"
            DeepLinkAction.Type.MENU       -> action.menuPage
            else                            -> null
        }
    }

    LaunchedEffect(deepLink.type) {
        applyDeepLink(deepLink)
    }

    // ── ফোকাস মোড: অ্যাপ খোলার সাথে সাথে (একবারই, cold-open এ) ফোকাস মোড চালু
    // থাকলে warning overlay দেখাও। সম্পূর্ণ hook — মূল লজিক focus প্যাকেজে। ──
    val focusStore = remember { com.hanif.smartstudy.focus.FocusModeStore(context) }
    var focusWarning by remember { mutableStateOf<com.hanif.smartstudy.focus.FocusModeState?>(null) }
    LaunchedEffect(Unit) {
        if (com.hanif.smartstudy.focus.FocusModeConfig.ENABLED) {
            val fs = focusStore.getState()
            if (fs.isEffectivelyActive()) focusWarning = fs
        }
    }

    // Part ৩ — লাইভ ফোকাস স্টেট, Home/চ্যালেঞ্জ ট্যাপ ইন্টারসেপ্ট করার জন্য (Menu আর না, নিচে দেখো)।
    // Study/QBank/Quiz/Wrong Review/Model Test — এদের ক্ষেত্রে কখনোই ব্যবহৃত হয় না।
    val focusState by focusStore.stateFlow.collectAsStateWithLifecycle(
        initialValue = com.hanif.smartstudy.focus.FocusModeState()
    )
    var pendingFocusNudgeTab by remember { mutableStateOf<BottomTab?>(null) }
    // ── Part ৩ (আপডেট): আগে Home/চ্যালেঞ্জ/Menu — তিনটাই ফোকাস মোড চালু থাকলে
    // ইন্টারসেপ্ট হতো, মানে Menu-তে যেতে হলেও বাধ্যতামূলক "ফোকাস মোড বন্ধ করো"
    // চাপতে হতো (FocusNudgeSheet-এ শুধু resume/turn-off অপশন আছে, "চালিয়ে যাও"
    // বলে কিছু নেই)। কিন্তু Menu-তে Settings/Profile/সহায়তার মতো জরুরি জিনিস থাকে,
    // এগুলো distraction না — তাই Menu এখন থেকে সবসময় সরাসরি খোলে। ফোকাস মোডের
    // reminder/notification (FocusReminderReceiver) সম্পূর্ণ আলাদা ব্যাকগ্রাউন্ড
    // পাইপলাইন, এই পরিবর্তনে সেটা অপ্রভাবিত থাকে — পড়ার তাগাদা আগের মতোই আসতে থাকবে। ──
    val focusNudgeTabs = remember { setOf(BottomTab.HOME, BottomTab.CHALLENGE) }

    // ── Speed Plan Task 4: "চ্যালেঞ্জ" ফিচার হোল্ড করা থাকা অবস্থায় যদি
    // currentTab আগে থেকেই CHALLENGE-এ সেট থাকে (যেমন সেটিংস থেকে ঠিক এখনই
    // অফ করা হলো, অথবা deep-link race condition), তাহলে HOME-এ ফিরিয়ে দাও —
    // নাহলে ব্যবহারকারী একটা bottom-tab-এ আটকে যাবে যেটার আইকনই আর দেখা যায় না ──
    LaunchedEffect(menuState.challengesEnabled, currentTab) {
        if (currentTab == BottomTab.CHALLENGE && !menuState.challengesEnabled) {
            currentTab = BottomTab.HOME
        }
    }

    // ── Home-এর "Typing" টাইল বা Menu-এর "Typing Practice" রো থেকে সরাসরি
    // showTyping=true হয়ে যেত — bottom-tab নাজ (nudge) সিস্টেম বাইপাস হয়ে
    // যাচ্ছিল। এখন ফোকাস মোড অন্য কোনো সাবজেক্টে সক্রিয় থাকলে (টাইপিং নিজেই
    // ফোকাস সাবজেক্ট না হলে), একই FocusNudgeSheet/নোটিফিকেশন পাইপলাইন দিয়েই
    // ইন্টারসেপ্ট হবে — বাকি সব জায়গার মতোই সেম আচরণ। ──
    var pendingTypingNudge by remember { mutableStateOf(false) }
    fun openTypingWithFocusCheck() {
        // NAV-FIX: Typing-এর ফোকাস-কার্ডে Study সাবজেক্ট লাগে — এখানেই নিশ্চিত করা হয়
        studyViewModel.ensureMode(StudyMode.STUDY)
        if (focusState.isEffectivelyActive() &&
            focusState.subject != com.hanif.smartstudy.focus.FocusModeConfig.TYPING_FOCUS_SUBJECT) {
            pendingTypingNudge = true
        } else {
            showModeSelect = true
        }
    }

    if (showSearch) {
        LaunchedEffect(Unit) { unlockAchievement("search_used") }
        GlobalSearchScreen(
            onBack = { showSearch = false }
        )
        return
    }
    // ── Study সাবজেক্টের তালিকা — এখন টাইপিং স্ক্রিনের নিজস্ব "🎯 আজ ফোকাস" কার্ডেও লাগে,
    // তাই showFocusModeInfo ব্লকের বদলে এখানে একবারই collect করা হচ্ছে ──
    // NAV-FIX: আগে study VM-এর পুরো state collect হতো — প্রতিটা বদলে MainScreen
    // আবার আঁকা হতো। এখন শুধু সাবজেক্ট-নামের তালিকা শোনা হয় (typing/focus-এ এটাই লাগে)।
    val focusStudySubjectNames by studyViewModel.state
        .map { it.subjects.map { s -> s.name } }
        .collectAsStateWithLifecycle(emptyList())
    if (showModeSelect) {
        com.hanif.smartstudy.ui.typing.TypingModeSelectScreen(
            onBack = { showModeSelect = false },
            onSelectNormal = { showModeSelect = false; showNormalTyping = true },
            onSelectSmart = { showModeSelect = false; showSmartTyping = true },
            onSelectExam = { showModeSelect = false; showExamTyping = true },
            onSelectLegacy = { showModeSelect = false; showTyping = true }
        )
        return
    }
    if (showTyping) {
        TypingPracticeScreen(
            onBack     = { showTyping = false },
            onResult   = { r -> if (r.wpm >= 40) unlockAchievement("typing_40wpm") },
            onOpenRace = {
                // Speed Plan Task 4: "Typing Race" হোল্ড করা থাকলে (ডিফল্ট) রেসে
                // না নিয়ে গিয়ে একটা ছোট বার্তা দেখাও — TypingRaceScreen/
                // TypingRaceRepository/Firebase listener কখনো তৈরিই হবে না
                if (menuState.typingRaceEnabled) {
                    showTyping = false; showTypingRace = true
                } else {
                    android.widget.Toast.makeText(
                        context, "Typing Race এখন বন্ধ আছে — Settings → লাইভ ফিচার থেকে চালু করুন",
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                }
            },
            // ── পর্ব ৩/৫.৩ — পুরনো স্ক্রিনের ভেতরের "⌨️ নতুন Normal Typing স্ক্রিন"
            // বাটনে ট্যাপ করলে এখানে চলে আসবে, নতুন স্বতন্ত্র স্ক্রিনে ──
            onOpenNormalTyping = { showTyping = false; showNormalTyping = true },
            onOpenSmartTyping = { showTyping = false; showSmartTyping = true },
            onOpenExamTyping = { showTyping = false; showExamTyping = true },
            focusStudySubjects = focusStudySubjectNames
        )
        return
    }
    if (showNormalTyping) {
        com.hanif.smartstudy.ui.typing.NormalTypingScreen(
            onBack   = { showNormalTyping = false },
            onResult = { r -> if (r.wpm >= 40) unlockAchievement("typing_40wpm") }
        )
        return
    }
    if (showSmartTyping) {
        com.hanif.smartstudy.ui.typing.SmartTypingScreen(
            onBack   = { showSmartTyping = false },
            onResult = { r -> if (r.wpm >= 40) unlockAchievement("typing_40wpm") }
        )
        return
    }
    if (showExamTyping) {
        com.hanif.smartstudy.ui.typing.ExamTypingScreen(
            onBack   = { showExamTyping = false },
            onResult = { r -> if (r.wpm >= 40) unlockAchievement("typing_40wpm") }
        )
        return
    }
    if (showTypingRace) {
        com.hanif.smartstudy.ui.typing.TypingRaceScreen(onBack = { showTypingRace = false })
        return
    }
    if (showFocusModeInfo) {
        com.hanif.smartstudy.focus.FocusModeInfoScreen(
            subjects = listOf(com.hanif.smartstudy.focus.FocusModeConfig.TYPING_FOCUS_SUBJECT) + focusStudySubjectNames,
            onBack   = { showFocusModeInfo = false }
        )
        return
    }
    if (showAiChat) {
        // Home-এর "AI Chat" টাইল এখন Support Center খোলে
        com.hanif.smartstudy.ui.support.SupportCenterScreen(
            onBack = { showAiChat = false }
        )
        return
    }
    if (showViva) {
        // ── AI Viva Mode এখনো ইনকমপ্লিট — যতক্ষণ না পুরোপুরি রেডি হয়,
        // ততক্ষণ VivaScreen না খুলে "Coming Soon" প্লেসহোল্ডার দেখানো হচ্ছে ──
        VivaComingSoonScreen(onBack = { showViva = false })
        return
    }
    // ── Archive সেকশন সম্পূর্ণ সরানো হলো (ব্যবহারকারীর সিদ্ধান্তে) — আগে এখানে
    // showArchive চেক করে ui/archive/ArchiveHomeScreen খোলা হতো। পুরো ফিচার
    // (ArchiveHomeScreen.kt, ArchiveQuestionListScreen.kt, ArchiveViewModel.kt,
    // ArchiveGasService.kt, ArchiveModels.kt) মুছে ফেলা হয়েছে। ──

    Box(Modifier.fillMaxSize()) {
    Scaffold(
        bottomBar = {
            NavigationBar {
                // মালিকের নির্দেশ (2026-12-14): History nav বদলে Menu nav —
                // History এখন Menu-র ভেতরে। Bottom nav: Home/Quiz/QBank/Study/Menu
                val visibleTabs = listOf(BottomTab.HOME, BottomTab.QUIZ, BottomTab.QBANK, BottomTab.STUDY, BottomTab.MENU)
                visibleTabs.forEach { tab ->
                    NavigationBarItem(
                        selected = currentTab == tab || (tab == BottomTab.MENU && currentTab == BottomTab.HISTORY),
                        onClick  = {
                            if (tab in focusNudgeTabs && focusState.isEffectivelyActive()) {
                                pendingFocusNudgeTab = tab
                            } else {
                                currentTab = tab
                            }
                        },
                        icon     = { Text(tab.icon, fontSize = 22.sp) },
                        label    = {
                            Text(tab.label, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                                fontFamily = NotoSansBengali)
                        }
                    )
                }
            }
        }
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            Column(Modifier.fillMaxSize()) {
                OfflineBanner(visible = !isOnline)
            // PERF: ট্যাব বদলালে আগের ট্যাবের scroll/state হারায় না —
            // ফিরে এলে আগের জায়গা থেকেই শুরু, নতুন করে সাজানোর খরচ কম
            val tabStateHolder = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
            tabStateHolder.SaveableStateProvider(currentTab.name) {
            when (currentTab) {
                BottomTab.HOME  -> HomeScreen(
                    isAdmin        = menuState.isAdmin,
                    canSwitchClass = menuState.canSwitchClass,
                    onSearchClick  = { showSearch = true },
                    onOpenMenu     = { menuInitialPage = null; currentTab = BottomTab.MENU },
                    onOpenMenuPage = { page -> menuInitialPage = page; currentTab = BottomTab.MENU },
                    onOpenQuizTab  = { currentTab = BottomTab.QUIZ },
                    onOpenQBankTab = { currentTab = BottomTab.QBANK },
                    // Home-এর ক্যাটাগরি চিপ: ক্যাটাগরি সেট + QBank নেভিগেশন রুটে রিসেট (ভেতরের কোনো প্রশ্নপত্রে আটকে না থাকে)
                    onOpenQBankCategory = { cat ->
                        com.hanif.smartstudy.util.QBankCategory.selected = cat
                        qbankViewModel.setMode(StudyMode.QBANK)
                        currentTab = BottomTab.QBANK
                    },
                    onOpenStudyTab = { currentTab = BottomTab.STUDY },
                    onOpenTyping   = { openTypingWithFocusCheck() },
                    onOpenMockTest = { isQBank ->
                        if (isQBank) {
                            currentTab = BottomTab.QBANK
                            qbankViewModel.openMockZone(StudyMode.QBANK)
                        } else {
                            currentTab = BottomTab.QUIZ
                            quizViewModel.openMockZone(StudyMode.QUIZ)
                        }
                    },
                    onOpenFocusMode = { studyViewModel.ensureMode(StudyMode.STUDY); showFocusModeInfo = true },
                    onOpenAiChat    = { showAiChat = true },
                    onOpenViva      = { showViva = true },
                    challengesEnabled = menuState.challengesEnabled,
                    buddyEnabled      = menuState.buddyEnabled,
                    onOpenChallenge   = { currentTab = BottomTab.CHALLENGE },
                    onSetChallengesEnabled = { on ->
                        menuViewModel.setChallengesEnabled(on)
                        if (on) openChallengeWhenEnabled = true
                    },
                    onSetBuddyEnabled = { on -> menuViewModel.setBuddyEnabled(on) },
                    onNotificationClick = { notif -> applyDeepLink(notif.toDeepLinkAction()) },
                    onOpenBuddyTab = { menuInitialPage = "studybuddy"; currentTab = BottomTab.MENU },
                    onSetDarkMode  = { on -> menuViewModel.setDarkMode(on) }
                )
                BottomTab.QUIZ  -> if (isClass8Mode)
                    com.hanif.smartstudy.ui.class8.Class8QuizScreen()
                else CoreScreen(
                    mode      = StudyMode.QUIZ,
                    viewModel = quizViewModel,
                    onAchievementUnlocked = onAchievementUnlocked,
                    onStreakUpdated       = onStreakUpdated,
                    onAdminEdit = { sheet, rowKey, fields, preview ->
                        menuViewModel.adminEditQuestion(sheet, rowKey, fields, preview)
                    },
                    onAdminDelete = { sheet, rowKey, preview ->
                        quizViewModel.removeQuestionLocally(rowKey)
                        menuViewModel.adminDeleteQuestion(sheet, rowKey, preview)
                    },
                    onAdminRenameSubject = { sheet, old, new ->
                        menuViewModel.adminRenameSubjectOrTopic(listOf(sheet), old, "", new, renameSubTopic = false)
                    },
                    onAdminDeleteSubject = { sheet, name ->
                        menuViewModel.adminDeleteSubjectOrTopic(listOf(sheet), name, "", deleteSubTopic = false)
                    },
                    onAdminRenameSubTopic = { sheet, subject, old, new ->
                        menuViewModel.adminRenameSubjectOrTopic(listOf(sheet), subject, old, new, renameSubTopic = true)
                    },
                    onAdminDeleteSubTopic = { sheet, subject, name ->
                        menuViewModel.adminDeleteSubjectOrTopic(listOf(sheet), subject, name, deleteSubTopic = true)
                    },
                    onAdminMoveSubTopic = { sheet, subject, old, newSubject, newTopicName ->
                        menuViewModel.adminMoveTopic(sheet, subject, old, newSubject, newTopicName)
                    },
                    onAdminMergeSubject = { sheet, src, tgt ->
                        menuViewModel.adminMergeSubject(sheet, src, tgt)
                    },
                    onAdminMergeSubTopic = { sheet, subject, old, tSubject, tTopic ->
                        menuViewModel.adminMergeSubTopic(sheet, subject, old, tSubject, tTopic)
                    },
                    onAdminMoveQuestions = { sheet, ids, newSubject, newSubTopic ->
                        quizViewModel.removeQuestionsLocally(ids)
                        menuViewModel.adminMoveQuestions(sheet, ids, newSubject, newSubTopic)
                    }
                )
                BottomTab.QBANK -> if (isClass8Mode)
                    com.hanif.smartstudy.ui.class8.Class8QBankScreen()
                else CoreScreen(
                    mode      = StudyMode.QBANK,
                    viewModel = qbankViewModel,
                    onAchievementUnlocked = onAchievementUnlocked,
                    onStreakUpdated       = onStreakUpdated,
                    onAdminEdit = { sheet, rowKey, fields, preview ->
                        menuViewModel.adminEditQuestion(sheet, rowKey, fields, preview)
                    },
                    onAdminDelete = { sheet, rowKey, preview ->
                        qbankViewModel.removeQuestionLocally(rowKey)
                        menuViewModel.adminDeleteQuestion(sheet, rowKey, preview)
                    },
                    onAdminRenameSubject = { sheet, old, new ->
                        menuViewModel.adminRenameSubjectOrTopic(listOf(sheet), old, "", new, renameSubTopic = false)
                    },
                    onAdminDeleteSubject = { sheet, name ->
                        menuViewModel.adminDeleteSubjectOrTopic(listOf(sheet), name, "", deleteSubTopic = false)
                    },
                    onAdminRenameSubTopic = { sheet, subject, old, new ->
                        menuViewModel.adminRenameSubjectOrTopic(listOf(sheet), subject, old, new, renameSubTopic = true)
                    },
                    onAdminDeleteSubTopic = { sheet, subject, name ->
                        menuViewModel.adminDeleteSubjectOrTopic(listOf(sheet), subject, name, deleteSubTopic = true)
                    },
                    onAdminMoveSubTopic = { sheet, subject, old, newSubject, newTopicName ->
                        menuViewModel.adminMoveTopic(sheet, subject, old, newSubject, newTopicName)
                    },
                    onAdminMergeSubject = { sheet, src, tgt ->
                        menuViewModel.adminMergeSubject(sheet, src, tgt)
                    },
                    onAdminMergeSubTopic = { sheet, subject, old, tSubject, tTopic ->
                        menuViewModel.adminMergeSubTopic(sheet, subject, old, tSubject, tTopic)
                    },
                    // QBank-এ Move = Quiz-এ কপি — প্রশ্ন QBank লিস্টে একই জায়গায় থাকে,
                    // তাই এখানে removeQuestionsLocally() ইচ্ছাকৃতভাবে কল করা হয় না
                    onAdminMoveQuestions = { sheet, ids, newSubject, newSubTopic ->
                        menuViewModel.adminMoveQuestions(sheet, ids, newSubject, newSubTopic)
                    },
                    // QBank টপিক ম্যানেজার → "🔀 মার্জ টু": পুরো টপিকের MCQ Quiz-এ কপি, QBank-এ যেমন আছে তেমনই
                    onAdminMergeQBankTopic = { topicId, topicLabel, newSubject, newSubTopic ->
                        menuViewModel.adminMergeQBankTopicToQuiz(topicId, topicLabel, newSubject, newSubTopic)
                    }
                )
                BottomTab.STUDY -> com.hanif.smartstudy.ui.sharevideo.StudyVideoScreen()
                BottomTab.HISTORY -> com.hanif.smartstudy.ui.history.HistoryScreen(
                    quizViewModel  = quizViewModel,
                    onOpenMenuPage = { page -> menuInitialPage = page; currentTab = BottomTab.MENU }
                )
                BottomTab.CHALLENGE -> {
                    // NAV-FIX: Challenge/Battle VM শুধু এই ট্যাবে প্রথম ঢুকলে বানানো হয়
                    val challengeViewModel: ChallengeViewModel = viewModel()
                    val battleViewModel: com.hanif.smartstudy.viewmodel.WeekendBattleViewModel = viewModel()
                    ChallengeZone(vm = challengeViewModel, battleVm = battleViewModel)
                }
                BottomTab.MENU  -> MenuScreen(
                    vm                   = menuViewModel,
                    onLogout             = onLogout,
                    onSearchClick        = { showSearch = true },
                    onTypingClick        = { openTypingWithFocusCheck() },
                    initialPage          = menuInitialPage,
                    quizViewModel        = quizViewModel,
                    highlightRoutineItemId   = pendingRoutineItemId,
                    onRoutineItemHighlighted = { pendingRoutineItemId = null },
                    onOpenStudy = { subject, subTopic ->
                        currentTab = BottomTab.STUDY
                        studyViewModel.ensureMode(StudyMode.STUDY)
                        studyViewModel.navigateToSubject(subject)
                        if (subTopic.isNotBlank()) studyViewModel.navigateToSubTopic(subTopic)
                    },
                    onOpenInstantTest = { subject, subTopic ->
                        currentTab = BottomTab.QUIZ
                        quizViewModel.startInstantTestFor(subject, subTopic)
                    },
                    onOpenWeeklyTest = {
                        currentTab = BottomTab.CHALLENGE
                    },
                    onBackToHome = { menuInitialPage = null; currentTab = BottomTab.HOME }
                )
            }
            } // SaveableStateProvider
            } // Box
        } // Column
    }

    focusWarning?.let { fs ->
        com.hanif.smartstudy.focus.FocusWarningOverlay(
            subject  = fs.subject,
            daysLeft = fs.daysUntilExam(),
            onStart  = {
                if (fs.subject == com.hanif.smartstudy.focus.FocusModeConfig.TYPING_FOCUS_SUBJECT) {
                    showModeSelect = true
                } else {
                    currentTab = BottomTab.STUDY
                    studyViewModel.ensureMode(StudyMode.STUDY)
                    studyViewModel.navigateToSubject(fs.subject)
                }
                focusWarning = null
            },
            onDismiss = { focusWarning = null }
        )
    }

    pendingFocusNudgeTab?.let { targetTab ->
        com.hanif.smartstudy.focus.FocusNudgeSheet(
            subject   = focusState.subject,
            onResume  = {
                if (focusState.subject == com.hanif.smartstudy.focus.FocusModeConfig.TYPING_FOCUS_SUBJECT) {
                    showModeSelect = true
                } else {
                    currentTab = BottomTab.STUDY
                    studyViewModel.ensureMode(StudyMode.STUDY)
                    studyViewModel.navigateToSubject(focusState.subject)
                }
                pendingFocusNudgeTab = null
            },
            onTurnOff = {
                scope.launch { focusStore.deactivate() }
                currentTab = targetTab
                pendingFocusNudgeTab = null
            },
            onDismiss = { pendingFocusNudgeTab = null }
        )
    }

    // ── Home/Menu থেকে Typing Practice খুলতে চাইলে, কিন্তু ফোকাস মোড অন্য
    // সাবজেক্টে সক্রিয় থাকলে — বাকি সব জায়গার মতোই সেম FocusNudgeSheet ──
    if (pendingTypingNudge) {
        com.hanif.smartstudy.focus.FocusNudgeSheet(
            subject   = focusState.subject,
            onResume  = {
                currentTab = BottomTab.STUDY
                studyViewModel.ensureMode(StudyMode.STUDY)
                studyViewModel.navigateToSubject(focusState.subject)
                pendingTypingNudge = false
            },
            onTurnOff = {
                scope.launch { focusStore.deactivate() }
                showModeSelect = true
                pendingTypingNudge = false
            },
            onDismiss = { pendingTypingNudge = false }
        )
    }
    // ── Admin class pill (2026-12-22): Job ছাড়া অন্য class-এ থাকলে সব
    // screen-এর নিচে ছোট pill-এ বর্তমান class দেখায়; চাপলে Menu-তে গিয়ে
    // switch card খোলে। Job-এ থাকলে বা non-admin হলে কিছুই দেখায় না —
    // Job-এর design হুবহু আগের মতো। ──
    if (menuState.canSwitchClass && menuState.adminViewingTag.isNotBlank()) {
        Box(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.BottomEnd) {
            Surface(
                onClick = { menuInitialPage = null; currentTab = BottomTab.MENU },
                modifier = Modifier.padding(bottom = 92.dp, end = 14.dp),
                shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp),
                color = Color(0xFF0F766E),
                shadowElevation = 6.dp
            ) {
                Text(
                    "🔄 ${menuState.adminViewingTag}",
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = NotoSansBengali
                )
            }
        }
    }

    // ── Admin edit/delete toast — MenuScreen-এর নিজস্ব toast overlay শুধু
    // Menu ট্যাব খোলা থাকলেই দেখা যেত। কিন্তু adminEditQuestion সাধারণত
    // Quiz/QBank/Study ট্যাবের প্রশ্ন লিস্ট থেকেই কল হয় (Menu ট্যাব থেকে না) —
    // ফলে state.toast সেট হলেও কোনো ট্যাবেই সেটা দেখানোর মতো composable
    // composed থাকতো না, তাই "কোনো toast/message ই আসে না" মনে হতো (যদিও
    // edit/patch ঠিকই ব্যাকগ্রাউন্ডে হচ্ছিল)। এখন MainScreen-এর top-level Box-এ
    // (যেটা সবসময় composed থাকে, currentTab যাই হোক না কেন) একটা overlay
    // রাখা হলো যাতে যেকোনো ট্যাব থেকে edit করলেও confirmation/error দেখা যায়। ──
    menuState.toast?.let { msg ->
        LaunchedEffect(msg) {
            kotlinx.coroutines.delay(2500)
            menuViewModel.clearToast()
        }
        Box(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.BottomCenter) {
            Surface(
                modifier = Modifier.padding(bottom = 90.dp, start = 20.dp, end = 20.dp),
                shape    = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                color    = MaterialTheme.colorScheme.inverseSurface
            ) {
                Text(
                    msg,
                    modifier   = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    color      = MaterialTheme.colorScheme.inverseOnSurface,
                    fontSize   = 13.sp
                )
            }
        }
    }
    } // Box (focus overlay wrapper)
}

// ═══════════════════════════════════════════════════════════
// AI Viva Mode — ফিচারটা এখনো ইনকমপ্লিট, তাই পুরো VivaScreen না দেখিয়ে
// এই সাধারণ "Coming Soon" প্লেসহোল্ডার দেখানো হচ্ছে (Home কার্ড থেকে ট্যাপ
// করলে সরাসরি এখানেই আসবে)। ফিচার রেডি হলে এই স্ক্রিনটা সরিয়ে আবার
// VivaScreen() কল ফিরিয়ে দিলেই হবে।
// ═══════════════════════════════════════════════════════════
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VivaComingSoonScreen(onBack: () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("🎙️ Viva Mode", fontFamily = NotoSansBengali, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "ফিরে যান")
                    }
                }
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(24.dp),
            contentAlignment = androidx.compose.ui.Alignment.Center
        ) {
            Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
                Text("🚧", fontSize = 48.sp)
                Spacer(Modifier.height(16.dp))
                Text(
                    "Coming Soon",
                    fontFamily = NotoSansBengali,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize   = 20.sp
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "AI Viva Mode এখনো তৈরি হচ্ছে — শীঘ্রই আসছে!",
                    fontFamily = NotoSansBengali,
                    fontSize   = 14.sp,
                    textAlign  = androidx.compose.ui.text.style.TextAlign.Center,
                    color      = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
