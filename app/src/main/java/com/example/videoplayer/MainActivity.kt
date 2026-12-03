package com.example.videoplayer

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import java.io.File

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val openUri: Uri? = intent?.data
        setContent {
            VideoApp(openUri = openUri)
        }
    }
}

@Composable
fun VideoApp(openUri: Uri?) {
    val context = LocalContext.current
    var currentVideo by remember { mutableStateOf<Uri?>(openUri) }
    var videoList by remember { mutableStateOf<List<File>>(emptyList()) }
    var currentFolder by remember { mutableStateOf(File("/storage/emulated/0")) }
    var hasPermission by remember { mutableStateOf(false) }
    var refreshKey by remember { mutableStateOf(0) }

    // چک کردن مجوز
    fun checkPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        }
    }

    // درخواست مجوز ویدیو برای اندروید 13+
    val permissionLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = checkPermission() || granted
        refreshKey++
    }

    LaunchedEffect(Unit) {
        hasPermission = checkPermission()
        if (!hasPermission && Build.VERSION.SDK_INT >= 33) {
            permissionLauncher.launch(Manifest.permission.READ_MEDIA_VIDEO)
        }
    }

    LaunchedEffect(currentFolder, refreshKey, hasPermission) {
        if (hasPermission) {
            val files = try {
                currentFolder.listFiles()?.filter {
                    it.isDirectory || it.name.lowercase().endsWith(".mp4") ||
                    it.name.lowercase().endsWith(".mkv") ||
                    it.name.lowercase().endsWith(".avi") ||
                    it.name.lowercase().endsWith(".webm") ||
                    it.name.lowercase().endsWith(".mov") ||
                    it.name.lowercase().endsWith(".flv") ||
                    it.name.lowercase().endsWith(".3gp")
                }?.sortedBy { !it.isDirectory } ?: emptyList()
            } catch (e: Exception) { emptyList() }
            videoList = files
        }
    }

    if (currentVideo == null) {
        Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
            Text("پخش کننده ویدیو", style = MaterialTheme.typography.headlineMedium)
            Spacer(modifier = Modifier.height(12.dp))

            if (!hasPermission) {
                Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text("برای دیدن ویدیوها باید دسترسی به فایل‌ها رو بدی")
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(onClick = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                val intent = Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
                                context.startActivity(intent)
                            } else {
                                permissionLauncher.launch(Manifest.permission.READ_EXTERNAL_STORAGE)
                            }
                        }) { Text("دادن دسترسی") }
                        Spacer(modifier = Modifier.height(4.dp))
                        Button(onClick = {
                            hasPermission = checkPermission()
                            refreshKey++
                        }) { Text("دوباره بررسی کن") }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }

            Text("پوشه: ${currentFolder.absolutePath}", style = MaterialTheme.typography.bodySmall)
            Spacer(modifier = Modifier.height(8.dp))

            // دکمه‌های سریع
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { currentFolder = File("/storage/emulated/0") }) { Text("حافظه") }
                Button(onClick = { currentFolder = File("/storage/emulated/0/Download") }) { Text("Download") }
                Button(onClick = { currentFolder = File("/storage/emulated/0/Movies") }) { Text("Movies") }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Button(onClick = { currentFolder.parentFile?.let { currentFolder = it } }) { Text("پوشه قبلی") }
            Spacer(modifier = Modifier.height(8.dp))

            if (hasPermission && videoList.isEmpty()) {
                Text("تو این پوشه ویدیویی نیست یا پوشه خالیه")
            }

            LazyColumn {
                items(videoList) { file ->
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                            .clickable {
                                if (file.isDirectory) currentFolder = file
                                else currentVideo = Uri.fromFile(file)
                            }
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(if (file.isDirectory) "📁 ${file.name}" else "🎬 ${file.name}")
                            if (!file.isDirectory) {
                                Text("حجم: ${file.length() / 1024 / 1024} MB", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }
    } else {
        PlayerScreen(
            videoUri = currentVideo!!,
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
            }
        )
    }
}

@Composable
fun PlayerScreen(videoUri: Uri, onBack: () -> Unit, onNext: () -> Unit, onPrev: () -> Unit) {
    val context = LocalContext.current
    val player = remember(videoUri) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(videoUri))
            prepare()
            play()
        }
    }
    DisposableEffect(Unit) { onDispose { player.release() } }

    Column(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            factory = { ctx -> PlayerView(ctx).apply { this.player = player; useController = true } },
            modifier = Modifier.fillMaxWidth().weight(1f)
        )
        Row(modifier = Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            Button(onClick = onPrev) { Text("قبلی") }
            Button(onClick = { player.seekBack() }) { Text("-10s") }
            Button(onClick = { if (player.isPlaying) player.pause() else player.play() }) { Text("پخش / توقف") }
            Button(onClick = { player.seekForward() }) { Text("+10s") }
            Button(onClick = onNext) { Text("بعدی") }
        }
        Button(onClick = onBack, modifier = Modifier.fillMaxWidth().padding(8.dp)) { Text("برگشت به لیست") }
    }
}
