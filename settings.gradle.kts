/*
 * Settings for Code Rabbit for JetBrains plugin project.
 *
 * AI Agent Instructions:
 * - This file configures the Gradle project name and plugin management
 * - The project name "coderabbit-plugin" is used for artifact naming
 * - Plugin versions are managed in gradle/libs.versions.toml
 */

pluginManagement {
    repositories {
        mavenCentral()
        gradlePluginPortal()
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "0.8.0"
}

rootProject.name = "coderabbit-plugin"
