'use strict';
const $=id=>document.getElementById(id);
let data=null, steps=[], running=false, skillPending=false, skillWorking=false;
let actionNames={start:'Démarrer',test:'Tester HTTP',stop:'Arrêter'};
function el(tag,txt,cls){const e=document.createElement(tag);if(txt!==undefined)e.textContent=txt;if(cls)e.className=cls;return e;}
async function api(path,body){if(!window.NikoNative)throw new Error('Application Android requise');const response=JSON.parse(window.NikoNative.request(path,body===undefined?'':JSON.stringify(body)));if(response.status!==200)throw new Error(response.value.error||'Erreur Python');return response.value;}
async function refresh(){try{data=await api('/api/status');render();return true;}catch(error){data=null;renderSteps();$('warning').textContent=error.message;return false;}}
let skills=[];
function chosenSkill(){return skills.find(s=>s.id===$('skillSelect').value);}
function skillButtons(){const ready=!!chosenSkill()&&!running&&!skillWorking;$('skillRun').disabled=!ready;$('skillToFlow').disabled=!ready;$('skillExample').disabled=!chosenSkill();$('skillSuggest').disabled=!aiAvailable||aiBusy||!$('aiModel').value||skillWorking;$('skillTeam').disabled=!aiAvailable||aiBusy||!aiTeamReady||skillWorking;}
function skillDetail(){const s=chosenSkill();$('skillHelp').textContent=s?s.description:'';skillButtons();}
function renderSkillCatalog(){
  const query=$('skillSearch').value.toLowerCase().trim(), list=$('engineList'), select=$('skillSelect'), current=select.value;
  list.replaceChildren();select.replaceChildren();let matches=skills.filter(s=>(s.label+' '+s.category+' '+s.id+' '+s.description).toLowerCase().includes(query));
  for(const s of matches){const o=el('option',s.category+' · '+s.label);o.value=s.id;select.append(o);const row=el('div',undefined,'engine-row'),name=el('span',s.label,'engine-name'),category=el('span',s.category,'engine-state'),btn=el('button','Choisir');btn.onclick=()=>{select.value=s.id;skillDetail();$('skillInput').focus();};row.append(name,category,btn);list.append(row);}
  if(matches.some(s=>s.id===current))select.value=current;skillDetail();
}
function render(){if(data.smart)$('smartStats').textContent=`Calculs : ${data.smart.calls} · cache local : ${data.smart.hits} · erreurs : ${data.smart.failures}`;const previousAction=$('action').value;actionNames=data.actions;$('action').replaceChildren();for(const [id,label] of Object.entries(actionNames)){const opt=el('option',label);opt.value=id;$('action').append(opt);}if(previousAction in actionNames)$('action').value=previousAction;
 $('nativeInput').hidden=false;$('savedActions').hidden=false;$('connection').className='online';$('connection').replaceChildren(el('i'),document.createTextNode(' PYTHON · LOCAL'));$('total').textContent=Object.keys(data.actions).length;$('running').textContent=data.ready?'1':'0';$('runs').textContent=data.logs.length;$('docker').textContent='PYTHON NATIF';$('secure').textContent='PONT NATIF · HORS LIGNE';$('warning').textContent=data.error||'Moteur Python local prêt. Les compétences s’exécutent directement.';
 const sel=$('tool');sel.replaceChildren();const opt=el('option','Niko Python');opt.value='niko-python';sel.append(opt);
 if(JSON.stringify(skills)!==JSON.stringify(data.skills)){skills=data.skills||[];renderSkillCatalog();}
 const log=$('log');log.replaceChildren();if(!data.logs.length)log.textContent='Aucune exécution enregistrée.';for(const entry of data.logs){const a=el('article'),title=el('strong',`${entry.time} · ${entry.tool} / ${entry.action} · ${entry.ok?'OK':'ÉCHEC'}`,entry.ok?'ok':'fail');a.append(title,el('pre',entry.output));log.append(a);}renderSteps();skillButtons();}
function renderSteps(){$('chain').disabled=steps.length===0||running;if(steps.length===0)$('chain').checked=false; $('inputText').disabled=$('chain').checked||running;const flow=$('flow');flow.replaceChildren();if(!steps.length)flow.append(el('div','Ajoute des étapes de pilotage.','flowempty'));steps.forEach((s,i)=>{if(i)flow.append(el('span','↓','arrow'));const row=el('div',undefined,'step'),remove=el('button','×');remove.setAttribute('aria-label','Retirer étape '+(i+1));remove.disabled=running;remove.onclick=()=>{steps.splice(i,1);if(steps.length&&data?.mode==='native'&&!('input' in steps[0]))steps[0].input='';renderSteps();};row.append(el('span',`${String(i+1).padStart(2,'0')} · ${s.tool} / ${actionNames[s.action]||s.action}${'input' in s?' · entrée propre':' · sortie précédente'}`),remove);flow.append(row);});$('run').disabled=!data||!steps.length||running||data.busy||!(data.ready||data.docker);$('add').disabled=!data||running||steps.length>=12;}
$('add').onclick=()=>{if(data&&steps.length<12){const step={tool:$('tool').value,action:$('action').value};if(data.mode==='native'&&(!steps.length||!$('chain').checked))step.input=$('inputText').value;steps.push(step);if(data.mode==='native')$('chain').checked=true;renderSteps();}};
$('run').onclick=async()=>{if(!steps.length||running||!(data?.ready||data?.docker))return;running=true;renderSteps();try{const result=await api('/api/run',{steps});if(data.mode==='native'){$('result').hidden=false;$('result').textContent=result.ok?'SORTIE FINALE\n'+result.output:'ÉCHEC — consulter la console';}$('warning').textContent=result.ok?'Exécution terminée.':'Exécution arrêtée au premier échec.';}catch(err){$('warning').textContent=err.message;}finally{running=false;await refresh();}};
$('chain').onchange=renderSteps;$('save').onclick=async()=>{if(running)return;try{await api('/api/workflow',{steps});$('result').hidden=false;$('result').textContent='Workflow enregistré localement.';}catch(e){$('result').hidden=false;$('result').textContent=e.message;}};$('load').onclick=async()=>{if(running)return;try{steps=(await api('/api/workflow')).steps;renderSteps();$('result').hidden=false;$('result').textContent='Workflow chargé.';}catch(e){$('result').hidden=false;$('result').textContent=e.message;}};
$('refresh').onclick=refresh;

