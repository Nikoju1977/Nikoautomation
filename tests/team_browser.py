"""Exercise the actual generated documents in Chromium, not a prewritten output fixture."""
import pathlib,sys,tempfile
import shutil
from playwright.sync_api import sync_playwright
root=pathlib.Path(__file__).resolve().parents[1];sys.path.insert(0,str(root/'app/src/main/python'))
from agent_team import AgentTeam
from functional_test import functional_plan
import json
with tempfile.TemporaryDirectory() as d,sync_playwright() as p:
    team=AgentTeam(pathlib.Path(d)/'team.sqlite');browser=p.chromium.launch(executable_path=shutil.which('chromium'),args=['--no-sandbox','--disable-dev-shm-usage']);page=browser.new_page(viewport={'width':360,'height':800});errors=[];page.on('pageerror',lambda e: errors.append(str(e)))
    def load(kind):
        page.goto('about:blank');page.set_content(team.execute(kind,'Studio Niko')['html']);assert page.evaluate('document.documentElement.scrollWidth <= innerWidth')
    load('calculator')
    for a,b,op,expected in [('12','7','+','19'),('12','7','-','5'),('12','7','*','84'),('12','3','/','4'),('1','0','/','Division par zéro'),('0.1','0.2','+','0.3'),('','2','+','Entrée invalide')]:
        page.locator('#a').fill(a);page.locator('#b').fill(b);page.locator('#op').select_option(op);page.locator('#compute').click();assert page.locator('#result').inner_text()==expected
    load('budget');page.locator('#income').fill('700');page.locator('#expense').fill('50');page.locator('#compute').click();assert page.locator('#result').inner_text()=='650.00 €'
    load('tasks');page.locator('#task').fill('<img src=x onerror=alert(1)>');page.locator('#add').click();assert page.locator('#tasks li').count()==1;assert page.locator('#tasks img').count()==0;page.locator('#tasks button').click();assert page.locator('#result').inner_text()=='0 tâche(s)'
    load('portfolio');assert page.locator('h2').count()==3
    for kind in ('calculator','budget','tasks','portfolio'):
        project=team.execute(kind,'Studio Niko')
        plan=functional_plan(project)
        page.goto('about:blank');page.set_content(plan['html'])
        result=json.loads(page.evaluate(plan['script']))
        assert result['passed']==plan['expected']==result['total'],result
    assert not errors,errors;browser.close()
print('PASS: generated calculator (7 cases), budget, task creation/deletion and safe text, portfolio; actual Chromium mobile-width rendering')
