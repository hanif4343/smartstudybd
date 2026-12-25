package com.hanif.smartstudy.ui.sharevideo

import androidx.compose.foundation.background
import androidx.compose.foundation.verticalScroll
import kotlinx.coroutines.launch
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.hanif.smartstudy.data.local.TeacherVideoStore
import com.hanif.smartstudy.ui.theme.NotoSansBengali
import java.io.File

/**
 * প্রশ্নের ব্যাখ্যার ভেতরে মিলে-যাওয়া শিক্ষকের ভিডিও (মালিকের নির্দেশ 2026-12-14)।
 *
 * মিলের নিয়ম TeacherVideoStore.matchesQuestion-এ: প্রশ্নের stem বা
 * groupHeading-এ ট্যাগের শব্দ/phrase থাকলেই আসে (অপশনে থাকলে নয়, শুধু
 * টপিক মিললে সব প্রশ্নে নয়); exactMatch টিক থাকলে হুবহু মিললেই আসে।
 * মিল না থাকলে কিছুই রেন্ডার হয় না — ব্যাখ্যা আগের মতোই থাকে।
 * কার্ডে চাপলে existing InAppVideoPlayer ফুলস্ক্রিনে খোলে।
 */
@Composable
fun ExplanationVideoSection(questionStem: String, groupHeading: String = "", questionSubject: String = "", isAdmin: Boolean = false) {
    val context = LocalContext.current
    var playing by remember { mutableStateOf<TeacherVideoStore.Video?>(null) }
    var editing by remember { mutableStateOf<TeacherVideoStore.Video?>(null) }
    val scope = rememberCoroutineScope()
    var videos by remember(questionStem, groupHeading) {
        mutableStateOf(TeacherVideoStore.cachedVideosOrNull() ?: emptyList())
    }
    LaunchedEffect(questionStem, groupHeading) {
        if (TeacherVideoStore.cachedVideosOrNull() == null) {
            videos = TeacherVideoStore.loadVideos(context)
        }
    }
    // groupHeading-ও stem-এর অংশ — multi-part প্রশ্নে নিয়মের শব্দ হেডিংয়ে থাকে
    val matched = remember(videos, questionStem, groupHeading, questionSubject) {
        TeacherVideoStore.matchingVideos(videos, questionStem, groupHeading, questionSubject)
    }
    if ((questionStem.isBlank() && groupHeading.isBlank()) || matched.isEmpty()) return

    Column(Modifier.fillMaxWidth().padding(top = 10.dp)) {
        Text(
            "🎬 এই প্রশ্নের জন্য ভিডিও",
            fontSize = 13.sp, fontWeight = FontWeight.ExtraBold,
            fontFamily = NotoSansBengali, color = Color(0xFF4F46E5)
        )
        Spacer(Modifier.height(6.dp))
        matched.forEach { v ->
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF4F46E5).copy(alpha = 0.08f)),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF4F46E5).copy(alpha = 0.30f)),
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                    .clickable { playing = v }
            ) {
                Row(
                    Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val coverFile = v.coverPath.takeIf { it.isNotBlank() }
                        ?.let { File(it) }?.takeIf { it.exists() }
                    Box(
                        Modifier.size(width = 84.dp, height = 56.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF1E3A8A)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (coverFile != null) {
                            AsyncImage(
                                model = coverFile, contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Box(
                            Modifier.size(30.dp).clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.55f)),
                            contentAlignment = Alignment.Center
                        ) { Text("▶", color = Color.White, fontSize = 14.sp) }
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            v.title.ifBlank { v.topicName },
                            fontSize = 14.sp, fontWeight = FontWeight.Bold,
                            fontFamily = NotoSansBengali, maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            listOf(v.subjectName, v.topicName)
                                .filter { it.isNotBlank() }.joinToString(" · "),
                            fontSize = 11.sp, fontFamily = NotoSansBengali,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                        // কোন ট্যাগে মিলেছে — যাতে বোঝা যায় ভিডিওটা কেন এসেছে
                        TeacherVideoStore.matchedTag(v, questionStem, groupHeading, questionSubject)?.let { tag ->
                            Text(
                                "মিলেছে ট্যাগ: $tag",
                                fontSize = 11.sp, fontWeight = FontWeight.Bold,
                                fontFamily = NotoSansBengali,
                                color = Color(0xFF059669),
                                maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                // স্পষ্ট "ভিডিও দেখুন" বাটন-সারি — শুধু কার্ডে চাপার উপর নির্ভর নয়
                Row(
                    Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, bottom = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        Modifier.weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF4F46E5))
                            .clickable { playing = v }
                            .padding(vertical = 9.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "▶ ভিডিও দেখুন", color = Color.White, fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold, fontFamily = NotoSansBengali
                        )
                    }
                    // Admin: এই প্রশ্নের নিচ থেকেই ট্যাগ/বিষয়/টপিক edit (2026-12-25)
                    if (isAdmin) {
                        Row(
                            Modifier.clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF059669))
                                .clickable { editing = v }
                                .padding(horizontal = 14.dp, vertical = 9.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "✎ ট্যাগ edit", color = Color.White, fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold, fontFamily = NotoSansBengali
                            )
                        }
                    }
                }
            }
        }
    }

    editing?.let { v ->
        VideoTagEditDialog(
            video = v,
            questionSubject = questionSubject,
            onDismiss = { editing = null },
            onSave = { updated ->
                editing = null
                scope.launch {
                    // updateVideo: ফোনে save + server sync schedule (updatedAt নতুন, serverSynced=false)
                    TeacherVideoStore.updateVideo(context, updated)
                    videos = TeacherVideoStore.loadVideos(context)
                    android.widget.Toast.makeText(
                        context, "ভিডিওর ট্যাগ/বিষয় save হয়েছে — server-এ sync হবে",
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                }
            }
        )
    }

    playing?.let { v ->
        Dialog(
            onDismissRequest = { playing = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            InAppVideoPlayer(
                title = v.title.ifBlank { v.topicName }, url = v.url,
                onClose = { playing = null }
            )
        }
    }
}

/**
 * Admin ট্যাগ-edit ডায়ালগ (2026-12-25): ভিডিও কোনো প্রশ্নের নিচে এলে সেখান
 * থেকেই বিষয়/টপিক/ট্যাগ বদলানো যায়। বিষয় বাছলে subjectName-এর সাথে
 * matchSubject-ও বসে — ভিডিও তখন শুধু ওই বিষয়ের প্রশ্নেই আসবে (একই কথা
 * অন্য বিষয়ে থাকলেও নয়)। "সব বিষয়" বাছলে matchSubject ফাঁকা থাকে।
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun VideoTagEditDialog(
    video: TeacherVideoStore.Video,
    questionSubject: String,
    onDismiss: () -> Unit,
    onSave: (TeacherVideoStore.Video) -> Unit
) {
    val context = LocalContext.current
    val fixedSubjects = listOf(
        "বাংলা সাহিত্য", "বাংলা ব্যাকরণ", "English literature", "English grammar",
        "পাটিগণিত", "বীজগণিত", "জ্যামিতি", "বাংলাদেশ বিষয়াবলী",
        "আন্তর্জাতিক বিষয়াবলী", "কম্পিউটার", "সাধারণ জ্ঞান"
    )
    var subjects by remember { mutableStateOf(fixedSubjects) }
    var customTopics by remember { mutableStateOf<List<TeacherVideoStore.CustomTopic>>(emptyList()) }
    LaunchedEffect(Unit) {
        subjects = TeacherVideoStore.sortedSubjects(
            fixedSubjects + TeacherVideoStore.loadSubjects(context) +
                listOf(video.subjectName, video.matchSubject, questionSubject)
        )
        customTopics = TeacherVideoStore.loadCustomTopics(context)
    }
    var subject by remember { mutableStateOf(video.matchSubject.ifBlank { video.subjectName }) }
    var topic by remember { mutableStateOf(video.topicName) }
    var tagsText by remember { mutableStateOf(video.tags.joinToString(", ")) }
    var excludeText by remember { mutableStateOf(video.excludeTags.joinToString(", ")) }
    var matchAll by remember { mutableStateOf(video.matchAllTags) }
    val topicOptions = remember(subject, customTopics) {
        (customTopics.filter { it.subjectName == subject }.map { it.topicName } +
            listOf(video.topicName)).filter { it.isNotBlank() }.distinct()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("✎ ভিডিওর ট্যাগ edit", fontFamily = NotoSansBengali,
                fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
        },
        text = {
            Column(
                Modifier.fillMaxWidth().heightIn(max = 520.dp)
                    .verticalScroll(androidx.compose.foundation.rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(video.title.ifBlank { video.topicName }, fontSize = 12.sp,
                    fontFamily = NotoSansBengali, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text("বিষয় বাছুন — ভিডিও শুধু এই বিষয়ের প্রশ্নেই আসবে",
                    fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = NotoSansBengali)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    // সব বিষয় = matchSubject ফাঁকা
                    FilterChip(
                        selected = subject.isBlank(),
                        onClick = { subject = "" },
                        label = { Text("সব বিষয়", fontFamily = NotoSansBengali, fontSize = 12.sp) }
                    )
                    subjects.forEach { s ->
                        FilterChip(
                            selected = subject == s,
                            onClick = { subject = s },
                            label = { Text(s, fontFamily = NotoSansBengali, fontSize = 12.sp) }
                        )
                    }
                }
                if (topicOptions.isNotEmpty()) {
                    Text("টপিক", fontSize = 12.sp, fontWeight = FontWeight.Bold,
                        fontFamily = NotoSansBengali)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        topicOptions.forEach { t ->
                            FilterChip(
                                selected = topic == t,
                                onClick = { topic = t },
                                label = { Text(t, fontFamily = NotoSansBengali, fontSize = 12.sp) }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = topic, onValueChange = { topic = it },
                    label = { Text("টপিকের নাম", fontFamily = NotoSansBengali) },
                    modifier = Modifier.fillMaxWidth(), singleLine = true
                )
                OutlinedTextField(
                    value = tagsText, onValueChange = { tagsText = it },
                    label = { Text("ট্যাগ (কমা দিয়ে আলাদা)", fontFamily = NotoSansBengali) },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = excludeText, onValueChange = { excludeText = it },
                    label = { Text("বাদ ট্যাগ — থাকলে আসবে না (কমা দিয়ে)", fontFamily = NotoSansBengali) },
                    modifier = Modifier.fillMaxWidth()
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(checked = matchAll, onCheckedChange = { matchAll = it })
                    Spacer(Modifier.width(8.dp))
                    Text("সব ট্যাগ একসাথে মিললেই আসবে", fontSize = 12.sp,
                        fontFamily = NotoSansBengali)
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(
                    video.copy(
                        subjectName = subject.ifBlank { video.subjectName },
                        matchSubject = subject,
                        topicName = topic.trim(),
                        tags = tagsText.split(",").map { it.trim() }.filter { it.isNotBlank() },
                        excludeTags = excludeText.split(",").map { it.trim() }.filter { it.isNotBlank() },
                        matchAllTags = matchAll
                    )
                )
            }) { Text("Save", fontFamily = NotoSansBengali, fontWeight = FontWeight.ExtraBold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("বাতিল", fontFamily = NotoSansBengali)
            }
        }
    )
}
