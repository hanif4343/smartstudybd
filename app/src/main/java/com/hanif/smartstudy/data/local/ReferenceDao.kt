package com.hanif.smartstudy.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction

/**
 * Subjects/Topics/SubTopics/Tags/Posts/Institutions/Exam_Appearances — ৭টা ছোট reference-টেবিলের
 * জন্য একটাই Dao (Admin App-এর ReferenceManagerTab.jsx যেমন ৬টা আলাদা পেজের বদলে একটাই
 * reusable UI ব্যবহার করে, এখানেও সেই একই স্পিরিট — ছোট টেবিলগুলো একসাথে বাল্ক-ফেচ/রিফ্রেশ হয়)।
 */
@Dao
interface ReferenceDao {

    // ── Subjects ──────────────────────────────────────────────────────────
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSubjects(items: List<SubjectEntity>)

    @Query("SELECT * FROM subjects ORDER BY name")
    suspend fun getAllSubjects(): List<SubjectEntity>

    // 🆕 Unified Subject (S01...): একটা subject এখন একাধিক sheet-এ থাকতে পারে, তাই `sheet`
    // কলামে "Quiz,QBank,Study" / "Quiz,Study" ধরনের কমা-সেপারেটেড মান আসে। আগের `sheet = :sheet`
    // (exact match) শুধু ঠিক "Quiz" লেখা subject-ই ধরত — বাকি সব subject লিস্ট থেকে হারিয়ে
    // যেত (Quiz-এ মাত্র ৩টা subject দেখানোর আসল কারণ এটাই)। এখন কমা-লিস্টের যেকোনো একটা
    // মিললেই ধরা হয় (পুরনো একক মান "Quiz" ইত্যাদিও আগের মতোই কাজ করে)। LIKE ASCII-তে
    // case-insensitive, তাই "Quiz"/"QUIZ" দুটোতেই মেলে।
    @Query("SELECT * FROM subjects WHERE (',' || REPLACE(sheet, ' ', '') || ',') LIKE ('%,' || :sheet || ',%') ORDER BY name")
    suspend fun getSubjectsBySheet(sheet: String): List<SubjectEntity>

    // ── FIX ("যেই টপিক/সাবজেক্ট ফাঁকা সেটা দেখানোর দরকার কী?"): আগে "০ প্রশ্ন" নিয়েই
    // টপিক/সাবজেক্ট লিস্টে দেখানো হতো (numeric bug ফিক্সের পর অন্তত সংখ্যাটা সঠিক
    // ছিল, কিন্তু ফাঁকা এন্ট্রি তবু দেখা যেত)। এই তিনটা কোয়েরি — প্রতি sheet-এর জন্য
    // একটা করে (SQL-এ কলাম-নাম প্যারামিটারাইজ করা যায় না বলে ৩টা আলাদা) — ওই
    // subjectId গুলো ফেরত দেয় যাদের অন্তত একটা topic-এ বর্তমান sheet-এ সত্যিই প্রশ্ন
    // আছে (navigateToSubjectLazy-এর ঠিক একই fallback-লজিক — তিনটা per-sheet কলামই
    // ০ হলে legacy rowCount দিয়ে বিচার করে, যাতে rebuildIndex-এর পুরনো ভার্সনের ডেটার
    // জন্যও সঠিক থাকে)। rebuildSubjectsLazy() এই সেট দিয়ে খালি সাবজেক্ট বাদ দেয়। ──
    @Query("""
        SELECT DISTINCT subjectId FROM topics
        WHERE rowCountQuiz > 0
           OR (rowCountQuiz = 0 AND rowCountQbank = 0 AND rowCountStudy = 0 AND rowCount > 0)
    """)
    suspend fun getSubjectIdsWithContentQuiz(): List<String>

