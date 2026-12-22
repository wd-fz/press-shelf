package org.wd_fz.pressshelf

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import kotlinx.coroutines.test.runTest
import kotlin.io.path.createTempDirectory
import kotlin.test.*

class UpgradeTest {
    // Reproduce the actual schema and FTS triggers from tag v1.2.0.
    private fun old(path: String, corrupt: Boolean) {
        BundledSQLiteDriver().open(path).use { db ->
            db.execSQL(
                """CREATE TABLE sources(
                    id TEXT PRIMARY KEY, name TEXT NOT NULL, url TEXT NOT NULL UNIQUE, coverage TEXT NOT NULL,
                    enabled INTEGER NOT NULL DEFAULT 0, previews INTEGER NOT NULL DEFAULT 0,
                    etag TEXT, modified TEXT, final_url TEXT, format TEXT, last_success INTEGER, error TEXT
                )"""
            )
            db.execSQL(
                """CREATE TABLE articles(
                    id INTEGER PRIMARY KEY, source TEXT NOT NULL REFERENCES sources(id) ON DELETE CASCADE,
                    guid TEXT NOT NULL, canonical TEXT NOT NULL, url TEXT NOT NULL, title TEXT NOT NULL,
                    author TEXT NOT NULL, published TEXT, rights TEXT NOT NULL,
                    topics TEXT NOT NULL, preview TEXT NOT NULL, snapshot TEXT NOT NULL,
                    UNIQUE(source, guid)
                )"""
            )
            db.execSQL("CREATE INDEX by_url ON articles(canonical)")
            db.execSQL(
                """CREATE VIRTUAL TABLE article_fts USING fts5(
                    title, topics, preview, content='articles', content_rowid='id',
                    tokenize='porter unicode61 remove_diacritics 2'
                )"""
            )
            val remove = """INSERT INTO article_fts(article_fts,rowid,title,topics,preview)
                VALUES('delete',old.id,old.title,old.topics,old.preview);"""
            val add = """INSERT INTO article_fts(rowid,title,topics,preview)
                VALUES(new.id,new.title,new.topics,new.preview);"""
            db.execSQL("CREATE TRIGGER add_fts AFTER INSERT ON articles BEGIN $add END")
            db.execSQL("CREATE TRIGGER remove_fts AFTER DELETE ON articles BEGIN $remove END")
            db.execSQL("CREATE TRIGGER update_fts AFTER UPDATE ON articles BEGIN $remove $add END")

            // Snapshots, never foreign keys to the replaceable feed cache.
            db.execSQL("CREATE TABLE saved(canonical TEXT PRIMARY KEY, data TEXT NOT NULL, updated INTEGER NOT NULL)")
            db.execSQL(
                """CREATE TABLE drafts(
                    id TEXT PRIMARY KEY, heading TEXT NOT NULL, updated INTEGER NOT NULL,
                    source_count INTEGER NOT NULL, data TEXT NOT NULL
                )"""
            )
            db.execSQL("PRAGMA user_version=1")
            val citation = """{"title":"Article","publisher":"School","url":"https://example.org/story","author":"Lee","rights":"Credit"}"""
            val saved = """{"citation":$citation,"notes":{"introduction":"Private note"}}"""
            val data = if (corrupt) "{" else """{"id":"d1","title":"Title","reading":"My reading","notes":{"questions":"Why?","vocabulary":"Words","introduction":"Intro"},"sources":[$saved]}"""
            db.execSQL("INSERT INTO drafts VALUES('d1','Title',100,1,'$data')")
            db.execSQL("INSERT INTO saved VALUES('https://example.org/story','$saved',90)")
            db.execSQL("INSERT INTO sources(id,name,url,coverage) VALUES('explores','Science','https://www.snexplores.org/feed','Science')")
        }
    }

    @Test
    fun oldDraftsBecomeOrdinaryParagraphsWithBackupAndOptOut() = runTest {
        val dir = createTempDirectory().toFile()
        val file = dir.resolve("library.db").path
        try {
            old(file, false)
            repeat(2) {
                Library.open(file).use { db ->
                    assertTrue(db.sources().none { it.enabled })
                    assertEquals("Private note", db.saved().single().notes.introduction)
                    val doc = db.documents().single()
                    assertEquals("Title", doc.revision.title)
                    val text = doc.revision.blocks.joinToString(" ") { it.text }
                    for (value in listOf("My reading","Why?","Words","Intro","Article","Lee","Credit","Private note","https://example.org/story"))
                        assertTrue(value in text)
                    assertTrue(exportDocx(doc).isNotEmpty())
                }
            }
            assertEquals(1, dir.listFiles()!!.count { it.extension == "bak" })
        } finally { dir.deleteRecursively() }
    }

    @Test
    fun corruptDraftRollsBackWithoutDeletingAnything() = runTest {
        val dir = createTempDirectory().toFile()
        val file = dir.resolve("library.db").path
        try {
            old(file, true)
            assertFails { Library.open(file) }
            for (f in dir.listFiles()!!.filter { it.extension in setOf("db", "bak") }) {
                BundledSQLiteDriver().open(f.path).use { db ->
                    db.prepare("SELECT data FROM drafts").use { assertTrue(it.step()); assertEquals("{", it.getText(0)) }
                    db.prepare("PRAGMA user_version").use { assertTrue(it.step()); assertEquals(1, it.getInt(0)) }
                }
            }
        } finally { dir.deleteRecursively() }
    }
}
