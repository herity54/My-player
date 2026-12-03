package com.example.videoplayer

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import java.io.File

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // گرفتن ویدیو اگه از File Manager باز شده باشه
        val openUri: Uri? = intent?.data
        setContent {
            VideoApp(openUri = openUri)
        }
    }
}

@Composable
fun VideoApp(openUri: Uri?) {
    var currentVideo by remember { mutableStateOf<Uri?>(openUri) }
    var videoList by remember { mutableStateOf<List<File>>(emptyList()) }
    var currentFolder by remember { mutableStateOf(Environment.getExternalStorageDirectory()) }
    var subtitleUri by remember { mutableStateOf<Uri?>(null) }

    // لود کردن فایل‌های پوشه
    LaunchedEffect(currentFolder) {
        val files = currentFolder.listFiles()?.filter {
            it.isDirectory || it.name.lowercase().endsWith(".mp4") ||
            it.name.lowercase().endsWith(".mkv") ||
            it.name.lowercase().endsWith(".avi") ||
            it.name.lowercase().endsWith(".webm")
        }?.sortedBy { !it.isDirectory } ?: emptyList()
        videoList = files
    }

    if (currentVideo == null) {
        // صفحه فایل اکسپلورر
        Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
            Text("پخش‌کننده ویدیو", style = MaterialTheme.typography.headlineMedium)
            Spacer(modifier = Modifier.height(16.dp))
            Text("پوشه: ${currentFolder.absolutePath}", style = MaterialTheme.typography.bodySmall)
            Spacer(modifier = Modifier.height(8.dp))
            Button(onClick = {
                currentFolder.parentFile?.let { currentFolder = it }
            }) { Text("پوشه قبلی") }
            Spacer(modifier = Modifier.height(8.dp))
            LazyColumn {
                items(videoList) { file ->
                    Card(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                        .clickable {
                            if (file.isDirectory) currentFolder = file
                            else currentVideo = Uri.fromFile(file)
                        }) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(file.name)
                            Text("حجم: ${file.length() / 1024 / 1024} MB", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    } else {
        // صفحه پخش
        PlayerScreen(
            videoUri = currentVideo!!,
            subtitleUri = subtitleUri,
            onBack = { currentVideo = null },
            onNext = {
                val videos = videoList.filter { !it.isDirectory }
                val idx = videos.indexOfFirst { Uri.fromFile(it) == currentVideo }
                if (idx != -1 && idx + 1 < videos.size) currentVideo = Uri.fromFile(videos[idx + 1])
            },
            onPrev = {
                val videos = videoList.filter { !it.isDirectory }
                val idx = videos.indexOfFirst { Uri.fromFile(it) == currentVideo }
                if (idx > 0) currentVideo = Uri.fromFile(videos[idx - 1])
            },
            onPickSubtitle = { subtitleUri = it }
        )
    }
}

@Composable
fun PlayerScreen(
    videoUri: Uri,
    subtitleUri: Uri?,
    onBack: () -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onPickSubtitle: (Uri) -> Unit
) {
    val context = LocalContext.current
    val player = remember {
        ExoPlayer.Builder(context).build().apply {
            val subtitleConfig = subtitleUri?.let {
                MediaItem.SubtitleConfiguration.Builder(it)
                    .setMimeType(MimeTypes.APPLICATION_SUBRIP)
                    .setLanguage("fa").build()
            }
            val item = MediaItem.Builder().setUri(videoUri)
                .apply { subtitleConfig?.let { setSubtitleConfigurations(listOf(it)) } }
                .build()
            setMediaItem(item)
            prepare()
            play()
        }
    }
    DisposableEffect(videoUri, subtitleUri) {
        onDispose { player.release() }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    this.player = player
                    useController = true
                }
            },
            modifier = Modifier.fillMaxWidth().weight(1f)
        )
        Row(modifier = Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            Button(onClick = onPrev) { Text("قبلی") }
            Button(onClick = { player.seekBack() }) { Text("-10s") }
            Button(onClick = { if (player.isPlaying) player.pause() else player.play() }) { Text("توقف / پخش") }
            Button(onClick = { player.seekForward() }) { Text("+10s") }
            Button(onClick = onNext) { Text("بعدی") }
        }
        Row(modifier = Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            Button(onClick = onBack) { Text("برگشت") }
            Button(onClick = {
                // باز کردن انتخاب زیرنویس - در نسخه بعدی با ActivityResult کامل میشه
            }) { Text("انتخاب زیرنویس") }
        }
    }
}
