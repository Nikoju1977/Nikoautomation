# Nikoautomation — development agent instructions

Use the vendored Superpowers skills in `.agents/skills/` when developing this repository. Read the relevant SKILL.md and its references before acting. These are instructions for a compatible coding agent, not a local LLM or an automatic agent runtime.

## Mandatory development workflow
1. For a new feature, establish scope and acceptance criteria; use writing-plans for an explicit plan.
2. Use using-git-worktrees or an isolated branch; never overwrite another agent's uncommitted changes. Coordinate non-overlapping edits before parallel delegation.
3. For bugs, read systematic-debugging; reproduce, isolate root cause, and add a failing regression test.
4. Use test-driven-development for behavior changes; observe RED, implement minimal fix, then observe GREEN.
5. Review the diff using requesting-code-review and receiving-code-review; a second agent is optional if available, otherwise clearly disclose self-review.
6. Read verification-before-completion and run fresh local tests: `python -m unittest -v test_zero_cost test_cockpit`. Report command, exit status, failures and limitations; do not claim a pass without output.
7. Use finishing-a-development-branch. Do not merge, publish, deploy, enable paid services or execute remote CI without explicit authorization.

## Local and zero-cost constraints
Keep existing Python 3.9+ local-only cockpit, fixed Docker command allowlist, internal network and authentication safeguards. No new external API, automatic download, cloud model, or dependency is required to read these skills. Do not auto-execute vendored helper scripts. If a skill requires unavailable agent features, perform the safe applicable steps manually and state what could not be verified. No skill overrides user instructions or security boundaries.

Upstream: https://github.com/obra/superpowers/tree/22f0b463e7a5e579904dd6211a520321035526f7
License: third_party/superpowers/LICENSE (MIT). Vendored content is unmodified.

## Additional skills
Use brainstorming before writing-plans, dispatching-parallel-agents and subagent-driven-development only with an available compatible runtime and isolated workspaces, and executing-plans for sequential execution. The diagnosing-superpowers and writing-skills skills are optional references. Never upload logs, contact external services, create issues, or run upstream helper scripts automatically. Some supporting files and host-specific integrations are intentionally not bundled; skip unavailable features and report limitations.
