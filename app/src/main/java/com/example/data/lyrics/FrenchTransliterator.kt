package com.example.data.lyrics

import android.os.Build

/**
 * Translitterateur vers l'alphabet latin lisible en francais.
 * Prend en charge l'arabe (ex: "بسم الله" -> "bismilah"), les kanas japonais,
 * le cyrillique, ainsi que les autres scripts via ICU Android (API 29+).
 */
object FrenchTransliterator {

    private val arabicBlockRegex = Regex("[\\u0600-\\u06FF\\u0750-\\u077F\\u08A0-\\u08FF\\uFB50-\\uFDFF\\uFE70-\\uFEFF]")
    private val kanaBlockRegex = Regex("[\\u3040-\\u30FF\\u31F0-\\u31FF]")
    private val cyrillicBlockRegex = Regex("[\\u0400-\\u04FF]")
    private val nonLatinLetterRegex = Regex("[^\\u0000-\\u024F\\s\\p{Punct}\\d♪]")

    fun needsTransliteration(text: String): Boolean {
        if (text.isBlank()) return false
        return arabicBlockRegex.containsMatchIn(text) ||
            kanaBlockRegex.containsMatchIn(text) ||
            cyrillicBlockRegex.containsMatchIn(text) ||
            nonLatinLetterRegex.containsMatchIn(text)
    }

    fun toFrenchLatin(text: String): String {
        if (text.isBlank() || !needsTransliteration(text)) return text
        var result = text
        if (arabicBlockRegex.containsMatchIn(result)) {
            result = transliterateArabicToFrench(result)
        }
        if (kanaBlockRegex.containsMatchIn(result)) {
            result = transliterateKana(result)
        }
        if (cyrillicBlockRegex.containsMatchIn(result)) {
            result = transliterateCyrillicToFrench(result)
        }
        if (nonLatinLetterRegex.containsMatchIn(result)) {
            result = transliterateRemainingWithIcu(result)
        }
        return result.replace(Regex(" {2,}"), " ").trim()
    }

    fun transliterateLrc(rawLrc: String): String {
        if (rawLrc.isBlank() || !needsTransliteration(rawLrc)) return rawLrc
        val tsRegex = Regex("^((?:\\[\\d{1,3}:\\d{2}(?:[.:]\\d{1,3})?])+)(.*)$")
        val metaTagRegex = Regex("^\\[(ti|ar|al|au|by|offset|length|re|ve|la):.*]$", RegexOption.IGNORE_CASE)
        val inlineWordRegex = Regex("(<\\d{1,3}:\\d{2}(?:[.:]\\d{1,3})?>)([^<]*)")
        return rawLrc.lines().joinToString("\n") { line ->
            val trimmed = line.trim()
            if (metaTagRegex.matches(trimmed)) {
                line
            } else {
                val m = tsRegex.matchEntire(trimmed)
                if (m != null) {
                    val tags = m.groupValues[1]
                    val lyric = m.groupValues[2].trim()
                    if (lyric.isEmpty()) {
                        tags
                    } else if (inlineWordRegex.containsMatchIn(lyric)) {
                        val rebuilt = inlineWordRegex.replace(lyric) { wm ->
                            val wordTag = wm.groupValues[1]
                            val wordBody = wm.groupValues[2]
                            val tr = if (wordBody.isBlank()) wordBody else toFrenchLatin(wordBody)
                            "$wordTag$tr"
                        }
                        "$tags$rebuilt"
                    } else {
                        val transliterated = toFrenchLatin(lyric)
                        if (transliterated.isEmpty()) tags else "$tags $transliterated"
                    }
                } else {
                    toFrenchLatin(line)
                }
            }
        }
    }

