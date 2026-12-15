package com.discogsimporter.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.discogsimporter.DiscogsImporterApplication
import com.discogsimporter.feature.home.HomeScreen
import com.discogsimporter.feature.home.HomeViewModel

@Composable
fun DiscogsImporterApp() {
    val application = LocalContext.current.applicationContext as DiscogsImporterApplication
    val model: HomeViewModel = viewModel(
        factory = viewModelFactory { initializer { HomeViewModel(application.sessions) } },
    )
    val state by model.state.collectAsStateWithLifecycle()
    HomeScreen(state = state, model = model)
}
