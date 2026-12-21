package com.example.ui.screens

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.hardware.AudioTelemetrySnapshot
import com.example.hardware.CallPhase
import com.example.hardware.CallPlatform
import com.example.hardware.CallbackOrigin
import com.example.hardware.WatchCallSession
import com.example.ui.components.PlatformBadgeIcon
import com.example.ui.components.StatusPill
import com.example.ui.components.TitaniumPanel
import com.example.ui.components.formatDuration
import com.example.ui.theme.CyanPulse
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusAmberBg
import com.example.ui.theme.StatusCrimson
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.StatusEmeraldBg
import com.example.ui.theme.TitaniumBorder

@Composable
fun WatchCallScreen(
  session: WatchCallSession,
  detectedAvatarBitmap: android.graphics.Bitmap?,
  isNotifListenerEnabled: Boolean,
  isNotifListenerConnected: Boolean,
  audioState: AudioTelemetrySnapshot,
  liveMessages: List<com.example.hardware.LiveMessageItem>,
  capturedMessages: List<com.example.data.db.CapturedMessageEntity>,
  onSendReply: (String, String) -> Unit,
  onClearMessages: () -> Unit,
  onOpenNotificationListenerSettings: () -> Unit,
  onUpdateCaller: (String, CallPlatform, String?) -> Unit,
  onSetFallbackMode: (Boolean) -> Unit,
  onTriggerRealTelecomCall: (CallPlatform, String) -> Unit,
  onStartPreview: (CallPlatform, String, Boolean) -> Unit,
  onAnswer: () -> Unit,
  onReject: () -> Unit,
  onEnd: () -> Unit,
  onToggleMute: () -> Unit,
  onReset: () -> Unit,
  onSelectAudioEndpoint: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  var callerInput by remember(session.callerName) { mutableStateOf(session.callerName) }
  var selectedTab by remember { mutableStateOf(0) } // 0 = Calls, 1 = Messages & Quick Reply

  val photoPicker = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia(),
    onResult = { uri: Uri? ->
      if (uri != null) {
        onUpdateCaller(callerInput, session.platform, uri.toString())
      }
    },
  )

  val avatarBitmap = remember(session.avatarUriString, detectedAvatarBitmap) {
    detectedAvatarBitmap?.asImageBitmap()
      ?: session.avatarUriString?.let { uriStr ->
        runCatching {
          context.contentResolver.openInputStream(Uri.parse(uriStr))?.use { stream ->
            BitmapFactory.decodeStream(stream)?.asImageBitmap()
          }
        }.getOrNull()
      }
  }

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
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      item {
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(
            text = "Cuộc gọi & Tin nhắn Zalo/Messenger",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
          )
          Text(
            text = "Bắt tên người gọi đến, đọc nội dung tin nhắn & trả lời nhanh qua RemoteInput.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      // Segmented switch: Calls | Messages & Quick Reply
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          FilterChip(
            selected = selectedTab == 0,
            onClick = { selectedTab = 0 },
            label = { Text("Cuộc gọi GT2") },
            modifier = Modifier.weight(1f).testTag("call_subtab_calls"),
          )
          FilterChip(
            selected = selectedTab == 1,
            onClick = { selectedTab = 1 },
            label = { Text("Tin nhắn (${liveMessages.size})") },
            modifier = Modifier.weight(1f).testTag("call_subtab_messages"),
          )
        }
      }

      if (selectedTab == 1) {
        item {
          LiveMessagesSection(
            liveMessages = liveMessages,
            capturedHistory = capturedMessages,
            onSendReply = onSendReply,
            onClearHistory = onClearMessages,
          )
        }
      } else {

      // Live Notification Listener status strip
      item {
        TitaniumPanel(
          modifier = Modifier.fillMaxWidth(),
          borderColor = if (isNotifListenerEnabled) CyanPulse.copy(alpha = 0.45f) else StatusAmber.copy(alpha = 0.55f),
          containerColor = if (isNotifListenerEnabled) Color(0xFF0A1722) else StatusAmberBg.copy(alpha = 0.4f),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
              Text(
                text = if (isNotifListenerEnabled) {
                  if (isNotifListenerConnected) "Đang lắng nghe Zalo & Messenger" else "Đã cấp quyền · Chờ dịch vụ"
                } else {
                  "Chưa bật đọc tên người gọi"
                },
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text = if (isNotifListenerEnabled) {
                  "Khi có cuộc gọi Zalo/Messenger đến, tên và ảnh người gọi sẽ tự hiện trên mặt đồng hồ."
                } else {
                  "Bật quyền Truy cập thông báo để hiển thị tên người gọi Zalo/Messenger."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            if (!isNotifListenerEnabled) {
              Button(
                onClick = onOpenNotificationListenerSettings,
                modifier = Modifier.testTag("call_enable_notif_listener_button"),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = StatusAmber, contentColor = Color(0xFF231600)),
              ) {
                Text("Bật")
              }
            } else {
              StatusPill("LIVE", StatusEmerald, StatusEmeraldBg)
            }
          }
        }
      }

      // Interactive round Huawei Watch GT2 46mm AMOLED dial
      item {
        WatchGt2CallDial(
          session = session,
          avatarBitmap = avatarBitmap,
          onAnswer = onAnswer,
          onReject = onReject,
          onEnd = onEnd,
          onToggleMute = onToggleMute,
          onPickAvatar = {
            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
          },
        )
      }

      // Callback provenance card (proves real watch vs notification vs preview)
      item {
        TitaniumPanel(
          modifier = Modifier.fillMaxWidth(),
          borderColor = if (session.isRealTelecomCall || session.isDetectedFromNotification) {
            StatusEmerald.copy(alpha = 0.55f)
          } else {
            TitaniumBorder
          },
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            StatusPill(
              text = when {
                session.isDetectedFromNotification -> "TỪ ${session.platform.displayName.uppercase()}"
                session.isRealTelecomCall -> "TELECOM API THẬT"
                else -> "BẢN XEM TRƯỚC UI"
              },
              foreground = if (session.isRealTelecomCall || session.isDetectedFromNotification) StatusEmerald else CyanPulse,
              background = if (session.isRealTelecomCall || session.isDetectedFromNotification) StatusEmeraldBg else Color(0xFF0A2730),
            )
            Text(
              text = if (session.isDetectedFromNotification) {
                "Nhận thật: ${if (session.canAnswerViaNotification) "Có" else "Không"}"
              } else {
                "Nguồn: ${session.callbackOrigin.label}"
              },
              style = MaterialTheme.typography.labelSmall,
              color = if (session.callbackOrigin == CallbackOrigin.WATCH_OR_TELECOM) StatusEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Text(
            text = session.statusMessage,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )
          if (session.activeRouteLabel.isNotBlank()) {
            Text(
              text = "Đầu ra hiện tại: ${session.activeRouteLabel}",
              style = MaterialTheme.typography.labelMedium,
              color = CyanPulse,
            )
          }
        }
      }

      // Real Telecom VoIP Test Launcher & Controls
      item {
        TitaniumPanel(modifier = Modifier.fillMaxWidth()) {
          Text(
            text = "Cấu hình kiểm thử cuộc gọi",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )

          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(CallPlatform.ZALO, CallPlatform.MESSENGER, CallPlatform.TELECOM_TEST).forEach { platform ->
              FilterChip(
                selected = session.platform == platform,
                onClick = { onUpdateCaller(callerInput, platform, session.avatarUriString) },
                label = { Text(platform.displayName, maxLines = 1) },
                modifier = Modifier.testTag("platform_chip_${platform.name.lowercase()}"),
              )
            }
          }

          OutlinedTextField(
            value = callerInput,
            onValueChange = {
              callerInput = it
              onUpdateCaller(it, session.platform, session.avatarUriString)
            },
            label = { Text("Tên người gọi hiển thị") },
            singleLine = true,
            modifier = Modifier
              .fillMaxWidth()
              .testTag("caller_name_input"),
            shape = RoundedCornerShape(14.dp),
          )

          // Fallback honesty toggle
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
              Text(
                text = "Chế độ dự phòng (Không nút Nhận giả)",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text = "Khi giao thức không hỗ trợ nhận trên GT2, ẩn nút Nhận và hướng dẫn nhấc máy trên điện thoại.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Switch(
              checked = session.fallbackMode,
              onCheckedChange = onSetFallbackMode,
              modifier = Modifier.testTag("fallback_mode_switch"),
            )
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Button(
              onClick = { onTriggerRealTelecomCall(session.platform, callerInput) },
              modifier = Modifier
                .weight(1f)
                .testTag("trigger_telecom_call_button"),
              shape = RoundedCornerShape(12.dp),
              colors = ButtonDefaults.buttonColors(containerColor = StatusEmerald, contentColor = Color(0xFF002418)),
            ) {
              Icon(Icons.Filled.Call, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.size(6.dp))
              Text("Gọi Telecom thật")
            }
            OutlinedButton(
              onClick = {
                if (session.phase == CallPhase.IDLE || session.phase == CallPhase.ENDED) {
                  onStartPreview(session.platform, callerInput, session.fallbackMode)
                } else {
                  onReset()
                }
              },
              modifier = Modifier.testTag("preview_watch_ui_button"),
              shape = RoundedCornerShape(12.dp),
            ) {
              Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.size(4.dp))
              Text(if (session.phase == CallPhase.IDLE || session.phase == CallPhase.ENDED) "Xem trước" else "Đặt lại")
            }
          }
        }
      }

      // Live Communication Audio Endpoints
      if (audioState.availableEndpoints.isNotEmpty()) {
        item {
          TitaniumPanel(modifier = Modifier.fillMaxWidth()) {
            Text(
              text = "Chọn thiết bị âm thanh thoại (API hệ thống)",
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              audioState.availableEndpoints.forEach { ep ->
                Surface(
                  modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectAudioEndpoint(ep.id) }
                    .testTag("audio_endpoint_${ep.id}"),
                  shape = RoundedCornerShape(12.dp),
                  color = if (ep.isSelected) CyanPulse.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                  border = BorderStroke(1.dp, if (ep.isSelected) CyanPulse else TitaniumBorder),
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Column(modifier = Modifier.weight(1f)) {
                      Text(ep.name, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                      Text(ep.typeLabel, style = MaterialTheme.typography.labelSmall, color = CyanPulse)
                    }
                    if (ep.isSelected) {
                      StatusPill("ĐANG CHỌN", CyanPulse, Color(0xFF072D30))
                    }
                  }
                }
              }
            }
          }
        }
      }

      item {
        TitaniumPanel(
          modifier = Modifier.fillMaxWidth(),
          borderColor = StatusAmber.copy(alpha = 0.4f),
          containerColor = StatusAmberBg.copy(alpha = 0.45f),
        ) {
          Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
            Icon(Icons.Filled.Warning, contentDescription = null, tint = StatusAmber, modifier = Modifier.size(20.dp))
            Text(
              text = "Lưu ý phần cứng GT2: Mặt tròn trên chỉ mô phỏng bố cục hiển thị. Firmware LiteOS gốc không cho phép ứng dụng Android bên thứ 3 vẽ giao diện cuộc gọi tùy chỉnh (avatar/nút tắt micro) đè lên màn hình GT2.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurface,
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
private fun WatchGt2CallDial(
  session: WatchCallSession,
  avatarBitmap: androidx.compose.ui.graphics.ImageBitmap?,
  onAnswer: () -> Unit,
  onReject: () -> Unit,
  onEnd: () -> Unit,
  onToggleMute: () -> Unit,
  onPickAvatar: () -> Unit,
) {
  val infinite = rememberInfiniteTransition(label = "watch_ring")
  val pulse by infinite.animateFloat(
    initialValue = 0.88f,
    targetValue = 1.04f,
    animationSpec = infiniteRepeatable(tween(950, easing = FastOutSlowInEasing), RepeatMode.Reverse),
    label = "pulse",
  )

  val isIncoming = session.phase == CallPhase.INCOMING
  val isActive = session.phase == CallPhase.ACTIVE

  Box(
    modifier = Modifier
      .size(310.dp)
      .clip(CircleShape),
    contentAlignment = Alignment.Center,
  ) {
    // Brushed titanium bezel & subtle ticks inspired by Huawei Watch GT2 46mm
    Canvas(modifier = Modifier.fillMaxSize()) {
      val radius = size.minDimension / 2f
      drawCircle(
        brush = Brush.sweepGradient(
          colors = listOf(Color(0xFF435063), Color(0xFF1F2733), Color(0xFF53637A), Color(0xFF1A222E), Color(0xFF435063))
        ),
        radius = radius - 2f,
      )
      drawCircle(color = Color(0xFF05080D), radius = radius - 16.dp.toPx())
      if (isIncoming) {
        drawCircle(
          color = CyanPulse.copy(alpha = 0.45f),
          radius = (radius - 22.dp.toPx()) * pulse,
          style = Stroke(width = 3.dp.toPx()),
        )
      }
      // Minute ticks around outer bezel
      for (i in 0 until 12) {
        val angleRad = Math.toRadians((i * 30).toDouble())
        val inner = radius - 13.dp.toPx()
        val outer = radius - 6.dp.toPx()
        val start = Offset(
          center.x + (kotlin.math.cos(angleRad) * inner).toFloat(),
          center.y + (kotlin.math.sin(angleRad) * inner).toFloat(),
        )
        val end = Offset(
          center.x + (kotlin.math.cos(angleRad) * outer).toFloat(),
          center.y + (kotlin.math.sin(angleRad) * outer).toFloat(),
        )
        drawLine(color = Color(0xFF8FA3BF).copy(alpha = 0.65f), start = start, end = end, strokeWidth = 2.dp.toPx())
      }
    }

    // Inner AMOLED circular display
    Box(
      modifier = Modifier
        .size(274.dp)
        .clip(CircleShape)
        .background(Color(0xFF05080D)),
      contentAlignment = Alignment.Center,
    ) {
      Image(
        painter = painterResource(id = R.drawable.img_hfp_acoustic_bg),
        contentDescription = stringResource(R.string.watch_dial_cd),
        contentScale = ContentScale.Crop,
        alpha = if (isIncoming || isActive) 0.55f else 0.30f,
        modifier = Modifier.fillMaxSize(),
      )
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(Color(0xFF05080D).copy(alpha = 0.55f)),
      )

      Column(
        modifier = Modifier
          .fillMaxSize()
          .padding(horizontal = 24.dp, vertical = 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
      ) {
        // Platform pill
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          PlatformBadgeIcon(platform = session.platform, sizeDp = 24)
          Text(
            text = session.platform.displayName.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.9f),
          )
        }

        // Caller avatar & name
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Box(
            modifier = Modifier
              .size(62.dp)
              .clip(CircleShape)
              .background(Color(0xFF1A2636))
              .clickable { onPickAvatar() }
              .testTag("watch_avatar_picker"),
            contentAlignment = Alignment.Center,
          ) {
            if (avatarBitmap != null) {
              Image(
                bitmap = avatarBitmap,
                contentDescription = stringResource(R.string.cd_pick_avatar),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
              )
            } else {
              Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                  text = session.callerName.firstOrNull()?.uppercase() ?: "B",
                  style = MaterialTheme.typography.titleLarge,
                  color = CyanPulse,
                )
                Icon(
                  imageVector = Icons.Filled.AddPhotoAlternate,
                  contentDescription = stringResource(R.string.cd_pick_avatar),
                  tint = Color.White.copy(alpha = 0.65f),
                  modifier = Modifier.size(13.dp),
                )
              }
            }
          }
          Text(
            text = session.callerName,
            style = MaterialTheme.typography.titleLarge,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
          )
          Text(
            text = when (session.phase) {
              CallPhase.IDLE -> "Sẵn sàng kiểm thử"
              CallPhase.INCOMING -> if (session.fallbackMode) "Mở điện thoại để nhận" else "Cuộc gọi đến..."
              CallPhase.CONNECTING_HFP -> "Đang nối HFP..."
              CallPhase.ACTIVE -> formatDuration(session.durationSeconds)
              CallPhase.ENDED -> "Đã kết thúc"
            },
            style = if (isActive) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodySmall,
            color = when {
              isActive -> StatusEmerald
              isIncoming && session.fallbackMode -> StatusAmber
              isIncoming -> CyanPulse
              else -> Color(0xFFB3C3D9)
            },
          )
        }

        // Action Buttons (all >= 48.dp touch targets!)
        when {
          isIncoming && session.fallbackMode -> {
            Row(
              horizontalArrangement = Arrangement.spacedBy(12.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              // No fake Answer button in Fallback mode!
              IconButton(
                onClick = onReject,
                modifier = Modifier
                  .size(54.dp)
                  .clip(CircleShape)
                  .background(StatusCrimson)
                  .testTag("watch_reject_button"),
              ) {
                Icon(Icons.Filled.CallEnd, contentDescription = stringResource(R.string.cd_reject_call), tint = Color.White)
              }
              Surface(
                shape = RoundedCornerShape(50),
                color = StatusAmberBg,
                border = BorderStroke(1.dp, StatusAmber.copy(alpha = 0.6f)),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  Icon(Icons.Filled.PhoneAndroid, contentDescription = null, tint = StatusAmber, modifier = Modifier.size(14.dp))
                  Text("Nhận trên ĐT", style = MaterialTheme.typography.labelSmall, color = StatusAmber)
                }
              }
            }
          }
          isIncoming -> {
            Row(horizontalArrangement = Arrangement.spacedBy(32.dp), verticalAlignment = Alignment.CenterVertically) {
              IconButton(
                onClick = onReject,
                modifier = Modifier
                  .size(56.dp)
                  .clip(CircleShape)
                  .background(StatusCrimson)
                  .testTag("watch_reject_button"),
              ) {
                Icon(Icons.Filled.CallEnd, contentDescription = stringResource(R.string.cd_reject_call), tint = Color.White)
              }
              IconButton(
                onClick = onAnswer,
                modifier = Modifier
                  .size(56.dp)
                  .clip(CircleShape)
                  .background(StatusEmerald)
                  .testTag("watch_answer_button"),
              ) {
                Icon(Icons.Filled.Call, contentDescription = stringResource(R.string.cd_answer_call), tint = Color.White)
              }
            }
          }
          isActive -> {
            Row(horizontalArrangement = Arrangement.spacedBy(26.dp), verticalAlignment = Alignment.CenterVertically) {
              IconButton(
                onClick = onToggleMute,
                modifier = Modifier
                  .size(52.dp)
                  .clip(CircleShape)
                  .background(if (session.isMuted) StatusAmber else Color(0xFF223044))
                  .testTag("watch_mute_button"),
              ) {
                Icon(
                  imageVector = if (session.isMuted) Icons.Filled.MicOff else Icons.Filled.Mic,
                  contentDescription = stringResource(R.string.cd_mute_mic),
                  tint = Color.White,
                )
              }
              IconButton(
                onClick = onEnd,
                modifier = Modifier
                  .size(56.dp)
                  .clip(CircleShape)
                  .background(StatusCrimson)
                  .testTag("watch_end_button"),
              ) {
                Icon(Icons.Filled.CallEnd, contentDescription = stringResource(R.string.cd_end_call), tint = Color.White)
              }
            }
          }
          else -> {
            Text(
              text = "HFP READY · 46MM",
              style = MaterialTheme.typography.labelSmall,
              color = CyanPulse.copy(alpha = 0.8f),
              modifier = Modifier.padding(bottom = 12.dp),
            )
          }
        }
      }
    }
  }
}
