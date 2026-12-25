# PocketCoder (Android)

A standalone, **Android-only** AI coding assistant inspired by Claude Code, built with **Kotlin + Jetpack Compose** and strictly designed for smartphone touch screens and mobile keyboards. Zero PC, desktop, or web runtime required.

## What's Inside

- **Free AI Backends (bring your own free key in Settings)**
  - **Google Gemini Free Tier** (`gemini-3.8-flash`, `gemini-helium`, `gemini-3.6-flash`, `gemini-3.5-flash-lite`) via `generativelanguage.googleapis.com/v1beta` with `x-goog-api-key` header.
  - **OpenRouter Free Models** (`openrouter/free` router, `z-ai/glm-5.3:free`, `nvidia/nemotron-3-ultra-550b-a55b:free`, `google/gemma-4-31b-it:free`, and live discovery of all `$0` models).
  - Live **Refresh Models** and **Test Key** buttons in Settings.
- **GitHub REST API v3 Integration**
  - Personal Access Token (PAT) stored locally and encrypted with **Android Keystore AES-256-GCM** (`allowBackup="false"`).
  - Browse public and private repositories, switch or create branches, navigate folders, create new files, and pin files into Chat context.
  - **Unified Mobile Diff Preview** with line numbers, color-coded additions/deletions, wrap vs. horizontal scroll toggle, hunk vs. full-file toggle, multi-file tabs, optional **create new branch before committing**, and direct **Commit & Push** (single-file Contents API + atomic multi-file Git Data API commits).
- **AI Coding Chat + Agentic Loop**
  - Native markdown & copyable syntax-highlighted code blocks.
  - Structured file edit blocks (`<<<FILE>>>` / `<<<END_FILE>>>`) become interactive cards with **+N / -M** stats, **Edit**, **Review Diff**, and **Review & Commit All**.
  - `<<<READ_FILE>>>` requests surface a one-tap **Load & Send Back** card (or optional auto-fetch up to 3 hops in Settings).
- **Local File Viewer/Editor & Phone Storage Export**
  - Persistent app-private scratchpad workspace with line numbers, lightweight syntax tinting, font size controls, word wrap toggle, and a **Quick Code Symbol Bar** (`Tab`, `{`, `}`, `(`, `)`, `[`, `]`, `=`, `;`, `:`, `"`, `'`, `<`, `>`, `/`, `_`, `->`, `$`) docked right above the Android keyboard.
  - **Export to Downloads** (`Downloads/PocketCoder/` via `MediaStore` on Android 10+), **Save As** (Storage Access Framework folder picker), **Import from Phone**, and **Share File**.

## Build & Install Directly From Your Phone (No PC Needed)

1. Create a new GitHub repository and push this folder to it.
2. GitHub Actions automatically runs [`.github/workflows/build.yml`](.github/workflows/build.yml) on every push.
3. Open your repo on your Android phone → **Actions** → latest **Build Android Debug APK** run → **Artifacts** → download **PocketCoder-debug-apk**.
4. Unzip `PocketCoder-debug.apk` and tap it to install (enable **Install unknown apps** for your browser/files app if prompted).

## Setup Inside the App

1. **Free AI API Key** (`Settings` tab):
   - **Gemini**: Create a free key at [aistudio.google.com/app/apikey](https://aistudio.google.com/app/apikey) (no credit card required).
   - **OpenRouter**: Create a free key at [openrouter.ai/keys](https://openrouter.ai/keys) and keep `openrouter/free` or any `:free` model selected.
   - Free-tier providers may review prompts to improve models; avoid pasting production secrets.
2. **GitHub PAT** (`Settings` tab):
   - Create a fine-grained Personal Access Token with **Contents: Read & Write** and **Metadata: Read** for the repositories you want to edit.
   - Tap **Verify Token & Load Repos**.

## Security Notes

- Zero hardcoded keys or tokens anywhere in source code.
- Credentials are encrypted at rest via `AndroidKeyStore` (`AES/GCM/NoPadding`) and excluded from cloud backups (`android:allowBackup="false"`).
- HTTPS only (`android:usesCleartextTraffic="false"`). Requests go directly from your phone to Google Gemini, OpenRouter, and GitHub.
- Note: Free-tier AI quotas (RPM/TPM/RPD) are enforced by each provider per account/project.

## Local Build & Tests (Optional)

```bash
./gradlew testDebugUnitTest assembleDebug
```
