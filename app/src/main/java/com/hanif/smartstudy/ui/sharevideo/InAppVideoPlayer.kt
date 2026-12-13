package com.hanif.smartstudy.ui.sharevideo

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.content.Context
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebSettings
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * অ্যাপের ভেতরেই ভিডিও প্লেয়ার — Facebook-এ না গিয়ে মনোযোগ ধরে রাখতে।
 * Facebook: অফিসিয়াল embed প্লেয়ার (plugins/video.php) WebView-তে।
 * share/fb.watch লিংক redirect অনুসরণ করে canonical ঠিকানা বের করা হয়।
 * YouTube: youtube-nocookie embed একই WebView-তে।
 * পরিষ্কার portrait ফুলস্ক্রিন — উপরে শুধু ফিরুন ও নাম, কোণায় ছোট Facebook বাটন,
 * নিচে চাইলে "এই ফ্রেমটা কভার করো" (pause করে ফ্রেম ধরে কভার বসানো)।
 */

private fun youtubeId(url: String): String? =
    Regex("""(?:youtube\.com/(?:watch\?v=|shorts/|embed/|live/)|youtu\.be/)([A-Za-z0-9_-]{6,})""")
        .find(url)?.groupValues?.get(1)

private fun isFacebook(url: String): Boolean =
    url.contains("facebook.com") || url.contains("fb.watch") || url.contains("fb.com")

/** share/fb.watch লিংক থেকে আসল (canonical) ঠিকানা বের করে।
 *  প্রমাণিত (2026-12-10, আসল share/v লিংক দিয়ে পরীক্ষা): সাধারণ ব্রাউজার
 *  User-Agent-এ Facebook share লিংকে redirect দেয় না, ফলে embed href-এ
 *  share লিংক গেলে Public Reel-এও "Video unavailable" দেখায়।
 *  facebookexternalhit UA-তে একই লিংক 302 দিয়ে /reel/<id>/ ঠিকানায় যায়। */
// Canonical URL ক্যাশ — share/fb.watch লিংক প্রতিবার নেটওয়ার্কে resolve করতে
// গিয়ে ভিডিও লোড ধীর হতো। ID স্থায়ী, তাই একবার বের হলে সেভ করে রাখা হয়
// (memory + SharedPreferences), পরের বার সাথে সাথে পাওয়া যায়।
private val canonicalMemCache = mutableMapOf<String, String>()

private fun canonicalPrefs(context: Context?) =
    context?.applicationContext?.getSharedPreferences("fb_canonical_cache_v2", Context.MODE_PRIVATE)

private suspend fun resolveCanonical(url: String, context: Context? = null): String = withContext(Dispatchers.IO) {
    val direct = normalizeFb(url)
    if (direct.contains("/reel/") || direct.contains("watch/?v=")) return@withContext direct
    synchronized(canonicalMemCache) { canonicalMemCache[url] }?.let { return@withContext it }
    canonicalPrefs(context)?.getString(url, null)?.let {
        synchronized(canonicalMemCache) { canonicalMemCache[url] = it }
        return@withContext it
    }
    val resolved = resolveCanonicalNetwork(url, direct)
    if (resolved.contains("watch/?v=")) {
        synchronized(canonicalMemCache) { canonicalMemCache[url] = resolved }
        canonicalPrefs(context)?.edit()?.putString(url, resolved)?.apply()
    }
    resolved
}

/** পরের ভিডিও আগেই তৈরি রাখা — swipe করলে canonical resolve-এর অপেক্ষা নয়। */
suspend fun prewarmVideoUrl(url: String, context: Context) {
    if (isFacebook(url)) runCatching { resolveCanonical(url, context) }
}

