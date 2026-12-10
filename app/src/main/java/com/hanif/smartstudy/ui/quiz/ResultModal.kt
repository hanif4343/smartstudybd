package com.hanif.smartstudy.ui.quiz

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.hanif.smartstudy.data.model.*
import com.hanif.smartstudy.ui.shared.*
import com.hanif.smartstudy.ui.theme.NotoSansBengali
import com.hanif.smartstudy.util.AdManager

// ─────────────────────────────────────────────────────────
// Result Modal (Bottom Sheet style)
// ─────────────────────────────────────────────────────────
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ResultModal(
    result   : QuizResult,
    onRetry  : () -> Unit,
    onHome   : () -> Unit,
    // ── QBank টপিক টেস্ট: "ভুলগুলো আবার দিন" — শুধু ভুল প্রশ্ন দিয়ে নতুন টেস্ট ──
    onRetryWrong : (() -> Unit)? = null,
    wrongCount   : Int = 0
) {
    val context    = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    // ── সঠিক/ভুল/স্কিপ বক্সে ট্যাপ করলে ফিল্টার করা প্রশ্ন-তালিকার পপআপ ("correct"/"wrong"/"skipped") ──
    var reviewFilter by remember { mutableStateOf<String?>(null) }
    // ── Fix 5: স্কোর রিং অ্যানিমেশন আবার দেখার জন্য ──
    var ringReplay by remember { mutableStateOf(0) }

    // ── Interstitial: background load করো ──
    var interstitialAd by remember { mutableStateOf<InterstitialAd?>(null) }
    LaunchedEffect(Unit) {
        AdManager.loadInterstitial(
            context  = context,
            onLoaded = { interstitialAd = it },
            onFailed = { interstitialAd = null }
        )
    }

    // Home button এ ad দেখাও তারপর navigate করো
    val onHomeWithAd: () -> Unit = {
        val activity = context as? android.app.Activity
        if (activity != null && interstitialAd != null) {
            AdManager.showInterstitial(
                activity    = activity,
                ad          = interstitialAd,
                onDismissed = { onHome() }
            )
            interstitialAd = null
        } else {
            onHome()
        }
    }

    ModalBottomSheet(
        onDismissRequest  = onHomeWithAd,
        sheetState        = sheetState,
        containerColor    = MaterialTheme.colorScheme.surface,
        shape             = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Box(Modifier.fillMaxWidth()) {
        LazyColumn(
            modifier            = Modifier.fillMaxWidth(),
            contentPadding      = PaddingValues(start = 16.dp, end = 16.dp, bottom = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Score ring — Model Test-এর written (ungraded) হলে score না দেখিয়ে "জমা হয়েছে" বার্তা
            if (result.recorded > 0) {
                item {
                    Spacer(Modifier.height(16.dp))
                    Text("✍️", fontSize = 44.sp)
                    Text("উত্তর জমা হয়েছে", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface, fontFamily = NotoSansBengali,
                        textAlign = TextAlign.Center)
                    Text(
                        "মোট ${result.total}টির মধ্যে ${result.recorded}টি প্রশ্নের উত্তর সংরক্ষিত হয়েছে — " +
                        "লিখিত উত্তর অটো-চেক হয় না, এডমিন পরে দেখে যাচাই করবে",
                        fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontFamily = NotoSansBengali, textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 6.dp, start = 8.dp, end = 8.dp)
                    )
                    Spacer(Modifier.height(16.dp))
                }
            } else {
            item {
                // ── ছোট সুন্দর কার্ড (ফুল স্ক্রিন নয়): রিং ছোট, ইমোজি+শিরোনাম এক লাইনে ──
                key(ringReplay) { ScoreRing(pct = result.pct) }
                Spacer(Modifier.height(6.dp))
                Text("${result.emoji} ${result.title}", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface, fontFamily = NotoSansBengali,
                    textAlign = TextAlign.Center)
                // ── Fix 5: সময়টাও দেখায় ("সময় লেগেছে X মিনিট") ──
                val timeText = if (result.timeTakenSec > 0) {
                    if (result.timeTakenSec >= 60) " · সময় লেগেছে ${result.timeTakenSec / 60} মিনিট"
                    else " · সময় লেগেছে ${result.timeTakenSec} সেকেন্ড"
                } else ""
                Text("মোট ${result.total} প্রশ্নের মধ্যে ${result.correct} সঠিক$timeText",
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = NotoSansBengali,
                    textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp))
                Spacer(Modifier.height(10.dp))
            }
            }

            // Stats row
            item {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val canReview = result.reviewItems.isNotEmpty()
                    ResultStatBox("✅", result.correct.toString(), "সঠিক",
                        Color(0xFFF0FDF4), GreenOk, Modifier.weight(1f),
                        onClick = if (canReview && result.correct > 0) ({ reviewFilter = "correct" }) else null)
                    ResultStatBox("❌", result.wrong.toString(), "ভুল",
                        Color(0xFFFFF1F2), RedWrong, Modifier.weight(1f),
                        onClick = if (canReview && result.wrong > 0) ({ reviewFilter = "wrong" }) else null)
                    ResultStatBox("⏭", result.skipped.toString(), "স্কিপ",
                        Color(0xFFFFFBEB), AmberWarn, Modifier.weight(1f),
                        onClick = if (canReview && result.skipped > 0) ({ reviewFilter = "skipped" }) else null)
                    ResultStatBox("⭐", "+${result.xpEarned}", "XP",
                        Color(0xFFE3EDFD), Indigo600, Modifier.weight(1f))
                }
                if (result.reviewItems.isNotEmpty()) {
                    Text("👆 সঠিক / ভুল / স্কিপে ট্যাপ করে সেই প্রশ্নগুলো দেখুন",
                        fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontFamily = NotoSansBengali, textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
                }
                Spacer(Modifier.height(10.dp))
            }

            // ── Fix 5: ভুলগুলো দেখার বড় নীল বাটন ──
            if (result.wrong > 0 && result.reviewItems.isNotEmpty()) {
                item {
                    Button(
                        onClick  = { reviewFilter = "wrong" },
                        modifier = Modifier.fillMaxWidth(),
                        shape    = RoundedCornerShape(14.dp),
                        colors   = ButtonDefaults.buttonColors(containerColor = Indigo600)
                    ) {
                        Text("ভুলগুলো দেখুন (${result.wrong})", fontWeight = FontWeight.ExtraBold,
                            fontFamily = NotoSansBengali)
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }

            // Subject breakdown
            if (result.subjectBreakdown.isNotEmpty()) {
                item {
                    Text("বিষয় ভিত্তিক ফলাফল", fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontFamily = NotoSansBengali,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp))
                }
                items(result.subjectBreakdown.values.toList()) { sub ->
                    SubjectResultRow(sub)
                    Spacer(Modifier.height(6.dp))
                }
                item { Spacer(Modifier.height(8.dp)) }
            }

            // Action buttons
            item {
                val context = LocalContext.current
                // Subject name বের করো breakdown থেকে
                val subjectName = result.subjectBreakdown.keys.firstOrNull() ?: ""

                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick  = onHomeWithAd,
                        modifier = Modifier.weight(1f),
                        shape    = RoundedCornerShape(14.dp)
                    ) {
                        Text("🏠 Home", fontWeight = FontWeight.ExtraBold)
                    }
                    Button(
                        onClick  = onRetry,
                        modifier = Modifier.weight(1f),
                        shape    = RoundedCornerShape(14.dp),
                        colors   = ButtonDefaults.buttonColors(containerColor = Indigo600)
                    ) {
                        Text("🔄 Retry", fontWeight = FontWeight.ExtraBold)
                    }
                    Button(
                        onClick  = { com.hanif.smartstudy.util.ResultShareUtil.share(context, result, subjectName) },
                        modifier = Modifier.weight(1f),
                        shape    = RoundedCornerShape(14.dp),
                        colors   = ButtonDefaults.buttonColors(containerColor = Color(0xFF0EA5E9))
                    ) {
                        Text("📤 Share", fontWeight = FontWeight.ExtraBold)
                    }
                }
                // ── "ভুলগুলো আবার দিন" — শুধু টপিক টেস্টের রেজাল্টে, ভুল থাকলেই ──
                if (onRetryWrong != null && wrongCount > 0) {
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick  = onRetryWrong,
                        modifier = Modifier.fillMaxWidth(),
                        shape    = RoundedCornerShape(14.dp)
                    ) {
                        Text(
                            "❌ ভুলগুলো আবার দিন ($wrongCount)",
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFFDC2626)
                        )
                    }
                }
            }
        }

        // ── ফিল্টার করা প্রশ্ন-তালিকার পপআপ ──
        reviewFilter?.let { f ->
            ReviewFilterDialog(
                filter    = f,
                list      = result.reviewItems.filter { it.status == f },
                onDismiss = { reviewFilter = null }
            )
        }

        // ── ঠিক উপরে-ডান কোণায় সুন্দর একটা Close বাটন — ট্যাপ করলে Home-এর মতোই
        // (ad দেখিয়ে) বন্ধ হয়ে যাবে, যাতে আলাদা কোনো নতুন এক্সিট-পাথ তৈরি না হয় ──
        IconButton(
            onClick  = onHomeWithAd,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 2.dp, end = 10.dp)
                .offset(y = (-24).dp)
                .size(32.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Icon(
                Icons.Default.Close,
                contentDescription = "বন্ধ করুন",
                tint     = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
        }
    }
}

