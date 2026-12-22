package com.hanif.smartstudy.ui.menu

import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.hanif.smartstudy.ui.menu.sections.AdminPage
import com.hanif.smartstudy.ui.menu.sections.BookmarksPage
import com.hanif.smartstudy.ui.home.*
import com.hanif.smartstudy.data.model.QuestionItem
import com.hanif.smartstudy.ui.theme.*
import com.hanif.smartstudy.util.SessionManager
import com.hanif.smartstudy.viewmodel.HomeViewModel
import com.hanif.smartstudy.viewmodel.MenuViewModel
import com.hanif.smartstudy.viewmodel.QuizViewModel
import kotlinx.coroutines.launch

// ─────────────────────────────────────────────────────────────
//  MenuScreen — Profile / Settings / Stats / Admin
// ─────────────────────────────────────────────────────────────

@Composable
fun MenuScreen(
    vm            : MenuViewModel = viewModel(),
    onLogout      : () -> Unit    = {},
    onSearchClick : () -> Unit    = {},
    onTypingClick : () -> Unit    = {},
    initialPage   : String?       = null,   // "reports" | "techniques" | "stats" | "bookmarks" | "admin"
    quizViewModel : QuizViewModel? = null,
    highlightRoutineItemId   : String? = null,
    onRoutineItemHighlighted : () -> Unit = {},
    onOpenStudy       : (subject: String, subTopic: String) -> Unit = { _, _ -> },
    onOpenInstantTest : (subject: String, subTopic: String) -> Unit = { _, _ -> },
    onOpenWeeklyTest  : () -> Unit = {},
    onBackToHome      : (() -> Unit)? = null   // Home থেকে সরাসরি কোনো সাবপেজ (Saved Question, Statistics ইত্যাদি)
                                                // খোলা হলে, Menu-র মূল লিস্টে না গিয়ে সরাসরি Home এ ফিরে যেতে
) {
    val state   by vm.state.collectAsStateWithLifecycle()
    val darkMode = LocalDarkMode.current
    val theme    = LocalAppTheme.current

    // Sync dark mode toggle with theme composition
    LaunchedEffect(state.isDarkMode) { darkMode.value = state.isDarkMode }
    LaunchedEffect(state.appTheme)   { theme.value    = state.appTheme  }

    // Toast
    state.toast?.let { msg ->
        LaunchedEffect(msg) {
            kotlinx.coroutines.delay(2500)
            vm.clearToast()
        }
    }

    // Sub-screen nav — initialPage থেকে শুরু করো
    val startScreen = remember(initialPage) {
        when (initialPage?.lowercase()) {
            "stats"       -> MenuNav.STATS
            "bookmarks"   -> MenuNav.BOOKMARKS
            "admin"       -> MenuNav.ADMIN
            "leaderboard" -> MenuNav.LEADERBOARD
            "profile"     -> MenuNav.PROFILE
            "studybuddy"  -> MenuNav.STUDY_BUDDY
            "testhistory" -> MenuNav.TEST_HISTORY
            "history"     -> MenuNav.HISTORY
            "routine"     -> MenuNav.ROUTINE
            "wrongreview" -> MenuNav.WRONG_REVIEW
            "settings"    -> MenuNav.SETTINGS
            else          -> MenuNav.MAIN
        }
    }
    var screen by remember { mutableStateOf(startScreen) }

    // initialPage বদলালে navigate করো (notification click এর পরে)
    LaunchedEffect(initialPage) {
        if (initialPage != null) screen = startScreen
    }

    // Sub-screen এ থাকলে back দিলে MAIN এ ফেরত — তবে Home থেকে শর্টকাটে
    // (initialPage দিয়ে) সরাসরি এই সাবপেজে আসা হলে, এখনো সেই একই পেজে থাকা
    // অবস্থায় back চাপলে Menu-র মূল লিস্টে না গিয়ে সরাসরি Home এ ফিরে যাবে।
    androidx.activity.compose.BackHandler(enabled = screen != MenuNav.MAIN) {
        if (initialPage != null && screen == startScreen && onBackToHome != null) {
            onBackToHome()
        } else {
            screen = MenuNav.MAIN
        }
    }

    AnimatedContent(
        targetState = screen,
        transitionSpec = {
            if (targetState.ordinal > initialState.ordinal)
                slideInHorizontally { it } + fadeIn() togetherWith slideOutHorizontally { -it } + fadeOut()
            else
                slideInHorizontally { -it } + fadeIn() togetherWith slideOutHorizontally { it } + fadeOut()
        },
        label = "menuNav"
    ) { nav ->
        when (nav) {
            MenuNav.MAIN        -> MainMenuScreen(state, vm, onLogout, onNavigate = { screen = it },
                                    onSearchClick = onSearchClick, onTypingClick = onTypingClick,
                                    quizViewModel = quizViewModel,
                                    highlightRoutineItemId = highlightRoutineItemId,
                                    onRoutineItemHighlighted = onRoutineItemHighlighted,
                                    onOpenStudy = onOpenStudy, onOpenInstantTest = onOpenInstantTest,
                                    onOpenWeeklyTest = onOpenWeeklyTest)
            MenuNav.PROFILE     -> ProfileScreen(state, vm, onBack = { screen = MenuNav.MAIN }, onOpenTestHistory = { screen = MenuNav.TEST_HISTORY })
            MenuNav.STATS       -> StatsScreen(state, vm, onBack = { screen = MenuNav.MAIN })
            MenuNav.SETTINGS    -> SettingsScreen(state, vm, onBack = { screen = MenuNav.MAIN })
            MenuNav.BOOKMARKS   -> BookmarksPage(state, onBack = { screen = MenuNav.MAIN })
            MenuNav.LEADERBOARD -> LeaderboardScreen(state, onBack = { screen = MenuNav.MAIN })
            MenuNav.ADMIN       -> AdminPage(state, vm, onBack = { screen = MenuNav.MAIN })
            MenuNav.PRIVACY     -> PrivacyPolicyScreen(onBack = { screen = MenuNav.MAIN })
            MenuNav.STUDY_BUDDY -> StudyBuddyScreen(onBack = { screen = MenuNav.MAIN })
            MenuNav.TEST_HISTORY -> TestHistoryScreen(onBack = { screen = MenuNav.PROFILE })
            MenuNav.ROUTINE      -> RoutineFullScreen(
                onBack = { screen = MenuNav.MAIN },
                highlightRoutineItemId   = highlightRoutineItemId,
                onRoutineItemHighlighted = onRoutineItemHighlighted,
                onOpenStudy       = onOpenStudy,
                onOpenInstantTest = onOpenInstantTest,
                onOpenWeeklyTest  = onOpenWeeklyTest
            )
            MenuNav.WRONG_REVIEW -> WrongReviewFullScreen(
                onBack        = { screen = MenuNav.MAIN },
                quizViewModel = quizViewModel
            )
            // History — আগে bottom nav-এ ছিল, এখন Menu-র ভেতরে (2026-12-14)
            MenuNav.HISTORY -> com.hanif.smartstudy.ui.history.HistoryScreen(
                quizViewModel  = quizViewModel,
                onOpenMenuPage = { page -> screen = if (page == "history") MenuNav.HISTORY else MenuNav.MAIN }
            )
        }
    }

    // Toast overlay
    if (state.toast != null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            Surface(
                modifier = Modifier.padding(20.dp),
                shape    = RoundedCornerShape(12.dp),
                color    = MaterialTheme.colorScheme.inverseSurface
            ) {
                Text(
                    state.toast!!,
                    modifier   = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    color      = MaterialTheme.colorScheme.inverseOnSurface,
                    fontFamily = NotoSansBengali,
                    fontSize   = 13.sp
                )
            }
        }
    }
}

