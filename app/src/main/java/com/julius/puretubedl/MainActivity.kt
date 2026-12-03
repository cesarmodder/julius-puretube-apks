package com.julius.puretubedl

import android.Manifest
import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.media.ThumbnailUtils
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.util.Size
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.File
import java.util.Locale

private const val PURETUBE_HOME_URL = "https://www.youtube.com/"
private const val DOWNLOAD_JOB_TAG = "puretube_active_dl"

private val mp4Qualities = listOf("Best", "1080p", "720p", "480p")
private val mp3Qualities = listOf("320k", "192k", "128k")
private val browseCategories = listOf(
    "All" to "https://www.youtube.com/",
    "Music" to "https://www.youtube.com/results?search_query=music",
    "Live" to "https://www.youtube.com/results?search_query=live+music",
    "Game" to "https://www.youtube.com/results?search_query=gaming"
)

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

        val cleanGreenColors = darkColorScheme(
            primary = Color(0xFF14C96B),
            onPrimary = Color(0xFF062111),
            secondary = Color(0xFF23E07D),
            background = Color(0xFF0A0D0B),
            onBackground = Color(0xFFF3F6F4),
            surface = Color(0xFF131815),
            onSurface = Color(0xFFF3F6F4),
            surfaceVariant = Color(0xFF1C231F),
            onSurfaceVariant = Color(0xFF9AA7A0),
            outline = Color(0xFF28322C)
        )

        setContent {
            MaterialTheme(colorScheme = cleanGreenColors) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    PureTubeScreen(
                        engineReady = engineReady,
                        onDownload = { rawUrl, isMp3, quality, onProgress, onStatus ->
                            downloadMedia(rawUrl, isMp3, quality, onProgress, onStatus)
                        },
                        onCancelDownload = {
                            try {
                                YoutubeDL.getInstance().destroyProcessByTag(DOWNLOAD_JOB_TAG)
                            } catch (_: Exception) {
                            }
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

                YoutubeDL.getInstance().execute(request, DOWNLOAD_JOB_TAG) { progress, _, line ->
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
            } catch (_: CancellationException) {
                withContext(Dispatchers.Main) {
                    onProgress(0f)
                    onStatus("Download cancelled.")
                }
            } catch (e: Exception) {
                val msg = e.message ?: "Download failed"
                withContext(Dispatchers.Main) {
                    if (msg.contains("cancelled", ignoreCase = true) ||
                        msg.contains("destroyed", ignoreCase = true) ||
                        msg.contains("killed", ignoreCase = true) ||
                        msg.contains("signal", ignoreCase = true)
                    ) {
                        onProgress(0f)
                        onStatus("Download cancelled.")
                    } else {
                        onStatus("Error: $msg")
                    }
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

private fun sanitizeBaseName(input: String): String {
    return input
        .replace(Regex("[\\\\/:*?\"<>|]"), "_")
        .trim()
        .trim('.')
}

private fun loadVideoThumbnail(file: File): Bitmap? {
    return try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ThumbnailUtils.createVideoThumbnail(file, Size(160, 100), null)
        } else {
            @Suppress("DEPRECATION")
            ThumbnailUtils.createVideoThumbnail(file.absolutePath, MediaStore.Video.Thumbnails.MINI_KIND)
        }
    } catch (_: Exception) {
        null
    }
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
    onDownload: suspend (String, Boolean, String, (Float) -> Unit, (String) -> Unit) -> Unit,
    onCancelDownload: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedNavTab by remember { mutableIntStateOf(0) } // 0 = Home/DL, 1 = Downloads (Music/Video)
    var selectedCategory by remember { mutableStateOf("All") }
    var urlInput by remember { mutableStateOf(PURETUBE_HOME_URL) }
    var currentPageUrl by remember { mutableStateOf(PURETUBE_HOME_URL) }
    var formatIdx by remember { mutableIntStateOf(0) } // 0 = MP4, 1 = MP3
    var selectedMp4Quality by remember { mutableStateOf("Best") }
    var selectedMp3Quality by remember { mutableStateOf("320k") }
    var progress by remember { mutableFloatStateOf(0f) }
    var statusText by remember {
        mutableStateOf(if (engineReady) "PureTube Ready" else "Initializing engine...")
    }
    var isDownloading by remember { mutableStateOf(false) }
    var activeDownloadJob by remember { mutableStateOf<Job?>(null) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    var downloadedFiles by remember { mutableStateOf(loadDownloadedMediaFiles()) }
    var localSubTab by remember { mutableIntStateOf(0) } // 0 = Music (MP3), 1 = Video (MP4)
    var searchQuery by remember { mutableStateOf("") }

    var activeMediaFile by remember { mutableStateOf<File?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var repeatModeEnabled by remember { mutableStateOf(false) }
    var mediaController by remember { mutableStateOf<MediaController?>(null) }

    var fileToRename by remember { mutableStateOf<File?>(null) }
    var renameInput by remember { mutableStateOf("") }
    var fileToDelete by remember { mutableStateOf<File?>(null) }

    val filteredFiles = remember(downloadedFiles, localSubTab, searchQuery) {
        downloadedFiles.filter { file ->
            val matchesSubTab = if (localSubTab == 0) {
                file.extension.equals("mp3", ignoreCase = true)
            } else {
                file.extension.equals("mp4", ignoreCase = true)
            }
            val matchesQuery = searchQuery.isBlank() ||
                file.name.contains(searchQuery.trim(), ignoreCase = true)
            matchesSubTab && matchesQuery
        }
    }

    DisposableEffect(context) {
        val sessionToken = SessionToken(context, ComponentName(context, MediaPlaybackService::class.java))
        val future: ListenableFuture<MediaController> = MediaController.Builder(context, sessionToken).buildAsync()
        var listener: Player.Listener? = null

        future.addListener({
            if (!future.isCancelled) {
                val controller = future.get()
                mediaController = controller
                controller.repeatMode = if (repeatModeEnabled) Player.REPEAT_MODE_ALL else Player.REPEAT_MODE_OFF

                val playerListener = object : Player.Listener {
                    override fun onIsPlayingChanged(playing: Boolean) {
                        isPlaying = playing
                    }

                    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                        val path = mediaItem?.localConfiguration?.uri?.path
                        if (!path.isNullOrBlank()) {
                            val candidate = File(path)
                            if (candidate.exists()) {
                                activeMediaFile = candidate
                            }
                        }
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

    LaunchedEffect(selectedNavTab, isDownloading) {
        if (selectedNavTab == 1 || !isDownloading) {
            downloadedFiles = loadDownloadedMediaFiles()
        }
    }

    fun playFromQueue(targetFile: File, queueList: List<File>) {
        val controller = mediaController ?: return
        val ordered = if (queueList.isNotEmpty()) queueList else listOf(targetFile)
        val startIndex = ordered.indexOfFirst { it.absolutePath == targetFile.absolutePath }.coerceAtLeast(0)
        val items = ordered.map { MediaItem.fromUri(Uri.fromFile(it)) }

        activeMediaFile = ordered[startIndex]
        controller.repeatMode = if (repeatModeEnabled) Player.REPEAT_MODE_ALL else Player.REPEAT_MODE_OFF
        controller.setMediaItems(items, startIndex, 0L)
        controller.prepare()
        controller.play()
        statusText = "Playing: ${ordered[startIndex].name}"
    }

    fun shareMediaFile(file: File) {
        try {
            val authority = "${context.packageName}.fileprovider"
            val contentUri = FileProvider.getUriForFile(context, authority, file)
            val mime = if (file.extension.equals("mp3", ignoreCase = true)) "audio/mpeg" else "video/mp4"
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = mime
                putExtra(Intent.EXTRA_STREAM, contentUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(shareIntent, "Share ${file.name}"))
        } catch (e: Exception) {
            statusText = "Share failed: ${e.message ?: "Error"}"
        }
    }

    val activeQualities = if (formatIdx == 1) mp3Qualities else mp4Qualities
    val activeQuality = if (formatIdx == 1) selectedMp3Quality else selectedMp4Quality

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.background)
            ) {
                val miniFile = activeMediaFile
                if (miniFile != null) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF15241B))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Icon(
                                imageVector = if (miniFile.extension.equals("mp4", ignoreCase = true)) {
                                    Icons.Default.Videocam
                                } else {
                                    Icons.Default.MusicNote
                                },
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = miniFile.name,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = {
                                    val ctrl = mediaController ?: return@IconButton
                                    if (ctrl.isPlaying) ctrl.pause() else ctrl.play()
                                },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = "Play/Pause",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            IconButton(
                                onClick = {
                                    mediaController?.stop()
                                    mediaController?.clearMediaItems()
                                    activeMediaFile = null
                                },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Stop,
                                    contentDescription = "Stop",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )

                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 3.dp)
                )

                NavigationBar(
                    containerColor = Color(0xFF0E1310),
                    contentColor = MaterialTheme.colorScheme.onSurface
                ) {
                    NavigationBarItem(
                        selected = selectedNavTab == 0,
                        onClick = { selectedNavTab = 0 },
                        icon = { Icon(Icons.Default.Home, contentDescription = "Home") },
                        label = { Text("Home") },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.primary,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            indicatorColor = Color(0xFF162B1F),
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    )
                    NavigationBarItem(
                        selected = selectedNavTab == 1,
                        onClick = {
                            downloadedFiles = loadDownloadedMediaFiles()
                            selectedNavTab = 1
                        },
                        icon = { Icon(Icons.Default.Folder, contentDescription = "Downloads") },
                        label = { Text("Downloads (${downloadedFiles.size})") },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.primary,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            indicatorColor = Color(0xFF162B1F),
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF0E2317),
                            MaterialTheme.colorScheme.background,
                            MaterialTheme.colorScheme.background
                        )
                    )
                )
                .padding(innerPadding)
                .padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            if (selectedNavTab == 0) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = urlInput,
                            onValueChange = { urlInput = it },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            shape = RoundedCornerShape(24.dp),
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Search,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            },
                            placeholder = { Text("Search or paste URL") },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outline
                            )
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
                            },
                            shape = RoundedCornerShape(20.dp)
                        ) {
                            Text("Go")
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        browseCategories.forEach { (label, catUrl) ->
                            val isSelectedCat = selectedCategory == label
                            FilterChip(
                                selected = isSelectedCat,
                                onClick = {
                                    selectedCategory = label
                                    urlInput = catUrl
                                    webViewRef?.loadUrl(catUrl)
                                },
                                label = { Text(label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    labelColor = MaterialTheme.colorScheme.onSurface
                                )
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(
                                selected = formatIdx == 0,
                                onClick = { formatIdx = 0 },
                                enabled = !isDownloading,
                                label = { Text("MP4") }
                            )
                            FilterChip(
                                selected = formatIdx == 1,
                                onClick = { formatIdx = 1 },
                                enabled = !isDownloading,
                                label = { Text("MP3") }
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Button(
                                onClick = {
                                    if (webViewRef?.canGoBack() == true) {
                                        webViewRef?.goBack()
                                    }
                                },
                                enabled = !isDownloading,
                                shape = RoundedCornerShape(18.dp)
                            ) {
                                Text("Back")
                            }
                            if (isDownloading) {
                                Button(
                                    onClick = {
                                        onCancelDownload()
                                        activeDownloadJob?.cancel()
                                        activeDownloadJob = null
                                        isDownloading = false
                                        progress = 0f
                                        statusText = "Download cancelled."
                                    },
                                    shape = RoundedCornerShape(18.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF9E2A2B))
                                ) {
                                    Text("Cancel")
                                }
                            } else {
                                Button(
                                    onClick = {
                                        val targetUrl = currentPageUrl.ifBlank { urlInput }
                                        if (targetUrl.isNotBlank()) {
                                            isDownloading = true
                                            activeDownloadJob = scope.launch {
                                                try {
                                                    onDownload(
                                                        targetUrl,
                                                        formatIdx == 1,
                                                        activeQuality,
                                                        { p -> progress = p },
                                                        { s -> statusText = s }
                                                    )
                                                } finally {
                                                    downloadedFiles = loadDownloadedMediaFiles()
                                                    isDownloading = false
                                                    activeDownloadJob = null
                                                }
                                            }
                                        }
                                    },
                                    shape = RoundedCornerShape(18.dp)
                                ) {
                                    Text("Download")
                                }
                            }
                        }
                    }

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
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp)),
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
                }
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = RoundedCornerShape(24.dp),
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        placeholder = { Text("Search local files") },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unselectedBorderColor = MaterialTheme.colorScheme.outline
                        )
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = localSubTab == 0,
                                onClick = { localSubTab = 0 },
                                label = { Text("Music") }
                            )
                            FilterChip(
                                selected = localSubTab == 1,
                                onClick = { localSubTab = 1 },
                                label = { Text("Video") }
                            )
                        }

                        IconButton(
                            onClick = { downloadedFiles = loadDownloadedMediaFiles() }
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Refresh",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    val currentFile = activeMediaFile
                    val isVideoFile = currentFile?.extension.equals("mp4", ignoreCase = true)

                    if (currentFile != null && isVideoFile) {
                        AndroidView(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(190.dp)
                                .clip(RoundedCornerShape(12.dp))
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
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = currentFile.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Button(
                                        onClick = { mediaController?.seekToPreviousMediaItem() },
                                        shape = RoundedCornerShape(14.dp)
                                    ) {
                                        Text("Prev")
                                    }
                                    Button(
                                        onClick = {
                                            val ctrl = mediaController ?: return@Button
                                            if (ctrl.isPlaying) ctrl.pause() else ctrl.play()
                                        },
                                        shape = RoundedCornerShape(14.dp)
                                    ) {
                                        Text(if (isPlaying) "Pause" else "Play")
                                    }
                                    Button(
                                        onClick = { mediaController?.seekToNextMediaItem() },
                                        shape = RoundedCornerShape(14.dp)
                                    ) {
                                        Text("Next")
                                    }
                                    Button(
                                        onClick = {
                                            repeatModeEnabled = !repeatModeEnabled
                                            mediaController?.repeatMode =
                                                if (repeatModeEnabled) Player.REPEAT_MODE_ALL else Player.REPEAT_MODE_OFF
                                        },
                                        shape = RoundedCornerShape(14.dp)
                                    ) {
                                        Text(if (repeatModeEnabled) "Loop:On" else "Loop")
                                    }
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                    }

                    if (filteredFiles.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = if (localSubTab == 0) {
                                        "No MP3 in Downloads/JuliusTube"
                                    } else {
                                        "No MP4 in Downloads/JuliusTube"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Button(
                                    onClick = { downloadedFiles = loadDownloadedMediaFiles() },
                                    shape = RoundedCornerShape(18.dp)
                                ) {
                                    Text("Refresh")
                                }
                            }
                        }
                    } else {
                        Text(
                            text = "${if (localSubTab == 0) "Music" else "Video"} (${filteredFiles.size})",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 4.dp)
                        )

                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(filteredFiles, key = { it.absolutePath }) { file ->
                                val isVideo = file.extension.equals("mp4", ignoreCase = true)
                                val isSelected = activeMediaFile?.absolutePath == file.absolutePath
                                var menuExpanded by remember(file.absolutePath) { mutableStateOf(false) }
                                val thumb = remember(file.absolutePath, file.lastModified()) {
                                    if (isVideo) loadVideoThumbnail(file) else null
                                }

                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { playFromQueue(file, filteredFiles) },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (isSelected) Color(0xFF162B1F) else MaterialTheme.colorScheme.surface
                                    )
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (isVideo) {
                                            Box(
                                                modifier = Modifier
                                                    .width(96.dp)
                                                    .height(58.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                if (thumb != null) {
                                                    Image(
                                                        bitmap = thumb.asImageBitmap(),
                                                        contentDescription = null,
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier.fillMaxSize()
                                                    )
                                                } else {
                                                    Icon(
                                                        imageVector = Icons.Default.Videocam,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.primary
                                                    )
                                                }
                                            }
                                        } else {
                                            Box(
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.MusicNote,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }

                                        Spacer(modifier = Modifier.width(10.dp))

                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = file.name,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(
                                                text = formatFileSizeMb(file.length()),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }

                                        Box {
                                            IconButton(onClick = { menuExpanded = true }) {
                                                Icon(
                                                    imageVector = Icons.Default.MoreVert,
                                                    contentDescription = "Options",
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            DropdownMenu(
                                                expanded = menuExpanded,
                                                onDismissRequest = { menuExpanded = false }
                                            ) {
                                                DropdownMenuItem(
                                                    text = { Text("Play") },
                                                    leadingIcon = { Icon(Icons.Default.PlayArrow, contentDescription = null) },
                                                    onClick = {
                                                        menuExpanded = false
                                                        playFromQueue(file, filteredFiles)
                                                    }
                                                )
                                                DropdownMenuItem(
                                                    text = { Text("Rename") },
                                                    leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                                                    onClick = {
                                                        menuExpanded = false
                                                        fileToRename = file
                                                        renameInput = file.nameWithoutExtension
                                                    }
                                                )
                                                DropdownMenuItem(
                                                    text = { Text("Share") },
                                                    leadingIcon = { Icon(Icons.Default.Share, contentDescription = null) },
                                                    onClick = {
                                                        menuExpanded = false
                                                        shareMediaFile(file)
                                                    }
                                                )
                                                DropdownMenuItem(
                                                    text = { Text("Delete") },
                                                    leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null) },
                                                    onClick = {
                                                        menuExpanded = false
                                                        fileToDelete = file
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val targetRename = fileToRename
    if (targetRename != null) {
        AlertDialog(
            onDismissRequest = { fileToRename = null },
            title = { Text("Rename File") },
            text = {
                OutlinedTextField(
                    value = renameInput,
                    onValueChange = { renameInput = it },
                    singleLine = true,
                    label = { Text("New name (without extension)") }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val cleanName = sanitizeBaseName(renameInput)
                        if (cleanName.isNotBlank()) {
                            val renamed = File(targetRename.parentFile, "$cleanName.${targetRename.extension}")
                            if (!renamed.exists() && targetRename.renameTo(renamed)) {
                                if (activeMediaFile?.absolutePath == targetRename.absolutePath) {
                                    activeMediaFile = renamed
                                }
                                downloadedFiles = loadDownloadedMediaFiles()
                                statusText = "Renamed to ${renamed.name}"
                            } else {
                                statusText = "Rename failed or name already exists."
                            }
                        }
                        fileToRename = null
                    }
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                Button(onClick = { fileToRename = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    val targetDelete = fileToDelete
    if (targetDelete != null) {
        AlertDialog(
            onDismissRequest = { fileToDelete = null },
            title = { Text("Delete File?") },
            text = { Text("Burahin ang ${targetDelete.name} sa Downloads/JuliusTube?") },
            confirmButton = {
                Button(
                    onClick = {
                        if (activeMediaFile?.absolutePath == targetDelete.absolutePath) {
                            mediaController?.stop()
                            mediaController?.clearMediaItems()
                            activeMediaFile = null
                        }
                        if (targetDelete.delete()) {
                            downloadedFiles = loadDownloadedMediaFiles()
                            statusText = "Deleted ${targetDelete.name}"
                        } else {
                            statusText = "Could not delete ${targetDelete.name}"
                        }
                        fileToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF9E2A2B))
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                Button(onClick = { fileToDelete = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}
