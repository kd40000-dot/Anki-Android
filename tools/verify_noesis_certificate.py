#!/usr/bin/env python3
"""Check apksigner's successful verbose report against a pinned certificate."""
# SPDX-License-Identifier: GPL-3.0-or-later
import re
import sys
import unittest


def verify_certificate(report, expected):
    expected = re.sub(r"[\s:]", "", expected).lower()
    if not re.fullmatch(r"[0-9a-f]{64}", expected):
        raise ValueError("Invalid pinned SHA-256 certificate fingerprint")
    counts = re.findall(r"^Number of signers: (\d+)\s*$", report, re.MULTILINE)
    if counts != ["1"]:
        raise ValueError("Expected exactly one APK signer")
    # Older tools use Signer #1; newer tools use V2 Signer: (etc.).
    # Require all reported certificate digests to match the pinned identity.
    entries = [line for line in report.splitlines()
               if "certificate SHA-256 digest:" in line]
    if not entries:
        raise ValueError("No certificate SHA-256 digest in apksigner report")
    for entry in entries:
        match = re.fullmatch(
            r"(?:Signer #1|V\d+(?:\.\d+)? Signer(?: #1)?):? certificate SHA-256 digest: ([0-9a-fA-F]{64})",
            entry.strip(),
        )
        if not match or match[1].lower() != expected:
            raise ValueError("Unexpected signer or certificate SHA-256 digest")
    return expected


class CertificateTests(unittest.TestCase):
    fingerprint = "85e9a6d2df9af930e95f32e9912ab359ed648f2f1c2e5ad470e3e69c45a9bfee"
    pinned = "85:E9:A6:D2:DF:9A:F9:30:E9:5F:32:E9:91:2A:B3:59:ED:64:8F:2F:1C:2E:5A:D4:70:E3:E6:9C:45:A9:BF:EE"

    def test_observed_v2_output(self):
        report = ("Verifies\nVerified using v2 scheme (APK Signature Scheme v2): true\n"
                  "Number of signers: 1\nV2 Signer: certificate DN: CN=Noesis Development\n"
                  f"V2 Signer: certificate SHA-256 digest: {self.fingerprint}\n"
                  f"V2 Signer: public key SHA-256 digest: {'0'*64}\n")
        self.assertEqual(verify_certificate(report, self.pinned), self.fingerprint)

    def test_legacy_output(self):
        self.assertEqual(verify_certificate(
            f"Number of signers: 1\nSigner #1 certificate SHA-256 digest: {self.fingerprint}\n",
            self.pinned), self.fingerprint)

    def test_same_certificate_multiple_schemes(self):
        self.assertEqual(verify_certificate(
            f"Number of signers: 1\nV2 Signer: certificate SHA-256 digest: {self.fingerprint}\n"
            f"V3.1 Signer: certificate SHA-256 digest: {self.fingerprint}\n", self.pinned),
            self.fingerprint)

    def test_reject_wrong_certificate(self):
        with self.assertRaises(ValueError):
            verify_certificate(f"Number of signers: 1\nV2 Signer: certificate SHA-256 digest: {'0'*64}", self.pinned)

    def test_reject_multiple_signers(self):
        with self.assertRaises(ValueError):
            verify_certificate(f"Number of signers: 2\nSigner #1 certificate SHA-256 digest: {self.fingerprint}", self.pinned)

    def test_reject_missing_certificate(self):
        with self.assertRaises(ValueError):
            verify_certificate("Number of signers: 1", self.pinned)

    def test_reject_conflicting_schemes(self):
        with self.assertRaises(ValueError):
            verify_certificate(f"Number of signers: 1\nV2 Signer: certificate SHA-256 digest: {self.fingerprint}\n"
                               f"V3 Signer: certificate SHA-256 digest: {'0'*64}", self.pinned)

    def test_reject_invalid_pin(self):
        with self.assertRaises(ValueError):
            verify_certificate("", "bad")


if __name__ == "__main__":
    if sys.argv[1:] == ["--self-test"]:
        unittest.main(argv=[sys.argv[0]], verbosity=2)
    elif len(sys.argv) == 2:
        try:
            print("Pinned certificate verified:", verify_certificate(sys.stdin.read(), sys.argv[1]))
        except ValueError as exc:
            sys.exit(str(exc))
    else:
        sys.exit("Usage: verify_noesis_certificate.py EXPECTED_SHA256 < report")