enum class MenuNav { MAIN, PROFILE, STATS, SETTINGS, BOOKMARKS, LEADERBOARD, ADMIN, PRIVACY, STUDY_BUDDY, TEST_HISTORY, ROUTINE, WRONG_REVIEW, HISTORY }

// ─────────────────────────────────────────────────────────────
//  Routine / Wrong Review — Home থেকে সরাসরি open হওয়ার জন্য dedicated screen
// ─────────────────────────────────────────────────────────────
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoutineFullScreen(
    onBack: () -> Unit,
    highlightRoutineItemId   : String? = null,
    onRoutineItemHighlighted : () -> Unit = {},
    onOpenStudy       : (subject: String, subTopic: String) -> Unit = { _, _ -> },
    onOpenInstantTest : (subject: String, subTopic: String) -> Unit = { _, _ -> },
    onOpenWeeklyTest  : () -> Unit = {}
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("✅ আজকের রুটিন", fontFamily = NotoSansBengali, fontWeight = FontWeight.Bold) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, null) } }
            )
        }
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp)
        ) {
            val routineVm: com.hanif.smartstudy.viewmodel.RoutineViewModel = viewModel()
            val goal by routineVm.goal.collectAsState()
            val todayRoutine by routineVm.state.collectAsState()
            com.hanif.smartstudy.ui.home.SmartRoutineHeader(
                goal = goal, routine = todayRoutine, onSaveGoal = { routineVm.saveGoal(it) }
            )
            Spacer(Modifier.height(12.dp))
            DailyRoutineCard(
                vm = routineVm,
                highlightRoutineItemId   = highlightRoutineItemId,
                onRoutineItemHighlighted = onRoutineItemHighlighted,
                onOpenStudy       = onOpenStudy,
                onOpenInstantTest = onOpenInstantTest,
                onOpenWeeklyTest  = onOpenWeeklyTest
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WrongReviewFullScreen(onBack: () -> Unit, quizViewModel: QuizViewModel?) {
    val homeViewModel : HomeViewModel = viewModel()
    val homeState by homeViewModel.uiState.collectAsState()
    var wrongItems by remember { mutableStateOf(quizViewModel?.getWrongQuestions() ?: emptyList<Pair<QuestionItem, Int>>()) }
    LaunchedEffect(homeState.isLoading) {
        if (!homeState.isLoading) {
            wrongItems = quizViewModel?.getWrongQuestions() ?: emptyList()
        }
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("❌ ভুল প্রশ্ন Review", fontFamily = NotoSansBengali, fontWeight = FontWeight.Bold) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, null) } }
            )
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp)) {
            if (wrongItems.isEmpty()) {
                Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("🎉", fontSize = 40.sp)
                        Spacer(Modifier.height(8.dp))
                        Text("কোনো ভুল প্রশ্ন নেই", fontSize = 14.sp, fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = NotoSansBengali)
                    }
                }
            } else {
                WrongReviewSection(
                    wrongItems      = wrongItems,
                    onAnswerMcq     = { qId, opt ->
                        val idx = wrongItems.indexOfFirst { it.first.id == qId }
                        if (idx != -1) quizViewModel?.answerMcq(idx, opt)
                    },
                    onAnswerWritten = { qId, text ->
                        val idx = wrongItems.indexOfFirst { it.first.id == qId }
                        if (idx != -1) quizViewModel?.answerWritten(idx, text) ?: 0 else 0
                    },
                    onRemoveCorrect = { qId ->
                        quizViewModel?.removeWrongQId(qId)
                        wrongItems = wrongItems.filter { it.first.id != qId }
                    }
                )
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────
//  Main Menu Screen
// ─────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainMenuScreen(
    state         : com.hanif.smartstudy.viewmodel.MenuUiState,
    vm            : MenuViewModel,
    onLogout      : () -> Unit,
    onNavigate    : (MenuNav) -> Unit,
    onSearchClick : () -> Unit = {},
    onTypingClick : () -> Unit = {},
    quizViewModel : QuizViewModel? = null,
    highlightRoutineItemId   : String? = null,
    onRoutineItemHighlighted : () -> Unit = {},
    onOpenStudy       : (subject: String, subTopic: String) -> Unit = { _, _ -> },
    onOpenInstantTest : (subject: String, subTopic: String) -> Unit = { _, _ -> },
    onOpenWeeklyTest  : () -> Unit = {}
) {
    val context    = LocalContext.current
    val scope      = rememberCoroutineScope()
    val uiScale    = LocalUiScale.current
    val session    = remember { SessionManager(context) }

    // ── Home থেকে সরিয়ে আনা widget গুলোর জন্য — একই HomeViewModel instance shared হয় (default key)
    val homeViewModel : HomeViewModel = viewModel()
    val homeState by homeViewModel.uiState.collectAsState()
    val examCountdown by homeViewModel.examCountdown.collectAsState()
    var wrongItems by remember { mutableStateOf(quizViewModel?.getWrongQuestions() ?: emptyList<Pair<QuestionItem, Int>>()) }
    LaunchedEffect(homeState.isLoading) {
        if (!homeState.isLoading) {
            wrongItems = quizViewModel?.getWrongQuestions() ?: emptyList()
        }
    }

    // reducedUi flag আছে এমন user এর জন্যই শুধু button দেখাবো
    val isReducedUiUser = state.user?.reducedUi == true

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("☰ Menu", fontFamily = NotoSansBengali, fontWeight = FontWeight.ExtraBold) }
            )
        }
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {

            // ── User card ──
            UserProfileCard(state, onClick = { onNavigate(MenuNav.PROFILE) })

            // ── Admin class switch (2026-12-22): profile card-এর ঠিক নিচে,
            // যাতে এক tap-এ যেকোনো class-এ যাওয়া যায়। শুধু admin দেখে;
            // সাধারণ user-এর profile class এতে বদলায় না। ──
            if (state.canSwitchClass) {
                AdminSwitchTagSection(
                    currentTag = state.adminViewingTag,
                    onSwitch   = { vm.adminSwitchAudienceTag(it) }
                )
            }

            Spacer(Modifier.height(4.dp))

            // ── App Size Control — শুধু reducedUi user এর জন্য ──
            if (isReducedUiUser) {
                AppSizeControlCard(
                    uiScale = uiScale.value,
                    onIncrease = {
                        scope.launch {
                            val next = (uiScale.value + 0.05f).coerceAtMost(1.5f)
                            session.setFontScale(next)
                            uiScale.value = next
                        }
                    },
                    onDecrease = {
                        scope.launch {
                            val next = (uiScale.value - 0.05f).coerceAtLeast(0.4f)
                            session.setFontScale(next)
                            uiScale.value = next
                        }
                    },
                    onReset = {
                        scope.launch {
                            session.setFontScale(1.0f)
                            uiScale.value = 1.0f
                        }
                    }
                )
            }

            Spacer(Modifier.height(4.dp))

            // ── Routine ও Wrong Review — এখন dedicated screen, এখানে শুধু quick-access row ──
            MenuGroup("📋 আজকের কার্যক্রম") {
                MenuRow("✅ আজকের রুটিন",   "পড়ার রুটিন দেখো/যোগ করো",  Icons.Default.CalendarMonth) { onNavigate(MenuNav.ROUTINE) }
                val wrongCount = wrongItems.size   // প্রতিবার recomposition-এ ভারী গণনা না করে — state থেকেই (Menu ধীর হওয়ার কারণ)
                MenuRow("❌ ভুল প্রশ্ন Review", "$wrongCount টি ভুল প্রশ্ন", Icons.Default.Cancel, tint = Color(0xFFDC2626)) { onNavigate(MenuNav.WRONG_REVIEW) }
            }

            WeeklyStreakCard(streak = homeState.streakInfo)

            val examExpired = examCountdown.isSet &&
                examCountdown.days   == 0L &&
                examCountdown.hours  == 0L &&
                examCountdown.minutes == 0L &&
                examCountdown.seconds == 0L
            when {
                examCountdown.isSet && !examExpired ->
                    ExamCountdownCard(
                        countdown = examCountdown,
                        onClear   = { homeViewModel.clearExamDate() }
                    )
                !examCountdown.isSet ->
                    SetExamCard(onSet = { d, n ->
                        homeViewModel.setExamDate(d, n)
                        ExamNotificationHelper.scheduleExamEveReminder(context, d, n)
                    })
            }

            Spacer(Modifier.height(4.dp))

            // ── Menu items ──
            MenuGroup("📊 তথ্য") {
                MenuRow("🕘 History",      "টেস্টের ইতিহাস ও সব কার্যক্রম", Icons.Default.History, tint = Color(0xFF4F46E5)) { onNavigate(MenuNav.HISTORY) }
                MenuRow("📈 পরিসংখ্যান",   "সঠিক/ভুল, XP ইতিহাস",  Icons.Default.BarChart)     { onNavigate(MenuNav.STATS) }
                MenuRow("⭐ সংরক্ষিত",      "bookmark করা প্রশ্ন",   Icons.Default.Bookmark)     { onNavigate(MenuNav.BOOKMARKS) }
                MenuRow("🏆 লিডারবোর্ড",   "শীর্ষ শিক্ষার্থীরা",   Icons.Default.Leaderboard)  { onNavigate(MenuNav.LEADERBOARD) }
                // Speed Plan Task 4: হোল্ড করা থাকলে (ডিফল্ট) এই এন্ট্রি-পয়েন্টই
                // দেখানো হয় না — StudyBuddyScreen/BuddyViewModel/Firebase listener
                // কখনো তৈরিই হবে না (Compose viewModel() lazy creation)
                if (state.buddyEnabled) {
                    MenuRow("🤝 Study Buddy",  "একসাথে পড়ো, একে অপরকে তাগাদা দাও", Icons.Default.Diversity1) { onNavigate(MenuNav.STUDY_BUDDY) }
                }
            }

            MenuGroup("⋯ More") {
                MenuRow("🔍 Global Search",   "সব প্রশ্ন একসাথে খুঁজুন", Icons.Default.Search)    { onSearchClick() }
                MenuRow("⌨️ Typing Practice", "টাইপিং স্পিড বাড়ান",     Icons.Default.Keyboard)  { onTypingClick() }
            }

            MenuGroup("⚙️ সেটিংস") {
                MenuRow("⚙️ সেটিংস",   "ডার্ক মোড, রিমাইন্ডার, সাউন্ড, অফলাইন",   Icons.Default.Settings)  { onNavigate(MenuNav.SETTINGS) }
            }

            if (state.isAdmin) {
                MenuGroup("🔑 অ্যাডমিন") {
                    MenuRow("🛡 Admin Panel", "ইউজার ম্যানেজমেন্ট", Icons.Default.AdminPanelSettings) { onNavigate(MenuNav.ADMIN) }
                }
            }
            com.hanif.smartstudy.focus.FocusModePanel()

            MenuGroup("❓ অন্যান্য") {
                MenuRow("🔒 গোপনীয়তা নীতি", "Privacy Policy", Icons.Default.Security) { onNavigate(MenuNav.PRIVACY) }
                MenuRow("🗑 ডেটা রিসেট",   "সব progress মুছে দাও",  Icons.Default.DeleteForever, tint = Red500) {
                    vm.resetData()
                }
                MenuRow("🚪 লগআউট",        "অ্যাকাউন্ট থেকে বের হও", Icons.AutoMirrored.Filled.ExitToApp, tint = Red500) {
                    vm.logout(); onLogout()
                }
            }

            Spacer(Modifier.height(20.dp))
        }
    }
}

