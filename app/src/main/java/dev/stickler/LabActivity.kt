package dev.stickler

import android.content.Intent
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.os.Bundle
import android.widget.ImageView
import androidx.activity.ComponentActivity
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import dev.stickler.media.*
import kotlinx.coroutines.*

class LabActivity : ComponentActivity() {
    private val store by lazy { Packs(applicationContext) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { Surface { Lab() } } }
    }

    @Composable
    private fun Lab() {
        var packs by remember { mutableStateOf(store.all()) }
        var status by remember { mutableStateOf("Local packs • installation requires WhatsApp") }
        var busy by remember { mutableStateOf(false) }
        var start by remember { mutableStateOf("0") }
        var length by remember { mutableStateOf("3000") }
        var pending by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }
        val scope = rememberCoroutineScope()
        fun runJob(job: () -> String) {
            if (busy) return
            busy = true
            scope.launch {
                try {
                    status = withContext(Dispatchers.IO) { job() }
                } catch (e: Exception) {
                    status = e.message ?: e.javaClass.simpleName
                } finally {
                    packs = store.all()
                    busy = false
                }
            }
        }
        fun confirm(message: String, action: () -> Unit) {
            pending = message to action
        }
        fun add(motion: Boolean, convert: () -> Output) {
            val id = if (motion) "motion" else "still"
            val first = packs.none { it.id == id }
            val save = {
                runJob {
                    val result = convert()
                    store.edit(id, result, consent = first)
                    "Saved locally • ${result.bytes.size} bytes • ${result.frames} frames • ${result.durationMs} ms"
                }
            }
            if (first)
                confirm(
                    "WhatsApp requires 3 stickers. Add 2 temporary stickers until you add more?",
                    save,
                )
            else save()
        }
        val pick =
            rememberLauncherForActivityResult(GetContent()) { uri ->
                if (uri != null) add(false) { photo(applicationContext, uri) }
            }
        val clip =
            rememberLauncherForActivityResult(GetContent()) { uri ->
                if (uri != null)
                    add(true) { video(applicationContext, uri, start.toLong(), length.toInt()) }
            }
        val install =
            rememberLauncherForActivityResult(StartActivityForResult()) {
                status =
                    if (it.resultCode == RESULT_OK) "WhatsApp accepted the pack. Check the tray."
                    else
                        it.data?.getStringExtra("validation_error")
                            ?: "Installation cancelled or rejected"
            }
        pending?.let { (message, action) ->
            AlertDialog(
                onDismissRequest = { pending = null },
                text = { Text(message) },
                confirmButton = {
                    TextButton({
                        pending = null
                        action()
                    }) {
                        Text("Continue")
                    }
                },
                dismissButton = { TextButton({ pending = null }) { Text("Cancel") } },
            )
        }
        LazyColumn(
            Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text("Stickler Lab", style = MaterialTheme.typography.headlineLarge)
                Text(if (busy) "Working…" else status)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button({ pick.launch("image/*") }, enabled = !busy) { Text("Photo") }
                    Button({ clip.launch("video/*") }, enabled = !busy) { Text("Video") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        start,
                        { start = it.filter(Char::isDigit) },
                        Modifier.weight(1f),
                        label = { Text("Start (ms)") },
                    )
                    OutlinedTextField(
                        length,
                        { length = it.filter(Char::isDigit) },
                        Modifier.weight(1f),
                        label = { Text("Length (ms)") },
                    )
                }
                Row {
                    for (motion in listOf(false, true)) {
                        val number =
                            (packs
                                .find { it.animated == motion && !it.id.startsWith("test") }
                                ?.personal
                                ?.size ?: 0) + 1
                        TextButton({ add(motion) { sample(number, motion) } }, enabled = !busy) {
                            Text(if (motion) "+ Loop" else "+ Still")
                        }
                    }
                }
                Text(
                    if (packs.size == 1) "1 exposed pack" else "${packs.size} exposed packs",
                    style = MaterialTheme.typography.titleLarge,
                )
                Row {
                    for (count in 10..11) {
                        TextButton(
                            {
                                confirm("Generate numbered test packs up to $count packs?") {
                                    runJob {
                                        store.fillTo(count)
                                        "Test packs ready"
                                    }
                                }
                            },
                            enabled =
                                !busy && (if (count == 10) packs.size < 10 else packs.size == 10),
                        ) {
                            Text("Fill to $count")
                        }
                    }
                }
            }
            items(packs, key = { it.id }) { pack ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text(pack.name, style = MaterialTheme.typography.titleMedium)
                        Text(
                            "${pack.personal.size} personal • ${pack.missing} temporary • v${pack.version}"
                        )
                        LazyRow {
                            items(pack.assets, key = { it }) { name ->
                                AndroidView(
                                    factory = { context ->
                                        ImageView(context).apply {
                                            val image =
                                                runCatching {
                                                        ImageDecoder.decodeDrawable(
                                                            ImageDecoder.createSource(
                                                                store.file(pack.id, name)
                                                            )
                                                        )
                                                    }
                                                    .getOrNull()
                                            setImageDrawable(image)
                                            (image as? AnimatedImageDrawable)?.start()
                                        }
                                    },
                                    modifier = Modifier.size(92.dp),
                                )
                            }
                        }
                        Button(
                            {
                                val intent =
                                    Intent("com.whatsapp.intent.action.ENABLE_STICKER_PACK")
                                        .setPackage("com.whatsapp")
                                        .putExtra("sticker_pack_id", pack.id)
                                        .putExtra("sticker_pack_authority", store.authority)
                                        .putExtra("sticker_pack_name", pack.name)
                                if (intent.resolveActivity(packageManager) != null)
                                    install.launch(intent)
                                else status = "WhatsApp unavailable"
                            },
                            enabled = !busy,
                        ) {
                            Text("Add to WhatsApp")
                        }
                        Row {
                            TextButton(
                                {
                                    val remove = {
                                        runJob {
                                            store.edit(pack.id, consent = true)
                                            "Removed last sticker"
                                        }
                                    }
                                    if (pack.personal.size <= 3)
                                        confirm(
                                            "WhatsApp needs 3 stickers. Replace this one with a temporary sticker?",
                                            remove,
                                        )
                                    else remove()
                                },
                                enabled = !busy && pack.personal.size > 1,
                            ) {
                                Text("Remove last")
                            }
                            TextButton(
                                {
                                    confirm("Delete ${pack.name} and its local stickers?") {
                                        runJob {
                                            store.edit(pack.id, removeAll = true)
                                            "Deleted locally"
                                        }
                                    }
                                },
                                enabled = !busy,
                            ) {
                                Text("Delete pack")
                            }
                        }
                    }
                }
            }
        }
    }
}
