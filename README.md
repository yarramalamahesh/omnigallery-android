# OmniGallery

A native Kotlin Android gallery app — fast, private and fully offline.
No account, no cloud, no ads, and **no internet permission**.

Built with Jetpack Compose + Material 3, MediaStore, Coil, Media3
(ExoPlayer + Transformer), Room and ML Kit on-device AI.

## Features (v1)

- **Timeline** — photos and videos grouped by day, pinch to change grid
  columns, video duration and GIF badges, partial photo access supported
  (Android 14+ selected photos).
- **Albums** — device folders plus smart albums: Favourites, Videos,
  Screenshots, Downloads, People (faces detected), Documents (text found),
  GIFs.
- **Viewer** — full-screen pager, pinch zoom, double-tap zoom, video
  playback with controls, share, favourite, delete via the system trash
  flow, details sheet with EXIF (camera, aperture, ISO, location when
  present), set as wallpaper.
- **AI tag search (on device)** — background indexing with ML Kit image
  labels, face detection and OCR text recognition, stored in Room.
  Search by tag, text inside photos, album, date or type
  (e.g. `beach`, `receipt`, `video`, `people`, `screenshot`).
  Manual tags per photo, popular-tag chips, indexing progress,
  pause/re-index controls. Indexing is incremental and runs through
  WorkManager.
- **Cleanup** — duplicates (same size and dimensions), large files,
  possibly blurry photos (Laplacian variance), screenshots.
  Review and select manually; nothing is auto-deleted.
- **Photo editor** — brightness/contrast/saturation/warmth, filter
  presets, crop aspect presets (1:1, 4:5, 9:16, 16:9), rotate, flip,
  draw markup. Always saves as a copy; the original is untouched.
- **Video editor** — trim with a range slider, mute audio, preview speed,
  export a trimmed copy to `Movies/OmniGallery` via Media3 Transformer.
- **Privacy** — lock individual photos behind a PIN (hidden from timeline,
  albums and search), optional app lock, dark/light themes.

## Offline and AI honesty notes

- The app declares **no `INTERNET` permission** and uploads nothing.
- ML Kit models are provided by Google Play services. On first use,
  Play services may download the label/face/OCR models once; after that,
  indexing works fully offline. On devices without Play services, AI
  indexing simply produces no labels and the rest of the app still works.
- Generative AI editing (object erase, reimagine, prompt edits) is
  deliberately **not** in v1: it needs cloud APIs that cost money per use
  and would break the offline promise. It is a possible opt-in v2.

## Permissions

- `READ_MEDIA_IMAGES` / `READ_MEDIA_VIDEO` (Android 13+),
  `READ_MEDIA_VISUAL_USER_SELECTED` (Android 14+ partial access),
  `READ_EXTERNAL_STORAGE` (Android 12 and below) — to show your media.
- `SET_WALLPAPER` — only for the "Set as wallpaper" action.

## Build

Requirements: JDK 17, Android SDK 35.

```sh
./gradlew assembleDebug        # debug APK
./gradlew assembleRelease      # release APK (debug-signed for now)
```

APKs land in `app/build/outputs/apk/`. The release build is currently
debug-signed for personal installs; add a real keystore before Play Store
distribution.

### GitHub Actions

`.github/workflows/android-apk.yml` builds on every push to `main` and
uploads an `omnigallery-apk` artifact. Run it manually with a release tag
(e.g. `v1.0.0`) to also publish a GitHub Release with
`OmniGallery-v1.0.0.apk` attached.

## Known limits (v1)

- Face grouping is "people present", not named person clusters yet.
- Video editor exports trim + mute; speed is preview-only, and there are
  no transitions/text/music tracks yet.
- Photo editor crop is centre-crop to an aspect ratio, not free-form.
- Locked items are hidden in-app, not encrypted on disk.
- No cloud backup or shared albums (by design for the offline v1).

## Roadmap

- v1.5: named people clusters, map view, memories, highlight reels,
  Telugu + English auto-captions in the video editor.
- v2.0: optional opt-in cloud generative edits (credit-based),
  encrypted backup.