// Local JNI inference: no network or separate server.
let aiBusy=false, aiHtml='', aiAvailable=false, aiModels=[], aiTimer=null, aiTeamReady=false;
function aiButtons(){ $('aiInstruct').disabled=aiBusy||aiModels.includes('Qwen Instruct 0.5B Q4_K_M');$('aiSmol').disabled=aiBusy||aiModels.includes('SmolLM2 360M Q4_K_M');$('aiBundled').disabled=aiBusy; $('aiSelfTest').disabled=aiBusy||!aiAvailable||!$('aiModel').value; $('aiGenerate').disabled=aiBusy||!aiAvailable||!$('aiModel').value; $('aiConnect').disabled=aiBusy; $('aiAlt').disabled=aiBusy; $('aiPreview').disabled=aiBusy||!aiHtml;$('aiAdopt').disabled=aiBusy||!aiHtml; $('aiCancel').disabled=!aiBusy; $('aiDownload15').disabled=aiBusy; $('aiDownload05').disabled=aiBusy; $('aiModel').disabled=aiBusy||!aiModels.length; }
function drawAI(result){
  const rs=result.resources;if(rs&&Number.isFinite(rs.availableMiB))$('resourceStatus').textContent=`RAM libre : ${rs.availableMiB} Mio · Batterie : ${rs.battery<0?'?':rs.battery+' %'} · Thermique : ${rs.thermal} · ${rs.reason} (${rs.threads} threads disponibles)${rs.powerSave?' · Économie Android active':''}${result.activeThreads>0?` · IA : ${result.activeThreads} threads · GGUF : ${result.activeModelMiB} Mio`:''}`;
  aiTeamReady=result.teamReady===true;aiAvailable=result.available; aiBusy=['running','importing'].includes(result.state);
  const select=$('aiModel'), prev=select.value;
  if(JSON.stringify(aiModels)!==JSON.stringify(result.models)){aiModels=result.models;select.replaceChildren();for(const name of aiModels){const opt=el('option',name);opt.value=name;select.append(opt);}if(aiModels.includes(prev))select.value=prev;if(!aiModels.length){const opt=el('option','Aucun modèle importé');opt.value='';select.append(opt);}}
  if(result.state!=='done'){aiHtml='';$('aiCode').hidden=!result.partial;$('aiCode').textContent=result.partial||'';}
  let msg='';
  if(result.state==='importing')msg='Préparation modèle + SHA-256 · '+(result.model||'')+' · '+Math.floor(result.bytes/1000000)+' Mo';
  else if(result.state==='running'){
    const phases=['En attente','En attente du moteur','Initialisation CPU','Chargement du GGUF','Allocation mémoire du contexte','Tokenisation du prompt','Analyse du prompt','Génération','Validation du HTML'];
    msg=(result.cancelling?'Annulation demandée · ': '')+(phases[result.phase]||'Inférence sur CPU');
    if(result.phase===3)msg+=' · '+result.loadPercent+' % (chargement)';
    if(result.phase===6)msg+=' · '+result.promptDone+'/'+result.promptTotal+' tokens analysés';
    if(result.phase===7)msg+=' · '+result.tokens+' tokens générés';
    if(result.model)msg+=' · '+result.model;if(Number.isFinite(result.elapsed))msg+=' · '+result.elapsed+' s';
    if(result.elapsed>=120&&result.tokens===0&&!result.cancelling)msg+=' · Si la progression reste figée, note cette phase puis annule.';
  }
  else if(result.state==='planned'||result.state==='planned_skill'){msg=(result.routeMode==='exact'?'Sélection directe : ':'Plan IA : ')+result.testOutput+(result.teamEvidence?' · '+result.teamEvidence:'');}
  else if(result.state==='tested'){msg='Test moteur terminé · '+result.tokens+' tokens · '+result.elapsed+' s · '+result.testOutput;}
  else if(result.state==='cancelled')msg=result.error||'Opération annulée.';
  else if(result.state==='error')msg=result.error||'Échec local';
  else if(!result.available)msg=result.error||'Bibliothèque native indisponible';
  else if(result.state==='done'){aiHtml=result.html;$('aiCode').textContent=aiHtml;$('aiCode').hidden=false;msg='Code reçu du modèle local · structure vérifiée, fonctions à tester.';}
  else msg=aiModels.length?'Moteur natif prêt · '+aiModels.length+' modèle(s) vérifié(s)':'Moteur natif chargé. Importe le GGUF Qwen officiel.';
  $('aiStatus').textContent=msg;aiButtons();teamUpdate(result,msg);skillUpdate(result,msg);skillButtons();
}
async function pollAI(){try{drawAI(await api('/api/local-ai/status'));}catch(e){$('aiStatus').textContent=e.message;aiAvailable=false;aiButtons();}finally{aiTimer=setTimeout(pollAI,750);}}
$('aiConnect').onclick=async()=>{try{drawAI(await api('/api/local-ai/pick'));}catch(e){$('aiStatus').textContent=e.message;}};
$('aiBundled').onclick=async()=>{try{drawAI(await api('/api/local-ai/prepare-bundled'));}catch(e){$('aiStatus').textContent=e.message;}};
async function prepareSpecialist(model){try{drawAI(await api('/api/local-ai/prepare-model',{model}));}catch(e){$('aiStatus').textContent=e.message;}}
$('aiInstruct').onclick=()=>prepareSpecialist('Qwen Instruct 0.5B Q4_K_M');
$('aiSmol').onclick=()=>prepareSpecialist('SmolLM2 360M Q4_K_M');
$('aiAlt').onclick=async()=>{try{drawAI(await api('/api/local-ai/pick-alt'));}catch(e){$('aiStatus').textContent=e.message;}};
$('aiDownload15').onclick=()=>api('/api/local-ai/download15').catch(e=>$('aiStatus').textContent=e.message);
$('aiDownload05').onclick=()=>api('/api/local-ai/download05').catch(e=>$('aiStatus').textContent=e.message);
$('aiModel').onchange=aiButtons;
$('aiCancel').onclick=async()=>{try{await api('/api/local-ai/cancel');}catch(e){$('aiStatus').textContent=e.message;}};
$('aiSelfTest').onclick=async()=>{if(aiBusy||!aiAvailable||!$('aiModel').value)return;try{drawAI(await api('/api/local-ai/self-test',{model:$('aiModel').value}));}catch(e){$('aiStatus').textContent=e.message;}};
$('aiGenerate').onclick=async()=>{if(aiBusy||!aiAvailable||!$('aiModel').value)return;const prompt=$('aiPrompt').value.trim();if(!prompt){$('aiStatus').textContent='Saisis une demande.';return;}aiBusy=true;aiHtml='';$('aiCode').hidden=true;aiButtons();try{drawAI(await api('/api/local-ai/generate',{model:$('aiModel').value,prompt}));}catch(e){aiBusy=false;$('aiStatus').textContent=e.message;aiButtons();}};
$('aiPreview').onclick=()=>{if(aiHtml&&window.NikoNative&&typeof window.NikoNative.preview==='function'&&confirm('Exécuter le code IA non vérifié dans un aperçu isolé ?'))window.NikoNative.preview(aiHtml);};
let teamPending=null, teamCurrent=null, teamWorking=false;
const teamKinds={calculator:'Calculatrice',portfolio:'Portfolio',tasks:'Gestionnaire de tâches',budget:'Calculateur de budget',custom:'Code personnalisé',text:"Analyse de texte",units:"Conversion de longueurs",contrast:"Contraste et couleurs WCAG",rhythm:"Audio · délais rythmiques",exposure:"Photo · indice de lumination",video:"Vidéo · estimation du stockage",statistics:"Sciences · statistiques descriptives",geometry:"Ingénierie · géométrie"};
function teamUpdate(state,msg){
  $('teamRun').disabled=teamWorking||aiBusy;
  $('teamRepair').disabled=!teamCurrent||teamWorking||aiBusy;
  $('teamDebug').disabled=!teamCurrent||teamWorking||aiBusy;
  if(!teamPending)return;
  if(state.state==='running'){$('teamStatus').textContent='Architecte Qwen · '+msg;return;}
  if(state.state==='planned'&&Object.hasOwn(teamKinds,state.testOutput)){
    teamPending.kind=state.testOutput;$('teamStatus').textContent='Qwen propose : '+teamKinds[state.testOutput]+'. Vérifie le type puis construis.';$('teamConfirm').disabled=false;return;
  }
  if(['error','cancelled'].includes(state.state)){$('teamStatus').textContent=msg;teamPending=null;$('teamConfirm').disabled=true;}
}
async function teamHistory(){try{const history=await api('/api/team/history');$('teamHistory').replaceChildren(el('option','Choisir un projet'));$('teamHistory').options[0].value='';for(const item of history){const opt=el('option',item.title+' · '+teamKinds[item.kind]);opt.value=item.id;$('teamHistory').append(opt);}}catch(e){$('teamStatus').textContent=e.message;}}
async function teamVersions(){const id=teamCurrent?.id;if(!id)return;try{const list=await api('/api/team/versions',{id});if(teamCurrent?.id!==id)return;const sel=$('teamVersions');sel.replaceChildren();for(const item of list){const opt=el('option','Version '+item.revision+' · '+item.characters+' caractères');opt.value=String(item.revision);sel.append(opt);}$('teamLoadVersion').disabled=!list.length;}catch(e){$('teamLoadVersion').disabled=true;}}
function allowProjectSwitch(){return !teamCurrent||$('teamCode').value===teamCurrent.html||confirm('Des modifications ne sont pas sauvegardées. Les abandonner ?');}
function teamDisplay(result){teamCurrent=result;$('teamCode').value=result.html;$('teamCode').disabled=false;$('teamSave').disabled=false;$('teamRepair').disabled=aiBusy||teamWorking;$('teamDebug').disabled=aiBusy||teamWorking;$('teamDebugResults').replaceChildren();$('teamDebugStatus').textContent='Analyse statique uniquement ; aucun JavaScript exécuté.';$('teamRepairStatus').textContent='Diagnostic à la demande ; aucune écriture automatique.';teamVersions();$('teamJournal').replaceChildren();for(const item of result.journal){const line=el('p');line.append(el('strong',item.role+' · '),document.createTextNode(item.result));$('teamJournal').append(line);}$('teamStatus').textContent='Projet sauvegardé · version '+(result.revision||1)+'. Contrôles structurels réussis ; teste les fonctions dans l’aperçu.';$('teamPreview').disabled=false;$('teamFunctional').disabled=false;$('teamExport').disabled=false;}
async function teamBuild(kind,prompt){if(teamWorking)return;teamWorking=true;$('teamRun').disabled=true;$('teamConfirm').disabled=true;teamPending=null;try{teamDisplay(await api('/api/team/run',{kind,prompt}));await teamHistory();}catch(e){$('teamStatus').textContent=e.message;}finally{teamWorking=false;$('teamRun').disabled=aiBusy;$('teamRepair').disabled=!teamCurrent||aiBusy;$('teamDebug').disabled=!teamCurrent||aiBusy;}}
$('teamRun').onclick=async()=>{if(aiBusy||teamWorking||!allowProjectSwitch())return;const prompt=$('teamPrompt').value.trim(),kind=$('teamKind').value;if(!prompt){$('teamStatus').textContent='Saisis une mission.';return;}teamPending=null;skillPending=false;$('teamConfirm').disabled=true;if(kind!=='auto'){await teamBuild(kind,prompt);return;}if(!aiAvailable||!$('aiModel').value){$('teamStatus').textContent='Qwen indisponible : choisis un constructeur local.';return;}teamPending={prompt,kind:null};try{drawAI(await api('/api/local-ai/plan',{model:$('aiModel').value,prompt}));}catch(e){teamPending=null;$('teamStatus').textContent=e.message;}};
$('teamConfirm').onclick=()=>{if(teamPending?.kind)teamBuild(teamPending.kind,teamPending.prompt);};
let knowledgeWorking=false;
async function searchKnowledge(){
  const r=await api('/api/knowledge/search',{query:$('knowledgeQuery').value,project_id:null});
  const list=$('knowledgeResults');list.replaceChildren();
  for(const note of r.notes){
    const item=el('div');item.append(el('strong',note.title+' · '+note.project_title),el('p',note.body));
    const remove=el('button','Supprimer la note');remove.onclick=async()=>{if(knowledgeWorking||!confirm('Supprimer définitivement cette note ?'))return;knowledgeWorking=true;try{await api('/api/knowledge/delete',{id:note.id});await searchKnowledge();}catch(e){$('knowledgeStatus').textContent=e.message;}finally{knowledgeWorking=false;}};
    item.append(remove);list.append(item);
  }
  $('knowledgeStatus').textContent=r.matched+' note(s) trouvée(s) · '+r.notes.length+' affichée(s)';
}
$('knowledgeSearch').onclick=async()=>{if(knowledgeWorking)return;knowledgeWorking=true;try{await searchKnowledge();}catch(e){$('knowledgeStatus').textContent=e.message;}finally{knowledgeWorking=false;}};
$('knowledgeAdd').onclick=async()=>{if(knowledgeWorking)return;if(!teamCurrent){$('knowledgeStatus').textContent='Ouvre un projet sauvegardé avant de créer une note.';return;}knowledgeWorking=true;try{await api('/api/knowledge/add',{project_id:teamCurrent.id,title:$('knowledgeTitle').value,body:$('knowledgeBody').value});$('knowledgeTitle').value='';$('knowledgeBody').value='';$('knowledgeQuery').value='';await searchKnowledge();}catch(e){$('knowledgeStatus').textContent=e.message;}finally{knowledgeWorking=false;}};
$('teamRestore').onclick=async()=>{const id=$('teamHistory').value;if(id&&allowProjectSwitch())try{teamDisplay(await api('/api/team/get',{id}));}catch(e){$('teamStatus').textContent=e.message;}};
$('teamFunctional').onclick=()=>{if(!teamCurrent||teamWorking||aiBusy)return;if($('teamCode').value!==teamCurrent.html){$('teamStatus').textContent='Le test concerne la version sauvegardée ; enregistre ou recharge avant le test.';return;}if(typeof window.NikoNative.functionalTest!=='function'){$('teamStatus').textContent='Moteur de test Android indisponible.';return;}window.NikoNative.functionalTest(teamCurrent.id);};
$('teamPreview').onclick=()=>{if(teamCurrent&&confirm('Ouvrir dans un aperçu isolé ?'))window.NikoNative.preview(teamCurrent.html);};
$('teamDebug').onclick=async()=>{
  if(!teamCurrent||teamWorking||aiBusy)return;
  const source=$('teamCode').value,id=teamCurrent.id;
  teamWorking=true;$('teamDebug').disabled=true;
  $('teamDebugResults').replaceChildren();
  try{
    const r=await api('/api/team/debug',{html:source});
    if(teamCurrent?.id!==id||$('teamCode').value!==source)return;
    $('teamDebugStatus').textContent=r.errors+' erreur(s), '+r.warnings+' avertissement(s) statiques · '+r.scripts+' script(s) non exécutés'+(r.truncated?' · liste limitée à 100':'')+'.';
    for(const f of r.findings){
      const item=el('p');item.append(el('strong',(f.severity==='error'?'Erreur':'Avertissement')+' · L'+f.line+':'+f.column+' · '),document.createTextNode(f.message));$('teamDebugResults').append(item);
    }
  }catch(e){$('teamDebugStatus').textContent=e.message;}finally{teamWorking=false;$('teamDebug').disabled=!teamCurrent||aiBusy;}
};
$('teamCode').addEventListener('input',()=>{$('teamDebugResults').replaceChildren();$('teamDebugStatus').textContent='Code modifié : relancer le diagnostic.';});
$('teamRepair').onclick=async()=>{if(!teamCurrent||teamWorking||aiBusy)return;const original=$('teamCode').value,id=teamCurrent.id;teamWorking=true;$('teamRepair').disabled=true;try{const r=await api('/api/team/repair',{html:original});if(teamCurrent?.id!==id||$('teamCode').value!==original)return;const summary=r.findings.join(' · ');if(r.status==='blocked'){$('teamRepairStatus').textContent='Bloqué : '+summary;return;}if(r.status==='clean'){$('teamRepairStatus').textContent='Contrôles structurels réussis ; aucun correctif proposé.';return;}if(r.status==='proposed'&&r.body_preserved===true&&typeof r.candidate==='string'&&confirm(r.changes.join('\n')+'\nAppliquer à l’éditeur uniquement ?')){$('teamCode').value=r.candidate;$('teamDebugResults').replaceChildren();$('teamDebugStatus').textContent='Code modifié : relancer le diagnostic.';$('teamRepairStatus').textContent='Proposition appliquée à l’éditeur, non sauvegardée. Corps HTML préservé. '+summary;}else{$('teamRepairStatus').textContent='Proposition non appliquée.';}}catch(e){$('teamRepairStatus').textContent=e.message;}finally{teamWorking=false;$('teamRepair').disabled=!teamCurrent||aiBusy;}};
$('teamSave').onclick=async()=>{if(!teamCurrent||teamWorking)return;teamWorking=true;$('teamSave').disabled=true;try{teamDisplay(await api('/api/team/save',{id:teamCurrent.id,base_revision:teamCurrent.revision||1,html:$('teamCode').value}));await teamHistory();}catch(e){$('teamStatus').textContent=e.message;}finally{teamWorking=false;$('teamSave').disabled=false;$('teamRepair').disabled=!teamCurrent||aiBusy;$('teamDebug').disabled=!teamCurrent||aiBusy;}};
$('teamLoadVersion').onclick=async()=>{if(!teamCurrent||!$('teamVersions').value||!allowProjectSwitch())return;try{const r=await api('/api/team/version',{id:teamCurrent.id,revision:Number($('teamVersions').value)});$('teamCode').value=r.html;$('teamDebugResults').replaceChildren();$('teamDebugStatus').textContent='Version chargée : relancer le diagnostic.';$('teamStatus').textContent='Version chargée dans l’éditeur, non enregistrée.';}catch(e){$('teamStatus').textContent=e.message;}};
$('aiAdopt').onclick=async()=>{if(!aiHtml||aiBusy||teamWorking||!allowProjectSwitch())return;try{teamDisplay(await api('/api/team/adopt',{prompt:$('aiPrompt').value.slice(0,1200)||'Projet Qwen',html:aiHtml}));await teamHistory();location.hash='team';}catch(e){$('aiStatus').textContent=e.message;}};
$('teamExport').onclick=()=>{if(teamCurrent&&typeof window.NikoNative.exportHtml==='function')window.NikoNative.exportHtml(teamCurrent.html);};
function skillUpdate(state,msg){
 skillButtons();if(!skillPending)return;
 if(state.state==='running'){$('skillPlan').textContent='Qwen · '+msg;return;}
 if(state.state==='planned_skill'){const s=skills.find(x=>x.id===state.testOutput);skillPending=false;if(!s){$('skillPlan').textContent='Suggestion non reconnue.';return;}$('skillSearch').value='';renderSkillCatalog();$('skillSelect').value=s.id;skillDetail();$('skillPlan').textContent=(state.teamEvidence?'Accord des deux modèles : ':state.routeMode==='exact'?'Sélection directe (sans inférence) : ':'Qwen propose : ')+s.label+'. Saisis les données puis confirme avec Exécuter.'+(state.teamEvidence?' · '+state.teamEvidence:'');return;}
 if(['error','cancelled'].includes(state.state)){skillPending=false;$('skillPlan').textContent=msg;}
}
$('skillSearch').oninput=renderSkillCatalog;$('skillSelect').onchange=skillDetail;
$('skillExample').onclick=()=>{const s=chosenSkill();if(s)$('skillInput').value=s.example;};
$('skillSuggest').onclick=async()=>{if(aiBusy||!aiAvailable)return;const prompt=$('skillMission').value.trim();if(!prompt){$('skillPlan').textContent='Saisis une mission.';return;}teamPending=null;$('teamConfirm').disabled=true;skillPending=true;try{drawAI(await api('/api/local-ai/plan-skill',{model:$('aiModel').value,prompt}));}catch(e){skillPending=false;$('skillPlan').textContent=e.message;}};
$('skillRun').onclick=async()=>{const s=chosenSkill();if(!s||running||skillWorking)return;skillWorking=true;skillButtons();try{const result=await api('/api/run',{steps:[{tool:'niko-python',action:s.id,input:$('skillInput').value}]});$('skillResult').hidden=false;$('skillResult').textContent=result.ok?result.output:result.results.at(-1)?.output||'Échec';$('skillStatus').textContent=result.ok?'Exécution terminée · résultat réel':'Échec de la compétence';}catch(e){$('skillStatus').textContent=e.message;}finally{skillWorking=false;await refresh();skillButtons();}};
$('skillToFlow').onclick=()=>{const s=chosenSkill();if(!s)return;$('action').value=s.id;$('chain').checked=false;renderSteps();$('inputText').value=$('skillInput').value;location.hash='workflow';$('inputText').focus();};
$('skillTeam').onclick=async()=>{if(aiBusy||!aiTeamReady||skillWorking)return;const prompt=$('skillMission').value.trim();if(!prompt){$('skillPlan').textContent='Saisis une mission.';return;}teamPending=null;$('teamConfirm').disabled=true;skillPending=true;try{drawAI(await api('/api/local-ai/plan-team',{prompt}));}catch(e){skillPending=false;$('skillPlan').textContent=e.message;}};
renderSteps();refresh();setInterval(()=>{if(!running&&!skillWorking)refresh();},15000);aiButtons();pollAI();teamHistory();

