package me.grok.meridian.data

import android.content.Context
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("meridian.settings", Context.MODE_PRIVATE)

    fun baseUrl(): String = BriefingFilters.normalizeBaseUrl(
        prefs.getString(KEY_BASE, DEFAULT_BASE_URL) ?: DEFAULT_BASE_URL,
    )

    fun setBaseUrl(url: String) {
        prefs.edit().putString(KEY_BASE, BriefingFilters.normalizeBaseUrl(url)).apply()
    }

    fun civilToken(): String? = prefs.getString(KEY_CIVIL_TOKEN, null)

    fun setCivilToken(token: String) {
        prefs.edit().putString(KEY_CIVIL_TOKEN, token).apply()
    }

    companion object {
        private const val KEY_BASE = "baseUrl"
        private const val KEY_CIVIL_TOKEN = "civilToken"
    }
}

class WatchStore(context: Context) {
    private val prefs = context.getSharedPreferences("meridian.watch", Context.MODE_PRIVATE)

    fun ids(): Set<String> = prefs.getStringSet(KEY, emptySet())?.toSet() ?: emptySet()

    fun toggle(id: String): Set<String> {
        val next = ids().toMutableSet()
        if (!next.add(id)) next.remove(id)
        prefs.edit().putStringSet(KEY, next).apply()
        return next
    }

    fun has(id: String): Boolean = id in ids()

    companion object {
        private const val KEY = "ids"
    }
}

class CacheStore(context: Context) {
    private val file = File(context.filesDir, "briefing-cache.json")
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun save(snapshot: DeskSnapshot) {
        file.writeText(json.encodeToString(snapshot.copy(fromCache = false, staleNetwork = false)))
    }

    fun load(): DeskSnapshot? {
        if (!file.exists()) return null
        return runCatching { json.decodeFromString<DeskSnapshot>(file.readText()) }.getOrNull()
    }
}
