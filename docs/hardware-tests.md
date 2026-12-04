# Hardware-only test checklist (Curry Chawal)

These tests **cannot be automated in CI** and must be run on the target
hardware — a Xiaomi Redmi Note 5 Pro (Snapdragon 660, 4 GB RAM, arm64-v8a,
Android 10/11). Each item records what to do, what to expect, and the result.

> **Status:** this list was written ahead of on-device testing. Nothing
> marked below has been run on the target device yet — results are to be
> filled in during Phase 6. Do not treat any entry as "verified" until it
> says so.

## A. Inference on device

| # | Test | How | Expected | Result |
|---|------|-----|----------|--------|
| A1 | Download + verify default model | Model Manager → download `q4_k_m` on Wi-Fi | Progress shown; SHA-256 verified; atomic finalize; file lands in `filesDir/models` | ☐ |
| A2 | Download resume | Pause mid-download, resume (same + flaky network) | `Range` resume continues; no corruption; cancel deletes `.part` | ☐ |
| A3 | Load model cold | Load verified model on 4 GB device | Loads without OOM in ~30–60 s; state `ModelReady`; RAM delta noted | ☐ |
| A4 | System prompt + first chat | Send "Hello" | Streams tokens progressively, no flicker, stops at EOG | ☐ |
| A5 | Stop generation mid-stream | Tap stop button while generating | Stream halts; partial text retained with a retry affordance; send button restores | ☐ |
| A6 | Context shift at 1024 tokens | Hold a 40-message conversation | No crash; older context discarded by the shift logic; last turn intact | ☐ |
| A7 | Unload + reload | Unload, then load a different quant | Old model memory freed (watch in `dumpsys meminfo`); new model loads | ☐ |
| A8 | OOM path | Load `q8_0` (675 MB) with minimal free RAM | Load fails gracefully with a user-friendly error, no crash, state resets to `Initialized` | ☐ |
| A9 | Invalid file rejection | Corrupt a copy of the GGUF, attempt load | Rejected with "not a valid model" error, never a native crash/stack trace | ☐ |
| A10 | Benchmark | Run pp/tg bench from Settings | Plausible token/s numbers for SD660; no ANR | ☐ |

## B. UI behaviour on device

| # | Test | How | Expected | Result |
|---|------|-----|----------|--------|
| B1 | Keyboard never covers composer | Focus input, type multi-line | Composer stays visible above the IME; no double inset on Android 10 vs 11 | ☐ |
| B2 | Back press dismisses keyboard first | Press back with keyboard open | Keyboard closes; app does not exit | ☐ |
| B3 | Hardware keyboard | Attach OTG keyboard | Enter sends, Ctrl/Alt+Enter newlines, focus moves | ☐ |
| B4 | Intelligent autoscroll | Scroll up to an old message while streaming | Viewport stays put; "jump to latest" pill appears; tap it to follow | ☐ |
| B5 | Long code blocks | Ask the model to emit a long function | Horizontal scroll inside the code block; screen layout never breaks | ☐ |
| B6 | Process death during chat | Kill process mid-stream, reopen | Chat persists in Room; no duplicated/partial final message; resume possible | ☐ |
| B7 | Interrupted download recovery | Kill app mid-download, reopen | Resume offered or clean retry; no orphan `.part` silently promoted | ☐ |

## C. Performance on target hardware

| # | Metric | Method | Budget | Result |
|---|--------|--------|--------|--------|
| C1 | Model load time | logcat timestamps `Loading model` → `Model ready.` | < 60 s cold | ☐ |
| C2 | Generation throughput | built-in benchmark + timed 128-token generation | ≥ ~8 tok/s text-gen on SD660 | ☐ |
| C3 | Resident memory while idle-with-model | `dumpsys meminfo` | model RSS + app < 2.2 GB | ☐ |
| C4 | UI jank while streaming | `dumpsys gfxinfo` frame drops | < 5% janky frames | ☐ |
| C5 | Thermal behaviour | 10 min of continuous generation | No thermal throttling crash; app stays responsive | ☐ |

## D. Storage

| # | Test | How | Expected | Result |
|---|------|-----|----------|--------|
| D1 | Low remaining space | Free space < model size | Clear pre-check warning before download starts | ☐ |
| D2 | 4 GB device + large quant | Download `q8_0` (675 MB) | "Large model on this device" advisory shown; load still offered | ☐ |
| D3 | Delete model | Model Manager delete | File + metadata removed; active chat model indicator clears | ☐ |

**Notes on running these:** the app ships unsigned in dev; install the debug
APK via `adb install -r app/build/outputs/apk/debug/app-debug.apk`. Logcat
filter: `tag:InferenceEngine`. Record results back into this table before
claiming any capability as verified in the README.
