package com.agorevski.haymaker.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import java.io.File
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

@Serializable
data class ProfileMeta(
    val id: String,
    val name: String,
    val createdAtMs: Long,
    val updatedAtMs: Long,
    /** Selected archetype id from Game.archetypes (null until chosen). */
    val archetypeId: String? = null,
)

@Serializable
data class ProfileIndex(
    val version: Int = 1,
    val profiles: List<ProfileMeta> = emptyList(),
    val activeId: String? = null,
)

/**
 * Local multi-profile storage. Pure JVM (java.io.File + kotlinx.serialization) so it is unit-testable.
 *
 * Layout under [rootDir]:
 *  - `index.json`             — [ProfileIndex] (profile list + active id)
 *  - `profile_<id>.json`      — the profile document: a JSON object of named *sections*.
 *
 * Sections are opaque to this class. Known keys: [SECTION_CALIBRATION], [SECTION_SETTINGS], and
 * [SECTION_GAME] (reserved for :game's SaveCodec payload — use [writeSectionRaw]/[readSectionRaw]).
 * All writes are atomic (see [AtomicFileStore]). Thread-safe.
 */
class ProfileRepository(
    private val rootDir: File,
    private val clock: () -> Long = System::currentTimeMillis,
    private val autosaveDelayMs: Long = 750,
) {
    companion object {
        const val SECTION_CALIBRATION = "calibration"
        const val SECTION_SETTINGS = "settings"
        const val SECTION_GAME = "game"
        const val MAX_NAME_LENGTH = 16
        private const val INDEX_FILE = "index.json"
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; prettyPrint = false }
    }

    private val lock = Any()
    private val _index = MutableStateFlow(loadIndex())
    val index: StateFlow<ProfileIndex> = _index.asStateFlow()

    private val autosaveExecutor = Executors.newSingleThreadScheduledExecutor { r ->
        Thread(r, "haymaker-autosave").apply { isDaemon = true }
    }
    private val pending = LinkedHashMap<Pair<String, String>, JsonElement>()
    private var pendingFuture: ScheduledFuture<*>? = null

    // ---------------------------------------------------------------- profiles

    fun profiles(): List<ProfileMeta> = _index.value.profiles

    fun activeProfile(): ProfileMeta? = _index.value.let { idx -> idx.profiles.firstOrNull { it.id == idx.activeId } }

    fun create(name: String, archetypeId: String? = null, makeActive: Boolean = true): ProfileMeta = synchronized(lock) {
        val clean = sanitizeName(name)
        val now = clock()
        val meta = ProfileMeta(UUID.randomUUID().toString().take(12), clean, now, now, archetypeId)
        writeDocument(meta.id, JsonObject(emptyMap()))
        val idx = _index.value
        commitIndex(idx.copy(profiles = idx.profiles + meta, activeId = if (makeActive || idx.activeId == null) meta.id else idx.activeId))
        meta
    }

    fun rename(id: String, name: String) = updateMeta(id) { it.copy(name = sanitizeName(name)) }

    fun setArchetype(id: String, archetypeId: String?) = updateMeta(id) { it.copy(archetypeId = archetypeId) }

    fun setActive(id: String?) = synchronized(lock) {
        val idx = _index.value
        require(id == null || idx.profiles.any { it.id == id }) { "unknown profile $id" }
        if (idx.activeId != id) commitIndex(idx.copy(activeId = id))
    }

    fun delete(id: String) = synchronized(lock) {
        val idx = _index.value
        if (idx.profiles.none { it.id == id }) return@synchronized
        pending.keys.removeAll { it.first == id }
        val remaining = idx.profiles.filterNot { it.id == id }
        commitIndex(idx.copy(profiles = remaining, activeId = if (idx.activeId == id) remaining.firstOrNull()?.id else idx.activeId))
        AtomicFileStore.delete(profileFile(id))
    }

    // ---------------------------------------------------------------- documents/sections

    /** Whole profile document as JSON text (object of sections). */
    fun readPayload(id: String): String? = synchronized(lock) { readDocument(id)?.toString() }

    /** Replace the whole profile document. [payload] must be a JSON object. */
    fun writePayload(id: String, payload: String) = synchronized(lock) {
        val obj = json.parseToJsonElement(payload).jsonObject
        writeDocument(id, obj)
        touch(id)
    }

    fun readSection(id: String, key: String): JsonElement? = synchronized(lock) {
        pending[id to key] ?: readDocument(id)?.get(key)
    }

    fun writeSection(id: String, key: String, value: JsonElement) = synchronized(lock) {
        pending.remove(id to key)
        val doc = readDocument(id) ?: JsonObject(emptyMap())
        writeDocument(id, JsonObject(doc + (key to value)))
        touch(id)
    }

    /**
     * Raw string payload (e.g. :game SaveCodec output). Valid JSON is stored structurally, anything
     * else as a JSON string; [readSectionRaw] returns the same text either way.
     */
    fun writeSectionRaw(id: String, key: String, raw: String) = writeSection(id, key, rawToElement(raw))

    fun readSectionRaw(id: String, key: String): String? = readSection(id, key)?.let(::elementToRaw)

    inline fun <reified T> readTyped(id: String, key: String): T? =
        readSection(id, key)?.let { runCatching { json.decodeFromJsonElement<T>(it) }.getOrNull() }

    inline fun <reified T> writeTyped(id: String, key: String, value: T) =
        writeSection(id, key, json.encodeToJsonElement(value))

    /** Debounced write: coalesces rapid updates; call [flush] on pause/exit. */
    fun autosave(id: String, key: String, value: JsonElement) = synchronized(lock) {
        pending[id to key] = value
        if (pendingFuture == null) {
            pendingFuture = autosaveExecutor.schedule({ flush() }, autosaveDelayMs, TimeUnit.MILLISECONDS)
        }
    }

    fun autosaveRaw(id: String, key: String, raw: String) = autosave(id, key, rawToElement(raw))

    /** Synchronously persist all pending autosaves. */
    fun flush() = synchronized(lock) {
        pendingFuture?.cancel(false)
        pendingFuture = null
        if (pending.isEmpty()) return@synchronized
        val byProfile = pending.entries.groupBy({ it.key.first }, { it.key.second to it.value })
        pending.clear()
        for ((id, entries) in byProfile) {
            if (_index.value.profiles.none { it.id == id }) continue
            val doc = readDocument(id) ?: JsonObject(emptyMap())
            writeDocument(id, JsonObject(doc + entries))
            touch(id)
        }
    }

    fun close() {
        flush()
        autosaveExecutor.shutdown()
    }

    // ---------------------------------------------------------------- internals

    private fun sanitizeName(name: String): String =
        name.trim().filter { !it.isISOControl() }.take(MAX_NAME_LENGTH).ifEmpty { "PLAYER" }

    private fun updateMeta(id: String, f: (ProfileMeta) -> ProfileMeta) = synchronized(lock) {
        val idx = _index.value
        commitIndex(idx.copy(profiles = idx.profiles.map { if (it.id == id) f(it).copy(updatedAtMs = clock()) else it }))
    }

    private fun touch(id: String) = updateMeta(id) { it }

    private fun profileFile(id: String) = File(rootDir, "profile_${id.filter { it.isLetterOrDigit() || it == '-' }}.json")

    private fun readDocument(id: String): JsonObject? =
        AtomicFileStore.read(profileFile(id)) { runCatching { json.parseToJsonElement(it).jsonObject }.isSuccess }
            ?.let { json.parseToJsonElement(it).jsonObject }

    private fun writeDocument(id: String, doc: JsonObject) = AtomicFileStore.write(profileFile(id), doc.toString())

    private fun loadIndex(): ProfileIndex {
        val text = AtomicFileStore.read(File(rootDir, INDEX_FILE)) {
            runCatching { json.decodeFromString<ProfileIndex>(it) }.isSuccess
        } ?: return recoverIndex()
        val idx = json.decodeFromString<ProfileIndex>(text)
        val active = idx.activeId?.takeIf { a -> idx.profiles.any { it.id == a } } ?: idx.profiles.firstOrNull()?.id
        return idx.copy(activeId = active)
    }

    /**
     * Index and its backup are missing or unreadable: rebuild the profile list from surviving
     * `profile_<id>.json` documents (name/archetype from the :game section when readable) so a
     * corrupted index never orphans saves. Returns an empty index on a fresh install.
     */
    private fun recoverIndex(): ProfileIndex {
        val files = rootDir.listFiles { f -> f.name.startsWith("profile_") && (f.name.endsWith(".json") || f.name.endsWith(".json.bak")) }
            ?: return ProfileIndex()
        val ids = files.map { it.name.removePrefix("profile_").removeSuffix(".bak").removeSuffix(".json") }.distinct().sorted()
        val now = clock()
        val metas = ids.mapNotNull { id ->
            val doc = readDocument(id) ?: return@mapNotNull null
            val game = (doc[SECTION_GAME] as? JsonPrimitive)?.takeIf { it.isString }?.content
                ?.let { runCatching { json.parseToJsonElement(it).jsonObject }.getOrNull() } ?: doc[SECTION_GAME] as? JsonObject
            fun str(k: String) = (game?.get(k) as? JsonPrimitive)?.takeIf { it.isString }?.content
            ProfileMeta(id, sanitizeName(str("name") ?: "PLAYER"), now, now, str("archetypeId"))
        }
        if (metas.isEmpty()) return ProfileIndex()
        val idx = ProfileIndex(profiles = metas, activeId = metas.first().id)
        runCatching { AtomicFileStore.write(File(rootDir, INDEX_FILE), json.encodeToString(ProfileIndex.serializer(), idx)) }
        return idx
    }

    private fun commitIndex(idx: ProfileIndex) {
        AtomicFileStore.write(File(rootDir, INDEX_FILE), json.encodeToString(ProfileIndex.serializer(), idx))
        _index.value = idx
    }

    private fun rawToElement(raw: String): JsonElement =
        runCatching { json.parseToJsonElement(raw) }.getOrElse { JsonPrimitive(raw) }

    private fun elementToRaw(e: JsonElement): String =
        if (e is JsonPrimitive && e.isString) e.content else e.toString()
}
