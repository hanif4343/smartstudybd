package com.hanif.smartstudy.ui.shared

import android.net.Uri
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.zIndex
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.*
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import coil.compose.AsyncImage
import com.hanif.smartstudy.data.local.LocalTechniqueStore
import com.hanif.smartstudy.data.local.LocalTechniqueLinkStore
import com.hanif.smartstudy.data.model.*
import com.hanif.smartstudy.data.remote.FirebaseDataService
import com.hanif.smartstudy.data.remote.CdnImageUploadService
import com.hanif.smartstudy.ui.components.RichContentText
import com.hanif.smartstudy.data.remote.ApiResult
import com.hanif.smartstudy.ui.theme.LocalDarkMode
import com.hanif.smartstudy.ui.theme.NotoSansBengali
import com.hanif.smartstudy.ui.theme.NordicSage
import com.hanif.smartstudy.ui.theme.NordicSageTint
import com.hanif.smartstudy.ui.theme.NordicBlue
import com.hanif.smartstudy.ui.theme.NordicBlueTint
import com.hanif.smartstudy.ui.theme.NordicClay
import com.hanif.smartstudy.ui.theme.NordicClayTint
import com.hanif.smartstudy.ui.theme.NordicInk
import com.hanif.smartstudy.ui.theme.NordicMuted
import kotlinx.coroutines.launch
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import com.hanif.smartstudy.data.local.TechniqueDraft
import com.hanif.smartstudy.data.local.TechniqueDraftStore
import com.hanif.smartstudy.data.local.TechniqueTagStore
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.ClickableText
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle

val Indigo600   = Color(0xFF4F46E5)
val DeepIndigo  = Color(0xFF1E1B4B)
val GreenOk     = Color(0xFF10B981)
val RedWrong    = Color(0xFFEF4444)
val AmberWarn   = Color(0xFFF59E0B)
val OrangeTech  = Color(0xFFF97316)
// Legacy light-only constants — use AppColors composable for theme-aware colors
val SlateText   = Color(0xFF1E293B)
val MutedText   = Color(0xFF64748B)
val CardBg      = Color(0xFFFFFFFF)
val SlateLight  = Color(0xFFF8FAFC)

// ── Theme-aware color helpers (dark mode safe) ─────────────────
object AppColors {
    val slateText: Color @Composable get() = MaterialTheme.colorScheme.onSurface
    val mutedText: Color @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant
    val cardBg: Color    @Composable get() = MaterialTheme.colorScheme.surface
}

// ── ছোট পিল বাটন — প্রশ্ন/অপশন/উত্তর এর পাশে admin edit bar-এ ব্যবহৃত ──
@Composable
fun AdminEditPillButton(label: String, bg: Color, fg: Color, border: Color, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape   = RoundedCornerShape(6.dp),
        color   = bg,
        border  = BorderStroke(1.dp, border)
    ) {
        Text(
            label,
            modifier   = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            fontSize   = 10.sp,
            fontWeight = FontWeight.Bold,
            color      = fg,
            fontFamily = NotoSansBengali
        )
    }
}

// ── উত্তর/ব্যাখ্যা/টেকনিক বক্সের ভেতরে ছোট ✎ আইকন (top-right) ──
@Composable
fun AdminBoxEditIcon(tint: Color, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(20.dp)) {
        Icon(Icons.Default.Edit, null, tint = tint, modifier = Modifier.size(13.dp))
    }
}

// ── "পড়া হয়েছে" চেকমার্ক — এখন উপরের আইকন-রো তে না থেকে, উত্তর বক্সের
//    হেডারে এডিট বাটনের পাশে বসে (Admin edit icon-এর চেয়ে একটু বড়, যাতে
//    সহজে চোখে পড়ে ও চাপা যায়)। ক্লিক করলে টিক টগল হয়, তালিকার নিচে চলে যাবে ──
@Composable
fun StudyDoneCheckIcon(done: Boolean, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(56.dp)) {
        Icon(
            if (done) Icons.Filled.CheckCircle else Icons.Outlined.CheckCircle,
            contentDescription = if (done) "পড়া হয়েছে" else "পড়া হয়েছে চিহ্নিত করো",
            tint     = if (done) GreenOk else Color(0xFFCBD5E1),
            modifier = Modifier.size(40.dp)
        )
    }
}

@Composable
fun TimerBar(
    timerSec  : Int,
    totalSec  : Int,
    modifier  : Modifier = Modifier,
    // ── showTopRow = false হলে উপরের "N/M উত্তর + টাইমার" সারি বাদ — শুধু
    // ৫dp সময়-প্রগ্রেস বার দেখায় (সাবমিট বারের ওপরে বসানোর জন্য) ──
    showTopRow : Boolean = true,
    // ── ডিফল্ট আচরণ অপরিবর্তিত (⏱ আইকন) — কোনো caller override না করলে আগের
    // মতোই দেখাবে। QuestionListScreen.kt-এ এটাকে "২/২২ উত্তর" টেক্সট দিয়ে
    // replace করা হয়েছে, ঘড়ি আইকন সরিয়ে ──
    leadingContent : @Composable () -> Unit = { Text("⏱", fontSize = 14.sp) }
) {
    val pct     = if (totalSec > 0) timerSec.toFloat() / totalSec else 0f
    val animPct by animateFloatAsState(pct, tween(800), label = "timer")
    val color   = when {
        pct > 0.5f -> GreenOk
        pct > 0.2f -> AmberWarn
        else       -> RedWrong
    }
    val m = timerSec / 60
    val s = timerSec % 60

    Column(modifier = modifier) {
        if (showTopRow) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                leadingContent()
                Text(
                    text       = "%d:%02d".format(m, s),
                    fontSize   = 13.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color      = color,
                    fontFamily = NotoSansBengali
                )
            }
        }
        Box(
            Modifier.fillMaxWidth().height(5.dp).background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Box(
                Modifier
                    .fillMaxWidth(animPct)
                    .fillMaxHeight()
                    .background(Brush.horizontalGradient(listOf(color, color.copy(alpha = 0.7f))))
            )
        }
    }
}

@Composable
fun ReadingProgressBar(current: Int, total: Int, modifier: Modifier = Modifier) {
    val pct     = if (total > 0) current.toFloat() / total else 0f
    val animPct by animateFloatAsState(pct, tween(300), label = "readProg")
    Box(modifier.fillMaxWidth().height(4.dp).background(MaterialTheme.colorScheme.surfaceVariant)) {
        Box(
            Modifier.fillMaxWidth(animPct).fillMaxHeight()
                .background(Brush.horizontalGradient(listOf(Indigo600, Color(0xFF818CF8))))
        )
    }
}

// ── UX ফিক্স: প্রশ্নের ইনলাইন সিরিয়াল নাম্বার বাংলা সংখ্যায় দেখানোর জন্য ("১." "২." ইত্যাদি) ──
private fun toBengaliNumber(n: Int): String {
    val bnDigits = charArrayOf('০', '১', '২', '৩', '৪', '৫', '৬', '৭', '৮', '৯')
    return n.toString().map { c -> if (c.isDigit()) bnDigits[c - '0'] else c }.joinToString("")
}

/** ছোট্ট রঙিন Google "G" আইকন — ছবি/ফাইল ছাড়া, Canvas-এ আঁকা (লাল-হলুদ-সবুজ-নীল চাপ + নীল দাগ) */
@Composable
fun GoogleGIcon(modifier: Modifier = Modifier) {
    androidx.compose.foundation.Canvas(modifier) {
        val sw = size.minDimension * 0.20f
        val inset = sw / 2f
        val arcSize = androidx.compose.ui.geometry.Size(size.width - sw, size.height - sw)
        val tl = androidx.compose.ui.geometry.Offset(inset, inset)
        val st = androidx.compose.ui.graphics.drawscope.Stroke(width = sw)
        fun arc(c: Color, start: Float, sweep: Float) =
            drawArc(c, start, sweep, false, tl, arcSize, style = st)
        arc(Color(0xFFEA4335), 215f, 100f)   // লাল (উপরে)
        arc(Color(0xFFFBBC05), 135f, 82f)    // হলুদ (বামে)
        arc(Color(0xFF34A853), 50f, 87f)     // সবুজ (নিচে)
        arc(Color(0xFF4285F4), 0f, 52f)      // নীল (ডানে-নিচে)
        // ডান দিকের নীল আড়াআড়ি দাগ
        drawLine(
            Color(0xFF4285F4),
            start = androidx.compose.ui.geometry.Offset(size.width * 0.50f, size.height * 0.50f),
            end   = androidx.compose.ui.geometry.Offset(size.width - inset * 0.2f, size.height * 0.50f),
            strokeWidth = sw
        )
    }
}

