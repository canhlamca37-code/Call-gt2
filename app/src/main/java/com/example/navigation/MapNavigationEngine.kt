package com.example.navigation

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Uses native Android LocationManager (zero Google Play Services dependency)
 * plus OpenStreetMap Nominatim geocoding and OSRM turn-by-turn routing.
 */
class MapNavigationEngine(private val context: Context) {

  private val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager

  private val httpClient = OkHttpClient.Builder()
    .connectTimeout(12, TimeUnit.SECONDS)
    .readTimeout(15, TimeUnit.SECONDS)
    .build()

  private var activeListener: LocationListener? = null

  fun hasLocationPermission(): Boolean {
    val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
      PackageManager.PERMISSION_GRANTED
    val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
      PackageManager.PERMISSION_GRANTED
    return fine || coarse
  }

  @SuppressLint("MissingPermission")
  fun fetchLastLocation(onLocation: (LatLngPoint) -> Unit) {
    if (!hasLocationPermission()) return
    val lm = locationManager ?: return
    val best = listOfNotNull(
      runCatching { lm.getLastKnownLocation(LocationManager.GPS_PROVIDER) }.getOrNull(),
      runCatching { lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER) }.getOrNull(),
      runCatching { lm.getLastKnownLocation(LocationManager.PASSIVE_PROVIDER) }.getOrNull(),
    ).maxByOrNull { it.time }

