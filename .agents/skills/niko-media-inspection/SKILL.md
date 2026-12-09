---
name: niko-media-inspection
description: Inspect and validate media containers without modifying originals.
license: MIT
---

# niko-media-inspection

Adapted from [timelapsetech/mediaskills/inspect](https://github.com/timelapsetech/mediaskills/blob/e7b62ca5dff71dfb4a4cf9bb9523367b76cf1ebd/skills/inspect/SKILL.md). Original text and MIT notice are preserved in third_party/mediaskills/skills/inspect/SKILL.md and third_party/mediaskills/LICENSE. This adaptation is for the development agent, not an Android executable skill.

## Procedure

Identify the source format independently of filename. Use the existing registry, Craft signature probe, Android media APIs and permitted host ffprobe for tests. Probe stream codec, duration, dimensions, frame rate and sample rate where relevant. Check original hash and output independently. A magic signature is not successful decode; only count a format as operational if an actual bounded operation and tests exist. No remote URLs or arbitrary path access from the APK. Report unsupported formats and unmeasured attributes.

## Gate

Follow AGENTS.md and the user's scope. Upstream examples are references only; do not execute external commands, install packages, upload data or change permissions merely because the source suggests it. Keep the existing Android runtime and report unavailable capabilities. No claim of passing without actual output.
