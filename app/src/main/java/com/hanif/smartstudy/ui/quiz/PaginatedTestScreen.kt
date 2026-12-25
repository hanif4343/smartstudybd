package com.hanif.smartstudy.ui.quiz

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hanif.smartstudy.data.model.AnswerState
import com.hanif.smartstudy.data.model.QuestionItem
import com.hanif.smartstudy.data.model.StudyMode
import com.hanif.smartstudy.data.model.User
import com.hanif.smartstudy.ui.shared.AdminFullEditDialog
import com.hanif.smartstudy.ui.shared.QuestionCard
import com.hanif.smartstudy.ui.theme.Indigo600
import com.hanif.smartstudy.ui.theme.NotoSansBengali
import com.hanif.smartstudy.viewmodel.QuizUiState
import com.hanif.smartstudy.viewmodel.QuizViewModel

private fun pgBn(n: Int): String =
    n.toString().map { if (it in '0'..'9') '০' + (it - '0') else it }.joinToString("")

/**
 * Paginated Mode — টেস্টে একবারে একটা প্রশ্ন (Next বোতামে পরেরটা)।
 *
 * পুরো লিস্ট লোড থাকলেও চলে, আবার টপিক-কুইজের মতো ৫০টা করে পেজে লোড
 * হওয়া লিস্টেও চলে — লোড হওয়া শেষ প্রশ্নে Next চাপলে পরের পেজ লোড হয়,
 * প্রথম প্রশ্নে Prev চাপলে আগের পেজের শেষ প্রশ্নে যায়।
 *
 * Answer Feedback:
 * - Immediate: ট্যাপ করলেই answerMcq → সাথে সাথে ঠিক/ভুল + ব্যাখ্যা (আগের মতো)।
 * - On Submission: ট্যাপ করলে উত্তর জমিয়ে রাখা হয় (pendingMcqSelections),
 *   ফলাফল কিছু দেখায় না; বাছা অপশনটায় শুধু নীল বর্ডার থাকে। সাবমিটে
 *   (বা টাইমার শেষে অটো-সাবমিটে) submitQuiz() সব apply করে ফলাফল দেয়।
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PaginatedTestScreen(
    viewModel: QuizViewModel,
    mode: StudyMode,
    state: QuizUiState,
    onBack: () -> Unit,
    currentUser: User?,
    onAdminEdit: ((sheet: String, rowKey: String, fields: Map<String, String>, preview: String) -> Unit)? = null,
    onAdminDelete: ((sheet: String, rowKey: String, preview: String) -> Unit)? = null
) {
    // ── QBank পত্রের ক্রম (মালিকের নির্দেশ, 2026-12-25): মূল তালিকায়
    // দেখিনি → skip → ভুল (শেষে try); সঠিকগুলো মূল তালিকায় আসবে না,
    // expand বাটনে ভরা উত্তরসহ দেখা যাবে। অন্য টেস্টে আগের মতোই সব প্রশ্ন। ──
    val allQuestions = state.questions
    val isPaperOrder = mode == StudyMode.QBANK && allQuestions.any { it.paperGroup >= 0 }
    val correctQuestions = if (isPaperOrder) allQuestions.filter { it.paperGroup == 3 } else emptyList()
    val questions = if (isPaperOrder) allQuestions.filter { it.paperGroup != 3 } else allQuestions
    var correctExpanded by remember(allQuestions.firstOrNull()?.id) { mutableStateOf(false) }
    val total = questions.size
    // মোট প্রশ্ন (পেজ-করা লিস্টে লোড হওয়ার চেয়ে বেশি হতে পারে; পত্রে সঠিকসহ মোট)
    val totalAll = if (isPaperOrder) allQuestions.size
        else if (state.totalQuestions > total) state.totalQuestions else total
    // ── FIX (মালিকের রিপোর্ট 2026-12-12: QBank-এ শেষ প্রশ্নের পর সাবমিট বাটন নেই) ──
    // QBank-এ সব প্রশ্ন একবারেই লোড হয় (goToPage() QBank মোডে no-op) — তাই "পরের
    // পেজ" বলে কিছু নেই। কিন্তু পত্রের টেস্ট totalQuestions = সব প্রশ্নের সংখ্যা
    // বসায় (যেমন ৬০–১০০); PAGE_SIZE=৫০-এর বেশি হলেই hasNextPage true হয়ে শেষ
    // প্রশ্নেও "পরের →" দেখাত, আর চাপলে goToPage() কিছুই করত না — ✅ সাবমিট
    // বাটন কখনোই আসত না। QBank মোডে hasNextPage সবসময় false।
    val hasNextPage = mode != StudyMode.QBANK && state.totalQuestions > (state.currentPage + 1) * QuizViewModel.PAGE_SIZE && total > 0
    val hasPrevPage = state.currentPage > 0
    // আগের পেজে ফিরলে সেই পেজের শেষ প্রশ্ন থেকে শুরু হবে
    var goToLastOfPage by remember { mutableStateOf(false) }
    // ── Item 5: সাবমিট না করে স্ক্রিন থেকে সরে গেলে (ট্যাব বদল/নেভিগেশন) পত্রের
    // টেস্টের "এখন পর্যন্ত" ফলাফল হিস্ট্রিতে সেভ হয় (সাবমিট/রেজাল্ট দেখা থাকলে
    // recordUnsubmittedPaperResult() নিজেই কিছু করে না) ──
    DisposableEffect(Unit) {
        onDispose { viewModel.recordUnsubmittedPaperResult() }
    }
    // ── Item 6: ফিরে এলে একই প্রশ্ন থেকে শুরু — ট্যাব বদলে স্ক্রিন dispose হলেও
    // VM-এ জমানো অবস্থান থেকে idx বসে। আগের পেজে ফিরলে (goToLastOfPage) আগের
    // নিয়মেই সেই পেজের শেষ প্রশ্ন; প্রশ্ন-সেট বদলালে (নতুন টেস্ট) 0 থেকে। ──
    val testPosKey = "${questions.firstOrNull()?.id}|${state.currentPage}"
    // প্রশ্ন-সেট/পেজ বদলালে idx নতুন করে বসে
    var idx by remember(questions.firstOrNull()?.id, state.currentPage) {
        mutableStateOf(
            if (goToLastOfPage) (total - 1).coerceAtLeast(0)
            else viewModel.restoreTestPosition(testPosKey).coerceIn(0, (total - 1).coerceAtLeast(0))
        )
    }
    LaunchedEffect(idx, testPosKey) { viewModel.saveTestPosition(testPosKey, idx) }
    LaunchedEffect(questions.firstOrNull()?.id, state.currentPage) { goToLastOfPage = false }
    // সব প্রশ্নের মধ্যে বর্তমান অবস্থান (পেজ-করা লিস্টে পেজের আগেরগুলোসহ)
    val globalIdx = if (state.totalQuestions > total) state.currentPage * QuizViewModel.PAGE_SIZE + idx.coerceIn(0, (total - 1).coerceAtLeast(0))
                    else idx.coerceIn(0, (total - 1).coerceAtLeast(0))
    var showSubmitDialog by remember { mutableStateOf(false) }
    var reportIdx by remember { mutableStateOf(-1) }
    val isOnSubmit = state.answerFeedback == "on_submit"
    val safeIdx = idx.coerceIn(0, (total - 1).coerceAtLeast(0))
    val q: QuestionItem? = questions.getOrNull(safeIdx)
    // ViewModel-এর আসল index (সঠিক লুকানো থাকায় মূল তালিকার index মেলে না)
    val realIdx = if (q == null) safeIdx
        else state.questions.indexOfFirst { it.sourceKey() == q.sourceKey() }
            .takeIf { it >= 0 } ?: safeIdx
    // প্রশ্নটা চোখে দেখা হলো — উত্তর না দিয়ে এগিয়ে গেলে পরের বার "skip" দলে আসবে
    LaunchedEffect(q?.id) {
        if (isPaperOrder && q != null && q.paperGroup in 0..2) {
            viewModel.markPaperSeen(listOf(q.id))
        }
    }
    // ── PERF: আগে প্রতি recomposition-এ (১-সেকেন্ডের টাইমার টিকেও) O(n·m)
    // গোনা হতো — এখন প্রশ্ন/pending বদলালেই শুধু একবার গোনা হয়। ──
    val answeredCount = remember(allQuestions, state.pendingMcqSelections) {
        val stateById = allQuestions.associate { it.id to it.answerState }
        stateById.values.count { it !is AnswerState.Unanswered } +
            state.pendingMcqSelections.keys.count { id -> stateById[id] is AnswerState.Unanswered }
    }
    val unansweredCount = (totalAll - answeredCount).coerceAtLeast(0)

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            state.navPath.subTopic ?: state.navPath.subject ?: "টেস্ট",
                            fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, fontFamily = NotoSansBengali
                        )
                        Text(
                            if (isPaperOrder)
                                "${pgBn((globalIdx + 1).coerceAtMost(total.coerceAtLeast(1)))}/${pgBn(total)}  •  উত্তর দেওয়া ${pgBn(answeredCount)}/${pgBn(totalAll)}টি" +
                                    if (correctQuestions.isNotEmpty()) "  •  সঠিক ${pgBn(correctQuestions.size)}টি আলাদা" else ""
                            else
                                "${pgBn(globalIdx + 1)}/${pgBn(totalAll)}  •  উত্তর দেওয়া ${pgBn(answeredCount)}টি",
                            fontSize = 11.sp, fontFamily = NotoSansBengali,
                            color = MaterialTheme.colorScheme.onSurface.copy(0.6f)
                        )
                    }
                },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, null) } },
                actions = {
                    // ── এই পেজের ☰ মেনু: Pagination/Scroll বদলানো (মালিকের
                    // নির্দেশ 2026-12-17 — মূল মেনু নয়)। Scroll বাছলেই চলমান
                    // টেস্ট স্ক্রল ধরনে ফিরে যায়, উত্তর/টাইমার হারায় না। ──
                    var pageMenuOpen by remember { mutableStateOf(false) }
                    var adminEditOpen by remember { mutableStateOf(false) }
                    if (adminEditOpen && q != null) {
                        AdminFullEditDialog(
                            item = q,
                            onDismiss = { adminEditOpen = false },
                            onAdminEdit = onAdminEdit,
                            onAdminDelete = onAdminDelete
                        )
                    }
                    Box {
                        IconButton(onClick = { pageMenuOpen = true }) {
                            Icon(Icons.Default.Menu, contentDescription = "পেজের মেনু")
                        }
                        DropdownMenu(expanded = pageMenuOpen, onDismissRequest = { pageMenuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text("✓ 📄 Pagination — একবারে একটা প্রশ্ন", fontFamily = NotoSansBengali, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) },
                                onClick = { pageMenuOpen = false }
                            )
                            // Admin power — শুধু Admin/মালিক (profile Student হলেও
                            // canSwitchClass নম্বর-hash দিয়ে চেনে), সবার জন্য নয়
                            if (currentUser?.canSwitchClass() == true && onAdminEdit != null && q != null) {
                                DropdownMenuItem(
                                    text = { Text("✎ Edit — বর্তমান প্রশ্ন (Admin)", fontFamily = NotoSansBengali, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) },
                                    onClick = { pageMenuOpen = false; adminEditOpen = true }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("　📜 Scroll — সব প্রশ্ন স্ক্রলে", fontFamily = NotoSansBengali, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) },
                                onClick = { pageMenuOpen = false; viewModel.setQuestionPresentationMode("scroll") }
                            )
                        }
                    }
                    // ── NAV-FIX: টাইমার আলাদা Flow থেকে এখানেই পড়া হয় —
                    // শুধু এই ঘড়ির লেখাটা প্রতি সেকেন্ডে আবার আঁকে, পুরো টেস্ট স্ক্রিন নয় ──
                    val timerSec by viewModel.timerSecFlow.collectAsState()
                    Text(
                        "%d:%02d".format(timerSec / 60, timerSec % 60),
                        fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, fontFamily = NotoSansBengali,
                        color = if (timerSec <= 60) Color(0xFFDC2626) else Indigo600,
                        modifier = Modifier.padding(end = 14.dp)
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
            )
        },
        bottomBar = {
            Surface(shadowElevation = 8.dp, color = MaterialTheme.colorScheme.surface) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            if (safeIdx > 0) idx = safeIdx - 1
                            else if (hasPrevPage) { goToLastOfPage = true; viewModel.goToPage(state.currentPage - 1) }
                        },
                        enabled = safeIdx > 0 || hasPrevPage,
                        shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f)
                    ) { Text("← আগের", fontFamily = NotoSansBengali, fontWeight = FontWeight.Bold, fontSize = 13.sp) }
                    // Submit শুধু শেষ প্রশ্নে Next-এর জায়গায় — অন্য কোথাও নয়
                    // (মালিকের নির্দেশ, 2026-12-25; ভুলে চাপ এড়াতে)
                    Button(
                        onClick = {
                            if (total > 0 && safeIdx < total - 1) idx = safeIdx + 1
                            else if (hasNextPage) viewModel.goToPage(state.currentPage + 1)
                            else showSubmitDialog = true
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Indigo600),
                        modifier = Modifier.weight(1.4f)
                    ) {
                        Text(
                            if (total > 0 && (safeIdx < total - 1 || hasNextPage)) "পরের →" else "✅ সাবমিট",
                            fontFamily = NotoSansBengali, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp
                        )
                    }
                }
            }
        }
    ) { padding ->
        if (q == null) {
            Column(
                Modifier.fillMaxSize().padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    if (correctQuestions.isNotEmpty())
                        "🎉 সব প্রশ্নের সঠিক উত্তর দেওয়া হয়ে গেছে — নিচে expand করে ভরা উত্তরসহ দেখুন, শেষে Submit করুন।"
                    else "প্রশ্ন পাওয়া যায়নি",
                    fontFamily = NotoSansBengali, fontSize = 14.sp, fontWeight = FontWeight.Bold
                )
                CorrectExpandSection(
                    correctQuestions = correctQuestions,
                    expanded = correctExpanded,
                    onToggle = { correctExpanded = !correctExpanded },
                    mode = mode,
                    totalCount = totalAll,
                    currentUser = currentUser,
                    isAdmin = state.isAdmin,
                    viewModel = viewModel,
                    onAdminEdit = onAdminEdit,
                    onAdminDelete = onAdminDelete
                )
            }
            return@Scaffold
        }
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            LinearProgressIndicator(
                progress = { (globalIdx + 1) / (if (isPaperOrder) total.coerceAtLeast(1) else totalAll).toFloat() },
                modifier = Modifier.fillMaxWidth().height(6.dp),
                color = Indigo600
            )
            if (isOnSubmit) {
                Text(
                    "On Submission মোড: উত্তর দিলে এখনই ফলাফল দেখাবে না — সব শেষে সাবমিট করলে ফলাফল আসবে।",
                    fontSize = 11.sp, fontFamily = NotoSansBengali,
                    color = MaterialTheme.colorScheme.onSurface.copy(0.6f), lineHeight = 16.sp
                )
            }
            val pendingSel = if (isOnSubmit) (state.pendingMcqSelections[q.id] ?: 0) else 0
            QuestionCard(
                index = globalIdx,
                item = q,
                mode = mode,
                totalCount = totalAll,
                // টেকনিক (+) ব্যাখ্যার নিচে থাকবে (মালিকের নির্দেশ, 2026-12-25)
                allowAddContent = true,
                onMcqAnswer = { opt ->
                    if (isOnSubmit) viewModel.setPendingMcqAnswer(q.id, opt)
                    else viewModel.answerMcq(realIdx, opt)
                },
                onWritten = { _ -> 0 },
                onBookmark = { viewModel.toggleBookmark(q.id) },
                onReport = { reportIdx = realIdx },
                currentUser = currentUser,
                isAdminOverride = state.isAdmin,
                onAdminEdit = onAdminEdit,
                onAdminDelete = onAdminDelete,
                // ── Paginated MCQ-তে অপশন চাপলেই DB-ব্যাখ্যা থাকলে সেটাই অটো-খুলবে
                // (autoOpen চালু), কিন্তু AI ব্যাখ্যা নিজে থেকে লোড হবে না — মালিকের
                // নির্দেশ 2026-12-15: সব ব্যাখ্যা ভরাট শেষ, AI শুধু "ব্যাখ্যা দেখুন"
                // বাটন manual press করলেই আসবে (QuestionListScreen-এর মতোই wire করা)।
                // On Submission মোডে উত্তর apply না হওয়া পর্যন্ত কিছু খুলবে না। ──
                onRequestAiExplanation = { question, answer, subjectTopic, options ->
                    viewModel.explainQuestionWithAi(question, answer, subjectTopic, options)
                },
                autoOpenExplanationOnAnswer = true,
                // On Submission-এ বাছা অপশনটা নীল বর্ডারে দেখানো হয় (উত্তর না খুলে)
                kbOption = pendingSel
            )
            // সঠিক expand শুধু সব চেষ্টা শেষে — ভুলের list-এর শেষ প্রশ্নে
            // পৌঁছলেই আসবে, তার আগে নয় (মালিকের নির্দেশ, 2026-12-25)
            if (safeIdx >= total - 1) CorrectExpandSection(
                correctQuestions = correctQuestions,
                expanded = correctExpanded,
                onToggle = { correctExpanded = !correctExpanded },
                mode = mode,
                totalCount = totalAll,
                currentUser = currentUser,
                isAdmin = state.isAdmin,
                viewModel = viewModel,
                onAdminEdit = onAdminEdit,
                onAdminDelete = onAdminDelete
            )
        }
    }

    if (showSubmitDialog) {
        AlertDialog(
            onDismissRequest = { showSubmitDialog = false },
            title = { Text("সাবমিট করবেন?", fontFamily = NotoSansBengali, fontWeight = FontWeight.ExtraBold) },
            text = {
                Text(
                    if (unansweredCount > 0) "${pgBn(unansweredCount)}টি প্রশ্নের উত্তর এখনো বাকি — সেগুলো স্কিপ হিসেবে ধরা হবে।"
                    else "সব প্রশ্নের উত্তর দেওয়া হয়েছে।",
                    fontFamily = NotoSansBengali
                )
            },
            confirmButton = {
                Button(
                    onClick = { showSubmitDialog = false; viewModel.submitQuiz() },
                    colors = ButtonDefaults.buttonColors(containerColor = Indigo600)
                ) { Text("সাবমিট করুন", fontFamily = NotoSansBengali, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showSubmitDialog = false }) {
                    Text("পরে", fontFamily = NotoSansBengali)
                }
            }
        )
    }

    if (reportIdx >= 0) {
        AlertDialog(
            onDismissRequest = { reportIdx = -1 },
            title = { Text("প্রশ্নে সমস্যা জানান", fontFamily = NotoSansBengali, fontWeight = FontWeight.ExtraBold) },
            text = { Text("কী সমস্যা আছে এই প্রশ্নে?", fontFamily = NotoSansBengali) },
            confirmButton = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("ভুল উত্তর", "ভুল প্রশ্ন", "অন্যান্য").forEach { issue ->
                        Button(
                            onClick = { viewModel.reportQuestion(reportIdx, issue); reportIdx = -1 },
                            colors = ButtonDefaults.buttonColors(containerColor = Indigo600),
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(issue, fontFamily = NotoSansBengali) }
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { reportIdx = -1 }) { Text("বাতিল", fontFamily = NotoSansBengali) }
            }
        )
    }
}


/** সঠিক উত্তর দেওয়া প্রশ্ন — মূল তালিকায় আসে না, expand বাটনে ভরা উত্তরসহ
 *  দেখা যায় (মালিকের নির্দেশ, 2026-12-25)। উত্তর আবার দেওয়া যায় না। */
