package me.grok.meridian.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import android.content.res.Configuration
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.grok.meridian.data.ACTION_KINDS
import me.grok.meridian.data.BriefingFilters
import me.grok.meridian.data.CIVIL_CATEGORIES
import me.grok.meridian.data.CIVIL_HOURS
import me.grok.meridian.data.CYBER_SECTORS
import me.grok.meridian.data.CivilMode
import me.grok.meridian.data.CommsIncident
import me.grok.meridian.data.CyberIncident
import me.grok.meridian.data.DeskTab
import me.grok.meridian.data.FeedKind
import me.grok.meridian.data.STATE_ABBR
import me.grok.meridian.data.MilitaryAction
import me.grok.meridian.data.REGIONS
import me.grok.meridian.data.ReportDetail
import me.grok.meridian.data.Theater
import me.grok.meridian.data.TimeWindow
import me.grok.meridian.data.civilCategoryLabel
import me.grok.meridian.data.kindLabel
import me.grok.meridian.data.levelLabel
import me.grok.meridian.data.statusLabel
import me.grok.meridian.data.CivilReport
import me.grok.meridian.data.NwsAlert
import me.grok.meridian.data.OutboxItem
import me.grok.meridian.data.nwsByCounty
import me.grok.meridian.data.OutboxKind
import me.grok.meridian.ui.theme.Accent
import me.grok.meridian.ui.theme.AccentFg
import me.grok.meridian.ui.theme.Cyber
import me.grok.meridian.ui.theme.Down
import me.grok.meridian.ui.theme.Fg
import me.grok.meridian.ui.theme.Ink
import me.grok.meridian.ui.theme.InkSoft
import me.grok.meridian.ui.theme.Line
import me.grok.meridian.ui.theme.Muted
import me.grok.meridian.ui.theme.Newsreader
import me.grok.meridian.ui.theme.Outfit
import me.grok.meridian.ui.theme.Paper
import me.grok.meridian.ui.theme.PaperInk
import me.grok.meridian.ui.theme.Surface
import me.grok.meridian.ui.theme.Surface2

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MeridianRoot(viewModel: MeridianViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snapshot = state.snapshot

    val configuration = LocalConfiguration.current
    val wideLayout = configuration.screenWidthDp >= 600 ||
        configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    Scaffold(
        containerColor = Ink,
        bottomBar = {
            if (!wideLayout) {
                NavigationBar(containerColor = Ink, contentColor = Fg) {
                    NavigationBarItem(
                        selected = state.pane == RootPane.Briefing,
                        onClick = { viewModel.setPane(RootPane.Briefing) },
                        icon = { Icon(Icons.Outlined.Public, contentDescription = "Briefing") },
                        label = { Text("Briefing") },
                        colors = navColors(),
                    )
                    NavigationBarItem(
                        selected = state.pane == RootPane.Desk,
                        onClick = { viewModel.setPane(RootPane.Desk) },
                        icon = { Icon(Icons.Outlined.Search, contentDescription = "Desk") },
                        label = { Text("Desk") },
                        colors = navColors(),
                    )
                    NavigationBarItem(
                        selected = state.pane == RootPane.Settings,
                        onClick = { viewModel.setPane(RootPane.Settings) },
                        icon = { Icon(Icons.Outlined.Settings, contentDescription = "Settings") },
                        label = { Text("Settings") },
                        colors = navColors(),
                    )
                }
            }
        },
    ) { padding ->
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(Ink),
        ) {
            if (wideLayout) {
                LeftMenuRail(state, viewModel)
            }
            Column(Modifier.weight(1f).fillMaxHeight()) {
                Header(
                    views = snapshot?.views,
                    held = snapshot?.briefing?.anchor,
                    refreshing = state.refreshing,
                    onRefresh = viewModel::refresh,
                )
                if (state.updateVisible && state.updateManifest != null) {
                    UpdateBanner(
                        manifest = state.updateManifest!!,
                        busy = state.updateBusy,
                        message = state.updateMessage,
                        onUpdate = viewModel::installUpdate,
                        onDismiss = viewModel::dismissUpdate,
                    )
                }
                when (state.pane) {
                    RootPane.Desk -> DeskWebView(
                        baseUrl = snapshot?.baseUrl ?: state.baseUrlDraft,
                        modifier = Modifier.weight(1f),
                    )
                    RootPane.Settings -> SettingsPane(state, viewModel)
                    RootPane.Briefing -> BriefingPane(state, viewModel, showTabRail = !wideLayout)
                }
            }
        }
    }

    state.selected?.let { detail ->
        ModalBottomSheet(
            onDismissRequest = viewModel::closeDetail,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = Paper,
            contentColor = PaperInk,
        ) {
            DetailSheet(
                detail = detail,
                watching = detail.id in state.watched,
                canDispute = snapshot?.civil?.session?.canDispute == true &&
                    snapshot.civil.reports.any { it.id == detail.id && !it.own } &&
                    !detail.id.startsWith("pending-"),
                onWatch = { viewModel.toggleWatch(detail.id) },
                onDispute = { viewModel.disputeCivil(detail.id) },
                onClose = viewModel::closeDetail,
            )
        }
    }
}

@Composable
private fun navColors() = NavigationBarItemDefaults.colors(
    selectedIconColor = Accent,
    selectedTextColor = Accent,
    indicatorColor = Surface2,
    unselectedIconColor = Muted,
    unselectedTextColor = Muted,
)

@Composable
private fun Header(views: Int?, held: String?, refreshing: Boolean, onRefresh: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .border(width = 0.dp, color = Color.Transparent)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text("OPEN-SOURCE DESK", color = Muted, fontFamily = Outfit, fontSize = 11.sp, letterSpacing = 1.6.sp)
            Text("Meridian", color = Fg, fontFamily = Newsreader, fontSize = 30.sp)
            Text(
                "Major military actions, placed.",
                color = Muted,
                fontFamily = Newsreader,
                fontStyle = FontStyle.Italic,
                fontSize = 13.sp,
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(views?.toString() ?: "—", color = Fg, fontFamily = Outfit, fontSize = 14.sp)
            Text(if (views == 1) "view" else "views", color = Muted, fontFamily = Outfit, fontSize = 12.sp)
            Text(
                held?.let { BriefingFilters.formatDate(it) } ?: "Held file",
                color = Fg,
                fontFamily = Outfit,
                fontSize = 13.sp,
            )
        }
        IconButton(onClick = onRefresh, enabled = !refreshing) {
            if (refreshing) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Accent, strokeWidth = 2.dp)
            } else {
                Icon(Icons.Outlined.Refresh, contentDescription = "Refresh", tint = Fg)
            }
        }
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(Line))
}

