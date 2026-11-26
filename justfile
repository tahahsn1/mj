set shell := ["bash", "-euo", "pipefail", "-c"]

root := justfile_directory()
just := quote(just_executable()) + " --justfile " + quote(justfile())
gradlew := quote(root / "gradlew") + " -p " + quote(root)

# Any time: prints this list, the same as running just with no recipe.
default:
    @{{ just }} --list --unsorted

# ------------------------------------------------------------------- setup --

# Once after cloning: checks the build tools, then makes any missing test PDFs and native libraries.
setup:
    @python3 {{ quote(root / "tools/check-environment.py") }}
    @{{ just }} _require-native >/dev/null 2>&1 || {{ just }} build-native
    @[ -f {{ quote(root / "testing/fixtures/out/MANIFEST.json") }} ] || { python3 {{ quote(root / "tools/check-environment.py") }} --require-test-pdf-tools >/dev/null || { echo "The app can be built now. The test PDFs for the end to end tests need more tools, run python3 tools/check-environment.py --require-test-pdf-tools to list them." >&2; exit 1; }; {{ just }} generate-test-pdfs; }

# ------------------------------------------------------------ native build --

# After cloning or a PDFium patch change: builds PDFium and the native libraries, all ABIs or one, slow.
build-native abi="all":
    @python3 {{ quote(root / "build_dependencies.py") }} --abi {{ quote(abi) }}

# After editing the JNI sources: rebuilds only the JNI bridge on the native libraries already built.
build-jni:
    @python3 {{ quote(root / "build_dependencies.py") }} --native-only

# Before a native build: shows the NDK, PDFium revision, patches and steps it would use, changes nothing.
preview-native-build:
    @python3 {{ quote(root / "build_dependencies.py") }} --dry-run

# --------------------------------------------------------------- app build --

# To try the app on a device: builds the debug APK into app/build/outputs/apk/debug/.
build-debug: _require-native
    @{{ gradlew }} :app:assembleDebug

# For a release: builds unsigned APKs, one per ABI plus universal, into app/build/outputs/apk/release/, and the native debug symbols zip for Play.
build-release: _require-native-all
    @{{ gradlew }} :app:assembleRelease
    @python3 {{ quote(root / "tools/check-native-symbols.py") }}

# ----------------------------------------------------------------- release --

# After build-release: signs each release APK into signed/ with your keystore and copies the native debug symbols zip there, asks for its password.
[no-cd]
sign-release keystore:
    @python3 {{ quote(root / "tools/sign-release.py") }} --keystore {{ quote(keystore) }}

# Before publishing: builds the release APK and fails if any debug only test hook is left in it.
release-guard: _require-native-all
    @{{ quote(root / "testing/runner/release-guard.sh") }}

# ------------------------------------------------ tests without an emulator --

# While coding: JVM unit tests in seconds, all or one module (app, viewer, pdfium), optional filter.
unit-tests module="" filter="":
    @python3 {{ quote(root / "tools/unit-tests.py") }} {{ quote(module) }} {{ quote(filter) }}

# Before a commit: unit tests, end to end test compile, build script, tool and runner tests, no emulator.
check: unit-tests
    @{{ gradlew }} :app:compileDebugAndroidTestKotlin
    @cd {{ quote(root) }} && python3 -m unittest discover -s build_dependencies/tests
    @cd {{ quote(root) }} && python3 -m unittest discover -s tools/tests
    @cd {{ quote(root / "testing/runner") }} && python3 -m unittest discover -s tests

# ---------------------------------------------------------- end to end tests --

# Before the first end to end run or after a fixture change: writes the test PDFs to testing/fixtures/out/.
generate-test-pdfs:
    @python3 {{ quote(root / "testing/fixtures/generate.py") }}

# To check one test class or Class#method on one emulator, for example after fixing a test.
e2e-test serial class: _require-native
    @python3 {{ quote(root / "testing/runner/run.py") }} --serial {{ quote(serial) }} --class {{ quote(class) }}

# To replay one scenario that kills or restarts the app, such as ABOUT-16, on one emulator.
e2e-restart-scenario serial id: _require-native
    @python3 {{ quote(root / "testing/runner/run.py") }} --serial {{ quote(serial) }} --phase-scenario {{ quote(id) }}

# Before a release: the whole end to end suite on the given emulators, default testing/runner/fleet.local.txt.
e2e-full *serials: _require-native
    @python3 {{ quote(root / "testing/runner/fleet.py") }} --full {{ prepend("--serial ", serials) }}

# Stops with a hint to run just build-native when no ABI has its packaged native libraries.
_require-native:
    @bash {{ quote(root / "tools/require-native.sh") }} any

# Stops with a hint to run just build-native when any ABI lacks its packaged native libraries.
_require-native-all:
    @bash {{ quote(root / "tools/require-native.sh") }} all
