package com.hanif.smartstudy.ui.class8

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
private fun Header(title: String, sub: String, onBack: (() -> Unit)?) {
    Column(Modifier.fillMaxWidth().background(Teal600).padding(16.dp)) {
        Row {
            if (onBack != null) Text("←  ", color = Color.White, fontSize = 20.sp,
                modifier = Modifier.clickable { onBack() })
            Text(title, color = Color.White, fontSize = 20.sp,
                fontWeight = FontWeight.Bold, fontFamily = NotoSansBengali)
        }
        if (sub.isNotBlank()) Text(sub, color = Color.White, fontSize = 13.sp,
            fontFamily = NotoSansBengali)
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
        if (open) Text(p.text, fontSize = 15.sp, fontFamily = NotoSansBengali)
    }
}

@Composable
private fun McqBlock(
    q: C8Question, index: Int, selected: String?, submitted: Boolean,
    onSelect: (String) -> Unit
) {
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Text("${index + 1}. ${q.question}", fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold, fontFamily = NotoSansBengali)
        q.options.forEachIndexed { i, opt ->
            val label = listOf("ক", "খ", "গ", "ঘ").getOrElse(i) { "${i + 1}" }
            val bg = when {
                submitted && opt == q.answer -> Color(0xFFD1FAE5)
                submitted && opt == selected -> Color(0xFFFEE2E2)
                opt == selected -> Color(0xFFCCFBF1)
                else -> Color.Transparent
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)
                .background(bg, RoundedCornerShape(8.dp))
                .border(1.dp, Color(0xFFCBD5E1), RoundedCornerShape(8.dp))
                .clickable(enabled = !submitted) { onSelect(opt) }
                .padding(10.dp)) {
                Text("($label) $opt", fontSize = 15.sp, fontFamily = NotoSansBengali)
            }
        }
        if (submitted && q.explanation.isNotBlank())
            Text("ব্যাখ্যা: ${q.explanation}", fontSize = 14.sp,
                color = Color(0xFF334155), fontFamily = NotoSansBengali)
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
            Header("Quiz — Class 8", "সব MCQ topic-by-topic (${all.size}টি প্রশ্ন)", null)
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
            Header("$year", "বিষয় বেছে নিন") { year = null }
            LazyColumn(Modifier.fillMaxSize().padding(12.dp)) {
                items(papers.filter { it.year == year }) { p ->
                    Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)
                        .clickable { paper = p }) {
                        Column(Modifier.padding(14.dp)) {
                            Text(p.subject, fontSize = 17.sp, fontWeight = FontWeight.Bold,
                                fontFamily = NotoSansBengali)
                            Text("${p.exam} · ${p.board} · ${p.questions.size}টি MCQ",
                                fontSize = 13.sp, fontFamily = NotoSansBengali)
                        }
                    }
                }
            }
        }
        else -> Column(Modifier.fillMaxSize()) {
            Header("প্রশ্ন ব্যাংক — Class 8", "সাল বেছে নিন", null)
            // JSC 2010-2019 + জুনিয়র বৃত্তি 2025-2026; সংগ্রহ যেখানে আছে সেখানে
            // প্রশ্নসংখ্যা, বাকিতে "সংগ্রহ বাকি" — অনুমানে ভরা নয়।
            val years = (2026 downTo 2025) + (2019 downTo 2010)
            LazyColumn(Modifier.fillMaxSize().padding(12.dp)) {
                items(years.toList()) { y ->
                    val ps = papers.filter { it.year == y }
                    Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)
                        .clickable(enabled = ps.isNotEmpty()) { year = y }) {
                        Column(Modifier.padding(14.dp)) {
                            Text("$y" + if (y >= 2025) " — জুনিয়র বৃত্তি" else " — JSC",
                                fontSize = 17.sp, fontWeight = FontWeight.Bold,
                                fontFamily = NotoSansBengali)
                            Text(if (ps.isEmpty()) "সংগ্রহ বাকি"
                                 else ps.joinToString { "${it.subject} (${it.questions.size})" },
                                fontSize = 13.sp, fontFamily = NotoSansBengali)
                        }
                    }
                }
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
            onBack)
        LazyColumn(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            item {
                Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                    Text(p.exam + ", " + p.year, fontSize = 18.sp,
                        fontWeight = FontWeight.Bold, fontFamily = NotoSansBengali)
                    Text(p.subject + if (p.code.isNotBlank()) " · বিষয় কোড ${p.code}" else "",
                        fontSize = 16.sp, fontFamily = NotoSansBengali)
                    Text("সময়—${p.timeMinutes / 60} ঘণ্টা · পূর্ণমান—${p.fullMarks}",
                        fontSize = 14.sp, fontFamily = NotoSansBengali)
                    if (p.note.isNotBlank()) Text(p.note, fontSize = 13.sp,
                        color = Color(0xFFB45309), fontFamily = NotoSansBengali)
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
