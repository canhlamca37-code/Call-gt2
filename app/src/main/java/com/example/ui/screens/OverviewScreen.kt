package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothConnected
import androidx.compose.material.icons.filled.BluetoothDisabled
import androidx.compose.material.icons.filled.HeadsetMic
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.PhoneCallback
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Watch
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.hardware.AudioTelemetrySnapshot
import com.example.hardware.BluetoothSnapshot
import com.example.hardware.BondedBluetoothDevice
import com.example.hardware.CallPlatform
import com.example.hardware.InstalledAppStatus
import com.example.ui.components.StatusPill
import com.example.ui.components.TitaniumPanel
import com.example.ui.theme.CyanPulse
import com.example.ui.theme.ObsidianCanvas
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusAmberBg
import com.example.ui.theme.StatusCrimson
import com.example.ui.theme.StatusCrimsonBg
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.StatusEmeraldBg
import com.example.ui.theme.StatusInfo
import com.example.ui.theme.StatusInfoBg
import com.example.ui.theme.TitaniumBorder
import com.example.ui.theme.TitaniumCard

@Composable
fun OverviewScreen(
  bluetoothState: BluetoothSnapshot,
  audioState: AudioTelemetrySnapshot,
  callSession: com.example.hardware.WatchCallSession,
  isNotifListenerEnabled: Boolean,
  isNotifListenerConnected: Boolean,
  onRefresh: () -> Unit,
  onRunDiagnostics: () -> Unit,
  onOpenCallTab: () -> Unit,
  onOpenMapTab: () -> Unit,
  onOpenResearch: () -> Unit,
  onOpenNotificationListenerSettings: () -> Unit,
  onOpenBluetoothSettings: () -> Unit,
  onOpenApp: (String, String) -> Unit,
  onRouteBluetoothAudio: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Box(
    modifier = modifier.fillMaxSize(),
    contentAlignment = Alignment.TopCenter,
  ) {
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 720.dp),
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      // Hero Watch Banner
      item {
        HeroWatchCard(
          bluetoothState = bluetoothState,
          onRefresh = onRefresh,
          onRunDiagnostics = onRunDiagnostics,
          onOpenCallTab = onOpenCallTab,
        )
      }

      // Live Zalo / Messenger Notification Listener Card
      item {
        TitaniumPanel(
          borderColor = if (callSession.isDetectedFromNotification && callSession.phase != com.example.hardware.CallPhase.ENDED) {
            StatusEmerald.copy(alpha = 0.7f)
          } else if (isNotifListenerEnabled) {
            CyanPulse.copy(alpha = 0.45f)
          } else {
            StatusAmber.copy(alpha = 0.55f)
          },
          containerColor = if (isNotifListenerEnabled) Color(0xFF0C1A24) else StatusAmberBg.copy(alpha = 0.35f),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                  text = if (callSession.isDetectedFromNotification && callSession.phase == com.example.hardware.CallPhase.INCOMING) {
                    "Đang gọi (${callSession.platform.displayName})"
                  } else {
                    "Đọc tên người gọi Zalo & Messenger"
                  },
                  style = MaterialTheme.typography.titleMedium,
                  color = MaterialTheme.colorScheme.onSurface,
                )
              }
              Text(
                text = when {
                  callSession.isDetectedFromNotification && callSession.phase == com.example.hardware.CallPhase.INCOMING ->
                    "${callSession.callerName} · ${callSession.detectedCallTypeLabel}"
                  isNotifListenerEnabled && isNotifListenerConnected ->
                    "Dịch vụ đang lắng nghe riêng Zalo & Messenger để hiển thị tên người gọi."
                  isNotifListenerEnabled ->
                    "Đã bật quyền, đang kết nối lại dịch vụ đọc thông báo..."
                  else ->
                    "Bạn chưa bật quyền Truy cập thông báo. Bật ngay để hiển thị tên người gọi đến Zalo/Messenger."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            if (!isNotifListenerEnabled) {
              Button(
                onClick = onOpenNotificationListenerSettings,
                modifier = Modifier.testTag("overview_enable_notif_listener_button"),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = StatusAmber, contentColor = Color(0xFF231600)),
              ) {
                Text("Bật quyền")
              }
            } else {
              StatusPill(
                text = if (isNotifListenerConnected) "ĐANG BẬT" else "CHỜ KẾT NỐI",
                foreground = if (isNotifListenerConnected) StatusEmerald else StatusAmber,
                background = if (isNotifListenerConnected) StatusEmeraldBg else StatusAmberBg,
              )
            }
          }
        }
      }

      // 2x2 Real Hardware Telemetry Grid
      item {
        val zalo = bluetoothState.installedApps.firstOrNull { it.packageName == CallPlatform.ZALO.packageName }
        val messenger = bluetoothState.installedApps.firstOrNull { it.packageName == CallPlatform.MESSENGER.packageName }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            TelemetryTile(
              title = "Bluetooth HFP",
              value = when {
                !bluetoothState.hasBluetoothHardware -> "Không có BT"
                !bluetoothState.hasConnectPermission -> "Thiếu quyền"
                !bluetoothState.isBluetoothEnabled -> "Đang tắt"
                bluetoothState.connectedHfpDevices.isNotEmpty() -> "Đã kết nối"
                else -> "Chờ GT2"
              },
              detail = bluetoothState.connectedHfpDevices.firstOrNull()?.name ?: bluetoothState.hfpConnectionStateLabel,
              icon = when {
                bluetoothState.connectedHfpDevices.isNotEmpty() -> Icons.Filled.BluetoothConnected
                !bluetoothState.isBluetoothEnabled -> Icons.Filled.BluetoothDisabled
                else -> Icons.Filled.Bluetooth
              },
              accent = if (bluetoothState.connectedHfpDevices.isNotEmpty()) StatusEmerald else StatusAmber,
              modifier = Modifier.weight(1f),
            )
            TelemetryTile(
              title = "Đường âm thanh",
              value = if (audioState.isBluetoothRouteActive) "BT SCO/HFP" else "Loa điện thoại",
              detail = audioState.activeDeviceLabel,
              icon = Icons.Filled.HeadsetMic,
              accent = if (audioState.isBluetoothRouteActive) CyanPulse else StatusInfo,
              modifier = Modifier.weight(1f),
            )
          }
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            TelemetryTile(
              title = "Zalo VoIP",
              value = if (zalo?.isInstalled == true) "Đã cài" else "Chưa cài",
              detail = zalo?.versionName?.let { "v$it · HFP thủ công" } ?: "Cài Zalo để kiểm thử",
              icon = Icons.Filled.PhoneCallback,
              accent = if (zalo?.isInstalled == true) StatusInfo else MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.weight(1f),
            )
            TelemetryTile(
              title = "Messenger",
              value = if (messenger?.isInstalled == true) "Đã cài" else "Chưa cài",
              detail = messenger?.versionName?.let { "v$it · Hạn chế GT2" } ?: "Cài Messenger để kiểm thử",
              icon = Icons.Filled.PhoneCallback,
              accent = if (messenger?.isInstalled == true) StatusInfo else MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.weight(1f),
            )
          }
        }
      }

      // Quick Audio Action Row
      item {
        TitaniumPanel {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "Định tuyến âm thanh thoại",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text = "Chế độ: ${audioState.audioModeLabel}",
                style = MaterialTheme.typography.labelMedium,
                color = CyanPulse,
              )
            }
            Button(
              onClick = onRouteBluetoothAudio,
              modifier = Modifier.testTag("route_hfp_button"),
              shape = RoundedCornerShape(12.dp),
              colors = ButtonDefaults.buttonColors(containerColor = CyanPulse, contentColor = Color(0xFF002320)),
            ) {
              Text("Chuyển HFP")
            }
          }
        }
      }

      // Paired Devices Section
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = "Thiết bị Bluetooth đã ghép đôi",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
          )
          OutlinedButton(
            onClick = onOpenBluetoothSettings,
            modifier = Modifier.testTag("open_bt_settings_button"),
            shape = RoundedCornerShape(12.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
          ) {
            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.size(6.dp))
            Text("Bluetooth", style = MaterialTheme.typography.labelLarge)
          }
        }
      }

      if (bluetoothState.bondedDevices.isEmpty()) {
        item {
          TitaniumPanel(borderColor = StatusAmber.copy(alpha = 0.4f)) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Icon(
                imageVector = Icons.Filled.Watch,
                contentDescription = null,
                tint = StatusAmber,
                modifier = Modifier.size(28.dp),
              )
              Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                  text = if (!bluetoothState.hasConnectPermission) {
                    "Chưa cấp quyền đọc thiết bị Bluetooth"
                  } else {
                    "Chưa phát hiện thiết bị đã ghép đôi"
                  },
                  style = MaterialTheme.typography.titleMedium,
                  color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                  text = bluetoothState.lastError
                    ?: "Hãy ghép đôi Huawei Watch GT2 trong Cài đặt Bluetooth và bật mục 'Âm thanh cuộc gọi'.",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        }
      } else {
        items(bluetoothState.bondedDevices, key = { it.address }) { device ->
          BondedDeviceCard(device = device)
        }
      }

      // Target Apps (Zalo, Messenger, Huawei Health)
      item {
        Text(
          text = "Ứng dụng liên quan",
          style = MaterialTheme.typography.titleLarge,
          color = MaterialTheme.colorScheme.onBackground,
          modifier = Modifier.padding(top = 4.dp),
        )
      }

      items(bluetoothState.installedApps, key = { it.packageName }) { app ->
        InstalledAppCard(app = app, onOpen = { onOpenApp(app.packageName, app.label) })
      }

      // Shortcuts to Map Directions & HFP/GT2 Research + honest notice
      item {
        TitaniumPanel(
          borderColor = CyanPulse.copy(alpha = 0.35f),
          containerColor = Color(0xFF0D1824),
        ) {
          Row(
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Box(
              modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(CyanPulse.copy(alpha = 0.14f)),
              contentAlignment = Alignment.Center,
            ) {
              Icon(Icons.Filled.Shield, contentDescription = null, tint = CyanPulse, modifier = Modifier.size(20.dp))
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Text(
                text = "Bản đồ chỉ đường & Báo cáo kỹ thuật",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text = "Đã bật NotificationListenerService lọc riêng Zalo & Messenger theo yêu cầu của bạn (bản APK sideload). Huawei Health vẫn hoạt động bình thường.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                  onClick = onOpenMapTab,
                  modifier = Modifier.testTag("overview_open_map_button"),
                  shape = RoundedCornerShape(10.dp),
                ) {
                  Text("Mở bản đồ")
                }
                OutlinedButton(
                  onClick = onOpenResearch,
                  modifier = Modifier.testTag("overview_open_research_button"),
                  shape = RoundedCornerShape(10.dp),
                ) {
                  Text("Báo cáo GT2")
                }
              }
            }
          }
        }
      }

      item { Spacer(Modifier.height(12.dp)) }
    }
  }
}

