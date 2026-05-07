package com.arounre.controlay.data.network

import android.util.Log
import com.arounre.controlay.data.model.BatteryState
import com.arounre.controlay.data.model.ControllerState
import com.arounre.controlay.data.serialization.RelaySerializer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketException
import java.util.concurrent.ConcurrentHashMap

data class RumbleCommand(val slotId: Int, val largeMotor: Int, val smallMotor: Int)

class UdpRelayClient(private val coroutineScope: CoroutineScope) {

    private val TAG = "UdpRelayClient"

    sealed class RelayStatus {
        object Stopped : RelayStatus()
        data class Relaying(val ip: String, val port: Int) : RelayStatus()
        data class Error(val message: String) : RelayStatus()
    }

    private val _status = MutableSharedFlow<RelayStatus>()
    val status = _status.asSharedFlow()

    private val _rumbleEvents = MutableSharedFlow<RumbleCommand>()
    val rumbleEvents = _rumbleEvents.asSharedFlow()

    private val slotStateChannels = ConcurrentHashMap<Int, Channel<ControllerState>>()
    private val slotBatteryChannels = ConcurrentHashMap<Int, Channel<BatteryState>>()
    private val slotStateJobs = ConcurrentHashMap<Int, Job>()
    private val slotBatteryJobs = ConcurrentHashMap<Int, Job>()

    private var udpSocket: DatagramSocket? = null
    private var targetAddress: InetAddress? = null
    private var targetPort: Int = 0
    private var listenerJob: Job? = null

    fun start(ipAddress: String, port: Int) {
        if (listenerJob?.isActive == true) return

        val address: InetAddress
        try {
            address = InetAddress.getByName(ipAddress)
        } catch (e: Exception) {
            coroutineScope.launch { _status.emit(RelayStatus.Error("Invalid IP: ${e.message}")) }
            return
        }

        try {
            udpSocket = DatagramSocket()
            targetAddress = address
            targetPort = port
        } catch (e: Exception) {
            coroutineScope.launch { _status.emit(RelayStatus.Error("Socket Error: ${e.message}")) }
            return
        }

        coroutineScope.launch { _status.emit(RelayStatus.Relaying(ipAddress, port)) }
        Log.i(TAG, "Relay started to $ipAddress:$port")

        startReceiver()
    }

    private fun startReceiver() {
        listenerJob = coroutineScope.launch(Dispatchers.IO) {
            val buffer = ByteArray(3)
            val packet = DatagramPacket(buffer, buffer.size)

            try {
                while (isActive) {
                    val socket = udpSocket ?: break
                    socket.receive(packet)

                    if (packet.address == targetAddress && packet.length >= 3) {
                        val slotId = buffer[0].toUByte().toInt()
                        val largeMotor = buffer[1].toUByte().toInt()
                        val smallMotor = buffer[2].toUByte().toInt()
                        _rumbleEvents.emit(RumbleCommand(slotId, largeMotor, smallMotor))
                    }
                }
            } catch (_: Exception) {
                if (isActive) handleSocketClosure()
            }
        }
    }

    fun sendState(state: ControllerState) {
        if (targetAddress == null) return
        val ch = slotStateChannels.getOrPut(state.slotId) {
            Channel<ControllerState>(Channel.CONFLATED).also { channel ->
                slotStateJobs[state.slotId] = coroutineScope.launch(Dispatchers.IO) {
                    // Unique zero-alloc serializer per thread guarantees lock-free safety
                    val serializer = RelaySerializer()
                    val packet = DatagramPacket(ByteArray(0), 0, targetAddress, targetPort)
                    for (s in channel) {
                        try {
                            val socket = udpSocket ?: break
                            packet.setData(serializer.serializeState(s))
                            socket.send(packet)
                        } catch (e: Exception) {
                            if (e is SocketException) handleSocketClosure()
                            break
                        }
                    }
                }
            }
        }
        ch.trySend(state)
    }

    fun sendBattery(state: BatteryState) {
        if (targetAddress == null) return
        val ch = slotBatteryChannels.getOrPut(state.slotId) {
            Channel<BatteryState>(Channel.CONFLATED).also { channel ->
                slotBatteryJobs[state.slotId] = coroutineScope.launch(Dispatchers.IO) {
                    val serializer = RelaySerializer()
                    val packet = DatagramPacket(ByteArray(0), 0, targetAddress, targetPort)
                    for (s in channel) {
                        try {
                            val socket = udpSocket ?: break
                            packet.setData(serializer.serializeBattery(s))
                            socket.send(packet)
                        } catch (e: Exception) {
                            if (e is SocketException) handleSocketClosure()
                            break
                        }
                    }
                }
            }
        }
        ch.trySend(state)
    }

    fun removeSlot(slotId: Int) {
        slotStateJobs.remove(slotId)?.cancel()
        slotBatteryJobs.remove(slotId)?.cancel()
        slotStateChannels.remove(slotId)?.close()
        slotBatteryChannels.remove(slotId)?.close()
    }

    fun stop() {
        stopInternal()
        coroutineScope.launch { _status.emit(RelayStatus.Stopped) }
    }

    private fun stopInternal() {
        slotStateJobs.values.forEach { it.cancel() }
        slotBatteryJobs.values.forEach { it.cancel() }
        slotStateJobs.clear()
        slotBatteryJobs.clear()
        slotStateChannels.clear()
        slotBatteryChannels.clear()

        listenerJob?.cancel()
        listenerJob = null

        udpSocket?.close()
        udpSocket = null
        targetAddress = null
    }

    private fun handleSocketClosure() {
        stopInternal()
        coroutineScope.launch {
            _status.emit(RelayStatus.Error("Connection lost"))
            _status.emit(RelayStatus.Stopped)
        }
    }
}