@Composable
private fun BriefingPane(state: MeridianUiState, viewModel: MeridianViewModel, showTabRail: Boolean) {
    Column(Modifier.fillMaxSize()) {
        StatusBanner(state)
        if (showTabRail) TabRow(state.tab, viewModel::setTab)
        when {
            state.loading && state.snapshot == null -> LoadingState()
            state.snapshot == null -> ErrorState(state.error ?: "No briefing loaded.", viewModel::refresh)
            else -> when (state.tab) {
                DeskTab.Actions -> ActionsTab(state, viewModel)
                DeskTab.Theaters -> TheatersTab(state, viewModel)
                DeskTab.Cyber -> CyberTab(state, viewModel)
                DeskTab.All -> AllTab(state, viewModel)
                DeskTab.Down -> DownTab(state, viewModel)
                DeskTab.Civil -> CivilTab(state, viewModel)
                DeskTab.Watched -> WatchedTab(state, viewModel)
            }
        }
    }
}

@Composable
private fun LeftMenuRail(state: MeridianUiState, viewModel: MeridianViewModel) {
    Column(
        Modifier
            .width(168.dp)
            .fillMaxHeight()
            .background(Surface)
            .border(1.dp, Line),
    ) {
        Text(
            "MENU",
            color = Muted,
            fontFamily = Outfit,
            fontSize = 11.sp,
            letterSpacing = 1.4.sp,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
        )
        VerticalScrollRail(Modifier.weight(1f).fillMaxWidth()) {
            FilterChip("Briefing", state.pane == RootPane.Briefing) { viewModel.setPane(RootPane.Briefing) }
            FilterChip("Desk", state.pane == RootPane.Desk) { viewModel.setPane(RootPane.Desk) }
            FilterChip("Settings", state.pane == RootPane.Settings) { viewModel.setPane(RootPane.Settings) }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Line).padding(vertical = 4.dp))
            DeskTab.entries.forEach { tab ->
                FilterChip(tab.label, state.pane == RootPane.Briefing && state.tab == tab) {
                    viewModel.setPane(RootPane.Briefing)
                    viewModel.setTab(tab)
                }
            }
        }
    }
}

@Composable
private fun StatusBanner(state: MeridianUiState) {
    val snapshot = state.snapshot
    val waiting = if (state.pendingSyncCount > 0) {
        "${state.pendingSyncCount} waiting to sync"
    } else {
        null
    }
    val message = when {
        state.error != null -> state.error
        snapshot?.fromCache == true -> "Showing the last loaded briefing."
        snapshot?.warning != null -> snapshot.warning
        else -> null
    }
    val text = listOfNotNull(waiting, message).joinToString(" · ").ifBlank { return }
    Text(
        text,
        color = Accent,
        fontFamily = Outfit,
        fontSize = 12.sp,
        modifier = Modifier
            .fillMaxWidth()
            .background(Surface)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    )
}

@Composable
private fun TabRow(selected: DeskTab, onSelect: (DeskTab) -> Unit) {
    HorizontalScrollRail {
        DeskTab.entries.forEach { tab ->
            FilterChip(tab.label, selected == tab) { onSelect(tab) }
        }
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(Line))
}

@Composable
private fun ActionsTab(state: MeridianUiState, viewModel: MeridianViewModel) {
    val snapshot = state.snapshot ?: return
    val items = BriefingFilters.filterActions(
        actions = snapshot.briefing.actions,
        theaters = snapshot.theaters,
        query = state.query,
        window = state.window,
        anchor = snapshot.briefing.anchor,
        region = state.region,
        kind = state.kind,
        theaterId = state.theaterId,
        watchedOnly = state.watchedOnly,
        watched = state.watched,
    )
    val theatersTouched = items.map { it.theaterId }.toSet().size
    val critical = items.count { it.level == "critical" }
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            StatsRow(
                listOf(
                    items.size.toString() to "Actions",
                    theatersTouched.toString() to "Theaters touched",
                    critical.toString() to "Critical",
                ),
            )
            SearchField(state.query, "Search place, actor, theater", viewModel::setQuery)
            ChipRow {
                TimeWindow.entries.forEach { window ->
                    FilterChip(window.label, state.window == window) { viewModel.setWindow(window) }
                }
            }
            ChipRow {
                FilterChip("All regions", state.region == "all") { viewModel.setRegion("all") }
                REGIONS.forEach { region ->
                    FilterChip(region, state.region == region) { viewModel.setRegion(region) }
                }
            }
            ChipRow {
                FilterChip("Any type", state.kind == "all" && !state.watchedOnly) { viewModel.setKind("all") }
                ACTION_KINDS.forEach { (id, label) ->
                    FilterChip(label, state.kind == id) { viewModel.setKind(id) }
                }
                FilterChip("Watched", state.watchedOnly) { viewModel.setWatchedOnly(!state.watchedOnly) }
            }
        }
        if (items.isEmpty()) {
            item { EmptyNote("No military action in this window.") }
        } else {
            items(items, key = { it.id }) { action ->
                val theater = snapshot.theaters.firstOrNull { it.id == action.theaterId }
                ReportRow(
                    kicker = "${kindLabel(action.kind)} · ${levelLabel(action.level)}",
                    whenLabel = BriefingFilters.formatDate(action.date, action.precision),
                    title = action.title,
                    meta = listOfNotNull(action.place, theater?.name).joinToString(" · "),
                    critical = action.level == "critical",
                    tone = Accent,
                    watched = action.id in state.watched,
                    onClick = { viewModel.openAction(action.id) },
                )
            }
        }
        item { FooterNote(snapshot.briefing.note.ifBlank { "Compiled from open reporting. Claims stay labeled as claims." }) }
    }
}

