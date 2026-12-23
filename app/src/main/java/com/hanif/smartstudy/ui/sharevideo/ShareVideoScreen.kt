package com.hanif.smartstudy.ui.sharevideo

import android.webkit.WebView
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.hanif.smartstudy.ui.theme.NotoSansBengali
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.hanif.smartstudy.data.local.TeacherVideoStore
import com.hanif.smartstudy.data.local.AppDatabase
import com.hanif.smartstudy.data.repository.ContentRepository
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hanif.smartstudy.viewmodel.StudyVideoViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Study সেকশন — শিক্ষকের ভিডিওর আলাদা জায়গা (ডেমো ডিজাইন অনুযায়ী)।
 * বিষয় কার্ড আইকনসহ গ্রিড → টপিক তালিকা → ভিডিও কার্ড (কভার ছবিসহ, নতুন উপরে)।
 * কার্ডে চাপলে অ্যাপের ভেতরেই পরিষ্কার portrait প্লেয়ারে ভিডিও চলবে,
 * প্লেয়ার থেকে pause করে আবার কভার ফ্রেমও ধরা যায়।
 * Share ফর্মে ভিডিও প্রিভিউ চলে — অংক স্পষ্ট জায়গায় pause করে
 * "এই ফ্রেমটা কভার করো" ট্যাপ করলেই সেই ফ্রেম কার্ডের কভার; নাম ঐচ্ছিক।
 */

private suspend fun topicsOf(context: android.content.Context, subject: String): List<String> =
    (TeacherVideoStore.loadCustomTopics(context).filter { it.subjectName == subject }.map { it.topicName } +
        TeacherVideoStore.loadVideos(context).filter { it.subjectName == subject }.map { it.topicName })
        .filter { it.isNotBlank() }.distinct().sorted()

/** বিষয়ের আইকন ও রঙ — Quiz-এর মতো চেনা যায় এমনভাবে। */
private fun subjectStyle(name: String): Pair<String, Color> = when {
    name.contains("গণিত") || name.contains("Math", true) -> "➗" to Color(0xFF2563EB)
    name.contains("বাংলা") -> "📚" to Color(0xFF059669)
    name.contains("English", true) || name.contains("ইংরেজি") -> "🔤" to Color(0xFF7C3AED)
    name.contains("সাধারণ জ্ঞান") || name.contains("GK", true) -> "🌍" to Color(0xFFD97706)
    name.contains("বিজ্ঞান") -> "🔬" to Color(0xFF0891B2)
    name.contains("কম্পিউটার") || name.contains("Computer", true) || name.contains("ICT", true) ->
        "💻" to Color(0xFF4F46E5)
    name.contains("বাংলাদেশ") -> "🇧🇩" to Color(0xFF16A34A)
    name.contains("আন্তর্জাতিক") -> "🌐" to Color(0xFF0284C7)
    else -> "📖" to Color(0xFF0F766E)
}


/** মালিকের নির্দিষ্ট ১১ বিষয় — ভিডিও না থাকলেও Share/Edit-এ সবসময় দেখাবে */
private val fixedVideoSubjects = listOf(
    "বাংলা সাহিত্য", "বাংলা ব্যাকরণ", "English literature", "English grammar",
    "পাটিগণিত", "বীজগণিত", "জ্যামিতি", "বাংলাদেশ বিষয়াবলী",
    "আন্তর্জাতিক বিষয়াবলী", "কম্পিউটার", "সাধারণ জ্ঞান"
)

private fun normNameKey(name: String): String =
    name.trim().lowercase().replace("য\u09bc", "য়").replace(" ", "")

/**
 * Share/Edit দুই জায়গাতেই সব বিষয় + সব টপিক (2026-12-16 ফিক্স)।
 * আগে Edit-এ শুধু ফোনে ভিডিও-থাকা বিষয়/টপিক আসত, আর Share-এ শুধু
 * Quiz-এর নাম হুবহু মিললেই টপিক আসত — তাই অনেক বিষয়/টপিক বাদ পড়ত।
 * এখন: নির্দিষ্ট ১১ বিষয় + Quiz/QBank-এর সব বিষয় + লোকাল বিষয় একসাথে,
 * একই বিষয়ের নামের রূপভেদ (English Grammar/grammar জাতীয়) একটাই,
 * আর টপিক সব রূপভেদের নাম ধরে Quiz+QBank+লোকাল থেকে একসাথে।
 */
private suspend fun loadAllSubjectsAndTopics(
    context: android.content.Context,
    extraSubjects: List<String> = emptyList(),
    extraTopics: Map<String, List<String>> = emptyMap()
): Pair<List<String>, Map<String, List<String>>> {
    val repo = ContentRepository(context.applicationContext)
    val refSubjects = listOf("Quiz", "QBank").flatMap { sheet ->
        runCatching { repo.getRoomSubjectsRefBySheet(sheet) }.getOrDefault(emptyList())
    }
    val questionNames = listOf("Quiz", "QBank").flatMap { sheet ->
        runCatching { repo.getRoomQuestionSubjects(sheet) }.getOrDefault(emptyList())
    }
    val localNames = runCatching { TeacherVideoStore.loadSubjects(context) }
        .getOrDefault(emptyList())
    // দেখানো নাম বাছাই: আগে থেকে থাকা নামই জেতে (ভিডিওর বিষয় ভাগ হবে না),
    // নির্দিষ্ট ১১-র যেটা নেই শুধু সেটাই যোগ হয়
    val displayByKey = linkedMapOf<String, String>()
    fun subjectKey(name: String): String {
        val prio = TeacherVideoStore.subjectOrderPriority(name)
        return if (prio < 100) "bucket:$prio" else "name:" + normNameKey(name)
    }
    (extraSubjects + localNames + refSubjects.map { it.name } + questionNames +
        fixedVideoSubjects)
        .map { it.trim() }.filter { it.isNotBlank() }
        .forEach { name -> val k = subjectKey(name); if (k !in displayByKey) displayByKey[k] = name }
    val subjects = TeacherVideoStore.sortedSubjects(displayByKey.values.toList())
    // প্রতি দেখানো বিষয়ের সব নাম-রূপভেদ
    val variantsBySubject = subjects.associateWith { display ->
        (listOf(display) + refSubjects.map { it.name } + questionNames + localNames +
            extraSubjects)
            .map { it.trim() }.filter { it.isNotBlank() }
            .filter { subjectKey(it) == subjectKey(display) }.distinct()
    }
    val bySubject = mutableMapOf<String, List<String>>()
    for (subject in subjects) {
        val variants = variantsBySubject[subject].orEmpty()
        val topics = mutableListOf<String>()
        for (ent in refSubjects.filter { it.name.trim() in variants }) {
            topics.addAll(runCatching { repo.getRoomTopicsForSubject(ent.subjectId) }
                .getOrDefault(emptyList()).map { it.name })
        }
        for (variant in variants) {
            for (sheet in listOf("Quiz", "QBank")) {
                topics.addAll(runCatching { repo.getRoomQuestionSubTopics(sheet, variant) }
                    .getOrDefault(emptyList()))
            }
            topics.addAll(topicsOf(context, variant))
            topics.addAll(extraTopics[variant].orEmpty())
        }
        val seen = HashSet<String>()
        bySubject[subject] = topics.map { it.trim() }.filter { it.isNotBlank() }
            .filter { seen.add(normNameKey(it)) }.sorted()
    }
    return subjects to bySubject
}

private fun isNew(createdAt: Long): Boolean =
    createdAt > 0 && System.currentTimeMillis() - createdAt < 7L * 24 * 3600 * 1000

