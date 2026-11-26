package com.familysafety.tracker.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.familysafety.tracker.data.model.MemberData
import com.familysafety.tracker.data.repository.FirebaseSafetyRepository
import com.familysafety.tracker.ui.theme.DangerRed
import com.familysafety.tracker.ui.theme.DangerRedLight
import com.familysafety.tracker.ui.theme.SafeGreen
import com.familysafety.tracker.ui.theme.SafeGreenLight
import com.familysafety.tracker.ui.theme.WarningOrange

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ParentDashboardScreen(
    onNavigateToScreenTime: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val connectedCode = remember { mutableStateOf(FirebaseSafetyRepository.getConnectedCloudId(context) ?: "") }
    var inputCode by remember { mutableStateOf("") }
    var showConnectDialog by remember { mutableStateOf(connectedCode.value.isBlank()) }

    val membersFlow = remember(connectedCode.value) { FirebaseSafetyRepository.observeFamilyMembers(context) }
    val members by membersFlow.collectAsState(initial = emptyList())
    val geofences = remember { FirebaseSafetyRepository.getPresetGeofences() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Family Safe Dashboard",
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp
                        )
                        Text(
                            text = if (connectedCode.value.isNotBlank()) "Connected to: ${connectedCode.value.take(12)}..." else "Not paired yet",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (connectedCode.value.isNotBlank()) SafeGreen else Color.Gray
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { showConnectDialog = true }) {
                        Icon(
                            imageVector = Icons.Default.Link,
                            contentDescription = "Pair Code",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(onClick = onNavigateToScreenTime) {
                        Icon(
                            imageVector = Icons.Default.Analytics,
                            contentDescription = "Screen Time",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            )
        }
    ) { paddingValues ->
        LazyColumn(
            modifier = modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Pairing Card if not connected
            if (connectedCode.value.isBlank()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f))
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.QrCodeScanner, contentDescription = "Pair", tint = MaterialTheme.colorScheme.primary)
                                Spacer(modifier = Modifier.width(10.dp))
                                Text("Connect to Sister's Phone", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                "Enter the Family Sharing Code shown on Sister's phone to view her live location & battery.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.DarkGray
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            OutlinedTextField(
                                value = inputCode,
                                onValueChange = { inputCode = it },
                                label = { Text("Enter Sharing Code") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Button(
                                onClick = {
                                    if (inputCode.isNotBlank()) {
                                        FirebaseSafetyRepository.setConnectedCloudId(context, inputCode.trim())
                                        connectedCode.value = inputCode.trim()
                                        showConnectDialog = false
                                        Toast.makeText(context, "Connected successfully!", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text("Connect Live Tracking")
                            }
                        }
                    }
                }
            }

            // SOS Alert Banner if triggered
            val sosMember = members.firstOrNull { it.sosActive }
            if (sosMember != null) {
                item {
                    SosAlertBanner(member = sosMember, onCallClicked = {
                        openDialer(context, "112")
                    })
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Live Family Members",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    if (connectedCode.value.isNotBlank()) {
                        TextButton(onClick = { showConnectDialog = true }) {
                            Text("Change Code")
                        }
                    }
                }
            }

            if (members.isEmpty() && connectedCode.value.isNotBlank()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp))
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text("Fetching live coordinates...", fontWeight = FontWeight.Bold)
                                Text("Waiting for sister's phone to push update.", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                            }
                        }
                    }
                }
            }

            items(members) { member ->
                MemberStatusCard(member = member, onNavigateClicked = {
                    openGoogleMaps(context, member.latitude, member.longitude, member.name)
                })
            }

            item {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Preset Safe Zones (Geofencing)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            items(geofences) { zone ->
                GeofenceZoneCard(zoneName = zone.name, radiusMeters = zone.radiusMeters.toInt())
            }
        }
    }

    if (showConnectDialog && connectedCode.value.isNotBlank()) {
        AlertDialog(
            onDismissRequest = { showConnectDialog = false },
            title = { Text("Connected Family Code") },
            text = {
                Column {
                    Text("Current active sharing code:")
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(connectedCode.value, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = inputCode,
                        onValueChange = { inputCode = it },
                        label = { Text("New Sharing Code") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (inputCode.isNotBlank()) {
                        FirebaseSafetyRepository.setConnectedCloudId(context, inputCode.trim())
                        connectedCode.value = inputCode.trim()
                    }
                    showConnectDialog = false
                }) {
                    Text("Update Code")
                }
            },
            dismissButton = {
                TextButton(onClick = { showConnectDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
fun SosAlertBanner(member: MemberData, onCallClicked: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = DangerRedLight),
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Warning,
                contentDescription = "Emergency SOS",
                tint = DangerRed,
                modifier = Modifier.size(40.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "EMERGENCY SOS ALERT",
                    fontWeight = FontWeight.ExtraBold,
                    color = DangerRed,
                    fontSize = 16.sp
                )
                Text(
                    text = "${member.name} pressed Emergency SOS button!",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Button(
                onClick = onCallClicked,
                colors = ButtonDefaults.buttonColors(containerColor = DangerRed),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text("Emergency Call")
            }
        }
    }
}

@Composable
fun MemberStatusCard(
    member: MemberData,
    onNavigateClicked: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Person,
                            contentDescription = member.name,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = member.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (member.isOnline) "🟢 Live Online" else "⚪ Offline (Last Known)",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (member.isOnline) SafeGreen else Color.Gray
                        )
                    }
                }

                BatteryBadge(percent = member.batteryPercent, isCharging = member.isCharging)
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Location details
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Place,
                    contentDescription = "Place",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (member.currentPlace.isNotBlank() && member.currentPlace != "Unknown") {
                        member.currentPlace
                    } else {
                        "Lat: %.4f, Lng: %.4f".format(member.latitude, member.longitude)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Time and movement info
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Activity: ${member.currentActivity}",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.Gray
                )
                Text(
                    text = formatTimeAgo(member.lastUpdatedTimestamp),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.Gray
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onNavigateClicked,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Icon(imageVector = Icons.Default.Navigation, contentDescription = "View Map", modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("View on Google Maps")
                }
            }
        }
    }
}

