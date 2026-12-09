package com.hanif.smartstudy.ui.sharevideo

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hanif.smartstudy.data.local.AppDatabase
import com.hanif.smartstudy.data.local.TeacherVideoStore
import com.hanif.smartstudy.util.QBankCategory
import kotlinx.coroutines.launch

/**
 * Facebook (বা যেকোনো অ্যাপ) থেকে Share করে আসা ভিডিও লিংক সেভ করার স্ক্রিন।
 * Quiz বিষয় → টপিক (না থাকলে এখান থেকেই নতুন টপিক তৈরি) অথবা QBank পদবী (ফিক্সড)।
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShareVideoScreen(sharedText: String, onDone: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val url = remember(sharedText) {
        Regex("https?://\\S+").find(sharedText)?.value?.trimEnd('.', ',', ')') ?: sharedText.trim()
    }
    var title by remember { mutableStateOf(sharedText.replace(url, "").trim().take(120)) }
    var tab by remember { mutableStateOf(0) } // 0 = Quiz টপিক, 1 = QBank পদবী

    var subjects by remember { mutableStateOf<List<String>>(emptyList()) }
    var topicsBySubject by remember { mutableStateOf<Map<String, List<String>>>(emptyMap()) }
    var selectedSubject by remember { mutableStateOf<String?>(null) }
    var selectedTopic by remember { mutableStateOf<String?>(null) }
    var newTopic by remember { mutableStateOf("") }
    var creatingTopic by remember { mutableStateOf(false) }
    var selectedCategory by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    var savedMsg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        val dao = AppDatabase.getInstance(context).referenceDao()
        val subs = dao.getSubjectsBySheet("Quiz")
        val custom = TeacherVideoStore.loadCustomTopics(context)
        val map = mutableMapOf<String, MutableList<String>>()
        for (s in subs) {
            map[s.name] = dao.getTopicsForSubject(s.subjectId).map { it.name }.toMutableList()
        }
        for (c in custom) {
            val list = map.getOrPut(c.subjectName) { mutableListOf() }
            if (c.topicName !in list) list.add(c.topicName)
        }
        subjects = map.keys.sorted()
        topicsBySubject = map
    }

    val canSave = !saving && url.isNotBlank() && when (tab) {
        0 -> selectedSubject != null &&
            (if (creatingTopic) newTopic.isNotBlank() else selectedTopic != null)
        else -> selectedCategory != null
    }

    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            Text("শিক্ষকের ভিডিও যোগ করুন", fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text(url, fontSize = 13.sp, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = title, onValueChange = { title = it },
                label = { Text("ভিডিওর নাম") },
                placeholder = { Text("যেমন: Gerund vs Participle") },
                modifier = Modifier.fillMaxWidth(), singleLine = true
            )
            Spacer(Modifier.height(12.dp))
            TabRow(selectedTabIndex = tab) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Quiz টপিক") })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("QBank পদবী") })
            }
            Spacer(Modifier.height(8.dp))

            Box(Modifier.weight(1f)) {
                if (tab == 0) {
                    LazyColumn {
                        if (subjects.isEmpty()) item {
                            Text("বিষয়ের তালিকা লোড হচ্ছে… (প্রথমবার অ্যাপ খুলে Quiz-এ ঢুকলে তালিকা তৈরি হবে)")
                        }
                        items(subjects) { subject ->
                            val expanded = selectedSubject == subject
                            ListItem(
                                headlineContent = {
                                    Text(subject, fontWeight = if (expanded) FontWeight.Bold else FontWeight.Normal)
                                },
                                trailingContent = { Text(if (expanded) "▾" else "▸") },
                                modifier = Modifier.clickable {
                                    selectedSubject = if (expanded) null else subject
                                    selectedTopic = null; creatingTopic = false
                                }
                            )
                            if (expanded) {
                                val topics = topicsBySubject[subject].orEmpty()
                                topics.forEach { topic ->
                                    Row(Modifier.fillMaxWidth().clickable {
                                        selectedTopic = topic; creatingTopic = false
                                    }.padding(start = 32.dp)) {
                                        RadioButton(selected = !creatingTopic && selectedTopic == topic,
                                            onClick = { selectedTopic = topic; creatingTopic = false })
                                        Text(topic, Modifier.padding(top = 12.dp))
                                    }
                                }
                                Row(Modifier.fillMaxWidth().clickable { creatingTopic = true }
                                    .padding(start = 32.dp)) {
                                    RadioButton(selected = creatingTopic, onClick = { creatingTopic = true })
                                    Text("+ নতুন টপিক তৈরি করুন", Modifier.padding(top = 12.dp),
                                        color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                                }
                                if (creatingTopic) {
                                    OutlinedTextField(
                                        value = newTopic, onValueChange = { newTopic = it },
                                        label = { Text("নতুন টপিকের নাম") },
                                        modifier = Modifier.fillMaxWidth().padding(start = 32.dp, end = 8.dp),
                                        singleLine = true
                                    )
                                }
                            }
                        }
                    }
                } else {
                    LazyColumn {
                        item { Text("পদবী ফিক্সড — তালিকা থেকে বাছুন", fontSize = 13.sp) }
                        items(QBankCategory.ALL) { cat ->
                            Row(Modifier.fillMaxWidth().clickable { selectedCategory = cat }) {
                                RadioButton(selected = selectedCategory == cat,
                                    onClick = { selectedCategory = cat })
                                Text(cat, Modifier.padding(top = 12.dp))
                            }
                        }
                    }
                }
            }

            if (savedMsg != null) {
                Text(savedMsg!!, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = onDone, modifier = Modifier.weight(1f)) { Text("বাতিল") }
                Button(
                    enabled = canSave,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        saving = true
                        scope.launch {
                            val video = if (tab == 0) {
                                val topic = if (creatingTopic) newTopic.trim() else selectedTopic!!
                                if (creatingTopic) TeacherVideoStore.addCustomTopic(
                                    context, selectedSubject!!, topic)
                                TeacherVideoStore.Video(
                                    id = System.currentTimeMillis().toString(),
                                    title = title.ifBlank { "শিক্ষকের ভিডিও" }, url = url,
                                    kind = "quiz", subjectName = selectedSubject!!,
                                    topicName = topic, createdAt = System.currentTimeMillis()
                                )
                            } else {
                                TeacherVideoStore.Video(
                                    id = System.currentTimeMillis().toString(),
                                    title = title.ifBlank { "শিক্ষকের ভিডিও" }, url = url,
                                    kind = "qbank", category = selectedCategory!!,
                                    createdAt = System.currentTimeMillis()
                                )
                            }
                            TeacherVideoStore.addVideo(context, video)
                            savedMsg = "✅ সেভ হয়েছে"
                            saving = false
                            onDone()
                        }
                    }
                ) { Text(if (saving) "সেভ হচ্ছে…" else "সেভ করুন") }
            }
        }
    }
}

/** টপিক/পদবীর ভেতরে "শিক্ষকের ভিডিও" অংশ — কার্ডে চাপলে Facebook-এ খুলবে। */
@Composable
fun TeacherVideoSection(subject: String, subTopic: String, isQBank: Boolean) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var videos by remember(subject, subTopic, isQBank) {
        mutableStateOf<List<TeacherVideoStore.Video>>(emptyList())
    }
    LaunchedEffect(subject, subTopic, isQBank) {
        videos = TeacherVideoStore.loadVideos(context).filter { v ->
            if (isQBank) v.kind == "qbank" && v.category == QBankCategory.selected
            else v.kind == "quiz" && v.subjectName == subject && v.topicName == subTopic
        }
    }
    if (videos.isEmpty()) return
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text("🎬 শিক্ষকের ভিডিও (${videos.size})", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        Spacer(Modifier.height(6.dp))
        videos.forEach { v ->
            Card(
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp).clickable {
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(v.url)))
                    }
                }
            ) {
                Row(Modifier.padding(12.dp)) {
                    Text("▶", fontSize = 22.sp, color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(v.title, fontWeight = FontWeight.Bold)
                        Text(v.url, fontSize = 12.sp, maxLines = 1)
                    }
                    TextButton(onClick = {
                        scope.launch {
                            TeacherVideoStore.deleteVideo(context, v.id)
                            videos = videos.filterNot { it.id == v.id }
                        }
                    }) { Text("মুছুন") }
                }
            }
        }
    }
}
