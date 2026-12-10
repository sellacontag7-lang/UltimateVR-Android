package com.ultimatevr.android.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.ultimatevr.android.core.sensors.VrHeadTracker
import com.ultimatevr.android.core.system.DeviceHealthMonitor
import com.ultimatevr.android.data.SocialCatalog
import com.ultimatevr.android.data.VrSettingsState
import com.ultimatevr.android.data.WorkspaceRepository
import kotlinx.coroutines.launch

class LauncherActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Color(0xFF4CC9F0),
                    secondary = Color(0xFF90E0EF),
                    background = Color(0xFF07090E),
                    surface = Color(0xFF101522)
                )
            ) {
                Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFF07090E)) {
                    UltimateVrDashboard()
                }
            }
        }
    }
}

@Composable
fun UltimateVrDashboard() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repo = remember { WorkspaceRepository(context) }
    val headTracker = remember { VrHeadTracker(context) }
    val healthMonitor = remember { DeviceHealthMonitor(context) }

    var settings by remember { mutableStateOf(VrSettingsState()) }
    var selectedPlatforms by remember { mutableStateOf(setOf("youtube", "whatsapp")) }
    val telemetry = remember { healthMonitor.getTelemetry() }

    LaunchedEffect(Unit) {
        settings = repo.loadSettings()
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            settings = settings.copy(handTrackingEnabled = true)
            scope.launch { repo.saveSettings(settings) }
        }
    }

    val ar = settings.isArabic
    val environments = listOf(
        1 to (if (ar) "استوديو معماري فاخر" else "Architectural Penthouse"),
        2 to (if (ar) "الفضاء المداري والأرض" else "Orbital Space & Earth"),
        3 to (if (ar) "جبال الألب عند الغسق" else "Alpine Mountain Dusk"),
        4 to (if (ar) "مدينة مستقبلية ممطرة" else "Future Rain Metropolis"),
        0 to (if (ar) "شاشة سوداء OLED" else "True Black OLED Mode"),
        6 to (if (ar) "كاميرا الواقع المختلط" else "Camera Passthrough")
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF0B101D), Color(0xFF06080D))
                )
            )
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header & Language Toggle
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = if (ar) "الواقع الافتراضي الاحترافي" else "ULTIMATE VR OS",
                        color = Color.White,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (ar) "محرك رسوميات واقعي PBR + تتبع اليد والرأس" else "Photorealistic PBR Engine + Hand & Head Tracking",
                        color = Color(0xFF8D99AE),
                        fontSize = 12.sp
                    )
                }
                OutlinedButton(
                    onClick = {
                        settings = settings.copy(isArabic = !ar)
                        scope.launch { repo.saveSettings(settings) }
                    },
                    border = BorderStroke(1.dp, Color(0xFF2B3548))
                ) {
                    Text(if (ar) "EN" else "عربي", color = Color(0xFF4CC9F0))
                }
            }
        }

        // System Telemetry & Sensor Status Card
        item {
            GlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    StatChip(
                        label = if (ar) "الجيروسكوب" else "Gyroscope",
                        value = if (headTracker.hasGyroscope) "3DoF Active" else "Accel Fallback",
                        ok = headTracker.hasGyroscope
                    )
                    StatChip(
                        label = "RAM",
                        value = "${telemetry.usedRamMb}/${telemetry.totalRamMb} MB",
                        ok = true
                    )
                    StatChip(
                        label = if (ar) "البطارية" else "Battery",
                        value = "${telemetry.batteryPercent}%",
                        ok = telemetry.batteryPercent > 20
                    )
                }
            }
        }

        // Launch VR Button
        item {
            Button(
                onClick = {
                    scope.launch {
                        repo.saveSettings(settings)
                        val intent = Intent(context, VrActivity::class.java).apply {
                            putStringArrayListExtra("SELECTED_PLATFORMS", ArrayList(selectedPlatforms))
                        }
                        context.startActivity(intent)
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0077B6))
            ) {
                Icon(Icons.Default.Visibility, contentDescription = null, tint = Color.White)
                Spacer(Modifier.width(10.dp))
                Text(
                    text = if (ar) "الدخول إلى مساحة VR الواقعية" else "ENTER PHOTOREALISTIC VR SPACE",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
        }

        // Photorealistic Environments Selector
        item {
            Text(
                text = if (ar) "البيئات الواقعية ثلاثية الأبعاد (360°)" else "Photorealistic 360° Environments",
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp
            )
            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(environments) { (id, label) ->
                    FilterChip(
                        selected = settings.envMode == id,
                        onClick = { settings = settings.copy(envMode = id) },
                        label = { Text(label) }
                    )
                }
            }
        }

        // Social Web Floating Windows Selector (13 Platforms)
        item {
            Text(
                text = if (ar) "نوافذ التواصل الاجتماعي العائمة (${selectedPlatforms.size}/13)" else "Floating Social Web Windows (${selectedPlatforms.size}/13)",
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp
            )
            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(SocialCatalog.platforms) { platform ->
                    val isSelected = selectedPlatforms.contains(platform.id)
                    FilterChip(
                        selected = isSelected,
                        onClick = {
                            selectedPlatforms = if (isSelected) {
                                selectedPlatforms - platform.id
                            } else {
                                selectedPlatforms + platform.id
                            }
                        },
                        label = { Text(platform.name) }
                    )
                }
            }
        }

        // Core Controls: VR Mode, Gyroscope, Hand Tracking, IPD & FOV
        item {
            GlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ToggleRow(
                        title = if (ar) "وضع النظارة المجسم (SBS VR)" else "Stereoscopic SBS VR Mode",
                        checked = settings.isVrStereoscopic,
                        onCheckedChange = { settings = settings.copy(isVrStereoscopic = it) }
                    )
                    ToggleRow(
                        title = if (ar) "تتبع حركة الرأس بالجيروسكوب" else "Gyroscope 3DoF Head Tracking",
                        checked = settings.gyroEnabled,
                        onCheckedChange = { settings = settings.copy(gyroEnabled = it) }
                    )
                    ToggleRow(
                        title = if (ar) "تتبع اليد والأصابع الخمسة (بالكاميرا)" else "5-Finger Camera Hand Tracking",
                        checked = settings.handTrackingEnabled,
                        onCheckedChange = { enable ->
                            if (enable) {
                                val granted = ContextCompat.checkSelfPermission(
                                    context, Manifest.permission.CAMERA
                                ) == PackageManager.PERMISSION_GRANTED
                                if (granted) {
                                    settings = settings.copy(handTrackingEnabled = true)
                                } else {
                                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                }
                            } else {
                                settings = settings.copy(handTrackingEnabled = false)
                            }
                        }
                    )

                    Text(
                        text = if (ar) "حساسية الجيروسكوب: ${String.format("%.1f", settings.gyroSensitivity)}x"
                        else "Gyroscope Sensitivity: ${String.format("%.1f", settings.gyroSensitivity)}x",
                        color = Color(0xFFCBD5E1),
                        fontSize = 13.sp
                    )
                    Slider(
                        value = settings.gyroSensitivity,
                        onValueChange = { settings = settings.copy(gyroSensitivity = it) },
                        valueRange = 0.4f..2.2f
                    )

                    Text(
                        text = if (ar) "مجال الرؤية (FOV): ${settings.fovDegrees.toInt()}°"
                        else "Field of View (FOV): ${settings.fovDegrees.toInt()}°",
                        color = Color(0xFFCBD5E1),
                        fontSize = 13.sp
                    )
                    Slider(
                        value = settings.fovDegrees,
                        onValueChange = { settings = settings.copy(fovDegrees = it) },
                        valueRange = 60f..110f
                    )
                }
            }
        }
    }
}

@Composable
fun GlassCard(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = Color(0xCC111827),
        border = BorderStroke(1.dp, Color(0x3394A3B8))
    ) {
        Column(modifier = Modifier.padding(14.dp), content = content)
    }
}

@Composable
fun StatChip(label: String, value: String, ok: Boolean) {
    Column {
        Text(label, color = Color(0xFF94A3B8), fontSize = 11.sp)
        Text(
            value,
            color = if (ok) Color(0xFF4CC9F0) else Color(0xFFF59E0B),
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp
        )
    }
}

@Composable
fun ToggleRow(title: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, color = Color.White, fontSize = 14.sp)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
