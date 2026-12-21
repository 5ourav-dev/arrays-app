# Arrays' Android App

Lightweight native Android WebView wrapper for `https://meter.freshkartbyarrays.store/out-of-office/`.

- **Landscape-only:** `sensorLandscape` (portrait disabled) with immersive fullscreen.
- **Auto-update via GitHub Releases:** checks `https://api.github.com/repos/5ourav-dev/arrays-app/releases/latest` on launch, prompts when a newer tag is available, downloads the attached `.apk`, and launches Android's installer.
- **Custom logo icon:** generated across `mdpi`–`xxxhdpi`.

## Build

```bash
chmod +x build.sh
./build.sh
```

Output: `../Arrays.apk` (signed with `arrays-release.keystore` — kept out of git).

## Publish an Update to GitHub

1. Bump `android:versionCode` and `android:versionName` in `AndroidManifest.xml` (e.g. `4` / `1.0.3`).
2. Run `./build.sh`.
3. Create a GitHub Release tagged `v1.0.3` and attach `Arrays.apk`:

```bash
gh release create v1.0.3 "../Arrays.apk" --title "Arrays' v1.0.3" --notes "What changed..."
```

Installed apps will automatically detect `v1.0.3` on next launch and offer a one-tap update.