@Composable
private fun NewBadge() {
    Box(
        Modifier.clip(RoundedCornerShape(6.dp)).background(Color(0xFFDC2626))
            .padding(horizontal = 7.dp, vertical = 2.dp)
    ) { Text("নতুন", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
}

private val studyPalette = listOf(
    Color(0xFF2563EB), Color(0xFF059669), Color(0xFF7C3AED), Color(0xFFD97706),
    Color(0xFF0891B2), Color(0xFFDB2777), Color(0xFF4F46E5), Color(0xFF16A34A)
)

/**
 * Study সেকশন — Quiz/QBank-এর মতো রঙিন স্মার্ট ডিজাইন:
 * গ্র্যাডিয়েন্ট হেডার, বিষয় ৩-কলাম রঙিন কার্ড-গ্রিড, টপিক ২-কলাম কার্ড।
 * ভিডিওতে ঢুকলে ফুলস্ক্রিন অটো-প্লে; একই টপিকের পরের ভিডিওতে যেতে
 * Reels-এর মতো swipe up (VerticalPager) — নিচ থেকে পরেরটা আসে।
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun StudyVideoScreen(
    vm: StudyVideoViewModel = viewModel()
) {
    val state by vm.state.collectAsState()
    val selectedSubject by vm.selectedSubject.collectAsState()
    val selectedTopic by vm.selectedTopic.collectAsState()
    var newSubject by remember { mutableStateOf("") }
    var newTopic by remember { mutableStateOf("") }
    var playingIndex by remember { mutableStateOf<Int?>(null) }
    // কার্ডে ✕ নেই (মালিকের নির্দেশ) — মুছতে কার্ড long-press, তারপর নিশ্চিতকরণ
    var pendingDelete by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }
    // কার্ডের ডান-উপরে edit icon — চাপলে এডিট স্ক্রিন (2026-12-16)
    var editingVideo by remember { mutableStateOf<TeacherVideoStore.Video?>(null) }

    val subjects = state.subjects
    val topics = selectedSubject?.let { state.topicsBySubject[it] } ?: emptyList()
    val videos = if (selectedSubject != null && selectedTopic != null)
        state.allVideos.filter { it.subjectName == selectedSubject && it.topicName == selectedTopic }
    else emptyList()

    // ── Reels-ধাঁচের ফুলস্ক্রিন প্লেয়ার: swipe up = পরের ভিডিও ──
    val startIndex = playingIndex
    if (startIndex != null && videos.isNotEmpty()) {
        val pagerState = rememberPagerState(
            initialPage = startIndex.coerceIn(0, videos.lastIndex)
        ) { videos.size }
        // পরের/আগের ভিডিও আগেই preload (pause অবস্থায়) — swipe করলেই চলবে,
        // লোডের অপেক্ষা নয়। canonical URL-ও ব্যাকগ্রাউন্ডে তৈরি রাখা হয়।
        val pagerContext = LocalContext.current
        LaunchedEffect(pagerState.currentPage, videos) {
            val i = pagerState.currentPage
            listOf(i + 1, i - 1, i + 2).forEach { j ->
                videos.getOrNull(j)?.let { prewarmVideoUrl(it.url, pagerContext) }
            }
        }
        VerticalPager(
            state = pagerState, modifier = Modifier.fillMaxSize(),
            beyondViewportPageCount = 1
        ) { page ->
            val v = videos[page]
            // Study থেকে দেখার সময় cover setting আসবে না — কভার শুধু
            // Share/সেভ স্ক্রিনে বসানো যায় (মালিকের নির্দেশ 2026-12-14)
            val pagerCtx = LocalContext.current
            val isAdmin = remember {
                runCatching {
                    com.hanif.smartstudy.util.SessionManager(pagerCtx)
                        .getCurrentUser()?.isAdmin() == true
                }.getOrDefault(false)
            }
            InAppVideoPlayer(
                title = v.title.ifBlank { v.topicName }, url = v.url,
                onClose = { playingIndex = null; vm.refresh() },
                isAdmin = isAdmin,
                onDeleteVideo = { vm.deleteVideo(v.id); playingIndex = null; vm.refresh() },
                active = page == pagerState.currentPage,
                pageLabel = if (videos.size > 1) "${page + 1} / ${videos.size}  ⬆" else null
            )
        }
        return
    }

    editingVideo?.let { video ->
        EditVideoScreen(
            video = video,
            subjects = subjects,
            topicsBySubject = state.topicsBySubject,
            onClose = { editingVideo = null },
            onSaved = { subject, topic ->
                editingVideo = null
                vm.selectSubject(subject)
                vm.selectTopic(topic)
                vm.refresh()
            }
        )
        return
    }

    BackHandler(enabled = selectedTopic != null || selectedSubject != null) { vm.back() }

    pendingDelete?.let { (label, action) ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("মুছে ফেলবেন?", fontFamily = NotoSansBengali, fontWeight = FontWeight.Bold) },
            text = { Text("\"$label\" মুছে ফেলা হবে।", fontFamily = NotoSansBengali) },
            confirmButton = {
                TextButton(onClick = { action(); pendingDelete = null }) {
                    Text("মুছুন", color = Color(0xFFDC2626), fontFamily = NotoSansBengali)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("না", fontFamily = NotoSansBengali) }
            }
        )
    }

    Column(Modifier.fillMaxSize()) {
        // ── গ্র্যাডিয়েন্ট হেডার ──
        Box(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF4F46E5), Color(0xFF0891B2))))
                .padding(18.dp)
        ) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (selectedSubject != null) {
                        Text(
                            "←", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.22f))
                                .clickable { vm.back() }
                                .padding(horizontal = 11.dp, vertical = 4.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            when {
                                selectedTopic != null -> "🎬 $selectedTopic"
                                selectedSubject != null -> "📖 $selectedSubject"
                                else -> "📖 Study — শিক্ষকের ভিডিও"
                            },
                            color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold,
                            fontFamily = NotoSansBengali, maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            when {
                                selectedTopic != null ->
                                    "$selectedSubject · ${videos.size}টি ভিডিও · ভিডিওতে ঢুকে swipe up করলেই পরেরটা"
                                selectedSubject != null -> "${topics.size}টি টপিক বাছুন"
                                else -> "${subjects.size}টি বিষয় · ${state.allVideos.size}টি ভিডিও সেভ করা আছে"
                            },
                            color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp,
                            fontFamily = NotoSansBengali, maxLines = 2
                        )
                    }
                }
            }
        }

        when {
            selectedTopic != null -> {
                if (videos.isEmpty()) StudyEmptyCard("এই টপিকে এখনো ভিডিও নেই।\nFacebook থেকে ভিডিও Share করে এখানে সেভ করুন।")
                LazyColumn(
                    Modifier.weight(1f).padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    items(videos.withIndex().toList()) { (idx, v) ->
                        VideoCard(v, onPlay = { playingIndex = idx },
                            onEdit = { editingVideo = v })
                    }
                }
            }
            selectedSubject != null -> {
                if (topics.isEmpty()) StudyEmptyCard("এই বিষয়ে এখনো টপিক নেই — নিচে যোগ করুন।")
                LazyColumn(
                    Modifier.weight(1f).padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    items(topics.chunked(2)) { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            row.forEach { topic ->
                                val count = state.allVideos.count {
                                    it.subjectName == selectedSubject && it.topicName == topic
                                }
                                val color = studyPalette[
                                    (topics.indexOf(topic)).mod(studyPalette.size)
                                ]
                                Box(Modifier.weight(1f)) {
                                    StudyTopicCard(
                                        topic = topic, videoCount = count, color = color,
                                        onClick = { vm.selectTopic(topic) },
                                        onDelete = { pendingDelete = topic to { vm.deleteTopic(selectedSubject!!, topic) } }
                                    )
                                }
                            }
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(newTopic, { newTopic = it }, label = { Text("নতুন টপিক") },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f), singleLine = true)
                    Button(enabled = newTopic.isNotBlank(), onClick = {
                        vm.addTopic(selectedSubject!!, newTopic.trim())
                        newTopic = ""
                    }, modifier = Modifier.padding(top = 8.dp)) { Text("যোগ করুন") }
                }
            }
            else -> {
                if (subjects.isEmpty()) StudyEmptyCard("এখনো কোনো বিষয় নেই — নিচে প্রথম বিষয় যোগ করুন।\nঅথবা Facebook থেকে ভিডিও Share করুন।")
                LazyColumn(
                    Modifier.weight(1f).padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    items(subjects.chunked(3)) { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            row.forEach { subject ->
                                val topicCount = state.topicsBySubject[subject]?.size ?: 0
                                val videoCount = state.allVideos.count { it.subjectName == subject }
                                Box(Modifier.weight(1f)) {
                                    StudySubjectCard(
                                        subject = subject,
                                        subtitle = "$topicCount টপিক · $videoCount ভিডিও",
                                        onClick = { vm.selectSubject(subject) },
                                        onDelete = { pendingDelete = subject to { vm.deleteSubject(subject) } }
                                    )
                                }
                            }
                            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(newSubject, { newSubject = it }, label = { Text("নতুন বিষয়") },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f), singleLine = true)
                    Button(enabled = newSubject.isNotBlank(), onClick = {
                        vm.addSubject(newSubject.trim())
                        newSubject = ""
                    }, modifier = Modifier.padding(top = 8.dp)) { Text("যোগ করুন") }
                }
            }
        }
    }
}

@Composable
private fun StudyEmptyCard(text: String) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        ),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Text(
            text, fontSize = 14.sp, fontFamily = NotoSansBengali,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(18.dp)
        )
    }
}

/** বিষয়ের রঙিন কার্ড — Quiz-এর subject কার্ডের ধাঁচে আইকন-বৃত্ত + নাম + সংখ্যা। */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun StudySubjectCard(
    subject: String, subtitle: String,
    onClick: () -> Unit, onDelete: () -> Unit
) {
    val (icon, color) = subjectStyle(subject)
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = color.copy(alpha = 0.10f)),
        border = androidx.compose.foundation.BorderStroke(1.dp, color.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth().height(118.dp)
            .combinedClickable(onClick = onClick, onLongClick = onDelete)
    ) {
        Box(Modifier.fillMaxSize()) {
            Column(
                Modifier.fillMaxSize().padding(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Box(
                    Modifier.size(44.dp).clip(CircleShape)
                        .background(Brush.linearGradient(listOf(color, color.copy(alpha = 0.65f)))),
                    contentAlignment = Alignment.Center
                ) { Text(icon, fontSize = 21.sp) }
                Spacer(Modifier.height(7.dp))
                Text(
                    subject, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold,
                    fontFamily = NotoSansBengali, maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    subtitle, fontSize = 10.sp, fontFamily = NotoSansBengali,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1
                )
            }
        }
    }
}

/** টপিকের রঙিন কার্ড — বামে রঙিন পট্টি, 🎯 আইকন, ভিডিও সংখ্যার ব্যাজ। */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun StudyTopicCard(
    topic: String, videoCount: Int, color: Color,
    onClick: () -> Unit, onDelete: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, color.copy(alpha = 0.30f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth().height(96.dp)
            .combinedClickable(onClick = onClick, onLongClick = onDelete)
    ) {
        Row(Modifier.fillMaxSize()) {
            Box(
                Modifier.width(6.dp).fillMaxHeight()
                    .background(Brush.verticalGradient(listOf(color, color.copy(alpha = 0.55f))))
            )
            Column(
                Modifier.weight(1f).padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
                verticalArrangement = Arrangement.Center
            ) {
                Text("🎯", fontSize = 17.sp)
                Spacer(Modifier.height(4.dp))
                Text(
                    topic, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold,
                    fontFamily = NotoSansBengali, maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    "🎬 ${videoCount}টি ভিডিও", fontSize = 11.sp, fontWeight = FontWeight.Bold,
                    fontFamily = NotoSansBengali, color = color
                )
            }
        }
    }
}

/** ভিডিও কার্ড — কভার ছবি (ধরা ফ্রেম থাকলে সেটাই, নাহলে thumbnail), প্লে বাটন, নতুন ব্যাজ। */
@Composable
private fun VideoCard(
    v: TeacherVideoStore.Video,
    onPlay: () -> Unit,
    onEdit: () -> Unit = {}
) {
    var thumbnail by remember(v.url) { mutableStateOf<String?>(null) }
    // কভার: ফোনের ফাইল > সার্ভারের ছোট ছবি (coverUrl) > thumbnail
    LaunchedEffect(v.url, v.coverUrl) {
        if (v.coverPath.isBlank() && v.coverUrl.isBlank()) thumbnail = fetchThumbnail(v.url)
    }
    Card(
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth().clickable { onPlay() }
    ) {
        Column {
            Box(
                Modifier.fillMaxWidth().height(190.dp).background(Color(0xFF1E3A8A)),
                contentAlignment = Alignment.Center
            ) {
                val coverFile = v.coverPath.takeIf { it.isNotBlank() }?.let { File(it) }
                    ?.takeIf { it.exists() }
                if (coverFile != null) {
                    AsyncImage(
                        model = coverFile, contentDescription = null,
                        contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()
                    )
                } else if (v.coverUrl.isNotBlank() || thumbnail != null) {
                    AsyncImage(
                        model = v.coverUrl.ifBlank { thumbnail }, contentDescription = null,
                        contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()
                    )
                }
                Text("▶", color = Color.White, fontSize = 40.sp)
                // ডান পাশে উপরে edit icon (2026-12-16) — চাপলে subject/topic/
                // title/ট্যাগ/কভার বদলানোর স্ক্রিন; ভিডিও চলবে না
                Box(
                    Modifier.align(Alignment.TopEnd).padding(10.dp)
                        .size(40.dp).clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.94f))
                        .clickable { onEdit() },
                    contentAlignment = Alignment.Center
                ) { Text("✏️", fontSize = 18.sp) }
            }
            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            v.title.ifBlank { v.topicName },
                            fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 2
                        )
                        if (isNew(v.createdAt)) { Spacer(Modifier.width(8.dp)); NewBadge() }
                    }
                    Text(
                        v.topicName, fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1
                    )
                }
            }
        }
    }
}

