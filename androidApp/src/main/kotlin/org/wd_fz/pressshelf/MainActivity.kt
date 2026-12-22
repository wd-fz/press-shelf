package org.wd_fz.pressshelf

import android.app.Application
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.wd_fz.pressshelf.ui.PressShelf
import java.io.File

private const val DOCX = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"

class ShelfModel(application: Application) : AndroidViewModel(application) {
    val shelf = Workspace(viewModelScope, File(application.noBackupFilesDir, "library.db").absolutePath)
    var pendingExport: Handout? = null
    var pendingWorksheet: String? = null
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
            shelf.notify("Reopen your draft to export the document again.", true)
            return
        }
        write(uri, "DOCX exported.") { exportDocx(draft) }
    }

    fun saveWorksheet(uri: Uri?) {
        val text = pendingWorksheet
        pendingWorksheet = null
        if (uri == null) return
        if (text == null) {
            shelf.notify("Return to Sources to save the pilot worksheet again.", true)
            return
        }
        write(uri, "Pilot worksheet saved.") { text.encodeToByteArray() }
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

    private val worksheet = registerForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) {
        model.saveWorksheet(it)
    }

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
            saveWorksheet = { text ->
                model.pendingWorksheet = text
                try {
                    worksheet.launch("PressShelf pilot.txt")
                } catch (_: ActivityNotFoundException) {
                    model.pendingWorksheet = null
                    shelf.notify("The system document picker is unavailable.", true)
                }
            },
        )
        setContent {
            val predictive = Build.VERSION.SDK_INT >= 34 && shelf.theme.enablePredictiveBack
            var progress by remember { mutableFloatStateOf(0f) }
            BackHandler(shelf.canGoBack && !predictive) { shelf.back() }
            PredictiveBackHandler(shelf.canGoBack && predictive) { events ->
                try {
                    events.collect { progress = it.progress }
                    shelf.back()
                } finally {
                    progress = 0f
                }
            }
            val page = if (predictive && shelf.canGoBack) Modifier.graphicsLayer {
                translationX = 48.dp.toPx() * progress
                scaleX = 1f - progress * 0.08f
                scaleY = scaleX
                alpha = 1f - progress * 0.3f
            } else Modifier
            PressShelf(shelf, actions, desktop = false, pageModifier = page)
        }
    }

    override fun onStop() {
        super.onStop()
        if (model.shelf.dirty) model.shelf.saveNow()
    }
}
