package com.navigator.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import org.json.JSONObject
import java.net.URL
import java.net.URLEncoder
import java.net.HttpURLConnection
import java.util.Locale

private val Black = Color(0xFF101114)
private val Gold = Color(0xFFD6A84F)
private val White = Color(0xFFFFFFFF)
private val Panel = Color(0xFF202126)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        Configuration.getInstance().userAgentValue = packageName

        setContent {
            NavigatorApp()
        }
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
                    val tabs = listOf(
                        "Home", "Map", "Trip", "Garage", "Settings"
                    )

                    tabs.forEach { tab ->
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
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                when (selectedTab) {
                    "Home" -> HomeScreen(
                        onOpen = { selectedTab = it }
                    )

                    "Map" -> NavigatorMapScreen()

                    "Trip" -> FeatureScreen(
                        "TRIP PLANNER",
                        "Plan and manage your motorcycle adventures."
                    )

                    "Garage" -> FeatureScreen(
                        "BIKE GARAGE",
                        "Your motorcycle collection will appear here."
                    )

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
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp)
    ) {
        Text(
            "NAVIGATOR",
            color = Gold,
            style = MaterialTheme.typography.headlineLarge
        )

        Text(
            "RIDE • EXPLORE • CONNECT",
            color = White
        )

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
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 7.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = Color(0xFF292A2F)
        )
    ) {
        Text(title, color = Gold)
    }
}

