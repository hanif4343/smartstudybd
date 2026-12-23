package com.hanif.smartstudy.ui.search

import androidx.compose.animation.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.*
import com.hanif.smartstudy.data.local.AppDatabase
import com.hanif.smartstudy.data.local.toQuestionItem
import com.hanif.smartstudy.data.model.AnswerState
import com.hanif.smartstudy.data.model.QuestionItem
import com.hanif.smartstudy.data.model.correctOptionIndex
import com.hanif.smartstudy.ui.shared.AnswerBox
import com.hanif.smartstudy.ui.shared.MathText
import com.hanif.smartstudy.ui.shared.McqOptions
import com.hanif.smartstudy.ui.shared.hasMathMarkup
import com.hanif.smartstudy.ui.shared.OrangeTech
import com.hanif.smartstudy.ui.sharevideo.ExplanationVideoSection
import com.hanif.smartstudy.ui.theme.NotoSansBengali
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private val Indigo600  = Color(0xFF4F46E5)

// ── একটা সার্চ ফলাফল: প্রশ্ন + প্রাসঙ্গিকতার স্কোর + কোথায় মিলেছে তার লেবেল ──
private data class SearchHit(
    val q: QuestionItem,
    val score: Int,
    val matchedLabels: List<String>,
    val highlightTerms: List<String>,
    // ব্যাখ্যা Private হলে সাধারণ ইউজারকে ব্যাখ্যার লেখা দেখানো যাবে না
    // (Admin হলে দেখা যাবে — বাকি অ্যাপের মতোই)
    val canShowExplanation: Boolean
)

