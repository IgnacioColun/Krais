package cl.krais.racklens.ui

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import cl.krais.racklens.KraisApplication
import cl.krais.racklens.data.model.AppThemeMode
import cl.krais.racklens.data.model.ColorByMode
import cl.krais.racklens.data.model.DeepLinkParser
import cl.krais.racklens.data.model.KraisSettings
import cl.krais.racklens.data.model.PortItem
import cl.krais.racklens.data.model.RackItem
import cl.krais.racklens.data.model.RackUnitItem
import cl.krais.racklens.data.model.SchematicLayoutEngine
import cl.krais.racklens.network.PingEngine
import cl.krais.racklens.network.PingResult
import cl.krais.racklens.network.PingSample
import cl.krais.racklens.network.TcpPortResult
import cl.krais.racklens.ui.components.BlueprintDraftUnit
import cl.krais.racklens.ui.components.toDraftUnits
import cl.krais.racklens.vision.RackAnalysisProgress
import cl.krais.racklens.vision.RackVisionAnalyzer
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

enum class PortFilter(val key: String?, val labelEs: String) {
    ALL(null, "Todos"),
    ACTIVE("active", "Activos"),
    DOWN("down", "Caídos"),
    TRUNK("trunk", "Trunk"),
    RESERVED("reserved", "Libres")
}

data class BlueprintSession(
    val isEditingExisting: Boolean,
    val editingRackId: String?,
    val initialName: String,
    val initialCode: String,
    val initialLocation: String,
    val initialNfcTag: String,
    val initialDescription: String,
    val initialUnits: List<BlueprintDraftUnit>,
    val existingPorts: List<PortItem>,
    val existingImagePath: String,
    val referenceBitmap: Bitmap?,
    val sourceLabel: String,
    val analysisSummary: String
)

