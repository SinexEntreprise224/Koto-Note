package com.example.data.recognition

import com.example.domain.model.WorkTypeV3
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.text.Normalizer
import java.util.Locale

data class AnimeAliasEntry(
    val canonicalTitle: String,
    val workType: WorkTypeV3 = WorkTypeV3.ANIME,
    val aliases: Set<String>
)

/**
 * KotoNote V3 Normalization Engine.
 * - Preserves original filename intact while generating normalized analysis strings.
 * - Handles safe URL decoding (%20, %E3%81%AE...), NFKC full-width conversion, accents, CJK/Japanese/Korean scripts.
 * - Strips technical/promo noise ([320kbps], Official Video, y2mate, etc.) ONLY on analysis text.
 * - Resolves anime/film/series writing variants (Romanji / EN / FR / JP / Abbreviations).
 */
object V3NormalizationEngine {

    private val technicalNoiseRegex = Regex(
        """(?i)(?:\[(?:320\s*k(?:bps)?|256\s*k(?:bps)?|192\s*k(?:bps)?|128\s*k(?:bps)?|flac|mp3|m4a|aac|opus|wav|alac|web|cd|cd-rip|hi-?res|24\s*bit|16\s*bit|48\s*khz|44\.1\s*khz|youtube|yt|download|audio|hd|4k|vostfr|sub\s*esp|eng\s*sub|official\s*(?:audio|video|mv))\]|\((?:official\s*(?:music\s*)?(?:video|audio|lyric\s*video|visualizer)|lyrics?|lyric\s*video|music\s*video|audio|hd|4k|hq|320\s*kbps|flac|mp3|vostfr|sub\s*(?:esp|fr)|eng\s*sub|from\s+tiktok)\))"""
    )

    private val promoPrefixSuffixRegex = Regex(
        """(?i)(?:^|\b)(?:y2mate\.com\s*[-_]*|yt1s\.com\s*[-_]*|savefrom\.net\s*[-_]*|spotdown\.app\s*[-_]*|www\.[a-z0-9.-]+\.[a-z]{2,4}\s*[-_]*|free\s*mp3\s*download\s*[-_]*)"""
    )

