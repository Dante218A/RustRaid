buildscript {
    dependencies {
        // AGP 9 компилирует Kotlin сам; здесь задаётся версия, общая с плагином Compose.
        classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:${libs.versions.kotlin.get()}")
    }
}
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
}
