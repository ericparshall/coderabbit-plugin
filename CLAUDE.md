# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Build Commands

```bash
./gradlew build           # Build the plugin (output: build/libs/)
./gradlew buildPlugin     # Build distributable ZIP (output: build/distributions/)
./gradlew runIde          # Run plugin in sandbox IntelliJ IDEA
./gradlew test            # Run tests
./gradlew verifyPlugin    # Verify plugin compatibility
```

## Architecture Overview

This is a JetBrains IDE plugin for CodeRabbit AI code reviews. It wraps the CodeRabbit CLI and provides IDE integration.

### Service Hierarchy

**Application Services** (singleton across IDE):
- `CliManager` - CLI installation lifecycle, update checking
- `AuthService` - Login/logout, token management
- `CodeRabbitApplicationService` - Coordinates global state
- `CodeRabbitSettingsState` - Persistent settings

**Project Services** (one per open project):
- `CodeRabbitProjectService` - Review state, coordinates Git and Review services
- `GitService` - Git4Idea wrapper for branch/repo info
- `ReviewService` - Orchestrates review execution

### Data Flow for Reviews

1. User triggers action → `ReviewBranchDiffAction` or `ReviewUncommittedAction`
2. Action checks prerequisites via `CodeRabbitProjectService`
3. `ReviewService.runBranchDiffReview()` spawns background task
4. `CliExecutor.execute()` runs CLI with `GeneralCommandLine`/`OSProcessHandler`
5. Output parsed into `ReviewResult` model
6. `ReviewResultsPanel` in tool window updates via `ReviewStateListener`

### CLI Management

CLI is installed to `~/.coderabbit-jetbrains/cli/` (self-contained, not system-wide).

- `PlatformDetector` - OS/arch detection, WSL path conversion
- `CliInstaller` - Downloads and extracts CLI binary
- `CliExecutor` - Runs CLI commands, handles WSL wrapping on Windows

### Key Extension Points (plugin.xml)

- `applicationService` / `projectService` - Service registration
- `toolWindow` - CodeRabbit results panel (bottom anchor)
- `applicationConfigurable` - Settings under Tools → CodeRabbit
- `postStartupActivity` - CLI status check on startup
- `actions` - Menu items under Tools → CodeRabbit

## Important Patterns

### Coroutines
Kotlin coroutines are bundled with IntelliJ Platform - do not add explicit dependency. Use `runBlocking` in background tasks, `withContext(Dispatchers.IO)` for I/O operations.

### Git4Idea Integration
Requires `<depends>Git4Idea</depends>` in plugin.xml. Access via `GitRepositoryManager.getInstance(project).repositories`.

### Process Execution
Use `GeneralCommandLine` + `OSProcessHandler` for external processes. On Windows, wrap commands for WSL execution.

### Settings
Use `PersistentStateComponent` with `@State` annotation. Settings stored in `~/Library/Application Support/JetBrains/<product>/options/coderabbit.xml`.

## Code Comments Convention

Each file has AI Agent Instructions in the header comment explaining purpose, dependencies, and usage. Key methods have `AI Agent Note` comments for important implementation details.
