#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")"
output="$(mktemp -d)"
xcodebuild -version
xcrun swiftc BanXiaoYu/Roster.swift BanXiaoYu/Attendance.swift BanXiaoYu/Reports.swift Tests/main.swift -o "$output/tests"
TZ=Asia/Shanghai "$output/tests"
TZ=America/New_York "$output/tests"
xcodebuild -scheme BanXiaoYu -project BanXiaoYu.xcodeproj -configuration Debug \
  -sdk iphonesimulator -destination 'generic/platform=iOS Simulator' \
  -derivedDataPath "$output/build" CODE_SIGNING_ALLOWED=NO build
app="$output/build/Build/Products/Debug-iphonesimulator/BanXiaoYu.app"
test -x "$app/BanXiaoYu"
if [[ -n "${GITHUB_OUTPUT:-}" ]]; then
  echo "app=$app" >> "$GITHUB_OUTPUT"
fi
printf 'Simulator app: %s\n' "$app"
