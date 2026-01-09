/*
 * ReviewService - Orchestrates code review operations.
 *
 * AI Agent Instructions:
 * - Purpose: Execute and manage code reviews using CodeRabbit CLI
 * - Dependencies: CliExecutor, GitService, CodeRabbitProjectService
 * - Used by: Review actions, Tool window
 * - Key methods: reviewBranchDiff(), reviewUncommitted()
 *
 * Implementation Notes:
 * - Reviews run as background tasks to avoid blocking UI
 * - Output is parsed from CLI --plain format
 * - Results are stored in CodeRabbitProjectService
 * - Supports cancellation and progress reporting
 *
 * CLI Commands:
 * - Branch diff: coderabbit review --plain --base <branch>
 * - Uncommitted: coderabbit review --plain --type uncommitted
 *
 * Review Duration:
 * - Reviews typically take 7-30+ minutes depending on change size
 * - Progress indicator shows elapsed time
 */
package com.coderabbit.jetbrains.services

import com.coderabbit.jetbrains.cli.CliExecutor
import com.coderabbit.jetbrains.cli.CliManager
import com.coderabbit.jetbrains.model.*
import com.intellij.openapi.diagnostic.Logger
import com.intellij.openapi.progress.ProgressIndicator
import com.intellij.openapi.progress.ProgressManager
import com.intellij.openapi.progress.Task
import com.intellij.openapi.project.Project
import kotlinx.coroutines.runBlocking
import java.time.Instant
import java.util.UUID

/**
 * Service for executing and managing code reviews.
 *
 * AI Agent Note: This is the core service for running reviews.
 * Reviews are long-running operations (7-30+ minutes) and must
 * run in background with proper progress indication.
 *
 * Usage:
 * ```kotlin
 * val reviewService = ReviewService(project)
 * reviewService.runBranchDiffReview("main") // Runs in background
 * ```
 */
class ReviewService(private val project: Project) {

    companion object {
        private val LOG = Logger.getInstance(ReviewService::class.java)

        /** Maximum review time before timeout (45 minutes) */
        private const val REVIEW_TIMEOUT_MS = 45L * 60 * 1000
    }

    private val cliExecutor = CliExecutor()
    private val projectService: CodeRabbitProjectService by lazy {
        CodeRabbitProjectService.getInstance(project)
    }

    /**
     * Runs a branch diff review in the background.
     *
     * AI Agent Note: This is the main entry point for branch reviews.
     * Runs the review as a background task with progress indication.
     *
     * @param baseBranch The base branch to compare against
     */
    fun runBranchDiffReview(baseBranch: String) {
        val currentBranch = projectService.gitService.getCurrentBranch() ?: "HEAD"

        ProgressManager.getInstance().run(object : Task.Backgroundable(
            project,
            "CodeRabbit: Reviewing $currentBranch against $baseBranch",
            true
        ) {
            override fun run(indicator: ProgressIndicator) {
                projectService.onReviewStarted()
                indicator.isIndeterminate = true
                indicator.text = "Analyzing code changes..."

                try {
                    val result = runBlocking {
                        reviewBranchDiff(baseBranch, indicator)
                    }
                    projectService.onReviewCompleted(result)

                } catch (e: Exception) {
                    if (indicator.isCanceled) {
                        projectService.onReviewCancelled()
                    } else {
                        LOG.error("Review failed", e)
                        projectService.onReviewFailed(e.message ?: "Unknown error")
                    }
                }
            }
        })
    }

    /**
     * Runs an uncommitted changes review in the background.
     *
     * @param baseBranch Optional base branch (uses current HEAD if null)
     */
    fun runUncommittedReview() {
        ProgressManager.getInstance().run(object : Task.Backgroundable(
            project,
            "CodeRabbit: Reviewing uncommitted changes",
            true
        ) {
            override fun run(indicator: ProgressIndicator) {
                projectService.onReviewStarted()
                indicator.isIndeterminate = true
                indicator.text = "Analyzing uncommitted changes..."

                try {
                    val result = runBlocking {
                        reviewUncommitted(indicator)
                    }
                    projectService.onReviewCompleted(result)

                } catch (e: Exception) {
                    if (indicator.isCanceled) {
                        projectService.onReviewCancelled()
                    } else {
                        LOG.error("Review failed", e)
                        projectService.onReviewFailed(e.message ?: "Unknown error")
                    }
                }
            }
        })
    }

