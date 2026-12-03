package com.maxinesworld.app

import android.content.Context
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.maxinesworld.app.di.StartupCheckEntryPoint
import com.maxinesworld.featureauth.ParentSession
import dagger.hilt.android.EntryPointAccessors
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** M-AUTH3: a configuration change must not consume the caregiver session. */
@RunWith(AndroidJUnit4::class)
class ParentSessionConfigChangeTest {

    private fun session(context: Context): ParentSession =
        EntryPointAccessors.fromApplication(context, StartupCheckEntryPoint::class.java).parentSession()

    @Test
    fun recreatingTheActivityKeepsTheSession() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity -> session(activity.applicationContext).begin() }
            scenario.recreate()
            scenario.onActivity { activity ->
                assertTrue(session(activity.applicationContext).isAuthorized())
            }
        }
    }

    @Test
    fun aRealStopStillRevokesTheSession() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity -> session(activity.applicationContext).begin() }
            scenario.moveToState(Lifecycle.State.CREATED)
            scenario.onActivity { activity ->
                assertFalse(session(activity.applicationContext).isAuthorized())
            }
        }
    }
}
