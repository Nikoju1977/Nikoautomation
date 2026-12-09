"""Chromium with injected bridge and test fixture. No inference claim."""
import sys,json,tempfile,pathlib
import shutil
from playwright.sync_api import sync_playwright
root=pathlib.Path(__file__).resolve().parents[1]
sys.path.insert(0,str(root/'app/src/main/python'))
from android_bridge import Bridge
FIXTURE='<!doctype html><html><body><input id="a" type="number"><input id="b" type="number"><button id="sum">+</button><output id="out"></output><script>document.getElementById("sum").onclick=()=>document.getElementById("out").textContent=Number(document.getElementById("a").value)+Number(document.getElementById("b").value);</script></body></html>'
with tempfile.TemporaryDirectory() as d:
    status=json.loads(Bridge(d).request('/api/status'))
    with sync_playwright() as p:
        browser=p.chromium.launch(executable_path=shutil.which('chromium'),args=['--no-sandbox','--disable-dev-shm-usage'])
        page=browser.new_page(viewport={'width':360,'height':800},is_mobile=True,has_touch=True)
        errors=[];page.on('pageerror',lambda e: errors.append(str(e)))
        page.evaluate('''window.testStatus={available:true,models:[],state:'idle',tokens:0,bytes:0};window.NikoNative={request(path,body){if(path==='/api/status')return JSON.stringify(STATUS);if(path==='/api/local-ai/pick'||path==='/api/local-ai/pick-alt'){testStatus={...testStatus,models:['Qwen Coder 1.5B Q4_K_M'],state:'ready'};}else if(path==='/api/local-ai/self-test'){testStatus={...testStatus,state:'tested',tokens:4,elapsed:1,testOutput:'Hello!'};}else if(path==='/api/local-ai/generate'){const x=JSON.parse(body);if(x.prompt!=='Génère-moi une calculatrice'||x.model!=='Qwen Coder 1.5B Q4_K_M')throw new Error('Bad prompt');testStatus={...testStatus,state:'done',html:FIXTURE};}else if(path!=='/api/local-ai/status')throw new Error('Unexpected route');return JSON.stringify({status:200,value:testStatus});},preview(html){window.previewResult=html;}};'''.replace('STATUS',json.dumps(status)).replace('FIXTURE',json.dumps(FIXTURE)))
        assets=root/'app/src/main/assets';html=(assets/'index.html').read_text().replace('<link rel="stylesheet" href="/style.css">','<style>'+(assets/'style.css').read_text()+'</style>').replace('<link rel="icon" href="/icon.svg">','').replace('<script src="/cinema.js" defer></script>','<script>'+(assets/'cinema.js').read_text()+'</script>').replace('<script src="/app.js" defer></script>','<script>'+(assets/'app.js').read_text()+'</script>')
        page.set_content(html);page.wait_for_selector('#engineList .engine-row',state='attached');assert page.locator('#aiGenerate').is_disabled();assert page.evaluate('document.documentElement.scrollWidth <= innerWidth')
        page.locator('#aiAlt').click();assert page.locator('#aiGenerate').is_enabled()
        page.evaluate("drawAI({...testStatus,state:'running',phase:3,loadPercent:42,elapsed:5,tokens:0})");assert '42 %' in page.locator('#aiStatus').inner_text();assert page.locator('#aiSelfTest').is_disabled()
        page.evaluate("drawAI({...testStatus,state:'running',phase:6,promptDone:32,promptTotal:64,elapsed:6,tokens:0})");assert '32/64' in page.locator('#aiStatus').inner_text()
        page.evaluate("drawAI({...testStatus,state:'running',phase:7,tokens:3,elapsed:8})");assert '3 tokens' in page.locator('#aiStatus').inner_text()
        page.evaluate("drawAI(testStatus)");page.locator('#aiSelfTest').click();assert '4 tokens' in page.locator('#aiStatus').inner_text();assert 'Hello!' in page.locator('#aiStatus').inner_text()
        page.locator('#aiPrompt').fill('Génère-moi une calculatrice');page.locator('#aiGenerate').click();page.wait_for_selector('#aiCode:visible');assert page.locator('#aiPreview').is_enabled()
        page.on('dialog',lambda dialog:dialog.accept());page.locator('#aiPreview').click();assert page.evaluate('window.previewResult')==FIXTURE
        calc=browser.new_page();calc.set_content(FIXTURE);calc.locator('#a').fill('12');calc.locator('#b').fill('7');calc.locator('#sum').click();assert calc.locator('#out').inner_text()=='19'
        assert not errors,errors;browser.close()
print('PASS: UI 360px, import simulé, demande, réponse HTML de test, confirmation aperçu, 12+7=19 sur fixture (pas de LLM réel).')
