package com.hanif.smartstudy.ui.class8

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hanif.smartstudy.ui.shared.MathText
import com.hanif.smartstudy.ui.shared.hasMathMarkup
import com.hanif.smartstudy.ui.theme.NotoSansBengali
import com.hanif.smartstudy.ui.theme.Teal600
import kotlinx.coroutines.delay
import org.json.JSONObject

/**
 * Class 8 system (মালিকের অনুমোদিত demo, 2026-12-22):
 *  - Quiz: সব MCQ topic-by-topic
 *  - QBank: সাল → বিষয় → আসল hard paper (ফাঁকা জায়গায় type, option select,
 *    timer, জমা দিলে score/review)
 * শুধু classLevel="Class 8" (বা admin Class 8 tag) হলেই MainScreen এটা দেখায়।
 * Job/default পথে এই screen আসেই না — Job-এর Quiz/QBank অপরিবর্তিত।
 * Pilot data app asset-এ (class8_papers.json); live DB import phone proof-এর পরে।
 */

data class C8Question(
    val id: String, val no: String, val question: String,
    val options: List<String>, val answer: String,
    val subject: String, val topic: String, val explanation: String,
    val passageId: String, val exam: String, val year: Int
)
data class C8Passage(val id: String, val title: String, val text: String)
data class C8Writing(val title: String, val prompt: String)
data class C8Paper(
    val id: String, val exam: String, val year: Int, val subject: String,
    val board: String, val code: String, val timeMinutes: Int,
    val fullMarks: Int, val note: String,
    val passages: List<C8Passage>, val questions: List<C8Question>,
    val writing: List<C8Writing>
)

private fun loadPapers(context: android.content.Context): List<C8Paper> = try {
    val raw = context.assets.open("class8_papers.json").bufferedReader().readText()
    val arr = JSONObject(raw).getJSONArray("papers")
    (0 until arr.length()).map { i ->
        val p = arr.getJSONObject(i)
        val ps = p.getJSONArray("passages")
        val qs = p.getJSONArray("questions")
        val ws = p.optJSONArray("writing")
        C8Paper(
            id = p.getString("id"), exam = p.getString("exam"), year = p.getInt("year"),
            subject = p.getString("subject"), board = p.optString("board"),
            code = p.optString("code"), timeMinutes = p.optInt("timeMinutes", 180),
            fullMarks = p.optInt("fullMarks", 100), note = p.optString("note"),
            passages = (0 until ps.length()).map { j ->
                val x = ps.getJSONObject(j)
                C8Passage(x.getString("id"), x.optString("title"), x.getString("text"))
            },
            questions = (0 until qs.length()).map { j ->
                val x = qs.getJSONObject(j); val o = x.getJSONArray("options")
                C8Question(
                    x.optString("id"), x.optString("no"), x.getString("question"),
                    (0 until o.length()).map { o.getString(it) }, x.getString("answer"),
                    x.optString("subject"), x.optString("topic"), x.optString("explanation"),
                    x.optString("passageId"), x.optString("exam"), x.optInt("year")
                )
            },
            writing = if (ws == null) emptyList() else (0 until ws.length()).map { j ->
                val x = ws.getJSONObject(j); C8Writing(x.getString("title"), x.getString("prompt"))
            }
        )
    }
} catch (_: Exception) { emptyList() }

@Composable
private fun Header(title: String, sub: String, center: Boolean = false, onBack: (() -> Unit)? = null) {
    Column(Modifier.fillMaxWidth().background(Teal600).padding(16.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) Text("←  ", color = Color.White, fontSize = 20.sp,
                modifier = Modifier.clickable { onBack() })
            Text(title, color = Color.White, fontSize = 20.sp,
                fontWeight = FontWeight.Bold, fontFamily = NotoSansBengali,
                textAlign = if (center) TextAlign.Center else TextAlign.Start,
                modifier = Modifier.weight(1f))
            if (center && onBack != null) Spacer(Modifier.width(28.dp))
        }
        if (sub.isNotBlank()) Text(sub, color = Color.White, fontSize = 13.sp,
            fontFamily = NotoSansBengali,
            textAlign = if (center) TextAlign.Center else TextAlign.Start,
            modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun PassageCard(p: C8Passage) {
    var open by remember(p.id) { mutableStateOf(true) }
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)
        .border(1.dp, Teal600, RoundedCornerShape(8.dp)).padding(12.dp)) {
        Text((if (open) "▾ " else "▸ ") + "Passage" +
            if (p.title.isNotBlank()) " — ${p.title}" else "",
            fontWeight = FontWeight.Bold, fontFamily = NotoSansBengali,
            modifier = Modifier.clickable { open = !open })
        if (open) {
            if (hasMathMarkup(p.text)) MathText(p.text, fontSize = 15.sp)
            else Text(p.text, fontSize = 15.sp, fontFamily = NotoSansBengali)
        }
    }
}