// ── User profile card ─────────────────────────────────────────

@Composable
fun UserProfileCard(
    state   : com.hanif.smartstudy.viewmodel.MenuUiState,
    onClick : () -> Unit
) {
    val user = state.user
    Card(
        onClick   = onClick,
        shape     = RoundedCornerShape(20.dp),
        colors    = CardDefaults.cardColors(containerColor = Color.Transparent),
        modifier  = Modifier.fillMaxWidth()
    ) {
        Row(
            Modifier.background(
                androidx.compose.ui.graphics.Brush.linearGradient(
                    listOf(Color(0xFF4F46E5), Color(0xFF0891B2))
                )
            ).padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Avatar
            Box(
                Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(0.2f)),
                contentAlignment = Alignment.Center
            ) {
                if (!user?.picture.isNullOrBlank()) {
                    AsyncImage(
                        model  = user!!.picture,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Text(
                        (user?.name?.firstOrNull()?.toString() ?: "?").uppercase(),
                        fontSize   = 24.sp,
                        fontWeight = FontWeight.Bold,
                        color      = Color.White
                    )
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    user?.displayName() ?: "ব্যবহারকারী",
                    fontSize   = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color      = Color.White,
                    fontFamily = NotoSansBengali
                )
                Text(
                    user?.phone ?: "",
                    fontSize   = 12.sp,
                    color      = Color.White.copy(0.75f),
                    fontFamily = NotoSansBengali
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "XP: ${user?.xp ?: 0}  •  ${user?.userType ?: "Student"}",
                    fontSize   = 11.sp,
                    color      = Color.White.copy(0.65f),
                    fontFamily = NotoSansBengali
                )
            }
            Icon(
                Icons.Default.Edit, null,
                tint = Color.White.copy(0.7f),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

// ── App Size Control Card — only for reducedUi users ─────────

@Composable
fun AppSizeControlCard(
    uiScale    : Float,
    onIncrease : () -> Unit,
    onDecrease : () -> Unit,
    onReset    : () -> Unit
) {
    val percent = (uiScale * 100).toInt()

    Card(
        shape  = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {

            // Title row
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.TextFields,
                    contentDescription = null,
                    tint     = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    "🔤 App সাইজ",
                    fontSize   = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = NotoSansBengali,
                    color      = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.weight(1f))
                // Current % দেখাও
                Text(
                    "$percent%",
                    fontSize   = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color      = MaterialTheme.colorScheme.primary,
                    fontFamily = NotoSansBengali
                )
            }

            Spacer(Modifier.height(12.dp))

            // − / Reset / + buttons
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment     = Alignment.CenterVertically
            ) {
                // − ছোট করো
                FilledIconButton(
                    onClick = onDecrease,
                    enabled = uiScale > 0.4f,
                    colors  = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primary
                    ),
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.Default.Remove, contentDescription = "ছোট", tint = MaterialTheme.colorScheme.onPrimary)
                }

                // Reset — normal size
                OutlinedButton(
                    onClick  = onReset,
                    modifier = Modifier.weight(1f),
                    shape    = RoundedCornerShape(10.dp)
                ) {
                    Text(
                        "Normal",
                        fontFamily = NotoSansBengali,
                        fontSize   = 12.sp
                    )
                }

                // + বড় করো
                FilledIconButton(
                    onClick = onIncrease,
                    enabled = uiScale < 1.5f,
                    colors  = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primary
                    ),
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = "বড়", tint = MaterialTheme.colorScheme.onPrimary)
                }
            }

            Spacer(Modifier.height(6.dp))
            Text(
                "− চাপলে ছোট, + চাপলে বড়, Normal চাপলে default",
                fontSize   = 10.sp,
                color      = MaterialTheme.colorScheme.onSurface.copy(0.45f),
                fontFamily = NotoSansBengali
            )
        }
    }
}

