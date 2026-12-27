import org.jetbrains.compose.desktop.application.dsl.AotMode
import java.util.Properties

plugins {
    kotlin("jvm")
    kotlin("plugin.compose")
    id("org.jetbrains.compose")
}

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

// Paths to tools on this computer. See local.properties, which is not shared.
val local = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.reader()?.use(::load)
}

compose.desktop {
    application {
        mainClass = "youthoob.desktop.MainKt"
        // The simpler compiler gets the code fast much sooner, which matters more here than the last bit of speed.
        jvmArgs("-Xmx512m", "-XX:TieredStopAtLevel=1")
        for (tool in listOf("mpv", "ytdlp")) {
            local.getProperty("youthoob.$tool")?.let { jvmArgs("-Dyouthoob.$tool=$it") }
        }
        buildTypes.release {
            proguard.isEnabled = false
            // Runs the app once while packaging and saves its loaded Java classes, so that it opens faster.
            aot.mode = AotMode.AppCdsPrebuild
        }
        nativeDistributions {
            packageName = "Youthoob"
            packageVersion = "1.0.0"
            windows { iconFile = project.file("icons/youthoob.ico") }
            modules("java.net.http", "jdk.unsupported", "jdk.httpserver")
        }
    }
}

tasks.test {
    useJUnitPlatform()
}