@Composable
private fun ScoreRing(pct: Int) {
    val animPct by animateFloatAsState(
        targetValue   = pct / 100f,
        animationSpec = tween(1200, easing = FastOutSlowInEasing),
        label         = "scoreRing"
    )
    // ── Fix 5: রিং সবসময় নীল (ডেমোর মতো), বড় (168dp) ──
    val color = Indigo600
    Box(Modifier.size(104.dp), contentAlignment = Alignment.Center) {
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
            val stroke = Stroke(width = 10f, cap = StrokeCap.Round)
            // track drawn via onSurface.copy — set dynamically
            drawArc(color, -90f, 360f * animPct, false, style = stroke)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("$pct%", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface, fontFamily = NotoSansBengali)
            Text("স্কোর", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = NotoSansBengali)
        }
    }
}

@Composable
private fun ResultStatBox(
    icon     : String,
    value    : String,
    label    : String,
    bg       : Color,
    valueColor: Color,
    modifier : Modifier,
    onClick  : (() -> Unit)? = null
) {
    Column(
        modifier            = modifier.clip(RoundedCornerShape(14.dp))
            .background(bg)
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
            .padding(vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(icon, fontSize = 17.sp)
        Text(value, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold,
            color = valueColor, fontFamily = NotoSansBengali)
        Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold,
            fontFamily = NotoSansBengali)
    }
}

