package com.hanif.smartstudy.ui.home

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material3.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.graphics.vector.ImageVector
import com.hanif.smartstudy.ui.menu.StudyBuddyQuickButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.Lifecycle
import coil.compose.AsyncImage
import com.hanif.smartstudy.data.model.*
import com.hanif.smartstudy.ui.shared.*
import com.hanif.smartstudy.ui.theme.LocalDarkMode
import com.hanif.smartstudy.ui.theme.NotoSansBengali
import com.hanif.smartstudy.viewmodel.HomeUiState
import com.hanif.smartstudy.viewmodel.HomeViewModel
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.hanif.smartstudy.receiver.ReminderReceiver
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import android.widget.Toast
import kotlinx.coroutines.delay

private val PrimaryIndigo = Color(0xFF4F46E5)
private val DeepIndigo    = Color(0xFF1E1B4B)
private val Amber         = Color(0xFFF59E0B)
private val GreenMint     = Color(0xFF10B981)

// ═══════════════════════════════════════════════════════════
// Exam Eve Notification — পরীক্ষার আগের রাত ১০টায় রিমাইন্ডার
// ═══════════════════════════════════════════════════════════
object ExamNotificationHelper {

    private const val EXAM_NOTIF_REQ = 2025

    fun scheduleExamEveReminder(ctx: Context, dateStr: String, examName: String) {
        try {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
            val examDate = sdf.parse(dateStr) ?: return

            val cal = Calendar.getInstance().apply {
                time = examDate
                add(Calendar.DAY_OF_YEAR, -1)   // আগের দিন
                set(Calendar.HOUR_OF_DAY, 22)    // রাত ১০টা
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
            }

            if (cal.timeInMillis <= System.currentTimeMillis()) return

            val intent = Intent(ctx, ReminderReceiver::class.java).apply {
                putExtra(ReminderReceiver.EXTRA_TYPE, ReminderReceiver.TYPE_EXAM_EVE)
                putExtra("title", "📅 আগামীকাল পরীক্ষা!")
                putExtra("body", "\"$examName\" কাল। শেষবারের মতো রিভিশন করে নাও!")
                putExtra("notif_id", EXAM_NOTIF_REQ)
            }
            val pi = PendingIntent.getBroadcast(
                ctx, EXAM_NOTIF_REQ, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cal.timeInMillis, pi)
            } else {
                am.setExact(AlarmManager.RTC_WAKEUP, cal.timeInMillis, pi)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun cancelExamEveReminder(ctx: Context) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = PendingIntent.getBroadcast(
            ctx, EXAM_NOTIF_REQ,
            Intent(ctx, ReminderReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        am.cancel(pi)
    }
}

@Composable
fun HomeScreen(
    viewModel      : HomeViewModel = viewModel(),
    isAdmin        : Boolean = false,
    canSwitchClass : Boolean = false,
    onSearchClick  : () -> Unit = {},
    onOpenMenu     : () -> Unit = {},                    // Menu ট্যাব
    onOpenMenuPage : (String) -> Unit = {},               // Menu ট্যাব + নির্দিষ্ট sub-page
    onOpenQuizTab  : () -> Unit = {},
    onOpenQBankTab : () -> Unit = {},
    onOpenQBankCategory : (String) -> Unit = {},   // Home-এর ক্যাটাগরি চিপ → QBank ট্যাব + সেই ক্যাটাগরি
    onOpenStudyTab : () -> Unit = {},
    onOpenTyping   : () -> Unit = {},
    onOpenMockTest : (Boolean) -> Unit = {},   // true = QBank মোডে Mock Test, false = Quiz মোডে Mock Test
    onOpenFocusMode: () -> Unit = {},
    onOpenAiChat   : () -> Unit = {},           // "Support"/Help → AI ডাউট সলভার চ্যাট স্ক্রিন
    onOpenViva     : () -> Unit = {},           // Viva Mode → ভয়েস মৌখিক পরীক্ষা স্ক্রিন
    challengesEnabled : Boolean = false,       // Settings-এর "লাইভ ফিচার" টগল (ডিফল্ট বন্ধ)
    buddyEnabled      : Boolean = false,
    onOpenChallenge   : () -> Unit = {},       // Challenge ট্যাব খোলা
    onSetChallengesEnabled : (Boolean) -> Unit = {},
    onSetBuddyEnabled      : (Boolean) -> Unit = {},
    onNotificationClick: (com.hanif.smartstudy.data.model.AppNotification) -> Unit = {},
    onOpenBuddyTab : () -> Unit = {},           // নিচের Buddy ট্যাব
    onSetDarkMode  : (Boolean) -> Unit = {}     // ⋮ মেনুর Dark Mode টগল (সেশনে সেভ করতে)
) {
    val state by viewModel.uiState.collectAsState()
    var showNotifSheet by remember { mutableStateOf(false) }
    var showMockTestPicker by remember { mutableStateOf(false) }
    // বন্ধ থাকা ফিচারে ট্যাপ করলে "চালু করবেন?" ডায়ালগ: "challenge" | "buddy" | null
    var askEnable by remember { mutableStateOf<String?>(null) }
    var showAbout by remember { mutableStateOf(false) }
    var showTools by remember { mutableStateOf(false) }
    var showHelp  by remember { mutableStateOf(false) }
    val darkMode = LocalDarkMode.current
    val ctx = LocalContext.current
    val versionName = remember {
        try { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "" } catch (e: Exception) { "" }
    }

    val lifecycle = androidx.compose.ui.platform.LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refresh()
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    val openRecent = {
        val r = state.recentActivity.firstOrNull()
        if (r == null) onOpenQBankTab() else when {
            r.isModelTest     -> onOpenMenuPage("testhistory")
            r.mode == "QBANK" -> onOpenQBankTab()
            r.mode == "QUIZ"  -> onOpenQuizTab()
            r.mode == "STUDY" -> onOpenStudyTab()
            r.mode == "VIVA"  -> onOpenViva()
            else              -> onOpenMenuPage("testhistory")
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFFE6F7F4), MaterialTheme.colorScheme.background)))
    ) {
        HomeStudentCard(
            state          = state,
            isAdmin        = isAdmin,
            canSwitchClass = canSwitchClass,
            onBellClick    = { showNotifSheet = true; viewModel.loadNotifications() },
            onOpenSettings = { onOpenMenuPage("settings") },
            onOpenMenu     = onOpenMenu,
            onOpenStudy    = onOpenStudyTab,
            onOpenStats    = { onOpenMenuPage("stats") },
            onOpenAdmin    = { onOpenMenuPage("admin") },
            onToggleDark   = {
                val on = !darkMode.value
                darkMode.value = on
                onSetDarkMode(on)
            },
            onHelp         = { showHelp = true },
            onAbout        = { showAbout = true },
            onForceResync  = { viewModel.forceFullResync() },
            onSearchClick  = onSearchClick
        )

        // ── Force-resync ফিডব্যাক ব্যানার — ৩ সেকেন্ড পর অথবা ট্যাপে বন্ধ হয়ে যায় ──
        state.forceResyncMsg?.let { msg ->
            LaunchedEffect(msg) {
                kotlinx.coroutines.delay(3000)
                viewModel.clearForceResyncMsg()
            }
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { viewModel.clearForceResyncMsg() },
                color = if (msg.startsWith("✅")) Color(0xFF059669).copy(alpha = 0.12f) else Color(0xFFEF4444).copy(alpha = 0.12f)
            ) {
                Text(
                    msg, fontSize = 12.sp, fontFamily = NotoSansBengali, fontWeight = FontWeight.SemiBold,
                    color = if (msg.startsWith("✅")) Color(0xFF059669) else Color(0xFFEF4444),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
        }

        // ── NAV-FIX: আগে eager Column(verticalScroll) — পুরো হোম একসাথে আঁকা হতো।
        // এখন LazyColumn — শুধু দেখা যাওয়া সেকশনই আঁকে; হেডার (HomeStudentCard)
        // আগের মতোই ওপরে স্থির থাকে, নতুন প্রশ্নপত্র/দুর্বল টপিক ফেরত আসেনি ──
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // ── অনুমোদিত ডেমো (2026-12-15): সার্চ বার হেডার কার্ডের ভেতরে,
            // নিচে ৯টি গভীর রঙের টাইল, "যেখানে থেমেছিলেন" কার্ড, বিষয় তালিকা।
            // কোনো লোডিং/স্পিনার/স্কেলেটন নেই — ডেটা না এলেও লেআউট সঙ্গে সঙ্গে দেখায়।
            state.error?.let { item { ErrorBanner(it) } }
            item { Spacer(Modifier.height(2.dp)) }

            item {
                HomeTilesGrid(
                    state        = state,
                    onQuiz       = onOpenQuizTab,
                    onQBank      = onOpenQBankTab,
                    onStudy      = onOpenStudyTab,
                    onModelTest  = { onOpenMockTest(true) },
                    onTyping     = onOpenTyping,
                    onViva       = onOpenViva,
                    onWrong      = { onOpenMenuPage("wrongreview") },
                    onSaved      = { onOpenMenuPage("bookmarks") },
                    onHistory    = { onOpenMenuPage("testhistory") }
                )
            }
            item {
                HomeContinueCard(state = state, onContinue = openRecent)
            }
            item {
                HomeSubjectsList(onOpenQuiz = onOpenQuizTab)
            }

            item { AdBannerPlaceholder() }

            item { Spacer(Modifier.height(8.dp)) }
        }
    }

    if (showTools) {
        val toolEntries = buildList {
            add(HdQuickEntry("Mock Test", Icons.Default.Description, Color(0xFFFBBF24), Color(0xFFF59E0B)) { showMockTestPicker = true })
            add(HdQuickEntry("Viva", Icons.Default.Mic, Color(0xFFA78BFA), Color(0xFF7C3AED), onOpenViva))
            add(HdQuickEntry("Typing", Icons.Default.Keyboard, Color(0xFF4ADE80), Color(0xFF16A34A), onOpenTyping))
            add(HdQuickEntry("Wrong Review", Icons.Default.Cancel, Color(0xFFFCA5A5), Color(0xFFDC2626)) { onOpenMenuPage("wrongreview") })
            add(HdQuickEntry("Focus", Icons.Default.CenterFocusStrong, Color(0xFF2DD4BF), Color(0xFF0D9488), onOpenFocusMode))
            add(HdQuickEntry("Search", Icons.Default.Search, Color(0xFF93C5FD), Color(0xFF3B82F6), onSearchClick))
            add(HdQuickEntry("Saved", Icons.Default.Bookmark, Color(0xFFFDE047), Color(0xFFCA8A04)) { onOpenMenuPage("bookmarks") })
            add(HdQuickEntry("Stats", Icons.Default.BarChart, Color(0xFFC4B5FD), Color(0xFF7C3AED)) { onOpenMenuPage("stats") })
            add(HdQuickEntry("Buddy", Icons.Default.Groups, Color(0xFF5EEAD4), Color(0xFF0D9488), onOpenBuddyTab))
            add(HdQuickEntry("Challenge", Icons.Default.EmojiEvents, Color(0xFFFCD34D), Color(0xFFD97706)) {
                if (challengesEnabled) onOpenChallenge() else askEnable = "challenge"
            })
            if (isAdmin) add(HdQuickEntry("Admin", Icons.Default.AdminPanelSettings, Color(0xFFC4B5FD), Color(0xFF7C3AED)) { onOpenMenuPage("admin") })
        }
        HomeToolsSheet(entries = toolEntries, onDismiss = { showTools = false })
    }

