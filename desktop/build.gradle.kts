import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import java.io.ByteArrayOutputStream
import java.nio.file.Files

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.ksp)
    alias(libs.plugins.androidx.room)
    alias(libs.plugins.detekt)
    alias(libs.plugins.spotless)
}

kotlin {
    jvmToolchain(21)
}

room {
    schemaDirectory("$projectDir/schemas")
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
            modules("java.instrument", "jdk.unsupported")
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

tasks.withType<JavaExec>().configureEach {
    providers.systemProperty("drift.data.dir").orNull?.let { override ->
        systemProperty("drift.data.dir", override)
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

abstract class RunDbSelfTestFromImageTask : DefaultTask() {
    @get:Inject
    abstract val execOperations: ExecOperations

    @get:InputDirectory
    abstract val imageRootDir: DirectoryProperty

    @get:Input
    abstract val windowsHost: Property<Boolean>

    @TaskAction
    fun run() {
        val root = imageRootDir.get().asFile
        val executable =
            if (windowsHost.get()) {
                root.resolve("drift-stream.exe")
            } else {
                root.resolve("bin").resolve("drift-stream")
            }
        require(executable.isFile) { "Packaged launcher not found: ${executable.absolutePath}" }
        val tempDir = Files.createTempDirectory("drift-db-selftest-").toFile()
        val output = ByteArrayOutputStream()
        try {
            val result =
                execOperations.exec {
                    commandLine(executable.absolutePath, "--db-selftest", tempDir.absolutePath)
                    standardOutput = output
                    errorOutput = System.err
                    isIgnoreExitValue = true
                }
            val stdoutText = output.toString(Charsets.UTF_8.name())
            print(stdoutText)
            val resultLine =
                stdoutText.lines().firstOrNull { line -> line.startsWith("RESULT ") }
                    ?: error("Missing RESULT line from packaged self-test")
            if (!resultLine.contains("\"roundTripOk\":true")) {
                error("Packaged self-test reported failure: $resultLine")
            }
            if (result.exitValue != 0) {
                error("Packaged self-test exited with code ${result.exitValue}")
            }
        } finally {
            tempDir.deleteRecursively()
        }
    }
}

tasks.register<RunDbSelfTestFromImageTask>("runDbSelfTestFromImage") {
    group = "verification"
    description = "Runs --db-selftest inside the packaged Compose distributable image"
    dependsOn("createDistributable")
    imageRootDir.set(layout.buildDirectory.dir("compose/binaries/main/app/drift-stream"))
    windowsHost.set(
        System.getProperty("os.name").lowercase().contains("win"),
    )
}

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(libs.compose.material3)
    implementation(libs.compose.components.resources)
    implementation(libs.material.kolor)
    implementation(libs.datastore.preferences.core)
    implementation(libs.lifecycle.viewmodel)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.koin.core)
    implementation(libs.koin.compose)
    implementation(libs.koin.compose.viewmodel)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.sqlite.bundled)
    ksp(libs.androidx.room.compiler)
    implementation(libs.kotlinx.coroutines.swing)
    implementation(libs.retrofit)
    implementation(libs.retrofit.converter.kotlinx.serialization)
    implementation(libs.okhttp)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
    implementation(libs.kotlinx.serialization.json)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.kotlin.test.junit)
    testImplementation(libs.compose.ui.test)
}
