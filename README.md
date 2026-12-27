# VoxFlow — 100% On-Device Two-Pass AI Voice Dictation for Android

VoxFlow is a low-latency, **100% offline** Android voice dictation app built with a **two-pass AI architecture** — combining a real-time streaming ASR engine with an on-device LLM refinement pass. Includes:

1. **Standalone Jetpack Compose App** (live word revisions, word-level Before/After Diff view, latency telemetry HUD, model manager, and custom glossary)
2. **System-Wide Voice Keyboard (`InputMethodService`)** (streams underlined interim text directly inside WhatsApp, Gmail, or any Android app via `setComposingText()`, then commits refined text on Stop with 1-tap Raw/Refined revert)
3. **Draggable Floating Overlay Bubble (`TYPE_APPLICATION_OVERLAY`)** (works over any app or keyboard with live streaming card + auto-copy refined output)

Tuned for the **Samsung Galaxy S26 Ultra EU** (Snapdragon 8 Elite Gen 5, Adreno 840 GPU, 12–16 GB RAM, `arm64-v8a`).

---

## Architecture

```mermaid
flowchart LR
    MIC["Mic (16kHz PCM)"] --> CAP["AudioCaptureManager\n(40ms chunks + RMS)"]
    CAP --> P1["Pass 1: Sherpa-ONNX 2.0.4\n(Streaming Zipformer + ORT 1.28.2)"]
    P1 -->|"committed + interim"| UI["Compose App / IME / Overlay"]
    P1 -->|"Stop & Flush"| P2["Pass 2: LiteRT-LM\n(GPU / CPU Fallback)"]
    P2 -->|"on error / no LLM"| FB["Heuristic Refiner\n(0ms Fallback)"]
    P2 --> DIFF["WordDiff + Telemetry HUD\n(TTFW, TTFT, Refine ms)"]
    FB --> DIFF
```

### Why Words Revise Live & Polish on Stop
- **Pass 1 (`sherpa-onnx-2.0.4.aar` with ONNX Runtime `1.28.2`)**: Streams 16 kHz PCM into a real-time Zipformer Transducer (`OnlineRecognizer` + `OnlineStream`) with automatic endpointing. Completed utterances lock into `committedText` while the active sentence updates live in `interimText`. Uses ORT `1.28.2` to avoid the ARMv9 SME `SIGILL` bug present in ORT `1.23.2` on Snapdragon 8 Elite / Oryon CPUs.
- **Pass 2 (`com.google.ai.edge.litertlm:litertlm-android:0.19.0`)**: When Stop is pressed, the raw transcript is wrapped inside `<raw_transcript>...</raw_transcript>` tags and sent to an on-device LLM (Qwen3 1.7B / Qwen3 0.6B / Qwen2.5 1.5B / Gemma 4 E2B GPU) with `ThinkingConfig(enableThinking = false)` to strip fillers, resolve spoken self-corrections (*"Tuesday, actually no, Thursday"* → *"Thursday"*), apply custom glossary casing, and format cleanly without answering dictated questions.

---

## Build & Install

### Prerequisites
- Android SDK (API 35)
- JDK 17–23

### Build Debug APK
```powershell
# 1. Fetch prebuilt sherpa-onnx-2.0.4.aar (56 MB, ships ONNX Runtime 1.28.2)
.\scripts\fetch-libs.ps1   # or ./scripts/fetch-libs.sh on macOS/Linux

# 2. Run unit tests & build APK
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug
```

### Install on Galaxy S26 Ultra
```powershell
adb install -r app\build\outputs\apk\debug\app-debug.apk
```

---

## Models (Downloaded In-App)
Open the **Models** tab on first launch:
- **Pass 1 (Streaming ASR — Sherpa-ONNX 2.0.4 / ORT 1.28.2):**
  - *Parakeet TDT v3 (Auto 25 Langs)* (466 MB, **default recommended** — automatic English, Bulgarian & 23 other European languages in the same transcript with zero manual language button)
  - *Zipformer Kroko EN (Ultra-Light)* (55 MB, English-only)
  - *Bulgarian Zipformer (Ultra-Light)* (68 MB, Bulgarian-only, [`preslaff/bulgarian-asr-zipformer-streaming`](https://huggingface.co/preslaff/bulgarian-asr-zipformer-streaming))
- **Pass 2 (Refinement LLM — Ungated Hugging Face `.litertlm`):**
  - *Qwen3 1.7B (INT4)* — 932 MB (recommended)
  - *Qwen3 0.6B (INT4)* — 328 MB (fastest)
  - *Qwen2.5 1.5B Instruct (Q8)* — 1.5 GB
  - *Gemma 4 E2B-it (GPU)* — 2.28 GB (Adreno 840 GPU flagship)
  - Or tap **Import File** to load any local `.litertlm` file.

---

## Pass 2 Refinement Eval Suite
Tests filler removal, spoken self-corrections, developer jargon, bullet formatting, and **anti-prompt-hijacking** (ensuring dictated questions are edited rather than answered):

```powershell
# Validate test cases schema
python eval\eval_refiner.py --dry-run

# Benchmark any local OpenAI-compatible model (e.g., Ollama)
python eval\eval_refiner.py --base-url http://localhost:11434/v1 --model qwen2.5:1.5b
```
