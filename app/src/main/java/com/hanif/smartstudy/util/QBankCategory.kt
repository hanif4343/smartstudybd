package com.hanif.smartstudy.util

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * QBank পরীক্ষা-ক্যাটাগরি (বিসিএস / প্রাথমিক / নিবন্ধন / ব্যাংক / ১৬-২০ গ্রেড) — UI (চিপ-ফিল্টার)
 * ও ViewModel (সাল-মোডে প্রশ্ন ফিল্টার) দুই জায়গায় একই নিয়ম ব্যবহারের জন্য এক জায়গায়।
 * "১৬-২০ গ্রেড" catch-all: বাকি চারটার কোনোটাতে না মিললেই এখানে।
 */
object QBankCategory {
    const val GRADE = "১৬-২০ গ্রেড"
    // ── Job বাকেট (মালিকের অনুমোদিত ডিজাইন, 2026-12-05): আসল পদবী ডেটায় অপরিবর্তিত থাকে,
    // বাকেট শুধু দেখানোর ভাগ — পদবীর নাম দেখে বসে (bucketEvidence দেখো) ──
    const val COMPUTER = "কম্পিউটার অপারেটর"
    const val OFFICE   = "অফিস সহায়ক"
    const val ACCOUNTS = "হিসাব সহকারি"
    const val SECURITY = "নিরাপত্তা প্রহরী"
    const val DRIVER   = "গাড়ি চালক"
    val JOB_ALL = listOf(SECURITY, OFFICE, COMPUTER, ACCOUNTS)
    // পদবীর সিরিয়াল নিম্নক্রম থেকে উচ্চক্রম (মালিকের নির্দেশ 2026-12-15):
    // নিরাপত্তা প্রহরী, অফিস সহায়ক (ড্রাইভার এর ভেতরে), কম্পিউটার অপারেটর,
    // হিসাব সহকারী, শিক্ষক নিবন্ধন, প্রাথমিক শিক্ষক, ব্যাংক, বিসিএস।
    // ভেতরের কী আগের নামেই থাকে (ডেটা/সেভ করা পছন্দ ভাঙবে না) — কার্ডে
    // displayName() দিয়ে মালিকের বলা নাম দেখায়।
    private val GENERAL_ALL = listOf(SECURITY, OFFICE, COMPUTER, ACCOUNTS, "নিবন্ধন", "প্রাথমিক", "ব্যাংক", "বিসিএস")

    /** কার্ড/চিপে দেখানোর নাম — মালিকের বলা পদবীর নাম হুবহু */
    fun displayName(category: String): String = when (category) {
        ACCOUNTS -> "হিসাব সহকারী"
        "নিবন্ধন" -> "শিক্ষক নিবন্ধন"
        "প্রাথমিক" -> "প্রাথমিক শিক্ষক"
        else -> category
    }

    /** ক্যাটাগরি কার্ড খুলে ভেতরে (প্রশ্নপত্রের তালিকায়) আছি কিনা — প্রশ্নপত্র থেকে back করলেও
     *  ক্যাটাগরির তালিকাতেই ফিরতে হয় বলে object-এ থাকে (selected-এর মতোই) */
    var categoryOpen by mutableStateOf(false)

    // ── 🩺 Nursing Admission ইউজারদের জন্য আলাদা ৩টা ক্যাটাগরি ──
    const val MIDWIFE = "Midwife"
    const val BSC_NURSING = "BSc Nursing"
    const val DIPLOMA_NURSING = "Diploma In Nursing"
    val NURSING_ALL = listOf(MIDWIFE, BSC_NURSING, DIPLOMA_NURSING)

    /** audience tag / classLevel যেটা Nursing ইউজার বোঝায় */
    const val NURSING_TAG = "Nursing Admission"

    /** true হলে নার্সিং ক্যাটাগরি দেখাবে (Compose state — বদলালে UI আপনা-আপনি আপডেট হয়) */
    var nursingMode by mutableStateOf(false)
        private set

    /** বর্তমান মোড অনুযায়ী চিপ-তালিকা */
    val ALL: List<String> get() = if (nursingMode) NURSING_ALL else GENERAL_ALL