@Composable
fun BatteryBadge(percent: Int, isCharging: Boolean) {
    val badgeColor = when {
        percent <= 20 -> DangerRed
        percent <= 40 -> WarningOrange
        else -> SafeGreen
    }

    Surface(
        color = badgeColor.copy(alpha = 0.15f),
        shape = RoundedCornerShape(20.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (isCharging) Icons.Default.BatteryChargingFull else Icons.Default.BatteryStd,
                contentDescription = "Battery",
                tint = badgeColor,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = "$percent%",
                color = badgeColor,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp
            )
        }
    }
}

@Composable
fun GeofenceZoneCard(zoneName: String, radiusMeters: Int) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Shield,
                    contentDescription = "Safe Zone",
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(text = zoneName, fontWeight = FontWeight.SemiBold)
                    Text(
                        text = "Safe boundary radius: ${radiusMeters}m",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.Gray
                    )
                }
            }
            Text(
                text = "Active",
                color = SafeGreen,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.labelSmall
            )
        }
    }
}

private fun openGoogleMaps(context: Context, lat: Double, lng: Double, label: String) {
    val uri = Uri.parse("geo:$lat,$lng?q=$lat,$lng($label)")
    val intent = Intent(Intent.ACTION_VIEW, uri)
    intent.setPackage("com.google.android.apps.maps")
    try {
        context.startActivity(intent)
    } catch (e: Exception) {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://maps.google.com/?q=$lat,$lng")))
    }
}

private fun openDialer(context: Context, number: String) {
    val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number"))
    context.startActivity(intent)
}

private fun formatTimeAgo(timestamp: Long): String {
    val diff = System.currentTimeMillis() - timestamp
    val minutes = diff / (1000 * 60)
    return when {
        minutes < 1 -> "Just now"
        minutes < 60 -> "$minutes min ago"
        else -> "${minutes / 60} hr ago"
    }
}
