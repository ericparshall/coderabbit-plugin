/*
 * CliExecutor - Executes CodeRabbit CLI commands.
 *
 * AI Agent Instructions:
 * - Purpose: Execute CLI commands with proper process management
 * - Dependencies: CliManager, PlatformDetector
 * - Used by: ReviewService, AuthService
 * - Key methods: execute(), executeWithStreaming()
 *
 * Implementation Notes:
 * - Uses GeneralCommandLine for cross-platform command execution
 * - On Windows, wraps commands for WSL execution
 * - Supports streaming output for long-running operations (reviews)
 * - Handles process cancellation via ProgressIndicator
 *
 * CLI Commands:
 * - coderabbit review --plain --base <branch>    # Branch diff review
 * - coderabbit review --plain --type uncommitted # Uncommitted review
 * - coderabbit auth login                        # Authentication
 * - coderabbit auth logout                       # Logout
 * - coderabbit --version                         # Version check
 */
package com.coderabbit.jetbrains.cli

import com.intellij.execution.configurations.GeneralCommandLine
import com.intellij.execution.process.OSProcessHandler
import com.intellij.execution.process.ProcessAdapter
import com.intellij.execution.process.ProcessEvent
import com.intellij.execution.process.ProcessOutputTypes
import com.intellij.openapi.diagnostic.Logger
import com.intellij.openapi.progress.ProgressIndicator
import com.intellij.openapi.util.Key
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit

/**
 * Result of a CLI command execution.
 */
data class CliResult(
    /** Process exit code (0 = success) */
    val exitCode: Int,

    /** Standard output from the command */
    val stdout: String,

    /** Standard error output */
    val stderr: String,

    /** Whether the command completed successfully */
    val success: Boolean = exitCode == 0,

    /** Whether the command was cancelled */
    val cancelled: Boolean = false,

    /** Whether the command timed out */
    val timedOut: Boolean = false
)

/**
 * Executes CodeRabbit CLI commands with proper process management.
 *
 * AI Agent Note: This class handles all CLI execution including:
 * - Building command lines with proper arguments
 * - WSL wrapping on Windows
 * - Output capture (both streaming and buffered)
 * - Process cancellation and timeout handling
 *
 * Usage:
 * ```kotlin
 * val executor = CliExecutor()
 * val result = executor.execute("review", listOf("--plain", "--base", "main"), workingDir)
 * if (result.success) {
 *     println(result.stdout)
 * }
 * ```
 */
class CliExecutor {

    companion object {
        private val LOG = Logger.getInstance(CliExecutor::class.java)

        /** Default timeout for CLI commands (30 minutes for reviews) */
        const val DEFAULT_TIMEOUT_MS = 30L * 60 * 1000

        /** Short timeout for quick commands like --version */
        const val SHORT_TIMEOUT_MS = 30L * 1000
    }

    private val cliManager = CliManager.getInstance()

    /**
     * Executes a CLI command and returns the result.
     *
     * AI Agent Note: Use this for commands where you need the full output
     * after completion (e.g., reviews, version check).
     *
     * @param command The CLI command (e.g., "review", "auth")
     * @param args Additional arguments for the command
     * @param workingDir Working directory for the command
     * @param timeoutMs Timeout in milliseconds
     * @param progressIndicator Optional progress indicator for cancellation
     * @return CliResult with output and exit code
     */
    suspend fun execute(
        command: String,
        args: List<String> = emptyList(),
        workingDir: File? = null,
        timeoutMs: Long = DEFAULT_TIMEOUT_MS,
        progressIndicator: ProgressIndicator? = null
    ): CliResult = withContext(Dispatchers.IO) {
        val cliPath = cliManager.getCliPath()
            ?: return@withContext CliResult(
                exitCode = -1,
                stdout = "",
                stderr = "CLI not installed",
                success = false
            )

        try {
            val commandLine = buildCommandLine(cliPath.toString(), command, args, workingDir)
            LOG.info("Executing: ${commandLine.commandLineString}")

            val stdout = StringBuilder()
            val stderr = StringBuilder()

            val processHandler = OSProcessHandler(commandLine)

            processHandler.addProcessListener(object : ProcessAdapter() {
                override fun onTextAvailable(event: ProcessEvent, outputType: Key<*>) {
                    when (outputType) {
                        ProcessOutputTypes.STDOUT -> stdout.append(event.text)
                        ProcessOutputTypes.STDERR -> stderr.append(event.text)
                    }
                }
            })

            processHandler.startNotify()

            // Wait for process with timeout and cancellation support
            val startTime = System.currentTimeMillis()
            while (!processHandler.isProcessTerminated) {
                // Check for cancellation
                if (progressIndicator?.isCanceled == true) {
                    processHandler.destroyProcess()
                    return@withContext CliResult(
                        exitCode = -1,
                        stdout = stdout.toString(),
                        stderr = stderr.toString(),
                        cancelled = true
                    )
                }

                // Check for timeout
                if (System.currentTimeMillis() - startTime > timeoutMs) {
                    processHandler.destroyProcess()
                    return@withContext CliResult(
                        exitCode = -1,
                        stdout = stdout.toString(),
                        stderr = "Command timed out after ${timeoutMs / 1000} seconds",
                        timedOut = true
                    )
                }

                Thread.sleep(100)
            }

            val exitCode = processHandler.exitCode ?: -1

            CliResult(
                exitCode = exitCode,
                stdout = stdout.toString(),
                stderr = stderr.toString()
            )

        } catch (e: Exception) {
            LOG.error("CLI execution failed", e)
            CliResult(
                exitCode = -1,
                stdout = "",
                stderr = "Execution failed: ${e.message}"
            )
        }
    }

