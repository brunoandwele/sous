plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "br.com.andwele.sous.core.telemetry"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        minSdk = 23
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(project(":core:domain"))
    implementation(libs.androidx.tracing)
    testImplementation(libs.junit)
}
