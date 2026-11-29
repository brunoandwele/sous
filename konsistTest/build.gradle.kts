plugins {
    alias(libs.plugins.kotlin.jvm)
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    testImplementation(libs.konsist)
    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
}

tasks.test {
    useJUnitPlatform()
    systemProperty("sous.root", rootDir.absolutePath)
    // The rules read sources of every module, which Gradle does not see as inputs of this task:
    // never consider it up to date or take it from the build cache.
    outputs.upToDateWhen { false }
    outputs.cacheIf { false }
}