@Composable
private fun TheatersTab(state: MeridianUiState, viewModel: MeridianViewModel) {
    val snapshot = state.snapshot ?: return
    val items = BriefingFilters.filterTheaters(snapshot.theaters, state.query, state.region)
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            StatsRow(
                listOf(
                    snapshot.theaters.size.toString() to "Theaters",
                    snapshot.theaters.count { it.level == "critical" }.toString() to "Critical",
                    snapshot.briefing.actions.size.toString() to "Actions on file",
                ),
            )
            SearchField(state.query, "Search theater, party, country", viewModel::setQuery)
            ChipRow {
                FilterChip("All regions", state.region == "all") { viewModel.setRegion("all") }
                REGIONS.forEach { region ->
                    FilterChip(region, state.region == region) { viewModel.setRegion(region) }
                }
            }
        }
        if (items.isEmpty()) item { EmptyNote("No theater matches this filter.") }
        items(items, key = { it.id }) { theater ->
            val expanded = state.selectedTheaterId == theater.id
            Column(
                Modifier
                    .fillMaxWidth()
                    .clickable { viewModel.selectTheater(if (expanded) null else theater.id) }
                    .border(width = 0.dp, color = Color.Transparent)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Text(
                    "${levelLabel(theater.level)} · ${theater.region}",
                    color = Muted,
                    fontFamily = Outfit,
                    fontSize = 11.sp,
                    letterSpacing = 1.sp,
                )
                Text(theater.name, color = Fg, fontFamily = Newsreader, fontSize = 20.sp)
                Text(
                    listOf(theater.parties, theater.since, theater.trend).filter { it.isNotBlank() }.joinToString(" · "),
                    color = Muted,
                    fontFamily = Outfit,
                    fontSize = 13.sp,
                )
                if (expanded) {
                    Spacer(Modifier.height(8.dp))
                    Text(theater.summary, color = Fg, fontFamily = Outfit, fontSize = 14.sp)
                    theater.weekEvents?.let {
                        Text("$it events this week", color = Muted, fontFamily = Outfit, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
                    }
                    TextButton(onClick = {
                        viewModel.setTheater(theater.id)
                        viewModel.setTab(DeskTab.Actions)
                    }) { Text("Show actions", color = Accent) }
                }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Line))
        }
        item { FooterNote("Theater notes stay on the held file. Pins mark a city or theater, not an aim point.") }
    }
}

@Composable
private fun CyberTab(state: MeridianUiState, viewModel: MeridianViewModel) {
    val snapshot = state.snapshot ?: return
    val items = BriefingFilters.filterCyber(
        snapshot.briefing.cyber, state.query, state.window, snapshot.briefing.anchor,
        state.region, state.sector, state.watchedOnly, state.watched,
    )
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            StatsRow(
                listOf(
                    items.size.toString() to "Incidents",
                    items.map { it.country ?: it.place }.toSet().size.toString() to "Places",
                    items.count { it.level == "critical" }.toString() to "Critical",
                ),
                tone = Cyber,
            )
            SearchField(state.query, "Search place, sector, actor", viewModel::setQuery)
            ChipRow {
                TimeWindow.entries.forEach { window ->
                    FilterChip(window.label, state.window == window, tone = Cyber) { viewModel.setWindow(window) }
                }
            }
            ChipRow {
                FilterChip("All regions", state.region == "all", tone = Cyber) { viewModel.setRegion("all") }
                REGIONS.forEach { FilterChip(it, state.region == it, tone = Cyber) { viewModel.setRegion(it) } }
            }
            ChipRow {
                FilterChip("Any sector", state.sector == "all" && !state.watchedOnly, tone = Cyber) { viewModel.setSector("all") }
                CYBER_SECTORS.forEach { FilterChip(it, state.sector == it, tone = Cyber) { viewModel.setSector(it) } }
                FilterChip("Watched", state.watchedOnly, tone = Cyber) { viewModel.setWatchedOnly(!state.watchedOnly) }
            }
        }
        if (items.isEmpty()) item { EmptyNote("No cyber incident in this window.") }
        items(items, key = { it.id }) { item ->
            ReportRow(
                kicker = "${item.kind.replaceFirstChar { it.uppercase() }} · ${item.sector}",
                whenLabel = BriefingFilters.formatDate(item.date, item.precision),
                title = item.title,
                meta = item.place,
                critical = item.level == "critical",
                tone = Cyber,
                watched = item.id in state.watched,
                onClick = { viewModel.openCyber(item.id) },
            )
        }
        item {
            FooterNote(
                if (snapshot.briefing.cyberLive) snapshot.briefing.cyberNote
                else "Cyber is a second plate. A pin is the country or city named in the report, not the server.",
            )
        }
    }
}

@Composable
private fun AllTab(state: MeridianUiState, viewModel: MeridianViewModel) {
    val snapshot = state.snapshot ?: return
    val actions = BriefingFilters.filterActions(
        snapshot.briefing.actions, snapshot.theaters, state.query, state.window, snapshot.briefing.anchor,
        state.region, "all", "all", state.watchedOnly, state.watched,
    )
    val cyber = BriefingFilters.filterCyber(
        snapshot.briefing.cyber, state.query, state.window, snapshot.briefing.anchor,
        state.region, "all", state.watchedOnly, state.watched,
    )
    val comms = BriefingFilters.filterComms(
        snapshot.briefing.comms, state.query, state.window, snapshot.briefing.anchor,
        state.region, "all", state.watchedOnly, state.watched,
    )
    val feed = BriefingFilters.unifiedFeed(actions, cyber, comms, snapshot.theaters)
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            StatsRow(
                listOf(
                    actions.size.toString() to "Actions",
                    cyber.size.toString() to "Cyber",
                    comms.size.toString() to "Down",
                ),
            )
            SearchField(state.query, "Search actions, cyber, down", viewModel::setQuery)
            ChipRow {
                TimeWindow.entries.forEach { FilterChip(it.label, state.window == it) { viewModel.setWindow(it) } }
            }
            ChipRow {
                FilterChip("All regions", state.region == "all") { viewModel.setRegion("all") }
                REGIONS.forEach { FilterChip(it, state.region == it) { viewModel.setRegion(it) } }
                FilterChip("Watched", state.watchedOnly) { viewModel.setWatchedOnly(!state.watchedOnly) }
            }
            WorldPlateMap(
                countries = viewModel.worldOutline,
                items = feed,
                onSelect = { viewModel.openFeedItem(it.id, it.kind) },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
        if (feed.isEmpty()) item { EmptyNote("No action, cyber, or down report in this window.") }
        items(feed, key = { "${it.kind}-${it.id}" }) { item ->
            AllFeedRow(item, item.id in state.watched) { viewModel.openFeedItem(item.id, item.kind) }
        }
        item { FooterNote("Military actions, cyber incidents, and communication interruptions on one plate.") }
    }
}

