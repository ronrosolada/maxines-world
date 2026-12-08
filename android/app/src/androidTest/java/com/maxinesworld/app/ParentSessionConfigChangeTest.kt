package com.maxinesworld.app

import android.accessibilityservice.AccessibilityService
import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Bundle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.maxinesworld.app.di.StartupCheckEntryPoint
import com.maxinesworld.featureauth.ParentSession
import dagger.hilt.android.EntryPointAccessors
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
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

    /**
     * Sends the app to the background the way a caregiver actually does (Home), then waits for
     * the real STOPPED lifecycle event before asserting. Using ActivityScenario.moveToState here
     * races its internal 45 s transition and can assert before onStop has run.
     */
    @Test
    fun aRealStopStillRevokesTheSession() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as Application
        val stopped = CountDownLatch(1)
        var launched: MainActivity? = null
        val callbacks = object : Application.ActivityLifecycleCallbacks {
            override fun onActivityStopped(activity: Activity) {
                if (activity === launched) stopped.countDown()
            }

            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
            override fun onActivityStarted(activity: Activity) = Unit
            override fun onActivityResumed(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        }
        app.registerActivityLifecycleCallbacks(callbacks)
        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                scenario.onActivity { activity ->
                    launched = activity
                    session(activity.applicationContext).begin()
                    assertTrue(session(activity.applicationContext).isAuthorized())
                }
                val home = InstrumentationRegistry.getInstrumentation().uiAutomation
                    .performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
                assertTrue("Home action was not delivered", home)
                assertTrue(
                    "MainActivity did not reach STOPPED within 10s after Home",
                    stopped.await(10, TimeUnit.SECONDS)
                )
                scenario.onActivity { activity ->
                    assertFalse(
                        "session must be revoked after a real stop",
                        session(activity.applicationContext).isAuthorized()
                    )
                }
            }
        } finally {
            app.unregisterActivityLifecycleCallbacks(callbacks)
        }
    }
}
