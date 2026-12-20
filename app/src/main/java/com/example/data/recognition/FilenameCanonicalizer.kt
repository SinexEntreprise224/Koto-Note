package com.example.data.recognition

/**
 * Nettoyage de nom de fichier en amont de l'analyse V3. Les motifs viennent d'un corpus réel
 * (téléchargeurs vidéo→audio, Xender, KuGou, Samsung/Windows, Telegram) :
 *
 *  - suffixes de débit/copie `(256k)`, `(128k)`, `(0)`, `(251)`, ` (1)` ;
 *  - doubles extensions et étiquettes de qualité KuGou `_MQ.kgg`, `_SQ.kgm`, `_HQ`, `_VT` ;
 *  - underscores qui remplacent espaces ET ponctuation (`__` = parenthèse/virgule, `It_s` = `It's`) ;
 *  - mentions « Official Video / Lyrics / Visualizer / HD » entre parenthèses ou séparées par `__` ;
 *  - format `Titre␣␣␣Artiste` (≥ 3 espaces) ;
 *  - préfixe numérique de spam (`4393_`) et noms de sites (`terre2buzz.com`) ;
 *  - traduction chinoise entre parenthèses après un titre japonais.
 *
 * Aucun champ n'est inventé : la fonction ne fait que retirer du bruit ou réordonner `Titre   Artiste`.
 */
object FilenameCanonicalizer {

    private val containerTail = Regex("""(?i)(?:\.(?:kg[mga]{1,2}|mflac|mgg|ncm|qmc\w*|tkm|vpr))+$""")
    private val kugouQuality = Regex("""(?i)[_ ](?:MQ|SQ|HQ|VT|ZQ|PQ)$""")
    private val trailingBitrate = Regex("""(?i)\s*[(\[]\s*\d{1,4}\s*k(?:bps)?\s*[)\]]\s*$""")
    private val trailingCounter = Regex("""\s*\(\d{1,4}\)\s*$""")
    // « 01 - Titre », « 02. Titre », « 03_Titre » mais pas « 1999 », « 7 Rings » ni « 21 Guns »
    private val leadingTrackNumber = Regex("""^\(?0?\d{1,2}\)?\s*(?:[-.)]\s+|_\s*-\s*)(?=\p{L})""")
    private val leadingJunkNumber = Regex("""^\d{3,5}_(?=\D)""")
    // « [@download_it_bot mp3] Titre » : préfixe de bot Telegram, jamais un artiste
    private val botPrefix = Regex("""^\[@[^\]]*]\s*""")
    private val siteName = Regex("""(?i)\b[\w-]+\.(?:com|net|ng|org|co|fm|ru|me|cc)(?:\.[a-z]{2})?\b""")
    private val tripleSpace = Regex("""\s{3,}""")
    private val bracketGroup = Regex("""[(\[（【「『][^()\[\]（）【】「」『』]*[)\]）】」』]""")
    private val contractionFix = Regex("""(?i)\b([A-Za-z]{2,}) (s|t|re|ve|ll)(?![\p{L}\p{N}])""")
    private val trailingNoiseWords = Regex("""(?i)(?:[\s_]+|(?<=[」』)\]】"]))(?:official\s+)?(?:(?:music|lyric|hd)[\s_]+video|lyrics?|mv|official[\s_]+audio)\s*$|[\s_]+official\s*$""")
    private val standaloneNoise = Regex(
        """(?i)(?<![\p{L}\p{N}])(?:vostfr|vostf|multi[\s-]?subs?|official[\s_]+(?:(?:music|lyric|hd)[\s_]+)?(?:video|audio|visuali[sz]er)|""" +
            """(?:lyric|lyrics|music|performance|exclusive[\s_]+performance|animated|visual)[\s_]+video|official[\s_]+song|lyrics?[\s_]+vietsub|\d{3,4}p(?:\d{2})?|\d{2}[\s_]*fps|""" +
            """with[\s_]+lyrics|(?:eng(?:lish)?)[\s_]+sub(?:titles?)?|soundtrack[\s_]+from[\s_]+the[\s_]+netflix[\s_]+film|sony[\s_]+animation|(?:official[\s_]+)?(?:song|music)[\s_]+clip)(?![\p{L}\p{N}])"""
    )
    private val featWord = Regex("""(?i)\b(?:feat|ft|featuring)\b""")

