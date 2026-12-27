# Sightline

**Offline, privacy-first semantic photo search for Android.**
Find photos in your gallery by describing them in plain English, like
"a dog on the beach" or "red car at night". Everything runs on your
device. No cloud, no uploads. *(Formerly Aura.)*

![Demo](docs/demo.gif)

## Features
- **100% offline inference** with ONNX Runtime on the phone's CPU
- **Two builds:**
  - **Sightline Pro (FP32):** fastest indexing, uses native 32-bit CPU math
  - **Sightline Lite (FP16):** half-size model files, for limited storage
- **Fast indexing:** uses Android's `loadThumbnail` API to avoid full-size
  image decoding, and caches embeddings in a Room (SQLite) database so each
  image is processed only once
- **Lookup-table preprocessing:** precomputed LUTs replace per-pixel
  floating-point normalisation when converting images to tensors
- **CLIP ViT-B/32:** separate vision and text encoders for cross-modal matching
- **Prompt ensembling:** each text query is expanded into several prompt
  variations whose embeddings are averaged, improving zero-shot accuracy
- **Jetpack Compose UI** (Material 3) with a dark theme

## How it works
1. **Index (once):** each photo goes through the CLIP image encoder and its
   embedding is saved in Room.
2. **Query:** your text is tokenised (`ClipTokenizer`), expanded into prompt
   variations and passed through the CLIP text encoder.
3. **Rank:** photos are ordered by cosine similarity between the query
   embedding and the stored image embeddings.

## Installation
1. Open the [Releases page](https://github.com/venkatjyoshitpotnuru/Sightline/releases/latest).
2. Download one build:
   - `Sightline_FP32_Fast.apk`: fastest indexing (recommended)
   - `Sightline_FP16_Small.apk`: smaller storage footprint
3. Open the APK on your phone and tap Install (you may need to allow
   installs from unknown sources).

> **Note:** Pro and Lite store embeddings in different formats (32-bit vs
> 16-bit) and cannot share a cache. To switch from Lite to Pro, uninstall
> the old app first.

## Build from source
1. Clone the repo and open it in Android Studio.
2. Place the ONNX models in `app/src/main/assets/`
   ([download link / export script]).
3. Run on a device or emulator.

## Tech stack
Kotlin, Jetpack Compose (Material 3), ONNX Runtime for Android,
Room (SQLite), Kotlin Coroutines and Flow

## 📂 Project Structure
```text
MySearchApp/
├── app/
│   ├── build.gradle.kts                  # Module dependencies (ONNX, Room, Coil, Compose) & build configs
│   └── src/main/
│       ├── assets/                       # Local ONNX models (vision_encoder.onnx, text_encoder.onnx)
│       ├── java/com/example/mysearchapp/
│       │   ├── MainActivity.kt           # Jetpack Compose UI, permissions & search workflow
│       │   ├── SearchViewModel.kt        # UI state management & coroutine orchestration
│       │   ├── OnnxEngine.kt             # ONNX Runtime inference & cosine similarity scoring
│       │   ├── GalleryProcessor.kt       # OS loadThumbnail extraction & LUT tensor conversion
│       │   ├── AppDatabase.kt            # Room (SQLite) entity, DAO & binary float converters
│       │   ├── PromptEnsembler.kt        # Multi-template prompt expansion & vector averaging
│       │   └── ClipTokenizer.kt          # Text tokenization for CLIP encoder inputs
│       └── res/
│           ├── drawable/                 # Sightline native vector icon & branding assets
│           └── values/                   # App strings (strings.xml), colors & dark theme
├── build.gradle.kts                      # Project-level Gradle configuration
├── settings.gradle.kts                   # Project module settings
└── README.md                             # Project documentation
```
## Limitations
- CLIP is weak at counting objects and reading small text in images
- [Language support, e.g. English queries only]
- First launch needs a one-time indexing pass over the gallery

## Future work
- [e.g. image-to-image search, INT8 quantisation, incremental re-indexing]

## Acknowledgements
- OpenAI CLIP (https://github.com/openai/CLIP) and ONNX Runtime
- [Any open-source project you referred to]

## License
[MIT / other]