/** ভিডিওর thumbnail বের করে — YouTube হলে সরাসরি, Facebook হলে og:image। */
private suspend fun fetchThumbnail(url: String): String? = withContext(Dispatchers.IO) {
    Regex("""(?:youtube\.com/(?:watch\?v=|shorts/|embed/)|youtu\.be/)([A-Za-z0-9_-]{6,})""")
        .find(url)?.let { return@withContext "https://img.youtube.com/vi/${it.groupValues[1]}/hqdefault.jpg" }
    try {
        var current = url
        repeat(6) {
            val conn = URL(current).openConnection() as HttpURLConnection
            conn.instanceFollowRedirects = false
            conn.connectTimeout = 8000; conn.readTimeout = 8000
            conn.setRequestProperty("User-Agent", "facebookexternalhit/1.1 (+http://www.facebook.com/externalhit_uatext.php)")
            val code = conn.responseCode
            val loc = conn.getHeaderField("Location")
            if (code in 300..399 && !loc.isNullOrBlank()) {
                conn.disconnect()
                current = if (loc.startsWith("http")) loc else URL(URL(current), loc).toString()
            } else {
                val html = conn.inputStream.bufferedReader().use { r ->
                    val buf = CharArray(200_000); val n = r.read(buf); String(buf, 0, maxOf(n, 0))
                }
                conn.disconnect()
                val img = Regex("""property="og:image" content="([^"]+)"""").find(html)?.groupValues?.get(1)
                    ?: Regex("""content="([^"]+)" property="og:image"""").find(html)?.groupValues?.get(1)
                return@withContext img?.replace("&amp;", "&")
            }
        }
        null
    } catch (e: Exception) { null }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PrettyDropdown(
    label: String, value: String?, placeholder: String,
    items: List<String>, createLabel: String,
    onPick: (String) -> Unit, onCreate: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Column {
        Text(label, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        Spacer(Modifier.height(6.dp))
        ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
            OutlinedTextField(
                value = value ?: "", onValueChange = {}, readOnly = true,
                placeholder = { Text(placeholder) },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.menuAnchor().fillMaxWidth()
            )
            ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                items.forEach { item ->
                    DropdownMenuItem(text = { Text(item) },
                        onClick = { expanded = false; onPick(item) })
                }
                if (items.isNotEmpty()) HorizontalDivider()
                DropdownMenuItem(
                    text = { Text(createLabel, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold) },
                    onClick = { expanded = false; onCreate() }
                )
            }
        }
    }
}


/**
 * ৩-কলাম গ্রিড পিকার — বিষয়/টপিক রঙিন কার্ডে, এক নজরে সব।
 * Share ফর্মে ধাপে ধাপে: প্রথমে শুধু বিষয়, বিষয় বাছলে শুধু সেই
 * বিষয় + তার নিচে তার টপিক (সব একসাথে নয়)।
 */
@Composable
private fun GridPicker3(
    label: String, items: List<String>,
    createLabel: String, emptyText: String,
    onPick: (String) -> Unit, onCreate: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(label, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp,
                fontFamily = NotoSansBengali)
            Spacer(Modifier.height(10.dp))
            if (items.isEmpty()) {
                Text(emptyText, fontSize = 13.sp, fontFamily = NotoSansBengali,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                items.chunked(3).forEach { row ->
                    Row(
                        Modifier.fillMaxWidth().padding(bottom = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        row.forEach { item ->
                            val (icon, color) = subjectStyle(item)
                            Box(Modifier.weight(1f)) {
                                Card(
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = color.copy(alpha = 0.12f)
                                    ),
                                    border = androidx.compose.foundation.BorderStroke(
                                        1.dp, color.copy(alpha = 0.45f)
                                    ),
                                    modifier = Modifier.fillMaxWidth().height(72.dp)
                                        .clickable { onPick(item) }
                                ) {
                                    Column(
                                        Modifier.fillMaxSize().padding(6.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Text(icon, fontSize = 19.sp)
                                        Spacer(Modifier.height(3.dp))
                                        Text(
                                            item, fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = NotoSansBengali,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
            TextButton(onClick = onCreate) {
                Text(createLabel, fontWeight = FontWeight.Bold, fontFamily = NotoSansBengali)
            }
        }
    }
}

/** বাছাই করা বিষয় — শুধু এটাই দেখা যায়, পাশে "বদলান"। */
@Composable
private fun SelectedSubjectCard(subject: String, onChange: () -> Unit) {
    val (icon, color) = subjectStyle(subject)
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = color),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(icon, fontSize = 24.sp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("বিষয়", fontSize = 11.sp, color = Color.White.copy(alpha = 0.85f),
                    fontFamily = NotoSansBengali, fontWeight = FontWeight.Bold)
                Text(subject, fontSize = 18.sp, color = Color.White,
                    fontWeight = FontWeight.ExtraBold, fontFamily = NotoSansBengali,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Text(
                "বদলান", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = color,
                fontFamily = NotoSansBengali,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(Color.White)
                    .clickable { onChange() }
                    .padding(horizontal = 14.dp, vertical = 7.dp)
            )
        }
    }
}

/** বাছাই করা টপিক — শুধু এটাই দেখা যায়, পাশে "বদলান"। */
@Composable
private fun SelectedTopicCard(topic: String, onChange: () -> Unit) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF059669)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("🎯", fontSize = 24.sp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("টপিক", fontSize = 11.sp, color = Color.White.copy(alpha = 0.85f),
                    fontFamily = NotoSansBengali, fontWeight = FontWeight.Bold)
                Text(topic, fontSize = 18.sp, color = Color.White,
                    fontWeight = FontWeight.ExtraBold, fontFamily = NotoSansBengali,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Text(
                "বদলান", fontSize = 13.sp, fontWeight = FontWeight.Bold,
                color = Color(0xFF047857), fontFamily = NotoSansBengali,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(Color.White)
                    .clickable { onChange() }
                    .padding(horizontal = 14.dp, vertical = 7.dp)
            )
        }
    }
}

/** textbox-এ চাপলে (focus পেলে) কিবোর্ড ওঠার পর সেটাকে কিবোর্ডের উপরে
 *  স্ক্রল করে আনে — কিবোর্ড textbox ঢেকে রাখবে না। */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
private fun Modifier.bringIntoViewOnFocus(
    requester: BringIntoViewRequester,
    scope: kotlinx.coroutines.CoroutineScope
): Modifier = this.bringIntoViewRequester(requester).onFocusChanged {
    if (it.isFocused) scope.launch { delay(300); requester.bringIntoView() }
}


/**
 * ভিডিও এডিট স্ক্রিন (মালিকের নির্দেশ 2026-12-16) — কার্ডের ডান-উপরের
 * edit icon থেকে খোলে। বিষয়, টপিক, ভিডিওর নাম, লিংক, ট্যাগের ছোট
 * তথ্য (ট্যাগ/exclude/হুবহু মিল/সব ট্যাগ/ঐচ্ছিক বিষয়) আর কভার পর্যন্ত
 * বদলানো যায়। সেভ চাপলে TeacherVideoStore.updateVideo দিয়ে একই
 * id-তে ডাটাবেজে (DataStore) লেখা হয় — পরিবর্তন স্থায়ী থাকে।
 * কভার বদলানো Share স্ক্রিনের মতোই: প্রিভিউ pause করে ফ্রেম ধরা,
 * একই পেজে box দিয়ে area বেছে টিক। নতুন কভার আলাদা ফাইলে ধরা হয়
 * বলে বাতিল করলে পুরনো কভার যেমন ছিল তেমনই থাকে।
 */
@OptIn(ExperimentalMaterial3Api::class,
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun EditVideoScreen(
    video: TeacherVideoStore.Video,
    subjects: List<String>,
    topicsBySubject: Map<String, List<String>>,
    onClose: () -> Unit,
    onSaved: (String, String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var title by remember(video.id) { mutableStateOf(video.title) }
    var url by remember(video.id) { mutableStateOf(video.url) }
    var coverPath by remember(video.id) { mutableStateOf(video.coverPath) }
    var capturing by remember { mutableStateOf(false) }
    var cropTempPath by remember { mutableStateOf<String?>(null) }
    var previewWebView by remember { mutableStateOf<WebView?>(null) }
    var selectedSubject by remember(video.id) {
        mutableStateOf(video.subjectName.takeIf { it.isNotBlank() })
    }
    var selectedTopic by remember(video.id) {
        mutableStateOf(video.topicName.takeIf { it.isNotBlank() })
    }
    var newSubject by remember { mutableStateOf("") }
    var creatingSubject by remember { mutableStateOf(false) }
    var newTopic by remember { mutableStateOf("") }
    var creatingTopic by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var tags by remember(video.id) { mutableStateOf(video.tags) }
    var newTag by remember { mutableStateOf("") }
    var exactMatch by remember(video.id) { mutableStateOf(video.exactMatch) }
    var matchAllTags by remember(video.id) { mutableStateOf(video.matchAllTags) }
    var excludeTags by remember(video.id) { mutableStateOf(video.excludeTags) }
    var newExcludeTag by remember { mutableStateOf("") }
    var matchSubject by remember(video.id) { mutableStateOf(video.matchSubject) }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val hideKeyboard: () -> Unit = { keyboard?.hide(); focusManager.clearFocus() }

    fun cancel() {
        hideKeyboard()
        // নতুন ধরা কভার সেভ না করে বাতিল — ফাইলটা মুছে পুরনোটাই থাক
        if (coverPath.isNotBlank() && coverPath != video.coverPath)
            runCatching { File(coverPath).delete() }
        cropTempPath?.let { runCatching { File(it).delete() } }
        onClose()
    }
    BackHandler { if (cropTempPath != null) {
        cropTempPath?.let { runCatching { File(it).delete() } }
        cropTempPath = null
    } else cancel() }

    val subjectFinal = if (creatingSubject) newSubject.trim() else selectedSubject
    val topicFinal = if (creatingSubject || creatingTopic) newTopic.trim() else selectedTopic
    val missing = buildList {
        if (title.isBlank()) add("ভিডিওর নাম")
        if (url.isBlank()) add("ভিডিওর লিংক")
        if (subjectFinal.isNullOrBlank()) add("বিষয়")
        if (topicFinal.isNullOrBlank()) add("টপিক")
    }
    val canSave = !saving && missing.isEmpty()
    // সব বিষয়/টপিক নিজে লোড (শুধু ভিডিও-থাকা বিষয় নয় — 2026-12-16 ফিক্স)
    var allSubjects by remember(video.id) { mutableStateOf<List<String>>(emptyList()) }
    var allTopics by remember(video.id) {
        mutableStateOf<Map<String, List<String>>>(emptyMap())
    }
    LaunchedEffect(video.id) {
        val (loadedSubjects, loadedTopics) = loadAllSubjectsAndTopics(
            context,
            extraSubjects = subjects +
                listOfNotNull(video.subjectName.takeIf { it.isNotBlank() }),
            extraTopics = topicsBySubject
        )
        allSubjects = loadedSubjects
        allTopics = loadedTopics
    }
    val subjectItems = TeacherVideoStore.sortedSubjects(
        (if (allSubjects.isNotEmpty()) allSubjects else subjects) +
            listOfNotNull(video.subjectName.takeIf { it.isNotBlank() })
    )
    val topicItems = ((allTopics[selectedSubject].orEmpty()) +
        (topicsBySubject[selectedSubject].orEmpty()) +
        if (selectedSubject == video.subjectName) listOf(video.topicName) else emptyList())
        .filter { it.isNotBlank() }.distinct().sorted()

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().statusBarsPadding().padding(top = 6.dp)) {
            Row(
                Modifier.fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("✏️ ভিডিও এডিট করুন", fontSize = 18.sp,
                    fontWeight = FontWeight.Bold, fontFamily = NotoSansBengali,
                    modifier = Modifier.weight(1f))
                TextButton(onClick = { cancel() }) { Text("বাতিল") }
                Button(
                    enabled = canSave, shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF5A623)),
                    onClick = {
                        hideKeyboard()
                        saving = true
                        scope.launch {
                            val subj = subjectFinal!!
                            val top = topicFinal!!
                            TeacherVideoStore.addSubject(context, subj)
                            TeacherVideoStore.addCustomTopic(context, subj, top)
                            TeacherVideoStore.updateVideo(context, video.copy(
                                title = title.trim(), url = url.trim(),
                                subjectName = subj, topicName = top,
                                coverPath = coverPath,
                                tags = tags.map { it.trim() }.filter { it.isNotBlank() }
                                    .distinctBy { it.lowercase() },
                                exactMatch = exactMatch,
                                excludeTags = excludeTags.map { it.trim() }
                                    .filter { it.isNotBlank() }
                                    .distinctBy { it.lowercase() },
                                matchAllTags = matchAllTags,
                                matchSubject = matchSubject
                            ))
                            saving = false
                            Toast.makeText(context, "পরিবর্তন সেভ হয়েছে ✅",
                                Toast.LENGTH_SHORT).show()
                            onSaved(subj, top)
                        }
                    }
                ) { Text(if (saving) "সেভ হচ্ছে…" else "সেভ করুন",
                    color = Color.White, fontWeight = FontWeight.Bold) }
            }
            HorizontalDivider()
            Column(
                Modifier.weight(1f).imePadding()
                    .verticalScroll(rememberScrollState()).padding(16.dp)
            ) {
                // ভিডিও প্রিভিউ — কভার বদলাতে pause করে ফ্রেম ধরুন
                Card(
                    shape = RoundedCornerShape(20.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(Modifier.fillMaxWidth().height(320.dp)
                        .clip(RoundedCornerShape(20.dp))) {
                        VideoEmbedView(
                            url = url.trim().ifBlank { video.url },
                            modifier = Modifier.fillMaxSize(),
                            previewMode = true,
                            onWebViewReady = { previewWebView = it }
                        )
                        cropTempPath?.let { temp ->
                            InlineCoverSelector(
                                coverId = video.id + "_edit" + System.currentTimeMillis(),
                                tempPath = temp,
                                onConfirm = { finalPath ->
                                    cropTempPath = null
                                    if (coverPath.isNotBlank() &&
                                        coverPath != video.coverPath &&
                                        coverPath != finalPath)
                                        runCatching { File(coverPath).delete() }
                                    coverPath = finalPath
                                    Toast.makeText(context, "নতুন কভার বসেছে ✅",
                                        Toast.LENGTH_SHORT).show()
                                },
                                onCancel = { cropTempPath = null }
                            )
                        }
                        if (coverPath.isNotBlank() && cropTempPath == null) {
                            Box(Modifier.align(Alignment.TopEnd).padding(10.dp)) {
                                Box(
                                    Modifier.clip(RoundedCornerShape(8.dp))
                                        .background(Color(0xFF16A34A))
                                        .padding(horizontal = 9.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        if (coverPath == video.coverPath)
                                            "কভার আছে ✅" else "নতুন কভার ✅",
                                        color = Color.White, fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        enabled = !capturing,
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFFF5A623)),
                        modifier = Modifier.weight(1f),
                        onClick = {
                            hideKeyboard()
                            val activity = context.findActivity()
                            val wv = previewWebView
                            if (activity == null || wv == null) {
                                Toast.makeText(context,
                                    "ভিডিও তৈরি হলে আবার চেষ্টা করুন",
                                    Toast.LENGTH_SHORT).show()
                            } else {
                                capturing = true
                                scope.launch {
                                    val path = captureCoverFrameTemp(
                                        activity, wv,
                                        video.id + "_edit" + System.currentTimeMillis())
                                    capturing = false
                                    if (path != null) cropTempPath = path
                                    else Toast.makeText(context,
                                        "ফ্রেম ধরা যায়নি — ভিডিও pause করে আবার চেষ্টা করুন",
                                        Toast.LENGTH_LONG).show()
                                }
                            }
                        }
                    ) {
                        Text(if (capturing) "ধরা হচ্ছে…" else "📸 কভার বদলান",
                            color = Color.White, fontWeight = FontWeight.Bold)
                    }
                    if (coverPath.isNotBlank()) {
                        OutlinedButton(
                            shape = RoundedCornerShape(50),
                            onClick = {
                                if (coverPath != video.coverPath)
                                    runCatching { File(coverPath).delete() }
                                coverPath = ""
                            }
                        ) { Text("কভার সরান", fontFamily = NotoSansBengali,
                            fontWeight = FontWeight.Bold) }
                    }
                }
                Text(
                    "কভার বদলাতে অংক স্পষ্ট জায়গায় ভিডিও pause করে বাটন চাপুন — ভিডিওর ওপরেই box আসবে, area বেছে টিক (✓) দিলেই নতুন কভার। সেভ না করা পর্যন্ত পুরনো কভারই থাকবে।",
                    fontSize = 13.sp, fontFamily = NotoSansBengali,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp)
                )
                Spacer(Modifier.height(16.dp))

                OutlinedTextField(
                    value = title, onValueChange = { title = it },
                    label = { Text("ভিডিওর নাম *") },
                    isError = title.isBlank(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(), singleLine = true
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = url, onValueChange = { url = it },
                    label = { Text("ভিডিওর লিংক *") },
                    isError = url.isBlank(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(), singleLine = true
                )
                Spacer(Modifier.height(16.dp))

                if (creatingSubject) {
                    OutlinedTextField(
                        value = newSubject, onValueChange = { newSubject = it },
                        label = { Text("নতুন বিষয়ের নাম *") },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(), singleLine = true
                    )
                    if (subjectItems.isNotEmpty()) TextButton(onClick = {
                        hideKeyboard(); creatingSubject = false
                    }) { Text("তালিকা থেকে বাছুন") }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = newTopic, onValueChange = { newTopic = it },
                        label = { Text("টপিকের নাম *") },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(), singleLine = true
                    )
                } else {
                    PrettyDropdown(
                        label = "📚 বিষয়", value = selectedSubject,
                        placeholder = "বিষয় বাছুন", items = subjectItems,
                        createLabel = "+ নতুন বিষয় তৈরি করুন",
                        onPick = {
                            hideKeyboard()
                            if (it != selectedSubject) {
                                selectedSubject = it
                                selectedTopic =
                                    if (it == video.subjectName) video.topicName else null
                                creatingTopic = false
                            }
                        },
                        onCreate = { hideKeyboard(); creatingSubject = true }
                    )
                    Spacer(Modifier.height(14.dp))
                    if (creatingTopic) {
                        OutlinedTextField(
                            value = newTopic, onValueChange = { newTopic = it },
                            label = { Text("নতুন টপিকের নাম *") },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth(), singleLine = true
                        )
                        TextButton(onClick = {
                            hideKeyboard(); creatingTopic = false
                        }) { Text("তালিকা থেকে বাছুন") }
                    } else {
                        PrettyDropdown(
                            label = "🎯 টপিক", value = selectedTopic,
                            placeholder = "টপিক বাছুন", items = topicItems,
                            createLabel = "+ নতুন টপিক তৈরি করুন",
                            onPick = { hideKeyboard(); selectedTopic = it },
                            onCreate = { hideKeyboard(); creatingTopic = true }
                        )
                    }
                }
                Spacer(Modifier.height(20.dp))

                // ── ট্যাগের ছোট তথ্য — Share স্ক্রিনের মতোই ──
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                            .copy(alpha = 0.45f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(14.dp)) {
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                .clickable { exactMatch = !exactMatch }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(checked = exactMatch,
                                onCheckedChange = { exactMatch = it })
                            Column(Modifier.weight(1f)) {
                                Text("প্রশ্নের সাথে হুবহু মিলে",
                                    fontWeight = FontWeight.ExtraBold, fontSize = 15.sp,
                                    fontFamily = NotoSansBengali)
                                Text(
                                    if (exactMatch)
                                        "টিক দেওয়া আছে: ট্যাগে প্রশ্নটা হুবহু লিখুন — শুধু ওই নির্দিষ্ট প্রশ্নের ব্যাখ্যায় ভিডিও আসবে।"
                                    else
                                        "টিক না দিলে: প্রশ্নের লেখায় ট্যাগের শব্দ/phrase থাকলেই ব্যাখ্যায় ভিডিও আসবে।",
                                    fontSize = 12.sp, fontFamily = NotoSansBengali,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Text("🏷️ ট্যাগ", fontWeight = FontWeight.ExtraBold,
                            fontSize = 15.sp, fontFamily = NotoSansBengali)
                        Spacer(Modifier.height(8.dp))
                        if (tags.isEmpty()) {
                            Text("ট্যাগ নেই — ভিডিও শুধু Study-তে থাকবে, প্রশ্নের ব্যাখ্যায় আসবে না।",
                                fontSize = 12.sp, fontFamily = NotoSansBengali,
                                color = Color(0xFFD97706), fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(8.dp))
                        } else {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                tags.forEach { tag ->
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = Color(0xFF4F46E5).copy(alpha = 0.12f),
                                        border = androidx.compose.foundation.BorderStroke(
                                            1.dp, Color(0xFF4F46E5).copy(alpha = 0.45f))
                                    ) {
                                        Row(
                                            Modifier.padding(start = 12.dp, end = 6.dp,
                                                top = 6.dp, bottom = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(tag, fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold,
                                                fontFamily = NotoSansBengali)
                                            Spacer(Modifier.width(4.dp))
                                            Text("✕", fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFFDC2626),
                                                modifier = Modifier.clip(CircleShape)
                                                    .clickable { tags = tags - tag }
                                                    .padding(horizontal = 6.dp,
                                                        vertical = 2.dp))
                                        }
                                    }
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                        }
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = newTag, onValueChange = { newTag = it },
                                label = { Text("নতুন ট্যাগ যোগ করুন") },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f), singleLine = true
                            )
                            Button(
                                enabled = newTag.isNotBlank(),
                                shape = RoundedCornerShape(50),
                                onClick = {
                                    val added = newTag.split(",")
                                        .map { it.trim() }.filter { it.isNotBlank() }
                                    tags = (tags + added).distinctBy { it.lowercase() }
                                    newTag = ""
                                }
                            ) { Text("যোগ করুন", fontFamily = NotoSansBengali,
                                fontWeight = FontWeight.Bold) }
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                .clickable { matchAllTags = !matchAllTags }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(checked = matchAllTags,
                                onCheckedChange = { matchAllTags = it })
                            Column(Modifier.weight(1f)) {
                                Text("সব ট্যাগ একসাথে মিলতে হবে",
                                    fontWeight = FontWeight.ExtraBold, fontSize = 14.sp,
                                    fontFamily = NotoSansBengali)
                                Text(
                                    if (matchAllTags)
                                        "চালু: সব ট্যাগ প্রশ্নে থাকলেই ভিডিও আসবে — যেমন মিশ্রণ + অনুপাত দুটোই লাগবে।"
                                    else "বন্ধ: যেকোনো একটা ট্যাগ মিললেই ভিডিও আসবে।",
                                    fontSize = 12.sp, fontFamily = NotoSansBengali,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Text("🚫 Exclude ট্যাগ (থাকলে আসবে না)",
                            fontWeight = FontWeight.ExtraBold, fontSize = 14.sp,
                            fontFamily = NotoSansBengali)
                        Spacer(Modifier.height(8.dp))
                        if (excludeTags.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                excludeTags.forEach { tag ->
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = Color(0xFFDC2626).copy(alpha = 0.10f),
                                        border = androidx.compose.foundation.BorderStroke(
                                            1.dp, Color(0xFFDC2626).copy(alpha = 0.45f))
                                    ) {
                                        Row(
                                            Modifier.padding(start = 12.dp, end = 6.dp,
                                                top = 6.dp, bottom = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(tag, fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold,
                                                fontFamily = NotoSansBengali)
                                            Spacer(Modifier.width(4.dp))
                                            Text("✕", fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFFDC2626),
                                                modifier = Modifier.clip(CircleShape)
                                                    .clickable {
                                                        excludeTags = excludeTags - tag
                                                    }
                                                    .padding(horizontal = 6.dp,
                                                        vertical = 2.dp))
                                        }
                                    }
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                        }
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = newExcludeTag,
                                onValueChange = { newExcludeTag = it },
                                label = { Text("Exclude ট্যাগ যোগ করুন") },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f), singleLine = true
                            )
                            Button(
                                enabled = newExcludeTag.isNotBlank(),
                                shape = RoundedCornerShape(50),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFFDC2626)),
                                onClick = {
                                    val added = newExcludeTag.split(",")
                                        .map { it.trim() }.filter { it.isNotBlank() }
                                    excludeTags = (excludeTags + added)
                                        .distinctBy { it.lowercase() }
                                    newExcludeTag = ""
                                }
                            ) { Text("যোগ করুন", fontFamily = NotoSansBengali,
                                fontWeight = FontWeight.Bold) }
                        }
                        Spacer(Modifier.height(12.dp))
                        Text("📚 শুধু এই বিষয়ের প্রশ্নে (ঐচ্ছিক)",
                            fontWeight = FontWeight.ExtraBold, fontSize = 14.sp,
                            fontFamily = NotoSansBengali)
                        Text(
                            if (matchSubject.isBlank())
                                "বাছা নেই — যেকোনো বিষয়ের প্রশ্নে মিললেই আসবে।"
                            else "শুধু \"$matchSubject\" বিষয়ের প্রশ্নেই আসবে। আবার চাপলে বাতিল।",
                            fontSize = 12.sp, fontFamily = NotoSansBengali,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            subjectItems.forEach { subj ->
                                val active = matchSubject == subj
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = if (active) Color(0xFF059669)
                                        else MaterialTheme.colorScheme.surface,
                                    border = androidx.compose.foundation.BorderStroke(
                                        1.dp,
                                        if (active) Color(0xFF059669)
                                        else MaterialTheme.colorScheme.outline
                                            .copy(alpha = 0.4f)),
                                    modifier = Modifier.clickable {
                                        hideKeyboard()
                                        matchSubject = if (active) "" else subj
                                    }
                                ) {
                                    Text(
                                        subj, fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = NotoSansBengali,
                                        color = if (active) Color.White
                                            else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(
                                            horizontal = 12.dp, vertical = 7.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                if (!canSave && !saving) Text(
                    "সেভ করতে বাকি: " + missing.joinToString(", "),
                    fontSize = 13.sp, fontWeight = FontWeight.Bold,
                    fontFamily = NotoSansBengali, color = Color(0xFFDC2626)
                )
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}


/** Facebook থেকে Share করে আসা ভিডিও Study-তে সেভ করার স্ক্রিন।
 *  উপরে ভিডিও প্রিভিউ চলে — অংক স্পষ্ট জায়গায় pause করে
 *  "এই ফ্রেমটা কভার করো" ট্যাপ করলেই সেই ফ্রেম কার্ডের কভার।
 *  নাম, বিষয় ও টপিক — তিনটাই বাধ্যতামূলক। ট্যাগ টাইটেল থেকে অটো-প্রস্তাব
 *  আসে, সেভের আগে ঠিক/যোগ/বাদ করা যায়; checkbox-এ টিক দিলে ভিডিও শুধু
 *  হুবহু-মিলে-যাওয়া প্রশ্নের ব্যাখ্যায়, টিক না দিলে প্রশ্নের stem-এ ট্যাগের
 *  শব্দ/phrase থাকলেই ব্যাখ্যায় আসে (মালিকের নির্দেশ 2026-12-14)। */
@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class,
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun ShareVideoScreen(sharedText: String, onDone: () -> Unit, onSaved: () -> Unit = onDone) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val url = remember(sharedText) {
        Regex("https?://\\S+").find(sharedText)?.value?.trimEnd('.', ',', ')') ?: sharedText.trim()
    }
    val videoId = remember { System.currentTimeMillis().toString() }
    var title by remember { mutableStateOf(sharedText.replace(url, "").trim().take(120)) }
    var coverPath by remember { mutableStateOf("") }
    var capturing by remember { mutableStateOf(false) }
    var cropTempPath by remember { mutableStateOf<String?>(null) }
    var previewWebView by remember { mutableStateOf<WebView?>(null) }
    var subjects by remember { mutableStateOf<List<String>>(emptyList()) }
    var topicsBySubject by remember { mutableStateOf<Map<String, List<String>>>(emptyMap()) }
    var loadingList by remember { mutableStateOf(true) }
    var selectedSubject by remember { mutableStateOf<String?>(null) }
    var selectedTopic by remember { mutableStateOf<String?>(null) }
    var newSubject by remember { mutableStateOf("") }
    var creatingSubject by remember { mutableStateOf(false) }
    var newTopic by remember { mutableStateOf("") }
    var creatingTopic by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    // ── ট্যাগ: টাইটেল থেকে অটো-প্রস্তাব; ব্যবহারকারী নিজে বদলালে (tagsTouched)
    // টাইটেল বদলেও তার ট্যাগ আর ওভাররাইট হবে না ──
    var tags by remember { mutableStateOf(TeacherVideoStore.suggestTags(title)) }
    var tagsTouched by remember { mutableStateOf(false) }
    var newTag by remember { mutableStateOf("") }
    var exactMatch by remember { mutableStateOf(false) }
    // ── ট্যাগ-মিলের নিয়ম (2026-12-15): সব ট্যাগ মিলতে হবে (AND) ডিফল্ট চালু —
    // যেমন মিশ্রণ + অনুপাত দুটোই থাকলে তবেই ভিডিও আসবে; exclude ট্যাগ থাকলে
    // আসবে না; matchSubject ঐচ্ছিক (ফাঁকা = যেকোনো বিষয়) ──
    var matchAllTags by remember { mutableStateOf(true) }
    var excludeTags by remember { mutableStateOf<List<String>>(emptyList()) }
    var newExcludeTag by remember { mutableStateOf("") }
    var matchSubject by remember { mutableStateOf("") }
    // ── কিবোর্ড: শুধু textbox-এ চাপলেই আসবে; বিষয়/টপিক/অন্য জায়গায় চাপলে hide ──
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val hideKeyboard: () -> Unit = { keyboard?.hide(); focusManager.clearFocus() }
    // টপিক বাছলেও ট্যাগ সাজেশন হালনাগাদ হবে (টপিকের নাম phrase ট্যাগ),
    // তবে ব্যবহারকারী নিজে ট্যাগ বদলে থাকলে (tagsTouched) আর নয়
    LaunchedEffect(title, selectedTopic, newTopic) {
        if (!tagsTouched) tags = TeacherVideoStore.suggestTags(
            title, selectedTopic ?: newTopic.trim())
    }

    // ── ট্যাগ live preview (2026-12-14): সেভের আগেই দেখা যাবে বর্তমান
    // tags+exactMatch দিয়ে Room-এর কয়টা প্রশ্নের ব্যাখ্যায় ভিডিওটা সত্যিই
    // আসবে (audience ফিল্টারসহ, আসল matchesQuestion দিয়েই যাচাই)।
    // debounce ৪০০ms + IO thread — টাইপ করার সময় বারবার query চলবে না। ──
    var tagPreviewCount by remember { mutableStateOf<Int?>(null) }
    var tagPreviewExamples by remember { mutableStateOf<List<String>>(emptyList()) }
    var tagPreviewLoading by remember { mutableStateOf(false) }
    LaunchedEffect(tags, exactMatch, matchAllTags, excludeTags, matchSubject) {
        val cleanTags = tags.map { it.trim() }.filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }
        if (cleanTags.isEmpty()) {
            tagPreviewCount = null
            tagPreviewExamples = emptyList()
            tagPreviewLoading = false
            return@LaunchedEffect
        }
        tagPreviewLoading = true
        delay(400)
        val (count, examples) = withContext(Dispatchers.IO) {
            val dao = AppDatabase.getInstance(context).questionDao()
            val session = com.hanif.smartstudy.util.SessionManager(context)
            val user = session.getCurrentUser()
            val adminTag = if (user?.isAdmin() == true) session.getAdminAudienceTag() else ""
            val audienceTag = com.hanif.smartstudy.util.AudienceFilter.audienceGroupOf(user)
                .let { if (user?.isAdmin() == true && adminTag.isNotBlank()) adminTag else it }
            val draft = TeacherVideoStore.Video(
                tags = cleanTags, exactMatch = exactMatch,
                excludeTags = excludeTags.map { it.trim() }.filter { it.isNotBlank() },
                matchAllTags = matchAllTags, matchSubject = matchSubject
            )
            // candidate কমাতে প্রতিটা ট্যাগের সবচেয়ে লম্বা শব্দ probe হিসেবে —
            // তারপর আসল মিল matchesQuestion দিয়েই (সংখ্যা হুবহু বাস্তবের মতো)
            // AND হলে প্রথম ট্যাগের probe-ই যথেষ্ট (সব ট্যাগ লাগবেই)
            val probeTags = if (matchAllTags && !exactMatch) cleanTags.take(1) else cleanTags
            val probes = probeTags.mapNotNull { tag ->
                val normalized = TeacherVideoStore.normalizeForMatch(tag)
                if (normalized.length < 2) null
                else normalized.split(" ").filter { it.length >= 2 }
                    .maxByOrNull { it.length }
                    // "1/x" জাতীয় চিহ্নওয়ালা ট্যাগে লম্বা শব্দ নেই — আসল ট্যাগটাই
                    // probe, নাহলে preview ০ দেখাত অথচ ব্যাখ্যায় ভিডিও আসত
                    ?: tag.trim().takeIf { it.length >= 2 }
            }.distinct()
            val candidates = LinkedHashMap<String, com.hanif.smartstudy.data.local.QuestionStemRow>()
            for (probe in probes) {
                val escaped = probe.replace("\\", "\\\\")
                    .replace("%", "\\%").replace("_", "\\_")
                dao.searchStemsByProbe(escaped, audienceTag).forEach { row ->
                    candidates.putIfAbsent("${row.sheet}|${row.fbKey}", row)
                }
            }
            val matched = candidates.values.filter {
                TeacherVideoStore.matchesQuestion(draft, it.question, it.groupHeading, it.subject)
            }
            matched.size to matched.take(2).map { row ->
                listOf(row.groupHeading, row.question)
                    .filter { it.isNotBlank() }.joinToString(" — ").take(140)
            }
        }
        tagPreviewCount = count
        tagPreviewExamples = examples
        tagPreviewLoading = false
    }

    // ক্রপ এডিটর খোলা থাকলে ব্যাক চাপলে এডিটরই বন্ধ হবে (temp মুছে), স্ক্রিন নয়
    BackHandler(enabled = cropTempPath != null) {
        cropTempPath?.let { runCatching { File(it).delete() } }
        cropTempPath = null
    }

    LaunchedEffect(Unit) {
        // সব বিষয় + সব টপিক এক উৎস থেকে (2026-12-16 ফিক্স) —
        // নির্দিষ্ট সিরিয়ালসহ, নামের রূপভেদে টপিক বাদ পড়বে না
        val (loadedSubjects, bySubject) = loadAllSubjectsAndTopics(context)
        subjects = loadedSubjects
        topicsBySubject = bySubject
        // শেষবারের বিষয়/টপিক মনে রাখা — পরের ভিডিওতে আবার বাছতে হবে না,
        // শুধু নাম লিখে সেভ (বদলাতে চাইলে কার্ডে চাপলেই বদলানো যায়)
        val prefs = context.getSharedPreferences("share_easy", android.content.Context.MODE_PRIVATE)
        val lastSubject = prefs.getString("last_subject", null)
        val lastTopic = prefs.getString("last_topic", null)
        if (selectedSubject == null && lastSubject != null && lastSubject in subjects) {
            selectedSubject = lastSubject
            if (lastTopic != null && lastTopic in (bySubject[lastSubject] ?: emptyList())) {
                selectedTopic = lastTopic
            }
        }
        loadingList = false
        if (subjects.isEmpty()) creatingSubject = true
    }

    val subjectFinal = if (creatingSubject) newSubject.trim() else selectedSubject
    val topicFinal = if (creatingSubject || creatingTopic) newTopic.trim() else selectedTopic
    // নাম, বিষয়, টপিক — তিনটাই বাধ্যতামূলক; কোনটা বাকি তা নিচে লেখা থাকে
    val missing = buildList {
        if (title.isBlank()) add("ভিডিওর নাম")
        if (subjectFinal.isNullOrBlank()) add("বিষয়")
        if (topicFinal.isNullOrBlank()) add("টপিক")
    }
    val canSave = !saving && url.isNotBlank() && missing.isEmpty()

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        // status bar-এর সাথে লেগে/ঢাকা নয় — proper top inset + একটু বাড়তি জায়গা
        Column(Modifier.fillMaxSize().statusBarsPadding().padding(top = 6.dp)) {
            // Sticky হেডার — স্ক্রল করলেও সেভ বাটনের লাইন উপরে আটকে থাকবে
            Row(
                Modifier.fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("📖 Study-তে ভিডিও যোগ করুন", fontSize = 18.sp,
                    fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                TextButton(onClick = { hideKeyboard(); onDone() }) { Text("বাতিল") }
                Button(
                    enabled = canSave, shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF5A623)),
                    onClick = {
                        hideKeyboard()
                        saving = true
                        scope.launch {
                            TeacherVideoStore.addSubject(context, subjectFinal!!)
                            TeacherVideoStore.addCustomTopic(context, subjectFinal!!, topicFinal!!)
                            TeacherVideoStore.addVideo(context, TeacherVideoStore.Video(
                                id = videoId,
                                title = title.trim(), url = url,
                                kind = "study", subjectName = subjectFinal!!,
                                topicName = topicFinal!!,
                                createdAt = System.currentTimeMillis(),
                                coverPath = coverPath,
                                tags = tags.map { it.trim() }.filter { it.isNotBlank() }
                                    .distinctBy { it.lowercase() },
                                exactMatch = exactMatch,
                                excludeTags = excludeTags.map { it.trim() }
                                    .filter { it.isNotBlank() }
                                    .distinctBy { it.lowercase() },
                                matchAllTags = matchAllTags,
                                matchSubject = matchSubject
                            ))
                            context.getSharedPreferences("share_easy", android.content.Context.MODE_PRIVATE)
                                .edit()
                                .putString("last_subject", subjectFinal)
                                .putString("last_topic", topicFinal)
                                .apply()
                            saving = false
                            Toast.makeText(context, "ভিডিও সেভ হয়েছে ✅", Toast.LENGTH_SHORT).show()
                            onSaved()
                        }
                    }
                ) { Text(if (saving) "সেভ হচ্ছে…" else "সেভ করুন", color = Color.White, fontWeight = FontWeight.Bold) }
            }
            HorizontalDivider()
            Column(
                Modifier.weight(1f).imePadding()
                    .verticalScroll(rememberScrollState()).padding(16.dp)
            ) {

            // ভিডিও প্রিভিউ — অংক স্পষ্ট জায়গায় pause করে ফ্রেম ধরুন
            Card(
                shape = RoundedCornerShape(20.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(Modifier.fillMaxWidth().height(340.dp).clip(RoundedCornerShape(20.dp))) {
                    VideoEmbedView(
                        url = url,
                        modifier = Modifier.fillMaxSize(),
                        // প্রিভিউ মোড: synthetic tap/focus-steal নয় — টাইপের
                        // মাঝে কিবোর্ড হারাবে না, fb:// error পর্দাও আসবে না
                        previewMode = true,
                        onWebViewReady = { previewWebView = it }
                    )
                    // inline কভার selector — একই পেজে ভিডিওর ওপরেই box (2026-12-15)
                    cropTempPath?.let { temp ->
                        InlineCoverSelector(
                            coverId = videoId,
                            tempPath = temp,
                            onConfirm = { finalPath ->
                                cropTempPath = null
                                coverPath = finalPath
                                Toast.makeText(context, "কভার বসেছে ✅", Toast.LENGTH_SHORT).show()
                            },
                            onCancel = { cropTempPath = null }
                        )
                    }
                    if (coverPath.isNotBlank() && cropTempPath == null) {
                        Box(Modifier.align(Alignment.TopEnd).padding(10.dp)) {
                            Box(
                                Modifier.clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xFF16A34A))
                                    .padding(horizontal = 9.dp, vertical = 4.dp)
                            ) {
                                Text("কভার বসেছে ✅", color = Color.White,
                                    fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Button(
                enabled = !capturing,
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF5A623)),
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    hideKeyboard()
                    val activity = context.findActivity()
                    val wv = previewWebView
                    if (activity == null || wv == null) {
                        Toast.makeText(context, "ভিডিও তৈরি হলে আবার চেষ্টা করুন", Toast.LENGTH_SHORT).show()
                    } else {
                    capturing = true
                    scope.launch {
                        val path = captureCoverFrameTemp(activity, wv, videoId)
                        capturing = false
                        if (path != null) {
                            cropTempPath = path
                        } else {
                            Toast.makeText(
                                context,
                                "ফ্রেম ধরা যায়নি — ভিডিও pause করে আবার চেষ্টা করুন",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }
                    }
                }
            ) {
                Text(
                    if (capturing) "ধরা হচ্ছে…" else "📸 এই ফ্রেমটা কভার করো",
                    color = Color.White, fontWeight = FontWeight.Bold
                )
            }
            Text(
                "অংক স্পষ্ট দেখা যাচ্ছে এমন জায়গায় ভিডিও pause করে বাটনটা চাপুন — ভিডিওর ওপরেই চারকোনা box আসবে, টেনে area বেছে টিক (✓) দিলেই কভার সেট হবে।",
                fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp)
            )
            // নিচে কভারের ছবি দেখানো হয় না (2026-12-15) — টাইটেলের ঘর নিচে নেমে যেত
            Spacer(Modifier.height(16.dp))

            val titleBring = remember { BringIntoViewRequester() }
            val subjectBring = remember { BringIntoViewRequester() }
            val topicBring = remember { BringIntoViewRequester() }
            val tagBring = remember { BringIntoViewRequester() }
            OutlinedTextField(
                value = title, onValueChange = { title = it },
                label = { Text("ভিডিওর নাম *") },
                placeholder = { Text("যেমন: Adjective চেনার উপায়") },
                isError = title.isBlank(),
                supportingText = {
                    if (title.isBlank()) Text("নাম দেওয়া বাধ্যতামূলক — নাম ছাড়া সেভ হবে না")
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().bringIntoViewRequester(titleBring)
                    .onFocusChanged {
                        if (it.isFocused) scope.launch {
                            delay(300); titleBring.bringIntoView()
                        }
                    },
                singleLine = true
            )
            Spacer(Modifier.height(16.dp))

            if (loadingList) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("বিষয় ও টপিকের তালিকা আসছে…", fontSize = 13.sp)
                }
                Spacer(Modifier.height(12.dp))
            }

            // ── ধাপ ১: প্রথমে শুধু বিষয়ের তালিকা (৩-কলাম গ্রিড) ──
            // ── ধাপ ২: বিষয় বাছলে শুধু সেই বিষয় + নিচে তার টপিক (৩-কলাম) ──
            // ── ধাপ ৩: টপিক বাছলে শুধু বাছাই করা বিষয় ও টপিক ──
            when {
                creatingSubject -> {
                    Text("নতুন বিষয়", fontWeight = FontWeight.Bold, fontSize = 14.sp,
                        fontFamily = NotoSansBengali)
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = newSubject, onValueChange = { newSubject = it },
                        label = { Text("নতুন বিষয়ের নাম *") }, shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                            .bringIntoViewOnFocus(subjectBring, scope),
                        singleLine = true
                    )
                    if (subjects.isNotEmpty()) TextButton(onClick = {
                        hideKeyboard(); creatingSubject = false
                    }) {
                        Text("তালিকা থেকে বাছুন")
                    }
                    Spacer(Modifier.height(12.dp))
                    Text("টপিক", fontWeight = FontWeight.Bold, fontSize = 14.sp,
                        fontFamily = NotoSansBengali)
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = newTopic, onValueChange = { newTopic = it },
                        label = { Text("টপিকের নাম *") }, shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                            .bringIntoViewOnFocus(topicBring, scope),
                        singleLine = true
                    )
                }
                selectedSubject == null -> {
                    GridPicker3(
                        label = "📚 ১. বিষয় বাছুন", items = subjects,
                        createLabel = "+ নতুন বিষয় তৈরি করুন",
                        emptyText = "বিষয়ের তালিকা আসছে…",
                        onPick = { hideKeyboard(); selectedSubject = it; selectedTopic = null; creatingTopic = false },
                        onCreate = { hideKeyboard(); creatingSubject = true }
                    )
                }
                else -> {
                    SelectedSubjectCard(selectedSubject!!) {
                        hideKeyboard()
                        selectedSubject = null; selectedTopic = null; creatingTopic = false
                    }
                    Spacer(Modifier.height(14.dp))
                    when {
                        creatingTopic -> {
                            Text("নতুন টপিক", fontWeight = FontWeight.Bold, fontSize = 14.sp,
                                fontFamily = NotoSansBengali)
                            Spacer(Modifier.height(6.dp))
                            OutlinedTextField(
                                value = newTopic, onValueChange = { newTopic = it },
                                label = { Text("নতুন টপিকের নাম *") },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                                    .bringIntoViewOnFocus(topicBring, scope),
                                singleLine = true
                            )
                            TextButton(onClick = { hideKeyboard(); creatingTopic = false }) {
                                Text("তালিকা থেকে বাছুন")
                            }
                        }
                        selectedTopic == null -> {
                            GridPicker3(
                                label = "🎯 ২. টপিক বাছুন",
                                items = topicsBySubject[selectedSubject].orEmpty(),
                                createLabel = "+ নতুন টপিক তৈরি করুন",
                                emptyText = "এই বিষয়ে টপিক নেই — নতুন তৈরি করুন",
                                onPick = { hideKeyboard(); selectedTopic = it },
                                onCreate = { hideKeyboard(); creatingTopic = true }
                            )
                        }
                        else -> {
                            SelectedTopicCard(selectedTopic!!) { hideKeyboard(); selectedTopic = null }
                        }
                    }
                }
            }
            Spacer(Modifier.height(20.dp))

            // ── ট্যাগ: আগে checkbox, তারপর editable ট্যাগ (chips + যোগ করার ঘর) ──
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(14.dp)) {
                    Row(
                        Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { exactMatch = !exactMatch }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(checked = exactMatch, onCheckedChange = { exactMatch = it })
                        Column(Modifier.weight(1f)) {
                            Text("প্রশ্নের সাথে হুবহু মিলে", fontWeight = FontWeight.ExtraBold,
                                fontSize = 15.sp, fontFamily = NotoSansBengali)
                            Text(
                                if (exactMatch)
                                    "টিক দেওয়া আছে: নিচের ট্যাগে প্রশ্নটা হুবহু লিখুন — শুধু ওই নির্দিষ্ট প্রশ্নের ব্যাখ্যায় ভিডিও আসবে।"
                                else
                                    "টিক না দিলে: প্রশ্নের লেখায় ট্যাগের শব্দ/phrase থাকলেই (যেমন no sooner had, while, since) ব্যাখ্যার ভেতরে ভিডিও আসবে। শুধু অপশনে থাকলে বা শুধু টপিক মিললে আসবে না।",
                                fontSize = 12.sp, fontFamily = NotoSansBengali,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text("🏷️ ট্যাগ", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp,
                        fontFamily = NotoSansBengali)
                    Text("নামের থেকে অটো এসেছে — দেখে ঠিক করে নিন, যোগ/বাদ করা যাবে।",
                        fontSize = 12.sp, fontFamily = NotoSansBengali,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                    if (tags.isEmpty()) {
                        Text("ট্যাগ নেই — ট্যাগ না থাকলে ভিডিও শুধু Study-তে থাকবে, প্রশ্নের ব্যাখ্যায় আসবে না।",
                            fontSize = 12.sp, fontFamily = NotoSansBengali,
                            color = Color(0xFFD97706), fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(8.dp))
                    } else {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            tags.forEach { tag ->
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = Color(0xFF4F46E5).copy(alpha = 0.12f),
                                    border = androidx.compose.foundation.BorderStroke(
                                        1.dp, Color(0xFF4F46E5).copy(alpha = 0.45f))
                                ) {
                                    Row(
                                        Modifier.padding(start = 12.dp, end = 6.dp,
                                            top = 6.dp, bottom = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(tag, fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = NotoSansBengali)
                                        Spacer(Modifier.width(4.dp))
                                        Text("✕", fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFFDC2626),
                                            modifier = Modifier.clip(CircleShape)
                                                .clickable {
                                                    tagsTouched = true
                                                    tags = tags - tag
                                                }
                                                .padding(horizontal = 6.dp, vertical = 2.dp))
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                    }
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = newTag, onValueChange = { newTag = it },
                            label = { Text("নতুন ট্যাগ যোগ করুন") },
                            placeholder = { Text("যেমন: no sooner had") },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                                .bringIntoViewOnFocus(tagBring, scope),
                            singleLine = true
                        )
                        Button(
                            enabled = newTag.isNotBlank(),
                            shape = RoundedCornerShape(50),
                            onClick = {
                                tagsTouched = true
                                val added = newTag.split(",")
                                    .map { it.trim() }.filter { it.isNotBlank() }
                                tags = (tags + added)
                                    .distinctBy { it.lowercase() }
                                newTag = ""
                            }
                        ) { Text("যোগ করুন", fontFamily = NotoSansBengali,
                            fontWeight = FontWeight.Bold) }
                    }

                    // ── সব ট্যাগ মিলতে হবে (AND) টগল ──
                    Spacer(Modifier.height(10.dp))
                    Row(
                        Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { matchAllTags = !matchAllTags }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(checked = matchAllTags,
                            onCheckedChange = { matchAllTags = it })
                        Column(Modifier.weight(1f)) {
                            Text("সব ট্যাগ একসাথে মিলতে হবে",
                                fontWeight = FontWeight.ExtraBold, fontSize = 14.sp,
                                fontFamily = NotoSansBengali)
                            Text(
                                if (matchAllTags)
                                    "চালু: সব ট্যাগ প্রশ্নে থাকলেই ভিডিও আসবে — যেমন মিশ্রণ + অনুপাত দুটোই লাগবে, শুধু একটা থাকলে আসবে না।"
                                else
                                    "বন্ধ: যেকোনো একটা ট্যাগ মিললেই ভিডিও আসবে।",
                                fontSize = 12.sp, fontFamily = NotoSansBengali,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // ── Exclude ট্যাগ: এগুলো থাকলে ভিডিও আসবে না ──
                    Spacer(Modifier.height(10.dp))
                    Text("🚫 Exclude ট্যাগ (থাকলে আসবে না)",
                        fontWeight = FontWeight.ExtraBold, fontSize = 14.sp,
                        fontFamily = NotoSansBengali)
                    Text("প্রশ্নে এই শব্দ থাকলে ভিডিওটা ওই প্রশ্নে আসবে না।",
                        fontSize = 12.sp, fontFamily = NotoSansBengali,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                    if (excludeTags.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            excludeTags.forEach { tag ->
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = Color(0xFFDC2626).copy(alpha = 0.10f),
                                    border = androidx.compose.foundation.BorderStroke(
                                        1.dp, Color(0xFFDC2626).copy(alpha = 0.45f))
                                ) {
                                    Row(
                                        Modifier.padding(start = 12.dp, end = 6.dp,
                                            top = 6.dp, bottom = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(tag, fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = NotoSansBengali)
                                        Spacer(Modifier.width(4.dp))
                                        Text("✕", fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFFDC2626),
                                            modifier = Modifier.clip(CircleShape)
                                                .clickable { excludeTags = excludeTags - tag }
                                                .padding(horizontal = 6.dp, vertical = 2.dp))
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                    }
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = newExcludeTag, onValueChange = { newExcludeTag = it },
                            label = { Text("Exclude ট্যাগ যোগ করুন") },
                            placeholder = { Text("যেমন: লাভ-ক্ষতি") },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                        Button(
                            enabled = newExcludeTag.isNotBlank(),
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFFDC2626)),
                            onClick = {
                                val added = newExcludeTag.split(",")
                                    .map { it.trim() }.filter { it.isNotBlank() }
                                excludeTags = (excludeTags + added)
                                    .distinctBy { it.lowercase() }
                                newExcludeTag = ""
                            }
                        ) { Text("যোগ করুন", fontFamily = NotoSansBengali,
                            fontWeight = FontWeight.Bold) }
                    }

                    // ── ঐচ্ছিক বিষয়: দিলে শুধু ওই বিষয়ের প্রশ্নেই আসবে ──
                    Spacer(Modifier.height(12.dp))
                    Text("📚 শুধু এই বিষয়ের প্রশ্নে (ঐচ্ছিক)",
                        fontWeight = FontWeight.ExtraBold, fontSize = 14.sp,
                        fontFamily = NotoSansBengali)
                    Text(
                        if (matchSubject.isBlank())
                            "বাছা নেই — যেকোনো বিষয়ের প্রশ্নে মিললেই আসবে। বিষয় বাছলে শুধু ওই বিষয়েই আসবে, ফল আরও ঠিক হবে।"
                        else "শুধু \"$matchSubject\" বিষয়ের প্রশ্নেই আসবে। আবার চাপলে বাতিল।",
                        fontSize = 12.sp, fontFamily = NotoSansBengali,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TeacherVideoStore.sortedSubjects(subjects).forEach { subj ->
                            val active = matchSubject == subj
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = if (active) Color(0xFF059669)
                                    else MaterialTheme.colorScheme.surface,
                                border = androidx.compose.foundation.BorderStroke(
                                    1.dp,
                                    if (active) Color(0xFF059669)
                                    else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                                modifier = Modifier.clickable {
                                    hideKeyboard()
                                    matchSubject = if (active) "" else subj
                                }
                            ) {
                                Text(
                                    subj, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                                    fontFamily = NotoSansBengali,
                                    color = if (active) Color.White
                                        else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(
                                        horizontal = 12.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }

                    // ── ট্যাগ live preview-এর ফলাফল ──
                    if (tags.isNotEmpty()) {
                        Spacer(Modifier.height(12.dp))
                        val previewCount = tagPreviewCount
                        when {
                            previewCount == null -> Text(
                                "🔎 এই ট্যাগে কয়টা প্রশ্নে ভিডিও আসবে দেখা হচ্ছে…",
                                fontSize = 12.sp, fontFamily = NotoSansBengali,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            previewCount == 0 -> Column(
                                Modifier.fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0xFFFEF3C7))
                                    .border(1.dp, Color(0xFFF59E0B), RoundedCornerShape(12.dp))
                                    .padding(10.dp)
                            ) {
                                Text(
                                    "⚠️ এই ট্যাগে কোনো প্রশ্নে আসবে না — নিয়মের শব্দ যোগ করুন",
                                    fontSize = 13.sp, fontWeight = FontWeight.Bold,
                                    fontFamily = NotoSansBengali, color = Color(0xFF92400E)
                                )
                                Text(
                                    "প্রশ্নের লেখায় (বা হেডিংয়ে) যে শব্দ/phrase থাকে, ঠিক সেটাই ট্যাগে দিন — যেমন no sooner had, while, সমাস।",
                                    fontSize = 12.sp, fontFamily = NotoSansBengali,
                                    color = Color(0xFF92400E)
                                )
                            }
                            else -> Column(
                                Modifier.fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0xFFECFDF5))
                                    .border(1.dp, Color(0xFF10B981), RoundedCornerShape(12.dp))
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    "✅ এই ট্যাগে $previewCount টি প্রশ্নের ব্যাখ্যায় ভিডিওটা আসবে" +
                                        if (tagPreviewLoading) " (হালনাগাদ হচ্ছে…)" else "",
                                    fontSize = 13.sp, fontWeight = FontWeight.Bold,
                                    fontFamily = NotoSansBengali, color = Color(0xFF065F46)
                                )
                                if (tagPreviewExamples.isNotEmpty()) {
                                    Text("উদাহরণ:", fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = NotoSansBengali,
                                        color = Color(0xFF065F46))
                                    tagPreviewExamples.forEach { example ->
                                        Text("• $example", fontSize = 12.sp,
                                            fontFamily = NotoSansBengali,
                                            color = Color(0xFF065F46),
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            if (!canSave && !saving) Text(
                "সেভ করতে বাকি: " + missing.joinToString(", ") +
                    " — এগুলো দিলেই সেভ চালু হবে।",
                fontSize = 13.sp, fontWeight = FontWeight.Bold,
                fontFamily = NotoSansBengali, color = Color(0xFFDC2626)
            )
            Spacer(Modifier.height(24.dp))
            }
        }
    }

}
