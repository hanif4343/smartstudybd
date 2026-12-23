package com.hanif.smartstudy.ui.update

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.platform.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

// ─────────────────────────────────────────────────────────────
//  In-app update (2026-12-22, ব্যবহারকারীর নির্দেশ)
//  Developer GitHub-এ নতুন prerelease (tag v1.3-bNNNN) তুললেই
//  app প্রথমবার open-এ update page দেখাবে: Update now / Later।
//  Update now → downloading page (progress) → এখানেই install।
//  Later → এই session-এ আর বিরক্ত নয়; পরের open-এ আবার দেখাবে
//  (update না নেওয়া পর্যন্ত মনে করিয়ে দেওয়ার জন্য)।
//  বর্তমান build = versionCode (প্রতি build-এ বাড়াতে হবে)।
// ─────────────────────────────────────────────────────────────

private data class UpdateInfo(
    val build: Int,
    val notes: String,
    val apkUrl: String,
    val sizeBytes: Long
)

private sealed class UpdateState {
    object Hidden : UpdateState()
    data class Available(val info: UpdateInfo) : UpdateState()
    data class Downloading(val info: UpdateInfo, val done: Long, val total: Long) : UpdateState()
    data class Downloaded(val info: UpdateInfo, val file: File) : UpdateState()
    data class Failed(val info: UpdateInfo, val message: String) : UpdateState()
}

// এই process/session-এ Later চাপা build — আবার দেখানো হবে না
private var laterBuildThisSession = -1
// শেষ check-এর সময় — app সামনে এলেই (ON_RESUME) আবার check হবে,
// তবে ৩০ সেকেন্ডের মধ্যে বারবার নয়। আগে শুধু process-এ একবার check
// হতো বলে app background-এ থাকা অবস্থায় release এলে page আসত না।
private var lastCheckAtMs = 0L

private fun currentBuild(ctx: android.content.Context): Int {
    return try {
        val pi = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
        val code = if (Build.VERSION.SDK_INT >= 28) pi.longVersionCode.toInt()
                   else @Suppress("DEPRECATION") pi.versionCode
        if (code >= 10000) code else 10039
    } catch (e: Exception) { 10039 }
}

private suspend fun fetchLatestUpdate(current: Int): UpdateInfo? = withContext(Dispatchers.IO) {
    val url = URL("https://api.github.com/repos/hanif4343/smartstudybd/releases?per_page=10")
    val conn = (url.openConnection() as HttpURLConnection).apply {
        connectTimeout = 8000; readTimeout = 8000
        setRequestProperty("Accept", "application/vnd.github+json")
        setRequestProperty("User-Agent", "SmartStudy-App")
    }
    try {
        if (conn.responseCode != 200) return@withContext null
        val body = conn.inputStream.bufferedReader().readText()
        val arr = JSONArray(body)
        var best: UpdateInfo? = null
        for (i in 0 until arr.length()) {
            val rel = arr.getJSONObject(i)
            if (rel.optBoolean("draft")) continue
            val tag = rel.optString("tag_name")
            val build = Regex("""b(\d+)$""").find(tag)?.groupValues?.get(1)?.toIntOrNull() ?: continue
            if (build <= current) continue
            if (best != null && build <= best!!.build) continue
            val assets = rel.optJSONArray("assets") ?: continue
            for (j in 0 until assets.length()) {
                val a = assets.getJSONObject(j)
                if (a.optString("name").endsWith(".apk", ignoreCase = true)) {
                    best = UpdateInfo(
                        build = build,
                        notes = rel.optString("body").trim(),
                        apkUrl = a.optString("browser_download_url"),
                        sizeBytes = a.optLong("size")
                    )
                    break
                }
            }
        }
        best
    } catch (e: Exception) {
        null
    } finally {
        conn.disconnect()
    }
}

