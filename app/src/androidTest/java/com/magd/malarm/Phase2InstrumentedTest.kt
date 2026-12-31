package com.magd.malarm

import android.app.NotificationManager
import android.content.Context
import android.content.pm.ActivityInfo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.magd.malarm.widget.NextAlarmWidget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Phase 2 instrumented smoke tests (review finding: JVM tests alone cannot prove the ringing
 * screen, rotation, widget or import paths on real Android). Run with connectedAndroidTest.
 */
@RunWith(AndroidJUnit4::class)
class Phase2InstrumentedTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun homeScreenShowsArabicGreeting() {
        composeRule.onAllNodesWithText("استيقظ بذكاء", substring = true)[0].assertIsDisplayed()
    }

    @Test
    fun rotationToLandscapeKeepsHomeUsable() {
        composeRule.activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("استيقظ بذكاء", substring = true)[0].assertIsDisplayed()
        composeRule.activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("استيقظ بذكاء", substring = true)[0].assertIsDisplayed()
    }

    @Test
    fun corruptImportIsRejectedWithoutTouchingState() {
        val app = InstrumentationRegistry.getInstrumentation()
            .targetContext.applicationContext as MAlarmApp
        val before = app.repository.state.value.alarms.size
        val accepted = app.repository.importStateJson("{not a backup")
        assertFalse(accepted)
        assertEquals(before, app.repository.state.value.alarms.size)
    }

    @Test
    fun widgetRefreshAndNotificationPolicyQueryDoNotCrash() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        NextAlarmWidget.updateAll(context)
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        // Any result is valid; the point is the API is safe to query on device (finding 12).
        manager.isNotificationPolicyAccessGranted
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            manager.canUseFullScreenIntent()
        }
    }
}
