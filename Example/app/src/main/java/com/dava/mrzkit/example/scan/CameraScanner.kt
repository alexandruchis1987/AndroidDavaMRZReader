package com.dava.mrzkit.example.scan

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Size
import androidx.annotation.OptIn
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.dava.mrzkit.FrameVoter
import com.dava.mrzkit.MRZLicenseException
import com.dava.mrzkit.MRZResult
import com.dava.mrzkit.MRZScanner
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Runs the camera and looks at every frame until it finds an MRZ.
 *
 * One OCR pass per frame; frames that arrive while a pass is running are
 * dropped. A reading is delivered once enough frames agree on it (see [FrameVoter]).
 */
class CameraScanner(context: Context) {
    enum class State { STARTING, SCANNING, UNAVAILABLE }

    var state by mutableStateOf(State.STARTING)
        private set

    /** True while frames contain something that looks like an MRZ but is not confirmed yet. */
    var isSeeingMRZ by mutableStateOf(false)
        private set

    var hasTorch by mutableStateOf(false)
        private set

    var isTorchOn by mutableStateOf(false)
        private set

    /** Called once, on the main thread, with the confirmed reading. */
    var onResult: ((MRZResult) -> Unit)? = null

    private val appContext = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private val frames: ExecutorService = Executors.newSingleThreadExecutor()
    private val scanner = MRZScanner(appContext)

    // Touched only on the frame thread.
    private val voter = FrameVoter()

    @Volatile
    private var isFinished = false
    private var provider: ProcessCameraProvider? = null
    private var camera: Camera? = null

    fun start(owner: LifecycleOwner, previewView: PreviewView) {
        val future = ProcessCameraProvider.getInstance(appContext)
        future.addListener({
            // The screen may have been closed while the camera was still starting.
            if (isFinished) return@addListener
            try {
                val provider = future.get()
                val preview = Preview.Builder().build().also { it.surfaceProvider = previewView.surfaceProvider }
                val analysis = ImageAnalysis.Builder()
                    .setResolutionSelector(
                        ResolutionSelector.Builder()
                            .setResolutionStrategy(
                                ResolutionStrategy(Size(1920, 1080), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)
                            )
                            .build()
                    )
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                analysis.setAnalyzer(frames, ::analyse)
                provider.unbindAll()
                val camera = provider.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
                this.provider = provider
                this.camera = camera
                hasTorch = camera.cameraInfo.hasFlashUnit()
                state = State.SCANNING
            } catch (e: Exception) {
                state = State.UNAVAILABLE
            }
        }, ContextCompat.getMainExecutor(appContext))
    }

    fun stop() {
        isFinished = true
        provider?.unbindAll()
        provider = null
        camera = null
        frames.execute { scanner.close() }
        frames.shutdown()
    }

    fun toggleTorch() {
        val camera = camera ?: return
        isTorchOn = !isTorchOn
        camera.cameraControl.enableTorch(isTorchOn)
    }

    @OptIn(ExperimentalGetImage::class)
    private fun analyse(frame: ImageProxy) {
        try {
            if (isFinished) return
            val image = frame.image ?: return
            // The rotation makes the recogniser see the frame upright.
            val result = try {
                scanner.scan(image, frame.imageInfo.rotationDegrees)
            } catch (e: MRZLicenseException) {
                // The first screen says why; nothing can be read without a licence.
                null
            }
            main.post { isSeeingMRZ = result != null }
            val accepted = result?.let(voter::add) ?: return
            isFinished = true
            main.post {
                if (isTorchOn) toggleTorch()
                onResult?.invoke(accepted)
            }
        } finally {
            frame.close()
        }
    }
}
