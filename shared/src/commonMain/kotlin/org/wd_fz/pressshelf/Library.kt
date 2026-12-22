package org.wd_fz.pressshelf

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteStatement
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import org.wd_fz.pressshelf.ui.theme.SettingsUiState

/** A single connection, confined to a serial dispatcher. Downloads never hold it. */
class Library private constructor(private val db: SQLiteConnection) : AutoCloseable {
    private val io = Dispatchers.IO.limitedParallelism(1)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    companion object {
        suspend fun open(path: String, defaults: Boolean = true): Library {
            var pending: Library? = null
            try {
                return withContext(Dispatchers.IO) {
                    Library(BundledSQLiteDriver().open(path)).also {
                        pending = it
                        it.initialize(path, defaults)
                    }
                }
            } catch (failure: Throwable) {
                // Cancellation can arrive after SQLite opens but before the
                // dispatcher returns the handle to its owner.
                pending?.close()
                throw failure
            }
        }
    }

    private fun initialize(path: String, defaults: Boolean) {
        db.execSQL("PRAGMA foreign_keys=ON")
        db.execSQL("PRAGMA busy_timeout=5000")
        val version = query("PRAGMA user_version") { getInt(0) }.single()
        if (version == 1 && path != ":memory:") {
            // VACUUM INTO takes a consistent snapshot including any WAL pages, outside the migration.
            execute("VACUUM INTO ?", "$path.v1-${newId()}.bak")
        }
        transaction {
            if (version > 2) throw UserError("This library needs a newer version of PressShelf.")
            if (version == 0) {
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

                db.execSQL("CREATE TABLE saved(canonical TEXT PRIMARY KEY, data TEXT NOT NULL, updated INTEGER NOT NULL)")
            }
            if (version < 2) {
                db.execSQL("ALTER TABLE articles ADD COLUMN first_seen INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE articles ADD COLUMN last_seen INTEGER NOT NULL DEFAULT 0")
                val now = nowMillis()
                execute("UPDATE articles SET last_seen=coalesce((SELECT last_success FROM sources WHERE sources.id=source),?)", now)
                execute("UPDATE articles SET first_seen=last_seen")
                db.execSQL("DELETE FROM articles WHERE id NOT IN (SELECT max(id) FROM articles GROUP BY source,canonical)")
                db.execSQL("CREATE UNIQUE INDEX source_link ON articles(source,canonical)")
                db.execSQL("CREATE INDEX expiry ON articles(last_seen)")
                db.execSQL("CREATE TABLE documents(id TEXT PRIMARY KEY, data TEXT NOT NULL, updated INTEGER NOT NULL)")
                if (version == 1) {
                    query("SELECT id,data,updated FROM drafts") {
                        val old = json.decodeFromString<LegacyDraft>(getText(1))
                        check(old.id == getText(0))
                        old.migrate(getLong(2))
                    }.forEach { store(it) }
                }
                db.execSQL("PRAGMA user_version=2")
            }
            db.execSQL("CREATE TABLE IF NOT EXISTS preferences(name TEXT PRIMARY KEY, data TEXT NOT NULL)")
            // A newly shipped subscription might already exist as a custom
            // URL. Keep that row, its settings and its cache on upgrade.
            val existing = query("SELECT url FROM sources") { canonicalUrl(getText(0)) }.toSet()
            publications.filterNot { canonicalUrl(it.url) in existing }.forEach { insert(it, version == 0 && defaults && it.id in defaultSources) }
        }
    }

    private fun insert(p: Publication, enabled: Boolean) {
        execute(
            "INSERT INTO sources(id,name,url,coverage,enabled) VALUES(?,?,?,?,?) ON CONFLICT(id) DO NOTHING",
            p.id, p.name, p.url, p.coverage, enabled,
        )
    }

    internal suspend fun loadTheme(): SettingsUiState = withContext(io) {
        val raw = query("SELECT data FROM preferences WHERE name='theme'") { getText(0) }.singleOrNull()
        try {
            if (raw == null) SettingsUiState() else json.decodeFromString<SettingsUiState>(raw).normalized()
        } catch (_: SerializationException) {
            // Damaged display preferences must never block access to a teacher's drafts.
            SettingsUiState()
        }
    }

    internal suspend fun saveTheme(settings: SettingsUiState) = withContext(io) {
        execute("INSERT OR REPLACE INTO preferences(name,data) VALUES('theme',?)", json.encodeToString(settings))
    }

