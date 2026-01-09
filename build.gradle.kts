/*
 * Build configuration for Code Rabbit for JetBrains plugin.
 *
 * AI Agent Instructions:
 * - This uses IntelliJ Platform Gradle Plugin 2.x (required for 2024.2+)
 * - The plugin targets IntelliJ IDEA Community as the base platform
 * - Git4Idea is included as a bundled plugin dependency for Git integration
 * - Kotlin coroutines are used for async CLI operations
 *
 * Key tasks:
 * - ./gradlew runIde          - Run the plugin in a sandbox IDE
 * - ./gradlew buildPlugin     - Build the plugin distribution
 * - ./gradlew verifyPlugin    - Verify plugin compatibility
 * - ./gradlew test            - Run unit tests
 */

import org.jetbrains.intellij.platform.gradle.TestFrameworkType

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.intellij.platform)
    alias(libs.plugins.changelog)
}

group = providers.gradleProperty("pluginGroup").get()
version = providers.gradleProperty("pluginVersion").get()

// Configure project repositories
repositories {
    mavenCentral()

    // IntelliJ Platform Gradle Plugin repositories
    intellijPlatform {
        defaultRepositories()
    }
}

// Dependencies configuration
dependencies {
    // IntelliJ Platform dependencies
    intellijPlatform {
        // Target IntelliJ IDEA Community Edition
        intellijIdeaCommunity(providers.gradleProperty("platformVersion"))

        // Git4Idea plugin for Git integration (bundled with IDE)
        bundledPlugin("Git4Idea")

        // Plugin development tools
        pluginVerifier()
        zipSigner()

        // Test framework
        testFramework(TestFrameworkType.Platform)
    }

    // Note: Kotlin coroutines are bundled with IntelliJ Platform, no explicit dependency needed

    // Testing dependencies
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.junit.jupiter.api)
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

// Kotlin compiler configuration
kotlin {
    jvmToolchain(17)
}

// IntelliJ Platform plugin configuration
intellijPlatform {
    pluginConfiguration {
        name = providers.gradleProperty("pluginName")
        version = providers.gradleProperty("pluginVersion")

        // Plugin description shown in JetBrains Marketplace
        description = """
            <h2>Code Rabbit for JetBrains</h2>
            <p>AI-powered code reviews directly in your JetBrains IDE, powered by CodeRabbit CLI.</p>

            <h3>Features</h3>
            <ul>
                <li><b>Branch Diff Review</b> - Review changes between your current branch and a base branch (like a PR review)</li>
                <li><b>Uncommitted Changes Review</b> - Review staged and unstaged changes before committing</li>
                <li><b>Self-contained CLI</b> - Plugin manages its own CodeRabbit CLI installation</li>
                <li><b>Cross-platform</b> - Works on macOS, Linux, and Windows (via WSL)</li>
            </ul>

            <h3>Getting Started</h3>
            <ol>
                <li>Install the plugin</li>
                <li>Go to <b>Tools → CodeRabbit → Login</b> to authenticate</li>
                <li>Open a Git repository and use <b>Tools → CodeRabbit → Review Branch Changes</b></li>
            </ol>

            <h3>Requirements</h3>
            <ul>
                <li>Git repository</li>
                <li>CodeRabbit account (free tier available)</li>
                <li>Windows users: WSL (Windows Subsystem for Linux) required</li>
            </ul>
        """.trimIndent()

        // Vendor information
        vendor {
            name = "CodeRabbit"
            email = "support@coderabbit.ai"
            url = "https://coderabbit.ai"
        }

        // IDE version compatibility
        ideaVersion {
            sinceBuild = providers.gradleProperty("pluginSinceBuild")
            untilBuild = providers.gradleProperty("pluginUntilBuild")
        }
    }

    // Plugin signing configuration (for JetBrains Marketplace publishing)
    signing {
        certificateChain = providers.environmentVariable("CERTIFICATE_CHAIN")
        privateKey = providers.environmentVariable("PRIVATE_KEY")
        password = providers.environmentVariable("PRIVATE_KEY_PASSWORD")
    }

    // Publishing configuration
    publishing {
        token = providers.environmentVariable("PUBLISH_TOKEN")
    }

    // Plugin verification configuration
    pluginVerification {
        ides {
            recommended()
        }
    }
}

// Changelog configuration for release notes
changelog {
    groups.empty()
    repositoryUrl = "https://github.com/ericparshall/coderabbit-plugin"
}

// Test configuration
tasks {
    test {
        useJUnitPlatform()
    }

    // Ensure plugin.xml is processed correctly
    patchPluginXml {
        sinceBuild = providers.gradleProperty("pluginSinceBuild")
        untilBuild = providers.gradleProperty("pluginUntilBuild")
    }
}
