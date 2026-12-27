
package com.navigator.app

import org.json.JSONArray
import org.json.JSONObject
import android.Manifest
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import java.net.URL
import java.net.URLEncoder
import java.net.HttpURLConnection
import java.util.Locale
import kotlin.math.roundToInt
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType

private val Black = Color(0xFF101114)
private val Gold = Color(0xFFD6A84F)
private val White = Color(0xFFFFFFFF)
private val Panel = Color(0xFF202126)

data class NavigatorStep(
    val instruction: String,
    val road: String,
    val distance: Double,
    val latitude: Double,
    val longitude: Double,
    val type: String
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Configuration.getInstance().userAgentValue = packageName
        setContent { NavigatorApp() }
    }
}

@Composable
fun NavigatorApp() {
    var selectedTab by remember { mutableStateOf("Home") }

    MaterialTheme(colorScheme = darkColorScheme(primary = Gold)) {
        Scaffold(
            containerColor = Black,
            bottomBar = {
                NavigationBar(containerColor = Color(0xFF1B1C20)) {
                    listOf("Home", "Map", "Trip", "Garage", "Settings").forEach { tab ->
                        NavigationBarItem(
                            selected = selectedTab == tab,
                            onClick = { selectedTab = tab },
                            icon = {
                                Text(
                                    when (tab) {
                                        "Home" -> "⌂"
                                        "Map" -> "◎"
                                        "Trip" -> "➤"
                                        "Garage" -> "🏍"
                                        else -> "⚙"
                                    },
                                    color = Gold
                                )
                            },
                            label = { Text(tab) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedTextColor = Gold,
                                unselectedTextColor = White,
                                indicatorColor = Color(0xFF393027)
                            )
                        )
                    }
                }
            }
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding)) {
                when (selectedTab) {
                    "Home" -> HomeScreen { selectedTab = it }
                    "Map" -> NavigatorMapScreen()
                    "Trip" -> FeatureScreen(
                        "TRIP PLANNER",
                        "Plan and manage your motorcycle adventures."
                    )
                    "Garage" -> GarageScreen()
                    "Settings" -> FeatureScreen(
                        "SETTINGS",
                        "Language and app settings."
                    )
                }
            }
        }
    }
}

@Composable
fun HomeScreen(onOpen: (String) -> Unit) {
    Column(Modifier.fillMaxSize().padding(20.dp)) {
        Text(
            "NAVIGATOR",
            color = Gold,
            style = MaterialTheme.typography.headlineLarge
        )
        Text("RIDE • EXPLORE • CONNECT", color = White)
        Spacer(Modifier.height(25.dp))
        Text(
            "WELCOME RIDER",
            color = Gold,
            style = MaterialTheme.typography.titleLarge
        )
        Spacer(Modifier.height(20.dp))
        HomeButton("LIVE MAP", "Map", onOpen)
        HomeButton("TRIP PLANNER", "Trip", onOpen)
        HomeButton("BIKE GARAGE", "Garage", onOpen)
        HomeButton("SETTINGS", "Settings", onOpen)
    }
}

@Composable
fun HomeButton(
    title: String,
    destination: String,
    onOpen: (String) -> Unit
) {
    Button(
        onClick = { onOpen(destination) },
        modifier = Modifier.fillMaxWidth().padding(vertical = 7.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = Color(0xFF292A2F)
        )
    ) {
        Text(title, color = Gold)
    }
}

@Composable
fun FeatureScreen(title: String, description: String) {
    Column(Modifier.fillMaxSize().padding(20.dp)) {
        Text(
            title,
            color = Gold,
            style = MaterialTheme.typography.headlineMedium
        )
        Spacer(Modifier.height(15.dp))
        Text(description, color = White)
        Spacer(Modifier.height(10.dp))
        Text("COMING SOON", color = Gold)
    }
}

private fun distanceMeters(
    lat1: Double,
    lon1: Double,
    lat2: Double,
    lon2: Double
): Float {
    val result = FloatArray(1)
    Location.distanceBetween(lat1, lon1, lat2, lon2, result)
    return result[0]
}

private fun instructionText(
    type: String,
    modifier: String,
    road: String,
    tamil: Boolean
): String {
    val roadText = if (road.isBlank()) "" else if (tamil) {
        " $road சாலையில்"
    } else {
        " onto $road"
    }

    if (tamil) {
        return when (modifier) {
            "left" -> "இடதுபுறம் திரும்பவும்.$roadText"
            "slight left" -> "சற்று இடதுபுறம் திரும்பவும்.$roadText"
            "sharp left" -> "கூர்மையாக இடதுபுறம் திரும்பவும்.$roadText"
            "right" -> "வலதுபுறம் திரும்பவும்.$roadText"
            "slight right" -> "சற்று வலதுபுறம் திரும்பவும்.$roadText"
            "sharp right" -> "கூர்மையாக வலதுபுறம் திரும்பவும்.$roadText"
            "uturn" -> "U திருப்பம் எடுக்கவும்."
            "straight" -> "நேராகத் தொடரவும்.$roadText"
            else -> "தொடர்ந்து செல்லவும்.$roadText"
        }
    }

    return when (modifier) {
        "left" -> "Turn left$roadText."
        "slight left" -> "Turn slightly left$roadText."
        "sharp left" -> "Turn sharply left$roadText."
        "right" -> "Turn right$roadText."
        "slight right" -> "Turn slightly right$roadText."
        "sharp right" -> "Turn sharply right$roadText."
        "uturn" -> "Make a U-turn."
        "straight" -> "Continue straight$roadText."
        else -> "Continue$roadText."
    }
}

