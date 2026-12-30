# Roadmap and pending work

## Current status

Implemented and checkpointed:

- Stage 1 — visual foundation
- Stage 2 — provider foundation, accounts, secure credentials, model catalogue
- Stage 3 — OpenRouter
- Stage 4A — OpenAI
- Stage 4B — Anthropic
- Stage 4C — Gemini
- Stage 4D — OpenCode Console (Go intentionally excluded)
- Stage 5 — attachments (images, text files, locally extracted PDF text)
- Stage 6 — persistent history, rename/delete, clear-local-data
- Stage 7 — rich message rendering, syntax-highlighted code, copy/download
- Stage 8 — model favourites, demo-model removal, no-model state
- Stage 9 — Beta polish: final branding, author section
- Stage 10 — reliable background generation
- Stage 11 — response notifications
- Stage 12 — model list polish
- Stage 14 — image generation (OpenAI, Gemini)
- Stage 15 — file editing dialog (superseded by chat file cards)
- Stage 16 — OpenRouter/OpenCode images, full-screen gallery, expanded options
- Stage 17 — background generation across chats, history kinds, new-graphics menu
- Stage 18 — chat-driven file creation and editing with saveable file cards
- Stage 19 — responsive image gallery in chat bubbles
- Stage 20 — square reference tiles in the image composer
- Stage 21 — typing-dot animation and conversation-aware notification clearing
- Stage 22 — per-conversation web search and icon-only effort control
- Stage 23 — stable reading position while responses stream
- Stage 24 — OpenAI Responses web search and capability visibility
- Stage 25 — clean welcome screen without canned prompts
- Stage 26 — xAI Grok image edits and theme-aware icon gradients
- Stage 27 — compact composer keeps only essentials
- Stage 28 — Android app-icon shortcuts
- Stage 29 — blue shortcut icons with day/night shades
- Stage 30 — smaller, clearer shortcut glyphs and transparent image cutouts
- Stage 31 — opaque shortcut backgrounds and cache-safe shortcut IDs
- Stage 32 — shortcut icons aligned to 48/44/24 dp guidelines
- Stage 33 — larger shortcut glyphs for Samsung launcher scaling
- Stage 34 — four final shortcuts with Edit graphics
- Stage 35 — Maps-style transparent shortcut glyphs
- Stage 36 — optical sizing of shortcut glyphs
- Stage 47 — switching from graphics conversation to text chat
- Stage 48 — image context across image and text models
- Stage 49 — image generation tool calling from text chat
- Stage 50 — PDF document generation from chat with conversation images
- Stage 51 — contextual graphics chat with intent routing and per-chat image settings
- Stage 52 — dedicated graphics task models and per-request model selection
- Stage 53 — provider attribution and native-provider priority for generated images
- Stage 54 — conversation image references for chat image tool calls
- Stage 55 — simplified About section with bottom build footer
- Stage 56 — simplified Settings models area with refresh popup
- Stage 57 — collapsible notification details and aligned Settings buttons
- Stage 58 — Settings polish: collapsible effort, inline rows, privacy styling and short refresh label
- Stage 59 — remove internal `[Generated image]` marker leakage
- Stage 60 — collapsible theme and language selectors
- Stage 61 — Settings grouping: Notifications above combined Appearance and language
- Stage 62 — Settings sections: Chat and Graphics with merged web search and effort
- Stage 63 — Descriptive Reasoning effort row with trailing current value
- Stage 64 — OpenRouter dynamic image model catalogue with capabilities and references
- Stage 65 — Gemini/Imagen dynamic image catalogue and Imagen predict support
- Stage 66 — OpenAI dynamic image model discovery and DALL-E profiles
- Stage 67 — OpenCode dynamic image model discovery and family profiles
- Stage 68 — Two-dimensional image pricing and OpenRouter endpoint price lookup
- Stage 69 — Unique timestamped names for generated images
- Stage 70 — Animated sidebar speed dial FAB with blur and dim
- Stage 71 — Rounded-rectangle main FAB with animateContentSize transition
- Stage 72 — White X icon in expanded speed-dial FAB
- Stage 73 — Model sheet pinned current model and expandable search above tabs
- Stage 74 — Model sheet provider filter chips with header toggle
- Stage 75 — Centered overlay web-search notice without layout shift
- Stage 76 — Conversation search, pinned conversations and history filters
- Stage 77 — Persistent composer drafts and last-conversation restore
- Stage 78 — Regenerate last response and edit last user message
- Stage 79 — Share sheet (images, PDF, files, Markdown) and conversation export
- Stage 80 — Response tokens, duration and estimated cost
- Stage 81 — Optional session-only reasoning preview
- Stage 82 — Markdown editor with preview from file cards and workspace
- Stage 83 — On-device file workspace with search and sharing
- Stage 84 — Multiple sidebar drafts, message tap/long-press actions and TXTly-style Markdown editor
- Stage 85 — Editor FAB actions: preview toggle, search, save/export, appearance, favorites, rename and delete
- Stage 86 — Full-window blur, unified editor background, header search and workspace favorites filter
- Stage 87 — Editor formatting toolbar: snapping scroll, pinned settings gear and two-row layout
- Stage 88 — Cold-start draft restore and new chat when composer is empty
- Stage 89 — Opaque Markdown toolbar with animated extend toggle and sidebar header pin filter
- Stage 90 — Flat Markdown toolbar and stable slide-down two-row animation
- Stage 91 — Editor toolbar with trailing extend action and 7×2 grid
- Stage 92 — Seven-column toolbar grid with fixed extend toggle and slide-down second row
- Stage 93 — Txtly-style editor FAB action menu colors
- Stage 94 — Search keeps current preview/edit mode
- Stage 95 — Markdown preview by default and unsaved changes guard
- Stage 96 — Provider tool schema and reasoning compatibility
- Stage 97 — AI response appearance setting: classic, expanded bubbles and plain mode
- Stage 98 — AI response style margin parity and classic user bubbles
- Stage 99 — Ollama Cloud API provider
- Stage 100 — Neutral image tool description instead of hardcoded provider priority
- Stage 101 — Preserve Gemini thought signatures across tool-call rounds
- Stage 102 — Developer name and links in Settings
- Stage 103 — About card follows Txtly layout
- Stage 104 — Two-panel Information and Author cards in Portside style
- Stage 105 — Promptly mark centered above the app name

Phase: **RC**. Candidate Build `261230013` (`versionCode` 267) is ready for device
testing. The official release-signed APK, `Releases/PromptlyMobile-RC-261230013/`
and `rc-261230013` tag require the owner's release keystore and acceptance.

## Stage 7 — Rich message rendering

Status: **implemented** in Build `261212015` (Pre-Alpha). Still awaiting the
owner's real-device check.

### Scope

- Render assistant and user messages as Markdown instead of plain text.
- CommonMark subset: paragraphs, headings, bold/italic, strikethrough, lists,
  blockquotes, inline code, fenced code blocks, links and tables.
- Syntax highlighting for fenced code blocks with a language hint.
- Code blocks: monospace, horizontal scrolling, light/dark theme-aware colours,
  readable at large font scales.
- Code block toolbar in the top-right corner:
  - language label on the left (for example `html`, `cs`, `yaml`, `js`);
  - **Copy** action that copies the exact code without the fences;
  - **Download** action that opens Android's system file picker with a suggested
    filename and MIME type, so the user saves the snippet as a real file;
  - feedback after copy/download, accessible content descriptions and 48 dp
    targets;
  - actions are shown only when the fenced block is complete; while streaming a
    partial block, the toolbar is hidden until the closing fence.
- Suggested file mapping (unknown languages fall back to `.txt` / `text/plain`):
  `html` → `.html` / `text/html`, `css` → `.css` / `text/css`,
  `js`/`javascript` → `.js` / `text/javascript`, `ts` → `.ts`,
  `json` → `.json` / `application/json`, `yaml`/`yml` → `.yaml` / `application/yaml`,
  `cs` → `.cs`, `kt`/`kotlin` → `.kt`, `java` → `.java`,
  `py`/`python` → `.py`, `sh`/`bash` → `.sh`, `sql` → `.sql`,
  `xml` → `.xml` / `application/xml`, `md`/`markdown` → `.md` / `text/markdown`,
  `txt` → `.txt` / `text/plain`.
- Downloads use the Storage Access Framework (`CreateDocument`); no broad storage
  permission and no silent write to shared storage. Suggested filenames are
  fixed and sanitized; downloaded content is never executed.
- Copy and download operate on the raw model output only; no HTML or JavaScript
  execution.
- Streaming: render partial Markdown without flicker; re-parsing is sampled at a
  fixed cadence while tokens arrive and snaps to the final text when streaming
  stops.
- Links are only opened by an explicit tap, and only for `http`, `https` and
  `mailto` URLs. No automatic opening.
- No HTML or JavaScript rendering, no WebView, no remote images.
- Treat model output as untrusted input; unsafe link schemes stay plain text and
  code stays inert.
- Provider, domain and persistence layers are unchanged.

### Implementation decisions

- A small in-repository parser and highlighter were chosen over a third-party
  Markdown library. This avoids an unverified dependency and licence, keeps the
  APK small and makes streaming behaviour and security review explicit.
- New code lives in `feature/chat/markdown/`:
  `MarkdownModels`, `MarkdownParser`, `SyntaxHighlighter`, `CodeFileTypes` and
  `MarkdownText` (Compose renderer).
- The highlighter recognises comments, strings, numbers, keywords and literals
  for Kotlin, Java, C#, JavaScript/TypeScript, Python, shell, SQL, C/C++, Go,
  Rust, HTML/XML, CSS, JSON and YAML. Unknown languages render as plain text.
- Syntax colours use existing Material roles (primary, secondary, tertiary,
  onSurfaceVariant), so Light and Dark themes stay consistent.

### Verification

- Unit tests for Markdown parsing, language handling, highlighting and
  language-to-extension/MIME mapping.
