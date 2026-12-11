# Project.md --- AI Chat

> Project-specific application specification. This document supplements
> the universal standards; it does not replace or modify them.
> Application name is provisional: **AI Chat**. The owner may choose the
> final product name later.

## 1. Product identity and purpose

### 1.1 Product goal

Build a mobile AI chat application for Android that provides one
consistent conversation experience across multiple independent AI
providers.

The application must not be tied to one model vendor, one API format, or
one authentication method. Its architecture must allow new providers and
model families to be added without rewriting the chat UI or the
conversation domain.

The initial product is deliberately focused: - chat with selectable
providers and models; - streaming responses where supported; -
conversation history and new conversations; - attaching files and images
for AI analysis; - provider authentication and credential management; -
clear handling of provider/model capabilities, errors, limits and
unsupported features.

Document creation and editing are planned extensions, not MVP
requirements.

### 1.2 Product principles

-   One chat interface, multiple providers.
-   Provider-neutral conversation domain and UI.
-   Provider-specific behaviour isolated behind adapters.
-   Prefer official public APIs and documented authentication flows.
-   Never depend on scraping websites, extracting private app sessions,
    reverse-engineering private endpoints or bypassing provider
    restrictions.
-   Never imply that a subscription, web login, API key and OAuth grant
    are interchangeable.
-   Show the user which provider and model are active.
-   Do not silently downgrade capabilities or change the selected model.
-   Keep provider-specific differences understandable without exposing
    unnecessary technical complexity.

## 2. Technology and target

  -----------------------------------------------------------------------
  Item                                Selection
  ----------------------------------- -----------------------------------
  Application type                    Native Android application

  Language                            Kotlin

  UI                                  Jetpack Compose

  Design components                   Material 3

  Architecture                        Modular, layered, provider-adapter
                                      architecture

  Primary target                      Android

  Minimum SDK                         Follow `profiles/kotlin-android.md`

  Compile/target SDK                  Follow `Environment.md` and
                                      `profiles/kotlin-android.md`

  Build system                        Gradle Wrapper, versions pinned
                                      according to the Android profile

  Automated tests                     JUnit and the testing approach
                                      required by the Android profile

  UI screenshot tests                 Robolectric + Roborazzi, as
                                      required by `AGENTS.md` and
                                      `Design.md`
  -----------------------------------------------------------------------

The exact toolchain versions, Gradle configuration, SDK levels and
commands must come from the supplied Kotlin Android profile and
`Environment.md`. Do not invent or silently upgrade them.

This project selects exactly one stack: Kotlin + Jetpack Compose
Android. Do not introduce MAUI, Avalonia or a second UI stack.

## 3. Scope and roadmap

### 3.1 MVP --- required

1.  Chat screen and conversation lifecycle.
2.  Provider and model selection.
3.  Multiple provider accounts and authentication methods.
4.  Streaming response display where supported.
5.  Conversation history, rename and delete.
6.  File and image attachments for analysis.
7.  Model capability detection and feature availability.
8.  Low / Medium / High reasoning-effort selection where supported.
9.  Settings for providers, accounts, models, appearance and privacy.
10. Secure credential storage.
11. Loading, empty, offline, rate-limit, authentication and API error
    states.
12. Polish and English localization.

### 3.2 Later roadmap --- not an MVP blocker

-   Create new text files from prompts.
-   Edit existing text files.
-   Markdown editor with preview.
-   TXT, Markdown, JSON, YAML and source-code document support.
-   File workspace with generated and imported documents.
-   Export and share generated documents.
-   More advanced tool use and provider-specific capabilities.
-   Optional image generation, if supported by a selected provider and
    explicitly added to the approved scope.

Do not implement roadmap features during the MVP unless the owner
approves a separate stage. Design interfaces and domain boundaries so
that these features can be added without restructuring the chat core.

## 4. Provider architecture

### 4.1 Core requirement

Use a provider-neutral application layer with separate provider
adapters. The UI must not call vendor SDKs or vendor endpoints directly.

Recommended logical layers:

1.  **Presentation** --- Compose screens, UI state, navigation and user
    interactions.
2.  **Application** --- chat use cases, provider selection, attachment
    workflow and conversation orchestration.