    if (showNotifSheet) {
        NotificationsSheet(
            notifications = state.notifications,
            isLoading     = state.isLoadingNotifs,
            onDismiss     = { showNotifSheet = false },
            onItemClick   = { notif ->
                viewModel.markNotificationRead(notif.key)
                showNotifSheet = false
                onNotificationClick(notif)
            },
            onMarkAllRead = { viewModel.markAllNotificationsRead() }
        )
    }

    // বন্ধ থাকা ফিচারে ট্যাপ → "চালু করবেন?" (চালু করলে সাথে সাথে খুলে যায়)
    askEnable?.let { which ->
        val isChallenge = which == "challenge"
        AlertDialog(
            onDismissRequest = { askEnable = null },
            title = { Text(if (isChallenge) "Challenge" else "Study Buddy",
                fontFamily = NotoSansBengali, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp) },
            text = { Text("এই ফিচারটা এখন বন্ধ আছে। চালু করবেন? (Settings → লাইভ ফিচার থেকে যেকোনো সময় বন্ধ করা যায়)",
                fontFamily = NotoSansBengali, fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant) },
            confirmButton = {
                TextButton(onClick = {
                    askEnable = null
                    if (isChallenge) onSetChallengesEnabled(true)
                    else { onSetBuddyEnabled(true); onOpenBuddyTab() }
                }) { Text("চালু করুন", fontFamily = NotoSansBengali) }
            },
            dismissButton = { TextButton(onClick = { askEnable = null }) { Text("এখন না", fontFamily = NotoSansBengali) } }
        )
    }

    if (showMockTestPicker) {
        MockTestModePickerDialog(
            onPick = { isQBank ->
                showMockTestPicker = false
                onOpenMockTest(isQBank)
            },
            onDismiss = { showMockTestPicker = false }
        )
    }

    if (showAbout) {
        AlertDialog(
            onDismissRequest = { showAbout = false },
            title = { Text("SmartStudyBD", fontFamily = NotoSansBengali, fontWeight = FontWeight.ExtraBold) },
            text = {
                Text(
                    "পড়াশোনা, কুইজ, প্রশ্নব্যাংক, মডেল টেস্ট আর ভাইভা — সব এক অ্যাপে।" +
                        (if (versionName.isNotBlank()) "\n\nভার্সন: $versionName" else ""),
                    fontFamily = NotoSansBengali, fontSize = 13.sp
                )
            },
            confirmButton = { TextButton(onClick = { showAbout = false }) { Text("ঠিক আছে", fontFamily = NotoSansBengali) } }
        )
    }

    if (showHelp) {
        AlertDialog(
            onDismissRequest = { showHelp = false },
            title = { Text("সাহায্য", fontFamily = NotoSansBengali, fontWeight = FontWeight.ExtraBold) },
            text = {
                Text("কোনো সমস্যা বা প্রশ্ন থাকলে AI সাপোর্টে জিজ্ঞেস করতে পারো।",
                    fontFamily = NotoSansBengali, fontSize = 13.sp)
            },
            confirmButton = {
                TextButton(onClick = { showHelp = false; onOpenAiChat() }) {
                    Text("AI সাপোর্ট খুলুন", fontFamily = NotoSansBengali)
                }
            },
            dismissButton = { TextButton(onClick = { showHelp = false }) { Text("বন্ধ", fontFamily = NotoSansBengali) } }
        )
    }
}

// ═══════════════════════════════════════════════════════════
// স্ক্রিনশট অনুযায়ী নতুন Home — সব সংখ্যা আসল state থেকে
// ═══════════════════════════════════════════════════════════
private fun bnNum(n: Int): String = n.toString().map { c ->
    if (c.isDigit()) "০১২৩৪৫৬৭৮৯"[c.digitToInt()] else c
}.joinToString("")

@Composable
private fun ShotAvatar(picture: String?, name: String, size: androidx.compose.ui.unit.Dp, ring: Color) {
    Box(
        Modifier.size(size).clip(CircleShape)
            .background(ring.copy(alpha = 0.15f))
            .border(2.dp, ring, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (!picture.isNullOrEmpty()) {
            AsyncImage(model = picture, contentDescription = null,
                modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            Text(name.take(1).ifBlank { "?" }, fontWeight = FontWeight.ExtraBold,
                color = ring, fontFamily = NotoSansBengali)
        }
    }
}

@Composable
private fun HomeStudentCard(
    state: HomeUiState,
    isAdmin: Boolean,
    canSwitchClass: Boolean = false,
    onBellClick: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenMenu: () -> Unit,
    onOpenStudy: () -> Unit,
    onOpenStats: () -> Unit,
    onOpenAdmin: () -> Unit = {},
    onToggleDark: () -> Unit,
    onHelp: () -> Unit,
    onAbout: () -> Unit,
    onForceResync: () -> Unit,
    onSearchClick: () -> Unit = {}
) {
    var menuOpen by remember { mutableStateOf(false) }
    val name = state.user?.displayName() ?: "বন্ধু"
    val ov = state.overview
    val target = ov.quizDailyTarget.coerceAtLeast(1)
    val done = ov.todayQuizAnswered.coerceAtLeast(0)
    val pct = ((done * 100) / target).coerceIn(0, 100)
    val remaining = (target - done).coerceAtLeast(0)
    Box(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)
            .clip(RoundedCornerShape(26.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF083F36), Color(0xFF0B6650), Color(0xFF0F8268))))
            .padding(16.dp)
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(60.dp)) {
                    ShotAvatar(state.user?.picture, name, 58.dp, Color.White)
                    Box(
                        Modifier.align(Alignment.BottomEnd).size(15.dp).clip(CircleShape)
                            .background(Color.White).padding(2.dp).clip(CircleShape)
                            .background(if (state.isOffline) Color(0xFF94A3B8) else Color(0xFF22C55E))
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        "আসসালামু আলাইকুম", fontSize = 12.sp, fontWeight = FontWeight.Medium,
                        color = Color.White.copy(alpha = 0.85f), fontFamily = NotoSansBengali
                    )
                    Text(
                        name, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold,
                        color = Color.White, fontFamily = NotoSansBengali,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(6.dp))
                    Surface(
                        shape = RoundedCornerShape(999.dp), color = Color.White.copy(alpha = 0.18f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.30f))
                    ) {
                        Row(
                            Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Default.LocalFireDepartment, contentDescription = null,
                                tint = Color(0xFFFFB020), modifier = Modifier.size(14.dp))
                            Text("${bnNum(state.streakInfo.streakDays)} দিনের streak", fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold, color = Color.White, fontFamily = NotoSansBengali)
                        }
                    }
                }
                if (isAdmin) {
                    IconButton(onClick = onForceResync, enabled = !state.isRefreshingAll) {
                        Icon(Icons.Default.Refresh, contentDescription = "Force Full Resync",
                            tint = if (state.isRefreshingAll) Color.White.copy(alpha = 0.45f) else Color.White)
                    }
                }
                BadgedBox(badge = {
                    if (state.unreadNotifCount > 0) Badge(containerColor = Color(0xFFEF4444)) {
                        Text(if (state.unreadNotifCount > 9) "9+" else "${state.unreadNotifCount}", fontSize = 9.sp, color = Color.White)
                    }
                }) {
                    IconButton(onClick = onBellClick) {
                        Icon(
                            if (state.unreadNotifCount > 0) Icons.Default.Notifications else Icons.Default.NotificationsNone,
                            contentDescription = "নোটিফিকেশন", tint = Color.White
                        )
                    }
                }
                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(Icons.Default.Menu, contentDescription = "মেনু", tint = Color.White)
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text("Settings", fontFamily = NotoSansBengali) },
                            leadingIcon = { Icon(Icons.Default.Settings, contentDescription = null) },
                            onClick = { menuOpen = false; onOpenSettings() }
                        )
                        // 2026-12-22: আগে এই item কোনো condition ছাড়াই সবার
                        // জন্য দেখাত (মালিকের account admin হিসেবে ধরা পড়ত না
                        // বলে)। এখন শুধু class-switch অনুমতিপ্রাপ্তরাই দেখবে;
                        // admin action-এর guard isAdmin-ই থাকছে।
                        if (canSwitchClass) {
                            DropdownMenuItem(
                                text = { Text("Admin সেটিং", fontFamily = NotoSansBengali) },
                                leadingIcon = { Icon(Icons.Default.AdminPanelSettings, contentDescription = null) },
                                onClick = { menuOpen = false; onOpenAdmin() }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Profile / Menu", fontFamily = NotoSansBengali) },
                            leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
                            onClick = { menuOpen = false; onOpenMenu() }
                        )
                        DropdownMenuItem(
                            text = { Text("Study", fontFamily = NotoSansBengali) },
                            leadingIcon = { Icon(Icons.Default.School, contentDescription = null) },
                            onClick = { menuOpen = false; onOpenStudy() }
                        )
                        DropdownMenuItem(
                            text = { Text("Statistics", fontFamily = NotoSansBengali) },
                            leadingIcon = { Icon(Icons.Default.BarChart, contentDescription = null) },
                            onClick = { menuOpen = false; onOpenStats() }
                        )
                        DropdownMenuItem(
                            text = { Text("Dark Mode", fontFamily = NotoSansBengali) },
                            leadingIcon = { Icon(Icons.Default.DarkMode, contentDescription = null) },
                            onClick = { menuOpen = false; onToggleDark() }
                        )
                        DropdownMenuItem(
                            text = { Text("Help", fontFamily = NotoSansBengali) },
                            leadingIcon = { Icon(Icons.Default.Help, contentDescription = null) },
                            onClick = { menuOpen = false; onHelp() }
                        )
                        DropdownMenuItem(
                            text = { Text("About", fontFamily = NotoSansBengali) },
                            leadingIcon = { Icon(Icons.Default.Info, contentDescription = null) },
                            onClick = { menuOpen = false; onAbout() }
                        )
                    }
                }
            }
            // ── সার্চ বার (ডেমো): চাপলে আগের GlobalSearchScreen-ই খোলে ──
            Spacer(Modifier.height(14.dp))
            Surface(
                modifier = Modifier.fillMaxWidth().clickable { onSearchClick() },
                shape = RoundedCornerShape(16.dp),
                color = Color.White,
                shadowElevation = 2.dp
            ) {
                Row(
                    Modifier.padding(start = 14.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Search, contentDescription = "খুঁজুন",
                        tint = Color(0xFF7D8A9E), modifier = Modifier.size(21.dp))
                    Spacer(Modifier.width(9.dp))
                    Text(
                        "প্রশ্ন, বিষয়, টপিক বা প্রশ্নপত্র খুঁজুন…",
                        fontSize = 13.5.sp, fontFamily = NotoSansBengali,
                        color = Color(0xFF97A1B3), maxLines = 1,
                        overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
                    )
                    Surface(shape = RoundedCornerShape(12.dp), color = Color(0xFF0D7261)) {
                        Text(
                            "খুঁজুন", fontSize = 13.sp, fontWeight = FontWeight.Bold,
                            color = Color.White, fontFamily = NotoSansBengali,
                            modifier = Modifier.padding(horizontal = 15.dp, vertical = 10.dp)
                        )
                    }
                }
            }
            // ── Quick stats — সব সংখ্যা আসল state থেকে; ডেটা না এলে "—" (স্পিনার নয়) ──
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HomeQuickStat(
                    if (ov.totalQuestions > 0) bnNum(ov.totalQuestions) else "—",
                    "মোট প্রশ্ন", Modifier.weight(1f)
                )
                HomeQuickStat(bnNum(ov.todayQuizAnswered), "আজ অনুশীলন", Modifier.weight(1f))
                HomeQuickStat(
                    "${bnNum(state.streakInfo.streakDays)} দিন", "Streak", Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("আজকের লক্ষ্য", fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                    color = Color.White.copy(alpha = 0.92f), fontFamily = NotoSansBengali)
                Spacer(Modifier.weight(1f))
                Text("${bnNum(done)}/${bnNum(target)} প্রশ্ন", fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold, color = Color.White, fontFamily = NotoSansBengali)
            }
            Spacer(Modifier.height(7.dp))
            Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(99.dp)).background(Color.White.copy(alpha = 0.25f))) {
                Box(
                    Modifier.fillMaxHeight().fillMaxWidth(pct / 100f).clip(RoundedCornerShape(99.dp))
                        .background(Brush.horizontalGradient(listOf(Color(0xFFFBBF24), Color(0xFF34D399))))
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                if (remaining > 0) "আর ${bnNum(remaining)}টি প্রশ্ন হলেই আজকের লক্ষ্য পূরণ হবে" else "আজকের লক্ষ্য পূরণ হয়েছে",
                fontSize = 11.sp, color = Color.White.copy(alpha = 0.92f), fontFamily = NotoSansBengali
            )
        }
    }
}

