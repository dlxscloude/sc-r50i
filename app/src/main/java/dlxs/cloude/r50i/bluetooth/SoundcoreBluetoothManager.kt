package dlxs.cloude.r50i.bluetooth

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import dlxs.cloude.r50i.R50iState
import dlxs.cloude.r50i.TouchAction
import dlxs.cloude.r50i.TouchConfig
import dlxs.cloude.r50i.buildEqPacket
import dlxs.cloude.r50i.buildFindEarbudPacket
import dlxs.cloude.r50i.buildGamingModePacket
import dlxs.cloude.r50i.buildPromptTonesPacket
import dlxs.cloude.r50i.buildRequestStatePacket
import dlxs.cloude.r50i.buildTouchButtonPacket
import dlxs.cloude.r50i.buildTouchRemapPacket
import dlxs.cloude.r50i.parseIncomingPacket
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException
import java.util.UUID

sealed interface ConnectionUiState {
    data object Disconnected : ConnectionUiState
    data object PermissionRequired : ConnectionUiState
    data object BluetoothDisabled : ConnectionUiState
    data object DeviceNotBonded : ConnectionUiState
    data class Connecting(val deviceName: String) : ConnectionUiState
    data class Connected(val deviceName: String, val hardware: R50iState) : ConnectionUiState
    data class Error(val message: String) : ConnectionUiState
}

/**
 * Event-driven RFCOMM SPP bridge for Soundcore R50i (Model A3949).
 * Opens socket strictly during foreground (ON_RESUME) and closes cleanly on background (ON_PAUSE/ON_STOP).
 */
