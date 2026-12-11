package com.hanif.smartstudy.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.hanif.smartstudy.data.local.TestHistoryCache
import com.hanif.smartstudy.data.model.*
import com.hanif.smartstudy.data.repository.ContentRepository
import com.hanif.smartstudy.util.SessionManager
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

// ── Home Screen সম্পূর্ণ UI State ──
data class HomeUiState(
    val isLoading       : Boolean            = true,
    val error           : String?            = null,
    val user            : User?              = null,
    val xpInfo          : XpInfo             = XpInfo(),
    val streakInfo      : StreakInfo         = StreakInfo(),
    val goalProgress    : GoalProgress       = GoalProgress(),
    val studyStats      : StudyStats         = StudyStats(),
    val examCountdown   : ExamCountdown      = ExamCountdown(),
    val overview        : HomeOverview       = HomeOverview(),
    val subjectProgress : List<HomeSubjectProgress> = emptyList(),
    val savedCount      : Int                = 0,
    val wrongCount      : Int                = 0,
    val recentActivity  : List<RecentActivityItem> = emptyList(),
    val newPapers       : List<HomeNewPaper>       = emptyList(),
    val dailyQuote      : MotivationalQuote  = MotivationalQuote.ofDay(),
    val content         : AppContent         = AppContent(),
    val isOffline       : Boolean            = false,
    val isFromCache     : Boolean            = false,
    val pendingSync     : Int                = 0,
    // 🔔 Notification inbox
    val notifications      : List<AppNotification> = emptyList(),
    val unreadNotifCount   : Int                    = 0,
    val isLoadingNotifs    : Boolean                = false,
    // ── Admin-only "🔄 Force Full Resync" (Home হেডারের top-right) — দেখো
    // ContentRepository.forceFullResync()-এর কমেন্ট। isRefreshingAll পুরো বাটনে
    // স্পিনার দেখায়, forceResyncMsg শেষ হলে ছোট ফিডব্যাক (কয়েক সেকেন্ড পর/ট্যাপে বন্ধ)। ──
    val isRefreshingAll    : Boolean           = false,
    val forceResyncMsg     : String?           = null
)

class HomeViewModel(app: Application) : AndroidViewModel(app) {

    private val repo    = ContentRepository(app)
    private val session = SessionManager(app)

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState

    // PERF: পরীক্ষার কাউন্টডাউন আলাদা ছোট StateFlow — প্রতি সেকেন্ডে পুরো
    // HomeUiState কপি করে সব Home/Menu কালেক্টরকে recompose করানো বন্ধ।
    // শুধু কাউন্টডাউন-কার্ডটাই এই ফ্লো শোনে।
    private val _examCountdown = MutableStateFlow(ExamCountdown())
    val examCountdown: StateFlow<ExamCountdown> = _examCountdown

    // প্রথম লোড হয়েছে কিনা + শেষ সফল লোডের সময় (resume-থ্রটলের জন্য)
    private var everLoaded = false
    private var lastLoadedAtMs = 0L

    // Countdown timer
    private var countdownJob: Job? = null

    init {
        loadHomeData()
    }

