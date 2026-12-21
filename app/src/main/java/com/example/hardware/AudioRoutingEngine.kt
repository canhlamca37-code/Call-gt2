package com.example.hardware

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

class AudioRoutingEngine(private val context: Context) {

  private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  private val _telemetry = MutableStateFlow(AudioTelemetrySnapshot())
  val telemetry: StateFlow<AudioTelemetrySnapshot> = _telemetry.asStateFlow()

  private var micJob: Job? = null
  private var speakerJob: Job? = null
  private var loopbackJob: Job? = null
  private var peakDb = -60f

  private val commListener: Any? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
    AudioManager.OnCommunicationDeviceChangedListener { refreshTelemetry("Thiết bị thoại đã thay đổi") }
  } else {
    null
  }

  fun start() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      val listener = commListener as AudioManager.OnCommunicationDeviceChangedListener
      runCatching {
        audioManager.addOnCommunicationDeviceChangedListener(context.mainExecutor, listener)
      }
    }
    refreshTelemetry()
  }

  fun stop() {
    stopAllAudioTests()
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      val listener = commListener as AudioManager.OnCommunicationDeviceChangedListener
      runCatching { audioManager.removeOnCommunicationDeviceChangedListener(listener) }
    }
    clearBluetoothRoute()
  }

  fun hasRecordAudioPermission(): Boolean {
    return ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
      PackageManager.PERMISSION_GRANTED
  }

  fun refreshTelemetry(eventMessage: String? = null): AudioTelemetrySnapshot {
    val modeLabel = when (audioManager.mode) {
      AudioManager.MODE_IN_COMMUNICATION -> "MODE_IN_COMMUNICATION"
      AudioManager.MODE_IN_CALL -> "MODE_IN_CALL"
      AudioManager.MODE_RINGTONE -> "MODE_RINGTONE"
      AudioManager.MODE_CALL_SCREENING -> "MODE_CALL_SCREENING"
      else -> "MODE_NORMAL"
    }

    val endpoints = queryEndpoints()
    val selected = endpoints.firstOrNull { it.isSelected }
    val activeLabel = selected?.let { "${it.name} (${it.typeLabel})" } ?: "Mặc định hệ thống"
    val btActive = selected?.let { it.isBluetoothSco || it.isBleAudio } ?: false

    val updated = _telemetry.value.copy(
      audioModeLabel = modeLabel,
      activeDeviceLabel = activeLabel,
      isBluetoothRouteActive = btActive,
      isMicMuted = audioManager.isMicrophoneMute,
      availableEndpoints = endpoints,
      lastAudioEvent = eventMessage ?: _telemetry.value.lastAudioEvent,
    )
    _telemetry.value = updated
    return updated
  }

  private fun queryEndpoints(): List<AudioEndpointInfo> {
    val devices = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      audioManager.availableCommunicationDevices
    } else {
      audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).filter {
        it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
          it.type == AudioDeviceInfo.TYPE_BUILTIN_EARPIECE ||
          it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER ||
          it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET
      }
    }
    return devices.map { info ->
      val currentId = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        audioManager.communicationDevice?.id
      } else {
        @Suppress("DEPRECATION")
        if (audioManager.isBluetoothScoOn && info.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO) {
          info.id
        } else {
          null
        }
      }
      AudioEndpointInfo(
        id = info.id,
        name = info.productName?.toString()?.takeIf { it.isNotBlank() } ?: defaultNameForType(info.type),
        typeLabel = labelForType(info.type),
        isBluetoothSco = info.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
        isBleAudio = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
          info.type == AudioDeviceInfo.TYPE_BLE_HEADSET,
        isSelected = info.id == currentId,
      )
    }
  }

  fun routeToBluetoothHfp(): Pair<Boolean, String> {
    audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      val btDevice = audioManager.availableCommunicationDevices.firstOrNull {
        it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
          it.type == AudioDeviceInfo.TYPE_BLE_HEADSET
      }
      if (btDevice == null) {
        refreshTelemetry("Không tìm thấy thiết bị Bluetooth HFP/SCO khả dụng")
        false to "Không tìm thấy thiết bị Bluetooth SCO/HFP trong availableCommunicationDevices."
      } else {
        val ok = audioManager.setCommunicationDevice(btDevice)
        val msg = if (ok) {
          "Đã gọi setCommunicationDevice(${btDevice.productName}) thành công."
        } else {
          "Hệ thống từ chối chuyển luồng thoại tới ${btDevice.productName}."
        }
        refreshTelemetry(msg)
        ok to msg
      }
    } else {
      @Suppress("DEPRECATION")
      audioManager.startBluetoothSco()
      @Suppress("DEPRECATION")
      audioManager.isBluetoothScoOn = true
      val msg = "Đã kích hoạt startBluetoothSco() (chế độ tương thích Android < 12)."
      refreshTelemetry(msg)
      true to msg
    }
  }

  fun selectEndpoint(endpointId: Int): Boolean {
    audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      val target = audioManager.availableCommunicationDevices.firstOrNull { it.id == endpointId }
      if (target != null) {
        val ok = audioManager.setCommunicationDevice(target)
        refreshTelemetry(
          if (ok) "Đã chuyển âm thanh sang ${target.productName}" else "Không thể chuyển sang thiết bị đã chọn"
        )
        ok
      } else {
        false
      }
    } else {
      val chosen = _telemetry.value.availableEndpoints.firstOrNull { it.id == endpointId }
      if (chosen?.isBluetoothSco == true) {
        routeToBluetoothHfp().first
      } else {
        clearBluetoothRoute()
        true
      }
    }
  }

  fun clearBluetoothRoute() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      runCatching { audioManager.clearCommunicationDevice() }
    } else {
      @Suppress("DEPRECATION")
      runCatching {
        audioManager.isBluetoothScoOn = false
        audioManager.stopBluetoothSco()
      }
    }
    audioManager.mode = AudioManager.MODE_NORMAL
    refreshTelemetry("Đã trả luồng âm thanh về mặc định hệ thống")
  }

  fun setMicrophoneMuted(muted: Boolean) {
    runCatching { audioManager.isMicrophoneMute = muted }
    refreshTelemetry(if (muted) "Đã tắt micro" else "Đã bật micro")
  }

  fun startSpeakerToneTest(onComplete: (Boolean, String) -> Unit) {
    if (speakerJob?.isActive == true) {
      stopSpeakerTest()
      return
    }
    stopAllAudioTests()
    _telemetry.update { it.copy(isSpeakerTestRunning = true, lastAudioEvent = "Đang phát âm kiểm tra qua loa thoại...") }

    speakerJob = scope.launch {
      var track: AudioTrack? = null
      try {
        val sampleRate = 16000
        val durationSec = 2
        val totalSamples = sampleRate * durationSec
        val buffer = ShortArray(totalSamples)
        for (i in 0 until totalSamples) {
          val t = i.toDouble() / sampleRate
          // Pleasant two-tone voice-band verification chime (523Hz C5 -> 659Hz E5 -> 784Hz G5)
          val freq = when {
            t < 0.6 -> 523.25
            t < 1.2 -> 659.25
            else -> 783.99
          }
          val localT = (t % 0.6)
          val env = when {
            localT < 0.04 -> localT / 0.04
            localT > 0.5 -> ((0.6 - localT) / 0.1).coerceIn(0.0, 1.0)
            else -> 1.0
          }
          buffer[i] = (sin(2.0 * PI * freq * t) * 14000.0 * env).toInt().toShort()
        }

        val attrs = AudioAttributes.Builder()
          .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
          .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
          .build()
        val format = AudioFormat.Builder()
          .setSampleRate(sampleRate)
          .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
          .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
          .build()
        track = AudioTrack.Builder()
          .setAudioAttributes(attrs)
          .setAudioFormat(format)
          .setBufferSizeInBytes(buffer.size * 2)
          .setTransferMode(AudioTrack.MODE_STATIC)
          .build()

        track.write(buffer, 0, buffer.size)
        track.play()
        kotlinx.coroutines.delay((durationSec * 1000L) + 150L)

        val routeNote = _telemetry.value.activeDeviceLabel
        val msg = "Đã phát xong âm kiểm tra 2 giây qua: $routeNote"
        _telemetry.update { it.copy(isSpeakerTestRunning = false, lastAudioEvent = msg) }
        onComplete(true, msg)
      } catch (e: Exception) {
        val msg = "Lỗi phát loa thoại: ${e.message}"
        _telemetry.update { it.copy(isSpeakerTestRunning = false, lastAudioEvent = msg) }
        onComplete(false, msg)
      } finally {
        runCatching { track?.stop(); track?.release() }
      }
    }
  }

  fun stopSpeakerTest() {
    speakerJob?.cancel()
    speakerJob = null
    _telemetry.update { it.copy(isSpeakerTestRunning = false) }
  }

  @SuppressLint("MissingPermission")
  fun startMicLevelTest(onResult: (Boolean, String, Float) -> Unit) {
    if (micJob?.isActive == true) {
      stopMicTest()
      return
    }
    if (!hasRecordAudioPermission()) {
      onResult(false, "Thiếu quyền RECORD_AUDIO để đọc micro đồng hồ.", -60f)
      return
    }
    stopAllAudioTests()
    peakDb = -60f
    _telemetry.update {
      it.copy(
        isMicTestRunning = true,
        peakDbFs = -60f,
        lastAudioEvent = "Đang thu âm đo mức micro thời gian thực...",
      )
    }

    micJob = scope.launch {
      var recorder: AudioRecord? = null
      try {
        val sampleRate = 16000
        val minBuf = AudioRecord.getMinBufferSize(
          sampleRate,
          AudioFormat.CHANNEL_IN_MONO,
          AudioFormat.ENCODING_PCM_16BIT,
        ).coerceAtLeast(2048)

        recorder = AudioRecord(
          MediaRecorder.AudioSource.VOICE_COMMUNICATION,
          sampleRate,
          AudioFormat.CHANNEL_IN_MONO,
          AudioFormat.ENCODING_PCM_16BIT,
          minBuf * 2,
        )
        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
          val msg = "Không khởi tạo được AudioRecord (VOICE_COMMUNICATION)."
          _telemetry.update { it.copy(isMicTestRunning = false, lastAudioEvent = msg) }
          onResult(false, msg, -60f)
          return@launch
        }
        recorder.startRecording()
        val buf = ShortArray(minBuf / 2)
        while (isActive) {
          val read = recorder.read(buf, 0, buf.size)
          if (read > 0) {
            var sum = 0.0
            for (i in 0 until read) {
              val v = buf[i] / 32768.0
              sum += v * v
            }
            val rms = sqrt(sum / read).coerceAtLeast(1e-6)
            val db = (20.0 * log10(rms)).toFloat().coerceIn(-60f, 0f)
            if (db > peakDb) peakDb = db
            val normalized = ((db + 60f) / 60f).coerceIn(0f, 1f)
            _telemetry.update {
              it.copy(micRmsNormalized = normalized, micDbFs = db, peakDbFs = peakDb)
            }
          }
        }
      } catch (e: Exception) {
        val msg = "Lỗi thu micro: ${e.message}"
        _telemetry.update { it.copy(isMicTestRunning = false, lastAudioEvent = msg) }
        onResult(false, msg, peakDb)
      } finally {
        runCatching { recorder?.stop(); recorder?.release() }
        _telemetry.update { it.copy(isMicTestRunning = false, micRmsNormalized = 0f) }
      }
    }
  }

  fun stopMicTest(): Float {
    val recordedPeak = peakDb
    micJob?.cancel()
    micJob = null
    _telemetry.update { it.copy(isMicTestRunning = false, micRmsNormalized = 0f) }
    return recordedPeak
  }

  @SuppressLint("MissingPermission")
  fun toggleTwoWayLoopback(onResult: (Boolean, String) -> Unit) {
    if (loopbackJob?.isActive == true) {
      stopLoopback()
      onResult(true, "Đã dừng kiểm thử vòng lặp âm thanh hai chiều.")
      return
    }
    if (!hasRecordAudioPermission()) {
      onResult(false, "Cần cấp quyền RECORD_AUDIO để chạy kiểm thử hai chiều.")
      return
    }
    stopAllAudioTests()
    _telemetry.update {
      it.copy(
        isLoopbackRunning = true,
        lastAudioEvent = "Đang bật vòng lặp Mic → Loa (trễ chống hú ~250ms)",
      )
    }

    loopbackJob = scope.launch {
      var recorder: AudioRecord? = null
      var track: AudioTrack? = null
      try {
        val sampleRate = 16000
        val chunkSamples = 1600 // 100ms
        val minIn = AudioRecord.getMinBufferSize(
          sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(chunkSamples * 2)
        val minOut = AudioTrack.getMinBufferSize(
          sampleRate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(chunkSamples * 2)

        recorder = AudioRecord(
          MediaRecorder.AudioSource.VOICE_COMMUNICATION,
          sampleRate,
          AudioFormat.CHANNEL_IN_MONO,
          AudioFormat.ENCODING_PCM_16BIT,
          minIn * 2,
        )
        track = AudioTrack.Builder()
          .setAudioAttributes(
            AudioAttributes.Builder()
              .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
              .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
              .build()
          )
          .setAudioFormat(
            AudioFormat.Builder()
              .setSampleRate(sampleRate)
              .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
              .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
              .build()
          )
          .setBufferSizeInBytes(minOut * 2)
          .setTransferMode(AudioTrack.MODE_STREAM)
          .build()

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
          onResult(false, "Không thể mở micro VOICE_COMMUNICATION.")
          return@launch
        }

        // 2-chunk delay queue (~200ms) to reduce acoustic feedback while testing GT2 mic + speaker
        val delayQueue = ArrayDeque<ShortArray>()
        val readBuf = ShortArray(chunkSamples)
        recorder.startRecording()
        track.play()

        while (isActive) {
          val n = recorder.read(readBuf, 0, readBuf.size)
          if (n > 0) {
            var sum = 0.0
            val copy = ShortArray(n)
            for (i in 0 until n) {
              val v = readBuf[i] / 32768.0
              sum += v * v
              copy[i] = (readBuf[i] * 0.72f).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            }
            val rms = sqrt(sum / n).coerceAtLeast(1e-6)
            val db = (20.0 * log10(rms)).toFloat().coerceIn(-60f, 0f)
            if (db > peakDb) peakDb = db
            _telemetry.update {
              it.copy(micRmsNormalized = ((db + 60f) / 60f).coerceIn(0f, 1f), micDbFs = db, peakDbFs = peakDb)
            }
            delayQueue.addLast(copy)
            if (delayQueue.size >= 3) {
              val out = delayQueue.removeFirst()
              track.write(out, 0, out.size)
            }
          }
        }
      } catch (e: Exception) {
        onResult(false, "Lỗi vòng lặp âm thanh: ${e.message}")
      } finally {
        runCatching { recorder?.stop(); recorder?.release() }
        runCatching { track?.stop(); track?.release() }
        _telemetry.update { it.copy(isLoopbackRunning = false, micRmsNormalized = 0f) }
      }
    }
  }

  fun stopLoopback() {
    loopbackJob?.cancel()
    loopbackJob = null
    _telemetry.update { it.copy(isLoopbackRunning = false, micRmsNormalized = 0f) }
  }

  fun stopAllAudioTests() {
    stopMicTest()
    stopSpeakerTest()
    stopLoopback()
  }

  private fun defaultNameForType(type: Int): String = when (type) {
    AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> "Thiết bị Bluetooth HFP"
    AudioDeviceInfo.TYPE_BLE_HEADSET -> "Tai nghe LE Audio"
    AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> "Loa thoại trong"
    AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "Loa ngoài"
    AudioDeviceInfo.TYPE_WIRED_HEADSET -> "Tai nghe có dây"
    else -> "Thiết bị âm thanh"
  }

  private fun labelForType(type: Int): String = when (type) {
    AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> "BT SCO / HFP"
    AudioDeviceInfo.TYPE_BLE_HEADSET -> "LE Audio"
    AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> "Earpiece"
    AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "Speaker"
    AudioDeviceInfo.TYPE_WIRED_HEADSET -> "Wired"
    else -> "Khác"
  }
}
