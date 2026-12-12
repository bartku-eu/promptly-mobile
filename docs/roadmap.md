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

Phase: Pre-Alpha. The owner still needs to run the combined device test and
accept the stages.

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

## Stage 8 — MVP acceptance

- End-to-end verification across the five providers.
- Security review (credentials, logs, backups, URL handling).
- Accessibility and TalkBack pass.
- Polish/English and Light/Dark/System audit.
- Performance and long-conversation checks.
- Owner device test and acceptance.
- RC/RTM packaging decisions and release keystore.

## Post-MVP

- Document workspace: create/edit Markdown and text files, preview, export and
  share.
- Provider refinements: OpenAI Responses API, OpenRouter PKCE, OpenCode Go
  feasibility, provider-native PDF paths.
- Optional reasoning preview.
- No cloud sync or telemetry without explicit owner approval.
