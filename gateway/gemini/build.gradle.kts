plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "br.com.andwele.sous.gateway.gemini"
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
    implementation(libs.kotlinx.coroutines.android)
    // WebSocket client; OkHttp 5 runs on API 21+ and speaks TLS 1.2, which Android 6 has natively.
    implementation(libs.okhttp)
    testImplementation(libs.junit)
    testImplementation(libs.org.json)
}
