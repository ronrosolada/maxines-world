package com.maxinesworld.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.lifecycleScope
import com.maxinesworld.app.di.MediaLibraryEntryPoint
import com.maxinesworld.app.di.StartupCheckEntryPoint
import com.maxinesworld.coredatabase.DatabaseCorruptionGuard
import com.maxinesworld.featureauth.ParentSession
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import androidx.navigation.compose.rememberNavController
import com.maxinesworld.app.ui.theme.Baloo2
import com.maxinesworld.app.ui.theme.Nunito
import com.maxinesworld.coredatabase.WallClockGuard
import com.maxinesworld.coredesignsystem.theme.MaxinesWorldTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    // Resolved through an entry point instead of field injection: Hilt's member-injection
    // validation cannot read Kotlin 2.1 metadata with this Dagger version.
    private val parentSession: ParentSession
        get() = EntryPointAccessors
            .fromApplication(applicationContext, StartupCheckEntryPoint::class.java)
            .parentSession()

    private val wallClockGuard: WallClockGuard
        get() = EntryPointAccessors
            .fromApplication(applicationContext, StartupCheckEntryPoint::class.java)
            .wallClockGuard()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Warm the singleton catalog while the child is on onboarding/home. A
        // later subject tap then reads parsed metadata from memory immediately.
        val mediaLibrary = EntryPointAccessors
            .fromApplication(applicationContext, MediaLibraryEntryPoint::class.java)
            .mediaLibrary()
        lifecycleScope.launch(Dispatchers.IO) {
            runCatching { mediaLibrary.getCatalog() }
        }
        enableEdgeToEdge()
        setContent {
            MaxinesWorldTheme(
                displayFont = Baloo2,
                bodyFont = Nunito
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    val context = LocalContext.current
                    // A confirmed corruption keeps the child UI closed (WP2). The
                    // check is one DataStore read; until it lands, draw nothing.
                    var recoveryRequired by remember { mutableStateOf<Boolean?>(null) }
                    LaunchedEffect(Unit) {
                        recoveryRequired =
                            DatabaseReadyGate.await() == DatabaseCorruptionGuard.Outcome.RECOVERY_REQUIRED ||
                            DatabaseCorruptionGuard.isRecoveryRequired(context)
                    }
                    when (recoveryRequired) {
                        null -> Unit
                        true -> DatabaseRecoveryScreen()
                        false -> {
                            val navController = rememberNavController()
                            MaxinesNavGraph(navController)
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // T3.8: remember the latest wall clock seen in the foreground. A later
        // resume that reports an earlier time is then untrusted instead of
        // silently replaying yesterday's day pass.
        lifecycleScope.launch(Dispatchers.IO) {
            runCatching { wallClockGuard.recordForeground() }
        }
    }

    override fun onStop() {
        // Leaving the app ends any caregiver session; a resumed process must unlock again.
        // A configuration change is not leaving: the activity is recreated against the same
        // singleton, which would come back already revoked and bounce the caregiver to the PIN
        // screen mid-task (M-AUTH3).
        if (!isChangingConfigurations) {
            parentSession.revoke()
        }
        super.onStop()
    }
}