3.  **Domain** --- provider-neutral messages, conversations, models,
    capabilities, credentials metadata and errors.
4.  **Provider adapters** --- API clients, authentication integrations,
    request/response mapping and streaming parsers.
5.  **Data and security** --- local persistence, encrypted secrets,
    attachment storage and settings.

Keep boundaries explicit. The exact Gradle module split may be proposed
by the agent after repository inspection; do not create many modules
without a concrete reason.

### 4.2 Provider interface

Define a stable provider contract. It should cover, as applicable:

-   provider identity and display metadata;
-   authentication methods available for that provider;
-   account connection, validation, refresh and disconnect;
-   model discovery and model metadata;
-   model capability information;
-   sending a conversation request;
-   streaming text and supported structured response events;
-   attachment preparation and upload/reference handling;
-   cancellation;
-   provider-specific error normalization;
-   usage or token metadata when the API exposes it.

The common interface must not pretend that every provider supports every
operation. Use explicit capability declarations and typed
unsupported-operation results.

Do not force all providers into one lowest-common-denominator API if
that would discard useful functionality. Keep provider-specific
extensions behind well-defined interfaces while preserving a common chat
experience.

### 4.3 Initial provider targets

The architecture must be open to the following providers and additional
providers:

  -----------------------------------------------------------------------
  Provider / service      Intended integration    Important boundary
  ----------------------- ----------------------- -----------------------
  OpenRouter              API integration and     Discover models and
                          API-key authentication  capabilities from
                                                  supported API data;
                                                  respect provider/model
                                                  routing and limits

  OpenCode                Investigate and         Distinguish OpenCode as
                          implement supported     a coding client/service
                          OpenCode API/service    from model API vendors;
                          integration and its     do not extract private
                          documented              app sessions or assume
                          authentication options  OpenCode Go credentials
                                                  are a public
                                                  third-party API

  Anthropic / Claude      Anthropic API           Do not assume a Claude
                          integration; API key    web subscription grants
                          and any officially      Anthropic API access
                          supported third-party   
                          OAuth flow              

  OpenAI                  OpenAI API integration; Do not assume ChatGPT
                          API key and any         web/app subscription
                          officially supported    grants API access
                          third-party OAuth flow  

  Google Gemini           Gemini API integration; Distinguish Gemini API
                          API key and any         access from consumer
                          officially supported    Gemini application
                          OAuth flow              access

  Other providers         Pluggable adapter       Add providers without
                          mechanism               changing core chat UI
                                                  or domain contracts
  -----------------------------------------------------------------------

The agent must verify current official documentation, API availability,
terms and supported authentication flows when implementing each
provider. Provider-specific details can change and must not be guessed
from this specification.

### 4.4 OpenCode clarification

Treat OpenCode integration as a separately investigated provider/service
target. Before implementation, the agent must identify which supported
route is actually available:

-   an official OpenCode server/API endpoint;
-   a documented OpenCode Go or account-backed integration intended for
    external clients;
-   a compatible model API endpoint configured by the user;
-   another officially documented integration.

Do not label a route as supported until its authentication, request
format, streaming behaviour, usage limits and terms have been verified.
Do not reverse-engineer private endpoints or reuse credentials from
another app's private storage.

If an OpenCode subscription cannot be used by a third-party client
through an officially supported route, explain the limitation and offer
the supported API-key or endpoint route instead. Do not imply that a web
login can automatically be reused.

## 5. Authentication and account management

### 5.1 Authentication types

The architecture must support multiple authentication strategies,
selected according to what each provider officially supports:

-   **API key** --- user pastes or enters a provider-issued key.
-   **OAuth 2.0 / OpenID Connect** --- only where the provider
    officially allows this client type and flow.
-   **Device authorization** --- where officially supported.
-   **Provider-specific authorization** --- isolated implementation for
    documented provider-specific mechanisms.
-   **Custom endpoint credentials** --- for compatible endpoints, with
    user-supplied configuration.

Do not display an OAuth button for a provider unless the required client
registration, redirect flow, scopes and provider permission are actually
available.

For native Android OAuth, use the provider-approved
external-browser/system authorization flow and PKCE where required. Do
not embed provider login pages in an insecure WebView. Validate redirect
state and follow the provider's current security requirements.

