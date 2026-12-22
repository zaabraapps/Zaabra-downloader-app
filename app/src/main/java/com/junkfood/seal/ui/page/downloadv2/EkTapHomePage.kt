package com.junkfood.seal.ui.page.downloadv2

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.junkfood.seal.R
import com.junkfood.seal.database.objects.DownloadedVideoInfo
import com.junkfood.seal.download.DownloaderV2
import com.junkfood.seal.download.Task
import com.junkfood.seal.download.Task.DownloadState.Completed
import com.junkfood.seal.download.Task.DownloadState.Canceled
import com.junkfood.seal.download.Task.DownloadState.Error
import com.junkfood.seal.download.Task.DownloadState.FetchingInfo
import com.junkfood.seal.download.Task.DownloadState.Paused
import com.junkfood.seal.download.Task.DownloadState.ReadyWithInfo
import com.junkfood.seal.download.Task.DownloadState.Running
import com.junkfood.seal.ui.page.downloadv2.configure.DownloadDialogViewModel
import com.junkfood.seal.util.AUDIO_QUALITY
import com.junkfood.seal.util.DatabaseUtil
import com.junkfood.seal.util.DownloadUtil
import com.junkfood.seal.util.FileUtil
import com.junkfood.seal.util.PreferenceUtil
import com.junkfood.seal.util.PreferenceUtil.getBoolean
import com.junkfood.seal.util.PreferenceUtil.updateInt
import com.junkfood.seal.util.PreferenceUtil.updateBoolean
import com.junkfood.seal.util.RES_360P
import com.junkfood.seal.util.RES_1080P
import com.junkfood.seal.util.RES_480P
import com.junkfood.seal.util.RES_720P
import com.junkfood.seal.util.RES_HIGHEST
import com.junkfood.seal.util.DownloadType
import com.junkfood.seal.util.HIGH
import com.junkfood.seal.util.MEDIUM
import com.junkfood.seal.util.LOW
import com.junkfood.seal.util.NOT_SPECIFIED
import com.junkfood.seal.util.EXTRACT_AUDIO
import com.junkfood.seal.util.VIDEO_QUALITY
import com.junkfood.seal.util.matchUrlFromSharedText
import com.junkfood.seal.util.makeToast
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.delay
import org.koin.compose.koinInject

private val VideoQualities =
    listOf(
        "Best" to RES_HIGHEST,
        "1080p" to RES_1080P,
        "720p" to RES_720P,
        "480p" to RES_480P,
        "360p" to RES_360P,
    )

private val AudioQualities =
    listOf(
        "Best" to NOT_SPECIFIED,
        "192 kbps" to HIGH,
        "128 kbps" to MEDIUM,
        "64 kbps" to LOW,
    )

