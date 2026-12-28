buildscript {
    dependencies {
        // AGP 9 compiles Kotlin itself; this keeps its Kotlin version equal to the Compose plugin's.
        classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:${libs.versions.kotlin.get()}")
    }
}

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.ksp) apply false
}
