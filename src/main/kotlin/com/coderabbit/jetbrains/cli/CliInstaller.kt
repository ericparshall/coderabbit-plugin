/*
 * CliInstaller - Downloads and installs the CodeRabbit CLI.
 *
 * AI Agent Instructions:
 * - Purpose: Download and install CodeRabbit CLI to plugin-specific directory
 * - Dependencies: PlatformDetector
 * - Used by: CliManager
 * - Key methods: install(), getLatestVersion()
 *
 * Implementation Notes:
 * - CLI is installed to ~/.coderabbit-jetbrains/cli/ (self-contained)
 * - Downloads from https://cli.coderabbit.ai/install.sh and extracts binary
 * - On Unix, sets executable permissions after extraction
 * - Supports version-specific installation or latest version
 *
 * Installation Directory Structure:
 * ~/.coderabbit-jetbrains/
 * ├── cli/
 * │   ├── coderabbit           # Main binary
 * │   └── version.txt          # Installed version tracker
 * └── config/                   # Future: config storage
 */
package com.coderabbit.jetbrains.cli

import com.intellij.openapi.diagnostic.Logger
import com.intellij.openapi.progress.ProgressIndicator
import com.intellij.util.io.HttpRequests
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.URL
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.nio.file.attribute.PosixFilePermission
import java.util.zip.ZipInputStream

/**
 * Handles downloading and installing the CodeRabbit CLI binary.
 *
 * AI Agent Note: This class manages the self-contained CLI installation.
 * The CLI is installed to a plugin-specific directory to avoid conflicts
 * with any system-wide CodeRabbit installation.
 */
class CliInstaller {

    companion object {
        private val LOG = Logger.getInstance(CliInstaller::class.java)

        /**
         * Base URL for CodeRabbit CLI installation script.
         * The script provides the latest version and download URLs.
         */
        private const val INSTALL_SCRIPT_URL = "https://cli.coderabbit.ai/install.sh"

        /**
         * Base URL for direct binary downloads.
         * Format: https://github.com/coderabbitai/coderabbit-cli/releases/download/v{version}/coderabbit-{platform}.tar.gz
         */
        private const val RELEASES_BASE_URL = "https://github.com/coderabbitai/coderabbit-cli/releases"

        /**
         * Root directory for CodeRabbit plugin data.
         */
        val PLUGIN_DATA_DIR: Path = Paths.get(
            System.getProperty("user.home"),
            ".coderabbit-jetbrains"
        )

        /**
         * Directory where CLI binary is installed.
         */
        val CLI_INSTALL_DIR: Path = PLUGIN_DATA_DIR.resolve("cli")

        /**
         * Path to the CLI binary.
         */
        val CLI_BINARY_PATH: Path = CLI_INSTALL_DIR.resolve(
            if (PlatformDetector.isWindows()) "coderabbit" else "coderabbit"
        )

        /**
         * Path to version tracking file.
         */
        val VERSION_FILE_PATH: Path = CLI_INSTALL_DIR.resolve("version.txt")
    }

    /**
     * Result of an installation attempt.
     */
    sealed class InstallResult {
        data class Success(val version: String, val path: Path) : InstallResult()
        data class Failure(val error: String, val exception: Exception? = null) : InstallResult()
    }

    /**
     * Installs the CodeRabbit CLI to the plugin directory.
     *
     * AI Agent Note: This is the main entry point for CLI installation.
     * Call this when CLI is not installed or needs to be updated.
     *
     * @param version Specific version to install, or null for latest
     * @param progressIndicator Optional progress indicator for UI feedback
     * @return InstallResult indicating success or failure
     */
    suspend fun install(
        version: String? = null,
        progressIndicator: ProgressIndicator? = null
    ): InstallResult = withContext(Dispatchers.IO) {
        try {
            // Check platform support
            val platform = PlatformDetector.detect()
            if (!platform.isSupported()) {
                return@withContext InstallResult.Failure(
                    PlatformDetector.getUnsupportedPlatformMessage()
                )
            }

            if (platform.os == PlatformDetector.Os.WINDOWS && !PlatformDetector.isWslAvailable()) {
                return@withContext InstallResult.Failure(
                    PlatformDetector.getUnsupportedPlatformMessage()
                )
            }

            progressIndicator?.text = "Preparing installation directory..."
            progressIndicator?.fraction = 0.1

            // Create installation directory
            Files.createDirectories(CLI_INSTALL_DIR)

            // Determine version to install
            progressIndicator?.text = "Checking latest version..."
            progressIndicator?.fraction = 0.2
            val targetVersion = version ?: getLatestVersion()

            LOG.info("Installing CodeRabbit CLI version $targetVersion")

            // Download and extract CLI
            progressIndicator?.text = "Downloading CodeRabbit CLI v$targetVersion..."
            progressIndicator?.fraction = 0.3
            downloadAndExtract(targetVersion, platform, progressIndicator)

            // Set executable permissions on Unix
            if (platform.os != PlatformDetector.Os.WINDOWS) {
                progressIndicator?.text = "Setting permissions..."
                progressIndicator?.fraction = 0.9
                setExecutablePermissions(CLI_BINARY_PATH)
            }

            // Write version file
            Files.writeString(VERSION_FILE_PATH, targetVersion)

            progressIndicator?.text = "Installation complete"
            progressIndicator?.fraction = 1.0

            LOG.info("CodeRabbit CLI installed successfully at $CLI_BINARY_PATH")
            InstallResult.Success(targetVersion, CLI_BINARY_PATH)

        } catch (e: Exception) {
            LOG.error("Failed to install CodeRabbit CLI", e)
            InstallResult.Failure("Installation failed: ${e.message}", e)
        }
    }

