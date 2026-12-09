# Mercury AI

AI coding assistant plugin for JetBrains PyCharm.

## Current status

The initial plugin skeleton is in place:
- Kotlin-based IntelliJ Platform plugin
- Right-side Mercury AI tool window
- Starter chat interface (offline placeholder; no AI provider connected yet)

## Development environment

- Target IDE: PyCharm Professional 2023.3 baseline
- Gradle: 9.x
- Gradle JVM / Kotlin toolchain: Java 17
- IntelliJ Platform Gradle Plugin: 2.20.1

The plugin targets the IntelliJ Platform 2023.3 baseline. Compatibility with newer PyCharm releases will be checked with the Plugin Verifier as development progresses.

## Next steps

1. Build and run the plugin in a development IDE.
2. Refine the dark UI and add Chat / Analyze / Fix / Generate / Context / Settings.
3. Add provider integrations through secure local API-key storage.

## Security

Never commit API keys, access tokens, or .env files. Store provider credentials locally in the IDE secure password storage.
