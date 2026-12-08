"""Functional test plans for exact built-in documents, never arbitrary edited code."""
import json
import hashlib
from agent_team import KINDS,build

COUNTS={'calculator':7,'budget':4,'tasks':4,'portfolio':2,"text":3,"units":3,"contrast":3,"rhythm":3,"exposure":3,"video":3,"statistics":3,"geometry":3}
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
}else if(kind==="text"){
  for(const [values,expected] of [[["Bonjour Niko"],"2 mot(s) · 12 caractère(s)"],[[""],"0 mot(s) · 0 caractère(s)"],[["été 🎵"],"2 mot(s) · 5 caractère(s)"]]){
    test("Analyse de texte"+' '+values.join(' / '),()=>{const ids=["source"];ids.forEach((id,i)=>{$(id).value=values[i];});$('compute').click();return $('result').textContent===expected;});
  }
}else if(kind==="units"){
  for(const [values,expected] of [[["1","km","m"],"1000 m"],[["12","in","ft"],"1 ft"],[["","m","cm"],"Entrée invalide"]]){
    test("Conversion de longueurs"+' '+values.join(' / '),()=>{const ids=["value","fromUnit","toUnit"];ids.forEach((id,i)=>{$(id).value=values[i];});$('compute').click();return $('result').textContent===expected;});
  }
}else if(kind==="contrast"){
  for(const [values,expected] of [[["#000000","#ffffff"],"21.00 : 1 · AA texte normal"],[["#777777","#777777"],"1.00 : 1 · AA texte normal non atteint"],[["#ffffff","#000000"],"21.00 : 1 · AA texte normal"]]){
    test("Contraste et couleurs WCAG"+' '+values.join(' / '),()=>{const ids=["foreground","background"];ids.forEach((id,i)=>{$(id).value=values[i];});$('compute').click();return $('result').textContent===expected;});
  }
}else if(kind==="rhythm"){
  for(const [values,expected] of [[["120","4"],"500 ms"],[["150","16"],"100 ms"],[["0","4"],"Tempo hors limites (20–400 BPM)"]]){
    test("Audio · délais rythmiques"+' '+values.join(' / '),()=>{const ids=["bpm","division"];ids.forEach((id,i)=>{$(id).value=values[i];});$('compute').click();return $('result').textContent===expected;});
  }
}else if(kind==="exposure"){
  for(const [values,expected] of [[["4","0.015625","100"],"10.00 EV100"],[["4","0.015625","200"],"9.00 EV100"],[["0","1","100"],"Entrée invalide"]]){
    test("Photo · indice de lumination"+' '+values.join(' / '),()=>{const ids=["aperture","shutter","iso"];ids.forEach((id,i)=>{$(id).value=values[i];});$('compute').click();return $('result').textContent===expected;});
  }
}else if(kind==="video"){
  for(const [values,expected] of [[["25","10"],"1.875 Go (estimation décimale)"],[["0","60"],"0.000 Go (estimation décimale)"],[["-1","1"],"Entrée invalide"]]){
    test("Vidéo · estimation du stockage"+' '+values.join(' / '),()=>{const ids=["bitrate","minutes"];ids.forEach((id,i)=>{$(id).value=values[i];});$('compute').click();return $('result').textContent===expected;});
  }
}else if(kind==="statistics"){
  for(const [values,expected] of [[["2 4 6 8"],"Moyenne 5 · Médiane 5 · n=4"],[["-1 0 7"],"Moyenne 2 · Médiane 0 · n=3"],[["1 x"],"Entrée invalide"]]){
    test("Sciences · statistiques descriptives"+' '+values.join(' / '),()=>{const ids=["values"];ids.forEach((id,i)=>{$(id).value=values[i];});$('compute').click();return $('result').textContent===expected;});
  }
}else if(kind==="geometry"){
  for(const [values,expected] of [[["rectangle","4","3"],"12 m²"],[["ellipse","2","2"],"3.14159265359 m²"],[["rectangle","0","3"],"Entrée invalide"]]){
    test("Ingénierie · géométrie"+' '+values.join(' / '),()=>{const ids=["shape","width","height"];ids.forEach((id,i)=>{$(id).value=values[i];});$('compute').click();return $('result').textContent===expected;});
  }
}
return JSON.stringify({checks,passed:checks.filter(c=>c.ok).length,total:checks.length});
})()"""

def functional_plan(project):
    kind=project.get('kind')
    title=project.get('title')
    doc=project.get('html')
    if kind not in COUNTS or kind not in KINDS or not isinstance(title,str) or not isinstance(doc,str) or doc!=build(kind,title):
        raise ValueError('Tests automatiques réservés aux constructeurs intégrés non modifiés. Utilisez l’aperçu manuel.')
    return {'kind':kind,'html':doc,'script':SCRIPT.replace('__KIND__',json.dumps(kind)),
            'expected':COUNTS[kind],'sha256':hashlib.sha256(doc.encode('utf-8')).hexdigest(),
            'revision':project.get('revision',1)}