@Composable
private fun AllFeedRow(item: me.grok.meridian.data.AllFeedItem, watched: Boolean, onClick: () -> Unit) {
    val tone = when (item.kind) {
        FeedKind.Action -> Accent
        FeedKind.Cyber -> Cyber
        FeedKind.Down -> Down
    }
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TypeBadge(item.kind)
            Text(item.kicker.uppercase(), color = tone, fontFamily = Outfit, fontSize = 11.sp)
        }
        ReportRow(
            kicker = item.kind.badge,
            whenLabel = BriefingFilters.formatDate(item.date, item.precision),
            title = item.title,
            meta = item.meta,
            critical = item.critical,
            tone = tone,
            watched = watched,
            onClick = onClick,
        )
    }
}

@Composable
private fun TypeBadge(kind: FeedKind) {
    val (label, color) = when (kind) {
        FeedKind.Action -> "ACTION" to Accent
        FeedKind.Cyber -> "CYBER" to Cyber
        FeedKind.Down -> "DOWN" to Down
    }
    Box(
        Modifier
            .border(1.dp, color)
            .background(color.copy(alpha = 0.18f))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Text(label, color = color, fontFamily = Outfit, fontSize = 10.sp, letterSpacing = 1.sp)
    }
}

@Composable
private fun DownTab(state: MeridianUiState, viewModel: MeridianViewModel) {
    val snapshot = state.snapshot ?: return
    val media = snapshot.briefing.comms.map { it.medium }.filter { it.isNotBlank() }.distinct()
    val items = BriefingFilters.filterComms(
        snapshot.briefing.comms, state.query, state.window, snapshot.briefing.anchor,
        state.region, state.medium, state.watchedOnly, state.watched,
    )
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            StatsRow(
                listOf(
                    items.size.toString() to "Interruptions",
                    items.count { it.status == "down" }.toString() to "Down",
                    items.count { it.status == "restored" }.toString() to "Restored",
                ),
                tone = Down,
            )
            SearchField(state.query, "Search place, medium, country", viewModel::setQuery)
            ChipRow {
                TimeWindow.entries.forEach { FilterChip(it.label, state.window == it, tone = Down) { viewModel.setWindow(it) } }
            }
            ChipRow {
                FilterChip("All regions", state.region == "all", tone = Down) { viewModel.setRegion("all") }
                REGIONS.forEach { FilterChip(it, state.region == it, tone = Down) { viewModel.setRegion(it) } }
            }
            ChipRow {
                FilterChip("Any medium", state.medium == "all" && !state.watchedOnly, tone = Down) { viewModel.setMedium("all") }
                media.forEach { FilterChip(it, state.medium == it, tone = Down) { viewModel.setMedium(it) } }
                FilterChip("Watched", state.watchedOnly, tone = Down) { viewModel.setWatchedOnly(!state.watchedOnly) }
            }
        }
        if (items.isEmpty()) item { EmptyNote("No communication interruption in this window. Try Quarter for cable and grid faults.") }
        items(items, key = { it.id }) { item ->
            ReportRow(
                kicker = "${statusLabel(item.status)} · ${item.medium}",
                whenLabel = BriefingFilters.formatDate(item.date, item.precision),
                title = item.title,
                meta = item.place,
                critical = item.status != "restored",
                tone = Down,
                watched = item.id in state.watched,
                onClick = { viewModel.openComms(item.id) },
            )
        }
        item {
            FooterNote(
                if (snapshot.briefing.commsLive) snapshot.briefing.commsNote
                else "Teal squares are reported communication interruptions, not the tower or the cable.",
            )
        }
    }
}

@Composable
private fun CivilTab(state: MeridianUiState, viewModel: MeridianViewModel) {
    Column(Modifier.fillMaxSize()) {
        ChipRow {
            CivilMode.entries.forEach { mode ->
                FilterChip(mode.label, state.civilMode == mode) { viewModel.setCivilMode(mode) }
            }
        }
        when (state.civilMode) {
            CivilMode.Board -> CivilBoardPane(state, viewModel)
            CivilMode.State -> CivilStatePane(state, viewModel)
            CivilMode.County -> CivilCountyPane(state, viewModel)
        }
    }
}

@Composable
private fun CivilBoardPane(state: MeridianUiState, viewModel: MeridianViewModel) {
    val board = state.snapshot?.civil
    val reports = mergedCivilReports(state).filter { report ->
        (state.civilCategory == "all" || report.category == state.civilCategory) &&
            BriefingFilters.matchesQuery(state.query, report.county_name, report.county_fips, report.note, report.category, report.status)
    }
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            StatsRow(
                listOf(
                    reports.size.toString() to "Reports",
                    (board?.scores?.size ?: 0).toString() to "Counties",
                    (board?.session?.tier ?: "—") to "Your tier",
                ),
            )
            state.civilMessage?.let {
                Text(it, color = Accent, fontFamily = Outfit, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
            }
            ChipRow {
                CIVIL_HOURS.forEach { (hours, label) ->
                    FilterChip(label, state.civilHours == hours) { viewModel.setCivilHours(hours) }
                }
            }
            SearchField(state.query, "Search county, note, kind", viewModel::setQuery)
            ChipRow {
                FilterChip("All kinds", state.civilCategory == "all") { viewModel.setCivilCategory("all") }
                CIVIL_CATEGORIES.forEach { (id, label) ->
                    FilterChip(label, state.civilCategory == id) { viewModel.setCivilCategory(id) }
                }
            }
            CivilPlateMap(
                reports = reports,
                onSelect = { viewModel.openCivil(it.id) },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            CivilSubmitCard(state, viewModel)
            Mr1ImportCard(state, viewModel)
        }
        nwsRows(
            alerts = nwsForPlate(state.snapshot?.nws.orEmpty(), state.query),
            live = state.snapshot?.nwsLive != false,
            onOpen = { fips -> viewModel.atlas.county(fips)?.let(viewModel::selectCounty) },
        )
        if (board == null && reports.isEmpty()) item { EmptyNote(state.snapshot?.warning ?: "Could not load civil defense.") }
        else if (reports.isEmpty()) item { EmptyNote("No civil defense reports in this window.") }
        items(reports, key = { it.id.ifBlank { it.county_fips + it.created_at } }) { report ->
            ReportRow(
                kicker = buildString {
                    append("${civilCategoryLabel(report.category)} · ${report.status}")
                    if (report.pendingSync) append(" · waiting to sync")
                    else if (report.own) append(" · yours")
                },
                whenLabel = report.created_at.ifBlank { if (report.pendingSync) "Queued" else "" },
                title = listOf(report.county_name, report.county_fips).filter { it.isNotBlank() }.joinToString(" "),
                meta = report.note ?: "No note",
                critical = report.status != "resolved",
                tone = if (report.pendingSync) Down else Accent,
                watched = report.id in state.watched,
                onClick = { viewModel.openCivil(report.id) },
            )
        }
        item { FooterNote("Civil defense covers every US county. Use State or County search to open a map plate.") }
    }
}

