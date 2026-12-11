<p align="center">
  <img src="assets/branding/promptly-logo.jpg" width="160" alt="Promptly Mobile logo">
</p>

# Promptly Mobile

A provider-neutral AI chat application for Android. One conversation
experience across independent AI providers, with provider-specific behaviour
isolated behind adapters.

**Status:** Pre-Alpha. The visual foundation and the provider-neutral core are
in place: provider contract, capability model, account lifecycle, encrypted
credential storage, cached model catalogue and normalized errors. No real AI
provider is connected yet; a development mock provides deterministic streaming
for testing. No network permission is requested at this stage.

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