// File inbox, export and local MCP. Imported content is always plain text, never markup.
let inboxDocs=[], formats=[], loadedFileText=null, fileBusy=false, filePollBusy=false, lastFileMessage="";
let assemblyClips=[],assemblyPlanKey='',assemblyWorking=false;
let activeDocument=null,universalRegistry=null;
let voiceCaptionReady=false;
let proCatalog=[],proReport=null,proInputSnapshot=null;
function fileButtons(){assemblyButtons();voiceCaptionButtons();const subtitleReady=!!activeDocument&&activeDocument.id===$('fileList').value&&activeDocument.format===$('documentFormat').value&&activeDocument.extraction==='subtitle-cues'&&!activeDocument.truncated;$('subtitleTools').hidden=!subtitleReady;$('subtitlePrepare').disabled=!subtitleReady||fileBusy||aiBusy;$('voiceStart').disabled=aiBusy||fileBusy||!$('voiceModel').value||!$('fileList').value;registryActions();proButtons();mcpProButtons();recoveryButtons();const doc=inboxDocs.find(x=>x.id===$('fileList').value);$('filePick').disabled=fileBusy||aiBusy;$('backupExport').disabled=fileBusy||aiBusy;$('backupVerify').disabled=fileBusy||aiBusy;$('fileRead').disabled=!doc||fileBusy;$('fileInspect').disabled=!doc||fileBusy||aiBusy;$('audioConvert').disabled=!doc||fileBusy||aiBusy;$('streamConvert').disabled=!doc||fileBusy||aiBusy;$('imageConvert').disabled=!doc||fileBusy||aiBusy;$('videoProcess').disabled=!doc||fileBusy||aiBusy;$('transcodePlan').disabled=!doc||fileBusy||aiBusy;$('transcodeRun').disabled=!doc||fileBusy||aiBusy;$('meshConvert').disabled=!doc||fileBusy||aiBusy;$('meshPreview').disabled=!doc||fileBusy||aiBusy;$('neuralTest').disabled=fileBusy||aiBusy;$('depthRun').disabled=!doc||fileBusy||aiBusy;$('reliefRun').disabled=!doc||fileBusy||aiBusy;$('reliefPreview').disabled=!doc||fileBusy||aiBusy;$('materialRun').disabled=!doc||fileBusy||aiBusy;$('documentExtract').disabled=!doc||fileBusy||aiBusy;$('documentRead').disabled=!doc||fileBusy||aiBusy;$('documentToSkill').disabled=!activeDocument||activeDocument.id!==$('fileList').value||fileBusy||aiBusy;$('documentToExport').disabled=$('documentToSkill').disabled;$('materialPreview').disabled=!doc||fileBusy||aiBusy;$('meshOptimize').disabled=!doc||fileBusy||aiBusy;$('fileExport').disabled=!doc||fileBusy||aiBusy;$('exportCreate').disabled=fileBusy||aiBusy||!$('exportFormat').value;$('fileToSkill').disabled=loadedFileText===null;}
function showFile(){if(activeDocument&&activeDocument.id!==$('fileList').value){activeDocument=null;$('documentReport').textContent='';$('documentReport').hidden=true;}const doc=inboxDocs.find(x=>x.id===$('fileList').value);$('fileDetails').textContent=doc?`${doc.name} · ${doc.bytes} octets · SHA-256 ${doc.sha256}`:'';fileButtons();}
async function loadFiles(){try{const docs=await api('/api/inbox/list'),previous=$('fileList').value;inboxDocs=docs;refreshAssemblyLuts();const retained=assemblyClips.filter(c=>docs.some(d=>d.id===c.id));if(retained.length!==assemblyClips.length){assemblyClips=retained;assemblyPlanKey='';renderAssembly();$('assemblyReport').textContent='Source indisponible : montage à revérifier.';}const vp=$('voiceModel').value;$('voiceModel').replaceChildren();const vb=el('option','Choisir le modèle Tiny Q5_1');vb.value='';$('voiceModel').append(vb);for(const d of docs){if(d.name.toLowerCase().endsWith('.bin')){const v=el('option',d.name);v.value=d.id;$('voiceModel').append(v);}}if(docs.some(d=>d.id===vp))$('voiceModel').value=vp;$('fileList').replaceChildren();const blank=el('option','Choisir un fichier');blank.value='';$('fileList').append(blank);for(const d of docs){const opt=el('option',d.name);opt.value=d.id;$('fileList').append(opt);}if(docs.some(x=>x.id===previous))$('fileList').value=previous;showFile();}catch(e){$('fileStatus').textContent=e.message;}}
async function pollFiles(){if(filePollBusy)return;filePollBusy=true;try{const status=await api('/api/inbox/status');const was=fileBusy;fileBusy=status.busy===true;if(status.message)$('fileStatus').textContent=status.message;if(!fileBusy&&(was||status.message!==lastFileMessage))await loadFiles();lastFileMessage=status.message;fileButtons();}catch(e){/* Desktop mocked bridges may not implement the inbox. */}finally{filePollBusy=false;}}
$('fileList').onchange=()=>{$('fileInspectResult').textContent='';$('transcodeReport').textContent='';$('transcodeStart').value='';$('transcodeEnd').value='';loadedFileText=null;$('fileText').hidden=true;showFile();};
$('fileRefresh').onclick=loadFiles;
$('filePick').onclick=async()=>{if(aiBusy||fileBusy)return;try{await api('/api/inbox/pick');$('fileStatus').textContent='Sélection Android ouverte';}catch(e){$('fileStatus').textContent=e.message;}};
$('fileInspect').onclick=async()=>{const id=$('fileList').value;if(!id||aiBusy||fileBusy)return;try{const r=await api('/api/inbox/inspect',{id});if($('fileList').value!==id)return;$('fileInspectResult').textContent=r.recognized?'Signature : '+r.extension+' · '+r.mime+' · '+r.family+' · '+r.bytesExamined+' octets examinés.':'Signature inconnue ; aucun format garanti.';}catch(e){if($('fileList').value===id)$('fileInspectResult').textContent=e.message;}};
function proSelected(){return proCatalog.find(x=>x.id===$('proKind').value);}
function proButtons(){
  $('proExample').disabled=!proSelected()||fileBusy||aiBusy;
  $('proRun').disabled=!proSelected()||fileBusy||aiBusy;
  $('proExport').disabled=!proReport||proInputSnapshot!==$('proInput').value||proReport.studio!==$('proKind').value||fileBusy||aiBusy||!formats.some(f=>f.id==='json');
}
function proClear(){proReport=null;proInputSnapshot=null;$('proResult').hidden=true;$('proResult').textContent='';$('proStatus').textContent='';proButtons();}
function proExample(){const f=proSelected();if(f){$('proDescription').textContent=f.description;$('proInput').value=JSON.stringify(f.example,null,2);}else{$('proDescription').textContent='';$('proInput').value='';}proClear();}
$('proLoad').onclick=async()=>{try{
  proCatalog=await api('/api/studios/catalog');
  const select=$('proKind');select.replaceChildren();for(const f of proCatalog){const o=el('option',f.label);o.value=f.id;select.append(o);}
  select.disabled=!proCatalog.length;proExample();
}catch(e){proCatalog=[];$('proKind').replaceChildren();$('proKind').disabled=true;proClear();$('proStatus').textContent=e.message;}};
$('proKind').onchange=proExample;$('proExample').onclick=proExample;$('proInput').oninput=proClear;
$('proRun').onclick=async()=>{if($('proRun').disabled)return;const studio=$('proKind').value,source=$('proInput').value;proClear();try{
  // Preserve the original JSON for strict duplicate-key validation in Python.
  const parameters=JSON.parse(source);
  if(!parameters||Array.isArray(parameters)||typeof parameters!=='object')throw Error('Objet JSON requis');
  if(source.length>60000)throw Error('Paramètres hors limites');
  const raw='{"studio":'+JSON.stringify(studio)+',"parameters":'+source+'}';
  const response=JSON.parse(window.NikoNative.request('/api/studios/run',raw));
  if(response.status!==200)throw Error(response.value.error||'Erreur studio');
  if(studio!==$('proKind').value||source!==$('proInput').value)return;
  proReport=response.value;proInputSnapshot=source;$('proResult').textContent=JSON.stringify(proReport,null,2);$('proResult').hidden=false;$('proStatus').textContent='Calcul local terminé ; rapport prêt.';
}catch(e){$('proStatus').textContent=e.message;}proButtons();};
$('proExport').onclick=()=>{if(!$('proExport').disabled){const raw=JSON.stringify(proReport,null,2);if(raw.length>80000){$('proStatus').textContent='Rapport trop volumineux pour cet export';return;}$('exportFormat').value='json';$('exportInput').value=raw;fileButtons();}};
function registrySelected(){return universalRegistry?.formats.find(f=>f.id===$('registryFormat').value);}
function registryActions(){
  const f=registrySelected();
  $('registryCreate').disabled=!f||fileBusy||aiBusy||!formats.some(x=>x.id===f.id)||!f.operations.some(o=>o.kind==='create');
  $('registryAnalyze').disabled=!f||fileBusy||aiBusy||!inboxDocs.some(x=>x.id===$('fileList').value)||!Array.from($('documentFormat').options).some(o=>o.value===f.id);
}
function registryDetail(){
  const f=registrySelected(),out=$('registryDetail');
  out.hidden=!f;
  out.textContent=f?[
    f.id.toUpperCase()+' · '+f.family,
    'Signatures : '+(f.signatureKinds.join(', ')||'non spécifiques'),
    'Alias (non comptés) : '+(f.aliases.join(', ')||'aucun'),
    ...f.operations.map(o=>o.kind+' · '+o.engine+' — '+o.scope+(o.conditional?' [selon appareil/codec]':'')),
    ...(f.operations.length?[]:['Identification uniquement — ni lecture ni conversion.'])
  ].join('\n'):'';
  registryActions();
}
function registryRender(){
  const select=$('registryFormat'),previous=select.value,mode=$('registryFilter').value,q=$('registrySearch').value.trim().toLowerCase();
  select.replaceChildren();
  const list=(universalRegistry?.formats||[]).filter(f=>(mode==='all'||mode===f.tier||f.operations.some(o=>o.kind===mode))&&(!q||[f.id,f.family,...f.aliases].some(x=>x.toLowerCase().includes(q))));
  for(const f of list){const opt=el('option',f.id.toUpperCase()+' · '+f.family);opt.value=f.id;select.append(opt);}
  select.disabled=!list.length;if(list.some(f=>f.id===previous))select.value=previous;
  registryDetail();
}
$('registryLoad').onclick=async()=>{try{
  universalRegistry=await api('/api/files/registry');const s=universalRegistry.summary;
  $('registrySummary').textContent=s.operational+' / '+s.target+' opérationnels · '+s.registered+' référencés · '+s.signatureOnly+' signature seule · '+s.creation+' créables · '+s.conditionalOnly+' opérationnels sous conditions uniquement';
  registryRender();
}catch(e){universalRegistry=null;$('registrySummary').textContent=e.message;registryRender();}};
$('registryFilter').onchange=registryRender;$('registrySearch').oninput=registryRender;$('registryFormat').onchange=registryDetail;
$('registryCreate').onclick=()=>{const f=registrySelected();if(f&&!$('registryCreate').disabled){$('exportFormat').value=f.id;$('exportInput').value=formats.find(x=>x.id===f.id).example;fileButtons();}};
$('registryAnalyze').onclick=()=>{const f=registrySelected();if(f&&!$('registryAnalyze').disabled){$('documentEngine').open=true;$('documentFormat').value=f.id;$('documentFormat').onchange();}};
$('documentExtract').onclick=async()=>{const id=$('fileList').value;if(!id||aiBusy||fileBusy)return;activeDocument=null;$('documentReport').textContent='';$('documentReport').hidden=true;fileButtons();try{await api('/api/inbox/document-extract',{id,format:$('documentFormat').value});$('fileStatus').textContent='Extraction demandée.';}catch(e){$('fileStatus').textContent=e.message;}};
$('documentFormat').onchange=()=>{activeDocument=null;$('documentReport').textContent='';$('documentReport').hidden=true;fileButtons();};
$('documentRead').onclick=async()=>{activeDocument=null;try{const d=await api('/api/inbox/document-report');if(!d.report||d.report.id!==$('fileList').value||d.report.format!==$('documentFormat').value)throw Error('Aucun rapport pour ce document.');activeDocument=d.report;$('documentReport').textContent=(d.report.truncated?'[Aperçu tronqué]\n':'')+(d.report.text||'[Aucun texte extrait]');$('documentReport').hidden=false;}catch(e){$('documentReport').textContent='';$('documentReport').hidden=true;$('fileStatus').textContent=e.message;}fileButtons();};
$('documentToSkill').onclick=()=>{if(activeDocument&&activeDocument.id===$('fileList').value)$('skillInput').value=activeDocument.text;};
$('subtitlePrepare').onclick=()=>{try{if($('subtitlePrepare').disabled||!activeDocument||activeDocument.id!==$('fileList').value||activeDocument.format!==$('documentFormat').value||activeDocument.extraction!=='subtitle-cues'||activeDocument.truncated)return;const value=$('subtitleShift').value;if(!/^-?\d+$/.test(value))throw Error('Décalage entier requis');const shift=Number(value),fmt=$('subtitleTarget').value;if(!Number.isSafeInteger(shift)||Math.abs(shift)>86399999||!['srt','vtt'].includes(fmt))throw Error('Paramètres invalides');const cues=JSON.parse(activeDocument.text);if(!Array.isArray(cues)||cues.length<1||cues.length>200)throw Error('Rapport invalide');const out=cues.map(c=>{const start=c.start_ms+shift,end=c.end_ms+shift;if(!Number.isSafeInteger(c.start_ms)||!Number.isSafeInteger(c.end_ms)||start<0||start>=end||end>86399999)throw Error('Décalage hors chronologie : aucun sous-titre supprimé');return {start_ms:start,end_ms:end,text:c.text};});$('exportFormat').value=fmt;$('exportInput').value=JSON.stringify(out);$('fileStatus').textContent='Conversion préparée. Créer le fichier pour choisir la destination.';fileButtons();}catch(e){$('fileStatus').textContent=e.message;}};
$('documentToExport').onclick=()=>{if(activeDocument&&activeDocument.id===$('fileList').value){$('exportFormat').value='txt';$('exportInput').value=activeDocument.text;fileButtons();}};
async function runMaterial(preview){const id=$('fileList').value;if(!id||aiBusy||fileBusy)return;try{await api('/api/inbox/material',{id,grid:Number($('reliefGrid').value),height:Number($('reliefHeight').value),edge:Number($('reliefEdge').value),keep:Number($('reliefKeep').value),texture:Number($('materialTexture').value),rough:Number($('materialRough').value),metal:Number($('materialMetal').value),mode:$('materialMode').value,preview});$('fileStatus').textContent='Construction du matériau demandée.';}catch(e){$('fileStatus').textContent=e.message;}}
$('materialRun').onclick=()=>runMaterial(false);
$('materialPreview').onclick=()=>runMaterial(true);
async function runRelief(preview){const id=$('fileList').value;if(!id||aiBusy||fileBusy)return;try{await api('/api/inbox/relief',{id,from:$('reliefFrom').value,to:preview?'glb':$('reliefTo').value,grid:Number($('reliefGrid').value),height:Number($('reliefHeight').value),edge:Number($('reliefEdge').value),keep:Number($('reliefKeep').value),preview});$('fileStatus').textContent='Construction du relief demandée.';}catch(e){$('fileStatus').textContent=e.message;}}
$('reliefRun').onclick=()=>runRelief(false);
$('reliefPreview').onclick=()=>runRelief(true);
$('depthRun').onclick=async()=>{const id=$('fileList').value;if(!id||aiBusy||fileBusy)return;try{await api('/api/inbox/depth-map',{id,side:Number($('depthSide').value)});$('fileStatus').textContent='Estimation de profondeur demandée.';}catch(e){$('fileStatus').textContent=e.message;}};
$('neuralTest').onclick=async()=>{if(aiBusy||fileBusy)return;try{await api('/api/neural/test',{provider:$('neuralProvider').value});$('neuralReport').hidden=false;$('neuralReport').textContent='Diagnostic demandé. Lire le rapport après la fin du calcul.';$('fileStatus').textContent='Diagnostic ONNX demandé.';}catch(e){$('fileStatus').textContent=e.message;}};
$('neuralRead').onclick=async()=>{try{const r=await api('/api/neural/report');$('neuralReport').hidden=false;$('neuralReport').textContent=r.report?JSON.stringify(r.report,null,2):'Aucun rapport réussi disponible.';}catch(e){$('neuralReport').hidden=false;$('neuralReport').textContent=e.message;}};
$('meshPreview').onclick=async()=>{const id=$('fileList').value;if(!id||aiBusy||fileBusy)return;try{await api('/api/inbox/preview-mesh',{id,from:$('meshFrom').value});$('fileStatus').textContent='Préparation de l’aperçu 3D.';}catch(e){$('fileStatus').textContent=e.message;}};
$('meshOptimize').onclick=async()=>{const id=$('fileList').value;if(!id||aiBusy||fileBusy)return;try{await api('/api/inbox/optimize-mesh',{id,from:$('meshFrom').value,to:$('meshTo').value,keep:Number($('meshKeep').value),ppm:Number($('meshError').value),lock:$('meshBorder').checked});$('fileStatus').textContent='Optimisation LOD demandée ; résultat à confirmer.';}catch(e){$('fileStatus').textContent=e.message;}};
$('meshConvert').onclick=async()=>{const id=$('fileList').value;if(!id||aiBusy||fileBusy)return;try{await api('/api/inbox/convert-mesh',{id,from:$('meshFrom').value,to:$('meshTo').value});$('fileStatus').textContent='Conversion 3D demandée ; résultat à confirmer.';}catch(e){$('fileStatus').textContent=e.message;}};
// Ordered session-only assembly; user content is rendered as text, never HTML.
function assemblyArgs(){
    if(assemblyClips.length<2||assemblyClips.length>4)throw Error('Choisir 2 à 4 plans.');
    const clips=assemblyClips.map(c=>{
        if(!/^[a-f0-9]{32}$/.test(c.id)||!inboxDocs.some(d=>d.id===c.id))throw Error('Source indisponible.');
        if(c.start===''&&c.end==='')return {id:c.id};
        if(!/^\d+$/.test(c.start)||!/^\d+$/.test(c.end))throw Error('Début et fin entiers requis.');
        const startMs=Number(c.start),endMs=Number(c.end);
        if(!Number.isSafeInteger(startMs)||!Number.isSafeInteger(endMs)||startMs<0||endMs>120000||endMs-startMs<500)throw Error('Plage invalide : 500 ms minimum, 120 s maximum.');
        return {id:c.id,startMs,endMs};
    });
    const args={clips,codec:$('assemblyCodec').value,profile:Number($('assemblyProfile').value),quality:Number($('assemblyQuality').value),look:$('assemblyLook').value};
    const lutId=$('assemblyLut').value;
    if(lutId){
        if(!/^[a-f0-9]{32}$/.test(lutId)||!inboxDocs.some(d=>d.id===lutId&&typeof d.name==='string'&&d.name.toLowerCase().endsWith('.cube'))||clips.some(c=>c.id===lutId))throw Error('LUT indisponible ou incompatible.');
        const raw=$('assemblyLutStrength').value;
        if(!/^\d+$/.test(raw)||!Number.isInteger(Number(raw))||Number(raw)<0||Number(raw)>100)throw Error('Intensité LUT invalide.');
        args.lutId=lutId;args.lutStrength=Number(raw);
    }
    const readFade=id=>{
        const raw=$(id).value;
        if(!/^\d+$/.test(raw)||!Number.isSafeInteger(Number(raw))||Number(raw)>5000)throw Error('Fondu : durée entière de 0 à 5000 ms.');
        return Number(raw);
    };
    const fadeInMs=readFade('assemblyFadeIn'),fadeOutMs=readFade('assemblyFadeOut');
    if(clips.every(c=>c.startMs!==undefined)&&fadeInMs+fadeOutMs>clips.reduce((n,c)=>n+c.endMs-c.startMs,0))throw Error('Fondus plus longs que le montage.');
    if(fadeInMs||fadeOutMs){args.fadeInMs=fadeInMs;args.fadeOutMs=fadeOutMs;}
    if($('assemblyAudioFades').checked){if(!fadeInMs&&!fadeOutMs)throw Error('Indiquer une durée de fondu.');args.audioFades=true;}
    return args;
}
function refreshAssemblyLuts(){
    const select=$('assemblyLut'),previous=select.value;
    select.replaceChildren();const blank=el('option','Aucune LUT');blank.value='';select.append(blank);
    for(const d of inboxDocs)if(typeof d.name==='string'&&d.name.toLowerCase().endsWith('.cube')){const opt=el('option',d.name);opt.value=d.id;select.append(opt);}
    if(previous&&Array.from(select.options).some(o=>o.value===previous))select.value=previous;
    else if(previous){assemblyPlanKey='';$('assemblyReport').textContent='LUT indisponible : sélectionner de nouveau et vérifier.';}
}
function assemblyButtons(){
    const locked=assemblyWorking||fileBusy||aiBusy;
    $('assemblyAdd').disabled=locked||assemblyClips.length>=4||!inboxDocs.some(d=>d.id===$('fileList').value);
    let key='';try{key=JSON.stringify(assemblyArgs());}catch(e){}
    $('assemblyPlan').disabled=locked||!key;
    $('assemblyRun').disabled=locked||!key||key!==assemblyPlanKey;
    for(const id of ['assemblyCodec','assemblyProfile','assemblyQuality','assemblyLook','assemblyLut'])$(id).disabled=locked;
    for(const id of ['assemblyFadeIn','assemblyFadeOut','assemblyAudioFades'])$(id).disabled=locked;
    $('assemblyLutStrength').disabled=locked||!$('assemblyLut').value;
    $('assemblyLutStrengthValue').textContent=$('assemblyLutStrength').value+' %';
    for(const control of $('assemblyClips').querySelectorAll('[data-assembly-control]'))control.disabled=locked||control.dataset.limit==='true';
}
function invalidateAssembly(message='Montage modifié : vérifier le plan.'){
    assemblyPlanKey='';$('assemblyReport').textContent=message;assemblyButtons();
}
function renderAssembly(){
    const list=$('assemblyClips');list.replaceChildren();
    assemblyClips.forEach((clip,i)=>{
        const row=el('div',undefined,'engine-row');row.style.display='block';
        const d=inboxDocs.find(x=>x.id===clip.id);
        row.append(el('strong','Plan '+(i+1)+' · '+(d?d.name:'Source indisponible')));
        for(const [key,label] of [['start','Début (ms)'],['end','Fin (ms)']]){
            const input=el('input');input.type='number';input.min=key==='start'?'0':'500';input.max='120000';input.step='1';input.value=clip[key];
            input.id='assembly'+(key==='start'?'Start':'End')+i;input.dataset.assemblyControl='1';input.placeholder='Plan entier';
            const l=el('label',label);l.htmlFor=input.id;row.append(l,input);
            input.oninput=()=>{clip[key]=input.value;invalidateAssembly();};
        }
        const actions=el('div',undefined,'actions');
        for(const [name,title,delta] of [['Up','Monter',-1],['Down','Descendre',1],['Remove','Retirer',0]]){
            const b=el('button',title);b.id='assembly'+name+i;b.dataset.assemblyControl='1';b.dataset.limit=String(delta!==0&&(i+delta<0||i+delta>=assemblyClips.length));
            b.onclick=()=>{if(assemblyWorking||fileBusy||aiBusy)return;
                if(delta===0)assemblyClips.splice(i,1);
                else if(i+delta>=0&&i+delta<assemblyClips.length)[assemblyClips[i],assemblyClips[i+delta]]=[assemblyClips[i+delta],assemblyClips[i]];
                renderAssembly();invalidateAssembly();
            };actions.append(b);
        }
        row.append(actions);list.append(row);
    });
    assemblyButtons();
}
$('assemblyAdd').onclick=()=>{const id=$('fileList').value;if(assemblyWorking||fileBusy||aiBusy||assemblyClips.length>=4||!inboxDocs.some(d=>d.id===id))return;assemblyClips.push({id,start:'',end:''});renderAssembly();invalidateAssembly();};
for(const id of ['assemblyCodec','assemblyProfile','assemblyQuality','assemblyLook','assemblyLut'])$(id).onchange=()=>invalidateAssembly();
$('assemblyLutStrength').oninput=()=>invalidateAssembly();
for(const id of ['assemblyFadeIn','assemblyFadeOut','assemblyAudioFades'])$(id).oninput=()=>invalidateAssembly();
$('assemblyPlan').onclick=async()=>{
    if(assemblyWorking||fileBusy||aiBusy)return;
    let a;try{a=assemblyArgs();}catch(e){invalidateAssembly(e.message);return;}
    const key=JSON.stringify(a);assemblyPlanKey='';assemblyWorking=true;assemblyButtons();
    try{
        const p=await api('/api/inbox/assembly-plan',a);
        if(JSON.stringify(assemblyArgs())!==key)return;
        if(p.clipCount!==a.clips.length||!Number.isSafeInteger(p.durationMs)||p.durationMs<1000||p.durationMs>120000)throw Error('Rapport de montage invalide.');
        if(a.lutId?(!Number.isInteger(p.lutSize)||p.lutSize<2||p.lutSize>33||p.lutStrength!==a.lutStrength):(p.lutSize!==0||p.lutStrength!==0))throw Error('Rapport LUT invalide.');
        if((p.audioFades!==undefined&&p.audioFades!==Boolean(a.audioFades))||(a.audioFades&&p.audioFades!==true))throw Error('Rapport des fondus audio invalide.');
        if(p.fadeInMs!==(a.fadeInMs||0)||p.fadeOutMs!==(a.fadeOutMs||0)||p.fadeInMs+p.fadeOutMs>p.durationMs)throw Error('Rapport des fondus invalide.');
        assemblyPlanKey=key;$('assemblyReport').textContent=(p.fadeInMs||p.fadeOutMs?(p.audioFades?'Fondus audio/vidéo ':'Fondus vidéo ')+p.fadeInMs+' / '+p.fadeOutMs+' ms · ':'')+(p.lutSize?'LUT '+p.lutSize+'³ à '+p.lutStrength+' % · ':'')+p.clipCount+' plans · '+p.durationMs+' ms · '+p.width+' × '+p.height+' · '+Math.round(p.estimatedBytes/1048576)+' Mio estimés · '+p.reason;
    }catch(e){$('assemblyReport').textContent=e.message;}finally{assemblyWorking=false;assemblyButtons();}
};
$('assemblyRun').onclick=async()=>{
    if(assemblyWorking||fileBusy||aiBusy)return;
    let a;try{a=assemblyArgs();}catch(e){invalidateAssembly(e.message);return;}
    if(JSON.stringify(a)!==assemblyPlanKey)return;
    assemblyWorking=true;assemblyPlanKey='';assemblyButtons();
    try{const r=await api('/api/inbox/assemble-video',a);if(r.requested!==true)throw Error('Montage non demandé.');$('assemblyReport').textContent='Montage demandé ; vérifier le statut du fichier avant de relancer.';}
    catch(e){$('assemblyReport').textContent=e.message;}finally{assemblyWorking=false;assemblyButtons();}
};

