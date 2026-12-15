package com.discogsimporter

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.discogsimporter.ui.DiscogsImporterApp
import com.discogsimporter.ui.theme.DiscogsImporterTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        enableEdgeToEdge()
        setContent {
            DiscogsImporterTheme {
                DiscogsImporterApp()
            }
        }
    }
}
