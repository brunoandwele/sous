package br.com.andwele.sous.konsist

import org.junit.jupiter.api.Test
import java.io.File

/** G1: project dependencies between Gradle modules, read from settings.gradle.kts and each build file. */
class ModuleGraphTest {
    private val root = File(requireNotNull(System.getProperty("sous.root")) { "sous.root not set by Gradle" })

    private fun modules(): List<String> {
        val settings = File(root, "settings.gradle.kts").readText()
        return INCLUDE.findAll(settings)
            .flatMap { QUOTED.findAll(it.groupValues[1]).map { q -> q.groupValues[1] } }
            .map { if (it.startsWith(":")) it else ":$it" }
            .toList()
    }

    private fun dependenciesOf(module: String): Set<String> {
        val build = File(root, module.removePrefix(":").replace(':', '/') + "/build.gradle.kts")
        if (!build.isFile) return emptySet()
        val text = build.readLines().joinToString("\n") { it.substringBefore("//") }
        val byPath = PROJECT_CALL.findAll(text).map { it.groupValues[1] }
        val byAccessor = ACCESSOR.findAll(text).map { m ->
            ":" + m.groupValues[1].split('.').joinToString(":") { part ->
                part.replace(Regex("([a-z0-9])([A-Z])"), "$1-$2").lowercase()
            }
        }
        return (byPath + byAccessor).toSet()
    }

    private fun allowed(module: String, dependency: String): Boolean = when {
        module == ":app" || module == ":konsistTest" -> true
        module == ":core:domain" -> false
        module.startsWith(":core:") -> dependency == ":core:domain"
        module.startsWith(":feature:") -> dependency.startsWith(":core:")
        module.startsWith(":gateway:") -> dependency == ":core:domain"
        else -> false
    }

    @Test
    fun `G1 module dependencies point only inward`() {
        val violations = modules().flatMap { module ->
            val known = module == ":app" || module == ":konsistTest" ||
                LAYOUT.any { module.startsWith(it) }
            val unknown = if (known) emptyList() else listOf("$module: outside the core/feature/gateway layout")
            unknown + dependenciesOf(module)
                .filterNot { allowed(module, it) }
                .map { "$module -> $it" }
        }
        assertNoViolations(
            violations,
            "G1: allowed edges are :app -> anything; :feature:* -> :core:*; :gateway:* -> :core:domain; " +
                ":core:* -> :core:domain; :core:domain -> nothing. Move the shared contract into :core:domain " +
                "and let :app wire the implementation. A new top-level module needs the owner to update this rule.",
        )
    }

    private companion object {
        val LAYOUT = listOf(":core:", ":feature:", ":gateway:")
        val INCLUDE = Regex("""include\s*\(([^)]*)\)""")
        val QUOTED = Regex(""""([^"]+)"""")
        val PROJECT_CALL = Regex("""project\s*\(\s*(?:path\s*=\s*)?"(:[^"]+)"""")
        val ACCESSOR = Regex("""\bprojects\.([A-Za-z0-9_.]+?)(?=\)|\s|$)""")
    }
}
