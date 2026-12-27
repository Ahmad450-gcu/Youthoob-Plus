plugins {
    kotlin("jvm")
}

dependencies {
    implementation("com.github.TeamNewPipe:NewPipeExtractor:v0.27.2")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0")
    testImplementation(kotlin("test"))
}

tasks.test {
    useJUnitPlatform()
}
