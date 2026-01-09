/*
 * CliManager - Central coordinator for CodeRabbit CLI lifecycle.
 *
 * AI Agent Instructions:
 * - Purpose: Coordinate CLI installation, updates, and status checks
 * - Dependencies: CliInstaller, PlatformDetector
 * - Used by: All components that need CLI (ReviewService, AuthService, Actions)
 * - Key methods: ensureInstalled(), checkForUpdates(), getCliPath()
 *
 * Implementation Notes:
 * - This is an application-level service (singleton)
 * - Manages CLI state across all projects
 * - Provides async methods for installation/updates with progress
 *
 * Usage Pattern:
 * 1. Call ensureInstalled() before any CLI operation
 * 2. If not installed, prompts user to install
 * 3. Use getCliPath() to get path for execution
 */
package com.coderabbit.jetbrains.cli

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.service
import com.intellij.openapi.diagnostic.Logger
import com.intellij.openapi.progress.ProgressIndicator
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.nio.file.Path

/**
 * Current status of the CLI installation.
 */
enum class CliStatus {
    /** CLI is not installed */
    NOT_INSTALLED,

    /** CLI is installed and ready to use */
    INSTALLED,

    /** CLI is installed but an update is available */
    UPDATE_AVAILABLE,

    /** Currently installing or updating */
    INSTALLING,

    /** Platform is not supported */
    UNSUPPORTED_PLATFORM,

    /** Installation failed */
    ERROR
}

/**
 * Detailed CLI status information.
 */
data class CliStatusInfo(
    val status: CliStatus,
    val installedVersion: String? = null,
    val latestVersion: String? = null,
    val errorMessage: String? = null,
    val cliPath: Path? = null
)

/**
 * Central manager for CodeRabbit CLI lifecycle.
 *
 * AI Agent Note: This is the main entry point for all CLI-related operations.
 * Always check ensureInstalled() before executing CLI commands.
 *
 * Usage:
 * ```kotlin
 * val cliManager = CliManager.getInstance()
 * if (cliManager.ensureInstalled()) {
 *     val path = cliManager.getCliPath()
 *     // Execute CLI commands
 * }
 * ```
 */
@Service(Service.Level.APP)
class CliManager {

    companion object {
        private val LOG = Logger.getInstance(CliManager::class.java)

        /**
         * Gets the singleton instance of CliManager.
         */
        fun getInstance(): CliManager = ApplicationManager.getApplication().service()
    }

    private val installer = CliInstaller()
    private val installMutex = Mutex()

    @Volatile
    private var currentStatus: CliStatusInfo? = null

    /**
     * Gets the current CLI status.
     *
     * AI Agent Note: Use this for UI display (settings, status bar).
     * For actual operations, use ensureInstalled() instead.
     */
    suspend fun getStatus(): CliStatusInfo {
        // Return cached status if recent
        currentStatus?.let { return it }

        return refreshStatus()
    }

    /**
     * Refreshes the CLI status by checking installation and versions.
     */
    suspend fun refreshStatus(): CliStatusInfo {
        val platform = PlatformDetector.detect()

        // Check platform support
        if (!platform.isSupported()) {
            return CliStatusInfo(
                status = CliStatus.UNSUPPORTED_PLATFORM,
                errorMessage = PlatformDetector.getUnsupportedPlatformMessage()
            ).also { currentStatus = it }
        }

        if (platform.os == PlatformDetector.Os.WINDOWS && !PlatformDetector.isWslAvailable()) {
            return CliStatusInfo(
                status = CliStatus.UNSUPPORTED_PLATFORM,
                errorMessage = PlatformDetector.getUnsupportedPlatformMessage()
            ).also { currentStatus = it }
        }

        // Check if installed
        if (!installer.isInstalled()) {
            return CliStatusInfo(
                status = CliStatus.NOT_INSTALLED
            ).also { currentStatus = it }
        }

        val installedVersion = installer.getInstalledVersion()

        // Check for updates (async, don't block)
        val latestVersion = try {
            installer.getLatestVersion()
        } catch (e: Exception) {
            LOG.warn("Failed to check for CLI updates", e)
            null
        }

        val hasUpdate = latestVersion != null &&
            installedVersion != null &&
            isNewerVersion(latestVersion, installedVersion)

        return CliStatusInfo(
            status = if (hasUpdate) CliStatus.UPDATE_AVAILABLE else CliStatus.INSTALLED,
            installedVersion = installedVersion,
            latestVersion = latestVersion,
            cliPath = CliInstaller.CLI_BINARY_PATH
        ).also { currentStatus = it }
    }

