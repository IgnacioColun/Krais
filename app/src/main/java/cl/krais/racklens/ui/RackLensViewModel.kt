package cl.krais.racklens.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import cl.krais.racklens.KraisApplication
import cl.krais.racklens.data.model.AppThemeMode
import cl.krais.racklens.data.model.ColorByMode
import cl.krais.racklens.data.model.DeepLinkParser
import cl.krais.racklens.data.model.KraisSettings
import cl.krais.racklens.data.model.MatrixConfig
import cl.krais.racklens.data.model.MatrixGenerator
import cl.krais.racklens.data.model.PortItem
import cl.krais.racklens.data.model.RackItem
import cl.krais.racklens.network.PingEngine
import cl.krais.racklens.network.PingResult
import cl.krais.racklens.network.PingSample
import cl.krais.racklens.network.TcpPortResult
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

enum class EditorTool { SELECT, PLACE, MATRIX }

enum class PortFilter(val key: String?, val labelEs: String) {
    ALL(null, "Todos"),
    ACTIVE("active", "Activos"),
    DOWN("down", "Caídos"),
    TRUNK("trunk", "Trunk"),
    RESERVED("reserved", "Libres")
}

data class RackLensUiState(
    val racks: List<RackItem> = emptyList(),
    val activeRack: RackItem? = null,
    val settings: KraisSettings = KraisSettings(),
    val selectedPortId: String? = null,
    val openInspectorSheet: Boolean = false,
    val openPortEditorDialog: Boolean = false,
    val activeFilter: PortFilter = PortFilter.ALL,
    val isEditorMode: Boolean = false,
    val editorTool: EditorTool = EditorTool.SELECT,
    val matrixConfig: MatrixConfig = MatrixConfig(),
    val focusCounter: Int = 0,
    val pingRunning: Boolean = false,
    val pingContinuous: Boolean = false,
    val pingResult: PingResult? = null,
    val pingHistory: List<PingSample> = emptyList(),
    val tcpResults: List<TcpPortResult> = emptyList(),
    val tcpRunning: Boolean = false,
    val pendingNfcWriteUri: String? = null,
    val toastMessage: String? = null
) {
    val selectedPort: PortItem?
        get() = activeRack?.ports?.firstOrNull { it.id == selectedPortId }
}

class RackLensViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as KraisApplication
    private val repo = app.rackRepository
    private val settingsStore = app.settingsDataStore

    private data class TransientState(
        val selectedPortId: String? = null,
        val openInspectorSheet: Boolean = false,
        val openPortEditorDialog: Boolean = false,
        val activeFilter: PortFilter = PortFilter.ALL,
        val isEditorMode: Boolean = false,
        val editorTool: EditorTool = EditorTool.SELECT,
        val matrixConfig: MatrixConfig = MatrixConfig(),
        val focusCounter: Int = 0,
        val pingRunning: Boolean = false,
        val pingContinuous: Boolean = false,
        val pingResult: PingResult? = null,
        val pingHistory: List<PingSample> = emptyList(),
        val tcpResults: List<TcpPortResult> = emptyList(),
        val tcpRunning: Boolean = false,
        val pendingNfcWriteUri: String? = null,
        val toastMessage: String? = null
    )

    private val transient = MutableStateFlow(TransientState())
    private var continuousPingJob: Job? = null
    private var deferredDeepLink: String? = null

    val uiState: StateFlow<RackLensUiState> = combine(
        repo.racksFlow,
        settingsStore.settingsFlow,
        transient
    ) { racks, settings, tr ->
        val activeRack = racks.firstOrNull { it.id == settings.activeRackId } ?: racks.firstOrNull()
        RackLensUiState(
            racks = racks,
            activeRack = activeRack,
            settings = settings,
            selectedPortId = tr.selectedPortId,
            openInspectorSheet = tr.openInspectorSheet,
            openPortEditorDialog = tr.openPortEditorDialog,
            activeFilter = tr.activeFilter,
            isEditorMode = tr.isEditorMode,
            editorTool = tr.editorTool,
            matrixConfig = tr.matrixConfig,
            focusCounter = tr.focusCounter,
            pingRunning = tr.pingRunning,
            pingContinuous = tr.pingContinuous,
            pingResult = tr.pingResult,
            pingHistory = tr.pingHistory,
            tcpResults = tr.tcpResults,
            tcpRunning = tr.tcpRunning,
            pendingNfcWriteUri = tr.pendingNfcWriteUri,
            toastMessage = tr.toastMessage
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), RackLensUiState())

    init {
        viewModelScope.launch {
            repo.ensureSeeded()
            repo.racksFlow.collect { racks ->
                val pending = deferredDeepLink
                if (!pending.isNullOrBlank() && racks.isNotEmpty()) {
                    deferredDeepLink = null
                    resolveDeepLinkAgainstRacks(pending, racks)
                }
            }
        }
    }

    fun showToast(msg: String) {
        transient.update { it.copy(toastMessage = msg) }
    }

    fun clearToast() {
        transient.update { it.copy(toastMessage = null) }
    }

    fun selectRack(rackId: String, focusPortId: String? = null) {
        stopContinuousPing()
        viewModelScope.launch {
            settingsStore.updateActiveRackId(rackId)
            transient.update {
                it.copy(
                    selectedPortId = focusPortId,
                    openInspectorSheet = focusPortId != null,
                    openPortEditorDialog = false,
                    pingResult = null,
                    pingHistory = emptyList(),
                    tcpResults = emptyList(),
                    focusCounter = if (focusPortId != null) it.focusCounter + 1 else it.focusCounter
                )
            }
        }
    }

    fun selectPort(portId: String, openSheet: Boolean = true, zoomToPort: Boolean = true) {
        stopContinuousPing()
        transient.update {
            it.copy(
                selectedPortId = portId,
                openInspectorSheet = openSheet && !it.isEditorMode,
                openPortEditorDialog = false,
                pingResult = null,
                pingHistory = emptyList(),
                tcpResults = emptyList(),
                focusCounter = if (zoomToPort) it.focusCounter + 1 else it.focusCounter
            )
        }
    }

    fun closeInspectorSheet() {
        stopContinuousPing()
        transient.update {
            it.copy(
                openInspectorSheet = false,
                openPortEditorDialog = false
            )
        }
    }

    fun stepPort(delta: Int) {
        val rack = uiState.value.activeRack ?: return
        if (rack.ports.isEmpty()) return
        val curIdx = rack.ports.indexOfFirst { it.id == uiState.value.selectedPortId }
        val nextIdx = if (curIdx < 0) 0 else (curIdx + delta + rack.ports.size) % rack.ports.size
        selectPort(rack.ports[nextIdx].id, openSheet = true, zoomToPort = true)
    }

    fun setFilter(filter: PortFilter) {
        transient.update { it.copy(activeFilter = filter) }
    }

    fun toggleColorBy() {
        val cur = uiState.value.settings.colorByMode
        val next = if (cur == ColorByMode.STATUS) ColorByMode.VLAN else ColorByMode.STATUS
        viewModelScope.launch { settingsStore.updateColorBy(next) }
    }

    fun setColorBy(mode: ColorByMode) {
        viewModelScope.launch { settingsStore.updateColorBy(mode) }
    }

    fun toggleShowLabels() {
        val cur = uiState.value.settings.showPortLabels
        viewModelScope.launch { settingsStore.updateShowLabels(!cur) }
    }

    fun setTheme(mode: AppThemeMode) {
        viewModelScope.launch { settingsStore.updateTheme(mode) }
    }

    fun updatePingConfig(count: Int, timeoutMs: Int, allowDemoPing: Boolean) {
        viewModelScope.launch {
            settingsStore.updatePingConfig(count, timeoutMs, allowDemoPing)
            showToast("Configuración de Ping guardada")
        }
    }

    fun toggleEditorMode() {
        stopContinuousPing()
        transient.update {
            val next = !it.isEditorMode
            it.copy(
                isEditorMode = next,
                editorTool = if (next) it.editorTool else EditorTool.SELECT,
                openInspectorSheet = false
            )
        }
    }

    fun setEditorTool(tool: EditorTool) {
        transient.update { it.copy(editorTool = tool) }
    }

    fun updateMatrixConfig(transform: (MatrixConfig) -> MatrixConfig) {
        transient.update { it.copy(matrixConfig = transform(it.matrixConfig)) }
    }

    fun applyMatrixPorts() {
        val rack = uiState.value.activeRack ?: return
        val cfg = uiState.value.matrixConfig
        val slots = MatrixGenerator.computeSlots(cfg)
        val ts = System.currentTimeMillis()
        val created = slots.mapIndexed { idx, slot ->
            PortItem(
                id = "mtx-${ts}-$idx",
                rackId = rack.id,
                label = slot.label,
                deviceGroup = cfg.deviceGroup.ifBlank { rack.code },
                type = "rj45",
                status = "reserved",
                vlan = cfg.vlan.ifBlank { "10" },
                vlanName = if (cfg.vlan.isNotBlank()) "VLAN ${cfg.vlan}" else "Sin Asignar",
                ip = "",
                mac = "",
                device = "Disponible / Por asignar",
                office = "",
                cable = "",
                poe = "No",
                speed = "-",
                linkedPortId = "",
                notes = "",
                x = slot.x,
                y = slot.y,
                w = slot.w,
                h = slot.h
            )
        }
        viewModelScope.launch {
            repo.upsertPorts(created)
            transient.update { it.copy(editorTool = EditorTool.SELECT) }
            showToast("${created.size} puertos creados sobre la foto")
        }
    }

    fun placePortAt(xPct: Float, yPct: Float) {
        val rack = uiState.value.activeRack ?: return
        val num = rack.ports.size + 1
        val newPort = PortItem(
            id = "p-${UUID.randomUUID().toString().take(8)}",
            rackId = rack.id,
            label = "P${num.toString().padStart(2, '0')}",
            deviceGroup = rack.code,
            type = "rj45",
            status = "active",
            vlan = "10",
            vlanName = "Corporativa",
            ip = "",
            mac = "",
            device = "",
            office = "",
            cable = "",
            poe = "No",
            speed = "1 Gbps",
            linkedPortId = "",
            notes = "",
            x = (xPct - 1.6f).coerceIn(0f, 96f),
            y = (yPct - 2.2f).coerceIn(0f, 95f),
            w = 3.2f,
            h = 4.4f
        )
        viewModelScope.launch {
            repo.upsertPort(newPort)
            transient.update {
                it.copy(
                    selectedPortId = newPort.id,
                    editorTool = EditorTool.SELECT,
                    openPortEditorDialog = true
                )
            }
        }
    }

    fun nudgeSelectedPort(dx: Float, dy: Float, dw: Float, dh: Float) {
        val port = uiState.value.selectedPort ?: return
        val nextW = (port.w + dw).coerceIn(1.2f, 40f)
        val nextH = (port.h + dh).coerceIn(1.5f, 40f)
        val nextX = (port.x + dx).coerceIn(0f, 100f - nextW)
        val nextY = (port.y + dy).coerceIn(0f, 100f - nextH)
        viewModelScope.launch {
            repo.upsertPort(port.copy(x = nextX, y = nextY, w = nextW, h = nextH))
        }
    }

    fun openPortEditor(open: Boolean = true) {
        transient.update { it.copy(openPortEditorDialog = open) }
    }

    fun savePort(updated: PortItem) {
        viewModelScope.launch {
            repo.upsertPort(updated)
            transient.update { it.copy(openPortEditorDialog = false) }
            showToast("Puerto ${updated.label} guardado")
        }
    }

    fun deleteSelectedPort() {
        val port = uiState.value.selectedPort ?: return
        viewModelScope.launch {
            repo.deletePort(port.id)
            transient.update {
                it.copy(
                    selectedPortId = null,
                    openInspectorSheet = false,
                    openPortEditorDialog = false
                )
            }
            showToast("Puerto ${port.label} eliminado")
        }
    }

    fun createOrUpdateRack(
        editingRackId: String?,
        name: String,
        code: String,
        location: String,
        nfcTagId: String,
        description: String,
        pickedPhotoUri: Uri?,
        onDone: () -> Unit
    ) {
        viewModelScope.launch {
            try {
                val existing = uiState.value.racks.firstOrNull { it.id == editingRackId }
                val targetId = existing?.id ?: "rack-${code.lowercase().replace(Regex("[^a-z0-9]+"), "-")}-${UUID.randomUUID().toString().take(4)}"
                val imagePath = when {
                    pickedPhotoUri != null -> repo.saveRackPhotoFromUri(pickedPhotoUri, targetId)
                    existing != null -> existing.imagePath
                    else -> {
                        showToast("Toma una foto o selecciona una imagen del rack")
                        return@launch
                    }
                }

                val rack = RackItem(
                    id = targetId,
                    name = name.trim(),
                    code = code.trim(),
                    location = location.trim().ifBlank { "Sin ubicación" },
                    description = description.trim(),
                    nfcTagId = nfcTagId.trim().ifBlank { "KRAIS-${code.trim().uppercase()}" },
                    imagePath = imagePath,
                    updatedAt = System.currentTimeMillis()
                )
                repo.saveRack(rack)
                settingsStore.updateActiveRackId(rack.id)
                if (existing == null) {
                    transient.update {
                        it.copy(
                            isEditorMode = true,
                            editorTool = EditorTool.MATRIX,
                            selectedPortId = null,
                            openInspectorSheet = false
                        )
                    }
                    showToast("Rack creado y guardado. Marca los puertos con Tira Rápida o Tocar Boca.")
                } else {
                    showToast("Rack ${rack.code} actualizado")
                }
                onDone()
            } catch (e: Exception) {
                showToast("Error al guardar imagen: ${e.message}")
            }
        }
    }

    fun deleteRack(rack: RackItem) {
        if (uiState.value.racks.size <= 1) {
            showToast("Debe permanecer al menos un rack")
            return
        }
        viewModelScope.launch {
            repo.deleteRack(rack)
            val fallback = uiState.value.racks.firstOrNull { it.id != rack.id }
            if (fallback != null) {
                settingsStore.updateActiveRackId(fallback.id)
            }
            showToast("Rack ${rack.code} eliminado")
        }
    }

    fun runPingBurst(targetHost: String) {
        val clean = targetHost.trim()
        if (!PingEngine.isValidHost(clean)) {
            showToast("Ingresa una IP o hostname válido")
            return
        }
        val rack = uiState.value.activeRack ?: return
        val port = uiState.value.selectedPort
        val cfg = uiState.value.settings

        viewModelScope.launch {
            transient.update { it.copy(pingRunning = true, tcpResults = emptyList()) }
            try {
                val res = PingEngine.runPingBurst(
                    host = clean,
                    count = cfg.pingCount,
                    timeoutMs = cfg.pingTimeoutMs,
                    rackId = rack.id,
                    port = port,
                    allowDemoFallback = cfg.allowDemoPingOnDemoRacks
                )
                transient.update { state ->
                    val merged = (state.pingHistory + res.samples).takeLast(30)
                    state.copy(pingRunning = false, pingResult = res, pingHistory = merged)
                }
            } catch (e: Exception) {
                transient.update { it.copy(pingRunning = false) }
                showToast(e.message ?: "Error al ejecutar ping")
            }
        }
    }

    fun toggleContinuousPing(targetHost: String) {
        if (uiState.value.pingContinuous) {
            stopContinuousPing()
            return
        }
        val clean = targetHost.trim()
        if (!PingEngine.isValidHost(clean)) {
            showToast("IP o host inválido")
            return
        }
        transient.update { it.copy(pingContinuous = true, pingHistory = emptyList()) }
        continuousPingJob = viewModelScope.launch {
            var seq = 0
            while (true) {
                seq++
                val rack = uiState.value.activeRack ?: break
                val port = uiState.value.selectedPort
                val cfg = uiState.value.settings
                val res = PingEngine.runPingBurst(
                    host = clean,
                    count = 1,
                    timeoutMs = cfg.pingTimeoutMs,
                    rackId = rack.id,
                    port = port,
                    allowDemoFallback = cfg.allowDemoPingOnDemoRacks
                )
                val sample = res.samples.firstOrNull()?.copy(seq = seq)
                transient.update { st ->
                    val nextHist = if (sample != null) (st.pingHistory + sample).takeLast(30) else st.pingHistory
                    val summary = PingEngine.summarizeSamples(
                        host = clean,
                        resolvedIp = res.resolvedIp,
                        simulated = res.simulated,
                        samples = nextHist,
                        note = res.note
                    )
                    st.copy(pingResult = summary, pingHistory = nextHist)
                }
                delay(850)
            }
        }
    }

    fun stopContinuousPing() {
        continuousPingJob?.cancel()
        continuousPingJob = null
        transient.update { it.copy(pingContinuous = false, pingRunning = false) }
    }

    fun runTcpProbe(targetHost: String) {
        val clean = targetHost.trim()
        if (!PingEngine.isValidHost(clean)) {
            showToast("IP o host inválido")
            return
        }
        viewModelScope.launch {
            transient.update { it.copy(tcpRunning = true) }
            try {
                val results = PingEngine.probeTcpPorts(clean)
                transient.update { it.copy(tcpRunning = false, tcpResults = results) }
            } catch (e: Exception) {
                transient.update { it.copy(tcpRunning = false) }
                showToast(e.message ?: "Error en sonda TCP")
            }
        }
    }

    fun handleDeepLinkOrNfc(rawPayload: String?): Boolean {
        val raw = rawPayload?.trim().orEmpty()
        if (raw.isEmpty()) return false
        val racks = uiState.value.racks
        if (racks.isEmpty()) {
            deferredDeepLink = raw
            return true
        }
        return resolveDeepLinkAgainstRacks(raw, racks)
    }

    private fun resolveDeepLinkAgainstRacks(rawPayload: String, racks: List<RackItem>): Boolean {
        val target = DeepLinkParser.parse(rawPayload, racks) ?: return false
        val matchedRack = racks.firstOrNull { r ->
            (!target.rackIdOrCode.isNullOrBlank() &&
                (r.id.equals(target.rackIdOrCode, true) || r.code.equals(target.rackIdOrCode, true))) ||
                (!target.nfcTagId.isNullOrBlank() && r.nfcTagId.equals(target.nfcTagId, true))
        } ?: return false

        selectRack(matchedRack.id, focusPortId = target.portId)
        showToast("Gabinete abierto: ${matchedRack.code}")
        return true
    }

    fun setPendingNfcWriteUri(uri: String?) {
        transient.update { it.copy(pendingNfcWriteUri = uri) }
    }

    suspend fun exportBackupJson(): String = repo.exportBackupJson()

    fun importBackupJson(rawJson: String) {
        viewModelScope.launch {
            try {
                val count = repo.importBackupJson(rawJson)
                showToast("Respaldo restaurado ($count racks)")
            } catch (e: Exception) {
                showToast("Error al importar: ${e.message}")
            }
        }
    }

    fun resetToDemo() {
        viewModelScope.launch {
            repo.resetToDemo()
            settingsStore.updateActiveRackId("rack-mdf-core")
            transient.update {
                it.copy(
                    selectedPortId = null,
                    openInspectorSheet = false,
                    openPortEditorDialog = false
                )
            }
            showToast("Racks demo restaurados")
        }
    }
}
