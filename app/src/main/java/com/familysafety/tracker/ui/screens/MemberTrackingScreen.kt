package com.familysafety.tracker.ui.screens

import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.familysafety.tracker.data.repository.FirebaseSafetyRepository
import com.familysafety.tracker.service.LocationTrackingService
import com.familysafety.tracker.ui.theme.DangerRed
import com.familysafety.tracker.ui.theme.SafeGreen
import com.familysafety.tracker.ui.theme.SafeGreenLight
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MemberTrackingScreen(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val prefs = remember { context.getSharedPreferences("family_safe_prefs", Context.MODE_PRIVATE) }

    var isTrackingEnabled by remember {
        mutableStateOf(prefs.getBoolean("is_tracking_enabled", false))
    }
    var isSosActive by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Family Safe Protection", fontWeight = FontWeight.Bold) }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                // Large status orb
                Box(
                    modifier = Modifier
                        .size(110.dp)
                        .clip(CircleShape)
                        .background(if (isTrackingEnabled) SafeGreenLight else Color(0xFFEEEEEE)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isTrackingEnabled) Icons.Default.Shield else Icons.Default.ShieldMoon,
                        contentDescription = "Status",
                        tint = if (isTrackingEnabled) SafeGreen else Color.Gray,
                        modifier = Modifier.size(56.dp)
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = if (isTrackingEnabled) "Live Protection Active" else "Protection Paused",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isTrackingEnabled) SafeGreen else Color.DarkGray
                )

                Text(
                    text = if (isTrackingEnabled) {
                        "Your location is being securely updated for your family with battery-saver optimization."
                    } else {
                        "Tap below to start sharing your location safely with parents."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    color = Color.Gray,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )

                Spacer(modifier = Modifier.height(20.dp))

                // Switch to Toggle Location Sharing
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("Share Location with Parents", fontWeight = FontWeight.Bold)
                            Text(
                                "Autostarts on phone reboot",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.Gray
                            )
                        }
                        Switch(
                            checked = isTrackingEnabled,
                            onCheckedChange = { enable ->
                                isTrackingEnabled = enable
                                toggleTrackingService(context, enable)
                            }
                        )
                    }
                }
            }

            // Emergency SOS Button Section
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (isSosActive) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFFFEBEE))
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                "🚨 SOS ALERT ACTIVE",
                                color = DangerRed,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                "Emergency alert broadcasted to parents.",
                                style = MaterialTheme.typography.bodySmall,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = {
                                    isSosActive = false
                                    coroutineScope.launch {
                                        FirebaseSafetyRepository.clearSOS(context)
                                    }
                                }
                            ) {
                                Text("Cancel SOS Alert")
                            }
                        }
                    }
                }

                Button(
                    onClick = {
                        isSosActive = true
                        triggerSosAction(context)
                        coroutineScope.launch {
                            FirebaseSafetyRepository.triggerSOS(context, "Emergency SOS triggered from University Campus!")
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(60.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = DangerRed),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Icon(imageVector = Icons.Default.Warning, contentDescription = "SOS", modifier = Modifier.size(24.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "EMERGENCY SOS",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Press in an emergency to alert parents with high-precision GPS immediately.",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.Gray,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

private fun toggleTrackingService(context: Context, start: Boolean) {
    val intent = Intent(context, LocationTrackingService::class.java).apply {
        action = if (start) LocationTrackingService.ACTION_START else LocationTrackingService.ACTION_STOP
    }
    if (start) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(intent)
        } else {
            context.startService(intent)
        }
        Toast.makeText(context, "Family Safe Protection Started", Toast.LENGTH_SHORT).show()
    } else {
        context.stopService(intent)
        Toast.makeText(context, "Protection Paused", Toast.LENGTH_SHORT).show()
    }
}

private fun triggerSosAction(context: Context) {
    val intent = Intent(context, LocationTrackingService::class.java).apply {
        action = LocationTrackingService.ACTION_SOS_TRIGGER
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        context.startForegroundService(intent)
    } else {
        context.startService(intent)
    }
    Toast.makeText(context, "🚨 SOS Alert Sent to Parents!", Toast.LENGTH_LONG).show()
}
