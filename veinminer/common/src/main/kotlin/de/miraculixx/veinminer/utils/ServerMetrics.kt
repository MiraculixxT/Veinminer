package de.miraculixx.veinminer.utils

import de.miraculixx.veinminer.Metrics
import de.miraculixx.veinminer.command.ActiveHost
import de.miraculixx.veinminer.config.BaseConfigManager
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.put

object ServerMetrics {
    private val baseExclude = setOf("metrics")
    private val enchantExclude = setOf("supportedItems", "fallback")

    /** Dedicated and integrated (singleplayer) servers, the enchant addon is reported only while active */
    fun start(config: BaseConfigManager<*>, platform: String, integrated: Boolean, enchantVersion: () -> String?) {
        val host = ActiveHost.host
        val hint = "\"metrics\": false in ${config.configDir.resolve("settings.json")}"
        Metrics.start(
            "vm", "server", "Veinminer", "versions, settings, amounts",
            config.configDir.resolve("metrics-server.json"), host.logger, hint, { config.settings.metrics },
        ) { id ->
            buildJsonObject {
                put("id", id)
                put("platform", platform)
                put("integrated", integrated)
                put("mcVersion", host.versionMinecraft)
                put("version", host.versionVeinminer)
                put("settings", Metrics.flatten(json.encodeToJsonElement(config.settings), baseExclude))
                if (host.enchantmentActive) {
                    enchantVersion()?.let { put("enchantVersion", it) }
                    put("enchantSettings", Metrics.flatten(json.encodeToJsonElement(config.enchantSettings), enchantExclude))
                }
                put("groups", config.groupsRaw.size)
            }
        }
    }
}
