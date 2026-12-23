package com.hanif.smartstudy.data.local

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import android.util.Log
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.google.gson.JsonParser
import com.hanif.smartstudy.BuildConfig
import com.hanif.smartstudy.util.dataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayOutputStream
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.File

/**
 * শিক্ষকের ভিডিও (Facebook থেকে Share করে যোগ করা) — ফোনের ডাটাবেজে (DataStore)
 * থাকে এবং সার্ভার ডাটাবেজেও (Google Sheet "StudyVideos" ট্যাব, GAS দিয়ে) sync হয়
 * (মালিকের নির্দেশ 2026-12-16: শুধু ফোনে থাকলে uninstall/data clear-এ সব শেষ হয়ে
 * যাবে — ডেটা বেঁচে থাকতে হবে)। ভিডিও ফাইল নয়, শুধু লিংক+তথ্য যায়; কভার ছবি
 * 320px-এ ছোট করে (~10-25KB) upload_image দিয়ে CDN URL হয়ে coverUrl-এ থাকে।
 * ফোনে আগে থেকে থাকা ভিডিও প্রথম sync-এই নিজে থেকে সার্ভারে উঠে যায় (migration);
 * নেট না থাকলে serverSynced=false থেকে যায়, পরে আবার চেষ্টা হয়।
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
        val coverPath: String = "",         // ধরা কভার ফ্রেমের ছবি (ফোনেই থাকে)
        // ── প্রশ্নের ব্যাখ্যায় ভিডিও দেখানোর ট্যাগ (মালিকের নির্দেশ 2026-12-14) ──
        // tags: টাইটেল থেকে অটো-প্রস্তাব, সেভের সময় ব্যবহারকারী ঠিক/যোগ/বাদ করেন।
        // exactMatch=false (ডিফল্ট): নিয়ম-মিল — প্রশ্নের stem-এ ট্যাগের শব্দ/phrase
        //   থাকলেই (অপশনে থাকলে নয়, শুধু টপিক মিললে নয়) ব্যাখ্যায় ভিডিও আসবে।
        // exactMatch=true: ট্যাগে লেখা প্রশ্নের সাথে stem হুবহু মিললেই শুধু ওই
        //   নির্দিষ্ট প্রশ্নের ব্যাখ্যায় আসবে।
        // পুরনো ভিডিওর JSON-এ এই field নেই — Gson null/false বসায়, loadVideos-এ
        // normalize হয় (emptyList/false), পুরনো ভিডিও ভাঙে না।
        val tags: List<String> = emptyList(),
        val exactMatch: Boolean = false,
        // ── ট্যাগ-মিলের বাড়তি নিয়ম (মালিকের নির্দেশ 2026-12-15) ──
        // matchAllTags=true: সব ট্যাগ একসাথে মিললেই ভিডিও আসবে (AND) —
        //   যেমন "মিশ্রণ" + "অনুপাত" দুটোই থাকলে তবেই; শুধু একটা থাকলে নয়।
        // excludeTags: এর কোনোটা প্রশ্নে থাকলে ভিডিও আসবে না।
        // matchSubject: ঐচ্ছিক — দিলে শুধু ওই বিষয়ের প্রশ্নেই আসবে, ফাঁকা = যেকোনো বিষয়।
        // পুরনো JSON-এ field নেই — Gson null/false বসায়, loadVideos-এ normalize হয়।
        val excludeTags: List<String> = emptyList(),
        val matchAllTags: Boolean = false,
        val matchSubject: String = "",
        // ── সার্ভার sync (2026-12-16) ──
        // coverUrl: কভারের ছোট ছবির CDN URL (সার্ভারে ওঠার পর বসে; অন্য ফোনে/
        //   reinstall-এর পর কার্ডে এই ছবিই দেখায়)। coverPath শুধু এই ফোনের ফাইল।
        // updatedAt: শেষ বদলের সময় — সার্ভার বনাম ফোন, নতুনটা জেতে।
        // serverSynced: এই রূপটা সার্ভারে উঠেছে কিনা; false হলে পরের sync-এ উঠবে।
        val coverUrl: String = "",
        val updatedAt: Long = 0L,
        val serverSynced: Boolean = false
    )

    data class CustomTopic(val subjectName: String = "", val topicName: String = "")

    private val KEY_VIDEOS = stringPreferencesKey("teacher_videos_json")
    private val KEY_TOPICS = stringPreferencesKey("teacher_video_custom_topics_json")
    private val KEY_SUBJECTS = stringPreferencesKey("teacher_video_subjects_json")
    private val KEY_DELETED = stringPreferencesKey("teacher_video_deleted_ids_json")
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

    suspend fun loadVideos(context: Context): List<Video> {
        val local = loadLocal(context)
        // সার্ভার sync/migration পেছনে চলবে — UI আটকাবে না; বদল এলে
        // observeChanges দিয়ে স্ক্রিন নিজে refresh হবে।
        scheduleSync(context)
        return local
    }

    private suspend fun loadLocal(context: Context): List<Video> = try {
        val json = context.dataStore.data.first()[KEY_VIDEOS]
        val loaded = if (json.isNullOrBlank()) emptyList()
        else (gson.fromJson<MutableList<Video>>(json, videoType) ?: mutableListOf())
            // পুরনো JSON-এ coverPath/tags field নেই — Gson সেটা null বসায়, normalize করো
            .map {
                it.copy(
                    coverPath = (it.coverPath as String?) ?: "",
                    tags = (it.tags as List<String>?)?.filter { t -> t.isNotBlank() } ?: emptyList(),
                    excludeTags = (it.excludeTags as List<String>?)?.filter { t -> t.isNotBlank() } ?: emptyList(),
                    matchSubject = (it.matchSubject as String?) ?: "",
                    coverUrl = (it.coverUrl as String?) ?: ""
                )
            }
            .sortedByDescending { it.createdAt }
        cachedVideos = loaded
        loaded
    } catch (e: Exception) { emptyList() }

    suspend fun addVideo(context: Context, video: Video) {
        val stamped = video.copy(
            updatedAt = if (video.updatedAt > 0) video.updatedAt else System.currentTimeMillis(),
            serverSynced = false
        )
        val list = loadLocal(context).toMutableList()
        list.removeAll { it.url == stamped.url && it.kind == stamped.kind &&
            it.subjectName == stamped.subjectName && it.topicName == stamped.topicName &&
            it.category == stamped.category }
        list.add(0, stamped)
        context.dataStore.edit { it[KEY_VIDEOS] = gson.toJson(list) }
        cachedVideos = list
        scheduleSync(context, force = true)
    }

    /** প্লেয়ার থেকে আবার ফ্রেম ধরে কভার বদলানো। */
    suspend fun updateVideoCover(context: Context, id: String, coverPath: String) {
        val list = loadLocal(context).map {
            if (it.id == id) {
                if (it.coverPath.isNotBlank() && it.coverPath != coverPath)
                    runCatching { File(it.coverPath).delete() }
                // নতুন কভার — পুরনো coverUrl আর চলবে না, sync-এ নতুনটা উঠবে
                it.copy(coverPath = coverPath, coverUrl = "",
                    updatedAt = System.currentTimeMillis(), serverSynced = false)
            } else it
        }
        context.dataStore.edit { it[KEY_VIDEOS] = gson.toJson(list) }
        cachedVideos = list
        scheduleSync(context, force = true)
    }

    /**
     * ভিডিও এডিট সেভ (মালিকের নির্দেশ 2026-12-16) — কার্ডের edit icon থেকে
     * বদলানো title/বিষয়/টপিক/লিংক/ট্যাগ/কভার একই id-তে ডাটাবেজে (DataStore)
     * লেখা হয়, তাই অ্যাপ বন্ধ করে খুললেও পরিবর্তন থাকে। কভার বদলালে
     * পুরনো কভার ফাইল মুছে যায়।
     */
    suspend fun updateVideo(context: Context, updated: Video) {
        val list = loadLocal(context).map {
            if (it.id == updated.id) {
                if (it.coverPath.isNotBlank() && it.coverPath != updated.coverPath)
                    runCatching { File(it.coverPath).delete() }
                updated.copy(
                    // কভার বদলালে/সরালে পুরনো coverUrl বাতিল — sync-এ নতুন উঠবে
                    coverUrl = if (updated.coverPath != it.coverPath) "" else updated.coverUrl,
                    updatedAt = System.currentTimeMillis(), serverSynced = false
                )
            } else it
        }
        context.dataStore.edit { it[KEY_VIDEOS] = gson.toJson(list) }
        cachedVideos = list
        scheduleSync(context, force = true)
    }

    suspend fun deleteVideo(context: Context, id: String) {
        cachedVideos = null
        val all = loadLocal(context)
        all.filter { it.id == id }.forEach {
            if (it.coverPath.isNotBlank()) runCatching { File(it.coverPath).delete() }
        }
        val list = all.filterNot { it.id == id }
        context.dataStore.edit { it[KEY_VIDEOS] = gson.toJson(list) }
        // সার্ভার থেকেও মুছতে হবে, নাহলে পরের pull-এ ফিরে আসবে
        addTombstones(context, listOf(id))
        scheduleSync(context, force = true)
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
            loadLocal(context).map { it.subjectName })
            .filter { it.isNotBlank() }.distinct()
            .sortedWith(compareBy({ subjectOrderPriority(it) }, { it }))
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
        val all = loadLocal(context)
        all.filter { it.subjectName == name }.forEach {
            if (it.coverPath.isNotBlank()) runCatching { File(it.coverPath).delete() }
        }
        val videos = all.filterNot { it.subjectName == name }
        context.dataStore.edit {
            it[KEY_SUBJECTS] = gson.toJson(subjects)
            it[KEY_TOPICS] = gson.toJson(topics)
            it[KEY_VIDEOS] = gson.toJson(videos)
        }
        addTombstones(context, all.filter { it.subjectName == name }.map { it.id })
        scheduleSync(context, force = true)
    }

    suspend fun deleteTopic(context: Context, subjectName: String, topicName: String) {
        val topics = loadCustomTopics(context)
            .filterNot { it.subjectName == subjectName && it.topicName == topicName }
        val all = loadLocal(context)
        all.filter { it.subjectName == subjectName && it.topicName == topicName }.forEach {
            if (it.coverPath.isNotBlank()) runCatching { File(it.coverPath).delete() }
        }
        val videos = all.filterNot { it.subjectName == subjectName && it.topicName == topicName }
        context.dataStore.edit {
            it[KEY_TOPICS] = gson.toJson(topics)
            it[KEY_VIDEOS] = gson.toJson(videos)
        }
        addTombstones(context, all.filter {
            it.subjectName == subjectName && it.topicName == topicName }.map { it.id })
        scheduleSync(context, force = true)
    }

    suspend fun addCustomTopic(context: Context, subjectName: String, topicName: String) {
        val list = loadCustomTopics(context).toMutableList()
        if (list.none { it.subjectName == subjectName && it.topicName == topicName }) {
            list.add(CustomTopic(subjectName, topicName))
            context.dataStore.edit { it[KEY_TOPICS] = gson.toJson(list) }
        }
    }

    // ═══════════════ সার্ভার sync (2026-12-16) ═══════════════
    // সার্ভার ডাটাবেজ = Google Sheet "StudyVideos" ট্যাব (GAS v16 থেকে ট্যাব
    // নিজে তৈরি হয়)। পথগুলো বিদ্যমান GAS action-ই: লেখা generic POST
    // upsert (targetTab + editId), পড়া getSheetRows, মোছা deleteByIds,
    // কভার upload_image (GitHub→jsDelivr CDN URL)। নতুন কোনো সার্ভার লাগে না।
    // ক্রম: আগে মোছা (tombstone) → তারপর unsynced push (ফোনের পুরনোগুলোর
    // migration-ও এখানেই) → তারপর pull করে merge। যেকোনো ধাপ ব্যর্থ হলে
    // লোকাল ডেটা যেমন আছে তেমনই থাকে, পরের sync-এ আবার চেষ্টা হয় —
    // sync ব্যর্থতায় কখনো ভিডিও হারায় না।

    private val syncScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var syncing = false
    @Volatile private var resyncNeeded = false
    @Volatile private var lastSyncAt = 0L

    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()
    private val jsonMt = "application/json; charset=utf-8".toMediaType()

    private fun gasConfigured(): Boolean =
        BuildConfig.GAS_URL.isNotBlank() && BuildConfig.GAS_SECRET.isNotBlank()

    /** পেছনে sync চালাও (UI আটকায় না)। force=false হলে ৪৫ সেকেন্ডে একবারের
     *  বেশি নয়; sync চলাকালীন নতুন বদল এলে শেষে আরেকবার চলবে। */
    fun scheduleSync(context: Context, force: Boolean = false) {
        if (!gasConfigured()) return
        val now = System.currentTimeMillis()
        if (syncing) { resyncNeeded = true; return }
        if (!force && now - lastSyncAt < 45_000) return
        syncing = true
        lastSyncAt = now
        val appCtx = context.applicationContext
        syncScope.launch {
            try { syncNow(appCtx) }
            catch (e: Exception) { Log.w("TeacherVideoSync", "sync failed: ${e.message}") }
            finally {
                syncing = false
                if (resyncNeeded) { resyncNeeded = false; scheduleSync(appCtx, force = true) }
            }
        }
    }

    private suspend fun loadDeleted(context: Context): List<String> = try {
        val json = context.dataStore.data.first()[KEY_DELETED]
        if (json.isNullOrBlank()) emptyList()
        else gson.fromJson<MutableList<String>>(json,
            object : TypeToken<MutableList<String>>() {}.type) ?: emptyList()
    } catch (e: Exception) { emptyList() }

    private suspend fun addTombstones(context: Context, ids: List<String>) {
        if (ids.isEmpty()) return
        val merged = (loadDeleted(context) + ids).distinct()
        context.dataStore.edit { it[KEY_DELETED] = gson.toJson(merged) }
    }

    private suspend fun persistVideos(context: Context, list: List<Video>) {
        context.dataStore.edit { it[KEY_VIDEOS] = gson.toJson(list) }
        cachedVideos = list
    }

    private suspend fun syncNow(context: Context) {
        // ১) মোছা ভিডিও সার্ভার থেকেও মোছো (নাহলে pull-এ ফিরে আসবে)
        val deleted = loadDeleted(context)
        if (deleted.isNotEmpty() && gasDelete(deleted)) {
            context.dataStore.edit { it[KEY_DELETED] = gson.toJson(emptyList<String>()) }
        }

        // ২) unsynced ভিডিও সার্ভারে তোলো — ফোনে আগে থেকে থাকাগুলোর
        //    migration-ও এই ধাপেই (ওদের serverSynced=false)
        var local = loadLocal(context)
        val pushed = local.map { v ->
            if (v.serverSynced) v
            else {
                val withCover = ensureCoverUrl(v)
                val ok = pushVideo(withCover)
                val coverPending = withCover.coverPath.isNotBlank() &&
                    withCover.coverUrl.isBlank() && File(withCover.coverPath).exists()
                // কভার উঠতে না পারলে synced ধরা হবে না — পরের sync-এ আবার
                // চেষ্টা হবে (upsert একই id-তে, ডুপ্লিকেট হয় না)
                withCover.copy(serverSynced = ok && !coverPending)
            }
        }
        if (pushed != local) { persistVideos(context, pushed); local = pushed }

        // ৩) সার্ভার থেকে পড়ে merge — pull ব্যর্থ হলে লোকালই থাকে
        val server = pullVideos() ?: return
        val tomb = loadDeleted(context).toSet()
        val serverById = server.filter { it.id !in tomb }.associateBy { it.id }
        val merged = mutableListOf<Video>()
        for (v in local) {
            val sv = serverById[v.id]
            when {
                sv == null -> {
                    if (!v.serverSynced) merged.add(v) // push হয়নি — রেখে দাও
                    else if (v.coverPath.isNotBlank())
                        runCatching { File(v.coverPath).delete() } // অন্য জায়গা থেকে মোছা
                }
                !v.serverSynced -> merged.add(v) // লোকাল নতুন বদল এখনো ওঠেনি
                sv.updatedAt > v.updatedAt ->
                    merged.add(sv.copy(coverPath = v.coverPath, serverSynced = true))
                else -> merged.add(v.copy(coverUrl = sv.coverUrl.ifBlank { v.coverUrl }))
            }
        }
        for (sv in serverById.values) {
            if (local.none { it.id == sv.id }) merged.add(sv.copy(serverSynced = true))
        }
        val sorted = merged.sortedByDescending { it.createdAt }
        if (sorted != local) persistVideos(context, sorted)
    }

    /** কভার ফাইল থাকলে 320px-এ ছোট করে (~10-25KB) সার্ভারে তোলো, URL বসাও। */
    private fun ensureCoverUrl(v: Video): Video {
        if (v.coverUrl.isNotBlank() || v.coverPath.isBlank()) return v
        val file = File(v.coverPath)
        if (!file.exists()) return v
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(v.coverPath, bounds)
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= 320 || bounds.outHeight / (sample * 2) >= 320) sample *= 2
            val bmp = BitmapFactory.decodeFile(v.coverPath,
                BitmapFactory.Options().apply { inSampleSize = sample }) ?: return v
            val scaled = if (maxOf(bmp.width, bmp.height) > 320) {
                val ratio = 320f / maxOf(bmp.width, bmp.height)
                Bitmap.createScaledBitmap(bmp,
                    (bmp.width * ratio).toInt().coerceAtLeast(1),
                    (bmp.height * ratio).toInt().coerceAtLeast(1), true)
            } else bmp
            val baos = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 62, baos)
            if (scaled !== bmp) scaled.recycle()
            bmp.recycle()
            val base64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
            val params = mapOf(
                "secret" to BuildConfig.GAS_SECRET.trim(),
                "type" to "upload_image",
                "imageBase64" to base64,
                "folder" to "study-videos",
                "fileName" to "v${v.id}_${v.updatedAt}.jpg"
            )
            val resp = http.newCall(Request.Builder().url(BuildConfig.GAS_URL.trim())
                .post(gson.toJson(params).toRequestBody(jsonMt)).build()).execute()
            val body = resp.body?.string() ?: ""
            resp.close()
            val obj = JsonParser.parseString(body).asJsonObject
            if (obj.get("status")?.asString == "success") {
                val url = obj.get("url")?.asString ?: ""
                if (url.isNotBlank()) v.copy(coverUrl = url) else v
            } else v
        } catch (e: Exception) {
            Log.w("TeacherVideoSync", "cover upload failed: ${e.message}")
            v
        }
    }

    /** একটা ভিডিওর লিংক+তথ্য Sheet-এর StudyVideos ট্যাবে upsert (editId=id)। */
    private fun pushVideo(v: Video): Boolean = try {
        val params = mapOf<String, Any>(
            "secret" to BuildConfig.GAS_SECRET.trim(),
            "targetTab" to "StudyVideos",
            "editId" to v.id,
            "id" to v.id,
            "title" to v.title,
            "url" to v.url,
            "kind" to v.kind,
            "subjectName" to v.subjectName,
            "topicName" to v.topicName,
            "category" to v.category,
            "coverUrl" to v.coverUrl,
            "tags" to v.tags.joinToString("||"),
            "excludeTags" to v.excludeTags.joinToString("||"),
            "exactMatch" to if (v.exactMatch) "Y" else "N",
            "matchAllTags" to if (v.matchAllTags) "Y" else "N",
            "matchSubject" to v.matchSubject,
            "createdAt" to v.createdAt.toString(),
            "updatedAt" to v.updatedAt.toString(),
            "bulkMode" to true
        )
        val resp = http.newCall(Request.Builder().url(BuildConfig.GAS_URL.trim())
            .post(gson.toJson(params).toRequestBody(jsonMt)).build()).execute()
        val body = resp.body?.string() ?: ""
        resp.close()
        JsonParser.parseString(body).asJsonObject.get("result")?.asString == "success"
    } catch (e: Exception) {
        Log.w("TeacherVideoSync", "push failed: ${e.message}")
        false
    }

    /** সার্ভারের সব ভিডিও পড়ো; ব্যর্থ হলে null (লোকাল ডেটা অক্ষত থাকে)। */
    private fun pullVideos(): List<Video>? = try {
        val secret = URLEncoder.encode(BuildConfig.GAS_SECRET.trim(), "UTF-8")
        val url = "${BuildConfig.GAS_URL.trim()}?action=getSheetRows&tab=StudyVideos&secret=$secret"
        val resp = http.newCall(Request.Builder().url(url).get().build()).execute()
        val body = resp.body?.string() ?: ""
        resp.close()
        val obj = JsonParser.parseString(body).asJsonObject
        if (obj.get("status")?.asString != "success") null
        else {
            val rows = obj.getAsJsonArray("rows")
            val out = mutableListOf<Video>()
            if (rows != null) for (el in rows) {
                if (!el.isJsonObject) continue
                val o = el.asJsonObject
                fun str(name: String): String =
                    o.get(name)?.takeIf { !it.isJsonNull }?.asString ?: ""
                fun lng(name: String): Long {
                    val e = o.get(name)?.takeIf { !it.isJsonNull } ?: return 0L
                    return if (e.isJsonPrimitive && e.asJsonPrimitive.isNumber) e.asLong
                    else e.asString.filter { it.isDigit() }.toLongOrNull() ?: 0L
                }
                fun yn(name: String): Boolean = str(name).trim().uppercase() == "Y"
                fun lst(name: String): List<String> =
                    str(name).split("||").map { it.trim() }.filter { it.isNotBlank() }
                val id = str("id").trim()
                if (id.isBlank() || str("url").isBlank()) continue
                out.add(Video(
                    id = id, title = str("title"), url = str("url"),
                    kind = str("kind").ifBlank { "study" },
                    subjectName = str("subjectName"), topicName = str("topicName"),
                    category = str("category"), createdAt = lng("createdAt"),
                    coverUrl = str("coverUrl"), tags = lst("tags"),
                    excludeTags = lst("excludeTags"), exactMatch = yn("exactMatch"),
                    matchAllTags = yn("matchAllTags"), matchSubject = str("matchSubject"),
                    updatedAt = lng("updatedAt"), serverSynced = true
                ))
            }
            out
        }
    } catch (e: Exception) {
        Log.w("TeacherVideoSync", "pull failed: ${e.message}")
        null
    }

    private fun gasDelete(ids: List<String>): Boolean = try {
        val secret = URLEncoder.encode(BuildConfig.GAS_SECRET.trim(), "UTF-8")
        val idParam = URLEncoder.encode(ids.joinToString(","), "UTF-8")
        val url = "${BuildConfig.GAS_URL.trim()}?action=deleteByIds&sheet=StudyVideos&ids=$idParam&secret=$secret"
        val resp = http.newCall(Request.Builder().url(url).get().build()).execute()
        val body = resp.body?.string() ?: ""
        resp.close()
        JsonParser.parseString(body).asJsonObject.get("result")?.asString == "success"
    } catch (e: Exception) {
        Log.w("TeacherVideoSync", "delete failed: ${e.message}")
        false
    }

    // ── ব্যাখ্যা UI-র জন্য in-memory cache: প্রতিটা প্রশ্ন-কার্ড DataStore না পড়ে
    // এখান থেকে মিল খোঁজে। loadVideos/addVideo cache হালনাগাদ করে; মুছলে
    // cache ফাঁকা হয় যাতে পরের বার নতুন করে পড়ে। ──
    @Volatile private var cachedVideos: List<Video>? = null

    fun cachedVideosOrNull(): List<Video>? = cachedVideos

    /**
     * বিষয়ের নির্দিষ্ট সিরিয়াল (মালিকের নির্দেশ 2026-12-15) — Share/Study
     * পেজে সবসময় এই ক্রম: বাংলা সাহিত্য, বাংলা ব্যাকরণ, English literature,
     * English grammar, পাটিগণিত, বীজগণিত, জ্যামিতি, বাংলাদেশ বিষয়াবলী,
     * আন্তর্জাতিক বিষয়াবলী, কম্পিউটার, সাধারণ জ্ঞান। তালিকার বাইরের বিষয় পরে।
     */
    fun subjectOrderPriority(name: String): Int {
        val n = name.lowercase()
        return when {
            name.contains("বাংলা") && name.contains("সাহিত্য") -> 0
            name.contains("বাংলা") && (name.contains("ব্যাকরণ") || name.contains("গ্রামার")) -> 1
            (name.contains("ইংরেজি") || n.contains("english")) &&
                (name.contains("সাহিত্য") || n.contains("literature")) -> 2
            (name.contains("ইংরেজি") || n.contains("english")) &&
                (name.contains("ব্যাকরণ") || name.contains("গ্রামার") || n.contains("grammar")) -> 3
            name.contains("পাটিগণিত") || n.contains("arithmetic") -> 4
            name.contains("বীজগণিত") || n.contains("algebra") -> 5
            name.contains("জ্যামিতি") || n.contains("geometry") -> 6
            (name.contains("বাংলাদেশ") && name.contains("বিষয়")) || n.contains("bangladesh affairs") -> 7
            name.contains("আন্তর্জাতিক") -> 8
            name.contains("কম্পিউটার") || name.contains("আইসিটি") || n.contains("computer") || n.contains(" ict") -> 9
            name.contains("সাধারণ জ্ঞান") || n.contains("general knowledge") -> 10
            else -> 100
        }
    }

    /** বিষয়ের তালিকা নির্দিষ্ট সিরিয়ালে সাজানো (বাইরের বিষয় নামের ক্রমে পরে) */
    fun sortedSubjects(names: List<String>): List<String> =
        names.distinct().sortedWith(compareBy({ subjectOrderPriority(it) }, { it }))

    // normalizeForMatch-এর regex আগে থেকে বানানো — Share preview-তে হাজার হাজার
    // stem একসাথে যাচাই হয়, প্রতিবার Regex বানালে ধীর হয়ে যেত
    private val blankRunRegex = Regex("[_\u2014\u2013-]{2,}")
    // \p{M} (কার-চিহ্ন/হসন্ত/নুক্তা) রাখতেই হবে (2026-12-16 বাগ): আগে শুধু
    // \p{L}\p{N} রাখায় "মান"→"ম ন" আর "মিনিট"→"ম ন ট" হয়ে যেত, ফলে মান-ট্যাগের
    // বীজগণিত ভিডিও "১ ঘণ্টা ২০ মিনিট…" প্রশ্নের ব্যাখ্যায় চলে আসত।
    private val punctRegex = Regex("[^\\p{L}\\p{M}\\p{N} ]")
    private val spaceRegex = Regex("\\s+")

    /** মিলের জন্য লেখা স্বাভাবিক করা: ছোট হাতের, বিরামচিহ্ন/শূন্যস্থান-দাগ বাদ, ফাঁক একটা। */
    fun normalizeForMatch(text: String): String =
        text.lowercase()
            .replace(blankRunRegex, " ")
            .replace(punctRegex, " ")
            .replace(spaceRegex, " ")
            .trim()

    /**
     * এই ভিডিওটা কি এই প্রশ্নের ব্যাখ্যায় আসবে? শুধু প্রশ্নের stem দেখা হয় —
     * অপশন/উত্তর/টপিক কখনোই মেলানো হয় না।
     * exactMatch: stem হুবহু ট্যাগের সমান হলেই। নাহলে: stem-এ ট্যাগের
     * শব্দ/phrase থাকলেই (ইংরেজি ট্যাগে পুরো শব্দের সীমানা লাগে, যাতে
     * "since" ট্যাগ "sincerely"-তে না মেলে; বাংলা ট্যাগ শব্দের শুরু থেকে
     * মিলবে, শেষে প্রত্যয় চলবে — যেমন "সমাস" মিলবে "সমাসের"-এ, কিন্তু
     * শব্দের মাঝখানে নয়, যেমন "মান" মিলবে না "অনুমান"/"সমান"-এ)।
     *
     * কোন ট্যাগে মিলেছে (মিল না থাকলে null) — কার্ডে "মিলেছে ট্যাগ: …" দেখাতে।
     * groupHeading-ও stem-এর অংশ (2026-12-14): multi-part প্রশ্নে নিয়মের শব্দ
     * প্রায়ই হেডিংয়ে থাকে (যেমন "কারক নির্ণয় কর"), শুধু sub-question-এ নয় —
     * আগে হেডিং না দেখায় ওই প্রশ্নগুলোতে ভিডিও আসতই না।
     * exactMatch-এ আগের আচরণ অক্ষত: ট্যাগ শুধু প্রশ্নের সাথে, শুধু হেডিংয়ের
     * সাথে, বা হেডিং+প্রশ্ন মিলিয়ে — যেকোনো একটার সাথে হুবহু মিললেই হবে।
     */
    /** একটা ট্যাগ stem/heading-এ মিলেছে কিনা (exactMatch হলে হুবহু) */
    private fun tagHits(raw: String, stem: String, heading: String, combined: String, exact: Boolean): Boolean {
        val tag = normalizeForMatch(raw)
        if (tag.length < 2) return false
        if (exact) return stem == tag || heading == tag || combined == tag
        if (tag.all { it.code < 128 }) {
            return Regex("(^| )" + Regex.escape(tag) + "( |$)").containsMatchIn(combined)
        }
        // বাংলা phrase ট্যাগ ("নল ও চৌবাচ্চা", "তিনটি নল"): হুবহু পাশাপাশি না
        // থাকলেও অর্থবহ শব্দগুলো stem-এ থাকলেই মিল — নইলে টপিক-নামের phrase
        // ট্যাগ কখনোই মিলত না (প্রশ্নে "চৌবাচ্চা … নল" উল্টো ক্রমে থাকে)।
        val phraseStop = setOf("ও", "এর", "এবং", "আর", "বা")
        val parts = tag.split(" ").filter { it.isNotBlank() && it !in phraseStop }
        return parts.isNotEmpty() && parts.all { part ->
            // বাংলা ট্যাগ: শব্দের শুরু থেকে মিল (প্রত্যয় চলবে, মাঝখান নয়)
            Regex("(^| )" + Regex.escape(part)).containsMatchIn(combined)
        }
    }

    /** ঐচ্ছিক বিষয়-মিল: matchSubject ফাঁকা হলে যেকোনো বিষয়; দিলে প্রশ্নের
     *  বিষয় একই হতে হবে (নামের রূপভেদে সিরিয়াল-বাকেট মিললেও চলবে)। */
    private fun subjectHits(video: Video, questionSubject: String): Boolean {
        val want = (video.matchSubject as String?)?.trim().orEmpty()
        if (want.isBlank()) return true
        if (questionSubject.isBlank()) return false
        val w = normalizeForMatch(want); val q = normalizeForMatch(questionSubject)
        if (w == q || q.contains(w) || w.contains(q)) return true
        val wp = subjectOrderPriority(want); val qp = subjectOrderPriority(questionSubject)
        return wp < 100 && wp == qp
    }

    private val genericMatchTags = setOf(
        "মান", "নির্ণয়", "অংক", "অঙ্ক", "প্রশ্ন", "উত্তর", "কৌশল", "পদ্ধতি",
        "টেকনিক", "শর্টকাট", "সহজ", "নিয়ম", "সমাধান", "ব্যাখ্যা",
        "verb", "noun", "tense", "article"
    )

    fun matchedTag(
        video: Video, questionStem: String, groupHeading: String = "",
        questionSubject: String = ""
    ): String? {
        val stem = normalizeForMatch(questionStem)
        val heading = normalizeForMatch(groupHeading)
        val combined = listOf(heading, stem).filter { it.isNotBlank() }.joinToString(" ")
        if (combined.isBlank()) return null
        if (!subjectHits(video, questionSubject)) return null
        // exclude ট্যাগের কোনোটা থাকলে ভিডিও আসবে না
        val excludes = (video.excludeTags as List<String>?) ?: emptyList()
        if (excludes.any { tagHits(it, stem, heading, combined, exact = false) }) return null
        // একা generic ট্যাগ ("মান"/"অংক"/"কৌশল" জাতীয়) কখনো মিলবে না
        // (2026-12-16): টাইটেল থেকে অটো-ট্যাগে "সহজ মান"→"মান" হয়ে হাজারো
        // প্রশ্নে ভুল ভিডিও আসত। AND-এ generic বাদ দিয়ে বাকিগুলোই যাচাই হয়,
        // যাতে "মান + 1/x" জাতীয় জোড়া ট্যাগ ভেঙে না যায়। exactMatch-এ
        // ব্যবহারকারীর হুবহু-মিলের ইচ্ছা অক্ষত থাকে।
        val tags = ((video.tags as List<String>?) ?: emptyList())
            .filter { it.isNotBlank() }
            .filter { video.exactMatch || normalizeForMatch(it) !in genericMatchTags }
        if (tags.isEmpty()) return null
        val hits = tags.filter { tagHits(it, stem, heading, combined, video.exactMatch) }
        return if (video.matchAllTags && !video.exactMatch) {
            // AND: সব ট্যাগ মিললেই — যেমন মিশ্রণ + অনুপাত দুটোই লাগবে
            if (hits.size == tags.size) hits.joinToString(" + ") else null
        } else hits.firstOrNull()
    }

    fun matchesQuestion(
        video: Video, questionStem: String, groupHeading: String = "",
        questionSubject: String = ""
    ): Boolean = matchedTag(video, questionStem, groupHeading, questionSubject) != null

    fun matchingVideos(
        videos: List<Video>, questionStem: String, groupHeading: String = "",
        questionSubject: String = ""
    ): List<Video> = videos.filter { matchesQuestion(it, questionStem, groupHeading, questionSubject) }

    /**
     * টাইটেল (+টপিক) থেকে অটো ট্যাগ প্রস্তাব (2026-12-23 উন্নত):
     * আগে নামের প্রায় প্রতিটি শব্দ ট্যাগ হতো ("একটি", "হয়", "তিনটি" পর্যন্ত)।
     * এখন: বাংলা/English stopword বাদ, পরিচিত topic-phrase আগে, টপিকের নাম
     * phrase ট্যাগ, পাশাপাশি অর্থবহ শব্দের জোড়া ("তিনটি নল"), তারপর স্কোর
     * অনুযায়ী অর্থবহ একক শব্দ, সংখ্যা+একক থাকলে একটা। মোট সর্বোচ্চ ৫টা —
     * matchAllTags (AND) ডিফল্ট বলে বেশি ট্যাগ মানেই মিল কঠিন।
     * যেমন "একটি চৌবাচ্চা তিনটি নল দিয়ে…" + টপিক "নল ও চৌবাচ্চা"
     * → ["নল ও চৌবাচ্চা", "তিনটি নল", …]।
     */
    fun suggestTags(title: String, topic: String = ""): List<String> {
        val lower = title.lowercase()
        val known = listOf(
            "no sooner had", "scarcely had", "hardly had", "as soon as",
            "right form of verb", "passive voice", "active voice", "narration",
            // একা generic "verb"/"noun"/"tense"/"article" ইচ্ছে করে নেই (2026-12-14):
            // ওই এক শব্দ ট্যাগ হলে প্রায় সব ইংরেজি প্রশ্নেই ভুল মিল হয়ে যেত।
            "preposition", "conjunction", "adjective", "adverb", "pronoun",
            "synonym", "antonym",
            "while", "since", "unless", "until", "because of", "in spite of",
            "সমাস", "সন্ধি", "কারক", "বিভক্তি", "বাগধারা", "এক কথায় প্রকাশ",
            "সমার্থক", "বিপরীত", "উপসর্গ", "প্রত্যয়", "ধাতু", "বচন", "লিঙ্গ",
            // গণিতের পরিচিত টপিক-শব্দ/phrase
            "নল ও চৌবাচ্চা", "লসাগু", "গসাগু", "শতকরা", "অনুপাত", "মিশ্রণ",
            "লাভ ও ক্ষতি", "লাভ-ক্ষতি", "সরল সুদ", "চক্রবৃদ্ধি সুদ", "গড়",
            "বর্গমূল", "ঘনমূল", "ভগ্নাংশ", "দশমিক", "ত্রিভুজ", "চতুর্ভুজ",
            "বৃত্ত", "কোণ", "সমীকরণ", "উৎপাদক", "সূচক", "লগারিদম"
        )
        // লম্বা phrase জেতে: "adverb" থাকলে ভেতরের "verb", "pronoun" থাকলে "noun" নয়
        val matched = known.filter { lower.contains(it) }
            .filter { k -> known.none { other -> other != k && other.contains(k) && lower.contains(other) } }
        val found = matched
            .map { k -> title.substring(lower.indexOf(k), lower.indexOf(k) + k.length) }

        // stopword: ব্যাকরণের ভরাট শব্দ, প্রশ্নের ভঙ্গি, ভিডিও-শিরোনামের ভরাট —
        // এগুলো ট্যাগ হলে প্রায় সব প্রশ্নেই ভুল মিল হয়
        val stop = setOf(
            "চেনার", "উপায়", "কীভাবে", "কিভাবে", "শিখুন", "শেখা", "সহজ", "সহজে",
            "নিয়ম", "ক্লাস", "ভিডিও", "পার্ট", "part", "class", "video",
            "the", "a", "an", "of", "in", "on", "to", "for", "and", "or",
            "is", "are", "was", "were", "be", "been", "with", "from", "by",
            "how", "what", "which", "when", "where", "why", "this", "that",
            "একটি", "একটা", "একটির", "একটিরও", "হয়", "হবে", "হলো", "হলে", "হয়ে",
            "করে", "করা", "করলে", "করুন", "করতে", "করেন", "করেছে", "করেছিল",
            "দিয়ে", "দেওয়া", "দিলে", "থেকে", "মধ্যে", "জন্য", "সাথে", "সঙ্গে",
            "এবং", "ও", "এর", "এ", "তে", "কে", "র", "টি", "টা", "গুলো", "গুলি",
            "যথাক্রমে", "একসঙ্গে", "একসাথে", "কত", "কী", "কি", "কোন", "কোনটি",
            "নিচের", "সঠিক", "যদি", "তবে", "তাহলে", "আর", "বা", "অথবা", "কিন্তু",
            "সব", "মাত্র", "মিনিটে", "জানুন", "বুঝুন", "দেখুন", "আসুন",
            "পূর্ণ", "পারে", "পারবে", "যায়", "যাবে", "থাকে", "থাকবে", "আছে",
            "ছিল", "নয়", "না", "নি", "লাগবে", "লাগে", "হতে", "হওয়া",
            // generic ভরাট শব্দ ট্যাগ হলে ভুল মিল হবেই (2026-12-16: "সহজ মান"→"মান")
            "মান", "নির্ণয়", "অংক", "অঙ্ক", "প্রশ্ন", "উত্তর", "কৌশল", "পদ্ধতি",
            "টেকনিক", "শর্টকাট", "সমাধান", "ব্যাখ্যা",
            // একক একা ট্যাগ নয় (সংখ্যা+একক জোড়া হিসেবে নিচে আসে)
            "ঘণ্টা", "ঘণ্টায়", "মিনিট", "সেকেন্ড", "টাকা", "কেজি", "গ্রাম",
            "লিটার", "মিটার", "কিমি"
        )
        val genericAlone = setOf(
            "verb", "noun", "tense", "article",
            "মান", "নির্ণয়", "অংক", "অঙ্ক", "প্রশ্ন", "উত্তর", "কৌশল", "পদ্ধতি",
            "টেকনিক", "শর্টকাট", "সমাধান", "ব্যাখ্যা"
        )
        // সংখ্যা-শব্দ একা ট্যাগ নয়, কিন্তু অর্থবহ শব্দের আগে phrase হয় ("তিনটি নল")
        val numberWords = setOf(
            "এক", "দুই", "তিন", "চার", "পাঁচ", "ছয়", "সাত", "আট", "নয়", "দশ",
            "দুটি", "তিনটি", "চারটি", "পাঁচটি", "ছয়টি", "সাতটি", "আটটি",
            "দুইটি", "উভয়", "প্রথম", "দ্বিতীয়", "তৃতীয়"
        )
        val rawWords = title.split(Regex("[\\s,।|/\\-–—:;()\\[\\]{}'\"?]+"))
            .map { it.trim() }.filter { it.isNotBlank() }
        fun meaningful(w: String): Boolean {
            val lw = w.lowercase()
            return w.length >= 2 && lw !in stop && lw !in genericAlone &&
                lw !in numberWords && !w.all { it.isDigit() || it in "০১২৩৪৫৬৭৮৯.,%" }
        }

        val result = ArrayList<String>()
        fun add(tag: String) {
            val t = tag.trim()
            if (t.isBlank() || result.size >= 5) return
            if (result.none { it.equals(t, true) }) result.add(t)
        }

        // ১) টপিকের নাম phrase ট্যাগ (টপিকের keyword-ই সবচেয়ে নির্ভরযোগ্য মিল;
        //    phrase-মিল শব্দ ধরে ধরে হয়, তাই "নল ও চৌবাচ্চা" stem-এ শব্দ দুটো
        //    আলাদা জায়গায় থাকলেও মিলবে — tagHits দেখো)
        val cleanTopic = topic.trim()
        if (cleanTopic.isNotBlank() && cleanTopic.lowercase() !in genericAlone &&
            cleanTopic.split(Regex("\\s+")).any { meaningful(it) }) {
            add(cleanTopic)
        }
        // ২) পরিচিত phrase/keyword
        found.forEach { add(it) }
        // ৩) পাশাপাশি অর্থবহ জোড়া phrase ("তিনটি নল", "সরল সুদ" জাতীয়);
        //    সংখ্যা-শব্দ + অর্থবহ শব্দও চলবে, দুটোই stopword হলে নয়
        var bigrams = 0
        for (i in 0 until rawWords.size - 1) {
            if (bigrams >= 2 || result.size >= 5) break
            val a = rawWords[i]; val b = rawWords[i + 1]
            val ok = (meaningful(a) && meaningful(b)) ||
                (a.lowercase() in numberWords && meaningful(b))
            if (!ok) continue
            val phrase = "$a $b"
            if (result.any { it.contains(phrase, true) || phrase.contains(it, true) }) continue
            add(phrase); bigrams++
        }
        // ৪) অর্থবহ একক শব্দ স্কোর অনুযায়ী: টপিকে থাকলে আগে, লম্বা/আগের শব্দ আগে।
        //    phrase-এর ভেতরে already থাকা শব্দ আবার নয় (AND-এ অকারণ ভারী হয়)
        val topicLower = cleanTopic.lowercase()
        val singles = rawWords.withIndex()
            .filter { meaningful(it.value) }
            .filter { w -> result.none { it.equals(w.value, true) || it.contains(w.value, true) } }
            .distinctBy { it.value.lowercase() }
            .sortedByDescending { w ->
                (if (topicLower.contains(w.value.lowercase())) 4 else 0) +
                    (if (w.value.length >= 5) 2 else 0) +
                    (if (w.index < 4) 1 else 0)
            }
        singles.forEach { add(it.value) }
        // ৫) সংখ্যা+একক থাকলে একটা ("২৪ ঘণ্টা", "৫০ টাকা", "২০%")
        if (result.size < 5) {
            val numUnit = Regex("([0-9০-৯]+(?:\\.[0-9০-৯]+)?)\\s*(ঘণ্টা|মিনিট|সেকেন্ড|টাকা|কেজি|গ্রাম|লিটার|মিটার|কিমি|%)")
                .find(title)
            if (numUnit != null) add(numUnit.groupValues[1] + " " + numUnit.groupValues[2])
        }
        return result.filterNot { it.lowercase() in genericAlone }.take(5)
    }
}
