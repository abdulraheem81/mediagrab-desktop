package com.transcode.app

import java.awt.Desktop
import java.awt.FileDialog
import java.awt.Frame
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.io.File
import java.util.Properties
import javax.swing.JFileChooser

/** Everything that differs between Windows, macOS and Linux lives here. */
object Platform {

    enum class Os { WINDOWS, MAC, LINUX }

    val os: Os = System.getProperty("os.name").orEmpty().lowercase().let {
        when {
            it.contains("win") -> Os.WINDOWS
            it.contains("mac") || it.contains("darwin") -> Os.MAC
            else -> Os.LINUX
        }
    }

    /** True on ARM64 (Apple Silicon, Snapdragon laptops, Raspberry Pi…). */
    val isArm: Boolean = System.getProperty("os.arch").orEmpty().lowercase()
        .let { it == "aarch64" || it == "arm64" }

    val exe: String = if (os == Os.WINDOWS) ".exe" else ""

    private val home = File(System.getProperty("user.home"))

    /** Where the engine binaries, history and settings live. */
    val dataDir: File by lazy {
        val dir = when (os) {
            Os.WINDOWS -> File(System.getenv("LOCALAPPDATA") ?: "$home\\AppData\\Local", "MediaGrab")
            Os.MAC -> File(home, "Library/Application Support/MediaGrab")
            Os.LINUX -> File(System.getenv("XDG_DATA_HOME")?.takeIf { it.isNotBlank() } ?: "$home/.local/share", "mediagrab")
        }
        dir.apply { mkdirs() }
    }

    private fun linuxUserDir(kind: String): File? = runCatching {
        val p = ProcessBuilder("xdg-user-dir", kind).redirectErrorStream(true).start()
        val out = p.inputStream.bufferedReader().readText().trim()
        p.waitFor()
        out.takeIf { it.isNotEmpty() && it != home.path }?.let(::File)
    }.getOrNull()

    private val defaultVideoRoot: File by lazy {
        when (os) {
            Os.MAC -> File(home, "Movies")
            Os.LINUX -> linuxUserDir("VIDEOS") ?: File(home, "Videos")
            Os.WINDOWS -> File(home, "Videos")
        }
    }

    private val defaultMusicRoot: File by lazy {
        if (os == Os.LINUX) linuxUserDir("MUSIC") ?: File(home, "Music") else File(home, "Music")
    }

    /** Folder for a finished file. A custom folder (from the menu) holds both MP4 and MP3. */
    fun outputDir(audio: Boolean): File {
        val custom = Settings.folder?.let(::File)
        val dir = custom ?: File(if (audio) defaultMusicRoot else defaultVideoRoot, "MediaGrab")
        return dir.apply { mkdirs() }
    }

    fun outputLabel(audio: Boolean): String =
        Settings.folder ?: File(if (audio) defaultMusicRoot else defaultVideoRoot, "MediaGrab").path

    /** Extra places to look for ffmpeg/deno, since apps started from Finder get a bare PATH. */
    private val extraBinDirs = when (os) {
        Os.MAC -> listOf("/opt/homebrew/bin", "/usr/local/bin", "/opt/local/bin")
        Os.LINUX -> listOf("/usr/local/bin", "/usr/bin", "/snap/bin", "$home/.deno/bin")
        Os.WINDOWS -> listOf("$home\\.deno\\bin")
    }

    /** Finds an executable on PATH (plus the usual install spots), or null. */
    fun which(name: String): File? {
        val dirs = System.getenv("PATH").orEmpty().split(File.pathSeparator) + extraBinDirs
        return dirs.asSequence()
            .filter { it.isNotBlank() }
            .map { File(it, name + exe) }
            .firstOrNull { it.isFile && it.canExecute() }
    }

    // ---- Opening files ----------------------------------------------------------------

    private fun run(vararg cmd: String): Boolean = runCatching {
        ProcessBuilder(*cmd).redirectErrorStream(true).start()
        true
    }.getOrDefault(false)

    /** Opens a file or folder in its default app. */
    fun open(file: File): Boolean = when (os) {
        Os.MAC -> run("open", file.absolutePath)
        Os.LINUX -> run("xdg-open", file.absolutePath) || desktopOpen(file)
        Os.WINDOWS -> desktopOpen(file) || run("explorer.exe", file.absolutePath)
    }

    /** Opens the containing folder with the file selected (where the OS supports that). */
    fun reveal(file: File): Boolean = when (os) {
        Os.MAC -> run("open", "-R", file.absolutePath)
        Os.WINDOWS -> run("explorer.exe", "/select,", file.absolutePath)
        // Most Linux file managers (Nautilus, Dolphin, Nemo, Thunar) implement this D-Bus call;
        // otherwise just open the folder.
        Os.LINUX -> runAndWait(
            "dbus-send", "--session", "--print-reply", "--dest=org.freedesktop.FileManager1",
            "/org/freedesktop/FileManager1", "org.freedesktop.FileManager1.ShowItems",
            "array:string:${file.toURI()}", "string:",
        ) || open(file.parentFile)
    }

    private fun runAndWait(vararg cmd: String): Boolean = runCatching {
        val p = ProcessBuilder(*cmd).redirectErrorStream(true).start()
        p.inputStream.readBytes()
        p.waitFor() == 0
    }.getOrDefault(false)

    private fun desktopOpen(file: File): Boolean = runCatching {
        if (!Desktop.isDesktopSupported() || !Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) return false
        Desktop.getDesktop().open(file)
        true
    }.getOrDefault(false)

    /** Reads plain text from the system clipboard, or null. */
    fun clipboardText(): String? = runCatching {
        Toolkit.getDefaultToolkit().systemClipboard.getData(DataFlavor.stringFlavor) as? String
    }.getOrNull()

    /** Native-looking folder picker. Must be called on the UI thread. */
    fun chooseFolder(title: String, start: File?): File? {
        if (os == Os.MAC) {
            System.setProperty("apple.awt.fileDialogForDirectories", "true")
            try {
                val dialog = FileDialog(null as Frame?, title, FileDialog.LOAD)
                start?.let { dialog.directory = it.absolutePath }
                dialog.isVisible = true
                val dir = dialog.directory ?: return null
                val name = dialog.file ?: return null
                return File(dir, name)
            } finally {
                System.setProperty("apple.awt.fileDialogForDirectories", "false")
            }
        }
        val chooser = JFileChooser(start).apply {
            dialogTitle = title
            fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
            isAcceptAllFileFilterUsed = false
        }
        return if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) chooser.selectedFile else null
    }
}

/** Tiny key/value settings file next to the history. */
object Settings {
    private val file get() = File(Platform.dataDir, "settings.properties")
    private val props = Properties().apply {
        runCatching { file.inputStream().use { load(it) } }
    }

    @Synchronized
    private fun save() {
        runCatching { file.outputStream().use { props.store(it, "MediaGrab") } }
    }

    var folder: String?
        get() = props.getProperty("folder")?.takeIf { it.isNotBlank() }
        set(value) {
            if (value == null) props.remove("folder") else props.setProperty("folder", value)
            save()
        }

    var lastEngineUpdate: Long
        get() = props.getProperty("lastEngineUpdate")?.toLongOrNull() ?: 0L
        set(value) {
            props.setProperty("lastEngineUpdate", value.toString())
            save()
        }
}
