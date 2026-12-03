# Noesis signing and channels

Use the full flavor. Select a channel with `-PnoesisChannel=production` or `-PnoesisChannel=development` (production default). Release application IDs are `io.github.kd40000_dot.noesis` and `io.github.kd40000_dot.noesis.dev`; local debug builds add `.debug` and are test-only.

Create two independent permanent release keystores using a trusted local machine (Android Studio or JDK keytool), with strong passwords, and make encrypted offline backups. Never commit keystores, passwords or base64-encoded keystores to this public repository. Keep the two certificate fingerprints recorded after provisioning.

Build configuration accepts four environment variables for the selected channel: `NOESIS_PROD_KEYSTORE_PATH`, `NOESIS_PROD_STORE_PASSWORD`, `NOESIS_PROD_KEY_ALIAS`, `NOESIS_PROD_KEY_PASSWORD`, or corresponding `NOESIS_DEV_*` values. Partial configurations fail. No public fallback key is used; without credentials the release output is unsigned and must never be distributed. A future release workflow will load protected GitHub environment secrets into a temporary keystore, verify the expected fingerprint, check the package and monotonically increasing versionCode, and publish signed APKs with checksums. Do not use the inherited upstream publishing workflows for Noesis releases.

Local test build: `./gradlew :AnkiDroid:assembleFullDebug -PnoesisChannel=development`. Release build after provisioning: `./gradlew :AnkiDroid:assembleFullRelease -PnoesisChannel=development`. Keep actual private keys outside source control. The first release is not yet validated.
