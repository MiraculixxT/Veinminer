@file:Suppress("unused", "UNCHECKED_CAST", "BooleanLiteralArgument")

package de.miraculixx.veinminer.command

import com.mojang.brigadier.builder.LiteralArgumentBuilder
import com.mojang.brigadier.context.CommandContext
import de.miraculixx.veinminer.ActiveConfig
import de.miraculixx.veinminer.data.BlockGroup
import de.miraculixx.veinminer.data.TriState
import de.miraculixx.veinminer.data.VeinminerSettingsOverride
import de.miraculixx.veinminer.utils.cBase
import de.miraculixx.veinminer.utils.cGreen
import de.miraculixx.veinminer.utils.cHighlight
import de.miraculixx.veinminer.utils.cRed
import de.miraculixx.veinminer.utils.cWhite
import de.miraculixx.veinminer.utils.debug
import de.miraculixx.veinminer.utils.permissionBlocks
import de.miraculixx.veinminer.utils.permissionGroups
import de.miraculixx.veinminer.utils.permissionReload
import de.miraculixx.veinminer.utils.permissionSettings
import de.miraculixx.veinminer.utils.permissionToggle
import net.minecraft.commands.CommandSourceStack
import net.minecraft.commands.arguments.BooleanArgument
import net.minecraft.commands.arguments.DoubleArgument
import net.minecraft.commands.arguments.IntegerArgument
import net.minecraft.commands.arguments.StringArgument
import net.minecraft.commands.arguments.blocks.BlockPredicateArgument
import net.minecraft.commands.arguments.item.ItemPredicateArgument
import net.minecraft.core.registries.Registries
import net.minecraft.network.chat.ClickEvent
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.HoverEvent
import net.minecraft.network.chat.MutableComponent
import net.minecraft.resources.Identifier
import net.minecraft.tags.TagKey
import java.net.URI
import kotlin.reflect.typeOf

object VeinminerCommand {

