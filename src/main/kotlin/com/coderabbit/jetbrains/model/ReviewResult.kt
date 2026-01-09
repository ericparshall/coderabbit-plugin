/*
 * ReviewResult - Data models for code review results.
 *
 * AI Agent Instructions:
 * - Purpose: Data classes representing review output from CodeRabbit CLI
 * - Dependencies: None
 * - Used by: ReviewService (to store results), Tool Window (to display)
 *
 * Implementation Notes:
 * - ReviewResult: Top-level container for a complete review
 * - ReviewIssue: Individual issue/suggestion found in the review
 * - Parsed from CLI --plain output
 *
 * CLI Output Format (--plain):
 * The CLI outputs structured text that we parse into these models.
 * Format may vary by version, so parsing should be flexible.
 */
package com.coderabbit.jetbrains.model

import java.time.Instant

/**
 * Type of review that was performed.
 */
enum class ReviewType {
    /** Review of branch changes against a base branch */
    BRANCH_DIFF,

    /** Review of uncommitted (staged/unstaged) changes */
    UNCOMMITTED
}

/**
 * Severity level of a review issue.
 */
enum class IssueSeverity {
    /** Critical issues that must be fixed */
    CRITICAL,

    /** Warnings that should be addressed */
    WARNING,

    /** Informational suggestions */
    INFO,

    /** Minor style/improvement suggestions */
    SUGGESTION
}

/**
 * Category of a review issue.
 */
enum class IssueCategory {
    /** Security vulnerabilities or concerns */
    SECURITY,

    /** Potential bugs or logic errors */
    BUG,

    /** Performance issues */
    PERFORMANCE,

    /** Code style and formatting */
    STYLE,

    /** Best practices and patterns */
    BEST_PRACTICE,

    /** Documentation issues */
    DOCUMENTATION,

    /** Other/uncategorized */
    OTHER
}

/**
 * Represents a single issue found during code review.
 *
 * AI Agent Note: Issues are parsed from CLI output.
 * Each issue may or may not have file/line information.
 */
data class ReviewIssue(
    /** Unique identifier for this issue */
    val id: String,

    /** Severity level */
    val severity: IssueSeverity,

    /** Category of the issue */
    val category: IssueCategory,

    /** Short title/summary of the issue */
    val title: String,

    /** Detailed description of the issue */
    val description: String,

    /** File path where the issue was found (if applicable) */
    val filePath: String? = null,

    /** Line number in the file (if applicable) */
    val lineNumber: Int? = null,

    /** End line number for multi-line issues */
    val endLineNumber: Int? = null,

    /** Suggested fix or improvement */
    val suggestion: String? = null,

    /** Code snippet showing the issue */
    val codeSnippet: String? = null,

    /** Suggested replacement code */
    val suggestedCode: String? = null
) {
    /**
     * Gets a short location string for display.
     * e.g., "src/main.kt:42" or "General"
     */
    fun getLocationString(): String {
        return when {
            filePath != null && lineNumber != null -> "$filePath:$lineNumber"
            filePath != null -> filePath
            else -> "General"
        }
    }

    /**
     * Gets the file name without path.
     */
    fun getFileName(): String? {
        return filePath?.substringAfterLast("/")?.substringAfterLast("\\")
    }
}

/**
 * Statistics summary for a review.
 */
data class ReviewStatistics(
    /** Total number of issues found */
    val totalIssues: Int,

    /** Number of critical issues */
    val criticalCount: Int,

    /** Number of warnings */
    val warningCount: Int,

    /** Number of info/suggestions */
    val infoCount: Int,

    /** Number of files reviewed */
    val filesReviewed: Int,

    /** Number of lines reviewed */
    val linesReviewed: Int = 0
) {
    companion object {
        /**
         * Creates statistics from a list of issues.
         */
        fun fromIssues(issues: List<ReviewIssue>, filesReviewed: Int = 0): ReviewStatistics {
            return ReviewStatistics(
                totalIssues = issues.size,
                criticalCount = issues.count { it.severity == IssueSeverity.CRITICAL },
                warningCount = issues.count { it.severity == IssueSeverity.WARNING },
                infoCount = issues.count {
                    it.severity == IssueSeverity.INFO || it.severity == IssueSeverity.SUGGESTION
                },
                filesReviewed = filesReviewed
            )
        }

        /**
         * Empty statistics (no issues).
         */
        fun empty() = ReviewStatistics(0, 0, 0, 0, 0)
    }
}

/**
 * Complete result of a code review.
 *
 * AI Agent Note: This is the main model for review results.
 * Contains all issues, statistics, and metadata about the review.
 */
data class ReviewResult(
    /** Unique identifier for this review */
    val id: String = java.util.UUID.randomUUID().toString(),

    /** Type of review performed */
    val reviewType: ReviewType,

    /** Overall summary of the review */
    val summary: String,

    /** List of all issues found */
    val issues: List<ReviewIssue>,

    /** Aggregated statistics */
    val statistics: ReviewStatistics,

    /** When the review was completed */
    val timestamp: Instant = Instant.now(),

    /** Base branch (for BRANCH_DIFF reviews) */
    val baseBranch: String? = null,

    /** Current branch at time of review */
    val currentBranch: String? = null,

    /** Raw CLI output (for debugging) */
    val rawOutput: String? = null,

    /** Duration of the review in seconds */
    val durationSeconds: Long = 0
) {
    /**
     * Checks if the review found any issues.
     */
    fun hasIssues(): Boolean = issues.isNotEmpty()

    /**
     * Checks if the review found any critical issues.
     */
    fun hasCriticalIssues(): Boolean = statistics.criticalCount > 0

    /**
     * Gets issues filtered by severity.
     */
    fun getIssuesBySeverity(severity: IssueSeverity): List<ReviewIssue> {
        return issues.filter { it.severity == severity }
    }

    /**
     * Gets issues filtered by category.
     */
    fun getIssuesByCategory(category: IssueCategory): List<ReviewIssue> {
        return issues.filter { it.category == category }
    }

    /**
     * Gets issues for a specific file.
     */
    fun getIssuesForFile(filePath: String): List<ReviewIssue> {
        return issues.filter { it.filePath == filePath }
    }

    /**
     * Gets unique file paths that have issues.
     */
    fun getAffectedFiles(): List<String> {
        return issues.mapNotNull { it.filePath }.distinct()
    }

    /**
     * Gets a summary string for notifications.
     */
    fun getNotificationSummary(): String {
        return when {
            !hasIssues() -> "No issues found"
            hasCriticalIssues() ->
                "${statistics.criticalCount} critical, ${statistics.warningCount} warnings, ${statistics.infoCount} suggestions"
            statistics.warningCount > 0 ->
                "${statistics.warningCount} warnings, ${statistics.infoCount} suggestions"
            else ->
                "${statistics.infoCount} suggestions"
        }
    }
}
