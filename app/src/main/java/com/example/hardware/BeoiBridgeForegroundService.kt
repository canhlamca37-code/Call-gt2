package com.example.hardware

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHeadset
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Legitimate connectedDevice foreground service helping keep Bluetooth HFP monitoring
 * and NotificationListenerService recovery reliable on aggressive OEM ROMs (TECNO HiOS).
 */
class BeoiBridgeForegroundService : Service() {

  private var hfpManager: BluetoothHfpManager? = null
  private var isReceiverRegistered = false

  private val reconnectReceiver = object : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
      when (intent?.action) {
        BluetoothAdapter.ACTION_STATE_CHANGED -> {
          val state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)
          if (state == BluetoothAdapter.STATE_ON) {
            hfpManager?.bindHeadsetProxyIfAllowed()
            hfpManager?.refreshSnapshot()
            VoipCallNotificationListenerService.requestRebindSafely(applicationContext)
            updateNotification("Bluetooth đã bật lại · đang kết nối HFP...")
          } else if (state == BluetoothAdapter.STATE_OFF) {
            updateNotification("Bluetooth đang tắt · chờ khôi phục")
          }
        }
        BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
          updateNotification("Đồng hồ tạm ngắt kết nối · tự kiểm tra lại HFP")
          hfpManager?.bindHeadsetProxyIfAllowed()
          hfpManager?.refreshSnapshot()
        }
        BluetoothDevice.ACTION_ACL_CONNECTED,
        BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED -> {
          val snap = hfpManager?.refreshSnapshot()
          val watchName = snap?.connectedHfpDevices?.firstOrNull()?.name
          updateNotification(
            if (watchName != null) "HFP đang kết nối: $watchName" else "Đang theo dõi Bluetooth HFP & Zalo/Messenger"
          )
        }
      }
    }
  }

  override fun onCreate() {
    super.onCreate()
    hfpManager = BluetoothHfpManager(applicationContext).also { it.start() }
    createChannel()
    val filter = IntentFilter().apply {
      addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
      addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
      addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
      addAction(BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED)
    }
    ContextCompat.registerReceiver(
      this,
      reconnectReceiver,
      filter,
      ContextCompat.RECEIVER_EXPORTED,
    )
    isReceiverRegistered = true
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    if (intent?.action == ACTION_STOP) {
      stopSelf()
      return START_NOT_STICKY
    }

    val notif = buildNotification("Đang theo dõi Bluetooth HFP & Zalo/Messenger")
    runCatching {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        startForeground(
          NOTIFICATION_ID,
          notif,
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
          } else {
            0
          },
        )
      } else {
        startForeground(NOTIFICATION_ID, notif)
      }
      _isRunning.value = true
      VoipCallNotificationListenerService.requestRebindSafely(applicationContext)
    }.onFailure {
      _isRunning.value = false
      stopSelf()
    }
    return START_STICKY
  }

  override fun onDestroy() {
    _isRunning.value = false
    if (isReceiverRegistered) {
      runCatching { unregisterReceiver(reconnectReceiver) }
      isReceiverRegistered = false
    }
    hfpManager?.stop()
    hfpManager = null
    super.onDestroy()
  }

  override fun onBind(intent: Intent?): IBinder? = null

  private fun createChannel() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
      val ch = NotificationChannel(
        CHANNEL_ID,
        getString(R.string.bridge_channel_name),
        NotificationManager.IMPORTANCE_LOW,
      ).apply {
        description = getString(R.string.bridge_channel_desc)
      }
      nm.createNotificationChannel(ch)
    }
  }

  private fun updateNotification(text: String) {
    val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    nm.notify(NOTIFICATION_ID, buildNotification(text))
  }

  private fun buildNotification(text: String) =
    NotificationCompat.Builder(this, CHANNEL_ID)
      .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
      .setContentTitle("Call GT2 đang hoạt động")
      .setContentText(text)
      .setOngoing(true)
      .setOnlyAlertOnce(true)
      .setPriority(NotificationCompat.PRIORITY_LOW)
      .setContentIntent(
        PendingIntent.getActivity(
          this,
          2,
          Intent(this, MainActivity::class.java),
          PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
      )
      .addAction(
        0,
        "Dừng",
        PendingIntent.getService(
          this,
          3,
          Intent(this, BeoiBridgeForegroundService::class.java).apply { action = ACTION_STOP },
          PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        ),
      )
      .build()

  companion object {
    const val ACTION_STOP = "com.example.action.STOP_BRIDGE_SERVICE"
    private const val CHANNEL_ID = "beoi_bridge_monitor_channel"
    private const val NOTIFICATION_ID = 4610

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    fun start(context: Context): Boolean {
      return runCatching {
        val intent = Intent(context, BeoiBridgeForegroundService::class.java)
        ContextCompat.startForegroundService(context, intent)
        true
      }.getOrDefault(false)
    }

    fun stop(context: Context) {
      runCatching {
        val intent = Intent(context, BeoiBridgeForegroundService::class.java)
        context.stopService(intent)
      }
    }
  }
}
