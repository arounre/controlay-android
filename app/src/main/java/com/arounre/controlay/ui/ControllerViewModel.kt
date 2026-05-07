package com.arounre.controlay.ui

import android.app.Application
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.arounre.controlay.data.model.BatteryState
import com.arounre.controlay.data.model.ReceiverInfo
import com.arounre.controlay.data.network.DiscoveryClient
import com.arounre.controlay.data.network.UdpRelayClient
import com.arounre.controlay.data.preferences.UserPreferences
import com.arounre.controlay.input.ControllerInputProcessor
import com.arounre.controlay.input.DeviceHalf
import com.arounre.controlay.ui.manager.ControllerHardwareManager
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

data class PlayerSlotInfo(
    val full: Int? = null,
    val left: Int? = null,
    val right: Int? = null,
    val deviceNames: List<String> = emptyList()
) {
    fun getLowest(): Int? {
        val levels = listOfNotNull(full, left, right)
        return if (levels.isNotEmpty()) levels.minOrNull() else null
    }
    val isActive = deviceNames.isNotEmpty()
    val hasBatteryData = full != null || left != null || right != null
}

data class ConnectionUiState(
    val ipAddress: String = "192.168.1.100",
    val port: String = "12345",
    val slotMapping: Map<Int, Int> = emptyMap(),
    val isManualMode: Boolean = false,
    val isDimModeActive: Boolean = false,
    val selectedServer: ReceiverInfo? = null
) {
    val isIpValid: Boolean get() = ipAddress.matches(IP_REGEX.toRegex())
    val isPortValid: Boolean get() = port.toIntOrNull() in 1..65535
    val isReadyToConnect: Boolean get() = if (isManualMode) isIpValid && isPortValid else selectedServer != null

    companion object {
        private const val IP_REGEX = "^((25[0-5]|2[0-4][0-9]|[01]?[0-9][0-9]?)\\.){3}(25[0-5]|2[0-4][0-9]|[01]?[0-9][0-9]?)$"
    }
}

class ControllerViewModel(application: Application) : AndroidViewModel(application) {

    private val hardwareManager = ControllerHardwareManager(application)
    private val inputProcessor = ControllerInputProcessor()
    private val userPreferences = UserPreferences(application)

    private val relayClient = UdpRelayClient(viewModelScope)
    private val discoveryClient = DiscoveryClient(viewModelScope)

    private val slotJobs = ConcurrentHashMap<Int, Job>()

    private val _uiState = MutableStateFlow(
        ConnectionUiState(
            ipAddress = userPreferences.getIpAddress("192.168.1.100"),
            port = userPreferences.getPort("12345"),
            slotMapping = userPreferences.getSlotMapping()
        )
    )
    val uiState = _uiState.asStateFlow()