    /** বর্তমানে সিলেক্টেড চিপ — UI সেট করে, ViewModel (সাল-মোড) পড়ে; back করলেও মনে থাকে */
    var selected by mutableStateOf(GENERAL_ALL.first())

    fun isNursingTag(tag: String?): Boolean = tag?.trim().equals(NURSING_TAG, ignoreCase = true)

    /** ইউজার (বা admin-এর audience override) অনুযায়ী মোড সেট করো; সিলেক্টেড চিপ অবৈধ হলে প্রথমটায় ফেরাও */
    fun applyAudience(classLevel: String?) {
        nursingMode = isNursingTag(classLevel)
        if (selected !in ALL) selected = ALL.first()
    }

    private val NAMED = listOf("বিসিএস", "প্রাথমিক", "নিবন্ধন", "ব্যাংক")

    // PERF: Regex একবারই compile — আগে norm()-এর প্রতি ডাকে নতুন Regex
    // তৈরি হতো, QBank ক্যাটাগরি ম্যাচিংয়ে দশ-হাজারো compile main thread-এ
    private val INVISIBLE_REGEX = Regex("[\u200B-\u200D\uFEFF]")

    /** বাংলা বানানের রূপভেদ এক করা: য়-এর দুই রূপ (য় / য+়), সহকারি/সহকারী, অদৃশ্য অক্ষর */
    private fun norm(name: String): String = name.trim().lowercase()
        // য়/ড়/ঢ়-এর precomposed রূপকে decomposed রূপে এনে কোডের লিটারালের সাথে মেলাও
        // (ডেটায় "সহায়ক" য় দিয়ে আসে, কোডে য+় — আগে মিল না খেয়ে অফিস সহায়ক ভুল বাকেটে যেত)
        .replace("\u09DF", "\u09AF\u09BC")
        .replace("\u09DC", "\u09A1\u09BC")
        .replace("\u09DD", "\u09A2\u09BC")
        .replace("সহকারি", "সহকারী")
        .replace(INVISIBLE_REGEX, "")

    fun nameMatches(name: String, category: String): Boolean {
        val nm = norm(name)
        val n = nm
        return when (category) {
            MIDWIFE         -> n.contains("midwife") || n.contains("midwifery") || nm.contains("মিডওয়াইফ")
            BSC_NURSING     -> n.contains("bsc") || n.contains("b.sc") || n.contains("b sc") || nm.contains("বিএসসি")
            DIPLOMA_NURSING -> n.contains("diploma") || nm.contains("ডিপ্লোমা")
            "বিসিএস"   -> n.contains("bcs") || nm.contains("বিসিএস")
            // প্রাইমারি ক্যাটাগরি = শুধু প্রাইমারি শিক্ষকের প্রশ্ন (মালিকের নিয়ম, 2026-12-05):
            // "প্রাথমিক ও গণশিক্ষা মন্ত্রণালয়"-এর অফিস-পদ এখানে ঢুকবে না — শিক্ষক শব্দ লাগবে
            "প্রাথমিক" -> nm.contains("সহকারী শিক্ষক") || nm.contains("প্রাথমিক শিক্ষক") ||
                          n.contains("primary teacher") ||
                          (nm.contains("শিক্ষক") && nm.contains("প্রাথমিক"))
            // শিক্ষক নিবন্ধন (NTRCA): কলেজ পর্যায় / স্কুল পর্যায় নামেও আসে
            "নিবন্ধন"  -> n.contains("ntrca") || n.contains("registration") || nm.contains("নিবন্ধন") ||
                          nm.contains("কলেজ পর্যায়") || nm.contains("স্কুল পর্যায়")
            "ব্যাংক"   -> n.contains("bank") || nm.contains("ব্যাংক")
            else       -> false
        }
    }