    if (best != null) {
      onLocation(LatLngPoint(best.latitude, best.longitude))
    }
  }

  @SuppressLint("MissingPermission")
  fun startLocationUpdates(onLocation: (LatLngPoint) -> Unit) {
    if (!hasLocationPermission()) return
    val lm = locationManager ?: return
    stopLocationUpdates()

    val listener = object : LocationListener {
      override fun onLocationChanged(location: Location) {
        onLocation(LatLngPoint(location.latitude, location.longitude))
      }

      @Deprecated("Deprecated in Java")
      override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
      override fun onProviderEnabled(provider: String) = Unit
      override fun onProviderDisabled(provider: String) = Unit
    }
    activeListener = listener

    val providers = buildList {
      if (runCatching { lm.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false)) {
        add(LocationManager.GPS_PROVIDER)
      }
      if (runCatching { lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) }.getOrDefault(false)) {
        add(LocationManager.NETWORK_PROVIDER)
      }
    }
    providers.forEach { provider ->
      runCatching {
        lm.requestLocationUpdates(provider, 3000L, 5f, listener, Looper.getMainLooper())
      }
    }
  }

  fun stopLocationUpdates() {
    val listener = activeListener ?: return
    runCatching { locationManager?.removeUpdates(listener) }
    activeListener = null
  }

  suspend fun searchPlaces(query: String, biasLocation: LatLngPoint?): Result<List<PlaceSearchResult>> =
    withContext(Dispatchers.IO) {
      runCatching {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@runCatching emptyList()
        val encoded = URLEncoder.encode(trimmed, "UTF-8")
        val viewBoxParam = if (biasLocation != null) {
          val left = biasLocation.longitude - 0.35
          val top = biasLocation.latitude + 0.35
          val right = biasLocation.longitude + 0.35
          val bottom = biasLocation.latitude - 0.35
          "&viewbox=$left,$top,$right,$bottom"
        } else {
          ""
        }
        val url = "https://nominatim.openstreetmap.org/search?format=jsonv2&q=$encoded&limit=6&accept-language=vi$viewBoxParam"
        val req = Request.Builder()
          .url(url)
          .header("User-Agent", "BeoiWatchConnect/2.0 (Android Huawei Watch GT2 Sideload Utility)")
          .build()

        httpClient.newCall(req).execute().use { resp ->
          if (!resp.isSuccessful) error("Lỗi tìm kiếm địa điểm (HTTP ${resp.code})")
          val body = resp.body?.string().orEmpty()
          val arr = JSONArray(body)
          buildList {
            for (i in 0 until arr.length()) {
              val obj = arr.getJSONObject(i)
              val display = obj.optString("display_name")
              val short = obj.optString("name").takeIf { it.isNotBlank() }
                ?: display.substringBefore(",").trim()
              val lat = obj.optDouble("lat")
              val lon = obj.optDouble("lon")
              if (!lat.isNaN() && !lon.isNaN() && display.isNotBlank()) {
                add(PlaceSearchResult(display, short, LatLngPoint(lat, lon)))
              }
            }
          }
        }
      }
    }

  suspend fun fetchRoute(
    origin: LatLngPoint,
    destination: PlaceSearchResult,
    mode: TravelMode,
  ): Result<NavigationRoute> = withContext(Dispatchers.IO) {
    runCatching {
      val coords = "${origin.longitude},${origin.latitude};${destination.point.longitude},${destination.point.latitude}"
      val url = "https://router.project-osrm.org/route/v1/${mode.osrmProfile}/$coords?overview=full&geometries=geojson&steps=true"
      val req = Request.Builder()
        .url(url)
        .header("User-Agent", "BeoiWatchConnect/2.0")
        .build()

      httpClient.newCall(req).execute().use { resp ->
        if (!resp.isSuccessful) error("Không thể tính đường đi (HTTP ${resp.code})")
        val root = JSONObject(resp.body?.string().orEmpty())
        if (root.optString("code") != "Ok") {
          error("OSRM không tìm thấy tuyến đường phù hợp.")
        }
        val routeObj = root.getJSONArray("routes").getJSONObject(0)
        val totalDistance = routeObj.optDouble("distance", 0.0)
        val totalDuration = routeObj.optDouble("duration", 0.0)

        val geoCoords = routeObj.getJSONObject("geometry").getJSONArray("coordinates")
        val polyline = buildList(geoCoords.length()) {
          for (i in 0 until geoCoords.length()) {
            val pair = geoCoords.getJSONArray(i)
            add(LatLngPoint(latitude = pair.getDouble(1), longitude = pair.getDouble(0)))
          }
        }

        val steps = buildList {
          val legs = routeObj.optJSONArray("legs")
          if (legs != null) {
            for (l in 0 until legs.length()) {
              val stepArr = legs.getJSONObject(l).optJSONArray("steps") ?: continue
              for (s in 0 until stepArr.length()) {
                val st = stepArr.getJSONObject(s)
                val maneuver = st.getJSONObject("maneuver")
                val mType = maneuver.optString("type", "continue")
                val mMod = maneuver.optString("modifier").takeIf { it.isNotBlank() }
                val locArr = maneuver.getJSONArray("location")
                val street = st.optString("name").trim()
                add(
                  RouteStep(
                    instruction = translateManeuver(mType, mMod, street),
                    streetName = street,
                    maneuverType = mType,
                    modifier = mMod,
                    distanceMeters = st.optDouble("distance", 0.0),
                    durationSeconds = st.optDouble("duration", 0.0),
                    location = LatLngPoint(locArr.getDouble(1), locArr.getDouble(0)),
                  )
                )
              }
            }
          }
        }

        NavigationRoute(
          origin = origin,
          destination = destination.point,
          destinationLabel = destination.shortName,
          mode = mode,
          polyline = polyline,
          totalDistanceMeters = totalDistance,
          totalDurationSeconds = totalDuration,
          steps = steps,
        )
      }
    }
  }

  @SuppressLint("MissingPermission")
  fun postWatchTurnNotification(step: RouteStep, distanceMeters: Double, destination: String) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
      ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
      PackageManager.PERMISSION_GRANTED
    ) {
      return
    }
    val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val ch = NotificationChannel(
        NAV_CHANNEL_ID,
        context.getString(R.string.nav_channel_name),
        NotificationManager.IMPORTANCE_LOW,
      ).apply {
        description = context.getString(R.string.nav_channel_desc)
      }
      nm.createNotificationChannel(ch)
    }
    val openIntent = PendingIntent.getActivity(
      context,
      1,
      Intent(context, MainActivity::class.java),
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    val notif = NotificationCompat.Builder(context, NAV_CHANNEL_ID)
      .setSmallIcon(android.R.drawable.ic_menu_directions)
      .setContentTitle("${formatDistance(distanceMeters)} · ${step.instruction}")
      .setContentText("Đích: $destination")
      .setOngoing(true)
      .setOnlyAlertOnce(true)
      .setPriority(NotificationCompat.PRIORITY_LOW)
      .setContentIntent(openIntent)
      .build()
    nm.notify(NAV_NOTIFICATION_ID, notif)
  }

  fun clearWatchTurnNotification() {
    val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    nm.cancel(NAV_NOTIFICATION_ID)
  }

  fun openExternalGoogleMaps(destination: LatLngPoint, label: String, mode: TravelMode): Boolean {
    val navUri = Uri.parse("google.navigation:q=${destination.latitude},${destination.longitude}&mode=${mode.googleMode}")
    val navIntent = Intent(Intent.ACTION_VIEW, navUri).apply {
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    if (runCatching { context.startActivity(navIntent); true }.getOrDefault(false)) {
      return true
    }
    val geoUri = Uri.parse(
      "geo:${destination.latitude},${destination.longitude}?q=${destination.latitude},${destination.longitude}(${Uri.encode(label)})"
    )
    val geoIntent = Intent(Intent.ACTION_VIEW, geoUri).apply {
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    return runCatching { context.startActivity(geoIntent); true }.getOrDefault(false)
  }

  companion object {
    private const val NAV_CHANNEL_ID = "beoi_gt2_nav_channel"
    private const val NAV_NOTIFICATION_ID = 4609
    val DEFAULT_CITY_POINT = LatLngPoint(10.7769, 106.7009)

    fun distanceMeters(a: LatLngPoint, b: LatLngPoint): Double {
      val r = 6371000.0
      val dLat = Math.toRadians(b.latitude - a.latitude)
      val dLon = Math.toRadians(b.longitude - a.longitude)
      val lat1 = Math.toRadians(a.latitude)
      val lat2 = Math.toRadians(b.latitude)
      val h = sin(dLat / 2).pow(2) + cos(lat1) * cos(lat2) * sin(dLon / 2).pow(2)
      return 2 * r * asin(sqrt(h.coerceIn(0.0, 1.0)))
    }

    fun formatDistance(meters: Double): String {
      return if (meters >= 1000.0) {
        "${"%.1f".format(meters / 1000.0)} km"
      } else {
        val rounded = (meters / 10.0).roundToInt() * 10
        "${rounded.coerceAtLeast(0)} m"
      }
    }

    fun formatEta(seconds: Double): String {
      val totalMin = (seconds / 60.0).roundToInt().coerceAtLeast(1)
      return if (totalMin >= 60) {
        val h = totalMin / 60
        val m = totalMin % 60
        "${h}g ${m}p"
      } else {
        "$totalMin phút"
      }
    }

    fun translateManeuver(type: String, modifier: String?, street: String): String {
      val roadSuffix = if (street.isNotBlank()) " vào $street" else ""
      if (type == "arrive") return "Bạn đã đến đích"
      if (type == "depart") return "Bắt đầu đi$roadSuffix"
      if (type == "roundabout" || type == "rotary") return "Đi vào vòng xuyến$roadSuffix"

      return when (modifier) {
        "sharp left" -> "Rẽ gắt bên trái$roadSuffix"
        "left" -> "Rẽ trái$roadSuffix"
        "slight left" -> "Chếch sang trái$roadSuffix"
        "sharp right" -> "Rẽ gắt bên phải$roadSuffix"
        "right" -> "Rẽ phải$roadSuffix"
        "slight right" -> "Chếch sang phải$roadSuffix"
        "uturn" -> "Quay đầu$roadSuffix"
        "straight" -> "Đi thẳng$roadSuffix"
        else -> if (street.isNotBlank()) "Tiếp tục theo $street" else "Tiếp tục đi thẳng"
      }
    }
  }
}
