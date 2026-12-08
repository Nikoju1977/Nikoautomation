#!/usr/bin/env bash
set -euo pipefail
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
c++ -std=c++17 -Wall -Wextra -Werror -pthread -Iapp/src/main/cpp tests/test_inference_progress.cpp -o "$out/progress"
"$out/progress"
echo 'PASS: C++ atomic progress, bounds, cancellation and reset'

# Exercise every valid prompt length and requested output budget on the host.
cat > "$out/context.cpp" <<'CPP'
#include "inference_budget.h"
#include <cassert>
int main() {
    for(int p=1;p<=1024;++p) for(int o=1;o<=1900;++o) {
        const int c=niko::inference_context(p,o);
        assert(c==256||c==512||c==1024||c==2048);
        assert(c>p+1);
        assert(c>=std::min(2048,p+o+1));
        if(c>256) assert(c/2<p+o+1);
        if(o>=1900) assert(c==2048 || p+o+1<=1024);
    }
    assert(niko::inference_context(159,1)==256);
    assert(niko::inference_context(255,1)==512);
    assert(niko::inference_context(511,1)==1024);
    assert(niko::inference_context(1023,1)==2048);
}
CPP
c++ -std=c++17 -Wall -Wextra -Werror -Iapp/src/main/cpp "$out/context.cpp" -o "$out/context"
"$out/context"
echo 'PASS: 1945600 valid inference context budget combinations'
