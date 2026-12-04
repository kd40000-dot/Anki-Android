# SPDX-License-Identifier: GPL-3.0-or-later
"""Fast, SDK-independent regression checks for the APK manifest verifier."""
import unittest
import xml.etree.ElementTree as ET

from verify_noesis_apk import ANDROID, BASE_ID, verify_manifest


class ManifestVerificationTest(unittest.TestCase):
    def manifest(self, package, build_type):
        version = "0.1.0-alpha.2" + ("-debug" if build_type == "debug" else "")
        root = ET.Element("manifest", {"package": package, ANDROID + "versionName": version,
                                      ANDROID + "versionCode": str(22504002 + (400_000_000 if build_type == "release" else 0))})
        permission = package + ".permission.READ_WRITE_DATABASE"
        for tag in ("permission", "uses-permission"):
            ET.SubElement(root, tag, {ANDROID + "name": permission})
        app = ET.SubElement(root, "application", {ANDROID + "debuggable": str(build_type == "debug").lower()})
        for authority in (package + ".flashcards", package + ".apkgfileprovider",
                          "com.squareup.leakcanary.fileprovider." + package):
            ET.SubElement(app, "provider", {ANDROID + "authorities": authority})
        receiver = ET.SubElement(app, "receiver")
        intent = ET.SubElement(receiver, "intent-filter")
        ET.SubElement(intent, "action", {ANDROID + "name": package + ".DO_SYNC"})
        return root, version

    def check(self, root, package, build_type, version):
        return verify_manifest(ET.tostring(root, encoding="unicode"), "fixture.apk",
                               package, build_type, version, 22504002)

    def test_exact_library_authority_all_variants(self):
        for channel in ("", ".dev"):
            for kind in ("debug", "release"):
                package = BASE_ID + channel + (".debug" if kind == "debug" else "")
                with self.subTest(package=package):
                    root, version = self.manifest(package, kind)
                    self.assertEqual(self.check(root, package, kind, version), 22504002 + (400_000_000 if kind == "release" else 0))

    def test_reject_foreign_library_authority(self):
        package = BASE_ID + ".dev"
        root, version = self.manifest(package, "release")
        root.find("application").findall("provider")[-1].set(
            ANDROID + "authorities", "com.squareup.leakcanary.fileprovider." + BASE_ID)
        with self.assertRaisesRegex(SystemExit, "unexpected provider authorities"):
            self.check(root, package, "release", version)

    def test_reject_foreign_permission(self):
        package = BASE_ID + ".dev"
        root, version = self.manifest(package, "release")
        ET.SubElement(root, "uses-permission",
                      {ANDROID + "name": "com.ichi2.anki.permission.READ_WRITE_DATABASE"})
        with self.assertRaisesRegex(SystemExit, "foreign database permissions"):
            self.check(root, package, "release", version)

    def test_reject_foreign_sync_action(self):
        package = BASE_ID + ".dev"
        root, version = self.manifest(package, "release")
        root.find(".//action").set(ANDROID + "name", BASE_ID + ".DO_SYNC")
        with self.assertRaisesRegex(SystemExit, "unexpected sync actions"):
            self.check(root, package, "release", version)

    def test_reject_wrong_package(self):
        root, version = self.manifest(BASE_ID, "release")
        with self.assertRaisesRegex(SystemExit, "wrong application ID"):
            self.check(root, BASE_ID + ".dev", "release", version)

    def test_reject_debuggable_release(self):
        root, version = self.manifest(BASE_ID, "release")
        root.find("application").set(ANDROID + "debuggable", "true")
        with self.assertRaisesRegex(SystemExit, "incorrect debuggable flag"):
            self.check(root, BASE_ID, "release", version)

    def test_release_has_uniform_version_above_all_legacy_codes(self):
        root, version = self.manifest(BASE_ID, "release")
        self.assertEqual(self.check(root, BASE_ID, "release", version), 422504002)
        for legacy in (22504001, 122504001, 222504001, 322504001, 422504001):
            with self.subTest(legacy=legacy):
                root.set(ANDROID + "versionCode", str(legacy))
                with self.assertRaisesRegex(SystemExit, "unexpected versionCode"):
                    self.check(root, BASE_ID, "release", version)

    def test_release_rejects_new_abi_offset(self):
        root, version = self.manifest(BASE_ID, "release")
        root.set(ANDROID + "versionCode", "322504002")
        with self.assertRaisesRegex(SystemExit, "unexpected versionCode"):
            self.check(root, BASE_ID, "release", version)


if __name__ == "__main__":
    unittest.main()
