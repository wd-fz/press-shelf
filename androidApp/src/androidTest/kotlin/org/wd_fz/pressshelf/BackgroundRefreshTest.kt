package org.wd_fz.pressshelf

import android.app.job.JobInfo
import android.app.job.JobScheduler
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BackgroundRefreshTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun unmeteredRefreshCanBeScheduledAndCancelled() {
        val activity = compose.activity
        val manager = checkNotNull(activity.getSystemService(JobScheduler::class.java))
        val shelf = compose.runOnUiThread { ViewModelProvider(activity)[ShelfModel::class.java].shelf }
        compose.waitUntil(timeoutMillis = 45_000) { shelf.ready }
        val original = compose.runOnIdle { shelf.prefs }
        try {
            val prefs = original.copy(online = true, interval = 6, background = true)
            // Exercise the actual system service first so registration errors are visible.
            activity.scheduleRefresh(prefs)
            val scheduled = checkNotNull(manager.getPendingJob(71))
            assertEquals(IndexJob::class.java.name, scheduled.service.className)
            assertTrue(scheduled.isPeriodic)
            assertEquals(6 * 3600_000L, scheduled.intervalMillis)
            assertTrue(scheduled.isRequireBatteryNotLow)
            @Suppress("DEPRECATION")
            assertEquals(JobInfo.NETWORK_TYPE_UNMETERED, scheduled.networkType)
            activity.scheduleRefresh(prefs.copy(background = false))
            assertNull(manager.getPendingJob(71))

            compose.runOnIdle { shelf.configure(prefs.copy(background = false)) }
            compose.onNodeWithContentDescription("Settings").performClick()
            compose.onNode(hasScrollToIndexAction() and hasAnyDescendant(hasText("Theme")))
                .performScrollToNode(hasText("Background refresh"))
            compose.onNodeWithText("Background refresh").performScrollTo().performClick()
            compose.waitUntil(timeoutMillis = 10_000) { shelf.prefs.background && manager.getPendingJob(71) != null }
            compose.activityRule.scenario.recreate()
            compose.runOnIdle { assertTrue(shelf.prefs.background) }
            assertNotNull(manager.getPendingJob(71))
            compose.runOnIdle { shelf.configure(prefs.copy(interval = 12)) }
            compose.waitUntil(timeoutMillis = 10_000) { manager.getPendingJob(71)?.intervalMillis == 12 * 3600_000L }
            compose.runOnIdle { shelf.configure(prefs.copy(online = false)) }
            compose.waitUntil(timeoutMillis = 10_000) { manager.getPendingJob(71) == null }
            compose.runOnIdle { shelf.configure(prefs.copy(interval = 0)) }
            compose.runOnIdle { assertNull(manager.getPendingJob(71)) }
        } finally {
            compose.runOnIdle { shelf.configure(original) }
            compose.waitForIdle()
        }
    }
}
