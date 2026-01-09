/*
 * CodeRabbitProjectService - Project-level service for review state.
 *
 * AI Agent Instructions:
 * - Purpose: Manage review state for a specific project
 * - Dependencies: GitService, ReviewService
 * - Used by: Actions, Tool Window
 * - Key methods: getCurrentReview(), isReviewInProgress()
 *
 * Implementation Notes:
 * - Project-level service: one instance per open project
 * - Holds current review state and results
 * - Provides GitService access for the project
 *
 * State Management:
 * - currentReview: Latest review results
 * - isReviewInProgress: Whether a review is running
 */
package com.coderabbit.jetbrains.services

import com.coderabbit.jetbrains.model.ReviewResult
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.service
import com.intellij.openapi.diagnostic.Logger
import com.intellij.openapi.project.Project

/**
 * Project-level service for managing CodeRabbit review state.
 *
 * AI Agent Note: Each open project has its own instance of this service.
 * Use this to access project-specific state like current review results
 * and Git repository information.
 *
 * Usage:
 * ```kotlin
 * val projectService = CodeRabbitProjectService.getInstance(project)
 * val gitService = projectService.gitService
 * val currentReview = projectService.currentReview
 * ```
 */
@Service(Service.Level.PROJECT)
class CodeRabbitProjectService(private val project: Project) {

    companion object {
        private val LOG = Logger.getInstance(CodeRabbitProjectService::class.java)

        fun getInstance(project: Project): CodeRabbitProjectService = project.service()
    }

    /**
     * Git service for this project.
     */
    val gitService: GitService by lazy { GitService(project) }

    /**
     * Review service for this project.
     */
    val reviewService: ReviewService by lazy { ReviewService(project) }

    /**
     * Current review result (most recent completed review).
     */
    @Volatile
    var currentReview: ReviewResult? = null
        private set

    /**
     * Whether a review is currently in progress.
     */
    @Volatile
    var isReviewInProgress: Boolean = false
        private set

    /**
     * Listeners for review state changes.
     */
    private val reviewListeners = mutableListOf<ReviewStateListener>()

    /**
     * Interface for review state change notifications.
     */
    interface ReviewStateListener {
        fun onReviewStarted()
        fun onReviewCompleted(result: ReviewResult)
        fun onReviewFailed(error: String)
        fun onReviewCancelled()
    }

    /**
     * Adds a listener for review state changes.
     */
    fun addReviewListener(listener: ReviewStateListener) {
        reviewListeners.add(listener)
    }

    /**
     * Removes a review state listener.
     */
    fun removeReviewListener(listener: ReviewStateListener) {
        reviewListeners.remove(listener)
    }

    /**
     * Called when a review starts.
     * @internal Used by ReviewService
     */
    internal fun onReviewStarted() {
        isReviewInProgress = true
        reviewListeners.forEach { it.onReviewStarted() }
    }

    /**
     * Called when a review completes successfully.
     * @internal Used by ReviewService
     */
    internal fun onReviewCompleted(result: ReviewResult) {
        currentReview = result
        isReviewInProgress = false
        reviewListeners.forEach { it.onReviewCompleted(result) }
    }

    /**
     * Called when a review fails.
     * @internal Used by ReviewService
     */
    internal fun onReviewFailed(error: String) {
        isReviewInProgress = false
        reviewListeners.forEach { it.onReviewFailed(error) }
    }

    /**
     * Called when a review is cancelled.
     * @internal Used by ReviewService
     */
    internal fun onReviewCancelled() {
        isReviewInProgress = false
        reviewListeners.forEach { it.onReviewCancelled() }
    }

    /**
     * Clears the current review results.
     */
    fun clearReview() {
        currentReview = null
    }

    /**
     * Checks if the project has a Git repository.
     */
    fun hasGitRepository(): Boolean = gitService.hasRepository()

    /**
     * Gets the current branch name.
     */
    fun getCurrentBranch(): String? = gitService.getCurrentBranch()

    /**
     * Gets the default base branch for reviews.
     */
    fun getDefaultBaseBranch(): String = gitService.getDefaultBaseBranch()

    /**
     * Checks if there are uncommitted changes.
     */
    fun hasUncommittedChanges(): Boolean = gitService.hasUncommittedChanges()

    /**
     * Gets the project associated with this service.
     */
    fun getProject(): Project = project
}
