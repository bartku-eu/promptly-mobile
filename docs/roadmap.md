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

## Next step: Rich message rendering

Status: **planned, not implemented**. Proposed to be inserted before MVP
acceptance; if not approved for MVP, it becomes the first post-MVP step.

### Scope

- Render assistant and user messages as Markdown instead of plain text.
- CommonMark subset: paragraphs, headings, bold/italic, strikethrough, lists,
  blockquotes, inline code, fenced code blocks, links and tables.
- Syntax highlighting for fenced code blocks with a language hint.
- Code blocks: monospace, horizontal scrolling, copy action, light/dark
  theme-aware colours, readable at large font scales.
- Streaming: render partial Markdown without flicker; throttle re-parsing while
  tokens arrive.
- Links remain inert until the user explicitly taps them; no automatic opening.
- No HTML or JavaScript rendering, no WebView, no remote images by default.
- Treat model output as untrusted input; validate URL schemes and keep code
  inert.
- Keep provider, domain and persistence layers unchanged.

### Verification

- Unit tests for Markdown parsing and code-language handling.
- Screenshot tests for light/dark, lists, headings, tables, long code blocks and
  a partially streamed message.
- Copy/select and TalkBack checks.
- Real-device check by the owner.

### Dependencies / decisions

- Choose a maintained Compose Markdown renderer and syntax-highlighting library,
  or a small custom parser plus highlighter. Verify licences and pinned versions
  before implementation.
- Confirm whether this is part of MVP acceptance or a post-MVP enhancement.

## Stage 7 — MVP acceptance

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
