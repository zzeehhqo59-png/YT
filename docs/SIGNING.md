# Stable APK signing and automated production builds

Production application ID: io.github.zzeehhqo59.yt. Keep the signing identity for the lifetime of the app; increase versionCode for each new application release. The debug ID remains separate and is for CI only. Do not uninstall production to upgrade.

## Signing configuration

Owner retains the original keystore and password securely, with separate private offline backups. Never commit or disclose private key material, passwords or encoded keystore bytes.

GitHub Actions uses repository secrets YT_KEYSTORE_B64, YT_STORE_PASSWORD, YT_KEY_ALIAS and YT_KEY_PASSWORD, and repository variable YT_CERT_SHA256 (public SHA-256 certificate fingerprint). The production-signing environment remains in place; restrict deployment to main and retain any configured protection or approval rules. Do not change existing credentials to enable automation.

## Automated signed candidate

See [AUTOMATED_RELEASE.md](AUTOMATED_RELEASE.md). Approved feature/fix candidates produce an unsigned release APK during push CI. When both CI gates pass, the integration workflow checks the exact approved head and merges, then requests reuse only when the complete source tree matches (excluding the approval record). Production preparation independently verifies the artifact provenance, archive digest and APK checksum. The isolated signing job receives only the verified unsigned APK and checks package/version and certificate; it never checks out app sources or invokes Gradle. The key is decoded in a temporary directory only in the signing step. The production-signing environment and existing credentials remain unchanged.

Direct pushes changing app/build.gradle.kts and manual dispatch without a source run retain a separate unprivileged main-build fallback. No automatic production build is triggered by a signing-workflow-only change. A failed reuse validation must be investigated before a deliberate fallback. Uploads retain the APK, checksums, certificate and build provenance for 14 days; no automatic public GitHub Release. A signing-only rerun can reuse its original prepare artifact while retained; rerun all jobs if it expired.

## Verified baseline

v0.6.0 code 11 passed signed build 49052491073 and owner device checks 10/10. v0.6.1 code 12 signed run 49068119635 passed under the previous pipeline; device acceptance pending. Infrastructure-only changes do not increment application versionCode. First real reuse run must be verified on the next approved application candidate.
