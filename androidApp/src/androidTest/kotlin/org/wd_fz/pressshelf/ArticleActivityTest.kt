package org.wd_fz.pressshelf

import android.net.Uri
import androidx.activity.BackEventCompat
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.test.filters.SdkSuppress
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.zip.ZipFile

@RunWith(AndroidJUnit4::class)
class ArticleActivityTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test
    @SdkSuppress(minSdkVersion = 34)
    fun predictiveBackTracksBothEdgesAndOnlyPopsOnCommit() {
        val activity = compose.activity
        val shelf = compose.runOnUiThread { ViewModelProvider(activity)[ShelfModel::class.java].shelf }
        compose.waitUntil(timeoutMillis = 45_000) { shelf.ready }
        compose.onNodeWithContentDescription("Settings").performClick()
        compose.onNodeWithText("Theme").performClick()
        val dispatcher = activity.onBackPressedDispatcher
        fun drag(edge: Int) {
            compose.runOnIdle { dispatcher.dispatchOnBackStarted(BackEventCompat(0f, 0f, 0f, edge)) }
            compose.runOnIdle { dispatcher.dispatchOnBackProgressed(BackEventCompat(0f, 0f, 0.35f, edge)) }
        }
        fun position() = compose.onNodeWithText("Dark").getUnclippedBoundsInRoot().left
        val initial = position()
        drag(BackEventCompat.EDGE_LEFT)
        assertTrue(position() > initial)
        compose.runOnIdle { dispatcher.dispatchOnBackCancelled() }
        assertEquals(initial, position())
        compose.runOnIdle { assertEquals(Page.Theme, shelf.page) }
        drag(BackEventCompat.EDGE_RIGHT)
        assertTrue(position() < initial)
        compose.runOnIdle { dispatcher.onBackPressed() }
        compose.onNodeWithText("Theme").assertIsDisplayed()
        compose.runOnIdle { assertEquals(Page.Settings, shelf.page) }
        compose.onNodeWithContentDescription("Search").performClick()
    }

    @Test
    fun miuixThemeSurvivesRecreationAndReturnsToTheLibrary() {
        val activity = compose.activity
        val shelf = compose.runOnUiThread { ViewModelProvider(activity)[ShelfModel::class.java].shelf }
        compose.waitUntil(timeoutMillis = 45_000) { shelf.ready }
        compose.onNodeWithText("Theme").assertDoesNotExist()
        compose.onNodeWithContentDescription("Settings").performClick()
        compose.onNodeWithText("Theme").performClick()
        compose.onNodeWithText("Dark").performClick()
        if (!shelf.theme.miuixMonet) compose.onNodeWithText("Enable Monet").performClick()
        compose.onNodeWithText("Key color").performScrollTo().assertIsDisplayed()
        compose.activityRule.scenario.recreate()
        compose.onNodeWithText("Pure black background").performScrollTo().assertIsDisplayed()
        compose.runOnIdle { assertEquals(5, shelf.theme.themeMode) }
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("Theme").assertIsDisplayed()
        compose.runOnIdle { assertEquals(Page.Settings, shelf.page) }
        compose.onNodeWithContentDescription("Search").performClick()
        compose.onNodeWithContentDescription("Search articles").assertIsDisplayed()
    }

    @Test
    fun darkSearchExtendsBehindTheNavigationBar() {
        val activity = compose.activity
        val shelf = compose.runOnUiThread { ViewModelProvider(activity)[ShelfModel::class.java].shelf }
        compose.waitUntil(timeoutMillis = 45_000) { shelf.ready }
        compose.onNodeWithContentDescription("Settings").performClick()
        compose.onNodeWithText("Theme").performClick()
        compose.onNodeWithText("Dark").performClick()
        if (shelf.theme.miuixMonet) compose.onNodeWithText("Enable Monet").performClick()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithContentDescription("Search").performClick()
        compose.onNodeWithContentDescription("Search articles").assertIsDisplayed()
        val screen = compose.onRoot().captureToImage().toPixelMap()
        // Sample outside the gesture handle and three-button navigation icons.
        assertEquals(Color.Black, screen[screen.width / 12, screen.height - 3])
    }

    @Test
    fun findSelectsAndFormatsOnlyTheChosenOccurrence() {
        val activity = compose.activity
        val shelf = compose.runOnUiThread { ViewModelProvider(activity)[ShelfModel::class.java].shelf }
        compose.waitUntil(timeoutMillis = 45_000) { shelf.ready }
        compose.onNodeWithText("New article").performClick()
        compose.onNodeWithContentDescription("Article text").performScrollTo().performTextInput("Bird and bird")
        val id = compose.runOnIdle { checkNotNull(shelf.current).id }
        fun click(label: String) = compose.onNodeWithText(label).performScrollTo().performClick()
        try {
            click("Find")
            compose.onNodeWithContentDescription("Find").performTextInput("bird")
            click("Next")
            click("Select")
            click("Bold")
            compose.runOnIdle {
                assertEquals(listOf(Mark(9, 13, bold = true)), shelf.current!!.revision.blocks.single().marks)
            }
            click("Find")
            compose.onNodeWithContentDescription("Replace with").performScrollTo().performTextInput("owl")
            click("Replace")
            compose.runOnIdle {
                assertEquals(Block("Bird and owl", marks = listOf(Mark(9, 12, bold = true))),
                    shelf.current!!.revision.blocks.single())
            }
            click("Undo")
            compose.runOnIdle { assertEquals("Bird and bird", shelf.current!!.revision.blocks.single().text) }
        } finally {
            compose.runOnUiThread { shelf.saveNow() }
            compose.waitUntil(timeoutMillis = 30_000) { !shelf.dirty && shelf.documents.any { it.id == id } }
            compose.runOnUiThread { shelf.remove(id) }
            compose.waitUntil(timeoutMillis = 30_000) { shelf.documents.none { it.id == id } }
        }
    }

    @Test
    fun createRecreateAndExportLocalReading() {
        val activity = compose.activity
        val model = compose.runOnUiThread { ViewModelProvider(activity)[ShelfModel::class.java] }
        val shelf = model.shelf
        compose.waitUntil(timeoutMillis = 45_000) { shelf.ready }
        compose.onNodeWithText("New article").performClick()
        compose.onNodeWithContentDescription("Article title").performTextInput("A local lesson")
        compose.onNodeWithContentDescription("Article text").performScrollTo().performTextInput("First line.")
        compose.onNodeWithText("Bold").performClick()
        compose.onNodeWithText("Undo").performClick()
        compose.runOnIdle { assertTrue(shelf.current!!.revision.blocks.first().marks.isEmpty()) }
        compose.onNodeWithText("Redo").performClick()
        compose.runOnIdle { assertTrue(shelf.current!!.revision.blocks.first().marks.single().bold) }
        val id = compose.runOnIdle { checkNotNull(shelf.current).id }
        val input = File(activity.cacheDir, "$id.txt")
        try {
            input.writeText("第二行。")
            compose.runOnIdle {
                model.importingInto = id
                model.importText(Uri.fromFile(input))
            }
            compose.waitUntil(timeoutMillis = 30_000) { shelf.current?.revision?.blocks?.map { it.text } == listOf("First line.", "第二行。") }
        } finally {
            input.delete()
        }
        compose.onNodeWithContentDescription("Save article").performClick()
        compose.waitUntil(timeoutMillis = 30_000) { shelf.current?.hasOriginal == true && !shelf.dirty && shelf.documents.any { it.id == id } }
        val draft = compose.runOnIdle { checkNotNull(shelf.current) }
        assertEquals(draft.revision, draft.content.original)
        compose.activityRule.scenario.recreate()
        compose.onNodeWithText("Export DOCX").assertIsDisplayed()
        val path = File(activity.noBackupFilesDir, "library.db").absolutePath
        runBlocking {
            Library.open(path).use { db ->
                assertEquals(draft, db.documents().single { it.id == draft.id })
            }
        }
        // Use a private test destination. No picker or external storage permission
        // is required to exercise the actual ContentResolver writer.
        val output = File(activity.cacheDir, "${draft.id}.docx")
        try {
            compose.runOnIdle {
                model.pendingExport = draft
                model.export(Uri.fromFile(output))
            }
            compose.waitUntil(timeoutMillis = 30_000) { shelf.notice?.text == "DOCX exported." }
            ZipFile(output).use { zip ->
                val xml = zip.getInputStream(zip.getEntry("word/document.xml")).bufferedReader().use { it.readText() }
                assertTrue(listOf("A local lesson", "First line.", "第二行。").all { it in xml })
            }
        } finally {
            output.delete()
            compose.runOnUiThread { shelf.remove(draft.id) }
            compose.waitUntil(timeoutMillis = 30_000) { shelf.documents.none { it.id == draft.id } }
        }
    }
}