@Composable
private fun ReviewFilterDialog(
    filter   : String,
    list     : List<ResultReviewItem>,
    onDismiss: () -> Unit
) {
    val (icon, label, accent) = when (filter) {
        "correct" -> Triple("✅", "সঠিক উত্তর", GreenOk)
        "wrong"   -> Triple("❌", "ভুল উত্তর", RedWrong)
        else      -> Triple("⏭", "স্কিপ করা প্রশ্ন", AmberWarn)
    }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(0.94f).fillMaxHeight(0.82f),
            shape    = RoundedCornerShape(20.dp),
            color    = MaterialTheme.colorScheme.surface
        ) {
            Column(Modifier.fillMaxSize()) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("$icon $label (${list.size})", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold,
                        color = accent, fontFamily = NotoSansBengali, modifier = Modifier.weight(1f))
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "বন্ধ করুন")
                    }
                }
                Divider()
                if (list.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("কোনো প্রশ্ন নেই", fontFamily = NotoSansBengali,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(list) { r ->
                            Column(
                                Modifier.fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(accent.copy(alpha = 0.07f))
                                    .border(1.dp, accent.copy(alpha = 0.25f), RoundedCornerShape(14.dp))
                                    .padding(12.dp)
                            ) {
                                Text("প্রশ্ন ${r.number}" + if (r.subject.isNotBlank()) " • ${r.subject}" else "",
                                    fontSize = 10.sp, fontWeight = FontWeight.Bold, color = accent,
                                    fontFamily = NotoSansBengali)
                                Spacer(Modifier.height(4.dp))
                                Text(r.question, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface, fontFamily = NotoSansBengali)
                                if (filter == "wrong" && r.yourAnswer.isNotBlank()) {
                                    Spacer(Modifier.height(8.dp))
                                    Text("❌ আপনার উত্তর: ${r.yourAnswer}", fontSize = 12.sp, color = RedWrong,
                                        fontFamily = NotoSansBengali)
                                }
                                if (r.correctAnswer.isNotBlank()) {
                                    Spacer(Modifier.height(if (filter == "wrong") 3.dp else 8.dp))
                                    Text("✅ সঠিক উত্তর: ${r.correctAnswer}", fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold, color = GreenOk, fontFamily = NotoSansBengali)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SubjectResultRow(sub: SubjectScore) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(sub.subject, fontSize = 12.sp, fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface, fontFamily = NotoSansBengali,
            modifier = Modifier.width(90.dp))
        Box(
            Modifier.weight(1f).height(8.dp)
                .clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Box(
                Modifier.fillMaxWidth(sub.pct / 100f).fillMaxHeight()
                    .background(Brush.horizontalGradient(listOf(Indigo600, Color(0xFF60A5FA))))
            )
        }
        Text("${sub.correct}/${sub.total} (${sub.pct}%)", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold,
            color = Indigo600, fontFamily = NotoSansBengali, modifier = Modifier.width(76.dp),
            textAlign = TextAlign.End)
    }
}

// ─────────────────────────────────────────────────────────
// Mock Test Selection Screen
// ─────────────────────────────────────────────────────────
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MockSelectionScreen(
    subjects       : List<SubjectEntry>,
    mockConfig     : MockTestConfig,
    onToggleTopic  : (String) -> Unit,
    onSetLimit     : (Int) -> Unit,
    onStart        : () -> Unit,
    onBack         : () -> Unit
) {
    val selectedCount = mockConfig.selectedTopics.size
    val totalQ = subjects.flatMap { s ->
        s.subTopics.filter { st ->
            mockConfig.selectedTopics.contains("${s.name}||${st.name}")
        }
    }.sumOf { it.totalQ }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("মক টেস্ট", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold,
                            fontFamily = NotoSansBengali)
                        Text("টপিক সিলেক্ট করো", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontFamily = NotoSansBengali)
                    }
                },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, null) } },
                actions = {
                    Text("$selectedCount টি টপিক", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold,
                        color = Indigo600, fontFamily = NotoSansBengali,
                        modifier = Modifier.padding(end = 12.dp))
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
            )
        },
        bottomBar = {
            // Floating start bar
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Question limit input
                    OutlinedTextField(
                        value         = mockConfig.questionLimit.toString(),
                        onValueChange = { it.toIntOrNull()?.let { n -> onSetLimit(n.coerceIn(5, 200)) } },
                        label         = { Text("প্রশ্ন সংখ্যা", fontFamily = NotoSansBengali, fontSize = 11.sp) },
                        singleLine    = true,
                        modifier      = Modifier.width(100.dp),
                        shape         = RoundedCornerShape(14.dp)
                    )
                    Button(
                        onClick  = onStart,
                        enabled  = selectedCount > 0 || true,
                        modifier = Modifier.weight(1f).height(56.dp),
                        shape    = RoundedCornerShape(16.dp),
                        colors   = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669))
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("মক টেস্ট শুরু করুন", fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold, fontFamily = NotoSansBengali)
                            Text("মোট প্রশ্ন: $totalQ", fontSize = 9.sp,
                                color = Color.White.copy(0.7f), fontFamily = NotoSansBengali)
                        }
                    }
                }
            }
        }
    ) { padding ->
        LazyColumn(
            modifier            = Modifier.fillMaxSize().padding(padding),
            contentPadding      = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            itemsIndexed(subjects) { idx, subject ->
                MockSubjectAccordion(
                    subject      = subject,
                    mockConfig   = mockConfig,
                    onToggleTopic = onToggleTopic
                )
            }
        }
    }
}

