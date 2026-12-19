#pragma once
#include <atomic>
#include <cstddef>
#include <cstdint>
#include <string>

namespace niko {
enum class Status : int {
    ok = 0, invalid = 1, busy = 2, cancelled = 3, load_error = 4,
    unsupported = 5, inference_error = 6, invalid_frames = 7, sink_error = 8
};
using FrameSink = bool (*)(int index, const uint8_t* rgb, size_t bytes, void* user);
class WanJob {
public:
    static constexpr int width = 416, height = 240, frames = 17, fps = 8;
    void cancel() noexcept { cancelled_.store(true); }
    bool cancelled() const noexcept { return cancelled_.load(); }
    Status run(const std::string& diffusion, const std::string& text,
               const std::string& vae, const std::string& prompt, int threads,
               int64_t seed, FrameSink sink, void* user) noexcept;
private:
    std::atomic<bool> cancelled_{false};
    std::atomic<bool> started_{false};
};
}  // namespace niko
