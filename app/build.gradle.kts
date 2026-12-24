import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.compose.compiler)
}

android {
    namespace = "com.jamesashley.agentjones"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.jamesashley.agentjones"
        minSdk = 35
        targetSdk = 35
        versionCode = 5
        versionName = "0.3.1"
        ndk { abiFilters.add("arm64-v8a") }
        // The scene after the credits can write Kevin live with Claude. The key is local.properties' claude.apiKey
        // (git-ignored); without it the session plays from its written bank.
        val localProps = rootProject.file("local.properties").takeIf { it.exists() }?.let { f -> Properties().apply { f.inputStream().use { load(it) } } }
        buildConfigField("String", "CLAUDE_KEY", "\"" + (localProps?.getProperty("claude.apiKey") ?: "") + "\"")
        // Only for a key not scoped to one workspace: the workspace to bill (sent as anthropic-workspace-id).
        buildConfigField("String", "CLAUDE_WORKSPACE", "\"" + (localProps?.getProperty("claude.workspaceId") ?: "") + "\"")
    }

    // The release key lives outside the repo; its path and passwords are in keystore.properties (git-ignored).
    val keyProps = rootProject.file("keystore.properties").takeIf { it.exists() }?.let { f -> Properties().apply { f.inputStream().use { load(it) } } }
    signingConfigs {
        if (keyProps != null) create("release") {
            storeFile = file(keyProps.getProperty("storeFile"))
            storePassword = keyProps.getProperty("storePassword")
            keyAlias = keyProps.getProperty("keyAlias")
            keyPassword = keyProps.getProperty("keyPassword")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            // The release key when keystore.properties is present, else the debug key so a build still installs.
            signingConfig = if (keyProps != null) signingConfigs.getByName("release") else signingConfigs.getByName("debug")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    kotlinOptions {
        jvmTarget = "11"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    androidResources {
        noCompress += listOf("glb", "png", "jpg", "ogg", "wav", "bundle")
    }
    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    implementation(project(":core"))
    implementation(libs.androidx.core.ktx)
    implementation(platform(libs.spatial.bom))
    implementation(libs.spatial.core)
    implementation(libs.spatial.ui.platform)
    implementation(libs.spatial.ui.foundation)
    implementation(libs.spatial.ui.design)
    implementation(libs.spatial.ui.sense)
    implementation(libs.spatial.ui.tracking)
    implementation(libs.androidx.annotation)
    implementation(libs.androidx.appcompat)
    implementation(libs.anthropic.java)
    testImplementation(libs.junit)
}

configurations.all {
    resolutionStrategy {
        exclude("androidx.compose.ui", "ui")
        exclude("androidx.compose.ui", "ui-graphics")
        exclude("androidx.compose.ui", "ui-text")
        exclude("androidx.compose.foundation", "foundation")
    }
}
