package com.hanif.smartstudy.ui.sharevideo

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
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
import com.hanif.smartstudy.data.local.TeacherVideoStore
import kotlinx.coroutines.launch

/**
 * Study সেকশন — শিক্ষকের ভিডিওর আলাদা জায়গা। বিষয় → টপিক → ভিডিও কার্ড।
 * বিষয়/টপিক নিজে যোগ করা যায়; কার্ডে চাপলে অ্যাপের ভেতরেই ভিডিও চলবে।
 * Share স্ক্রিনও একই বিষয়/টপিক তালিকা ব্যবহার করে।
 */

private suspend fun topicsOf(context: android.content.Context, subject: String): List<String> =
    (TeacherVideoStore.loadCustomTopics(context).filter { it.subjectName == subject }.map { it.topicName } +
        TeacherVideoStore.loadVideos(context).filter { it.subjectName == subject }.map { it.topicName })
        .filter { it.isNotBlank() }.distinct().sorted()

@Composable
fun StudyVideoScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var subjects by remember { mutableStateOf<List<String>>(emptyList()) }
    var selectedSubject by remember { mutableStateOf<String?>(null) }
    var topics by remember { mutableStateOf<List<String>>(emptyList()) }
    var selectedTopic by remember { mutableStateOf<String?>(null) }
    var videos by remember { mutableStateOf<List<TeacherVideoStore.Video>>(emptyList()) }
    var newSubject by remember { mutableStateOf("") }
    var newTopic by remember { mutableStateOf("") }
    var reload by remember { mutableStateOf(0) }
    var playing by remember { mutableStateOf<TeacherVideoStore.Video?>(null) }

    playing?.let { v ->
        InAppVideoPlayer(title = v.title, url = v.url, onClose = { playing = null })
        return
    }

    LaunchedEffect(reload, selectedSubject, selectedTopic) {
        subjects = TeacherVideoStore.loadSubjects(context)
        topics = selectedSubject?.let { topicsOf(context, it) } ?: emptyList()
        videos = if (selectedSubject != null && selectedTopic != null)
            TeacherVideoStore.loadVideos(context).filter {
                it.subjectName == selectedSubject && it.topicName == selectedTopic
            } else emptyList()
    }
    BackHandler(enabled = selectedTopic != null || selectedSubject != null) {
        if (selectedTopic != null) selectedTopic = null else selectedSubject = null
    }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text(
            when {
                selectedTopic != null -> "🎬 $selectedSubject › $selectedTopic"
                selectedSubject != null -> "📖 $selectedSubject"
                else -> "📖 Study — শিক্ষকের ভিডিও"
            },
            fontSize = 20.sp, fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(4.dp))
        Text(
            "Facebook-এ ভালো ভিডিও পেলে Share → Smart Study চেপে এখানে যোগ করুন।",
            fontSize = 13.sp
        )
        Spacer(Modifier.height(12.dp))

        when {
            selectedTopic != null -> {
                if (videos.isEmpty()) Text("এই টপিকে এখনো ভিডিও নেই।")
                LazyColumn(Modifier.weight(1f)) {
                    items(videos) { v ->
                        Card(
                            Modifier.fillMaxWidth().padding(bottom = 8.dp).clickable {
                                playing = v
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
                                    scope.launch { TeacherVideoStore.deleteVideo(context, v.id); reload++ }
                                }) { Text("মুছুন") }
                            }
                        }
                    }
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
                                    scope.launch {
                                        TeacherVideoStore.deleteTopic(context, selectedSubject!!, topic); reload++
                                    }
                                }) { Text("মুছুন") }
                            },
                            modifier = Modifier.clickable { selectedTopic = topic }
                        )
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(newTopic, { newTopic = it }, label = { Text("নতুন টপিক") },
                        modifier = Modifier.weight(1f), singleLine = true)
                    Button(enabled = newTopic.isNotBlank(), onClick = {
                        scope.launch {
                            TeacherVideoStore.addCustomTopic(context, selectedSubject!!, newTopic.trim())
                            newTopic = ""; reload++
                        }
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
                                    scope.launch { TeacherVideoStore.deleteSubject(context, subject); reload++ }
                                }) { Text("মুছুন") }
                            },
                            modifier = Modifier.clickable { selectedSubject = subject }
                        )
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(newSubject, { newSubject = it }, label = { Text("নতুন বিষয়") },
                        modifier = Modifier.weight(1f), singleLine = true)
                    Button(enabled = newSubject.isNotBlank(), onClick = {
                        scope.launch {
                            TeacherVideoStore.addSubject(context, newSubject.trim())
                            newSubject = ""; reload++
                        }
                    }, modifier = Modifier.padding(top = 8.dp)) { Text("যোগ করুন") }
                }
            }
        }
    }
}

