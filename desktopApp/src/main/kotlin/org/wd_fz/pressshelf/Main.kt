package org.wd_fz.pressshelf

import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.wd_fz.pressshelf.ui.PressShelf
import java.awt.Desktop
import java.awt.Dimension
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.net.URI
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import javax.swing.JOptionPane

private fun libraryPath(): String {
    val home = System.getenv("LOCALAPPDATA") ?: System.getProperty("user.home")
    val dir = File(home, "PressShelf")
    dir.mkdirs()
    return File(dir, "library.db").absolutePath
}

fun main(args: Array<String>) {
    if (args.firstOrNull() == "--verify-installation") {
        require(args.size <= 2)
        val samples = runBlocking { verifyInstallation() }
        if (args.size == 2) {
            val folder = Files.createDirectory(File(args[1]).toPath())
            for ((name, bytes) in samples) Files.write(folder.resolve(name), bytes, StandardOpenOption.CREATE_NEW)
        }
        return
    }
    openWindow()
}

private fun openWindow() = application {
    val scope = rememberCoroutineScope()
    val shelf = remember {
        Workspace(scope, libraryPath()).also { workspace ->
            scope.coroutineContext[Job]?.invokeOnCompletion { workspace.close() }
        }
    }
    Window(
        title = "PressShelf",
        state = rememberWindowState(width = 1230.dp, height = 820.dp),
        onCloseRequest = {
            scope.launch {
                try {
                    shelf.flush()
                    exitApplication()
                } catch (_: Exception) {
                    shelf.notify("Save failed. Check free space before closing the window.", true)
                }
            }
        },
    ) {
        window.minimumSize = Dimension(925, 605)
        window.iconImage = remember { javax.imageio.ImageIO.read(DesktopFiles::class.java.getResource("/press-shelf.png")) }
        val actions = remember(window) { DesktopFiles(window, scope, shelf).actions }
        PressShelf(shelf, actions, desktop = true)
    }
}

private class DesktopFiles(
    private val window: Frame,
    private val scope: CoroutineScope,
    private val shelf: Workspace,
) {
    val actions = DeviceActions(::open, ::importFile, ::export, ::saveWorksheet)

    private fun open(url: String) {
        scope.launch {
            try {
                withContext(Dispatchers.IO) { Desktop.getDesktop().browse(URI(url)) }
            } catch (_: Exception) {
                shelf.notify("Could not open the link. Check your default browser.", true)
            }
        }
    }

    private fun choose(title: String, mode: Int, suggested: String): File? {
        val dialog = FileDialog(window, title, mode)
        return try {
            dialog.file = suggested
            dialog.isVisible = true
            dialog.file?.let { File(dialog.directory, it) }
        } finally {
            dialog.dispose()
        }
    }

    private fun importFile(draftId: String) {
        scope.launch {
            try {
                val selected = choose("Import plain text", FileDialog.LOAD, "*.txt") ?: return@launch
                if (!selected.extension.equals("txt", true)) throw UserError("Choose a TXT file.")
                val text = withContext(Dispatchers.IO) { selected.inputStream().use(::readPlainText) }
                shelf.appendText(draftId, text)
            } catch (failure: Exception) {
                shelf.notify((failure as? UserError)?.message ?: "Could not read the selected text file.", true)
            }
        }
    }

    private fun export(draft: Handout) = saveFile("Export to DOCX", draft.fileName(), "docx") {
        exportDocx(draft)
    }

    private fun saveWorksheet(text: String) = saveFile("Save pilot worksheet", "PressShelf pilot.txt", "txt") {
        text.encodeToByteArray()
    }

    private fun saveFile(title: String, name: String, extension: String, bytes: () -> ByteArray) {
        scope.launch {
            try {
                val selected = choose(title, FileDialog.SAVE, name) ?: return@launch
                val file = if (selected.extension.equals(extension, true)) selected else File("${selected.path}.$extension")
                // A suffix added after the native dialog may identify a different, existing file.
                if (file != selected && file.exists() && JOptionPane.showConfirmDialog(
                        window, "Replace ${file.name}?", title, JOptionPane.YES_NO_OPTION
                    ) != JOptionPane.YES_OPTION) return@launch
                withContext(Dispatchers.IO) {
                    val data = bytes()
                    val temp = Files.createTempFile(file.parentFile.toPath(), "press-shelf-", ".tmp")
                    try {
                        Files.write(temp, data)
                        Files.move(temp, file.toPath(), StandardCopyOption.REPLACE_EXISTING)
                    } finally {
                        Files.deleteIfExists(temp)
                    }
                }
                shelf.notify("Exported ${file.name}")
            } catch (_: Exception) {
                shelf.notify("Could not save the document. Close it in other apps or choose a different folder.", true)
            }
        }
    }
}
