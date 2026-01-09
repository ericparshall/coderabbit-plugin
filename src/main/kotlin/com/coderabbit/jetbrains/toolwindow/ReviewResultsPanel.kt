/*
 * ReviewResultsPanel - Main panel for displaying review results.
 *
 * AI Agent Instructions:
 * - Purpose: Display code review results in the tool window
 * - Dependencies: ReviewResult model, CodeRabbitProjectService
 *
 * Implementation Notes:
 * - Uses JBSplitter for tree/detail split view
 * - Shows progress indicator during reviews
 * - Updates automatically when review completes
 *
 * Layout:
 * ┌─────────────────────────────────────┐
 * │ Toolbar (actions)                   │
 * ├─────────────────┬───────────────────┤
 * │ Issues Tree     │ Issue Details     │
 * │ - File 1        │ Title: ...        │
 * │   - Issue 1     │ Description: ...  │
 * │   - Issue 2     │ Suggestion: ...   │
 * │ - File 2        │                   │
 * │   - Issue 3     │                   │
 * ├─────────────────┴───────────────────┤
 * │ Status bar (stats, timing)          │
 * └─────────────────────────────────────┘
 */
package com.coderabbit.jetbrains.toolwindow

import com.coderabbit.jetbrains.model.ReviewIssue
import com.coderabbit.jetbrains.model.ReviewResult
import com.coderabbit.jetbrains.services.CodeRabbitProjectService
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.SimpleToolWindowPanel
import com.intellij.ui.JBSplitter
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBScrollPane
import com.intellij.ui.treeStructure.Tree
import java.awt.BorderLayout
import java.awt.Font
import javax.swing.*
import javax.swing.tree.DefaultMutableTreeNode
import javax.swing.tree.DefaultTreeModel

/**
 * Panel for displaying review results in the tool window.
 *
 * AI Agent Note: This panel implements CodeRabbitProjectService.ReviewStateListener
 * to automatically update when reviews complete.
 */
