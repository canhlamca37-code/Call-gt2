package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.db.CapturedMessageEntity
import com.example.hardware.CallPlatform
import com.example.hardware.LiveMessageItem
import com.example.ui.components.PlatformBadgeIcon
import com.example.ui.components.StatusPill
import com.example.ui.components.TitaniumPanel
import com.example.ui.theme.CyanPulse
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.StatusEmeraldBg
import com.example.ui.theme.StatusInfo
import com.example.ui.theme.StatusInfoBg
import com.example.ui.theme.TitaniumBorder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun LiveMessagesSection(
  liveMessages: List<LiveMessageItem>,
  capturedHistory: List<CapturedMessageEntity>,
  onSendReply: (String, String) -> Unit,
  onClearHistory: () -> Unit,
) {
  val fmt = remember { SimpleDateFormat("HH:mm dd/MM", Locale.getDefault()) }

  Column(
    modifier = Modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Text(
      text = "Tin nhắn đang hoạt động (${liveMessages.size})",
      style = MaterialTheme.typography.titleMedium,
      color = MaterialTheme.colorScheme.onBackground,
    )

    if (liveMessages.isEmpty()) {
      TitaniumPanel {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Icon(
            imageVector = Icons.Filled.ChatBubbleOutline,
            contentDescription = null,
            tint = CyanPulse,
            modifier = Modifier.size(24.dp),
          )
          Text(
            text = "Chưa có tin nhắn Zalo/Messenger mới. Khi có thông báo đến, app sẽ đọc tên người gửi, nội dung và nút RemoteInput nếu ứng dụng hỗ trợ.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    } else {
      liveMessages.forEach { msg ->
        LiveReplyMessageCard(
          msg = msg,
          timeLabel = fmt.format(Date(msg.timestampMs)),
          onSendReply = { text -> onSendReply(msg.notificationKey, text) },
        )
      }
    }

    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(top = 6.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = "Lịch sử tin nhắn đã lưu (${capturedHistory.size})",
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onBackground,
      )
      if (capturedHistory.isNotEmpty()) {
        IconButton(
          onClick = onClearHistory,
          modifier = Modifier.testTag("clear_messages_history_button"),
        ) {
          Icon(Icons.Filled.DeleteOutline, contentDescription = "Xóa lịch sử tin nhắn")
        }
      }
    }

    if (capturedHistory.isEmpty()) {
      TitaniumPanel {
        Text(
          text = "Chưa có bản ghi tin nhắn nào trong cơ sở dữ liệu cục bộ.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    } else {
      capturedHistory.take(25).forEach { entity ->
        val platform = if (entity.platform.contains("Messenger", ignoreCase = true)) {
          CallPlatform.MESSENGER
        } else {
          CallPlatform.ZALO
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
                PlatformBadgeIcon(platform = platform, sizeDp = 22)
                Text(
                  text = entity.senderName,
                  style = MaterialTheme.typography.titleSmall,
                  color = MaterialTheme.colorScheme.onSurface,
                )
              }
              Text(
                text = fmt.format(Date(entity.timestampMs)),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Text(
              text = entity.messageText,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurface,
            )
            if (entity.actionLabels.isNotBlank() || entity.supportsRemoteInput) {
              Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (entity.supportsRemoteInput) {
                  StatusPill("RemoteInput", StatusEmerald, StatusEmeraldBg)
                }
                if (entity.actionLabels.isNotBlank()) {
                  StatusPill(entity.actionLabels, StatusInfo, StatusInfoBg)
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun LiveReplyMessageCard(
  msg: LiveMessageItem,
  timeLabel: String,
  onSendReply: (String) -> Unit,
) {
  var replyText by remember(msg.notificationKey) { mutableStateOf("") }

  TitaniumPanel(borderColor = if (msg.canRemoteReply) CyanPulse.copy(alpha = 0.55f) else TitaniumBorder) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        PlatformBadgeIcon(platform = msg.platform, sizeDp = 28)
        Column {
          Text(
            text = msg.senderName,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = "${msg.platform.displayName} · $timeLabel",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
      StatusPill(
        text = if (msg.canRemoteReply) "TRẢ LỜI ĐƯỢC" else "CHỈ ĐỌC",
        foreground = if (msg.canRemoteReply) StatusEmerald else StatusInfo,
        background = if (msg.canRemoteReply) StatusEmeraldBg else StatusInfoBg,
      )
    }

    Text(
      text = msg.messageText,
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurface,
    )

    if (msg.actionTitles.isNotEmpty()) {
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        msg.actionTitles.take(3).forEach { act ->
          StatusPill(act, MaterialTheme.colorScheme.onSurfaceVariant, MaterialTheme.colorScheme.surfaceContainerHigh)
        }
      }
    }

    if (msg.canRemoteReply) {
      Spacer(Modifier.height(2.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedTextField(
          value = replyText,
          onValueChange = { replyText = it },
          placeholder = { Text(msg.replyActionLabel ?: "Nhập nội dung trả lời...") },
          singleLine = true,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier
            .weight(1f)
            .testTag("reply_input_${msg.notificationKey.hashCode()}"),
        )
        Button(
          onClick = {
            if (replyText.isNotBlank()) {
              onSendReply(replyText)
              replyText = ""
            }
          },
          enabled = replyText.isNotBlank(),
          modifier = Modifier
            .height(52.dp)
            .testTag("send_reply_${msg.notificationKey.hashCode()}"),
          shape = RoundedCornerShape(12.dp),
          colors = ButtonDefaults.buttonColors(containerColor = CyanPulse, contentColor = Color(0xFF002320)),
          contentPadding = PaddingValues(horizontal = 14.dp),
        ) {
          Icon(Icons.AutoMirrored.Filled.Send, contentDescription = stringResource(R.string.cd_send_reply), modifier = Modifier.size(18.dp))
        }
      }
    }
  }
}
