#!/usr/bin/env python3
"""Publish only the signed candidate from this workflow, never overwrite releases."""
# SPDX-License-Identifier: GPL-3.0-or-later
import json
import os
from pathlib import Path
import re
import subprocess
import sys
import unittest

ROOT = Path(__file__).resolve().parents[1]
LEGACY_MAX = 422504001
MAX_ANDROID_CODE = 2100000000


def metadata(channel):
    if channel not in ("production", "development"):
        raise ValueError("Invalid channel")
    build = (ROOT / "AnkiDroid/build.gradle").read_text()
    version = re.search(r'^\s*versionName\s*=\s*"([^"]+)"', build, re.MULTILINE).group(1)
    if not re.fullmatch(r"\d+\.\d+\.\d+(?:-[0-9A-Za-z.-]+)?", version):
        raise ValueError("Invalid release version")
    code = int(re.search(r"^\s*versionCode\s*=\s*(\d+)", build, re.MULTILINE).group(1)) + 400000000
    if not LEGACY_MAX < code <= MAX_ANDROID_CODE:
        raise ValueError("Release code outside supported range")
    return {"channel": channel, "version": version, "versionCode": code,
            "tag": f"noesis-{channel}-v{version}", "commit": os.environ.get("GITHUB_SHA", "")}


def check_history(candidate, releases):
    prefix = f"noesis-{candidate['channel']}-v"
    previous = LEGACY_MAX
    for release in releases:
        if not release["tag_name"].startswith(prefix):
            continue
        if release["tag_name"] == candidate["tag"]:
            raise ValueError("Release already exists; increment version before publishing")
        matches = re.findall(r"^Noesis-VersionCode: (\d+)$", release.get("body") or "", re.MULTILINE)
        if len(matches) != 1:
            raise ValueError("Missing or ambiguous versionCode in previous release")
        previous = max(previous, int(matches[0]))
    if candidate["versionCode"] <= previous:
        raise ValueError(f"Release versionCode must increase: {previous} -> {candidate['versionCode']}")


def release_history(repo):
    pages = json.loads(subprocess.check_output(
        ["gh", "api", "--paginate", "--slurp", f"repos/{repo}/releases?per_page=100"], text=True))
    return [release for page in pages for release in page]


def should_build(candidate, releases):
    if candidate["channel"] != "development":
        raise ValueError("Automatic signing is development-only")
    matching = [r for r in releases if r["tag_name"] == candidate["tag"]]
    if matching:
        if len(matching) != 1:
            raise ValueError("Ambiguous release history")
        release = matching[0]
        codes = re.findall(r"^Noesis-VersionCode: (\d+)$", release.get("body") or "", re.MULTILINE)
        required = {"noesis-development.apk", "SHA256SUMS.txt", "release-metadata.json"}
        uploaded = {a["name"] for a in release.get("assets", []) if a.get("state") == "uploaded"}
        if (release.get("draft") or codes != [str(candidate["versionCode"])]
                or not required <= uploaded):
            raise ValueError("Existing release is incomplete or inconsistent; inspect before retrying")
        return False
    check_history(candidate, releases)
    return True


def publish(channel, directory):
    candidate = metadata(channel)
    if json.loads((directory / "release-metadata.json").read_text()) != candidate:
        raise ValueError("Artifact metadata does not match workflow source")
    if not re.fullmatch(r"[a-f0-9]{40}", candidate["commit"]):
        raise ValueError("Missing exact source commit")
    repo = os.environ["GITHUB_REPOSITORY"]
    check_history(candidate, release_history(repo))
    # gh release create --target is ignored if the tag already exists.
    # Refuse even a tag without a corresponding release, so source cannot be mislabelled.
    tag_status = subprocess.run(
        ["git", "ls-remote", "--exit-code", "origin", f"refs/tags/{candidate['tag']}"],
        capture_output=True, text=True)
    if tag_status.returncode != 2:
        raise ValueError("Release tag exists or tag availability could not be verified")
    apk = directory / f"noesis-{channel}.apk"
    if not apk.is_file():
        raise ValueError("Missing verified signed APK")
    notes = (f"Permanent-key signed universal APK for {channel}.\n\n"
             f"Noesis-VersionCode: {candidate['versionCode']}\n"
             f"Source: {candidate['commit']}\n"
             "Install the APK asset, not unsigned CI artifacts.\n")
    args = ["gh", "release", "create", candidate["tag"], str(apk),
            str(directory / "SHA256SUMS.txt"), str(directory / "release-metadata.json"),
            "--repo", repo, "--target", candidate["commit"], "--title",
            f"Noesis {'Dev ' if channel == 'development' else ''}{candidate['version']}",
            "--notes", notes]
    if channel == "development" or "-" in candidate["version"]:
        args += ["--prerelease", "--latest=false"]
    subprocess.run(args, check=True)


class HistoryTest(unittest.TestCase):
    def setUp(self):
        self.candidate = {"channel": "development", "tag": "noesis-development-v0.1.0-alpha.2",
                          "versionCode": 422504002}

    def test_first_release(self):
        check_history(self.candidate, [])

    def test_other_channel_is_independent(self):
        check_history(self.candidate, [{"tag_name": "noesis-production-v1.0.0", "body": "Noesis-VersionCode: 500000000"}])

    def test_reject_equal_or_lower_code(self):
        for code in (422504002, 422504003):
            with self.assertRaises(ValueError):
                check_history(self.candidate, [{"tag_name": "noesis-development-v0.1.0-alpha.1",
                                                "body": f"Noesis-VersionCode: {code}"}])

    def test_reject_duplicate_tag(self):
        with self.assertRaises(ValueError):
            check_history(self.candidate, [{"tag_name": self.candidate["tag"], "body": ""}])

    def test_auto_build_for_new_version(self):
        self.assertTrue(should_build(self.candidate, []))

    def test_auto_skip_complete_existing_release(self):
        release = {"tag_name": self.candidate["tag"], "body": "Noesis-VersionCode: 422504002",
                   "draft": False, "assets": [{"name": name, "state": "uploaded"} for name in
                       ("noesis-development.apk", "SHA256SUMS.txt", "release-metadata.json")]}
        self.assertFalse(should_build(self.candidate, [release]))

    def test_auto_reject_incomplete_existing_release(self):
        with self.assertRaises(ValueError):
            should_build(self.candidate, [{"tag_name": self.candidate["tag"],
                                          "body": "Noesis-VersionCode: 422504002", "assets": []}])

    def test_auto_reject_production(self):
        with self.assertRaises(ValueError):
            should_build(dict(self.candidate, channel="production"), [])

    def test_reject_unknown_prior_code(self):
        with self.assertRaises(ValueError):
            check_history(self.candidate, [{"tag_name": "noesis-development-v0.1.0-alpha.1", "body": ""}])


if __name__ == "__main__":
    if sys.argv[1:] == ["--self-test"]:
        unittest.main(argv=[sys.argv[0]], verbosity=2)
    elif len(sys.argv) == 3 and sys.argv[1] == "metadata":
        print(json.dumps(metadata(sys.argv[2]), indent=2))
    elif len(sys.argv) == 3 and sys.argv[1] == "should-build":
        print(str(should_build(metadata(sys.argv[2]), release_history(os.environ["GITHUB_REPOSITORY"]))).lower())
    elif len(sys.argv) == 4 and sys.argv[1] == "publish":
        publish(sys.argv[2], Path(sys.argv[3]))
    else:
        sys.exit("Usage: noesis_release.py --self-test | metadata CHANNEL | should-build CHANNEL | publish CHANNEL DIRECTORY")
