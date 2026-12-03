package com.julius.puretubedl

import android.Manifest
import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.media3.ui.PlayerView
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.File
import java.util.Locale

private const val PURETUBE_HOME_URL = "https://www.youtube.com/"

private val mp4Qualities = listOf("Best", "1080p", "720p", "480p")
private val mp3Qualities = listOf("320k", "192k", "128k")

class MainActivity : ComponentActivity() {

    private var engineReady = false
    private var ytDlpUpdatedThisSession = false

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        try {
            YoutubeDL.getInstance().init(applicationContext)
            FFmpeg.getInstance().init(applicationContext)
            engineReady = true
        } catch (_: Exception) {
            engineReady = false
        }

        val darkColors = darkColorScheme(
            primary = Color(0xFFFF7A00),
            background = Color(0xFF14171D),
            surface = Color(0xFF1C2028)
        )

        setContent {
            MaterialTheme(colorScheme = darkColors) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    PureTubeScreen(
                        engineReady = engineReady,
                        onDownload = { rawUrl, isMp3, quality, onProgress, onStatus ->
                            downloadMedia(rawUrl, isMp3, quality, onProgress, onStatus)
                        }
                    )
                }
            }
        }
    }

    private fun cleanDownloadUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        return try {
            val uri = Uri.parse(trimmed)
            val host = uri.host?.lowercase() ?: ""
            if (host.contains("youtube.com") || host.contains("youtu.be")) {
                val videoId = when {
                    host.contains("youtu.be") -> uri.lastPathSegment
                    uri.path?.startsWith("/shorts/") == true -> uri.pathSegments.getOrNull(1)
                    else -> uri.getQueryParameter("v")
                }
                if (!videoId.isNullOrBlank()) {
                    "https://www.youtube.com/watch?v=$videoId"
                } else {
                    trimmed
                }
            } else {
                trimmed
            }
        } catch (_: Exception) {
            trimmed
        }
    }

    private fun buildMp4FormatSelector(quality: String): String {
        return when (quality) {
            "1080p" -> "bestvideo[height<=1080][ext=mp4]+bestaudio[ext=m4a]/bestvideo[height<=1080]+bestaudio/best[height<=1080]/best"
            "720p" -> "bestvideo[height<=720][ext=mp4]+bestaudio[ext=m4a]/bestvideo[height<=720]+bestaudio/best[height<=720]/best"
            "480p" -> "bestvideo[height<=480][ext=mp4]+bestaudio[ext=m4a]/bestvideo[height<=480]+bestaudio/best[height<=480]/best"
            else -> "bestvideo[ext=mp4]+bestaudio[ext=m4a]/best[ext=mp4]/best"
        }
    }

    private fun mapMp3Quality(quality: String): String {
        return when (quality) {
            "320k" -> "320K"
            "192k" -> "192K"
            "128k" -> "128K"
            else -> "0"
        }
    }

    private suspend fun downloadMedia(
        rawUrl: String,
        isMp3: Boolean,
        quality: String,
        onProgress: (Float) -> Unit,
        onStatus: (String) -> Unit
    ) {
        withContext(Dispatchers.IO) {
            try {
                if (!engineReady) {
                    YoutubeDL.getInstance().init(applicationContext)
                    FFmpeg.getInstance().init(applicationContext)
                    engineReady = true
                }

                if (!ytDlpUpdatedThisSession) {
                    withContext(Dispatchers.Main) {
                        onStatus("Updating yt-dlp engine...")
                        onProgress(0.03f)
                    }
                    try {
                        YoutubeDL.getInstance().updateYoutubeDL(
                            applicationContext,
                            YoutubeDL.UpdateChannel.STABLE
                        )
                    } catch (_: Exception) {
                        // Proceed with bundled binary if update check fails
                    }
                    ytDlpUpdatedThisSession = true
                }

                val targetUrl = cleanDownloadUrl(rawUrl)
                val outDir = getJuliusTubeDownloadDir()
                if (!outDir.exists()) {
                    outDir.mkdirs()
                }

                val request = YoutubeDLRequest(targetUrl).apply {
                    addOption("--no-playlist")
                    addOption("--no-overwrites")
                    addOption("--extractor-args", "youtube:player_client=default,-android_creator")
                    addOption("-o", File(outDir, "%(title)s.%(ext)s").absolutePath)
                    if (isMp3) {
                        addOption("-x")
                        addOption("--audio-format", "mp3")
                        addOption("--audio-quality", mapMp3Quality(quality))
                    } else {
                        addOption("-f", buildMp4FormatSelector(quality))
                        addOption("--merge-output-format", "mp4")
                    }
                }

                withContext(Dispatchers.Main) {
                    onStatus("Downloading ($quality) to Downloads/JuliusTube...")
                    onProgress(0.08f)
                }

                YoutubeDL.getInstance().execute(request) { progress, _, line ->
                    val normalized = (progress / 100f).coerceIn(0f, 1f)
                    runOnUiThread {
                        onProgress(normalized)
                        if (!line.isNullOrBlank()) {
                            onStatus(line.take(90))
                        }
                    }
                }

                withContext(Dispatchers.Main) {
                    onProgress(1f)
                    onStatus("Saved ($quality) in Downloads/JuliusTube!")
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    onStatus("Error: ${e.message ?: "Download failed"}")
                }
            }
        }
    }
}