    private val noiseSegment = Regex(
        """(?i)^(?:official\s+)?(?:(?:music|lyric|lyrics|hd|uhd|4k|animated|full|audio|song|visuali[sz]er|creditless|clean|dirty)\s+)*""" +
            """(?:video|audio|visuali[sz]er|clip|mv|m/v|version\s+audio|lyrics?(?:\s+video)?)$|""" +
            """^(?:hd|uhd|4k|1080p|720p|480p|60\s*fps|30\s*fps|cc|explicit|clean|hq|hd\s+video|with\s+lyrics|w\s+lyrics|sub(?:titles?)?(?:\s+\w+)?|eng\s+sub|vostfr|vf|multi\s*subs?)$|""" +
            """^\S+\.(?:com|net|ng|org|co|fm|ru|me|cc)(?:\.[a-z]{2})?$|""" +
            """^lyrics?\b.*$|^official\b.*$|^(?:full\s+)?(?:hd\s+)?(?:uhd\s+)?creditless(?:\s*\W?\s*subtitles)?$|""" +
            """^(?:(?:hd|uhd|4k|2160p|1080p|720p|480p|\d+\s*fps|creditless|cc|nc|ncop|nced|tv[\s-]?size)\s*[,/&+|┃｜–-]?\s*)+$|""" +
            """^(?:sony\s+animation|netflix|kpop\s+demon\s+hunters|officiel(?:le)?|clip\s+officiel)$"""
    )

    private val hanOnly = Regex("""[一-鿿]""")
    private val kana = Regex("""[぀-ヿ]""")
    private val keepInner = Regex("""(?i)feat|ft\.|ver|live|remix|inst|tv size|album|full|short|op|ed|ost|from""")
    private val chineseTranslation = Regex("""(\([^()]*\))""")

    private val nonMusicPatterns = listOf(
        Regex("""^(?:AUD|PTT|VID|IMG)-\d{8}-WA\d+""", RegexOption.IGNORE_CASE),
        Regex("""^\d_\d{10,}$"""),
        Regex("""^\d{10,}$"""),
        Regex("""(?i)^[0-9a-f]{8}_[0-9a-f]{4}_[0-9a-f]{4}_[0-9a-f]{4}_[0-9a-f]{12}"""),
        Regex("""(?i)^(?:voix|voice|appel|call|message vocal|voicemail|enregistrement(?: d'appel)?|call recording|recording)\b.*\d{6}[_ -]\d{6}\s*$"""),
        Regex("""(?i)^(?:voix|voice|enregistrement)\s+\d{3,}\s*$""")
    )

    /** Marqueur persistant (researchAttempts) : fichier jugé non musical, jamais renvoyé aux sources en ligne. */
    const val NON_MUSIC_ATTEMPTS = 99

    fun isMarkedNonMusic(researchAttempts: Int) = researchAttempts >= NON_MUSIC_ATTEMPTS

    /** `true` pour messages vocaux, notes WhatsApp, enregistrements d'appels : inutile de les rechercher en ligne. */
    fun isLikelyNonMusic(fileName: String): Boolean {
        val base = fileName.substringBeforeLast('.').ifBlank { fileName }.trim()
        return nonMusicPatterns.any { it.containsMatchIn(base) }
    }

