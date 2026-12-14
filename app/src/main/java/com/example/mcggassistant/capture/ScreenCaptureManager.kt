package com.example.mcggassistant.capture

import android.content.Context
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.os.Handler
import android.os.HandlerThread
import android.util.DisplayMetrics
import android.view.WindowManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ScreenCaptureManager(
    private val context: Context,
    private val projection: MediaProjection,
    private val scope: CoroutineScope,
    private val onFrame: suspend (Bitmap) -> Unit,
) {
    private var reader: ImageReader? = null
    private var display: VirtualDisplay? = null
    private var frameThread: HandlerThread? = null
    @Volatile
    private var latestFramePending = false

    fun start() {
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        (context.getSystemService(Context.WINDOW_SERVICE) as WindowManager)
            .defaultDisplay.getRealMetrics(metrics)
        val imageReader = ImageReader.newInstance(
            metrics.widthPixels,
            metrics.heightPixels,
            PixelFormat.RGBA_8888,
            2,
        )
        reader = imageReader
        val thread = HandlerThread("McggScreenFrames").apply { start() }
        frameThread = thread
        imageReader.setOnImageAvailableListener({ source ->
            if (latestFramePending) {
                source.acquireLatestImage()?.close()
                return@setOnImageAvailableListener
            }
            val image = source.acquireLatestImage() ?: return@setOnImageAvailableListener
            val frame = image.toBitmap()
            image.close()
            if (frame != null) {
                latestFramePending = true
                scope.launch(Dispatchers.Default) {
                    try {
                        onFrame(frame)
                    } finally {
                        frame.recycle()
                        latestFramePending = false
                    }
                }
            }
        }, Handler(thread.looper))
        display = projection.createVirtualDisplay(
            "McggAssistantCapture",
            metrics.widthPixels,
            metrics.heightPixels,
            metrics.densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            imageReader.surface,
            null,
            null,
        )
    }

    fun stop() {
        reader?.setOnImageAvailableListener(null, null)
        display?.release()
        reader?.close()
        frameThread?.quitSafely()
        display = null
        reader = null
        frameThread = null
    }

    private fun Image.toBitmap(): Bitmap? {
        val plane = planes.firstOrNull() ?: return null
        val pixelStride = plane.pixelStride
        val rowPixels = plane.rowStride / pixelStride
        val padded = Bitmap.createBitmap(rowPixels, height, Bitmap.Config.ARGB_8888)
        padded.copyPixelsFromBuffer(plane.buffer)
        val cropped = Bitmap.createBitmap(padded, 0, 0, width, height)
        if (cropped !== padded) padded.recycle()
        return cropped
    }
}