function transcodeArgs(){const a={id:$('fileList').value,codec:$('transcodeCodec').value,profile:Number($('transcodeProfile').value),quality:Number($('transcodeQuality').value),look:$('transcodeLook').value};const s=$('transcodeStart').value,e=$('transcodeEnd').value;if(s!==''||e!==''){a.startMs=/^\d+$/.test(s)?Number(s):null;a.endMs=/^\d+$/.test(e)?Number(e):null;}return a;}
for(const key of ['transcodeCodec','transcodeProfile','transcodeQuality','transcodeLook','transcodeStart','transcodeEnd'])$(key).onchange=()=>{$('transcodeReport').textContent='';};
$('transcodePlan').onclick=async()=>{const args=transcodeArgs();if(!args.id||aiBusy||fileBusy)return;try{const p=await api('/api/inbox/video-plan',args);if(JSON.stringify(transcodeArgs())!==JSON.stringify(args))return;$('transcodeReport').textContent=p.width+' × '+p.height+' · '+Math.round(p.bitrate/1000)+' kbit/s cible · '+Math.round(p.estimatedBytes/1048576)+' Mio estimés · '+p.reason+' · look '+(p.look||args.look)+(Number.isFinite(p.durationMs)?' · '+p.durationMs+' ms':'');}catch(e){if(JSON.stringify(transcodeArgs())===JSON.stringify(args))$('transcodeReport').textContent=e.message;}};
$('transcodeRun').onclick=async()=>{const args=transcodeArgs();if(!args.id||aiBusy||fileBusy)return;try{await api('/api/inbox/transcode-video',args);$('fileStatus').textContent='Transcodage demandé ; résultat à confirmer.';}catch(e){$('fileStatus').textContent=e.message;}};
$('videoProcess').onclick=async()=>{const id=$('fileList').value;if(!id||aiBusy||fileBusy)return;const format=$('videoTarget').value;const seconds=Number($('videoPosition').value);if(!Number.isFinite(seconds)||seconds<0||seconds>600){$('fileStatus').textContent='Position vidéo invalide';return;}try{await api('/api/inbox/process-video',{id,format,positionMs:format==='jpg'?Math.round(seconds*1000):0});$('fileStatus').textContent='Traitement vidéo demandé ; résultat à confirmer.';}catch(e){$('fileStatus').textContent=e.message;}};
$('imageConvert').onclick=async()=>{const id=$('fileList').value;if(!id||aiBusy||fileBusy)return;try{await api('/api/inbox/convert-image',{id,format:$('imageTarget').value,side:Number($('imageSide').value),quality:Number($('imageQuality').value)});$('fileStatus').textContent='Conversion image demandée ; résultat à confirmer.';}catch(e){$('fileStatus').textContent=e.message;}};
$('streamConvert').onclick=async()=>{const id=$('fileList').value;if(!id||aiBusy||fileBusy)return;try{await api('/api/inbox/stream-audio',{id,format:$('streamTarget').value});$('fileStatus').textContent='Conversion par blocs demandée ; résultat à confirmer.';}catch(e){$('fileStatus').textContent=e.message;}};
$('audioConvert').onclick=async()=>{const id=$('fileList').value;if(!id||aiBusy||fileBusy)return;try{await api('/api/inbox/convert-audio',{id,format:$('audioTarget').value,rate:Number($('audioRate').value),normalize:$('audioNormalize').checked});$('fileStatus').textContent='Conversion demandée ; résultat à confirmer.';}catch(e){$('fileStatus').textContent=e.message;}};
$('fileRead').onclick=async()=>{loadedFileText=null;try{const d=await api('/api/inbox/read',{id:$('fileList').value});loadedFileText=d.text;$('fileText').textContent=d.text;$('fileText').hidden=false;}catch(e){$('fileStatus').textContent=e.message;}fileButtons();};
$('fileToSkill').onclick=()=>{if(loadedFileText!==null){$('skillInput').value=loadedFileText;location.hash='skills';$('skillInput').focus();}};
$('fileSearch').onclick=async()=>{loadedFileText=null;try{const matches=await api('/api/inbox/search',{query:$('fileQuery').value});$('fileText').textContent=matches.length?matches.map(x=>`${x.name} · ligne ${x.line}: ${x.excerpt}`).join('\n'):'Aucun résultat';$('fileText').hidden=false;}catch(e){$('fileStatus').textContent=e.message;}fileButtons();};
$('fileExport').onclick=async()=>{if(fileBusy||aiBusy)return;try{await api('/api/inbox/export',{id:$('fileList').value});}catch(e){$('fileStatus').textContent=e.message;}};
$('exportExample').onclick=()=>{const f=formats.find(x=>x.id===$('exportFormat').value);if(f)$('exportInput').value=f.example;};
$('exportFormat').onchange=fileButtons;
$('exportCreate').onclick=async()=>{if(fileBusy||aiBusy)return;try{await api('/api/files/create',{format:$('exportFormat').value,text:$('exportInput').value});$('fileStatus').textContent='Création demandée';}catch(e){$('fileStatus').textContent=e.message;}};
let mcpProCatalog=null;
function mcpProSelected(){return mcpProCatalog?.tools.find(t=>t.name===$('mcpProTool').value);}
function mcpProButtons(){
  const blocked=fileBusy||aiBusy;
  $('mcpProRun').disabled=blocked||!mcpProSelected()||!$('mcpProConsent').checked;
  $('mcpProRead').disabled=blocked||!mcpProCatalog?.resources.some(r=>r.uri===$('mcpProResource').value);
  $('mcpProAudit').disabled=blocked;
}
function mcpProReset(){ $('mcpProConsent').checked=false;$('mcpProOutput').hidden=true;$('mcpProOutput').textContent='';mcpProButtons();}
function mcpProSelect(){
  const t=mcpProSelected();$('mcpProSchema').hidden=!t;$('mcpProSchema').textContent=t?JSON.stringify(t.inputSchema,null,2):'';
  $('mcpProArgs').value=t&&!t.name.startsWith('studio.')?'{"input":""}':'{}';mcpProReset();
}
function mcpProFilter(){
  const select=$('mcpProTool'),q=$('mcpProFilter').value.toLowerCase(),prev=select.value;
  select.replaceChildren();const tools=(mcpProCatalog?.tools||[]).filter(t=>(t.name+' '+t.title).toLowerCase().includes(q));
  for(const t of tools){const opt=el('option',t.name+' · '+t.title);opt.value=t.name;select.append(opt);}
  select.disabled=!tools.length;if(tools.some(t=>t.name===prev))select.value=prev;mcpProSelect();
}
function mcpProShow(value){$('mcpProOutput').textContent=JSON.stringify(value,null,2);$('mcpProOutput').hidden=false;}
$('mcpProLoad').onclick=async()=>{try{
  mcpProCatalog=await api('/api/mcp-pro/catalog');
  $('mcpProStatus').textContent=mcpProCatalog.tools.length+' outils · '+mcpProCatalog.resources.length+' ressources · MCP '+mcpProCatalog.protocolVersion;
  const r=$('mcpProResource');r.replaceChildren();for(const item of mcpProCatalog.resources){const opt=el('option',item.name);opt.value=item.uri;r.append(opt);}r.disabled=!r.options.length;mcpProFilter();
}catch(e){mcpProCatalog=null;$('mcpProResource').replaceChildren();$('mcpProResource').disabled=true;mcpProFilter();$('mcpProStatus').textContent=e.message;}};
$('mcpProFilter').oninput=mcpProFilter;$('mcpProTool').onchange=mcpProSelect;
$('mcpProArgs').oninput=mcpProReset;$('mcpProConsent').onchange=mcpProButtons;
$('mcpProResource').onchange=mcpProReset;
$('mcpProRun').onclick=async()=>{if($('mcpProRun').disabled)return;const name=$('mcpProTool').value,source=$('mcpProArgs').value;mcpProReset();try{
  const args=JSON.parse(source);if(!args||Array.isArray(args)||typeof args!=='object')throw Error('Objet JSON requis');
  const raw='{"name":'+JSON.stringify(name)+',"arguments":'+source+'}';
  const r=JSON.parse(window.NikoNative.request('/api/mcp-pro/call',raw));
  if(r.status!==200)throw Error(r.value.error||'Erreur MCP');
  mcpProShow(r.value);$('mcpProStatus').textContent=r.value.isError?'Appel refusé par le moteur':'Appel local terminé';
}catch(e){$('mcpProStatus').textContent=e.message;}};
$('mcpProRead').onclick=async()=>{if($('mcpProRead').disabled)return;mcpProReset();try{mcpProShow(await api('/api/mcp-pro/read',{uri:$('mcpProResource').value}));}catch(e){$('mcpProStatus').textContent=e.message;}};
$('mcpProAudit').onclick=async()=>{if($('mcpProAudit').disabled)return;mcpProReset();try{mcpProShow(await api('/api/mcp-pro/audit'));}catch(e){$('mcpProStatus').textContent=e.message;}};
$('mcpRun').onclick=async()=>{const btn=$('mcpRun');btn.disabled=true;try{const r=await api('/api/mcp/call',{name:$('mcpTool').value,input:$('mcpInput').value});$('mcpOutput').textContent=JSON.stringify(r,null,2);$('mcpOutput').hidden=false;}catch(e){$('mcpOutput').textContent=e.message;$('mcpOutput').hidden=false;}finally{btn.disabled=false;}};
(async()=>{try{formats=await api('/api/files/formats');for(const f of formats){const opt=el('option',f.id.toUpperCase()+' · '+f.label);opt.value=f.id;$('exportFormat').append(opt);}fileButtons();}catch(e){$('fileStatus').textContent=e.message;}try{const r=await api('/api/mcp/tools');for(const t of r.tools){const opt=el('option',t.name);opt.value=t.name;$('mcpTool').append(opt);}}catch(e){$('mcpOutput').textContent=e.message;}await loadFiles();await pollFiles();})();
setInterval(pollFiles,1500);

