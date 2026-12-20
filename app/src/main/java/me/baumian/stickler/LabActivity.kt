package me.baumian.stickler

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import me.baumian.stickler.design.*
import me.baumian.stickler.editor.Editor
import me.baumian.stickler.library.*
import me.baumian.stickler.media.webpFrames
import me.baumian.stickler.settings.SettingsPanel
import me.baumian.stickler.settings.SticklerTheme
import me.baumian.stickler.sharing.ShareActivity
import me.baumian.stickler.whatsapp.installIntent
import kotlinx.coroutines.*

class LabActivity : ComponentActivity() {
    private val store by lazy { stickler.packs }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            SticklerTheme {
                val library by store.changes.collectAsState(initial = null)
                library?.let { Home(it) }
            }
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun Home(packs: List<Pack>) {
        val scope = rememberCoroutineScope()
        val snack = remember { SnackbarHostState() }
        var filter by rememberSaveable { mutableStateOf<String?>(null) }
        val current = packs.find { it.id == filter }
        var selection by remember { mutableStateOf(setOf<String>()) }
        var detail by remember { mutableStateOf<Sticker?>(null) }
        var panel by remember { mutableStateOf("") }
        LaunchedEffect(Unit) {
            val existing = intent.getStringExtra("moveSticker")
            if (existing != null && packs.any { existing in it.personal }) {
                intent.removeExtra("moveSticker")
                selection = setOf(existing)
                panel = "move"
            }
        }
        var confirm by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }
        var busy by remember { mutableStateOf(false) }
        val pick =
            rememberLauncherForActivityResult(OpenMultipleDocuments()) { uris ->
                if (uris.isNotEmpty())
                    startActivity(
                        Intent(this, ShareActivity::class.java).apply {
                            action = Intent.ACTION_SEND_MULTIPLE
                            type = "*/*"
                            putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
                        }
                    )
            }
        fun choose() = pick.launch(arrayOf("image/*", "video/*"))
        fun notice(text: String) {
            scope.launch { snack.showSnackbar(text) }
        }
        val install =
            rememberLauncherForActivityResult(StartActivityForResult()) {
                notice(
                    if (it.resultCode == RESULT_OK) "WhatsApp accepted the pack"
                    else it.data?.getStringExtra("validation_error") ?: "Check the pack in WhatsApp"
                )
            }
        fun send(p: Pack) {
            val intent = installIntent(store.authority, p)
            if (intent.resolveActivity(packageManager) != null) install.launch(intent)
            else notice("WhatsApp isn’t installed. Saved locally.")
        }
        fun dismiss() {
            panel = ""
            selection = emptySet()
            detail = null
        }
        fun change(
            after: List<Pack>,
            consent: Boolean = false,
            undo: Sticker? = null,
            then: () -> Unit = {},
        ) {
            if (busy) return
            if (
                !consent &&
                    packs.any { old ->
                        old.published &&
                            old.personal.isNotEmpty() &&
                            after.any { it.id == old.id && it.personal.isEmpty() }
                    }
            ) {
                confirm =
                    "This will empty a WhatsApp pack. It will become a local draft and may still appear in WhatsApp. Other affected WhatsApp packs will receive temporary stickers if needed." to
                        {
                            change(after, true, undo, then)
                        }
                return
            }
            busy = true
            scope.launch {
                try {
                    val (bytes, snapshot) =
                        withContext(Dispatchers.IO) {
                            val bytes =
                                undo?.let { store.file(it.pack.id, it.filename).readBytes() }
                            store.reconcile(packs, after, consent)
                            bytes to store.all()
                        }
                    dismiss()
                    busy = false
                    then()
                    if (
                        undo != null &&
                            bytes != null &&
                            snack.showSnackbar(
                                "Sticker deleted",
                                "Undo",
                                duration = SnackbarDuration.Short,
                            ) == SnackbarResult.ActionPerformed
                    ) {
                        withContext(Dispatchers.IO) {
                            store.reconcile(snapshot, packs, true, mapOf(undo.filename to bytes))
                        }
                    }
                } catch (e: TemporaryNeeded) {
                    confirm =
                        "WhatsApp needs three stickers. Fill the missing slots with temporary stickers? They’ll be replaced automatically." to
                            {
                                change(after, true, undo, then)
                            }
                } catch (e: Exception) {
                    notice(e.message ?: "Change failed")
                } finally {
                    busy = false
                }
            }
        }
        val feedback = LocalHapticFeedback.current
        fun select(name: String) {
            feedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            selection = if (name in selection) selection - name else selection + name
        }
        BackHandler(selection.isNotEmpty() || filter != null) {
            if (selection.isNotEmpty()) dismiss() else filter = null
        }
        val grid by
            produceState<List<Sticker>>(emptyList(), packs, current) {
                value =
                    withContext(Dispatchers.IO) {
                        val rows =
                            (current?.let { listOf(it) } ?: packs).flatMap { pack ->
                                pack.personal.map { Sticker(pack, it) }
                            }
                        if (current == null)
                            rows.sortedByDescending {
                                store.file(it.pack.id, it.filename).lastModified()
                            }
                        else rows
                    }
            }
        val compact =
            LocalWindowInfo.current.containerSize.height <
                with(LocalDensity.current) { 480.dp.roundToPx() }
        val showImport = selection.isEmpty() && grid.isNotEmpty()
        Scaffold(
            snackbarHost = { SnackbarHost(snack) },
            floatingActionButtonPosition = if (compact) FabPosition.End else FabPosition.Center,
            floatingActionButton = { if (showImport) ImportButton(::choose) },
        ) { insets ->
            Column(
                Modifier.fillMaxSize().padding(insets).dotPaper(MaterialTheme.colorScheme.onSurface)
            ) {
                Row(
                    Modifier.fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (selection.isEmpty()) {
                        LibraryTitle { panel = "settings" }
                    } else {
                        TextButton({ dismiss() }) { Text("Cancel") }
                        Text(
                            if (LocalDensity.current.fontScale > 1.4f) selection.size.toString()
                            else "${selection.size} selected",
                            Modifier.weight(1f).semantics {
                                contentDescription = "${selection.size} selected"
                            },
                        )
                        TextButton({ panel = "move" }) { Text("Move") }
                        TextButton({
                            confirm =
                                "Delete ${selection.size} selected stickers?" to
                                    {
                                        change(packs.without(selection))
                                    }
                        }) {
                            Text("Delete")
                        }
                    }
                }
                if (selection.isEmpty())
                    PackTabs(packs, current, { filter = it }, { panel = "create" })
                if (current != null && selection.isEmpty())
                    Row(
                        Modifier.padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "${current.personal.size}/30 · " +
                                if (current.animated) "Animated" else "Still",
                            Modifier.weight(1f),
                            style = MaterialTheme.typography.labelLarge,
                        )
                        TextButton({ panel = "manage" }) { Text("Manage") }
                        TextButton(
                            {
                                if (current.published) send(current)
                                else
                                    change(packs.updated(current.copy(published = true))) {
                                        send(current)
                                    }
                            },
                            enabled = current.personal.isNotEmpty(),
                        ) {
                            Text("WhatsApp")
                        }
                    }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (
                    grid.isEmpty() &&
                        (current?.personal?.isEmpty() ?: packs.all { it.personal.isEmpty() })
                )
                    Column(
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(28.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Image(painterResource(R.drawable.sticker), null, Modifier.size(108.dp))
                        Spacer(Modifier.height(20.dp))
                        Text(
                            if (current == null) "Make your first sticker"
                            else "This pack is empty",
                            style = MaterialTheme.typography.headlineSmall,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            if (current == null)
                                "Share a photo, GIF or video to Stickler, or choose one here."
                            else "Move stickers here or choose this pack when you import.",
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(18.dp))
                        PeelButton("Choose photos and videos", ::choose)
                    }
                else
                    LazyVerticalGrid(
                        GridCells.Adaptive(82.dp),
                        modifier =
                            Modifier.padding(
                                bottom = if (showImport && !compact) 92.dp else 0.dp,
                                end = if (showImport && compact) 88.dp else 0.dp,
                            ),
                        contentPadding = PaddingValues(8.dp, 16.dp, 8.dp, 6.dp),
                    ) {
                        items(grid, key = { it.filename }) { sticker ->
                            val chosen = sticker.filename in selection
                            Box(
                                Modifier.aspectRatio(1f)
                                    .background(
                                        if (chosen) MaterialTheme.colorScheme.primaryContainer
                                        else androidx.compose.ui.graphics.Color.Transparent,
                                        RoundedCornerShape(14.dp),
                                    )
                                    .semantics {
                                        selected = chosen
                                        role = Role.Button
                                    }
                                    .combinedClickable(
                                        onClickLabel =
                                            if (selection.isEmpty()) "Show sticker actions"
                                            else "Toggle selection",
                                        onClick = {
                                            if (selection.isEmpty()) detail = sticker
                                            else select(sticker.filename)
                                        },
                                        onLongClick = { select(sticker.filename) },
                                        onLongClickLabel = "Select sticker",
                                    )
                            ) {
                                Artwork(
                                    sticker,
                                    Modifier.fillMaxSize().padding(4.dp),
                                    "${if(sticker.pack.animated) "Animated sticker" else "Sticker"} ${sticker.pack.personal.indexOf(sticker.filename)+1} in ${sticker.pack.name}",
                                )
                                if (chosen)
                                    Text(
                                        "✓",
                                        Modifier.align(Alignment.TopEnd)
                                            .background(
                                                MaterialTheme.colorScheme.primary,
                                                androidx.compose.foundation.shape.CircleShape,
                                            )
                                            .padding(horizontal = 6.dp),
                                        color = MaterialTheme.colorScheme.onPrimary,
                                    )
                            }
                        }
                    }
            }
        }
        var editing by remember { mutableStateOf<Sticker?>(null) }
        editing?.let { s ->
            Editor(
                load = { webpFrames(store.file(s.pack.id, s.filename).readBytes()) },
                existing = true,
                close = { editing = null },
            ) { _, output, asNew ->
                withContext(Dispatchers.IO) {
                    if (asNew) {
                        val dest =
                            destinations(packs, mapOf(0 to (output.frames > 1))).single().pack
                        store.append(dest, listOf(output), false, true)
                    } else store.replaceSticker(s, output)
                }
                notice(
                    if (asNew) "Saved in your library"
                    else "Saved. Open the pack to update WhatsApp."
                )
            }
        }
        var exportName by rememberSaveable { mutableStateOf<String?>(null) }
        val export =
            rememberLauncherForActivityResult(CreateDocument("image/webp")) { uri ->
                val name = exportName
                if (uri != null && name != null)
                    scope.launch {
                        try {
                            withContext(Dispatchers.IO) {
                                val pack = store.all().first { name in it.personal }
                                store.file(pack.id, name).inputStream().use { input ->
                                    requireNotNull(contentResolver.openOutputStream(uri, "wt"))
                                        .use { input.copyTo(it) }
                                }
                            }
                            notice("Sticker saved")
                        } catch (e: Exception) {
                            notice("Could not save this sticker")
                        }
                    }
            }
        detail?.let { s ->
            val p = s.pack
            val index = p.personal.indexOf(s.filename)
            ModalBottomSheet(
                onDismissRequest = { detail = null },
                sheetState =
                    rememberBottomSheetState(
                        initialValue = SheetValue.Hidden,
                        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
                    ),
            ) {
                Column(
                    Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier.fillMaxWidth().dotPaper(MaterialTheme.colorScheme.onSurface),
                        contentAlignment = Alignment.Center,
                    ) {
                        Artwork(s, Modifier.size(200.dp), "Sticker preview")
                    }
                    Spacer(Modifier.height(12.dp))
                    PeelButton(
                        "Edit sticker",
                        {
                            editing = s
                            detail = null
                        },
                        Modifier.fillMaxWidth(),
                    )
                    TextButton({
                        exportName = s.filename
                        detail = null
                        export.launch("Sticker.webp")
                    }) {
                        Text("Save to device")
                    }
                    Text(
                        "To recover cropped or erased areas, import the original again.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(p.name, style = MaterialTheme.typography.titleLarge)
                    FlowRow {
                        TextButton({
                            selection = setOf(s.filename)
                            detail = null
                            panel = "move"
                        }) {
                            Text("Move")
                        }
                        TextButton({ change(packs.updated(p.copy(cover = s.filename))) }) {
                            Text("Set pack icon")
                        }
                        TextButton({ change(packs.without(setOf(s.filename)), undo = s) }) {
                            Text("Delete")
                        }
                    }
                    FlowRow {
                        for (delta in listOf(-1, 1)) TextButton(
                            {
                                val names = p.personal.toMutableList()
                                java.util.Collections.swap(names, index, index + delta)
                                change(packs.updated(p.copy(personal = names)))
                            },
                            enabled = index + delta in p.personal.indices,
                        ) {
                            Text(if (delta < 0) "Move earlier" else "Move later")
                        }
                    }
                }
            }
        }
        if (panel == "settings") SettingsPanel(packs) { panel = "" }
        if (panel == "manage" && current != null) {
            var name by remember { mutableStateOf(current.name) }
            var auto by remember { mutableStateOf(current.automatic) }
            AlertDialog(
                onDismissRequest = { panel = "" },
                title = { Text("Manage pack") },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        OutlinedTextField(
                            name,
                            { name = it.take(100) },
                            singleLine = true,
                            label = { Text("Pack name") },
                        )
                        if (automaticNumber(current.id) != null)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Add automatically", Modifier.weight(1f))
                                Switch(
                                    auto,
                                    { auto = it },
                                    Modifier.semantics { contentDescription = "Add automatically" },
                                )
                            }
                        TextButton({ panel = "deletePack" }) { Text("Delete pack") }
                    }
                },
                confirmButton = {
                    TextButton(
                        {
                            change(
                                packs.updated(current.copy(name = name.trim(), automatic = auto))
                            )
                        },
                        enabled = name.isNotBlank(),
                    ) {
                        Text("Save")
                    }
                },
                dismissButton = { TextButton({ panel = "" }) { Text("Cancel") } },
            )
        }
        if (panel == "deletePack" && current != null)
            AlertDialog(
                onDismissRequest = { panel = "" },
                title = { Text("Delete ${current.name}?") },
                text = {
                    Column {
                        Text(
                            "Local deletion can leave the pack in WhatsApp. Open WhatsApp and remove it there first."
                        )
                        if (current.published)
                            TextButton({ send(current) }) { Text("Open in WhatsApp") }
                        if (current.personal.isNotEmpty())
                            TextButton({ change(packs.redistribute(current)) { filter = null } }) {
                                Text("Move to automatic packs and delete pack")
                            }
                        TextButton({ change(packs - current) { filter = null } }) {
                            Text("Delete pack and stickers")
                        }
                    }
                },
                confirmButton = { TextButton({ panel = "" }) { Text("Cancel") } },
            )
        if (panel == "move" || panel == "create") {
            val moving = selection.isNotEmpty()
            val kinds =
                packs.filter { it.personal.any(selection::contains) }.map { it.animated }.distinct()
            var motion by remember { mutableStateOf(kinds.firstOrNull() ?: false) }
            var name by remember { mutableStateOf("") }
            AlertDialog(
                onDismissRequest = { panel = "" },
                title = { Text(if (moving) "Move stickers" else "New pack") },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        if (kinds.size > 1 || selection.size > 30)
                            Text("Choose up to 30 stickers of the same kind.")
                        else {
                            if (moving)
                                for (p in
                                    packs.filter {
                                        it.animated == motion &&
                                            it.personal.none(selection::contains)
                                    }) {
                                    val full = p.personal.size + selection.size > 30
                                    TextButton({
                                        if (full) name = packs.continuation(p).name
                                        else change(packs.move(selection, p)) { filter = p.id }
                                    }) {
                                        Text(
                                            if (full) "${p.name} · start continuation"
                                            else "${p.name}  ·  ${p.personal.size}/30"
                                        )
                                    }
                                }
                            OutlinedTextField(
                                name,
                                { name = it.take(100) },
                                singleLine = true,
                                label = { Text("New pack name") },
                            )
                            if (!moving)
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("Animated", Modifier.weight(1f))
                                    Switch(
                                        motion,
                                        { motion = it },
                                        Modifier.semantics { contentDescription = "Animated pack" },
                                    )
                                }
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        {
                            val pack = customPack(name, motion)
                            change(if (moving) packs.move(selection, pack) else packs + pack) {
                                filter = pack.id
                            }
                        },
                        enabled = name.isNotBlank() && kinds.size <= 1 && selection.size <= 30,
                    ) {
                        Text(if (moving) "Create and move" else "Create")
                    }
                },
                dismissButton = { TextButton({ panel = "" }) { Text("Cancel") } },
            )
        }
        confirm?.let { (text, action) ->
            AlertDialog(
                onDismissRequest = { confirm = null },
                text = { Text(text) },
                confirmButton = {
                    TextButton({
                        confirm = null
                        action()
                    }) {
                        Text("Continue")
                    }
                },
                dismissButton = { TextButton({ confirm = null }) { Text("Cancel") } },
            )
        }
    }
}
