package me.baumian.stickler.sharing

import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import me.baumian.stickler.R
import me.baumian.stickler.design.*
import me.baumian.stickler.editor.Editor
import me.baumian.stickler.library.Artwork
import me.baumian.stickler.library.Destination
import me.baumian.stickler.library.Sticker
import me.baumian.stickler.settings.Night
import me.baumian.stickler.settings.Paper
import me.baumian.stickler.settings.SticklerTheme
import me.baumian.stickler.stickler
import me.baumian.stickler.whatsapp.installIntent
import java.nio.ByteBuffer
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class ShareActivity : ComponentActivity() {
    private val session by viewModels<ShareSession>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        session.start(intent)
        setContent {
            SticklerTheme(overlay = true) {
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
        var previewOverride by rememberSaveable { mutableStateOf<Boolean?>(null) }
        val previewDark = previewOverride ?: dark
        val togglePreview = { previewOverride = !previewDark }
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
        val single = state.items.singleOrNull()
        val ready = !state.working && state.sending == null
        val editable = ready && state.saved.isEmpty()
        BoxWithConstraints(
            Modifier.fillMaxSize().safeDrawingPadding(),
            contentAlignment = Alignment.BottomCenter,
        ) {
            val height = (maxHeight - 306.dp).coerceIn(156.dp, 520.dp)
            Surface(
                Modifier.widthIn(max = 600.dp).fillMaxWidth(),
                shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
            ) {
                LazyColumn(
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item {
                        PreviewHeader(
                            single,
                            editable,
                            state.saved.isNotEmpty(),
                            previewDark,
                            toggle = togglePreview,
                            edit = { editing = it },
                            close = { finish() },
                        )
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
                    itemsIndexed(state.items, key = { _, item -> item.index }) { index, item ->
                        Column {
                            if (single == null) {
                                if (index > 0) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    Spacer(Modifier.height(8.dp))
                                }
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Preview(item, previewDark, 96.dp, Modifier.width(96.dp))
                                    Column(Modifier.weight(1f)) {
                                        if (state.duplicate(item)) Text("Already included • no extra copy")
                                        item.problem?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                                        if (editable) {
                                            FlowRow {
                                                if (item.problem != null)
                                                    TextButton({ state.retry(item) }) { Text("Retry") }
                                                else if (item.result != null)
                                                    TextButton({ editing = item }) { Text("Edit") }
                                                TextButton({ state.remove(item) }) { Text("Remove") }
                                            }
                                        }
                                    }
                                }
                            } else {
                                Preview(item, previewDark, height, Modifier.fillMaxWidth())
                                Box(Modifier.align(Alignment.CenterHorizontally)) {
                                    BackgroundToggle(previewDark, togglePreview)
                                }
                                if (state.duplicate(item)) Text("Already included • no extra copy")
                                if (editable)
                                    state.original(item)?.let { original ->
                                        TextButton({
                                            startActivity(
                                                android.content
                                                    .Intent(
                                                        this@ShareActivity,
                                                        me.baumian.stickler.LabActivity::class.java,
                                                    )
                                                    .putExtra("moveSticker", original.filename)
                                            )
                                            finish()
                                        }) {
                                            Text("Move existing sticker")
                                        }
                                    }
                                item.problem?.let {
                                    Text(it, color = MaterialTheme.colorScheme.error)
                                    if (editable) TextButton({ state.retry(item) }) { Text("Retry") }
                                }
                            }
                            // The editor only loads the selected excerpt of a long video.
                            if (editable && (item.duration ?: 0L) > 10000)
                                Trim(item) { state.retry(item, it) }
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
                                HorizontalDivider()
                                DestinationRow(state, group, editable && !exists)
                                if (single == null || done || saved || exists)
                                    Text(
                                        when {
                                            done -> "Done"
                                            exists -> "Already saved in this pack"
                                            saved -> "Saved locally"
                                            else ->
                                                "$count new ${if(count==1) "sticker" else "stickers"}"
                                        }
                                    )
                                if (!done)
                                    PeelButton(
                                        if (saved || exists) "Open in WhatsApp"
                                        else "Add to WhatsApp",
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
                                        Modifier.fillMaxWidth(),
                                        enabled = ready,
                                        icon = { Icon(painterResource(R.drawable.whatsapp), null) },
                                    )
                                if (!done && !saved && !exists && !group.pack.published)
                                    TextButton(
                                        { state.submit(group, false, true) },
                                        modifier = Modifier.align(Alignment.CenterHorizontally),
                                        enabled = ready,
                                    ) {
                                        Text(
                                            "Save in Stickler only",
                                            color = MaterialTheme.colorScheme.onSurface,
                                            textAlign = TextAlign.Center,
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
private fun DestinationRow(state: ShareSession, group: Destination, canChange: Boolean) {
    val count = group.items.size
    Row(Modifier.heightIn(min = 54.dp), verticalAlignment = Alignment.CenterVertically) {
        val cover = group.pack.cover ?: group.pack.personal.firstOrNull()
        val thumbnail = Modifier.size(36.dp)
        if (cover != null) Artwork(Sticker(group.pack, cover), thumbnail, "Pack icon", false)
        else
            state.items
                .firstOrNull { it.index == group.items.first() }
                ?.result
                ?.let { Image(it.preview.asImageBitmap(), null, thumbnail) }
        Spacer(Modifier.width(10.dp))
        Text(group.pack.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        if (canChange) {
            var menu by remember { mutableStateOf(false) }
            val options = state.options(group)
            if (options.isNotEmpty() || !group.pack.automatic)
                Box {
                    TextButton({ menu = true }) {
                        Text("Change pack")
                        Spacer(Modifier.width(8.dp))
                        val color = LocalContentColor.current
                        Canvas(Modifier.size(7.dp, 12.dp)) {
                            drawLine(color, Offset.Zero, Offset(size.width, center.y), 2.dp.toPx())
                            drawLine(
                                color,
                                Offset(0f, size.height),
                                Offset(size.width, center.y),
                                2.dp.toPx(),
                            )
                        }
                    }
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
                                        if (pack.personal.size + count > 30)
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
}

@Composable
private fun PreviewHeader(
    single: Item?,
    editable: Boolean,
    saved: Boolean,
    previewDark: Boolean,
    toggle: () -> Unit,
    edit: (Item) -> Unit,
    close: () -> Unit,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (!saved) {
            IconButton(close, Modifier.width(64.dp)) {
                val ink = MaterialTheme.colorScheme.onSurface
                Canvas(Modifier.size(18.dp).semantics { contentDescription = "Cancel" }) {
                    drawLine(
                        ink,
                        Offset.Zero,
                        Offset(size.width, size.height),
                        2.dp.toPx(),
                        StrokeCap.Round,
                    )
                    drawLine(
                        ink,
                        Offset(size.width, 0f),
                        Offset(0f, size.height),
                        2.dp.toPx(),
                        StrokeCap.Round,
                    )
                }
            }
        } else TextButton(close) { Text("Done") }
        Text(
            if (single != null) "New sticker" else "New stickers",
            Modifier.weight(1f),
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
        )
        if (single == null) BackgroundToggle(previewDark, toggle)
        else if (editable && single.result != null) TextButton({ edit(single) }) { Text("Edit") }
        else Spacer(Modifier.width(64.dp))
    }
}

@Composable
private fun BackgroundToggle(dark: Boolean, toggle: () -> Unit) {
    IconButton(
        toggle,
        Modifier.width(64.dp).semantics {
            contentDescription = if (dark) "Light preview" else "Dark preview"
        },
    ) {
        Canvas(Modifier.size(25.dp)) {
            drawCircle(Color.White)
            drawArc(Color.Black, if (dark) -90f else 90f, 180f, true)
            drawCircle(if (dark) Color.White else Color.Black, style = Stroke(1.6.dp.toPx()))
        }
    }
}

@Composable
private fun Preview(item: Item, dark: Boolean, height: Dp, modifier: Modifier) {
    val result = item.result
    Box(
        modifier.height(height)
            .background(if (dark) Night else Paper, RoundedCornerShape(12.dp))
            .dotPaper(if (dark) Paper else Night),
        contentAlignment = Alignment.Center,
    ) {
        when {
            result != null ->
                key(result) {
                    val drawable by produceState<Drawable?>(null) {
                        value = withContext(Dispatchers.Default) {
                            ImageDecoder.decodeDrawable(
                                ImageDecoder.createSource(ByteBuffer.wrap(result.bytes))
                            )
                        }
                    }
                    drawable?.let { StickerPreview(it) }
                }
            item.source != null -> Image(item.source.asImageBitmap(), "Source preview")
            item.problem == null -> CircularProgressIndicator()
            else -> Text("Item ${item.index+1}", color = if (dark) Paper else Night)
        }
    }
}

@Composable
private fun StickerPreview(preview: Drawable) {
    AndroidView(
        factory = { context ->
            ImageView(context).apply {
                setImageDrawable(preview)
                if (
                    android.provider.Settings.Global.getFloat(
                        context.contentResolver,
                        android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,
                        1f,
                    ) > 0f
                )
                    (preview as? AnimatedImageDrawable)?.start()
                contentDescription = "Sticker preview"
            }
        },
        onRelease = { (it.drawable as? AnimatedImageDrawable)?.stop() },
        modifier = Modifier.fillMaxSize().padding(10.dp),
    )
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
    ControlledRangeSlider(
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