    @Query("""
        SELECT DISTINCT subjectId FROM topics
        WHERE rowCountQbank > 0
           OR (rowCountQuiz = 0 AND rowCountQbank = 0 AND rowCountStudy = 0 AND rowCount > 0)
    """)
    suspend fun getSubjectIdsWithContentQbank(): List<String>

    @Query("""
        SELECT DISTINCT subjectId FROM topics
        WHERE rowCountStudy > 0
           OR (rowCountQuiz = 0 AND rowCountQbank = 0 AND rowCountStudy = 0 AND rowCount > 0)
    """)
    suspend fun getSubjectIdsWithContentStudy(): List<String>

    // ── Admin Subject/Topic ডিলিট ইনস্ট্যান্ট দেখানোর জন্য — নাম দিয়ে subjectId
    // রিজলভ করতে হয় (deleteByIds/deleteReferenceId-এর id-ভিত্তিক API নাম নেয় না) ──
    // 🆕 Unified: sheet কমা-লিস্ট হতে পারে — getSubjectsBySheet()-এর মতোই contains-match
    @Query("SELECT * FROM subjects WHERE (',' || REPLACE(sheet, ' ', '') || ',') LIKE ('%,' || :sheet || ',%') AND name = :name LIMIT 1")
    suspend fun getSubjectByName(sheet: String, name: String): SubjectEntity?

    @Query("DELETE FROM subjects")
    suspend fun deleteAllSubjects()

    @Query("DELETE FROM subjects WHERE subjectId = :subjectId")
    suspend fun deleteSubjectById(subjectId: String)

    // ── Topics ────────────────────────────────────────────────────────────
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTopics(items: List<TopicEntity>)

    @Query("SELECT * FROM topics WHERE subjectId = :subjectId ORDER BY name")
    suspend fun getTopicsForSubject(subjectId: String): List<TopicEntity>

    @Query("SELECT * FROM topics WHERE subjectId = :subjectId AND name = :name LIMIT 1")
    suspend fun getTopicByName(subjectId: String, name: String): TopicEntity?

    @Query("SELECT * FROM topics ORDER BY name")
    suspend fun getAllTopics(): List<TopicEntity>

    // ── Admin টপিক-সিরিয়াল (দেখো util/TopicOrdering) ──
    @Query("UPDATE topics SET sortOrder = :order WHERE topicId = :topicId")
    suspend fun setTopicSortOrder(topicId: String, order: Int)

    @Transaction
    suspend fun setTopicSortOrders(order: Map<String, Int>) {
        order.forEach { (id, n) -> setTopicSortOrder(id, n) }
    }

    @Query("SELECT * FROM topics WHERE topicId = :topicId LIMIT 1")
    suspend fun getTopicById(topicId: String): TopicEntity?

    @Query("DELETE FROM topics")
    suspend fun deleteAllTopics()

    @Query("DELETE FROM topics WHERE topicId = :topicId")
    suspend fun deleteTopicById(topicId: String)

    @Query("DELETE FROM topics WHERE subjectId = :subjectId")
    suspend fun deleteTopicsBySubjectId(subjectId: String)

    // ── SubTopics ─────────────────────────────────────────────────────────
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSubTopics(items: List<SubTopicEntity>)

    @Query("SELECT * FROM subtopics WHERE topicId = :topicId ORDER BY name")
    suspend fun getSubTopicsForTopic(topicId: String): List<SubTopicEntity>

    @Query("SELECT * FROM subtopics ORDER BY name")
    suspend fun getAllSubTopics(): List<SubTopicEntity>

    @Query("DELETE FROM subtopics")
    suspend fun deleteAllSubTopics()

    @Query("DELETE FROM subtopics WHERE topicId = :topicId")
    suspend fun deleteSubTopicsByTopicId(topicId: String)

    @Query("DELETE FROM subtopics WHERE topicId IN (SELECT topicId FROM topics WHERE subjectId = :subjectId)")
    suspend fun deleteSubTopicsBySubjectId(subjectId: String)

