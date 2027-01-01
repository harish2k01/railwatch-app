package dev.railwatch.app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.railwatch.app.data.AppModel
import dev.railwatch.app.ui.components.Grouped
import dev.railwatch.app.ui.components.RowDivider
import dev.railwatch.app.ui.theme.Rw
import dev.railwatch.shared.domain.Planner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Save everything (trips, routines, time off, settings and ticket PDFs) to one file, or restore from one. */
@Composable
fun ExportPage(model: AppModel, info: (String) -> Unit) {
    var busy by remember { mutableStateOf(false) }
    val restore = rememberRestore(model, info) { busy = it }
    val export = rememberExport(model, info) { busy = it }
    Column {
        Text("One file holds everything: ${contents(model.planner)}, your time off, checklists and settings. Keep it somewhere private, and restore it on a new phone.",
            style = MaterialTheme.typography.bodyMedium, color = Rw.colors.muted, modifier = Modifier.padding(start = 4.dp, bottom = 12.dp))
        Grouped {
            ListRow(if (busy) "Working…" else "Export", "Save everything to a file you choose") { if (!busy) export() }
            RowDivider()
            ListRow("Restore", "Replaces everything here with the file's contents") { if (!busy) restore() }
        }
    }
}

/** "12 trips, 2 routines and 5 ticket PDFs". */
private fun contents(p: Planner): String {
    fun n(count: Int, one: String) = "$count $one${if (count == 1) "" else "s"}"
    return "${n(p.journeys.size, "trip")}, ${n(p.rules.size, "routine")} and ${n(p.journeys.sumOf { it.attachments?.size ?: 0 }, "ticket PDF")}"
}

/** Asks where to save the file, then writes everything to it. Returns the action that starts it. */
@Composable
private fun rememberExport(model: AppModel, info: (String) -> Unit, working: (Boolean) -> Unit = {}): () -> Unit {
    val context = LocalContext.current; val scope = rememberCoroutineScope()
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        working(true)
        scope.launch {
            val msg = runCatching {
                withContext(Dispatchers.IO) { context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(model.exportJson().encodeToByteArray()) } }
                "Exported."
            }.getOrElse { "Couldn't save the file." }
            working(false); info(msg)
        }
    }
    return { save.launch("railwatch-${model.today}.json") }
}

/** Picks an exported file, checks it, and asks before replacing everything. Returns the action that starts it. */
@Composable
fun rememberRestore(model: AppModel, info: (String) -> Unit, working: (Boolean) -> Unit = {}): () -> Unit {
    val context = LocalContext.current; val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf<Pair<Planner, List<Pair<String, ByteArray>>>?>(null) }
    var busy by remember { mutableStateOf(false) }
    fun busy(v: Boolean) { busy = v; working(v) }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        busy(true)
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val text = context.contentResolver.openInputStream(uri)!!.use { s ->
                        val bytes = s.readBytes(); if (bytes.size > dev.railwatch.shared.domain.MAX_EXPORT_BYTES) error("That file is over 80 MB."); bytes.decodeToString()
                    }
                    model.readExport(text)
                }
            }.onSuccess { pending = it }.onFailure { info(it.message ?: "Couldn't read that file.") }
            busy(false)
        }
    }

    val export = rememberExport(model, info, ::busy)
    pending?.let { b ->
        AlertDialog(onDismissRequest = { pending = null }, containerColor = Rw.colors.surface,
            title = { Text("Replace Everything?", color = Rw.colors.text) },
            text = { Text("In the file: ${contents(b.first)}.\n\nHere now: ${contents(model.planner)}. These will be replaced, so export them first if you may want them back.", color = Rw.colors.text) },
            confirmButton = { TextButton({
                info(runCatching { model.restore(b) }.fold({ "Restored." }, { "Couldn't restore. Nothing was changed." })); pending = null
            }, enabled = !busy) { Text("Replace") } },
            dismissButton = { Row { TextButton({ pending = null }) { Text("Cancel") }; TextButton({ export() }, enabled = !busy) { Text("Export First") } } })
    }
    return { open.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }
}