    private fun transliterateArabicToFrench(input: String): String {
        // Normalize presentation forms and replace high-frequency phrases naturally in French
        var text = input
            .replace("\uFDF2", "Allah")
            .replace("\u0640", "") // tatweel

        // Replace common religious/lyrical expressions (with or without diacritics)
        text = text
            .replace(Regex("ب[\\u064B-\\u065F\\u0670]*س[\\u064B-\\u065F\\u0670]*م[\\u064B-\\u065F\\u0670]*\\s+ا[\\u064B-\\u065F\\u0670]*ل[\\u064B-\\u065F\\u0670]*ل[\\u064B-\\u065F\\u0670]*ه[\\u064B-\\u065F\\u0670]*"), "bismilah")
            .replace(Regex("ا[\\u064B-\\u065F\\u0670]*ل[\\u064B-\\u065F\\u0670]*ل[\\u064B-\\u065F\\u0670]*ه[\\u064B-\\u065F\\u0670]*"), "Allah")
            .replace(Regex("إ[\\u064B-\\u065F]*ن[\\u064B-\\u065F]*\\s*ش[\\u064B-\\u065F]*ا[\\u064B-\\u065F]*ء[\\u064B-\\u065F]*\\s+Allah"), "in cha Allah")
            .replace(Regex("م[\\u064B-\\u065F]*ا\\s*ش[\\u064B-\\u065F]*ا[\\u064B-\\u065F]*ء[\\u064B-\\u065F]*\\s+Allah"), "ma cha Allah")

        // Process word-by-word for clean French phonetics
        val tokenRegex = Regex("[\\u0600-\\u06FF\\u0750-\\u077F\\u08A0-\\u08FF]+|[^\\u0600-\\u06FF\\u0750-\\u077F\\u08A0-\\u08FF]+")
        return tokenRegex.findAll(text).joinToString("") { match ->
            val token = match.value
            if (arabicBlockRegex.containsMatchIn(token)) transliterateArabicWord(token) else token
        }
    }

    private fun transliterateArabicWord(word: String): String {
        val sb = StringBuilder()
        var i = 0
        val len = word.length

        fun isHaraka(c: Char): Boolean = c in '\u064B'..'\u065F' || c == '\u0670'
        fun isArabicConsonant(c: Char): Boolean =
            c in '\u0628'..'\u063A' || c in '\u0641'..'\u064A' && c != 'و' && c != 'ي' && c != 'ى'

        val hasHarakat = word.any { isHaraka(it) }

        // Handle definite article "ال" at beginning of word
        if (len >= 3 && word[0] == 'ا' && word[1] == 'ل') {
            sb.append("al-")
            i = 2
            while (i < len && isHaraka(word[i])) i++
        }

        var justInsertedDefaultVowel = false

        while (i < len) {
            val c = word[i]
            val next = word.getOrNull(i + 1)
            val next2 = word.getOrNull(i + 2)

            when (c) {
                '\u064E' -> { sb.append("a"); i++; justInsertedDefaultVowel = false; continue }
                '\u0650' -> { sb.append("i"); i++; justInsertedDefaultVowel = false; continue }
                '\u064F' -> { sb.append("ou"); i++; justInsertedDefaultVowel = false; continue }
                '\u064B' -> { sb.append("an"); i++; justInsertedDefaultVowel = false; continue }
                '\u064D' -> { sb.append("in"); i++; justInsertedDefaultVowel = false; continue }
                '\u064C' -> { sb.append("oun"); i++; justInsertedDefaultVowel = false; continue }
                '\u0670' -> { sb.append("a"); i++; justInsertedDefaultVowel = false; continue }
                '\u0652', '\u0651' -> { i++; continue }
            }

            val hasShadda = (next == '\u0651') || (next != null && isHaraka(next) && next2 == '\u0651')

            val mapped = when (c) {
                'ا', 'آ', 'ٱ' -> if (i == 0 && (next == '\u0650' || next == '\u064F')) "" else "a"
                'أ' -> if (i == 0 && next == '\u064F') "" else "a"
                'إ' -> "i"
                'ب' -> "b"
                'ت' -> "t"
                'ث' -> "th"
                'ج' -> "dj"
                'ح' -> "h"
                'خ' -> "kh"
                'د' -> "d"
                'ذ' -> "dh"
                'ر' -> "r"
                'ز' -> "z"
                'س' -> "s"
                'ش' -> "ch"
                'ص' -> "s"
                'ض' -> "d"
                'ط' -> "t"
                'ظ' -> "z"
                'ع' -> "a"
                'غ' -> "gh"
                'ف' -> "f"
                'ق' -> "q"
                'ك', 'ک' -> "k"
                'ل' -> "l"
                'م' -> "m"
                'ن' -> "n"
                'ه' -> "h"
                'ة' -> "a"
                'و' -> {
                    val followedByVowel = next == '\u064E' || next == '\u0650' || next == '\u064F' || next == 'ا' || next == 'ي'
                    if (i == 0 || followedByVowel) "w" else "ou"
                }
                'ي', 'ى', 'ئ', 'ی' -> {
                    val followedByHaraka = next == '\u064E' || next == '\u0650' || next == '\u064F' || next == 'ا'
                    if (i == 0 || followedByHaraka) "y" else "i"
                }
                'ؤ' -> "ou"
                'ء' -> "'"
                '؟' -> "?"
                '،' -> ","
                '؛' -> ";"
                else -> if (c in '\u0660'..'\u0669') ('0' + (c - '\u0660')).toString() else ""
            }

            if (mapped.isNotEmpty()) {
                sb.append(mapped)
                if (hasShadda && mapped.length == 1) {
                    sb.append(mapped)
                }
                if (!hasHarakat &&
                    !justInsertedDefaultVowel &&
                    isArabicConsonant(c) &&
                    next != null &&
                    isArabicConsonant(next) &&
                    (i + 1 < len - 1 || !sb.any { it in "aeiou" })
                ) {
                    sb.append("a")
                    justInsertedDefaultVowel = true
                } else {
                    justInsertedDefaultVowel = false
                }
            }
            i++
        }
        return sb.toString()
    }

