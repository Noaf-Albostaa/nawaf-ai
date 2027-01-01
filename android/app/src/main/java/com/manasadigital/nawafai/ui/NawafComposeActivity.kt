package com.manasadigital.nawafai.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge

/**
 * Brand-new Jetpack Compose + Material 3 launcher entry point for noaf.ai v2.0.0.
 */
class NawafComposeActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            NawafComposeTheme {
                NawafChatMemoryRoot()
            }
        }
    }
}
