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
val bundleVlc =
    providers
        .gradleProperty("bundle.vlc")
        .map { it.toBooleanStrict() }
        .getOrElse(false)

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
            // vlcj CallbackVideoSurface reflects on sun.misc.Unsafe (jdk.unsupported),
            // Pcs1bSelfTest serves HTTP range requests (jdk.httpserver) and reads peak heap
            // via ManagementFactory (java.management), and jlibtorrent uses java.util.logging.
            modules("jdk.unsupported", "jdk.httpserver", "java.management", "java.logging")
            if (bundleVlc) {
                appResourcesRootDir.set(layout.buildDirectory.dir("vlc-resources"))
            }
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

val hostOsName = System.getProperty("os.name").orEmpty().lowercase()
val hostArchName = System.getProperty("os.arch").orEmpty().lowercase()
val isWindowsHost = hostOsName.contains("win")
val isLinuxHost = hostOsName.contains("linux")
val isX8664Host = hostArchName == "amd64" || hostArchName == "x86_64"
val selfTestOsTag = if (isWindowsHost) "windows" else "linux"
val jlibtorrentNativeLib =
    when {
        isLinuxHost && isX8664Host -> libs.jlibtorrent.linux.x64
        isWindowsHost && isX8664Host -> libs.jlibtorrent.windows
        else -> throw GradleException("Unsupported host for jlibtorrent natives: os=$hostOsName arch=$hostArchName")
    }

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(libs.compose.material3)
    implementation(libs.compose.components.resources)
    implementation(libs.koin.core)
    implementation(libs.koin.compose)
    implementation(libs.kotlinx.coroutines.swing)
    implementation(libs.vlcj)
    implementation(libs.jlibtorrent.core)
    implementation(jlibtorrentNativeLib)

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

tasks.register<JavaExec>("runSpikeS2Headless") {
    group = "application"
    description = "Runs the headless jlibtorrent + vlcj loopback streaming spike"
    jvmArgs("-Djava.awt.headless=true")
    classpath = sourceSets.main.get().runtimeClasspath
    mainClass.set("com.drift.stream.spike.Pcs2TorrentKt")
    args(
        "--clip",
        "spike/media/pcs1-1080p30.mp4",
        "--clip",
        "spike/media/pcs2-tailindex-1080p30.mp4",
        "--out",
        "build/spike/pcs2-$selfTestOsTag-headless.json",
    )
    if (vlcDirOption != null) {
        environment("VLC_PLUGIN_PATH", file("$vlcDirOption/plugins").absolutePath)
        argumentProviders.add(CommandLineArgumentProvider { listOf("--vlc-dir", vlcDirOption) })
    }
}

val prepareVlcScript =
    if (isWindowsHost) {
        "scripts/prepare-vlc-windows.sh"
    } else {
        "scripts/prepare-vlc-linux.sh"
    }

val prepareVlcBundle =
    tasks.register<Exec>("prepareVlcBundle") {
        group = "distribution"
        description = "Prepares bundled libVLC binaries into build/vlc-resources for the current OS"
        workingDir = projectDir
        commandLine("bash", prepareVlcScript)
        outputs.upToDateWhen { false }
    }

tasks.matching { it.name == "prepareAppResources" }.configureEach {
    if (bundleVlc) {
        dependsOn(prepareVlcBundle)
    }
}

tasks.matching { it.name == "createDistributable" }.configureEach {
    inputs.property("bundleVlc", bundleVlc)
    if (bundleVlc) {
        dependsOn(prepareVlcBundle)
        inputs.dir(layout.buildDirectory.dir("vlc-resources"))
    }
}

abstract class RunSelfTestFromImageTask : DefaultTask() {
    @get:Inject
    abstract val execOperations: ExecOperations

    @get:Input
    abstract val launcherPath: Property<String>

    @get:Input
    abstract val workingDirPath: Property<String>

    @get:Input
    abstract val entryFlag: Property<String>

    @get:Input
    abstract val clipArgs: ListProperty<String>

    @get:Input
    abstract val outArg: Property<String>

    @get:Input
    abstract val ldLibraryPath: Property<String>

    @get:Input
    abstract val extraArgs: Property<String>

