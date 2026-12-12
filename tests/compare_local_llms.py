"""Independent host benchmark; no answers are corrected or supplied by tools."""
import json, pathlib, subprocess, sys, tempfile
CASES = (
    ("add","Answer only with the number. Do not explain.","What is 2 + 2?","4"),
    ("multiply","Answer only with the number. Do not explain.","What is 7 times 6?","42"),
    ("subtract","Answer only with the number. Do not explain.","What is 12 minus 5?","7"),
    ("classify","Classify the request. Reply with exactly one word: calculator, portfolio, tasks, budget, or unsupported. No explanation.","Create a calculator","calculator"),
    ("fr_add","Réponds uniquement par le nombre.","Combien font 11 + 8 ?","19"),
    ("fr_classify","Choisis exactement un mot : calculator, portfolio, tasks, budget, unsupported.","Créer une liste de tâches","tasks"),
    ("instruction","Return exactly one word, without punctuation.","Repeat the word bleu.","bleu"),
    ("unsupported","Choose exactly one word: calculator, portfolio, tasks, budget, unsupported.","Fly a real airplane.","unsupported"),
)
MODELS = {
    "qwen3-1.7b": (True, ["--temp","0.7","--top-p","0.8","--top-k","20","--min-p","0","--presence-penalty","1.5"]),
    "qwen25-1.5b": (False, ["--temp","0"]),
}
def main():
    cli, directory = sys.argv[1:]
    summary = {}
    with tempfile.TemporaryDirectory() as temp:
        prompt = pathlib.Path(temp)/"prompt.txt"
        for name,(thinking,settings) in MODELS.items():
            model = pathlib.Path(directory)/(name+".gguf")
            passed = total = 0
            for key,system,user,expected in CASES:
                value = "<|im_start|>system\n"+system+"<|im_end|>\n<|im_start|>user\n"+user+"<|im_end|>\n<|im_start|>assistant\n"
                if thinking: value += "<think>\n\n</think>\n\n"
                prompt.write_text(value,encoding="utf-8")
                for seed in ((42,123,2026) if thinking else (42,)):
                    run = subprocess.run([cli,"-m",str(model),"-f",str(prompt),"--no-conversation","--no-display-prompt","--simple-io","-c","512","-n","24","-t","2","--seed",str(seed)]+settings,capture_output=True,text=True,check=True,timeout=180)
                    answer=run.stdout.replace("[end of text]","").strip()
                    ok=answer==expected
                    total+=1;passed+=int(ok)
                    print(json.dumps({"model":name,"case":key,"seed":seed,"expected":expected,"raw":run.stdout,"ok":ok},ensure_ascii=False),flush=True)
            summary[name]={"passed":passed,"total":total,"eligible_for_android":passed==total}
    print(json.dumps({"summary":summary}),flush=True)
    if not any(x["eligible_for_android"] for x in summary.values()):
        raise SystemExit("No candidate passed all required host checks")
if __name__=="__main__":main()
