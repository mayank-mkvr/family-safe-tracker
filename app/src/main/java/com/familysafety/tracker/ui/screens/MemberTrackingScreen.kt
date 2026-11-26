package com.familysafety.tracker.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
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
import com.familysafety.tracker.data.repository.SafetyCloudClient
import com.familysafety.tracker.service.LocationTrackingService
import com.familysafety.tracker.ui.theme.DangerRed
import com.familysafety.tracker.ui.theme.SafeGreen
import com.familysafety.tracker.ui.theme.SafeGreenLight
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    var sharingCode by remember { mutableStateOf(SafetyCloudClient.getSavedCloudId(context) ?: "") }
    var isGeneratingCode by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (sharingCode.isBlank()) {
            isGeneratingCode = true
            val member = FirebaseSafetyRepository.getLocalLastKnownLocation(context)
            val code = SafetyCloudClient.createOrGetRoom(context, member)
            if (code != null) {
                sharingCode = code
            }
            isGeneratingCode = false
        }
    }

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
                        .size(90.dp)
                        .clip(CircleShape)
                        .background(if (isTrackingEnabled) SafeGreenLight else Color(0xFFEEEEEE)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isTrackingEnabled) Icons.Default.Shield else Icons.Default.ShieldMoon,
                        contentDescription = "Status",
                        tint = if (isTrackingEnabled) SafeGreen else Color.Gray,
                        modifier = Modifier.size(48.dp)
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = if (isTrackingEnabled) "Live Protection Active" else "Protection Paused",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isTrackingEnabled) SafeGreen else Color.DarkGray
                )

                Text(
                    text = if (isTrackingEnabled) {
                        "GPS & battery level are securely synced to your family circle in real-time."
                    } else {
                        "Turn on to start sharing live location safely with parents."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center,
                    color = Color.Gray,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )

                Spacer(modifier = Modifier.height(14.dp))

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

                Spacer(modifier = Modifier.height(14.dp))

                // Family Sharing Code Card (To connect to Parent Phone)
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Your Family Sharing Code",
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.titleSmall
                            )
                            Icon(
                                imageVector = Icons.Default.ShareLocation,
                                contentDescription = "Share Code",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Give this code to your parents so their app can view your live location:",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.DarkGray
                        )
                        Spacer(modifier = Modifier.height(10.dp))

                        if (isGeneratingCode) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp))
                        } else {
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = sharingCode.ifBlank { "Connecting..." },
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 13.sp,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    IconButton(
                                        onClick = {
                                            copyToClipboard(context, sharingCode)
                                            Toast.makeText(context, "Code copied to clipboard!", Toast.LENGTH_SHORT).show()
                                        },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.ContentCopy,
                                            contentDescription = "Copy",
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            OutlinedButton(
                                onClick = {
                                    shareViaWhatsApp(context, sharingCode)
                                },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Icon(imageVector = Icons.Default.Share, contentDescription = "Share", modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Send Code to Parents")
                            }
                        }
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
                            modifier = Modifier.padding(14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                "🚨 SOS ALERT BROADCASTING",
                                color = DangerRed,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                "Emergency alert broadcasted live to parents.",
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
                        .height(56.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = DangerRed),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(imageVector = Icons.Default.Warning, contentDescription = "SOS", modifier = Modifier.size(24.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "EMERGENCY SOS",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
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

private fun copyToClipboard(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val clip = ClipData.newPlainText("Family Code", text)
    clipboard.setPrimaryClip(clip)
}

private fun shareViaWhatsApp(context: Context, code: String) {
    val sendIntent = Intent().apply {
        action = Intent.ACTION_SEND
        putExtra(Intent.EXTRA_TEXT, "Hi, connect to my Family Safe Tracker using this code: $code")
        type = "text/plain"
    }
    val shareIntent = Intent.createChooser(sendIntent, "Share Family Code")
    context.startActivity(shareIntent)
}
