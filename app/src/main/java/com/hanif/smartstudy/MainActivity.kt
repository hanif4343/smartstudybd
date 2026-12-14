package com.hanif.smartstudy

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInClient
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import com.hanif.smartstudy.service.SmartStudyFirebaseService
import com.hanif.smartstudy.ui.navigation.SmartStudyNavGraph
import com.hanif.smartstudy.ui.shared.OfflineBanner
import com.hanif.smartstudy.ui.shared.ProvideSmartTextToolbar
import com.hanif.smartstudy.ui.theme.*
import android.Manifest
import android.app.AlarmManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.hanif.smartstudy.receiver.ReminderReceiver
import com.hanif.smartstudy.ui.shared.ToastHost
import com.hanif.smartstudy.ui.shared.rememberToastState
import com.hanif.smartstudy.worker.NotificationPollWorker
import com.hanif.smartstudy.util.ConnectivityObserver
import com.hanif.smartstudy.util.DeepLinkAction
import com.hanif.smartstudy.util.SessionManager
import com.hanif.smartstudy.util.parseDeepLink

// ─────────────────────────────────────────────────────────────
//  MainActivity — Google Sign-In + theme + offline banner
// ─────────────────────────────────────────────────────────────

class MainActivity : ComponentActivity() {

    private lateinit var session: SessionManager
    private var sessionStartMs = 0L

    // Notification tap থেকে আসা deep link — mutableState হওয়ায় warm-start এ
    // (app আগে থেকেই খোলা থাকা অবস্থায় notification tap) onNewIntent থেকে
    // আপডেট হলেও Compose recomposition ট্রিগার হয়ে ঠিক জায়গায় নিয়ে যায়।
    private val pendingDeepLink = mutableStateOf(DeepLinkAction(DeepLinkAction.Type.NONE))

    // Facebook থেকে Share করা ভিডিও লিংক — থাকলে সেভ স্ক্রিন দেখাবে
    private val pendingSharedText = mutableStateOf<String?>(null)

    // ── সহজ শেয়ার (2026-12-15): Facebook-এর নিজের শেয়ার শিটে আমাদের অ্যাপ
    // ঢোকানো যায় না (ওটা Facebook-এর নিয়ন্ত্রণে)। তাই বিকল্প পথ:
    // Facebook-এ "Copy link" → Smart Study খুললেই নিচে এক-ট্যাপ সেভ ব্যানার।
    // একই লিংক বারবার দেখানো হবে না (বাদ/সেভ করা লিংক মনে থাকে)। ──
    private val clipboardVideoLink = mutableStateOf<String?>(null)
    private var forceClipboardCheck = false

    private fun videoLinkFrom(text: String?): String? {
        if (text.isNullOrBlank()) return null
        val url = Regex("https?://\\S+").find(text)?.value?.trimEnd('.', ',', ')', '"') ?: return null
        val host = runCatching { Uri.parse(url).host?.lowercase() }.getOrNull() ?: return null
        val ok = host == "fb.watch" || host.endsWith("facebook.com") ||
            host == "youtu.be" || host.endsWith("youtube.com")
        return if (ok) url else null
    }

    private fun handledLinkPrefs() = getSharedPreferences("share_easy", Context.MODE_PRIVATE)

    private fun markLinkHandled(link: String) {
        handledLinkPrefs().edit().putString("last_handled_link", link).apply()
    }

    private fun checkClipboardForVideoLink() {
        if (pendingSharedText.value != null) return
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        val clipText = runCatching {
            cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(this)?.toString()
        }.getOrNull()
        val link = videoLinkFrom(clipText)
        if (link == null) {
            if (forceClipboardCheck) {
                Toast.makeText(this,
                    "আগে Facebook ভিডিওতে Share → Copy link করুন, তারপর এখানে আসুন",
                    Toast.LENGTH_LONG).show()
            }
            forceClipboardCheck = false
            return
        }
        val alreadyHandled = handledLinkPrefs().getString("last_handled_link", null) == link
        if (alreadyHandled && !forceClipboardCheck) return
        forceClipboardCheck = false
        clipboardVideoLink.value = link
    }

