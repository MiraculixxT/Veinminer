package de.miraculixx.veinminerClient.mining

import de.miraculixx.veinminer.data.BlockPosition
import de.miraculixx.veinminer.data.FixedBlockGroup
import de.miraculixx.veinminer.data.VeinminerSettingsOverride
import de.miraculixx.veinminer.pattern.BlockAwareness
import de.miraculixx.veinminer.pattern.BlockFilter
import de.miraculixx.veinminer.pattern.PatternConfig
import de.miraculixx.veinminer.pattern.Surface
import de.miraculixx.veinminer.pattern.VeinmineAction
import de.miraculixx.veinminer.pattern.Veinmining
import de.miraculixx.veinminer.pattern.isMatureAgeTarget
import de.miraculixx.veinminerClient.network.NetworkManager
import net.minecraft.client.player.LocalPlayer
import net.minecraft.core.BlockPos
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.resources.ResourceLocation
import net.minecraft.tags.BlockTags
import net.minecraft.world.item.ItemStack
import net.minecraft.world.level.GameType
import net.minecraft.world.level.Level
import net.minecraft.world.level.block.state.BlockState

/**
 * Client copy of veinmine check.
 * If server & client desync, server takes authority and client just see ghost highlights
 */
object ClientVeinSelector {

    data class Result(val positions: List<BlockPosition>, val toolIcon: String)

    private var filterKey: Triple<List<String>, Boolean, Level>? = null
    private var filter: BlockFilter.ClientFilter? = null

    // Future me, don't try to unify with server check. Not worth it
    fun resolve(
        level: Level,
        player: LocalPlayer,
        origin: BlockPos,
        face: Surface,
        pattern: PatternConfig,
        maxDepth: Int,
    ): Result? {
        if (!NetworkManager.isVeinminerActive) return null
        if (!NetworkManager.hostActive) return null
        if (player.isCreative) return null

        val state = level.getBlockState(origin)
        val material = state.key().takeIf { !state.isAir } ?: return null
        if (!state.isMatureAgeTarget()) return null

        val blockGroup = groupedBlocks(material)
        val isGroupBlock = blockGroup.blocks.isNotEmpty()
        val settings = NetworkManager.settings.applyOverrides(isClient = true, g = blockGroup.override)

        if (settings.permissionRestricted && !NetworkManager.hasUsePermission) return null
        val hasClientBypass = settings.client.allBlocks
        val isWhitelisted = isGroupBlock || NetworkManager.veinBlocks.contains(material)
        if (!isWhitelisted && !hasClientBypass) return null
        if (!settings.mustSneak.allows(player.isCrouching)) return null

        val mainHandItem = player.mainHandItem
        if (settings.needCorrectTool && state.requiresCorrectToolForDrops() && !mainHandItem.isCorrectToolForDrops(state)) return null
        if (!hasClientBypass && isGroupBlock && blockGroup.tools.isNotEmpty() && !blockGroup.tools.contains(mainHandItem.key())) return null
        if (settings.decreaseDurability && mainHandItem.remainingDurability() <= 1) return null

        val enchantKey = NetworkManager.enchantmentKey
        if (NetworkManager.enchantmentActive && enchantKey != null && settings.minEnchantLevel > 0) {
            val level = mainHandItem.enchantments.entrySet().firstOrNull { it.key.`is`(enchantKey) }?.intValue ?: 0
            if (level < settings.minEnchantLevel) return null
        }

        val serverTargets = if (isGroupBlock && !settings.separateGroupMining) blockGroup.blocks else setOf(material)
        val targets = BlockFilter.apply(resolveFilter(pattern, level), material, serverTargets, settings.client.allowClientGroups) {
            canCombine(it, hasClientBypass, mainHandItem, settings.needCorrectTool)
        } ?: return null
        val originPos = BlockPosition(origin.x, origin.y, origin.z)
        val blockAwareness = object : BlockAwareness {
            override fun getBlockType(pos: BlockPosition): ResourceLocation {
                return level.getBlockState(BlockPos(pos.x, pos.y, pos.z)).key()
            }

            override fun isActionTarget(pos: BlockPosition): Boolean {
                return level.getBlockState(BlockPos(pos.x, pos.y, pos.z)).isMatureAgeTarget()
            }

            override fun breakBlock(pos: BlockPosition, ticks: Int): Boolean {
                return false
            }
        }

        val action = VeinmineAction(
            currentBlock = originPos,
            targetTypes = targets,
            tool = mainHandItem,
            player = player,
            sourceLocation = originPos,
            settings = settings,
            face = face
        )
        val hits = Veinmining.veinmine(action, blockAwareness, pattern.strategy(), maxDepth, false)
        return Result(hits.map { it.pos }, preferredToolIcon(state))
    }

    private fun resolveFilter(pattern: PatternConfig, level: Level): BlockFilter.ClientFilter? {
        if (pattern.whitelist.isEmpty()) return null
        val key = Triple(pattern.whitelist.toList(), pattern.combine, level)
        if (key != filterKey) {
            filterKey = key
            filter = BlockFilter.ClientFilter(BlockFilter.resolve(key.first), pattern.combine)
        }
        return filter
    }

    private fun canCombine(id: ResourceLocation, hasClientBypass: Boolean, tool: ItemStack, needCorrectTool: Boolean): Boolean {
        val group = groupedBlocks(id)
        if (!hasClientBypass && id !in NetworkManager.allowedBlocks) return false
        if (!hasClientBypass && group.tools.isNotEmpty() && !group.tools.contains(tool.key())) return false
        val state = BuiltInRegistries.BLOCK.get(id).defaultBlockState()
        return !needCorrectTool || !state.requiresCorrectToolForDrops() || tool.isCorrectToolForDrops(state)
    }

    private fun groupedBlocks(material: ResourceLocation): FixedBlockGroup<ResourceLocation> {
        val blocks = mutableSetOf<ResourceLocation>()
        val tools = mutableSetOf<ResourceLocation>()
        var override: VeinminerSettingsOverride? = null
        NetworkManager.groups.forEach { g ->
            if (g.blocks.contains(material)) {
                if (override == null) override = g.override
                blocks.addAll(g.blocks)
                tools.addAll(g.tools)
            }
        }
        return FixedBlockGroup(blocks.toSet(), tools.toSet(), override)
    }

    private fun preferredToolIcon(state: BlockState): String = when {
        state.`is`(BlockTags.MINEABLE_WITH_AXE) -> "axe"
        state.`is`(BlockTags.MINEABLE_WITH_SHOVEL) -> "shovel"
        state.`is`(BlockTags.MINEABLE_WITH_HOE) -> "hoe"
        else -> "pickaxe"
    }

    private fun BlockState.key(): ResourceLocation = BuiltInRegistries.BLOCK.getKey(block)
    private fun ItemStack.key(): ResourceLocation = BuiltInRegistries.ITEM.getKey(item)
    private fun ItemStack.remainingDurability(): Int {
        if (isEmpty) return Int.MAX_VALUE
        if (maxDamage <= 0) return Int.MAX_VALUE
        return maxDamage - damageValue
    }
}