    fun build(): LiteralArgumentBuilder<CommandSourceStack> =
        veinminerCommand("veinminer") {
            executesAsync {
                val host = ActiveHost.host
                source.sendSystemMessage(
                    base(
                        "veinminer.command.info",
                        header("veinminer.command.info.header"),
                        value(host.versionVeinminer),
                        value(host.platform),
                        value(host.versionMinecraft),
                        link("veinminer.link.modrinth", "https://modrinth.com/project/veinminer"),
                        link("veinminer.link.curseforge", "https://www.curseforge.com/minecraft/mc-mods/veinminer-mod"),
                        Component.translatable("veinminer.command.info.wiki")
                            .withStyle { it.withClickEvent(ClickEvent.OpenUrl(URI("https://modrinth.com/project/veinminer#config"))) }
                    )
                )
            }

            literal("help") {
                executesAsync {
                    source.sendSystemMessage(
                        base(
                            "veinminer.command.help",
                            link("veinminer.link.see_here", "https://modrinth.com/project/veinminer#config")
                        )
                    )
                }
            }

            literal("reload") {
                requiresPermission(permissionReload)
                executesAsync {
                    ActiveConfig.bridge.reload(true)
                    source.sendSystemMessage(success("veinminer.command.reload.success"))
                }
            }

            literal("blocks") {
                requiresPermission(permissionBlocks)
                executesAsync { source.sendSystemMessage(usage("veinminer.command.usage.blocks", "/veinminer blocks <add/remove> <block>")) }

                literal("add") {
                    argument("block", BlockPredicateArgument.blockPredicate()) {
                        executesAsync {
                            val id = getRaw(3) ?: return@executesAsync source.sendSystemMessage(error("veinminer.command.blocks.null"))
                            if (ActiveConfig.bridge.veinBlocksRaw.add(id)) {
                                ActiveConfig.bridge.save()
                                source.sendSystemMessage(success("veinminer.command.blocks.added", value(id)))
                            } else {
                                source.sendSystemMessage(error("veinminer.command.blocks.already", value(id)))
                            }
                        }
                    }
                }

                literal("remove") {
                    argument("block", BlockPredicateArgument.blockPredicate()) {
                        suggestStrings { c -> c.suggestFilteredList(ActiveConfig.bridge.veinBlocksRaw) }
                        executesAsync {
                            val id = getRaw(3) ?: return@executesAsync source.sendSystemMessage(error("veinminer.command.blocks.null"))
                            if (ActiveConfig.bridge.veinBlocksRaw.remove(id)) {
                                ActiveConfig.bridge.save()
                                source.sendSystemMessage(success("veinminer.command.blocks.removed", value(id)))
                            } else {
                                source.sendSystemMessage(error("veinminer.command.blocks.not_block", value(id)))
                            }
                        }
                    }
                }
            }

            literal("toggle") {
                requiresPermission(permissionToggle)
                executesAsync {
                    if (ActiveHost.host.active) source.sendSystemMessage(error("veinminer.command.toggle.disabled"))
                    else source.sendSystemMessage(success("veinminer.command.toggle.enabled"))
                    ActiveHost.host.active = !ActiveHost.host.active
                }
            }

            literal("settings") {
                requiresPermission(permissionSettings)
                executesAsync { source.sendSystemMessage(usage("veinminer.command.usage.settings", "/veinminer settings <setting> [<new-value>]")) }

                applySetting("mustSneak", { ActiveConfig.bridge.settings.mustSneak }) { x, _ -> ActiveConfig.bridge.settings.mustSneak = x }
                applySetting("cooldown", { ActiveConfig.bridge.settings.cooldown }) { x, _ -> ActiveConfig.bridge.settings.cooldown = x }
                applySetting("delay", { ActiveConfig.bridge.settings.delay }) { x, _ -> ActiveConfig.bridge.settings.delay = x }
                applySetting("maxChain", { ActiveConfig.bridge.settings.maxChain }) { x, _ -> ActiveConfig.bridge.settings.maxChain = x }
                applySetting("needCorrectTool", { ActiveConfig.bridge.settings.needCorrectTool }) { x, _ -> ActiveConfig.bridge.settings.needCorrectTool = x }
                applySetting("searchRadius", { ActiveConfig.bridge.settings.searchRadius }) { x, _ -> ActiveConfig.bridge.settings.searchRadius = x }
                applySetting("permissionRestricted", { ActiveConfig.bridge.settings.permissionRestricted }) { x, _ -> ActiveConfig.bridge.settings.permissionRestricted = x }
                applySetting("mergeItemDrops", { ActiveConfig.bridge.settings.mergeItemDrops }) { x, _ -> ActiveConfig.bridge.settings.mergeItemDrops = x }
                applySetting("decreaseDurability", { ActiveConfig.bridge.settings.decreaseDurability }) { x, _ -> ActiveConfig.bridge.settings.decreaseDurability = x }
                applySetting("hungerPerBlock", { ActiveConfig.bridge.settings.hungerPerBlock }) { x, _ -> ActiveConfig.bridge.settings.hungerPerBlock = x }
                applySetting("miningSpeedModifier", { ActiveConfig.bridge.settings.miningSpeedModifier }) { x, _ -> ActiveConfig.bridge.settings.miningSpeedModifier = x }
                applySetting("separateGroupMining", { ActiveConfig.bridge.settings.separateGroupMining }) { x, _ -> ActiveConfig.bridge.settings.separateGroupMining = x }
                applySetting("minEnchantLevel", { ActiveConfig.bridge.settings.minEnchantLevel }) { x, _ -> ActiveConfig.bridge.settings.minEnchantLevel = x }
                applySetting("debug", { debug }) { x, _ -> ActiveConfig.bridge.settings.debug = x }
                literal("client") {
                    applySetting("allow", { ActiveConfig.bridge.settings.client.allow }) { x, _ -> ActiveConfig.bridge.settings.client.allow = x }
                    applySetting("require", { ActiveConfig.bridge.settings.client.require }) { x, _ -> ActiveConfig.bridge.settings.client.require = x }
                    applySetting("translucentBlockHighlight", { ActiveConfig.bridge.settings.client.translucentBlockHighlight }) { x, _ -> ActiveConfig.bridge.settings.client.translucentBlockHighlight = x }
                    applySetting("allowAllBlocks", { ActiveConfig.bridge.settings.client.allBlocks }) { x, _ -> ActiveConfig.bridge.settings.client.allBlocks = x }
                    applySetting("allowClientGroups", { ActiveConfig.bridge.settings.client.allowClientGroups }) { x, _ -> ActiveConfig.bridge.settings.client.allowClientGroups = x }
                    literal("override") {
                        overrides { _ -> ActiveConfig.bridge.settings.client.overrides }
                    }
                }
            }

            literal("enchant") {
                executesAsync {
                    if (!ActiveHost.host.enchantmentActive) return@executesAsync source.sendSystemMessage(
                        base(
                            "veinminer.command.enchant.not_installed",
                            header("veinminer.command.enchant.header"),
                            link("veinminer.link.modrinth", "https://modrinth.com/mod/veinminer-enchantment"),
                            link("veinminer.link.curseforge", "https://www.curseforge.com/minecraft/mc-mods/veinminer-enchant")
                        )
                    )
                    source.sendSystemMessage(
                        base(
                            "veinminer.command.enchant.info",
                            header("veinminer.command.enchant.header"),
                            command("veinminer.command.usage.enchant", "/veinminer enchant <setting> [<new-value>]"),
                            Component.translatable("veinminer.command.enchant.help")
                                .withStyle { it.withClickEvent(ClickEvent.OpenUrl(URI("https://modrinth.com/mod/veinminer-enchantment#settings"))) }
                        )
                    )
                }

                requiresAll(permissionSettings, { ActiveHost.host.enchantmentActive }) {
                    val enchant = { ActiveConfig.bridge.enchantSettings }
                    applySetting("maxLevel", { enchant().maxLevel }, restart = true) { x, _ -> enchant().maxLevel = x }
                    applySetting("weight", { enchant().weight }, restart = true) { x, _ -> enchant().weight = x }
                    applySetting("minCost", { enchant().minCost }, restart = true) { x, _ -> enchant().minCost = x }
                    applySetting("minCostPerLevel", { enchant().minCostPerLevel }, restart = true) { x, _ -> enchant().minCostPerLevel = x }
                    applySetting("maxCost", { enchant().maxCost }, restart = true) { x, _ -> enchant().maxCost = x }
                    applySetting("maxCostPerLevel", { enchant().maxCostPerLevel }, restart = true) { x, _ -> enchant().maxCostPerLevel = x }
                    applySetting("anvilCost", { enchant().anvilCost }, restart = true) { x, _ -> enchant().anvilCost = x }
                    applySetting("inEnchantingTable", { enchant().inEnchantingTable }, restart = true) { x, _ -> enchant().inEnchantingTable = x }
                    applySetting("tradeable", { enchant().tradeable }, restart = true) { x, _ -> enchant().tradeable = x }
                    applySetting("lootable", { enchant().lootable }, restart = true) { x, _ -> enchant().lootable = x }
                    applySetting("treasure", { enchant().treasure }, restart = true) { x, _ -> enchant().treasure = x }
                    applySetting("fallback", { enchant().fallback }, restart = true) { x, _ -> enchant().fallback = x }
                    literal("supportedItems") {
                        executesAsync { source.sendSystemMessage(settingCurrent("supportedItems", value(enchant().supportedItems))) }
                        argument("supportedItems-new", ItemPredicateArgument.itemPredicate()) {
                            executesAsync {
                                val raw = getRaw(3)
                                if (raw == null || !source.isValidItemTarget(raw)) return@executesAsync source.sendSystemMessage(error("veinminer.command.enchant.supported_items.invalid"))
                                enchant().supportedItems = raw
                                ActiveConfig.bridge.save()
                                source.sendSystemMessage(settingChanged("supportedItems", raw, restart = true))
                            }
                        }
                    }
                }
            }

            literal("groups") {
                requiresPermission(permissionGroups)
                fun groupExists(group: String) =
                    ActiveConfig.bridge.groupsRaw.firstOrNull { it.name.equals(group, ignoreCase = true) }

                fun CommandSourceStack.createGroup(name: String, content: MutableSet<String>) {
                    if (groupExists(name) != null) {
                        sendSystemMessage(error("veinminer.command.groups.already_exists", value(name)))
                        return
                    }
                    ActiveConfig.bridge.groupsRaw.add(BlockGroup(name, content))
                    sendSystemMessage(
                        base(
                            "veinminer.command.groups.created",
                            success("veinminer.command.groups.created_header", value(name)),
                            command(
                                "veinminer.command.usage.groups.add_block",
                                "/veinminer groups edit $name add-block <block>",
                                value(name)
                            )
                        )
                    )
                    ActiveConfig.bridge.save()
                }

                fun CommandSourceStack.editContent(groupName: String, rawKey: String?, isBlock: Boolean, isAdd: Boolean) {
                    val group = groupExists(groupName) ?: return sendSystemMessage(error("veinminer.command.groups.not_found", value(groupName)))
                    val set = if (isBlock) group.blocks else group.tools
                    if (rawKey == null) return sendSystemMessage(error("veinminer.command.groups.invalid_material"))
                    val label = Component.translatable(if (isBlock) "veinminer.command.groups.type.block" else "veinminer.command.groups.type.tool")
                    if (isAdd) {
                        if (set.add(rawKey)) sendSystemMessage(success("veinminer.command.groups.added", label, value(rawKey), value(groupName)))
                        else return sendSystemMessage(error("veinminer.command.groups.already_in", value(rawKey), value(groupName)))
                    } else {
                        if (set.remove(rawKey)) sendSystemMessage(success("veinminer.command.groups.removed", label, value(rawKey), value(groupName)))
                        else return sendSystemMessage(error("veinminer.command.groups.not_in", value(rawKey), value(groupName)))
                    }
                    ActiveConfig.bridge.save()
                }

                executesAsync {
                    source.sendSystemMessage(
                        base(
                            "veinminer.command.groups.info",
                            header("veinminer.command.groups.info.header"),
                            value("Ores"),
                            value("iron_ore"),
                            value("deepslate_iron_ore")
                        )
                    )
                }

                literal("list") {
                    fun BlockGroup<String>.print(source: CommandSourceStack) {
                        source.sendSystemMessage(
                            base(
                                "veinminer.command.groups.list",
                                header("veinminer.command.groups.list.header", value(name)),
                                list(blocks),
                                list(tools, "veinminer.command.list.all")
                            )
                        )
                    }

                    stringArg("group") {
                        suggestStrings { ActiveConfig.bridge.groupsRaw.map { it.name } }
                        executesAsync {
                            val name = StringArgument.getString(this, "group")
                            val group = groupExists(name) ?: return@executesAsync source.sendSystemMessage(error("veinminer.command.groups.not_found", value(name)))
                            group.print(source)
                        }
                    }

                    executesAsync {
                        val groups = ActiveConfig.bridge.groupsRaw
                        if (groups.isEmpty()) source.sendSystemMessage(base("veinminer.command.groups.none"))
                        else groups.forEach { group -> group.print(source) }
                    }
                }

                literal("create") {
                    stringArg("name") {
                        executesAsync {
                            val name = StringArgument.getString(this, "name")
                            source.createGroup(name, mutableSetOf())
                        }
                        argument("block1", BlockPredicateArgument.blockPredicate()) {
                            executesAsync {
                                val name = StringArgument.getString(this, "name")
                                source.createGroup(name, getRaw(4)?.let { mutableSetOf(it) } ?: mutableSetOf())
                            }
                            argument("block2", BlockPredicateArgument.blockPredicate()) {
                                executesAsync {
                                    val name = StringArgument.getString(this, "name")
                                    source.createGroup(name, setOf(getRaw(4), getRaw(5)).mapNotNull { it }.toMutableSet())
                                }
                            }
                        }
                    }
                }

                literal("remove") {
                    stringArg("group") {
                        suggestStrings { ActiveConfig.bridge.groupsRaw.map { it.name } }
                        executesAsync {
                            val name = StringArgument.getString(this, "group").lowercase()
                            val group = groupExists(name) ?: return@executesAsync source.sendSystemMessage(error("veinminer.command.groups.not_found", value(name)))
                            ActiveConfig.bridge.groupsRaw.removeIf { it === group } // data class hash changes on edit, set.remove would miss it
                            source.sendSystemMessage(success("veinminer.command.groups.removed_group", value(name)))
                            ActiveConfig.bridge.save()
                        }
                    }
                }

                literal("edit") {
                    stringArg("group") {
                        suggestStrings { ActiveConfig.bridge.groupsRaw.map { it.name } }
                        literal("add-block") {
                            argument("block", BlockPredicateArgument.blockPredicate()) {
                                executesAsync {
                                    val name = StringArgument.getString(this, "group")
                                    source.editContent(name, getRaw(5), true, true)
                                }
                            }
                        }
                        literal("remove-block") {
                            argument("block", BlockPredicateArgument.blockPredicate()) {
                                suggestStrings { c ->
                                    val group = c.getArgument("group", String::class.java)
                                    c.suggestFilteredList(groupExists(group)?.blocks)
                                }
                                executesAsync {
                                    val name = StringArgument.getString(this, "group")
                                    source.editContent(name, getRaw(5), true, false)
                                }
                            }
                        }
                        literal("add-tool") {
                            argument("tool", ItemPredicateArgument.itemPredicate()) {
                                executesAsync {
                                    val name = StringArgument.getString(this, "group")
                                    source.editContent(name, getRaw(5), false, true)
                                }
                            }
                        }
                        literal("remove-tool") {
                            argument("tool", ItemPredicateArgument.itemPredicate()) {
                                suggestStrings { c ->
                                    val group = c.getArgument("group", String::class.java)
                                    c.suggestFilteredList(groupExists(group)?.tools)
                                }
                                executesAsync {
                                    val name = StringArgument.getString(this, "group")
                                    source.editContent(name, getRaw(5), false, false)
                                }
                            }
                        }
                        literal("override") {
                            overrides { name -> groupExists(name)?.override }
                        }
                    }
                }
            }

            literal("presets") {
                requiresPermission(permissionGroups)
                executesAsync { source.sendSystemMessage(base("veinminer.command.presets.info")) }
                fun CommandNodeBuilder<CommandSourceStack>.addPreset(name: String, blocks: Set<String>, tools: Set<String>, override: VeinminerSettingsOverride = VeinminerSettingsOverride()) {
                    literal(name) {
                        executesAsync {
                            if (ActiveConfig.bridge.groupsRaw.any { it.name.equals(name, ignoreCase = true) }) {
                                return@executesAsync source.sendSystemMessage(error("veinminer.command.groups.already_exists", value(name)))
                            }
                            ActiveConfig.bridge.groupsRaw.add(BlockGroup(name, blocks.toMutableSet(), tools.toMutableSet(), override))
                            source.sendSystemMessage(
                                base(
                                    "veinminer.command.presets.added",
                                    success("veinminer.command.presets.added_header", value(name)),
                                    list(blocks),
                                    list(tools, "veinminer.command.list.all")
                                )
                            )
                            ActiveConfig.bridge.save()
                        }
                    }
                }

                addPreset("Logs", mutableSetOf("#minecraft:logs", "minecraft:mushroom_stem", "minecraft:brown_mushroom_block", "minecraft:red_mushroom_block"), mutableSetOf("#minecraft:axes"))
                addPreset("Leaves", mutableSetOf("#minecraft:leaves"), mutableSetOf("#minecraft:hoes", "minecraft:shears"))
                addPreset("Crops", mutableSetOf("#minecraft:crops"), mutableSetOf())
                addPreset("ConcretePowder", mutableSetOf("#minecraft:concrete_powder"), mutableSetOf("#minecraft:shovels"))
                addPreset("Terracotta", mutableSetOf("#minecraft:terracotta"), mutableSetOf("#minecraft:pickaxes"))
                addPreset("Grassy", mutableSetOf("#minecraft:edible_for_sheep", "minecraft:tall_grass", "minecraft:large_fern", "minecraft:bush", "minecraft:dead_bush"), mutableSetOf(), VeinminerSettingsOverride(searchRadius = 3, maxChain = 50))
                addPreset("Stones", mutableSetOf("#minecraft:base_stone_overworld", "minecraft:cobblestone", "minecraft:cobbled_deepslate"), mutableSetOf("#minecraft:pickaxes"))
                addPreset("NetherStones", mutableSetOf("#minecraft:base_stone_nether", "minecraft:smooth_basalt"), mutableSetOf("#minecraft:pickaxes"))
            }
        }

