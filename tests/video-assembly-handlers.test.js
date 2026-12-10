'use strict';
const fs=require('node:fs'),path=require('node:path'),assert=require('node:assert/strict');
async function main(){
    const source=fs.readFileSync(path.join(__dirname,'../app/src/main/assets/app.js'),'utf8');
    const start=source.indexOf('function assemblyArgs(){'),end=source.indexOf('function transcodeArgs(){');
    assert.ok(start>=0&&end>start,'missing assembly handlers');
    const part=source.slice(start,end);
    const ids=['assemblyCodec','assemblyProfile','assemblyQuality','assemblyLook','assemblyLut','assemblyLutStrength','assemblyLutStrengthValue','assemblyFadeIn','assemblyFadeOut','assemblyAdd','assemblyClips','fileList','assemblyPlan','assemblyRun','assemblyReport'];
    const elms=Object.fromEntries(ids.map(k=>[k,{value:'',disabled:false,textContent:'',querySelectorAll:()=>[]}]));
    for(const [key,value] of Object.entries({assemblyCodec:'avc',assemblyProfile:'720',assemblyQuality:'2',assemblyLook:'neutral',assemblyLutStrength:'100',assemblyFadeIn:'0',assemblyFadeOut:'0'}))elms[key].value=value;
    const a='a'.repeat(32),b='b'.repeat(32);
    let calls=[],report={clipCount:2,durationMs:1600,width:640,height:480,estimatedBytes:2097152,reason:'OK',lutSize:0,lutStrength:0,fadeInMs:0,fadeOutMs:0},deferred=null;
    const api=async(path,args)=>{
        calls.push({path,args});
        if(path==='/api/inbox/assembly-plan')return deferred?await deferred:report;
        if(path==='/api/inbox/assemble-video')return {requested:true};
        throw Error('Unexpected route');
    };
    const state=new Function('$','api','docs','clips',"let inboxDocs=docs,assemblyClips=clips,assemblyPlanKey='',assemblyWorking=false,fileBusy=false,aiBusy=false;\n"+part+"\nreturn {assemblyButtons,setBusy:v=>{fileBusy=v;assemblyButtons()},getKey:()=>assemblyPlanKey};")(k=>elms[k],api,[{id:a},{id:b}],[{id:a,start:'0',end:'800'},{id:b,start:'1100',end:'1900'}]);
    const exports=()=>calls.filter(x=>x.path.endsWith('assemble-video')).length;
    state.assemblyButtons();assert.equal(elms.assemblyRun.disabled,true);
    await elms.assemblyRun.onclick();assert.equal(calls.length,0);
    await elms.assemblyPlan.onclick();assert.equal(elms.assemblyRun.disabled,false);
    elms.assemblyFadeIn.value='600';elms.assemblyFadeIn.oninput();assert.equal(elms.assemblyRun.disabled,true);
    await elms.assemblyRun.onclick();assert.equal(calls.length,1);
    await elms.assemblyPlan.onclick();assert.equal(elms.assemblyRun.disabled,true);
    report={...report,fadeInMs:600};await elms.assemblyPlan.onclick();assert.equal(elms.assemblyRun.disabled,false);
    state.setBusy(true);assert.equal(elms.assemblyRun.disabled,true);
    await elms.assemblyRun.onclick();assert.equal(exports(),0);state.setBusy(false);
    await elms.assemblyRun.onclick();assert.equal(elms.assemblyRun.disabled,true);assert.equal(exports(),1);
    await elms.assemblyRun.onclick();assert.equal(exports(),1);
    let resolve;deferred=new Promise(r=>resolve=r);
    const waiting=elms.assemblyPlan.onclick();
    elms.assemblyFadeOut.value='400';elms.assemblyFadeOut.oninput();
    resolve({...report});await waiting;assert.equal(elms.assemblyRun.disabled,true);assert.equal(state.getKey(),'');
    console.log('PASS: verified-plan export, stale/mismatched report rejection, busy guard, single-use plan and obsolete async response rejection.');
}
main().catch(e=>{console.error(e);process.exitCode=1;});
