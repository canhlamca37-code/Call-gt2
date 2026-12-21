package com.example.hardware

enum class CallPlatform(val displayName: String, val packageName: String) {
  ZALO("Zalo", "com.zing.zalo"),
  MESSENGER("Messenger", "com.facebook.orca"),
  TELECOM_TEST("Kiểm thử Telecom", "com.aistudio.beoiwatch.hfpkgt"),
}

enum class DiagnosticStatus {
  IDLE,
  RUNNING,
  PASS,
  PARTIAL,
  FAIL,
  LIMITATION,
}

enum class CallPhase {
  IDLE,
  INCOMING,
  CONNECTING_HFP,
  ACTIVE,
  ENDED,
}

enum class CallbackOrigin(val label: String) {
  NONE("Chưa phát sinh"),
  WATCH_OR_TELECOM("Đồng hồ / Hệ thống Telecom"),
  PHONE_UI("Màn hình điện thoại"),
  TIMEOUT_OR_SYSTEM("Hệ thống ngắt"),
}

data class BondedBluetoothDevice(
  val name: String,
  val address: String,
  val isLikelyHuaweiWatch: Boolean,
  val supportsHfp: Boolean,
  val supportsHsp: Boolean,
  val supportsA2dp: Boolean,
  val isHfpConnected: Boolean,
  val deviceClassLabel: String,
)

data class AudioEndpointInfo(
  val id: Int,
  val name: String,
  val typeLabel: String,
  val isBluetoothSco: Boolean,
  val isBleAudio: Boolean,
  val isSelected: Boolean,
)

data class InstalledAppStatus(
  val label: String,
  val packageName: String,
  val isInstalled: Boolean,
  val versionName: String?,
  val telecomIntegrationNote: String,
)

data class DiagnosticTestItem(
  val code: String,
  val title: String,
  val subtitle: String,
  val status: DiagnosticStatus = DiagnosticStatus.IDLE,
  val detail: String = "Chưa chạy kiểm tra thực tế trên thiết bị.",
  val lastRunAt: Long? = null,
)

data class WatchCallSession(
  val phase: CallPhase = CallPhase.IDLE,
  val platform: CallPlatform = CallPlatform.ZALO,
  val callerName: String = "Minh Anh (Kiểm thử)",
  val avatarUriString: String? = null,
  val isMuted: Boolean = false,
  val fallbackMode: Boolean = false,
  val durationSeconds: Long = 0L,
  val activeRouteLabel: String = "Chưa thiết lập",
  val isRealTelecomCall: Boolean = false,
  val isDetectedFromNotification: Boolean = false,
  val detectedCallTypeLabel: String = "Cuộc gọi thoại",
  val canAnswerViaNotification: Boolean = false,
  val canDeclineViaNotification: Boolean = false,
  val callbackOrigin: CallbackOrigin = CallbackOrigin.NONE,
  val statusMessage: String = "Sẵn sàng lắng nghe Zalo / Messenger hoặc kiểm thử Telecom",
)

data class BluetoothSnapshot(
  val hasBluetoothHardware: Boolean = false,
  val isBluetoothEnabled: Boolean = false,
  val hasConnectPermission: Boolean = false,
  val isHfpProxyReady: Boolean = false,
  val hfpConnectionStateLabel: String = "Chưa kiểm tra",
  val isScoAudioOn: Boolean = false,
  val bondedDevices: List<BondedBluetoothDevice> = emptyList(),
  val connectedHfpDevices: List<BondedBluetoothDevice> = emptyList(),
  val detectedWatch: BondedBluetoothDevice? = null,
  val installedApps: List<InstalledAppStatus> = emptyList(),
  val lastError: String? = null,
)

data class AudioTelemetrySnapshot(
  val audioModeLabel: String = "MODE_NORMAL",
  val activeDeviceLabel: String = "Mặc định hệ thống",
  val isBluetoothRouteActive: Boolean = false,
  val isMicMuted: Boolean = false,
  val availableEndpoints: List<AudioEndpointInfo> = emptyList(),
  val micRmsNormalized: Float = 0f,
  val micDbFs: Float = -60f,
  val peakDbFs: Float = -60f,
  val isMicTestRunning: Boolean = false,
  val isSpeakerTestRunning: Boolean = false,
  val isLoopbackRunning: Boolean = false,
  val lastAudioEvent: String = "Chưa kích hoạt kiểm tra âm thanh",
)

data class PermissionStatusItem(
  val key: String,
  val title: String,
  val reason: String,
  val isGranted: Boolean,
  val isRuntimeRequestable: Boolean,
  val isNormalPermission: Boolean = false,
  val isSpecialSettingsPermission: Boolean = false,
)
