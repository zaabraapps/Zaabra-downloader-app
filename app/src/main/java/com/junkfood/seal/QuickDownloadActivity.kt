package com.junkfood.seal

import android.content.Intent
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.VideoFile
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.junkfood.seal.download.DownloaderV2
import com.junkfood.seal.download.TaskFactory
import com.junkfood.seal.ui.common.AsyncImageImpl
import com.junkfood.seal.ui.common.LocalDarkTheme
import com.junkfood.seal.ui.common.SettingsProvider
import com.junkfood.seal.ui.theme.SealTheme
import com.junkfood.seal.ui.page.downloadv2.configure.DownloadDialogViewModel
import com.junkfood.seal.util.DownloadUtil
import com.junkfood.seal.util.Format
import com.junkfood.seal.util.VideoInfo
import com.junkfood.seal.util.matchUrlFromSharedText
import com.junkfood.seal.util.setLanguage
import com.junkfood.seal.util.toFileSizeText
import kotlinx.coroutines.runBlocking
import org.koin.android.ext.android.inject
import org.koin.androidx.viewmodel.ext.android.getViewModel

class QuickDownloadActivity : ComponentActivity() {
    private val sharedUrl = mutableStateOf("")
    private lateinit var viewModel: DownloadDialogViewModel
    private val downloader: DownloaderV2 by inject()

