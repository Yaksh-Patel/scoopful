# ML Kit GenAI Prompt API — verified shape

Read by the parser chunks (6, 7). Derived by decompiling the resolved artifacts on
2026-10-13, because the published docs omit most signatures. **Don't re-derive this.**

## Artifacts

```kotlin
implementation("com.google.mlkit:genai-prompt:1.0.0-beta4")     // API
implementation("com.google.mlkit:genai-schema:1.0.0-alpha1")    // @Generable / @Guide
ksp("com.google.mlkit:genai-schema-compiler:1.0.0-alpha1")      // generates providers
```
KSP plugin `2.3.12`. Structured output is **alpha** while the prompt API is beta.

## Packages

- `com.google.mlkit.genai.prompt.*` — `Generation`, `GenerativeModel`, `TextPart`, `ImagePart`,
  `SystemInstruction`, `GenerateContentRequest`, `GenerateTypedContentRequest`, `TypedCandidate`
- `com.google.mlkit.genai.common.*` — `FeatureStatus`, `DownloadStatus`, `GenAiException`
- `com.google.mlkit.genai.schema.annotations.*` — `Generable`, `Guide`

## Signatures that matter

```kotlin
Generation.getClient(): GenerativeModel                 // also getClient(GenerationConfig)

// all suspend unless noted
checkStatus(): Int                                      // compare to FeatureStatus.*
isStructuredOutputFeatureAvailable(): Boolean
isSystemPromptAvailable(): Boolean
isThinkingModeAvailable(): Boolean
getTokenLimit(): Int
countTokens(GenerateContentRequest | GenerateTypedContentRequest<T>): CountTokensResponse
warmup(): Unit
download(): Flow<DownloadStatus>                        // not suspend
generateContent(GenerateTypedContentRequest<T>): GenerateTypedContentResponse<T>
```

`FeatureStatus` is an int-constant holder: `UNAVAILABLE`, `DOWNLOADABLE`, `DOWNLOADING`,
`AVAILABLE`. `checkStatus()` returns a plain `Int`, so `when` must have an `else`.

Building a typed request:
```kotlin
generateTypedContentRequest(
    generateContentRequest(TextPart(prompt)) { temperature = 0.1f; candidateCount = 1 },
    NanoMeal::class,
)
```
`generateContentRequest` overloads: `(TextPart)`, `(ImagePart, TextPart)`,
`(SystemInstruction, TextPart)`, `(SystemInstruction, ImagePart, TextPart)`, `(Content)`,
`(SystemInstruction, Content)` — each plus a builder lambda.

Reading the result: `response.candidates.firstOrNull()?.response` is `T?`;
`.finishReason` is `Integer?`. **Null response is a normal outcome** — structured-output
compliance is not guaranteed. Always null-check rather than trusting the type.

## Annotations

```kotlin
@Generable(description: String)
@Guide(description: String, minItems: Int, maxItems: Int,
       minimum: Double, maximum: Double, enumValues: Array<String>)
```
All `@Guide` members appear optional in practice — supplying only `description` compiles.

## Gotchas hit

1. **`@Generable` classes cannot be `internal`.** KSP emits public `*_GeneratedProvider`
   classes referencing them; an internal type fails with "public property exposes its internal
   type argument".
2. **ProGuard keep rules are required** for release — the generated providers read fields
   reflectively, and minification silently yields nulls rather than an error. Rules are in
   `app/proguard-rules.pro`.
3. Not supported on devices with an unlocked bootloader. `minSdk` 26.

## Rate limits and errors (measured on Pixel 9, 2026-10-14)

`GenAiException` has `getErrorCode()` and **`getRetryDelay(): java.time.Duration?`** — honour it.
Codes worth handling by name (`GenAiException.ErrorCode.*`):

| Code | Name | Meaning |
|---|---|---|
| 9 | `BUSY` | Per-app rate limit. Free for ~2 min, then **~1 call per 6 s (~10/min)** |
| 27 | `PER_APP_BATTERY_USE_QUOTA_EXCEEDED` | Longer-term quota. Stop; don't retry-loop |
| 30 | `BACKGROUND_USE_BLOCKED` | Called while the app wasn't in the foreground |
| -104 / -105 / -106 | `STRUCTURED_OUTPUT_*` | Schema invalid / output violated it / ran out of tokens |
| 12 | `REQUEST_TOO_LARGE` | Prompt over the input limit |

Failed calls return in ~60 ms, so a tight retry loop just burns the quota. **Implications for the
app (chunk 6):** one model call per logged meal; at most one retry, honouring `retryDelay`; show
"busy, retrying" rather than an error. Never call Nano from a background worker.

**Latency:** a successful parse took **3.4–4.0 s** (median 3.9 s) with the p0 prompt. That's not
throttling — it was 3.4 s at the start of the run. The ~1.4 s seen in a developer write-up is not
what this prompt and schema get. Cutting output tokens is a chunk 7 priority.
