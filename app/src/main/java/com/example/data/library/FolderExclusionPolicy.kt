package com.example.data.library

import com.example.data.local.FolderRuleEntity
import com.example.domain.model.FolderRuleType

object FolderExclusionPolicy {

    data class DefaultRule(
        val pattern: String,
        val displayName: String,
        val ruleType: FolderRuleType
    )

    val defaultRules: List<DefaultRule> = listOf(
        // Explicitly included Telegram music folders
        DefaultRule("Telegram/Telegram Audio", "Téléchargements musicaux Telegram", FolderRuleType.INCLUDE),
        DefaultRule("Telegram/Telegram Documents", "Documents audio Telegram", FolderRuleType.INCLUDE),
        DefaultRule("Download/Telegram", "Dossier Download/Telegram", FolderRuleType.INCLUDE),
        DefaultRule("Music/Telegram", "Dossier Music/Telegram", FolderRuleType.INCLUDE),
        // Excluded system, cache, voice notes and messaging recordings
        DefaultRule("/Android/data", "Cache applications (Android/data)", FolderRuleType.EXCLUDE),
        DefaultRule("/Android/obb", "Données OBB (Android/obb)", FolderRuleType.EXCLUDE),
        DefaultRule("/.thumbnails", "Miniatures système", FolderRuleType.EXCLUDE),
        DefaultRule("/cache/", "Dossiers cache", FolderRuleType.EXCLUDE),
        DefaultRule("/.cache/", "Dossiers cache cachés", FolderRuleType.EXCLUDE),
        DefaultRule("/temp/", "Fichiers temporaires", FolderRuleType.EXCLUDE),
        DefaultRule("WhatsApp Voice Notes", "Messages vocaux WhatsApp", FolderRuleType.EXCLUDE),
        DefaultRule("WhatsApp Audio", "Audios de conversation WhatsApp", FolderRuleType.EXCLUDE),
        DefaultRule("Telegram/Telegram Voice", "Messages vocaux Telegram", FolderRuleType.EXCLUDE),
        DefaultRule("Voice Recorder", "Enregistreur vocal", FolderRuleType.EXCLUDE),
        DefaultRule("SoundRecorder", "Enregistrements vocaux", FolderRuleType.EXCLUDE),
        DefaultRule("CallRecordings", "Enregistrements d'appels", FolderRuleType.EXCLUDE),
        DefaultRule("Recordings/Call", "Appels enregistrés", FolderRuleType.EXCLUDE),
        DefaultRule("Messenger", "Audios Messenger", FolderRuleType.EXCLUDE),
        DefaultRule("Viber", "Audios Viber", FolderRuleType.EXCLUDE),
        DefaultRule("/Notifications", "Sonneries et notifications", FolderRuleType.EXCLUDE),
        DefaultRule("/Ringtones", "Sonneries système", FolderRuleType.EXCLUDE),
        DefaultRule("/Alarms", "Alarmes système", FolderRuleType.EXCLUDE)
    )

    fun isPathIncluded(
        folderPath: String,
        fileName: String,
        durationMs: Long,
        userRules: List<FolderRuleEntity>
    ): Boolean {
        val normPath = folderPath.lowercase()
        val normFile = fileName.lowercase()

        // 1. User-defined explicit rules take highest priority (INCLUDE overrides EXCLUDE)
        val matchingUserIncludes = userRules.filter {
            it.ruleType == FolderRuleType.INCLUDE && !it.isSystemDefault &&
                normPath.contains(it.pathOrUri.lowercase())
        }
        if (matchingUserIncludes.isNotEmpty()) return true

        val matchingUserExcludes = userRules.filter {
            it.ruleType == FolderRuleType.EXCLUDE && !it.isSystemDefault &&
                normPath.contains(it.pathOrUri.lowercase())
        }
        if (matchingUserExcludes.isNotEmpty()) return false

        // 2. Telegram music download exception: include Telegram Audio / Download/Telegram unless clearly voice note
        val isTelegramMusicFolder = normPath.contains("telegram/telegram audio") ||
            normPath.contains("telegram/telegram documents") ||
            normPath.contains("download/telegram") ||
            normPath.contains("music/telegram")

        if (isTelegramMusicFolder) {
            val looksLikeTelegramVoiceNote = (normFile.startsWith("audio_") || normFile.startsWith("voice_")) &&
                normFile.endsWith(".ogg") && durationMs in 1..90_000
            return !looksLikeTelegramVoiceNote
        }

        // 3. Respect system default rules (user can also delete/toggle them in Sources)
        val activeDefaults = userRules.filter { it.isSystemDefault }
        val rulesToCheck = if (activeDefaults.isNotEmpty()) {
            activeDefaults.map { DefaultRule(it.pathOrUri, it.displayName, it.ruleType) }
        } else {
            defaultRules
        }

        for (rule in rulesToCheck) {
            if (rule.ruleType == FolderRuleType.EXCLUDE && normPath.contains(rule.pattern.lowercase())) {
                return false
            }
        }

        // 4. Filter out very short UI sound effects (< 12s) unless explicitly included
        if (durationMs in 1..11_999) {
            return false
        }

        return true
    }
}
