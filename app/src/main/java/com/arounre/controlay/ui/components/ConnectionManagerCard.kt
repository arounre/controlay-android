package com.arounre.controlay.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.arounre.controlay.data.model.ReceiverInfo

@Composable
fun ConnectionManagerCard(
    isManualMode: Boolean,
    onModeChange: (Boolean) -> Unit,
    discoveredServers: List<ReceiverInfo>,
    selectedServer: ReceiverInfo?,
    onServerSelect: (ReceiverInfo) -> Unit,
    ipAddress: String,
    onIpAddressChange: (String) -> Unit,
    isIpAddressValid: Boolean,
    port: String,
    onPortChange: (String) -> Unit,
    isPortValid: Boolean
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column {
            // Tabs
            TabRow(selectedTabIndex = if (isManualMode) 1 else 0) {
                Tab(
                    selected = !isManualMode,
                    onClick = { onModeChange(false) },
                    text = { Text("Scan") },
                    icon = { Icon(Icons.Default.Radar, contentDescription = null) }
                )
                Tab(
                    selected = isManualMode,
                    onClick = { onModeChange(true) },
                    text = { Text("Manual") },
                    icon = { Icon(Icons.Default.Edit, contentDescription = null) }
                )
            }

            // Content
            Box(modifier = Modifier.padding(16.dp)) {
                if (!isManualMode) {
                    // Scanning View
                    if (discoveredServers.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(32.dp))
                            Spacer(modifier = Modifier.height(16.dp))
                            Text("Scanning for receivers...", color = MaterialTheme.colorScheme.secondary)
                            Text("(255.255.255.255:8888)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Discovered Receivers:", style = MaterialTheme.typography.labelMedium)
                            discoveredServers.forEach { server ->
                                DiscoveredServerItem(
                                    server = server,
                                    isSelected = selectedServer?.ip == server.ip && selectedServer?.port == server.port,
                                    onClick = { onServerSelect(server) }
                                )
                            }
                        }
                    }
                } else {
                    // Manual View
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(
                            value = ipAddress,
                            onValueChange = onIpAddressChange,
                            label = { Text("Target IP Address") },
                            singleLine = true,
                            isError = !isIpAddressValid,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = port,
                            onValueChange = onPortChange,
                            label = { Text("Target Port") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            isError = !isPortValid,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun DiscoveredServerItem(server: ReceiverInfo, isSelected: Boolean, onClick: () -> Unit) {
    val borderColor = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent
    val backgroundColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface
    val textColor = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
    val borderStroke = if (isSelected) BorderStroke(2.dp, borderColor) else null

    OutlinedCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.outlinedCardColors(
            containerColor = backgroundColor,
        ),
        border = borderStroke ?: CardDefaults.outlinedCardBorder()
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = server.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = textColor
                )
                Text(
                    text = "${server.ip}:${server.port}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isSelected) textColor.copy(alpha = 0.8f) else MaterialTheme.colorScheme.secondary
                )
            }
            if (isSelected) {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = "Selected",
                    modifier = Modifier.size(24.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}