@Composable
fun QuestionCard(
    index          : Int,
    item           : QuestionItem,
    mode           : StudyMode,
    totalCount     : Int       = 0,
    onMcqAnswer    : (Int) -> Unit,
    onWritten      : (String) -> Int,
    onWrittenDraft : (String) -> Unit = {},
    // ── Model Test-এর Written প্রশ্নে: টাইপ করার বদলে "উত্তর দেখুন" + ঠিক/ভুল বাটন ──
    isModelTest        : Boolean = false,
    onWrittenSelfGrade : (Boolean) -> Unit = {},
    onBookmark     : () -> Unit,
    onStudyDone    : () -> Unit = {},
    onReport       : () -> Unit,
    // ── Study রিকল-টাইপিং মোড: ⌨️ আইকন টগল চালু থাকলে টাইপ-বক্সে উত্তর
    //    লিখে Enter চাপলে আসল উত্তর দেখা যায়, তারপর ঠিক/ভুল বেছে Enter
    //    চাপলেই পরের প্রশ্নের টাইপ-বক্সে কার্সর চলে যায়। টগল বন্ধ থাকলে
    //    সবকিছু আগের মতোই (normal) কাজ করবে। ──
    answerFocusRequester : FocusRequester? = null,
    onRecallGraded       : (Boolean) -> Unit = {},
    studyRecallMode      : Boolean = false,
    // ── ⌨️ রিকল-টাইপিং মোডে Enter না চেপে একটা একটা করে টাইপ করার সময়ও
    //    প্রতিটা কি-স্ট্রোকে প্যারেন্ট স্ক্রিনকে জানানো হয় — এতে প্যারেন্টে
    //    বসানো "সাবমিট" বাটন (নিচের ফ্লোটিং বার) যেকোনো সময় বর্তমান খসড়া
    //    উত্তর নিয়ে AI দিয়ে ম্যাচ করাতে পারে, Enter চাপার অপেক্ষা করতে হয় না। ──
    onRecallDraftChange  : (String) -> Unit = {},
    // ── ⌨️ রিকল-টাইপিং মোডে Written উত্তর AI দিয়ে অটো-চেক করার জন্য —
    //    Settings-এ সেভ করা key দিয়ে Groq→Mistral→Cerebras→Gemini ক্রমে চেষ্টা হয়।
    //    null রিটার্ন করলে (কোনো key নেই / সব ব্যর্থ) সাথে সাথেই ম্যানুয়াল
    //    ঠিক/ভুল বাটনে ফলব্যাক করে — parameter না দিলে আচরণ আগের মতোই থাকবে।
    onAiGradeWritten     : (suspend (question: String, correctAnswer: String, userAnswer: String) -> Boolean?)? = null,
    currentUser    : User?     = null,
    // QBank/Quiz স্ক্রিনের নিজের isAdmin ফ্ল্যাগ — currentUser stale/null হলেও
    // অ্যাডমিনের ✎ edit বাটন যেন QBank MCQ কার্ডেও আসে (মালিকের নির্দেশ)
    isAdminOverride: Boolean   = false,
    onAdminRefresh : (() -> Unit)? = null,
    onAdminEdit    : ((sheet: String, rowKey: String, fields: Map<String, String>, preview: String) -> Unit)? = null,
    onAdminDelete  : ((sheet: String, rowKey: String, preview: String) -> Unit)? = null,
    // ── প্রশ্নের বর্তমান Subject/Topic ছোট করে দেখানো + দুইটা আলাদা Expand
    // বাটন দিয়ে দ্রুত move করার শর্টকাট — Subject অংশে ট্যাপ করলে Subject
    // dropdown সরাসরি খোলে, Topic অংশে ট্যাপ করলে Topic dropdown সরাসরি খোলে
    // (দুই ট্যাপের বদলে এক ট্যাপেই কাজ হয়ে যায়)। parent-কে শুধু জানায় কোন
    // dropdown খুলতে হবে, picker (AdminMoveQuestionsPickerDialog) নিজে
    // এখানে বানানো হয় না। null থাকলে (student view / non-admin) এই রো-ই
    // দেখা যাবে না। পুরো সেগমেন্ট (আইকন+টেক্সট+চেভরন) ট্যাপযোগ্য — ছোট
    // চেভরন আইকনে নির্ভুলভাবে আঙুল রাখতে হবে না। ──
    onMoveSubject : (() -> Unit)? = null,
    onMoveTopic   : (() -> Unit)? = null,
    // ── "প্রশ্ন" এডিট করার সময় "🔄 Regenerate" বাটন দিয়ে AI দিয়ে ৪টা অপশন + সঠিক
    // উত্তর আবার জেনারেট করা — শুধু AdminFieldEditDialog-এ পাস-থ্রু হয়, null থাকলে
    // বাটনটাই দেখা যাবে না (আগের আচরণ অপরিবর্তিত থাকে) ──
    onRegenerateOptions: (suspend (String) -> com.hanif.smartstudy.data.remote.RegeneratedMcq?)? = null,
    // ── 🤖 প্রশ্ন-ভিত্তিক ভয়েস AI চ্যাট বাটন — Quiz/QBank/Study তিনটাতেই দেখা যায়।
    // null থাকলে বাটনটাই রেন্ডার হয় না (যেমন ChallengeExamScreen-এ এখনো ব্যবহার হয়নি)। ──
    onAskAi        : (() -> Unit)? = null,
    // ── UX ফিচার: AI ব্যাখ্যা কখনো অটো-লোড হয় না (মালিকের নির্দেশ 2026-12-15:
    // সব ব্যাখ্যা ভরাট শেষ, AI দরকার হলে শুধু manual press-এ আসবে) — "ব্যাখ্যা দেখুন"
    // বাটন চাপলেই, DB-তে ব্যাখ্যা না থাকলে, AI কল হয় (দেখো
    // QuizViewModel.explainQuestionWithAi()/WrittenAnswerAiService.explainQuestion())।
    // null থাকলে (API key সেট নেই, বা এই স্ক্রিনে এখনো wire করা হয়নি) কিছুই দেখাবে না। ──
    onRequestAiExplanation: (suspend (question: String, answer: String, subjectTopic: String, options: List<String>) -> String?)? = null,
    // ── Paginated Mode: অপশন চাপলেই DB-ব্যাখ্যা থাকলে সেটাই অটো-খুলবে, কিন্তু
    // AI ব্যাখ্যা কখনো নিজে থেকে লোড হবে না (মালিকের নির্দেশ 2026-12-15) — DB-তে
    // ব্যাখ্যা না থাকলে "ব্যাখ্যা দেখুন" বাটন চাপলেই শুধু AI কল হবে। Continuous
    // Scroll-এও (false) একই নিয়ম: AI শুধু বাটন চাপলেই আসে। কৌশল (technique)
    // আগের মতোই উত্তর দিলেই showAnswerBox-এ অটো-খোলা দেখায় — এখানে আলাদা কিছু লাগে না। ──
    autoOpenExplanationOnAnswer: Boolean = false,
    studyRevealMode: Boolean = false,
    // ── এক্সটার্নাল কিবোর্ড: ↑/↓-এ বাছা অপশন (০ = কিছু না) আর Ctrl+T-তে টেকনিক-যোগ ডায়ালগ খোলার সিগন্যাল ──
    kbOption       : Int = 0,
    openTechniqueSignal: Boolean = false,
    onTechniqueSignalConsumed: () -> Unit = {},
    // ── Ctrl+E — এডিট মেনু (প্রশ্ন/অপশন/উত্তর...) কিবোর্ড থেকে খোলা (শুধু admin) ──
    openEditMenuSignal: Boolean = false,
    onEditMenuConsumed: () -> Unit = {},
    // ── FIX (মালিকের নির্দেশ 2026-12-12: টেস্টে নতুন কনটেন্ট যোগ দরকার নেই) —
    // false হলে কৌশল/ব্যাখ্যা পড়া যাবে, কিন্তু "+" যোগ বাটন আসবে না। Study (পড়া)
    // মোডে true থাকে, তাই সেখানে যোগ করা যায়। ──
    allowAddContent: Boolean = true,
    modifier       : Modifier = Modifier
) {
    // মালিকের profile Student হলেও canSwitchClass (নম্বর-hash) দিয়ে চেনা যায় —
    // Admin power শুধু Admin/মালিকের জন্যই খুলবে, সবার জন্য নয় (2026-12-25)
    val isAdminUser = isAdminOverride || currentUser?.canSwitchClass() == true
    // ── Study Nav Phase 2: Study মোডে রিডার সেটিংস (ফন্ট/স্পেসিং/থিম/উইডথ) প্রযোজ্য ──
    val readerCtx = androidx.compose.ui.platform.LocalContext.current
    val reader: StudyReaderSettings? = if (mode == StudyMode.STUDY) {
        remember { StudyReaderStore.init(readerCtx) }
        StudyReaderStore.settings
    } else null
    var activeEditField by remember { mutableStateOf<String?>(null) }
    var showEditMenu    by remember { mutableStateOf(false) }   // ✎ আইকনের ড্রপডাউন (admin)
    val editMenuFirstFocus = remember { FocusRequester() }
    LaunchedEffect(openEditMenuSignal) {
        if (openEditMenuSignal) { if (isAdminUser) showEditMenu = true; onEditMenuConsumed() }
    }
    // মেনু খুললে প্রথম আইটেমে ফোকাস — তারপর ↑/↓ দিয়ে সরানো, Enter দিয়ে বাছা, Esc দিয়ে বন্ধ
    LaunchedEffect(showEditMenu) {
        if (showEditMenu) { kotlinx.coroutines.delay(120); runCatching { editMenuFirstFocus.requestFocus() } }
    }
    // ── UX ফিচার: AI ব্যাখ্যা — কখনো অটো-লোড হয় না। "ব্যাখ্যা দেখুন" বাটন
    // চাপলেই আসে — DB-তে ব্যাখ্যা থাকলে DB-রটা, না থাকলে AI (নিচে LaunchedEffect
    // দেখো); item.id বদলালে (পরের প্রশ্নে গেলে) রিসেট হয়ে যায়।
    // scope = coroutineScope, যেহেতু suspend ফাংশন কল করতে হবে LaunchedEffect-এর
    // ভেতরে ──
    var aiExplanation by remember(item.id) { mutableStateOf<String?>(null) }
    var isLoadingAiExplanation by remember(item.id) { mutableStateOf(false) }
    var aiExplanationFailed by remember(item.id) { mutableStateOf(false) }
    // AI key এই ফোনে বসানো নেই (চেইন চালালেই সাথে সাথে ব্যর্থ হতো) — আলাদা বার্তা
    var aiNoKey by remember(item.id) { mutableStateOf(false) }
    // DB-তে ব্যাখ্যা থাকুক বা না থাকুক, AI শুধু "ব্যাখ্যা দেখুন" চাপলেই আসে —
    // aiRequested=true হয় শুধু বাটন চাপলে (DB-ব্যাখ্যা না থাকলে)।
    // retry চাপলে aiAttempt বাড়ে (LaunchedEffect আবার চলে)।
    var aiRequested by remember(item.id) { mutableStateOf(false) }
    var aiAttempt   by remember(item.id) { mutableStateOf(0) }
    // ── "ব্যাখ্যা দেখুন" বাটন চাপা হয়েছে কি না — চাপলেই DB-ব্যাখ্যা (থাকলে)
    // দেখায়, না থাকলে AI লোড করে ──
    var explanationRequested by remember(item.id) { mutableStateOf(false) }
    // ── Admin: AI ব্যাখ্যা এক ক্লিকে (বা হালকা এডিট করে) ডাটাবেজে (Sheet) সেভ — অটো নয়,
    // শুধু Admin ক্লিক করলেই। একবার সেভ হলে সেটা সাধারণ DB ব্যাখ্যা হয়ে যায় (সবাই দেখে),
    // তখন আর AI কল লাগে না ──
    var aiSavedToDb     by remember(item.id) { mutableStateOf(false) }
    var showAiEditDialog by remember(item.id) { mutableStateOf(false) }

    Card(
        modifier  = modifier.fillMaxWidth(),
        shape     = RoundedCornerShape(16.dp),
        colors    = CardDefaults.cardColors(
            containerColor = reader?.bgColor() ?: MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(2.dp)
    ) {
        Column(
            Modifier.padding(
                horizontal = 12.dp + (reader?.width?.extraPadding ?: 0.dp),
                vertical   = 12.dp
            )
        ) {
            // ── _studyNoQ logic — index.html এর মতো ──
            // Study mode এ প্রশ্ন না থাকলে explanation/answer কেই প্রশ্ন হিসেবে দেখাবে
            // (links সহ — PDF/image/video সব render হবে)
            // (TTS speak বাটনের জন্য আইকন রো-এর আগেই হিসেব করে নেওয়া হলো)
            val studyNoQ = mode == StudyMode.STUDY && item.question.isBlank()
            val displayQuestion = if (studyNoQ) (item.explanation.ifBlank { item.answer }) else item.question
            val displayExplanation = if (studyNoQ) "" else formatDbExplanation(item.explanation, item.subject)

            // TTS তে প্রশ্ন + উত্তর একটাই স্পিচে জোড়া লাগানো হয় (combinedText, নিচে দেখুন),
            // তাই AnswerBox কে জানাতে হবে সে ওই মিলিত টেক্সটের কোন char-position থেকে শুরু —
            // নাহলে highlight ভুল জায়গায় (এলোমেলোভাবে) হয়
            val ttsSeparator = "। উত্তর। "
            val ttsAnswerText = item.answer.ifBlank { item.explanation }
            val ttsAnswerOffset = displayQuestion.length + ttsSeparator.length

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // ── UX ফিক্স: আলাদা "#১" ব্যাজ-রো সরিয়ে এই Row-এ এখন শুধু Written/
                // বছরের চিপ থাকলেই সেটা দেখা যায় — নাম্বার নিচে প্রশ্নের সাথেই ইনলাইন। ──
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (item.isWritten()) {
                        Box(
                            Modifier.clip(RoundedCornerShape(20.dp))
                                .background(OrangeTech.copy(alpha = 0.15f))
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text("Written", fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, color = OrangeTech)
                        }
                    }
                    if (item.year.isNotBlank()) {
                        Box(
                            Modifier.clip(RoundedCornerShape(20.dp))
                                .background(GreenOk.copy(alpha = 0.15f))
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                com.hanif.smartstudy.util.YearFormat.bn(item.year).ifBlank { item.year },
                                fontSize = 9.sp, fontWeight = FontWeight.Bold, color = GreenOk
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    // ── 🔊 প্রশ্ন + উত্তর একসাথে শুনো — শুধু Study mode এ ──
                    if (mode == StudyMode.STUDY && displayQuestion.isNotBlank()) {
                        val ttsKey = "${item.id}_qa"
                        val speakingKey by com.hanif.smartstudy.util.TtsManager.speakingKey.collectAsState()
                        val pausedKey by com.hanif.smartstudy.util.TtsManager.pausedKey.collectAsState()
                        val isThisSpeaking = speakingKey == ttsKey
                        val isThisPaused = pausedKey == ttsKey
                        val combinedText = buildString {
                            append(displayQuestion)
                            if (ttsAnswerText.isNotBlank()) { append(ttsSeparator); append(ttsAnswerText) }
                        }
                        IconButton(
                            onClick = { com.hanif.smartstudy.util.TtsManager.speak(combinedText, ttsKey) },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                when {
                                    isThisSpeaking -> Icons.Default.Pause
                                    isThisPaused   -> Icons.Default.PlayArrow
                                    else           -> Icons.Default.VolumeUp
                                },
                                contentDescription = when {
                                    isThisSpeaking -> "পজ করো"
                                    isThisPaused   -> "আবার চালু করো"
                                    else           -> "প্রশ্ন ও উত্তর শুনো"
                                },
                                tint = if (isThisSpeaking || isThisPaused) Indigo600 else Color(0xFFCBD5E1),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    // ── "AI" ব্যাজ বাটন সরানো হলো — এখন ব্যাখ্যা শুধু নিচের একটাই
                    // "ব্যাখ্যা দেখুন" বাটনে আসে (DB থাকলে DB-রটা, না থাকলে চাপলে AI —
                    // নিচে aiExplanation state + LaunchedEffect দেখো)। onAskAi প্যারামিটার/
                    // voice-AI চ্যাট ফিচার অক্ষত রইল (অন্য কোথাও লাগলে), শুধু এই per-card
                    // badge-টাই সরানো হলো। ──
                    // ── 🔍 এক ক্লিকে গুগল সার্চ (বুকমার্কের আগে) — পুরো প্রশ্ন সার্চ হয়।
                    // অংশ সিলেক্ট করে সার্চ আগের মতোই চলে (সিলেকশন-টুলবার) ──
                    val searchCtx = androidx.compose.ui.platform.LocalContext.current
                    IconButton(
                        onClick = { com.hanif.smartstudy.util.WebSearchLauncher.search(searchCtx, displayQuestion.ifBlank { item.question }) },
                        modifier = Modifier.size(28.dp)
                    ) {
                        GoogleGIcon(Modifier.size(16.dp))
                    }
                    IconButton(onClick = onBookmark, modifier = Modifier.size(28.dp)) {
                        Icon(
                            if (item.isBookmarked) Icons.Filled.Star else Icons.Outlined.StarBorder,
                            null,
                            tint     = if (item.isBookmarked) AmberWarn else Color(0xFFCBD5E1),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = onReport, modifier = Modifier.size(28.dp)) {
                        Text("🚩", fontSize = 15.sp)
                    }
                    // ✎ Edit — বুকমার্ক/রিপোর্টের পাশে একটাই আইকন (শুধু admin); চাপলে প্রশ্ন/অপশন/উত্তর বাছাই।
                    // আগের ৬টা পিল-বাটন সারি সরানো হয়েছে — প্রশ্নের নিচে জায়গা বাঁচে, কাজ ১০০% একই।
                    if (isAdminUser) {
                        Box {
                            IconButton(onClick = { showEditMenu = true }, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Default.Edit, "এডিট", tint = Indigo600, modifier = Modifier.size(18.dp))
                            }
                            DropdownMenu(expanded = showEditMenu, onDismissRequest = { showEditMenu = false }) {
                                DropdownMenuItem(text = { Text("✎ প্রশ্ন", fontFamily = NotoSansBengali) },
                                    modifier = Modifier.focusRequester(editMenuFirstFocus),
                                    onClick = { showEditMenu = false; activeEditField = "question" })
                                if (item.isMcq()) {
                                    DropdownMenuItem(text = { Text("✎ ক", fontFamily = NotoSansBengali) },
                                        onClick = { showEditMenu = false; activeEditField = "optA" })
                                    DropdownMenuItem(text = { Text("✎ খ", fontFamily = NotoSansBengali) },
                                        onClick = { showEditMenu = false; activeEditField = "optB" })
                                    DropdownMenuItem(text = { Text("✎ গ", fontFamily = NotoSansBengali) },
                                        onClick = { showEditMenu = false; activeEditField = "optC" })
                                    DropdownMenuItem(text = { Text("✎ ঘ", fontFamily = NotoSansBengali) },
                                        onClick = { showEditMenu = false; activeEditField = "optD" })
                                }
                                if (item.isMcq() || item.isWritten()) {
                                    DropdownMenuItem(text = { Text("✎ উত্তর", fontFamily = NotoSansBengali) },
                                        onClick = { showEditMenu = false; activeEditField = "answer" })
                                }
                                DropdownMenuItem(text = { Text("✎ ব্যাখ্যা", fontFamily = NotoSansBengali) },
                                    onClick = { showEditMenu = false; activeEditField = "explanation" })
                                DropdownMenuItem(text = { Text("✎ টেকনিক", fontFamily = NotoSansBengali) },
                                    onClick = { showEditMenu = false; activeEditField = "technique" })
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(6.dp))

            // প্রশ্ন — QuestionText (LaTeX support আছে) + RichContentText (link support)
            // studyNoQ তে explanation-ই প্রশ্ন, সেটায় link থাকতে পারে
            // ── UX ফিক্স ("#নাম্বার আলাদা লাইনে জায়গা নষ্ট করছে"): নাম্বার এখন
            // প্রশ্নের টেক্সটের সাথেই একই লাইনে ইনলাইন বসে ("১. প্রশ্নের টেক্সট...",
            // বাংলা সংখ্যা + ডট; ইংরেজি সাবজেক্টে ল্যাটিন সংখ্যা "1.") — আলাদা ব্যাজ-রো সম্পূর্ণ বাদ, এক লাইন জায়গা বাঁচে। ──
            Row(modifier = Modifier.fillMaxWidth()) {
                val isEnglishSubject = item.subject.contains("English", ignoreCase = true) ||
                    item.subject.trim() == "ইংরেজি"
                Text(
                    text       = if (isEnglishSubject) "${index + 1}." else "${toBengaliNumber(index + 1)}.",
                    fontSize   = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color      = Indigo600,
                    fontFamily = NotoSansBengali,
                    modifier   = Modifier.padding(end = 5.dp)
                )
                Box(Modifier.weight(1f)) {
                    // ── ফিক্স ("প্রশ্নে ছবির লিংক থাকলে ছবি না দেখিয়ে raw URL টেক্সট
                    // হিসেবে দেখাচ্ছে"): এই সমস্যাটা আসলে আগে থেকেই ছিল — explanation/
                    // answer/technique ফিল্ডে RichContentText (MediaLinkParser দিয়ে
                    // ছবি/PDF/ভিডিও লিংক অটো-ডিটেক্ট করে zoomable ছবি দেখায়) ব্যবহার
                    // হতো, কিন্তু "question" ফিল্ডের জন্য QuestionText-এর কোনো এই
                    // ধরনের লিংক-ডিটেকশনই ছিল না (LaTeX/formatStyle/TTS হ্যান্ডল
                    // করত, কিন্তু embedded image URL ধরত না)। এখন প্রশ্নের টেক্সটে
                    // ছবি/ভিডিও/PDF লিংক থাকলে (MediaLinkParser দিয়ে চেক) সেটা
                    // RichContentText দিয়েই রেন্ডার হবে (studyNoQ কিনা তার ওপর
                    // নির্ভর না করেই) — এই একই detection নতুন CDN-হোস্টেড ছবির লিংকেও
                    // (jsdelivr.net) কাজ করে, কারণ ডিটেকশন extension-based
                    // (.jpg/.png/.webp ইত্যাদি), ডোমেইন-নির্দিষ্ট না। ──
                    val hasMediaLink = remember(displayQuestion) {
                        com.hanif.smartstudy.ui.components.MediaLinkParser.parse(displayQuestion)
                            .any { it !is com.hanif.smartstudy.ui.components.MediaSegment.PlainText }
                    }
                    val useReaderBlocks = reader != null && hasStudyBlockMarkup(displayQuestion)
                    if (studyNoQ || hasMediaLink || useReaderBlocks) {
                        // Explanation-as-question অথবা প্রশ্নে মিডিয়া-লিংক/ব্লক-মার্কআপ থাকলে —
                        // RichContentText (PDF/image/video লিংক + হেডিং/লিস্ট/টেবিল render করবে)
                        RichContentText(
                            text      = displayQuestion,
                            textColor = reader?.textColor() ?: MaterialTheme.colorScheme.onSurface,
                            fontSize  = 14,
                            reader    = reader
                        )
                    } else {
                        // সাধারণ প্রশ্ন — QuestionText (LaTeX support + Study mode এ word-highlight TTS +
                        // formatStyle-aware highlight/fillblank রেন্ডারিং — দেখো QuestionText-এর কমেন্ট)
                        QuestionText(
                            text           = displayQuestion,
                            ttsKey         = if (mode == StudyMode.STUDY) "${item.id}_qa" else null,
                            formatStyle    = item.formatStyle,
                            answerForBlank = item.answer,
                            fontScale      = reader?.fontScale ?: 1f
                        )
                    }
                }
            }

            // ── প্রশ্নের বর্তমান Subject/Topic — ছোট এক লাইনের চিপ, নিচে edit
            // পিলগুলোর ঠিক উপরে। এখন দুইটা আলাদা ট্যাপযোগ্য সেগমেন্ট: বাঁ পাশে
            // Subject (নিজের Expand আইকন সহ) আর ডান পাশে Topic (নিজের Expand
            // আইকন সহ) — মাঝে একটা পাতলা ডিভাইডার। Subject সেগমেন্টে ট্যাপ করলে
            // সরাসরি Subject dropdown খোলে, Topic সেগমেন্টে ট্যাপ করলে সরাসরি
            // Topic dropdown খোলে — এতে এক ট্যাপেই কাজ হয়ে যায়, আলাদা করে আগে
            // Subject আবার বাছতে হয় না। প্রতিটা সেগমেন্টের পুরো এরিয়া (আইকন+
            // টেক্সট+চেভরন, শুধু ছোট্ট চেভরন আইকন না) ট্যাপযোগ্য যাতে টাচ মিস না হয়। ──
            if (onMoveSubject != null && onMoveTopic != null) {
                Spacer(Modifier.height(6.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFFF8FAFC))
                        .border(1.dp, Color(0xFFE2E8F0), RoundedCornerShape(8.dp)),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // ── Subject সেগমেন্ট ──
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clickable(onClick = onMoveSubject)
                            .padding(horizontal = 9.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("📂", fontSize = 11.sp)
                        Spacer(Modifier.width(5.dp))
                        Text(
                            item.subject.ifBlank { "—" },
                            fontSize    = 11.sp,
                            fontFamily  = NotoSansBengali,
                            fontWeight  = FontWeight.Medium,
                            color       = Color(0xFF475569),
                            maxLines    = 1,
                            overflow    = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            modifier    = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(3.dp))
                        Icon(
                            Icons.Default.KeyboardArrowDown,
                            contentDescription = "Subject পরিবর্তন করুন (Move)",
                            tint     = Color(0xFF64748B),
                            modifier = Modifier.size(16.dp)
                        )
                    }

                    // ── মাঝের পাতলা ডিভাইডার ──
                    Box(
                        Modifier
                            .width(1.dp)
                            .height(20.dp)
                            .background(Color(0xFFE2E8F0))
                    )

                    // ── Topic সেগমেন্ট ──
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clickable(onClick = onMoveTopic)
                            .padding(horizontal = 9.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "›",
                            fontSize   = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color      = Color(0xFF94A3B8)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            item.subTopic.ifBlank { "—" },
                            fontSize    = 11.sp,
                            fontFamily  = NotoSansBengali,
                            fontWeight  = FontWeight.Medium,
                            color       = Color(0xFF475569),
                            maxLines    = 1,
                            overflow    = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            modifier    = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(3.dp))
                        Icon(
                            Icons.Default.KeyboardArrowDown,
                            contentDescription = "Topic পরিবর্তন করুন (Move)",
                            tint     = Color(0xFF64748B),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            // ── QBank: এই প্রশ্ন Quiz-এর কোন Subject › Topic-এ পাঠানো হয়েছে — স্থায়ীভাবে দেখায় ──
            if (mode == StudyMode.QBANK) {
                val ctxMoved = LocalContext.current
                val movedTo = com.hanif.smartstudy.util.QuizMovedMarkStore.destinationsOf(ctxMoved, item.id)
                if (movedTo.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        movedTo.forEach { (ms, mt) ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xFF16A34A).copy(alpha = 0.10f))
                                    .border(1.dp, Color(0xFF16A34A).copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                                    .padding(horizontal = 9.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "✅ Quiz-এ পাঠানো: $ms › $mt",
                                    fontSize = 11.sp, fontFamily = NotoSansBengali,
                                    fontWeight = FontWeight.Bold, color = Color(0xFF15803D),
                                    maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // imageUrl field — comma separated multiple images support
            if (item.imageUrl.isNotBlank()) {
                val imgUrls = item.imageUrl.split(",").map { it.trim() }.filter { it.isNotBlank() }
                imgUrls.forEach { singleUrl ->
                    Spacer(Modifier.height(6.dp))
                    ZoomableImage(url = singleUrl)
                }
            }

            // VisualURL field — আলাদাভাবে থাকলে (image/video/pdf লিংক)
            if (item.visualUrl.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                RichContentText(text = item.visualUrl)
            }

            // "Question Paper" কলাম — আসল প্রশ্নপত্রের ছবি (কমা দিয়ে একাধিক ImgBB
            // লিংক), শুধু QBank-এই থাকে। এমনিতে হাইড থাকে, প্রয়োজন হলে ট্যাপ করে
            // দেখা যায় — সবসময় খোলা থাকলে লিস্টে অনেক জায়গা নিয়ে নিত ──
            if (mode == StudyMode.QBANK) {
                // Phase 6: এই প্রশ্ন কোন কোন পরীক্ষায় এসেছে (খালি হলে কিছু দেখায় না)
                ExamAppearanceInfo(questionId = item.id)
            }

            Spacer(Modifier.height(8.dp))

            when {
                item.isMcq() && mode != StudyMode.STUDY -> {
                    McqOptions(item = item, onAnswer = onMcqAnswer, highlightOption = kbOption)
                }
                item.isWritten() && mode == StudyMode.QBANK && !isModelTest -> {
                    // ── QBank-এর Written প্রশ্নে ডিফল্টে সরাসরি টাইপ-বক্স দেখা যায় —
                    // উত্তর লেখার পর AI দিয়ে অটো-চেক হয় (Study রিকল-টাইপিং মোডের একই
                    // নিয়মে), AI ব্যর্থ হলে সাথে সাথেই ম্যানুয়াল ঠিক/ভুল বাটনে ফলব্যাক করে।
                    // ── এখন Study-র মতো টপবারের 👁️ (eye) আইকন QBank-এও পাওয়া যায় —
                    // eye চালু আর ⌨️ keyboard বন্ধ থাকলে টাইপ না করেই সরাসরি "উত্তর দেখুন"
                    // + নিজে ঠিক/ভুল বিচার করার সহজ ফ্লো (WrittenRevealSelfGrade) দেখাবে।
                    // ডিফল্ট (দুটো টগলই বন্ধ) বা ⌨️ চালু থাকলে — আগের টাইপ-করে-AI-চেক
                    // ফ্লো-ই থাকবে, তাই বিদ্যমান ব্যবহারকারীর আচরণ অপরিবর্তিত থাকে। ──
                    if (studyRevealMode && !studyRecallMode) {
                        WrittenRevealSelfGrade(item = item, onGrade = onWrittenSelfGrade)
                    } else {
                        WrittenAiRecallCheck(
                            item             = item,
                            onGrade          = onWrittenSelfGrade,
                            onAiGradeWritten = onAiGradeWritten
                        )
                    }
                }
                item.isWritten() && mode != StudyMode.STUDY -> {
                    // ── Model Test ও Quiz-এর Written প্রশ্নে এখনো টাইপ-করে-মেলানোর বদলে
                    // "উত্তর দেখুন" + ঠিক/ভুল সেলফ-গ্রেড UI ব্যবহার হয় — এতে ফলাফল গণনা
                    // MCQ-এর মতোই নির্ভুল ও সামঞ্জস্যপূর্ণ হয়। ──
                    WrittenRevealSelfGrade(item = item, onGrade = onWrittenSelfGrade)
                }
                else -> {}
            }

            // ── Study: "শুধু প্রশ্ন দেখ" (👁️) মোড — উত্তর/ব্যাখ্যা/টেকনিক লুকিয়ে
            //    শুধু "উত্তর দেখুন" বাটন দেখায়, ট্যাপ করলেই প্রকাশ হয়ে যায়।
            // ── Study: রিকল-টাইপিং (⌨️) মোড — এটা আলাদা, স্বতন্ত্র টগল। চালু
            //    থাকলে উত্তর দেখার আগে একটা টাইপ-বক্সে নিজের উত্তর লিখতে হবে,
            //    Enter চাপলে আসল উত্তর দেখা যায়, তারপর ঠিক/ভুল বেছে Enter
            //    চাপলেই পরের প্রশ্নের টাইপ-বক্সে কার্সর চলে যায়। বন্ধ থাকলে
            //    সবকিছু আগের মতোই (normal) আচরণ করবে। ──
            val hasAnswerContent  = !studyNoQ && item.answer.isNotBlank()
            val studyHideAnswer   = mode == StudyMode.STUDY && studyRevealMode && hasAnswerContent
            val studyRecallActive = mode == StudyMode.STUDY && studyRecallMode && hasAnswerContent
            var isRevealed by remember(item.id) { mutableStateOf(false) }
            // ── রিকল-টাইপিং স্টেট: টাইপ করা উত্তর ও গ্রেড হয়েছে কিনা ──
            var recallTypedAnswer by remember(item.id) { mutableStateOf("") }
            var recallGraded by remember(item.id) { mutableStateOf(false) }
            // ── AI অটো-চেক স্টেট: চেক চলছে কিনা, আর চেষ্টা করে ব্যর্থ হয়েছে কিনা
            // (ব্যর্থ হলে সাথে সাথেই নিচের ম্যানুয়াল ঠিক/ভুল বাটনে ফলব্যাক হয়) ──
            var aiChecking by remember(item.id) { mutableStateOf(false) }
            var aiFailed by remember(item.id) { mutableStateOf(false) }
            // ── AI ফলাফল (ঠিক/ভুল) সাথে সাথেই পরের প্রশ্নে না গিয়ে কিছুক্ষণ
            // দেখানোর জন্য — যতক্ষণ না ৫ সেকেন্ডের বিরতি শেষ হয়ে recallGraded
            // হয়, ততক্ষণ এই ভ্যারিয়েবলে ফলাফল ধরে রাখা হয় ──
            var aiVerdict by remember(item.id) { mutableStateOf<Boolean?>(null) }

            if (studyRecallActive && !isRevealed) {
                // ── ⌨️ রিকল-টাইপিং মোড: টাইপ-বক্স, Enter চাপলে উত্তর দেখাবে ──
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value         = recallTypedAnswer,
                    onValueChange = { recallTypedAnswer = it; onRecallDraftChange(it) },
                    modifier      = Modifier
                        .fillMaxWidth()
                        .then(
                            if (answerFocusRequester != null) Modifier.focusRequester(answerFocusRequester)
                            else Modifier
                        ),
                    singleLine    = true,
                    placeholder   = {
                        Text(
                            "এখানে তোমার উত্তর লিখো, এন্টার চাপলে আসল উত্তর দেখাবে…",
                            fontFamily = NotoSansBengali, color = Color(0xFFCBD5E1), fontSize = 13.sp
                        )
                    },
                    shape           = RoundedCornerShape(12.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { isRevealed = true }),
                    colors          = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor   = Indigo600,
                        // ── টাইপ করা আছে কিন্তু এখনো Enter/সাবমিট দিয়ে চেক করা
                        // হয়নি — এমন বক্সে হালকা হলুদ বর্ডার দেখায়, যাতে স্ক্রল
                        // করার সময়ই বোঝা যায় কোনগুলো "উত্তর দেওয়া কিন্তু
                        // যাচাই-বাকি" আর কোনগুলো এখনো একদম খালি ──
                        unfocusedBorderColor = if (recallTypedAnswer.isNotBlank()) Color(0xFFF59E0B) else Color(0xFFE2E8F0)
                    )
                )
            } else if (studyHideAnswer && !isRevealed) {
                // ── 👁️ শুধু-প্রশ্ন-দেখ মোড (রিকল-টাইপিং বন্ধ থাকলে): আগের মতোই সাধারণ বাটন ──
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick  = { isRevealed = true },
                    modifier = Modifier.fillMaxWidth(),
                    shape    = RoundedCornerShape(12.dp),
                    colors   = ButtonDefaults.buttonColors(containerColor = Indigo600)
                ) {
                    Icon(Icons.Default.Visibility, null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("উত্তর দেখুন", fontFamily = NotoSansBengali, fontWeight = FontWeight.Bold, color = Color.White)
                }
            } else {

            // ── ⌨️ রিকল-টাইপিং মোডে উত্তর প্রকাশ হওয়ার সাথে সাথেই (Settings-এ key
            // সেভ করা থাকলে) AI দিয়ে অটো-চেক শুরু হয়। AI নির্দিষ্ট সঠিক/ভুল বলতে
            // পারলে recallGraded=true হয়ে সরাসরি পরের প্রশ্নে চলে যায় — ম্যানুয়াল
            // বাটনে চাপ দিতে হয় না। AI না থাকলে বা ব্যর্থ হলে (aiFailed=true) নিচের
            // "ঠিক হয়েছে/ভুল হয়েছে" বাটন সাথে সাথেই স্বাভাবিকভাবে দেখা যাবে ──
            if (studyRecallActive && onAiGradeWritten != null) {
                LaunchedEffect(item.id, isRevealed) {
                    if (isRevealed && !recallGraded && !aiFailed && !aiChecking && aiVerdict == null) {
                        aiChecking = true
                        val verdict = runCatching {
                            onAiGradeWritten(displayQuestion, item.answer, recallTypedAnswer)
                        }.getOrNull()
                        aiChecking = false
                        if (verdict != null) {
                            // ── ফলাফল (ঠিক/ভুল) আগে স্ক্রিনে দেখাও, তারপরই পরের
                            // প্রশ্নে অটো-এগিয়ে যাও — সঠিক হলে ৩ সেকেন্ড যথেষ্ট,
                            // কিন্তু ভুল হলে উত্তরটা পড়ে শেখার সুযোগ দিতে ১০ সেকেন্ড
                            // অপেক্ষা করা হয় যাতে ইউজার তাড়াহুড়ো করে পরের প্রশ্নে
                            // চলে না যায় ──
                            aiVerdict = verdict
                            kotlinx.coroutines.delay(if (verdict) 3000 else 10000)
                            recallGraded = true
                            onRecallGraded(verdict)
                        } else {
                            aiFailed = true
                        }
                    }
                }
            }

            val showAnswerBox = when (mode) {
                StudyMode.STUDY -> true
                else -> item.answerState !is AnswerState.Unanswered
            }
            // ── UX ফিচার: MCQ-তে AI ব্যাখ্যা সব মোডেই শুধু "ব্যাখ্যা দেখুন" বাটন
            // চাপলেই আসে — প্রশ্ন খুললে/অপশন সিলেক্ট করলেই অটো-লোড হয় না
            // (মালিকের নির্দেশ 2026-12-15: সব ব্যাখ্যা ভরাট শেষ, AI শুধু manual press-এ)।
            // Paginated Mode-এ DB-ব্যাখ্যা থাকলে সেটাই অটো-খুলবে (দেখো
            // autoOpenExplanationOnAnswer), কিন্তু AI কল সেখানেও বাটন ছাড়া নয়।
            // শুধু MCQ-এর জন্যই (Study mode-এ showAnswerBox সবসময় true, প্রতিটা কার্ডে
            // না চেয়েই AI কল হয়ে যেত, তাই এখানে item.isMcq() চেক আছে) ──
            // ── নিয়ম: DB-তে ব্যাখ্যা থাকলে বাটনে/অটো-খোলায় DB-রটাই দেখায়, AI কল হয় না। ──
            val dbExplanationVisible = displayExplanation.isNotBlank() &&
                (item.explanationIsPublic || isAdminUser)
            val cardContext = androidx.compose.ui.platform.LocalContext.current
            // ── Paginated Mode: অপশন চাপলেই DB-ব্যাখ্যা থাকলে সেটাই অটো-খুলবে।
            // DB-তে ব্যাখ্যা না থাকলে এখানে কিছুই খুলবে না এবং AI-ও লোড হবে না
            // (মালিকের নির্দেশ 2026-12-15) — aiRequested=true হয় শুধু নিচের
            // "ব্যাখ্যা দেখুন" বাটনের onClick-এ, তাই AI কল শুধু manual press-এই হয়।
            // On Submission মোডে উত্তর এখনো apply হয়নি (answerState Unanswered
            // থাকে) বলে কিছু খুলবে না। ইউজার "ব্যাখ্যা লুকান" চাপলে বন্ধই থাকবে —
            // এই effect-এর key বদলায় না বলে আবার জোর করে খুলবে না। ──
            // ব্যাখ্যা default অন — উত্তর দিলেই DB-ব্যাখ্যা খোলা অবস্থায় দেখাবে
            // (মালিকের নির্দেশ, 2026-12-25); AI তবু manual press ছাড়া নয়
            if (true) {
                LaunchedEffect(item.id, item.answerState) {
                    if (item.isMcq() && item.answerState !is AnswerState.Unanswered &&
                        !explanationRequested && dbExplanationVisible) {
                        explanationRequested = true
                    }
                }
            }
            LaunchedEffect(item.id, item.answerState, aiRequested, aiAttempt) {
                val requestFn = onRequestAiExplanation
                val allowed = aiRequested
                if (allowed && item.isMcq() && item.answerState !is AnswerState.Unanswered &&
                    requestFn != null && aiExplanation == null && !isLoadingAiExplanation) {
                    // ── PERF: চাবি না থাকলে AI চেইন একদম চালানো নয় — সাথে সাথে
                    // ব্যর্থ হয়ে "পাওয়া যায়নি" দেখানোর বদলে "key বসানো নেই" দেখাবে।
                    // আর ১০ মিনিটের ভেতরে ব্যর্থ হওয়া প্রশ্নে আবার চেইন নয়।
                    val hasKey = runCatching {
                        com.hanif.smartstudy.util.SessionManager(cardContext).getAiApiKeysSuspend().hasAnyKey()
                    }.getOrDefault(false)
                    if (!hasKey) { aiNoKey = true; aiExplanationFailed = true; return@LaunchedEffect }
                    aiNoKey = false
                    if (com.hanif.smartstudy.util.AiExplanationCache.isFailedRecently(item.sourceKey())) {
                        aiExplanationFailed = true
                        return@LaunchedEffect
                    }
                    isLoadingAiExplanation = true
                    aiExplanationFailed = false
                    val subjectTopic = "${item.subject} - ${item.subTopic}".trim(' ', '-')
                    // ── ক্যাশ: আগে তৈরি ব্যাখ্যা থাকলে লোডিং ছাড়াই সাথে সাথে ──
                    val cachedExp = com.hanif.smartstudy.util.AiExplanationCache.get(
                        cardContext, item.sourceKey())
                    if (!cachedExp.isNullOrBlank()) {
                        aiExplanation = cachedExp
                        isLoadingAiExplanation = false
                        return@LaunchedEffect
                    }
                    val result = runCatching {
                        requestFn(
                            item.question, item.answer, subjectTopic,
                            listOf(item.optionA, item.optionB, item.optionC, item.optionD)
                                .map { it.trim() }.filter { it.isNotBlank() }
                        )
                    }.getOrNull()
                    if (result.isNullOrBlank()) {
                        aiExplanationFailed = true
                        com.hanif.smartstudy.util.AiExplanationCache.markFailed(item.sourceKey())
                    } else {
                        aiExplanation = result
                        com.hanif.smartstudy.util.AiExplanationCache.save(
                            cardContext, item.sourceKey(), result)
                        // ── Admin দেখলেই AI ব্যাখ্যা অটো DB-তে সেভ (শুধু যখন DB-তে আগে ব্যাখ্যা নেই —
                        // বিদ্যমান ব্যাখ্যা কখনো নিজে থেকে ওভাররাইট হয় না)। ভুল হলে নিচে ✏️ এডিট বাটন ──
                        if (isAdminUser && onAdminEdit != null && item.explanation.isBlank() && !aiSavedToDb) {
                            val autoSheet = item.sourceSheet.ifBlank {
                                when {
                                    item.year.isNotBlank() || item.examName.isNotBlank() -> "QBank"
                                    item.isStudy() -> "Study"
                                    else           -> "Quiz"
                                }
                            }
                            try {
                                onAdminEdit(autoSheet, item.id, mapOf("explanation" to formatAiExplanation(result)), item.question.take(60))
                                aiSavedToDb = true
                            } catch (_: Exception) { }
                        }
                    }
                    isLoadingAiExplanation = false
                }
            }
            // MCQ তে সবুজ/লাল রঙে অপশনেই উত্তর বোঝা যায় — আলাদা AnswerBox দরকার নেই
            val showAnswerText = showAnswerBox && (!item.isMcq() || item.isStudy())
            // studyNoQ হলে answer already question হিসেবে দেখানো হয়েছে — আবার দেখানো দরকার নেই
            if (showAnswerText && item.answer.isNotBlank() && !studyNoQ) {
                Spacer(Modifier.height(8.dp))
                val answerTtsKey = if (mode == StudyMode.STUDY) "${item.id}_qa" else null
                if (studyRecallActive && recallTypedAnswer.isNotBlank()) {
                    Text(
                        "তোমার উত্তর: $recallTypedAnswer",
                        fontSize   = 11.sp,
                        fontFamily = NotoSansBengali,
                        color      = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 15.sp,
                        modifier   = Modifier.padding(bottom = 6.dp)
                    )
                }
                AnswerBox(
                    text        = item.answer,
                    ttsKey      = answerTtsKey,
                    ttsOffset   = ttsAnswerOffset,
                    onEdit      = if (isAdminUser) ({ activeEditField = "answer" }) else null,
                    isStudyDone = item.isStudyDone,
                    onStudyDone = if (mode == StudyMode.STUDY) onStudyDone else null,
                    reader      = reader
                )
            } else if (mode == StudyMode.STUDY) {
                // ── উত্তর বক্স না থাকলেও (যেমন studyNoQ বা খালি answer) "পড়া হয়েছে"
                // চেকমার্কটা যেন হারিয়ে না যায়, তাই একই জায়গায় আলাদাভাবে দেখানো হলো ──
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    StudyDoneCheckIcon(done = item.isStudyDone, onClick = onStudyDone)
                }
            }

            // ── AI ফলাফল (ঠিক/ভুল) নির্ধারণ হয়ে গেলে সাথে সাথেই পরের প্রশ্নে
            // না গিয়ে ৫ সেকেন্ড এই ব্যানারে ফলাফল দেখানো হয় (উপরের LaunchedEffect-এ
            // delay(5000) চলাকালীন) — তারপর অটো পরের প্রশ্নে চলে যায়। ──
            if (studyRecallActive && !recallGraded && aiVerdict != null) {
                Spacer(Modifier.height(10.dp))
                val verdictIsCorrect = aiVerdict == true
                Card(
                    shape  = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = (if (verdictIsCorrect) GreenOk else RedWrong).copy(alpha = 0.12f)
                    ),
                    border = BorderStroke(1.dp, if (verdictIsCorrect) GreenOk else RedWrong)
                ) {
                    Text(
                        if (verdictIsCorrect) "✅ ঠিক হয়েছে (AI)" else "❌ ভুল হয়েছে (AI)",
                        fontSize   = 13.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color      = if (verdictIsCorrect) GreenOk else RedWrong,
                        fontFamily = NotoSansBengali,
                        textAlign  = androidx.compose.ui.text.style.TextAlign.Center,
                        modifier   = Modifier.padding(12.dp).fillMaxWidth()
                    )
                }
            }

            // ── AI অটো-চেক চলাকালীন লোডিং ইন্ডিকেটর — এই সময় নিচের ম্যানুয়াল
            // বাটন দেখানো হয় না, AI ব্যর্থ হলেই (aiFailed) সাথে সাথে দেখা যাবে ──
            if (studyRecallActive && !recallGraded && aiChecking) {
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment     = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Indigo600)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "🤖 AI দিয়ে যাচাই করা হচ্ছে…",
                        fontFamily = NotoSansBengali, fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // ── ⌨️ রিকল-টাইপিং: উত্তর দেখানোর পর "ঠিক হয়েছে"/"ভুল হয়েছে" বাছাই —
            //    ডিফল্ট ফোকাস "ঠিক হয়েছে"-তে থাকে, হার্ডওয়্যার কীবোর্ডে Tab দিয়ে
            //    দুই বাটনের মধ্যে টগল করা যায়, আর Enter চাপলেই সেই গ্রেড কনফার্ম
            //    হয়ে পরের প্রশ্নের টাইপ-বক্সে ফোকাস চলে যায় — পুরোটা কীবোর্ড
            //    দিয়েই দ্রুত করা যায়, টাচ লাগে না।
            //    ── AI চালু থাকলে (onAiGradeWritten != null) এই ম্যানুয়াল বাটন তখনই
            //    দেখা যাবে যখন AI চেক শেষে ব্যর্থ হয়েছে (aiFailed) — অন্যথায় AI নিজেই
            //    অটো-গ্রেড করে দেবে, ইউজারকে বাটনে চাপ দিতে হবে না। ──
            val showManualGradeButtons = studyRecallActive && !recallGraded && !aiChecking &&
                (onAiGradeWritten == null || aiFailed)
            if (showManualGradeButtons) {
                val correctFocusRequester = remember(item.id) { FocusRequester() }
                var correctFocused by remember(item.id) { mutableStateOf(false) }
                var wrongFocused by remember(item.id) { mutableStateOf(false) }
                LaunchedEffect(item.id) {
                    kotlinx.coroutines.delay(80)
                    runCatching { correctFocusRequester.requestFocus() }
                }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick  = { recallGraded = true; onRecallGraded(true) },
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(correctFocusRequester)
                            .onFocusChanged { correctFocused = it.isFocused },
                        shape    = RoundedCornerShape(12.dp),
                        colors   = ButtonDefaults.buttonColors(containerColor = GreenOk),
                        border   = if (correctFocused) BorderStroke(2.dp, Color.White) else null
                    ) {
                        Text("✅ ঠিক হয়েছে", fontFamily = NotoSansBengali, fontWeight = FontWeight.ExtraBold, color = Color.White)
                    }
                    Button(
                        onClick  = { recallGraded = true; onRecallGraded(false) },
                        modifier = Modifier
                            .weight(1f)
                            .onFocusChanged { wrongFocused = it.isFocused },
                        shape    = RoundedCornerShape(12.dp),
                        colors   = ButtonDefaults.buttonColors(containerColor = RedWrong),
                        border   = if (wrongFocused) BorderStroke(2.dp, Color.White) else null
                    ) {
                        Text("❌ ভুল হয়েছে", fontFamily = NotoSansBengali, fontWeight = FontWeight.ExtraBold, color = Color.White)
                    }
                }
            }

            // explanation — studyNoQ তে empty, নাহলে দেখাও।
            // Private ব্যাখ্যা শুধু Admin দেখতে পাবে — সাধারণ ইউজারের কাছে হাইড থাকবে।
            // ── MCQ-তে উপরের বাক্সটা দেখানো হয় না — MCQ-র ব্যাখ্যা শুধু নিচের একটাই
            // "ব্যাখ্যা দেখুন" বাটনে (DB থাকলে DB-রটা, না থাকলে AI)। MCQ নয় এমন
            // প্রশ্নে (Study QA ইত্যাদি) আগের মতোই এই বাক্সেই দেখায়। ──
            val canSeeExplanation = item.explanationIsPublic || currentUser?.isAdmin() == true
            if (showAnswerBox && canSeeExplanation && displayExplanation.isNotBlank() && !item.isMcq()) {
                Spacer(Modifier.height(6.dp))
                ExplanationBox(
                    text    = displayExplanation,
                    onEdit  = if (isAdminUser) ({ activeEditField = "explanation" }) else null,
                    isAdmin = isAdminUser,
                    reader  = reader
                )
                if (!item.explanationIsPublic) {
                    Spacer(Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Lock, null, tint = Color(0xFFF59E0B), modifier = Modifier.size(11.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            "Private — শুধু আপনি (Admin) দেখছেন",
                            fontSize = 9.sp, fontFamily = NotoSansBengali,
                            fontWeight = FontWeight.Bold, color = Color(0xFFF59E0B)
                        )
                    }
                }
            }

            // ── ব্যাখ্যা — MCQ-তে একটাই "ব্যাখ্যা দেখুন" বাটন: চাপলে DB-তে ব্যাখ্যা
            // থাকলে সেটাই দেখায়, না থাকলে AI লোড করে (উপরের LaunchedEffect)।
            // AI ব্যাখ্যা আলাদা বক্সে "🤖 AI ব্যাখ্যা" লেবেলসহ দেখা যায়। ──
            // ✍ হাতে লেখা সমাধান (টাচপেন) — লেখা থাকলে সবাই দেখে; অ্যাডমিন এখান থেকেই লেখে/এডিট করে
            if (showAnswerBox && canSeeExplanation) {
                com.hanif.smartstudy.ui.ink.InkSection(item.id, "explanation", isAdminUser)
            }

            if (item.isMcq() && item.answerState !is AnswerState.Unanswered && onRequestAiExplanation != null) {
                Spacer(Modifier.height(8.dp))
                val aiShape = RoundedCornerShape(14.dp)
                // ── Fix 3: একটাই বাটন — "ব্যাখ্যা দেখুন" চাপলে খোলে, আবার চাপলে একই বাটনে
                // "ব্যাখ্যা লুকান" হয়ে বন্ধ হয়; মাঝখানে দ্বিতীয় কোনো বাটন আসে না ──
                val explanationOpen = explanationRequested && (dbExplanationVisible || aiExplanation != null || isLoadingAiExplanation)
                // খোলা থাকলে "ব্যাখ্যা লুকান" বাটন নেই — ব্যাখ্যা default অন থাকে
                if (!explanationOpen) OutlinedButton(
                    onClick  = {
                        if (explanationOpen) explanationRequested = false
                        else {
                            explanationRequested = true
                            if (!dbExplanationVisible) aiRequested = true
                        }
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
                    shape    = aiShape,
                    border   = BorderStroke(1.dp, Indigo600.copy(alpha = 0.45f))
                ) {
                    Icon(Icons.Default.AutoAwesome, null, tint = Indigo600, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("ব্যাখ্যা দেখুন", fontFamily = NotoSansBengali,
                        fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Indigo600)
                }
                when {
                    isLoadingAiExplanation && explanationRequested -> {
                        Row(
                            Modifier.fillMaxWidth().clip(aiShape)
                                .background(Indigo600.copy(alpha = 0.06f)).padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Indigo600)
                            Spacer(Modifier.width(10.dp))
                            Text("ব্যাখ্যা তৈরি হচ্ছে…", fontSize = 12.sp, fontFamily = NotoSansBengali,
                                color = Indigo600, fontWeight = FontWeight.Medium)
                        }
                    }
                    // সেভ হয়ে গেছে এবং DB-ব্যাখ্যা এখন "ব্যাখ্যা দেখুন" চাপলে দেখা যায় —
                    // একই লেখা দুইবার না দেখিয়ে শুধু ছোট স্ট্যাটাস ──
                    aiSavedToDb && dbExplanationVisible -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("✅ ব্যাখ্যা DB-তে সেভ হয়েছে — এখন থেকে সবাই এটাই দেখবে",
                                fontSize = 11.sp, fontFamily = NotoSansBengali,
                                fontWeight = FontWeight.Bold, color = Color(0xFF16A34A),
                                modifier = Modifier.weight(1f))
                            if (isAdminUser) {
                                TextButton(onClick = { activeEditField = "explanation" }) {
                                    Text("✏️ এডিট", fontFamily = NotoSansBengali, fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold, color = Indigo600)
                                }
                            }
                        }
                    }
                    // ── "ব্যাখ্যা দেখুন" চাপা হয়েছে + DB-তে ব্যাখ্যা আছে → DB-র ব্যাখ্যাই দেখাও ──
                    explanationRequested && dbExplanationVisible -> {
                        // ── Fix 3: forceOpen — DB-ব্যাখ্যা চাপলেই সরাসরি খোলা দেখাবে,
                        // মাঝখানে "ব্যাখ্যা ⌄" কোলাপস-বাটন আর আসবে না ──
                        ExplanationBox(
                            text      = displayExplanation,
                            onEdit    = if (isAdminUser) ({ activeEditField = "explanation" }) else null,
                            isAdmin   = isAdminUser,
                            reader    = reader,
                            forceOpen = true
                        )
                        if (!item.explanationIsPublic) {
                            Spacer(Modifier.height(2.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Lock, null, tint = Color(0xFFF59E0B), modifier = Modifier.size(11.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    "Private — শুধু আপনি (Admin) দেখছেন",
                                    fontSize = 9.sp, fontFamily = NotoSansBengali,
                                    fontWeight = FontWeight.Bold, color = Color(0xFFF59E0B)
                                )
                            }
                        }
                    }
                    explanationRequested && aiExplanation != null -> {
                        val pretty = remember(aiExplanation) { formatAiExplanation(aiExplanation ?: "") }
                        Column(
                            Modifier.fillMaxWidth().clip(aiShape)
                                .background(Indigo600.copy(alpha = 0.06f))
                                .border(1.dp, Indigo600.copy(alpha = 0.18f), aiShape)
                                .padding(14.dp)
                        ) {
                            // ── AI ব্যাখ্যা সরাসরি খোলা দেখায় — মাঝে এক্সটেন্ড টগল নেই ──
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.AutoAwesome, null, tint = Indigo600, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("ব্যাখ্যা", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold,
                                    color = Indigo600, fontFamily = NotoSansBengali,
                                    modifier = Modifier.weight(1f))
                            }
                            Spacer(Modifier.height(8.dp))
                            Box(Modifier.fillMaxWidth().height(1.dp).background(Indigo600.copy(alpha = 0.15f)))
                            Spacer(Modifier.height(10.dp))
                            RichContentText(
                                text      = pretty,
                                textColor = MaterialTheme.colorScheme.onSurface,
                                fontSize  = 14
                            )
                            Spacer(Modifier.height(8.dp))
                            Text("ব্যাখ্যা — ভুল থাকতে পারে, মূল বইয়ের সাথে মিলিয়ে নিন",
                                fontSize = 10.sp, fontFamily = NotoSansBengali,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f))

                            // ── Admin-only: DB-তে সেভ (এক ক্লিক) / এডिट করে সেভ ──
                            if (isAdminUser && onAdminEdit != null) {
                                Spacer(Modifier.height(10.dp))
                                Box(Modifier.fillMaxWidth().height(1.dp).background(Indigo600.copy(alpha = 0.15f)))
                                Spacer(Modifier.height(10.dp))
                                val hasDbExp = item.explanation.isNotBlank()
                                val adminSheet = item.sourceSheet.ifBlank {
                                    when {
                                        item.year.isNotBlank() || item.examName.isNotBlank() -> "QBank"
                                        item.isStudy() -> "Study"
                                        else           -> "Quiz"
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = {
                                            onAdminEdit(adminSheet, item.id, mapOf("explanation" to pretty), item.question.take(60))
                                            aiSavedToDb = true
                                        },
                                        modifier = Modifier.weight(1f).heightIn(min = 40.dp),
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = Indigo600)
                                    ) {
                                        Text(if (aiSavedToDb) "✅ DB-তে সেভ হয়েছে" else if (hasDbExp) "💾 DB-তে রিপ্লেস" else "💾 DB-তে সেভ",
                                            fontFamily = NotoSansBengali, fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp, color = Color.White)
                                    }
                                    OutlinedButton(
                                        onClick = { showAiEditDialog = true },
                                        modifier = Modifier.weight(1f).heightIn(min = 40.dp),
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                        border = BorderStroke(1.dp, Indigo600.copy(alpha = 0.5f))
                                    ) {
                                        Text("✏️ এডিট করে সেভ", fontFamily = NotoSansBengali,
                                            fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Indigo600)
                                    }
                                }
                                if (hasDbExp) {
                                    Spacer(Modifier.height(4.dp))
                                    Text("⚠️ এই প্রশ্নে আগে থেকেই DB-ব্যাখ্যা আছে — সেভ করলে সেটা বদলে যাবে",
                                        fontSize = 10.sp, fontFamily = NotoSansBengali,
                                        color = Color(0xFFF59E0B))
                                }
                            }
                        }
                    }
                    explanationRequested && aiExplanationFailed -> {
                        // ── ব্যর্থ হলে এক লাইনে: নোট + Retry আইকন (টেকনিক সেকশন
                        // থাকলে এই লাইনটা সেখানকার + বাটনের সাথেই এক লাইনে বসে) ──
                        if (!(showAnswerBox || openTechniqueSignal)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(if (aiNoKey) "AI key বসানো নেই — সেটিংসে AI key বসালে ব্যাখ্যা আসবে" else "Explanation পাওয়া যায়নি",
                                    fontSize = 11.sp, fontFamily = NotoSansBengali,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                                    modifier = Modifier.weight(1f))
                                IconButton(
                                    onClick = { aiExplanationFailed = false; aiNoKey = false; com.hanif.smartstudy.util.AiExplanationCache.clearFailed(item.sourceKey()); aiAttempt += 1 },
                                    modifier = Modifier.size(26.dp)
                                ) {
                                    Icon(Icons.Default.Refresh, contentDescription = "আবার চেষ্টা",
                                        tint = Indigo600, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }

            // ── 🎬 ট্যাগ-মিলে-যাওয়া শিক্ষকের ভিডিও ব্যাখ্যার ভেতরে (2026-12-14):
            // MCQ-তে ব্যাখ্যা খুললেই, MCQ নয় এমন প্রশ্নে উত্তর/ব্যাখ্যা দেখা গেলেই।
            // মিল শুধু প্রশ্নের stem + groupHeading-এ ট্যাগ দিয়ে — অপশন/টপিক দিয়ে নয়;
            // মিল না থাকলে কিছুই দেখায় না। ──
            val showExplanationVideo = when {
                item.isMcq() -> explanationRequested ||
                    (item.answerState !is AnswerState.Unanswered && onRequestAiExplanation == null)
                else -> showAnswerBox && displayExplanation.isNotBlank()
            }
            if (showExplanationVideo) {
                com.hanif.smartstudy.ui.sharevideo.ExplanationVideoSection(item.question, item.groupHeading, item.subject, isAdmin = isAdminUser)
            }

            // টেকনিক — কোনো প্রাইভেসি কনসেপ্ট নেই, তাই থাকলেই সবার জন্য
            // সাথে সাথে (কোনো ট্যাপ ছাড়াই) খোলা অবস্থায় দেখা যাবে —
            // অ্যাডমিন ব্যাখ্যার জন্য যেভাবে সবসময় auto-expanded থাকে,
            // এখানে isAdmin=true দিয়ে সবার জন্যই সেই একই আচরণ করা হলো।
            // এডিট বাটন অবশ্য এখনো শুধু admin-ই পাবে (onEdit চেক অপরিবর্তিত)।
            // ── এই আচরণ ইচ্ছাকৃতভাবেই অপরিবর্তিত — টেকনিক সবসময় সবার জন্য খোলা থাকবে ──
            if (showAnswerBox && item.technique.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                TechniqueBox(
                    text    = item.technique,
                    onEdit  = if (isAdminUser) ({ activeEditField = "technique" }) else null,
                    isAdmin = true,
                    reader  = reader
                )
            }

            // ✍ হাতে লেখা কৌশল
            if (showAnswerBox) {
                com.hanif.smartstudy.ui.ink.InkSection(item.id, "technique", isAdminUser)
            }

            if (showAnswerBox || openTechniqueSignal) {
                Spacer(Modifier.height(6.dp))
                UserTechniqueSection(
                    questionId  = item.id,
                    questionPreview = item.question,
                    currentUser = currentUser,
                    allowAdd    = allowAddContent,
                    openSignal  = openTechniqueSignal,
                    onSignalConsumed = onTechniqueSignalConsumed,
                    headerStart = if (aiExplanationFailed) ({
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(if (aiNoKey) "AI key বসানো নেই — সেটিংসে AI key বসালে ব্যাখ্যা আসবে" else "Explanation পাওয়া যায়নি",
                                fontSize = 11.sp, fontFamily = NotoSansBengali,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f))
                            IconButton(
                                onClick = { aiExplanationFailed = false; aiNoKey = false; com.hanif.smartstudy.util.AiExplanationCache.clearFailed(item.sourceKey()); aiAttempt += 1 },
                                modifier = Modifier.size(26.dp)
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = "আবার চেষ্টা",
                                    tint = Indigo600, modifier = Modifier.size(16.dp))
                            }
                        }
                    }) else null
                )
            }
            }
        }
    }

    // ── AI ব্যাখ্যা হালকা এডিট করে DB-তে সেভ — বিদ্যমান "ব্যাখ্যা" এডিট ডায়ালগই ব্যবহার হয়
    // (ভ্যালু আগে থেকে AI-র লেখা দিয়ে ভরা), সেভ করলে একই onAdminEdit পথে Sheet-এ যায় ──
    if (isAdminUser && showAiEditDialog && aiExplanation != null) {
        AdminFieldEditDialog(
            item         = item,
            fieldId      = "explanation",
            initialValue = formatAiExplanation(aiExplanation ?: ""),
            onDismiss    = {
                showAiEditDialog = false
                onAdminRefresh?.invoke()
            },
            onAdminEdit   = onAdminEdit,
            onAdminDelete = null
        )
    }

    // ── Admin per-field এডিট পপআপ — activeEditField সেট হলে খুলে যায় ──
    val editField = activeEditField
    if (isAdminUser && editField != null) {
        val initialValue = when (editField) {
            "question"    -> item.question
            "optA"        -> item.optionA
            "optB"        -> item.optionB
            "optC"        -> item.optionC
            "optD"        -> item.optionD
            "answer"      -> item.answer
            "explanation" -> item.explanation
            "technique"   -> item.technique
            else          -> ""
        }
        AdminFieldEditDialog(
            item         = item,
            fieldId      = editField,
            initialValue = initialValue,
            onDismiss    = {
                activeEditField = null
                onAdminRefresh?.invoke()
            },
            onAdminEdit   = onAdminEdit,
            onAdminDelete = onAdminDelete,
            onRegenerateOptions = onRegenerateOptions
        )
    }
}

/**
 * ── ইংরেজি শব্দ চিনে আলাদা annotation tag বসিয়ে দেয় ──
 * AnnotatedString এর উপর "word" tag বসানো হয় শুধু ইংরেজি (A-Z/a-z ভিত্তিক) অংশে,
 * যাতে ক্লিক করলে বোঝা যায় কোন শব্দে ট্যাপ হয়েছে এবং সেটার শুদ্ধ ইংরেজি
 * উচ্চারণ আলাদাভাবে চালানো যায়।
 */
private val ENGLISH_WORD_REGEX = Regex("[A-Za-z][A-Za-z0-9.\\-]*")

private fun annotateEnglishWords(builder: androidx.compose.ui.text.AnnotatedString.Builder, text: String) {
    for (match in ENGLISH_WORD_REGEX.findAll(text)) {
        builder.addStringAnnotation(
            tag = "EN_WORD",
            annotation = match.value,
            start = match.range.first,
            end = match.range.last + 1
        )
    }
}

/**
 * ── সাধারণ Selectable + Tap-to-pronounce টেক্সট ──
 * SelectionContainer দিয়ে wrap করা থাকে — তাই আঙুল চেপে ধরলে টেক্সট সিলেক্ট করা যায়,
 * Android এর built-in selection toolbar এ Copy/Web Search/Share সব এমনিতেই আসে।
 * এছাড়া কোনো ইংরেজি শব্দে ট্যাপ করলে সেই শব্দের শুদ্ধ ইংরেজি উচ্চারণ তাৎক্ষণিকভাবে শোনায়।
 */
@Composable
fun SelectableSmartText(
    text: String,
    modifier: Modifier = Modifier,
    fontSize: Int = 15,
    fontWeight: FontWeight = FontWeight.Bold,
    color: Color = MaterialTheme.colorScheme.onSurface,
    lineHeight: Int = fontSize + 7
) {
    val annotated = remember(text) {
        buildAnnotatedString {
            append(text)
            annotateEnglishWords(this, text)
        }
    }
    SelectionContainer(modifier = modifier) {
        ClickableText(
            text = annotated,
            style = androidx.compose.ui.text.TextStyle(
                fontSize   = fontSize.sp,
                fontWeight = fontWeight,
                fontFamily = NotoSansBengali,
                color      = color,
                lineHeight = lineHeight.sp
            ),
            onClick = { offset ->
                annotated.getStringAnnotations("EN_WORD", offset, offset).firstOrNull()?.let { ann ->
                    com.hanif.smartstudy.util.TtsManager.speakWord(ann.item)
                }
            }
        )
    }
}

/**
 * ── Word-highlighting TTS Text ──
 * TtsManager এর currentWordRange দেখে যেই word বলা হচ্ছে সেটা highlight করে।
 * ইতিমধ্যে বলা অংশ হালকা রঙে (already spoken), বর্তমান word বোল্ড+রঙিন ভাবে
 * (currently speaking), আর বাকি অংশ স্বাভাবিক রঙে দেখায়।
 * key মিলে গেলে তবেই highlight করে — অন্য card এর speech এ এটা react করে না।
 * SelectionContainer দিয়ে wrap করা — copy/web-search toolbar পাওয়া যায়, আর
 * ইংরেজি শব্দে ট্যাপ করলে তার শুদ্ধ ইংরেজি উচ্চারণ আলাদাভাবে শোনায়।
 */
@Composable
fun HighlightedSpeakingText(
    text: String,
    ttsKey: String,
    modifier: Modifier = Modifier,
    fontSize: Int = 15,
    fontWeight: FontWeight = FontWeight.Bold,
    baseColor: Color = MaterialTheme.colorScheme.onSurface,
    // এই text টুকরাটা সম্পূর্ণ spoken (combined question+answer) টেক্সটের কোন
    // চরিত্র-অবস্থান থেকে শুরু হয়েছে — যাতে global word-range কে সঠিকভাবে
    // এই local text এর সাপেক্ষে বসানো যায় (নাহলে answer box এ এলোমেলো হাইলাইট হয়)
    spokenOffset: Int = 0
) {
    val activeKey by com.hanif.smartstudy.util.TtsManager.activeKeyFlow.collectAsState()
    val wordRange by com.hanif.smartstudy.util.TtsManager.currentWordRange.collectAsState()
    val isThisActive = activeKey == ttsKey

    val annotated = remember(text, isThisActive, wordRange, spokenOffset) {
        buildAnnotatedString {
            val range = wordRange
            if (!isThisActive || range == null) {
                withStyle(SpanStyle(color = baseColor)) { append(text) }
            } else {
                // global word-range কে এই box এর local coordinate এ আনা হলো
                val localStart = range.first - spokenOffset
                val localEnd   = range.last  - spokenOffset

                when {
                    // এখনো এই box এর অংশ বলা শুরু হয়নি (আগে অন্য অংশ — যেমন প্রশ্ন — বলা হচ্ছে)
                    localEnd <= 0 -> {
                        withStyle(SpanStyle(color = baseColor)) { append(text) }
                    }
                    // এই box এর অংশ বলা ইতিমধ্যে শেষ (এখন পরের অংশ — যেমন উত্তর — বলা হচ্ছে)
                    localStart >= text.length -> {
                        withStyle(SpanStyle(color = baseColor.copy(alpha = 0.38f))) { append(text) }
                    }
                    // এই box এর ভেতরেই এখন বলা হচ্ছে — সঠিক word টুকু হাইলাইট করো
                    else -> {
                        val highlightStart = localStart.coerceIn(0, text.length)
                        val highlightEnd   = localEnd.coerceIn(0, text.length)
                        // ইতিমধ্যে বলা অংশ — হালকা ফিকে রঙ (পড়া শেষ বোঝানোর জন্য)
                        if (highlightStart > 0) {
                            withStyle(SpanStyle(color = baseColor.copy(alpha = 0.38f))) {
                                append(text.substring(0, highlightStart))
                            }
                        }
                        // বর্তমান word — হাইলাইট রঙ + bold + সামান্য background tint
                        if (highlightEnd > highlightStart) {
                            withStyle(
                                SpanStyle(
                                    color = Indigo600,
                                    fontWeight = FontWeight.ExtraBold,
                                    background = Indigo600.copy(alpha = 0.16f)
                                )
                            ) {
                                append(text.substring(highlightStart, highlightEnd))
                            }
                        }
                        // বাকি অংশ — যা এখনো বলা হয়নি, স্বাভাবিক রঙ
                        if (highlightEnd < text.length) {
                            withStyle(SpanStyle(color = baseColor)) {
                                append(text.substring(highlightEnd))
                            }
                        }
                    }
                }
            }
            annotateEnglishWords(this, text)
        }
    }

    SelectionContainer(modifier = modifier) {
        ClickableText(
            text = annotated,
            style = androidx.compose.ui.text.TextStyle(
                fontSize   = fontSize.sp,
                fontWeight = fontWeight,
                fontFamily = NotoSansBengali,
                lineHeight = (fontSize + 7).sp
            ),
            onClick = { offset ->
                annotated.getStringAnnotations("EN_WORD", offset, offset).firstOrNull()?.let { ann ->
                    com.hanif.smartstudy.util.TtsManager.speakWord(ann.item)
                }
            }
        )
    }
}

// ── ফিক্স (Study_Database-এর আসল ডেটা যাচাই করে কনফার্ম): QBank "Exam Paper"
// স্ক্রিনে (QBankExamPaperScreen.kt) formatStyle == "highlight"/"fillblank" অনুযায়ী
// বিশেষ রেন্ডারিং আছে (single "*word*" / single "_word_" মার্কআপ পার্স করে বোল্ড+
// আন্ডারলাইন করে দেখায়), কিন্তু এই শেয়ার্ড QuestionText — যেটা Quiz/QBank-list/Study
// তিনটা মোডেই ব্যবহৃত হয় — সেটা করত না। বর্তমানে Quiz/Study-তে এই formatStyle-এর কোনো
// ডেটা না থাকলেও (শুধু QBank-এ আছে), ভবিষ্যতে admin এই ফরম্যাট Quiz/Study-তেও ব্যবহার
// করলে সেটা ঠিকভাবে দেখানোর জন্য এখানেও একই (ফিক্সড) regex রাখা হলো — সামঞ্জস্যপূর্ণ
// থাকার জন্য QBankExamPaperScreen.kt-এর regex-এর সাথে হুবহু মিলিয়ে (single "*"/single "_")।
private val SharedHighlightRegex = Regex("\\*(.+?)\\*")
private val SharedFillBlankRegex = Regex("_(.+?)_")
private val SharedLegacyBlankRegex = Regex("_{2,}|\\.{4,}|…{2,}")

// ── জেনেরিক বোল্ড/ইটালিক/আন্ডারলাইন মার্কডাউন (**, __, ++, <b>/<i>/<u>/<mark>)
// টেক্সটে আছে কিনা — দ্রুত চেক, parseRichAnnotated() অযথা প্রতিটা সাধারণ প্রশ্নে
// না চালিয়ে শুধু যেখানে সত্যিই মার্কআপ আছে সেখানেই চালানোর জন্য ──
private fun hasGenericMarkup(text: String): Boolean =
    text.contains("**") || text.contains("__") || text.contains("++") ||
    text.contains("<b>") || text.contains("<i>") || text.contains("<u>") ||
    text.contains("<mark>") || text.contains("<li>")

private fun buildQuestionHighlight(raw: String): AnnotatedString = buildAnnotatedString {
    var lastEnd = 0
    for (m in SharedHighlightRegex.findAll(raw)) {
        append(raw.substring(lastEnd, m.range.first))
        withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = Indigo600)) {
            append(m.groupValues[1])
        }
        lastEnd = m.range.last + 1
    }
    append(raw.substring(lastEnd))
}

private fun buildQuestionFillBlank(question: String, answer: String): AnnotatedString? {
    val blankRange = SharedFillBlankRegex.find(question)?.range
        ?: SharedLegacyBlankRegex.find(question)?.range
        ?: return null
    return buildAnnotatedString {
        append(question.substring(0, blankRange.first))
        withStyle(SpanStyle(fontWeight = FontWeight.Bold, textDecoration = TextDecoration.Underline)) {
            append(answer)
        }
        append(question.substring(blankRange.last + 1))
    }
}

@Composable
fun QuestionText(
    text: String,
    modifier: Modifier = Modifier,
    ttsKey: String? = null,
    ttsOffset: Int = 0,
    formatStyle: String = "",
    answerForBlank: String = "",
    // ── Study Nav Phase 2: রিডার ফন্ট-স্কেল (1f = আগের আকার) ──
    fontScale: Float = 1f
) {
    val richFormatted = remember(text, formatStyle, answerForBlank) {
        when {
            formatStyle == "fillblank" && answerForBlank.isNotBlank() -> buildQuestionFillBlank(text, answerForBlank)
            formatStyle == "highlight" -> buildQuestionHighlight(text)
            // ── ফিচার সম্পূর্ণ: জেনেরিক **বোল্ড**/*ইটালিক*/__আন্ডারলাইন__ মার্কডাউন —
            // parseRichAnnotated() (আগে শুধু MediaViewer.kt-এ ব্যবহার হতো) এখন
            // প্রশ্নের কার্ডেও কাজ করবে। এটা শুধু তখনই চালানো হয় যখন টেক্সটে আসলেই
            // এই মার্কআপ চিহ্ন থাকে (hasGenericMarkup চেক) — নাহলে সাধারণ প্রশ্নে
            // (মার্কআপ নেই) SelectableSmartText-এর ইংরেজি-শব্দ-ট্যাপ-TTS ফিচার
            // আগের মতোই কাজ করে, কিছু হারায় না। formatStyle == "highlight"-এর
            // single "*word*" সিনট্যাক্সের সাথে conflict এড়াতে এই ব্রাঞ্চ শুধু
            // fillblank/highlight *না* হলেই চেক হয় (উপরের ২টা branch already
            // single-asterisk হাইলাইট সামলে নিয়েছে)। ──
            hasGenericMarkup(text) -> parseRichAnnotated(text, 14f)
            else -> null
        }
    }
    // ── গণিত রেন্ডার ফিক্স: a^3, x^2, x_1, sqrt(x), \frac{a}{b}, $...$ এখন নেটিভ MathText-এ
    // (অফলাইন, সুপারস্ক্রিপ্টসহ)। শুধু জটিল LaTeX (\int, \sum, matrix...) MathWebView-তে যায়। ──
    val hasMath = remember(text) { hasMathMarkup(text) }
    val heavyLatex = remember(text) { needsHeavyMath(text) }
    if (heavyLatex) {
        MathWebView(latex = text, modifier = modifier.fillMaxWidth().heightIn(min = 40.dp, max = 400.dp))
    } else if (hasMath && formatStyle != "fillblank" && formatStyle != "highlight") {
        MathText(
            text       = text,
            modifier   = modifier,
            fontSize   = (14f * fontScale).sp,
            fontWeight = FontWeight.Bold,
            lineHeight = (22f * fontScale).sp,
            selectable = true
        )
    } else if (richFormatted != null) {
        // highlight/fillblank/জেনেরিক-মার্কডাউন পার্স হয়ে গেছে — সরাসরি সেটাই
        // দেখাও (LaTeX/TTS এখানে প্রযোজ্য না, এই কেসগুলো সবসময় সাধারণ টেক্সট
        // নিয়েই কাজ করে)
        Text(text = richFormatted, fontSize = (14f * fontScale).sp, modifier = modifier)
    } else if (ttsKey != null) {
        HighlightedSpeakingText(text = text, ttsKey = ttsKey, modifier = modifier, fontSize = (14f * fontScale).toInt(), spokenOffset = ttsOffset)
    } else {
        SelectableSmartText(
            text       = text,
            fontSize   = (14f * fontScale).toInt(),
            fontWeight = FontWeight.Bold,
            color      = MaterialTheme.colorScheme.onSurface,
            lineHeight = (22f * fontScale).toInt(),
            modifier   = modifier
        )
    }
}

@Composable
fun MathWebView(latex: String, modifier: Modifier = Modifier) {
    val escaped = remember(latex) {
        latex.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
    }
    val html = """
        <!DOCTYPE html><html><head>
        <meta name="viewport" content="width=device-width,initial-scale=1">
        <script>window.MathJax = { tex: { inlineMath: [['$','$'], ['\\(','\\)']], displayMath: [['$$','$$'], ['\\[','\\]']] } };</script>
        <script src="https://cdn.jsdelivr.net/npm/mathjax@3/es5/tex-chtml.js"></script>
        <style>
          body { font-family: 'Noto Sans Bengali', sans-serif; font-size: 15px;
                 color: #1e293b; margin: 0; padding: 4px 0; word-break: break-word; }
          .MJX-TEX { font-size: 100% !important; }
        </style></head>
        <body>$escaped</body></html>
    """.trimIndent()

    AndroidView(
        modifier = modifier,
        factory  = { ctx ->
            WebView(ctx).apply {
                webViewClient = WebViewClient()
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                setBackgroundColor(android.graphics.Color.TRANSPARENT)
                loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
            }
        },
        update = { it.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null) }
    )
}

@Composable
fun McqOptions(item: QuestionItem, onAnswer: (Int) -> Unit, highlightOption: Int = 0) {
    val answered = item.answerState as? AnswerState.McqSelected
    val options  = listOf(1 to item.optionA, 2 to item.optionB, 3 to item.optionC, 4 to item.optionD)
        .filter { it.second.isNotBlank() }
    // সঠিক অপশন একটাই index — লেখা মিলিয়ে একাধিক সবুজ হওয়া চলবে না
    val correctIdx = item.correctOptionIndex()

    val surfaceColor = MaterialTheme.colorScheme.surface
    val surfaceVariantColor = MaterialTheme.colorScheme.surfaceVariant
    val onSurfaceColor = MaterialTheme.colorScheme.onSurface
    val onSurfaceVariantColor = MaterialTheme.colorScheme.onSurfaceVariant
    val isDark = LocalDarkMode.current.value
    val correctBg = if (isDark) Color(0xFF052E16) else Color(0xFFF0FDF4)
    val wrongBg   = if (isDark) Color(0xFF3D1010) else Color(0xFFFFF1F2)

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEach { (n, text) ->
            val isSelected  = answered?.option == n
            val isCorrectOpt = n == correctIdx
            val bg = when {
                answered == null        -> surfaceColor
                isSelected && answered.isCorrect  -> correctBg
                isSelected && !answered.isCorrect -> wrongBg
                !isSelected && isCorrectOpt && answered != null -> correctBg
                else -> surfaceVariantColor
            }
            val border = when {
                answered == null        -> onSurfaceColor.copy(alpha = 0.2f)
                isSelected && answered.isCorrect  -> GreenOk
                isSelected && !answered.isCorrect -> RedWrong
                !isSelected && isCorrectOpt && answered != null -> GreenOk
                else -> onSurfaceColor.copy(alpha = 0.2f)
            }
            val textColor = when {
                answered == null -> onSurfaceColor
                isSelected && answered.isCorrect  -> Color(0xFF166534)
                isSelected && !answered.isCorrect -> Color(0xFF9F1239)
                !isSelected && isCorrectOpt && answered != null -> Color(0xFF166534)
                else -> onSurfaceVariantColor
            }
            val icon = when {
                answered == null -> listOf("A","B","C","D").getOrNull(n - 1) ?: "?"
                isSelected && answered.isCorrect  -> "✓"
                isSelected && !answered.isCorrect -> "✗"
                !isSelected && isCorrectOpt && answered != null -> "✓"
                else -> listOf("A","B","C","D").getOrNull(n - 1) ?: "?"
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(bg)
                    .border(1.5.dp, border, RoundedCornerShape(12.dp))
                    // ── এক্সটার্নাল কিবোর্ড: ↑/↓ দিয়ে বাছা অপশনের হাইলাইট (Enter চাপলে কনফার্ম) ──
                    .then(if (answered == null && highlightOption == n)
                        Modifier.border(3.dp, Indigo600, RoundedCornerShape(12.dp)) else Modifier)
                    .then(if (answered == null) Modifier.clickable { onAnswer(n) } else Modifier)
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier.size(24.dp).clip(CircleShape)
                        .background(border.copy(alpha = 0.15f))
                        .border(1.dp, border, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(icon, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = border)
                }
                Spacer(Modifier.width(8.dp))
                if (hasMathMarkup(text)) {
                    MathText(text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                        color = textColor, lineHeight = 20.sp,
                        modifier = Modifier.weight(1f))
                } else {
                    Text(text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                        color = textColor, fontFamily = NotoSansBengali, lineHeight = 17.sp,
                        modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
fun WrittenInput(item: QuestionItem, onSubmit: (String) -> Int, onDraftChange: (String) -> Unit = {}) {
    val submitted = item.answerState as? AnswerState.WrittenSubmitted
    val recorded  = item.answerState as? AnswerState.WrittenRecorded
    var text by remember { mutableStateOf("") }
    var matchPct by remember { mutableStateOf(0) }

    if (recorded != null) {
        // Model Test-এর written প্রশ্ন — অটো-চেক নেই, শুধু "সংরক্ষিত হয়েছে" দেখাও
        val isDark = LocalDarkMode.current.value
        Card(
            shape  = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (isDark) Color(0xFF0C2A24) else Color(0xFFF0FDF4)
            ),
            border = BorderStroke(1.dp, Color(0xFF059669))
        ) {
            Column(Modifier.padding(12.dp)) {
                Text("✅ উত্তর সংরক্ষিত হয়েছে", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold,
                    color = Color(0xFF059669), fontFamily = NotoSansBengali)
                if (recorded.userText.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text("তোমার উত্তর: ${recorded.userText}", fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = NotoSansBengali, lineHeight = 16.sp)
                }
            }
        }
    } else if (submitted != null) {
        val isCorrect = submitted.isCorrect
        val isDark = LocalDarkMode.current.value
        Card(
            shape  = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(
                containerColor = when {
                    isCorrect && isDark  -> Color(0xFF052E16)
                    isCorrect            -> Color(0xFFF0FDF4)
                    !isCorrect && isDark -> Color(0xFF3D1010)
                    else                 -> Color(0xFFFFF1F2)
                }
            ),
            border = BorderStroke(1.dp, if (isCorrect) GreenOk else RedWrong)
        ) {
            Column(Modifier.padding(12.dp)) {
                Text(
                    "${if (isCorrect) "✅" else "❌"} : ${submitted.matchPct}%",
                    fontSize   = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color      = if (isCorrect) Color(0xFF166534) else Color(0xFF9F1239),
                    fontFamily = NotoSansBengali
                )
                if (submitted.userText.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text("তোমার উত্তর: ${submitted.userText}", fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = NotoSansBengali, lineHeight = 16.sp)
                }
            }
        }
    } else {
        OutlinedTextField(
            value         = text,
            // টাইমার শেষ হয়ে অটো-সাবমিট হয়ে গেলেও এই ড্রাফট টেক্সট হারিয়ে না যাক —
            // প্রতি কি-স্ট্রোকে ViewModel-এ জমা রাখা হয় (submit বাটন চাপার আগেই)
            onValueChange = { text = it; onDraftChange(it) },
            modifier      = Modifier.fillMaxWidth(),
            minLines      = 2,
            maxLines      = 5,
            placeholder   = { Text("এখানে তোমার উত্তর লিখো...", fontFamily = NotoSansBengali,
                color = Color(0xFFCBD5E1)) },
            shape         = RoundedCornerShape(12.dp),
            colors        = OutlinedTextFieldDefaults.colors(
                focusedBorderColor   = Indigo600,
                unfocusedBorderColor = Color(0xFFE2E8F0)
            )
        )
        Spacer(Modifier.height(8.dp))
        Button(
            onClick  = { if (text.isNotBlank()) { matchPct = onSubmit(text) } },
            modifier = Modifier.fillMaxWidth(),
            shape    = RoundedCornerShape(12.dp),
            colors   = ButtonDefaults.buttonColors(containerColor = Indigo600)
        ) {
            Text("🔍 উত্তর মিলিয়ে দেখো", fontFamily = NotoSansBengali, fontWeight = FontWeight.ExtraBold)
        }
    }
}

// ────────────────────────────────────────────────────────────────
// Model Test — Written প্রশ্ন: টাইপ করে মেলানোর বদলে "উত্তর দেখুন" বাটনে
// আসল উত্তর দেখানো হয়, তারপর ইউজার নিজেই "ঠিক পেরেছি" / "ভুল হয়েছে" ট্যাপ করে —
// এতে MCQ-এর মতোই সরাসরি correct/wrong ধরা পড়ে, ফলে একই টেস্টে MCQ+Written মিশিয়ে
// দিলেও রেজাল্ট সঠিকভাবে হিসাব করা যায়।
// ────────────────────────────────────────────────────────────────
@Composable
fun WrittenRevealSelfGrade(item: QuestionItem, onGrade: (Boolean) -> Unit) {
    val submitted = item.answerState as? AnswerState.WrittenSubmitted
    var isRevealed by remember(item.id) { mutableStateOf(false) }
    val isDark = LocalDarkMode.current.value

    when {
        submitted != null -> {
            // ── আগেই গ্রেড হয়ে গেছে — ফলাফল দেখাও ──
            val isCorrect = submitted.isCorrect
            Card(
                shape  = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(
                    containerColor = when {
                        isCorrect && isDark  -> Color(0xFF052E16)
                        isCorrect            -> Color(0xFFF0FDF4)
                        !isCorrect && isDark -> Color(0xFF3D1010)
                        else                 -> Color(0xFFFFF1F2)
                    }
                ),
                border = BorderStroke(1.dp, if (isCorrect) GreenOk else RedWrong)
            ) {
                Text(
                    if (isCorrect) "✅ ঠিক পেরেছেন" else "❌ ভুল হয়েছে",
                    fontSize = 13.sp, fontWeight = FontWeight.ExtraBold,
                    color = if (isCorrect) Color(0xFF166534) else Color(0xFF9F1239),
                    fontFamily = NotoSansBengali,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }
        !isRevealed -> {
            // ── প্রথম ধাপ: শুধু "উত্তর দেখুন" বাটন — অপশন/টাইপিং কিছুই নেই ──
            Button(
                onClick  = { isRevealed = true },
                modifier = Modifier.fillMaxWidth(),
                shape    = RoundedCornerShape(12.dp),
                colors   = ButtonDefaults.buttonColors(containerColor = Indigo600)
            ) {
                Icon(Icons.Default.Visibility, null, tint = Color.White, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("উত্তর দেখুন", fontFamily = NotoSansBengali, fontWeight = FontWeight.ExtraBold, color = Color.White)
            }
        }
        else -> {
            // ── দ্বিতীয় ধাপ: উত্তর দেখানো হলো, এবার ইউজার নিজেই বিচার করবে ──
            Column {
                if (item.answer.isNotBlank()) {
                    Card(
                        shape  = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (isDark) Color(0xFF1E293B) else Color(0xFFF1F5F9)
                        )
                    ) {
                        Text(item.answer, fontSize = 13.sp, fontFamily = NotoSansBengali,
                            color = MaterialTheme.colorScheme.onSurface, lineHeight = 18.sp,
                            modifier = Modifier.padding(12.dp))
                    }
                    Spacer(Modifier.height(10.dp))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick  = { onGrade(true) },
                        modifier = Modifier.weight(1f),
                        shape    = RoundedCornerShape(12.dp),
                        colors   = ButtonDefaults.buttonColors(containerColor = GreenOk)
                    ) {
                        Text("✅ ঠিক পেরেছি", fontFamily = NotoSansBengali, fontWeight = FontWeight.ExtraBold, color = Color.White)
                    }
                    Button(
                        onClick  = { onGrade(false) },
                        modifier = Modifier.weight(1f),
                        shape    = RoundedCornerShape(12.dp),
                        colors   = ButtonDefaults.buttonColors(containerColor = RedWrong)
                    ) {
                        Text("❌ ভুল হয়েছে", fontFamily = NotoSansBengali, fontWeight = FontWeight.ExtraBold, color = Color.White)
                    }
                }
            }
        }
    }
}

// ────────────────────────────────────────────────────────────────
// QBank — Written প্রশ্ন: Study-র রিকল-টাইপিং মোডের মতোই সরাসরি টাইপ-বক্স
// দেখা যায় (আলাদা কীবোর্ড আইকন টগল ছাড়াই), টাইপ করে Enter/বাটনে জমা দিলে
// আসল উত্তর দেখা যায় এবং সাথে সাথে AI দিয়ে অটো-চেক শুরু হয় (Settings-এ সেভ
// করা key থাকলে)। AI ঠিক/ভুল ধরতে পারলে সেই ফলাফল ৫ সেকেন্ড দেখানো হয়,
// তারপর অটো এগিয়ে যায় (পরের প্রশ্নে স্ক্রল — QuestionListScreen-এ)। AI key
// না থাকলে বা চেষ্টা ব্যর্থ হলে সাথে সাথেই ম্যানুয়াল ঠিক/ভুল বাটনে ফলব্যাক
// করে। সবশেষে ফলাফল আগের মতোই QBank-এর রেজাল্ট স্ক্রিনে গণনা হয়ে যায়
// (AnswerState.WrittenSubmitted-ই ব্যবহার হয়, তাই submitQuiz() এ MCQ-র
// মতোই সঠিক/ভুল হিসাব হয়)।
// ────────────────────────────────────────────────────────────────
@Composable
fun WrittenAiRecallCheck(
    item             : QuestionItem,
    onGrade          : (Boolean) -> Unit,
    onAiGradeWritten : (suspend (question: String, correctAnswer: String, userAnswer: String) -> Boolean?)? = null
) {
    val submitted = item.answerState as? AnswerState.WrittenSubmitted
    val isDark = LocalDarkMode.current.value

    var typedAnswer by remember(item.id) { mutableStateOf("") }
    var isRevealed   by remember(item.id) { mutableStateOf(false) }
    var aiChecking   by remember(item.id) { mutableStateOf(false) }
    var aiFailed     by remember(item.id) { mutableStateOf(false) }
    var aiVerdict    by remember(item.id) { mutableStateOf<Boolean?>(null) }
    var graded       by remember(item.id) { mutableStateOf(false) }

    // ── উত্তর প্রকাশ হওয়ার সাথে সাথেই AI দিয়ে অটো-চেক শুরু হয়। key না থাকলে
    // সরাসরি ম্যানুয়াল বাটনে ফলব্যাক করে। AI ঠিক/ভুল বলতে পারলে সেই ফলাফল
    // ৫ সেকেন্ড দেখিয়ে তারপর onGrade() কল করে চূড়ান্ত করা হয় ──
    if (submitted == null && isRevealed) {
        LaunchedEffect(item.id, isRevealed) {
            if (!graded && !aiFailed && aiVerdict == null) {
                if (onAiGradeWritten == null) {
                    aiFailed = true
                } else {
                    aiChecking = true
                    val verdict = runCatching {
                        onAiGradeWritten(item.question, item.answer, typedAnswer)
                    }.getOrNull()
                    aiChecking = false
                    if (verdict != null) {
                        aiVerdict = verdict
                        kotlinx.coroutines.delay(5000)
                        graded = true
                        onGrade(verdict)
                    } else {
                        aiFailed = true
                    }
                }
            }
        }
    }

    when {
        submitted != null -> {
            // ── আগেই গ্রেড হয়ে গেছে — ফলাফল দেখাও ──
            val isCorrect = submitted.isCorrect
            Card(
                shape  = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(
                    containerColor = when {
                        isCorrect && isDark  -> Color(0xFF052E16)
                        isCorrect            -> Color(0xFFF0FDF4)
                        !isCorrect && isDark -> Color(0xFF3D1010)
                        else                 -> Color(0xFFFFF1F2)
                    }
                ),
                border = BorderStroke(1.dp, if (isCorrect) GreenOk else RedWrong)
            ) {
                Column(Modifier.padding(12.dp)) {
                    Text(
                        if (isCorrect) "✅ ঠিক হয়েছে" else "❌ ভুল হয়েছে",
                        fontSize   = 13.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color      = if (isCorrect) Color(0xFF166534) else Color(0xFF9F1239),
                        fontFamily = NotoSansBengali
                    )
                    if (submitted.userText.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "তোমার উত্তর: ${submitted.userText}", fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontFamily = NotoSansBengali, lineHeight = 16.sp
                        )
                    }
                }
            }
        }
        !isRevealed -> {
            // ── সরাসরি টাইপ-বক্স — কীবোর্ড আইকন টগলের দরকার নেই ──
            OutlinedTextField(
                value         = typedAnswer,
                onValueChange = { typedAnswer = it },
                modifier      = Modifier.fillMaxWidth(),
                minLines      = 2,
                maxLines      = 5,
                placeholder   = {
                    Text(
                        "এখানে তোমার উত্তর লিখো...", fontFamily = NotoSansBengali,
                        color = Color(0xFFCBD5E1)
                    )
                },
                shape           = RoundedCornerShape(12.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { isRevealed = true }),
                colors          = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor   = Indigo600,
                    unfocusedBorderColor = Color(0xFFE2E8F0)
                )
            )
            Spacer(Modifier.height(8.dp))
            Button(
                onClick  = { isRevealed = true },
                modifier = Modifier.fillMaxWidth(),
                shape    = RoundedCornerShape(12.dp),
                colors   = ButtonDefaults.buttonColors(containerColor = Indigo600)
            ) {
                Text("🔍 উত্তর মিলিয়ে দেখো", fontFamily = NotoSansBengali, fontWeight = FontWeight.ExtraBold)
            }
        }
        else -> {
            Column {
                if (item.answer.isNotBlank()) {
                    Card(
                        shape  = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (isDark) Color(0xFF1E293B) else Color(0xFFF1F5F9)
                        )
                    ) {
                        Column(Modifier.padding(12.dp)) {
                            Text(
                                item.answer, fontSize = 13.sp, fontFamily = NotoSansBengali,
                                color = MaterialTheme.colorScheme.onSurface, lineHeight = 18.sp
                            )
                            if (typedAnswer.isNotBlank()) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    "তোমার উত্তর: $typedAnswer", fontSize = 12.sp,
                                    fontFamily = NotoSansBengali,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 16.sp
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }

                // ── AI অটো-চেক চলাকালীন লোডিং ইন্ডিকেটর ──
                if (aiChecking) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment     = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Indigo600)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "🤖 AI দিয়ে যাচাই করা হচ্ছে…",
                            fontFamily = NotoSansBengali, fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                }

                // ── AI ফলাফল (ঠিক/ভুল) — ৫ সেকেন্ড দেখানো হয়, তারপর onGrade()
                // কল হয়ে অটো পরের প্রশ্নে চলে যায় (QuestionListScreen-এ স্ক্রল) ──
                if (aiVerdict != null && !graded) {
                    val verdictIsCorrect = aiVerdict == true
                    Card(
                        shape  = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = (if (verdictIsCorrect) GreenOk else RedWrong).copy(alpha = 0.12f)
                        ),
                        border = BorderStroke(1.dp, if (verdictIsCorrect) GreenOk else RedWrong)
                    ) {
                        Text(
                            if (verdictIsCorrect) "✅ ঠিক হয়েছে (AI)" else "❌ ভুল হয়েছে (AI)",
                            fontSize   = 13.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color      = if (verdictIsCorrect) GreenOk else RedWrong,
                            fontFamily = NotoSansBengali,
                            textAlign  = androidx.compose.ui.text.style.TextAlign.Center,
                            modifier   = Modifier.padding(12.dp).fillMaxWidth()
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                }

                // ── AI ব্যর্থ হলে (key নেই / চেষ্টা ব্যর্থ) সাথে সাথেই ম্যানুয়াল
                // ঠিক/ভুল বাটন — ইউজার নিজেই বেছে নেবে ──
                if (aiFailed && !graded) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick  = { graded = true; onGrade(true) },
                            modifier = Modifier.weight(1f),
                            shape    = RoundedCornerShape(12.dp),
                            colors   = ButtonDefaults.buttonColors(containerColor = GreenOk)
                        ) {
                            Text("✅ ঠিক হয়েছে", fontFamily = NotoSansBengali, fontWeight = FontWeight.ExtraBold, color = Color.White)
                        }
                        Button(
                            onClick  = { graded = true; onGrade(false) },
                            modifier = Modifier.weight(1f),
                            shape    = RoundedCornerShape(12.dp),
                            colors   = ButtonDefaults.buttonColors(containerColor = RedWrong)
                        ) {
                            Text("❌ ভুল হয়েছে", fontFamily = NotoSansBengali, fontWeight = FontWeight.ExtraBold, color = Color.White)
                        }
                    }
                }
            }
        }
    }
}

// ────────────────────────────────────────────────────────────────
// "Nordic Pastel" ইনফো-বক্স টেমপ্লেট — উত্তর / ব্যাখ্যা / টেকনিক
// তিনটাই একই কাঠামো শেয়ার করে, শুধু রং আর আইকন বদলায়:
//   ● বর্ডার-বিহীন, সফট-ফিল করা পেস্টেল ব্যাকগ্রাউন্ড (border দিয়ে "আলাদা" করার
//     বদলে হালকা রঙের container ব্যবহার করা হয়েছে — এটাই Nordic/Scandinavian
//     ডিজাইনের মূল কৌশল: contrast না বাড়িয়ে soft tonal separation)
//   ● বাম পাশে ছোট circular icon-badge (রঙের ভরাট বৃত্তে সাদা আইকন) —
//     টেক্সট-লেবেলের বদলে আইকন হওয়ায় স্ক্যান করা সহজ হয়
//   ● 16dp corner radius — 12dp এর চেয়ে বেশি বৃত্তাকার, নরম/friendly অনুভূতি দেয়
//   ● heading + body এর মধ্যে alpha-tuned রঙ — heading পূর্ণ-স্যাচুরেশন accent,
//     body টেক্সট থিমের onSurface (soft charcoal, pure black নয়)
//
// ── collapsible support ──
//   collapsible = true হলে পুরো হেডার রো-টা একটা বাটন হয়ে যায়:
//   ট্যাপ করলে expanded টগল হয়। ডিফল্ট অবস্থায় (startExpanded = false)
//   শুধু হেডার (আইকন-ব্যাজ + লেখা + নিচমুখী ▾ chevron) দেখা যায়,
//   ভেতরের content() হাইড থাকে — যতক্ষণ না ইউজার ট্যাপ করছে।
//   এই আচরণ Admin/সাধারণ — সব ইউজারের জন্য সমান।
// ────────────────────────────────────────────────────────────────
@Composable
private fun NordicInfoBox(
    heading       : String,
    icon          : androidx.compose.ui.graphics.vector.ImageVector,
    accent        : Color,
    tint          : Color,
    onEdit        : (() -> Unit)?,
    collapsible   : Boolean = false,
    startExpanded : Boolean = true,
    extraAction   : (@Composable () -> Unit)? = null,
    // ── ঐচ্ছিক স্টাইল (ডিফল্টে আগের চেহারাই) — ব্যাখ্যা/টেকনিক বক্সের জন্য আলাদা, স্পষ্ট রঙ ──
    borderColor   : Color? = null,
    barColor      : Color? = null,
    headingColor  : Color? = null,
    headingSize   : androidx.compose.ui.unit.TextUnit = 13.sp,
    elevation     : androidx.compose.ui.unit.Dp = 0.dp,
    content       : @Composable () -> Unit
) {
    var expanded by remember { mutableStateOf(startExpanded) }
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(220, easing = FastOutSlowInEasing),
        label = "explanationChevron"
    )

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = tint,
        border = borderColor?.let { androidx.compose.foundation.BorderStroke(1.dp, it) },
        shadowElevation = elevation
    ) {
        Column(
            Modifier
                .then(
                    if (barColor != null)
                        Modifier.drawBehind {
                            drawRect(barColor, size = androidx.compose.ui.geometry.Size(5.dp.toPx(), size.height))
                        }
                    else Modifier
                )
                .then(
                    if (collapsible)
                        Modifier.clickable(
                            indication = null,
                            interactionSource = remember { MutableInteractionSource() }
                        ) { expanded = !expanded }
                    else Modifier
                )
                .padding(start = if (barColor != null) 19.dp else 14.dp, end = 14.dp, top = 12.dp, bottom = 12.dp)
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(accent),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(icon, null, tint = Color.White, modifier = Modifier.size(13.dp))
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        heading, fontSize = headingSize,
                        fontWeight = if (headingColor != null) FontWeight.ExtraBold else FontWeight.Bold,
                        color = headingColor ?: accent, fontFamily = NotoSansBengali
                    )
                    if (collapsible) {
                        Spacer(Modifier.width(4.dp))
                        // ── এই ▾ চিহ্নটাই বাটন — নিচের দিকে মুখ করা থাকে যাতে বোঝা
                        //    যায় চাপলে এর নিচে ব্যাখ্যা খুলবে; খোলা থাকলে উপরে ঘুরে যায় ──
                        Icon(
                            Icons.Default.KeyboardArrowDown, null,
                            tint = accent,
                            modifier = Modifier
                                .size(18.dp)
                                .graphicsLayer { rotationZ = chevronRotation }
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (onEdit != null) AdminBoxEditIcon(accent, onEdit)
                    if (extraAction != null) extraAction()
                }
            }
            AnimatedVisibility(visible = !collapsible || expanded) {
                Column {
                    Spacer(Modifier.height(6.dp))
                    content()
                }
            }
        }
    }
}

