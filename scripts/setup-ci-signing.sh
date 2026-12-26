#!/usr/bin/env bash
set -euo pipefail
umask 077

# Never store the private signing key or password inside the public repository.
REPO="${1:-Asido-21/daily-routine-android}"
KEY_DIR="${HOME}/.local/share/daily-routine-android"
KEYSTORE="${KEY_DIR}/routine-signing.p12"
PASSWORD_FILE="${KEY_DIR}/signing-password.txt"

command -v gh >/dev/null || { echo "Install GitHub CLI first."; exit 1; }
command -v keytool >/dev/null || { echo "Install a Java JDK with keytool first."; exit 1; }
command -v openssl >/dev/null || { echo "OpenSSL is needed to generate the password."; exit 1; }
gh auth status --hostname github.com --active
gh repo view "$REPO" --json nameWithOwner --jq .nameWithOwner

mkdir -p "$KEY_DIR"
chmod 700 "$KEY_DIR"

if [[ -e "$KEYSTORE" && ! -f "$PASSWORD_FILE" ]] || [[ ! -e "$KEYSTORE" && -e "$PASSWORD_FILE" ]]; then
    echo "Signing material is incomplete. Restore both files from your backup before proceeding."
    exit 1
fi

if [[ ! -e "$KEYSTORE" ]]; then
    openssl rand -hex 24 > "$PASSWORD_FILE"
    keytool -genkeypair -alias daily-routine -keyalg RSA -keysize 3072 -validity 36500 \
      -dname "CN=Daily Routine,O=Personal" -storetype PKCS12 -keystore "$KEYSTORE" \
      -storepass:file "$PASSWORD_FILE" -keypass:file "$PASSWORD_FILE"
fi

keytool -list -alias daily-routine -storetype PKCS12 -keystore "$KEYSTORE" \
  -storepass:file "$PASSWORD_FILE" >/dev/null
base64 < "$KEYSTORE" | tr -d '\r\n' | gh secret set ROUTINE_SIGNING_STORE --repo "$REPO"
tr -d '\r\n' < "$PASSWORD_FILE" | gh secret set ROUTINE_SIGNING_PASSWORD --repo "$REPO"
echo "Signing setup complete for $REPO."
echo "Keep a private, secure backup of both files under $KEY_DIR."
echo "Never commit, upload publicly, or replace these files between updates."
