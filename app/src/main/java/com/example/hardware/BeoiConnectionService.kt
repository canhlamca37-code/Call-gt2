package com.example.hardware

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.telecom.CallAudioState
import android.telecom.Connection
import android.telecom.ConnectionRequest
import android.telecom.ConnectionService
import android.telecom.DisconnectCause
import android.telecom.PhoneAccount
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Shared state bridge connecting both:
 * 1) Android's public self-managed ConnectionService (genuine Telecom test call)
 * 2) VoipCallNotificationListenerService (real Zalo & Messenger incoming caller detection)
 */
object WatchCallBridgeController {

  private const val ACCOUNT_ID = "beoi_gt2_voip_test_account"
  private const val CHANNEL_ID = "beoi_voip_test_channel"
  private const val NOTIFICATION_ID = 4602

  private val _callSession = MutableStateFlow(WatchCallSession())
  val callSession: StateFlow<WatchCallSession> = _callSession.asStateFlow()

  private val _detectedAvatarBitmap = MutableStateFlow<Bitmap?>(null)
  val detectedAvatarBitmap: StateFlow<Bitmap?> = _detectedAvatarBitmap.asStateFlow()

  private var activeConnection: BeoiTestConnection? = null
  private var detectedAnswerIntent: PendingIntent? = null
  private var detectedDeclineIntent: PendingIntent? = null
  private var onLogEvent: ((code: String, title: String, status: String, detail: String) -> Unit)? = null

  fun setLogSink(sink: (code: String, title: String, status: String, detail: String) -> Unit) {
    onLogEvent = sink
  }

  fun phoneAccountHandle(context: Context): PhoneAccountHandle {
    return PhoneAccountHandle(
      ComponentName(context, BeoiConnectionService::class.java),
      ACCOUNT_ID,
    )
  }

  fun ensurePhoneAccountRegistered(context: Context): Pair<Boolean, String> {
    val telecom = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
      ?: return false to "Không truy cập được TelecomManager."
    val handle = phoneAccountHandle(context)
    return try {
      val account = PhoneAccount.builder(handle, context.getString(R.string.phone_account_label))
        .setCapabilities(PhoneAccount.CAPABILITY_SELF_MANAGED)
        .addSupportedUriScheme(PhoneAccount.SCHEME_TEL)
        .setShortDescription("Kiểm thử cuộc gọi VoIP Bluetooth HFP cho Huawei Watch GT2")
        .build()
      telecom.registerPhoneAccount(account)
      true to "Đã đăng ký PhoneAccount tự quản lý (CAPABILITY_SELF_MANAGED)."
    } catch (se: SecurityException) {
      false to "Thiếu quyền MANAGE_OWN_CALLS: ${se.message}"
    } catch (e: Exception) {
      false to "Không thể đăng ký PhoneAccount: ${e.message}"
    }
  }

  fun triggerRealIncomingTestCall(
    context: Context,
    platform: CallPlatform,
    callerName: String,
    avatarUri: String?,
  ): Pair<Boolean, String> {
    val (registered, regMsg) = ensurePhoneAccountRegistered(context)
    if (!registered) return false to regMsg

    val telecom = context.getSystemService(Context.TELECOM_SERVICE) as TelecomManager
    val handle = phoneAccountHandle(context)
    return try {
      val extras = Bundle().apply {
        putString(EXTRA_CALLER_NAME, callerName.ifBlank { "Kiểm thử GT2" })
        putString(EXTRA_PLATFORM_NAME, platform.name)
        putParcelable(
          TelecomManager.EXTRA_INCOMING_CALL_ADDRESS,
          Uri.fromParts(PhoneAccount.SCHEME_TEL, "0900004602", null),
        )
      }
      detectedAnswerIntent = null
      detectedDeclineIntent = null
      _detectedAvatarBitmap.value = null
      _callSession.update {
        it.copy(
          phase = CallPhase.INCOMING,
          platform = platform,
          callerName = callerName.ifBlank { "Kiểm thử GT2" },
          avatarUriString = avatarUri,
          isMuted = false,
          fallbackMode = false,
          durationSeconds = 0L,
          isRealTelecomCall = true,
          isDetectedFromNotification = false,
          detectedCallTypeLabel = "Cuộc gọi kiểm thử Telecom",
          canAnswerViaNotification = false,
          canDeclineViaNotification = false,
          callbackOrigin = CallbackOrigin.NONE,
          statusMessage = "Đang đổ chuông qua Telecom API — kiểm tra đồng hồ GT2!",
        )
      }
      telecom.addNewIncomingCall(handle, extras)
      postCallNotification(context, callerName, platform, incoming = true)
      onLogEvent?.invoke(
        "F",
        "Kích hoạt cuộc gọi Telecom",
        "INFO",
        "Gọi addNewIncomingCall() (${platform.displayName}) tới PhoneAccount tự quản lý.",
      )
      true to "Đã gửi cuộc gọi kiểm thử thực tế tới Telecom API. Hãy thử nhận/từ chối trên GT2."
    } catch (e: Exception) {
      _callSession.update {
        it.copy(
          phase = CallPhase.IDLE,
          isRealTelecomCall = false,
          fallbackMode = true,
          statusMessage = "Telecom API từ chối cuộc gọi kiểm thử: ${e.message}",
        )
      }
      false to "Telecom API không cho phép cuộc gọi: ${e.message}"
    }
  }