@Composable
private fun HeroWatchCard(
  bluetoothState: BluetoothSnapshot,
  onRefresh: () -> Unit,
  onRunDiagnostics: () -> Unit,
  onOpenCallTab: () -> Unit,
) {
  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(24.dp),
    border = BorderStroke(1.dp, CyanPulse.copy(alpha = 0.35f)),
    color = ObsidianCanvas,
  ) {
    Box(modifier = Modifier.fillMaxWidth().height(212.dp)) {
      Image(
        painter = painterResource(id = R.drawable.img_gt2_hero_banner),
        contentDescription = stringResource(R.string.hero_cd),
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize(),
      )
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(
            Brush.horizontalGradient(
              colors = listOf(
                ObsidianCanvas.copy(alpha = 0.96f),
                ObsidianCanvas.copy(alpha = 0.78f),
                ObsidianCanvas.copy(alpha = 0.2f),
              )
            )
          ),
      )

      Column(
        modifier = Modifier
          .fillMaxSize()
          .padding(18.dp),
        verticalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          val hfpReady = bluetoothState.connectedHfpDevices.isNotEmpty()
          StatusPill(
            text = if (hfpReady) "HFP ĐÃ KẾT NỐI" else "CHỜ KẾT NỐI HFP",
            foreground = if (hfpReady) StatusEmerald else CyanPulse,
            background = if (hfpReady) StatusEmeraldBg.copy(alpha = 0.9f) else Color(0xCC06282B),
            icon = Icons.Filled.Watch,
          )
          IconButton(
            onClick = onRefresh,
            modifier = Modifier.testTag("refresh_overview_button"),
          ) {
            Icon(
              imageVector = Icons.Filled.Refresh,
              contentDescription = stringResource(R.string.cd_refresh),
              tint = Color.White,
            )
          }
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(
            text = "Call GT2",
            style = MaterialTheme.typography.headlineMedium,
            color = Color.White,
          )
          Text(
            text = bluetoothState.detectedWatch?.name
              ?: "Huawei Watch GT2 46mm · VoIP HFP Bridge",
            style = MaterialTheme.typography.bodyMedium,
            color = Color(0xFFC9D6E8),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          Button(
            onClick = onRunDiagnostics,
            modifier = Modifier.testTag("hero_run_tests_button"),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = CyanPulse, contentColor = Color(0xFF002320)),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
          ) {
            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.size(4.dp))
            Text("Kiểm thử A–G", fontWeight = FontWeight.SemiBold)
          }
          OutlinedButton(
            onClick = onOpenCallTab,
            modifier = Modifier.testTag("hero_open_call_button"),
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.45f)),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
          ) {
            Text("Thử gọi GT2")
          }
        }
      }
    }
  }
}