- Tests for code block copy.
- Screenshot tests for Light/Dark, compact width, tables, lists, headings, long
  code blocks, the code block toolbar and a partially streamed code fence.
- Owner real-device check of selection, copy, the download picker and TalkBack
  remains pending.

## Stage 8 — Beta entry

Status: **implemented** in Build `261212022`. The Beta candidate includes:

- model favourites persisted in DataStore; long-press adds or removes a star and
  sorts favourite rows to the top, including search results;
- the Pre-Alpha demo model removed from the production registry and UI;
- explicit “No model selected” state; sending prompts the user to choose a
  model or connect a provider;
- existing demo conversations remain readable but do not restore a demo model;
- Development mock kept for testing without live keys.

## Stage 9 — Beta polish

Status: **branding and author section implemented** in Build `261212022`; stylistic audit pending.

- Final branding: `assets/branding/Promptly-1024.png` now drives the launcher
  icon (legacy, round, adaptive, monochrome), the Android 12 splash icon and the
  in-app mark / sidebar.
- Author section in Settings: BARTKU Dev Studio, social row and copyright.
  GitHub is active; Pinterest, Facebook and X are inactive placeholders that
  show a “coming soon” message until real URLs are supplied.
- Pending: stylistic audit pass after the owner's Beta device test.
- Startup smoke test now covers the `Application` ViewModel constructor used by
  `AndroidViewModelFactory`; a missing constructor caused an immediate crash
  after the splash screen in Build `261212019`.

## Stage 10 — Reliable background generation

Status: **implemented** in Build `261212022`.

- Foreground `dataSync` service with a low-importance “Generating response…”
  notification, active only while a response is being generated.
- Android 13+ notification permission is requested from Settings; no runtime
  prompt on first send.
- `IOException` handling now distinguishes DNS/connect failures, timeouts and
  interrupted streams instead of showing “No network” for every socket error.
- A trailing connection error after a finish marker completes successfully
  instead of discarding the response.
- One automatic retry before the first token; manual “Try again” after partial
  text. Retry reuses the same user message and never duplicates it.
- Debug logcat keeps the exception class only; prompts, keys and response text
  are not logged.

## Stage 11 — Response notifications

Status: **implemented** in Build `261212022`.

- Completion notification only while the app is in the background.
- Notification tap opens the matching conversation.
- Settings section with a switch and four content modes: no AI content,
  conversation name, short preview and full response.
- Separate `response_ready` channel and private lock-screen version; no AI text
  in the public notification.
- Notification permissions, channel state and a route to system settings.
- Completion notifications are suppressed while the user is in the app.

## Stage 12 — Model list polish

Status: **implemented** in Build `261212022`.

- Selected model row no longer shows a checkmark.
- Selected model name is bold; selection background, border and favourite star
  remain.
- Rows expose an accessibility “selected” state.

## Stage 14 — Image generation

Status: **OpenAI and Gemini implemented** in Build `261212031`.

- Model picker tabs `Chat` and `Graphics`; each tab remembers its own model.
- Selecting an image model switches the composer to image mode without changing
  the chat model.
- The image composer starts compact, expands on focus and collapses on an
  outside tap.
- OpenAI Images API (`gpt-image-2.5/2.6 Flare/Sunburst`) and Gemini Nano Banana
  models, including reference images.
- Aspect/size/quality options, estimated cost and confirmation above $0.10.
- Generated images are stored in the conversation and can be saved via SAF.
- Foreground service and completion notifications are reused.
- OpenRouter and OpenCode image models are not implemented yet.

## Stage 15 — File editing and creation

Status: **superseded** in Build `261216001` by Stage 18.

- The separate “Edit with AI” chip, “Create file with AI” menu item and edit
  dialog were removed.
- File work now happens in normal chat: attach a file, ask for the change and
  save the returned file card.
- The old sentinel-block parser, diff view and overwrite flow were removed.

## Stage 16 — Image breadth

Status: **implemented** in Build `261212035`.

- OpenRouter image models via `POST /api/v1/images`.
- OpenCode Console image models via its native OpenAI, Gemini and xAI endpoints,
  with a price warning for GPT Image.
- Full-screen image viewer with pinch-to-zoom, pan, double-tap reset, save and
  edit.
- Expanded aspect, size and quality options, including OpenAI mapped sizes and
  Gemini 0.5K/8K tiers where supported.
- Gallery thumbnails now open the full-screen viewer; generated images can be
  saved or reused as references.
- Static curated OpenRouter/OpenCode image lists are used for now; dynamic
  OpenRouter catalogue refresh remains a later refinement.

## Stage 17 — Background generation and conversation kinds

Status: **implemented** in Build `261212038`.

- Chat and image generation now run per conversation; switching chats, opening
  history or starting a new chat no longer cancels another conversation's work.
- Several conversations can generate at the same time, including an image in
  one chat while another chat streams a text answer.
- Image assistant messages are persisted as streaming placeholders, so a
  conversation reopened mid-generation shows its progress and completion.
- The foreground service stays active until the last running generation ends.
- Stop and delete act only on the selected conversation.
- The history drawer shows an animated three-dot indicator while a conversation
  generates text or an image.
- History rows show a cloud icon for text chats, an image icon for graphics
  chats and a mixed chat/image icon when both content kinds exist.
- Conversation content flags are stored in the database; existing conversations
  fall back to their last model for the initial icon.
- Long-pressing the new-chat button opens **New chat** / **New graphics**.
  New graphics keeps the last image model and opens the model picker
  automatically when no image model is available.
- Provider `InvalidRequest` failures keep a sanitised provider message, and
  OpenAI image edits retry once with a minimal payload before reporting the
  reason. Provider failures stay in the message bubble instead of leaking into
  the composer of a new chat.

## Stage 18 — Files returned in chat

Status: **implemented** in Build `261216001`.

- The composer plus button now opens the attachment picker directly; it no
  longer shows an “Attach file / Create file with AI” menu.
- The separate file editor, diff dialog and attachment-level “Edit with AI”
  action are gone.
- When a text file is attached, a hidden system instruction asks the model to
  return the complete edited file in a fenced block with `filename="..."`.
- A create-file request in plain chat adds the same instruction.
- Closed fenced blocks with a filename render as a file card: filename, type,
  expand/collapse preview, copy and **Save file**.
- Nested code fences inside a Markdown file remain part of the file card; the
  instruction asks models for a four-backtick outer fence.
- Saving uses Android's document picker with the sanitized filename and MIME
  type. Unsafe paths and control characters are stripped.
- PDFs remain text-extracted; edited PDF content is returned as Markdown, not
  as a reconstructed PDF.
- Large files are not silently repaired if the model truncates them; the card
  shows exactly what the model returned.

## Stage 19 — Responsive image gallery in chat bubbles

Status: **implemented** in Build `261216001`.

- One image fills the full width of the message bubble.
- Two images use two equal columns.
- Three images use one large image on top and two smaller images below.
- Four or more images use a two-column grid.
- Generated images also fill the bubble width.
- Save and edit are now floppy-disk and pencil icons overlaid in the image
  corner; text buttons were removed.
- Documents remain visible as chips below the image gallery.
- Bubble clipping, aspect-ratio clamping and overlay contrast are handled in
  both Light and Dark themes.

## Stage 20 — Square reference tiles in the image composer

Status: **implemented** in Build `261216001`.

- Image composer references are now 1:1 square tiles in a horizontally
  scrollable row instead of filename panels.
- Each tile has a small X overlay for removal; the composer shows no filenames.
- Tapping a tile opens the full-screen viewer.
- The viewer shows the complete filename, wrapping to up to three lines.
- The edit action is hidden for composer references so it cannot replace the
  whole reference list; save remains available.
- Chat attachment panels and message galleries are unchanged.

## Stage 21 — Typing dots and notification clearing

Status: **implemented** in Build `261216001`.

- The three waiting dots keep their existing size and spacing but now pulse
  from 35% to full opacity.
- Each dot has a staggered 2 dp lift, producing a subtle wave.
- No “typing” or “generating” text was added; the indicator remains purely
  visual and does not change the bubble size.
- Returning to the conversation that owns a completion notification clears
  that notification, including when the app resumes on the same chat.
- Resuming on a different chat leaves other conversations' notifications
  untouched until their conversation is opened.
- The foreground-service progress notification is not affected.

## Stage 22 — Per-conversation web search

Status: **implemented** in Build `261216001`.

- Web search is stored per conversation and restored when the conversation is
  opened.
- New conversations start from the persisted “Search the web in new chats”
  setting; existing conversations keep their own state.
- The composer has a globe button left of the effort gauge. Blue means active,
  grey means off, and unsupported models keep it disabled.
- Turning the state on or off shows a compact notice above the composer with a
  token-usage warning. It auto-dismisses and also clears on typing, sending,
  tapping the chat area or opening the model/menu controls.
- The effort control is now a gauge-only button; its level is read from the
  needle and announced through accessibility text.
- Gemini requests use Google Search grounding and append web sources to the
  answer.
- Anthropic requests use the server-side web search tool.
- OpenRouter requests use the `openrouter:web_search` server tool when the model
  supports tools.
- OpenAI enables `web_search_options` only for dedicated search models;
  regular OpenAI models remain without Web until the Responses API path
  is added.
- The installed application label is now “Promptly” instead of
  “Promptly Mobile”.

## Stage 23 — Stable reading during streaming

Status: **implemented** in Build `261216001`.

- Auto-follow stops as soon as the user drags the message list away from the
  bottom.
- Incoming tokens continue to render without forcing the list back.
- Returning to the bottom resumes auto-follow.
- A floating down-arrow button appears while reading above the latest content
  and returns to the newest message when tapped.
- New user messages and opening a conversation still jump to the latest content.
- When following, the list aligns to the bottom of a long final message instead
  of its top.

## Stage 24 — OpenAI Responses web search

Status: **implemented** in Build `261216001`.

- Regular OpenAI GPT-5/GPT-6 models use `/v1/responses` when Web search is
  enabled.