$('exactCalculate').onclick=async()=>{const button=$('exactCalculate'),out=$('exactResult');button.disabled=true;out.textContent='';try{const r=await api('/api/smart/calculate',{expression:$('exactExpression').value});out.textContent='Résultat exact : '+r.result+' · sans LLM';}catch(e){out.textContent=e.message;}finally{button.disabled=false;}};
$('skillDirect').onclick=async()=>{try{const r=await api('/api/smart/route',{prompt:$('skillMission').value});if(!r.action){$('skillPlan').textContent='Aucun identifiant exact : utilise Qwen ou le catalogue.';return;}$('skillSearch').value='';renderSkillCatalog();$('skillSelect').value=r.action;skillDetail();$('skillPlan').textContent='Compétence sélectionnée sans IA. Vérifie les données puis exécute.';}catch(e){$('skillPlan').textContent=e.message;}};

$('backupExport').onclick=async()=>{if(fileBusy||aiBusy)return;try{await api('/api/backup/export');$('fileStatus').textContent='Sauvegarde demandée';}catch(e){$('fileStatus').textContent=e.message;}};

$('backupVerify').onclick=async()=>{if(fileBusy||aiBusy)return;try{await api('/api/backup/verify');$('fileStatus').textContent='Vérification demandée (aucune restauration)';}catch(e){$('fileStatus').textContent=e.message;}};