    /**
     * Ensures the CLI is installed, installing it if necessary.
     *
     * AI Agent Note: Call this before any CLI operation.
     * Returns true if CLI is ready to use, false otherwise.
     *
     * @param progressIndicator Optional progress indicator for installation
     * @return true if CLI is installed and ready
     */
    suspend fun ensureInstalled(progressIndicator: ProgressIndicator? = null): Boolean {
        val status = getStatus()

        return when (status.status) {
            CliStatus.INSTALLED, CliStatus.UPDATE_AVAILABLE -> true
            CliStatus.NOT_INSTALLED -> {
                val result = install(progressIndicator)
                result is CliInstaller.InstallResult.Success
            }
            else -> false
        }
    }

    /**
     * Installs the CLI.
     *
     * @param progressIndicator Optional progress indicator
     * @param version Specific version to install, or null for latest
     */
    suspend fun install(
        progressIndicator: ProgressIndicator? = null,
        version: String? = null
    ): CliInstaller.InstallResult = installMutex.withLock {
        currentStatus = currentStatus?.copy(status = CliStatus.INSTALLING)

        val result = installer.install(version, progressIndicator)

        // Update status based on result
        currentStatus = when (result) {
            is CliInstaller.InstallResult.Success -> CliStatusInfo(
                status = CliStatus.INSTALLED,
                installedVersion = result.version,
                cliPath = result.path
            )
            is CliInstaller.InstallResult.Failure -> CliStatusInfo(
                status = CliStatus.ERROR,
                errorMessage = result.error
            )
        }

        result
    }

    /**
     * Updates the CLI to the latest version.
     *
     * @param progressIndicator Optional progress indicator
     */
    suspend fun update(progressIndicator: ProgressIndicator? = null): CliInstaller.InstallResult {
        return install(progressIndicator)
    }

    /**
     * Checks if an update is available.
     */
    suspend fun checkForUpdates(): Boolean {
        val status = refreshStatus()
        return status.status == CliStatus.UPDATE_AVAILABLE
    }

    /**
     * Gets the path to the CLI binary.
     *
     * @return Path to CLI binary, or null if not installed
     */
    fun getCliPath(): Path? {
        return if (installer.isInstalled()) {
            CliInstaller.CLI_BINARY_PATH
        } else {
            null
        }
    }

    /**
     * Checks if the CLI is currently installed.
     */
    fun isInstalled(): Boolean = installer.isInstalled()

    /**
     * Gets the installed version string.
     */
    fun getInstalledVersion(): String? = installer.getInstalledVersion()

    /**
     * Uninstalls the CLI.
     */
    fun uninstall(): Boolean {
        val result = installer.uninstall()
        if (result) {
            currentStatus = CliStatusInfo(status = CliStatus.NOT_INSTALLED)
        }
        return result
    }

    /**
     * Compares two semantic version strings.
     *
     * @return true if v1 is newer than v2
     */
    private fun isNewerVersion(v1: String, v2: String): Boolean {
        val parts1 = v1.split(".").mapNotNull { it.toIntOrNull() }
        val parts2 = v2.split(".").mapNotNull { it.toIntOrNull() }

        for (i in 0 until maxOf(parts1.size, parts2.size)) {
            val p1 = parts1.getOrNull(i) ?: 0
            val p2 = parts2.getOrNull(i) ?: 0
            if (p1 > p2) return true
            if (p1 < p2) return false
        }

        return false
    }
}
