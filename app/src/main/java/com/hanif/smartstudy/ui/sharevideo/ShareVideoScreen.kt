package com.hanif.smartstudy.ui.sharevideo

import android.webkit.WebView
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.hanif.smartstudy.data.local.TeacherVideoStore
import com.hanif.smartstudy.data.repository.ContentRepository
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hanif.smartstudy.viewmodel.StudyVideoViewModel
import kotlinx.coroutines.Dispatchers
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

private fun isNew(createdAt: Long): Boolean =
    createdAt > 0 && System.currentTimeMillis() - createdAt < 7L * 24 * 3600 * 1000

@Composable
private fun NewBadge() {
    Box(
        Modifier.clip(RoundedCornerShape(6.dp)).background(Color(0xFFDC2626))
            .padding(horizontal = 7.dp, vertical = 2.dp)
    ) { Text("নতুন", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
}

@Composable
fun StudyVideoScreen(
    vm: StudyVideoViewModel = viewModel()
) {
    // ── NAV-FIX: ভিডিও/বিষয়/টপিক এখন VM-এ একবার লোড হয় (একটাই state update) —
    // ট্যাবে ঢুকলেই আবার DataStore+Gson নয়; বেছে-নেওয়া বিষয়/টপিকও ট্যাব বদলে টিকে থাকে ──
    val state by vm.state.collectAsState()
    val selectedSubject by vm.selectedSubject.collectAsState()
    val selectedTopic by vm.selectedTopic.collectAsState()
    var newSubject by remember { mutableStateOf("") }
    var newTopic by remember { mutableStateOf("") }
    var playing by remember { mutableStateOf<TeacherVideoStore.Video?>(null) }

    val subjects = state.subjects
    val topics = selectedSubject?.let { state.topicsBySubject[it] } ?: emptyList()
    val videos = if (selectedSubject != null && selectedTopic != null)
        state.allVideos.filter { it.subjectName == selectedSubject && it.topicName == selectedTopic }
    else emptyList()

    playing?.let { v ->
        InAppVideoPlayer(
            title = v.title.ifBlank { v.topicName }, url = v.url,
            onClose = { playing = null; vm.refresh() },
            coverId = v.id,
            onCoverCaptured = { path -> vm.updateVideoCover(v.id, path) }
        )
        return
    }

    BackHandler(enabled = selectedTopic != null || selectedSubject != null) { vm.back() }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text(
            when {
                selectedTopic != null -> "🎬 $selectedSubject › $selectedTopic"
                selectedSubject != null -> "📖 $selectedSubject"
                else -> "📖 Study — শিক্ষকের ভিডিও"
            },
            fontSize = 20.sp, fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(14.dp))

        when {
            selectedTopic != null -> {
                if (videos.isEmpty()) Text("এই টপিকে এখনো ভিডিও নেই।")
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(videos) { v -> VideoCard(v, onPlay = { playing = v }, onDelete = {
                        vm.deleteVideo(v.id)
                    }) }
                }
            }
            selectedSubject != null -> {
                if (topics.isEmpty()) Text("এই বিষয়ে এখনো টপিক নেই — নিচে যোগ করুন।")
                LazyColumn(Modifier.weight(1f)) {
                    items(topics) { topic ->
                        ListItem(
                            headlineContent = { Text(topic) },
                            trailingContent = {
                                TextButton(onClick = {
                                    vm.deleteTopic(selectedSubject!!, topic)
                                }) { Text("মুছুন") }
                            },
                            modifier = Modifier.clickable { vm.selectTopic(topic) }
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                if (subjects.isEmpty()) Text("এখনো কোনো বিষয় নেই — নিচে প্রথম বিষয় যোগ করুন।")
                LazyColumn(Modifier.weight(1f)) {
                    items(subjects) { subject ->
                        ListItem(
                            headlineContent = { Text(subject, fontWeight = FontWeight.Bold) },
                            trailingContent = {
                                TextButton(onClick = {
                                    vm.deleteSubject(subject)
                                }) { Text("মুছুন") }
                            },
                            modifier = Modifier.clickable { vm.selectSubject(subject) }
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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

/** ভিডিও কার্ড — কভার ছবি (ধরা ফ্রেম থাকলে সেটাই, নাহলে thumbnail), প্লে বাটন, নতুন ব্যাজ। */
@Composable
private fun VideoCard(
    v: TeacherVideoStore.Video,
    onPlay: () -> Unit,
    onDelete: () -> Unit
) {
    var thumbnail by remember(v.url) { mutableStateOf<String?>(null) }
    LaunchedEffect(v.url) { if (v.coverPath.isBlank()) thumbnail = fetchThumbnail(v.url) }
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
                } else if (thumbnail != null) {
                    AsyncImage(
                        model = thumbnail, contentDescription = null,
                        contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()
                    )
                }
                Text("▶", color = Color.White, fontSize = 40.sp)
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
                TextButton(onClick = onDelete) { Text("মুছুন") }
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


/** চিপ-গ্রিড পিকার — লম্বা লিস্টের বদলে এক নজরে সব, কম স্ক্রল। */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChipPicker(
    label: String, items: List<String>, selected: String?,
    createLabel: String, emptyText: String, maxHeightDp: Int = 240,
    onPick: (String) -> Unit, onCreate: () -> Unit
) {
    Card(shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(label, fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.weight(1f))
                if (selected != null) Text("✓ $selected", fontSize = 12.sp,
                    color = Color(0xFF16A34A), fontWeight = FontWeight.Bold, maxLines = 1)
            }
            Spacer(Modifier.height(10.dp))
            if (items.isEmpty()) {
                Text(emptyText, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Box(Modifier.heightIn(max = maxHeightDp.dp).verticalScroll(rememberScrollState())) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items.forEach { item ->
                            val isSel = item == selected
                            val (icon, color) = subjectStyle(item)
                            Box(
                                Modifier.clip(RoundedCornerShape(50))
                                    .background(if (isSel) color else MaterialTheme.colorScheme.surface)
                                    .border(1.dp, if (isSel) color else color.copy(alpha = 0.45f), RoundedCornerShape(50))
                                    .clickable { onPick(item) }
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Text("$icon $item", fontSize = 13.sp,
                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isSel) Color.White else MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = onCreate) { Text(createLabel, fontWeight = FontWeight.Bold) }
        }
    }
}

/** Facebook থেকে Share করে আসা ভিডিও Study-তে সেভ করার স্ক্রিন।
 *  উপরে ভিডিও প্রিভিউ চলে — অংক স্পষ্ট জায়গায় pause করে
 *  "এই ফ্রেমটা কভার করো" ট্যাপ করলেই সেই ফ্রেম কার্ডের কভার।
 *  নাম ঐচ্ছিক (ছবিই পরিচয়)। বিষয়/টপিক সার্ভারের তালিকা থেকে ড্রপডাউনে। */
@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun ShareVideoScreen(sharedText: String, onDone: () -> Unit) {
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

    // ক্রপ এডিটর খোলা থাকলে ব্যাক চাপলে এডিটরই বন্ধ হবে (temp মুছে), স্ক্রিন নয়
    BackHandler(enabled = cropTempPath != null) {
        cropTempPath?.let { runCatching { File(it).delete() } }
        cropTempPath = null
    }

    LaunchedEffect(Unit) {
        val repo = ContentRepository(context.applicationContext)
        val refSubjects = runCatching { repo.getRoomSubjectsRefBySheet("Quiz") }.getOrDefault(emptyList())
        val serverNames = refSubjects.map { it.name }.filter { it.isNotBlank() }
        val questionNames = runCatching { repo.getRoomQuestionSubjects("Quiz") }.getOrDefault(emptyList())
        val localNames = TeacherVideoStore.loadSubjects(context)
        subjects = (serverNames + questionNames + localNames).distinct()
        val bySubject = mutableMapOf<String, List<String>>()
        for (subject in subjects) {
            val refTopics = mutableListOf<String>()
            for (ent in refSubjects.filter { it.name == subject }) {
                val rows = runCatching { repo.getRoomTopicsForSubject(ent.subjectId) }
                    .getOrDefault(emptyList())
                refTopics.addAll(rows.map { it.name })
            }
            val qTopics = runCatching { repo.getRoomQuestionSubTopics("Quiz", subject) }
                .getOrDefault(emptyList())
            bySubject[subject] = (refTopics + qTopics + topicsOf(context, subject))
                .filter { it.isNotBlank() }.distinct()
        }
        topicsBySubject = bySubject
        loadingList = false
        if (subjects.isEmpty()) creatingSubject = true
    }

    val subjectFinal = if (creatingSubject) newSubject.trim() else selectedSubject
    val topicFinal = if (creatingSubject || creatingTopic) newTopic.trim() else selectedTopic
    // নাম ঐচ্ছিক — বিষয় ও টপিক বাছলেই সেভ চালু
    val canSave = !saving && url.isNotBlank() &&
        !subjectFinal.isNullOrBlank() && !topicFinal.isNullOrBlank()

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize()) {
            // Sticky হেডার — স্ক্রল করলেও সেভ বাটনের লাইন উপরে আটকে থাকবে
            Row(
                Modifier.fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("📖 Study-তে ভিডিও যোগ করুন", fontSize = 18.sp,
                    fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                TextButton(onClick = onDone) { Text("বাতিল") }
                Button(
                    enabled = canSave, shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF5A623)),
                    onClick = {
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
                                coverPath = coverPath
                            ))
                            saving = false
                            onDone()
                        }
                    }
                ) { Text(if (saving) "সেভ হচ্ছে…" else "সেভ করুন", color = Color.White, fontWeight = FontWeight.Bold) }
            }
            HorizontalDivider()
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState())
                    .imePadding().padding(16.dp)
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
                        onWebViewReady = { previewWebView = it }
                    )
                    if (coverPath.isNotBlank()) {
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
                "অংক স্পষ্ট দেখা যাচ্ছে এমন জায়গায় ভিডিও pause করে বাটনটা চাপুন — ক্রপ স্ক্রিন খুলবে, সেখানে ঠিক করে নিন কোন অংশটা কভার হবে।",
                fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp)
            )
            if (coverPath.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                AsyncImage(
                    model = File(coverPath), contentDescription = "কভার",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().aspectRatio(16f / 10f)
                        .clip(RoundedCornerShape(16.dp))
                )
            }
            Spacer(Modifier.height(16.dp))

            val titleBring = remember { BringIntoViewRequester() }
            OutlinedTextField(
                value = title, onValueChange = { title = it },
                label = { Text("ভিডিওর নাম (ঐচ্ছিক)") },
                placeholder = { Text("খালি রাখলেও চলবে — ছবিই পরিচয়") },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().bringIntoViewRequester(titleBring)
                    .onFocusChanged { if (it.isFocused) scope.launch { titleBring.bringIntoView() } },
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

            if (!creatingSubject) {
                ChipPicker(
                    label = "📚 বিষয় বাছুন", items = subjects, selected = selectedSubject,
                    createLabel = "+ নতুন বিষয় তৈরি করুন",
                    emptyText = "বিষয়ের তালিকা আসছে…",
                    onPick = { selectedSubject = it; selectedTopic = null; creatingTopic = false },
                    onCreate = { creatingSubject = true }
                )
            } else {
                Text("নতুন বিষয়", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = newSubject, onValueChange = { newSubject = it },
                    label = { Text("নতুন বিষয়ের নাম") }, shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(), singleLine = true
                )
                if (subjects.isNotEmpty()) TextButton(onClick = { creatingSubject = false }) {
                    Text("তালিকা থেকে বাছুন")
                }
            }
            Spacer(Modifier.height(16.dp))

            if (creatingSubject || creatingTopic) {
                Text("টপিক", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = newTopic, onValueChange = { newTopic = it },
                    label = { Text(if (creatingSubject) "টপিকের নাম" else "নতুন টপিকের নাম") },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(), singleLine = true
                )
                if (!creatingSubject) TextButton(onClick = { creatingTopic = false }) {
                    Text("তালিকা থেকে বাছুন")
                }
            } else {
                ChipPicker(
                    label = "🎯 টপিক বাছুন",
                    items = selectedSubject?.let { topicsBySubject[it].orEmpty() } ?: emptyList(),
                    selected = selectedTopic,
                    createLabel = "+ নতুন টপিক তৈরি করুন",
                    emptyText = if (selectedSubject == null) "আগে উপরে বিষয় বাছুন" else "এই বিষয়ে টপিক নেই — নতুন তৈরি করুন",
                    onPick = { selectedTopic = it },
                    onCreate = { creatingTopic = true }
                )
            }
            Spacer(Modifier.height(20.dp))
            if (!canSave) Text(
                "বিষয় ও টপিক বাছলেই সেভ চালু হবে।",
                fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(24.dp))
            }
        }
    }

    // ক্রপ এডিটর — ফ্রেম ধরার পর সরাসরি সেভ না করে এখানে ঠিক করা হয়
    cropTempPath?.let { temp ->
        CoverCropEditor(
            coverId = videoId,
            tempPath = temp,
            onConfirm = { finalPath ->
                cropTempPath = null
                coverPath = finalPath
                Toast.makeText(context, "কভার বসেছে ✅", Toast.LENGTH_SHORT).show()
            },
            onCancel = {
                runCatching { File(temp).delete() }
                cropTempPath = null
            }
        )
    }
}
