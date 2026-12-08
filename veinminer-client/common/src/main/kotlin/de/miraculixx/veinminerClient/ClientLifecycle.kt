package de.miraculixx.veinminerClient

import com.mojang.logging.LogUtils
import de.miraculixx.veinminer.Metrics
import de.miraculixx.veinminer.UpdateManager
import de.miraculixx.veinminerClient.config.ClientPatternConfig
import de.miraculixx.veinminerClient.network.NetworkManager
import de.miraculixx.veinminerClient.render.ShapeRouletteOverlay
import java.nio.file.Path
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import net.minecraft.DetectedVersion
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.components.toasts.SystemToast
import net.minecraft.network.chat.Component
import org.slf4j.Logger

object ClientLifecycle {
    const val MOD_ID = "veinminer_client"
    val LOGGER: Logger = LogUtils.getLogger()
    var veinminerAvailable = false
    var isSinglePlayer = false

    fun initConfig(configDir: Path) {
        ClientPatternConfig.configure(configDir)
        ClientPatternConfig.load()
        val selected = ClientPatternConfig.selectedPattern()
        ShapeRouletteOverlay.syncTo(selected, ClientPatternConfig.settings.selectedDepth)
        NetworkManager.selectedPattern = selected
        NetworkManager.selectedDepth = ShapeRouletteOverlay.currentDepth
        ClientPatternConfig.setSelection(selected, NetworkManager.selectedDepth)
    }

    fun startMetrics(configDir: Path, platform: String, version: String) {
        val dir = configDir.resolve("Veinminer")
        val hint = "\"metrics\": false in ${dir.resolve("client_patterns.json")}"
        Metrics.start(
            "vm", "client", "Veinminer", "versions, pattern amounts",
            dir.resolve("metrics-client.json"), LOGGER, hint, { ClientPatternConfig.settings.metrics },
        ) { id ->
            val patterns = ClientPatternConfig.settings.patterns.toList()
            buildJsonObject {
                put("id", id)
                put("platform", platform)
                put("mcVersion", DetectedVersion.tryDetectVersion().name())
                put("version", version)
                put("patterns", patterns.size)
                put("whitelistPatterns", patterns.count { it.whitelist.isNotEmpty() })
            }
        }
    }

    fun onJoin(mc: Minecraft, version: String) {
        isSinglePlayer = mc.singleplayerServer != null
        LOGGER.info("Loading for ${if (isSinglePlayer) "singleplayer" else "multiplayer"}...")
        if (isSinglePlayer && !veinminerAvailable) {
            LOGGER.info("Veinminer not available!")
            KeyBindManager.notifiedOnce = true
            SystemToast.add(
                mc.gui.toastManager(), SystemToast.SystemToastId.PERIODIC_NOTIFICATION,
                Component.translatable("veinminer.notavailable.title"),
                Component.translatable("veinminer.notavailable.subtitle")
            )
            return
        }
        NetworkManager.sendJoin(version)
    }

    fun onDisconnect() {
        NetworkManager.onDisconnect()
        KeyBindManager.onDisconnect()
    }

    fun checkForUpdates(loader: String, mcVersion: String, modVersion: String?) {
        try {
            UpdateManager.checkForUpdates(UpdateManager.Module.VEINMINER_CLIENT, loader, mcVersion, modVersion)
        } catch (e: Exception) {
            LOGGER.warn("Error while checking for updates: ${e.message}")
        }
    }
}