    private inline fun <reified T> CommandNodeBuilder<CommandSourceStack>.applySetting(
        name: String,
        noinline currentConsumer: (CommandContext<CommandSourceStack>) -> T,
        restart: Boolean = false,
        noinline consumer: (T, CommandContext<CommandSourceStack>) -> Unit,
    ) {
        literal(name) {
            executesAsync {
                val current = currentConsumer.invoke(this)
                val currentValue = if (current == null) translatable("veinminer.command.value.unset").withColor(cGreen) else value(current)
                source.sendSystemMessage(settingCurrent(name, currentValue))
            }

            when (typeOf<T>()) {
                typeOf<Boolean>(), typeOf<Boolean?>() -> boolArg("$name-new") {
                    executesAsync {
                        val value = BooleanArgument.getBool(this, "$name-new") as T
                        consumer.invoke(value, this)
                        ActiveConfig.bridge.save()
                        source.sendSystemMessage(settingChanged(name, value, restart))
                    }
                }

                typeOf<Int>(), typeOf<Int?>() -> intArg("$name-new", min = 0) {
                    executesAsync {
                        val value = IntegerArgument.getInteger(this, "$name-new") as T
                        consumer.invoke(value, this)
                        ActiveConfig.bridge.save()
                        source.sendSystemMessage(settingChanged(name, value, restart))
                    }
                }

                typeOf<Double>(), typeOf<Double?>() -> doubleArg("$name-new", min = 0.0, max = 1.0) {
                    executesAsync {
                        val value = DoubleArgument.getDouble(this, "$name-new") as T
                        consumer.invoke(value, this)
                        ActiveConfig.bridge.save()
                        source.sendSystemMessage(settingChanged(name, value, restart))
                    }
                }

                typeOf<String>(), typeOf<String?>() -> greedyStringArg("$name-new") {
                    executesAsync {
                        val value = StringArgument.getString(this, "$name-new") as T
                        consumer.invoke(value, this)
                        ActiveConfig.bridge.save()
                        source.sendSystemMessage(settingChanged(name, value, restart))
                    }
                }

                typeOf<TriState>(), typeOf<TriState?>() -> stringArg("$name-new") {
                    suggestStrings { TriState.entries.map { it.toString() } }
                    executesAsync {
                        val state = TriState.parse(StringArgument.getString(this, "$name-new"))
                            ?: return@executesAsync source.sendSystemMessage(error("veinminer.command.setting.valid_values", value(TriState.entries.joinToString("|"))))
                        val value = state as T
                        consumer.invoke(value, this)
                        ActiveConfig.bridge.save()
                        source.sendSystemMessage(settingChanged(name, value, restart))
                    }
                }
            }
        }
    }