// ── এখন আর কোনো একটা ট্যাবের ViewModel-এর সীমিত (শুধু বর্তমানে ওপেন করা subject/subTopic-এর)
// প্রশ্ন লিস্টের উপর নির্ভর করে না — সরাসরি Room cache থেকে Quiz+QBank+Study তিনটাই একসাথে
// খোঁজে। Room-এ যা কিছু একবার sync হয়েছে (অফলাইনেও থাকে), তার সবকিছুতেই সার্চ কাজ করবে —
// Home/Menu যেখান থেকেই ওপেন করা হোক না কেন, বা user কোনো subject visit না করে থাকলেও।
//
// সম্প্রসারণ (2026-12-14): প্রশ্ন/উত্তর/সব অপশন/ব্যাখ্যা/টেকনিক/বিষয়/টপিক/
// প্রশ্নপত্রের নাম/সাল/groupHeading — সব ফিল্ডে খোঁজে; একাধিক শব্দ লিখলে
// পুরো phrase + প্রতিটা শব্দ (সর্বোচ্চ ৩টা) আলাদা করে খুঁজে merge করা হয়;
// য়/য ও ড়/ঢ় রূপভেদও খোঁজা হয়; ফলাফল প্রাসঙ্গিকতা অনুযায়ী সাজানো
// (প্রশ্নে মিল > বিষয়/টপিক/প্রশ্নপত্র > উত্তর > অপশন > ব্যাখ্যা)।
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun GlobalSearchScreen(
    onBack       : () -> Unit,
    onSelect     : (QuestionItem) -> Unit = {}
) {
    val context     = LocalContext.current
    val dao         = remember { AppDatabase.getInstance(context).questionDao() }
    // ── Phase 6 ফিক্স: আগে dao.search() কোনো audience-tag ফিল্টার করত না — অন্য
    // audience group-এর প্রশ্নও ফলাফলে চলে আসতো (দেখো QuestionDao.search-এর কমেন্ট)।
    // এখন বাকি অ্যাপের মতোই session থেকে বর্তমান ইউজারের audience tag বের করে পাঠানো হয়। ──
    val session     = remember { com.hanif.smartstudy.util.SessionManager(context) }

    var query       by remember { mutableStateOf("") }
    var activeQuery by remember { mutableStateOf("") }
    var isSearching by remember { mutableStateOf(false) }
    var selectedMode by remember { mutableStateOf("সব") }
    var results      by remember { mutableStateOf<List<SearchHit>>(emptyList()) }
    val focusReq    = remember { FocusRequester() }
    val keyboard    = LocalSoftwareKeyboardController.current

    LaunchedEffect(query) {
        if (query.trim().length >= 2) {
            isSearching = true
            delay(300)
            activeQuery = query
        } else {
            isSearching = false
            activeQuery = ""
        }
    }

    LaunchedEffect(Unit) { focusReq.requestFocus() }

    // Room cache (persistent, অফলাইনেও থাকে) থেকে খোঁজে — Quiz + QBank + Study,
    // audience-tag অনুযায়ী ফিল্টার করা (দেখো উপরের কমেন্ট)
    LaunchedEffect(activeQuery) {
        if (activeQuery.trim().length < 2) {
            results = emptyList()
            isSearching = false
            return@LaunchedEffect
        }
        val found = withContext(Dispatchers.IO) {
            val user     = session.getCurrentUser()
            val isAdmin  = user?.canSwitchClass() == true
            val adminTag = if (isAdmin) session.getAdminAudienceTag() else ""
            val tag = com.hanif.smartstudy.util.AudienceFilter.audienceGroupOf(user)
                .let { if (isAdmin && adminTag.isNotBlank()) adminTag else it }

            // পুরো phrase + সর্বোচ্চ ৩টা শব্দ (token), প্রতিটার য়/য, ড়/ঢ় রূপভেদসহ
            val phrase = activeQuery.trim().replace(Regex("\\s+"), " ")
            val tokens = phrase.split(" ")
                .filter { it.length >= 2 }
                .distinctBy { it.lowercase() }
                .take(3)
            val phraseVariants = bengaliVariants(phrase)
            val tokenVariants = tokens
                .filterNot { it.equals(phrase, ignoreCase = true) }
                .map { bengaliVariants(it) }
            val allTerms = (phraseVariants + tokenVariants.flatten())
                .distinctBy { it.lowercase() }

            // merge + dedupe (sheet+id) — একই প্রশ্ন একাধিক শব্দে মিললেও একবারই আসবে
            val byKey = LinkedHashMap<String, QuestionItem>()
            for (sheet in listOf("QUIZ", "QBANK", "STUDY")) {
                for (term in allTerms) {
                    // LIKE wildcard escape — "%" বা "_" লিখলে যেন সব মিলে না যায়
                    dao.search(sheet, escapeLike(term), tag).forEach { entity ->
                        val item = entity.toQuestionItem()
                        byKey.putIfAbsent("${item.sourceSheet}|${item.id}", item)
                    }
                }
            }

            val highlightTerms = allTerms.sortedByDescending { it.length }
            byKey.values
                .map { q -> scoreHit(q, phraseVariants, tokenVariants, highlightTerms, isAdmin) }
                .filter { it.score > 0 }
                .sortedByDescending { it.score }
                .take(120)
        }
        results = found
        isSearching = false
    }

    val filtered = remember(results, selectedMode) {
        when (selectedMode) {
            "MCQ"     -> results.filter { it.q.isMcq() }
            "Written" -> results.filter { it.q.isWritten() }
            "QBank"   -> results.filter { it.q.sourceSheet == "QBank" }
            "Quiz"    -> results.filter { it.q.sourceSheet == "Quiz" }
            "Study"   -> results.filter { it.q.sourceSheet == "Study" || it.q.isStudy() }
            else      -> results
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        topBar = {
            TopAppBar(
                title = {
                    OutlinedTextField(
                        value = query, onValueChange = { query = it },
                        // ছোট placeholder — কোথায় কোথায় খোঁজা হয় তা ফাঁকা স্ক্রিনের
                        // hint chips-এ দেখানো হয়, বাক্সের ভিতরে লম্বা লেখা নয়
                        placeholder = { Text("প্রশ্ন খুঁজুন…",
                            fontFamily = NotoSansBengali, fontSize = 15.sp, maxLines = 1,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)) },
                        singleLine = true,
                        textStyle = LocalTextStyle.current.copy(
                            fontFamily = NotoSansBengali, fontSize = 15.sp),
                        leadingIcon = {
                            Icon(Icons.Default.Search, contentDescription = null,
                                tint = Indigo600, modifier = Modifier.size(21.dp))
                        },
                        modifier = Modifier.fillMaxWidth().padding(end = 4.dp).focusRequester(focusReq),
                        shape = RoundedCornerShape(28.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor   = Indigo600,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                            focusedContainerColor   = MaterialTheme.colorScheme.surface,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                            cursorColor = Indigo600
                        ),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                        trailingIcon = {
                            if (query.isNotEmpty()) IconButton(onClick = { query = ""; activeQuery = "" }) {
                                Icon(Icons.Default.Clear, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    )
                },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, null) } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
            )
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (activeQuery.trim().length >= 2) {
                // Filter chips — সংখ্যাসহ
                LazyRow(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val modes = listOf(
                        "সব" to results.size,
                        "MCQ" to results.count { it.q.isMcq() },
                        "Written" to results.count { it.q.isWritten() },
                        "QBank" to results.count { it.q.sourceSheet == "QBank" },
                        "Quiz" to results.count { it.q.sourceSheet == "Quiz" },
                        "Study" to results.count { it.q.sourceSheet == "Study" || it.q.isStudy() }
                    )
                    items(modes) { (label, count) ->
                        FilterChip(
                            selected = selectedMode == label, onClick = { selectedMode = label },
                            shape = RoundedCornerShape(50),
                            label = { Text("$label · $count", fontFamily = NotoSansBengali,
                                fontSize = 12.sp, fontWeight = FontWeight.SemiBold) },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = MaterialTheme.colorScheme.surface,
                                labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                selectedContainerColor = Indigo600,
                                selectedLabelColor = Color.White)
                        )
                    }
                }

                if (isSearching) LinearProgressIndicator(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                    color = Indigo600,
                    trackColor = Indigo600.copy(alpha = 0.15f))

                Text("${filtered.size}টি ফলাফল", fontSize = 13.sp, fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontFamily = NotoSansBengali,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 6.dp))

                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (filtered.isEmpty() && !isSearching) {
                        item {
                            Box(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 48.dp),
                                contentAlignment = Alignment.Center) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    SearchEmptyIcon()
                                    Text("\"$activeQuery\" পাওয়া যায়নি", fontFamily = NotoSansBengali,
                                        fontSize = 15.sp, fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center)
                                    Text("অন্য শব্দ দিয়ে বা বানান বদলে আবার চেষ্টা করুন",
                                        fontFamily = NotoSansBengali, fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center)
                                }
                            }
                        }
                    } else {
                        items(filtered, key = { "${it.q.sourceSheet}|${it.q.id}" }) { hit ->
                            SearchResultCard(hit, onSelect)
                        }
                    }
                }
            } else {
                Box(Modifier.fillMaxSize().padding(horizontal = 32.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        SearchEmptyIcon()
                        Text("কমপক্ষে ২টি অক্ষর লিখুন", fontFamily = NotoSansBengali,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text("নিচের যেকোনো কিছু দিয়ে খুঁজতে পারবেন",
                            fontFamily = NotoSansBengali, fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center)
                        // কোথায় কোথায় খোঁজা হয় — placeholder-এর লম্বা লেখার বদলে ছোট chips
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf("প্রশ্ন", "উত্তর", "অপশন", "ব্যাখ্যা", "বিষয়", "টপিক", "প্রশ্নপত্র")
                                .forEach { hint ->
                                    Text(hint, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                                        fontFamily = NotoSansBengali, color = Indigo600,
                                        modifier = Modifier
                                            .background(Indigo600.copy(alpha = 0.10f), RoundedCornerShape(50))
                                            .padding(horizontal = 10.dp, vertical = 5.dp))
                                }
                        }
                    }
                }
            }
        }
    }
}

