package com.hanif.smartstudy.ui.quiz

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hanif.smartstudy.data.model.QuestionItem
import com.hanif.smartstudy.ui.shared.ReportDialog
import com.hanif.smartstudy.util.TtsManager
import androidx.compose.ui.text.style.TextAlign
import kotlinx.coroutines.launch
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import kotlin.math.roundToInt

// ── QBank "পদবী → প্রতিষ্ঠান → প্রশ্নপত্র" (৩য় লেয়ার) স্ক্রিন — এক্সাম-পেপার স্টাইল।
// ব্যবহারকারীর দেওয়া HTML মকআপ অনুযায়ী তৈরি: সাদা পেপার ব্যাকগ্রাউন্ড, গাঢ়
// হেডার (প্রতিষ্ঠান + পদবী নাম), সাবজেক্ট ট্যাব (টপিক দেখানো হয় না — শুধু সাবজেক্ট),
// প্রতিটা প্রশ্ন সরাসরি উত্তর-সহ (এটা একটা রেফারেন্স/আনসার-কী রিভিউ স্ক্রিন, লাইভ
// কুইজ-খেলা স্ক্রিন না — তাই MCQ অপশন বাটন না দেখিয়ে সরাসরি সঠিক উত্তর দেখানো হয়)।
// একই groupId-এর multi-part প্রশ্ন (ক/খ/গ/ঘ/ঙ) একটা কার্ডে একসাথে দেখানো হয়। ──

private val PaperBg      = Color(0xFFFAF7F0)        // লিখিত প্রশ্নের স্ক্রিন — উষ্ণ অফ-হোয়াইট (আগের খাঁটি সাদা নয়)
private val HeaderTop    = Color(0xFF0891B2)   // অ্যাপের QBank থিম-রঙ (SubjectListScreen-এর গ্র্যাডিয়েন্টের সাথে ম্যাচ)
private val HeaderBottom = Color(0xFF0E7490)
private val HeaderBg     = HeaderTop           // solid fallback যেখানে gradient দরকার নেই
private val HeaderCream  = Color(0xFFF7F3E9)
private val HeaderSub    = Color(0xFFCFEBF0)
private val GoldAccent   = Color(0xFFC9A24B)
private val TabInactiveBg= Color(0xFFF1F5F9)
private val TabBorder    = Color(0xFFE2E8F0)
private val TextMain     = Color(0xFF221F1A)
private val TextMuted    = Color(0xFF6B6552)
private val AnswerBg     = Color(0xFFEAF1E4)
private val AnswerText   = Color(0xFF2C4728)
private val DashedLine   = Color(0xFFE2E8F0)

// ── PAPER COMPOSER রেন্ডারিং হেল্পার ──
// এডমিন এন্ট্রির সময়ই ঠিক করে কোন অংশ বোল্ড/আন্ডারলাইন/ইটালিক হবে — মার্কআপ:
//   **শব্দ** → বোল্ড · __শব্দ__ → বোল্ড+আন্ডারলাইন (এডমিনের জোর-চিহ্ন, যেমন কারক
//   নির্ণয়ে নির্দিষ্ট শব্দ) · *শব্দ* → ইটালিক
// কোনো রঙিন/হলুদ হাইলাইট নয় — ছাপা কাগজের মতো কালো কালিতেই জোর দেখানো হয়।
private val HIGHLIGHT_REGEX = Regex("__(.+?)__")
private val ADMIN_BOLD_REGEX = Regex("\\*\\*(.+?)\\*\\*")
private val ADMIN_ITALIC_REGEX = Regex("\\*(.+?)\\*")
private fun buildHighlightedText(rawIn: String): AnnotatedString = buildAnnotatedString {
    val raw = rawIn.replace("<b>", "**").replace("</b>", "**")
        .replace("<u>", "__").replace("</u>", "__")
        .replace("<i>", "*").replace("</i>", "*")
    var i = 0
    while (i < raw.length) {
        val bold = ADMIN_BOLD_REGEX.find(raw, i)
        val under = HIGHLIGHT_REGEX.find(raw, i)
        val italic = ADMIN_ITALIC_REGEX.find(raw, i)
        val next = listOfNotNull(
            bold?.let { it to SpanStyle(fontWeight = FontWeight.Bold) },
            under?.let { it to SpanStyle(fontWeight = FontWeight.Bold, textDecoration = TextDecoration.Underline) },
            italic?.let { it to SpanStyle(fontStyle = androidx.compose.ui.text.font.FontStyle.Italic) }
        ).minByOrNull { it.first.range.first }
        if (next == null) {
            append(raw.substring(i))
            break
        }
        val (m, style) = next
        append(raw.substring(i, m.range.first))
        withStyle(style) { append(m.groupValues[1]) }
        i = m.range.last + 1
    }
}

// "fillblank" ফরম্যাটে (ইংরেজি) — Admin App-এর PaperComposer-এ 🖍 "Blank মার্ক করো" বাটনে
// যে শব্দটা সিলেক্ট করা হয় সেটাই __word__ মার্কআপ হয়ে question-এর ভিতরে থেকে যায় (মুছে
// যায় না — দেখো uploaderUtils.js buildSheetRow-এর কমেন্ট), আর সেই একই টেক্সট আলাদাভাবে
// answer/correct কলামেও (extract করে) সেভ হয়। তাই এখানে রেন্ডার করার সময় প্রশ্নের ভিতরের
// __..__ মার্ক করা অংশটাই সরিয়ে সেই জায়গায় answer টা বোল্ড+আন্ডারলাইন করে বসানো হয়।
// 🐛 ফিক্স: আগে এখানে শুধু "____"/"...."/"……" style literal blank placeholder খোঁজা হতো
// (BLANK_REGEX) — কিন্তু Admin App আসলে __word__ মার্কআপ পাঠায়, যেটাতেও প্রথম "__" নিজেই
// BLANK_REGEX-এর "২+ underscore" শর্তে ম্যাচ করে যেত। ফলে answer টা বসতো ঠিকই, কিন্তু তার
// পরে বাকি "word__ ..." অংশ (মার্ক করা শব্দ + বন্ধনী "__") অপরিবর্তিত/অতিরিক্ত টেক্সট হিসেবে
// থেকে যেত — একই উত্তর বাক্যে দুইবার দেখাতো। এখন আগে __..__ মার্ক খোঁজা হয় (নতুন Admin App
// convention), সেটা না পেলে পুরনো literal blank placeholder-এ (আগে ম্যানুয়ালি টাইপ করা কোনো
// প্রশ্নে থাকলে) fallback করে — দুই ধরনের প্রশ্নই সঠিকভাবে রেন্ডার হবে।
private val BLANK_REGEX = Regex("_{2,}|\\.{4,}|…{2,}")
private fun buildFillBlankText(question: String, answer: String): AnnotatedString? {
    val markMatch = HIGHLIGHT_REGEX.find(question)
    val blankRange = markMatch?.range ?: BLANK_REGEX.find(question)?.range ?: return null
    return buildAnnotatedString {
        append(question.substring(0, blankRange.first))
        withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = AnswerText, textDecoration = TextDecoration.Underline)) {
            append(answer)
        }
        append(question.substring(blankRange.last + 1))
    }
}

// শুধু-প্রশ্ন মোডে fill-in-the-blanks: মার্ক করা উত্তর-শব্দটা দেখানো যাবে না —
// মূল প্রশ্নপত্রের মতো শুধু ফাঁকা দাগ থাকবে (__word__ বা _word_ → ____)
private val SINGLE_UNDERSCORE_MARK_REGEX = Regex("_(.+?)_")
private fun paperQuestionOnlyText(q: QuestionItem, layoutKind: String? = null): String {
    if (q.formatStyle != "fillblank" && layoutKind != "fill") return q.question
    return q.question
        .replace(HIGHLIGHT_REGEX, "____")
        .replace(SINGLE_UNDERSCORE_MARK_REGEX, "____")
}

private val ExplainPanel = Color(0xFFF1F5F9)
/** লিখিত মডেল টেস্টে উত্তর/ব্যাখ্যা প্রথমে লুকানো থাকে (QBankExamPaperScreen-এর hideAnswers) */
private val LocalPaperHideAnswers = androidx.compose.runtime.compositionLocalOf { false }

/** "শুধু প্রশ্ন" মোড (ইউজারের টগল) — ছাপা প্রশ্নপত্রের মতো: উত্তরের ফাঁকা দাগ/ড্যাশও দেখায় না।
 *  (লিখিত মডেল টেস্টের লুকানো-উত্তর মোডে এটা false — সেখানে "＿＿＿" ফাঁকা আগের মতোই থাকে) */
private val LocalPaperQuestionsOnly = androidx.compose.runtime.compositionLocalOf { false }
private val TechPanel    = Color(0xFFEAF1E4)