    // ── FIX ("সাবজেক্ট/টপিক ডিলিট হচ্ছে না" বাগ, মূল কারণ): Subject/Topic-এর আন্ডারের সব
    // প্রশ্ন ডিলিট হলেও SubjectListScreen/SubTopicListScreen যেই "subjects"/"topics"
    // reference-টেবিল থেকে পড়ে, সেটা আগে কখনো ছোঁয়াই হতো না — তাই খালি Subject/Topic
    // এন্ট্রিটা তালিকায় থেকেই যেত। এই দুটো cascade delete দিয়ে reference-টেবিল থেকেও
    // (তার আন্ডারের topics/subtopics-সহ) সাথে সাথে সরিয়ে দেওয়া হয়, @Transaction দিয়ে
    // atomic (মাঝপথে fail হলে আংশিক ডিলিট থেকে যাবে না) ──
    @Transaction
    suspend fun deleteSubjectCascade(subjectId: String) {
        deleteSubTopicsBySubjectId(subjectId)
        deleteTopicsBySubjectId(subjectId)
        deleteSubjectById(subjectId)
    }

    @Transaction
    suspend fun deleteTopicCascade(topicId: String) {
        deleteSubTopicsByTopicId(topicId)
        deleteTopicById(topicId)
    }

    // ── Admin Rename (Subject/Topic) — UI (SubjectListScreen/SubTopicListScreen) এই দুই
    // টেবিল থেকেই পড়ে, তাই rename-এর পর এখানকার name কলামই সাথে সাথে বদলাতে হয় ──
    @Query("UPDATE subjects SET name = :newName WHERE subjectId = :subjectId")
    suspend fun renameSubjectById(subjectId: String, newName: String)

    @Query("UPDATE topics SET name = :newName WHERE topicId = :topicId")
    suspend fun renameTopicById(topicId: String, newName: String)

    // ── Admin "Move Topic" (ফাইল ম্যানেজারের মতো, অন্য Subject-এ) ──
    // sortOrder = 0: নতুন subject-এ পুরনো subject-এর সিরিয়াল-নম্বর অর্থহীন — সিরিয়াল-ছাড়া
    // হয়ে নামের ক্রমে বসে (GAS moveTopic-ও "sort_order" সেল খালি করে, তাই sync-এর পরও একই)
    @Query("UPDATE topics SET subjectId = :newSubjectId, sortOrder = 0 WHERE topicId = :topicId")
    suspend fun reparentTopic(topicId: String, newSubjectId: String)

    // ── FIX ("সাবজেক্টে টপিক-সংখ্যা / টপিকে প্রশ্ন-সংখ্যা বেমিল দেখাচ্ছে", "move করার পর
    // কাউন্ট রিয়েল-টাইম আপডেট হয় না", "Article: 74 প্রশ্ন দেখাতো Quiz-এ ঢুকলে ভিতরে ২৩টা"):
    // rowCount কলাম শুধু syncReferenceData() (GAS থেকে, পর্যায়ক্রমে) দিয়ে বসতো — কোনো
    // move/delete-এর সময় local ভাবে এটা কখনো ছোঁয়াই হতো না। এছাড়াও একই topic_id
    // Quiz/QBank/Study — তিনটা sheet-এই আলাদা প্রশ্ন-সংখ্যা থাকতে পারে, তাই একটা মাত্র
    // generic rowCount কলামে সব sheet-এর জন্য একই সংখ্যা বসানো ভুল ছিল। এখন প্রতিটা
    // sheet-এর জন্য আলাদা আপডেট-মেথড — ContentRepository.refreshTopicRowCount() move-এর
    // সাথে সাথেই dao.countByTopicId() দিয়ে Room থেকে লাইভ কাউন্ট গুনে সঠিক sheet-এর
    // কলামে বসিয়ে দেয় (+ legacy rowCount-ও fallback হিসেবে সিঙ্কে রাখে) — বাকি সব ফিল্ড
    // (name, subjectId, order ইত্যাদি) অক্ষত থাকে। ──
    @Query("UPDATE topics SET rowCount = :count WHERE topicId = :topicId")
    suspend fun updateTopicRowCount(topicId: String, count: Int)

