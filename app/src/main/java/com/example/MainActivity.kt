package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.ViewModelProvider
import com.example.core.NexaAppContainer
import com.example.ui.NexaApp
import com.example.ui.NexaViewModel
import com.example.ui.theme.NexaAiTheme

class MainActivity : ComponentActivity() {
    private lateinit var appContainer: NexaAppContainer
    private lateinit var viewModel: NexaViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        appContainer = NexaAppContainer(applicationContext)
        viewModel = ViewModelProvider(this, NexaViewModel.Factory(appContainer))[NexaViewModel::class.java]

        setContent {
            NexaAiTheme {
                NexaApp(viewModel = viewModel)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        appContainer.permissionManager.refresh()
        appContainer.deviceMonitor.refreshNow()
    }

    override fun onDestroy() {
        appContainer.release()
        super.onDestroy()
    }
}
