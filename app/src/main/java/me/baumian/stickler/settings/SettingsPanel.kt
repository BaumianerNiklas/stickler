package me.baumian.stickler.settings

import android.net.Uri
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import me.baumian.stickler.backup.*
import me.baumian.stickler.design.*
import me.baumian.stickler.library.Pack
import me.baumian.stickler.stickler
import java.io.File
import kotlinx.coroutines.*

@Composable
fun SettingsPanel(packs: List<Pack>, close: () -> Unit) {
    val app = LocalContext.current.stickler
    val values by app.settings.values.collectAsState(PreferencesSnapshot())
    val scope = rememberCoroutineScope()
    var choice by rememberSaveable { mutableStateOf<Uri?>(null) }
    var replace by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var storage by remember { mutableStateOf("") }
    LaunchedEffect(busy, packs) {
        storage =
            withContext(Dispatchers.IO) {
                fun size(dir: File) =
                    Formatter.formatShortFileSize(
                        app,
                        dir.walkTopDown().filter { it.isFile }.sumOf { it.length() },
                    )
                val count = packs.sumOf { it.personal.size }
                "$count ${if(count==1) "sticker" else "stickers"} in ${packs.size} ${if(packs.size==1) "pack" else "packs"}\n${size(app.filesDir)} in files · ${size(app.cacheDir)} in cache"
            }
    }
    fun run(job: suspend () -> String) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                message = withContext(Dispatchers.IO) { job() }
            } catch (e: Exception) {
                message =
                    if (e is java.io.IOException)
                        "Could not read or write this file. Check free space and access."
                    else "This backup is invalid or unsupported."
            } finally {
                busy = false
            }
        }
    }
    fun save(next: PreferencesSnapshot) {
        scope.launch {
            try {
                app.settings.save(next)
            } catch (e: java.io.IOException) {
                message = "Could not save settings. Check free space."
            }
        }
    }
    val backup =
        rememberLauncherForActivityResult(CreateDocument("application/zip")) { uri ->
            if (uri != null)
                run {
                    requireNotNull(app.contentResolver.openOutputStream(uri, "wt")).use {
                        Backup(app).write(it)
                    }
                    "Backup saved"
                }
        }
    val restore = rememberLauncherForActivityResult(OpenDocument()) { choice = it }
    fun apply(mode: RestoreMode) {
        val uri = choice ?: return
        choice = null
        replace = false
        run {
            val count =
                requireNotNull(app.contentResolver.openInputStream(uri)).use {
                    Backup(app).restore(it, mode)
                }
            if (count == 0 && mode == RestoreMode.MERGE) "Merge complete. No new stickers."
            else "Restored $count ${if(count==1) "sticker" else "stickers"}"
        }
    }
    Dialog(
        onDismissRequest = { if (!busy) close() },
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnBackPress = !busy),
    ) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding().padding(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Settings",
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.headlineMedium,
                    )
                    TextButton(close, enabled = !busy) { Text("Done") }
                }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                else if (message.isNotEmpty())
                    Text(message, color = MaterialTheme.colorScheme.primary)
                Column(
                    Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("Appearance", style = MaterialTheme.typography.titleMedium)
                    Column {
                        Row(
                            Modifier.horizontalScroll(rememberScrollState()),
                            verticalAlignment = Alignment.Bottom,
                        ) {
                            Theme.entries.forEach { option ->
                                PaperTab(
                                    option.name.lowercase().replaceFirstChar { it.uppercase() },
                                    option.ordinal,
                                    values.theme == option,
                                    { save(values.copy(theme = option)) },
                                    Modifier.widthIn(min = 92.dp),
                                )
                            }
                        }
                        HorizontalDivider(
                            thickness = 2.dp,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    if (android.os.Build.VERSION.SDK_INT >= 31)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Use system colors", Modifier.weight(1f))
                            Switch(
                                values.dynamic,
                                { save(values.copy(dynamic = it)) },
                                Modifier.semantics { contentDescription = "Use system colors" },
                            )
                        }
                    HorizontalDivider()
                    Text("WhatsApp", style = MaterialTheme.typography.titleMedium)
                    var publisher by rememberSaveable(values.publisher) {
                        mutableStateOf(values.publisher)
                    }
                    val name = publisher.trim().ifEmpty { DEFAULT_PUBLISHER }
                    OutlinedTextField(
                        value = publisher,
                        onValueChange = { input ->
                            if (input.length <= MAX_PUBLISHER_LENGTH && input.none { it.isISOControl() })
                                publisher = input
                        },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("Sticker publisher") },
                        placeholder = { Text(DEFAULT_PUBLISHER) },
                        supportingText = {
                            Text("People can see this name beside every pack name. Clear it to use Stickler. Existing packs may need an update in WhatsApp.")
                        },
                    )
                    Button(
                        onClick = { save(values.copy(publisher = name)) },
                        enabled = !busy && name != values.publisher,
                    ) { Text("Save publisher") }
                    HorizontalDivider()
                    Text("New stickers", style = MaterialTheme.typography.titleMedium)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Remove photo backgrounds", Modifier.weight(1f))
                        Switch(
                            values.autoCutout,
                            { save(values.copy(autoCutout = it)) },
                            Modifier.semantics { contentDescription = "Remove photo backgrounds" },
                        )
                    }
                    var width by
                        remember(values.outline) { mutableFloatStateOf(values.outline.toFloat()) }
                    Text("White outline · ${width.toInt()} px")
                    ControlledSlider(
                        width,
                        { width = it },
                        modifier =
                            Modifier.semantics { contentDescription = "White outline width" },
                        valueRange = 0f..24f,
                        onValueChangeFinished = { save(values.copy(outline = width.toInt())) },
                    )
                    HorizontalDivider()
                    Text("Storage", style = MaterialTheme.typography.titleMedium)
                    Text(storage)
                    OutlinedButton(
                        {
                            run {
                                check(
                                    app.cacheDir.listFiles().orEmpty().all {
                                        it.deleteRecursively()
                                    }
                                )
                                "Cache cleared"
                            }
                        },
                        enabled = !busy,
                        shape = MaterialTheme.shapes.small,
                    ) {
                        Text("Clear cache")
                    }
                    HorizontalDivider()
                    Text("Your library", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "A ZIP contains stickers, pack details and settings. Anyone with the file can view them."
                    )
                    PeelButton("Save backup", { backup.launch("Stickler.zip") }, enabled = !busy)
                    OutlinedButton(
                        {
                            restore.launch(
                                arrayOf(
                                    "application/zip",
                                    "application/x-zip-compressed",
                                    "application/octet-stream",
                                )
                            )
                        },
                        enabled = !busy,
                        shape = MaterialTheme.shapes.small,
                    ) {
                        Text("Restore backup")
                    }
                }
            }
        }
    }
    if (choice != null)
        AlertDialog(
            onDismissRequest = {
                choice = null
                replace = false
            },
            title = { Text(if (replace) "Replace this library?" else "Restore backup") },
            text = {
                Text(
                    if (replace)
                        "This removes all current local packs and stickers and replaces your settings. WhatsApp may retain installed packs."
                    else
                        "Merge adds missing stickers and skips exact duplicates. Existing stickers and settings are kept."
                )
            },
            confirmButton = {
                TextButton({ apply(if (replace) RestoreMode.REPLACE else RestoreMode.MERGE) }) {
                    Text(if (replace) "Replace everything" else "Merge")
                }
            },
            dismissButton = {
                Row {
                    TextButton({
                        choice = null
                        replace = false
                    }) {
                        Text("Cancel")
                    }
                    if (!replace) TextButton({ replace = true }) { Text("Replace…") }
                }
            },
        )
}
