# Android TV WebView App - Setup & Build Guide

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
Edit `MainActivity.kt` line 17:
```kotlin
private val webAppUrl = "https://your-app-url.vercel.app"
```
Replace with your deployed NMTV URL.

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
- **Back Button** → Browser back (if history exists)

Your Angular app should handle these keyboard events for channel selection and navigation.

## 📦 Build APK for Distribution

### Debug APK (Testing)
```bash
./gradlew assembleDebug
# Output: app/build/outputs/apk/debug/app-debug.apk
```

### Release APK (Production)
1. Generate a keystore:
```bash
keytool -genkey -v -keystore nmtv-release.keystore -alias nmtv -keyalg RSA -keysize 2048 -validity 10000
```

2. Create `app/keystore.properties`:
```properties
storeFile=../nmtv-release.keystore
storePassword=YOUR_PASSWORD
keyAlias=nmtv
keyPassword=YOUR_PASSWORD
```

3. Add signing config to `app/build.gradle`:
```gradle
android {
    signingConfigs {
        release {
            def props = new Properties()
            file("keystore.properties").withInputStream { props.load(it) }
            storeFile file(props['storeFile'])
            storePassword props['storePassword']
            keyAlias props['keyAlias']
            keyPassword props['keyPassword']
        }
    }
    buildTypes {
        release {
            signingConfig signingConfigs.release
            minifyEnabled false
        }
    }
}
```

4. Build:
```bash
./gradlew assembleRelease
# Output: app/build/outputs/apk/release/app-release.apk
```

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
