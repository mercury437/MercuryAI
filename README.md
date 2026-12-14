# Mercury AI

Mercury AI is a coding assistant for JetBrains PyCharm and IntelliJ IDEA. It uses an API key from your chosen provider and opens in the **Mercury AI** tool window.

## Install in PyCharm or IntelliJ IDEA

1. Download the Mercury AI ZIP from the release or a successful **Build and verify Mercury AI** workflow run. If you download the workflow artifact, extract the outer archive to find the plugin ZIP.
2. Open **Settings → Plugins**, open the gear menu, and choose **Install Plugin from Disk**. Select the plugin ZIP. Restart the IDE if prompted.
3. Open **Mercury AI → Settings**. Select an OpenAI-compatible provider or Anthropic, enter the Base URL and a model available to your account, and add your API key. Use **Test connection**, then **Save**. Optionally set a temperature from 0 to 1 and an output limit from 64 to 32,768 tokens. Leave temperature blank if the selected model does not accept it.
4. Open **Chat** and send a message. The default request context is **No files**.

Use the Base URL for the service, without the final request path. For example, use `https://api.openai.com/v1` for OpenAI or `https://api.anthropic.com` for Anthropic. Remote services require HTTPS. Local servers on a loopback address can use HTTP. If you upgrade from a development build with a shared key, enter the key again for your provider and URL.

## Work with code

| Tab | What it does |
| --- | --- |
| Chat | Streams replies, renders Markdown and highlighted code, can stop or regenerate the latest reply, and keeps conversations in the project workspace. |
| Analyze | Reviews the current file, an editor selection, the project files you chose in Context, or the whole project in batches. |
| Generate | Generates code, tests, or documentation from your instructions and any attached context. Copy the result when ready. |
| Fix | Proposes a fix or refactor for the current file. Review the diff, then apply or dismiss the proposal. Applied edits support IDE Undo. Mercury asks for a fresh proposal if the file changed. |
| Context | Selects up to eight project files and saves project-relative exclusion patterns. Individual requests attach up to 15,000 characters. Whole-project analysis splits eligible text into batches and supports up to 150 files and 180,000 characters per review. |
| Settings | Configures the provider, API endpoint, model, key, and interface language. |

## Screenshots

[Chat and code highlighting](docs/screenshots/mercury-chat.png) · [Project context](docs/screenshots/mercury-context.png)

## Data and privacy

- The provider configured in Settings receives your prompt and any code you confirm in the preview. Chat also sends up to 30 recent eligible messages from the active conversation. Test connection sends a short test prompt.
- Mercury limits attachments to eligible project files. It excludes common credential files and directories, such as `.env` and `.ssh`, and honors the project exclusions in Context. Review the preview to catch sensitive code before sending.
- API keys are stored in the IDE's PasswordSafe and scoped to the provider and Base URL. The IDE stores chat history and project exclusions in the project's workspace data. To clear chat history, use the chat menu in Mercury AI.
- Your provider's terms cover any data you send to its service. Clearing local history does not remove data already sent to a provider.

## Build and verify

- Java 17 toolchain, Gradle Wrapper 9.2.1, and Kotlin 2.2.21.
- Plugin ID `com.mercury.ai`. The build targets PyCharm 2023.3, platform build 233.
- Use `./gradlew test buildPlugin` on macOS and Linux, or `gradlew.bat test buildPlugin` on Windows. The plugin ZIP is in `build/distributions/`.
- Use `./gradlew runIde` for a PyCharm sandbox or `./gradlew runIde -PdevelopmentIde=idea` for IntelliJ IDEA.
- Use `./gradlew verifyPlugin` for the minimum and current versions of both IDEs configured in `build.gradle.kts`. CI starts Gradle on Java 21 for this job and makes the Java 17 compilation toolchain available. Override the newer targets with `-PcurrentPyCharm=<version>` or `-PcurrentIdea=<version>`.
- See [release notes](CHANGELOG.md) for the contents of the beta and [report issues on GitHub](https://github.com/mercury437/MercuryAI/issues).
