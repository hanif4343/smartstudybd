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
import android.webkit.CookieManager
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

/** share/fb.watch লিংক থেকে আসল (canonical) ঠিকানা বের করে।
 *  প্রমাণিত (2026-12-10, আসল share/v লিংক দিয়ে পরীক্ষা): সাধারণ ব্রাউজার
 *  User-Agent-এ Facebook share লিংকে redirect দেয় না (400/200, Location নেই),
 *  ফলে আগের কোড embed href-এ share লিংকটাই পাঠাত — embed সেটা চেনে না,
 *  Public Reel-এও "Video unavailable" দেখায়।
 *  facebookexternalhit (Facebook-এর নিজের link-preview crawler) UA-তে
 *  একই লিংক 302 দিয়ে সরাসরি /reel/<id>/ ঠিকানায় যায় এবং og:url-ও
 *  canonical ঠিকানা দেয়। তাই resolve-এ এই UA ব্যবহার করা হয়। */
private suspend fun resolveCanonical(url: String): String = withContext(Dispatchers.IO) {
    // ইতিমধ্যে canonical হলে নেটওয়ার্ক লাগবে না
    val direct = normalizeFb(url)
    if (direct.contains("/reel/") || direct.contains("watch/?v=")) return@withContext direct
    val uas = listOf(
        "facebookexternalhit/1.1 (+http://www.facebook.com/externalhit_uatext.php)",
        "TelegramBot (like TwitterBot)"
    )
    for (ua in uas) {
        try {
            val conn = URL(url).openConnection() as HttpURLConnection
            conn.instanceFollowRedirects = true
            conn.connectTimeout = 8000
            conn.readTimeout = 8000
            conn.setRequestProperty("User-Agent", ua)
            conn.setRequestProperty("Accept-Language", "en-US")
            val finalUrl = conn.url.toString()
            val fromFinal = normalizeFb(finalUrl)
            if (fromFinal.contains("/reel/") || fromFinal.contains("watch/?v=")) {
                conn.disconnect(); return@withContext fromFinal
            }
            // redirect না হলে পেজের og:url / canonical থেকে আসল ঠিকানা
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()
            val og = Regex("""property="og:url" content="([^"]+)"""").find(body)?.groupValues?.get(1)
                ?: Regex("""rel="canonical" href="([^"]+)"""").find(body)?.groupValues?.get(1)
            if (og != null) {
                val n = normalizeFb(og.replace("&amp;", "&"))
                if (n.contains("/reel/") || n.contains("watch/?v=")) return@withContext n
            }
            Regex("""/reel/(\d+)""").find(body)?.let {
                return@withContext "https://www.facebook.com/reel/${it.groupValues[1]}/"
            }
        } catch (e: Exception) { /* পরের UA চেষ্টা */ }
    }
    direct
}

private fun normalizeFb(u: String): String {
    var s = u.replace("://m.facebook.com", "://www.facebook.com")
             .replace("://mbasic.facebook.com", "://www.facebook.com")
    Regex("""/reel/(\d+)""").find(s)?.let { return "https://www.facebook.com/reel/${it.groupValues[1]}/" }
    Regex("""/videos/(\d+)""").find(s)?.let { return "https://www.facebook.com/watch/?v=${it.groupValues[1]}" }
    Regex("""[?&]v=(\d+)""").find(s)?.let { return "https://www.facebook.com/watch/?v=${it.groupValues[1]}" }
    // share লিংকই থেকে গেলে query ফেলে সেটাই রাখা হয় — embed নিজে resolve করে
    return s.substringBefore("?").substringBefore("#")
}

/** Embed HTML — plugins/video.php সরাসরি main frame-এ লোড করলে Facebook 403 দেয়,
 *  তাই অফিসিয়াল পদ্ধতিতে iframe-এর ভেতরে বসাতে হয়। */
private suspend fun embedHtmlFor(url: String): String? {
    val src: String = when {
        youtubeId(url) != null ->
            "https://www.youtube-nocookie.com/embed/${youtubeId(url)}?rel=0&playsinline=1"
        isFacebook(url) -> {
            val canonical = resolveCanonical(url)
            val href = URLEncoder.encode(canonical, "UTF-8")
            "https://www.facebook.com/plugins/video.php?height=960&href=$href&show_text=false&width=540&t=0"
        }
        else -> return null
    }
    return """
        <!DOCTYPE html><html><head>
        <meta name="viewport" content="width=device-width, initial-scale=1">
        <style>html,body{margin:0;padding:0;background:#000;height:100%}
        iframe{border:none;width:100%;height:100%;display:block}</style></head>
        <body><iframe src="$src" allowfullscreen="true"
          allow="autoplay; encrypted-media; picture-in-picture; web-share; fullscreen"
          scrolling="no" frameborder="0"></iframe></body></html>
    """.trimIndent()
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun InAppVideoPlayer(title: String, url: String, onClose: () -> Unit) {
    val context = LocalContext.current
    var embedHtml by remember(url) { mutableStateOf<String?>(null) }
    var resolving by remember(url) { mutableStateOf(true) }
    var failed by remember(url) { mutableStateOf(false) }
    var fullscreenView by remember { mutableStateOf<View?>(null) }
    var chromeClient by remember { mutableStateOf<WebChromeClient?>(null) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    LaunchedEffect(url) {
        embedHtml = embedHtmlFor(url)
        resolving = false
        if (embedHtml == null) failed = true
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
                    embedHtml != null -> AndroidView(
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
                                CookieManager.getInstance().setAcceptCookie(true)
                                CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                                webViewClient = object : WebViewClient() {
                                    override fun onReceivedError(
                                        view: WebView?, request: WebResourceRequest?,
                                        error: WebResourceError?
                                    ) {
                                        // iframe-এর ভেতরের error main frame-এ আসে না;
                                        // ব্যর্থ হলে নিচের Facebook বাটনই fallback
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
                                loadDataWithBaseURL("https://www.facebook.com/", embedHtml!!, "text/html", "UTF-8", null)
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