@Composable
private fun TelemetryTile(
  title: String,
  value: String,
  detail: String,
  icon: ImageVector,
  accent: Color,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(18.dp),
    color = TitaniumCard,
    border = BorderStroke(1.dp, TitaniumBorder),
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Box(
          modifier = Modifier
            .size(30.dp)
            .clip(CircleShape)
            .background(accent.copy(alpha = 0.14f)),
          contentAlignment = Alignment.Center,
        ) {
          Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(17.dp))
        }
        Text(
          text = title,
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Text(
        text = value,
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = detail,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun BondedDeviceCard(device: BondedBluetoothDevice) {
  val borderColor = if (device.isHfpConnected) StatusEmerald.copy(alpha = 0.55f) else TitaniumBorder
  TitaniumPanel(borderColor = borderColor) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Box(
        modifier = Modifier
          .size(42.dp)
          .clip(CircleShape)
          .background(
            if (device.isLikelyHuaweiWatch) CyanPulse.copy(alpha = 0.16f)
            else MaterialTheme.colorScheme.surfaceContainerHigh
          ),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = if (device.isLikelyHuaweiWatch) Icons.Filled.Watch else Icons.Filled.Bluetooth,
          contentDescription = null,
          tint = if (device.isLikelyHuaweiWatch) CyanPulse else MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(22.dp),
        )
      }
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
          text = device.name,
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = "${device.deviceClassLabel} · ${device.address}",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      if (device.isHfpConnected) {
        StatusPill("HFP ON", StatusEmerald, StatusEmeraldBg)
      }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      if (device.supportsHfp) StatusPill("HFP", StatusInfo, StatusInfoBg)
      if (device.supportsHsp) StatusPill("HSP", MaterialTheme.colorScheme.onSurfaceVariant, MaterialTheme.colorScheme.surfaceContainerHigh)
      if (device.supportsA2dp) StatusPill("A2DP", MaterialTheme.colorScheme.onSurfaceVariant, MaterialTheme.colorScheme.surfaceContainerHigh)
      if (device.isLikelyHuaweiWatch) StatusPill("GT2 / WATCH", CyanPulse, Color(0xFF072D30))
    }
  }
}

@Composable
private fun InstalledAppCard(
  app: InstalledAppStatus,
  onOpen: () -> Unit,
) {
  TitaniumPanel {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Icon(
        imageVector = if (app.packageName == "com.huawei.health") Icons.Filled.HealthAndSafety else Icons.Filled.PhoneCallback,
        contentDescription = null,
        tint = if (app.isInstalled) CyanPulse else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(24.dp),
      )
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(app.label, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
          StatusPill(
            text = if (app.isInstalled) (app.versionName ?: "ĐÃ CÀI") else "CHƯA CÀI",
            foreground = if (app.isInstalled) StatusEmerald else StatusCrimson,
            background = if (app.isInstalled) StatusEmeraldBg else StatusCrimsonBg,
          )
        }
        Text(
          text = app.telecomIntegrationNote,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      if (app.isInstalled) {
        IconButton(
          onClick = onOpen,
          modifier = Modifier.testTag("open_app_${app.packageName.replace('.', '_')}"),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
            contentDescription = "Mở ${app.label}",
            tint = CyanPulse,
          )
        }
      }
    }
  }
}
