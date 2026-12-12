# Stable APK signing and automated production builds

Production application ID: io.github.zzeehhqo59.yt. Keep the signing identity for the lifetime of the app; increase versionCode for each new application release. The debug ID remains separate and is for CI only. Do not uninstall production to upgrade.

## Signing configuration

Owner retains the original keystore and password securely, with separate private offline backups. Never commit or disclose private key material, passwords or encoded keystore bytes.

GitHub Actions uses repository secrets YT_KEYSTORE_B64, YT_STORE_PASSWORD, YT_KEY_ALIAS and YT_KEY_PASSWORD, and repository variable YT_CERT_SHA256 (public SHA-256 certificate fingerprint). The production-signing environment remains in place; restrict deployment to main and retain any configured protection or approval rules. Do not change existing credentials to enable automation.

## Automated signed candidate

A push to main that changes app/build.gradle.kts (including the normal version bump) or .github/workflows/signed-release.yml automatically starts Signed production APK. Feature branch pushes and pull requests do not trigger signing. Manual workflow_dispatch remains available for recovery. A change to the build configuration may trigger a build even without a version bump; do not distribute a different app build as a new release without increasing versionCode.

The workflow checks out the triggering commit, runs unit tests and release lint, builds an unsigned APK, then signs and verifies using the pinned certificate and zip alignment. The key is decoded only during the signing step in a temporary directory. Verified APK and checksums are uploaded to Actions as a 14-day artifact. No automatic public GitHub Release is created. Production environment approvals, if configured, still apply.

Android CI runs separately. Merge reviewed, CI-green application changes to main, check the signed run for the exact candidate commit, then provide its artifact to the owner for device acceptance. Signed build success is not device acceptance. Test in-place upgrade, existing data, and new features; keep a private backup before database migrations.

## Verified baseline

Production v0.5.1 signing run 48948126417 passed. Production v0.5.2 signing run 48954540405 passed; owner accepted all 47 device checks including in-place upgrade and migration. v0.5.3 code 9 is merged; production build and device acceptance are pending when this automation is introduced.
