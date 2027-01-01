package com.manasadigital.nawafai.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.manasadigital.nawafai.CrashReporter
import com.manasadigital.nawafai.L

/**
 * Brand-new Jetpack Compose + Material 3 launcher entry point for noaf.ai.
 */
class NawafComposeActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        runCatching {
            L.init(filesDir)
            CrashReporter.install(applicationContext)
        }
        enableEdgeToEdge()
        setContent {
            NawafComposeTheme {
                NawafCleanRoot()
            }
        }
    }
}
