package com.hanif.smartstudy.ui.shared

// ── AI ব্যাখ্যার কাঁচা টেক্সট → পরিষ্কার, পড়ার উপযোগী লেখা ──
// AI প্রায়ই Markdown/LaTeX দেয় (\(x\), \[ ... \], ### শিরোনাম, - তালিকা, \frac, \times ...)।
// অ্যাপের টেক্সট রেন্ডারার শুধু **বোল্ড**/*ইটালিক* বোঝে, LaTeX বোঝে না — তাই সেগুলো
// এখানে সাধারণ গণিত-চিহ্নে (×, ÷, ², √, ভগ্নাংশ) রূপান্তর করা হয়। কোনো বিষয়বস্তু বদলানো হয় না,
// শুধু চেহারা ঠিক করা হয়। DB-র ব্যাখ্যায় এটা প্রযোজ্য নয় (শুধু AI-র জন্য)।

private val SUPERSCRIPT = mapOf(
    '0' to '⁰', '1' to '¹', '2' to '²', '3' to '³', '4' to '⁴', '5' to '⁵',
    '6' to '⁶', '7' to '⁷', '8' to '⁸', '9' to '⁹', '+' to '⁺', '-' to '⁻', 'n' to 'ⁿ'
)

private fun toSuperscript(s: String): String? {
    if (s.isEmpty()) return null
    val sb = StringBuilder()
    for (c in s) sb.append(SUPERSCRIPT[c] ?: return null)
    return sb.toString()
}

// \frac{a}{b} (নেস্টেড ছাড়া সাধারণ ক্ষেত্র) → (a)/(b), ছোট হলে a/b
private val FRAC = Regex("""\\d?frac\s*\{([^{}]*)\}\s*\{([^{}]*)\}""")
private val SQRT = Regex("""\\sqrt\s*\{([^{}]*)\}""")
private val TEXT = Regex("""\\(?:text|mathrm|mathbf|textbf)\s*\{([^{}]*)\}""")
private val POW_BRACE = Regex("""\^\{([^{}]*)\}""")
private val POW_SINGLE = Regex("""\^([0-9n])""")
private val SUB_BRACE = Regex("""_\{([^{}]*)\}""")

/**
 * DB-তে থাকা গণিত ব্যাখ্যার আজেবাজে রূপ ("8/7 = 24/x => 8x = 168 => x = 42")
 * দেখানোর সময় পরিষ্কার করা: প্রতিটা ধাপ আলাদা লাইনে, বাংলা সংখ্যা, × চিহ্ন।
 * বিষয়বস্তু বদলায় না, শুধু সাজানো হয়। গণিত নয় এমন ব্যাখ্যায় হাত দেওয়া হয় না।
 */

/** গণিত সমাধান লাইন বাই লাইন: প্রতিটা ধাপ/বাক্য আলাদা লাইনে (একই প্যারাতে সব নয়)। */
fun mathSolutionLines(raw: String): String {
    var t = raw.replace("\r\n", "\n").trim()
    t = t.replace(Regex("\\s*=>\\s*"), "\n∴ ")
    // বাক্য শেষ (।) হলে নতুন লাইন — পরের বাক্য থাকলে
    t = t.replace(Regex("।\\s+(?=\\S)"), "।\n")
    // ; দিয়ে আলাদা ধাপ
    t = t.replace(Regex(";\\s+(?=\\S)"), ";\n")
    // ", সুতরাং/অতএব/অর্থাৎ/তাই" — সিদ্ধান্তের ধাপ আলাদা লাইনে
    t = t.replace(Regex(",\\s*(?=(?:সুতরাং|অতএব|অর্থাৎ|কাজেই|∴))"), "\n")
    // শেষের [উৎস ...] আলাদা লাইনে
    t = t.replace(Regex("\\s+(?=\\[[^\\]]{2,60}\\]\\s*$)"), "\n")
    // "সমাধান:" প্রিফিক্স থাকলে বাদ (বাক্সে শিরোনাম এমনিতেই থাকে)
    t = t.replace(Regex("^সমাধান:\\s*"), "")
    return t.replace(Regex("\n{3,}"), "\n\n").trim()
}

fun formatDbExplanation(raw: String, subject: String): String {
    val isMath = listOf("গণিত", "পাটিগণিত", "বীজগণিত", "জ্যামিতি").any { subject.contains(it) } ||
        raw.contains("=>")
    if (!isMath) return raw
    var t = raw.replace("\r\n", "\n").trim()
    t = t.replace(Regex("\\s*=>\\s*"), "\n∴ ")
    t = t.replace(Regex("(?<=\\d)\\s*\\*\\s*(?=\\d)"), " × ")
    t = t.replace(Regex("(?<=\\d)\\s*/\\s*(?=[\\dxX])"), " / ")
    // লাতিন সংখ্যা → বাংলা সংখ্যা (শুধু গণিত ব্যাখ্যায়)
    t = t.map { c -> if (c in '0'..'9') ('০' + (c - '0')) else c }.joinToString("")
    return mathSolutionLines(t)
}

