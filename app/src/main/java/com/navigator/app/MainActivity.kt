
package com.navigator.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Black = Color(0xFF101114)
private val Gold = Color(0xFFD6A84F)
private val CardColor = Color(0xFF202228)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { NavigatorApp() }
    }
}

@Composable
fun NavigatorApp() {
    var tab by remember { mutableStateOf("Home") }

    val features = listOf(
        "🗺️ Live Map",
        "🧭 Plan a Trip",
        "🏍️ My Garage",
        "📊 Bike Dashboard",
        "👥 Riding Groups",
        "💬 Chat"
    )

    MaterialTheme(
        colorScheme = darkColorScheme(primary = Gold)
    ) {
        Scaffold(
            containerColor = Black,
            bottomBar = {
                NavigationBar(containerColor = CardColor) {
                    listOf("Home", "Map", "Trips", "Garage", "Profile")
                        .forEach { item ->
                            NavigationBarItem(
                                selected = tab == item,
                                onClick = { tab = item },
                                icon = { Text("●") },
                                label = { Text(item) }
                            )
                        }
                }
            }
        ) { padding ->
            Column(
                Modifier.fillMaxSize()
                    .background(Black)
                    .padding(padding)
                    .padding(20.dp)
            ) {
                Text(
                    "NAVIGATOR",
                    color = Gold,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Black
                )

                Text(
                    "RIDE • EXPLORE • CONNECT",
                    color = Color.LightGray,
                    fontSize = 11.sp
                )

                Spacer(Modifier.height(24.dp))

                Text(
                    "Welcome, Rider",
                    color = Color.White,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold
                )

                Spacer(Modifier.height(16.dp))

                Button(
                    onClick = { tab = "Map" },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Gold
                    )
                ) {
                    Text("Explore Map", color = Black)
                }

                Spacer(Modifier.height(20.dp))

                Text(
                    tab,
                    color = Color.White,
                    fontSize = 20.sp
                )

                Spacer(Modifier.height(12.dp))

                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(features) { feature ->
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = CardColor
                            ),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Box(
                                Modifier.fillMaxWidth()
                                    .height(110.dp)
                                    .padding(12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    feature,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
