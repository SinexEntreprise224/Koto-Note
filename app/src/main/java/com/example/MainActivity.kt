package com.example

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.local.TrackEntity
import com.example.data.lyrics.LrcExporter
import com.example.domain.model.FolderRuleType
import com.example.ui.navigation.KotoNoteAppScaffold
import com.example.ui.theme.KotoNoteTheme
import com.example.ui.viewmodel.KotoNoteViewModel
import com.example.ui.viewmodel.PendingLyricsExport
import com.example.widget.KotoNotePlayerWidget
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {

    private val openPlayerTrigger = mutableIntStateOf(0)
    private val pendingWidgetAction = mutableStateOf<String?>(null)

    private fun requiredAudioPermission(): String =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }

    /** Splash animé « Anime Music » posé par-dessus l'interface, retiré à la fin de l'animation (une seule fois par lancement). */
    private fun showSplashOverlay() {
        val root = findViewById<android.view.ViewGroup>(android.R.id.content)
        val overlay = androidx.compose.ui.platform.ComposeView(this)
        overlay.setViewCompositionStrategy(androidx.compose.ui.platform.ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        overlay.setContent {
            com.example.ui.components.AnimeMusicSplash(onFinished = { root.post { root.removeView(overlay) } })
        }
        root.addView(overlay, android.view.ViewGroup.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.MATCH_PARENT))
    }

    private fun checkAudioPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            this,
            requiredAudioPermission()
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun consumeWidgetIntent(intent: Intent?) {
        if (intent == null) return
        val shouldOpen = intent.getBooleanExtra(KotoNotePlayerWidget.EXTRA_OPEN_PLAYER, false)
        val action = intent.getStringExtra(KotoNotePlayerWidget.EXTRA_WIDGET_ACTION)
        if (shouldOpen || !action.isNullOrBlank()) {
            openPlayerTrigger.intValue += 1
            if (!action.isNullOrBlank()) {
                pendingWidgetAction.value = action
            }
            intent.removeExtra(KotoNotePlayerWidget.EXTRA_OPEN_PLAYER)
            intent.removeExtra(KotoNotePlayerWidget.EXTRA_WIDGET_ACTION)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeWidgetIntent(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        consumeWidgetIntent(intent)
        com.example.ui.theme.ThemeState.load(this)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )

        if (savedInstanceState == null) window.decorView.post { showSplashOverlay() }

        setContent {
            // Barres système : icônes claires sur les thèmes sombres, sombres sur le thème clair.
            val themeMode = com.example.ui.theme.ThemeState.mode
            LaunchedEffect(themeMode) {
                val style = if (themeMode.isDark) SystemBarStyle.dark(Color.TRANSPARENT)
                else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                this@MainActivity.enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }
            val viewModel: KotoNoteViewModel = viewModel()
            var hasAudioPermission by remember { mutableStateOf(checkAudioPermission()) }
            val pendingDeleteConsent by viewModel.pendingDeleteConsent.collectAsStateWithLifecycle()
            val pendingLyricsExport by viewModel.pendingLyricsExport.collectAsStateWithLifecycle()
            var activeLyricsExport by remember { mutableStateOf<PendingLyricsExport?>(null) }
            val pendingLyricsImportTrack by viewModel.pendingLyricsImportTrack.collectAsStateWithLifecycle()
            var activeLyricsImportTrack by remember { mutableStateOf<TrackEntity?>(null) }

            val openPlayerSignal = openPlayerTrigger.intValue
            val widgetAction = pendingWidgetAction.value

            val permissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestMultiplePermissions()
            ) { results ->
                val audioGranted = results[requiredAudioPermission()] == true || checkAudioPermission()
                hasAudioPermission = audioGranted
                if (audioGranted) {
                    viewModel.scanLibrary(enrich = false)
                }
            }

            val safFolderLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocumentTree()
            ) { uri ->
                if (uri != null) {
                    runCatching {
                        contentResolver.takePersistableUriPermission(
                            uri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION
                        )
                    }
                    val doc = DocumentFile.fromTreeUri(this, uri)
                    val displayName = doc?.name ?: "Dossier sélectionné"
                    viewModel.addFolderRule(
                        pathOrUri = uri.toString(),
                        displayName = displayName,
                        ruleType = FolderRuleType.INCLUDE,
                        isSafTree = true
                    )
                    viewModel.scanLibrary(enrich = false)
                }
            }

            val deleteConsentLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.StartIntentSenderForResult()
            ) { result ->
                viewModel.onSystemDeleteConsentResult(result.resultCode == Activity.RESULT_OK)
            }

            val exportZipLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.CreateDocument("application/zip")
            ) { uri ->
                if (uri != null) {
                    viewModel.exportAllToZip(uri)
                }
            }

            val importZipLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri != null) {
                    viewModel.importAllFromZip(uri)
                }
            }

            val exportLyricsLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.CreateDocument("*/*")
            ) { uri ->
                val target = activeLyricsExport
                activeLyricsExport = null
                if (uri != null && target != null) {
                    viewModel.exportLyricsToUri(uri, target.track, target.format)
                }
            }

            val importLyricsLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument()
            ) { uri ->
                val target = activeLyricsImportTrack
                activeLyricsImportTrack = null
                if (uri != null && target != null) {
                    viewModel.importSyncedLyricsFromUri(uri, target)
                }
            }

            LaunchedEffect(pendingDeleteConsent) {
                pendingDeleteConsent?.let { (pendingIntent, _) ->
                    deleteConsentLauncher.launch(
                        IntentSenderRequest.Builder(pendingIntent.intentSender).build()
                    )
                }
            }

            LaunchedEffect(pendingLyricsExport) {
                val exportReq = pendingLyricsExport
                if (exportReq != null) {
                    activeLyricsExport = exportReq
                    viewModel.clearPendingLyricsExport()
                    exportLyricsLauncher.launch(LrcExporter.suggestedFileName(exportReq.track, exportReq.format))
                }
            }

            LaunchedEffect(pendingLyricsImportTrack) {
                val track = pendingLyricsImportTrack
                if (track != null) {
                    activeLyricsImportTrack = track
                    viewModel.clearPendingLyricsImport()
                    importLyricsLauncher.launch(arrayOf("text/*", "application/octet-stream", "*/*"))
                }
            }

            LaunchedEffect(widgetAction) {
                if (!widgetAction.isNullOrBlank()) {
                    pendingWidgetAction.value = null
                    viewModel.handleWidgetLaunchAction(widgetAction)
                }
            }

            LaunchedEffect(hasAudioPermission) {
                if (hasAudioPermission) {
                    viewModel.scanLibraryIfEmptyOnly()
                }
            }

            KotoNoteTheme {
                com.example.ui.components.BatteryBackgroundPrompt(enabled = hasAudioPermission)
                KotoNoteAppScaffold(
                    viewModel = viewModel,
                    hasAudioPermission = hasAudioPermission,
                    openPlayerSignal = openPlayerSignal,
                    onRequestAudioPermission = {
                        val perms = buildList {
                            add(requiredAudioPermission())
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                add(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        }.toTypedArray()
                        permissionLauncher.launch(perms)
                    },
                    onPickSafFolder = {
                        safFolderLauncher.launch(null)
                    },
                    onExportAllToZip = {
                        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                        exportZipLauncher.launch("AnimeMusic_Sauvegarde_$stamp.zip")
                    },
                    onImportAllFromZip = {
                        importZipLauncher.launch(
                            arrayOf(
                                "application/zip",
                                "application/x-zip-compressed",
                                "application/octet-stream"
                            )
                        )
                    }
                )
            }
        }
    }
}