    suspend fun sources() = withContext(io) {
        query(
            """SELECT s.id,name,s.url,coverage,enabled,previews,etag,modified,final_url,format,last_success,error,
                count(DISTINCT a.canonical),max(published)
                FROM sources s LEFT JOIN articles a ON s.id=a.source GROUP BY s.id ORDER BY s.rowid"""
        ) {
            Source(
                publicationsById[getText(0)] ?: Publication(getText(0), getText(1), getText(2), getText(3)),
                getBoolean(4), getBoolean(5),
                textOrNull(6), textOrNull(7), textOrNull(8), textOrNull(9),
                if (isNull(10)) null else getLong(10), textOrNull(11), getInt(12), textOrNull(13),
            )
        }
    }

    suspend fun addSource(name: String, address: String) = withContext(io) {
        if (name.isBlank() || name.trim().length > 100) throw UserError("Enter a source name up to 100 characters.")
        val url = webLink(address)?.takeIf { it.startsWith("https://") }
            ?: throw UserError("Enter a full HTTPS feed URL without a username or password.")
        transaction {
            if (query("SELECT url FROM sources") { getText(0) }.any { canonicalUrl(it) == canonicalUrl(url) })
                throw UserError("This feed is already in Sources.")
            insert(Publication(newId(), name.trim(), url, "Custom RSS or Atom feed"), true)
        }
    }

    suspend fun enable(id: String, enabled: Boolean) = withContext(io) {
        execute("UPDATE sources SET enabled=? WHERE id=?", enabled, id)
    }

    suspend fun allowPreviews(id: String, allowed: Boolean) = withContext(io) {
        transaction {
            execute("UPDATE sources SET previews=?,etag=NULL,modified=NULL WHERE id=?", allowed, id)
            if (!allowed) execute("UPDATE articles SET preview='' WHERE source=?", id)
        }
    }

    suspend fun removeSource(id: String) = withContext(io) {
        if (id !in publicationsById) execute("DELETE FROM sources WHERE id=?", id)
    }

    suspend fun clearCache(id: String) = withContext(io) {
        transaction {
            execute("DELETE FROM articles WHERE source=?", id)
            execute(
                """UPDATE sources SET etag=NULL,modified=NULL,final_url=NULL,format=NULL,
                    last_success=NULL,error=NULL WHERE id=?""", id
            )
        }
    }

    internal suspend fun recordFailure(id: String, message: String) = withContext(io) {
        execute("UPDATE sources SET error=? WHERE id=?", message, id)
    }

    internal suspend fun accept(source: Source, result: Download, now: Long = nowMillis()) = withContext(io) {
        transaction {
            val policy = query("SELECT enabled,previews FROM sources WHERE id=?", source.id) {
                getBoolean(0) to getBoolean(1)
            }.singleOrNull()
            if (policy == (true to source.previewAllowed)) {
                val feed = result.feed
                if (feed != null) {
                    if (feed.articles.isEmpty()) throw UserError("The feed had no usable entries.")
                    val snapshot = newId()
                    // A publisher may change the GUID without changing the canonical URL.
                    // Resolve a collision before the GUID upsert (including GUID swaps).
                    val firstSeen = query("SELECT canonical,first_seen FROM articles WHERE source=?", source.id) {
                        getText(0) to getLong(1)
                    }.toMap()
                    val unique = feed.articles.distinctBy { it.citation.key }
                    for (a in unique) {
                        execute("DELETE FROM articles WHERE source=? AND canonical=? AND guid<>?",
                            source.id, a.citation.key, a.guid)
                    }
                    db.prepare(
                        """INSERT INTO articles(source,guid,canonical,url,title,author,published,rights,topics,preview,snapshot,first_seen,last_seen)
                            VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?) ON CONFLICT(source,guid) DO UPDATE SET
                            canonical=excluded.canonical,url=excluded.url,title=excluded.title,author=excluded.author,
                            published=excluded.published,rights=excluded.rights,topics=excluded.topics,
                            preview=excluded.preview,snapshot=excluded.snapshot,last_seen=excluded.last_seen
                            ON CONFLICT(source,canonical) DO NOTHING"""
                    ).use { stmt ->
                        for (a in unique) {
                            val c = a.citation
                            stmt.bind(
                                source.id, a.guid, c.key, c.url, c.title, c.author, c.published, c.rights,
                                a.topics, if (source.previewAllowed) a.preview else "", snapshot, firstSeen[c.key] ?: now, now,
                            )
                            stmt.step()
                            stmt.reset()
                        }
                    }
                    // Only the active snapshot keeps optional excerpts.
                    execute("UPDATE articles SET preview='' WHERE source=? AND snapshot<>? AND preview<>''", source.id, snapshot)
                } else {
                    execute("UPDATE articles SET last_seen=? WHERE source=? AND snapshot IN (SELECT snapshot FROM articles WHERE source=? ORDER BY last_seen DESC LIMIT 1)", now, source.id, source.id)
                }
                execute(
                    """UPDATE sources SET etag=?,modified=?,final_url=?,format=?,last_success=?,error=NULL
                        WHERE id=?""",
                    result.etag, result.modified, result.finalUrl, feed?.format ?: source.format, now, source.id,
                )
            }
        }
    }

