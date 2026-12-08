"""UI integration: real persisted artifact, simulated Android/LLM transport."""
import sys,json,tempfile,pathlib
import shutil
from playwright.sync_api import sync_playwright
root=pathlib.Path(__file__).resolve().parents[1];sys.path.insert(0,str(root/'app/src/main/python'))
from android_bridge import Bridge
with tempfile.TemporaryDirectory() as d,sync_playwright() as p:
    bridge=Bridge(d);reply=lambda route,body='':json.loads(bridge.request(route,body))
    status=reply('/api/status');project=reply('/api/team/run',json.dumps({'kind':'calculator','prompt':'Calculatrice Niko'}));history=reply('/api/team/history');stored=reply('/api/team/get',json.dumps({'id':project['value']['id']}))
    browser=p.chromium.launch(executable_path=shutil.which('chromium'),args=['--no-sandbox','--disable-dev-shm-usage']);page=browser.new_page(viewport={'width':360,'height':800},is_mobile=True,has_touch=True);errors=[];page.on('pageerror',lambda e: errors.append(str(e)));page.on('dialog',lambda dialog:dialog.accept())
    page.evaluate('''window.testStatus={available:true,models:['Qwen Coder 0.5B Q4_K_M'],state:'ready',tokens:0};window.NikoNative={request(path,body){if(path==='/api/status')return JSON.stringify(STATUS);if(path==='/api/team/history')return JSON.stringify(HISTORY);if(path==='/api/team/get')return JSON.stringify(STORED);if(path==='/api/team/run'){const x=JSON.parse(body);if(x.kind!=='calculator'||x.prompt!=='Calculatrice Niko')throw Error('Incorrect mission');return JSON.stringify(PROJECT);}if(path==='/api/local-ai/plan')testStatus={...testStatus,state:'planned',tokens:1,testOutput:'calculator'};else if(path!=='/api/local-ai/status')throw Error('Unexpected route '+path);return JSON.stringify({status:200,value:testStatus});},preview(html){window.previewResult=html;},exportHtml(html){window.exportResult=html;}};'''.replace('STATUS',json.dumps(status)).replace('HISTORY',json.dumps(history)).replace('STORED',json.dumps(stored)).replace('PROJECT',json.dumps(project)))
    assets=root/'app/src/main/assets';doc=(assets/'index.html').read_text().replace('<link rel="stylesheet" href="/style.css">','<style>'+(assets/'style.css').read_text()+'</style>').replace('<link rel="icon" href="/icon.svg">','').replace('<script src="/app.js" defer></script>','<script>'+(assets/'app.js').read_text()+'</script>')
    page.set_content(doc);page.wait_for_selector('#engineList .engine-row',state='attached');assert page.evaluate('document.documentElement.scrollWidth <= innerWidth')
    page.locator('#teamPrompt').fill('Calculatrice Niko');page.locator('#teamKind').select_option('calculator');page.locator('#teamRun').click();assert page.locator('#teamJournal p').count()==12
    page.locator('#teamPreview').click();assert page.evaluate('window.previewResult')==project['value']['html']
    page.locator('#teamExport').click();assert page.evaluate('window.exportResult')==project['value']['html']
    page.locator('#teamHistory').select_option(project['value']['id']);page.locator('#teamRestore').click();assert page.locator('#teamJournal p').count()==12
    page.locator('#teamKind').select_option('auto');page.locator('#teamRun').click();assert 'Qwen propose' in page.locator('#teamStatus').inner_text();page.locator('#teamConfirm').click();assert 'Projet sauvegardé' in page.locator('#teamStatus').inner_text();assert not errors,errors;browser.close()
print('PASS: mobile studio UI, manual mission, Qwen routing simulated, approval, history, preview and export bridge; Android/LLM transport not exercised')
