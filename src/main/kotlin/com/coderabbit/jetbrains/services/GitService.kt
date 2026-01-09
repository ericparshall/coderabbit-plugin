/*
 * GitService - Git repository information and operations.
 *
 * AI Agent Instructions:
 * - Purpose: Provide Git repository info using Git4Idea plugin APIs
 * - Dependencies: Git4Idea plugin (bundled with IDE)
 * - Used by: ReviewService, Actions (to get branch info)
 * - Key methods: getCurrentBranch(), getDefaultBaseBranch(), hasUncommittedChanges()
 *
 * Implementation Notes:
 * - Uses Git4Idea APIs (GitRepositoryManager, GitRepository, etc.)
 * - Requires <depends>Git4Idea</depends> in plugin.xml
 * - Handles multi-root projects (monorepos) by focusing on first repository
 *
 * Git4Idea Key Classes:
 * - GitRepositoryManager: Gets list of Git repositories in project
 * - GitRepository: Represents a single Git repository
 * - GitBranch: Represents a branch (local or remote)
 */
package com.coderabbit.jetbrains.services

import com.intellij.openapi.diagnostic.Logger
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import git4idea.GitLocalBranch
import git4idea.repo.GitRepository
import git4idea.repo.GitRepositoryManager

/**
 * Provides Git repository information for a project.
 *
 * AI Agent Note: This class wraps Git4Idea APIs to provide
 * repository information needed for code reviews.
 *
 * Usage:
 * ```kotlin
 * val gitService = GitService(project)
 * val currentBranch = gitService.getCurrentBranch()
 * val baseBranch = gitService.getDefaultBaseBranch()
 * ```
 */
class GitService(private val project: Project) {

    companion object {
        private val LOG = Logger.getInstance(GitService::class.java)

        /** Common default branch names to check */
        private val DEFAULT_BRANCH_NAMES = listOf("main", "master", "develop", "development")
    }

    /**
     * Gets the primary Git repository for the project.
     *
     * AI Agent Note: In multi-repo projects, this returns the first repository.
     * For better UX, consider using repository for currently focused file.
     */
    fun getRepository(): GitRepository? {
        val repositories = GitRepositoryManager.getInstance(project).repositories
        return repositories.firstOrNull()
    }

    /**
     * Gets all Git repositories in the project.
     */
    fun getAllRepositories(): List<GitRepository> {
        return GitRepositoryManager.getInstance(project).repositories
    }

    /**
     * Gets the root directory of the primary repository.
     */
    fun getRepositoryRoot(): VirtualFile? {
        return getRepository()?.root
    }

    /**
     * Gets the current branch name.
     *
     * @return Current branch name, or null if in detached HEAD state
     */
    fun getCurrentBranch(): String? {
        val repository = getRepository() ?: return null
        return repository.currentBranch?.name
    }

    /**
     * Gets the current branch object.
     */
    fun getCurrentBranchObject(): GitLocalBranch? {
        return getRepository()?.currentBranch
    }

    /**
     * Checks if the repository is in detached HEAD state.
     */
    fun isDetachedHead(): Boolean {
        val repository = getRepository() ?: return false
        return repository.currentBranch == null
    }

    /**
     * Gets the current commit hash (short form).
     */
    fun getCurrentCommitHash(): String? {
        val repository = getRepository() ?: return null
        return repository.currentRevision?.take(8)
    }

    /**
     * Gets the full current commit hash.
     */
    fun getCurrentCommitHashFull(): String? {
        return getRepository()?.currentRevision
    }

    /**
     * Determines the default base branch for comparisons.
     *
     * AI Agent Note: Checks for common default branch names in order:
     * main, master, develop, development. Returns the first one found.
     *
     * @return Default base branch name, or "main" as fallback
     */
    fun getDefaultBaseBranch(): String {
        val repository = getRepository() ?: return "main"

        // Check local branches first
        val localBranches = repository.branches.localBranches.map { it.name }
        for (defaultName in DEFAULT_BRANCH_NAMES) {
            if (localBranches.contains(defaultName)) {
                return defaultName
            }
        }

        // Check remote branches
        val remoteBranches = repository.branches.remoteBranches.map { it.nameForRemoteOperations }
        for (defaultName in DEFAULT_BRANCH_NAMES) {
            if (remoteBranches.any { it.endsWith("/$defaultName") }) {
                return defaultName
            }
        }

        // Fallback
        return "main"
    }

    /**
     * Gets all local branch names.
     */
    fun getLocalBranches(): List<String> {
        val repository = getRepository() ?: return emptyList()
        return repository.branches.localBranches.map { it.name }
    }

    /**
     * Gets all remote branch names.
     */
    fun getRemoteBranches(): List<String> {
        val repository = getRepository() ?: return emptyList()
        return repository.branches.remoteBranches.map { it.name }
    }

    /**
     * Checks if the repository has uncommitted changes.
     *
     * AI Agent Note: Checks for both staged and unstaged changes.
     * Used to enable/disable "Review Uncommitted" action.
     */
    fun hasUncommittedChanges(): Boolean {
        val repository = getRepository() ?: return false

        return try {
            // Check if there are any tracked changes
            !repository.stagingAreaHolder.allRecords.isEmpty()
        } catch (e: Exception) {
            // Fallback: assume there might be changes
            LOG.warn("Failed to check uncommitted changes", e)
            true
        }
    }

    /**
     * Gets the remote URL for the repository.
     *
     * @return Remote URL (typically origin), or null if no remotes
     */
    fun getRemoteUrl(): String? {
        val repository = getRepository() ?: return null
        val remotes = repository.remotes

        // Prefer "origin" remote
        val origin = remotes.find { it.name == "origin" }
        val remote = origin ?: remotes.firstOrNull()

        return remote?.firstUrl
    }

    /**
     * Gets the repository name from the remote URL.
     */
    fun getRepositoryName(): String? {
        val remoteUrl = getRemoteUrl() ?: return null

        // Parse repo name from URL
        // Handles: git@github.com:user/repo.git, https://github.com/user/repo.git
        return try {
            val cleaned = remoteUrl
                .removeSuffix(".git")
                .replace(Regex(".*[:/]"), "")
            cleaned.ifBlank { null }
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Checks if the specified branch exists locally.
     */
    fun branchExists(branchName: String): Boolean {
        return getLocalBranches().contains(branchName) ||
            getRemoteBranches().any { it.endsWith("/$branchName") }
    }

    /**
     * Checks if the project has a Git repository.
     */
    fun hasRepository(): Boolean {
        return getRepository() != null
    }

}