let recoveryInfo=null;
function recoveryButtons(){
  const blocked=fileBusy||aiBusy||!recoveryInfo;
  $('recoveryPrepare').disabled=blocked||recoveryInfo.active!=='original'||recoveryInfo.recoveryAvailable;
  $('recoveryActivate').disabled=blocked||!recoveryInfo.recoveryAvailable||recoveryInfo.active==='recovered';
  $('recoveryOriginal').disabled=blocked||recoveryInfo.active==='original';
}
async function recoveryRefresh(){try{recoveryInfo=await api('/api/recovery/status');$('recoveryStatus').textContent='Espace actif : '+(recoveryInfo.active==='original'?'original':'restauré')+' · '+(recoveryInfo.recoveryAvailable?'restauration disponible':'aucune restauration préparée');}catch(e){recoveryInfo=null;$('recoveryStatus').textContent=e.message;}recoveryButtons();}
$('recoveryRefresh').onclick=recoveryRefresh;
$('recoveryPrepare').onclick=async()=>{if($('recoveryPrepare').disabled)return;try{await api('/api/recovery/prepare');$('recoveryStatus').textContent='Préparation demandée ; actualise après le traitement.';}catch(e){$('recoveryStatus').textContent=e.message;}};
async function recoverySwitch(choice){if((choice==='original'?$('recoveryOriginal'):$('recoveryActivate')).disabled)return;if(!allowProjectSwitch())return;try{await api('/api/recovery/switch',{choice});$('recoveryStatus').textContent='Confirmation Android requise.';}catch(e){$('recoveryStatus').textContent=e.message;}}
$('recoveryActivate').onclick=()=>recoverySwitch('recovered');$('recoveryOriginal').onclick=()=>recoverySwitch('original');

