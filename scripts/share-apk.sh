#!/usr/bin/env bash
# Build the signed release APK, copy it to dist/, and serve it over the local Wi-Fi so the phone
# can download and install it without a cable or any cloud service. Ctrl-C to stop serving.
set -euo pipefail
cd "$(dirname "$0")/.."
source scripts/env.sh
./gradlew assembleRelease -q
VERSION=$(grep -E 'versionName = ' app/build.gradle.kts | sed -E 's/.*"([^"]+)".*/\1/')
mkdir -p dist
cp app/build/outputs/apk/release/app-release.apk "dist/Workouts-$VERSION.apk"
IP=$(ipconfig getifaddr en0 || ipconfig getifaddr en1)
echo
echo "On your phone (same Wi-Fi), open:  http://$IP:8080/Workouts-$VERSION.apk"
ls dist/*.json >/dev/null 2>&1 && echo "Backup/import JSON in dist/:         http://$IP:8080/$(ls dist/*.json | head -1 | xargs basename)"
echo "Press Ctrl-C here when the download has finished."
echo
cd dist && python3 -m http.server 8080 --bind 0.0.0.0
