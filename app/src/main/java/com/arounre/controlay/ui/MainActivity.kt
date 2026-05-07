package com.arounre.controlay.ui

import android.annotation.SuppressLint
import android.os.Bundle
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.arounre.controlay.ui.components.ControllerRelayScreen
import com.arounre.controlay.ui.components.SystemUiEffect
import com.arounre.controlay.ui.theme.ControllerRelayAppTheme
import kotlinx.coroutines.flow.map

class MainActivity : ComponentActivity() {
    private val viewModel: ControllerViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge()

        setContent {
            ControllerRelayAppTheme {
                val isDimModeActive by remember {
                    viewModel.uiState.map { it.isDimModeActive }
                }.collectAsState(initial = false)

                SystemUiEffect(isDimModeActive = isDimModeActive)

                Surface(modifier = Modifier.fillMaxSize()) {
                    ControllerRelayScreen(viewModel = viewModel)
                }
            }
        }
    }

    @SuppressLint("RestrictedApi")
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (viewModel.handleKeyEvent(event)) {
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        if (viewModel.handleMotionEvent(event)) {
            return true
        }
        return super.dispatchGenericMotionEvent(event)
    }
}