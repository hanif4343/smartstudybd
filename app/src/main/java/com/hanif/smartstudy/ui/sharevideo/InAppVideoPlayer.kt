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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.ui.input.pointer.pointerInput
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
private suspend fun embedHtmlFor(url: String, context: Context? = null, startActive: Boolean = true): String? {
    youtubeId(url)?.let { id ->
        // YouTube IFrame API — play/pause/seek/unmute বাইরে থেকে (double-tap ±১০সে)
        return """
        <!DOCTYPE html><html><head>
        <meta name="viewport" content="width=device-width, initial-scale=1">
        <style>html,body{margin:0;padding:0;background:#000;height:100%;overflow:hidden}
        #wrap{height:100%;display:flex;align-items:center;justify-content:center}
        #box{width:min(100vw,56.25vh);height:min(100vh,177.78vw)}
        iframe{border:none;width:100%;height:100%;display:block}</style></head>
        <body><div id="wrap"><div id="box"><div id="player"></div></div></div>
        <script>
        window.__ssPlaying=false; window.__ssReady=false; window.__ssPlayer=null;
        window.__ssEverPlayed=false;
        if(typeof window.__ssWantPlay==='undefined')window.__ssWantPlay=$startActive;
        function onYouTubeIframeAPIReady(){
          window.__ssPlayer=new YT.Player('player',{
            videoId:'$id',
            playerVars:{rel:0,playsinline:1,autoplay:window.__ssWantPlay?1:0,controls:1},
            events:{
              onReady:function(e){window.__ssReady=true;
                try{e.target.unMute();}catch(x){}
                if(window.__ssWantPlay){try{e.target.playVideo();}catch(x){}}},
              onStateChange:function(e){
                if(e.data===1){window.__ssPlaying=true;window.__ssEverPlayed=true;
                  try{e.target.unMute();}catch(x){}}
                else if(e.data===2){window.__ssPlaying=false;}
                else if(e.data===0){window.__ssPlaying=false;
                  if(window.__ssWantPlay){try{e.target.seekTo(0,true);e.target.unMute();e.target.playVideo();}catch(x){}}}
              }
            }});
        }
        window.__ssPlay=function(){window.__ssWantPlay=true;
          if(window.__ssPlayer&&window.__ssPlayer.playVideo){
            try{window.__ssPlayer.unMute();window.__ssPlayer.playVideo();}catch(e){}}};
        window.__ssPause=function(){window.__ssWantPlay=false;
          if(window.__ssPlayer&&window.__ssPlayer.pauseVideo){
            try{window.__ssPlayer.pauseVideo();}catch(e){}}};
        window.__ssSeek=function(d){if(window.__ssPlayer&&window.__ssPlayer.getCurrentTime){
          try{var pos=window.__ssPlayer.getCurrentTime()||0;
          var dur=window.__ssPlayer.getDuration()||0;
          var t=Math.max(0,dur>0?Math.min(dur-1,pos+d):pos+d);
          window.__ssPlayer.seekTo(t,true);window.__ssPlay();return t;}catch(e){}}return -1;};
        // timeline/seekbar-এর জন্য: নির্দিষ্ট সময়ে যাওয়া (pause থাকলে pause-ই থাকবে)
        window.__ssSeekTo=function(t){if(window.__ssPlayer&&window.__ssPlayer.seekTo){
          try{var dur=window.__ssPlayer.getDuration()||0;
          var tt=Math.max(0,dur>0?Math.min(dur-1,t):t);
          window.__ssPlayer.seekTo(tt,true);
          if(window.__ssWantPlay){window.__ssPlayer.unMute();window.__ssPlayer.playVideo();}
          return tt;}catch(e){}}return -1;};
        // "বর্তমান|মোট|চলছে(0/1)|ready(0/1)" — Kotlin seekbar পোল করে
        window.__ssInfo=function(){try{var pl=window.__ssPlayer;
          var pos=(pl&&pl.getCurrentTime)?(pl.getCurrentTime()||0):0;
          var dur=(pl&&pl.getDuration)?(pl.getDuration()||0):0;
          return pos+'|'+dur+'|'+(window.__ssPlaying?1:0)+'|'+(window.__ssReady?1:0);
          }catch(e){return '0|0|0|0';}};
        window.__ssState=function(){if(!window.__ssPlaying)return 'waiting';
          try{return window.__ssPlayer.isMuted()?'playing-muted':'playing';}catch(e){return 'playing';}};
        </script>
        <script async src="https://www.youtube.com/iframe_api"></script>
        </body></html>
        """.trimIndent()
    }
    if (!isFacebook(url)) return null
    val href = resolveCanonical(url, context)
    val hrefEnc = URLEncoder.encode(href, "UTF-8")
    // বিকল্প রূপ: watch/?v= কাজ না করলে /reel/<id>/ দিয়ে আবার চেষ্টা
    val vidId = Regex("[?&]v=(\\d+)").find(href)?.groupValues?.get(1)
    val altHref = if (vidId != null) "https://www.facebook.com/reel/$vidId/" else href
    val altEnc = URLEncoder.encode(altHref, "UTF-8")
    return """
        <!DOCTYPE html><html><head>
        <meta name="viewport" content="width=device-width, initial-scale=1">
        <style>html,body{margin:0;padding:0;background:#000;height:100%;overflow:hidden}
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
        window.__ssEverPlayed=false; window.__ssFallback=false;
        if(typeof window.__ssWantPlay==='undefined')window.__ssWantPlay=$startActive;
        window.fbAsyncInit=function(){
          FB.init({xfbml:true, version:'v19.0'});
          FB.Event.subscribe('xfbml.ready',function(msg){
            if(msg.type==='video'){
              window.__ssReady=true; window.__ssPlayer=msg.instance;
              msg.instance.subscribe('startedPlaying',function(){
                window.__ssPlaying=true; window.__ssEverPlayed=true;
                // শব্দ ডিফল্ট ON — কোনো ভিডিও mute থাকবে না
                try{msg.instance.unmute();}catch(e){}
                setTimeout(function(){try{msg.instance.unmute();}catch(e){}},600);
              });
              msg.instance.subscribe('paused',function(){window.__ssPlaying=false;});
              // শেষ হলে Related reels/suggestions নয় — Reels-এর মতো আবার শুরু
              msg.instance.subscribe('finishedPlaying',function(){
                window.__ssPlaying=false;
                if(window.__ssWantPlay){try{msg.instance.seek(0);msg.instance.unmute();msg.instance.play();}catch(e){}}
              });
              if(window.__ssWantPlay){try{msg.instance.unmute();msg.instance.play();}catch(e){}}
              else{try{msg.instance.pause();}catch(e){}}
            }
          });
        };
        window.__ssPlay=function(){window.__ssWantPlay=true;
          if(window.__ssPlayer){try{window.__ssPlayer.unmute();window.__ssPlayer.play();}catch(e){}}};
        window.__ssPause=function(){window.__ssWantPlay=false;
          if(window.__ssPlayer){try{window.__ssPlayer.pause();}catch(e){}}};
        window.__ssSeek=function(d){if(window.__ssPlayer){
          try{var pos=window.__ssPlayer.getCurrentPosition()||0;
          var dur=window.__ssPlayer.getDuration()||0;
          var t=Math.max(0,dur>0?Math.min(dur-1,pos+d):pos+d);
          window.__ssPlayer.seek(t);window.__ssPlay();return t;}catch(e){}}return -1;};
        // timeline/seekbar-এর জন্য: নির্দিষ্ট সময়ে যাওয়া (pause থাকলে pause-ই থাকবে)।
        // fallback iframe-এ player instance নেই — তখন -1 ফেরে, seekbar নিষ্ক্রিয় থাকে।
        window.__ssSeekTo=function(t){if(window.__ssPlayer){
          try{var dur=window.__ssPlayer.getDuration()||0;
          var tt=Math.max(0,dur>0?Math.min(dur-1,t):t);
          window.__ssPlayer.seek(tt);
          if(window.__ssWantPlay){window.__ssPlayer.unmute();window.__ssPlayer.play();}
          return tt;}catch(e){}}return -1;};
        // "বর্তমান|মোট|চলছে(0/1)|ready(0/1)" — Kotlin seekbar পোল করে
        window.__ssInfo=function(){try{var pl=window.__ssPlayer;
          var pos=(pl&&pl.getCurrentPosition)?(pl.getCurrentPosition()||0):0;
          var dur=(pl&&pl.getDuration)?(pl.getDuration()||0):0;
          return pos+'|'+dur+'|'+(window.__ssPlaying?1:0)+'|'+(window.__ssReady?1:0);
          }catch(e){return '0|0|0|0';}};
        window.__ssState=function(){if(!window.__ssPlaying)return 'waiting';
          try{return window.__ssPlayer.isMuted()?'playing-muted':'playing';}catch(e){return 'playing';}};
        function iframeFallback(h){
          if(window.__ssFallback)return; window.__ssFallback=true;
          document.getElementById('box').innerHTML='<iframe src="https://www.facebook.com/plugins/video.php?height=960&href='+h+'&show_text=false&width=540&t=0&autoplay=true" allowfullscreen="true" allow="autoplay; encrypted-media; picture-in-picture; web-share; fullscreen" scrolling="no" frameborder="0"></iframe>';
        }
        // fallback শুধু active পেজে — preload পেজে শব্দ বাজবে না
        setTimeout(function(){ if(!window.__ssReady&&window.__ssWantPlay) iframeFallback('$hrefEnc'); },6000);
        setTimeout(function(){ if(!window.__ssEverPlayed&&window.__ssWantPlay&&!window.__ssFallback) iframeFallback('$altEnc'); },9000);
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
    // Share ফর্মের প্রিভিউতে true: synthetic tap নয়, WebView ফোকাসও নেবে না —
    // নাহলে টাইপ করার মাঝখানে tap-টা textbox থেকে ফোকাস কেড়ে কিবোর্ড
    // নামিয়ে দেয়, আর tap-এ Facebook fb://fullscreen_video লিংকে যেতে চায়।
    previewMode: Boolean = false,
    onWebViewReady: (WebView) -> Unit = {},
    onPlayingChange: (Boolean) -> Unit = {},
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
        embedHtml = embedHtmlFor(url, context, startActive = active)
        resolving = false
        if (embedHtml == null) onFailed()
    }
    // active বদলালে সাথে সাথে play/pause (swipe-এর মাঝেই, settled হওয়ার
    // অপেক্ষা নয় — আগেরটা pause, পরেরটা ভিডিও+শব্দ একসাথে শুরু)।
    LaunchedEffect(active, embedHtml) {
        val wv = webViewRef ?: return@LaunchedEffect
        if (embedHtml == null) return@LaunchedEffect
        if (!active) {
            wv.evaluateJavascript("window.__ssWantPlay=false;window.__ssPause&&window.__ssPause()", null)
            return@LaunchedEffect
        }
        // দেরি না করে এখনই play + unmute
        wv.evaluateJavascript("window.__ssWantPlay=true;window.__ssPlay&&window.__ssPlay()", null)
        var tapCount = 0
        // ~২৪ সেকেন্ড পর্যন্ত ৪০০ms পরপর: চলছে কিনা + mute থাকলে unmute।
        // Facebook SDK play() কাজ না করলে শেষ উপায় center tap (fallback
        // iframe-এর প্লে বাটন) — চলছে জানা গেলে tap হয় না।
        for (i in 0 until 60) {
            if (webViewRef !== wv) break
            var state = "waiting"
            val latch = java.util.concurrent.CountDownLatch(1)
            wv.evaluateJavascript(
                "(function(){if(window.__ssWantPlay===false)return 'paused-user';" +
                "if(window.__ssState)return window.__ssState();" +
                "if(window.__ssPlay)window.__ssPlay();return 'waiting';})()"
            ) { result -> state = result?.trim('"') ?: "waiting"; latch.countDown() }
            withContext(Dispatchers.IO) { latch.await(350, java.util.concurrent.TimeUnit.MILLISECONDS) }
            if (state == "paused-user") break // ব্যবহারকারী নিজে pause করেছেন — tap দিয়ে চালু নয়
            if (state == "playing" || state == "playing-muted") {
                if (state == "playing-muted") {
                    wv.evaluateJavascript("window.__ssPlay&&window.__ssPlay()", null)
                }
                onPlayingChange(true)
                if (state == "playing") break
            }
            if (!previewMode && isFacebook(url) && tapCount < 2 && (i == 10 || i == 25) && wv.width > 0 && wv.height > 0) {
                tapCount++
                val x = wv.width / 2f; val y = wv.height / 2f
                val down = SystemClock.uptimeMillis()
                wv.dispatchTouchEvent(MotionEvent.obtain(down, down, MotionEvent.ACTION_DOWN, x, y, 0))
                wv.dispatchTouchEvent(MotionEvent.obtain(down, down + 80, MotionEvent.ACTION_UP, x, y, 0))
            }
            kotlinx.coroutines.delay(400)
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
                        if (previewMode) {
                            // প্রিভিউ কখনো textbox-এর ফোকাস কাড়বে না — কিবোর্ড
                            // শুধু ব্যবহারকারী অন্য option-এ গেলেই hide হবে।
                            // touch তবু পাবে (pause করে কভার ফ্রেম ধরা যাবে)।
                            isFocusable = false
                            isFocusableInTouchMode = false
                        }
                        webViewClient = object : WebViewClient() {
                            // Facebook প্লেয়ার মাঝে মাঝে fb://fullscreen_video/<id>
                            // জাতীয় native-app লিংকে যেতে চায় — WebView ওই scheme
                            // চেনে না বলে "Webpage not available /
                            // ERR_UNKNOWN_URL_SCHEME" পর্দা এসে প্রিভিউ ঢেকে দিত
                            // (public ভিডিওতেও, privacy-র সমস্যা নয়)।
                            // http/https ছাড়া সব scheme এখানেই আটকে দেওয়া হয়,
                            // embed প্লেয়ার যেমন আছে তেমনই থাকে।
                            override fun shouldOverrideUrlLoading(
                                view: WebView?, request: WebResourceRequest?
                            ): Boolean {
                                val scheme = request?.url?.scheme?.lowercase()
                                return scheme != null && scheme !in
                                    setOf("http", "https", "about", "data", "blob")
                            }
                            @Deprecated("Deprecated in Java")
                            override fun shouldOverrideUrlLoading(
                                view: WebView?, url: String?
                            ): Boolean {
                                val scheme = url?.substringBefore(":", "")?.lowercase()
                                return !scheme.isNullOrBlank() && scheme !in
                                    setOf("http", "https", "about", "data", "blob")
                            }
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

/** সেকেন্ড → "m:ss" / "h:mm:ss" (timeline-এর সময় লেখা)। */
private fun formatVideoTime(sec: Float): String {
    val total = sec.toInt().coerceAtLeast(0)
    val h = total / 3600; val m = (total % 3600) / 60; val ss = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, ss) else "%d:%02d".format(m, ss)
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
    pageLabel: String? = null,
    isAdmin: Boolean = false,
    onDeleteVideo: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var failed by remember(url) { mutableStateOf(false) }
    var fullscreenView by remember { mutableStateOf<View?>(null) }
    var chromeClient by remember { mutableStateOf<WebChromeClient?>(null) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var capturing by remember { mutableStateOf(false) }
    var cropTempPath by remember { mutableStateOf<String?>(null) }
    // প্রথমবার চলার আগে loading পর্দা — pause বাটন সামনে দেখা যাবে না
    var hasPlayed by remember(url) { mutableStateOf(false) }
    // কন্ট্রোল (উপরের বার + মাঝের ⏸/▶ + নিচের timeline) — প্রথম touch-এ আসে,
    // চলমান অবস্থায় কিছুক্ষণ পর নিজে লুকায়, pause অবস্থায় থেকে যায়।
    var showControls by remember(url) { mutableStateOf(false) } // খোলার সাথে সাথে নয়, running অবস্থায় touch করলেই
    var controlsTick by remember { mutableStateOf(0) } // interaction-এ auto-hide টাইমার রিসেট
    var isPlaying by remember(url) { mutableStateOf(false) }
    var positionSec by remember(url) { mutableStateOf(0f) }
    var durationSec by remember(url) { mutableStateOf(0f) }
    var playerReady by remember(url) { mutableStateOf(false) }
    var draggingSeek by remember { mutableStateOf(false) }
    // toggle/seek-এর পরপরই পোলের পুরনো মান আইকন/স্লাইডার উল্টে দেবে না
    var lastToggleAt by remember { mutableStateOf(0L) }
    var lastSeekAt by remember { mutableStateOf(0L) }
    var dragPositionSec by remember { mutableStateOf(0f) }
    var seekHint by remember { mutableStateOf<Pair<String, Long>?>(null) }
    var showAdminMenu by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    LaunchedEffect(seekHint) {
        if (seekHint != null) { kotlinx.coroutines.delay(750); seekHint = null }
    }
    // JS থেকে অবস্থা পোল: বর্তমান সময় / মোট সময় / চলছে কিনা (seekbar + আইকন)
    LaunchedEffect(active, url, webViewRef) {
        val wv = webViewRef ?: return@LaunchedEffect
        if (!active) return@LaunchedEffect
        while (true) {
            wv.evaluateJavascript("window.__ssInfo?window.__ssInfo():'0|0|0|0'") { result ->
                val parts = result?.trim('"')?.split("|")
                if (parts != null && parts.size == 4) {
                    val pos = parts[0].toFloatOrNull() ?: 0f
                    val dur = parts[1].toFloatOrNull() ?: 0f
                    val nowMs = SystemClock.uptimeMillis()
                    if (!draggingSeek && nowMs - lastSeekAt > 1000) positionSec = pos
                    if (dur > 0f) durationSec = dur
                    // fallback iframe-এ ready=0 ও playing সবসময় 0 — তখন
                    // লোকাল optimistic অবস্থাই থাকবে, পোল উল্টাবে না
                    if (nowMs - lastToggleAt > 1200 && (parts[3] == "1" || parts[2] == "1")) {
                        isPlaying = parts[2] == "1"
                    }
                    playerReady = parts[3] == "1"
                    if (isPlaying) hasPlayed = true
                }
            }
            kotlinx.coroutines.delay(500)
        }
    }
    // কন্ট্রোল auto-hide: চললে ৩ সেকেন্ড পর লুকায়; pause/drag/admin মেনুতে থাকে
    LaunchedEffect(showControls, isPlaying, draggingSeek, showAdminMenu, controlsTick) {
        if (showControls && isPlaying && !draggingSeek && !showAdminMenu) {
            kotlinx.coroutines.delay(3000)
            showControls = false
        }
    }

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
                onPlayingChange = { if (it) hasPlayed = true },
                onFailed = { failed = true }
            )
        }

        // ── gesture পর্দা: press-এ pause/suggestions নয় (tap Facebook-এ
        // পৌঁছায় না — নিচের strip-সহ পুরো স্ক্রিন), দুই পাশে double-tap =
        // ১০ সেকেন্ড পেছনে/সামনে। নিজেদের কন্ট্রোল (⏸/▶, timeline, উপরের
        // বার, কভার বাটন) এই পর্দার উপরে বসে, তাই সেগুলোর touch ঠিক থাকে। ──
        if (!failed) Box(
            Modifier.fillMaxSize()
                .pointerInput(url) {
                    detectTapGestures(
                        onTap = {
                            // প্রথম touch-এ সরাসরি pause নয় — কন্ট্রোল আসে;
                            // আবার tap (চলমান অবস্থায়) কন্ট্রোল লুকায়।
                            // pause অবস্থায় tap-এ কন্ট্রোল থেকে যায়।
                            if (!showControls) { showControls = true; controlsTick++ }
                            else if (isPlaying || !hasPlayed) showControls = false
                            else controlsTick++
                        },
                        onDoubleTap = { offset ->
                            val delta = if (offset.x < size.width / 2f) -10 else 10
                            webViewRef?.evaluateJavascript(
                                "window.__ssSeek&&window.__ssSeek($delta)", null
                            )
                            seekHint = (if (delta < 0) "⏪ ১০ সেকেন্ড" else "১০ সেকেন্ড ⏩") to
                                SystemClock.uptimeMillis()
                            showControls = true; controlsTick++
                        }
                    )
                }
        )
        // seek ইঙ্গিত
        seekHint?.let { (label, _) ->
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    label, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 20.sp,
                    modifier = Modifier.clip(RoundedCornerShape(50))
                        .background(Color.Black.copy(alpha = 0.55f))
                        .padding(horizontal = 18.dp, vertical = 9.dp)
                )
            }
        }
        // ── মাঝখানে play/pause বাটন: চললে ⏸, থামলে ▶; click-এ toggle ──
        if (active && showControls && hasPlayed && !failed && fullscreenView == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Box(
                    Modifier.size(76.dp).clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.28f))
                        .clickable {
                            controlsTick++
                            lastToggleAt = SystemClock.uptimeMillis()
                            if (isPlaying) {
                                isPlaying = false
                                if (playerReady) {
                                    webViewRef?.evaluateJavascript(
                                        "window.__ssPause&&window.__ssPause()", null
                                    )
                                } else {
                                    // FB fallback iframe: JS player নেই — মাঝখানে tap-ই toggle
                                    webViewRef?.let { wv ->
                                        val x = wv.width / 2f; val y = wv.height / 2f
                                        val down = SystemClock.uptimeMillis()
                                        wv.dispatchTouchEvent(MotionEvent.obtain(down, down, MotionEvent.ACTION_DOWN, x, y, 0))
                                        wv.dispatchTouchEvent(MotionEvent.obtain(down, down + 80, MotionEvent.ACTION_UP, x, y, 0))
                                    }
                                }
                            } else {
                                isPlaying = true
                                if (playerReady) {
                                    webViewRef?.evaluateJavascript(
                                        "window.__ssPlay&&window.__ssPlay()", null
                                    )
                                } else {
                                    webViewRef?.let { wv ->
                                        val x = wv.width / 2f; val y = wv.height / 2f
                                        val down = SystemClock.uptimeMillis()
                                        wv.dispatchTouchEvent(MotionEvent.obtain(down, down, MotionEvent.ACTION_DOWN, x, y, 0))
                                        wv.dispatchTouchEvent(MotionEvent.obtain(down, down + 80, MotionEvent.ACTION_UP, x, y, 0))
                                    }
                                }
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        if (isPlaying) "⏸" else "▶",
                        color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        // ── loading পর্দা (প্রথম play পর্যন্ত) ──
        if (!failed && !hasPlayed) Column(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.72f)),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            CircularProgressIndicator(color = Color.White)
            Spacer(Modifier.height(10.dp))
            Text("ভিডিও লোড হচ্ছে…", color = Color.White, fontSize = 14.sp)
        }

        // ── উপরে ভাসমান বার (gradient-সহ, status bar-এর নিচে) ──
        if (active && showControls) Row(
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
            if (isAdmin && onDeleteVideo != null) {
                Spacer(Modifier.width(4.dp))
                Box(
                    Modifier.size(38.dp).clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.22f)),
                    contentAlignment = Alignment.Center
                ) {
                    TextButton(
                        onClick = { showAdminMenu = true },
                        contentPadding = PaddingValues(0.dp)
                    ) { Text("⋮", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 20.sp) }
                }
            }
        }

        // ── admin ⋮ মেনু (উপরের লাইনে, সাধারণ ব্যবহারকারী দেখবে না) ──
        if (active && showControls && isAdmin && onDeleteVideo != null) {
            Box(Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(top = 52.dp, end = 8.dp)) {
                DropdownMenu(expanded = showAdminMenu, onDismissRequest = { showAdminMenu = false }) {
                    DropdownMenuItem(
                        text = { Text("🗑 ভিডিও মুছুন (Admin)") },
                        onClick = { showAdminMenu = false; confirmDelete = true }
                    )
                    DropdownMenuItem(
                        text = { Text("Facebook-এ খুলুন") },
                        onClick = {
                            showAdminMenu = false
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                            }
                        }
                    )
                }
            }
        }
        if (confirmDelete && onDeleteVideo != null) {
            AlertDialog(
                onDismissRequest = { confirmDelete = false },
                title = { Text("ভিডিও মুছে ফেলবেন?") },
                text = { Text("\"$title\" মুছে ফেলা হবে।") },
                confirmButton = {
                    TextButton(onClick = { confirmDelete = false; onDeleteVideo() }) {
                        Text("মুছুন", color = Color(0xFFDC2626))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { confirmDelete = false }) { Text("না") }
                }
            )
        }

        // ── একদম নিচে timeline/seekbar: বর্তমান/মোট সময়, টেনে seek ──
        // কভার বাটন থাকলে timeline তার উপরে বসে, নইলে একদম নিচে।
        if (active && showControls && hasPlayed && !failed && fullscreenView == null) {
            val hasCoverBtn = onCoverCaptured != null && coverId != null
            val shownPos = if (draggingSeek) dragPositionSec else positionSec
            Row(
                Modifier.align(Alignment.BottomCenter)
                    .padding(bottom = if (hasCoverBtn) 76.dp else 0.dp)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f))
                        )
                    )
                    .navigationBarsPadding()
                    .pointerInput(url) {
                        // timeline-এর ফাঁকা জায়গার tap Facebook-এ পৌঁছাবে না
                        detectTapGestures(onTap = { controlsTick++ })
                    }
                    .padding(horizontal = 12.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    if (durationSec > 0f) formatVideoTime(shownPos) else "--:--",
                    color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold
                )
                Slider(
                    value = shownPos.coerceIn(0f, durationSec.coerceAtLeast(1f)),
                    onValueChange = { draggingSeek = true; dragPositionSec = it },
                    onValueChangeFinished = {
                        positionSec = dragPositionSec
                        webViewRef?.evaluateJavascript(
                            "window.__ssSeekTo&&window.__ssSeekTo($dragPositionSec)", null
                        )
                        draggingSeek = false
                        lastSeekAt = SystemClock.uptimeMillis()
                        controlsTick++
                    },
                    valueRange = 0f..durationSec.coerceAtLeast(1f),
                    // FB fallback iframe-এ duration/seek নেই — তখন নিষ্ক্রিয়
                    enabled = durationSec > 0f && playerReady,
                    colors = SliderDefaults.colors(
                        thumbColor = Color(0xFFFF3B30),
                        activeTrackColor = Color(0xFFFF3B30),
                        inactiveTrackColor = Color.White.copy(alpha = 0.35f),
                        disabledThumbColor = Color.White.copy(alpha = 0.5f),
                        disabledActiveTrackColor = Color.White.copy(alpha = 0.35f),
                        disabledInactiveTrackColor = Color.White.copy(alpha = 0.2f)
                    ),
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
                )
                Text(
                    if (durationSec > 0f) formatVideoTime(durationSec) else "--:--",
                    color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold
                )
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