    /**
     * Executes a CLI command with streaming output.
     *
     * AI Agent Note: Use this for long-running commands where you want
     * to display output as it's produced (e.g., reviews with progress).
     *
     * @param command The CLI command
     * @param args Additional arguments
     * @param workingDir Working directory
     * @param timeoutMs Timeout in milliseconds
     * @param progressIndicator Optional progress indicator
     * @param onOutput Callback for each line of output
     * @return CliResult with final output and exit code
     */
    suspend fun executeWithStreaming(
        command: String,
        args: List<String> = emptyList(),
        workingDir: File? = null,
        timeoutMs: Long = DEFAULT_TIMEOUT_MS,
        progressIndicator: ProgressIndicator? = null,
        onOutput: (String, Boolean) -> Unit // (text, isError)
    ): CliResult = withContext(Dispatchers.IO) {
        val cliPath = cliManager.getCliPath()
            ?: return@withContext CliResult(
                exitCode = -1,
                stdout = "",
                stderr = "CLI not installed",
                success = false
            )

        try {
            val commandLine = buildCommandLine(cliPath.toString(), command, args, workingDir)
            LOG.info("Executing with streaming: ${commandLine.commandLineString}")

            val stdout = StringBuilder()
            val stderr = StringBuilder()

            val processHandler = OSProcessHandler(commandLine)

            processHandler.addProcessListener(object : ProcessAdapter() {
                override fun onTextAvailable(event: ProcessEvent, outputType: Key<*>) {
                    val text = event.text
                    when (outputType) {
                        ProcessOutputTypes.STDOUT -> {
                            stdout.append(text)
                            onOutput(text, false)
                        }
                        ProcessOutputTypes.STDERR -> {
                            stderr.append(text)
                            onOutput(text, true)
                        }
                    }
                }
            })

            processHandler.startNotify()

            // Wait with cancellation support
            val startTime = System.currentTimeMillis()
            while (!processHandler.isProcessTerminated) {
                if (progressIndicator?.isCanceled == true) {
                    processHandler.destroyProcess()
                    return@withContext CliResult(
                        exitCode = -1,
                        stdout = stdout.toString(),
                        stderr = stderr.toString(),
                        cancelled = true
                    )
                }

                if (System.currentTimeMillis() - startTime > timeoutMs) {
                    processHandler.destroyProcess()
                    return@withContext CliResult(
                        exitCode = -1,
                        stdout = stdout.toString(),
                        stderr = "Command timed out",
                        timedOut = true
                    )
                }

                Thread.sleep(100)
            }

            CliResult(
                exitCode = processHandler.exitCode ?: -1,
                stdout = stdout.toString(),
                stderr = stderr.toString()
            )

        } catch (e: Exception) {
            LOG.error("CLI streaming execution failed", e)
            CliResult(
                exitCode = -1,
                stdout = "",
                stderr = "Execution failed: ${e.message}"
            )
        }
    }

    /**
     * Executes a simple command with short timeout (for --version, etc.)
     */
    suspend fun executeSimple(
        command: String,
        args: List<String> = emptyList()
    ): CliResult {
        return execute(command, args, timeoutMs = SHORT_TIMEOUT_MS)
    }

    /**
     * Gets the CLI version.
     */
    suspend fun getVersion(): String? {
        val result = executeSimple("--version", emptyList())
        return if (result.success) {
            result.stdout.trim()
        } else {
            null
        }
    }

    /**
     * Builds a GeneralCommandLine for the CLI command.
     *
     * AI Agent Note: This handles platform-specific command building:
     * - On macOS/Linux: Direct execution of CLI binary
     * - On Windows: Wraps command for WSL execution
     */
    private fun buildCommandLine(
        cliPath: String,
        command: String,
        args: List<String>,
        workingDir: File?
    ): GeneralCommandLine {
        val fullArgs = if (command.isNotEmpty()) {
            listOf(command) + args
        } else {
            args
        }

        return if (PlatformDetector.isWindows()) {
            buildWslCommandLine(cliPath, fullArgs, workingDir)
        } else {
            buildDirectCommandLine(cliPath, fullArgs, workingDir)
        }
    }

    /**
     * Builds a command line for direct execution (macOS/Linux).
     */
    private fun buildDirectCommandLine(
        cliPath: String,
        args: List<String>,
        workingDir: File?
    ): GeneralCommandLine {
        return GeneralCommandLine(cliPath)
            .withParameters(args)
            .withCharset(StandardCharsets.UTF_8)
            .apply {
                workingDir?.let { withWorkDirectory(it) }
            }
    }

    /**
     * Builds a command line for WSL execution (Windows).
     *
     * AI Agent Note: On Windows, we run the CLI through WSL:
     * wsl -e /path/to/coderabbit command args...
     *
     * Paths must be converted to WSL format (/mnt/c/...)
     */
    private fun buildWslCommandLine(
        cliPath: String,
        args: List<String>,
        workingDir: File?
    ): GeneralCommandLine {
        // Convert CLI path to WSL path
        val wslCliPath = PlatformDetector.convertToWslPath(cliPath)

        // Build WSL command
        val wslArgs = mutableListOf("-e", wslCliPath)
        wslArgs.addAll(args.map { arg ->
            // Convert any file paths in arguments to WSL paths
            if (arg.contains(":\\") || arg.startsWith("/")) {
                PlatformDetector.convertToWslPath(arg)
            } else {
                arg
            }
        })

        return GeneralCommandLine("wsl")
            .withParameters(wslArgs)
            .withCharset(StandardCharsets.UTF_8)
            .apply {
                workingDir?.let {
                    // Convert working directory to WSL path
                    val wslWorkDir = PlatformDetector.convertToWslPath(it.absolutePath)
                    withEnvironment("WSLENV", "PWD")
                    withEnvironment("PWD", wslWorkDir)
                }
            }
    }
}
