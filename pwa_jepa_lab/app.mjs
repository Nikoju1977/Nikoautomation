const $=id=>document.getElementById(id);
const MODEL_SHA='7b7899b4179f819a254614eaa5bf8a1cbfd2dd08a2f28b7316768fc2725f00ce';
const MODEL_SIZE=47160059;
const REF_SHA='452c76cba3a4b9fabf5af65a45e035b7b0302fe261187acdf80a006285fc1619';
const DB_NAME='niko-jepa-lab-v1';
let current=null,busy=true,session=null,installPrompt=null;
const status=(id,state,message)=>{const el=$(id);el.dataset.state=state;el.textContent=message;};
const sync=()=>{$('model').disabled=busy;$('run').disabled=busy||!current;$('remove').disabled=busy||!current;};
const sha=async data=>Array.from(new Uint8Array(await crypto.subtle.digest('SHA-256',data)),x=>x.toString(16).padStart(2,'0')).join('');
async function verifyModel(blob){
  if(!(blob instanceof Blob)||blob.size!==MODEL_SIZE)throw Error('Taille incorrecte : utilise le predictor.onnx qualifié.');
  const actual=await sha(await blob.arrayBuffer());
  if(actual!==MODEL_SHA)throw Error('Empreinte SHA-256 incorrecte : modèle refusé.');
}
function openDb(){return new Promise((resolve,reject)=>{
  const req=indexedDB.open(DB_NAME,1);
  req.onupgradeneeded=()=>req.result.createObjectStore('files');
  req.onsuccess=()=>resolve(req.result);req.onerror=()=>reject(req.error);req.onblocked=()=>reject(Error('Stockage bloqué par un autre onglet.'));
});}
async function dbOp(mode,action){
  const db=await openDb();
  try{return await new Promise((resolve,reject)=>{
    const tx=db.transaction('files',mode);const req=action(tx.objectStore('files'));
    tx.oncomplete=()=>resolve(req.result);tx.onerror=()=>reject(tx.error);tx.onabort=()=>reject(tx.error||Error('Transaction annulée'));
  });}finally{db.close();}
}
async function closeSession(){if(session){await session.release();session=null;}}
async function restore(){
  try{
    if(!isSecureContext)throw Error('Ouvre cette application via HTTPS ou localhost.');
    const saved=await dbOp('readonly',s=>s.get('predictor'));
    if(saved){await verifyModel(saved);current=saved;status('modelStatus','ready','Modèle vérifié · stockage local.');status('result','idle','Prêt pour la qualification.');}
    else status('modelStatus','empty','Aucun modèle local. Importe predictor.onnx.');
  }catch(error){status('modelStatus','error',error.message);}
  finally{busy=false;sync();}
}
$('model').addEventListener('change',async()=>{
  const file=$('model').files[0];if(!file||busy)return;
  busy=true;sync();status('modelStatus','busy','Vérification SHA-256…');
  try{
    await verifyModel(file);
    await dbOp('readwrite',s=>s.put(file,'predictor'));
    await closeSession();current=file;
    status('modelStatus','ready','Modèle vérifié · stockage local.');
    status('result','idle','Prêt pour la qualification.');$('details').replaceChildren();
  }catch(error){status('modelStatus','error',error.message+(current?' Le modèle précédent reste disponible.':''));}
  finally{$('model').value='';busy=false;sync();}
});
$('remove').addEventListener('click',async()=>{
  busy=true;sync();
  try{await dbOp('readwrite',s=>s.delete('predictor'));await closeSession();current=null;status('modelStatus','empty','Modèle local supprimé.');status('result','idle','En attente du modèle.');$('details').replaceChildren();}
  catch(error){status('modelStatus','error',error.message);}
  finally{busy=false;sync();}
});
async function references(){
  const response=await fetch('./reference.bin');if(!response.ok)throw Error('Références indisponibles.');
  const buffer=await response.arrayBuffer();
  if(buffer.byteLength!==9584||await sha(buffer)!==REF_SHA)throw Error('Références non conformes.');
  const v=new DataView(buffer);
  if(v.getUint32(0)!==0x4a455041||v.getUint32(4)!==3)throw Error('Format de références invalide.');
  let offset=8;const read=n=>{const values=new Float32Array(n);for(let i=0;i<n;i++,offset+=4)values[i]=v.getFloat32(offset,false);return values;};
  return Array.from({length:3},()=>({state:read(576),action:read(30),expected:read(192)}));
}
$('run').addEventListener('click',async()=>{
  if(!current||busy)return;busy=true;sync();$('details').replaceChildren();status('result','running','Initialisation WebAssembly…');
  try{
    const ort=await import('./vendor/ort.wasm.min.mjs');
    ort.env.wasm.numThreads=1;ort.env.wasm.proxy=false;ort.env.wasm.wasmPaths=new URL('./vendor/',import.meta.url).href;
    if(!session)session=await ort.InferenceSession.create(await current.arrayBuffer(),{executionProviders:['wasm']});
    const cases=await references();let passed=0;
    for(const [i,c] of cases.entries()){
      const start=performance.now();const feeds={state:new ort.Tensor('float32',c.state,[1,3,192]),action:new ort.Tensor('float32',c.action,[1,3,10])};let outputs;
      try{
        outputs=await session.run(feeds);
        const prediction=outputs.prediction;
        if(!prediction||prediction.dims.join(',')!=='1,192'||prediction.data.length!==192)throw Error('Sortie ONNX incorrecte.');
        let max=0,ok=true;
        for(let j=0;j<192;j++){const value=prediction.data[j],ref=c.expected[j],diff=Math.abs(value-ref);if(!Number.isFinite(value)||diff>1e-4+1e-3*Math.abs(ref))ok=false;max=Math.max(max,diff);}
        if(ok)passed++;
        const li=document.createElement('li');li.textContent='Cas '+(i+1)+' : '+(ok?'OK':'ÉCHEC')+' · '+Math.round(performance.now()-start)+' ms · erreur max '+max.toExponential(3);li.dataset.state=ok?'pass':'error';$('details').append(li);
      }finally{for(const t of Object.values(feeds))t.dispose?.();for(const t of Object.values(outputs||{}))t.dispose?.();}
    }
    status('result',passed===3?'pass':'error',passed+'/3 tests réussis.');
  }catch(error){status('result','error',String(error.message||error));}
  finally{busy=false;sync();}
});
window.addEventListener('beforeinstallprompt',event=>{event.preventDefault();installPrompt=event;$('install').hidden=false;});
$('install').addEventListener('click',async()=>{if(!installPrompt)return;await installPrompt.prompt();installPrompt=null;$('install').hidden=true;});
window.addEventListener('appinstalled',()=>{$('install').hidden=true;});
async function initCache(){
  if(!isSecureContext||!('serviceWorker' in navigator)){status('offline','error','Mode hors ligne indisponible : HTTPS ou localhost requis.');return;}
  try{
    navigator.serviceWorker.addEventListener('controllerchange',()=>{if(navigator.serviceWorker.controller)status('offline','ready','Mode hors ligne prêt.');});
    await navigator.serviceWorker.register('./sw.js');await navigator.serviceWorker.ready;
    if(navigator.serviceWorker.controller)status('offline','ready','Mode hors ligne prêt.');
  }catch(error){status('offline','error','Cache non disponible : '+error.message);}
}
sync();void restore();void initCache();
