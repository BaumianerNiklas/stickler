package me.baumian.stickler.editor

import android.graphics.Color
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import me.baumian.stickler.design.*
import me.baumian.stickler.media.*
import me.baumian.stickler.stickler
import kotlinx.coroutines.*

private val palette =
    listOf(
        Color.WHITE,
        Color.BLACK,
        Color.YELLOW,
        Color.CYAN,
        0xfffc6582.toInt(),
        0xff9ad65d.toInt(),
    )

@Composable
private fun Swatches(current: Int, onPick: (Int) -> Unit) {
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        for ((index, color) in palette.withIndex()) FilterChip(
            color == current,
            { onPick(color) },
            {
                Box(
                    Modifier.size(18.dp)
                        .semantics {
                            contentDescription =
                                listOf("White", "Black", "Yellow", "Cyan", "Pink", "Green")[index]
                        }
                        .background(
                            androidx.compose.ui.graphics.Color(color),
                            androidx.compose.foundation.shape.CircleShape,
                        )
                )
            },
        )
    }
}

@Composable
fun Editor(
    load: suspend () -> Frames,
    initial: Edit = Edit(),
    existing: Boolean = false,
    batch: Boolean = false,
    close: () -> Unit,
    save: suspend (Edit, Output, Boolean) -> Unit,
) {
    var source by remember { mutableStateOf<Frames?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var tab by remember { mutableStateOf("Frame") }
    var active by remember { mutableIntStateOf(0) }
    var cursor by remember { mutableIntStateOf(0) }
    var playing by remember { mutableStateOf(false) }
    val history = remember { mutableStateListOf(initial) }
    val future = remember { mutableStateListOf<Edit>() }
    val edit = history.last()
    val scope = rememberCoroutineScope()
    fun update(next: Edit) {
        if (next == history.last()) return
        if (history.size >= 80) history.removeAt(0)
        history.add(next)
        future.clear()
    }
    LaunchedEffect(Unit) {
        try {
            source = withContext(Dispatchers.IO) { load() }
        } catch (e: Exception) {
            problem = e.message ?: "Could not open source"
        }
    }
    Dialog(
        onDismissRequest = { if (!busy) close() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding().padding(horizontal = 14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(close, enabled = !busy) { Text("Cancel") }
                    Spacer(Modifier.weight(1f))
                    TextButton(
                        { future.add(history.removeAt(history.lastIndex)) },
                        enabled = history.size > 1 && !busy,
                    ) {
                        Text("Undo")
                    }
                    TextButton(
                        { history.add(future.removeAt(future.lastIndex)) },
                        enabled = future.isNotEmpty() && !busy,
                    ) {
                        Text("Redo")
                    }
                }
                problem?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                val frames = source
                if (frames == null) {
                    if (problem == null) LinearProgressIndicator(Modifier.fillMaxWidth())
                    return@Column
                }
                val cutout = LocalContext.current.stickler.cutout
                var brushWidth by remember { mutableFloatStateOf(32f) }
                var tool by remember { mutableStateOf("Select") }
                fun isolate(x: Int, y: Int) {
                    if (busy) return
                    problem = null
                    busy = true
                    scope.launch {
                        try {
                            val mask =
                                withContext(Dispatchers.Default) {
                                    cutout.mask(frames.images.first(), x, y)
                                }
                            update(edit.copy(mask = mask, automaticCutout = true))
                        } catch (e: Exception) {
                            problem = "Could not isolate this subject. Try the eraser."
                        } finally {
                            busy = false
                        }
                    }
                }
                val count = frames.images.size
                val motion = count > 1
                val order = remember(edit, count) { edit.order(count) }
                LaunchedEffect(playing, edit) {
                    if (!playing || order.size < 2) return@LaunchedEffect
                    while (isActive) for (i in order) {
                        cursor = i
                        delay((frames.ms / count / edit.speed).toLong().coerceAtLeast(8))
                    }
                }
                val current = edit.extract ?: cursor
                val caption = edit.captions.getOrNull(active)
                var live by remember { mutableStateOf<Edit?>(null) }
                val shown = live ?: edit
                val rendered by
                    produceState<android.graphics.Bitmap?>(null, shown, current, frames) {
                        value =
                            withContext(Dispatchers.Default) {
                                shown.render(frames.images[current.coerceIn(frames.images.indices)])
                            }
                    }
                Box(
                    Modifier.fillMaxWidth().weight(1f).padding(vertical = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (tab == "Cutout")
                        MaskCanvas(
                            frames.images.first(),
                            edit,
                            tool,
                            brushWidth,
                            busy,
                            ::isolate,
                            ::update,
                        )
                    else
                        Box(
                            Modifier.aspectRatio(1f)
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .pointerInput(tab, active, edit) {
                                    try {
                                        detectTransformGestures { _, pan, zoom, rotation ->
                                            val ratio = 512f / size.width
                                            val next = live ?: edit
                                            val c = next.captions.getOrNull(active)
                                            if (tab == "Text" && c != null) {
                                                val moved =
                                                    c.copy(
                                                        x = c.x + pan.x * ratio,
                                                        y = c.y + pan.y * ratio,
                                                        size = (c.size * zoom).coerceIn(12f, 200f),
                                                        angle = c.angle + rotation,
                                                    )
                                                live =
                                                    next.copy(
                                                        captions =
                                                            next.captions.toMutableList().apply {
                                                                set(active, moved)
                                                            }
                                                    )
                                            } else {
                                                val f = next.frame
                                                live =
                                                    next.copy(
                                                        frame =
                                                            f.copy(
                                                                x = f.x + pan.x * ratio,
                                                                y = f.y + pan.y * ratio,
                                                                zoom =
                                                                    (f.zoom * zoom).coerceIn(
                                                                        .1f,
                                                                        8f,
                                                                    ),
                                                            )
                                                    )
                                            }
                                        }
                                    } finally {
                                        live?.let { update(it) }
                                        live = null
                                    }
                                }
                                .pointerInput(tab, active, edit) {
                                    awaitPointerEventScope {
                                        while (true) {
                                            val event =
                                                awaitPointerEvent(
                                                    androidx.compose.ui.input.pointer
                                                        .PointerEventPass
                                                        .Final
                                                )
                                            if (event.changes.none { it.pressed }) {
                                                live?.let { update(it) }
                                                live = null
                                            }
                                        }
                                    }
                                }
                        ) {
                            rendered?.let {
                                Image(it.asImageBitmap(), "Edit preview", Modifier.fillMaxSize())
                            }
                        }
                }
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    val tools =
                        listOf("Frame", "Outline", "Text", if (motion) "Motion" else "Cutout")
                    tools.forEachIndexed { index, name ->
                        PaperTab(name, index, tab == name, { tab = name })
                    }
                }
                HorizontalDivider(thickness = 2.dp, color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(8.dp))
                Column(
                    Modifier.fillMaxWidth()
                        .heightIn(max = 206.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    when (tab) {
                        "Cutout" -> {
                            Row(Modifier.horizontalScroll(rememberScrollState())) {
                                Button(
                                    { isolate(256, 256) },
                                    enabled = !busy,
                                    shape = MaterialTheme.shapes.small,
                                ) {
                                    Text("Remove background")
                                }
                                TextButton(
                                    { update(edit.copy(mask = null, automaticCutout = false)) },
                                    enabled = !busy,
                                ) {
                                    Text("Reset")
                                }
                            }
                            Row(Modifier.horizontalScroll(rememberScrollState())) {
                                for (action in
                                    listOf("Select", "Erase", "Restore", "Pan")) FilterChip(
                                    tool == action,
                                    { tool = action },
                                    { Text(action) },
                                )
                            }
                            if (tool == "Erase" || tool == "Restore") {
                                Text("Brush · ${brushWidth.toInt()} px")
                                ControlledSlider(
                                    brushWidth,
                                    { brushWidth = it },
                                    modifier =
                                        Modifier.semantics { contentDescription = "Brush width" },
                                    valueRange = 3f..112f,
                                )
                            } else
                                Text(
                                    "Tap the subject to keep. Pinch to zoom. Framing and captions appear after you leave Cutout."
                                )
                        }
                        "Frame" -> {
                            val f = edit.frame
                            Text("Pinch to crop and drag to reposition.")
                            ControlledSlider(
                                f.zoom,
                                { update(edit.copy(frame = f.copy(zoom = it))) },
                                modifier = Modifier.semantics { contentDescription = "Zoom" },
                                valueRange = .1f..5f,
                            )
                            Row(Modifier.horizontalScroll(rememberScrollState())) {
                                TextButton({
                                    update(edit.copy(frame = f.copy(angle = f.angle + 90)))
                                }) {
                                    Text("Rotate 90°")
                                }
                                TextButton({
                                    update(edit.copy(frame = f.copy(horizontal = !f.horizontal)))
                                }) {
                                    Text("Flip ↔")
                                }
                                TextButton({
                                    update(edit.copy(frame = f.copy(vertical = !f.vertical)))
                                }) {
                                    Text("Flip ↕")
                                }
                                TextButton({ update(edit.copy(frame = Framing())) }) {
                                    Text("Reset")
                                }
                            }
                        }
                        "Outline" -> {
                            Text("Width · ${edit.outline} px")
                            ControlledSlider(
                                edit.outline.toFloat(),
                                { update(edit.copy(outline = it.toInt())) },
                                modifier =
                                    Modifier.semantics {
                                        contentDescription = "Sticker outline width"
                                    },
                                valueRange = 0f..24f,
                            )
                            Swatches(edit.color) { update(edit.copy(color = it)) }
                        }
                        "Text" -> {
                            fun change(c: Caption) {
                                update(
                                    edit.copy(
                                        captions =
                                            edit.captions.toMutableList().apply { set(active, c) }
                                    )
                                )
                            }
                            Row(Modifier.horizontalScroll(rememberScrollState())) {
                                edit.captions.forEachIndexed { index, _ ->
                                    FilterChip(
                                        active == index,
                                        { active = index },
                                        { Text("Text ${index+1}") },
                                    )
                                }
                                TextButton({
                                    active = edit.captions.size
                                    update(edit.copy(captions = edit.captions + Caption()))
                                }) {
                                    Text("+ Caption")
                                }
                            }
                            if (caption != null) {
                                OutlinedTextField(
                                    caption.text,
                                    { change(caption.copy(text = it.take(240))) },
                                    label = { Text("Drag, pinch or twist on preview") },
                                )
                                Swatches(caption.color) { change(caption.copy(color = it)) }
                                Row(Modifier.horizontalScroll(rememberScrollState())) {
                                    for (font in
                                        listOf("sans-serif", "serif", "monospace")) TextButton({
                                        change(caption.copy(font = font))
                                    }) {
                                        Text(font)
                                    }
                                    TextButton({
                                        update(
                                            edit.copy(
                                                captions =
                                                    edit.captions.toMutableList().apply {
                                                        removeAt(active)
                                                    }
                                            )
                                        )
                                        active = 0
                                    }) {
                                        Text("Remove")
                                    }
                                }
                                Text("Text outline")
                                ControlledSlider(
                                    caption.stroke,
                                    { change(caption.copy(stroke = it)) },
                                    modifier =
                                        Modifier.semantics {
                                            contentDescription = "Caption outline width"
                                        },
                                    valueRange = 0f..16f,
                                )
                            }
                        }
                        "Motion" -> {
                            Row(Modifier.horizontalScroll(rememberScrollState())) {
                                TextButton({ playing = !playing }, enabled = edit.extract == null) {
                                    Text(if (playing) "Pause" else "Play")
                                }
                                FilterChip(
                                    edit.reverse,
                                    { update(edit.copy(reverse = !edit.reverse)) },
                                    { Text("Reverse") },
                                )
                                FilterChip(
                                    edit.bounce,
                                    { update(edit.copy(bounce = !edit.bounce)) },
                                    { Text("Boomerang") },
                                )
                                FilterChip(
                                    edit.extract != null,
                                    {
                                        playing = false
                                        update(
                                            edit.copy(
                                                extract = if (edit.extract == null) cursor else null
                                            )
                                        )
                                    },
                                    { Text("Still frame") },
                                )
                            }
                            Text("Frame ${current+1} of $count")
                            ControlledSlider(
                                current.toFloat(),
                                {
                                    playing = false
                                    cursor = it.toInt()
                                    if (edit.extract != null) update(edit.copy(extract = cursor))
                                },
                                modifier =
                                    Modifier.semantics { contentDescription = "Current frame" },
                                valueRange = 0f..(count - 1).toFloat(),
                            )
                            Text("Trim")
                            ControlledRangeSlider(
                                edit.start.toFloat()..minOf(count - 1, edit.end).toFloat(),
                                { range ->
                                    if (range.endInclusive.toInt() > range.start.toInt()) {
                                        cursor = range.start.toInt()
                                        update(
                                            edit.copy(
                                                start = cursor,
                                                end = range.endInclusive.toInt(),
                                            )
                                        )
                                    }
                                },
                                modifier =
                                    Modifier.semantics { contentDescription = "Trim animation" },
                                valueRange = 0f..(count - 1).toFloat(),
                            )
                            Text("Speed · %.2f×".format(edit.speed))
                            ControlledSlider(
                                edit.speed,
                                { update(edit.copy(speed = it)) },
                                modifier = Modifier.semantics { contentDescription = "Speed" },
                                valueRange = .25f..3f,
                                steps = 10,
                            )
                        }
                    }
                }
                fun submit(alternate: Boolean) {
                    busy = true
                    playing = false
                    problem = null
                    scope.launch {
                        try {
                            val output = withContext(Dispatchers.Default) { edit.encode(frames) }
                            save(edit, output, alternate)
                            close()
                        } catch (e: Exception) {
                            problem = e.message ?: "Could not save"
                        } finally {
                            busy = false
                        }
                    }
                }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                FlowRow(
                    Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.End,
                ) {
                    if (existing || batch)
                        TextButton({ submit(true) }, enabled = !busy) {
                            Text(if (existing) "Save as new" else "Apply styling to all")
                        }
                    PeelButton(
                        if (existing) "Save changes" else "Apply",
                        { submit(false) },
                        enabled = !busy && (!existing || edit.extract == null),
                    )
                }
            }
        }
    }
}