// ── FIX ("সাবজেক্ট ঠিকমতো Define না থাকা" সমস্যা): written প্রশ্নে subject_id
// এখনো ৯টা QBank সাবজেক্টের (English Grammar, English Literature, আন্তর্জাতিক,
// কম্পিউটার, গণিত, বাংলা ব্যাকরণ, বাংলা সাহিত্য, বাংলাদেশ বিষয়াবলী, সাধারণ বিজ্ঞান)
// যেকোনো একটা ধরে আসে (Sheet-এ ওগুলোই আছে) — কিন্তু written অংশে ঠিক ৪টা সাবজেক্টে
// (বাংলা/ইংরেজি/গণিত/সাধারণ জ্ঞান) কনসোলিডেট করে দেখানো দরকার। Sheet-এর subject_id
// সরাসরি বদলানো (হাজারো রো এডিট) ঝুঁকিপূর্ণ ও কষ্টসাধ্য — তাই এখানে subjectId-ভিত্তিক
// একটা কনসোলিডেশন ম্যাপ রাখা হলো, ডেটা অপরিবর্তিত থেকেও ঠিক ৪টা ট্যাবে ভাগ হয়ে যাবে।
// যেই subjectId এই ম্যাপে নেই (বা ফাঁকা) সেটাই আসল ডেটা-গ্যাপ — "অন্যান্য"-তে থেকে যাবে,
// ওগুলোর subject_id Sheet-এ বসানো দরকার। ──
internal val WRITTEN_SUBJECT_BUCKET = mapOf(
    "QB01" to "ইংরেজি",       // English Grammar
    "QB02" to "ইংরেজি",       // English Literature
    "QB03" to "সাধারণ জ্ঞান", // আন্তর্জাতিক
    "QB04" to "সাধারণ জ্ঞান", // কম্পিউটার
    "QB05" to "গণিত",         // গণিত
    "QB06" to "বাংলা",        // বাংলা ব্যাকরণ
    "QB07" to "বাংলা",        // বাংলা সাহিত্য
    "QB08" to "সাধারণ জ্ঞান", // বাংলাদেশ বিষয়াবলী
    "QB09" to "সাধারণ জ্ঞান", // সাধারণ বিজ্ঞান
    // 🐛 ফিক্স ("বাংলা/English Others-এ দেখানো" বাগ): এই ম্যাপটা তৈরি হয়েছিল
    // PaperComposer ফিচার আসার আগে — QB10 থেকে যা কিছু নতুন Subject হিসেবে
    // resolveOrCreateReference দিয়ে তৈরি হয়েছে (একীভূত "বাংলা"/"English" বাকেট,
    // পুরনো typo-ডুপ্লিকেট এন্ট্রি সহ) কোনোটাই এই ম্যাপে ছিল না — তাই সবই
    // "অন্যান্য"-তে পড়ে যাচ্ছিল। Study_Database_-_Subjects শিট দেখে (QB10-QB23)
    // সবগুলো যোগ করা হলো — নতুন Subject তৈরি হলে ভবিষ্যতেও এখানে যোগ করা লাগবে। ──
    "QB10" to "গণিত",         // পাটিগণিত
    "QB11" to "গণিত",         // বীজগণিত
    "QB12" to "সাধারণ জ্ঞান", // আন্তর্জাতিক বিষয়াবলী
    "QB13" to "সাধারণ জ্ঞান", // সাধারন জ্ঞান
    "QB14" to "বাংলা",        // বাংলা ব্যাকররণ (টাইপো-ডুপ্লিকেট)
    "QB15" to "ইংরেজি",       // English Grammmar (টাইপো-ডুপ্লিকেট)
    "QB16" to "সাধারণ জ্ঞান", // বাংলাদেশ বিষয়াবলী (ডুপ্লিকেট)
    "QB17" to "বাংলা",        // বাংলা ব্যকরণ (টাইপো-ডুপ্লিকেট)
    "QB18" to "বাংলা",        // বাংলা (PaperComposer — একীভূত)
    "QB19" to "ইংরেজি",       // English (PaperComposer — একীভূত)
    "QB20" to "বাংলা",        // বাংলা (ডুপ্লিকেট — refData রেসের জন্য তৈরি হয়েছিল)
    "QB21" to "ইংরেজি",       // English (ডুপ্লিকেট)
    "QB22" to "বাংলা",        // বাংলা (ডুপ্লিকেট)
    "QB23" to "ইংরেজি",       // English (ডুপ্লিকেট)
    // 🆕 Unified Subject ID (S01, S02 ...) — Quiz/QBank/Study এখন একই subject তালিকা শেয়ার করে।
    // উপরের পুরনো QBxx id-গুলো legacy ডেটার জন্য রাখা হলো; নতুন id-র বাকেট CDN ডেটা দেখে
    // ঠিক করা (পুরনো QBxx → নতুন Sxx মাইগ্রেশনের সাথে হুবহু আগের বাকেটই বজায় রাখা হয়েছে)।
    // নতুন Subject তৈরি হলে এখানে যোগ না করলে সেটা "অন্যান্য"-তে যাবে।
    "S01" to "বাংলা",         // বাংলা সাহিত্য
    "S02" to "বাংলা",         // বাংলা ব্যাকরণ (আগের QB06/QB14/QB17)
    "S03" to "ইংরেজি",        // English Grammar (আগের QB01/QB15)
    "S04" to "গণিত",          // পাটিগণিত
    "S05" to "গণিত",          // জ্যামিতি
    "S06" to "সাধারণ জ্ঞান",  // আন্তর্জাতিক বিষয়াবলি (আগের QB03/QB12)
    "S07" to "সাধারণ জ্ঞান",  // বাংলাদেশ বিষয়াবলি (আগের QB08/QB16)
    "S08" to "সাধারণ জ্ঞান",  // কম্পিউটার (আগের QB04)
    "S12" to "ইংরেজি",        // English Literature (আগের QB02)
    "S14" to "সাধারণ জ্ঞান",  // সাধারণ জ্ঞান (আগের QB13)
    "S15" to "ইংরেজি",        // English for Today
    "S16" to "বাংলা",         // BCS — আগের QB14 যে বাকেটে ছিল (বাংলা) সেটাই বজায় রাখা হলো
    "S18" to "গণিত",          // বীজগণিত (আগের QB11)
    "S20" to "গণিত",          // গণিত (আগের QB05)
    "S21" to "সাধারণ জ্ঞান"   // সাধারণ বিজ্ঞান (আগের QB09)
)
private val WRITTEN_SUBJECT_ORDER = listOf("বাংলা", "ইংরেজি", "গণিত", "সাধারণ জ্ঞান")

// ── top-level করা হলো (আগে QBankExamPaperScreen()-এর ভিতরে local fun ছিল) — এখন
// ExamSerialCard/ExamQAItem থেকেও সরাসরি কল করা যায়, selectedSubject থ্রেড করে
// পাঠাতে হয় না (q.subjectId থেকেই সবসময় নির্ভুলভাবে বের করা যায়) ──
private fun subjectLabelOf(q: QuestionItem): String =
    WRITTEN_SUBJECT_BUCKET[q.subjectId] ?: "অন্যান্য"


/**
 * লিখিত পেপার স্ক্রিন। hideAnswers = true (লিখিত মডেল টেস্ট) হলে উত্তর/ব্যাখ্যা/কৌশল প্রথমে লুকানো থাকে;
 * নিচে ডানের ভাসমান বাটনে ট্যাপ করলে দেখা/লুকানো যায়। ডিফল্ট false — বাকি সব জায়গায় আগের আচরণ।
 */