- Responses requests include `web_search`, map system text to instructions,
  user and assistant history to input items, images to `input_image`, effort to
  `reasoning.effort`, and parse text deltas, usage and URL citations.
- When Web is off, OpenAI keeps using Chat Completions unchanged.
- GPT-5 search models continue to use `web_search_options` on Chat Completions.
- Web search capability can be detected even when an older model cache lacks
  the new capability flag.
- Direct Anthropic models no longer lose Web after an old cache; Web is shown
  only for models that support it.
- The globe is hidden for unsupported models instead of showing a disabled
  control.

## Stage 25 — Clean welcome screen

Status: **implemented** in Build `261216001`.

- Removed the three canned prompt chips from the welcome screen.
- Removed their strings and the unused suggestion callback end to end.
- The welcome screen now contains only the brand mark, title, subtitle and
  composer.

## Stage 26 — Grok edits and theme-aware icon

Status: **implemented** in Build `261216001`.

- Grok reference-image requests now use `/xai/v1/images/edits` instead of the
  generation endpoint.
- A single reference is sent as `image.url`; multiple references use
  `images[].url`.
- Text-only Grok generation stays on `/xai/v1/images/generations`.
- xAI image edit errors retain safe provider detail.
- The adaptive launcher icon uses a minimal top-to-bottom gradient:
  - light system theme: light blue,
  - dark system theme: navy.
- The gradient is supplied through `drawable` and `drawable-night`, while the
  adaptive icon XML keeps the same mask and foreground.

## Stage 27 — Compact composer controls

Status: **implemented** in Build `261216001`.

- The collapsed single-line composer shows only attachment, text and send.
- Web search and the effort gauge appear only when the composer expands.
- Web state remains stored per conversation and is unaffected by the collapsed
  view.
- Unsupported models still hide the Web control in both states.

## Stage 28 — App-icon shortcuts

Status: **implemented** in Build `261216001`.

- Long-pressing the Promptly launcher icon exposes four shortcuts:
  - New chat
  - New graphics
  - Attach file
  - Settings
- Shortcut URIs are handled on cold start and through `onNewIntent`.
- New graphics opens the image model picker when no image model is available.
- Attach file launches the system file picker without sending a prompt.
- Actions are one-shot and consumed after handling.

## Stage 29 — Shortcut icon polish

Status: **implemented** in Build `261216001`.

- Shortcut glyphs are transparent and use a blue brand colour instead of white.
- Light theme uses `#2F7BFF`; dark theme uses `#7FB3FF` through
  `drawable-night`.
- The glyph canvas is 48 dp with a centred 24 dp symbol, making the shortcuts
  visually smaller than before and closer to Contacts.
- Shortcut labels and actions are unchanged.

## Stage 30 — Shortcut glyph refinement

Status: **implemented** in Build `261216001`.

- Shortcut glyphs are reduced to 60% of the previous symbol size with more
  transparent padding around them.
- The image shortcut uses an even-odd cutout so its mountains show the launcher
  circle instead of a grey/blue fill.
- Settings now uses a clearer gear glyph.
- Light and night blue shades remain separate.

## Stage 31 — Launcher-safe shortcut icon refresh

Status: **implemented** in Build `261216001`.

- Shortcut glyphs now sit on a full-bleed circular background, preventing
  launchers from trimming transparent padding and enlarging the symbol.
- The light theme uses a white circle with the blue glyph; the dark theme uses a
  navy circle with a lighter blue glyph.
- The image shortcut keeps an even-odd mountain cutout showing the circular
  background.
- Static shortcut IDs were versioned to force launchers to discard cached
  shortcut icons after the update.

## Stage 32 — Shortcut icon sizing guideline

Status: **implemented** in Build `261216001`.

- Shortcut icons now follow the Android 48 dp canvas / 44 dp circle /
  24 dp glyph guideline.
- Light mode uses a white circle with a blue glyph; dark mode uses a navy circle
  with a lighter blue glyph.
- Shortcut IDs were bumped to `_v3` so launchers discard the previous cached
  icon size.

## Stage 33 — Samsung shortcut glyph scale

Status: **implemented** in Build `261216001`.

- Shortcut glyphs are enlarged to 36 units inside the 48 dp canvas while the
  circular background stays 44 dp.
- Shortcut IDs were bumped to `_v4` so the launcher reloads the new size.
- The day/night colour scheme and image cutout remain unchanged.

## Stage 34 — Final shortcut set

Status: **implemented** in Build `261216001`.

- Four shortcuts: New chat, Attach file, New graphics, Edit graphics.
- Settings was removed from the shortcut menu and remains available in-app.
- New chat always opens the Chat model picker.
- New graphics always opens the Graphics model picker.
- Edit graphics creates a graphics chat, opens the image picker, and opens the
  image model picker if no image model is available.
- Shortcut IDs were bumped to `_v5` to force launcher refresh.

## Stage 35 — Maps-style shortcut glyphs

Status: **implemented** in Build `261216001`.

- Removed the custom circular background from all shortcut icons.
- Icons are now 24 dp transparent blue glyphs; the launcher supplies its own
  shortcut circle, matching Maps/Contacts behaviour.
- Light and night blue shades remain.
- Shortcut IDs were bumped to `_v6` to force a launcher refresh.

## Stage 105 — Promptly mark centered above the app name

Status: **implemented** in Build `261230013`.

- Moved the 48 dp Promptly mark above the `Promptly` title in the Information
  app panel, centered vertically with a 12 dp gap instead of sitting beside the
  title.
- Refreshed About/author screenshots; all 515 tests pass.

## Stage 104 — Two-panel Information and Author cards in Portside style

Status: **implemented** in Build `261230011`.

- Reworked the bottom of Settings into two matching panels modelled on
  Portside's redesigned Information section: an app panel with the 48 dp
  Promptly mark beside the `Promptly` title, centered description and build
  footer inside the panel; and an author panel with `BARTKU.EU`, circular icon
  buttons and copyright.
- Both panels use 16 dp rounded surfaces with an outline border; the author row
  uses centered 44 dp `primaryContainer` icon buttons (Website, Facebook, X,
  GitHub), keeping Pinterest removed.
- Section headers across Settings now use the uppercase primary label style;
  the bottom section is `INFORMATION`/`INFORMACJE`.
- Updated UI tests and refreshed Settings screenshots; all 515 tests pass.

## Stage 103 — About card follows Txtly layout

Status: **implemented** in Build `261230006`.

- Reworked the About/developer card to mirror Txtly: `BARTKU.EU` title, small
  `Developer`/`Deweloper` subtitle, and a full-width evenly spaced row of four
  44 dp circular `primaryContainer` icon buttons — Website, Facebook, X and
  GitHub. Removed the Pinterest button, strings and drawable.
- Fixed the clipped X button; Facebook and X remain coming-soon placeholders
  while Website (`https://bartku.eu`) and GitHub (`https://github.bartku.eu`)
  stay active. Section header is `About`/`O aplikacji`.
- Updated UI tests and refreshed About/author screenshots; all 515 tests pass.

## Stage 102 — Developer name and links in Settings

Status: **implemented** in Build `261230003`.

- Updated the Settings developer section: heading `Developer`/`Deweloper`,
  developer name `BARTKU.EU` replacing `BARTKU Dev Studio`.
- Added an active website button linking to `https://bartku.eu` and updated the
  GitHub button to `https://github.bartku.eu`; accessibility labels include the
  displayed URLs.
- Kept Pinterest, Facebook and X as placeholders that continue to show the
  coming-soon snackbar.
- Added a UI test covering the developer name, both active link URLs and the
  remaining placeholder icons; all 515 tests pass.

## Stage 101 — Preserve Gemini thought signatures across tool-call rounds

Status: **implemented** in Build `261228005`.

- Parsed `thoughtSignature` from Gemini response parts and propagated it through
  `ChatStreamEvent.ToolCall` and `ContentPart.ToolCall` during tool-call rounds.
- Re-sent the captured signature on the assistant `functionCall` part in the
  next Gemini request, fixing the provider error `Function call is missing a
  thought_signature in functionCall parts` that appeared after a successful
  chat-driven image generation.
- Added Gemini adapter coverage for parsing and round-tripping the signature, and
  Chat-middle-layer coverage that the signature survives the tool loop; all 514
  tests pass.

## Stage 100 — Neutral image tool description instead of hardcoded provider priority

Status: **implemented** in Build `261228004`.

- Removed the fixed provider names and priority wording (`OpenAI or Google
  Gemini`, `OpenRouter`, `OpenCode`) from the `generate_image` tool and its
  `model` parameter descriptions. Provider names now appear only dynamically
  in the available-models list for providers the user actually has connected.
- Rewrote the description neutrally: pass a provider-qualified key when the
  user names a provider, pass just the model name when the user names only a
  model, and omit the argument to use the configured default graphics model.
  If no default is configured, the description now tells the model to pass a
  model key from the list.
- Kept image-provider priority and all selection behaviour unchanged in
  `ChatViewModel`; no system prompt was added.
- Added tests asserting the static description does not contain hardcoded
  provider names and covers both configured-default and no-default wording;
  all 514 tests pass.
- Post-RTM first update (remembered): global and per-model system prompts,
  per-model edit action on the model list, model parameters where available,
  and per-model default effort/thinking/reasoning settings.
- RTM reminder: remove the Development mock provider from the production
  registry when the owner gives the RTM go-ahead.

## Stage 99 — Ollama Cloud API provider

Status: **implemented** in Build `261228003`.

- Added the `Ollama Cloud` provider (`providerId = ollama`) with API-key
  authentication. Validation checks `GET https://ollama.com/v1/models` with a
  Bearer key; model discovery reads `https://ollama.com/api/tags` and maps cloud
  capabilities (`completion`, `vision`, `tools`, `thinking`), filtering out
  non-chat decision-only models.
