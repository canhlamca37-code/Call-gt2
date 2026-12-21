package com.example

import android.Manifest
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ui.MainViewModel
import com.example.ui.screens.DiagnosticsScreen
import com.example.ui.screens.MapNavigationScreen
import com.example.ui.screens.OverviewScreen
import com.example.ui.screens.ResearchScreen
import com.example.ui.screens.SetupGuideScreen
import com.example.ui.screens.WatchCallScreen
import com.example.ui.theme.BeoiWatchConnectTheme
import com.example.ui.theme.CyanPulse
import com.example.ui.theme.ObsidianCanvas
import com.example.ui.theme.TitaniumSurface

private const val ROUTE_RESEARCH = "route_research"

private enum class AppDestination(
  val route: String,
  val labelRes: Int,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
  val testTag: String,
) {
  OVERVIEW("route_overview", R.string.nav_overview, Icons.Filled.Dashboard, Icons.Outlined.Dashboard, "nav_overview"),
  CALL("route_call", R.string.nav_call, Icons.Filled.Call, Icons.Outlined.Call, "nav_call"),
  MAP("route_map", R.string.nav_map, Icons.Filled.Map, Icons.Outlined.Map, "nav_map"),
  DIAGNOSTICS("route_diagnostics", R.string.nav_diagnostics, Icons.Filled.Build, Icons.Outlined.Build, "nav_diagnostics"),
  SETUP("route_setup", R.string.nav_setup, Icons.Filled.Settings, Icons.Outlined.Settings, "nav_setup"),
}

class MainActivity : ComponentActivity() {

  private val viewModel: MainViewModel by viewModels()

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      BeoiWatchConnectTheme(darkTheme = true) {
        BeoiWatchApp(viewModel = viewModel)
      }
    }
  }

  override fun onResume() {
    super.onResume()
    viewModel.refreshAll()
  }
}

