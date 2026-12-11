package com.hanif.smartstudy.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.hanif.smartstudy.data.local.TeacherVideoStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

// ─────────────────────────────────────────────────────────
//  StudyVideoViewModel — Study (শিক্ষকের ভিডিও) ট্যাব
//  ── NAV-FIX: আগে StudyVideoScreen-এ প্রতিবার ঢুকলে LaunchedEffect
//  আবার চলত — সব ভিডিও + প্রতি বিষয়ের টপিক DataStore থেকে আবার
//  পড়া (Gson parse সহ) + ৫ বার আলাদা state update = ৫ বার recompose,
//  আর বেছে-নেওয়া বিষয়/টপিকও (remember) মুছে যেত। এখন সব একবার
//  VM-এ লোড হয় (একটাই state update), বদল (যোগ/মোছা/কভার) হলেই
//  শুধু আবার লোড হয়; বেছে-নেওয়া বিষয়/টপিকও ট্যাব বদলে টিকে থাকে। ──
// ─────────────────────────────────────────────────────────

data class StudyVideoUiState(
    val subjects: List<String> = emptyList(),
    val topicsBySubject: Map<String, List<String>> = emptyMap(),
    val allVideos: List<TeacherVideoStore.Video> = emptyList(),
    val loaded: Boolean = false
)

class StudyVideoViewModel(app: Application) : AndroidViewModel(app) {

    private val appCtx = app.applicationContext

    private val _state = MutableStateFlow(StudyVideoUiState())
    val state: StateFlow<StudyVideoUiState> = _state.asStateFlow()

    private val _selectedSubject = MutableStateFlow<String?>(null)
    val selectedSubject: StateFlow<String?> = _selectedSubject.asStateFlow()

    private val _selectedTopic = MutableStateFlow<String?>(null)
    val selectedTopic: StateFlow<String?> = _selectedTopic.asStateFlow()

    init {
        refresh()
        // ── STORE-WATCH: ভিডিও সেভের ফর্ম (ShareVideoScreen) VM-এর বাইরে
        // থেকে সরাসরি Store-এ লেখে — NavHost-এর বাইরের overlay বলে ওখান
        // থেকে এই VM-এর instance ধরাও যায় না। তাই Store-এর তিনটে কী
        // শুনে রাখা হলো: বাইরে থেকে যেই লিখুক, বদলালেই state refresh হবে —
        // সেভের সাথে সাথে তালিকায় আসবে, অ্যাপ রিস্টার্ট লাগবে না। প্রথম
        // এমিশন (বর্তমান মান) বাদ — init-এর refresh() ওটাই করে ফেলেছে।
        // ট্যাবে ঢুকলে আবার পুরো লোড নয় (b9968-এর জয় বহাল) — শুধু বদল
        // হলেই refresh, আর refresh() শুধু পড়ে, লেখে না বলে লুপ নেই। ──
        viewModelScope.launch {
            TeacherVideoStore.observeChanges(appCtx).drop(1).collect { refresh() }
        }
    }

    /** সব লোড একবারে + একটাই state update */
    fun refresh() {
        viewModelScope.launch {
            val videos = TeacherVideoStore.loadVideos(appCtx)
            val customTopics = TeacherVideoStore.loadCustomTopics(appCtx)
            val subjects = TeacherVideoStore.loadSubjects(appCtx)
            val topicsBySubject = (customTopics.map { it.subjectName to it.topicName } +
                videos.map { it.subjectName to it.topicName })
                .filter { it.first.isNotBlank() && it.second.isNotBlank() }
                .groupBy({ it.first }, { it.second })
                .mapValues { (_, v) -> v.distinct().sorted() }
            _state.update { StudyVideoUiState(subjects, topicsBySubject, videos, true) }
        }
    }

    fun selectSubject(subject: String?) {
        _selectedSubject.value = subject
        if (subject == null) _selectedTopic.value = null
    }

    fun selectTopic(topic: String?) { _selectedTopic.value = topic }

    /** Back: টপিক থেকে বিষয়ে, বিষয় থেকে তালিকায় */
    fun back() {
        if (_selectedTopic.value != null) _selectedTopic.value = null
        else _selectedSubject.value = null
    }

    fun deleteVideo(id: String) {
        viewModelScope.launch { TeacherVideoStore.deleteVideo(appCtx, id); refresh() }
    }

    fun updateVideoCover(id: String, coverPath: String) {
        viewModelScope.launch { TeacherVideoStore.updateVideoCover(appCtx, id, coverPath); refresh() }
    }

    fun addSubject(name: String) {
        viewModelScope.launch { TeacherVideoStore.addSubject(appCtx, name); refresh() }
    }

    fun deleteSubject(subject: String) {
        viewModelScope.launch { TeacherVideoStore.deleteSubject(appCtx, subject); refresh() }
    }

    fun addTopic(subject: String, topic: String) {
        viewModelScope.launch { TeacherVideoStore.addCustomTopic(appCtx, subject, topic); refresh() }
    }

    fun deleteTopic(subject: String, topic: String) {
        viewModelScope.launch { TeacherVideoStore.deleteTopic(appCtx, subject, topic); refresh() }
    }
}
