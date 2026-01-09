/*
 * PlatformDetector - OS and architecture detection for CodeRabbit CLI.
 *
 * AI Agent Instructions:
 * - Purpose: Detect the current operating system and CPU architecture
 * - Dependencies: None (uses only JVM system properties)
 * - Used by: CliInstaller (to download correct binary), CliExecutor (for WSL wrapping)
 * - Key methods: detect(), isWslAvailable(), convertToWslPath()
 *
 * Implementation Notes:
 * - Maps JVM os.name/os.arch to CodeRabbit CLI platform identifiers
 * - CodeRabbit CLI supports: darwin-x64, darwin-arm64, linux-x64, linux-arm64
 * - Windows requires WSL; we detect WSL availability and use linux-x64 binary
 * - WSL path conversion: C:\Users\... -> /mnt/c/Users/...
 *
 * Platform Mapping:
 * - macOS + Intel     -> darwin-x64
 * - macOS + Apple M1+ -> darwin-arm64
 * - Linux + x86_64    -> linux-x64
 * - Linux + aarch64   -> linux-arm64
 * - Windows           -> linux-x64 (via WSL)
 */
package com.coderabbit.jetbrains.cli

import com.intellij.openapi.diagnostic.Logger
import java.io.File

/**
 * Detects the current platform (OS and architecture) and provides
 * utilities for cross-platform CLI execution.
 */
object PlatformDetector {

    private val LOG = Logger.getInstance(PlatformDetector::class.java)

    /**
     * Operating system types supported by the plugin.
     */
    enum class Os {
        WINDOWS,
        MACOS,
        LINUX,
        UNKNOWN
    }

    /**
     * CPU architectures supported by CodeRabbit CLI.
     */
    enum class Arch {
        X64,
        ARM64,
        UNKNOWN
    }

    /**
     * Represents a detected platform configuration.
     *
     * @property os The detected operating system
     * @property arch The detected CPU architecture
     */
    data class Platform(val os: Os, val arch: Arch) {

        /**
         * Converts the platform to CodeRabbit CLI's platform string format.
         * Used for downloading the correct binary.
         *
         * @return Platform string like "darwin-arm64" or "linux-x64"
         */
        fun toCliPlatformString(): String {
            val osStr = when (os) {
                Os.MACOS -> "darwin"
                Os.LINUX -> "linux"
                Os.WINDOWS -> "linux" // Windows uses Linux binary via WSL
                Os.UNKNOWN -> throw UnsupportedOperationException("Unknown OS not supported")
            }

            val archStr = when (arch) {
                Arch.X64 -> "x64"
                Arch.ARM64 -> "arm64"
                Arch.UNKNOWN -> throw UnsupportedOperationException("Unknown architecture not supported")
            }

            return "$osStr-$archStr"
        }

        /**
         * Checks if this platform is supported by CodeRabbit CLI.
         */
        fun isSupported(): Boolean {
            return os != Os.UNKNOWN && arch != Arch.UNKNOWN
        }
    }

    /**
     * Detects the current platform from JVM system properties.
     *
     * AI Agent Note: This is the main entry point for platform detection.
     * Call this before CLI installation or execution to determine the correct approach.
     *
     * @return The detected Platform configuration
     */
    fun detect(): Platform {
        val os = detectOs()
        val arch = detectArch()

        LOG.info("Detected platform: OS=$os, Arch=$arch")

        return Platform(os, arch)
    }

    /**
     * Detects the operating system from JVM's os.name property.
     */
    private fun detectOs(): Os {
        val osName = System.getProperty("os.name")?.lowercase() ?: return Os.UNKNOWN

        return when {
            osName.contains("mac") || osName.contains("darwin") -> Os.MACOS
            osName.contains("linux") -> Os.LINUX
            osName.contains("windows") -> Os.WINDOWS
            else -> {
                LOG.warn("Unknown OS: $osName")
                Os.UNKNOWN
            }
        }
    }

    /**
     * Detects the CPU architecture from JVM's os.arch property.
     */
    private fun detectArch(): Arch {
        val osArch = System.getProperty("os.arch")?.lowercase() ?: return Arch.UNKNOWN

        return when {
            osArch.contains("amd64") || osArch.contains("x86_64") -> Arch.X64
            osArch.contains("aarch64") || osArch.contains("arm64") -> Arch.ARM64
            else -> {
                LOG.warn("Unknown architecture: $osArch")
                Arch.UNKNOWN
            }
        }
    }

    /**
     * Checks if the current OS is Windows.
     */
    fun isWindows(): Boolean = detectOs() == Os.WINDOWS

    /**
     * Checks if the current OS is macOS.
     */
    fun isMacOs(): Boolean = detectOs() == Os.MACOS

    /**
     * Checks if the current OS is Linux.
     */
    fun isLinux(): Boolean = detectOs() == Os.LINUX

