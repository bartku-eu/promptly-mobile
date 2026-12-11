<p align="center">
  <img src="assets/branding/promptly-logo.jpg" width="160" alt="Promptly Mobile logo">
</p>

# Promptly Mobile

A provider-neutral AI chat application for Android. One conversation
experience across independent AI providers, with provider-specific behaviour
isolated behind adapters.

**Status:** Pre-Alpha. The application shell, provider-neutral core and all five
planned providers are in place. OpenRouter, OpenAI, Anthropic, Gemini and
OpenCode support API-key accounts, model discovery, streaming chat, stop,
normalized errors and reasoning-effort mapping where the provider exposes it.
A development mock provider remains available for deterministic testing.
Attachments and persistent history are the next stages.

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
