@file:Suppress("UnusedExpression")

package de.miraculixx.veinminer

import com.mojang.logging.LogUtils
import de.miraculixx.veinminer.command.ActiveHost
import de.miraculixx.veinminer.command.FabricVeinminerCommand
import de.miraculixx.veinminer.command.FabricVeinminerCommand.toPermissionId
import de.miraculixx.veinminer.command.VeinminerCommand
import de.miraculixx.veinminer.config.ConfigManager
import de.miraculixx.veinminer.event.EventState
import de.miraculixx.veinminer.event.VeinMinerEvent
import de.miraculixx.veinminer.event.VeinminerBreakContext
import de.miraculixx.veinminer.event.VeinMinerEvent.removeMiningSpeedModifier
import de.miraculixx.veinminer.network.NetworkRouter
import de.miraculixx.veinminer.network.ServerCallbacksImpl
import de.miraculixx.veinminer.networking.FabricPlatformNetwork
import de.miraculixx.veinminer.utils.FabricHost
import de.miraculixx.veinminer.utils.ServerMetrics
import de.miraculixx.veinminer.utils.cGreen
import de.miraculixx.veinminer.utils.cHighlight
import de.miraculixx.veinminer.utils.cRed
import de.miraculixx.veinminer.utils.mcServer
import net.fabricmc.api.ModInitializer
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents
import net.fabricmc.fabric.api.event.player.AttackBlockCallback
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents
import net.fabricmc.loader.api.FabricLoader
import net.fabricmc.loader.api.ModContainer
import net.minecraft.network.chat.ClickEvent
import net.minecraft.network.chat.Component
import net.minecraft.world.InteractionResult
import net.minecraft.world.entity.player.Player
import org.slf4j.Logger
import java.net.URI
import kotlin.jvm.optionals.getOrNull


class Veinminer : ModInitializer {
    companion object {
        const val MOD_ID = "veinminer"
        val LOGGER: Logger = LogUtils.getLogger()
        lateinit var INSTANCE: ModContainer
        var active = true
        var updateInfo: UpdateManager.VersionInfo? = null
    }

    private lateinit var fabricLoader: FabricLoader

    @Suppress("OPT_IN_USAGE")
    override fun onInitialize() {
        // Initializing
        fabricLoader = FabricLoader.getInstance()
        INSTANCE = fabricLoader.getModContainer(MOD_ID).get()
        LOGGER.info("Veinminer Version: ${INSTANCE.metadata.version} (fabric)")
        val mcVersion = FabricLoader.getInstance().rawGameVersion

        // Check for Veinminer-Enchantment
        EventState.enchantmentActive = fabricLoader.getModContainer("veinminer_enchantment").getOrNull() != null

        // Registration
        ActiveHost.host = FabricHost
        EventState.configManager = ConfigManager
        EventState.checkPermission = { player: Player, node: String -> player.checkPermission(node.toPermissionId(), false) }
        FabricVeinminerCommand.register()

        // Block-break / attack hooks → delegate to common VeinMinerEvent
        AttackBlockCallback.EVENT.register { player, world, _, pos, _ ->
            if (!world.isClientSide) {
                val state = world.getBlockState(pos)
                VeinMinerEvent.applySpeedModifierOnAttack(world, player, pos, state)
            }
            InteractionResult.PASS
        }
        PlayerBlockBreakEvents.BEFORE.register { world, player, pos, state, _ ->
            VeinMinerEvent.onBlockBreakBefore(world, player, pos, state)
        }
        ServerEntityEvents.ENTITY_LOAD.register { entity, _ -> VeinminerBreakContext.relocateDrop(entity) }

        // Networking
        ServerLifecycleEvents.SERVER_STARTING.register { server ->
            mcServer = server
            ConfigManager.reload(true) // Load config data
        }
        ServerLifecycleEvents.SERVER_STARTED.register { server ->
            ServerMetrics.start(ConfigManager, "fabric", !server.isDedicatedServer) {
                fabricLoader.getModContainer("veinminer_enchantment").getOrNull()?.metadata?.version?.friendlyString
            }
        }
        ServerLifecycleEvents.SERVER_STOPPED.register { _ -> mcServer = null }
        NetworkRouter.init(FabricPlatformNetwork, ServerCallbacksImpl)
        ServerPlayConnectionEvents.DISCONNECT.register { handler, _ ->
            NetworkRouter.onDisconnect(handler.player.uuid)
            handler.player.removeMiningSpeedModifier()
        }

        // Update notification
        ServerPlayConnectionEvents.JOIN.register { packet, _, _ ->
            val player = packet.player
            val permission = player.server.getProfilePermissions(player.nameAndId())
            val canConfigure = permission.level().id() > 1 || !player.server.isDedicatedServer
            if (ConfigManager.firstInstall && canConfigure) {
                player.sendSystemMessage(
                    Component.literal("\nVeinminer was installed for the first time.")
                        .append("\n• By default only ores are veinmine-able")
                        .append("\n• Click ").append(Component.literal("here").withColor(cHighlight))
                        .append(" to see how to configure more")
                        .withStyle { it.withClickEvent(ClickEvent.OpenUrl(URI("https://modrinth.com/project/veinminer#config"))) }
                )
            }

            val info = updateInfo
            if (info != null && canConfigure && !ConfigManager.settings.hideUpdates) {
                player.sendSystemMessage(
                    Component.literal("${info.module.modID} is outdated! ")
                        .append(" (Current: ").append(Component.literal(info.currentVersion).withColor(cRed))
                        .append(", Latest: ").append(Component.literal(info.latestVersion).withColor(cGreen)).append(")")
                        .append("\nDownload: ").append(VeinminerCommand.link("Modrinth", "https://modrinth.com/mod/${info.module.modID}"))
                        .append(" | ").append(VeinminerCommand.link("CurseForge", "https://www.curseforge.com/minecraft/mc-mods/${info.module.cfID}"))
                )
            }
        }

        UpdateManager.startUpdateChecker(
            modules = listOf(UpdateManager.Module.VEINMINER, UpdateManager.Module.VEINMINER_CLIENT),
            platform = "fabric",
            serverVersion = mcVersion,
            moduleVersionLookup = { fabricLoader.getModContainer(it.modID).getOrNull()?.metadata?.version?.friendlyString },
        ) { info -> updateInfo = info }
    }
}
