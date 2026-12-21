# Specyfikacja paska formatowania edytora Markdown

Dokument opisuje zawartość, układ i zachowanie paska formatowania edytora
Markdown z aplikacji Promptly Mobile. Można go użyć jako specyfikacji do
wdrożenia analogicznego rozwiązania w Txtly.

## 1. Cel

Pasek formatowania jest pływającym, płaskim panelem nad polem edycji Markdown.
Ma dwa stany układu:

- **zwinięty** — jeden wiersz: 6 przewijanych akcji + stała ikona rozwijania w
  7. kolumnie,
- **rozwinięty** — dwa wiersze po 7 kolumn: pierwszy wiersz ma 6 akcji + ikonę
  zwijania w 7. kolumnie, drugi wiersz ma pozostałe 7 akcji.

Wszędzie używana jest ta sama siatka **7 równych kolumn**. Ikona rozwijania /
zwijania nigdy nie zmienia swojego miejsca w pierwszym wierszu.

## 2. Zawartość paska — kolejność elementów

13 akcji formatowania w kolejności czytania:

| # | Akcja | Ikona / etykieta | Zachowanie |
|---|-------|------------------|------------|
| 1 | Wytnij | `ContentCut` | Wycina zaznaczenie do schowka; nieaktywna bez zaznaczenia. |
| 2 | Kopiuj | `ContentCopy` | Kopiuje zaznaczenie do schowka; nieaktywna bez zaznaczenia. |
| 3 | Wklej | `ContentPaste` | Wstawia tekst ze schowka w miejscu kursora lub zastępuje zaznaczenie. |
| 4 | Pogrubienie | `FormatBold` / `B` | Owijka `**...**`; bez zaznaczenia wstawia parę znaczników i ustawia kursor między nimi. |
| 5 | Kursywa | `FormatItalic` / `I` | Owijka `*...*`; jak wyżej. |
| 6 | Nagłówek | `Title` / `H` | Przełącza poziom nagłówka w zaznaczonych liniach: `#` → `##` → `###` → brak. Puste linie bez zmian, wcięcie zachowane. |
| 7 | Lista punktowana | `FormatListBulleted` | Dodaje/usuwa prefiks `- ` w zaznaczonych liniach; puste linie pomijane, wcięcie zachowane. |
| 8 | Kod inline | `Code` / `<>` | Owijka `` `...` ``; jak bold/italic. |
| 9 | Link | `Link` | Wstawia `[etykieta](url)`: etykieta to zaznaczenie lub `text`, a `url` jest zaznaczane po wstawieniu. |
| 10 | Przekreślenie | `FormatStrikethrough` | Owijka `~~...~~`. |
| 11 | Lista numerowana | `FormatListNumbered` | Dodaje/usuwa numerację `1. `, `2. `, ... w zaznaczonych liniach. |
| 12 | Cytat | `FormatQuote` | Dodaje/usuwa prefiks `> ` w zaznaczonych liniach. |
| 13 | Blok kodu | tekst ```` ``` ```` | Wstawia ogrodzenie kodu: ```` ```\n<zaznaczenie>\n``` ```` i ustawia kursor wewnątrz bloku. |
| 14 | Rozwiń / zwiń | `UnfoldMore` / `UnfoldLess` | Przełącza między 1 a 2 wierszami; nie jest akcją formatowania tekstu. |

Uwagi do akcji list i nagłówków:

- operacje działają na pełnych liniach objętych zaznaczeniem,
- jeśli wszystkie niepuste linie mają już dany prefiks, akcja go usuwa
  (przełączanie),
- wcięcie na początku linii jest zachowywane.

## 3. Siatka i wymiary

- Panel ma zaokrąglenie **26 dp**, wewnętrzny padding **4 dp** w poziomie i
  pionie.
- Wewnętrzna szerokość siatki = szerokość panelu − 8 dp.
- **Szerokość komórki** = wewnętrzna szerokość / 7.
- Wysokość wiersza: **40 dp**.
- Odstęp między wierszami w trybie rozwiniętym: **2 dp**.
- Przycisk ikony: **38 × 38 dp**, wyśrodkowany w komórce.
- Ikona: **18 dp**.
- Ikona bloku kodu to tekst ` ``` ` w foncie monospace, `labelSmall`, bold.
- Wewnętrzny padding panelu i wysokość wiersza są stałe; komórki siatki
  wypełniają całą dostępną szerokość.

