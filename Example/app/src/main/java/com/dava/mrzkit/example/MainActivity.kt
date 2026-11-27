package com.dava.mrzkit.example

import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import com.dava.mrzkit.MRZLicense
import com.dava.mrzkit.MRZLicenseException
import com.dava.mrzkit.MRZLicenseStatus
import com.dava.mrzkit.MRZResult
import com.dava.mrzkit.MRZScanner
import com.dava.mrzkit.example.scan.ImageLoader
import com.dava.mrzkit.example.ui.AppTheme
import com.dava.mrzkit.example.ui.HomeScreen
import com.dava.mrzkit.example.ui.ScannerScreen
import java.util.concurrent.Executors

class MainActivity : ComponentActivity() {
    private val model: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Safe to call at every launch: it only contacts the licence server when
        // this installation holds no valid licence yet. A failure (for example no
        // connection) is retried by the SDK each time the app comes to the foreground.
        MRZLicense.activate(this, LICENSE_SERIAL) { model.refreshLicence(this) }
        enableEdgeToEdge()
        setContent {
            AppTheme(forceDark = model.isScannerPresented) {
                if (model.isScannerPresented) {
                    ScannerScreen(
                        onResult = { scanned ->
                            model.result = scanned
                            model.message = null
                            model.isScannerPresented = false
                        },
                        onCancel = { model.isScannerPresented = false },
                    )
                } else {
                    HomeScreen(model)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        model.refreshLicence(this)
    }

    private companion object {
        /** The MRZKit serial issued for this app's package name. */
        const val LICENSE_SERIAL = "MRZ-7XD7T-TVXAX-CB8K1-WZX5G"
    }
}

/** Holds what the first screen shows; survives rotation. */
class MainViewModel : ViewModel() {
    var result by mutableStateOf<MRZResult?>(null)
    var message by mutableStateOf<String?>(null)
    var isReadingPhoto by mutableStateOf(false)
        private set
    var isScannerPresented by mutableStateOf(false)

    /** What to tell the user when the SDK licence does not allow scanning; null when it does. */
    var licenceProblem by mutableStateOf<String?>(null)
        private set

    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    fun refreshLicence(context: Context) {
        licenceProblem = when (MRZLicense.status(context)) {
            is MRZLicenseStatus.Active -> null
            MRZLicenseStatus.NotActivated -> "The scanner is not activated yet. Check the internet connection and try again."
            MRZLicenseStatus.Expired -> "The scanner licence has expired. Connect to the internet and reopen the app."
            MRZLicenseStatus.Revoked -> "The scanner licence is no longer valid."
            MRZLicenseStatus.ClockSetBack -> "The date on this device looks wrong. Correct it and try again."
        }
    }

    fun scan(context: Context, photo: Uri) {
        val appContext = context.applicationContext
        scan(appContext) { ImageLoader.decode(appContext, photo) }
    }

    private fun scan(appContext: Context, decode: () -> android.graphics.Bitmap?) {
        if (isReadingPhoto) return
        isReadingPhoto = true
        worker.execute {
            val bitmap = decode()
            var refused = false
            val scanned = bitmap?.let { image ->
                try {
                    MRZScanner(appContext).use { it.scan(image) }
                } catch (e: MRZLicenseException) {
                    refused = true
                    null
                } finally {
                    image.recycle()
                }
            }
            main.post {
                isReadingPhoto = false
                refreshLicence(appContext)
                when {
                    bitmap == null -> message = "The photo could not be loaded."
                    refused -> message = licenceProblem ?: "The photo could not be scanned."
                    scanned == null -> message = "No machine readable zone was found in this photo."
                    else -> {
                        result = scanned
                        message = null
                    }
                }
            }
        }
    }

    override fun onCleared() {
        worker.shutdown()
    }
}
