package com.hanif.smartstudy.ui.menu

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import coil.compose.AsyncImage
import com.hanif.smartstudy.ui.theme.*
import com.hanif.smartstudy.viewmodel.MenuUiState
import com.hanif.smartstudy.viewmodel.MenuViewModel

// ─────────────────────────────────────────────────────────────
//  ProfileScreen — edit name, upload photo, view info
// ─────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    state  : MenuUiState,
    vm     : MenuViewModel,
    onBack : () -> Unit,
    onOpenTestHistory: () -> Unit = {}
) {
    val user = state.user
    var name by remember { mutableStateOf(user?.name ?: "") }
    var editingName by remember { mutableStateOf(false) }

    // ── Image/CDN Hosting Phase: ছবি বাছাইয়ের পর সরাসরি আপলোড না করে আগে
    // ImageCropScreen দেখানো হয় (গোল ফ্রেমে পজিশন/জুম ঠিক করার জন্য) ──
    var pendingCropUri by remember { mutableStateOf<Uri?>(null) }

    // Image picker
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        pendingCropUri = uri
    }

    pendingCropUri?.let { cropUri ->
        com.hanif.smartstudy.ui.components.ImageCropScreen(
            imageUri  = cropUri,
            onCancel  = { pendingCropUri = null },
            onCropped = { bitmap ->
                pendingCropUri = null
                vm.uploadProfilePhoto(bitmap)
            }
        )
        return@ProfileScreen
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("প্রোফাইল", fontFamily = NotoSansBengali, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, null)
                    }
                }
            )
        }
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // ── Avatar + upload ──
            Box(contentAlignment = Alignment.BottomEnd) {
                Box(
                    Modifier
                        .size(100.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(0.15f))
                        .clickable { launcher.launch("image/*") },
                    contentAlignment = Alignment.Center
                ) {
                    if (state.isUploadingPhoto) {
                        CircularProgressIndicator(Modifier.size(32.dp), color = MaterialTheme.colorScheme.primary)
                    } else if (!user?.picture.isNullOrBlank()) {
                        AsyncImage(
                            model        = user!!.picture,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier     = Modifier.fillMaxSize()
                        )
                    } else {
                        Text(
                            (user?.name?.firstOrNull()?.toString() ?: "?").uppercase(),
                            fontSize   = 36.sp,
                            fontWeight = FontWeight.Bold,
                            color      = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                // Edit badge
                Box(
                    Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.CameraAlt, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(15.dp))
                }
            }

            if (state.photoUploadError != null) {
                Text(state.photoUploadError, color = Red500, fontSize = 12.sp, fontFamily = NotoSansBengali)
            }

            Text(
                "ছবিতে ক্লিক করে পরিবর্তন করুন",
                fontSize = 11.sp,
                color    = MaterialTheme.colorScheme.onSurface.copy(0.4f),
                fontFamily = NotoSansBengali
            )

            Spacer(Modifier.height(4.dp))

            // ── Name edit ──
            Card(
                shape  = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(Modifier.padding(16.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("নাম", fontFamily = NotoSansBengali, fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(0.5f))
                        if (!editingName) {
                            TextButton(onClick = { editingName = true }) {
                                Text("পরিবর্তন", fontFamily = NotoSansBengali, fontSize = 12.sp)
                            }
                        }
                    }
                    if (editingName) {
                        OutlinedTextField(
                            value         = name,
                            onValueChange = { name = it },
                            modifier      = Modifier.fillMaxWidth(),
                            singleLine    = true,
                            shape         = RoundedCornerShape(10.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = MaterialTheme.colorScheme.primary
                            )
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { editingName = false; name = user?.name ?: "" }) {
                                Text("বাতিল", fontFamily = NotoSansBengali)
                            }
                            Button(onClick = { vm.updateName(name); editingName = false }) {
                                Text("সংরক্ষণ", fontFamily = NotoSansBengali)
                            }
                        }
                    } else {
                        Text(user?.name ?: "নাম নেই", fontFamily = NotoSansBengali, fontSize = 16.sp,
                            fontWeight = FontWeight.Medium)
                    }
                }
            }

            // ── User info ──
            Card(
                shape  = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(Modifier.padding(0.dp)) {
                    ProfileInfoRow("📱 ফোন",       user?.phone ?: "-")
                    ProfileInfoRow("🎓 ধরন",        user?.userType ?: "-")
                    ProfileInfoRow("📚 শ্রেণি",     user?.classLevel ?: "-")
                    ProfileInfoRow("⭐ XP",          "${user?.xp ?: 0}")
                    ProfileInfoRow("🔑 ভূমিকা",     user?.role ?: "User")
                }
            }

            // ── আমার শ্রেণি বদলানো (2026-12-22): class বছরে বছরে বদলায়,
            // তাই student নিজেই profile থেকে বদলাতে পারবে। ──
            OwnClassChangeCard(
                currentTag = if (user?.userType.equals("Job", true)) ""
                             else user?.classLevel?.trim().orEmpty(),
                onChange = { vm.changeOwnClass(it) }
            )

            // ── টেস্ট হিস্ট্রি ──
            Card(
                shape   = RoundedCornerShape(14.dp),
                colors  = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.clickable(onClick = onOpenTestHistory)
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("📝", fontSize = 22.sp)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text("টেস্ট হিস্ট্রি", fontFamily = NotoSansBengali, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text(
                                "যেকোনো সময়ের টেস্টের রেজাল্ট দেখো",
                                fontFamily = NotoSansBengali, fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(0.5f)
                            )
                        }
                    }
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, null,
                        modifier = Modifier.size(18.dp).graphicsLayer(rotationZ = 180f),
                        tint = MaterialTheme.colorScheme.onSurface.copy(0.4f))
                }
            }
        }
    }
}

