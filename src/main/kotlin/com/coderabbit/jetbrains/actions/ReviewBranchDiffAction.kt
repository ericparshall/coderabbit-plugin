/*
 * ReviewBranchDiffAction - Action to review branch changes.
 *
 * AI Agent Instructions:
 * - Purpose: Trigger a review of current branch against base branch
 * - Dependencies: CodeRabbitProjectService, CodeRabbitApplicationService
 * - Triggered by: Tools menu, VCS menu, keyboard shortcut (Ctrl+Alt+R)
 *
 * Implementation Notes:
 * - Checks prerequisites before enabling: Git repo, CLI installed
 * - Shows branch selection dialog if multiple options
 * - Runs review as background task
 *
 * Menu locations:
 * - Tools → CodeRabbit → Review Branch Changes
 * - VCS → Review with CodeRabbit
 */
package com.coderabbit.jetbrains.actions

import com.coderabbit.jetbrains.services.CodeRabbitApplicationService
import com.coderabbit.jetbrains.services.CodeRabbitProjectService
import com.coderabbit.jetbrains.settings.CodeRabbitSettingsState
import com.coderabbit.jetbrains.ui.Notifications
import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.ui.Messages

/**
 * Action that triggers a branch diff review.
 *
 * AI Agent Note: This is the primary review action.
 * Reviews all changes between current branch and a base branch (like a PR).
 *
 * Prerequisites:
 * - Project must have a Git repository
 * - CLI must be installed
 * - User should be authenticated (warning if not)
 * - No review currently in progress
 */
class ReviewBranchDiffAction : AnAction(), DumbAware {

    override fun getActionUpdateThread(): ActionUpdateThread {
        return ActionUpdateThread.BGT
    }

    override fun actionPerformed(e: AnActionEvent) {
        val project = e.project ?: return
        val projectService = CodeRabbitProjectService.getInstance(project)
        val appService = CodeRabbitApplicationService.getInstance()
        val settings = CodeRabbitSettingsState.getInstance()

        // Check if CLI is installed
        if (!appService.isCliInstalled()) {
            val install = Messages.showYesNoDialog(
                project,
                "CodeRabbit CLI is not installed. Would you like to install it now?",
                "CLI Required",
                Messages.getQuestionIcon()
            )
            if (install == Messages.YES) {
                // TODO: Trigger CLI installation
                Notifications.showInfo(
                    project,
                    "Please install the CLI from Tools → CodeRabbit → Settings"
                )
            }
            return
        }

        // Check authentication (warn but don't block - CLI may handle it)
        if (!appService.isAuthenticated()) {
            Notifications.showWarning(
                project,
                "You may need to login to CodeRabbit for full review features. Use Tools → CodeRabbit → Login."
            )
        }

        // Check for Git repository
        if (!projectService.hasGitRepository()) {
            Notifications.showError(project, "No Git repository found in this project.")
            return
        }

        // Check if review already in progress
        if (projectService.isReviewInProgress) {
            Notifications.showWarning(project, "A review is already in progress.")
            return
        }

        // Determine base branch
        val baseBranch = settings.state.baseBranch?.takeIf { it.isNotBlank() }
            ?: projectService.getDefaultBaseBranch()

        // Confirm with user if we're not on the default
        val currentBranch = projectService.getCurrentBranch()
        if (currentBranch == baseBranch) {
            Notifications.showWarning(
                project,
                "Current branch ($currentBranch) is the same as base branch. Switch to a feature branch first."
            )
            return
        }

        // Start the review
        projectService.reviewService.runBranchDiffReview(baseBranch)

        Notifications.showInfo(
            project,
            "Starting CodeRabbit review of $currentBranch against $baseBranch..."
        )
    }

    override fun update(e: AnActionEvent) {
        val project = e.project
        if (project == null) {
            e.presentation.isEnabled = false
            return
        }

        val projectService = CodeRabbitProjectService.getInstance(project)

        // Disable if no Git repo or review in progress
        e.presentation.isEnabled = projectService.hasGitRepository() &&
            !projectService.isReviewInProgress

        // Update text to show current state
        if (projectService.isReviewInProgress) {
            e.presentation.text = "Review in Progress..."
        } else {
            e.presentation.text = "Review Branch Changes"
        }
    }
}