class ReviewResultsPanel(
    private val project: Project
) : SimpleToolWindowPanel(true, true), CodeRabbitProjectService.ReviewStateListener {

    private val issuesTree: Tree
    private val treeModel: DefaultTreeModel
    private val rootNode: DefaultMutableTreeNode

    private val detailPanel: JPanel
    private val detailTitle: JBLabel
    private val detailDescription: JTextArea
    private val detailSuggestion: JTextArea

    private val statusLabel: JBLabel
    private val progressPanel: JPanel

    init {
        // Initialize tree
        rootNode = DefaultMutableTreeNode("Review Results")
        treeModel = DefaultTreeModel(rootNode)
        issuesTree = Tree(treeModel)
        issuesTree.isRootVisible = false
        issuesTree.showsRootHandles = true

        // Initialize detail panel
        detailPanel = JPanel(BorderLayout(10, 10))
        detailTitle = JBLabel("Select an issue to view details")
        detailTitle.font = detailTitle.font.deriveFont(Font.BOLD, 14f)
        detailDescription = JTextArea()
        detailDescription.lineWrap = true
        detailDescription.wrapStyleWord = true
        detailDescription.isEditable = false
        detailSuggestion = JTextArea()
        detailSuggestion.lineWrap = true
        detailSuggestion.wrapStyleWord = true
        detailSuggestion.isEditable = false

        val detailContent = JPanel()
        detailContent.layout = BoxLayout(detailContent, BoxLayout.Y_AXIS)
        detailContent.add(detailTitle)
        detailContent.add(Box.createVerticalStrut(10))
        detailContent.add(JBLabel("Description:"))
        detailContent.add(JBScrollPane(detailDescription).apply {
            preferredSize = java.awt.Dimension(200, 100)
        })
        detailContent.add(Box.createVerticalStrut(10))
        detailContent.add(JBLabel("Suggestion:"))
        detailContent.add(JBScrollPane(detailSuggestion).apply {
            preferredSize = java.awt.Dimension(200, 100)
        })

        detailPanel.add(detailContent, BorderLayout.CENTER)

        // Status bar
        statusLabel = JBLabel("No review results")
        progressPanel = JPanel(BorderLayout())
        progressPanel.add(statusLabel, BorderLayout.WEST)

        // Main layout with splitter
        val splitter = JBSplitter(false, 0.4f)
        splitter.firstComponent = JBScrollPane(issuesTree)
        splitter.secondComponent = JBScrollPane(detailPanel)

        setContent(splitter)

        // Add status panel at bottom
        add(progressPanel, BorderLayout.SOUTH)

        // Tree selection listener
        issuesTree.addTreeSelectionListener { e ->
            val node = e.path?.lastPathComponent as? DefaultMutableTreeNode
            val userObject = node?.userObject
            if (userObject is ReviewIssue) {
                showIssueDetails(userObject)
            }
        }

        // Show initial state
        showEmptyState()
    }

    /**
     * Called when a review starts.
     */
    override fun onReviewStarted() {
        SwingUtilities.invokeLater {
            statusLabel.text = "Review in progress..."
            rootNode.removeAllChildren()
            treeModel.reload()
            showEmptyState()
        }
    }

    /**
     * Called when a review completes successfully.
     */
    override fun onReviewCompleted(result: ReviewResult) {
        SwingUtilities.invokeLater {
            displayResults(result)
        }
    }

    /**
     * Called when a review fails.
     */
    override fun onReviewFailed(error: String) {
        SwingUtilities.invokeLater {
            statusLabel.text = "Review failed: $error"
            showErrorState(error)
        }
    }

    /**
     * Called when a review is cancelled.
     */
    override fun onReviewCancelled() {
        SwingUtilities.invokeLater {
            statusLabel.text = "Review cancelled"
        }
    }

    /**
     * Displays the review results in the tree.
     */
    private fun displayResults(result: ReviewResult) {
        rootNode.removeAllChildren()

        if (result.issues.isEmpty()) {
            statusLabel.text = "No issues found (${result.durationSeconds}s)"
            val noIssuesNode = DefaultMutableTreeNode("No issues found - great job!")
            rootNode.add(noIssuesNode)
        } else {
            statusLabel.text = "${result.statistics.totalIssues} issues (${result.durationSeconds}s)"

            // Group issues by file
            val issuesByFile = result.issues.groupBy { it.filePath ?: "General" }

            for ((file, issues) in issuesByFile) {
                val fileNode = DefaultMutableTreeNode(file)
                for (issue in issues) {
                    val issueNode = DefaultMutableTreeNode(issue)
                    fileNode.add(issueNode)
                }
                rootNode.add(fileNode)
            }
        }

        treeModel.reload()

        // Expand all nodes
        for (i in 0 until issuesTree.rowCount) {
            issuesTree.expandRow(i)
        }
    }

    /**
     * Shows details for a selected issue.
     */
    private fun showIssueDetails(issue: ReviewIssue) {
        detailTitle.text = "[${issue.severity}] ${issue.title}"
        detailDescription.text = issue.description
        detailSuggestion.text = issue.suggestion ?: "No specific suggestion provided."
    }

    /**
     * Shows the empty state when no review has been run.
     */
    private fun showEmptyState() {
        detailTitle.text = "No review results yet"
        detailDescription.text = "Run a review using:\n" +
            "• Tools → CodeRabbit → Review Branch Changes\n" +
            "• Tools → CodeRabbit → Review Uncommitted Changes\n\n" +
            "Or use keyboard shortcuts:\n" +
            "• Ctrl+Alt+R for branch review\n" +
            "• Ctrl+Alt+U for uncommitted changes"
        detailSuggestion.text = ""
    }

    /**
     * Shows error state when review fails.
     */
    private fun showErrorState(error: String) {
        detailTitle.text = "Review Failed"
        detailDescription.text = error
        detailSuggestion.text = "Please check the error message and try again.\n\n" +
            "Common issues:\n" +
            "• Network connectivity problems\n" +
            "• Authentication expired (try re-logging in)\n" +
            "• CLI not installed properly"
    }
}
