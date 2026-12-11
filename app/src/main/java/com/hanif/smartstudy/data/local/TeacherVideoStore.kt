package com.hanif.smartstudy.data.local

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.hanif.smartstudy.util.dataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.File

/**
 * শিক্ষকের ভিডিও (Facebook থেকে Share করে যোগ করা) — এই ফোনের ডাটাবেজে (DataStore) থাকে।
 * kind = "quiz" হলে subjectName + topicName-এর আন্ডারে, "qbank" হলে category (পদবী)-এর আন্ডারে।
 * Share স্ক্রিন থেকে বানানো নতুন টপিকও এখানেই থাকে (customTopics), যাতে পরে আবার বাছা যায়
 * এবং টপিকের ভিডিও অংশে দেখা যায়।
 * coverPath = ব্যবহারকারীর ধরা কভার ফ্রেমের ছবির পথ (ফোনের filesDir-এ, বাইরে যায় না)।
 */
object TeacherVideoStore {

    data class Video(
        val id: String = "",
        val title: String = "",
        val url: String = "",
        val kind: String = "study",
        val subjectName: String = "",
        val topicName: String = "",
        val category: String = "",          // QBank পদবী (ফিক্সড তালিকা থেকে)
        val createdAt: Long = 0L,
        val coverPath: String = ""          // ধরা কভার ফ্রেমের ছবি (ফোনেই থাকে)
    )

    data class CustomTopic(val subjectName: String = "", val topicName: String = "")

    private val KEY_VIDEOS = stringPreferencesKey("teacher_videos_json")
    private val KEY_TOPICS = stringPreferencesKey("teacher_video_custom_topics_json")
    private val KEY_SUBJECTS = stringPreferencesKey("teacher_video_subjects_json")
    private val gson = Gson()
    private val videoType = object : TypeToken<MutableList<Video>>() {}.type
    private val topicType = object : TypeToken<MutableList<CustomTopic>>() {}.type

    /**
     * শিক্ষকের ভিডিওর তিনটে কী বদলালে এমিট করে — StudyVideoViewModel এটা শুনে
     * নিজে refresh() করে। দরকার: ভিডিও সেভের ফর্ম (ShareVideoScreen) VM-এর
     * বাইরে থেকে সরাসরি Store-এ লেখে (MainActivity-র overlay, NavHost-এর
     * বাইরে), তাই VM-এর state না শুনলে নতুন আইটেম অ্যাপ রিস্টার্ট ছাড়া
     * আসত না। শুধু এই তিনটে কী দেখা হয় বলে অন্য প্রেফারেন্স বদলে
     * এমিট হয় না; refresh() শুধু পড়ে, লেখে না — তাই লুপ নেই।
     */
    fun observeChanges(context: Context): Flow<Unit> =
        context.dataStore.data
            .map { Triple(it[KEY_VIDEOS], it[KEY_TOPICS], it[KEY_SUBJECTS]) }
            .distinctUntilChanged()
            .map { }

    suspend fun loadVideos(context: Context): List<Video> = try {
        val json = context.dataStore.data.first()[KEY_VIDEOS]
        if (json.isNullOrBlank()) emptyList()
        else (gson.fromJson<MutableList<Video>>(json, videoType) ?: mutableListOf())
            // পুরনো JSON-এ coverPath field নেই — Gson সেটা null বসায়, normalize করে "" করো
            .map { it.copy(coverPath = (it.coverPath as String?) ?: "") }
            .sortedByDescending { it.createdAt }
    } catch (e: Exception) { emptyList() }

    suspend fun addVideo(context: Context, video: Video) {
        val list = loadVideos(context).toMutableList()
        list.removeAll { it.url == video.url && it.kind == video.kind &&
            it.subjectName == video.subjectName && it.topicName == video.topicName &&
            it.category == video.category }
        list.add(0, video)
        context.dataStore.edit { it[KEY_VIDEOS] = gson.toJson(list) }
    }

