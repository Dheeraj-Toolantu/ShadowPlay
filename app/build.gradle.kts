import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Play Store upload key. Kept out of git: create keystore.properties (see docs/play-store/README.md)
// next to settings.gradle.kts. Without it, release builds are left unsigned so they can be signed
// separately with jarsigner.
val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

android {
    namespace = "com.glassbreaker"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.glassbreaker.game"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"
    }

    signingConfigs {
        if (keystoreProps.containsKey("storeFile")) {
            create("upload") {
                storeFile = rootProject.file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.findByName("upload")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
}

tasks.withType<Test>().configureEach {
    maxHeapSize = "3g"
    systemProperty("screenshots.dir", rootProject.file("docs/screenshots").absolutePath)
    // Screenshot rendering is slow; run it only when asked: ./gradlew testDebugUnitTest -Pscreenshots
    if (!project.hasProperty("screenshots")) exclude("**/ScreenshotTest*")
    // Optional: use a pre-downloaded Robolectric android-all jar (-ProbolectricDir=/path).
    project.findProperty("robolectricDir")?.let {
        systemProperty("robolectric.offline", "true")
        systemProperty("robolectric.dependency.dir", it.toString())
        systemProperty("robolectric.nativeruntime.fontdir", "$it/fonts/")
    }
    testLogging {
        showStandardStreams = true
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}
