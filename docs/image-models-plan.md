# Image model expansion plan

This document records the current state of image-model discovery and the
remaining provider work.

## Implemented — OpenRouter dynamic image catalogue (Stage 64)

- OpenRouter image models are refreshed from `GET /api/v1/images/models`
  instead of relying only on the four curated entries.
- Each model's capabilities come from the API:
  - aspect ratios from `supported_parameters.aspect_ratio`;
  - resolution tiers from `supported_parameters.resolution`;
  - quality levels from `supported_parameters.quality`;
  - maximum image count from `supported_parameters.n`;
  - reference-image support and required minimum from
    `supported_parameters.input_references` + input modalities.
- Curated OpenRouter entries keep their short names, descriptions and known
  price estimates; live capabilities replace the old hand-written lists.
- Discovered models are stored in the Room `image_models` table (schema
  version 8) and merged with curated entries at runtime.
- They appear in the Graphics model picker, default graphics model, chat
  graphics model and the chat `generate_image` tool.
- Images, aspect ratio, resolution, quality and reference-image controls use
  each model's capabilities. Models that require reference images show a clear
  error when none are supplied.
- Unknown cost estimates show "Cost estimate unavailable" instead of a guessed
  price. Curated models keep their known estimates, and actual OpenRouter
  `usage.cost` is still parsed from each response.

## Next — Gemini / Imagen (Stage 65)

### Imagen models

- Discover `imagen-*` models from Gemini `GET /models` entries whose
  `supportedGenerationMethods` includes `predict`.
- Add an Imagen branch in `GeminiAdapter.generateImage` using
  `POST models/{modelId}:predict`:
  - requests: prompt, `sampleCount`, `aspectRatio` (and provider-supported
    options such as person generation when added);
  - response: decode `predictions[].bytesBase64Encoded` and `mimeType`.
- Add `GeminiAdapter.listImageModels` so both Imagen and Gemini image models
  are cached per provider in `image_models` and merged with curated entries.
- Capabilities:
  - aspect ratios from a curated family table until Gemini exposes them;
  - resolutions only where the API/model supports them;
  - reference images disabled for base Imagen generation (Imagen editing is a
    separate endpoint and can follow separately);
  - cost estimates in the existing per-image cost table.
- Surface Imagen in Graphics, default graphics model, chat graphics model and
  the `generate_image` tool automatically through the shared image catalogue.

### Nano Banana / Gemini image models

- Detect additional `*-image*` Gemini models from `/models` in
  `GeminiAdapter.listImageModels`, while keeping the existing `generateContent`
  image path.
- Reuse the API's image-capable generation path and keep curated cost/metadata
  for known Nano Banana entries.

## Next — OpenAI image discovery (Stage 66)

- Add `OpenAiAdapter.listImageModels` using `GET /models` to discover
  `gpt-image-*` and `dall-e-*` models that are currently excluded from chat.
- Keep curated capabilities/costs for known GPT Image models and add a
  capability profile for newly discovered IDs.
- Add DALL-E 3 generation support (sizes/aspect ratios and quality) if it is
  still present in the account's catalogue; DALL-E 2 edits only if needed.
- Ensure dynamic OpenAI image models stay out of chat and work through the
  chat `generate_image` tool.

## Next — OpenCode dynamic image catalogue (Stage 67)

- Reuse the existing OpenCode `/v1/models` response to collect models whose
  output modalities include `image` (they are currently filtered out by
  `isUsableChatModel`).
- Map family routing used by `OpenCodeAdapter.generateImage`:
  - `gpt-image-*` → OpenAI-compatible images endpoint;
  - `gemini-*` → Google-compatible `generateContent`;
  - `grok-*` → xAI-compatible images endpoints.
- Store discovered models in `image_models`, merge with the curated OpenCode
  list and expose them to Graphics and chat tools.
- Parse costs when the OpenCode model catalogue provides image pricing;
  otherwise show the unknown-cost state.

## Out of scope / separate decision

- **Anthropic** has no native image-generation endpoint; image models are
  available there only indirectly through OpenRouter.
- **xAI direct provider** is not registered as a separate provider in Promptly;
  Grok Imagine remains available through OpenCode (and OpenRouter where
  offered). Adding a direct xAI provider requires an owner decision about
  provider credentials and catalogue scope.
- **OpenRouter per-model endpoint pricing**: `/api/v1/images/models` exposes
  capabilities but not pricing. Fetching every model's
  `/images/models/{author}/{slug}/endpoints` record on refresh would require
  many extra requests; this can be added later as a lazy per-selection cost
  lookup if exact per-image estimates for every OpenRouter model are needed.
