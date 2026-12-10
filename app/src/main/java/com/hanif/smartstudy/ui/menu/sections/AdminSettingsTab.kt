package com.hanif.smartstudy.ui.menu.sections

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import com.hanif.smartstudy.viewmodel.MenuUiState
import com.hanif.smartstudy.viewmodel.MenuViewModel

private val AdminIndigo = Color(0xFF4F46E5)

/**
 * Admin Panel → "⚙️ সেটিংস" ট্যাব: কুইজ/টেস্টে প্রশ্ন কীভাবে দেখাবে আর উত্তর
 * কখন ফলাফল দেখাবে — এই দুটো সেটিং।
 *
 * দুই মোডই সবসময় থাকে — যেকোনো সময় স্যুইচ করা যায়, কিছু মুছে যায় না।
 * সেটিং DataStore-এ সেভ হয়, কুইজ টেস্ট আর নতুন QBank টপিক টেস্টে প্রযোজ্য হয়।
 */
@Composable
fun AdminSettingsTab(
    state: MenuUiState,
    vm: MenuViewModel
) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // ── Setting 01: Question Presentation Mode ──
        SettingCard(title = "১. প্রশ্ন দেখানোর ধরন") {
            SettingOption(
                title = "📄 Paginated Mode — একবারে একটা প্রশ্ন",
                desc = "এক পেজে একটা প্রশ্ন, Next বোতামে পরেরটা। কুইজ/টেস্টের জন্য সেরা।",
                selected = state.questionPresentationMode == "paginated",
                onClick = { vm.setQuestionPresentationMode("paginated") }
            )
            SettingOption(
                title = "📜 Continuous Scroll Mode — সব প্রশ্ন স্ক্রলে",
                desc = "সব প্রশ্ন এক পেজে, স্ক্রল করে দেখা যাবে। এখন যেভাবে আছে।",
                selected = state.questionPresentationMode != "paginated",
                onClick = { vm.setQuestionPresentationMode("scroll") }
            )
        }

        // ── Setting 02: Answer Feedback ──
        SettingCard(title = "২. উত্তরের ফলাফল কখন দেখাবে") {
            SettingOption(
                title = "⚡ Immediate — উত্তর দিলেই ঠিক/ভুল",
                desc = "অপশন চাপলেই সাথে সাথে সবুজ/লাল + ব্যাখ্যা দেখাবে। এখন যেভাবে আছে।",
                selected = state.answerFeedback != "on_submit",
                onClick = { vm.setAnswerFeedback("immediate") }
            )
            SettingOption(
                title = "📝 On Submission — সব শেষে জমা দিয়ে",
                desc = "উত্তর দেওয়ার সময় কিছু দেখাবে না; সব শেষে সাবমিট করলে ফলাফল আসবে।",
                selected = state.answerFeedback == "on_submit",
                onClick = { vm.setAnswerFeedback("on_submit") }
            )
        }

        Text(
            "এই সেটিং কুইজ টেস্ট আর QBank টপিক টেস্টে প্রযোজ্য হবে। " +
            "যেকোনো সময় বদলানো যাবে — দুই মোডই সবসময় থাকবে।",
            fontFamily = NotoSansBengali, fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(0.6f)
        )
    }
}

@Composable
private fun SettingCard(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(0.12f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, fontFamily = NotoSansBengali)
            content()
        }
    }
}

@Composable
private fun SettingOption(
    title: String,
    desc: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) AdminIndigo.copy(alpha = 0.08f) else MaterialTheme.colorScheme.surface)
            .border(
                1.5.dp,
                if (selected) AdminIndigo else MaterialTheme.colorScheme.onSurface.copy(0.2f),
                RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(22.dp).clip(androidx.compose.foundation.shape.CircleShape)
                .background(if (selected) AdminIndigo else Color.Transparent)
                .border(2.dp, if (selected) AdminIndigo else MaterialTheme.colorScheme.onSurface.copy(0.4f), androidx.compose.foundation.shape.CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (selected) Text("✓", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, fontSize = 13.sp, fontWeight = FontWeight.Bold, fontFamily = NotoSansBengali)
            Text(desc, fontSize = 11.sp, fontFamily = NotoSansBengali,
                color = MaterialTheme.colorScheme.onSurface.copy(0.65f), lineHeight = 15.sp)
        }
    }
}
