# KotoNote — Documentation Technique & Journal des Modifications

> **Règle de maintenance :** Avant toute modification future, lire en priorité ce fichier `README.md` pour connaître l'architecture, les emplacements de fichiers et l'historique sans relire l'ensemble du projet. À la fin de chaque intervention, consigner les changements effectués dans le **Journal des modifications** en bas de ce document.

---

## 1. Identité du projet
- **Nom de l'application :** `KotoNote` (`app/src/main/res/values/strings.xml`, `metadata.json`, `settings.gradle.kts`)
- **Namespace :** `com.example`
- **Application ID :** `com.aistudio.kotonote.vrmkqz`
- **Stack technique :** Kotlin, Jetpack Compose (Material Design 3), Navigation Compose (`@Serializable`), Room (`version = 9`), DataStore Preferences, Jetpack Glance AppWidget (`1.1.1`), WorkManager (`2.12.0`), Media3 (`ExoPlayer` + `MediaSessionService`), Retrofit + OkHttp + Moshi, Coil, `mp3agic`.

---

## 2. Cartographie des fichiers clés

### Point d'entrée & Navigation
- `app/src/main/java/com/example/KotoNoteApp.kt` : Initialisation lazy des singletons (DB, Scanner, RecognitionEngine, StorageManager, SleepScheduleDataStore, BackupExporter, BackupImporter, Repository, PlayerController) avec callbacks statistiques d'écoute + synchro Widget Glance, et initialisation protégée (`runCatching`) dans `onCreate()`.
- `app/src/main/java/com/example/MainActivity.kt` : Edge-to-edge, permissions audio (`READ_MEDIA_AUDIO` / `READ_EXTERNAL_STORAGE`) + `POST_NOTIFICATIONS`, sélecteur SAF (`OpenDocumentTree`), consentement de suppression système, export/import ZIP (`CreateDocument` / `OpenDocument`), export `.lrc` (`CreateDocument`), gestion des intents Widget Glance (`EXTRA_OPEN_PLAYER` / `EXTRA_WIDGET_ACTION`), scan silencieux au lancement.
- `app/src/main/java/com/example/ui/navigation/KotoNoteNavigation.kt` : `ModalNavigationDrawer` + `NavHost`. Écran d'accueil unique = `LibraryRoute` (`Bibliothèque`). Menu hamburger donnant accès à : `Bibliothèque`, `Identifier`, `File d'attente`, `Doublons`, `Statistiques`, `Sources et dossiers`, `Paramètres & Veille`, `Exporter (.zip)` et `Importer / Restaurer (.zip)`.

### Couche UI (Écrans & Composants)
- `app/src/main/java/com/example/ui/screens/LibraryScreen.kt` : Inspiré de Samsung Music (One UI sombre OLED). 3 onglets supérieurs : **Morceaux**, **Playlists**, **Dossiers** (sans onglet Accueil séparé ni onglets Animé/OST au sommet). Recherche, tri (`A → Z`, `Z → A`, `Plus récents`), filtres d'identification (`Tous`, `Complet`, `Partiel`, `Inconnu`), barre alphabétique, changement d'image locale par morceau (`PickVisualMedia`), lecture de dossier, exclusion.
- `app/src/main/java/com/example/ui/screens/PlaylistsScreen.kt` : 5 sous-onglets : **Animes**, **Artistes**, **Séries**, **Films**, **Personnelles**.
  - Grille **2×2** avec grandes pochettes arrondies pour Animes, Séries, Films et Personnelles ; liste triable pour Artistes.
  - Bouton **Tout lire** ciblé par onglet (ex. lire uniquement tous les Animés / Séries / Films).
  - Gestion manuelle complète (ajouter, renommer sans créer de doublon, upload d'image locale via Photo Picker, recherche en ligne, suppression avec conservation des morceaux en bibliothèque).
  - Détail d'un Animé : **OP / ED / OST** avec édition du numéro d'OP/ED même après enregistrement ; Séries & Films : **OST uniquement**.
  - Personnelles : **Playlists intelligentes** (Les plus écoutés, Écoutés récemment, Ajouts récents, Jamais écoutés, À compléter), raccourci **Statistiques**, pochette locale ou URL, ajout multiple de morceaux, réorganisation.
  - Bouton **Doublons probables** sur les onglets **Animes**, **Séries**, **Films** et **Artistes** avec possibilité de fusionner ou d'ignorer définitivement une paire.
- `app/src/main/java/com/example/ui/screens/PlaylistDialogs.kt` : Dialogues d'édition de fiches (Nom + Image, sans champ description), détection intelligente de proximité de nom (`NameSimilarity`), sélection multiple de morceaux avec attribution simultanée OP/ED/OST et exclusion des morceaux déjà assignés à une autre œuvre/artiste, dialogue unifié des doublons probables (Artiste, Animé, Série, Film).
- `app/src/main/java/com/example/ui/screens/IdentificationScreen.kt` : Éditeur et file d'identification avec jauge **5/5** (Pochette, Artiste, Type validé, Chanteur, Paroles), export direct `.lrc`, relance globale ou champ par champ, sélection/création d'artiste reliée au catalogue des artistes, reset complet de l'identification si le titre est modifié, image locale.
- `app/src/main/java/com/example/ui/screens/PlayerScreen.kt` : Lecteur complet à 2 onglets (**Lecture**, **Paroles**) sans onglet vidéo : pochette, contrôles, boutons **`- 10 secondes` / `+ 10 secondes`**, bouton **Favoris**, **Minuteur de sommeil** (15/30/45/60 min, fin du morceau, fondu doux), **Vitesse de lecture** (`0.75×` à `1.5×`), barre de progression, bouton d'édition des infos (`Modifier`), file d'attente, paroles LRC synchronisées avec translittération française et export multi-format.
- `app/src/main/java/com/example/ui/screens/LockScreenPlayerActivity.kt` : Lecteur sur écran verrouillé activé lors de l'extinction de l'écran en cours de lecture (`ACTION_SCREEN_OFF` dans `PlaybackService`), style Samsung Music (capsule `KotoNote`, pochette, barre de progression, boutons **`- 10 secondes` / `+ 10 secondes`**, Précédent/Lecture-Pause/Suivant, Aléatoire/Répétition continu-tout-un/File/Favoris/Paroles).
- `app/src/main/java/com/example/ui/screens/StatisticsScreen.kt` : Tableau de bord d'écoute (total écoutes, temps cumulé, titres joués) avec classements **Top Titres**, **Top Œuvres**, **Top Artistes** et réinitialisation sécurisée.
- `app/src/main/java/com/example/ui/screens/DuplicatesScreen.kt` : Doublons audio (hash exact / signature acoustique / proximité de titre sans confondre OP1 vs OP2 ou TV Size vs Full) + doublons probables d'artistes et d'œuvres (Animes, Séries, Films).
- `app/src/main/java/com/example/ui/screens/SourcesScreen.kt` : Règles d'inclusion/exclusion de dossiers, SAF, liste des morceaux retirés de la bibliothèque (table `excluded_tracks`) réintégrables à tout moment, journaux d'analyse.
- `app/src/main/java/com/example/ui/screens/QueueScreen.kt` : File d'attente temporaire réordonnançable.
- `app/src/main/java/com/example/ui/screens/SettingsScreen.kt` : Planificateur nocturne, écriture de tags MP3, mode par défaut, toggle lecteur écran verrouillé + aperçu, actions Widget d'accueil & Statistiques (ouvrir statistiques, actualiser widget, réinitialiser statistiques).
- `app/src/main/java/com/example/widget/` (`KotoNotePlayerWidget.kt`, `KotoNoteWidgetReceiver.kt`, `WidgetSyncManager.kt`) : Widget Jetpack Glance responsive (`4×1` compact et `4×2` étendu) style OLED sombre avec synchro DataStore bidirectionnelle complète (titre, lecture, favoris, aléatoire, répétition continu/tout/un, position/durée), décodage bitmap borné `RGB_565` (≤ 192 px), boutons `ActionCallback` (`Play/Pause`, `Précédent`, `Suivant`, `Aléatoire`, `Répétition`, **`10 secondes`**) et ouverture du lecteur.
- `app/src/main/java/com/example/ui/components/KotoNoteComponents.kt` : Composants partagés (`OneUiCategoryTabs`, `OneUiContentSheet`, `TrackListRow`, `MiniPlayerBar`, `ProfileCoverArt`, `IdentificationFilterBar`, `SortMenuPill`, `AlphabetIndexBar`, etc.).
- `app/src/main/java/com/example/ui/components/VinylTurntableArtwork.kt` : Platine vinyle animée sur `PlayerScreen` (rotation continue à inertie, sillons Canvas + reflet fixe, halo respirant teinté par mode, bras de lecture articulé, pochette circulaire réactive à la pression/lecture/balayage).
- `app/src/main/java/com/example/ui/theme/` : `Color.kt`, `Type.kt` (Outfit, Plus Jakarta Sans, JetBrains Mono), `Theme.kt`.

### Données, Métadonnées, Reconnaissance & Lecture
- `app/src/main/java/com/example/domain/model/Models.kt` & `V3RecognitionModels.kt` : Enums (`RecognitionMode`, `WorkCategory`, `AnimeThemeType` avec `INSERT_SONG`, `WorkTypeV3`, `MusicTypeV3`, `CatalogAssociationStatus`, `ManualLockField`, `MaintenancePhase`), modèles `StructuredTrackAnalysis`, `MaintenanceStatusSnapshot`, complétude **4/4** (Pochette, Artiste, Type, Paroles) et `2/2` profils.
- `app/src/main/java/com/example/data/local/Entities.kt`, `KotoNoteDao.kt`, `KotoNoteDatabase.kt` : Schéma Room v9 (`tracks` étendu avec `rejectedSourcesJson`, `resolvedFieldSourcesJson`, `maintenance_checkpoints` avec `cachedProbableDuplicatesJson`, + table `internal_conflict_audit` invisible en UI) et migrations `MIGRATION_1_2` → `MIGRATION_8_9`.
- `app/src/main/java/com/example/data/KotoNoteRepository.kt` : Flux réactifs, synchronisation par lots, regroupement Anime en **4 catégories** (`Opening`, `Ending`, `Insert Song`, `OST`) et Films/Séries en **OST uniquement**, verrous manuels persistants (`ManualLockField` + `unlockManualOverrides`), exécution unifiée des 3 trackers locaux silencieux, promotion complète vers Artistes et gestion des catalogues/statistiques.
- `app/src/main/java/com/example/data/recognition/V3NormalizationEngine.kt`, `V3TrackParsingEngine.kt`, `RecognitionEngine.kt`, `CatalogMatchingEngine.kt`, `AnimeArtistExclusionTracker.kt`, `LocalConflictTrackers.kt` & `SourceRotationCodec.kt` : Normalisation V3, règles modulaires OP/ED/OST/Insert/Film/Série/Collab/Versions, rapprochement bidirectionnel adaptatif multi-critères avec promotion complète des titres identifiés, tracker probabiliste `>= 75 %` animé↔artiste, tracker de dissociation automatique des conflits inter-artistes, tracker de cohérence purement locale (0 réseau), et rotation de sources avec exclusion temporaire 24 h sans jamais exposer le nom des sources en UI.
- `app/src/main/java/com/example/worker/AppLifecycleMonitor.kt`, `DeviceMaintenanceGuard.kt`, `MaintenanceCoordinator.kt`, `SleepScanWorker.kt` & `MaintenanceTriggerReceiver.kt` : Maintenance autonome en 6 phases avec reprise sur checkpoint (`maintenance_checkpoints`), déclenchement via `AlarmManager.setAndAllowWhileIdle` dès l'entrée dans la fenêtre horaire, relance automatique au démarrage (`BOOT_COMPLETED` / `QUICKBOOT_POWERON`), mise à jour et branchement secteur (`ACTION_POWER_CONNECTED`), enchaînement de lots par `OneTimeWorkRequest`, et préemption immédiate à l'ouverture de l'app.
- `app/src/main/java/com/example/data/library/LocalLibraryScanner.kt` & `AudioFileStorageManager.kt` : Scan incrémental silencieux (MediaStore + SAF) par lots avec filtrage sur `excluded_tracks`, déplacement détecté par hash, suppression logique vs définitive.
- `app/src/main/java/com/example/data/metadata/AudioMetadataEngine.kt` : Extraction ID3 (`mp3agic` + `TXXX` + `MediaMetadataRetriever` incluant `composer`, `albumArtist`, `grouping`, `trackNumberTag`, `discNumberTag`, provenance), détection `.lrc`, écriture atomique sécurisée MP3.
- `app/src/main/java/com/example/data/lyrics/FrenchTransliterator.kt`, `LrcParser.kt` & `LrcExporter.kt` : Translittération phonétique, parseur LRC mot-à-mot / ligne + interpolation karaoké fluide, refus strict des paroles sans timecode, export `.lrc` / `.srt` / `.vtt`.
- `app/src/main/java/com/example/data/duplicates/DuplicateAnalyzer.kt` : Détection exacte/acoustique/proximité de titres + doublons probables d'artistes et d'œuvres (résultats mis en cache durant la maintenance nocturne).
- `app/src/main/java/com/example/data/backup/KotoNoteBackupExporter.kt` & `KotoNoteBackupImporter.kt` : Export/Restauration `.zip` v8 complet incluant les champs V3 et `manualOverrideFields`.
- `app/src/main/java/com/example/player/PlaybackService.kt` & `PlayerController.kt` : Service Media3 + contrôleur UI réactif (vitesse, minuteur de sommeil, suivi écoutes) + déclenchement écran verrouillé.
- `app/src/main/java/com/example/ui/viewmodel/KotoNoteViewModel.kt` : Coordination UI réactive délestée des traitements automatiques lourds (aucun scan/sync bloquant au démarrage ou à l'ouverture des fiches).

### Tests
- `app/src/test/java/com/example/KotoNoteCoreTests.kt` : Tests unitaires JVM (translittération française, parseur LRC, similarité de noms, détection de doublons, complétude).
- `app/src/test/java/com/example/ExampleRobolectricTest.kt` : Tests Robolectric (démarrage `MainActivity`, navigation complète onglets + tiroir, dialogue doublons probables, migrations Room v1→v8 idempotentes).
- `app/src/test/java/com/example/ProbableDuplicatesUiTest.kt` : Test UI Robolectric sur `ProbableArtistDuplicatesDialog`.
- `app/src/test/java/com/example/TrackEditingAndPlayerUiTest.kt` : Tests UI Robolectric pour l'édition depuis `PlayerScreen`, `QueueScreen` et `DuplicatesScreen`.
- `app/src/test/java/com/example/BackupImportAndFeaturesUiTest.kt` : Tests Robolectric Export/Import `.zip`, Favoris et Minuteur/Vitesse.
- `app/src/test/java/com/example/SmartStatsAniListLrcWidgetTest.kt` : Tests AniList GraphQL, `LrcExporter`, statistiques, Widget Glance et UI.
- `app/src/test/java/com/example/CatalogAndSyncedLyricsTest.kt` : Tests karaoké mot-à-mot, catalogues artistes/animes/films/séries et rejet des paroles brutes.
- `app/src/test/java/com/example/MaintenanceAndPreemptionTest.kt` : Tests Robolectric des préconditions de maintenance nocturne (`DeviceMaintenanceGuard`), préemption immédiate au premier plan, sauvegarde/reprise de checkpoint (`MaintenanceCoordinator`) et non-blocage des actions manuelles prioritaires.
- `app/src/test/java/com/example/KotoNoteV3RecognitionCorpusTest.kt` : Suite de tests V3 sur la normalisation, les conventions OP/ED/OST/Insert/Film/Série/Collaborations/Versions, les gardes anti-faux-positifs, la classification bidirectionnelle et les verrous manuels.
- `app/src/test/java/com/example/PerformanceOptimizationTest.kt` : Tests Robolectric & unitaires vérifiant l'intervalle de persistance 30 s, l'isolation de `PlaybackProgressState` et `uiSettingsFlow`, la recherche binaire `LrcParser` et le cache LRU de `SyncedLyricsCodec`.
- `app/src/test/java/com/example/CatalogMatchingAndExclusionTest.kt` : Tests Robolectric vérifiant le seuillage adaptatif multi-critères (titres d'un mot vs multi-mots), le non-écrasement des morceaux déjà associés à un autre artiste (avec maintien des collaborations) et le tracker/blocage silencieux offscreen animé↔artiste.
- `app/src/test/java/com/example/TrackersSourceRotationAndBackgroundTest.kt` : Tests Robolectric & Compose vérifiant le scoring probabiliste animé→artiste (`>= 75 %`), les trackers 2 et 3 + journal interne silencieux, la rotation des sources avec réautorisation automatique à 24 h, le déclenchement `1/5` au lancement, la promotion complète vers Artistes, le retrait des paroles sans fuite de nom de source en UI et l'ordonnancement autonome (`AlarmManager` + `MaintenanceTriggerReceiver`).
- `app/src/test/java/com/example/PlaybackControlsAndSyncTest.kt` : Tests Robolectric & Compose vérifiant les boutons `- 10 secondes` / `+ 10 secondes`, Aléatoire et Répétition sur `PlayerScreen`, `LockScreenPlayerActivity`, `MiniPlayerBar`, `PlaybackService` (actions notification) et `WidgetSyncManager`.

---

## 3. Schéma Base de Données Room (Version 9)
Tables :
1. `tracks` — Pistes locales (`contentUri` unique), métadonnées, provenance (`metadataSource`, `filenameSource`), champs V3 (`versionTag`, `featuredArtists`, `composer`, `albumArtist`, `grouping`, `trackNumberTag`, `discNumberTag`, `manualOverrideFields`), rotation de sources (`rejectedSourcesJson`, `resolvedFieldSourcesJson`), état d'identification 4/4, mode (`ANIME`, `OST`, `CLASSIC_MUSIC`), `animeThemeType` (`OPENING`/`ENDING`/`INSERT_SONG`/`OST`)/`animeThemeNumber`, paroles LRC synchronisées, image locale/distante, métriques d'écoute (`playCount`, `lastPlayedAt`, `totalListeningMs`).
2. `folder_rules` — Règles d'inclusion/exclusion dossiers (système, chemins, arbres SAF).
3. `personal_playlists` — Playlists personnelles avec `imageRemoteUrl` et `imageLocalPath`.
4. `playlist_track_cross_ref` — Liaison ordonnée N-N (`CASCADE`).
5. `queue_items` — File d'attente de lecture temporaire.
6. `analysis_logs` — Historique des scans.
7. `anime_profiles` — Fiches Œuvres (`workCategory`: `ANIME`, `SERIES`, `FILM`), `normalizedKey` unique, image locale/distante.
8. `artist_profiles` — Fiches Artistes (`normalizedKey` unique).
9. `excluded_tracks` — Liste persistante des morceaux retirés de la bibliothèque.
10. `dismissed_duplicate_pairs` — Paires d'artistes/œuvres explicitement marquées comme non-doublons.
11. `catalog_tracks` — Titres de référence récupérés (Artistes, Animes OP/ED/Insert/OST, Films & Séries OST) et liens `matchedTrackId` / `isManualMatch`.
12. `maintenance_checkpoints` — État persistant de reprise par phase/curseur et cache JSON des doublons (`cachedProbableDuplicatesJson`).
13. `internal_conflict_audit` — Journal interne silencieux des corrections automatiques effectuées par les trois trackers (jamais exposé en UI).

Migrations :
- `MIGRATION_1_2` → `MIGRATION_7_8` : mises à niveau historiques.
- `MIGRATION_8_9` : ajout idempotent de `rejectedSourcesJson`, `resolvedFieldSourcesJson`, `cachedProbableDuplicatesJson` et création de la table `internal_conflict_audit`.
- `.fallbackToDestructiveMigration(dropAllTables = true)` activé en dernier recours.

---

## 4. Journal des modifications (Changelog)

### Historique consolidé (avant création de ce README)
- **Paroles & Translittération :** Translittération phonétique en alphabet latin français (arabe, japonais, coréen, cyrillique), parseur LRC prenant en charge `[offset:]` et lignes multi-horodatées, suppression des messages techniques verbeux (« agent… ») et affichage du nom d'œuvre au lieu du dossier parent.
- **Refonte visuelle One UI (Samsung Music) :** Interface sombre OLED centrée sur une page unique **Bibliothèque** servant d'accueil, avec barre supérieure défilante (`Morceaux`, `Playlists`, `Dossiers`), menu hamburger pour les outils secondaires (`Identifier`, `File d'attente`, `Doublons`, `Sources et dossiers`, `Paramètres`), suppression de l'ancienne page d'accueil et des onglets `Animé`/`OST` en haut.
- **Playlists Animes, Séries, Films, Artistes & Personnelles :**
  - Suppression du concept de description partout (jauges profil passées à 2/2 : Nom + Image).
  - Grilles 2×2 avec grandes pochettes arrondies pour Animes, Séries, Films et Personnelles ; import d'image locale via Photo Picker (`PickVisualMedia`) sur toutes les fiches et sur chaque morceau.
  - Fusion Animé + OST ; ajout des onglets Séries et Films (OST uniquement). Modification du numéro d'OP/ED après enregistrement.
  - Renommage en place sans recréer de fiche, sélection multiple pour suppression en conservant les morceaux en bibliothèque, détection intelligente de doublons/proximité de noms (`NameSimilarity`), recherche contextuelle exploitant l'assignation Animé+OP/ED/OST.
  - Tri (`A → Z`, `Z → A`, `Plus récents`), filtres d'identification (`Tous`, `Complet`, `Partiel`, `Inconnu`) partout, lecture directe par catégorie (« Tout lire »).
  - Exclusion stricte entre Œuvres et Artistes (une œuvre enregistrée n'apparaît jamais en artiste).
  - Réinitialisation automatique des métadonnées d'un morceau si son titre est modifié, relance unitaire par champ ou globale, création/sélection d'artiste depuis l'éditeur d'identification.
  - Tracker de doublons d'artistes avec bouton « Doublons probables », fusion ou exclusion mémorisée (`dismissed_duplicate_pairs`).
  - Table `excluded_tracks` mémorisant les morceaux retirés et scan de dossiers silencieux en arrière-plan.
  - Lecteur sur écran verrouillé (`LockScreenPlayerActivity`) inspiré de Samsung Music + export complet `.zip`.

### 2026-12-07 — Correctif de stabilité & crash au démarrage + création `README.md`
- **Correction crash WorkManager / Démarrage (`KotoNoteApp.kt`, `SleepScanWorker.kt`) :** Encapsulation complète dans `runCatching` des appels d'initialisation (`ensureDefaultFolderRules`, `sleepDataStore.getCurrent`, `WorkManager.getInstance`, `enqueueUniquePeriodicWork`, `cancelUniqueWork`) afin qu'aucune exception asynchrone sur `Dispatchers.IO` ne fasse planter l'application au lancement.
- **Correction binding Media3 (`PlayerController.kt`, `PlaybackService.kt`) :** Protection de `MediaController.Builder(...).buildAsync()` dans `runCatching` et passage de l'enregistrement `ACTION_SCREEN_OFF` à `ContextCompat.RECEIVER_NOT_EXPORTED`.
- **Sécurisation des migrations Room (`KotoNoteDatabase.kt`) :** Ajout de `addColumnIfMissing` via `PRAGMA table_info` sur `MIGRATION_1_2`, `MIGRATION_3_4` et `MIGRATION_4_5`, encadrement `runCatching` sur le transfert `excluded_tracks` et activation de `fallbackToDestructiveMigration(dropAllTables = true)`.
- **Performance & Stabilité sur grandes bibliothèques (`KotoNoteDao.kt`, `LocalLibraryScanner.kt`, `KotoNoteRepository.kt`, `KotoNoteViewModel.kt`, `PlaylistsScreen.kt`) :**
  - Batching des insertions/mises à jour dans `LocalLibraryScanner.scanIncremental()` (`insertTracks` / `updateTracks` par lots de 200) et protection `runCatching` sur `contentResolver.query` pour éviter 700+ invalidations Room simultanées au démarrage.
  - Utilisation de `dao.syncProfilesBatch` dans `syncMissingProfilesFromTracks()` et ajout de `.flowOn(Dispatchers.Default)` sur les flux `dynamicWorkPlaylistsFlow`, `dynamicArtistPlaylistsFlow`, `dynamicOstPlaylistsFlow`, `probableArtistDuplicates` et `filteredTracks`.
  - Encadrement par `androidx.compose.runtime.key(pl.id)` lors de la collecte des playlists personnelles dans `PlaylistsScreen.kt` et déduplication explicite des clés avant `LazyVerticalGrid` / `LazyColumn` pour éviter toute `IllegalArgumentException` de clé dupliquée.
- **Tests & Documentation (`ExampleRobolectricTest.kt`, `README.md`) :** Mise à jour des tests Robolectric (démarrage `MainActivity`, navigation complète onglets + menu hamburger, migrations idempotentes v1→v5) et création de ce fichier `README.md`.

### 2026-12-09 — Correctif du crash lors de l'analyse et l'affichage des doublons probables
- **Clés uniques dans `DuplicateAnalyzer` (`DuplicateAnalyzer.kt`) :** Correction de `canonicalPairKey()` pour utiliser les noms bruts normalisés par casse/espaces plutôt que `NameSimilarity.normalize()` (qui faisait collisionner des paires distinctes comme `"A.B"`, `"A-B"` et `"AB"` sur une même clé `ARTIST:ab||ab`, provoquant un crash Compose `IllegalArgumentException` dans `LazyColumn`). Déduplication explicite des groupes (`distinctBy { it.id }`) et des paires probables (`distinctBy { it.pairKey }`).
- **Robustesse & Performance de l'analyse (`DuplicateAnalyzer.kt`, `NameSimilarity.kt`) :**
  - Pré-compilation des 6 expressions régulières dans `NameSimilarity` et plafonnement de `damerauLevenshtein` à 80 caractères pour éviter les allocations massives sur de grandes bibliothèques.
  - Pré-calcul des artistes préparés en `O(N)`, pré-filtrage par écart de longueur de titre avant comparaison floue, formatage `Locale.US`, et encadrement par `runCatching` de `hashResolver(track.contentUri)` et des comparaisons par paire afin qu'aucune URI illisible ne bloque l'analyse.
- **Sécurisation ViewModel & UI (`KotoNoteViewModel.kt`, `DuplicatesScreen.kt`, `PlaylistDialogs.kt`) :**
  - Ajout de `.catch { emit(emptyList()) }` sur `probableArtistDuplicates`, et encadrement `try / runCatching / finally` dans `analyzeDuplicates()`, `dismissProbableArtistDuplicate()` et `mergeProbableArtistDuplicate()` avec affichage d'un message d'état sans jamais laisser l'indicateur de chargement bloqué.
  - Remplacement de `AlertDialog` contenant un `LazyColumn` par un `Dialog` + `Surface` bornée (`heightIn(max = 540.dp)`) et `LazyColumn(Modifier.weight(1f, fill = false))` avec `itemsIndexed` dans `ProbableArtistDuplicatesDialog` pour éviter les erreurs de mesure de hauteur intrinsèque et de clés dupliquées.
  - Sécurisation `firstOrNull()?.id ?: 0L` et déduplication `remember` dans `DuplicatesScreen.kt`.
- **Tests de non-régression (`KotoNoteCoreTests.kt`, `ExampleRobolectricTest.kt`, `ProbableDuplicatesUiTest.kt`) :** Ajout de tests unitaires pour les collisions de normalisation et les exceptions `hashResolver`, ainsi que des tests Robolectric vérifiant le parcours `Doublons` et le rendu de `ProbableArtistDuplicatesDialog` sur des paires en collision.

### 2026-12-09 (2) — Suppression de l'onglet vidéo du lecteur & modification des infos sur toutes les pages
- **Suppression de l'onglet Vidéo (`PlayerScreen.kt`, `KotoNoteNavigation.kt`) :** Retrait du 3e onglet « Vidéo », de son lecteur `PlayerView` / `ExoPlayer` embarqué et du callback `onPauseAudioForVideo`. Le lecteur plein écran se concentre désormais sur deux onglets (**Lecture** et **Paroles**).
- **Édition d'un morceau depuis chaque écran (`KotoNoteNavigation.kt`, `LibraryScreen.kt`, `PlaylistsScreen.kt`, `PlayerScreen.kt`, `QueueScreen.kt`, `DuplicatesScreen.kt`) :**
  - Ajout d'un bouton `Modifier les infos` (`player_edit_track_btn`) dans l'en-tête du lecteur plein écran.
  - Ajout de `Modifier les infos` dans les menus `⋮` des pistes sur toutes les fiches **Playlists** (`Animes`, `Séries`, `Films`, `Artistes` et `Personnelles` avec menu unifié Monter/Descendre/Retirer).
  - Ajout d'un menu unifié `⋮` avec `Modifier les infos` dans **File d'attente** (`QueueScreen.kt`) et d'un bouton d'édition dédié par candidat dans **Doublons** (`DuplicatesScreen.kt`).
- **Ciblage robuste dans `IdentificationScreen.kt` :** Utilisation d'un `handledFocusedId` et d'un `LazyListState` pour ouvrir l'éditeur du morceau ciblé une seule fois (sans réouverture involontaire lors des mises à jour Room), réinitialiser le filtre si nécessaire et faire défiler la liste jusqu'au morceau, tout en conservant le retour exact vers la vue d'origine.
- **Tests (`TrackEditingAndPlayerUiTest.kt`) :** Ajout de tests UI Robolectric couvrant la suppression de l'onglet vidéo et les actions d'édition dans `PlayerScreen`, `QueueScreen` et `DuplicatesScreen`.

### 2026-12-09 (3) — Restauration ZIP, Favoris unifiés, Minuteur & Vitesse, Doublons Œuvres & Nettoyage Vidéo
- **Import / Restauration `.zip` (`KotoNoteBackupImporter.kt`, `KotoNoteApp.kt`, `KotoNoteRepository.kt`, `KotoNoteViewModel.kt`, `MainActivity.kt`, `KotoNoteNavigation.kt`) :** Ajout du module de restauration `.zip` dans le tiroir (`Importer / Restaurer (.zip)`) avec confirmation préalable : extraction sécurisée des pochettes (`artwork_cache` / `profile_art`), restauration des préférences (`settings.json`), paroles (`.lrc`/`.txt`), fiches œuvres/artistes, playlists personnelles, règles dossiers, exclusions et doublons ignorés, puis réconciliation des pistes locales et scan silencieux de réassociation.
- **Favoris unifiés (`PlayerScreen.kt`, `KotoNoteComponents.kt`, `LibraryScreen.kt`, `KotoNoteNavigation.kt`) :** Intégration de `favoriteTrackIds` / `toggleFavoriteTrack` directement dans le lecteur (`player_favorite_btn`) ainsi que dans les listes **Morceaux** et **Dossiers** (badge cœur et action `Ajouter aux favoris` / `Retirer des favoris` dans le menu `⋮`).
- **Minuteur de sommeil & Vitesse de lecture (`PlayerController.kt`, `PlayerScreen.kt`, `KotoNoteNavigation.kt`) :** Ajout d'un minuteur de sommeil avec décompte en temps réel (15, 30, 45, 60 min ou fin du morceau en cours, avec fondu doux du volume sur les 3 dernières secondes avant mise en pause) et d'un sélecteur de vitesse de lecture (`0.75×`, `1.0×`, `1.15×`, `1.25×`, `1.5×`).
- **Doublons probables pour Animes, Séries & Films (`DuplicateAnalyzer.kt`, `KotoNoteRepository.kt`, `KotoNoteViewModel.kt`, `PlaylistsScreen.kt`, `PlaylistDialogs.kt`, `DuplicatesScreen.kt`) :** Extension de la détection et de la fusion/exclusion mémorisée aux fiches **Animes**, **Séries** et **Films** (isolées par catégorie) avec accès dédié depuis chaque onglet et vue unifiée dans l'écran **Doublons**.
- **Nettoyage des requêtes vidéo résiduelles (`ExternalApis.kt`, `RecognitionEngine.kt`) :** Retrait des requêtes réseau vidéo résiduelles (`AnimeThemes entries/videos` et `iTunes musicVideo`) lors de l'identification des morceaux afin d'accélérer l'enrichissement et limiter la consommation réseau.
- **Tests (`KotoNoteCoreTests.kt`, `BackupImportAndFeaturesUiTest.kt`) :** Ajout de tests unitaires pour `findProbableWorkDuplicates` et de tests Robolectric pour la boucle Export/Import `.zip`, les Favoris et le Minuteur/Vitesse du lecteur.

### 2026-12-09 (4) — Widget Glance, Enrichissement AniList GraphQL, Export LRC, Playlists intelligentes & Statistiques
- **Widget lecteur Jetpack Glance (`KotoNotePlayerWidget.kt`, `KotoNoteWidgetReceiver.kt`, `WidgetSyncManager.kt`, `kotonote_widget_info.xml`, `AndroidManifest.xml`, `proguard-rules.pro`) :** Ajout d'un widget d'accueil responsive (`4×1` compact et `4×2` étendu) en style OLED sombre avec synchro DataStore (`widget_player_state`), décodage bitmap borné `RGB_565` (≤ 192 px), contrôles `ActionCallback` sans argument (Précédent, Lecture/Pause, Suivant, Favoris) et ouverture directe du lecteur dans `MainActivity`.
- **Enrichissement AniList GraphQL & Export `.lrc` (`ExternalApis.kt`, `ProfileEnrichmentEngine.kt`, `RecognitionEngine.kt`, `LrcExporter.kt`, `PlayerScreen.kt`, `IdentificationScreen.kt`, `MainActivity.kt`) :**
  - Intégration de l'API GraphQL AniList (`https://graphql.anilist.co/`) pour les fiches Animés / Films d'animation et le fallback pochette/OP-ED.
  - Export de paroles au format `.lrc` (en fichier sidecar sur dossiers SAF autorisés ou via sélecteur `CreateDocument`) directement depuis l'onglet Paroles du lecteur et l'éditeur d'identification.
- **Playlists intelligentes & Statistiques d'écoute (`Entities.kt`, `KotoNoteDao.kt`, `KotoNoteDatabase.kt`, `KotoNoteBackupExporter.kt`, `KotoNoteBackupImporter.kt`, `PlayerController.kt`, `PlaylistsScreen.kt`, `StatisticsScreen.kt`, `SettingsScreen.kt`) :**
  - Passage de Room à la version `6` (`MIGRATION_5_6` idempotente ajoutant `playCount`, `lastPlayedAt`, `totalListeningMs`) et prise en charge complète dans les sauvegardes `.zip` (avec rétrocompatibilité v5).
  - Comptabilisation automatique des écoutes effectives (seuil 30 s ou 50 %) et du temps cumulé dans `PlayerController`.
  - 5 playlists intelligentes (*Les plus écoutés*, *Écoutés récemment*, *Ajouts récents*, *Jamais écoutés*, *À compléter*) dans l'onglet **Personnelles**, nouvel écran **Statistiques** (Top Titres, Top Œuvres, Top Artistes) accessible depuis **Playlists**, le tiroir et **Paramètres**, ainsi que les boutons d'actualisation du widget et de réinitialisation des stats dans **Paramètres**.
- **Tests (`ExampleRobolectricTest.kt`, `SmartStatsAniListLrcWidgetTest.kt`) :** Ajout de tests couvrant `MIGRATION_5_6`, la navigation vers `Statistiques`, AniList GraphQL, `LrcExporter`, les statistiques Room v6 + `.zip`, le décodeur bitmap du widget et l'UI des nouvelles fonctionnalités.

### 2026-12-12 — Maintenance nocturne avec préemption premier plan & Moteur de reconnaissance KotoNote V3
- **Gestion intelligente des tâches en arrière-plan (`AppLifecycleMonitor.kt`, `DeviceMaintenanceGuard.kt`, `MaintenanceCoordinator.kt`, `SleepScanWorker.kt`, `KotoNoteViewModel.kt`, `SettingsScreen.kt`) :**
  - Déplacement de tous les traitements lourds automatiques (scan incrémental, empreintes SHA-256 & doublons en cache, identification/paroles en masse, synchronisation des catalogues et rapprochement, enrichissement des visuels, cohérence/élagage de cache et écriture batch ID3) vers une maintenance nocturne en 6 phases exécutée uniquement hors premier plan, en charge, dans la plage horaire, au-dessus du seuil de batterie, sous seuil thermique (`< 42 °C` / `< THERMAL_STATUS_SEVERE`) et Wi-Fi optionnel.
  - Suspension immédiate via `ActivityLifecycleCallbacks` + annulation du `Job` enfant dédié (`suspendImmediatelyForForeground`) avec sauvegarde persistante de la progression dans `maintenance_checkpoints` (`Room v8`, `MIGRATION_7_8`) et reprise exacte au cycle nocturne suivant.
  - Priorité absolue à l'interface : suppression des boucles lourdes au lancement (`scanLibraryIfEmptyOnly`), des analyses automatiques à l'ouverture d'écrans (`DuplicatesScreen`, ouverture de fiches) et du churn pendant la lecture, tout en gardant 100 % disponibles la lecture, la recherche locale, le karaoké, les éditions/associations manuelles et les recherches explicitement demandées.
- **Moteur de reconnaissance & rapprochement KotoNote V3 (`V3NormalizationEngine.kt`, `V3TrackParsingEngine.kt`, `AudioMetadataEngine.kt`, `RecognitionEngine.kt`, `CatalogMatchingEngine.kt`, `PlaylistsScreen.kt`, `PlaylistDialogs.kt`, `IdentificationScreen.kt`, `KotoNoteBackupExporter.kt`, `KotoNoteBackupImporter.kt`) :**
  - Normalisation V3 avancée (décodage `%XX` sûr, NFKC, accents, préservation CJK/japonais/coréen, nettoyage technique/promo sur chaîne d'analyse seule sans altérer `originalFilename`, table d'alias animés/œuvres).
  - Règles modulaires spécialisées (`OP`, `ED`, `INSERT_SONG`, `OST` Animé vs Film vs Série, collaborations `feat./x/&/,/vs/avec/cv.`, versions `Remix`/`Acoustic`/`Sped Up`/`Slowed`/`Live`/`TV Size`/`Full`) avec gardes anti-faux-positifs (`Hop`/`Drop`/`KPop` ≠ OP, `Red`/`Sped Up`/`Slowed` ≠ ED, `trackNumberTag` jamais copié comme numéro OP/ED, aucun champ inventé).
  - Extraction complète des tags audio (incluant frames ID3v2 `TXXX`, `composer`, `albumArtist`, `grouping`, `trackNumberTag`, `discNumberTag`, provenance), ajout de la 4e catégorie Animé `Insert Song`, verrous manuels persistants (`ManualLockField`) respectés par la reconnaissance automatique, rapprochement bidirectionnel fichiers ↔ catalogues et sauvegarde `.zip` v8.
- **Tests (`ExampleRobolectricTest.kt`, `MaintenanceAndPreemptionTest.kt`, `KotoNoteV3RecognitionCorpusTest.kt`) :** Validation complète de `MIGRATION_7_8`, de la préemption immédiate avec checkpoint/reprise, du non-blocage des actions manuelles et du corpus de reconnaissance V3.

### 2026-12-12 (2) — Refonte complète des performances (UI, Lecteur, Karaoké, Base de données & Images)
- **Isolation du ticker audio & écritures espacées à 30 s (`PlayerController.kt`, `AppPreferencesDataStore.kt`, `KotoNoteApp.kt`) :**
  - Séparation de `PlaybackProgressState` (ticks 33 ms) hors de `PlaybackUiState` pour éviter toute recomposition globale pendant la lecture ; passage de `LrcParser.findActiveLineIndex` à une recherche binaire $O(\log N)$.
  - Espacement des sauvegardes de position et du temps d'écoute à **30 s** avec flush immédiat à la pause, à l'arrêt, au seek, au changement de piste et au passage en arrière-plan ; ajout de `uiSettingsFlow` dans DataStore (ignorant les écritures de position) et déduplication/debounce `400 ms` des positions de scroll.
- **Calculs hors thread UI & cache (`SyncedLyricsCodec.kt`, `KotoNoteDao.kt`, `KotoNoteRepository.kt`, `KotoNoteViewModel.kt`) :**
  - Fast-path à allocation minimale + cache LRU synchronisé dans `SyncedLyricsCodec.hasValidSyncedTimecodes()` et pré-compilation des regex.
  - Requête SQL `GROUP BY` `observePersonalPlaylistTrackCounts()` pour compter les morceaux de playlists personnelles sans N abonnements Room, et tri/regroupement/compteurs déportés sur `Dispatchers.Default` dans `KotoNoteViewModel`.
- **Découpage des flux par écran & virtualisation (`KotoNoteNavigation.kt`, `LibraryScreen.kt`, `PlaylistsScreen.kt`) :**
  - Collecte de chaque flux uniquement dans la route ou le dialogue actif ; isolation de `MiniPlayerSection` autour de `playbackProgressState` ; ajout de `contentType` sur les listes/grilles et observation paresseuse des morceaux de playlists personnelles.
- **Lecteur, karaoké & pipeline Coil (`PlayerScreen.kt`, `LyricsKaraokeComponents.kt`, `KotoNoteComponents.kt`, `PlaylistDialogs.kt`, `LockScreenPlayerActivity.kt`, `StatisticsScreen.kt`, `KotoNoteApp.kt`) :**
  - Isolation de `PlayerSeekSection` et `PlayerKaraokeLyricsPane` pour ne recomposer que la barre de progression et la ligne active ; pré-calcul des styles/regex karaoké ; `ImageLoaderFactory` Coil dédié (cache RAM 20 %, cache disque 48 Mo, `RGB_565`) avec requêtes dimensionnées aux composants et suppression des appels synchrones `File.exists()` sur le thread UI.
- **Tests (`PerformanceOptimizationTest.kt`) :** Vérification des intervalles 30 s, de l'isolation de `uiSettingsFlow`, de la recherche binaire LRC et du cache LRU `SyncedLyricsCodec`.

### 2026-12-12 (3) — Matching adaptatif multi-critères, protection des artistes existants & tracker silencieux animé/artiste
- **Matching adaptatif multi-critères (`CatalogMatchingEngine.kt`, `RecognitionEngine.kt`) :**
  - Calcul d'un seuil d'association adaptatif selon la spécificité du titre (`95 %` pour 1 mot court ≤ 4 car., `90 %` pour 1 mot standard, `84–87 %` pour 2 mots, `76 %` pour 3+ mots).
  - Suppression du faux-positif par simple sous-chaîne : pour les titres d'un seul mot, exigence d'une corroboration multi-signaux (`artist`, `featuredArtists`, `albumArtist`, `composer`, `grouping`, nom/dossier à frontières de mots, ou durée) et blocage des promotions par bonus lorsque la similarité de titre indique un autre morceau multi-mots (ex. *Forever* vs *Forever Young*).
  - Durcissement de `artistMatches` par découpage des crédits de collaboration (`feat.`, `&`, `x`, `,`, etc.) afin d'éviter qu'un nom court corresponde à un autre artiste.
- **Protection stricte des morceaux déjà associés à un autre artiste (`CatalogMatchingEngine.kt`) :**
  - Si un morceau possède déjà un autre artiste principal (`artist` / `albumArtist`) ou est déjà confirmé/lié dans le catalogue d'un autre artiste, il n'est ni modifié ni proposé, tout en préservant l'association légitime sur les collaborations créditant explicitement les deux artistes.
- **Tracker et blocage silencieux offscreen Animé → Artiste (`AnimeArtistExclusionTracker.kt`, `KotoNoteRepository.kt`, `RecognitionEngine.kt`, `KotoNoteApp.kt`, `KotoNoteViewModel.kt`, `MaintenanceCoordinator.kt`, `KotoNoteBackupImporter.kt`) :**
  - Construction d'un corpus dynamique de toutes les œuvres/animés présents dans l'application (`anime_profiles`, `animeTitle`/`ostWorkTitle` des pistes, variantes d'alias V3, suffixes *OST*/*Soundtrack* et variantes orthographiques proches) pour supprimer automatiquement en arrière-plan tout profil `artist_profiles`, catalogue `ARTIST` ou champ `track.artist` correspondant à un animé.
  - Blocage silencieux en amont lors de la reconnaissance (`RecognitionEngine`), de la synchronisation de profils/catalogues, des ajouts ou éditions manuels, des maintenances nocturnes et des imports `.zip`, sans aucune notification ni alerte utilisateur.
- **Tests (`CatalogMatchingAndExclusionTest.kt`) :** Validation Robolectric du seuillage adaptatif (titres d'un mot et corroboration métadonnées), de la protection des morceaux d'autres artistes et du nettoyage/blocage silencieux animé-artiste.

### 2026-12-16 — Trackers probabilistes & conflits, rotation de sources 24 h, calme premier plan & arrière-plan autonome
- **Trois trackers locaux silencieux & rapport interne caché (`AnimeArtistExclusionTracker.kt`, `LocalConflictTrackers.kt`, `KotoNoteDao.kt`, `KotoNoteDatabase.kt`, `SleepScheduleDataStore.kt`) :**
  - Tracker 1 probabiliste animé → artiste avec score de certitude `0–100 %` et seuil d'exclusion automatique `>= 75 %` (variantes orthographiques, saisons/arcs, alias V3, indices des pistes associées).
  - Tracker 2 dissociant automatiquement tout conflit inter-artistes (tags, verrou manuel, catalogue plus fort ou motif local `Artiste - Titre`) tout en préservant les collaborations légitimes (`feat.`, etc.).
  - Tracker 3 de cohérence purement locale (0 réseau) corrigeant inversions `Artiste <-> Titre`, bruits promo résiduels, titres génériques / `.mp3` et bascule `ANIME` quand une œuvre ou OP/ED est présent.
  - Exécution purement locale déclenchée automatiquement ~`1` ouverture sur `5` au lancement, avec journalisation silencieuse dans la table `internal_conflict_audit` (`Room v9`, `MIGRATION_8_9`).
- **Promotion complète vers Artistes (`CatalogMatchingEngine.kt`, `KotoNoteRepository.kt`) :** Les titres identifiés et associés au catalogue d'un artiste héritent du titre nettoyé (même si l'ancien titre contenait `.mp3`), du nom d'artiste, de la pochette et d'un score complet pour apparaître nativement dans les fiches Artistes.
- **Retrait manuel des paroles & rotation de sources 24 h sans exposition (`IdentificationScreen.kt`, `SourceRotationCodec.kt`, `LyricsAggregator.kt`, `RecognitionEngine.kt`, `KotoNoteBackupExporter.kt`, `KotoNoteBackupImporter.kt`) :** Ajout du bouton `Retirer les paroles` dans l'éditeur de piste ; toute source rejetée (paroles ou pochette) est mémorisée par champ et exclue des relances pendant **24 h** avant d'être automatiquement réautorisée, sans jamais afficher le nom des fournisseurs à l'utilisateur.
- **Calme strict au premier plan & arrière-plan autonome (`KotoNoteViewModel.kt`, `MaintenanceCoordinator.kt`, `SleepScanWorker.kt`, `MaintenanceTriggerReceiver.kt`, `AndroidManifest.xml`) :** Suppression des calculs réactifs de doublons probables au premier plan (lecture depuis le cache `maintenance_checkpoints`), ajout de `.drop(1)` sur l'observation des œuvres et planification autonome via `AlarmManager.setAndAllowWhileIdle` + `MaintenanceTriggerReceiver` (`BOOT_COMPLETED`, `QUICKBOOT_POWERON`, `MY_PACKAGE_REPLACED`, `ACTION_POWER_CONNECTED`) + enchaînement de lots par `OneTimeWorkRequest`.
- **Tests (`ExampleRobolectricTest.kt`, `TrackersSourceRotationAndBackgroundTest.kt`) :** Couverture complète de `MIGRATION_8_9`, du scoring `>= 75 %`, des trackers 2 & 3, de la rotation 24 h, du compteur `1/5`, de la promotion complète, de l'UI sans fuite de source et de la relance autonome en arrière-plan.

### 2026-12-16 (2) — Boutons Aléatoire, Répétition et « 10 secondes » partout + synchronisation renforcée Widget ↔ App
- **Notification multimédia Media3 (`PlaybackService.kt`, `ic_notif_*.xml`, `ic_widget_replay_10.xml`, `ic_widget_forward_10.xml`) :** Ajout des commandes personnalisées `ACTION_TOGGLE_SHUFFLE`, `ACTION_CYCLE_REPEAT` (Lecture continue / Répéter tout / Répéter une chanson), `ACTION_SEEK_BACK_10S` et `ACTION_SEEK_FORWARD_10S` dans `MediaSession.Callback` & `customLayout`, avec incréments 10 s sur `ExoPlayer`, rafraîchissement dynamique des icônes et synchronisation directe vers le widget même hors premier plan.
- **Page de lecture, Mini-lecteur & Écran verrouillé (`PlayerScreen.kt`, `KotoNoteComponents.kt`, `LockScreenPlayerActivity.kt`, `KotoNoteNavigation.kt`, `PlayerController.kt`) :**
  - Ajout des méthodes `seekBack10s()`, `seekForward10s()`, `ensureConnected()` et `syncModesIfUninitialized()` dans `PlayerController`.
  - Ajout de boutons explicites **`- 10 secondes`** et **`+ 10 secondes`** (respectant les cibles tactiles `48.dp`) dans `PlayerScreen`, `MiniPlayerBar` et `LockScreenPlayerActivity`, ainsi que le bouton de répétition (`Lecture continue` / `Répéter tout` / `Répéter une chanson`) et la barre de progression sur l'écran verrouillé.
- **Widget d'accueil & Synchronisation bidirectionnelle (`KotoNotePlayerWidget.kt`, `WidgetSyncManager.kt`, `KotoNoteViewModel.kt`, `LockScreenPlayerActivity.kt`) :**
  - Ajout des boutons **Aléatoire**, **Répétition** (icônes dédiées continu/tout/1) et **`10 secondes`** (`-`/`+`) dans les formats compact et étendu du widget, exécutés directement en arrière-plan dès qu'une session ou piste sauvegardée existe.
  - Synchronisation automatique étendue sur tout changement d'aléatoire, répétition, saut, restauration, favoris (y compris depuis l'écran verrouillé), fin de lecture et toutes les 10 s pendant l'écoute.
- **Tests (`PlaybackControlsAndSyncTest.kt`) :** Validation Compose & Robolectric de tous les nouveaux boutons et de la synchronisation Media3/Widget.

### 2026-12-18 — Précision reconnaissance & paroles, balayage lecteur, édition rapide LRC & barre de progression widget
- **Précision multi-sources (`LyricsAggregator.kt`, `RecognitionEngine.kt`) :** Vérification effective du titre, de l'artiste et de la durée sur LiriQo, LRCLIB (`getExact` + `search`) et lyrics.ovh (pénalisation des écarts TV Size vs Full Size via `computeDurationScore`, blocage des arrêts anticipés sur mauvaise durée) et durcissement de `titleMatches` contre les faux positifs par sous-chaîne courte.
- **Gestes de balayage (`PlayerScreen.kt`) :** Balayage horizontal fluide sur la pochette (gauche = piste suivante, droite = précédente) avec retour élastique et aperçu directionnel.
- **Édition rapide d'une ligne de paroles (`LyricsKaraokeComponents.kt`, `PlayerScreen.kt`, `KotoNoteRepository.kt`, `KotoNoteViewModel.kt`, `KotoNoteNavigation.kt`) :** Appui long sur toute ligne (ou bouton d'édition sur la ligne active) ouvrant un dialogue de correction rapide du texte et du timecode (`-0.5s`, `-0.1s`, `+0.1s`, `+0.5s`) ou suppression, avec persistance LRC canonique immédiate dans Room et rafraîchissement instantané du karaoké.
- **Barre de progression widget (`KotoNotePlayerWidget.kt`, `PlayerController.kt`) :** Ajout d'une `LinearProgressIndicator` visible sur les formats compact et étendu du widget (avec horodatages début/fin en format étendu) et transmission de la position/durée en direct lors des synchronisations périodiques toutes les 10 s.
- **Tests (`LyricsPrecisionSwipeAndWidgetTest.kt`) :** Tests Robolectric & Compose couvrant le scoring de durée, `titleMatches`, le balayage sur `PlayerScreen` et l'édition rapide d'une ligne de paroles.

### 2026-12-18 (2) — Animation de vinyle en rotation fluide & pochette réactive
- **Platine vinyle dédiée (`VinylTurntableArtwork.kt`) :** Création d'un composant Jetpack Compose piloté par `withInfiniteAnimationFrameNanos` avec rotation continue à inertie (ralentissement naturel sans saut d'angle à la pause, vitesse modulée par `playbackSpeed`), sillons réalistes dessinés sur `Canvas` avec reflet lumineux fixe, halo d'ambiance respirant teinté selon la catégorie (`StudioCyan`, `VinylAmber`, `OstCoral`), bras de lecture articulé et anneau central de broche.
- **Pochette réactive & intégration lecteur (`PlayerScreen.kt`) :** Remplacement de la pochette statique de l'onglet Lecture par `VinylTurntableArtwork`, réagissant dynamiquement à l'état lecture/pause (échelle + élévation + respiration), à l'appui tactile (rebond + raccourci Lecture/Pause) et au balayage horizontal (`rotationZ` proportionnelle au glissement).
- **Tests (`VinylArtworkAnimationTest.kt`) :** Tests Compose Robolectric vérifiant l'affichage du vinyle, les états lecture/pause, l'action tactile lecture/pause et le maintien des gestes de balayage.