    @Query("UPDATE topics SET rowCountQuiz = :count WHERE topicId = :topicId")
    suspend fun updateTopicRowCountQuiz(topicId: String, count: Int)

    @Query("UPDATE topics SET rowCountQbank = :count WHERE topicId = :topicId")
    suspend fun updateTopicRowCountQbank(topicId: String, count: Int)

    @Query("UPDATE topics SET rowCountStudy = :count WHERE topicId = :topicId")
    suspend fun updateTopicRowCountStudy(topicId: String, count: Int)

    @Query("UPDATE subtopics SET topicId = :targetTopicId WHERE topicId = :sourceTopicId")
    suspend fun reassignSubTopics(sourceTopicId: String, targetTopicId: String)

    /** destination Subject-এ same নামের Topic আগে থেকে থাকলে merge — sourceTopicId-এর
     *  subtopics/questions সব targetTopicId-তে চলে যায়, সোর্স Topic-এর reference-রো
     *  ডিলিট হয়ে যায় (এখানে শুধু reference-টেবিল অংশ; questions টেবিল আলাদা করে
     *  QuestionDao.moveQuestionsByTopicId দিয়ে আপডেট হয় — ContentRepository দেখো)। */
    @Transaction
    suspend fun mergeTopicCascade(sourceTopicId: String, targetTopicId: String) {
        reassignSubTopics(sourceTopicId, targetTopicId)
        deleteTopicById(sourceTopicId)
    }

    // ── "নতুন Topic যোগ করে Move" — অস্থায়ী লোকাল topicId (adminAddQuestion-এর
    // localId প্যাটার্নের মতোই) ব্যাকগ্রাউন্ডে GAS-এর addReferenceItem দেওয়া আসল
    // topicId দিয়ে replace করে (Room-এর PK topicId বলে "update" না, delete+insert)। ──
    @Transaction
    suspend fun replaceTopicId(oldTopicId: String, newTopicId: String) {
        val old = getTopicById(oldTopicId) ?: return
        deleteTopicById(oldTopicId)
        upsertTopics(listOf(old.copy(topicId = newTopicId)))
        reassignSubTopics(oldTopicId, newTopicId)
    }

    // ── "নতুন Subject যোগ করে Move" — অস্থায়ী লোকাল subjectId ("-localS...") ব্যাকগ্রাউন্ডে
    // GAS-এর আসল id দিয়ে replace (Subjects PK বদলায় বলে delete+insert) + এর আন্ডারের
    // Topics-এর subjectId-ও বদলে দেয় ──
    @Query("SELECT * FROM subjects WHERE subjectId = :subjectId LIMIT 1")
    suspend fun getSubjectById(subjectId: String): SubjectEntity?

    @Query("UPDATE topics SET subjectId = :newSubjectId WHERE subjectId = :oldSubjectId")
    suspend fun reassignTopicsSubject(oldSubjectId: String, newSubjectId: String)

    @Transaction
    suspend fun replaceSubjectId(oldSubjectId: String, newSubjectId: String) {
        val old = getSubjectById(oldSubjectId) ?: return
        deleteSubjectById(oldSubjectId)
        upsertSubjects(listOf(old.copy(subjectId = newSubjectId)))
        reassignTopicsSubject(oldSubjectId, newSubjectId)
    }

    // ── Tags ──────────────────────────────────────────────────────────────
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTags(items: List<TagEntity>)

    @Query("SELECT * FROM tags ORDER BY name")
    suspend fun getAllTags(): List<TagEntity>

    @Query("DELETE FROM tags")
    suspend fun deleteAllTags()

    // ── Posts (পদ) ────────────────────────────────────────────────────────
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPosts(items: List<PostEntity>)

