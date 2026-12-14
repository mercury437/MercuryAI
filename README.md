# Mercury AI

Mercury AI is a coding assistant for JetBrains PyCharm and IntelliJ IDEA. It uses an API key from your chosen provider and opens in the **Mercury AI** tool window.

## Install in PyCharm or IntelliJ IDEA

1. Download the Mercury AI ZIP from the release or a successful **Build and verify Mercury AI** workflow run. If you download the workflow artifact, extract the outer archive to find the plugin ZIP.
2. Open **Settings → Plugins**, open the gear menu, and choose **Install Plugin from Disk**. Select the plugin ZIP. Restart the IDE if prompted.
3. Open **Mercury AI → Settings**. Select an OpenAI-compatible provider or Anthropic, enter the Base URL and a model available to your account, and add your API key. Use **Test connection**, then **Save**. Optionally set a temperature from 0 to 1 and an output limit from 64 to 32,768 tokens. Leave temperature blank if the selected model does not accept it.
4. Open **Chat** and send a message. The default request context is **No files**. Switch saved profiles from the **API profile** selector in the chat.

Use the Base URL for the service, without the final request path. For example, use `https://api.openai.com/v1` for OpenAI, `https://api.anthropic.com` for Anthropic, or `http://localhost:11434/v1` for Ollama. With the Ollama profile, enter a model already installed in your local server. Remote services require HTTPS. Local servers on a loopback address can use HTTP. If you upgrade from a development build with a shared key, enter the key again for your provider and URL.

## Work with code

| Tab | What it does |
| --- | --- |
| Chat | Streams Markdown replies, preserves text after an interruption, and can continue or regenerate the latest reply. If context changed, choose the saved snapshot or preview the current source. |
| Analyze | Reviews files or selections, or analyzes the project in batches. Open **Report** for prioritized findings, links to source lines, and information on skipped files. |
| Generate | Generates code, tests, or documentation from your instructions and any attached context. Copy the result when ready. |
| Fix | Proposes a fix or refactor for the current file. Review the diff, tick the hunks to apply, then confirm. Applied edits support IDE Undo. Mercury asks for a fresh proposal if the file changed. |
| Context | Selects up to eight project files and saves project-relative exclusion patterns. Individual requests attach up to 15,000 characters. Whole-project analysis splits eligible text into batches and supports up to 150 files and 180,000 characters per review. |
| Settings | Saves multiple API profiles with their own model, endpoint, and key, and sets the interface language. |

The editor context menu has a **Mercury AI** submenu for explanations, bug reviews, tests, and refactoring. The chat shortcuts and the first three editor actions use the highlighted selection if there is one, otherwise the open file. Mercury shows the source before sending it. Refactoring proposes changes for the file with a reviewable diff.

## Screenshots

From Mercury AI 1.0.0 — [Chat and code highlighting](docs/screenshots/mercury-chat.png) · [Project context](docs/screenshots/mercury-context.png)

## Data and privacy

- The provider configured in Settings receives your prompt and any code you confirm in the preview. Chat also sends up to 30 recent eligible messages from the active conversation. Test connection sends a short test prompt.
- Mercury limits attachments to eligible project files. It excludes common credential files and directories, such as `.env` and `.ssh`, and honors the project exclusions in Context. Review the preview to catch sensitive code before sending.
- API keys are stored in the IDE's PasswordSafe and scoped to the profile, provider, and Base URL. The IDE keeps chat history, project exclusions, and the most recent request's approved source snapshot for each chat in the project's workspace data. Mercury rechecks exclusions before sending a saved snapshot. To clear chat history, use the chat menu in Mercury AI.
- Your provider's terms cover any data you send to its service. Clearing local history does not remove data already sent to a provider.

## Build and verify

- Java 17 toolchain, Gradle Wrapper 9.2.1, and Kotlin 2.2.21.
- Plugin ID `com.mercury.ai`. The build targets PyCharm 2023.3, platform build 233.
- Use `./gradlew test buildPlugin` on macOS and Linux, or `gradlew.bat test buildPlugin` on Windows. The plugin ZIP is in `build/distributions/`.
- Use `./gradlew runIde` for a PyCharm sandbox or `./gradlew runIde -PdevelopmentIde=idea` for IntelliJ IDEA.
- Use `./gradlew verifyPlugin` for the minimum and current versions of both IDEs configured in `build.gradle.kts`. CI starts Gradle on Java 21 for this job and makes the Java 17 compilation toolchain available. Override the newer targets with `-PcurrentPyCharm=<version>` or `-PcurrentIdea=<version>`.
- See [release notes](CHANGELOG.md) for details by version and [report issues on GitHub](https://github.com/mercury437/MercuryAI/issues).