private suspend fun resolveCanonicalNetwork(url: String, direct: String): String = withContext(Dispatchers.IO) {
    val uas = listOf(
        "facebookexternalhit/1.1 (+http://www.facebook.com/externalhit_uatext.php)",
        "TelegramBot (like TwitterBot)"
    )
    for (ua in uas) {
        try {
            var current = url
            var conn: HttpURLConnection? = null
            // Redirect নিজে অনুসরণ: conn.url পড়লেই নেটওয়ার্ক হয় না, তাই
            // আগের কোডে share লিংকই থেকে যেত আর embed-এ "Video unavailable"
            // আসত। Location header ধরে ধরে আসল /reel/<id> পর্যন্ত যাওয়া হয়।
            for (hop in 0 until 6) {
                val c = URL(current).openConnection() as HttpURLConnection
                c.instanceFollowRedirects = false
                c.connectTimeout = 8000
                c.readTimeout = 8000
                c.setRequestProperty("User-Agent", ua)
                c.setRequestProperty("Accept-Language", "en-US")
                val code = c.responseCode
                val loc = c.getHeaderField("Location")
                if (code in 300..399 && !loc.isNullOrBlank()) {
                    current = URL(URL(current), loc).toString()
                    c.disconnect()
                    val n = normalizeFb(current)
                    if (n.contains("watch/?v=")) return@withContext n
                    continue
                }
                conn = c
                break
            }
            val conn2 = conn ?: continue
            val fromFinal = normalizeFb(current)
            if (fromFinal.contains("watch/?v=")) {
                conn2.disconnect(); return@withContext fromFinal
            }
            val body = conn2.inputStream.bufferedReader().use { it.readText() }
            conn2.disconnect()
            val og = Regex("""property="og:url" content="([^"]+)"""").find(body)?.groupValues?.get(1)
                ?: Regex("""rel="canonical" href="([^"]+)"""").find(body)?.groupValues?.get(1)
            if (og != null) {
                val n = normalizeFb(og.replace("&amp;", "&"))
                if (n.contains("/reel/") || n.contains("watch/?v=")) return@withContext n
            }
            // পেজের প্রথম /reel/ ধরা হয় না — ওটা অন্য সুপারিশ করা রিল হতে পারে,
            // ভুল ID cache-এ আটকে গেলে Public ভিডিওতেও unavailable দেখায়।
        } catch (e: Exception) { /* পরের UA চেষ্টা */ }
    }
    direct
}

private fun normalizeFb(u: String): String {
    val s = u.replace("://m.facebook.com", "://www.facebook.com")
        .replace("://mbasic.facebook.com", "://www.facebook.com")
    // Reel → watch: plugins/video.php রিল URL-এ "Video unavailable" দেয়,
    // একই ID watch/?v= হিসেবে দিলে চলে (browser-verified 2026-12-12, signed-out —
    // tap Play; Pause/Mute/Fullscreen কাজ করে, লগইন চায় না)।
    Regex("""/reel/(\d+)""").find(s)?.let { return "https://www.facebook.com/watch/?v=${it.groupValues[1]}" }
    Regex("""/videos/(\d+)""").find(s)?.let { return "https://www.facebook.com/watch/?v=${it.groupValues[1]}" }
    Regex("""[?&]v=(\d+)""").find(s)?.let { return "https://www.facebook.com/watch/?v=${it.groupValues[1]}" }
    return s.substringBefore("?").substringBefore("#")
}

/** Embed HTML।
 *  Facebook: JS SDK পদ্ধতি (fb-video + data-autoplay) — plugins/video.php
 *  iframe-এ Facebook মোবাইলে autoplay দেয় না ("Not applied on mobile"),
 *  তাই আগের autoplay=true প্যারামিটারে ভিডিও চলত না, প্লে বাটন দেখাত।
 *  SDK-তে xfbml.ready থেকে player instance পাওয়া যায়: play() + unmute()
 *  ডাকা যায়, startedPlaying ইভেন্টে চলছে কিনা জানা যায়। SDK কোনো কারণে
 *  না এলে ৬ সেকেন্ড পর পুরনো iframe embed-এ ফিরে যায় (fallback)।
 *  YouTube: youtube-nocookie embed, autoplay=1। */
private suspend fun embedHtmlFor(url: String, context: Context? = null): String? {
    youtubeId(url)?.let { id ->
        val src = "https://www.youtube-nocookie.com/embed/$id?rel=0&playsinline=1&autoplay=1"
        return """
        <!DOCTYPE html><html><head>
        <meta name="viewport" content="width=device-width, initial-scale=1">
        <style>html,body{margin:0;padding:0;background:#000;height:100%;overflow:hidden}
        #wrap{height:100%;display:flex;align-items:center;justify-content:center}
        #box{width:min(100vw,56.25vh);height:min(100vh,177.78vw)}
        iframe{border:none;width:100%;height:100%;display:block}</style></head>
        <body><div id="wrap"><div id="box"><iframe src="$src" allowfullscreen="true"
          allow="autoplay; encrypted-media; picture-in-picture; web-share; fullscreen"
          scrolling="no" frameborder="0"></iframe></div></div></body></html>
        """.trimIndent()
    }
    if (!isFacebook(url)) return null
    val href = resolveCanonical(url, context)
    val hrefEnc = URLEncoder.encode(href, "UTF-8")
    // বিকল্প রূপ: watch/?v= কাজ না করলে /reel/<id>/ দিয়ে আবার চেষ্টা
    val vidId = Regex("""[?&]v=(\d+)""").find(href)?.groupValues?.get(1)
    val altHref = if (vidId != null) "https://www.facebook.com/reel/$vidId/" else href
    val altEnc = URLEncoder.encode(altHref, "UTF-8")
    return """
        <!DOCTYPE html><html><head>
        <meta name="viewport" content="width=device-width, initial-scale=1">
        <style>html,body{margin:0;padding:0;background:#000;height:100%;overflow:hidden}
        /* FB Reels-এর মতো: portrait বাক্স মাঝখানে; ভিডিও portrait না হলে
           বাক্সের মাঝখানে বসবে, টেনে লম্বা হবে না */
        #wrap{height:100%;display:flex;align-items:center;justify-content:center;background:#000}
        #box{width:min(100vw,56.25vh);height:min(100vh,177.78vw);position:relative}
        .fb-video,.fb-video iframe{width:100%!important;height:100%!important}
        iframe{border:none;width:100%;height:100%;display:block}</style></head>
        <body>
        <div id="fb-root"></div>
        <div id="wrap"><div id="box">
        <div class="fb-video" data-href="$href" data-width="540" data-height="960"
             data-show-text="false" data-autoplay="true" data-allowfullscreen="true"></div>
        </div></div>
        <script>
        window.__ssPlaying=false; window.__ssReady=false; window.__ssPlayer=null;
        window.fbAsyncInit=function(){
          FB.init({xfbml:true, version:'v19.0'});
          FB.Event.subscribe('xfbml.ready',function(msg){
            if(msg.type==='video'){
              window.__ssReady=true; window.__ssPlayer=msg.instance;
              msg.instance.subscribe('startedPlaying',function(){
                window.__ssPlaying=true;
                try{msg.instance.unmute();}catch(e){}
              });
              msg.instance.subscribe('paused',function(){window.__ssPlaying=false;});
              try{msg.instance.play();}catch(e){}
            }
          });
        };
        window.__ssPlay=function(){
          if(window.__ssPlayer){try{window.__ssPlayer.play();window.__ssPlayer.unmute();}catch(e){}}
        };
        window.__ssPause=function(){
          if(window.__ssPlayer){try{window.__ssPlayer.pause();}catch(e){}}
        };
        function iframeFallback(h){
          document.getElementById('box').innerHTML='<iframe src="https://www.facebook.com/plugins/video.php?height=960&href='+h+'&show_text=false&width=540&t=0&autoplay=true" allowfullscreen="true" allow="autoplay; encrypted-media; picture-in-picture; web-share; fullscreen" scrolling="no" frameborder="0"></iframe>';
        }
        setTimeout(function(){ if(!window.__ssReady) iframeFallback('$hrefEnc'); },6000);
        // SDK তৈরি হলেও ভিডিও না চললে (unavailable) বিকল্প /reel/ রূপে চেষ্টা
        setTimeout(function(){ if(!window.__ssPlaying) iframeFallback('$altEnc'); },9000);
        </script>
        <script async defer crossorigin="anonymous"
          src="https://connect.facebook.net/en_US/sdk.js"></script>
        </body></html>
    """.trimIndent()
}

/** Embed WebView — প্লেয়ার ও Share ফর্মের প্রিভিউ দুটোতেই ব্যবহার হয়।
 *  onWebViewReady দিয়ে বাইরে থেকে ভিউটা ধরা যায় (PixelCopy কভার ধরার জন্য)।
 *  active=false হলে (pager-এর পাশের পেজ, preload) ভিডিও pause থাকে;
 *  active হলেই play। Facebook-এ SDK play() কাজ না করলে শেষ উপায় হিসেবে
 *  একবার মাঝখানে synthetic tap (প্লে বাটনে) — চলছে জানা গেলে tap হয় না,
 *  তাই চলমান ভিডিও pause হয়ে যাওয়ার ঝুঁকি নেই। */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun VideoEmbedView(
    url: String,
    modifier: Modifier = Modifier,
    active: Boolean = true,
    onWebViewReady: (WebView) -> Unit = {},
    onFailed: () -> Unit = {}
) {
    val context = LocalContext.current
    var embedHtml by remember(url) { mutableStateOf<String?>(null) }
    var resolving by remember(url) { mutableStateOf(true) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    DisposableEffect(Unit) {
        onDispose { webViewRef?.destroy(); webViewRef = null }
    }
    LaunchedEffect(url) {
        embedHtml = embedHtmlFor(url, context)
        resolving = false
        if (embedHtml == null) onFailed()
    }
    // active বদলালে play/pause + autoplay watchdog (শুধু Facebook)
    LaunchedEffect(active, embedHtml) {
        val wv = webViewRef ?: return@LaunchedEffect
        if (embedHtml == null) return@LaunchedEffect
        if (!active) {
            wv.evaluateJavascript("window.__ssPause&&window.__ssPause()", null)
            return@LaunchedEffect
        }
        if (!isFacebook(url)) return@LaunchedEffect
        var tapCount = 0
        // ২০ সেকেন্ড পর্যন্ত দেখো: SDK play() বারবার চেষ্টা, ৫ সেকেন্ডে না চললে
        // একবার center tap (fallback iframe-এর প্লে বাটন), চললেই থামো।
        for (i in 0 until 20) {
            kotlinx.coroutines.delay(1000)
            if (webViewRef !== wv) break
            var playing = false
            val latch = java.util.concurrent.CountDownLatch(1)
            wv.evaluateJavascript(
                "(function(){if(window.__ssPlaying)return 'playing';" +
                "if(window.__ssPlay)window.__ssPlay();return 'waiting';})()"
            ) { result -> playing = result?.contains("playing") == true; latch.countDown() }
            withContext(Dispatchers.IO) { latch.await(900, java.util.concurrent.TimeUnit.MILLISECONDS) }
            if (playing) break
            if (tapCount < 2 && (i == 4 || i == 12) && wv.width > 0 && wv.height > 0) {
                tapCount++
                val x = wv.width / 2f; val y = wv.height / 2f
                val down = SystemClock.uptimeMillis()
                wv.dispatchTouchEvent(MotionEvent.obtain(down, down, MotionEvent.ACTION_DOWN, x, y, 0))
                wv.dispatchTouchEvent(MotionEvent.obtain(down, down + 80, MotionEvent.ACTION_UP, x, y, 0))
            }
        }
    }
    Box(modifier.background(Color.Black), contentAlignment = Alignment.Center) {
        when {
            resolving -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = Color.White)
                Spacer(Modifier.height(8.dp))
                Text("ভিডিও তৈরি হচ্ছে…", color = Color.White, fontSize = 13.sp)
            }
            embedHtml != null -> AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.databaseEnabled = true
                        // player JS/CSS/poster HTTP cache-এ থাকবে — পরের বার দ্রুত
                        settings.cacheMode = WebSettings.LOAD_DEFAULT
                        settings.mediaPlaybackRequiresUserGesture = false
                        settings.loadWithOverviewMode = true
                        settings.useWideViewPort = true
                        CookieManager.getInstance().setAcceptCookie(true)
                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                        webViewClient = object : WebViewClient() {
                            override fun onReceivedError(
                                view: WebView?, request: WebResourceRequest?,
                                error: WebResourceError?
                            ) { /* iframe-এর ভেতরের error main frame-এ আসে না */ }
                        }
                        loadDataWithBaseURL(
                            "https://www.facebook.com/", embedHtml!!, "text/html", "UTF-8", null
                        )
                        webViewRef = this
                        onWebViewReady(this)
                    }
                }
            )
        }
    }
}