    // Android শেয়ার শিটের উপরের সারিতে Direct Share টার্গেট ("ভিডিও সেভ") —
    // Facebook-এ Share → More চাপলেই উপরে আসার কথা, নিচে খুঁজতে হবে না।
    private fun publishSharingShortcut() {
        runCatching {
            val shortcut = ShortcutInfoCompat.Builder(this, "save_video_share")
                .setShortLabel("ভিডিও সেভ")
                .setLongLabel("Smart Study-তে ভিডিও সেভ")
                .setIcon(IconCompat.createWithResource(this, R.mipmap.ic_launcher))
                .setIntent(Intent(this, MainActivity::class.java).apply {
                    action = Intent.ACTION_SEND
                    type = "text/plain"
                })
                .setCategories(setOf("com.hanif.smartstudy.category.SAVE_VIDEO"))
                .setLongLived(true)
                .build()
            ShortcutManagerCompat.pushDynamicShortcut(this, shortcut)
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        // Clipboard পড়া যায় শুধু অ্যাপ সামনে (focus-এ) থাকলে — তাই এখানে চেক
        if (hasFocus) checkClipboardForVideoLink()
    }

    private fun sharedTextFrom(intent: Intent?): String? =
        if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain")
            intent.getStringExtra(Intent.EXTRA_TEXT)?.takeIf { it.isNotBlank() }
        else null

    // Google Sign-In
    private lateinit var googleSignInClient: GoogleSignInClient
    private var googleSignInCallback: ((email: String, name: String, photoUrl: String, idToken: String) -> Unit)? = null
    private var googleSignInErrorCallback: ((msg: String) -> Unit)? = null

    private val googleSignInLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val task = GoogleSignIn.getSignedInAccountFromIntent(result.data)
        try {
            val account = task.getResult(ApiException::class.java)
            val email    = account.email    ?: ""
            val name     = account.displayName ?: ""
            val photoUrl = account.photoUrl?.toString() ?: ""
            val idToken  = account.idToken ?: ""
            Log.d("GoogleSignIn", "Success: $email")
            googleSignInCallback?.invoke(email, name, photoUrl, idToken)
        } catch (e: ApiException) {
            Log.e("GoogleSignIn", "Failed statusCode=${e.statusCode} msg=${e.message}")
            val reason = when (e.statusCode) {
                10   -> "Developer error (${e.statusCode}): SHA-1 বা OAuth Client ID ঠিক নেই"
                12500-> "Google Play Services আপডেট করো"
                12501-> "Sign-in বাতিল করা হয়েছে"
                7    -> "নেটওয়ার্ক সমস্যা"
                else -> "Google Sign-in ব্যর্থ (কোড: ${e.statusCode})"
            }
            googleSignInErrorCallback?.invoke(reason)
        } finally {
            googleSignInCallback      = null
            googleSignInErrorCallback = null
        }
    }