    /** প্লেয়ার থেকে আবার ফ্রেম ধরে কভার বদলানো। */
    suspend fun updateVideoCover(context: Context, id: String, coverPath: String) {
        val list = loadVideos(context).map {
            if (it.id == id) {
                if (it.coverPath.isNotBlank() && it.coverPath != coverPath)
                    runCatching { File(it.coverPath).delete() }
                it.copy(coverPath = coverPath)
            } else it
        }
        context.dataStore.edit { it[KEY_VIDEOS] = gson.toJson(list) }
    }

    suspend fun deleteVideo(context: Context, id: String) {
        val all = loadVideos(context)
        all.filter { it.id == id }.forEach {
            if (it.coverPath.isNotBlank()) runCatching { File(it.coverPath).delete() }
        }
        val list = all.filterNot { it.id == id }
        context.dataStore.edit { it[KEY_VIDEOS] = gson.toJson(list) }
    }

    suspend fun loadCustomTopics(context: Context): List<CustomTopic> = try {
        val json = context.dataStore.data.first()[KEY_TOPICS]
        if (json.isNullOrBlank()) emptyList()
        else gson.fromJson<MutableList<CustomTopic>>(json, topicType) ?: emptyList()
    } catch (e: Exception) { emptyList() }

    suspend fun loadSubjects(context: Context): List<String> = try {
        val json = context.dataStore.data.first()[KEY_SUBJECTS]
        val fromKey = if (json.isNullOrBlank()) emptyList()
            else gson.fromJson<MutableList<String>>(json,
                object : TypeToken<MutableList<String>>() {}.type) ?: emptyList()
        (fromKey + loadCustomTopics(context).map { it.subjectName } +
            loadVideos(context).map { it.subjectName })
            .filter { it.isNotBlank() }.distinct().sorted()
    } catch (e: Exception) { emptyList() }

    suspend fun addSubject(context: Context, name: String) {
        val list = loadSubjects(context).toMutableList()
        if (name.isNotBlank() && name !in list) {
            list.add(name)
            context.dataStore.edit { it[KEY_SUBJECTS] = gson.toJson(list) }
        }
    }

    suspend fun deleteSubject(context: Context, name: String) {
        val subjects = loadSubjects(context).filterNot { it == name }
        val topics = loadCustomTopics(context).filterNot { it.subjectName == name }
        val all = loadVideos(context)
        all.filter { it.subjectName == name }.forEach {
            if (it.coverPath.isNotBlank()) runCatching { File(it.coverPath).delete() }
        }
        val videos = all.filterNot { it.subjectName == name }
        context.dataStore.edit {
            it[KEY_SUBJECTS] = gson.toJson(subjects)
            it[KEY_TOPICS] = gson.toJson(topics)
            it[KEY_VIDEOS] = gson.toJson(videos)
        }
    }

    suspend fun deleteTopic(context: Context, subjectName: String, topicName: String) {
        val topics = loadCustomTopics(context)
            .filterNot { it.subjectName == subjectName && it.topicName == topicName }
        val all = loadVideos(context)
        all.filter { it.subjectName == subjectName && it.topicName == topicName }.forEach {
            if (it.coverPath.isNotBlank()) runCatching { File(it.coverPath).delete() }
        }
        val videos = all.filterNot { it.subjectName == subjectName && it.topicName == topicName }
        context.dataStore.edit {
            it[KEY_TOPICS] = gson.toJson(topics)
            it[KEY_VIDEOS] = gson.toJson(videos)
        }
    }

    suspend fun addCustomTopic(context: Context, subjectName: String, topicName: String) {
        val list = loadCustomTopics(context).toMutableList()
        if (list.none { it.subjectName == subjectName && it.topicName == topicName }) {
            list.add(CustomTopic(subjectName, topicName))
            context.dataStore.edit { it[KEY_TOPICS] = gson.toJson(list) }
        }
    }
}