    /**
     * Executes a branch diff review.
     *
     * @param baseBranch Base branch for comparison
     * @param progressIndicator Optional progress indicator
     * @return ReviewResult with parsed issues
     */
    suspend fun reviewBranchDiff(
        baseBranch: String,
        progressIndicator: ProgressIndicator? = null
    ): ReviewResult {
        val startTime = System.currentTimeMillis()

        // Ensure CLI is ready
        val cliManager = CliManager.getInstance()
        if (!cliManager.ensureInstalled(progressIndicator)) {
            throw IllegalStateException("CLI is not installed")
        }

        progressIndicator?.text = "Running CodeRabbit review..."

        val workingDir = projectService.gitService.getRepositoryRoot()?.toNioPath()?.toFile()

        val result = cliExecutor.execute(
            command = "review",
            args = listOf("--plain", "--base", baseBranch),
            workingDir = workingDir,
            timeoutMs = REVIEW_TIMEOUT_MS,
            progressIndicator = progressIndicator
        )

        if (result.cancelled) {
            throw InterruptedException("Review was cancelled")
        }

        if (!result.success) {
            throw RuntimeException("Review failed: ${result.stderr.ifBlank { result.stdout }}")
        }

        val durationSeconds = (System.currentTimeMillis() - startTime) / 1000

        return parseReviewOutput(
            output = result.stdout,
            reviewType = ReviewType.BRANCH_DIFF,
            baseBranch = baseBranch,
            durationSeconds = durationSeconds
        )
    }

    /**
     * Executes an uncommitted changes review.
     *
     * @param progressIndicator Optional progress indicator
     * @return ReviewResult with parsed issues
     */
    suspend fun reviewUncommitted(
        progressIndicator: ProgressIndicator? = null
    ): ReviewResult {
        val startTime = System.currentTimeMillis()

        // Ensure CLI is ready
        val cliManager = CliManager.getInstance()
        if (!cliManager.ensureInstalled(progressIndicator)) {
            throw IllegalStateException("CLI is not installed")
        }

        progressIndicator?.text = "Running CodeRabbit review..."

        val workingDir = projectService.gitService.getRepositoryRoot()?.toNioPath()?.toFile()

        val result = cliExecutor.execute(
            command = "review",
            args = listOf("--plain", "--type", "uncommitted"),
            workingDir = workingDir,
            timeoutMs = REVIEW_TIMEOUT_MS,
            progressIndicator = progressIndicator
        )

        if (result.cancelled) {
            throw InterruptedException("Review was cancelled")
        }

        if (!result.success) {
            throw RuntimeException("Review failed: ${result.stderr.ifBlank { result.stdout }}")
        }

        val durationSeconds = (System.currentTimeMillis() - startTime) / 1000

        return parseReviewOutput(
            output = result.stdout,
            reviewType = ReviewType.UNCOMMITTED,
            baseBranch = null,
            durationSeconds = durationSeconds
        )
    }

