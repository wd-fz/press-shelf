package org.wd_fz.pressshelf

import android.app.Application
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.BackEventCompat
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.net.toUri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.wd_fz.pressshelf.ui.PressShelf
import java.io.File

private const val DOCX = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"

class ShelfModel(application: Application) : AndroidViewModel(application) {
    val shelf = Workspace(viewModelScope, File(application.noBackupFilesDir, "library.db").absolutePath)
    var pendingExport: Document? = null
    var pendingBackup: ByteArray? = null
    var importingInto: String? = null

    init {
        viewModelScope.coroutineContext[Job]?.invokeOnCompletion { shelf.close() }
    }

    fun importText(uri: Uri) {
        val id = importingInto
        importingInto = null
        viewModelScope.launch {
            try {
                val text = withContext(Dispatchers.IO) {
                    getApplication<Application>().contentResolver.openInputStream(uri)?.use(::readPlainText)
                        ?: throw UserError("The selected file could not be opened.")
                }
                shelf.appendText(id, text)
            } catch (failure: Exception) {
                shelf.notify((failure as? UserError)?.message ?: "Could not read that text file.", true)
            }
        }
    }

    fun export(uri: Uri?) {
        val draft = pendingExport
        pendingExport = null
        if (uri == null) return
        if (draft == null) {
            shelf.notify("Reopen your article to export the document again.", true)
            return
        }
        write(uri, "DOCX exported.") { exportDocx(draft) }
    }

    fun backup(uri: Uri?) {
        val data = pendingBackup
        pendingBackup = null
        if (uri != null && data != null) write(uri, "Backup saved.") { data }
    }

    fun restore(uri: Uri) {
        viewModelScope.launch {
            try {
                val bytes = withContext(Dispatchers.IO) {
                    getApplication<Application>().contentResolver.openInputStream(uri)?.use(::readBackup)
                        ?: throw UserError("Cannot read backup.")
                }
                shelf.restore(bytes)
            } catch (_: Exception) { shelf.notify("Could not import backup.", true) }
        }
    }

    private fun write(uri: Uri, message: String, bytes: () -> ByteArray) {
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val data = bytes()
                    val output = getApplication<Application>().contentResolver.openOutputStream(uri, "wt")
                        ?: throw UserError("Could not open the destination.")
                    output.use { it.write(data) }
                }
                shelf.notify(message)
            } catch (_: Exception) {
                shelf.notify("Could not save the document. Check the destination and try again.", true)
            }
        }
    }
}

class MainActivity : ComponentActivity() {
    private val model by viewModels<ShelfModel>()
    private val read = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) model.importText(uri) else model.importingInto = null
    }
    private val write = registerForActivityResult(ActivityResultContracts.CreateDocument(DOCX)) { model.export(it) }

    private val backup = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { model.backup(it) }
    private val restore = registerForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(model::restore) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The root Miuix panel draws behind the buttons. On API 26–28 a default
        // navigation scrim would keep its launch color after a manual theme change.
        enableEdgeToEdge(navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT))
        // The theme already sets the button contrast. Avoid a system scrim over the page.
        if (Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
        val shelf = model.shelf
        val actions = DeviceActions(
            openOriginal = { url ->
                try {
                    startActivity(Intent(Intent.ACTION_VIEW, url.toUri()).addCategory(Intent.CATEGORY_BROWSABLE))
                } catch (_: ActivityNotFoundException) {
                    shelf.notify("No browser is available for this link.", true)
                } catch (_: SecurityException) {
                    shelf.notify("Your device does not allow opening this link.", true)
                }
            },
            importText = { draftId ->
                model.importingInto = draftId
                try {
                    read.launch(arrayOf("text/plain"))
                } catch (_: ActivityNotFoundException) {
                    model.importingInto = null
                    shelf.notify("The system document picker is unavailable.", true)
                }
            },
            export = { draft ->
                model.pendingExport = draft
                try {
                    write.launch(draft.fileName())
                } catch (_: ActivityNotFoundException) {
                    model.pendingExport = null
                    shelf.notify("The system document picker is unavailable.", true)
                }
            },
            saveBackup = { data ->
                model.pendingBackup = data
                try { backup.launch("PressShelf.json") } catch (_: ActivityNotFoundException) {
                    model.pendingBackup = null
                    shelf.notify("The system document picker is unavailable.", true)
                }
            },
            importBackup = {
                try { restore.launch(arrayOf("application/json", "text/plain")) }
                catch (_: ActivityNotFoundException) { shelf.notify("No document picker.", true) }
            },
            viewPage = { startActivity(Intent(this, PublisherActivity::class.java).setData(it.toUri())) },
            credential = { value -> withContext(Dispatchers.IO) { credential(value) } },
            scheduling = true,
        )
        setContent {
            val prefs = shelf.prefs
            androidx.compose.runtime.LaunchedEffect(shelf.ready, prefs.background, prefs.online, prefs.interval) {
                if (shelf.ready) syncBackgroundRefresh(shelf)
            }
            val predictive = Build.VERSION.SDK_INT >= 34 && shelf.theme.enablePredictiveBack
            PressShelf(shelf, actions, desktop = false) { motion ->
                BackHandler(shelf.canGoBack && !predictive) { motion.back() }
                PredictiveBackHandler(shelf.canGoBack && predictive) { events ->
                    try {
                        events.collect { motion.drag(it.progress, it.swipeEdge == BackEventCompat.EDGE_RIGHT) }
                        motion.back()
                    } catch (cancelled: CancellationException) {
                        motion.cancel()
                        throw cancelled
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        model.shelf.resume()
    }

    override fun onStop() {
        super.onStop()
        model.shelf.background()
        if (model.shelf.dirty) model.shelf.saveNow()
    }
}
