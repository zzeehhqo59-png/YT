# Stable APK signing — setup required

The owner must generate and securely retain a signing keystore (offline backup). Never commit .jks/.keystore, passwords, base64 or private keys to Git or paste them into chat. Existing development ID io.github.zzeehhqo59.yt.dev differs from future production io.github.zzeehhqo59.yt. Android only permits an in-place update with matching application ID and compatible signing certificate plus version code. A new key cannot retroactively sign over arbitrary runner-generated debug certificates.

Recommended owner workflow:
1. Install JDK/keytool locally. Generate a dedicated YT release key with a strong password, e.g. keytool -genkeypair -v -keystore yt-release.jks -alias yt -keyalg RSA -keysize 4096 -validity 10000. Keep separate offline copies and store passwords securely.
2. Record the SHA-256 certificate fingerprint with keytool -list -v -keystore yt-release.jks -alias yt. Never share private key material.
3. Configure GitHub Actions repository/environment secrets through GitHub UI, not chat, for the encoded keystore and passwords. Production release workflow must fail closed when secrets are absent, verify the final APK certificate fingerprint and only distribute signed release builds.
4. Back up existing dev library first (if installed APK supports export); import into the new production ID. Development build data is not automatically migrated to production.
5. On each release, increment versionCode, test upgrade with same key, and verify database migration. Keep the signing identity for the lifetime of the app.

This increment documents the procedure; no actual signing credentials have been created or configured. No production APK or signed update continuity is claimed.
