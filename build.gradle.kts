buildscript {
    dependencies {
        // AGP 9 compiles Kotlin through its built-in Kotlin support and resolves
        // the Kotlin Gradle plugin from the build classpath. The project profile
        // pins Kotlin 2.4.21, so request it explicitly instead of accepting the
        // older runtime version bundled with AGP.
        classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:2.4.21")
    }
}

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
}
