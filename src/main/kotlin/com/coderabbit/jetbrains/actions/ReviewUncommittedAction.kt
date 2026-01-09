/*
 * ReviewUncommittedAction - Action to review uncommitted changes.
 *
 * AI Agent Instructions:
 * - Purpose: Trigger a review of staged and unstaged changes
 * - Dependencies: CodeRabbitProjectService, CodeRabbitApplicationService
 * - Triggered by: Tools menu, keyboard shortcut (Ctrl+Alt+U)
 *
 * Implementation Notes:
 * - Reviews both staged and unstaged changes
 * - Useful for pre-commit reviews
 * - Disabled when no uncommitted changes exist
 */
package com.coderabbit.jetbrains.actions

import com.coderabbit.jetbrains.services.CodeRabbitApplicationService
import com.coderabbit.jetbrains.services.CodeRabbitProjectService
import com.coderabbit.jetbrains.ui.Notifications
import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.ui.Messages

/**
 * Action that triggers an uncommitted changes review.
 *
 * AI Agent Note: This action reviews staged and unstaged changes.
 * Useful for getting feedback before committing.
 *
 * Prerequisites:
 * - Project must have a Git repository
 * - Must have uncommitted changes
 * - CLI must be installed
 * - No review currently in progress
 */
class ReviewUncommittedAction : AnAction(), DumbAware {

    override fun getActionUpdateThread(): ActionUpdateThread {
        return ActionUpdateThread.BGT
    }

    override fun actionPerformed(e: AnActionEvent) {
        val project = e.project ?: return
        val projectService = CodeRabbitProjectService.getInstance(project)
        val appService = CodeRabbitApplicationService.getInstance()

        // Check if CLI is installed
        if (!appService.isCliInstalled()) {
            val install = Messages.showYesNoDialog(
                project,
                "CodeRabbit CLI is not installed. Would you like to install it now?",
                "CLI Required",
                Messages.getQuestionIcon()
            )
            if (install == Messages.YES) {
                Notifications.showInfo(
                    project,
                    "Please install the CLI from Tools → CodeRabbit → Settings"
                )
            }
            return
        }

        // Check for Git repository
        if (!projectService.hasGitRepository()) {
            Notifications.showError(project, "No Git repository found in this project.")
            return
        }

        // Check for uncommitted changes
        if (!projectService.hasUncommittedChanges()) {
            Notifications.showInfo(project, "No uncommitted changes to review.")
            return
        }

        // Check if review already in progress
        if (projectService.isReviewInProgress) {
            Notifications.showWarning(project, "A review is already in progress.")
            return
        }

        // Start the review
        projectService.reviewService.runUncommittedReview()

        Notifications.showInfo(project, "Starting CodeRabbit review of uncommitted changes...")
    }

    override fun update(e: AnActionEvent) {
        val project = e.project
        if (project == null) {
            e.presentation.isEnabled = false
            return
        }

        val projectService = CodeRabbitProjectService.getInstance(project)

        // Disable if no Git repo, no changes, or review in progress
        val hasRepo = projectService.hasGitRepository()
        val inProgress = projectService.isReviewInProgress

        e.presentation.isEnabled = hasRepo && !inProgress

        // Update text
        if (inProgress) {
            e.presentation.text = "Review in Progress..."
        } else {
            e.presentation.text = "Review Uncommitted Changes"
        }
    }
}
