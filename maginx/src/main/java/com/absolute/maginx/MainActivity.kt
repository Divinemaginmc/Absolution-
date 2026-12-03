package com.absolute.maginx

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.absolute.maginx.ui.MxApp
import com.absolute.maginx.ui.MxTheme

class MainActivity : ComponentActivity() {
    private val vm: MxViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)
        setContent { MxTheme { MxApp(vm) } }
    }

    override fun onStop() {
        super.onStop()
        vm.speaker.stop()
    }
}
