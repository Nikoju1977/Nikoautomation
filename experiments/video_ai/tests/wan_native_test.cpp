#include "wan_job.h"
#include "stable-diffusion.h"
#include <cassert>
#include <cstdlib>
#include <cstring>
#include <stdexcept>
#include <iostream>

struct sd_ctx_t { bool cancelled = false; };
static int contexts = 0, freed_frames = 0, freed_audio = 0, mode = 0;
static sd_progress_cb_t callback = nullptr;
static void* callback_data = nullptr;
static niko::WanJob* cancelling = nullptr;
extern "C" {
void sd_ctx_params_init(sd_ctx_params_t* p) { *p = {}; }
void sd_vid_gen_params_init(sd_vid_gen_params_t* p) { *p = {}; }
sd_ctx_t* new_sd_ctx(const sd_ctx_params_t* p) {
    assert(p->n_threads == 2 && p->enable_mmap);
    assert(std::strcmp(p->diffusion_model_path, "diffusion") == 0);
    assert(std::strcmp(p->t5xxl_path, "text") == 0);
    assert(std::strcmp(p->vae_path, "vae") == 0);
    if (mode == 3) return nullptr;
    ++contexts;
    return new sd_ctx_t;
}
void free_sd_ctx(sd_ctx_t* p) { --contexts; delete p; }
bool sd_ctx_supports_video_generation(const sd_ctx_t*) { return mode != 4; }
enum scheduler_t sd_get_default_scheduler(const sd_ctx_t*, enum sample_method_t) { return DISCRETE_SCHEDULER; }
void sd_set_progress_callback(sd_progress_cb_t cb, void* data) {
    callback = cb; callback_data = data;
}
void sd_cancel_generation(sd_ctx_t* c, enum sd_cancel_mode_t m) {
    assert(m == SD_CANCEL_ALL); c->cancelled = true;
}
bool generate_video(sd_ctx_t* ctx, const sd_vid_gen_params_t* p,
                    sd_image_t** frames, int* count, sd_audio_t** audio) {
    assert(p->width == 416 && p->height == 240 && p->video_frames == 17 && p->fps == 8);
    assert(p->sample_params.sample_steps == 8 && p->sample_params.guidance.txt_cfg == 6);
    assert(p->sample_params.sample_method == EULER_SAMPLE_METHOD && p->sample_params.flow_shift == 8);
    assert(p->seed == 12345 && std::strcmp(p->prompt, "scene") == 0);
    if (mode == 5) { cancelling->cancel(); callback(1,8,0,callback_data); assert(ctx->cancelled); }
    *count = mode == 1 ? 16 : 17;
    *frames = static_cast<sd_image_t*>(std::calloc(*count, sizeof(sd_image_t)));
    for (int i = 0; i < *count; i++) {
        (*frames)[i] = {416,240,3,static_cast<uint8_t*>(std::calloc(416*240*3,1))};
        (*frames)[i].data[0] = static_cast<uint8_t>(i);
    }
    if (mode == 2) (*frames)[16].channel = 4;
    *audio = nullptr;
    if (mode == 6) { *audio = static_cast<sd_audio_t*>(std::calloc(1,sizeof(sd_audio_t))); }
    return mode != 7;
}
void free_sd_images(sd_image_t* p, int n) {
    if (!p) return;
    for (int i=0;i<n;i++) { std::free(p[i].data); ++freed_frames; }
    std::free(p);
}
void free_sd_audio(sd_audio_t* p) { if (p) { ++freed_audio; std::free(p); } }
}

#ifndef WAN_FIXTURE_ONLY
static int seen = 0;
static bool sink(int index, const uint8_t* d, size_t n, void*) {
    assert(n == 416*240*3 && index == seen && d[0] == index);
    ++seen;
    return mode != 8;
}
static bool nested(int, const uint8_t*, size_t, void*) {
    niko::WanJob second;
    assert(second.run("diffusion","text","vae","scene",2,12345,sink,nullptr) == niko::Status::busy);
    return false;
}
int main() {
    using namespace niko;
    auto run = [](WanJob& job) { return job.run("diffusion","text","vae","scene",2,12345,sink,nullptr); };
    auto clean = [] { assert(contexts == 0 && callback == nullptr && callback_data == nullptr); };
    { WanJob j; assert(run(j) == Status::ok); assert(seen == 17 && freed_frames == 17); clean();
      assert(run(j) == Status::invalid); }
    for (int m=1;m<=8;m++) {
        mode = m; seen = 0; WanJob j; cancelling = &j;
        Status result = run(j);
        assert(result != Status::ok);
        assert(seen == (m == 8 ? 1 : 0));
        clean();
    }
    assert(freed_audio == 1);
    mode = 0; seen = 0;
    { WanJob j; j.cancel(); assert(run(j) == Status::cancelled); assert(seen == 0); clean(); }
    { WanJob j; assert(j.run("diffusion","text","vae","scene",0,12345,sink,nullptr) == Status::invalid); clean(); }
    { WanJob j; assert(j.run("diffusion","text","vae","scene",2,12345,nested,nullptr) == Status::sink_error); clean(); }
    std::cout << "PASS: native adapter contract (fixture backend; no real inference)\n";
}
#endif
