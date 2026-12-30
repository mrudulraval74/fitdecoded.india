#!/usr/bin/env bash
# Used by .github/workflows/release-aab.yml: turns the three GitHub secrets back into the
# gitignored files that app/build.gradle.kts reads. Never prints their contents.
set -euo pipefail
umask 077
cd "$(dirname "$0")/.."

for name in KEYSTORE_BASE64 KEYSTORE_PROPERTIES LOCAL_PROPERTIES; do
  if [ -z "${!name:-}" ]; then
    echo "::error::The GitHub secret $name is missing. Run scripts/phone-build-setup.ps1 on the laptop once."
    exit 1
  fi
done

printf '%s' "$KEYSTORE_BASE64" | tr -d '\r\n ' | base64 -d > ci-upload.jks || {
  echo "::error::KEYSTORE_BASE64 is not valid. Copy it again with scripts/phone-build-setup.ps1."; exit 1; }

# The laptop's keystore path means nothing here, so point storeFile at the file above.
{ printf '%s\n' "$KEYSTORE_PROPERTIES" | tr -d '\r' | grep -vE '^[[:space:]]*storeFile[[:space:]]*[=:]' || true
  echo "storeFile=ci-upload.jks"; } > keystore.properties
# The laptop's SDK path and the personal Gemini key never belong in this build.
{ printf '%s\n' "$LOCAL_PROPERTIES" | tr -d '\r' | grep -vE '^[[:space:]]*(sdk\.dir|gemini\.api\.key)[[:space:]]*[=:]' || true; } > local.properties

# Without these the build still succeeds, but gives an unsigned AAB or an app with no sign-in.
for key in storePassword keyAlias keyPassword; do
  grep -qE "^[[:space:]]*$key[[:space:]]*[=:][[:space:]]*[^[:space:]]" keystore.properties || {
    echo "::error::KEYSTORE_PROPERTIES has no $key."; exit 1; }
done
for key in supabase.url supabase.key; do
  grep -qE "^[[:space:]]*${key/./\\.}[[:space:]]*[=:][[:space:]]*[^[:space:]]" local.properties || {
    echo "::error::LOCAL_PROPERTIES has no $key."; exit 1; }
done
echo "Signing files are ready."