    private fun transliterateKana(input: String): String {
        val sb = StringBuilder()
        var i = 0
        while (i < input.length) {
            val two = if (i + 1 < input.length) input.substring(i, i + 2) else ""
            val twoRomaji = kanaDigraphs[two]
            if (twoRomaji != null) {
                sb.append(twoRomaji)
                i += 2
                continue
            }
            val ch = input[i]
            if (ch == 'っ' || ch == 'ッ') {
                val nextOne = input.getOrNull(i + 1)?.toString()?.let { kanaMonographs[it] }
                val firstConsonant = nextOne?.firstOrNull { it !in "aeiou" }
                if (firstConsonant != null) sb.append(firstConsonant)
                i++
                continue
            }
            if (ch == 'ー') {
                val lastVowel = sb.lastOrNull()?.takeIf { it in "aeiou" }
                if (lastVowel != null) sb.append(lastVowel)
                i++
                continue
            }
            val one = kanaMonographs[ch.toString()]
            if (one != null) {
                sb.append(one)
            } else {
                sb.append(ch)
            }
            i++
        }
        return sb.toString()
    }

    private fun transliterateCyrillicToFrench(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            val lower = ch.lowercaseChar()
            val mapped = cyrillicMap[lower]
            if (mapped != null) {
                if (ch.isUpperCase()) {
                    sb.append(mapped.replaceFirstChar { it.uppercaseChar() })
                } else {
                    sb.append(mapped)
                }
            } else {
                sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun transliterateRemainingWithIcu(input: String): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return input
        return runCatching {
            val clazz = Class.forName("android.icu.text.Transliterator")
            val getInstance = clazz.getMethod("getInstance", String::class.java)
            val transliterator = getInstance.invoke(null, "Any-Latin; Latin-ASCII")
            val transliterate = clazz.getMethod("transliterate", String::class.java)
            transliterate.invoke(transliterator, input) as? String ?: input
        }.getOrDefault(input)
    }

    private val cyrillicMap = mapOf(
        'а' to "a", 'б' to "b", 'в' to "v", 'г' to "g", 'д' to "d",
        'е' to "e", 'ё' to "io", 'ж' to "j", 'з' to "z", 'и' to "i",
        'й' to "i", 'к' to "k", 'л' to "l", 'м' to "m", 'н' to "n",
        'о' to "o", 'п' to "p", 'р' to "r", 'с' to "s", 'т' to "t",
        'у' to "ou", 'ф' to "f", 'х' to "kh", 'ц' to "ts", 'ч' to "tch",
        'ш' to "ch", 'щ' to "chtch", 'ъ' to "", 'ы' to "y", 'ь' to "",
        'э' to "e", 'ю' to "iou", 'я' to "ia"
    )

    private val kanaDigraphs = mapOf(
        "きゃ" to "kya", "きゅ" to "kyu", "きょ" to "kyo",
        "しゃ" to "sha", "しゅ" to "shu", "しょ" to "sho",
        "ちゃ" to "cha", "ちゅ" to "chu", "ちょ" to "cho",
        "にゃ" to "nya", "にゅ" to "nyu", "にょ" to "nyo",
        "ひゃ" to "hya", "ひゅ" to "hyu", "ひょ" to "hyo",
        "みゃ" to "mya", "みゅ" to "myu", "みょ" to "myo",
        "りゃ" to "rya", "りゅ" to "ryu", "りょ" to "ryo",
        "ぎゃ" to "gya", "ぎゅ" to "gyu", "ぎょ" to "gyo",
        "じゃ" to "ja", "じゅ" to "ju", "じょ" to "jo",
        "びゃ" to "bya", "びゅ" to "byu", "びょ" to "byo",
        "ぴゃ" to "pya", "ぴゅ" to "pyu", "ぴょ" to "pyo",
        "キャ" to "kya", "キュ" to "kyu", "キョ" to "kyo",
        "シャ" to "sha", "シュ" to "shu", "ショ" to "sho",
        "チャ" to "cha", "チュ" to "chu", "チョ" to "cho",
        "ニャ" to "nya", "ニュ" to "nyu", "ニョ" to "nyo",
        "ヒャ" to "hya", "ヒュ" to "hyu", "ヒョ" to "hyo",
        "ミャ" to "mya", "ミュ" to "myu", "ミョ" to "myo",
        "リャ" to "rya", "リュ" to "ryu", "リョ" to "ryo",
        "ギャ" to "gya", "ギュ" to "gyu", "ギョ" to "gyo",
        "ジャ" to "ja", "ジュ" to "ju", "ジョ" to "jo",
        "ビャ" to "bya", "ビュ" to "byu", "ビョ" to "byo",
        "ピャ" to "pya", "ピュ" to "pyu", "ピョ" to "pyo",
        "ティ" to "ti", "ディ" to "di", "ファ" to "fa", "フィ" to "fi",
        "フェ" to "fe", "フォ" to "fo", "ヴァ" to "va", "ヴィ" to "vi"
    )

    private val kanaMonographs = mapOf(
        "あ" to "a", "い" to "i", "う" to "u", "え" to "e", "お" to "o",
        "か" to "ka", "き" to "ki", "く" to "ku", "け" to "ke", "こ" to "ko",
        "さ" to "sa", "し" to "shi", "す" to "su", "せ" to "se", "そ" to "so",
        "た" to "ta", "ち" to "chi", "つ" to "tsu", "て" to "te", "と" to "to",
        "な" to "na", "に" to "ni", "ぬ" to "nu", "ね" to "ne", "の" to "no",
        "は" to "ha", "ひ" to "hi", "ふ" to "fu", "へ" to "he", "ほ" to "ho",
        "ま" to "ma", "み" to "mi", "む" to "mu", "め" to "me", "も" to "mo",
        "や" to "ya", "ゆ" to "yu", "よ" to "yo",
        "ら" to "ra", "り" to "ri", "る" to "ru", "れ" to "re", "ろ" to "ro",
        "わ" to "wa", "を" to "o", "ん" to "n",
        "が" to "ga", "ぎ" to "gi", "ぐ" to "gu", "げ" to "ge", "ご" to "go",
        "ざ" to "za", "じ" to "ji", "ず" to "zu", "ぜ" to "ze", "ぞ" to "zo",
        "だ" to "da", "ぢ" to "ji", "づ" to "zu", "で" to "de", "ど" to "do",
        "ば" to "ba", "び" to "bi", "ぶ" to "bu", "べ" to "be", "ぼ" to "bo",
        "ぱ" to "pa", "ぴ" to "pi", "ぷ" to "pu", "ぺ" to "pe", "ぽ" to "po",
        "ア" to "a", "イ" to "i", "ウ" to "u", "エ" to "e", "オ" to "o",
        "カ" to "ka", "キ" to "ki", "ク" to "ku", "ケ" to "ke", "コ" to "ko",
        "サ" to "sa", "シ" to "shi", "ス" to "su", "セ" to "se", "ソ" to "so",
        "タ" to "ta", "チ" to "chi", "ツ" to "tsu", "テ" to "te", "ト" to "to",
        "ナ" to "na", "ニ" to "ni", "ヌ" to "nu", "ネ" to "ne", "ノ" to "no",
        "ハ" to "ha", "ヒ" to "hi", "フ" to "fu", "ヘ" to "he", "ホ" to "ho",
        "マ" to "ma", "ミ" to "mi", "ム" to "mu", "メ" to "me", "モ" to "mo",
        "ヤ" to "ya", "ユ" to "yu", "ヨ" to "yo",
        "ラ" to "ra", "リ" to "ri", "ル" to "ru", "レ" to "re", "ロ" to "ro",
        "ワ" to "wa", "ヲ" to "o", "ン" to "n",
        "ガ" to "ga", "ギ" to "gi", "グ" to "gu", "ゲ" to "ge", "ゴ" to "go",
        "ザ" to "za", "ジ" to "ji", "ズ" to "zu", "ゼ" to "ze", "ゾ" to "zo",
        "ダ" to "da", "ヂ" to "ji", "ヅ" to "zu", "デ" to "de", "ド" to "do",
        "バ" to "ba", "ビ" to "bi", "ブ" to "bu", "ベ" to "be", "ボ" to "bo",
        "パ" to "pa", "ピ" to "pi", "プ" to "pu", "ペ" to "pe", "ポ" to "po"
    )
}