@Composable
fun NavigatorMapScreen() {
    val context = androidx.compose.ui.platform.LocalContext.current

    var start by remember { mutableStateOf("") }
    var destination by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Enter destination to find a route") }

    var distanceText by remember { mutableStateOf("") }
    var durationText by remember { mutableStateOf("") }
    var remainingText by remember { mutableStateOf("--") }
    var nextTurnText by remember { mutableStateOf("Route not started") }
    var nextTurnDistance by remember { mutableStateOf("") }

    var loading by remember { mutableStateOf(false) }
    var routeFound by remember { mutableStateOf(false) }
    var navigationActive by remember { mutableStateOf(false) }

    var location by remember { mutableStateOf<Location?>(null) }
    var gpsMarker by remember { mutableStateOf<Marker?>(null) }

    var routePoints by remember { mutableStateOf<List<GeoPoint>>(emptyList()) }
    var navigationSteps by remember { mutableStateOf<List<NavigatorStep>>(emptyList()) }
    var currentStepIndex by remember { mutableIntStateOf(-1) }
    var announcedStepIndex by remember { mutableIntStateOf(-1) }

    var speechLanguage by remember { mutableStateOf("English") }
    var tts by remember { mutableStateOf<TextToSpeech?>(null) }
    var ttsReady by remember { mutableStateOf(false) }
    var motorcycleMode by remember { mutableStateOf(true) }

    var permissionGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        )
    }

    val mapView = remember {
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            controller.setZoom(5.0)
            controller.setCenter(GeoPoint(20.5937, 78.9629))
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        permissionGranted =
            result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            result[Manifest.permission.ACCESS_COARSE_LOCATION] == true
    }

    DisposableEffect(context) {
        val engine = TextToSpeech(context) { result ->
            ttsReady = result == TextToSpeech.SUCCESS
            if (result == TextToSpeech.SUCCESS) {
                val locale = if (speechLanguage == "Tamil") {
                    Locale.forLanguageTag("ta-IN")
                } else {
                    Locale.forLanguageTag("en-IN")
                }
                tts?.language = locale
            }
        }
        tts = engine

        onDispose {
            engine.stop()
            engine.shutdown()
            tts = null
            ttsReady = false
        }
    }

    fun speak(message: String) {
        val engine = tts
        if (ttsReady && engine != null) {
            val locale = if (speechLanguage == "Tamil") {
                Locale.forLanguageTag("ta-IN")
            } else {
                Locale.forLanguageTag("en-IN")
            }
            val languageResult = engine.setLanguage(locale)

            if (languageResult >= TextToSpeech.LANG_AVAILABLE) {
                engine.speak(
                    message,
                    TextToSpeech.QUEUE_FLUSH,
                    null,
                    "navigator_voice"
                )
            } else {
                status = "Selected voice language is not installed"
            }
        } else {
            status = "Voice engine is loading. Please try again."
        }
    }

    DisposableEffect(permissionGranted) {
        if (permissionGranted) {
            val manager = context.getSystemService(
                android.content.Context.LOCATION_SERVICE
            ) as LocationManager

            val listener = object : LocationListener {
                override fun onLocationChanged(newLocation: Location) {
                    location = newLocation
                }
            }

            try {
                val provider = when {
                    manager.isProviderEnabled(LocationManager.GPS_PROVIDER) ->
                        LocationManager.GPS_PROVIDER
                    manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) ->
                        LocationManager.NETWORK_PROVIDER
                    else -> null
                }

                if (provider != null) {
                    manager.getLastKnownLocation(provider)?.let {
                        location = it
                    }

                    manager.requestLocationUpdates(
                        provider,
                        2000L,
                        5f,
                        listener,
                        Looper.getMainLooper()
                    )
                } else {
                    status = "Please turn on GPS"
                }
            } catch (_: SecurityException) {
                status = "Location permission required"
            }

            onDispose {
                manager.removeUpdates(listener)
            }
        } else {
            onDispose { }
        }
    }

    LaunchedEffect(location, navigationActive, routePoints, navigationSteps) {
        val current = location ?: return@LaunchedEffect

        if (routePoints.isNotEmpty()) {
            var nearestIndex = 0
            var nearestDistance = Float.MAX_VALUE

            routePoints.forEachIndexed { index, point ->
                val d = distanceMeters(
                    current.latitude,
                    current.longitude,
                    point.latitude,
                    point.longitude
                )
                if (d < nearestDistance) {
                    nearestDistance = d
                    nearestIndex = index
                }
            }

            var remainingMeters = nearestDistance.toDouble()

            for (i in nearestIndex until routePoints.size - 1) {
                remainingMeters += distanceMeters(
                    routePoints[i].latitude,
                    routePoints[i].longitude,
                    routePoints[i + 1].latitude,
                    routePoints[i + 1].longitude
                )
            }

            remainingText = if (remainingMeters >= 1000) {
                String.format(Locale.US, "%.1f km", remainingMeters / 1000.0)
            } else {
                "${remainingMeters.roundToInt()} m"
            }

            val estimatedMinutes = (remainingMeters / 1000.0 / 35.0 * 60.0)
                .roundToInt()
            durationText = "$estimatedMinutes min"

            if (navigationActive && navigationSteps.isNotEmpty()) {
                val nextIndex = navigationSteps.indexOfFirst { step ->
                    distanceMeters(
                        current.latitude,
                        current.longitude,
                        step.latitude,
                        step.longitude
                    ) > 35f
                }

                if (nextIndex >= 0) {
                    currentStepIndex = nextIndex
                    val step = navigationSteps[nextIndex]

                    val turnDistance = distanceMeters(
                        current.latitude,
                        current.longitude,
                        step.latitude,
                        step.longitude
                    )

                    nextTurnDistance = if (turnDistance >= 1000) {
                        String.format(Locale.US, "%.1f km", turnDistance / 1000.0)
                    } else {
                        "${turnDistance.roundToInt()} m"
                    }

                    nextTurnText = step.instruction

                    if (announcedStepIndex != nextIndex) {
                        announcedStepIndex = nextIndex
                        speak(
                            if (speechLanguage == "Tamil") {
                                "இன்னும் $nextTurnDistance தூரத்தில். ${step.instruction}"
                            } else {
                                "In $nextTurnDistance, ${step.instruction}"
                            }
                        )
                    }
                } else {
                    nextTurnText = if (speechLanguage == "Tamil") {
                        "நீங்கள் இலக்கை அடைந்துவிட்டீர்கள்"
                    } else {
                        "You have reached your destination"
                    }
                    nextTurnDistance = ""
                    navigationActive = false
                    speak(nextTurnText)
                }
            }
        }

        gpsMarker?.let { mapView.overlays.remove(it) }

        val marker = Marker(mapView).apply {
            position = GeoPoint(current.latitude, current.longitude)
            title = "You are here"
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
        }

        gpsMarker = marker
        mapView.overlays.add(marker)
        mapView.invalidate()
    }

    DisposableEffect(mapView) {
        onDispose { mapView.onDetach() }
    }

    Box(Modifier.fillMaxSize()) {
        AndroidView(
            factory = { mapView },
            modifier = Modifier.fillMaxSize()
        )

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(10.dp),
            shape = RoundedCornerShape(20.dp),
            color = Panel,
            shadowElevation = 8.dp
        ) {
            Column(Modifier.padding(12.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        "NAVIGATOR",
                        color = Gold,
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text("LIVE MAP", color = White)
                }

                Spacer(Modifier.height(8.dp))

                if (!routeFound) {
                    OutlinedTextField(
                        value = start,
                        onValueChange = { start = it },
                        label = { Text("Starting Location") },
                        placeholder = { Text("Blank = My Current Location") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )

                    Spacer(Modifier.height(7.dp))

                    OutlinedTextField(
                        value = destination,
                        onValueChange = { destination = it },
                        label = { Text("Destination") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )

                    Spacer(Modifier.height(8.dp))

                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                if (!permissionGranted) {
                                    permissionLauncher.launch(
                                        arrayOf(
                                            Manifest.permission.ACCESS_FINE_LOCATION,
                                            Manifest.permission.ACCESS_COARSE_LOCATION
                                        )
                                    )
                                } else {
                                    location?.let {
                                        mapView.controller.animateTo(
                                            GeoPoint(it.latitude, it.longitude)
                                        )
                                        mapView.controller.setZoom(16.0)
                                    } ?: run {
                                        status = "Waiting for GPS location..."
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("MY LOCATION", color = Gold)
                        }

                        Button(
                            onClick = {
                                if (destination.isBlank()) {
                                    status = "Please enter destination"
                                } else if (start.isBlank() && location == null) {
                                    status = "Waiting for GPS. Press MY LOCATION first."
                                } else {
                                    loading = true
                                    status = "Searching route..."

                                    val startText = start.trim()
                                    val destinationText = destination.trim()
                                    val currentLocation = location

                                    Thread {
                                        try {
                                            fun readConnection(
                                                connection: HttpURLConnection
                                            ): String {
                                                connection.connectTimeout = 20000
                                                connection.readTimeout = 20000

                                                val code = connection.responseCode
                                                val stream = if (code in 200..299) {
                                                    connection.inputStream
                                                } else {
                                                    connection.errorStream
                                                }

                                                val body = stream?.bufferedReader()
                                                    ?.use { it.readText() } ?: ""

                                                connection.disconnect()

                                                if (code !in 200..299) {
                                                    throw Exception("HTTP $code: $body")
                                                }
                                                return body
                                            }

                                            fun findPlace(place: String): Pair<Double, Double> {
                                                val query = URLEncoder.encode(place, "UTF-8")
                                                val url = URL(
                                                    "https://nominatim.openstreetmap.org/search?format=jsonv2&limit=1&q=$query"
                                                )
                                                val connection =
                                                    url.openConnection() as HttpURLConnection
                                                connection.setRequestProperty(
                                                    "User-Agent",
                                                    "NAVIGATOR Android App"
                                                )

                                                val response = readConnection(connection)
                                                val results = JSONArray(response)

                                                if (results.length() == 0) {
                                                    throw Exception("Location not found: $place")
                                                }

                                                val item = results.getJSONObject(0)
                                                return Pair(
                                                    item.getString("lat").toDouble(),
                                                    item.getString("lon").toDouble()
                                                )
                                            }

                                            val from = if (startText.isBlank()) {
                                                Pair(
                                                    currentLocation!!.latitude,
                                                    currentLocation.longitude
                                                )
                                            } else {
                                                findPlace(startText)
                                            }

                                            val to = findPlace(destinationText)

                                            val coordinatePart = String.format(
                                                Locale.US,
                                                "%.7f,%.7f;%.7f,%.7f",
                                                from.second,
                                                from.first,
                                                to.second,
                                                to.first
                                            )

                                            val routeUrl =
                                                "https://router.project-osrm.org/route/v1/driving/" +
                                                coordinatePart +
                                                "?overview=full&geometries=geojson&steps=true"

                                            val connection =
                                                URL(routeUrl).openConnection()
                                                    as HttpURLConnection

                                            connection.setRequestProperty(
                                                "User-Agent",
                                                "NAVIGATOR Android App"
                                            )

                                            val response = readConnection(connection)
                                            val json = JSONObject(response)

                                            if (json.optString("code") != "Ok") {
                                                throw Exception(
                                                    json.optString("message", "Route not found")
                                                )
                                            }

                                            val routes = json.getJSONArray("routes")
                                            if (routes.length() == 0) {
                                                throw Exception("No route found")
                                            }

                                            val route = routes.getJSONObject(0)
                                            val distance = route.getDouble("distance") / 1000.0
                                            val duration = route.getDouble("duration") / 60.0

                                            val coordinates = route
                                                .getJSONObject("geometry")
                                                .getJSONArray("coordinates")

                                            val points = mutableListOf<GeoPoint>()

                                            for (i in 0 until coordinates.length()) {
                                                val coordinate = coordinates.getJSONArray(i)
                                                points.add(
                                                    GeoPoint(
                                                        coordinate.getDouble(1),
                                                        coordinate.getDouble(0)
                                                    )
                                                )
                                            }

                                            val steps = mutableListOf<NavigatorStep>()
                                            val legs = route.getJSONArray("legs")

                                            for (legIndex in 0 until legs.length()) {
                                                val leg = legs.getJSONObject(legIndex)
                                                val legSteps = leg.getJSONArray("steps")

                                                for (stepIndex in 0 until legSteps.length()) {
                                                    val step = legSteps.getJSONObject(stepIndex)
                                                    val maneuver = step.getJSONObject("maneuver")
                                                    val maneuverLocation =
                                                        maneuver.getJSONArray("location")

                                                    val type = maneuver.optString("type", "")
                                                    if (type == "depart" || type == "arrive") {
                                                        continue
                                                    }

                                                    val road = step.optString("name", "")
                                                    val modifier =
                                                        maneuver.optString("modifier", "")

                                                    steps.add(
                                                        NavigatorStep(
                                                            instruction = instructionText(
                                                                type,
                                                                modifier,
                                                                road,
                                                                false
                                                            ),
                                                            road = road,
                                                            distance = step.optDouble("distance", 0.0),
                                                            latitude = maneuverLocation.getDouble(1),
                                                            longitude = maneuverLocation.getDouble(0),
                                                            type = type
                                                        )
                                                    )
                                                }
                                            }

                                            Handler(Looper.getMainLooper()).post {
                                                mapView.overlays.clear()
                                                gpsMarker = null

                                                val line = Polyline(mapView).apply {
                                                    setPoints(points)
                                                    outlinePaint.color =
                                                        android.graphics.Color.BLUE
                                                    outlinePaint.strokeWidth = 10f
                                                }
                                                mapView.overlays.add(line)

                                                mapView.overlays.add(
                                                    Marker(mapView).apply {
                                                        position = GeoPoint(from.first, from.second)
                                                        title = "Starting Location"
                                                    }
                                                )

                                                mapView.overlays.add(
                                                    Marker(mapView).apply {
                                                        position = GeoPoint(to.first, to.second)
                                                        title = "Destination"
                                                    }
                                                )

                                                mapView.controller.setCenter(
                                                    GeoPoint(
                                                        (from.first + to.first) / 2.0,
                                                        (from.second + to.second) / 2.0
                                                    )
                                                )
                                                mapView.controller.setZoom(8.0)
                                                mapView.invalidate()

                                                routePoints = points
                                                navigationSteps = steps
                                                currentStepIndex = -1
                                                announcedStepIndex = -1

                                                distanceText = String.format(
                                                    Locale.US,
                                                    "%.1f km",
                                                    distance
                                                )
                                                remainingText = distanceText
                                                durationText = String.format(
                                                    Locale.US,
                                                    "%.0f min",
                                                    duration
                                                )

                                                nextTurnText = if (steps.isEmpty()) {
                                                    "Turn instructions unavailable"
                                                } else {
                                                    "Ready to navigate"
                                                }

                                                status = "Route found"
                                                routeFound = true
                                                loading = false
                                                navigationActive = false
                                            }

                                        } catch (e: Exception) {
                                            Handler(Looper.getMainLooper()).post {
                                                status = "Route error: ${e.message}"
                                                loading = false
                                                routeFound = false
                                            }
                                        }
                                    }.start()
                                }
                            },
                            enabled = !loading,
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Gold
                            )
                        ) {
                            Text(
                                if (loading) "SEARCHING..." else "FIND ROUTE",
                                color = Black
                            )
                        }
                    }

                    Spacer(Modifier.height(6.dp))
                    Text(status, color = Gold, style = MaterialTheme.typography.bodySmall)

                } else {
                    Text(
                        "📍 ${if (start.isBlank()) "My Location" else start}",
                        color = White,
                        maxLines = 1
                    )
                    Text("🏁 $destination", color = Gold, maxLines = 1)

                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = {
                            navigationActive = false
                            routeFound = false
                            status = "Edit your route"
                        }) {
                            Text("EDIT ROUTE", color = Gold)
                        }

                        Text(
                            if (motorcycleMode) "🏍 MOTORCYCLE" else "🚗 STANDARD",
                            color = Gold
                        )
                    }

                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                motorcycleMode = !motorcycleMode
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                if (motorcycleMode) "BIKE MODE ON" else "BIKE MODE OFF",
                                color = Gold
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                speechLanguage =
                                    if (speechLanguage == "English") "Tamil" else "English"
                                announcedStepIndex = -1
                                status = "Voice language: $speechLanguage"
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(speechLanguage.uppercase(), color = Gold)
                        }
                    }

                    Button(
                        onClick = {
                            if (!navigationActive) {
                                if (!permissionGranted) {
                                    permissionLauncher.launch(
                                        arrayOf(
                                            Manifest.permission.ACCESS_FINE_LOCATION,
                                            Manifest.permission.ACCESS_COARSE_LOCATION
                                        )
                                    )
                                } else if (location == null) {
                                    status = "Waiting for GPS location..."
                                } else {
                                    navigationActive = true
                                    announcedStepIndex = -1
                                    status = "Navigation started"
                                    speak(
                                        if (speechLanguage == "Tamil") {
                                            "வழிகாட்டுதல் தொடங்குகிறது. பாதுகாப்பாகப் பயணம் செய்யுங்கள்."
                                        } else {
                                            "Navigation started. Ride safely."
                                        }
                                    )
                                }
                            } else {
                                navigationActive = false
                                status = "Navigation paused"
                                tts?.stop()
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (navigationActive) Color(0xFF8D3030) else Gold
                        )
                    ) {
                        Text(
                            if (navigationActive) "STOP NAVIGATION" else "START NAVIGATION",
                            color = White
                        )
                    }
                }
            }
        }

        if (routeFound) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .padding(12.dp),
                shape = RoundedCornerShape(22.dp),
                color = Panel,
                shadowElevation = 12.dp
            ) {
                Column(Modifier.padding(15.dp)) {
                    Text(
                        if (navigationActive) "LIVE NAVIGATION" else "YOUR ROUTE",
                        color = Gold,
                        style = MaterialTheme.typography.titleMedium
                    )

                    Spacer(Modifier.height(8.dp))

                    Text(
                        if (navigationActive) nextTurnText else "Next turn guidance appears when navigation starts",
                        color = White
                    )

                    if (navigationActive && nextTurnDistance.isNotBlank()) {
                        Text(
                            "In $nextTurnDistance",
                            color = Gold,
                            style = MaterialTheme.typography.titleMedium
                        )
                    }

                    Spacer(Modifier.height(8.dp))

                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                if (navigationActive) "REMAINING" else "DISTANCE",
                                color = White.copy(alpha = 0.7f)
                            )
                            Text(
                                if (navigationActive) remainingText else distanceText,
                                color = White,
                                style = MaterialTheme.typography.headlineSmall
                            )
                        }

                        Column {
                            Text("EST. TIME", color = White.copy(alpha = 0.7f))
                            Text(
                                durationText,
                                color = Gold,
                                style = MaterialTheme.typography.headlineSmall
                            )
                        }
                    }

                    Spacer(Modifier.height(6.dp))

                    Text(
                        "Voice: $speechLanguage • ${if (motorcycleMode) "Motorcycle mode" else "Standard mode"}",
                        color = White.copy(alpha = 0.7f),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }

        Surface(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(
                    bottom = if (routeFound) 205.dp else 20.dp,
                    end = 16.dp
                ),
            shape = RoundedCornerShape(50.dp),
            color = Panel,
            shadowElevation = 8.dp
        ) {
            TextButton(
                onClick = {
                    if (!permissionGranted) {
                        permissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION
                            )
                        )
                    } else {
                        location?.let {
                            mapView.controller.animateTo(
                                GeoPoint(it.latitude, it.longitude)
                            )
                            mapView.controller.setZoom(16.0)
                        } ?: run {
                            status = "Waiting for GPS location..."
                        }
                    }
                }
            ) {
                Text(
                    "◎",
                    color = Gold,
                    style = MaterialTheme.typography.headlineMedium
                )
            }
        }
    }
}

