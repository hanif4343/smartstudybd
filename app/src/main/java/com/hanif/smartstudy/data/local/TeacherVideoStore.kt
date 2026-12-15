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
        val matchSubject: String = ""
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
        val loaded = if (json.isNullOrBlank()) emptyList()
        else (gson.fromJson<MutableList<Video>>(json, videoType) ?: mutableListOf())
            // পুরনো JSON-এ coverPath/tags field নেই — Gson সেটা null বসায়, normalize করো
            .map {
                it.copy(
                    coverPath = (it.coverPath as String?) ?: "",
                    tags = (it.tags as List<String>?)?.filter { t -> t.isNotBlank() } ?: emptyList(),
                    excludeTags = (it.excludeTags as List<String>?)?.filter { t -> t.isNotBlank() } ?: emptyList(),
                    matchSubject = (it.matchSubject as String?) ?: ""
                )
            }
            .sortedByDescending { it.createdAt }
        cachedVideos = loaded
        loaded
    } catch (e: Exception) { emptyList() }

    suspend fun addVideo(context: Context, video: Video) {
        val list = loadVideos(context).toMutableList()
        list.removeAll { it.url == video.url && it.kind == video.kind &&
            it.subjectName == video.subjectName && it.topicName == video.topicName &&
            it.category == video.category }
        list.add(0, video)
        context.dataStore.edit { it[KEY_VIDEOS] = gson.toJson(list) }
        cachedVideos = list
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

    /**
     * ভিডিও এডিট সেভ (মালিকের নির্দেশ 2026-12-16) — কার্ডের edit icon থেকে
     * বদলানো title/বিষয়/টপিক/লিংক/ট্যাগ/কভার একই id-তে ডাটাবেজে (DataStore)
     * লেখা হয়, তাই অ্যাপ বন্ধ করে খুললেও পরিবর্তন থাকে। কভার বদলালে
     * পুরনো কভার ফাইল মুছে যায়।
     */
    suspend fun updateVideo(context: Context, updated: Video) {
        val list = loadVideos(context).map {
            if (it.id == updated.id) {
                if (it.coverPath.isNotBlank() && it.coverPath != updated.coverPath)
                    runCatching { File(it.coverPath).delete() }
                updated
            } else it
        }
        context.dataStore.edit { it[KEY_VIDEOS] = gson.toJson(list) }
        cachedVideos = list
    }

    suspend fun deleteVideo(context: Context, id: String) {
        cachedVideos = null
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
    private val punctRegex = Regex("[^\\p{L}\\p{N} ]")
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
     * "since" ট্যাগ "sincerely"-তে না মেলে; বাংলা ট্যাগে অংশ-মিল চলবে,
     * যেমন "সমাস" মিলবে "সমাসের"-এও)।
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
        return if (exact) stem == tag || heading == tag || combined == tag
        else if (tag.all { it.code < 128 }) {
            Regex("(^| )" + Regex.escape(tag) + "( |$)").containsMatchIn(combined)
        } else combined.contains(tag)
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
        val tags = ((video.tags as List<String>?) ?: emptyList()).filter { it.isNotBlank() }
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
     * টাইটেল থেকে অটো ট্যাগ প্রস্তাব। পরিচিত grammar-phrase আগে
     * ("no sooner had", "while", "since"…), তারপর টাইটেলের অর্থবহ শব্দ —
     * "চেনার উপায়/কীভাবে/শিখুন" জাতীয় ভরাট শব্দ বাদ। যেমন
     * "Adjective চেনার উপায়" → ["Adjective"]।
     */
    fun suggestTags(title: String): List<String> {
        val lower = title.lowercase()
        val known = listOf(
            "no sooner had", "scarcely had", "hardly had", "as soon as",
            "right form of verb", "passive voice", "active voice", "narration",
            // একা generic "verb"/"noun"/"tense"/"article" ইচ্ছে করে নেই (2026-12-14):
            // ওই এক শব্দ ট্যাগ হলে প্রায় সব ইংরেজি প্রশ্নেই ভুল মিল হয়ে যেত।
            // phrase ("right form of verb", "passive voice") আগের মতোই থাকে।
            "preposition", "conjunction", "adjective", "adverb", "pronoun",
            "synonym", "antonym",
            "while", "since", "unless", "until", "because of", "in spite of",
            "সমাস", "সন্ধি", "কারক", "বিভক্তি", "বাগধারা", "এক কথায় প্রকাশ",
            "সমার্থক", "বিপরীত", "উপসর্গ", "প্রত্যয়", "ধাতু", "বচন", "লিঙ্গ"
        )
        // লম্বা phrase জেতে: "adverb" থাকলে ভেতরের "verb", "pronoun" থাকলে "noun" নয়
        val matched = known.filter { lower.contains(it) }
            .filter { k -> known.none { other -> other != k && other.contains(k) && lower.contains(other) } }
        val found = matched
            .map { k -> title.substring(lower.indexOf(k), lower.indexOf(k) + k.length) }
        val stop = setOf(
            "চেনার", "উপায়", "কীভাবে", "কিভাবে", "শিখুন", "শেখা", "সহজ", "সহজে",
            "নিয়ম", "ক্লাস", "ভিডিও", "পার্ট", "part", "class", "video", "the",
            "a", "an", "of", "in", "on", "to", "for", "and", "or", "এর", "ও",
            "করে", "করুন", "জানুন", "বুঝুন", "সব", "মাত্র", "মিনিটে"
        )
        // টাইটেলের আলাদা শব্দ থেকেও একা generic শব্দ ট্যাগ হবে না (উপরের কারণেই)
        val genericAlone = setOf("verb", "noun", "tense", "article")
        val words = title.split(Regex("[\\s,।|/\\-–—:;()\\[\\]]+"))
            .map { it.trim() }
            .filter { it.length >= 3 && it.lowercase() !in stop && it.lowercase() !in genericAlone }
            .filter { w -> found.none { it.equals(w, true) || it.contains(w, true) } }
        return (found + words).distinctBy { it.lowercase() }
            .filterNot { it.lowercase() in genericAlone }.take(6)
    }
}
