package com.example.mcggassistant.overlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.NotificationCompat
import com.example.mcggassistant.accessibility.AutoGestureAccessibilityService
import com.example.mcggassistant.capture.ScreenCaptureService
import com.example.mcggassistant.config.ConfigRepository
import com.example.mcggassistant.config.ScreenPoint

class OverlayService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var windowManager: WindowManager
    private lateinit var configRepository: ConfigRepository
    private var overlay: LinearLayout? = null
    private var panelBody: View? = null
    private var autoRoll = false
    private var autoBuy = false
    private var scanning = false
    private val rollRunnable = object : Runnable {
        override fun run() {
            if (!autoRoll) return
            val point = configRepository.config.value.shopPoint
            if (!AutoGestureAccessibilityService.tapAt(point.x, point.y)) {
                Toast.makeText(this@OverlayService, "Aktifkan layanan aksesibilitas terlebih dahulu", Toast.LENGTH_SHORT).show()
                autoRoll = false
                return
            }
            handler.postDelayed(this, configRepository.config.value.actionDelayMs)
        }
    }

    override fun onCreate() {
        super.onCreate()
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }
        configRepository = ConfigRepository(this)
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        startAsForeground()
        showOverlay()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_NOT_STICKY

    override fun onDestroy() {
        autoRoll = false
        handler.removeCallbacksAndMessages(null)
        overlay?.let { runCatching { windowManager.removeView(it) } }
        overlay = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun showOverlay() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(8), dp(10), dp(8))
            background = GradientDrawable().apply {
                setColor(Color.rgb(28, 32, 40))
                cornerRadius = dp(14).toFloat()
                setStroke(dp(1), Color.rgb(99, 145, 210))
            }
        }
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        val scroll = ScrollView(this).apply {
            addView(body)
            layoutParams = LinearLayout.LayoutParams(dp(280), dp(360))
        }
        panelBody = scroll
        val header = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            orientation = LinearLayout.HORIZONTAL
        }
        val title = TextView(this).apply {
            text = "MCGG Assistant"
            setTextColor(Color.WHITE)
            textSize = 16f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 0, dp(8), 0)
        }
        val minimize = Button(this).apply {
            text = "−"
            setOnClickListener {
                panelBody?.visibility = if (panelBody?.visibility == View.GONE) View.VISIBLE else View.GONE
            }
        }
        val resize = Button(this).apply {
            text = "+"
            setOnClickListener {
                val params = root.tag as WindowManager.LayoutParams
                val expanded = params.width > dp(300)
                params.width = if (expanded) dp(300) else dp(360)
                scroll.layoutParams = LinearLayout.LayoutParams(
                    if (expanded) dp(280) else dp(340),
                    if (expanded) dp(360) else dp(480),
                )
                windowManager.updateViewLayout(root, params)
            }
        }
        val close = Button(this).apply {
            text = "×"
            setOnClickListener { stopSelf() }
        }
        header.addView(title, LinearLayout.LayoutParams(0, dp(44), 1f))
        header.addView(minimize, LinearLayout.LayoutParams(dp(48), dp(44)))
        header.addView(resize, LinearLayout.LayoutParams(dp(48), dp(44)))
        header.addView(close, LinearLayout.LayoutParams(dp(48), dp(44)))
        root.addView(header)
        header.setOnTouchListener(DragListener(root))

        body.addView(actionButton("Auto Roll: OFF") {
            autoRoll = !autoRoll
            it.text = if (autoRoll) "Auto Roll: ON" else "Auto Roll: OFF"
            handler.removeCallbacks(rollRunnable)
            if (autoRoll) {
                if (!AutoGestureAccessibilityService.isEnabled(this@OverlayService)) {
                    autoRoll = false
                    it.text = "Auto Roll: OFF"
                    toast("Aktifkan layanan aksesibilitas terlebih dahulu")
                } else {
                    handler.post(rollRunnable)
                }
            }
        })
        body.addView(actionButton("Auto Buy: OFF") {
            if (!AutoGestureAccessibilityService.isEnabled(this@OverlayService)) {
                toast("Aktifkan layanan aksesibilitas terlebih dahulu")
                return@actionButton
            }
            if (!autoBuy && configRepository.config.value.selectedHero.isBlank()) {
                toast("Pilih hero target terlebih dahulu")
                return@actionButton
            }
            autoBuy = !autoBuy
            it.text = if (autoBuy) "Auto Buy: ON" else "Auto Buy: OFF"
            updateScanState()
        })
        body.addView(actionButton("Scan Board: OFF") {
            if (!ScreenCaptureService.isRunning) {
                toast("Mulai tangkap layar dari aplikasi terlebih dahulu")
                return@actionButton
            }
            scanning = !scanning
            it.text = if (scanning) "Scan Board: ON" else "Scan Board: OFF"
            updateScanState()
        })

        root.addView(scroll)
        val params = WindowManager.LayoutParams(
            dp(300),
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            },
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(12)
            y = dp(120)
        }
        root.tag = params
        overlay = root
        windowManager.addView(root, params)
        addConfigurationControls(body)
    }

    private fun addConfigurationControls(body: LinearLayout) {
        val config = configRepository.config.value
        body.addView(label("Hero & lineup"))
        val heroInput = EditText(this).apply {
            hint = "Nama target hero"
            setText(config.selectedHero)
            setTextColor(Color.WHITE)
            setHintTextColor(Color.LTGRAY)
            setSingleLine()
        }
        body.addView(heroInput)
        val lineupInput = EditText(this).apply {
            hint = "Nama lineup"
            setText(config.lineupName)
            setTextColor(Color.WHITE)
            setHintTextColor(Color.LTGRAY)
            setSingleLine()
        }
        body.addView(lineupInput)
        body.addView(actionButton("Simpan lineup") {
            configRepository.update { it.copy(selectedHero = heroInput.text.toString(), lineupName = lineupInput.text.toString()) }
            if (!configRepository.saveLineup()) {
                toast("Nama lineup wajib diisi")
                return@actionButton
            }
            if (scanning || autoBuy) updateScanState()
            toast("Lineup disimpan")
        })
        body.addView(actionButton("Muat lineup") {
            val name = lineupInput.text.toString()
            if (configRepository.loadLineup(name)) {
                heroInput.setText(configRepository.config.value.selectedHero)
                if (scanning || autoBuy) updateScanState()
                toast("Lineup dimuat")
            } else {
                toast("Lineup tidak ditemukan")
            }
        })
        body.addView(label("Kalibrasi titik sentuh (x, y)"))
        addPointEditor(body, "Shop / refresh", config.shopPoint) { point ->
            configRepository.update { it.copy(shopPoint = point) }
        }
        addPointEditor(body, "Board", config.boardPoint) { point ->
            configRepository.update { it.copy(boardPoint = point) }
        }
        addPointEditor(body, "Deploy", config.deployPoint) { point ->
            configRepository.update { it.copy(deployPoint = point) }
        }
        addPointEditor(body, "Sell", config.sellPoint) { point ->
            configRepository.update { it.copy(sellPoint = point) }
        }
        addPointEditor(body, "Hero bermasalah", config.problemHeroPoint) { point ->
            configRepository.update { it.copy(problemHeroPoint = point) }
        }
        body.addView(label("Kalibrasi diatur dalam koordinat piksel layar. Level, gold minimum, mode jual, dan jeda tersedia di aplikasi."))
        body.addView(actionButton("Buka aplikasi") {
            startActivity(
                Intent(this, com.example.mcggassistant.MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        })
    }

    private fun addPointEditor(
        body: LinearLayout,
        title: String,
        initial: ScreenPoint,
        onSave: (ScreenPoint) -> Unit,
    ) {
        body.addView(label(title))
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val xInput = coordinateInput(initial.x)
        val yInput = coordinateInput(initial.y)
        row.addView(xInput, LinearLayout.LayoutParams(0, dp(48), 1f))
        row.addView(yInput, LinearLayout.LayoutParams(0, dp(48), 1f))
        row.addView(Button(this).apply {
            text = "Set"
            setOnClickListener {
                val x = xInput.text.toString().toIntOrNull()
                val y = yInput.text.toString().toIntOrNull()
                if (x == null || y == null || x < 0 || y < 0) {
                    toast("Koordinat harus berupa bilangan non-negatif")
                } else {
                    onSave(ScreenPoint(x, y))
                    toast("$title diperbarui")
                }
            }
        })
        body.addView(row)
    }

    private fun updateScanState() {
        if (!ScreenCaptureService.isRunning) {
            toast("Mulai tangkap layar dari aplikasi terlebih dahulu")
            return
        }
        if (autoBuy && !AutoGestureAccessibilityService.isEnabled(this)) {
            toast("Aktifkan aksesibilitas untuk gesture")
            return
        }
        ScreenCaptureService.updateScan(
            this,
            scanning || autoBuy,
            autoBuy,
            configRepository.config.value.selectedHero,
        )
    }

    private fun startAsForeground() {
        val channelId = "overlay_controls"
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(channelId, "Overlay controls", NotificationManager.IMPORTANCE_LOW),
        )
        val notification: Notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("MCGG Assistant overlay")
            .setContentText("Panel kontrol sedang berjalan")
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(10, notification, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(10, notification)
        }
    }

    private fun actionButton(textValue: String, onClick: (Button) -> Unit) =
        Button(this).apply {
            text = textValue
            setOnClickListener { onClick(this) }
        }

    private fun label(value: String) = TextView(this).apply {
        text = value
        setTextColor(Color.WHITE)
        setPadding(0, dp(8), 0, dp(4))
    }

    private fun coordinateInput(value: Int) = EditText(this).apply {
        setText(value.toString())
        hint = "px"
        inputType = android.text.InputType.TYPE_CLASS_NUMBER
        setTextColor(Color.WHITE)
    }

    private fun toast(value: String) = Toast.makeText(this, value, Toast.LENGTH_SHORT).show()

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private inner class DragListener(private val view: View) : View.OnTouchListener {
        private var startX = 0
        private var startY = 0
        private var touchX = 0f
        private var touchY = 0f

        override fun onTouch(v: View, event: MotionEvent): Boolean {
            val params = view.tag as WindowManager.LayoutParams
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    startX = params.x
                    startY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = startX + (event.rawX - touchX).toInt()
                    params.y = startY + (event.rawY - touchY).toInt()
                    windowManager.updateViewLayout(view, params)
                    return true
                }
            }
            return false
        }
    }

    companion object {
        fun stop(context: Context) {
            context.stopService(Intent(context, OverlayService::class.java))
        }
    }
}