    private fun Intent.getSharedURL(): String? =
        when (action) {
            Intent.ACTION_VIEW -> dataString
            Intent.ACTION_SEND -> {
                val sharedText =
                    getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
                        ?: clipData?.getItemAt(0)?.coerceToText(this@QuickDownloadActivity)?.toString()
                        ?: dataString
                sharedText?.let(::matchUrlFromSharedText)
            }
            else -> null
        }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.getSharedURL()?.let { sharedUrl.value = it }
    }

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        intent.getSharedURL()?.let { sharedUrl.value = it }
        if (sharedUrl.value.isEmpty()) {
            finish()
            return
        }

        viewModel = getViewModel()
        enableEdgeToEdge()
        window.setBackgroundDrawable(ColorDrawable(0))
        window.setLayout(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
        )
        if (android.os.Build.VERSION.SDK_INT < 33) {
            runBlocking {
                setLanguage(com.junkfood.seal.util.PreferenceUtil.getLocaleFromPreference())
            }
        }

        setContent {
            val url by remember { sharedUrl }
            val preferences = remember { DownloadUtil.DownloadPreferences.createFromPreferences() }
            val previewState by viewModel.previewStateFlow.collectAsStateWithLifecycle()

            LaunchedEffect(url) {
                if (url.isNotEmpty()) viewModel.previewUrl(url, preferences)
            }

            SettingsProvider(calculateWindowSizeClass(this).widthSizeClass) {
                SealTheme(
                    darkTheme = LocalDarkTheme.current.isDarkTheme(),
                    isHighContrastModeEnabled = LocalDarkTheme.current.isHighContrastModeEnabled,
                ) {
                    BackHandler { finish() }
                    var showSheet by remember { mutableStateOf(false) }
                    LaunchedEffect(Unit) { showSheet = true }
                    Box(Modifier.fillMaxSize()) {
                        Box(
                            Modifier.fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.38f))
                                .clickable(onClick = { finish() })
                        )
                        AnimatedVisibility(
                            visible = showSheet,
                            modifier = Modifier.align(Alignment.BottomCenter),
                            enter =
                                slideInVertically(
                                    animationSpec = tween(180),
                                    initialOffsetY = { it },
                                ) + fadeIn(animationSpec = tween(120)),
                        ) {
                            Surface(
                                modifier = Modifier.fillMaxWidth().navigationBarsPadding(),
                                shape =
                                    RoundedCornerShape(
                                        topStart = 24.dp,
                                        topEnd = 24.dp,
                                    ),
                                color = MaterialTheme.colorScheme.surface,
                                tonalElevation = 3.dp,
                            ) {
                                QuickDownloadSheet(
                                    url = url,
                                    state = previewState,
                                    onRetry = { viewModel.previewUrl(url, preferences) },
                                    onDownload = { info, formats ->
                                        downloader.enqueue(
                                            TaskFactory.createWithConfigurations(
                                                videoInfo = info,
                                                formatList = formats,
                                                videoClips = emptyList(),
                                                splitByChapter = false,
                                                newTitle = "",
                                                selectedSubtitles = emptyList(),
                                                selectedAutoCaptions = emptyList(),
                                            )
                                        )
                                        finish()
                                    },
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
private fun QuickDownloadSheet(
    url: String,
    state: DownloadDialogViewModel.PreviewState,
    onRetry: () -> Unit,
    onDownload: (VideoInfo, List<Format>) -> Unit,
) {
    val info = state.info
    val formats = info?.formats.orEmpty()
    val videoFormats =
        remember(info) {
            val available = formats.filter { it.containsVideo() && it.formatId != null }
            val videoOnly = available.filter { it.isVideoOnly() }
            (videoOnly.ifEmpty { available }).sortedWith(
                compareByDescending<Format> { it.height ?: it.resolution?.substringAfter('x')?.toDoubleOrNull() ?: 0.0 }
                    .thenByDescending { it.tbr ?: 0.0 }
            )
        }
    val audioFormats =
        remember(info) {
            formats
                .filter { it.isAudioOnly() && it.formatId != null }
                .sortedByDescending { it.abr ?: it.tbr ?: 0.0 }
        }
    var selectedVideoId by remember(info) { mutableStateOf(videoFormats.firstOrNull()?.formatId) }
    var selectedAudioId by remember(info) { mutableStateOf(audioFormats.firstOrNull()?.formatId) }
    val selectedVideo = videoFormats.firstOrNull { it.formatId == selectedVideoId }
    val selectedAudio = audioFormats.firstOrNull { it.formatId == selectedAudioId }

    Column(
        modifier =
            Modifier.fillMaxWidth()
                .heightIn(max = 640.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
    ) {
        when {
            state.loading -> {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 56.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(16.dp))
                    Text(stringResource(R.string.fetching_info))
                }
            }
            state.error != null -> {
                Text(
                    text = stringResource(R.string.fetch_info_error_msg),
                    style = MaterialTheme.typography.titleMedium,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = state.error.localizedMessage.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(16.dp))
                OutlinedButton(onClick = onRetry) { Text(stringResource(R.string.retry)) }
            }
            info != null -> {
                QuickMediaHeader(info)
                Spacer(Modifier.height(18.dp))
                Text(stringResource(R.string.video), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                if (videoFormats.isEmpty()) {
                    Text(
                        text = stringResource(R.string.no_formats_available),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                videoFormats.forEach { format ->
                    QuickFormatRow(
                        format = format,
                        duration = info.duration ?: 0.0,
                        selected = format.formatId == selectedVideoId,
                        icon = { Icon(Icons.Outlined.VideoFile, contentDescription = null) },
                        onClick = {
                            selectedVideoId =
                                if (selectedVideoId == format.formatId) null else format.formatId
                        },
                    )
                }

                Spacer(Modifier.height(16.dp))
                Text(stringResource(R.string.audio), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                if (audioFormats.isEmpty()) {
                    Text(
                        text = stringResource(R.string.no_formats_available),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                audioFormats.forEach { format ->
                    QuickFormatRow(
                        format = format,
                        duration = info.duration ?: 0.0,
                        selected = format.formatId == selectedAudioId,
                        icon = { Icon(Icons.Outlined.AudioFile, contentDescription = null) },
                        onClick = { selectedAudioId = format.formatId },
                    )
                }

                Spacer(Modifier.height(20.dp))
                Button(
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                    enabled = selectedVideo != null || selectedAudio != null,
                    onClick = {
                        val selectedFormats =
                            buildList {
                                selectedVideo?.let(::add)
                                if (selectedVideo?.containsAudio() != true) {
                                    selectedAudio?.let(::add)
                                }
                            }
                        onDownload(info, selectedFormats)
                    },
                ) {
                    Text(stringResource(R.string.download))
                }
            }
            else -> {
                Text(url, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun QuickMediaHeader(info: VideoInfo) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        AsyncImageImpl(
            model = info.thumbnail,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier =
                Modifier.size(width = 112.dp, height = 72.dp)
                    .clip(RoundedCornerShape(16.dp)),
        )
        Spacer(Modifier.width(14.dp))
        Column {
            Text(
                text = info.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = info.uploader.orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun QuickFormatRow(
    format: Format,
    duration: Double,
    selected: Boolean,
    icon: @Composable () -> Unit,
    onClick: () -> Unit,
) {
    val quality =
        format.resolution
            ?: format.formatNote
            ?: format.format?.substringAfter(" - ")?.substringBefore(" (")
            ?: format.formatId.orEmpty()
    val sizeBytes = format.fileSize ?: format.fileSizeApprox ?: format.tbr?.times(duration * 125)
    val size = sizeBytes?.toFileSizeText() ?: stringResource(R.string.unknown)
    Surface(
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp).clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color =
            if (selected) MaterialTheme.colorScheme.secondaryContainer
            else MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = if (selected) 1.dp else 0.dp,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            icon()
            Spacer(Modifier.width(12.dp))
            Text(
                text = quality,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = size,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
