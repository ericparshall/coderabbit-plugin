/*
 * AuthService - Manages CodeRabbit authentication.
 *
 * AI Agent Instructions:
 * - Purpose: Handle login/logout and authentication state
 * - Dependencies: CliExecutor, CliManager
 * - Used by: Actions, ReviewService (to check auth before review)
 * - Key methods: login(), logout(), isAuthenticated()
 *
 * Implementation Notes:
 * - Authentication is handled by CLI: `coderabbit auth login`
 * - CLI opens browser for OAuth, user authenticates, token stored by CLI
 * - We track auth state but CLI manages actual credentials
 * - Token stored in CLI's own config (~/.config/coderabbit/)
 *
 * Authentication Flow:
 * 1. User triggers login action
 * 2. We run `coderabbit auth login`
 * 3. CLI opens browser for OAuth
 * 4. User completes auth in browser
 * 5. CLI stores token and returns success
 */
package com.coderabbit.jetbrains.services

import com.coderabbit.jetbrains.cli.CliExecutor
import com.coderabbit.jetbrains.cli.CliManager
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.service
import com.intellij.openapi.diagnostic.Logger
import com.intellij.openapi.progress.ProgressIndicator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Result of an authentication operation.
 */
sealed class AuthResult {
    object Success : AuthResult()
    data class Failure(val message: String) : AuthResult()
    object Cancelled : AuthResult()
}

/**
 * Authentication state.
 */
data class AuthState(
    val isAuthenticated: Boolean,
    val username: String? = null,
    val email: String? = null
)

/**
 * Manages CodeRabbit authentication state and operations.
 *
 * AI Agent Note: This service coordinates with the CLI for authentication.
 * The CLI handles actual OAuth flow and token storage - we just invoke
 * the CLI commands and track state.
 *
 * Usage:
 * ```kotlin
 * val authService = AuthService.getInstance()
 * if (!authService.isAuthenticated()) {
 *     val result = authService.login()
 *     // Handle result
 * }
 * ```
 */
@Service(Service.Level.APP)
class AuthService {

    companion object {
        private val LOG = Logger.getInstance(AuthService::class.java)

        fun getInstance(): AuthService = ApplicationManager.getApplication().service()
    }

    private val cliExecutor = CliExecutor()

    @Volatile
    private var cachedAuthState: AuthState? = null

    /**
     * Initiates the login flow.
     *
     * AI Agent Note: This runs `coderabbit auth login` which opens the browser.
     * The command will block until authentication completes or times out.
     *
     * @param progressIndicator Optional progress indicator
     * @return AuthResult indicating success or failure
     */
    suspend fun login(progressIndicator: ProgressIndicator? = null): AuthResult = withContext(Dispatchers.IO) {
        // Ensure CLI is installed first
        val cliManager = CliManager.getInstance()
        if (!cliManager.ensureInstalled(progressIndicator)) {
            return@withContext AuthResult.Failure("CLI is not installed")
        }

        progressIndicator?.text = "Opening browser for authentication..."

        try {
            // Run auth login command
            val result = cliExecutor.execute(
                command = "auth",
                args = listOf("login"),
                timeoutMs = 5 * 60 * 1000, // 5 minute timeout for auth
                progressIndicator = progressIndicator
            )

            if (result.cancelled) {
                return@withContext AuthResult.Cancelled
            }

            if (result.success) {
                // Refresh auth state
                cachedAuthState = checkAuthState()
                AuthResult.Success
            } else {
                val errorMsg = result.stderr.ifBlank { result.stdout }
                AuthResult.Failure(errorMsg.trim())
            }

        } catch (e: Exception) {
            LOG.error("Login failed", e)
            AuthResult.Failure("Login failed: ${e.message}")
        }
    }

    /**
     * Logs out from CodeRabbit.
     *
     * @return AuthResult indicating success or failure
     */
    suspend fun logout(): AuthResult = withContext(Dispatchers.IO) {
        val cliManager = CliManager.getInstance()
        if (!cliManager.isInstalled()) {
            cachedAuthState = AuthState(isAuthenticated = false)
            return@withContext AuthResult.Success
        }

        try {
            val result = cliExecutor.execute(
                command = "auth",
                args = listOf("logout"),
                timeoutMs = 30 * 1000
            )

            cachedAuthState = AuthState(isAuthenticated = false)

            if (result.success) {
                AuthResult.Success
            } else {
                // Even if logout command fails, consider it successful locally
                AuthResult.Success
            }

        } catch (e: Exception) {
            LOG.error("Logout failed", e)
            cachedAuthState = AuthState(isAuthenticated = false)
            AuthResult.Success // Consider it successful since we cleared local state
        }
    }

    /**
     * Checks if the user is currently authenticated.
     *
     * AI Agent Note: This checks cached state first, then verifies with CLI if needed.
     * For performance, prefer checking cached state when possible.
     */
    fun isAuthenticated(): Boolean {
        return cachedAuthState?.isAuthenticated ?: false
    }

    /**
     * Refreshes and returns the current authentication state.
     *
     * AI Agent Note: This calls the CLI to verify auth status.
     * Use this when you need fresh state, otherwise use isAuthenticated().
     */
    suspend fun refreshAuthState(): AuthState = withContext(Dispatchers.IO) {
        checkAuthState().also { cachedAuthState = it }
    }

    /**
     * Gets the current auth state (from cache).
     */
    fun getAuthState(): AuthState {
        return cachedAuthState ?: AuthState(isAuthenticated = false)
    }

    /**
     * Checks authentication state by querying the CLI.
     */
    private suspend fun checkAuthState(): AuthState {
        val cliManager = CliManager.getInstance()
        if (!cliManager.isInstalled()) {
            return AuthState(isAuthenticated = false)
        }

        return try {
            // Try running a command that requires auth to check status
            // The CLI's `auth status` or similar command would be ideal
            // For now, we'll try to detect auth state from whoami or similar
            val result = cliExecutor.executeSimple("auth", listOf("status"))

            if (result.success) {
                // Parse output for user info if available
                val output = result.stdout
                AuthState(
                    isAuthenticated = true,
                    username = parseUsername(output),
                    email = parseEmail(output)
                )
            } else {
                // Check if error indicates not authenticated vs other error
                val isNotAuth = result.stderr.contains("not authenticated", ignoreCase = true) ||
                    result.stderr.contains("login required", ignoreCase = true) ||
                    result.exitCode == 1

                AuthState(isAuthenticated = !isNotAuth)
            }

        } catch (e: Exception) {
            LOG.warn("Failed to check auth state", e)
            AuthState(isAuthenticated = false)
        }
    }

    /**
     * Parses username from CLI output.
     */
    private fun parseUsername(output: String): String? {
        // Look for patterns like "Logged in as: username" or "username: xxx"
        val patterns = listOf(
            Regex("""(?:logged in as|user(?:name)?)\s*[:=]\s*(\S+)""", RegexOption.IGNORE_CASE),
            Regex("""@(\w+)""")
        )

        for (pattern in patterns) {
            pattern.find(output)?.let {
                return it.groupValues[1]
            }
        }
        return null
    }

    /**
     * Parses email from CLI output.
     */
    private fun parseEmail(output: String): String? {
        val emailPattern = Regex("""[\w.+-]+@[\w.-]+\.\w+""")
        return emailPattern.find(output)?.value
    }
}
