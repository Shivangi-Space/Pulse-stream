# PulseStream — Native Kotlin + Jetpack Compose AI Streaming Client

A native Android (Kotlin + Jetpack Compose) LLM streaming client engineered around **low-latency SSE transport**, **60/120fps incremental Markdown rendering**, **native voice input**, and **in-app TTFT & frame-jank telemetry**.

## Key Capabilities

1. **Chunked SSE Streaming + Instant Cancellation (`OpenAiSseClient`, `SseLineParser`)**
   - Streams OpenAI / Perplexity-compatible `/chat/completions` (`stream = true`) over OkHttp `BufferedSource.readUtf8Line()` inside a `callbackFlow`.
   - Cancelling the active coroutine immediately invokes `call.cancel()` to abort the in-flight socket.
   - Includes a deterministic, zero-API-key **Simulated SSE** engine (`LocalMockSseClient`) with configurable TTFT and token cadence for reproducible offline benchmarking.

2. **Incremental Markdown Rendering (`IncrementalMarkdownParser`, `IncrementalMarkdownView`)**
   - Splits responses into block-level structures (`Heading`, `Paragraph`, `CodeBlock`, `BulletItem`, `NumberedItem`, `BlockQuote`, `Divider`) with deterministic Compose `key(messageId_blockIndex)` stability.
   - Handles **unclosed Markdown mid-stream** (e.g. unclosed ```` ```kotlin ```` code fences, unclosed `**bold`, unclosed `` `code ``) without syntax flicker or layout jumps.
   - Supports **16ms Frame-Paced Token Coalescing** (toggleable in Settings for A/B jank benchmarking).

3. **Native Voice Input Pipeline (`VoiceInputManager`)**
   - Wraps Android `SpeechRecognizer` in a lifecycle-safe `StateFlow<VoiceState>`.
   - Streams live partial transcripts (`onPartialResults`) and RMS dB audio levels (`onRmsChanged`) to an animated Compose mic indicator.
   - Declares `<queries>` for `android.speech.RecognitionService` for Android 11+ (API 30+) compatibility.

4. **Performance Telemetry & Benchmarking (`FrameJankTracker`, `TelemetrySheet`)**
   - **TTFT (Time-to-First-Token)**: `System.nanoTime()` delta from request dispatch to first non-empty token.
   - **Frame Jank**: `Choreographer.FrameCallback` tracks total frames, jank frames (`>16.67ms`), severe jank (`>33.33ms`), and `p95` frame time during active streaming.
   - **A/B Benchmark History**: Stores the last 20 runs so you can compare `Coalesced (16ms)` vs `Unbatched` directly on-device.

## Project Structure

```text
app/src/main/java/com/pulsestream/app/
├── data/
│   ├── streaming/
│   │   ├── LlmStreamingClient.kt
│   │   ├── LocalMockSseClient.kt
│   │   ├── OpenAiSseClient.kt
│   │   ├── SseLineParser.kt
│   │   └── StreamEvent.kt
│   └── voice/
│       └── VoiceInputManager.kt
├── domain/
│   └── markdown/
│       ├── IncrementalMarkdownParser.kt
│       └── MarkdownBlock.kt
├── telemetry/
│   ├── FrameJankTracker.kt
│   └── StreamMetrics.kt
└── ui/
    ├── chat/
    │   ├── ChatContract.kt
    │   ├── ChatScreen.kt
    │   ├── ChatViewModel.kt
    │   ├── IncrementalMarkdownView.kt
    │   ├── SettingsDialog.kt
    │   └── TelemetrySheet.kt
    └── theme/
        └── Theme.kt
```

## Running & Benchmarking

1. Open `d:\Android Project` in Android Studio (or run `./gradlew testDebugUnitTest` / `./gradlew assembleDebug`).
2. Launch on an Android device or emulator (no API key required — defaults to **Simulated SSE**).
3. Tap **Settings** to switch between **Simulated SSE** and **Live API** (e.g. `https://api.perplexity.ai` with model `sonar`) or toggle **Frame-Paced Coalescing (16ms)**.
4. Tap the **TTFT / Jank** pill in the top bar to open the **Streaming & Frame Telemetry** sheet and record your device's metrics:

| Mode | Frame Coalescing | Token Interval | TTFT (ms) | Jank % (>16.67ms) | p95 Frame (ms) |
| :--- | :--- | :--- | :--- | :--- | :--- |
| Simulated SSE | ON (16ms) | 20 ms | _measure on device_ | _measure on device_ | _measure on device_ |
| Simulated SSE | OFF (Unbatched) | 20 ms | _measure on device_ | _measure on device_ | _measure on device_ |
