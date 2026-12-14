#!/usr/bin/env bash
# Sign a built APK with the private local app key. Keep it outside the project.
set -euo pipefail
cd "$(dirname "$0")/.."
: "${ANDROID_HOME:?Set ANDROID_HOME to your Android SDK directory}"
apk=app/build/outputs/apk/release/app-release-unsigned.apk
test -f "$apk" || { echo 'Run ./gradlew assembleRelease first.' >&2; exit 1; }
home="${CIGLOG_KEY_DIR:-$HOME/.local/share/ciglog/signing}"
out="CigLog.apk"
(
  umask 077
  mkdir -p "$home"
  if [[ ! -f "$home/release.p12" && ! -f "$home/password" ]]; then
    openssl rand -base64 36 > "$home/password"
    keytool -genkeypair -keyalg RSA -keysize 3072 -validity 12000 -storetype PKCS12 \
      -alias ciglog -dname "CN=CigLog" -keystore "$home/release.p12" \
      -storepass:file "$home/password" -keypass:file "$home/password"
  fi
)
signer="$ANDROID_HOME/build-tools/35.0.0/apksigner"
"$signer" sign --ks "$home/release.p12" --ks-pass "file:$home/password" \
  --ks-key-alias ciglog --v4-signing-enabled false --out "$out" "$apk"
"$signer" verify --verbose "$out"
