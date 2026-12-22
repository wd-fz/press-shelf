package org.wd_fz.pressshelf

import java.io.File
import kotlinx.coroutines.runBlocking
import kotlin.test.Test

class LiveReaderTest {
    @Test
    fun checkPublishersWhenRequested() {
        if (System.getenv("PRESSSHELF_READER_AUDIT") != "true") return
        val dir = File("build/reports").apply { mkdirs() }
        dir.resolve("readers.txt").bufferedWriter().use { out ->
            runBlocking { auditReaders(dir) { out.appendLine(it) } }
        }
    }
}
