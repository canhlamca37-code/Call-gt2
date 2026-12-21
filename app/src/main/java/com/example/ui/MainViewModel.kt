package com.example.ui

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.db.AppDatabase
import com.example.data.db.CapturedMessageEntity
import com.example.data.db.DiagnosticLogEntity
import com.example.data.db.DiagnosticRepository
import com.example.hardware.AudioRoutingEngine
import com.example.hardware.AudioTelemetrySnapshot
import com.example.hardware.BeoiBridgeForegroundService
import com.example.hardware.BluetoothHfpManager
import com.example.hardware.BluetoothSnapshot
import com.example.hardware.CallPhase
import com.example.hardware.CallPlatform
import com.example.hardware.DiagnosticStatus
import com.example.hardware.DiagnosticTestItem
import com.example.hardware.LiveMessageItem
import com.example.hardware.MessageNotificationHub
import com.example.hardware.PermissionStatusItem
import com.example.hardware.VoipCallNotificationListenerService
import com.example.hardware.WatchCallBridgeController
import com.example.hardware.WatchCallSession
import com.example.navigation.LatLngPoint
import com.example.navigation.MapNavigationEngine
import com.example.navigation.MapNavigationUiState
import com.example.navigation.PlaceSearchResult
import com.example.navigation.TravelMode
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class MainViewModel(application: Application) : AndroidViewModel(application) {

  private val appContext = application.applicationContext
  private val bluetoothManager = BluetoothHfpManager(appContext)
  private val audioEngine = AudioRoutingEngine(appContext)
  private val navEngine = MapNavigationEngine(appContext)
  private val db = AppDatabase.getInstance(appContext)
  private val repository = DiagnosticRepository(db.diagnosticLogDao(), db.capturedMessageDao())

  val bluetoothState: StateFlow<BluetoothSnapshot> = bluetoothManager.snapshot
  val audioState: StateFlow<AudioTelemetrySnapshot> = audioEngine.telemetry
  val callSession: StateFlow<WatchCallSession> = WatchCallBridgeController.callSession
  val detectedAvatarBitmap: StateFlow<Bitmap?> = WatchCallBridgeController.detectedAvatarBitmap
  val isNotifListenerConnected: StateFlow<Boolean> = VoipCallNotificationListenerService.isConnected
  val isBridgeServiceRunning: StateFlow<Boolean> = BeoiBridgeForegroundService.isRunning
  val liveMessages: StateFlow<List<LiveMessageItem>> = MessageNotificationHub.liveMessages

  val capturedMessages: StateFlow<List<CapturedMessageEntity>> = repository.messages
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  private val _isNotifListenerEnabled = MutableStateFlow(false)
  val isNotifListenerEnabled: StateFlow<Boolean> = _isNotifListenerEnabled.asStateFlow()

  private val _isBatteryOptimizedIgnored = MutableStateFlow(false)
  val isBatteryOptimizedIgnored: StateFlow<Boolean> = _isBatteryOptimizedIgnored.asStateFlow()

  private val _mapState = MutableStateFlow(MapNavigationUiState())
  val mapState: StateFlow<MapNavigationUiState> = _mapState.asStateFlow()

  val diagnosticLogs: StateFlow<List<DiagnosticLogEntity>> = repository.logs
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  private val _diagnostics = MutableStateFlow(initialDiagnostics())
  val diagnostics: StateFlow<List<DiagnosticTestItem>> = _diagnostics.asStateFlow()

  private val _permissions = MutableStateFlow<List<PermissionStatusItem>>(emptyList())
  val permissions: StateFlow<List<PermissionStatusItem>> = _permissions.asStateFlow()

  private val _feedbackBanner = MutableStateFlow<String?>(null)
  val feedbackBanner: StateFlow<String?> = _feedbackBanner.asStateFlow()

  private var callTimerJob: Job? = null

  init {
    WatchCallBridgeController.setLogSink { code, title, status, detail ->
      viewModelScope.launch {
        repository.record(code, title, status, detail)
        if (code in setOf("A", "B", "C", "D", "E", "F", "G")) {
          updateDiagnosticItem(
            code = code,
            status = when (status) {
              "PASS" -> DiagnosticStatus.PASS
              "FAIL" -> DiagnosticStatus.FAIL
              "WARN" -> DiagnosticStatus.PARTIAL
              else -> DiagnosticStatus.RUNNING
            },
            detail = detail,
          )
        }
      }
    }
    MessageNotificationHub.setCaptureSink { item ->
      viewModelScope.launch {
        repository.recordMessage(
          notificationKey = item.notificationKey,
          platform = item.platform.displayName,
          senderName = item.senderName,
          messageText = item.messageText,
          actionLabels = item.actionTitles.joinToString(" · "),
          supportsRemoteInput = item.canRemoteReply,
        )
      }
    }
    bluetoothManager.start()
    audioEngine.start()
    refreshPermissions()
    refreshLocationAccess()
    startCallTimerObserver()
  }

  private fun startCallTimerObserver() {
    viewModelScope.launch {
      callSession.collect { session ->
        if (session.phase == CallPhase.ACTIVE && callTimerJob?.isActive != true) {
          callTimerJob = viewModelScope.launch {
            while (isActive) {
              delay(1000L)
              WatchCallBridgeController.tickDuration()
            }
          }
        } else if (session.phase != CallPhase.ACTIVE) {
          callTimerJob?.cancel()
          callTimerJob = null
        }
      }
    }
  }

  fun refreshAll() {
    bluetoothManager.refreshSnapshot()
    val audio = audioEngine.refreshTelemetry()
    WatchCallBridgeController.updateRouteLabel(audio.activeDeviceLabel)
    refreshPermissions()
    refreshLocationAccess()
  }

  fun refreshPermissions() {
    val notifListenerOn = VoipCallNotificationListenerService.isEnabled(appContext)
    _isNotifListenerEnabled.value = notifListenerOn
    val pm = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
    _isBatteryOptimizedIgnored.value = runCatching {
      pm?.isIgnoringBatteryOptimizations(appContext.packageName) == true
    }.getOrDefault(false)

    val btGranted = bluetoothManager.hasBluetoothConnectPermission()
    val micGranted = audioEngine.hasRecordAudioPermission()
    val locGranted = navEngine.hasLocationPermission()
    val notifGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      ContextCompat.checkSelfPermission(appContext, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED
    } else {
      true
    }
    val manageCallsGranted = ContextCompat.checkSelfPermission(
      appContext, Manifest.permission.MANAGE_OWN_CALLS
    ) == PackageManager.PERMISSION_GRANTED
    val audioSettingsGranted = ContextCompat.checkSelfPermission(
      appContext, Manifest.permission.MODIFY_AUDIO_SETTINGS
    ) == PackageManager.PERMISSION_GRANTED

    _permissions.value = listOf(
      PermissionStatusItem(
        key = NOTIFICATION_LISTENER_KEY,
        title = "Truy cập thông báo (Đọc tên người gọi Zalo/Messenger)",
        reason = "Bắt buộc để hiển thị tên người gọi đến, ảnh đại diện & nút Nhận/Từ chối từ Zalo và Messenger. Chỉ lọc riêng 2 ứng dụng này.",
        isGranted = notifListenerOn,
        isRuntimeRequestable = false,
        isSpecialSettingsPermission = true,
      ),
      PermissionStatusItem(
        key = Manifest.permission.ACCESS_FINE_LOCATION,
        title = "Vị trí khi dùng app (Bản đồ & chỉ đường)",
        reason = "Xác định vị trí GPS hiện tại để vẽ lộ trình và tự động chuyển bước rẽ trên bản đồ.",
        isGranted = locGranted,
        isRuntimeRequestable = !locGranted,
      ),
      PermissionStatusItem(
        key = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Manifest.permission.BLUETOOTH_CONNECT else "BT_LEGACY",
        title = "Thiết bị ở gần (BLUETOOTH_CONNECT)",
        reason = "Đọc danh sách đồng hồ Huawei Watch GT2 đã ghép đôi và trạng thái kết nối Bluetooth HFP.",
        isGranted = btGranted,
        isRuntimeRequestable = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !btGranted,
      ),
      PermissionStatusItem(
        key = Manifest.permission.RECORD_AUDIO,
        title = "Micro (RECORD_AUDIO)",
        reason = "Thực hiện kiểm thử D (đo mức âm micro GT2) và kiểm thử C (vòng lặp hai chiều Mic → Loa).",
        isGranted = micGranted,
        isRuntimeRequestable = !micGranted,
      ),
      PermissionStatusItem(
        key = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Manifest.permission.POST_NOTIFICATIONS else "NOTIF_LEGACY",
        title = "Thông báo cục bộ (POST_NOTIFICATIONS)",
        reason = "Đẩy thông báo cuộc gọi Telecom & từng bước chỉ đường sang Huawei Health / GT2.",
        isGranted = notifGranted,
        isRuntimeRequestable = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notifGranted,
      ),
      PermissionStatusItem(
        key = Manifest.permission.MANAGE_OWN_CALLS,
        title = "Quản lý cuộc gọi tự thân (MANAGE_OWN_CALLS)",
        reason = "Đăng ký PhoneAccount tự quản lý qua Android Telecom để kiểm thử chuông & nhận cuộc gọi trên GT2.",
        isGranted = manageCallsGranted,
        isRuntimeRequestable = false,
        isNormalPermission = true,
      ),
      PermissionStatusItem(
        key = Manifest.permission.MODIFY_AUDIO_SETTINGS,
        title = "Cấu hình âm thanh (MODIFY_AUDIO_SETTINGS)",
        reason = "Cho phép gọi setCommunicationDevice() và tắt/bật micro trong cuộc gọi kiểm thử.",
        isGranted = audioSettingsGranted,
        isRuntimeRequestable = false,
        isNormalPermission = true,
      ),
    )
  }

  fun dismissBanner() {
    _feedbackBanner.value = null
  }

  fun showMessage(msg: String) {
    _feedbackBanner.value = msg
  }

  // --- Map Navigation Controls ---

  fun refreshLocationAccess() {
    val granted = navEngine.hasLocationPermission()
    _mapState.update { it.copy(hasLocationPermission = granted) }
    if (granted) {
      navEngine.fetchLastLocation { pt ->
        _mapState.update { it.copy(currentLocation = pt) }
      }
      if (_mapState.value.isGuiding) {
        navEngine.startLocationUpdates(::onLiveLocationUpdate)
      }
    }
  }

  fun updateSearchQuery(query: String) {
    _mapState.update { it.copy(searchQuery = query, errorMessage = null) }
  }

  fun searchPlaces() {
    val query = _mapState.value.searchQuery.trim()
    if (query.isEmpty()) return
    viewModelScope.launch {
      _mapState.update { it.copy(isSearching = true, errorMessage = null) }
      val result = navEngine.searchPlaces(query, _mapState.value.currentLocation)
      result.onSuccess { list ->
        _mapState.update {
          it.copy(
            isSearching = false,
            searchResults = list,
            errorMessage = if (list.isEmpty()) "Không tìm thấy địa điểm phù hợp." else null,
          )
        }
      }.onFailure { err ->
        _mapState.update {
          it.copy(isSearching = false, errorMessage = err.message ?: "Lỗi tìm kiếm địa điểm.")
        }
      }
    }
  }

  fun selectDestinationAndRoute(place: PlaceSearchResult) {
    _mapState.update {
      it.copy(
        selectedDestination = place,
        searchQuery = place.shortName,
        searchResults = emptyList(),
        errorMessage = null,
      )
    }
    calculateRoute(place, _mapState.value.travelMode)
  }

  fun selectTravelMode(mode: TravelMode) {
    _mapState.update { it.copy(travelMode = mode) }
    val dest = _mapState.value.selectedDestination
    if (dest != null) {
      calculateRoute(dest, mode)
    }
  }

  private fun calculateRoute(destination: PlaceSearchResult, mode: TravelMode) {
    val origin = _mapState.value.currentLocation ?: MapNavigationEngine.DEFAULT_CITY_POINT
    if (_mapState.value.currentLocation == null) {
      showMessage("Chưa có tín hiệu GPS — tạm tính đường từ trung tâm TP.HCM.")
    }
    viewModelScope.launch {
      _mapState.update { it.copy(isRouting = true, errorMessage = null) }
      val res = navEngine.fetchRoute(origin, destination, mode)
      res.onSuccess { route ->
        val firstDist = route.steps.firstOrNull()?.distanceMeters ?: route.totalDistanceMeters
        _mapState.update {
          it.copy(
            isRouting = false,
            activeRoute = route,
            currentStepIndex = 0,
            distanceToNextStepMeters = firstDist,
          )
        }
        if (_mapState.value.isGuiding && _mapState.value.mirrorToWatchEnabled) {
          route.steps.firstOrNull()?.let { step ->
            navEngine.postWatchTurnNotification(step, firstDist, route.destinationLabel)
          }
        }
      }.onFailure { err ->
        _mapState.update {
          it.copy(isRouting = false, errorMessage = err.message ?: "Không tính được đường đi.")
        }
      }
    }
  }

  fun toggleGuidance() {
    val state = _mapState.value
    val route = state.activeRoute ?: return
    if (state.isGuiding) {
      navEngine.stopLocationUpdates()
      navEngine.clearWatchTurnNotification()
      _mapState.update { it.copy(isGuiding = false) }
      showMessage("Đã dừng dẫn đường.")
    } else {
      _mapState.update { it.copy(isGuiding = true, currentStepIndex = 0) }
      if (navEngine.hasLocationPermission()) {
        navEngine.startLocationUpdates(::onLiveLocationUpdate)
      }
      val step = route.steps.firstOrNull()
      if (step != null && state.mirrorToWatchEnabled) {
        navEngine.postWatchTurnNotification(step, step.distanceMeters, route.destinationLabel)
      }
      showMessage("Đang dẫn đường tới ${route.destinationLabel} (đã sẵn sàng đẩy gợi ý sang GT2).")
    }
  }

  fun setMirrorNavToWatch(enabled: Boolean) {
    _mapState.update { it.copy(mirrorToWatchEnabled = enabled) }
    if (!enabled) {
      navEngine.clearWatchTurnNotification()
    } else {
      val st = _mapState.value
      val step = st.activeRoute?.steps?.getOrNull(st.currentStepIndex)
      if (st.isGuiding && step != null) {
        navEngine.postWatchTurnNotification(step, st.distanceToNextStepMeters, st.activeRoute.destinationLabel)
      }
    }
  }

  fun clearRoute() {
    navEngine.stopLocationUpdates()
    navEngine.clearWatchTurnNotification()
    _mapState.update {
      it.copy(
        searchQuery = "",
        searchResults = emptyList(),
        selectedDestination = null,
        activeRoute = null,
        isGuiding = false,
        currentStepIndex = 0,
        distanceToNextStepMeters = 0.0,
        errorMessage = null,
      )
    }
  }

  fun openExternalMaps() {
    val dest = _mapState.value.selectedDestination ?: _mapState.value.activeRoute?.let {
      PlaceSearchResult(it.destinationLabel, it.destinationLabel, it.destination)
    } ?: return
    val ok = navEngine.openExternalGoogleMaps(dest.point, dest.shortName, _mapState.value.travelMode)
    if (!ok) {
      showMessage("Không tìm thấy ứng dụng bản đồ ngoài trên thiết bị.")
    }
  }

  private fun onLiveLocationUpdate(point: LatLngPoint) {
    val state = _mapState.value
    val route = state.activeRoute
    if (route == null || !state.isGuiding || route.steps.isEmpty()) {
      _mapState.update { it.copy(currentLocation = point) }
      return
    }

    var idx = state.currentStepIndex.coerceIn(0, route.steps.lastIndex)
    var nextStep = route.steps[idx]
    var distToNext = MapNavigationEngine.distanceMeters(point, nextStep.location)

    // Advance automatically when user gets within 30m of a maneuver node
    if (idx < route.steps.lastIndex) {
      val followingStep = route.steps[idx + 1]
      val distToFollowing = MapNavigationEngine.distanceMeters(point, followingStep.location)
      if (distToFollowing < 30.0) {
        idx += 1
        nextStep = followingStep
        distToNext = distToFollowing
      } else {
        distToNext = distToFollowing
      }
    }

    _mapState.update {
      it.copy(
        currentLocation = point,
        currentStepIndex = idx,
        distanceToNextStepMeters = distToNext,
      )
    }
    if (state.mirrorToWatchEnabled) {
      navEngine.postWatchTurnNotification(nextStep, distToNext, route.destinationLabel)
    }
  }

  // --- Diagnostic Suite A..G ---

  fun runAllDiagnostics() {
    viewModelScope.launch {
      runTestA_BluetoothHfp()
      delay(250)
      runTestB_TelecomCapability()
      delay(250)
      runTestG_ZaloMessengerAudit()
      showMessage("Đã hoàn tất kiểm tra A, B, G. Bấm riêng C, D, E để kiểm thử micro/loa thực tế và F để đổ chuông Telecom.")
    }
  }

  fun runTest(code: String) {
    when (code) {
      "A" -> runTestA_BluetoothHfp()
      "B" -> runTestB_TelecomCapability()
      "C" -> toggleLoopbackTestC()
      "D" -> toggleMicTestD()
      "E" -> runSpeakerTestE()
      "F" -> launchTelecomTestCall(callSession.value.platform, callSession.value.callerName)
      "G" -> runTestG_ZaloMessengerAudit()
    }
  }

  private fun runTestA_BluetoothHfp() {
    val snap = bluetoothManager.refreshSnapshot()
    val (status, detail) = when {
      !snap.hasBluetoothHardware -> DiagnosticStatus.FAIL to "Không phát hiện phần cứng BluetoothAdapter (thường gặp trên trình giả lập)."
      !snap.hasConnectPermission -> DiagnosticStatus.FAIL to "Thiếu quyền BLUETOOTH_CONNECT. Vào tab Cài đặt để cấp quyền."
      !snap.isBluetoothEnabled -> DiagnosticStatus.FAIL to "Bluetooth trên điện thoại đang tắt."
      snap.connectedHfpDevices.any { it.isLikelyHuaweiWatch } -> {
        val watch = snap.connectedHfpDevices.first { it.isLikelyHuaweiWatch }
        DiagnosticStatus.PASS to "Đã kết nối HFP với ${watch.name} (${watch.address}). Sẵn sàng định tuyến âm thanh thoại."
      }
      snap.connectedHfpDevices.isNotEmpty() -> {
        val dev = snap.connectedHfpDevices.first()
        DiagnosticStatus.PARTIAL to "HFP đang kết nối với ${dev.name}, chưa xác nhận tên Huawei Watch GT2."
      }
      snap.detectedWatch != null -> DiagnosticStatus.PARTIAL to "Đã ghép đôi ${snap.detectedWatch.name} nhưng HFP chưa kết nối (kiểm tra công tắc 'Âm thanh cuộc gọi')."
      else -> DiagnosticStatus.FAIL to "Chưa có thiết bị HFP nào kết nối. Đã ghép đôi ${snap.bondedDevices.size} thiết bị Bluetooth."
    }
    updateAndLog("A", "Kết nối Bluetooth HFP", status, detail)
  }

  private fun runTestB_TelecomCapability() {
    val (ok, msg) = WatchCallBridgeController.ensurePhoneAccountRegistered(appContext)
    val apiNote = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      "Android ${Build.VERSION.RELEASE} (hỗ trợ setCommunicationDevice)."
    } else {
      "Android ${Build.VERSION.RELEASE} (dùng nhánh tương thích startBluetoothSco)."
    }
    val status = if (ok) DiagnosticStatus.PASS else DiagnosticStatus.FAIL
    updateAndLog("B", "Khả năng VoIP Telecom", status, "$msg $apiNote")
  }

  fun toggleLoopbackTestC() {
    if (audioState.value.isLoopbackRunning) {
      audioEngine.stopLoopback()
      updateAndLog("C", "Âm thanh hai chiều (Loopback)", DiagnosticStatus.PARTIAL, "Đã dừng vòng lặp. Ghi nhận mức đỉnh micro: ${"%.1f".format(audioState.value.peakDbFs)} dBFS.")
      return
    }
    val (routed, routeMsg) = audioEngine.routeToBluetoothHfp()
    if (!audioEngine.hasRecordAudioPermission()) {
      updateAndLog("C", "Âm thanh hai chiều (Loopback)", DiagnosticStatus.FAIL, "Cần cấp quyền RECORD_AUDIO để thu và phát vòng lặp hai chiều.")
      showMessage("Hãy cấp quyền Micro trong tab Cài đặt.")
      return
    }
    updateDiagnosticItem("C", DiagnosticStatus.RUNNING, "Đang chạy vòng lặp Mic → Loa (${if (routed) "BT HFP" else "Fallback máy"})... $routeMsg")
    audioEngine.toggleTwoWayLoopback { ok, msg ->
      val st = if (ok && routed) DiagnosticStatus.PASS else if (ok) DiagnosticStatus.PARTIAL else DiagnosticStatus.FAIL
      updateAndLog("C", "Âm thanh hai chiều (Loopback)", st, "$msg ($routeMsg)")
    }
  }

  fun toggleMicTestD() {
    if (audioState.value.isMicTestRunning) {
      val peak = audioEngine.stopMicTest()
      val isBt = audioState.value.isBluetoothRouteActive
      val status = when {
        peak > -42f && isBt -> DiagnosticStatus.PASS
        peak > -45f -> DiagnosticStatus.PARTIAL
        else -> DiagnosticStatus.FAIL
      }
      val note = "Mức đỉnh ghi nhận: ${"%.1f".format(peak)} dBFS (tuyến: ${audioState.value.activeDeviceLabel})."
      updateAndLog("D", "Micro đồng hồ / thoại", status, note)
      return
    }
    if (!audioEngine.hasRecordAudioPermission()) {
      updateAndLog("D", "Micro đồng hồ / thoại", DiagnosticStatus.FAIL, "Thiếu quyền RECORD_AUDIO.")
      showMessage("Hãy cấp quyền Micro trong tab Cài đặt.")
      return
    }
    audioEngine.routeToBluetoothHfp()
    updateDiagnosticItem("D", DiagnosticStatus.RUNNING, "Hãy nói thử vào micro Huawei GT2 trong vài giây rồi bấm Dừng để chấm điểm dBFS.")
    audioEngine.startMicLevelTest { ok, msg, peak ->
      if (!ok) {
        updateAndLog("D", "Micro đồng hồ / thoại", DiagnosticStatus.FAIL, "$msg (peak: ${"%.1f".format(peak)} dBFS)")
      }
    }
  }

  fun runSpeakerTestE() {
    val (routed, routeMsg) = audioEngine.routeToBluetoothHfp()
    updateDiagnosticItem("E", DiagnosticStatus.RUNNING, "Đang phát chuỗi âm C5-E5-G5 qua ${if (routed) "Bluetooth HFP" else "loa máy"}...")
    audioEngine.startSpeakerToneTest { ok, msg ->
      val st = when {
        ok && routed -> DiagnosticStatus.PASS
        ok -> DiagnosticStatus.PARTIAL
        else -> DiagnosticStatus.FAIL
      }
      updateAndLog("E", "Loa đồng hồ / thoại", st, "$msg $routeMsg")
    }
  }

  fun runTestG_ZaloMessengerAudit() {
    val snap = bluetoothManager.refreshSnapshot()
    val zalo = snap.installedApps.firstOrNull { it.packageName == CallPlatform.ZALO.packageName }
    val msg = snap.installedApps.firstOrNull { it.packageName == CallPlatform.MESSENGER.packageName }
    val health = snap.installedApps.firstOrNull { it.packageName == BluetoothHfpManager.HUAWEI_HEALTH_PACKAGE }
    val notifOn = VoipCallNotificationListenerService.isEnabled(appContext)
    val detail = buildString {
      append("Truy cập thông báo: ${if (notifOn) "ĐÃ BẬT" else "CHƯA BẬT"}. ")
      append("Zalo: ${if (zalo?.isInstalled == true) "Đã cài (${zalo.versionName ?: "?"})" else "Chưa cài"}. ")
      append("Messenger: ${if (msg?.isInstalled == true) "Đã cài (${msg.versionName ?: "?"})" else "Chưa cài"}. ")
      append("Huawei Health: ${if (health?.isInstalled == true) "Đã cài (${health.versionName ?: "?"})" else "Chưa cài"}.")
    }
    updateAndLog(
      "G",
      "Tương thích Zalo & Messenger",
      if (notifOn) DiagnosticStatus.PASS else DiagnosticStatus.PARTIAL,
      detail,
    )
  }

  // --- Audio controls ---

  fun routeAudioToBluetooth() {
    val (_, msg) = audioEngine.routeToBluetoothHfp()
    WatchCallBridgeController.updateRouteLabel(audioState.value.activeDeviceLabel)
    showMessage(msg)
    viewModelScope.launch {
      repository.record("AUDIO", "Chuyển luồng Bluetooth HFP", "INFO", msg)
    }
  }

  fun selectAudioEndpoint(endpointId: Int) {
    val ok = audioEngine.selectEndpoint(endpointId)
    WatchCallBridgeController.updateRouteLabel(audioState.value.activeDeviceLabel)
    showMessage(if (ok) "Đã chuyển thiết bị âm thanh thoại." else "Không thể chuyển sang thiết bị này.")
  }

  // --- Watch Call UI & Real Telecom Trigger ---

  fun updateCallDraft(callerName: String, platform: CallPlatform, avatarUri: String? = callSession.value.avatarUriString) {
    WatchCallBridgeController.updateCaller(callerName, platform, avatarUri)
  }

  fun setFallbackMode(enabled: Boolean) {
    WatchCallBridgeController.setFallbackMode(enabled)
  }

  fun launchTelecomTestCall(platform: CallPlatform, callerName: String) {
    audioEngine.routeToBluetoothHfp()
    val (_, msg) = WatchCallBridgeController.triggerRealIncomingTestCall(
      context = appContext,
      platform = platform,
      callerName = callerName,
      avatarUri = callSession.value.avatarUriString,
    )
    showMessage(msg)
  }

  fun startUiPreview(platform: CallPlatform, callerName: String, fallbackMode: Boolean) {
    WatchCallBridgeController.startPreviewCall(
      platform = platform,
      callerName = callerName,
      fallbackMode = fallbackMode,
      avatarUri = callSession.value.avatarUriString,
    )
  }

  fun answerCall() {
    audioEngine.routeToBluetoothHfp()
    WatchCallBridgeController.answerFromPhoneUi()
    WatchCallBridgeController.updateRouteLabel(audioState.value.activeDeviceLabel)
  }

  fun rejectCall() {
    WatchCallBridgeController.rejectFromPhoneUi(appContext)
    audioEngine.clearBluetoothRoute()
  }

  fun endCall() {
    WatchCallBridgeController.endFromPhoneUi(appContext)
    audioEngine.clearBluetoothRoute()
  }

  fun toggleMute() {
    val next = !callSession.value.isMuted
    audioEngine.setMicrophoneMuted(next)
    WatchCallBridgeController.toggleMute(next)
  }

  fun resetCallPreview() {
    WatchCallBridgeController.resetToIdle()
  }

  fun clearLogs() {
    viewModelScope.launch {
      repository.clearAll()
      showMessage("Đã xóa lịch sử nhật ký kiểm thử.")
    }
  }

  // --- Sideload Messages, RemoteInput & TECNO HiOS Recovery ---

  fun sendQuickReply(notificationKey: String, replyText: String) {
    val (ok, msg) = MessageNotificationHub.sendRemoteReply(appContext, notificationKey, replyText)
    showMessage(msg)
    viewModelScope.launch {
      repository.record("REPLY", "Trả lời nhanh RemoteInput", if (ok) "PASS" else "WARN", msg)
    }
  }

  fun clearMessages() {
    viewModelScope.launch {
      repository.clearMessages()
      showMessage("Đã xóa lịch sử tin nhắn đã bắt.")
    }
  }

  fun rebindNotificationListener() {
    if (!VoipCallNotificationListenerService.isEnabled(appContext)) {
      showMessage("Hãy bật quyền Truy cập thông báo trước khi kết nối lại dịch vụ.")
      return
    }
    VoipCallNotificationListenerService.requestRebindSafely(appContext)
    refreshPermissions()
    showMessage("Đã yêu cầu Android kết nối lại dịch vụ đọc thông báo.")
  }

  fun toggleBridgeService() {
    if (isBridgeServiceRunning.value) {
      BeoiBridgeForegroundService.stop(appContext)
      showMessage("Đã dừng dịch vụ nền giám sát HFP.")
    } else {
      val started = BeoiBridgeForegroundService.start(appContext)
      showMessage(
        if (started) "Đã bật dịch vụ nền giám sát Bluetooth HFP & Zalo/Messenger."
        else "Không khởi động được dịch vụ nền (kiểm tra quyền Thông báo / Pin nền)."
      )
    }
  }

  fun openBatteryOptimizationSettings() {
    val opened = runCatching {
      val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
      appContext.startActivity(intent)
      true
    }.getOrDefault(false)
    if (!opened) {
      showMessage("Hãy mở Cài đặt → Pin → Bỏ tối ưu pin cho Call GT2.")
    }
  }

  // --- System Intents ---

  fun openNotificationListenerSettings() {
    if (!VoipCallNotificationListenerService.openSettings(appContext)) {
      showMessage("Không thể mở cài đặt Truy cập thông báo trên thiết bị này.")
    }
  }

  fun openBluetoothSettings() {
    if (!bluetoothManager.openBluetoothSettings()) {
      showMessage("Không thể mở cài đặt Bluetooth trên thiết bị này.")
    }
  }

  fun openSoundSettings() {
    if (!bluetoothManager.openSoundSettings()) {
      showMessage("Không thể mở cài đặt âm thanh.")
    }
  }

  fun openApp(packageName: String, appLabel: String) {
    if (!bluetoothManager.launchApp(packageName)) {
      if (!bluetoothManager.openAppDetails(packageName)) {
        showMessage("Không tìm thấy ứng dụng $appLabel trên máy.")
      }
    }
  }

  private fun updateAndLog(code: String, title: String, status: DiagnosticStatus, detail: String) {
    updateDiagnosticItem(code, status, detail)
    viewModelScope.launch {
      repository.record(code, title, status.name, detail)
    }
  }

  private fun updateDiagnosticItem(code: String, status: DiagnosticStatus, detail: String) {
    val now = System.currentTimeMillis()
    _diagnostics.update { list ->
      list.map {
        if (it.code == code) it.copy(status = status, detail = detail, lastRunAt = now) else it
      }
    }
  }

  override fun onCleared() {
    super.onCleared()
    bluetoothManager.stop()
    audioEngine.stop()
    navEngine.stopLocationUpdates()
    navEngine.clearWatchTurnNotification()
    WatchCallBridgeController.clearNotification(appContext)
  }

  private fun initialDiagnostics(): List<DiagnosticTestItem> = listOf(
    DiagnosticTestItem(
      code = "A",
      title = "Kết nối Bluetooth HFP",
      subtitle = "Kiểm tra BluetoothHeadset proxy, thiết bị đã ghép đôi & nhận diện Huawei Watch GT2.",
    ),
    DiagnosticTestItem(
      code = "B",
      title = "Khả năng nhận cuộc gọi VoIP (Telecom)",
      subtitle = "Đăng ký PhoneAccount tự quản lý (CAPABILITY_SELF_MANAGED) và kiểm tra API định tuyến.",
    ),
    DiagnosticTestItem(
      code = "C",
      title = "Đường truyền âm thanh hai chiều",
      subtitle = "Vòng lặp thời gian thực Mic → trễ chống hú ~200ms → Loa qua Bluetooth SCO/HFP.",
    ),
    DiagnosticTestItem(
      code = "D",
      title = "Micro đồng hồ (dBFS Meter)",
      subtitle = "Thu âm thực tế từ VOICE_COMMUNICATION và hiển thị mức RMS / Peak dBFS.",
    ),
    DiagnosticTestItem(
      code = "E",
      title = "Loa đồng hồ (Chime Test)",
      subtitle = "Phát chuỗi âm thoại 523Hz–784Hz (USAGE_VOICE_COMMUNICATION) qua thiết bị đang chọn.",
    ),
    DiagnosticTestItem(
      code = "F",
      title = "Nhận & kết thúc cuộc gọi Telecom",
      subtitle = "Đổ chuông cuộc gọi kiểm thử thật và ghi nhận callback onAnswer/onReject/onDisconnect.",
    ),
    DiagnosticTestItem(
      code = "G",
      title = "Đánh giá Zalo & Messenger",
      subtitle = "Kiểm tra quyền Truy cập thông báo, gói ứng dụng (Zalo, Messenger, Huawei Health).",
    ),
  )

  companion object {
    const val NOTIFICATION_LISTENER_KEY = "SPECIAL_NOTIFICATION_LISTENER"
  }
}
