#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")/.."
python3 scripts/check_bundle.py
swift test
xcodebuild -project ActivityHuman.xcodeproj -scheme ActivityHuman -configuration Debug -destination 'generic/platform=iOS Simulator' CODE_SIGNING_ALLOWED=NO build
