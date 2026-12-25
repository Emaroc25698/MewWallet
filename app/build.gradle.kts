import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

// keystore.properties is created by you (see README) and must never be committed.
val releaseKeys = Properties().apply { rootProject.file("keystore.properties").takeIf { it.exists() }?.inputStream()?.use(::load) }

android {
    namespace = "com.mewwallet.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.mewwallet.app"
        minSdk = 26
        targetSdk = 36
        versionCode = (findProperty("mew.versionCode") as String?)?.toInt() ?: 4
        versionName = "1.3.0"
        buildConfigField("String", "UPDATE_URL", "\"${findProperty("mew.updateUrl") ?: "https://raw.githubusercontent.com/Emaroc25698/MewWallet-app/main/latest.json"}\"")
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        ndk { abiFilters += ((findProperty("mew.abi") as String?) ?: "arm64-v8a,armeabi-v7a,x86_64").split(",") }
    }

    signingConfigs {
        // A fixed test key lets a newer debug APK install over an older one and keep the data.
        // It is never committed: CI restores it from a secret. Without it, Android's usual debug key is used.
        val testKey = rootProject.file("keystore/mewwallet-debug.p12")
        if (testKey.exists()) getByName("debug") {
            storeFile = testKey
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        if (releaseKeys.isNotEmpty()) create("release") {
            storeFile = rootProject.file(releaseKeys.getProperty("storeFile"))
            storePassword = releaseKeys.getProperty("storePassword")
            keyAlias = releaseKeys.getProperty("keyAlias")
            keyPassword = releaseKeys.getProperty("keyPassword")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true; buildConfig = true }
    packaging { resources.excludes += listOf("META-INF/{AL2.0,LGPL2.1}", "META-INF/DEPENDENCIES", "META-INF/LICENSE*", "META-INF/NOTICE*") }
    lint {
        abortOnError = true
        // Version hints are not defects; versions are pinned on purpose.
        disable += listOf("GradleDependency", "NewerVersionAvailable", "AndroidGradlePluginVersion", "OldTargetApi")
    }
    sourceSets["androidTest"].assets.srcDir("$projectDir/schemas")
}

kotlin { compilerOptions { jvmTarget.set(JvmTarget.JVM_17) } }
ksp { arg("room.schemaLocation", "$projectDir/schemas") }

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.activity.compose)
    implementation(libs.appcompat) // theme needed by BiometricPrompt on Android 8
    implementation(libs.core.ktx)
    implementation(libs.core.splashscreen)
    implementation(libs.fragment)
    implementation(libs.lifecycle.runtime)
    implementation(libs.lifecycle.viewmodel)
    implementation(libs.navigation)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation(libs.datastore)
    implementation(libs.work)
    implementation(libs.biometric)
    implementation(libs.camera.camera2)
    implementation(libs.camera.lifecycle)
    implementation(libs.camera.view)
    implementation(libs.coroutines)
    implementation(libs.sqlcipher)
    implementation(libs.tesseract)
    implementation(libs.zxing)
    implementation(libs.pdfbox)
    debugImplementation(libs.compose.tooling)

    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.test)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.runner)
    debugImplementation(libs.compose.test.manifest)
}