// ── Menu group + row ──────────────────────────────────────────

@Composable
fun MenuGroup(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column {
        Text(
            title,
            fontSize   = 12.sp,
            fontWeight = FontWeight.Bold,
            color      = MaterialTheme.colorScheme.onSurface.copy(0.5f),
            fontFamily = NotoSansBengali,
            modifier   = Modifier.padding(start = 4.dp, bottom = 4.dp)
        )
        Card(
            shape  = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(content = content)
        }
    }
}

@Composable
fun MenuRow(
    title    : String,
    subtitle : String,
    icon     : ImageVector,
    tint     : Color = MaterialTheme.colorScheme.primary,
    onClick  : () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(36.dp)
                .background(tint.copy(0.1f), RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title,    fontSize = 14.sp, fontWeight = FontWeight.Medium, fontFamily = NotoSansBengali, color = MaterialTheme.colorScheme.onSurface)
            Text(subtitle, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(0.5f), fontFamily = NotoSansBengali)
        }
        Icon(Icons.Default.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurface.copy(0.3f), modifier = Modifier.size(18.dp))
    }
    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outline.copy(0.15f))
}

// ─────────────────────────────────────────────────────────────
//  Admin Audience Switch Section
// ─────────────────────────────────────────────────────────────

private val AUDIENCE_TAGS = listOf(
    "" to "👔 Job",
    "Nursing Admission" to "🩺 Nursing",
    "Masters 2" to "🎓 Masters 2nd",
    "Masters 1" to "🎓 Masters 1st",
    "Honours 4" to "🎓 Honours 4th",
    "Honours 3" to "🎓 Honours 3rd",
    "Honours 2" to "🎓 Honours 2nd",
    "Honours 1" to "🎓 Honours 1st",
    "Class 12"  to "📚 Class 12",
    "Class 11"  to "📚 Class 11",
    "Class 10"  to "📚 Class 10",
    "Class 9"   to "📚 Class 9",
    "Class 8"   to "📚 Class 8",
    "Class 7"   to "📚 Class 7",
    "Class 6"   to "📚 Class 6",
    "Class 5"   to "📚 Class 5",
    "Class 4"   to "📚 Class 4",
    "Class 3"   to "📚 Class 3",
    "Class 2"   to "📚 Class 2",
    "Class 1"   to "📚 Class 1"
)

