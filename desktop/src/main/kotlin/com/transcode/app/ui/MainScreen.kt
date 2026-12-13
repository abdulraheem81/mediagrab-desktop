package com.transcode.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Audiotrack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.transcode.app.Links
import com.transcode.app.engine.DownloadItem
import com.transcode.app.engine.Engine
import com.transcode.app.engine.Mode
import com.transcode.app.engine.Quality
import com.transcode.app.engine.Status
import com.transcode.app.engine.isTerminal
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(vm: MainViewModel) {
    val input by vm.input.collectAsState()
    val downloads by vm.downloads.collectAsState()
    val engine by vm.engine.collectAsState()
    val engineVersion by vm.engineVersion.collectAsState()
    val message by vm.message.collectAsState()
    val updating by vm.updating.collectAsState()
    val folderLabel by vm.folderLabel.collectAsState()
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(message) {
        message?.let {
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(it)
            vm.consumeMessage()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("MediaGrab", fontWeight = FontWeight.Bold) },
                actions = {
                    var open by remember { mutableStateOf(false) }
                    IconButton(onClick = { open = true }) { Icon(Icons.Outlined.MoreVert, "Menu") }
                    DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                        DropdownMenuItem(
                            text = { Text("Open videos folder") },
                            onClick = { open = false; vm.openDownloadsFolder(audio = false) },
                        )
                        DropdownMenuItem(
                            text = { Text("Open music folder") },
                            onClick = { open = false; vm.openDownloadsFolder(audio = true) },
                        )
                        DropdownMenuItem(
                            text = { Text("Change download folder…") },
                            onClick = { open = false; vm.chooseFolder() },
                        )
                        if (com.transcode.app.Settings.folder != null) {
                            DropdownMenuItem(
                                text = { Text("Use default folders") },
                                onClick = { open = false; vm.resetFolder() },
                            )
                        }
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text(if (updating) "Updating engine…" else "Update download engine") },
                            enabled = !updating,
                            onClick = { open = false; vm.updateEngine() },
                        )
                        DropdownMenuItem(
                            text = { Text("Clear finished") },
                            onClick = { open = false; vm.clearFinished() },
                        )
                        DropdownMenuItem(
                            text = { Text("Engine: yt-dlp ${engineVersion ?: "…"}") },
                            enabled = false,
                            onClick = {},
                        )
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        val listState = rememberLazyListState()
        Box(Modifier.fillMaxSize().padding(padding)) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                item { Centered { EngineBanner(engine, onRetry = vm::retryEngine) } }
                item {
                    Centered {
                        InputCard(
                            state = input,
                            folderLabel = folderLabel,
                            onText = vm::onTextChange,
                            onPaste = vm::pasteFromClipboard,
                            onClear = vm::clearInput,
                            onMode = vm::setMode,
                            onQuality = vm::setQuality,
                            onDownload = vm::download,
                        )
                    }
                }
                if (downloads.isEmpty()) {
                    item { Centered { EmptyHint() } }
                } else {
                    item {
                        Centered {
                            Text(
                                "Downloads",
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.padding(top = 8.dp),
                            )
                        }
                    }
                    items(downloads, key = { it.id }) { item ->
                        Centered {
                            DownloadRow(
                                item = item,
                                onCancel = { vm.cancel(item.id) },
                                onRetry = { vm.retry(item.id) },
                                onRemove = { vm.remove(item.id) },
                                onOpen = { vm.open(item.savedPath) },
                                onReveal = { vm.reveal(item.savedPath) },
                            )
                        }
                    }
                }
            }
            VerticalScrollbar(
                adapter = rememberScrollbarAdapter(listState),
                modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(8.dp).padding(vertical = 4.dp),
            )
        }
    }
}

/** Keeps content at a comfortable reading width on big windows. */
@Composable
private fun Centered(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Box(Modifier.widthIn(max = 760.dp).fillMaxWidth()) { content() }
    }
}

