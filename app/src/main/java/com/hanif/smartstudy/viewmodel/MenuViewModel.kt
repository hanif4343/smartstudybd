package com.hanif.smartstudy.viewmodel

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.Observer
import androidx.lifecycle.viewModelScope
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.google.firebase.messaging.FirebaseMessaging
import com.hanif.smartstudy.BuildConfig
import com.hanif.smartstudy.data.local.ContentCache
import com.hanif.smartstudy.data.model.User
import com.hanif.smartstudy.data.remote.CdnImageUploadService
import com.hanif.smartstudy.receiver.ReminderReceiver
import com.hanif.smartstudy.service.SmartStudyFirebaseService
import com.hanif.smartstudy.ui.theme.AppTheme
import com.hanif.smartstudy.ui.theme.themeFromString
import com.hanif.smartstudy.util.SessionManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.async
import kotlinx.coroutines.ensureActive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

// ─────────────────────────────────────────────────────────────
//  MenuViewModel — all Menu tab state
// ─────────────────────────────────────────────────────────────

data class ActiveUser(
    val phone    : String = "",
    val name     : String = "",
    val lastSeen : Long   = 0L,
    val isOnline : Boolean = false,
    val fcmToken : String = ""
)

// ── DebugLogEntry ডাটা ক্লাস সরানো হলো — শুধু এখন-মোছা fetchDebugLogs()-এই
// ব্যবহার হতো, dead code chain-এর অংশ। ──

data class MenuUiState(
    val user            : User?              = null,
    val isAdmin         : Boolean            = false,
    val canSwitchClass  : Boolean            = false,
    val isDarkMode      : Boolean            = false,
    val appTheme        : AppTheme           = AppTheme.INDIGO,
    val isSoundOff      : Boolean            = false,
    val isOfflineMode   : Boolean            = false,
    // ── "📥 সব প্রশ্ন ডাউনলোড করুন" বাটন — অফলাইন মোড কার্ডের নিচে দেখানো হয় ──
    val isDownloadingAll     : Boolean       = false,
    val downloadAllDone      : Int           = 0,
    val downloadAllTotal     : Int           = 0,
    val downloadAllResultMsg : String?       = null,
    // ── Display Mode + Answer Feedback (Admin Settings) + সব ডাউনলোড ──
    val questionPresentationMode : String  = "scroll",    // "scroll" | "paginated"
    val answerFeedback           : String  = "immediate", // "immediate" | "on_submit"
    val allowMobileDataDownload  : Boolean = false,
    val lastDownloadAllAt        : Long    = 0L,
    // Settings → "Data Source" ড্রপডাউন — Firebase | Google Sheet
    val dataSourceMode  : com.hanif.smartstudy.data.model.DataSourceMode =
        com.hanif.smartstudy.data.model.DataSourceMode.FIREBASE,
    // ── Google Sheet সিলেক্ট করার পর সাথে সাথেই একটা test fetch চলে — এই
    // ৩টা field দিয়ে Settings স্ক্রিনে real-time প্রোগ্রেস (elapsed সেকেন্ড) ও
    // ফলাফল (সফল/ব্যর্থ + আসল কারণ) দেখানো হয় ──
    val isTestingDataSource      : Boolean = false,
    val dataSourceTestElapsedSec : Int     = 0,
    val dataSourceTestResultMsg  : String? = null,
    val isReminderOn    : Boolean            = false,
    val reminderHour    : Int                = 20,
    val reminderMinute  : Int                = 0,
    val isMorningOn     : Boolean            = false,
    val morningHour     : Int                = 7,
    val morningMinute   : Int                = 0,
    val isMorningRepeat : Boolean            = true,
    val isNightOn       : Boolean            = false,
    val nightHour       : Int                = 21,
    val nightMinute     : Int                = 0,
    val isNightRepeat   : Boolean            = true,
    val isMiddayOn      : Boolean            = false,
    val middayHour      : Int                = 14,
    val middayMinute    : Int                = 0,
    val isMiddayRepeat  : Boolean            = true,
    val isEveningOn     : Boolean            = false,
    val eveningHour     : Int                = 19,
    val eveningMinute   : Int                = 0,
    val isEveningRepeat : Boolean            = true,
    val correctCount    : Int                = 0,
    val wrongCount      : Int                = 0,
    val accuracyPct     : Int                = 0,
    val totalStudyMin   : Int                = 0,
    val totalAppMin     : Int                = 0,
    val xpHistory       : List<Pair<String,Int>> = emptyList(),
    val fcmToken        : String             = "",
    val isUploadingPhoto: Boolean            = false,
    val uploadProgress  : Boolean            = false,
    val photoUploadError: String?            = null,
    val isLoading       : Boolean            = false,
    val toast           : String?            = null,
    val successMsg      : String?            = null,
    val error           : String?            = null,
    // Stats
    val totalCorrect    : Int                = 0,
    val totalWrong      : Int                = 0,
    val subjectStats    : Map<String, Pair<Int,Int>> = emptyMap(),
    // Bookmarks
    val bookmarkedIds   : Set<String>        = emptySet(),
    // Weak topics (Profile/Stats only)
    val weakTopics      : List<com.hanif.smartstudy.data.model.WeakTopic> = emptyList(),
    // Study time breakdown
    val todayStudyMin   : Int                = 0,
    val weekStudyMin    : Int                = 0,
    // Active users (Admin)
    val activeUsers     : List<ActiveUser>   = emptyList(),
    val allUsers        : List<Map<String,String>> = emptyList(),
    val viewingAsUser   : User?              = null,
    // ── debugLogPhones/debugLogs/isLoadingLogs, reportedQuestions/isLoadingReports,
    // isBulkUpdating/bulkUpdateMsg — সরানো হলো (Phase 6 item 13-এ AdminPage.kt-এর
    // Logs/Reports/Bulk Tag ট্যাব সরানোর পর এই ফিল্ডগুলোর আর কোনো ব্যবহার ছিল না,
    // dead weight ছিল)। ──

    // ── Admin Power features ──────────────────────────────────
    val adminViewingTag   : String           = "",   // audience switch
    val isEditingQuestion : Boolean          = false,
    val editSuccessMsg    : String?          = null,
    // Delete Question (পুরো কার্ড — প্রশ্ন+অপশন+উত্তর+ব্যাখ্যা)
    val isDeletingQuestion: Boolean          = false,
    val deleteSuccessMsg  : String?          = null,
    // Subject/SubTopic Rename
    val isRenaming        : Boolean          = false,
    val renameMsg         : String?          = null,
    val isDeletingSubject : Boolean          = false,
    val deleteSubjectMsg  : String?          = null,
    // Admin "Move" (ফাইল ম্যানেজারের মতো — প্রশ্ন/টপিক অন্য Subject/Topic-এ move)
    val isMovingContent   : Boolean          = false,
    val moveContentMsg    : String?          = null,
    // Model Test bulk-generate (Admin)
    // Offline admin edits
    val pendingEdits      : List<com.hanif.smartstudy.data.local.PendingAction> = emptyList(),
    val isSyncingEdits    : Boolean          = false,
    val syncEditsMsg      : String?          = null,
    // ── Admin Sync প্রোগ্রেস (চলমান Sync Now): মোট/শেষ হওয়া সংখ্যা + এখন কোনটা চলছে + ইতিহাস ──
    val syncTotal         : Int              = 0,
    val syncDone          : Int              = 0,
    val syncCurrentId     : String?          = null,
    val syncCurrentLabel  : String           = "",
    val syncHistory       : List<com.hanif.smartstudy.data.local.SyncHistoryEntry> = emptyList(),
    // edit হলে increment হয় — MainScreen এ observe করে quiz/study/qbank refresh হয়
    val contentEditVersion: Int              = 0,

    // ── Written উত্তর AI-অটো-চেক (স্টাডি ⌨️ রিকল-টাইপিং মোড) — ৪টা প্রোভাইডারের API key ──
    val groqApiKey        : String           = "",
    val mistralApiKey     : String           = "",
    val cerebrasApiKey    : String           = "",
    val geminiApiKey      : String           = "",
    // ── প্রতিটা প্রোভাইডারের নির্বাচিত মডেল (SettingsScreen-এর AiModelDropdown) —
    // AiApiKeys.kt-এর DEFAULT_*_MODEL কনস্ট্যান্ট দিয়ে ডিফল্ট বসানো, যাতে পুরনো
    // ইউজার (যারা কখনো মডেল বাছেননি) স্বয়ংক্রিয়ভাবে বর্তমান কার্যকর ডিফল্ট মডেলই পান ──
    val groqModel         : String           = com.hanif.smartstudy.data.model.AiApiKeys.DEFAULT_GROQ_MODEL,
    val mistralModel      : String           = com.hanif.smartstudy.data.model.AiApiKeys.DEFAULT_MISTRAL_MODEL,
    val cerebrasModel     : String           = com.hanif.smartstudy.data.model.AiApiKeys.DEFAULT_CEREBRAS_MODEL,
    val geminiModel       : String           = com.hanif.smartstudy.data.model.AiApiKeys.DEFAULT_GEMINI_MODEL,
    val aiKeysSavedMsg    : String?          = null,

    // ── Typing Settings (SettingsScreen "⌨️ টাইপিং সেটিংস" কার্ড) ──
    val smartTypingEnabled : Boolean         = false,
    val typingTargetWpm    : Int             = 40,
    val typingSoundPreset  : String          = "off",   // "off" | "soft" | "mechanical"

    // ── লাইভ ফিচার হোল্ড/আনহোল্ড (SettingsScreen "🎮 লাইভ ফিচার") — Speed Plan Task 4 ──
    val challengesEnabled  : Boolean         = false,
    val buddyEnabled       : Boolean         = false,
    val typingRaceEnabled  : Boolean         = false,
    val typingLeaderboardEnabled : Boolean   = false,
)

class MenuViewModel(app: Application) : AndroidViewModel(app) {

    private val session = SessionManager(app)
    private val cache   = ContentCache(app)
    private val ctx     = app.applicationContext

    // ── Settings-এ "Data Source" ড্রপডাউন থেকে "Google Sheet" সিলেক্ট করা থাকলে
    // Content READ (Quiz/QBank/Study লোড) Firebase বাইপাস করে GasContentService দিয়ে যায়
    // (দেখো session.getDataSourceMode() ব্যবহার নিচে fetchAllContent-এ)। কিন্তু admin
    // WRITE (edit/delete/add/rename) এখন আর এই টগলের ওপর নির্ভর করে না — GAS_URL/GAS_SECRET
    // কনফিগার করা থাকলে Sheet-ই সবসময় প্রাইমারি/নির্ভরযোগ্য write টার্গেট, Firebase শুধু
    // best-effort মিরর (ব্যর্থ হলেও Sheet write আটকায় না)। কারণ: Firebase quota/permission
    // মাঝেমধ্যে ব্যর্থ হয়, কিন্তু admin তখনও Sheet-এ কাজ চালিয়ে যেতে চায় — Data Source মোড
    // শুধু "কোথা থেকে পড়বে" ঠিক করে, "কোথায় লিখবে" না। ──

    /** Firebase অ্যাকশন-টাকে try/catch এ মুড়ে দেয় — exception হলেও ApiResult.Error রিটার্ন করে, throw করে না */
    // ── Phase 6 পূর্ণ কাটওভার (single-user account) — আগে এখানে Firebase RTDB-তেও
    // "best-effort mirror" হিসেবে একসাথে লেখা হতো (dual-write), Sheet primary + Firebase
    // backup। যেহেতু RTDB-র Quiz/QBank/Study node ডিলিটের পরিকল্পনা করা হচ্ছে, এখন থেকে
    // এই তিনটে ফাংশন শুধুই Google Sheet/GAS-এ লেখে — fbBestEffort/Firebase mirror সরানো
    // হয়েছে। GAS কনফিগার করা না থাকলে এখন সরাসরি error রিটার্ন করে (Firebase fallback নেই)।

    private suspend fun adminUpdateField(
        sheet: String, rowKey: String, fields: Map<String, String>
    ): com.hanif.smartstudy.data.remote.ApiResult<Unit> {
        if (!com.hanif.smartstudy.data.remote.GasContentService.isConfigured()) {
            return com.hanif.smartstudy.data.remote.ApiResult.Error("Google Sheet কনফিগার করা নেই")
        }
        return when (val sheetResult = com.hanif.smartstudy.data.remote.GasContentService.updateFields(sheet, rowKey, fields)) {
            is com.hanif.smartstudy.data.remote.ApiResult.Success -> com.hanif.smartstudy.data.remote.ApiResult.Success(Unit)
            is com.hanif.smartstudy.data.remote.ApiResult.Error -> com.hanif.smartstudy.data.remote.ApiResult.Error("Sheet: ${sheetResult.message}")
        }
    }

    private suspend fun adminDeleteRow(sheet: String, rowKey: String): com.hanif.smartstudy.data.remote.ApiResult<Unit> {
        if (!com.hanif.smartstudy.data.remote.GasContentService.isConfigured()) {
            return com.hanif.smartstudy.data.remote.ApiResult.Error("Google Sheet কনফিগার করা নেই")
        }
        return when (val sheetResult = com.hanif.smartstudy.data.remote.GasContentService.deleteQuestion(sheet, rowKey)) {
            is com.hanif.smartstudy.data.remote.ApiResult.Success -> com.hanif.smartstudy.data.remote.ApiResult.Success(Unit)
            is com.hanif.smartstudy.data.remote.ApiResult.Error -> com.hanif.smartstudy.data.remote.ApiResult.Error("Sheet: ${sheetResult.message}")
        }
    }

    private suspend fun adminAddRow(sheet: String, fields: Map<String, String>): com.hanif.smartstudy.data.remote.ApiResult<String> {
        if (!com.hanif.smartstudy.data.remote.GasContentService.isConfigured()) {
            return com.hanif.smartstudy.data.remote.ApiResult.Error("Google Sheet কনফিগার করা নেই")
        }
        return when (val sheetResult = com.hanif.smartstudy.data.remote.GasContentService.addQuestion(sheet, fields)) {
            is com.hanif.smartstudy.data.remote.ApiResult.Success -> sheetResult
            is com.hanif.smartstudy.data.remote.ApiResult.Error -> com.hanif.smartstudy.data.remote.ApiResult.Error("Sheet: ${sheetResult.message}")
        }
    }

    // ── Firebase REST helpers ─────────────────────────────────
    private val http    = OkHttpClient()
    private val JSON_MT = "application/json; charset=utf-8".toMediaType()
    private val fbUrl   get() = BuildConfig.FIREBASE_URL.trimEnd('/')
    private suspend fun fbAuth(): String = com.hanif.smartstudy.data.remote.FirebaseTokenProvider.getToken()

    private suspend fun fbPatch(path: String, data: Map<String, Any?>) = withContext(Dispatchers.IO) {
        val body = JSONObject(data.mapValues { it.value ?: JSONObject.NULL }).toString()
            .toRequestBody(JSON_MT)
        val req = Request.Builder()
            .url("$fbUrl/$path.json?auth=${fbAuth()}")
            .patch(body).build()
        http.newCall(req).execute().use { r ->
            if (!r.isSuccessful) throw Exception("fbPatch $path failed: ${r.code}")
        }
    }

    private suspend fun fbSet(path: String, data: Map<String, Any?>) = withContext(Dispatchers.IO) {
        val body = JSONObject(data.mapValues { it.value ?: JSONObject.NULL }).toString()
            .toRequestBody(JSON_MT)
        val req = Request.Builder()
            .url("$fbUrl/$path.json?auth=${fbAuth()}")
            .put(body).build()
        http.newCall(req).execute().use { r ->
            if (!r.isSuccessful) throw Exception("fbSet $path failed: ${r.code}")
        }
    }

    private suspend fun fbPost(path: String, data: Map<String, Any?>) = withContext(Dispatchers.IO) {
        val body = JSONObject(data.mapValues { it.value ?: JSONObject.NULL }).toString()
            .toRequestBody(JSON_MT)
        val req = Request.Builder()
            .url("$fbUrl/$path.json?auth=${fbAuth()}")
            .post(body).build()
        http.newCall(req).execute().use { r ->
            if (!r.isSuccessful) throw Exception("fbPost $path failed: ${r.code}")
        }
    }

