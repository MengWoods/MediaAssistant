#!/usr/bin/env bash
# Publish only locally signed builds of the current, pushed source.
set -euo pipefail
cd "$(dirname "$0")"
sdk="${ANDROID_HOME:?Set ANDROID_HOME}/build-tools/36.0.0"
key="$HOME/.android/mediaassistant-update.jks"
fingerprint=b7d09b1b0ecd8ff636aff62466e229409684b0d4f33112d751aae867a1927a60
[[ -f "$key" ]] || { echo "Missing original update keystore" >&2; exit 1; }
[[ -z "$(git status --porcelain)" ]] || { echo "Commit changes first" >&2; exit 1; }
git fetch origin main
[[ "$(git rev-parse HEAD)" == "$(git rev-parse origin/main)" ]] || exit 1
for test in fixtures/*.cjs; do node "$test"; done
"${GRADLE_BIN:-./gradlew}" :app:testDebugUnitTest :app:assembleRelease
mkdir -p dist
apk=dist/MediaAssistant.apk
"$sdk/apksigner" sign --ks "$key" --ks-key-alias androiddebugkey --ks-pass pass:android \
  --key-pass pass:android --out "$apk" app/build/outputs/apk/release/app-release-unsigned.apk
certs=$("$sdk/apksigner" verify --print-certs "$apk")
grep -Fxq "Signer #1 certificate SHA-256 digest: $fingerprint" <<< "$certs" || exit 1
info=$("$sdk/aapt2" dump badging "$apk")
grep -q "^package: name='com.mediaassistant.app' " <<< "$info" || exit 1
code=$(sed -n "s/^package: .*versionCode='\([0-9]*\)'.*/\1/p" <<< "$info")
[[ "$code" =~ ^[0-9]+$ ]] || exit 1
set --
remote=$(git ls-remote origin refs/heads/download)
if [[ -n "$remote" ]]; then
  git fetch origin refs/heads/download
  previous=$(git rev-parse FETCH_HEAD)
  old=$(git show "$previous:versionCode")
  [[ "$old" =~ ^[0-9]+$ && "$code" -gt "$old" ]] || { echo "Increase versionCode" >&2; exit 1; }
  set -- -p "$previous"
fi
tree=$(printf '100644 blob %s\tMediaAssistant.apk\n100644 blob %s\tversionCode\n' \
  "$(git hash-object -w "$apk")" "$(echo "$code" | git hash-object -w --stdin)" | git mktree)
commit=$(git commit-tree "$tree" "$@" -m "Android build $code from $(git rev-parse HEAD)")
git push origin "$commit:refs/heads/download"
[[ "$(git ls-remote origin refs/heads/download | cut -f1)" == "$commit" ]]
echo "https://raw.githubusercontent.com/MengWoods/MediaAssistant/download/MediaAssistant.apk"
