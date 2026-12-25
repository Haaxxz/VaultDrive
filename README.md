# VaultDrive

**Your Telegram account, organised like a drive.**

VaultDrive is a native Android and iOS app that turns your own Telegram account into a private file vault. Upload local files, back them up to your private Telegram channel, and browse the files already sitting in your active Telegram chats — every conversation presented as a folder, ready to download, reference, or copy into your vault.

No VaultDrive account. No VaultDrive server. Your files stay in your Telegram account; your credentials stay on your device.

## Why

Telegram already gives you effectively unlimited storage, but finding a file again means scrolling chats. VaultDrive adds the missing layer: folders, categories, search, thumbnails, and a transfer queue — the feel of a local drive app, backed by storage you already have.

## Features

- **Login-gated, no mock data** — sign in with your own Telegram API credentials and phone number; nothing is shown until you are authenticated
- **Telegram chats as folders** — every conversation lists its files with type filters (videos, photos, audio, documents, archives), date grouping, and swipe-to-load pagination
- **Vault** — your organised home: folders, smart collections (Recent, Favourites, Offline, Large Files, Trash), and file-type categories with real counts and sizes
- **Local upload and backup** — pick files from your device and upload them into your vault, with pause/resume transfers
- **Copy, reference, move, download** — server-side copy into your vault without touching local storage, shortcut references to original messages, move for files you own, or a real local download
- **Thumbnails everywhere** — chat avatars, file previews, video badges, and a Home screen with storage overview, category cards, and recent files
- **Icon-first, premium UI** — familiar icons instead of wordy buttons, day/night themes, grid/list toggle, sort and filter controls, stable layouts with no jump while thumbnails load

## Platforms

| Platform | Stack | Telegram |
|---|---|---|
| Android | Kotlin + Jetpack Compose | TDLib |
| iOS | Swift + SwiftUI | TDLibKit |

Shared design tokens and index schema keep both apps feeling like one product, translated natively per platform rather than cloned.

## Privacy and security

- API ID/hash are entered by you and stored only on device (Android Keystore / iOS Keychain); they are never committed to this repo or sent anywhere except Telegram
- Phone number, verification code, and 2FA password are never persisted by the app
- Session data lives in the app-private TDLib database on your device
- There is no backend to breach: VaultDrive talks directly to Telegram over MTProto

## Status

Actively developed. Android and iOS both build in CI on every push, with downloadable artifacts (debug APK / unsigned IPA). TDLib authentication, live chat listing, chat file browsing with pagination, upload/download, thumbnails, and the Home redesign are in. Next: gallery and viewer, copy/reference/move actions, transfer queue polish, and iOS parity.

## Building

- **Android:** open `android/` in Android Studio, or let the GitHub Actions workflow build the debug APK artifact
- **iOS:** generate the project from `ios/project.yml` (XcodeGen), then build in Xcode, or use the CI unsigned IPA artifact

You will need your own Telegram API ID and hash from [my.telegram.org](https://my.telegram.org) to sign in.

## Design

The product and UI standard lives in [DESIGN.md](DESIGN.md): icon language, spacing and type scale, day/night colour, motion, categorisation, and the anti-basic audit every screen has to pass.
