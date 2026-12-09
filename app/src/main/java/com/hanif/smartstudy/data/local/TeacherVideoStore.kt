package com.hanif.smartstudy.data.local

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.hanif.smartstudy.util.dataStore
import kotlinx.coroutines.flow.first

/**
 * শিক্ষকের ভিডিও (Facebook থেকে Share করে যোগ করা) — এই ফোনের ডাটাবেজে (DataStore) থাকে।
 * kind = "quiz" হলে subjectName + topicName-এর আন্ডারে, "qbank" হলে category (পদবী)-এর আন্ডারে।
 * Share স্ক্রিন থেকে বানানো নতুন টপিকও এখানেই থাকে (customTopics), যাতে পরে আবার বাছা যায়
 * এবং টপিকের ভিডিও অংশে দেখা যায়।
 */
object TeacherVideoStore {

    data class Video(
        val id: String = "",
        val title: String = "",
        val url: String = "",
        val kind: String = "quiz",          // "quiz" | "qbank"
        val subjectName: String = "",
        val topicName: String = "",
        val category: String = "",          // QBank পদবী (ফিক্সড তালিকা থেকে)
        val createdAt: Long = 0L
    )

    data class CustomTopic(val subjectName: String = "", val topicName: String = "")

    private val KEY_VIDEOS = stringPreferencesKey("teacher_videos_json")
    private val KEY_TOPICS = stringPreferencesKey("teacher_video_custom_topics_json")
    private val gson = Gson()
    private val videoType = object : TypeToken<MutableList<Video>>() {}.type
    private val topicType = object : TypeToken<MutableList<CustomTopic>>() {}.type

    suspend fun loadVideos(context: Context): List<Video> = try {
        val json = context.dataStore.data.first()[KEY_VIDEOS]
        if (json.isNullOrBlank()) emptyList()
        else (gson.fromJson<MutableList<Video>>(json, videoType) ?: mutableListOf())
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

    suspend fun deleteVideo(context: Context, id: String) {
        val list = loadVideos(context).filterNot { it.id == id }
        context.dataStore.edit { it[KEY_VIDEOS] = gson.toJson(list) }
    }

    suspend fun loadCustomTopics(context: Context): List<CustomTopic> = try {
        val json = context.dataStore.data.first()[KEY_TOPICS]
        if (json.isNullOrBlank()) emptyList()
        else gson.fromJson<MutableList<CustomTopic>>(json, topicType) ?: emptyList()
    } catch (e: Exception) { emptyList() }

    suspend fun addCustomTopic(context: Context, subjectName: String, topicName: String) {
        val list = loadCustomTopics(context).toMutableList()
        if (list.none { it.subjectName == subjectName && it.topicName == topicName }) {
            list.add(CustomTopic(subjectName, topicName))
            context.dataStore.edit { it[KEY_TOPICS] = gson.toJson(list) }
        }
    }
}
