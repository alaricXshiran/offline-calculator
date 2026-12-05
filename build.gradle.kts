// Top-level build file: declares plugins once; the :app module applies them.
// AGP 9 has Kotlin built in, so there is no separate "kotlin-android" plugin.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
}