    /**
     * names-এর (কার্ডের নিজের নাম + নেস্টেড নাম) কোনোটা ক্যাটাগরিতে পড়ে কিনা।
     *
     * ⚠️ নিয়ম: names[0] = কার্ডের নিজের নাম। কার্ডের নিজের নামই যদি কোনো নির্দিষ্ট ক্যাটাগরিতে
     * (বিসিএস/প্রাথমিক/নিবন্ধন/ব্যাংক) মিলে যায়, তাহলে কার্ডটা শুধু সেই ক্যাটাগরিতেই যাবে।
     * আগে নেস্টেড নামে "ব্যাংক" থাকলেই বিসিএসের কার্ডও "ব্যাংক" চিপে চলে আসত।
     * নিজের নামে কিছু না মিললে (যেমন "সিনিয়র অফিসার") নেস্টেড নাম (প্রতিষ্ঠান) দেখে আগের মতোই মেলানো হয়।
     */
    /**
     * একটা পদবীর নাম থেকে Job বাকেটের প্রমাণ (কীওয়ার্ড মিললে বাকেট, না মিললে null)।
     * নিয়ম (মালিক, 2026-12-05): নিরাপত্তা প্রহরী আলাদা; ২০ গ্রেডের অফিস-সাপোর্ট পদ
     * (অফিস সহায়ক/পরিচ্ছন্নতাকর্মী/মালি/ওয়ার্ড বয়/বার্তা বাহক) হিসাবের আগে পরীক্ষা হয় —
     * অফিস সহায়ক কখনো হিসাব বাকেটে যাবে না; কম্পিউটার+হিসাব দুটোই নামে থাকলে
     * কম্পিউটার অপারেটর; শুধু হিসাব-সংক্রান্ত পদ (হিসাব/অডিট/ক্যাশিয়ার) হিসাব সহকারি —
     * সাধারণ "সহকারী" শব্দ একা হিসাবের প্রমাণ নয়।
     */
    fun bucketEvidence(postName: String): String? {
        val n = norm(postName)
        val security = n.contains("নিরাপত্তা প্রহরী") || n.contains("নিরাপত্তা কর্মী") ||
            n.contains("security guard")
        if (security) return SECURITY
        // ড্রাইভার অফিস সহায়কের ভেতরে (মালিকের নির্দেশ 2026-12-15) — আলাদা কার্ড নয়
        if (n.contains("ড্রাইভার") || n.contains("চালক") || n.contains("driver")) return OFFICE
        // ২০ গ্রেডের অফিস-সাপোর্ট পদ সবার আগে — হিসাবের কীওয়ার্ডের আগে
        val office20 = n.contains("অফিস সহায়ক") || n.contains("পরিচ্ছন্নতা") ||
            n.contains("মালি") || n.contains("ওয়ার্ড বয়") || n.contains("বার্তা বাহক") ||
            n.contains("office support")
        if (office20) return OFFICE
        val computerish = n.contains("কম্পিউটার") || n.contains("মুদ্রাক্ষরিক") ||
            n.contains("সাঁটলিপিকার") || n.contains("সাঁট-মুদ্রাক্ষরিক") ||
            n.contains("ডেটা এন্ট্রি") || n.contains("টাইপিস্ট") || n.contains("স্টেনো") ||
            n.contains("computer") || n.contains("typist") || n.contains("stenographer") || n.contains("data entry")
        val accountsish = n.contains("হিসাব") || n.contains("অডিট") || n.contains("ক্যাশিয়ার") ||
            n.contains("account") || n.contains("audit") || n.contains("cashier")
        if (computerish && accountsish) return COMPUTER
        if (accountsish) return ACCOUNTS
        if (computerish) return COMPUTER
        // শুধু "অফিস সহকারী" (কম্পিউটার/হিসাব ছাড়া) অফিস সহায়কেই যাবে — আলাদা বাকেট নয়
        // (মালিকের নির্দেশ, 2026-12-06); "অফিস সহকারী কাম কম্পিউটার..." উপরে COMPUTER-এ গেছে
        if (n.contains("অফিস সহকারী") || n.contains("office assistant")) return OFFICE
        return null
    }

