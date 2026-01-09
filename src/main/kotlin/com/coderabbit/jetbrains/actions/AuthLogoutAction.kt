/*
 * AuthLogoutAction - Action to logout from CodeRabbit.
 *
 * AI Agent Instructions:
 * - Purpose: Logout from CodeRabbit
 * - Dependencies: AuthService
 * - Triggered by: Tools menu
 *
 * Implementation Notes:
 * - Clears authentication state
 * - Calls CLI logout command
 */
package com.coderabbit.jetbrains.actions

import com.coderabbit.jetbrains.services.AuthResult
import com.coderabbit.jetbrains.services.AuthService
import com.coderabbit.jetbrains.services.CodeRabbitApplicationService
import com.coderabbit.jetbrains.ui.Notifications
import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.ui.Messages
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch

/**
 * Action to logout from CodeRabbit.
 *
 * AI Agent Note: This action clears authentication state.
 * Only visible when user is logged in.
 */
class AuthLogoutAction : AnAction(), DumbAware {

    override fun getActionUpdateThread(): ActionUpdateThread {
        return ActionUpdateThread.BGT
    }

    override fun actionPerformed(e: AnActionEvent) {
        val project = e.project

        // Confirm logout
        val confirm = Messages.showYesNoDialog(
            project,
            "Are you sure you want to logout from CodeRabbit?",
            "Confirm Logout",
            Messages.getQuestionIcon()
        )

        if (confirm != Messages.YES) {
            return
        }

        // Perform logout
        GlobalScope.launch {
            val authService = AuthService.getInstance()
            val result = authService.logout()

            when (result) {
                is AuthResult.Success -> {
                    Notifications.showInfo(project, "Successfully logged out from CodeRabbit.")
                }
                is AuthResult.Failure -> {
                    Notifications.showError(project, "Logout failed: ${result.message}")
                }
                is AuthResult.Cancelled -> {
                    // Shouldn't happen for logout
                }
            }
        }
    }

    override fun update(e: AnActionEvent) {
        val appService = CodeRabbitApplicationService.getInstance()

        // Only show when authenticated
        e.presentation.isVisible = appService.isAuthenticated()
        e.presentation.isEnabled = appService.isAuthenticated()
    }
}
