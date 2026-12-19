package dev.stickler.sharing

import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.os.Bundle
import android.widget.ImageView
import androidx.activity.ComponentActivity
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.activity.viewModels
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import dev.stickler.editor.Editor
import dev.stickler.library.Destination
import dev.stickler.settings.SticklerTheme
import dev.stickler.stickler
import dev.stickler.whatsapp.installIntent
import java.nio.ByteBuffer
import kotlin.math.min

class ShareActivity : ComponentActivity() {
    private val session by viewModels<ShareSession>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        session.start(intent)
        setContent {
            SticklerTheme {
                ShareSheet(session, MaterialTheme.colorScheme.surface.luminance() < .5f)
            }
        }
    }

    @Composable
    private fun ShareSheet(state: ShareSession, dark: Boolean) {
        var editing by remember { mutableStateOf<Item?>(null) }
        editing?.let { item ->
            Editor(
                load = { state.frames(item) },
                initial = item.edit,
                batch = state.items.size > 1,
                close = { editing = null },
            ) { edit, output, batch ->
                state.apply(item, edit, output, batch)
            }
        }
        var warning by remember { mutableStateOf<Destination?>(null) }
        var previewDark by rememberSaveable { mutableStateOf(dark) }
        var launched by rememberSaveable { mutableStateOf(false) }
        val install =
            rememberLauncherForActivityResult(StartActivityForResult()) { result ->
                val id = state.sending
                state.sending = null
                launched = false
                if (result.resultCode == RESULT_OK && id != null) {
                    window.decorView.performHapticFeedback(
                        android.view.HapticFeedbackConstants.VIRTUAL_KEY
                    )
                    state.completed.add(id)
                    if (
                        state.groups.all { it.pack.id in state.completed } &&
                            state.items.none { it.problem != null }
                    )
                        finish()
                    else state.message = "WhatsApp accepted ${state.saved[id]?.name}."
                } else
                    state.message =
                        result.data?.getStringExtra("validation_error")
                            ?: "Saved in Stickler. WhatsApp didn’t confirm the change."
            }
        LaunchedEffect(state.sending) {
            val id = state.sending ?: return@LaunchedEffect
            if (launched) return@LaunchedEffect
            try {
                launched = true
                install.launch(installIntent(stickler.packs.authority, state.saved.getValue(id)))
            } catch (e: android.content.ActivityNotFoundException) {
                launched = false
                state.sending = null
                state.message = "Saved in Stickler. WhatsApp isn’t installed."
            }
        }
        warning?.let { group ->
            val n = if (state.existing(group)) group.pack.missing else group.fillers
            AlertDialog(
                onDismissRequest = { warning = null },
                title = { Text("WhatsApp needs 3 stickers") },
                text = {
                    Text(
                        "Add $n temporary ${if(n==1) "sticker" else "stickers"} to ${group.pack.name}? Stickler will replace them as you add your own."
                    )
                },
                confirmButton = {
                    TextButton({
                        warning = null
                        state.submit(group, true)
                    }) {
                        Text("Add temporary stickers")
                    }
                },
                dismissButton = { TextButton({ warning = null }) { Text("Cancel") } },
            )
        }
        val largeText = androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.6f
        val ready = !state.working && state.sending == null
        val editable = ready && state.saved.isEmpty()
        Box(
            Modifier.fillMaxSize().safeDrawingPadding(),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Surface(
                Modifier.widthIn(max = 600.dp).fillMaxWidth(),
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            ) {
                LazyColumn(
                    contentPadding = PaddingValues(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item {
                        if (largeText) Text("Stickler", style = MaterialTheme.typography.titleLarge)
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (!largeText)
                                Text(
                                    "Stickler",
                                    Modifier.weight(1f),
                                    style = MaterialTheme.typography.headlineSmall,
                                )
                            TextButton({ previewDark = !previewDark }) {
                                Text(if (previewDark) "Light preview" else "Dark preview")
                            }
                            TextButton({ finish() }) {
                                Text(if (state.saved.isEmpty()) "Cancel" else "Done")
                            }
                        }
                    }
                    if (state.working)
                        item {
                            val count =
                                state.items.count { it.result != null || it.problem != null }
                            Text(
                                if (count == state.items.size) "Saving…"
                                else "Converting ${count+1} of ${state.items.size}…"
                            )
                            LinearProgressIndicator(Modifier.fillMaxWidth())
                        }
                    items(state.items, key = { it.index }) { item ->
                        Column {
                            Preview(item, previewDark, state.items.size == 1)
                            if (state.duplicate(item)) Text("Already included • no extra copy")
                            if (editable && state.items.size == 1)
                                state.original(item)?.let { original ->
                                    TextButton({
                                        startActivity(
                                            android.content
                                                .Intent(
                                                    this@ShareActivity,
                                                    dev.stickler.LabActivity::class.java,
                                                )
                                                .putExtra("moveSticker", original.filename)
                                        )
                                        finish()
                                    }) {
                                        Text("Move existing sticker")
                                    }
                                }
                            if (editable && item.result != null)
                                TextButton({ editing = item }) { Text("Edit") }
                            if (item.selection != null && editable)
                                Trim(item) { state.retry(item, it) }
                            item.problem?.let {
                                Text(it, color = MaterialTheme.colorScheme.error)
                                if (editable) TextButton({ state.retry(item) }) { Text("Retry") }
                            }
                            if (editable && state.items.size > 1)
                                TextButton({ state.remove(item) }) { Text("Remove") }
                        }
                    }
                    state.message?.let { item { Text(it) } }
                    if (
                        !state.working &&
                            state.items.any { it.problem != null } &&
                            state.items.size > 1
                    )
                        item { Text("Retry or remove failed items before saving.") }
                    else if (!state.working)
                        items(state.groups) { group ->
                            val id = group.pack.id
                            val saved = id in state.saved
                            val exists = state.existing(group)
                            val done = id in state.completed
                            val count = group.items.size
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        group.pack.name,
                                        Modifier.weight(1f),
                                        style = MaterialTheme.typography.titleMedium,
                                    )
                                    if (editable && !exists) {
                                        var menu by remember { mutableStateOf(false) }
                                        val options = state.options(group)
                                        if (options.isNotEmpty() || !group.pack.automatic)
                                            Box {
                                                TextButton({ menu = true }) { Text("Change pack") }
                                                DropdownMenu(menu, { menu = false }) {
                                                    DropdownMenuItem(
                                                        { Text("Automatic") },
                                                        {
                                                            menu = false
                                                            state.choose(group, null)
                                                        },
                                                    )
                                                    options.forEach { pack ->
                                                        DropdownMenuItem(
                                                            {
                                                                Text(
                                                                    if (
                                                                        pack.personal.size + count >
                                                                            30
                                                                    )
                                                                        "Start another pack for ${pack.name}"
                                                                    else pack.name
                                                                )
                                                            },
                                                            {
                                                                menu = false
                                                                state.choose(group, pack)
                                                            },
                                                        )
                                                    }
                                                }
                                            }
                                    }
                                }
                                Text(
                                    when {
                                        done -> "Done"
                                        exists -> "Already saved in this pack"
                                        saved -> "Saved locally"
                                        else ->
                                            "$count new ${if(count==1) "sticker" else "stickers"}"
                                    }
                                )
                                if (!done && !saved && !exists && !group.pack.published)
                                    TextButton(
                                        { state.submit(group, false, true) },
                                        enabled = ready,
                                    ) {
                                        Text("Save in Stickler only")
                                    }
                                if (!done)
                                    Button(
                                        {
                                            if (
                                                !saved &&
                                                    (if (exists && !group.pack.published)
                                                        group.pack.missing
                                                    else group.fillers) > 0
                                            )
                                                warning = group
                                            else state.submit(group, false)
                                        },
                                        Modifier.fillMaxWidth().heightIn(min = 52.dp),
                                        enabled = ready,
                                    ) {
                                        Text(
                                            if (saved || exists) "Open in WhatsApp"
                                            else "Add to WhatsApp"
                                        )
                                    }
                            }
                        }
                }
            }
        }
    }
}