    /** Class 8 (JSC/জুনিয়র বৃত্তি) পত্র কিনা — নাম দেখে চেনা যায় এমন post।
     *  এই পত্র Job QBank-এর কোনো বাকেটেই যাবে না (catch-all কম্পিউটার
     *  অপারেটরেও নয়); Class 8 user আলাদা সাল→বিষয় পথে দেখবে। */
    fun isClass8Post(names: List<String>): Boolean = names.any {
        val n = norm(it)
        n.contains("jsc") || n.contains("জুনিয়র বৃত্তি") ||
        n.contains("junior scholarship") || n.contains("class 8") ||
        n.contains("অষ্টম শ্রেণি")
    }

    fun matches(names: List<String>, category: String): Boolean {
        if (isClass8Post(names)) return false
        // বীজগাণিতিক মান নির্ণয় সংকলন QBank-এ আলাদা প্রশ্নপত্র নয় (মালিকের নির্দেশ,
        // 2026-12-09) — ওই প্রশ্নগুলো Quiz-এর বীজগণিত > মান নির্ণয় টপিকে থাকে
        if (names.any { norm(it).contains("মান নির্ণয়") && norm(it).contains("সংকলন") }) return false
        fun hit(cat: String) = names.any { nameMatches(it, cat) }
        // নার্সিং ক্যাটাগরি: কার্ডের নিজের নাম আগে, না মিললে নেস্টেড নাম
        if (category in NURSING_ALL) {
            val own = names.firstOrNull().orEmpty()
            val ownCat = NURSING_ALL.firstOrNull { nameMatches(own, it) }
            return if (ownCat != null) ownCat == category else hit(category)
        }
        val ownName = names.firstOrNull().orEmpty()
        val officerish = norm(ownName).contains("অফিসার") || norm(ownName).contains("officer")
        // নিজের নামে নামযুক্ত ক্যাটাগরি মিললে সেটাই চূড়ান্ত — তবে "ব্যাংক" শব্দ শুধু প্রতিষ্ঠান-ঘেঁষা
        // নামে থাকলেই ব্যাংক অফিসার নয়: বাকেট-প্রমাণ থাকা ১৬ গ্রেডের পদ ব্যাংক বাকেটে যাবে না
        var ownCategory = NAMED.firstOrNull { nameMatches(ownName, it) }
        if (ownCategory == "ব্যাংক" && !officerish && bucketEvidence(ownName) != null) ownCategory = null
        if (ownCategory != null) return category == ownCategory
        // নিজের নামের (পদবীর) বাকেট-প্রমাণ থাকলে সেটাই চূড়ান্ত — নেস্টেড প্রতিষ্ঠানের
        // নামে "হিসাব" থাকলেই অফিস সহায়কের পত্র হিসাব বাকেটে যাবে না। ব্যতিক্রম:
        // প্রতিষ্ঠান-মোডে নিজের নাম প্রতিষ্ঠান (যেমন "হিসাব মহানিয়ন্ত্রক") আর নেস্টেড
        // পদবীতে অন্য বাকেট থাকলে কার্ডটা দুই বাকেটেই থাকবে
        val ownEvidence = bucketEvidence(ownName)
        val nestedEvidence = names.drop(1).mapNotNull { bucketEvidence(it) }.toSet()
        if (ownEvidence != null && !(ownEvidence == ACCOUNTS && nestedEvidence.any { it != ACCOUNTS }))
            return category == ownEvidence
        val evidence = nestedEvidence + listOfNotNull(ownEvidence)
        if (evidence.isNotEmpty()) return category in evidence
        // প্রমাণ না থাকলে নেস্টেড নামে নামযুক্ত ক্যাটাগরি (যেমন "সিনিয়র অফিসার" + ব্যাংক প্রতিষ্ঠান)
        val nestedCategory = NAMED.firstOrNull { cat -> names.drop(1).any { nameMatches(it, cat) } }
        if (nestedCategory != null) return category == nestedCategory
        // কোনো প্রমাণই নেই: অজানা ১৬-১৯ গ্রেডের অফিস পদ ধরে কম্পিউটার অপারেটর বাকেট (catch-all)
        return when (category) {
            COMPUTER -> true
            GRADE    -> true
            in NAMED -> false
            in JOB_ALL -> false
            else     -> true
        }
    }
}
