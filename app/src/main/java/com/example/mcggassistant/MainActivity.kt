package com.example.mcggassistant

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.flow.MutableStateFlow
import com.example.mcggassistant.accessibility.AutoGestureAccessibilityService
import com.example.mcggassistant.capture.ScreenCaptureService
import com.example.mcggassistant.config.SaleMode
import com.example.mcggassistant.overlay.OverlayService

class MainActivity : ComponentActivity() {
    private val permissionRefresh = MutableStateFlow(0)

    private val captureLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            val intent = Intent(this, ScreenCaptureService::class.java).apply {
                putExtra(ScreenCaptureService.EXTRA_RESULT_CODE, result.resultCode)
                putExtra(ScreenCaptureService.EXTRA_RESULT_DATA, result.data)
            }
            androidx.core.content.ContextCompat.startForegroundService(this, intent)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val permissionVersion by permissionRefresh.collectAsState()
            MaterialTheme {
                AssistantHome(
                    onStartCapture = ::requestCapture,
                    permissionVersion = permissionVersion,
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        permissionRefresh.value += 1
    }

    private fun requestCapture() {
        val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        captureLauncher.launch(manager.createScreenCaptureIntent())
    }
}

@Composable
private fun AssistantHome(
    onStartCapture: () -> Unit,
    permissionVersion: Int,
    model: MainViewModel = viewModel(),
) {
    val context = LocalContext.current
    val config by model.config.collectAsState()
    var heroFilter by remember { mutableStateOf("All") }
    val currentPermissionVersion = remember(permissionVersion) { permissionVersion }
    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("MCGG Assistant", style = MaterialTheme.typography.headlineMedium)
        Text("Izin perangkat")
        StatusCard(
            "Overlay",
            Settings.canDrawOverlays(context),
            "Buka pengaturan overlay",
        ) {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")),
            )
        }
        StatusCard(
            "Accessibility gesture",
            AutoGestureAccessibilityService.isEnabled(context),
            "Buka pengaturan aksesibilitas",
        ) {
            context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        StatusCard(
            "Notifikasi",
            Build.VERSION.SDK_INT < 33 ||
                context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED,
            "Minta izin notifikasi",
        ) {
            if (Build.VERSION.SDK_INT >= 33) {
                notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        val shizukuAvailable = remember(context, currentPermissionVersion) {
            listOf("moe.shizuku.privileged.api", "rikka.shizuku").any { packageName ->
                runCatching { context.packageManager.getPackageInfo(packageName, 0) }.isSuccess
            }
        }
        Text("Shizuku: ${if (shizukuAvailable) "tersedia (opsional, belum digunakan)" else "tidak terpasang"}")
        Text("Tangkap layar: ${if (ScreenCaptureService.isRunning) "aktif" else "tidak aktif"}")

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                if (Settings.canDrawOverlays(context)) {
                    androidx.core.content.ContextCompat.startForegroundService(
                        context, Intent(context, OverlayService::class.java),
                    )
                } else {
                    context.startActivity(
                        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")),
                    )
                }
            }) { Text("Mulai overlay") }
            OutlinedButton(onClick = {
                context.stopService(Intent(context, OverlayService::class.java))
            }) { Text("Hentikan") }
        }
        Button(onClick = onStartCapture, modifier = Modifier.fillMaxWidth()) {
            Text("Mulai / izinkan tangkap layar")
        }
        OutlinedButton(
            onClick = { ScreenCaptureService.stop(context) },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Hentikan tangkap layar")
        }
        Text("Konfigurasi")
        TextField(
            value = config.selectedHero,
            onValueChange = { value -> model.updateConfig { it.copy(selectedHero = value) } },
            label = { Text("Hero target") },
            modifier = Modifier.fillMaxWidth(),
        )
        TextField(
            value = config.lineupName,
            onValueChange = { value -> model.updateConfig { it.copy(lineupName = value) } },
            label = { Text("Nama lineup") },
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                Toast.makeText(
                    context,
                    if (model.saveLineup()) "Lineup disimpan" else "Nama lineup wajib diisi",
                    Toast.LENGTH_SHORT,
                ).show()
            }) { Text("Simpan lineup") }
            OutlinedButton(onClick = {
                Toast.makeText(
                    context,
                    if (model.loadLineup(config.lineupName)) "Lineup dimuat" else "Lineup tidak ditemukan",
                    Toast.LENGTH_SHORT,
                ).show()
            }) { Text("Muat lineup") }
        }
        val availableHeroes = remember(context) {
            context.assets.list("heroes").orEmpty().mapNotNull { filename ->
                val cost = Regex("""_([1-5])\.""").find(filename)?.groupValues?.get(1) ?: return@mapNotNull null
                filename.substringBeforeLast('.') to cost
            }
        }
        Text("Filter hero: $heroFilter")
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("All", "1", "2", "3", "4", "5").forEach { cost ->
                OutlinedButton(onClick = { heroFilter = cost }) { Text(cost) }
            }
        }
        availableHeroes.filter { heroFilter == "All" || it.second == heroFilter }.forEach { (name, cost) ->
            OutlinedButton(
                onClick = { model.updateConfig { it.copy(selectedHero = name) } },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("$name · cost $cost")
            }
        }
        Text("Level commander: ${config.level}")
        Slider(
            value = config.level.toFloat(),
            onValueChange = { value ->
                model.updateConfig { it.copy(level = value.toInt().coerceIn(1, 10)) }
            },
            valueRange = 1f..10f,
            steps = 8,
        )
        Text("Gold minimum: ${config.minimumGold}")
        Slider(
            value = config.minimumGold.toFloat(),
            onValueChange = { value -> model.updateConfig { it.copy(minimumGold = value.toInt()) } },
            valueRange = 0f..50f,
            steps = 49,
        )
        Text("Mode jual: ${config.saleMode.name}")
        OutlinedButton(onClick = {
            model.updateConfig {
                it.copy(saleMode = if (it.saleMode == SaleMode.BENCH_ONLY) {
                    SaleMode.ARENA_AND_BENCH
                } else {
                    SaleMode.BENCH_ONLY
                })
            }
        }) { Text("Ganti mode jual") }
        Text("Jeda aksi: ${config.actionDelayMs} ms")
        Slider(
            value = config.actionDelayMs.toFloat(),
            onValueChange = { value ->
                model.updateConfig { it.copy(actionDelayMs = value.toLong()) }
            },
            valueRange = 250f..5_000f,
            steps = 18,
        )
        Text("Koordinat kalibrasi tersimpan sebagai konfigurasi awal; kalibrasi perangkat dilakukan di panel overlay.")
    }
}

@Composable
private fun StatusCard(title: String, enabled: Boolean, action: String, onClick: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text(title)
                Text(if (enabled) "Aktif" else "Belum aktif")
            }
            OutlinedButton(onClick = onClick) { Text(action) }
        }
    }
}
