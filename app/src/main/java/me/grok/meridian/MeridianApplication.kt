package me.grok.meridian

import android.app.Application
import me.grok.meridian.data.AtlasShape
import me.grok.meridian.data.BriefingRepository
import me.grok.meridian.data.CacheStore
import me.grok.meridian.data.MeridianClient
import me.grok.meridian.data.NetworkMonitor
import me.grok.meridian.data.OutboxStore
import me.grok.meridian.data.SettingsStore
import me.grok.meridian.data.UsAtlas
import me.grok.meridian.data.WatchStore

class MeridianApplication : Application() {
    lateinit var settings: SettingsStore
        private set
    lateinit var watch: WatchStore
        private set
    lateinit var repository: BriefingRepository
        private set
    lateinit var atlas: UsAtlas
        private set
    lateinit var worldOutline: List<AtlasShape>
        private set
    lateinit var outbox: OutboxStore
        private set
    lateinit var networkMonitor: NetworkMonitor
        private set

    override fun onCreate() {
        super.onCreate()
        settings = SettingsStore(this)
        watch = WatchStore(this)
        val cache = CacheStore(this)
        val client = MeridianClient()
        val fallbackRaw = assets.open("fallback-theaters.json").bufferedReader().use { it.readText() }
        val loader = BriefingRepository(client, settings, cache, emptyList())
        repository = BriefingRepository(client, settings, cache, loader.loadFallbackTheaters(fallbackRaw))
        atlas = UsAtlas.parse(assets.open("us-atlas.json").bufferedReader().use { it.readText() })
        worldOutline = UsAtlas.parseWorld(assets.open("world-outline.json").bufferedReader().use { it.readText() })
        outbox = OutboxStore(this)
        networkMonitor = NetworkMonitor(this, outbox)
        networkMonitor.start()
    }
}
