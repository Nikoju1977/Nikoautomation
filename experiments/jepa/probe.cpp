// Studio Niko Design — isolated experimental visual inference probe.
#include <jepa.h>
#include <cmath>
#include <cstring>
#include <fstream>
#include <iostream>
#include <iomanip>
#include <limits>
#include <memory>
#include <vector>

constexpr int side = 384;
constexpr int dim = 768;
constexpr size_t bytes = side * side * 3;
bool read_frame(const char* path, std::vector<uint8_t>& frame) {
    std::ifstream in(path, std::ios::binary | std::ios::ate);
    if (!in || in.tellg() != static_cast<std::streamoff>(bytes)) return false;
    frame.resize(bytes);
    in.seekg(0);
    return bool(in.read(reinterpret_cast<char*>(frame.data()), bytes));
}
int main(int argc, char** argv) {
    if (argc != 3 && argc != 4) {
        std::cerr << "usage: niko-jepa-probe verified.gguf frame1.rgb [frame2.rgb]\n";
        return 2;
    }
    const int count = argc - 2;
    std::vector<uint8_t> frames[2];
    const uint8_t* pointers[2]{};
    for (int i = 0; i < count; ++i) {
        if (!read_frame(argv[i+2], frames[i])) {
            std::cerr << "Expected exactly 384x384 RGB8 bytes per frame\n";
            return 2;
        }
        pointers[i] = frames[i].data();
    }
    using Model = std::unique_ptr<jepa_model, decltype(&jepa_model_free)>;
    using Context = std::unique_ptr<jepa_context, decltype(&jepa_context_free)>;
    using Buffer = std::unique_ptr<float, decltype(&jepa_free)>;
    Model model(jepa_model_load(argv[1], false), jepa_model_free);
    if (!model || jepa_model_img_size(model.get()) != side ||
        jepa_model_embed_dim(model.get()) != dim) {
        std::cerr << "Missing or incompatible model\n";
        return 3;
    }
    auto params = jepa_context_default_params();
    params.n_threads = 2;
    Context ctx(jepa_context_new(model.get(), params), jepa_context_free);
    if (!ctx) return 4;
    int h = 0, w = 0;
    Buffer data(count == 1
        ? jepa_preprocess_image_rgb(model.get(), pointers[0], side, side, &h, &w)
        : jepa_preprocess_frames_rgb(model.get(), pointers, count, side, side, &h, &w),
        jepa_free);
    if (!data || h != side || w != side) return 5;
    jepa_input input{data.get(), 1, 3, count, h, w};
    jepa_output encoded{};
    const int rc = jepa_encode(ctx.get(), &input, &encoded);
    Buffer enc(encoded.data, jepa_free);
    if (rc != 0 || !enc || encoded.n_tokens <= 0 || encoded.dim != dim) return 6;
    jepa_output pooled{};
    const int pc = jepa_pool_mean(model.get(), &encoded, &pooled);
    Buffer out(pooled.data, jepa_free);
    if (pc != 0 || !out || pooled.n_tokens != 1 || pooled.dim != dim) return 7;
    double norm = 0;
    for (int i = 0; i < dim; ++i) {
        if (!std::isfinite(out.get()[i])) return 8;
        norm += double(out.get()[i]) * out.get()[i];
    }
    if (!std::isfinite(norm) || norm <= 0) return 8;
    std::cerr << "embedding_dim=" << dim << " tokens=" << encoded.n_tokens
              << " frames=" << count << " l2=" << std::sqrt(norm)
              << " compute_ms=" << jepa_context_last_compute_ms(ctx.get()) << "\n";
    // Machine-readable vector on stdout, diagnostics on stderr.
    std::cout << std::setprecision(std::numeric_limits<float>::max_digits10) << '[';
    for (int i = 0; i < dim; ++i) {
        if (i) std::cout << ',';
        std::cout << out.get()[i];
    }
    std::cout << "]\n";
    return std::cout ? 0 : 9;
}