@Composable
fun FeatureScreen(title: String, description: String) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp)
    ) {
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

@Composable
fun NavigatorMapScreen() {
    val context = androidx.compose.ui.platform.LocalContext.current

    var start by remember { mutableStateOf("") }
    var destination by remember { mutableStateOf("") }

    var status by remember {
        mutableStateOf("Enter destination to find a route")
    }

    var distanceText by remember { mutableStateOf("") }
    var durationText by remember { mutableStateOf("") }

    var loading by remember { mutableStateOf(false) }
    var routeFound by remember { mutableStateOf(false) }

    var location by remember { mutableStateOf<Location?>(null) }
    var gpsMarker by remember { mutableStateOf<Marker?>(null) }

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

    val permissionLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions()
        ) { result ->
            permissionGranted =
                result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                result[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        }

    DisposableEffect(permissionGranted) {
        if (permissionGranted) {
            val manager = context.getSystemService(
                Context.LOCATION_SERVICE
            ) as LocationManager

            val listener = object : LocationListener {
                override fun onLocationChanged(newLocation: Location) {
                    location = newLocation
                }
            }

            try {
                val provider = when {
                    manager.isProviderEnabled(
                        LocationManager.GPS_PROVIDER
                    ) -> LocationManager.GPS_PROVIDER

                    manager.isProviderEnabled(
                        LocationManager.NETWORK_PROVIDER
                    ) -> LocationManager.NETWORK_PROVIDER

                    else -> null
                }

                if (provider != null) {
                    manager.getLastKnownLocation(provider)?.let {
                        location = it
                    }

                    manager.requestLocationUpdates(
                        provider,
                        3000L,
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

    LaunchedEffect(location) {
        location?.let { current ->
            val point = GeoPoint(
                current.latitude,
                current.longitude
            )

            gpsMarker?.let {
                mapView.overlays.remove(it)
            }

            val marker = Marker(mapView).apply {
                position = point
                title = "You are here"
                setAnchor(
                    Marker.ANCHOR_CENTER,
                    Marker.ANCHOR_BOTTOM
                )
            }

            gpsMarker = marker
            mapView.overlays.add(marker)
            mapView.invalidate()
        }
    }

    DisposableEffect(mapView) {
        onDispose {
            mapView.onDetach()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {

        // FULL SCREEN MAP
        AndroidView(
            factory = { mapView },
            modifier = Modifier.fillMaxSize()
        )

        // TOP SEARCH PANEL
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(10.dp),
            shape = RoundedCornerShape(20.dp),
            color = Panel,
            shadowElevation = 8.dp
        ) {
            Column(
                modifier = Modifier.padding(12.dp)
            ) {

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        "NAVIGATOR",
                        color = Gold,
                        style = MaterialTheme.typography.titleLarge
                    )

                    Text(
                        "LIVE MAP",
                        color = White,
                        style = MaterialTheme.typography.labelMedium
                    )
                }

                Spacer(Modifier.height(10.dp))

                if (routeFound) {

                    // COLLAPSED SEARCH PANEL
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                "📍  ${if (start.isBlank()) "My Location" else start}",
                                color = White,
                                maxLines = 1
                            )

                            Spacer(Modifier.height(7.dp))

                            Text(
                                "🏁  $destination",
                                color = Gold,
                                maxLines = 1
                            )
                        }

                        TextButton(
                            onClick = {
                                routeFound = false
                                status = "Edit your route"
                            }
                        ) {
                            Text("EDIT", color = Gold)
                        }
                    }

                } else {

                    // EXPANDED SEARCH PANEL
                    OutlinedTextField(
                        value = start,
                        onValueChange = {
                            start = it
                            routeFound = false
                        },
                        label = {
                            Text("Starting Location")
                        },
                        placeholder = {
                            Text("Blank = My Current Location")
                        },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )

                    Spacer(Modifier.height(8.dp))

                    OutlinedTextField(
                        value = destination,
                        onValueChange = {
                            destination = it
                            routeFound = false
                        },
                        label = {
                            Text("Destination")
                        },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )

                    Spacer(Modifier.height(8.dp))

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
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
                                    location?.let { current ->
                                        mapView.controller.animateTo(
                                            GeoPoint(
                                                current.latitude,
                                                current.longitude
                                            )
                                        )
                                        mapView.controller.setZoom(16.0)
                                        status = "Current location updated"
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
                                } else if (
                                    start.isBlank() && location == null
                                ) {
                                    status = "Waiting for GPS. Press MY LOCATION first."
                                } else {
                                    loading = true
                                    status = "Searching route..."

                                    val startText = start.trim()
                                    val destinationText = destination.trim()
                                    val currentLocation = location

                                    Thread {
                                        try {
                                            fun findPlace(
                                                place: String
                                            ): Pair<Double, Double> {
                                                val query = URLEncoder.encode(
                                                    place,
                                                    "UTF-8"
                                                )

                                                val url = URL(
                                                    "https://nominatim.openstreetmap.org/search?format=jsonv2&limit=1&q=$query"
                                                )

                                                val connection =
                                                    url.openConnection() as HttpURLConnection

                                                connection.setRequestProperty(
                                                    "User-Agent",
                                                    "NAVIGATOR Android App"
                                                )

                                                connection.connectTimeout = 15000
                                                connection.readTimeout = 15000

                                                val response =
                                                    connection.inputStream
                                                        .bufferedReader()
                                                        .use { it.readText() }

                                                connection.disconnect()

                                                val results =
                                                    org.json.JSONArray(response)

                                                if (results.length() == 0) {
                                                    throw Exception(
                                                        "Location not found: $place"
                                                    )
                                                }

                                                val item =
                                                    results.getJSONObject(0)

                                                return Pair(
                                                    item.getString("lat").toDouble(),
                                                    item.getString("lon").toDouble()
                                                )
                                            }

                                            val from =
                                                if (startText.isBlank()) {
                                                    Pair(
                                                        currentLocation!!.latitude,
                                                        currentLocation.longitude
                                                    )
                                                } else {
                                                    findPlace(startText)
                                                }

                                            val to = findPlace(destinationText)

                                            val routeUrl = URL(
                                                "https://router.project-osrm.org/route/v1/driving/" +
                                                "${from.second},${from.first};${to.second},${to.first}?overview=full&geometries=geojson"
                                            )

                                            val connection =
                                                routeUrl.openConnection() as HttpURLConnection

                                            connection.connectTimeout = 20000
                                            connection.readTimeout = 20000

                                            val response =
                                                connection.inputStream
                                                    .bufferedReader()
                                                    .use { it.readText() }

                                            connection.disconnect()

                                            val json = JSONObject(response)

                                            if (json.getString("code") != "Ok") {
                                                throw Exception(
                                                    "Route service could not find a route"
                                                )
                                            }

                                            val routes =
                                                json.getJSONArray("routes")

                                            if (routes.length() == 0) {
                                                throw Exception("No route found")
                                            }

                                            val route =
                                                routes.getJSONObject(0)

                                            val distance =
                                                route.getDouble("distance") / 1000.0

                                            val duration =
                                                route.getDouble("duration") / 60.0

                                            val coordinates = route
                                                .getJSONObject("geometry")
                                                .getJSONArray("coordinates")

                                            val points =
                                                mutableListOf<GeoPoint>()

                                            for (i in 0 until coordinates.length()) {
                                                val coordinate =
                                                    coordinates.getJSONArray(i)

                                                points.add(
                                                    GeoPoint(
                                                        coordinate.getDouble(1),
                                                        coordinate.getDouble(0)
                                                    )
                                                )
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

                                                val originMarker =
                                                    Marker(mapView).apply {
                                                        position = GeoPoint(
                                                            from.first,
                                                            from.second
                                                        )
                                                        title = "Starting Location"
                                                    }

                                                val destinationMarker =
                                                    Marker(mapView).apply {
                                                        position = GeoPoint(
                                                            to.first,
                                                            to.second
                                                        )
                                                        title = "Destination"
                                                    }

                                                mapView.overlays.add(originMarker)
                                                mapView.overlays.add(destinationMarker)

                                                val current = location

                                                current?.let {
                                                    val currentMarker =
                                                        Marker(mapView).apply {
                                                            position = GeoPoint(
                                                                it.latitude,
                                                                it.longitude
                                                            )
                                                            title = "You are here"
                                                        }

                                                    gpsMarker = currentMarker
                                                    mapView.overlays.add(currentMarker)
                                                }

                                                mapView.controller.setCenter(
                                                    GeoPoint(
                                                        (from.first + to.first) / 2.0,
                                                        (from.second + to.second) / 2.0
                                                    )
                                                )

                                                mapView.controller.setZoom(8.0)
                                                mapView.invalidate()

                                                distanceText = String.format(
                                                    Locale.US,
                                                    "%.1f km",
                                                    distance
                                                )

                                                durationText = String.format(
                                                    Locale.US,
                                                    "%.0f min",
                                                    duration
                                                )

                                                status = "Route found"
                                                routeFound = true
                                                loading = false
                                            }

                                        } catch (e: Exception) {
                                            Handler(Looper.getMainLooper()).post {
                                                status =
                                                    "Route error: ${e.message}"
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

                    Spacer(Modifier.height(5.dp))

                    Text(
                        status,
                        color = Gold,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }

        // ROUTE SUMMARY AT BOTTOM AFTER SEARCH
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
                Column(
                    modifier = Modifier.padding(18.dp)
                ) {
                    Text(
                        "YOUR ROUTE",
                        color = Gold,
                        style = MaterialTheme.typography.titleMedium
                    )

                    Spacer(Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                "DISTANCE",
                                color = White.copy(alpha = 0.7f)
                            )
                            Text(
                                distanceText,
                                color = White,
                                style = MaterialTheme.typography.headlineSmall
                            )
                        }

                        Column {
                            Text(
                                "EST. TIME",
                                color = White.copy(alpha = 0.7f)
                            )
                            Text(
                                durationText,
                                color = Gold,
                                style = MaterialTheme.typography.headlineSmall
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    Text(
                        "Route preview • Driving estimate",
                        color = White.copy(alpha = 0.7f),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }

        // CURRENT LOCATION BUTTON
        Surface(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(
                    bottom = if (routeFound) 155.dp else 20.dp,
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
                        location?.let { current ->
                            mapView.controller.animateTo(
                                GeoPoint(
                                    current.latitude,
                                    current.longitude
                                )
                            )
                            mapView.controller.setZoom(16.0)
                            status = "Current location updated"
                        } ?: run {
                            status = "Waiting for GPS location..."
                        }
                    }
                }
            ) {
                Text("◎", color = Gold, style = MaterialTheme.typography.headlineMedium)
            }
        }
    }
}
