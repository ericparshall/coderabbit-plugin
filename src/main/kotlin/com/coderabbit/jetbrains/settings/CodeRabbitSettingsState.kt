/*
 * CodeRabbitSettingsState - Persistent settings storage.
 *
 * AI Agent Instructions:
 * - Purpose: Store plugin settings persistently
 * - Uses: PersistentStateComponent for XML storage
 * - Location: ~/Library/Application Support/JetBrains/<product>/options/coderabbit.xml
 *
 * Implementation Notes:
 * - Application-level settings (shared across all projects)
 * - Uses data class for state to support copy/serialization
 */
package com.coderabbit.jetbrains.settings

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.components.PersistentStateComponent
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.State
import com.intellij.openapi.components.Storage
import com.intellij.openapi.components.service

/**
 * Persistent settings for the CodeRabbit plugin.
 *
 * AI Agent Note: Settings are stored as XML in the IDE's config directory.
 * Access via CodeRabbitSettingsState.getInstance().state
 */
@State(
    name = "CodeRabbitSettings",
    storages = [Storage("coderabbit.xml")]
)
@Service(Service.Level.APP)
class CodeRabbitSettingsState : PersistentStateComponent<CodeRabbitSettingsState.State> {

    companion object {
        fun getInstance(): CodeRabbitSettingsState =
            ApplicationManager.getApplication().service()
    }

    /**
     * Settings state data class.
     *
     * AI Agent Note: All fields must have default values for serialization.
     * Use nullable String with null default for optional settings.
     */
    data class State(
        /** Default base branch for reviews (e.g., "main", "master") */
        var baseBranch: String? = null,

        /** Whether to automatically check for CLI updates */
        var autoCheckUpdates: Boolean = true,

        /** Whether to show notification when review completes */
        var showNotifications: Boolean = true,

        /** Custom CLI path (overrides default installation location) */
        var customCliPath: String? = null,

        /** Remember last used base branch per project */
        var rememberBaseBranch: Boolean = true
    )

    private var myState = State()

    override fun getState(): State = myState

    override fun loadState(state: State) {
        myState = state
    }

    /**
     * Gets the effective base branch (settings value or default).
     */
    fun getEffectiveBaseBranch(defaultValue: String): String {
        return myState.baseBranch?.takeIf { it.isNotBlank() } ?: defaultValue
    }
}