    val knownWorkCatalog: List<AnimeAliasEntry> = listOf(
        AnimeAliasEntry(
            canonicalTitle = "Naruto Shippuden",
            aliases = setOf(
                "naruto shippuden", "naruto shippuuden", "naruto: shippuden",
                "naruto shippuden ost", "ナルト 疾風伝", "naruto疾風伝"
            )
        ),
        AnimeAliasEntry(
            canonicalTitle = "Fire Force",
            aliases = setOf(
                "fire force", "enen no shouboutai", "enen no shobotai",
                "en'en no shouboutai", "炎炎ノ消防隊"
            )
        ),
        AnimeAliasEntry(
            canonicalTitle = "Bungou Stray Dogs",
            aliases = setOf(
                "bungou stray dogs", "bungo stray dogs", "bsd", "文豪ストレイドッグス"
            )
        ),
        AnimeAliasEntry(
            canonicalTitle = "My Hero Academia",
            aliases = setOf(
                "my hero academia", "boku no hero academia", "mha", "bnha", "僕のヒーローアカデミア"
            )
        ),
        AnimeAliasEntry(
            canonicalTitle = "Jujutsu Kaisen",
            aliases = setOf(
                "jujutsu kaisen", "jjk", "呪術廻戦"
            )
        ),
        AnimeAliasEntry(
            canonicalTitle = "Tower of God",
            aliases = setOf(
                "tower of god", "kami no tou", "kami no to", "神之塔"
            )
        ),
        AnimeAliasEntry(
            canonicalTitle = "Nanatsu no Taizai",
            aliases = setOf(
                "nanatsu no taizai", "the seven deadly sins", "seven deadly sins", "七つの大罪"
            )
        ),
        AnimeAliasEntry(
            canonicalTitle = "Attack on Titan",
            aliases = setOf(
                "attack on titan", "shingeki no kyojin", "l attaque des titans",
                "l'attaque des titans", "snk", "aot", "進撃の巨人"
            )
        ),
        AnimeAliasEntry(
            canonicalTitle = "Boruto: Naruto Next Generations",
            aliases = setOf(
                "boruto", "boruto naruto next generations", "boruto two blue vortex",
                "ボルト"
            )
        ),
        AnimeAliasEntry(
            canonicalTitle = "Black Clover",
            aliases = setOf("black clover", "ブラッククローバー")
        ),
        AnimeAliasEntry(
            canonicalTitle = "Fairy Tail",
            aliases = setOf("fairy tail", "フェアリーテイル")
        ),
        AnimeAliasEntry(
            canonicalTitle = "One Piece",
            aliases = setOf("one piece", "ワンピース")
        ),
        AnimeAliasEntry(
            canonicalTitle = "Fullmetal Alchemist: Brotherhood",
            aliases = setOf(
                "fullmetal alchemist brotherhood", "fullmetal alchemist",
                "hagane no renkinjutsushi", "fmab", "fma", "鋼の錬金術師"
            )
        ),
        AnimeAliasEntry(
            canonicalTitle = "Demon Slayer",
            aliases = setOf(
                "demon slayer", "kimetsu no yaiba", "kny", "鬼滅の刃"
            )
        ),
        AnimeAliasEntry(
            canonicalTitle = "Bleach",
            aliases = setOf(
                "bleach", "bleach thousand year blood war", "bleach tybw", "ブリーチ"
            )
        ),
        AnimeAliasEntry(
            canonicalTitle = "Chainsaw Man",
            aliases = setOf("chainsaw man", "csm", "チェンソーマン")
        ),
        AnimeAliasEntry(
            canonicalTitle = "Solo Leveling",
            aliases = setOf("solo leveling", "ore dake level up na ken")
        ),
        AnimeAliasEntry(
            canonicalTitle = "Frieren: Beyond Journey's End",
            aliases = setOf("frieren", "sousou no frieren", "葬送のフリーレン")
        ),
        AnimeAliasEntry(
            canonicalTitle = "Tokyo Ghoul",
            aliases = setOf("tokyo ghoul", "東京喰種")
        ),
        AnimeAliasEntry(
            canonicalTitle = "Hunter x Hunter",
            aliases = setOf("hunter x hunter", "hxh")
        ),
        AnimeAliasEntry(
            canonicalTitle = "Sword Art Online",
            aliases = setOf("sword art online", "sao", "ソードアートオンライン")
        ),
        AnimeAliasEntry(
            canonicalTitle = "Oshi no Ko",
            aliases = setOf("oshi no ko", "推しの子")
        ),
        AnimeAliasEntry(
            canonicalTitle = "Spy x Family",
            aliases = setOf("spy x family", "spyxfamily")
        ),
        AnimeAliasEntry(
            canonicalTitle = "DanDaDan",
            aliases = setOf("dandadan", "ダンダダン")
        ),
        AnimeAliasEntry(
            canonicalTitle = "Dragon Ball Super",
            aliases = setOf("dragon ball super", "dbs", "dragon ball z", "dbz", "dragon ball")
        ),
        AnimeAliasEntry(
            canonicalTitle = "Vinland Saga",
            aliases = setOf("vinland saga")
        ),
        AnimeAliasEntry(
            canonicalTitle = "Haikyuu!!",
            aliases = setOf("haikyuu", "haikyu", "ハイキュー")
        ),
        AnimeAliasEntry(
            canonicalTitle = "Death Note",
            aliases = setOf("death note", "デスノート")
        ),
        AnimeAliasEntry(
            canonicalTitle = "Neon Genesis Evangelion",
            aliases = setOf("neon genesis evangelion", "evangelion", "nge", "新世紀エヴァンゲリオン")
        ),
        AnimeAliasEntry(
            canonicalTitle = "KPop Demon Hunters",
            workType = WorkTypeV3.FILM,
            aliases = setOf("kpop demon hunters", "k pop demon hunters")
        ),
        AnimeAliasEntry(
            canonicalTitle = "Furious 7",
            workType = WorkTypeV3.FILM,
            aliases = setOf("furious 7", "fast and furious 7", "fast & furious 7")
        )
    )

