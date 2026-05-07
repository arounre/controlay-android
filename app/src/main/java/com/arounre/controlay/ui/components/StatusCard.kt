package com.arounre.controlay.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.arounre.controlay.ui.PlayerSlotInfo

@Composable
fun StatusCard(
    isControllerDetected: Boolean,
    slotInfoMap: Map<Int, PlayerSlotInfo>,
    slotMapping: Map<Int, Int>,
    isRelaying: Boolean,
    onSlotChange: (localSlotId: Int, newNetworkSlotId: Int) -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            StatusHeader(isControllerDetected)

            AnimatedVisibility(visible = isControllerDetected && slotInfoMap.isNotEmpty()) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                    slotInfoMap.entries.sortedBy { it.key }.forEach { (localSlotId, info) ->
                        val networkSlot = slotMapping[localSlotId] ?: localSlotId

                        PlayerSlotRow(
                            networkSlot = networkSlot,
                            info = info,
                            isRelaying = isRelaying,
                            onDecreaseSlot = { onSlotChange(localSlotId, networkSlot - 1) },
                            onIncreaseSlot = { onSlotChange(localSlotId, networkSlot + 1) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusHeader(isControllerDetected: Boolean) {
    val statusColor = if (isControllerDetected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
    val statusText = if (isControllerDetected) "Controller Connected" else "No Controller Detected"

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .size(12.dp)
                .clip(CircleShape)
                .background(statusColor)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = statusText,
            color = statusColor,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun PlayerSlotRow(
    networkSlot: Int,
    info: PlayerSlotInfo,
    isRelaying: Boolean,
    onDecreaseSlot: () -> Unit,
    onIncreaseSlot: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Left Side: Player Controls & Name Tooltip
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (!isRelaying) {
                IconButton(
                    onClick = onDecreaseSlot,
                    enabled = networkSlot > 0,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(Icons.Default.ChevronLeft, contentDescription = "Decrease Slot")
                }
            }

            PlayerNameWithTooltip(
                networkSlot = networkSlot,
                deviceNames = info.deviceNames
            )

            if (!isRelaying) {
                IconButton(
                    onClick = onIncreaseSlot,
                    enabled = networkSlot < 3,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(Icons.Default.ChevronRight, contentDescription = "Increase Slot")
                }
            }
        }

        // Right Side: Batteries stacked vertically
        if (info.hasBatteryData) {
            Row(
                modifier = Modifier.padding(start = 12.dp)
            ) {
                if (info.full != null) BatteryIndicator(level = info.full, label = null)
                if (info.left != null) BatteryIndicator(level = info.left, label = "L")
                if (info.right != null) BatteryIndicator(level = info.right, label = "R")
            }
        }
    }
}

@Composable
private fun PlayerNameWithTooltip(networkSlot: Int, deviceNames: List<String>) {
    var showTooltip by remember { mutableStateOf(false) }
    val names = deviceNames.distinct()

    Box(contentAlignment = Alignment.Center) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(enabled = names.isNotEmpty()) { showTooltip = true }
                .padding(horizontal = 4.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "Player ${networkSlot + 1}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
        }

        DropdownMenu(
            expanded = showTooltip,
            onDismissRequest = { showTooltip = false }
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                names.forEachIndexed { index, name ->
                    Text(
                        text = name,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (index < names.lastIndex) {
                        Spacer(modifier = Modifier.height(4.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun BatteryIndicator(level: Int, label: String?) {
    val greenColor = Color(0xFF00C853)
    val amberColor = Color(0xFFFFAB00)

    val (icon, color) = when {
        level > 90 -> Icons.Default.BatteryFull to greenColor
        level > 80 -> Icons.Default.Battery6Bar to greenColor
        level > 65 -> Icons.Default.Battery5Bar to greenColor
        level > 50 -> Icons.Default.Battery4Bar to MaterialTheme.colorScheme.onSurface
        level > 35 -> Icons.Default.Battery3Bar to MaterialTheme.colorScheme.onSurface
        level > 20 -> Icons.Default.Battery2Bar to amberColor
        level > 10 -> Icons.Default.Battery1Bar to MaterialTheme.colorScheme.error
        level > 0 -> Icons.Default.Battery0Bar to MaterialTheme.colorScheme.error
        else -> Icons.Default.BatteryAlert to MaterialTheme.colorScheme.error
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = "Battery Level",
            tint = color,
            modifier = Modifier.size(24.dp)
        )
        Text(
            text = buildString {
                if (label != null) append("$label: ")
                append("$level%")
            },
            color = color,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold
        )
    }
}