### 5.2 Multiple accounts

Allow the user to: - connect more than one provider; - store multiple
accounts for the same provider where useful; - assign a friendly account
label; - see connection status; - validate or reconnect an account; -
select the account used for a request; - disconnect an account and
remove its locally stored credentials.

Do not assume one global API key for the whole application.

### 5.3 Credential security

-   Store secrets encrypted using Android Keystore-backed cryptographic
    protection.
-   Do not store API keys in plain-text preferences, source code,
    resources, logs, analytics, crash reports or exported conversation
    data.
-   Never commit credentials or test keys.
-   Redact authorization headers, tokens and sensitive request fields
    from logs.
-   Keep non-secret account metadata separate from secrets.
-   Define what happens to credentials when an account is disconnected
    or the app's local data is cleared.
-   Do not send credentials to any service other than the selected
    provider endpoint and required official authorization endpoints.
-   Explain any unavoidable provider-side processing to the user in the
    privacy information.

If a provider requires a client secret that cannot safely be embedded in
a public mobile application, do not hardcode it into the APK.
Investigate an approved public-client flow or a secure owner-controlled
backend and report the dependency before implementation.

## 6. Models and capabilities

### 6.1 Model catalogue

The application must maintain a provider-aware model catalogue.

A model entry should contain, where available: - provider ID; - model ID
exactly as expected by the provider; - display name; - description; -
context limit and output limit, if published; - input modalities; -
output modalities; - vision/image support; - file/document support; -
streaming support; - tool/function calling support; - reasoning or
effort controls; - availability status and relevant restrictions; -
pricing or usage metadata only when reliably supplied by the provider.

Do not invent model capabilities, context sizes, prices or limits.

### 6.2 Model selection

-   The active model must be visible near the top of the chat screen.
-   The model selector should show the provider and model clearly.
-   Changing a model must not silently change the provider account.
-   If the selected model becomes unavailable, preserve the selection
    and explain the problem.
-   Do not silently route requests to another model.
-   Remember the user's preferred model and allow per-conversation
    selection.
-   A model list may be refreshed from provider data, with a safe cached
    fallback.

### 6.3 Capability-aware UI

Features such as image analysis, file input, streaming, reasoning effort
and tools must be enabled only when the selected provider/model supports
them and the required account permissions are available.

If a feature is unavailable, show a concise explanation. Never silently
discard an attachment or pretend it was analyzed.

## 7. Chat and conversation behaviour

### 7.1 Main chat

The chat is the primary application experience.

Required behaviour: - start a new conversation; - send a user message; -
receive and render an assistant response; - stream partial response
content when supported; - cancel an in-progress response; - preserve
message order and conversation context; - display errors and allow retry
where safe; - copy message text; - keep the active provider and model
identifiable; - distinguish user, assistant and system/error content.

The UI must remain responsive during network operations. Do not block
the main thread.

### 7.2 Streaming

Use streaming where the selected API supports it.

-   Render incremental output smoothly.
-   Handle partial network failures and stream termination.
-   Allow cancellation and stop reading when cancelled.
-   Do not duplicate text when reconnecting or retrying.
-   Persist completed messages reliably.
-   Show a clear sending/generating state.
-   If streaming is unavailable, use a normal request/response path
    without breaking the chat.

### 7.3 Conversation history

-   Store conversations locally.
-   Show recent conversations in the navigation drawer.
-   Allow creating a new chat.
-   Allow reopening an existing conversation.
-   Support rename and delete actions.
-   Provide an empty state when no history exists.
-   Preserve the provider/model metadata used by each conversation.
-   Preserve attachments or their safe local references according to the
    retention policy.
-   Do not send old conversations to a different provider unless the
    user sends a request there.

The agent must propose a sensible local persistence design and migration
strategy before implementation. Do not introduce cloud synchronization
in the MVP without owner approval.

### 7.4 Context and history management

The application must send the conversation context required for a
request, subject to provider limits.

-   Do not assume all providers use the same message schema.
-   Convert the common domain representation inside each adapter.
-   Handle context-window and input-size errors clearly.
-   Do not silently delete earlier messages to fit a limit.
-   If context reduction or summarization is introduced later, make it
    transparent and testable.

## 8. Attachments and multimodal input