@Composable
private fun BeoiWatchApp(viewModel: MainViewModel) {
  val navController = rememberNavController()
  val backStackEntry by navController.currentBackStackEntryAsState()
  val currentRoute = backStackEntry?.destination?.route ?: AppDestination.OVERVIEW.route

  val bluetoothState by viewModel.bluetoothState.collectAsStateWithLifecycle()
  val audioState by viewModel.audioState.collectAsStateWithLifecycle()
  val callSession by viewModel.callSession.collectAsStateWithLifecycle()
  val detectedAvatar by viewModel.detectedAvatarBitmap.collectAsStateWithLifecycle()
  val isNotifListenerEnabled by viewModel.isNotifListenerEnabled.collectAsStateWithLifecycle()
  val isNotifListenerConnected by viewModel.isNotifListenerConnected.collectAsStateWithLifecycle()
  val isBatteryOptIgnored by viewModel.isBatteryOptimizedIgnored.collectAsStateWithLifecycle()
  val isBridgeServiceRunning by viewModel.isBridgeServiceRunning.collectAsStateWithLifecycle()
  val liveMessages by viewModel.liveMessages.collectAsStateWithLifecycle()
  val capturedMessages by viewModel.capturedMessages.collectAsStateWithLifecycle()
  val mapState by viewModel.mapState.collectAsStateWithLifecycle()
  val diagnostics by viewModel.diagnostics.collectAsStateWithLifecycle()
  val diagnosticLogs by viewModel.diagnosticLogs.collectAsStateWithLifecycle()
  val permissions by viewModel.permissions.collectAsStateWithLifecycle()
  val feedbackBanner by viewModel.feedbackBanner.collectAsStateWithLifecycle()

  val snackbarHostState = remember { SnackbarHostState() }

  LaunchedEffect(feedbackBanner) {
    val msg = feedbackBanner
    if (msg != null) {
      snackbarHostState.showSnackbar(msg)
      viewModel.dismissBanner()
    }
  }

  val permissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission(),
    onResult = { granted ->
      viewModel.refreshAll()
      viewModel.showMessage(if (granted) "Đã cấp quyền thành công." else "Quyền chưa được cấp — một số tính năng sẽ bị hạn chế.")
    },
  )

  val locationLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestMultiplePermissions(),
    onResult = { result ->
      val granted = result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
        result[Manifest.permission.ACCESS_COARSE_LOCATION] == true
      viewModel.refreshAll()
      viewModel.showMessage(if (granted) "Đã bật định vị GPS cho bản đồ." else "Chưa có quyền GPS — bản đồ sẽ dùng tọa độ mặc định.")
    },
  )

  val navigateTo: (AppDestination) -> Unit = { dest ->
    navController.navigate(dest.route) {
      popUpTo(navController.graph.findStartDestination().id) { saveState = true }
      launchSingleTop = true
      restoreState = true
    }
  }

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val useRail = maxWidth >= 600.dp

    Scaffold(
      modifier = Modifier.fillMaxSize(),
      containerColor = ObsidianCanvas,
      contentWindowInsets = WindowInsets.safeDrawing,
      snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
      bottomBar = {
        if (!useRail) {
          NavigationBar(
            containerColor = TitaniumSurface,
            tonalElevation = 0.dp,
          ) {
            AppDestination.entries.forEach { dest ->
              val selected = currentRoute == dest.route
              NavigationBarItem(
                selected = selected,
                onClick = { navigateTo(dest) },
                icon = {
                  Icon(
                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                    contentDescription = stringResource(dest.labelRes),
                  )
                },
                label = {
                  Text(
                    text = stringResource(dest.labelRes),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelSmall,
                  )
                },
                colors = NavigationBarItemDefaults.colors(
                  selectedIconColor = Color(0xFF002320),
                  selectedTextColor = CyanPulse,
                  indicatorColor = CyanPulse,
                  unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                  unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
                modifier = Modifier.testTag(dest.testTag),
              )
            }
          }
        }
      },
    ) { innerPadding ->
      Row(
        modifier = Modifier
          .fillMaxSize()
          .padding(innerPadding),
      ) {
        if (useRail) {
          NavigationRail(
            containerColor = TitaniumSurface,
          ) {
            AppDestination.entries.forEach { dest ->
              val selected = currentRoute == dest.route
              NavigationRailItem(
                selected = selected,
                onClick = { navigateTo(dest) },
                icon = {
                  Icon(
                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                    contentDescription = stringResource(dest.labelRes),
                  )
                },
                label = { Text(stringResource(dest.labelRes), maxLines = 1) },
                colors = NavigationRailItemDefaults.colors(
                  selectedIconColor = Color(0xFF002320),
                  selectedTextColor = CyanPulse,
                  indicatorColor = CyanPulse,
                  unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                  unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
                modifier = Modifier.testTag(dest.testTag),
              )
            }
          }
        }

        Box(modifier = Modifier.weight(1f).fillMaxSize()) {
          NavHost(
            navController = navController,
            startDestination = AppDestination.OVERVIEW.route,
          ) {
            composable(AppDestination.OVERVIEW.route) {
              OverviewScreen(
                bluetoothState = bluetoothState,
                audioState = audioState,
                callSession = callSession,
                isNotifListenerEnabled = isNotifListenerEnabled,
                isNotifListenerConnected = isNotifListenerConnected,
                onRefresh = { viewModel.refreshAll() },
                onRunDiagnostics = {
                  navigateTo(AppDestination.DIAGNOSTICS)
                  viewModel.runAllDiagnostics()
                },
                onOpenCallTab = { navigateTo(AppDestination.CALL) },
                onOpenMapTab = { navigateTo(AppDestination.MAP) },
                onOpenResearch = { navController.navigate(ROUTE_RESEARCH) },
                onOpenNotificationListenerSettings = { viewModel.openNotificationListenerSettings() },
                onOpenBluetoothSettings = { viewModel.openBluetoothSettings() },
                onOpenApp = { pkg, label -> viewModel.openApp(pkg, label) },
                onRouteBluetoothAudio = { viewModel.routeAudioToBluetooth() },
              )
            }
            composable(AppDestination.CALL.route) {
              WatchCallScreen(
                session = callSession,
                detectedAvatarBitmap = detectedAvatar,
                isNotifListenerEnabled = isNotifListenerEnabled,
                isNotifListenerConnected = isNotifListenerConnected,
                audioState = audioState,
                liveMessages = liveMessages,
                capturedMessages = capturedMessages,
                onSendReply = { key, text -> viewModel.sendQuickReply(key, text) },
                onClearMessages = { viewModel.clearMessages() },
                onOpenNotificationListenerSettings = { viewModel.openNotificationListenerSettings() },
                onUpdateCaller = { name, platform, uri -> viewModel.updateCallDraft(name, platform, uri) },
                onSetFallbackMode = { viewModel.setFallbackMode(it) },
                onTriggerRealTelecomCall = { platform, name -> viewModel.launchTelecomTestCall(platform, name) },
                onStartPreview = { platform, name, fallback -> viewModel.startUiPreview(platform, name, fallback) },
                onAnswer = { viewModel.answerCall() },
                onReject = { viewModel.rejectCall() },
                onEnd = { viewModel.endCall() },
                onToggleMute = { viewModel.toggleMute() },
                onReset = { viewModel.resetCallPreview() },
                onSelectAudioEndpoint = { viewModel.selectAudioEndpoint(it) },
              )
            }
            composable(AppDestination.MAP.route) {
              MapNavigationScreen(
                state = mapState,
                onQueryChange = { viewModel.updateSearchQuery(it) },
                onSearch = { viewModel.searchPlaces() },
                onSelectPlace = { viewModel.selectDestinationAndRoute(it) },
                onSelectMode = { viewModel.selectTravelMode(it) },
                onToggleGuidance = { viewModel.toggleGuidance() },
                onToggleMirrorToWatch = { viewModel.setMirrorNavToWatch(it) },
                onClearRoute = { viewModel.clearRoute() },
                onRequestLocationPermission = {
                  locationLauncher.launch(
                    arrayOf(
                      Manifest.permission.ACCESS_FINE_LOCATION,
                      Manifest.permission.ACCESS_COARSE_LOCATION,
                    )
                  )
                },
                onOpenExternalMaps = { viewModel.openExternalMaps() },
              )
            }
            composable(AppDestination.DIAGNOSTICS.route) {
              val zaloCount = capturedMessages.count { it.platform.contains("Zalo", ignoreCase = true) }
              val messengerCount = capturedMessages.count { it.platform.contains("Messenger", ignoreCase = true) }
              DiagnosticsScreen(
                diagnostics = diagnostics,
                bluetoothState = bluetoothState,
                audioState = audioState,
                isNotifListenerEnabled = isNotifListenerEnabled,
                isNotifListenerConnected = isNotifListenerConnected,
                isBatteryOptIgnored = isBatteryOptIgnored,
                capturedMessageCount = capturedMessages.size,
                zaloEventCount = zaloCount,
                messengerEventCount = messengerCount,
                logs = diagnosticLogs,
                onRunAll = { viewModel.runAllDiagnostics() },
                onRunSingleTest = { code -> viewModel.runTest(code) },
                onClearLogs = { viewModel.clearLogs() },
              )
            }
            composable(AppDestination.SETUP.route) {
              SetupGuideScreen(
                permissions = permissions,
                isNotifListenerEnabled = isNotifListenerEnabled,
                isNotifListenerConnected = isNotifListenerConnected,
                isBatteryOptIgnored = isBatteryOptIgnored,
                isBridgeServiceRunning = isBridgeServiceRunning,
                onRequestPermission = { perm -> permissionLauncher.launch(perm) },
                onOpenNotificationListenerSettings = { viewModel.openNotificationListenerSettings() },
                onRebindNotificationListener = { viewModel.rebindNotificationListener() },
                onToggleBridgeService = { viewModel.toggleBridgeService() },
                onOpenBatteryOptimizationSettings = { viewModel.openBatteryOptimizationSettings() },
                onOpenBluetoothSettings = { viewModel.openBluetoothSettings() },
                onOpenSoundSettings = { viewModel.openSoundSettings() },
                onOpenResearch = { navController.navigate(ROUTE_RESEARCH) },
                onOpenApp = { pkg, label -> viewModel.openApp(pkg, label) },
                onRefresh = { viewModel.refreshAll() },
              )
            }
            composable(ROUTE_RESEARCH) {
              ResearchScreen(onBack = { navController.popBackStack() })
            }
          }
        }
      }
    }
  }
}