/** Facebook থেকে Share করে আসা ভিডিও Study-তে সেভ করার স্ক্রিন। */
@Composable
fun ShareVideoScreen(sharedText: String, onDone: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val url = remember(sharedText) {
        Regex("https?://\\S+").find(sharedText)?.value?.trimEnd('.', ',', ')') ?: sharedText.trim()
    }
    var title by remember { mutableStateOf(sharedText.replace(url, "").trim().take(120)) }
    var subjects by remember { mutableStateOf<List<String>>(emptyList()) }
    var topicsBySubject by remember { mutableStateOf<Map<String, List<String>>>(emptyMap()) }
    var selectedSubject by remember { mutableStateOf<String?>(null) }
    var selectedTopic by remember { mutableStateOf<String?>(null) }
    var newSubject by remember { mutableStateOf("") }
    var creatingSubject by remember { mutableStateOf(false) }
    var newTopic by remember { mutableStateOf("") }
    var creatingTopic by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        subjects = TeacherVideoStore.loadSubjects(context)
        topicsBySubject = subjects.associateWith { topicsOf(context, it) }
        if (subjects.isEmpty()) creatingSubject = true
    }

    val subjectFinal = if (creatingSubject) newSubject.trim() else selectedSubject
    val topicFinal = if (creatingTopic) newTopic.trim() else selectedTopic
    val canSave = !saving && url.isNotBlank() &&
        !subjectFinal.isNullOrBlank() && !topicFinal.isNullOrBlank()

    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            Text("📖 Study-তে ভিডিও যোগ করুন", fontSize = 20.sp, fontWeight = FontWeight.Bold)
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
            Text("বিষয় বাছুন", fontWeight = FontWeight.Bold)
            Box(Modifier.weight(1f)) {
                LazyColumn {
                    items(subjects) { subject ->
                        val expanded = !creatingSubject && selectedSubject == subject
                        ListItem(
                            headlineContent = {
                                Text(subject, fontWeight = if (expanded) FontWeight.Bold else FontWeight.Normal)
                            },
                            trailingContent = { Text(if (expanded) "▾" else "▸") },
                            modifier = Modifier.clickable {
                                creatingSubject = false
                                selectedSubject = if (expanded) null else subject
                                selectedTopic = null; creatingTopic = false
                            }
                        )
                        if (expanded) {
                            topicsBySubject[subject].orEmpty().forEach { topic ->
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
                    item {
                        Row(Modifier.fillMaxWidth().clickable { creatingSubject = true }) {
                            RadioButton(selected = creatingSubject, onClick = { creatingSubject = true })
                            Text("+ নতুন বিষয় তৈরি করুন", Modifier.padding(top = 12.dp),
                                color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                        }
                        if (creatingSubject) {
                            Column {
                                OutlinedTextField(
                                    value = newSubject, onValueChange = { newSubject = it },
                                    label = { Text("নতুন বিষয়ের নাম") },
                                    modifier = Modifier.fillMaxWidth(), singleLine = true
                                )
                                Spacer(Modifier.height(8.dp))
                                OutlinedTextField(
                                    value = newTopic, onValueChange = { newTopic = it },
                                    label = { Text("টপিকের নাম") },
                                    modifier = Modifier.fillMaxWidth(), singleLine = true
                                )
                            }
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = onDone, modifier = Modifier.weight(1f)) { Text("বাতিল") }
                Button(
                    enabled = canSave, modifier = Modifier.weight(1f),
                    onClick = {
                        saving = true
                        scope.launch {
                            TeacherVideoStore.addSubject(context, subjectFinal!!)
                            TeacherVideoStore.addCustomTopic(context, subjectFinal, topicFinal!!)
                            TeacherVideoStore.addVideo(context, TeacherVideoStore.Video(
                                id = System.currentTimeMillis().toString(),
                                title = title.ifBlank { "শিক্ষকের ভিডিও" }, url = url,
                                kind = "study", subjectName = subjectFinal,
                                topicName = topicFinal, createdAt = System.currentTimeMillis()
                            ))
                            saving = false
                            onDone()
                        }
                    }
                ) { Text(if (saving) "সেভ হচ্ছে…" else "সেভ করুন") }
            }
        }
    }
}
