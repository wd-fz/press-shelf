package org.wd_fz.pressshelf

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class InstalledAppTest {
    @Test
    fun packagedFtsAndExport() {
        val samples = runBlocking { verifyInstallation() }
        // The test runner copies this private test directory back to the host
        // before removing the debug app. No storage permission is needed.
        val location = InstrumentationRegistry.getArguments().getString("additionalTestOutputDir") ?: return
        val folder = File(location).apply { mkdirs() }
        for ((name, bytes) in samples) File(folder, name).writeBytes(bytes)
    }
}
