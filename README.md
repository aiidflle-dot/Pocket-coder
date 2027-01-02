# PocketCoder v2 (Android)

A standalone, **Android-only** AI coding assistant in **Kotlin + Jetpack Compose** designed for smartphone screens and mobile keyboards. It can **scaffold new apps**, **edit and push directly to GitHub**, **monitor CI APK builds**, and **develop/improve itself**.

## What's New in v2.0

- **Multi-Provider Free AI + Auto-Fallback**
  - **Google Gemini (Free Tier)**: `gemini-helium`, `gemini-4-hydrogen`, `gemini-3.8-flash`, `gemini-3.5-flash-lite` + live model refresh.
  - **Groq Cloud (Ultra-Fast Free)**: `qwen/qwen3.8-27b`, `openai/gpt-oss-120b`, `openai/gpt-oss-20b` + live model refresh.
  - **OpenRouter (Free Models)**: `openrouter/free` auto-router + live `$0` / `:free` discovery.
  - **Custom OpenAI-Compatible Endpoint**: Connect Cerebras, NVIDIA NIM, Mistral, DeepSeek, or a **local unlimited Ollama / llama.cpp server** (`http://127.0.0.1:11434/v1` permitted via `network_security_config.xml`).
  - **Auto-Fallback**: When a provider returns `429`, `402`, `404`, or `502/503/504`, PocketCoder automatically rotates across backup free models and your other configured providers (showing which fallback answered).
  - *Honest note*: No app can bypass cloud provider rate limits legitimately—stacking multiple free providers or using a local/self-hosted model gives continuous, unlimited-feeling coding without breaking API rules.
- **Easier GitHub Integration**
  - **1-Tap Pre-filled Token Button** in Settings opens GitHub with `repo,workflow` already checked.
  - **1-Tap Paste Buttons** on every key/PAT field (auto-verifies GitHub PAT on paste).
  - **Create New App Repo** directly from the Repo tab (`+ New App Repo`).
  - **Optional Pull Request creation** right after committing to a new branch.
  - Bug fixes: SHA tracking after commits (fixes consecutive Editor pushes), >1MB Git Blob read fallback, slash-safe branch tree lookups, and repo pagination.
- **Self-Improvement Mode & GitHub Actions Monitor**
  - **Improve PocketCoder** shortcut opens `aiidflle-dot/Pocket-coder` (configurable in Settings).
  - **Builds & GitHub Actions Sheet**: view CI run status, **Download APK**, **Trigger Build**, **Retry**, or tap **Fix with AI** to pull failed job logs straight into Chat and generate a fix commit.
- **Editor & Reliability Fixes**
  - **Undo / Redo** buttons in the mobile editor toolbar.
  - Fixed Gemini alternating-role / leading-model turn `400` errors.
  - Smart per-provider context budgeting, truncation warning banners in Diff Preview, and compact chat history persistence.
  - Upgraded `.github/workflows/build.yml` to Node 24 actions (`checkout@v5`, `setup-java@v5`, `setup-gradle@v6`, `upload-artifact@v5`).

## Build & Install Directly From Your Phone (No PC Needed)

1. Push changes to GitHub — [`.github/workflows/build.yml`](.github/workflows/build.yml) runs unit tests and builds the debug APK automatically.
2. Open the workflow run under **Actions** (or tap the Build icon inside PocketCoder's **Repo** tab) → **Artifacts** → download **`PocketCoder-debug-apk`**.
3. Unzip `PocketCoder-debug.apk` and tap to install.

## Security

- Zero hardcoded keys or tokens.
- All API keys and GitHub PAT are encrypted locally via `AndroidKeyStore` (`AES/GCM/NoPadding`), with `android:allowBackup="false"`.
- HTTPS enforced for all remote traffic; cleartext HTTP allowed strictly on `localhost` / `127.0.0.1` for local on-device AI servers.

## Local Build & Tests (Optional)

```bash
./gradlew testDebugUnitTest assembleDebug
```
