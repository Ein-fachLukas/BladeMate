package com.example.stoppel.ble

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.example.stoppel.data.tr
import com.example.stoppel.data.Catalog
import com.example.stoppel.data.DeviceMemory
import com.example.stoppel.data.Store
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

sealed interface LinkState {
    data object NoBluetooth : LinkState
    data object NeedsPermission : LinkState
    data object TurnedOff : LinkState
    data object Idle : LinkState
    data object Scanning : LinkState
    data object Waiting : LinkState
    data object Connecting : LinkState
    data object Pairing : LinkState
    data object Connected : LinkState
    data class Failed(val message: String, val unpair: Boolean = false) : LinkState
}

data class Found(val address: String, val name: String, val rssi: Int?) {
    val where: String get() = when { rssi == null -> tr("Schon mit dem Handy gekoppelt"); rssi > -65 -> tr("Ganz nah"); rssi > -82 -> tr("In der Nähe"); else -> tr("Weiter weg") }
}

data class RawValue(val service: String, val id: String, val flags: String, val hex: String?)

@SuppressLint("MissingPermission")
class DeviceLink(private val context: Context, private val store: Store, private val scope: CoroutineScope) {
    private val manager: BluetoothManager? = context.getSystemService(BluetoothManager::class.java)
    private val adapter: BluetoothAdapter? = manager?.adapter

    private val _state = MutableStateFlow<LinkState>(LinkState.Idle)
    val state: StateFlow<LinkState> = _state.asStateFlow()
    private val _live = MutableStateFlow(Live())
    val live: StateFlow<Live> = _live.asStateFlow()
    private val _found = MutableStateFlow<List<Found>>(emptyList())
    val found: StateFlow<List<Found>> = _found.asStateFlow()
    private val _log = MutableStateFlow<List<String>>(emptyList())
    val log: StateFlow<List<String>> = _log.asStateFlow()

    private class Session(val device: BluetoothDevice) {
        var gatt: BluetoothGatt? = null
        val link = MutableStateFlow(false)
        val up = CompletableDeferred<Unit>()
        val closed = CompletableDeferred<Unit>()
        val discovered = CompletableDeferred<Boolean>()
        val lock = Mutex()
        @Volatile var pending: Pending? = null
        @Volatile var answered = false
    }

    private class Pending(val id: UUID, val done: CompletableDeferred<ByteArray?>)

    private var foreground = false
    private var leaveJob: Job? = null
    @Volatile private var keyMissing = false
    @Volatile private var session: Session? = null
    private var linkJob: Job? = null
    private var scanJob: Job? = null
    private var wanted = false
    private var lateJob: Job? = null
    private val historyLock = Mutex()
    private val starts = ArrayDeque<Long>()

