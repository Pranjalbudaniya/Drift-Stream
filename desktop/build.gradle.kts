import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.multiplatform)
}

kotlin {
    jvmToolchain(21)
}

val desktopVersion = providers.gradleProperty("desktop.version").get()

compose.resources {
    publicResClass = false
    packageOfResClass = "com.drift.stream.resources"
}

compose.desktop {
    application {
        mainClass = "com.drift.stream.MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.Deb, TargetFormat.Msi)
            packageName = "drift-stream"
            packageVersion = desktopVersion
            description = "Desktop client for Stremio addons"
            vendor = "Drift Stream"
        }
    }
}

tasks.processResources {
    val versionValue = desktopVersion
    inputs.property("version", versionValue)
    filesMatching("app.properties") {
        expand(mapOf("version" to versionValue))
    }
}

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(libs.compose.material3)
    implementation(libs.compose.components.resources)
    implementation(libs.koin.core)
    implementation(libs.koin.compose)
    implementation(libs.kotlinx.coroutines.swing)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.kotlin.test.junit)
}
