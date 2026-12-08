"""Functional test plans for exact built-in documents, never arbitrary edited code."""
import json
import hashlib
from agent_team import KINDS,build

COUNTS={'calculator':7,'budget':4,'tasks':4,'portfolio':2}
SCRIPT=r"""(()=>{
const checks=[];
function test(name,fn){try{checks.push({name,ok:fn()===true});}catch(e){checks.push({name,ok:false});}}
const $=id=>document.getElementById(id);
function calc(a,b,op,expected){$('a').value=a;$('b').value=b;$('op').value=op;$('compute').click();return $('result').textContent===expected;}
function budget(a,b,expected){$('income').value=a;$('expense').value=b;$('compute').click();return $('result').textContent===expected;}
const kind=__KIND__;
if(kind==='calculator'){
  for(const [a,b,op,expected] of [['12','7','+','19'],['12','7','-','5'],['12','7','*','84'],['12','3','/','4'],['1','0','/','Division par zéro'],['0.1','0.2','+','0.3'],['','2','+','Entrée invalide']]){
    test('Calcul '+a+' '+op+' '+b,()=>calc(a,b,op,expected));
  }
}else if(kind==='budget'){
  for(const [a,b,expected] of [['700','50','650.00 €'],['50','70','-20.00 €'],['0','0','0.00 €'],['-1','2','Entrée invalide']]){
    test('Budget '+a+' / '+b,()=>budget(a,b,expected));
  }
}else if(kind==='tasks'){
  test('Entrée vide',()=>{$('task').value=' ';$('add').click();return $('tasks').children.length===0;});
  test('Ajout',()=>{$('task').value='Niko';$('add').click();return $('tasks').children.length===1&&$('result').textContent==='1 tâche(s)';});
  test('Texte échappé',()=>{$('task').value='<img src=x>'; $('add').click();return $('tasks').children.length===2&&!$('tasks').querySelector('img')&&$('tasks').textContent.includes('<img src=x>');});
  test('Suppression',()=>{$('tasks').querySelectorAll('button').forEach(b=>b.click());return $('tasks').children.length===0&&$('result').textContent==='0 tâche(s)';});
}else if(kind==='portfolio'){
  test('Sections',()=>document.querySelectorAll('main section').length===3);
  test('Projets',()=>!!$('projects')&&$('projects').querySelector('h2').textContent==='Projets');
}
return JSON.stringify({checks,passed:checks.filter(c=>c.ok).length,total:checks.length});
})()"""

def functional_plan(project):
    kind=project.get('kind')
    title=project.get('title')
    doc=project.get('html')
    if kind not in KINDS or not isinstance(title,str) or not isinstance(doc,str) or doc!=build(kind,title):
        raise ValueError('Tests automatiques réservés aux constructeurs intégrés non modifiés. Utilisez l’aperçu manuel.')
    return {'kind':kind,'html':doc,'script':SCRIPT.replace('__KIND__',json.dumps(kind)),
            'expected':COUNTS[kind],'sha256':hashlib.sha256(doc.encode('utf-8')).hexdigest(),
            'revision':project.get('revision',1)}
