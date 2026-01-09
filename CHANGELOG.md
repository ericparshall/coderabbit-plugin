# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.0.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

## [1.0.0] - 2025-01-08

### Added
- Initial release of Code Rabbit for JetBrains
- Branch diff review - compare current branch against base branch
- Uncommitted changes review - review staged and unstaged changes
- Self-contained CLI installation at `~/.coderabbit-jetbrains/cli/`
- Cross-platform support: macOS, Linux, Windows (via WSL)
- Browser-based authentication
- Tool window for viewing review results
- Settings panel for configuration
- Keyboard shortcuts (Ctrl+Alt+R, Ctrl+Alt+U)
- Menu integration (Tools, VCS, Git menus)
- Auto-update checking for CLI
- Progress indication for long-running reviews

### Dependencies
- IntelliJ Platform 2024.1+
- Git4Idea plugin (bundled)
- Kotlin coroutines for async operations

[Unreleased]: https://github.com/ericparshall/coderabbit-plugin/compare/v1.0.0...HEAD
[1.0.0]: https://github.com/ericparshall/coderabbit-plugin/releases/tag/v1.0.0
