#!/usr/bin/env bash
set -euo pipefail
source "$(dirname "$0")/lib/common.sh"
[[ $# -gt 0 ]] || fail "Usage: $0 PATCHED_GOOGLE_APK [...]"
for apk in "$@"; do require_file "$apk"; done
jar="$BUILD_DIR/VerifyGmsRouting.jar"
"$KOTLINC" "$ROOT/scripts/kotlin/VerifyGmsRouting.kt" -cp "$MORPHE_API" -d "$jar"
"$JAVA" -Xmx1400m -cp "$jar:$MORPHE_API" VerifyGmsRoutingKt "$@"
