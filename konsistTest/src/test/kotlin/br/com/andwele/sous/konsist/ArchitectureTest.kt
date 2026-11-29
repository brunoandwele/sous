package br.com.andwele.sous.konsist

import com.lemonappdev.konsist.api.Konsist
import org.junit.jupiter.api.Disabled
import org.junit.jupiter.api.Test

/**
 * Destination rules confirmed by the owner on 2026-11-28 (docs/governanca-ia/perfil-arquitetura.md).
 * Each message says what to do. Changing a rule is the owner's decision: this folder is a red zone.
 */
class ArchitectureTest {
    private val production = Konsist.scopeFromProduction()

    private fun importViolations(
        appliesTo: (Layer) -> Boolean,
        forbidden: (fileLayer: Layer, importName: String) -> Boolean,
    ): List<String> = production.files
        .filter { appliesTo(it.layer) }
        .flatMap { file ->
            file.imports
                .filter { forbidden(file.layer, it.name) }
                .map { "${file.relativePath()}: import ${it.name}" }
        }

    @Test
    fun `K1 a feature never imports another feature or a gateway`() {
        val violations = importViolations(appliesTo = { it is Layer.Feature }) { layer, name ->
            when (val target = Layer.of(name)) {
                is Layer.Feature -> target != layer
                is Layer.Gateway -> true
                else -> false
            }
        }
        assertNoViolations(
            violations,
            "K1: a feature talks to other features and to gateways only through interfaces in core.domain, " +
                "wired by :app. Move the shared contract to core.domain and inject it through the constructor.",
        )
    }

    @Test
    fun `K2 core domain depends on nothing (no Android, no other module)`() {
        val violations = importViolations(appliesTo = { it == Layer.CoreDomain }) { _, name ->
            name.startsWith("android.") || name.startsWith("androidx.") ||
                Layer.of(name).let { it != Layer.CoreDomain && it != Layer.External }
        }
        assertNoViolations(
            violations,
            "K2: core.domain is plain Kotlin. Declare an interface in core.domain and implement it in a " +
                "gateway or core module; never import Android or another module here.",
        )
    }

    @Test
    fun `K3 a gateway depends only on core domain`() {
        val violations = importViolations(appliesTo = { it is Layer.Gateway }) { layer, name ->
            when (val target = Layer.of(name)) {
                Layer.External, Layer.CoreDomain -> false
                is Layer.Gateway -> target != layer
                else -> true
            }
        }
        assertNoViolations(
            violations,
            "K3: a gateway implements an interface from core.domain and returns domain types. " +
                "Move what it needs from feature/ui/app/telemetry into core.domain, or receive it by constructor.",
        )
    }

    @Disabled("PROPOSTA: the owner has not confirmed the SDK list yet (docs/governanca-ia/perfil-arquitetura.md)")
    @Test
    fun `K4 only gateways import external SDKs and raw audio or TTS APIs`() {
        val sdkPrefixes = listOf(
            "com.google.ai.", "com.google.genai.", "com.spotify.", "okhttp3.", "io.ktor.",
            "android.media.AudioRecord", "android.media.audiofx.", "android.speech.tts.",
        )
        val violations = importViolations(appliesTo = { it !is Layer.Gateway }) { _, name ->
            sdkPrefixes.any(name::startsWith)
        }
        assertNoViolations(
            violations,
            "K4: wrap the SDK in a :gateway:* module behind an interface in core.domain and call the interface.",
        )
    }

    @Test
    fun `K5 dependencies are passed by constructor and wired only in app`() {
        val fieldInjection = production.properties(includeNested = true)
            .filter { it.hasAnnotationWithName("Inject") }
            .map { "${it.containingFile.relativePath()}: @Inject on property ${it.name}" }
        val locators = production.classesAndObjects(includeNested = true, includeLocal = false)
            .filter { (it.name.endsWith("Container") || it.name.endsWith("Locator")) }
            .filter { it.containingFile.layer != Layer.App }
            .map { "${it.containingFile.relativePath()}: ${it.name}" }
        assertNoViolations(
            fieldInjection + locators,
            "K5: take dependencies as constructor parameters. The only container lives in :app " +
                "(the composition root); no field injection and no service locator elsewhere.",
        )
    }

    @Test
    fun `K6 gateway contracts return a sealed Outcome or a Flow`() {
        val violations = production.interfaces(includeNested = true)
            .filter { it.containingFile.layer == Layer.CoreDomain && it.name.endsWith("Gateway") }
            .flatMap { contract ->
                contract.functions(includeNested = false, includeLocal = false)
                    .filter { fn ->
                        val type = fn.returnType?.text?.trim().orEmpty()
                        !(type == "Outcome" || type.startsWith("Outcome<") || type.startsWith("Flow<"))
                    }
                    .map { "${contract.containingFile.relativePath()}: ${contract.name}.${it.name}" }
            }
        assertNoViolations(
            violations,
            "K6: a gateway never throws for an expected failure. Return Outcome<T> (sealed, in core.domain) " +
                "or Flow<...> and catch the SDK exceptions inside the gateway implementation.",
        )
    }

    @Test
    fun `K7 only core telemetry writes logs or traces`() {
        val logImports = importViolations(appliesTo = { it != Layer.CoreTelemetry }) { _, name ->
            name == "android.util.Log" || name.startsWith("androidx.tracing.")
        }
        val printCalls = production.files
            .filter { it.layer != Layer.CoreTelemetry }
            .flatMap { file ->
                codeLines(file.text)
                    .filter { (_, code) -> PRINT_CALL.containsMatchIn(code) }
                    .map { (line, _) -> "${file.relativePath()}:$line: print call" }
            }
        assertNoViolations(
            logImports + printCalls,
            "K7: log through the Logger/Tracer contract from core.domain (injected by constructor). " +
                "Release builds strip it; direct Log, tracing or println calls would leak to Logcat.",
        )
    }

    private companion object {
        val PRINT_CALL = Regex("""(?<![\w.])(?:println|print)\s*\(|System\.(?:out|err)\.""")
        private val STRING = Regex(""""(?:[^"\\]|\\.)*"""")
        private val LINE_COMMENT = Regex("//.*$")

        /** Line number and code with string literals and comments removed (block comments by line state). */
        fun codeLines(text: String): List<Pair<Int, String>> {
            var inBlock = false
            return text.lines().mapIndexed { index, raw ->
                var line = raw
                if (inBlock) {
                    val end = line.indexOf("*/")
                    if (end < 0) return@mapIndexed index + 1 to ""
                    line = line.substring(end + 2)
                    inBlock = false
                }
                line = STRING.replace(line, "\"\"")
                val start = line.indexOf("/*")
                if (start >= 0) {
                    val end = line.indexOf("*/", start + 2)
                    if (end < 0) {
                        inBlock = true
                        line = line.substring(0, start)
                    } else {
                        line = line.removeRange(start, end + 2)
                    }
                }
                index + 1 to LINE_COMMENT.replace(line, "")
            }
        }
    }
}
