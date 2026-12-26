#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
if [ $# -lt 1 ]; then
  echo "用法: ./test.sh <chart.json>" >&2
  exit 2
fi
CHART="$1"
rm -rf build/core-test
mkdir -p build/core-test
javac --release 8 -encoding UTF-8 -d build/core-test \
  src/com/rpeautoclicker/Json.java \
  src/com/rpeautoclicker/Chart.java \
  src/com/rpeautoclicker/ChartParser.java \
  src/com/rpeautoclicker/PlaybackPlan.java \
  tools/CoreTest.java
java -cp build/core-test com.rpeautoclicker.CoreTest "$CHART"
