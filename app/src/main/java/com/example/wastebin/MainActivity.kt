
package com.example.wastebin

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.google.firebase.database.*

data class WasteBin(
    val id: String,
    val fillLevel: Int,
    val status: String,
    val latitude: Double,
    val longitude: Double,
    val collected: Boolean
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            MaterialTheme {
                SmartWasteApp()
            }
        }
    }
}

@Composable
fun SmartWasteApp() {

    var selectedRole by remember { mutableStateOf<String?>(null) }

    if (selectedRole == null) {
        WelcomeScreen { role ->
            selectedRole = role
        }
    } else {
        DashboardScreen(
            role = selectedRole!!,
            onBack = { selectedRole = null }
        )
    }
}

// FIRST SCREEN: ROLE SELECTION

@Composable
fun WelcomeScreen(onSelectRole: (String) -> Unit) {

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {

        Text("🌱", style = MaterialTheme.typography.displayLarge)

        Text(
            "SMART WASTE",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.primary
        )

        Text(
            "MANAGEMENT SYSTEM",
            style = MaterialTheme.typography.titleLarge
        )

        Spacer(Modifier.height(12.dp))

        Text(
            "Cleaner cities, smarter collection.",
            style = MaterialTheme.typography.bodyMedium
        )

        Spacer(Modifier.height(35.dp))

        Text(
            "Welcome!",
            style = MaterialTheme.typography.headlineSmall
        )

        Text(
            "Please select your role to continue",
            style = MaterialTheme.typography.bodyMedium
        )

        Spacer(Modifier.height(24.dp))

        RoleButton(
            emoji = "👤",
            title = "USER",
            description = "Find nearby waste bins and check their status"
        ) {
            onSelectRole("User")
        }

        RoleButton(
            emoji = "🛡️",
            title = "ADMIN",
            description = "Monitor all bins and collection activities"
        ) {
            onSelectRole("Admin")
        }

        RoleButton(
            emoji = "🚛",
            title = "WASTE COLLECTOR",
            description = "View pending tasks and collect waste"
        ) {
            onSelectRole("Collector")
        }

        Spacer(Modifier.height(25.dp))

        Text(
            "Together for a cleaner environment 🌍",
            style = MaterialTheme.typography.bodySmall
        )
    }
}