    @Query("SELECT * FROM posts ORDER BY name")
    suspend fun getAllPosts(): List<PostEntity>

    @Query("DELETE FROM posts")
    suspend fun deleteAllPosts()

    // ── Institutions (প্রতিষ্ঠান) ─────────────────────────────────────────
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertInstitutions(items: List<InstitutionEntity>)

    @Query("SELECT * FROM institutions ORDER BY name")
    suspend fun getAllInstitutions(): List<InstitutionEntity>

    @Query("DELETE FROM institutions")
    suspend fun deleteAllInstitutions()

    // ── Exam Appearances ─────────────────────────────────────────────────
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertExamAppearances(items: List<ExamAppearanceEntity>)

    @Query("SELECT * FROM exam_appearances WHERE questionId = :questionId")
    suspend fun getAppearancesForQuestion(questionId: String): List<ExamAppearanceEntity>

    @Query("SELECT * FROM exam_appearances WHERE postId = :postId")
    suspend fun getAppearancesForPost(postId: String): List<ExamAppearanceEntity>

    // ── PERF (পেপার-খোলা ধীর): পেপার খুলতে পুরো পদের সব appearance পড়ে
    // আবার ভাগ করা হতো — এখন শুধু ওই (পদ+প্রতিষ্ঠান)-এর সারি আসে। ──
    @Query("SELECT * FROM exam_appearances WHERE postId = :postId AND institutionId = :institutionId")
    suspend fun getAppearancesForPaper(postId: String, institutionId: String): List<ExamAppearanceEntity>

    @Query("SELECT * FROM exam_appearances WHERE year != ''")
    suspend fun getAllAppearancesWithYear(): List<ExamAppearanceEntity>

    @Query("SELECT * FROM exam_appearances WHERE institutionId = :institutionId")
    suspend fun getAppearancesForInstitution(institutionId: String): List<ExamAppearanceEntity>

    // ── PERF (QBank তালিকা ধীর, 2026-12-11): আগে প্রতিটা পদ/প্রতিষ্ঠানের জন্য
    // আলাদা কোয়েরি চলত (শত শত) — ৩৬ হাজার রো টুকরো টুকরো করে আনা হতো। এখন
    // একবারে পুরো টেবিল এনে ViewModel-এ মেমরিতে পদ/প্রতিষ্ঠান ধরে ভাগ করা হয়। ──
    @Query("SELECT * FROM exam_appearances")
    suspend fun getAllAppearances(): List<ExamAppearanceEntity>

    // ── FIX (QBank সংখ্যা ০): posts থাকলেও exam_appearances খালি থাকলে কার্ডে
    // "MCQ ০ • লিখিত ০" দেখায় — auto-sync-কে খালি কিনা যাচাই করতে হালকা COUNT
    // কোয়েরি (৩৬ হাজার সারি পুরো লোড না করে) ──
    @Query("SELECT COUNT(*) FROM exam_appearances")
    suspend fun countExamAppearances(): Int

    // ── FIX ("সাল ট্যাবে ডেটা আসেনি"): সাল-মোড আগে পুরনো `questions.year` raw
    // কলাম থেকে গোনা হতো (দেখো QuestionDao.getYearCounts/getPagedByYear) — কিন্তু
    // পদবী/প্রতিষ্ঠান-মোড ইতিমধ্যে নতুন Posts/Institutions/Exam_Appearances
    // রেফারেন্স-টেবিলে migrate হয়ে গেছে, যেখানে বছরটা প্রতিটা appearance-রো-তে থাকে
    // (একই প্রশ্ন একাধিক বছরে/প্রতিষ্ঠানে appear করতে পারে), প্রশ্নের নিজের
    // `year` কলামে না — ফলে সেটা এখন প্রায়ই খালি, আর পুরনো কোয়েরি সবসময় ০ পেত।
    // এই দুটো নতুন কোয়েরি ঠিক rebuildQBankPosts/Institutions-এর প্যাটার্নেই
    // exam_appearances থেকে সাল গোনে ও প্রতিটা সালের questionId লিস্ট বের করে। ──
    @Query("""
        SELECT year as subject, COUNT(DISTINCT questionId) as count FROM exam_appearances
        WHERE year != ''
        GROUP BY year
        ORDER BY year DESC
    """)
    suspend fun getAppearanceYearCounts(): List<SubjectCount>

