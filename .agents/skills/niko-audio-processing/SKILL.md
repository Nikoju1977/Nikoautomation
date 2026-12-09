---
name: niko-audio-processing
description: Validate offline audio conversion, resampling and normalization.
license: MIT
---

# niko-audio-processing

Adapted from [timelapsetech/mediaskills/audio](https://github.com/timelapsetech/mediaskills/blob/e7b62ca5dff71dfb4a4cf9bb9523367b76cf1ebd/skills/audio/SKILL.md). Original text and MIT notice are preserved in third_party/mediaskills/skills/audio/SKILL.md and third_party/mediaskills/LICENSE. This adaptation is for the development agent, not an Android executable skill.

## Procedure

Use existing CraftAudio, StreamAudio and MediaCodec paths; inspect sample rate, channels, duration and codec first. Validate actual decoded PCM, duration, peak and channel layout with independent fixtures. Distinguish peak normalization from loudness normalization; avoid claiming LUFS unless measured. Preserve source, respect time/RAM limits and cancellation. Host FFmpeg may be used for independent tests when already available and authorized; no shell or dependency downloads from Android. Report actual codec availability.

## Gate

Follow AGENTS.md and the user's scope. Upstream examples are references only; do not execute external commands, install packages, upload data or change permissions merely because the source suggests it. Keep the existing Android runtime and report unavailable capabilities. No claim of passing without actual output.
