@file:Suppress("UnusedExpression")

package de.miraculixx.veinminer

import com.mojang.logging.LogUtils
import de.miraculixx.kpaper.event.listen
import de.miraculixx.kpaper.extensions.pluginManager
import de.miraculixx.kpaper.main.KPaper
import de.miraculixx.kpaper.runnables.taskRunLater
import de.miraculixx.veinminer.command.ActiveHost
import de.miraculixx.veinminer.command.PaperVeinminerCommand
import de.miraculixx.veinminer.config.PaperConfigManager
import de.miraculixx.veinminer.utils.cBase
import de.miraculixx.veinminer.utils.cGreen
import de.miraculixx.veinminer.utils.cHighlight
import de.miraculixx.veinminer.utils.cRed
import de.miraculixx.veinminer.network.NetworkRouter
import de.miraculixx.veinminer.networking.PaperPlatformNetwork
import de.miraculixx.veinminer.networking.PaperServerCallbacks
import de.miraculixx.veinminer.utils.PaperHost
import de.miraculixx.veinminer.utils.ServerMetrics
import io.papermc.paper.adventure.PaperAdventure
import net.minecraft.network.chat.ClickEvent
import net.minecraft.network.chat.Component
import org.bukkit.NamespacedKey
import org.bukkit.event.player.PlayerJoinEvent
import java.net.URI

class Veinminer : KPaper() {
    companion object {
        lateinit var INSTANCE: Veinminer
        val LOGGER = LogUtils.getLogger()
        val VEINMINE = NamespacedKey("veinminer_enchantment", "veinminer")
        var enchantmentActive = false
    }

    private var shouldDisable = false

    override fun load() {
        INSTANCE = this
        if (!VeinminerCompatibility.isCompatible()) {
            shouldDisable = true
            pluginManager.disablePlugin(this)
            return
        }

        ActiveHost.host = PaperHost
        ActiveConfig.bridge = PaperConfigManager

        PaperConfigManager
        PaperVeinminerCommand.register()
    }

    override fun startup() {
        if (shouldDisable) return // Safeguard because disabling isn't actually instantaneous
        VeinMinerEvent
        NetworkRouter.init(PaperPlatformNetwork, PaperServerCallbacks)

        val enchantmentContainer = server.pluginManager.getPlugin("veinminer_enchantment")
        enchantmentActive = enchantmentContainer != null

        listen<PlayerJoinEvent> {
            if (PaperConfigManager.firstInstall && it.player.isOp) {
                it.player.sendMessage(
                    PaperAdventure.asAdventure(
                        Component.translatable(
                            "veinminer.notify.first_install",
                            Component.translatable("veinminer.notify.first_install.here").withColor(cHighlight)
                        ).withColor(cBase).withStyle { style ->
                            style.withClickEvent(ClickEvent.OpenUrl(URI("https://modrinth.com/project/veinminer#config")))
                        }
                    )
                )
            }
        }

        UpdateManager.startUpdateChecker(
            modules = listOf(UpdateManager.Module.VEINMINER, UpdateManager.Module.VEINMINER_ENCHANTMENT),
            platform = "paper",
            serverVersion = server.minecraftVersion,
            moduleVersionLookup = { pluginManager.getPlugin(it.modID)?.pluginMeta?.version },
        ) { info ->
            listen<PlayerJoinEvent> {
                if (it.player.isOp && !PaperConfigManager.settings.hideUpdates) {
                    val download = Component.translatable("veinminer.notify.outdated.paper.download", info.module.modID)
                        .withColor(cBase)
                        .withStyle { style -> style.withClickEvent(ClickEvent.OpenUrl(URI("https://modrinth.com/project/${info.module.modID}"))) }
                    it.player.sendMessage(
                        PaperAdventure.asAdventure(
                            Component.translatable(
                                "veinminer.notify.outdated.paper",
                                download,
                                Component.literal(info.currentVersion).withColor(cRed),
                                Component.literal(info.latestVersion).withColor(cGreen)
                            ).withColor(cBase)
                        )
                    )
                }
            }
        }

        if (VeinminerCompatibility.runsAsync)
            server.globalRegionScheduler.runDelayed(this, { delayedBoot() }, 1)
        else taskRunLater(1) { delayedBoot() }
    }

    private fun delayedBoot() {
        PaperConfigManager.reload(true)
        VeinMinerEvent.enabled = true // Combat pesky plugins calling events before server boot
        LOGGER.info("All events enabled!")
        ServerMetrics.start(PaperConfigManager, VeinminerCompatibility.platform.name.lowercase(), false) {
            server.pluginManager.getPlugin("veinminer_enchantment")?.pluginMeta?.version
        }
    }

    override fun shutdown() {
        if (shouldDisable) return // Safeguard because disabling isn't actually instantaneous

        // Unregister packet channel
        server.messenger.unregisterOutgoingPluginChannel(this)
        server.messenger.unregisterIncomingPluginChannel(this)
    }

}

val INSTANCE by lazy { Veinminer.INSTANCE }
