package de.miraculixx.veinminer

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.slf4j.Logger
import java.net.HttpURLConnection
import java.net.URI
import java.nio.file.Path
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import kotlin.io.path.createParentDirectories
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.time.Duration.Companion.milliseconds

/**
 * Anonymous usage stats, sent once a day (also across restarts) to the Veinminer API.
 * The install id is random and not derived from anything
 */
object Metrics {
    private const val API = "https://api.miraculixx.de/metrics/"
    private const val INTERVAL = 24 * 60 * 60 * 1000L
    private const val RETRY = 60 * 60 * 1000L
    private const val START_DELAY = 30 * 1000L
    private val json = Json { ignoreUnknownKeys = true }
    private val started = ConcurrentHashMap.newKeySet<String>()

    @Serializable
    private data class State(val id: String, var lastReport: Long = 0)

    /**
     * Starts the daily report loop once per [project] + [kind] and JVM, posting to `metrics/<project>/<kind>`.
     * [enabled] is checked before every report, so opting out works without a restart.
     * [payload] receives the install id, [onSent] runs after the API accepted it (e.g. to reset usage counters).
     * [contents] lists what is sent for the startup notice, e.g. "versions, settings, amounts".
     */
    fun start(
        project: String, kind: String, name: String, contents: String, stateFile: Path, logger: Logger, optOutHint: String,
        enabled: () -> Boolean, onSent: () -> Unit = {}, payload: (String) -> JsonObject,
    ) {
        if (!started.add("$project/$kind")) return
        if (enabled()) logger.info("$name sends anonymous usage statistics once a day ($contents). Opt out with $optOutHint")
        CoroutineScope(Dispatchers.IO).launch {
            val state = loadState(stateFile)
            while (isActive) {
                delay((state.lastReport + INTERVAL - System.currentTimeMillis()).coerceAtLeast(START_DELAY).milliseconds)
                if (!enabled()) {
                    delay(RETRY.milliseconds)
                    continue
                }
                val sent = runCatching { send("$project/$kind", payload(state.id), logger) }
                    .onFailure { logger.debug("Failed to send anonymous statistics: ${it.message}") }
                    .getOrDefault(false)
                if (sent) {
                    runCatching(onSent)
                    state.lastReport = System.currentTimeMillis()
                    saveState(stateFile, state)
                } else delay(RETRY.milliseconds)
            }
        }
    }

    /** Flattens nested objects into dot notation keys with raw values, arrays and [exclude]d paths are skipped */
    fun flatten(element: JsonElement, exclude: Set<String> = emptySet()): JsonObject = buildJsonObject { flattenInto(element, "", exclude) }

    private fun JsonObjectBuilder.flattenInto(element: JsonElement, path: String, exclude: Set<String>) {
        if (path in exclude) return
        when (element) {
            is JsonObject -> element.forEach { (key, value) -> flattenInto(value, if (path.isEmpty()) key else "$path.$key", exclude) }
            is JsonNull -> put(path, JsonNull)
            is JsonPrimitive -> put(path, element.content)
            is JsonArray -> Unit
        }
    }

    private fun send(target: String, body: JsonObject, logger: Logger): Boolean {
        val bytes = body.toString().encodeToByteArray()
        val con = URI(API + target).toURL().openConnection() as HttpURLConnection
        return try {
            con.requestMethod = "POST"
            con.doOutput = true
            con.connectTimeout = 10_000
            con.readTimeout = 10_000
            con.setRequestProperty("Content-Type", "application/json")
            con.setFixedLengthStreamingMode(bytes.size)
            con.outputStream.use { it.write(bytes) }
            val code = con.responseCode
            if (code !in 200..299) logger.warn("Anonymous statistics were rejected (HTTP $code), retrying in one hour")
            code in 200..299
        } finally {
            con.disconnect()
        }
    }

    private fun loadState(file: Path): State {
        runCatching { json.decodeFromString<State>(file.readText()) }.getOrNull()?.takeIf { it.id.length == 16 }?.let { return it }
        return State("%016x".format(SecureRandom().nextLong())).also { saveState(file, it) }
    }

    private fun saveState(file: Path, state: State) {
        runCatching {
            file.createParentDirectories()
            file.writeText(json.encodeToString(state))
        }
    }
}
