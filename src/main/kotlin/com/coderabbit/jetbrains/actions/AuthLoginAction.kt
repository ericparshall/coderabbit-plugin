/*
 * AuthLoginAction - Action to login to CodeRabbit.
 *
 * AI Agent Instructions:
 * - Purpose: Initiate CodeRabbit authentication flow
 * - Dependencies: AuthService, CliManager
 * - Triggered by: Tools menu
 *
 * Implementation Notes:
 * - Opens browser for OAuth authentication
 * - CLI handles actual auth flow
 * - Updates UI state on success/failure
 */
package com.coderabbit.jetbrains.actions

import com.coderabbit.jetbrains.services.AuthResult
import com.coderabbit.jetbrains.services.AuthService
import com.coderabbit.jetbrains.services.CodeRabbitApplicationService
import com.coderabbit.jetbrains.ui.Notifications
import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.progress.ProgressIndicator
import com.intellij.openapi.progress.ProgressManager
import com.intellij.openapi.progress.Task
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.ui.Messages
import kotlinx.coroutines.runBlocking

/**
 * Action to login to CodeRabbit.
 *
 * AI Agent Note: This action triggers the CLI's auth login command
 * which opens a browser for OAuth authentication.
 */
class AuthLoginAction : AnAction(), DumbAware {

    override fun getActionUpdateThread(): ActionUpdateThread {
        return ActionUpdateThread.BGT
    }

    override fun actionPerformed(e: AnActionEvent) {
        val project = e.project
        val appService = CodeRabbitApplicationService.getInstance()

        // Check if CLI is installed first
        if (!appService.isCliInstalled()) {
            Messages.showWarningDialog(
                project,
                "CodeRabbit CLI must be installed before logging in.\nPlease install it from Tools → CodeRabbit → Settings.",
                "CLI Required"
            )
            return
        }

        // Check if already authenticated
        if (appService.isAuthenticated()) {
            val proceed = Messages.showYesNoDialog(
                project,
                "You are already logged in. Do you want to re-authenticate?",
                "Already Logged In",
                Messages.getQuestionIcon()
            )
            if (proceed != Messages.YES) {
                return
            }
        }

        // Run login in background
        ProgressManager.getInstance().run(object : Task.Backgroundable(
            project,
            "Logging in to CodeRabbit",
            true
        ) {
            override fun run(indicator: ProgressIndicator) {
                indicator.text = "Opening browser for authentication..."
                indicator.isIndeterminate = true

                val authService = AuthService.getInstance()
                val result = runBlocking {
                    authService.login(indicator)
                }

                when (result) {
                    is AuthResult.Success -> {
                        Notifications.showInfo(project, "Successfully logged in to CodeRabbit!")
                    }
                    is AuthResult.Failure -> {
                        Notifications.showError(project, "Login failed: ${result.message}")
                    }
                    is AuthResult.Cancelled -> {
                        Notifications.showInfo(project, "Login cancelled.")
                    }
                }
            }
        })
    }

    override fun update(e: AnActionEvent) {
        val appService = CodeRabbitApplicationService.getInstance()

        // Show different text based on auth state
        if (appService.isAuthenticated()) {
            e.presentation.text = "Re-authenticate"
            e.presentation.description = "Re-authenticate with CodeRabbit"
        } else {
            e.presentation.text = "Login"
            e.presentation.description = "Login to CodeRabbit"
        }
    }
}