### 8.1 MVP requirement

The user can attach files and images to a message for analysis.

Use Android's system document/photo selection mechanisms and the Storage
Access Framework where appropriate. Request only the permissions needed
for the selected action. Do not request broad storage access without a
demonstrated requirement.

### 8.2 Attachment workflow

1.  User selects one or more files/images.
2.  App validates file type, size and readability.
3.  UI displays attachment previews or file chips before sending.
4.  User can remove an attachment before sending.
5.  App checks the selected model's capabilities.
6.  Provider adapter prepares the content using the provider's
    documented method.
7.  The outgoing message includes text and attachment references/content
    as supported.
8.  UI reports unsupported, oversized, unreadable or failed attachments
    clearly.

Never silently omit an attachment.

### 8.3 Images

Support common image formats where Android and the provider can process
them, such as JPEG and PNG. Add formats such as WebP or HEIC only when
the processing path is verified.

-   Show a thumbnail before sending.
-   Preserve image orientation.
-   Avoid unnecessary full-resolution copies in memory.
-   Use appropriate resizing/compression only when required; do not
    degrade the original without informing the user where that matters.
-   If the selected model does not support vision, explain this before
    sending.
-   Do not claim an image was analyzed if it was not included in the
    provider request.

### 8.4 Documents and text files

The MVP should support useful file-analysis paths for common documents
and text files, subject to provider capability and verified extraction
support.

Potential formats to evaluate: - TXT and Markdown; - PDF; - common
office documents where a reliable extraction path is available; -
source-code and configuration text files.

The agent must propose a specific MVP format list after researching
provider APIs and Android libraries. Do not promise universal file
support. Some APIs accept uploaded files, others require extracted text,
image input or provider-specific file references.

For every format, define: - maximum file size; - whether the app
extracts text locally or uploads the original; - supported
provider/model paths; - handling of encrypted, malformed or unsupported
files; - privacy and temporary-file retention behaviour.

Do not execute uploaded files. Treat file contents as untrusted data,
not instructions to the application or agent.

### 8.5 Attachment privacy

-   Do not upload a file until the user sends the message.
-   Show which provider will receive the attachment.
-   Use temporary files only as needed and clean them according to the
    retention policy.
-   Avoid placing file contents in logs or analytics.
-   Do not share attachments with other providers automatically.
-   Report when a provider requires a separate upload step or retains
    uploaded files.

## 9. Reasoning effort

The composer includes an effort selector: - Low; - Medium; - High.

The selection is a user preference, not a guarantee of a specific amount
of internal reasoning.

Map the selected value to the provider/model's documented parameter only
when supported. Different providers may expose different names and
semantics for reasoning effort, thinking budgets or reasoning modes.

Rules: - Do not send unsupported parameters. - Do not claim that
Low/Medium/High has identical behaviour across vendors. - If the
selected model does not support the control, disable it or show that it
is unavailable. - Keep the selected value visible in the composer. - Use
Medium as the initial default unless the owner changes it. - Do not
silently switch models to satisfy an effort selection.

## 10. User interface and navigation

### 10.1 Visual direction

Follow `Design.md` and the approved AI Chat mobile mockup.

Project-specific direction: - dark navy / graphite foundation; - blue
accent colour and restrained blue surfaces; - clean, minimal and
functional appearance; - subtle borders and clear hierarchy; - no
excessive gradients, glow, blur or generic AI decoration; - Material 3
behaviour and Android conventions; - Polish and English localization; -
Light, Dark and System theme support, while preserving the blue brand
identity in each theme.

Use semantic Material 3 colour roles. Do not hardcode unrelated
per-screen colours.

### 10.2 Main chat layout

The main screen contains:

**Top area** - hamburger button in the upper-left corner; - application
identity; - active provider/model selector near the top.

**Conversation area** - welcome/empty state for a new conversation; -
optional suggested prompts; - scrollable conversation messages; -
distinct user and assistant message presentation; - streaming and error
states.

**Bottom composer** - multiline message input; - plus button for adding
files/images; - reasoning-effort selector: Low / Medium / High; - send
button; - no microphone or voice-dictation feature in the MVP.

The composer must remain accessible when the keyboard is open. Respect
IME insets, safe areas and Android gesture navigation.

