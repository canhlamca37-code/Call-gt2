package com.example.navigation

enum class TravelMode(val osrmProfile: String, val googleMode: String, val label: String) {
  DRIVING("driving", "d", "Lái xe"),
  CYCLING("cycling", "b", "Xe đạp"),
  WALKING("walking", "w", "Đi bộ"),
}

data class LatLngPoint(
  val latitude: Double,
  val longitude: Double,
)

data class PlaceSearchResult(
  val displayName: String,
  val shortName: String,
  val point: LatLngPoint,
)

data class RouteStep(
  val instruction: String,
  val streetName: String,
  val maneuverType: String,
  val modifier: String?,
  val distanceMeters: Double,
  val durationSeconds: Double,
  val location: LatLngPoint,
)

data class NavigationRoute(
  val origin: LatLngPoint,
  val destination: LatLngPoint,
  val destinationLabel: String,
  val mode: TravelMode,
  val polyline: List<LatLngPoint>,
  val totalDistanceMeters: Double,
  val totalDurationSeconds: Double,
  val steps: List<RouteStep>,
)

data class MapNavigationUiState(
  val hasLocationPermission: Boolean = false,
  val currentLocation: LatLngPoint? = null,
  val searchQuery: String = "",
  val isSearching: Boolean = false,
  val searchResults: List<PlaceSearchResult> = emptyList(),
  val selectedDestination: PlaceSearchResult? = null,
  val travelMode: TravelMode = TravelMode.DRIVING,
  val isRouting: Boolean = false,
  val activeRoute: NavigationRoute? = null,
  val isGuiding: Boolean = false,
  val currentStepIndex: Int = 0,
  val distanceToNextStepMeters: Double = 0.0,
  val mirrorToWatchEnabled: Boolean = true,
  val errorMessage: String? = null,
)
