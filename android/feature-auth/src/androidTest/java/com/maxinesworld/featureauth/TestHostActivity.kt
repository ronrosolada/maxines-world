package com.maxinesworld.featureauth

import androidx.activity.ComponentActivity

/**
 * Bare host activity for the Compose layout tests. Declared in the androidTest
 * manifest; also forces Android to allocate this package's data directory the
 * first time the test APK is launched, which DataStore then writes into.
 */
class TestHostActivity : ComponentActivity()
