# S I G H T L I N E ✨

Sightline (formerly Aura) is a lightning-fast, offline, and privacy-first visual search application for Android that allows users to explore and find photos in their local gallery using natural language descriptions. Powered by on-device machine learning, everything runs locally on mobile hardware without sending personal images to any cloud server.

[![Download Sightline Pro (FP32)](https://img.shields.io/badge/Download-Sightline_Pro-4FA8FF?style=for-the-badge&logo=android)](https://github.com/venkatjyoshitpotnuru/Aura-VisualSearch/releases/latest)
[![Download Sightline Lite (FP16)](https://img.shields.io/badge/Download-Sightline_Lite-10B981?style=for-the-badge&logo=android)](https://github.com/venkatjyoshitpotnuru/Aura-VisualSearch/releases/latest)

## 🚀 Key Features

* **100% Offline AI Inference**: Utilizes **ONNX Runtime** to execute local machine learning models directly on mobile hardware.
* **Dual Architecture Deployment**: 
  * **Sightline Pro (FP32):** Leverages native CPU hardware acceleration for the fastest possible 32-bit math and gallery indexing.
  * **Sightline Lite (FP16):** Halves the AI model file size using half-precision floats for storage-constrained deployments.
* **Ultra-Fast Indexing Pipeline**: Utilizes Android's `loadThumbnail` API to bypass memory-heavy image decoding, storing vectors persistently using a **Room (SQLite)** database so images are only processed once.
* **Math-Free Tensor Conversion**: Implements pre-computed Lookup Tables (LUTs) to eliminate real-time floating-point math overhead during image processing, increasing gallery sync speeds exponentially.
* **CLIP ViT-B/32 Architecture**: Employs split vision and text encoders for cross-modal semantic matching.
* **Prompt Ensembling**: Automatically expands and averages multi-prompt variations for text queries to maximize zero-shot search accuracy.
* **Premium Minimalist UI**: Designed with Jetpack Compose featuring a custom native-vector logo, high-resolution branding, and a responsive dark-theme aesthetic.

## 📥 Direct Installation

We offer two distinct builds depending on your device's priorities. 

1. Go to the [Releases Page](https://github.com/venkatjyoshitpotnuru/Aura-VisualSearch/releases/latest).
2. Download your preferred version:
   * `Sightline_FP32_Fast.apk` (Recommended for max indexing speed)
   * `Sightline_FP16_Small.apk` (Recommended to save storage space)
3. Transfer or open the APK file on your Android device and tap **Install**.

*⚠️ **Important Note:** Because the Pro and Lite versions serialize data into the database differently (32-bit vs 16-bit arrays), they cannot share the same cache. If you are switching from Lite to Pro, you must completely uninstall the old app before installing the new one.*

## 🛠️ Tech Stack

* **Language**: Kotlin
* **UI Framework**: Jetpack Compose (Material 3)
* **ML Runtime**: ONNX Runtime for Android (`ai.onnxruntime`)
* **Local Database:** Room (SQLite) for high-speed embedding storage and retrieval
* **Concurrency**: Kotlin Coroutines & Flow

## 📂 Project Structure

```text
MySearchApp/
├── app/
│   ├── src/main/
│   │   ├── assets/              # Contains ONNX models and weights (.onnx, .data)
│   │   ├── java/com/example/mysearchapp/
│   │   │   ├── MainActivity.kt  # Main UI, search workflow, and state management
│   │   │   ├── OnnxEngine.kt    # On-device inference and similarity matching
│   │   │   ├── GalleryProcessor.kt # High-speed thumbnail extraction & LUT tensor conversion
│   │   │   ├── AppDatabase.kt   # Room database setup for local embedding cache
│   │   │   └── ClipTokenizer.kt # Text tokenization for model inputs
│   │   └── res/                 # Vector branding, XML UI layouts, and themes
