#pragma once
#include <atomic>
#include <chrono>
#include <algorithm>
#include <cmath>

// Only counters are shared with the UI; model memory stays on the worker.
class InferenceProgress {
public:
    enum Phase { idle, queued, backend, load, context, tokenize, prefill, decode, validate, done, failed, cancelled };
    std::atomic<int> phase{idle}, percent{0}, prompt_done{0}, prompt_total{0}, tokens{0};
    std::atomic<bool> stopped{false};
    void reset() { percent=0; prompt_done=0; prompt_total=0; tokens=0; stopped=false; phase=queued; }
    void loading(float value) { if(std::isfinite(value)) percent=static_cast<int>(std::clamp(value,0.0f,1.0f)*100.0f); }
    void cancel() { stopped=true; }
    bool expired(std::chrono::steady_clock::time_point deadline) const { return stopped.load() || std::chrono::steady_clock::now() >= deadline; }
};
