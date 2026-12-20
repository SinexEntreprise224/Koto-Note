package com.example

import android.app.Application
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.KotoNoteDatabase
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  private val composeRule = createAndroidComposeRule<MainActivity>()

  private val shadowSetupRule = object : ExternalResource() {
    override fun before() {
      val app = ApplicationProvider.getApplicationContext<Application>()
      val shadowApp = Shadows.shadowOf(app)
      shadowApp.setBindServiceCallsOnServiceConnectedDirectly(false)
      shadowApp.declareActionUnbindable("androidx.media3.session.MediaSessionService")
    }
  }

  @get:Rule
  val ruleChain: RuleChain = RuleChain.outerRule(shadowSetupRule).around(composeRule)

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("Anime Music", appName)
  }

  @Test
  fun `main activity launches and navigates tabs and drawer without crashing`() {
    composeRule.waitForIdle()
    // L'app démarre sur l'Accueil, sans barre de navigation en bas : tout passe par le menu ≡
    composeRule.onNodeWithTag("nav_home").assertDoesNotExist()
    composeRule.onNodeWithTag("nav_more").assertDoesNotExist()
    composeRule.onNodeWithTag("topbar_menu_btn").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("drawer_queue").assertExists()
    composeRule.onNodeWithTag("drawer_library").performClick()
    composeRule.waitForIdle()
    // Top library tabs: Morceaux (0) -> Playlists (1) -> all 5 playlist sub-tabs -> Dossiers (2) -> Morceaux (0)
    composeRule.onNodeWithTag("lib_tab_1").performClick()
    composeRule.waitForIdle()
    listOf(1, 2, 3, 4).forEach { idx ->
      composeRule.onNodeWithTag("playlists_tab_$idx").performScrollTo().performClick()
      composeRule.waitForIdle()
    }
    composeRule.onNodeWithTag("lib_tab_2").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("lib_tab_0").performClick()
    composeRule.waitForIdle()

    // Open hamburger drawer and visit each secondary screen
    val drawerTags = listOf(
      "drawer_identification",
      "drawer_duplicates",
      "drawer_stats",
      "drawer_sources",
      "drawer_settings"
    )
    drawerTags.forEach { tag ->
      composeRule.onNodeWithTag("topbar_menu_btn").performClick()
      composeRule.waitForIdle()
      composeRule.onNodeWithTag(tag).performScrollTo().performClick()
      composeRule.waitForIdle()
      // Écrans secondaires : flèche retour
      composeRule.onNodeWithTag("topbar_back_btn").performClick()
      composeRule.waitForIdle()
    }
  }

  @Test
  fun `probable duplicates dialog opens and closes cleanly from duplicates screen`() {
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("topbar_menu_btn").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("drawer_duplicates").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("show_probable_duplicates_btn").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("probable_duplicates_dialog").assertIsDisplayed()
    composeRule.onNodeWithTag("close_probable_duplicates_dialog_btn").performClick()
    composeRule.waitForIdle()
  }

  @Test
  fun `migration 1 through 5 executes cleanly and is idempotent`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val helper = FrameworkSQLiteOpenHelperFactory().create(
      SupportSQLiteOpenHelper.Configuration.builder(context)
        .name(null)
        .callback(object : SupportSQLiteOpenHelper.Callback(1) {
          override fun onCreate(db: SupportSQLiteDatabase) {
            db.execSQL("CREATE TABLE IF NOT EXISTS `personal_playlists` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `description` TEXT NOT NULL, `createdAt` INTEGER NOT NULL)")
            db.execSQL("CREATE TABLE IF NOT EXISTS `tracks` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `contentUri` TEXT NOT NULL, `filePath` TEXT NOT NULL, `partialHash` TEXT NOT NULL, `title` TEXT NOT NULL, `artist` TEXT NOT NULL, `isHiddenFromLibrary` INTEGER NOT NULL, `addedAt` INTEGER NOT NULL)")
          }
          override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        })
        .build()
    )
    val db = helper.writableDatabase
    KotoNoteDatabase.MIGRATION_1_2.migrate(db)
    KotoNoteDatabase.MIGRATION_1_2.migrate(db)
    KotoNoteDatabase.MIGRATION_2_3.migrate(db)
    KotoNoteDatabase.MIGRATION_3_4.migrate(db)
    KotoNoteDatabase.MIGRATION_3_4.migrate(db)
    KotoNoteDatabase.MIGRATION_4_5.migrate(db)
    KotoNoteDatabase.MIGRATION_4_5.migrate(db)
    KotoNoteDatabase.MIGRATION_5_6.migrate(db)
    KotoNoteDatabase.MIGRATION_5_6.migrate(db)
    KotoNoteDatabase.MIGRATION_6_7.migrate(db)
    KotoNoteDatabase.MIGRATION_6_7.migrate(db)
    KotoNoteDatabase.MIGRATION_7_8.migrate(db)
    KotoNoteDatabase.MIGRATION_7_8.migrate(db)
    KotoNoteDatabase.MIGRATION_8_9.migrate(db)
    KotoNoteDatabase.MIGRATION_8_9.migrate(db)
    db.query("SELECT * FROM excluded_tracks").use { cursor ->
      assertEquals(0, cursor.count)
    }
    db.query("SELECT * FROM dismissed_duplicate_pairs").use { cursor ->
      assertEquals(0, cursor.count)
    }
    db.query("SELECT playCount, lastPlayedAt, totalListeningMs FROM tracks").use { cursor ->
      assertEquals(0, cursor.count)
    }
    db.query("SELECT versionTag, featuredArtists, composer, albumArtist, grouping, trackNumberTag, discNumberTag, metadataSource, filenameSource, manualOverrideFields, rejectedSourcesJson, resolvedFieldSourcesJson FROM tracks").use { cursor ->
      assertEquals(0, cursor.count)
    }
    db.query("SELECT * FROM catalog_tracks").use { cursor ->
      assertEquals(0, cursor.count)
    }
    db.query("SELECT cachedProbableDuplicatesJson FROM maintenance_checkpoints").use { cursor ->
      assertEquals(0, cursor.count)
    }
    db.query("SELECT * FROM internal_conflict_audit").use { cursor ->
      assertEquals(0, cursor.count)
    }
    db.close()
  }

  @Test
  fun `global search dialog opens from top bar and dismisses cleanly`() {
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("global_search_btn").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("global_search_dialog").assertIsDisplayed()
    composeRule.onNodeWithTag("global_search_input").assertIsDisplayed()
    composeRule.onNodeWithTag("global_search_close_btn").performClick()
    composeRule.waitForIdle()
  }
}
