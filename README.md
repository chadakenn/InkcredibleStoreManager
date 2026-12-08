# Inkcredible Store Manager — Android

Initial native Android development source, version 0.1.0-dev. Kotlin, Jetpack Compose, Material 3. Android 8+; SDK 35; no iOS or separate store database.

## Current functionality in source
- Existing store-account login (HTTPS bearer token held in memory only; sign in again after process restart).
- Read live catalog including hidden products, search by name/category.
- Add a product with original camera or gallery photo (JPEG, PNG, GIF, WebP; max 8 MiB), name, description, category, price and optional stock. Confirmation required before upload/create. Existing products can also be edited, hidden, featured or marked sold out by setting stock to zero.
- Read live orders and item summaries. No order mutation in this initial build.
- Read/edit existing announcement banner, with confirmation.

## Build and testing
Open this directory in Android Studio with JDK 17, Gradle 8.9 and Android SDK 35 installed. Run `gradle :app:assembleDebug :app:lintDebug`. A GitHub Actions workflow is included to run this command and upload the debug APK. This source has **not yet been compiled, linted or run on a device**. Do not distribute it as production-ready. No Gradle wrapper binary is included; the CI workflow installs Gradle explicitly. Build with a stable private release signing key after testing.

## Existing backend contract
Source reviewed in `chadakenn/inkcredible-pens`: `src/lib/adminAuth.ts`, `src/lib/catalogApi.ts`, `src/lib/ordersApi.ts`, `server/catalog.mjs`, `server/store-settings.mjs`, `server/uploads.mjs`, `deploy/Caddyfile`.
- Fixed origin: `https://inkcredible.kennedyshome.com` (from deployment config; live reachability not verified).
- Login: POST `/api/admin/login` with username and password; returns token and user.
- Catalog: GET `/api/catalog?includeHidden=1`; POST `/api/catalog/products`; PATCH `/api/catalog/products/:id`.
- Product image: POST `/api/uploads/products`, multipart field `file`, returns `url`.
- Orders: GET `/api/orders`.
- Announcement: GET `/api/store-settings`; PATCH `/api/admin/store-settings`.

The existing backend's create handler does not persist hidden/featured flags, so they are offered only during editing. Product photo is uploaded unchanged; the original is not deleted or overwritten. No credentials are bundled; no logging of passwords, bearer tokens, or customer data. No writes have been made to the website during development. An uploaded photo can be left unreferenced if saving fails; the existing server retention mechanism handles abandoned photos. Do not automatically retry product creation after ambiguous failures; refresh the catalog first to check if a listing was already created.

## Release gates / remaining work
1. Run CI and fix any build errors. Test against a staging clone with synthetic products/orders, not live customers. Confirm login, photo upload, create/edit, inventory, session expiry, network errors and camera lifecycle.
2. Implement encrypted Android Keystore credential/session storage with biometric unlock, lifecycle handling, token revocation if supported, safe logout and screenshots/privacy settings. Review API security. Current session is intentionally memory-only.
3. Add AI listing suggestions via an authenticated server endpoint, preserving original photos. No client API key; no invented descriptions or prices; manager approves suggested details. Add automatic resize for oversized photos without editing their visual content, sticker tags and options.
4. Add order actions, tracking, notifications and dashboard reports using verified server semantics. Keep orders/customer data private. No notification or reporting feature is implemented in this source.
5. Integrate actual server-side bundle discounts when the website sale update is ready: exact quantity threshold, repeated complete bundles, normal price on leftovers, category eligibility, no invalid stacking, cart and Stripe totals agree. Do not create a UI that pretends a discount exists before the server implements it.
6. Sign a private release APK; implement authenticated update delivery and version/signature checks. Android installation approval is required when sideloading; no unsigned silent updater.

## Safety
This app is aimed at the real store, so confirmed save operations are intended to publish changes to the real store. Test with staging first. No demo data, no production mutations during source generation, and no migration of the existing website.

## 0.2 development update
Version 0.1 compiled and user reported successful login and reading live store data. Version 0.2 adds bottom navigation, category filters, duplicate/delete with confirmation, voice dictation and simple text fill (not AI), large photo preparation on Android 9+, a provisional launcher icon, paid-order reports, and order status/tracking/notes editing. No live store mutations performed in development. Bundle discount controls remain unavailable until server support is verified. Biometric session storage, real AI, background notifications, stable signing and update delivery remain release gates. The debug build signing key is not stable between CI runners; installing over a previous debug build may fail. Test before distributing.

## Official branding
The original owner-provided Inkcredible cat and script wordmark is bundled locally as a transparent PNG. It appears on the login screen and authenticated header. The launcher uses the same logo on a black adaptive icon with safe padding. Inkcredible Graphics is a separate brand and is not used in this app.

## 0.3 development update
Compact dashboard, standard Material navigation icons, Settings, opt-in strong biometric encrypted session unlock. The password is never stored; only the existing server's expiring bearer token is stored under an Android Keystore key that requires biometric authentication on each decrypt. Sign out clears the stored key and token; the server validates the session on unlock. Session unlock is not a permanent login and does not renew the existing 12-hour server expiry. Device testing remains required. No backend changes.

### AI listing draft integration
The product editor supports an explicitly approved photo analysis request and a separate preview before applying suggested text. Requires the website listing-draft endpoint and server-side OpenAI key/model configuration. No API key is embedded in Android; no automatic publication, pricing, inventory, or artwork alteration. The analysis image is a reduced JPEG copy, which can lose orientation metadata; original upload remains separate.
