#!/bin/bash
# Run on a disposable hosted Mac. Only the newly created simulator is used.
set -euo pipefail
app="$1"
scratch="$(mktemp -d)"
xcrun swiftc "$(dirname "$0")/Tests/CheckFrame.swift" -o "$scratch/check-frame"
bundle=$(/usr/libexec/PlistBuddy -c 'Print :CFBundleIdentifier' "$app/Info.plist")
runtime=$(xcrun simctl list runtimes available -j | python3 -c '
import json, sys
items = [r for r in json.load(sys.stdin)["runtimes"] if ".iOS-" in r["identifier"] and r["isAvailable"] and int(r["version"].split(".")[0]) >= 26]
print(max(items, key=lambda r: list(map(int, r["version"].split("."))))["identifier"])')
echo "Using $runtime"
device=$(xcrun simctl create BanXiaoYu-Preview com.apple.CoreSimulator.SimDeviceType.iPhone-16-Pro "$runtime")
trap 'xcrun simctl delete "$device" || true' EXIT
xcrun simctl bootstatus "$device" -b
xcrun simctl install "$device" "$app"
mkdir -p previews
capture() {
  local name="$1" tab="$2" night="$3"
  local result pid
  result=$(SIMCTL_CHILD_BXY_PREVIEW_TAB="$tab" xcrun simctl launch --terminate-running-process "$device" "$bundle" -AppleLanguages '(zh-Hans)' -AppleLocale zh_CN -night "$night")
  echo "$result"
  pid=$(echo "$result" | awk 'END{print $NF}')
  local deadline=$((SECONDS + 150)) stable=0
  while (( SECONDS < deadline )); do
    sleep 3
    kill -0 "$pid"
    xcrun simctl io "$device" screenshot "$scratch/$name.png"
    if "$scratch/check-frame" "$scratch/$name.png" "$tab" "$night"; then
      stable=$((stable + 1))
      if (( stable >= 2 )); then
        cp "$scratch/$name.png" "previews/$name.png"
        echo "Verified $name"
        return 0
      fi
    else
      stable=0
    fi
  done
  echo "::error::Timed out waiting for $name to render"
  return 1
}
capture today 0 NO
capture night 0 YES
capture roster 1 NO
capture alarms 2 NO
capture hours 3 NO
capture settings 4 NO