@Composable
fun EkTapHomePage(
    dialogViewModel: DownloadDialogViewModel,
    onOpenSettings: () -> Unit,
    onOpenDownloads: () -> Unit,
    downloader: DownloaderV2 = koinInject(),
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val sharedUrl by dialogViewModel.sharedUrlFlow.collectAsStateWithLifecycle()
    val previewState by dialogViewModel.previewStateFlow.collectAsStateWithLifecycle()
    val downloadHistory by
        remember {
            DatabaseUtil.getDownloadHistoryFlow().map {
                it.sortedByDescending(DownloadedVideoInfo::id).take(4)
            }
        }
            .collectAsStateWithLifecycle(emptyList())
    val taskStates = downloader.getTaskStateMap()

    var url by rememberSaveable { mutableStateOf("") }
    var activeTaskId by rememberSaveable { mutableStateOf<String?>(null) }
    var audioOnly by rememberSaveable { mutableStateOf(EXTRACT_AUDIO.getBoolean()) }
    var selectedVideoQuality by
        rememberSaveable { mutableStateOf(PreferenceUtil.getVideoResolution()) }
    var selectedAudioQuality by
        rememberSaveable { mutableStateOf(PreferenceUtil.getAudioQuality()) }

    val pasteCopiedLink = {
        val copiedText = clipboard.getText()?.text.orEmpty()
        val pastedUrl = matchUrlFromSharedText(copiedText)
        if (pastedUrl.isNullOrBlank()) {
            context.makeToast(R.string.paste_fail_msg)
        } else {
            url = pastedUrl
        }
    }

    LaunchedEffect(sharedUrl) {
        sharedUrl?.let {
            url = it
            activeTaskId = null
            dialogViewModel.clearSharedUrl()
        }
    }

    LaunchedEffect(url, audioOnly) {
        val cleanUrl = url.trim()
        val parsedUrl = Uri.parse(cleanUrl)
        val isWebUrl =
            parsedUrl.scheme in setOf("http", "https") && !parsedUrl.host.isNullOrBlank()
        if (isWebUrl) {
            dialogViewModel.clearPreview()
            delay(450)
            dialogViewModel.previewUrl(
                url = cleanUrl,
                preferences =
                    DownloadUtil.DownloadPreferences.createFromPreferences().copy(
                        extractAudio = audioOnly,
                        videoResolution = selectedVideoQuality,
                        audioQuality = selectedAudioQuality,
                    ),
            )
        } else {
            dialogViewModel.clearPreview()
        }
    }

    val currentPreview = previewState.takeIf { it.url == url.trim() }
    val previewInfo = currentPreview?.info
    val activeEntry =
        taskStates.entries.firstOrNull {
            it.key.id == activeTaskId && it.key.url == url.trim()
        }
    val activeTask = activeEntry?.key
    val activeState = activeEntry?.value
    val downloadState = activeState?.downloadState
    val activeViewState = activeState?.viewState
    val displayViewState =
        activeState?.videoInfo?.let { Task.ViewState.fromVideoInfo(it) }
            ?: previewInfo?.let { Task.ViewState.fromVideoInfo(it) }
            ?: activeViewState
            ?: currentPreview?.let { Task.ViewState(url = url) }

    Scaffold(
        topBar = {
            Row(
                modifier =
                    Modifier.fillMaxWidth()
                        .statusBarsPadding()
                        .padding(start = 24.dp, end = 12.dp, top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                IconButton(onClick = onOpenSettings, modifier = Modifier.size(56.dp)) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = stringResource(R.string.settings),
                    )
                }
            }
        },
    ) { insets ->
        Column(
            modifier =
                Modifier.fillMaxWidth()
                    .padding(insets)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.ektap_heading),
                    style = MaterialTheme.typography.headlineMedium,
                )
                Text(
                    text = stringResource(R.string.ektap_subtitle),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Card(
                modifier =
                    Modifier.fillMaxWidth().animateContentSize(animationSpec = tween(180)),
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Text(
                        text = stringResource(R.string.paste_link_heading),
                        style = MaterialTheme.typography.titleLarge,
                    )
                    OutlinedTextField(
                        value = url,
                        onValueChange = {
                            url = it
                            if (it.trim() != activeTask?.url) activeTaskId = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text(stringResource(R.string.paste_link_hint)) },
                        singleLine = true,
                        shape = RoundedCornerShape(18.dp),
                    )
                    FilledTonalButton(
                        onClick = pasteCopiedLink,
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                    ) {
                        Icon(Icons.Outlined.ContentPaste, contentDescription = null)
                        Text(
                            text = stringResource(R.string.paste_copied_link),
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                }
            }

            if (displayViewState != null &&
                (activeTask != null || currentPreview?.info != null || currentPreview?.loading == true ||
                    currentPreview?.error != null)
            ) {
                Card(
                    modifier =
                        Modifier.fillMaxWidth().animateContentSize(animationSpec = tween(180)),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (!displayViewState.thumbnailUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = displayViewState.thumbnailUrl,
                                contentDescription = null,
                                modifier = Modifier.fillMaxWidth().height(190.dp),
                                contentScale = ContentScale.Crop,
                            )
                        }
                        Text(
                            text = displayViewState.title.ifBlank { displayViewState.url },
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        when (val state = downloadState) {
                            is FetchingInfo -> {
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                Text(stringResource(R.string.fetching_info))
                            }
                            ReadyWithInfo -> {
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                Text(stringResource(R.string.downloading_indicator_text))
                            }
                            is Running -> {
                                if (state.progress >= 0f) {
                                    LinearProgressIndicator(
                                        progress = { state.progress.coerceIn(0f, 1f) },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                } else {
                                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                }
                                Text(
                                    text =
                                        state.progressText.ifBlank {
                                            stringResource(R.string.downloading_indicator_text)
                                        }
                                )
                            }
                            is Error -> {
                                Text(
                                    text =
                                        state.throwable.localizedMessage
                                            ?: stringResource(R.string.download_error_msg),
                                    color = MaterialTheme.colorScheme.error,
                                )
                                Button(
                                    onClick = { activeTask?.let(downloader::restart) },
                                    modifier = Modifier.fillMaxWidth().height(56.dp),
                                ) {
                                    Text(stringResource(R.string.retry))
                                }
                            }
                            is Completed -> {
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    FilledTonalButton(
                                        onClick = {
                                            state.filePath?.let { path ->
                                                FileUtil.openFile(path) {
                                                    context.makeToast(R.string.file_unavailable)
                                                }
                                            }
                                        },
                                        enabled = state.filePath != null,
                                        modifier = Modifier.weight(1f).height(56.dp),
                                    ) {
                                        Icon(Icons.Outlined.PlayArrow, contentDescription = null)
                                        Text(stringResource(R.string.play))
                                    }
                                    Button(
                                        onClick = {
                                            FileUtil.createIntentForSharingFile(state.filePath)?.let {
                                                context.startActivity(
                                                    Intent.createChooser(
                                                        it,
                                                        context.getString(R.string.share),
                                                    )
                                                )
                                            }
                                        },
                                        enabled = state.filePath != null,
                                        modifier = Modifier.weight(1f).height(56.dp),
                                    ) {
                                        Icon(Icons.Outlined.Share, contentDescription = null)
                                        Text(stringResource(R.string.share))
                                    }
                                }
                            }
                            is Canceled -> {
                                Text(stringResource(R.string.task_canceled))
                                Button(
                                    onClick = { activeTask?.let(downloader::restart) },
                                    modifier = Modifier.fillMaxWidth().height(56.dp),
                                ) {
                                    Text(stringResource(R.string.retry))
                                }
                            }
                            is Paused -> {
                                Text(stringResource(R.string.pause))
                                Button(
                                    onClick = { activeTask?.let(downloader::restart) },
                                    modifier = Modifier.fillMaxWidth().height(56.dp),
                                ) {
                                    Text(stringResource(R.string.resume))
                                }
                            }
                            else -> {
                                when {
                                    activeTask != null -> {
                                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                        Text(stringResource(R.string.fetching_info))
                                    }
                                    currentPreview?.loading == true -> {
                                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                        Text(stringResource(R.string.fetching_info))
                                    }
                                    currentPreview?.error != null -> {
                                        Text(
                                            text =
                                                currentPreview.error.localizedMessage
                                                    ?: stringResource(R.string.fetch_info_error_msg),
                                            color = MaterialTheme.colorScheme.error,
                                        )
                                        Button(
                                            onClick = {
                                                dialogViewModel.previewUrl(
                                                    url = url.trim(),
                                                    preferences =
                                                        DownloadUtil.DownloadPreferences
                                                            .createFromPreferences()
                                                            .copy(
                                                                extractAudio = audioOnly,
                                                                videoResolution = selectedVideoQuality,
                                                                audioQuality = selectedAudioQuality,
                                                            ),
                                                )
                                            },
                                            modifier = Modifier.fillMaxWidth().height(56.dp),
                                        ) {
                                            Text(stringResource(R.string.retry))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (previewInfo != null && activeTask == null) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    colors =
                        CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        ),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.download_type),
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            FilterChip(
                                selected = !audioOnly,
                                onClick = {
                                    audioOnly = false
                                    EXTRACT_AUDIO.updateBoolean(false)
                                    PreferenceUtil.updateDownloadType(DownloadType.Video)
                                },
                                label = { Text(stringResource(R.string.video)) },
                            )
                            FilterChip(
                                selected = audioOnly,
                                onClick = {
                                    audioOnly = true
                                    EXTRACT_AUDIO.updateBoolean(true)
                                    PreferenceUtil.updateDownloadType(DownloadType.Audio)
                                },
                                label = { Text(stringResource(R.string.audio)) },
                            )
                        }
                        Text(
                            text = stringResource(R.string.quality),
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Row(
                            modifier =
                                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            val qualities = if (audioOnly) AudioQualities else VideoQualities
                            qualities.forEach { (label, quality) ->
                                val selected =
                                    if (audioOnly) selectedAudioQuality == quality
                                    else selectedVideoQuality == quality
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        if (audioOnly) {
                                            selectedAudioQuality = quality
                                            AUDIO_QUALITY.updateInt(quality)
                                        } else {
                                            selectedVideoQuality = quality
                                            VIDEO_QUALITY.updateInt(quality)
                                        }
                                    },
                                    label = { Text(label) },
                                )
                            }
                        }
                    }
                }
                Button(
                    onClick = {
                        val cleanUrl = url.trim()
                        if (cleanUrl.isNotEmpty()) {
                            val preferences =
                                DownloadUtil.DownloadPreferences.createFromPreferences().copy(
                                    extractAudio = audioOnly,
                                    videoResolution = selectedVideoQuality,
                                    audioQuality = selectedAudioQuality,
                                )
                            val task = Task(url = cleanUrl, preferences = preferences)
                            activeTaskId = task.id
                                downloader.enqueue(
                                    task,
                                    Task.State(
                                        downloadState = ReadyWithInfo,
                                        videoInfo = previewInfo,
                                        viewState = Task.ViewState.fromVideoInfo(previewInfo),
                                    ),
                                )
                        }
                    },
                    enabled = url.isNotBlank() && previewState.url == url.trim(),
                    modifier =
                        Modifier.fillMaxWidth()
                            .height(60.dp)
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                            Color(0xFF8B3DDB),
                                            Color(0xFFF04AA4),
                                    )
                                ),
                                RoundedCornerShape(22.dp),
                            ),
                    shape = RoundedCornerShape(22.dp),
                    colors =
                        ButtonDefaults.buttonColors(
                            containerColor = Color.Transparent,
                            contentColor = Color.White,
                        ),
                ) {
                    Text(
                        text = stringResource(R.string.download),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }

            if (downloadHistory.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.recent_downloads),
                        style = MaterialTheme.typography.titleLarge,
                    )
                    TextButton(onClick = onOpenDownloads, modifier = Modifier.height(48.dp)) {
                        Text(stringResource(R.string.see_all))
                    }
                }
                downloadHistory.forEach { item ->
                    RecentDownloadCard(item = item, onClick = onOpenDownloads)
                }
            }
        }
    }
}

@Composable
private fun RecentDownloadCard(item: DownloadedVideoInfo, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            AsyncImage(
                model = item.thumbnailUrl,
                contentDescription = null,
                modifier = Modifier.size(width = 92.dp, height = 68.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.videoTitle,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = item.videoAuthor,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