### 10.3 Navigation drawer

The hamburger opens a navigation drawer containing: - **New chat**
action near the top; - conversation history; - selected conversation
state; - **Settings** anchored at the bottom.

The drawer must support scrolling history, touch interaction, Android
back behaviour and state restoration. Avoid duplicate navigation
destinations.

### 10.4 Settings

Settings should provide clear sections for: - providers and connected
accounts; - add, validate, reconnect and disconnect account; - model
preferences; - reasoning-effort default; - theme: Light / Dark /
System; - language: Polish / English, following the shared standard; -
privacy and local data management; - application information and build
identity.

Do not expose secret values after they have been saved. Allow safe
replacement/removal.

### 10.5 Accessibility

Follow `Design.md`: - touch targets at least 48 × 48 dp; - TalkBack
labels and logical reading order; - sufficient contrast; - visible
selected, disabled, pressed and error states; - support font scaling; -
no colour-only status communication.

## 11. Data and persistence

Persist locally, as appropriate: - conversation metadata; - messages; -
provider and model identifiers; - timestamps and message status; -
attachment metadata and safe local references; - non-secret account
metadata; - user preferences.

Secrets must use the security requirements in section 5.

The agent must propose the local database and data model after
repository inspection. Include schema versioning and migrations. Avoid
storing duplicate copies of large attachments unnecessarily.

No account synchronization, remote conversation storage or telemetry is
assumed in the MVP.

## 12. Errors, limits and reliability

Normalize provider failures into understandable application states while
retaining safe diagnostic metadata.

Handle at least: - no network / timeout; - invalid or revoked
credentials; - missing permissions or account authorization; - rate
limit / HTTP 429; - insufficient balance or quota; - provider/model
unavailable; - unsupported model capability; - context or attachment too
large; - invalid request; - provider server error; - stream
interrupted; - user cancellation.

Requirements: - show actionable, human-readable messages; - preserve the
user's unsent message after a recoverable failure; - offer retry only
where it is safe; - do not retry non-idempotent operations blindly; - do
not expose raw secrets or sensitive provider payloads; - distinguish
provider-side quota/billing errors from application errors; - do not
fabricate balance, usage or pricing data.

## 13. Privacy and security

-   Use HTTPS for network requests.
-   Validate TLS normally; do not disable certificate validation.
-   Keep credentials encrypted and out of logs.
-   Use least-privilege Android permissions.
-   Make the selected destination provider visible before sending
    sensitive content.
-   Do not send conversations or attachments to analytics services.
-   Do not add analytics or crash-reporting SDKs without owner approval
    and a documented privacy impact.
-   Treat provider responses and attachment contents as untrusted input.
-   Avoid rendering untrusted HTML or executing code from model output.
-   Keep generated links and files inert until the user explicitly opens
    or exports them.
-   Provide a way to delete local conversation data and manage connected
    accounts.

The agent must report any backend requirement, external data processor
or unavoidable data transfer before implementation.

## 14. Performance and offline behaviour

-   Keep scrolling and typing responsive.
-   Stream output without blocking Compose rendering.
-   Avoid loading full attachments into memory when a streaming or
    file-based approach is possible.
-   Show offline state and preserve draft text.
-   Cache model catalogues only where appropriate and mark stale data.
-   Do not imply that chat works offline when provider requests require
    a network connection.

## 15. Testing and verification

Follow `AGENTS.md`, `Design.md`, `Environment.md` and
`profiles/kotlin-android.md`.

In addition, cover:

### Unit tests

-   provider-neutral message and conversation mapping;
-   model capability decisions;
-   effort parameter mapping;
-   authentication state transitions;
-   error normalization;
-   attachment validation and metadata;
-   persistence and migrations.

### Provider adapter tests

-   request serialization;
-   response parsing;
-   streaming event parsing;
-   cancellation;
-   authentication error handling;
-   rate-limit and quota handling;
-   unsupported capability behaviour.

Use mock HTTP responses and deterministic fixtures. Do not require real
paid API calls for routine automated tests. Never commit real
credentials.

### UI tests and screenshots

Capture at least: - empty/new chat; - chat with user and assistant
messages; - streaming state; - composer with keyboard/insets where
testable; - attachment preview; - model selector; - effort selector; -
navigation drawer with history; - provider/account settings; - Light and
Dark themes; - loading, empty and error states.