@Composable
fun AnswerBox(
    text        : String,
    ttsKey      : String? = null,
    ttsOffset   : Int = 0,
    onEdit      : (() -> Unit)? = null,
    isStudyDone : Boolean = false,
    onStudyDone : (() -> Unit)? = null,
    reader      : StudyReaderSettings? = null
) {
    NordicInfoBox(
        heading = "উত্তর",
        icon    = Icons.Default.CheckCircle,
        accent  = NordicSage,
        tint    = NordicSageTint,
        onEdit  = onEdit,
        extraAction = if (onStudyDone != null) ({ StudyDoneCheckIcon(isStudyDone, onStudyDone) }) else null
    ) {
        if (ttsKey != null) {
            HighlightedSpeakingText(
                text      = text,
                ttsKey    = ttsKey,
                fontSize  = reader?.scaledSp(13) ?: 13,
                fontWeight = FontWeight.Medium,
                baseColor = NordicInk,
                spokenOffset = ttsOffset
            )
        } else {
            RichContentText(
                text      = text,
                textColor = NordicInk,
                fontSize  = 13,
                reader    = reader
            )
        }
    }
}

// ── ব্যাখ্যা বক্স — সাধারণ ইউজারের জন্য ডিফল্টভাবে বন্ধ/হাইড থাকে, বাটনে
//    চাপলে খোলে। এডমিনের জন্য সবসময় খোলা থাকবে — বাটনের দরকার নেই। ──
@Composable
fun ExplanationBox(text: String, onEdit: (() -> Unit)? = null, isAdmin: Boolean = false, reader: StudyReaderSettings? = null, forceOpen: Boolean = false) {
    // ── রঙ: নীল পটভূমি + গাঢ় লেখা (আগে ধূসর লেখা হালকা নীলে মিশে যেত); ডার্ক মোডে আলাদা প্যালেট ──
    val dark = LocalDarkMode.current.value
    val tint    = if (dark) Color(0xFF1B2740) else Color(0xFFEEF4FF)
    val accent  = if (dark) Color(0xFF60A5FA) else Color(0xFF2563EB)
    val border  = if (dark) Color(0xFF2F4673) else Color(0xFFBFD2F5)
    val heading = if (dark) Color(0xFF93C5FD) else Color(0xFF1E40AF)
    val body    = if (dark) Color(0xFFE5E7EB) else Color(0xFF1F2937)
    NordicInfoBox(
        heading       = "ব্যাখ্যা",
        icon          = Icons.Default.MenuBook,
        accent        = accent,
        tint          = tint,
        onEdit        = onEdit,
        // ── Fix 3: forceOpen হলে কোলাপস-বাটন ছাড়াই সরাসরি খোলা দেখাবে ──
        collapsible   = if (forceOpen) false else !isAdmin,
        startExpanded = if (forceOpen) true else isAdmin,
        borderColor   = border,
        barColor      = accent,
        headingColor  = heading,
        headingSize   = 14.sp
    ) {
        RichContentText(
            text      = text,
            textColor = body,
            fontSize  = 14,
            reader    = reader
        )
    }
}

