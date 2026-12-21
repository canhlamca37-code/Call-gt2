package com.example.hardware

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHeadset
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Locale

class BluetoothHfpManager(private val context: Context) {

  private val bluetoothManager =
    context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
  private val bluetoothAdapter: BluetoothAdapter? = bluetoothManager?.adapter
  private val audioManager =
    context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

  private var headsetProxy: BluetoothHeadset? = null
  private var isReceiverRegistered = false

  private val _snapshot = MutableStateFlow(BluetoothSnapshot())
  val snapshot: StateFlow<BluetoothSnapshot> = _snapshot.asStateFlow()

  private val profileListener = object : BluetoothProfile.ServiceListener {
    override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
      if (profile == BluetoothProfile.HEADSET) {
        headsetProxy = proxy as? BluetoothHeadset
        refreshSnapshot()
      }
    }

    override fun onServiceDisconnected(profile: Int) {
      if (profile == BluetoothProfile.HEADSET) {
        headsetProxy = null
        _snapshot.update { it.copy(isHfpProxyReady = false, hfpConnectionStateLabel = "Proxy ngắt kết nối") }
      }
    }
  }

  private val bluetoothReceiver = object : BroadcastReceiver() {
    override fun onReceive(ctx: Context?, intent: Intent?) {
      when (intent?.action) {
        BluetoothAdapter.ACTION_STATE_CHANGED,
        BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED,
        AudioManager.ACTION_SCO_AUDIO_STATE_UPDATED -> refreshSnapshot()
      }
    }
  }

  fun start() {
    if (!isReceiverRegistered) {
      val filter = IntentFilter().apply {
        addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
        addAction(BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED)
        addAction(AudioManager.ACTION_SCO_AUDIO_STATE_UPDATED)
      }
      ContextCompat.registerReceiver(
        context,
        bluetoothReceiver,
        filter,
        ContextCompat.RECEIVER_EXPORTED,
      )
      isReceiverRegistered = true
    }
    bindHeadsetProxyIfAllowed()
    refreshSnapshot()
  }

  fun stop() {
    if (isReceiverRegistered) {
      runCatching { context.unregisterReceiver(bluetoothReceiver) }
      isReceiverRegistered = false
    }
    headsetProxy?.let { proxy ->
      runCatching { bluetoothAdapter?.closeProfileProxy(BluetoothProfile.HEADSET, proxy) }
    }
    headsetProxy = null
  }

  fun hasBluetoothConnectPermission(): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
        PackageManager.PERMISSION_GRANTED
    } else {
      true
    }
  }

  fun bindHeadsetProxyIfAllowed() {
    if (bluetoothAdapter == null || headsetProxy != null) return
    if (!hasBluetoothConnectPermission()) return
    runCatching {
      bluetoothAdapter?.getProfileProxy(context, profileListener, BluetoothProfile.HEADSET)
    }
  }

  @SuppressLint("MissingPermission")
  fun refreshSnapshot(): BluetoothSnapshot {
    val hasHardware = bluetoothAdapter != null
    val hasPerm = hasBluetoothConnectPermission()
    val isEnabled = runCatching { bluetoothAdapter?.isEnabled == true }.getOrDefault(false)

    if (hasHardware && hasPerm && headsetProxy == null && isEnabled) {
      bindHeadsetProxyIfAllowed()
    }

    val installedApps = queryTargetApps()
    @Suppress("DEPRECATION")
    val scoOn = runCatching { audioManager?.isBluetoothScoOn == true }.getOrDefault(false)

    if (!hasHardware) {
      return emitSnapshot(
        BluetoothSnapshot(
          hasBluetoothHardware = false,
          isBluetoothEnabled = false,
          hasConnectPermission = hasPerm,
          hfpConnectionStateLabel = "Thiết bị không có Bluetooth",
          installedApps = installedApps,
          lastError = "Không tìm thấy BluetoothAdapter trên thiết bị (có thể đang chạy trình giả lập).",
        )
      )
    }

    if (!hasPerm) {
      return emitSnapshot(
        BluetoothSnapshot(
          hasBluetoothHardware = true,
          isBluetoothEnabled = isEnabled,
          hasConnectPermission = false,
          hfpConnectionStateLabel = "Cần cấp quyền BLUETOOTH_CONNECT",
          isScoAudioOn = scoOn,
          installedApps = installedApps,
          lastError = "Vui lòng cấp quyền Thiết bị ở gần (BLUETOOTH_CONNECT) để đọc trạng thái HFP.",
        )
      )
    }

    var errorMsg: String? = null
    val connectedAddresses = try {
      headsetProxy?.connectedDevices?.map { it.address }?.toSet().orEmpty()
    } catch (se: SecurityException) {
      errorMsg = "Không đủ quyền đọc thiết bị HFP: ${se.message}"
      emptySet()
    } catch (e: Exception) {
      errorMsg = "Lỗi proxy BluetoothHeadset: ${e.message}"
      emptySet()
    }

    val bonded = try {
      bluetoothAdapter?.bondedDevices.orEmpty().map { device ->
        mapBondedDevice(device, device.address in connectedAddresses)
      }.sortedWith(
        compareByDescending<BondedBluetoothDevice> { it.isHfpConnected }
          .thenByDescending { it.isLikelyHuaweiWatch }
          .thenBy { it.name.lowercase(Locale.ROOT) }
      )
    } catch (se: SecurityException) {
      errorMsg = "Bị từ chối quyền BLUETOOTH_CONNECT khi đọc thiết bị đã ghép đôi."
      emptyList()
    }

    val connectedList = bonded.filter { it.isHfpConnected }
    val detectedWatch = bonded.firstOrNull { it.isLikelyHuaweiWatch }
    val stateLabel = when {
      !isEnabled -> "Bluetooth đang tắt"
      connectedList.any { it.isLikelyHuaweiWatch } -> "HFP đã kết nối tới Watch"
      connectedList.isNotEmpty() -> "HFP đã kết nối (${connectedList.first().name})"
      headsetProxy != null -> "Chưa có thiết bị HFP kết nối"
      else -> "Đang chờ dịch vụ HFP..."
    }

    return emitSnapshot(
      BluetoothSnapshot(
        hasBluetoothHardware = true,
        isBluetoothEnabled = isEnabled,
        hasConnectPermission = true,
        isHfpProxyReady = headsetProxy != null,
        hfpConnectionStateLabel = stateLabel,
        isScoAudioOn = scoOn,
        bondedDevices = bonded,
        connectedHfpDevices = connectedList,
        detectedWatch = detectedWatch,
        installedApps = installedApps,
        lastError = errorMsg,
      )
    )
  }

  private fun emitSnapshot(value: BluetoothSnapshot): BluetoothSnapshot {
    _snapshot.value = value
    return value
  }

  @SuppressLint("MissingPermission")
  private fun mapBondedDevice(device: BluetoothDevice, hfpConnected: Boolean): BondedBluetoothDevice {
    val safeName = runCatching { device.name }.getOrNull()?.takeIf { it.isNotBlank() } ?: "Thiết bị không tên"
    val lower = safeName.lowercase(Locale.ROOT)
    val isWatch = WATCH_KEYWORDS.any { lower.contains(it) }
    val uuids = runCatching { device.uuids?.map { it.uuid.toString().lowercase(Locale.ROOT) }.orEmpty() }
      .getOrDefault(emptyList())
    val supportsHfp = uuids.any { it.startsWith("0000111e") || it.startsWith("0000111f") }
    val supportsHsp = uuids.any { it.startsWith("00001108") || it.startsWith("00001112") }
    val supportsA2dp = uuids.any { it.startsWith("0000110b") || it.startsWith("0000110d") }

    val classLabel = when (runCatching { device.bluetoothClass?.deviceClass }.getOrNull()) {
      BluetoothClass.Device.WEARABLE_WRIST_WATCH -> "Đồng hồ đeo tay"
      BluetoothClass.Device.AUDIO_VIDEO_WEARABLE_HEADSET -> "Tai nghe HFP"
      BluetoothClass.Device.AUDIO_VIDEO_HANDSFREE -> "Thiết bị rảnh tay"
      BluetoothClass.Device.AUDIO_VIDEO_HEADPHONES -> "Tai nghe"
      else -> if (isWatch) "Wearable / Watch" else "Bluetooth Classic"
    }

    return BondedBluetoothDevice(
      name = safeName,
      address = device.address,
      isLikelyHuaweiWatch = isWatch,
      supportsHfp = supportsHfp || hfpConnected,
      supportsHsp = supportsHsp,
      supportsA2dp = supportsA2dp,
      isHfpConnected = hfpConnected,
      deviceClassLabel = classLabel,
    )
  }

  private fun queryTargetApps(): List<InstalledAppStatus> {
    val pm = context.packageManager
    val specs = listOf(
      Triple(
        "Zalo",
        CallPlatform.ZALO.packageName,
        "Không hỗ trợ Telecom chuẩn trên mọi phiên bản; phụ thuộc thông báo & âm thanh HFP thủ công.",
      ),
      Triple(
        "Facebook Messenger",
        CallPlatform.MESSENGER.packageName,
        "Một số bản hỗ trợ Telecom tự quản lý, nhưng nút nhận trực tiếp trên LiteOS GT2 không ổn định.",
      ),
      Triple(
        "Huawei Health",
        HUAWEI_HEALTH_PACKAGE,
        "Giữ kết nối đồng bộ BLE & thông báo gốc tới GT2. Không tắt tối ưu pin của ứng dụng này.",
      ),
    )

    return specs.map { (label, pkg, note) ->
      val info = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
          pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0))
        } else {
          @Suppress("DEPRECATION")
          pm.getPackageInfo(pkg, 0)
        }
      }.getOrNull()
      InstalledAppStatus(
        label = label,
        packageName = pkg,
        isInstalled = info != null,
        versionName = info?.versionName,
        telecomIntegrationNote = note,
      )
    }
  }

  fun openBluetoothSettings(): Boolean {
    return launchSafe(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
  }

  fun openSoundSettings(): Boolean {
    return launchSafe(Intent(Settings.ACTION_SOUND_SETTINGS))
  }

  fun openAppDetails(packageName: String): Boolean {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
      data = android.net.Uri.parse("package:$packageName")
    }
    return launchSafe(intent)
  }

  fun launchApp(packageName: String): Boolean {
    val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
    return launchSafe(launchIntent)
  }

  private fun launchSafe(intent: Intent): Boolean {
    return runCatching {
      intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      context.startActivity(intent)
      true
    }.getOrDefault(false)
  }

  companion object {
    const val HUAWEI_HEALTH_PACKAGE = "com.huawei.health"
    private val WATCH_KEYWORDS = listOf("gt2", "gt 2", "gt-2", "huawei watch", "watch gt", "honor magicwatch")
  }
}
