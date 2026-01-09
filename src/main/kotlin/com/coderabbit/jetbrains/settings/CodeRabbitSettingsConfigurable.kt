/*
 * CodeRabbitSettingsConfigurable - Settings UI panel.
 *
 * AI Agent Instructions:
 * - Purpose: Settings panel shown in Settings → Tools → CodeRabbit
 * - Uses: Kotlin UI DSL 2 for layout
 *
 * Implementation Notes:
 * - Implements Configurable for IDE settings integration
 * - Binds UI controls to CodeRabbitSettingsState
 */
package com.coderabbit.jetbrains.settings

import com.coderabbit.jetbrains.cli.CliManager
import com.coderabbit.jetbrains.services.AuthService
import com.coderabbit.jetbrains.services.CodeRabbitApplicationService
import com.intellij.openapi.options.BoundConfigurable
import com.intellij.openapi.ui.DialogPanel
import com.intellij.ui.dsl.builder.*
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import javax.swing.JButton
import javax.swing.JLabel

/**
 * Settings panel for CodeRabbit plugin.
 *
 * AI Agent Note: This configurable is registered in plugin.xml
 * and appears under Settings → Tools → CodeRabbit.
 */
class CodeRabbitSettingsConfigurable : BoundConfigurable("CodeRabbit") {

    private val settings = CodeRabbitSettingsState.getInstance()
    private val appService = CodeRabbitApplicationService.getInstance()
    private val cliManager = CliManager.getInstance()
    private val authService = AuthService.getInstance()

    // UI components that need dynamic updates
    private lateinit var cliStatusLabel: JLabel
    private lateinit var cliVersionLabel: JLabel
    private lateinit var authStatusLabel: JLabel
    private lateinit var installButton: JButton
    private lateinit var loginButton: JButton
    private lateinit var logoutButton: JButton

    override fun createPanel(): DialogPanel = panel {
        // General Settings
        group("General") {
            row("Default base branch:") {
                textField()
                    .bindText(
                        getter = { settings.state.baseBranch ?: "" },
                        setter = { settings.state.baseBranch = it.ifBlank { null } }
                    )
                    .comment("Branch to compare against (e.g., main, master, develop)")
                    .columns(COLUMNS_MEDIUM)
            }

            row {
                checkBox("Automatically check for CLI updates")
                    .bindSelected(settings.state::autoCheckUpdates)
            }

            row {
                checkBox("Show notifications when review completes")
                    .bindSelected(settings.state::showNotifications)
            }
        }

        // CLI Configuration
        group("CLI Configuration") {
            row("Status:") {
                cliStatusLabel = label(getCliStatusText()).component
            }

            row("Version:") {
                cliVersionLabel = label(getCliVersionText()).component
            }

            row {
                installButton = button(getInstallButtonText()) {
                    onInstallCliClicked()
                }.component

                button("Check for Updates") {
                    onCheckUpdatesClicked()
                }
            }

            row("Custom CLI path:") {
                textField()
                    .bindText(
                        getter = { settings.state.customCliPath ?: "" },
                        setter = { settings.state.customCliPath = it.ifBlank { null } }
                    )
                    .comment("Leave empty to use default installation location")
                    .columns(COLUMNS_LARGE)
            }
        }

        // Authentication
        group("Authentication") {
            row("Status:") {
                authStatusLabel = label(getAuthStatusText()).component
            }

            row {
                loginButton = button("Login") {
                    onLoginClicked()
                }.component

                logoutButton = button("Logout") {
                    onLogoutClicked()
                }.component.apply {
                    isEnabled = authService.isAuthenticated()
                }
            }
        }

        // About
        group("About") {
            row {
                browserLink("CodeRabbit Website", "https://coderabbit.ai")
            }
            row {
                browserLink("Documentation", "https://docs.coderabbit.ai")
            }
            row {
                browserLink("Report Issue", "https://github.com/coderabbitai/coderabbit-jetbrains/issues")
            }
        }
    }

    private fun getCliStatusText(): String {
        return if (cliManager.isInstalled()) {
            "Installed ✓"
        } else {
            "Not installed"
        }
    }

    private fun getCliVersionText(): String {
        return cliManager.getInstalledVersion() ?: "N/A"
    }

    private fun getInstallButtonText(): String {
        return if (cliManager.isInstalled()) {
            "Reinstall CLI"
        } else {
            "Install CLI"
        }
    }

    private fun getAuthStatusText(): String {
        return if (authService.isAuthenticated()) {
            "Logged in ✓"
        } else {
            "Not logged in"
        }
    }

    private fun onInstallCliClicked() {
        installButton.isEnabled = false
        installButton.text = "Installing..."

        GlobalScope.launch {
            try {
                val result = cliManager.install()
                javax.swing.SwingUtilities.invokeLater {
                    cliStatusLabel.text = getCliStatusText()
                    cliVersionLabel.text = getCliVersionText()
                    installButton.text = getInstallButtonText()
                    installButton.isEnabled = true
                }
            } catch (e: Exception) {
                javax.swing.SwingUtilities.invokeLater {
                    installButton.text = "Install Failed"
                    installButton.isEnabled = true
                }
            }
        }
    }

    private fun onCheckUpdatesClicked() {
        GlobalScope.launch {
            val hasUpdate = cliManager.checkForUpdates()
            javax.swing.SwingUtilities.invokeLater {
                if (hasUpdate) {
                    cliStatusLabel.text = "Update available"
                    installButton.text = "Update CLI"
                } else {
                    cliStatusLabel.text = getCliStatusText() + " (up to date)"
                }
            }
        }
    }

    private fun onLoginClicked() {
        loginButton.isEnabled = false
        loginButton.text = "Opening browser..."

        GlobalScope.launch {
            val result = authService.login()
            javax.swing.SwingUtilities.invokeLater {
                authStatusLabel.text = getAuthStatusText()
                loginButton.text = "Login"
                loginButton.isEnabled = true
                logoutButton.isEnabled = authService.isAuthenticated()
            }
        }
    }

    private fun onLogoutClicked() {
        GlobalScope.launch {
            authService.logout()
            javax.swing.SwingUtilities.invokeLater {
                authStatusLabel.text = getAuthStatusText()
                logoutButton.isEnabled = false
            }
        }
    }
}