@Composable
private fun EngineBanner(state: Engine.State, onRetry: () -> Unit) {
    when (state) {
        Engine.State.Ready -> Unit
        Engine.State.Starting, Engine.State.Updating, is Engine.State.Installing -> Surface(
            color = MaterialTheme.colorScheme.secondaryContainer,
            shape = RoundedCornerShape(12.dp),
        ) {
            Column(Modifier.fillMaxWidth().padding(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(12.dp))
                    Text(
                        when (state) {
                            Engine.State.Updating -> "Updating the download engine…"
                            is Engine.State.Installing -> buildString {
                                append("Setting up (first launch only): downloading ${state.what}")
                                if (state.fraction >= 0f) append(" ${(state.fraction * 100).toInt()}%")
                                append("…")
                            }
                            else -> "Preparing the download engine…"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                if (state is Engine.State.Installing && state.fraction >= 0f) {
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(progress = { state.fraction }, modifier = Modifier.fillMaxWidth())
                }
            }
        }
        is Engine.State.Failed -> Surface(
            color = MaterialTheme.colorScheme.errorContainer,
            shape = RoundedCornerShape(12.dp),
        ) {
            Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "The download engine failed to start: ${state.message}",
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium,
                )
                TextButton(onClick = onRetry) { Text("Retry") }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun InputCard(
    state: InputState,
    folderLabel: String,
    onText: (String) -> Unit,
    onPaste: () -> Unit,
    onClear: () -> Unit,
    onMode: (Mode) -> Unit,
    onQuality: (Quality) -> Unit,
    onDownload: () -> Unit,
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                "Paste a link from YouTube, Facebook, Instagram, TikTok, X and more",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = state.text,
                onValueChange = onText,
                modifier = Modifier.fillMaxWidth().onPreviewKeyEvent {
                    if (it.key == Key.Enter && it.type == KeyEventType.KeyDown && state.url != null) {
                        onDownload()
                        true
                    } else false
                },
                placeholder = { Text("https://…") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                trailingIcon = {
                    if (state.text.isEmpty()) {
                        IconButton(onClick = onPaste) { Icon(Icons.Outlined.ContentPaste, "Paste") }
                    } else {
                        IconButton(onClick = onClear) { Icon(Icons.Outlined.Close, "Clear") }
                    }
                },
            )

            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = state.mode == Mode.VIDEO,
                    onClick = { onMode(Mode.VIDEO) },
                    shape = SegmentedButtonDefaults.itemShape(0, 2),
                    icon = { Icon(Icons.Outlined.Videocam, null, Modifier.size(18.dp)) },
                ) { Text("Video (MP4)") }
                SegmentedButton(
                    selected = state.mode == Mode.AUDIO,
                    onClick = { onMode(Mode.AUDIO) },
                    shape = SegmentedButtonDefaults.itemShape(1, 2),
                    icon = { Icon(Icons.Outlined.Audiotrack, null, Modifier.size(18.dp)) },
                ) { Text("Audio (MP3)") }
            }

            AnimatedVisibility(state.mode == Mode.VIDEO) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Quality.entries.forEach { q ->
                        FilterChip(
                            selected = state.quality == q,
                            onClick = { onQuality(q) },
                            label = { Text(q.label) },
                        )
                    }
                }
            }

            if (state.url != null) PreviewBlock(state)

            Button(
                onClick = onDownload,
                enabled = state.url != null,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(14.dp),
            ) {
                Icon(Icons.Outlined.Download, null)
                Spacer(Modifier.width(8.dp))
                Text(if (state.mode == Mode.AUDIO) "Download MP3" else "Download MP4")
            }
            Text(
                "Saves to $folderLabel",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun PreviewBlock(state: InputState) {
    val preview = state.preview
    Row(verticalAlignment = Alignment.CenterVertically) {
        Thumb(preview?.thumbnail, Modifier.size(width = 112.dp, height = 63.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            when {
                preview != null -> {
                    Text(
                        preview.title ?: "Untitled",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        listOfNotNull(preview.source, preview.uploader).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                state.probing -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("Looking up ${Links.siteName(state.url!!)} link…", style = MaterialTheme.typography.bodySmall)
                }
                state.probeError != null -> {
                    Text(Links.siteName(state.url!!), style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "Couldn't preview: ${state.probeError}. You can still try downloading.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                else -> Text(Links.siteName(state.url!!), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun Thumb(url: String?, modifier: Modifier, mode: Mode = Mode.VIDEO) {
    val image by produceState<ImageBitmap?>(url?.let { Thumbnails.cached(it) }, url) {
        value = url?.let { Thumbnails.load(it) }
    }
    Box(modifier.clip(RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
        Surface(color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxSize()) {}
        val bitmap = image
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                if (mode == Mode.AUDIO) Icons.Outlined.Audiotrack else Icons.Outlined.Videocam,
                null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun DownloadRow(
    item: DownloadItem,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onRemove: () -> Unit,
    onOpen: () -> Unit,
    onReveal: () -> Unit,
) {
    Card(
        onClick = { if (item.status == Status.DONE) onOpen() },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Thumb(item.thumbnail, Modifier.size(width = 96.dp, height = 54.dp), item.mode)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        item.title ?: item.savedName ?: item.url,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        statusLine(item),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (item.status == Status.FAILED) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                RowActions(item, onCancel, onRetry, onRemove, onOpen, onReveal)
            }
            if (!item.status.isTerminal) {
                Spacer(Modifier.height(10.dp))
                if (item.status == Status.DOWNLOADING && item.progress > 0f) {
                    LinearProgressIndicator(progress = { item.progress }, modifier = Modifier.fillMaxWidth())
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }
        }
    }
}

@Composable
private fun RowActions(
    item: DownloadItem,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onRemove: () -> Unit,
    onOpen: () -> Unit,
    onReveal: () -> Unit,
) {
    when (item.status) {
        Status.DONE -> Row {
            IconButton(onClick = onOpen) { Icon(Icons.Outlined.PlayArrow, "Open") }
            IconButton(onClick = onReveal) { Icon(Icons.Outlined.FolderOpen, "Show in folder") }
            IconButton(onClick = onRemove) { Icon(Icons.Outlined.Delete, "Remove from list") }
        }
        Status.FAILED, Status.CANCELED -> Row {
            IconButton(onClick = onRetry) { Icon(Icons.Outlined.Refresh, "Retry") }
            IconButton(onClick = onRemove) { Icon(Icons.Outlined.Delete, "Remove") }
        }
        else -> IconButton(onClick = onCancel) { Icon(Icons.Outlined.Close, "Cancel") }
    }
}

private fun statusLine(item: DownloadItem): String {
    val kind = if (item.mode == Mode.AUDIO) "MP3" else "MP4 · ${item.quality.label}"
    return when (item.status) {
        Status.QUEUED -> "$kind · Waiting…"
        Status.PREPARING -> "$kind · ${item.detail ?: "Starting…"}"
        Status.DOWNLOADING -> buildString {
            append("$kind · ${(item.progress * 100).toInt()}%")
            if (item.etaSeconds > 0) append(" · ${formatEta(item.etaSeconds)} left")
        }
        Status.CONVERTING, Status.SAVING -> "$kind · ${item.detail ?: "Finishing…"}"
        Status.DONE -> "$kind · Saved to ${item.savedPath?.let { File(it).parentFile?.name } ?: "MediaGrab"}"
        Status.FAILED -> item.error ?: "Failed"
        Status.CANCELED -> "$kind · Canceled"
    }
}

private fun formatEta(seconds: Long): String =
    if (seconds >= 3600) "%d:%02d:%02d".format(seconds / 3600, (seconds % 3600) / 60, seconds % 60)
    else "%d:%02d".format(seconds / 60, seconds % 60)

@Composable
private fun EmptyHint() {
    Column(
        Modifier.fillMaxWidth().padding(top = 24.dp, start = 8.dp, end = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text("Tip: just copy a link", style = MaterialTheme.typography.titleSmall)
        Text(
            "Copy a video's link in your browser, then switch to MediaGrab. The link is pasted in for you, ready to download.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
            Icon(Icons.Outlined.ErrorOutline, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(6.dp))
            Text(
                "Only download content you own or have permission to save.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
