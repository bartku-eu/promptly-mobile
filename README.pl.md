<p align="center">
  <img src="assets/branding/Promptly-1024.png" width="160" alt="Logo Promptly Mobile">
</p>

<h1 align="center">Promptly Mobile</h1>

<p align="center">
  Niezależna od dostawcy aplikacja AI chat na Androida — jedna rozmowa i jeden interfejs dla OpenAI, Gemini, Anthropic, OpenRouter i OpenCode.
</p>

<p align="center">
  Status: <strong>RC</strong> (Release Candidate) · Build <strong>261227006</strong> · Android (Kotlin + Jetpack Compose)
</p>

<p align="center">
  <a href="README.md">English</a>
</p>

## Zrzuty ekranu

Zrzuty z harnessu Robolectric + Roborazzi na JVM (411 × 891 dp, xxhdpi).

| Czat — ciemny | Czat z metrykami |
| :---: | :---: |
| <img src="docs/screenshots/rc-261227006/chat-empty-dark.png" width="250" alt="Pusty czat w ciemnym motywie"> | <img src="docs/screenshots/rc-261227006/chat-reasoning-metrics-light.png" width="250" alt="Czat z metrykami rozumowania w jasnym motywie"> |

| Galeria obrazów | Ustawienia |
| :---: | :---: |
| <img src="docs/screenshots/rc-261227006/chat-gallery-three-light.png" width="250" alt="Galeria obrazów w jasnym motywie"> | <img src="docs/screenshots/rc-261227006/settings-dark.png" width="250" alt="Ustawienia w ciemnym motywie"> |

| Workspace plików | Edytor z podglądem |
| :---: | :---: |
| <img src="docs/screenshots/rc-261227006/workspace-light.png" width="250" alt="Workspace plików w jasnym motywie"> | <img src="docs/screenshots/rc-261227006/workspace-editor-default-preview-dark.png" width="250" alt="Edytor workspace z podglądem w ciemnym motywie"> |

## Funkcje

- **Rozmowy i dostawcy:** pięciu dostawców (OpenAI, Gemini, Anthropic, OpenRouter, OpenCode) za adapterami; wybór modelu z wyszukiwaniem, filtrami i ulubionymi (długie naciśnięcie), oznaczenie aktywnego modelu.
- **Załączniki:** obrazy (JPEG/PNG/WebP), pliki tekstowe i PDF z lokalnym wyodrębnianiem tekstu; lokalny magazyn historii, zmian nazw, usuwania i czyszczenia danych.
- **Renderowanie wiadomości:** Markdown, bloki kodu z kolorowaniem składni, kopiowanie i pobieranie; edycja/tworzenie plików tekstowych i Markdown przez AI z podglądem diff i zapisem nowej wersji lub nadpisaniem przez systemowy picker.
- **Obrazy:** zakładki Chat i Grafika w wyborze modelu; generowanie obrazów i edycja na podstawie referencji dla modeli obrazowych OpenAI, Gemini, OpenRouter i OpenCode, z potwierdzeniem szacowanego kosztu i pełnoekranową galerią.
- **Niezawodność:** usługa pierwszoplanowa utrzymująca generowanie w tle, automatyczne ponowienie przed pierwszym tokenem, ręczne ponowienie po częściowej odpowiedzi, opcjonalne powiadomienia o zakończeniu.
- **Interfejs:** Material 3, motywy jasny/ciemny/systemowy, historia w szufladzie, workspace plików, sekcja Autor w Ustawieniach, lokalizacja PL/EN.

## Technologia

| Obszar | Szczegóły |
| --- | --- |
| Język | Kotlin + Jetpack Compose, Material 3 |
| Android | `minSdk 26`, `targetSdk 36`, `compileSdk 37` |
| Build | Gradle Wrapper 9.7.1; Build ID `YYMMDDNNN` z `build-state.json` |
| Testy | Kotlin/JVM unit tests, Robolectric, zrzuty Roborazzi, MockWebServer |
| Dane | lokalny magazyn, Android Keystore dla sekretów |

## Budowanie i testy

Wskaż SDK Androida przez `ANDROID_HOME` lub niewersjonowany `local.properties` (`sdk.dir=/workspace/android-sdk`).

```bash
python3 tools/allocate_build_id.py --phase RC
./gradlew assembleDebug
./gradlew testDebugUnitTest
```

Metadane builda są przydzielane przez `python3 tools/allocate_build_id.py` i odczytywane przez Gradle z `build-state.json`. Zrzuty testowe trafiają do `app/build/screenshots/`. Aplikacja jest w fazie RC; weryfikacja dostawców AI na żywo wymaga dostępu po stronie właściciela.

## Ograniczenia

- Weryfikacja na prawdziwym telefonie (systemowe paski, klawiatura, Keystore, TalkBack) oraz testy dostawców na żywo pozostają po stronie właściciela. Zrzuty JVM nie dowodzą działania na fizycznym urządzeniu.

## Dokumentacja

[Project.md](Project.md) · [Release.md](Release.md) · [Structure.md](Structure.md) · [Github.md](Github.md) · [Design.md](Design.md) · [Environment.md](Environment.md) · [docs/screenshots/stage-4b/README.md](docs/screenshots/stage-4b/README.md)

## Licencja

MIT — zobacz [LICENSE](LICENSE).

© 2026 Bartosz Kuźduba · [github.com/bartku-eu](https://github.com/bartku-eu)