// ── ফাঁকা অবস্থার আইকন: হালকা indigo গোল পটভূমিতে সার্চ আইকন (emoji নয়) ──
@Composable
private fun SearchEmptyIcon() {
    Box(
        Modifier.size(72.dp).clip(CircleShape)
            .background(Indigo600.copy(alpha = 0.10f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(Icons.Default.Search, contentDescription = null,
            tint = Indigo600, modifier = Modifier.size(34.dp))
    }
}

// ── প্রাসঙ্গিকতার স্কোর: প্রশ্নে মিল > বিষয়/টপিক/প্রশ্নপত্র > উত্তর > অপশন > ব্যাখ্যা।
// পুরো phrase মিললে শব্দ-মিলের ৩ গুণ ওজন; যত বেশি শব্দ মিলবে তত উপরে। ──
private fun scoreHit(
    q: QuestionItem,
    phraseVariants: List<String>,
    tokenVariants: List<List<String>>,
    highlightTerms: List<String>,
    isAdmin: Boolean
): SearchHit {
    val canShowExplanation = q.explanationIsPublic || isAdmin
    // (লেবেল, ফিল্ডের লেখাগুলো, ওজন) — লেবেলের ক্রমই কার্ডে দেখানোর ক্রম
    val fields: List<Triple<String, List<String>, Int>> = listOf(
        Triple("প্রশ্নে", listOf(q.question, q.groupHeading), 100),
        Triple("বিষয়ে", listOf(q.subject), 80),
        Triple("টপিকে", listOf(q.subTopic), 80),
        Triple("প্রশ্নপত্রে", listOf(q.examName, q.year), 80),
        Triple("উত্তরে", listOf(q.answer), 60),
        Triple("অপশনে", listOf(q.optionA, q.optionB, q.optionC, q.optionD), 40),
        // Private ব্যাখ্যা সাধারণ ইউজারের স্কোর/লেবেলেও আসবে না (লেখা ফাঁস ঠেকাতে)
        Triple("ব্যাখ্যায়", listOf(if (canShowExplanation) q.explanation else "", q.technique), 20)
    )
    fun matches(variants: List<String>, texts: List<String>): Boolean =
        variants.any { v -> texts.any { it.isNotBlank() && it.contains(v, ignoreCase = true) } }

    var score = 0
    val labels = mutableListOf<String>()
    for ((label, texts, weight) in fields) {
        var fieldScore = 0
        if (matches(phraseVariants, texts)) fieldScore += weight * 3
        tokenVariants.forEach { variants ->
            if (matches(variants, texts)) fieldScore += weight
        }
        if (fieldScore > 0) {
            score += fieldScore
            labels.add(label)
        }
    }
    // কয়টা আলাদা শব্দ কোথাও না কোথাও মিলেছে — বেশি শব্দ মিললে বেশি প্রাসঙ্গিক
    val allTexts = fields.flatMap { it.second }
    score += tokenVariants.count { matches(it, allTexts) } * 15
    return SearchHit(q, score, labels, highlightTerms, canShowExplanation)
}

// ── LIKE wildcard escape: \ % _ — DAO-র ESCAPE '\' এর সাথে মিলিয়ে ──
private fun escapeLike(term: String): String =
    term.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")

// ── য়/য ও ড়/ঢ় রূপভেদ: ডেটায় এক রূপ, খোঁজায় আরেক রূপ থাকলে যেন মিলে যায়।
// composed (য়) ও decomposed (য+়) দুটো রূপই ধরা হয়; সর্বোচ্চ ৮টা variant। ──
private fun bengaliVariants(term: String): List<String> {
    val transforms: List<(String) -> String> = listOf(
        { it.replace("য\u09BC", "য়").replace("ড\u09BC", "ড়").replace("ঢ\u09BC", "ঢ়") },
        { it.replace("য়", "য") },
        { it.replace(Regex("য(?!\u09BC)"), "য়") },
        { it.replace("ড়", "ঢ়") },
        { it.replace("ঢ়", "ড়") },
        { it.replace("য়", "য\u09BC").replace("ড়", "ড\u09BC").replace("ঢ়", "ঢ\u09BC") }
    )
    val seen = LinkedHashSet<String>()
    val queue = java.util.ArrayDeque<String>()
    seen.add(term); queue.add(term)
    while (queue.isNotEmpty() && seen.size < 8) {
        val current = queue.pollFirst()
        for (transform in transforms) {
            val next = transform(current)
            if (next != current && seen.add(next)) {
                queue.add(next)
                if (seen.size >= 8) break
            }
        }
    }
    return seen.toList()
}

// ── এই কার্ডটা এখন McqOptions/AnswerBox — অ্যাপের বাকি জায়গায় (Quiz/QBank/Study কার্ডে)
// যেই কম্পোনেন্টগুলো দিয়ে MCQ/Written প্রশ্ন দেখানো হয় — সেগুলোই সরাসরি reuse করে।
// কার্ডে চাপলে expand হয়: পুরো ব্যাখ্যা + ট্যাগ-মেলা ভিডিও (ExplanationVideoSection),
// যাতে সার্চ থেকেও ভিডিও দেখা যায়।
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SearchResultCard(hit: SearchHit, onClick: (QuestionItem) -> Unit) {
    val q = hit.q
    var expanded by remember(q.sourceSheet, q.id) { mutableStateOf(false) }
    // MCQ হলে সঠিক অপশনটা আগে থেকেই "reveal" করা অবস্থায় দেখানো হয় (McqOptions একই রঙ/স্টাইলে
    // সঠিক উত্তর সবুজ করে দেখাবে, ঠিক Quiz/QBank কার্ডে উত্তর দেওয়ার পর যেমন দেখায়)
    val revealedItem = remember(q.sourceSheet, q.id) {
        if (q.isMcq()) {
            val correctOpt = q.correctOptionIndex()
            if (correctOpt > 0) q.copy(answerState = AnswerState.McqSelected(correctOpt, true)) else q
        } else q
    }
    val terms = hit.highlightTerms
    val answerMatched = "উত্তরে" in hit.matchedLabels
    val explanationMatched = "ব্যাখ্যায়" in hit.matchedLabels

    Card(
        modifier  = Modifier.fillMaxWidth().clickable { expanded = !expanded },
        shape     = RoundedCornerShape(20.dp),
        colors    = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border    = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        elevation = CardDefaults.cardElevation(1.dp)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // উপরে: source badge (QBank/Quiz/Study) + MCQ/Written + বিষয়/টপিক chip
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val sourceColor = when (q.sourceSheet) {
                    "QBank" -> Color(0xFF7C3AED)
                    "Quiz"  -> Color(0xFF059669)
                    "Study" -> Color(0xFF2563EB)
                    else    -> Color(0xFF64748B)
                }
                if (q.sourceSheet.isNotBlank()) {
                    Text(q.sourceSheet, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = Color.White,
                        modifier = Modifier.background(sourceColor, RoundedCornerShape(50))
                            .padding(horizontal = 9.dp, vertical = 4.dp))
                }
                when {
                    q.isWritten() -> Text("Written", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = OrangeTech,
                        modifier = Modifier.background(OrangeTech.copy(alpha = 0.15f), RoundedCornerShape(50)).padding(horizontal = 9.dp, vertical = 4.dp))
                    q.isStudy() -> Text("Study", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF2563EB),
                        modifier = Modifier.background(Color(0xFFDBEAFE), RoundedCornerShape(50)).padding(horizontal = 9.dp, vertical = 4.dp))
                    else -> Text("MCQ", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = Indigo600,
                        modifier = Modifier.background(Indigo600.copy(alpha = 0.12f), RoundedCornerShape(50)).padding(horizontal = 9.dp, vertical = 4.dp))
                }
                if (q.subject.isNotBlank()) Text(q.subject, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold, fontFamily = NotoSansBengali,
                    modifier = Modifier.background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(50)).padding(horizontal = 9.dp, vertical = 4.dp))
                if (q.subTopic.isNotBlank()) Text(q.subTopic, fontSize = 10.sp, color = Indigo600, fontWeight = FontWeight.Bold,
                    fontFamily = NotoSansBengali, modifier = Modifier.background(Indigo600.copy(alpha = 0.12f), RoundedCornerShape(50)).padding(horizontal = 9.dp, vertical = 4.dp))
            }

            // প্রশ্নপত্র লাইন (থাকলে)
            val paperLine = listOf(q.examName, q.year).filter { it.isNotBlank() }.joinToString(" · ")
            if (paperLine.isNotBlank()) {
                Row(verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Icon(Icons.Default.Description, contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp))
                    Text(paperLine, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                        fontFamily = NotoSansBengali,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            // কোথায় মিলেছে
            if (hit.matchedLabels.isNotEmpty()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .background(Color(0xFF059669).copy(alpha = 0.10f), RoundedCornerShape(50))
                        .padding(horizontal = 9.dp, vertical = 4.dp)
                ) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null,
                        tint = Color(0xFF059669), modifier = Modifier.size(13.dp))
                    Text("মিলেছে: ${hit.matchedLabels.joinToString(", ")}",
                        fontSize = 11.sp, fontWeight = FontWeight.Bold,
                        fontFamily = NotoSansBengali, color = Color(0xFF059669))
                }
            }

            // ভগ্নাংশ/গণিত থাকলে MathText (লব উপরে, দাগ, হর নিচে) + হলুদ highlight দুটোই;
            // না থাকলে আগের plain highlight হুবহু
            if (q.groupHeading.isNotBlank()) {
                if (hasMathMarkup(q.groupHeading)) {
                    MathText(q.groupHeading, fontSize = 13.sp, lineHeight = 19.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        highlightTerms = terms,
                        maxLines = if (expanded) Int.MAX_VALUE else 2, overflow = TextOverflow.Ellipsis)
                } else {
                    Text(highlightText(q.groupHeading, terms), fontSize = 13.sp, lineHeight = 19.sp,
                        fontWeight = FontWeight.ExtraBold, fontFamily = NotoSansBengali,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = if (expanded) Int.MAX_VALUE else 2, overflow = TextOverflow.Ellipsis)
                }
            }

            if (hasMathMarkup(q.question)) {
                MathText(q.question, fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface, highlightTerms = terms,
                    maxLines = if (expanded) Int.MAX_VALUE else 3, overflow = TextOverflow.Ellipsis)
            } else {
                Text(highlightText(q.question, terms), fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface, fontFamily = NotoSansBengali,
                    maxLines = if (expanded) Int.MAX_VALUE else 3, overflow = TextOverflow.Ellipsis)
            }

            when {
                // MCQ — বাকি অ্যাপের মতোই McqOptions (A/B/C/D), সঠিকটা সবুজ করে দেখানো
                q.isMcq() -> {
                    McqOptions(item = revealedItem, onAnswer = {})
                    // উত্তরে মিললে উত্তরটা highlight করে আলাদা দেখানো
                    if (answerMatched && q.answer.isNotBlank()) {
                        HighlightBox("✅ উত্তর", q.answer, terms)
                    }
                }
                // Written/Study — উত্তরে মিললে highlight, নাহলে বাকি অ্যাপের AnswerBox
                q.answer.isNotBlank() -> {
                    if (answerMatched) HighlightBox("✅ উত্তর", q.answer, terms)
                    else AnswerBox(text = q.answer)
                }
                q.explanation.isNotBlank() && hit.canShowExplanation ->
                    HighlightBox("ব্যাখ্যা", q.explanation, terms)
                else -> {}
            }

            // ব্যাখ্যা/টেকনিকে মিললে মিলের অংশটা highlight করে ছোট করে দেখানো
            // (expand করলে নিচে পুরোটা আসে, তখন এই ছোট অংশটা আর দরকার নেই)
            if (!expanded && explanationMatched) {
                val snippetSource = when {
                    hit.canShowExplanation && q.explanation.isNotBlank() &&
                        terms.any { q.explanation.contains(it, ignoreCase = true) } ->
                        "ব্যাখ্যা থেকে" to q.explanation
                    q.technique.isNotBlank() &&
                        terms.any { q.technique.contains(it, ignoreCase = true) } ->
                        "টেকনিক থেকে" to q.technique
                    else -> null
                }
                snippetSource?.let { (label, text) ->
                    HighlightBox(label, excerptAround(text, terms), terms)
                }
            }

            // expand: পুরো ব্যাখ্যা + টেকনিক + ট্যাগ-মেলা ভিডিও
            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (q.explanation.isNotBlank() && hit.canShowExplanation) {
                        HighlightBox("ব্যাখ্যা", q.explanation, terms)
                    }
                    if (q.technique.isNotBlank()) {
                        HighlightBox("মনে রাখার টেকনিক", q.technique, terms)
                    }
                    ExplanationVideoSection(q.question, q.groupHeading, q.subject)
                }
            }

            Box(Modifier.fillMaxWidth().height(1.dp)
                .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier
                        .background(Indigo600.copy(alpha = 0.08f), RoundedCornerShape(50))
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        if (expanded) "বন্ধ করতে চাপুন" else "ব্যাখ্যা ও ভিডিও দেখতে চাপুন",
                        fontSize = 12.sp, fontWeight = FontWeight.Bold,
                        fontFamily = NotoSansBengali, color = Indigo600
                    )
                    Icon(
                        if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null, tint = Indigo600,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
        }
    }
}

