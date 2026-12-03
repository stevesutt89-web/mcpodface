#!/usr/bin/env bash
# Builds the signed release APK on this machine and, with --publish, tags it and publishes it as a
# GitHub Release (which Obtainium picks up). The signing key never leaves this PC.
#
#   scripts/release.sh            # test, build, verify the signature: nothing leaves the machine
#   scripts/release.sh --publish  # ...then tag vX.Y.Z, push main and the tag, create the GitHub Release
#
# The version comes from versionName in app/build.gradle.kts. Bump versionCode and versionName first.
set -euo pipefail
cd "$(dirname "$0")/.."

publish=false
[[ "${1:-}" == "--publish" ]] && publish=true

export JAVA_HOME="${JAVA_HOME:-/c/Program Files/Android/Android Studio/jbr}"
version=$(sed -n 's/^ *versionName = "\(.*\)"/\1/p' app/build.gradle.kts | head -1)
code=$(sed -n 's/^ *versionCode = \([0-9]*\)/\1/p' app/build.gradle.kts | head -1)
tag="v$version"
apk="app/build/outputs/apk/release/McPodface-$version.apk"
echo "McPodface $version (versionCode $code)"

if $publish; then
    [[ "$(git branch --show-current)" == "main" ]] || { echo "Publish from main (git checkout main)."; exit 1; }
    [[ -z "$(git status --porcelain --untracked-files=no)" ]] || { echo "Commit your changes first."; exit 1; }
    if git rev-parse -q --verify "refs/tags/$tag" >/dev/null || git ls-remote --exit-code --tags origin "$tag" >/dev/null; then
        echo "$tag already exists: bump versionName (and versionCode) in app/build.gradle.kts."
        exit 1
    fi
fi

./gradlew :app:testDebugUnitTest :app:assembleRelease

sdk="${ANDROID_HOME:-${LOCALAPPDATA:-$HOME/AppData/Local}/Android/Sdk}"
apksigner=$(ls -d "$sdk"/build-tools/*/ | sort -V | tail -1)apksigner
[[ -f "$apksigner" ]] || apksigner="$apksigner.bat"
cp app/build/outputs/apk/release/app-release.apk "$apk"
"$apksigner" verify --print-certs "$apk" | grep -m1 "SHA-256"
echo "Built $apk"

if $publish; then
    git tag -a "$tag" -m "McPodface $version"
    git push origin main "$tag"
    gh release create "$tag" "$apk" --title "McPodface $version" --generate-notes
    echo "Published: Obtainium will offer $tag as an update."
fi