- Added `OllamaAdapter` streaming through
  `POST https://ollama.com/v1/chat/completions` with SSE text/reasoning/usage and
  tool-call parsing, base64 vision input, portable tool JSON schema, reasoning
  effort mapping and provider error mapping. Supported default effort values
  are exposed only for thinking-capable models; models without capability
  metadata load conservatively.
- Registered the provider in `AppContainer` before the development mock; local
  Ollama/LM Studio/other local providers were intentionally skipped.
- Added MockWebServer tests for key validation, model discovery/capability
  mapping, text/reasoning/usage streaming, tool calls/schema portability,
  vision data URLs, error mapping and metadata-less models; all 512 tests pass.
- RTM reminder: remove the Development mock provider from the production
  registry when the owner gives the RTM go-ahead.

## Stage 98 — AI response style margin parity and classic user bubbles

Status: **implemented** in Build `261227006`.

- Fixed the asymmetric right margin in Expanded bubbles: assistant bubbles now
  span the full available content width (same 16 dp left/right margins) instead
  of an extra 4% gap on the right. Plain mode also uses full-width equal margins.
- User bubbles are now identical to Classic mode in every style (same max width,
  padding, line height, shape and colors); expanded compact typography and wider
  layout apply only to AI responses, and Row spacing stays tightened for
  Expanded mode.
- Added regression test asserting classic user-bubble bounds are unchanged in
  Expanded and Plain modes and that assistant message bounds have equal left and
  right margins; refreshed all response-style screenshots; all 505 tests pass.

## Stage 97 — AI response appearance setting: classic, expanded bubbles and plain mode

Status: **implemented** in Build `261227004`.

- Added persisted `AI response style` setting in `Settings → Appearance and
  language` with three options:
  - `Classic bubbles` — current layout unchanged;
  - `Expanded bubbles` — same bubble styling with wider max width (96%),
    tighter list/bubble spacing and compact Markdown line height;
  - `No bubbles` — ChatGPT-like full-width assistant responses without bubble
    background or border; user messages remain bubbles.
- Message rendering keeps tap metrics, long-press message menu, reasoning,
  attachments, images and scroll-to-latest working in every style. The user
  bubble stays classic in plain mode; generated images/code blocks/tables keep
  their own containers.
- Added settings mapping/UI tests, plain-mode menu regression test, and
  classic/expanded/plain Light/Dark/Polish screenshots; all 504 tests pass.

## Stage 96 — Provider tool schema and reasoning compatibility

Status: **implemented** in Build `261221026`.

- Removed `additionalProperties` from the shared tool JSON schema and omitted
  empty `required` arrays; added a recursive Gemini schema sanitizer used by
  the Gemini adapter so future unsupported JSON Schema keywords are stripped.
- OpenAI adapter now selects `/v1/responses` for Responses-capable models
  whenever tools or web search are present, fixing `gpt-6-luna` rejecting
  function tools combined with `reasoning_effort` on `/v1/chat/completions`.
- OpenCode and OpenRouter adapters safely retry once on a tools/reasoning
  conflict error (OpenCode falls back to `reasoning_effort = "none"`, OpenRouter
  omits its reasoning block) so upstream compatibility errors do not surface.
- Added shared schema tests and adapter tests for Gemini schema output, OpenAI
  Responses routing, tool schema portability and both retry paths; all 495
  tests pass.

## Stage 95 — Markdown preview by default and unsaved changes guard

Status: **implemented** in Build `261221022`.

- Existing non-empty `.md` / `.markdown` files now open in Preview both in the
  workspace editor and in the chat file-card editor dialog. `.txt` files and
  empty/new `.md` files still open in Edit; the FAB toggle switches freely
  between Preview and Edit.
- Replaced the workspace editor's silent auto-save on exit with a shared
  `Unsaved changes` dialog (Cancel / Discard / Save) triggered by both the
  header back button and system back when the content is dirty. Save persists
  the document and closes, Discard closes without writing, Cancel stays in the
  editor; save failure keeps the editor open with the existing error notice.
- The file-card editor dialog now tracks content/name changes and shows the
  same unsaved changes guard when closing via X or back. Explicit Save to
  workspace still closes directly; Discard closes without saving; Cancel stays.
- Added tests for default Preview on `.md`, Edit on `.txt` and empty `.md`,
  workspace dirty-exit Save/Discard/Cancel, file-card dirty-exit save/discard,
  and refreshed default-preview / unsaved-dialog Light/Dark/Polish screenshots;
  all 488 tests pass.

## Stage 94 — Search keeps current preview/edit mode

Status: **implemented** in Build `261221019`.

- Opening search from the editor FAB menu no longer forces edit mode. In
  preview, the header search row appears while the rendered preview stays
  visible and the formatting toolbar stays hidden; in edit mode search still
  appears above the editor with the formatting toolbar unchanged.
- Match navigation in preview updates the match counter without mutating the
  editor selection or trying to focus the hidden text field. Switching between
  preview and edit keeps an open search row intact.
- Added a regression test covering preview search, match navigation, search
  close and absence of the formatting toolbar; all 477 tests pass.
- No screenshot changes were required.

## Stage 93 — Txtly-style editor FAB action menu colors

Status: **implemented** in Build `261221017`.

- Styled the Markdown editor FAB action menu like Txtly: action labels are
  always white with a subtle dark shadow, normal action buttons use the solid
  primary blue with white icons, and the destructive delete action uses a solid
  danger red button with a white icon.
- Strengthened the menu scrim to 48% in Light and 40% in Dark for better
  readability of the white labels; the main blue FAB remains unchanged.
- Refreshed Light/Dark/Polish FAB menu screenshots and verified all 476 tests.

## Stage 92 — Seven-column toolbar grid with fixed extend toggle and slide-down second row

Status: **implemented** in Build `261221015`.

- The Markdown formatting toolbar now uses one consistent seven-column grid.
  In collapsed one-row mode, six columns are horizontally scrollable actions
  while the seventh column is a fixed extend/collapse toggle; the thin
  separator is drawn in the existing inter-column gap without changing column
  widths or shifting icons.
- Expanding keeps the toggle in its seventh column of the first row and reveals
  the remaining seven actions in the second row. Both rows share identical
  seven-column geometry, the top row does not move or swap icons, and the second
  row animates downward/upward with a clipped expand/shrink transition.
- Scrolling snaps to full column widths so no action icon is partially cut;
  extending resets the horizontal scroll to the first six actions, while the
  Settings editor layout option remains in sync.
- Updated tests for fixed extend placement, whole-icon scrolling to the end,
  top-row bounds stability across expansion/collapse, aligned seven-column
  geometry, and refreshed Light/Dark/Polish editor screenshots.

## Stage 91 — Editor toolbar with trailing extend action and 7×2 grid

Status: **implemented** in Build `261221012`.

- The extend control is now the last item of the single-row formatting list
  instead of being pinned to the right. It has no divider, is reachable only
  after scrolling the toolbar to the end, and the viewport keeps clipping and
  snapping to whole action slots while centering the visible slots.
- Expanded mode uses an identical 7-column grid for both rows: row one contains
  the first seven actions, row two contains the remaining six actions plus the
  extend control in the bottom-right cell. Both rows share the same equal column
  widths, so the lower row is no longer stretched across the bar.
- Expanding and collapsing keeps the flat opaque toolbar and animates the
  height change with a whole-layout crossfade. Collapsing returns the scroll
  position to the end so the extend control stays visible under the finger; the
  Settings editor option remains in sync.
- Updated tests cover the hidden extend control before scrolling, full-slot
  alignment, aligned 7-column grid geometry, collapse-to-end behavior and
  320 dp fit; refreshed Light/Dark/Polish editor screenshots.

## Stage 90 — Flat Markdown toolbar and stable slide-down two-row animation

Status: **implemented** in Build `261221010`.

- Removed the remaining elevation shadow from the Markdown formatting toolbar;
  it now uses a flat opaque rounded surface with only a subtle outline.
- Reworked the one-row ↔ two-row transition so the first row never reflows or
  crossfades: its actions and the pinned extend toggle keep the same positions
  in both modes, while only the second row expands downward / collapses upward
  with a clipped slide-and-fade animation. The scroll offset resets when
  expanding so the first row always matches the initially visible actions.
- Added bounds assertions proving the top-row icons and extend toggle stay in
  place after expanding; refreshed Light/Dark/Polish editor screenshots with
  the top-right extend toggle and evenly spaced second row.

## Stage 89 — Opaque Markdown toolbar with animated extend toggle and sidebar header pin filter

Status: **implemented** in Build `261221008`.

- Markdown formatting toolbar now uses an opaque rounded surface so the elevation
  shadow no longer bleeds through a translucent background and creates a lighter
  rectangular patch inside the bar.
- Removed the toolbar gear button and its bottom-sheet layout picker. Replaced it
  with an extend/collapse icon (`UnfoldMore` / `UnfoldLess`) that directly
  switches between the scrollable one-row layout and the two-row layout with an
  animated height and row transition. The icon stays pinned outside the scroll
  area in one-row mode and at the end of the second row when expanded; the
  Settings → Editor option remains in sync.
- Sidebar header no longer shows the brand mark. The `Promptly` title is left
  aligned and uses bold `titleLarge` typography matching other screen headers.
  The `All` / `Pinned` filter chips were removed; a pin icon in the header now
  toggles pinned-only filtering and appears only when pinned conversations exist.
  Active state uses a filled primary pin, and draft hiding/search combination
  remains unchanged.
- Updated toolbar and drawer tests, added active pinned-filter screenshots, and
  refreshed Light/Dark/Polish screenshots for both the editor toolbar and drawer.

## Stage 88 — Cold-start draft restore and new chat when composer is empty

Status: **implemented** in Build `261221006`.

- On a fresh launch after the app or task is killed, the previously open
  conversation is no longer restored unconditionally. A standalone draft or a
  conversation is restored only when its composer still contains an unfinished
  text or graphics prompt; if the composer was empty, the app opens a new
  empty chat.
- Existing conversations keep their `Szkic` badge and `⋮ → Usuń szkic` action.
  Deleting a conversation draft clears only its chat/image drafts, keeps the
  conversation and messages in history, and prevents it from being restored
  automatically on the next launch.
