package com.hanif.smartstudy.data.model

import com.google.gson.annotations.SerializedName

/* ─────────────────────────────────────────────────────────────────────────
   GAS action=getReferenceData রেসপন্সের data.{subjects,topics,subtopics,tags,
   posts,institutions} — ফিল্ড-নাম Admin App-এর সাথে হুবহু মিলিয়ে রাখা হলো
   (দেখো smart-study-admin-app: ReferenceManagerTab.jsx NAME_KEY/ID_KEY,
   ExamAppearancesTab.jsx)। এই ফাইলে plain Gson @SerializedName যথেষ্ট —
   Firebase Quiz/QBank/Study-এর মতো legacy কলাম-নাম ভ্যারিয়েন্ট এখানে নেই,
   কারণ এই টেবিলগুলো Phase 5-এই নতুন করে বানানো, পুরনো নাম-বিশৃঙ্খলা নেই।
   ───────────────────────────────────────────────────────────────────────── */

data class SubjectRef(
    @SerializedName("subject_id")   val subjectId : String? = null,
    @SerializedName("subject_name") val name      : String? = null,
    @SerializedName("sheet")        val sheet     : String? = null,
    // ⚠️ নতুন: Subjects শিটে যোগ করা "tag_id" কলাম (যেমন "TAG01") — Tags
    // রেফারেন্স-শিটের tag_id-কে পয়েন্ট করে (TAG01 → tag_name="Job")। খালি থাকলে
    // এই subject-এ audience-ফিল্টার প্রযোজ্য না (সবাই দেখবে) — দেখো
    // AudienceFilter.subjectVisibleForUser()।
    @SerializedName("tag_id")       val tagId     : String? = null
)

data class TopicRef(
    @SerializedName("topic_id")   val topicId   : String? = null,
    @SerializedName("subject_id") val subjectId : String? = null,
    @SerializedName("topic_name") val name      : String? = null,
    // ⚠️ FIX: আগে এই দুটো Int? ছিল — কিন্তু যেই topic-এ এখনো কোনো প্রশ্ন ট্যাগ হয়নি
    // (rebuildIndex-এর পরে নতুন যোগ হওয়া topic), GAS সেই সেলের জন্য খালি স্ট্রিং "" পাঠায়
    // (null না)। Gson "" কে Int-এ পার্স করতে গেলে crash করত (NumberFormatException) —
    // আর যেহেতু পুরো getReferenceData রেসপন্স একটাই fromJson() কলে পার্স হয়, এই একটা
    // topic-এর crash-ই পুরো Subjects+Topics sync ব্যর্থ করে দিত (দেখো GasContentService.
    // fetchReferenceData-এর catch ব্লক — silently null রিটার্ন করত)। এখন String? রাখা
    // হলো (Gson সংখ্যা/স্ট্রিং দুটোই String-এ নিরাপদে পড়তে পারে), আসল Int কনভার্শন
    // EntityExtensions.kt-এর toEntity()-তে toIntOrNull() দিয়ে ডিফেন্সিভলি হয় —
    // এই একই প্যাটার্ন এই ফাইলেরই অন্য জায়গায় (QuestionEntity.subIndex) আগে থেকেই আছে।
    // ── Admin-এর সেট করা টপিক-সিরিয়াল (Topics ট্যাবের "sort_order" কলাম, GAS setTopicOrder)।
    // String? — অন্য কলামগুলোর মতোই: খালি সেল "" হিসেবে আসে, Int? হলে Gson crash করত।
    // খালি/০/অ-সংখ্যা = "সিরিয়াল দেওয়া নেই" (নামের ক্রমে শেষে যায়) ──
    @SerializedName("sort_order") val sortOrder : String? = null,
    @SerializedName("row_start")  val rowStart  : String? = null,
    @SerializedName("row_count")  val rowCount  : String? = null,
    // ── FIX ("Article: 74 প্রশ্ন" দেখাতো, Quiz শুরু করলে ভিতরে ২৩টা — মূল কারণ):
    // GAS-এর rebuildIndex Quiz/QBank/Study প্রতিটার জন্য আলাদা row_count_<sheet>
    // কলাম বসায় (Topics ট্যাবের একই topic_id একাধিক sheet-এ থাকতে পারে, প্রতিটার
    // নিজের প্রশ্ন-সংখ্যা আলাদা)। কিন্তু উপরের generic row_count কলামে rebuildIndex
    // সবসময় সবচেয়ে শেষে প্রসেস হওয়া sheet-এর (Study) মান বসায় (legacy backward-compat
    // কলাম, একবারই ওভাররাইট হয়) — তাই এতদিন Quiz/QBank মোডেও ভুলে Study sheet-এর
    // কাউন্ট দেখানো হচ্ছিল। এখন সঠিক per-sheet কলাম আলাদাভাবে পড়া হচ্ছে, আর
    // QuizViewModel.navigateToSubjectLazy() বর্তমান StudyMode অনুযায়ী সঠিকটা বেছে নেয়। ──
    @SerializedName("row_count_quiz")  val rowCountQuiz  : String? = null,
    @SerializedName("row_count_qbank") val rowCountQbank : String? = null,
    @SerializedName("row_count_study") val rowCountStudy : String? = null
)

data class SubTopicRef(
    @SerializedName("subtopic_id")   val subtopicId : String? = null,
    @SerializedName("topic_id")      val topicId    : String? = null,
    @SerializedName("subtopic_name") val name       : String? = null
)

data class TagRef(
    @SerializedName("tag_id")   val tagId : String? = null,
    @SerializedName("tag_name") val name  : String? = null
)

