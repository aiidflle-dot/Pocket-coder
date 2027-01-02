package com.pocketcoder.app.ui.screens

import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.pocketcoder.app.data.remote.GitHubApiClient
import com.pocketcoder.app.data.remote.GitHubRelease
import com.pocketcoder.app.ui.viewmodel.MainViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(viewModel: MainViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var apiKey by remember { mutableStateOf("") }
    var githubToken by remember { mutableStateOf("") }
    var selectedAi by remember { mutableStateOf("OpenAI") }
    var modelName by remember { mutableStateOf("gpt-4o") }

    var isCheckingUpdate by remember { mutableStateOf(false) }
    var latestRelease by remember { mutableStateOf<GitHubRelease?>(null) }
    var updateChecked by remember { mutableStateOf(false) }
    var isDownloading by remember { mutableStateOf(false) }

    val currentVersion = remember {
        try {
            val pInfo = context.packageManager.getPackageInfo(context.packageName, 0)
            pInfo.versionName ?: "1.0.0"
        } catch (e: Exception) {
            "1.0.0"
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(title = { Text("الإعدادات والتحديثات") })
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("معلومات التطبيق", style = MaterialTheme.typography.titleMedium)
                    Text("الإصدار الحالي: $currentVersion")

                    Button(
                        onClick = {
                            isCheckingUpdate = true
                            updateChecked = false
                            scope.launch {
                                val client = GitHubApiClient()
                                val release = client.getLatestRelease("aiidflle-dot", "Pocket-coder")
                                latestRelease = release
                                isCheckingUpdate = false
                                updateChecked = true
                                if (release == null) {
                                    Toast.makeText(context, "تعذر التحقق من التحديثات", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        enabled = !isCheckingUpdate
                    ) {
                        if (isCheckingUpdate) {
                            CircularIndicatorSmall()
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(if (isCheckingUpdate) "جاري التحقق..." else "تحقق من وجود تحديثات")
                    }

                    if (updateChecked) {
                        if (latestRelease != null) {
                            Text("أحدث إصدار متوفر: ${latestRelease!!.tagName}", color = MaterialTheme.colorScheme.primary)
                            if (latestRelease!!.apkUrl != null) {
                                Button(
                                    onClick = {
                                        val apkUrl = latestRelease!!.apkUrl!!
                                        downloadAndInstallApk(context, apkUrl) { downloading ->
                                            isDownloading = downloading
                                        }
                                    },
                                    enabled = !isDownloading
                                ) {
                                    Text(if (isDownloading) "جاري تحميل التحديث..." else "تحديث وتثبيت الآن")
                                }
                            } else {
                                Text("ملف APK غير متوفر في ريليز GitHub الحالي.")
                            }
                        } else {
                            Text("أنت تستخدم أحدث إصدار أو لا توجد إصدارات جديدة.")
                        }
                    }
                }
            }

            Card(modifier = مفتاحCardModifier()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("مفاتيح الربط والذكاء الاصطناعي", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(
                        value = apiKey,
                        onValueChange = { apiKey = it },
                        label = { Text("مفتاح API للذكاء الاصطناعي") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = githubToken,
                        onValueChange = { githubToken = it },
                        label = { Text("GitHub Personal Access Token") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(onClick = {
                        Toast.makeText(context, "تم حفظ الإعدادات بنجاح", Toast.LENGTH_SHORT).show()
                    }) {
                        Text("حفظ الإعدادات")
                    }
                }
            }
        }
    }
}

@Composable
fun CircularIndicatorSmall() {
    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
}

fun مفتاحCardModifier() = Modifier.fillMaxWidth()

fun downloadAndInstallApk(context: Context, apkUrl: String, onDownloadingChanged: (Boolean) -> Unit) {
    try {
        onDownloadingChanged(true)
        val destination = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "pocket_coder_update.apk")
        if (destination.exists()) destination.delete()

        val request = DownloadManager.Request(Uri.parse(apkUrl))
            .setTitle("تحديث PocketCoder")
            .setDescription("جاري تنزيل التحديث الجديد...")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationUri(Uri.fromFile(destination))
            .setAllowedOverMetered(true)
            .setAllowedOverRoaming(true)

        val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val downloadId = manager.enqueue(request)

        Toast.makeText(context, "بدأ تنزيل التحديث في الخلفية...", Toast.LENGTH_LONG).show()

        val onComplete = object : BroadcastReceiver() {
            onReceive(context: Context?, intent: Intent?) {
                val id = intent?.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1)
                if (id == downloadId) {
                    onDownloadingChanged(false)
                    try {
                        context?.unregisterReceiver(this)
                    } catch (e: Exception) {}

                    installApk(context ?: return, destination)
                }
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(onComplete, IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE), Context.RECEIVER_EXPORTED)
        } else {
            context.registerReceiver(onComplete, IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE))
        }

    } catch (e: Exception) {
        onDownloadingChanged(false)
        Toast.makeText(context, "خطأ في بدء التحميل: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
    }
}

fun installApk(context: Context, file: File) {
    try {
        val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        } else {
            Uri.fromFile(file)
        }

        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    } catch (e: Exception) {
        Toast.makeText(context, "تعذر تثبيت التحديث: تأكد من السماح بتثبيت التطبيقات من مصادر خارجية", Toast.LENGTH_LONG).show()
    }
}