@Composable
fun QBankExamPaperScreen(
    institutionName : String,
    postName        : String,
    showInstitution : Boolean = true,
    questions       : List<QuestionItem>,
    isAdmin         : Boolean = false,
    onBack          : () -> Unit,
    onBookmark      : (String) -> Unit,
    onReport        : (globalIndex: Int, issue: String) -> Unit,
    hideAnswers     : Boolean = false,
    onPaperTest     : (() -> Unit)? = null,
    paperTestLoading: Boolean = false,
    paperTestError  : String? = null,
    paperTestProgress: String? = null
) {
    var hidden by remember(hideAnswers) { mutableStateOf(hideAnswers) }
    // ── সাধারণ QBank পেপারে: ইউজারের "শুধু প্রশ্ন | উত্তরসহ" টগল (স্থায়ী পছন্দ) ──
    //    লিখিত মডেল টেস্টে (hideAnswers = true) আগের ভাসমান "উত্তর দেখান" বাটনই থাকে।
    val modeCtx = androidx.compose.ui.platform.LocalContext.current
    androidx.compose.runtime.LaunchedEffect(Unit) { com.hanif.smartstudy.util.QBankPaperViewStore.init(modeCtx) }
    val showAnswers = com.hanif.smartstudy.util.QBankPaperViewStore.showAnswers
    val questionsOnly = false
    val effectiveHide = if (hideAnswers) hidden else false
    androidx.compose.runtime.CompositionLocalProvider(
        LocalPaperHideAnswers provides effectiveHide,
        LocalPaperQuestionsOnly provides questionsOnly
    ) {
        Box(Modifier.fillMaxSize()) {
            QBankExamPaperScreenImpl(
                institutionName = institutionName, postName = postName, showInstitution = showInstitution,
                onPaperTest = onPaperTest, paperTestLoading = paperTestLoading, paperTestError = paperTestError,
                paperTestProgress = paperTestProgress,
                questions = questions, isAdmin = isAdmin, onBack = onBack, onBookmark = onBookmark, onReport = onReport,
                showAnswerModeToggle = false
            )
            if (hideAnswers) {
                Text(
                    text = if (hidden) "👁 উত্তর দেখান" else "🙈 উত্তর লুকান",
                    fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = Color.White,
                    modifier = Modifier
                        .align(Alignment.BottomEnd).padding(16.dp)
                        .clip(RoundedCornerShape(24.dp)).background(Color(0xFF0E7490))
                        .clickable { hidden = !hidden }
                        .padding(horizontal = 18.dp, vertical = 12.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QBankExamPaperScreenImpl(
    institutionName : String,
    postName        : String,
    showInstitution : Boolean = true,   // false হলে (বিসিএস/প্রাথমিক/নিবন্ধন/ব্যাংক) শুধু পদবী
    questions       : List<QuestionItem>,
    isAdmin         : Boolean = false,
    onBack          : () -> Unit,
    onBookmark      : (String) -> Unit,
    onReport        : (globalIndex: Int, issue: String) -> Unit,
    showAnswerModeToggle : Boolean = false,   // true হলে হেডারের নিচে "শুধু প্রশ্ন | উত্তরসহ" বার
    onPaperTest     : (() -> Unit)? = null,
    paperTestLoading: Boolean = false,
    paperTestError  : String? = null,
    paperTestProgress: String? = null
) {
    // ── FIX: এখন subjectId-কে সরাসরি (Room reference-নাম না) ৪-বাকেট কনসোলিডেশন
    // ম্যাপ দিয়ে রেজল্ভ করা হয় — written অংশে সবসময় ঠিক ৪টা সাবজেক্ট-ট্যাবই দেখাবে
    // (top-level subjectLabelOf() ব্যবহার হচ্ছে, দেখো ফাইলের ওপরে) ──
    fun subjectLabel(q: QuestionItem): String = subjectLabelOf(q)

    // ── শিট-ভিউ (ছাপা সল্যুশন-শিটের মতো একটানা পেপার) | কার্ড-ভিউ (আগের ট্যাব + কার্ড) — হেডারের 📄|🗂 টগলে বদলায় ──
    val viewCtx = androidx.compose.ui.platform.LocalContext.current
    androidx.compose.runtime.LaunchedEffect(Unit) { com.hanif.smartstudy.util.QBankPaperViewStore.init(viewCtx) }
    val sheet = true

    // ── সাবজেক্ট ট্যাবের ক্রম — সবসময় বাংলা→ইংরেজি→গণিত→সাধারণ জ্ঞান (যেগুলোর
    // প্রশ্ন আছে শুধু সেগুলোই দেখাবে), "অন্যান্য" থাকলে সবার শেষে (ডেটা-গ্যাপ নির্দেশক) ──
    val subjectOrder = remember(questions) {
        val present = questions.map { subjectLabel(it) }.toSet()
        WRITTEN_SUBJECT_ORDER.filter { it in present } +
            (if ("অন্যান্য" in present) listOf("অন্যান্য") else emptyList())
    }
    var selectedSubject by remember(subjectOrder) { mutableStateOf(subjectOrder.firstOrNull().orEmpty()) }

    val subjectQuestions = remember(questions, selectedSubject) {
        questions.filter { subjectLabel(it) == selectedSubject }
    }

    // ── এই সাবজেক্টের প্রশ্নগুলোকে groupId অনুযায়ী "সিরিয়াল" (একটা করে কার্ড) এ ভাগ করা —
    // একই groupId হলে সবগুলো sub-part একটা কার্ডে, না হলে প্রতিটা নিজের একটা কার্ড ──
    data class Serial(val key: String, val items: List<QuestionItem>)
    // ── FIX (লিখিত প্রশ্ন কম/ডুপ্লিকেট দেখানোর বাগ): আগের লুপ `i += mates.size` ধরে নিত একই গ্রুপের
    // প্রশ্নগুলো লিস্টে পাশাপাশি আছে। কিন্তু ViewModel মাস্টার্ড/স্টাডি-ডান প্রশ্ন শেষে সরিয়ে দেয়, তাই
    // গ্রুপের সদস্য ছড়িয়ে গেলে কিছু প্রশ্ন বাদ পড়ত আর কিছু গ্রুপ দু'বার দেখাত। এখন প্রতিটা গ্রুপ
    // ঠিক একবার (প্রথম সদস্য যেখানে আছে সেই জায়গায়) বসে, আর কোনো প্রশ্নই বাদ পড়ে না। ──
    val serials = remember(subjectQuestions) {
        val groups = subjectQuestions.filter { it.isGrouped() }.groupBy { it.groupId }
        val seen = HashSet<String>()
        val out = mutableListOf<Serial>()
        for (q in subjectQuestions) {
            if (q.isGrouped()) {
                if (seen.add(q.groupId)) {
                    out.add(Serial(q.groupId, (groups[q.groupId] ?: listOf(q)).sortedBy { it.subIndex }))
                }
            } else {
                out.add(Serial(q.id, listOf(q)))
            }
        }
        out
    }

    var reportTarget by remember { mutableStateOf<QuestionItem?>(null) }
    var sortReversed by remember { mutableStateOf(false) }
    // ── "মূল প্রশ্নপত্র" — হেডারে বাটন, চাপলে হেডারের নিচে ছবি খোলে ──
    var paperExpanded by remember { mutableStateOf(false) }
    val paperImages = remember(questions) { questions.flatMap { it.questionPaperImageList() }.distinct() }
    val shownSerials = remember(serials, sortReversed) { if (sortReversed) serials.reversed() else serials }
    // ── পেপারের সাল — হেডারে আলাদা চিপে দেখাবে (PaperBanner-এর মতো প্রশ্ন থেকেই নেওয়া) ──
    val paperYear = remember(questions) { questions.firstOrNull { it.year.isNotBlank() }?.year.orEmpty() }

    Column(Modifier.fillMaxSize().background(PaperBg)) {
        // ── হেডার: পদবী (মূল শিরোনাম) + প্রতিষ্ঠান (pill) + সাল (চিপ) + মোট প্রশ্ন —
        // অ্যাপের QBank থিম-গ্র্যাডিয়েন্ট (#0891B2 → #0E7490), নিচে পাতলা সোনালি লাইন।
        // লিস্ট ও শিট — দুই ভিউতেই একই হেডার। ──
        Column(
            Modifier.fillMaxWidth()
                .background(Brush.verticalGradient(listOf(HeaderTop, HeaderBottom)))
                .padding(start = 4.dp, end = 18.dp, top = 4.dp, bottom = 8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.Filled.ArrowBack, contentDescription = "ব্যাক", tint = HeaderCream)
                }
                // ── ওপরে পদবী (মূল শিরোনাম); পদবী না থাকলে প্রতিষ্ঠানই শিরোনাম ──
                Column(Modifier.weight(1f)) {
                    Text(
                        text = postName.ifBlank { institutionName },
                        color = HeaderCream, fontSize = 19.sp, fontWeight = FontWeight.Bold
                    )
                    // ── তার নিচে সুন্দর করে প্রতিষ্ঠান (pill) ──
                    if (postName.isNotBlank() && institutionName.isNotBlank()) {
                        Spacer(Modifier.height(5.dp))
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(50))
                                .background(Color.White.copy(alpha = 0.16f))
                                .border(1.dp, Color(0xFFFFE9A8).copy(alpha = 0.55f), RoundedCornerShape(50))
                                .padding(horizontal = 10.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = "🏛 $institutionName",
                                color = Color(0xFFFFE9A8), fontSize = 12.sp, fontWeight = FontWeight.Medium
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(text = "প্রশ্নব্যাংক · ${questions.size} প্রশ্ন", color = HeaderSub, fontSize = 12.sp)
                        if (paperYear.isNotBlank()) {
                            Spacer(Modifier.width(8.dp))
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(Color.White.copy(alpha = 0.16f))
                                    .border(1.dp, Color(0xFFFFE9A8).copy(alpha = 0.55f), RoundedCornerShape(50))
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = paperYear,
                                    color = Color(0xFFFFE9A8), fontSize = 11.sp, fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }
                // ── পত্রের টেস্ট বাটন: হেডারের কোণায় (আগে নিচে ভাসমান ছিল) ──
                if (onPaperTest != null) {
                    Button(
                        onClick = onPaperTest,
                        enabled = !paperTestLoading,
                        shape = RoundedCornerShape(50.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 5.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White.copy(alpha = 0.20f),
                            disabledContainerColor = Color.White.copy(alpha = 0.10f),
                            contentColor = Color.White,
                            disabledContentColor = Color.White.copy(alpha = 0.6f)
                        )
                    ) {
                        Text(
                            if (paperTestLoading) (paperTestProgress ?: "প্রশ্ন তৈরি হচ্ছে...") else "▶ টেস্ট দিন",
                            fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color.White
                        )
                    }
                }
            }
            if (!paperTestError.isNullOrBlank()) {
                Text(paperTestError, color = Color(0xFFFFCDD2), fontSize = 12.sp,
                    modifier = Modifier.padding(start = 16.dp, top = 4.dp))
            }
            Divider(color = GoldAccent, thickness = 1.dp, modifier = Modifier.padding(top = 8.dp))
        }

        // ── 📝 শুধু প্রশ্ন (ছাপা প্রশ্নপত্রের মতো)  |  ✅ উত্তরসহ (সল্যুশন-শিটের মতো) — দুই ভিউ, ইউজার বদলাতে পারে ──
        if (showAnswerModeToggle) {
            val answersOn = com.hanif.smartstudy.util.QBankPaperViewStore.showAnswers
            Row(
                Modifier.fillMaxWidth().background(TabInactiveBg).padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(false to "📝 শুধু প্রশ্ন", true to "✅ উত্তরসহ").forEach { (withAns, label) ->
                    val on = answersOn == withAns
                    Box(
                        Modifier.weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (on) HeaderBg else Color.White)
                            .border(1.dp, if (on) HeaderBg else HeaderBg.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                            .clickable { com.hanif.smartstudy.util.QBankPaperViewStore.setShowAnswers(viewCtx, withAns) }
                            .padding(vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(label, fontSize = 12.5.sp, fontWeight = FontWeight.Bold,
                            color = if (on) HeaderCream else HeaderBg)
                    }
                }
            }
        }

        if (sheet) {
            PaperSheetView(
                questions       = questions,
                institutionName = institutionName,
                postName        = postName,
                showInstitution = showInstitution,
                onBookmark      = onBookmark,
                onSpeak         = { text, key -> TtsManager.speak(text, key) },
                onReportTap     = { q -> reportTarget = q },
                modifier        = Modifier.weight(1f)
            )
        } else {
        // ── সাবজেক্ট ট্যাব — টপিক এখানে দেখানো হয় না, শুধু সাবজেক্ট ──
        Row(
            Modifier
                .fillMaxWidth()
                .background(TabInactiveBg)
                .border(BorderStroke2(2.dp, HeaderBg))
                .horizontalScroll(rememberScrollState())
        ) {
            subjectOrder.forEach { subj ->
                val selected = subj == selectedSubject
                Box(
                    Modifier
                        .background(if (selected) HeaderBg else Color.Transparent)
                        .border(androidx.compose.foundation.BorderStroke(0.5.dp, TabBorder))
                        .clickable { selectedSubject = subj }
                        .padding(horizontal = 16.dp, vertical = 9.dp)
                ) {
                    Text(
                        text = subj,
                        color = if (selected) HeaderCream else TextMuted,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // ── সাবজেক্ট সেকশন টাইটেল ──
        Row(
            Modifier.fillMaxWidth()
                .background(PaperBg)
                .border(androidx.compose.foundation.BorderStroke(0.dp, Color.Transparent))
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "$selectedSubject (${subjectQuestions.size})",
                color = Color(0xFF8A6D1D),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )
        }
        Divider(color = GoldAccent, thickness = 1.dp)

        LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
            // ── ছাপা পেপারের শীর্ষ ব্যানার (হলুদ/কমলা/নেভি) ──
            item {
                val bannerTop = if (showInstitution && institutionName.isNotBlank() && postName.isNotBlank()) institutionName
                                else postName.ifBlank { institutionName }
                val bannerMid = if (showInstitution && institutionName.isNotBlank() && postName.isNotBlank()) postName else ""
                PaperBanner(
                    top = bannerTop, mid = bannerMid, count = serials.size,
                    year = subjectQuestions.firstOrNull { it.year.isNotBlank() }?.year.orEmpty()
                )
            }
            itemsIndexed(shownSerials, key = { _, s -> s.key }) { idx, serial ->
                ExamSerialCard(
                    serialNo     = if (sortReversed) serials.size - idx else idx + 1,
                    serial       = serial.items,
                    isAdmin      = isAdmin,
                    onBookmark   = onBookmark,
                    onSpeak      = { text, key -> TtsManager.speak(text, key) },
                    onReportTap  = { q -> reportTarget = q }
                )
                Divider(color = DashedLine, thickness = 1.dp)
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
        }  // else (কার্ড-ভিউ)
    }

    reportTarget?.let { q ->
        val globalIdx = questions.indexOfFirst { it.id == q.id }
        ReportDialog(
            questionId   = q.id,
            questionText = q.question,
            onReport     = { issue -> if (globalIdx >= 0) onReport(globalIdx, issue); reportTarget = null },
            onDismiss    = { reportTarget = null }
        )
    }
}

/** একটা "সিরিয়াল" — হয় একটা একক প্রশ্ন, অথবা একই groupId-এর একগুচ্ছ sub-part (ক/খ/গ...)
 *  ছাপা পেপারের মতো: "০১।" ক্রমিক + শিরোনাম, তারপর শিরোনামের টেমপ্লেট অনুযায়ী লেআউট (PaperLayouts.kt) */
@Composable
private fun ExamSerialCard(
    serialNo    : Int,
    serial      : List<QuestionItem>,
    isAdmin     : Boolean = false,
    onBookmark  : (String) -> Unit,
    onSpeak     : (String, String) -> Unit,
    onReportTap : (QuestionItem) -> Unit
) {
    val hide = LocalPaperHideAnswers.current
    val qOnly = LocalPaperQuestionsOnly.current
    val first = serial.first()
    val heading = first.groupHeading
    val hasHeading = serial.size > 1 || heading.isNotBlank()
    val isEnglish = subjectLabelOf(first) == "ইংরেজি"
    val isMath = subjectLabelOf(first) == "গণিত"
    val labels = if (isEnglish) EN_SUB_LABELS else listOf("ক", "খ", "গ", "ঘ", "ঙ", "চ", "ছ", "জ", "ঝ", "ঞ")
    // ── অনুচ্ছেদ/প্যারাগ্রাফে সাব-নম্বর (ক, খ, গ) দেখানো হয় না ──
    val isParagraph = paperNormHeading(heading).contains("paragraph") || heading.contains("অনুচ্ছেদ")
    val layout = remember(heading, first.formatStyle, first.id) {
        resolvePaperLayout(heading, first.formatStyle, first.optionA.isNotBlank(), isEnglish)
    }
    // ── নম্বর-কলাম সব জায়গায় এক প্রস্থ (36.dp) — প্রশ্নের লেখা এক লাইনে শুরু হয়;
    // সেপারেটর সব জায়গায় "।"; ইংরেজিতে ল্যাটিন নম্বর ──
    val serialText = (if (isEnglish) paperEn(serialNo) else paperBn(serialNo)) + "।"

    if (isAdmin && serial.size > 1) {
        Text(
            "▸ DIAG groupId=${first.groupId} groupHeading=" +
                (heading.ifBlank { "<EMPTY>" }) +
                " formatStyle=${first.formatStyle.ifBlank { "<none>" }} layout=${layout.kind}",
            fontSize = 8.sp, color = Color(0xFFB00020),
            modifier = Modifier.padding(horizontal = 16.dp)
        )
    }

    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
        if (!hasHeading) {
            // ── একক প্রশ্ন: "০১।  প্রশ্ন … উত্তর"
            Row(Modifier.fillMaxWidth()) {
                Text(
                    text = serialText, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = TextMain,
                    modifier = Modifier.width(36.dp)
                )
                Column(Modifier.weight(1f)) {
                    ExamQAItem(
                        prefixLabel = null, q = first, inlineSolution = isMath, isAdmin = isAdmin,
                        onBookmark = onBookmark, onSpeak = onSpeak, onReportTap = onReportTap
                    )
                }
            }
            return@Column
        }

        // ── শিরোনাম লাইন: "০১।  সন্ধি বিচ্ছেদ করুন:"
        val title = paperHeadingBase(heading)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Text(
                text = serialText, fontSize = 14.5.sp, fontWeight = FontWeight.ExtraBold, color = TextMain,
                modifier = Modifier.width(36.dp)
            )
            com.hanif.smartstudy.ui.shared.MathText(
                text = title, fontSize = 14.5.sp, fontWeight = FontWeight.ExtraBold, color = TextMain,
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(Modifier.height(8.dp))

        Column(Modifier.fillMaxWidth().padding(start = 4.dp)) {
            when (layout.kind) {

                // ── শব্দ-বাক্স + অনুচ্ছেদ + "Answer: (i) … (ii) …"
                "cloze" -> {
                    val parts = paperClozeParts(heading)
                    if (parts.words.isNotEmpty()) PaperWordBox(parts.words)
                    if (parts.passage.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        com.hanif.smartstudy.ui.shared.MathText(
                            text = parts.passage, fontSize = 13.8.sp, lineHeight = 22.sp, color = TextMain
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    val answerLine = "Answer: " + serial.joinToString("   ") { "${it.question.trim()} ${it.answer.trim()}" }
                    if (!hide) com.hanif.smartstudy.ui.shared.MathText(text = answerLine, fontSize = 13.sp, color = TextMain, fontWeight = FontWeight.Medium, lineHeight = 20.sp)
                }

                // ── দুই কলামের টেবিল (অশুদ্ধ | শুদ্ধ ইত্যাদি) — দুই পাশে জায়গা রেখে ──
                "tbl" -> {
                    val c0 = layout.cols.getOrNull(0) ?: ""
                    val c1 = layout.cols.getOrNull(1) ?: ""
                    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).border(androidx.compose.foundation.BorderStroke(1.dp, TextMain))) {
                        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).background(TabInactiveBg)) {
                            PaperCell(c0, bold = true, modifier = Modifier.weight(1f).fillMaxHeight())
                            PaperCell(c1, bold = true, modifier = Modifier.weight(1f).fillMaxHeight())
                        }
                        serial.forEach { sub ->
                            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                                PaperCell(sub.question, modifier = Modifier.weight(1f).fillMaxHeight())
                                PaperCell(if (hide) (if (qOnly) "" else "—") else sub.answer, color = AnswerText, modifier = Modifier.weight(1f).fillMaxHeight())
                            }
                        }
                    }
                }

                // ── "ক) বাম  =  ডান" (সন্ধি/এক কথায়/বাগধারা/সমাস…)
                "pair" -> {
                    serial.forEachIndexed { idx, sub ->
                        Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                                Text(
                                    text = (labels.getOrNull(idx) ?: "${idx + 1}") + ")",
                                    fontWeight = FontWeight.Bold, color = Color(0xFF8A6D1D),
                                    modifier = Modifier.width(36.dp)
                                )
                                if (layout.highlight) {
                                    Text(
                                        text = buildHighlightedText(sub.question),
                                        fontSize = 13.8.sp, lineHeight = 20.sp, color = TextMain,
                                        modifier = Modifier.weight(1f)
                                    )
                                } else {
                                    com.hanif.smartstudy.ui.shared.MathText(
                                        text = if (qOnly) paperQuestionOnlyText(sub, layout.kind) else sub.question,
                                        fontSize = 13.8.sp, lineHeight = 20.sp, color = TextMain,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                if (!qOnly) {
                                    Text(
                                        text = "  ${layout.sep}  ", fontSize = 13.8.sp, fontWeight = FontWeight.Bold, color = TextMain
                                    )
                                    com.hanif.smartstudy.ui.shared.MathText(
                                        text = if (hide) "＿＿＿" else sub.answer, fontSize = 13.5.sp, lineHeight = 20.sp,
                                        color = AnswerText, fontWeight = FontWeight.Medium,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                            val third = layout.thirdPre
                            if (third != null && sub.explanation.isNotBlank() && !hide) {
                                com.hanif.smartstudy.ui.shared.MathText(
                                    text = "$third${sub.explanation}${layout.thirdSuf}",
                                    fontSize = 12.sp, color = TextMuted, lineHeight = 18.sp,
                                    modifier = Modifier.padding(start = 36.dp, top = 1.dp)
                                )
                            }
                        }
                    }
                }

                // ── প্রশ্ন + "Ans:/উত্তর:" লাইন (stack), MCQ-লেআউট (Options + Answer), ফাঁকা-পূরণ, অথবা সাধারণ ক) খ) তালিকা
                else -> {
                    serial.forEachIndexed { idx, sub ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                            // ── অনুচ্ছেদ/প্যারাগ্রাফে সাব-নম্বর দেখানো হয় না ──
                            if (!isParagraph) {
                                Text(
                                    text = (labels.getOrNull(idx) ?: "${idx + 1}") + ")",
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF8A6D1D),
                                    modifier = Modifier.width(36.dp)
                                )
                            }
                            Column(Modifier.weight(1f)) {
                                ExamQAItem(
                                    prefixLabel = null, q = sub, compact = true, isAdmin = isAdmin,
                                    underlineAnswer = (layout.kind == "fill"),
                                    answerLabel = when {
                                        layout.kind == "mcq" -> "Answer: "
                                        layout.kind == "stack" && layout.pre.isNotBlank() -> layout.pre
                                        else -> null
                                    },
                                    optionsLine = if (layout.kind == "mcq") paperOptionsLine(sub) else null,
                                    inlineSolution = isMath,
                                    onBookmark = onBookmark, onSpeak = onSpeak, onReportTap = onReportTap
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** টেবিলের একটা ঘর (বর্ডারসহ) — সব লেখা মাঝখানে */
@Composable
private fun PaperCell(text: String, bold: Boolean = false, color: Color = TextMain, modifier: Modifier = Modifier) {
    Box(
        modifier
            .border(androidx.compose.foundation.BorderStroke(0.6.dp, TextMain))
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        com.hanif.smartstudy.ui.shared.MathText(
            text = text, fontSize = 13.sp, lineHeight = 19.sp, color = color,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium,
            textAlign = TextAlign.Center
        )
    }
}

/** cloze-এর শব্দ-বাক্স: প্রতি সারিতে ৩ ঘর, বর্ডারসহ (ছাপা পেপারের মতো) */
@Composable
private fun PaperWordBox(words: List<String>) {
    Column(Modifier.fillMaxWidth().border(androidx.compose.foundation.BorderStroke(1.dp, TextMain))) {
        words.chunked(3).forEach { rowWords ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                rowWords.forEach { w ->
                    Box(
                        Modifier.weight(1f).fillMaxHeight()
                            .border(androidx.compose.foundation.BorderStroke(0.6.dp, TextMain))
                            .padding(horizontal = 6.dp, vertical = 5.dp),
                        contentAlignment = Alignment.CenterStart
                    ) { Text(text = w, fontSize = 13.sp, color = TextMain) }
                }
                repeat(3 - rowWords.size) {
                    Box(Modifier.weight(1f).fillMaxHeight().border(androidx.compose.foundation.BorderStroke(0.6.dp, TextMain))) {}
                }
            }
        }
    }
}

/** ছাপা পেপারের শীর্ষ — শুধু প্রশ্নে প্রশ্নপত্রের মতো সাদামাটা, উত্তরসহে সল্যুশন-বইয়ের কালো ব্যান্ড */
@Composable
private fun PaperBanner(top: String, mid: String, count: Int, year: String) {
    val solutionStyle = !LocalPaperHideAnswers.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
        if (top.isNotBlank()) {
            if (solutionStyle) {
                Box(Modifier.fillMaxWidth().background(Color.Black).padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
                    Text(text = top, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White, textAlign = TextAlign.Center)
                }
            } else {
                Text(text = top, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = TextMain,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            }
        }
        if (mid.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = if (solutionStyle) "পদের নাম: $mid" else mid,
                fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = TextMain,
                textAlign = TextAlign.Center,
                textDecoration = if (solutionStyle) TextDecoration.Underline else null,
                modifier = Modifier.fillMaxWidth()
            )
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(text = "প্রশ্ন: ${paperBn(count, 1)}টি", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = TextMain)
            if (year.isNotBlank()) {
                Text(text = "সাল: $year", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = TextMain)
            }
        }
        Spacer(Modifier.height(6.dp))
        Divider(color = TextMain, thickness = 1.2.dp)
    }
}

@Composable
private fun ExamQAItem(
    prefixLabel : String?,
    q           : QuestionItem,
    compact     : Boolean = false,
    // ── পেপার-লেআউট (PaperLayouts.kt): null হলে আগের আচরণ ──
    answerLabel : String? = null,      // যেমন "Ans: ", "উত্তর: ", "Answer: "
    optionsLine : String? = null,      // "are/is/were/be" → "Options: …" লাইন
    inlineSolution : Boolean = false,  // গণিত: "সমাধান" বাক্স সরাসরি দেখানো (ছাপা পেপারের মতো)
    isAdmin     : Boolean = false,     // অ্যাডমিনের জন্য ✍ হাতে লেখার বাটন
    // ── শূন্যস্থান (fill) লেআউটে নিচের উত্তর-লাইন আন্ডারলাইন হবে ──
    underlineAnswer : Boolean = false,
    onBookmark  : (String) -> Unit,
    onSpeak     : (String, String) -> Unit,
    onReportTap : (QuestionItem) -> Unit
) {
    val hide = LocalPaperHideAnswers.current
    val showSolutionInline = inlineSolution && q.explanation.isNotBlank() && !LocalPaperHideAnswers.current
    var detailOpen by remember(q.id) { mutableStateOf(false) }
    var detailKind by remember(q.id) { mutableStateOf(if (showSolutionInline) "technique" else "explain") } // "explain" | "technique"
    var bookmarked by remember(q.id, q.isBookmarked) { mutableStateOf(q.isBookmarked) }

    Column {
        // ── PAPER COMPOSER: formatStyle অনুযায়ী প্রশ্ন-টেক্সট রেন্ডার আলাদা হয় ──
        val questionFontSize = if (compact) 13.8.sp else 14.5.sp
        val questionLineHeight = if (compact) 19.sp else 21.sp
        val inlineFillBlank = if (!hide && q.formatStyle == "fillblank" && q.answer.isNotBlank())
            buildFillBlankText(q.question, q.answer) else null

        val displayQuestion = if (LocalPaperQuestionsOnly.current) paperQuestionOnlyText(q) else q.question
        when {
            inlineFillBlank != null -> Text(text = inlineFillBlank, fontSize = questionFontSize, lineHeight = questionLineHeight, color = TextMain)
            q.formatStyle == "highlight" -> Text(text = buildHighlightedText(displayQuestion), fontSize = questionFontSize, lineHeight = questionLineHeight, color = TextMain)
            else -> com.hanif.smartstudy.ui.shared.MathText(text = displayQuestion, fontSize = questionFontSize, lineHeight = questionLineHeight, color = TextMain)
        }
        if (optionsLine != null) {
            Spacer(Modifier.height(3.dp))
            com.hanif.smartstudy.ui.shared.MathText(
                text = "Options: $optionsLine",
                fontSize = if (compact) 12.5.sp else 13.sp, color = TextMuted, lineHeight = 18.sp
            )
        }
        if (showSolutionInline) {
            Spacer(Modifier.height(5.dp))
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)).background(ExplainPanel)
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            ) {
                Text(text = "সমাধান", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = HeaderTop)
                Spacer(Modifier.height(2.dp))
                com.hanif.smartstudy.ui.shared.MathText(
                    text = q.explanation, fontSize = 13.sp, lineHeight = 20.sp, color = TextMain
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        // ── উত্তর — সরাসরি সঠিক উত্তরের টেক্সট (MCQ হলে answer ফিল্ডে টেক্সট থাকে,
        // Written হলেও answer ফিল্ডই মডেল-উত্তর ধরে নেওয়া হচ্ছে)।
        // ── FIX ("English এ Ans দরকার নাই"): "উত্তর:" প্রিফিক্স-লেবেল শুধু ইংরেজি
        // সাবজেক্ট ছাড়া বাকি সব জায়গায় (বাংলা/গণিত/সাধারণ জ্ঞান) দেখায় — ইংরেজিতে
        // (সাধারণত fill-in-the-blank টাইপ, answer এমনিতেই বাক্যের ফাঁকে বোঝা যায়)
        // শুধু উত্তরের টেক্সটটাই থাকে, কোনো লেবেল ছাড়া।
        // ── inlineFillBlank != null হলে উত্তর ইতিমধ্যে বাক্যের ভিতরেই দেখানো হয়ে গেছে,
        // তাই নিচে আবার আলাদা বক্সে দেখানো হয় না (ডুপ্লিকেট এড়াতে)। ──
        if (q.answer.isNotBlank() && inlineFillBlank == null && !hide) {
            val labelPrefix = answerLabel ?: (if (subjectLabelOf(q) == "ইংরেজি") "" else "উ. ")
            com.hanif.smartstudy.ui.shared.MathText(
                text = "$labelPrefix${q.answer}",
                fontSize = if (compact) 13.sp else 13.5.sp,
                color = TextMain,
                fontWeight = FontWeight.Medium,
                // ── শূন্যস্থানে নিচের উত্তর-লাইন আন্ডারলাইন ──
                textDecoration = if (underlineAnswer) TextDecoration.Underline else null
            )
        }

        Spacer(Modifier.height(6.dp))
        // ── ফুটার: বিস্তারিত টগল + আইকন রো ──
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (hide) Spacer(Modifier) else Box(
                Modifier
                    .clip(RoundedCornerShape(7.dp))
                    .background(if (detailOpen) HeaderBg else Color(0xFFFDF6E3))
                    .border(1.dp, if (detailOpen) HeaderBg else GoldAccent, RoundedCornerShape(7.dp))
                    .clickable { detailOpen = !detailOpen }
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = (if (detailOpen) "▴ " else "▾ ") + "বিস্তারিত",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (detailOpen) HeaderCream else Color(0xFF7A5F16)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                ExamIconButton(emoji = "🔊") { onSpeak(if (hide) q.question else (q.question + ". উত্তর: " + q.answer), q.id) }
                ExamIconButton(emoji = if (bookmarked) "★" else "☆", active = bookmarked) {
                    bookmarked = !bookmarked
                    onBookmark(q.id)
                }
                ExamIconButton(emoji = "⚑") { onReportTap(q) }
            }
        }

        if (detailOpen && !hide) {
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(0.dp)) {
                if (!showSolutionInline) DetailTab("ব্যাখ্যা", detailKind == "explain") { detailKind = "explain" }
                DetailTab("কৌশল", detailKind == "technique") { detailKind = "technique" }
            }
            Spacer(Modifier.height(4.dp))
            val panelText = if (detailKind == "explain") q.explanation else q.technique
            Box(
                Modifier
                    .fillMaxWidth()
                    .background(if (detailKind == "explain") ExplainPanel else TechPanel)
                    .border(
                        androidx.compose.foundation.BorderStroke(0.dp, Color.Transparent)
                    )
                    .padding(start = 10.dp, top = 8.dp, bottom = 8.dp, end = 10.dp)
            ) {
                if (panelText.isBlank()) {
                    Text(
                        text = "এখনো যোগ করা হয়নি।",
                        fontSize = 12.5.sp,
                        lineHeight = 20.sp,
                        color = TextMuted,
                        fontStyle = androidx.compose.ui.text.font.FontStyle.Italic
                    )
                } else {
                    com.hanif.smartstudy.ui.shared.MathText(text = panelText, fontSize = 12.5.sp, lineHeight = 20.sp, color = TextMain)
                }
            }
            // ✍ হাতে লেখা (টাচপেন) — ব্যাখ্যা/কৌশল ট্যাব অনুযায়ী
            com.hanif.smartstudy.ui.ink.InkSection(q.id, if (detailKind == "explain") "explanation" else "technique", isAdmin)
        }
    }
}

@Composable
private fun DetailTab(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .background(if (selected) HeaderBg else Color.White)
            .border(androidx.compose.foundation.BorderStroke(1.dp, DashedLine))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 4.dp)
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (selected) HeaderCream else TextMuted
        )
    }
}

@Composable
private fun ExamIconButton(emoji: String, active: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier
            .size(25.dp)
            .clip(CircleShape)
            .background(if (active) GoldAccent else Color.White)
            .border(1.dp, if (active) GoldAccent else DashedLine, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(text = emoji, fontSize = 12.sp)
    }
}

// ── ছোট হেল্পার: BorderStroke সহজে লেখার জন্য (import শর্টকাট) ──
private fun BorderStroke2(width: androidx.compose.ui.unit.Dp, color: Color) =
    androidx.compose.foundation.BorderStroke(width, color)


/* ══════════════════════════════════════════════════════════════════════════
   📄 শিট-ভিউ — ছাপা "লিখিত জব সল্যুশন"-এর টাইপ-করা পাতার মতো ঠাসা, পাতা-ভিত্তিক বিন্যাস
   • ছোট ফন্ট, কম ফাঁকা; স্ক্রিন চওড়া হলে দুই কলাম (একটা কলাম ভরলে পরেরটায়, দুটো ভরলে পরের পাতায়)
   • জুম: দুই আঙুলে পিঞ্চ, অথবা উপরের A− / A+ (জুম বেশি হলে নিজে এক কলামে চলে যায়); পছন্দ মনে থাকে
   • সাবজেক্ট-চিপে ট্যাপ করলে সেই বিষয়ের পাতায় যায়
   • প্রশ্নের ওপর চেপে ধরলে (লং-প্রেস) মেনু: শুনুন / বুকমার্ক / রিপোর্ট
   • কার্ড-ভিউর সব লেআউট-সিস্টেম আছে: tbl (টেবিল), pair, cloze, stack/mcq/fill/plain; গণিতে "সমাধান:"
   • প্রতিষ্ঠান/পদ/সংখ্যা উপরের অ্যাপ-হেডারে একবারই; উত্তর-লুকানো মোডে (মডেল টেস্ট) উত্তর দেখায় না
   ══════════════════════════════════════════════════════════════════════════ */
// ছাপা কাগজের কালি-সেট — প্রশ্নপত্র ও সল্যুশন-বই দুটোতেই কালো ছাপার মতো
private val SheetInk     = Color(0xFF1B1B1B)
private val SheetInkSoft = Color(0xFF4D4D4D)
private val SheetTblLine = Color(0xFF8F979E)
private val SheetTblHead = Color(0xFFF1F5F9)   // শিটের টেবিল-হেডার — হালকা ধূসর (হেডার বোঝা যায়)

private val SheetLetters = listOf("ক", "খ", "গ", "ঘ", "ঙ", "চ", "ছ", "জ", "ঝ", "ঞ", "ট", "ঠ", "ড", "ঢ", "ণ", "ত", "থ", "দ", "ধ", "ন")
private val SheetLettersEn = listOf("a", "b", "c", "d", "e", "f", "g", "h", "i", "j", "k", "l", "m", "n", "o", "p", "q", "r", "s", "t")
private fun sheetLabel(i: Int, english: Boolean = false): String =
    if (english) (SheetLettersEn.getOrNull(i) ?: paperEn(i + 1, 1))
    else (SheetLetters.getOrNull(i) ?: paperBn(i + 1, 1))

/** একটা এন্ট্রি = নম্বর-দেওয়া প্রশ্ন/গ্রুপ (items ≠ খালি), অথবা বিষয়ের শিরোনাম (headLabel ≠ null, items খালি) */
private class SheetEntry(val no: Int, val items: List<QuestionItem>, val subject: String, val headLabel: String?, val headCount: Int)

private fun buildSheetEntries(questions: List<QuestionItem>): List<SheetEntry> {
    val out = ArrayList<SheetEntry>()
    val present = questions.map { subjectLabelOf(it) }.toSet()
    val order = WRITTEN_SUBJECT_ORDER.filter { it in present } + (if ("অন্যান্য" in present) listOf("অন্যান্য") else emptyList())
    for (label in order) {
        var no = 0   // বইয়ের মতো প্রতি বিষয়ে নম্বর ১ থেকে নতুন করে
        val qs = questions.filter { subjectLabelOf(it) == label }
        out.add(SheetEntry(0, emptyList(), label, label, qs.size))          // বিষয়ের শিরোনাম
        val groups = qs.filter { it.isGrouped() }.groupBy { it.groupId }
        val seen = HashSet<String>()
        for (q in qs) {
            if (q.isGrouped()) {
                if (seen.add(q.groupId)) {
                    no++
                    out.add(SheetEntry(no, (groups[q.groupId] ?: listOf(q)).sortedBy { it.subIndex }, label, null, qs.size))
                }
            } else {
                no++
                out.add(SheetEntry(no, listOf(q), label, null, qs.size))
            }
        }
    }
    return out
}

@Composable
private fun SheetText(
    text: String,
    fontSize: androidx.compose.ui.unit.TextUnit,
    color: Color,
    modifier: Modifier = Modifier,
    fontWeight: FontWeight? = null,
    lineHeight: androidx.compose.ui.unit.TextUnit = androidx.compose.ui.unit.TextUnit.Unspecified,
    textAlign: TextAlign = TextAlign.Start,
    textDecoration: TextDecoration? = null
) = com.hanif.smartstudy.ui.shared.MathText(
    text = text.replace("<b>", "**").replace("</b>", "**").replace("<u>", "__").replace("</u>", "__").replace("<i>", "*").replace("</i>", "*"),
    modifier = modifier, fontSize = fontSize, fontWeight = fontWeight, color = color, lineHeight = lineHeight,
    textAlign = textAlign, textDecoration = textDecoration
)

/**
 * সাদা পাতার শীর্ষ — দুই ডকুমেন্টে দুই রকম:
 *  • শুধু প্রশ্ন (solutionStyle = false): ছাপা প্রশ্নপত্র — মাঝখানে প্রতিষ্ঠান, নিচে পদ,
 *    বামে "লিখিত পরীক্ষা" ডানে প্রশ্ন-সংখ্যা, তারপর মোটা রেখা।
 *  • উত্তরসহ (solutionStyle = true): জব-সল্যুশন বইয়ের পৃষ্ঠা — কালো ব্যান্ডে প্রতিষ্ঠানের
 *    নাম (সাদা লেখা), নিচে আন্ডারলাইনে পদের নাম।
 */
@Composable
private fun SheetTitleBlock(institutionName: String, postName: String, showInstitution: Boolean, total: Int, solutionStyle: Boolean, modifier: Modifier = Modifier) {
    val both = showInstitution && institutionName.isNotBlank() && postName.isNotBlank()
    val top = if (both) institutionName else postName.ifBlank { institutionName }
    val mid = if (both) postName else ""
    Column(
        modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, top = 10.dp, bottom = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (solutionStyle) {
            Box(
                Modifier.fillMaxWidth().background(Color.Black).padding(horizontal = 8.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(top, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White, textAlign = TextAlign.Center)
            }
            if (mid.isNotBlank()) {
                Spacer(Modifier.height(7.dp))
                Text("পদের নাম: $mid", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = SheetInk,
                    textAlign = TextAlign.Center, textDecoration = TextDecoration.Underline)
            }
            Spacer(Modifier.height(5.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Text("প্রশ্ন: ${paperBn(total, 1)}টি", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = SheetInk)
            }
        } else {
            Text(top, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = SheetInk, textAlign = TextAlign.Center)
            if (mid.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(mid, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = SheetInk, textAlign = TextAlign.Center)
            }
            Spacer(Modifier.height(7.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Text("প্রশ্ন: ${paperBn(total, 1)}টি", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = SheetInk)
            }
        }
        Spacer(Modifier.height(8.dp))
        Divider(color = SheetInk, thickness = 1.2.dp)
    }
}

/**
 * শিটের বিন্যাস — দুটো ক্রম:
 *  • সারি-ক্রম (rowMajor, ডিফল্ট): ১ বামে, ২ তার ডানে; তারপর পরের সারিতে ৩ বামে, ৪ ডানে … প্রতিটা সারি সমান উচ্চতায়
 *    (ওপরে সারিবদ্ধ)। বিষয়ের শিরোনাম (fullWidth) পুরো প্রস্থ জুড়ে আলাদা সারিতে। কোনটার পর কোনটা — এক নজরে বোঝা যায়।
 *  • কলাম-ক্রম: পাতা-ভিত্তিক — বাম কলাম ওপর→নিচ, তারপর ডান কলাম, তারপর পরের পাতা (প্রতি পাতায় কলাম ভারসাম্যে ভাগ);
 *    শিরোনাম তার পরের প্রশ্ন থেকে আলাদা হয়ে কলামের তলায় একা পড়ে না।
 *  • columns = 1 হলে (জুম বেশি/সরু স্ক্রিন) সব সোজা উল্লম্ব।
 * কলামের মাঝে ও সারি/পাতার মাঝে পাতলা দাগ। pageTops[i] = i-তম আইটেমের সারি/পাতার শুরুর Y (চিপে-ট্যাপে স্ক্রলের জন্য)।
 */
@Composable
private fun PaperColumnsFlow(
    columns: Int, pageHeight: Dp, gap: Dp, rowMajor: Boolean, fullWidth: List<Boolean>,
    pageTops: MutableMap<Int, Int>, modifier: Modifier = Modifier, content: @Composable () -> Unit
) {
    // [x1, y1, x2, y2] — মেজারে ভরে, ড্র-তে আঁকে
    val dividers = remember { ArrayList<IntArray>() }
    Layout(
        content = content,
        modifier = modifier.drawBehind {
            val w = 1.dp.toPx()
            for (d in dividers) {
                drawLine(
                    color = SheetTblLine, start = Offset(d[0].toFloat(), d[1].toFloat()),
                    end = Offset(d[2].toFloat(), d[3].toFloat()), strokeWidth = w
                )
            }
        }
    ) { measurables, constraints ->
        val gapPx = gap.roundToPx()
        val colW = ((constraints.maxWidth - gapPx * (columns - 1)) / columns).coerceAtLeast(0)
        val pageH = pageHeight.roundToPx()
        val n = measurables.size
        val rowFlow = columns == 1 || rowMajor
        fun isFull(i: Int) = fullWidth.getOrElse(i) { false }
        val placeables = measurables.mapIndexed { i, m ->
            val w = if (rowFlow && isFull(i)) constraints.maxWidth else colW
            m.measure(Constraints(minWidth = w, maxWidth = w))
        }
        val xs = IntArray(n)
        val ys = IntArray(n)
        dividers.clear()
        var totalH = 0

        if (rowFlow) {
            // ── সারি-ক্রম ──
            val rowGap = gapPx / 2 + 2
            var y = 0
            var i = 0
            while (i < n) {
                if (isFull(i)) {                                    // বিষয়ের শিরোনাম — পুরো প্রস্থ
                    xs[i] = 0; ys[i] = y; pageTops[i] = y
                    y += placeables[i].height + rowGap
                    i++
                    continue
                }
                val idxs = ArrayList<Int>()
                var j = i
                while (j < n && idxs.size < columns && !isFull(j)) { idxs.add(j); j++ }
                var rowH = 0
                for ((k, id) in idxs.withIndex()) {
                    xs[id] = k * (colW + gapPx); ys[id] = y; pageTops[id] = y
                    if (placeables[id].height > rowH) rowH = placeables[id].height
                }
                for (k in 1 until idxs.size) {
                    val mx = k * (colW + gapPx) - gapPx / 2
                    dividers.add(intArrayOf(mx, y, mx, y + rowH))
                }
                y += rowH
                val ly = y + rowGap / 2
                dividers.add(intArrayOf(0, ly, constraints.maxWidth, ly))
                y += rowGap
                i = j
            }
            totalH = y
        } else {
            // ── কলাম-ক্রম (পাতা-ভিত্তিক, ভারসাম্যে) ──
            val pages = ArrayList<MutableList<Int>>()
            var cur = ArrayList<Int>()
            var col = 0
            var colY = 0
            for (i in 0 until n) {
                val h = placeables[i].height
                val need = if (isFull(i) && i + 1 < n) h + placeables[i + 1].height else h   // শিরোনাম + পরের প্রশ্ন একসাথে
                val afterHeading = i > 0 && isFull(i - 1)        // শিরোনামের ঠিক পরের প্রশ্ন সবসময় শিরোনামের সাথেই (নিজে লম্বা হলেও)
                if (colY > 0 && !afterHeading && colY + need > pageH) {
                    col++
                    colY = 0
                    if (col >= columns) { pages.add(cur); cur = ArrayList(); col = 0 }
                }
                cur.add(i)
                colY += h
            }
            if (cur.isNotEmpty()) pages.add(cur)

            var pageTop = 0
            for ((pi, page) in pages.withIndex()) {
                val split = if (columns == 2 && page.size >= 2) {
                    var total = 0
                    for (i in page) total += placeables[i].height
                    var run = 0
                    var best = page.size
                    var bestMax = total
                    for (s in 1 until page.size) {
                        run += placeables[page[s - 1]].height
                        if (isFull(page[s - 1])) continue           // শিরোনামের ঠিক পরে কলাম ভাঙা নয়
                        val m = maxOf(run, total - run)
                        if (m < bestMax) { bestMax = m; best = s }
                    }
                    best
                } else page.size
                // স্ক্রিন-ফিট: প্রতিটি পাতা ঠিক এক স্ক্রিন (pageH); বাড়তি জায়গা এন্ট্রিগুলোর মাঝে ছড়িয়ে দেওয়া হয়
                var sumL = 0
                var sumR = 0
                for ((k, i) in page.withIndex()) {
                    if (k < split) sumL += placeables[i].height else sumR += placeables[i].height
                }
                val cntL = split.coerceAtLeast(1)
                val cntR = (page.size - split).coerceAtLeast(1)
                val extraL = ((pageH - sumL).coerceAtLeast(0)) / cntL
                val extraR = ((pageH - sumR).coerceAtLeast(0)) / cntR
                var yL = 0
                var yR = 0
                for ((k, i) in page.withIndex()) {
                    if (k < split) { xs[i] = 0; ys[i] = pageTop + yL; yL += placeables[i].height + extraL }
                    else { xs[i] = colW + gapPx; ys[i] = pageTop + yR; yR += placeables[i].height + extraR }
                    pageTops[i] = pageTop
                }
                val used = pageH
                if (split < page.size && columns == 2) {
                    val mx = colW + gapPx / 2
                    dividers.add(intArrayOf(mx, pageTop, mx, pageTop + used))
                }
                pageTop += used
                if (pi < pages.size - 1) {
                    val ly = pageTop + gapPx / 2
                    dividers.add(intArrayOf(0, ly, constraints.maxWidth, ly))
                    pageTop += gapPx
                }
            }
            totalH = pageTop
        }
        layout(constraints.maxWidth, totalH.coerceIn(constraints.minHeight, constraints.maxHeight)) {
            for (i in 0 until n) placeables[i].placeRelative(xs[i], ys[i])
        }
    }
}

@Composable
private fun PaperSheetView(
    questions       : List<QuestionItem>,
    institutionName : String,
    postName        : String,
    showInstitution : Boolean,
    onBookmark      : (String) -> Unit,
    onSpeak     : (String, String) -> Unit,
    onReportTap : (QuestionItem) -> Unit,
    modifier    : Modifier = Modifier
) {
    val entries = remember(questions) { buildSheetEntries(questions) }
    val hide = LocalPaperHideAnswers.current
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val baseDensity = LocalDensity.current
    val zoom = 1f
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    val pageTops = remember { HashMap<Int, Int>() }
    val heads = remember(entries) { entries.mapIndexedNotNull { i, e -> e.headLabel?.let { it to i } } }
    // বইয়ের মতো বিষয়ের শিরোনাম কলামের ভেতরেই বসে (পুরো প্রস্থ জুড়ে নয়)
    val fullWidth = remember(entries) { entries.map { false } }
    val rowOrder = com.hanif.smartstudy.util.QBankPaperViewStore.rowOrder
    var titleH by remember { mutableStateOf(0) }

    BoxWithConstraints(modifier.fillMaxWidth().background(PaperBg)) {
        // শুধু-প্রশ্ন মোড: মূল প্রশ্নপত্রের মতো সহজ এক কলাম (দুই কলাম নয়)
        val cols = if (LocalPaperQuestionsOnly.current || zoom > 1.25f || maxWidth < 340.dp) 1 else 2
        val pageH = maxHeight
        Column(Modifier.fillMaxSize()) {
            // জুম = লেখার মাপ (sp) গুণ; পাতার মাপ/ফাঁকা (dp) একই
            androidx.compose.runtime.CompositionLocalProvider(
                LocalDensity provides Density(baseDensity.density, baseDensity.fontScale * zoom)
            ) {
                Box(Modifier.weight(1f).fillMaxWidth()                ) {
                    Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
                        SheetTitleBlock(institutionName, postName, showInstitution, questions.size,
                            solutionStyle = !hide,
                            modifier = Modifier.onSizeChanged { titleH = it.height })
                        if (!hide) {
                            // উত্তরসহ মোড: এক কলামে উপর থেকে নিচে স্ক্রল — দুই কলামের পাতা-ফিটিংয়ে লেখা ওভারল্যাপ হচ্ছিল
                            Column(
                                Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                entries.forEach { e -> SheetEntryView(e, hide, onBookmark, onSpeak, onReportTap) }
                            }
                        } else {
                            PaperColumnsFlow(
                                columns = cols, pageHeight = pageH, gap = 14.dp, rowMajor = false, fullWidth = fullWidth, pageTops = pageTops,
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp)
                            ) {
                                entries.forEach { e -> SheetEntryView(e, hide, onBookmark, onSpeak, onReportTap) }
                            }
                        }
                        Spacer(Modifier.height(90.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun SheetZoomBtn(label: String, onClick: () -> Unit) {
    Text(
        text = label, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = HeaderBg, textAlign = TextAlign.Center,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp)).background(Color.White)
            .border(1.dp, HeaderBg.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
            .clickable { onClick() }
            .widthIn(min = 34.dp).padding(horizontal = 6.dp, vertical = 5.dp)
    )
}

/** একটা এন্ট্রি = ঠিক একটা রুট-নোড (প্রবাহের এক আইটেম): বিষয়ের শিরোনাম অথবা নম্বর-দেওয়া প্রশ্ন/গ্রুপ */
@Composable
private fun SheetEntryView(
    e: SheetEntry, hide: Boolean,
    onBookmark: (String) -> Unit, onSpeak: (String, String) -> Unit, onReportTap: (QuestionItem) -> Unit
) {
    if (e.headLabel != null) {
        // সল্যুশন-বইয়ের মতো: মাঝখানে বোল্ড আন্ডারলাইন বিষয়ের নাম (দাগ/সংখ্যা নয়)
        Box(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 5.dp), contentAlignment = Alignment.Center) {
            Text(e.headLabel, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = SheetInk,
                textDecoration = TextDecoration.Underline)
        }
    } else {
        Column(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
            SheetEntryBody(e, hide, onBookmark, onSpeak, onReportTap)
        }
    }
}

@Composable
private fun SheetEntryBody(
    e: SheetEntry, hide: Boolean,
    onBookmark: (String) -> Unit, onSpeak: (String, String) -> Unit, onReportTap: (QuestionItem) -> Unit
) {
    val items = e.items
    val first = items.first()
    val math = e.subject == "গণিত"
    val isEnglishSubject = e.subject == "ইংরেজি"
    if (first.isGrouped()) {
        val heading = first.groupHeading
        val layout = resolvePaperLayout(heading, first.formatStyle, paperOptionsLine(first) != null, isEnglishSubject)
        // ── অনুচ্ছেদ/প্যারাগ্রাফে সাব-নম্বর (ক, খ, গ) দেখানো হয় না ──
        val isParagraph = paperNormHeading(heading).contains("paragraph") || heading.contains("অনুচ্ছেদ")
        // হেডিং — একবারই
        Row(verticalAlignment = Alignment.Top) {
            Text("${if (isEnglishSubject) paperEn(e.no, 1) else paperBn(e.no, 1)}।", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = SheetInk,
                modifier = Modifier.width(36.dp))
            SheetText(
                text = paperHeadingBase(heading), fontSize = 13.sp, fontWeight = FontWeight.Bold,
                color = SheetInk, lineHeight = 18.sp, modifier = Modifier.weight(1f)
            )
        }
        when (layout.kind) {
            // ── শব্দ-বাক্স + অনুচ্ছেদ + উত্তর ──
            "cloze" -> {
                val cp = paperClozeParts(heading)
                Spacer(Modifier.height(4.dp))
                if (cp.words.isNotEmpty()) PaperWordBox(cp.words)
                if (cp.passage.isNotBlank()) {
                    SheetText(text = cp.passage, fontSize = 12.5.sp, lineHeight = 18.sp, color = SheetInk,
                        modifier = Modifier.padding(top = 6.dp))
                }
                if (!hide) {
                    val answerLine = "উ. " + items.joinToString("   ") { "${it.question.trim()} ${it.answer.trim()}" }
                    SheetText(text = answerLine, fontSize = 12.sp, lineHeight = 17.sp, color = SheetInk,
                        modifier = Modifier.padding(top = 6.dp))
                }
            }
            // ── দুই কলামের টেবিল (প্রদত্ত শব্দ | সন্ধি বিচ্ছেদ ইত্যাদি) — দুই পাশে জায়গা রেখে ──
            "tbl" -> {
                val c0 = layout.cols.getOrNull(0) ?: ""
                val c1 = layout.cols.getOrNull(1) ?: ""
                Column(
                    Modifier.fillMaxWidth().padding(top = 5.dp, start = 24.dp, end = 24.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .border(androidx.compose.foundation.BorderStroke(1.dp, SheetTblLine), RoundedCornerShape(5.dp))
                ) {
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).background(SheetTblHead)) {
                        SheetCell(c0, bold = true, modifier = Modifier.weight(1f).fillMaxHeight())
                        SheetCell(c1, bold = true, modifier = Modifier.weight(1f).fillMaxHeight())
                    }
                    items.forEach { sub ->
                        SheetLongPressMenu(sub, hide, onBookmark, onSpeak, onReportTap) {
                            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                                SheetCell(sub.question, modifier = Modifier.weight(1f).fillMaxHeight())
                                SheetCell(if (hide) (if (LocalPaperQuestionsOnly.current) "" else "—") else sub.answer, color = AnswerText, modifier = Modifier.weight(1f).fillMaxHeight())
                            }
                        }
                    }
                }
            }
            // ── pair / stack / mcq / fill / plain: ক. খ. গ. উপ-প্রশ্ন (অনুচ্ছেদে সাব-নম্বর নেই) ──
            else -> items.forEachIndexed { i, q ->
                SheetSub(if (isParagraph) "" else "${sheetLabel(i, isEnglishSubject)}।", q, layout, math, hide, onBookmark, onSpeak, onReportTap)
            }
        }
    } else {
        // একক প্রশ্ন: "২০।  প্রশ্ন … উ. উত্তর"
        SheetSub("${if (isEnglishSubject) paperEn(e.no, 1) else paperBn(e.no, 1)}।", first, PaperLayout("plain"), math, hide, onBookmark, onSpeak, onReportTap)
    }
}

/** টেবিলের ঘর (হালকা বর্ডার, ছোট ফন্ট) — সব লেখা মাঝখানে */
@Composable
private fun SheetCell(text: String, bold: Boolean = false, color: Color = SheetInk, modifier: Modifier = Modifier) {
    Box(
        modifier
            .border(androidx.compose.foundation.BorderStroke(0.6.dp, SheetTblLine))
            .padding(horizontal = 6.dp, vertical = 5.dp)
    ) {
        SheetText(
            text = text, fontSize = 12.sp, lineHeight = 17.sp, color = color,
            fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal,
            textAlign = TextAlign.Center
        )
    }
}

/** ভেতরের অংশ চেপে ধরলে (লং-প্রেস) মেনু: শুনুন / বুকমার্ক / রিপোর্ট। সাধারণ ট্যাপে কিছু হয় না, স্ক্রল স্বাভাবিক */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SheetLongPressMenu(
    q: QuestionItem, hide: Boolean,
    onBookmark: (String) -> Unit, onSpeak: (String, String) -> Unit, onReportTap: (QuestionItem) -> Unit,
    content: @Composable () -> Unit
) {
    var menu by remember { mutableStateOf(false) }
    Box(
        Modifier.combinedClickable(
            interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
            indication = null,
            onClick = {},
            onLongClick = { menu = true }
        )
    ) {
        content()
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(
                text = { Text("🔊 শুনুন") },
                onClick = { menu = false; onSpeak(if (hide) q.question else (q.question + ". উত্তর: " + q.answer), q.id) }
            )
            DropdownMenuItem(
                text = { Text(if (q.isBookmarked) "★ বুকমার্ক সরান" else "☆ বুকমার্ক") },
                onClick = { menu = false; onBookmark(q.id) }
            )
            DropdownMenuItem(
                text = { Text("🚩 রিপোর্ট") },
                onClick = { menu = false; onReportTap(q) }
            )
        }
    }
}

@Composable
private fun SheetSub(
    label: String, q: QuestionItem, layout: PaperLayout, math: Boolean, hide: Boolean,
    onBookmark: (String) -> Unit, onSpeak: (String, String) -> Unit, onReportTap: (QuestionItem) -> Unit
) {
    val sep = layout.sep.ifBlank { "=" }
    val inlineThird = layout.thirdPre == "("                       // সমাস: "প্রশ্ন = উত্তর (ব্যাখ্যা)"
    val oneLine = layout.kind == "pair" && (!layout.highlight || inlineThird)
    val qOnly = LocalPaperQuestionsOnly.current
    val questionText = if (qOnly) paperQuestionOnlyText(q, layout.kind) else q.question
    val ans = if (hide) "＿＿＿" else q.answer
    SheetLongPressMenu(q, hide, onBookmark, onSpeak, onReportTap) {
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.Top) {
            // ── লেবেল ফাঁকা হলে (অনুচ্ছেদ) নম্বর-কলামই আঁকা হয় না ──
            if (label.isNotBlank()) {
                Text(label, fontSize = 12.5.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, color = SheetInkSoft,
                    modifier = Modifier.width(36.dp))
            }
            Column(Modifier.weight(1f)) {
                if (oneLine) {
                    if (layout.highlight) {
                        val third = if (inlineThird && !hide && q.explanation.isNotBlank()) " (${q.explanation})" else ""
                        Text(
                            text = buildAnnotatedString { append(buildHighlightedText(q.question)); if (!qOnly) append("  $sep  $ans$third") },
                            fontSize = 12.5.sp, lineHeight = 18.sp, color = SheetInk
                        )
                    } else {
                        SheetText(text = if (qOnly) questionText else "${q.question}  $sep  $ans", fontSize = 12.5.sp, lineHeight = 18.sp, color = SheetInk)
                    }
                    if (!inlineThird && layout.thirdPre != null && !hide && q.explanation.isNotBlank()) {
                        SheetText(text = "${layout.thirdPre} ${q.explanation}${layout.thirdSuf}", fontSize = 11.5.sp, lineHeight = 16.sp, color = SheetInkSoft)
                    }
                } else {
                    if (layout.highlight) {
                        Text(buildHighlightedText(q.question), fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, lineHeight = 18.sp, color = SheetInk)
                    } else {
                        SheetText(text = questionText, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, lineHeight = 18.sp, color = SheetInk)
                    }
                    if (layout.kind == "mcq") {
                        paperOptionsLine(q)?.let { SheetText(text = "অপশন: $it", fontSize = 11.5.sp, lineHeight = 16.sp, color = SheetInkSoft) }
                    }
                    if (!hide && q.answer.isNotBlank()) {
                        SheetText(text = "উ. ${q.answer}", fontSize = 12.5.sp, lineHeight = 18.sp, color = SheetInk,
                            // ── শূন্যস্থানে নিচের উত্তর-লাইন আন্ডারলাইন ──
                            textDecoration = if (layout.kind == "fill") TextDecoration.Underline else null)
                    }
                    if (!hide && q.explanation.isNotBlank()) {
                        if (math) {
                            Spacer(Modifier.height(3.dp))
                            Text(
                                "সমাধান:", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = SheetInk,
                                modifier = Modifier.border(1.dp, SheetInk, RoundedCornerShape(3.dp)).padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                            SheetText(text = q.explanation, fontSize = 12.sp, lineHeight = 18.sp, color = SheetInk, modifier = Modifier.padding(top = 3.dp))
                        } else {
                            SheetText(text = "ব্যাখ্যা: ${q.explanation}", fontSize = 11.5.sp, lineHeight = 16.sp, color = SheetInkSoft)
                        }
                    }
                }
                if (!hide && q.technique.isNotBlank()) {
                    SheetText(text = "কৌশল: ${q.technique}", fontSize = 11.5.sp, lineHeight = 16.sp, color = AnswerText.copy(alpha = 0.8f))
                }
            }
        }
    }
}