- Guarded conversation draft loading and persistence against stale
  asynchronous reads when switching chats quickly, so freshly typed text is not
  overwritten and stored drafts are not cleared by an unfinished load.
- Added tests for restoring a conversation with a chat draft, restoring an
  image draft, starting a new chat after an empty composer, starting a new chat
  after deleting a draft while preserving the conversation, and preserving the
  existing standalone draft restore.

## Stage 87 — Editor formatting toolbar: snapping scroll, pinned settings gear and two-row layout

Status: **implemented** in Build `261220053`.

- Reworked the Markdown formatting toolbar into fixed-width action slots. In the
  default scrollable layout the viewport shows only whole slots, clips the next
  action completely beyond the edge and snaps the offset to a slot boundary
  after drag/fling, so no icon is left half-cut under the toolbar edge. The gear
  button is pinned to the right, outside the scrolling area and separated by a
  divider.
- Added a gear button on the toolbar that opens a `Formatting bar` bottom sheet
  to choose between `Scrollable` (default) and `Two rows`. The same option is
  available in Settings → Editor → `Formatting bar`; the choice is persisted in
  DataStore and applies immediately to both workspace and file-card editors.
- Two-row layout splits the 13 formatting actions across two rows with the gear
  at the end of the second row. The two-row layout fits down to 320 dp width and
  the editor's top clearance grows so content starts below the taller toolbar.
- Added tests for full-icon clipping and slot alignment after drag/scroll,
  pinned gear bounds, switching layouts from the gear sheet, narrow 320 dp
  two-row fit, Settings toggle and persistence; added Light/Dark/Polish
  two-row and toolbar settings sheet screenshots.

## Stage 86 — Full-window blur, unified editor background, header search and workspace favorites filter

Status: **implemented** in Build `261220034`.

- Editor FAB menu state hoisted to the host screen/dialog so opening the menu
  blurs (8 dp) and dims the entire window content including the top app bar,
  filename field, search row and editor. The FAB menu stays crisp above the
  blur and tapping anywhere on the dimmed area closes it.
- Removed the rounded editor card and outer margins from the Markdown editor
  and dialog; editor and preview now use the same full-bleed background as the
  screen, with only readable internal text padding and the floating toolbar/FAB.
- Search moved out of the editor body into the header as an animated expansion
  row sharing the header background (full width, no outer card/shadow); it
  keeps the search field, match counter, previous/next and close actions, and
  matching highlights in the editor. Dialog hosts the same header search row.
- Added a star filter button in the `Pliki` / `Workspace` header next to the
  search icon: outlined when off, filled primary when active, toggling
  favorites-only view. It combines with text search, re-filters immediately when
  favorites change, and shows a dedicated `No favorite documents.` empty state.
- Updated tests for header search bounds/full width, FAB scrim full-window
  overlay, favorites filter toggling/empty state, ViewModel favorites+search
  filtering, and refreshed Light/Dark/Polish screenshots.

## Stage 85 — Editor FAB actions: preview toggle, search, save/export, appearance, favorites, rename and delete

Status: **implemented** in Build `261220029`.

- Removed the `Edytuj` / `Podgląd` tabs above the formatting toolbar. The
  Markdown editor now has a Txtly-style bottom-right FAB that expands an
  actions menu over a dimmed, blurred background. In edit mode the first action
  is `Podgląd` (eye); in preview it becomes `Edytuj`; the formatting toolbar is
  only present in edit mode.
- Added built-in editor actions:
  - **Szukaj** — inline search bar with case-insensitive match highlighting
    (current match distinct), `1/N` counter, previous/next navigation and close;
    searching from preview switches to edit mode.
  - **Wygląd** — bottom sheet with 12–24 sp font size slider, `−`/`+`, reset
    and close; persisted in settings and applied to both editor and preview.
- Context actions supplied by the workspace editor and file-card editor dialog:
  - **Zapisz** — saves the workspace document, or saves to workspace from the
    file-card editor.
  - **Zapisz jako…** — saves a copy through SAF (`text/markdown`).
  - **Eksportuj** — bottom sheet with **Zapisz PDF** (local PDFBox rendering
    and SAF save; conversation images embedded when available) and
    **Udostępnij Markdown** through the share sheet.
  - **Ulubione** — add/remove from favorites; favorites sort first in the
    workspace list, show a star indicator, and are persisted in settings.
  - **Zmień nazwę** and **Usuń dokument** (with confirmation) in the workspace
    editor; renaming preserves favorite status, deleting removes it.
- Editor top bars now show only back/title (plus unsaved indicator); the old
  top-bar share/save icons were moved into the FAB menu. File-card editor keeps
  its filename field and shows the favorites action once the document exists
  in the workspace.
- Added tests for FAB actions, search navigation/highlight count, appearance
  controls, workspace favorite sorting/persistence/rename/delete, export sheet
  labels and refreshed Light/Dark/Polish screenshots.

## Stage 84 — Multiple sidebar drafts, message tap/long-press actions and TXTly-style Markdown editor

Status: **implemented** in Build `261220024`.

- Reworked drafts into multiple independent unsent chats stored in DataStore
  and shown in a clearly marked `Szkice` / `Drafts` sidebar section above the
  history. Drafts have a title preview, can be reopened, and have a `⋮` menu
  with `Usuń szkic` / `Delete draft`; empty drafts are not listed. `Nowy chat`
  and `Nowa grafika` always create a fresh empty draft without overwriting
  existing ones. Sending a draft converts it into a regular conversation and
  removes the draft row. Existing conversations keep their own drafts and show
  a `Szkic` badge plus a delete-draft menu option. The legacy single new draft
  is migrated automatically, and the last opened conversation or draft is
  restored on launch.
- Removed inline `Edytuj` / `Wygeneruj ponownie` buttons from message bubbles.
  Metrics (tokens, time, cost) are hidden by default; a single tap on a
  completed assistant response smoothly expands or collapses its metrics bubble
  (only one expanded at a time). Long-press opens a contextual menu with
  `Kopiuj wiadomość`, `Wygeneruj ponownie` (last completed assistant response),
  and `Edytuj` (last user message in the final turn), preserving tap actions of
  links, images and file buttons.
- Redesigned the Markdown editor after Txtly: fixed top app bar, tabs
  `Edytuj` / `Podgląd`, full-size borderless editor with Markdown syntax
  coloring, and a floating translucent rounded toolbar with shadow overlaying
  the text area (`zIndex`). Text starts below the toolbar (3-line inset with
  offset mapping) and scrolls behind it. The toolbar is horizontally scrollable
  and provides Cut/Copy/Paste plus Bold, Italic, Heading, bullet list, inline
  code, link, strikethrough, numbered list, quote and code block; it is hidden
  in Preview. Works in both workspace and file-card editor dialog.
- Updated unit, repository, ViewModel and Compose tests (draft lifecycle,
  context menu, copy to clipboard, tap-to-expand metrics, toolbar formatting
  and paste, fixed toolbar while scrolling) and refreshed Light/Dark/Polish
  screenshots.

## Stage 83 — On-device file workspace with search and sharing

Status: **implemented** in Build `261220015`.

- Added a private on-device Workspace (files) screen reachable from the sidebar
  drawer. Documents are stored as plain files under `filesDir/workspace`.
- Document list shows name, size, modification date and an overflow menu with
  Open, Rename, Share and Delete; new documents open in the Markdown editor.
- Search filters documents by filename and content, diacritic-insensitively;
  the search field expands from a magnifying-glass button in the top bar.
- Workspace editor has Edit/Preview tabs, explicit Save (plus auto-save on
  back when dirty), sharing and Markdown preview. Clear-local-data also clears
  the workspace.
- Sharing uses the Android share sheet through `FileProvider` (`files-path`
  for workspace, `cache-path` for generated copies).

## Stage 82 — Markdown editor with preview from file cards and workspace

Status: **implemented** in Build `261220015`.

- Added a reusable Markdown editor pane with Edit and Preview tabs using the
  existing Markdown renderer for preview.
- Markdown/text file cards in chat expose an Edit action opening the editor
  with filename editing, sharing and **Save to workspace**.
- The same editor is used for workspace documents.

## Stage 81 — Optional session-only reasoning preview

Status: **implemented** in Build `261220015`.

- Added Settings → Chat → **Show reasoning preview** (default off).
- When enabled, provider reasoning deltas (`ReasoningDelta`) appear in an
  expandable Reasoning panel while/after generating. Reasoning is kept only in
  memory for the current session, is not persisted to the database and is gone
  after reloading the conversation. With the setting off, reasoning deltas are
  ignored.

## Stage 80 — Response tokens, duration and estimated cost

Status: **implemented** in Build `261220015`.

- `ChatStreamEvent.Usage` is now consumed; input/output tokens, response
  duration and cost are shown under completed assistant messages.
- Missing data is shown explicitly as **Unavailable** / **niedostępne**
  (tokens, time and cost independently).
- Cost uses provider-reported cost when present (OpenRouter) or estimated from
  per-million input/output pricing (OpenRouter/OpenCode catalogue); providers
  without pricing show unavailable.
- Usage is persisted per message (database schema 11; `10→11` migration also
  adds model pricing columns) and restored with the conversation.

## Stage 79 — Share sheet and conversation export

Status: **implemented** in Build `261220015`.

- Added `ShareUtils` + non-exported `FileProvider` with cache/files paths.
- Share actions available for generated images (gallery + full-screen viewer),
  Markdown/PDF/code file cards and workspace documents. PDF file cards render
  the PDF locally before sharing.
- Added conversation menu export as Markdown and JSON through the Storage
  Access Framework; exporter tested for both formats.

## Stage 78 — Regenerate last response and edit last user message

Status: **implemented** in Build `261220015`.

- Last completed assistant message exposes **Regenerate**; it replaces that
  response without branching.
