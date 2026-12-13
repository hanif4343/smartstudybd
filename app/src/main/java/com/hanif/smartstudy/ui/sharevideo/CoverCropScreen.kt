package com.hanif.smartstudy.ui.sharevideo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Rect
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * কভার ক্রপ এডিটর — ধরা ফ্রেমের কোন অংশটা কার্ডের কভার হবে, আঙুলে ঠিক করা যায়।
 * আঙুল দিয়ে টেনে সরানো + দুই আঙুলে জুম (pinch)। সাদা ফ্রেমের ভেতরের
 * অংশটুকুই কভার হবে — ফ্রেমের অনুপাত কার্ডের কভার বক্সের অনুপাতের সমান,
 * তাই যা বাছা হয় কার্ডে ঠিক তা-ই দেখায়।
 */

/** VideoCard-এর কভার বক্সের অনুপাত — fillMaxWidth (দুই পাশে 16dp প্যাডিং বাদে) × 190dp।
 *  16:9 হার্ডকোড করা হয়নি — কার্ডের লেআউট থেকেই অনুপাত নেওয়া হয়। */
@Composable
fun cardCoverAspectRatio(): Float {
    val screenWidth = LocalConfiguration.current.screenWidthDp
    return (screenWidth - 32).coerceAtLeast(100) / 190f
}

/** temp ছবি থেকে crop rect (bitmap পিক্সেলে) কেটে আসল কভার ফাইলে সেভ করে।
 *  সফল হলে আসল কভারের পথ ফেরত দেয়; ব্যর্থ হলে null।
 *  temp ফাইল সবসময় মুছে যায় (নিশ্চিত বা ব্যর্থ — যেভাবেই হোক)। */
suspend fun cropAndSaveCover(
    context: Context,
    tempPath: String,
    coverId: String,
    crop: Rect
): String? = withContext(Dispatchers.IO) {
    try {
        val src = BitmapFactory.decodeFile(tempPath) ?: return@withContext null
        val x = crop.left.coerceIn(0, src.width - 1)
        val y = crop.top.coerceIn(0, src.height - 1)
        val w = (crop.right - x).coerceIn(1, src.width - x)
        val h = (crop.bottom - y).coerceIn(1, src.height - y)
        val cropped = Bitmap.createBitmap(src, x, y, w, h)
        val dir = File(context.filesDir, "study_covers").apply { mkdirs() }
        val file = File(dir, "$coverId.jpg")
        FileOutputStream(file).use { out ->
            cropped.compress(Bitmap.CompressFormat.JPEG, 88, out)
        }
        cropped.recycle()
        src.recycle()
        file.absolutePath
    } catch (e: Exception) {
        null
    } finally {
        runCatching { File(tempPath).delete() }
    }
}

/** প্যান/জুমের সীমা — ছবি যেন ফ্রেমের ভেতরে সবসময় পুরো ঢাকা থাকে,
 *  ফ্রেমের বাইরে ফাঁকা (কালো) না যায়। */
private fun clampOffset(
    off: Offset, zoom: Float, bw: Int, bh: Int, winW: Float, winH: Float
): Offset {
    val s0 = max(winW / bw, winH / bh)
    val s = s0 * zoom
    val maxX = max(0f, (bw * s - winW) / 2f)
    val maxY = max(0f, (bh * s - winH) / 2f)
    return Offset(off.x.coerceIn(-maxX, maxX), off.y.coerceIn(-maxY, maxY))
}

/** ক্রপ এডিটর — পপআপে (ভিডিও/সেভ স্ক্রিনের উপরেই ভাসে, আলাদা স্ক্রিনে যেতে হয় না)।
 *  tempPath: captureCoverFrameTemp দিয়ে ধরা ছবি।
 *  নিশ্চিত হলে বাছা অংশটুকু কেটে আসল কভার ফাইলে সেভ করে onConfirm(আসল পথ) ডাকে;
 *  বাতিল হলে temp মুছে onCancel ডাকে — আগের কভার যেমন ছিল তেমন থাকে। */
