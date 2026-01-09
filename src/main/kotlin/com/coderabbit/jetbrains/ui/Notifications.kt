/*
 * Notifications - Helper utilities for showing notifications.
 *
 * AI Agent Instructions:
 * - Purpose: Centralized notification handling
 * - Used by: Actions, Services
 *
 * Implementation Notes:
 * - Uses IntelliJ's notification system
 * - Supports balloon notifications and tool window logging
 */
package com.coderabbit.jetbrains.ui

import com.intellij.notification.NotificationGroupManager
import com.intellij.notification.NotificationType
import com.intellij.openapi.project.Project

/**
 * Utility object for showing notifications to the user.
 *
 * AI Agent Note: Use these helper methods for consistent
 * notification styling across the plugin.
 */
object Notifications {

    private const val GROUP_ID = "CodeRabbit Notifications"

    /**
     * Shows an informational notification.
     */
    fun showInfo(project: Project?, message: String, title: String = "CodeRabbit") {
        showNotification(project, title, message, NotificationType.INFORMATION)
    }

    /**
     * Shows a warning notification.
     */
    fun showWarning(project: Project?, message: String, title: String = "CodeRabbit") {
        showNotification(project, title, message, NotificationType.WARNING)
    }

    /**
     * Shows an error notification.
     */
    fun showError(project: Project?, message: String, title: String = "CodeRabbit") {
        showNotification(project, title, message, NotificationType.ERROR)
    }

    /**
     * Shows a notification with the specified type.
     */
    private fun showNotification(
        project: Project?,
        title: String,
        message: String,
        type: NotificationType
    ) {
        NotificationGroupManager.getInstance()
            .getNotificationGroup(GROUP_ID)
            .createNotification(title, message, type)
            .notify(project)
    }
}
