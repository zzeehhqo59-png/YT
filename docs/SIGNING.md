# Stable APK signing — setup required

The owner must generate and securely retain a signing keystore (offline backup). Never commit .jks/.keystore, passwords, base64 or private keys to Git or paste them into chat. Existing development ID io.github.zzeehhqo59.yt.dev differs from future production io.github.zzeehhqo59.yt. Android only permits an in-place update with matching application ID and compatible signing certificate plus version code. A new key cannot retroactively sign over arbitrary runner-generated debug certificates.

Recommended owner workflow:
1. Install JDK/keytool locally. Generate a dedicated YT release key with a strong password, e.g. keytool -genkeypair -v -keystore yt-release.jks -alias yt -keyalg RSA -keysize 4096 -validity 10000. Keep separate offline copies and store passwords securely.
2. Record the SHA-256 certificate fingerprint with keytool -list -v -keystore yt-release.jks -alias yt. Never share private key material.
3. Configure GitHub environment production-signing through GitHub UI, not chat: secrets YT_KEYSTORE_B64 (base64 of the keystore bytes), YT_STORE_PASSWORD, YT_KEY_ALIAS, YT_KEY_PASSWORD; environment variable YT_CERT_SHA256 (public fingerprint, 64 hex digits, optional colons). Protect environment with required approval if available, restrict deployment to main. Do not expose the encoded keystore in terminal history or logs.
4. After code review and merge to main, manually run Actions > Signed production APK. The workflow builds release, signs with apksigner in a temporary directory, verifies the pinned public certificate and APK alignment, uploads only verified APK and checksums. It does not publish a GitHub release.
5. Back up existing dev library first (if installed APK supports export); import into the new production ID. Development build data is not automatically migrated to production.
6. On each release, increment versionCode, test upgrade with same key, and verify database migration. Keep the signing identity for the lifetime of the app.

This increment adds the manual main-only workflow and documents configuration; no actual signing credentials have been created or configured. The workflow has not been executed. No production APK or signed update continuity is claimed.
