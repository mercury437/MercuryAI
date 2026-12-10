# Mercury AI

AI coding assistant plugin for JetBrains PyCharm.

## Current status

The initial plugin skeleton is in place:
- Kotlin-based IntelliJ Platform plugin
- Right-side Mercury AI tool window
- Chat interface with streaming replies from an AI provider (Anthropic or any OpenAI-compatible API)
- Provider, model and API key are configured on the Settings page; the key is kept in the IDE's secure storage
- The open editor file and selected fragment are sent with each request (secrets files such as .env are never attached)

## Development environment

- Target IDE: PyCharm Professional 2023.3 baseline
- Gradle: 9.x
- Gradle JVM / Kotlin toolchain: Java 17
- IntelliJ Platform Gradle Plugin: 2.20.1

The plugin targets the IntelliJ Platform 2023.3 baseline. Compatibility with newer PyCharm releases will be checked with the Plugin Verifier as development progresses.

## Next steps

1. Build and run the plugin in a development IDE.
2. Refine the dark UI and add Chat / Analyze / Fix / Generate / Context / Settings.
3. Apply proposed code changes with a diff preview (Apply / Dismiss).

## Security

Never commit API keys, access tokens, or .env files. Store provider credentials locally in the IDE secure password storage.
