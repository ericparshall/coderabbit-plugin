/*
 * OpenSettingsAction - Action to open CodeRabbit settings.
 *
 * AI Agent Instructions:
 * - Purpose: Quick access to plugin settings
 * - Triggered by: Tools menu
 *
 * Implementation Notes:
 * - Opens IDE settings dialog to CodeRabbit section
 */
package com.coderabbit.jetbrains.actions

import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.options.ShowSettingsUtil
import com.intellij.openapi.project.DumbAware

/**
 * Action to open CodeRabbit settings.
 *
 * AI Agent Note: Opens Settings/Preferences dialog to CodeRabbit section.
 */
class OpenSettingsAction : AnAction(), DumbAware {

    override fun actionPerformed(e: AnActionEvent) {
        val project = e.project
        ShowSettingsUtil.getInstance().showSettingsDialog(
            project,
            "com.coderabbit.jetbrains.settings"
        )
    }
}
