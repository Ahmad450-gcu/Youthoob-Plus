plugins {
    kotlin("jvm")
    application
}

dependencies {
    implementation(project(":windows"))
}

application {
    mainClass = "youthoob.prototype.MainKt"
}
