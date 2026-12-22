package org.wd_fz.pressshelf

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import kotlinx.coroutines.test.runTest
import org.wd_fz.pressshelf.ui.theme.SettingsUiState
import org.wd_fz.pressshelf.ui.theme.keyColorOptions
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PersistenceTest {
    @Test
    fun cachedSearchAndDraftSurviveRestartWithoutNetwork() = runTest {
        val folder = createTempDirectory().toFile()
        val path = File(folder, "press.db").path
        val draft = sampleDocument()
        val saved = SavedArticle(sample.parse(rss).articles.first().citation)
        try {
            Library.open(path).use { db ->
                db.load(sample, rss)
                db.save(saved)
                db.saveDocument(draft)
            }
            Library.open(path).use { db ->
                assertEquals(saved, db.saved().single())
                assertEquals(draft, db.documents().single())
                assertEquals(1, db.search(Search("museum")).size)
                db.clearCache(sample.id)
            }
            Library.open(path).use { db ->
                assertTrue(db.search().isEmpty())
                assertEquals(saved, db.saved().single())
                assertEquals(draft, db.documents().single())
            }
        } finally {
            folder.deleteRecursively()
        }
    }

    @Test
    fun shippingAnExistingCustomFeedKeepsItsSubscriptionAndCache() = runTest {
        val folder = createTempDirectory().toFile()
        val path = File(folder, "upgrade.db").path
        try {
            Library.open(path, defaults = false).close()
            // Simulate a library that subscribed before this preset shipped.
            BundledSQLiteDriver().open(path).use { db ->
                db.execSQL("""UPDATE sources SET id='old-custom',name='Trip ideas',
                    url='https://www.smithsonianmag.com/rss/travel',enabled=1 WHERE id='travel'""")
            }
            Library.open(path).use { db ->
                val source = db.sources().single { it.enabled }
                assertEquals("Trip ideas", source.publication.name)
                assertTrue(db.sources().none { it.id == "travel" })
                db.load(source, rss)
            }
            Library.open(path).use { db ->
                assertEquals(publications.size, db.sources().size)
                assertEquals(2, db.search(Search(sourceId = "old-custom")).size)
            }
        } finally {
            folder.deleteRecursively()
        }
    }

    @Test
    fun upgradeAndThemeRecoveryKeepOldDrafts() = runTest {
        val folder = createTempDirectory().toFile()
        val path = File(folder, "upgrade.db").path
        val draft = sampleDocument()
        val selected = SettingsUiState(
            themeMode = 5, colorStyle = "Cmf", keyColor = keyColorOptions.last(), miuixPureBlack = true,
            pageScale = 0.93f, enableNavigationBadge = false, previewMaxLines = 2,
            enableBlur = false, enableSwipeDismiss = false, enableFloatingBottomBar = true,
            pagerInterceptionMode = 0, enablePredictiveBack = true,
        )
        try {
            Library.open(path).use { it.saveDocument(draft) }
            BundledSQLiteDriver().open(path).use { it.execSQL("DROP TABLE preferences") }
            Library.open(path).use {
                assertEquals(SettingsUiState(), it.loadTheme())
                it.saveTheme(selected)
            }
            Library.open(path).use {
                assertEquals(selected, it.loadTheme())
                assertEquals(draft, it.documents().single())
            }
            BundledSQLiteDriver().open(path).use { it.execSQL("UPDATE preferences SET data='{'") }
            Library.open(path).use {
                assertEquals(SettingsUiState(), it.loadTheme())
                assertEquals(draft, it.documents().single())
            }
        } finally {
            folder.deleteRecursively()
        }
    }

    @Test
    fun writeSamplesForOfficeChecks() = runTest {
        val folder = File("build/reports/articles").apply { mkdirs() }
        verifyInstallation().forEach { (name, bytes) -> File(folder, name).writeBytes(bytes) }
    }
}