data class PostRef(
    @SerializedName("post_id")   val postId : String? = null,
    @SerializedName("post_name") val name   : String? = null,
    // Admin-সেট সিরিয়াল (Posts ট্যাবের "sort_order", GAS setReferenceOrder); Number/String দুটোই আসতে পারে
    @SerializedName("sort_order") val sortOrder : Any? = null
)

data class InstitutionRef(
    @SerializedName("institution_id")   val institutionId : String? = null,
    @SerializedName("institution_name") val name           : String? = null,
    @SerializedName("sort_order")       val sortOrder      : Any?    = null
)

data class ExamAppearanceRef(
    @SerializedName("appearance_id")  val appearanceId  : String? = null,
    @SerializedName("question_id")    val questionId    : String? = null,
    @SerializedName("post_id")        val postId        : String? = null,
    @SerializedName("institution_id") val institutionId : String? = null,
    // ⚠️ CdnService.fetchReferenceJson CaseInsensitiveGson ব্যবহার করে, যেটা "year" কী-কে "Year" বানিয়ে
    // দেয় (QBank-এর কলামের জন্য) — তাই alternate না থাকলে সাল সবসময় null হয়ে যেত।
    @SerializedName("year", alternate = ["Year", "YEAR"]) val year : String? = null,
    // ── QBank কার্ডের MCQ/লিখিত সংখ্যা ঠিক রাখতে (GAS publish এই কী যোগ করে): "W" = লিখিত, "M" = MCQ।
    // Room-এ প্রশ্ন ডাউনলোড না থাকলেও ধরন জানা যায়। পুরনো JSON-এ এই কী না থাকলে null — কোনো সমস্যা নেই।
    // (Room schema বদলায়নি — ধরনগুলো util/QBankTypeStore-এ আলাদা ফাইলে থাকে) ──
    @SerializedName("qtype", alternate = ["Qtype", "QTYPE"]) val qtype : String? = null
)

/* ─────────────────────────────────────────────────────────────────────────
   QBank ইনডেক্স+শার্ড (ধাপ ১ — অ্যাপ, 2026-12-11):
   `qbank-index.json` — পুরো exam-appearances (৩৬ হাজার+ সারি) না নামিয়ে
   হোমের তালিকা বানানোর জন্য ছোট সূচি। প্রতি পদের (postId) appearance-সারি
   আলাদা শার্ড ফাইল `appearances/<postId>.json`-এ থাকে; ইনডেক্সে শুধু
   তালিকা বানাতে যা লাগে তাই থাকে — প্রতিষ্ঠান×সাল×ধরনের সংখ্যা + শার্ডের
   hash + ক্রমের rank। প্রশ্নের ID ইনডেক্সে নেই (নইলে ইনডেক্সটাই বড় হবে) —
   পেপার খুললে ID Room থেকে আসে (দেখো QuizViewModel.resolvePaperQuestionIds)।
   ফাইলটা না থাকলে (পুরনো publish) অ্যাপ আগের মতো বাল্ক
   exam-appearances.json দিয়েই চলে — কোনো ভাঙন নেই।
   ── Phase 2 (publish-side) চুক্তি ──
   • `version` = manifest version-এর সমান হতে হবে; না মিললে অ্যাপ ইনডেক্স
     বাতিল করে বাল্ক পথে যাবে।
   • `papers` = একই (institutionId, year)-এর সব appearance-রো এক করে
     গোনা: mcq/written = ধরন-ভাগের পরের চূড়ান্ত সংখ্যা (qbankPapers-এর
     মতোই — typeMap + majority-fallback); year = appearance-রো-র year
     স্ট্রিং হুবহু (\"২০১৯\"/\"2019\" যেমন আসে তেমন)।
   • `addedRank` = ওই পত্রের প্রশ্নগুলোর মধ্যে সবচেয়ে বড় rank —
     qbankPapers-এর মতোই: max(appearanceRank(appearanceId)) > 0 হলে সেটা,
     নইলে max(questionRank(questionId)), নইলে 0। তালিকার ক্রম এটার ওপরেই
     নির্ভর করে (sortQBankPapers), তাই ভুল rank = ভুল ক্রম।
   • `hash` = শার্ড ফাইলের content hash (বদলালেই বদলায়) — অ্যাপ এটা দিয়ে
     বোঝে কোন পদের শার্ড আবার নামাতে হবে।
   ───────────────────────────────────────────────────────────────────────── */
data class QBankIndex(
    @SerializedName("version") val version : Int = 0,
    @SerializedName("posts")   val posts   : Map<String, QBankIndexPost> = emptyMap()
)

data class QBankIndexPost(
    @SerializedName("shard")  val shard  : String = "",
    @SerializedName("hash")   val hash   : String = "",
    @SerializedName("papers") val papers : List<QBankIndexPaper> = emptyList()
)

data class QBankIndexPaper(
    @SerializedName("institutionId") val institutionId : String = "",
    @SerializedName("year")          val year          : String = "",
    @SerializedName("mcq")           val mcq           : Int = 0,
    @SerializedName("written")       val written       : Int = 0,
    @SerializedName("addedRank")     val addedRank     : Long = 0L
)

/** GAS action=getReferenceData → {"status":"success","data":{...}} এর "data" অংশ */
data class ReferenceData(
    val subjects     : List<SubjectRef>     = emptyList(),
    val topics       : List<TopicRef>       = emptyList(),
    val subtopics    : List<SubTopicRef>    = emptyList(),
    val tags         : List<TagRef>         = emptyList(),
    val posts        : List<PostRef>        = emptyList(),
    val institutions : List<InstitutionRef> = emptyList()
) {
    fun isEmpty() = subjects.isEmpty() && topics.isEmpty() && subtopics.isEmpty() &&
            tags.isEmpty() && posts.isEmpty() && institutions.isEmpty()
}
