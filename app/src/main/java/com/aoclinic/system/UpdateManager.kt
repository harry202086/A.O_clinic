package com.aoclinic.system

import android.app.Activity
import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.util.Log
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.aoclinic.BuildConfig
import com.aoclinic.ui.components.AOClinicCard
import com.aoclinic.ui.theme.AOClinicText
import com.aoclinic.ui.theme.PrimaryBlue
import com.google.firebase.Firebase
import com.google.firebase.remoteconfig.remoteConfig
import com.google.firebase.remoteconfig.remoteConfigSettings
import kotlinx.coroutines.delay
import java.io.File

class UpdateManager(private val activity: Activity) {
    private var activeDownloadId: Long? = null

    fun checkForUpdates(showNoUpdateToast: Boolean = false) {
        if (BuildConfig.DEBUG) return
        val remoteConfig = Firebase.remoteConfig
        val configSettings = remoteConfigSettings {
            minimumFetchIntervalInSeconds = 0
        }
        remoteConfig.setConfigSettingsAsync(configSettings)

        val currentVersionCode = BuildConfig.VERSION_CODE.toLong()

        val defaults = mapOf(
            "latest_version_code" to currentVersionCode,
            "minimum_required_version" to currentVersionCode,
            "update_url" to ""
        )
        remoteConfig.setDefaultsAsync(defaults)

        remoteConfig.fetchAndActivate().addOnCompleteListener { task ->
            if (task.isSuccessful) {
                val latestVersionCode = remoteConfig.getLong("latest_version_code")
                val minimumRequiredVersion = remoteConfig.getLong("minimum_required_version")
                val updateUrl = remoteConfig.getString("update_url")

                if (latestVersionCode > currentVersionCode && updateUrl.isNotEmpty()) {
                    val isForceUpdate = currentVersionCode < minimumRequiredVersion
                    activity.runOnUiThread {
                        showUpdateComposeDialog(updateUrl, isForceUpdate)
                    }
                } else if (showNoUpdateToast) {
                    activity.runOnUiThread {
                        showNoUpdateDialog()
                    }
                }
            }
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    private fun showNoUpdateDialog() {
        val rootLayout = activity.findViewById<android.view.ViewGroup>(android.R.id.content)
        val composeView = ComposeView(activity).apply {
            setContent {
                var showDialog by remember { mutableStateOf(true) }
                if (showDialog) {
                    AlertDialog(
                        onDismissRequest = { showDialog = false },
                        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
                    ) {
                        Box(
                            modifier = Modifier.fillMaxSize().background(Color.Black.copy(0.4f)),
                            contentAlignment = Alignment.Center
                        ) {
                            AOClinicCard(
                                modifier = Modifier.fillMaxWidth(0.85f).padding(16.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(
                                        Icons.Rounded.SystemUpdate,
                                        contentDescription = null,
                                        tint = Color.Gray,
                                        modifier = Modifier.size(60.dp)
                                    )
                                    Spacer(Modifier.height(16.dp))
                                    AOClinicText("لا توجد تحديثات", isTitle = true, color = Color.White)
                                    Spacer(Modifier.height(8.dp))
                                    AOClinicText(
                                        "أنت تستخدم أحدث إصدار من التطبيق حالياً.",
                                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                        color = Color.White.copy(0.7f)
                                    )
                                    Spacer(Modifier.height(24.dp))
                                    Button(
                                        onClick = { showDialog = false },
                                        modifier = Modifier.fillMaxWidth().height(50.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                                        shape = androidx.compose.foundation.shape.RoundedCornerShape(15.dp)
                                    ) {
                                        AOClinicText("حسناً", color = Color.White, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        rootLayout.addView(composeView)
    }

    @OptIn(ExperimentalMaterial3Api::class)
    private fun showUpdateComposeDialog(updateUrl: String, isForceUpdate: Boolean) {
        val rootLayout = activity.findViewById<android.view.ViewGroup>(android.R.id.content)
        val composeView = ComposeView(activity).apply {
            setContent {
                var showDialog by remember { mutableStateOf(true) }
                if (showDialog) {
                    AlertDialog(
                        onDismissRequest = { if (!isForceUpdate) showDialog = false },
                        properties = androidx.compose.ui.window.DialogProperties(
                            dismissOnBackPress = !isForceUpdate,
                            dismissOnClickOutside = !isForceUpdate,
                            usePlatformDefaultWidth = false
                        )
                    ) {
                        // Background overlay to make the glass effect pop
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(0.4f)),
                            contentAlignment = Alignment.Center
                        ) {
                            AOClinicCard(
                                modifier = Modifier
                                    .fillMaxWidth(0.85f)
                                    .padding(16.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(20.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Surface(
                                        color = PrimaryBlue.copy(0.15f),
                                        shape = androidx.compose.foundation.shape.CircleShape,
                                        modifier = Modifier.size(80.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                Icons.Rounded.SystemUpdate,
                                                contentDescription = null,
                                                tint = PrimaryBlue,
                                                modifier = Modifier.size(40.dp)
                                            )
                                        }
                                    }
                                    
                                    Spacer(Modifier.height(20.dp))
                                    
                                    AOClinicText(
                                        text = "تحديث جديد متوفر",
                                        isTitle = true,
                                        fontSize = 22,
                                        color = Color.White
                                    )
                                    
                                    Spacer(Modifier.height(12.dp))
                                    
                                    AOClinicText(
                                        text = if (isForceUpdate)
                                            "هذا التحديث إجباري لاستمرار عمل التطبيق بشكل صحيح. يرجى التحديث الآن."
                                        else "يتوفر إصدار جديد من تطبيق AO Clinic. يرجى التحديث للحصول على آخر المميزات.",
                                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                        color = Color.White.copy(0.8f),
                                        fontSize = 15
                                    )
                                    
                                    Spacer(Modifier.height(32.dp))
                                    
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        if (!isForceUpdate) {
                                            Button(
                                                onClick = { showDialog = false },
                                                modifier = Modifier.weight(1f).height(50.dp),
                                                colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(0.08f)),
                                                shape = androidx.compose.foundation.shape.RoundedCornerShape(15.dp),
                                                border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(0.1f))
                                            ) {
                                                AOClinicText("لاحقاً", fontWeight = FontWeight.SemiBold, color = Color.White.copy(0.7f))
                                            }
                                        }
                                        Button(
                                            onClick = {
                                                if (!isForceUpdate) showDialog = false
                                                startDownload(updateUrl)
                                            },
                                            modifier = Modifier.weight(1f).height(50.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                                            shape = androidx.compose.foundation.shape.RoundedCornerShape(15.dp),
                                            elevation = ButtonDefaults.buttonElevation(defaultElevation = 8.dp)
                                        ) {
                                            AOClinicText("تحديث", color = Color.White, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        rootLayout.addView(composeView)
    }

    private fun startDownload(url: String) {
        // Prevent multiple simultaneous downloads
        if (activeDownloadId != null) {
            val manager = activity.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            manager.remove(activeDownloadId!!)
            activeDownloadId = null
        }

        // Use App-specific external directory to avoid permission issues on Android 11+
        val destination = File(activity.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "AO_Clinic_Update.apk")
        if (destination.exists()) destination.delete()

        val request = DownloadManager.Request(Uri.parse(url))
            .setTitle("AO Clinic Update")
            .setDescription("جاري تحميل الإصدار الجديد...")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationUri(Uri.fromFile(destination))
            .setAllowedOverMetered(true)
            .setAllowedOverRoaming(true)

        val manager = activity.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        try {
            val downloadId = manager.enqueue(request)
            activeDownloadId = downloadId
            showDownloadProgressDialog(downloadId, destination)
        } catch (e: Exception) {
            Log.e("UpdateManager", "Download failed to start: ${e.message}")
            Toast.makeText(activity, "فشل بدء التحميل: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    private fun showDownloadProgressDialog(downloadId: Long, destination: File) {
        val rootLayout = activity.findViewById<android.view.ViewGroup>(android.R.id.content)
        val composeView = ComposeView(activity).apply {
            setContent {
                var progress by remember { mutableStateOf(0f) }
                var statusText by remember { mutableStateOf("جاري بدء التحميل...") }
                var showDialog by remember { mutableStateOf(true) }
                var hasError by remember { mutableStateOf(false) }

                LaunchedEffect(downloadId) {
                    val manager = activity.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                    var downloading = true
                    var lastBytesDownloaded = -1
                    var secondsInSameStatus = 0

                    while (downloading) {
                        val query = DownloadManager.Query().setFilterById(downloadId)
                        val cursor = manager.query(query)
                        if (cursor.moveToFirst()) {
                            val bytesDownloadedIdx = cursor.getColumnIndex(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
                            val bytesTotalIdx = cursor.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
                            val statusIdx = cursor.getColumnIndex(DownloadManager.COLUMN_STATUS)

                            if (bytesDownloadedIdx != -1 && bytesTotalIdx != -1 && statusIdx != -1) {
                                val bytesDownloaded = cursor.getInt(bytesDownloadedIdx)
                                val bytesTotal = cursor.getInt(bytesTotalIdx)
                                val status = cursor.getInt(statusIdx)
                                
                                val reasonIdx = cursor.getColumnIndex(DownloadManager.COLUMN_REASON)
                                val reason = if (reasonIdx != -1) cursor.getInt(reasonIdx) else 0

                                // Check for hangs
                                if (bytesDownloaded == lastBytesDownloaded) {
                                    secondsInSameStatus++
                                } else {
                                    lastBytesDownloaded = bytesDownloaded
                                    secondsInSameStatus = 0
                                }

                                if (status == DownloadManager.STATUS_SUCCESSFUL) {
                                    downloading = false
                                    activeDownloadId = null
                                    progress = 1f
                                    statusText = "اكتمل التحميل!"
                                    delay(500)
                                    showDialog = false
                                    installApk(destination)
                                } else if (status == DownloadManager.STATUS_FAILED) {
                                    downloading = false
                                    activeDownloadId = null
                                    hasError = true
                                    statusText = "فشل التحميل. يرجى التأكد من مساحة الهاتف والإنترنت."
                                    Log.e("UpdateManager", "Download failed with reason: $reason")
                                } else if (status == DownloadManager.STATUS_PAUSED) {
                                    statusText = "التحميل متوقف مؤقتاً (انتظار الشبكة...)"
                                    if (secondsInSameStatus > 30) {
                                        downloading = false
                                        activeDownloadId = null
                                        hasError = true
                                        statusText = "توقف التحميل لفترة طويلة. يرجى إعادة المحاولة لاحقاً."
                                    }
                                } else if (bytesTotal > 0) {
                                    progress = bytesDownloaded.toFloat() / bytesTotal.toFloat()
                                    statusText = "جاري التحميل: ${(progress * 100).toInt()}%"
                                } else {
                                    statusText = "جاري الاتصال بالسيرفر..."
                                    if (secondsInSameStatus > 20) {
                                        statusText = "السيرفر لا يستجيب، جاري إعادة المحاولة..."
                                        if (secondsInSameStatus > 40) {
                                            downloading = false
                                            activeDownloadId = null
                                            hasError = true
                                            statusText = "فشل الاتصال بالسيرفر. يرجى التأكد من جودة الإنترنت."
                                        }
                                    }
                                }
                            }
                        } else {
                            // Download ID not found in manager
                            downloading = false
                            activeDownloadId = null
                            hasError = true
                            statusText = "حدث خطأ غير متوقع في عملية التحميل."
                        }
                        cursor.close()
                        if (downloading) delay(1000)
                    }
                }

                if (showDialog) {
                    AlertDialog(
                        onDismissRequest = { },
                        properties = androidx.compose.ui.window.DialogProperties(
                            dismissOnBackPress = false,
                            dismissOnClickOutside = false,
                            usePlatformDefaultWidth = false
                        )
                    ) {
                        Box(
                            modifier = Modifier.fillMaxSize().background(Color.Black.copy(0.6f)),
                            contentAlignment = Alignment.Center
                        ) {
                            AOClinicCard(
                                modifier = Modifier.fillMaxWidth(0.85f).padding(16.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(
                                        if (hasError) Icons.Rounded.ErrorOutline else Icons.Rounded.SystemUpdate,
                                        contentDescription = null,
                                        tint = if (hasError) Color.Red else PrimaryBlue,
                                        modifier = Modifier.size(60.dp)
                                    )
                                    Spacer(Modifier.height(16.dp))
                                    AOClinicText(
                                        if (hasError) "فشل التحديث" else "جاري تحديث التطبيق",
                                        isTitle = true,
                                        color = Color.White
                                    )
                                    Spacer(Modifier.height(16.dp))
                                    
                                    if (!hasError) {
                                        LinearProgressIndicator(
                                            progress = { progress },
                                            modifier = Modifier.fillMaxWidth().height(8.dp),
                                            color = PrimaryBlue,
                                            trackColor = Color.White.copy(0.1f)
                                        )
                                    }
                                    
                                    Spacer(Modifier.height(12.dp))
                                    AOClinicText(
                                        statusText,
                                        color = Color.White.copy(0.7f),
                                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                    )
                                    
                                    if (hasError) {
                                        Spacer(Modifier.height(24.dp))
                                        Button(
                                            onClick = { showDialog = false },
                                            modifier = Modifier.fillMaxWidth().height(50.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                                            shape = androidx.compose.foundation.shape.RoundedCornerShape(15.dp)
                                        ) {
                                            AOClinicText("حسناً", color = Color.White, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        rootLayout.addView(composeView)
    }

    private fun installApk(file: File) {
        val uri = FileProvider.getUriForFile(activity, "${activity.packageName}.provider", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            activity.startActivity(intent)
        } catch (e: Exception) {
            Log.e("UpdateManager", "Installation failed: ${e.message}")
            Toast.makeText(activity, "فشل بدء التثبيت: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }
}
