package com.example.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.db.DiagnosticLogEntity
import com.example.hardware.AudioTelemetrySnapshot
import com.example.hardware.DiagnosticStatus
import com.example.hardware.DiagnosticTestItem
import com.example.ui.components.DiagnosticBadge
import com.example.ui.components.StatusPill
import com.example.ui.components.TitaniumPanel
import com.example.ui.theme.CyanPulse
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusAmberBg
import com.example.ui.theme.StatusCrimson
import com.example.ui.theme.StatusCrimsonBg
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.StatusEmeraldBg
import com.example.ui.theme.StatusInfo
import com.example.ui.theme.StatusInfoBg
import com.example.ui.theme.TitaniumBorder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DiagnosticsScreen(
  diagnostics: List<DiagnosticTestItem>,
  bluetoothState: com.example.hardware.BluetoothSnapshot,
  audioState: AudioTelemetrySnapshot,
  isNotifListenerEnabled: Boolean,
  isNotifListenerConnected: Boolean,
  isBatteryOptIgnored: Boolean,
  capturedMessageCount: Int,
  zaloEventCount: Int,
  messengerEventCount: Int,
  logs: List<DiagnosticLogEntity>,
  onRunAll: () -> Unit,
  onRunSingleTest: (String) -> Unit,
  onClearLogs: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val dateFormatter = remember { SimpleDateFormat("HH:mm:ss dd/MM", Locale.getDefault()) }

  Box(
    modifier = modifier.fillMaxSize(),
    contentAlignment = Alignment.TopCenter,
  ) {
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 720.dp),
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Kiểm tra hệ thống & Test A–G",
              style = MaterialTheme.typography.headlineSmall,
              color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
              text = "Trạng thái thời gian thực: Thông báo, Zalo, Messenger, GT2, HFP & Mic/Loa.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Button(
            onClick = onRunAll,
            modifier = Modifier.testTag("run_all_diagnostics_button"),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = CyanPulse, contentColor = Color(0xFF002320)),
          ) {
            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.size(4.dp))
            Text("Chạy A/B/G")
          }
        }
      }

      // Dedicated 8-point real System Check card
      item {
        SystemCheckDashboardCard(
          bluetoothState = bluetoothState,
          audioState = audioState,
          isNotifListenerEnabled = isNotifListenerEnabled,
          isNotifListenerConnected = isNotifListenerConnected,
          isBatteryOptIgnored = isBatteryOptIgnored,
          capturedMessageCount = capturedMessageCount,
          zaloEventCount = zaloEventCount,
          messengerEventCount = messengerEventCount,
        )
      }

      // Live audio RMS / dBFS meter card
      item {
        LiveAudioMeterCard(audioState = audioState)
      }

      // Diagnostic Tests A..G
      items(diagnostics, key = { it.code }) { item ->
        val isActiveContinuous = (item.code == "C" && audioState.isLoopbackRunning) ||
          (item.code == "D" && audioState.isMicTestRunning) ||
          (item.code == "E" && audioState.isSpeakerTestRunning)

        DiagnosticItemCard(
          item = item,
          isRunningContinuous = isActiveContinuous,
          onAction = { onRunSingleTest(item.code) },
        )
      }

      // Persistent Room Logs Header
      item {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(Icons.Filled.History, contentDescription = null, tint = CyanPulse, modifier = Modifier.size(20.dp))
            Text(
              text = "Nhật ký kiểm thử (${logs.size})",
              style = MaterialTheme.typography.titleLarge,
              color = MaterialTheme.colorScheme.onBackground,
            )
          }
          if (logs.isNotEmpty()) {
            IconButton(
              onClick = onClearLogs,
              modifier = Modifier.testTag("clear_logs_button"),
            ) {
              Icon(
                imageVector = Icons.Filled.DeleteOutline,
                contentDescription = "Xóa nhật ký kiểm thử",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }

      if (logs.isEmpty()) {
        item {
          TitaniumPanel {
            Text(
              text = "Chưa có bản ghi kiểm thử nào. Chạy mục A–G để lưu bằng chứng tương thích thực tế trên thiết bị của bạn.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      } else {
        items(logs, key = { it.id }) { log ->
          val (fg, bg) = when (log.status) {
            "PASS" -> StatusEmerald to StatusEmeraldBg
            "FAIL" -> StatusCrimson to StatusCrimsonBg
            "PARTIAL", "LIMITATION", "WARN" -> StatusAmber to StatusAmberBg
            else -> StatusInfo to StatusInfoBg
          }
          Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, TitaniumBorder),
          ) {
            Column(
              modifier = Modifier.padding(12.dp),
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  StatusPill("[${log.testCode}] ${log.status}", fg, bg)
                  Text(
                    text = log.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                }
                Text(
                  text = dateFormatter.format(Date(log.timestampMs)),
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Text(
                text = log.details,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }

      item { Spacer(Modifier.height(12.dp)) }
    }
  }
}

@Composable
private fun LiveAudioMeterCard(audioState: AudioTelemetrySnapshot) {
  val animatedLevel by animateFloatAsState(
    targetValue = audioState.micRmsNormalized,
    animationSpec = tween(durationMillis = 80),
    label = "rms_level",
  )

  TitaniumPanel(
    borderColor = if (audioState.isMicTestRunning || audioState.isLoopbackRunning || audioState.isSpeakerTestRunning) {
      CyanPulse.copy(alpha = 0.65f)
    } else {
      TitaniumBorder
    },
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(Icons.Filled.GraphicEq, contentDescription = null, tint = CyanPulse, modifier = Modifier.size(20.dp))
        Text("Giám sát âm thanh thoại", style = MaterialTheme.typography.titleMedium)
      }
      Text(
        text = "Peak: ${"%.1f".format(audioState.peakDbFs)} dBFS",
        style = MaterialTheme.typography.labelMedium,
        color = CyanPulse,
      )
    }

    // Meter bar
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .height(12.dp)
        .clip(RoundedCornerShape(50))
        .background(Color(0xFF0A1019)),
    ) {
      Box(
        modifier = Modifier
          .fillMaxHeight()
          .fillMaxWidth(animatedLevel.coerceIn(0.02f, 1f))
          .clip(RoundedCornerShape(50))
          .background(
            Brush.horizontalGradient(
              listOf(CyanPulse, StatusEmerald, StatusAmber, StatusCrimson)
            )
          ),
      )
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Text(
        text = "Tuyến: ${audioState.activeDeviceLabel}",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Text(
        text = "${"%.1f".format(audioState.micDbFs)} dBFS",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurface,
      )
    }
    Text(
      text = audioState.lastAudioEvent,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

@Composable
private fun DiagnosticItemCard(
  item: DiagnosticTestItem,
  isRunningContinuous: Boolean,
  onAction: () -> Unit,
) {
  val borderColor = when (item.status) {
    DiagnosticStatus.PASS -> StatusEmerald.copy(alpha = 0.5f)
    DiagnosticStatus.FAIL -> StatusCrimson.copy(alpha = 0.45f)
    DiagnosticStatus.PARTIAL, DiagnosticStatus.LIMITATION -> StatusAmber.copy(alpha = 0.45f)
    DiagnosticStatus.RUNNING -> StatusInfo.copy(alpha = 0.6f)
    DiagnosticStatus.IDLE -> TitaniumBorder
  }

  TitaniumPanel(borderColor = borderColor) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Box(
        modifier = Modifier
          .size(34.dp)
          .clip(CircleShape)
          .background(CyanPulse.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center,
      ) {
        Text(
          text = item.code,
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
          color = CyanPulse,
        )
      }
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = item.title,
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = item.subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    Surface(
      modifier = Modifier.fillMaxWidth(),
      shape = RoundedCornerShape(12.dp),
      color = Color(0xFF0A1019),
    ) {
      Text(
        text = item.detail,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(10.dp),
      )
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      DiagnosticBadge(status = item.status)
      OutlinedButton(
        onClick = onAction,
        modifier = Modifier.testTag("run_test_${item.code.lowercase()}_button"),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, if (isRunningContinuous) StatusCrimson else CyanPulse.copy(alpha = 0.65f)),
        colors = ButtonDefaults.outlinedButtonColors(
          contentColor = if (isRunningContinuous) StatusCrimson else CyanPulse,
        ),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
      ) {
        Icon(
          imageVector = if (isRunningContinuous) Icons.Filled.Stop else Icons.Filled.PlayArrow,
          contentDescription = null,
          modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.size(4.dp))
        Text(
          text = when {
            isRunningContinuous -> "Dừng & Chấm điểm"
            item.code == "F" -> "Đổ chuông GT2"
            item.code == "E" -> "Phát loa 2s"
            item.code == "D" -> "Đo Micro"
            item.code == "C" -> "Bật 2 chiều"
            else -> "Kiểm tra"
          },
          style = MaterialTheme.typography.labelLarge,
        )
      }
    }
  }
}

@Composable
private fun SystemCheckDashboardCard(
  bluetoothState: com.example.hardware.BluetoothSnapshot,
  audioState: AudioTelemetrySnapshot,
  isNotifListenerEnabled: Boolean,
  isNotifListenerConnected: Boolean,
  isBatteryOptIgnored: Boolean,
  capturedMessageCount: Int,
  zaloEventCount: Int,
  messengerEventCount: Int,
) {
  val zaloInstalled = bluetoothState.installedApps.any {
    it.packageName == com.example.hardware.CallPlatform.ZALO.packageName && it.isInstalled
  }
  val messengerInstalled = bluetoothState.installedApps.any {
    it.packageName == com.example.hardware.CallPlatform.MESSENGER.packageName && it.isInstalled
  }
  val gt2Connected = bluetoothState.connectedHfpDevices.any { it.isLikelyHuaweiWatch }
  val hfpActive = bluetoothState.isHfpProxyReady && bluetoothState.connectedHfpDevices.isNotEmpty()
  val hasMicSpeaker = audioState.availableEndpoints.isNotEmpty()

  val checks = listOf(
    Triple(
      "Quyền đọc thông báo",
      when {
        isNotifListenerEnabled && isNotifListenerConnected -> "Đang hoạt động"
        isNotifListenerEnabled -> "Đã cấp · Chờ rebind"
        else -> "Chưa bật"
      },
      if (isNotifListenerEnabled && isNotifListenerConnected) StatusEmerald to StatusEmeraldBg
      else if (isNotifListenerEnabled) StatusAmber to StatusAmberBg
      else StatusCrimson to StatusCrimsonBg,
    ),
    Triple(
      "Zalo đã phát hiện",
      if (zaloInstalled) "Đã cài · $zaloEventCount tin" else "Chưa cài",
      if (zaloInstalled) StatusEmerald to StatusEmeraldBg else StatusCrimson to StatusCrimsonBg,
    ),
    Triple(
      "Messenger đã phát hiện",
      if (messengerInstalled) "Đã cài · $messengerEventCount tin" else "Chưa cài",
      if (messengerInstalled) StatusEmerald to StatusEmeraldBg else StatusCrimson to StatusCrimsonBg,
    ),
    Triple(
      "Bluetooth hệ thống",
      when {
        !bluetoothState.hasBluetoothHardware -> "Không có BT"
        bluetoothState.isBluetoothEnabled -> "Đã bật (${bluetoothState.bondedDevices.size} ghép đôi)"
        else -> "Đang tắt"
      },
      if (bluetoothState.isBluetoothEnabled) StatusEmerald to StatusEmeraldBg else StatusCrimson to StatusCrimsonBg,
    ),
    Triple(
      "Huawei Watch GT2",
      when {
        gt2Connected -> bluetoothState.connectedHfpDevices.first { it.isLikelyHuaweiWatch }.name
        bluetoothState.detectedWatch != null -> "Đã ghép đôi · HFP tắt"
        else -> "Chưa thấy GT2"
      },
      when {
        gt2Connected -> StatusEmerald to StatusEmeraldBg
        bluetoothState.detectedWatch != null -> StatusAmber to StatusAmberBg
        else -> StatusCrimson to StatusCrimsonBg
      },
    ),
    Triple(
      "Đường truyền HFP / SCO",
      if (hfpActive) (if (bluetoothState.isScoAudioOn) "HFP + SCO BẬT" else "HFP SẴN SÀNG") else "Chưa hoạt động",
      if (hfpActive) StatusEmerald to StatusEmeraldBg else StatusAmber to StatusAmberBg,
    ),
    Triple(
      "Micro & Loa thoại",
      if (hasMicSpeaker) "${audioState.availableEndpoints.size} đầu ra khả dụng" else "Chưa sẵn sàng",
      if (hasMicSpeaker) StatusEmerald to StatusEmeraldBg else StatusAmber to StatusAmberBg,
    ),
    Triple(
      "Pin nền (TECNO HiOS)",
      if (isBatteryOptIgnored) "Đã bỏ tối ưu" else "Đang bị tối ưu",
      if (isBatteryOptIgnored) StatusEmerald to StatusEmeraldBg else StatusAmber to StatusAmberBg,
    ),
  )

  TitaniumPanel(borderColor = CyanPulse.copy(alpha = 0.45f)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = "Kiểm tra hệ thống trực tiếp",
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
      )
      StatusPill("$capturedMessageCount TIN LƯU", StatusInfo, StatusInfoBg)
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      checks.forEach { (label, value, colors) ->
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
          )
          StatusPill(value, colors.first, colors.second)
        }
      }
    }
  }
}

