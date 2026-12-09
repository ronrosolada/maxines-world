#!/usr/bin/env bash
# Fail-closed connected-test gate for Maxine's World.
#
# reactivecircus/android-emulator-runner executes every line of its `script:`
# input in a separate `sh -c` process. Shell variables therefore do not survive
# between lines, so the old multi-line block always exited 0 even when Gradle
# reported BUILD FAILED and the release smoke failed. Keep the whole gate in
# this one script and invoke it as a single workflow line.
#
# Both stages always run (--continue / smoke after a failed module); the script
# exits non-zero if either stage failed. CI_MODULES is an escape hatch for a
# focused local re-run; CI runs the default full module list.
set -u

WM_SIZE="${WM_SIZE:-1600x2560}"
WM_DENSITY="${WM_DENSITY:-240}"
read -r -a modules <<< "${CI_MODULES:-:core-database:connectedDebugAndroidTest :app:connectedDebugAndroidTest :feature-auth:connectedDebugAndroidTest :feature-child-home:connectedDebugAndroidTest :feature-rewards:connectedDebugAndroidTest :feature-lesson-player:connectedDebugAndroidTest}"

# The display size must be the emulator's physical LCD (-skin in
# emulator-options), not a `wm size` override: the override is dropped when an
# activity rotates, which collapses the rest of the suite onto the AVD's tiny
# default display. Fail loudly instead of silently testing the wrong viewport.
size_line=$(adb shell wm size | tr -d '\r' | head -n 1)
if [ "${size_line}" != "Physical size: ${WM_SIZE}" ]; then
  echo "ci-connected: emulator display is '${size_line}', expected 'Physical size: ${WM_SIZE}'"
  echo "ci-connected: launch the AVD with -skin ${WM_SIZE}; a wm size override is lost on rotation"
  exit 1
fi
set_and_verify_density() {
  local stage="$1" actual
  if ! adb shell wm density "${WM_DENSITY}"; then
    echo "ci-connected: ${stage}: could not set density override to ${WM_DENSITY} dpi"
    return 1
  fi
  if ! actual=$(adb shell wm density) ||
     ! grep -Fxq "Override density: ${WM_DENSITY}" <<< "${actual//$'\r'/}"; then
    echo "ci-connected: ${stage}: emulator density override is not ${WM_DENSITY} dpi"
    printf '%s\n' "${actual}"
    return 1
  fi
  echo "ci-connected: ${stage}: Override density: ${WM_DENSITY}"
}
set_and_verify_density instrumentation || exit 1

python3 tools/connected_test_receipts.py clean "${modules[@]}" || exit 1

gradle_status=0
./gradlew "${modules[@]}" \
  --continue --stacktrace --no-daemon --max-workers=1 || gradle_status=$?
receipts_status=0
python3 tools/connected_test_receipts.py verify "${modules[@]}" || receipts_status=$?

smoke_status=0
if adb install -r app/build/outputs/apk/releaseSmoke/app-releaseSmoke.apk &&
   set_and_verify_density release-smoke; then
  # Instrumentation can reset the override; smoke also checks it at each receipt.
  SMOKE_EXPECT_DENSITY="${WM_DENSITY}" python3 tools/release_smoke.py || smoke_status=$?
else
  smoke_status=$?
fi

if [ "${gradle_status}" -ne 0 ] || [ "${receipts_status}" -ne 0 ] || [ "${smoke_status}" -ne 0 ]; then
  echo "ci-connected: FAIL (gradle=${gradle_status} receipts=${receipts_status} smoke=${smoke_status})"
  exit 1
fi

echo "ci-connected: PASS"
