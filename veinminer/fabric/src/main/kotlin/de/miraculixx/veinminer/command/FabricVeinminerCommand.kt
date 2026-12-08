package de.miraculixx.veinminer.command

import de.miraculixx.veinminer.ActiveConfig
import de.miraculixx.veinminer.config.ConfigManager
import de.miraculixx.veinminer.utils.mcServer
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback
import net.fabricmc.fabric.api.permission.v1.PermissionContext
import net.fabricmc.fabric.api.permission.v1.PermissionContextOwner
import net.fabricmc.fabric.api.permission.v1.PermissionPredicates
import net.minecraft.resources.Identifier
import net.minecraft.server.permissions.PermissionLevel

object FabricVeinminerCommand {
    fun register() {
        ActiveConfig.bridge = ConfigManager
        Permissions.install { src, node ->
            val owner = src as? PermissionContextOwner ?: return@install false
            owner.permissionContext.isSingleplayerOwner() || owner.checkPermission(node.toPermissionId(), PermissionLevel.GAMEMASTERS)
        }
        Permissions.installRequirement { node, extra ->
            PermissionPredicates.custom<PermissionContextOwner>({ ctx -> extra() && Permissions.check(ctx, node) }, false)
        }
        CommandRegistrationCallback.EVENT.register { dispatcher, _, _ ->
            dispatcher.register(VeinminerCommand.build())
        }
    }

    fun String.toPermissionId(): Identifier = Identifier.fromNamespaceAndPath("veinminer", removePrefix("veinminer."))

    private fun PermissionContext.isSingleplayerOwner(): Boolean {
        if (type() != PermissionContext.Type.PLAYER) return false
        val server = get(PermissionContext.SERVER) ?: mcServer ?: return false
        return !server.isDedicatedServer && server.singleplayerProfile?.id() == uuid()
    }
}
