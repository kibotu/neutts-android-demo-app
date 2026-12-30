plugins {
    // AGP 9 has built-in Kotlin: no org.jetbrains.kotlin.android plugin. Declaring the
    // Compose compiler plugin at 2.5.0 aligns the Kotlin Gradle plugin to 2.5.0.
    id("com.android.application") version "9.5.3" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.5.0" apply false
}