$('voiceStart').onclick=async()=>{if(aiBusy||fileBusy)return;resetVoiceCaptions();try{const model=$('voiceModel').value,audio=$('fileList').value;if(!model||!audio||model===audio)throw new Error('Choisir le modèle et le fichier audio ou vidéo.');await api('/api/voice/transcribe',{model,audio,translate:$('voiceTranslate').checked});$('voiceOutput').textContent='Transcription en cours…';}catch(e){$('voiceOutput').textContent=e.message;}};
$('voiceCancel').onclick=async()=>{resetVoiceCaptions();try{await api('/api/voice/cancel');$('voiceOutput').textContent='Annulation demandée.';}catch(e){$('voiceOutput').textContent=e.message;}};
function voiceMatches(r){return r&&r.available&&r.state==='done'&&r.audio===$('fileList').value&&r.model===$('voiceModel').value&&r.translate===$('voiceTranslate').checked;}
function voiceCaptionButtons(){const enabled=voiceCaptionReady&&!fileBusy&&!aiBusy;$('voiceOffset').disabled=!enabled;$('voiceSrt').disabled=!enabled;$('voiceVtt').disabled=!enabled;}
function voiceTimingLabel(r){
    const t=r&&r.timing;
    if(!t)return 'Origine temporelle non documentée : vérifier le calage.';
    if(t.clock==='wav-pcm')return 'Horodatage relatif au WAV ; précision de reconnaissance à vérifier.';
    if(t.clock!=='decoded-pcm'||t.measured!==true||!Number.isFinite(t.firstPtsUs)||!Number.isFinite(t.maxDeviationUs)||!Number.isInteger(t.discontinuities))return 'Chronologie du média non vérifiée : calage manuel nécessaire.';
    return 'Origine PCM décodé : premier PTS '+(t.firstPtsUs/1000).toFixed(1)+' ms ; écart maximal '+(t.maxDeviationUs/1000).toFixed(1)+' ms ; '+t.discontinuities+' blocs hors tolérance de 50 ms. Synchronisation vidéo non certifiée.';
}
function resetVoiceCaptions(){voiceCaptionReady=false;$('voiceOffset').value='0';$('voiceTiming').textContent='';voiceCaptionButtons();}
$('voiceRead').onclick=async()=>{resetVoiceCaptions();try{const r=await api('/api/voice/status');if(r.state==='done'&&!voiceMatches(r))throw Error('Résultat associé à une autre sélection.');$('voiceOutput').textContent=!r.available?'Whisper natif indisponible':r.state==='done'?(r.text||'[Aucune parole détectée]'):r.state;if(voiceMatches(r))$('voiceTiming').textContent=voiceTimingLabel(r);voiceCaptionReady=voiceMatches(r)&&r.timed===true&&Array.isArray(r.cues)&&r.cues.length>0&&r.cues.length<=200;voiceCaptionButtons();}catch(e){$('voiceOutput').textContent=e.message;}};
function shiftVoiceCues(cues,value){
    if(typeof value!=='string'||! /^-?\d+$/.test(value))throw Error('Décalage entier requis');
    const shift=Number(value);
    if(!Number.isSafeInteger(shift)||Math.abs(shift)>86399999||!Array.isArray(cues)||cues.length<1||cues.length>200)throw Error('Paramètres hors limites');
    let previous=0;
    return cues.map(c=>{
        if(!c||!Number.isSafeInteger(c.start_ms)||!Number.isSafeInteger(c.end_ms)||c.start_ms<previous||c.end_ms<=c.start_ms||c.end_ms>86399999||typeof c.text!=='string')throw Error('Segments invalides');
        previous=c.end_ms;
        const start=c.start_ms+shift,end=c.end_ms+shift;
        if(start<0||end>86399999)throw Error('Décalage hors chronologie : aucun segment supprimé');
        return {start_ms:start,end_ms:end,text:c.text};
    });
}
async function prepareVoiceCaptions(fmt){try{if(!voiceCaptionReady||fileBusy||aiBusy)return;const r=await api('/api/voice/status');if(!voiceMatches(r)||r.timed!==true||!Array.isArray(r.cues)||r.cues.length<1||r.cues.length>200||fileBusy||aiBusy)throw Error('Segments horodatés indisponibles pour cette sélection.');const text=JSON.stringify(shiftVoiceCues(r.cues,$('voiceOffset').value));if(text.length>80000||!['srt','vtt'].includes(fmt))throw Error('Export hors limites');$('exportFormat').value=fmt;$('exportInput').value=text;$('voiceTiming').textContent=voiceTimingLabel(r);$('fileStatus').textContent='Sous-titres préparés. Créer le fichier pour choisir la destination.';fileButtons();}catch(e){$('voiceOutput').textContent=e.message;}}
$('voiceSrt').onclick=()=>prepareVoiceCaptions('srt');
$('voiceVtt').onclick=()=>prepareVoiceCaptions('vtt');
for(const id of ['fileList','voiceModel','voiceTranslate'])$(id).addEventListener('change',resetVoiceCaptions);