/**
 * প্রশ্নের ভিতরে i, ii, iii, iv থাকলে enter দিয়ে আলাদা লাইনে সাজানো:
 * "কারণ— i. ... ii. ... iii. ... নিচের কোনটি সঠিক?" →
 * কারণ—
 * i. ...
 * ii. ...
 * iii. ...
 * নিচের কোনটি সঠিক?
 */
private fun formatStem(raw: String): String {
    var t = raw.trim()
    // i. / ii. / iii. / iv. এর আগে newline (শব্দের ভিতরের i নয়)
    t = Regex("""(?<![A-Za-z])(iv|iii|ii|i)\.\s+""").replace(t) { "\n" + it.groupValues[1] + ". " }
    // শেষের জিজ্ঞাসা আলাদা লাইনে
    t = t.replace(Regex("""\s+(নিচের কোনটি|কোনটি সঠিক|Which of the following)""")) { "\n" + it.groupValues[1] }
    return t.trim()
}

@Composable
private fun McqBlock(
    q: C8Question, index: Int, selected: String?, submitted: Boolean,
    onSelect: (String) -> Unit
) {
    // Option click করলেই instant correct/wrong: সঠিক সবুজ ✓, ভুল বাছাই লাল ✗,
    // একবার বাছলে আর বদলানো যাবে না। Submit-এর পরেও একই দেখাবে।
    val revealed = selected != null || submitted
    // প্রশ্ন ও option আগের মতো বামে (left); শুধু উপরের header মাঝখানে।
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        // ভগ্নাংশ থাকলে বইয়ের মতো লব উপরে, দাগ, হর নিচে (MathText)
        val stem = "${index + 1}. ${formatStem(q.question)}"
        if (hasMathMarkup(stem)) {
            MathText(stem, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.fillMaxWidth())
        } else {
            Text(stem, fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold, fontFamily = NotoSansBengali,
                modifier = Modifier.fillMaxWidth())
        }
        q.options.forEachIndexed { i, opt ->
            val label = listOf("ক", "খ", "গ", "ঘ").getOrElse(i) { "${i + 1}" }
            val isAnswer = opt == q.answer
            val isPicked = opt == selected
            val bg = when {
                revealed && isAnswer -> Color(0xFFBBF7D0)
                revealed && isPicked -> Color(0xFFFECACA)
                isPicked -> Color(0xFFCCFBF1)
                else -> Color.Transparent
            }
            val borderColor = when {
                revealed && isAnswer -> Color(0xFF16A34A)
                revealed && isPicked -> Color(0xFFDC2626)
                else -> Color(0xFFCBD5E1)
            }
            val mark = when {
                revealed && isAnswer -> "  ✓ সঠিক"
                revealed && isPicked -> "  ✗ ভুল"
                else -> ""
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)
                .background(bg, RoundedCornerShape(8.dp))
                .border(1.dp, borderColor, RoundedCornerShape(8.dp))
                .clickable(enabled = !revealed) { onSelect(opt) }
                .padding(10.dp),
                horizontalArrangement = Arrangement.Start) {
                val optText = "($label) ${formatStem(opt)}$mark"
                val optWeight = if (revealed && (isAnswer || isPicked))
                    FontWeight.Bold else FontWeight.Normal
                if (hasMathMarkup(optText)) {
                    MathText(optText, fontSize = 15.sp, fontWeight = optWeight)
                } else {
                    Text(optText, fontSize = 15.sp,
                        fontFamily = NotoSansBengali, fontWeight = optWeight)
                }
            }
        }
        if (revealed && q.explanation.isNotBlank()) {
            val expText = "ব্যাখ্যা: ${q.explanation}"
            if (hasMathMarkup(expText)) {
                MathText(expText, fontSize = 14.sp, color = Color(0xFF334155),
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
            } else {
                Text(expText, fontSize = 14.sp,
                    color = Color(0xFF334155), fontFamily = NotoSansBengali,
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
            }
        }
    }
}

