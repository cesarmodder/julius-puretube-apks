package com.julius.puretubedl

import android.annotation.SuppressLint
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.File

private const val PURETUBE_HOME_URL = "https://www.youtube.com/"

class MainActivity : ComponentActivity() {

    private var engineReady = false
    private var ytDlpUpdatedThisSession = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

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
                        onDownload = { rawUrl, isMp3, onProgress, onStatus ->
                            downloadMedia(rawUrl, isMp3, onProgress, onStatus)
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

    private suspend fun downloadMedia(
        rawUrl: String,
        isMp3: Boolean,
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
                val publicDownloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                val outDir = File(publicDownloads, "JuliusTube")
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
                        addOption("--audio-quality", "0")
                    } else {
                        addOption("-f", "bestvideo[ext=mp4]+bestaudio[ext=m4a]/best[ext=mp4]/best")
                        addOption("--merge-output-format", "mp4")
                    }
                }

                withContext(Dispatchers.Main) {
                    onStatus("Downloading to ${outDir.absolutePath}...")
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
                    onStatus("Saved offline in Downloads/JuliusTube!")
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    onStatus("Error: ${e.message ?: "Download failed"}")
                }
            }
        }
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

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun PureTubeScreen(
    engineReady: Boolean,
    onDownload: suspend (String, Boolean, (Float) -> Unit, (String) -> Unit) -> Unit
) {
    val scope = rememberCoroutineScope()
    var urlInput by remember { mutableStateOf(PURETUBE_HOME_URL) }
    var currentPageUrl by remember { mutableStateOf(PURETUBE_HOME_URL) }
    var formatIdx by remember { mutableIntStateOf(0) } // 0 = MP4, 1 = MP3
    var progress by remember { mutableFloatStateOf(0f) }
    var statusText by remember {
        mutableStateOf(if (engineReady) "PureTube Ready — browse & download offline" else "Initializing downloader engine...")
    }
    var isDownloading by remember { mutableStateOf(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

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
                                    { p -> progress = p },
                                    { s -> statusText = s }
                                )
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
