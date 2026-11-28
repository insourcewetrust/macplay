package app.declic.data

import android.content.Context
import app.declic.model.AppState
import app.declic.model.Today
import app.declic.model.WebCategory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Source de vérité unique de l'app : un état immuable, observé par l'UI,
 * le service d'accessibilité et le filtre DNS (tous dans le même process),
 * et sauvegardé en JSON dans le stockage privé de l'app.
 */
object Store {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val _state = MutableStateFlow(AppState())
    val state: StateFlow<AppState> get() = _state
    val value: AppState get() = _state.value

    private var file: File? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var saveJob: Job? = null
    private val lock = Any()

    @Synchronized
    fun init(ctx: Context) {
        if (file != null) return
        val f = File(ctx.applicationContext.filesDir, "declic_state.json")
        file = f
        if (f.exists()) {
            runCatching { json.decodeFromString(AppState.serializer(), f.readText()) }
                .onSuccess { _state.value = it }
        }
    }

    fun update(fn: (AppState) -> AppState) {
        _state.update { rollToday(fn(rollToday(it))) }
        scheduleSave()
    }

    private fun rollToday(s: AppState): AppState {
        val d = Day.today()
        return if (s.today.epochDay == d) s else s.copy(today = Today(epochDay = d))
    }

    private fun scheduleSave() {
        synchronized(lock) {
            saveJob?.cancel()
            saveJob = scope.launch {
                delay(400)
                saveNow()
            }
        }
    }

    fun saveNow() {
        val f = file ?: return
        synchronized(lock) {
            val tmp = File(f.parentFile, f.name + ".tmp")
            tmp.writeText(json.encodeToString(AppState.serializer(), _state.value))
            if (!tmp.renameTo(f)) {
                f.writeText(tmp.readText())
                tmp.delete()
            }
        }
    }

    // ---- Raccourcis pour les compteurs du jour ----

    fun opensToday(pkg: String): Int {
        val s = value
        return if (s.today.epochDay == Day.today()) s.today.opens[pkg] ?: 0 else 0
    }

    fun addOpen(pkg: String, delta: Int) = update { s ->
        val n = ((s.today.opens[pkg] ?: 0) + delta).coerceAtLeast(0)
        s.copy(today = s.today.copy(opens = s.today.opens + (pkg to n)))
    }

    fun addWeb(cat: WebCategory?, host: String?, ms: Long) {
        if (ms <= 0) return
        update { s ->
            var t = s.today
            if (cat != null) {
                t = t.copy(webMs = t.webMs + (cat.name to (t.webMs[cat.name] ?: 0L) + ms))
            }
            if (host != null) {
                var hosts = t.hostsMs + (host to (t.hostsMs[host] ?: 0L) + ms)
                if (hosts.size > 40) {
                    hosts = hosts.entries.sortedByDescending { it.value }.take(30).associate { it.key to it.value }
                }
                t = t.copy(hostsMs = hosts)
            }
            s.copy(today = t)
        }
    }

    fun webMsToday(cat: WebCategory): Long {
        val s = value
        return if (s.today.epochDay == Day.today()) s.today.webMs[cat.name] ?: 0L else 0L
    }

    fun countBlock() = update { s ->
        s.copy(today = s.today.copy(blocks = s.today.blocks + 1), totalBlocks = s.totalBlocks + 1)
    }

    fun countRenounce(pkg: String) = update { s ->
        val t = s.today
        s.copy(
            today = t.copy(renounced = t.renounced + 1, renouncedBy = t.renouncedBy + (pkg to (t.renouncedBy[pkg] ?: 0) + 1)),
            totalRenounced = s.totalRenounced + 1
        )
    }

    fun countPause(pkg: String) = update { s ->
        val t = s.today
        s.copy(today = t.copy(pausesBy = t.pausesBy + (pkg to (t.pausesBy[pkg] ?: 0) + 1)), totalPauses = s.totalPauses + 1)
    }
}