data class GarageBike(
    val id: Long,
    val brand: String,
    val model: String,
    val year: String,
    val registration: String,
    val engineCc: String,
    val odometer: String,
    val mileage: String
)

private val bikeBrands = listOf(
    "Royal Enfield", "TVS", "Bajaj", "Hero", "Honda", "Yamaha",
    "Suzuki", "KTM", "Kawasaki", "BMW", "Triumph", "Harley-Davidson",
    "Aprilia", "Jawa", "Yezdi", "Benelli", "Ducati", "Other"
)

private val bikeModels = mapOf(
    "Royal Enfield" to listOf(
        "Hunter 350", "Classic 350", "Bullet 350", "Meteor 350",
        "Himalayan", "Interceptor 650", "Continental GT 650",
        "Super Meteor 650", "Shotgun 650", "Guerrilla 450", "Bear 650"
    ),
    "TVS" to listOf(
        "Apache RTR 160", "Apache RTR 160 4V", "Apache RTR 180",
        "Apache RTR 200 4V", "Apache RR 310", "Raider 125",
        "Ronin", "Radeon", "Sport"
    ),
    "Bajaj" to listOf(
        "Pulsar 125", "Pulsar NS125", "Pulsar NS160", "Pulsar NS200",
        "Pulsar N160", "Pulsar N250", "Dominar 250", "Dominar 400",
        "Platina 110", "CT 110"
    ),
    "Hero" to listOf(
        "Splendor Plus", "HF Deluxe", "Passion Plus", "Glamour",
        "Xtreme 125R", "Xtreme 160R", "Xpulse 200 4V", "Karizma XMR"
    ),
    "Honda" to listOf(
        "Shine 100", "SP 125", "Unicorn", "Hornet 2.0", "CB200X",
        "Hness CB350", "CB350RS", "Activa"
    ),
    "Yamaha" to listOf(
        "FZ-S", "FZ-X", "MT-15", "R15", "R3", "Aerox 155", "Fascino"
    ),
    "Suzuki" to listOf(
        "Gixxer", "Gixxer SF", "V-Strom SX", "Access 125", "Burgman Street"
    ),
    "KTM" to listOf(
        "Duke 125", "Duke 200", "Duke 250", "Duke 390", "RC 200",
        "RC 390", "Adventure 250", "Adventure 390"
    ),
    "Kawasaki" to listOf(
        "Ninja 300", "Ninja 500", "Ninja 650", "Ninja ZX-6R",
        "Z650", "Z900", "Versys 650"
    ),
    "BMW" to listOf(
        "G 310 R", "G 310 GS", "F 900 GS", "F 900 R", "S 1000 RR", "R 1250 GS"
    ),
    "Triumph" to listOf(
        "Speed 400", "Scrambler 400 X", "Trident 660", "Street Triple",
        "Bonneville T100", "Tiger 900"
    ),
    "Harley-Davidson" to listOf(
        "X440", "Sportster S", "Nightster", "Fat Boy", "Street Glide"
    ),
    "Aprilia" to listOf(
        "RS 457", "RS 660", "Tuono 457", "SR 160", "SR GT"
    ),
    "Jawa" to listOf("Jawa 42", "Jawa 350", "42 Bobber", "Perak"),
    "Yezdi" to listOf("Roadster", "Adventure", "Scrambler"),
    "Benelli" to listOf("TRK 502", "Leoncino 500", "Imperiale 400"),
    "Ducati" to listOf(
        "Scrambler", "Monster", "Panigale V2", "Panigale V4", "Multistrada V4"
    )
)