- Last user message exposes **Edit**; the dialog edits the text (attachments
  preserved), replaces the last turn and regenerates the assistant response.
- Both actions only affect the final turn and work through the same streaming
  path, persistence, usage metrics and error handling as a normal send.

## Stage 77 — Persistent composer drafts and last-conversation restore

Status: **implemented** in Build `261220015`.

- Chat and graphics composer drafts are stored per conversation (and for a
  new unsent chat) in DataStore; attachments are intentionally not stored.
- Drafts are cleared on send, restored when selecting a conversation and on
  app launch; the last opened conversation is restored automatically unless
  an explicit conversation/shortcut is opened.
- Switching/new-chat flows save the current draft before loading the target.

## Stage 76 — Conversation search, pinned conversations and history filters

Status: **implemented** in Build `261220002`.

- Added a conversation search field in the sidebar drawer, expanded from a
  magnifying-glass button in the drawer header; searches both conversation
  titles and message contents, with Polish diacritic-insensitive normalization.
- Added `Wszystkie` / `Przypięte` filter chips (hidden when no conversation is
  pinned) and a clear empty-state message when no conversations match.
- Added `Przypnij rozmowę` / `Odepnij rozmowę` action to each conversation
  menu, persisted in the new `conversations.pinned` column; pinned conversations
  sort to the top and show a pin indicator.
- Clearing search or selecting/new-chat resets the drawer search; changing the
  list updates active search results.
- Database schema version 10 with `9→10` migration and migration test.
- Added repository tests for Polish search, message-content search and pinned
  ordering, drawer interaction tests, and pinned Light/Dark/Polish screenshots.

## Stage 75 — Centered overlay web-search notice without layout shift

Status: **implemented** in Build `261218015`.

- Moved the web-search notice out of the composer's layout into an overlay above
  the composer, so showing it no longer shrinks the chat area or moves the
  welcome content in the background.
- Notice is centered horizontally, constrained to 320 dp, and positioned above
  the measured composer height with an 8 dp gap; it fades/slides/scales in and
  out without changing layout bounds.
- Auto-dismiss after ~3.5 s, tap-to-dismiss and clear-on-typing behaviour remain
  unchanged.
- Added a regression test comparing welcome-title bounds before/after showing
  the notice, verification that the notice is centered, and Light/Dark
  screenshots.

## Stage 74 — Model sheet provider filter chips with header toggle

Status: **implemented** in Build `261218012`.

- Added a provider filter icon button in the model sheet header next to the
  search icon; tapping it expands a horizontal row of provider chips below the
  tabs, and tapping again collapses and resets the filter to All.
- Chips show only providers available in the active tab, with `All` /
  `Wszystkie` selected by default. Selecting a provider filters the list and
  hides the pinned current model unless it belongs to that provider.
- Provider filter combines with search and favorites; changing tabs resets
  the provider filter to All.
- Chips row animates with `expandVertically` / `shrinkVertically` + fade; the
  header filter icon highlights in primary while open.
- Added interaction tests and Light/Dark screenshots for the visible chips row.

## Stage 73 — Model sheet pinned current model and expandable search above tabs

Status: **implemented** in Build `261218009`.

- Model sheet now pins the currently selected model for the active tab at the
  top of the list, above favorites, with selected styling and a check badge.
- A horizontal divider separates the pinned current model from the remaining
  models; the pinned row is not duplicated in the list.
- When a search query is non-empty, the pinned row is hidden so results have
  more room; clearing the query brings it back and resets the list scroll to
  the top.
- Search field is hidden by default; a magnifier icon in the header next to the
  settings gear expands the field above the tabs with `expandVertically` +
  fade animation, automatically focuses it and shows the keyboard.
- Closing search clears the query and collapses the field with a short reverse
  animation; the field has a clear button when text is present.
- Added interaction tests and modeled the search field in existing model-sheet
  Light/Dark screenshots plus dedicated expanded-search Light/Dark screenshots.

## Stage 72 — White X icon in expanded speed-dial FAB

Status: **implemented** in Build `261218006`.

- The expanded FAB's X icon now explicitly uses `onPrimary`, matching the
  `Open` / `Otwórz` label and staying white on the blue button in Light theme
  instead of inheriting dark default content color.
- Refreshed speed-dial screenshots.

## Stage 71 — Rounded-rectangle main FAB with animateContentSize transition

Status: **implemented** in Build `261218005`.

- Main FAB is now 56 dp high with a fixed 18 dp rounded-rectangle shape in both
  collapsed and expanded states instead of morphing into a pill.
- Expanded width is driven naturally by `animateContentSize()` with horizontal
  padding 16 dp collapsed / 20 dp expanded and a 24 dp icon.
- Kept the existing Promptly new-chat icon and its animated crossfade/scale
  transition into X; the `Open` / `Otwórz` label expands beside it with
  titleMedium semibold styling.
- Deliberately did not copy the guide's shadow elevation, avoiding the angular
  shadow artifact; mini FABs, blur/dim and scrim remain unchanged.
- Updated speed-dial screenshots (Light, Dark, Polish).

## Stage 70 — Animated sidebar speed dial FAB with blur and dim

Status: **implemented** in Build `261218003`.

- Replaced the sidebar new-chat `DropdownMenu` with an animated speed dial.
- Long press on the main FAB expands it with X and `Open` / `Otwórz`; short
  tap on the collapsed FAB still creates a new chat directly.
- The new-chat icon fades/scales into X while the label appears and the FAB
  width animates.
- Mini FABs (`Nowy chat` / `Nowa grafika`) slide up from the bottom with a
  short stagger and reverse animation on close.
- Opening the speed dial blurs and dims the drawer content while keeping the
  FABs sharp; blur falls back to dim-only on Android versions without blur.
- Tapping the main FAB, the scrim, or Back closes the speed dial before the
  drawer; choosing an action runs it and closes the drawer as before.
- Added speed-dial interaction tests and Light, Dark and Polish screenshots.

## Stage 69 — Unique timestamped names for generated images

Status: **implemented** in Build `261217011`.

- Generated images are now named `promptly_image_DDMMYYHHmmssSSS.<ext>` instead
  of `generated-1.<ext>`.
- Multiple images returned in the same batch receive `_2`, `_3`, … suffixes so
  saving them does not collide.
- The suggested filename in Android's save dialog uses the unique name; uploaded
  attachments keep their original filenames.
- Added a test asserting distinct `promptly_image_…` names for batch output.

## Stage 68 — Two-dimensional image pricing and OpenRouter endpoint price lookup

Status: **implemented** in Build `261217010`.

- Added `costMatrix` to `ImageModelInfo` (keyed as `quality|resolution`, plus
  wildcard `*` keys) and persisted it in `image_models` via database schema
  version 9 (`8→9` migration).
- `estimateCost` checks curated `costs` first, then `costMatrix`, then default
  fallbacks; two-dimensional prices such as FLUX 3.1 low/high × 1K/2K/4K are
  now calculated exactly.
- OpenRouter refresh fetches per-model endpoint pricing from
  `/api/v1/images/models/{author}/{slug}/endpoints` with bounded concurrency
  and a safe fallback estimate when pricing is unavailable.
- Parsed pricing supports:
  - per-image prices including quality/resolution variants,
  - megapixel prices converted using resolution tiers,
  - token prices estimated with typical output token counts per quality and
    resolution,
  - high-resolution variants mapped onto resolution tiers.
- Dynamic OpenAI, Gemini and OpenCode image profiles now carry estimated
  costs based on their family pricing, so newly discovered models show an
  estimate instead of an empty cost when possible.
- Added tests for FLUX-style matrices, curated-over-matrix precedence,
  endpoint pricing discovery and schema migration.

## Stage 67 — OpenCode dynamic image model discovery and family profiles

Status: **implemented** in Build `261217008`.

- `OpenCodeAdapter.listImageModels` fetches `/v1/models` and selects models
  whose output modalities include image.
- Image-output models are excluded from the OpenCode chat catalogue.
- Profiles cover `gpt-image-*`, Gemini/Nano Banana and Grok families with
  model-appropriate aspect ratios, resolutions, qualities and max image count.
- Reference-image support follows input image modalities; discovered models
  are merged with curated OpenCode entries and appear in Graphics and chat
  `generate_image`.

## Stage 66 — OpenAI dynamic image model discovery and DALL-E profiles

Status: **implemented** in Build `261217008`.

- `OpenAiAdapter.listImageModels` discovers `gpt-image-*`,
  `chatgpt-image-*` and `dall-e-*` models from `/v1/models`; they remain
  excluded from chat.
- Old and new GPT Image families receive appropriate aspect ratios,
  resolutions and quality tiers (2.5/2.6 include xhigh/max and arbitrary
  sizes; older models use standard sizes and up to high quality).
- Added DALL-E 3 and DALL-E 2 profiles with sizes, qualities, reference
  capability and cost estimates.
- OpenAI image requests fall back to pixel `resolution` when `size` is unset.

## Stage 65 — Gemini/Imagen dynamic image catalogue and Imagen predict support

Status: **implemented** in Build `261217008`.

- `GeminiAdapter.listImageModels` discovers `imagen-*` models supporting
  `predict` and `gemini-*` image/Nano Banana models supporting `generateContent`.
- Gemini image models are filtered out of the chat catalogue.
- Imagen generation uses `POST models/{modelId}:predict` with `instances`,
  `sampleCount`, `aspectRatio` and `sampleImageSize`; responses are decoded
  from `predictions[].bytesBase64Encoded` with safety-filter details preserved.
- Imagen profiles include five aspect ratios, 1K/2K sizing on supported models,
  max image count and cost estimates; reference images remain disabled for
  base Imagen predict.
- New Gemini image models receive family-appropriate aspect ratios and
  resolutions and are exposed to Graphics and the chat `generate_image` tool.

## Stage 64 — OpenRouter dynamic image model catalogue with capabilities and references

Status: **implemented** in Build `261217006`.

- Refresh now calls OpenRouter `GET /api/v1/images/models` and discovers the
  full image catalogue instead of relying only on four hand-written models.
