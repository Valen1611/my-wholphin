#!/usr/bin/env bash
# Fork: builds, signs and publishes a release that the TVs install by themselves. See FORK_NOTES.md
#
#   ./release.sh --build-only   build and sign the APKs, publish nothing
#   ./release.sh                the same, then publish them on GitHub after asking
set -euo pipefail
cd "$(dirname "$0")"

REPO="Valen1611/my-wholphin"
CONFIG="${WHOLPHIN_RELEASE_CONFIG:-$HOME/.config/wholphin-release}"
KEYSTORE="$CONFIG/release.keystore"
KEY_ALIAS="wholphin"
FINGERPRINT="$CONFIG/certificate.sha256" # Written the first time, compared from then on
PRIVATE="$CONFIG/private.txt"            # One text per line that must never be published
OUT="build/release"

die() { echo "error: $*" >&2; exit 1; }

publish=true
case "${1:-}" in
    "") ;;
    --build-only) publish=false ;;
    *) die "usage: $0 [--build-only]" ;;
esac

[[ -f "$KEYSTORE" ]] || die "there is no signing key in $KEYSTORE (see FORK_NOTES.md)"
sdk="${ANDROID_HOME:-$HOME/Android/Sdk}"
tools="$(find "$sdk/build-tools" -mindepth 1 -maxdepth 1 -type d | sort -V | tail -1)"
[[ -x "$tools/apksigner" ]] || die "apksigner not found in $sdk"

commit="$(git rev-parse HEAD)"
version="$(git describe --tags --long --match 'v*')"
[[ "$version" =~ ^v[0-9]+\.[0-9]+\.[0-9]+-[0-9]+-g[0-9a-f]+$ ]] || die "unexpected version $version"
tag="fork-${version#v}"

if $publish; then
    [[ -z "$(git status --porcelain)" ]] || die "there are uncommitted changes"
    [[ "$(git branch --show-current)" == main ]] || die "releases are made from main"
    git fetch --quiet origin main
    [[ "$(git rev-parse origin/main)" == "$commit" ]] || die "main isn't the same as on GitHub: push or pull first"
    # An empty answer means there are no releases yet. Any other failure stops here.
    last="$(gh release list -R "$REPO" --exclude-drafts --exclude-pre-releases --limit 1 --json name --jq '.[].name')"
    if [[ -n "$last" ]]; then
        newest="$(printf '%s\n' "${last%-g*}" "${version%-g*}" | sort -V | tail -1)"
        [[ "${last%-g*}" != "${version%-g*}" && "$newest" == "${version%-g*}" ]] \
            || die "$version isn't newer than $last, so the TVs would ignore it"
    fi
fi

# Things that must not be public. The file names are shown, never the text itself.
if git grep -lE -e '-----BEGIN [A-Z ]*PRIVATE KEY-----' -e 'gh[pousr]_[A-Za-z0-9]{36}' -- . ':!release.sh'; then
    die "these files seem to have a private key or a token"
fi
if [[ -f "$PRIVATE" ]] && grep -q '[^[:space:]]' "$PRIVATE"; then
    if git grep -liF -f <(grep '[^[:space:]]' "$PRIVATE") -- .; then
        die "these files have a text listed in $PRIVATE"
    fi
fi

read -rsp "Password of the signing key: " KS_PASS; echo
export KS_PASS
keytool -list -keystore "$KEYSTORE" -alias "$KEY_ALIAS" -storepass:env KS_PASS >/dev/null \
    || die "wrong password, or the key isn't there"

echo "Building $version..."
rm -rf app/build/outputs/apk/default/release "$OUT"
# Gradle and the tests don't need the password
env -u KS_PASS -u CI ./gradlew --parallel --build-cache :app:testDefaultDebugUnitTest :app:assembleDefaultRelease

mkdir -p "$OUT"
apks=()
shopt -s extglob nullglob
sign() { # <ABI part of the built file's name> <published name>
    local built=(app/build/outputs/apk/default/release/Wholphin-default-release-"${version#v}"-+([0-9])"$1".apk)
    [[ ${#built[@]} -eq 1 && -f "${built[0]}" ]] || die "expected one APK for $2, got: ${built[*]:-none}"
    "$tools/apksigner" sign --ks "$KEYSTORE" --ks-key-alias "$KEY_ALIAS" --ks-pass env:KS_PASS \
        --v4-signing-enabled false --out "$OUT/$2" "${built[0]}"
    local cert
    cert="$("$tools/apksigner" verify --print-certs "$OUT/$2" | sed -n 's/.*certificate SHA-256 digest: //p' | sort -u)"
    [[ "$cert" =~ ^[0-9a-f]{64}$ ]] || die "couldn't read the signature of $2"
    [[ -f "$FINGERPRINT" ]] || echo "$cert" > "$FINGERPRINT"
    [[ "$cert" == "$(cat "$FINGERPRINT")" ]] || die "$2 is signed with another key: the TVs would reject it"
    apks+=("$OUT/$2")
}
# The names the app looks for (getDownloadUrl in UpdateChecker.kt)
sign "-armeabi-v7a" "Wholphin-armeabi-v7a.apk"
sign "-arm64-v8a" "Wholphin-arm64-v8a.apk"
sign "" "Wholphin.apk"
unset KS_PASS

code="$("$tools/aapt2" dump badging "$OUT/Wholphin.apk" | sed -n "s/^package:.* versionCode='\([0-9]*\)'.*/\1/p")"
echo; ls -lh "${apks[@]}"
echo "$version (version code $code)"

if ! $publish; then
    echo "Nothing was published."
    exit 0
fi

if [[ -n "$last" ]]; then
    last_code="$(gh release view -R "$REPO" --json body --jq '.body' | sed -n 's/^Version code: \([0-9]*\).*/\1/p')"
    [[ -z "$last_code" || "$code" -ge "$last_code" ]] \
        || die "version code $code is lower than $last_code, so Android would reject it. Run: git fetch upstream --tags"
fi

read -rp "Publish $version to every TV? [y/N] " answer
[[ "$answer" == [yY] ]] || die "nothing was published"
gh release create "$tag" "${apks[@]}" -R "$REPO" --target "$commit" --latest \
    --title "$version" --notes "Version code: $code"
