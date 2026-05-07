package com.arounre.controlay.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.arounre.controlay.ui.ControllerViewModel
import android.graphics.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.createBitmap

@Composable
fun ControllerRelayScreen(viewModel: ControllerViewModel) {
    val context = LocalContext.current

    val appIcon = remember {
        val drawable = context.packageManager.getApplicationIcon(context.packageName)
        val width = drawable.intrinsicWidth.coerceAtLeast(1)
        val height = drawable.intrinsicHeight.coerceAtLeast(1)
        val bitmap = createBitmap(width, height)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        bitmap.asImageBitmap()
    }

    // Collect Flows
    val isRelaying by viewModel.isRelaying.collectAsState()
    val isControllerDetected by viewModel.isControllerDetected.collectAsState()
    val playerSlotInfo by viewModel.playerSlotInfo.collectAsState()
    val discoveredServers by viewModel.discoveredServers.collectAsState()
    val uiState by viewModel.uiState.collectAsState()

    var showAboutDialog by remember { mutableStateOf(false) }

    if (showAboutDialog) {
        AboutDialog(onDismissRequest = { showAboutDialog = false })
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(if (uiState.isDimModeActive) Color.Black else MaterialTheme.colorScheme.background)
            .systemBarsPadding()
            .then(
                if (uiState.isDimModeActive) {
                    Modifier.pointerInput(Unit) {
                        detectTapGestures(onDoubleTap = { viewModel.setDimMode(false) })
                    }
                } else Modifier
            )
    ) {
        if (!uiState.isDimModeActive) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Header
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 16.dp, horizontal = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Image(
                            bitmap = appIcon,
                            contentDescription = "Controlay Logo",
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                        )
                        Text(
                            text = "Controlay",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    IconButton(
                        onClick = { showAboutDialog = true },
                        modifier = Modifier.align(Alignment.CenterEnd)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.HelpOutline,
                            contentDescription = "About App",
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                }

                // Scrollable Content Region
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    StatusCard(
                        isControllerDetected = isControllerDetected,
                        slotInfoMap = playerSlotInfo,
                        slotMapping = uiState.slotMapping,
                        isRelaying = isRelaying,
                        onSlotChange = viewModel::updateSlotMapping
                    )

                    AnimatedContent(
                        targetState = isRelaying,
                        label = "RelayStateTransition"
                    ) { relaying ->
                        if (relaying) {
                            ConnectedInfoCard(
                                serverName = uiState.selectedServer?.name,
                                ip = uiState.ipAddress,
                                port = uiState.port
                            )
                        } else {
                            ConnectionManagerCard(
                                isManualMode = uiState.isManualMode,
                                onModeChange = viewModel::setManualMode,
                                discoveredServers = discoveredServers,
                                selectedServer = uiState.selectedServer,
                                onServerSelect = viewModel::onServerSelected,
                                ipAddress = uiState.ipAddress,
                                onIpAddressChange = viewModel::onIpAddressChange,
                                isIpAddressValid = uiState.isIpValid,
                                port = uiState.port,
                                onPortChange = viewModel::onPortChange,
                                isPortValid = uiState.isPortValid
                            )
                        }
                    }

                    ActionsCard(
                        isRelaying = isRelaying,
                        isEnabled = isRelaying || (isControllerDetected && uiState.isReadyToConnect),
                        onStartStopClick = { if (isRelaying) viewModel.stopRelay() else viewModel.startRelay() },
                        onDimModeClick = { viewModel.setDimMode(true) }
                    )

                    Spacer(modifier = Modifier.height(16.dp))
                }

                // Sticky Footer Area
                Box(modifier = Modifier.padding(16.dp)) {
                    InfoCard()
                }
            }
        } else {
            // Pitch Black Mode UI
            val infiniteTransition = rememberInfiniteTransition(label = "pitch_black_pulsate")
            val alpha by infiniteTransition.animateFloat(
                initialValue = 0.1f,
                targetValue = 0.85f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 4000),
                    repeatMode = RepeatMode.Reverse
                ), label = "pulsating_alpha"
            )

            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Outlined.TouchApp,
                        contentDescription = "Controller Active",
                        modifier = Modifier
                            .size(64.dp)
                            .alpha(alpha),
                        tint = Color.White
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        "Double-Tap Screen to Exit",
                        color = Color.White.copy(alpha = alpha),
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}