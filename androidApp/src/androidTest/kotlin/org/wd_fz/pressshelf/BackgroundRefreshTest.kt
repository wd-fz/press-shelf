package org.wd_fz.pressshelf

import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.ui.semantics.SemanticsActions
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
    fun deniedScheduleTurnsTheOptionOffWithoutClosingTheApp() {
        val activity = compose.activity
        val denied = object : ContextWrapper(activity) {
            override fun getSystemService(name: String): Any? {
                if (name == Context.JOB_SCHEDULER_SERVICE) throw SecurityException("Job scheduling denied")
                return super.getSystemService(name)
            }
        }
        val shelf = compose.runOnUiThread { ViewModelProvider(activity)[ShelfModel::class.java].shelf }
        compose.waitUntil(timeoutMillis = 45_000) { shelf.ready }
        compose.runOnIdle {
            val original = shelf.prefs
            try {
                shelf.configure(original.copy(online = true, interval = 6, background = true))
                denied.syncBackgroundRefresh(shelf)
                assertFalse(shelf.prefs.background)
                assertTrue(shelf.notice?.failure == true)
                assertTrue(shelf.notice?.text?.contains("manually") == true)
            } finally {
                shelf.configure(original)
                shelf.dismiss()
            }
        }
    }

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
            // The pager can keep Discover's list composed just off screen.
            compose.onNodeWithTag("settings-list")
                .performScrollToNode(hasText("Background refresh"))
            // Activate the Miuix preference even when its center is under the floating bar.
            compose.onNodeWithText("Background refresh").performScrollTo().assertIsDisplayed()
                .performSemanticsAction(SemanticsActions.OnClick)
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