- Parses each model's live aspect ratios, resolution tiers, quality levels,
  maximum image count and reference-image support/minimum count.
- Stores discovered image models in a new Room `image_models` table
  (database schema version 8) and merges them with curated entries while
  preserving curated names, descriptions and known cost estimates.
- Dynamic models appear in Graphics, default graphics model, chat graphics
  model and the chat `generate_image` tool.
- Added clear errors when a model requires reference images and none are
  supplied; image settings now hide unsupported aspect/resolution/quality
  options and show `Default` when no options apply.
- Unknown cost estimates show `Cost estimate unavailable`; actual OpenRouter
  `usage.cost` remains parsed from responses.
- Added adapter, catalogue, migration, merge and chat-tool tests.
- Recorded the follow-up Imagen/Gemini/OpenAI/OpenCode plan in
  `docs/image-models-plan.md`.

## Stage 63 — Descriptive Reasoning effort row with trailing current value

Status: **implemented** in Build `261217003`.

- Restored an explicit **Reasoning effort** (`Wysiłek rozumowania`) title in the
  Chat section so the collapsed row is self-explanatory.
- Shows the selected level as a trailing accent value next to the chevron
  (`Medium` / `Średni`) with subtitle `Default for new chats.`
  (`Domyślny poziom dla nowych rozmów.`).
- Expanded options, selection behaviour and persistence are unchanged.
- Extended the Settings screenshot test to verify the title and subtitle and
  refreshed screenshots.

## Stage 62 — Settings sections: Chat and Graphics with merged web search and effort

Status: **implemented** in Build `261217002`.

- Replaced the single Default models card with separate **Chat**
  (`Czat`) and **Graphics** (`Grafika`) sections, ordered after Providers.
- Chat card order: Default chat model, Image generation from chat, Chat graphics
  model, Search the web in new chats, Reasoning effort.
- Graphics card order: Default graphics model, Smart image intent routing,
  Graphics intent router model.
- Removed the standalone Web search and Reasoning effort section headers while
  keeping the existing persisted settings and controls.
- Added an ordering test for the Chat and Graphics settings and refreshed
  screenshots.

## Stage 61 — Settings grouping: Notifications above combined Appearance and language

Status: **implemented** in Build `261216016`.

- Moved the Notifications section above Appearance/Language so app/chat behavior
  settings stay together.
- Merged Appearance and Language under one header **Appearance and language**
  (`Wygląd i język`) and one card containing both collapsible selectors,
  separated by a divider.
- Theme selector subtitle is now `Theme` / `Motyw`; language subtitle remains
  `Language` / `Język`.
- Updated screenshots.

## Stage 60 — Collapsible theme and language selectors

Status: **implemented** in Build `261216015`.

- Appearance/theme and Language sections now use the same expandable choice
  row as notifications and reasoning effort: collapsed row shows the currently
  selected value with subtitle and chevron; expanding shows radio options and
  choosing collapses the card.
- Collapsed state is independent and saved with `rememberSaveable`.
- Added interaction test for expand/select/collapse of both selectors and
  refreshed settings screenshots.

## Stage 59 — Remove internal `[Generated image]` marker leakage

Status: **implemented** in Build `261216014`.

- Removed the internal `[Generated image]` placeholder from conversation history
  sent to text models; generated assistant images are represented only by the
  synthetic user image context, so models no longer imitate the marker.
- Assistant replies are sanitized on stream, on load from storage and in model
  history: internal `[Generated image]` / `[Image attachment]` markers are
  stripped while real response text remains, including for already saved
  messages.
- Updated history mapper and ViewModel tests; added a regression test for a
  model reply ending with `[Generated image]`.

## Stage 58 — Settings polish: collapsible effort, inline rows, privacy styling and short refresh label

Status: **implemented** in Build `261216014`.

- Notification content row now uses the same full-width divider + selected
  value / subtitle + chevron pattern as the default model cards, without an
  inner bordered box; selecting an option collapses the list.
- Reasoning effort uses the same expandable choice pattern: collapsed row shows
  the selected level and helper text, expansion lists radio options and choosing
  collapses.
- Refresh button label is shortened to `Refresh` / `Odśwież` (kept beside Add
  account).
- Privacy and data section moved to the bottom just above the Author card; the
  Clear local data action is red with a trash icon.
- Updated UI tests and screenshots.

## Stage 57 — Collapsible notification details and aligned Settings buttons

Status: **implemented** in Build `261216012`.

- Notification content choices are collapsed behind an expandable row that
  shows the currently selected mode (e.g. `Treść powiadomienia: Krótki podgląd`)
  with a chevron; tapping expands the four radio options and choosing one
  collapses it again.
- Notification details stay hidden while notifications are disabled.
- **Add account** and **Refresh models** buttons now stay side by side in one
  row with equal width, compact padding and single-line labels instead of
  wrapping onto separate lines.
- Added interaction test for expanding/selecting/collapsing notification
  details and refreshed screenshots.

## Stage 56 — Simplified Settings models area with refresh popup

Status: **implemented** in Build `261216010`.

- Removed the **Model preferences** section/card (active model label, cached
  model preview list and stale hint).
- Moved **Refresh models** into the Providers and accounts card next to
  **Add account**; the button shows a small progress indicator while busy.
- Model refresh results now appear as a temporary toast-style popup at the
  bottom of Settings for ~3.5 s, showing the refreshed model count
  (`Odświeżono N modeli.` / `Refreshed N models.`) or a refresh error. Tapping
  anywhere dismisses it.
- Added tests for removed model section, relocated refresh button, notice
  overlay display/dismissal and refreshed screenshots.

## Stage 55 — Simplified About section with bottom build footer

Status: **implemented** in Build `261216010`.

- Removed the upper **About** card (logo, description, phase/version block).
- Kept the Author card and added a discreet centered footer beneath it:
  `Build <buildId> · <phase>`.
- Added a UI test verifying the old About section is absent and the footer is
  shown, plus refreshed author/about screenshots.

## Stage 54 — Conversation image references for chat image tool calls

Status: **implemented** in Build `261216010`.

- Text-chat `generate_image` tool calls now receive the conversation image
  registry as an optional `reference` argument listing chronological
  `image:N` entries with source labels and context.
- Supports referencing by ordinal (`pierwszy`/`drugi`/`first`/`second`),
  explicit `image:N`, latest/previous, filename, source label or context when
  unambiguous; supports comma-separated multiple references.
- References are resolved to stored image bytes and passed as
  `referenceImages` to the selected graphics model; edit-like prompts with no
  explicit reference fall back to the latest generated image.
- Invalid/missing references return a tool error with available image list.
  Images generated earlier in the same chat turn are registered for subsequent
  rounds.
- Preserved provider error details for OpenRouter/Gemini/Anthropic invalid
  requests and Gemini safety/finish reasons so the model/user sees the real
  rejection reason instead of a generic message.
- Chat conversations that generate images through tools now mark an image turn
  so history shows the mixed chat/image icon; older conversations are repaired
  on open when images are found.
- Added reference resolution, source-label matching, edit fallback, missing
  reference, error-detail and history-kind tests.

## Stage 53 — Provider attribution and native-provider priority for generated images

Status: **implemented** in Build `261216008`.

- Image tool model list now includes provider display names (Google Gemini,
  OpenRouter, OpenAI, OpenCode) alongside provider-qualified keys, and the tool
  description explicitly tells the text model to respect a named provider.
- Model matching tries exact provider-qualified key first; when the user names
  only a model without provider and the name exists for multiple providers, the
  app picks native providers first (OpenAI/Google Gemini), then OpenRouter,
  then OpenCode. If the named provider is not connected it falls back to the
  next available provider; unknown providers/models produce a clear tool error
  with the available provider-qualified list.
- Generation status and cost confirmation include both model and provider.
- Generated images store a persisted `sourceLabel` ("Model · Provider") on the
  attachment (Room migration 6 → 7); assistant bubbles show it as a discreet
  caption under the image. Uploaded user images have no source caption.
- Added provider-priority, provider-qualified selection, persistence/migration,
  attribution UI and screenshot tests.

## Stage 52 — Dedicated graphics task models and per-request model selection

Status: **implemented** in Build `261216007`.

- New Settings option **Chat graphics model** (default off): a dedicated
  graphics model for `generate_image` tool calls from text chat; when off,
  existing default graphics model / active graphics model fallback remains.
- New Settings option **Graphics intent router model** (default off): a
  dedicated text model for Smart image intent routing; when off, the active
  chat model is used. Missing/unavailable/failing router model falls back to
  local rules as before.
- `generate_image` now accepts an optional `model` argument listing all
  available image models from connected accounts, keyed as
  `providerId::modelId` with a readable display-name list in the tool
  description. When supplied, the model is used exactly for that one request
  (respecting its supported aspect ratios/resolutions, reference support,
  credentials and cost confirmation); when omitted, the configured default
  chat graphics model is used.
- Unknown or unavailable requested models return a tool error listing available
  models so the text model can retry or explain; no generation is attempted.
