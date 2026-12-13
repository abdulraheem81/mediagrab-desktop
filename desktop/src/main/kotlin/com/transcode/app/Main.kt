package com.transcode.app

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.transcode.app.engine.DownloadStore
import com.transcode.app.engine.Engine
import com.transcode.app.ui.MainScreen
import com.transcode.app.ui.MainViewModel
import com.transcode.app.ui.MediaGrabTheme
import org.jetbrains.skia.Image
import java.awt.Dimension
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import javax.swing.UIManager

fun main() {
    // Native look for the folder picker on Windows/Linux.
    runCatching { UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName()) }
    // Use the macOS menu bar and app name.
    System.setProperty("apple.awt.application.name", "MediaGrab")

    DownloadStore.init()
    // First launch downloads yt-dlp/ffmpeg/Deno; start right away.
    Engine.start()

    application {
        val vm = remember { MainViewModel() }
        val windowState = rememberWindowState(size = DpSize(600.dp, 860.dp))
        var confirmQuit by remember { mutableStateOf(false) }
        val icon = remember {
            Thread.currentThread().contextClassLoader.getResourceAsStream("icon.png")
                ?.use { BitmapPainter(Image.makeFromEncoded(it.readBytes()).toComposeImageBitmap()) }
        }

        fun quit() {
            vm.cancelAll()
            exitApplication()
        }

        Window(
            onCloseRequest = { if (vm.hasActiveDownloads()) confirmQuit = true else quit() },
            title = "MediaGrab",
            state = windowState,
            icon = icon,
        ) {
            DisposableEffect(window) {
                window.minimumSize = Dimension(460, 560)
                val listener = object : WindowAdapter() {
                    override fun windowGainedFocus(e: WindowEvent?) = vm.onWindowFocused()
                }
                window.addWindowFocusListener(listener)
                onDispose { window.removeWindowFocusListener(listener) }
            }

            MediaGrabTheme {
                MainScreen(vm)
                if (confirmQuit) {
                    AlertDialog(
                        onDismissRequest = { confirmQuit = false },
                        title = { Text("Downloads in progress") },
                        text = { Text("Quitting now cancels them. You can retry them next time.") },
                        confirmButton = { TextButton(onClick = { quit() }) { Text("Quit") } },
                        dismissButton = { TextButton(onClick = { confirmQuit = false }) { Text("Keep downloading") } },
                    )
                }
            }
        }
    }
}