private fun mergedCivilReports(state: MeridianUiState): List<CivilReport> {
    val pending = state.pendingCivilReports
    val live = state.snapshot?.civil?.reports.orEmpty()
    return pending + live
}

@Composable
private fun CivilStatePane(state: MeridianUiState, viewModel: MeridianViewModel) {
    val atlas = viewModel.atlas
    val matches = atlas.searchStates(state.stateQuery)
    val selected = state.selectedStateId?.let { atlas.state(it) }
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            SearchField(state.stateQuery, "Search any US state", viewModel::setStateQuery)
            if (selected != null) {
                StateCountyMap(
                    state = selected,
                    counties = atlas.countiesIn(selected.id),
                    selectedCountyId = state.selectedCountyId,
                    onCounty = viewModel::selectCounty,
                    nws = nwsByCounty(state.snapshot?.nws.orEmpty(), selected.id),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            } else {
                EmptyNote("Search or select a state to open its county map.")
            }
        }
        items(matches, key = { it.id }) { shape ->
            val abbr = STATE_ABBR[shape.id]
            ReportRow(
                kicker = listOfNotNull(abbr, shape.id).joinToString(" · "),
                whenLabel = "${atlas.countiesIn(shape.id).size} counties",
                title = shape.name,
                meta = if (state.selectedStateId == shape.id) "Showing county map" else "Open state plate",
                critical = state.selectedStateId == shape.id,
                tone = Accent,
                watched = false,
                onClick = { viewModel.selectState(shape.id) },
            )
        }
        if (selected != null) {
            nwsRows(
                alerts = nwsForPlate(state.snapshot?.nws.orEmpty(), "", selected.id),
                live = state.snapshot?.nwsLive != false,
                onOpen = { fips -> viewModel.atlas.county(fips)?.let(viewModel::selectCounty) },
            )
        }
    }
}

@Composable
private fun CivilCountyPane(state: MeridianUiState, viewModel: MeridianViewModel) {
    val atlas = viewModel.atlas
    val selectedState = state.selectedStateId?.let { atlas.state(it) }
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            SearchField(state.stateQuery, "Search state first", viewModel::setStateQuery)
            ChipRow {
                atlas.searchStates(state.stateQuery).take(12).forEach { shape ->
                    FilterChip(shape.name, state.selectedStateId == shape.id) { viewModel.selectState(shape.id) }
                }
            }
        }
        if (selectedState == null) {
            item { EmptyNote("County search is scoped to one state. Select a state, then search its counties.") }
        } else {
            item {
                SearchField(state.countyQuery, "Search counties in ${selectedState.name}", viewModel::setCountyQuery)
            }
            val counties = atlas.searchCounties(selectedState.id, state.countyQuery)
            val selectedCounty = state.selectedCountyId?.let { atlas.county(it) }?.takeIf { it.state == selectedState.id }
            if (selectedCounty != null) {
                item {
                    CountySilhouetteMap(
                        county = selectedCounty,
                        stateName = selectedState.name,
                        nws = nwsByCounty(state.snapshot?.nws.orEmpty()),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                    val reports = state.snapshot?.civil?.reports.orEmpty().filter { report ->
                        report.county_fips.filter { ch -> ch.isDigit() }.padStart(5, '0') == selectedCounty.id ||
                            report.county_name.equals(selectedCounty.name, ignoreCase = true)
                    }
                    val countyAlerts = nwsForPlate(state.snapshot?.nws.orEmpty(), "", selectedState.id, selectedCounty.id)
                    Text(
                        if (reports.isEmpty() && countyAlerts.isEmpty()) "No civil-defense reports or NWS alerts for this county."
                        else "${reports.size} civil-defense report${if (reports.size == 1) "" else "s"}",
                        color = Muted,
                        fontFamily = Outfit,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    )
                }
                val reports = state.snapshot?.civil?.reports.orEmpty().filter { report ->
                    report.county_fips.filter { ch -> ch.isDigit() }.padStart(5, '0') == selectedCounty.id ||
                        report.county_name.equals(selectedCounty.name, ignoreCase = true)
                }
                nwsRows(
                    alerts = nwsForPlate(state.snapshot?.nws.orEmpty(), "", selectedState.id, selectedCounty.id),
                    live = state.snapshot?.nwsLive != false,
                    onOpen = { fips -> viewModel.atlas.county(fips)?.let(viewModel::selectCounty) },
                )
                items(reports, key = { it.id.ifBlank { it.county_fips + it.created_at } }) { report ->
                    ReportRow(
                        kicker = "${civilCategoryLabel(report.category)} · ${report.status}",
                        whenLabel = report.created_at,
                        title = listOf(report.county_name, report.county_fips).filter { it.isNotBlank() }.joinToString(" "),
                        meta = report.note ?: "No note",
                        critical = report.status != "resolved",
                        tone = Accent,
                        watched = report.id in state.watched,
                        onClick = { viewModel.openCivil(report.id) },
                    )
                }
            }
            items(counties, key = { it.id }) { county ->
                ReportRow(
                    kicker = "FIPS ${county.id}",
                    whenLabel = selectedState.name,
                    title = county.name,
                    meta = if (state.selectedCountyId == county.id) "Showing county plate" else "Open county plate",
                    critical = state.selectedCountyId == county.id,
                    tone = Accent,
                    watched = false,
                    onClick = { viewModel.selectCounty(county) },
                )
            }
        }
    }
}


