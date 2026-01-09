/*
 * CodeRabbitApplicationService - Application-level service for global state.
 *
 * AI Agent Instructions:
 * - Purpose: Coordinate global state across all open projects
 * - Dependencies: CliManager, AuthService
 * - Used by: Actions, Startup activities
 * - Key methods: isReady(), ensureReady()
 *
 * Implementation Notes:
 * - Application-level service: single instance for entire IDE
 * - Provides convenient access to CLI and Auth state
 * - Coordinates initialization on IDE startup
 *
 * Service Levels:
 * - APP: Single instance for IDE (this service)
 * - PROJECT: One instance per open project (CodeRabbitProjectService)
 */
package com.coderabbit.jetbrains.services

import com.coderabbit.jetbrains.cli.CliManager
import com.coderabbit.jetbrains.cli.CliStatus
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.service
import com.intellij.openapi.diagnostic.Logger
import com.intellij.openapi.progress.ProgressIndicator

/**
 * Readiness state of the CodeRabbit plugin.
 */
data class ReadinessState(
    /** Whether the CLI is installed and ready */
    val cliReady: Boolean,

    /** Whether the user is authenticated */
    val authenticated: Boolean,

    /** Error message if not ready */
    val errorMessage: String? = null
) {
    /** Whether the plugin is fully ready for reviews */
    val isReady: Boolean get() = cliReady && authenticated
}

/**
 * Application-level service for managing global CodeRabbit state.
 *
 * AI Agent Note: This service provides convenient access to plugin
 * readiness state. Use isReady() before attempting reviews.
 *
 * Usage:
 * ```kotlin
 * val appService = CodeRabbitApplicationService.getInstance()
 * if (appService.isReady()) {
 *     // Proceed with review
 * } else {
 *     // Prompt user to setup
 * }
 * ```
 */
@Service(Service.Level.APP)
class CodeRabbitApplicationService {

    companion object {
        private val LOG = Logger.getInstance(CodeRabbitApplicationService::class.java)

        fun getInstance(): CodeRabbitApplicationService =
            ApplicationManager.getApplication().service()
    }

    /**
     * Gets the CLI manager instance.
     */
    val cliManager: CliManager get() = CliManager.getInstance()

    /**
     * Gets the auth service instance.
     */
    val authService: AuthService get() = AuthService.getInstance()

    /**
     * Checks if the plugin is ready for reviews.
     *
     * AI Agent Note: This is a quick check using cached state.
     * For accurate state, use getReadinessState().
     */
    fun isReady(): Boolean {
        return cliManager.isInstalled() && authService.isAuthenticated()
    }

    /**
     * Checks if the CLI is installed.
     */
    fun isCliInstalled(): Boolean = cliManager.isInstalled()

    /**
     * Checks if the user is authenticated.
     */
    fun isAuthenticated(): Boolean = authService.isAuthenticated()

    /**
     * Gets detailed readiness state.
     */
    suspend fun getReadinessState(): ReadinessState {
        val cliStatus = cliManager.getStatus()
        val authState = authService.refreshAuthState()

        val cliReady = cliStatus.status == CliStatus.INSTALLED ||
            cliStatus.status == CliStatus.UPDATE_AVAILABLE

        return ReadinessState(
            cliReady = cliReady,
            authenticated = authState.isAuthenticated,
            errorMessage = cliStatus.errorMessage
        )
    }

    /**
     * Ensures the plugin is ready, setting up if necessary.
     *
     * AI Agent Note: Use this before reviews to ensure CLI is installed.
     * Does NOT handle authentication - that requires user interaction.
     *
     * @param progressIndicator Optional progress indicator
     * @return true if CLI is installed (auth may still be needed)
     */
    suspend fun ensureCliReady(progressIndicator: ProgressIndicator? = null): Boolean {
        return cliManager.ensureInstalled(progressIndicator)
    }

    /**
     * Gets the installed CLI version.
     */
    fun getCliVersion(): String? = cliManager.getInstalledVersion()

    /**
     * Checks if a CLI update is available.
     */
    suspend fun hasCliUpdate(): Boolean = cliManager.checkForUpdates()
}