fun formatAiExplanation(raw: String): String {
    var t = raw.replace("\r\n", "\n").trim()

    // ভূমিকা লাইন বাদ ("এটি বীজগণিতের সমীকরণ সমাধানের অঙ্ক।" ধরনের) — সরাসরি সূত্র/হিসাব থেকে শুরু
    t = t.replace(
        Regex("""^(?:এটি|এটা|এই অঙ্কটি|এই প্রশ্নটি)[^\n]{0,80}(?:অঙ্ক|সমস্যা)[।.]?\s*\n+"""), ""
    )

    // ডিসপ্লে গণিত \[ ... \] এবং $$ ... $$ → আলাদা লাইনে; ইনলাইন \( ... \) এবং $ ... $ → সাধারণ লেখা
    t = t.replace(Regex("""\\\[\s*"""), "\n").replace(Regex("""\s*\\\]"""), "\n")
    t = t.replace(Regex("""\$\$\s*"""), "\n").replace(Regex("""\\\(\s*"""), "").replace(Regex("""\s*\\\)"""), "")
    t = t.replace(Regex("""(?<![\\\d])\$(?=\S)"""), "")

    // সাধারণ LaTeX চিহ্ন
    // ভগ্নাংশ \frac{লব}{হর} আকারেই থাকে — MathText রেন্ডারার বইয়ের মতো উপরে-নিচে বসায়,
    // "১/x" এক লাইনে নামিয়ে দেওয়া হয় না (মালিকের নির্দেশ)
    repeat(2) {
        t = FRAC.replace(t) { m ->
            "\\frac{${m.groupValues[1].trim()}}{${m.groupValues[2].trim()}}"
        }
    }
    t = SQRT.replace(t) { "√(${it.groupValues[1]})" }
    t = TEXT.replace(t) { it.groupValues[1] }
    t = POW_BRACE.replace(t) { m -> toSuperscript(m.groupValues[1]) ?: "^(${m.groupValues[1]})" }
    t = POW_SINGLE.replace(t) { m -> toSuperscript(m.groupValues[1]) ?: m.value }
    t = SUB_BRACE.replace(t) { it.groupValues[1] }
    t = t.replace("\\left", "").replace("\\right", "")   // \le/\rightarrow-এর আগে, নইলে "\left" ভেঙে যেত
    val symbols = listOf(
        "\\times" to "×", "\\div" to "÷", "\\cdot" to "·", "\\pm" to "±", "\\leq" to "≤", "\\le" to "≤",
        "\\geq" to "≥", "\\ge" to "≥", "\\neq" to "≠", "\\approx" to "≈", "\\therefore" to "∴",
        "\\because" to "∵", "\\rightarrow" to "→", "\\Rightarrow" to "⇒", "\\to" to "→", "\\infty" to "∞",
        "\\pi" to "π", "\\%" to "%", "\\," to " ", "\\;" to " ", "\\ " to " ", "\\quad" to "  "
    )
    for ((k, v) in symbols) t = t.replace(k, v)

    // Markdown → রেন্ডারার-বান্ধব
    val out = ArrayList<String>()
    for (line0 in t.split("\n")) {
        var line = line0.trimEnd()
        val h = Regex("""^\s{0,3}#{1,6}\s*(.+)$""").find(line)
        line = when {
            h != null -> "**${h.groupValues[1].trim().trim('*')}**"
            Regex("""^\s*[-*•]\s+""").containsMatchIn(line) -> "• " + line.replace(Regex("""^\s*[-*•]\s+"""), "")
            else -> line
        }
        out.add(line)
    }
    t = out.joinToString("\n")

    // ── শেষে "অতএব/তাই/সুতরাং এটাই (সঠিক) উত্তর" ধরনের জাস্টিফিকেশন লাইন বাদ ──
    // শুধু ছোট (≤১২০ অক্ষর), "এটাই/এটিই/ইহাই ... উত্তর" বা "... সঠিক উত্তর" যুক্ত শেষ লাইন
    // এবং আগে অন্তত একটা লাইন থাকলে; গণিতের চূড়ান্ত ফল (যেমন "∴ x = 5") ছোঁয়া হয় না।
    val lines = t.split("\n").toMutableList()
    while (lines.size > 1) {
        val last = lines.last().trim().trim('*').trim()
        if (last.isEmpty()) { lines.removeAt(lines.lastIndex); continue }
        val isJustify = last.length <= 120 &&
            Regex("""^(?:✅\s*)?(?:অতএব|তাই|সুতরাং|অতঃপর|এজন্য|এ কারণে|কাজেই)[\s,]""" + """[^\n]*(?:এটাই|এটিই|ইহাই|সঠিক)[^\n]*উত্তর[^\n]*$""").containsMatchIn(last)
        if (isJustify) lines.removeAt(lines.lastIndex) else break
    }
    t = lines.joinToString("\n")

    // "=>" ধাপ-চিহ্ন: প্রতিটা ধাপ আলাদা লাইনে ∴ দিয়ে
    t = t.replace(Regex("\\s*=>\\s*"), "\n∴ ")

    // বাড়তি ফাঁকা লাইন কমানো (সর্বোচ্চ ১টা)
    t = t.replace(Regex("\n{3,}"), "\n\n").trim()
    return mathSolutionLines(t)
}
