#!/usr/bin/env bash
set -euo pipefail
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
c++ -std=c++17 -Wall -Wextra -Werror -pthread -Iapp/src/main/cpp tests/test_inference_progress.cpp -o "$out/progress"
"$out/progress"
echo 'PASS: C++ atomic progress, bounds, cancellation and reset'