- Default resolution/aspect rules for chat tool calls remain 1:1 and 1K (or
  the model's 1K pixel equivalent), with requested values validated/mapped per
  selected graphics model.
- Covered by tool schema/argument tests, Chat ViewModel tests for dedicated
  chat model, one-off requested model, unknown model and dedicated router model,
  settings toggle test and refreshed screenshots.

## Stage 51 — Contextual graphics chat with intent routing and per-chat image settings

Status: **implemented** in Build `261216006`.

- Follow-up prompts in Graphics mode now automatically chain from the latest
  conversation image. Local rule-based intent classification runs immediately
  by default, distinguishing edit prompts (e.g. "zmień hulajnogę na rower",
  "dodaj czapkę", "popraw tło") from new image prompts ("nowy obraz",
  "wygeneruj od zera"). Ambiguous prompts show a subtle choice: edit the last
  image or create a new one.
- The subtle composer status shows the predicted mode (editing last image,
  editing selected image, new image, ambiguous choice) and pending/running
  routing state.
- Optional Settings toggle **Smart image intent routing** (default off) uses
  the active text model through structured tool calling to decide edit/new and
  which conversation image reference (`image:N`) to edit. If the text model is
  missing, unsupported, fails or returns invalid data, routing falls back to
  local rules. Manually clicking the edit icon on an image always overrides
  routing.
- The generated image becomes the new working image for subsequent edits;
  explicit edit references still allow selecting an older image.
- Image aspect ratio, resolution and quality are now stored per conversation
  in the database (migration 5 -> 6), restored when reopening/switching chats,
  persisted across app restarts, used by subsequent generations/edits, and
  normalized with persistence when changing to a model that does not support
  the current values. New graphics conversations start from default values.
- Covered by classifier/router tests, ViewModel edit/new/ambiguous/LLM/fallback
  and settings persistence tests, repository/migration tests, settings toggle
  test and light/dark screenshots.

## Stage 50 — PDF document generation from chat with conversation images

Status: **implemented** in Build `261216005`.

- Models can return a `.pdf` file block containing the full document as
  Markdown; the app renders a real PDF locally on the device. Raw PDF bytes and
  base64 are never requested from the model.
- PDF rendering uses PDFBox with bundled DejaVu Sans/Bold/Mono fonts and the
  DejaVu licence notice, so Polish and other Unicode characters render and
  extract correctly without device-specific system fonts.
- Supports headings, paragraphs, bold styling, inline code, lists, blockquotes,
  fenced code blocks, basic tables, horizontal rules, automatic multi-page
  pagination and page numbers.
- Conversation images are numbered chronologically as `image:N`; the hidden
  file instruction lists only their references, filenames and nearby message
  context. The model selects relevant images and places
  `![caption](image:N)` exactly where they belong in the document. Unreferenced
  images are omitted; unsupported or missing references produce a readable
  placeholder instead of breaking the PDF.
- Images are embedded at proportional size, kept together with their caption
  and moved to the next page when needed; very large images are downsampled and
  converted to PDF-compatible formats for document embedding.
- PDF file cards show the PDF icon/name, offer only the **Save PDF** action
  through the system document picker with `application/pdf`, and do not render
  raw Markdown source. `.md`/`.txt`/code cards keep their existing behaviour.
- Added tests for Polish PDF text extraction, embedded images, multi-page
  documents, missing image placeholders, image reference mapping, parser image
  blocks, PDF instructions and PDF card screenshots.

## Stage 49 — Image generation tool calling from text chat

Status: **implemented** in Build `261216004`.

- Text models can call a `generate_image` tool when the new **Image generation
  from chat** setting in Settings is enabled (default on). When off, no image
  tool is offered and chat behaves as before; Graphics mode is unaffected.
- Tool arguments: required `prompt`, optional `aspect_ratio` and `resolution`.
  Defaults are `1:1` and the model's `1K` equivalent (`1024x1024` for models
  using pixel sizes). Unsupported values return a tool error listing the
  supported options for the configured graphics model.
- The tool uses the default graphics model when enabled and configured,
  otherwise the active graphics model. Attached user images are passed as
  reference images when the graphics model supports them.
- Full tool-call loop added for OpenAI Chat Completions and Responses API,
  Anthropic Messages, Gemini function declarations, OpenRouter and OpenCode,
  with no artificial limit on image calls per message.
- Each image generation follows the existing cost policy: automatic below the
  confirmation threshold, confirmation dialog above it.
- A subtle status appears while generating the image, and the generated image is
  attached to the assistant message with the existing gallery/save/edit UI.
  Sends the tool result back to the model, which finishes the response; the
  image is also persisted with the message and usable by vision models in
  following turns.
- Stopping a response cancels pending confirmation and image generation; the
  partial message and any already generated images are saved as stopped.
- Covered by provider adapter, tool-argument, ViewModel loop/confirmation,
  settings toggle and screenshot tests.

## Stage 48 — Image context across image and text models

Status: **implemented** in Build `261216003`.

- When the active chat model supports vision, generated assistant images are
  sent as a synthetic user message after the assistant turn. This preserves
  chronological context while satisfying Anthropic's user-only image rule.
- Images attached by the user earlier in the same conversation are also sent to
  vision-capable models.
- When the active model does not support vision, images in conversation history
  are replaced with text placeholders (`[Generated image]`, `[Image attachment]`)
  and the request continues instead of being rejected. Newly attached images
  are still validated before sending.
- A subtle notice above the composer appears when the current conversation
  contains images and the selected chat model does not support vision.
- Generated history images are downscaled/compressed for model requests (max
  2048 px, cached per attachment); the stored and displayed original is
  unchanged.
- Works in both directions within one conversation: graphics to text chat and
  text chat followed by graphics, including message retry.

## Stage 47 — Switching from graphics to text chat

Status: **implemented** in Build `261216002`.

- Generated assistant images are no longer sent back as image inputs to text
  chat models when a graphics conversation continues with Claude, GPT or another
  text model.
- Conversation history keeps the turn with a `[Generated image]` placeholder
  instead of attaching the generated image to an assistant message.
- `ChatService` removes image parts from assistant messages before the vision
  capability check and provider request; the vision check applies only to user
  messages.
- Provider adapters ignore images in assistant turns, preventing Anthropic from
  rejecting the request with an invalid image content block.

## Stage 46 — Conversation history icons

Status: **implemented** in Build `261216001`.

- Text chats use a rounded chat-bubble outline with three text lines instead of
  the cloud icon.
- Mixed chats use the same bubble shape with diagonal separation between text
  lines and image content; the split has a transparent gap.
- Graphics chats keep the image icon.

## Stage 45 — Cold-start shortcut readiness

Status: **implemented** in Build `261216001`.

- App shortcuts wait for the first settings emission before handling the action.
- Cold-start shortcuts no longer open the model picker prematurely while default
  model settings are still loading.
- Warm and cold starts now behave consistently.

## Stage 44 — Default-model aware app shortcuts

Status: **implemented** in Build `261216001`.

- App-icon shortcuts for New chat and New graphics open directly with the
  default model when the corresponding default is enabled.
- When defaults are disabled, the same shortcuts open the model picker on the
  matching tab.
- Edit graphics uses the default image model when enabled, otherwise offers the
  model picker after selecting reference images.

## Stage 43 — Square-plus new conversation icon

Status: **implemented** in Build `261216001`.

- New-conversation buttons use a rounded square with a plus inside.
- The bottom-right corner has a smaller radius; the other three corners are
  rounder, matching the approved reference.
- Behaviour remains mode-aware.

## Stage 42 — Plus icon for new conversation

Status: **implemented** in Build `261216001`.

- New-chat buttons in the top bar and drawer use a centered plus icon.
- Behaviour remains the same: text chat in chat mode, graphics chat in graphics
  mode.

## Stage 41 — New chat icon refinement

Status: **implemented** in Build `261216001`.

- New-chat square-with-pencil icon refined against the approved blue-tile
  reference: thinner frame, slimmer body, equal gaps around the pencil,
  rounded tip/eraser corners and balanced top/right spacing.
- Added a reusable preview screenshot for the icon.

## Stage 40 — New chat icon and default model search

Status: **implemented** in Build `261216001`.

- New-chat buttons in the top bar and drawer use a square-with-pencil vector
  icon.
- Default model pickers in Settings include a search field filtering by model,
  provider, account and model ID, with a no-matches state.

## Stage 39 — Top bar new conversation and default model settings

Status: **implemented** in Build `261216001`.

- The top bar has a new-conversation icon on the right; it starts a text chat
  in chat mode and a graphics chat in graphics mode.
- Settings now has Default models with on/off switches and model pickers for
  chat and graphics.
- Enabled defaults are applied when a new conversation starts, while history
  still restores each conversation's own model.

## Stage 38 — White shortcut icon tiles at 70% glyph size

Status: **implemented** in Build `261216001`.

- Shortcut icons now use a white rounded-square background inside the drawable.
- Blue glyphs are scaled to 70% of the previous accepted size and centred.
- Shortcut IDs were bumped to `_v10`.
- The preview test now writes a versioned filename to avoid stale chat image
  caching.

## Stage 37 — Final shortcut icon set

Status: **implemented** in Build `261216001`.

- All four shortcut icons were redrawn as clean flat blue glyphs based on the
  approved reference style, without neon or glow.
- Chat bubble tail aligns with the left edge.
- Paperclip uses a thick rounded outline.
- Image and edit-image use a rounded frame with mountains; the edit pencil sits
  diagonally inside the frame with a clean gap.
- Shortcut IDs bumped to `_v9` to force launcher refresh.

## Stage 36 — Optically balanced shortcut glyphs

Status: **implemented** in Build `261216001`.

- All four shortcut glyphs are placed in the same 24 dp viewport with matching
  padding and optical weight.
- The graphics shortcut uses a lighter outlined image instead of a filled square.
- The edit graphics icon combines a smaller outlined image and pencil.
- The paperclip and chat bubble are resized to the same visual height.
- Shortcut IDs were bumped to `_v7`.
- Unused settings shortcut drawables were removed.

## Stage 37 — MVP acceptance

- End-to-end verification across the five providers.
- Security review (credentials, logs, backups, URL handling).
- Accessibility and TalkBack pass.
- Polish/English and Light/Dark/System audit.
- Performance and long-conversation checks.
- Owner device test and acceptance.
- RC/RTM packaging decisions and release keystore.
- Remove the Development mock provider from the production registry before RTM.

## Post-MVP

- First post-RTM update: global and per-model system prompts, per-model edit
  action on the model list, model parameters where available, and per-model
  default effort/thinking/reasoning settings.
- Document workspace: create/edit Markdown and text files, preview, export and
  share.
- Provider refinements: OpenAI Responses API, OpenRouter PKCE, OpenCode Go
  feasibility, provider-native PDF paths.
- Optional reasoning preview.
- No cloud sync or telemetry without explicit owner approval.
