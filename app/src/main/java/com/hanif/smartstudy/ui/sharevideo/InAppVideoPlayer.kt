package com.hanif.smartstudy.ui.sharevideo

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * অ্যাপের ভেতরেই ভিডিও প্লেয়ার — Facebook-এ না গিয়ে মনোযোগ ধরে রাখতে।
 * Facebook: অফিসিয়াল embed প্লেয়ার (plugins/video.php) WebView-তে।
 * share/fb.watch লিংক redirect অনুসরণ করে canonical ঠিকানা বের করা হয়।
 * YouTube: youtube-nocookie embed একই WebView-তে।
 * Embed ব্যর্থ হলে (ভিডিও Public নয় ইত্যাদি) বার্তা + Facebook-এ খোলার fallback।
 */

private fun youtubeId(url: String): String? {
    val patterns = listOf(
        Regex("""(?:youtube\.com/(?:watch\?v=|shorts/|embed/|live/)|youtu\.be/)([A-Za-z0-9_-]{6,})""")
    )
    return patterns.firstNotNullOfOrNull { it.find(url)?.groupValues?.get(1) }
}

private fun isFacebook(url: String): Boolean =
    url.contains("facebook.com") || url.contains("fb.watch") || url.contains("fb.com")

/** share/fb.watch লিংকের redirect অনুসরণ করে আসল (canonical) ঠিকানা বের করে। */
private suspend fun resolveCanonical(url: String): String = withContext(Dispatchers.IO) {
    var current = url
    repeat(6) {
        try {
            val conn = URL(current).openConnection() as HttpURLConnection
            conn.instanceFollowRedirects = false
            conn.connectTimeout = 8000
            conn.readTimeout = 8000
            conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36")
            val code = conn.responseCode
            val location = conn.getHeaderField("Location")
            conn.disconnect()
            if (code in 300..399 && !location.isNullOrBlank()) {
                current = if (location.startsWith("http")) location
                          else URL(URL(current), location).toString()
            } else return@withContext current
        } catch (e: Exception) {
            return@withContext current
        }
    }
    current
}

private suspend fun embedUrlFor(url: String): String? {
    youtubeId(url)?.let { return "https://www.youtube-nocookie.com/embed/$it?rel=0&playsinline=1" }
    if (isFacebook(url)) {
        val canonical = resolveCanonical(url)
        val href = URLEncoder.encode(canonical, "UTF-8")
        return "https://www.facebook.com/plugins/video.php?href=$href&show_text=false&width=540&height=960"
    }
    return null
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun InAppVideoPlayer(title: String, url: String, onClose: () -> Unit) {
    val context = LocalContext.current
    var embedUrl by remember(url) { mutableStateOf<String?>(null) }
    var resolving by remember(url) { mutableStateOf(true) }
    var failed by remember(url) { mutableStateOf(false) }
    var fullscreenView by remember { mutableStateOf<View?>(null) }
    var chromeClient by remember { mutableStateOf<WebChromeClient?>(null) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    LaunchedEffect(url) {
        embedUrl = embedUrlFor(url)
        resolving = false
        if (embedUrl == null) failed = true
    }
    // Embed পেজ লোডের পর "unavailable" ধরনের লেখা এলে ব্যর্থ ধরা হবে।
    LaunchedEffect(embedUrl) {
        if (embedUrl != null && isFacebook(url)) {
            delay(6000)
            webViewRef?.evaluateJavascript(
                "(function(){return document.body?document.body.innerText.slice(0,2000):''})()"
            ) { text ->
                val t = text?.lowercase().orEmpty()
                if (t.contains("unavailable") || t.contains("not available") ||
                    t.contains("content isn't available") || t.contains("পাওয়া যাচ্ছে না")
                ) failed = true
            }
        }
    }

    BackHandler {
        if (fullscreenView != null) chromeClient?.onHideCustomView() else onClose()
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onClose) { Text("← ফিরুন", color = Color.White) }
                Text(title, color = Color.White, fontWeight = FontWeight.Bold,
                    fontSize = 16.sp, maxLines = 2, modifier = Modifier.weight(1f))
            }

            Box(
                Modifier.fillMaxWidth().weight(1f).background(Color.Black),
                contentAlignment = Alignment.Center
            ) {
                when {
                    resolving -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = Color.White)
                        Spacer(Modifier.height(8.dp))
                        Text("ভিডিও তৈরি হচ্ছে…", color = Color.White, fontSize = 13.sp)
                    }
                    failed -> Column(
                        Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("এই ভিডিওটি অ্যাপের ভেতরে চালানো যাচ্ছে না।",
                            color = Color.White, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(6.dp))
                        Text("ভিডিওটি Public না হলে Facebook embed-এ চালাতে দেয় না।",
                            color = Color.LightGray, fontSize = 13.sp)
                        Spacer(Modifier.height(14.dp))
                        Button(onClick = {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                            }
                        }) { Text("Facebook-এ খুলুন") }
                    }
                    embedUrl != null -> AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            WebView(ctx).apply {
                                webViewRef = this
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.mediaPlaybackRequiresUserGesture = false
                                settings.loadWithOverviewMode = true
                                settings.useWideViewPort = true
                                webViewClient = object : WebViewClient() {
                                    override fun onReceivedError(
                                        view: WebView?, request: WebResourceRequest?,
                                        error: WebResourceError?
                                    ) {
                                        if (request?.isForMainFrame == true) failed = true
                                    }
                                }
                                val client = object : WebChromeClient() {
                                    override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                                        fullscreenView = view
                                        (view?.parent as? ViewGroup)?.removeView(view)
                                    }
                                    override fun onHideCustomView() {
                                        fullscreenView = null
                                    }
                                }
                                chromeClient = client
                                webChromeClient = client
                                loadUrl(embedUrl!!)
                            }
                        },
                        onRelease = { it.destroy() }
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) { Text("Facebook-এ খুলুন", color = Color.White) }
            }
            Text(
                "ভিডিও না চললে উপরের বাটনে Facebook-এ খুলুন।",
                color = Color.Gray, fontSize = 12.sp,
                modifier = Modifier.padding(16.dp)
            )
        }

        // ফুলস্ক্রিন ভিউ
        fullscreenView?.let { fv ->
            AndroidView(
                modifier = Modifier.fillMaxSize().background(Color.Black),
                factory = { ctx ->
                    FrameLayout(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        (fv.parent as? ViewGroup)?.removeView(fv)
                        addView(fv, FrameLayout.LayoutParams(
                            FrameLayout.LayoutParams.MATCH_PARENT,
                            FrameLayout.LayoutParams.MATCH_PARENT
                        ))
                    }
                },
                onRelease = { container -> container.removeAllViews() }
            )
        }
    }
}