// ── টেকনিক বক্স — সাধারণ ইউজারের জন্য ব্যাখ্যার মতোই কোলাপসিবল, ডিফল্ট বন্ধ।
//    এডমিনের জন্য সবসময় খোলা থাকবে — বাটনের দরকার নেই।
//    খালি/ফাঁকা টেকনিক থাকলে এই ফাংশনই কল হয় না — কল-সাইটে আগে থেকেই
//    `item.technique.isNotBlank()` চেক করা আছে, তাই টেকনিক না থাকলে
//    বাটনও দেখা যাবে না (স্বয়ংক্রিয়ভাবেই)। ──
@Composable
fun TechniqueBox(text: String, onEdit: (() -> Unit)? = null, isAdmin: Boolean = false, reader: StudyReaderSettings? = null) {
    if (text.isBlank()) return
    // ── টেকনিক: উজ্জ্বল হলুদ-অ্যাম্বার বক্স + মোটা বর্ডার + ছায়া + গাঢ় বাদামি লেখা —
    // যেন ব্যাখ্যার চেয়ে আলাদা ও সহজে চোখে পড়ে (মনে রাখার ট্রিকটাই আসল জিনিস) ──
    val dark = LocalDarkMode.current.value
    val tint    = if (dark) Color(0xFF3D2C05) else Color(0xFFFFF3C4)
    val accent  = if (dark) Color(0xFFFBBF24) else Color(0xFFF59E0B)
    val heading = if (dark) Color(0xFFFCD34D) else Color(0xFF92400E)
    val body    = if (dark) Color(0xFFFFF1C2) else Color(0xFF3B2A00)
    NordicInfoBox(
        heading       = "মনে রাখার টেকনিক",
        icon          = Icons.Default.Lightbulb,
        accent        = accent,
        tint          = tint,
        onEdit        = onEdit,
        collapsible   = !isAdmin,
        startExpanded = isAdmin,
        borderColor   = accent,
        barColor      = accent,
        headingColor  = heading,
        headingSize   = 15.sp,
        elevation     = 3.dp
    ) {
        RichContentText(
            text      = text,
            textColor = body,
            fontSize  = 14,
            reader    = reader
        )
    }
}

