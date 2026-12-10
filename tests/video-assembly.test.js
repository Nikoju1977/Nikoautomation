'use strict';
const assert=require('node:assert/strict');
const fs=require('node:fs');
const path=require('node:path');
const vm=require('node:vm');
const source=fs.readFileSync(path.join(__dirname,'../app/src/main/assets/app.js'),'utf8');
const start=source.indexOf('function assemblyArgs(){');
const end=source.indexOf('function refreshAssemblyLuts(){');
assert.ok(start>=0&&end>start,'assembly argument validator missing');
const a='a'.repeat(32),b='b'.repeat(32),c='c'.repeat(32);
const values={assemblyCodec:'avc',assemblyProfile:'720',assemblyQuality:'2',assemblyLook:'warm',assemblyLut:'',assemblyLutStrength:'100',assemblyFadeIn:'0',assemblyFadeOut:'0'};
const ctx=vm.createContext({inboxDocs:[{id:a},{id:b},{id:c,name:'test.CUBE'}],assemblyClips:[],$:id=>({value:values[id],checked:values[id]===true})});
vm.runInContext(source.slice(start,end),ctx,{timeout:1000});
const full=id=>({id,start:'',end:''});
function args(clips){ctx.assemblyClips=clips;return JSON.parse(JSON.stringify(ctx.assemblyArgs()));}
assert.deepEqual(args([{id:b,start:'1100',end:'1900'},{id:a,start:'0',end:'800'}]),{clips:[{id:b,startMs:1100,endMs:1900},{id:a,startMs:0,endMs:800}],codec:'avc',profile:720,quality:2,look:'warm'});
assert.deepEqual(args([full(a),full(b)]).clips,[{id:a},{id:b}]);
assert.equal(args([full(a),full(a),full(a),full(a)]).clips.length,4);
const invalid=[[],[full(a)],Array(5).fill(full(a)),[full(a),full('d'.repeat(32))],[full(a),full('../outside')],...[
    ['0',''],['','1000'],['0','499'],['800','0'],['-1','800'],['1.5','800'],['0','120001'],['0','9007199254740992'],['1e3','2000']
].map(([start,end])=>[full(a),{id:b,start,end}])];
for(const clips of invalid)assert.throws(()=>args(clips));
values.assemblyLut=c;assert.equal(args([full(a),full(b)]).lutId,c);assert.equal(args([full(a),full(b)]).lutStrength,100);
for(const v of ['0','50','100']){values.assemblyLutStrength=v;assert.equal(args([full(a),full(b)]).lutStrength,Number(v));}
for(const v of ['-1','101','0.5','','NaN']){values.assemblyLutStrength=v;assert.throws(()=>args([full(a),full(b)]));}
values.assemblyLutStrength='100';
assert.throws(()=>args([full(a),full(c)]));
values.assemblyLut='d'.repeat(32);assert.throws(()=>args([full(a),full(b)]));
values.assemblyLut=a;assert.throws(()=>args([full(a),full(b)]));
values.assemblyLut='../outside';assert.throws(()=>args([full(a),full(b)]));
values.assemblyLut='';assert.equal('lutId' in args([full(a),full(b)]),false);
const trimmed=[{id:a,start:'0',end:'800'},{id:b,start:'1100',end:'1900'}];
assert.equal('fadeInMs' in args(trimmed),false);
values.assemblyFadeIn='600';values.assemblyFadeOut='600';
assert.equal(args(trimmed).fadeInMs,600);assert.equal(args(trimmed).fadeOutMs,600);
values.assemblyFadeIn='0';assert.equal(args(trimmed).fadeInMs,0);
values.assemblyFadeIn='1000';assert.equal(args(trimmed).fadeOutMs,600);
values.assemblyFadeIn='1001';assert.throws(()=>args(trimmed));
for(const v of ['-1','5001','1.5','','NaN','1e3','9007199254740992']){
    values.assemblyFadeIn=v;assert.throws(()=>args([full(a),full(b)]));
    values.assemblyFadeIn='0';values.assemblyFadeOut=v;assert.throws(()=>args([full(a),full(b)]));values.assemblyFadeOut='600';
}
values.assemblyFadeIn='5000';values.assemblyFadeOut='5000';assert.equal(args([full(a),full(b)]).fadeOutMs,5000);
values.assemblyAudioFades=true;assert.equal(args([full(a),full(b)]).audioFades,true);
values.assemblyFadeIn='0';values.assemblyFadeOut='0';assert.throws(()=>args([full(a),full(b)]));
values.assemblyAudioFades=false;assert.equal('audioFades' in args([full(a),full(b)]),false);
console.log('PASS: assembly validation, LUT bounds, 15 invalid fade requests rejected, valid zero/one-sided/paired/boundary fades.');
