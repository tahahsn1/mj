#!/usr/bin/env python3
from __future__ import annotations

import argparse
import getpass
import importlib.util
import re
import shutil
import subprocess
import sys
from pathlib import Path

REPOSITORY_ROOT = Path(__file__).resolve().parent.parent
RELEASE_APK_DIRECTORY = REPOSITORY_ROOT / "app" / "build" / "outputs" / "apk" / "release"
UNSIGNED_SUFFIX = "-release-unsigned.apk"
DEFAULT_OUT_DIRECTORY = REPOSITORY_ROOT / "signed"
SIGNED_SYMBOLS_NAME = "mj-pdf-native-debug-symbols.zip"
SIGNED_ABI_NAMES = {"arm64-v8a": "arm64"}


def load_tool(file_name: str, module_name: str):
    path = Path(__file__).resolve().parent / file_name
    spec = importlib.util.spec_from_file_location(module_name, path)
    module = importlib.util.module_from_spec(spec)
    sys.modules[spec.name] = module
    spec.loader.exec_module(module)
    return module


def load_check_environment():
    return load_tool("check-environment.py", "check_environment")


def load_check_native_symbols():
    return load_tool("check-native-symbols.py", "check_native_symbols")


def parser() -> argparse.ArgumentParser:
    result = argparse.ArgumentParser(
        prog="tools/sign-release.py",
        description="Sign every unsigned release APK in app/build/outputs/apk/release with apksigner "
                    "from the newest SDK build tools and verify each signed copy, then copy the native "
                    "debug symbols zip next to them after checking it matches the APKs. The signed APKs "
                    "replace the previous ones only when every APK signed and verified. The keystore "
                    "password is asked for once and never stored.",
        epilog="Exit status: 0 when every APK is signed and verified, 1 on a signing or environment "
               "problem, 2 usage.",
    )
    result.add_argument("--keystore", required=True, type=Path, metavar="PATH",
                        help="release keystore to sign with")
    result.add_argument("--out", type=Path, default=DEFAULT_OUT_DIRECTORY, metavar="DIR",
                        help="directory for the signed APKs and the native debug symbols zip, "
                             "default signed/ in the repository")
    return result


def unsigned_apks() -> list[Path]:
    return sorted(RELEASE_APK_DIRECTORY.glob(f"*{UNSIGNED_SUFFIX}"))


def signed_name(unsigned: Path) -> str:
    stem = unsigned.name[:-len(UNSIGNED_SUFFIX)]
    if not stem.startswith("app-"):
        return "mj-pdf.apk"
    abi = stem[len("app-"):]
    return f"mj-pdf-{SIGNED_ABI_NAMES.get(abi, abi)}.apk"


def version_key(directory: Path) -> tuple[int, ...]:
    return tuple(int(number) for number in re.findall(r"\d+", directory.name))


def find_apksigner() -> Path:
    sdk_text, source = load_check_environment().resolve_sdk()
    if sdk_text is None:
        raise RuntimeError("no Android SDK found in sdk.dir in local.properties, ANDROID_HOME or ANDROID_SDK_ROOT")
    build_tools = Path(sdk_text) / "build-tools"
    candidates = [directory / "apksigner" for directory in build_tools.glob("*")
                  if (directory / "apksigner").is_file()]
    if not candidates:
        raise RuntimeError(f"no apksigner under {build_tools}, the SDK from {source}")
    return max(candidates, key=lambda candidate: version_key(candidate.parent))


def sign(apksigner: Path, keystore: Path, password: str, unsigned: Path, signed: Path) -> None:
    command = [str(apksigner), "sign", "--ks", str(keystore), "--ks-pass", "stdin",
               "--out", str(signed), str(unsigned)]
    if subprocess.run(command, input=password + "\n", text=True).returncode != 0:
        raise RuntimeError(f"apksigner could not sign {unsigned.name}")
    if subprocess.run([str(apksigner), "verify", str(signed)]).returncode != 0:
        raise RuntimeError(f"apksigner could not verify the signed copy of {unsigned.name}")


def copy_symbols(symbols: Path, out: Path) -> Path:
    final = out / SIGNED_SYMBOLS_NAME
    temporary = final.with_name(f".{final.name}.partial")
    try:
        shutil.copyfile(symbols, temporary)
        temporary.replace(final)
    finally:
        temporary.unlink(missing_ok=True)
    return final


def temporary_name(final: Path) -> Path:
    return final.with_name(f".{final.stem}.unverified.apk")


def remove_temporary(temporary: Path) -> None:
    temporary.unlink(missing_ok=True)
    temporary.with_name(temporary.name + ".idsig").unlink(missing_ok=True)


def sign_all(apksigner: Path, keystore: Path, password: str, apks: list[Path], out: Path) -> list[Path]:
    pending: list[tuple[Path, Path]] = []
    try:
        for unsigned in apks:
            final = out / signed_name(unsigned)
            pending.append((temporary_name(final), final))
            sign(apksigner, keystore, password, unsigned, pending[-1][0])
    except BaseException:
        for temporary, _ in pending:
            remove_temporary(temporary)
        raise
    for temporary, final in pending:
        temporary.replace(final)
        remove_temporary(temporary)
    return [final for _, final in pending]


def main(argv: list[str] | None = None) -> int:
    argument_parser = parser()
    options = argument_parser.parse_args(argv)
    keystore = options.keystore.expanduser().resolve()
    if not keystore.is_file():
        argument_parser.error(f"the keystore {keystore} does not exist")
    apks = unsigned_apks()
    if not apks:
        print(f"sign-release.py: no unsigned release APKs in {RELEASE_APK_DIRECTORY.relative_to(REPOSITORY_ROOT)}, "
              f"run just build-release first", file=sys.stderr)
        return 1
    symbols_check = load_check_native_symbols()
    symbols = symbols_check.SYMBOLS_ZIP
    if not symbols.is_file():
        print(f"sign-release.py: no native debug symbols zip at {symbols.relative_to(REPOSITORY_ROOT)}, "
              f"run just build-release first", file=sys.stderr)
        return 1
    problems = symbols_check.check(apks, symbols)
    if problems:
        for problem in problems:
            print(f"sign-release.py: {problem}", file=sys.stderr)
        print("sign-release.py: the native debug symbols zip does not match the APKs, "
              "run just build-release again", file=sys.stderr)
        return 1
    try:
        apksigner = find_apksigner()
    except RuntimeError as error:
        print(f"sign-release.py: {error}", file=sys.stderr)
        return 1
    out = options.out.expanduser().resolve()
    print(f"Signing {len(apks)} APKs with {apksigner}")
    try:
        password = getpass.getpass(f"Password for {keystore}: ")
    except (EOFError, KeyboardInterrupt):
        print(file=sys.stderr)
        return 1
    try:
        out.mkdir(parents=True, exist_ok=True)
        signed_paths = sign_all(apksigner, keystore, password, apks, out)
        signed_paths.append(copy_symbols(symbols, out))
    except RuntimeError as error:
        print(f"sign-release.py: {error}, the signed APKs in {out} are unchanged", file=sys.stderr)
        return 1
    except OSError as error:
        print(f"sign-release.py: {error}", file=sys.stderr)
        return 1
    print("Signed and verified, with the native debug symbols for Play Console:")
    for signed in signed_paths:
        print(f"  {signed}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