class SoundcoreBluetoothManager(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val writeMutex = Mutex()

    private val _uiState = MutableStateFlow<ConnectionUiState>(ConnectionUiState.Disconnected)
    val uiState: StateFlow<ConnectionUiState> = _uiState.asStateFlow()

    @Volatile
    private var socket: BluetoothSocket? = null
    private var sessionJob: Job? = null

    fun hasRequiredPermissions(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
                PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH) ==
                PackageManager.PERMISSION_GRANTED
        }
    }

    fun requiredPermissions(): Array<String> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(
                Manifest.permission.BLUETOOTH_CONNECT,
                Manifest.permission.BLUETOOTH_SCAN
            )
        } else {
            arrayOf(
                Manifest.permission.BLUETOOTH,
                Manifest.permission.BLUETOOTH_ADMIN
            )
        }
    }

    @SuppressLint("MissingPermission")
    fun connect() {
        if (!hasRequiredPermissions()) {
            _uiState.value = ConnectionUiState.PermissionRequired
            return
        }

        val btManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter: BluetoothAdapter? = btManager?.adapter
        if (adapter == null || !adapter.isEnabled) {
            _uiState.value = ConnectionUiState.BluetoothDisabled
            return
        }

        val targetDevice = findBondedR50i(adapter)
        if (targetDevice == null) {
            _uiState.value = ConnectionUiState.DeviceNotBonded
            return
        }

        if (sessionJob?.isActive == true) return

        val deviceName = targetDevice.name ?: "Soundcore R50i"
        _uiState.value = ConnectionUiState.Connecting(deviceName)

        sessionJob = scope.launch {
            runSession(targetDevice, deviceName)
        }
    }

    fun disconnect() {
        sessionJob?.cancel()
        sessionJob = null
        closeSocketQuietly()
        if (_uiState.value is ConnectionUiState.Connected || _uiState.value is ConnectionUiState.Connecting) {
            _uiState.value = ConnectionUiState.Disconnected
        }
    }

    fun refreshState() {
        scope.launch {
            sendFrames(buildRequestStatePacket())
        }
    }

    fun applyEqualizer(gains: List<Byte>) {
        updateLocalHardware { it.copy(eqGains = gains.toList()) }
        scope.launch {
            sendFrames(buildEqPacket(gains))
        }
    }

    fun setGamingMode(enabled: Boolean) {
        updateLocalHardware { it.copy(isGamingMode = enabled) }
        scope.launch {
            sendFrames(buildGamingModePacket(enabled))
        }
    }

    fun setPromptTones(enabled: Boolean) {
        updateLocalHardware { it.copy(promptTones = enabled) }
        scope.launch {
            sendFrames(buildPromptTonesPacket(enabled))
        }
    }

    fun remapTouchButton(left: Boolean, gestureId: UByte, action: TouchAction) {
        updateLocalHardware { state ->
            val current = state.touchMappings
            val updated = when {
                left && gestureId == 2.toUByte() -> current.copy(leftSingleTap = action)
                !left && gestureId == 2.toUByte() -> current.copy(rightSingleTap = action)
                left && gestureId == 0.toUByte() -> current.copy(leftDoubleTap = action)
                !left && gestureId == 0.toUByte() -> current.copy(rightDoubleTap = action)
                left && gestureId == 1.toUByte() -> current.copy(leftHold = action)
                else -> current.copy(rightHold = action)
            }
            state.copy(touchMappings = updated)
        }
        scope.launch {
            sendFrames(buildTouchButtonPacket(left, gestureId, action))
        }
    }

    fun remapAllTouchButtons(config: TouchConfig) {
        updateLocalHardware { it.copy(touchMappings = config) }
        scope.launch {
            sendFrames(buildTouchRemapPacket(config))
        }
    }

    fun setFindEarbud(left: Boolean, ring: Boolean) {
        scope.launch {
            sendFrames(buildFindEarbudPacket(left, ring))
        }
    }

    private inline fun updateLocalHardware(transform: (R50iState) -> R50iState) {
        val current = _uiState.value
        if (current is ConnectionUiState.Connected) {
            _uiState.value = current.copy(hardware = transform(current.hardware))
        }
    }

    @SuppressLint("MissingPermission")
    private fun findBondedR50i(adapter: BluetoothAdapter): BluetoothDevice? {
        val bonded = adapter.bondedDevices ?: return null
        return bonded.firstOrNull { dev ->
            val name = dev.name.orEmpty()
            name.contains("R50i", ignoreCase = true) ||
                name.contains("A3949", ignoreCase = true) ||
                name.contains("P20i", ignoreCase = true) ||
                name.contains("P25i", ignoreCase = true)
        } ?: bonded.firstOrNull { dev ->
            val hasVendorUuid = dev.uuids?.any {
                it.uuid.toString().startsWith(SOUNDCORE_UUID_PREFIX, ignoreCase = true)
            } == true
            hasVendorUuid || dev.name.orEmpty().contains("soundcore", ignoreCase = true)
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun CoroutineScope.runSession(device: BluetoothDevice, deviceName: String) {
        val advertisedUuids = device.uuids?.map { it.uuid }.orEmpty()
        Log.i(TAG, "Bonded $deviceName UUIDs: $advertisedUuids")

        val candidateUuids = buildList {
            // Prefer Soundcore vendor RFCOMM service if advertised (A3949 typically ignores plain SPP)
            advertisedUuids
                .filter { it.toString().startsWith(SOUNDCORE_UUID_PREFIX, ignoreCase = true) }
                .forEach { add(it) }
            if (A3949_VENDOR_UUID !in this) add(A3949_VENDOR_UUID)
            if (SPP_UUID !in this) add(SPP_UUID)
        }

        var lastError: Exception? = null

        for (uuid in candidateUuids) {
            if (!isActive) return
            var candidate: BluetoothSocket? = null
            var handshakeWatcher: Job? = null
            try {
                candidate = device.createRfcommSocketToServiceRecord(uuid)
                candidate.connect()
                socket = candidate
                Log.i(TAG, "RFCOMM connected to $deviceName via $uuid")

                val req = buildRequestStatePacket()
                writeMutex.withLock {
                    candidate.outputStream.write(req)
                    candidate.outputStream.flush()
                }
                Log.d(TAG, "TX request state (${req.size}B): ${req.toHex()}")

                var gotValidState = false
                handshakeWatcher = launch {
                    delay(1800)
                    if (!gotValidState) {
                        Log.w(TAG, "No state response within 1.8s on $uuid; trying next UUID")
                        try {
                            candidate.close()
                        } catch (_: IOException) {
                        }
                    }
                }

                val input = candidate.inputStream
                val readBuf = ByteArray(1024)
                val accumulator = ArrayList<Byte>(512)

                while (isActive) {
                    val read = input.read(readBuf)
                    if (read < 0) break
                    if (read > 0) {
                        Log.d(TAG, "RX chunk (${read}B): ${readBuf.copyOf(read).toHex()}")
                    }
                    for (i in 0 until read) {
                        accumulator.add(readBuf[i])
                    }
                    if (drainFrames(accumulator, deviceName)) {
                        gotValidState = true
                        handshakeWatcher.cancel()
                    }
                }

                if (gotValidState) {
                    return
                }
            } catch (e: IOException) {
                lastError = e
                Log.w(TAG, "RFCOMM session ended on $uuid: ${e.message}")
            } finally {
                handshakeWatcher?.cancel()
                if (socket === candidate) {
                    closeSocketQuietly()
                } else {
                    try {
                        candidate?.close()
                    } catch (_: IOException) {
                    }
                }
            }
        }

        if (isActive && _uiState.value !is ConnectionUiState.Connected) {
            _uiState.value = ConnectionUiState.Error(
                lastError?.message ?: "Unable to open Soundcore RFCOMM link to $deviceName"
            )
        }
    }

    private fun drainFrames(buffer: ArrayList<Byte>, deviceName: String): Boolean {
        var parsedAnyState = false
        while (buffer.size >= 10) {
            val headerIdx = findInboundHeader(buffer)
            if (headerIdx < 0) {
                val keepFrom = (buffer.size - 4).coerceAtLeast(0)
                if (keepFrom > 0) buffer.subList(0, keepFrom).clear()
                return parsedAnyState
            }
            if (headerIdx > 0) {
                buffer.subList(0, headerIdx).clear()
            }
            if (buffer.size < 10) return parsedAnyState

            val frameLen = (buffer[7].toInt() and 0xFF) or ((buffer[8].toInt() and 0xFF) shl 8)
            if (frameLen < 10 || frameLen > 512) {
                buffer.removeAt(0)
                continue
            }
            if (buffer.size < frameLen) return parsedAnyState

            val frame = ByteArray(frameLen) { idx -> buffer[idx] }
            buffer.subList(0, frameLen).clear()

            val parsed = parseIncomingPacket(frame)
            if (parsed != null) {
                parsedAnyState = true
                Log.i(
                    TAG,
                    "RX state: L=${parsed.leftBattery}% R=${parsed.rightBattery}% FW=${parsed.firmwareVersion} gaming=${parsed.isGamingMode} tones=${parsed.promptTones}"
                )
                _uiState.value = ConnectionUiState.Connected(deviceName, parsed)
            } else {
                Log.d(
                    TAG,
                    "RX frame cmd=${frame[5].toUByte().toString(16)} ${frame[6].toUByte().toString(16)} (${frameLen}B)"
                )
            }
        }
        return parsedAnyState
    }

    private fun ByteArray.toHex(): String = joinToString(" ") { "%02x".format(it) }

    private fun findInboundHeader(buffer: List<Byte>): Int {
        val limit = buffer.size - 5
        for (i in 0..limit) {
            if (buffer[i] == 0x09.toByte() &&
                buffer[i + 1] == 0xFF.toByte() &&
                buffer[i + 2] == 0x00.toByte() &&
                buffer[i + 3] == 0x00.toByte() &&
                buffer[i + 4] == 0x01.toByte()
            ) {
                return i
            }
        }
        return -1
    }

    private suspend fun sendFrames(bytes: ByteArray) {
        val activeSocket = socket ?: return
        val frames = splitOutboundFrames(bytes)
        writeMutex.withLock {
            try {
                val out = activeSocket.outputStream
                for ((idx, frame) in frames.withIndex()) {
                    out.write(frame)
                    out.flush()
                    if (idx < frames.lastIndex) delay(25)
                }
            } catch (e: IOException) {
                Log.w(TAG, "TX failed: ${e.message}")
            }
        }
    }

    private fun splitOutboundFrames(bytes: ByteArray): List<ByteArray> {
        val frames = ArrayList<ByteArray>()
        var offset = 0
        while (offset + 10 <= bytes.size) {
            val isOutbound = bytes[offset] == 0x08.toByte() &&
                bytes[offset + 1] == 0xEE.toByte() &&
                bytes[offset + 2] == 0x00.toByte() &&
                bytes[offset + 3] == 0x00.toByte() &&
                bytes[offset + 4] == 0x00.toByte()
            if (!isOutbound) break
            val len = (bytes[offset + 7].toInt() and 0xFF) or ((bytes[offset + 8].toInt() and 0xFF) shl 8)
            if (len < 10 || offset + len > bytes.size) break
            frames.add(bytes.copyOfRange(offset, offset + len))
            offset += len
        }
        return if (frames.isEmpty()) listOf(bytes) else frames
    }

    private fun closeSocketQuietly() {
        try {
            socket?.close()
        } catch (_: IOException) {
        } finally {
            socket = null
        }
    }

    companion object {
        private const val TAG = "SoundcoreBT"
        private const val SOUNDCORE_UUID_PREFIX = "0cf12d31-fac3-4553-bd80-d6832e7"
        private val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
        private val A3949_VENDOR_UUID: UUID = UUID.fromString("0CF12D31-FAC3-4553-BD80-D6832E7B3949")
    }
}
