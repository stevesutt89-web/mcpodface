#!/usr/bin/env bash
# Build the signed release APK on this PC and publish it as a GitHub Release of this repo. The APK is
# always named McPodface.apk, so .../releases/latest/download/McPodface.apk is one permanent download
# link to share. version.json goes beside it; installed copies read it to show the update card on
# Latest (data/update/UpdateChecker). The signing key never leaves this PC.
#
#   scripts/release.sh release-notes/1.0.0.md   # release notes file (Markdown) is required
#
# Before running: on main, bump versionCode/versionName in app/build.gradle.kts, write the notes, commit.
# The first line of the notes is what the update card shows.
set -euo pipefail

REPO="stevesutt89-web/mcpodface"
# SHA-256 of the release certificate. An APK signed with anything else can't update installed copies.
RELEASE_CERT_SHA256="786545680e2faf1220ad01a9f3ee16550f9b8057cc4ff0f23ceb8669c7cc993e"
APK_URL="https://github.com/$REPO/releases/latest/download/McPodface.apk"

NOTES="${1:?usage: scripts/release.sh <release-notes.md>}"
[ -f "$NOTES" ] || { echo "No notes file: $NOTES" >&2; exit 1; }

cd "$(dirname "$0")/.."
export JAVA_HOME="${JAVA_HOME:-/c/Program Files/Android/Android Studio/jbr}"

[ "$(git branch --show-current)" = "main" ] || { echo "Release from main (git checkout main)." >&2; exit 1; }
if [ -n "$(git status --porcelain --untracked-files=no)" ]; then
  echo "Working tree not clean: commit the version bump and notes first." >&2; exit 1
fi

VERSION_NAME=$(sed -n 's/^ *versionName = "\(.*\)"/\1/p' app/build.gradle.kts | head -1)
VERSION_CODE=$(sed -n 's/^ *versionCode = \([0-9]*\)/\1/p' app/build.gradle.kts | head -1)
TAG="v$VERSION_NAME"
echo "Releasing McPodface $VERSION_NAME (versionCode $VERSION_CODE) as $TAG"

if gh release view "$TAG" -R "$REPO" >/dev/null 2>&1; then
  echo "$TAG already exists: bump the version." >&2; exit 1
fi

./gradlew :app:testDebugUnitTest :app:assembleRelease -q

OUT=app/build/outputs/apk/release
APK="$OUT/McPodface.apk"
cp "$OUT/app-release.apk" "$APK"

# Refuse to publish an APK that isn't signed with the release key.
APKSIGNER=$(ls -d "$LOCALAPPDATA"/Android/Sdk/build-tools/*/ | sort -V | tail -1)apksigner.bat
"$APKSIGNER" verify --print-certs "$APK" | grep -q "SHA-256 digest: $RELEASE_CERT_SHA256" \
  || { echo "APK is not signed with the release key." >&2; exit 1; }

# What installed copies read to offer the update.
python - "$VERSION_CODE" "$VERSION_NAME" "$APK_URL" "$NOTES" "$OUT/version.json" <<'EOF'
import json, sys
code, name, url, notes_path, out = sys.argv[1:]
lines = [l.strip().lstrip("#-* ").replace("**", "") for l in open(notes_path, encoding="utf-8")]
summary = next((l for l in lines if l), "")
json.dump({"versionCode": int(code), "versionName": name, "apkUrl": url, "notes": summary},
          open(out, "w", encoding="utf-8"), ensure_ascii=False, indent=2)
EOF

if git rev-parse -q --verify "refs/tags/$TAG" >/dev/null; then
  echo "Tag $TAG already exists locally; publishing it."
else
  git tag -a "$TAG" -m "McPodface $VERSION_NAME"   # needs git user.name/user.email
fi
git push origin main "$TAG"

gh release create "$TAG" "$APK" "$OUT/version.json" -R "$REPO" --title "McPodface $VERSION_NAME" --notes-file "$NOTES"

echo
echo "Published. Share this link (it always gets the newest version):"
echo "  $APK_URL"
