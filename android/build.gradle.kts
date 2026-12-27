import java.util.Properties

plugins {
    id("com.android.application")
    kotlin("plugin.compose")
}

// The key for releases stays outside the project. local.properties says where: signing=<path of signing.properties>
val signing = rootProject.file("local.properties").takeIf { it.exists() }
    ?.let { file -> Properties().apply { file.inputStream().use(::load) }.getProperty("signing") }?.let(::File)?.takeIf { it.exists() }

android {
    namespace = "youthoob.android"
    compileSdk = 37
    buildToolsVersion = "36.0.0"

    defaultConfig {
        applicationId = "youthoob.android"
        minSdk = 26
        targetSdk = 36
        versionName = providers.gradleProperty("tryVersion").getOrElse("1.3.0")
        // 1.2.3 is 10203. Android only installs an update if this number is higher.
        versionCode = versionName!!.split('.').fold(0) { sum, part -> sum * 100 + part.toInt() }
    }

    if (signing != null) signingConfigs.create("release") {
        val key = Properties().apply { signing.inputStream().use(::load) }
        storeFile = signing.resolveSibling(key.getProperty("file"))
        storePassword = key.getProperty("password")
        keyAlias = key.getProperty("alias")
        keyPassword = key.getProperty("password")
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            // Without the key it can still be tried, but phones do not accept it as an update.
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs["debug"]
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        // The extractor uses newer parts of Java than older phones have.
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    // Also part of the Windows app.
    sourceSets["main"].kotlin.directories += rootProject.file("shared/kotlin").path

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging.resources.excludes += "/META-INF/{AL2.0,LGPL2.1,DEPENDENCIES}"
}

dependencies {
    implementation(project(":core"))
    implementation(platform("androidx.compose:compose-bom:2026.09.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.activity:activity-compose:1.13.1")
    implementation("androidx.core:core-ktx:1.20.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.1")
    implementation("androidx.media3:media3-exoplayer:1.11.2")
    implementation("androidx.media3:media3-exoplayer-hls:1.11.2")
    implementation("androidx.media3:media3-session:1.11.2")
    implementation("androidx.media3:media3-datasource-okhttp:1.11.2")
    implementation("androidx.media3:media3-ui:1.11.2")
    implementation("androidx.media3:media3-transformer:1.11.2")
    implementation("androidx.media3:media3-effect:1.11.2")
    implementation("com.squareup.okhttp3:okhttp:5.5.1")
    implementation("io.coil-kt.coil3:coil-compose:3.6.3")
    implementation("io.coil-kt.coil3:coil-network-okhttp:3.6.3")
    implementation("androidx.compose.material:material-icons-extended:1.7.8")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0")
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs_nio:2.1.5")
    testImplementation(kotlin("test"))
}
