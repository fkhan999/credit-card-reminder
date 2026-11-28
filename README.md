# CC Reminder — Android App

A native Android application built with **Kotlin**, **Jetpack Compose**, and **Material 3** for managing credit card bills, cards, billers, payment history, analytics, and `ntfy` push notifications using [openapi.json](openapi.json).

## Features & API Coverage

| Module | Endpoints Integrated |
| --- | --- |
| **Authentication** | `POST /login`, `GET /logout`, `GET /login/google` (SSO), `GET /secure` |
| **Bills, Archive & Analytics** | `GET /payments`, `POST /payments`, `PUT /payments/{payment_id}`, `DELETE /payments/{payment_id}`, `POST /payments/{payment_id}/fetch-bill`, `POST /payments/sync-all`, `GET /payments/last-sync-time`, `GET /payments/old` (paginated & filtered), `GET /payments/analytics` |
| **Credit Cards, Billers & Alerts** | `GET /cards`, `POST /cards/add/`, `DELETE /cards/{card_id}`, `GET /cards/billers`, `POST /cards/billers`, `DELETE /cards/billers/{biller_id}`, `GET/POST /cards/ntfy-topic`, `POST /cards/ntfy-generate`, `POST /cards/ntfy-test` |

## Architecture

- `app/src/main/java/com/ccreminder/app/data/model/ApiModels.kt` — Request/error data classes matching `components.schemas` in `openapi.json`, plus defensive JSON helpers for untyped `200 {}` responses.
- `app/src/main/java/com/ccreminder/app/data/remote/` — `CcReminderApi` (Retrofit), `ApiClient` (centralized error/auth handling & dynamic base URL), and `PersistentCookieJar` (session cookie persistence).
- `app/src/main/java/com/ccreminder/app/ui/` — Modular Jetpack Compose screens (`auth`, `payments`, `cards`, `settings`, `components`, `theme`).

## Building with GitHub Actions (GitHub Runtime)

The workflow [`.github/workflows/android.yml`](.github/workflows/android.yml) runs automatically on:
- `push` / `pull_request` to `main` or `master`
- `release` (`published`) — builds both `app-debug.apk` and `app-release-unsigned.apk` and attaches them to the GitHub Release
- `workflow_dispatch` — manual trigger from the **Actions** tab

### Steps to get your APK on GitHub:
1. Push this repository to GitHub.
2. Open the **Actions** tab (or publish a **Release** to attach APKs directly to the release).
3. Download `cc-reminder-debug-apk` from the workflow artifacts or release assets.

## Local Configuration

- Default backend URL is `http://10.0.2.2:8000` (Android Emulator localhost) configured in `app/build.gradle.kts` (`BuildConfig.DEFAULT_BASE_URL`).
- You can change the backend server URL at runtime from the **Login** screen (`Server URL`) or the **Settings** tab.
