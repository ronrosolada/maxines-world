package com.maxinesworld.app

import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.maxinesworld.featureauth.ParentSession
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ParentSessionDisposeTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun leavingTheDashboardRevokesTheCaregiverSession() {
        val session = ParentSession()
        session.begin()
        var showDashboard by mutableStateOf(true)

        composeRule.setContent {
            if (showDashboard) {
                CloseParentSessionOnLeave(session)
                Text("Dashboard")
            }
        }

        composeRule.onNodeWithText("Dashboard").assertIsDisplayed()
        assertTrue(session.isAuthorized())

        composeRule.runOnUiThread { showDashboard = false }

        composeRule.waitForIdle()
        assertFalse(session.isAuthorized())
    }
}
