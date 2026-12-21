package com.example.hardware

import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.os.Bundle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.ConcurrentHashMap

data class LiveMessageItem(
  val notificationKey: String,
  val platform: CallPlatform,
  val senderName: String,
  val messageText: String,
  val actionTitles: List<String>,
  val canRemoteReply: Boolean,
  val replyActionLabel: String?,
  val timestampMs: Long = System.currentTimeMillis(),
)

private data class ReplyActionHandle(
  val pendingIntent: PendingIntent,
  val remoteInputs: Array<RemoteInput>,
)

/**
 * In-memory hub holding live Zalo & Messenger notification messages and real
 * RemoteInput reply handles so users can send genuine direct replies from Beoi Watch Connect.
 */
object MessageNotificationHub {

  private val replyHandles = ConcurrentHashMap<String, ReplyActionHandle>()
  private val _liveMessages = MutableStateFlow<List<LiveMessageItem>>(emptyList())
  val liveMessages: StateFlow<List<LiveMessageItem>> = _liveMessages.asStateFlow()

  private var onMessageCapturedSink: ((LiveMessageItem) -> Unit)? = null

  fun setCaptureSink(sink: (LiveMessageItem) -> Unit) {
    onMessageCapturedSink = sink
  }

  fun onMessagePosted(
    key: String,
    parsed: ParsedMessageNotification,
    replyIntent: PendingIntent?,
    remoteInputs: Array<RemoteInput>?,
    replyLabel: String?,
  ) {
    val canReply = replyIntent != null && !remoteInputs.isNullOrEmpty()
    if (canReply) {
      replyHandles[key] = ReplyActionHandle(replyIntent!!, remoteInputs!!)
    } else {
      replyHandles.remove(key)
    }

    val item = LiveMessageItem(
      notificationKey = key,
      platform = parsed.platform,
      senderName = parsed.senderName,
      messageText = parsed.messageText,
      actionTitles = parsed.actionTitles,
      canRemoteReply = canReply,
      replyActionLabel = replyLabel,
    )

    _liveMessages.update { existing ->
      (listOf(item) + existing.filterNot { it.notificationKey == key && it.messageText == item.messageText }).take(40)
    }
    onMessageCapturedSink?.invoke(item)
  }

  fun onNotificationRemoved(key: String) {
    replyHandles.remove(key)
  }

  fun sendRemoteReply(context: Context, notificationKey: String, replyText: String): Pair<Boolean, String> {
    val trimmed = replyText.trim()
    if (trimmed.isEmpty()) return false to "Nội dung trả lời không được để trống."
    val handle = replyHandles[notificationKey]
      ?: return false to "Thông báo gốc đã đóng hoặc không hỗ trợ RemoteInput."

    return try {
      val fillInIntent = Intent()
      val bundle = Bundle()
      handle.remoteInputs.forEach { input ->
        bundle.putCharSequence(input.resultKey, trimmed)
      }
      RemoteInput.addResultsToIntent(handle.remoteInputs, fillInIntent, bundle)
      handle.pendingIntent.send(context, 0, fillInIntent)
      true to "Đã gửi trả lời trực tiếp thành công qua RemoteInput."
    } catch (e: PendingIntent.CanceledException) {
      replyHandles.remove(notificationKey)
      false to "Thông báo đã hết hạn nên không gửi được."
    } catch (e: Exception) {
      false to "Lỗi gửi trả lời RemoteInput: ${e.message}"
    }
  }
}
