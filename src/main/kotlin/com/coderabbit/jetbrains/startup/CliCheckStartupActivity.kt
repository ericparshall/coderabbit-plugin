/*
 * CliCheckStartupActivity - Checks CLI status on IDE startup.
 *
 * AI Agent Instructions:
 * - Purpose: Check CLI installation and updates on startup
 * - Registered in: plugin.xml as postStartupActivity
 *
 * Implementation Notes:
 * - Runs after IDE is fully loaded
 * - Shows notification if CLI needs installation or update
 * - Non-blocking, runs in background
 */
package com.coderabbit.jetbrains.startup

import com.coderabbit.jetbrains.cli.CliManager
import com.coderabbit.jetbrains.cli.CliStatus
import com.coderabbit.jetbrains.settings.CodeRabbitSettingsState
import com.coderabbit.jetbrains.ui.Notifications
import com.intellij.openapi.diagnostic.Logger
import com.intellij.openapi.project.Project
import com.intellij.openapi.startup.ProjectActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Startup activity that checks CLI status.
 *
 * AI Agent Note: This runs once when each project opens.
 * Checks if CLI is installed and if updates are available.
 */
class CliCheckStartupActivity : ProjectActivity {

    companion object {
        private val LOG = Logger.getInstance(CliCheckStartupActivity::class.java)
    }

    override suspend fun execute(project: Project) {
        withContext(Dispatchers.IO) {
            checkCliStatus(project)
        }
    }

    private suspend fun checkCliStatus(project: Project) {
        val settings = CodeRabbitSettingsState.getInstance()
        val cliManager = CliManager.getInstance()

        try {
            val status = cliManager.getStatus()

            when (status.status) {
                CliStatus.NOT_INSTALLED -> {
                    LOG.info("CodeRabbit CLI is not installed")
                    Notifications.showInfo(
                        project,
                        "CodeRabbit CLI is not installed. Go to Tools → CodeRabbit → Settings to install it."
                    )
                }

                CliStatus.UPDATE_AVAILABLE -> {
                    if (settings.state.autoCheckUpdates) {
                        LOG.info("CodeRabbit CLI update available: ${status.installedVersion} -> ${status.latestVersion}")
                        Notifications.showInfo(
                            project,
                            "CodeRabbit CLI update available (${status.installedVersion} → ${status.latestVersion}). " +
                            "Go to Tools → CodeRabbit → Settings to update."
                        )
                    }
                }

                CliStatus.UNSUPPORTED_PLATFORM -> {
                    LOG.warn("CodeRabbit CLI is not supported on this platform")
                    Notifications.showWarning(
                        project,
                        status.errorMessage ?: "Your platform is not supported by CodeRabbit CLI."
                    )
                }

                CliStatus.INSTALLED -> {
                    LOG.info("CodeRabbit CLI is installed: ${status.installedVersion}")
                    // Silently continue - CLI is ready
                }

                CliStatus.INSTALLING, CliStatus.ERROR -> {
                    // These are transient states, ignore on startup
                }
            }

        } catch (e: Exception) {
            LOG.warn("Failed to check CLI status on startup", e)
        }
    }
}