    /**
     * Parses CLI output into a ReviewResult.
     *
     * AI Agent Note: The CLI --plain output format may vary by version.
     * This parser attempts to handle common patterns but may need updates
     * for future CLI versions.
     *
     * Expected output structure:
     * - Summary section
     * - Issues listed with severity, file, line, description
     */
    private fun parseReviewOutput(
        output: String,
        reviewType: ReviewType,
        baseBranch: String?,
        durationSeconds: Long
    ): ReviewResult {
        val issues = mutableListOf<ReviewIssue>()
        var summary = ""

        try {
            // Parse the output - adapt based on actual CLI format
            val lines = output.lines()
            var currentIssue: MutableMap<String, String>? = null

            for (line in lines) {
                // Look for summary section
                if (line.startsWith("## Summary") || line.startsWith("Summary:")) {
                    // Next lines until next section are summary
                    continue
                }

                // Look for issue markers
                // Common patterns: "- [CRITICAL]", "⚠️", "🔴", etc.
                val issueMatch = parseIssueLine(line)
                if (issueMatch != null) {
                    // Save previous issue if any
                    currentIssue?.let {
                        issues.add(buildIssue(it))
                    }
                    currentIssue = issueMatch
                } else if (currentIssue != null && line.isNotBlank()) {
                    // Append to current issue description
                    val desc = currentIssue["description"] ?: ""
                    currentIssue["description"] = "$desc\n$line".trim()
                }

                // Capture summary text
                if (summary.isEmpty() && !line.startsWith("#") && line.length > 20) {
                    summary = line.trim()
                }
            }

            // Save last issue
            currentIssue?.let {
                issues.add(buildIssue(it))
            }

            // If no issues parsed, but output isn't empty, create a general summary
            if (issues.isEmpty() && output.isNotBlank()) {
                summary = output.take(500)
            }

        } catch (e: Exception) {
            LOG.warn("Failed to parse review output", e)
            summary = "Review completed. See raw output for details."
        }

        val currentBranch = projectService.gitService.getCurrentBranch()

        return ReviewResult(
            reviewType = reviewType,
            summary = summary.ifBlank { "Review completed" },
            issues = issues,
            statistics = ReviewStatistics.fromIssues(issues),
            baseBranch = baseBranch,
            currentBranch = currentBranch,
            rawOutput = output,
            durationSeconds = durationSeconds
        )
    }

    /**
     * Parses a single line that might indicate an issue.
     */
    private fun parseIssueLine(line: String): MutableMap<String, String>? {
        // Pattern: [SEVERITY] or emoji indicators
        val severityPatterns = listOf(
            Regex("""\[?(CRITICAL|ERROR|HIGH)\]?""", RegexOption.IGNORE_CASE) to IssueSeverity.CRITICAL,
            Regex("""\[?(WARNING|WARN|MEDIUM)\]?""", RegexOption.IGNORE_CASE) to IssueSeverity.WARNING,
            Regex("""\[?(INFO|LOW|SUGGESTION)\]?""", RegexOption.IGNORE_CASE) to IssueSeverity.INFO,
            Regex("""🔴|❌|🚨""") to IssueSeverity.CRITICAL,
            Regex("""⚠️|🟡|🟠""") to IssueSeverity.WARNING,
            Regex("""ℹ️|💡|🔵""") to IssueSeverity.INFO
        )

        for ((pattern, severity) in severityPatterns) {
            if (pattern.containsMatchIn(line)) {
                val map = mutableMapOf<String, String>()
                map["severity"] = severity.name
                map["title"] = line.replace(pattern, "").trim()

                // Try to extract file:line reference
                val fileMatch = Regex("""([\w/.-]+):(\d+)""").find(line)
                if (fileMatch != null) {
                    map["file"] = fileMatch.groupValues[1]
                    map["line"] = fileMatch.groupValues[2]
                }

                return map
            }
        }

        // Check for bullet points that might be issues
        if (line.trimStart().startsWith("-") || line.trimStart().startsWith("*")) {
            val content = line.trimStart().drop(1).trim()
            if (content.length > 10) {
                return mutableMapOf(
                    "severity" to IssueSeverity.INFO.name,
                    "title" to content
                )
            }
        }

        return null
    }

    /**
     * Builds a ReviewIssue from parsed data.
     */
    private fun buildIssue(data: Map<String, String>): ReviewIssue {
        return ReviewIssue(
            id = UUID.randomUUID().toString(),
            severity = IssueSeverity.valueOf(data["severity"] ?: "INFO"),
            category = IssueCategory.OTHER,
            title = data["title"] ?: "Issue",
            description = data["description"] ?: "",
            filePath = data["file"],
            lineNumber = data["line"]?.toIntOrNull(),
            suggestion = data["suggestion"]
        )
    }
}
