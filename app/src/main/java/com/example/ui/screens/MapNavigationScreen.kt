package com.example.ui.screens

import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.DirectionsBike
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Straight
import androidx.compose.material.icons.filled.TurnLeft
import androidx.compose.material.icons.filled.TurnRight
import androidx.compose.material.icons.filled.TurnSlightLeft
import androidx.compose.material.icons.filled.TurnSlightRight
import androidx.compose.material.icons.filled.UTurnLeft
import androidx.compose.material.icons.filled.Watch
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.navigation.MapNavigationEngine
import com.example.navigation.MapNavigationUiState
import com.example.navigation.PlaceSearchResult
import com.example.navigation.RouteStep
import com.example.navigation.TravelMode
import com.example.ui.components.StatusPill
import com.example.ui.components.TitaniumPanel
import com.example.ui.theme.CyanPulse
import com.example.ui.theme.ObsidianCanvas
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusAmberBg
import com.example.ui.theme.StatusCrimson
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.StatusEmeraldBg
import com.example.ui.theme.TitaniumBorder
import com.example.ui.theme.TitaniumCard
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline

@Composable
fun MapNavigationScreen(
  state: MapNavigationUiState,
  onQueryChange: (String) -> Unit,
  onSearch: () -> Unit,
  onSelectPlace: (PlaceSearchResult) -> Unit,
  onSelectMode: (TravelMode) -> Unit,
  onToggleGuidance: () -> Unit,
  onToggleMirrorToWatch: (Boolean) -> Unit,
  onClearRoute: () -> Unit,
  onRequestLocationPermission: () -> Unit,
  onOpenExternalMaps: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current

  // Configure osmdroid user agent & cache once
  remember {
    Configuration.getInstance().userAgentValue = context.packageName
    Configuration.getInstance().osmdroidBasePath = context.cacheDir
    Configuration.getInstance().osmdroidTileCache = context.cacheDir.resolve("osmdroid")
    true
  }

  val mapView = remember {
    MapView(context).apply {
      setTileSource(TileSourceFactory.MAPNIK)
      setMultiTouchControls(true)
      controller.setZoom(14.0)
      val start = state.currentLocation ?: MapNavigationEngine.DEFAULT_CITY_POINT
      controller.setCenter(GeoPoint(start.latitude, start.longitude))
      // Apply AMOLED dark titanium color filter over OSM tiles
      val matrix = ColorMatrix(
        floatArrayOf(
          -0.85f, 0f, 0f, 0f, 220f,
          0f, -0.82f, 0f, 0f, 225f,
          0f, 0f, -0.75f, 0f, 232f,
          0f, 0f, 0f, 1f, 0f,
        )
      )
      overlayManager.tilesOverlay.setColorFilter(ColorMatrixColorFilter(matrix))
    }
  }

  DisposableEffect(lifecycleOwner, mapView) {
    val observer = LifecycleEventObserver { _, event ->
      when (event) {
        Lifecycle.Event.ON_RESUME -> mapView.onResume()
        Lifecycle.Event.ON_PAUSE -> mapView.onPause()
        else -> Unit
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(observer)
      mapView.onDetach()
    }
  }

  Box(
    modifier = modifier.fillMaxSize(),
    contentAlignment = Alignment.TopCenter,
  ) {
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 760.dp),
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Chỉ dẫn đường bản đồ",
              style = MaterialTheme.typography.headlineSmall,
              color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
              text = "OpenStreetMap + OSRM miễn phí, đẩy gợi ý rẽ đường lên Watch GT2.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          if (state.hasLocationPermission) {
            StatusPill("GPS SẴN SÀNG", StatusEmerald, StatusEmeraldBg)
          }
        }
      }

      // Location permission banner if not granted
      if (!state.hasLocationPermission) {
        item {
          TitaniumPanel(borderColor = StatusAmber.copy(alpha = 0.5f), containerColor = StatusAmberBg.copy(alpha = 0.45f)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                Text("Cần quyền vị trí GPS", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                Text(
                  "Cấp quyền vị trí khi dùng app để định vị và tự chuyển bước chỉ đường.",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Button(
                onClick = onRequestLocationPermission,
                modifier = Modifier.testTag("grant_location_button"),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = CyanPulse, contentColor = Color(0xFF002320)),
              ) {
                Text("Cấp GPS")
              }
            }
          }
        }
      }

      // Search box + travel modes
      item {
        TitaniumPanel {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedTextField(
              value = state.searchQuery,
              onValueChange = onQueryChange,
              placeholder = { Text("Nhập điểm đến (vd: Bến Thành, Hồ Gươm)") },
              singleLine = true,
              keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
              keyboardActions = KeyboardActions(onSearch = { onSearch() }),
              trailingIcon = {
                if (state.searchQuery.isNotEmpty()) {
                  IconButton(onClick = onClearRoute, modifier = Modifier.testTag("clear_map_search_button")) {
                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.cd_clear_route))
                  }
                }
              },
              shape = RoundedCornerShape(14.dp),
              colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = CyanPulse,
                unfocusedBorderColor = TitaniumBorder,
              ),
              modifier = Modifier.weight(1f).testTag("map_search_input"),
            )
            Button(
              onClick = onSearch,
              enabled = !state.isSearching,
              modifier = Modifier.height(52.dp).testTag("map_search_button"),
              shape = RoundedCornerShape(14.dp),
              colors = ButtonDefaults.buttonColors(containerColor = CyanPulse, contentColor = Color(0xFF002320)),
              contentPadding = PaddingValues(horizontal = 14.dp),
            ) {
              if (state.isSearching) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color(0xFF002320))
              } else {
                Icon(Icons.Filled.Search, contentDescription = stringResource(R.string.cd_search_place))
              }
            }
          }

          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TravelMode.entries.forEach { mode ->
              val icon = when (mode) {
                TravelMode.DRIVING -> Icons.Filled.DirectionsCar
                TravelMode.CYCLING -> Icons.AutoMirrored.Filled.DirectionsBike
                TravelMode.WALKING -> Icons.AutoMirrored.Filled.DirectionsWalk
              }
              FilterChip(
                selected = state.travelMode == mode,
                onClick = { onSelectMode(mode) },
                leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp)) },
                label = { Text(mode.label) },
                modifier = Modifier.testTag("travel_mode_${mode.name.lowercase()}"),
              )
            }
          }

          if (state.errorMessage != null) {
            Text(
              text = state.errorMessage,
              style = MaterialTheme.typography.bodySmall,
              color = StatusCrimson,
            )
          }
        }
      }

      // Search suggestions dropdown
      if (state.searchResults.isNotEmpty()) {
        item {
          TitaniumPanel(borderColor = CyanPulse.copy(alpha = 0.45f)) {
            Text("Chọn điểm đến:", style = MaterialTheme.typography.labelLarge, color = CyanPulse)
            state.searchResults.forEachIndexed { idx, place ->
              Surface(
                modifier = Modifier
                  .fillMaxWidth()
                  .clickable { onSelectPlace(place) }
                  .testTag("place_result_$idx"),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
              ) {
                Row(
                  modifier = Modifier.padding(12.dp),
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Icon(Icons.Filled.Place, contentDescription = null, tint = CyanPulse, modifier = Modifier.size(20.dp))
                  Column(modifier = Modifier.weight(1f)) {
                    Text(place.shortName, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                    Text(
                      place.displayName,
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                      maxLines = 2,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                }
              }
            }
          }
        }
      }

      // Interactive OpenStreetMap card
      item {
        Surface(
          modifier = Modifier
            .fillMaxWidth()
            .height(290.dp),
          shape = RoundedCornerShape(22.dp),
          border = BorderStroke(1.dp, CyanPulse.copy(alpha = 0.35f)),
          color = ObsidianCanvas,
        ) {
          Box(modifier = Modifier.fillMaxSize()) {
            AndroidView(
              factory = { mapView },
              modifier = Modifier.fillMaxSize(),
              update = { view ->
                view.overlays.removeAll { it is Polyline || it is Marker }

                val route = state.activeRoute
                if (route != null && route.polyline.isNotEmpty()) {
                  val pts = route.polyline.map { GeoPoint(it.latitude, it.longitude) }
                  val line = Polyline().apply {
                    setPoints(pts)
                    outlinePaint.color = CyanPulse.toArgb()
                    outlinePaint.strokeWidth = 10f
                  }
                  view.overlays.add(line)

                  val destMarker = Marker(view).apply {
                    position = GeoPoint(route.destination.latitude, route.destination.longitude)
                    title = route.destinationLabel
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                  }
                  view.overlays.add(destMarker)

                  if (!state.isGuiding && pts.size >= 2) {
                    val box = BoundingBox.fromGeoPoints(pts)
                    runCatching { view.zoomToBoundingBox(box, true, 90) }
                  }
                }

                state.currentLocation?.let { loc ->
                  val userGeo = GeoPoint(loc.latitude, loc.longitude)
                  val userMarker = Marker(view).apply {
                    position = userGeo
                    title = "Vị trí của bạn"
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                  }
                  view.overlays.add(userMarker)
                  if (state.isGuiding) {
                    view.controller.animateTo(userGeo)
                  }
                }

                view.invalidate()
              },
            )

            // Recenter button
            Surface(
              modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(12.dp)
                .size(48.dp)
                .clip(CircleShape)
                .clickable {
                  val target = state.currentLocation ?: MapNavigationEngine.DEFAULT_CITY_POINT
                  mapView.controller.animateTo(GeoPoint(target.latitude, target.longitude))
                  mapView.controller.setZoom(15.5)
                }
                .testTag("recenter_map_button"),
              shape = CircleShape,
              color = TitaniumCard.copy(alpha = 0.92f),
              border = BorderStroke(1.dp, CyanPulse.copy(alpha = 0.55f)),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = Icons.Filled.MyLocation,
                  contentDescription = stringResource(R.string.cd_recenter_map),
                  tint = CyanPulse,
                  modifier = Modifier.size(22.dp),
                )
              }
            }

            if (state.isRouting) {
              Box(
                modifier = Modifier
                  .fillMaxSize()
                  .background(ObsidianCanvas.copy(alpha = 0.55f)),
                contentAlignment = Alignment.Center,
              ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                  CircularProgressIndicator(color = CyanPulse)
                  Text("Đang tìm đường tối ưu...", style = MaterialTheme.typography.titleSmall, color = Color.White)
                }
              }
            }
          }
        }
      }

      // Active Route & Watch GT2 Turn Cue
      val activeRoute = state.activeRoute
      if (activeRoute != null) {
        val activeStep = activeRoute.steps.getOrNull(state.currentStepIndex)
        item {
          TitaniumPanel(borderColor = if (state.isGuiding) StatusEmerald.copy(alpha = 0.65f) else CyanPulse.copy(alpha = 0.5f)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column {
                Text(
                  text = activeRoute.destinationLabel,
                  style = MaterialTheme.typography.titleLarge,
                  color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                  text = "${MapNavigationEngine.formatDistance(activeRoute.totalDistanceMeters)} · ${MapNavigationEngine.formatEta(activeRoute.totalDurationSeconds)} · ${activeRoute.mode.label}",
                  style = MaterialTheme.typography.labelMedium,
                  color = CyanPulse,
                )
              }
              StatusPill(
                text = if (state.isGuiding) "ĐANG DẪN" else "SẴN SÀNG",
                foreground = if (state.isGuiding) StatusEmerald else CyanPulse,
                background = if (state.isGuiding) StatusEmeraldBg else Color(0xFF072D30),
              )
            }

            if (activeStep != null) {
              Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFF0A1622),
                border = BorderStroke(1.dp, CyanPulse.copy(alpha = 0.35f)),
              ) {
                Row(
                  modifier = Modifier.padding(14.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                  Box(
                    modifier = Modifier
                      .size(48.dp)
                      .clip(CircleShape)
                      .background(CyanPulse.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                  ) {
                    Icon(
                      imageVector = maneuverIcon(activeStep.maneuverType, activeStep.modifier),
                      contentDescription = activeStep.instruction,
                      tint = CyanPulse,
                      modifier = Modifier.size(28.dp),
                    )
                  }
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = MapNavigationEngine.formatDistance(state.distanceToNextStepMeters),
                      style = MaterialTheme.typography.titleLarge,
                      fontWeight = FontWeight.Bold,
                      color = Color.White,
                    )
                    Text(
                      text = activeStep.instruction,
                      style = MaterialTheme.typography.bodyMedium,
                      color = Color(0xFFD5E2F2),
                    )
                  }
                }
              }
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f),
              ) {
                Icon(Icons.Filled.Watch, contentDescription = null, tint = CyanPulse, modifier = Modifier.size(18.dp))
                Text(
                  text = "Đẩy chỉ dẫn từng bước lên GT2",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurface,
                )
              }
              Switch(
                checked = state.mirrorToWatchEnabled,
                onCheckedChange = onToggleMirrorToWatch,
                modifier = Modifier.testTag("mirror_nav_watch_switch"),
              )
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Button(
                onClick = onToggleGuidance,
                modifier = Modifier.weight(1f).testTag("toggle_guidance_button"),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                  containerColor = if (state.isGuiding) StatusCrimson else StatusEmerald,
                  contentColor = if (state.isGuiding) Color.White else Color(0xFF002418),
                ),
              ) {
                Icon(Icons.Filled.Navigation, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(6.dp))
                Text(if (state.isGuiding) "Dừng" else "Bắt đầu")
              }
              OutlinedButton(
                onClick = onOpenExternalMaps,
                modifier = Modifier.weight(1f).testTag("open_google_maps_button"),
                shape = RoundedCornerShape(12.dp),
              ) {
                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.size(6.dp))
                Text("Google Maps")
              }
            }
          }
        }

        // Step-by-step turn list
        item {
          Text(
            text = "Chi tiết lộ trình (${activeRoute.steps.size} bước)",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
          )
        }
        itemsIndexed(activeRoute.steps) { index, step ->
          StepRowCard(step = step, isActive = index == state.currentStepIndex && state.isGuiding)
        }
      }

      item { Spacer(Modifier.height(12.dp)) }
    }
  }
}