private fun nwsForPlate(
    alerts: List<NwsAlert>,
    query: String,
    stateFips: String? = null,
    countyFips: String? = null,
): List<NwsAlert> = alerts.filter { alert ->
    val inPlace = when {
        countyFips != null -> countyFips in alert.counties
        stateFips != null -> alert.counties.any { it.startsWith(stateFips) }
        else -> true
    }
    inPlace && BriefingFilters.matchesQuery(query, alert.event, alert.headline, alert.area, alert.severity)
}

private fun LazyListScope.nwsRows(
    alerts: List<NwsAlert>,
    live: Boolean,
    onOpen: (String) -> Unit,
) {
    item(key = "nws-heading") {
        Text(
            when {
                !live && alerts.isEmpty() -> "NWS · feed quiet"
                alerts.isEmpty() -> "NWS"
                else -> "NWS · ${alerts.size}"
            },
            color = Muted,
            fontFamily = Outfit,
            fontSize = 12.sp,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
    }
    if (alerts.isEmpty()) {
        item(key = "nws-empty") {
            EmptyNote(
                if (!live) "The weather feed did not answer. Self-reports are unchanged."
                else "No NWS warning, watch, or moderate alert on this plate.",
            )
        }
    } else {
        items(alerts, key = { "nws-${it.id}" }) { alert ->
            val fips = alert.counties.firstOrNull().orEmpty()
            ReportRow(
                kicker = "NWS · ${alert.severity.ifBlank { "Alert" }}",
                whenLabel = alert.area,
                title = alert.event.ifBlank { "Weather alert" },
                meta = alert.headline.ifBlank { alert.area.ifBlank { "Official NWS alert" } },
                critical = alert.severity == "Extreme",
                tone = if (alert.severity == "Extreme") Accent else InkSoft,
                watched = false,
                onClick = { if (fips.length == 5) onOpen(fips) },
            )
        }
    }
}

@Composable
private fun CivilSubmitCard(state: MeridianUiState, viewModel: MeridianViewModel) {
    Column(
        Modifier
            .padding(16.dp)
            .border(1.dp, Line)
            .background(Surface)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("Submit a county report", color = Fg, fontFamily = Newsreader, fontSize = 18.sp)
        ChipRow(padded = false) {
            CIVIL_CATEGORIES.forEach { (id, label) ->
                FilterChip(label, state.submitCategory == id) { viewModel.setSubmitCategory(id) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CompactField(state.submitLat, "Latitude", Modifier.weight(1f), viewModel::setSubmitLat)
            CompactField(state.submitLon, "Longitude", Modifier.weight(1f), viewModel::setSubmitLon)
        }
        CompactField(state.submitNote, "Note (optional)", Modifier.fillMaxWidth(), viewModel::setSubmitNote)
        Button(
            onClick = viewModel::submitCivil,
            enabled = !state.civilBusy,
            colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = AccentFg),
        ) { Text(if (state.civilBusy) "Working…" else "Submit report") }
    }
}

@Composable
private fun Mr1ImportCard(state: MeridianUiState, viewModel: MeridianViewModel) {
    Column(
        Modifier
            .padding(horizontal = 16.dp, vertical = 0.dp)
            .padding(bottom = 16.dp)
            .border(1.dp, Line)
            .background(Surface)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("MR1 Radio Pass", color = Fg, fontFamily = Newsreader, fontSize = 18.sp)
        Text(
            "Paste one 67-character packet from Meshtastic or APRS. Example: MR1 F 3853.82N/07702.16W water over the bridge",
            color = Muted,
            fontFamily = Outfit,
            fontSize = 13.sp,
        )
        CompactField(state.mr1Draft, "MR1 F 3853.82N/07702.16W note", Modifier.fillMaxWidth(), viewModel::setMr1Draft)
        Button(
            onClick = viewModel::importMr1,
            enabled = !state.civilBusy,
            colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = AccentFg),
        ) { Text(if (state.civilBusy) "Working…" else "Import pass") }
    }
}

@Composable
private fun WatchedTab(state: MeridianUiState, viewModel: MeridianViewModel) {
    val snapshot = state.snapshot ?: return
    val actions = snapshot.briefing.actions.filter { it.id in state.watched }
    val cyber = snapshot.briefing.cyber.filter { it.id in state.watched }
    val comms = snapshot.briefing.comms.filter { it.id in state.watched }
    val civil = snapshot.civil?.reports.orEmpty().filter { it.id in state.watched }
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            StatsRow(listOf((actions.size + cyber.size + comms.size + civil.size).toString() to "Watched on this device"))
            SearchField(state.query, "Search watched reports", viewModel::setQuery)
        }
        val q = state.query
        val shownActions = actions.filter { BriefingFilters.matchesQuery(q, it.title, it.place, it.summary) }
        val shownCyber = cyber.filter { BriefingFilters.matchesQuery(q, it.title, it.place, it.summary) }
        val shownComms = comms.filter { BriefingFilters.matchesQuery(q, it.title, it.place, it.summary) }
        val shownCivil = civil.filter { BriefingFilters.matchesQuery(q, it.county_name, it.note, it.category) }
        if (shownActions.isEmpty() && shownCyber.isEmpty() && shownComms.isEmpty() && shownCivil.isEmpty()) {
            item { EmptyNote("Watched reports stay on this device only. Open a report and choose Watch.") }
        }
        items(shownActions, key = { "wa-${it.id}" }) { ActionLine(it, snapshot.theaters, state, viewModel) }
        items(shownCyber, key = { "wc-${it.id}" }) { CyberLine(it, state, viewModel) }
        items(shownComms, key = { "wd-${it.id}" }) { item ->
            ReportRow(
                kicker = "${statusLabel(item.status)} · ${item.medium}",
                whenLabel = BriefingFilters.formatDate(item.date, item.precision),
                title = item.title,
                meta = item.place,
                critical = item.status != "restored",
                tone = Down,
                watched = true,
                onClick = { viewModel.openComms(item.id) },
            )
        }
        items(shownCivil, key = { "wv-${it.id}" }) { report ->
            ReportRow(
                kicker = civilCategoryLabel(report.category),
                whenLabel = report.created_at,
                title = report.county_name,
                meta = report.note ?: "",
                critical = false,
                tone = Accent,
                watched = true,
                onClick = { viewModel.openCivil(report.id) },
            )
        }
        item { FooterNote("Watched reports stay in this app only.") }
    }
}