$('voiceModel').onchange=fileButtons;

(function(){
  let output="";
  const read=()=>({subject:$('cineSubject').value,camera:$('cineCamera').value,lens:$('cineLens').value,focal:$('cineFocal').value,aperture:$('cineAperture').value,ratio:$('cineRatio').value,light:$('cineLight').value,move:$('cineMove').value});
  $('cineFocal').value='35';$('cineAperture').value='f/4';
  function render(work){output="";$('cineExport').disabled=true;try{output=work();$('cineResult').textContent=output;$('cineExport').disabled=false;}catch(e){$('cineResult').textContent=e.message;}}
  $('cineCompile').onclick=()=>render(()=>NikoCinema.compile(read()));
  $('cinePlan').onclick=()=>render(()=>{const shots=$('cineShots').value.split(/\r?\n/).filter(x=>x.trim()).map(line=>{const i=line.indexOf('|');if(i<1||!/^\d+$/.test(line.slice(0,i).trim()))throw Error('Format : secondes | description');return {seconds:Number(line.slice(0,i).trim()),description:line.slice(i+1).trim()};});return NikoCinema.shotSheet(read(),shots);});
  for(const id of ["cineSubject","cineCamera","cineLens","cineFocal","cineAperture","cineRatio","cineLight","cineMove","cineShots"]){$(id).addEventListener("input",()=>{output="";$("cineExport").disabled=true;$("cineResult").textContent="Réglages modifiés : recalculer.";});$(id).addEventListener("change",()=>{output="";$("cineExport").disabled=true;});}
  $('cineExport').onclick=()=>{if(!output)return;$('exportFormat').value='txt';if($('exportFormat').value!=='txt'){ $('cineResult').textContent='Export TXT indisponible';return;}$('exportInput').value=output;fileButtons();$('exportInput').scrollIntoView({block:'center'});};
})();
