# Curry Chawal

*A little intelligence, served offline.*

Curry Chawal is a fully offline Android chat assistant. It runs a GGUF model
locally on your phone through a native `llama.cpp` engine (CPU-only, arm64),
with no cloud, no account, and no network traffic after the model has been
downloaded. Conversations are stored only on the device (Room) and are never
transmitted anywhere.

## Architecture

| Layer | What lives there |
|-------|------------------|
| `app/src/main/cpp/` | JNI bridge (`engine.cpp`) over pinned `external/llama.cpp` (llama.cpp + ggml + common, built for `arm64-v8a` with KleidiAI) |
| `com.currychawal.engine` | `InferenceEngine` (interface) and `InferenceEngineImpl` — the only thing that touches native code; runs on a single-threaded IO dispatcher so inference never blocks the UI thread |
| `com.currychawal.data` | Room (chat history), DataStore (settings/model selection), model download manager with SHA-256 verification and atomic finalize |
| `com.currychawal.ui` | Compose screens (splash, welcome, chat, model manager, history, settings), Material 3 theme with warm ivory / espresso design tokens |

Native build: CMake `3.22.1` + NDK `27.0.12077973`. The engine pins
context size 1024, max generation 256 tokens, temperature 0.7, top-p 0.9,
and a conservative 2–4 CPU threads — sized for a 4 GB device.

## Prerequisites

- **JDK 17** (e.g. Temurin 17) — Gradle toolchain is pinned to 17.
- **Android SDK** with:
  - `platforms;android-35`
  - `build-tools;35.0.0`
  - `ndk;27.0.12077973`
  - `cmake;3.22.1`
- **Min SDK 29** / target SDK 35. The target device (Xiaomi Redmi Note 5 Pro,
  arm64-v8a, 4 GB RAM) supports Android 10 (API 29).

The Gradle wrapper ships with the repo (`gradlew`). The Android build tools
are auto-installed if your SDK manager has license access; otherwise accept
the licenses with `sdkmanager --licenses`.

## Building

```sh
# 1. Fetch the pinned llama.cpp submodule (external/llama.cpp)
git submodule update --init --recursive

# 2. Point the build at your SDK (local.properties, auto-created by Android Studio)
#    sdk.dir=/path/to/Android/sdk

# 3. Build the debug APK (compiles the native arm64 engine as part of the build)
./gradlew :app:assembleDebug
```

The debug APK lands at
`app/build/outputs/apk/debug/app-debug.apk` and contains the
`arm64-v8a` native libraries (`libcurrychawal-engine.so`, the shared
`llama`/`ggml` runtime and the KleidiAI CPU backend).

### Unit tests

```sh
./gradlew testDebugUnitTest
```

Hardware-only tests (real inference on-device, OOM behaviour, download
resume over flaky connections, keyboard behaviour on a physical device) are
documented in `docs/hardware-tests.md` and cannot run in CI.

## Models

No model is bundled in the APK. Models are downloaded at runtime from
Hugging Face (the `Qwen/Qwen2.5-0.5B-Instruct-GGUF` repo, LFS files), into
app-private storage. The download manager:

- supports **pause / resume** via HTTP `Range` requests and **cancel**,
- writes to a `.part` temp file and **atomically renames** on completion,
- verifies the file against the catalog **SHA-256** before finalizing
  (a mismatched or truncated download is rejected, never loaded),
- recovers or cleans up interrupted downloads on next launch,
- warns before downloading larger quantizations on low-memory (4 GB) devices.

The default model is `qwen2.5-0.5b-instruct-q4_k_m` (~491 MB).

## CI

`.github/workflows/android.yml` runs on every push to `main`/`master` and on
PRs:

1. checks out the repo **with the llama.cpp submodule**,
2. installs JDK 17 (Temurin),
3. installs the exact Android packages: platform-tools,
   `platforms;android-35`, `build-tools;35.0.0`, `ndk;27.0.12077973`,
   `cmake;3.22.1` (via `android-actions/setup-android@v3`),
4. runs `testDebugUnitTest`,
5. assembles the debug APK (native arm64 build included),
6. assembles the release APK — **signed** when the repository secrets
   below are set, otherwise unsigned,
7. uploads all APKs as a build artifact.

### Optional signed release builds

No signing credentials live in the repository. Configure these GitHub
secrets to produce a signed release APK; each is independent and the
build falls back to an unsigned release when any is missing:

| Secret | Meaning |
|--------|---------|
| `CC_RELEASE_STORE_FILE_BASE64` | base64-encoded `.keystore` / `.jks` file |
| `CC_RELEASE_STORE_PASSWORD` | keystore password |
| `CC_RELEASE_KEY_ALIAS` | key alias |
| `CC_RELEASE_KEY_PASSWORD` | key password |

The keystore is decoded into a runner-local path and passed to Gradle as
`-P` properties (`CC_RELEASE_STORE_FILE`, …) — it is never written to the
repo or the logs.

## Project layout (quick map)

```
├── .github/workflows/android.yml   # CI
├── app/
│   ├── build.gradle.kts           # AGP + native build config + optional CI signing
│   └── src/main/
│       ├── AndroidManifest.xml
│       ├── cpp/                   # JNI engine (engine.cpp, logging.h, CMakeLists.txt)
│       ├── kotlin/com/currychawal/
│       │   ├── MainActivity.kt
│       │   ├── engine/            # InferenceEngine + JNI impl
│       │   ├── data/              # Room, DataStore, model downloads
│       │   └── ui/               # Compose screens + theme
│       └── res/
├── external/llama.cpp            # pinned git submodule (do not bump casually)
└── docs/
```

## Privacy & safety invariants

- No cloud services, no accounts, no ads, no telemetry — ever.
- The `INTERNET` permission exists only for the one-time model download.
- Chat history stays in on-device Room storage; nothing is uploaded.
- Inference runs exclusively on a background single-threaded dispatcher;
  the main thread never blocks on native code.
- Only one model is loaded at a time; unloading frees native memory.
