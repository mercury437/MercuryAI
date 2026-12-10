# Mercury AI

AI coding assistant plugin for JetBrains PyCharm.

## Current status

The core Mercury AI plugin functionality and interface are implemented:

- Kotlin-based IntelliJ Platform plugin with a right-side Mercury AI tool window.
- Custom dark UI with a dedicated design system, purple accent colors, styled components and navigation.
- Six interface sections: Chat, Analyze, Fix, Generate, Context and Settings.
- AI chat with streaming responses, allowing generated text to appear progressively.
- Support for Anthropic and OpenAI-compatible API providers.
- Configurable AI provider, model, Base URL and API key.
- API key protection using the IDE's secure password storage (PasswordSafe).
- Connection testing with provider status and error reporting.
- Ability to stop an ongoing AI response.
- Multiple chat sessions with persistent project-level storage.
- Chat management: create, switch, rename and delete conversations.
- Message rendering with Markdown support, including headings, lists, quotes, inline formatting and code blocks.
- Copy message content to the clipboard.
- Automatic inclusion of the currently open editor file and selected code fragment in AI requests.
- Sensitive files, including `.env`, are excluded from context attachment.
- English and Russian interface language support.
- Background processing for AI requests to keep the IDE responsive.

## Development environment

- Target IDE: PyCharm Professional 2023.3 baseline.
- Language: Kotlin.
- Gradle: 9.x.
- Gradle JVM / Kotlin toolchain: Java 17.
- Kotlin Gradle Plugin: 2.2.21.
- IntelliJ Platform Gradle Plugin: 2.20.1.
- Development platform: IntelliJ IDEA Community 2023.3.4.
- Plugin ID: `com.mercury.ai`.
- Current plugin version: `0.1.0`.
- Minimum supported IntelliJ Platform build: `233` (2023.3).

The plugin currently targets the IntelliJ Platform 2023.3 baseline. Compatibility with newer PyCharm releases will be checked using the Plugin Verifier.

## Next steps

1. Build and test the current plugin in a development version of PyCharm.
2. Complete and integrate the Chat, Analyze, Fix, Generate and Context workflows.
3. Implement AI-powered code analysis and error detection.
4. Add code generation and automated code improvement.
5. Introduce code change previews with Apply / Dismiss functionality.
6. Improve project-wide context awareness and file selection.
7. Refine the interface and overall user experience.
8. Perform compatibility testing with newer JetBrains IDE versions.
9. Prepare the first public beta release.

## Security

- Never commit API keys, access tokens or `.env` files.
- Provider credentials are stored locally using the IDE's secure PasswordSafe storage.
- Sensitive files are excluded from automatically attached editor context.
- API credentials are not stored directly in project source files.

Mercury AI is currently under active development. The first public beta will follow additional implementation, testing and compatibility checks.
