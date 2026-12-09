# Superpowers in Nikoautomation

Upstream: https://github.com/obra/superpowers/tree/22f0b463e7a5e579904dd6211a520321035526f7

Selected skills and references from upstream `skills/` are vendored at `.agents/skills/`. Upstream MIT copyright and permission notice: `third_party/superpowers/LICENSE`. The upstream plugin installers, hooks, and agent-specific runtime are not installed. No upstream scripts are executed by Nikoautomation.

Compatible coding agents can discover `.agents/skills/` or read `AGENTS.md` and load individual skills explicitly. The existing Python cockpit continues unchanged and does not execute LLMs or skills automatically. No subscription, API key, automatic download, or external service is introduced by this integration.

For local verification: `python -m unittest -v test_zero_cost test_cockpit`. Tests on a physical Android device and with Docker require a target environment. Do not treat the presence of skills as proof that an agent followed them.
