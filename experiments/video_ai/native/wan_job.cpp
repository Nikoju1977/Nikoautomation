#include "wan_job.h"
#include "stable-diffusion.h"
#include <memory>
#include <mutex>

namespace niko {
namespace {
std::mutex backend_lock;
struct Progress {
    WanJob& job;
    sd_ctx_t* ctx;
};
void on_progress(int, int, float, void* opaque) {
    auto& p = *static_cast<Progress*>(opaque);
    if (p.job.cancelled()) sd_cancel_generation(p.ctx, SD_CANCEL_ALL);
}
struct ProgressScope {
    explicit ProgressScope(Progress& p) { sd_set_progress_callback(on_progress, &p); }
    ~ProgressScope() { sd_set_progress_callback(nullptr, nullptr); }
    ProgressScope(const ProgressScope&) = delete;
};
struct Output {
    sd_image_t* images = nullptr;
    sd_audio_t* audio = nullptr;
    int count = 0;
    ~Output() { if (images) free_sd_images(images, count); if (audio) free_sd_audio(audio); }
};
bool clean_string(const std::string& s) { return !s.empty() && s.find('\0') == std::string::npos; }
}  // namespace

Status WanJob::run(const std::string& diffusion, const std::string& text,
                   const std::string& vae, const std::string& prompt, int threads,
                   int64_t seed, FrameSink sink, void* user) noexcept {
    if (started_.exchange(true) || !clean_string(diffusion) || !clean_string(text) ||
        !clean_string(vae) || !clean_string(prompt) || prompt.size() > 8000 ||
        threads < 1 || threads > 3 || !sink || seed < 0) return Status::invalid;
    if (cancelled()) return Status::cancelled;
    try {
        std::unique_lock<std::mutex> lock(backend_lock, std::try_to_lock);
        if (!lock.owns_lock()) return Status::busy;
        sd_ctx_params_t cp;
        sd_ctx_params_init(&cp);
        cp.diffusion_model_path = diffusion.c_str();
        cp.t5xxl_path = text.c_str();
        cp.vae_path = vae.c_str();
        cp.n_threads = threads;
        cp.enable_mmap = true;
        // CPU-only first candidate; no RPC or implicit external backend.
        std::unique_ptr<sd_ctx_t, decltype(&free_sd_ctx)> ctx(new_sd_ctx(&cp), free_sd_ctx);
        if (cancelled()) return Status::cancelled;
        if (!ctx) return Status::load_error;
        if (!sd_ctx_supports_video_generation(ctx.get())) return Status::unsupported;
        sd_vid_gen_params_t vp;
        sd_vid_gen_params_init(&vp);
        vp.prompt = prompt.c_str();
        vp.negative_prompt = "";
        vp.width = width; vp.height = height;
        vp.video_frames = frames; vp.fps = fps; vp.seed = seed;
        vp.sample_params.sample_steps = 8;
        vp.sample_params.guidance.txt_cfg = 6.0f;
        vp.sample_params.sample_method = EULER_SAMPLE_METHOD;
        vp.sample_params.scheduler = sd_get_default_scheduler(ctx.get(), EULER_SAMPLE_METHOD);
        vp.sample_params.flow_shift = 8.0f;
        Progress state{*this, ctx.get()};
        ProgressScope progress(state);
        Output out;
        if (cancelled()) return Status::cancelled;
        const bool ok = generate_video(ctx.get(), &vp, &out.images, &out.count, &out.audio);
        if (cancelled()) return Status::cancelled;
        if (!ok) return Status::inference_error;
        if (!out.images || out.count != frames || out.audio) return Status::invalid_frames;
        // Validate ALL frames before any sink callback. No placeholder frame or fallback.
        constexpr size_t bytes = size_t(width) * height * 3;
        for (int i = 0; i < frames; ++i) {
            const auto& f = out.images[i];
            if (f.width != width || f.height != height || f.channel != 3 || !f.data)
                return Status::invalid_frames;
        }
        for (int i = 0; i < frames; ++i) {
            if (cancelled()) return Status::cancelled;
            if (!sink(i, out.images[i].data, bytes, user))
                return cancelled() ? Status::cancelled : Status::sink_error;
        }
        return cancelled() ? Status::cancelled : Status::ok;
    } catch (...) {
        // Do not allow C++ exceptions to cross JNI. RAII still releases resources.
        return cancelled() ? Status::cancelled : Status::inference_error;
    }
}
}  // namespace niko