/** Quiz tab — Class 8: topic-by-topic */
@Composable
fun Class8QuizScreen() {
    val context = LocalContext.current
    val papers = remember { loadPapers(context) }
    val all = remember(papers) { papers.flatMap { it.questions } }
    val passages = remember(papers) { papers.flatMap { it.passages }.associateBy { it.id } }
    var topic by remember { mutableStateOf<String?>(null) }
    val answers = remember { mutableStateMapOf<String, String>() }
    var submitted by remember { mutableStateOf(false) }

    if (topic == null) {
        Column(Modifier.fillMaxSize()) {
            Header("Quiz — Class 8", "সব MCQ topic-by-topic (${all.size}টি প্রশ্ন)")
            LazyColumn(Modifier.fillMaxSize().padding(12.dp)) {
                items(all.groupBy { it.topic.ifBlank { it.subject } }.entries.toList()) { (t, qs) ->
                    Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)
                        .clickable { topic = t; submitted = false }) {
                        Column(Modifier.padding(14.dp)) {
                            Text(t, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                                fontFamily = NotoSansBengali)
                            Text("${qs.size}টি প্রশ্ন", fontSize = 13.sp,
                                fontFamily = NotoSansBengali)
                        }
                    }
                }
            }
        }
        return
    }
    val qs = all.filter { it.topic.ifBlank { it.subject } == topic }
    Column(Modifier.fillMaxSize()) {
        Header(topic!!, "${qs.size}টি প্রশ্ন") { topic = null }
        LazyColumn(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            items(qs) { q ->
                passages[q.passageId]?.let { PassageCard(it) }
                McqBlock(q, qs.indexOf(q), answers[q.id], submitted) { answers[q.id] = it }
            }
        }
        if (!submitted) Button(onClick = { submitted = true },
            Modifier.fillMaxWidth().padding(12.dp)) {
            Text("জমা দিন", fontFamily = NotoSansBengali)
        } else Text(
            "Score: ${qs.count { answers[it.id] == it.answer }}/${qs.size}",
            Modifier.padding(12.dp), fontSize = 17.sp,
            fontWeight = FontWeight.Bold, fontFamily = NotoSansBengali)
    }
}

/** QBank tab — Class 8: সাল → বিষয় → hard paper */
@Composable
fun Class8QBankScreen() {
    val context = LocalContext.current
    val papers = remember { loadPapers(context) }
    var year by remember { mutableStateOf<Int?>(null) }
    var paper by remember { mutableStateOf<C8Paper?>(null) }

    when {
        paper != null -> HardPaper(paper!!) { paper = null }
        year != null -> Column(Modifier.fillMaxSize()) {
            Header(bnYear(year!!), "বিষয় বেছে নিন") { year = null }
            // সালের ভিতরে Class 8-এর সব বিষয়; যেটার পত্র সংগ্রহ হয়নি
            // সেটা "সংগ্রহ বাকি" হয়ে নিষ্ক্রিয় থাকবে — অনুমানে ভরা নয়।
            val yearPapers = papers.filter { it.year == year }
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier.fillMaxSize().padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(C8_SUBJECTS) { subject ->
                    val p = yearPapers.firstOrNull { paperMatchesSubject(it, subject) }
                    SubjectCard(subject, p) { if (p != null) paper = p }
                }
            }
        }
        else -> Column(Modifier.fillMaxSize()) {
            Header("প্রশ্ন ব্যাংক — Class 8", "সাল বেছে নিন")
            // আগে সাল (Job QBank-এর পদবী card-এর মতো ২ কলাম), তারপর বিষয়।
            // JSC 2010-2019 + জুনিয়র বৃত্তি 2025-2026; সংগ্রহ যেখানে আছে
            // সেখানে সংখ্যা, বাকিতে "সংগ্রহ বাকি" — অনুমানে ভরা নয়।
            val years = (2026 downTo 2025) + (2019 downTo 2010)
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier.fillMaxSize().padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(years.toList()) { y ->
                    YearCard(y, papers.filter { it.year == y }) { year = y }
                }
            }
        }
    }
}

/** Class 8-এর সব বিষয় — সালের ভিতরে এই ক্রমেই থাকবে। */
private val C8_SUBJECTS = listOf(
    "বাংলা", "ইংরেজি", "গণিত", "বিজ্ঞান",
    "বাংলাদেশ ও বিশ্বপরিচয়", "তথ্য ও যোগাযোগ প্রযুক্তি", "ইসলাম শিক্ষা"
)