@Composable
fun AppUpdateOverlay() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf<UpdateState>(UpdateState.Hidden) }
    var downloadJob by remember { mutableStateOf<Job?>(null) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        fun check() {
            val now = System.currentTimeMillis()
            if (now - lastCheckAtMs < 30_000) return
            if (state !is UpdateState.Hidden) return
            lastCheckAtMs = now
            scope.launch {
                val info = fetchLatestUpdate(currentBuild(ctx))
                if (info != null && info.build != laterBuildThisSession &&
                    state is UpdateState.Hidden) {
                    state = UpdateState.Available(info)
                }
            }
        }
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) check()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        check()
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun startDownload(info: UpdateInfo) {
        state = UpdateState.Downloading(info, 0, info.sizeBytes)
        downloadJob = scope.launch {
            try {
                val file = withContext(Dispatchers.IO) {
                    val dir = File(ctx.cacheDir, "update").apply { mkdirs() }
                    val out = File(dir, "SmartStudy-b${info.build}.apk")
                    val conn = (URL(info.apkUrl).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 15000; readTimeout = 30000
                        instanceFollowRedirects = true
                        setRequestProperty("User-Agent", "SmartStudy-App")
                    }
                    try {
                        if (conn.responseCode !in 200..299) throw Exception("HTTP ${conn.responseCode}")
                        val total = if (conn.contentLengthLong > 0) conn.contentLengthLong else info.sizeBytes
                        var done = 0L
                        conn.inputStream.use { input ->
                            out.outputStream().use { output ->
                                val buf = ByteArray(64 * 1024)
                                while (true) {
                                    val n = input.read(buf)
                                    if (n < 0) break
                                    output.write(buf, 0, n)
                                    done += n
                                    val d = done
                                    withContext(Dispatchers.Main) {
                                        if (state is UpdateState.Downloading)
                                            state = UpdateState.Downloading(info, d, total)
                                    }
                                }
                            }
                        }
                        if (out.length() < 1024 * 1024) throw Exception("ফাইল অসম্পূর্ণ")
                        out
                    } finally { conn.disconnect() }
                }
                state = UpdateState.Downloaded(info, file)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) {
                    state = UpdateState.Available(info)
                } else {
                    state = UpdateState.Failed(info, "Download হয়নি। ইন্টারনেট দেখে আবার চেষ্টা করুন।")
                }
            }
        }
    }

    fun install(file: File) {
        // Android 8+ : এই app-কে install permission দিতে হয় (একবারই)
        if (Build.VERSION.SDK_INT >= 26 && !ctx.packageManager.canRequestPackageInstalls()) {
            runCatching {
                ctx.startActivity(
                    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${ctx.packageName}"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
            return
        }
        runCatching {
            val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)
            ctx.startActivity(
                Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, "application/vnd.android.package-archive")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
        }
    }

    val s = state
    if (s is UpdateState.Hidden) return

    Box(
        Modifier.fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF0B3D2E), Color(0xFF0E7A5F))))
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                Modifier.padding(24.dp).verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("⬆", fontSize = 44.sp, color = Color(0xFF0E7A5F))
                Spacer(Modifier.height(8.dp))
                when (s) {
                    is UpdateState.Available -> {
                        Text("নতুন আপডেট এসেছে!", fontSize = 22.sp, fontWeight = FontWeight.Bold,
                            color = Color(0xFF0B3D2E), textAlign = TextAlign.Center)
                        Spacer(Modifier.height(6.dp))
                        Text("Build ${s.info.build}" +
                            if (s.info.sizeBytes > 0) "  •  ${"%.1f".format(s.info.sizeBytes / 1048576.0)} MB" else "",
                            fontSize = 15.sp, color = Color(0xFF0E7A5F), fontWeight = FontWeight.SemiBold)
                        if (s.info.notes.isNotBlank()) {
                            Spacer(Modifier.height(14.dp))
                            Text("কী নতুন", fontSize = 15.sp, fontWeight = FontWeight.Bold,
                                color = Color(0xFF0B3D2E), modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(4.dp))
                            Text(s.info.notes, fontSize = 14.sp, color = Color(0xFF374151),
                                modifier = Modifier.fillMaxWidth())
                        }
                        Spacer(Modifier.height(22.dp))
                        Button(
                            onClick = { startDownload(s.info) },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0E7A5F)),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().height(52.dp)
                        ) { Text("Update now", fontSize = 17.sp, fontWeight = FontWeight.Bold) }
                        Spacer(Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = {
                                laterBuildThisSession = s.info.build
                                state = UpdateState.Hidden
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) { Text("Later", fontSize = 16.sp, color = Color(0xFF0B3D2E)) }
                    }
                    is UpdateState.Downloading -> {
                        Text("Downloading…", fontSize = 22.sp, fontWeight = FontWeight.Bold,
                            color = Color(0xFF0B3D2E))
                        Spacer(Modifier.height(6.dp))
                        Text("Build ${s.info.build} নামছে, একটু অপেক্ষা করুন",
                            fontSize = 14.sp, color = Color(0xFF374151))
                        Spacer(Modifier.height(20.dp))
                        val frac = if (s.total > 0) (s.done.toFloat() / s.total).coerceIn(0f, 1f) else 0f
                        LinearProgressIndicator(
                            progress = { frac },
                            color = Color(0xFF0E7A5F), trackColor = Color(0xFFD1FAE5),
                            modifier = Modifier.fillMaxWidth().height(10.dp)
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "${(frac * 100).toInt()}%  •  ${"%.1f".format(s.done / 1048576.0)}" +
                            if (s.total > 0) " / ${"%.1f".format(s.total / 1048576.0)} MB" else " MB",
                            fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF0E7A5F)
                        )
                        Spacer(Modifier.height(18.dp))
                        OutlinedButton(
                            onClick = { downloadJob?.cancel() },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) { Text("বাতিল", fontSize = 16.sp, color = Color(0xFF0B3D2E)) }
                    }
                    is UpdateState.Downloaded -> {
                        Text("Download শেষ!", fontSize = 22.sp, fontWeight = FontWeight.Bold,
                            color = Color(0xFF0B3D2E))
                        Spacer(Modifier.height(6.dp))
                        val needPerm = Build.VERSION.SDK_INT >= 26 &&
                            !ctx.packageManager.canRequestPackageInstalls()
                        Text(
                            if (needPerm)
                                "Install করতে প্রথমবার Android permission লাগবে। নিচের বাটনে চাপলে Settings খুলবে—সেখানে Smart Study-কে Allow করে ফিরে এসে আবার Install চাপুন।"
                            else "এখন Install চাপলেই নতুন version বসে যাবে। আপনার data মুছবে না।",
                            fontSize = 14.sp, color = Color(0xFF374151), textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(22.dp))
                        Button(
                            onClick = { install(s.file) },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0E7A5F)),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().height(52.dp)
                        ) {
                            Text(if (needPerm) "Permission দিন" else "Install করুন",
                                fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = {
                                laterBuildThisSession = s.info.build
                                state = UpdateState.Hidden
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) { Text("Later", fontSize = 16.sp, color = Color(0xFF0B3D2E)) }
                    }
                    is UpdateState.Failed -> {
                        Text("আপডেট হয়নি", fontSize = 22.sp, fontWeight = FontWeight.Bold,
                            color = Color(0xFF0B3D2E))
                        Spacer(Modifier.height(6.dp))
                        Text(s.message, fontSize = 14.sp, color = Color(0xFF374151),
                            textAlign = TextAlign.Center)
                        Spacer(Modifier.height(22.dp))
                        Button(
                            onClick = { startDownload(s.info) },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0E7A5F)),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().height(52.dp)
                        ) { Text("আবার চেষ্টা করুন", fontSize = 17.sp, fontWeight = FontWeight.Bold) }
                        Spacer(Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = {
                                laterBuildThisSession = s.info.build
                                state = UpdateState.Hidden
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) { Text("Later", fontSize = 16.sp, color = Color(0xFF0B3D2E)) }
                    }
                    is UpdateState.Hidden -> {}
                }
            }
        }
    }
}
