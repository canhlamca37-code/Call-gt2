package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PhoneInTalk
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.SupportLevel
import com.example.hardware.CallPlatform
import com.example.hardware.DiagnosticStatus
import com.example.ui.theme.CyanPulse
import com.example.ui.theme.MessengerBlue
import com.example.ui.theme.MessengerViolet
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
import com.example.ui.theme.ZaloBlue

@Composable
fun TitaniumPanel(
  modifier: Modifier = Modifier,
  borderColor: Color = TitaniumBorder,
  containerColor: Color = TitaniumCard,
  content: @Composable ColumnScope.() -> Unit,
) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(20.dp),
    color = containerColor,
    border = BorderStroke(1.dp, borderColor),
    tonalElevation = 2.dp,
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
      content = content,
    )
  }
}

@Composable
fun StatusPill(
  text: String,
  foreground: Color,
  background: Color,
  modifier: Modifier = Modifier,
  icon: ImageVector? = null,
) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(50),
    color = background,
    border = BorderStroke(1.dp, foreground.copy(alpha = 0.35f)),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
      if (icon != null) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = foreground,
          modifier = Modifier.size(13.dp),
        )
      }
      Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = foreground,
        fontWeight = FontWeight.SemiBold,
      )
    }
  }
}

@Composable
fun DiagnosticBadge(status: DiagnosticStatus, modifier: Modifier = Modifier) {
  when (status) {
    DiagnosticStatus.RUNNING -> {
      Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = StatusInfoBg,
        border = BorderStroke(1.dp, StatusInfo.copy(alpha = 0.4f)),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          CircularProgressIndicator(
            modifier = Modifier.size(11.dp),
            strokeWidth = 1.8.dp,
            color = StatusInfo,
          )
          Text(
            text = "ĐANG CHẠY",
            style = MaterialTheme.typography.labelSmall,
            color = StatusInfo,
          )
        }
      }
    }
    DiagnosticStatus.PASS -> StatusPill("ĐẠT", StatusEmerald, StatusEmeraldBg, modifier, Icons.Filled.CheckCircle)
    DiagnosticStatus.PARTIAL -> StatusPill("MỘT PHẦN", StatusAmber, StatusAmberBg, modifier, Icons.Filled.Warning)
    DiagnosticStatus.LIMITATION -> StatusPill("GIỚI HẠN", StatusAmber, StatusAmberBg, modifier, Icons.Filled.Info)
    DiagnosticStatus.FAIL -> StatusPill("CHƯA ĐẠT", StatusCrimson, StatusCrimsonBg, modifier, Icons.Filled.Error)
    DiagnosticStatus.IDLE -> StatusPill("CHƯA TEST", MaterialTheme.colorScheme.onSurfaceVariant, MaterialTheme.colorScheme.surfaceContainerHigh, modifier)
  }
}

@Composable
fun SupportLevelPill(level: SupportLevel, modifier: Modifier = Modifier) {
  when (level) {
    SupportLevel.SUPPORTED -> StatusPill(level.label, StatusEmerald, StatusEmeraldBg, modifier)
    SupportLevel.LIMITED -> StatusPill(level.label, StatusAmber, StatusAmberBg, modifier)
    SupportLevel.UNSUPPORTED -> StatusPill(level.label, StatusCrimson, StatusCrimsonBg, modifier)
  }
}

@Composable
fun PlatformBadgeIcon(
  platform: CallPlatform,
  sizeDp: Int = 34,
  modifier: Modifier = Modifier,
) {
  val bgBrush = when (platform) {
    CallPlatform.ZALO -> Brush.linearGradient(listOf(ZaloBlue, Color(0xFF0048C4)))
    CallPlatform.MESSENGER -> Brush.linearGradient(listOf(MessengerBlue, MessengerViolet))
    CallPlatform.TELECOM_TEST -> Brush.linearGradient(listOf(CyanPulse, Color(0xFF008F84)))
  }
  val icon = when (platform) {
    CallPlatform.ZALO -> Icons.Filled.ChatBubble
    CallPlatform.MESSENGER -> Icons.Rounded.Forum
    CallPlatform.TELECOM_TEST -> Icons.Filled.PhoneInTalk
  }
  Box(
    modifier = modifier
      .size(sizeDp.dp)
      .clip(CircleShape)
      .background(bgBrush),
    contentAlignment = Alignment.Center,
  ) {
    Icon(
      imageVector = icon,
      contentDescription = platform.displayName,
      tint = Color.White,
      modifier = Modifier.size((sizeDp * 0.54f).dp),
    )
  }
}

fun formatDuration(seconds: Long): String {
  val m = seconds / 60L
  val s = seconds % 60L
  return "%02d:%02d".format(m, s)
}