    @Query("SELECT DISTINCT questionId FROM exam_appearances WHERE year = :year")
    suspend fun getAppearanceQuestionIdsForYear(year: String): List<String>

    @Query("DELETE FROM exam_appearances")
    suspend fun deleteAllExamAppearances()

    // ── QBank ইনডেক্স+শার্ড (ধাপ ১, 2026-12-11): প্রতি পদের শার্ড আলাদা
    // sync হয় — পুরো টেবিল না মুছে শুধু ওই পদের সারি বদলানো হয়। ──
    @Query("DELETE FROM exam_appearances WHERE postId = :postId")
    suspend fun deleteAppearancesForPost(postId: String)

    // শার্ডের hash মিললেও Room-এ ওই পদের সারি আছে কিনা যাচাই (হালকা COUNT —
    // পুরো সারি লোড নয়); না থাকলে hash মিললেও শার্ড আবার নামাতে হবে।
    @Query("SELECT COUNT(*) FROM exam_appearances WHERE postId = :postId")
    suspend fun countAppearancesForPost(postId: String): Int

    // ইনডেক্সে নেই এমন পদের বাসি সারি মোছা (পদ ডিলিট হলে) — শুধু ইনডেক্স
    // আনার পরেই ডাকা হয়; postIds খালি হলে কিছুই মোছা হয় না (NOT IN () অবৈধ)।
    @Query("DELETE FROM exam_appearances WHERE postId NOT IN (:postIds)")
    suspend fun deleteAppearancesNotInPosts(postIds: List<String>)

    // doneQ গুনতে শুধু উত্তর-দেওয়া প্রশ্নগুলোর (post, প্রতিষ্ঠান, সাল) ম্যাপ
    // লাগে — পুরো ৩৬ হাজার সারি নয়, শুধু ওই কয়টা ID-র ছোট প্রজেকশন।
    @Query("SELECT questionId, postId, institutionId, year FROM exam_appearances WHERE questionId IN (:ids)")
    suspend fun getAppearanceKeysForQuestions(ids: List<String>): List<AppearanceKey>

    // ── পুরো reference dataset রিফ্রেশ (GAS getReferenceData কল করার পর) —
    // ছোট টেবিল বলে delete-then-insert নিরাপদ, @Transaction দিয়ে atomic রাখা হলো
    // (মাঝপথে crash হলে অর্ধেক পুরনো/অর্ধেক নতুন ডেটা থেকে যাবে না)। ──
    @Transaction
    suspend fun replaceAll(
        subjects     : List<SubjectEntity>,
        topics       : List<TopicEntity>,
        subtopics    : List<SubTopicEntity>,
        tags         : List<TagEntity>,
        posts        : List<PostEntity>,
        institutions : List<InstitutionEntity>
    ) {
        deleteAllSubjects();     upsertSubjects(subjects)
        deleteAllTopics();       upsertTopics(topics)
        deleteAllSubTopics();    upsertSubTopics(subtopics)
        deleteAllTags();         upsertTags(tags)
        deleteAllPosts();        upsertPosts(posts)
        deleteAllInstitutions(); upsertInstitutions(institutions)
    }
}

/** getAppearanceKeysForQuestions-এর ছোট প্রজেকশন — কলাম-নাম entity-র
 *  ফিল্ড-নামের সাথে হুবহু মিলতে হবে (Room ম্যাচ করে)। */
data class AppearanceKey(
    val questionId    : String = "",
    val postId        : String = "",
    val institutionId : String = "",
    val year          : String = ""
)