    private fun CommandContext<CommandSourceStack>.suggestFilteredList(list: Collection<String>?): List<String> {
        val input = input.split(' ').lastOrNull() ?: ""
        return list?.filter { input.isEmpty() || it.startsWith(input) } ?: emptyList()
    }

    private fun CommandContext<CommandSourceStack>.getRaw(idx: Int) = input.split(' ').getOrNull(idx)

    private fun CommandSourceStack.isValidItemTarget(raw: String): Boolean {
        val id = Identifier.tryParse(raw.removePrefix("#")) ?: return false
        val items = server.registryAccess().lookupOrThrow(Registries.ITEM)
        return if (raw.startsWith("#")) items.get(TagKey.create(Registries.ITEM, id)).isPresent else items.containsKey(id)
    }

    private fun CommandNodeBuilder<CommandSourceStack>.overrides(
        resolver: (String) -> VeinminerSettingsOverride?,
    ) {
        fun CommandContext<CommandSourceStack>.resolve(): VeinminerSettingsOverride {
            val name = runCatching { getArgument("group", String::class.java) }.getOrNull() ?: "client"
            val override = resolver.invoke(name)
            return if (override == null) {
                ActiveHost.host.logger.warn("Tried to access override for '${name}', but it does not exist. Changes are not saved!")
                VeinminerSettingsOverride()
            } else override
        }

        literal("unset") {
            stringArg("key") {
                suggestStrings { c -> c.resolve().nonNullKeys() }
                executesAsync {
                    val key = StringArgument.getString(this, "key")
                    if (resolve().unset(key)) {
                        source.sendSystemMessage(success("veinminer.command.overrides.unset", value(key)))
                        ActiveConfig.bridge.save()
                    } else {
                        source.sendSystemMessage(error("veinminer.command.overrides.not_set", value(key)))
                    }
                }
            }
        }

        applySetting("cooldown", { args -> args.resolve().cooldown }) { x, args -> args.resolve().cooldown = x }
        applySetting("mustSneak", { args -> args.resolve().mustSneak }) { x, args -> args.resolve().mustSneak = x }
        applySetting("delay", { args -> args.resolve().delay }) { x, args -> args.resolve().delay = x }
        applySetting("maxChain", { args -> args.resolve().maxChain }) { x, args -> args.resolve().maxChain = x }
        applySetting("needCorrectTool", { args -> args.resolve().needCorrectTool }) { x, args -> args.resolve().needCorrectTool = x }
        applySetting("searchRadius", { args -> args.resolve().searchRadius }) { x, args -> args.resolve().searchRadius = x }
        applySetting("permissionRestricted", { args -> args.resolve().permissionRestricted }) { x, args -> args.resolve().permissionRestricted = x }
        applySetting("decreaseDurability", { args -> args.resolve().decreaseDurability }) { x, args -> args.resolve().decreaseDurability = x }
        applySetting("hungerPerBlock", { args -> args.resolve().hungerPerBlock }) { x, args -> args.resolve().hungerPerBlock = x }
        applySetting("miningSpeedModifier", { args -> args.resolve().miningSpeedModifier }) { x, args -> args.resolve().miningSpeedModifier = x }
        applySetting("separateGroupMining", { args -> args.resolve().separateGroupMining }) { x, args -> args.resolve().separateGroupMining = x }
        applySetting("minEnchantLevel", { args -> args.resolve().minEnchantLevel }) { x, args -> args.resolve().minEnchantLevel = x }
    }