    private suspend fun fbGet(path: String): JSONObject? = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url("$fbUrl/$path.json?auth=${fbAuth()}")
            .get().build()
        http.newCall(req).execute().use { r ->
            val txt = r.body?.string() ?: return@withContext null
            if (txt == "null") return@withContext null
            JSONObject(txt)
        }
    }

    private val _state = MutableStateFlow(MenuUiState())
    val state: StateFlow<MenuUiState> = _state.asStateFlow()

    init {
        loadAll()
        // ── আগে isAdmin শুধু loadAll()-এ (app চালু হওয়ার সময় একবারই) সেট হতো।
        // App বন্ধ না করে logout করে অন্য account দিয়ে login করলে এই
        // MenuViewModel instance-টা recreate হতো না (Activity-scoped), ফলে
        // পুরনো session-এর isAdmin=true state থেকেই যেত — নতুন (non-admin)
        // account-ও ভুলভাবে Admin Menu দেখতো। এখন session-এর user বদলালেই
        // (logout-এ null, login-এ নতুন user) সাথে সাথে isAdmin recompute হয়। ──
        viewModelScope.launch {
            session.currentUserFlow().collect { u ->
                _state.update { it.copy(user = u, isAdmin = u?.isAdmin() ?: false, canSwitchClass = u?.canSwitchClass() ?: false) }
            }
        }
    }

    fun loadAll() {
        viewModelScope.launch {
            val localUser  = session.getCurrentUser()
            val isDark     = session.isDarkMode()
            val theme      = themeFromString(session.getThemeColor())
            val soundOff   = session.isSoundOff()
            val offlineOn  = session.isOfflineMode()
            val dataSrcMode = session.getDataSourceMode()
            val remOn      = session.isReminderOn()
            val remH       = session.getReminderHour()
            val remM       = session.getReminderMinute()
            val morningOn  = session.isMorningReminderOn()
            val morningH   = session.getMorningHour()
            val morningM   = session.getMorningMinute()
            val morningRep = session.isMorningRepeatDaily()
            val nightOn    = session.isNightReminderOn()
            val nightH     = session.getNightHour()
            val nightM     = session.getNightMinute()
            val nightRep   = session.isNightRepeatDaily()
            val middayOn   = session.isMiddayReminderOn()
            val middayH    = session.getMiddayHour()
            val middayM    = session.getMiddayMinute()
            val middayRep  = session.isMiddayRepeatDaily()
            val eveningOn  = session.isEveningReminderOn()
            val eveningH   = session.getEveningHour()
            val eveningM   = session.getEveningMinute()
            val eveningRep = session.isEveningRepeatDaily()
            val correct    = cache.getCorrectCount()
            val wrong      = cache.getWrongCount()
            val total      = correct + wrong
            val acc        = if (total > 0) (correct * 100) / total else 0
            val stats      = cache.getStudyStats()
            val xpHist     = session.getXpHistory()
            val totalApp   = session.getTotalAppMinutes()
            val fcm        = localUser?.fcmToken ?: ""

            val prefs = ctx.getSharedPreferences("quiz_prefs", android.content.Context.MODE_PRIVATE)
            val bookmarks = prefs.getStringSet("bookmarks", emptySet()) ?: emptySet()
            val adminTag  = if (localUser?.canSwitchClass() == true) session.getAdminAudienceTag() else ""

            // ── Typing Settings — SessionManager-এর DataStore থেকে পড়া হয় (আগে এখানে
            // "quiz_prefs" SharedPreferences থেকে পড়া হতো, কিন্তু TypingPracticeScreen.kt
            // আসলে session.getSmartTypingEnabled() (DataStore) থেকে ফ্ল্যাগ পড়ে — দুই
            // জায়গায় দুই storage থাকায় Settings-এ টগল অন করলেও TypingPracticeScreen
            // কখনো সেটা দেখতেই পেত না। এখন দুই পাশই একই source ব্যবহার করছে ──
            val smartTypingOn   = session.getSmartTypingEnabled()
            val typingTargetWpm = session.getTypingTargetWpm()
            val typingSoundPr   = session.getTypingSoundPreset()

            // ── Speed Plan Task 4: লাইভ ফিচার টগল ──
            val challengesOn  = session.getChallengesEnabled()
            val buddyOn       = session.getBuddyEnabled()
            val typingRaceOn  = session.getTypingRaceEnabled()
            val typingLeaderboardOn = session.getTypingLeaderboardEnabled()

            // ── Display Mode + Answer Feedback + সব ডাউনলোড ──
            val presMode  = session.getQuestionPresentationMode()
            val feedback  = session.getAnswerFeedback()
            val mobileDl  = session.isMobileDataDownloadAllowed()
            val lastDlAt  = session.getLastDownloadAllAt()

            val aiKeys = session.getAiApiKeys()

            val weakTopics = prefs.all.entries
                .filter { it.key.startsWith("weak_") && (it.value as? Int ?: 0) >= 2 }
                .map { com.hanif.smartstudy.data.model.WeakTopic(
                    subTopic   = it.key.removePrefix("weak_"),
                    subject    = "",
                    wrongCount = it.value as Int
                )}
                .sortedByDescending { it.wrongCount }

            // প্রথমে local user দিয়ে UI দেখাও (fast)
            _state.update {
                it.copy(
                    user           = localUser,
                    isAdmin        = localUser?.isAdmin() ?: false,
                    canSwitchClass = localUser?.canSwitchClass() ?: false,
                    isDarkMode     = isDark,
                    appTheme       = theme,
                    isSoundOff     = soundOff,
                    isOfflineMode  = offlineOn,
                    dataSourceMode = dataSrcMode,
                    isReminderOn   = remOn,
                    reminderHour   = remH,
                    reminderMinute = remM,
                    isMorningOn    = morningOn,
                    morningHour    = morningH,
                    morningMinute  = morningM,
                    isMorningRepeat = morningRep,
                    isNightOn      = nightOn,
                    nightHour      = nightH,
                    nightMinute    = nightM,
                    isNightRepeat  = nightRep,
                    isMiddayOn     = middayOn,
                    middayHour     = middayH,
                    middayMinute   = middayM,
                    isMiddayRepeat = middayRep,
                    isEveningOn    = eveningOn,
                    eveningHour    = eveningH,
                    eveningMinute  = eveningM,
                    isEveningRepeat = eveningRep,
                    correctCount   = correct,
                    wrongCount     = wrong,
                    totalCorrect   = correct,
                    totalWrong     = wrong,
                    accuracyPct    = acc,
                    todayStudyMin  = stats.first,
                    weekStudyMin   = stats.second,
                    totalStudyMin  = stats.third,
                    totalAppMin    = totalApp,
                    xpHistory      = xpHist,
                    fcmToken       = fcm,
                    bookmarkedIds  = bookmarks,
                    weakTopics     = weakTopics,
                    adminViewingTag = adminTag,
                    groqApiKey     = aiKeys.groq,
                    mistralApiKey  = aiKeys.mistral,
                    cerebrasApiKey = aiKeys.cerebras,
                    geminiApiKey   = aiKeys.gemini,
                    groqModel      = aiKeys.groqModel,
                    mistralModel   = aiKeys.mistralModel,
                    cerebrasModel  = aiKeys.cerebrasModel,
                    geminiModel    = aiKeys.geminiModel,
                    smartTypingEnabled = smartTypingOn,
                    typingTargetWpm    = typingTargetWpm,
                    typingSoundPreset  = typingSoundPr,
                    challengesEnabled  = challengesOn,
                    buddyEnabled       = buddyOn,
                    typingRaceEnabled  = typingRaceOn,
                    typingLeaderboardEnabled = typingLeaderboardOn,
                    questionPresentationMode = presMode,
                    answerFeedback           = feedback,
                    allowMobileDataDownload  = mobileDl,
                    lastDownloadAllAt        = lastDlAt
                )
            }

            // অফলাইন মোড অন থাকলে এখান থেকে আর কোনো Firebase কল হবে না —
            // localUser দিয়েই UI চলবে, উপরের state.update এতেই যথেষ্ট।
            if (offlineOn) return@launch

            // Firebase থেকে fresh user fetch করো (reducedUi সহ সব latest data)
            if (!localUser?.phone.isNullOrEmpty()) {
                try {
                    val freshUser = com.hanif.smartstudy.data.remote.UserSyncService
                        .fetchUser(localUser!!.phone!!)
                        ?.copy(phone = localUser.phone, fcmToken = localUser.fcmToken)
                    if (freshUser != null) {
                        session.saveUser(freshUser)
                        _state.update { it.copy(
                            user    = freshUser,
                            isAdmin = freshUser.isAdmin(),
                            canSwitchClass = freshUser.canSwitchClass()
                        )}
                        Log.d("Menu", "Fresh user loaded: reducedUi=${freshUser.reducedUi}")
                    }
                } catch (e: Exception) {
                    Log.e("Menu", "Firebase refresh failed: ${e.message}")
                }
            }

            // FCM token fresh fetch
            FirebaseMessaging.getInstance().token.addOnSuccessListener { token ->
                _state.update { it.copy(fcmToken = token) }
                SmartStudyFirebaseService.saveFcmTokenToFirebase(ctx, token)
            }
        }
    }

    // ── Profile photo upload ──────────────────────────────────
    // ── Image/CDN Hosting Phase: এখন Uri না, ইতিমধ্যে-ক্রপ-করা Bitmap নেয়
    // (দেখো ImageCropScreen.kt) — resize+compress+upload সব CdnImageUploadService-এ,
    // ImgBB সম্পূর্ণ বাদ ──
    fun uploadProfilePhoto(cropped: android.graphics.Bitmap) {
        viewModelScope.launch {
            _state.update { it.copy(isUploadingPhoto = true, photoUploadError = null) }
            val phone = _state.value.user?.phone ?: "user"
            when (val result = com.hanif.smartstudy.data.remote.CdnImageUploadService.uploadBitmap(cropped, "users", phone)) {
                is com.hanif.smartstudy.data.remote.ApiResult.Success -> {
                    val user = _state.value.user ?: return@launch
                    val updated = user.copy(picture = result.data)
                    session.saveUser(updated)
                    // Save to Firebase RTDB
                    saveUserToFirebase(updated)
                    _state.update { it.copy(user = updated, isUploadingPhoto = false, toast = "✅ প্রোফাইল ছবি আপডেট হয়েছে") }
                }
                is com.hanif.smartstudy.data.remote.ApiResult.Error -> {
                    _state.update { it.copy(isUploadingPhoto = false, photoUploadError = result.message) }
                }
            }
        }
    }

    // ── Update name ───────────────────────────────────────────

    fun updateName(name: String) {
        viewModelScope.launch {
            val user = _state.value.user ?: return@launch
            val updated = user.copy(name = name)
            session.saveUser(updated)
            saveUserToFirebase(updated)
            _state.update { it.copy(user = updated, toast = "✅ নাম আপডেট হয়েছে") }
        }
    }

    // ── Update profile (name + userType + classLevel) ─────────
    fun updateProfile(name: String, userType: String, classLevel: String) {
        viewModelScope.launch {
            val user = _state.value.user ?: return@launch
            val updated = user.copy(
                name       = name.trim().ifBlank { user.name },
                userType   = userType.trim().ifBlank { user.userType },
                classLevel = classLevel.trim()
            )
            session.saveUser(updated)
            saveProfileToFirebase(updated)
            _state.update { it.copy(user = updated, successMsg = "প্রোফাইল আপডেট হয়েছে") }
        }
    }

    // ── নিজের শ্রেণি বদলানো (2026-12-22): student-এর class বছরে বছরে
    // বদলায়, তাই profile থেকে নিজেই বদলাতে পারবে। Admin switch থেকে
    // আলাদা — এটা profile-এর আসল classLevel বদলায়, session + Firebase-এ
    // save হয়, app বন্ধ করে খুললেও থাকে। tag ফাঁকা = Job Seeker।
    // ভুল করে বদলে গেলে একই জায়গা থেকে আগের class আবার বেছে নিলেই ফেরত।
    fun changeOwnClass(tag: String) {
        viewModelScope.launch {
            val user = _state.value.user ?: return@launch
            val updated = if (tag.isBlank())
                user.copy(userType = "Job", classLevel = "")
            else
                user.copy(userType = "Student", classLevel = tag)
            session.saveUser(updated)
            saveProfileToFirebase(updated)
            // Admin viewing tag থাকলে নিজের নতুন class দেখা যাবে না —
            // নিজের class-এ ফিরিয়ে দিই (admin switch পরে আবার ব্যবহার করা যাবে)
            if (_state.value.canSwitchClass) session.setAdminAudienceTag("")
            val label = if (tag.isBlank()) "Job" else tag
            _state.update { it.copy(user = updated, adminViewingTag = "",
                toast = "✅ আপনার শ্রেণি এখন $label") }
        }
    }

    // ── Dark mode ─────────────────────────────────────────────

    fun setDarkMode(on: Boolean) {
        viewModelScope.launch {
            session.setDarkMode(on)
            _state.update { it.copy(isDarkMode = on) }
        }
    }

    // ── Theme color ───────────────────────────────────────────

    fun setTheme(theme: AppTheme) {
        viewModelScope.launch {
            session.setThemeColor(theme.name.lowercase())
            _state.update { it.copy(appTheme = theme) }
        }
    }

    // ── Sound ─────────────────────────────────────────────────

    fun setSoundOff(off: Boolean) {
        viewModelScope.launch {
            session.setSoundOff(off)
            _state.update { it.copy(isSoundOff = off) }
        }
    }

    // ── Typing Settings (SettingsScreen "⌨️ টাইপিং সেটিংস") ────
    // FIX: আগে এখানে "quiz_prefs" SharedPreferences-এ লেখা হতো, কিন্তু
    // TypingPracticeScreen.kt আসলে session.getSmartTypingEnabled() (SessionManager-এর
    // DataStore) থেকে ফ্ল্যাগ পড়ে — ফলে Settings-এ টগল অন করলে state.smartTypingEnabled
    // সাথে সাথে বদলালেও (এবং সেটিংস স্ক্রিনে "চালু আছে" দেখালেও), TypingPracticeScreen
    // কখনো নতুন ফিচারগুলো (heatmap, Roadmap, Govt Mock, BCC, ইত্যাদি) দেখাতোই না, কারণ
    // সে যেই DataStore key পড়ছে সেটাতে কিছুই লেখা হচ্ছিল না। এখন session (DataStore)-এই
    // লেখা হচ্ছে, যাতে দুই পাশ একই সোর্স শেয়ার করে।
    fun setSmartTypingEnabled(on: Boolean) {
        viewModelScope.launch {
            session.setSmartTypingEnabled(on)
            _state.update { it.copy(smartTypingEnabled = on) }
        }
    }

    // ── লাইভ ফিচার হোল্ড/আনহোল্ড (Speed Plan Task 4) — off করলে সংশ্লিষ্ট নেভিগেশন
    // entry point (bottom-tab/MenuRow/বাটন) লুকানো থাকে, ফলে সেই স্ক্রিনের
    // ViewModel/Firebase listener কখনো তৈরিই হয় না (Compose viewModel() lazy) ──
    fun setChallengesEnabled(on: Boolean) {
        viewModelScope.launch {
            session.setChallengesEnabled(on)
            _state.update { it.copy(challengesEnabled = on) }
        }
    }

    fun setBuddyEnabled(on: Boolean) {
        viewModelScope.launch {
            session.setBuddyEnabled(on)
            _state.update { it.copy(buddyEnabled = on) }
        }
    }

    fun setTypingRaceEnabled(on: Boolean) {
        viewModelScope.launch {
            session.setTypingRaceEnabled(on)
            _state.update { it.copy(typingRaceEnabled = on) }
        }
    }

    fun setTypingLeaderboardEnabled(on: Boolean) {
        viewModelScope.launch {
            session.setTypingLeaderboardEnabled(on)
            _state.update { it.copy(typingLeaderboardEnabled = on) }
        }
    }

    fun setTypingTargetWpm(wpm: Int) {
        viewModelScope.launch {
            session.setTypingTargetWpm(wpm)
            _state.update { it.copy(typingTargetWpm = wpm.coerceIn(5, 200)) }
        }
    }

    fun setTypingSoundPreset(preset: String) {
        viewModelScope.launch {
            session.setTypingSoundPreset(preset)
            _state.update { it.copy(typingSoundPreset = preset) }
        }
    }

    // ── Offline mode (Firebase disconnect বাটন) ───────────────
    // অন করলে: কোনো নতুন Firebase read/write হবে না, সব লোকাল Room/DataStore
    // cache থেকে সার্ভ হবে, pending changes queue-তেই জমা থাকবে।
    // বন্ধ করলে: পরের সুবিধাজনক মুহূর্তে (app খোলা/reopen বা periodic sync-এ)
    // সব pending change আবার Firebase-এ sync হয়ে যাবে — কিছু হারাবে না।
    fun setOfflineMode(on: Boolean) {
        viewModelScope.launch {
            session.setOfflineMode(on)
            _state.update { it.copy(isOfflineMode = on, toast = if (on)
                "📴 অফলাইন মোড চালু — Firebase-এ কোনো ডাটা যাবে না, সব লোকালি সেভ হবে"
            else
                "☁️ অফলাইন মোড বন্ধ — Firebase সিঙ্ক আবার চালু হচ্ছে") }
            if (!on) {
                // অফলাইন মোড বন্ধ হওয়া মাত্র pending queue sync চালু করে দাও
                com.hanif.smartstudy.worker.SyncWorker.scheduleOneTime(getApplication())
            }
        }
    }

    // ── "📥 সব প্রশ্ন ডাউনলোড করুন" (অফলাইন মোড কার্ডের নিচে) ──
    // সব subject/topic-এর প্রশ্ন এখনই Room-এ নামিয়ে রাখে, যাতে পরে নেট না থাকলেও পুরো
    // অ্যাপ ব্যবহার করা যায়। দ্বিতীয়বার চাপলে শুধু নতুন/পরিবর্তিত topic-ই আসবে
    // (ContentRepository.downloadAllContent()-এর hash-check এর কারণে) — তাই নিশ্চিন্তে
    // মাঝে মাঝে চাপা যায়, প্রতিবার সব আবার নামবে না।
    // ── WorkManager-এ চলে (আগে viewModelScope-এ চলত — অ্যাপ বন্ধ হলেই মারা যেত)।
    // প্রগ্রেস WorkInfo থেকে আসে; "বিরতি দিন" চাপলে cancel হয়, আবার চাপলে hash-check
    // দিয়ে যেখানে থেমেছিল সেখান থেকেই চলবে (রিজিউম)। ──
    private var downloadWorkObserver: Observer<List<WorkInfo>>? = null
    private var downloadWorkLiveData: androidx.lifecycle.LiveData<List<WorkInfo>>? = null

    override fun onCleared() {
        downloadWorkObserver?.let { obs -> downloadWorkLiveData?.removeObserver(obs) }
        downloadWorkObserver = null
        downloadWorkLiveData = null
        super.onCleared()
    }

    fun startDownloadAllContent() {
        if (_state.value.isDownloadingAll) return
        val app = getApplication<Application>()
        _state.update { it.copy(isDownloadingAll = true, downloadAllDone = 0, downloadAllTotal = 0, downloadAllResultMsg = null) }
        com.hanif.smartstudy.worker.ContentDownloadWorker.enqueueFull(app, _state.value.allowMobileDataDownload)
        observeDownloadWork()
    }

    /** "বিরতি দিন" — চলমান ফুল-ডাউনলোড থামাও (আবার চাপলে বাকিটুকুই নামবে)। */
    fun cancelDownloadAllContent() {
        com.hanif.smartstudy.worker.ContentDownloadWorker.cancelFull(getApplication())
        _state.update {
            it.copy(
                isDownloadingAll = false,
                downloadAllResultMsg = "⏸️ ডাউনলোড থামানো হয়েছে — আবার চাপলে যেখানে থেমেছিল সেখান থেকেই চলবে"
            )
        }
    }

    private fun observeDownloadWork() {
        val app = getApplication<Application>()
        val live = WorkManager.getInstance(app)
            .getWorkInfosForUniqueWorkLiveData(com.hanif.smartstudy.worker.ContentDownloadWorker.WORK_FULL)
        downloadWorkObserver?.let { live.removeObserver(it) }
        val obs = Observer<List<WorkInfo>> { infos ->
            val info = infos.firstOrNull() ?: return@Observer
            val done = info.progress.getInt(com.hanif.smartstudy.worker.ContentDownloadWorker.KEY_DONE, 0)
            val total = info.progress.getInt(com.hanif.smartstudy.worker.ContentDownloadWorker.KEY_TOTAL, 0)
            when (info.state) {
                WorkInfo.State.RUNNING -> _state.update {
                    it.copy(isDownloadingAll = true, downloadAllDone = done, downloadAllTotal = total)
                }
                WorkInfo.State.SUCCEEDED -> {
                    val downloaded = info.outputData.getInt(com.hanif.smartstudy.worker.ContentDownloadWorker.KEY_DOWNLOADED, 0)
                    val failed = info.outputData.getInt(com.hanif.smartstudy.worker.ContentDownloadWorker.KEY_FAILED, 0)
                    val tot = info.outputData.getInt(com.hanif.smartstudy.worker.ContentDownloadWorker.KEY_TOTAL, 0)
                    val now = System.currentTimeMillis()
                    viewModelScope.launch { session.setLastDownloadAllAt(now) }
                    _state.update {
                        it.copy(
                            isDownloadingAll = false,
                            downloadAllDone = downloaded, downloadAllTotal = tot,
                            lastDownloadAllAt = now,
                            downloadAllResultMsg = if (failed == 0)
                                "✅ $tot টা টপিক ডাউনলোড সম্পূর্ণ — এখন অফলাইনেও সবকিছু পড়া যাবে"
                            else
                                "⚠️ ${tot - failed}/$tot টপিক ডাউনলোড হয়েছে, $failed টা ব্যর্থ — আবার চেষ্টা করলে শুধু বাকিগুলোই আসবে"
                        )
                    }
                }
                WorkInfo.State.FAILED, WorkInfo.State.CANCELLED -> {
                    if (_state.value.isDownloadingAll) {
                        _state.update {
                            it.copy(
                                isDownloadingAll = false,
                                downloadAllResultMsg = "⏸️ ডাউনলোড থামানো হয়েছে — আবার চাপলে যেখানে থেমেছিল সেখান থেকেই চলবে"
                            )
                        }
                    }
                }
                else -> Unit
            }
        }
        downloadWorkObserver = obs
        downloadWorkLiveData = live
        live.observeForever(obs)
    }

    // ── Display Mode + Answer Feedback (Admin Settings) ──

    fun setQuestionPresentationMode(mode: String) {
        viewModelScope.launch {
            session.setQuestionPresentationMode(mode)
            _state.update { it.copy(questionPresentationMode = mode) }
        }
    }

    fun setAnswerFeedback(feedback: String) {
        viewModelScope.launch {
            session.setAnswerFeedback(feedback)
            _state.update { it.copy(answerFeedback = feedback) }
        }
    }

    fun setAllowMobileDataDownload(on: Boolean) {
        viewModelScope.launch {
            session.setMobileDataDownloadAllowed(on)
            _state.update { it.copy(allowMobileDataDownload = on) }
        }
    }

    // ── Data Source (Firebase / Google Sheet) — Settings-এ ড্রপডাউন থেকে বদলায় ──
    // বদলানোর সাথে সাথে content cache (Room + DataStore + in-memory) clear করে দেওয়া
    // হয় — যাতে পুরনো ব্যাকএন্ডের ডেটা নতুন মোডের সাথে গুলিয়ে না যায় (getContent() পরের
    // বার কল হলে নতুন মোড অনুযায়ী fresh fetch শুরু হবে, দেখো ContentFetchService.kt)।
    fun setDataSourceMode(mode: com.hanif.smartstudy.data.model.DataSourceMode) {
        viewModelScope.launch {
            if (mode == com.hanif.smartstudy.data.model.DataSourceMode.GOOGLE_SHEET &&
                !com.hanif.smartstudy.data.remote.GasContentService.isConfigured()
            ) {
                _state.update { it.copy(
                    toast = "❌ GAS_URL/GAS_SECRET বিল্ডে সেট করা নেই — Google Sheet মোড চালু করা যাবে না"
                )}
                return@launch
            }
            session.setDataSourceMode(mode)
            cache.clearCache()
            com.hanif.smartstudy.data.repository.ContentRepository.clearMemCache()
            // ── Typing প্র্যাকটিসের প্যাসেজ পুলও এই সোর্স বদলের আওতায় — নাহলে RAM cache
            // পুরনো সোর্সের ডেটা ধরে রাখবে, পরের getPassages() নতুন মোডে fetch করবে না ──
            com.hanif.smartstudy.util.TypingPassageProvider.forceRefreshNextTime()
            _state.update { it.copy(
                dataSourceMode = mode,
                dataSourceTestResultMsg = null,
                toast = if (mode == com.hanif.smartstudy.data.model.DataSourceMode.GOOGLE_SHEET)
                    "📊 Data Source: Google Sheet — এখন থেকে সব প্রশ্ন/সাবজেক্ট Sheet থেকে আসবে (প্রথমবার একটু সময় লাগতে পারে)"
                else
                    "🔥 Data Source: Firebase — আগের মতোই দ্রুত sync",
                contentEditVersion = it.contentEditVersion + 1
            )}

            // ── Google Sheet সিলেক্ট করার সাথে সাথেই একটা রিয়েল test fetch চালাই —
            // "সিলেক্ট করলাম কিন্তু ডেটা আসছে না" এই অবস্থায় ইউজারকে অন্ধকারে
            // রাখার বদলে সাথে সাথেই real progress (elapsed সেকেন্ড, ticking) ও
            // ফলাফল (কতগুলো প্রশ্ন এলো, বা আসল error কারণ) দেখানো হয়। ──
            if (mode == com.hanif.smartstudy.data.model.DataSourceMode.GOOGLE_SHEET) {
                _state.update { it.copy(isTestingDataSource = true, dataSourceTestElapsedSec = 0) }
                val tickerJob = launch {
                    while (true) {
                        kotlinx.coroutines.delay(1000)
                        _state.update { it.copy(dataSourceTestElapsedSec = it.dataSourceTestElapsedSec + 1) }
                    }
                }
                val result = com.hanif.smartstudy.data.remote.GasContentService.fetchAllContent()
                tickerJob.cancel()
                when (result) {
                    is com.hanif.smartstudy.data.remote.ContentResult.Success -> {
                        val d = result.data
                        // test fetch-এই যে ডেটা পেলাম সেটা সরাসরি cache-এ বসিয়ে দিলাম —
                        // ইউজারকে আলাদা করে Home/Quiz reload করে আবার অপেক্ষা করতে হবে না
                        cache.saveContent(d)
                        cache.markFullSyncDone(d.fetchedAt)
                        com.hanif.smartstudy.data.repository.ContentRepository.clearMemCache()
                        _state.update { it.copy(
                            isTestingDataSource = false,
                            dataSourceTestResultMsg = "✅ সফল — Quiz ${d.quiz.size}টি, QBank ${d.qbank.size}টি, Study ${d.study.size}টি প্রশ্ন এসেছে",
                            contentEditVersion = it.contentEditVersion + 1
                        )}
                    }
                    is com.hanif.smartstudy.data.remote.ContentResult.Error -> {
                        _state.update { it.copy(
                            isTestingDataSource = false,
                            dataSourceTestResultMsg = "❌ ব্যর্থ — ${result.message}"
                        )}
                    }
                }
            }
        }
    }

    fun clearDataSourceTestResult() { _state.update { it.copy(dataSourceTestResultMsg = null) } }

    // ── Written উত্তর AI-অটো-চেক: ৪টা প্রোভাইডারের API key + মডেল সেভ ──
    // একবার সেভ করলে DataStore-এ থেকে যায়, পরের বার আবার বসাতে হয় না।
    // চেষ্টার ক্রম Study/QBank উভয় জায়গাতেই: Groq → Mistral → Cerebras → Gemini।
    fun saveAiApiKeys(
        groq: String, mistral: String, cerebras: String, gemini: String,
        groqModel: String, mistralModel: String, cerebrasModel: String, geminiModel: String
    ) {
        viewModelScope.launch {
            val keys = com.hanif.smartstudy.data.model.AiApiKeys(
                groq     = groq.trim(),
                mistral  = mistral.trim(),
                cerebras = cerebras.trim(),
                gemini   = gemini.trim(),
                groqModel     = groqModel.trim().ifBlank { com.hanif.smartstudy.data.model.AiApiKeys.DEFAULT_GROQ_MODEL },
                mistralModel  = mistralModel.trim().ifBlank { com.hanif.smartstudy.data.model.AiApiKeys.DEFAULT_MISTRAL_MODEL },
                cerebrasModel = cerebrasModel.trim().ifBlank { com.hanif.smartstudy.data.model.AiApiKeys.DEFAULT_CEREBRAS_MODEL },
                geminiModel   = geminiModel.trim().ifBlank { com.hanif.smartstudy.data.model.AiApiKeys.DEFAULT_GEMINI_MODEL }
            )
            session.setAiApiKeys(keys)
            _state.update {
                it.copy(
                    groqApiKey     = keys.groq,
                    mistralApiKey  = keys.mistral,
                    cerebrasApiKey = keys.cerebras,
                    geminiApiKey   = keys.gemini,
                    groqModel      = keys.groqModel,
                    mistralModel   = keys.mistralModel,
                    cerebrasModel  = keys.cerebrasModel,
                    geminiModel    = keys.geminiModel,
                    aiKeysSavedMsg = "✅ API key সংরক্ষণ করা হয়েছে"
                )
            }
        }
    }

    /** SettingsScreen-এর "🔍 টেস্ট করুন" বাটন — key+model দিয়ে সরাসরি একটা ছোট রিকোয়েস্ট পাঠিয়ে যাচাই করে। */
    suspend fun testAiModel(provider: String, apiKey: String, model: String):
        com.hanif.smartstudy.data.remote.WrittenAnswerAiService.ModelTestResult =
        com.hanif.smartstudy.data.remote.WrittenAnswerAiService.testProviderModel(provider, apiKey, model)

    fun clearAiKeysSavedMsg() {
        _state.update { it.copy(aiKeysSavedMsg = null) }
    }

    // ── Reminder ─────────────────────────────────────────────

    fun setReminder(on: Boolean, hour: Int = _state.value.reminderHour, minute: Int = _state.value.reminderMinute) {
        viewModelScope.launch {
            session.setReminder(on, hour, minute)
            _state.update { it.copy(isReminderOn = on, reminderHour = hour, reminderMinute = minute) }
            if (on) ReminderReceiver.scheduleMorning(ctx, hour, minute)
            else    ReminderReceiver.cancelMorning(ctx)
        }
    }

    /** Android 12+ এ exact alarm permission আছে কিনা — UI থেকে save করার আগে চেক করার জন্য */
    fun hasExactAlarmPermission(): Boolean = ReminderReceiver.canScheduleExactAlarms(ctx)

    fun setMorningReminder(on: Boolean, hour: Int = _state.value.morningHour, minute: Int = _state.value.morningMinute, repeatDaily: Boolean = _state.value.isMorningRepeat) {
        viewModelScope.launch {
            _state.update { it.copy(isMorningOn = on, morningHour = hour, morningMinute = minute, isMorningRepeat = repeatDaily) }
            if (on) ReminderReceiver.scheduleMorning(ctx, hour, minute, repeatDaily)
            else    ReminderReceiver.cancelMorning(ctx)
        }
    }

    fun setNightReminder(on: Boolean, hour: Int = _state.value.nightHour, minute: Int = _state.value.nightMinute, repeatDaily: Boolean = _state.value.isNightRepeat) {
        viewModelScope.launch {
            _state.update { it.copy(isNightOn = on, nightHour = hour, nightMinute = minute, isNightRepeat = repeatDaily) }
            if (on) ReminderReceiver.scheduleNight(ctx, hour, minute, repeatDaily)
            else    ReminderReceiver.cancelNight(ctx)
        }
    }

    fun setMiddayReminder(on: Boolean, hour: Int = _state.value.middayHour, minute: Int = _state.value.middayMinute, repeatDaily: Boolean = _state.value.isMiddayRepeat) {
        viewModelScope.launch {
            _state.update { it.copy(isMiddayOn = on, middayHour = hour, middayMinute = minute, isMiddayRepeat = repeatDaily) }
            if (on) ReminderReceiver.scheduleMidday(ctx, hour, minute, repeatDaily)
            else    ReminderReceiver.cancelMidday(ctx)
        }
    }

    fun setEveningReminder(on: Boolean, hour: Int = _state.value.eveningHour, minute: Int = _state.value.eveningMinute, repeatDaily: Boolean = _state.value.isEveningRepeat) {
        viewModelScope.launch {
            _state.update { it.copy(isEveningOn = on, eveningHour = hour, eveningMinute = minute, isEveningRepeat = repeatDaily) }
            if (on) ReminderReceiver.scheduleEvening(ctx, hour, minute, repeatDaily)
            else    ReminderReceiver.cancelEvening(ctx)
        }
    }

    // ── Data reset ────────────────────────────────────────────

    fun resetData() {
        viewModelScope.launch {
            // Clear quiz stats from cache
            // We don't clear user session, just stats
            ctx.getSharedPreferences("quiz_prefs", android.content.Context.MODE_PRIVATE)
                .edit().clear().apply()
            loadAll()
            _state.update { it.copy(toast = "✅ ডেটা রিসেট হয়েছে") }
        }
    }

    // ── Logout ────────────────────────────────────────────────

    fun logout() {
        viewModelScope.launch {
            SmartStudyFirebaseService.updatePresence(ctx, false)
            session.clearUser()
            // FIX: content cache (disk + in-memory) ক্লিয়ার না করলে edit করা প্রশ্ন/তথ্য
            // logout-login করার পরেও পুরনো (stale) cache থেকেই দেখানো হতো।
            cache.clearCache()
            com.hanif.smartstudy.data.repository.ContentRepository.clearMemCache()
            _state.update { it.copy(user = null) }
        }
    }

    // ── Admin: load all users ─────────────────────────────────

    fun loadAllUsers() {
        if (!(_state.value.isAdmin)) return
        viewModelScope.launch {
            try {
                val json = fbGet("users") ?: return@launch
                val list = mutableListOf<Map<String, String>>()
                json.keys().forEach { key ->
                    val child = json.optJSONObject(key) ?: return@forEach
                    val map = mutableMapOf<String, String>()
                    child.keys().forEach { field -> map[field] = child.optString(field) }
                    list.add(map)
                }
                _state.update { it.copy(allUsers = list) }
            } catch (e: Exception) {
                Log.e("Admin", "loadAllUsers: ${e.message}")
            }
        }
    }

    // ── Profile photo upload (Uri version) ────────────────────
    // ── Image/CDN Hosting Phase: এখন Uri না, ক্রপ করা Bitmap নেয় (দেখো ImageCropScreen.kt) ──
    fun uploadPhoto(cropped: android.graphics.Bitmap) {
        viewModelScope.launch {
            _state.update { it.copy(isUploadingPhoto = true, uploadProgress = true, photoUploadError = null) }
            try {
                val phone = _state.value.user?.phone ?: "user"
                val result = com.hanif.smartstudy.data.remote.CdnImageUploadService.uploadBitmap(cropped, "users", phone)
                when (result) {
                    is com.hanif.smartstudy.data.remote.ApiResult.Success -> {
                        val user = _state.value.user ?: return@launch
                        val updated = user.copy(picture = result.data)
                        session.saveUser(updated)
                        saveUserToFirebase(updated)
                        _state.update { it.copy(user = updated, isUploadingPhoto = false, uploadProgress = false, successMsg = "প্রোফাইল ছবি আপডেট হয়েছে") }
                    }
                    is com.hanif.smartstudy.data.remote.ApiResult.Error -> {
                        _state.update { it.copy(isUploadingPhoto = false, uploadProgress = false, error = result.message) }
                    }
                }
            } catch (e: Exception) {
                _state.update { it.copy(isUploadingPhoto = false, uploadProgress = false, error = e.message) }
            }
        }
    }

    // ── Admin: Logs/Reports/BulkTag ফাংশনগুলো (loadDebugLogPhones, loadDebugLogs,
    // loadPendingReports, resolveReport, adminBulkAudienceUpdate) সম্পূর্ণ সরানো
    // হলো — AdminPage.kt-এর এই ট্যাবগুলো Phase 6 item 13-এ আগেই সরানো হয়েছিল
    // (Admin Web App-এ ডুপ্লিকেট ছিল), শুধু @Deprecated মার্ক করে ফাংশনগুলো রেখে
    // দেওয়া হয়েছিল "পরে নিশ্চিত হয়ে ডিলিট করার জন্য" — এখন কোথাও কোনো caller
    // নেই কনফার্ম করে মুছে ফেলা হলো (dead code, APK-তে অপ্রয়োজনে জায়গা নিচ্ছিল)। ──

    // ── Clear success/error messages ─────────────────────────
    fun clearMsg() {
        _state.update { it.copy(successMsg = null, error = null, toast = null) }
    }

    // ── Load active users (Admin) ─────────────────────────────
    fun loadActiveUsers() {
        if (!_state.value.isAdmin) return
        // অফলাইনে নেটওয়ার্ক কল না করা — আগে এটা ঝুলে থাকত (অ্যাপ ধীর লাগত) আর লাল "ইউজার লিস্ট খালি" দেখাত
        if (!isReallyOnline()) return
        viewModelScope.launch {
            try {
                val users = kotlinx.coroutines.withTimeoutOrNull(10_000L) {
                    com.hanif.smartstudy.data.remote.UserSyncService.fetchActiveUsers()
                } ?: return@launch
                _state.update { it.copy(activeUsers = users, error = if (users.isEmpty()) "ইউজার লিস্ট খালি (${users.size})" else null) }
            } catch (e: Exception) {
                Log.e("Admin", "loadActiveUsers: ${e.message}")
                _state.update { it.copy(error = "loadActiveUsers error: ${e.message}") }
            }
        }
    }

    // ── Admin: send notification (title, body, targetPhone) ───
    fun adminSendNotification(title: String, body: String, targetPhone: String?) {
        if (!_state.value.isAdmin) return
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true) }
            try {
                fbPost("broadcasts", mapOf(
                    "title"       to title,
                    "body"        to body,
                    "targetPhone" to (targetPhone ?: "ALL"),
                    "sentAt"      to System.currentTimeMillis(),
                    "sentBy"      to (_state.value.user?.phone ?: "admin")
                ))

                // আসল push — সরাসরি FCM v1 (GAS নেই)
                val cleanTarget = targetPhone?.trim().orEmpty()
                val pushOk = if (cleanTarget.isBlank() || cleanTarget.equals("ALL", ignoreCase = true)) {
                    // সবাইকে — "all_users" topic এ এক কলেই broadcast
                    com.hanif.smartstudy.data.remote.FcmAdminService.sendToTopic(
                        topic = "all_users", title = title, body = body,
                        data  = mapOf("type" to "admin_broadcast", "url" to "home")
                    )
                } else {
                    // নির্দিষ্ট একজন — তার token lookup করে সরাসরি পাঠাও
                    val token = com.hanif.smartstudy.data.remote.FcmAdminService.fetchTokenForPhone(cleanTarget)
                    if (token.isNullOrBlank()) false
                    else com.hanif.smartstudy.data.remote.FcmAdminService.sendToToken(
                        token = token, title = title, body = body,
                        data  = mapOf("type" to "admin_notify", "url" to "home")
                    )
                }

                _state.update {
                    it.copy(
                        isLoading  = false,
                        successMsg = if (pushOk) "নোটিফিকেশন পাঠানো হয়েছে" else "সেভ হয়েছে, কিন্তু push পাঠানো যায়নি (token পাওয়া যায়নি)"
                    )
                }
            } catch (e: Exception) {
                _state.update { it.copy(isLoading = false, error = "পাঠানো যায়নি: ${e.message}") }
            }
        }
    }

    // ── Admin: switch view to a user ──────────────────────────

    fun adminViewAs(phone: String) {
        if (!_state.value.isAdmin) return
        viewModelScope.launch {
            try {
                val cleanPhone = phone.replace("+", "")
                val json = fbGet("users/$cleanPhone")
                if (json != null) {
                    val map = mutableMapOf<String, Any>()
                    json.keys().forEach { map[it] = json.get(it) }
                    val user = User.fromFirebaseMap(map)
                    _state.update { it.copy(viewingAsUser = user, toast = "👁 ${user.name} হিসেবে দেখছেন") }
                } else {
                    _state.update { it.copy(toast = "❌ ইউজার পাওয়া যায়নি") }
                }
            } catch (e: Exception) {
                _state.update { it.copy(toast = "❌ ইউজার লোড হয়নি") }
            }
        }
    }

    fun adminExitViewAs() {
        _state.update { it.copy(viewingAsUser = null) }
    }

    // ── Admin: Audience Tag Switch ────────────────────────────
    fun adminSwitchAudienceTag(tag: String) {
        if (!_state.value.canSwitchClass) return
        viewModelScope.launch {
            session.setAdminAudienceTag(tag)
            val label = if (tag.isBlank()) "Job Seeker (default)" else tag
            _state.update { it.copy(adminViewingTag = tag, toast = "🔄 দেখছেন: $label") }
        }
    }

    // ── সত্যিকারের অনলাইন কিনা (admin edit/delete/move সব জায়গায় একই চেক) ──
    // আগে শুধু NET_CAPABILITY_INTERNET দেখা হতো — ডেটা/ওয়াইফাই "সংযুক্ত" কিন্তু আসলে নেট নেই
    // এমন অবস্থায়ও সেটা true হয়, ফলে অ্যাপ ধরে নিত অনলাইন, GAS কলে ৩০ সেকেন্ড আটকে থাকত,
    // আর ততক্ষণ Sync ট্যাবে pending আইটেম দেখা যেত না + অ্যাপ ধীর লাগত।
    // এখন VALIDATED (সত্যিই নেট পৌঁছাচ্ছে) লাগে, আর ম্যানুয়াল "অফলাইন মোড" চালু থাকলেও অফলাইন ধরা হয়।
    private fun isReallyOnline(): Boolean {
        if (session.isOfflineMode()) return false
        return try {
            val cm = getApplication<android.app.Application>()
                .getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
            val cap = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
            cap.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                cap.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        } catch (e: Exception) { false }
    }

    // ── Admin: Edit Question (offline-aware) ──────────────────
    fun adminEditQuestion(sheet: String, rowKey: String, fields: Map<String, String>, questionPreview: String = "") {
        android.util.Log.d("AdminEdit", "adminEditQuestion called: sheet=$sheet rowKey='$rowKey' fields=$fields isAdmin=${_state.value.isAdmin}")
        if (!_state.value.isAdmin) {
            android.util.Log.e("AdminEdit", "BLOCKED: user is not admin!")
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(isEditingQuestion = true, editSuccessMsg = null) }
            // ── FIX (মূল "instant না দেখানো" বাগ): আগে এখানে প্রথমে Firebase PATCH,
            // তারপর (sequentially) Google Sheet PATCH — এই দুইটা network কল শেষ
            // হওয়া পর্যন্ত অপেক্ষা করে, তারপর local cache patch + UI update হতো।
            // GAS/Apps Script কোল্ড-স্টার্টে কয়েক সেকেন্ড সহজেই লাগে, ফলে "instant"
            // এডিট আসলে ৫-১০ সেকেন্ড পর দেখা যেত। এখন adminDeleteQuestion-এর মতোই
            // প্যাটার্ন: local cache + UI সাথে সাথেই (network কলের আগে) patch হয়ে
            // যায়, আর Firebase/Sheet-এ save হওয়াটা সম্পূর্ণ ব্যাকগ্রাউন্ডে/silently
            // চলতে থাকে — ব্যর্থ হলে pending queue-তে auto ঢুকে যায়, UI আবার ছোঁয়া
            // লাগে না (যেহেতু ইউজার এমনিতেই edited ভ্যালুটা দেখছে)। ──
            try {
                val contentRepo = com.hanif.smartstudy.data.repository.ContentRepository(getApplication())
                contentRepo.patchContentAndPersist(sheet, rowKey, fields)
                _state.update { it.copy(isEditingQuestion = false,
                    editSuccessMsg = "✅ আপডেট হয়েছে!", toast = "✅ প্রশ্ন সংরক্ষিত",
                    contentEditVersion = _state.value.contentEditVersion + 1) }
                android.util.Log.i("AdminEdit", "Instant local patch done: $sheet/$rowKey")
            } catch (e: Exception) {
                android.util.Log.e("AdminEdit", "Instant local patch FAILED: ${e.message}", e)
                _state.update { it.copy(isEditingQuestion = false,
                    error = "❌ সংরক্ষণ ব্যর্থ হয়েছে: ${e.message ?: "unknown error"}") }
                return@launch
            }

            // ── FIX ("এডিট/ডিলিট সব জায়গায় বন্ধ" বাগ, root cause): Room-এর টপিক-ক্যাশ
            // প্যাচ (patchRoomQuestion) আগে উপরের try ব্লকেই ছিল — এখানে কোনো কারণে exception
            // হলে (যেমন কোনো id Room-এ এখনো cache-ই হয়নি) পুরো catch ব্লক ট্রিগার হয়ে
            // `return@launch` চলে যেত, ফলে নিচের আসল ব্যাকগ্রাউন্ড GAS sync (যেটা সত্যিকারের
            // Sheet-এ লেখে) কখনোই রান হতো না — এডিট শুধু কখনো instant-ও দেখাতো না, আবার
            // Sheet-এও সেভ হতো না। এখন এটা সম্পূর্ণ আলাদা, নিজের try/catch-এ — ব্যর্থ হলেও
            // (শুধু ক্যাশ-প্যাচ মিস হবে, সেটা পরের রিফ্রেশে এমনিতেই ঠিক হয়ে যায়) নিচের
            // ব্যাকগ্রাউন্ড sync সবসময় চলবে। ──
            try {
                com.hanif.smartstudy.data.repository.ContentRepository(getApplication())
                    .patchRoomQuestion(sheet, rowKey, fields)
            } catch (e: Exception) {
                android.util.Log.w("AdminEdit", "Room cache patch failed (non-fatal, sync continues): ${e.message}")
            }

            // ── Background sync (silent) — UI ইতিমধ্যে আপডেট দেখিয়ে দিয়েছে, তাই
            // এখানে exception হলেও শুধু queue-তে ফেলে রাখাই যথেষ্ট, UI ব্লক করার
            // দরকার নেই। ──
            launch {
                val q = com.hanif.smartstudy.data.local.PendingQueue(getApplication())
                try {
                    val cm = getApplication<android.app.Application>()
                        .getSystemService(android.content.Context.CONNECTIVITY_SERVICE)
                            as android.net.ConnectivityManager
                    val isOnline = isReallyOnline()
                    android.util.Log.d("AdminEdit", "background sync: isOnline=$isOnline")

                    if (isOnline) {
                        // ১০ সেকেন্ডে সাড়া না এলে ব্যর্থ ধরে queue-তে রাখা হয় (৩০-২৮০ সেকেন্ড আটকে না থেকে)
                        val sendResult = kotlinx.coroutines.withTimeoutOrNull(10_000L) {
                            adminUpdateField(sheet, rowKey, fields)
                        } ?: com.hanif.smartstudy.data.remote.ApiResult.Error("timeout")
                        when (val r = sendResult) {
                            is com.hanif.smartstudy.data.remote.ApiResult.Success -> {
                                android.util.Log.i("AdminEdit", "Background sync SUCCESS: $sheet/$rowKey")
                                com.hanif.smartstudy.data.local.SyncHistoryStore(getApplication()).recordDirect(
                                    type = "admin_edit_question",
                                    summary = questionPreview.take(80).ifBlank { "প্রশ্ন এডিট ($rowKey)" },
                                    sheet = sheet, success = true)
                            }
                            is com.hanif.smartstudy.data.remote.ApiResult.Error -> {
                                android.util.Log.e("AdminEdit", "Background sync FAILED: ${r.message} — queueing")
                                q.enqueueAdminEdit(sheet, rowKey, fields, questionPreview)
                                loadPendingEdits()
                            }
                        }
                    } else {
                        q.enqueueAdminEdit(sheet, rowKey, fields, questionPreview)
                        loadPendingEdits()
                        android.util.Log.d("AdminEdit", "OFFLINE — enqueued for later sync")
                    }
                } catch (e: Exception) {
                    android.util.Log.e("AdminEdit", "EXCEPTION in background sync: ${e.message}", e)
                    try {
                        q.enqueueAdminEdit(sheet, rowKey, fields, questionPreview)
                        loadPendingEdits()
                    } catch (e2: Exception) {
                        android.util.Log.e("AdminEdit", "QUEUE ALSO FAILED: ${e2.message}", e2)
                    }
                }
            }
        }
    }

    // ── Admin: পুরো প্রশ্ন কার্ড ডিলিট করো (প্রশ্ন+অপশন+উত্তর+ব্যাখ্যা সবসহ) ──
    // adminEditQuestion এর মতোই প্যাটার্ন — লোকাল cache থেকে সাথে সাথেই সরিয়ে
    // দেওয়া হয় (তাই ইউজার/এডমিন সাথে সাথেই ফলাফল দেখে), আর Firebase সেভ
    // ব্যর্থ/অফলাইন হলে queue-তে রাখা হয় — নেট ফিরলে auto sync হয়ে Firebase
    // থেকেও ডিলিট হয়ে যাবে। এখনো কখনো Firebase-এ sync-ই হয়নি এমন লোকাল
    // প্রশ্ন (id "-local..." দিয়ে শুরু) হলে Firebase-এ কিছু পাঠানোর দরকারই নেই।
    fun adminDeleteQuestion(sheet: String, rowKey: String, questionPreview: String = "") {
        if (!_state.value.isAdmin) return
        viewModelScope.launch {
            _state.update { it.copy(isDeletingQuestion = true, deleteSuccessMsg = null) }
            val repo = com.hanif.smartstudy.data.repository.ContentRepository(getApplication())
            val q    = com.hanif.smartstudy.data.local.PendingQueue(getApplication())
            val isLocalOnly = rowKey.startsWith("-local")
            try {
                // যেভাবেই sync হোক না কেন — অ্যাপ থেকে সাথে সাথেই সরিয়ে দাও, আর এই
                // প্রশ্নের জন্য আগে থেকে থাকা কোনো pending edit/add থাকলে সেটাও বাতিল করো
                repo.removeContentAndPersist(sheet, rowKey)
                q.removePendingForQuestion(rowKey)

                // ── FIX ("ডিলিট করলে অ্যাপে সাথে সাথে হারিয়ে যায় না" বাগ, ঠিক এডিটের
                // মতোই root cause): Room-এর topicId-ভিত্তিক ক্যাশও (আসল টপিক-স্ক্রিন
                // যেটা পড়ে) সাথে সাথে মুছে ফেলা দরকার — removeContentAndPersist() শুধু
                // পুরনো bulk cache প্যাচ করে, Room অস্পর্শিত থাকতো, তাই Sheet থেকে
                // সত্যিই ডিলিট হয়ে গেলেও অ্যাপে প্রশ্নটা দেখা যেতেই থাকতো। এই কল
                // ব্যর্থ হলেও (নিজস্ব try-catch, নিচের catch-এ পড়বে না) যেন pending-queue/
                // background sync থেমে না যায়, তাই এখানেই আলাদা try-catch দিয়ে সামলানো। ──
                try {
                    repo.removeRoomQuestion(sheet, rowKey)
                } catch (e: Exception) {
                    android.util.Log.w("AdminDelete", "Room cache delete failed (non-fatal): ${e.message}")
                }

                if (isLocalOnly) {
                    // এই প্রশ্নটা কখনো Firebase-এ পাঠানোই হয়নি, তাই ডিলিট sync করারও দরকার নেই
                    loadPendingEdits()
                    _state.update { it.copy(isDeletingQuestion = false,
                        deleteSuccessMsg = "🗑️ প্রশ্ন কার্ডটি মুছে ফেলা হয়েছে",
                        contentEditVersion = it.contentEditVersion + 1) }
                    return@launch
                }

                val cm = getApplication<android.app.Application>()
                    .getSystemService(android.content.Context.CONNECTIVITY_SERVICE)
                        as android.net.ConnectivityManager
                val isOnline = isReallyOnline()

                if (isOnline) {
                    when (val r = adminDeleteRow(sheet, rowKey)) {
                        is com.hanif.smartstudy.data.remote.ApiResult.Success -> {
                            repo.clearDeleteTombstone(sheet, rowKey)  // Firebase কনফার্ম — tombstone housekeeping
                            com.hanif.smartstudy.data.local.SyncHistoryStore(getApplication()).recordDirect(
                                type = "admin_delete_question",
                                summary = questionPreview.take(80).ifBlank { "প্রশ্ন ডিলিট ($rowKey)" },
                                sheet = sheet, success = true)
                            _state.update { it.copy(isDeletingQuestion = false,
                                deleteSuccessMsg = "✅ প্রশ্ন কার্ডটি ডিলিট হয়েছে!", toast = "🗑️ প্রশ্ন ডিলিট হয়েছে",
                                contentEditVersion = it.contentEditVersion + 1) }
                        }
                        is com.hanif.smartstudy.data.remote.ApiResult.Error -> {
                            // Online কিন্তু fail (যেমন Firebase quota শেষ) — queue এ রাখো,
                            // নেট/quota ঠিক হলে auto sync হয়ে Firebase থেকেও ডিলিট হয়ে যাবে
                            q.enqueueAdminDelete(sheet, rowKey, questionPreview)
                            loadPendingEdits()
                            _state.update { it.copy(isDeletingQuestion = false,
                                deleteSuccessMsg = "⚠️ অ্যাপ থেকে মুছে ফেলা হয়েছে — Firebase-এ sync বাকি",
                                error = "❌ ${r.message}",
                                contentEditVersion = it.contentEditVersion + 1) }
                        }
                    }
                } else {
                    q.enqueueAdminDelete(sheet, rowKey, questionPreview)
                    loadPendingEdits()
                    _state.update { it.copy(isDeletingQuestion = false,
                        deleteSuccessMsg = "📴 Offline এ মুছে ফেলা হয়েছে — net আসলে Firebase থেকেও auto ডিলিট হবে",
                        contentEditVersion = it.contentEditVersion + 1) }
                }
            } catch (e: Exception) {
                try {
                    repo.removeContentAndPersist(sheet, rowKey)
                    q.removePendingForQuestion(rowKey)
                    if (!isLocalOnly) q.enqueueAdminDelete(sheet, rowKey, questionPreview)
                    loadPendingEdits()
                    _state.update { it.copy(isDeletingQuestion = false,
                        deleteSuccessMsg = "📴 মুছে ফেলা হয়েছে — net আসলে auto sync হবে",
                        contentEditVersion = it.contentEditVersion + 1) }
                } catch (e2: Exception) {
                    _state.update { it.copy(isDeletingQuestion = false,
                        error = "❌ ডিলিট ব্যর্থ হয়েছে: ${e2.message ?: "unknown error"}") }
                }
            }
        }
    }

    // ── Pending admin edits লোড করো ──────────────────────────
    fun loadPendingEdits() {
        viewModelScope.launch {
            val q = com.hanif.smartstudy.data.local.PendingQueue(getApplication())
            _state.update { it.copy(pendingEdits = q.getPendingAdminActions()) }
            loadSyncHistory()
        }
    }

    /** Admin Sync ইতিহাস (সফল + ব্যর্থ, কারণসহ) লোড */
    fun loadSyncHistory() {
        viewModelScope.launch {
            val h = com.hanif.smartstudy.data.local.SyncHistoryStore(getApplication()).getAll()
            _state.update { it.copy(syncHistory = h) }
        }
    }

    fun clearSyncHistory() {
        viewModelScope.launch {
            com.hanif.smartstudy.data.local.SyncHistoryStore(getApplication()).clear()
            _state.update { it.copy(syncHistory = emptyList()) }
        }
    }

    // ── Manual sync now ───────────────────────────────────────
    fun syncPendingEditsNow() {
        if (!_state.value.isAdmin) return
        viewModelScope.launch {
            _state.update { it.copy(isSyncingEdits = true, syncEditsMsg = null, syncTotal = 0, syncDone = 0, syncCurrentId = null, syncCurrentLabel = "") }
            val q       = com.hanif.smartstudy.data.local.PendingQueue(getApplication())
            val pending = q.getPendingAdminActions()
            if (pending.isEmpty()) {
                _state.update { it.copy(isSyncingEdits = false, syncEditsMsg = "✅ কোনো pending edit নেই") }
                return@launch
            }
            _state.update { it.copy(syncTotal = pending.size) }
            var successCount = 0
            var failCount    = 0
            val gson = com.google.gson.Gson()
            val repo = com.hanif.smartstudy.data.repository.ContentRepository(getApplication())
            for ((actionIdx, action) in pending.withIndex()) {
                // প্রোগ্রেস বার: এখন কোন action চলছে (লেবেল + সারাংশ) আর কয়টা শেষ
                val (_, curPreview) = com.hanif.smartstudy.data.local.SyncHistoryStore.describe(action, gson)
                _state.update { it.copy(syncDone = actionIdx, syncCurrentId = action.id,
                    syncCurrentLabel = com.hanif.smartstudy.data.local.SyncHistoryStore.typeLabel(action.type) +
                        (if (curPreview.isNotBlank()) " — $curPreview" else "")) }
                try {
                    val payload = gson.fromJson(action.payload, Map::class.java)
                    // ── sheet এখন প্রতিটা case-এর ভিতরেই আলাদাভাবে বের করা হয় — আগে এখানে
                    // একবারে বের করে পুরো block-এর জন্য গেট করা হতো, কিন্তু
                    // admin_delete_subject_topic-এ "sheet" না "sheets" (লিস্ট) থাকে, আর
                    // admin_move_topic-এ কোনো sheet ফিল্ডই নেই (topicId দিয়ে GAS নিজেই
                    // ঠিক sheet বের করে) — তাই আগের ব্লকেট extraction এই দুই টাইপকেই
                    // silently skip করে দিত (sync হতোই না) ──
                    when (action.type) {
                        "admin_edit_question" -> {
                            val sheet = payload["sheet"]?.toString() ?: continue
                            @Suppress("UNCHECKED_CAST")
                            val fields  = payload["fields"] as? Map<String, String> ?: continue
                            val questionId = payload["questionId"]?.toString() ?: continue
                            when (adminUpdateField(sheet, questionId, fields)) {
                                is com.hanif.smartstudy.data.remote.ApiResult.Success -> {
                                    repo.patchContentAndPersist(sheet, questionId, fields)
                                    q.remove(action.id); successCount++
                                }
                                is com.hanif.smartstudy.data.remote.ApiResult.Error -> {
                                    q.incrementRetry(action.id); failCount++
                                }
                            }
                        }
                        "admin_add_question" -> {
                            val sheet = payload["sheet"]?.toString() ?: continue
                            @Suppress("UNCHECKED_CAST")
                            val fields  = payload["fields"] as? Map<String, String> ?: continue
                            val localId = payload["localId"]?.toString() ?: continue
                            when (val r = adminAddRow(sheet, fields)) {
                                is com.hanif.smartstudy.data.remote.ApiResult.Success -> {
                                    // temp local id → আসল Firebase push key দিয়ে replace
                                    repo.replaceLocalIdAndPersist(sheet, localId, r.data)
                                    q.remove(action.id); successCount++
                                }
                                is com.hanif.smartstudy.data.remote.ApiResult.Error -> {
                                    q.incrementRetry(action.id); failCount++
                                }
                            }
                        }
                        "admin_delete_question" -> {
                            val sheet = payload["sheet"]?.toString() ?: continue
                            val questionId = payload["questionId"]?.toString() ?: continue
                            when (adminDeleteRow(sheet, questionId)) {
                                is com.hanif.smartstudy.data.remote.ApiResult.Success -> {
                                    // লোকাল cache থেকে তো ডিলিটের সময়ই সরানো হয়ে গেছে,
                                    // এখানে শুধু Firebase-এ পাঠানো সফল হলো এটাই নিশ্চিত করা
                                    repo.clearDeleteTombstone(sheet, questionId)  // housekeeping
                                    q.remove(action.id); successCount++
                                }
                                is com.hanif.smartstudy.data.remote.ApiResult.Error -> {
                                    q.incrementRetry(action.id); failCount++
                                }
                            }
                        }
                        "admin_delete_subject_topic" -> {
                            @Suppress("UNCHECKED_CAST")
                            val sheets = (payload["sheets"] as? List<*>)?.map { it.toString() } ?: continue
                            val subject = payload["subject"]?.toString() ?: continue
                            val subTopic = payload["subTopic"]?.toString() ?: ""
                            val deleteSubTopic = payload["deleteSubTopic"]?.toString()?.toBoolean() ?: false
                            @Suppress("UNCHECKED_CAST")
                            val referenceIds = (payload["referenceIds"] as? Map<*, *>)
                                ?.entries?.associate { (k, v) -> k.toString() to v.toString() } ?: emptyMap()
                            when (val r = adminDeleteBySubjectBoth(sheets, subject, subTopic, deleteSubTopic)) {
                                is com.hanif.smartstudy.data.remote.ApiResult.Success -> {
                                    val refType = if (deleteSubTopic) "topics" else "subjects"
                                    referenceIds.values.toSet().forEach { rid ->
                                        if (rid.isNotBlank()) com.hanif.smartstudy.data.remote.GasContentService.deleteReferenceItem(refType, rid)
                                    }
                                    q.remove(action.id); successCount++
                                }
                                is com.hanif.smartstudy.data.remote.ApiResult.Error -> {
                                    q.incrementRetry(action.id); failCount++
                                }
                            }
                        }
                        "admin_move_questions" -> {
                            val sheet = payload["sheet"]?.toString() ?: continue
                            @Suppress("UNCHECKED_CAST")
                            val ids = (payload["ids"] as? List<*>)?.map { it.toString() } ?: continue
                            val newSubject = payload["newSubject"]?.toString() ?: continue
                            val newSubjectId = payload["newSubjectId"]?.toString() ?: continue
                            val newSubTopic = payload["newSubTopic"]?.toString() ?: continue
                            val newTopicId = payload["newTopicId"]?.toString() ?: ""
                            val createIfMissing = payload["createIfMissing"]?.toString()?.toBoolean() ?: false
                            val createSubject = payload["createSubjectIfMissing"]?.toString()?.toBoolean() ?: false
                            // নতুন Subject/Topic লোকাল temp id-তে থাকলে আগে GAS থেকে আসল id বানিয়ে Room-এও বদলে নেওয়া হয়
                            // QBank-এ "Move" = Quiz-এ কপি — retry-তেও QBank-এর প্রশ্ন সরবে না
                            val isQBankCopy = sheet.equals("QBank", ignoreCase = true)
                            when (val t = repo.resolveMoveTargets(if (isQBankCopy) "Quiz" else sheet, newSubject, newSubjectId, newSubTopic, newTopicId, createSubject, createIfMissing)) {
                                is com.hanif.smartstudy.data.remote.ApiResult.Error -> {
                                    q.incrementRetry(action.id); failCount++
                                }
                                is com.hanif.smartstudy.data.remote.ApiResult.Success -> {
                                    val (realSid, realTid) = t.data
                                    val moveRes = if (isQBankCopy)
                                        com.hanif.smartstudy.data.remote.GasContentService
                                            .copyQBankToQuiz(ids, newSubject, realSid, newSubTopic, realTid)
                                    else
                                        com.hanif.smartstudy.data.remote.GasContentService
                                            .moveQuestions(sheet, ids, newSubject, realSid, newSubTopic, realTid)
                                    val moveOk = moveRes is com.hanif.smartstudy.data.remote.ApiResult.Success
                                    if (moveOk) { q.remove(action.id); successCount++ }
                                    else { q.incrementRetry(action.id); failCount++ }
                                }
                            }
                        }
                        "admin_move_topic" -> {
                            val topicId = payload["topicId"]?.toString() ?: continue
                            val newSubjectId = payload["newSubjectId"]?.toString() ?: continue
                            val newSubjectName = payload["newSubjectName"]?.toString() ?: continue
                            val newSubTopicName = payload["newSubTopicName"]?.toString() ?: continue
                            val mergeTopicId = payload["mergeTopicId"]?.toString()?.ifBlank { null }
                            when (com.hanif.smartstudy.data.remote.GasContentService
                                .moveTopic(topicId, newSubjectId, newSubjectName, newSubTopicName, mergeTopicId)) {
                                is com.hanif.smartstudy.data.remote.ApiResult.Success -> {
                                    q.remove(action.id); successCount++
                                }
                                is com.hanif.smartstudy.data.remote.ApiResult.Error -> {
                                    q.incrementRetry(action.id); failCount++
                                }
                            }
                        }
                        "admin_rename_reference" -> {
                            val refType = payload["refType"]?.toString() ?: continue
                            val id = payload["id"]?.toString() ?: continue
                            val newName = payload["newName"]?.toString() ?: continue
                            when (com.hanif.smartstudy.data.remote.GasContentService.renameReferenceItem(refType, id, newName)) {
                                is com.hanif.smartstudy.data.remote.ApiResult.Success -> {
                                    q.remove(action.id); successCount++
                                }
                                is com.hanif.smartstudy.data.remote.ApiResult.Error -> {
                                    q.incrementRetry(action.id); failCount++
                                }
                            }
                        }
                        else -> continue
                    }
                } catch (e: Exception) {
                    q.incrementRetry(action.id, e.message ?: e.javaClass.simpleName)
                    failCount++
                }
            }
            _state.update { it.copy(syncDone = pending.size, syncCurrentId = null, syncCurrentLabel = "") }
            loadPendingEdits()
            val msg = when {
                failCount == 0 -> "✅ $successCount টি edit sync সফল!"
                successCount == 0 -> "❌ সব ($failCount টি) fail হয়েছে"
                else -> "⚠️ $successCount টি সফল, $failCount টি fail"
            }
            _state.update { it.copy(isSyncingEdits = false, syncEditsMsg = msg,
                contentEditVersion = if (successCount > 0) it.contentEditVersion + 1 else it.contentEditVersion) }
        }
    }

    fun clearSyncEditsMsg() { _state.update { it.copy(syncEditsMsg = null) } }

    // ── Admin: Options swap (offline-aware — adminEditQuestion এরই একটা shortcut,
    //    যেহেতু এটাও শুধু কিছু ফিল্ড patch করা, তাই একই offline/queue লজিক পায়) ──
    fun adminSwapOptions(sheet: String, rowKey: String, options: Map<String, String>, newAnswer: String, questionPreview: String = "") {
        if (!_state.value.isAdmin) return
        val fields = options.toMutableMap().apply { put("correct", newAnswer) }
        adminEditQuestion(sheet, rowKey, fields, questionPreview)
    }

    fun clearEditMsg() { _state.update { it.copy(editSuccessMsg = null) } }

    // ── Admin: Report Queue ফাংশন দুটো (loadPendingReports, resolveReport)
    // সম্পূর্ণ সরানো হলো — উপরের কমেন্ট দেখুন (Phase 6 item 13, dead code)। ──
    // ── Admin: Bulk Audience Update ফাংশন সরানো হলো — উপরের কমেন্ট দেখুন
    // (Phase 6 item 13, dead code)। clearBulkMsg() নিচেই আছে, এখনো অন্য কোথাও
    // ব্যবহার হতে পারে বলে স্পর্শ করা হয়নি। ──


    // ── Rename-ও এখন adminUpdateField/adminDeleteRow/adminAddRow-এর মতোই dual-write:
    // Sheet কনফিগার থাকলে সেটাই প্রাইমারি ফলাফল, Firebase শুধু best-effort মিরর ──
    // ── Phase 6 পূর্ণ কাটওভার — দেখো adminUpdateField-এর ওপরের নোট, একই কারণ প্রযোজ্য ──
    private suspend fun adminRenameBoth(
        sheets: List<String>, oldSubject: String, oldSubTopic: String,
        newName: String, renameSubTopic: Boolean
    ): com.hanif.smartstudy.data.remote.ApiResult<Int> {
        if (!com.hanif.smartstudy.data.remote.GasContentService.isConfigured()) {
            return com.hanif.smartstudy.data.remote.ApiResult.Error("Google Sheet কনফিগার করা নেই")
        }
        return when (val sheetResult = com.hanif.smartstudy.data.remote.GasContentService
                .renameSubjectOrTopic(sheets, oldSubject, oldSubTopic, newName, renameSubTopic)) {
            is com.hanif.smartstudy.data.remote.ApiResult.Success -> sheetResult
            is com.hanif.smartstudy.data.remote.ApiResult.Error -> com.hanif.smartstudy.data.remote.ApiResult.Error("Sheet: ${sheetResult.message}")
        }
    }

    // ── Admin: Rename Subject/SubTopic ────────────────────────
    // ── FIX ("Rename করলে হচ্ছে না"): আগে শুধু Sheet-এর প্রশ্ন-রো বদলাত (পুরনো নাম-ভিত্তিক
    // renameField, যেটা আবার সব Subject জুড়ে একই নামের Topic-ও বদলে দিতে পারত), কিন্তু
    // SubjectListScreen/SubTopicListScreen পড়ে Room-এর Subjects/Topics reference-টেবিল
    // থেকে — সেটা কখনো বদলাত না, তাই স্ক্রিনে পুরনো নামই থেকে যেত। এখন Delete/Move-এর মতোই
    // প্রথমে Room-এ instant (UI সাথে সাথে বদলায়), তারপর GAS-এর id-ভিত্তিক
    // renameReferenceItem (ঠিক ১টা রো, cascade নেই)। Sheet ব্যর্থ হলে লোকাল রিভার্ট হয়ে
    // যায় + এরর দেখায় — নাহলে পরের reference-sync চুপচাপ পুরনো নাম ফিরিয়ে আনত। ──
    fun adminRenameSubjectOrTopic(
        sheets         : List<String>,
        oldSubject     : String,
        oldSubTopic    : String,
        newName        : String,
        renameSubTopic : Boolean
    ) {
        if (!_state.value.isAdmin) return
        if (sheets.isEmpty() || oldSubject.isBlank() || newName.isBlank()) return
        val cleanNew = newName.trim()
        viewModelScope.launch {
            _state.update { it.copy(isRenaming = true, renameMsg = null) }
            val what = if (renameSubTopic) "অধ্যায়" else "বিষয়"
            val contentRepo = com.hanif.smartstudy.data.repository.ContentRepository(getApplication())

            // ── ধাপ ১: লোকাল instant rename (Room reference + Room questions + bulk cache) ──
            val done = mutableListOf<Pair<String, com.hanif.smartstudy.data.repository.ContentRepository.RenameTarget>>()
            for (sheet in sheets) {
                try {
                    contentRepo.renameLocal(sheet, oldSubject, oldSubTopic, cleanNew, renameSubTopic)
                        ?.let { done += sheet to it }
                } catch (e: Exception) {
                    android.util.Log.w("AdminRename", "local rename failed for $sheet: ${e.message}")
                }
            }

            if (done.isEmpty()) {
                // reference-টেবিলে id রিজলভ হয়নি (পুরনো/sync-না-হওয়া ডেটা) — আগের আচরণে fallback
                when (val r = adminRenameBoth(sheets, oldSubject, oldSubTopic, cleanNew, renameSubTopic)) {
                    is com.hanif.smartstudy.data.remote.ApiResult.Success -> {
                        cache.clearCache()
                        com.hanif.smartstudy.data.repository.ContentRepository.clearMemCache()
                        _state.update { it.copy(isRenaming = false,
                            renameMsg = "✅ ${r.data}টি প্রশ্নে $what \"$cleanNew\" এ পরিবর্তিত হয়েছে",
                            contentEditVersion = it.contentEditVersion + 1) }
                    }
                    is com.hanif.smartstudy.data.remote.ApiResult.Error ->
                        _state.update { it.copy(isRenaming = false, renameMsg = "❌ ${r.message}") }
                }
                return@launch
            }

            // UI সাথে সাথে নতুন নাম দেখাক (MainScreen: contentEditVersion → adminRefreshContent)
            // — Sheet-এর জন্য অপেক্ষা না করেই; spinner বন্ধ, কাজ ব্যাকগ্রাউন্ডে চলবে ──
            _state.update { it.copy(isRenaming = false,
                renameMsg = "✅ $what \"$cleanNew\" এ পরিবর্তিত হয়েছে",
                toast = "✏️ Rename হয়েছে",
                contentEditVersion = it.contentEditVersion + 1) }

            // ── ধাপ ২ (ব্যাকগ্রাউন্ড, UI ব্লক করে না): Sheet-এর reference-রো (id দিয়ে, ঠিক ১টা রো) ──
            // ব্যর্থ/অফলাইন হলে আর revert করা হয় না — নতুন নামই থাকে, pending queue-তে ঢুকে নেট ফিরলে
            // নিজে থেকে সেভ হয়ে যায়। আর rename-override (ContentRepository) থাকায় CDN-এর পুরনো
            // নাম দেরিতে এলেও আবার পুরনো নাম ফিরে আসে না। ──
            launch {
                val q = com.hanif.smartstudy.data.local.PendingQueue(getApplication())
                var failMsg: String? = null
                for ((sheet, target) in done) {
                    try {
                        if (!isReallyOnline()) {
                            q.enqueueAdminRenameReference(target.refType, target.id, cleanNew, target.oldName, sheet)
                            failMsg = "অফলাইন"
                            continue
                        }
                        when (val r = com.hanif.smartstudy.data.remote.GasContentService
                                .renameReferenceItem(target.refType, target.id, cleanNew)) {
                            is com.hanif.smartstudy.data.remote.ApiResult.Success -> {}
                            is com.hanif.smartstudy.data.remote.ApiResult.Error -> {
                                failMsg = r.message
                                q.enqueueAdminRenameReference(target.refType, target.id, cleanNew, target.oldName, sheet)
                            }
                        }
                    } catch (e: Exception) {
                        failMsg = e.message ?: "unknown"
                        try { q.enqueueAdminRenameReference(target.refType, target.id, cleanNew, target.oldName, sheet) } catch (_: Exception) { }
                    }
                }
                if (failMsg != null) loadPendingEdits()

                com.hanif.smartstudy.data.local.SyncHistoryStore(getApplication()).recordDirect(
                    type = "admin_rename",
                    summary = "$what: \"${if (renameSubTopic) oldSubTopic else oldSubject}\" → \"$cleanNew\"",
                    sheet = sheets.joinToString("+"), success = failMsg == null, reason = failMsg)
            }
        }
    }

    fun clearRenameMsg() { _state.update { it.copy(renameMsg = null) } }

    // ── Delete-ও rename এর মতোই dual-write: Sheet কনফিগার থাকলে প্রাইমারি ফলাফল,
    // Firebase শুধু best-effort মিরর ──
    // ── Phase 6 পূর্ণ কাটওভার — দেখো adminUpdateField-এর ওপরের নোট, একই কারণ প্রযোজ্য ──
    private suspend fun adminDeleteBySubjectBoth(
        sheets: List<String>, subject: String, subTopic: String, deleteSubTopic: Boolean
    ): com.hanif.smartstudy.data.remote.ApiResult<Int> {
        if (!com.hanif.smartstudy.data.remote.GasContentService.isConfigured()) {
            return com.hanif.smartstudy.data.remote.ApiResult.Error("Google Sheet কনফিগার করা নেই")
        }
        return when (val sheetResult = com.hanif.smartstudy.data.remote.GasContentService
                .deleteBySubjectOrTopic(sheets, subject, subTopic, deleteSubTopic)) {
            is com.hanif.smartstudy.data.remote.ApiResult.Success -> sheetResult
            is com.hanif.smartstudy.data.remote.ApiResult.Error -> com.hanif.smartstudy.data.remote.ApiResult.Error("Sheet: ${sheetResult.message}")
        }
    }

    // ── Admin: Subject/SubTopic-এর সব প্রশ্ন + নিজেই একসাথে ডিলিট (destructive — নিশ্চিত
    //    হয়ে কল করবে) ──
    // ── FIX ("সাবজেক্ট/টপিক Delete হচ্ছে না" বাগ): আগে এখানে সরাসরি
    // adminDeleteBySubjectBoth() (পুরো Sheet fetch + deleteByIds, network-heavy) কল করে
    // অপেক্ষা করা হতো, তারপর সফল হলে তবেই UI "ডিলিট হয়েছে" দেখাতো — GAS cold-start/বড়
    // Subject-এ এটা কয়েক সেকেন্ড-মিনিট লাগতে পারত বলে মনে হতো ডিলিট কাজই করছে না। আর
    // সফল হলেও শুধু প্রশ্ন-রো মুছত, Subject/Topic নিজেই (SubjectListScreen যেই Room
    // reference-টেবিল থেকে পড়ে) খালি অবস্থায় তালিকায় থেকে যেত। এখন adminEditQuestion/
    // adminDeleteQuestion-এর মতোই প্যাটার্ন: প্রথমে (network-এর আগেই) লোকাল সব জায়গা
    // (bulk cache + Room questions + Room reference টেবিল, তার আন্ডারের সব প্রশ্নসহ)
    // থেকে সরিয়ে সাথে সাথেই UI আপডেট দেখানো হয়, আসল Sheet delete সম্পূর্ণ ব্যাকগ্রাউন্ডে
    // চলে — ব্যর্থ/অফলাইন হলে pending queue-তে ঢুকে নেট ফিরলে auto sync হয়ে যাবে। ──
    fun adminDeleteSubjectOrTopic(
        sheets         : List<String>,
        subject        : String,
        subTopic       : String,
        deleteSubTopic : Boolean
    ) {
        if (!_state.value.isAdmin) return
        if (sheets.isEmpty() || subject.isBlank() || (deleteSubTopic && subTopic.isBlank())) return
        viewModelScope.launch {
            _state.update { it.copy(isDeletingSubject = true, deleteSubjectMsg = null) }
            val contentRepo = com.hanif.smartstudy.data.repository.ContentRepository(getApplication())
            val what = if (deleteSubTopic) "\"$subTopic\" অধ্যায়ের" else "\"$subject\" বিষয়ের"

            // sheet -> resolved subjectId/topicId (Room reference-টেবিলে পাওয়া গেলে) —
            // ব্যাকগ্রাউন্ড sync-এ Sheet-এর Subjects/Topics ট্যাব থেকেও একইভাবে ডিলিট করতে লাগবে
            val resolvedIds = mutableMapOf<String, String>()
            try {
                for (sheet in sheets) {
                    contentRepo.removeContentBySubjectAndPersist(sheet, subject, subTopic, deleteSubTopic)
                    try {
                        contentRepo.removeRoomQuestionsBySubject(sheet, subject, subTopic, deleteSubTopic)
                    } catch (e: Exception) {
                        android.util.Log.w("AdminDeleteSubject", "Room questions purge failed for $sheet (non-fatal): ${e.message}")
                    }
                    try {
                        contentRepo.removeRoomReferenceForSubjectOrTopic(sheet, subject, subTopic, deleteSubTopic)
                            ?.let { resolvedIds[sheet] = it }
                    } catch (e: Exception) {
                        android.util.Log.w("AdminDeleteSubject", "Room reference purge failed for $sheet (non-fatal): ${e.message}")
                    }
                }
                _state.update { it.copy(isDeletingSubject = false,
                    deleteSubjectMsg = "✅ $what সব প্রশ্ন মুছে ফেলা হয়েছে",
                    toast = "🗑️ $what সব প্রশ্ন মুছে ফেলা হয়েছে",
                    contentEditVersion = it.contentEditVersion + 1) }
                android.util.Log.i("AdminDeleteSubject", "Instant local delete done: $sheets/$subject/$subTopic")
            } catch (e: Exception) {
                android.util.Log.e("AdminDeleteSubject", "Instant local delete FAILED: ${e.message}", e)
                _state.update { it.copy(isDeletingSubject = false,
                    deleteSubjectMsg = "❌ ডিলিট ব্যর্থ হয়েছে: ${e.message ?: "unknown error"}") }
                return@launch
            }

            // ── Background sync (silent) — UI ইতিমধ্যে আপডেট দেখিয়ে দিয়েছে, তাই এখানে
            // ব্যর্থ হলেও শুধু pending queue-তে ফেলে রাখাই যথেষ্ট, UI ব্লক করার দরকার নেই। ──
            launch {
                val q = com.hanif.smartstudy.data.local.PendingQueue(getApplication())
                try {
                    val cm = getApplication<android.app.Application>()
                        .getSystemService(android.content.Context.CONNECTIVITY_SERVICE)
                            as android.net.ConnectivityManager
                    val isOnline = isReallyOnline()
                    android.util.Log.d("AdminDeleteSubject", "background sync: isOnline=$isOnline")

                    if (isOnline) {
                        when (val r = adminDeleteBySubjectBoth(sheets, subject, subTopic, deleteSubTopic)) {
                            is com.hanif.smartstudy.data.remote.ApiResult.Success -> {
                                android.util.Log.i("AdminDeleteSubject", "Background sheet delete SUCCESS: $sheets/$subject/$subTopic (${r.data} প্রশ্ন)")
                                com.hanif.smartstudy.data.local.SyncHistoryStore(getApplication()).recordDirect(
                                    type = "admin_delete_subject_topic",
                                    summary = if (deleteSubTopic && subTopic.isNotBlank()) "\"$subject\" › \"$subTopic\" (পুরো অধ্যায়)" else "\"$subject\" (পুরো বিষয়)",
                                    sheet = sheets.joinToString("+"), success = true)
                                // deleteByIds শুধু প্রশ্ন-রো মোছে, Subjects/Topics ট্যাব স্পর্শ করে
                                // না — তাই আলাদা করে (id-ম্যাচ, নিরাপদ) সেই এন্ট্রিও ডিলিট করা হলো
                                val refType = if (deleteSubTopic) "topics" else "subjects"
                                resolvedIds.values.toSet().forEach { rid ->
                                    when (val rr = com.hanif.smartstudy.data.remote.GasContentService.deleteReferenceItem(refType, rid)) {
                                        is com.hanif.smartstudy.data.remote.ApiResult.Success ->
                                            android.util.Log.i("AdminDeleteSubject", "Reference item deleted: $refType/$rid")
                                        is com.hanif.smartstudy.data.remote.ApiResult.Error ->
                                            android.util.Log.w("AdminDeleteSubject", "Reference item delete failed: ${rr.message}")
                                    }
                                }
                                cache.clearCache()
                                com.hanif.smartstudy.data.repository.ContentRepository.clearMemCache()
                                // Room reference টেবিল (Subjects/Topics/SubTopics) জোর করে আবার
                                // sync — যাতে অন্য কোনো ডিভাইস/সেশনেও নিশ্চিতভাবে হালনাগাদ দেখায়
                                contentRepo.syncReferenceData(force = true)
                            }
                            is com.hanif.smartstudy.data.remote.ApiResult.Error -> {
                                android.util.Log.e("AdminDeleteSubject", "Background sheet delete FAILED: ${r.message} — queueing")
                                q.enqueueAdminDeleteSubjectTopic(sheets, subject, subTopic, deleteSubTopic, resolvedIds)
                                loadPendingEdits()
                            }
                        }
                    } else {
                        q.enqueueAdminDeleteSubjectTopic(sheets, subject, subTopic, deleteSubTopic, resolvedIds)
                        loadPendingEdits()
                        android.util.Log.d("AdminDeleteSubject", "OFFLINE — enqueued for later sync")
                    }
                } catch (e: Exception) {
                    android.util.Log.e("AdminDeleteSubject", "EXCEPTION in background sync: ${e.message}", e)
                    try {
                        q.enqueueAdminDeleteSubjectTopic(sheets, subject, subTopic, deleteSubTopic, resolvedIds)
                        loadPendingEdits()
                    } catch (e2: Exception) {
                        android.util.Log.e("AdminDeleteSubject", "QUEUE ALSO FAILED: ${e2.message}", e2)
                    }
                }
            }
        }
    }

    fun clearDeleteSubjectMsg() { _state.update { it.copy(deleteSubjectMsg = null) } }

    fun clearMoveContentMsg() { _state.update { it.copy(moveContentMsg = null) } }

    // ═════════════════════════════════════════════════════════════════════════
    // Admin "Move" (ফাইল ম্যানেজারের মতো) — adminDeleteSubjectOrTopic-এর মতোই instant-
    // then-background প্যাটার্ন: নেটওয়ার্কের আগেই লোকাল সব জায়গা (bulk cache + Room
    // questions + Room reference টেবিল) থেকে move হয়ে যায়, আসল Sheet sync ব্যাকগ্রাউন্ডে
    // চলে — ব্যর্থ/অফলাইন হলে pending queue-তে ঢুকে নেট ফিরলে auto sync হয়ে যাবে।
    // ═════════════════════════════════════════════════════════════════════════

    /** এক বা একাধিক প্রশ্ন (ids) অন্য Subject/Topic-এ move করে। destination Topic
     *  আগে থেকে থাকতেই হবে (নতুন Topic বানাতে হলে আগে সেটা বানাতে হবে)। প্রশ্নের
     *  নিজের id অপরিবর্তিত থাকে (তাই bookmark/quiz-history/Exam_Appearances ভাঙে না)। */
    fun adminMoveQuestions(
        sheet          : String,
        ids            : List<String>,
        newSubjectName : String,
        newSubTopicName: String
    ) {
        if (!_state.value.isAdmin) return
        if (ids.isEmpty() || newSubjectName.isBlank() || newSubTopicName.isBlank()) return
        // ── QBank-এ "Move" = Quiz-এ কপি (QBank-এর প্রশ্ন একই জায়গায় থাকে, লুকায় না) ──
        if (sheet.equals("QBank", ignoreCase = true)) {
            // ── "আনমুভ টপিক ফিল্টার": এই প্রশ্নগুলোর QBank টপিক এখন থেকে "মুভ হয়েছে" (সাথে সাথে) ──
            viewModelScope.launch {
                try {
                    val tids = com.hanif.smartstudy.data.repository.ContentRepository(getApplication())
                        .qbankTopicIdsOfQuestions(ids)
                    com.hanif.smartstudy.util.QBankMovedStore.markMoved(getApplication(), tids)
                } catch (e: Exception) {
                    android.util.Log.w("AdminQBankCopy", "mark moved failed (non-fatal): ${e.message}")
                }
            }
            // ── কার্ডে/ডায়ালগে স্থায়ী ✅ মার্ক: কোন প্রশ্ন Quiz-এর কোন Subject › Topic-এ গেছে ──
            com.hanif.smartstudy.util.QuizMovedMarkStore.markQuestions(getApplication(), ids, newSubjectName, newSubTopicName)
            adminCopyQBankToQuiz(ids, newSubjectName, newSubTopicName)
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(isMovingContent = true, moveContentMsg = null) }
            val contentRepo = com.hanif.smartstudy.data.repository.ContentRepository(getApplication())

            // ── destination নাম থেকে subjectId রিজলভ ──
            // FIX (\"Move-এর সময় নতুন টপিক/সাবজেক্ট বানালে instant দেখাচ্ছিল না\"): আগে নতুন Subject
            // হলে এখানেই GAS-এর জন্য নেটওয়ার্কে অপেক্ষা করতে হতো (অফলাইনে তো একেবারেই হতো না),
            // আর পুরো bulk-cache JSON patch শেষ হওয়ার পরই UI আপডেট হতো। এখন নতুন Subject-ও
            // Topic-এর মতোই অস্থায়ী লোকাল id (\"-localS...\") দিয়ে সাথে সাথে Room-এ বসে, Room-এ
            // move হয়ে UI তখনই আপডেট হয়; GAS-এ আসল id বানানো, bulk-cache patch সব ব্যাকগ্রাউন্ডে। ──
            var newSubjectId = contentRepo.resolveSubjectId(sheet, newSubjectName)
            var isNewSubject = false
            var localTempSubjectId: String? = null
            if (newSubjectId == null) {
                isNewSubject = true
                localTempSubjectId = "-localS" + System.currentTimeMillis().toString(36) +
                        (0..5).map { "abcdefghijklmnopqrstuvwxyz0123456789".random() }.joinToString("")
                try {
                    contentRepo.addRoomSubjectLocal(localTempSubjectId, newSubjectName, sheet)
                } catch (e: Exception) {
                    android.util.Log.w("AdminMove", "Local temp subject insert failed (non-fatal): ${e.message}")
                }
                newSubjectId = localTempSubjectId
            }
            val newSubjectId2: String = newSubjectId ?: localTempSubjectId ?: return@launch

            // ── destination Topic না থাকলে — এরর না দিয়ে সাথে সাথেই নতুন বানানো হয়
            // (প্রথমে \"-localT...\" দিয়ে instant local reference-এ যোগ, ব্যাকগ্রাউন্ডে GAS-এর
            // addReferenceItem দেওয়া আসল id দিয়ে replace) ──
            var newTopicId = if (isNewSubject) null else contentRepo.resolveTopicId(newSubjectId2, newSubTopicName)
            var isNewTopic = false
            var localTempTopicId: String? = null
            if (newTopicId == null) {
                isNewTopic = true
                localTempTopicId = "-localT" + System.currentTimeMillis().toString(36) +
                        (0..5).map { "abcdefghijklmnopqrstuvwxyz0123456789".random() }.joinToString("")
                try {
                    contentRepo.addRoomTopicLocal(localTempTopicId, newSubjectId2, newSubTopicName)
                } catch (e: Exception) {
                    android.util.Log.w("AdminMove", "Local temp topic insert failed (non-fatal): ${e.message}")
                }
                newTopicId = localTempTopicId
            }
            val finalNewTopicId = newTopicId

            // ── সোর্স টপিকের কাউন্ট রিয়েল-টাইম আপডেটের জন্য move-এর *আগে* oldTopicId রিজলভ ──
            val oldTopicId = try {
                val adminTag = session.getAdminAudienceTag()
                val sourceItems = contentRepo.getRoomQuestionsByIds(sheet, ids, adminTag)
                val firstSource = sourceItems.firstOrNull()
                if (firstSource != null) {
                    val oldSubjectId = contentRepo.resolveSubjectId(sheet, firstSource.subject)
                    oldSubjectId?.let { contentRepo.resolveTopicId(it, firstSource.subTopic) }
                } else null
            } catch (e: Exception) {
                android.util.Log.w("AdminMove", "oldTopicId resolve failed (non-fatal, source rowCount won't live-refresh): ${e.message}")
                null
            }

            try {
                // ── আগে Room-এ move (UI এটাই পড়ে) → সাথে সাথে UI আপডেট। bulk-cache patch পরে, ব্যাকগ্রাউন্ডে ──
                try {
                    contentRepo.moveRoomQuestionsByIds(sheet, ids, newSubjectName, newSubTopicName, newSubjectId2, finalNewTopicId, oldTopicId)
                } catch (e: Exception) {
                    android.util.Log.w("AdminMove", "Room questions move failed (non-fatal): ${e.message}")
                }
                val newTopicNote = if (isNewTopic) " (নতুন ${if (isNewSubject) "Subject ও " else ""}Topic তৈরি হয়েছে)" else ""
                _state.update { it.copy(isMovingContent = false,
                    moveContentMsg = "✅ ${ids.size}টি প্রশ্ন \"$newSubjectName\" › \"$newSubTopicName\"-এ সরানো হয়েছে$newTopicNote",
                    toast = "📦 ${ids.size}টি প্রশ্ন সরানো হয়েছে",
                    contentEditVersion = it.contentEditVersion + 1) }
                android.util.Log.i("AdminMove", "Instant local move done: $sheet/${ids.size} → $newSubjectName/$newSubTopicName")
            } catch (e: Exception) {
                android.util.Log.e("AdminMove", "Instant local move FAILED: ${e.message}", e)
                _state.update { it.copy(isMovingContent = false, moveContentMsg = "❌ Move ব্যর্থ হয়েছে: ${e.message ?: "unknown error"}") }
                return@launch
            }

            launch {
                // bulk-cache patch (পুরনো JSON cache) — UI-এর পথের বাইরে, ব্যর্থ হলেও Room ঠিক থাকে
                try {
                    contentRepo.patchContentBulkAndPersist(sheet, ids.toSet(), mapOf("subject" to newSubjectName, "sub_topic" to newSubTopicName))
                } catch (e: Exception) {
                    android.util.Log.w("AdminMove", "Bulk-cache patch failed (non-fatal): ${e.message}")
                }
                val q = com.hanif.smartstudy.data.local.PendingQueue(getApplication())
                try {
                    if (isReallyOnline()) {
                        // নতুন Subject/Topic থাকলে আগে GAS থেকে আসল id বানিয়ে Room-এও বদলে নেওয়া হয়
                        val realIds = contentRepo.resolveMoveTargets(
                            sheet, newSubjectName, newSubjectId2, newSubTopicName, finalNewTopicId,
                            createSubject = isNewSubject, createTopic = isNewTopic)
                        when (realIds) {
                            is com.hanif.smartstudy.data.remote.ApiResult.Error -> {
                                android.util.Log.e("AdminMove", "target create FAILED: ${realIds.message} — queueing")
                                q.enqueueAdminMoveQuestions(sheet, ids, newSubjectName, newSubjectId2, newSubTopicName,
                                    finalNewTopicId, createIfMissing = isNewTopic, createSubjectIfMissing = isNewSubject)
                                loadPendingEdits()
                            }
                            is com.hanif.smartstudy.data.remote.ApiResult.Success -> {
                                val (realSubjectId, realTopicId) = realIds.data
                                when (val r = com.hanif.smartstudy.data.remote.GasContentService
                                    .moveQuestions(sheet, ids, newSubjectName, realSubjectId, newSubTopicName, realTopicId)) {
                                    is com.hanif.smartstudy.data.remote.ApiResult.Success -> {
                                        android.util.Log.i("AdminMove", "Background sheet move SUCCESS: ${r.data}টি প্রশ্ন")
                                        com.hanif.smartstudy.data.local.SyncHistoryStore(getApplication()).recordDirect(
                                            type = "admin_move_questions",
                                            summary = "${ids.size}টি প্রশ্ন → \"$newSubjectName\" › \"$newSubTopicName\"",
                                            sheet = sheet, success = true)
                                    }
                                    is com.hanif.smartstudy.data.remote.ApiResult.Error -> {
                                        android.util.Log.e("AdminMove", "Background sheet move FAILED: ${r.message} — queueing")
                                        q.enqueueAdminMoveQuestions(sheet, ids, newSubjectName, realSubjectId, newSubTopicName, realTopicId)
                                        loadPendingEdits()
                                    }
                                }
                            }
                        }
                    } else {
                        q.enqueueAdminMoveQuestions(sheet, ids, newSubjectName, newSubjectId2, newSubTopicName, finalNewTopicId,
                            createIfMissing = isNewTopic, createSubjectIfMissing = isNewSubject)
                        loadPendingEdits()
                    }
                } catch (e: Exception) {
                    android.util.Log.e("AdminMove", "EXCEPTION in background sync: ${e.message}", e)
                    try {
                        q.enqueueAdminMoveQuestions(sheet, ids, newSubjectName, newSubjectId2, newSubTopicName, finalNewTopicId,
                            createIfMissing = isNewTopic, createSubjectIfMissing = isNewSubject)
                        loadPendingEdits()
                    } catch (e2: Exception) {
                        android.util.Log.e("AdminMove", "QUEUE ALSO FAILED: ${e2.message}", e2)
                    }
                }
            }
        }
    }

    /**
     * ── শুধু QBank-এর জন্য: "Move" মানে Quiz-এ কপি ──
     * • QBank-এর প্রশ্ন (Room/cache/Sheet) কিছুই বদলায় না, লিস্ট থেকে হাইডও হয় না —
     *   বাল্ক আপলোডের সময় দেওয়া Subject/Topic শুধু ফরম্যাট মেলানোর জন্য, সেটা যেমন আছে থাকে।
     * • শুধু MCQ প্রশ্ন Quiz-এ, Admin-এর বেছে-দেওয়া Subject/Topic-এ যায় (নতুন হলে তৈরি হয়)।
     * • Quiz-এ একই প্রশ্ন আগে থেকে থাকলে GAS সেটা স্কিপ করে।
     * • অফলাইন/ব্যর্থ হলে আগের মতোই pending queue-তে যায় (sheet="QBank"), নেট এলে
     *   SyncWorker একই GAS action চালায়।
     */
    private fun adminCopyQBankToQuiz(ids: List<String>, newSubjectName: String, newSubTopicName: String) {
        viewModelScope.launch {
            _state.update { it.copy(isMovingContent = true, moveContentMsg = null) }
            val contentRepo = com.hanif.smartstudy.data.repository.ContentRepository(getApplication())
            val q = com.hanif.smartstudy.data.local.PendingQueue(getApplication())

            // destination হবে Quiz-এর Subject/Topic — থাকলে সেটাই, না থাকলে GAS-এ তৈরি হবে
            val existingSid = contentRepo.resolveSubjectId("Quiz", newSubjectName)?.takeIf { !it.startsWith("-local") }
            val existingTid = existingSid
                ?.let { contentRepo.resolveTopicId(it, newSubTopicName) }
                ?.takeIf { !it.startsWith("-local") }
            val isNewSubject = existingSid == null
            val isNewTopic = existingTid == null
            val sidArg = existingSid ?: ""
            val tidArg = existingTid ?: ""

            suspend fun queueIt(reason: String) {
                q.enqueueAdminMoveQuestions("QBank", ids, newSubjectName, sidArg, newSubTopicName, tidArg,
                    createIfMissing = isNewTopic, createSubjectIfMissing = isNewSubject)
                loadPendingEdits()
                _state.update { it.copy(isMovingContent = false,
                    moveContentMsg = "📴 $reason — ${ids.size}টি প্রশ্ন নেট ফিরলে Quiz-এ \"$newSubjectName\" › \"$newSubTopicName\"-এ কপি হবে",
                    toast = "⏳ Quiz-এ কপি অপেক্ষমাণ") }
            }

            try {
                if (!isReallyOnline()) { queueIt("অফলাইন"); return@launch }
                when (val t = contentRepo.resolveMoveTargets(
                    "Quiz", newSubjectName, sidArg, newSubTopicName, tidArg,
                    createSubject = isNewSubject, createTopic = isNewTopic)) {
                    is com.hanif.smartstudy.data.remote.ApiResult.Error -> {
                        android.util.Log.e("AdminQBankCopy", "target create FAILED: ${t.message} — queueing")
                        queueIt("Subject/Topic তৈরি ব্যর্থ")
                    }
                    is com.hanif.smartstudy.data.remote.ApiResult.Success -> {
                        val (realSid, realTid) = t.data
                        when (val r = com.hanif.smartstudy.data.remote.GasContentService
                            .copyQBankToQuiz(ids, newSubjectName, realSid, newSubTopicName, realTid)) {
                            is com.hanif.smartstudy.data.remote.ApiResult.Success -> {
                                val c = r.data
                                val skipNote = buildString {
                                    if (c.skippedDuplicate > 0) append(" • ${c.skippedDuplicate}টি Quiz-এ আগে থেকেই আছে")
                                    if (c.skippedNonMcq > 0) append(" • ${c.skippedNonMcq}টি MCQ নয়")
                                }
                                _state.update { it.copy(isMovingContent = false,
                                    moveContentMsg = "✅ ${c.copied}টি MCQ Quiz-এ \"$newSubjectName\" › \"$newSubTopicName\"-এ যোগ হয়েছে$skipNote",
                                    toast = "📦 Quiz-এ ${c.copied}টি যোগ হয়েছে" +
                                            (if (c.skippedDuplicate > 0) " (${c.skippedDuplicate}টি আগেই ছিল)" else "")) }
                                com.hanif.smartstudy.data.local.SyncHistoryStore(getApplication()).recordDirect(
                                    type = "admin_move_questions",
                                    summary = "QBank→Quiz: ${c.copied}টি কপি → \"$newSubjectName\" › \"$newSubTopicName\"$skipNote",
                                    sheet = "QBank", success = true)
                            }
                            is com.hanif.smartstudy.data.remote.ApiResult.Error -> {
                                android.util.Log.e("AdminQBankCopy", "GAS copy FAILED: ${r.message} — queueing")
                                q.enqueueAdminMoveQuestions("QBank", ids, newSubjectName, realSid, newSubTopicName, realTid)
                                loadPendingEdits()
                                _state.update { it.copy(isMovingContent = false,
                                    moveContentMsg = "⚠️ Quiz-এ কপি এখন হয়নি (${r.message}) — পরে নিজে থেকে আবার চেষ্টা হবে") }
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                android.util.Log.e("AdminQBankCopy", "EXCEPTION: ${e.message}", e)
                try { queueIt("সমস্যা হয়েছে") } catch (_: Exception) {
                    _state.update { it.copy(isMovingContent = false, moveContentMsg = "❌ Quiz-এ কপি ব্যর্থ: ${e.message ?: "unknown"}") }
                }
            }
        }
    }

    /**
     * ── শুধু QBank: "মার্জ টু" — একটা QBank টপিকের সব MCQ একবারে Quiz-এর বেছে-নেওয়া Subject › Topic-এ
     * যোগ হয় (গন্তব্যে একই প্রশ্ন আগে থাকলে GAS স্কিপ করে — ডুপ্লিকেট হয় না)। ──
     * • QBank-এর কোনো প্রশ্ন সরে না/মুছে না/লুকায় না — যেখানে ছিল সেখানেই থাকে।
     * • টপিকটা সাথে সাথে "মুভ হয়েছে" মার্ক হয় (আনমুভ ফিল্টার থেকে বেরিয়ে যায়)।
     * • বড় টপিকে URL লম্বা না হয় বলে ১০০টা করে ব্যাচে যায়; যে ব্যাচ ব্যর্থ/অফলাইন, সেটা
     *   pending queue-তে থাকে — নেট ফিরলে নিজে থেকে হয়ে যায়।
     */
    fun adminMergeQBankTopicToQuiz(
        topicId        : String,
        topicLabel     : String,
        newSubjectName : String,
        newSubTopicName: String
    ) {
        if (!_state.value.isAdmin) return
        if (topicId.isBlank() || newSubjectName.isBlank() || newSubTopicName.isBlank()) return
        viewModelScope.launch {
            _state.update { it.copy(isMovingContent = true, moveContentMsg = null) }
            val contentRepo = com.hanif.smartstudy.data.repository.ContentRepository(getApplication())
            val q = com.hanif.smartstudy.data.local.PendingQueue(getApplication())

            val ids = try { contentRepo.fetchQBankTopicQuestionIds(topicId) } catch (e: Exception) { emptyList() }
            if (ids.isEmpty()) {
                _state.update { it.copy(isMovingContent = false,
                    moveContentMsg = "❌ \"$topicLabel\"-এর প্রশ্ন আনা যায়নি — নেট চেক করে আবার চেষ্টা করুন") }
                return@launch
            }

            // টপিকটা সাথে সাথে "মুভ হয়েছে" — UI-তে আনমুভ ফিল্টার থেকে তখনই সরে যায়
            com.hanif.smartstudy.util.QBankMovedStore.markMoved(getApplication(), listOf(topicId))
            com.hanif.smartstudy.util.QuizMovedMarkStore.markQuestions(getApplication(), ids, newSubjectName, newSubTopicName)

            val existingSid = contentRepo.resolveSubjectId("Quiz", newSubjectName)?.takeIf { !it.startsWith("-local") }
            val existingTid = existingSid
                ?.let { contentRepo.resolveTopicId(it, newSubTopicName) }
                ?.takeIf { !it.startsWith("-local") }
            val isNewSubject = existingSid == null
            val isNewTopic = existingTid == null
            val chunks = ids.chunked(100)

            suspend fun queueChunks(list: List<List<String>>, sid: String, tid: String, createT: Boolean, createS: Boolean, reason: String) {
                list.forEach { part ->
                    q.enqueueAdminMoveQuestions("QBank", part, newSubjectName, sid, newSubTopicName, tid,
                        createIfMissing = createT, createSubjectIfMissing = createS)
                }
                loadPendingEdits()
                _state.update { it.copy(isMovingContent = false,
                    moveContentMsg = "📴 $reason — \"$topicLabel\"-এর ${ids.size}টি প্রশ্ন নেট ফিরলে Quiz-এ \"$newSubjectName\" › \"$newSubTopicName\"-এ যোগ হবে",
                    toast = "⏳ Quiz-এ মার্জ অপেক্ষমাণ") }
            }

            try {
                if (!isReallyOnline()) {
                    queueChunks(chunks, existingSid ?: "", existingTid ?: "", isNewTopic, isNewSubject, "অফলাইন")
                    return@launch
                }
                when (val t = contentRepo.resolveMoveTargets(
                    "Quiz", newSubjectName, existingSid ?: "", newSubTopicName, existingTid ?: "",
                    createSubject = isNewSubject, createTopic = isNewTopic)) {
                    is com.hanif.smartstudy.data.remote.ApiResult.Error -> {
                        queueChunks(chunks, existingSid ?: "", existingTid ?: "", isNewTopic, isNewSubject, "Subject/Topic তৈরি ব্যর্থ")
                    }
                    is com.hanif.smartstudy.data.remote.ApiResult.Success -> {
                        val (realSid, realTid) = t.data
                        var copied = 0; var dup = 0; var nonMcq = 0
                        val failed = ArrayList<List<String>>()
                        for (part in chunks) {
                            when (val r = com.hanif.smartstudy.data.remote.GasContentService
                                .copyQBankToQuiz(part, newSubjectName, realSid, newSubTopicName, realTid)) {
                                is com.hanif.smartstudy.data.remote.ApiResult.Success -> {
                                    copied += r.data.copied; dup += r.data.skippedDuplicate; nonMcq += r.data.skippedNonMcq
                                }
                                is com.hanif.smartstudy.data.remote.ApiResult.Error -> failed += part
                            }
                        }
                        failed.forEach { part ->
                            q.enqueueAdminMoveQuestions("QBank", part, newSubjectName, realSid, newSubTopicName, realTid)
                        }
                        if (failed.isNotEmpty()) loadPendingEdits()
                        val note = buildString {
                            if (dup > 0) append(" • ${dup}টি Quiz-এ আগে থেকেই আছে")
                            if (nonMcq > 0) append(" • ${nonMcq}টি MCQ নয়")
                            if (failed.isNotEmpty()) append(" • ${failed.sumOf { it.size }}টি পরে নিজে থেকে হবে")
                        }
                        _state.update { it.copy(isMovingContent = false,
                            moveContentMsg = "✅ \"$topicLabel\" → ${copied}টি MCQ Quiz-এ \"$newSubjectName\" › \"$newSubTopicName\"-এ যোগ হয়েছে$note",
                            toast = "🔀 \"$topicLabel\" মার্জ হয়েছে (${copied}টি যোগ)") }
                        com.hanif.smartstudy.data.local.SyncHistoryStore(getApplication()).recordDirect(
                            type = "admin_move_questions",
                            summary = "QBank টপিক \"$topicLabel\" → Quiz: ${copied}টি কপি → \"$newSubjectName\" › \"$newSubTopicName\"$note",
                            sheet = "QBank", success = failed.isEmpty())
                    }
                }
            } catch (e: Exception) {
                android.util.Log.e("AdminQBankMerge", "EXCEPTION: ${e.message}", e)
                try { queueChunks(chunks, existingSid ?: "", existingTid ?: "", isNewTopic, isNewSubject, "সমস্যা হয়েছে") } catch (_: Exception) {
                    _state.update { it.copy(isMovingContent = false, moveContentMsg = "❌ মার্জ ব্যর্থ: ${e.message ?: "unknown"}") }
                }
            }
        }
    }

    /** একটা পুরো Topic (তার আন্ডারের সব প্রশ্নসহ) অন্য Subject-এ move করে। destination
     *  Subject-এ same নামের (newSubTopicName) Topic আগে থেকে থাকলে auto-merge হয়ে যায়
     *  (topic_id-ও সেই existing id-তে বদলে যায়) — নাহলে topic_id অপরিবর্তিত রেখে শুধু
     *  reparent হয়। */
    fun adminMoveTopic(
        sheet          : String,
        oldSubject     : String,
        oldSubTopic    : String,
        newSubjectName : String,
        newSubTopicName: String = oldSubTopic
    ) {
        if (!_state.value.isAdmin) return
        if (oldSubject.isBlank() || oldSubTopic.isBlank() || newSubjectName.isBlank() || newSubTopicName.isBlank()) return
        viewModelScope.launch {
            _state.update { it.copy(isMovingContent = true, moveContentMsg = null) }
            val contentRepo = com.hanif.smartstudy.data.repository.ContentRepository(getApplication())

            // ── সোর্স Topic-এর topicId রিজলভ (Room reference-টেবিল থেকে) ──
            val oldSubjectId = contentRepo.resolveSubjectId(sheet, oldSubject)
            val topicId = oldSubjectId?.let { contentRepo.resolveTopicId(it, oldSubTopic) }
            if (topicId == null) {
                _state.update { it.copy(isMovingContent = false, moveContentMsg = "❌ \"$oldSubject\" › \"$oldSubTopic\" রিজলভ করা যায়নি — একবার রিফ্রেশ করে আবার চেষ্টা করুন") }
                return@launch
            }
            // ── destination Subject রিজলভ, আর same নামের Topic থাকলে auto-merge target ──
            val newSubjectId = contentRepo.resolveSubjectId(sheet, newSubjectName)
            if (newSubjectId == null) {
                _state.update { it.copy(isMovingContent = false, moveContentMsg = "❌ \"$newSubjectName\" নামে কোনো Subject পাওয়া যায়নি") }
                return@launch
            }
            if (newSubjectId == oldSubjectId && newSubTopicName.trim().equals(oldSubTopic.trim(), ignoreCase = true)) {
                _state.update { it.copy(isMovingContent = false, moveContentMsg = "ℹ️ এটা এখন যেখানে আছে, সেখানেই আছে — কিছু বদলায়নি") }
                return@launch
            }
            val mergeTopicId = contentRepo.resolveTopicId(newSubjectId, newSubTopicName)
                ?.takeIf { it != topicId }   // নিজের সাথে merge না — নিরাপত্তা check

            val effectiveTopicId = mergeTopicId ?: topicId
            try {
                contentRepo.moveContentByTopicAndPersist(sheet, oldSubject, oldSubTopic, newSubjectName, newSubTopicName)
                try {
                    contentRepo.moveRoomQuestionsByTopic(sheet, topicId, newSubjectName, newSubTopicName, newSubjectId, effectiveTopicId)
                } catch (e: Exception) {
                    android.util.Log.w("AdminMove", "Room questions move (topic) failed (non-fatal): ${e.message}")
                }
                try {
                    contentRepo.moveRoomTopicReference(topicId, newSubjectId, mergeTopicId, sheet)
                } catch (e: Exception) {
                    android.util.Log.w("AdminMove", "Room topic reference move failed (non-fatal): ${e.message}")
                }
                val mergeNote = if (mergeTopicId != null) " (একই নামের Topic-এর সাথে merge)" else ""
                _state.update { it.copy(isMovingContent = false,
                    moveContentMsg = "✅ \"$oldSubTopic\" অধ্যায় \"$newSubjectName\"-এ সরানো হয়েছে$mergeNote",
                    toast = "📦 \"$oldSubTopic\" অধ্যায় সরানো হয়েছে",
                    contentEditVersion = it.contentEditVersion + 1) }
                android.util.Log.i("AdminMove", "Instant local topic move done: $topicId → $newSubjectName/$newSubTopicName")
            } catch (e: Exception) {
                android.util.Log.e("AdminMove", "Instant local topic move FAILED: ${e.message}", e)
                _state.update { it.copy(isMovingContent = false, moveContentMsg = "❌ Move ব্যর্থ হয়েছে: ${e.message ?: "unknown error"}") }
                return@launch
            }

            launch {
                val q = com.hanif.smartstudy.data.local.PendingQueue(getApplication())
                try {
                    val cm = getApplication<android.app.Application>()
                        .getSystemService(android.content.Context.CONNECTIVITY_SERVICE)
                            as android.net.ConnectivityManager
                    val isOnline = isReallyOnline()

                    if (isOnline) {
                        when (val r = com.hanif.smartstudy.data.remote.GasContentService
                            .moveTopic(topicId, newSubjectId, newSubjectName, newSubTopicName, mergeTopicId)) {
                            is com.hanif.smartstudy.data.remote.ApiResult.Success -> {
                                android.util.Log.i("AdminMove", "Background sheet topic-move SUCCESS: ${r.data}টি প্রশ্ন")
                                com.hanif.smartstudy.data.local.SyncHistoryStore(getApplication()).recordDirect(
                                    type = "admin_move_topic",
                                    summary = "\"$newSubTopicName\" অধ্যায় → \"$newSubjectName\"" + (if (mergeTopicId != null) " (merge)" else ""),
                                    sheet = sheet, success = true)
                            }
                            is com.hanif.smartstudy.data.remote.ApiResult.Error -> {
                                android.util.Log.e("AdminMove", "Background sheet topic-move FAILED: ${r.message} — queueing")
                                q.enqueueAdminMoveTopic(topicId, newSubjectId, newSubjectName, newSubTopicName, mergeTopicId)
                                loadPendingEdits()
                            }
                        }
                    } else {
                        q.enqueueAdminMoveTopic(topicId, newSubjectId, newSubjectName, newSubTopicName, mergeTopicId)
                        loadPendingEdits()
                    }
                } catch (e: Exception) {
                    android.util.Log.e("AdminMove", "EXCEPTION in background sync: ${e.message}", e)
                    try {
                        q.enqueueAdminMoveTopic(topicId, newSubjectId, newSubjectName, newSubTopicName, mergeTopicId)
                        loadPendingEdits()
                    } catch (e2: Exception) {
                        android.util.Log.e("AdminMove", "QUEUE ALSO FAILED: ${e2.message}", e2)
                    }
                }
            }
        }
    }

    // ═════════════════════════════════════════════════════════════════════════
    // 🔀 Admin "Merge To"
    //  • অধ্যায় (Topic): adminMoveTopic-এর merge পথ — target অধ্যায়ের নামেই move হয়, তাই
    //    GAS/Room আগে থেকেই একই নামের Topic-এর সাথে merge করে আর source Topic মুছে ফেলে।
    //  • বিষয় (Subject): source-এর প্রতিটা অধ্যায় target বিষয়ে move/merge, তারপর source বিষয় মুছে যায়।
    //    একাধিক ধাপ বলে সার্ভার-আগে (server-first) চলে; অফলাইনে শুরুই হয় না, মাঝপথে ব্যর্থ হলে
    //    আবার চালালে বাকিটুকু সম্পন্ন হয় (যা সরেছে তা আর source-এ নেই)।
    // ═════════════════════════════════════════════════════════════════════════
    fun adminMergeSubTopic(sheet: String, subject: String, oldSubTopic: String, targetSubject: String, targetTopic: String) {
        if (!_state.value.isAdmin) return
        if (subject.isBlank() || oldSubTopic.isBlank() || targetSubject.isBlank() || targetTopic.isBlank()) return
        if (subject.trim().equals(targetSubject.trim(), true) && oldSubTopic.trim().equals(targetTopic.trim(), true)) {
            _state.update { it.copy(moveContentMsg = "ℹ️ নিজের সাথে নিজেকে মার্জ করা যায় না") }
            return
        }
        adminMoveTopic(sheet, subject, oldSubTopic, targetSubject, targetTopic)
    }

    fun adminMergeSubject(sheet: String, sourceSubject: String, targetSubject: String) {
        if (!_state.value.isAdmin) return
        if (sourceSubject.isBlank() || targetSubject.isBlank()) return
        if (sourceSubject.trim().equals(targetSubject.trim(), true)) {
            _state.update { it.copy(moveContentMsg = "ℹ️ নিজের সাথে নিজেকে মার্জ করা যায় না") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(isMovingContent = true, moveContentMsg = null) }
            fun fail(msg: String) {
                _state.update { it.copy(isMovingContent = false, moveContentMsg = msg, toast = msg,
                    contentEditVersion = it.contentEditVersion + 1) }
            }
            val repo = com.hanif.smartstudy.data.repository.ContentRepository(getApplication())
            try {
                if (!isReallyOnline()) { fail("❌ বিষয় মার্জ করতে ইন্টারনেট লাগবে — নেট থাকা অবস্থায় আবার চেষ্টা করুন"); return@launch }
                val srcId = repo.resolveSubjectId(sheet, sourceSubject)
                val dstId = repo.resolveSubjectId(sheet, targetSubject)
                if (srcId == null || dstId == null) {
                    fail("❌ \"$sourceSubject\" বা \"$targetSubject\" রিজলভ করা যায়নি — একবার রিফ্রেশ করে আবার চেষ্টা করুন"); return@launch
                }
                if (srcId == dstId) { fail("ℹ️ দুটো একই বিষয়"); return@launch }

                val topics = repo.topicsOfSubject(srcId)
                var moved = 0
                for ((tid, tname) in topics) {
                    val mergeTid = repo.resolveTopicId(dstId, tname)?.takeIf { it != tid }
                    val eff = mergeTid ?: tid
                    when (val r = com.hanif.smartstudy.data.remote.GasContentService
                        .moveTopic(tid, dstId, targetSubject, tname, mergeTid)) {
                        is com.hanif.smartstudy.data.remote.ApiResult.Error -> {
                            fail("❌ মার্জ মাঝপথে থেমেছে ($moved/${topics.size} অধ্যায় সরেছে): ${r.message} — আবার চালালে বাকিটা হবে")
                            return@launch
                        }
                        is com.hanif.smartstudy.data.remote.ApiResult.Success -> Unit
                    }
                    // সার্ভারে হয়ে গেছে — এবার লোকাল (bulk cache + Room প্রশ্ন + Room reference)
                    for (sh in listOf("Quiz", "QBank", "Study")) {
                        try { repo.moveContentByTopicAndPersist(sh, sourceSubject, tname, targetSubject, tname) } catch (e: Exception) {
                            android.util.Log.w("AdminMerge", "cache move $sh failed: ${e.message}")
                        }
                        try { repo.moveRoomQuestionsByTopic(sh, tid, targetSubject, tname, dstId, eff) } catch (e: Exception) {
                            android.util.Log.w("AdminMerge", "room move $sh failed: ${e.message}")
                        }
                    }
                    try { repo.moveRoomTopicReference(tid, dstId, mergeTid, sheet) } catch (e: Exception) {
                        android.util.Log.w("AdminMerge", "room topic ref failed: ${e.message}")
                    }
                    moved++
                }

                // সব অধ্যায় সরে গেছে — এবার source বিষয়টা সার্ভার ও লোকাল দুই জায়গা থেকে মুছি
                when (val r = com.hanif.smartstudy.data.remote.GasContentService.deleteReferenceItem("subjects", srcId)) {
                    is com.hanif.smartstudy.data.remote.ApiResult.Error -> {
                        fail("⚠️ অধ্যায়গুলো সরেছে, কিন্তু \"$sourceSubject\" বিষয় মোছা যায়নি: ${r.message} — আবার চালান")
                        return@launch
                    }
                    is com.hanif.smartstudy.data.remote.ApiResult.Success -> Unit
                }
                try { repo.removeRoomReferenceForSubjectOrTopic(sheet, sourceSubject, "", false) } catch (e: Exception) {
                    android.util.Log.w("AdminMerge", "room subject delete failed: ${e.message}")
                }
                try {
                    cache.clearCache()
                    com.hanif.smartstudy.data.repository.ContentRepository.clearMemCache()
                    repo.syncReferenceData(force = true)
                } catch (e: Exception) {
                    android.util.Log.w("AdminMerge", "resync failed (non-fatal): ${e.message}")
                }
                com.hanif.smartstudy.data.local.SyncHistoryStore(getApplication()).recordDirect(
                    type = "admin_merge_subject",
                    summary = "\"$sourceSubject\" → \"$targetSubject\" মার্জ (${topics.size}টি অধ্যায়)",
                    sheet = sheet, success = true)
                _state.update { it.copy(isMovingContent = false,
                    moveContentMsg = "✅ \"$sourceSubject\" মার্জ হয়ে \"$targetSubject\"-এ এসেছে (${topics.size}টি অধ্যায়)",
                    toast = "🔀 \"$sourceSubject\" → \"$targetSubject\" মার্জ হয়েছে",
                    contentEditVersion = it.contentEditVersion + 1) }
            } catch (e: Exception) {
                android.util.Log.e("AdminMerge", "merge subject failed: ${e.message}", e)
                fail("❌ মার্জ ব্যর্থ: ${e.message ?: "unknown"}")
            }
        }
    }

    // ── Toast clear ───────────────────────────────────────────

    fun clearToast() {
        _state.update { it.copy(toast = null) }
    }

    // ── Firebase user save ────────────────────────────────────

    private fun saveUserToFirebase(user: User) {
        val phone = user.phone?.replace("+", "").orEmpty().ifEmpty { return }
        viewModelScope.launch {
            if (session.isOfflineMode()) return@launch
            try {
                val update = mutableMapOf<String, Any?>()
                user.name?.let    { update["Name"]    = it }
                user.picture?.let { update["Picture"] = it }
                update["XP"] = user.xp
                fbPatch("users/$phone", update)
            } catch (e: Exception) {
                Log.e("Firebase", "saveUser: ${e.message}")
            }
        }
    }

    private fun saveProfileToFirebase(user: User) {
        val phone = user.phone?.replace("+", "").orEmpty().ifEmpty { return }
        viewModelScope.launch {
            if (session.isOfflineMode()) return@launch
            try {
                val update = mutableMapOf<String, Any?>()
                user.name?.let      { if (it.isNotBlank()) update["Name"]       = it }
                user.userType?.let  { if (it.isNotBlank()) update["UserType"]   = it }
                // classLevel খালি হলেও save করতে হবে (Job seeker = classLevel ফাঁকা)
                update["ClassLevel"] = user.classLevel ?: ""
                user.picture?.let   { update["Picture"] = it }
                update["XP"] = user.xp
                fbPatch("users/$phone", update)
            } catch (e: Exception) {
                Log.e("Firebase", "saveProfile: ${e.message}")
            }
        }
    }
}