private fun paperMatchesSubject(p: C8Paper, subject: String): Boolean {
    val s = p.subject.lowercase()
    return when (subject) {
        "বাংলা" -> s.contains("বাংলা") || s.contains("bangla")
        "ইংরেজি" -> s.contains("ইংরেজি") || s.contains("english")
        "গণিত" -> s.contains("গণিত") || s.contains("math")
        "বিজ্ঞান" -> s.contains("বিজ্ঞান") || s.contains("science")
        "বাংলাদেশ ও বিশ্বপরিচয়" -> s.contains("বিশ্বপরিচয়") || s.contains("bgs")
        "তথ্য ও যোগাযোগ প্রযুক্তি" -> s.contains("তথ্য") || s.contains("ict")
        "ইসলাম শিক্ষা" -> s.contains("ইসলাম") || s.contains("islam")
        else -> s.contains(subject.lowercase())
    }
}

/** সাল বাংলা অঙ্কে: 2019 → ২০১৯ */
private fun bnYear(y: Int): String =
    y.toString().map { c -> "০১২৩৪৫৬৭৮৯"[c - '0'] }.joinToString("")

private fun bnNum(n: Int): String =
    n.toString().map { c -> "০১২৩৪৫৬৭৮৯"[c - '0'] }.joinToString("")

// Job QBank পদবী card-এর মতো: উপরে রঙিন অংশ, নিচে সাদা অংশ।
// প্রতি সালের আলাদা গভীর রঙ (উপরের অংশের gradient জোড়া)।
private val YEAR_COLORS = listOf(
    Color(0xFF0E7490) to Color(0xFF155E75), // teal
    Color(0xFF7C3AED) to Color(0xFF5B21B6), // purple
    Color(0xFFDB2777) to Color(0xFF9D174D), // pink
    Color(0xFFEA580C) to Color(0xFF9A3412), // orange
    Color(0xFF059669) to Color(0xFF065F46), // emerald
    Color(0xFF2563EB) to Color(0xFF1E40AF), // blue
    Color(0xFF9333EA) to Color(0xFF6B21A8), // violet
    Color(0xFF0891B2) to Color(0xFF164E63), // cyan
    Color(0xFFDC2626) to Color(0xFF991B1B), // red
    Color(0xFF4F46E5) to Color(0xFF3730A3), // indigo
    Color(0xFF0D9488) to Color(0xFF115E59), // teal-green
    Color(0xFFB45309) to Color(0xFF92400E)  // amber
)

@Composable
private fun YearCard(year: Int, papers: List<C8Paper>, onClick: () -> Unit) {
    val (c1, c2) = YEAR_COLORS[(year % YEAR_COLORS.size + YEAR_COLORS.size) % YEAR_COLORS.size]
    val hasData = papers.isNotEmpty()
    Card(
        modifier = Modifier.fillMaxWidth()
            .alpha(if (hasData) 1f else 0.55f)
            .clickable(enabled = hasData) { onClick() },
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column {
            // উপরের রঙিন অংশ — পরীক্ষার নাম বড় করে, সাজানো বৃত্তসহ
            Box(
                Modifier.fillMaxWidth().height(96.dp)
                    .background(Brush.linearGradient(listOf(c1, c2)))
            ) {
                Box(Modifier.size(84.dp).align(Alignment.TopEnd)
                    .offset(x = 26.dp, y = (-30).dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.14f)))
                Box(Modifier.size(52.dp).align(Alignment.BottomStart)
                    .offset(x = (-16).dp, y = 22.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.12f)))
                Column(Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(if (year >= 2025) "জুনিয়র বৃত্তি" else "JSC",
                        color = Color.White, fontSize = 21.sp,
                        fontWeight = FontWeight.Bold, fontFamily = NotoSansBengali)
                    Text("পরীক্ষা", color = Color.White.copy(alpha = 0.85f),
                        fontSize = 12.sp, fontFamily = NotoSansBengali)
                }
            }
            // নিচের সাদা অংশ — বড় সাল ও সংখ্যা
            Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                Text(bnYear(year), fontSize = 22.sp, fontWeight = FontWeight.Bold,
                    color = Color(0xFF0F172A), fontFamily = NotoSansBengali)
                Text(
                    if (!hasData) "সংগ্রহ বাকি"
                    else "${bnNum(papers.size)}টি বিষয় · ${bnNum(papers.sumOf { it.questions.size })}টি MCQ",
                    fontSize = 13.sp, color = Color(0xFF475569),
                    fontFamily = NotoSansBengali
                )
            }
        }
    }
}