    private val normalizedAliasLookup: Map<String, AnimeAliasEntry> by lazy {
        buildMap {
            knownWorkCatalog.forEach { entry ->
                put(foldForComparison(entry.canonicalTitle), entry)
                entry.aliases.forEach { alias ->
                    put(foldForComparison(alias), entry)
                }
            }
        }
    }

    /**
     * Safely decodes URL percent-encoding (%20, %E3%81%AE, etc.) without treating '+' as space.
     */
    fun safeUrlDecode(raw: String): String {
        if (!raw.contains('%')) return raw
        val sanitizedPercent = raw.replace("+", "%2B")
        return runCatching {
            URLDecoder.decode(sanitizedPercent, StandardCharsets.UTF_8.name())
        }.getOrElse {
            raw.replace("%20", " ")
        }
    }

    /**
     * Removes only technical/promo noise while keeping title, OP/ED/OST markers, and readable casing.
     */
    fun stripTechnicalAndPromoNoise(raw: String): String {
        val decoded = Normalizer.normalize(safeUrlDecode(raw), Normalizer.Form.NFKC)
        return decoded
            .replace(promoPrefixSuffixRegex, " ")
            .replace(technicalNoiseRegex, " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    /**
     * Produces a normalized analysis string preserving structural separators while cleaning noise.
     */
    fun normalizeForAnalysis(raw: String): String {
        val cleaned = stripTechnicalAndPromoNoise(raw)
            .replace("【", "[")
            .replace("】", "]")
            .replace("「", "\"")
            .replace("」", "\"")
            .replace("『", "\"")
            .replace("』", "\"")
            .replace('–', '-')
            .replace('—', '-')
            .replace('−', '-')
            .replace('＿', '_')
            .replace('　', ' ')
        return cleaned
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    /**
     * Accent-folded comparison string preserving Latin + CJK/JP/KR characters for fuzzy matching & regexes.
     */
    fun foldForComparison(raw: String): String {
        val nfkc = Normalizer.normalize(safeUrlDecode(raw), Normalizer.Form.NFKC)
        val nfd = Normalizer.normalize(nfkc, Normalizer.Form.NFD)
        val noMarks = nfd.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
        return noMarks
            .lowercase(Locale.ROOT)
            .replace('_', ' ')
            .replace(Regex("""[^\p{L}\p{N}\s]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    /**
     * Looks up a canonical Anime/Film/Series entry from any Romanji/EN/FR/JP/abbreviation variant.
     */
    fun resolveWorkAlias(rawCandidate: String): AnimeAliasEntry? {
        val folded = foldForComparison(rawCandidate)
        if (folded.isBlank()) return null
        normalizedAliasLookup[folded]?.let { return it }

        // Checklongest matching alias contained as whole phrase inside candidate
        return normalizedAliasLookup.entries
            .filter { (alias, _) ->
                alias.length >= 4 && (
                    folded == alias ||
                        Regex("""(?:^|\s)${Regex.escape(alias)}(?:$|\s)""").containsMatchIn(folded)
                    )
            }
            .maxByOrNull { it.key.length }
            ?.value
    }

    fun allKnownAliasesFor(workTitle: String): List<String> {
        val resolved = resolveWorkAlias(workTitle) ?: return listOf(workTitle)
        return (listOf(resolved.canonicalTitle) + resolved.aliases).distinct()
    }
}