    val discoveredServers = discoveryClient.receivers
        .map { list -> list.sortedWith(compareBy<ReceiverInfo> { it.name }.thenBy { it.ip }) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val relayStatus = relayClient.status
        .stateIn(viewModelScope, SharingStarted.Lazily, UdpRelayClient.RelayStatus.Stopped)

    val isRelaying = relayStatus.map { it is UdpRelayClient.RelayStatus.Relaying }
        .stateIn(viewModelScope, SharingStarted.Lazily, false)

    private val connectedControllers = hardwareManager.connectedDeviceIdsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val isControllerDetected = inputProcessor.playerStates
        .map { it.isNotEmpty() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    private val batteryUpdateTrigger = flow {
        while (true) { emit(Unit); delay(2000) }
    }

    val playerSlotInfo = batteryUpdateTrigger.combine(inputProcessor.playerStates) { _, states ->
        states.keys.associateWith { slotId -> pollSlotInfo(slotId) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())


    init {
        discoveryClient.startDiscovery()

        observeHardwareChanges()
        observeActiveSlots()
        setupAutoDisconnect()
        setupRumbleReceiver()
    }

    private fun observeHardwareChanges() {
        connectedControllers
            .onEach { ids -> inputProcessor.retainDevices(ids) }
            .launchIn(viewModelScope)
    }

    private fun observeActiveSlots() {
        inputProcessor.playerStates
            .map { it.keys }
            .distinctUntilChanged()
            .onEach { activeSlots ->
                val removed = slotJobs.keys - activeSlots
                removed.forEach { localSlotId ->
                    slotJobs.remove(localSlotId)?.cancel()
                    val targetNetworkId = _uiState.value.slotMapping[localSlotId] ?: localSlotId
                    relayClient.removeSlot(targetNetworkId)
                }

                val added = activeSlots - slotJobs.keys
                added.forEach { localSlotId ->
                    slotJobs[localSlotId] = launchSlotPipeline(localSlotId)
                }
            }
            .launchIn(viewModelScope)
    }

    private fun launchSlotPipeline(localSlotId: Int): Job = viewModelScope.launch {
        launch {
            inputProcessor.playerStates
                .mapNotNull { it[localSlotId] }
                .distinctUntilChanged()
                .combine(isRelaying) { state, relaying -> if (relaying) state else null }
                .filterNotNull()
                .collect { state ->
                    val networkSlotId = _uiState.value.slotMapping[localSlotId] ?: localSlotId
                    relayClient.sendState(state.copy(slotId = networkSlotId))
                }
        }

        launch {
            batteryUpdateTrigger
                .combine(isRelaying) { _, relaying -> relaying }
                .filter { it }
                .collect {
                    val ctrlLevel = pollSlotInfo(localSlotId).getLowest() ?: -1
                    val phoneLevel = hardwareManager.getPhoneBatteryLevel()
                    val networkSlotId = _uiState.value.slotMapping[localSlotId] ?: localSlotId
                    relayClient.sendBattery(BatteryState(networkSlotId, ctrlLevel, phoneLevel))
                }
        }
    }

    private fun setupAutoDisconnect() {
        isControllerDetected
            .onEach { detected -> if (!detected && isRelaying.value) stopRelay() }
            .launchIn(viewModelScope)
    }

    private fun setupRumbleReceiver() {
        relayClient.rumbleEvents
            .onEach { command ->
                // Reverse map from network slot to local slot
                val mapping = _uiState.value.slotMapping
                val localSlotId = mapping.entries.firstOrNull { it.value == command.slotId }?.key
                    ?: (if (!mapping.containsValue(command.slotId)) command.slotId else null)

                if (localSlotId != null) {
                    val targetDevices = inputProcessor.getDevicesForSlot(localSlotId)
                    targetDevices.forEach { device ->
                        hardwareManager.vibrate(device.id, command.largeMotor, command.smallMotor)
                    }
                }
            }
            .launchIn(viewModelScope)
    }

    private fun pollSlotInfo(slotId: Int): PlayerSlotInfo {
        var full: Int? = null
        var left: Int? = null
        var right: Int? = null
        val names = mutableListOf<String>()

        inputProcessor.getDevicesForSlot(slotId).forEach { device ->
            names.add(device.name)

            val level = hardwareManager.getControllerBatteryLevel(device.id)
            if (level != null) {
                when (device.halfType) {
                    DeviceHalf.FULL -> full = level
                    DeviceHalf.LEFT -> left = level
                    DeviceHalf.RIGHT -> right = level
                }
            }
        }
        return PlayerSlotInfo(full, left, right, names)
    }

    fun setManualMode(isManual: Boolean) {
        _uiState.update { it.copy(isManualMode = isManual, selectedServer = if (isManual) null else it.selectedServer) }
    }

    fun onServerSelected(server: ReceiverInfo) {
        _uiState.update { it.copy(selectedServer = server, ipAddress = server.ip, port = server.port.toString()) }
    }

    fun updateSlotMapping(localSlotId: Int, newNetworkSlotId: Int) {
        if (newNetworkSlotId !in 0..3) return

        val currentMapping = _uiState.value.slotMapping.toMutableMap()
        val oldNetworkSlotId = currentMapping[localSlotId] ?: localSlotId

        // Find if another local slot is currently using the requested network slot
        val conflictingLocalSlot = currentMapping.entries.firstOrNull { it.value == newNetworkSlotId }?.key

        // Swap mapping to prevent overlaps
        if (conflictingLocalSlot != null && conflictingLocalSlot != localSlotId) {
            currentMapping[conflictingLocalSlot] = oldNetworkSlotId
        }
        currentMapping[localSlotId] = newNetworkSlotId

        userPreferences.saveSlotMapping(currentMapping)
        _uiState.update { it.copy(slotMapping = currentMapping) }
    }

    fun onIpAddressChange(newIp: String) { stopRelay(); _uiState.update { it.copy(ipAddress = newIp, selectedServer = null) } }
    fun onPortChange(newPort: String) { stopRelay(); _uiState.update { it.copy(port = newPort, selectedServer = null) } }
    fun setDimMode(isActive: Boolean) { _uiState.update { it.copy(isDimModeActive = isActive) } }

    fun startRelay() {
        val st = _uiState.value
        if (!st.isIpValid || !st.isPortValid) return
        userPreferences.saveConnectionDetails(st.ipAddress, st.port)
        discoveryClient.stopDiscovery()
        relayClient.start(st.ipAddress, st.port.toInt())
    }

    fun stopRelay() {
        relayClient.stop()
        discoveryClient.startDiscovery()
        _uiState.update { it.copy(selectedServer = null) }
    }

    fun handleKeyEvent(event: KeyEvent) = inputProcessor.processKeyEvent(event)
    fun handleMotionEvent(event: MotionEvent) = inputProcessor.processMotionEvent(event)

    override fun onCleared() {
        super.onCleared()
        stopRelay()
        discoveryClient.stopDiscovery()
    }
}