@Composable
private fun HomeSectionTitle(title: String, action: String? = null, onAction: () -> Unit = {}) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.onSurface, fontFamily = NotoSansBengali,
            modifier = Modifier.weight(1f))
        if (action != null) {
            TextButton(onClick = onAction) {
                Text(action, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold,
                    color = Color(0xFF0F766E), fontFamily = NotoSansBengali)
            }
        }
    }
}

@Composable
private fun HomeQuickStat(value: String, label: String, modifier: Modifier = Modifier) {
    Box(
        modifier.clip(RoundedCornerShape(14.dp))
            .background(Color.White.copy(alpha = 0.14f))
            .border(1.dp, Color.White.copy(alpha = 0.20f), RoundedCornerShape(14.dp))
            .padding(vertical = 8.dp, horizontal = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold,
                color = Color.White, fontFamily = NotoSansBengali, maxLines = 1)
            Text(label, fontSize = 10.5.sp, fontWeight = FontWeight.Medium,
                color = Color.White.copy(alpha = 0.88f), fontFamily = NotoSansBengali, maxLines = 1)
        }
    }
}

// ── অনুমোদিত ডেমোর ৯ টাইল — গভীর solid রঙ, সাদা আইকন, আইকনের পেছনে হালকা
// গ্রেডিয়েন্ট বাক্স। ডেমোর ভোকাবুলারি/জব সার্কুলার/আমার নোট-এর আলাদা পেজ
// অ্যাপে নেই, তাই ওই জায়গায় আসল ফিচার (টাইপিং/ভাইভা/ভুল রিভিউ) বসানো হয়েছে।
private data class HomeTile(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val color: Color,
    val onClick: () -> Unit
)

