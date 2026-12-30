import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.example"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.aistudio.zombiesiege.kxvrqm"
        minSdk = 24
        targetSdk = 36
        versionCode = 1
        versionName = "1.4.2"
    }

    // Supply all four values via environment or untracked ~/.gradle/gradle.properties.
    val releaseStore = providers.gradleProperty("releaseStoreFile").orElse(providers.environmentVariable("ZOMBIE_RELEASE_STORE_FILE"))
    val releaseStorePassword = providers.gradleProperty("releaseStorePassword").orElse(providers.environmentVariable("ZOMBIE_RELEASE_STORE_PASSWORD"))
    val releaseKeyAlias = providers.gradleProperty("releaseKeyAlias").orElse(providers.environmentVariable("ZOMBIE_RELEASE_KEY_ALIAS"))
    val releaseKeyPassword = providers.gradleProperty("releaseKeyPassword").orElse(providers.environmentVariable("ZOMBIE_RELEASE_KEY_PASSWORD"))
    val hasReleaseSigning = listOf(releaseStore, releaseStorePassword, releaseKeyAlias, releaseKeyPassword)
        .all { it.orNull?.isNotBlank() == true }

    signingConfigs {
        if (hasReleaseSigning) {
            create("distribution") {
                storeFile = file(releaseStore.get())
                storePassword = releaseStorePassword.get()
                keyAlias = releaseKeyAlias.get()
                keyPassword = releaseKeyPassword.get()
            }
        }
    }

    buildTypes {
        debug { /* Android Gradle Plugin's standard debug keystore */ }
        release {
            isMinifyEnabled = false
            if (hasReleaseSigning) signingConfig = signingConfigs.getByName("distribution")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_21)
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.coroutines.android)
    testImplementation(libs.junit)
}