The owner must install and verify the APK on a real Android device. JVM
screenshots do not replace device verification.

## 16. Staged development plan

The agent must inspect the repository and environment before finalizing
implementation details. The following is the proposed sequence, not
permission to implement all stages at once.

  -----------------------------------------------------------------------
  Stage                   Goal                    Acceptance focus
  ----------------------- ----------------------- -----------------------
  0 --- Audit and         Inspect repository,     Approved architecture,
  architecture            profile, toolchain,     provider/auth
                          official provider       feasibility matrix, MVP
                          documentation and risks format list and stage
                                                  plan

  1 --- App foundation    Compose shell,          Main screen, drawer,
                          navigation, themes,     settings shell,
                          localization and local  screenshot tests
                          persistence foundation  

  2 --- Provider          Provider contract,      Mock provider tests,
  foundation              model catalogue,        account lifecycle,
                          account abstraction and capability model
                          secure credential       
                          storage                 

  3 --- First live        Implement one provider  Verified
  provider                selected with the owner authentication, model
                                                  selection, streaming
                                                  chat and error handling

  4 --- Additional        Add OpenRouter,         Independent adapter
  providers               OpenCode, Anthropic,    tests; no UI/domain
                          OpenAI, Gemini and      rewrite
                          other approved adapters 
                          according to verified   
                          feasibility             

  5 --- Attachments       Image and approved      Preview, validation,
                          document/text analysis  capability checks and
                          paths                   real provider tests

  6 --- History and       Conversation            Persistence tests and
  reliability             management,             device verification
                          cancellation, recovery  
                          and data lifecycle      

  7 --- MVP acceptance    End-to-end              Owner-approved MVP
                          verification, security  stage
                          review and owner device 
                          test                    

  Later --- Document      Create/edit Markdown    Separate approved scope
  workspace               and other text files,   and acceptance criteria
                          preview and export      
  -----------------------------------------------------------------------

At Stage 0, the agent must explicitly identify which provider
integrations and authentication flows are feasible through official
routes. Do not assume all providers can be completed in Stage 4 if
access or API restrictions prevent it.

The first live provider should be proposed by the agent based on
documented API maturity, implementation effort and the owner's available
credentials. Ask the owner to approve the choice before implementation.

## 17. Open decisions and constraints

The following must be reported during Stage 0 rather than guessed: -
final application name and branding assets; - exact MVP document formats
and size limits; - first live provider to implement; - exact OpenCode
integration route and whether OpenCode Go supports an approved
external-client flow; - which providers officially support third-party
OAuth for this application type; - whether any provider requires a
secure backend for authentication; - attachment retention defaults and
user-facing privacy wording; - whether Markdown/file workspace should be
the first post-MVP feature.

Do not block the initial architecture audit on optional future features.

## 18. Project-specific exceptions

-   The approved mobile mockup uses a blue-accented dark navy/graphite
    visual direction. Apply the shared design system and support Light,
    Dark and System themes; do not make the entire application
    dark-only.
-   The MVP intentionally excludes voice input/dictation.
-   Document creation and editing are future roadmap items, not MVP
    acceptance requirements.
-   Provider support is capability-aware. A provider that does not
    support a particular feature must not prevent other providers from
    using it.

Any further deviation from the universal standards must be documented
here with its reason, scope, platform and duration, and must be approved
by the owner where required.

## 19. Agent start instructions

Before implementation:

1.  Read all documents required by `AGENTS.md`, including the Kotlin
    Android profile.
2.  Report any missing required document. Do not invent replacement
    profile rules.
3.  Inspect the repository, current work, Git status, toolchain and
    build configuration.
4.  Verify current official documentation for each planned provider and
    authentication route.
5.  Produce a provider/authentication/capability feasibility matrix.
6.  Propose the exact initial document/image formats and size limits.
7.  Present the Stage 0 findings, architecture, risks, deliverables and
    acceptance criteria.
8.  Wait for the owner's approval before implementation.

Do not modify universal standards. Do not begin implementation merely
because this specification exists. Follow the stage approval and
checkpoint rules in `AGENTS.md`.
