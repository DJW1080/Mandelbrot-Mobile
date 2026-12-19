#!/usr/bin/env bash
# Run on Linux with JDK 17 and the Android SDK.
set -euo pipefail
cd "$(dirname "$0")"
if [[ -f .tools/env.sh ]]; then
    source .tools/env.sh
fi
mkdir -p build
"${CXX:-c++}" -std=c++17 -O3 -ffp-contract=off -Iapp/src/main/cpp \
    app/src/main/cpp/engine.cpp tests/engine_test.cpp -o build/engine_test
./build/engine_test
./gradlew testDebugUnitTest lintDebug assembleDebug assembleRelease
