# Android TV WebView App - Setup & Build Guide

## Side-by-side TV recovery build

Build from this repository using JDK 17 and the Android 34 SDK.

```sh
./gradlew :app:assembleTvTest :app:testTvTestUnitTest
```

The output is `app/build/outputs/apk/tvTest/app-tvTest.apk`.
Use the same debug signing key for future updates to this test installation.

**NMTV Test** uses package `com.nmtv.musicchannel.tvtest` and a separate data directory.
Starting with 1.2.1 both test and release load `https://nmtv.vercel.app/` directly.
The APK contains no website assets. The hosted site controls service worker registration
and frontend updates. The version on the Power screen identifies the website build.

To verify recovery, background the app while it starts, return after more than 30 minutes, and check for Power.
At 5–30 minutes the app checks the rendered screen and requests a playback check. Shorter pauses keep the session.
Use `adb logcat -s NMTV` to see resume decisions, startup timeouts and retries.

### Android TV performance checks

In **NMTV Test** hold Back for two seconds to display a 12-second diagnostic snapshot.
Press Back once to dismiss it. The release build keeps its usual Back behavior.
Page to UI measures foreground time from WebView creation until the rendered UI is detected.
It excludes process startup and doesn't wait for backend or video readiness.
Java heap covers only the app's managed heap. It excludes renderer and GPU memory.

On TV, a fully stopped activity waits 15 seconds before pausing WebView timers.
Party and remote routes, incomplete loads and brief interruptions are exempt.
Android 8+ can reclaim the hidden renderer under memory pressure. Returning restores
timers and renderer priority or loads a fresh page if Android reclaimed it.

## 📱 What You Got

A native Android TV app that loads your NMTV webapp in a fullscreen WebView with:
- ✅ D-pad navigation (maps to arrow keys + Enter)
- ✅ Fullscreen immersive mode
- ✅ TV-optimized manifest
- ✅ Landscape orientation locked
- ✅ Video playback enabled

## 🛠️ Setup Instructions

### 1. Install Android Studio
Download from: https://developer.android.com/studio

### 2. Update Your Web App URL
The production and TV test builds use the same URL in `MainActivity.kt`.
```kotlin
private val webAppUrl = "https://nmtv.vercel.app/"
```


### 3. Add App Icons
You need two icons in `app/src/main/res/drawable/`:
- **app_icon.png** - 512x512px (launcher icon)
- **app_banner.png** - 320x180px (TV home screen banner)

Use your existing icons from `frontend/public/icons/icon-512x512.png` or create TV-specific ones.

### 4. Open Project in Android Studio
```bash
cd android-tv
# Then: File > Open > Select the android-tv folder
```

## 🏗️ Build & Test

### Option A: Using Android TV Emulator
1. In Android Studio: **Tools > Device Manager**
2. Click **Create Device**
3. Select **TV > Android TV (1080p)**
4. Download a system image (API 30+)
5. Click the play button to run

### Option B: Physical Android TV Device
1. Enable Developer Options on your TV:
   - Go to Settings > About
   - Click "Build" 7 times
2. Enable USB Debugging in Developer Options
3. Connect via USB or WiFi:
   ```bash
   # For WiFi debugging
   adb connect YOUR_TV_IP:5555
   ```
4. Run from Android Studio

### 🎮 D-Pad Controls

The TV remote is mapped to your webapp:
- **D-Pad Up/Down/Left/Right** → Arrow Keys
- **Center/OK Button** → Enter Key
- **Back Button** → Escape to close the current dialog or exit

Your Angular app should handle these keyboard events for channel selection and navigation.

## 📦 Build APK for Distribution

### Debug APK (Testing)
```bash
./gradlew assembleDebug
# Output: app/build/outputs/apk/debug/app-debug.apk
```

### Signed release APK for direct downloads

Use JDK 17 and Android SDK Platform 34 with Build Tools 35.0.0.
Set `JAVA_HOME` and `ANDROID_HOME` for the installed tools. Run the following from the repository root.

```sh
./build-release.sh
apk=app/build/outputs/apk/release/app-release.apk
"$ANDROID_HOME/build-tools/35.0.0/apksigner" verify --verbose --print-certs "$apk"
"$ANDROID_HOME/build-tools/35.0.0/zipalign" -c -P 16 4 "$apk"
shasum -a 256 "$apk"
```

- The public package is `com.nmtv.musicchannel`. Increase `versionCode` for every new public build.
- The release keystore is `~/.android/nmtv/nmtv-release.p12` (PKCS12, alias `nmtv`). On macOS the script requests the password from the Keychain item `NMTV Android Release`, account `nmtv`.
- On another machine, restore the **same** encrypted keystore and its password. Use `NMTV_RELEASE_STORE_FILE` for a custom path. A secret manager can supply `NMTV_RELEASE_STORE_PASSWORD` to the script. Never commit credentials or publish the keystore.
- Keep an encrypted backup on a separate device and store the password separately. A new key with the same name cannot sign updates for existing installations.
- Gradle checks the certificate before building. The expected SHA-256 certificate fingerprint is `0364accd2e0d1d31bcf48895e309b4bc4b80ad98d3519f0118f185fab755e58c`. The APK file digest changes with every build.
- Only distribute the verified release APK and its file checksum. Keep the test build on its separate package and debug key.

**Migration from the original 1.0 download**  Android will reject an in-place update because 1.0 used a different signing key. Before uninstalling 1.0, record local settings and custom playlists. Uninstallation removes local data. Install 1.2.1 once and use the permanent signing key for later updates. NMTV Test may remain installed alongside the release.

## 📤 Install APK on TV

### Via ADB
```bash
adb install app/build/outputs/apk/release/app-release.apk
```

### Via USB Drive
1. Copy APK to USB drive
2. Plug into TV
3. Use file manager to install

### Via Google Play Store
For public distribution, you'll need to:
1. Create a Google Play Developer account ($25 one-time fee)
2. Create app listing with screenshots
3. Upload signed APK/AAB
4. Submit for review

## 🐛 Troubleshooting

### Video not playing?
Check your webapp's YouTube iframe settings allow embedding.

### D-pad not working?
Make sure your Angular app has keyboard event listeners set up.

### App not showing in TV launcher?
Verify `android.software.leanback` is in AndroidManifest.xml.

### SSL/HTTPS errors?
If testing with local dev server, add `android:usesCleartextTraffic="true"` to manifest (already included).

## 🔄 Development Workflow

1. Make changes to your web app
2. Deploy to Vercel/hosting
3. Android TV app automatically loads latest version
4. No need to rebuild APK unless you change native code

## 📝 Next Steps

1. Update the webapp URL in MainActivity.kt
2. Add your app icons
3. Test on emulator
4. Build release APK
5. Install on physical TV device
6. Submit to Play Store (optional)

Your Android TV app is ready to go! 🎉
