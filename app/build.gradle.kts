import java.net.URI

buildscript {
    if (project.file("google-services.json").isFile) {
        repositories {
            google()
            mavenCentral()
        }
        dependencies {
            classpath("com.google.gms:google-services:4.6.0")
        }
    }
}

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.google.android.libraries.mapsplatform.secrets.gradle.plugin)
}

val firebaseConfigured = file("google-services.json").isFile
if (firebaseConfigured) apply(plugin = "com.google.gms.google-services")

val configuredApiUrl = providers.gradleProperty("VIET_HANH_API_URL").orNull?.trim()?.trimEnd('/')?.takeIf { it.isNotEmpty() }
val debugApiUrl = configuredApiUrl ?: "http://10.0.2.2:8080"
val releaseApiUrl = providers.gradleProperty("VIET_HANH_RELEASE_API_URL").orNull?.trim()?.trimEnd('/')
    ?: configuredApiUrl?.takeIf { it.startsWith("https://", ignoreCase = true) }
    ?: ""
if (releaseApiUrl.isNotEmpty()) {
    val endpoint = URI(releaseApiUrl)
    require(endpoint.scheme.equals("https", ignoreCase = true) && endpoint.host != null
            && endpoint.userInfo == null && endpoint.query == null && endpoint.fragment == null) {
        "VIET_HANH_RELEASE_API_URL phải là địa chỉ HTTPS của máy chủ."
    }
}
val releaseStore = providers.environmentVariable("VIET_HANH_RELEASE_STORE_FILE").orNull

secrets {
    propertiesFileName = "secrets.properties"
    defaultPropertiesFileName = "local.defaults.properties"
    ignoreList.addAll(listOf("GEMINI_.*", "GOOGLE_.*", "APPLE_.*", "SMTP_.*", "AUTH_.*", "VIET_HANH_.*"))
}

android {
    namespace = "com.example.projectcuoikiltdd"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.example.projectcuoikiltdd"
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    if (!releaseStore.isNullOrBlank()) {
        signingConfigs.create("viethanhRelease") {
            storeFile = rootProject.file(releaseStore)
            storePassword = providers.environmentVariable("VIET_HANH_RELEASE_STORE_PASSWORD").get()
            keyAlias = providers.environmentVariable("VIET_HANH_RELEASE_KEY_ALIAS").get()
            keyPassword = providers.environmentVariable("VIET_HANH_RELEASE_KEY_PASSWORD").get()
        }
    }
    buildTypes {
        debug {
            buildConfigField("String", "API_BASE_URL", "\"$debugApiUrl\"")
        }
        release {
            buildConfigField("String", "API_BASE_URL", "\"$releaseApiUrl\"")
            signingConfig = signingConfigs.findByName("viethanhRelease")
            optimization {
                enable = false
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        viewBinding = true
        buildConfig = true
    }
    sourceSets.getByName("main").java.srcDir(
        if (firebaseConfigured) "src/firebase/java" else "src/noFirebase/java"
    )
    if (firebaseConfigured) sourceSets.getByName("androidTest").java.srcDir("src/firebaseAndroidTest/java")
}

dependencies {
    if (firebaseConfigured) {
        implementation(platform("com.google.firebase:firebase-bom:35.2.0"))
        implementation("com.google.firebase:firebase-auth")
        implementation("com.google.firebase:firebase-firestore")
    }
    implementation(libs.activity.ktx)
    implementation(libs.appcompat)
    implementation(libs.constraintlayout)
    implementation(libs.material)
    implementation(libs.play.services.maps)
    implementation(libs.room.common)

    // Room Database
    implementation(libs.room.runtime)
    annotationProcessor(libs.room.compiler)
    implementation(libs.room.guava)

    // LiveData & ViewModel
    implementation(libs.lifecycle.livedata)
    implementation(libs.lifecycle.viewmodel)

    testImplementation(libs.junit)
    androidTestImplementation(libs.espresso.core)
    androidTestImplementation(libs.ext.junit)
}
