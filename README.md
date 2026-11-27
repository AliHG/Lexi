# Lexi Viewer

An offline Android viewer for Lexicomp offline database files (`*.db`). It replaces the old
LexOffline app, which only shipped 32-bit ARM code and no longer runs on current phones.

- Runs on Android 5.0 and newer, on 32-bit and 64-bit phones (no native code).
- Reads the `.db` files directly from a folder on internal storage. It looks in `/sdcard/lexi`,
  then searches storage for a folder of Lexi databases. You can also pick the folder from the menu.
- Library of books, then the A–Z index for each book with a filter box and fast scroll, plus search
  across all books (brand names and other index terms included).
- Pages are built from the HTML stored in the databases, with collapsible sections,
  "jump to section", find in page, text size, favorites and history.
- Lexi-Calc calculators run inside the page using their own scripts.

## Supported files

Books that use the standard Lexi book layout (`document`, `field`, `viewfield`, `indexitem` tables)
open directly, for example `calc.db` and `261_pedip_f.db`. Files with a different layout show as
"not supported yet". Long-press one and choose **Create structure report**. This writes a small
text file to Downloads that describes the layout, so support can be added.

## Install

1. Open the **Releases** page of this repository on your phone and download `LexiViewer.apk`
   from **Latest build**.
2. Open it and allow installing from your browser or file manager when asked.
3. Start Lexi Viewer and allow **All files access** so it can read the `.db` files.

Every build is signed with the same key (`app/lexiviewer.keystore`), so a new build installs over
the old one and keeps your favorites and history.

## Build

GitHub Actions builds the APK on every push (`.github/workflows/build.yml`). To build locally you
need JDK 17 and the Android SDK:

```
./gradlew assembleRelease
```

The content of the database files belongs to Wolters Kluwer and its licensors. This viewer is for
personal use with files you are licensed to use.
