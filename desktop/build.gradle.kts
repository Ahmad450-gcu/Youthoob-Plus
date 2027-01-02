import org.jetbrains.compose.desktop.application.dsl.AotMode
import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import java.net.URI
import java.security.MessageDigest

plugins {
    kotlin("jvm")
    kotlin("plugin.compose")
    id("org.jetbrains.compose")
}

// Also part of the Android app.
kotlin.sourceSets.main { kotlin.srcDir(rootProject.file("shared/kotlin")) }

dependencies {
    implementation(project(":windows"))
    implementation(compose.desktop.currentOs)
    implementation("org.jetbrains.compose.material3:material3:1.13.0")
    implementation("org.jetbrains.compose.material:material-icons-extended:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.11.0")
    implementation("io.coil-kt.coil3:coil-compose:3.7.0")
    implementation("io.coil-kt.coil3:coil-network-okhttp:3.7.0")
    implementation("net.java.dev.jna:jna:5.17.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0")
    // Roboto, the font YouTube uses. Apache license.
    implementation("com.helger.font:ph-fonts-roboto:6.1.1") { isTransitive = false }
    testImplementation(kotlin("test"))
    testImplementation("org.jetbrains.compose.ui:ui-test:1.13.0")
}

// The programs that the app needs, so that nobody has to install them: mpv plays, and yt-dlp with Deno is the backup.
val ytDlpVersion = "2026.12.12"
val denoVersion = "2.9.10"
val downloads: File = gradle.gradleUserHomeDir.resolve("youthoob-tools")
val ytDlpZip = downloads.resolve("yt-dlp-$ytDlpVersion.zip")
val denoZip = downloads.resolve("deno-$denoVersion.zip")

// From "winget install shinchiro.mpv". Its page offers no plain file to download.
val mpvFolder = File(System.getenv("YOUTHOOB_MPV_FOLDER") ?: "C:/Program Files/MPV Player")

/** Downloads what is missing, and stops the build when a file is not the expected one. */
abstract class FetchTools : DefaultTask() {
    /** Where each file comes from. Empty for those that are already there. */
    @get:Input abstract val sources: MapProperty<String, String>
    @get:Input abstract val checksums: MapProperty<String, String>

    @TaskAction
    fun fetch() = checksums.get().forEach { (path, wanted) ->
        val file = File(path)
        val source = sources.get()[path]
        if (!file.exists() && source != null) {
            file.parentFile.mkdirs()
            URI(source).toURL().openStream().use { input -> file.outputStream().use { input.copyTo(it) } }
        }
        val found = MessageDigest.getInstance("SHA-256").digest(file.readBytes()).joinToString("") { "%02x".format(it) }
        check(found == wanted) { "$file is not the expected file. Its SHA-256 is $found." }
    }
}

val fetchTools by tasks.registering(FetchTools::class) {
    sources.put(ytDlpZip.path, "https://github.com/yt-dlp/yt-dlp/releases/download/$ytDlpVersion/yt-dlp_win.zip")
    sources.put(denoZip.path, "https://github.com/denoland/deno/releases/download/v$denoVersion/deno-x86_64-pc-windows-msvc.zip")
    checksums.put(ytDlpZip.path, "838224680e56894d2873fad6441c29a6f52641d96f7ecfd03dd3c799be53a9d7")
    checksums.put(denoZip.path, "a450f28de01bcad49005eb4a1963883e871c19a0a1f642292882e5d079f3482d")
    checksums.put(mpvFolder.resolve("mpv.exe").path, "b35a85247f6fec859d1d8d5db433e36d1a53daddd52d394353658e78ec3c9454")
    checksums.put(mpvFolder.resolve("d3dcompiler_43.dll").path, "4b074a3976399dc735484f5d43d04b519b7bdee8ac719d9ab8ed6bd4e6be0345")
}

val packTools by tasks.registering(Sync::class) {
    dependsOn(fetchTools)
    into(layout.buildDirectory.dir("tools/windows-x64"))
    from(zipTree(denoZip))
    from(zipTree(ytDlpZip)) { into("yt-dlp") }
    from(resources.text.fromString(ytDlpVersion).asFile("UTF-8")) {
        into("yt-dlp")
        rename { "version.txt" }
    }
    from(mpvFolder) {
        include("mpv.exe", "d3dcompiler_43.dll")
        into("mpv")
    }
    from(rootProject.files("LICENSE", "THIRD-PARTY.md"))
    from("splash")
}
tasks.matching { it.name == "prepareAppResources" }.configureEach { dependsOn(packTools) }

compose.desktop {
    application {
        mainClass = "youthoob.desktop.MainKt"
        // The simpler compiler gets the code fast much sooner, which matters more here than the last bit of speed.
        jvmArgs("-Xmx512m", "-XX:TieredStopAtLevel=1")
        // Everything is drawn by Compose, so Java need not prepare its own use of the graphics card.
        jvmArgs("-Dsun.java2d.d3d=false")
        // Java shows this picture before it loads anything else, and takes it away when the window opens.
        jvmArgs("-splash:\$APPDIR/resources/splash.png")
        buildTypes.release {
            proguard.isEnabled = false
            // Runs the app once while packaging and saves its loaded Java classes, so that it opens faster.
            aot.mode = AotMode.AppCdsPrebuild
        }
        nativeDistributions {
            targetFormats(TargetFormat.Exe)
            packageName = "Youthoob"
            packageVersion = "1.4.0"
            description = "Youthoob+"
            vendor = "Youthoob+"
            licenseFile = rootProject.file("LICENSE")
            appResourcesRootDir = layout.buildDirectory.dir("tools")
            windows {
                iconFile = project.file("icons/youthoob.ico")
                // Into the user's own folder, which needs no administrator.
                perUserInstall = true
                menu = true
                shortcut = true
                // Lets a newer version replace an older one. Never change it.
                upgradeUuid = "4c2234a2-56e7-41a0-be83-6968cf89d268"
            }
            modules("java.net.http", "jdk.unsupported", "jdk.httpserver")
        }
    }
}

tasks.test {
    useJUnitPlatform()
    // The classes do not share anything.
    maxParallelForks = 2
}
