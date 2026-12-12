"""Diagnostic only: compare raw model outputs, no calculator substitution."""
import json
import pathlib
import subprocess
import sys
import tempfile

CASES = (
    ("arithmetic_add", "Answer only with the number. Do not explain.", "What is 2 + 2?", "4"),
    ("arithmetic_multiply", "Answer only with the number. Do not explain.", "What is 7 times 6?", "42"),
    ("arithmetic_subtract", "Answer only with the number. Do not explain.", "What is 12 minus 5?", "7"),
    ("classify", "Classify the request. Reply with exactly one word: calculator, portfolio, tasks, budget, or unsupported. No explanation.", "Create a calculator", "calculator"),
)
SEEDS = (42, 123, 2026)
PROFILES = {
    "greedy_original": ["--temp","0"],
    "official_non_thinking": ["--temp","0.7","--top-p","0.8","--top-k","20","--min-p","0","--presence-penalty","1.5"],
}

def format_prompt(system, user):
    return "<|im_start|>system\n"+system+"<|im_end|>\n<|im_start|>user\n"+user+"<|im_end|>\n<|im_start|>assistant\n<think>\n\n</think>\n\n"

def evaluate(cli, model):
    scores = {}
    with tempfile.TemporaryDirectory() as tmp:
        prompt = pathlib.Path(tmp)/"prompt.txt"
        for profile, args in PROFILES.items():
            total = passed = 0
            for case, system, user, expected in CASES:
                prompt.write_text(format_prompt(system, user), encoding="utf-8")
                for seed in ((42,) if profile == "greedy_original" else SEEDS):
                    command = [cli, "-m", model, "-f", str(prompt), "--no-conversation", "--no-display-prompt", "--simple-io", "-c", "512", "-n", "16", "-t", "2", "--seed", str(seed)] + args
                    run = subprocess.run(command, capture_output=True, text=True, timeout=180, check=True)
                    raw = run.stdout
                    answer = raw.removesuffix("\n").replace("[end of text]", "").strip()
                    ok = answer == expected
                    total += 1
                    passed += int(ok)
                    print(json.dumps({"profile":profile,"case":case,"seed":seed,"expected":expected,"raw":raw,"answer":answer,"ok":ok}),flush=True)
            scores[profile] = {"passed":passed,"total":total}
    print(json.dumps({"summary":scores}),flush=True)
    # Strict independent experimental gate. Failure of legacy raw output remains recorded.
    result = scores["official_non_thinking"]
    if result["passed"] != result["total"]:
        raise SystemExit("Recommended sampling did not pass all fixed cases and seeds")

if __name__ == "__main__":
    if len(sys.argv) != 3:
        raise SystemExit("Usage: qwen3_sampling_diagnostic.py LLAMA_CLI GGUF")
    evaluate(sys.argv[1], sys.argv[2])
