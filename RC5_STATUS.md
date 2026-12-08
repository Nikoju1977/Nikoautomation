# NIKOautomation RC5 — SmartRAM / isolated candidate
Parent RC4 34fde4415b066cef2c8ed20b3ac65c3e77ff9af6; RC3 and RC4 host Python/Java/JS gates passed, full emulator results pending at branch creation.
- Recheck actual Android available RAM, battery and thermal state immediately before each native model stage, including the second consensus model. Reject a stage if its current admission budget is zero. Keep the second model sequential; never raise its thread cap beyond the earlier approved budget. Existing emergency cancellation remains.
- Display active thread count and on-disk GGUF size separately from available system RAM. GGUF size is not measured native RSS/PSS. No claimed physical performance improvement. No GPU/NPU or forced model substitution.
- Resource policy tests: 15 resource threshold scenarios, 16 stage cap combinations and 5 model-size cases. Prior RC4 exhaustive context test and all RC3 gates retained.
- No active restore, stable signing, physical ARM64 benchmark, release, upload or Vercel deployment. Public GitHub-hosted CI only.
