package com.navigator.app

import android.content.Intent
import android.net.Uri
import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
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

private val Black = Color(0xFF101114)
private val Gold = Color(0xFFD6A84F)
private val White = Color(0xFFFFFFFF)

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

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                when (selectedTab) {
                    "Home" -> HomeScreen(
                        onOpen = { selectedTab = it }
                    )

                    "Map" -> NavigatorLiveMap()

                    "Trip" -> TripPlannerScreen()
                    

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
            color = White,
            style = MaterialTheme.typography.bodyMedium
        )

        Spacer(modifier = Modifier.height(25.dp))

        Text(
            "WELCOME RIDER",
            color = Gold,
            style = MaterialTheme.typography.titleLarge
        )

        Spacer(modifier = Modifier.height(20.dp))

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

var navigatorOpenScreen: ((String) -> Unit)? = null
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

        Spacer(modifier = Modifier.height(15.dp))

        Text(description, color = White)

        Spacer(modifier = Modifier.height(10.dp))

        Text("COMING SOON", color = Gold)
    }
}

@Composable
fun TripPlannerScreen() {
    val context = androidx.compose.ui.platform.LocalContext.current

    var tripName by remember { mutableStateOf("") }
    var start by remember { mutableStateOf("") }
    var destination by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }

    Column(
        Modifier
            .fillMaxSize()
            .padding(20.dp)
    ) {
        Text(
            "NAVIGATOR TRIP PLANNER",
            color = Gold,
            style = MaterialTheme.typography.headlineMedium
        )

        Spacer(Modifier.height(20.dp))

        OutlinedTextField(
            value = tripName,
            onValueChange = { tripName = it },
            label = { Text("Trip Name") },
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(12.dp))

        OutlinedTextField(
            value = start,
            onValueChange = { start = it },
            label = { Text("Starting Location") },
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(12.dp))

        OutlinedTextField(
            value = destination,
            onValueChange = { destination = it },
            label = { Text("Destination") },
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(20.dp))

        Button(
            onClick = {
                if (start.isNotBlank() && destination.isNotBlank()) {
                    val uri = Uri.parse(
                        "https://www.google.com/maps/dir/"
                    ).buildUpon()
                        .appendQueryParameter("api", "1")
                        .appendQueryParameter("origin", start)
                        .appendQueryParameter("destination", destination)
                        .appendQueryParameter("travelmode", "driving")
                        .build()

                    val intent = Intent(Intent.ACTION_VIEW, uri)
                    context.startActivity(intent)

                    message = "Opening Google Maps..."
                } else {
                    message = "Enter Starting Location and Destination"
                }
            },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(
                containerColor = Gold
            )
        ) {
            Text("OPEN NAVIGATION", color = Black)
        }

        if (message.isNotEmpty()) {
            Spacer(Modifier.height(15.dp))
            Text(message, color = Gold)
        }
    }
}


@Composable
fun NavigatorLiveMap() {
    val context = androidx.compose.ui.platform.LocalContext.current

    var location by remember { mutableStateOf<Location?>(null) }

    var permissionGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.ACCESS_COARSE_LOCATION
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
                    manager.isProviderEnabled(LocationManager.GPS_PROVIDER) ->
                        LocationManager.GPS_PROVIDER
                    manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) ->
                        LocationManager.NETWORK_PROVIDER
                    else -> null
                }

                if (provider != null) {
                    manager.requestLocationUpdates(
                        provider, 3000L, 5f, listener, Looper.getMainLooper()
                    )
                }
            } catch (_: SecurityException) {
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
            val point = GeoPoint(current.latitude, current.longitude)
            mapView.controller.animateTo(point)
            mapView.controller.setZoom(16.0)
            mapView.overlays.removeAll { it is Marker }

            val marker = Marker(mapView).apply {
                position = point
                title = "You are here"
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
            }

            mapView.overlays.add(marker)
            mapView.invalidate()
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Text(
            "NAVIGATOR • LIVE MAP",
            color = Gold,
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(16.dp)
        )

        AndroidView(
            factory = { mapView },
            modifier = Modifier.weight(1f).fillMaxWidth()
        )

        Button(
            onClick = {
                if (permissionGranted) {
                    location?.let { current ->
                        mapView.controller.animateTo(
                            GeoPoint(current.latitude, current.longitude)
                        )
                        mapView.controller.setZoom(16.0)
                    }
                } else {
                    permissionLauncher.launch(
                        arrayOf(
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                        )
                    )
                }
            },
            colors = ButtonDefaults.buttonColors(containerColor = Gold),
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Text("MY CURRENT LOCATION", color = Black)
        }
    }
}
