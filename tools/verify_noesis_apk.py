#!/usr/bin/env python3
"""Verify Android manifest identity for Noesis debug and release APKs."""
# SPDX-License-Identifier: GPL-3.0-or-later

import argparse
import os
from pathlib import Path
import re
import subprocess
import xml.etree.ElementTree as ET

ANDROID = "{http://schemas.android.com/apk/res/android}"
BASE_ID = "io.github.kd40000_dot.noesis"


def require(condition, message):
    if not condition:
        raise SystemExit(message)


def verify_manifest(xml, apk, package, build_type, version, version_code):
    permission = package + ".permission.READ_WRITE_DATABASE"
    root = ET.fromstring(xml)
    require(root.get("package") == package, f"{apk}: wrong application ID: {root.get('package')}")
    require(root.get(ANDROID + "versionName") == version, f"{apk}: wrong versionName")
    actual_code = int(root.get(ANDROID + "versionCode"))
    valid_codes = {version_code}
    if build_type == "release":
        valid_codes.update(version_code + offset * 100_000_000 for offset in range(1, 5))
    require(actual_code in valid_codes, f"{apk}: unexpected versionCode {actual_code}")

    app = root.find("application")
    require(app is not None, f"{apk}: no application element")
    require((app.get(ANDROID + "debuggable") == "true") == (build_type == "debug"),
            f"{apk}: incorrect debuggable flag")
    authorities = {
        authority
        for provider in app.findall("provider")
        for authority in provider.get(ANDROID + "authorities", "").split(";")
    }
    require({package + ".flashcards", package + ".apkgfileprovider"} <= authorities,
            f"{apk}: missing package-specific provider authorities")
    # Upstream includes LeakCanary in both build types. Its exact authority
    # prefixes the complete application ID, so it remains channel-isolated.
    allowed_library_authorities = {"com.squareup.leakcanary.fileprovider." + package}
    unexpected = {
        a for a in authorities
        if a and not a.startswith(package + ".") and a not in allowed_library_authorities
    }
    require(not unexpected, f"{apk}: unexpected provider authorities {unexpected}")
    declared = {p.get(ANDROID + "name") for p in root.findall("permission")}
    requested = {p.get(ANDROID + "name") for p in root.findall("uses-permission")}
    require(permission in declared and permission in requested, f"{apk}: missing database permission")
    database_permissions = {p for p in declared | requested if p and p.endswith(".permission.READ_WRITE_DATABASE")}
    require(database_permissions == {permission}, f"{apk}: foreign database permissions {database_permissions}")
    sync_actions = {
        a.get(ANDROID + "name")
        for a in app.findall(".//intent-filter/action")
        if a.get(ANDROID + "name", "").endswith(".DO_SYNC")
    }
    require(sync_actions == {package + ".DO_SYNC"}, f"{apk}: unexpected sync actions {sync_actions}")
    return actual_code


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("channel", choices=("production", "development"))
    parser.add_argument("build_type", choices=("debug", "release"))
    parser.add_argument("apks", nargs="+", type=Path)
    args = parser.parse_args()
    package = BASE_ID + (".dev" if args.channel == "development" else "")
    if args.build_type == "debug":
        package += ".debug"
    source_root = Path(__file__).resolve().parents[1]
    build = (source_root / "AnkiDroid/build.gradle").read_text()
    version = re.search(r'^\s*versionName\s*=\s*"([^"]+)"', build, re.MULTILINE).group(1)
    version_code = int(re.search(r'^\s*versionCode\s*=\s*(\d+)', build, re.MULTILINE).group(1))
    if args.build_type == "debug":
        version += "-debug"

    sdk = Path(os.environ["ANDROID_HOME"])
    analyzer = sdk / "cmdline-tools/latest/bin/apkanalyzer"
    require(analyzer.is_file(), f"Missing APK analyzer: {analyzer}")

    for apk in args.apks:
        require(apk.is_file(), f"Missing APK: {apk}")
        xml = subprocess.check_output([str(analyzer), "manifest", "print", str(apk)], text=True)
        actual_code = verify_manifest(xml, apk, package, args.build_type, version, version_code)
        print(f"Verified {apk.name}: {package}, {version} ({actual_code})")


if __name__ == "__main__":
    main()