    @TaskAction
    fun runSelfTest() {
        val baseDir = File(workingDirPath.get())
        val launcher = File(launcherPath.get())
        if (!launcher.isFile) {
            throw GradleException("Packaged launcher not found: ${launcher.absolutePath}")
        }
        val resolvedClips =
            clipArgs.get().map { raw ->
                File(raw).let { if (it.isAbsolute) it else baseDir.resolve(it) }.absolutePath
            }
        val targetOut = File(outArg.get()).let { if (it.isAbsolute) it else baseDir.resolve(it) }
        targetOut.parentFile?.mkdirs()
        if (targetOut.exists() && !targetOut.delete()) {
            throw GradleException("Unable to delete stale self-test output: ${targetOut.absolutePath}")
        }
        val extra =
            extraArgs
                .get()
                .trim()
                .split(Regex("\\s+"))
                .filter { it.isNotEmpty() }
        val argsList =
            buildList {
                add(entryFlag.get())
                for (clipPath in resolvedClips) {
                    add("--clip")
                    add(clipPath)
                }
                add("--out")
                add(targetOut.absolutePath)
                addAll(extra)
            }
        val ldPath = ldLibraryPath.get().trim()
        val result =
            execOperations.exec {
                workingDir = baseDir
                if (ldPath.isNotEmpty()) {
                    environment("LD_LIBRARY_PATH", ldPath)
                }
                commandLine(listOf(launcher.absolutePath) + argsList)
                isIgnoreExitValue = true
            }
        if (result.exitValue != 0) {
            throw GradleException("Packaged self-test failed with exit code ${result.exitValue}")
        }
        if (!targetOut.isFile) {
            throw GradleException("Packaged self-test exited 0 but did not write ${targetOut.absolutePath}")
        }
    }
}

val selfTestLauncherFile =
    if (isWindowsHost) {
        layout.buildDirectory.file("compose/binaries/main/app/drift-stream/drift-stream.exe")
    } else {
        layout.buildDirectory.file("compose/binaries/main/app/drift-stream/bin/drift-stream")
    }
val selfTestClipProp = providers.gradleProperty("selftest.clip").orElse("spike/media/pcs1-1080p30.mp4")
val selfTestOutProp = providers.gradleProperty("selftest.out").orElse("build/spike/pcs1b-$selfTestOsTag-selftest.json")
val torrentSelfTestOutProp =
    providers.gradleProperty("selftest.out").orElse("build/spike/pcs2-$selfTestOsTag-selftest.json")
val selfTestLdPathProp = providers.gradleProperty("selftest.ldLibraryPath").orElse("")
val selfTestExtraArgsProp = providers.gradleProperty("selftest.extraArgs").orElse("")

tasks.register<RunSelfTestFromImageTask>("runSelfTestFromImage") {
    group = "verification"
    description = "Runs the packaged app launcher with --vlc-selftest and checks exit code + JSON output"
    launcherPath.set(selfTestLauncherFile.map { it.asFile.absolutePath })
    workingDirPath.set(projectDir.absolutePath)
    entryFlag.set("--vlc-selftest")
    clipArgs.set(selfTestClipProp.map { listOf(it) })
    outArg.set(selfTestOutProp)
    ldLibraryPath.set(selfTestLdPathProp)
    extraArgs.set(selfTestExtraArgsProp)
}

val torrentSelfTestClips =
    providers
        .gradleProperty("selftest.clip")
        .orNull
        ?.let(::listOf)
        ?: listOf("spike/media/pcs1-1080p30.mp4", "spike/media/pcs2-tailindex-1080p30.mp4")

tasks.register<RunSelfTestFromImageTask>("runTorrentSelfTestFromImage") {
    group = "verification"
    description = "Runs the packaged app launcher with --torrent-selftest and checks exit code + JSON output"
    launcherPath.set(selfTestLauncherFile.map { it.asFile.absolutePath })
    workingDirPath.set(projectDir.absolutePath)
    entryFlag.set("--torrent-selftest")
    clipArgs.set(torrentSelfTestClips)
    outArg.set(torrentSelfTestOutProp)
    ldLibraryPath.set(selfTestLdPathProp)
    extraArgs.set(selfTestExtraArgsProp)
}
