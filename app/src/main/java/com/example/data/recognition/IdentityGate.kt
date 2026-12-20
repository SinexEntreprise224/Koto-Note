package com.example.data.recognition

import java.text.Normalizer

/**
 * Règles « sûr ou rien » reprises de Downtify (library/catalog.py, metadata/isrc.py, metadata/acoustid.py) :
 *
 * - deux fichiers sont la même chanson quand l'artiste principal et le titre, normalisés, sont identiques
 *   (« feat. », « with », « remaster » ne comptent pas, « Live » ou « Remix » si) ;
 * - un catalogue ne confirme un enregistrement que si sa durée est à 3 s près ;
 * - un ISRC n'est retenu que si TOUS les résultats qui concordent donnent le même code ;
 * - un ISRC se reconnaît à sa forme : 2 lettres, 3 caractères, 7 chiffres.
 */
object IdentityGate {

    /** Deux catalogues donnent la durée d'un même enregistrement à quelques secondes près. */
    const val SAME_RECORDING_MS = 3_000L

    private val SAME_SONG_TAG = Regex("""[(\[](?:(?:feat|ft|with)\b|[^)\]]*remaster)[^)\]]*[)\]]""")
    private val FEAT_TAIL = Regex("""\s(feat|ft)\.?\s.*$""")
    private val REMASTER_TAIL = Regex("""\s-\s[^-]*remaster[^-]*$""")
    private val ARTIST_SPLIT = Regex(""",|;| & """)
    private val ISRC_FORM = Regex("""^[A-Z]{2}[A-Z0-9]{3}\d{7}$""")
    private val DIACRITICS = Regex("""\p{Mn}+""")

    fun fold(text: String): String =
        DIACRITICS.replace(Normalizer.normalize(text, Normalizer.Form.NFD), "").lowercase()

    private fun clean(text: String): String {
        var folded = fold(text)
        folded = SAME_SONG_TAG.replace(folded, " ")
        folded = FEAT_TAIL.replace(folded, " ")
        folded = REMASTER_TAIL.replace(folded, " ")
        val alnum = folded.map { if (it.isLetterOrDigit()) it else ' ' }.joinToString("")
        return alnum.split(' ').filter { it.isNotEmpty() }.joinToString(" ")
    }

    /** « artiste principal|titre », vide de part et d'autre quand rien n'est exploitable. */
    fun songKey(artist: String, title: String): String {
        val first = ARTIST_SPLIT.split(artist, limit = 2).first().trim()
        return "${clean(first)}|${clean(title)}"
    }

    fun hasKey(key: String): Boolean = key != "|" && !key.startsWith("|") && !key.endsWith("|")

    /** L'ISRC en 12 caractères (`US-CM5-16-00061` ou `uscm51600061`), vide si ce n'en est pas un. */
    fun normalizeIsrc(raw: String?): String {
        val code = raw.orEmpty().replace(Regex("""[\s-]"""), "").uppercase()
        return if (ISRC_FORM.matches(code)) code else ""
    }

    data class Candidate(
        val artists: List<String>,
        val title: String,
        val durationMs: Long = 0L,
        val isrc: String = ""
    )

    /**
     * Le candidat est-il l'enregistrement du fichier ? Même chanson (clé) ET durée à 3 s près.
     * Une durée inconnue d'un côté ne bloque pas : les noms concordent déjà.
     */
    fun isSameRecording(artist: String, title: String, durationMs: Long, candidate: Candidate): Boolean {
        val wanted = songKey(artist, title)
        if (!hasKey(wanted)) return false
        val sameSong = candidate.artists.any { songKey(it, candidate.title) == wanted }
        if (!sameSong) return false
        if (durationMs <= 0L || candidate.durationMs <= 0L) return true
        return kotlin.math.abs(durationMs - candidate.durationMs) <= SAME_RECORDING_MS
    }

    fun strictMatches(artist: String, title: String, durationMs: Long, candidates: List<Candidate>): List<Candidate> =
        candidates.filter { isSameRecording(artist, title, durationMs, it) }

    /**
     * L'ISRC que partagent tous les résultats concordants ; null s'ils divergent ou si aucun n'en donne.
     * Moins sûr = rien d'écrit.
     */
    fun unanimousIsrc(matches: List<Candidate>): String? {
        val codes = matches.map { normalizeIsrc(it.isrc) }.filter { it.isNotEmpty() }.toSet()
        return codes.singleOrNull()
    }

    /** Comment une identification a été établie, du plus sûr au moins sûr. */
    enum class Verdict(val label: String) {
        ISRC_CONFIRMED("Confirmé par ISRC"),
        SAME_RECORDING("Même enregistrement (artiste, titre, durée à 3 s)"),
        APPROXIMATE("Correspondance approximative"),
        UNKNOWN("Non confirmé")
    }
}
