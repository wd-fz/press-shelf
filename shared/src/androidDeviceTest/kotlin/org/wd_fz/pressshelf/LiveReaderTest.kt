package org.wd_fz.pressshelf

import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Test

class LiveReaderTest {
    @Test
    fun checkPublishersWhenRequested() {
        if (InstrumentationRegistry.getArguments().getString("auditReaders") != "true") return
        val dir = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
        runBlocking { auditReaders(dir) { Log.i("ReaderAudit", it) } }
    }
}