  /**
   * Called by VoipCallNotificationListenerService when Zalo or Messenger posts a call notification.
   */
  internal fun onVoipCallDetected(
    context: Context,
    parsed: ParsedVoipNotification,
    avatarBitmap: Bitmap?,
    answerIntent: PendingIntent?,
    declineIntent: PendingIntent?,
  ) {
    val previousPhase = _callSession.value.phase
    val previousCaller = _callSession.value.callerName
    detectedAnswerIntent = answerIntent
    detectedDeclineIntent = declineIntent
    if (avatarBitmap != null) {
      _detectedAvatarBitmap.value = avatarBitmap
    }

    val hasRealAnswer = answerIntent != null
    val hasRealDecline = declineIntent != null
    val nextPhase = if (parsed.isOngoingActive) CallPhase.ACTIVE else CallPhase.INCOMING
    val fallbackNeeded = !parsed.isOngoingActive && !hasRealAnswer

    _callSession.update {
      it.copy(
        phase = nextPhase,
        platform = parsed.platform,
        callerName = parsed.callerName,
        isMuted = if (previousPhase != CallPhase.ACTIVE) false else it.isMuted,
        fallbackMode = fallbackNeeded,
        durationSeconds = if (nextPhase == CallPhase.ACTIVE && previousPhase == CallPhase.ACTIVE) it.durationSeconds else 0L,
        isRealTelecomCall = false,
        isDetectedFromNotification = true,
        detectedCallTypeLabel = parsed.callTypeLabel,
        canAnswerViaNotification = hasRealAnswer,
        canDeclineViaNotification = hasRealDecline,
        callbackOrigin = CallbackOrigin.WATCH_OR_TELECOM,
        statusMessage = when {
          parsed.isOngoingActive -> "${parsed.platform.displayName}: Đang trò chuyện với ${parsed.callerName}"
          hasRealAnswer -> "${parsed.platform.displayName} đến: ${parsed.callerName} (có nút Nhận/Từ chối thật)"
          else -> "${parsed.platform.displayName} đến: ${parsed.callerName} — ${parsed.platform.displayName} không gửi nút Nhận qua thông báo, hãy nhấc máy trên điện thoại."
        },
      )
    }

    if (previousPhase == CallPhase.IDLE || previousPhase == CallPhase.ENDED || previousCaller != parsed.callerName) {
      onLogEvent?.invoke(
        "CALL",
        "Phát hiện ${parsed.platform.displayName}",
        if (hasRealAnswer) "PASS" else "WARN",
        "${parsed.callTypeLabel} từ \"${parsed.callerName}\" · Nhận thật: ${if (hasRealAnswer) "Có" else "Không"} · Từ chối thật: ${if (hasRealDecline) "Có" else "Không"}.",
      )
    }
  }

  internal fun onDetectedNotificationRemoved(context: Context, packageName: String) {
    val platform = CallNotificationParser.platformForPackage(packageName) ?: return
    if (!_callSession.value.isDetectedFromNotification || _callSession.value.platform != platform) return
    val duration = _callSession.value.durationSeconds
    val caller = _callSession.value.callerName
    detectedAnswerIntent = null
    detectedDeclineIntent = null
    _callSession.update {
      it.copy(
        phase = CallPhase.ENDED,
        canAnswerViaNotification = false,
        canDeclineViaNotification = false,
        statusMessage = "Cuộc gọi ${platform.displayName} với $caller đã kết thúc.",
      )
    }
    clearNotification(context)
    onLogEvent?.invoke(
      "CALL",
      "Kết thúc ${platform.displayName}",
      "INFO",
      "Thông báo cuộc gọi của $caller đã đóng (thời lượng theo dõi: ${duration}s).",
    )
  }

