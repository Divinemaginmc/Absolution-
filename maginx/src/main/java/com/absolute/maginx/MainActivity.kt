package com.absolute.maginx

import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.absolute.maginx.data.MxAppCheckInit
import com.absolute.maginx.ui.MxApp
import com.absolute.maginx.ui.MxTheme
import java.io.File
import java.util.Date

class MainActivity : ComponentActivity() {
    private val vm: MxViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        CrashLog.install(filesDir)
        MxAppCheckInit.configure(this, intent)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)
        setContent { MxTheme { MxApp(vm) } }
    }

    override fun onStart() {
        super.onStart()
        vm.onForeground(true)
    }

    override fun onStop() {
        super.onStop()
        vm.speaker.stop()
        vm.onForeground(false)
    }
}

/** Writes the last crash to files/crash.txt; Settings shows it once so it can be copied and sent to the developer. */
class CrashLog private constructor(
    private val dir: File,
    private val next: Thread.UncaughtExceptionHandler?
) : Thread.UncaughtExceptionHandler {

    override fun uncaughtException(t: Thread, e: Throwable) {
        runCatching {
            File(dir, "crash.txt").writeText(
                "${BuildConfig.MX_LABEL}\n${Date()}\nAndroid ${Build.VERSION.RELEASE} · ${Build.MANUFACTURER} ${Build.MODEL}\n" +
                    "Thread: ${t.name}\n\n" + e.stackTraceToString().take(8000)
            )
        }
        next?.uncaughtException(t, e)
    }

    companion object {
        fun install(dir: File) {
            val current = Thread.getDefaultUncaughtExceptionHandler()
            if (current is CrashLog) return
            Thread.setDefaultUncaughtExceptionHandler(CrashLog(dir, current))
        }
    }
}