@Composable
private fun StepRowCard(step: RouteStep, isActive: Boolean) {
  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(14.dp),
    color = if (isActive) CyanPulse.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainer,
    border = BorderStroke(1.dp, if (isActive) CyanPulse else TitaniumBorder),
  ) {
    Row(
      modifier = Modifier.padding(12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Icon(
        imageVector = maneuverIcon(step.maneuverType, step.modifier),
        contentDescription = null,
        tint = if (isActive) CyanPulse else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(22.dp),
      )
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = step.instruction,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = MapNavigationEngine.formatDistance(step.distanceMeters),
          style = MaterialTheme.typography.labelSmall,
          color = CyanPulse,
        )
      }
    }
  }
}

private fun maneuverIcon(type: String, modifier: String?): ImageVector {
  if (type == "arrive") return Icons.Filled.Flag
  return when (modifier) {
    "left", "sharp left" -> Icons.Filled.TurnLeft
    "slight left" -> Icons.Filled.TurnSlightLeft
    "right", "sharp right" -> Icons.Filled.TurnRight
    "slight right" -> Icons.Filled.TurnSlightRight
    "uturn" -> Icons.Filled.UTurnLeft
    "straight" -> Icons.Filled.Straight
    else -> Icons.AutoMirrored.Filled.ArrowForward
  }
}