@Composable
private fun ProfileInfoRow(label: String, value: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, fontSize = 13.sp, fontFamily = NotoSansBengali, color = MaterialTheme.colorScheme.onSurface.copy(0.6f))
        Text(value, fontSize = 13.sp, fontFamily = NotoSansBengali, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)
    }
    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outline.copy(0.12f))
}


// ── নিজের শ্রেণি বদলানোর card ────────────────────────────────
// বর্তমান শ্রেণি badge-এ, "শ্রেণি বদলান" চাপলে সব class-এর grid খোলে,
// বেছে নিলে confirm dialog — ভুল চাপে বদলাবে না, আর বদলে গেলেও
// একই জায়গা থেকে আগের শ্রেণি আবার বেছে নিলেই ফেরত আসা যায়।
private val OWN_CLASS_TAGS = listOf(
    "" to "👔 Job",
    "Class 1" to "📚 Class 1", "Class 2" to "📚 Class 2",
    "Class 3" to "📚 Class 3", "Class 4" to "📚 Class 4",
    "Class 5" to "📚 Class 5", "Class 6" to "📚 Class 6",
    "Class 7" to "📚 Class 7", "Class 8" to "📚 Class 8",
    "Class 9" to "📚 Class 9", "Class 10" to "📚 Class 10",
    "Class 11" to "📚 Class 11", "Class 12" to "📚 Class 12",
    "Honours 1" to "🎓 Honours 1st", "Honours 2" to "🎓 Honours 2nd",
    "Honours 3" to "🎓 Honours 3rd", "Honours 4" to "🎓 Honours 4th",
    "Masters 1" to "🎓 Masters 1st", "Masters 2" to "🎓 Masters 2nd",
    "Nursing Admission" to "🩺 Nursing"
)

@Composable
private fun OwnClassChangeCard(currentTag: String, onChange: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<Pair<String, String>?>(null) }
    val currentLabel = OWN_CLASS_TAGS.find { it.first == currentTag }?.second
        ?: currentTag.ifBlank { "👔 Job" }

    pending?.let { (tag, label) ->
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text("শ্রেণি বদলাবেন?", fontFamily = NotoSansBengali, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "আপনার শ্রেণি $currentLabel থেকে $label হবে। Quiz, QBank ও design ওই শ্রেণির মতোই দেখাবে। ভুল হলে এখান থেকেই আবার আগের শ্রেণি বেছে নিতে পারবেন।",
                    fontFamily = NotoSansBengali, fontSize = 13.sp
                )
            },
            confirmButton = {
                Button(onClick = { onChange(tag); pending = null; expanded = false }) {
                    Text("হ্যাঁ, বদলান", fontFamily = NotoSansBengali)
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { pending = null }) {
                    Text("বাতিল", fontFamily = NotoSansBengali)
                }
            }
        )
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("🎓", fontSize = 22.sp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("আমার শ্রেণি", fontFamily = NotoSansBengali, fontSize = 14.sp,
                        fontWeight = FontWeight.Bold)
                    Text("নতুন বছরে শ্রেণি বদলালে এখান থেকে বদলে নিন",
                        fontFamily = NotoSansBengali, fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(0.5f))
                }
                Surface(shape = RoundedCornerShape(14.dp), color = Color(0xFF0F766E)) {
                    Text(currentLabel, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold,
                        color = Color.White, fontFamily = NotoSansBengali,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp))
                }
            }
            Button(
                onClick = { expanded = !expanded },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.SwapHoriz, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (expanded) "বন্ধ করুন" else "শ্রেণি বদলান", fontFamily = NotoSansBengali)
            }
            if (expanded) {
                OWN_CLASS_TAGS.chunked(3).forEach { rowTags ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        rowTags.forEach { (tag, label) ->
                            val isActive = tag == currentTag
                            Surface(
                                onClick = { if (!isActive) pending = tag to label },
                                shape = RoundedCornerShape(14.dp),
                                color = if (isActive) Color(0xFF0F766E)
                                        else MaterialTheme.colorScheme.surfaceVariant,
                                border = if (isActive) null else BorderStroke(
                                    1.dp, MaterialTheme.colorScheme.outline.copy(0.25f)),
                                modifier = Modifier.weight(1f).height(44.dp)
                            ) {
                                Row(
                                    Modifier.fillMaxSize().padding(horizontal = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    if (isActive) {
                                        Icon(Icons.Default.Check, null, tint = Color.White,
                                            modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(3.dp))
                                    }
                                    Text(label, fontSize = 11.sp, maxLines = 1,
                                        fontFamily = NotoSansBengali,
                                        fontWeight = if (isActive) FontWeight.ExtraBold
                                                     else FontWeight.SemiBold,
                                        color = if (isActive) Color.White
                                                else MaterialTheme.colorScheme.onSurface.copy(0.75f))
                                }
                            }
                        }
                        repeat(3 - rowTags.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
                Text(
                    "বর্তমান শ্রেণিতে ✓ আছে। অন্য শ্রেণি চাপলে নিশ্চিত করে তবেই বদলাবে।",
                    fontSize = 11.sp, fontFamily = NotoSansBengali,
                    color = MaterialTheme.colorScheme.onSurface.copy(0.55f)
                )
            }
        }
    }
}
