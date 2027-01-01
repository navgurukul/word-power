#!/usr/bin/env bash
# Everything we check on an emulator: a walk through the main screens, then random taps.
# Usage: bash tools/emulator_check.sh <app.apk>
set -euo pipefail
cd "$(dirname "$0")/.."
python3 -I tools/device_walk.py "$1"
bash tools/device_smoke.sh "$1" org.navgurukul.wordpower 400