    // ── Home data সব একসাথে load ──
    // ── Home data লোড। `forceRefresh` প্যারামিটারটা এখন এই ফাংশনের ভেতরে সরাসরি
    // ব্যবহৃত হয় না (আগে repo.getContent(forceRefresh=...)-এ পাঠানো হতো, যেটা
    // এখন সরানো হয়েছে — দেখো নিচের কমেন্ট) — কিন্তু signature-compatibility
    // বজায় রাখতে param-টা রাখা হলো (forceFullResync()/refresh()-এর call site
    // বদলাতে হয়নি)। আসল force-refresh কাজটা repo.forceFullResync()-ই করে,
    // এই ফাংশনে আসার আগেই। ──
    fun loadHomeData(forceRefresh: Boolean = false) {
        viewModelScope.launch {
            // PERF: প্রথম লোড ছাড়া স্পিনার দেখিয়ে পুরো Home খালি করা নয় —
            // resume-এ ক্যাশড ডেটা দেখানো অবস্থাতেই ব্যাকগ্রাউন্ডে টাটকা হবে।
            if (!everLoaded) _uiState.value = _uiState.value.copy(isLoading = true, error = null)

            // User session
            val user = session.getCurrentUser()

            // ── ফিক্স ("Home স্ক্রিন লোডিং স্লো" — root cause): আগে এখানে
            // repo.getContent() কল হতো, যেটা Room-এ quiz/qbank/study তিনটা
            // টেবিলের **পুরো ডেটা** পড়ে মেমরিতে আনত (সম্ভাব্য হাজার হাজার row) —
            // কিন্তু HomeScreen.kt-এর UI-তে state.content কোথাও ব্যবহারই হয় না
            // (পুরো কোডবেসে grep করে কনফার্ম করা হয়েছে, zero consumer)। মানে
            // প্রতিবার Home খোলার সাথে সাথে একটা সম্পূর্ণ-অপ্রয়োজনীয় ভারী DB-scan
            // হতো, যার ফলাফল কেউ দেখতই না। Quiz/QBank/Study-এর আসল প্রশ্নের ডেটা
            // ইতিমধ্যেই lazy-load হয় (দেখো ContentRepository.cacheNextTopicBatch)
            // — ইউজার আসলে কোনো subject/topic-এ ঢুকলে তখনই, Home-এ আগেভাগে না।
            // তাই getContent() কলটাই এখান থেকে সরিয়ে ফেলা হলো। শুধু isOffline
            // ব্যাজের জন্য getContent()-এর ফলাফল লাগত, সেটা এখন হালকা
            // repo.isOnline() (নেট-স্ট্যাটাস চেক, কোনো DB কল না) দিয়ে সেট হচ্ছে। ──
            val xpInfoDeferred       = async { repo.getXpInfo() }
            val streakInfoDeferred   = async { repo.getStreakInfo() }
            val goalProgressDeferred = async { repo.getGoalProgress() }
            val studyStatsDeferred   = async { repo.getStudyStats() }
            val examCdDeferred       = async { repo.getExamCountdown() }

            val xpInfo       = xpInfoDeferred.await()
            val streakInfo   = streakInfoDeferred.await()
            val goalProgress = goalProgressDeferred.await()
            val studyStats   = studyStatsDeferred.await()
            val examCd       = examCdDeferred.await()
            // ── নতুন Home: TestHistory থেকে আজকের Model Test + সাম্প্রতিক কার্যক্রম ──
            val history = try { TestHistoryCache(getApplication()).getHistory() } catch (e: Exception) { emptyList() }
            val dayStart = java.util.Calendar.getInstance().apply {
                set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0)
                set(java.util.Calendar.SECOND, 0);      set(java.util.Calendar.MILLISECOND, 0)
            }.timeInMillis
            val modelToday = history.count { it.isModelTest && it.timestamp >= dayStart }
            val weekStart  = System.currentTimeMillis() - 7L * 24 * 60 * 60 * 1000
            val modelWeek  = history.count { it.isModelTest && it.timestamp >= weekStart }
            val overview   = repo.getHomeOverview(modelToday, modelWeek)
            val subjectProgress = repo.getHomeSubjectProgress(limit = 50)
            val savedCount = repo.getSavedQuestionCount()
            val wrongCount = repo.getWrongQuestionCount()
            val newPapers = repo.getHomeNewPapers(limit = 2)
            val recent     = history.take(3).map { h ->
                val first = h.topics.firstOrNull().orEmpty()
                val parts = first.split(" - ", limit = 2)
                val title = when {
                    h.isModelTest       -> first.ifBlank { "মডেল টেস্ট" }
                    h.mode == "STUDY"   -> parts.firstOrNull().orEmpty().ifBlank { "পড়াশোনা" }
                    parts.isNotEmpty() && parts[0].isNotBlank() -> "${parts[0]} ${h.modeLabel}"
                    else                -> h.modeLabel
                }
                // আসল স্কোর দেখাও (সঠিক/মোট · %) — গ্রেড না-হওয়া (written) টেস্টে শুধু জমার সংখ্যা
                val sub = when {
                    h.mode == "STUDY" && parts.size > 1 -> parts[1]
                    h.isUngraded -> "${h.recorded}টি উত্তর জমা"
                    h.total > 0  -> "${h.correct}/${h.total} সঠিক · ${h.pct}%"
                    else         -> h.modeLabel
                }
                RecentActivityItem(h.mode, title, sub, h.timestamp, h.isModelTest)
            }
            val quote        = MotivationalQuote.ofDay()
            val isOffline    = !repo.isOnline()

            everLoaded = true
            lastLoadedAtMs = System.currentTimeMillis()
            _examCountdown.value = examCd
            _uiState.value = HomeUiState(
                isLoading     = false,
                error         = null,
                user          = user,
                xpInfo        = xpInfo,
                streakInfo    = streakInfo,
                goalProgress  = goalProgress,
                studyStats    = studyStats,
                examCountdown = examCd,
                overview      = overview,
                subjectProgress = subjectProgress,
                savedCount    = savedCount,
                wrongCount    = wrongCount,
                recentActivity = recent,
                newPapers     = newPapers,
                dailyQuote    = quote,
                isOffline     = isOffline,
                // notifications পুরনো state থেকেই রাখা হলো — নইলে প্রতিবার
                // refresh এ badge count ও লিস্ট মুহূর্তের জন্য উবে যায়
                notifications    = _uiState.value.notifications,
                unreadNotifCount = _uiState.value.unreadNotifCount
            )

            // Exam countdown live tick
            if (examCd.isSet) startCountdown()

            // 🔔 badge count-এর জন্য ব্যাকগ্রাউন্ডে notification ও রিফ্রেশ করো
            loadNotifications()
        }
    }

    /**
     * ── Admin-only "🔄 Force Full Resync" (Home হেডারের top-right বাটন): Room-এর
     * `questions` টেবিল + `topic_sync` কার্সার + সব reference টেবিল খালি করে CDN থেকে
     * পুরোপুরি টাটকা টেনে আনে। দেখো ContentRepository.forceFullResync()-এর বিস্তারিত
     * কমেন্ট। AppDatabase singleton (getInstance) বলে এই HomeViewModel-এর নিজের
     * ContentRepository ইনস্ট্যান্স দিয়ে কল করলেও effect পুরো অ্যাপ-জুড়েই প্রযোজ্য হয়
     * (Quiz/QBank/Study ভিউমডেল অন্য instance হলেও একই Room DB শেয়ার করে) — সেই সাথে
     * loadHomeData(forceRefresh=true) দিয়ে Home-এর নিজের ক্যাশও রিফ্রেশ হয়। ──
     */
    fun forceFullResync() {
        if (_uiState.value.isRefreshingAll) return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isRefreshingAll = true, forceResyncMsg = null)
            val ok = repo.forceFullResync()
            loadHomeData(forceRefresh = true)
            _uiState.value = _uiState.value.copy(
                isRefreshingAll = false,
                forceResyncMsg  = if (ok) "✅ ক্যাশ মুছে CDN থেকে টাটকা ডেটা আনা হয়েছে"
                                  else "❌ রিফ্রেশ ব্যর্থ হয়েছে — ইন্টারনেট চেক করো"
            )
        }
    }

    /** forceResyncMsg ব্যানার dismiss/auto-hide করার জন্য */
    fun clearForceResyncMsg() {
        _uiState.value = _uiState.value.copy(forceResyncMsg = null)
    }

    // ── 🔔 Notification inbox লোড করো — home load-এর সময়েও (শুধু badge count এর
    // জন্য) আর 🔔 আইকনে চাপলেও (পুরো লিস্ট দেখানোর জন্য) ──
    fun loadNotifications() {
        val phone = _uiState.value.user?.phone ?: session.getCurrentUser()?.phone
        if (phone.isNullOrBlank()) return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoadingNotifs = true)
            val list = com.hanif.smartstudy.data.remote.FirebaseDataService.getNotifications(phone)
            _uiState.value = _uiState.value.copy(
                notifications    = list,
                unreadNotifCount = list.count { !it.read },
                isLoadingNotifs  = false
            )
        }
    }

    // ── একটা notification "পড়া হয়েছে" মার্ক করো (ট্যাপ করলে) — optimistic
    // UI আপডেট আগে করে দেয়, তারপর ব্যাকগ্রাউন্ডে Firebase এ পাঠায় ──
    fun markNotificationRead(key: String) {
        val phone = _uiState.value.user?.phone ?: return
        val current = _uiState.value.notifications
        val already = current.find { it.key == key }?.read == true
        if (already) return
        val updated = current.map { if (it.key == key) it.copy(read = true) else it }
        _uiState.value = _uiState.value.copy(
            notifications    = updated,
            unreadNotifCount = updated.count { !it.read }
        )
        viewModelScope.launch {
            com.hanif.smartstudy.data.remote.FirebaseDataService.markNotificationRead(phone, key)
        }
    }

    // ── সব কটাকে একসাথে "পড়া হয়েছে" মার্ক করো ──
    fun markAllNotificationsRead() {
        val phone = _uiState.value.user?.phone ?: return
        val current = _uiState.value.notifications
        val unreadKeys = current.filter { !it.read }.map { it.key }
        if (unreadKeys.isEmpty()) return
        _uiState.value = _uiState.value.copy(
            notifications    = current.map { it.copy(read = true) },
            unreadNotifCount = 0
        )
        viewModelScope.launch {
            com.hanif.smartstudy.data.remote.FirebaseDataService.markAllNotificationsRead(phone, unreadKeys)
        }
    }

    // ── User নাম সম্পাদনা ──
    fun updateUserName(name: String) {
        viewModelScope.launch {
            val user = session.getCurrentUser() ?: return@launch
            val updated = user.copy(name = name)
            session.saveUser(updated)
            _uiState.value = _uiState.value.copy(user = updated)
        }
    }

    // ── Daily Goal set ──
    fun setDailyGoal(minutes: Int) {
        viewModelScope.launch {
            session.setDailyGoal(minutes)
            val goal = repo.getGoalProgress()
            _uiState.value = _uiState.value.copy(goalProgress = goal)
        }
    }

    // ── Exam date set ──
    fun setExamDate(date: String, name: String) {
        repo.saveExamDate(date, name)
        val cd = repo.getExamCountdown()
        _uiState.value = _uiState.value.copy(examCountdown = cd)
        if (cd.isSet) startCountdown()
    }

    // ── Exam date clear (টাইমার শেষ বা user cancel) ──
    fun clearExamDate() {
        repo.clearExamDate()
        countdownJob?.cancel()
        _uiState.value = _uiState.value.copy(examCountdown = ExamCountdown())
    }

    // ── Study session complete ──
    fun onStudySessionComplete(minutes: Int, topic: String) {
        viewModelScope.launch {
            repo.submitStudyProgress(minutes, topic)
            // stats refresh
            val stats = repo.getStudyStats()
            val goal  = repo.getGoalProgress()
            val streak= repo.getStreakInfo()
            _uiState.value = _uiState.value.copy(
                studyStats   = stats,
                goalProgress = goal,
                streakInfo   = streak
            )
        }
    }

    // ── Quiz answer ──
    fun onQuizAnswer(questionId: String, isCorrect: Boolean) {
        viewModelScope.launch {
            repo.submitQuizAnswer(questionId, isCorrect)
            val stats = repo.getStudyStats()
            _uiState.value = _uiState.value.copy(studyStats = stats)
        }
    }

    // ── Refresh ──
    // PERF: HomeScreen ON_RESUME-এ প্রতিবার refresh() ডাকে (প্রথম composition-এও) —
    // ২০ সেকেন্ডের ভেতরে আবার লোড হয়ে থাকলে বাদ, নইলে প্রত্যেক ফেরায় পুরো
    // Home আবার লোড হয়ে আটকে যেত। হাতে টেনে রিফ্রেশ/forceFullResync-এ
    // loadHomeData সরাসরি ডাকা হয়, সেখানে থ্রটল নেই।
    fun refresh() {
        if (everLoaded && System.currentTimeMillis() - lastLoadedAtMs < 20_000L) return
        loadHomeData(forceRefresh = true)
    }

    // ── Exam countdown live tick ──
    private fun startCountdown() {
        countdownJob?.cancel()
        countdownJob = viewModelScope.launch {
            while (isActive) {
                val cd = repo.getExamCountdown()
                // শুধু ছোট countdown ফ্লো আপডেট — পুরো HomeUiState কপি নয়।
                _examCountdown.value = cd
                if (!cd.isSet || (cd.days == 0L && cd.hours == 0L && cd.minutes == 0L && cd.seconds == 0L)) break
                delay(1000)
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        countdownJob?.cancel()
    }
}
