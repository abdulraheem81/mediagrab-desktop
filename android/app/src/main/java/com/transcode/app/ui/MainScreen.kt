package com.transcode.app.ui

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Audiotrack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.transcode.app.Links
import com.transcode.app.ads.Ads
import com.transcode.app.ads.BannerAd
import com.transcode.app.ads.InterstitialAds
import com.transcode.app.engine.DownloadItem
import com.transcode.app.engine.Engine
import com.transcode.app.engine.Mode
import com.transcode.app.engine.Quality
import com.transcode.app.engine.Status
import com.transcode.app.engine.isTerminal

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(vm: MainViewModel, onPrivacyOptions: () -> Unit) {
    val input by vm.input.collectAsStateWithLifecycle()
    val downloads by vm.downloads.collectAsStateWithLifecycle()
    val engine by vm.engine.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val updating by vm.updating.collectAsStateWithLifecycle()
    val privacyRequired by Ads.privacyOptionsRequired.collectAsStateWithLifecycle()
    val canRequestAds by Ads.canRequestAds.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    val activity = context as? Activity

    LaunchedEffect(message) {
        message?.let {
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(it)
            vm.consumeMessage()
        }
    }

    // Preload an interstitial once ads are allowed, so it's ready when a download finishes.
    LaunchedEffect(canRequestAds) {
        if (canRequestAds) InterstitialAds.preload(context)
    }

    // Fire the (paced) interstitial each time a download newly reaches DONE while on screen.
    val seenDone = remember { mutableStateOf<Set<String>?>(null) }
    LaunchedEffect(downloads) {
        val doneNow = downloads.filter { it.status == Status.DONE }.map { it.id }.toSet()
        val previous = seenDone.value
        seenDone.value = doneNow
        if (previous != null && activity != null && (doneNow - previous).isNotEmpty()) {
            InterstitialAds.onDownloadFinished(activity)
        }
    }

    Scaffold(
        bottomBar = { BannerAd(Modifier.navigationBarsPadding()) },
        topBar = {
            TopAppBar(
                title = { Text("MediaGrab", fontWeight = FontWeight.Bold) },
                actions = {
                    var open by remember { mutableStateOf(false) }
                    IconButton(onClick = { open = true }) { Icon(Icons.Outlined.MoreVert, "Menu") }
                    DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                        DropdownMenuItem(
                            text = { Text(if (updating) "Updating engine…" else "Update download engine") },
                            enabled = !updating,
                            onClick = { open = false; vm.updateEngine() },
                        )
                        DropdownMenuItem(
                            text = { Text("Clear finished") },
                            onClick = { open = false; vm.clearFinished() },
                        )
                        if (privacyRequired) {
                            DropdownMenuItem(
                                text = { Text("Privacy & ad settings") },
                                onClick = { open = false; onPrivacyOptions() },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Engine: ${Engine.version(context) ?: "…"}") },
                            enabled = false,
                            onClick = {},
                        )
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { EngineBanner(engine) }
            item {
                InputCard(
                    state = input,
                    onText = vm::onTextChange,
                    onPaste = {
                        val clip = context.getSystemService(ClipboardManager::class.java)
                            ?.primaryClip?.takeIf { it.itemCount > 0 }
                            ?.getItemAt(0)?.coerceToText(context)?.toString()
                        if (Links.extract(clip) != null) vm.onTextChange(clip!!)
                        else vm.showMessage("No link found in the clipboard.")
                    },
                    onClear = vm::clearInput,
                    onMode = vm::setMode,
                    onQuality = vm::setQuality,
                    onDownload = vm::download,
                )
            }
            if (downloads.isEmpty()) {
                item { EmptyHint() }
            } else {
                item {
                    Text(
                        "Downloads",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                items(downloads, key = { it.id }) { item ->
                    DownloadRow(
                        item = item,
                        onCancel = { vm.cancel(item.id) },
                        onRetry = { vm.retry(item.id) },
                        onRemove = { vm.remove(item.id) },
                        onOpen = { open(context, item) },
                        onShare = { share(context, item) },
                    )
                }
            }
        }
    }
}

@Composable
private fun EngineBanner(state: Engine.State) {
    when (state) {
        Engine.State.Ready -> Unit
        Engine.State.Starting, Engine.State.Updating -> Surface(
            color = MaterialTheme.colorScheme.secondaryContainer,
            shape = RoundedCornerShape(12.dp),
        ) {
            Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(12.dp))
                Text(
                    if (state == Engine.State.Updating) "Updating the download engine…"
                    else "Preparing the download engine (first launch only)…",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        is Engine.State.Failed -> Surface(
            color = MaterialTheme.colorScheme.errorContainer,
            shape = RoundedCornerShape(12.dp),
        ) {
            Text(
                "The download engine failed to start: ${state.message}",
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun InputCard(
    state: InputState,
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
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("https://…") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (state.url != null) onDownload() }),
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
        }
    }
}

@Composable
private fun PreviewBlock(state: InputState) {
    val preview = state.preview
    Row(verticalAlignment = Alignment.CenterVertically) {
        Thumb(preview?.thumbnail, Modifier.size(width = 96.dp, height = 54.dp))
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
    Box(
        modifier.clip(RoundedCornerShape(8.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Surface(color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxSize()) {}
        if (url != null) {
            AsyncImage(
                model = url,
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
    onShare: () -> Unit,
) {
    Card(
        onClick = { if (item.status == Status.DONE) onOpen() },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Thumb(item.thumbnail, Modifier.size(width = 80.dp, height = 45.dp), item.mode)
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
                RowActions(item, onCancel, onRetry, onRemove, onOpen, onShare)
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
    onShare: () -> Unit,
) {
    when (item.status) {
        Status.DONE -> Row {
            IconButton(onClick = onOpen) { Icon(Icons.Outlined.PlayArrow, "Open") }
            IconButton(onClick = onShare) { Icon(Icons.Outlined.Share, "Share") }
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
        Status.DONE -> "$kind · Saved to ${if (item.mode == Mode.AUDIO) "Music" else "Movies"}/MediaGrab"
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
        Text("Tip: share straight from other apps", style = MaterialTheme.typography.titleSmall)
        Text(
            "In YouTube, Facebook, Instagram or TikTok, tap Share → MediaGrab. The link lands here, ready to download.",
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

private fun mimeFor(item: DownloadItem) = if (item.mode == Mode.AUDIO) "audio/*" else "video/*"

private fun open(context: Context, item: DownloadItem) {
    val uri = item.savedUri?.let(Uri::parse) ?: return
    val intent = Intent(Intent.ACTION_VIEW)
        .setDataAndType(uri, mimeFor(item))
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        android.widget.Toast.makeText(context, "No app found to open this file", android.widget.Toast.LENGTH_SHORT).show()
    }
}

private fun share(context: Context, item: DownloadItem) {
    val uri = item.savedUri?.let(Uri::parse) ?: return
    val send = Intent(Intent.ACTION_SEND)
        .setType(mimeFor(item))
        .putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(send, "Share").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}
