#pragma once
#include <algorithm>
namespace niko {
constexpr int inference_context(int prompt_tokens,int max_tokens) {
    // Leave space for the final token; never shrink the existing 2048 ceiling.
    const int need=prompt_tokens+std::clamp(max_tokens,1,1900)+1;
    return need<=256?256:need<=512?512:need<=1024?1024:2048;
}
static_assert(inference_context(159,1)==256);
static_assert(inference_context(255,1)==512);
static_assert(inference_context(480,32)==1024);
static_assert(inference_context(1024,1900)==2048);
}
