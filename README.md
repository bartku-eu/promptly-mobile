<p align="center">
  <img src="assets/branding/Promptly-1024.png" width="160" alt="Promptly Mobile logo">
</p>

<h1 align="center">Promptly Mobile</h1>

<p align="center">
  <strong>PL:</strong> Niezależna od dostawcy aplikacja AI chat na Androida — jedna rozmowa i jeden interfejs dla OpenAI, Gemini, Anthropic, OpenRouter i OpenCode.<br />
  <strong>EN:</strong> A provider-neutral AI chat app for Android — one conversation experience across OpenAI, Gemini, Anthropic, OpenRouter and OpenCode.
</p>

<p align="center">
  Status: <strong>RC</strong> (Release Candidate) · Build <strong>261227006</strong> · Android (Kotlin + Jetpack Compose)
</p>

## Zrzuty ekranu / Screenshots

Zrzuty z harnessu Robolectric + Roborazzi na JVM (411 × 891 dp, xxhdpi) / Screenshots from the Robolectric + Roborazzi JVM harness.

| Czat — ciemny / Chat dark | Czat z metrykami / Chat with metrics |
| :---: | :---: |
| <img src="docs/screenshots/rc-261227006/chat-empty-dark.png" width="250" alt="Empty chat dark"> | <img src="docs/screenshots/rc-261227006/chat-reasoning-metrics-light.png" width="250" alt="Chat reasoning metrics light"> |

| Galeria obrazów / Image gallery | Ustawienia / Settings |
| :---: | :---: |
| <img src="docs/screenshots/rc-261227006/chat-gallery-three-light.png" width="250" alt="Image gallery light"> | <img src="docs/screenshots/rc-261227006/settings-dark.png" width="250" alt="Settings dark"> |

| Workspace plików / File workspace | Edytor z podglądem / Editor with preview |
| :---: | :---: |
| <img src="docs/screenshots/rc-261227006/workspace-light.png" width="250" alt="Workspace light"> | <img src="docs/screenshots/rc-261227006/workspace-editor-default-preview-dark.png" width="250" alt="Workspace editor preview dark"> |

## Funkcje / Features

### Polski

- **Rozmowy i dostawcy:** pięciu dostawców (OpenAI, Gemini, Anthropic, OpenRouter, OpenCode) za adapterami; wybór modelu z wyszukiwaniem, filtrami i ulubionymi (długie naciśnięcie), oznaczenie aktywnego modelu.
- **Załączniki:** obrazy (JPEG/PNG/WebP), pliki tekstowe i PDF z lokalnym wyodrębnianiem tekstu; lokalny magazyn historii, zmian nazw, usuwania i czyszczenia danych.
- **Renderowanie wiadomości:** Markdown, bloki kodu z kolorowaniem składni, kopiowanie i pobieranie; edycja/ tworzenie plików tekstowych i Markdown przez AI z podglądem diff i zapisem nowej wersji lub nadpisaniem przez systemowy picker.
- **Obrazy:** zakładki Chat i Grafika w wyborze modelu; generowanie obrazów i edycja na podstawie referencji dla modeli obrazowych OpenAI, Gemini, OpenRouter i OpenCode, z potwierdzeniem szacowanego kosztu i pełnoekranową galerią.
- **Niezawodność:** usługa pierwszoplanowa utrzymująca generowanie w tle, automatyczne ponowienie przed pierwszym tokenem, ręczne ponowienie po częściowej odpowiedzi, opcjonalne powiadomienia o zakończeniu.
- **Interfejs:** Material 3, motywy jasny/ciemny/systemowy, historia w szufladzie, workspace plików, sekcja Autor w Ustawieniach, lokalizacja PL/EN.

### English

- **Chat and providers:** five providers (OpenAI, Gemini, Anthropic, OpenRouter, OpenCode) behind adapters; model picker with search, filters and favourites (long press), and a bold active model.
- **Attachments:** images (JPEG/PNG/WebP), plain-text files and PDFs with local text extraction; local history storage, rename, delete and clear-local-data actions.
- **Message rendering:** Markdown, syntax-highlighted code blocks, copy and download; AI editing/creation of text and Markdown files with diff preview and save-as-new-version or overwrite through the system picker.
- **Images:** Chat and Graphics tabs in the model picker; text-to-image generation and reference edits for OpenAI, Gemini, OpenRouter and OpenCode image models, with estimated cost confirmation and a full-screen gallery.
- **Reliability:** foreground service keeps generation alive in the background, one automatic retry before the first token, manual retry after partial output, optional completion notifications.
- **Interface:** Material 3, light/dark/system themes, drawer history, file workspace, Author section in Settings and PL/EN localization.

## Technologia / Tech stack

| Obszar / Area | Szczegóły / Details |
| --- | --- |
| Język / Language | Kotlin + Jetpack Compose, Material 3 |
| Android | `minSdk 26`, `targetSdk 36`, `compileSdk 37` |
| Build | Gradle Wrapper 9.7.1; Build ID `YYMMDDNNN` z `build-state.json` |
| Testy / Tests | Kotlin/JVM unit tests, Robolectric, Roborazzi screenshots, MockWebServer |
| Dane / Data | lokalny magazyn / local storage, Android Keystore dla sekretów / for secrets |

## Budowanie i testy / Build and tests

Wskaż SDK Androida przez `ANDROID_HOME` lub niewersjonowany `local.properties` (`sdk.dir=/workspace/android-sdk`). / Point `ANDROID_HOME` or an untracked `local.properties` at the Android SDK.

```bash
python3 tools/allocate_build_id.py --phase RC
./gradlew assembleDebug
./gradlew testDebugUnitTest
```

**PL:** Metadane builda są przydzielane przez `python3 tools/allocate_build_id.py` i odczytywane przez Gradle z `build-state.json`. Zrzuty testowe trafiają do `app/build/screenshots/`. Aplikacja jest w fazie RC; weryfikacja dostawców AI na żywo wymaga dostępu po stronie właściciela.

**EN:** Build metadata is allocated by `python3 tools/allocate_build_id.py` and read by Gradle from `build-state.json`. Test screenshots are written to `app/build/screenshots/`. The app is in RC; live AI-provider verification is owner-gated.

## Ograniczenia / Limitations

- **PL:** Weryfikacja na prawdziwym telefonie (systemowe paski, klawiatura, Keystore, TalkBack) oraz testy dostawców na żywo pozostają po stronie właściciela. Zrzuty JVM nie dowodzą działania na fizycznym urządzeniu.
- **EN:** Real-phone verification (system bars, keyboard, Keystore, TalkBack) and live provider tests remain owner-gated. JVM screenshots do not prove behaviour on a physical device.

## Dokumentacja / Documentation

[Project.md](Project.md) · [Release.md](Release.md) · [Structure.md](Structure.md) · [Github.md](Github.md) · [Design.md](Design.md) · [Environment.md](Environment.md) · [docs/screenshots/stage-4b/README.md](docs/screenshots/stage-4b/README.md)

## Licencja / License

MIT — zobacz [LICENSE](LICENSE). / MIT — see [LICENSE](LICENSE).

© 2026 Bartosz Kuźduba · [github.com/bartku-eu](https://github.com/bartku-eu)
