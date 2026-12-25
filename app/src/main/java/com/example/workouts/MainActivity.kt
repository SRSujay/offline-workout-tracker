package com.example.workouts

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.workouts.ui.AppNav
import com.example.workouts.ui.theme.WorkoutsTheme

private const val HEALTH_RATIONALE = "androidx.health.ACTION_SHOW_PERMISSIONS_RATIONALE"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val settings = (application as WorkoutsApp).settings
        DebugHooks.onCreate(this)
        // Health Connect asks the app to explain itself: open straight on the body page.
        val startOnBody = intent?.action == HEALTH_RATIONALE || intent?.action == "android.intent.action.VIEW_PERMISSION_USAGE"
        setContent {
            val mode by settings.theme.collectAsStateWithLifecycle()
            WorkoutsTheme(mode) { AppNav(startOnBody) }
        }
    }
}