  fun startPreviewCall(platform: CallPlatform, callerName: String, fallbackMode: Boolean, avatarUri: String?) {
    detectedAnswerIntent = null
    detectedDeclineIntent = null
    _detectedAvatarBitmap.value = null
    _callSession.update {
      it.copy(
        phase = CallPhase.INCOMING,
        platform = platform,
        callerName = callerName.ifBlank { "Minh Anh" },
        avatarUriString = avatarUri,
        isMuted = false,
        fallbackMode = fallbackMode,
        durationSeconds = 0L,
        isRealTelecomCall = false,
        isDetectedFromNotification = false,
        detectedCallTypeLabel = "Xem trước giao diện",
        canAnswerViaNotification = false,
        canDeclineViaNotification = false,
        callbackOrigin = CallbackOrigin.NONE,
        statusMessage = if (fallbackMode) {
          "Chế độ dự phòng: hãy nhận cuộc gọi trực tiếp trên điện thoại."
        } else {
          "Bản xem trước giao diện GT2 (không phải cuộc gọi Zalo/Messenger thật)"
        },
      )
    }
  }

  fun setFallbackMode(enabled: Boolean) {
    _callSession.update {
      it.copy(
        fallbackMode = enabled,
        statusMessage = if (enabled) {
          "Dự phòng kích hoạt: không hiển thị nút Nhận giả trên giao thức không hỗ trợ."
        } else {
          "Sẵn sàng lắng nghe Zalo / Messenger hoặc kiểm thử Telecom"
        },
      )
    }
  }

  fun updateCaller(callerName: String, platform: CallPlatform, avatarUri: String? = _callSession.value.avatarUriString) {
    _callSession.update {
      it.copy(callerName = callerName, platform = platform, avatarUriString = avatarUri)
    }
  }

  fun answerFromPhoneUi() {
    val conn = activeConnection
    if (conn != null) {
      conn.answerInternal(fromPhoneUi = true)
      return
    }
    val pendingAnswer = detectedAnswerIntent
    if (pendingAnswer != null) {
      val sent = runCatching { pendingAnswer.send(); true }.getOrDefault(false)
      if (sent) {
        _callSession.update {
          it.copy(
            phase = CallPhase.ACTIVE,
            fallbackMode = false,
            callbackOrigin = CallbackOrigin.PHONE_UI,
            statusMessage = "Đã gửi lệnh Nhận thật tới ${it.platform.displayName}.",
          )
        }
        return
      }
    }
    if (_callSession.value.phase == CallPhase.INCOMING && !_callSession.value.fallbackMode) {
      _callSession.update {
        it.copy(
          phase = CallPhase.ACTIVE,
          callbackOrigin = CallbackOrigin.PHONE_UI,
          statusMessage = "Đã nhận (bản xem trước UI trên điện thoại)",
        )
      }
    }
  }

  fun rejectFromPhoneUi(context: Context) {
    val conn = activeConnection
    if (conn != null) {
      conn.rejectInternal(fromPhoneUi = true)
      return
    }
    val pendingDecline = detectedDeclineIntent
    if (pendingDecline != null) {
      runCatching { pendingDecline.send() }
    }
    detectedAnswerIntent = null
    detectedDeclineIntent = null
    clearNotification(context)
    _callSession.update {
      it.copy(
        phase = CallPhase.ENDED,
        callbackOrigin = CallbackOrigin.PHONE_UI,
        statusMessage = if (pendingDecline != null) {
          "Đã gửi lệnh Từ chối thật tới ${it.platform.displayName}."
        } else {
          "Đã đóng hiển thị cuộc gọi."
        },
      )
    }
  }

  fun endFromPhoneUi(context: Context) {
    val conn = activeConnection
    if (conn != null) {
      conn.disconnectInternal(fromPhoneUi = true)
      return
    }
    val pendingDecline = detectedDeclineIntent
    if (pendingDecline != null) {
      runCatching { pendingDecline.send() }
    }
    detectedAnswerIntent = null
    detectedDeclineIntent = null
    clearNotification(context)
    _callSession.update {
      it.copy(
        phase = CallPhase.ENDED,
        callbackOrigin = CallbackOrigin.PHONE_UI,
        statusMessage = "Đã kết thúc cuộc gọi.",
      )
    }
  }