@Composable
fun GarageDropdown(
    label: String,
    selected: String,
    options: List<String>,
    onSelected: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxWidth()) {
        OutlinedButton(
            onClick = { expanded = true },
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    if (selected.isBlank()) label else selected,
                    color = White
                )
                Text("▼", color = Gold)
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.heightIn(max = 300.dp)
        ) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option) },
                    onClick = {
                        onSelected(option)
                        expanded = false
                    }
                )
            }
        }
    }
}

/*
 * Garage screen wrapper.
 * Bluetooth screen opens inside Garage.
 * Back button returns to the original Garage screen.
 */
@Composable
fun GarageScreen() {
    var showBluetooth by remember { mutableStateOf(false) }

    if (showBluetooth) {
        Column(Modifier.fillMaxSize()) {
            Button(
                onClick = { showBluetooth = false },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Gold)
            ) {
                Text("← BACK TO GARAGE", color = Black)
            }

            BluetoothSmartConnect()
        }
    } else {
        GarageContentScreen(
            onBluetoothClick = { showBluetooth = true }
        )
    }
}

@Composable
fun GarageContentScreen(onBluetoothClick: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current

    val preferences = remember {
        context.getSharedPreferences(
            "navigator_garage",
            android.content.Context.MODE_PRIVATE
        )
    }

    var bikes by remember { mutableStateOf<List<GarageBike>>(emptyList()) }
    var selectedId by remember { mutableStateOf<Long?>(null) }

    var brand by remember { mutableStateOf("") }
    var model by remember { mutableStateOf("") }
    var year by remember { mutableStateOf("") }
    var registration by remember { mutableStateOf("") }
    var engineCc by remember { mutableStateOf("") }
    var odometer by remember { mutableStateOf("") }
    var mileage by remember { mutableStateOf("") }

    var customBrand by remember { mutableStateOf("") }
    var customModel by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }

    fun loadBikes(): List<GarageBike> {
        val saved = preferences.getString("bikes", "[]") ?: "[]"
        val array = JSONArray(saved)
        val result = mutableListOf<GarageBike>()

        for (i in 0 until array.length()) {
            val item = array.getJSONObject(i)
            result.add(
                GarageBike(
                    id = item.optLong("id"),
                    brand = item.optString("brand"),
                    model = item.optString("model"),
                    year = item.optString("year"),
                    registration = item.optString("registration"),
                    engineCc = item.optString("engineCc"),
                    odometer = item.optString("odometer"),
                    mileage = item.optString("mileage")
                )
            )
        }
        return result
    }

    fun saveBikes(list: List<GarageBike>) {
        val array = JSONArray()

        list.forEach { bike ->
            val item = JSONObject()
            item.put("id", bike.id)
            item.put("brand", bike.brand)
            item.put("model", bike.model)
            item.put("year", bike.year)
            item.put("registration", bike.registration)
            item.put("engineCc", bike.engineCc)
            item.put("odometer", bike.odometer)
            item.put("mileage", bike.mileage)
            array.put(item)
        }

        preferences.edit()
            .putString("bikes", array.toString())
            .apply()

        bikes = list
    }

    fun clearForm() {
        selectedId = null
        brand = ""
        model = ""
        year = ""
        registration = ""
        engineCc = ""
        odometer = ""
        mileage = ""
        customBrand = ""
        customModel = ""
    }

    LaunchedEffect(Unit) {
        bikes = loadBikes()
    }

    val actualBrand =
        if (brand == "Other") customBrand.trim() else brand

    val actualModel =
        if (brand == "Other") customModel.trim() else model

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Text(
            "MY BIKE GARAGE",
            color = Gold,
            style = MaterialTheme.typography.headlineMedium
        )

        Text("Unlimited motorcycle collection", color = White)

        Spacer(Modifier.height(12.dp))

        Button(
            onClick = onBluetoothClick,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Gold)
        ) {
            Text("BLUETOOTH SMART CONNECT", color = Black)
        }

        Spacer(Modifier.height(18.dp))

        Text(
            if (selectedId == null) "ADD NEW BIKE" else "EDIT BIKE",
            color = Gold,
            style = MaterialTheme.typography.titleLarge
        )

        Spacer(Modifier.height(12.dp))

        GarageDropdown(
            label = "Select Bike Brand",
            selected = brand,
            options = bikeBrands,
            onSelected = {
                brand = it
                model = ""
                customBrand = ""
                customModel = ""
            }
        )

        Spacer(Modifier.height(8.dp))

        if (brand == "Other") {
            OutlinedTextField(
                value = customBrand,
                onValueChange = { customBrand = it },
                label = { Text("Enter Bike Brand") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            Spacer(Modifier.height(8.dp))

            OutlinedTextField(
                value = customModel,
                onValueChange = { customModel = it },
                label = { Text("Enter Bike Model") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
        } else if (brand.isNotBlank()) {
            GarageDropdown(
                label = "Select Bike Model",
                selected = model,
                options = bikeModels[brand] ?: emptyList(),
                onSelected = { model = it }
            )

            Spacer(Modifier.height(8.dp))

            OutlinedTextField(
                value = customModel,
                onValueChange = { customModel = it },
                label = { Text("Other Model (optional)") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
        }

        Spacer(Modifier.height(8.dp))

        OutlinedTextField(
            value = year,
            onValueChange = { year = it },
            label = { Text("Manufacturing Year") },
            placeholder = { Text("Example: 2024") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
        )

        Spacer(Modifier.height(8.dp))

        OutlinedTextField(
            value = registration,
            onValueChange = { registration = it.uppercase() },
            label = { Text("Registration Number") },
            placeholder = { Text("TN 00 AB 1234") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )

        Spacer(Modifier.height(8.dp))

        OutlinedTextField(
            value = engineCc,
            onValueChange = { engineCc = it },
            label = { Text("Engine CC") },
            placeholder = { Text("Example: 350") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
        )

        Spacer(Modifier.height(8.dp))

        OutlinedTextField(
            value = odometer,
            onValueChange = { odometer = it },
            label = { Text("Odometer (KM)") },
            placeholder = { Text("Example: 12500") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
        )

        Spacer(Modifier.height(8.dp))

        OutlinedTextField(
            value = mileage,
            onValueChange = { mileage = it },
            label = { Text("Average Mileage (KM/L)") },
            placeholder = { Text("Example: 45") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
        )

        Spacer(Modifier.height(14.dp))

        Button(
            onClick = {
                if (actualBrand.isBlank() || actualModel.isBlank()) {
                    message = "Please select Brand and Model"
                } else {
                    val bike = GarageBike(
                        id = selectedId ?: System.currentTimeMillis(),
                        brand = actualBrand,
                        model = if (
                            brand != "Other" && customModel.isNotBlank()
                        ) customModel.trim() else actualModel,
                        year = year.trim(),
                        registration = registration.trim(),
                        engineCc = engineCc.trim(),
                        odometer = odometer.trim(),
                        mileage = mileage.trim()
                    )

                    val updated = bikes.toMutableList()
                    val index = updated.indexOfFirst { it.id == bike.id }

                    if (index >= 0) {
                        updated[index] = bike
                        message = "Bike details updated successfully"
                    } else {
                        updated.add(bike)
                        message = "Bike added successfully"
                    }

                    saveBikes(updated)
                    clearForm()
                }
            },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Gold)
        ) {
            Text(
                if (selectedId == null) "ADD BIKE" else "UPDATE BIKE",
                color = Black
            )
        }

        if (selectedId != null) {
            TextButton(
                onClick = {
                    clearForm()
                    message = "Edit cancelled"
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("CANCEL EDIT", color = Gold)
            }
        }

        if (message.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(message, color = Gold)
        }

        Spacer(Modifier.height(24.dp))

        Text(
            "MY BIKES (${bikes.size})",
            color = Gold,
            style = MaterialTheme.typography.titleLarge
        )

        Spacer(Modifier.height(10.dp))

        if (bikes.isEmpty()) {
            Text(
                "No bikes added yet. Add your first bike above.",
                color = White
            )
        }

        bikes.forEach { bike ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                colors = CardDefaults.cardColors(containerColor = Panel),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(Modifier.padding(14.dp)) {
                    Text(
                        "${bike.brand} ${bike.model}",
                        color = Gold,
                        style = MaterialTheme.typography.titleLarge
                    )

                    Spacer(Modifier.height(8.dp))

                    Text("Year: ${bike.year.ifBlank { "Not added" }}", color = White)
                    Text("Registration: ${bike.registration.ifBlank { "Not added" }}", color = White)
                    Text("Engine: ${bike.engineCc.ifBlank { "Not added" }} CC", color = White)
                    Text("Odometer: ${bike.odometer.ifBlank { "Not added" }} KM", color = White)
                    Text("Average Mileage: ${bike.mileage.ifBlank { "Not added" }} KM/L", color = White)

                    Spacer(Modifier.height(10.dp))

                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                selectedId = bike.id
                                brand = bikeBrands.firstOrNull {
                                    it == bike.brand
                                } ?: "Other"

                                if (brand == "Other") {
                                    customBrand = bike.brand
                                    customModel = bike.model
                                    model = ""
                                } else {
                                    model = bike.model
                                    customModel = ""
                                }

                                year = bike.year
                                registration = bike.registration
                                engineCc = bike.engineCc
                                odometer = bike.odometer
                                mileage = bike.mileage
                                message = "Editing ${bike.model}"
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("EDIT", color = Gold)
                        }

                        OutlinedButton(
                            onClick = {
                                saveBikes(bikes.filter { it.id != bike.id })

                                if (selectedId == bike.id) {
                                    clearForm()
                                }

                                message = "Bike deleted"
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("DELETE", color = Color.Red)
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(30.dp))
    }
}
