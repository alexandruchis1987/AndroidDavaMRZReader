package com.dava.mrzkit.example.ui

import android.Manifest
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.dava.mrzkit.MRZResult
import com.dava.mrzkit.example.scan.CameraScanner

/** Full-screen camera that closes itself as soon as an MRZ has been read. */
@Composable
fun ScannerScreen(onResult: (MRZResult) -> Unit, onCancel: () -> Unit) {
    val context = LocalContext.current
    var hasPermission by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    var wasDenied by remember { mutableStateOf(false) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasPermission = granted
        wasDenied = !granted
    }
    LaunchedEffect(Unit) { if (!hasPermission) request.launch(Manifest.permission.CAMERA) }
    BackHandler(onBack = onCancel)

    val camera = remember { CameraScanner(context) }
    val haptics = LocalHapticFeedback.current
    val deliver by rememberUpdatedState(onResult)

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        when {
            hasPermission -> {
                val owner = remember(context) { context.findActivity() }
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { viewContext ->
                        PreviewView(viewContext).apply {
                            scaleType = PreviewView.ScaleType.FILL_CENTER
                            keepScreenOn = true
                            if (owner != null) camera.start(owner, this) else onCancel()
                        }
                    },
                )
                DisposableEffect(camera) {
                    camera.onResult = { result ->
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        deliver(result)
                    }
                    onDispose { camera.stop() }
                }
                when (camera.state) {
                    CameraScanner.State.STARTING ->
                        CircularProgressIndicator(color = Color.White, modifier = Modifier.align(Alignment.Center))
                    CameraScanner.State.SCANNING -> Guide(camera.isSeeingMRZ)
                    CameraScanner.State.UNAVAILABLE ->
                        Notice("No camera available", "Use Choose photo on the previous screen instead.", null) {}
                }
            }
            wasDenied -> Notice(
                "Camera access is off",
                "Allow camera access in Settings to scan documents.",
                "Open Settings",
            ) {
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
            else -> CircularProgressIndicator(color = Color.White, modifier = Modifier.align(Alignment.Center))
        }

        Row(
            modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            TextButton(onClick = onCancel) { Text("Cancel", color = Color.White, fontWeight = FontWeight.SemiBold) }
            if (hasPermission && camera.hasTorch && camera.state == CameraScanner.State.SCANNING) {
                TextButton(onClick = camera::toggleTorch) {
                    Text(
                        if (camera.isTorchOn) "Torch off" else "Torch on",
                        color = Color.White, fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@Composable
private fun Guide(isSeeingMRZ: Boolean) {
    val frame by animateColorAsState(if (isSeeingMRZ) Color(0xFF4CAF50) else Color.White.copy(alpha = 0.9f), label = "frame")
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1.42f) // ID-3 passport page
                .border(3.dp, frame, RoundedCornerShape(14.dp))
        )
        Text(
            if (isSeeingMRZ) "Hold steady…" else "Fit the document in the frame.\nThe lines of <<< must be visible.",
            color = Color.White,
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            modifier = Modifier
                .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                .padding(horizontal = 14.dp, vertical = 8.dp),
        )
    }
}

@Composable
private fun Notice(title: String, text: String, action: String?, onAction: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, color = Color.White, style = MaterialTheme.typography.titleLarge)
        Text(text, color = Color.White.copy(alpha = 0.7f), textAlign = TextAlign.Center)
        if (action != null) Button(onClick = onAction) { Text(action) }
    }
}

private fun Context.findActivity(): ComponentActivity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is ComponentActivity) return current
        current = current.baseContext
    }
    return null
}