    // AuthScreen থেকে call হবে
    fun startGoogleSignIn(
        onSuccess: (email: String, name: String, photoUrl: String, idToken: String) -> Unit,
        onError: (msg: String) -> Unit
    ) {
        googleSignInCallback      = onSuccess
        googleSignInErrorCallback = onError
        // signOut করে fresh account picker দেখাও
        // addOnCompleteListener main thread এ run করে, তাই launch সরাসরি কাজ করবে
        googleSignInClient.signOut().addOnCompleteListener(this) {
            googleSignInLauncher.launch(googleSignInClient.signInIntent)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        session = SessionManager(this)

        // ── Phase 6 (db-migration-v2): পুরনো Sheet schema মাইগ্রেশনে সব প্রশ্নের ID
        // রিজেনারেট হয়েছে — bookmarks/wrong-answer/progress/study-done-এর পুরনো cache
        // (পুরনো ID দিয়ে সেভ) এখন orphaned, per-install একবারই ক্লিয়ার করা হয় (দেখো
        // SessionManager.clearStaleContentIdCacheIfNeeded()-এর কমেন্ট) ──
        session.clearStaleContentIdCacheIfNeeded()

        // Google Sign-In client configure
        val webClientId = getString(R.string.default_web_client_id)
        val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestEmail()
            .requestProfile()
            .requestIdToken(webClientId)
            .build()
        googleSignInClient = GoogleSignIn.getClient(this, gso)

        // Notification channel create করো
        ReminderReceiver.createChannel(this)

        // Notification permission (Android 13+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this,
                    arrayOf(Manifest.permission.POST_NOTIFICATIONS), 100)
            }
        }

        // রিমাইন্ডার নির্ভরযোগ্য করতে: exact-alarm permission নিশ্চিত করো (Android 12+)
        // এটা না থাকলে SCHEDULE_EXACT_ALARM declare করা সত্ত্বেও alarm silently দেরিতে/বাদ পড়ে যেতে পারে,
        // বিশেষ করে vivo/Xiaomi/Oppo-র মতো aggressive battery-management OEM-এ।
        // NOTE: আগে এটা প্রতিবার app খোলার সময় চেক হত, ফলে permission না দেওয়া পর্যন্ত
        // প্রতি লঞ্চেই Settings এ চলে যেত — এটাই "app opening slow" মনে হওয়ার একটা বড় কারণ ছিল।
        // এখন থেকে শুধু জীবনে একবারই জিজ্ঞেস করা হবে (SettingsScreen এ রিমাইন্ডার অন করার
        // সময় প্রয়োজনে আবার সরাসরি জিজ্ঞেস করা হয়, তাই এখানে বারবার দরকার নেই)।
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !session.hasAskedExactAlarmPermission()) {
            val am = getSystemService(ALARM_SERVICE) as AlarmManager
            if (!am.canScheduleExactAlarms()) {
                session.setAskedExactAlarmPermission()
                try {
                    startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                        data = Uri.parse("package:$packageName")
                    })
                } catch (e: Exception) {
                    Log.e("ExactAlarm", "Could not open exact alarm settings", e)
                }
            }
        }

        // ব্যাটারি অপ্টিমাইজেশন থেকে app-কে বাদ রাখার অনুরোধ — vivo (FuntouchOS/OriginOS) সহ
        // অনেক OEM background-এ app বন্ধ থাকলে নিজে থেকেই scheduled alarm cancel করে দেয়।
        // এটা exempt না করলে রিমাইন্ডার মাঝে মাঝে বাজবে না, যদিও কোড সঠিকভাবে alarm set করেছে।
        // (উপরের নোটের মতো — এটাও এখন জীবনে একবারই জিজ্ঞেস করা হয়, প্রতি app-open এ নয়)
        if (!session.hasAskedBatteryOptPermission()) {
            val powerManager = getSystemService(POWER_SERVICE) as PowerManager
            if (!powerManager.isIgnoringBatteryOptimizations(packageName)) {
                session.setAskedBatteryOptPermission()
                try {
                    startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                        data = Uri.parse("package:$packageName")
                    })
                } catch (e: Exception) {
                    Log.e("BatteryOpt", "Could not request battery optimization exemption", e)
                }
            }
        }

        NotificationPollWorker.schedule(this)

        pendingDeepLink.value = intent?.parseDeepLink() ?: DeepLinkAction(DeepLinkAction.Type.NONE)
        pendingSharedText.value = sharedTextFrom(intent)
        pendingSharedText.value?.let { videoLinkFrom(it)?.let(::markLinkHandled) }
        if (intent?.action == "com.hanif.smartstudy.action.SAVE_FROM_CLIPBOARD") {
            forceClipboardCheck = true
        }
        publishSharingShortcut()

        setContent {
            val darkFlow  = remember { session.darkModeFlow() }
            val themeFlow = remember { session.themeColorFlow() }
            val scaleFlow = remember { session.fontScaleFlow() }
            // ── PERF FIX: আগে initial ভ্যালু হিসেবে session.isDarkMode()/getThemeColor()/
            // getFontScale() সরাসরি কল হতো — এগুলো Composable body-র সাধারণ argument
            // বলে প্রতিবার recomposition এ আবার কল হতো। remember দিয়ে শুধু প্রথমবারই
            // (composition-এ ঢোকার সময়) একবার নেওয়া হচ্ছে, পরের recomposition এ আর না। ──
            val initialDark  = remember { session.isDarkMode() }
            val initialTheme = remember { session.getThemeColor() }
            val initialScale = remember { session.getFontScale() }
            val isDark    by darkFlow.collectAsState(initial = initialDark)
            val themeStr  by themeFlow.collectAsState(initial = initialTheme)
            val uiScale   by scaleFlow.collectAsState(initial = initialScale)
            val appTheme  = themeFromString(themeStr)

            val isOnline by ConnectivityObserver.observe(this@MainActivity)
                .collectAsState(initial = true)
            val pendingSync = remember { session.getPendingSyncCount() }

            SmartStudyTheme(darkTheme = isDark, appTheme = appTheme, uiScale = uiScale) {
                // ── টেক্সট সিলেকশন টুলবার (Copy/Select all/Share/Web Search/Read Aloud) ──
                // পুরো অ্যাপের রুটে একবার wrap করলেই সব স্ক্রিনের SelectionContainer এ
                // এই ৫টা অপশনই আসবে — আলাদা করে প্রতিটা স্ক্রিন এডিট করার দরকার নেই।
                ProvideSmartTextToolbar {
                Surface(modifier = Modifier.fillMaxSize()) {
                    Box(Modifier.fillMaxSize()) {

                        val toastState = rememberToastState()

                        // ── স্ট্রিক ও অ্যাচিভমেন্ট ইনফো-কার্ড (আগে সাবমিটের পরে এখানেই পপআপ
                        // হতো) ইউজারের অনুরোধে সরিয়ে দেওয়া হলো — এখন এই দুটো callback no-op ──
                        SmartStudyNavGraph(
                            deepLink              = pendingDeepLink.value,
                            onAchievementUnlocked = { },
                            onStreakUpdated       = { }
                        )
                        ToastHost(state = toastState)

                        // ── কপি করা ভিডিও লিংক: এক-ট্যাপ সেভ ব্যানার ──
                        if (pendingSharedText.value == null) {
                            clipboardVideoLink.value?.let { link ->
                                Card(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .fillMaxWidth()
                                        .navigationBarsPadding()
                                        .padding(horizontal = 12.dp, vertical = 84.dp)
                                ) {
                                    Column(Modifier.padding(14.dp)) {
                                        Text("ভিডিও লিংক কপি করা আছে",
                                            fontSize = 16.sp,
                                            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                                        Text("Study-তে সেভ করবেন?",
                                            fontSize = 13.sp,
                                            modifier = Modifier.padding(top = 2.dp, bottom = 8.dp))
                                        Row {
                                            Button(onClick = {
                                                markLinkHandled(link)
                                                clipboardVideoLink.value = null
                                                pendingSharedText.value = link
                                            }) { Text("সেভ করুন") }
                                            TextButton(onClick = {
                                                markLinkHandled(link)
                                                clipboardVideoLink.value = null
                                            }, modifier = Modifier.padding(start = 8.dp)) {
                                                Text("বাদ দিন")
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // ── Share করা ভিডিও সেভ স্ক্রিন (সবার উপরে) ──
                        pendingSharedText.value?.let { shared ->
                            com.hanif.smartstudy.ui.sharevideo.ShareVideoScreen(
                                sharedText = shared,
                                onDone = { pendingSharedText.value = null },
                                // সেভ শেষ — যেখান থেকে Share এসেছিল (Facebook) সেখানেই ফেরত;
                                // অ্যাপ বন্ধ না করে task পেছনে পাঠানো হয়
                                onSaved = {
                                    pendingSharedText.value = null
                                    moveTaskToBack(true)
                                }
                            )
                        }

                        // নিচের "ইন্টারনেট সংযোগ নেই" বার সরানো হলো — ওপরের লাল পট্টিই যথেষ্ট
                        // (একই কথা দুবার দেখাত)। pending sync সংখ্যা Admin → Sync ট্যাবে দেখা যায়।

                        // ── স্ট্রিক ও অ্যাচিভমেন্ট ইনফো-কার্ড (সাবমিটের আগে দেখা যেত) —
                        // ইউজারের অনুরোধে সরিয়ে দেওয়া হলো ──
                    }
                }
                }
            }
        }
    }

    // ── App আগে থেকেই খোলা থাকা অবস্থায় notification tap হলে এখানে intent আসে।
    //    onCreate পুনরায় কল হয় না বলে আগে deep-link data হারিয়ে যেত এবং notification
    //    এ ক্লিক করলে app শুধু foreground এ চলে আসত, কোথাও নিয়ে যেত না। ──
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingDeepLink.value = intent.parseDeepLink()
        sharedTextFrom(intent)?.let {
            pendingSharedText.value = it
            videoLinkFrom(it)?.let(::markLinkHandled)
        }
        if (intent.action == "com.hanif.smartstudy.action.SAVE_FROM_CLIPBOARD") {
            forceClipboardCheck = true
            checkClipboardForVideoLink()
        }
    }

    override fun onResume() {
        super.onResume()
        sessionStartMs = System.currentTimeMillis()
        SmartStudyFirebaseService.updatePresence(this, true)
    }

    override fun onPause() {
        super.onPause()
        val sessionMin = ((System.currentTimeMillis() - sessionStartMs) / 60000).toInt()
        if (sessionMin > 0) {
            SmartStudyFirebaseService.recordAppSession(this, sessionMin)
            // ── PERF FIX: আগে এখানে runBlocking দিয়ে DataStore write শেষ হওয়া পর্যন্ত
            // মেইন থ্রেড আটকে থাকত — প্রতিবার app minimize/screen-off/অন্য অ্যাপে সুইচ
            // করার সময়ই এই freeze টা হতো (transition animation-ও আটকে যেত)। এখন
            // background coroutine এ fire-and-forget করা হচ্ছে, UI থ্রেড ব্লক হয় না।
            lifecycleScope.launch(Dispatchers.IO) {
                session.recordSessionMinutes(sessionMin)
            }
        }
        SmartStudyFirebaseService.updatePresence(this, false)
    }

    override fun onStop() {
        super.onStop()
        SmartStudyFirebaseService.updatePresence(this, false)
    }
}
