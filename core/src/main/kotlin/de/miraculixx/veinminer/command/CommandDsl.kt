package de.miraculixx.veinminer.command

import com.mojang.brigadier.Command
import com.mojang.brigadier.arguments.ArgumentType
import com.mojang.brigadier.builder.ArgumentBuilder
import com.mojang.brigadier.builder.LiteralArgumentBuilder
import com.mojang.brigadier.builder.RequiredArgumentBuilder
import com.mojang.brigadier.context.CommandContext
import com.mojang.brigadier.suggestion.SuggestionProvider
import com.mojang.brigadier.suggestion.Suggestions
import com.mojang.brigadier.suggestion.SuggestionsBuilder
import net.minecraft.commands.arguments.BooleanArgument
import net.minecraft.commands.arguments.DoubleArgument
import net.minecraft.commands.arguments.IntegerArgument
import net.minecraft.commands.arguments.StringArgument
import net.minecraft.commands.suggestions.ServerOnlyCustomSuggestion
import java.util.concurrent.CompletableFuture

@DslMarker
annotation class VeinminerCommandDsl

@VeinminerCommandDsl
class CommandNodeBuilder<S>(val builder: ArgumentBuilder<S, *>) {

    fun literal(name: String, block: CommandNodeBuilder<S>.() -> Unit) {
        val child = LiteralArgumentBuilder.literal<S>(name)
        CommandNodeBuilder(child).apply(block)
        builder.then(child)
    }

    fun <T> argument(name: String, type: ArgumentType<T>, block: CommandNodeBuilder<S>.() -> Unit) {
        val child = RequiredArgumentBuilder.argument<S, T>(name, type)
        CommandNodeBuilder(child).apply(block)
        builder.then(child)
    }

    fun intArg(
        name: String,
        min: Int = Int.MIN_VALUE,
        max: Int = Int.MAX_VALUE,
        block: CommandNodeBuilder<S>.() -> Unit,
    ) = argument(name, IntegerArgument.integer(min, max), block)

    fun doubleArg(
        name: String,
        min: Double = -Double.MAX_VALUE,
        max: Double = Double.MAX_VALUE,
        block: CommandNodeBuilder<S>.() -> Unit,
    ) = argument(name, DoubleArgument.doubleArg(min, max), block)

    fun stringArg(name: String, block: CommandNodeBuilder<S>.() -> Unit) =
        argument(name, StringArgument.string(), block)

    fun greedyStringArg(name: String, block: CommandNodeBuilder<S>.() -> Unit) =
        argument(name, StringArgument.greedyString(), block)

    fun boolArg(name: String, block: CommandNodeBuilder<S>.() -> Unit) =
        argument(name, BooleanArgument.bool(), block)

    fun requiresPermission(node: String) {
        builder.requires(Permissions.requirement(node))
    }

    /** Registers all children of [block] with a [node] permission and an additional global [extra] condition */
    fun requiresAll(node: String, extra: () -> Boolean, block: CommandNodeBuilder<S>.() -> Unit) {
        val temp = LiteralArgumentBuilder.literal<S>("")
        CommandNodeBuilder(temp).apply(block)
        temp.arguments.forEach { child ->
            val copy = child.createBuilder().requires(Permissions.requirement(node, extra))
            child.children.forEach { copy.then(it) }
            builder.then(copy)
        }
    }

    fun executes(block: CommandContext<S>.() -> Unit) {
        builder.executes(Command<S> { ctx ->
            try {
                block(ctx)
                Command.SINGLE_SUCCESS
            } catch (t: Throwable) {
                t.printStackTrace()
                0
            }
        })
    }

    fun executesAsync(block: CommandContext<S>.() -> Unit) {
        builder.executes(Command<S> { ctx ->
            CompletableFuture.runAsync {
                try {
                    block(ctx)
                } catch (t: Throwable) {
                    t.printStackTrace()
                }
            }
            Command.SINGLE_SUCCESS
        })
    }

    fun suggests(provider: (CommandContext<S>, SuggestionsBuilder) -> CompletableFuture<Suggestions>) {
        val req = builder as? RequiredArgumentBuilder<S, *>
            ?: error("suggests() may only be called inside an argument {} block")
        @Suppress("UNCHECKED_CAST")
        req.suggests(ServerOnlyCustomSuggestion { _, ctx, sb -> provider(ctx as CommandContext<S>, sb) }.toBrigadier<Any>() as SuggestionProvider<S>)
    }

    fun suggestStrings(provider: (CommandContext<S>) -> Iterable<String>) {
        suggests { ctx, sb ->
            val remaining = sb.remaining.lowercase()
            for (s in provider(ctx)) {
                if (remaining.isEmpty() || s.lowercase().startsWith(remaining)) sb.suggest(s)
            }
            sb.buildFuture()
        }
    }
}

fun <S> veinminerCommand(name: String, block: CommandNodeBuilder<S>.() -> Unit): LiteralArgumentBuilder<S> {
    val root = LiteralArgumentBuilder.literal<S>(name)
    CommandNodeBuilder(root).apply(block)
    return root
}