@Composable
private fun SettingsPane(state: MeridianUiState, viewModel: MeridianViewModel) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Settings", color = Fg, fontFamily = Newsreader, fontSize = 28.sp)
        Text(
            "The native briefing talks to the same desk as the live site. Change the base URL only if you are pointing at another Meridian deployment.",
            color = Muted,
            fontFamily = Outfit,
            fontSize = 14.sp,
        )
        OutlinedTextField(
            value = state.baseUrlDraft,
            onValueChange = viewModel::setBaseUrlDraft,
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Base URL") },
            singleLine = true,
            colors = fieldColors(),
        )
        Button(
            onClick = viewModel::saveBaseUrl,
            colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = AccentFg),
        ) { Text("Save and refresh") }
        Text("Default: https://dailybriefing-fa.grok.me", color = Muted, fontFamily = Outfit, fontSize = 12.sp)
        Spacer(Modifier.height(8.dp))
        Text("Sync URL", color = Fg, fontFamily = Newsreader, fontSize = 20.sp)
        Text(
            "Outbox flushes go here. Leave it matching the base URL unless you run a separate Vercel or PGLite backend.",
            color = Muted,
            fontFamily = Outfit,
            fontSize = 14.sp,
        )
        OutlinedTextField(
            value = state.syncUrlDraft,
            onValueChange = viewModel::setSyncUrlDraft,
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Sync URL") },
            singleLine = true,
            colors = fieldColors(),
        )
        Button(
            onClick = viewModel::saveSyncUrl,
            colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = AccentFg),
        ) { Text("Save sync URL") }
        Spacer(Modifier.height(8.dp))
        Text("Outbox", color = Fg, fontFamily = Newsreader, fontSize = 20.sp)
        Text(
            "${state.pendingSyncCount} waiting to sync · ${state.quarantinedItems.size} quarantined",
            color = Muted,
            fontFamily = Outfit,
            fontSize = 14.sp,
        )
        Button(
            onClick = viewModel::syncOutboxNow,
            colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = AccentFg),
        ) { Text("Sync Now") }
        state.outboxMessage?.let {
            Text(it, color = Muted, fontFamily = Outfit, fontSize = 13.sp)
        }
        state.quarantinedItems.forEach { item ->
            QuarantineRow(
                item = item,
                onRetry = { viewModel.retryQuarantined(item.clientEventId) },
                onDelete = { viewModel.deleteOutboxItem(item.clientEventId) },
            )
        }
        Spacer(Modifier.height(8.dp))
        Text("App version", color = Fg, fontFamily = Newsreader, fontSize = 20.sp)
        Text(state.versionLabel, color = Fg, fontFamily = Outfit, fontSize = 16.sp)
        Button(
            onClick = { viewModel.checkForUpdates(silent = false) },
            enabled = !state.updateBusy,
            colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = AccentFg),
        ) { Text(if (state.updateBusy) "Checking…" else "Check for Updates") }
        state.updateMessage?.let {
            Text(it, color = Muted, fontFamily = Outfit, fontSize = 13.sp)
        }
        Spacer(Modifier.height(8.dp))
        Text("On this device", color = Fg, fontFamily = Newsreader, fontSize = 20.sp)
        Text("${state.watched.size} watched reports", color = Muted, fontFamily = Outfit, fontSize = 14.sp)
        state.snapshot?.let {
            Text("Last cache: ${it.briefing.fetchedAt.ifBlank { "unknown" }}", color = Muted, fontFamily = Outfit, fontSize = 14.sp)
            Text("Held file: ${it.briefing.anchor}", color = Muted, fontFamily = Outfit, fontSize = 14.sp)
        }
        Text(
            "Watched reports and the last briefing stay on this phone. The Desk tab loads the live map plate in a WebView.",
            color = Muted,
            fontFamily = Outfit,
            fontSize = 13.sp,
        )
    }
}

@Composable
private fun QuarantineRow(
    item: OutboxItem,
    onRetry: () -> Unit,
    onDelete: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .border(1.dp, Line)
            .background(Surface)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(item.kind.label(), color = Fg, fontFamily = Outfit, fontSize = 14.sp)
        Text(item.lastError ?: "Quarantined", color = Muted, fontFamily = Outfit, fontSize = 12.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = onRetry) { Text("Retry", color = Accent) }
            TextButton(onClick = onDelete) { Text("Delete", color = Muted) }
        }
    }
}

private fun OutboxKind.label(): String = when (this) {
    OutboxKind.CIVIL_REPORT -> "Civil report"
    OutboxKind.CIVIL_DISPUTE -> "Civil dispute"
    OutboxKind.MR1_PASS -> "MR1 radio pass"
    OutboxKind.MESH_POSITION -> "Mesh position"
}

@Composable
private fun UpdateBanner(
    manifest: me.grok.meridian.data.AndroidVersionManifest,
    busy: Boolean,
    message: String?,
    onUpdate: () -> Unit,
    onDismiss: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(Paper)
            .border(1.dp, Accent)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("Update available", color = PaperInk, fontFamily = Newsreader, fontSize = 22.sp)
        Text(
            "v${manifest.versionName} (${manifest.versionCode})",
            color = Accent,
            fontFamily = Outfit,
            fontSize = 14.sp,
        )
        if (manifest.notes.isNotBlank()) {
            Text(manifest.notes, color = PaperInk, fontFamily = Outfit, fontSize = 14.sp)
        }
        message?.let { Text(it, color = InkSoft, fontFamily = Outfit, fontSize = 13.sp) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onUpdate,
                enabled = !busy,
                colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = AccentFg),
            ) { Text(if (busy) "Downloading…" else "Update Now") }
            TextButton(onClick = onDismiss) { Text("Later", color = PaperInk) }
        }
    }
}

