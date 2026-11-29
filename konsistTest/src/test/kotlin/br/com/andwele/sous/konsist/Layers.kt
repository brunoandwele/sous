package br.com.andwele.sous.konsist

import com.lemonappdev.konsist.api.declaration.KoFileDeclaration
import org.junit.jupiter.api.Assertions.fail

const val ROOT = "br.com.andwele.sous"

/** Where a package sits in the module layout of docs/governanca-ia/perfil-arquitetura.md. */
sealed interface Layer {
    data object CoreDomain : Layer
    data object CoreUi : Layer
    data object CoreTelemetry : Layer
    data class Feature(val name: String) : Layer
    data class Gateway(val name: String) : Layer

    /** `:app`: the root package and anything outside core, feature and gateway. */
    data object App : Layer

    /** Not part of this project (android.*, kotlinx.*, third-party SDKs). */
    data object External : Layer

    companion object {
        fun of(qualifiedName: String): Layer {
            if (qualifiedName != ROOT && !qualifiedName.startsWith("$ROOT.")) return External
            val parts = qualifiedName.removePrefix(ROOT).removePrefix(".").split('.')
            return when (parts.firstOrNull()) {
                "core" -> when (parts.getOrNull(1)) {
                    "domain" -> CoreDomain
                    "ui" -> CoreUi
                    "telemetry" -> CoreTelemetry
                    else -> App
                }
                "feature" -> parts.getOrNull(1)?.let(::Feature) ?: App
                "gateway" -> parts.getOrNull(1)?.let(::Gateway) ?: App
                else -> App
            }
        }
    }
}

val KoFileDeclaration.layer: Layer get() = Layer.of(packagee?.name.orEmpty())

fun KoFileDeclaration.relativePath(): String =
    path.removePrefix(System.getProperty("sous.root").orEmpty()).removePrefix("/")

/** Fails with every violation and the action that fixes it; passes when there is nothing to check yet. */
fun assertNoViolations(violations: List<String>, action: String) {
    if (violations.isNotEmpty()) {
        fail<Unit>("$action\n" + violations.joinToString(separator = "\n") { "  - $it" })
    }
}