// ── highlight করা লেখার বক্স (উত্তর/ব্যাখ্যা/টেকনিক) ──
@Composable
private fun HighlightBox(label: String, text: String, terms: List<String>) {
    Column(
        Modifier.fillMaxWidth()
            .background(Indigo600.copy(alpha = 0.05f), RoundedCornerShape(14.dp))
            .border(1.dp, Indigo600.copy(alpha = 0.16f), RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Text(label, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold,
            fontFamily = NotoSansBengali, color = Indigo600)
        if (hasMathMarkup(text)) {
            MathText(text, fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurface,
                lineHeight = 20.sp, highlightTerms = terms)
        } else {
            Text(highlightText(text, terms), fontSize = 13.sp,
                fontFamily = NotoSansBengali, color = MaterialTheme.colorScheme.onSurface,
                lineHeight = 20.sp)
        }
    }
}

// ── মিলের জায়গা ঘিরে ছোট অংশ (লম্বা ব্যাখ্যার পুরোটা collapsed কার্ডে নয়) ──
private fun excerptAround(text: String, terms: List<String>): String {
    val lower = text.lowercase()
    var bestIdx = -1
    var bestLen = 0
    for (term in terms) {
        val idx = lower.indexOf(term.lowercase())
        if (idx >= 0 && (bestIdx < 0 || idx < bestIdx)) {
            bestIdx = idx
            bestLen = term.length
        }
    }
    if (bestIdx < 0) return text.take(220)
    val start = (bestIdx - 70).coerceAtLeast(0)
    val end = (bestIdx + bestLen + 130).coerceAtMost(text.length)
    return (if (start > 0) "…" else "") + text.substring(start, end) +
        (if (end < text.length) "…" else "")
}

// ── সব search term (phrase + শব্দ + রূপভেদ) highlight — আগের এক-শব্দের মতোই হলুদ ──
private fun highlightText(text: String, terms: List<String>): AnnotatedString =
    buildAnnotatedString {
        val usable = terms.filter { it.isNotBlank() }
        if (text.isBlank() || usable.isEmpty()) { append(text); return@buildAnnotatedString }
        val lower = text.lowercase()
        var start = 0
        while (start < text.length) {
            var bestIdx = -1
            var bestTerm = ""
            for (term in usable) {
                val idx = lower.indexOf(term.lowercase(), start)
                if (idx >= 0 && (bestIdx < 0 || idx < bestIdx ||
                        (idx == bestIdx && term.length > bestTerm.length))) {
                    bestIdx = idx
                    bestTerm = term
                }
            }
            if (bestIdx < 0) { append(text.substring(start)); break }
            append(text.substring(start, bestIdx))
            withStyle(
                SpanStyle(
                    background = Color(0xFFFEF9C3),
                    color = Color(0xFF111827),
                    fontWeight = FontWeight.ExtraBold
                )
            ) { append(text.substring(bestIdx, bestIdx + bestTerm.length)) }
            start = bestIdx + bestTerm.length
        }
    }
