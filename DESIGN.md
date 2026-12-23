# Telegram Drive app design standard

## Non negotiable quality bar
Native feeling first. SwiftUI on iOS and Jetpack Compose on Android, shared product logic and index format. No webview shell, no generic Material clone on iOS, no stock template look.

## Visual system
- Typography: SF Pro on iOS, Roboto Flex or system on Android. Large title 32 semibold, section 17 semibold, file name 15 medium, metadata 12 regular. Dynamic Type supported.
- Spacing: 4 point grid. Screen padding 20, card padding 16, row height 64 to 72, grid gap 12, section gap 24.
- Icons: 22 point optical size inside 40 point tinted rounded square for files, 24 point tab icons, 44 point minimum touch target. Never oversized cartoon icons, never tiny dense glyphs.
- Radius: 18 cards, 14 file tiles, 12 chips, continuous corners on iOS.
- Colour day: warm off white background, ink navy text, Telegram blue to violet accent, emerald success, amber warning, coral destructive. File type tints are soft, not rainbow noise.
- Colour night: near black blue background, lifted graphite cards, same accent with higher luminance, hairline borders instead of heavy shadows.
- Depth: one soft shadow layer in day, border plus inner highlight in night. Glass only for tab bar, search and floating actions.

## Motion and steadiness
- 120 Hz scrolling, stable cell heights, skeleton placeholders with exact final geometry, no layout jump when thumbnails load.
- Navigation push 280 ms spring, sheet detents, matched thumbnail to preview, haptics on selection, upload completion and destructive confirm.
- Pull to refresh, swipe actions, long press context menu, drag selection, pinch grid density.
- Progress is determinate with speed and ETA. Background transfers continue with notifications and Live Activity on iOS where allowed.

## Screens
Home with storage hero, recent, pinned, backup status. Files with folders and smart collections. Gallery timeline. Transfers queue. Search with filters and recent. Preview for video, audio, image, PDF, text, ZIP. Settings with account, encryption, backup, cache, appearance.

## Anti basic audit
Reject if any screen has default blue buttons everywhere, equal weight text, cramped rows, giant icons, flat white cards on flat white, inconsistent radius, placeholder empty states, spinner instead of skeleton, toast spam, modal for simple actions, or settings list copied from a tutorial.
Check empty, loading, error, offline, large text, small phone, tablet, RTL, VoiceOver, reduced motion, dark mode, and 10,000 file scrolling before calling a screen done.

## Product architecture
Private Telegram channel or Saved Messages as vault. Encrypted manifest/index for folders, names, versions, trash, hashes and chunk map. TDLib for MTProto. Local SQLite index for instant search. Optional E2E encryption before upload. Share links only through explicit relay, never by exposing session.

## Icon language
Use familiar icons instead of words for appearance, search, upload, download, pause, resume, share, favourite, offline, trash, sort, grid/list and settings. Words remain for file names, categories and destructive confirmations. Every icon button has accessibility label and 44 point target.

## Transfers and speed
Pause and resume are first class for every upload and download. Queue state, byte offset and chunk bitmap persist across app kill, reboot and network change.
Maximum speed comes from TDLib parallel part transfer, adaptive concurrency, large parts where Telegram allows, nearest data centre routing, resumable offsets, dedupe by hash, thumbnail prefetch, range streaming, and avoiding re-download of existing bytes. Concurrency adapts to network, thermals, battery and Telegram flood limits. No fake speed booster claims.
Show real speed, ETA, parts complete, network type and pause reason. Background mode uses foreground service on Android and background URL/session tasks plus Live Activity on iOS within Apple limits.

## Categorisation
Five tabs only: Home, Files, Gallery, Transfers, Settings.
Smart collections: Recent, Favourites, Offline, Shared, Large Files, Trash.
File types: Videos, Photos, Audio, Documents, Archives, Apps.
User folders and tags sit above smart collections. Optional auto collections for Camera, Screenshots, Downloads and Collab work. Nothing else in primary navigation.

## Local drive feel
SQLite index, instant search, cached thumbnails, optimistic rename/move/delete, offline action queue, predictive prefetch of likely previews, Files app and Storage Access Framework integration, share sheet in and out. Network work happens behind a stable local-feeling interface.

## Telegram source layer
Files tab has two segments: Vault and Telegram. Vault is our folder structure. Telegram shows every conversation as a folder: Saved Messages, private chats, groups and channels, with avatar, type icon, file count, total size, last activity, pinned and archived state.
Inside a conversation folder, show all visible files from that chat with filters for All, Videos, Photos, Audio, Documents, Archives and Links, grouped by date, with search inside chat, grid/list toggle, multi select, preview, download, share and move to vault.
Index lazily with TDLib message search filters and pagination. Cache counts, thumbnails and metadata in SQLite. New messages update the folder quietly with a badge, never with layout jumps.
Move semantics are explicit: Copy to Vault forwards server side into the private vault channel when possible, so no phone download or re-upload is needed. Reference Only keeps a pointer to the original message and risks loss if the source deletes it. Move and Delete Original only appears when the user owns the message or has admin delete rights. Every vault copy keeps provenance: source chat, message date, sender and original filename.
Badges show In Vault, Downloaded, Offline, Encrypted, Large, and Missing Source. Bulk actions show total size before starting and enter the same pause/resume transfer queue.

## Source action names
Copy to Vault means server side copy into the vault channel, like downloading to our storage without touching local phone storage. If a chat blocks forwarding, fallback is queued download then upload, clearly labelled.
Reference means shortcut to the original Telegram message. It appears in Vault folders and search, but storage stays in the source chat.
Move means copy to Vault then delete original, shown only for owned messages or chats where the user has delete rights.
Icons: copy to vault is vault icon, reference is link icon, move is arrow into folder icon, download is down arrow.

## Protected or expiring source files
Forward disabled files cannot be server side copied. A client or relay must fetch the bytes and upload them to Vault. Phone local storage can be avoided by streaming through shxx or a trusted relay with temporary staging, then deleting staging after verified upload.
Persistence requires the vault copy to finish before source deletion or expiry. Reference shortcuts do not persist. Self destructing secret media is treated separately and not promised as copyable.

## Local upload and backup (added 23 Dec 2026)

- Upload local files from the phone into VaultDrive folders, like Orbit: file picker, share sheet in, drag/drop where supported, multi-select, folder upload.
- Local-first option: files can live in a local vault on device, then back up to the private Telegram vault channel when the user chooses (manual or scheduled, Wi-Fi only option).
- Optional client-side encryption before upload (XChaCha20-Poly1305 class), recovery phrase/key held by user; encrypted files show a lock badge and preview only after local decrypt.
- Same transfer queue: pause/resume, parallel parts, speed/ETA, dedupe by hash, resumable across app kill.
- Uploaded files appear in Vault folders alongside copied/referenced Telegram files, with provenance badge: Uploaded / Local only / Backed up / Encrypted.
