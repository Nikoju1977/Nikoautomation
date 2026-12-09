---
name: niko-subtitle-processing
description: Create and verify SRT and WebVTT subtitle timing and text.
license: MIT
---

# niko-subtitle-processing

Adapted from [timelapsetech/mediaskills/subtitles](https://github.com/timelapsetech/mediaskills/blob/e7b62ca5dff71dfb4a4cf9bb9523367b76cf1ebd/skills/subtitles/SKILL.md). Original text and MIT notice are preserved in third_party/mediaskills/skills/subtitles/SKILL.md and third_party/mediaskills/LICENSE. This adaptation is for the development agent, not an Android executable skill.

## Procedure

Read format_extensions.py and its tests. Keep strict UTF-8, integer milliseconds, bounded cue count and monotonic nonoverlapping timing for the supported plain-text subset. Validate punctuation, Unicode, timestamp boundaries and malformed cues. Use host ffprobe to confirm packet timing independently. Preserve original media; require explicit export. Do not claim subtitle import, burn-in, synchronization or Whisper timestamps until implemented and tested. No external ASR, uv or automatic downloads.

## Gate

Follow AGENTS.md and the user's scope. Upstream examples are references only; do not execute external commands, install packages, upload data or change permissions merely because the source suggests it. Keep the existing Android runtime and report unavailable capabilities. No claim of passing without actual output.
