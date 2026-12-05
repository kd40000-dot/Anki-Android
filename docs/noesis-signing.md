# Noesis signing and channels

Use the full flavor. Select a channel with `-PnoesisChannel=production` or `-PnoesisChannel=development` (production default). Release application IDs are `io.github.kd40000_dot.noesis` and `io.github.kd40000_dot.noesis.dev`; local debug builds add `.debug` and are test-only.

## Owner-controlled permanent keys

Generate two independent private release keystores on a trusted local machine with JDK keytool (or Android Studio). Use strong unique passwords. For example, run each command separately and answer the password prompts locally:

```sh
keytool -genkeypair -v -keystore noesis-dev.p12 -storetype PKCS12 -alias noesis-dev -keyalg RSA -keysize 3072 -validity 10000
keytool -genkeypair -v -keystore noesis-production.p12 -storetype PKCS12 -alias noesis-production -keyalg RSA -keysize 3072 -validity 10000
```

With PKCS12 use the same password for the key and store. Make encrypted offline backups of both keystores and securely retain the passwords. Never commit a key, password, or base64-encoded keystore; never paste these in chat. Base64 is not encryption.

Inspect each certificate locally with `keytool -list -v -keystore noesis-dev.p12 -alias noesis-dev` (and the corresponding production file). Record its SHA-256 fingerprint. The two fingerprints must differ. Never replace a provisioned key for routine updates.

## GitHub configuration

Create environments named `noesis-development` and `noesis-production` in repository Settings → Environments. Restrict deployments to the trusted integration branch and require review for production where available. In each environment configure its own secrets:

| Secret | Value |
|---|---|
| KEYSTORE_BASE64 | Base64 of the corresponding private keystore, entered directly into GitHub |
| STORE_PASSWORD | Keystore password |
| KEY_ALIAS | Corresponding alias |
| KEY_PASSWORD | Private key password |

Also add environment variable `CERT_SHA256` with that channel's public signing certificate fingerprint (colons allowed). Linux base64 example: `base64 -w0 noesis-dev.p12`; use a trusted local clipboard, clear it afterward, and avoid logs or shell history containing secrets. The signing job decodes only on the runner, deletes the temporary key, and disables Gradle configuration cache. It uses no secrets in ordinary push CI.

Manual workflow `.github/workflows/noesis_signed_candidate.yml` builds a signed universal APK, checks package, version, provider/permission/sync identity and signature against the pinned fingerprint, and uploads an APK and SHA256SUMS.txt. It only runs on `rebuild/main`. GitHub manual dispatch requires the workflow on the default branch; the repository owner must make the validated integration branch default (without deleting legacy main), or otherwise arrange a trusted default-branch workflow before dispatch is available. Do not sign unreviewed code. With publish enabled (default), a separate job publishes the verified artifact to GitHub Releases, refuses duplicate tags and non-increasing version codes within the channel, and marks development releases as prereleases. Publishing is optional for private validation. Use the universal signed APK asset only. All release ABIs now use base versionCode + 400000000, above all legacy ABI offsets; the base code advances for each release. CI unsigned outputs use .apk.unsigned and INTERNAL-DO-NOT-INSTALL labels. Previously created CI artifacts retain their old names. Do not use the inherited upstream publishing workflows for Noesis releases.

## Local builds

Release signing accepts four environment variables for the selected channel: `NOESIS_PROD_KEYSTORE_PATH`, `NOESIS_PROD_STORE_PASSWORD`, `NOESIS_PROD_KEY_ALIAS`, `NOESIS_PROD_KEY_PASSWORD`, or corresponding `NOESIS_DEV_*` values. Partial configurations fail. No public fallback key is used; without credentials the release output is unsigned and must never be distributed.

Local test build: `./gradlew :AnkiDroid:assembleFullDebug -PnoesisChannel=development`. Release build after provisioning: `./gradlew :AnkiDroid:assembleFullRelease -PnoesisChannel=development -Duniversal-apk=true --no-daemon --no-configuration-cache`. No keys are provisioned by this guide.


## Automatic development releases

Noesis CI calls the signing workflow after both debug/unit test jobs and both release manifest jobs pass on rebuild/main. The same tested commit is used throughout. The called workflow first checks release history with read-only permissions; an already complete release for the version skips signing, incomplete/conflicting history fails closed, and a new version must have a higher version code. Only development may be signed automatically, with publication enabled. Ordinary pushes without a version increment do not publish another release; a version bump marks an intended installable milestone. Verifier-only runs that skip debug/tests do not trigger signing. Separate upstream code-quality/emulator workflows are not dependencies of this CI delivery job. Manual dispatch remains available for development recovery and explicit production releases. Environment secrets and pinned certificate verification are unchanged. GitHub may still require owner approval if environment protection rules require it.

Automatic delivery now runs as ordinary jobs in Noesis CI rather than a reusable-workflow call, after the first reusable run failed to receive the environment keystore secret. The development environment name is literal, and no secret is copied to repository scope. The separate manually dispatched workflow remains available. The shared Python verifiers and release-history helper are used by both workflows; signing steps must be maintained consistently.
