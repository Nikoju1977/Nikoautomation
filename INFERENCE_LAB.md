# NIKO Inference Lab — experimental only
Base RC1 7340cd7b107372c1b449e6553229e9d9c1623284. No release, no deployment, no change to installed package or data. 
- Dynamic context allocation: 256/512/1024/2048 according to actual tokenized prompt and requested output. Ordinary long generations retain 2048 ceiling and the previous 1024 prompt limit. Static assertions exercise boundaries.
- Experimental targeted ARMv8.2-A+dotprod build, opt-in via -PnikoDotprod=true. x86_64 remains unchanged; emulator cannot certify the ARM instructions. Do not distribute this target-specific binary. Validate hardware support and run on the physical Snapdragon 865 before adoption. Portable ARMv8-A default retained.
- Existing native thread budgets, single model in memory, cancellation and all RC1 test gates retained. No speedup claimed without matched physical benchmarks.
- KleidiAI is not enabled yet: pinned llama.cpp uses v1.13.0 and compile-time dotprod detection; benefits for Q4_K_M are unverified. GPU Vulkan / LiteRT / ONNX and NPU require separate compatibility and power benchmarks. 
- Acceptance: same prompts, model, output length and thread count; compare cold/warm first-token latency, decode tokens/s, peak RSS/PSS, thermal state, battery and app responsiveness. Reject slower or less stable configuration. No new fees or publication.
