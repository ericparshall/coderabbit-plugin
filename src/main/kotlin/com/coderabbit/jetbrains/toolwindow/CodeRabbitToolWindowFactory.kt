/*
 * CodeRabbitToolWindowFactory - Factory for creating the CodeRabbit tool window.
 *
 * AI Agent Instructions:
 * - Purpose: Create and configure the CodeRabbit tool window
 * - Registered in: plugin.xml as toolWindow extension
 *
 * Implementation Notes:
 * - Tool window appears at the bottom of the IDE
 * - Contains review results panel
 * - Only available when project has Git repository
 */
package com.coderabbit.jetbrains.toolwindow

import com.coderabbit.jetbrains.services.CodeRabbitProjectService
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.Project
import com.intellij.openapi.wm.ToolWindow
import com.intellij.openapi.wm.ToolWindowFactory
import com.intellij.ui.content.ContentFactory

/**
 * Factory for creating the CodeRabbit tool window.
 *
 * AI Agent Note: This factory creates the tool window content when
 * the user first opens it. The window displays review results.
 */
class CodeRabbitToolWindowFactory : ToolWindowFactory, DumbAware {

    override fun createToolWindowContent(project: Project, toolWindow: ToolWindow) {
        val contentFactory = ContentFactory.getInstance()
        val reviewPanel = ReviewResultsPanel(project)

        val content = contentFactory.createContent(
            reviewPanel,
            "Review",
            false
        )

        toolWindow.contentManager.addContent(content)

        // Register for review updates
        val projectService = CodeRabbitProjectService.getInstance(project)
        projectService.addReviewListener(reviewPanel)
    }

    override fun shouldBeAvailable(project: Project): Boolean {
        // Only show tool window for projects with Git repository
        val projectService = CodeRabbitProjectService.getInstance(project)
        return projectService.hasGitRepository()
    }
}