@Composable
fun RoleButton(
    emoji: String,
    title: String,
    description: String,
    onClick: () -> Unit
) {

    Card(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 7.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {

        Row(
            modifier = Modifier.padding(17.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {

            Text(emoji, style = MaterialTheme.typography.headlineMedium)

            Spacer(Modifier.width(15.dp))

            Column(modifier = Modifier.weight(1f)) {

                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium
                )

                Text(
                    description,
                    style = MaterialTheme.typography.bodySmall
                )
            }

            Text("›", style = MaterialTheme.typography.headlineMedium)
        }
    }
}

// DASHBOARD SCREEN

@Composable
fun DashboardScreen(
    role: String,
    onBack: () -> Unit
) {

    val context = LocalContext.current

    val bins = remember { mutableStateListOf<WasteBin>() }

    var errorMessage by remember { mutableStateOf("") }
    var userLocation by remember { mutableStateOf<Location?>(null) }

    var hasPermission by remember {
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

    val permissionLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions()
        ) { result ->
            hasPermission =
                result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                        result[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        }

    // LOCATION

    DisposableEffect(hasPermission, role) {

        if (!hasPermission || role != "User") {
            onDispose { }
        } else {

            val manager = context.getSystemService(
                Context.LOCATION_SERVICE
            ) as LocationManager

            val listener = object : LocationListener {
                override fun onLocationChanged(location: Location) {
                    userLocation = location
                }
            }

            try {
                listOf(
                    LocationManager.GPS_PROVIDER,
                    LocationManager.NETWORK_PROVIDER
                ).forEach { provider ->

                    if (manager.isProviderEnabled(provider)) {

                        manager.getLastKnownLocation(provider)?.let {
                            userLocation = it
                        }

                        manager.requestLocationUpdates(
                            provider,
                            5000L,
                            10f,
                            listener
                        )
                    }
                }
            } catch (e: SecurityException) {
                errorMessage = "Location permission required"
            }

            onDispose {
                manager.removeUpdates(listener)
            }
        }
    }

    // FIREBASE REALTIME DATABASE

    DisposableEffect(Unit) {

        val reference = FirebaseDatabase.getInstance(
            "https://smart-waste-management-f0bf3-default-rtdb.firebaseio.com/"
        ).getReference("WasteBins")

        val listener = object : ValueEventListener {

            override fun onDataChange(snapshot: DataSnapshot) {

                bins.clear()

                snapshot.children.forEach { item ->

                    val level = item.child("fillLevel")
                        .getValue(Long::class.java)?.toInt() ?: 0

                    val status = item.child("status")
                        .getValue(String::class.java) ?: "NORMAL"

                    val latitude = item.child("latitude")
                        .getValue(Double::class.java) ?: 0.0

                    val longitude = item.child("longitude")
                        .getValue(Double::class.java) ?: 0.0

                    val collected = item.child("collected")
                        .getValue(Boolean::class.java) ?: false

                    bins.add(
                        WasteBin(
                            item.key ?: "Unknown",
                            level,
                            status,
                            latitude,
                            longitude,
                            collected
                        )
                    )
                }

                errorMessage = ""
            }

            override fun onCancelled(error: DatabaseError) {
                errorMessage = error.message
            }
        }

        reference.addValueEventListener(listener)

        onDispose {
            reference.removeEventListener(listener)
        }
    }

    val fullBins = bins.count {
        it.fillLevel >= 80 && !it.collected
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(18.dp)
    ) {

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {

            Text(
                "🌱 Smart Waste",
                style = MaterialTheme.typography.titleLarge
            )

            TextButton(onClick = onBack) {
                Text("Change Role")
            }
        }

        Spacer(Modifier.height(15.dp))

        Text(
            "$role Dashboard",
            style = MaterialTheme.typography.headlineMedium
        )

        Text("Welcome, $role!")

        Spacer(Modifier.height(20.dp))

        // SUMMARY

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {

            SummaryCard("Total Bins", "${bins.size}", Modifier.weight(1f))

            SummaryCard("Full Bins", "$fullBins", Modifier.weight(1f))
        }

        Spacer(Modifier.height(22.dp))

        when (role) {

            "User" -> {

                Text(
                    "📍 Nearby Waste Bins",
                    style = MaterialTheme.typography.titleLarge
                )

                Spacer(Modifier.height(8.dp))

                if (!hasPermission) {

                    Button(
                        onClick = {
                            permissionLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                )
                            )
                        }
                    ) {
                        Text("Enable My Location")
                    }

                } else if (userLocation == null) {

                    Text("Finding your location...")

                } else {

                    Text("Bins sorted by distance from you")
                }

                val nearby = bins.sortedBy { bin ->

                    if (userLocation == null ||
                        bin.latitude == 0.0 ||
                        bin.longitude == 0.0
                    ) {
                        Float.MAX_VALUE
                    } else {
                        val destination = Location("bin").apply {
                            latitude = bin.latitude
                            longitude = bin.longitude
                        }

                        userLocation!!.distanceTo(destination)
                    }
                }

                nearby.forEach { bin ->

                    val distance = userLocation?.let { location ->

                        if (bin.latitude == 0.0 ||
                            bin.longitude == 0.0
                        ) null
                        else {
                            val destination = Location("bin").apply {
                                latitude = bin.latitude
                                longitude = bin.longitude
                            }
                            location.distanceTo(destination)
                        }
                    }

                    BinCard(bin, distance, null)
                }
            }

            "Admin" -> {

                Text(
                    "📊 All Waste Bins",
                    style = MaterialTheme.typography.titleLarge
                )

                Text("Monitor waste levels and collection status.")

                bins.forEach { bin ->
                    BinCard(bin, null, null)
                }
            }

            "Collector" -> {

                Text(
                    "🚛 Collection Tasks",
                    style = MaterialTheme.typography.titleLarge
                )

                Text("Pending tasks: $fullBins")

                bins.filter {
                    it.fillLevel >= 80 && !it.collected
                }.forEach { bin ->

                    BinCard(bin, null) {

                        FirebaseDatabase.getInstance(
                            "https://smart-waste-management-f0bf3-default-rtdb.firebaseio.com/"
                        ).getReference("WasteBins")
                            .child(bin.id)
                            .updateChildren(
                                mapOf(
                                    "fillLevel" to 0,
                                    "status" to "NORMAL",
                                    "collected" to true
                                )
                            )
                    }
                }
            }
        }

        if (errorMessage.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Text(
                errorMessage,
                color = MaterialTheme.colorScheme.error
            )
        }

        Spacer(Modifier.height(25.dp))

        Text("🌍 Keep your surroundings clean!")
    }
}

// SUMMARY CARD

@Composable
fun SummaryCard(
    heading: String,
    value: String,
    modifier: Modifier = Modifier
) {

    Card(modifier = modifier) {
        Column(Modifier.padding(15.dp)) {

            Text(heading)

            Text(
                value,
                style = MaterialTheme.typography.headlineMedium
            )
        }
    }
}

// BIN CARD

@Composable
fun BinCard(
    bin: WasteBin,
    distance: Float?,
    onCollect: (() -> Unit)?
) {

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 7.dp)
    ) {

        Column(Modifier.padding(16.dp)) {

            Text(
                bin.id,
                style = MaterialTheme.typography.titleLarge
            )

            Text("Fill Level: ${bin.fillLevel}%")

            LinearProgressIndicator(
                progress = bin.fillLevel.coerceIn(0, 100) / 100f,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 9.dp)
            )

            Text(
                if (bin.collected) "COLLECTED"
                else if (bin.fillLevel >= 80) "FULL - COLLECTION REQUIRED"
                else "NORMAL"
            )

            if (distance != null) {
                Text(
                    if (distance < 1000)
                        "Distance: ${distance.toInt()} metres"
                    else
                        "Distance: ${"%.2f".format(distance / 1000)} km"
                )
            }

            if (bin.fillLevel >= 80 && !bin.collected) {
                Text(
                    "⚠ Collection required",
                    color = MaterialTheme.colorScheme.error
                )
            }

            if (onCollect != null) {

                Spacer(Modifier.height(10.dp))

                Button(onClick = onCollect) {
                    Text("Mark as Collected")
                }
            }
        }
    }
}