## 4. Wygląd panelu

- Płaskie, **w pełni kryjące** tło `MaterialTheme.colorScheme.surface`
  (bez przezroczystości).
- `shadowElevation = 0.dp` — **bez cienia**.
- Delikatna ramka: `1 dp`, `outlineVariant` z alpha `0.55`.
- Kolor ikon: `onSurface`; aktywna ikona rozwijania (tryb 2 wierszy):
  `primary`.
- Brak twardo zakodowanych kolorów — wszystko z motywu Material 3, działa w
  Light i Dark.

## 5. Tryb zwinięty — 1 wiersz

Układ poziomy 7 kolumn:

- kolumny **1–6**: przewijany poziomo obszar z 13 akcjami,
- kolumna **7**: stała ikona rozwijania (`UnfoldMore`),
- szerokość viewportu przewijania = `6 × szerokość komórki`,
- każda akcja w przewijanym wierszu ma szerokość równą szerokości komórki
  siatki (nie 40 dp), żeby pozycje zgadzały się z siatką 7 kolumn,
- viewport ma `clipToBounds`, więc ikony są ucinane na krawędzi viewportu.

### Separator

- Pionowa linia **1 dp × 20 dp**, kolor `outlineVariant` z alpha `0.45`.
- Jest rysowany **jako nakładka** dokładnie na granicy między kolumną 6 a 7
  (w istniejącej przerwie między ikonami).
- Nie zajmuje miejsca w layoucie, nie zmienia szerokości komórek i nie
  przesuwa żadnej ikony.

### Przewijanie i dosuwanie (snap)

- Przewijane jest 13 akcji; po przewinięciu można zobaczyć wszystkie.
- Po zakończeniu przewijania (brak `isScrollInProgress`) poczekaj ~40 ms i
  dosuń offset do najbliższej wielokrotności szerokości komórki
  (`animateScrollTo`).
- Dzięki temu w spoczynku widać tylko **całe ikony** — żadna ikona nie jest
  ucięta w połowie.
- Jeśli użytkownik zacznie nowe przewijanie w trakcie animacji dosuwania,
  przerwij animację i nie anuluj obserwatora przewijania.
- Ikona rozwijania w kolumnie 7 jest poza obszarem przewijania i nigdy się nie
  przesuwa.

## 6. Tryb rozwinięty — 2 wiersze, siatka 7 × 2

Po tapnięciu ikony rozwijania:

- **wiersz 1:** akcje 1–6 + ikona zwijania (`UnfoldLess`, kolor `primary`) w
  7. kolumnie — dokładnie te same pozycje i wymiary co w trybie zwiniętym,
- **wiersz 2:** akcje 7–13 w siedmiu równych kolumnach,
- oba wiersze używają tej samej szerokości komórki i tych samych pozycji
  kolumn,
- brak separatora w drugim wierszu (separator pozostaje między kolumną 6 a 7
  pierwszego wiersza),
- ikona zwijania pozostaje w pierwszym wierszu w 7. kolumnie i nie przeskakuje.

Po wejściu w tryb 2 wierszy offset przewijania wraca do 0, żeby pierwszy wiersz
zawsze pokazywał pierwsze 6 akcji.

## 7. Animacja

- Rozwijanie: drugi wiersz wysuwa się **w dół** pod nieruchomym pierwszym
  wierszem (clip + expand od góry, czas ~220 ms) z delikatnym `fadeIn` (~180 ms).
- Zwijanie: drugi wiersz zwija się do góry (~180 ms) z `fadeOut` (~120 ms).
- Pierwszy wiersz nie jest podmieniany, nie przesuwa się i nie ma crossfade —
  jego ikony pozostają w tych samych miejscach przez całą animację.
- Wysokość panelu rośnie/maleje w dół wraz z animacją drugiego wiersza.

## 8. Zachowanie względem edytora