@Composable
fun AdminSwitchTagSection(currentTag: String, onSwitch: (String) -> Unit) {
    // Admin class switch (2026-12-22): সব class একসাথে grid-এ, বর্তমানটা
    // gradient header-এ বড় করে। Job ও Class 8 সবার আগে (সবচেয়ে বেশি ব্যবহৃত)।
    val ordered = listOf(AUDIENCE_TAGS[0]) +
        AUDIENCE_TAGS.filter { it.first == "Class 8" } +
        AUDIENCE_TAGS.filter { it.first.isNotBlank() && it.first != "Class 8" }
    val currentLabel = AUDIENCE_TAGS.find { it.first == currentTag }?.second
        ?: currentTag.ifBlank { "👔 Job Seeker" }
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(
                        androidx.compose.ui.graphics.Brush.linearGradient(
                            listOf(Color(0xFF0F766E), Color(0xFF0891B2))
                        )
                    )
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier.size(40.dp).clip(CircleShape)
                        .background(Color.White.copy(0.2f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.SwapHoriz, null, tint = Color.White,
                        modifier = Modifier.size(22.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Class Switch (Admin)", fontSize = 14.sp, color = Color.White,
                        fontWeight = FontWeight.Bold, fontFamily = NotoSansBengali)
                    Text("এক tap-এ যেকোনো class-এ যান", fontSize = 11.sp,
                        color = Color.White.copy(0.8f), fontFamily = NotoSansBengali)
                }
                Surface(shape = RoundedCornerShape(14.dp), color = Color.White) {
                    Text(currentLabel, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF0F766E), fontFamily = NotoSansBengali,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp))
                }
            }
            Column(
                Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ordered.chunked(3).forEach { rowTags ->
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowTags.forEach { (tag, label) ->
                            val isActive = tag == currentTag
                            Surface(
                                onClick = { if (!isActive) onSwitch(tag) },
                                shape = RoundedCornerShape(14.dp),
                                color = if (isActive) Color(0xFF0F766E)
                                        else MaterialTheme.colorScheme.surfaceVariant,
                                border = if (isActive) null else
                                    androidx.compose.foundation.BorderStroke(
                                        1.dp, MaterialTheme.colorScheme.outline.copy(0.25f)),
                                modifier = Modifier.weight(1f).height(44.dp)
                            ) {
                                Row(
                                    Modifier.fillMaxSize().padding(horizontal = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    if (isActive) {
                                        Icon(Icons.Default.Check, null, tint = Color.White,
                                            modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(3.dp))
                                    }
                                    Text(label, fontSize = 11.sp, maxLines = 1,
                                        fontFamily = NotoSansBengali,
                                        fontWeight = if (isActive) FontWeight.ExtraBold
                                                     else FontWeight.SemiBold,
                                        color = if (isActive) Color.White
                                                else MaterialTheme.colorScheme.onSurface.copy(0.75f))
                                }
                            }
                        }
                        repeat(3 - rowTags.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
                Text(
                    if (currentTag.isBlank())
                        "এখন Job-এ আছেন — সবকিছু আগের মতোই।"
                    else
                        "এখন $currentLabel দেখছেন। Job-এ ফিরতে উপরের Job Seeker চাপুন।",
                    fontSize = 11.sp, fontFamily = NotoSansBengali,
                    color = MaterialTheme.colorScheme.onSurface.copy(0.55f)
                )
            }
        }
    }
}
