# Dsyphr — multilingual chat

<img src="app/src/main/ic_launcher-playstore.png" width="96" alt="Dsyphr app icon" align="right">

Dsyphr is an Android chat app where each person reads messages in their own language. Messages are translated **on-device** with ML Kit, so the conversation itself never goes to a translation service.

## Features

- Email/password and Google sign-in through Firebase Auth, with email verification.
- Contacts and real-time one-to-one chat backed by Firebase Realtime Database.
- On-device translation for Hindi and Bengali through an English pivot; the original text and the pivot are stored per message.
- Push notifications through Firebase Cloud Messaging.
- Contact search and per-chat settings.
- Jetpack Compose UI with Material 3.

## How it works

```mermaid
flowchart LR
  UI[Jetpack Compose UI] --> AUTH[Firebase Auth]
  UI --> DB[(Firebase Realtime Database)]
  UI --> FCM[Firebase Cloud Messaging]
  UI --> TM[TranslationManager]
  TM --> MLKIT[ML Kit Translate<br/>on-device]
```

Each message stores its original text and an English pivot. When a message is displayed, the pivot is translated into the reader's language on the device; translation models are downloaded on demand, so the first use of a language pair needs connectivity and later use can work offline.

## Tech stack

| Layer | Technology |
|---|---|
| UI | Kotlin, Jetpack Compose, Material 3 |
| Auth | Firebase Auth (email + Google Sign-In) |
| Data | Firebase Realtime Database |
| Messaging | Firebase Cloud Messaging |
| Translation | ML Kit Translate + Language Identification |

## My role

Team project. I built the Compose screens for login, sign-up, contacts, and chat, and integrated the on-device translation flow — model download, the English pivot, and per-message original/pivot storage.

## Getting started

Prerequisites: Android Studio, JDK 17, and a Firebase project.

1. In Firebase, enable Email/Password and Google sign-in, Realtime Database, and Cloud Messaging.
2. Download `google-services.json` and place it at `app/google-services.json`. It is git-ignored and must not be committed.
3. Build and run:

   ```sh
   ./gradlew assembleDebug
   ```

   or use Android Studio's run configuration.

The release workflow uses JDK 17 and reads `GOOGLE_SERVICES_JSON` (base64-encoded) from repository secrets, so CI can build without committing the Firebase config.

## Limitations

- Firebase security rules and the `google-services.json` project are environment-specific.
- Translation quality is ML Kit's on-device model; the English pivot is a deliberate trade-off to cover Hindi and Bengali with one intermediate language.

## License

GPL-3.0 — see [LICENSE](LICENSE).