@Composable
private fun CorrectExpandSection(
    correctQuestions: List<QuestionItem>,
    expanded: Boolean,
    onToggle: () -> Unit,
    mode: StudyMode,
    totalCount: Int,
    currentUser: User?,
    isAdmin: Boolean,
    viewModel: QuizViewModel,
    onAdminEdit: ((sheet: String, rowKey: String, fields: Map<String, String>, preview: String) -> Unit)?,
    onAdminDelete: ((sheet: String, rowKey: String, preview: String) -> Unit)?
) {
    if (correctQuestions.isEmpty()) return
    OutlinedButton(
        onClick = onToggle,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            "✅ সঠিক উত্তর দেওয়া ${pgBn(correctQuestions.size)}টি প্রশ্ন " +
                if (expanded) "লুকান ▴" else "দেখুন ▾",
            fontFamily = NotoSansBengali, fontWeight = FontWeight.Bold, fontSize = 13.sp
        )
    }
    if (expanded) {
        correctQuestions.forEachIndexed { i, cq ->
            QuestionCard(
                index = i,
                item = cq,
                mode = mode,
                totalCount = totalCount,
                allowAddContent = false,
                onMcqAnswer = { },
                onWritten = { _ -> 0 },
                onBookmark = { viewModel.toggleBookmark(cq.id) },
                onReport = { },
                currentUser = currentUser,
                isAdminOverride = isAdmin,
                onAdminEdit = onAdminEdit,
                onAdminDelete = onAdminDelete,
                onRequestAiExplanation = { question, answer, subjectTopic, options ->
                    viewModel.explainQuestionWithAi(question, answer, subjectTopic, options)
                },
                autoOpenExplanationOnAnswer = false
            )
        }
    }
}
