plugins {
    alias(libs.plugins.kotlin.jvm)
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    // Flow is the stream type of gateway contracts (K6); the core artifact is plain Kotlin, no Android.
    api(libs.kotlinx.coroutines.core)
    testImplementation(libs.junit)
}
