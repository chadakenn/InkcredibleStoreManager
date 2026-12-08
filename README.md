# Inkcredible Store Manager

Private native Android app for managing the existing Inkcredible store. Kotlin, Jetpack Compose, Android 8+, SDK 35. No separate database. Built for Kellie. 👑

## Version 0.4.0
- Existing store account login and optional fingerprint unlock of the 12-hour server session.
- Live catalog, search, categories, inventory, add/edit/duplicate/delete with confirmation, original photo uploads (supported files up to 8 MiB; larger photos can be prepared separately).
- Order management, status, tracking, notes and revenue overview.
- Announcement and complete-bundle specials editor.
- Optional Gemini listing drafts from a reduced image copy, with explicit approval and preview. No automatic prices, inventory changes or publishing; free-tier inputs may be used by Google to improve products.
- Optional Firebase paid-order alerts with no customer details in notifications.
- Private APK updates with package, version, SHA-256 and signing-certificate checks. Android requires installation approval.

## Build and release
Run with JDK 17, Gradle 8.9 and Android SDK 35: `gradle :app:assembleDebug :app:lintDebug`. GitHub Actions builds debug APKs. Debug signatures may differ between runners. Do not distribute them as the permanent release.

See [Signing](docs/SIGNING.md), [Notifications](docs/NOTIFICATIONS.md) and [Updates](docs/UPDATES.md). The combined backend staging release is tracked in the private website repository, PR #13. AI, notifications and update distribution require server configuration. The app uses the existing HTTPS origin and bearer-authenticated API; no server keys are bundled.

## Verification status
Earlier development builds were installed and live catalog/order reads were confirmed. v0.4.0 compile/lint and combined backend automated HTTP tests passed before the final polish changes. Real-device testing of the new features, signing configuration, isolated Stripe test-mode checkout and production data backup verification remain required. Do not assume that passing CI means a production deployment occurred.

## Privacy and operations
The app connects to the real store. Confirmed save operations affect real catalog/orders/settings once the matching backend is deployed. Do not use live customer records as test fixtures. Do not log passwords or tokens. Keep the release keystore backed up offline and server credentials out of GitHub source. Free-tier Gemini is opt-in; use only nonconfidential product photographs. Store updates are authenticated, not a public download. Inkcredible Graphics branding is separate.
