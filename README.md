# Lexi Viewer

An offline Android viewer for Lexicomp offline database files (`*.db`). It replaces the old
LexOffline app, which only shipped 32-bit ARM code and no longer runs on current phones.

- Runs on Android 5.0 and newer, on 32-bit and 64-bit phones (no native code).
- Reads the `.db` files directly from a folder on internal storage. It looks in `/sdcard/lexi`,
  then searches storage for a folder of Lexi databases. Tap the **Folder** row in the library to
  pick a different folder or type its path.
- Library of books, then the A–Z index for each book with a filter box and fast scroll, plus search
  across all books (brand names and other index terms included).
- Pages are built from the HTML stored in the databases, with collapsible sections,
  "jump to section", find in page, text size, favorites and history.
- Lexi-Calc calculators run inside the page using their own scripts.
- Material 3 design with light, dark and pure black (AMOLED) themes. It follows the phone's dark
  mode setting, or choose **Theme** in the library menu: System default, Light, Dark,
  Black (AMOLED), or System with black when dark.
- On Android 12 and newer, turn on **Wallpaper colors** in the library menu to use Material You
  colours from your wallpaper. It works with every theme, including Black.

## Supported files

Books that use the standard Lexi book layout (`document`, `field`, `viewfield`, `indexitem` tables)
open directly, for example `calc.db` and `261_pedip_f.db`. `interact.db` opens as an interaction
checker: add drugs (generic or brand) to see every interaction between them with its risk rating
(A, B, C, D, X), or add one drug to see all of its interactions. Files with a different layout show as
"not supported yet". Long-press one and choose **Create structure report**. This writes a small
text file to Downloads that describes the layout, so support can be added.

## Install

1. Open the **Releases** page of this repository on your phone and download `LexiViewer.apk`
   from **Latest build**.
2. Open it and allow installing from your browser or file manager when asked.
3. Start Lexi Viewer and allow **All files access** so it can read the `.db` files.

Every build is signed with the same key (`app/lexiviewer.keystore`), so a new build installs over
the old one and keeps your favorites and history.

## Build on your PC

### Easiest: Android Studio (Windows, Mac or Linux)

1. Install **Android Studio** from developer.android.com/studio and open it once, so it downloads
   the Android SDK.
2. Get the code. Either install Git and run
   `git clone -b ccr-5e03517a-aafmjh https://github.com/AliHG/Lexi.git`, or on GitHub switch to the
   `ccr-5e03517a-aafmjh` branch and choose **Code → Download ZIP**, then unzip it.
3. In Android Studio choose **File → Open** and select the `Lexi` folder. Wait for "Gradle sync"
   to finish (the first time it downloads a few hundred MB).
4. Choose **Build → Generate App Bundles or APKs → Generate APKs** (in older versions,
   **Build → Build Bundle(s) / APK(s) → Build APK(s)**).
5. Click **locate** in the message that appears. The APK is at
   `app/build/outputs/apk/debug/app-debug.apk`.
6. Copy the APK to your phone and open it to install, or with the phone plugged in (USB debugging
   on), press the green **Run** button.

### Command line

Needs JDK 17 and the Android SDK (`ANDROID_HOME` set, or a `local.properties` file containing
`sdk.dir=C:\\Users\\<you>\\AppData\\Local\\Android\\Sdk`).

```
gradlew.bat assembleRelease      (Windows)
./gradlew assembleRelease        (Mac / Linux)
```

The APK is at `app/build/outputs/apk/release/app-release.apk`. Debug and release builds use the
same signing key, so either one installs over the other.

### GitHub

GitHub Actions also builds the APK on every push (`.github/workflows/build.yml`) and publishes it
under **Releases → Latest build**.

The content of the database files belongs to Wolters Kluwer and its licensors. This viewer is for
personal use with files you are licensed to use.
