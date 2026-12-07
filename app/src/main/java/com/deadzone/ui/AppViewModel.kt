package com.deadzone.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.deadzone.core.*
import com.deadzone.data.*
import com.deadzone.measure.SignalProbe
import com.deadzone.measure.SpeedTest
import com.deadzone.shared.SharedBackend
import com.deadzone.data.Settings
import com.deadzone.DeadZoneWidget
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

sealed interface TestState {
    data object Idle : TestState
    data object Running : TestState
    data class Done(val reading: Reading) : TestState
    data class Failed(val partial: Reading?) : TestState
}

@OptIn(ExperimentalCoroutinesApi::class)
class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val appCtx = app
    private val prefs = app.getSharedPreferences("deadzone", android.content.Context.MODE_PRIVATE)
    private val db = AppDb.get(app)
    private val probe = SignalProbe(app)
    private val speed = SpeedTest()
    val shared = SharedBackend(app)
    val settings = Settings(app)

    data class UiEvent(val message: String, val actionLabel: String? = null, val action: (() -> Unit)? = null)
    private val _events = MutableSharedFlow<UiEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<UiEvent> = _events
    private fun say(m: String) { _events.tryEmit(UiEvent(m)) }

    val places: StateFlow<List<PlaceEntity>> = db.places().places().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    private val selectedId = MutableStateFlow<Long?>(null)

    val place: StateFlow<PlaceEntity?> = combine(places, selectedId) { list, id ->
        list.firstOrNull { it.id == id } ?: list.firstOrNull()
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val readings: StateFlow<List<Reading>> = place.flatMapLatest { p ->
        if (p == null) flowOf(emptyList()) else db.readings().forPlace(p.id).map { l -> l.map { it.toCore() } }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val allReadings: StateFlow<List<Reading>> = db.readings().all().map { l -> l.map { it.toCore() } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _test = MutableStateFlow<TestState>(TestState.Idle)
    val test: StateFlow<TestState> = _test

    /** The spot the user picked on the map; the Why and Router screens look at it. */
    val spot = MutableStateFlow<Cell?>(null)
    val cellularMode = MutableStateFlow(false)

    /** Simple mode hides technical numbers and shows plain verdicts only. */
    val simpleMode = MutableStateFlow(prefs.getBoolean("simple", false))
    fun setSimple(v: Boolean) { simpleMode.value = v; prefs.edit().putBoolean("simple", v).apply() }

    private var testJob: Job? = null
    fun cancelTest() { testJob?.cancel(); _test.value = TestState.Idle }
    fun discardReading(id: Long) { if (id != 0L) viewModelScope.launch { db.readings().delete(id) } }

    fun grid(p: PlaceEntity) = FloorGrid(p.cols, p.rows, WallSpec.parse(p.walls, p.cols, p.rows))
    fun router(p: PlaceEntity) = Cell(p.routerCol, p.routerRow)

    fun select(id: Long) { selectedId.value = id }

    fun addPlace(name: String, cols: Int, rows: Int, type: String = "Indoor") = viewModelScope.launch {
        val id = db.places().insert(PlaceEntity(name = name.ifBlank { "My room" }, cols = cols, rows = rows,
            routerCol = cols - 1, routerRow = rows - 1, type = type))
        selectedId.value = id
        say("Place saved")
    }

    fun deletePlace(id: Long) = viewModelScope.launch {
        db.readings().deleteForPlace(id); db.places().delete(id)
        if (selectedId.value == id) selectedId.value = null
    }

    fun moveRouter(cell: Cell) = viewModelScope.launch {
        val p = place.value ?: return@launch
        db.places().update(p.copy(routerCol = cell.col, routerRow = cell.row))
        say("Router spot saved. Now test the same squares again.")
    }

    fun toggleWall(token: String) = viewModelScope.launch {
        val p = place.value ?: return@launch
        db.places().update(p.copy(walls = WallSpec.toggle(p.walls, token)))
    }

    /** A quick signal-only reading used by the walk map; it is not saved. */
    fun quickDbm(): Int? = currentDbm()

    fun clearAll() = viewModelScope.launch { db.readings().deleteAll(); say("All readings deleted") }

    fun deleteReading(r: Reading) = viewModelScope.launch {
        db.readings().delete(r.id)
        _events.tryEmit(UiEvent("Test deleted", "Undo") { viewModelScope.launch { db.readings().insert(r.toEntity()) } })
    }

    fun csv(): String = Export.csv(places.value.associate { it.id to it.name }, allReadings.value)

    fun resetTest() { _test.value = TestState.Idle }

    fun runTest(cell: Cell, signalOnly: Boolean) {
        val p = place.value ?: return
        spot.value = cell
        _test.value = TestState.Running
        testJob = viewModelScope.launch {
            val cellular = cellularMode.value
            val dbm = if (cellular) probe.cellularDbm() else probe.wifiDbm()
            val kind = if (cellular) SignalKind.CELLULAR else SignalKind.WIFI
            val base = Reading(placeId = p.id, floor = 0, cell = cell, timeMillis = System.currentTimeMillis(),
                signalDbm = dbm, signalKind = kind, signalOnly = signalOnly)
            if (signalOnly) {
                if (dbm == null) { _test.value = TestState.Failed(null); return@launch }
                val sid = db.readings().insert(base.toEntity())
                _test.value = TestState.Done(base.copy(id = sid)); return@launch
            }
            val r = speed.run()
            if (r.downMbps == null) { _test.value = TestState.Failed(base); return@launch }
            val full = base.copy(downMbps = r.downMbps, upMbps = r.upMbps, delayMs = r.delayMs, jitterMs = r.jitterMs, lossPct = r.lossPct)
            val id = db.readings().insert(full.toEntity())
            _test.value = TestState.Done(full.copy(id = id))
            val d = r.downMbps
            prefs.edit().putString("w_value", "${fmtMbps(d)} Mbps, ${statusForMbps(d).word}")
                .putString("w_sub", "${p.name} at " + java.time.LocalTime.now().let { "%02d:%02d".format(it.hour, it.minute) }).apply()
            DeadZoneWidget.refresh(appCtx)
            val bssid = probe.wifiBssid()
            if (!cellular && shared.enabled && NetworkId.isUsable(bssid)) {
                shared.upload(NetworkId.hash(bssid!!), r.downMbps)
            }
        }
    }

    fun nearbyNetworks() = probe.nearby()

    /** How many other networks share your Wi-Fi channel, or null when the scan is empty. */
    fun sameChannelCount(): Int? {
        val scan = probe.nearby()
        if (scan.isEmpty()) return null
        return Security.sameChannelCount(scan, probe.wifiFrequencyMhz(), probe.wifiBssid())
    }
    fun currentNetworkId(): String? = probe.wifiBssid()?.takeIf { NetworkId.isUsable(it) }?.let { NetworkId.hash(it) }

    fun cellularReading(): Int? = probe.cellularDbm()
    fun currentDbm(): Int? = if (cellularMode.value) probe.cellularDbm() else probe.wifiDbm()
}