    private fun header(key: String, vararg args: Any) = translatable(key, *args).withColor(cGreen).withStyle { it.withBold(true) }
    private fun success(key: String, vararg args: Any) = translatable(key, *args).withColor(cGreen)
    private fun error(key: String, vararg args: Any) = translatable(key, *args).withColor(cRed)
    private fun base(key: String, vararg args: Any) = translatable(key, *args).withColor(cBase)
    private fun value(value: Any?) = cmp(value.toString(), cGreen)
    private fun command(key: String, suggestion: String, vararg args: Any) =
        translatable(key, *args).withColor(cGreen).withStyle {
            it.withBold(false).withItalic(false)
                .withClickEvent(ClickEvent.SuggestCommand(suggestion))
                .withHoverEvent(HoverEvent.ShowText(translatable("veinminer.command.hover.suggest_command").withColor(cWhite)))
        }
    fun link(key: String, url: String) = translatable(key).withColor(cHighlight).withStyle {
        it.withBold(true).withItalic(false)
            .withClickEvent(ClickEvent.OpenUrl(URI(url)))
            .withHoverEvent(HoverEvent.ShowText(translatable("veinminer.command.hover.open_url").withColor(cWhite)))
    }
    private fun usage(displayKey: String, suggestion: String) = error("veinminer.command.usage", command(displayKey, suggestion).withColor(cBase))
    private fun settingCurrent(name: String, current: Component) = base("veinminer.command.setting.current", name, current)
    private fun settingChanged(name: String, newValue: Any?, restart: Boolean = false) =
        if (restart) success("veinminer.command.setting.changed_restart", name, value(newValue), base("veinminer.command.setting.restart_note"))
        else success("veinminer.command.setting.changed", name, value(newValue))

    private fun list(values: Collection<String>, emptyKey: String = "veinminer.command.list.none"): MutableComponent {
        if (values.isEmpty()) return translatable(emptyKey).withColor(cGreen)
        val component = cmp("[", cBase)
        values.forEachIndexed { index, item ->
            if (index > 0) component.append(cmp(", ", cBase))
            component.append(value(item))
        }
        return component.append(cmp("]", cBase))
    }

    private fun translatable(key: String, vararg args: Any) = Component.translatable(key, *args)
    private fun cmp(text: String, color: Int = cBase, bold: Boolean = false, italic: Boolean = false) =
        Component.literal(text).withColor(color).withStyle { it.withBold(bold).withItalic(italic) }
}