  fun toggleMute(muted: Boolean) {
    _callSession.update { it.copy(isMuted = muted) }
  }

  fun tickDuration() {
    _callSession.update {
      if (it.phase == CallPhase.ACTIVE) it.copy(durationSeconds = it.durationSeconds + 1L) else it
    }
  }

  fun resetToIdle() {
    detectedAnswerIntent = null
    detectedDeclineIntent = null
    _detectedAvatarBitmap.value = null
    _callSession.update {
      it.copy(
        phase = CallPhase.IDLE,
        durationSeconds = 0L,
        isRealTelecomCall = false,
        isDetectedFromNotification = false,
        canAnswerViaNotification = false,
        canDeclineViaNotification = false,
        detectedCallTypeLabel = "Cuộc gọi thoại",
        callbackOrigin = CallbackOrigin.NONE,
        statusMessage = "Sẵn sàng lắng nghe Zalo / Messenger hoặc kiểm thử Telecom",
      )
    }
  }

  fun updateRouteLabel(label: String) {
    _callSession.update { it.copy(activeRouteLabel = label) }
  }

  internal fun onConnectionCreated(connection: BeoiTestConnection) {
    activeConnection = connection
  }

  internal fun onConnectionAnswered(context: Context, fromPhoneUi: Boolean) {
    val origin = if (fromPhoneUi) CallbackOrigin.PHONE_UI else CallbackOrigin.WATCH_OR_TELECOM
    _callSession.update {
      it.copy(
        phase = CallPhase.ACTIVE,
        callbackOrigin = origin,
        statusMessage = if (fromPhoneUi) {
          "Cuộc gọi Telecom đã nhận từ điện thoại."
        } else {
          "Đã nhận callback onAnswer() từ ĐỒNG HỒ / Telecom!"
        },
      )
    }
    postCallNotification(context, _callSession.value.callerName, _callSession.value.platform, incoming = false)
    onLogEvent?.invoke(
      "F",
      "Nhận cuộc gọi Telecom",
      "PASS",
      "onAnswer() được kích hoạt từ: ${origin.label}.",
    )
  }

  internal fun onConnectionRejected(context: Context, fromPhoneUi: Boolean) {
    val origin = if (fromPhoneUi) CallbackOrigin.PHONE_UI else CallbackOrigin.WATCH_OR_TELECOM
    activeConnection = null
    clearNotification(context)
    _callSession.update {
      it.copy(
        phase = CallPhase.ENDED,
        callbackOrigin = origin,
        statusMessage = "Đã từ chối qua: ${origin.label}",
      )
    }
    onLogEvent?.invoke(
      "F",
      "Từ chối cuộc gọi Telecom",
      "PASS",
      "onReject() được kích hoạt từ: ${origin.label}.",
    )
  }

  internal fun onConnectionDisconnected(context: Context, fromPhoneUi: Boolean) {
    val origin = if (fromPhoneUi) CallbackOrigin.PHONE_UI else CallbackOrigin.WATCH_OR_TELECOM
    activeConnection = null
    clearNotification(context)
    _callSession.update {
      it.copy(
        phase = CallPhase.ENDED,
        callbackOrigin = origin,
        statusMessage = "Cuộc gọi kết thúc qua: ${origin.label}",
      )
    }
    onLogEvent?.invoke(
      "F",
      "Kết thúc cuộc gọi Telecom",
      "INFO",
      "onDisconnect() được kích hoạt từ: ${origin.label}.",
    )
  }

  internal fun onAudioRouteChanged(routeLabel: String) {
    _callSession.update { it.copy(activeRouteLabel = routeLabel) }
  }

