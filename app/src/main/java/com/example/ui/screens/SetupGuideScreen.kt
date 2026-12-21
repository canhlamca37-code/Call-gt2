package com.example.ui.screens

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.hardware.BluetoothHfpManager
import com.example.hardware.CallPlatform
import com.example.hardware.PermissionStatusItem
import com.example.ui.components.StatusPill
import com.example.ui.components.TitaniumPanel
import com.example.ui.theme.CyanPulse
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusAmberBg
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.StatusEmeraldBg

@Composable
fun SetupGuideScreen(
  permissions: List<PermissionStatusItem>,
  isNotifListenerEnabled: Boolean,
  isNotifListenerConnected: Boolean,
  isBatteryOptIgnored: Boolean,
  isBridgeServiceRunning: Boolean,
  onRequestPermission: (String) -> Unit,
  onOpenNotificationListenerSettings: () -> Unit,
  onRebindNotificationListener: () -> Unit,
  onToggleBridgeService: () -> Unit,
  onOpenBatteryOptimizationSettings: () -> Unit,
  onOpenBluetoothSettings: () -> Unit,
  onOpenSoundSettings: () -> Unit,
  onOpenResearch: () -> Unit,
  onOpenApp: (String, String) -> Unit,
  onRefresh: () -> Unit,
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
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Cấp quyền & Tối ưu TECNO",
              style = MaterialTheme.typography.headlineSmall,
              color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
              text = "Phiên bản APK Sideload · Không phụ thuộc Google Play Services.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          OutlinedButton(
            onClick = onOpenResearch,
            modifier = Modifier.testTag("setup_open_research_button"),
            shape = RoundedCornerShape(10.dp),
          ) {
            Icon(Icons.Filled.MenuBook, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.size(4.dp))
            Text("HFP/GT2")
          }
        }
      }

      // Step-by-step Notification Access Wizard (Requirement #3)
      item {
        TitaniumPanel(
          borderColor = if (isNotifListenerEnabled && isNotifListenerConnected) {
            StatusEmerald.copy(alpha = 0.6f)
          } else {
            StatusAmber.copy(alpha = 0.6f)
          },
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "Hướng dẫn bật quyền Thông báo",
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )
            StatusPill(
              text = when {
                isNotifListenerEnabled && isNotifListenerConnected -> "ĐÃ KẾT NỐI"
                isNotifListenerEnabled -> "CHỜ REBIND"
                else -> "CHƯA BẬT"
              },
              foreground = if (isNotifListenerEnabled && isNotifListenerConnected) StatusEmerald else StatusAmber,
              background = if (isNotifListenerEnabled && isNotifListenerConnected) StatusEmeraldBg else StatusAmberBg,
            )
          }
          listOf(
            "Bước 1: Bấm nút 'Mở cài đặt Truy cập thông báo' bên dưới.",
            "Bước 2: Tìm mục 'Call GT2' trong danh sách.",
            "Bước 3: Gạt bật quyền truy cập thông báo (nếu bị xám trên Android 13+, vào Thông tin ứng dụng → ⋮ → Cho phép cài đặt bị hạn chế).",
            "Bước 4: Quay lại app và bấm 'Kiểm tra lại' để xác nhận dịch vụ đang lắng nghe Zalo & Messenger.",
          ).forEach { step ->
            Text(
              text = step,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Button(
              onClick = onOpenNotificationListenerSettings,
              modifier = Modifier.weight(1f).testTag("wizard_open_notif_settings_button"),
              shape = RoundedCornerShape(10.dp),
              colors = ButtonDefaults.buttonColors(containerColor = CyanPulse, contentColor = Color(0xFF002320)),
            ) {
              Icon(Icons.Filled.NotificationsActive, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.size(6.dp))
              Text("Mở quyền")
            }
            OutlinedButton(
              onClick = onRebindNotificationListener,
              modifier = Modifier.testTag("wizard_rebind_button"),
              shape = RoundedCornerShape(10.dp),
            ) {
              Icon(Icons.Filled.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.size(4.dp))
              Text("Rebind")
            }
            OutlinedButton(
              onClick = onRefresh,
              modifier = Modifier.testTag("wizard_refresh_button"),
              shape = RoundedCornerShape(10.dp),
            ) {
              Icon(Icons.Filled.Refresh, contentDescription = "Kiểm tra lại", modifier = Modifier.size(16.dp))
            }
          }
        }
      }

      // TECNO HiOS Optimization & Foreground Monitor Service (Requirement #7)
      item {
        TitaniumPanel(borderColor = CyanPulse.copy(alpha = 0.45f)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
              Text(
                text = "Dịch vụ nền giám sát HFP (TECNO / HiOS)",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text = "Tự động kiểm tra & khôi phục proxy Bluetooth HFP + rebind NotificationListener khi mất kết nối.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Switch(
              checked = isBridgeServiceRunning,
              onCheckedChange = { onToggleBridgeService() },
              modifier = Modifier.testTag("bridge_service_switch"),
            )
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "Bỏ tối ưu pin Android",
              style = MaterialTheme.typography.titleSmall,
              color = MaterialTheme.colorScheme.onSurface,
            )
            StatusPill(
              text = if (isBatteryOptIgnored) "ĐÃ BỎ TỐI ƯU" else "CẦN THIẾT LẬP",
              foreground = if (isBatteryOptIgnored) StatusEmerald else StatusAmber,
              background = if (isBatteryOptIgnored) StatusEmeraldBg else StatusAmberBg,
            )
          }

          listOf(
            "• TECNO Phone Master → Quản lý tự khởi chạy (Auto-start) → BẬT Call GT2 & Huawei Health.",
            "• Màn hình Đa nhiệm (Recent Apps) → kéo xuống hoặc nhấn biểu tượng Khóa ứng dụng.",
            "• Cài đặt Pin → Tối ưu pin → chọn 'Không tối ưu' (Unrestricted).",
          ).forEach { tip ->
            Text(
              text = tip,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }

          Button(
            onClick = onOpenBatteryOptimizationSettings,
            modifier = Modifier.fillMaxWidth().testTag("open_battery_opt_button"),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = CyanPulse, contentColor = Color(0xFF002320)),
          ) {
            Icon(Icons.Filled.BatteryChargingFull, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.size(6.dp))
            Text("Mở cài đặt Bỏ tối ưu pin")
          }
        }
      }

      // Live Permission Checklist
      item {
        Text(
          text = "Trạng thái quyền Android",
          style = MaterialTheme.typography.titleLarge,
          color = MaterialTheme.colorScheme.onBackground,
        )
      }

      items(permissions, key = { it.key }) { perm ->
        TitaniumPanel(
          borderColor = if (perm.isGranted) StatusEmerald.copy(alpha = 0.45f) else StatusAmber.copy(alpha = 0.45f),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = perm.title,
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface,
              modifier = Modifier.weight(1f),
            )
            StatusPill(
              text = if (perm.isGranted) "ĐÃ CẤP" else "CẦN CẤP",
              foreground = if (perm.isGranted) StatusEmerald else StatusAmber,
              background = if (perm.isGranted) StatusEmeraldBg else StatusAmberBg,
              icon = if (perm.isGranted) Icons.Filled.CheckCircle else null,
            )
          }
          Text(
            text = perm.reason,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          when {
            perm.isSpecialSettingsPermission && !perm.isGranted -> {
              Button(
                onClick = onOpenNotificationListenerSettings,
                modifier = Modifier.testTag("grant_notification_listener_button"),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = StatusAmber, contentColor = Color(0xFF231600)),
              ) {
                Icon(Icons.Filled.NotificationsActive, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.size(6.dp))
                Text("Mở Truy cập thông báo")
              }
            }
            perm.isRuntimeRequestable && !perm.isGranted -> {
              Button(
                onClick = { onRequestPermission(perm.key) },
                modifier = Modifier.testTag("grant_perm_${perm.key.substringAfterLast('.').lowercase()}"),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = CyanPulse, contentColor = Color(0xFF002320)),
              ) {
                Icon(Icons.Filled.Security, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.size(6.dp))
                Text("Cấp quyền ngay")
              }
            }
          }
        }
      }

      // Quick Bluetooth & App Launchers
      item {
        TitaniumPanel {
          Text(
            text = "Cấu hình Bluetooth GT2 & Ứng dụng",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Button(
              onClick = onOpenBluetoothSettings,
              modifier = Modifier.weight(1f).testTag("setup_bt_settings_button"),
              shape = RoundedCornerShape(12.dp),
              colors = ButtonDefaults.buttonColors(containerColor = CyanPulse, contentColor = Color(0xFF002320)),
            ) {
              Icon(Icons.Filled.Bluetooth, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.size(6.dp))
              Text("Cài đặt BT")
            }
            OutlinedButton(
              onClick = onOpenSoundSettings,
              modifier = Modifier.weight(1f).testTag("setup_sound_settings_button"),
              shape = RoundedCornerShape(12.dp),
            ) {
              Icon(Icons.Filled.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.size(6.dp))
              Text("Âm thanh")
            }
          }
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            listOf(
              Triple("Huawei Health", BluetoothHfpManager.HUAWEI_HEALTH_PACKAGE, "health"),
              Triple("Zalo", CallPlatform.ZALO.packageName, "zalo"),
              Triple("Messenger", CallPlatform.MESSENGER.packageName, "messenger"),
            ).forEach { (label, pkg, tag) ->
              OutlinedButton(
                onClick = { onOpenApp(pkg, label) },
                modifier = Modifier.weight(1f).testTag("setup_open_$tag"),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
              ) {
                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(14.dp))
                Spacer(Modifier.size(4.dp))
                Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
              }
            }
          }
        }
      }

      // Sideload Transparency Note
      item {
        TitaniumPanel(
          borderColor = CyanPulse.copy(alpha = 0.35f),
          containerColor = Color(0xFF0D1824),
        ) {
          Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
            Icon(Icons.Filled.Policy, contentDescription = null, tint = CyanPulse, modifier = Modifier.size(22.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Text(
                text = "Bản APK Sideload (Không phụ thuộc Google Play)",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text = "Ứng dụng sử dụng LocationManager gốc của Android (không phụ thuộc Google Play Services), NotificationListenerService lọc riêng Zalo/Messenger kèm trả lời RemoteInput, và dịch vụ nền connectedDevice hợp lệ không yêu cầu root.",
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