private fun getJuliusTubeDownloadDir(): File {
    val publicDownloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
    return File(publicDownloads, "JuliusTube")
}

private fun loadDownloadedMediaFiles(): List<File> {
    val dir = getJuliusTubeDownloadDir()
    if (!dir.exists() || !dir.isDirectory) return emptyList()
    return dir.listFiles()
        ?.filter { file ->
            file.isFile && file.length() > 0L && (
                file.extension.equals("mp3", ignoreCase = true) ||
                    file.extension.equals("mp4", ignoreCase = true)
                )
        }
        ?.sortedByDescending { it.lastModified() }
        ?: emptyList()
}

private fun formatFileSizeMb(bytes: Long): String {
    val mb = bytes / (1024.0 * 1024.0)
    return String.format(Locale.US, "%.1f MB", mb)
}

private val blockedDomains = listOf(
    "doubleclick.net",
    "googlesyndication.com",
    "googleadservices.com",
    "adservice.google.",
    "pagead2.googlesyndication.com",
    "video-ad-stats.googlesyndication.com",
    "adnxs.com",
    "taboola.com",
    "outbrain.com",
    "popads.net",
    "propellerads.com"
)

private fun isAdUrl(url: String?): Boolean {
    if (url.isNullOrBlank()) return false
    val lower = url.lowercase()
    return blockedDomains.any { lower.contains(it) }
}

private const val PURETUBE_CLEANUP_JS = """
(function() {
  const styleId = 'puretube-clean-style';
  if (!document.getElementById(styleId)) {
    const style = document.createElement('style');
    style.id = styleId;
    style.textContent = `
      ytm-app-upsell,
      .mobile-topbar-header-content .ytm-pivot-bar-item-renderer[href*="app"],
      [data-target-id="engagement-panel-structured-description"] + ytm-promoted-sparkles-web-renderer,
      ytm-promoted-sparkles-web-renderer,
      ytm-promoted-video-renderer,
      ytd-display-ad-renderer,
      ytd-promoted-sparkles-web-renderer {
        display: none !important;
      }
    `;
    document.head.appendChild(style);
  }
})();
"""

