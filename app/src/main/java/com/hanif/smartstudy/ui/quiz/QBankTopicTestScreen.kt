package com.hanif.smartstudy.ui.quiz

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hanif.smartstudy.ui.theme.NotoSansBengali
import com.hanif.smartstudy.ui.theme.Indigo600
import com.hanif.smartstudy.viewmodel.QuizUiState
import com.hanif.smartstudy.viewmodel.QuizViewModel

private val QbttGreen = Color(0xFF059669)
private val QbttBlue = Color(0xFF3157D5)

private fun qbttBn(n: Int): String =
    n.toString().map { if (it in '0'..'9') '০' + (it - '0') else it }.joinToString("")

/**
 * QBank → "📝 টপিক টেস্ট": বিষয় → টপিক (প্রশ্নসংখ্যাসহ) → দৈর্ঘ্য বাছাই
 * (১০/২০/৫০/সব) → সিরিয়ালি টেস্ট → ফলাফল।
 *
 * টপিক টেস্ট প্রশ্নপত্র নয় — "মান নির্ণয় সংকলন QBank-এ আলাদা প্রশ্নপত্র নয়"
 * (মালিকের আগের নির্দেশ) বহাল থাকে; এখানে শুধু একটা টপিকের MCQ সিরিয়ালি আসে।
 * নতুন পাবলিশ লাগে না — টপিক+প্রশ্ন Room/CDN থেকেই আসে।
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QBankTopicTestScreen(
    viewModel: QuizViewModel,
    state: QuizUiState,
    onBack: () -> Unit
) {
    val isSetup = state.qbttSelectedTopicId != null
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("📝 টপিক টেস্ট", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, fontFamily = NotoSansBengali) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, null) } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
            )
        },
        bottomBar = {
            if (isSetup) {
                Surface(shadowElevation = 8.dp, color = MaterialTheme.colorScheme.surface) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { viewModel.clearQBankTopicTestTopic() },
                            shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f)
                        ) { Text("অন্য টপিক", fontFamily = NotoSansBengali, fontWeight = FontWeight.Bold, fontSize = 13.sp) }
                        Button(
                            onClick = { viewModel.startQBankTopicTest() },
                            enabled = !state.qbttLoading && state.qbttMcqCount > 0,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = QbttGreen),
                            modifier = Modifier.weight(1.4f)
                        ) {
                            Text(
                                "▶ শুরু করুন" + if (state.qbttMcqCount > 0) " (${qbttBn(if (state.qbttLength <= 0) state.qbttMcqCount else minOf(state.qbttLength, state.qbttMcqCount))})" else "",
                                fontFamily = NotoSansBengali, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp
                            )
                        }
                    }
                }
            }
        }
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!isSetup) {
                Text(
                    "যেকোনো বিষয়ের যেকোনো টপিক ধরে টেস্ট দিন — প্রশ্ন সিরিয়ালি আসবে, শুধু MCQ। " +
                    "এটা প্রশ্নপত্র নয়, টপিকের প্রশ্ন দিয়েই টেস্ট।",
                    fontSize = 12.sp, fontFamily = NotoSansBengali,
                    color = MaterialTheme.colorScheme.onSurface.copy(0.65f), lineHeight = 17.sp
                )
                when {
                    state.qbttLoading -> {
                        Box(Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = Indigo600)
                        }
                    }
                    state.qbttError != null -> {
                        Text(state.qbttError!!, fontSize = 13.sp, fontFamily = NotoSansBengali, color = Color(0xFFDC2626))
                        OutlinedButton(onClick = { viewModel.openQBankTopicTest() }, shape = RoundedCornerShape(12.dp)) {
                            Text("আবার চেষ্টা করুন", fontFamily = NotoSansBengali)
                        }
                    }
                    state.qbttSubjects.isEmpty() -> {
                        Text("এখনো কোনো টপিক পাওয়া যায়নি — একবার যেকোনো টপিক খুলে নিলে (ডাউনলোড হলে) এখানে তালিকা আসবে।",
                            fontSize = 13.sp, fontFamily = NotoSansBengali,
                            color = MaterialTheme.colorScheme.onSurface.copy(0.65f))
                    }
                    else -> {
                        state.qbttSubjects.forEach { subj ->
                            QbttSectionLabel(subj.name)
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(0.12f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(Modifier.padding(vertical = 4.dp)) {
                                    subj.topics.forEach { topic ->
                                        Row(
                                            Modifier.fillMaxWidth()
                                                .clickable {
                                                    viewModel.selectQBankTopicTestTopic(
                                                        subj.subjectId, subj.name, topic.topicId, topic.name
                                                    )
                                                }
                                                .padding(horizontal = 14.dp, vertical = 11.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                topic.name, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                                                fontFamily = NotoSansBengali, modifier = Modifier.weight(1f)
                                            )
                                            Text(
                                                "${qbttBn(topic.qbankCount)} প্রশ্ন", fontSize = 12.sp,
                                                fontFamily = NotoSansBengali,
                                                color = MaterialTheme.colorScheme.onSurface.copy(0.6f)
                                            )
                                            Icon(Icons.Default.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurface.copy(0.4f))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                // ── সেটআপ: বাছা টপিক + MCQ সংখ্যা + দৈর্ঘ্য ──
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = QbttGreen.copy(alpha = 0.08f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            "${state.qbttSelectedSubjectName} — ${state.qbttSelectedTopicName}",
                            fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, fontFamily = NotoSansBengali, color = QbttGreen
                        )
                        when {
                            state.qbttLoading -> {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = QbttGreen)
                                    Text("প্রশ্ন গোনা হচ্ছে…", fontSize = 12.sp, fontFamily = NotoSansBengali)
                                }
                            }
                            state.qbttError != null -> {
                                Text(state.qbttError!!, fontSize = 13.sp, fontFamily = NotoSansBengali, color = Color(0xFFDC2626))
                            }
                            else -> {
                                Text(
                                    "এই টপিকে MCQ আছে ${qbttBn(state.qbttMcqCount)}টি — টেস্টে শুধু MCQ আসবে, লিখিত নয়।",
                                    fontSize = 12.sp, fontFamily = NotoSansBengali,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                QbttSectionLabel("প্রশ্ন সংখ্যা বেছে নিন")
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(10, 20, 50).forEach { n ->
                        QbttChip(
                            qbttBn(n), n == state.qbttLength && state.qbttLength > 0,
                            enabled = state.qbttMcqCount >= n
                        ) { viewModel.setQBankTopicTestLength(n) }
                    }
                    QbttChip(
                        "সব (${qbttBn(state.qbttMcqCount)})", state.qbttLength <= 0,
                        enabled = state.qbttMcqCount > 0
                    ) { viewModel.setQBankTopicTestLength(-1) }
                }
                Text(
                    "টিপস: Display Mode Paginated থাকলে একবারে একটা প্রশ্ন আসবে, Scroll থাকলে সব এক পেজে। " +
                    "Admin Panel → ⚙️ সেটিংস থেকে বদলানো যায়।",
                    fontSize = 11.sp, fontFamily = NotoSansBengali,
                    color = MaterialTheme.colorScheme.onSurface.copy(0.6f), lineHeight = 16.sp
                )
            }
        }
    }
}

/** QBank বিষয়-তালিকার ওপরে (headerSlot) বসানো "📝 টপিক টেস্ট" এন্ট্রি বাটন */
@Composable
fun QBankTopicTestEntryButton(onClick: () -> Unit) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = QbttGreen.copy(alpha = 0.1f)),
        border = BorderStroke(1.dp, QbttGreen.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick)
    ) {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("📝", fontSize = 16.sp)
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text("টপিক টেস্ট দিন", fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, fontFamily = NotoSansBengali, color = QbttGreen)
                Text("বিষয় → টপিক ধরে সিরিয়ালি টেস্ট (শুধু MCQ)", fontSize = 11.sp, fontFamily = NotoSansBengali,
                    color = MaterialTheme.colorScheme.onSurface.copy(0.65f))
            }
            Icon(Icons.Default.ChevronRight, null, tint = QbttGreen)
        }
    }
}

@Composable
private fun QbttSectionLabel(t: String) =
    Text(t, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, fontFamily = NotoSansBengali,
        color = MaterialTheme.colorScheme.onSurface)

@Composable
private fun QbttChip(text: String, active: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(22.dp))
            .background(if (active) QbttBlue else MaterialTheme.colorScheme.surface)
            .border(1.dp, if (active) QbttBlue else Color(0xFFE0E4ED), RoundedCornerShape(22.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Text(text, fontSize = 14.sp, fontWeight = FontWeight.Bold, fontFamily = NotoSansBengali,
            color = if (active) Color.White else if (enabled) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.onSurface.copy(0.35f))
    }
}
