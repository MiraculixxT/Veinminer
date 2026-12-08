package de.miraculixx.veinminer.command

import com.mojang.brigadier.CommandDispatcher
import com.mojang.serialization.MapCodec
import de.miraculixx.veinminer.ActiveConfig
import de.miraculixx.veinminer.config.ConfigManager
import de.miraculixx.veinminer.utils.mcServer
import net.minecraft.commands.CommandSourceStack
import net.minecraft.commands.Commands
import net.minecraft.resources.Identifier
import net.minecraft.server.permissions.Permission
import net.minecraft.server.permissions.PermissionCheck
import net.minecraft.server.permissions.PermissionSet
import net.minecraft.server.permissions.Permissions as VanillaPermissions

object NeoForgeVeinminerCommand {
    fun register(dispatcher: CommandDispatcher<CommandSourceStack>) {
        ActiveConfig.bridge = ConfigManager
        Permissions.install { src, node ->
            val css = src as? CommandSourceStack ?: return@install false
            VeinminerPermissionCheck(node) { true }.check(css.permissions())
        }
        Permissions.installRequirement { node, extra -> Commands.hasPermission<CommandSourceStack>(VeinminerPermissionCheck(node, extra)) }
        dispatcher.register(VeinminerCommand.build())
    }

    /**
     * 26.4 only allows [PermissionCheck]s as node requirements, which only see the [PermissionSet].
     * Passes on op level 2, the vanilla permission atom or in an unpublished singleplayer world (only the owner can be there)
     */
    private class VeinminerPermissionCheck(node: String, private val extra: () -> Boolean) : PermissionCheck {
        private val atom = Permission.Atom(Identifier.fromNamespaceAndPath("veinminer", node.removePrefix("veinminer.")))
        private val codec = MapCodec.unit(this)

        override fun check(source: PermissionSet) = extra() &&
            (isPrivateSingleplayer() || source.hasPermission(VanillaPermissions.COMMANDS_GAMEMASTER) || source.hasPermission(atom))

        override fun codec(): MapCodec<out PermissionCheck> = codec

        private fun isPrivateSingleplayer() = mcServer?.let { !it.isDedicatedServer && !it.isPublished } ?: false
    }
}
