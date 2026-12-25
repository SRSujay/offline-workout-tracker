#!/usr/bin/env bash
# Build the signed release APK and install it on the phone connected over USB (USB debugging on).
# Release, not debug: a debug APK is debuggable, which lets anyone with adb access read the database.
set -euo pipefail
cd "$(dirname "$0")/.."
source scripts/env.sh
./gradlew assembleRelease
APK=app/build/outputs/apk/release/app-release.apk
if ! out=$(adb install -r "$APK" 2>&1); then
  echo "$out"
  if grep -q "INSTALL_FAILED_UPDATE_INCOMPATIBLE" <<<"$out"; then
    cat <<'MSG'

The app on the phone was signed with a different key (probably a debug build from Android Studio).
Do NOT uninstall it blindly: that deletes every logged workout.
First open the app, go to More -> Export backup, save the JSON somewhere safe,
then uninstall, re-run this script, and use More -> Restore from backup.
MSG
  fi
  exit 1
fi
echo "$out"
echo "Installed. Open 'Workouts' on your phone."