@Composable
private fun Preview(item: Item, dark: Boolean, single: Boolean) {
    val result = item.result
    Box(
        Modifier.fillMaxWidth()
            .height(if (single) 230.dp else 128.dp)
            .background(
                if (dark) Color(0xff20212a) else Color(0xfff1eef3),
                RoundedCornerShape(18.dp),
            ),
        contentAlignment = Alignment.Center,
    ) {
        when {
            result != null ->
                key(result) {
                    AndroidView(
                        factory = { context ->
                            ImageView(context).apply {
                                val drawable =
                                    ImageDecoder.decodeDrawable(
                                        ImageDecoder.createSource(ByteBuffer.wrap(result.bytes))
                                    )
                                setImageDrawable(drawable)
                                if (
                                    android.provider.Settings.Global.getFloat(
                                        context.contentResolver,
                                        android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,
                                        1f,
                                    ) > 0f
                                )
                                    (drawable as? AnimatedImageDrawable)?.start()
                                contentDescription = "Sticker preview"
                            }
                        },
                        onRelease = { (it.drawable as? AnimatedImageDrawable)?.stop() },
                        modifier = Modifier.fillMaxSize().padding(10.dp),
                    )
                }
            item.source != null -> Image(item.source.asImageBitmap(), "Source preview")
            item.problem == null -> CircularProgressIndicator()
            else -> Text("Item ${item.index+1}")
        }
    }
}

@Composable
private fun Trim(item: Item, apply: (Selection) -> Unit) {
    val selected = item.selection ?: return
    val total = item.duration ?: return
    var range by
        remember(selected) {
            mutableStateOf(selected.start.toFloat()..(selected.start + selected.length).toFloat())
        }
    val start = range.start.toLong()
    val duration = (range.endInclusive.toLong() - start).toInt()
    val changed = Selection(start, duration) != selected
    fun update() {
        if (changed && duration in 100..10000) apply(Selection(start, duration))
        else range = selected.start.toFloat()..(selected.start + selected.length).toFloat()
    }
    Text(
        "%.1f – %.1f s   /   %.1f s"
            .format(start / 1000f, range.endInclusive / 1000f, total / 1000f)
    )
    RangeSlider(
        modifier = Modifier.semantics { contentDescription = "Trim video" },
        value = range,
        onValueChange = { next ->
            range =
                if (next.start != range.start)
                    next.start..min(next.start + 10000, next.endInclusive)
                else maxOf(next.start, next.endInclusive - 10000)..next.endInclusive
        },
        onValueChangeFinished = { update() },
        valueRange = 0f..total.toFloat(),
    )
}