    /**
     * Gets the latest available version of CodeRabbit CLI.
     *
     * AI Agent Note: This fetches version info from the install script.
     * The script contains the latest version number.
     */
    suspend fun getLatestVersion(): String = withContext(Dispatchers.IO) {
        try {
            // Fetch the install script to extract version
            val scriptContent = HttpRequests.request(INSTALL_SCRIPT_URL)
                .readString()

            // Parse version from script (look for VERSION= or version pattern)
            val versionMatch = Regex("""VERSION=["']?([0-9]+\.[0-9]+\.[0-9]+)["']?""")
                .find(scriptContent)

            versionMatch?.groupValues?.get(1)
                ?: throw Exception("Could not parse version from install script")

        } catch (e: Exception) {
            LOG.warn("Failed to get latest version, using fallback", e)
            // Fallback to a known version if we can't fetch latest
            "1.0.0"
        }
    }

    /**
     * Gets the currently installed version, if any.
     */
    fun getInstalledVersion(): String? {
        return try {
            if (Files.exists(VERSION_FILE_PATH)) {
                Files.readString(VERSION_FILE_PATH).trim()
            } else {
                null
            }
        } catch (e: Exception) {
            LOG.warn("Failed to read installed version", e)
            null
        }
    }

    /**
     * Checks if the CLI is installed.
     */
    fun isInstalled(): Boolean {
        return Files.exists(CLI_BINARY_PATH) && Files.isExecutable(CLI_BINARY_PATH)
    }

    /**
     * Downloads and extracts the CLI binary.
     */
    private suspend fun downloadAndExtract(
        version: String,
        platform: PlatformDetector.Platform,
        progressIndicator: ProgressIndicator?
    ) = withContext(Dispatchers.IO) {
        val platformStr = platform.toCliPlatformString()
        val downloadUrl = "$RELEASES_BASE_URL/download/v$version/coderabbit-$platformStr.tar.gz"

        LOG.info("Downloading from: $downloadUrl")

        // Download to temp file
        val tempFile = Files.createTempFile("coderabbit-cli", ".tar.gz")
        try {
            downloadFile(downloadUrl, tempFile.toFile(), progressIndicator)

            progressIndicator?.text = "Extracting..."
            progressIndicator?.fraction = 0.7

            // Extract tar.gz
            extractTarGz(tempFile.toFile(), CLI_INSTALL_DIR.toFile())

        } finally {
            // Clean up temp file
            Files.deleteIfExists(tempFile)
        }
    }

    /**
     * Downloads a file from URL to destination.
     */
    private fun downloadFile(
        url: String,
        destination: File,
        progressIndicator: ProgressIndicator?
    ) {
        HttpRequests.request(url)
            .saveToFile(destination, progressIndicator)
    }

    /**
     * Extracts a tar.gz archive.
     */
    private fun extractTarGz(archive: File, targetDir: File) {
        // Use ProcessBuilder to run tar command (available on all supported platforms)
        val process = ProcessBuilder("tar", "-xzf", archive.absolutePath, "-C", targetDir.absolutePath)
            .redirectErrorStream(true)
            .start()

        val exitCode = process.waitFor()
        if (exitCode != 0) {
            val output = process.inputStream.bufferedReader().readText()
            throw Exception("Failed to extract archive: $output")
        }
    }

    /**
     * Sets executable permissions on Unix systems.
     */
    private fun setExecutablePermissions(path: Path) {
        try {
            val permissions = Files.getPosixFilePermissions(path).toMutableSet()
            permissions.add(PosixFilePermission.OWNER_EXECUTE)
            permissions.add(PosixFilePermission.GROUP_EXECUTE)
            permissions.add(PosixFilePermission.OTHERS_EXECUTE)
            Files.setPosixFilePermissions(path, permissions)
        } catch (e: UnsupportedOperationException) {
            // Not a POSIX system, try alternative
            path.toFile().setExecutable(true)
        }
    }

    /**
     * Uninstalls the CLI by removing the installation directory.
     */
    fun uninstall(): Boolean {
        return try {
            if (Files.exists(CLI_INSTALL_DIR)) {
                CLI_INSTALL_DIR.toFile().deleteRecursively()
            }
            true
        } catch (e: Exception) {
            LOG.error("Failed to uninstall CLI", e)
            false
        }
    }
}
