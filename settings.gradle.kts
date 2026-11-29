pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "Sous"
include(":app")
include(":core:domain")
include(":core:telemetry")
include(":core:ui")
include(":feature:home")
include(":feature:settings")
include(":feature:recipes")
include(":gateway:alarm")
include(":gateway:gemini")
include(":gateway:keystore")
include(":gateway:mic")
include(":gateway:speaker")
include(":gateway:weather")
include(":gateway:search")
include(":gateway:radio")
include(":gateway:storage")
// Architecture rules (docs/governanca-ia/perfil-arquitetura.md); run by `./gradlew check`.
include(":konsistTest")