- Pasek jest nakładką przy górnej krawędzi edytora (`zIndex` nad treścią),
  wyśrodkowaną poziomo, z marginesem **8 dp** od lewej/prawej i **8 dp** od
  góry.
- Treść edytora przewija się pod paskiem, dlatego edytor musi mieć górny
  odstęp na treść:
  - tryb 1 wiersza: ~60 dp,
  - tryb 2 wierszy: ~112 dp.
- Wysokość linii edytora = `fontSize × 1.45`; odstęp można realizować jako
  liczbę pustych linii `ceil(clearance / lineHeight)` (minimum 2) w
  transformacji wizualnej pola tekstowego oraz w placeholderze.

## 9. Zapis i udostępnienie ustawienia

- Stan paska: `SCROLL` (1 wiersz, domyślny) lub `TWO_ROWS` (2 wiersze).
- Wybór jest zapisywany trwale (np. w DataStore / SharedPreferences) i
  przywracany po restarcie.
- Ta sama opcja jest dostępna w Ustawieniach: `Edytor → Pasek formatowania`,
  z wyborem `Przewijany` / `Dwa wiersze`.
- Zmiana z poziomu ikony na pasku i z Ustawień korzysta z tego samego stanu i
  od razu aktualizuje edytor.

## 10. Dostępność

- Ikony mają opisowe `contentDescription` (np. Wytnij, Kopiuj, Wklej,
  Pogrubienie, Kursywa, Nagłówek, Lista punktowana, Kod inline, Link,
  Przekreślenie, Lista numerowana, Cytat, Blok kodu).
- Ikona rozwijania ma dynamiczny opis:
  - zwinięty: `Rozwiń do dwóch wierszy` / `Expand to two rows`,
  - rozwinięty: `Zwiń do jednego wiersza` / `Collapse to one row`.
- Wytnij i Kopiuj są nieaktywne, gdy nie ma zaznaczenia.
- Przyciski mają widoczny stan aktywny/nieaktywny.

## 11. Kryteria akceptacji / testy

1. Zwinięty pasek pokazuje 6 pierwszych akcji + stałą ikonę rozwijania w
   7. kolumnie.
2. Separator jest widoczny między 6. a 7. kolumną, nie przesuwa ikon i nie
   zmienia szerokości komórek.
3. Przewinięcie do końca pokazuje ostatnie akcje; po zatrzymaniu żadna ikona
   nie jest ucięta; ikona rozwijania nie zmienia położenia.
4. Tapnięcie rozwijania pokazuje 2 wiersze po 7 kolumn (wiersz 1: 6 akcji +
   zwijanie, wiersz 2: 7 pozostałych akcji).
5. Po rozwinięciu pozycje wszystkich ikon pierwszego wiersza i ikony
   rozwijania są identyczne jak przed rozwinięciem.
6. Kolumny drugiego wiersza są wyrównane 1:1 z kolumnami pierwszego wiersza.
7. Tapnięcie zwijania wraca do 1 wiersza, a ikona rozwijania pozostaje
   widoczna i na swoim miejscu.
8. Układ mieści się na szerokości 320 dp.
9. Działa w Light i Dark oraz w języku polskim i angielskim.
10. Stan paska jest zapamiętywany i zsynchronizowany z Ustawieniami.
11. Wszystkie akcje formatowania poprawnie modyfikują zaznaczenie/linie i
    respektują stan przycisków Wytnij/Kopiuj.

## 12. Implementacja referencyjna w Promptly Mobile

- `app/src/main/java/bartku/promptly/mobile/feature/chat/MarkdownEditor.kt`
  — `MarkdownFormattingToolbar`, `MarkdownEditorPane`, `EditorToolbarAction`.
- `app/src/main/java/bartku/promptly/mobile/data/settings/SettingsRepository.kt`
  — `EditorToolbarLayout`, zapis w DataStore.
- `app/src/main/java/bartku/promptly/mobile/feature/settings/SettingsScreen.kt`
  — opcja `Edytor → Pasek formatowania`.
- Testy UI i zrzuty:
  `app/src/test/java/bartku/promptly/mobile/feature/chat/ScreenScreenshotTest.kt`.
