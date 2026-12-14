package com.example.mcggassistant.capture

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.BroadcastReceiver
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.IBinder
import com.example.mcggassistant.accessibility.AutoGestureAccessibilityService
import com.example.mcggassistant.vision.HeroVisionEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

class ScreenCaptureService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val visionEngine = HeroVisionEngine()
    private var captureManager: ScreenCaptureManager? = null
    private var projection: MediaProjection? = null
    @Volatile
    private var scanEnabled = false
    @Volatile
    private var autoBuyEnabled = false
    @Volatile
    private var targetHero = ""
    private val actedTargetSlots = java.util.concurrent.ConcurrentHashMap.newKeySet<Int>()
    private val scanReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != ACTION_SCAN_UPDATE) return
            val newAutoBuy = intent.getBooleanExtra(EXTRA_AUTO_BUY, false)
            if (!newAutoBuy) actedTargetSlots.clear()
            scanEnabled = intent.getBooleanExtra(EXTRA_SCAN_ENABLED, false)
            autoBuyEnabled = newAutoBuy
            targetHero = intent.getStringExtra(EXTRA_TARGET_HERO).orEmpty()
        }
    }

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        visionEngine.loadTemplates(assets)
        createNotificationChannel()
        val filter = IntentFilter(ACTION_SCAN_UPDATE)
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(scanReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            registerReceiver(scanReceiver, filter)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (projection != null) return START_NOT_STICKY
        val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, 0) ?: 0
        val resultData = intent?.parcelableIntent(EXTRA_RESULT_DATA)
        if (resultData == null) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        startAsForeground()
        val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        projection = manager.getMediaProjection(resultCode, resultData)?.also { mediaProjection ->
            mediaProjection.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() {
                    stopCapture(stopProjection = false)
                    stopSelf()
                }
            }, android.os.Handler(mainLooper))
            captureManager = ScreenCaptureManager(this, mediaProjection, serviceScope) { frame ->
                if (scanEnabled) {
                    val shopTop = (frame.height * 0.65f).toInt().coerceAtMost(frame.height - 1)
                    val shopHeight = (frame.height * 0.25f).toInt().coerceAtLeast(1)
                        .coerceAtMost(frame.height - shopTop)
                    val shopFrame = android.graphics.Bitmap.createBitmap(
                        frame,
                        0,
                        shopTop,
                        frame.width,
                        shopHeight,
                    )
                    val matches = try {
                        visionEngine.scan(shopFrame).map { it.copy(centerY = it.centerY + shopTop) }
                    } finally {
                        shopFrame.recycle()
                    }
                    if (autoBuyEnabled && targetHero.isNotBlank()) {
                        val targetMatches = matches.filter { it.name.equals(targetHero, ignoreCase = true) }
                        val targetSlots = targetMatches.mapTo(mutableSetOf()) { it.slotIndex }
                        actedTargetSlots.retainAll(targetSlots)
                        targetMatches.firstOrNull { it.slotIndex !in actedTargetSlots }?.let {
                            if (AutoGestureAccessibilityService.tapAt(it.centerX, it.centerY)) {
                                actedTargetSlots.add(it.slotIndex)
                            }
                        }
                    } else {
                        actedTargetSlots.clear()
                    }
                }
            }.also(ScreenCaptureManager::start)
        }
        if (projection == null) stopSelf(startId)
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        stopCapture()
        unregisterReceiver(scanReceiver)
        serviceScope.cancel()
        isRunning = false
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun startAsForeground() {
        val notification = Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("MCGG Assistant")
            .setContentText("Screen capture aktif; berhentikan dari aplikasi.")
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun stopCapture(stopProjection: Boolean = true) {
        captureManager?.stop()
        captureManager = null
        val activeProjection = projection
        projection = null
        if (stopProjection) activeProjection?.stop()
    }

    private fun createNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Screen capture", NotificationManager.IMPORTANCE_LOW),
        )
    }

    private fun Intent.parcelableIntent(name: String): Intent? = if (Build.VERSION.SDK_INT >= 33) {
        getParcelableExtra(name, Intent::class.java)
    } else {
        @Suppress("DEPRECATION")
        getParcelableExtra(name)
    }

    companion object {
        const val EXTRA_RESULT_CODE = "capture_result_code"
        const val EXTRA_RESULT_DATA = "capture_result_data"
        const val EXTRA_AUTO_BUY = "auto_buy"
        const val EXTRA_TARGET_HERO = "target_hero"
        const val ACTION_SCAN_UPDATE = "com.example.mcggassistant.SCAN_UPDATE"
        const val EXTRA_SCAN_ENABLED = "scan_enabled"
        private const val CHANNEL_ID = "screen_capture"
        private const val NOTIFICATION_ID = 11

        @Volatile
        var isRunning: Boolean = false
            private set

        fun updateScan(context: Context, scanEnabled: Boolean, autoBuy: Boolean, targetHero: String) {
            if (!isRunning) return
            context.sendBroadcast(Intent(ACTION_SCAN_UPDATE).apply {
                setPackage(context.packageName)
                putExtra(EXTRA_SCAN_ENABLED, scanEnabled)
                putExtra(EXTRA_AUTO_BUY, autoBuy)
                putExtra(EXTRA_TARGET_HERO, targetHero)
            })
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, ScreenCaptureService::class.java))
        }
    }
}