    fun canonicalize(rawBase: String): String {
        var s = decodePercent(rawBase.trim()).replace('\u3000', ' ')
        if (s.isEmpty()) return s

        // « Alan Walker ‒ Darkside » : tirets typographiques isolés = séparateur artiste/titre
        s = s.replace(Regex("""(?<=[\s_])[‒―–—](?=[\s_])"""), "-")
        s = stripTails(s)
        s = botPrefix.replace(s, "")
        s = leadingJunkNumber.replace(s, "")
        s = leadingTrackNumber.replace(s, "")
        s = dropNoiseBrackets(s)   // retire d'abord « (site.com.cm) », « (Official Video) »…
        s = siteName.replace(s, " ")

        val underscoreStyle = '_' in s && (' ' !in s || s.count { it == '_' } >= 4)
        if (underscoreStyle) {
            s = decodeUnderscores(s)
        } else if (tripleSpace.containsMatchIn(s) && (" - " !in s || tripleSpaceTailIsArtist(s))) {
            s = reorderTitleArtist(s)
        } else {
            s = dropNoiseBrackets(s)
        }
        s = dropChineseTranslation(s)
        s = stripTrailingNoiseWords(s)
        s = standaloneNoise.replace(s, " ")
        s = restructureJapaneseBrackets(s)
        s = s.replace('“', ' ').replace('”', ' ')
        return s.replace(Regex("""\s+"""), " ").trim().ifBlank { rawBase.trim() }
    }

    private val percentEscape = Regex("""%[0-9A-Fa-f]{2}""")

    /** `G%C3%A9n%C3%A9rique`, `%5B4K%5D` : noms enregistrés encodés comme une URL. */
    private fun decodePercent(s: String): String {
        if (!percentEscape.containsMatchIn(s)) return s
        return try {
            java.net.URLDecoder.decode(s.replace("+", "%2B"), "UTF-8")
        } catch (e: IllegalArgumentException) {
            s
        }
    }

    /** `Zenzenzense - movie ver.   RADWIMPS` : le " - " appartient au titre, l'artiste est après les 3 espaces. */
    private fun tripleSpaceTailIsArtist(s: String): Boolean {
        val tail = s.split(tripleSpace).last().trim()
        val head = s.substringBeforeLast(tail).trim()
        return tail.isNotEmpty() && " - " !in tail && tail.length <= 40 && " - " in head
    }

    private fun stripTails(input: String): String {
        var s = input
        repeat(6) {
            val before = s
            s = containerTail.replace(s, "")
            s = kugouQuality.replace(s, "")
            s = trailingBitrate.replace(s, "")
            s = trailingCounter.replace(s, "")
            if (s == before) return s.trim()
        }
        return s.trim()
    }

    private val versionInfo = Regex("""(?i)\b(?:remix|mix|ver|version|edit|feat|ft|live|acoustic|instrumental|cover|prod|from|remaster(?:ed)?|extended|radio|club|original|sped|slowed|nightcore|tv\s*size)\b""")
    private val doubleUnderscore = Regex("(?<!_)__(?!_)")

    /**
     * Les téléchargeurs remplacent la ponctuation par `_` : `___` = séparateur isolé (`&`, `|`, `,`),
     * `__` = parenthèse OU guillemet (ambigu), `_` seul = espace, `It_s` = `It's`.
     * Une paire `__ … __` devient une parenthèse seulement si son contenu ressemble à une info de version
     * (remix, feat, live, ver…) ; sinon c'était un guillemet et on garde un simple espace.
     */
    private fun decodeUnderscores(input: String): String {
        quotedLeadTitle(input)?.let { return it }
        var src = input.replace("_-_", " - ").replace(Regex("_{3,}"), " ‖ ")
        val marks = doubleUnderscore.findAll(src).map { it.range.first }.toList()
        if (marks.isNotEmpty()) {
            val sb = StringBuilder(src)
            var k = marks.size - if (marks.size % 2 == 1) 1 else 0
            // Dernier marqueur isolé : simple espace
            if (marks.size % 2 == 1) {
                val tail = src.substring(marks.last() + 2).trimStart('_', ' ')
                val sep = if (" - " in src || featWord.containsMatchIn(tail.take(6))) "  " else " - "   // `LiSA__Gurenge` : séparateur artiste/titre
                sb.replace(marks.last(), marks.last() + 2, sep)
            }
            while (k > 0) {
                val close = marks[k - 1]
                val open = marks[k - 2]
                val inner = src.substring(open + 2, close).replace('_', ' ')
                val trimmed = inner.trim()
                if (noiseSegment.matches(trimmed) || standaloneNoise.replace(trimmed, "").isBlank()) {
                    sb.replace(open, close + 2, "  ")      // `__Lyrics__`, `__Official Video__` : supprimé
                } else {
                    val asParen = versionInfo.containsMatchIn(inner)
                    sb.replace(close, close + 2, if (asParen) ") " else "  ")
                    sb.replace(open, open + 2, if (asParen) " (" else "  ")
                }
                k -= 2
            }
            src = sb.toString()
        }
        val withSpaces = src.replace('_', ' ')
        val segments = dropNoiseBrackets(withSpaces).split('‖')
            .map { it.trim().trim('-').trim() }.filter { it.isNotEmpty() }
        val kept = segments.filterNot { noiseSegment.matches(it) }
        val out = StringBuilder()
        for ((idx, seg) in kept.withIndex()) {
            if (idx > 0) out.append(if (featWord.containsMatchIn(out)) ", " else " ")
            out.append(seg)
        }
        return contractionFix.replace(out.toString()) { "${it.groupValues[1]}'${it.groupValues[2].lowercase()}" }
    }