data class RackLensUiState(
    val racks: List<RackItem> = emptyList(),
    val activeRack: RackItem? = null,
    val settings: KraisSettings = KraisSettings(),
    val selectedPortId: String? = null,
    val openInspectorSheet: Boolean = false,
    val activeFilter: PortFilter = PortFilter.ALL,
    val focusCounter: Int = 0,
    val isAnalyzingPhoto: Boolean = false,
    val analysisProgress: RackAnalysisProgress? = null,
    val blueprintSession: BlueprintSession? = null,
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
        val activeFilter: PortFilter = PortFilter.ALL,
        val focusCounter: Int = 0,
        val isAnalyzingPhoto: Boolean = false,
        val analysisProgress: RackAnalysisProgress? = null,
        val blueprintSession: BlueprintSession? = null,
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
            activeFilter = tr.activeFilter,
            focusCounter = tr.focusCounter,
            isAnalyzingPhoto = tr.isAnalyzingPhoto,
            analysisProgress = tr.analysisProgress,
            blueprintSession = tr.blueprintSession,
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
            repo.purgeLegacyDemoRacksIfPresent()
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
                openInspectorSheet = openSheet,
                pingResult = null,
                pingHistory = emptyList(),
                tcpResults = emptyList(),
                focusCounter = if (zoomToPort) it.focusCounter + 1 else it.focusCounter
            )
        }
    }

    fun closeInspectorSheet() {
        stopContinuousPing()
        transient.update { it.copy(openInspectorSheet = false) }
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

    fun cycleColorBy() {
        val cur = uiState.value.settings.colorByMode
        val next = when (cur) {
            ColorByMode.STATUS -> ColorByMode.VLAN
            ColorByMode.VLAN -> ColorByMode.AREA
            ColorByMode.AREA -> ColorByMode.STATUS
        }
        viewModelScope.launch { settingsStore.updateColorBy(next) }
    }

    fun setColorBy(mode: ColorByMode) {
        viewModelScope.launch { settingsStore.updateColorBy(mode) }
    }

    fun toggleShowLabels() {
        val cur = uiState.value.settings.showPortLabels
        viewModelScope.launch { settingsStore.updateShowLabels(!cur) }
    }

    fun toggleShowPatchCables() {
        val cur = uiState.value.settings.showPatchCables
        viewModelScope.launch { settingsStore.updateShowPatchCables(!cur) }
    }

    fun setTheme(mode: AppThemeMode) {
        viewModelScope.launch { settingsStore.updateTheme(mode) }
    }

    fun saveGeminiApiKey(key: String) {
        viewModelScope.launch {
            settingsStore.updateGeminiApiKey(key)
            showToast(
                if (key.isNotBlank()) "API Key de IA Visión guardada" else "API Key eliminada (modo offline activo)"
            )
        }
    }

    fun updatePingConfig(count: Int, timeoutMs: Int) {
        viewModelScope.launch {
            settingsStore.updatePingConfig(count, timeoutMs, false)
            showToast("Configuración de Ping guardada")
        }
    }

    // --- Smart Photo Scan & Rack Schematic Generation ---

    fun analyzePhotoUri(uri: Uri) {
        viewModelScope.launch {
            transient.update {
                it.copy(
                    isAnalyzingPhoto = true,
                    analysisProgress = RackAnalysisProgress("Cargando imagen...", 0.1f)
                )
            }
            try {
                val bmp = repo.loadOrientedBitmap(uri, 2048)
                val key = uiState.value.settings.geminiApiKey
                val outcome = RackVisionAnalyzer.analyzeRackPhoto(bmp, key) { prog ->
                    transient.update { it.copy(analysisProgress = prog) }
                }
                if (outcome.preparedBitmap !== bmp) {
                    bmp.recycle()
                }
                val bp = outcome.blueprint
                val rackIdx = uiState.value.racks.size + 1
                val autoCode = "RACK-${rackIdx.toString().padStart(2, '0')}"

                val summaryMsg = buildString {
                    append(bp.analysisSummary)
                    if (!outcome.fallbackReason.isNullOrBlank()) {
                        append(" (IA falló: ${outcome.fallbackReason}; usando detección local)")
                    }
                }

                transient.update {
                    it.copy(
                        isAnalyzingPhoto = false,
                        analysisProgress = null,
                        blueprintSession = BlueprintSession(
                            isEditingExisting = false,
                            editingRackId = null,
                            initialName = if (bp.suggestedName == "Rack Escaneado") "Rack $rackIdx" else bp.suggestedName,
                            initialCode = if (bp.suggestedCode == "RACK-01" && rackIdx > 1) autoCode else bp.suggestedCode,
                            initialLocation = "",
                            initialNfcTag = "KRAIS-$autoCode",
                            initialDescription = bp.analysisSummary,
                            initialUnits = bp.toDraftUnits(),
                            existingPorts = emptyList(),
                            existingImagePath = "",
                            referenceBitmap = outcome.preparedBitmap,
                            sourceLabel = bp.sourceLabel,
                            analysisSummary = summaryMsg
                        )
                    )
                }
            } catch (e: Exception) {
                transient.update { it.copy(isAnalyzingPhoto = false, analysisProgress = null) }
                showToast("Error al analizar foto: ${e.message}")
            }
        }
    }

    fun reanalyzeActiveDraftWithGemini(newApiKey: String) {
        val session = uiState.value.blueprintSession ?: return
        val bmp = session.referenceBitmap ?: return
        viewModelScope.launch {
            if (newApiKey.isNotBlank()) {
                settingsStore.updateGeminiApiKey(newApiKey)
            }
            val keyToUse = newApiKey.ifBlank { uiState.value.settings.geminiApiKey }
            if (keyToUse.isBlank()) {
                showToast("Ingresa una Gemini API Key para analizar con IA")
                return@launch
            }
            transient.update {
                it.copy(
                    isAnalyzingPhoto = true,
                    analysisProgress = RackAnalysisProgress("Re-analizando con IA Gemini Vision...", 0.5f)
                )
            }
            try {
                val outcome = RackVisionAnalyzer.analyzeRackPhoto(bmp, keyToUse) { prog ->
                    transient.update { it.copy(analysisProgress = prog) }
                }
                val bp = outcome.blueprint
                transient.update {
                    it.copy(
                        isAnalyzingPhoto = false,
                        analysisProgress = null,
                        blueprintSession = session.copy(
                            initialUnits = bp.toDraftUnits(),
                            sourceLabel = bp.sourceLabel,
                            analysisSummary = if (outcome.usedGeminiAi) {
                                bp.analysisSummary
                            } else {
                                "No se pudo conectar a Gemini (${outcome.fallbackReason ?: "error de red"}). Manteniendo detección local."
                            }
                        )
                    )
                }
            } catch (e: Exception) {
                transient.update { it.copy(isAnalyzingPhoto = false, analysisProgress = null) }
                showToast("Error en re-análisis: ${e.message}")
            }
        }
    }

    fun openManualRackBuilder() {
        val rackIdx = uiState.value.racks.size + 1
        val code = "RACK-${rackIdx.toString().padStart(2, '0')}"
        val starter = RackVisionAnalyzer.fallbackDefaultRackUnits().map { u ->
            BlueprintDraftUnit(
                id = "u-${UUID.randomUUID().toString().take(8)}",
                unitType = u.unitType,
                name = u.name,
                modelHint = u.modelHint,
                uHeight = u.uHeight,
                portCount = u.portCount,
                sfpCount = u.sfpCount,
                layout = u.layout,
                blocks = u.blocks,
                hasPoe = u.hasPoe
            )
        }
        transient.update {
            it.copy(
                blueprintSession = BlueprintSession(
                    isEditingExisting = false,
                    editingRackId = null,
                    initialName = "Gabinete Principal",
                    initialCode = code,
                    initialLocation = "",
                    initialNfcTag = "KRAIS-$code",
                    initialDescription = "",
                    initialUnits = starter,
                    existingPorts = emptyList(),
                    existingImagePath = "",
                    referenceBitmap = null,
                    sourceLabel = "Constructor Manual",
                    analysisSummary = "Personaliza los equipos de tu rack y genera su diseño limpio al instante."
                )
            )
        }
    }

    fun openEditRackStructure(rack: RackItem) {
        val drafts = rack.units.sortedBy { it.sortOrder }.map { u ->
            BlueprintDraftUnit(
                id = u.id,
                unitType = u.unitType,
                name = u.name,
                modelHint = u.modelHint,
                uHeight = u.uHeight,
                portCount = u.portCount,
                sfpCount = u.sfpCount,
                layout = u.layout,
                blocks = u.blocks,
                hasPoe = u.hasPoe
            )
        }
        transient.update {
            it.copy(
                blueprintSession = BlueprintSession(
                    isEditingExisting = true,
                    editingRackId = rack.id,
                    initialName = rack.name,
                    initialCode = rack.code,
                    initialLocation = rack.location,
                    initialNfcTag = rack.nfcTagId,
                    initialDescription = rack.description,
                    initialUnits = drafts,
                    existingPorts = rack.ports,
                    existingImagePath = rack.imagePath,
                    referenceBitmap = null,
                    sourceLabel = rack.blueprintSource,
                    analysisSummary = "Los puntos ya asignados (IPs, áreas, VLANs) se conservarán al ajustar los equipos."
                )
            )
        }
    }

    fun closeBlueprintSession() {
        transient.update { it.copy(blueprintSession = null) }
    }

    fun saveBlueprintSession(
        name: String,
        code: String,
        location: String,
        nfcTagId: String,
        description: String,
        draftUnits: List<BlueprintDraftUnit>
    ) {
        val session = uiState.value.blueprintSession ?: return
        viewModelScope.launch {
            try {
                val targetRackId = session.editingRackId
                    ?: "rack-${code.lowercase().replace(Regex("[^a-z0-9]+"), "-")}-${UUID.randomUUID().toString().take(4)}"

                val savedPhotoPath = when {
                    session.referenceBitmap != null -> repo.saveBitmapAsReferencePhoto(session.referenceBitmap, targetRackId)
                    else -> session.existingImagePath
                }

                val units = draftUnits.mapIndexed { idx, d ->
                    RackUnitItem(
                        id = d.id,
                        rackId = targetRackId,
                        sortOrder = idx,
                        unitType = d.unitType,
                        name = d.name.trim().ifBlank { RackVisionAnalyzer.defaultUnitCode(d.unitType, idx + 1) },
                        modelHint = d.modelHint.trim(),
                        uHeight = d.uHeight.coerceIn(1, 6),
                        portCount = d.portCount.coerceIn(0, 48),
                        sfpCount = d.sfpCount.coerceIn(0, 8),
                        layout = d.layout,
                        blocks = d.blocks.coerceIn(1, 6),
                        hasPoe = d.hasPoe
                    )
                }

                val activeMap = draftUnits.associate { it.id to it.activePortNumbers }
                val specialMap = draftUnits.associate { it.id to it.specialPortLabels }
                val ports = SchematicLayoutEngine.buildPortsForUnits(
                    rackId = targetRackId,
                    units = units,
                    existingPorts = session.existingPorts,
                    activeSlotsByUnitId = activeMap,
                    specialLabelsByUnitId = specialMap
                )

                val sumU = units.sumOf { it.uHeight }
                val rack = RackItem(
                    id = targetRackId,
                    name = name,
                    code = code,
                    location = location,
                    description = description,
                    nfcTagId = nfcTagId,
                    imagePath = savedPhotoPath,
                    updatedAt = System.currentTimeMillis(),
                    totalU = maxOf(sumU + 2, 8),
                    blueprintSource = session.sourceLabel,
                    units = units,
                    ports = ports
                )

                repo.saveRackGraph(rack, units, ports)
                settingsStore.updateActiveRackId(rack.id)
                transient.update {
                    it.copy(
                        blueprintSession = null,
                        selectedPortId = null,
                        openInspectorSheet = false
                    )
                }
                showToast("Plano ${rack.code} generado (${ports.size} puntos ordenados)")
            } catch (e: Exception) {
                showToast("Error al guardar plano: ${e.message}")
            }
        }
    }

    fun savePort(updated: PortItem, syncLinkedPort: Boolean, advanceNext: Boolean) {
        val rack = uiState.value.activeRack ?: return
        viewModelScope.launch {
            val toSave = mutableListOf(updated)
            if (syncLinkedPort && updated.linkedPortId.isNotBlank()) {
                val target = rack.ports.firstOrNull { it.id == updated.linkedPortId }
                if (target != null) {
                    toSave += target.copy(
                        office = updated.office,
                        wallOutlet = updated.wallOutlet,
                        device = updated.device,
                        ip = updated.ip,
                        vlan = updated.vlan,
                        vlanName = updated.vlanName,
                        status = updated.status,
                        cable = updated.cable,
                        linkedPortId = updated.id
                    )
                }
            }
            repo.upsertPorts(toSave)
            if (advanceNext && rack.ports.size > 1) {
                val idx = rack.ports.indexOfFirst { it.id == updated.id }
                val nextIdx = if (idx < 0) 0 else (idx + 1) % rack.ports.size
                val nextPort = rack.ports[nextIdx]
                transient.update {
                    it.copy(
                        selectedPortId = nextPort.id,
                        openInspectorSheet = true,
                        pingResult = null,
                        pingHistory = emptyList(),
                        tcpResults = emptyList(),
                        focusCounter = it.focusCounter + 1
                    )
                }
                showToast("${updated.label} guardado · Siguiente: ${nextPort.label}")
            } else {
                showToast("Punto ${updated.label} guardado")
            }
        }
    }

    fun deleteRack(rack: RackItem) {
        viewModelScope.launch {
            repo.deleteRack(rack)
            val fallback = uiState.value.racks.firstOrNull { it.id != rack.id }
            settingsStore.updateActiveRackId(fallback?.id ?: "")
            transient.update {
                it.copy(
                    selectedPortId = null,
                    openInspectorSheet = false
                )
            }
            showToast("Rack ${rack.code} eliminado")
        }
    }

    fun clearAllRacks() {
        viewModelScope.launch {
            repo.clearAllRacks()
            settingsStore.updateActiveRackId("")
            transient.update {
                it.copy(
                    selectedPortId = null,
                    openInspectorSheet = false
                )
            }
            showToast("Todos los racks fueron eliminados")
        }
    }

    // --- Ping & TCP ---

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
                    allowDemoFallback = false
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
                    allowDemoFallback = false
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
}
