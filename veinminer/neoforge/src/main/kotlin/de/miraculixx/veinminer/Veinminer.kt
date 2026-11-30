package de.miraculixx.veinminer

import com.mojang.logging.LogUtils
import de.miraculixx.veinminer.command.ActiveHost
import de.miraculixx.veinminer.command.NeoForgeVeinminerCommand
import de.miraculixx.veinminer.command.VeinminerCommand
import de.miraculixx.veinminer.config.ConfigManager
import de.miraculixx.veinminer.config.EnchantmentPackSource
import de.miraculixx.veinminer.event.EventState
import de.miraculixx.veinminer.event.VeinMinerEvent
import de.miraculixx.veinminer.event.VeinminerBreakContext
import de.miraculixx.veinminer.event.VeinMinerEvent.removeMiningSpeedModifier
import de.miraculixx.veinminer.network.NetworkRouter
import de.miraculixx.veinminer.network.ServerCallbacksImpl
import de.miraculixx.veinminer.networking.NeoForgePlatformNetwork
import de.miraculixx.veinminer.utils.NeoForgeHost
import de.miraculixx.veinminer.utils.ServerMetrics
import de.miraculixx.veinminer.utils.cGreen
import de.miraculixx.veinminer.utils.cHighlight
import de.miraculixx.veinminer.utils.cRed
import de.miraculixx.veinminer.utils.mcServer
import net.minecraft.DetectedVersion
import net.minecraft.network.chat.ClickEvent
import net.minecraft.network.chat.Component
import net.minecraft.server.level.ServerPlayer
import net.minecraft.server.packs.PackType
import net.neoforged.bus.api.IEventBus
import net.neoforged.fml.ModContainer
import net.neoforged.fml.ModList
import net.neoforged.fml.common.Mod
import net.neoforged.neoforge.common.NeoForge
import net.neoforged.neoforge.event.AddPackFindersEvent
import net.neoforged.neoforge.event.RegisterCommandsEvent
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent
import net.neoforged.neoforge.event.entity.player.PlayerEvent
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent
import net.neoforged.neoforge.event.level.block.BreakBlockEvent
import net.neoforged.neoforge.event.server.ServerStartedEvent
import net.neoforged.neoforge.event.server.ServerStartingEvent
import net.neoforged.neoforge.event.server.ServerStoppedEvent
import org.slf4j.Logger
import java.net.URI

@Mod(Veinminer.MOD_ID)
class Veinminer(modBus: IEventBus, container: ModContainer) {
    companion object {
        const val MOD_ID = "veinminer"
        val LOGGER: Logger = LogUtils.getLogger()
        lateinit var INSTANCE: ModContainer
        var active = true
        var updateInfo: UpdateManager.VersionInfo? = null
    }

    init {
        INSTANCE = container
        LOGGER.info("Veinminer Version: ${container.modInfo.version} (neoforge)")
        val mcVersion = DetectedVersion.tryDetectVersion().name()

        // Check for Veinminer-Enchantment
        EventState.enchantmentActive = ModList.get().isLoaded("veinminer_enchantment")

        // Registration
        ActiveHost.host = NeoForgeHost
        EventState.configManager = ConfigManager
        EventState.checkPermission = { _, _ -> true } // NeoForge has no permissions API; op-level checks live in command layer

        val gameBus = NeoForge.EVENT_BUS

        // Block-attack speed modifier
        gameBus.addListener<PlayerInteractEvent.LeftClickBlock> { event ->
            val world = event.level
            if (!world.isClientSide) {
                val pos = event.pos
                val state = world.getBlockState(pos)
                VeinMinerEvent.applySpeedModifierOnAttack(world, event.entity, pos, state)
            }
        }

        gameBus.addListener<EntityJoinLevelEvent> { event -> VeinminerBreakContext.relocateDrop(event.entity) }

        // Block break
        gameBus.addListener<BreakBlockEvent> { event ->
            val player = event.player
            val world = player.level()
            if (world.isClientSide) return@addListener
            val proceed = VeinMinerEvent.onBlockBreakBefore(world, player, event.pos, event.state)
            if (!proceed) event.setCanceled(true)
        }

        // Commands
        gameBus.addListener<RegisterCommandsEvent> { event ->
            NeoForgeVeinminerCommand.register(event.dispatcher, event.buildContext)
        }

        // Server lifecycle / network init
        gameBus.addListener<ServerStartingEvent> { event ->
            mcServer = event.server
            ConfigManager.reload(true)
        }
        gameBus.addListener<ServerStartedEvent> { event ->
            ServerMetrics.start(ConfigManager, "neoforge", !event.server.isDedicatedServer) {
                ModList.get().getModContainerById("veinminer_enchantment").orElse(null)?.modInfo?.version?.toString()
            }
        }
        gameBus.addListener<ServerStoppedEvent> { _ ->
            mcServer = null
        }

        // Network registrar (mod bus event)
        modBus.addListener(NeoForgePlatformNetwork::onRegisterPayloadHandlers)

        // Generated enchantment datapack
        modBus.addListener<AddPackFindersEvent> { event ->
            if (event.packType == PackType.SERVER_DATA) event.addRepositorySource(EnchantmentPackSource)
        }

        NetworkRouter.init(NeoForgePlatformNetwork, ServerCallbacksImpl)

        // Disconnect cleanup
        gameBus.addListener<PlayerEvent.PlayerLoggedOutEvent> { event ->
            val player = event.entity
            NetworkRouter.onDisconnect(player.uuid)
            player.removeMiningSpeedModifier()
        }

        // Update notification on join
        gameBus.addListener<PlayerEvent.PlayerLoggedInEvent> { event ->
            val player = event.entity as? ServerPlayer ?: return@addListener
            val server = player.server
            val isOp = server.playerList.isOp(player.nameAndId())
            val canConfigure = isOp || !server.isDedicatedServer
            if (ConfigManager.firstInstall && canConfigure) {
                player.sendSystemMessage(
                    Component.literal("\nVeinminer was installed for the first time.")
                        .append("\n• By default only ores are veinmine-able")
                        .append("\n• Click ").append(Component.literal("here").withColor(cHighlight))
                        .append(" to see how to configure more")
                        .withStyle { it.withClickEvent(ClickEvent.OpenUrl(URI("https://modrinth.com/project/veinminer#config"))) }
                )
            }

            val info = updateInfo ?: return@addListener
            if (canConfigure && !ConfigManager.settings.hideUpdates) {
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
            platform = "neoforge",
            serverVersion = mcVersion,
            moduleVersionLookup = { ModList.get().getModContainerById(it.modID).orElse(null)?.modInfo?.version?.toString() },
        ) { info -> updateInfo = info }
    }
}