  @SuppressLint("MissingPermission")
  private fun postCallNotification(
    context: Context,
    callerName: String,
    platform: CallPlatform,
    incoming: Boolean,
  ) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
      ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
      PackageManager.PERMISSION_GRANTED
    ) {
      return
    }
    val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val channel = NotificationChannel(
        CHANNEL_ID,
        context.getString(R.string.call_channel_name),
        NotificationManager.IMPORTANCE_HIGH,
      ).apply {
        description = context.getString(R.string.call_channel_desc)
      }
      nm.createNotificationChannel(channel)
    }
    val openIntent = PendingIntent.getActivity(
      context,
      0,
      Intent(context, MainActivity::class.java),
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    val notif = NotificationCompat.Builder(context, CHANNEL_ID)
      .setSmallIcon(android.R.drawable.ic_menu_call)
      .setContentTitle(
        if (incoming) "Cuộc gọi kiểm thử (${platform.displayName})" else "Đang gọi (${platform.displayName})"
      )
      .setContentText(callerName)
      .setCategory(NotificationCompat.CATEGORY_CALL)
      .setPriority(NotificationCompat.PRIORITY_HIGH)
      .setOngoing(true)
      .setContentIntent(openIntent)
      .build()
    nm.notify(NOTIFICATION_ID, notif)
  }

  fun clearNotification(context: Context) {
    val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    nm.cancel(NOTIFICATION_ID)
  }

  const val EXTRA_CALLER_NAME = "extra_caller_name"
  const val EXTRA_PLATFORM_NAME = "extra_platform_name"
}

class BeoiConnectionService : ConnectionService() {

  override fun onCreateIncomingConnection(
    connectionManagerPhoneAccount: PhoneAccountHandle?,
    request: ConnectionRequest?,
  ): Connection {
    val callerName = request?.extras?.getString(WatchCallBridgeController.EXTRA_CALLER_NAME)
      ?: "Kiểm thử GT2"
    val connection = BeoiTestConnection(applicationContext).apply {
      connectionProperties = Connection.PROPERTY_SELF_MANAGED
      connectionCapabilities = Connection.CAPABILITY_MUTE or Connection.CAPABILITY_SUPPORT_HOLD
      setAddress(request?.address, TelecomManager.PRESENTATION_ALLOWED)
      setCallerDisplayName(callerName, TelecomManager.PRESENTATION_ALLOWED)
      setRinging()
    }
    WatchCallBridgeController.onConnectionCreated(connection)
    return connection
  }

  override fun onCreateIncomingConnectionFailed(
    connectionManagerPhoneAccount: PhoneAccountHandle?,
    request: ConnectionRequest?,
  ) {
    super.onCreateIncomingConnectionFailed(connectionManagerPhoneAccount, request)
    WatchCallBridgeController.setFallbackMode(true)
  }
}

class BeoiTestConnection(private val context: Context) : Connection() {

  override fun onAnswer() {
    super.onAnswer()
    setActive()
    WatchCallBridgeController.onConnectionAnswered(context, fromPhoneUi = false)
  }

  override fun onReject() {
    super.onReject()
    setDisconnected(DisconnectCause(DisconnectCause.REJECTED))
    destroy()
    WatchCallBridgeController.onConnectionRejected(context, fromPhoneUi = false)
  }

  override fun onDisconnect() {
    super.onDisconnect()
    setDisconnected(DisconnectCause(DisconnectCause.LOCAL))
    destroy()
    WatchCallBridgeController.onConnectionDisconnected(context, fromPhoneUi = false)
  }

  @Deprecated("Deprecated in Java")
  override fun onCallAudioStateChanged(state: CallAudioState?) {
    @Suppress("DEPRECATION")
    super.onCallAudioStateChanged(state)
    val label = when (state?.route) {
      CallAudioState.ROUTE_BLUETOOTH -> "Bluetooth HFP"
      CallAudioState.ROUTE_SPEAKER -> "Loa ngoài"
      CallAudioState.ROUTE_WIRED_HEADSET -> "Tai nghe có dây"
      CallAudioState.ROUTE_EARPIECE -> "Loa thoại trong"
      else -> "Mặc định"
    }
    WatchCallBridgeController.onAudioRouteChanged(label)
  }

  fun answerInternal(fromPhoneUi: Boolean) {
    setActive()
    WatchCallBridgeController.onConnectionAnswered(context, fromPhoneUi = fromPhoneUi)
  }

  fun rejectInternal(fromPhoneUi: Boolean) {
    setDisconnected(DisconnectCause(DisconnectCause.REJECTED))
    destroy()
    WatchCallBridgeController.onConnectionRejected(context, fromPhoneUi = fromPhoneUi)
  }

  fun disconnectInternal(fromPhoneUi: Boolean) {
    setDisconnected(DisconnectCause(DisconnectCause.LOCAL))
    destroy()
    WatchCallBridgeController.onConnectionDisconnected(context, fromPhoneUi = fromPhoneUi)
  }
}