    private const val QUOTED_CLOSERS = "”\"」』"
    private val contextWords = Regex("""(?i)official|lyric|soundtrack|video|clip|feat|ft\.|from the""")

    /**
     * `“Path”_KPop_Demon_Hunters__Soundtrack_from_the_Netflix_Film____Jokers` → `Jokers - Path`.
     * Le titre est la partie entre guillemets (ou collée au `_` d'ouverture) ; l'artiste est le dernier
     * bloc isolé par `___` s'il n'est pas du bruit ; le reste (franchise, chaîne YouTube) est ignoré.
     */
    private fun quotedLeadTitle(src: String): String? {
        if (src.length < 6 || "_-_" in src) return null
        val first = src.first()
        val title: String
        val rest: String
        if (first in "“\"「『") {
            val close = src.indexOfAny(QUOTED_CLOSERS.toCharArray(), 1)
            if (close < 0) return null
            title = src.substring(1, close)
            rest = src.substring(close + 1)
        } else if (first == '_' && src[1].isLetterOrDigit()) {
            val m = Regex("_{2,}").find(src, 1) ?: return null
            title = src.substring(1, m.range.first)
            rest = src.substring(m.range.first)
            if (!contextWords.containsMatchIn(rest)) return null
        } else return null
        val cleanTitle = contractionFix.replace(title.replace('_', ' ').trim()) { "${it.groupValues[1]}'${it.groupValues[2].lowercase()}" }
        if (cleanTitle.length < 2 || cleanTitle.length > 60) return null
        val segments = rest.split(Regex("_{3,}")).map { it.replace('_', ' ').trim() }.filter { it.isNotEmpty() }
        val lone = segments.singleOrNull()?.let { standaloneNoise.replace(it, " ").replace(Regex("""\s+"""), " ").trim() }
        val artist = if (segments.size == 1) {
            lone?.takeIf { it.isNotBlank() && !noiseSegment.matches(it) && !contextWords.containsMatchIn(it) && it.length <= 40 && it.none { c -> c in ".,:" } }
        } else {
            segments.lastOrNull()?.takeIf { !noiseSegment.matches(it) && !contextWords.containsMatchIn(it) && it.length <= 40 }
        }
        val feat = Regex("""(?i)\b(?:feat|ft)\.?\s+(.+?)(?:\s+from\s+.*)?$""")
            .find(segments.firstOrNull().orEmpty())?.groupValues?.get(1)?.trim()
        val fullTitle = if (feat != null) "$cleanTitle feat. $feat" else cleanTitle
        return if (artist != null) "$artist - $fullTitle" else fullTitle
    }

    private val jpGroup = Regex("""[「『]([^」』]+)[」』]""")
    private val jpWrapper = Regex("""(?:TV)?アニメ\s*[「『][^」』]*[」』]""")
    private val jpBadToken = Regex("""(?i)(?:アニメ|映画|ドラマ|テーマ|主題歌|映像|ムービー|ノンクレジット\S*|オープニング|エンディング|公式|歌|OP|ED|TV)$""")
    private val jpNoiseInner = Regex("""(?i)^(?:creditless|uhd|4k|hd|\d+\s*fps|lyric\s*video|music\s*video|full)\b.*$|映像|ノンクレジット""")
    private val jpTokenBefore = Regex("""([^\s「」『』｜|／/：:＜＞<>【】\[\]（）()、,]+)$""")
    private val jpTokenAfter = Regex("""^([^\s「」『』｜|／/：:＜＞<>【】\[\]（）()、,]+)""")