@Composable
private fun HomeTilesGrid(
    state: HomeUiState,
    onQuiz: () -> Unit,
    onQBank: () -> Unit,
    onStudy: () -> Unit,
    onModelTest: () -> Unit,
    onTyping: () -> Unit,
    onViva: () -> Unit,
    onWrong: () -> Unit,
    onSaved: () -> Unit,
    onHistory: () -> Unit
) {
    val ov = state.overview
    val tiles = listOf(
        HomeTile("কুইজ", "টপিক ধরে অনুশীলন", Icons.Default.GpsFixed, Color(0xFF5468C4), onQuiz),
        HomeTile("প্রশ্ন ব্যাংক", "বিগত বছরের প্রশ্ন", Icons.Default.MenuBook, Color(0xFFBF5470), onQBank),
        HomeTile("স্টাডি ভিডিও", "শিক্ষকের ক্লাস", Icons.Default.PlayCircleFilled, Color(0xFF12836F), onStudy),
        HomeTile(
            "মডেল টেস্ট",
            if (ov.todayModelTests > 0) "আজ ${bnNum(ov.todayModelTests)}টি দেওয়া" else "সময় ধরে পরীক্ষা",
            Icons.Default.Timer, Color(0xFFBD7F1A), onModelTest
        ),
        HomeTile("টাইপিং", "বাংলা টাইপিং অনুশীলন", Icons.Default.Keyboard, Color(0xFF7D55B8), onTyping),
        HomeTile("ভাইভা", "মৌখিক পরীক্ষা", Icons.Default.Mic, Color(0xFF35749E), onViva),
        HomeTile("ভুল রিভিউ", "${bnNum(state.wrongCount)}টি ভুল প্রশ্ন", Icons.Default.Cancel, Color(0xFF5D9455), onWrong),
        HomeTile("বুকমার্ক", "${bnNum(state.savedCount)}টি সেভ করা", Icons.Default.Bookmark, Color(0xFFB3568A), onSaved),
        HomeTile(
            "ইতিহাস",
            if (ov.quizAttempted > 0) "${bnNum(ov.quizAccuracyPct)}% সঠিক" else "আগের ফলাফল",
            Icons.Default.History, Color(0xFF5F7186), onHistory
        )
    )
    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
        HomeSectionTitle("সব অপশন")
        tiles.chunked(3).forEach { rowTiles ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                rowTiles.forEach { tile ->
                    HomeTileCard(tile, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun HomeTileCard(tile: HomeTile, modifier: Modifier = Modifier) {
    Box(
        modifier.height(104.dp).clip(RoundedCornerShape(20.dp))
            .background(tile.color)
            .border(1.dp, Color.Black.copy(alpha = 0.06f), RoundedCornerShape(20.dp))
            .clickable { tile.onClick() }
            .padding(horizontal = 6.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                Modifier.size(47.dp).clip(RoundedCornerShape(15.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(Color.White.copy(alpha = 0.30f), Color.White.copy(alpha = 0.10f))
                        )
                    )
                    .border(1.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(15.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(tile.icon, contentDescription = null, tint = Color.White,
                    modifier = Modifier.size(26.dp))
            }
            Text(tile.title, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                color = Color.White, fontFamily = NotoSansBengali,
                textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(tile.subtitle, fontSize = 10.5.sp, fontWeight = FontWeight.Medium,
                color = Color.White.copy(alpha = 0.88f), fontFamily = NotoSansBengali,
                textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

// ── "যেখানে থেমেছিলেন" — সাম্প্রতিক কার্যক্রম থেকে; না থাকলে শুরু করার কার্ড ──
@Composable
private fun HomeContinueCard(state: HomeUiState, onContinue: () -> Unit) {
    val last = state.recentActivity.firstOrNull()
    val pct = state.overview.progressPct.coerceIn(0, 100)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.18f))
    ) {
        Column(Modifier.padding(16.dp)) {
            Text("যেখানে থেমেছিলেন", fontSize = 11.5.sp, fontWeight = FontWeight.Bold,
                color = Color(0xFF0D7261), fontFamily = NotoSansBengali)
            Spacer(Modifier.height(4.dp))
            Text(last?.title ?: "এখনো পড়া শুরু হয়নি", fontSize = 16.sp,
                fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onSurface,
                fontFamily = NotoSansBengali, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(last?.subtitle ?: "কুইজ বা প্রশ্ন ব্যাংক থেকে শুরু করুন", fontSize = 12.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = NotoSansBengali,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(12.dp))
            Box(
                Modifier.fillMaxWidth().height(9.dp).clip(RoundedCornerShape(99.dp))
                    .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.22f))
            ) {
                Box(
                    Modifier.fillMaxHeight().fillMaxWidth(pct / 100f)
                        .clip(RoundedCornerShape(99.dp))
                        .background(Brush.horizontalGradient(listOf(Color(0xFF0F8268), Color(0xFF5468C4))))
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("সার্বিক অগ্রগতি ${bnNum(pct)}%", fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = NotoSansBengali,
                    modifier = Modifier.weight(1f))
                Surface(
                    modifier = Modifier.clickable { onContinue() },
                    shape = RoundedCornerShape(12.dp), color = Color(0xFF0D7261)
                ) {
                    Text(if (last != null) "চালিয়ে যান" else "শুরু করুন",
                        fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White,
                        fontFamily = NotoSansBengali,
                        modifier = Modifier.padding(horizontal = 17.dp, vertical = 10.dp))
                }
            }
        }
    }
}

// ── বিষয় তালিকা (ডেমো) — সংখ্যা বানানো হয়নি; চাপলে Quiz ট্যাবের আসল
// বিষয় তালিকা খোলে, যেখানে আসল অধ্যায়/প্রশ্নসংখ্যা আছে।
@Composable
private fun HomeSubjectsList(onOpenQuiz: () -> Unit) {
    val subjects = listOf(
        Triple("বাংলাদেশ বিষয়াবলি", Icons.Default.Place, Color(0xFF5468C4)),
        Triple("বাংলা সাহিত্য", Icons.Default.MenuBook, Color(0xFFB3568A)),
        Triple("বাংলা ব্যাকরণ", Icons.Default.Spellcheck, Color(0xFF0F8268)),
        Triple("English Grammar", Icons.Default.Translate, Color(0xFF7D55B8)),
        Triple("গণিত", Icons.Default.Calculate, Color(0xFFB97A16))
    )
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        HomeSectionTitle("বিষয়সমূহ", action = "সব দেখুন", onAction = onOpenQuiz)
        subjects.forEach { (name, icon, color) ->
            Surface(
                modifier = Modifier.fillMaxWidth().clickable { onOpenQuiz() },
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.18f))
            ) {
                Row(
                    Modifier.padding(horizontal = 15.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(13.dp)
                ) {
                    Box(
                        Modifier.size(37.dp).clip(RoundedCornerShape(12.dp)).background(color),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(icon, contentDescription = null, tint = Color.White,
                            modifier = Modifier.size(20.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(name, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface, fontFamily = NotoSansBengali,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("টপিক ধরে অনুশীলন", fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontFamily = NotoSansBengali)
                    }
                    Icon(Icons.Default.ChevronRight, contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}



// ═══════════════════════════════════════════════════════════
// REAL ADMOB ADS
// ═══════════════════════════════════════════════════════════

@Composable
fun AdBannerPlaceholder() {
    com.hanif.smartstudy.ui.ads.AdBannerView(
        adUnitId = com.hanif.smartstudy.util.AdManager.BANNER_HOME
    )
}

@Composable
fun AdNativePlaceholder() {
    com.hanif.smartstudy.ui.ads.AdBannerView(
        adUnitId = com.hanif.smartstudy.util.AdManager.BANNER_HOME
    )
}

// ═══════════════════════════════════════════════════════════
// নতুন Home header — ছবি ২ রেফারেন্স অনুযায়ী: ☰ + avatar + "Welcome back, নাম" + 🔔 + 🔍
// ═══════════════════════════════════════════════════════════
@Composable
private fun HomeHeaderBar(
    state: HomeUiState,
    isAdmin: Boolean = false,
    onOpenMenu: () -> Unit,
    onSearchClick: () -> Unit,
    onBellClick: () -> Unit,
    onSettingsClick: () -> Unit = {},
    onForceResyncClick: () -> Unit = {}
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onOpenMenu, modifier = Modifier.size(32.dp)) {
            Icon(Icons.Default.Menu, contentDescription = "মেনু", tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(6.dp))
        Box(Modifier.size(42.dp).clip(CircleShape).background(PrimaryIndigo.copy(0.12f)), contentAlignment = Alignment.Center) {
            val pic = state.user?.picture
            if (!pic.isNullOrEmpty()) {
                AsyncImage(model = pic, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            } else { Text("👤", fontSize = 20.sp) }
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text("Welcome back,", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = NotoSansBengali)
            Text(
                "${state.user?.displayName() ?: "বন্ধু"} 👋",
                fontSize = 16.sp, fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface, fontFamily = NotoSansBengali,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Text("পড়তে থাকো, এগিয়ে যেতে থাকো!", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = NotoSansBengali)
        }
        // ── Admin-only "🔄 Force Full Resync" — একদম top-right, বেল/সার্চেরও আগে,
        // যাতে সবচেয়ে বেশি চোখে পড়ে (Room cache clear + CDN থেকে টাটকা টানার বাটন,
        // দেখো HomeViewModel.forceFullResync()) — student-দের এই বাটন দেখা যায় না ──
        if (isAdmin) {
            IconButton(onClick = onForceResyncClick, modifier = Modifier.size(34.dp), enabled = !state.isRefreshingAll) {
                if (state.isRefreshingAll) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp), tint = Color(0xFF7C3AED))
                } else {
                    Icon(
                        Icons.Default.Refresh,
                        contentDescription = "Force Full Resync",
                        tint = Color(0xFF7C3AED),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
        // 🔔 — নোটিফিকেশন ইনবক্স খোলে (Firebase "Notifications/{phone}" থেকে);
        // অপঠিত থাকলে লাল ব্যাজে সংখ্যা দেখায়
        BadgedBox(
            badge = {
                if (state.unreadNotifCount > 0) {
                    Badge(containerColor = Color(0xFFEF4444)) {
                        Text(
                            if (state.unreadNotifCount > 9) "9+" else "${state.unreadNotifCount}",
                            fontSize = 9.sp, color = Color.White
                        )
                    }
                }
            }
        ) {
            IconButton(onClick = onBellClick, modifier = Modifier.size(34.dp)) {
                Icon(
                    if (state.unreadNotifCount > 0) Icons.Default.Notifications else Icons.Default.NotificationsNone,
                    contentDescription = "নোটিফিকেশন",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        IconButton(onClick = onSearchClick, modifier = Modifier.size(34.dp)) {
            Icon(Icons.Default.Search, contentDescription = "সার্চ", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
        }
    }
}

// ═══════════════════════════════════════════════════════════
// Status row — ছবি ১ এর উপরের অংশ: Day Streak / Today's Progress / Daily Goal
// ═══════════════════════════════════════════════════════════
@Composable
private fun HomeStatusRow(streak: StreakInfo, stats: StudyStats, goal: GoalProgress) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape    = RoundedCornerShape(16.dp),
        colors   = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(1.dp)
    ) {
        Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            StatusPill("🔥", "${streak.streakDays}", "Day Streak", Color(0xFFF59E0B))
            StatusDivider()
            StatusPill("📊", "${stats.accuracyPct}%", "Today's Progress", Color(0xFF2563EB))
            StatusDivider()
            StatusPill("🎯", "${goal.doneMinutes}/${goal.goalMinutes}", "Daily Goal", Color(0xFF059669))
        }
    }
}

@Composable
private fun StatusDivider() {
    Box(Modifier.width(1.dp).height(36.dp).background(MaterialTheme.colorScheme.outline.copy(0.15f)))
}

@Composable
private fun StatusPill(icon: String, value: String, label: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(icon, fontSize = 14.sp)
            Text(value, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = color, fontFamily = NotoSansBengali)
        }
        Text(label, fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = NotoSansBengali, maxLines = 1)
    }
}

// ═══════════════════════════════════════════════════════════
// Quick-access grid — ছবি ১ এর ৪টা category: Learning / Practice / Progress / Management
// ═══════════════════════════════════════════════════════════
// TileIcon — গ্রিড টাইলের আইকন হয় Material vector, অথবা নিচের navigation bar-এর
// সাথে মিলিয়ে ইমোজি (Quiz 🎯 / QBank 📚 / Study 📖) — দুটোই সাপোর্ট করার জন্য sealed type
private sealed class TileIcon {
    data class Vector(val icon: ImageVector) : TileIcon()
    data class Emoji(val emoji: String) : TileIcon()
}

private data class GridTileData(val icon: TileIcon, val label: String, val color: Color, val onClick: () -> Unit)
private fun vecIcon(icon: ImageVector) = TileIcon.Vector(icon)
private fun emojiIcon(emoji: String) = TileIcon.Emoji(emoji)

@Composable
private fun HomeQuickAccessGrid(
    isAdmin        : Boolean,
    onOpenQuizTab  : () -> Unit,
    onOpenQBankTab : () -> Unit,
    onOpenStudyTab : () -> Unit,
    onOpenTyping   : () -> Unit,
    onOpenMenu     : () -> Unit,
    onOpenMenuPage : (String) -> Unit,
    onOpenMockTest : (Boolean) -> Unit = {},
    onOpenFocusMode: () -> Unit = {},
    onOpenAiChat   : () -> Unit = {},
    onOpenViva     : () -> Unit = {},
    challengesEnabled : Boolean = false,
    buddyEnabled      : Boolean = false,
    onOpenChallenge   : () -> Unit = {},
    onSetChallengesEnabled : (Boolean) -> Unit = {},
    onSetBuddyEnabled      : (Boolean) -> Unit = {}
) {
    var showMockTestPicker by remember { mutableStateOf(false) }
    // বন্ধ থাকা ফিচারে ট্যাপ করলে "চালু করবেন?" ডায়ালগ: "challenge" | "buddy" | null
    var askEnable by remember { mutableStateOf<String?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {

        // "Learning" সেকশন (Quiz/QBank/Study) সরানো — নিচের নেভিগেশন বারেই আছে

        GridCategorySection(
            title = "Practice", titleColor = Color(0xFFEA580C), onExplore = onOpenTyping,
            tiles = listOf(
                GridTileData(vecIcon(Icons.Default.Keyboard), "Typing",       Color(0xFF16A34A), onOpenTyping),
                // Mock Test ট্যাপ করলে আগে Quiz/QBank বেছে নিতে বলা হয়, তারপর সেই মোডে ফুল Mock Test ফ্লো ওপেন হয়
                GridTileData(vecIcon(Icons.Default.Assignment), "Mock Test",  Color(0xFF7C3AED), { showMockTestPicker = true }),
                // ── ভয়েসে কথোপকথনমূলক মৌখিক পরীক্ষা — AI ছাত্রের নাম ধরে বিষয়/টপিক
                // জিজ্ঞেস করে, তারপর Quiz থেকে random প্রশ্ন নিয়ে ভয়েসে যাচাই করে ──
                GridTileData(emojiIcon("🎙️"), "Viva Mode", Color(0xFFDC2626), onOpenViva),
                GridTileData(vecIcon(Icons.Default.Cancel),   "Wrong Review", Color(0xFFDC2626), { onOpenMenuPage("wrongreview") })
            )
        )

        GridCategorySection(
            title = "Together", titleColor = Color(0xFF2563EB),
            onExplore = { if (challengesEnabled) onOpenChallenge() else askEnable = "challenge" },
            tiles = listOf(
                GridTileData(vecIcon(Icons.Default.EmojiEvents), "Challenge",   Color(0xFFF59E0B),
                    { if (challengesEnabled) onOpenChallenge() else askEnable = "challenge" }),
                GridTileData(vecIcon(Icons.Default.Diversity1),  "Study Buddy", Color(0xFF0D9488),
                    { if (buddyEnabled) onOpenMenuPage("studybuddy") else askEnable = "buddy" }),
                GridTileData(vecIcon(Icons.Default.SupportAgent), "Support",     Color(0xFF4F46E5), onOpenAiChat)
            )
        )

        // Routine টাইল সরানো হলো (ব্যবহার হয় না); Leaderboard/Saved Question Menu-তে আছে
        val mgmtTiles = buildList {
            add(GridTileData(vecIcon(Icons.Default.CalendarMonth),       "Routine",    Color(0xFFEA580C), { onOpenMenuPage("routine") }))
            add(GridTileData(vecIcon(Icons.Default.CenterFocusStrong),   "Focus Mode", Color(0xFF0D9488), onOpenFocusMode))
            if (isAdmin) add(GridTileData(vecIcon(Icons.Default.AdminPanelSettings), "Admin Menu", Color(0xFF7C3AED), { onOpenMenuPage("admin") }))
        }
        GridCategorySection(title = "Management", titleColor = Color(0xFF7C3AED), onExplore = onOpenMenu, tiles = mgmtTiles)
    }

    // বন্ধ থাকা ফিচারে ট্যাপ → "চালু করবেন?" (চালু করলে সাথে সাথে খুলে যায়)
    askEnable?.let { which ->
        val isChallenge = which == "challenge"
        AlertDialog(
            onDismissRequest = { askEnable = null },
            title = { Text(if (isChallenge) "Challenge" else "Study Buddy",
                fontFamily = NotoSansBengali, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp) },
            text = { Text("এই ফিচারটা এখন বন্ধ আছে। চালু করবেন? (Settings → লাইভ ফিচার থেকে যেকোনো সময় বন্ধ করা যায়)",
                fontFamily = NotoSansBengali, fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant) },
            confirmButton = {
                TextButton(onClick = {
                    askEnable = null
                    if (isChallenge) onSetChallengesEnabled(true)
                    else { onSetBuddyEnabled(true); onOpenMenuPage("studybuddy") }
                }) { Text("চালু করুন", fontFamily = NotoSansBengali) }
            },
            dismissButton = { TextButton(onClick = { askEnable = null }) { Text("এখন না", fontFamily = NotoSansBengali) } }
        )
    }

    if (showMockTestPicker) {
        MockTestModePickerDialog(
            onPick = { isQBank ->
                showMockTestPicker = false
                onOpenMockTest(isQBank)
            },
            onDismiss = { showMockTestPicker = false }
        )
    }
}

// ═══════════════════════════════════════════════════════════
// Mock Test ট্যাপ করলে প্রথমে জিজ্ঞেস করে: Quiz না QBank — তারপর সেই মোডেই
// ফুল Mock Test ফ্লো (subject/topic select → limit → শুরু) ওপেন হয়।
// ═══════════════════════════════════════════════════════════
@Composable
internal fun MockTestModePickerDialog(onPick: (Boolean) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Mock Test", fontFamily = NotoSansBengali, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp) },
        text  = {
            Text("Quiz নাকি QBank থেকে Mock Test দিতে চান?", fontFamily = NotoSansBengali, fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        },
        confirmButton = {
            TextButton(onClick = { onPick(false) }) {
                Text("🎯 Quiz", fontFamily = NotoSansBengali, fontWeight = FontWeight.ExtraBold, color = Color(0xFF059669))
            }
        },
        dismissButton = {
            TextButton(onClick = { onPick(true) }) {
                Text("📚 QBank", fontFamily = NotoSansBengali, fontWeight = FontWeight.ExtraBold, color = Color(0xFFDB2777))
            }
        }
    )
}

@Composable
private fun GridCategorySection(title: String, titleColor: Color, onExplore: () -> Unit, tiles: List<GridTileData>) {
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = titleColor, fontFamily = NotoSansBengali)
            Text(
                "Explore →", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = titleColor,
                modifier = Modifier.clickable(onClick = onExplore)
            )
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            tiles.forEach { tile -> GridTile(tile, Modifier.weight(1f)) }
            // ৩টার কম tile হলে (যেমন admin না হলে Management এ ২টা) খালি জায়গা রাখি যাতে layout না ভাঙে
            repeat(3 - tiles.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun GridTile(tile: GridTileData, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(tile.color.copy(alpha = 0.10f))
            .border(1.dp, tile.color.copy(alpha = 0.18f), RoundedCornerShape(14.dp))
            .clickable(onClick = tile.onClick)
            .padding(vertical = 11.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        when (val icon = tile.icon) {
            is TileIcon.Vector -> Icon(icon.icon, contentDescription = tile.label, tint = tile.color, modifier = Modifier.size(24.dp))
            is TileIcon.Emoji  -> Text(icon.emoji, fontSize = 22.sp)
        }
        Spacer(Modifier.height(6.dp))
        Text(tile.label, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface,
            fontFamily = NotoSansBengali, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

// ═══════════════════════════════════════════════════════════
// EXISTING COMPONENTS (এখন এগুলো HomeScreen-এ ব্যবহার হয় না — MenuScreen-এ সরানো হয়েছে,
// widget গুলো (Routine/Streak/WrongReview/ExamCountdown) MainMenuScreen থেকে reuse করা হয়)
// ═══════════════════════════════════════════════════════════
@Composable
fun QuickStatsRow(stats: StudyStats) {
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = DeepIndigo)) {
        Column(Modifier.padding(12.dp)) {
            Text("📊 আজকের পরিসংখ্যান", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold,
                color = Color.White, fontFamily = NotoSansBengali, modifier = Modifier.padding(bottom = 10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                StatMini("✅", stats.correctCount.toString(), "সঠিক", Color(0xFF4ADE80), Modifier.weight(1f))
                StatMini("❌", stats.wrongCount.toString(), "ভুল", Color(0xFFF87171), Modifier.weight(1f))
                StatMini("🎯", "${stats.accuracyPct}%", "নির্ভুল", Color(0xFFA78BFA), Modifier.weight(1f))
                StatMini("⏱️", "${stats.todayMinutes}মি", "আজ", Color(0xFFFBBF24), Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun StatMini(icon: String, value: String, label: String, valueColor: Color, modifier: Modifier = Modifier) {
    Column(modifier.background(Color.White.copy(0.08f), RoundedCornerShape(10.dp)).padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Text(icon, fontSize = 16.sp)
        Text(value, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = valueColor, fontFamily = NotoSansBengali, lineHeight = 16.sp)
        Text(label, fontSize = 8.sp, fontWeight = FontWeight.Bold, color = Color.White.copy(0.5f), fontFamily = NotoSansBengali)
    }
}

@Composable
fun DailyRoutineCard(
    vm: com.hanif.smartstudy.viewmodel.RoutineViewModel = viewModel(),
    highlightRoutineItemId   : String? = null,
    onRoutineItemHighlighted : () -> Unit = {},
    onOpenStudy       : (subject: String, subTopic: String) -> Unit = { _, _ -> },
    onOpenInstantTest : (subject: String, subTopic: String) -> Unit = { _, _ -> },
    onOpenWeeklyTest  : () -> Unit = {}
) {
    val routine by vm.state.collectAsState()
    val subjectOptions by vm.subjectOptions.collectAsState()
    val planMessage by vm.planMessage.collectAsState()
    var showAddDialog by remember { mutableStateOf(false) }
    var focusItem by remember { mutableStateOf<com.hanif.smartstudy.data.model.RoutineItem?>(null) }
    var reminderEditItem by remember { mutableStateOf<com.hanif.smartstudy.data.model.RoutineItem?>(null) }
    // highlight state — set from deeplink, cleared after animation
    var activeHighlightId by remember { mutableStateOf<String?>(null) }
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()

    // Notification tap → scroll to item + pulse highlight
    LaunchedEffect(highlightRoutineItemId, routine.items) {
        val targetId = highlightRoutineItemId ?: return@LaunchedEffect
        if (routine.items.isEmpty()) return@LaunchedEffect
        val idx = routine.items.indexOfFirst { it.id == targetId }
        if (idx >= 0) {
            listState.animateScrollToItem(idx)
            kotlinx.coroutines.delay(150)
            activeHighlightId = targetId
            kotlinx.coroutines.delay(3500)
            activeHighlightId = null
            onRoutineItemHighlighted()
        }
    }

    if (showAddDialog) {
        AddRoutineItemDialog(
            subjectOptions = subjectOptions,
            onAdd = { title, subject, subTopic, minutes, reminderEnabled, rHour, rMinute ->
                vm.addItem(title, subject, subTopic, minutes, reminderEnabled, rHour, rMinute)
                showAddDialog = false
            },
            onDismiss = { showAddDialog = false }
        )
    }

    reminderEditItem?.let { item ->
        RoutineReminderDialog(
            item = item,
            onSave = { enabled, hour, minute ->
                vm.setItemReminder(item.id, enabled, hour, minute)
                reminderEditItem = null
            },
            onDismiss = { reminderEditItem = null }
        )
    }

    focusItem?.let { item ->
        RoutineFocusSheet(
            item = item,
            onDismiss = { focusItem = null },
            routineVm = vm
        )
    }

    Card(Modifier.fillMaxWidth(), RoundedCornerShape(14.dp), CardDefaults.cardColors(MaterialTheme.colorScheme.surface), CardDefaults.cardElevation(2.dp)) {
        Column(Modifier.padding(10.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Column {
                    Text("✅ আজকের রুটিন", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onSurface, fontFamily = NotoSansBengali)
                    Text(
                        if (routine.items.isEmpty()) "এখনো কোনো রুটিন যুক্ত করা হয়নি"
                        else "${routine.doneCount}/${routine.totalCount} সম্পন্ন",
                        fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontFamily = NotoSansBengali, modifier = Modifier.padding(top = 2.dp)
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StudyBuddyQuickButton()
                    IconButton(onClick = { showAddDialog = true }, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.Add, null, tint = PrimaryIndigo)
                    }
                }
            }

            // ── ✨ স্মার্ট প্ল্যান: এক চাপে আজকের তালিকা (দুর্বল + নতুন টপিক) ──
            Spacer(Modifier.height(6.dp))
            Button(
                onClick  = { vm.generateSmartPlan() },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                shape    = RoundedCornerShape(12.dp),
                colors   = ButtonDefaults.buttonColors(containerColor = PrimaryIndigo)
            ) {
                Text(
                    if (routine.items.any { it.auto }) "🔄 স্মার্ট প্ল্যান আবার বানান" else "✨ আজকের স্মার্ট প্ল্যান বানান",
                    fontFamily = NotoSansBengali, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color.White
                )
            }
            planMessage?.let { msg ->
                Text(msg, fontSize = 12.sp, fontFamily = NotoSansBengali, fontWeight = FontWeight.SemiBold,
                    color = if (msg.startsWith("✨")) GreenMint else MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(top = 8.dp))
                LaunchedEffect(msg) { kotlinx.coroutines.delay(4000); vm.clearPlanMessage() }
            }
            Text("কোনো টপিকে আজ ${com.hanif.smartstudy.data.local.RoutineAutoTracker.TARGET}টা প্রশ্নের উত্তর দিলে আইটেমটা নিজে ✅ হয়ে যাবে",
                fontSize = 10.sp, fontFamily = NotoSansBengali,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))

            if (routine.items.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress   = { routine.progressPct / 100f },
                    modifier   = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.3.dp)),
                    color      = if (routine.isComplete) GreenMint else PrimaryIndigo,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )

                if (routine.isComplete) {
                    Text(
                        "🎉 আজকের রুটিন সম্পন্ন হয়েছে! দারুণ কাজ করেছো!",
                        fontSize = 11.sp, color = GreenMint, fontWeight = FontWeight.ExtraBold,
                        fontFamily = NotoSansBengali, modifier = Modifier.padding(top = 8.dp)
                    )
                }

                Spacer(Modifier.height(6.dp))

                androidx.compose.foundation.lazy.LazyColumn(
                    state = listState,
                    modifier = Modifier.heightIn(max = 600.dp),
                    verticalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                    items(routine.items, key = { it.id }) { item ->
                        val isHighlighted = item.id == activeHighlightId
                        RoutineItemRow(
                            item          = item,
                            isHighlighted = isHighlighted,
                            onToggle      = { vm.toggleItem(item.id) },
                            onRemove      = { vm.removeItem(item.id) },
                            onOpenFocus       = { focusItem = item },
                            onEditReminder    = { reminderEditItem = item },
                            onOpenStudy       = onOpenStudy,
                            onOpenInstantTest = onOpenInstantTest,
                            onOpenWeeklyTest  = onOpenWeeklyTest
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RoutineItemRow(
    item          : com.hanif.smartstudy.data.model.RoutineItem,
    isHighlighted : Boolean = false,
    onToggle      : () -> Unit,
    onRemove      : () -> Unit,
    onOpenFocus       : () -> Unit = {},
    onEditReminder    : () -> Unit = {},
    onOpenStudy       : (subject: String, subTopic: String) -> Unit = { _, _ -> },
    onOpenInstantTest : (subject: String, subTopic: String) -> Unit = { _, _ -> },
    onOpenWeeklyTest  : () -> Unit = {}
) {
    var showActionMenu by remember { mutableStateOf(false) }
    val hasSubject = item.subject.isNotBlank()
    val ctx = LocalContext.current

    // ── Highlight pulse animation ─────────────────────────────────
    val highlightTransition = rememberInfiniteTransition(label = "routineHighlight")
    val highlightAlpha by highlightTransition.animateFloat(
        initialValue = 0.0f,
        targetValue  = if (isHighlighted) 0.28f else 0.0f,
        animationSpec = infiniteRepeatable(
            animation  = tween(700, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "hlAlpha"
    )
    val highlightScale by highlightTransition.animateFloat(
        initialValue = 1.0f,
        targetValue  = if (isHighlighted) 1.015f else 1.0f,
        animationSpec = infiniteRepeatable(
            animation  = tween(700, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "hlScale"
    )
    val hlBorderAlpha by highlightTransition.animateFloat(
        initialValue = 0.0f,
        targetValue  = if (isHighlighted) 0.9f else 0.0f,
        animationSpec = infiniteRepeatable(
            animation  = tween(700, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "hlBorderAlpha"
    )
    val primaryColor = MaterialTheme.colorScheme.primary

    Row(
        Modifier
            .fillMaxWidth()
            .graphicsLayer(scaleX = highlightScale, scaleY = highlightScale)
            .clip(RoundedCornerShape(10.dp))
            .background(primaryColor.copy(alpha = highlightAlpha))
            .then(
                if (isHighlighted)
                    Modifier.border(1.5.dp, primaryColor.copy(alpha = hlBorderAlpha), RoundedCornerShape(10.dp))
                else Modifier
            )
            .padding(vertical = 6.dp, horizontal = if (isHighlighted) 4.dp else 0.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(
            checked = item.done,
            onCheckedChange = { onToggle() },
            colors = CheckboxDefaults.colors(checkedColor = GreenMint)
        )
        Column(
            Modifier
                .weight(1f)
                .clickable {
                    if (hasSubject) {
                        onOpenFocus()
                    } else {
                        Toast.makeText(
                            ctx,
                            "এই আইটেমে কোনো বিষয় যুক্ত নেই — তাই এখানে পড়ার কিছু নেই। ⏰ আইকনে ট্যাপ করে রিমাইন্ডার সেট করতে পারো।",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
        ) {
            Text(
                item.title,
                fontSize = 13.sp,
                fontFamily = NotoSansBengali,
                fontWeight = if (item.done) FontWeight.Normal else FontWeight.Medium,
                color = if (item.done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                textDecoration = if (item.done) androidx.compose.ui.text.style.TextDecoration.LineThrough else null,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            val metaParts = mutableListOf<String>()
            if (hasSubject) {
                metaParts.add(if (item.subTopic.isNotBlank()) "${item.subject} • ${item.subTopic}" else item.subject)
            }
            metaParts.add("${item.minutes} মিনিট")
            if (item.hasReminder) metaParts.add("⏰ ${item.reminderTimeLabel()}")
            Text(
                metaParts.joinToString(" • "),
                fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontFamily = NotoSansBengali
            )
        }

        // ── এই আইটেমের নিজস্ব রিমাইন্ডার সেট/এডিট করার বাটন ──
        IconButton(onClick = onEditReminder, modifier = Modifier.size(28.dp)) {
            Icon(
                if (item.hasReminder) Icons.Default.Notifications else Icons.Default.NotificationsNone,
                contentDescription = "রিমাইন্ডার",
                tint = if (item.hasReminder) Amber else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
        }

        if (hasSubject) {
            Box {
                IconButton(onClick = { showActionMenu = true }, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.AutoMirrored.Filled.MenuBook, null, tint = PrimaryIndigo, modifier = Modifier.size(16.dp))
                }
                DropdownMenu(expanded = showActionMenu, onDismissRequest = { showActionMenu = false }) {
                    DropdownMenuItem(
                        text = { Text("📖 এখানেই পড়ো", fontFamily = NotoSansBengali, fontSize = 13.sp) },
                        onClick = {
                            showActionMenu = false
                            onOpenFocus()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("📚 পুরো অধ্যায় দেখো", fontFamily = NotoSansBengali, fontSize = 13.sp) },
                        onClick = {
                            showActionMenu = false
                            onOpenStudy(item.subject, item.subTopic)
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("📝 এখন টেস্ট দাও (Instant)", fontFamily = NotoSansBengali, fontSize = 13.sp) },
                        onClick = {
                            showActionMenu = false
                            onOpenInstantTest(item.subject, item.subTopic)
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("⚔️ সাপ্তাহিক চ্যালেঞ্জে যাও", fontFamily = NotoSansBengali, fontSize = 13.sp) },
                        onClick = {
                            showActionMenu = false
                            onOpenWeeklyTest()
                        }
                    )
                }
            }
        }

        IconButton(onClick = onRemove, modifier = Modifier.size(28.dp)) {
            Icon(Icons.Default.Close, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
        }
    }
}

// ═══════════════════════════════════════════════════════════
//  Routine Dialog — shared visual primitives
//  কাস্টম Dialog + Card স্টাইল ব্যবহার করা হয়েছে (AlertDialog নয়),
//  যাতে header badge, sectioned card, এবং বড় filled/outlined বাটন
//  রাখা যায় — অ্যাপের বাকি অংশের (AddTechniqueDialog) মতোই প্যাটার্ন,
//  এবং সব রঙ MaterialTheme.colorScheme থেকে আসে বলে ৪টা থিম + ডার্ক
//  মোড — সবকিছুতেই সঠিকভাবে মানানসই হয়।
// ═══════════════════════════════════════════════════════════

@Composable
private fun RoutineDialogShell(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    onDismiss: () -> Unit,
    footer: @Composable () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape  = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(10.dp),
            modifier = Modifier.fillMaxWidth(0.94f)
        ) {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 22.dp)) {

                // ── হেডার: রঙিন আইকন ব্যাজ + শিরোনাম ──
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.primary.copy(alpha = 0.7f))
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(icon, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(20.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            title, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface, fontFamily = NotoSansBengali
                        )
                        if (subtitle != null) {
                            Text(
                                subtitle, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontFamily = NotoSansBengali
                            )
                        }
                    }
                }

                Spacer(Modifier.height(18.dp))

                Column(verticalArrangement = Arrangement.spacedBy(14.dp), content = content)

                Spacer(Modifier.height(20.dp))

                footer()
            }
        }
    }
}

@Composable
private fun RoutineSectionLabel(text: String) {
    Text(
        text, fontSize = 12.sp, fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = NotoSansBengali,
        letterSpacing = 0.2.sp
    )
}

// ── টাইম-চিপ — selected হলে primary রঙে ভরাট, নাহলে হালকা surface outline ──
@Composable
private fun MinuteChip(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val bg = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
    val fg = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
    Box(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .then(if (!selected) Modifier.border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), RoundedCornerShape(12.dp)) else Modifier)
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() }
            ) { onClick() }
            .padding(vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = fg, fontFamily = NotoSansBengali)
    }
}

// ── রিমাইন্ডার অন/অফ + সময় বাছাই — গ্রুপ করা tinted surface row ──
@Composable
private fun ReminderToggleSection(
    reminderOn: Boolean,
    onToggle: (Boolean) -> Unit,
    timeLabel: String,
    onPickTime: () -> Unit,
    helperText: String? = null
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (reminderOn) MaterialTheme.colorScheme.primary.copy(alpha = 0.10f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        border = BorderStroke(1.dp, if (reminderOn) MaterialTheme.colorScheme.primary.copy(alpha = 0.35f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Box(
                        Modifier.size(30.dp).clip(RoundedCornerShape(9.dp))
                            .background(if (reminderOn) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            if (reminderOn) Icons.Default.Notifications else Icons.Default.NotificationsNone,
                            null,
                            tint = if (reminderOn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            "আলাদা রিমাইন্ডার", fontSize = 13.sp, fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface, fontFamily = NotoSansBengali
                        )
                        Text(
                            "এই টপিকের জন্য নির্দিষ্ট সময়ে নোটিফিকেশন",
                            fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = NotoSansBengali
                        )
                    }
                }
                Switch(
                    checked = reminderOn,
                    onCheckedChange = onToggle,
                    colors = SwitchDefaults.colors(checkedThumbColor = MaterialTheme.colorScheme.primary)
                )
            }

            AnimatedVisibility(visible = reminderOn) {
                Column {
                    Spacer(Modifier.height(6.dp))
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(11.dp))
                            .background(MaterialTheme.colorScheme.surface)
                            .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f), RoundedCornerShape(11.dp))
                            .clickable(
                                indication = null,
                                interactionSource = remember { MutableInteractionSource() }
                            ) { onPickTime() }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.AccessTime, null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Text(timeLabel, fontFamily = NotoSansBengali, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, color = MaterialTheme.colorScheme.primary)
                        }
                        Text("পরিবর্তন →", fontSize = 11.sp, color = MaterialTheme.colorScheme.primary, fontFamily = NotoSansBengali, fontWeight = FontWeight.Bold)
                    }
                    if (helperText != null) {
                        Spacer(Modifier.height(6.dp))
                        Text(helperText, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = NotoSansBengali)
                    }
                }
            }
        }
    }
}

// ── ফুটার: outlined বাতিল + filled প্রধান একশন, দুটোই সমান প্রস্থ ──
@Composable
private fun RoutineDialogFooter(
    confirmLabel: String,
    confirmEnabled: Boolean = true,
    onCancel: () -> Unit,
    onConfirm: () -> Unit
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedButton(
            onClick = onCancel,
            modifier = Modifier.weight(1f).height(46.dp),
            shape = RoundedCornerShape(13.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
        ) {
            Text("বাতিল", fontFamily = NotoSansBengali, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Button(
            onClick = onConfirm,
            enabled = confirmEnabled,
            modifier = Modifier.weight(1f).height(46.dp),
            shape = RoundedCornerShape(13.dp),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
        ) {
            Text(confirmLabel, fontFamily = NotoSansBengali, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onPrimary)
        }
    }
}

@Composable
private fun routineFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor    = MaterialTheme.colorScheme.primary,
    unfocusedBorderColor  = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
    focusedTextColor      = MaterialTheme.colorScheme.onSurface,
    unfocusedTextColor    = MaterialTheme.colorScheme.onSurface,
    cursorColor           = MaterialTheme.colorScheme.primary,
    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f),
    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddRoutineItemDialog(
    subjectOptions: List<com.hanif.smartstudy.data.model.RoutineSubjectOption>,
    onAdd: (title: String, subject: String, subTopic: String, minutes: Int, reminderEnabled: Boolean, reminderHour: Int, reminderMinute: Int) -> Unit,
    onDismiss: () -> Unit
) {
    var title    by remember { mutableStateOf("") }
    var subject  by remember { mutableStateOf("") }
    var subTopic by remember { mutableStateOf("") }
    var minutes  by remember { mutableStateOf(20) }
    var subjectMenuExpanded  by remember { mutableStateOf(false) }
    var subTopicMenuExpanded by remember { mutableStateOf(false) }
    val minuteOptions = listOf(10, 15, 20, 30, 45, 60)

    // ── এই আইটেমের নিজস্ব রিমাইন্ডার (alarm_create_v0 কনসেপ্ট) ──
    var reminderOn by remember { mutableStateOf(false) }
    val timePickerState = rememberTimePickerState(initialHour = 20, initialMinute = 0, is24Hour = false)
    var showTimePicker by remember { mutableStateOf(false) }

    if (showTimePicker) {
        TimePickerDialog(
            state = timePickerState,
            onConfirm = { showTimePicker = false },
            onDismiss = { showTimePicker = false }
        )
    }

    val subTopicsForSubject = subjectOptions.firstOrNull { it.subject == subject }?.subTopics ?: emptyList()

    RoutineDialogShell(
        icon = Icons.Default.Add,
        title = "নতুন টপিক যুক্ত করো",
        subtitle = "আজকের রুটিনে যোগ হবে",
        onDismiss = onDismiss,
        footer = {
            RoutineDialogFooter(
                confirmLabel = "যুক্ত করো",
                confirmEnabled = title.isNotBlank(),
                onCancel = onDismiss,
                onConfirm = {
                    if (title.isNotBlank()) {
                        onAdd(
                            title, subject, subTopic, minutes,
                            reminderOn,
                            if (reminderOn) timePickerState.hour else -1,
                            if (reminderOn) timePickerState.minute else -1
                        )
                    }
                }
            )
        }
    ) {
        OutlinedTextField(
            value = title, onValueChange = { title = it },
            label = { Text("টপিকের নাম", fontFamily = NotoSansBengali, fontSize = 12.sp) },
            placeholder = { Text("যেমন: বাংলাদেশের সংবিধান", fontFamily = NotoSansBengali, fontSize = 12.sp) },
            singleLine = true,
            shape = RoundedCornerShape(13.dp),
            colors = routineFieldColors(),
            modifier = Modifier.fillMaxWidth()
        )

        ExposedDropdownMenuBox(
            expanded = subjectMenuExpanded,
            onExpandedChange = { if (subjectOptions.isNotEmpty()) subjectMenuExpanded = it }
        ) {
            OutlinedTextField(
                value = subject,
                onValueChange = {},
                readOnly = true,
                enabled = subjectOptions.isNotEmpty(),
                label = { Text("বিষয় (ঐচ্ছিক)", fontFamily = NotoSansBengali, fontSize = 12.sp) },
                placeholder = {
                    Text(
                        if (subjectOptions.isEmpty()) "কোনো বিষয় পাওয়া যায়নি" else "নির্বাচন করুন",
                        fontFamily = NotoSansBengali, fontSize = 12.sp
                    )
                },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = subjectMenuExpanded) },
                singleLine = true,
                shape = RoundedCornerShape(13.dp),
                colors = routineFieldColors(),
                modifier = Modifier.fillMaxWidth().menuAnchor()
            )
            ExposedDropdownMenu(
                expanded = subjectMenuExpanded,
                onDismissRequest = { subjectMenuExpanded = false }
            ) {
                DropdownMenuItem(
                    text = { Text("— কোনো বিষয় না —", fontFamily = NotoSansBengali, fontSize = 12.sp) },
                    onClick = {
                        subject = ""
                        subTopic = ""
                        subjectMenuExpanded = false
                    }
                )
                subjectOptions.forEach { opt ->
                    DropdownMenuItem(
                        text = { Text(opt.subject, fontFamily = NotoSansBengali, fontSize = 12.sp) },
                        onClick = {
                            subject = opt.subject
                            subTopic = ""
                            subjectMenuExpanded = false
                        }
                    )
                }
            }
        }

        if (subject.isNotBlank() && subTopicsForSubject.isNotEmpty()) {
            ExposedDropdownMenuBox(
                expanded = subTopicMenuExpanded,
                onExpandedChange = { subTopicMenuExpanded = it }
            ) {
                OutlinedTextField(
                    value = subTopic,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("SubTopic (ঐচ্ছিক)", fontFamily = NotoSansBengali, fontSize = 12.sp) },
                    placeholder = { Text("নির্বাচন করুন", fontFamily = NotoSansBengali, fontSize = 12.sp) },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = subTopicMenuExpanded) },
                    singleLine = true,
                    shape = RoundedCornerShape(13.dp),
                    colors = routineFieldColors(),
                    modifier = Modifier.fillMaxWidth().menuAnchor()
                )
                ExposedDropdownMenu(
                    expanded = subTopicMenuExpanded,
                    onDismissRequest = { subTopicMenuExpanded = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("— কোনো SubTopic না —", fontFamily = NotoSansBengali, fontSize = 12.sp) },
                        onClick = {
                            subTopic = ""
                            subTopicMenuExpanded = false
                        }
                    )
                    subTopicsForSubject.forEach { st ->
                        DropdownMenuItem(
                            text = { Text(st, fontFamily = NotoSansBengali, fontSize = 12.sp) },
                            onClick = {
                                subTopic = st
                                subTopicMenuExpanded = false
                            }
                        )
                    }
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            RoutineSectionLabel("আনুমানিক সময়")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                minuteOptions.take(3).forEach { m ->
                    MinuteChip("${m}মি", minutes == m, { minutes = m }, Modifier.weight(1f))
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                minuteOptions.drop(3).forEach { m ->
                    MinuteChip("${m}মি", minutes == m, { minutes = m }, Modifier.weight(1f))
                }
            }
        }

        ReminderToggleSection(
            reminderOn = reminderOn,
            onToggle = { reminderOn = it },
            timeLabel = formatHourMinute(timePickerState.hour, timePickerState.minute),
            onPickTime = { showTimePicker = true }
        )
    }
}

// ── hour(0-23)/minute কে 12-ঘণ্টার AM/PM ফরম্যাটে দেখানোর হেল্পার ──
private fun formatHourMinute(hour: Int, minute: Int): String {
    val h12 = when {
        hour == 0  -> 12
        hour > 12  -> hour - 12
        else       -> hour
    }
    val ampm = if (hour < 12) "AM" else "PM"
    return "%d:%02d %s".format(h12, minute, ampm)
}

// ── Material3 TimePicker কে dialog আকারে দেখানোর জন্য — material3 এ বিল্ট-ইন
//    TimePickerDialog এখনো experimental/অনুপস্থিত, তাই হালকা wrapper ──
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimePickerDialog(
    state: TimePickerState,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape  = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(10.dp)
        ) {
            Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    "⏰ রিমাইন্ডারের সময় বেছে নাও",
                    fontFamily = NotoSansBengali, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)
                )
                TimePicker(
                    state = state,
                    colors = TimePickerDefaults.colors(
                        selectorColor = MaterialTheme.colorScheme.primary,
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                    )
                )
                Spacer(Modifier.height(18.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f).height(44.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) { Text("বাতিল", fontFamily = NotoSansBengali, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    Button(
                        onClick = onConfirm,
                        modifier = Modifier.weight(1f).height(44.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                    ) { Text("ঠিক আছে", fontFamily = NotoSansBengali, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onPrimary) }
                }
            }
        }
    }
}

// ── বিদ্যমান routine আইটেমের রিমাইন্ডার (on/off + সময়) এডিট করার ডায়ালগ ──
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RoutineReminderDialog(
    item: com.hanif.smartstudy.data.model.RoutineItem,
    onSave: (enabled: Boolean, hour: Int, minute: Int) -> Unit,
    onDismiss: () -> Unit
) {
    var reminderOn by remember { mutableStateOf(item.hasReminder) }
    val initialHour   = if (item.reminderHour in 0..23) item.reminderHour else 20
    val initialMinute = if (item.reminderMinute in 0..59) item.reminderMinute else 0
    val timePickerState = rememberTimePickerState(initialHour = initialHour, initialMinute = initialMinute, is24Hour = false)
    var showTimePicker by remember { mutableStateOf(false) }

    if (showTimePicker) {
        TimePickerDialog(
            state = timePickerState,
            onConfirm = { showTimePicker = false },
            onDismiss = { showTimePicker = false }
        )
    }

    RoutineDialogShell(
        icon = Icons.Default.Notifications,
        title = "রিমাইন্ডার",
        subtitle = item.title,
        onDismiss = onDismiss,
        footer = {
            RoutineDialogFooter(
                confirmLabel = "সংরক্ষণ করো",
                onCancel = onDismiss,
                onConfirm = {
                    onSave(reminderOn, if (reminderOn) timePickerState.hour else -1, if (reminderOn) timePickerState.minute else -1)
                }
            )
        }
    ) {
        ReminderToggleSection(
            reminderOn = reminderOn,
            onToggle = { reminderOn = it },
            timeLabel = formatHourMinute(timePickerState.hour, timePickerState.minute),
            onPickTime = { showTimePicker = true },
            helperText = "প্রতিদিন এই সময়ে এই টপিকের জন্য আলাদা নোটিফিকেশন আসবে।"
        )
    }
}


@Composable
fun DailyGoalCard(goal: GoalProgress, onSetGoal: (Int) -> Unit) {
    var showGoalDialog by remember { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth(), RoundedCornerShape(14.dp), CardDefaults.cardColors(MaterialTheme.colorScheme.surface), CardDefaults.cardElevation(2.dp)) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(60.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(progress = { goal.progressPct / 100f }, modifier = Modifier.size(60.dp),
                    color = PrimaryIndigo, strokeWidth = 6.dp, trackColor = MaterialTheme.colorScheme.surfaceVariant)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("${goal.doneMinutes}", fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onSurface, fontFamily = NotoSansBengali)
                    Text("মি", fontSize = 7.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("📚 দৈনিক লক্ষ্য", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onSurface, fontFamily = NotoSansBengali)
                Text("${goal.doneMinutes} / ${goal.goalMinutes} minute", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = NotoSansBengali, modifier = Modifier.padding(top = 3.dp))
                if (goal.progressPct >= 100f) Text("🎉 লক্ষ্য পূরণ হয়েছে!", fontSize = 10.sp, color = GreenMint, fontWeight = FontWeight.ExtraBold, fontFamily = NotoSansBengali, modifier = Modifier.padding(top = 3.dp))
            }
            IconButton(onClick = { showGoalDialog = true }, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Default.Edit, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp)) }
        }
    }
    if (showGoalDialog) GoalSetDialog(goal.goalMinutes, onSet = { onSetGoal(it); showGoalDialog = false }, onDismiss = { showGoalDialog = false })
}

@Composable
private fun GoalSetDialog(current: Int, onSet: (Int) -> Unit, onDismiss: () -> Unit) {
    val options = listOf(10, 20, 30, 45, 60, 90)
    var selected by remember { mutableStateOf(current) }
    AlertDialog(onDismissRequest = onDismiss,
        title = { Text("দৈনিক লক্ষ্য নির্ধারণ", fontFamily = NotoSansBengali, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp) },
        text = {
            Column {
                Text("পড়ার লক্ষ্য বেছে নিন:", fontFamily = NotoSansBengali, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    options.chunked(3).forEach { row ->
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            row.forEach { opt -> FilterChip(selected == opt, { selected = opt }, { Text("${opt}মি", fontFamily = NotoSansBengali, fontSize = 11.sp, fontWeight = FontWeight.Bold) }) }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton({ onSet(selected) }) { Text("সেট করুন", fontFamily = NotoSansBengali, fontWeight = FontWeight.ExtraBold, color = PrimaryIndigo) } },
        dismissButton = { TextButton(onDismiss) { Text("বাতিল", fontFamily = NotoSansBengali, color = MaterialTheme.colorScheme.onSurfaceVariant) } })
}

@Composable
fun WeeklyStreakCard(streak: StreakInfo) {
    val isDark = LocalDarkMode.current.value
    Card(Modifier.fillMaxWidth(), RoundedCornerShape(14.dp), CardDefaults.cardColors(MaterialTheme.colorScheme.surface), CardDefaults.cardElevation(1.dp)) {
        Column(Modifier.padding(12.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Text("সাপ্তাহিক Streak", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onSurface, fontFamily = NotoSansBengali)
                Badge(
                    containerColor = if (isDark) Color(0xFF1C1400) else Color(0xFFFFFBEB),
                    contentColor = Amber
                ) {
                    Text("🔥 ${streak.streakDays} দিন", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, fontFamily = NotoSansBengali, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)) }
            }
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                streak.weekDays.forEach { day -> StreakDot(day, Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun StreakDot(day: StreakDay, modifier: Modifier = Modifier) {
    val isDark = LocalDarkMode.current.value
    val doneBgStart = if (isDark) Color(0xFF052E16) else Color(0xFFDCFCE7)
    val doneBgEnd   = if (isDark) Color(0xFF166534) else Color(0xFFBBF7D0)
    val bg = when {
        day.isToday -> Brush.linearGradient(listOf(PrimaryIndigo, Color(0xFF4338CA)))
        day.isDone  -> Brush.linearGradient(listOf(doneBgStart, doneBgEnd))
        else        -> Brush.linearGradient(listOf(Color(0xFF94A3B8), Color(0xFF94A3B8)))
    }
    val textColor = when {
        day.isToday -> Color.White
        day.isDone  -> if (isDark) Color(0xFF4ADE80) else Color(0xFF166534)
        else        -> Color(0xFFCBD5E1)
    }
    val icon = when { day.isToday -> if (day.isDone) "🔥" else "📍"; day.isDone -> "✓"; else -> "" }
    Column(modifier.clip(RoundedCornerShape(10.dp)).background(bg).padding(vertical = 8.dp, horizontal = 2.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(icon, fontSize = 12.sp, lineHeight = 14.sp)
        Text(day.labelBn, fontSize = 8.sp, fontWeight = FontWeight.ExtraBold, color = textColor, fontFamily = NotoSansBengali)
    }
}

@Composable
fun ExamCountdownCard(countdown: ExamCountdown, onClear: () -> Unit = {}) {
    Card(Modifier.fillMaxWidth(), RoundedCornerShape(14.dp), CardDefaults.cardColors(DeepIndigo)) {
        Column(Modifier.padding(10.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Column {
                    Text("পরীক্ষার কাউন্টডাউন ⏳", fontSize = 10.sp, color = Color.White.copy(0.55f), fontWeight = FontWeight.Bold, fontFamily = NotoSansBengali)
                    Text(countdown.examName, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = Color.White, fontFamily = NotoSansBengali)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("📅", fontSize = 24.sp)
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.White.copy(0.12f))
                            .clickable { onClear() }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text("✕", fontSize = 12.sp, color = Color.White.copy(0.7f), fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CountdownBox(countdown.days.toString(), "দিন", Modifier.weight(1f))
                CountdownBox(countdown.hours.toString().padStart(2,'0'), "ঘণ্টা", Modifier.weight(1f))
                CountdownBox(countdown.minutes.toString().padStart(2,'0'), "মিনিট", Modifier.weight(1f))
                CountdownBox(countdown.seconds.toString().padStart(2,'0'), "সেকেন্ড", Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun CountdownBox(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier.background(Color.White.copy(0.1f), RoundedCornerShape(10.dp)).border(1.dp, Color.White.copy(0.12f), RoundedCornerShape(10.dp)).padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = Color.White, fontFamily = NotoSansBengali)
        Text(label, fontSize = 9.sp, color = Color.White.copy(0.5f), fontWeight = FontWeight.Bold, fontFamily = NotoSansBengali)
    }
}

@Composable
fun SetExamCard(onSet: (String, String) -> Unit) {
    var showDialog by remember { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth().clickable { showDialog = true }, RoundedCornerShape(14.dp),
        CardDefaults.cardColors(Color(0xFFF0F4FF)), border = BorderStroke(1.dp, Color(0xFFBFDBFE))) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("📅", fontSize = 28.sp); Spacer(Modifier.width(10.dp))
            Column {
                Text("পরীক্ষার তারিখ সেট করুন", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = PrimaryIndigo, fontFamily = NotoSansBengali)
                Text("কাউন্টডাউন চালু করতে ট্যাপ করুন", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = NotoSansBengali)
            }
        }
    }
    if (showDialog) ExamDateDialog(onSet = { d, n -> onSet(d, n); showDialog = false }, onDismiss = { showDialog = false })
}

@Composable
private fun ExamDateDialog(onSet: (String, String) -> Unit, onDismiss: () -> Unit) {
    var examName by remember { mutableStateOf("") }
    var examDate by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = onDismiss,
        title = { Text("পরীক্ষার তথ্য", fontFamily = NotoSansBengali, fontWeight = FontWeight.ExtraBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(examName, { examName = it }, label = { Text("পরীক্ষার নাম", fontFamily = NotoSansBengali) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(examDate, { examDate = it }, label = { Text("তারিখ (YYYY-MM-DD)", fontFamily = NotoSansBengali) }, singleLine = true, placeholder = { Text("2025-12-31") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = { TextButton({ if (examName.isNotBlank() && examDate.isNotBlank()) onSet(examDate, examName) }, enabled = examName.isNotBlank() && examDate.isNotBlank()) { Text("সেট করুন", fontFamily = NotoSansBengali, color = PrimaryIndigo, fontWeight = FontWeight.ExtraBold) } },
        dismissButton = { TextButton(onDismiss) { Text("বাতিল", fontFamily = NotoSansBengali) } })
}

@Composable
private fun OfflineBanner() {
    Row(Modifier.fillMaxWidth().background(Color(0xFFFEF3C7)).padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("📶", fontSize = 14.sp)
        Text("অফলাইন মোড — cached data দেখাচ্ছে", fontSize = 11.sp, color = Color(0xFF92400E),
            fontWeight = FontWeight.Bold, fontFamily = NotoSansBengali)
    }
}

@Composable
private fun ErrorBanner(message: String) {
    Card(Modifier.fillMaxWidth(), RoundedCornerShape(12.dp), CardDefaults.cardColors(Color(0xFFFFF1F2))) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("⚠️", fontSize = 16.sp, modifier = Modifier.padding(end = 8.dp))
            Text(message, fontSize = 11.sp, color = Color(0xFF9F1239), fontFamily = NotoSansBengali, fontWeight = FontWeight.SemiBold)
        }
    }
}
