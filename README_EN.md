<div align="center">

# DeepSeek REbu

**A native Android DeepSeek client built with Kotlin and Jetpack Compose**

It uses the DeepSeek Anthropic-compatible API and provides image/file uploads,
streaming responses, message editing, local conversation persistence, and fullscreen
original-image preview.

[简体中文](README.md) · [English](README_EN.md)

![Kotlin](https://img.shields.io/badge/Kotlin-2.2.20-7F52FF?logo=kotlin&logoColor=white)
![Android](https://img.shields.io/badge/Android-API%2024%2B-3DDC84?logo=android&logoColor=white)
![Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white)
![Room](https://img.shields.io/badge/Database-Room-6DB33F?logo=sqlite&logoColor=white)
![License](https://img.shields.io/badge/License-Apache%202.0-blue.svg)

</div>

> This Kotlin rewrite is in early development. Core chat, attachment selection,
> image preview, and local message storage are available. More settings and production
> hardening are still being improved.
>
> This is an independently developed community project and is not affiliated with
> DeepSeek or DeepSeek's official organization. It is intended for personal learning
> and use. Please comply with the
> [DeepSeek Open Platform Terms of Service](https://cdn.deepseek.com/policies/zh-CN/deepseek-open-platform-terms-of-service.html).

## Overview

DeepSeek REbu is a native Android chat client sample. It addresses the attachment flow
from the original project's Issue #1 by copying selected files into the app-private
directory, so temporary picker Uris do not break later message editing or sending.

## Features

- DeepSeek Anthropic-compatible Messages API
- Files API image and document uploads
- SSE streaming text responses
- Multi-select images with Android Photo Picker
- Camera image import
- Fullscreen original-image preview from messages and the editor
- Attachment removal from the composer
- Long-press a user message to edit it
- Local messages and attachment relations stored with Room
- API Key encrypted with EncryptedSharedPreferences
- Animated `+ / ×` attachment panel

## Tech Stack

| Area | Technology |
| --- | --- |
| Language | Kotlin 2.2.20 |
| UI | Jetpack Compose Material 3 |
| State | ViewModel, StateFlow, Coroutines |
| Database | Room, KSP |
| Networking | OkHttp, SSE |
| Images | Coil 3 |
| File selection | Android Photo Picker, system camera |
| Build | Gradle 8.14.3, Android Gradle Plugin 8.12.3 |

## Getting Started

### Requirements

- Android Studio Ladybug or newer
- JDK 17
- Android SDK 35
- Android 7.0 (API 24) or newer

### Build the APK

```powershell
.\gradlew.bat :app:assembleDebug
```

The output is written to `app/build/outputs/apk/debug/app-debug.apk`.

### Configure an API Key

1. Install and open the app.
2. Tap the top-right button to open API Key settings.
3. Enter and save a DeepSeek API Key.
4. Return to the chat and send text, images, or files.

The API Key is encrypted with AndroidX Security Crypto and is never stored in source
code, resources, or logs.

## Attachment Flow

Each picker Uri is copied immediately to `filesDir/attachments`. Room stores metadata and
message relations, while the binary remains outside SQLite. Before sending, attachments
are uploaded to the DeepSeek Files API and referenced by `file_id` in the message body.
Images and files can be removed before sending, and images open in an original-size
fullscreen preview.

## Code Style

The source follows `CODE_STYLE_GUIDE.md`, including file responsibility headers,
responsibility-based sections, one action per line, intentional whitespace, navigation
comments, and a usual line width below 100 characters.

## Downloads

Stable builds and APK files are available from
[Releases](https://github.com/NostalgiaIm/dsh-rebu-app/releases).

## License

This project is licensed under the [Apache License 2.0](LICENSE).
