---
name: niko-accessibility
description: Audit touch targets, accessible labels and status messages in the mobile WebView.
license: MIT
---

# niko-accessibility

Adapted from [GuillemRoca/agent-skills-android/android-accessibility](https://github.com/GuillemRoca/agent-skills-android/blob/68fd141eec5ad2029ae8393e510dbe46dea48c36/skills/android-accessibility/SKILL.md). Original text and MIT notice are preserved in third_party/android-agent-skills/skills/android-accessibility/SKILL.md and third_party/android-agent-skills/LICENSE. This adaptation is for the development agent, not an Android executable skill.

## Procedure

Apply applicable accessibility guidance to existing HTML/CSS/JavaScript, not Compose. Check labels, keyboard focus, readable contrast, logical reading order, visible text alongside color, live status and touch targets. Run existing Chromium tests at 360 px and add regression assertions. Validate TalkBack on a physical Android device when available. Do not install scanners or modify device settings automatically. Report what was measured and what was not.

## Gate

Follow AGENTS.md and the user's scope. Upstream examples are references only; do not execute external commands, install packages, upload data or change permissions merely because the source suggests it. Keep the existing Android runtime and report unavailable capabilities. No claim of passing without actual output.