@Composable
fun UserTechniqueSection(
    questionId  : String,
    currentUser : User?,
    questionPreview : String = "",          // ড্রাফট স্ট্রিপে কোন প্রশ্নের ড্রাফট তা দেখাতে
    allowAdd    : Boolean = true,           // false হলে "+" যোগ বাটন/ড্রাফট-স্ট্রিপ আসবে না (টেস্ট স্ক্রিন)
    openSignal  : Boolean = false,          // Ctrl+T — ডায়ালগ সরাসরি খোলো
    onSignalConsumed: () -> Unit = {},      // ডায়ালগ বন্ধ হলে সিগন্যাল রিসেট
    headerStart : (@Composable () -> Unit)? = null  // হেডার রো-র বাঁয়ে বসবে (যেমন Explanation ব্যর্থ নোট)
) {
    if (questionId.isBlank() || currentUser == null) return
    // ── UX ফিক্স ("ছবি আপলোড সবার জন্য available হওয়া উচিত না"): টেকনিক/ব্যাখ্যা
    // টেক্সট যোগ করা community ফিচার হিসেবে সব ইউজারের জন্যই খোলা থাকবে (আগের
    // মতোই), কিন্তু এর ভেতরের ছবি-আপলোড বাটনটা এখন শুধু Admin দেখবে/ব্যবহার
    // করবে — না হলে যেকোনো ইউজার ইচ্ছামতো GitHub মিডিয়া রিপোতে ছবি জমা করতে
    // পারত (স্টোরেজ/rate-limit/moderation ঝুঁকি) ──
    val isAdminUser = currentUser.canSwitchClass()

    val context        = LocalContext.current
    val scope          = rememberCoroutineScope()
    val myPhone        = currentUser.phone ?: ""
    var techniques     by remember(questionId) { mutableStateOf<List<UserTechnique>>(emptyList()) }
    var isLoading      by remember(questionId) { mutableStateOf(false) }
    var showAddDialog  by remember { mutableStateOf(false) }
    var editTarget     by remember { mutableStateOf<UserTechnique?>(null) }
    var linkSource     by remember { mutableStateOf<UserTechnique?>(null) }   // 🔗 সম্পর্কিত-প্রশ্ন ডায়ালগের উৎস টেকনিক
    var linkAutoClose  by remember { mutableStateOf(false) }                   // সেভের পর নিজে থেকে খুললে, প্রস্তাব না থাকলে চুপচাপ বন্ধ
    LaunchedEffect(openSignal) { if (allowAdd && openSignal && currentUser != null) { editTarget = null; showAddDialog = true } }
    var expanded       by remember { mutableStateOf(false) }
    var feedbackMsg    by remember { mutableStateOf<String?>(null) }

    // ── ড্রাফট: সেভ না করে বন্ধ হলে লেখা এখানে জমে থাকে (দেখো TechniqueDraftStore) ──
    val allDrafts by TechniqueDraftStore.flow(context).collectAsState(initial = emptyList())
    var dialogDraft by remember { mutableStateOf<TechniqueDraft?>(null) }
    var dialogReady by remember { mutableStateOf(false) }
    LaunchedEffect(showAddDialog, editTarget?.id) {
        if (showAddDialog) {
            // ডায়ালগ খোলার আগে ড্রাফট পড়ে নাও, যাতে টাইপ করার সময় লেখা উল্টে না যায়
            dialogDraft = TechniqueDraftStore.get(
                context, TechniqueDraftStore.keyFor(questionId, editTarget?.id, myPhone)
            )
            dialogReady = true
        } else {
            dialogReady = false
            dialogDraft = null
        }
    }

    // ── remote (পাবলিক/অনুমোদিত + নিজের ব্যাকআপ-করা প্রাইভেট) + লোকাল (ফোনে জমে থাকা —
    // sync হোক বা না হোক, সবসময় local mirror) টেকনিক একসাথে মার্জ করো।
    //
    // FIX (Firebase quota): আগে প্রতিবার প্রশ্নে ঢুকলেই (টেকনিক থাকুক বা না থাকুক) Firebase-এ
    // read হতো। এখন questionId-র জন্য Room-এ (technique_cache) একবার fetch হয়ে গেলে —
    // সেটা "চিরকালের জন্য" cache, প্রতিদিন/TTL অনুযায়ী আবার fetch হয় না। cache row না থাকলে
    // (নতুন প্রশ্ন, বা app-ইনস্টলের পর প্রথমবার) শুধু তখনই একবার আনা হয়, আর ব্যর্থ হলে
    // (অফলাইন/নেটওয়ার্ক এরর) cache-এ কিছু লেখা হয় না — যাতে পরের বার আসল চেষ্টাটা আবার হয়।
    // ইউজার চাইলে ম্যানুয়াল রিফ্রেশ আইকনে চেপে একটা প্রশ্নের cache invalidate করে আবার
    // আনতে পারবে (নিচে দেখো)।
    //
    // নিজের প্রাইভেট টেকনিক সবসময় LocalTechniqueStore (local mirror) থেকে আসে — এটা এই
    // cache-এর ওপর নির্ভর করে না, তাই cache পুরনো হলেও নিজের নতুন টেকনিক সাথে সাথেই দেখা যায়।
    // sync হয়ে যাওয়া নিজের entry remote-cache-এও (fetch হওয়ার পর থেকে) থাকতে পারে —
    // distinctBy(id) দিয়ে ডুপ্লিকেট বাদ যায়। ──
    val techniqueCacheDao = remember { com.hanif.smartstudy.data.local.AppDatabase.getInstance(context).techniqueCacheDao() }
    val gsonTech = remember { com.google.gson.Gson() }
    val techListType = remember { object : com.google.gson.reflect.TypeToken<List<UserTechnique>>() {}.type }

    suspend fun loadAll(forceRefresh: Boolean = false): List<UserTechnique> {
        val local = LocalTechniqueStore.getForQuestion(context, questionId, myPhone)

        if (forceRefresh) techniqueCacheDao.invalidate(questionId)
        val cached = techniqueCacheDao.get(questionId)
        val remote: List<UserTechnique> = if (cached != null) {
            try { gsonTech.fromJson(cached.json, techListType) ?: emptyList() } catch (_: Exception) { emptyList() }
        } else {
            val res = FirebaseDataService.fetchTechniquesForQuestion(questionId, myPhone)
            if (res is ApiResult.Success<*>) {
                @Suppress("UNCHECKED_CAST")
                val list = res.data as List<UserTechnique>
                techniqueCacheDao.upsert(
                    com.hanif.smartstudy.data.local.TechniqueCacheEntity(
                        questionId = questionId,
                        json       = gsonTech.toJson(list),
                        fetchedAt  = System.currentTimeMillis()
                    )
                )
                list
            } else emptyList() // অফলাইনে/এরর — cache-এ কিছু লেখা হয়নি, তাই পরেরবার আবার চেষ্টা হবে
        }
        // ── প্রাইভেট টেকনিকের "সংযুক্ত" কপি (শুধু এই ফোনে): অন্য প্রশ্নের আমার প্রাইভেট টেকনিক এই প্রশ্নে দেখাও ──
        val linkedIds = LocalTechniqueLinkStore.getTechIdsForTarget(context, questionId)
        val linkedPrivate = LocalTechniqueStore.getByIds(context, linkedIds.toSet(), myPhone)
            .filter { it.questionId != questionId }
            .map { it.copy(id = "lnk_${it.id}_$questionId", questionId = questionId,
                linkedFrom = it.id, linkedFromQ = it.questionId, synced = false) }
        return (local + remote + linkedPrivate).distinctBy { it.id }.sortedByDescending { it.timestamp }
    }

    LaunchedEffect(questionId) {
        isLoading = true
        techniques = loadAll()
        isLoading = false
    }

    fun refresh() {
        scope.launch { techniques = loadAll() }
    }

    Column {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (headerStart != null) {
                Box(Modifier.weight(1f)) { headerStart() }
            } else if (techniques.isNotEmpty()) {
                TextButton(
                    onClick = { expanded = !expanded },
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                ) {
                    Icon(
                        if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        null, tint = OrangeTech, modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(2.dp))
                    Text(
                        if (expanded) "লুকাও" else "🧠 ${techniques.size}টি ইউজার কনটেন্ট",
                        fontSize = 11.sp, color = OrangeTech, fontFamily = NotoSansBengali,
                        fontWeight = FontWeight.Bold
                    )
                }
            } else {
                Spacer(Modifier.width(1.dp))
            }

            // ── ম্যানুয়াল রিফ্রেশ (কমলা ↻) তুলে দেওয়া হয়েছে — ব্যাখ্যার পাশে আর
            // রিট্রাই আইকন থাকে না (মালিকের নির্দেশ)। ──

            // ── "টেকনিক যোগ করুন" টেক্সট বাটনের জায়গায় ছোট "+" আইকন —
            // ট্যাপ করলে পপআপে ব্যাখ্যা/টেকনিক দুইটাই যোগ করার সুযোগ থাকে।
            // টেস্ট স্ক্রিনে (allowAdd=false) বাটনটাই আসে না — মালিকের নির্দেশ। ──
            if (allowAdd) Surface(
                onClick  = { showAddDialog = true },
                shape    = RoundedCornerShape(99.dp),
                color    = Indigo600.copy(alpha = 0.12f),
                modifier = Modifier.heightIn(min = 36.dp)
            ) {
                Row(
                    Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Add, contentDescription = "টেকনিক যোগ করুন",
                        tint = Indigo600, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("টেকনিক যোগ করুন", fontFamily = NotoSansBengali,
                        fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Indigo600)
                }
            }
        }

        // ── 📝 এই প্রশ্নের অসমাপ্ত ড্রাফট — ট্যাপ করলে যেখানে ছেড়েছিলেন সেখান থেকে শুরু ──
        val visibleDrafts = allDrafts.filter { d ->
            d.questionId == questionId && d.userId == myPhone && d.text.isNotBlank() &&
                (d.existingId.isBlank() || techniques.any { it.id == d.existingId })
        }
        if (allowAdd && !showAddDialog && visibleDrafts.isNotEmpty()) {
            val d0 = visibleDrafts.first()
            Surface(
                onClick = {
                    editTarget = if (d0.existingId.isBlank()) null else techniques.firstOrNull { it.id == d0.existingId }
                    showAddDialog = true
                },
                shape    = RoundedCornerShape(8.dp),
                color    = OrangeTech.copy(alpha = 0.12f),
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
            ) {
                Row(
                    Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("📝", fontSize = 12.sp)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "ড্রাফট আছে — " + d0.text.replace("\n", " ").take(40) + if (d0.text.length > 40) "…" else "",
                        fontSize = 11.sp, color = OrangeTech, fontFamily = NotoSansBengali,
                        fontWeight = FontWeight.Bold, maxLines = 1,
                        modifier = Modifier.weight(1f)
                    )
                    Text("চালিয়ে লিখুন", fontSize = 10.sp, color = OrangeTech, fontFamily = NotoSansBengali)
                }
            }
            Spacer(Modifier.height(4.dp))
        }

        feedbackMsg?.let { msg ->
            LaunchedEffect(msg) {
                kotlinx.coroutines.delay(2500)
                feedbackMsg = null
            }
            Surface(
                shape  = RoundedCornerShape(8.dp),
                color  = GreenOk.copy(alpha = 0.12f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(msg, fontSize = 11.sp, color = GreenOk, fontFamily = NotoSansBengali,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp))
            }
            Spacer(Modifier.height(4.dp))
        }

        if (expanded && techniques.isNotEmpty()) {
            techniques.forEach { t ->
                val isOwn = t.userId == currentUser.phone
                Spacer(Modifier.height(4.dp))
                UserTechniqueCard(
                    technique   = t,
                    isOwn       = isOwn,
                    isAdmin     = isAdminUser,
                    onLinkSuggest = { linkAutoClose = false; linkSource = t },
                    onUnlink    = {
                        scope.launch {
                            if (!t.isPublic) {
                                // প্রাইভেট সংযুক্ত কপি — শুধু ফোনের লিংক সরাও
                                LocalTechniqueLinkStore.unlink(context, t.linkedFrom, questionId)
                            } else {
                                FirebaseDataService.deleteTechnique(questionId, t.id)
                                FirebaseDataService.unlinkTechniqueCopy(t.linkedFrom, questionId)
                            }
                            techniques = loadAll(forceRefresh = true)
                            feedbackMsg = "সংযুক্ত টেকনিক সরানো হয়েছে"
                        }
                    },
                    onEdit      = { editTarget = t; showAddDialog = true },
                    onDelete    = {
                        scope.launch {
                            if (!t.isPublic && !t.isLinkedCopy()) LocalTechniqueLinkStore.removeAll(context, t.id)
                            if (!t.synced) {
                                // এখনো Firebase-এ পাঠানোই হয়নি — শুধু ফোন থেকে মুছলেই যথেষ্ট
                                LocalTechniqueStore.delete(context, t.id)
                            } else {
                                FirebaseDataService.deleteTechnique(questionId, t.id)
                                // আসল টেকনিক মুছলে তার সংযুক্ত কপিগুলোও মুছে যাবে (Admin)
                                if (isAdminUser && !t.isLinkedCopy()) FirebaseDataService.deleteLinkedCopies(t.id)
                                // প্রাইভেট টেকনিক sync হয়ে গেলে local mirror-এও একই id দিয়ে
                                // একটা copy থাকে — শুধু Firebase থেকে মুছলে ওই local copy-টা
                                // থেকেই যেত আর মুছে-ফেলার পরও আবার "ফিরে আসত"
                                if (isOwn) LocalTechniqueStore.delete(context, t.id)
                            }
                            refresh()
                            feedbackMsg = "টেকনিক মুছে ফেলা হয়েছে"
                        }
                    }
                )
            }
        }
    }

    linkSource?.let { src ->
        TechniqueLinkDialog(source = src, privateMode = !src.isPublic, autoCloseIfEmpty = linkAutoClose,
            onDismiss = { linkSource = null; linkAutoClose = false })
    }

    if (showAddDialog && dialogReady) {
        AddTechniqueDialog(
            existing    = editTarget,
            isAdmin     = isAdminUser,
            questionId  = questionId,
            userId      = myPhone,
            questionPreview = questionPreview,
            initialDraft = dialogDraft,
            onDraftSaved = {
                feedbackMsg = "📝 ড্রাফটে সেভ হয়েছে — পরে যেকোনো সময় চালিয়ে লেখা যাবে।"
                showAddDialog = false; editTarget = null; onSignalConsumed()
            },
            onDismiss   = { showAddDialog = false; editTarget = null; onSignalConsumed() },
            onSave      = { text, isPublic, type, tags ->
                scope.launch {
                    val target  = editTarget
                    val draftKeyToClear = TechniqueDraftStore.keyFor(questionId, target?.id, myPhone)
                    val typeLbl = if (type == "explanation") "ব্যাখ্যা" else "টেকনিক"

                    // ── FIX: প্রাইভেট টেকনিক এখন ব্যাকগ্রাউন্ডে Firebase-এও sync হয় (দেখো
                    // PrivateTechniqueSync), তাই sync-হওয়া প্রাইভেট এন্ট্রির id-ও আর "local_"
                    // দিয়ে শুরু হয় না — শুধু id-প্রিফিক্স দেখে "আগে পাবলিক ছিল কিনা" বোঝা যায় না।
                    // তাই এখন target.isPublic (আসল আগের অবস্থা) দিয়ে ৫টা case আলাদা করে হ্যান্ডেল
                    // করা হচ্ছে — নাহলে sync-হওয়া প্রাইভেট এন্ট্রি এডিট করলে পুরনো Firebase copy
                    // + local mirror দুটোই থেকে যেত আর নতুন একটা local_ কপি যোগ হতো, যেটা পরে
                    // PrivateTechniqueSync আবার আপলোড করে ডুপ্লিকেট বানাত। ──
                    when {
                        // ১) নতুন এন্ট্রি, প্রাইভেট
                        target == null && !isPublic -> {
                            val created = LocalTechniqueStore.add(
                                context = context, questionId = questionId, userId = myPhone,
                                userName = currentUser.displayName(), text = text, type = type, tags = tags
                            )
                            feedbackMsg = "✅ প্রাইভেট $typeLbl আপনার ফোনে সেভ হয়েছে।"
                            // প্রাইভেট টেকনিকও মিল থাকলে অন্য প্রশ্নে দেখানোর প্রস্তাব (কিছু না মিললে চুপচাপ বন্ধ)
                            if (type == "technique") { linkAutoClose = true; linkSource = created }
                        }
                        // ২) আগে প্রাইভেট ছিল, এখনো প্রাইভেট — sync হয়ে থাকলে Firebase-এর একই
                        // pushKey-তে আপডেট, নাহলে (এখনো আপলোড হয়নি) শুধু local mirror আপডেট
                        target != null && !target.isPublic && !isPublic -> {
                            LocalTechniqueStore.update(context, target.id, text, tags)
                            if (target.synced) {
                                FirebaseDataService.updateTechnique(questionId, target.id, text, false, type, tags = tags)
                            }
                            feedbackMsg = "✅ প্রাইভেট $typeLbl আপডেট হয়েছে।"
                        }
                        // ৩) আগে পাবলিক ছিল, এখন প্রাইভেট করা হচ্ছে: রিমোট থেকে সরিয়ে ফোনে নিয়ে আসো
                        target != null && target.isPublic && !isPublic -> {
                            FirebaseDataService.deleteTechnique(questionId, target.id)
                            if (isAdminUser && !target.isLinkedCopy()) FirebaseDataService.deleteLinkedCopies(target.id)
                            LocalTechniqueStore.add(
                                context = context, questionId = questionId, userId = myPhone,
                                userName = currentUser.displayName(), text = text, type = type, tags = tags
                            )
                            feedbackMsg = "✅ প্রাইভেট $typeLbl আপনার ফোনে সেভ হয়েছে।"
                        }
                        // ৪) পাবলিক করা হচ্ছে (নতুন, অথবা প্রাইভেট→পাবলিক) — এডমিন অনুমোদনের জন্য
                        // সার্ভারে পাঠাতে হয়, তাই ইন্টারনেট লাগবে
                        target == null || !target.isPublic -> {
                            val res = FirebaseDataService.saveTechnique(
                                questionId = questionId, userId = myPhone,
                                userName = currentUser.displayName(), text = text,
                                isPublic = true, type = type,
                                autoApprove = isAdminUser, tags = tags
                            )
                            if (res is ApiResult.Success<*>) {
                                // Admin-এর নতুন পাবলিক টেকনিক → সাথে সাথে সম্পর্কিত-প্রশ্ন প্রস্তাব-তালিকা
                                if (isAdminUser && type == "technique") {
                                    val newId = (res.data as? String).orEmpty()
                                    linkAutoClose = true
                                    if (newId.isNotBlank()) linkSource = UserTechnique(
                                        id = newId, questionId = questionId, userId = myPhone,
                                        userName = currentUser.displayName(), text = text,
                                        isPublic = true, status = "approved",
                                        timestamp = System.currentTimeMillis(), type = type, tags = tags
                                    )
                                }
                                if (target != null) {
                                    // আগের প্রাইভেট কপি (sync হয়ে থাকলে) মুছে ফেলো — নাহলে একই
                                    // টেকনিক প্রাইভেট + pending-public দুইভাবে দেখা যাবে
                                    LocalTechniqueStore.delete(context, target.id)
                                    LocalTechniqueLinkStore.removeAll(context, target.id)
                                    if (target.synced) {
                                        FirebaseDataService.deleteTechnique(questionId, target.id)
                                    }
                                }
                                feedbackMsg = "✅ সেভ হয়েছে! এডমিন অনুমোদনের পর সবাই দেখতে পাবে।"
                            } else {
                                // নেটওয়ার্ক না থাকলে হারিয়ে না যায় — সাময়িকভাবে ফোনে প্রাইভেট হিসেবে রেখে দাও
                                // (পুরনো প্রাইভেট কপি, থাকলে, অপরিবর্তিত থাকুক — কিছু হারাবে না)
                                LocalTechniqueStore.add(
                                    context = context, questionId = questionId, userId = myPhone,
                                    userName = currentUser.displayName(), text = text, type = type, tags = tags
                                )
                                feedbackMsg = "⚠️ ইন্টারনেট সংযোগ নেই, তাই আপাতত প্রাইভেট হিসেবে ফোনে সেভ হয়েছে। " +
                                    "নেট আসলে আবার এডিট করে 'পাবলিক' করে দিন।"
                            }
                        }
                        // ৫) আগে পাবলিক ছিল, পাবলিকই আছে — টেক্সট আপডেট শুধু
                        else -> {
                            FirebaseDataService.updateTechnique(questionId, target!!.id, text, true, type, autoApprove = isAdminUser, tags = tags)
                            // আসল টেকনিক বদলালে সংযুক্ত কপিগুলোতেও বদলে যাবে
                            if (isAdminUser && !target.isLinkedCopy()) FirebaseDataService.propagateTechniqueText(target.id, text)
                            feedbackMsg = "✅ আপডেট হয়েছে।"
                        }
                    }

                    TechniqueDraftStore.delete(context, draftKeyToClear)   // সেভ হয়ে গেছে — ড্রাফট আর লাগবে না
                    com.hanif.smartstudy.util.LastTechniqueTracker.record(context, questionId)   // 📍 লাস্ট টেকনিক
                    refresh()
                    showAddDialog = false
                    editTarget = null
                    expanded = true
                    onSignalConsumed()
                }
            }
        )
    }
}

