import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.detekt)
    alias(libs.plugins.spotless)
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

detekt {
    buildUponDefaultConfig = true
    config.setFrom(files("$rootDir/config/detekt/detekt.yml"))
}

tasks.withType<dev.detekt.gradle.Detekt>().configureEach {
    exclude { element ->
        element.file.invariantSeparatorsPath.contains("/build/generated/")
    }
}

tasks.withType<Test>().configureEach {
    testLogging {
        events("passed", "skipped", "failed")
    }
}

spotless {
    kotlin {
        target("src/**/*.kt")
        targetExclude("**/build/**", ".gradle/**")
        ktlint(libs.versions.ktlint.get())
    }
    kotlinGradle {
        target("*.gradle.kts")
        targetExclude("**/build/**", ".gradle/**")
        ktlint(libs.versions.ktlint.get())
    }
}

tasks.processResources {
    val versionValue = desktopVersion
    inputs.property("version", versionValue)
    filesMatching("app.properties") {
        expand(mapOf("version" to versionValue))
    }
}

tasks.matching { it.name.startsWith("spotless") || it.name == "hexGuard" }.configureEach {
    mustRunAfter(tasks.matching { it.name.endsWith("clean") || it.name.endsWith("Clean") })
}

abstract class HexGuardTask : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val sourceFiles: ConfigurableFileCollection

    @get:OutputFile
    abstract val reportFile: RegularFileProperty

    @TaskAction
    fun scan() {
        val ktColorRegex = Regex("""Color\(\s*0[xX][0-9A-Fa-f]+""")
        val ktHexRegex = Regex(""""#[0-9A-Fa-f]{3,8}"""")
        val ktParseColorRegex = Regex("""parseColor\(""")
        val ktRgbRegex = Regex("""Color\.(rgb|argb)\(""")
        val xmlHexRegex = Regex("""#[0-9A-Fa-f]{6,8}""")

        val violations = mutableListOf<String>()

        for (file in sourceFiles) {
            val isKt = file.name.endsWith(".kt")
            val isXml = file.name.endsWith(".xml")
            if (!isKt && !isXml) continue

            file.useLines { lines ->
                lines.forEachIndexed { index, line ->
                    val lineNum = index + 1
                    if (isKt) {
                        val match =
                            ktColorRegex.find(line)
                                ?: ktHexRegex.find(line)
                                ?: ktParseColorRegex.find(line)
                                ?: ktRgbRegex.find(line)
                        if (match != null) {
                            violations.add("${file.path}:$lineNum: ${match.value}")
                        }
                    } else if (isXml) {
                        val match = xmlHexRegex.find(line)
                        if (match != null) {
                            violations.add("${file.path}:$lineNum: ${match.value}")
                        }
                    }
                }
            }
        }

        reportFile.get().asFile.writeText(
            if (violations.isEmpty()) "OK" else violations.joinToString("\n"),
        )

        if (violations.isNotEmpty()) {
            val message = violations.joinToString("\n")
            println(message)
            throw GradleException("HexGuard found hardcoded hex colors:\n$message")
        }
    }
}

val hexGuardTask =
    tasks.register<HexGuardTask>("hexGuard") {
        sourceFiles.setFrom(
            fileTree("src/main/kotlin") {
                include("**/*.kt")
                exclude("**/presentation/theme/tokens/**")
            },
            fileTree("src/main/composeResources") {
                include("**/*.xml")
            },
        )
        reportFile.set(layout.buildDirectory.file("reports/hexGuard/report.txt"))
    }

tasks.register("checkAll") {
    group = "verification"
    description = "Runs compile, tests, detekt, spotlessCheck, and hexGuard"
    dependsOn(
        "classes",
        "test",
        "detektMain",
        "detektTest",
        "spotlessCheck",
        hexGuardTask,
    )
}

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(libs.compose.material3)
    implementation(libs.compose.components.resources)
    implementation(libs.koin.core)
    implementation(libs.koin.compose)
    implementation(libs.kotlinx.coroutines.swing)
    implementation(libs.vlcj)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.kotlin.test.junit)
}

fun JavaExec.configureSpikeTask(
    taskDescription: String,
    entryMainClass: String,
    vlcDir: String?,
) {
    group = "application"
    description = taskDescription
    classpath = sourceSets.main.get().runtimeClasspath
    mainClass.set(entryMainClass)
    args("--clip", "spike/media/pcs1-1080p30.mp4")
    if (vlcDir != null) {
        environment("VLC_PLUGIN_PATH", file("$vlcDir/plugins").absolutePath)
        argumentProviders.add(CommandLineArgumentProvider { listOf("--vlc-dir", vlcDir) })
    }
}

val vlcDirOption = providers.gradleProperty("vlc.dir").orNull

tasks.register<JavaExec>("runSpikeS1") {
    configureSpikeTask(
        taskDescription = "Runs the windowed vlcj Compose Desktop spike",
        entryMainClass = "com.drift.stream.spike.Pcs1MainKt",
        vlcDir = vlcDirOption,
    )
}

tasks.register<JavaExec>("runSpikeS1Headless") {
    jvmArgs("-Djava.awt.headless=true")
    configureSpikeTask(
        taskDescription = "Runs the headless vlcj callback surface spike",
        entryMainClass = "com.drift.stream.spike.Pcs1HeadlessKt",
        vlcDir = vlcDirOption,
    )
}
