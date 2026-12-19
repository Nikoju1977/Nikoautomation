#!/usr/bin/env bash
# Host contract tests ONLY. Never put the fixture library in an APK.
set -euo pipefail
if [[ $# != 2 ]]; then
  echo "Usage: $0 PINNED_WAN_SOURCE JDK_HOME" >&2
  exit 2
fi
upstream="$(realpath "$1")"
jdk="$(realpath "$2")"
test "$(git -C "$upstream" rev-parse HEAD)" = e31a86ce9110b11a98bd5990c329093244c2d1e3
test -z "$(git -C "$upstream" status --porcelain --untracked-files=all)"
root="$(cd "$(dirname "${BASH_SOURCE[0]}")/../../.." && pwd)"
native="$root/experiments/video_ai/native"
tests="$root/experiments/video_ai/tests"
src="$root/app/src/main/java/fr/studioniko/automation"
tmp="$(mktemp -d)"
trap 'rm -rf -- "$tmp"' EXIT
common=(-std=c++17 -Wall -Wextra -Werror -pthread "-I$upstream/include" "-I$native")
c++ "${common[@]}" "$native/wan_job.cpp" "$tests/wan_native_test.cpp" -o "$tmp/native_test"
"$tmp/native_test"
c++ "${common[@]}" -shared -fPIC -DWAN_FIXTURE_ONLY "-I$jdk/include" "-I$jdk/include/linux" \
    "$native/wan_job.cpp" "$native/wan_jni.cpp" "$tests/wan_native_test.cpp" -o "$tmp/libniko_wan.so"
mkdir "$tmp/classes"
"$jdk/bin/javac" --release 17 -d "$tmp/classes" \
    "$src/AiResourceLease.java" "$src/ResourcePolicy.java" "$src/WanNativeBridge.java" \
    "$src/WanModelPack.java" "$src/WanGeneration.java" "$tests/WanAdmissionTest.java" "$tests/WanJniTest.java"
"$jdk/bin/java" -Djava.library.path="$tmp" -cp "$tmp/classes" fr.studioniko.automation.WanAdmissionTest
"$jdk/bin/java" -Djava.library.path="$tmp" -cp "$tmp/classes" fr.studioniko.automation.WanJniTest
