<p align="center">
  <img src="assets/branding/Promptly-1024.png" width="160" alt="Promptly Mobile logo">
</p>

# Promptly Mobile

A provider-neutral AI chat application for Android. One conversation
experience across independent AI providers, with provider-specific behaviour
isolated behind adapters.

**Status:** RC candidate. The application shell, provider-neutral core, all five
planned providers, attachments, persistent local history and rich message
rendering are implemented. Supported attachment paths are images
(JPEG/PNG/WebP), plain-text files and PDFs extracted locally to text.
Conversations, messages, attachment metadata and image files are stored on the
device; rename, delete and clear-local-data actions are available. Assistant
and user messages render Markdown with syntax-highlighted code blocks, copy and
download actions. Models can be favourited with a long press; the selected model
is shown in bold. The temporary demo model is gone; a model must be selected
before sending. A foreground service keeps generation alive while the app is in
the background, with one automatic retry before the first token and a manual
retry after partial output. Optional completion notifications and their content
mode are configured in Settings. The model picker has Chat and Graphics tabs;
OpenAI, Gemini, OpenRouter and OpenCode image models support text-to-image and
reference edits, with estimated cost confirmation and a full-screen zoomable
gallery. Text, Markdown, code and PDF-derived text files can
be edited or created with AI, reviewed as a diff, and saved as a new version or
overwritten through the system picker. Settings also include an author section.
A development mock provider remains for deterministic testing. Live provider
verification is still owner-gated.

## Development

- Kotlin + Jetpack Compose, Material 3
- Android `minSdk 26`, `targetSdk 36`, `compileSdk 37`
- Gradle Wrapper 9.7.1

```bash
./gradlew assembleDebug
./gradlew testDebugUnitTest
```

Set the Android SDK path in an untracked `local.properties`:

```properties
sdk.dir=/path/to/android-sdk
```

Build metadata is allocated with `python3 tools/allocate_build_id.py` and read
from `build-state.json` by Gradle.