    suspend fun search(request: Search = Search(), now: Long = nowMillis()): List<Article> = withContext(io) {
        val match = request.match()
        if (request.text.isNotBlank() && match.isEmpty()) return@withContext emptyList()
        val args = mutableListOf<Any?>()
        val sql = buildString {
            append(
                """SELECT a.source,a.guid,a.canonical,a.url,a.title,a.author,a.published,a.rights,a.topics,a.preview,s.name
                    FROM articles a JOIN sources s ON s.id=a.source """
            )
            if (match.isNotEmpty()) append("JOIN article_fts ON article_fts.rowid=a.id ")
            append("WHERE s.enabled=1 ")
            if (match.isNotEmpty()) {
                append("AND article_fts MATCH ? ")
                args.add(match)
            }
            request.sourceId?.let { append("AND a.source=? "); args.add(it) }
            request.period.days?.let { days ->
                append("AND a.published BETWEEN ? AND ? ")
                args.add(utcDay(now - (days - 1) * DAY))
                args.add(utcDay(now))
            }
            request.from?.let { append("AND a.published>=? "); args.add(it) }
            request.until?.let { append("AND a.published<=? "); args.add(it) }
            when (request.use) {
                Use.Link -> append("AND a.preview='' ")
                Use.Preview -> append("AND a.preview<>'' ")
                null -> Unit
            }
            append("ORDER BY ")
            if (match.isNotEmpty()) {
                // Rank direct, whole-token matches ahead of related terms.
                // Each uncorrelated FTS subquery runs once for the result set.
                append("a.id IN (SELECT rowid FROM article_fts(?)) DESC, ")
                args.add(request.titlePhrase())
                request.allKeywords()?.let { keywords ->
                    append("a.id IN (SELECT rowid FROM article_fts(?)) DESC, ")
                    args.add(keywords)
                }
                append("bm25(article_fts,12.0,6.0,1.0), ")
            }
            append("a.published DESC, a.id DESC LIMIT 500")
        }
        val seen = mutableSetOf<String>()
        query(sql, *args.toTypedArray()) {
            if (!seen.add(getText(2))) null else Article(
                getText(0), getText(1),
                Citation(getText(4), getText(10), getText(3), getText(5), textOrNull(6), getText(7)),
                getText(8), getText(9),
            )
        }.filterNotNull()
    }

    suspend fun saved(): List<SavedArticle> = withContext(io) {
        query("SELECT data FROM saved ORDER BY updated DESC, rowid DESC") {
            json.decodeFromString<SavedArticle>(getText(0))
        }
    }

    suspend fun save(item: SavedArticle, updateNotes: Boolean = false) = withContext(io) {
        val c = item.citation
        if (c.title.isBlank() || c.publisher.isBlank()) throw UserError("Enter a title and publisher.")
        if (webLink(c.url) == null) throw UserError("Enter a full HTTP or HTTPS article link.")
        if (!c.published.isNullOrBlank() && !validDay(c.published)) throw UserError("Use a date like 2026-03-14.")
        // A new rowid also breaks ties when two saves fall in the same millisecond.
        val action = if (updateNotes) "REPLACE" else "IGNORE"
        execute(
            "INSERT OR $action INTO saved(canonical,data,updated) VALUES(?,?,?)",
            c.key, json.encodeToString(item), nowMillis()
        )
    }

    suspend fun unsave(key: String) = withContext(io) {
        execute("DELETE FROM saved WHERE canonical=?", key)
    }

