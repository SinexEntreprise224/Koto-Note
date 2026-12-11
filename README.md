# KotoNote — Documentation Technique & Journal des Modifications

> **Règle de maintenance :** Avant toute modification future, lire en priorité ce fichier `README.md` pour connaître l'architecture, les emplacements de fichiers et l'historique sans relire l'ensemble du projet. À la fin de chaque intervention, consigner les changements effectués dans le **Journal des modifications** en bas de ce document.

---

## 1. Identité du projet
- **Nom de l'application :** `KotoNote` (`app/src/main/res/values/strings.xml`, `metadata.json`, `settings.gradle.kts`)
- **Namespace :** `com.example`
- **Application ID :** `com.aistudio.kotonote.vrmkqz`
- **Stack technique :** Kotlin, Jetpack Compose (Material Design 3), Navigation Compose (`@Serializable`), Room (`version = 6`), DataStore Preferences, Jetpack Glance AppWidget (`1.1.1`), WorkManager, Media3 (`ExoPlayer` + `MediaSessionService`), Retrofit + OkHttp + Moshi, Coil, `mp3agic`.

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
- `app/src/main/java/com/example/ui/screens/PlayerScreen.kt` : Lecteur complet à 2 onglets (**Lecture**, **Paroles**) sans onglet vidéo : pochette, contrôles, bouton **Favoris**, **Minuteur de sommeil** (15/30/45/60 min, fin du morceau, fondu doux), **Vitesse de lecture** (`0.75×` à `1.5×`), barre de progression, bouton d'édition des infos (`Modifier`), file d'attente, paroles LRC synchronisées avec translittération française et bouton `Exporter .lrc`.
- `app/src/main/java/com/example/ui/screens/LockScreenPlayerActivity.kt` : Lecteur sur écran verrouillé activé lors de l'extinction de l'écran en cours de lecture (`ACTION_SCREEN_OFF` dans `PlaybackService`), style Samsung Music (capsule `KotoNote`, grande pochette carrée arrondie, titre/artiste, Précédent/Lecture-Pause/Suivant, Aléatoire/File/Favoris/Paroles).
- `app/src/main/java/com/example/ui/screens/StatisticsScreen.kt` : Tableau de bord d'écoute (total écoutes, temps cumulé, titres joués) avec classements **Top Titres**, **Top Œuvres**, **Top Artistes** et réinitialisation sécurisée.
- `app/src/main/java/com/example/ui/screens/DuplicatesScreen.kt` : Doublons audio (hash exact / signature acoustique / proximité de titre sans confondre OP1 vs OP2 ou TV Size vs Full) + doublons probables d'artistes et d'œuvres (Animes, Séries, Films).
- `app/src/main/java/com/example/ui/screens/SourcesScreen.kt` : Règles d'inclusion/exclusion de dossiers, SAF, liste des morceaux retirés de la bibliothèque (table `excluded_tracks`) réintégrables à tout moment, journaux d'analyse.
- `app/src/main/java/com/example/ui/screens/QueueScreen.kt` : File d'attente temporaire réordonnançable.
- `app/src/main/java/com/example/ui/screens/SettingsScreen.kt` : Planificateur nocturne, écriture de tags MP3, mode par défaut, toggle lecteur écran verrouillé + aperçu, actions Widget d'accueil & Statistiques (ouvrir statistiques, actualiser widget, réinitialiser statistiques).
- `app/src/main/java/com/example/widget/` (`KotoNotePlayerWidget.kt`, `KotoNoteWidgetReceiver.kt`, `WidgetSyncManager.kt`) : Widget Jetpack Glance responsive (`4×1` compact et `4×2` étendu) style OLED sombre avec synchro DataStore, décodage bitmap borné `RGB_565` (≤ 192 px), boutons `ActionCallback` sans argument et ouverture du lecteur.
- `app/src/main/java/com/example/ui/components/KotoNoteComponents.kt` : Composants partagés (`OneUiCategoryTabs`, `OneUiContentSheet`, `TrackListRow`, `MiniPlayerBar`, `ProfileCoverArt`, `IdentificationFilterBar`, `SortMenuPill`, `AlphabetIndexBar`, etc.).
- `app/src/main/java/com/example/ui/theme/` : `Color.kt`, `Type.kt` (Outfit, Plus Jakarta Sans, JetBrains Mono), `Theme.kt`.