@Composable
private fun DetailSheet(
    detail: ReportDetail,
    watching: Boolean,
    canDispute: Boolean,
    onWatch: () -> Unit,
    onDispute: () -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val tone = when (detail.tone) {
        "cyber" -> Cyber
        "down" -> Down
        else -> Accent
    }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(20.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(detail.kicker.uppercase(), color = tone, fontFamily = Outfit, fontSize = 12.sp, letterSpacing = 1.2.sp)
        Text(detail.whenLabel, color = InkSoft, fontFamily = Outfit, fontSize = 12.sp)
        Text(detail.title, color = PaperInk, fontFamily = Newsreader, fontSize = 24.sp)
        Text(detail.meta, color = InkSoft, fontFamily = Outfit, fontSize = 14.sp)
        Text(detail.summary, color = PaperInk, fontFamily = Outfit, fontSize = 14.sp)
        if (detail.noted.isNotBlank()) {
            Text("${detail.notedLabel}. ${detail.noted}", color = InkSoft, fontFamily = Outfit, fontSize = 14.sp)
        }
        if (detail.source.isNotBlank()) {
            Text("Source. ${detail.source}", color = InkSoft, fontFamily = Outfit, fontSize = 14.sp)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            detail.url?.let { url ->
                TextButton(onClick = {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                }) { Text("Read the report", color = tone) }
            }
            TextButton(onClick = onWatch) {
                Icon(
                    if (watching) Icons.Outlined.Bookmark else Icons.Outlined.BookmarkBorder,
                    contentDescription = null,
                    tint = PaperInk,
                )
                Spacer(Modifier.width(6.dp))
                Text(if (watching) "Watching on this device" else "Watch this report", color = PaperInk)
            }
        }
        if (canDispute) {
            TextButton(onClick = onDispute) { Text("Dispute this pin", color = Accent) }
        }
        TextButton(onClick = onClose) { Text("Close", color = InkSoft) }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun ActionLine(action: MilitaryAction, theaters: List<Theater>, state: MeridianUiState, viewModel: MeridianViewModel) {
    val theater = theaters.firstOrNull { it.id == action.theaterId }
    ReportRow(
        kicker = "${kindLabel(action.kind)} · ${levelLabel(action.level)}",
        whenLabel = BriefingFilters.formatDate(action.date, action.precision),
        title = action.title,
        meta = listOfNotNull(action.place, theater?.name).joinToString(" · "),
        critical = action.level == "critical",
        tone = Accent,
        watched = action.id in state.watched,
        onClick = { viewModel.openAction(action.id) },
    )
}

@Composable
private fun CyberLine(item: CyberIncident, state: MeridianUiState, viewModel: MeridianViewModel) {
    ReportRow(
        kicker = "${item.kind.replaceFirstChar { it.uppercase() }} · ${item.sector}",
        whenLabel = BriefingFilters.formatDate(item.date, item.precision),
        title = item.title,
        meta = item.place,
        critical = item.level == "critical",
        tone = Cyber,
        watched = item.id in state.watched,
        onClick = { viewModel.openCyber(item.id) },
    )
}

@Composable
private fun ReportRow(
    kicker: String,
    whenLabel: String,
    title: String,
    meta: String,
    critical: Boolean,
    tone: Color,
    watched: Boolean,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 0.dp),
    ) {
        Box(
            Modifier
                .width(3.dp)
                .height(92.dp)
                .background(if (critical) tone else Color.Transparent),
        )
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp).weight(1f)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(kicker.uppercase(), color = if (tone == Accent) Muted else tone, fontFamily = Outfit, fontSize = 11.sp, letterSpacing = 0.8.sp)
                Text(whenLabel, color = Muted, fontFamily = Outfit, fontSize = 11.sp)
            }
            Text(title, color = Fg, fontFamily = Newsreader, fontSize = 18.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(meta, color = Muted, fontFamily = Outfit, fontSize = 13.sp, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (watched) Icon(Icons.Outlined.Bookmark, contentDescription = "Watched", tint = Accent, modifier = Modifier.size(16.dp))
            }
        }
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(Line))
}

@Composable
private fun StatsRow(items: List<Pair<String, String>>, tone: Color = Fg) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items.forEach { (value, label) ->
            Column(
                Modifier
                    .weight(1f)
                    .border(1.dp, Line)
                    .background(Surface)
                    .padding(8.dp),
            ) {
                Text(value, color = tone, fontFamily = Newsreader, fontSize = 22.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(label, color = Muted, fontFamily = Outfit, fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun SearchField(value: String, placeholder: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        placeholder = { Text(placeholder, color = Muted) },
        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, tint = Muted) },
        singleLine = true,
        colors = fieldColors(),
    )
}

@Composable
private fun CompactField(value: String, placeholder: String, modifier: Modifier, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        modifier = modifier,
        placeholder = { Text(placeholder, color = Muted) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = if (placeholder.contains("itude")) KeyboardType.Decimal else KeyboardType.Text),
        colors = fieldColors(),
    )
}

@Composable
private fun ChipRow(padded: Boolean = true, content: @Composable () -> Unit) {
    HorizontalScrollRail(
        modifier = if (padded) Modifier else Modifier.padding(horizontal = 0.dp),
    ) { content() }
}

@Composable
private fun FilterChip(label: String, active: Boolean, tone: Color = Accent, onClick: () -> Unit) {
    val bg = if (active) tone else Color.Transparent
    val fg = if (active) {
        if (tone == Accent) AccentFg else Color(0xFF04101C)
    } else Fg
    Box(
        modifier = Modifier
            .height(40.dp)
            .border(1.dp, if (active) tone else Line)
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = fg, fontFamily = Outfit, fontSize = 13.sp)
    }
}

@Composable
private fun FooterNote(text: String) {
    Text(text, color = Muted, fontFamily = Outfit, fontSize = 12.sp, modifier = Modifier.padding(16.dp))
}

@Composable
private fun EmptyNote(text: String) {
    Text(text, color = Muted, fontFamily = Outfit, fontSize = 14.sp, modifier = Modifier.padding(20.dp))
}

@Composable
private fun LoadingState() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = Accent)
    }
}

@Composable
private fun ErrorState(message: String, onRetry: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("The desk is quiet.", color = Fg, fontFamily = Newsreader, fontSize = 24.sp)
        Spacer(Modifier.height(8.dp))
        Text(message, color = Muted, fontFamily = Outfit, fontSize = 14.sp)
        Spacer(Modifier.height(16.dp))
        Button(onClick = onRetry, colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = AccentFg)) {
            Text("Try again")
        }
    }
}

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = Accent,
    unfocusedBorderColor = Line,
    focusedTextColor = Fg,
    unfocusedTextColor = Fg,
    cursorColor = Accent,
    focusedContainerColor = Surface,
    unfocusedContainerColor = Surface,
    focusedLabelColor = Muted,
    unfocusedLabelColor = Muted,
)
