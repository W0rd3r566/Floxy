#!/usr/bin/env bash
set -euo pipefail

version_name=$(sed -n 's/^versionName=//p' version.properties)
version_code=$(sed -n 's/^versionCode=//p' version.properties)
[[ "$version_name" =~ ^(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)$ ]]
[[ "$version_code" =~ ^[1-9][0-9]*$ ]]
tag="v$version_name"
cert="${FLOXY_EXPECTED_CERT,,}"
[[ "$cert" =~ ^[0-9a-f]{64}$ ]]
apksigner="$ANDROID_HOME/build-tools/36.0.0/apksigner"
aapt2="$ANDROID_HOME/build-tools/36.0.0/aapt2"

latest=$(gh release list --repo "$GITHUB_REPOSITORY" --exclude-drafts --exclude-pre-releases \
    --limit 1 --json tagName --jq '.[0].tagName // empty')
if [[ -n "$latest" ]]; then
    previous=$(gh release download "$latest" --repo "$GITHUB_REPOSITORY" --pattern update.json --output -)
    if ! jq -e --arg cert "$cert" --argjson code "$version_code" \
            '.certificateSha256 == $cert and (.versionCode | type == "number") and .versionCode < $code' \
            <<< "$previous" >/dev/null; then
        printf 'Ключ подписи должен совпадать, а versionCode должен увеличиться.\n' >&2
        exit 1
    fi
    newest=$(printf '%s\n' "${latest#v}" "$version_name" | sort -V | tail -n1)
    [[ "$newest" == "$version_name" && "$latest" != "$tag" ]]
fi

bundle=$(mktemp -d)
trap 'rm -rf "$bundle"' EXIT
assets=()
for abi in arm64-v8a armeabi-v7a x86_64 x86 universal; do
    file="app/build/outputs/apk/release/app-$abi-release.apk"
    certificate=$("$apksigner" verify --print-certs "$file" | sed -n 's/^Signer #1 certificate SHA-256 digest: //p')
    [[ "$certificate" == "$cert" ]]
    badging=$("$aapt2" dump badging "$file")
    grep -Fq "name='dev.floxy.android' versionCode='$version_code' versionName='$version_name'" <<< "$badging"
    output="Floxy-$tag-$abi.apk"
    cp "$file" "$bundle/$output"
    assets+=("$bundle/$output")
done
jq -n --arg tag "$tag" --arg cert "$cert" --argjson code "$version_code" \
    '{tag: $tag, versionCode: $code, certificateSha256: $cert}' > "$bundle/update.json"

gh release create "$tag" "${assets[@]}" "$bundle/update.json" --repo "$GITHUB_REPOSITORY" \
    --target "$GITHUB_SHA" --title "Floxy $version_name" --generate-notes --latest