@Composable
private fun UserTechniqueCard(
    technique : UserTechnique,
    isOwn     : Boolean,
    onEdit    : () -> Unit,
    onDelete  : () -> Unit,
    isAdmin   : Boolean = false,
    onLinkSuggest: () -> Unit = {},   // Admin: "🔗 সম্পর্কিত প্রশ্ন" প্রস্তাব-তালিকা খোলো
    onUnlink  : () -> Unit = {}       // Admin: সংযুক্ত কপি সরাও
) {
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showUnlinkConfirm by remember { mutableStateOf(false) }

    Card(
        shape  = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isOwn) Color(0xFFF0FDF4) else Color(0xFFFFFBEB)
        ),
        border = BorderStroke(
            1.dp,
            if (isOwn) GreenOk.copy(alpha = 0.4f) else AmberWarn.copy(alpha = 0.4f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // টাইপ ব্যাজ — ব্যাখ্যা না টেকনিক
                    Box(
                        Modifier.clip(RoundedCornerShape(6.dp))
                            .background(
                                if (technique.isExplanation()) Color(0xFF0EA5E9).copy(alpha = 0.14f)
                                else AmberWarn.copy(alpha = 0.14f)
                            )
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                    ) {
                        Text(
                            if (technique.isExplanation()) "💡 ব্যাখ্যা" else "🧠 টেকনিক",
                            fontSize = 8.sp, fontWeight = FontWeight.ExtraBold,
                            fontFamily = NotoSansBengali,
                            color = if (technique.isExplanation()) Color(0xFF0369A1) else Color(0xFF92400E)
                        )
                    }
                    Text(
                        if (isOwn) "🙋 আমার" else "👤 ${technique.userName}",
                        fontSize = 9.sp, fontWeight = FontWeight.ExtraBold,
                        color = if (isOwn) GreenOk else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontFamily = NotoSansBengali
                    )
                    if (technique.isLinkedCopy()) {
                        Box(
                            Modifier.clip(RoundedCornerShape(6.dp))
                                .background(Indigo600.copy(alpha = 0.12f))
                                .padding(horizontal = 5.dp, vertical = 2.dp)
                        ) {
                            Text("🔗 সংযুক্ত", fontSize = 8.sp, color = Indigo600,
                                fontFamily = NotoSansBengali, fontWeight = FontWeight.Bold)
                        }
                    }
                    if (isOwn) {
                        Box(
                            Modifier.clip(RoundedCornerShape(6.dp))
                                .background(
                                    if (technique.isPublic) Indigo600.copy(alpha = 0.12f)
                                    else MaterialTheme.colorScheme.surfaceVariant
                                )
                                .padding(horizontal = 5.dp, vertical = 2.dp)
                        ) {
                            Text(
                                if (technique.isPublic) "🌐 পাবলিক" else "🔒 প্রাইভেট",
                                fontSize = 8.sp, color = if (technique.isPublic) Indigo600 else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontFamily = NotoSansBengali, fontWeight = FontWeight.Bold
                            )
                        }
                        if (technique.isPublic && technique.isPending()) {
                            Box(
                                Modifier.clip(RoundedCornerShape(6.dp))
                                    .background(AmberWarn.copy(alpha = 0.15f))
                                    .padding(horizontal = 5.dp, vertical = 2.dp)
                            ) {
                                Text("⏳ অনুমোদন পেন্ডিং", fontSize = 8.sp, color = Color(0xFF92400E),
                                    fontFamily = NotoSansBengali, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                if (technique.isLinkedCopy()) {
                    // সংযুক্ত কপি: এডিট/ডিলিট আসল টেকনিকে — এখানে শুধু সরানো যায়
                    // (পাবলিক কপি শুধু Admin সরাতে পারে; নিজের প্রাইভেট কপি ইউজার নিজে সরাতে পারে)
                    if (isAdmin || (isOwn && !technique.isPublic)) {
                        TextButton(onClick = { showUnlinkConfirm = true }, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)) {
                            Text("🔗✕ সরাও", fontSize = 10.sp, color = RedWrong, fontFamily = NotoSansBengali, fontWeight = FontWeight.Bold)
                        }
                    }
                } else if (isOwn) {
                    Row {
                        if (technique.isTechnique() && ((isAdmin && technique.isPublic && technique.isApproved()) || !technique.isPublic)) {
                            TextButton(onClick = onLinkSuggest, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)) {
                                Text("🔗 সম্পর্কিত", fontSize = 10.sp, color = Indigo600, fontFamily = NotoSansBengali, fontWeight = FontWeight.Bold)
                            }
                        }
                        IconButton(onClick = onEdit, modifier = Modifier.size(24.dp)) {
                            Icon(Icons.Default.Edit, null, tint = Indigo600, modifier = Modifier.size(14.dp))
                        }
                        IconButton(onClick = { showDeleteConfirm = true }, modifier = Modifier.size(24.dp)) {
                            Icon(Icons.Default.Delete, null, tint = RedWrong, modifier = Modifier.size(14.dp))
                        }
                    }
                } else if (isAdmin && technique.isPublic && technique.isApproved() && technique.isTechnique()) {
                    // অন্য ইউজারের অনুমোদিত পাবলিক টেকনিক (পুরনোগুলো সহ) — Admin অন্য প্রশ্নে যোগ করতে পারবে
                    TextButton(onClick = onLinkSuggest, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)) {
                        Text("🔗 সম্পর্কিত", fontSize = 10.sp, color = Indigo600, fontFamily = NotoSansBengali, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Spacer(Modifier.height(3.dp))
            RichContentText(
                text      = technique.text,
                textColor = MaterialTheme.colorScheme.onSurface,
                fontSize  = 12
            )
        }
    }

    if (showUnlinkConfirm) {
        AlertDialog(
            onDismissRequest = { showUnlinkConfirm = false },
            title = { Text("সংযুক্ত টেকনিক সরাবেন?", fontFamily = NotoSansBengali, fontWeight = FontWeight.Bold) },
            text  = { Text("শুধু এই প্রশ্ন থেকে সরবে (আসল টেকনিক ও অন্য প্রশ্ন অপরিবর্তিত), আর এই প্রশ্ন ওই টেকনিকের জন্য আর প্রস্তাব হবে না।", fontFamily = NotoSansBengali) },
            confirmButton = { TextButton(onClick = { showUnlinkConfirm = false; onUnlink() }) { Text("হ্যাঁ, সরাও", color = RedWrong, fontFamily = NotoSansBengali) } },
            dismissButton = { TextButton(onClick = { showUnlinkConfirm = false }) { Text("বাতিল", fontFamily = NotoSansBengali) } }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("টেকনিক মুছবেন?", fontFamily = NotoSansBengali, fontWeight = FontWeight.Bold) },
            text  = { Text("এই টেকনিকটি স্থায়ীভাবে মুছে যাবে।", fontFamily = NotoSansBengali) },
            confirmButton = {
                TextButton(onClick = { showDeleteConfirm = false; onDelete() }) {
                    Text("হ্যাঁ, মুছুন", color = RedWrong, fontFamily = NotoSansBengali)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("বাতিল", fontFamily = NotoSansBengali)
                }
            }
        )
    }
}

@Composable
private fun AddTechniqueDialog(
    existing  : UserTechnique?,
    isAdmin   : Boolean = false,
    questionId: String = "",
    userId    : String = "",
    questionPreview: String = "",
    initialDraft: TechniqueDraft? = null,
    onDraftSaved: () -> Unit = {},
    onDismiss : () -> Unit,
    onSave    : (text: String, isPublic: Boolean, type: String, tags: List<String>) -> Unit
) {
    // TextFieldValue — সিলেকশন জানতে হয় (ছবি/ভিডিও লিংক বসানো + বাংলা ব্যাকস্পেসের জন্য)
    // ড্রাফট থাকলে সেখান থেকেই শুরু (লেখা, টাইপ, পাবলিক/প্রাইভেট সব)
    val startText = initialDraft?.text ?: (existing?.text ?: "")
    var tfv      by remember(existing) { mutableStateOf(TextFieldValue(startText, TextRange(startText.length))) }
    val text     = tfv.text
    var isPublic by remember(existing) { mutableStateOf(initialDraft?.isPublic ?: existing?.isPublic ?: false) }
    // ── ব্যাখ্যা না টেকনিক — কোনটা যোগ/এডিট করা হচ্ছে ──
    var type     by remember(existing) { mutableStateOf(existing?.type ?: initialDraft?.type ?: "technique") }
    val isEditingExisting = existing != null

    // ── অটো-ড্রাফট: সেভ না করে যেভাবেই বন্ধ হোক (বাতিল/back/বাইরে ট্যাপ/প্রশ্ন বদল/অ্যাপ বন্ধ),
    // লেখাটা ড্রাফটে থেকে যায়। সেভ বা ড্রাফট-সেভ করলে finished = true হয়ে যায়। ──
    val draftCtx = LocalContext.current

    // ── 🏷 ট্যাগ (ঐচ্ছিক): ধারণা-বাক্য, যেমন "মৌলিক সংখ্যা"। ট্যাগ ছাড়াও সেভ করা যায় ──
    var tagList  by remember(existing) { mutableStateOf((initialDraft?.tags ?: existing?.tagList() ?: emptyList()).take(5)) }
    var tagInput by remember(existing) { mutableStateOf(TextFieldValue("")) }
    var tagOpen  by remember { mutableStateOf(TechniqueTagStore.isOpen(draftCtx)) }
    val recentTags = remember { TechniqueTagStore.recent(draftCtx) }
    // টাইপ করা কিন্তু "যোগ" না চাপা ট্যাগও সেভের সময় ধরা হয়
    fun finalTags(): List<String> =
        (tagList + TechniqueTagStore.clean(tagInput.text))
            .filter { it.isNotBlank() }.distinctBy { it.lowercase() }.take(5)
    var finished by remember { mutableStateOf(false) }
    val draftKey = TechniqueDraftStore.keyFor(questionId, existing?.id, userId)
    val liveDraft = rememberUpdatedState(
        TechniqueDraft(
            key = draftKey, questionId = questionId, existingId = existing?.id.orEmpty(),
            userId = userId, text = tfv.text.trim(), type = type, isPublic = isPublic, tags = finalTags(),
            questionPreview = questionPreview.replace("\n", " ").take(80)
        )
    )
    val originalText = existing?.text.orEmpty().trim()
    fun hasDraftWorthy(d: TechniqueDraft) = d.text.isNotBlank() && d.text != originalText
    // টাইপ করতে করতেই (থামার ০.৭ সেকেন্ড পর) ব্যাকগ্রাউন্ডে ড্রাফট সেভ — হঠাৎ কেটে গেলেও হারাবে না
    LaunchedEffect(tfv.text, isPublic, type) {
        if (finished || questionId.isBlank()) return@LaunchedEffect
        kotlinx.coroutines.delay(700)
        val d = liveDraft.value
        if (hasDraftWorthy(d)) TechniqueDraftStore.put(draftCtx, d)
    }
    DisposableEffect(Unit) {
        onDispose {
            if (!finished && questionId.isNotBlank()) {
                val d = liveDraft.value
                if (hasDraftWorthy(d)) {
                    TechniqueDraftStore.putAsync(draftCtx, d)
                    // ── Fix 4: বন্ধ করার সময় ড্রাফট থাকলে "ড্রাফটে রাখা হয়েছে" জানানো হয় ──
                    onDraftSaved()
                } else TechniqueDraftStore.deleteAsync(draftCtx, draftKey)
            }
        }
    }
    fun doSave() {
        val tgs = finalTags()
        finished = true
        TechniqueTagStore.remember(draftCtx, tgs)
        onSave(tfv.text.trim(), isPublic, type, tgs)
    }

    // ── ছবি আপলোড: গ্যালারি থেকে ছবি নিয়ে imgbb-তে আপলোড, তারপর লিংকটা টেক্সটের
    // মধ্যেই বসিয়ে দেওয়া হয় — ছবি দেখানোর সিস্টেম (RichContentText) আগে থেকেই
    // টেক্সটের মধ্যে থাকা imgbb লিংক থেকে ছবি অটো-রেন্ডার করে, তাই আলাদা ফিল্ড লাগে না ──
    val context           = LocalContext.current
    val scope             = rememberCoroutineScope()
    var isUploadingImage  by remember { mutableStateOf(false) }
    var imageUploadError  by remember { mutableStateOf<String?>(null) }
    var showVideoDialog   by remember { mutableStateOf(false) }   // 🎬 ভিডিও লিংক (হেডিং + লিংক)

    val imageLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            isUploadingImage = true
            imageUploadError = null
            // ── Image/CDN Hosting Phase: ImgBB-এর বদলে GAS-proxy দিয়ে CDN-এ ──
            when (val result = com.hanif.smartstudy.data.remote.CdnImageUploadService.uploadFromUri(context, uri, "attachments", "att")) {
                is com.hanif.smartstudy.data.remote.ApiResult.Success -> {
                    val nt = if (tfv.text.isBlank()) result.data else tfv.text.trimEnd() + "\n" + result.data
                    tfv = TextFieldValue(nt, TextRange(nt.length))
                }
                is com.hanif.smartstudy.data.remote.ApiResult.Error -> {
                    imageUploadError = result.message
                }
            }
            isUploadingImage = false
        }
    }

    // Dark mode aware colors
    val cardBg    = MaterialTheme.colorScheme.surface
    val onCardBg  = MaterialTheme.colorScheme.onSurface
    val subBg     = MaterialTheme.colorScheme.surfaceVariant
    val subBorder = MaterialTheme.colorScheme.outline

    val textFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { textFocus.requestFocus() } }   // খুলেই টাইপ শুরু করা যায়

    Dialog(onDismissRequest = onDismiss) {
        Card(
            // ── Fix 4: Ctrl শর্টকাট বাদ — ফর্মটা এখন টাচ-বান্ধব, সহজ ──
            shape     = RoundedCornerShape(16.dp),
            colors    = CardDefaults.cardColors(containerColor = cardBg),
            elevation = CardDefaults.cardElevation(8.dp)
        ) {
            // ── FIX (কিবোর্ডের নিচে সেভ বাটন চাপা পড়া): কনটেন্ট স্ক্রল করা যায় +
            // imePadding — কিবোর্ড খুললে সেভ বাটনসহ নিচের অংশ উপরে উঠে আসে, ট্যাপ করা যায় ──
            Column(Modifier.padding(20.dp).verticalScroll(rememberScrollState()).imePadding()) {
                Text(
                    if (existing == null) "✍️ নতুন কনটেন্ট যোগ করুন" else "✏️ সম্পাদনা",
                    fontSize = 15.sp, fontWeight = FontWeight.ExtraBold,
                    color = onCardBg, fontFamily = NotoSansBengali
                )
                Spacer(Modifier.height(12.dp))

                // ── ব্যাখ্যা | টেকনিক — দুই পাশে টাইপ বাছাইয়ের ট্যাব ──
                // নতুন যোগ করার সময় বাছাই করা যায়; এডিটের সময় টাইপ পরিবর্তন করা হয় না
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(subBg)
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    listOf("explanation" to "💡 ব্যাখ্যা", "technique" to "🧠 টেকনিক").forEach { (tId, label) ->
                        val selected = type == tId
                        Surface(
                            onClick  = { if (!isEditingExisting) type = tId },
                            shape    = RoundedCornerShape(8.dp),
                            color    = if (selected) Indigo600 else Color.Transparent,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                label,
                                fontSize   = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                fontFamily = NotoSansBengali,
                                color      = if (selected) Color.White else onCardBg,
                                textAlign  = androidx.compose.ui.text.style.TextAlign.Center,
                                modifier   = Modifier.fillMaxWidth().padding(vertical = 8.dp)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                OutlinedTextField(
                    value         = tfv,
                    onValueChange = { tfv = it },
                    placeholder   = {
                        Text(
                            if (type == "explanation") "এখানে নিজের ভাষায় ব্যাখ্যা লিখুন..." else "এখানে নিজের ভাষায় টেকনিক লিখুন...",
                            fontFamily = NotoSansBengali,
                            fontSize   = 13.sp,
                            color      = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    modifier   = Modifier.fillMaxWidth().heightIn(min = 110.dp).focusRequester(textFocus)
                        .bengaliBackspace({ tfv }, { tfv = it }),
                    minLines   = 5,
                    maxLines   = 10,
                    shape      = RoundedCornerShape(10.dp),
                    textStyle  = LocalTextStyle.current.copy(
                        fontFamily = NotoSansBengali,
                        fontSize   = 13.sp,
                        color      = onCardBg   // ← এটাই আগে ছিল না, তাই dark mode এ দেখা যেত না
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor   = Indigo600,
                        unfocusedBorderColor = subBorder,
                        focusedTextColor     = onCardBg,
                        unfocusedTextColor   = onCardBg,
                        cursorColor          = Indigo600
                    )
                )

                Spacer(Modifier.height(8.dp))
                TechniqueTagBox(
                    open = tagOpen,
                    onOpenChange = { tagOpen = it; TechniqueTagStore.setOpen(draftCtx, it) },
                    tags = tagList, onTagsChange = { tagList = it },
                    input = tagInput, onInputChange = { tagInput = it },
                    recent = recentTags, textColor = onCardBg
                )
                if (showVideoDialog) {
                    VideoLinkAddDialog(
                        onDismiss = { showVideoDialog = false },
                        onInsert  = { md ->
                            val nt = if (tfv.text.isBlank()) md else tfv.text.trimEnd() + "\n" + md
                            tfv = TextFieldValue(nt, TextRange(nt.length))
                            showVideoDialog = false
                        }
                    )
                }

                Spacer(Modifier.height(12.dp))

                Surface(
                    shape    = RoundedCornerShape(10.dp),
                    color    = subBg,
                    border   = BorderStroke(1.dp, subBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment     = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // ── ছবি যুক্ত করার বাটন — শুধু Admin দেখবে/ব্যবহার করবে (দেখো
                        // UserTechniqueSection-এর isAdminUser কমেন্ট) — সাধারণ ইউজার এই
                        // বাটনটাই দেখবে না, শুধু টেক্সট (টেকনিক/ব্যাখ্যা) যোগ করতে পারবে।
                        // গ্যালারি খুলে CDN-এ আপলোড হয়ে লিংক টেক্সটে বসে যায়। আপলোড
                        // চলাকালীন ছোট লোডার দেখায় ──
                        if (isAdmin) {
                            // 🎬 ভিডিও লিংক — আগে হেডিং, তারপর ইউটিউব/ফেসবুক লিংক পেস্ট
                            Surface(
                                onClick  = { showVideoDialog = true },
                                shape    = RoundedCornerShape(9.dp),
                                color    = Indigo600.copy(alpha = 0.12f),
                                modifier = Modifier.size(34.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) { Text("🎬", fontSize = 16.sp) }
                            }
                            Surface(
                                onClick  = { if (!isUploadingImage) imageLauncher.launch("image/*") },
                                shape    = RoundedCornerShape(9.dp),
                                color    = Indigo600.copy(alpha = 0.12f),
                                modifier = Modifier.size(34.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    if (isUploadingImage) {
                                        CircularProgressIndicator(
                                            modifier    = Modifier.size(16.dp),
                                            strokeWidth = 2.dp,
                                            color       = Indigo600
                                        )
                                    } else {
                                        Icon(
                                            Icons.Default.Image,
                                            contentDescription = "ছবি যুক্ত করুন",
                                            tint = Indigo600,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                        Column(Modifier.weight(1f)) {
                            Text(
                                if (isPublic) "🌐 পাবলিক" else "🔒 প্রাইভেট",
                                fontSize   = 12.sp, fontWeight = FontWeight.Bold,
                                color      = onCardBg, fontFamily = NotoSansBengali
                            )
                            Text(
                                if (isPublic) "এডমিন অনুমোদনের পর সবাই দেখতে পাবে"
                                else "শুধু আপনি দেখতে পাবেন",
                                fontSize = 10.sp,
                                color    = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontFamily = NotoSansBengali
                            )
                        }
                        Switch(
                            checked         = isPublic,
                            onCheckedChange = { isPublic = it },
                            colors          = SwitchDefaults.colors(checkedThumbColor = Indigo600)
                        )
                    }
                }

                imageUploadError?.let { err ->
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "⚠️ $err",
                        fontSize = 10.sp,
                        color = RedWrong,
                        fontFamily = NotoSansBengali
                    )
                }

                Spacer(Modifier.height(16.dp))

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick  = onDismiss,
                        modifier = Modifier.weight(1f),
                        shape    = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)
                    ) {
                        Text("বাতিল", fontFamily = NotoSansBengali, fontSize = 12.sp, maxLines = 1)
                    }
                    Button(
                        onClick  = { if (text.trim().isNotBlank()) doSave() },
                        enabled  = text.trim().isNotBlank(),
                        modifier = Modifier.weight(1.3f),
                        shape    = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                        colors   = ButtonDefaults.buttonColors(containerColor = Indigo600)
                    ) {
                        Text("সেভ করুন", fontFamily = NotoSansBengali, fontSize = 12.sp, maxLines = 1)
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "সেভ না করে বন্ধ করলেও লেখা ড্রাফটে থাকবে",
                        fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontFamily = NotoSansBengali, modifier = Modifier.weight(1f)
                    )
                    if (initialDraft != null) {
                        TextButton(
                            onClick = {
                                finished = true
                                TechniqueDraftStore.deleteAsync(draftCtx, draftKey)
                                onDismiss()
                            },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                        ) {
                            Text("🗑 ড্রাফট মুছুন", fontSize = 10.sp, color = RedWrong, fontFamily = NotoSansBengali)
                        }
                    }
                }
            }
        }
    }
}

// ────────────────────────────────────────────────────────────────
// 📝 অসমাপ্ত টেকনিক/ব্যাখ্যা ড্রাফটের স্ট্রিপ — প্রশ্নের তালিকার একদম উপরে আটকানো থাকে
// (LazyColumn-এর বাইরে), তাই উত্তর দেওয়ার পর প্রশ্ন নিচে নেমে গেলেও ড্রাফট হারায় না/চোখের
// আড়াল হয় না। চিপে ট্যাপ করলে ওই প্রশ্নে স্ক্রল করে ডায়ালগ আবার খোলে।
// ────────────────────────────────────────────────────────────────
@Composable
fun TechniqueDraftStrip(
    questions  : List<QuestionItem>,
    userId     : String,
    pageOffset : Int = 0,
    onOpen     : (questionId: String, existingId: String) -> Unit
) {
    if (userId.isBlank()) return
    val context = LocalContext.current
    val all by TechniqueDraftStore.flow(context).collectAsState(initial = emptyList())
    val byId = remember(questions) { questions.withIndex().associate { it.value.id to it } }
    val mine = remember(all, byId, userId) {
        all.filter { it.userId == userId && it.text.isNotBlank() && byId.containsKey(it.questionId) }
    }
    if (mine.isEmpty()) return

    Surface(
        color    = OrangeTech.copy(alpha = 0.10f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(top = 6.dp, bottom = 6.dp)) {
            Text(
                "📝 ড্রাফট (${mine.size}) — ট্যাপ করে চালিয়ে লিখুন",
                fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = OrangeTech,
                fontFamily = NotoSansBengali, modifier = Modifier.padding(horizontal = 12.dp)
            )
            Spacer(Modifier.height(4.dp))
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(mine, key = { it.key }) { d ->
                    val iv = byId[d.questionId]
                    Surface(
                        onClick  = { onOpen(d.questionId, d.existingId) },
                        shape    = RoundedCornerShape(10.dp),
                        color    = MaterialTheme.colorScheme.surface,
                        border   = BorderStroke(1.dp, OrangeTech.copy(alpha = 0.5f)),
                        modifier = Modifier.width(230.dp)
                    ) {
                        Row(
                            Modifier.padding(start = 10.dp, top = 6.dp, bottom = 6.dp, end = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "প্রশ্ন ${pageOffset + (iv?.index ?: 0) + 1} · " +
                                        (if (d.type == "explanation") "ব্যাখ্যা" else "টেকনিক"),
                                    fontSize = 10.sp, fontWeight = FontWeight.Bold, color = OrangeTech,
                                    fontFamily = NotoSansBengali, maxLines = 1
                                )
                                Text(
                                    d.text.replace("\n", " "),
                                    fontSize = 11.sp, fontFamily = NotoSansBengali, maxLines = 2,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            IconButton(
                                onClick = { TechniqueDraftStore.deleteAsync(context, d.key) },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "ড্রাফট মুছুন",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ZoomableImage(url: String) {
    var zoomed by remember { mutableStateOf(false) }

    AsyncImage(
        model              = url,
        contentDescription = null,
        modifier           = Modifier
            .fillMaxWidth()
            .heightIn(max = 200.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable { zoomed = true }
            .padding(vertical = 6.dp),
        contentScale       = ContentScale.Fit
    )

    if (zoomed) {
        com.hanif.smartstudy.ui.shared.ImageZoomOverlay(
            imageUrl  = url,
            onDismiss = { zoomed = false }
        )
    }
}

// ────────────────────────────────────────────────────────────────
// QBank — "Question Paper" কলাম: আসল প্রশ্নপত্রের ছবি (কমা দিয়ে আলাদা করা
// একাধিক ImgBB লিংক)। ডিফল্ট অবস্থায় বন্ধ/হাইড থাকে — একটা ছোট পিল বাটনে
// ট্যাপ করলে (প্রয়োজন হলেই) নিচে ছবিগুলো খুলে দেখা যায়, আবার ট্যাপ করলে
// বন্ধ হয়ে যায় (accordion/expand-collapse)। প্রতিটা ছবি ZoomableImage
// দিয়েই দেখানো হয়, তাই ট্যাপ করলে ফুল-স্ক্রিন জুম করেও দেখা যাবে। ──
// ────────────────────────────────────────────────────────────────
@Composable
fun QuestionPaperGallery(
    urls: List<String>,
    modifier: Modifier = Modifier,
    isAdmin: Boolean = false,
    isUploading: Boolean = false,
    onAddImage: (() -> Unit)? = null
) {
    if (urls.isEmpty() && !(isAdmin && onAddImage != null)) return
    var expanded by remember { mutableStateOf(false) }

    Column(modifier.fillMaxWidth()) {
        Surface(
            onClick = { if (urls.isNotEmpty()) expanded = !expanded },
            shape   = RoundedCornerShape(10.dp),
            color   = Indigo600.copy(alpha = 0.10f),
            border  = BorderStroke(1.dp, Indigo600.copy(alpha = 0.3f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                Modifier.padding(start = 12.dp, top = 3.dp, bottom = 3.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Image, null, tint = Indigo600, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = when {
                        urls.isEmpty()  -> "মূল প্রশ্নপত্র (ছবি নেই)"
                        urls.size > 1   -> "মূল প্রশ্নপত্র (${urls.size}টি ছবি)"
                        else            -> "মূল প্রশ্নপত্র"
                    },
                    fontFamily = NotoSansBengali,
                    fontSize   = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color      = Indigo600,
                    modifier   = Modifier.weight(1f)
                )
                if (isAdmin && onAddImage != null) {
                    if (isUploading) {
                        CircularProgressIndicator(
                            modifier = Modifier.padding(8.dp).size(18.dp),
                            strokeWidth = 2.dp, color = Indigo600
                        )
                    } else {
                        IconButton(onClick = onAddImage, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Default.Add, contentDescription = "মূল প্রশ্নের ছবি যোগ করুন",
                                tint = Indigo600, modifier = Modifier.size(20.dp))
                        }
                    }
                }
                if (urls.isNotEmpty()) {
                    Icon(
                        if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = if (expanded) "লুকান" else "দেখুন",
                        tint     = Indigo600,
                        modifier = Modifier.padding(end = 8.dp).size(18.dp)
                    )
                }
            }
        }
        AnimatedVisibility(visible = expanded && urls.isNotEmpty()) {
            Column(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                urls.forEach { url ->
                    ZoomableImage(url = url)
                }
            }
        }
    }
}

// ────────────────────────────────────────────────────────────────
// QBank — কমপ্যাক্ট "মূল প্রশ্ন দেখুন" বাটন (বাঁয়ে) + পাশে trailing স্লট (ডানে — Sorting
// আইকন)। ছবির লিংক থাকলে বাটন সক্রিয় (ট্যাপে ছবি খোলে/বন্ধ হয়); লিংক না থাকলে বাটনটা
// হালকা রঙে থাকে ও ক্লিক কাজ করে না। ──
// ────────────────────────────────────────────────────────────────
@Composable
fun QuestionPaperButtonRow(
    urls: List<String>,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null
) {
    val enabled = urls.isNotEmpty()
    var expanded by remember { mutableStateOf(false) }
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Surface(
                onClick = { expanded = !expanded },
                enabled = enabled,
                shape   = RoundedCornerShape(10.dp),
                color   = Indigo600.copy(alpha = if (enabled) 0.10f else 0.04f),
                border  = BorderStroke(1.dp, Indigo600.copy(alpha = if (enabled) 0.30f else 0.12f))
            ) {
                Row(
                    Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val tint = Indigo600.copy(alpha = if (enabled) 1f else 0.35f)
                    Icon(Icons.Default.Image, null, tint = tint, modifier = Modifier.size(16.dp))
                    Text(
                        "মূল প্রশ্নপত্র", fontFamily = NotoSansBengali,
                        fontSize = 12.sp, fontWeight = FontWeight.Bold, color = tint
                    )
                    if (enabled) {
                        Icon(
                            if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            null, tint = tint, modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            trailing?.invoke()
        }
        AnimatedVisibility(visible = expanded && enabled) {
            Column(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                urls.forEach { url -> ZoomableImage(url = url) }
            }
        }
    }
}

// ────────────────────────────────────────────────────────────────
// QBank — হেডারে বসানোর কমপ্যাক্ট "মূল প্রশ্নপত্র" পিল বাটন। ছবি না থাকলে হালকা রঙে
// (ক্লিক কাজ করে না), তবে Admin-এর জন্য সবসময় সক্রিয় (প্রথম ছবি যোগ করার জন্য)।
// onDark = true হলে গাঢ়/রঙিন হেডারের (যেমন প্রশ্নপত্র এক্সাম-স্ক্রিন) জন্য সাদা টিন্ট। ──
// ────────────────────────────────────────────────────────────────
@Composable
fun QuestionPaperHeaderButton(
    enabled: Boolean,
    expanded: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onDark: Boolean = false,
    count: Int = 0          // ছবির সংখ্যা — ১-এর বেশি হলে বাটনে দেখায়
) {
    val base = if (onDark) Color.White else Indigo600
    val tint = base.copy(alpha = if (enabled) 1f else 0.4f)
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape   = RoundedCornerShape(10.dp),
        color   = base.copy(alpha = if (enabled) (if (onDark) 0.16f else 0.10f) else 0.05f),
        border  = BorderStroke(1.dp, base.copy(alpha = if (enabled) 0.35f else 0.15f)),
        modifier = modifier
    ) {
        Row(
            Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(Icons.Default.Image, null, tint = tint, modifier = Modifier.size(14.dp))
            Text(
                if (count > 1) "মূল প্রশ্নপত্র ($count)" else "মূল প্রশ্নপত্র", fontFamily = NotoSansBengali,
                fontSize = 11.sp, fontWeight = FontWeight.Bold, color = tint, maxLines = 1
            )
            if (enabled) {
                Icon(
                    if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    null, tint = tint, modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

// ────────────────────────────────────────────────────────────────
// QBank — "মূল প্রশ্নপত্র" বাটন চাপলে হেডারের নিচে খোলা ছবির প্যানেল (জুম করা যায়)।
// Admin হলে একটা "ছবি যোগ" বাটনও থাকে — আগে প্রতিটা প্রশ্নের এডিট-বাটনের নিচে
// ছিল, এখন শুধু এখানে (পুরো প্রশ্নপত্রের জন্য একবারই)। ──
// ────────────────────────────────────────────────────────────────
@Composable
fun QuestionPaperImagesPanel(
    urls: List<String>,
    modifier: Modifier = Modifier,
    isAdmin: Boolean = false,
    isUploading: Boolean = false,
    errorMsg: String? = null,
    uploadProgress: String? = null,     // যেমন "২/৫" — একাধিক ছবি আপলোডের সময়
    onAddImage: (() -> Unit)? = null
) {
    var viewerIndex by remember { mutableStateOf<Int?>(null) }
    Column(modifier.fillMaxWidth()) {
        if (isAdmin && onAddImage != null) {
            Row(
                Modifier.fillMaxWidth().padding(bottom = 6.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isUploading) {
                    CircularProgressIndicator(
                        modifier = Modifier.padding(6.dp).size(16.dp),
                        strokeWidth = 2.dp, color = Indigo600
                    )
                    Text(
                        if (uploadProgress != null) "আপলোড হচ্ছে… $uploadProgress" else "আপলোড হচ্ছে…",
                        fontFamily = NotoSansBengali, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Indigo600
                    )
                } else {
                    TextButton(onClick = onAddImage) {
                        Icon(Icons.Default.Add, null, tint = Indigo600, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        // গ্যালারি থেকে একসাথে একাধিক ছবি বাছা যায়
                        Text("ছবি যোগ করুন (একাধিক বাছা যায়)", fontFamily = NotoSansBengali, fontSize = 12.sp,
                            fontWeight = FontWeight.Bold, color = Indigo600)
                    }
                }
            }
            errorMsg?.let {
                Text(it, fontSize = 11.sp, color = Color(0xFFDC2626), fontFamily = NotoSansBengali)
            }
        }
        // swipe + থাম্বনেইল + ফুল-স্ক্রিন ভিউয়ার (দেখো QuestionPaperViewer.kt)
        QuestionPaperPager(urls = urls, onOpen = { viewerIndex = it })
    }
    viewerIndex?.let { i ->
        QuestionPaperViewer(urls = urls, startIndex = i, onDismiss = { viewerIndex = null })
    }
}

@Composable
fun ReportDialog(
    questionId   : String = "",
    questionText : String = "",
    onReport     : (String) -> Unit,
    onDismiss    : () -> Unit
) {
    val issues = listOf("ভুল উত্তর", "ভুল বানান", "ব্যাখ্যা নেই", "ছবি দেখা যাচ্ছে না", "অন্য সমস্যা")
    var selected by remember { mutableStateOf("") }
    var extraNote by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    Modifier.size(36.dp).clip(CircleShape).background(Color(0xFFFFF1F2)),
                    contentAlignment = Alignment.Center
                ) {
                    Text("🚩", fontSize = 18.sp)
                }
                Text("সমস্যা রিপোর্ট করুন", fontFamily = NotoSansBengali,
                    fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (questionText.isNotBlank()) {
                    Text(
                        questionText.take(80) + if (questionText.length > 80) "..." else "",
                        fontFamily = NotoSansBengali, fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 15.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(8.dp)
                    )
                }
                Text("সমস্যার ধরন:", fontFamily = NotoSansBengali,
                    fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                issues.forEach { issue ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected == issue) Indigo600.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant)
                            .border(
                                1.dp,
                                if (selected == issue) Indigo600 else Color.Transparent,
                                RoundedCornerShape(10.dp)
                            )
                            .clickable { selected = issue }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = selected == issue,
                            onClick  = { selected = issue },
                            colors   = RadioButtonDefaults.colors(selectedColor = Indigo600)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(issue, fontFamily = NotoSansBengali, fontSize = 13.sp,
                            color = if (selected == issue) Indigo600 else MaterialTheme.colorScheme.onSurface,
                            fontWeight = if (selected == issue) FontWeight.Bold else FontWeight.Normal)
                    }
                }
                OutlinedTextField(
                    value         = extraNote,
                    onValueChange = { extraNote = it },
                    modifier      = Modifier.fillMaxWidth(),
                    placeholder   = { Text("বাড়তি তথ্য (ঐচ্ছিক)...", fontFamily = NotoSansBengali,
                        fontSize = 12.sp, color = Color(0xFFCBD5E1)) },
                    maxLines      = 3,
                    shape         = RoundedCornerShape(10.dp),
                    colors        = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor   = Indigo600,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline
                    )
                )
            }
        },
        confirmButton = {
            Button(
                onClick  = {
                    val msg = selected + if (extraNote.isNotBlank()) ": $extraNote" else ""
                    if (msg.isNotBlank()) onReport(msg)
                },
                enabled  = selected.isNotBlank(),
                shape    = RoundedCornerShape(12.dp),
                colors   = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444))
            ) {
                Text("🚩 রিপোর্ট করুন", fontFamily = NotoSansBengali, fontWeight = FontWeight.ExtraBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("বাতিল", fontFamily = NotoSansBengali, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        shape = RoundedCornerShape(20.dp)
    )
}

// ═══════════════════════════════════════════════════════════════
//  🎬 VideoLinkAddDialog — ব্যাখ্যা/টেকনিকে ভিডিও যোগ করার ছোট ডায়ালগ।
//  আগে হেডিং (যেমন "মৌলিক ও সাধিত শব্দ"), তারপর ইউটিউব/ফেসবুক লিংক পেস্ট।
//  "যোগ করুন" চাপলে টেক্সটে `[হেডিং](লিংক)` বসে — দেখাবে হেডিং + ছোট লোগো + "দেখুন"
//  (দেখো MediaViewer.VideoButton)। হেডিং না দিলে শুধু লিংক বসে (আগের মতো বাটন)।
// ═══════════════════════════════════════════════════════════════

private val VIDEO_URL_OK = Regex("^https?://(?:www\\.)?(?:youtube\\.com|youtu\\.be|facebook\\.com)/\\S+", RegexOption.IGNORE_CASE)
private val MOBILE_HOST  = Regex("^(https?://)(?:m|mobile|web|mbasic|touch)\\.(youtube\\.com|facebook\\.com)", RegexOption.IGNORE_CASE)

/** লিংক ঠিক করে নেয় (m./mobile. বাদ, https যোগ); ইউটিউব/ফেসবুক না হলে null */
private fun cleanVideoUrl(raw: String): String? {
    var url = raw.trim().takeWhile { !it.isWhitespace() }.trimEnd(',', '।', '.')
    if (url.isBlank()) return null
    if (!url.startsWith("http", ignoreCase = true)) url = "https://$url"
    url = MOBILE_HOST.replace(url, "$1$2").replace(")", "%29").replace("(", "%28")
    return if (VIDEO_URL_OK.matches(url)) url else null
}

/** `[হেডিং](লিংক)`; হেডিং ফাঁকা হলে শুধু লিংক; লিংক ভুল হলে null */
fun buildVideoMarkdown(title: String, link: String): String? {
    val url = cleanVideoUrl(link) ?: return null
    val t = title.replace(Regex("[\\[\\]|\\r\\n]"), " ").replace(Regex("\\s+"), " ").trim().take(120)
    return if (t.isBlank()) url else "[$t]($url)"
}

@Composable
fun VideoLinkAddDialog(onDismiss: () -> Unit, onInsert: (String) -> Unit) {
    var title by remember { mutableStateOf("") }
    var link  by remember { mutableStateOf("") }
    var err   by remember { mutableStateOf<String?>(null) }
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    val valid = cleanVideoUrl(link) != null
    val isYt  = link.contains("youtu", ignoreCase = true)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("🎬 ভিডিও লিংক যোগ করুন", fontFamily = NotoSansBengali, fontWeight = FontWeight.ExtraBold, color = Indigo600) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title, onValueChange = { title = it; err = null },
                    label = { Text("হেডিং (যেমন: মৌলিক ও সাধিত শব্দ)", fontFamily = NotoSansBengali, fontSize = 12.sp) },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                    textStyle = LocalTextStyle.current.copy(fontFamily = NotoSansBengali, fontSize = 14.sp),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Indigo600)
                )
                OutlinedTextField(
                    value = link, onValueChange = { link = it; err = null },
                    label = { Text("ইউটিউব / ফেসবুক লিংক", fontFamily = NotoSansBengali, fontSize = 12.sp) },
                    placeholder = { Text("লিংক পেস্ট করুন", fontFamily = NotoSansBengali, fontSize = 12.sp) },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                    trailingIcon = {
                        TextButton(onClick = { link = clipboard.getText()?.text.orEmpty().trim(); err = null }) {
                            Text("📋 পেস্ট", fontFamily = NotoSansBengali, fontSize = 12.sp)
                        }
                    },
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Indigo600)
                )
                if (valid) {
                    // প্রিভিউ — যেমন দেখাবে
                    Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                        Row(Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            com.hanif.smartstudy.ui.components.VideoLogo(isYt, 20.dp)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                title.trim().ifBlank { if (isYt) "ইউটিউব অ্যাপে দেখুন" else "ফেইসবুক অ্যাপে দেখুন" },
                                fontFamily = NotoSansBengali, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 2
                            )
                        }
                    }
                }
                err?.let { Text(it, color = RedWrong, fontSize = 11.sp, fontFamily = NotoSansBengali) }
                Text(
                    "শুধু ইউটিউব (youtube.com / youtu.be) ও ফেসবুক (facebook.com) লিংক চলবে। হেডিং না দিলে শুধু \"দেখুন\" বাটন দেখাবে।",
                    fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = NotoSansBengali
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val md = buildVideoMarkdown(title, link)
                    if (md == null) err = "ঠিক লিংক দিন — ইউটিউব বা ফেসবুকের (https://...) লিংক হতে হবে"
                    else onInsert(md)
                },
                colors = ButtonDefaults.buttonColors(containerColor = Indigo600)
            ) { Text("যোগ করুন", fontFamily = NotoSansBengali, fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("বাতিল", fontFamily = NotoSansBengali) } },
        shape = RoundedCornerShape(20.dp)
    )
}

// ═══════════════════════════════════════════════════════════════
//  AdminFieldEditDialog — পুরনো index.html স্টাইলের ছোট per-field
//  এডিট পপআপ। প্রতিটা ফিল্ড (প্রশ্ন/অপশন/উত্তর/ব্যাখ্যা/টেকনিক) এর
//  পাশে আলাদা ✎ আইকনে ক্লিক করলে এই ছোট মোডালটা খোলে — শুধু ওই
//  ফিল্ডের এক্সিস্টিং টেক্সট সহ, Close/Update বাটন সহ।
// ═══════════════════════════════════════════════════════════════

private val ADMIN_FIELD_LABELS = mapOf(
    "question"    to "প্রশ্ন",
    "optA"        to "অপশন ক",
    "optB"        to "অপশন খ",
    "optC"        to "অপশন গ",
    "optD"        to "অপশন ঘ",
    "answer"      to "সঠিক উত্তর",
    "explanation" to "ব্যাখ্যা",
    "technique"   to "টেকনিক"
)

@Composable
fun AdminFieldEditDialog(
    item        : QuestionItem,
    fieldId     : String,
    initialValue: String,
    onDismiss   : () -> Unit,
    onAdminEdit   : ((sheet: String, rowKey: String, fields: Map<String, String>, preview: String) -> Unit)? = null,
    onAdminDelete : ((sheet: String, rowKey: String, preview: String) -> Unit)? = null,
    // ── "🔄 Regenerate" বাটন — শুধু fieldId=="question" হলে দেখাবে। এই কম্পোজেবল
    // (SharedComponents.kt) নিজে থেকে API key/AI service ছুঁয়ে দেখে না (pure UI
    // থাকার জন্য) — caller (QuizViewModel-চালিত স্ক্রিন) নিজের viewModel.regenerateMcqOptions()
    // এখানে পাস করে দেয়। null থাকলে বাটনটাই দেখাবে না (পুরনো ব্যবহারও ভাঙবে না)। ──
    onRegenerateOptions: (suspend (String) -> com.hanif.smartstudy.data.remote.RegeneratedMcq?)? = null
) {
    // ── আগে এখানে item.year/item.examName-এর উপস্থিতি দিয়ে sheet অনুমান করা হতো —
    // কিন্তু QBank sheet-এ "year" কলামই নেই এবং "Exam_Name" ফিল্ডও সবসময় populate
    // হয় না (GAS-এর প্রকৃত কলাম নাম আলাদা হতে পারে) — ফলে বেশিরভাগ QBank প্রশ্ন
    // ভুলভাবে "Quiz" (MCQ হলে) বা "Study" (written হলে) হিসেবে শনাক্ত হতো, আর
    // এডিট/ডিলিট ভুল sheet-এ পাঠানো হতো (তাই "instant update" স্ক্রিনে দেখা যেত
    // না, sync-ও silently fail করতো)। item.sourceSheet — যেটা fromQuizItem/
    // fromQBankItem/fromStudyItem তৈরির সময়ই সঠিকভাবে বসানো হয় — এখন সরাসরি
    // ব্যবহার করা হচ্ছে; পুরনো heuristic শুধু fallback হিসেবে থাকলো (যদি কখনো
    // sourceSheet খালি আসে, যেমন খুব পুরনো cached/serialized item)। ──
    val sheet = item.sourceSheet.ifBlank {
        when {
            item.year.isNotBlank() || item.examName.isNotBlank() -> "QBank"
            item.isStudy() -> "Study"
            item.isMcq()   -> "Quiz"
            else           -> "Study"
        }
    }
    val fieldLabel = ADMIN_FIELD_LABELS[fieldId] ?: fieldId
    val adminIndigo = Color(0xFF4F46E5)

    var text        by remember { mutableStateOf(initialValue) }
    var isSaving    by remember { mutableStateOf(false) }
    var showVideoDialog by remember { mutableStateOf(false) }   // 🎬 ব্যাখ্যা/টেকনিকে ভিডিও লিংক
    // ── পুরো প্রশ্ন কার্ড ডিলিট — শুধু এই ফিল্ড না, পুরো row (প্রশ্ন+অপশন+
    // উত্তর+ব্যাখ্যা+টেকনিক সব) ডিলিট হয়ে যায়, তাই confirm করার জন্য
    // আলাদা রেড ওয়ার্নিং ডায়ালগ দেখানো হয় ──
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var isDeleting        by remember { mutableStateOf(false) }
    // ── "🔄 Regenerate" — নতুন লেখা প্রশ্ন (text) থেকে AI দিয়ে ৪টা অপশন + সঠিক
    // উত্তর তৈরি হলে এখানে জমা থাকে, প্রিভিউ হিসেবে দেখানো হয়, "Update" চাপলে
    // প্রশ্নের সাথে এই ফিল্ডগুলোও একসাথে সেভ হয় (দেখো doSave() নিচে) ──
    var regenerated     by remember { mutableStateOf<com.hanif.smartstudy.data.remote.RegeneratedMcq?>(null) }
    var isRegenerating  by remember { mutableStateOf(false) }
    var regenerateError by remember { mutableStateOf<String?>(null) }
    val scope       = rememberCoroutineScope()

    val doRegenerate: () -> Unit = {
        if (onRegenerateOptions != null && text.isNotBlank() && !isRegenerating) {
            scope.launch {
                isRegenerating = true
                regenerateError = null
                try {
                    val result = onRegenerateOptions(text.trim())
                    if (result != null) {
                        regenerated = result
                    } else {
                        regenerateError = "AI দিয়ে অপশন তৈরি করা যায়নি — Settings-এ API key যোগ করা আছে কিনা চেক করো, অথবা আবার চেষ্টা করো।"
                    }
                } catch (e: Exception) {
                    regenerateError = "একটা সমস্যা হয়েছে, আবার চেষ্টা করো।"
                }
                isRegenerating = false
            }
        }
    }

    val doSave: () -> Unit = {
        scope.launch {
            isSaving = true
            val value = text.trim()
            val fields = mutableMapOf<String, String>()
            when (fieldId) {
                "question"    -> {
                    fields["question"] = value
                    // ── Regenerate করা থাকলে প্রশ্নের সাথে নতুন অপশন/উত্তরও একসাথে সেভ হয় ──
                    regenerated?.let { r ->
                        fields["option1"] = r.optionA
                        fields["option2"] = r.optionB
                        fields["option3"] = r.optionC
                        fields["option4"] = r.optionD
                        fields["correct"] = r.correctAnswer
                        fields["answer"]  = r.correctAnswer
                    }
                }
                "optA"        -> fields["option1"] = value
                "optB"        -> fields["option2"] = value
                "optC"        -> fields["option3"] = value
                "optD"        -> fields["option4"] = value
                "answer"      -> { fields["correct"] = value; fields["answer"] = value }
                "explanation" -> fields["explanation"] = value
                "technique"   -> fields["technique"] = value
            }
            try {
                if (onAdminEdit != null) {
                    onAdminEdit(sheet, item.id, fields, item.question.take(60))
                } else {
                    FirebaseDataService.adminUpdateQuestionField(sheet, item.id, fields)
                }
            } catch (_: Exception) { }
            isSaving = false
            onDismiss()
        }
    }

    val doDelete: () -> Unit = {
        scope.launch {
            isDeleting = true
            try {
                if (onAdminDelete != null) {
                    onAdminDelete(sheet, item.id, item.question.take(60))
                } else {
                    FirebaseDataService.adminDeleteQuestion(sheet, item.id)
                }
            } catch (_: Exception) { }
            isDeleting = false
            showDeleteConfirm = false
            onDismiss()
        }
    }

    Dialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        properties = androidx.compose.ui.window.DialogProperties(
            usePlatformDefaultWidth = false
        )
    ) {
        Surface(
            // ── FIX ("কিবোর্ড খুললে Close/Update বাটন কিবোর্ডের নিচে চাপা পড়ে যায়"):
            // আগে এই Dialog-এর কোনো IME-awareness ছিল না — 280dp-এর OutlinedTextField
            // (multi-line) ফোকাস করে কিবোর্ড খুললে পুরো Column-টাই স্ক্রিনের বাইরে/
            // কিবোর্ডের নিচে চলে যেত, কারণ Dialog নিজে কিবোর্ড ইনসেট হ্যান্ডেল করে না।
            // এখন Surface-এ .imePadding() যোগ করা হয়েছে — কিবোর্ড খুললে এটা সেই
            // পরিমাণ উপরে উঠে যায়, আর .heightIn(max=...) + ভেতরে verticalScroll দিয়ে
            // ছোট স্ক্রিনেও পুরো ডায়ালগ (Close/Update বাটনসহ) সবসময় দৃশ্যমান থাকে,
            // দরকার হলে ভেতরের কনটেন্ট (টেক্সট ফিল্ড ইত্যাদি) স্ক্রল হয়। ──
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .imePadding()
                .heightIn(max = 560.dp),
            shape    = RoundedCornerShape(20.dp),
            color    = MaterialTheme.colorScheme.surface
        ) {
            Column(
                Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "তথ্য ইডিট করুন",
                        fontSize   = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color      = adminIndigo,
                        fontFamily = NotoSansBengali
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // ── পুরো প্রশ্ন কার্ড ডিলিট বাটন — শুধু "প্রশ্ন" (question) ফিল্ড
                        // ইডিটে দেখাবে। উত্তর/ব্যাখ্যা/টেকনিক/অপশন ইডিটে এই বাটন থাকবে না,
                        // যাতে ভুলবশত অন্য ফিল্ড ইডিট করার সময় পুরো প্রশ্ন কার্ড ডিলিট না হয়ে যায় ──
                        if (fieldId == "question") {
                            Surface(
                                onClick  = { if (!isSaving && !isDeleting) showDeleteConfirm = true },
                                shape    = RoundedCornerShape(20.dp),
                                color    = RedWrong.copy(alpha = 0.12f)
                            ) {
                                Icon(
                                    Icons.Default.Delete,
                                    contentDescription = "পুরো প্রশ্ন কার্ড ডিলিট করুন",
                                    tint = RedWrong,
                                    modifier = Modifier.padding(6.dp).size(18.dp)
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                fieldLabel,
                                modifier   = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                fontSize   = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color      = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontFamily = NotoSansBengali
                            )
                        }
                    }
                }

                // ── FIX ("কিবোর্ড খুললে Update/Close বাটন এর নিচে চাপা পড়ে যায়"):
                // আগে এই বাটন দুটো সবার নিচে (টেক্সট-ফিল্ডের পরে) ছিল — মাল্টি-লাইন
                // টেক্সট-ফিল্ড ফোকাস করে কিবোর্ড খুললে ছোট স্ক্রিনে স্ক্রল করেও অনেক সময়
                // বাটন দেখা যেত না/কিবোর্ডের নিচে ঢুকে যেত। এখন Close/Update বাটন হেডারের
                // ঠিক নিচে (সবার উপরে, টেক্সট-ফিল্ডের আগে) বসানো হলো — কিবোর্ড যতই বড়
                // হোক, এই বাটন দুটো সবসময় প্রথমেই দৃশ্যমান, স্ক্রল করারও দরকার নেই। ──
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick  = { if (!isSaving) onDismiss() },
                        modifier = Modifier.weight(1f).height(48.dp),
                        shape    = RoundedCornerShape(12.dp),
                        colors   = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                    ) {
                        Text("Close", fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Button(
                        onClick  = { if (!isSaving) doSave() },
                        enabled  = !isSaving,
                        modifier = Modifier.weight(1f).height(48.dp),
                        shape    = RoundedCornerShape(12.dp),
                        colors   = ButtonDefaults.buttonColors(containerColor = adminIndigo)
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(Modifier.size(18.dp), Color.White, strokeWidth = 2.dp)
                        } else {
                            Text("Update", fontWeight = FontWeight.ExtraBold, color = Color.White)
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))
                Text(
                    "ID: ${item.id}",
                    fontSize   = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color      = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    fontFamily = NotoSansBengali
                )
                Spacer(Modifier.height(12.dp))
                // ── 🎬 ব্যাখ্যা/টেকনিকে ভিডিও যোগ: আগে হেডিং, তারপর লিংক পেস্ট → [হেডিং](লিংক) বসে যায় ──
                if (fieldId == "explanation" || fieldId == "technique") {
                    OutlinedButton(
                        onClick  = { showVideoDialog = true },
                        modifier = Modifier.fillMaxWidth().height(42.dp),
                        shape    = RoundedCornerShape(12.dp)
                    ) {
                        Text("🎬 ভিডিও লিংক যোগ করুন", fontFamily = NotoSansBengali, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                    Spacer(Modifier.height(10.dp))
                }
                OutlinedTextField(
                    value         = text,
                    onValueChange = { text = it },
                    modifier      = Modifier.fillMaxWidth().height(280.dp),
                    placeholder   = { Text("এখানে লিখুন...", fontFamily = NotoSansBengali, color = Color(0xFFCBD5E1)) },
                    textStyle     = androidx.compose.ui.text.TextStyle(
                        fontSize = 14.sp, fontWeight = FontWeight.Medium,
                        fontFamily = NotoSansBengali, lineHeight = 20.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    shape         = RoundedCornerShape(16.dp),
                    colors        = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor   = adminIndigo,
                        unfocusedBorderColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                )

                // ── "🔄 Regenerate" — শুধু "প্রশ্ন" ফিল্ড এডিটে দেখাবে, আর caller
                // onRegenerateOptions দিয়ে থাকলেই (নাহলে বাটনটাই থাকবে না) ──
                if (fieldId == "question" && onRegenerateOptions != null) {
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(
                        onClick  = doRegenerate,
                        enabled  = !isRegenerating && text.isNotBlank(),
                        modifier = Modifier.fillMaxWidth().height(46.dp),
                        shape    = RoundedCornerShape(12.dp)
                    ) {
                        if (isRegenerating) {
                            CircularProgressIndicator(Modifier.size(18.dp), adminIndigo, strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text("অপশন তৈরি হচ্ছে...", fontFamily = NotoSansBengali, fontWeight = FontWeight.Bold)
                        } else {
                            Text("🔄 Regenerate অপশন ও উত্তর", fontFamily = NotoSansBengali, fontWeight = FontWeight.Bold)
                        }
                    }
                    Text(
                        "এখানে প্রশ্ন এডিট করে এই বাটনে চাপলে নতুন প্রশ্ন অনুযায়ী ৪টা অপশন ও সঠিক উত্তর AI দিয়ে আবার তৈরি হবে।",
                        fontSize = 10.sp, fontFamily = NotoSansBengali,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                    regenerateError?.let {
                        Text(it, fontSize = 11.sp, fontFamily = NotoSansBengali, color = RedWrong,
                            modifier = Modifier.padding(top = 6.dp))
                    }
                    regenerated?.let { r ->
                        Spacer(Modifier.height(10.dp))
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = adminIndigo.copy(alpha = 0.06f)
                        ) {
                            Column(Modifier.padding(12.dp)) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("নতুন প্রিভিউ (Update চাপলে সেভ হবে)", fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold, color = adminIndigo, fontFamily = NotoSansBengali)
                                    Surface(
                                        onClick = { regenerated = null },
                                        shape = RoundedCornerShape(20.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant
                                    ) {
                                        Text("✕ বাতিল", fontSize = 10.sp, fontFamily = NotoSansBengali,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                                    }
                                }
                                Spacer(Modifier.height(6.dp))
                                listOf("ক" to r.optionA, "খ" to r.optionB, "গ" to r.optionC, "ঘ" to r.optionD)
                                    .forEach { (label, opt) ->
                                        val isCorrect = opt == r.correctAnswer
                                        Text(
                                            "$label) $opt${if (isCorrect) "  ✓" else ""}",
                                            fontSize = 12.sp, fontFamily = NotoSansBengali,
                                            fontWeight = if (isCorrect) FontWeight.Bold else FontWeight.Normal,
                                            color = if (isCorrect) GreenOk else MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.padding(vertical = 2.dp)
                                        )
                                    }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showVideoDialog) {
        VideoLinkAddDialog(
            onDismiss = { showVideoDialog = false },
            onInsert  = { md ->
                text = if (text.isBlank()) md else text.trimEnd() + "\n" + md
                showVideoDialog = false
            }
        )
    }

    // ── রেড ওয়ার্নিং: পুরো প্রশ্ন কার্ড ডিলিট কনফার্মেশন ──
    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { if (!isDeleting) showDeleteConfirm = false },
            icon = { Text("⚠️", fontSize = 28.sp) },
            title = {
                Text(
                    "পুরো প্রশ্ন কার্ড ডিলিট করবেন?",
                    fontWeight = FontWeight.ExtraBold,
                    color = RedWrong,
                    fontFamily = NotoSansBengali
                )
            },
            text = {
                Text(
                    "শুধু এই ফিল্ড না — প্রশ্ন, চারটা অপশন, সঠিক উত্তর, ব্যাখ্যা, টেকনিক " +
                        "সহ পুরো প্রশ্ন কার্ডটাই স্থায়ীভাবে মুছে যাবে। এই কাজটি ফিরিয়ে আনা যাবে না।",
                    fontFamily = NotoSansBengali,
                    lineHeight = 20.sp
                )
            },
            confirmButton = {
                Button(
                    onClick  = doDelete,
                    enabled  = !isDeleting,
                    colors   = ButtonDefaults.buttonColors(containerColor = RedWrong)
                ) {
                    if (isDeleting) {
                        CircularProgressIndicator(Modifier.size(16.dp), Color.White, strokeWidth = 2.dp)
                    } else {
                        Text("হ্যাঁ, ডিলিট করুন", fontWeight = FontWeight.ExtraBold,
                            color = Color.White, fontFamily = NotoSansBengali)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { if (!isDeleting) showDeleteConfirm = false }) {
                    Text("বাতিল", fontFamily = NotoSansBengali)
                }
            }
        )
    }
}

// ── Rich text parser (used by preview) ───────────────────────────────────────
internal fun parseRichAnnotated(raw: String, baseSizeSp: Float = 13f): AnnotatedString {
    val cleaned = raw
        .replace("<mark><b>", "<hb>").replace("</b></mark>", "</hb>")
        .replace("<mark>",    "<hb>").replace("</mark>",     "</hb>")

    return buildAnnotatedString {
        var i = 0
        while (i < cleaned.length) {
            when {
                cleaned.startsWith("**", i) -> {
                    val end = cleaned.indexOf("**", i + 2)
                    if (end == -1) { append(cleaned[i]); i++ }
                    else { withStyle(SpanStyle(fontWeight = FontWeight.ExtraBold)) { append(cleaned.substring(i+2,end)) }; i=end+2 }
                }
                cleaned.startsWith("__", i) -> {
                    val end = cleaned.indexOf("__", i + 2)
                    if (end == -1) { append(cleaned[i]); i++ }
                    else { withStyle(SpanStyle(textDecoration = TextDecoration.Underline)) { append(cleaned.substring(i+2,end)) }; i=end+2 }
                }
                cleaned.startsWith("++", i) -> {
                    val end = cleaned.indexOf("++", i + 2)
                    if (end == -1) { append(cleaned[i]); i++ }
                    else { withStyle(SpanStyle(fontSize = (baseSizeSp+3).sp)) { append(cleaned.substring(i+2,end)) }; i=end+2 }
                }
                cleaned[i] == '*' && !cleaned.startsWith("**", i) -> {
                    val end = cleaned.indexOf('*', i+1).let { if (it != -1 && !cleaned.startsWith("**", it)) it else -1 }
                    if (end == -1) { append(cleaned[i]); i++ }
                    else { withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { append(cleaned.substring(i+1,end)) }; i=end+1 }
                }
                cleaned.startsWith("<hb>", i) -> {
                    val end = cleaned.indexOf("</hb>", i+4)
                    if (end == -1) { append(cleaned[i]); i++ }
                    else {
                        withStyle(SpanStyle(fontWeight = FontWeight.ExtraBold, background = Color(0x33F59E0B))) {
                            append(cleaned.substring(i+4, end))
                        }
                        i = end + 5
                    }
                }
                cleaned.startsWith("<b>", i) -> {
                    val end = cleaned.indexOf("</b>", i+3)
                    if (end == -1) { append(cleaned[i]); i++ }
                    else { withStyle(SpanStyle(fontWeight = FontWeight.ExtraBold)) { append(cleaned.substring(i+3,end)) }; i=end+4 }
                }
                cleaned.startsWith("<i>", i) -> {
                    val end = cleaned.indexOf("</i>", i+3)
                    if (end == -1) { append(cleaned[i]); i++ }
                    else { withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { append(cleaned.substring(i+3,end)) }; i=end+4 }
                }
                cleaned.startsWith("<u>", i) -> {
                    val end = cleaned.indexOf("</u>", i+3)
                    if (end == -1) { append(cleaned[i]); i++ }
                    else { withStyle(SpanStyle(textDecoration = TextDecoration.Underline)) { append(cleaned.substring(i+3,end)) }; i=end+4 }
                }
                cleaned.startsWith("<li>", i) -> {
                    val end = cleaned.indexOf("</li>", i+4)
                    if (end == -1) { append(cleaned[i]); i++ }
                    else { append("• "); append(cleaned.substring(i+4, end)); append("\n"); i = end + 5 }
                }
                cleaned.startsWith("</", i) -> {
                    val tagEnd = cleaned.indexOf('>', i)
                    i = if (tagEnd == -1) i+1 else tagEnd+1
                }
                else -> { append(cleaned[i]); i++ }
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════════
//  ADMIN DRAG-TO-REORDER — On-the-spot position change
//  Long-press করে ধরো → drag করো → ছেড়ে দাও → Firebase এ save
// ═══════════════════════════════════════════════════════════════

/**
 * AdminDragHandle — Admin mode এ প্রতিটা item এর পাশে দেখাবে।
 * এটা দেখলে বুঝবে এটা drag করা যাবে।
 */
@Composable
fun AdminDragHandle(modifier: Modifier = Modifier) {
    Icon(
        imageVector = Icons.Default.DragHandle,
        contentDescription = "Drag to reorder",
        tint = Color(0xFF94A3B8),
        modifier = modifier.size(20.dp)
    )
}

/**
 * AdminDraggableItem — যেকোনো admin-draggable item এর wrapper।
 * Long-press করলে drag শুরু হয়, ছেড়ে দিলে onDrop(fromIdx, toIdx) call হয়।
 *
 * isDragging = এই item টা এখন drag হচ্ছে কিনা
 * dragOffsetY = drag করার সময় Y offset (px)
 */
@Composable
fun AdminDraggableItem(
    index      : Int,
    isDragging : Boolean,
    dragOffsetY: Float,
    modifier   : Modifier = Modifier,
    content    : @Composable () -> Unit
) {
    val elevation by animateFloatAsState(if (isDragging) 16f else 2f, label = "dragElev")
    val scale     by animateFloatAsState(if (isDragging) 1.03f else 1f, label = "dragScale")
    val alpha     by animateFloatAsState(if (isDragging) 0.92f else 1f, label = "dragAlpha")

    Box(
        modifier = modifier
            .graphicsLayer {
                translationY = if (isDragging) dragOffsetY else 0f
                scaleX       = scale
                scaleY       = scale
                this.alpha   = alpha
                shadowElevation = elevation
            }
            .zIndex(if (isDragging) 10f else 0f)
    ) {
        content()
    }
}

/**
 * AdminReorderableQuestionList — Admin mode এ question drag-reorder।
 * Long-press on handle → drag → release → Firebase save।
 *
 * FIX: real-time swap + scroll conflict নেই।
 */
@Composable
fun AdminReorderableQuestionList(
    questions  : List<QuestionItem>,
    isAdmin    : Boolean,
    onReorder  : (from: Int, to: Int) -> Unit,
    modifier   : Modifier = Modifier,
    itemContent: @Composable (index: Int, item: QuestionItem, dragModifier: Modifier) -> Unit
) {
    if (!isAdmin) {
        questions.forEachIndexed { idx, q -> itemContent(idx, q, Modifier) }
        return
    }

    val localItems = remember(questions) { questions.toMutableStateList() }
    var draggingIdx  by remember { mutableStateOf(-1) }
    var dragOffsetY  by remember { mutableStateOf(0f) }
    val itemHeights  = remember { mutableStateMapOf<Int, Float>() }

    Column(modifier = modifier) {
        localItems.forEachIndexed { idx, q ->
            val isDragging = draggingIdx == idx
            val steps = if (isDragging && itemHeights.isNotEmpty()) {
                val avgH = itemHeights.values.average().toFloat().takeIf { it > 0f } ?: 1f
                (dragOffsetY / avgH).toInt()
            } else 0
            val targetIdx = if (draggingIdx >= 0)
                (draggingIdx + steps).coerceIn(0, localItems.lastIndex) else -1

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        if (isDragging) {
                            translationY    = dragOffsetY
                            scaleX          = 1.02f
                            scaleY          = 1.02f
                            alpha           = 0.94f
                            shadowElevation = 20f
                        }
                    }
                    .zIndex(if (isDragging) 10f else 0f),
                verticalAlignment = Alignment.Top
            ) {
                Box(
                    modifier = Modifier
                        .width(36.dp)
                        .padding(top = 16.dp)
                        .pointerInput(Unit) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = { _ ->
                                    draggingIdx = idx
                                    dragOffsetY = 0f
                                },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    dragOffsetY += dragAmount.y
                                    val avgH = itemHeights.values.average()
                                        .toFloat().takeIf { it > 0f } ?: return@detectDragGesturesAfterLongPress
                                    val s    = (dragOffsetY / avgH).toInt()
                                    val newTo = (draggingIdx + s).coerceIn(0, localItems.lastIndex)
                                    if (newTo != draggingIdx) {
                                        val moved = localItems.removeAt(draggingIdx)
                                        localItems.add(newTo, moved)
                                        dragOffsetY -= s * avgH
                                        draggingIdx = newTo
                                    }
                                },
                                onDragEnd = {
                                    val finalIdx = draggingIdx
                                    val originalFrom = questions.indexOfFirst { it.id == localItems.getOrNull(finalIdx)?.id }
                                    if (originalFrom >= 0 && originalFrom != finalIdx)
                                        onReorder(originalFrom, finalIdx)
                                    draggingIdx = -1; dragOffsetY = 0f
                                },
                                onDragCancel = { draggingIdx = -1; dragOffsetY = 0f }
                            )
                        },
                    contentAlignment = Alignment.TopCenter
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(3.5.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        repeat(3) {
                            Box(
                                Modifier.width(16.dp).height(2.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(if (isDragging) Color(0xFF4F46E5) else Color(0xFFB0BEC5))
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .onGloballyPositioned { c -> itemHeights[idx] = c.size.height.toFloat() }
                ) {
                    itemContent(idx, q, Modifier)
                }
            }

            if (draggingIdx >= 0 && draggingIdx != idx && targetIdx == idx) {
                Box(
                    Modifier.fillMaxWidth().height(2.dp).padding(horizontal = 8.dp)
                        .clip(RoundedCornerShape(2.dp)).background(Color(0xFF4F46E5))
                )
            }
        }
    }
}


/**
 * AdminReorderableList<T> — Generic drag-reorder।
 * Subject / SubTopic list এ use হয়।
 *
 * FIX: আগের version এ LazyColumn scroll এর সাথে drag conflict করত।
 * এখন item এর position track করে itemOffsets দিয়ে — scroll এর বাইরে।
 * Handle টা পুরো Row এর বাম পাশে, long-press এ drag শুরু।
 */
@Composable
fun <T> AdminReorderableList(
    items      : List<T>,
    isAdmin    : Boolean,
    keyOf      : (T) -> String,
    onReorder  : (from: Int, to: Int) -> Unit,
    modifier   : Modifier = Modifier,
    itemContent: @Composable (index: Int, item: T) -> Unit
) {
    if (!isAdmin) {
        Column(modifier) {
            items.forEachIndexed { idx, item -> itemContent(idx, item) }
        }
        return
    }

    // mutable list — drag হলে immediately reorder করি (visual feedback)
    val localItems = remember(items) { items.toMutableStateList() }

    // drag state
    var draggingIdx  by remember { mutableStateOf(-1) }
    var dragOffsetY  by remember { mutableStateOf(0f) }
    // প্রতিটা item এর height track করি
    val itemHeights  = remember { mutableStateMapOf<Int, Float>() }

    Column(modifier = modifier) {
        localItems.forEachIndexed { idx, item ->
            val isDragging = draggingIdx == idx

            // dragging item কত steps move হয়েছে
            val steps = if (isDragging && itemHeights.isNotEmpty()) {
                val avgH = itemHeights.values.average().toFloat().takeIf { it > 0f } ?: 1f
                (dragOffsetY / avgH).toInt()
            } else 0
            val targetIdx = if (draggingIdx >= 0)
                (draggingIdx + steps).coerceIn(0, localItems.lastIndex) else -1

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        if (isDragging) {
                            translationY    = dragOffsetY
                            scaleX          = 1.02f
                            scaleY          = 1.02f
                            alpha           = 0.94f
                            shadowElevation = 20f
                        }
                    }
                    .zIndex(if (isDragging) 10f else 0f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // ── Drag Handle ──
                // pointerInput এখানে — handle touch করলেই drag, scroll এ যাবে না
                Box(
                    modifier = Modifier
                        .width(36.dp)
                        .fillMaxHeight()
                        .pointerInput(Unit) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = { _ ->
                                    draggingIdx = idx
                                    dragOffsetY = 0f
                                },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    dragOffsetY += dragAmount.y
                                    // Real-time swap: threshold পার হলে swap করো
                                    val avgH = itemHeights.values.average()
                                        .toFloat().takeIf { it > 0f } ?: return@detectDragGesturesAfterLongPress
                                    val s    = (dragOffsetY / avgH).toInt()
                                    val newTo = (draggingIdx + s).coerceIn(0, localItems.lastIndex)
                                    if (newTo != draggingIdx) {
                                        val moved = localItems.removeAt(draggingIdx)
                                        localItems.add(newTo, moved)
                                        // offset reset — নতুন position থেকে শুরু
                                        dragOffsetY -= s * avgH
                                        draggingIdx = newTo
                                    }
                                },
                                onDragEnd = {
                                    val finalIdx = draggingIdx
                                    // original list এর index খুঁজে বের করো
                                    val originalFrom = items.indexOfFirst { keyOf(it) == keyOf(localItems[finalIdx]) }
                                    if (originalFrom >= 0 && originalFrom != finalIdx) {
                                        onReorder(originalFrom, finalIdx)
                                    } else if (finalIdx >= 0) {
                                        // local reorder ই হয়েছে — ViewModel কে জানাও
                                        onReorder(finalIdx, finalIdx)
                                    }
                                    draggingIdx = -1
                                    dragOffsetY = 0f
                                },
                                onDragCancel = {
                                    draggingIdx = -1
                                    dragOffsetY = 0f
                                }
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    // ≡ হ্যান্ডেল আইকন
                    Column(
                        verticalArrangement = Arrangement.spacedBy(3.5.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(vertical = 8.dp)
                    ) {
                        repeat(3) {
                            Box(
                                Modifier
                                    .width(16.dp)
                                    .height(2.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(
                                        if (isDragging) Color(0xFF4F46E5)
                                        else Color(0xFFB0BEC5)
                                    )
                            )
                        }
                    }
                }

                // ── Item content ──
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .onGloballyPositioned { coords ->
                            itemHeights[idx] = coords.size.height.toFloat()
                        }
                ) {
                    itemContent(idx, item)
                }
            }

            // Drop indicator — target position এ নীল রেখা
            if (draggingIdx >= 0 && draggingIdx != idx && targetIdx == idx) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .padding(horizontal = 8.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color(0xFF4F46E5))
                )
            }
        }
    }
}


/**
 * AdminOptionReorderRow — MCQ options drag-reorder।
 * Admin শুধু long-press করে A/B/C/D option drag করে position বদলাতে পারবে।
 * Firebase এ correct answer automatically update হবে।
 *
 * onReorder(fromOptIdx, toOptIdx): 0=A, 1=B, 2=C, 3=D
 */
@Composable
fun AdminOptionReorderRow(
    optionText  : String,
    optionLabel : String,        // "A", "B", "C", "D"
    isCorrect   : Boolean,
    isAdmin     : Boolean,
    optionIdx   : Int,
    onReorder   : (from: Int, to: Int) -> Unit,
    modifier    : Modifier = Modifier,
    content     : @Composable () -> Unit
) {
    if (!isAdmin) {
        content()
        return
    }

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Mini drag handle (option এর বাম পাশে)
        Box(
            Modifier
                .width(24.dp)
                .pointerInput(optionIdx) {
                    detectDragGesturesAfterLongPress(
                        onDragStart = { /* handled in parent */ },
                        onDrag      = { _, _ -> },
                        onDragEnd   = { },
                        onDragCancel = { }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                repeat(2) {
                    Box(Modifier.width(10.dp).height(2.dp).clip(RoundedCornerShape(1.dp))
                        .background(Color(0xFFCBD5E1)))
                }
            }
        }

        Box(Modifier.weight(1f)) { content() }
    }
}

/**
 * বাংলা-বান্ধব ব্যাকস্পেস: Compose-এর ডিফল্ট ব্যাকস্পেস পুরো "অক্ষর-গুচ্ছ" (grapheme) একবারে কাটে,
 * তাই "মা" এক চাপেই পুরো যেত। এখানে একবারে একটা কোড-পয়েন্ট কাটে — "মা"-তে আগে কার (া) কাটে,
 * তারপর ম। "ক্ষ"-এর মতো যুক্তাক্ষরে শেষ ব্যঞ্জন কাটলে ঝুলে থাকা হসন্ত (্)-ও সাথে যায়।
 * সিলেকশন থাকলে বা কার্সর শুরুতে থাকলে null — তখন ডিফল্ট আচরণই চলবে।
 */
fun backspaceOneCodePoint(v: TextFieldValue): TextFieldValue? {
    if (!v.selection.collapsed) return null
    val end = v.selection.start
    if (end <= 0 || end > v.text.length) return null
    val t = v.text
    var start = t.offsetByCodePoints(end, -1)
    val removed = t.codePointAt(start)
    val isBnConsonant = removed in 0x0995..0x09B9 || removed in 0x09DC..0x09DF || removed == 0x09F0 || removed == 0x09F1
    if (isBnConsonant && start > 0 && t[start - 1] == '\u09CD') start -= 1   // হসন্ত
    val nt = t.removeRange(start, end)
    return TextFieldValue(nt, TextRange(start))
}

fun Modifier.bengaliBackspace(value: () -> TextFieldValue, onChange: (TextFieldValue) -> Unit): Modifier =
    this.onPreviewKeyEvent { ev ->
        if (ev.type == KeyEventType.KeyDown && ev.key == Key.Backspace &&
            !ev.isCtrlPressed && !ev.isAltPressed && !ev.isMetaPressed) {
            val nv = backspaceOneCodePoint(value())
            if (nv != null) { onChange(nv); true } else false
        } else false
    }


// ────────────────────────────────────────────────────────────────
// 🏷 ট্যাগ বক্স — টেকনিক যে ধারণা শেখায় সেটা এক-দুই বাক্যে লিখুন (যেমন "মৌলিক সংখ্যা")।
// ঐচ্ছিক: খালি রেখেও সেভ করা যায়। toggle-এর অবস্থা মনে থাকে (ডিফল্ট: খোলা)।
// ট্যাগ দিলে অন্য প্রশ্নে সেই ধারণা খুঁজে "সম্পর্কিত প্রশ্ন" প্রস্তাবে আনা হয়।
// ────────────────────────────────────────────────────────────────
@Composable
private fun TechniqueTagBox(
    open: Boolean, onOpenChange: (Boolean) -> Unit,
    tags: List<String>, onTagsChange: (List<String>) -> Unit,
    input: TextFieldValue, onInputChange: (TextFieldValue) -> Unit,
    recent: List<String>, textColor: Color
) {
    fun add(raw: String) {
        val t = TechniqueTagStore.clean(raw)
        if (t.isBlank() || tags.size >= 5 || tags.any { it.equals(t, true) }) return
        onTagsChange(tags + t)
    }
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "🏷 ট্যাগ" + if (tags.isNotEmpty()) " (${tags.size})" else "",
                fontSize = 12.sp, fontWeight = FontWeight.Bold, color = textColor, fontFamily = NotoSansBengali,
                modifier = Modifier.weight(1f)
            )
            Text("ঐচ্ছিক", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = NotoSansBengali)
            Spacer(Modifier.width(6.dp))
            Switch(
                checked = open, onCheckedChange = onOpenChange,
                colors = SwitchDefaults.colors(checkedThumbColor = Indigo600)
            )
        }
        if (open) {
            Text(
                "ধারণা লিখুন, যেমন: মৌলিক সংখ্যা। শুধু \"মৌলিক\" না — পুরো ধারণা লিখলে ভুল প্রশ্ন কম আসে। একাধিকও দেওয়া যায়।",
                fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = NotoSansBengali
            )
            if (tags.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    tags.forEach { t ->
                        Surface(
                            onClick = { onTagsChange(tags - t) },
                            shape = RoundedCornerShape(50), color = Indigo600.copy(alpha = 0.14f)
                        ) {
                            Text(
                                "$t  ✕", fontSize = 11.sp, color = Indigo600, fontWeight = FontWeight.Bold,
                                fontFamily = NotoSansBengali, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
            if (tags.size < 5) {
                Spacer(Modifier.height(4.dp))
                OutlinedTextField(
                    value = input,
                    onValueChange = { v ->
                        val tx = v.text
                        if (tx.endsWith(",") || tx.endsWith("،") || tx.endsWith("\n")) { add(tx.dropLast(1)); onInputChange(TextFieldValue("")) }
                        else onInputChange(v)
                    },
                    placeholder = { Text("ট্যাগ লিখুন…", fontSize = 12.sp, fontFamily = NotoSansBengali) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().bengaliBackspace({ input }, onInputChange),
                    shape = RoundedCornerShape(10.dp),
                    textStyle = LocalTextStyle.current.copy(fontFamily = NotoSansBengali, fontSize = 13.sp, color = textColor),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Done),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { add(input.text); onInputChange(TextFieldValue("")) }),
                    trailingIcon = {
                        TextButton(
                            onClick = { add(input.text); onInputChange(TextFieldValue("")) },
                            enabled = input.text.isNotBlank()
                        ) { Text("যোগ", fontFamily = NotoSansBengali, fontSize = 12.sp) }
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Indigo600, focusedTextColor = textColor,
                        unfocusedTextColor = textColor, cursorColor = Indigo600
                    )
                )
                // আগে ব্যবহার করা ট্যাগ — ট্যাপ করলেই যোগ
                val q = input.text.trim()
                val sugg = recent.filter { r -> tags.none { it.equals(r, true) } && (q.isEmpty() || r.contains(q, true)) }.take(8)
                if (sugg.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        sugg.forEach { r ->
                            Surface(
                                onClick = { add(r); onInputChange(TextFieldValue("")) },
                                shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Text("+ $r", fontSize = 11.sp, fontFamily = NotoSansBengali,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}


// ═══════════════════════════════════════════════════════════════
//  AdminFullEditDialog — ☰ মেনুর "✎ Edit" থেকে খোলে (শুধু Admin)।
//  বর্তমান প্রশ্নের প্রশ্ন/অপশন/উত্তর/ব্যাখ্যা/টেকনিক সব একসাথে
//  edit করে একবারে save — onAdminEdit পথে server-এ যায়।
// ═══════════════════════════════════════════════════════════════
@Composable
fun AdminFullEditDialog(
    item          : QuestionItem,
    onDismiss     : () -> Unit,
    onAdminEdit   : ((sheet: String, rowKey: String, fields: Map<String, String>, preview: String) -> Unit)? = null,
    onAdminDelete : ((sheet: String, rowKey: String, preview: String) -> Unit)? = null
) {
    val sheet = item.sourceSheet.ifBlank {
        when {
            item.year.isNotBlank() || item.examName.isNotBlank() -> "QBank"
            item.isStudy() -> "Study"
            item.isMcq()   -> "Quiz"
            else           -> "Study"
        }
    }
    val adminIndigo = Color(0xFF4F46E5)
    var question    by remember(item.id) { mutableStateOf(item.question) }
    var optA        by remember(item.id) { mutableStateOf(item.optionA) }
    var optB        by remember(item.id) { mutableStateOf(item.optionB) }
    var optC        by remember(item.id) { mutableStateOf(item.optionC) }
    var optD        by remember(item.id) { mutableStateOf(item.optionD) }
    var answer      by remember(item.id) { mutableStateOf(item.answer) }
    var explanation by remember(item.id) { mutableStateOf(item.explanation) }
    var technique   by remember(item.id) { mutableStateOf(item.technique) }
    var isSaving    by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val showOptions = item.isMcq() || optA.isNotBlank() || optB.isNotBlank() ||
        optC.isNotBlank() || optD.isNotBlank()

    val doSave: () -> Unit = {
        scope.launch {
            isSaving = true
            val fields = mutableMapOf<String, String>()
            fields["question"] = question.trim()
            if (showOptions) {
                fields["option1"] = optA.trim()
                fields["option2"] = optB.trim()
                fields["option3"] = optC.trim()
                fields["option4"] = optD.trim()
            }
            fields["correct"] = answer.trim()
            fields["answer"] = answer.trim()
            fields["explanation"] = explanation.trim()
            fields["technique"] = technique.trim()
            try {
                if (onAdminEdit != null) {
                    onAdminEdit(sheet, item.id, fields, item.question.take(60))
                } else {
                    FirebaseDataService.adminUpdateQuestionField(sheet, item.id, fields)
                }
            } catch (_: Exception) { }
            isSaving = false
            onDismiss()
        }
    }

    @Composable
    fun editField(label: String, value: String, minHeight: Int, onChange: (String) -> Unit) {
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold,
            color = adminIndigo, fontFamily = NotoSansBengali)
        Spacer(Modifier.height(4.dp))
        OutlinedTextField(
            value = value,
            onValueChange = onChange,
            modifier = Modifier.fillMaxWidth().heightIn(min = minHeight.dp),
            textStyle = androidx.compose.ui.text.TextStyle(
                fontSize = 14.sp, fontWeight = FontWeight.Medium,
                fontFamily = NotoSansBengali, lineHeight = 20.sp,
                color = MaterialTheme.colorScheme.onSurface
            ),
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = adminIndigo,
                unfocusedBorderColor = MaterialTheme.colorScheme.surfaceVariant
            )
        )
        Spacer(Modifier.height(12.dp))
    }

    Dialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(0.94f).imePadding().heightIn(max = 640.dp),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(Modifier.padding(20.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("✎ প্রশ্ন Edit (Admin)", fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold, color = adminIndigo,
                        fontFamily = NotoSansBengali)
                    if (onAdminDelete != null) {
                        Surface(
                            onClick = { if (!isSaving) showDeleteConfirm = true },
                            shape = RoundedCornerShape(20.dp),
                            color = RedWrong.copy(alpha = 0.12f)
                        ) {
                            Icon(Icons.Default.Delete,
                                contentDescription = "পুরো প্রশ্ন ডিলিট করুন",
                                tint = RedWrong,
                                modifier = Modifier.padding(6.dp).size(18.dp))
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text("ID: ${item.id} · $sheet", fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    fontFamily = NotoSansBengali)
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { if (!isSaving) onDismiss() },
                        modifier = Modifier.weight(1f).height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Text("Close", fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Button(
                        onClick = { if (!isSaving) doSave() },
                        enabled = !isSaving,
                        modifier = Modifier.weight(1f).height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = adminIndigo)
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(Modifier.size(18.dp), Color.White, strokeWidth = 2.dp)
                        } else {
                            Text("Save / Update", fontWeight = FontWeight.ExtraBold, color = Color.White)
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    editField("প্রশ্ন", question, 90) { question = it }
                    if (showOptions) {
                        editField("অপশন ক", optA, 48) { optA = it }
                        editField("অপশন খ", optB, 48) { optB = it }
                        editField("অপশন গ", optC, 48) { optC = it }
                        editField("অপশন ঘ", optD, 48) { optD = it }
                    }
                    editField("সঠিক উত্তর", answer, 56) { answer = it }
                    editField("ব্যাখ্যা", explanation, 110) { explanation = it }
                    editField("টেকনিক", technique, 90) { technique = it }
                }
            }
        }
    }

    if (showDeleteConfirm && onAdminDelete != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("পুরো প্রশ্ন ডিলিট করবেন?", fontFamily = NotoSansBengali, fontWeight = FontWeight.ExtraBold) },
            text = { Text("প্রশ্ন, অপশন, উত্তর, ব্যাখ্যা, টেকনিক সব মুছে যাবে।", fontFamily = NotoSansBengali) },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onAdminDelete(sheet, item.id, item.question.take(60))
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RedWrong)
                ) { Text("ডিলিট", fontFamily = NotoSansBengali, fontWeight = FontWeight.Bold, color = Color.White) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("বাতিল", fontFamily = NotoSansBengali)
                }
            }
        )
    }
}
