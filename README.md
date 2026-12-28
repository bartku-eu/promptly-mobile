<p align="center">
  <img src="assets/branding/Promptly-1024.png" width="160" alt="Promptly Mobile logo">
</p>

<h1 align="center">Promptly Mobile</h1>

<p align="center">
  A provider-neutral AI chat app for Android — one conversation experience across OpenAI, Gemini, Anthropic, OpenRouter and OpenCode.
</p>

<p align="center">
  Status: <strong>RC</strong> (Release Candidate) · Build <strong>261227006</strong> · Android (Kotlin + Jetpack Compose)
</p>

<p align="center">
  <a href="README.pl.md">Polski</a>
</p>

## Screenshots

Screenshots from the Robolectric + Roborazzi JVM harness (411 × 891 dp, xxhdpi).

| Chat — dark | Chat with metrics |
| :---: | :---: |
| <img src="docs/screenshots/rc-261227006/chat-empty-dark.png" width="250" alt="Empty chat dark"> | <img src="docs/screenshots/rc-261227006/chat-reasoning-metrics-light.png" width="250" alt="Chat reasoning metrics light"> |

| Image gallery | Settings |
| :---: | :---: |
| <img src="docs/screenshots/rc-261227006/chat-gallery-three-light.png" width="250" alt="Image gallery light"> | <img src="docs/screenshots/rc-261227006/settings-dark.png" width="250" alt="Settings dark"> |

| File workspace | Editor with preview |
| :---: | :---: |
| <img src="docs/screenshots/rc-261227006/workspace-light.png" width="250" alt="Workspace light"> | <img src="docs/screenshots/rc-261227006/workspace-editor-default-preview-dark.png" width="250" alt="Workspace editor preview dark"> |

## Features

- **Chat and providers:** five providers (OpenAI, Gemini, Anthropic, OpenRouter, OpenCode) behind adapters; model picker with search, filters and favourites (long press), and a bold active model.
- **Attachments:** images (JPEG/PNG/WebP), plain-text files and PDFs with local text extraction; local history storage, rename, delete and clear-local-data actions.
- **Message rendering:** Markdown, syntax-highlighted code blocks, copy and download; AI editing/creation of text and Markdown files with diff preview and save-as-new-version or overwrite through the system picker.
- **Images:** Chat and Graphics tabs in the model picker; text-to-image generation and reference edits for OpenAI, Gemini, OpenRouter and OpenCode image models, with estimated cost confirmation and a full-screen gallery.
- **Reliability:** foreground service keeps generation alive in the background, one automatic retry before the first token, manual retry after partial output, optional completion notifications.
- **Interface:** Material 3, light/dark/system themes, drawer history, file workspace, Author section in Settings and PL/EN localization.

## Tech stack

| Area | Details |
| --- | --- |
| Language | Kotlin + Jetpack Compose, Material 3 |
| Android | `minSdk 26`, `targetSdk 36`, `compileSdk 37` |
| Build | Gradle Wrapper 9.7.1; Build ID `YYMMDDNNN` from `build-state.json` |
| Tests | Kotlin/JVM unit tests, Robolectric, Roborazzi screenshots, MockWebServer |
| Data | local storage, Android Keystore for secrets |

## Build and tests

Point `ANDROID_HOME` or an untracked `local.properties` at the Android SDK.

```bash
python3 tools/allocate_build_id.py --phase RC
./gradlew assembleDebug
./gradlew testDebugUnitTest
```

Build metadata is allocated by `python3 tools/allocate_build_id.py` and read by Gradle from `build-state.json`. Test screenshots are written to `app/build/screenshots/`. The app is in RC; live AI-provider verification is owner-gated.

## Limitations

- Real-phone verification (system bars, keyboard, Keystore, TalkBack) and live provider tests remain owner-gated. JVM screenshots do not prove behaviour on a physical device.

## Documentation

[Project.md](Project.md) · [Release.md](Release.md) · [Structure.md](Structure.md) · [Github.md](Github.md) · [Design.md](Design.md) · [Environment.md](Environment.md) · [docs/screenshots/stage-4b/README.md](docs/screenshots/stage-4b/README.md)

## License

MIT — see [LICENSE](LICENSE).

© 2026 Bartosz Kuźduba · [github.com/bartku-eu](https://github.com/bartku-eu)