    /**
     * Checks if WSL (Windows Subsystem for Linux) is available on the current system.
     *
     * AI Agent Note: Only call this on Windows. On other OSes, returns false.
     * This checks both that wsl.exe exists and that a distribution is installed.
     *
     * @return true if WSL is available and configured, false otherwise
     */
    fun isWslAvailable(): Boolean {
        if (!isWindows()) return false

        return try {
            // Check if wsl.exe exists
            val wslPath = findWslExecutable()
            if (wslPath == null) {
                LOG.info("WSL executable not found")
                return false
            }

            // Check if a distribution is installed by running 'wsl -l'
            val process = ProcessBuilder(wslPath, "-l")
                .redirectErrorStream(true)
                .start()

            val exitCode = process.waitFor()
            val output = process.inputStream.bufferedReader().readText()

            // Exit code 0 with output indicates WSL is configured
            val available = exitCode == 0 && output.isNotBlank()

            if (!available) {
                LOG.info("WSL not configured. Exit code: $exitCode, Output: $output")
            }

            available
        } catch (e: Exception) {
            LOG.warn("Failed to check WSL availability", e)
            false
        }
    }

    /**
     * Finds the WSL executable path on Windows.
     */
    private fun findWslExecutable(): String? {
        val systemRoot = System.getenv("SystemRoot") ?: "C:\\Windows"
        val wslPath = File(systemRoot, "System32\\wsl.exe")

        return if (wslPath.exists()) wslPath.absolutePath else null
    }

    /**
     * Converts a Windows path to a WSL path.
     *
     * AI Agent Note: Use this when passing file paths to CLI commands on Windows.
     * Windows paths must be converted to WSL format for the CLI to access them.
     *
     * Example: C:\Users\john\project -> /mnt/c/Users/john/project
     *
     * @param windowsPath The Windows-style path to convert
     * @return The equivalent WSL path
     */
    fun convertToWslPath(windowsPath: String): String {
        if (!isWindows()) return windowsPath

        // Handle UNC paths (\\server\share)
        if (windowsPath.startsWith("\\\\")) {
            LOG.warn("UNC paths are not supported in WSL: $windowsPath")
            return windowsPath
        }

        // Convert drive letter paths (C:\... -> /mnt/c/...)
        val driveMatch = Regex("^([A-Za-z]):(.*)$").find(windowsPath)
        if (driveMatch != null) {
            val driveLetter = driveMatch.groupValues[1].lowercase()
            val path = driveMatch.groupValues[2].replace("\\", "/")
            return "/mnt/$driveLetter$path"
        }

        // Already a Unix-style path or relative path
        return windowsPath.replace("\\", "/")
    }

    /**
     * Converts a WSL path back to a Windows path.
     *
     * Example: /mnt/c/Users/john/project -> C:\Users\john\project
     *
     * @param wslPath The WSL-style path to convert
     * @return The equivalent Windows path
     */
    fun convertToWindowsPath(wslPath: String): String {
        if (!isWindows()) return wslPath

        // Convert /mnt/c/... -> C:\...
        val mntMatch = Regex("^/mnt/([a-z])(.*)$").find(wslPath)
        if (mntMatch != null) {
            val driveLetter = mntMatch.groupValues[1].uppercase()
            val path = mntMatch.groupValues[2].replace("/", "\\")
            return "$driveLetter:$path"
        }

        return wslPath
    }

    /**
     * Gets a human-readable description of the current platform.
     * Used for display in settings and error messages.
     */
    fun getPlatformDescription(): String {
        val platform = detect()
        val osName = when (platform.os) {
            Os.MACOS -> "macOS"
            Os.LINUX -> "Linux"
            Os.WINDOWS -> "Windows"
            Os.UNKNOWN -> "Unknown OS"
        }
        val archName = when (platform.arch) {
            Arch.X64 -> "x64"
            Arch.ARM64 -> "ARM64"
            Arch.UNKNOWN -> "Unknown"
        }

        return "$osName ($archName)"
    }

    /**
     * Gets an error message explaining platform requirements.
     * Called when the platform is not supported or WSL is missing on Windows.
     */
    fun getUnsupportedPlatformMessage(): String {
        val platform = detect()

        return when {
            platform.os == Os.WINDOWS && !isWslAvailable() ->
                "CodeRabbit CLI requires Windows Subsystem for Linux (WSL) on Windows.\n" +
                "Please install WSL: https://docs.microsoft.com/en-us/windows/wsl/install"

            !platform.isSupported() ->
                "Your platform (${getPlatformDescription()}) is not supported by CodeRabbit CLI.\n" +
                "Supported platforms: macOS (Intel/Apple Silicon), Linux (x64/ARM64), Windows (via WSL)"

            else -> ""
        }
    }
}