/**
 * ফুলস্ক্রিন প্লেয়ার — ঢুকলেই অটো-প্লে (embed-এ autoplay প্যারামিটার +
 * mediaPlaybackRequiresUserGesture=false)। টপ বার ও কভার বাটন ভিডিওর
 * উপরেই ভাসে (overlay), ভিডিও পুরো স্ক্রিন জুড়ে।
 * active=false হলে (Reels pager-এ পাশের পেজ) WebView বসে না — শুধু
 * প্লেসহোল্ডার; এতে একসাথে দুটো ভিডিওর শব্দ বাজে না, swipe থামলেই
 * সেই পেজ active হয়ে অটো-প্লে শুরু করে।
 */
@Composable
fun InAppVideoPlayer(
    title: String,
    url: String,
    onClose: () -> Unit,
    coverId: String? = null,
    onCoverCaptured: ((String) -> Unit)? = null,
    active: Boolean = true,
    pageLabel: String? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var failed by remember(url) { mutableStateOf(false) }
    var fullscreenView by remember { mutableStateOf<View?>(null) }
    var chromeClient by remember { mutableStateOf<WebChromeClient?>(null) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var capturing by remember { mutableStateOf(false) }
    var cropTempPath by remember { mutableStateOf<String?>(null) }

    BackHandler(enabled = active) {
        if (cropTempPath != null) {
            cropTempPath?.let { runCatching { File(it).delete() } }
            cropTempPath = null
        } else if (fullscreenView != null) chromeClient?.onHideCustomView() else onClose()
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        // ── ভিডিও পুরো স্ক্রিন ──
        when {
            failed -> Column(
                Modifier.fillMaxSize().padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    "এই ভিডিওটি অ্যাপের ভেতরে চালানো যাচ্ছে না।",
                    color = Color.White, fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "ভিডিওটি Public না হলে Facebook embed-এ চালাতে দেয় না।",
                    color = Color.LightGray, fontSize = 13.sp
                )
                Spacer(Modifier.height(14.dp))
                Button(onClick = {
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                    }
                }) { Text("Facebook-এ খুলুন") }
            }
            else -> VideoEmbedView(
                url = url,
                modifier = Modifier.fillMaxSize(),
                active = active,
                onWebViewReady = { wv ->
                    webViewRef = wv
                    val client = object : WebChromeClient() {
                        override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                            fullscreenView = view
                            (view?.parent as? ViewGroup)?.removeView(view)
                        }
                        override fun onHideCustomView() { fullscreenView = null }
                    }
                    chromeClient = client
                    wv.webChromeClient = client
                },
                onFailed = { failed = true }
            )
        }

        // ── উপরে ভাসমান বার (gradient-সহ, status bar-এর নিচে) ──
        if (active) Row(
            Modifier.fillMaxWidth().align(Alignment.TopCenter)
                .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent)))
                .statusBarsPadding()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onClose) { Text("← ফিরুন", color = Color.White) }
            Text(
                title.ifBlank { "শিক্ষকের ভিডিও" }, color = Color.White,
                fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 1,
                modifier = Modifier.weight(1f)
            )
            if (pageLabel != null) {
                Text(
                    pageLabel, color = Color.White, fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.22f))
                        .padding(horizontal = 9.dp, vertical = 3.dp)
                )
                Spacer(Modifier.width(8.dp))
            }
            Box(
                Modifier.size(38.dp).clip(CircleShape).background(Color(0xFF1877F2)),
                contentAlignment = Alignment.Center
            ) {
                TextButton(
                    onClick = {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                        }
                    },
                    contentPadding = PaddingValues(0.dp)
                ) { Text("f", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp) }
            }
        }

        // ── নিচে ভাসমান কভার বাটন (থাকলে) ──
        if (active && onCoverCaptured != null && coverId != null && !failed) {
            Button(
                enabled = !capturing,
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF5A623)),
                modifier = Modifier.align(Alignment.BottomCenter)
                    .fillMaxWidth().navigationBarsPadding().padding(16.dp),
                onClick = {
                    val activity = context.findActivity()
                    val wv = webViewRef
                    if (activity == null || wv == null) return@Button
                    capturing = true
                    scope.launch {
                        val path = captureCoverFrameTemp(activity, wv, coverId)
                        capturing = false
                        if (path != null) {
                            cropTempPath = path
                        } else {
                            Toast.makeText(
                                context,
                                "ফ্রেম ধরা যায়নি — ভিডিও pause করে আবার চেষ্টা করুন",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }
                }
            ) {
                Text(
                    if (capturing) "ধরা হচ্ছে…" else "📸 এই ফ্রেমটা কভার করো",
                    color = Color.White, fontWeight = FontWeight.Bold
                )
            }
        }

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
                        addView(fv)
                    }
                }
            )
        }

        // কভার সিলেক্ট — পপআপে (আলাদা স্ক্রিনে নয়)
        if (cropTempPath != null && coverId != null && onCoverCaptured != null) {
            val temp = cropTempPath!!
            CoverCropEditor(
                coverId = coverId,
                tempPath = temp,
                onConfirm = { finalPath ->
                    cropTempPath = null
                    onCoverCaptured(finalPath)
                    Toast.makeText(context, "কভার বসেছে ✅", Toast.LENGTH_SHORT).show()
                },
                onCancel = {
                    runCatching { File(temp).delete() }
                    cropTempPath = null
                }
            )
        }
    }
}