    /** `YOASOBI「夜に駆ける」` / `TVアニメ『ダンダダン』HAYASii「Hunting Soul」` / `「蕾」Omoinotake` → `Artiste - Titre`. */
    private fun restructureJapaneseBrackets(input: String): String {
        if (!jpGroup.containsMatchIn(input)) return input
        val s = jpWrapper.replace(input, " ").replace('\u3000', ' ')
        if (" - " in s) {
            // « Ending Full『LIFE』by Rude-α » : on retire seulement les crochets, l'analyse « Titre by Artiste » suit
            val dash = s.indexOf(" - ")
            return jpGroup.replace(s) { m ->
                val inner = m.groupValues[1].trim()
                if (m.range.first < dash || jpNoiseInner.containsMatchIn(inner)) " " else " $inner "
            }
        }
        val groups = jpGroup.findAll(s).filter { !jpNoiseInner.containsMatchIn(it.groupValues[1].trim()) }.toList()
        for (g in groups) {
            val title = g.groupValues[1].trim()
            val before = s.substring(0, g.range.first)
            val gap = before.length - before.trimEnd(' ').length
            val token = jpTokenBefore.find(before.trimEnd(' '))?.value
            if (token != null && gap <= 1 && token.length <= 30 && !jpBadToken.containsMatchIn(token)) return "$token - $title"
        }
        for (g in groups) {
            val title = g.groupValues[1].trim()
            val after = s.substring(g.range.last + 1).trimStart(' ')
            val token = jpTokenAfter.find(after)?.value
            if (token != null && token.length <= 30 && !jpBadToken.containsMatchIn(token)) return "$token - $title"
        }
        return jpGroup.replace(s) { m -> if (jpNoiseInner.containsMatchIn(m.groupValues[1].trim())) " " else " ${m.groupValues[1].trim()} " }
    }

    /** `Titre Lyrics` / `Titre MUSIC VIDEO` : retire la mention finale sans vider un titre réel (`Artiste - Video`). */
    private fun stripTrailingNoiseWords(s: String): String {
        val stripped = trailingNoiseWords.replace(s, "").trim()
        val hasContentAfterSeparator = " - " !in stripped || stripped.substringAfterLast(" - ").isNotBlank()
        return if (stripped.length >= 3 && hasContentAfterSeparator && !stripped.endsWith("-")) stripped else s
    }

    private fun dropNoiseBrackets(s: String): String =
        bracketGroup.replace(s) { m ->
            val inner = m.value.substring(1, m.value.length - 1).replace('_', ' ').replace(Regex("""\s+"""), " ").trim()
            if (noiseSegment.matches(inner)) " " else m.value
        }

    /** `Titre   Artiste` → `Artiste - Titre` (dernier segment = artiste). */
    private fun reorderTitleArtist(input: String): String {
        val parts = input.split(tripleSpace).map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.size < 2) return input
        val artist = parts.last()
        val title = dropNoiseBrackets(parts.dropLast(1).joinToString(" ")).trim()
        if (artist.isEmpty() || title.isEmpty()) return input
        return "$artist - $title"
    }

    /** `ピースサイン (V字手势)` : retire la traduction chinoise placée après un titre japonais. */
    private fun dropChineseTranslation(s: String): String {
        if (!kana.containsMatchIn(s)) return s
        return chineseTranslation.replace(s) { m ->
            val inner = m.value.substring(1, m.value.length - 1)
            val translation = hanOnly.containsMatchIn(inner) && !kana.containsMatchIn(inner) && !keepInner.containsMatchIn(inner)
            val beforeHasKana = kana.containsMatchIn(s.substring(0, m.range.first))
            if (translation && beforeHasKana) " " else m.value
        }
    }
}
