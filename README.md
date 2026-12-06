# Statement Copier

Personal Android app: floats a **Copy** button over a target app (default `com.bca.mybca.omni.android`)
and copies the on-screen statement text to the clipboard, ready to paste in a browser.

- **Tap the button** → copies what is visible right now.
- **Long-press the button** → the app scrolls the statement itself, collects every page, and copies it all.

No network permission. Nothing is stored or sent anywhere; the clipboard is the only exit.

## Build

Needs JDK 17 and the Android SDK (`platforms;android-35`, `build-tools;35.0.0`, `platform-tools`).
This machine already has them at:

- `JAVA_HOME=D:\Users\handyy\AppData\Local\AndroidDev\jdk17`
- `ANDROID_HOME=D:\Users\handyy\AppData\Local\Android\Sdk` (also in `local.properties`)

```powershell
$env:JAVA_HOME="D:\Users\handyy\AppData\Local\AndroidDev\jdk17"
.\gradlew.bat assembleDebug
# output: app\build\outputs\apk\debug\app-debug.apk
```

Tests: `.\gradlew.bat testDebugUnitTest`

## Install

```powershell
$adb = "D:\Users\handyy\AppData\Local\Android\Sdk\platform-tools\adb.exe"
& $adb install -r app\build\outputs\apk\debug\app-debug.apk
```

Or copy `app-debug.apk` to the phone and open it (allow "install unknown apps" for the file manager).

## Enable (first run)

1. Open **Statement Copier**.
2. Press **1. Enable accessibility service** → find **Statement Copier** in the list → turn on.
   - If the toggle is greyed out (Android 13+ sideload): **App info → ⋮ → Allow restricted settings**, then retry.
3. Target app is prefilled with `com.bca.mybca.omni.android`. Press **2. Save target app** to change it.
4. Open the bank app and log in. The Copy button appears once the target app is in front.

## Use

Open the statement, then:

- tap **Copy** → paste in the browser;
- long-press **Copy** → it reads "Reading… p1, p2, …" while scrolling, then copies the whole statement.

Copy does **not** delete the app's own text, so nothing in the bank app changes.

## Known limits

- Only text the app exposes to accessibility services can be copied. A screen drawn as a single
  canvas (no text nodes) or one that hides sensitive views yields nothing — the button then copies
  nothing rather than garbage.
- Rows scrolled off-screen are not in the tree; that is why the button scrolls for you.
- Freely wrapped text arrives as whatever the app exposes, so a cell may be truncated or split.
- Some banking apps refuse accessibility services outright. If myBCA does, this approach is a dead
  end and the honest fallback is a text export from the bank itself.
