# Fresh Linux Setup

This guide describes how to build and run MJ PDF from a fresh Linux install.

## 1. Set Up the Environment

Pick one.

**In a box.** Needs only [distrobox](https://distrobox.it/). The box brings Java, the Android SDK and NDK, and Just.

```bash
distrobox assemble create --file distrobox.ini
distrobox enter mj-pdf
```

**On your own machine.** Install Java 17 or newer, Python, CMake, Git, and basic build tools.

Arch Linux:

```bash
sudo pacman -S jdk17-openjdk python python-requests git base-devel cmake
```

Debian/Ubuntu:

```bash
sudo apt install openjdk-17-jdk python3 python3-requests git build-essential cmake
```

Then install Android Studio, add `Android SDK Command-line Tools` in its SDK Manager, and point to the SDK:

```bash
export ANDROID_HOME=$HOME/Android/Sdk
```

## 2. Run the Setup Script

```bash
./first_time_setup.sh
```

It installs Just and the pinned SDK parts if they are missing, then builds the native libraries and the test PDFs. The first native build fetches PDFium and can take a while. It is safe to run again.

## 3. Build

```bash
just build-debug
```

The APK will be generated at:

```text
app/build/outputs/apk/debug/app-debug.apk
```

At this point Android Studio should also be able to run the app with no issues.

## 4. Recipes

Run `just` to list them.

| Recipe | Use |
| --- | --- |
| `just setup` | Check the tools, build what is missing |
| `just build-native [abi]` | Build PDFium and the native libraries |
| `just build-jni` | Rebuild only the JNI bridge |
| `just preview-native-build` | Show what a native build would do |
| `just build-debug` | Build the debug APK |
| `just build-release` | Build the unsigned release APKs and the native debug symbols zip |
| `just sign-release <keystore>` | Sign the release APKs and copy the native debug symbols zip into `signed/` |
| `just release-guard` | Check that no test hook is left in the release APK |
| `just unit-tests [module] [filter]` | Run the JVM unit tests |
| `just check` | Run every test that needs no emulator |
| `just generate-test-pdfs` | Generate the test PDFs |
| `just e2e-test <serial> <class>` | Run one end to end test class on one emulator |
| `just e2e-restart-scenario <serial> <id>` | Run one scenario that restarts the app |
| `just e2e-full [serial ...]` | Run the whole end to end suite |

## 5. Notes

- The test PDFs for the end to end tests need extra fonts and libraries. The box has them. Elsewhere, `python3 tools/check-environment.py --require-test-pdf-tools` lists what is missing.
- A release needs the native libraries for all four architectures. A debug build needs only one.
- Upload `signed/mj-pdf-native-debug-symbols.zip` to Play Console with each release.
- The native build uses NDK `28.2.13676358` from the SDK. Set `ANDROID_NDK` to use another one.
- PDFium is built from the pinned revision with the local patches. See the [patchset maintenance guide](build_dependencies/patches/pdfium/README.md).
- `--pdfium prebuilt` downloads an **unpatched** comparison build without the local Arabic fixes. It is not a fallback when patch application fails.
- Do not combine `--native-only` with `--fresh`, which removes the libraries JNI needs.
- The crash-reporting values (`AI`, `AK`, `AU`) are committed in `gradle.properties`. To use a different backend, override them in `~/.gradle/gradle.properties` or pass `-PAI=... -PAK=... -PAU=...`.

## 6. Without Just

```bash
python3 build_dependencies.py
./gradlew :app:assembleDebug
./gradlew :app:assembleRelease
apksigner sign --ks your-keystore.jks --out mj-pdf.apk app-arm64-v8a-release-unsigned.apk
```

Gradle reads the SDK path from `local.properties` in the project root:

```properties
sdk.dir=/home/user/Android/Sdk
```
