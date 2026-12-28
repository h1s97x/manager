package com.zenkit.manager

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.zenkit.manager.ui.ManagerApp
import com.zenkit.manager.ui.ManagerViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: ManagerViewModel by viewModels {
        ManagerViewModel.factory((application as ManagerApplication).container)
    }

    private var skipFirstResume = true

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            ManagerApp(viewModel = viewModel)
        }
    }

    override fun onResume() {
        super.onResume()
        if (skipFirstResume) {
            skipFirstResume = false
        } else {
            viewModel.onResume()
        }
    }
}
