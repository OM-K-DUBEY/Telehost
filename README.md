# TELEHOST — Telegram Bot Cloud & Runtime Console

TELEHOST is a Kotlin + Jetpack Compose Android application backed by **Firebase Authentication** (Google Sign-In via Credential Manager) and **Firebase Cloud Firestore** (`ai-studio-android-telehost-893b8954-87bd-434b-b373-74e93a72aa76`), paired with an on-device **Mozilla Rhino** JavaScript bot sandbox.

## Architecture

- **Authentication**: Google Sign-In via Jetpack Credential Manager + Firebase Auth (`authStateFlow()` root gating).
- **Cloud Persistence**: Firebase Cloud Firestore with owner-scoped `/users/{userId}` profiles, `/bots`, `/bot_logs`, `/notifications`, `/support_tickets`, and `/announcements` secured by strict `firestore.rules`.
- **On-Device Runtime (`LocalJsBotEngine` + `BotHostingForegroundService`)**: Runs JavaScript Telegram Bot API scripts directly on-device inside a `dataSync` Foreground Service and streams logs to Firestore.
- **Package Inspection (`BotPackageInspector`)**: Inspects `.py`, `.js`, and `.zip` bot packages locally for `requirements.txt` / `package.json`, path traversal, and unsafe calls before syncing manifests.

## Developer

- **Name**: Hackerwibes
- **Telegram**: https://t.me/Hackerwibes