@OptIn(UnstableApi::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun PureTubeScreen(
    engineReady: Boolean,
    onDownload: suspend (String, Boolean, String, (Float) -> Unit, (String) -> Unit) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedTab by remember { mutableIntStateOf(0) }
    var urlInput by remember { mutableStateOf(PURETUBE_HOME_URL) }
    var currentPageUrl by remember { mutableStateOf(PURETUBE_HOME_URL) }
    var formatIdx by remember { mutableIntStateOf(0) }
    var selectedMp4Quality by remember { mutableStateOf("Best") }
    var selectedMp3Quality by remember { mutableStateOf("320k") }
    var progress by remember { mutableFloatStateOf(0f) }
    var statusText by remember {
        mutableStateOf(if (engineReady) "PureTube Ready — select quality & download" else "Initializing downloader engine...")
    }
    var isDownloading by remember { mutableStateOf(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    var downloadedFiles by remember { mutableStateOf(loadDownloadedMediaFiles()) }
    var activeMediaFile by remember { mutableStateOf<File?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var mediaController by remember { mutableStateOf<MediaController?>(null) }

    DisposableEffect(context) {
        val sessionToken = SessionToken(context, ComponentName(context, MediaPlaybackService::class.java))
        val future: ListenableFuture<MediaController> = MediaController.Builder(context, sessionToken).buildAsync()
        var listener: Player.Listener? = null

        future.addListener({
            if (!future.isCancelled) {
                val controller = future.get()
                mediaController = controller
                val playerListener = object : Player.Listener {
                    override fun onIsPlayingChanged(playing: Boolean) {
                        isPlaying = playing
                    }
                }
                listener = playerListener
                controller.addListener(playerListener)
                isPlaying = controller.isPlaying
            }
        }, MoreExecutors.directExecutor())

        onDispose {
            listener?.let { mediaController?.removeListener(it) }
            MediaController.releaseFuture(future)
            mediaController = null
        }
    }

    LaunchedEffect(selectedTab, isDownloading) {
        if (selectedTab == 1 || !isDownloading) {
            downloadedFiles = loadDownloadedMediaFiles()
        }
    }

    fun playMediaFile(file: File) {
        val controller = mediaController ?: return
        activeMediaFile = file
        val mediaItem = MediaItem.fromUri(Uri.fromFile(file))
        controller.setMediaItem(mediaItem)
        controller.prepare()
        controller.play()
        statusText = "Playing (background-ready): ${file.name}"
    }

    val activeQualities = if (formatIdx == 1) mp3Qualities else mp4Qualities
    val activeQuality = if (formatIdx == 1) selectedMp3Quality else selectedMp4Quality

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(10.dp)
    ) {
        Text(
            text = "PURETUBE (AD-BLOCK + OFFLINE DL)",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary
        )

        Spacer(modifier = Modifier.height(6.dp))

        TabRow(selectedTabIndex = selectedTab) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("Browser & DL") }
            )
            Tab(
                selected = selectedTab == 1,
                onClick = {
                    downloadedFiles = loadDownloadedMediaFiles()
                    selectedTab = 1
                },
                text = { Text("Downloads (${downloadedFiles.size})") }
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        if (selectedTab == 0) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    label = { Text("Search or URL") }
                )
                Spacer(modifier = Modifier.width(6.dp))
                Button(
                    onClick = {
                        val raw = urlInput.trim()
                        val target = if (raw.startsWith("http://") || raw.startsWith("https://")) {
                            raw
                        } else {
                            "https://www.youtube.com/results?search_query=${Uri.encode(raw)}"
                        }
                        urlInput = target
                        webViewRef?.loadUrl(target)
                    }
                ) {
                    Text("Go")
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(
                        selected = formatIdx == 0,
                        onClick = { formatIdx = 0 },
                        enabled = !isDownloading
                    )
                    Text("MP4")
                    Spacer(modifier = Modifier.width(8.dp))
                    RadioButton(
                        selected = formatIdx == 1,
                        onClick = { formatIdx = 1 },
                        enabled = !isDownloading
                    )
                    Text("MP3")
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Button(
                        onClick = {
                            urlInput = PURETUBE_HOME_URL
                            webViewRef?.loadUrl(PURETUBE_HOME_URL)
                        },
                        enabled = !isDownloading
                    ) {
                        Text("Home")
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Button(
                        onClick = {
                            if (webViewRef?.canGoBack() == true) {
                                webViewRef?.goBack()
                            }
                        },
                        enabled = !isDownloading
                    ) {
                        Text("Back")
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Button(
                        onClick = {
                            val targetUrl = currentPageUrl.ifBlank { urlInput }
                            if (targetUrl.isNotBlank() && !isDownloading) {
                                isDownloading = true
                                scope.launch {
                                    onDownload(
                                        targetUrl,
                                        formatIdx == 1,
                                        activeQuality,
                                        { p -> progress = p },
                                        { s -> statusText = s }
                                    )
                                    downloadedFiles = loadDownloadedMediaFiles()
                                    isDownloading = false
                                }
                            }
                        },
                        enabled = !isDownloading
                    ) {
                        Text(if (isDownloading) "Busy..." else "Download")
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                activeQualities.forEach { q ->
                    FilterChip(
                        selected = activeQuality == q,
                        onClick = {
                            if (formatIdx == 1) {
                                selectedMp3Quality = q
                            } else {
                                selectedMp4Quality = q
                            }
                        },
                        enabled = !isDownloading,
                        label = { Text(q) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            AndroidView(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                factory = { ctx ->
                    WebView(ctx).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.mediaPlaybackRequiresUserGesture = false

                        webChromeClient = WebChromeClient()
                        webViewClient = object : WebViewClient() {
                            override fun shouldInterceptRequest(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): WebResourceResponse? {
                                val reqUrl = request?.url?.toString()
                                if (isAdUrl(reqUrl)) {
                                    return WebResourceResponse(
                                        "text/plain",
                                        "utf-8",
                                        ByteArrayInputStream(ByteArray(0))
                                    )
                                }
                                return super.shouldInterceptRequest(view, request)
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                super.onPageFinished(view, url)
                                view?.evaluateJavascript(PURETUBE_CLEANUP_JS, null)
                            }

                            override fun doUpdateVisitedHistory(
                                view: WebView?,
                                url: String?,
                                isReload: Boolean
                            ) {
                                super.doUpdateVisitedHistory(view, url, isReload)
                                if (!url.isNullOrBlank()) {
                                    currentPageUrl = url
                                    urlInput = url
                                }
                            }
                        }
                        loadUrl(PURETUBE_HOME_URL)
                        webViewRef = this
                    }
                }
            )
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Folder: Downloads/JuliusTube",
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Button(
                    onClick = { downloadedFiles = loadDownloadedMediaFiles() }
                ) {
                    Text("Refresh")
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            val currentFile = activeMediaFile
            val isVideoFile = currentFile?.extension.equals("mp4", ignoreCase = true)

            if (currentFile != null && isVideoFile) {
                AndroidView(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp)
                        .background(Color.Black),
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            useController = true
                            player = mediaController
                        }
                    },
                    update = { pv ->
                        pv.player = mediaController
                    }
                )
                Spacer(modifier = Modifier.height(6.dp))
            }

            if (currentFile != null) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = "Now Playing (${currentFile.extension.uppercase(Locale.ROOT)} • Screen-off audio active)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = currentFile.name,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    val ctrl = mediaController ?: return@Button
                                    if (ctrl.isPlaying) {
                                        ctrl.pause()
                                    } else {
                                        ctrl.play()
                                    }
                                }
                            ) {
                                Text(if (isPlaying) "Pause" else "Play")
                            }
                            Button(
                                onClick = {
                                    mediaController?.stop()
                                    mediaController?.clearMediaItems()
                                    activeMediaFile = null
                                }
                            ) {
                                Text("Stop")
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }

            if (downloadedFiles.isEmpty()) {
                Text(
                    text = "Wala pang MP3 o MP4 sa Downloads/JuliusTube.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(downloadedFiles, key = { it.absolutePath }) { file ->
                        val extLabel = file.extension.uppercase(Locale.ROOT)
                        val isSelected = activeMediaFile?.absolutePath == file.absolutePath
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { playMediaFile(file) },
                            colors = CardDefaults.cardColors(
                                containerColor = if (isSelected) Color(0xFF2A241E) else MaterialTheme.colorScheme.surface
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = file.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "$extLabel • ${formatFileSizeMb(file.length())}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Button(onClick = { playMediaFile(file) }) {
                                    Text("Play")
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = statusText,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1
        )
    }
}
