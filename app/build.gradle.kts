import groovy.json.JsonSlurper
import java.io.File
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

@Suppress("UNCHECKED_CAST")
fun buildState(): Map<String, Any> {
    val file = rootProject.file("build-state.json")
    if (!file.exists()) return emptyMap()
    return JsonSlurper().parse(file) as Map<String, Any>
}

val state = buildState()
val buildId = (project.findProperty("buildId") as String?)
    ?: (state["buildId"] as String? ?: "000000000")
val versionCodeValue = (project.findProperty("versionCode") as String?)?.toInt()
    ?: ((state["versionCode"] as? Number)?.toInt() ?: 1)
val phase = (project.findProperty("phase") as String?)
    ?: (state["phase"] as String? ?: "Pre-Alpha")
val versionNameValue =
    if (phase == "RTM") (project.findProperty("versionName") as String? ?: "1.0.0")
    else "$phase-$buildId"

val keystorePropertiesFile = providers.environmentVariable("PROMPTLY_KEYSTORE_PROPERTIES")
    .orNull
    ?.let { file(it) }
    ?: file("/workspace/keys/promptly-mobile/keystore.properties")
val keystoreProperties = Properties().apply {
    if (keystorePropertiesFile.exists()) {
        keystorePropertiesFile.inputStream().use { load(it) }
    }
}
val releaseStoreFile = keystoreProperties.getProperty("storeFile")?.let { value ->
    val candidate = File(value)
    if (candidate.isAbsolute) candidate else File(keystorePropertiesFile.parentFile, value)
}
val hasReleaseSigning = keystorePropertiesFile.exists() &&
    releaseStoreFile?.exists() == true &&
    !keystoreProperties.getProperty("storePassword").isNullOrBlank() &&
    !keystoreProperties.getProperty("keyAlias").isNullOrBlank() &&
    !keystoreProperties.getProperty("keyPassword").isNullOrBlank()

android {
    namespace = "bartku.promptly.mobile"
    compileSdk = 37

    defaultConfig {
        applicationId = "bartku.promptly.mobile"
        minSdk = 26
        targetSdk = 36
        versionCode = versionCodeValue
        versionName = versionNameValue

        buildConfigField("String", "BUILD_ID", "\"$buildId\"")
        buildConfigField("String", "PHASE", "\"$phase\"")
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = releaseStoreFile!!
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlin {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }

    sourceSets {
        getByName("debug").assets.srcDir("$projectDir/schemas")
    }

    packaging {
        resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}")
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    implementation(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.pdfbox.android)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons.extended)

    debugImplementation(libs.compose.ui.tooling)
    debugImplementation(libs.compose.ui.test.manifest)

    ksp(libs.androidx.room.compiler)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.test.junit)
    testImplementation(libs.androidx.room.testing)
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

tasks.withType<Test>().configureEach {
    systemProperty(
        "roborazzi.test.record",
        providers.gradleProperty("roborazzi.test.record").orNull ?: "true",
    )
    systemProperty(
        "roborazzi.test.verify",
        providers.gradleProperty("roborazzi.test.verify").orNull ?: "false",
    )
}

val validateReleaseSigning = tasks.register("validateReleaseSigning") {
    doLast {
        if (!hasReleaseSigning) {
            throw GradleException(
                "Release signing is not configured. Set PROMPTLY_KEYSTORE_PROPERTIES or create " +
                    "/workspace/keys/promptly-mobile/keystore.properties with storeFile, " +
                    "storePassword, keyAlias and keyPassword.",
            )
        }
    }
}

tasks.matching { it.name == "assembleRelease" || it.name == "bundleRelease" }.configureEach {
    dependsOn(validateReleaseSigning)
}
