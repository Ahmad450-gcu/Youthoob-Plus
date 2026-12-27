plugins {
    kotlin("jvm")
}

dependencies {
    implementation("net.java.dev.jna:jna-platform:5.17.0")
    api(project(":core"))
    // Shows web pages with the Edge component that is part of Windows. EPL 2.0 license.
    implementation("org.eclipse.platform:org.eclipse.swt.win32.win32.x86_64:3.136.0") { isTransitive = false }
    testImplementation(kotlin("test"))
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0")
}

tasks.test {
    useJUnitPlatform()
}