@Composable
private fun MockSubjectAccordion(
    subject      : SubjectEntry,
    mockConfig   : MockTestConfig,
    onToggleTopic: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val allSelected = subject.subTopics.all { st ->
        mockConfig.selectedTopics.contains("${subject.name}||${st.name}")
    }

    Card(
        shape  = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(1.dp)
    ) {
        Column {
            // Subject header
            Row(
                Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(14.dp),
                verticalAlignment     = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Checkbox(
                    checked         = allSelected,
                    onCheckedChange = {
                        subject.subTopics.forEach { st ->
                            val key = "${subject.name}||${st.name}"
                            val isSelected = mockConfig.selectedTopics.contains(key)
                            if (it && !isSelected) onToggleTopic(key)
                            if (!it && isSelected) onToggleTopic(key)
                        }
                    },
                    colors = CheckboxDefaults.colors(checkedColor = Indigo600)
                )
                Text(subject.name, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface, fontFamily = NotoSansBengali, modifier = Modifier.weight(1f))
                Text("${subject.subTopics.size} Topics", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(if (expanded) "▲" else "▼", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            // SubTopics
            if (expanded) {
                subject.subTopics.forEach { st ->
                    val key      = "${subject.name}||${st.name}"
                    val selected = mockConfig.selectedTopics.contains(key)
                    Row(
                        Modifier.fillMaxWidth()
                            .background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.10f) else MaterialTheme.colorScheme.surfaceVariant)
                            .clickable { onToggleTopic(key) }
                            .padding(horizontal = 20.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Checkbox(
                            checked         = selected,
                            onCheckedChange = { onToggleTopic(key) },
                            colors          = CheckboxDefaults.colors(checkedColor = Indigo600),
                            modifier        = Modifier.size(20.dp)
                        )
                        Text(st.name, fontSize = 12.sp, fontWeight = FontWeight.Medium,
                            color = if (selected) Indigo600 else MaterialTheme.colorScheme.onSurface,
                            fontFamily = NotoSansBengali, modifier = Modifier.weight(1f))
                        Text("${st.totalQ}টি", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontFamily = NotoSansBengali)
                    }
                }
                Spacer(Modifier.height(4.dp))
            }
        }
    }
}