    suspend fun expire(days: Int, now: Long = nowMillis()) = withContext(io) {
        transaction {
            val cutoff = now - days.coerceIn(1, 365) * DAY
            execute("UPDATE sources SET etag=NULL,modified=NULL WHERE last_success<?", cutoff)
            execute("DELETE FROM articles WHERE last_seen<?", cutoff)
        }
    }

    suspend fun preferences() = withContext(io) {
        query("SELECT data FROM preferences WHERE name='reading'") {
            json.decodeFromString<Preferences>(getText(0))
        }.singleOrNull() ?: Preferences()
    }

    suspend fun configure(value: Preferences) = withContext(io) {
        execute("INSERT OR REPLACE INTO preferences(name,data) VALUES('reading',?)", json.encodeToString(value))
    }

    private fun store(document: Document) {
        document.validate()
        execute("INSERT OR REPLACE INTO documents(id,data,updated) VALUES(?,?,?)",
            document.id, json.encodeToString(document), document.updated)
    }

    suspend fun saveDocument(document: Document) = withContext(io) { store(document) }

    // Save the authorized text and transfer link annotations in one transaction.
    // A failed import must leave the bookmark intact.
    internal suspend fun importArticle(document: Document) = withContext(io) {
        transaction {
            val bookmark = query("SELECT data FROM saved WHERE canonical=?", document.id) {
                json.decodeFromString<SavedArticle>(getText(0))
            }.singleOrNull()
            store(document.withBookmark(bookmark))
            if (bookmark != null) execute("DELETE FROM saved WHERE canonical=?", document.id)
        }
    }
    suspend fun deleteDocument(id: String) = withContext(io) { execute("DELETE FROM documents WHERE id=?", id) }
    suspend fun documents() = withContext(io) {
        query("SELECT data FROM documents ORDER BY updated DESC,rowid DESC") {
            json.decodeFromString<Document>(getText(0)).withOriginal()
        }
    }

    suspend fun backup(): ByteArray = withContext(io) {
        val data = json.encodeToString(Backup(1, documents(), saved())).encodeToByteArray()
        if (data.size > MAX_BACKUP_BYTES) throw UserError("The backup exceeds 32 MiB.")
        data
    }

    suspend fun restore(data: ByteArray): Int = withContext(io) {
        if (data.size > MAX_BACKUP_BYTES) throw UserError("Choose a backup up to 32 MiB.")
        val backup = try {
            json.decodeFromString<Backup>(data.decodeToString(throwOnInvalidSequence = true))
        } catch (_: Exception) { throw UserError("Not a PressShelf backup.") }
        if (backup.version != 1) throw UserError("Unsupported backup version.")
        var added = 0
        transaction {
            for (doc in backup.documents) {
                if (query("SELECT id FROM documents WHERE id=?", doc.id) { getText(0) }.isEmpty()) {
                    store(doc)
                    added++
                }
            }
            // SQLite sorts most recent first. Replay older links before newer ones.
            for (item in backup.bookmarks.distinctBy { it.citation.key }.asReversed()) {
                val c = item.citation
                if (webLink(c.url) == null || c.title.isBlank()) throw UserError("Invalid bookmark.")
                execute("INSERT OR IGNORE INTO saved VALUES(?,?,?)", c.key, json.encodeToString(item), nowMillis())
            }
        }
        added
    }

    private fun transaction(block: () -> Unit) {
        db.execSQL("BEGIN IMMEDIATE")
        try {
            block()
            db.execSQL("COMMIT")
        } catch (failure: Throwable) {
            db.execSQL("ROLLBACK")
            throw failure
        }
    }

    private fun SQLiteStatement.textOrNull(column: Int) = if (isNull(column)) null else getText(column)

    private fun SQLiteStatement.bind(vararg args: Any?) {
        args.forEachIndexed { index, arg ->
            when (arg) {
                null -> bindNull(index + 1)
                is String -> bindText(index + 1, arg)
                is Boolean -> bindBoolean(index + 1, arg)
                is Long -> bindLong(index + 1, arg)
                is Int -> bindInt(index + 1, arg)
                else -> error("Invalid database value")
            }
        }
    }

    private fun execute(sql: String, vararg args: Any?) {
        db.prepare(sql).use { stmt ->
            stmt.bind(*args)
            stmt.step()
        }
    }

    private fun <T> query(sql: String, vararg args: Any?, row: SQLiteStatement.() -> T): List<T> =
        db.prepare(sql).use { stmt ->
            stmt.bind(*args)
            buildList { while (stmt.step()) add(stmt.row()) }
        }

    override fun close() = db.close()
}