@Composable
fun CoverCropEditor(
    coverId: String,
    tempPath: String,
    onConfirm: (String) -> Unit,
    onCancel: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val ratio = cardCoverAspectRatio()
    var bitmap by remember(tempPath) { mutableStateOf<Bitmap?>(null) }
    var loadFailed by remember(tempPath) { mutableStateOf(false) }
    var zoom by remember(tempPath) { mutableStateOf(1f) }
    var offset by remember(tempPath) { mutableStateOf(Offset.Zero) }
    var windowSize by remember { mutableStateOf(IntSize.Zero) }
    var saving by remember { mutableStateOf(false) }

    val imageBitmap = remember(bitmap) { bitmap?.asImageBitmap() }

    LaunchedEffect(tempPath) {
        bitmap = withContext(Dispatchers.IO) {
            runCatching { BitmapFactory.decodeFile(tempPath) }.getOrNull()
        }
        if (bitmap == null) loadFailed = true
    }

    fun cancel() {
        runCatching { File(tempPath).delete() }
        onCancel()
    }

    Dialog(
        onDismissRequest = { cancel() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = Color.Black,
        shadowElevation = 12.dp,
        modifier = Modifier.fillMaxWidth(0.94f).fillMaxHeight(0.84f)
    ) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = { cancel() }) {
                    Text("✕ বাতিল", color = Color.White, fontWeight = FontWeight.Bold)
                }
                Text(
                    "কভার ঠিক করুন", color = Color.White,
                    fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 1,
                    textAlign = TextAlign.Center, modifier = Modifier.weight(1f)
                )
                TextButton(onClick = { zoom = 1f; offset = Offset.Zero }) {
                    Text("⟲ রিসেট", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
            Text(
                "আঙুল দিয়ে টেনে সরান, দুই আঙুলে জুম করুন — সাদা ফ্রেমের ভেতরের অংশটুকুই কভার হবে।",
                color = Color.LightGray, fontSize = 13.sp, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)
            )
            Spacer(Modifier.height(12.dp))

            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                val bmp = bitmap
                when {
                    bmp != null && imageBitmap != null -> {
                        Box(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                                .aspectRatio(ratio)
                                .clipToBounds()
                                .border(2.dp, Color.White)
                                .onSizeChanged { windowSize = it }
                        ) {
                            Canvas(
                                Modifier.fillMaxSize().pointerInput(Unit) {
                                    detectTransformGestures { centroid, pan, gestureZoom, _ ->
                                        val winW = windowSize.width.toFloat()
                                        val winH = windowSize.height.toFloat()
                                        if (winW <= 0f || winH <= 0f) return@detectTransformGestures
                                        val newZoom = (zoom * gestureZoom).coerceIn(1f, 4f)
                                        val s0 = max(winW / bmp.width, winH / bmp.height)
                                        val scaleRatio = (s0 * newZoom) / (s0 * zoom)
                                        // centroid-কে কেন্দ্র করে জুম: centroid-এর নিচের
                                        // বিন্দুটা জায়গায় থাকে, তারপর pan যোগ হয়
                                        val center = Offset(winW / 2f, winH / 2f)
                                        val newOffset =
                                            (centroid - center) - (centroid - center - offset) * scaleRatio + pan
                                        zoom = newZoom
                                        offset = clampOffset(
                                            newOffset, newZoom, bmp.width, bmp.height, winW, winH
                                        )
                                    }
                                }
                            ) {
                                val s0 = max(size.width / bmp.width, size.height / bmp.height)
                                val s = s0 * zoom
                                val dw = bmp.width * s
                                val dh = bmp.height * s
                                val left = size.width / 2f + offset.x - dw / 2f
                                val top = size.height / 2f + offset.y - dh / 2f
                                drawImage(
                                    imageBitmap,
                                    dstOffset = IntOffset(left.roundToInt(), top.roundToInt()),
                                    dstSize = IntSize(dw.roundToInt(), dh.roundToInt())
                                )
                            }
                        }
                    }
                    loadFailed -> Text("ছবি খোলা যায়নি", color = Color.White)
                    else -> CircularProgressIndicator(color = Color.White)
                }
            }

            Row(
                Modifier.fillMaxWidth().padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = { cancel() },
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.weight(1f)
                ) { Text("বাতিল", color = Color.White, fontWeight = FontWeight.Bold) }
                Button(
                    enabled = bitmap != null && !saving,
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF5A623)),
                    modifier = Modifier.weight(1f),
                    onClick = {
                        val bmp = bitmap ?: return@Button
                        val winW = windowSize.width.toFloat()
                        val winH = windowSize.height.toFloat()
                        if (winW <= 0f || winH <= 0f) return@Button
                        val s0 = max(winW / bmp.width, winH / bmp.height)
                        val s = s0 * zoom
                        val left = winW / 2f + offset.x - bmp.width * s / 2f
                        val top = winH / 2f + offset.y - bmp.height * s / 2f
                        // এডিটরে দেখা ফ্রেমের আয়ত → bitmap-এর আসল পিক্সেল
                        val rect = Rect(
                            floor((0f - left) / s).toInt(),
                            floor((0f - top) / s).toInt(),
                            ceil((winW - left) / s).toInt(),
                            ceil((winH - top) / s).toInt()
                        )
                        saving = true
                        scope.launch {
                            val finalPath = cropAndSaveCover(context, tempPath, coverId, rect)
                            saving = false
                            if (finalPath != null) onConfirm(finalPath)
                            else Toast.makeText(
                                context,
                                "কভার সেভ হয়নি — আবার চেষ্টা করুন",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }
                ) {
                    Text(
                        if (saving) "সেভ হচ্ছে…" else "✅ কভার ঠিক করো",
                        color = Color.White, fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
}