@Composable
private fun SubjectCard(subject: String, paper: C8Paper?, onClick: () -> Unit) {
    val idx = C8_SUBJECTS.indexOf(subject).coerceAtLeast(0)
    val (c1, c2) = YEAR_COLORS[idx % YEAR_COLORS.size]
    Card(
        modifier = Modifier.fillMaxWidth()
            .alpha(if (paper != null) 1f else 0.55f)
            .clickable(enabled = paper != null) { onClick() },
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column {
            Box(
                Modifier.fillMaxWidth().height(72.dp)
                    .background(Brush.linearGradient(listOf(c1, c2)))
            ) {
                Box(Modifier.size(64.dp).align(Alignment.TopEnd)
                    .offset(x = 20.dp, y = (-24).dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.14f)))
                Text(subject.take(1), color = Color.White, fontSize = 28.sp,
                    fontWeight = FontWeight.Bold, fontFamily = NotoSansBengali,
                    modifier = Modifier.align(Alignment.Center))
            }
            Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                Text(subject, fontSize = 17.sp, fontWeight = FontWeight.Bold,
                    color = Color(0xFF0F172A), fontFamily = NotoSansBengali,
                    maxLines = 1)
                Text(
                    if (paper == null) "সংগ্রহ বাকি"
                    else "${paper.exam} · ${bnNum(paper.questions.size)}টি MCQ",
                    fontSize = 13.sp, color = Color(0xFF475569),
                    fontFamily = NotoSansBengali, maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun HardPaper(p: C8Paper, onBack: () -> Unit) {
    val answers = remember(p.id) { mutableStateMapOf<String, String>() }
    val written = remember(p.id) { mutableStateMapOf<String, String>() }
    var submitted by remember(p.id) { mutableStateOf(false) }
    var left by remember(p.id) { mutableIntStateOf(p.timeMinutes * 60) }
    LaunchedEffect(p.id, submitted) {
        while (!submitted && left > 0) { delay(1000); left-- }
        if (left == 0) submitted = true
    }
    val passages = p.passages.associateBy { it.id }
    Column(Modifier.fillMaxSize()) {
        Header("${p.exam} ${p.year}",
            "${p.subject} · ${p.board} · সময় বাকি ${left / 3600}:${(left % 3600) / 60}:${left % 60}",
            center = true, onBack = onBack)
        LazyColumn(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            item {
                // Exam name শুধু উপরের header-এ একবার; paper-এর ভিতরে আর নয়।
                // বাকি তথ্য ছাপানো প্রশ্নপত্রের মতো মাঝখানে (center) সাজানো।
                Column(Modifier.fillMaxWidth().padding(vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(p.subject + if (p.code.isNotBlank()) " · বিষয় কোড ${p.code}" else "",
                        fontSize = 17.sp, fontWeight = FontWeight.Bold,
                        fontFamily = NotoSansBengali, textAlign = TextAlign.Center)
                    Text("সময়—${p.timeMinutes / 60} ঘণ্টা · পূর্ণমান—${p.fullMarks}",
                        fontSize = 14.sp, fontFamily = NotoSansBengali,
                        textAlign = TextAlign.Center)
                    if (p.note.isNotBlank()) Text(p.note, fontSize = 13.sp,
                        color = Color(0xFFB45309), fontFamily = NotoSansBengali,
                        textAlign = TextAlign.Center)
                }
            }
            items(p.questions) { q ->
                passages[q.passageId]?.let { PassageCard(it) }
                McqBlock(q, p.questions.indexOf(q), answers[q.id], submitted) {
                    answers[q.id] = it
                }
            }
            items(p.writing) { w ->
                Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                    Text(w.title, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                        fontFamily = NotoSansBengali)
                    Text(w.prompt, fontSize = 15.sp, fontFamily = NotoSansBengali)
                    OutlinedTextField(
                        value = written[w.title] ?: "",
                        onValueChange = { written[w.title] = it },
                        enabled = !submitted,
                        placeholder = { Text("এখানে উত্তর লেখো…", fontFamily = NotoSansBengali) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 110.dp)
                    )
                }
            }
        }
        if (!submitted) Button(onClick = { submitted = true },
            Modifier.fillMaxWidth().padding(12.dp)) {
            Text("খাতা জমা দিন (${answers.size}/${p.questions.size})",
                fontFamily = NotoSansBengali)
        } else Text(
            "MCQ Score: ${p.questions.count { answers[it.id] == it.answer }}/${p.questions.size}" +
            " · লিখিত অংশ নিজে মেলাও",
            Modifier.padding(12.dp), fontSize = 16.sp,
            fontWeight = FontWeight.Bold, fontFamily = NotoSansBengali)
    }
}
