package de.miraculixx.veinminer.command

import java.util.function.Predicate

object Permissions {
    @Volatile
    private var checker: (Any?, String) -> Boolean = { _, _ -> true }

    @Volatile
    private var requirement: (String, () -> Boolean) -> Predicate<*> = { node, extra -> Predicate<Any?> { extra() && check(it, node) } }

    /**
     * Platform specific implementation to check for permissions
     */
    fun install(checker: (Any?, String) -> Boolean) {
        this.checker = checker
    }

    /**
     * Platform specific command node requirement (26.4+ Fabric/NeoForge only accept their own predicate types)
     */
    fun installRequirement(factory: (String, () -> Boolean) -> Predicate<*>) {
        this.requirement = factory
    }

    /**
     * Redirect permission check to the correct platform implementation
     */
    fun check(source: Any?, node: String): Boolean = checker(source, node)

    @Suppress("UNCHECKED_CAST")
    fun <S> requirement(node: String, extra: () -> Boolean = { true }): Predicate<S> = requirement.invoke(node, extra) as Predicate<S>
}