    init {
        val filter = IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED)
        ContextCompat.registerReceiver(context, object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                when (i.getIntExtra(BluetoothAdapter.EXTRA_STATE, 0)) {
                    BluetoothAdapter.STATE_ON -> if (foreground) { if (wanted) scan() else resume() }
                    BluetoothAdapter.STATE_OFF -> { stop(); _state.value = LinkState.TurnedOff }
                }
            }
        }, filter, ContextCompat.RECEIVER_EXPORTED)
        ContextCompat.registerReceiver(context, object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                @Suppress("DEPRECATION")
                val which = i.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE)
                if (which != null && which.address == session?.device?.address) keyMissing = true
            }
        }, IntentFilter(KEY_MISSING), ContextCompat.RECEIVER_EXPORTED)
    }

    private fun note(text: String) {
        Log.i(TAG, text)
        val line = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss")) + "  " + text
        _log.update { (it + line).takeLast(120) }
    }

    fun change(edit: () -> Unit) {
        val old = linkJob
        stop()
        lateJob?.cancel()
        scope.launch {
            old?.join()
            _live.value = Live()
            _found.value = emptyList()
            _state.value = LinkState.Idle
            edit()
            store.saveNow()
            if (foreground && store.state.value.ready) resume()
        }
    }

    private fun foreign(address: String) = store.state.value.garage.any { it.device.address == address }

    fun off() { stop(); _state.value = LinkState.Idle }

    fun enter() {
        foreground = true
        leaveJob?.cancel()
        if (store.state.value.ready) resume()
    }

    fun leave() {
        foreground = false
        leaveJob?.cancel()
        leaveJob = scope.launch {
            delay(45_000)
            stop()
        }
    }

    fun permissions(): Array<String> =
        if (Build.VERSION.SDK_INT >= 31) arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)

    fun hasPermission() = permissions().all {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }

    private fun ready(): Boolean {
        val problem = when {
            adapter == null -> LinkState.NoBluetooth
            !hasPermission() -> LinkState.NeedsPermission
            !adapter.isEnabled -> LinkState.TurnedOff
            else -> null
        }
        if (problem != null) _state.value = problem
        return problem == null
    }

    fun scan(other: Boolean = false) {
        if (scanJob?.isActive == true && _state.value == LinkState.Scanning) return
        wanted = adapter?.isEnabled == false
        if (!ready()) return
        stop()
        _found.value = known()
        if (Build.VERSION.SDK_INT < 31 && context.getSystemService(LocationManager::class.java)?.let(LocationManagerCompat::isLocationEnabled) == false) {
            _state.value = LinkState.Failed(tr("Schalte kurz den Standort ein. Dein Android braucht ihn, um Bluetooth-Geräte zu finden."))
            return
        }
        _state.value = LinkState.Scanning
        note("Suche gestartet")
        scanJob = scope.launch {
            val watch = launch {
                var steady = 0
                while (true) {
                    delay(250)
                    val only = _found.value.singleOrNull()?.takeIf { (it.rssi ?: -127) > NEAR && !(other && it.address == store.state.value.device.address) }
                    steady = if (only == null) 0 else steady + 1
                    if (only != null && steady >= 5) { note("Nur ein Gerät ganz nah, verbinde"); choose(only) }
                }
            }
            val problem = sweep(60_000, null, ::spotted)
            watch.cancel()
            if (_state.value == LinkState.Scanning) _state.value = if (problem == null) LinkState.Idle
            else LinkState.Failed(tr("Die Suche startet nicht. Schalte Bluetooth kurz aus und wieder ein."))
        }
    }

    private fun known(): List<Found> {
        val open = runCatching { manager?.getConnectedDevices(BluetoothProfile.GATT) }.getOrNull().orEmpty()
        return (open + adapter?.bondedDevices.orEmpty()).distinctBy { it.address }.mapNotNull { d ->
            val name = runCatching { d.name }.getOrNull()
            if (name != null && !foreign(d.address) && Protocol.matches(name, emptyList())) Found(d.address, name, null) else null
        }
    }

    private fun spotted(result: ScanResult) {
        val address = result.device.address
        if (foreign(address)) return
        val name = result.scanRecord?.deviceName ?: runCatching { result.device.name }.getOrNull()
        val before = _found.value.firstOrNull { it.address == address }
        if (before == null && !Protocol.matches(name, result.scanRecord?.serviceUuids.orEmpty().map { it.uuid })) return
        val rssi = before?.rssi?.let { (it * 2 + result.rssi) / 3 } ?: result.rssi
        val hit = Found(address, name ?: before?.name ?: "Philips", rssi)
        if (before == null) note("Gefunden: ${hit.name}, ${hit.rssi} dBm")
        _found.update { list ->
            if (list.any { it.address == address }) list.map { if (it.address == address) hit else it }
            else (list.filterNot { it.rssi == null && it.name == hit.name } + hit).sortedByDescending { it.rssi ?: -127 }
        }
    }

    private suspend fun sweep(millis: Long, until: Deferred<ScanResult>?, onHit: (ScanResult) -> Unit): Int? {
        var problem: Int? = null
        repeat(3) {
            while (true) {
                val now = SystemClock.elapsedRealtime()
                while (starts.isNotEmpty() && now - starts.first() > 31_000) starts.removeFirst()
                if (starts.size < 4) { starts.addLast(now); break }
                delay(31_050 - (now - starts.first()))
            }
            val scanner = adapter?.bluetoothLeScanner ?: return -1
            val failed = CompletableDeferred<Int>()
            val callback = object : ScanCallback() {
                override fun onScanResult(type: Int, result: ScanResult) = onHit(result)
                override fun onScanFailed(code: Int) { failed.complete(code) }
            }
            problem = try {
                scanner.startScan(null, ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(), callback)
                withTimeoutOrNull<Int?>(millis) {
                    select {
                        failed.onAwait { it }
                        until?.onAwait { null }
                    }
                }
            } catch (e: IllegalStateException) {
                if (e is CancellationException) throw e
                -1
            } finally {
                runCatching { scanner.stopScan(callback) }
            }
            if (problem == null) return null
            note("Suche nicht möglich, Code $problem")
            delay(1_500)
        }
        return problem
    }

    fun stopScan() {
        wanted = false
        scanJob?.cancel()
        if (_state.value == LinkState.Scanning) _state.value = LinkState.Idle
    }

    fun choose(found: Found) {
        store.device { it.copy(address = found.address, model = found.name) }
        Catalog.find(found.name)?.let { p -> store.settings { it.copy(product = p.id) } }
        connect(found.address)
    }

    fun resume() {
        if (!store.state.value.product.bluetooth || linkJob?.isActive == true || scanJob?.isActive == true) return
        val address = store.state.value.device.address
        if (address == null) {
            if (adapter == null) _state.value = LinkState.NoBluetooth
            return
        }
        connect(address)
    }

    private fun connect(address: String) {
        if (!ready()) return
        val old = linkJob
        val search = scanJob
        stop()
        keyMissing = false
        _state.value = LinkState.Connecting
        linkJob = scope.launch {
            old?.join()
            search?.join()
            note("Verbinde mit $address")
            var direct = false
            var drops = 0
            var misses = 0
            while (isActive) {
                val (device, seen) = locate(address, direct)
                direct = seen
                when (val outcome = runSession(device, seen)) {
                    is Outcome.GiveUp -> {
                        note("Abbruch: ${outcome.message}")
                        _state.value = LinkState.Failed(outcome.message, outcome.unpair)
                        return@launch
                    }
                    Outcome.Used -> { drops = 0; misses = 0 }
                    Outcome.Dropped -> drops++
                    Outcome.Unreachable -> if (seen) misses++
                }
                val bonded = device.bondState == BluetoothDevice.BOND_BONDED
                if (keyMissing || drops >= 3) {
                    note(if (keyMissing) "Android meldet: Schlüssel fehlt am Gerät" else "Dreimal direkt getrennt")
                    _state.value = LinkState.Failed(if (bonded) STALE_HELP else PAIRING_HELP, unpair = bonded)
                    return@launch
                }
                if (misses >= 5) {
                    _state.value = LinkState.Failed(tr("Dein Gerät ist da, antwortet aber nicht. Schließ die Philips-App ganz und schalte Bluetooth kurz aus und wieder ein."))
                    return@launch
                }
                _state.value = LinkState.Waiting
                delay(400)
            }
        }
    }

    private suspend fun locate(address: String, again: Boolean): Pair<BluetoothDevice, Boolean> {
        manager?.getConnectedDevices(BluetoothProfile.GATT)?.firstOrNull { isMine(it, address) }?.let {
            note("Ist schon mit dem Handy verbunden")
            return it to true
        }
        val bonded = adapter?.bondedDevices?.firstOrNull { isMine(it, address) }
        _state.value = LinkState.Waiting
        while (true) {
            sight(address, if (bonded == null) 60_000 else if (again) 12_000 else 5_000)?.let { return it to true }
            if (bonded != null) { note("Nicht gesehen, wähle direkt an"); return bonded to false }
            note("Nicht gesehen, suche weiter")
        }
    }

    private fun isMine(device: BluetoothDevice, address: String): Boolean {
        if (device.address == address) return true
        if (foreign(device.address)) return false
        val name = runCatching { device.name }.getOrNull() ?: return false
        return Protocol.sameModel(name, store.state.value.device.model) == true
    }

    private suspend fun sight(address: String, millis: Long): BluetoothDevice? {
        val hit = CompletableDeferred<ScanResult>()
        val problem = sweep(millis, hit) { result ->
            val name = result.scanRecord?.deviceName ?: runCatching { result.device.name }.getOrNull()
            val mine = result.device.address == address || !foreign(result.device.address) && (Protocol.sameModel(name, store.state.value.device.model)
                ?: result.scanRecord?.serviceUuids.orEmpty().any { it.uuid == Protocol.PLATFORM_SERVICE })
            if (mine) hit.complete(result)
        }
        if (problem != null) delay(3_000)
        if (!hit.isCompleted) return null
        val found = hit.await()
        note("Gesehen, Signal ${found.rssi} dBm")
        if (found.device.address != address) store.device { it.copy(address = found.device.address) }
        delay(100)
        return found.device
    }

    private sealed interface Outcome {
        data object Unreachable : Outcome
        data object Dropped : Outcome
        data object Used : Outcome
        class GiveUp(val message: String, val unpair: Boolean = false) : Outcome
    }

    private suspend fun runSession(device: BluetoothDevice, seen: Boolean): Outcome {
        val s = Session(device)
        session = s
        fun lost() = if (s.answered) Outcome.Used else Outcome.Dropped
        try {
            if (seen) _state.value = LinkState.Connecting
            s.gatt = device.connectGatt(context, false, callback(s), BluetoothDevice.TRANSPORT_LE)
                ?: return Outcome.GiveUp(tr("Android öffnet die Verbindung nicht. Schalte Bluetooth kurz aus und wieder ein."))
            if (withTimeoutOrNull(if (seen) 12_000 else 8_000) { awaitUp(s) } != true) {
                note("Keine Verbindung zustande gekommen")
                return Outcome.Unreachable
            }

            _state.value = LinkState.Connecting
            s.gatt?.requestConnectionPriority(BluetoothGatt.CONNECTION_PRIORITY_HIGH)
            if (device.bondState != BluetoothDevice.BOND_BONDED) {
                _state.value = LinkState.Pairing
                note("Starte Kopplung")
                if (!bond(device)) return Outcome.GiveUp(PAIRING_HELP)
                note("Gekoppelt")
                _state.value = LinkState.Connecting
                if (!s.link.value) return Outcome.Used
                delay(300)
            }
            if (s.gatt?.discoverServices() != true) return lost()
            if (withTimeoutOrNull(15_000) { s.discovered.await() } != true) return lost()
            note("${s.gatt?.services?.size ?: 0} Dienste gefunden")

            _live.value = Live()
            for (id in Protocol.readOnConnect) {
                if (!s.link.value) return lost()
                val raw = read(s, id) ?: continue
                take(id, raw)
                if (!s.answered) {
                    s.answered = true
                    _state.value = LinkState.Connected
                    note("Verbunden, erster Wert ist da")
                }
            }
            if (!s.answered) {
                note("Gerät antwortet nicht auf Abfragen")
                return Outcome.Dropped
            }
            remember()
            for (id in Protocol.subscribe) if (s.link.value) subscribe(s, id)
            if (!s.link.value) return lost()
            if (store.state.value.settings.importHistory) importHistory(s)
            s.gatt?.requestConnectionPriority(BluetoothGatt.CONNECTION_PRIORITY_BALANCED)
            s.closed.await()
            return lost()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Verbindung abgebrochen", e)
            note("Fehler: ${e.message}")
            return lost()
        } finally {
            remember()
            s.pending?.done?.complete(null)
            s.gatt?.let { runCatching { it.disconnect() }; runCatching { it.close() } }
            if (session === s) {
                session = null
                _live.update { Live(battery = it.battery) }
            }
        }
    }

    private suspend fun awaitUp(s: Session): Boolean = select {
        s.up.onAwait { true }
        s.closed.onAwait { false }
    }

    private suspend fun bond(device: BluetoothDevice): Boolean {
        val done = CompletableDeferred<Boolean>()
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                @Suppress("DEPRECATION")
                val which = i.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE)
                if (which?.address != device.address) return
                val now = i.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, BluetoothDevice.BOND_NONE)
                val before = i.getIntExtra(BluetoothDevice.EXTRA_PREVIOUS_BOND_STATE, BluetoothDevice.BOND_NONE)
                note("Kopplung: $before → $now")
                if (now == BluetoothDevice.BOND_BONDED) done.complete(true)
                if (now == BluetoothDevice.BOND_NONE && before == BluetoothDevice.BOND_BONDING) done.complete(false)
            }
        }
        ContextCompat.registerReceiver(context, receiver, IntentFilter(BluetoothDevice.ACTION_BOND_STATE_CHANGED), ContextCompat.RECEIVER_EXPORTED)
        return try {
            if (device.bondState == BluetoothDevice.BOND_BONDED) return true
            if (device.bondState == BluetoothDevice.BOND_NONE && !device.createBond()) { note("Android startet die Kopplung nicht"); return false }
            withTimeoutOrNull(40_000) { done.await() } ?: (device.bondState == BluetoothDevice.BOND_BONDED)
        } finally {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }

    fun stop() {
        scanJob?.cancel(); scanJob = null
        linkJob?.cancel(); linkJob = null
        if (_state.value !is LinkState.Failed) _state.value = LinkState.Idle
    }

    fun forget() = change { store.device { DeviceMemory() } }

    private fun callback(s: Session) = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            note((if (newState == BluetoothProfile.STATE_CONNECTED) "Leitung steht" else "Getrennt") + ", Status $status")
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                s.link.value = true
                s.up.complete(Unit)
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                s.link.value = false
                s.closed.complete(Unit)
                s.pending?.done?.complete(null)
                s.discovered.complete(false)
            }
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            s.discovered.complete(status == BluetoothGatt.GATT_SUCCESS)
        }

        override fun onCharacteristicRead(gatt: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray, status: Int) =
            finish(c.uuid, value.takeIf { status == BluetoothGatt.GATT_SUCCESS })

        @Deprecated("bis Android 12")
        @Suppress("DEPRECATION")
        override fun onCharacteristicRead(gatt: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) {
            if (Build.VERSION.SDK_INT < 33) finish(c.uuid, c.value?.copyOf().takeIf { status == BluetoothGatt.GATT_SUCCESS })
        }

        override fun onCharacteristicWrite(gatt: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) =
            finish(c.uuid, ByteArray(0).takeIf { status == BluetoothGatt.GATT_SUCCESS })

        override fun onDescriptorWrite(gatt: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) =
            finish(d.characteristic.uuid, ByteArray(0).takeIf { status == BluetoothGatt.GATT_SUCCESS })

        override fun onCharacteristicChanged(gatt: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray) = take(c.uuid, value)

        @Deprecated("bis Android 12")
        @Suppress("DEPRECATION")
        override fun onCharacteristicChanged(gatt: BluetoothGatt, c: BluetoothGattCharacteristic) {
            if (Build.VERSION.SDK_INT < 33) c.value?.copyOf()?.let { take(c.uuid, it) }
        }

        private fun finish(id: UUID, value: ByteArray?) {
            s.pending?.takeIf { it.id == id }?.done?.complete(value)
        }
    }

    private suspend fun op(s: Session, id: UUID, start: (BluetoothGatt) -> Boolean): ByteArray? = s.lock.withLock {
        val gatt = s.gatt ?: return@withLock null
        if (!s.link.value) return@withLock null
        val p = Pending(id, CompletableDeferred())
        s.pending = p
        try {
            var started = start(gatt)
            var tries = 0
            while (!started && tries++ < 4) { delay(60); started = start(gatt) }
            if (started) withTimeoutOrNull(4_000) { p.done.await() } else null
        } finally {
            s.pending = null
        }
    }

    private fun find(s: Session, id: UUID): BluetoothGattCharacteristic? =
        s.gatt?.services?.firstNotNullOfOrNull { it.getCharacteristic(id) }

    private fun BluetoothGattCharacteristic.can(flag: Int) = properties and flag != 0

    private suspend fun read(s: Session, id: UUID): ByteArray? {
        val c = find(s, id) ?: return null
        if (!c.can(BluetoothGattCharacteristic.PROPERTY_READ)) return null
        return op(s, id) { it.readCharacteristic(c) }
    }

    @Suppress("DEPRECATION")
    private suspend fun write(s: Session, id: UUID, value: ByteArray): Boolean {
        val c = find(s, id) ?: return false
        val type = if (c.can(BluetoothGattCharacteristic.PROPERTY_WRITE)) BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
        else BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
        return op(s, id) { g ->
            if (Build.VERSION.SDK_INT >= 33) g.writeCharacteristic(c, value, type) == BluetoothStatusCodes.SUCCESS
            else { c.writeType = type; c.value = value; g.writeCharacteristic(c) }
        } != null
    }

    @Suppress("DEPRECATION")
    private suspend fun subscribe(s: Session, id: UUID) {
        val c = find(s, id) ?: return
        val value = when {
            c.can(BluetoothGattCharacteristic.PROPERTY_NOTIFY) -> BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
            c.can(BluetoothGattCharacteristic.PROPERTY_INDICATE) -> BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
            else -> return
        }
        val d = c.getDescriptor(Protocol.CCCD) ?: return
        op(s, id) { g ->
            g.setCharacteristicNotification(c, true)
            if (Build.VERSION.SDK_INT >= 33) g.writeDescriptor(d, value) == BluetoothStatusCodes.SUCCESS
            else { d.value = value; g.writeDescriptor(d) }
        }
    }

    private fun take(id: UUID, raw: ByteArray) {
        val before = _live.value.power
        _live.update { Protocol.apply(it, id, raw) }
        if (id == Protocol.STATE && before == Power.SHAVING && _live.value.power != Power.SHAVING) collectSoon()
    }

    private fun collectSoon() {
        lateJob?.cancel()
        lateJob = scope.launch {
            delay(2_500)
            val s = session ?: return@launch
            if (_state.value != LinkState.Connected || _live.value.power == Power.SHAVING) return@launch
            Protocol.afterShave.forEach { id -> if (s.link.value) read(s, id)?.let { take(id, it) } }
            remember()
            if (store.state.value.settings.importHistory) importHistory(s)
        }
    }

    private fun remember() {
        val l = _live.value
        if (l.battery == null && l.model == null) return
        store.device {
            it.copy(
                battery = l.battery ?: it.battery,
                batteryAt = if (l.battery != null) System.currentTimeMillis() else it.batteryAt,
                model = l.model?.ifBlank { null } ?: it.model,
                firmware = l.firmware ?: it.firmware,
                software = l.software ?: it.software,
                serial = l.serial ?: it.serial,
                headRemaining = l.headRemaining ?: it.headRemaining,
                headMinutes = l.headMinutes ?: it.headMinutes,
                charges = l.charges ?: it.charges,
                turns = l.turns ?: it.turns,
                motorMinutes = l.motorMinutes ?: it.motorMinutes,
            )
        }
    }

    private suspend fun importHistory(s: Session) = historyLock.withLock { readHistory(s) }

    private suspend fun readHistory(s: Session) {
        val count = read(s, Protocol.HISTORY_COUNT)?.firstOrNull()?.let { it.toInt() and 0xff } ?: return
        note("Verlauf: $count neue Rasuren")
        repeat(count.coerceAtMost(100)) {
            val stamp = read(s, Protocol.HISTORY_TIME)?.takeIf { it.size >= 4 }?.let { Protocol.uint(it, 0, 4) } ?: return
            val seconds = read(s, Protocol.HISTORY_SECONDS)?.takeIf { it.size >= 2 }?.let { Protocol.uint(it, 0, 2).toInt() } ?: return
            val current = read(s, Protocol.HISTORY_CURRENT)?.takeIf { it.size >= 2 }?.let { Protocol.uint(it, 0, 2).toInt() }
            val start = Protocol.historyStart(stamp, _live.value.ageSeconds, System.currentTimeMillis())
            if (start == null) note("Verlauf: Zeit $stamp unlesbar, übersprungen")
            else if (seconds >= 10) {
                store.mergeFromDevice(start, seconds, current)
                store.saveNow()
            }
            if (!write(s, Protocol.HISTORY_COUNT, byteArrayOf(0))) return
        }
    }

    suspend fun resetBlade(): Boolean {
        val s = session?.takeIf { _state.value == LinkState.Connected } ?: return false
        val ok = write(s, Protocol.BLADE_RESET, byteArrayOf(1))
        if (ok) {
            (read(s, Protocol.HEAD_REMAINING))?.let { take(Protocol.HEAD_REMAINING, it) }
            remember()
        }
        return ok
    }

    suspend fun clear(notice: Notice): Boolean {
        val s = session?.takeIf { _state.value == LinkState.Connected } ?: return false
        val raw = read(s, Protocol.NOTICES)?.takeIf { it.isNotEmpty() } ?: return false
        val next = Protocol.uint(raw) and (1L shl notice.bit).inv()
        val bytes = ByteArray(raw.size) { (next shr (8 * it)).toByte() }
        return write(s, Protocol.NOTICES, bytes).also { if (it) take(Protocol.NOTICES, bytes) }
    }

    suspend fun inspect(onRow: (RawValue) -> Unit): Boolean {
        val s = session?.takeIf { _state.value == LinkState.Connected } ?: return false
        for (service in s.gatt?.services.orEmpty()) for (c in service.characteristics) {
            val readable = c.can(BluetoothGattCharacteristic.PROPERTY_READ)
            val raw = if (readable) op(s, c.uuid) { it.readCharacteristic(c) } else null
            val flags = buildString {
                if (readable) append("R")
                if (c.can(BluetoothGattCharacteristic.PROPERTY_WRITE) || c.can(BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE)) append("W")
                if (c.can(BluetoothGattCharacteristic.PROPERTY_NOTIFY)) append("N")
            }
            onRow(RawValue(short(service.uuid), short(c.uuid), flags, raw?.joinToString(" ") { "%02X".format(it) }))
        }
        return true
    }

    private fun short(id: UUID): String = id.toString().substring(4, 8)

    companion object {
        private const val TAG = "DeviceLink"
        private const val KEY_MISSING = "android.bluetooth.device.action.KEY_MISSING"
        const val NEAR = -72
        val STALE_HELP get() = tr("Die alte Kopplung passt nicht mehr. Entferne den Philips-Eintrag in den Bluetooth-Einstellungen und such dann neu.")
        val PAIRING_HELP get() = tr("Dein Gerät merkt sich nur ein Handy. Entferne es in der Philips-App und in den Bluetooth-Einstellungen. Halt dann die Ein-Taste etwa 10 Sekunden und such noch mal.")
    }
}
