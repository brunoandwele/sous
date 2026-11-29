import com.android.build.api.artifact.SingleArtifact
import org.gradle.process.ExecOperations
import java.io.ByteArrayOutputStream
import javax.inject.Inject

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "br.com.andwele.sous"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "br.com.andwele.sous"
        minSdk = 23
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        ndk {
            abiFilters += "armeabi-v7a"
        }
        buildConfigField("boolean", "FORCE_APP_TRACING", "false")
    }

    androidResources {
        localeFilters += listOf("en", "pt-rBR")
    }

    buildTypes {
        release {
            optimization {
                enable = true
            }
        }
        // Release code and rules, signed with the debug key and recording trace sections:
        // the build type for measuring on the tablet.
        create("benchmark") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += "release"
            buildConfigField("boolean", "FORCE_APP_TRACING", "true")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        buildConfig = true
        compose = true
    }
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
}

/**
 * Fails when the release dex still calls android.util.Log or holds a string that only exists inside a
 * Logger call: proves the keep rules work, not just that they exist.
 */
abstract class VerifyReleaseDexTask : DefaultTask() {
    @get:InputFiles
    abstract val cApkDir: DirectoryProperty

    @get:InputFile
    abstract val cDexdump: RegularFileProperty

    @get:Input
    abstract val lsForbidden: ListProperty<String>

    @get:Inject
    abstract val cExec: ExecOperations

    @TaskAction
    fun verify() {
        val cApk = cApkDir.get().asFile.walk().single { it.extension == "apk" }
        val cOutput = ByteArrayOutputStream()
        cExec.exec {
            commandLine(cDexdump.get().asFile.absolutePath, "-d", cApk.absolutePath)
            standardOutput = cOutput
        }
        val sDump = cOutput.toString(Charsets.UTF_8)
        val lsFound = lsForbidden.get().filter { sDump.contains(it) }
        check(lsFound.isEmpty()) {
            "Release dex still contains $lsFound. Check app/src/*/keepRules and the TelemetryFlags guards."
        }
    }
}

androidComponents {
    onVariants(selector().withBuildType("release")) { cVariant ->
        val sSdkBuildTools = "build-tools/${android.buildToolsVersion}/dexdump"
        val cTask = tasks.register<VerifyReleaseDexTask>("verifyReleaseDex") {
            cApkDir.set(cVariant.artifacts.get(SingleArtifact.APK))
            cDexdump.set(sdkComponents.sdkDirectory.map { cSdk -> cSdk.file(sSdkBuildTools) })
            lsForbidden.set(listOf("Landroid/util/Log;.", "event=activity_created"))
        }
        tasks.named("check") { dependsOn(cTask) }
    }
}

dependencies {
    implementation(project(":core:domain"))
    implementation(project(":core:telemetry"))
    implementation(project(":core:ui"))
    implementation(project(":feature:home"))
    implementation(project(":feature:recipes"))
    implementation(project(":feature:settings"))
    implementation(project(":gateway:alarm"))
    implementation(project(":gateway:gemini"))
    implementation(project(":gateway:keystore"))
    implementation(project(":gateway:mic"))
    implementation(project(":gateway:speaker"))
    implementation(project(":gateway:weather"))
    implementation(project(":gateway:search"))
    implementation(project(":gateway:radio"))
    implementation(project(":gateway:storage"))
    implementation(libs.kotlinx.coroutines.android)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation3.runtime)
    implementation(libs.androidx.navigation3.ui)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