### Données, Métadonnées, Reconnaissance & Lecture
- `app/src/main/java/com/example/domain/model/Models.kt` : Enums (`RecognitionMode`, `WorkCategory`, `AnimeThemeType`, `SortOption`, `IdentificationFilter`), algorithme `NameSimilarity` (normalisation, Damerau-Levenshtein, similarité tokens/Jaccard/phonétique), modèles de complétude 5/5 et 2/2.
- `app/src/main/java/com/example/data/local/Entities.kt`, `KotoNoteDao.kt`, `KotoNoteDatabase.kt` : Schéma Room v6 (`playCount`, `lastPlayedAt`, `totalListeningMs` sur `tracks`) et migrations `MIGRATION_1_2` → `MIGRATION_5_6` + fallback destructif.
- `app/src/main/java/com/example/data/KotoNoteRepository.kt` : Flux réactifs, synchronisation par lots des fiches Animé/Série/Film/Artiste (avec interdiction stricte qu'une œuvre apparaisse comme artiste), gestion des playlists personnelles et intelligentes, statistiques d'écoute, export `.lrc`, exclusions et fusions de doublons.
- `app/src/main/java/com/example/data/library/LocalLibraryScanner.kt` & `AudioFileStorageManager.kt` : Scan incrémental silencieux (MediaStore + SAF) par lots avec filtrage sur `excluded_tracks` (par URI, chemin et hash partiel), déplacement détecté par hash, suppression logique vs définitive.
- `app/src/main/java/com/example/data/metadata/AudioMetadataEngine.kt` : Extraction ID3 (`mp3agic` + `MediaMetadataRetriever`), détection `.lrc`, écriture atomique sécurisée MP3 avec sauvegarde/vérification.
- `app/src/main/java/com/example/data/recognition/RecognitionEngine.kt` & `ProfileEnrichmentEngine.kt` : Identification en ligne multi-sources (AniList GraphQL, iTunes, MusicBrainz, Cover Art Archive, AnimeThemes, Jikan/MAL, TVMaze, LRCLIB) en exploitant le contexte pré-assigné (animé + OP/ED/OST) et relance ciblée par champ.
- `app/src/main/java/com/example/data/lyrics/FrenchTransliterator.kt`, `LrcParser.kt` & `LrcExporter.kt` : Translittération phonétique vers alphabet latin français + parseur LRC gérant `[offset:]` et multi-horodatages + export `.lrc` (SAF sidecar ou `CreateDocument`).
- `app/src/main/java/com/example/data/duplicates/DuplicateAnalyzer.kt` : Détection exacte/acoustique/proximité de titres (préservant les variantes distinctes comme `OP 1` vs `OP 2`, `TV Size`, `Acoustic`, `Remix`) + détection des doublons probables d'artistes et d'œuvres (`Animes`, `Séries`, `Films`).
- `app/src/main/java/com/example/data/backup/KotoNoteBackupExporter.kt` & `KotoNoteBackupImporter.kt` : Export `.zip` v6 complet (JSON base/statistiques/préférences + images locales + paroles) et restauration ZIP sécurisée (Zip-Slip check, réconciliation par URI/chemin/hash/nom+taille, réassociation automatique par scan silencieux).
- `app/src/main/java/com/example/player/PlaybackService.kt` & `PlayerController.kt` : Service Media3 + contrôleur UI réactif (vitesse de lecture, minuteur de sommeil avec fondu audio, arrêt fin de morceau, suivi 30s/50% et cumul de durée d'écoute) + déclenchement écran verrouillé.
- `app/src/main/java/com/example/worker/SleepScanWorker.kt` : Scan planifié en arrière-plan via WorkManager.
- `app/src/main/java/com/example/ui/viewmodel/KotoNoteViewModel.kt` : Coordination d'état, auto-recherche en boucle tant que incomplet et connecté.

### Tests
- `app/src/test/java/com/example/KotoNoteCoreTests.kt` : Tests unitaires JVM (translittération française, parseur LRC, similarité de noms, détection de doublons audio/artistes/œuvres, complétude 5/5 & 2/2).
- `app/src/test/java/com/example/ExampleRobolectricTest.kt` : Tests Robolectric (démarrage `MainActivity`, navigation onglets + tiroir incluant `Statistiques`, ouverture dialogue doublons probables, migrations Room v1→v6 idempotentes).
- `app/src/test/java/com/example/ProbableDuplicatesUiTest.kt` : Test UI Robolectric vérifiant le rendu de `ProbableArtistDuplicatesDialog` sans collision de clés `LazyColumn`.
- `app/src/test/java/com/example/TrackEditingAndPlayerUiTest.kt` : Tests UI Robolectric vérifiant l'absence d'onglet vidéo dans `PlayerScreen` et l'accès à l'édition d'un morceau depuis `PlayerScreen`, `QueueScreen` et `DuplicatesScreen`.
- `app/src/test/java/com/example/BackupImportAndFeaturesUiTest.kt` : Tests Robolectric couvrant la boucle complète Export/Import `.zip`, les Favoris dans `PlayerScreen` / `TrackListRow`, et le Minuteur de sommeil / Vitesse de lecture.
- `app/src/test/java/com/example/SmartStatsAniListLrcWidgetTest.kt` : Tests JVM & Robolectric couvrant AniList GraphQL (Moshi), `LrcExporter`, Room v6 + sauvegarde `.zip` des statistiques, `WidgetBitmapDecoder` / `WidgetSyncManager`, Playlists intelligentes, `StatisticsScreen`, boutons `Exporter .lrc` et `SettingsScreen`.

---

## 3. Schéma Base de Données Room (Version 6)
Tables :
1. `tracks` — Pistes locales (`contentUri` unique), métadonnées, état d'identification, mode (`ANIME`, `OST`, `CLASSIC_MUSIC`), `animeThemeType`/`animeThemeNumber`, paroles LRC/brutes, image locale/distante, métriques d'écoute (`playCount`, `lastPlayedAt`, `totalListeningMs`).
2. `folder_rules` — Règles d'inclusion/exclusion dossiers (système, chemins, arbres SAF).
3. `personal_playlists` — Playlists personnelles avec `imageRemoteUrl` et `imageLocalPath`.
4. `playlist_track_cross_ref` — Liaison ordonnée N-N (`CASCADE`).
5. `queue_items` — File d'attente de lecture temporaire.
6. `analysis_logs` — Historique des scans.
7. `anime_profiles` — Fiches Œuvres (`workCategory`: `ANIME`, `SERIES`, `FILM`), `normalizedKey` unique, image locale/distante (complétude 2/2 : Nom + Image ; champ `description` conservé vide pour compatibilité schéma).
8. `artist_profiles` — Fiches Artistes (`normalizedKey` unique, complétude 2/2 : Nom + Image).
9. `excluded_tracks` — Liste persistante des morceaux retirés de la bibliothèque (empêche toute réapparition lors des scans futurs).
10. `dismissed_duplicate_pairs` — Paires d'artistes explicitement marquées comme non-doublons.

Migrations :
- `MIGRATION_1_2` : ajout `singer`, `modeValidated`, `researchAttempts` sur `tracks` (vérification idempotente `PRAGMA table_info`).
- `MIGRATION_2_3` : création `anime_profiles` et `artist_profiles`.
- `MIGRATION_3_4` : ajout `workCategory` sur `anime_profiles` (idempotent).
- `MIGRATION_4_5` : ajout `imageRemoteUrl`/`imageLocalPath` sur `personal_playlists`, création `excluded_tracks` & `dismissed_duplicate_pairs`, migration des anciens morceaux masqués.
- `MIGRATION_5_6` : ajout idempotent de `playCount`, `lastPlayedAt` et `totalListeningMs` sur `tracks`.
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
