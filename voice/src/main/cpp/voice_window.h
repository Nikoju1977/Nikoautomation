#pragma once
#include <algorithm>
#include <cstddef>
#include <cstdint>

namespace niko_voice {
constexpr int MIN_SAMPLES = 1600;
constexpr int SHORT_LIMIT = 960000;
constexpr int LONG_WINDOW = 160000;
constexpr int TOTAL_LIMIT = 9600000;

// 10 s windows for long recordings, preserving the established short path.
// Move a short final tail into its own valid window, on the 10 ms sample grid.
inline int next_window(int total, int offset) {
    if (total < MIN_SAMPLES || total > TOTAL_LIMIT || offset < 0 || offset >= total || offset % 160 != 0) return 0;
    const int remaining = total - offset;
    if (remaining < MIN_SAMPLES) return 0;
    const int limit = total > SHORT_LIMIT ? LONG_WINDOW : SHORT_LIMIT;
    if (remaining <= limit) return remaining;
    return remaining - limit < MIN_SAMPLES ? limit - MIN_SAMPLES : limit;
}

// Do not use a threshold or voice activity heuristic: only exact digital zero.
// Nonzero quiet speech must still reach Whisper. Finite/range checks are separate.
inline bool digital_silence(const float * samples, std::size_t count) {
    return samples != nullptr && count != 0 && std::all_of(samples, samples + count, [](float x) { return x == 0.0f; });
}
}
