package com.example.hardware

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Sideload NotificationListenerService strictly filtered to:
 * - Zalo (com.zing.zalo)
 * - Facebook Messenger (com.facebook.orca)
 *
 * Extracts:
 * - Incoming call notifications (caller name, avatar bitmap, real Answer/Decline PendingIntents)
 * - Messages (sender, text body, action buttons, and real RemoteInput handles for quick reply)
 */
class VoipCallNotificationListenerService : NotificationListenerService() {

  private var activeCallKey: String? = null

  override fun onListenerConnected() {
    super.onListenerConnected()
    _isConnected.value = true
    runCatching {
      activeNotifications?.forEach { processNotification(it) }
    }
  }

  override fun onListenerDisconnected() {
    super.onListenerDisconnected()
    _isConnected.value = false
    // Ask Android to rebind gracefully on aggressive OEM ROMs (e.g., TECNO HiOS)
    if (isEnabled(applicationContext)) {
      requestRebindSafely(applicationContext)
    }
  }

  override fun onNotificationPosted(sbn: StatusBarNotification?) {
    sbn ?: return
    processNotification(sbn)
  }

  override fun onNotificationRemoved(sbn: StatusBarNotification?) {
    sbn ?: return
    if (sbn.packageName !in CallNotificationParser.SUPPORTED_PACKAGES) return
    MessageNotificationHub.onNotificationRemoved(sbn.key)
    if (activeCallKey == sbn.key) {
      activeCallKey = null
      WatchCallBridgeController.onDetectedNotificationRemoved(applicationContext, sbn.packageName)
    }
  }

  private fun processNotification(sbn: StatusBarNotification) {
    if (sbn.packageName !in CallNotificationParser.SUPPORTED_PACKAGES) return
    val notification = sbn.notification ?: return
    val extras = notification.extras ?: return

    val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
    val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
    val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
    val conversationTitle = extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString()
    val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()
    val isGroupSummary = (notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0

    val actions = notification.actions?.toList().orEmpty()
    val actionTitles = actions.map { it.title?.toString().orEmpty() }

    // 1) Try parsing as incoming / active VoIP call first
    val parsedCall = CallNotificationParser.parse(
      packageName = sbn.packageName,
      isCategoryCall = notification.category == Notification.CATEGORY_CALL,
      isOngoing = (notification.flags and Notification.FLAG_ONGOING_EVENT) != 0,
      hasFullScreenIntent = notification.fullScreenIntent != null,
      title = title,
      text = text,
      bigText = bigText,
      conversationTitle = conversationTitle,
      subText = subText,
      actionTitles = actionTitles,
    )

    if (parsedCall != null) {
      activeCallKey = sbn.key
      val answerAction = parsedCall.answerActionIndex?.let { actions.getOrNull(it) }
      val declineAction = parsedCall.declineActionIndex?.let { actions.getOrNull(it) }
      val avatar = extractAvatarBitmap(notification)
      WatchCallBridgeController.onVoipCallDetected(
        context = applicationContext,
        parsed = parsedCall,
        avatarBitmap = avatar,
        answerIntent = answerAction?.actionIntent,
        declineIntent = declineAction?.actionIntent,
      )
      return
    }

    // 2) Otherwise parse as Zalo / Messenger chat message with optional RemoteInput reply
    val (msgSender, msgBody) = extractLatestMessagingStyle(extras)
    val remoteInputIndex = actions.indexOfFirst { !it.remoteInputs.isNullOrEmpty() }.takeIf { it >= 0 }

    val parsedMsg = CallNotificationParser.parseMessage(
      packageName = sbn.packageName,
      isGroupSummary = isGroupSummary,
      title = title,
      text = text,
      bigText = bigText,
      conversationTitle = conversationTitle,
      messagingSender = msgSender,
      messagingBody = msgBody,
      actionTitles = actionTitles,
      remoteInputActionIndex = remoteInputIndex,
    ) ?: return

    val replyAction = remoteInputIndex?.let { actions.getOrNull(it) }
    MessageNotificationHub.onMessagePosted(
      key = sbn.key,
      parsed = parsedMsg,
      replyIntent = replyAction?.actionIntent,
      remoteInputs = replyAction?.remoteInputs,
      replyLabel = replyAction?.title?.toString(),
    )
  }

  private fun extractLatestMessagingStyle(extras: Bundle): Pair<String?, String?> {
    return runCatching {
      @Suppress("DEPRECATION")
      val parcelables = extras.getParcelableArray(Notification.EXTRA_MESSAGES) ?: return null to null
      val lastBundle = parcelables.lastOrNull() as? Bundle ?: return null to null
      val text = lastBundle.getCharSequence("text")?.toString()
      val sender = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        lastBundle.getParcelable("sender_person", android.app.Person::class.java)?.name?.toString()
          ?: lastBundle.getCharSequence("sender")?.toString()
      } else {
        lastBundle.getCharSequence("sender")?.toString()
      }
      sender to text
    }.getOrDefault(null to null)
  }

  private fun extractAvatarBitmap(notification: Notification): Bitmap? {
    return runCatching {
      val icon = notification.getLargeIcon()
      val drawable = icon?.loadDrawable(this) ?: return null
      drawableToBitmap(drawable, maxSize = 256)
    }.getOrNull() ?: runCatching {
      @Suppress("DEPRECATION")
      val legacy = notification.extras?.getParcelable<Bitmap>(Notification.EXTRA_LARGE_ICON)
      legacy
    }.getOrNull()
  }

  private fun drawableToBitmap(drawable: Drawable, maxSize: Int): Bitmap {
    if (drawable is BitmapDrawable && drawable.bitmap != null) {
      val bmp = drawable.bitmap
      if (bmp.width <= maxSize && bmp.height <= maxSize) return bmp
      val scale = maxSize.toFloat() / maxOf(bmp.width, bmp.height).toFloat()
      return Bitmap.createScaledBitmap(
        bmp,
        (bmp.width * scale).toInt().coerceAtLeast(1),
        (bmp.height * scale).toInt().coerceAtLeast(1),
        true,
      )
    }
    val w = drawable.intrinsicWidth.takeIf { it > 0 }?.coerceAtMost(maxSize) ?: 128
    val h = drawable.intrinsicHeight.takeIf { it > 0 }?.coerceAtMost(maxSize) ?: 128
    val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    drawable.setBounds(0, 0, canvas.width, canvas.height)
    drawable.draw(canvas)
    return bitmap
  }

  companion object {
    private val _isConnected = MutableStateFlow(false)
    val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

    fun isEnabled(context: Context): Boolean {
      return NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
    }

    fun requestRebindSafely(context: Context) {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isEnabled(context)) {
        runCatching {
          requestRebind(ComponentName(context, VoipCallNotificationListenerService::class.java))
        }
      }
    }

    fun openSettings(context: Context): Boolean {
      return runCatching {
        val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        true
      }.getOrDefault(false)
    }
  }
}
