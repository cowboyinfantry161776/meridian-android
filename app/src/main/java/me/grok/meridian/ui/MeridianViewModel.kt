package me.grok.meridian.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import me.grok.meridian.MeridianApplication
import me.grok.meridian.data.AtlasCounty
import me.grok.meridian.data.AtlasShape
import me.grok.meridian.data.BriefingFilters
import me.grok.meridian.data.CivilMode
import me.grok.meridian.data.DeskSnapshot
import me.grok.meridian.data.DeskTab
import me.grok.meridian.data.FeedKind
import me.grok.meridian.data.ReportDetail
import me.grok.meridian.data.TimeWindow
import me.grok.meridian.BuildConfig
import me.grok.meridian.data.AndroidVersionManifest
import me.grok.meridian.data.ApkInstaller
import me.grok.meridian.data.UpdateCheckResult
import me.grok.meridian.data.UpdateChecker
import me.grok.meridian.data.UsAtlas
import me.grok.meridian.data.civilCategoryLabel
import java.io.File
import me.grok.meridian.data.ioMessage
import me.grok.meridian.data.kindLabel
import me.grok.meridian.data.levelLabel
import me.grok.meridian.data.statusLabel
import me.grok.meridian.data.CivilReport
import me.grok.meridian.data.FlushOutcome
import me.grok.meridian.data.OutboxItem
import me.grok.meridian.data.OutboxSync
import me.grok.meridian.data.RadioPassParser
import me.grok.meridian.data.toPendingCivilReport

enum class RootPane { Briefing, Desk, Settings }

data class MeridianUiState(
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val snapshot: DeskSnapshot? = null,
    val error: String? = null,
    val pane: RootPane = RootPane.Briefing,
    val tab: DeskTab = DeskTab.Actions,
    val query: String = "",
    val window: TimeWindow = TimeWindow.Days7,
    val region: String = "all",
    val kind: String = "all",
    val theaterId: String = "all",
    val sector: String = "all",
    val medium: String = "all",
    val watchedOnly: Boolean = false,
    val watched: Set<String> = emptySet(),
    val selected: ReportDetail? = null,
    val selectedTheaterId: String? = null,
    val baseUrlDraft: String = "",
    val civilHours: Int = 24,
    val civilCategory: String = "all",
    val civilBusy: Boolean = false,
    val civilMessage: String? = null,
    val submitCategory: String = "other",
    val submitLat: String = "",
    val submitLon: String = "",
    val submitNote: String = "",
    val civilMode: CivilMode = CivilMode.Board,
    val selectedStateId: String? = null,
    val selectedCountyId: String? = null,
    val stateQuery: String = "",
    val countyQuery: String = "",
    val updateManifest: AndroidVersionManifest? = null,
    val updateVisible: Boolean = false,
    val updateBusy: Boolean = false,
    val updateMessage: String? = null,
    val versionLabel: String = "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
    val pendingSyncCount: Int = 0,
    val quarantinedItems: List<OutboxItem> = emptyList(),
    val pendingCivilReports: List<CivilReport> = emptyList(),
    val syncUrlDraft: String = "",
    val mr1Draft: String = "",
    val outboxMessage: String? = null,
)

class MeridianViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as MeridianApplication
    private val _state = MutableStateFlow(
        MeridianUiState(
            watched = app.watch.ids(),
            baseUrlDraft = app.settings.baseUrl(),
            syncUrlDraft = app.settings.syncBaseUrl(),
        ),
    )
    val state: StateFlow<MeridianUiState> = _state.asStateFlow()
    val atlas: UsAtlas = app.atlas
    val worldOutline: List<AtlasShape> = app.worldOutline
    private val updates = UpdateChecker()
    private val outboxSync = OutboxSync(app.outbox, app.repository)

    init {
        viewModelScope.launch {
            val cached = app.repository.loadCached()
            if (cached != null) {
                _state.update { it.copy(snapshot = cached, loading = false, civilHours = cached.civilHours) }
            }
            refresh()
        }
        viewModelScope.launch {
            app.outbox.updates.collect { snapshot ->
                _state.update {
                    it.copy(
                        pendingSyncCount = snapshot.pendingCount,
                        quarantinedItems = snapshot.quarantined,
                        pendingCivilReports = snapshot.pending.mapNotNull { item -> item.toPendingCivilReport() },
                    )
                }
            }
        }
        checkForUpdates(silent = true)
    }

    fun refresh() {
        viewModelScope.launch {
            _state.update { it.copy(refreshing = true, error = if (it.snapshot == null) it.error else null) }
            try {
                val snapshot = app.repository.refresh(_state.value.civilHours)
                _state.update {
                    it.copy(
                        loading = false,
                        refreshing = false,
                        snapshot = snapshot,
                        error = null,
                        civilHours = snapshot.civilHours,
                    )
                }
            } catch (error: Exception) {
                val cached = app.repository.loadCached()
                _state.update {
                    it.copy(
                        loading = false,
                        refreshing = false,
                        snapshot = cached ?: it.snapshot,
                        error = if (cached != null || it.snapshot != null) {
                            "Offline. Showing the last loaded briefing."
                        } else {
                            ioMessage(error)
                        },
                    )
                }
            }
        }
    }

    fun setPane(pane: RootPane) = _state.update { it.copy(pane = pane, selected = null) }
    fun setTab(tab: DeskTab) = _state.update { it.copy(tab = tab, selected = null, selectedTheaterId = null) }
    fun setQuery(query: String) = _state.update { it.copy(query = query) }
    fun setWindow(window: TimeWindow) = _state.update { it.copy(window = window) }
    fun setRegion(region: String) = _state.update { it.copy(region = region) }
    fun setKind(kind: String) = _state.update { it.copy(kind = kind, watchedOnly = false) }
    fun setTheater(id: String) = _state.update { it.copy(theaterId = id) }
    fun setSector(sector: String) = _state.update { it.copy(sector = sector) }
    fun setMedium(medium: String) = _state.update { it.copy(medium = medium) }
    fun setWatchedOnly(value: Boolean) = _state.update { it.copy(watchedOnly = value, kind = if (value) "all" else it.kind) }
    fun setBaseUrlDraft(value: String) = _state.update { it.copy(baseUrlDraft = value) }
    fun setCivilCategory(value: String) = _state.update { it.copy(civilCategory = value) }
    fun setSubmitCategory(value: String) = _state.update { it.copy(submitCategory = value) }
    fun setSubmitLat(value: String) = _state.update { it.copy(submitLat = value) }
    fun setSubmitLon(value: String) = _state.update { it.copy(submitLon = value) }
    fun setSubmitNote(value: String) = _state.update { it.copy(submitNote = value) }
    fun setSyncUrlDraft(value: String) = _state.update { it.copy(syncUrlDraft = value) }
    fun setMr1Draft(value: String) = _state.update { it.copy(mr1Draft = value) }
    fun closeDetail() = _state.update { it.copy(selected = null) }
    fun selectTheater(id: String?) = _state.update { it.copy(selectedTheaterId = id) }
    fun setCivilMode(mode: CivilMode) = _state.update { it.copy(civilMode = mode) }
    fun setStateQuery(value: String) = _state.update { it.copy(stateQuery = value) }
    fun setCountyQuery(value: String) = _state.update { it.copy(countyQuery = value) }

    fun selectState(id: String) = _state.update {
        it.copy(selectedStateId = id, selectedCountyId = null, countyQuery = "")
    }

    fun selectCounty(county: AtlasCounty) = _state.update {
        it.copy(
            selectedStateId = county.state,
            selectedCountyId = county.id,
            civilMode = CivilMode.County,
        )
    }

    fun openFeedItem(id: String, kind: FeedKind) {
        when (kind) {
            FeedKind.Action -> openAction(id)
            FeedKind.Cyber -> openCyber(id)
            FeedKind.Down -> openComms(id)
        }
    }

    fun toggleWatch(id: String) {
        val next = app.watch.toggle(id)
        _state.update { it.copy(watched = next) }
    }

    fun saveBaseUrl() {
        val normalized = BriefingFilters.normalizeBaseUrl(_state.value.baseUrlDraft)
        app.settings.setBaseUrl(normalized)
        _state.update { it.copy(baseUrlDraft = normalized, pane = RootPane.Briefing) }
        refresh()
    }

    fun saveSyncUrl() {
        app.settings.setSyncBaseUrl(_state.value.syncUrlDraft)
        val saved = app.settings.syncBaseUrl()
        _state.update { it.copy(syncUrlDraft = saved, outboxMessage = "Sync URL saved.") }
    }

    fun openAction(id: String) {
        val snapshot = _state.value.snapshot ?: return
        val action = snapshot.briefing.actions.firstOrNull { it.id == id } ?: return
        val theater = snapshot.theaters.firstOrNull { it.id == action.theaterId }
        _state.update {
            it.copy(
                selected = ReportDetail(
                    id = action.id,
                    kicker = "${kindLabel(action.kind)} · ${levelLabel(action.level)}",
                    whenLabel = BriefingFilters.formatDate(action.date, action.precision),
                    title = action.title,
                    meta = listOfNotNull(action.place, theater?.name).joinToString(" · "),
                    summary = action.summary,
                    notedLabel = "Actors",
                    noted = action.actors,
                    source = action.source,
                    url = action.url,
                    tone = "accent",
                    critical = action.level == "critical",
                ),
            )
        }
    }

    fun openCyber(id: String) {
        val item = _state.value.snapshot?.briefing?.cyber?.firstOrNull { it.id == id } ?: return
        _state.update {
            it.copy(
                selected = ReportDetail(
                    id = item.id,
                    kicker = "${item.kind.replaceFirstChar { ch -> ch.uppercase() }} · ${item.sector}",
                    whenLabel = BriefingFilters.formatDate(item.date, item.precision),
                    title = item.title,
                    meta = item.place,
                    summary = item.summary,
                    notedLabel = "Attribution",
                    noted = item.actors,
                    source = item.source,
                    url = item.url,
                    tone = "cyber",
                    critical = item.level == "critical",
                ),
            )
        }
    }

    fun openComms(id: String) {
        val item = _state.value.snapshot?.briefing?.comms?.firstOrNull { it.id == id } ?: return
        _state.update {
            it.copy(
                selected = ReportDetail(
                    id = item.id,
                    kicker = "${statusLabel(item.status)} · ${item.medium}",
                    whenLabel = BriefingFilters.formatDate(item.date, item.precision),
                    title = item.title,
                    meta = item.place,
                    summary = item.summary,
                    notedLabel = "Noted",
                    noted = item.actors,
                    source = item.source,
                    url = item.url,
                    tone = "down",
                    critical = item.status != "restored",
                ),
            )
        }
    }

    fun openCivil(id: String) {
        val item = _state.value.pendingCivilReports.firstOrNull { it.id == id }
            ?: _state.value.snapshot?.civil?.reports?.firstOrNull { it.id == id }
            ?: return
        _state.update {
            it.copy(
                selected = ReportDetail(
                    id = item.id,
                    kicker = "${civilCategoryLabel(item.category)} · ${item.status}",
                    whenLabel = item.created_at,
                    title = listOf(item.county_name, item.county_fips).filter { part -> part.isNotBlank() }.joinToString(" "),
                    meta = when {
                        item.pendingSync -> "Waiting to sync"
                        item.own -> "Your report"
                        else -> "County report"
                    },
                    summary = item.note ?: "No note on this pin.",
                    notedLabel = "Status",
                    noted = item.status,
                    source = "Civil defense board",
                    url = null,
                    tone = "accent",
                    critical = item.status != "resolved",
                ),
            )
        }
    }

    fun setCivilHours(hours: Int) {
        _state.update { it.copy(civilHours = hours, civilBusy = true, civilMessage = null) }
        viewModelScope.launch {
            try {
                val board = app.repository.refreshCivil(hours)
                _state.update { current ->
                    current.copy(
                        civilBusy = false,
                        snapshot = current.snapshot?.copy(civil = board, civilHours = hours),
                    )
                }
            } catch (error: Exception) {
                _state.update { it.copy(civilBusy = false, civilMessage = ioMessage(error)) }
            }
        }
    }

    fun submitCivil() {
        val lat = _state.value.submitLat.toDoubleOrNull()
        val lon = _state.value.submitLon.toDoubleOrNull()
        if (lat == null || lon == null) {
            _state.update { it.copy(civilMessage = "Enter a latitude and longitude for the pin.") }
            return
        }
        _state.update { it.copy(civilBusy = true, civilMessage = null) }
        viewModelScope.launch {
            val item = app.outbox.enqueueCivilReport(
                category = _state.value.submitCategory,
                lat = lat,
                lon = lon,
                note = _state.value.submitNote,
                token = app.settings.civilToken(),
            )
            when (val outcome = outboxSync.flushOne(item)) {
                is FlushOutcome.Sent -> _state.update { current ->
                    current.copy(
                        civilBusy = false,
                        submitNote = "",
                        civilMessage = "Report submitted.",
                        snapshot = outcome.civil?.let { board -> current.snapshot?.copy(civil = board) }
                            ?: current.snapshot,
                    )
                }
                is FlushOutcome.Retry -> {
                    app.networkMonitor.requestSync()
                    _state.update {
                        it.copy(
                            civilBusy = false,
                            submitNote = "",
                            civilMessage = "Saved offline. Will send when connected.",
                        )
                    }
                }
                is FlushOutcome.Quarantine -> _state.update {
                    it.copy(civilBusy = false, civilMessage = outcome.error)
                }
            }
        }
    }

    fun importMr1() {
        val raw = _state.value.mr1Draft
        val pass = try {
            RadioPassParser.parse(raw)
        } catch (error: Exception) {
            _state.update { it.copy(civilMessage = error.message ?: "That is not a Meridian radio pass.") }
            return
        }
        _state.update { it.copy(civilBusy = true, civilMessage = null) }
        viewModelScope.launch {
            val item = app.outbox.enqueueMr1(pass)
            when (val outcome = outboxSync.flushOne(item)) {
                is FlushOutcome.Sent -> _state.update { current ->
                    current.copy(
                        civilBusy = false,
                        mr1Draft = "",
                        civilMessage = "Radio pass filed.",
                        snapshot = outcome.civil?.let { board -> current.snapshot?.copy(civil = board) }
                            ?: current.snapshot,
                    )
                }
                is FlushOutcome.Retry -> {
                    app.networkMonitor.requestSync()
                    _state.update {
                        it.copy(
                            civilBusy = false,
                            mr1Draft = "",
                            civilMessage = "Saved offline. Will send when connected.",
                        )
                    }
                }
                is FlushOutcome.Quarantine -> _state.update {
                    it.copy(civilBusy = false, civilMessage = outcome.error)
                }
            }
        }
    }

    fun syncOutboxNow() {
        viewModelScope.launch {
            app.outbox.resetDueBackoff()
            app.networkMonitor.requestSync(replace = true)
            val report = outboxSync.flushDue()
            _state.update { current ->
                current.copy(
                    outboxMessage = when {
                        report.stoppedOnNetworkError -> "Saved offline. Will send when connected."
                        report.sent > 0 -> "Synced ${report.sent} item${if (report.sent == 1) "" else "s"}."
                        current.pendingSyncCount == 0 -> "Outbox is empty."
                        else -> "Nothing due to sync yet."
                    },
                    snapshot = report.lastCivil?.let { board -> current.snapshot?.copy(civil = board) }
                        ?: current.snapshot,
                )
            }
        }
    }

    fun retryQuarantined(clientEventId: String) {
        viewModelScope.launch {
            app.outbox.retryQuarantined(clientEventId)
            app.networkMonitor.requestSync(replace = true)
        }
    }

    fun deleteOutboxItem(clientEventId: String) {
        viewModelScope.launch { app.outbox.delete(clientEventId) }
    }

    fun dismissUpdate() = _state.update { it.copy(updateVisible = false) }

    fun checkForUpdates(silent: Boolean = false) {
        viewModelScope.launch {
            if (!silent) {
                _state.update { it.copy(updateBusy = true, updateMessage = null) }
            }
            val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                val updateBaseUrl = BuildConfig.UPDATE_BASE_URL.ifBlank { app.settings.baseUrl() }
                updates.fetch(updateBaseUrl, BuildConfig.VERSION_CODE)
            }
            when (result) {
                is UpdateCheckResult.Available -> _state.update {
                    it.copy(
                        updateBusy = false,
                        updateManifest = result.manifest,
                        updateVisible = true,
                        updateMessage = if (silent) null else "Version ${result.manifest.versionName} is available.",
                    )
                }
                UpdateCheckResult.UpToDate -> _state.update {
                    it.copy(
                        updateBusy = false,
                        updateManifest = null,
                        updateVisible = false,
                        updateMessage = if (silent) null else "Meridian is up to date.",
                    )
                }
                is UpdateCheckResult.Unavailable -> _state.update {
                    it.copy(
                        updateBusy = false,
                        updateMessage = if (silent) null else result.reason,
                    )
                }
            }
        }
    }

    fun installUpdate() {
        val manifest = _state.value.updateManifest ?: return
        viewModelScope.launch {
            _state.update { it.copy(updateBusy = true, updateMessage = null) }
            try {
                val apk = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    val dir = File(app.cacheDir, "updates").apply { mkdirs() }
                    val dest = File(dir, "meridian-android.apk")
                    updates.downloadApk(manifest.apkUrl, dest)
                    dest
                }
                if (!ApkInstaller.canInstall(app)) {
                    app.startActivity(ApkInstaller.unknownSourcesIntent(app))
                    _state.update {
                        it.copy(
                            updateBusy = false,
                            updateMessage = "Allow Meridian to install updates, then tap Update Now again.",
                        )
                    }
                    return@launch
                }
                ApkInstaller.install(app, apk)
                _state.update { it.copy(updateBusy = false, updateVisible = false) }
            } catch (error: Exception) {
                _state.update { it.copy(updateBusy = false, updateMessage = ioMessage(error)) }
            }
        }
    }

    fun disputeCivil(id: String) {
        if (id.startsWith("pending-")) {
            _state.update { it.copy(civilMessage = "This pin is still waiting to sync.") }
            return
        }
        _state.update { it.copy(civilBusy = true, civilMessage = null) }
        viewModelScope.launch {
            val item = app.outbox.enqueueCivilDispute(id, app.settings.civilToken())
            when (val outcome = outboxSync.flushOne(item)) {
                is FlushOutcome.Sent -> _state.update { current ->
                    current.copy(
                        civilBusy = false,
                        selected = null,
                        snapshot = outcome.civil?.let { board -> current.snapshot?.copy(civil = board) }
                            ?: current.snapshot,
                    )
                }
                is FlushOutcome.Retry -> {
                    app.networkMonitor.requestSync()
                    _state.update {
                        it.copy(
                            civilBusy = false,
                            selected = null,
                            civilMessage = "Saved offline. Will send when connected.",
                        )
                    }
                }
                is FlushOutcome.Quarantine -> _state.update {
                    it.copy(civilBusy = false, civilMessage = outcome.error)
                }
            }
        }
    }
}
