# Code Rabbit for JetBrains

AI-powered code reviews directly in your JetBrains IDE, powered by [CodeRabbit CLI](https://coderabbit.ai/cli).

## Features

- **Branch Diff Review** - Review all changes between your current branch and a base branch (like a PR review)
- **Uncommitted Changes Review** - Review staged and unstaged changes before committing
- **Self-contained CLI** - Plugin manages its own CodeRabbit CLI installation (no conflicts with system installation)
- **Cross-platform** - Works on macOS, Linux, and Windows (via WSL)

## Requirements

- **JetBrains IDE** - Any JetBrains IDE (IntelliJ IDEA, WebStorm, PyCharm, GoLand, etc.) version 2024.1 or later
- **Git** - Project must be a Git repository
- **CodeRabbit Account** - Free tier available at [coderabbit.ai](https://coderabbit.ai)
- **Windows Users** - WSL (Windows Subsystem for Linux) is required

## Installation

### From JetBrains Marketplace (Recommended)

1. Open your JetBrains IDE
2. Go to **Settings/Preferences** → **Plugins** → **Marketplace**
3. Search for "Code Rabbit for JetBrains"
4. Click **Install**
5. Restart the IDE when prompted

### Manual Installation

1. Download the latest release from [Releases](https://github.com/ericparshall/coderabbit-plugin/releases)
2. Go to **Settings/Preferences** → **Plugins** → ⚙️ → **Install Plugin from Disk...**
3. Select the downloaded `.zip` file
4. Restart the IDE when prompted

## Getting Started

### 1. Install the CodeRabbit CLI

When you first use the plugin, it will prompt you to install the CLI. You can also install it manually:

1. Go to **Settings/Preferences** → **Tools** → **CodeRabbit**
2. Click **Install CLI**

The CLI is installed to `~/.coderabbit-jetbrains/cli/` to avoid conflicts with any existing installation.

### 2. Login to CodeRabbit

1. Go to **Tools** → **CodeRabbit** → **Login**
2. Complete the authentication in your browser
3. Return to the IDE

### 3. Run a Code Review

#### Review Branch Changes (like a PR)
- Go to **Tools** → **CodeRabbit** → **Review Branch Changes**
- Or use the keyboard shortcut: `Ctrl+Alt+R` (Windows/Linux) / `Cmd+Alt+R` (macOS)

This reviews all changes between your current branch and the base branch (default: `main`).

#### Review Uncommitted Changes
- Go to **Tools** → **CodeRabbit** → **Review Uncommitted Changes**
- Or use the keyboard shortcut: `Ctrl+Alt+U` (Windows/Linux) / `Cmd+Alt+U` (macOS)

This reviews your staged and unstaged changes before you commit.

### 4. View Results

Review results appear in the **CodeRabbit** tool window at the bottom of the IDE:
- Issues are organized by file
- Click an issue to see details and suggestions
- Statistics show the breakdown of critical/warning/info issues

## Configuration

Access settings via **Settings/Preferences** → **Tools** → **CodeRabbit**:

| Setting | Description | Default |
|---------|-------------|---------|
| Default base branch | Branch to compare against for reviews | Auto-detected (main/master) |
| Auto-check updates | Check for CLI updates on startup | Enabled |
| Show notifications | Show balloon notifications for review status | Enabled |
| Custom CLI path | Override the CLI installation location | Empty (uses default) |

## Keyboard Shortcuts

| Action | Windows/Linux | macOS |
|--------|--------------|-------|
| Review Branch Changes | `Ctrl+Alt+R` | `Cmd+Alt+R` |
| Review Uncommitted Changes | `Ctrl+Alt+U` | `Cmd+Alt+U` |

## Menu Locations

The plugin adds actions to multiple menus:

- **Tools** → **CodeRabbit** (main menu)
- **VCS** → **Review with CodeRabbit** (VCS menu)
- **Git** → **Review with CodeRabbit** (Git submenu)

## Windows (WSL) Setup

CodeRabbit CLI requires WSL on Windows. If you don't have WSL installed:

1. Open PowerShell as Administrator
2. Run: `wsl --install`
3. Restart your computer
4. Complete the Linux distribution setup
5. Restart your JetBrains IDE

[Learn more about WSL installation](https://docs.microsoft.com/en-us/windows/wsl/install)

## Troubleshooting

### CLI Not Installing

- Check your internet connection
- Ensure you have write permissions to `~/.coderabbit-jetbrains/`
- On Windows, ensure WSL is installed and configured

### Authentication Issues

- Try logging out and back in (**Tools** → **CodeRabbit** → **Logout**, then **Login**)
- Ensure your browser allows the authentication redirect

### Review Taking Too Long

- Large code changes may take 7-30+ minutes to review
- Progress is shown in the IDE's progress bar
- You can cancel a review at any time

### "No Git Repository" Error

- Ensure your project is a Git repository
- Check that the project root contains a `.git` directory
- Try closing and reopening the project

## Development

### Building from Source

```bash
# Clone the repository
git clone https://github.com/ericparshall/coderabbit-plugin.git
cd coderabbit-plugin

# Build the plugin
./gradlew buildPlugin

# The built plugin will be in build/distributions/
```

### Running in Development Mode

```bash
# Run the plugin in a sandbox IDE
./gradlew runIde
```

### Running Tests

```bash
./gradlew test
```

## Project Structure

```
src/main/kotlin/com/coderabbit/jetbrains/
├── actions/           # Menu actions (review, auth, settings)
├── cli/               # CLI installation and execution
├── model/             # Data models (ReviewResult, ReviewIssue)
├── services/          # Services (Auth, Git, Review, Project)
├── settings/          # Settings persistence and UI
├── startup/           # IDE startup activities
├── toolwindow/        # Tool window UI components
└── ui/                # Utility UI components (notifications)
```

## Contributing

1. Fork the repository
2. Create a feature branch: `git checkout -b feature/my-feature`
3. Make your changes
4. Run tests: `./gradlew test`
5. Submit a pull request

## License

[Apache License 2.0](LICENSE)

## Support

- **Documentation**: [docs.coderabbit.ai](https://docs.coderabbit.ai)
- **Issues**: [GitHub Issues](https://github.com/ericparshall/coderabbit-plugin/issues)
- **Website**: [coderabbit.ai](https://coderabbit.ai)

---

Made with ❤️ by [CodeRabbit](https://coderabbit.ai)
