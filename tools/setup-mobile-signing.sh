#!/data/data/com.termux/files/usr/bin/bash
# YT owner-only setup. No signing material is written to the repository.
set -euo pipefail
umask 077
repo='zzeehhqo59-png/YT'
dir="$HOME/yt-signing"
key="$dir/yt-release.jks"
alias_name=yt
export LC_ALL=C
unset YT_SETUP_PASSWORD || true
trap 'unset YT_SETUP_PASSWORD confirmation' EXIT

echo 'YT signing setup (Android / Termux)'
pkg update -y
pkg install -y openjdk-17 gh coreutils

export GH_BROWSER=termux-open-url
if ! gh auth status --hostname github.com >/dev/null 2>&1; then
    gh auth login --hostname github.com --web --git-protocol https
fi
if [[ "$(gh api "repos/$repo" --jq '.permissions.admin')" != true ]]; then
    echo 'STOP: Sign in as the repository owner/admin.' >&2
    exit 1
fi

# Detect environment-level overrides rather than silently overwriting them.
environments="$(gh api "repos/$repo/environments" --paginate --jq '.environments[].name')"
if grep -Fxq 'production-signing' <<< "$environments"; then
    env_secrets="$(gh secret list --repo "$repo" --env production-signing --json name --jq '.[].name')"
    env_vars="$(gh variable list --repo "$repo" --env production-signing --json name --jq '.[].name')"
    if grep -Eq '^YT_(KEYSTORE_B64|STORE_PASSWORD|KEY_ALIAS|KEY_PASSWORD|CERT_SHA256)$' <<< "$env_secrets"$'\n'"$env_vars"; then
        echo 'STOP: Existing production-signing environment credentials detected. Do not replace them.' >&2
        exit 1
    fi
fi

existing="$(gh variable list --repo "$repo" --json name,value --jq '.[] | select(.name == "YT_CERT_SHA256") | .value')"
secrets="$(gh secret list --repo "$repo" --json name --jq '.[].name')"
if [[ -z "$existing" ]] && grep -Eq '^YT_(KEYSTORE_B64|STORE_PASSWORD|KEY_ALIAS|KEY_PASSWORD)$' <<< "$secrets"; then
    echo 'STOP: Existing signing secrets without a pinned certificate. Do not replace them.' >&2
    exit 1
fi
if [[ -n "$existing" && ! -f "$key" ]]; then
    echo 'STOP: A signing certificate already exists. Restore the original keystore; do not generate a new one.' >&2
    exit 1
fi
mkdir -p "$dir"
chmod 700 "$dir"

if [[ -f "$key" ]]; then
    echo 'Existing local key found. Enter its original password.'
    read -rs -p 'Keystore password: ' YT_SETUP_PASSWORD
    printf '\n'
else
    echo 'Choose a strong password (at least 12 printable ASCII characters). Save it privately.'
    read -rs -p 'New password: ' YT_SETUP_PASSWORD
    printf '\n'
    read -rs -p 'Repeat password: ' confirmation
    printf '\n'
    if [[ "$YT_SETUP_PASSWORD" != "$confirmation" || ${#YT_SETUP_PASSWORD} -lt 12 || ! "$YT_SETUP_PASSWORD" =~ ^[[:print:]]+$ ]]; then
        echo 'STOP: Passwords differ or password does not meet requirements.' >&2
        exit 1
    fi
    unset confirmation
    export YT_SETUP_PASSWORD
    keytool -genkeypair -keystore "$key" -storetype PKCS12 \
      -storepass:env YT_SETUP_PASSWORD -alias "$alias_name" \
      -keyalg RSA -keysize 4096 -validity 10000 -dname 'CN=YT'
fi
export YT_SETUP_PASSWORD
chmod 600 "$key"
fingerprint="$(keytool -exportcert -keystore "$key" -storetype PKCS12 -alias "$alias_name" -storepass:env YT_SETUP_PASSWORD | sha256sum | cut -d ' ' -f1)"
[[ "$fingerprint" =~ ^[0-9a-f]{64}$ ]]
if [[ -n "$existing" ]]; then
    normalized="$(printf '%s' "$existing" | tr -d ':[:space:]' | tr '[:upper:]' '[:lower:]')"
    if [[ "$normalized" != "$fingerprint" ]]; then
        echo 'STOP: Certificate mismatch. Keep the original signing key.' >&2
        exit 1
    fi
fi

# Create an encrypted-keystore backup outside the Termux app sandbox.
if [[ ! -d "$HOME/storage/downloads" ]]; then
    termux-setup-storage
    read -r -p 'Allow file access on Android, then press Enter: ' ignored
fi
backup="$HOME/storage/downloads/YT-signing-backup.jks"
if [[ ! -d "$HOME/storage/downloads" ]]; then
    echo 'STOP: Downloads unavailable. Grant storage permission and rerun.' >&2
    exit 1
fi
if [[ -e "$backup" ]]; then
    if ! cmp -s "$key" "$backup"; then
        echo 'STOP: A different backup already exists. Do not overwrite it.' >&2
        exit 1
    fi
else
    cp -- "$key" "$backup"
    cmp -s "$key" "$backup"
fi

# Pin the public certificate first; reruns can only continue with this same key.
gh variable set YT_CERT_SHA256 --repo "$repo" --body "$fingerprint"
base64 -w0 "$key" | gh secret set YT_KEYSTORE_B64 --repo "$repo"
printf '%s' "$YT_SETUP_PASSWORD" | gh secret set YT_STORE_PASSWORD --repo "$repo"
printf '%s' "$YT_SETUP_PASSWORD" | gh secret set YT_KEY_PASSWORD --repo "$repo"
printf '%s' "$alias_name" | gh secret set YT_KEY_ALIAS --repo "$repo"
unset YT_SETUP_PASSWORD

echo 'YT_SIGNING_READY'
echo "Certificate SHA-256 (public): $fingerprint"
echo 'Backup: Downloads/YT-signing-backup.jks'
echo 'Keep the backup and password separately, and make a second secure copy.'
echo 'Do not share the keystore, password, or GitHub token.'
