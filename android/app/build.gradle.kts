import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Google OAuth client (Desktop type) lives in local.properties, which isn't shared.
val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

// Build number, raised by publish.ps1 for each release (the app updates itself to higher ones).
val versionProps = Properties().apply {
    val f = rootProject.file("version.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
val buildNumber = versionProps.getProperty("versionCode", "1").toInt()

android {
    namespace = "com.personal.tunog"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.personal.tunog"
        minSdk = 31
        targetSdk = 35
        versionCode = buildNumber
        versionName = "0.$buildNumber"
        // the map's native code, for real phones and players only: the other kinds are for
        // emulators and would make the app a good deal bigger
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
        buildConfigField("String", "GOOGLE_CLIENT_ID", "\"${localProps.getProperty("google.clientId", "")}\"")
        buildConfigField("String", "GOOGLE_CLIENT_SECRET", "\"${localProps.getProperty("google.clientSecret", "")}\"")
    }

    buildTypes {
        // The everyday build: optimized and much smoother than debug. Signed with the same
        // debug key, so it installs over the debug build and keeps the library, sign-ins and
        // saved songs. Shrunk by R8, with keep rules for NewPipe's JavaScript engine and
        // Kuromoji's dictionary (proguard-rules.pro); names aren't obfuscated, so crash
        // reports stay readable.
        release {
            signingConfig = signingConfigs.getByName("debug")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    packaging {
        // Kuromoji's two jars both ship these
        resources.excludes += listOf("META-INF/CONTRIBUTORS.md", "META-INF/LICENSE.md", "META-INF/NOTICE.md")
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
        freeCompilerArgs += listOf(
            "-opt-in=androidx.media3.common.util.UnstableApi",
            "-opt-in=androidx.compose.material3.ExperimentalMaterial3Api",
            "-opt-in=androidx.compose.foundation.ExperimentalFoundationApi",
        )
    }
}

dependencies {
    val media3 = "1.5.1"
    implementation("androidx.media3:media3-exoplayer:$media3")
    implementation("androidx.media3:media3-exoplayer-hls:$media3")
    implementation("androidx.media3:media3-session:$media3")
    implementation("androidx.media3:media3-datasource:$media3")
    implementation("androidx.media3:media3-database:$media3")

    implementation("androidx.core:core-ktx:1.15.0")
    // Installs the startup/scrolling profiles that Compose and Media3 ship with, even for an
    // APK installed by hand, so Android precompiles those paths instead of interpreting them.
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("androidx.palette:palette-ktx:1.0.0")
    implementation("sh.calvin.reorderable:reorderable:2.4.0")
    // Japanese readings, for romaji titles and romaji search
    implementation("com.atilika.kuromoji:kuromoji-ipadic:0.9.0")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("com.github.TeamNewPipe:NewPipeExtractor:v0.27.1")
    // Driving mode's map. The newest one that this project's Kotlin (2.0) can read: 13.1 and
    // later are made with Kotlin 2.3.
    implementation("org.maplibre.gl:android-sdk:11.13.5")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
